package com.cctv.tvbrowser;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Penyimpanan bookmark sederhana di SharedPreferences (JSON). */
public final class BookmarkStore {
    private static final String PREFS = "bookmarks";
    private static final String KEY = "list";

    private BookmarkStore() {}

    public static List<Bookmark> load(Context c) {
        List<Bookmark> out = new ArrayList<>();
        String raw = prefs(c).getString(KEY, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new Bookmark(o.optString("t"), o.optString("u"), o.optString("m", UrlUtil.MODE_AUTO)));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void save(Context c, List<Bookmark> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Bookmark b : list) {
                JSONObject o = new JSONObject();
                o.put("t", b.title);
                o.put("u", b.url);
                o.put("m", b.mode);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString(KEY, arr.toString()).apply();
    }

    public static void add(Context c, Bookmark b) {
        List<Bookmark> list = load(c);
        for (Bookmark x : list) {
            if (x.url.equals(b.url)) {
                x.title = b.title;
                x.mode = b.mode;
                save(c, list);
                return;
            }
        }
        list.add(b);
        save(c, list);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
