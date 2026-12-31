package com.vesper.home;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * In which size every screen asks for a picture (1.10.1): one place for the large pictures (Home, a service's page, a
 * film's page, Ambient and the screensaver) and one for a film's name. Until now each chose for itself, and on a TV with
 * 2 GB some were made larger than they came. Asking for the same address everywhere also means a picture is downloaded
 * once and is in memory once. TMDB keeps every picture ready in a few sizes; which one is a word in its address
 * ({@link #sized}). Plain Java, for the host checks.
 */
final class Sizes {
    private Sizes() {}

    /**
     * Full HD, ready-made: a third of the original's bytes, which is often a 4K file. TMDB's own site uses it, but it isn't
     * on its list of sizes: should it go, the original comes instead ({@link #instead}).
     */
    static final String FULL = "w1920_and_h1080_multi_faces", HD = "w1280", WHOLE = "original";
    /** A film's name: up to 880 pixels wide on the screen, so not in 500 any more. */
    static final String NAME = "w1280", NAME_BEFORE = "w500";
    static final int NAME_BEFORE_W = 500;
    private static final String TMDB = "image.tmdb.org/t/p/";

    /** How wide a full-screen picture is, in memory too: full HD, except on a small TV ({@link U#lowRam}). */
    static int wallWidth(boolean lowRam) { return lowRam ? 1280 : 1920; }

    /** TMDB's size for a full-screen picture that wide. */
    static String wall(int width) { return width >= 1920 ? FULL : HD; }

    /** A film's name in the size it's shown at, also one kept with its older address; another site's stays as it is. */
    static String name(String url) {
        return isName(url) && NAME_BEFORE.equals(size(url)) ? sized(url, NAME) : url;
    }

    private static boolean isName(String url) { return url != null && url.endsWith(".png"); }

    /** A TMDB picture's address with another size in it; any other address stays as it is. */
    static String sized(String uri, String size) {
        if (size(uri) == null) return uri;
        int from = uri.indexOf(TMDB) + TMDB.length();
        return uri.substring(0, from) + size + uri.substring(uri.indexOf('/', from));
    }

    /** The size in a TMDB picture's address; null for another address. */
    static String size(String url) {
        int i = url == null ? -1 : url.indexOf(TMDB);
        if (i < 0) return null;
        int from = i + TMDB.length(), to = url.indexOf('/', from);
        return to < 0 ? null : url.substring(from, to);
    }

    /** What to ask for when TMDB says it doesn't have this one in that size: the original, or a name as it was before. Null: nothing else. */
    static String instead(String url) {
        String size = size(url);
        if (FULL.equals(size)) return sized(url, WHOLE);
        return NAME.equals(size) && isName(url) ? sized(url, NAME_BEFORE) : null;
    }

    /** TMDB's answer when it doesn't have a size or a picture. A connection that failed isn't that answer. */
    static boolean notThere(int httpCode) { return httpCode == 400 || httpCode == 404; }

    /** The sizes TMDB turned out not to have (while it did have the picture), until when that's believed. */
    private static final Map<String, Long> MISSING = new HashMap<>();
    static final long DAY_MS = 24L * 3600 * 1000;

    static synchronized void missing(String url, long now) {
        String size = size(url);
        if (size != null) MISSING.put(size + isName(url), now + DAY_MS);
    }

    static synchronized boolean isMissing(String url, long now) {
        Long until = MISSING.get(size(url) + isName(url));
        return until != null && now < until;
    }

    private static final String[] WORDS = {"w300", "w342", "w500", "w780", HD, FULL, WHOLE};
    private static final int[] WIDE = {300, 342, 500, 780, 1280, 1920, 4000};

    /**
     * The same picture's other addresses, the best first, for when this one can't be had now: no internet, or it's the
     * first start after an update that asks for another size. The larger ones, the smallest of those first; then smaller
     * ones, but none that would be made more than twice as large.
     */
    static List<String> others(String url, int width) {
        List<String> out = new ArrayList<>();
        String mine = size(url);
        if (mine == null || !(Arrays.asList(WORDS).contains(mine))) return out;
        for (int i = 0; i < WORDS.length; i++) if (WIDE[i] >= width && !WORDS[i].equals(mine)) out.add(sized(url, WORDS[i]));
        for (int i = WORDS.length - 1; i >= 0; i--) if (WIDE[i] < width && WIDE[i] * 2 >= width && !WORDS[i].equals(mine)) out.add(sized(url, WORDS[i]));
        return out;
    }
}
