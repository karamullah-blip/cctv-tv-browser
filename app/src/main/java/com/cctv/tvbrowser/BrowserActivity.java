package com.cctv.tvbrowser;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.HttpAuthHandler;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

public class BrowserActivity extends Activity {

    private static final String DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private CursorLayout root;
    private WebView web;
    private FrameLayout fullscreen;
    private ProgressBar progress;
    private TextView toast;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private SharedPreferences prefs;
    private String defaultUa;
    private volatile String lastMediaUrl;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideToast = new Runnable() {
        @Override public void run() { toast.setVisibility(View.GONE); }
    };

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("browser", MODE_PRIVATE);

        root = new CursorLayout(this);
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        fullscreen = new FrameLayout(this);
        fullscreen.setBackgroundColor(0xFF000000);
        fullscreen.setVisibility(View.GONE);
        root.addView(fullscreen, new FrameLayout.LayoutParams(-1, -1));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(-1, dp(4), Gravity.TOP);
        root.addView(progress, plp);

        toast = new TextView(this);
        toast.setBackgroundColor(0xCC000000);
        toast.setTextColor(0xFFFFFFFF);
        toast.setTextSize(15);
        toast.setPadding(dp(14), dp(8), dp(14), dp(8));
        toast.setVisibility(View.GONE);
        toast.setMaxLines(2);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tlp.bottomMargin = dp(24);
        root.addView(toast, tlp);

        setContentView(root);
        root.setTarget(web);
        root.setOverlay(fullscreen);
        root.setCursorEnabled(prefs.getBoolean("cursor", true));
        root.setListener(new CursorLayout.Listener() {
            @Override public void onLongPressOk() { showMenu(); }
        });
        hideSystemUi();

        setupWebView();

