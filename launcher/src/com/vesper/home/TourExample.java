package com.vesper.home;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * The small example beside a step of the walkthrough ({@link Tour}): two states drawn here, one after the other, with
 * a label. Plain coloured shapes: no artwork, no real app, nothing of the TV's own, nothing to
 * press.
 */
final class TourExample extends FrameLayout {
    /** Its size, in dp. */
    static final int W = 400, H = 225;
    private static final int FADE_MS = 600;
    private static final int[] COLOURS = {0xFF7A3B46, 0xFF35506F, 0xFF7D6A35, 0xFF2E6A5E, 0xFF574078, 0xFF8A5133,
            0xFF3C6D8A, 0xFF6B3553, 0xFF4F6B3A, 0xFF8A743C, 0xFF344A86, 0xFF7A4A3A};

    /** The film in it, by its colour. */
    private static final int FILM = 6;

    private final boolean still;
    private final View first, second;
    private final TextView tag;
    private final String[] labels;
    private boolean on;
    private final Runnable flip = new Runnable() {
        @Override public void run() {
            show(!on, !still);
            postDelayed(this, Tour.FLIP_MS);
        }
    };

    /** {@code still}: Reduced motion, the two states change at once instead of fading. */
    TourExample(Context c, int step, boolean still) {
        super(c);
        this.still = still;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS); // the step's line says it
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        setBackground(V.shape(0xFF0A0D18, 13, 0));
        V.round(this, 13);
        FrameLayout a = new FrameLayout(c), b = new FrameLayout(c);
        switch (step) {
            case Tour.PAGE:
                home(a, false, null);
                page(b);
                break;
            case Tour.EVENING:
                home(a, false, "16:45");
                home(b, true, "18:15");
                break;
            default: // the screensaver
                home(a, false, null);
                saver(b);
        }
        labels = labels(step);
        first = a;
        second = b;
        addView(a, new LayoutParams(U.MATCH, U.MATCH));
        addView(b, new LayoutParams(U.MATCH, U.MATCH));
        tag = V.text(c, "", 11, 600, V.TEXT);
        tag.setSingleLine(true);
        tag.setPadding(V.dp(9), V.dp(4), V.dp(9), V.dp(4));
        tag.setBackground(solid(0xCC0A0C12, 11, 0x4DFFFFFF));
        LayoutParams tp = new LayoutParams(U.WRAP, U.WRAP, Gravity.TOP | Gravity.END);
        tp.topMargin = V.dp(9);
        tp.rightMargin = V.dp(9);
        addView(tag, tp);
        // the rim, over everything
        View rim = new View(c);
        rim.setBackground(solid(0, 13, 0x3DFFFFFF));
        addView(rim, new LayoutParams(U.MATCH, U.MATCH));
        show(false, false);
    }

    /** What the label says in each state. */
    static String[] labels(int step) {
        switch (step) {
            case Tour.PAGE: return new String[] {Tr.s(R.string.wn_home), Tr.s(R.string.wn_page)};
            case Tour.EVENING: return new String[] {Tr.s(R.string.wn_sunset), Tr.s(R.string.set_layout_evening)};
            default: return new String[] {Tr.s(R.string.wn_home), Tr.s(R.string.screensaver_title)};
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        removeCallbacks(flip);
        postDelayed(flip, Tour.FLIP_MS);
    }

    @Override protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    /** No more changes: the step went, or something took over. */
    void stop() {
        removeCallbacks(flip);
        first.animate().cancel();
        second.animate().cancel();
    }

    private void show(boolean second, boolean fade) {
        on = second;
        tag.setText(labels[second ? 1 : 0]);
        to(first, second ? 0f : 1f, fade);
        to(this.second, second ? 1f : 0f, fade);
    }

    private static void to(View v, float alpha, boolean fade) {
        v.animate().cancel();
        if (!fade) v.setAlpha(alpha);
        else if (v.getAlpha() != alpha) v.animate().alpha(alpha).setDuration(FADE_MS).withLayer().start();
    }

    // ------------------------------------------------------------------ the films

    /** The film's picture over the whole screen: a little closer on its page ({@code zoom}), warmer and darker in the evening. */
    private void picture(FrameLayout in, float zoom, boolean warm) {
        FrameLayout p = new FrameLayout(getContext());
        int c = warm ? warm(COLOURS[FILM]) : COLOURS[FILM], dark = warm ? warm(0xFF12141D) : 0xFF12141D, far = warm ? warm(0xFF0A0D18) : 0xFF0A0D18;
        View sky = new View(getContext());
        sky.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {c, U.mix(c, dark, 0.77f)}));
        put(p, sky, 0, 0, W, H);
        for (int i = 0; i < 3; i++) put(p, bar(U.mix(c, far, 0.35f + i * 0.2f), 120), -40 + i * 130, 118 + i * 14, 260, 200); // hills
        p.setPivotX(V.dpf(W / 2f));
        p.setPivotY(V.dpf(H / 2f));
        p.setScaleX(zoom);
        p.setScaleY(zoom);
        put(in, p, 0, 0, W, H);
    }

    private static int warm(int c) {
        return Color.rgb(Math.round(Color.red(c) * 0.88f), Math.round(Color.green(c) * 0.84f), Math.round(Color.blue(c) * 0.74f));
    }

    /** Darker at the left and at the bottom, where the words are; {@code left} and {@code bottom}: how much. */
    private void shade(FrameLayout in, int left, int bottom) {
        View l = new View(getContext()), b = new View(getContext());
        l.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {left << 24 | 0x07090E, 0x0007090E}));
        put(in, l, 0, 0, W * 0.62f, H);
        b.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0x0007090E, bottom << 24 | 0x07090E}));
        put(in, b, 0, H / 2f, W, H / 2f);
    }

    /** Home on a film: its name, and the row it's in. {@code time}: with the clock. */
    private void home(FrameLayout in, boolean warm, String time) {
        picture(in, 1, warm);
        shade(in, 0x99, 0xB8);
        if (time != null) {
            put(in, chip(0x8C0C0E14, 9), 20, 12, 46, 17);
            put(in, middle(time, 9.5f, 600, V.TEXT), 20, 12, 46, 17);
        }
        name(in, 62);
        put(in, bar(0x80FFFFFF, 2), 20, 84, 96, 4);
        put(in, bar(0xB3FFFFFF, 2.5f), 20, 138, 84, 5);
        for (int i = 0; i < 4; i++) poster(in, new int[] {FILM, 3, 5, 7}[i], 20 + i * 98, 154, 88, 50);
        ring(in, 20, 154, 88, 50, 6, 3.5f);
    }

    /** The film's page over the same picture: its name, some words, three buttons, and the arrow to what's below. */
    private void page(FrameLayout in) {
        picture(in, 1.045f, false);
        shade(in, 0x99, 0xB8);
        name(in, 70);
        put(in, bar(0x9EFFFFFF, 2), 20, 92, 150, 4);
        put(in, bar(0x6BFFFFFF, 2), 20, 104, 186, 3.5f);
        put(in, bar(0x6BFFFFFF, 2), 20, 113, 140, 3.5f);
        for (int[] b : new int[][] {{20, 78}, {105, 66}, {178, 58}}) {
            put(in, chip(0xC71E232F, 10), b[0], 128, b[1], 20);
            put(in, bar(0xBFFFFFFF, 2), b[0] + 10.5f, 136, b[1] - 21, 4);
        }
        ring(in, 20, 128, 78, 20, 10, 1.5f);
        put(in, middle("\u2193", 9, 600, 0xBFFFFFFF), 180, 200, 40, 18);
    }

    /** The screensaver, still on that film: clearer, with its name small and the time. */
    private void saver(FrameLayout in) {
        picture(in, 1, false);
        shade(in, 0x33, 0x57);
        put(in, bar(0x99FFFFFF, 2), 20, 200, 74, 4);
        put(in, middle("21:04", 15, 400, 0xD9FFFFFF), 330, 186, 56, 24);
    }

    private void name(FrameLayout in, float y) {
        put(in, bar(0xE6FFFFFF, 4), 20, y, 138, 11);
    }

    private TextView middle(String s, float size, int weight, int colour) {
        TextView t = V.text(getContext(), s, size, weight, colour);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        return t;
    }

    // ------------------------------------------------------------------ pieces

    private void poster(FrameLayout in, int n, float x, float y, float w, float h) {
        View v = new View(getContext());
        int c = COLOURS[n % COLOURS.length];
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {c, U.mix(c, 0xFF12141D, 0.77f)});
        g.setCornerRadius(V.dpf(Math.min(6, w / 8)));
        v.setBackground(g);
        put(in, v, x, y, w, h);
    }

    /** A small dark plate: the clock's, a button's. */
    private View chip(int colour, float radius) {
        View v = new View(getContext());
        v.setBackground(solid(colour, radius, 0x3DFFFFFF));
        return v;
    }

    /** A line or a spot that stands for words or a sign. */
    private View bar(int colour, float radius) {
        View v = new View(getContext());
        v.setBackground(solid(colour, radius, 0));
        return v;
    }

    /** A plain shape, the same in every finish: the example is a drawing, not a panel. */
    private static GradientDrawable solid(int fill, float radius, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(V.dpf(radius));
        if (stroke != 0) g.setStroke(Math.max(1, V.dp(0.75f)), stroke);
        return g;
    }

    /** The highlight around a card or a button, {@code out} outside it. */
    private void ring(FrameLayout in, float x, float y, float w, float h, float radius, float out) {
        View v = new View(getContext());
        GradientDrawable g = solid(0, radius + out, 0);
        g.setStroke(Math.max(1, V.dp(1.75f)), V.FOCUS);
        v.setBackground(g);
        put(in, v, x - out, y - out, w + 2 * out, h + 2 * out);
    }

    /** {@code v} at a place in the example, in dp; a size of -1 is as large as it needs. */
    private static void put(FrameLayout in, View v, float x, float y, float w, float h) {
        LayoutParams lp = new LayoutParams(w < 0 ? U.WRAP : V.dp(w), h < 0 ? U.WRAP : V.dp(h), Gravity.TOP | Gravity.LEFT);
        lp.leftMargin = V.dp(x);
        lp.topMargin = V.dp(y);
        in.addView(v, lp);
    }
}
