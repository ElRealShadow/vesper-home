package com.vesper.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Rect;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Evens out streaming service logos. Logo files come with very different empty margins and shapes (a tall Apple
 * mark, a long "prime video", a small "crave" on a flat cover), so fitting each file into the same box makes some
 * look twice as big as others. This finds the logo's ink (what differs from the transparent or flat background)
 * and gives every logo the same visual area.
 *
 * The measuring works on plain pixel arrays, so it is tested on the host (tests/RefreshRegression.java).
 * {@link #load} does the Android side: it measures a tile-sized copy, then cuts the ink out of the full-size file
 * so a small wordmark (Crave's) stays sharp when it is enlarged.
 *
 * <p>A film's own logo in place of its name gets the same treatment ({@link #name}): on Home, a service's page, a
 * film's page and in Ambient it starts where the text under it starts, and none is tiny because its file has wide
 * empty edges.
 */
final class LogoFit {
    /** The ink box of a picture, and the flat background colour it sits on (0 = transparent). */
    static final class Fit {
        final int x, y, w, h, bg;
        /** True for a real picture (no flat background to trim): show it whole, cropped to the tile. */
        final boolean picture;

        Fit(int x, int y, int w, int h, int bg, boolean picture) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.bg = bg; this.picture = picture;
        }
    }

    /** A pixel counts as ink when it is this opaque (and, on a flat colour, this different from it). */
    static final int MIN_ALPHA = 24, MIN_DIFF = 48;
    /** Ink covering more of a flat-cornered picture than this means it's a picture, not a wordmark. */
    static final float PICTURE_SHARE = 0.8f;
    /** Every logo gets this share of its box's area (a wide wordmark is then as heavy as a compact mark). */
    static final float AREA_SHARE = 0.52f;
    /** The logo box inside a service tile, as a share of the tile (the old 18/13 dp padding on a 112x63 tile). */
    static final float BOX_W = 76f / 112f, BOX_H = 37f / 63f;

    /** A logo ready to show: {@code bitmap} at its display size, or a picture to fit as before. */
    static final class Art {
        final Bitmap bitmap;
        /** The tile colour behind a logo cut from a flat cover (0 = keep the glass tile). */
        final int bg;
        /** True when {@code bitmap} is the trimmed logo at its exact display size. */
        final boolean trimmed;

        Art(Bitmap bitmap, int bg, boolean trimmed) { this.bitmap = bitmap; this.bg = bg; this.trimmed = trimmed; }
    }

    /** Fitted logos by link and tile size. Plain Java (not LruCache) so the host tests can load this class. */
    private static final Map<String, Art> cache = new LinkedHashMap<String, Art>(32, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Art> e) { return size() > 48; }
    };

    /** The film names made last, by link and box: the one you come back to is there at once, and measured only once. */
    private static final Map<String, Bitmap> names = new LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Bitmap> e) { return size() > 12; }
    };

    /** Goes up with every {@link #clear}: a name still being made then isn't kept (guarded by {@link #names}). */
    private static int cleared;

    private LogoFit() {}

    private static String key(String uri, int tileW, int tileH) { return uri + "@" + tileW + "x" + tileH; }

    /** The fitted logo if it was made before (main thread: decides between showing at once and fading in). */
    static Art cached(String uri, int tileW, int tileH) {
        if (uri == null) return null;
        synchronized (cache) { return cache.get(key(uri, tileW, tileH)); }
    }

    static void clear() {
        synchronized (cache) { cache.clear(); }
        synchronized (names) {
            names.clear();
            cleared++;
        }
    }

    /** Off the main thread: the logo at {@code uri} fitted to a {@code tileW}x{@code tileH} tile, or null. */
    static Art load(Context app, String uri, int tileW, int tileH) {
        Art a = cached(uri, tileW, tileH);
        if (a != null) return a;
        Bitmap small = Img.loadSync(app, uri, tileW);
        if (small == null) return null;
        Fit f = measure(small);
        if (f.picture) {
            a = new Art(small, 0, false);
        } else {
            int[] d = size(f.w, f.h, Math.round(tileW * BOX_W), Math.round(tileH * BOX_H));
            a = new Art(cut(app, uri, small, f, d[0], d[1]), f.bg, true);
        }
        synchronized (cache) { cache.put(key(uri, tileW, tileH), a); }
        return a;
    }

    /**
     * The ink box at {@code outW}x{@code outH}. It is decoded from the full-size file (only that region, so a
     * 1920x1080 logo canvas never sits in memory whole); the tile-sized copy is the fallback.
     */
    private static Bitmap cut(Context app, String uri, Bitmap small, Fit f, int outW, int outH) {
        Bitmap region = null;
        try {
            File file = Img.file(app, uri);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), o);
            if (o.outWidth > small.getWidth() && o.outHeight > 0) {
                float s = o.outWidth / (float) small.getWidth();
                Rect r = new Rect((int) Math.floor(f.x * s), (int) Math.floor(f.y * s),
                        (int) Math.ceil((f.x + f.w) * s), (int) Math.ceil((f.y + f.h) * s));
                if (r.intersect(0, 0, o.outWidth, o.outHeight)) {
                    BitmapFactory.Options ro = new BitmapFactory.Options();
                    ro.inSampleSize = 1;
                    while (r.width() / (ro.inSampleSize * 2) >= outW) ro.inSampleSize *= 2;
                    ro.inPreferredConfig = Bitmap.Config.ARGB_8888;
                    @SuppressWarnings("deprecation")
                    BitmapRegionDecoder dec = BitmapRegionDecoder.newInstance(file.getAbsolutePath(), false);
                    try { region = dec.decodeRegion(r, ro); } finally { dec.recycle(); }
                }
            }
        } catch (Throwable ignored) {
            // Not every picture can be region-decoded (an animated GIF): the tile-sized copy will do.
        }
        if (region == null) region = Bitmap.createBitmap(small, f.x, f.y, f.w, f.h);
        Bitmap out = Bitmap.createScaledBitmap(region, outW, outH, true);
        if (out != region && region != small) region.recycle();
        return out;
    }

    static Fit measure(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        return measure(px, w, h);
    }

    /** {@code px} is ARGB, row by row. */
    static Fit measure(int[] px, int w, int h) {
        if (w <= 0 || h <= 0 || px.length < w * h) return new Fit(0, 0, Math.max(0, w), Math.max(0, h), 0, true);
        int ref = px[0];
        int[] corners = {px[w - 1], px[(h - 1) * w], px[h * w - 1]};
        for (int c : corners) {
            if (alpha(c) < MIN_ALPHA && alpha(ref) < MIN_ALPHA) continue; // both clear (their RGB doesn't matter)
            // Corners that don't agree: there is no flat background to trim.
            if (diff(c, ref) > MIN_DIFF) return new Fit(0, 0, w, h, 0, true);
        }
        boolean clear = alpha(ref) < MIN_ALPHA;
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int p = px[row + x];
                boolean ink = alpha(p) >= MIN_ALPHA && (clear || diff(p, ref) > MIN_DIFF);
                if (!ink) continue;
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
            }
        }
        if (maxX < 0) return new Fit(0, 0, w, h, 0, true); // nothing on it: leave it as it is
        // One pixel of room for anti-aliased edges.
        minX = Math.max(0, minX - 1); minY = Math.max(0, minY - 1);
        maxX = Math.min(w - 1, maxX + 1); maxY = Math.min(h - 1, maxY + 1);
        int bw = maxX - minX + 1, bh = maxY - minY + 1;
        if (!clear && bw * (long) bh > PICTURE_SHARE * w * (long) h) return new Fit(0, 0, w, h, 0, true);
        return new Fit(minX, minY, bw, bh, clear ? 0 : (ref | 0xFF000000), false);
    }

    /**
     * Display size {w, h} for ink of {@code inkW}x{@code inkH} in a {@code boxW}x{@code boxH} box: the same area
     * for every logo ({@link #AREA_SHARE} of the box), never larger than the box.
     */
    static int[] size(int inkW, int inkH, int boxW, int boxH) {
        if (inkW <= 0 || inkH <= 0 || boxW <= 0 || boxH <= 0) return new int[] {Math.max(0, boxW), Math.max(0, boxH)};
        double aspect = inkW / (double) inkH;
        double area = AREA_SHARE * boxW * (double) boxH;
        double h = Math.sqrt(area / aspect), w = h * aspect;
        double shrink = Math.min(1.0, Math.min(boxW / w, boxH / h));
        return new int[] {Math.max(1, (int) Math.round(w * shrink)), Math.max(1, (int) Math.round(h * shrink))};
    }

    /** From this share of the box's own shape on, a film's name counts as a wide one. */
    static final float WIDE = 0.6f;
    /** A small file isn't blown up further than this: it would be a blur. */
    static final float MOST = 2f;

    /**
     * How large a film's name is shown, {w, h}: its ink ({@code inkW} x {@code inkH} of a picture {@code picW} x {@code
     * picH}) gets the same area as every other, but a wide one is never smaller than its whole picture made it before.
     * {@code more}: pixels in the file for each of the picture's. {@code fills}: a small picture was made larger until
     * it filled the box (Ambient); elsewhere it kept its own size.
     */
    static int[] name(double inkW, double inkH, double picW, double picH, float more, int boxW, int boxH, boolean fills) {
        double area = AREA_SHARE * boxW * (double) boxH, k = Math.sqrt(area / (inkW * inkH));
        k = Math.min(Math.min(k, MOST * Math.max(1f, more)), Math.min(boxW / inkW, boxH / inkH));
        if (inkW / inkH >= WIDE * boxW / boxH) k = Math.max(k, whole(picW, picH, boxW, boxH, fills));
        return new int[] {Math.max(1, (int) Math.round(inkW * k)), Math.max(1, (int) Math.round(inkH * k))};
    }

    /** How a whole picture is scaled into the box, as it was for every logo until now. */
    static double whole(double picW, double picH, int boxW, int boxH, boolean fills) {
        double k = Math.min(boxW / picW, boxH / picH);
        return fills ? k : Math.min(1.0, k);
    }

    /**
     * A film's logo to stand for its name in a {@code boxW} x {@code boxH} box: {@code cb} gets it on the main thread,
     * its empty edges cut off and in the size it's shown at, or null when there is none or it's too dark to read.
     * The rest as in {@link Img#load}, also once the picture is there: cancelled or replaced meanwhile, it isn't answered,
     * and after {@link #clear} it isn't kept. Off the main thread, unless it was made before.
     */
    static void name(Context c, String link, final int boxW, final int boxH, final boolean fills, int prio, Object owner, Object target, final Img.Cb cb) {
        final String url = Sizes.name(link);
        final String key = url + "@" + boxW + "x" + boxH + fills;
        final Context app = c.getApplicationContext();
        Img.load(c, url, boxW, prio, owner, target, bm -> {
            if (bm == null || GuideActivity.darkLogo(bm)) { cb.done(null); return; }
            Bitmap made;
            final int turn;
            synchronized (names) { made = names.get(key); turn = cleared; }
            if (made != null) { cb.done(made); return; }
            final Img.Still still = new Img.Still(owner, target);
            U.ART.execute(() -> {
                if (!still.wanted()) return;
                final Bitmap now = made(app, url, bm, boxW, boxH, fills);
                boolean own = Img.there(app, url); // not kept when it was made from a smaller one, without internet: the real one comes later
                synchronized (names) { if (turn == cleared && own) names.put(key, now); }
                U.MAIN.post(() -> { if (still.wanted()) cb.done(now); });
            });
        });
    }

    /**
     * What is shown of a logo's picture ({@code w} x {@code h}, its ink {@code f}), and how large: {x, y, w, h, shown w,
     * shown h}. A logo that fills its whole picture, or stands on a colour of its own, stays whole.
     */
    static int[] placed(Fit f, int w, int h, float more, float before, int boxW, int boxH, boolean fills) {
        double pw = w * (double) before, ph = h * (double) before; // what it was made of until 1.10.1
        if (f.picture || f.bg != 0) {
            double k = whole(pw, ph, boxW, boxH, fills);
            return new int[] {0, 0, w, h, Math.max(1, (int) Math.round(pw * k)), Math.max(1, (int) Math.round(ph * k))};
        }
        int[] s = name(f.w * (double) before, f.h * (double) before, pw, ph, before < 1f ? 1f : more, boxW, boxH, fills);
        return new int[] {f.x, f.y, f.w, f.h, s[0], s[1]};
    }

    /**
     * A film's name comes in a larger file since 1.10.1, to be sharp, not to be larger: how large it's shown is still
     * reckoned from the 500 pixels it was. This is the part of the {@code w} pixels it has now; 1 for any other.
     */
    static float asBefore(String url, int w, int file) {
        return Sizes.NAME.equals(Sizes.size(url)) && Math.min(w, file) > Sizes.NAME_BEFORE_W ? Sizes.NAME_BEFORE_W / (float) w : 1f;
    }

    private static Bitmap made(Context app, String url, Bitmap bm, int boxW, int boxH, boolean fills) {
        try {
            int w = bm.getWidth(), h = bm.getHeight();
            int file = fileWidth(app, url);
            int[] p = placed(measure(bm), w, h, file / (float) w, asBefore(url, w, file), boxW, boxH, fills);
            return cut(app, url, bm, new Fit(p[0], p[1], p[2], p[3], 0, false), p[4], p[5]);
        } catch (Throwable t) {
            return bm; // it can't be read or there's no room for a copy: whole, as it came
        }
    }

    private static int fileWidth(Context app, String url) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(Img.file(app, url).getAbsolutePath(), o);
            return Math.max(0, o.outWidth);
        } catch (Throwable t) {
            return 0;
        }
    }

    /** {@code c} with {@code share} (0–1) of white mixed in, fully opaque. */
    static int lighten(int c, float share) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        r = Math.round(r + (255 - r) * share);
        g = Math.round(g + (255 - g) * share);
        b = Math.round(b + (255 - b) * share);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int alpha(int p) { return p >>> 24; }

    /** Largest channel difference, alpha included. */
    private static int diff(int a, int b) {
        int d = Math.abs((a >>> 24) - (b >>> 24));
        d = Math.max(d, Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF)));
        d = Math.max(d, Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF)));
        return Math.max(d, Math.abs((a & 0xFF) - (b & 0xFF)));
    }
}
