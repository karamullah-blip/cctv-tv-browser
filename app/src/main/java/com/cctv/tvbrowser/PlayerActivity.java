package com.cctv.tvbrowser;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.rtsp.RtspMediaSource;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Pemutar stream CCTV: HLS (.m3u8), RTSP, DASH, MP4/TS/FLV. */
@OptIn(markerClass = UnstableApi.class)
public class PlayerActivity extends Activity {

    private static final String UA = "CctvTvBrowser/1.0 (Android TV)";
    private static final int[] RESIZE = {
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            AspectRatioFrameLayout.RESIZE_MODE_FILL,
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM};
    private static final String[] RESIZE_NAME = {"Pas layar", "Penuhi layar (stretch)", "Zoom (potong)"};

    private PlayerView view;
    private TextView status;
    private ExoPlayer player;
    private SharedPreferences prefs;
    private String url;
    private int retries = 0;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable reconnect = new Runnable() {
        @Override public void run() { startPlayback(); }
    };
    private final Runnable hideStatus = new Runnable() {
        @Override public void run() { status.setVisibility(View.GONE); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_player);
        prefs = getSharedPreferences("player", MODE_PRIVATE);
        view = findViewById(R.id.player_view);
        status = findViewById(R.id.status);
        view.setResizeMode(RESIZE[prefs.getInt("resize", 0) % RESIZE.length]);
        view.setControllerShowTimeoutMs(3000);
        view.setKeepScreenOn(true);
        url = getIntent().getDataString();
        hideSystemUi();
        if (url == null) {
            finish();
            return;
        }
        showStatus("Menghubungkan…\n" + url, 0);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (url != null) startPlayback();
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(reconnect);
        release();
    }

    private void release() {
        if (player != null) {
            player.release();
            player = null;
        }
    }

    private void startPlayback() {
        release();
        Uri uri = Uri.parse(url);

        DefaultLoadControl load = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(1500, 15000, 500, 1000)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build();

        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(UA)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(10000)
                .setReadTimeoutMs(15000);
        String userInfo = uri.getUserInfo();
        if (userInfo != null && !userInfo.isEmpty() && !isRtsp(url)) {
            Map<String, String> h = new HashMap<>();
            h.put("Authorization", "Basic " + Base64.encodeToString(Uri.decode(userInfo).getBytes(), Base64.NO_WRAP));
            http.setDefaultRequestProperties(h);
        }
        DefaultDataSource.Factory dataFactory = new DefaultDataSource.Factory(this, http);

        player = new ExoPlayer.Builder(this)
                .setLoadControl(load)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(dataFactory))
                .build();
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY) {
                    retries = 0;
                    showStatus(null, 0);
                } else if (state == Player.STATE_ENDED) {
                    // Stream live yang terputus: sambungkan ulang.
                    scheduleReconnect("Stream berakhir, menyambung ulang…");
                }
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                scheduleReconnect("Gagal memutar: " + error.getErrorCodeName().replace("ERROR_CODE_", "")
                        + "\nMencoba lagi…");
            }
        });
        view.setPlayer(player);

        MediaItem.Builder item = new MediaItem.Builder().setUri(uri)
                .setLiveConfiguration(new MediaItem.LiveConfiguration.Builder()
                        .setTargetOffsetMs(3000).build());
        String lower = url.toLowerCase(Locale.US);
        if (lower.contains(".m3u8") || lower.contains(".m3u")) item.setMimeType(MimeTypes.APPLICATION_M3U8);
        else if (lower.contains(".mpd")) item.setMimeType(MimeTypes.APPLICATION_MPD);

        if (isRtsp(url)) {
            MediaSource src = new RtspMediaSource.Factory()
                    .setForceUseRtpTcp(prefs.getBoolean("rtsp_tcp", true))
                    .setTimeoutMs(10000)
                    .setUserAgent(UA)
                    .createMediaSource(item.build());
            player.setMediaSource(src);
        } else {
            player.setMediaItem(item.build());
        }
        player.setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT);
        player.setPlayWhenReady(true);
        player.prepare();
    }

    private static boolean isRtsp(String u) {
        String l = u.toLowerCase(Locale.US);
        return l.startsWith("rtsp://") || l.startsWith("rtsps://");
    }

    private void scheduleReconnect(String msg) {
        retries++;
        long delay = Math.min(30000, 2000L * retries);
        showStatus(msg + " (" + retries + ")", 0);
        handler.removeCallbacks(reconnect);
        handler.postDelayed(reconnect, delay);
    }

    private void showStatus(String msg, long autoHideMs) {
        handler.removeCallbacks(hideStatus);
        if (msg == null) {
            status.setVisibility(View.GONE);
            return;
        }
        status.setText(msg);
        status.setVisibility(View.VISIBLE);
        if (autoHideMs > 0) handler.postDelayed(hideStatus, autoHideMs);
    }

    private void showMenu() {
        final boolean tcp = prefs.getBoolean("rtsp_tcp", true);
        final int resize = prefs.getInt("resize", 0) % RESIZE.length;
        String[] items = {
                "Sambung ulang",
                "Tampilan: " + RESIZE_NAME[resize] + " (ganti)",
                "RTSP lewat " + (tcp ? "TCP (ganti ke UDP)" : "UDP (ganti ke TCP)"),
                "Simpan ke bookmark",
                "Buka sebagai halaman web",
        };
        new AlertDialog.Builder(this)
                .setTitle(url)
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0:
                            retries = 0;
                            startPlayback();
                            break;
                        case 1:
                            int next = (resize + 1) % RESIZE.length;
                            prefs.edit().putInt("resize", next).apply();
                            view.setResizeMode(RESIZE[next]);
                            showStatus(RESIZE_NAME[next], 2000);
                            break;
                        case 2:
                            prefs.edit().putBoolean("rtsp_tcp", !tcp).apply();
                            startPlayback();
                            break;
                        case 3:
                            MainActivity.editBookmarkDialog(this,
                                    new Bookmark(UrlUtil.guessTitle(url), url, UrlUtil.MODE_VIDEO),
                                    b -> BookmarkStore.add(this, b));
                            break;
                        case 4:
                            UrlUtil.open(this, url, UrlUtil.MODE_WEB);
                            finish();
                            break;
                    }
                })
                .show();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_MENU:
                case KeyEvent.KEYCODE_INFO:
                case KeyEvent.KEYCODE_SETTINGS:
                case KeyEvent.KEYCODE_PROG_RED:
                    showMenu();
                    return true;
                case KeyEvent.KEYCODE_PROG_GREEN:
                    retries = 0;
                    startPlayback();
                    return true;
                default:
                    break;
            }
        }
        // Tahan OK = menu
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 8
                && (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER || e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
            showMenu();
            return true;
        }
        if (!view.isControllerFullyVisible() && e.getAction() == KeyEvent.ACTION_DOWN
                && (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER || e.getKeyCode() == KeyEvent.KEYCODE_ENTER
                || e.getKeyCode() == KeyEvent.KEYCODE_DPAD_UP || e.getKeyCode() == KeyEvent.KEYCODE_DPAD_DOWN)) {
            if (e.getRepeatCount() == 0) view.showController();
            return true;
        }
        return view.dispatchKeyEvent(e) || super.dispatchKeyEvent(e);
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

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
