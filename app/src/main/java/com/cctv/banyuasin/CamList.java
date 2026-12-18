package com.cctv.banyuasin;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Daftar kamera diambil dari versi web (index.html di repo cctvpalembang/cctv),
 * jadi nama lokasi, urutan, kamera tersembunyi, dan stream tambahan selalu sama dengan web.
 */
final class CamList {

    static final String WEB_SRC = "https://raw.githubusercontent.com/cctvpalembang/cctv/main/index.html";
    /** {nomor, url m3u8, nama}: kamera Palembang tambahan dari sumber lain. */
    static final String[][] EXTRA_P = {
            {"55", "https://mitradarat-vidstream.kemenhub.go.id/stream/AALGERBANGPINTUMASUKTERMINAL/index.m3u8", "Terminal Alang-Alang Lebar"},
    };
    static final String BYA_BASE = "https://cctv.banyuasinkab.go.id/stream/";

    static final class Cam {
        final String id;      // "P3" / "B1"
        final char reg;       // 'P' Palembang, 'T' Jalan Tol, 'O' Kab. OKU, 'B' Banyuasin
        final int no;
        final String name;
        final String url;     // m3u8 (Palembang) atau halaman stream (Banyuasin)
        /** Halaman pemutar go2rtc (stream.html) bila sumbernya server go2rtc; dipakai langsung karena
         *  pemutar bawaannya memilih cara terbaik (MSE/WebRTC/HLS) untuk video H.265. */
        final String page;
        volatile int status;  // 0 belum dicek, 1 online, -1 offline

        Cam(char reg, int no, String name, String url) {
            this.reg = reg;
            this.no = no;
            this.id = String.valueOf(reg) + no;
            this.name = name == null ? "" : name;
            this.url = url;
            java.util.regex.Matcher g = Pattern.compile("^(https?://[^/]+)/api/stream\\.m3u8\\?src=([^&]+)").matcher(url == null ? "" : url);
            this.page = g.find() ? g.group(1) + "/stream.html?src=" + g.group(2) : null;
            // Banyuasin & OKU di balik Cloudflare: tidak bisa dicek dari luar WebView, dianggap online
            this.status = reg == 'B' || reg == 'O' ? 1 : 0;
        }

        String region() {
            return reg == 'P' ? "Palembang" : reg == 'T' ? "Jalan Tol" : reg == 'O' ? "OKU" : "Banyuasin";
        }

        String label() {
            return region() + " · Cam " + no + (name.isEmpty() ? "" : " · " + name);
        }

        String shortName() {
            return name.isEmpty() ? "Cam " + no : name;
        }
    }

    static String unescape(String s) {
        return s.replace("\\\"", "\"").replace("\\'", "'").replace("\\\\", "\\");
    }

    static String block(String html, String regex) {
        Matcher m = Pattern.compile(regex, Pattern.DOTALL).matcher(html);
        return m.find() ? m.group(1) : null;
    }

    static List<Integer> ints(String s) {
        List<Integer> l = new ArrayList<>();
        if (s == null) return l;
        Matcher m = Pattern.compile("\\d+").matcher(s);
        while (m.find()) l.add(Integer.parseInt(m.group()));
        return l;
    }

