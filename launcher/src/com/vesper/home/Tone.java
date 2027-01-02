package com.vesper.home;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * How bright a backdrop is where Home puts its text, and how much extra shade that text needs (1.6.0). The shade
 * Home always draws is enough for most art; only bright parts (a white sky behind the title, snow behind the clock)
 * get a soft scrim on top, and only as much as they need. Dark art looks exactly as before. Plain Java, for the
 * host checks; Home hands it the pixels of a small copy of the picture.
 */
final class Tone {
    private Tone() {}

    /** Where the hero's title, overview and buttons sit: left, top, right, bottom as parts of the picture. */
    static final float[] HERO = {0f, 0.40f, 0.66f, 0.94f};
    /** Where they sit over Classic's four rows, beside the bar (1.10); at Compact they're a little lower. */
    static final float[] HIGH = {0f, 0.06f, 0.52f, 0.38f};
    /** Where they sit in Classic below the bar, in the middle of the room over its rows (1.10.1): over three rows, or over the apps alone. */
    static final float[] MID = {0f, 0.14f, 0.58f, 0.62f};
    /** A service's page: its title block and the name of its first row; and See all's one line, across the screen. */
    static final float[] PAGE = {0f, 0.18f, 0.60f, 0.52f};
    /** See all's one line, from its top to its bottom; and how dark (0 to 255) it is behind it on a white picture. */
    static final float LINE_FROM = 0.08f, LINE_TO = 0.20f;
    static final int LINE_SHADE = 0xB4;
    /** The top bar: clock, weather and buttons. */
    static final float[] TOP = {0f, 0f, 1f, 0.14f};
    /** The size of the copy Home samples (16:9). */
    static final int SAMPLE_W = 48, SAMPLE_H = 27;

