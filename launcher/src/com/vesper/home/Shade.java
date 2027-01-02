package com.vesper.home;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * The layer between the artwork and the interface: a dark fade on the left (behind the title) and at the
 * bottom (behind the dock and shelves), plus a faint glow in the artwork's own colour from the bottom-left.
 *
 * Both are drawn once into small bitmaps and stretched to the screen. A full-screen gradient redrawn every
 * frame is slow on TV chips; a stretched bitmap costs about as much as the photo behind it. The fade is the same everywhere
 * and only takes another colour: the film's own dark, or the theme's ({@link Tone#asDark}). The glow changes with the artwork,
 * so it lives in two image views that crossfade, started on the same frame as the new backdrop so the colour
 * never arrives late.
 */
final class Shade extends FrameLayout {
    /** Size of a baked glow. It's very soft, so a tiny bitmap stretched to the screen looks the same. */
    static final int GLOW_W = 160, GLOW_H = 90;

    /** What it lies over: Home (and a service's page), or a film's page: behind its words, more of that, and under the cast. */
    static final int HOME = 0, FILM = 1, MORE = 2, LOW = 3;
    private static final Bitmap[] masks = new Bitmap[4]; // each fade, white: every Shade's
    private final int kind;
    private final ImageView fade;
    private ValueAnimator turning;      // to another colour
    private final ImageView[] glows = new ImageView[2];
    private int frontGlow;              // index in glows of the one currently fading in or shown
    private int fadeBg;                 // its colour, or the one it's turning to (0 = none yet)
    private Integer glowColour = -1;    // colour of the current glow; -1 = nothing set yet, null = no glow
    private int glowTicket;             // newest bake request; older results are dropped

    Shade(Context c) { this(c, HOME); }

    Shade(Context c, int kind) {
        super(c);
        this.kind = kind;
        fade = new ImageView(c);
        add(fade);
        for (int i = 0; i < 2 && kind == HOME; i++) {
            glows[i] = new ImageView(c);
            glows[i].setAlpha(0f);
            add(glows[i]);
        }
    }

    /** One picture on its own: half there without a layer as large as the screen, each frame of the way. */
    @Override public boolean hasOverlappingRendering() { return kind == HOME; }

    private void add(ImageView v) {
        v.setScaleType(ImageView.ScaleType.FIT_XY);
        addView(v, new LayoutParams(U.MATCH, U.MATCH));
    }

    void set(final int bg, final Integer glow) {
        set(bg, glow, null, 700);
    }

    /**
     * Fade for this background colour, and a glow in this colour (null = none). Pass a glow already baked
     * with {@link #bakeGlow} to start the crossfade on this very frame.
     */
    void set(final int bg, final Integer glow, final Bitmap bakedGlow, final int fadeMs) {
        dark(bg, fadeMs);
        if (glow == null ? glowColour == null : glow.equals(glowColour)) return;
        glowColour = glow;
        final int ticket = ++glowTicket;
        if (glow == null) {
            for (ImageView g : glows) {
                g.animate().cancel();
                g.animate().alpha(0f).setDuration(fadeMs).start();
            }
        } else if (bakedGlow != null) {
            crossfadeTo(bakedGlow, ticket, fadeMs);
        } else {
            U.HERE.execute(() -> {
                final Bitmap bm = bakeGlow(GLOW_W, GLOW_H, glow);
                U.MAIN.post(() -> { if (ticket == glowTicket) crossfadeTo(bm, ticket, fadeMs); });
            });
        }
    }

    /** The fade in this colour: the first one at once, a later one turns to it from the one before. */
    void dark(final int bg, int ms) {
        if (bg == fadeBg) return;
        final int was = fadeBg;
        fadeBg = bg;
        if (turning != null) turning.cancel(); // it stays as far as it was: from there
        if (was == 0 || ms <= 0) {
            colour(bg);
            if (was == 0) bake();
            return;
        }
        turning = ValueAnimator.ofArgb(up, bg);
        turning.setDuration(ms);
        turning.setInterpolator(new LinearInterpolator());
        turning.addUpdateListener(a -> colour((Integer) a.getAnimatedValue()));
        turning.start();
    }

    /** The colour it has at this moment. */
    private int up;

    private void colour(int c) {
        up = c;
        fade.setColorFilter(c);
    }

    private void bake() {
        final int part = kind == HOME ? 2 : 4, w = Math.max(320, U.W / part), h = Math.max(180, U.H / part);
        final Bitmap mask = masks[kind];
        if (mask != null && mask.getWidth() == w && mask.getHeight() == h) {
            fade.setImageBitmap(mask);
            return;
        }
        U.HERE.execute(() -> {
            final Bitmap bm = kind == HOME ? bakeBase(w, h, 0xFFFFFF) : bakeFilm(kind, w, h);
            U.MAIN.post(() -> fade.setImageBitmap(masks[kind] = bm));
        });
    }

    private void crossfadeTo(Bitmap bm, final int ticket, int fadeMs) {
        final ImageView old = glows[frontGlow];
        frontGlow = 1 - frontGlow;
        final ImageView next = glows[frontGlow];
        old.animate().cancel();
        next.animate().cancel();
        next.setImageBitmap(bm);
        next.setAlpha(0f);
        next.bringToFront();
        LinearInterpolator even = new LinearInterpolator();
        next.animate().alpha(1f).setDuration(fadeMs).setInterpolator(even).start();
        old.animate().alpha(0f).setDuration(fadeMs).setInterpolator(even)
                .withEndAction(() -> { if (ticket == glowTicket) old.setImageDrawable(null); }).start();
    }

    // ------------------------------------------------------------------ baking

    /** 0 below a, 1 above b, an S-curve in between. */
    private static float ease(float a, float b, float x) {
        float t = (x - a) / (b - a);
        if (t <= 0f) return 0f;
        if (t >= 1f) return 1f;
        return t * t * (3f - 2f * t);
    }

    /**
     * 4x4 ordered-dither offsets in (-0.5, 0.5) of one 8-bit step. Adding them before rounding turns
     * the visible steps of a long, faint gradient into an even grain that's too fine to see.
     */
    private static final float[] DITHER = new float[16];
    static {
        int[] bayer = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};
        for (int i = 0; i < 16; i++) DITHER[i] = (bayer[i] + 0.5f) / 16f - 0.5f;
    }

    private static int toByte(float alpha, int x, int y) {
        int v = Math.round(alpha * 255f + DITHER[(y & 3) * 4 + (x & 3)]);
        return v < 0 ? 0 : Math.min(255, v);
    }

    /** How dark the left side is at {@code x}, 0 to 1 of the width: nothing any more from 62% on. */
    static float left(float x) { return 0.86f * (1f - ease(0f, 0.62f, x)); }

    /**
     * The dark fade, in this colour. Left: strong at the edge, gone by 62% of the width, so the
     * subject of the artwork stays lit. Top: a light touch for the top bar. Bottom: from the middle down,
     * nearly solid at the very bottom for the dock and shelves.
     */
    static Bitmap bakeBase(int w, int h, int bg) {
        int rgb = bg & 0x00FFFFFF;
        float[] left = new float[w];
        for (int x = 0; x < w; x++) left[x] = left(x / (w - 1f));
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            float fy = y / (h - 1f);
            float top = 0.32f * (1f - ease(0f, 0.16f, fy));
            float bottom = 0.94f * ease(0.5f, 0.97f, fy);
            float vertical = Math.max(top, bottom);
            for (int x = 0; x < w; x++) {
                float a = left[x] + vertical - left[x] * vertical; // one fade laid over the other
                px[y * w + x] = toByte(a, x, y) << 24 | rgb;
            }
        }
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bm.setPixels(px, 0, w, 0, 0, w, h);
        return bm;
    }

    /** One of a film's page, white ({@link Tone#filmShade}, {@link Tone#filmMore}, {@link Tone#filmLow}). */
    private static Bitmap bakeFilm(int kind, int w, int h) {
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            float v = y / (h - 1f);
            for (int x = 0; x < w; x++) {
                float u = x / (w - 1f), a = kind == FILM ? Tone.filmShade(u, v) : kind == MORE ? Tone.filmMore(u) : Tone.filmLow(v);
                px[y * w + x] = toByte(a, x, y) << 24 | 0xFFFFFF;
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }

    /**
     * A soft oval of colour rising from just below the bottom-left corner: 16% strong at its centre,
     * falling off like a bell curve and reaching nothing at its rim.
     */
    static Bitmap bakeGlow(int w, int h, int glow) {
        int rgb = glow & 0x00FFFFFF;
        float cx = 0.2f * w, cy = 1.0f * h, rx = 0.6f * w, ry = 1.05f * h;
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            float dy = (y - cy) / ry;
            for (int x = 0; x < w; x++) {
                float dx = (x - cx) / rx;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d >= 1.1f) continue;
                float a = 0.16f * (float) Math.exp(-3.8f * d * d) * (1f - ease(0.75f, 1.1f, d));
                int A = toByte(a, x, y);
                if (A > 0) px[y * w + x] = A << 24 | rgb;
            }
        }
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bm.setPixels(px, 0, w, 0, 0, w, h);
        return bm;
    }
}