    /** Mengurai index.html versi web. Hasil: kamera Palembang (urut) lalu Banyuasin (urut). */
    static List<Cam> parse(String html) {
        List<Cam> out = new ArrayList<>();
        if (html == null) return out;

        Map<Integer, String> lokasi = new LinkedHashMap<>();
        String lb = block(html, "const LOKASI=\\{(.*?)\\};");
        if (lb != null) {
            Matcher m = Pattern.compile("(\\d+)\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(lb);
            while (m.find()) lokasi.put(Integer.parseInt(m.group(1)), unescape(m.group(2)));
        }
        Map<Integer, String> tambahan = new LinkedHashMap<>();
        String tb = block(html, "const TAMBAHAN=\\{(.*?)\\};");
        if (tb != null) {
            Matcher m = Pattern.compile("(\\d+)\\s*:\\s*\"(https?://[^\"]+)\"").matcher(tb);
            while (m.find()) tambahan.put(Integer.parseInt(m.group(1)), m.group(2));
        }
        List<Integer> sembunyi = ints(block(html, "const SEMBUNYI=\\[([^\\]]*)\\]"));
        List<Integer> urutan = ints(block(html, "const URUTAN=\\[([^\\]]*)\\]"));
        // cluster "Jalan Tol" di web: kamera ini dipisah dari Kota Palembang dan diurutkan sesuai TOL
        List<Integer> tol = ints(block(html, "const TOL=\\[([^\\]]*)\\]"));
        // cluster "Kabupaten OKU" di web, diurutkan sesuai OKU
        List<Integer> oku = ints(block(html, "const OKU=\\[([^\\]]*)\\]"));

        int n = 50;
        for (int k : tambahan.keySet()) n = Math.max(n, k);
        Set<Integer> ord = new LinkedHashSet<>();
        for (int i : urutan) if (i >= 1 && i <= n) ord.add(i);
        for (int i = 1; i <= n; i++) ord.add(i);
        ord.removeAll(sembunyi);
        if (lb != null) {
            List<Cam> tolCams = new ArrayList<>();
            for (int t : tol) {
                if (t < 1 || t > n || sembunyi.contains(t)) continue;
                String url = tambahan.containsKey(t) ? tambahan.get(t)
                        : "https://stream.palembang.go.id/cam" + t + "/main_stream.m3u8";
                tolCams.add(new Cam('T', t, lokasi.containsKey(t) ? lokasi.get(t) : "", url));
            }
            List<Cam> okuCams = new ArrayList<>();
            for (int t : oku) {
                if (t < 1 || t > n || sembunyi.contains(t) || tol.contains(t)) continue;
                String url = tambahan.containsKey(t) ? tambahan.get(t)
                        : "https://stream.palembang.go.id/cam" + t + "/main_stream.m3u8";
                String nm = lokasi.containsKey(t) ? lokasi.get(t) : "";
                okuCams.add(new Cam('O', t, nm.replaceFirst("^OKU:\\s*", ""), url));
            }
            ord.removeAll(tol);
            ord.removeAll(oku);
            for (int i : ord) {
                String url = tambahan.containsKey(i) ? tambahan.get(i)
                        : "https://stream.palembang.go.id/cam" + i + "/main_stream.m3u8";
                String nm = lokasi.containsKey(i) ? lokasi.get(i) : "";
                out.add(new Cam('P', i, nm, url));
            }
            out.addAll(tolCams);
            out.addAll(okuCams);
        }

        // Kamera tambahan bawaan aplikasi (dipakai bila belum ada di versi web, tidak dobel bila sudah ada)
        if (lb != null) {
            Set<Integer> used = new LinkedHashSet<>();
            Set<String> urls = new LinkedHashSet<>();
            for (Cam c : out) {
                used.add(c.no);
                urls.add(c.url.replaceAll("\\?.*$", ""));
            }
            for (String[] x : EXTRA_P) {
                if (urls.contains(x[1].replaceAll("\\?.*$", ""))) continue;
                int no = Integer.parseInt(x[0]);
                while (used.contains(no)) no++;
                used.add(no);
                out.add(new Cam('P', no, x[2], x[1]));
            }
        }

        String bb = block(html, "const BANYUASIN_URUT=\\[(.*?)\\];");
        if (bb != null) {
            Matcher m = Pattern.compile("\\[\\s*(\\d+)\\s*,\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\s*\\]").matcher(bb);
            while (m.find()) {
                int no = Integer.parseInt(m.group(1));
                out.add(new Cam('B', no, unescape(m.group(2)), BYA_BASE + no));
            }
            // Junction Betung (kamera tol) juga ditampilkan di Banyuasin, sesudah Betung #2
            boolean ada = false;
            for (Cam c : out) if (c.reg == 'B' && c.name.toLowerCase().contains("junction betung")) ada = true;
            Cam jb = null;
            for (Cam c : out) if (c.reg != 'B' && c.name.toLowerCase().contains("junction betung")) { jb = c; break; }
            if (!ada && jb != null) {
                int pos = -1;
                for (int i = 0; i < out.size(); i++) if (out.get(i).reg == 'B' && out.get(i).no == 13) pos = i + 1;
                if (pos < 0) pos = out.size();
                out.add(pos, new Cam('B', jb.no, "Junction Betung", jb.url));
            }
        }
        return out;
    }

    static String httpGet(String u, int timeoutMs, int maxBytes) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(timeoutMs);
        c.setReadTimeout(timeoutMs);
        c.setUseCaches(false);
        c.setRequestProperty("Cache-Control", "no-cache");
        try {
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0 && out.size() < maxBytes) out.write(buf, 0, r);
            in.close();
            return out.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    /** Sama seperti web: kamera dianggap online bila playlist .m3u8 bisa diambil dan berisi #EXTM3U. */
    static void probe(Cam cam) {
        try {
            // server go2rtc butuh waktu menyalakan stream pada permintaan pertama
            String t = httpGet(cam.url, cam.page != null ? 20000 : 7000, 64 * 1024);
            cam.status = t.contains("#EXTM3U") ? 1 : -1;
        } catch (Throwable e) {
            cam.status = -1;
        }
    }
}
