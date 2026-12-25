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
import android.webkit.WebResourceResponse;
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
    /** Server CCTV Kab. OKU, juga di balik Cloudflare: stream HLS-nya baru bisa diambil setelah lolos cek di WebView. */
    static final String OKU_BASE = "https://cctv.okukab.go.id";
    /** Situs yang sedang diverifikasi di layar gate (BASE atau OKU_BASE). */
    String gateBase = BASE;
    /** OKU sudah lolos cek di sesi ini (situs bisa saja tidak memberi cookie cf_clearance). */
    boolean okuPassed;
    long okuGateAt;


    static final int[] GRID_OPTS = {1, 2, 4, 6, 8, 9, 10};
    static final int[] EDGE_OPTS = {0, 2, 3, 4, 5, 6, 8};
    static final int[] TOUR_OPTS = {0, 10, 20, 30, 60, 120, 300};
    static final String[] REGIONS = {"all", "B", "P", "T", "O"};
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

    /** Tiap 5 detik mengecilkan gambar kamera ke 64x36 dan menghitung porsi piksel yang gelap. */
    static final String JS_DARK = "(function(){if(window.__byaDark)return;window.__byaDark=1;"
            + "var c=document.createElement('canvas');c.width=64;c.height=36;var x=c.getContext('2d');"
            + "setInterval(function(){try{var best=null,ba=0,els=document.querySelectorAll('video,img,canvas');"
            + "for(var i=0;i<els.length;i++){var e=els[i];if(e===c)continue;"
            + "if(e.tagName==='VIDEO'&&(e.readyState<2||e.paused))continue;"
            + "var w=e.videoWidth||e.naturalWidth||e.width||0,h=e.videoHeight||e.naturalHeight||e.height||0;if(w*h>ba){ba=w*h;best=e}}"
            + "if(!best||ba<5000)return;x.drawImage(best,0,0,64,36);var d=x.getImageData(0,0,64,36).data,dk=0;"
            + "for(var j=0;j<d.length;j+=4){if(d[j]*.3+d[j+1]*.59+d[j+2]*.11<32)dk++}"
            + "TileBridge.frame(__ID__,dk/(d.length/4))}catch(e){}},5000)})();";

    final Handler h = new Handler(Looper.getMainLooper());
    SharedPreferences prefs;
    String ua;

    int perScreen = 4;
    int group = 0;
    List<CamList.Cam> all = new ArrayList<>();
    final java.util.Set<String> disabled = new java.util.HashSet<>();
    String region = "all";
    int tourSec = 0;
    boolean probing;
    int listGen;
    String playerHtml = "";
    int bundledCount;
    Button regionBtn, tourBtn, edgeBtn, darkBtn;
    boolean hideDark = true;
    /** id kamera -> sampai kapan disembunyikan karena gambarnya hitam (dicek ulang setelah itu). */
    final java.util.Map<String, Long> darkUntil = new java.util.HashMap<>();
    static final long DARK_HIDE_MS = 10 * 60 * 1000L;
    int edgePct;
    TextView emptyText, tourLabel;
    View tourProg;

    FrameLayout root;
    LinearLayout bar;
    TextView groupLabel;
    Button gridBtn;
    TextView showBarBtn;
    GridLayer grid;
    final List<Tile> tiles = new ArrayList<>();
    Tile focused;

    FrameLayout gate;
    CursorLayout gateCursor;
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

    // video liga (mode tur, 6 per layar): kotak kiri atas memutar 5 video terbaru tiap channel YouTube, bergiliran lalu mengulang
    static final String[][] LIGA = {{"Premier League", "UCG5qGWdu8nIRZqJ_GgDwQ-w"},
            {"Bundesliga", "UC6UL29enLNe4mqwTfAyeNuw"}, {"LaLiga", "UCTv-XvfzLX3i4IGWAm4sbmA"}};
    static final int LIGA_N = 5;
    boolean ligaOn, ligaSound;
    Button ligaBtn;
    FrameLayout ligaBox;
    WebView ligaWeb;
    TextView ligaTitle;
    int ligaCh, ligaK, ligaFail, ligaSkip, ligaGen, ligaCrash, ligaEmbedFail;
    /** video ini diputar lewat halaman m.youtube.com karena pemutar embed menolak */
    boolean ligaWatch;
    /** jeda sebelum video liga dimulai lagi setelah renderer WebView mati (kehabisan memori) */
    long ligaHoldUntil;
    List<String> ligaIds = new ArrayList<>();

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("cctv", MODE_PRIVATE);
        perScreen = prefs.getInt("perScreen", 4);
        if (indexOf(GRID_OPTS, perScreen) < 0) perScreen = 4;
        for (String id : prefs.getString("disabled", "").split(",")) if (!id.isEmpty()) disabled.add(id);
        region = prefs.getString("region", "all");
        if (indexOf(REGIONS, region) < 0) region = "all";
        tourSec = prefs.getInt("tourSec", 0);
        hideDark = prefs.getBoolean("hideDark", true);
        // TV sering memotong tepi gambar (overscan): beri jarak aman otomatis di TV
        boolean tv = false;
        try {
            android.app.UiModeManager um = (android.app.UiModeManager) getSystemService(UI_MODE_SERVICE);
            tv = um != null && um.getCurrentModeType() == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION;
        } catch (Throwable ignored) {
        }
        if (!tv) tv = getPackageManager().hasSystemFeature("android.software.leanback");
        edgePct = prefs.getInt("edgePct", tv ? 4 : 0);
        playerHtml = readAsset("player.html");
        // daftar kamera: salinan terakhir dari web, atau salinan bawaan aplikasi
        // pakai daftar yang paling lengkap: salinan web tersimpan atau salinan bawaan aplikasi
        List<CamList.Cam> bundled = CamList.parse(readAsset("web_index.html"));
        bundledCount = bundled.size();
        all = CamList.parse(prefs.getString("webSrc", null));
        if (all.size() < bundledCount) all = bundled;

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

        if (loggedIn()) startApp();
        else showLogin();
    }

    boolean started;

    void startApp() {
        if (started) return;
        started = true;
        if (!ensureGate()) showGroup(true);
        refreshCams();
        h.postDelayed(watchdog, 3000);
        if (tourSec > 0) startTour();
    }

    String tourText() {
        return tourSec < 60 ? tourSec + " dtk" : (tourSec / 60) + " mnt";
    }

    // ------------------------------------------------------------------ login

    /** SHA-256 dari "cctv-bya:" + nama pengguna + ":" + kata sandi. Teks aslinya tidak disimpan di aplikasi. */
    static final String LOGIN_HASH = "de4c5948507e1b336e5052d12e8433682370ead9ffcf9019a8d29d8536a207cd";
    static final long REMEMBER_MS = 3L * 24 * 60 * 60 * 1000; // ingat 3 hari
    FrameLayout loginBox;

    static String sha256(String t) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(t.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte x : d) sb.append(String.format("%02x", x & 0xff));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    boolean loggedIn() {
        long until = prefs.getLong("authUntil", 0);
        long now = System.currentTimeMillis();
        return LOGIN_HASH.equals(prefs.getString("authHash", "")) && now < until && until - now <= REMEMBER_MS;
    }

    void showLogin() {
        loginBox = new FrameLayout(this);
        loginBox.setBackgroundColor(0xFF0D1117);
        loginBox.setClickable(true);

        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(24), dp(20), dp(24), dp(20));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF161B22);
        bg.setCornerRadius(dp(12));
        f.setBackground(bg);

        TextView t = new TextView(this);
        t.setText("CCTV SUMSEL");
        t.setTextColor(Color.WHITE);
        t.setTextSize(20);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        f.addView(t);
        TextView sub = new TextView(this);
        sub.setText("Masuk untuk melanjutkan");
        sub.setTextColor(0xFF90A4AE);
        sub.setPadding(0, dp(2), 0, dp(14));
        f.addView(sub);

        final android.widget.EditText user = field("Nama pengguna", false);
        final android.widget.EditText pass = field("Kata sandi", true);
        f.addView(user);
        f.addView(pass);

        final android.widget.CheckBox ingat = new android.widget.CheckBox(this);
        ingat.setText("Ingat saya selama 3 hari");
        ingat.setTextColor(0xFFCFD8DC);
        ingat.setChecked(true);
        f.addView(ingat);

        final TextView err = new TextView(this);
        err.setTextColor(0xFFFF6B6B);
        err.setPadding(0, dp(4), 0, dp(4));
        f.addView(err);

        Button masuk = btn("Masuk", v -> {
            String h1 = sha256("cctv-bya:" + user.getText().toString().trim() + ":" + pass.getText().toString());
            if (LOGIN_HASH.equals(h1)) {
                if (ingat.isChecked()) {
                    prefs.edit().putString("authHash", h1).putLong("authUntil", System.currentTimeMillis() + REMEMBER_MS).apply();
                } else {
                    prefs.edit().remove("authHash").remove("authUntil").apply();
                }
                android.view.inputmethod.InputMethodManager im =
                        (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (im != null) im.hideSoftInputFromWindow(pass.getWindowToken(), 0);
                root.removeView(loginBox);
                loginBox = null;
                hideSystemUi();
                startApp();
            } else {
                err.setText("Nama pengguna atau kata sandi salah.");
                pass.setText("");
                pass.requestFocus();
            }
        });
        masuk.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(44)));
        f.addView(masuk);
        pass.setOnEditorActionListener((v, a, e) -> {
            masuk.performClick();
            return true;
        });

        android.widget.ScrollView sc = new android.widget.ScrollView(this);
        sc.setFillViewport(true);
        FrameLayout center = new FrameLayout(this);
        center.addView(f, new FrameLayout.LayoutParams(Math.min(dp(380), getResources().getDisplayMetrics().widthPixels - dp(32)), -2, Gravity.CENTER));
        sc.addView(center, new FrameLayout.LayoutParams(-1, -1));
        loginBox.addView(sc, new FrameLayout.LayoutParams(-1, -1));
        root.addView(loginBox, new FrameLayout.LayoutParams(-1, -1));
        user.requestFocus();
    }

    android.widget.EditText field(String hint, boolean password) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(0xFF607D8B);
        e.setInputType(password
                ? android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                : android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        e.setImeOptions(password ? android.view.inputmethod.EditorInfo.IME_ACTION_DONE : android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF0D1117);
        bg.setStroke(dp(1), 0xFF30363D);
        bg.setCornerRadius(dp(8));
        e.setBackground(bg);
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, dp(10));
        e.setLayoutParams(lp);
        return e;
    }

    // ------------------------------------------------------------------ foto / video ke WhatsApp

    static final int REQ_CAPTURE = 901;
    static final int VIDEO_SECONDS = 6;
    boolean captureVideo, capturing, barWasVisible;

    /** Android meminta izin "rekam layar" setiap kali; setelah diizinkan, layar multi-view ditangkap apa adanya. */
    void requestCapture(boolean video) {
        if (capturing) return;
        captureVideo = video;
        try {
            android.media.projection.MediaProjectionManager mpm =
                    (android.media.projection.MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE);
        } catch (Throwable e) {
            Toast.makeText(this, "Perangkat ini tidak mendukung rekam layar.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_CAPTURE) return;
        if (res != RESULT_OK || data == null) {
            Toast.makeText(this, "Izin rekam layar dibatalkan.", Toast.LENGTH_SHORT).show();
            return;
        }
        capturing = true;
        // sembunyikan menu supaya hasil hanya berisi kamera + pita info
        View barHolder = (View) bar.getParent();
        barWasVisible = barHolder.getVisibility() == View.VISIBLE;
        barHolder.setVisibility(View.GONE);
        showBarBtn.setVisibility(View.GONE);
        CaptureService.callback = (f, video, err) -> {
            capturing = false;
            ((View) bar.getParent()).setVisibility(barWasVisible ? View.VISIBLE : View.GONE);
            showBarBtn.setVisibility(barWasVisible ? View.GONE : View.VISIBLE);
            if (err != null || f == null) {
                Toast.makeText(this, err != null ? err : "Gagal menangkap layar.", Toast.LENGTH_LONG).show();
            } else {
                shareFile(f, video);
            }
        };
        Intent si = new Intent(this, CaptureService.class)
                .putExtra(CaptureService.EXTRA_CODE, res)
                .putExtra(CaptureService.EXTRA_DATA, data)
                .putExtra(CaptureService.EXTRA_VIDEO, captureVideo)
                .putExtra(CaptureService.EXTRA_SECONDS, VIDEO_SECONDS);
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(si);
            else startService(si);
        } catch (Throwable e) {
            CaptureService.callback.onCaptured(null, captureVideo, "Gagal memulai rekam layar: " + e.getMessage());
        }
    }

    String caption() {
        int n = active().size();
        int groups = Math.max(1, (int) Math.ceil(n / (double) cps()));
        java.text.SimpleDateFormat df = new java.text.SimpleDateFormat("EEEE, d MMMM yyyy HH.mm", new java.util.Locale("id", "ID"));
        df.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Jakarta"));
        return "CCTV SUMSEL · " + regionName() + " · Grup " + (group + 1) + "/" + groups + " · " + df.format(new java.util.Date()) + " WIB";
    }

    void shareFile(java.io.File f, boolean video) {
        try {
            Uri u = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".files", f);
            Intent s = new Intent(Intent.ACTION_SEND);
            s.setType(video ? "video/mp4" : "image/jpeg");
            s.putExtra(Intent.EXTRA_STREAM, u);
            s.putExtra(Intent.EXTRA_TEXT, caption());
            s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            for (String pkg : new String[]{"com.whatsapp", "com.whatsapp.w4b"}) {
                Intent t = new Intent(s).setPackage(pkg);
                if (t.resolveActivity(getPackageManager()) != null) {
                    startActivity(t);
                    return;
                }
            }
            // WhatsApp tidak ada (mis. di TV): pilih aplikasi lain
            startActivity(Intent.createChooser(s, "Bagikan " + (video ? "video" : "foto")));
        } catch (Throwable e) {
            Toast.makeText(this, "Gagal membagikan: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    void logout() {
        prefs.edit().remove("authHash").remove("authUntil").apply();
        Toast.makeText(this, "Sudah keluar. Login diminta lagi saat aplikasi dibuka.", Toast.LENGTH_LONG).show();
        finish();
    }

    @Override
    protected void onPause() {
        super.onPause();
        paused = true;
        for (Tile t : tiles) t.web.onPause();
        if (gateWeb != null) gateWeb.onPause();
        if (info != null) info.onPause();
        ligaApply();
        if (ligaWeb != null) ligaWeb.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        paused = false;
        for (Tile t : tiles) if (t.getVisibility() == View.VISIBLE) t.web.onResume();
        if (gateWeb != null) gateWeb.onResume();
        if (info != null && infoOn) info.onResume();
        if (ligaWeb != null) ligaWeb.onResume();
        ligaApply();
        hideSystemUi();
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        for (Tile t : tiles) t.web.destroy();
        if (gateWeb != null) gateWeb.destroy();
        if (info != null) info.destroy();
        stopAzan();
        ligaStop();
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
        title.setText("CCTV SUMSEL");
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
        regionBtn = btn("", v -> cycleRegion());
        bar.addView(regionBtn);
        gridBtn = btn("", v -> cycleGrid());
        bar.addView(gridBtn);
        tourBtn = btn("", v -> cycleTour());
        bar.addView(tourBtn);
        ligaBtn = btn("", v -> toggleLiga());
        bar.addView(ligaBtn);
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
        darkBtn = btn("", v -> {
            hideDark = !hideDark;
            prefs.edit().putBoolean("hideDark", hideDark).apply();
            if (!hideDark) darkUntil.clear();
            updateLabels();
            showGroup(false);
        });
        bar.addView(darkBtn);
        bar.addView(btn("▶ Uji azan", v -> startAzan("(uji)")));
        edgeBtn = btn("", v -> {
            edgePct = EDGE_OPTS[(indexOf(EDGE_OPTS, edgePct) + 1) % EDGE_OPTS.length];
            prefs.edit().putInt("edgePct", edgePct).apply();
            applyEdge();
            Toast.makeText(this, "Jarak tepi layar " + edgePct + "%. Tekan lagi sampai semua tulisan terlihat utuh.", Toast.LENGTH_SHORT).show();
        });
        bar.addView(edgeBtn);
        bar.addView(btn("Verifikasi", v -> {
            if ("O".equals(region)) showGate("Verifikasi ulang Cloudflare CCTV OKU…", OKU_BASE);
            else showGate("Verifikasi ulang Cloudflare…");
        }));
        bar.addView(btn("📷 Foto ke WA", v -> requestCapture(false)));
        bar.addView(btn("🎥 Video 6 dtk ke WA", v -> requestCapture(true)));
        bar.addView(btn("⎋ Keluar akun", v -> logout()));
        bar.addView(btn("⛶ Layar penuh", v -> setBarVisible(false)));

        FrameLayout gridWrap = new FrameLayout(this);
        grid = new GridLayer(this);
        gridWrap.addView(grid, new FrameLayout.LayoutParams(-1, -1));
        buildLiga(); // anak pertama grid = kotak kiri atas
        emptyText = new TextView(this);
        emptyText.setTextColor(0xFFB0BEC5);
        emptyText.setTextSize(15);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setPadding(dp(20), 0, dp(20), 0);
        emptyText.setVisibility(View.GONE);
        gridWrap.addView(emptyText, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        tourProg = new View(this);
        tourProg.setBackgroundColor(0xFFFF2E7E);
        tourProg.setPivotX(0);
        tourProg.setVisibility(View.GONE);
        gridWrap.addView(tourProg, new FrameLayout.LayoutParams(-1, dp(3), Gravity.TOP));
        tourLabel = new TextView(this);
        tourLabel.setTextColor(Color.WHITE);
        tourLabel.setTextSize(12);
        tourLabel.setTypeface(Typeface.DEFAULT_BOLD);
        tourLabel.setBackgroundColor(0xCCFF2E7E);
        tourLabel.setPadding(dp(6), dp(2), dp(6), dp(2));
        tourLabel.setVisibility(View.GONE);
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT);
        tl.setMargins(0, dp(3), 0, 0);
        gridWrap.addView(tourLabel, tl);
        col.addView(gridWrap, new LinearLayout.LayoutParams(-1, 0, 1f));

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
        applyEdge();
        updateLabels();
        setBarVisible(prefs.getBoolean("bar", true));
    }

    /** Jarak aman di keempat sisi layar (persen dari lebar/tinggi layar) agar tidak terpotong overscan TV. */
    void applyEdge() {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int px = Math.round(dm.widthPixels * edgePct / 100f);
        int py = Math.round(dm.heightPixels * edgePct / 100f);
        root.setPadding(px, py, px, py);
        if (edgeBtn != null) edgeBtn.setText("▣ Tepi layar: " + edgePct + "%");
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (root != null) root.post(this::applyEdge);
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
        int n = active().size();
        int groups = Math.max(1, (int) Math.ceil(n / (double) cps()));
        if (group >= groups) group = 0;
        groupLabel.setText("Grup " + (group + 1) + "/" + groups);
        gridBtn.setText("▦ " + perScreen + " per layar");
        if (regionBtn != null) regionBtn.setText("📍 " + regionName());
        if (tourBtn != null) tourBtn.setText(tourSec > 0 ? "■ Tur: " + tourText() : "▶ Mode tur");
        if (tourLabel != null) {
            tourLabel.setText("▶ TUR · " + regionName() + " · Grup " + (group + 1) + "/" + groups);
            tourLabel.setVisibility(tourSec > 0 ? View.VISIBLE : View.GONE);
        }
        if (infoBtn != null) infoBtn.setText("ℹ Info: " + (infoOn ? "Nyala" : "Mati"));
        if (darkBtn != null) darkBtn.setText("◼ Sembunyikan kamera hitam: " + (hideDark ? "Nyala" : "Mati"));
        if (azanBtn != null) azanBtn.setText("🕌 Azan: " + (azanOn ? "Nyala" : "Mati"));
        if (ligaBtn != null) ligaBtn.setText("⚽ Video liga: " + (ligaOn ? "Nyala" : "Mati"));
    }

    // ------------------------------------------------------------------ grid logic

    String regionName() {
        return "B".equals(region) ? "Kab. Banyuasin" : "P".equals(region) ? "Kota Palembang" : "T".equals(region) ? "Jalan Tol" : "O".equals(region) ? "Kab. OKU" : "Semua wilayah";
    }

    boolean inRegion(CamList.Cam c) {
        return "all".equals(region) || region.charAt(0) == c.reg;
    }

    /** Kamera yang tampil: sesuai wilayah, tidak dimatikan, dan (untuk Palembang) sedang online seperti di web. */
    List<CamList.Cam> active() {
        List<CamList.Cam> a = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (CamList.Cam c : all) {
            if (!inRegion(c) || disabled.contains(c.id) || c.status != 1) continue;
            Long du = darkUntil.get(c.id);
            if (hideDark && du != null && du > now) continue; // gambar hitam/kosong: disembunyikan sementara
            a.add(c);
        }
        return a;
    }

    boolean needsBya() {
        if ("P".equals(region) || "T".equals(region) || "O".equals(region)) return false;
        for (CamList.Cam c : all) if (c.reg == 'B' && !disabled.contains(c.id)) return true;
        return false;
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
        List<CamList.Cam> act = active();
        updateLabels();
        final int cps = cps();
        int start = group * cps;
        int delay = 0;
        for (int i = 0; i < Math.max(cps, tiles.size()); i++) {
            int idx = start + i;
            if (i < cps && idx < act.size()) {
                Tile t = tile(i);
                t.setVisibility(View.VISIBLE);
                if (!paused) t.web.onResume();
                final CamList.Cam c = act.get(idx);
                if (forceReload || t.cam == null || !t.cam.id.equals(c.id)) {
                    t.cam = null; // tandai belum dimuat
                    t.pending = c;
                    // muat bertahap agar server tidak dibanjiri permintaan sekaligus
                    h.postDelayed(() -> {
                        if (t.pending == c) t.load(c);
                    }, delay);
                    delay += 300;
                }
            } else if (i < tiles.size()) {
                Tile t = tiles.get(i);
                t.unload();
                t.setVisibility(View.GONE);
            }
        }
        if (act.isEmpty()) {
            boolean waitP = false;
            for (CamList.Cam c : all) if (inRegion(c) && c.reg != 'B' && c.reg != 'O' && c.status == 0) waitP = true;
            emptyText.setText(waitP || probing ? "Memeriksa kamera Kota Palembang yang sedang online…"
                    : "Tidak ada kamera yang bisa ditampilkan.\nCoba ganti wilayah, tekan ⟳ Muat ulang, atau buka Pilih kamera.");
            emptyText.setVisibility(View.VISIBLE);
        } else {
            emptyText.setVisibility(View.GONE);
        }
        ligaSync();
        grid.requestLayout();
    }

    void cycleRegion() {
        region = REGIONS[(indexOf(REGIONS, region) + 1) % REGIONS.length];
        prefs.edit().putString("region", region).apply();
        group = 0;
        if (!ensureGate()) showGroup(false);
        restartTourTimer();
    }

    // ------------------------------------------------------------------ daftar kamera dari web + cek online

    String readAsset(String name) {
        try {
            java.io.InputStream in = getAssets().open(name);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            return out.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    /** Ambil daftar kamera terbaru dari web, lalu cek kamera Palembang mana yang online (8 sekaligus, seperti web). */
    void refreshCams() {
        if (probing) return;
        probing = true;
        final int gen = ++listGen;
        new Thread(() -> {
            try {
                String html = CamList.httpGet(CamList.WEB_SRC, 10000, 2 * 1024 * 1024);
                final List<CamList.Cam> fresh = CamList.parse(html);
                if (fresh.size() > 5 && fresh.size() >= bundledCount) {
                    prefs.edit().putString("webSrc", html).apply();
                    // pertahankan status online yang sudah diketahui
                    java.util.Map<String, Integer> st = new java.util.HashMap<>();
                    for (CamList.Cam c : all) st.put(c.id, c.status);
                    for (CamList.Cam c : fresh) if (c.reg != 'B' && st.containsKey(c.id)) c.status = st.get(c.id);
                    runOnUiThread(() -> {
                        all = fresh;
                        updateLabels();
                    });
                    Thread.sleep(300);
                }
            } catch (Throwable ignored) {
            }
            final List<CamList.Cam> list = all;
            final java.util.concurrent.ConcurrentLinkedQueue<CamList.Cam> q = new java.util.concurrent.ConcurrentLinkedQueue<>();
            for (CamList.Cam c : list) if (c.reg != 'B' && c.reg != 'O') q.add(c);
            Thread[] ws = new Thread[8];
            for (int i = 0; i < ws.length; i++) {
                ws[i] = new Thread(() -> {
                    CamList.Cam c;
                    while ((c = q.poll()) != null) CamList.probe(c);
                });
                ws[i].start();
            }
            for (Thread w : ws) {
                try {
                    w.join();
                } catch (InterruptedException ignored) {
                }
            }
            runOnUiThread(() -> {
                probing = false;
                if (gen != listGen || isFinishing()) return;
                int on = 0, off = 0;
                for (CamList.Cam c : all) if (c.reg != 'B' && c.reg != 'O') { if (c.status == 1) on++; else off++; }
                if (!"B".equals(region) && on + off > 0)
                    Toast.makeText(this, "Palembang & tol: " + on + " kamera online, " + off + " offline", Toast.LENGTH_SHORT).show();
                if (!gateShowing) showGroup(false);
            });
        }).start();
    }

    // ------------------------------------------------------------------ mode tur

    void cycleTour() {
        tourSec = TOUR_OPTS[(indexOf(TOUR_OPTS, tourSec) + 1) % TOUR_OPTS.length];
        prefs.edit().putInt("tourSec", tourSec).apply();
        if (tourSec > 0) {
            startTour();
            Toast.makeText(this, "Mode tur: grup kamera berganti tiap " + tourText(), Toast.LENGTH_SHORT).show();
        } else stopTour();
        updateLabels();
        if (ligaOn) {
            group = 0;
            showGroup(false);
        }
    }

    final Runnable tourStep = new Runnable() {
        @Override
        public void run() {
            if (tourSec <= 0) return;
            // jangan berganti saat kamera sedang diperbesar, saat verifikasi, atau saat azan
            if (focused == null && !gateShowing && azanBox == null && !paused) {
                int n = active().size();
                int groups = Math.max(1, (int) Math.ceil(n / (double) cps()));
                if (groups > 1) changeGroup(1);
            }
            restartTourTimer();
        }
    };

    void startTour() {
        restartTourTimer();
        updateLabels();
    }

    void restartTourTimer() {
        h.removeCallbacks(tourStep);
        tourProg.animate().cancel();
        if (tourSec <= 0) {
            tourProg.setVisibility(View.GONE);
            return;
        }
        tourProg.setVisibility(View.VISIBLE);
        tourProg.setScaleX(0f);
        tourProg.animate().scaleX(1f).setDuration(tourSec * 1000L).setInterpolator(new android.view.animation.LinearInterpolator()).start();
        h.postDelayed(tourStep, tourSec * 1000L);
    }

    void stopTour() {
        tourSec = 0;
        restartTourTimer();
        updateLabels();
    }

    void changeGroup(int d) {
        int n = active().size();
        int groups = Math.max(1, (int) Math.ceil(n / (double) cps()));
        group = ((group + d) % groups + groups) % groups;
        showGroup(false);
        if (tourSec > 0 && d != 0) restartTourTimer();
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
        if (!"B".equals(region)) refreshCams();
    }

    void chooseCams() {
        final List<CamList.Cam> list = new ArrayList<>();
        for (CamList.Cam c : all) if (inRegion(c)) list.add(c);
        String[] names = new String[list.size()];
        final boolean[] tmp = new boolean[list.size()];
        for (int i = 0; i < names.length; i++) {
            CamList.Cam c = list.get(i);
            names[i] = c.label() + (c.status == -1 ? "  (offline)" : c.status == 0 ? "  (dicek…)" : "");
            tmp[i] = !disabled.contains(c.id);
        }
        new AlertDialog.Builder(this)
                .setTitle("Kamera " + regionName())
                .setMultiChoiceItems(names, tmp, (d, which, checked) -> tmp[which] = checked)
                .setPositiveButton("Simpan", (d, w) -> {
                    for (int i = 0; i < tmp.length; i++) {
                        if (tmp[i]) disabled.remove(list.get(i).id);
                        else disabled.add(list.get(i).id);
                    }
                    saveDisabled();
                    group = 0;
                    showGroup(false);
                })
                .setNeutralButton("Semua", (d, w) -> {
                    for (CamList.Cam c : list) disabled.remove(c.id);
                    saveDisabled();
                    group = 0;
                    showGroup(false);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    void saveDisabled() {
        StringBuilder sb = new StringBuilder();
        for (String id : disabled) sb.append(id).append(',');
        prefs.edit().putString("disabled", sb.toString()).apply();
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
            ligaSync();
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
        ligaSync();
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

    /** hls.js dibawa di dalam aplikasi (tidak perlu unduh dari CDN). */
    WebResourceResponse assetResponse(Uri u) {
        if (u == null || !"appassets.androidplatform.net".equals(u.getHost())) return null;
        String path = u.getPath();
        if (!"/hls.min.js".equals(path)) return null;
        try {
            return new WebResourceResponse("application/javascript", "UTF-8", getAssets().open("hls.min.js"));
        } catch (Exception e) {
            return null;
        }
    }

    static String jsString(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char ch : s.toCharArray()) {
            if (ch == '"' || ch == '\\') b.append('\\').append(ch);
            else if (ch < 32 || ch == '<' || ch == '>') b.append(String.format("\\u%04x", (int) ch));
            else b.append(ch);
        }
        return b.append('"').toString();
    }

    static boolean allowedUrl(Uri u) {
        String sc = u.getScheme();
        return "http".equals(sc) || "https".equals(sc) || "about".equals(sc) || "blob".equals(sc) || "data".equals(sc);
    }

    boolean hasClearance() {
        return hasClearance(BASE);
    }

    boolean hasClearance(String base) {
        String c = CookieManager.getInstance().getCookie(base);
        return c != null && c.contains("cf_clearance=");
    }

    boolean needsOku() {
        if (!"all".equals(region) && !"O".equals(region)) return false;
        for (CamList.Cam c : all) if (c.reg == 'O' && !disabled.contains(c.id)) return true;
        return false;
    }

    /** Tampilkan layar verifikasi Cloudflare bila masih diperlukan (Banyuasin dulu, lalu OKU). true bila layar itu tampil. */
    boolean ensureGate() {
        if (gateShowing) return true;
        if (needsBya() && !hasClearance()) {
            showGate("Menyiapkan koneksi ke CCTV Banyuasin…", BASE);
            return true;
        }
        if (needsOku() && !okuPassed && !hasClearance(OKU_BASE)) {
            showGate("Menyiapkan koneksi ke CCTV Kab. OKU…", OKU_BASE);
            return true;
        }
        return false;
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
        hint.setText("Bila muncul kotak \"Verify you are human\", ketuk kotaknya sekali (di TV/box: tekan tombol panah remote untuk memunculkan kursor, arahkan ke kotak, lalu tekan OK). Setelah lolos, semua kamera tampil otomatis dan tidak perlu verifikasi lagi selama cookie masih berlaku.");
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
                if (url != null && url.startsWith(gateBase)) gateLoaded = true;
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) gateInfo.setText("Gagal terhubung ke cctv.banyuasinkab.go.id. Periksa internet, lalu tekan Verifikasi lagi.");
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                // renderer mati (kehabisan memori): WebView ini tidak boleh dipakai lagi, ganti dengan yang baru
                if (v == gateWeb) {
                    ViewGroup p = (ViewGroup) v.getParent();
                    int idx = p != null ? p.indexOfChild(v) : -1;
                    ViewGroup.LayoutParams lp = v.getLayoutParams();
                    if (p != null) p.removeView(v);
                    try { v.destroy(); } catch (Throwable ignored) { }
                    WebViewClient self = this;
                    gateWeb = newWeb(true);
                    gateWeb.setWebViewClient(self);
                    if (p != null) p.addView(gateWeb, idx, lp);
                    if (gateCursor != null) gateCursor.setTarget(gateWeb);
                    if (gateShowing) gateWeb.loadUrl(gateBase);
                }
                return true;
            }
        });
        // Remote TV: panah menggerakkan kursor, OK = ketuk (untuk kotak centang Cloudflare)
        gateCursor = new CursorLayout(this);
        gateCursor.addView(gateWeb, new FrameLayout.LayoutParams(-1, -1));
        gateCursor.setTarget(gateWeb);
        gateCursor.setListener(new CursorLayout.Listener() {
            @Override
            public void onLongPressOk() {
                gateCursor.click();
            }

            @Override
            public void onCursorShown() {
                gateInfo.setText("Remote: tombol panah menggerakkan kursor, OK untuk mengklik kotak centang.");
            }
        });
        col.addView(gateCursor, new LinearLayout.LayoutParams(-1, 0, 1f));

        root.addView(gate, new FrameLayout.LayoutParams(-1, -1));
    }

    void showGate(String msg) {
        showGate(msg, BASE);
    }

    void showGate(String msg, String base) {
        if (gateShowing) return;
        gateBase = base;
        if (OKU_BASE.equals(base)) okuGateAt = System.currentTimeMillis();
        gateShowing = true;
        gateLoaded = false;
        gateStarted = System.currentTimeMillis();
        gateInfo.setText(msg);
        gate.setVisibility(View.VISIBLE);
        gate.bringToFront();
        // jeda kamera di belakang supaya tidak ikut memicu cek Cloudflare berulang-ulang
        for (Tile t : tiles) t.web.onPause();
        String url = null;
        if (OKU_BASE.equals(base)) url = OKU_BASE + "/";
        if (url == null) for (CamList.Cam c : active()) if (c.reg == 'B' && c.page == null) { url = c.url; break; }
        if (url == null) for (CamList.Cam c : all) if (c.reg == 'B' && c.page == null) { url = c.url; break; }
        if (url == null) url = BASE + "/stream/1";
        gateWeb.onResume();
        gateWeb.loadUrl(url);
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
        if (OKU_BASE.equals(gateBase)) okuPassed = true;
        if (!OKU_BASE.equals(gateBase) && needsOku() && !okuPassed && !hasClearance(OKU_BASE)) {
            h.post(() -> showGate("Menyiapkan koneksi ke CCTV Kab. OKU…", OKU_BASE));
            return;
        }
        restartTourTimer();
        Toast.makeText(this, "Terhubung. Memuat kamera…", Toast.LENGTH_SHORT).show();
        showGroup(true);
    }

    /** Memeriksa kamera di grid: bila tertahan di halaman cek Cloudflare, tampilkan layar verifikasi. */
    final Runnable watchdog = new Runnable() {
        @Override
        public void run() {
            if (!gateShowing && !paused) {
                for (final Tile t : tiles) {
                    // OKU: stream gagal terus (biasanya diblokir Cloudflare) -> verifikasi ulang, paling sering tiap 2 menit
                    if (t.getVisibility() == View.VISIBLE && t.cam != null && t.cam.reg == 'O') {
                        t.web.evaluateJavascript("(typeof retry!=='undefined'&&retry>=2)", v -> {
                            if (!"true".equals(v) || t.cam == null || t.cam.reg != 'O') { t.challengeSince = 0; return; }
                            if (t.challengeSince == 0) t.challengeSince = System.currentTimeMillis();
                            else if (System.currentTimeMillis() - t.challengeSince > 12000 && !gateShowing
                                    && System.currentTimeMillis() - okuGateAt > 120000) {
                                showGate("CCTV OKU meminta verifikasi Cloudflare…", OKU_BASE);
                            }
                        });
                        continue;
                    }
                    if (t.getVisibility() != View.VISIBLE || t.cam == null || t.cam.reg != 'B') continue;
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

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                // renderer mati (kehabisan memori): ganti pita info dengan WebView baru
                if (v == info) {
                    ViewGroup p = (ViewGroup) v.getParent();
                    int idx = p != null ? p.indexOfChild(v) : -1;
                    ViewGroup.LayoutParams lp = v.getLayoutParams();
                    if (p != null) p.removeView(v);
                    try { v.destroy(); } catch (Throwable ignored) { }
                    info = buildInfo();
                    info.setVisibility(infoOn ? View.VISIBLE : View.GONE);
                    if (!infoOn || paused) info.onPause();
                    if (p != null) p.addView(info, idx, lp);
                }
                return true;
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return openExternal(Uri.parse(url));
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
            + "var maxT=0,done=false;function fin(){if(done)return;done=true;try{AzanBridge.selesai()}catch(e){}}"
            + "setInterval(function(){if(done)return;var v=document.querySelector('video');if(!v)return;"
            + "try{v.loop=false;v.removeAttribute('loop')}catch(e){}"
            // selesai: video habis, atau video kembali ke awal (diulang / lanjut ke video lain)
            + "if(v.ended&&maxT>60){fin();return}"
            + "if(maxT>60&&v.currentTime<maxT-20){fin();return}"
            + "if(v.currentTime>maxT)maxT=v.currentTime;"
            + "try{if(v.muted)v.muted=false;if(v.volume<1)v.volume=1;if(v.paused&&!v.ended&&maxT<1)v.play().catch(function(){})}catch(e){}"
            + "},1000);})();";

    class AzanBridge {
        @JavascriptInterface
        public void selesai() {
            runOnUiThread(() -> stopAzan());
        }
    }

    /** Memutar video azan di kotak kamera pertama, seperti versi web. */
    @SuppressLint("AddJavascriptInterface")
    void startAzan(String nama) {
        if (!started) return;
        stopAzan();
        if (focused != null) unfocus();
        boolean diLiga = ligaBox != null && ligaBox.getVisibility() == View.VISIBLE;
        if (!diLiga && (tiles.isEmpty() || tiles.get(0).getVisibility() != View.VISIBLE)) {
            Toast.makeText(this, "🕌 Waktu " + nama, Toast.LENGTH_LONG).show();
            return;
        }
        // video liga kalah dengan azan: azan menutupi kotak kiri atas, video liga dijeda
        FrameLayout host = diLiga ? ligaBox : tiles.get(0);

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
                if (v == azanWeb) {
                    azanWeb = null;
                    ViewGroup p = (ViewGroup) v.getParent();
                    if (p != null) p.removeView(v);
                    try { v.destroy(); } catch (Throwable ignored) { }
                    stopAzan();
                }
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
        ligaApply();
        azanWeb.loadUrl("https://m.youtube.com/watch?v=" + AZAN_VIDEO);
        h.removeCallbacks(azanTimeout);
        h.postDelayed(azanTimeout, 3 * 60 * 1000 + 15000); // azan diputar sekali, paling lama ±3 menit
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
        ligaApply();
    }

    // ------------------------------------------------------------------ video liga

    /** Video liga dipakai bila tombolnya Nyala, mode tur berjalan, dan grid 6 per layar. */
    boolean ligaActive() {
        return ligaOn && tourSec > 0 && perScreen == 6;
    }

    /** Jumlah kamera per layar (satu kotak dipakai video liga bila aktif). */
    int cps() {
        return ligaActive() ? perScreen - 1 : perScreen;
    }

    static final String JS_LIGA = "(function(){if(window.__lgJs)return;window.__lgJs=1;"
            + "var maxT=0,done=false,ok=false;function fin(){if(done)return;done=true;try{LigaBridge.selesai()}catch(e){}}"
            + "setInterval(function(){if(done)return;var v=document.querySelector('video');if(!v)return;"
            + "try{var m=window.__lgMute!==false;if(v.muted!==m)v.muted=m;if(!m&&v.volume<1)v.volume=1;"
            + "if(window.__lgPlay===false){if(!v.paused)v.pause()}else if(v.paused&&!v.ended)v.play().catch(function(){})}catch(e){}"
            + "if(document.querySelector('.ad-showing,.ad-interrupting')){maxT=0;return}" // iklan: tunggu sampai video utama
            + "try{v.loop=false;v.removeAttribute('loop')}catch(e){}"
            + "if(v.ended&&maxT>5){fin();return}"
            + "if(maxT>30&&v.currentTime<maxT-20){fin();return}" // kembali ke awal / lanjut ke video lain
            + "if(v.currentTime>maxT)maxT=v.currentTime;"
            + "if(!ok&&v.currentTime>1){ok=true;try{LigaBridge.main()}catch(e){}}"
            + "},1000);})();";

    /** Halaman pemutar embed YouTube (IFrame API) untuk satu video. */
    static final String LIGA_HTML = "<!DOCTYPE html><html><head><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
            + "<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{position:fixed;inset:0;width:100%;height:100%}</style></head>"
            + "<body><div id=\"p\"></div><script>var pl,play=true,mute=true;"
            + "function ap(){if(!pl||!pl.getPlayerState)return;try{if(mute)pl.mute();else{pl.unMute();pl.setVolume(100)}"
            + "var s=pl.getPlayerState();if(!play){if(s==1||s==3)pl.pauseVideo()}else if(s==2||s==5||s==-1)pl.playVideo()}catch(e){}}"
            + "window.__set=function(p,m){play=p;mute=m;ap()};"
            + "function onYouTubeIframeAPIReady(){pl=new YT.Player('p',{width:'100%',height:'100%',videoId:'__VID__',"
            + "playerVars:{autoplay:1,mute:1,controls:0,rel:0,playsinline:1,modestbranding:1,iv_load_policy:3,fs:0},"
            + "events:{onReady:function(){ap()},onStateChange:function(e){if(e.data==1){try{LigaBridge.main()}catch(x){}}"
            + "if(e.data==0){try{LigaBridge.selesai()}catch(x){}}},onError:function(e){try{LigaBridge.gagal(e.data)}catch(x){}}}})}"
            + "setInterval(ap,1000);</script><script src=\"https://www.youtube.com/iframe_api\"></script></body></html>";

    class LigaBridge {
        final int gen;

        LigaBridge(int gen) {
            this.gen = gen;
        }

        @JavascriptInterface
        public void main() {
            runOnUiThread(() -> {
                if (gen != ligaGen) return;
                ligaFail = 0;
                ligaSkip = 0;
                if (!ligaWatch) ligaEmbedFail = 0;
                h.removeCallbacks(ligaStuck);
            });
        }

        @JavascriptInterface
        public void selesai() {
            runOnUiThread(() -> {
                if (gen == ligaGen) ligaNext();
            });
        }

        /** Pemutar embed menolak video ini: coba sekali lewat halaman m.youtube.com, kalau tetap gagal dilewati. */
        @JavascriptInterface
        public void gagal(final int code) {
            runOnUiThread(() -> {
                if (gen != ligaGen) return;
                if (!ligaWatch) {
                    ligaEmbedFail++;
                    ligaWatch = true;
                    ligaPlay();
                } else {
                    ligaSkip++;
                    ligaNext();
                }
            });
        }
    }

    void buildLiga() {
        ligaOn = prefs.getBoolean("liga", false);
        ligaSound = prefs.getBoolean("ligaSound", false);
        ligaBox = new FrameLayout(this);
        GradientDrawable border = new GradientDrawable();
        border.setColor(Color.BLACK);
        border.setStroke(dp(2), 0xFF3B82F6);
        ligaBox.setBackground(border);
        ligaBox.setPadding(dp(2), dp(2), dp(2), dp(2));
        ligaBox.setVisibility(View.GONE);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setBackgroundColor(0x99000000);
        head.setPadding(dp(8), dp(2), dp(2), dp(2));
        ligaTitle = new TextView(this);
        ligaTitle.setText("⚽ Video liga");
        ligaTitle.setTextColor(Color.WHITE);
        ligaTitle.setTypeface(Typeface.DEFAULT_BOLD);
        ligaTitle.setTextSize(13);
        ligaTitle.setSingleLine(true);
        ligaTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(ligaTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(btn("⏭", v -> {
            if (ligaWeb != null && !ligaIds.isEmpty()) ligaNext();
        }));
        ligaBox.addView(head, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        grid.addView(ligaBox);
    }

    void toggleLiga() {
        ligaOn = !ligaOn;
        prefs.edit().putBoolean("liga", ligaOn).apply();
        if (ligaOn) {
            if (perScreen != 6) {
                perScreen = 6;
                prefs.edit().putInt("perScreen", perScreen).apply();
            }
            if (tourSec <= 0) {
                tourSec = 20;
                prefs.edit().putInt("tourSec", tourSec).apply();
                startTour();
            }
            Toast.makeText(this, "Video liga: kotak kiri atas, 6 per layar, mode tur " + tourText(), Toast.LENGTH_SHORT).show();
        }
        group = 0;
        updateLabels();
        showGroup(false);
    }

    /** Menampilkan / menyembunyikan kotak video liga sesuai keadaan, lalu memulai atau menghentikan pemutarnya. */
    void ligaSync() {
        if (ligaBox == null) return;
        boolean act = started && ligaActive();
        boolean show = act && focused == null;
        ligaBox.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show && azanBox != null && azanBox.getParent() == ligaBox) stopAzan();
        if (act && ligaWeb == null && System.currentTimeMillis() >= ligaHoldUntil) ligaStart();
        else if (!act && ligaWeb != null) ligaStop();
        ligaApply();
    }

    /** Suara dan jeda: video liga berhenti saat azan, saat kamera diperbesar, atau saat aplikasi di latar belakang. */
    void ligaApply() {
        if (ligaWeb == null) return;
        boolean play = ligaBox.getVisibility() == View.VISIBLE && azanBox == null && !paused;
        ligaWeb.evaluateJavascript("window.__lgPlay=" + play + ";window.__lgMute=" + !ligaSound
                + ";if(window.__set)window.__set(" + play + "," + !ligaSound + ");", null);
    }

    @SuppressLint("AddJavascriptInterface")
    void ligaStart() {
        ligaWeb = newWeb(false);
        ligaWeb.setWebViewClient(new WebViewClient() {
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
                ligaApply();
                if (url != null && url.contains("youtube.com/watch")) {
                    v.evaluateJavascript(JS_FIT, null);
                    v.evaluateJavascript(JS_LIGA, null);
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                // renderer mati (biasanya kehabisan memori): buang WebView ini SEKARANG juga (jangan dipakai lagi),
                // tunggu sebentar sebelum memutar lagi; setelah 3 kali, video liga dihentikan sampai aplikasi dibuka ulang
                if (v != ligaWeb) return true;
                ligaGen++;
                h.removeCallbacks(ligaStuck);
                h.removeCallbacks(ligaRetry);
                ligaWeb = null;
                ViewGroup p = (ViewGroup) v.getParent();
                if (p != null) p.removeView(v);
                try { v.destroy(); } catch (Throwable ignored) { }
                ligaCrash++;
                if (ligaCrash >= 3) {
                    ligaHoldUntil = Long.MAX_VALUE;
                    ligaTitle.setText("⚽ Video liga dihentikan: memori perangkat tidak cukup");
                } else {
                    ligaHoldUntil = System.currentTimeMillis() + 20000;
                    ligaTitle.setText("⚽ Memuat ulang video liga…");
                    h.postDelayed(() -> ligaSync(), 21000);
                }
                return true;
            }
        });
        ligaBox.addView(ligaWeb, 0, new FrameLayout.LayoutParams(-1, -1));
        ligaLoadChannel();
    }

    void ligaStop() {
        ligaGen++;
        h.removeCallbacks(ligaStuck);
        h.removeCallbacks(ligaRetry);
        if (ligaWeb != null) {
            try {
                ligaWeb.stopLoading();
                ligaWeb.loadUrl("about:blank");
                ((ViewGroup) ligaWeb.getParent()).removeView(ligaWeb);
                ligaWeb.destroy();
            } catch (Throwable ignored) {
            }
            ligaWeb = null;
        }
    }

    /** Ambil 5 video terbaru channel dari feed YouTube (playlist UULF = video biasa tanpa Shorts; cadangan: feed channel). */
    void ligaLoadChannel() {
        final int gen = ++ligaGen;
        final String[] ch = LIGA[ligaCh];
        ligaIds = new ArrayList<>();
        ligaK = 0;
        ligaWatch = false;
        ligaTitle.setText("⚽ " + ch[0] + " · memuat…");
        new Thread(() -> {
            final List<String> ids = new ArrayList<>();
            String[] urls = {"https://www.youtube.com/feeds/videos.xml?playlist_id=UULF" + ch[1].substring(2),
                    "https://www.youtube.com/feeds/videos.xml?channel_id=" + ch[1]};
            for (String u : urls) {
                try {
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("<yt:videoId>([\\w-]{11})</yt:videoId>")
                            .matcher(CamList.httpGet(u, 15000, 1024 * 1024));
                    while (m.find() && ids.size() < LIGA_N) if (!ids.contains(m.group(1))) ids.add(m.group(1));
                } catch (Throwable ignored) {
                }
                if (!ids.isEmpty()) break;
            }
            runOnUiThread(() -> {
                if (gen != ligaGen || ligaWeb == null) return;
                if (ids.isEmpty()) {
                    ligaFail++;
                    if (ligaFail >= LIGA.length) {
                        ligaFail = 0;
                        ligaTitle.setText("⚽ Video liga belum bisa dimuat, dicoba lagi 5 menit lagi");
                        h.postDelayed(ligaRetry, 5 * 60 * 1000L);
                    } else {
                        ligaCh = (ligaCh + 1) % LIGA.length;
                        ligaLoadChannel();
                    }
                    return;
                }
                ligaIds = ids;
                ligaK = 0;
                ligaPlay();
            });
        }).start();
    }

    final Runnable ligaRetry = () -> {
        if (ligaWeb != null) {
            ligaCh = (ligaCh + 1) % LIGA.length;
            ligaLoadChannel();
        }
    };

    /** Video tidak mulai dalam 45 detik (mis. dibatasi wilayah): lewati. */
    final Runnable ligaStuck = () -> {
        if (ligaWeb == null) return;
        if (ligaBox.getVisibility() != View.VISIBLE || azanBox != null || paused) {
            h.postDelayed(this.ligaStuck, 45000);
            return;
        }
        ligaSkip++;
        ligaNext();
    };

    void ligaPlay() {
        if (ligaWeb == null || ligaIds.isEmpty()) return;
        final int gen = ++ligaGen;
        ligaTitle.setText("⚽ " + LIGA[ligaCh][0] + " " + (ligaK + 1) + "/" + ligaIds.size());
        ligaWeb.removeJavascriptInterface("LigaBridge");
        ligaWeb.addJavascriptInterface(new LigaBridge(gen), "LigaBridge");
        String vid = ligaIds.get(ligaK);
        // pemutar embed jauh lebih ringan (memori) daripada halaman m.youtube.com; halaman itu hanya cadangan
        if (ligaEmbedFail >= 3) ligaWatch = true;
        if (ligaWatch) ligaWeb.loadUrl("https://m.youtube.com/watch?v=" + vid);
        else ligaWeb.loadDataWithBaseURL(INFO_BASE + "liga.html", LIGA_HTML.replace("__VID__", vid), "text/html", "UTF-8", null);
        h.removeCallbacks(ligaStuck);
        h.postDelayed(ligaStuck, 45000);
    }

    void ligaNext() {
        h.removeCallbacks(ligaStuck);
        if (ligaWeb == null) return;
        ligaWatch = false;
        if (ligaSkip >= LIGA.length * LIGA_N) { // semua video gagal diputar: istirahat dulu
            ligaSkip = 0;
            ligaGen++;
            ligaWeb.loadUrl("about:blank");
            ligaTitle.setText("⚽ Video liga belum bisa diputar, dicoba lagi 5 menit lagi");
            h.postDelayed(ligaRetry, 5 * 60 * 1000L);
            return;
        }
        ligaK++;
        if (ligaK >= ligaIds.size()) {
            ligaCh = (ligaCh + 1) % LIGA.length;
            ligaLoadChannel();
        } else ligaPlay();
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

    static int indexOf(String[] a, String v) {
        for (int i = 0; i < a.length; i++) if (a[i].equals(v)) return i;
        return -1;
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
        CamList.Cam cam;
        CamList.Cam pending;
        long challengeSince;
        int darkCount;

        /** Laporan kecerahan dari halaman kamera. */
        class TileBridge {
            @JavascriptInterface
            public void frame(final String id, final double darkRatio) {
                runOnUiThread(() -> onFrame(id, darkRatio));
            }
        }

        void onFrame(String id, double darkRatio) {
            if (cam == null || !cam.id.equals(id) || !hideDark || getVisibility() != View.VISIBLE) return;
            if (darkRatio >= 0.93) darkCount++;
            else darkCount = 0;
            // hitam terus sekitar 15 detik: sembunyikan kamera ini 10 menit, lalu dicoba lagi
            if (darkCount >= 3) {
                darkCount = 0;
                darkUntil.put(cam.id, System.currentTimeMillis() + DARK_HIDE_MS);
                Toast.makeText(getContext(), cam.label() + " disembunyikan sementara (gambar hitam)", Toast.LENGTH_SHORT).show();
                if (focused == this) unfocus();
                showGroup(false);
            }
        }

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

        @SuppressLint("AddJavascriptInterface")
        WebView makeWeb() {
            WebView w = newWeb(false);
            w.addJavascriptInterface(new TileBridge(), "TileBridge");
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
                public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                    WebResourceResponse a = assetResponse(r.getUrl());
                    return a != null ? a : super.shouldInterceptRequest(v, r);
                }

                @Override
                public void onPageFinished(WebView v, String url) {
                    if (url == null || url.startsWith("about:")) return;
                    if (cam != null && (cam.reg == 'B' || cam.page != null)) v.evaluateJavascript(JS_FIT, null);
                    if (cam != null) v.evaluateJavascript(JS_DARK.replace("__ID__", jsString(cam.id)), null);
                    status.setVisibility(View.GONE);
                }

                @Override
                public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                    if (r.isForMainFrame()) {
                        status.setText("Gagal memuat. Tekan lama untuk coba lagi.");
                        status.setVisibility(View.VISIBLE);
                        // coba lagi otomatis
                        final CamList.Cam want = cam;
                        h.postDelayed(() -> {
                            if (cam == want && want != null && getVisibility() == View.VISIBLE) reload();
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
            if (cam != null) load(cam);
        }

        void load(CamList.Cam c) {
            if (getVisibility() == View.GONE) return;
            pending = null;
            cam = c;
            challengeSince = 0;
            darkCount = 0;
            label.setText(c.label());
            status.setText("Memuat " + c.shortName() + "…");
            status.setVisibility(View.VISIBLE);
            if (c.page != null) {
                web.loadUrl(c.page);
            } else if (c.reg == 'B') {
                web.loadUrl(c.url);
            } else {
                // pemutar HLS lokal; asal halaman = server stream kamera itu sendiri, jadi tidak terhalang CORS
                Uri su = Uri.parse(c.url);
                String base = su.getScheme() != null && su.getAuthority() != null
                        ? su.getScheme() + "://" + su.getAuthority() + "/" : "https://stream.palembang.go.id/";
                web.loadDataWithBaseURL(base,
                        playerHtml.replace("__SRC__", jsString(c.url)), "text/html", "UTF-8", null);
            }
        }

        void reload() {
            if (cam == null) return;
            Toast.makeText(getContext(), "Muat ulang " + cam.shortName(), Toast.LENGTH_SHORT).show();
            load(cam);
        }

        void unload() {
            pending = null;
            if (cam == null) return;
            cam = null;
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
