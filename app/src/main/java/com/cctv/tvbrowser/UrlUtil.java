package com.cctv.tvbrowser;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import java.util.Locale;

public final class UrlUtil {
    public static final String MODE_AUTO = "auto";
    public static final String MODE_WEB = "web";
    public static final String MODE_VIDEO = "video";

    private UrlUtil() {}

    /** Lengkapi alamat yang diketik user. Teks tanpa titik dianggap pencarian. */
    public static String normalize(String input) {
        String s = input == null ? "" : input.trim();
        if (s.isEmpty()) return s;
        String lower = s.toLowerCase(Locale.US);
        if (lower.matches("^[a-z][a-z0-9+.-]*://.*")) return s;
        if (lower.startsWith("about:") || lower.startsWith("file:") || lower.startsWith("data:")) return s;
        if (!s.contains(" ") && (s.contains(".") || s.contains(":") || lower.startsWith("localhost"))) {
            return "http://" + s;
        }
        return "https://duckduckgo.com/html/?q=" + Uri.encode(s);
    }

    /** Apakah URL ini lebih cocok diputar langsung di pemutar video? */
    public static boolean looksLikeStream(String url) {
        if (url == null) return false;
        String u = url.toLowerCase(Locale.US);
        if (u.startsWith("rtsp://") || u.startsWith("rtsps://")) return true;
        String path = u;
        int q = path.indexOf('?');
        if (q >= 0) path = path.substring(0, q);
        int h = path.indexOf('#');
        if (h >= 0) path = path.substring(0, h);
        return path.endsWith(".m3u8") || path.endsWith(".m3u")
                || path.endsWith(".mpd") || path.endsWith(".mp4")
                || path.endsWith(".mkv") || path.endsWith(".webm")
                || path.endsWith(".ts") || path.endsWith(".flv")
                || path.endsWith(".mov") || path.endsWith(".3gp")
                || u.contains(".m3u8?");
    }

    /** Buka URL di activity yang tepat sesuai mode. */
    public static void open(Context c, String url, String mode) {
        if (url == null || url.isEmpty()) return;
        boolean video;
        if (MODE_VIDEO.equals(mode)) video = true;
        else if (MODE_WEB.equals(mode)) video = false;
        else video = looksLikeStream(url);
        Intent i = new Intent(c, video ? PlayerActivity.class : BrowserActivity.class);
        i.setData(Uri.parse(url));
        c.startActivity(i);
    }

    public static String guessTitle(String url) {
        try {
            Uri u = Uri.parse(url);
            String host = u.getHost();
            if (host != null && !host.isEmpty()) {
                String last = u.getLastPathSegment();
                return last != null && last.length() < 30 ? host + " / " + last : host;
            }
        } catch (Exception ignored) {
        }
        return url;
    }
}
