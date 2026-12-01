package com.cctv.banyuasin;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * CCTV Banyuasin multi-view.
 *
 * Alur:
 * 1. Saat pertama dibuka (atau saat cookie Cloudflare sudah kedaluwarsa) tampil layar
 *    "Verifikasi" berisi halaman kamera pertama. Pengguna menyelesaikan cek Cloudflare
 *    sekali di sana (biasanya otomatis, kadang perlu mengetuk kotak centang).
 * 2. Cookie hasil verifikasi (cf_clearance) disimpan oleh CookieManager dan dipakai bersama
 *    oleh semua WebView di aplikasi, jadi semua kamera di grid langsung terbuka.
 * 3. Grid 1/2/4/6/9 kamera per layar. Geser kiri/kanan untuk grup berikutnya,
 *    ketuk kamera untuk memperbesar, tekan lama untuk memuat ulang kamera itu.
 */
public class MainActivity extends Activity {

    static final String BASE = "https://cctv.banyuasinkab.go.id";

    /** [nomor kamera, nama lokasi], urutan sama dengan situs CCTV Palembang & Banyuasin. */
    static final int[] CAM_ID = {1, 2, 6, 11, 3, 10, 9, 5, 12, 4, 13, 7, 8, 14};
    static final String[] CAM_NAME = {"KM 13 #1", "KM 13 #2", "Simpang Y KM 15 #1", "Simpang Y KM 15 #2",
            "Air Batu #1", "Air Batu #2", "Sembawa", "Pasar Pangkalan Balai #1", "Pasar Pangkalan Balai #2",
            "Betung #1", "Betung #2", "Sungai Pinang", "Gasing", "Talang Kramat"};

    static final int[] GRID_OPTS = {1, 2, 4, 6, 9};
    static final double VIDEO_ASPECT = 1.22;

    /** true bila halaman yang terbuka adalah halaman cek Cloudflare. */
    static final String JS_IS_CHALLENGE = "(function(){try{return (typeof window._cf_chl_opt!=='undefined')"
            + "||!!document.querySelector('#challenge-error-text,#challenge-form,#challenge-stage,script[src*=\"chl_page\"]')"
            + "||/^Just a moment/i.test(document.title)}catch(e){return false}})()";

    /** Membuat video/gambar kamera memenuhi kotak grid dan menyembunyikan sisa halaman. */
    static final String JS_FIT = "(function(){if(window.__byaFit)return;window.__byaFit=1;"
            + "function chl(){return (typeof window._cf_chl_opt!=='undefined')||!!document.querySelector('#challenge-error-text,#challenge-form,#challenge-stage,script[src*=\"chl_page\"]')}"
            + "function fit(){if(chl())return;"
            + "if(!document.getElementById('__byaCss')){var s=document.createElement('style');s.id='__byaCss';"
            + "s.textContent='html,body{background:#000!important;overflow:hidden!important}::-webkit-scrollbar{display:none}';"
            + "(document.head||document.documentElement).appendChild(s)}"
            + "var best=null,ba=0;var els=document.querySelectorAll('video,img,canvas,iframe');"
            + "for(var i=0;i<els.length;i++){var e=els[i];var r=e.getBoundingClientRect();var a=Math.max(r.width,e.videoWidth||e.naturalWidth||e.width||0)*Math.max(r.height,e.videoHeight||e.naturalHeight||e.height||0);"
            + "if(e.tagName==='VIDEO')a=a*4+1;if(a>ba){ba=a;best=e}}"
            + "if(!best||ba<1000)return;"
            + "if(window.__byaEl&&window.__byaEl!==best){window.__byaEl.removeAttribute('data-bya')}"
            + "window.__byaEl=best;best.setAttribute('data-bya','1');"
            + "best.style.cssText+=';position:fixed!important;left:0!important;top:0!important;right:auto!important;bottom:auto!important;"
            + "width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;margin:0!important;"
            + "z-index:2147483647!important;object-fit:contain!important;background:#000!important;transform:none!important;border:0!important';"
            + "if(best.tagName==='VIDEO'){try{best.controls=false;if(best.paused)best.play().catch(function(){})}catch(x){}}}"
            + "fit();setInterval(fit,1500);})();";

    final Handler h = new Handler(Looper.getMainLooper());
    SharedPreferences prefs;
    String ua;

