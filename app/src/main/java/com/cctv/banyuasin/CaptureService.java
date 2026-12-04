package com.cctv.banyuasin;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Menangkap layar aplikasi (foto atau video pendek) lewat MediaProjection.
 * Cara ini ikut menangkap video kamera, yang tidak bisa diambil dengan screenshot biasa dari WebView.
 * Android mewajibkan service latar depan bertipe mediaProjection selama perekaman.
 */
public class CaptureService extends Service {

    static final String EXTRA_CODE = "code";
    static final String EXTRA_DATA = "data";
    static final String EXTRA_VIDEO = "video";
    static final String EXTRA_SECONDS = "seconds";

    interface Callback {
        void onCaptured(File file, boolean video, String error);
    }

    /** Diisi oleh MainActivity; dipanggil di thread utama. */
    static Callback callback;

    final Handler main = new Handler(Looper.getMainLooper());
    HandlerThread worker;
    Handler bg;
    MediaProjection projection;
    VirtualDisplay display;
    ImageReader reader;
    MediaRecorder recorder;
    boolean finished;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        boolean video = intent.getBooleanExtra(EXTRA_VIDEO, false);
        goForeground(video);

        int code = intent.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED);
        Intent data = intent.getParcelableExtra(EXTRA_DATA);
        int seconds = intent.getIntExtra(EXTRA_SECONDS, 6);

        worker = new HandlerThread("capture");
        worker.start();
        bg = new Handler(worker.getLooper());
        try {
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            projection = mpm.getMediaProjection(code, data);
            if (projection == null) throw new IllegalStateException("izin rekam layar ditolak");
            // Android 14+: callback wajib didaftarkan sebelum membuat VirtualDisplay
            projection.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    if (!finished) finish(null, video, "Perekaman layar dihentikan.");
                }
            }, bg);
            // beri waktu dialog izin menghilang dari layar sebelum mulai menangkap
            if (video) bg.postDelayed(() -> startVideo(seconds), 700);
            else bg.postDelayed(this::startPhoto, 600);
        } catch (Throwable e) {
            finish(null, video, "Gagal memulai tangkapan layar: " + e.getMessage());
        }
        return START_NOT_STICKY;
    }

    void goForeground(boolean video) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel("capture", "Tangkap layar", NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
            b = new Notification.Builder(this, "capture");
        } else {
            b = new Notification.Builder(this);
        }
        Notification n = b.setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("CCTV SUMSEL")
                .setContentText(video ? "Merekam video layar…" : "Mengambil foto layar…")
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } else {
            startForeground(7, n);
        }
    }

    DisplayMetrics metrics() {
        DisplayMetrics dm = new DisplayMetrics();
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        wm.getDefaultDisplay().getRealMetrics(dm);
        return dm;
    }

    File outFile(String ext) {
        File dir = new File(getCacheDir(), "share");
        dir.mkdirs();
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) if (System.currentTimeMillis() - f.lastModified() > 3600_000L) f.delete();
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        return new File(dir, "CCTV_SUMSEL_" + ts + "." + ext);
    }

    // ------------------------------------------------------------------ foto

    void startPhoto() {
        try {
            DisplayMetrics dm = metrics();
            final int w = dm.widthPixels, h = dm.heightPixels;
            reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2);
            reader.setOnImageAvailableListener(r -> {
                if (finished) return;
                Image img = null;
                try {
                    img = r.acquireLatestImage();
                    if (img == null) return;
                    Image.Plane p = img.getPlanes()[0];
                    ByteBuffer buf = p.getBuffer();
                    int pixelStride = p.getPixelStride(), rowStride = p.getRowStride();
                    int rowPadding = rowStride - pixelStride * w;
                    Bitmap tmp = Bitmap.createBitmap(w + rowPadding / pixelStride, h, Bitmap.Config.ARGB_8888);
                    tmp.copyPixelsFromBuffer(buf);
                    Bitmap bmp = Bitmap.createBitmap(tmp, 0, 0, w, h);
                    File f = outFile("jpg");
                    FileOutputStream os = new FileOutputStream(f);
                    bmp.compress(Bitmap.CompressFormat.JPEG, 88, os);
                    os.close();
                    finish(f, false, null);
                } catch (Throwable e) {
                    finish(null, false, "Gagal menyimpan foto: " + e.getMessage());
                } finally {
                    if (img != null) img.close();
                }
            }, bg);
            display = projection.createVirtualDisplay("cctv-foto", w, h, dm.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, bg);
            bg.postDelayed(() -> {
                if (!finished) finish(null, false, "Foto layar tidak didapat. Coba lagi.");
            }, 8000);
        } catch (Throwable e) {
            finish(null, false, "Gagal mengambil foto: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ video

    @SuppressWarnings("deprecation")
    void startVideo(int seconds) {
        try {
            DisplayMetrics dm = metrics();
            // ukuran video maks. 1280 px di sisi terpanjang (cukup untuk WhatsApp), kelipatan 16
            float scale = Math.min(1f, 1280f / Math.max(dm.widthPixels, dm.heightPixels));
            int w = Math.max(16, Math.round(dm.widthPixels * scale / 16f) * 16);
            int h = Math.max(16, Math.round(dm.heightPixels * scale / 16f) * 16);
            final File f = outFile("mp4");
            recorder = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(this) : new MediaRecorder();
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            recorder.setVideoSize(w, h);
            recorder.setVideoFrameRate(25);
            recorder.setVideoEncodingBitRate(3_000_000);
            recorder.setOutputFile(f.getAbsolutePath());
            recorder.prepare();
            display = projection.createVirtualDisplay("cctv-video", w, h, dm.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, recorder.getSurface(), null, bg);
            recorder.start();
            bg.postDelayed(() -> {
                try {
                    recorder.stop();
                    finish(f, true, null);
                } catch (Throwable e) {
                    finish(null, true, "Gagal menyimpan video: " + e.getMessage());
                }
            }, seconds * 1000L);
        } catch (Throwable e) {
            finish(null, true, "Gagal merekam video: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------

    void finish(final File f, final boolean video, final String err) {
        if (finished) return;
        finished = true;
        try {
            if (display != null) display.release();
        } catch (Throwable ignored) {
        }
        try {
            if (recorder != null) recorder.release();
        } catch (Throwable ignored) {
        }
        try {
            if (reader != null) reader.close();
        } catch (Throwable ignored) {
        }
        try {
            if (projection != null) projection.stop();
        } catch (Throwable ignored) {
        }
        main.post(() -> {
            if (callback != null) callback.onCaptured(f, video, err);
            if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
            else stopForeground(true);
            stopSelf();
        });
    }

    @Override
    public void onDestroy() {
        if (worker != null) worker.quitSafely();
        super.onDestroy();
    }
}
