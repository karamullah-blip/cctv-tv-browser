package com.cctv.tvbrowser;

import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Pemblokir iklan & pelacak ringan berbasis daftar domain. */
public final class AdBlocker {
    private static final Set<String> HOSTS = new HashSet<>(Arrays.asList(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com", "google-analytics.com",
            "googletagmanager.com", "googletagservices.com", "adservice.google.com", "pagead2.googlesyndication.com",
            "adnxs.com", "adsrvr.org", "advertising.com", "adform.net", "criteo.com", "criteo.net",
            "taboola.com", "outbrain.com", "pubmatic.com", "rubiconproject.com", "openx.net", "casalemedia.com",
            "scorecardresearch.com", "quantserve.com", "moatads.com", "amazon-adsystem.com", "media.net",
            "propellerads.com", "popads.net", "popcash.net", "adsterra.com", "exoclick.com", "juicyads.com",
            "mgid.com", "revcontent.com", "zedo.com", "yieldmo.com", "smartadserver.com", "teads.tv",
            "hotjar.com", "mixpanel.com", "facebook.net", "connect.facebook.net", "ads.yahoo.com",
            "adcolony.com", "applovin.com", "unityads.unity3d.com", "inmobi.com", "startappservice.com",
            "onclickads.net", "onclkds.com", "adskeeper.com", "hilltopads.net", "clickadu.com", "trafficjunky.net",
            "a-ads.com", "coinhive.com", "adtng.com", "yandex.ru/ads", "an.yandex.ru", "mc.yandex.ru",
            "ad.doubleclick.net", "static.doubleclick.net", "securepubads.g.doubleclick.net"));

    private AdBlocker() {}

    public static boolean isAd(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.US);
        while (true) {
            if (HOSTS.contains(h)) return true;
            int dot = h.indexOf('.');
            if (dot < 0 || dot == h.lastIndexOf('.')) return HOSTS.contains(h);
            h = h.substring(dot + 1);
        }
    }

    public static WebResourceResponse empty() {
        return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
    }
}