        String url = getIntent().getDataString();
        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else if (url != null) {
            web.loadUrl(url);
        } else {
            web.loadUrl("about:blank");
        }
        info("Panah = gerak kursor • OK = klik • Tahan OK / MENU = menu");
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setAllowFileAccess(false);
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        }
        defaultUa = s.getUserAgentString();
        applyUserAgent();
        web.setBackgroundColor(0xFF000000);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.requestFocus();

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(url);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(request.getUrl().toString());
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (AdBlocker.isAd(u.getHost())) return AdBlocker.empty();
                String us = u.toString();
                if (us.toLowerCase().contains(".m3u8") || us.toLowerCase().startsWith("rtsp")) {
                    lastMediaUrl = us;
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                progress.setVisibility(View.VISIBLE);
                lastMediaUrl = null;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                progress.setVisibility(View.GONE);
            }

            @Override
            public void onReceivedSslError(WebView view, final SslErrorHandler handler, SslError error) {
                // Banyak DVR/NVR memakai sertifikat buatan sendiri.
                new AlertDialog.Builder(BrowserActivity.this)
                        .setTitle("Sertifikat tidak dipercaya")
                        .setMessage("Situs ini memakai sertifikat keamanan yang tidak valid (umum pada DVR/NVR). Tetap lanjut?")
                        .setPositiveButton("Lanjut", (d, w) -> handler.proceed())
                        .setNegativeButton("Batal", (d, w) -> handler.cancel())
                        .setOnCancelListener(d -> handler.cancel())
                        .show();
            }

            @Override
            public void onReceivedHttpAuthRequest(WebView view, final HttpAuthHandler handler, String host, String realm) {
                askLogin(host, handler);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int p) {
                progress.setProgress(p);
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customCallback = callback;
                fullscreen.addView(view, new FrameLayout.LayoutParams(-1, -1));
                fullscreen.setVisibility(View.VISIBLE);
                web.setVisibility(View.INVISIBLE);
                hideSystemUi();
            }

            @Override
            public void onHideCustomView() {
                exitFullscreen();
            }

            @Override
            public Bitmap getDefaultVideoPoster() {
                // Hindari ikon "play" abu-abu besar di WebView lama.
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            }
        });
    }

    private boolean handleUrl(String url) {
        if (url == null) return false;
        String l = url.toLowerCase();
        if (l.startsWith("http://") || l.startsWith("https://")) {
            if (UrlUtil.looksLikeStream(url) && !l.endsWith(".mp4") && !l.contains(".mp4?")) {
                UrlUtil.open(this, url, UrlUtil.MODE_VIDEO);
                return true;
            }
            return false;
        }
        if (l.startsWith("rtsp://") || l.startsWith("rtsps://")) {
            UrlUtil.open(this, url, UrlUtil.MODE_VIDEO);
            return true;
        }
        if (l.startsWith("about:") || l.startsWith("data:") || l.startsWith("blob:") || l.startsWith("javascript:")) {
            return false;
        }
        // intent://, market:// dll. diabaikan agar tidak keluar dari aplikasi ke iklan/toko aplikasi.
        return true;
    }

    private void exitFullscreen() {
        if (customView == null) return;
        fullscreen.removeView(customView);
        fullscreen.setVisibility(View.GONE);
        web.setVisibility(View.VISIBLE);
        customView = null;
        if (customCallback != null) customCallback.onCustomViewHidden();
        customCallback = null;
        web.requestFocus();
    }

    private void askLogin(String host, final HttpAuthHandler handler) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        final EditText user = new EditText(this);
        user.setHint("Username");
        user.setSingleLine(true);
        final EditText pass = new EditText(this);
        pass.setHint("Password");
        pass.setSingleLine(true);
        pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(user);
        box.addView(pass);
        new AlertDialog.Builder(this)
                .setTitle("Login " + host)
                .setView(box)
                .setPositiveButton("Masuk", (d, w) -> handler.proceed(user.getText().toString(), pass.getText().toString()))
                .setNegativeButton("Batal", (d, w) -> handler.cancel())
                .setOnCancelListener(d -> handler.cancel())
                .show();
    }

    private void applyUserAgent() {
        boolean desktop = prefs.getBoolean("desktop", false);
        web.getSettings().setUserAgentString(desktop ? DESKTOP_UA : defaultUa);
    }

    private void showMenu() {
        final boolean cursor = root.isCursorEnabled();
        final boolean desktop = prefs.getBoolean("desktop", false);
        final String media = lastMediaUrl;
        final String[] items = {
                "Buka alamat…",
                "Muat ulang",
                "Simpan ke bookmark",
                media != null ? "Putar stream terdeteksi di pemutar" : "Putar halaman ini di pemutar video",
                cursor ? "Matikan kursor (panah = scroll/fokus)" : "Nyalakan kursor",
                "Perbesar (zoom +)",
                "Perkecil (zoom −)",
                desktop ? "Mode desktop: AKTIF (matikan)" : "Mode desktop: mati (aktifkan)",
                "Kembali ke daftar CCTV",
        };
        new AlertDialog.Builder(this)
                .setTitle(web.getTitle() != null && !web.getTitle().isEmpty() ? web.getTitle() : "Menu")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0: askAddress(); break;
                        case 1: web.reload(); break;
                        case 2:
                            String u = web.getUrl();
                            MainActivity.editBookmarkDialog(this,
                                    new Bookmark(web.getTitle() != null ? web.getTitle() : "", u != null ? u : "", UrlUtil.MODE_AUTO),
                                    b -> BookmarkStore.add(this, b));
                            break;
                        case 3:
                            String target = media != null ? media : web.getUrl();
                            if (target != null) UrlUtil.open(this, target, UrlUtil.MODE_VIDEO);
                            break;
                        case 4:
                            root.setCursorEnabled(!cursor);
                            prefs.edit().putBoolean("cursor", !cursor).apply();
                            web.requestFocus();
                            info(!cursor ? "Kursor aktif" : "Kursor mati: panah untuk scroll & pindah fokus");
                            break;
                        case 5: web.zoomIn(); break;
                        case 6: web.zoomOut(); break;
                        case 7:
                            prefs.edit().putBoolean("desktop", !desktop).apply();
                            applyUserAgent();
                            web.reload();
                            break;
                        case 8:
                            Intent i = new Intent(this, MainActivity.class);
                            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                            startActivity(i);
                            finish();
                            break;
                    }
                })
                .show();
    }

    private void askAddress() {
        final EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        et.setText(web.getUrl());
        et.selectAll();
        new AlertDialog.Builder(this)
                .setTitle("Buka alamat")
                .setView(et)
                .setPositiveButton("Buka", (d, w) -> {
                    String u = UrlUtil.normalize(et.getText().toString());
                    if (u.isEmpty()) return;
                    if (UrlUtil.looksLikeStream(u)) UrlUtil.open(this, u, UrlUtil.MODE_VIDEO);
                    else web.loadUrl(u);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            switch (code) {
                case KeyEvent.KEYCODE_MENU:
                case KeyEvent.KEYCODE_INFO:
                case KeyEvent.KEYCODE_SETTINGS:
                case KeyEvent.KEYCODE_PROG_RED:
                    showMenu();
                    return true;
                case KeyEvent.KEYCODE_PAGE_DOWN:
                case KeyEvent.KEYCODE_CHANNEL_DOWN:
                    web.pageDown(false);
                    return true;
                case KeyEvent.KEYCODE_PAGE_UP:
                case KeyEvent.KEYCODE_CHANNEL_UP:
                    web.pageUp(false);
                    return true;
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                    web.evaluateJavascript("(function(){var v=document.querySelector('video');if(v){v.paused?v.play():v.pause();}})()", null);
                    return true;
                case KeyEvent.KEYCODE_PROG_GREEN:
                    web.reload();
                    return true;
                case KeyEvent.KEYCODE_PROG_YELLOW:
                    askAddress();
                    return true;
                default:
                    break;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onBackPressed() {
        if (customView != null) {
            exitFullscreen();
        } else if (web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    private void info(String msg) {
        toast.setText(msg);
        toast.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideToast);
        handler.postDelayed(hideToast, 4000);
    }

    private void hideSystemUi() {
        if (Build.VERSION.SDK_INT >= 19) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getDataString() != null) web.loadUrl(intent.getDataString());
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (web != null) {
            ((ViewGroup) web.getParent()).removeView(web);
            web.destroy();
        }
        super.onDestroy();
    }
}
