package com.cctv.tvbrowser;

/** Satu bookmark CCTV / situs. mode: auto | web | video */
public class Bookmark {
    public String title;
    public String url;
    public String mode;

    public Bookmark(String title, String url, String mode) {
        this.title = title;
        this.url = url;
        this.mode = mode == null ? UrlUtil.MODE_AUTO : mode;
    }
}