    int perScreen = 4;
    int group = 0;
    boolean[] enabled = new boolean[CAM_ID.length];

    FrameLayout root;
    LinearLayout bar;
    TextView groupLabel;
    Button gridBtn;
    TextView showBarBtn;
    GridLayer grid;
    final List<Tile> tiles = new ArrayList<>();
    Tile focused;

    FrameLayout gate;
    WebView gateWeb;
    TextView gateInfo;
    boolean gateShowing;
    boolean gateLoaded;
    long gateStarted;

    boolean paused;

    // pita info (berita, cuaca, AQI, sholat, dll.) dan azan
    static final String INFO_BASE = "https://appassets.androidplatform.net/";
    static final String AZAN_VIDEO = "0URHcNmcnUg";
    WebView info;
    boolean infoOn, azanOn;
    Button infoBtn, azanBtn;
    FrameLayout azanBox;
    WebView azanWeb;
    TextView azanTitle;

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("cctv", MODE_PRIVATE);
        perScreen = prefs.getInt("perScreen", 4);
        if (indexOf(GRID_OPTS, perScreen) < 0) perScreen = 4;
        String en = prefs.getString("enabled", null);
        for (int i = 0; i < CAM_ID.length; i++) {
            enabled[i] = en == null || en.contains("," + CAM_ID[i] + ",");
        }

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);

        // User agent sama untuk semua WebView (cookie Cloudflare terikat ke user agent).
        String def;
        try {
            def = WebSettings.getDefaultUserAgent(this);
        } catch (Throwable t) {
            def = "Mozilla/5.0 (Linux; Android " + Build.VERSION.RELEASE + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";
        }
        ua = def.replace("; wv", "").replaceAll("Version/\\d+(\\.\\d+)* ", "");

        buildUi();
        setContentView(root);

        if (hasClearance()) {
            showGroup(true);
        } else {
            showGate("Menyiapkan koneksi ke CCTV Banyuasin…");
        }
        h.postDelayed(watchdog, 3000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        paused = true;
        for (Tile t : tiles) t.web.onPause();
        if (gateWeb != null) gateWeb.onPause();
        if (info != null) info.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        paused = false;
        for (Tile t : tiles) if (t.getVisibility() == View.VISIBLE) t.web.onResume();
        if (gateWeb != null) gateWeb.onResume();
        if (info != null && infoOn) info.onResume();
        hideSystemUi();
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        for (Tile t : tiles) t.web.destroy();
        if (gateWeb != null) gateWeb.destroy();
        if (info != null) info.destroy();
        stopAzan();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @SuppressWarnings("deprecation")
    void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    // ------------------------------------------------------------------ UI

    int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        // Bar atas
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setBackgroundColor(0xFF161B22);
        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(4), dp(6), dp(4));
        hs.addView(bar);
        col.addView(hs, new LinearLayout.LayoutParams(-1, -2));

        TextView title = new TextView(this);
        title.setText("CCTV Banyuasin");
        title.setTextColor(Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextSize(15);
        title.setPadding(dp(6), 0, dp(10), 0);
        bar.addView(title);

        bar.addView(btn("◀", v -> changeGroup(-1)));
        groupLabel = new TextView(this);
        groupLabel.setTextColor(0xFFCFD8DC);
        groupLabel.setTextSize(14);
        groupLabel.setPadding(dp(8), 0, dp(8), 0);
        bar.addView(groupLabel);
        bar.addView(btn("▶", v -> changeGroup(1)));
        gridBtn = btn("", v -> cycleGrid());
        bar.addView(gridBtn);
        bar.addView(btn("Pilih kamera", v -> chooseCams()));
        bar.addView(btn("⟳ Muat ulang", v -> reloadAll()));
        infoBtn = btn("", v -> setInfo(!infoOn));
        bar.addView(infoBtn);
        azanBtn = btn("", v -> {
            azanOn = !azanOn;
            prefs.edit().putBoolean("azan", azanOn).apply();
            updateLabels();
        });
        bar.addView(azanBtn);
        bar.addView(btn("▶ Uji azan", v -> startAzan("(uji)")));
        bar.addView(btn("Verifikasi", v -> showGate("Verifikasi ulang Cloudflare…")));
        bar.addView(btn("⛶ Layar penuh", v -> setBarVisible(false)));

        grid = new GridLayer(this);
        col.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1f));

        infoOn = prefs.getBoolean("info", true);
        azanOn = prefs.getBoolean("azan", true);
        info = buildInfo();
        col.addView(info, new LinearLayout.LayoutParams(-1, dp(60)));
        info.setVisibility(infoOn ? View.VISIBLE : View.GONE);

        // tombol kecil untuk memunculkan bar lagi
        showBarBtn = new TextView(this);
        showBarBtn.setText("☰");
        showBarBtn.setTextSize(20);
        showBarBtn.setTextColor(Color.WHITE);
        showBarBtn.setGravity(Gravity.CENTER);
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(0x66000000);
        sb.setCornerRadius(dp(20));
        showBarBtn.setBackground(sb);
        showBarBtn.setVisibility(View.GONE);
        showBarBtn.setFocusable(true);
        showBarBtn.setOnClickListener(v -> setBarVisible(true));
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.TOP | Gravity.RIGHT);
        sp.setMargins(0, dp(6), dp(6), 0);
        root.addView(showBarBtn, sp);

        buildGate();
        updateLabels();
        setBarVisible(prefs.getBoolean("bar", true));
    }

    Button btn(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setTextColor(Color.WHITE);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        StateListDrawable st = new StateListDrawable();
        GradientDrawable on = new GradientDrawable();
        on.setColor(0xFF2E9BFF);
        on.setCornerRadius(dp(6));
        GradientDrawable off = new GradientDrawable();
        off.setColor(0xFF2A323C);
        off.setCornerRadius(dp(6));
        st.addState(new int[]{android.R.attr.state_pressed}, on);
        st.addState(new int[]{android.R.attr.state_focused}, on);
        st.addState(new int[]{}, off);
        b.setBackground(st);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36));
        lp.setMargins(dp(3), 0, dp(3), 0);
        b.setLayoutParams(lp);
        return b;
    }

    void setBarVisible(boolean v) {
        ((View) bar.getParent()).setVisibility(v ? View.VISIBLE : View.GONE);
        showBarBtn.setVisibility(v ? View.GONE : View.VISIBLE);
        prefs.edit().putBoolean("bar", v).apply();
        if (!v) Toast.makeText(this, "Ketuk ☰ di pojok kanan atas untuk menampilkan menu", Toast.LENGTH_SHORT).show();
    }

    void updateLabels() {
        int n = activeCams().size();
        int groups = Math.max(1, (int) Math.ceil(n / (double) perScreen));
        if (group >= groups) group = 0;
        groupLabel.setText("Grup " + (group + 1) + "/" + groups);
        gridBtn.setText("▦ " + perScreen + " per layar");
        if (infoBtn != null) infoBtn.setText("ℹ Info: " + (infoOn ? "Nyala" : "Mati"));
        if (azanBtn != null) azanBtn.setText("🕌 Azan: " + (azanOn ? "Nyala" : "Mati"));
    }

    // ------------------------------------------------------------------ grid logic

    List<Integer> activeCams() {
        List<Integer> a = new ArrayList<>();
        for (int i = 0; i < CAM_ID.length; i++) if (enabled[i]) a.add(i);
        if (a.isEmpty()) for (int i = 0; i < CAM_ID.length; i++) a.add(i);
        return a;
    }

    Tile tile(int i) {
        while (tiles.size() <= i) {
            Tile t = new Tile(this);
            tiles.add(t);
            grid.addView(t);
        }
        return tiles.get(i);
    }

    void showGroup(boolean forceReload) {
        if (focused != null) unfocus();
        List<Integer> act = activeCams();
        updateLabels();
        int start = group * perScreen;
        int delay = 0;
        for (int i = 0; i < Math.max(perScreen, tiles.size()); i++) {
            int idx = start + i;
            if (i < perScreen && idx < act.size()) {
                Tile t = tile(i);
                t.setVisibility(View.VISIBLE);
                if (!paused) t.web.onResume();
                int ci = act.get(idx);
                if (forceReload || t.cam != CAM_ID[ci]) {
                    t.cam = -1; // tandai belum dimuat
                    final int c = ci;
                    // muat bertahap agar server tidak dibanjiri permintaan sekaligus
                    h.postDelayed(() -> t.load(CAM_ID[c], CAM_NAME[c]), delay);
                    delay += 350;
                }
            } else if (i < tiles.size()) {
                Tile t = tiles.get(i);
                t.unload();
                t.setVisibility(View.GONE);
            }
        }
        grid.requestLayout();
    }

    void changeGroup(int d) {
        int n = activeCams().size();
        int groups = Math.max(1, (int) Math.ceil(n / (double) perScreen));
        group = ((group + d) % groups + groups) % groups;
        showGroup(false);
    }

    void cycleGrid() {
        int i = indexOf(GRID_OPTS, perScreen);
        perScreen = GRID_OPTS[(i + 1) % GRID_OPTS.length];
        prefs.edit().putInt("perScreen", perScreen).apply();
        group = 0;
        showGroup(false);
    }

    void reloadAll() {
        if (focused != null) {
            focused.reload();
            return;
        }
        showGroup(true);
    }

    void chooseCams() {
        String[] names = new String[CAM_ID.length];
        for (int i = 0; i < names.length; i++) names[i] = "Cam " + CAM_ID[i] + " · " + CAM_NAME[i];
        final boolean[] tmp = enabled.clone();
        new AlertDialog.Builder(this)
                .setTitle("Kamera yang ditampilkan")
                .setMultiChoiceItems(names, tmp, (d, which, checked) -> tmp[which] = checked)
                .setPositiveButton("Simpan", (d, w) -> {
                    System.arraycopy(tmp, 0, enabled, 0, tmp.length);
                    StringBuilder sb = new StringBuilder(",");
                    for (int i = 0; i < CAM_ID.length; i++) if (enabled[i]) sb.append(CAM_ID[i]).append(',');
                    prefs.edit().putString("enabled", sb.toString()).apply();
                    group = 0;
                    showGroup(false);
                })
                .setNeutralButton("Semua", (d, w) -> {
                    for (int i = 0; i < enabled.length; i++) enabled[i] = true;
                    prefs.edit().remove("enabled").apply();
                    group = 0;
                    showGroup(false);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void toggleFocus(Tile t) {
        if (focused == t) unfocus();
        else {
            focused = t;
            for (Tile o : tiles) {
                if (o != t && o.getVisibility() == View.VISIBLE) {
                    o.setVisibility(View.INVISIBLE);
                    o.web.onPause();
                }
            }
            grid.requestLayout();
        }
    }

    void unfocus() {
        Tile f = focused;
        focused = null;
        for (Tile o : tiles) {
            if (o != f && o.getVisibility() == View.INVISIBLE) {
                o.setVisibility(View.VISIBLE);
                if (!paused) o.web.onResume();
            }
        }
        grid.requestLayout();
        if (f != null) f.touch.requestFocus();
    }

    // ------------------------------------------------------------------ WebView

    @SuppressLint("SetJavaScriptEnabled")
    WebView newWeb(boolean interactive) {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString(ua);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        if (Build.VERSION.SDK_INT >= 21) s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
        w.setBackgroundColor(Color.BLACK);
        w.setVerticalScrollBarEnabled(false);
        w.setHorizontalScrollBarEnabled(false);
        w.setWebChromeClient(new WebChromeClient());
        if (!interactive) w.setFocusable(false);
        return w;
    }

    static boolean allowedUrl(Uri u) {
        String sc = u.getScheme();
        return "http".equals(sc) || "https".equals(sc) || "about".equals(sc) || "blob".equals(sc) || "data".equals(sc);
    }

    boolean hasClearance() {
        String c = CookieManager.getInstance().getCookie(BASE);
        return c != null && c.contains("cf_clearance=");
    }

    // ------------------------------------------------------------------ gate (cek Cloudflare)

    void buildGate() {
        gate = new FrameLayout(this);
        gate.setBackgroundColor(0xFF0D1117);
        gate.setVisibility(View.GONE);
        gate.setClickable(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        gate.addView(col, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(0xFF161B22);
        top.setPadding(dp(10), dp(8), dp(8), dp(8));
        gateInfo = new TextView(this);
        gateInfo.setTextColor(Color.WHITE);
        gateInfo.setTextSize(14);
        top.addView(gateInfo, new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(btn("Lewati", v -> passGate()));
        col.addView(top, new LinearLayout.LayoutParams(-1, -2));

        TextView hint = new TextView(this);
        hint.setText("Bila muncul kotak \"Verify you are human\", ketuk kotaknya sekali. Setelah lolos, semua kamera tampil otomatis dan tidak perlu verifikasi lagi selama cookie masih berlaku.");
        hint.setTextColor(0xFF90A4AE);
        hint.setTextSize(12);
        hint.setPadding(dp(10), dp(6), dp(10), dp(6));
        col.addView(hint, new LinearLayout.LayoutParams(-1, -2));

        gateWeb = newWeb(true);
        gateWeb.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return !allowedUrl(r.getUrl());
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return !allowedUrl(Uri.parse(url));
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (url != null && url.startsWith(BASE)) gateLoaded = true;
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) gateInfo.setText("Gagal terhubung ke cctv.banyuasinkab.go.id. Periksa internet, lalu tekan Verifikasi lagi.");
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                return true;
            }
        });
        col.addView(gateWeb, new LinearLayout.LayoutParams(-1, 0, 1f));

        root.addView(gate, new FrameLayout.LayoutParams(-1, -1));
    }

    void showGate(String msg) {
        if (gateShowing) return;
        gateShowing = true;
        gateLoaded = false;
        gateStarted = System.currentTimeMillis();
        gateInfo.setText(msg);
        gate.setVisibility(View.VISIBLE);
        gate.bringToFront();
        // jeda kamera di belakang supaya tidak ikut memicu cek Cloudflare berulang-ulang
        for (Tile t : tiles) t.web.onPause();
        List<Integer> act = activeCams();
        int cam = CAM_ID[act.get(Math.min(group * perScreen, act.size() - 1))];
        gateWeb.onResume();
        gateWeb.loadUrl(BASE + "/stream/" + cam);
        gateWeb.requestFocus();
        h.removeCallbacks(gateCheck);
        h.postDelayed(gateCheck, 1500);
    }

    final Runnable gateCheck = new Runnable() {
        @Override
        public void run() {
            if (!gateShowing) return;
            long secs = (System.currentTimeMillis() - gateStarted) / 1000;
            if (gateLoaded) {
                gateWeb.evaluateJavascript(JS_IS_CHALLENGE, v -> {
                    if (!gateShowing) return;
                    if ("false".equals(v)) {
                        passGate();
                    } else {
                        gateInfo.setText("Verifikasi Cloudflare berjalan (" + secs + " dtk)… bila ada kotak centang, ketuk sekali.");
                    }
                });
            }
            h.postDelayed(this, 1200);
        }
    };

    void passGate() {
        if (!gateShowing) return;
        gateShowing = false;
        h.removeCallbacks(gateCheck);
        CookieManager.getInstance().flush();
        gateWeb.stopLoading();
        gateWeb.loadUrl("about:blank");
        gateWeb.onPause();
        gate.setVisibility(View.GONE);
        for (Tile t : tiles) t.challengeSince = 0;
        Toast.makeText(this, "Terhubung. Memuat kamera…", Toast.LENGTH_SHORT).show();
        showGroup(true);
    }

    /** Memeriksa kamera di grid: bila tertahan di halaman cek Cloudflare, tampilkan layar verifikasi. */
    final Runnable watchdog = new Runnable() {
        @Override
        public void run() {
            if (!gateShowing && !paused) {
                for (final Tile t : tiles) {
                    if (t.getVisibility() != View.VISIBLE || t.cam < 0) continue;
                    t.web.evaluateJavascript(JS_IS_CHALLENGE, v -> {
                        if ("true".equals(v)) {
                            t.status.setText("Verifikasi Cloudflare…");
                            t.status.setVisibility(View.VISIBLE);
                            if (t.challengeSince == 0) t.challengeSince = System.currentTimeMillis();
                            else if (System.currentTimeMillis() - t.challengeSince > 12000 && !gateShowing) {
                                showGate("Cloudflare meminta verifikasi ulang…");
                            }
                        } else {
                            t.challengeSince = 0;
                        }
                    });
                }
            }
            h.postDelayed(this, 3000);
        }
    };

    // ------------------------------------------------------------------ pita info

    /** Jembatan dari info.html ke aplikasi. */
    class InfoBridge {
        @JavascriptInterface
        public void setHeight(final int cssPx) {
            runOnUiThread(() -> {
                int hgt = dp(Math.max(30, Math.min(cssPx, 160)));
                ViewGroup.LayoutParams lp = info.getLayoutParams();
                if (lp != null && lp.height != hgt) {
                    lp.height = hgt;
                    info.setLayoutParams(lp);
                }
            });
        }

        @JavascriptInterface
        public void azan(final String nama) {
            runOnUiThread(() -> {
                if (azanOn) startAzan(nama);
            });
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    WebView buildInfo() {
        WebView w = newWeb(false);
        w.setBackgroundColor(0xFF06222E);
        w.addJavascriptInterface(new InfoBridge(), "Android");
        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return openExternal(r.getUrl());
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return openExternal(Uri.parse(url));
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                return true;
            }
        });
        try {
            java.io.InputStream in = getAssets().open("info.html");
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            w.loadDataWithBaseURL(INFO_BASE, out.toString("UTF-8"), "text/html", "UTF-8", null);
        } catch (Exception e) {
            w.loadData("Info tidak tersedia", "text/plain", "UTF-8");
        }
        return w;
    }

    /** Link berita dibuka di browser HP, bukan di dalam pita. */
    boolean openExternal(Uri u) {
        try {
            if ("http".equals(u.getScheme()) || "https".equals(u.getScheme())) {
                startActivity(new Intent(Intent.ACTION_VIEW, u));
            }
        } catch (Exception ignored) {
        }
        return true;
    }

    void setInfo(boolean on) {
        infoOn = on;
        prefs.edit().putBoolean("info", on).apply();
        info.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on) info.onResume();
        else info.onPause();
        updateLabels();
    }

    // ------------------------------------------------------------------ azan

    static final String JS_AZAN = "(function(){if(window.__byaAz)return;window.__byaAz=1;"
            + "setInterval(function(){var v=document.querySelector('video');if(!v)return;"
            + "try{if(v.muted)v.muted=false;if(v.volume<1)v.volume=1;if(v.paused&&!v.ended)v.play().catch(function(){})}catch(e){}"
            + "if(v.ended&&v.duration>60){try{AzanBridge.selesai()}catch(e){}}},1500);})();";

    class AzanBridge {
        @JavascriptInterface
        public void selesai() {
            runOnUiThread(() -> stopAzan());
        }
    }

    /** Memutar video azan di kotak kamera pertama, seperti versi web. */
    @SuppressLint("AddJavascriptInterface")
    void startAzan(String nama) {
        stopAzan();
        if (focused != null) unfocus();
        if (tiles.isEmpty() || tiles.get(0).getVisibility() != View.VISIBLE) {
            Toast.makeText(this, "🕌 Waktu " + nama, Toast.LENGTH_LONG).show();
            return;
        }
        Tile host = tiles.get(0);

        azanBox = new FrameLayout(this);
        azanBox.setBackgroundColor(Color.BLACK);
        GradientDrawable border = new GradientDrawable();
        border.setColor(Color.BLACK);
        border.setStroke(dp(3), 0xFF18A36B);
        azanBox.setBackground(border);
        azanBox.setPadding(dp(3), dp(3), dp(3), dp(3));
        azanBox.setClickable(true);

        azanWeb = newWeb(false);
        azanWeb.addJavascriptInterface(new AzanBridge(), "AzanBridge");
        azanWeb.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return !allowedUrl(r.getUrl());
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return !allowedUrl(Uri.parse(url));
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript(JS_FIT, null);
                v.evaluateJavascript(JS_AZAN, null);
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                h.post(() -> stopAzan());
                return true;
            }
        });
        azanBox.addView(azanWeb, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setBackgroundColor(0x99000000);
        head.setPadding(dp(8), dp(2), dp(2), dp(2));
        azanTitle = new TextView(this);
        azanTitle.setText("🕌 Azan " + nama);
        azanTitle.setTextColor(Color.WHITE);
        azanTitle.setTypeface(Typeface.DEFAULT_BOLD);
        azanTitle.setTextSize(13);
        head.addView(azanTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(btn("✕", v -> stopAzan()));
        azanBox.addView(head, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        host.addView(azanBox, new FrameLayout.LayoutParams(-1, -1));
        azanWeb.loadUrl("https://m.youtube.com/watch?v=" + AZAN_VIDEO);
        h.removeCallbacks(azanTimeout);
        h.postDelayed(azanTimeout, 10 * 60 * 1000); // pengaman: tutup paling lama 10 menit
    }

    final Runnable azanTimeout = this::stopAzan;

    void stopAzan() {
        h.removeCallbacks(azanTimeout);
        if (azanWeb != null) {
            try {
                azanWeb.stopLoading();
                azanWeb.loadUrl("about:blank");
                azanWeb.destroy();
            } catch (Throwable ignored) {
            }
            azanWeb = null;
        }
        if (azanBox != null) {
            ViewGroup p = (ViewGroup) azanBox.getParent();
            if (p != null) p.removeView(azanBox);
            azanBox = null;
        }
    }

    // ------------------------------------------------------------------ keys

    @Override
    public void onBackPressed() {
        if (gateShowing) {
            if (gateWeb.canGoBack()) gateWeb.goBack();
            else passGate();
            return;
        }
        if (azanBox != null) {
            stopAzan();
            return;
        }
        if (focused != null) {
            unfocus();
            return;
        }
        if (showBarBtn.getVisibility() == View.VISIBLE) {
            setBarVisible(true);
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (!gateShowing) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_CHANNEL_UP:
                case KeyEvent.KEYCODE_PAGE_DOWN:
                case KeyEvent.KEYCODE_MEDIA_NEXT:
                case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                    changeGroup(1);
                    return true;
                case KeyEvent.KEYCODE_CHANNEL_DOWN:
                case KeyEvent.KEYCODE_PAGE_UP:
                case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                case KeyEvent.KEYCODE_MEDIA_REWIND:
                    changeGroup(-1);
                    return true;
                case KeyEvent.KEYCODE_MENU:
                    setBarVisible(showBarBtn.getVisibility() == View.VISIBLE);
                    return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return -1;
    }

    // ================================================================== views

    /** Satu kotak kamera: WebView + label + lapisan sentuh. */
    class Tile extends FrameLayout {
        WebView web;
        final TextView label;
        final TextView status;
        final View touch;
        int cam = -1;
        String name = "";
        long challengeSince;

        Tile(Context c) {
            super(c);
            setBackgroundColor(Color.BLACK);
            web = makeWeb();
            addView(web, new LayoutParams(-1, -1));

            status = new TextView(c);
            status.setTextColor(0xFFB0BEC5);
            status.setTextSize(12);
            status.setGravity(Gravity.CENTER);
            status.setText("Memuat…");
            addView(status, new LayoutParams(-2, -2, Gravity.CENTER));

            label = new TextView(c);
            label.setTextColor(Color.WHITE);
            label.setTextSize(11);
            label.setSingleLine(true);
            label.setBackgroundColor(0x99000000);
            label.setPadding(dp(5), dp(1), dp(5), dp(1));
            addView(label, new LayoutParams(-2, -2, Gravity.LEFT | Gravity.BOTTOM));

            touch = new View(c);
            touch.setFocusable(true);
            touch.setClickable(true);
            StateListDrawable st = new StateListDrawable();
            GradientDrawable fb = new GradientDrawable();
            fb.setColor(Color.TRANSPARENT);
            fb.setStroke(dp(3), 0xFF2E9BFF);
            st.addState(new int[]{android.R.attr.state_focused}, fb);
            st.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
            touch.setBackground(st);
            touch.setOnClickListener(v -> toggleFocus(this));
            touch.setOnLongClickListener(v -> {
                reload();
                return true;
            });
            final GestureDetector gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(MotionEvent e) {
                    return true;
                }

                @Override
                public boolean onSingleTapConfirmed(MotionEvent e) {
                    toggleFocus(Tile.this);
                    return true;
                }

                @Override
                public void onLongPress(MotionEvent e) {
                    reload();
                }

                @Override
                public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                    if (e1 == null || focused != null) return false;
                    float dx = e2.getX() - e1.getX(), dy = e2.getY() - e1.getY();
                    if (Math.abs(dx) > dp(60) && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                        changeGroup(dx < 0 ? 1 : -1);
                        return true;
                    }
                    return false;
                }
            });
            touch.setOnTouchListener((v, e) -> gd.onTouchEvent(e));
            addView(touch, new LayoutParams(-1, -1));
        }

        WebView makeWeb() {
            WebView w = newWeb(false);
            w.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                    return !allowedUrl(r.getUrl());
                }

                @SuppressWarnings("deprecation")
                @Override
                public boolean shouldOverrideUrlLoading(WebView v, String url) {
                    return !allowedUrl(Uri.parse(url));
                }

                @Override
                public void onPageFinished(WebView v, String url) {
                    if (url == null || url.startsWith("about:")) return;
                    v.evaluateJavascript(JS_FIT, null);
                    status.setVisibility(View.GONE);
                }

                @Override
                public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                    if (r.isForMainFrame()) {
                        status.setText("Gagal memuat. Tekan lama untuk coba lagi.");
                        status.setVisibility(View.VISIBLE);
                        // coba lagi otomatis
                        final int want = cam;
                        h.postDelayed(() -> {
                            if (cam == want && want >= 0 && getVisibility() == View.VISIBLE) reload();
                        }, 15000);
                    }
                }

                @Override
                public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                    // renderer WebView mati (kehabisan memori): buat ulang kotak ini saja
                    h.post(() -> recreateWeb());
                    return true;
                }
            });
            return w;
        }

        void recreateWeb() {
            removeView(web);
            try {
                web.destroy();
            } catch (Throwable ignored) {
            }
            web = makeWeb();
            addView(web, 0, new LayoutParams(-1, -1));
            if (cam >= 0) {
                int c = cam;
                cam = -1;
                load(c, name);
            }
        }

        void load(int camId, String nm) {
            if (getVisibility() == View.GONE) return;
            cam = camId;
            name = nm;
            challengeSince = 0;
            label.setText("Cam " + camId + " · " + nm);
            status.setText("Memuat " + nm + "…");
            status.setVisibility(View.VISIBLE);
            web.loadUrl(BASE + "/stream/" + camId);
        }

        void reload() {
            if (cam < 0) return;
            Toast.makeText(getContext(), "Muat ulang " + name, Toast.LENGTH_SHORT).show();
            load(cam, name);
        }

        void unload() {
            if (cam < 0) return;
            cam = -1;
            web.stopLoading();
            web.loadUrl("about:blank");
            web.onPause();
        }
    }

    /** Menyusun kotak kamera dalam grid yang paling pas dengan ukuran layar (tegak maupun mendatar). */
    class GridLayer extends ViewGroup {
        int cols = 1, cellW, cellH;

        GridLayer(Context c) {
            super(c);
            setBackgroundColor(Color.BLACK);
        }

        List<View> shown() {
            List<View> l = new ArrayList<>();
            if (focused != null) {
                l.add(focused);
                return l;
            }
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (v.getVisibility() == View.VISIBLE) l.add(v);
            }
            return l;
        }

        @Override
        protected void onMeasure(int ws, int hs) {
            int W = MeasureSpec.getSize(ws), H = MeasureSpec.getSize(hs);
            setMeasuredDimension(W, H);
            List<View> l = shown();
            int n = l.size();
            if (n == 0 || W == 0 || H == 0) return;
            double bestScore = -1;
            int bestC = 1;
            for (int c = 1; c <= n; c++) {
                int r = (int) Math.ceil(n / (double) c);
                double cw = W / (double) c, ch = H / (double) r;
                double vw = Math.min(cw, ch * VIDEO_ASPECT);
                double vh = vw / VIDEO_ASPECT;
                double score = vw * vh * n - (c * r - n) * 1.0; // utamakan luas video, lalu sedikit kotak kosong
                if (score > bestScore + 0.5) {
                    bestScore = score;
                    bestC = c;
                }
            }
            cols = bestC;
            int rows = (int) Math.ceil(n / (double) cols);
            cellW = W / cols;
            cellH = H / rows;
            for (View v : l) {
                v.measure(MeasureSpec.makeMeasureSpec(cellW, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(cellH, MeasureSpec.EXACTLY));
            }
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            List<View> list = shown();
            int n = list.size();
            if (n == 0) return;
            int W = r - l;
            int rows = (int) Math.ceil(n / (double) cols);
            for (int i = 0; i < n; i++) {
                int row = i / cols, col = i % cols;
                int inRow = (row == rows - 1) ? n - row * cols : cols;
                int offX = (W - inRow * cellW) / 2; // baris terakhir yang tidak penuh diletakkan di tengah
                int x = offX + col * cellW, y = row * cellH;
                list.get(i).layout(x, y, x + cellW, y + cellH);
            }
        }
    }
}