    /**
     * How bright the brighter part of a region is, 0 (black) to 1 (white): the luma (Rec. 709) that 80% of its
     * pixels stay under, so a few bright pixels don't count but a bright patch does.
     */
    static float luma(int[] argb, int w, int h, float[] region) {
        if (argb == null || w <= 0 || h <= 0 || argb.length < w * h) return 0f;
        int x0 = clamp(Math.round(region[0] * w), 0, w - 1), x1 = clamp(Math.round(region[2] * w), x0 + 1, w);
        int y0 = clamp(Math.round(region[1] * h), 0, h - 1), y1 = clamp(Math.round(region[3] * h), y0 + 1, h);
        int[] bins = new int[64];
        int n = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                int p = argb[y * w + x];
                int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
                float l = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f;
                bins[Math.min(63, (int) (l * 64f))]++;
                n++;
            }
        }
        int want = (int) Math.ceil(n * 0.8), seen = 0;
        for (int i = 0; i < 64; i++) {
            seen += bins[i];
            if (seen >= want) return (i + 0.5f) / 64f;
        }
        return 1f;
    }

    /** 0 below {@code lo}, 1 above {@code hi}, smooth in between. */
    static float ramp(float lo, float hi, float x) {
        if (x <= lo) return 0f;
        if (x >= hi) return 1f;
        float t = (x - lo) / (hi - lo);
        return t * t * (3f - 2f * t);
    }

    /** The extra scrims: behind the hero's text and behind the top bar, each 0 (none) to 1 (full). */
    static final class Levels {
        final float hero, top, high, mid;

        Levels(float hero, float top, float high, float mid) {
            this.hero = hero;
            this.top = top;
            this.high = high;
            this.mid = mid;
        }

        @Override public String toString() {
            return Math.round(hero * 100) + "/" + Math.round(top * 100);
        }
    }

    static final Levels NONE = new Levels(0f, 0f, 0f, 0f);

    /** The scrims for a backdrop whose hero area is {@code hero} bright, its top band {@code top}, and where Classic's title is {@code high} or {@code mid}. */
    static Levels levels(float hero, float top, float high, float mid) {
        return new Levels(ramp(0.45f, 0.75f, hero), ramp(0.50f, 0.85f, top), ramp(0.45f, 0.75f, high), ramp(0.45f, 0.75f, mid));
    }

    /** The extra shade a service's page needs behind its text, 0 to 1: as much as Home's title gets. */
    static float page(int[] argb, int w, int h) { return ramp(0.45f, 0.75f, luma(argb, w, h, PAGE)); }

    /**
     * The same for See all's one line, whose words run to {@code to} (0 to 1 of the screen): what the brightest part behind them
     * needs, with the dark there is at the left already ({@link Shade#left}). It starts earlier than Home's: at the right there's none.
     */
    static float line(int[] argb, int w, int h, float to) {
        float most = 0f;
        for (int i = 0; i < 6; i++) {
            float end = to * (i + 1) / 6;
            most = Math.max(most, luma(argb, w, h, new float[] {to * i / 6, LINE_FROM, end, LINE_TO}) * (1f - Shade.left(end)));
        }
        return ramp(0.32f, 0.64f, most);
    }

    /** That shade itself, over the whole width, from the top (0) to its end (1): even as far as the line goes, which is half of it, then softly nothing. */
    static int lineShade(float v) {
        return Math.round(LINE_SHADE * (1f - ramp(0.5f, 1f, v)));
    }

    static int[] linePixels(int h, int rgb) {
        int[] px = new int[h];
        for (int y = 0; y < h; y++) px[y] = lineShade((y + 0.5f) / h) << 24 | rgb & 0xFFFFFF;
        return px;
    }

    /** From the pixels of the sampled copy. */
    static Levels of(int[] argb, int w, int h) {
        return levels(luma(argb, w, h, HERO), luma(argb, w, h, TOP), luma(argb, w, h, HIGH), luma(argb, w, h, MID));
    }

    /*
     * The scrim behind the hero's text. Until 1.6.0-beta.1 it was a 660 x 340 dp box with a corner-to-corner
     * gradient (alpha 0xB8, 0x55, 0 from bottom-left to top-right). Along its top it was still about half dark at the
     * left, and along its right side about a seventh at the bottom: straight lines across bright art, which 1.6.0's
     * extra shade turned on far more often. Now it is baked once into a small picture: the same darkness where the
     * text sits, then a smooth fade to nothing at the top (over a taller box) and at the right.
     */
    static final int SCRIM_W_DP = 660, SCRIM_H_DP = 440, SCRIM_OLD_H_DP = 340;
    /** The same shade drawn taller than the screen (540), so it's still dark behind Classic's title, beside the bar or in the middle (1.10). */
    static final int SCRIM_HIGH_DP = 640;
    /** The baked picture: small, since it's soft enough to stretch over the box. */
    static final int SCRIM_PX_W = 132, SCRIM_PX_H = 88;

    /** The old gradient's alpha at {@code u} (0 left, 1 right) and {@code vOld} (0 bottom, 1 top of the old box). */
    static float oldScrim(float u, float vOld) {
        float w2 = (float) SCRIM_W_DP * SCRIM_W_DP, h2 = (float) SCRIM_OLD_H_DP * SCRIM_OLD_H_DP;
        float t = (u * w2 + vOld * h2) / (w2 + h2); // along the corner-to-corner line, as a linear gradient runs
        if (t <= 0f) return 184f;
        if (t <= 0.5f) return 184f - 99f * (t / 0.5f);
        if (t >= 1f) return 0f;
        return 85f * (1f - (t - 0.5f) / 0.5f);
    }

    /** Alpha (0 to 255) at {@code u} (0 left, 1 right) and {@code v} (0 bottom, 1 top of the box). */
    static int scrim(float u, float v) {
        float tall = SCRIM_H_DP / (float) SCRIM_OLD_H_DP;
        float vOld = v * tall;
        float fadeTop = 1f - ramp(0.85f, tall, vOld);
        float fadeRight = 1f - ramp(0.70f, 1f, u);
        return Math.round(oldScrim(u, vOld) * fadeTop * fadeRight);
    }

    /** The baked scrim, top row first, in colour {@code rgb} with the alpha of {@link #scrim}. */
    static int[] scrimPixels(int w, int h, int rgb) {
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            float v = 1f - (y + 0.5f) / h;
            for (int x = 0; x < w; x++) px[y * w + x] = (scrim((x + 0.5f) / w, v) << 24) | (rgb & 0xFFFFFF);
        }
        return px;
    }

    // ------------------------------------------------------------------ the shade in the film's own dark (v1.10.2)

    /**
     * The colour of a picture's darker part where the shade lies, on the left and along the bottom, a little calmer: {red, green,
     * blue}, not yet as dark as the shade ({@link #asDark}). Without its very darkest, which is black in every film. Null without
     * a picture.
     */
    static float[] ownDark(int[] argb, int w, int h) {
        if (argb == null || w <= 0 || h <= 0 || argb.length < w * h) return null;
        List<Integer> px = new ArrayList<>();
        for (int i = 0; i < w * h; i++) if (i % w < w * 0.6f || i / w > h * 0.55f) px.add(argb[i]);
        Collections.sort(px, (a, b) -> Float.compare(light(a), light(b)));
        px = px.subList(px.size() / 10, Math.max(px.size() / 10 + 1, px.size() / 2));
        float[] c = {1, 1, 1}; // so that black stays grey
        for (int p : px) for (int k = 0; k < 3; k++) c[k] += (p >> 16 - 8 * k & 255) / (float) px.size();
        float grey = 0.2126f * c[0] + 0.7152f * c[1] + 0.0722f * c[2];
        for (int k = 0; k < 3; k++) c[k] = grey + (c[k] - grey) * 0.78f;
        return c;
    }

    private static float light(int p) { return 0.2126f * (p >> 16 & 255) + 0.7152f * (p >> 8 & 255) + 0.0722f * (p & 255); }

    /** {@link #ownDark}, exactly as dark as the theme's own shade {@code bg}, so the words read as well; {@code bg} without one. */
    static int asDark(float[] own, int bg) {
        if (own == null) return bg;
        float k = light(bg) / Math.max(1f, 0.2126f * own[0] + 0.7152f * own[1] + 0.0722f * own[2]);
        int c = 0xFF;
        for (float v : own) c = c << 8 | Math.round(Math.max(0f, Math.min(60f, v * k)));
        return c;
    }

    // ------------------------------------------------------------------ Ambient's text on a light picture (1.9.0)

    /*
     * Seen on the Shield on 16 December: on a nearly white picture Ambient's white clock, date and film name were hard
     * to read through its 32% shade. Now each Ambient picture is measured in Ambient's two bottom corners, and only a
     * bright corner gets a soft dark fade behind its text, as strong as it needs. A dark picture looks as before.
     */

    /**
     * Ambient's corners, as parts of the picture as the screen shows it (cropped to the screen): the film's name
     * bottom-left, its logo there (taller, 1.9.2), either of them top-left (1.9.2), and the clock, weather and date bottom-right. Wide enough for the wall's slow zoom (1.08x) and pan
     * (3.5% to either side, 1.2% up or down since 1.9.2), for the text's shift each minute, and for Large.
     */
    static final float[] AMBIENT_LEFT = {0f, 0.76f, 0.56f, 1f}, AMBIENT_LOGO = {0f, 0.70f, 0.46f, 1f},
            AMBIENT_TOP = {0f, 0f, 0.56f, 0.30f}, AMBIENT_RIGHT = {0.58f, 0.56f, 1f, 1f}, AMBIENT_CLOCK_LEFT = {0f, 0.56f, 0.42f, 1f};
    /** The song over Ambient's clock (1.9.0) is at most this much of the screen's width, so it stays in the clock's corner. */
    static final float AMBIENT_SONG_W = 0.30f;
    /** The fade at its strongest (a white corner): this much black in the corner itself. One number, to judge on a TV. */
    static final float AMBIENT_FADE_MAX = 0.55f;
    /** Below this bright, a corner gets nothing extra; from {@link #AMBIENT_FULL} on, the whole fade. */
    static final float AMBIENT_FROM = 0.40f, AMBIENT_FULL = 0.80f;

    /** How much of the fade a corner gets, 0 to 1, for how bright it is. */
    static float ambientNeed(float luma) {
        return ramp(AMBIENT_FROM, AMBIENT_FULL, luma);
    }

    /** The corners' needs, bottom-left, bottom-right and top-left, and the bottom-left with the clock there ({@link Calm}), from the pixels of the sampled copy of the picture as shown. */
    static float[] ambient(int[] argb, int w, int h) {
        return new float[] {ambientNeed(Math.max(luma(argb, w, h, AMBIENT_LEFT), luma(argb, w, h, AMBIENT_LOGO))),
                ambientNeed(luma(argb, w, h, AMBIENT_RIGHT)), ambientNeed(luma(argb, w, h, AMBIENT_TOP)),
                ambientNeed(luma(argb, w, h, AMBIENT_CLOCK_LEFT))};
    }

    /** The part of a {@code w} x {@code h} picture that a {@code sw} x {@code sh} screen shows (centre crop): left, top, right, bottom. */
    static int[] shown(int w, int h, int sw, int sh) {
        if (w <= 0 || h <= 0 || sw <= 0 || sh <= 0) return new int[] {0, 0, Math.max(1, w), Math.max(1, h)};
        if ((long) w * sh > (long) h * sw) { // wider than the screen: its middle
            int cw = Math.max(1, Math.round(h * (float) sw / sh)), x = (w - cw) / 2;
            return new int[] {x, 0, x + cw, h};
        }
        int ch = Math.max(1, Math.round(w * (float) sh / sw)), y = (h - ch) / 2;
        return new int[] {0, y, w, y + ch};
    }

    /** The small picture each fade is baked into once and stretched over its box. */
    static final int FADE_PX_W = 64, FADE_PX_H = 40;
    /** The fades' box: the screen's whole width, this much of its height up from the bottom. */
    static final float FADE_BOX_H = 0.46f;

    /**
     * A fade's alpha (0 to 255) at {@code x} (0 the screen's left, 1 its right) and {@code y} (0 the box's top, 1 the
     * screen's bottom): a soft vignette along the bottom, full on its own side (the film's name on the left, the clock
     * on the right), gone by the far side, and nothing at its top, so no edge shows. Both at once are lighter in the
     * middle, where there is no text.
     */
    static int fadeAlpha(float x, float y, boolean right) {
        float side = right ? ramp(0.30f, 0.80f, x) : 1f - ramp(0.20f, 0.70f, x);
        float rise = ramp(0f, 0.62f, y);
        return Math.round(255f * side * rise);
    }

    /** The baked fade, top row first: black with {@link #fadeAlpha}. */
    static int[] fadePixels(int w, int h, boolean right) {
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) px[y * w + x] = fadeAlpha((x + 0.5f) / w, (y + 0.5f) / h, right) << 24;
        }
        return px;
    }

    // ------------------------------------------------------------------ a film's page: its words on the picture itself (v1.10.2)

    /** The page's shade at the left, {@code u} from 0 to 1 of the width: strong at the edge, gone right of the words. */
    static float filmSide(float u) { return 0.88f * (1f - ramp(0f, 0.68f, u)); }

    /** A soft shadow where the words stand, low on the left: gone over the faces above them and beside them. */
    static float filmWords(float u, float v) {
        return 0.72f * (1f - ramp(0.28f, 1.02f, (float) Math.hypot((u - 0.17f) / 0.60f, (v - 0.79f) / 0.435f)));
    }

    /** The whole of it, with a little at the top and more at the bottom ({@code v} from 0 to 1 down the screen). */
    static float filmShade(float u, float v) {
        float side = filmSide(u), edge = Math.max(0.12f * (1f - ramp(0f, 0.22f, v)), 0.82f * ramp(0.62f, 1f, v));
        return 1f - (1f - side) * (1f - edge) * (1f - filmWords(u, v));
    }

    /** What a light picture gets on top of that, as much as {@link #film} says: even behind all of the words, then softly nothing. */
    static float filmMore(float u) { return 0.72f * (1f - ramp(0.42f, 0.80f, u)); }

    /** Under the cast and the films like this, from the middle down; also behind a person, whose words are everywhere. */
    static float filmLow(float v) { return 0.10f + 0.08f * ramp(0f, 0.34f, v) + 0.66f * ramp(0.34f, 0.58f, v) + 0.12f * ramp(0.58f, 1f, v); }

    /** How much more shade the words on this picture need, 0 to 1: what the lightest part behind them asks for; at Large ({@code size} 1.17) they're wider. */
    static float film(int[] argb, int w, int h, float size) {
        float most = 0f, part = 0.52f * Math.max(1f, size) / 6;
        for (int i = 0; i < 6; i++) { // where the words are with the cast up, and where they are without: each on its own, so the one never hides what's light in the other
            float end = part * (i + 1);
            most = Math.max(most, luma(argb, w, h, new float[] {part * i, 0.05f, end, 0.72f}) * (1f - filmSide(end)));
            most = Math.max(most, luma(argb, w, h, new float[] {part * i, 0.44f, end, 0.90f}) * (1f - filmSide(end)) * (1f - filmWords(end, 0.56f)));
        }
        return ramp(0.32f, 0.70f, most);
    }

    // ------------------------------------------------------------------ the TV guide: soft colours behind it (after 1.10)

    /** The guide's own dark, and the size its light is baked at. */
    static final int GUIDE_RGB = 0x07080B, GUIDE_PX_W = 96, GUIDE_PX_H = 54;
    /** White keeps this much contrast on it, so the smallest grey words still read, whatever the colour. */
    static final float GUIDE_WHITE = 14.2f;

    /** {@code by} of one colour and {@code by2} of another over the guide's dark. */
    private static int lit(int rgb, float by, int rgb2, float by2) {
        int c = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            c = c << 8 | Math.min(255, Math.round((GUIDE_RGB >> shift & 0xFF) + by * (rgb >> shift & 0xFF) + by2 * (rgb2 >> shift & 0xFF)));
        }
        return c;
    }

    /** How much of a colour the guide gets: a yellow less than a blue, so each is as gentle. */
    static float gentle(int rgb) {
        float by = 0.34f;
        while (by > 0.02f && Light.whiteOn(lit(rgb, by, 0, 0f)) < GUIDE_WHITE) by -= 0.01f;
        return by;
    }

    /** A round light around {@code x}, {@code y}, gone at {@code w}, {@code h} from there. */
    private static float glow(float u, float v, float x, float y, float w, float h) {
        double far = Math.hypot((u - x) / w, (v - y) / h);
        return far >= 1 ? 0f : 1f - ramp(0f, 1f, (float) far);
    }

    /** The picture behind the guide, top row first: the channel's colour from the top left, the theme's lower in the middle, and nothing at the bottom, where the rows fade out. */
    static int[] guidePixels(int rgb, int theme, int w, int h) {
        float by = gentle(rgb), by2 = gentle(theme) * 0.45f;
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            float v = (y + 0.5f) / h;
            for (int x = 0; x < w; x++) {
                float u = (x + 0.5f) / w;
                px[y * w + x] = 0xFF000000 | lit(rgb, by * glow(u, v, 0.22f, 0.04f, 0.85f, 0.88f), theme, by2 * glow(u, v, 0.52f, 0.58f, 0.60f, 0.36f));
            }
        }
        return px;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
