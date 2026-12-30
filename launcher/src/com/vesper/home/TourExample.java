package com.vesper.home;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * The small example beside a step of the walkthrough ({@link Tour}): two states drawn here, one after the other, with
 * a label. Plain coloured shapes and an invented channel: no artwork, no real app, nothing of the TV's own, nothing to
 * press.
 */
final class TourExample extends FrameLayout {
    /** Its size, in dp. */
    static final int W = 400, H = 225;
    private static final int FADE_MS = 600;
    private static final int[] COLOURS = {0xFF7A3B46, 0xFF35506F, 0xFF7D6A35, 0xFF2E6A5E, 0xFF574078, 0xFF8A5133,
            0xFF3C6D8A, 0xFF6B3553, 0xFF4F6B3A, 0xFF8A743C, 0xFF344A86, 0xFF7A4A3A};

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
            case Tour.APPS: // as in the guide, these two
                put(a, new SetupPicture(c, SetupPicture.SCAN), 0, 0, W, H);
                put(b, new SetupPicture(c, SetupPicture.SIGN_IN), 0, 0, W, H);
                break;
            case Tour.LINK:
                put(a, new SetupPicture(c, SetupPicture.WHO), 0, 0, W, H);
                put(b, new SetupPicture(c, SetupPicture.ON_HOME), 0, 0, W, H);
                break;
            case Tour.SAVED:
                saved(a);
                all(b);
                break;
            case Tour.LOOK:
                film(a, 6);
                film(b, 11);
                break;
            default: // Back to undo
                watching(a, true);
                watching(b, false);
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
            case Tour.APPS: return new String[] {Tr.s(R.string.su_pic_scan), Tr.s(R.string.su_pic_sign)};
            case Tour.LINK: return new String[] {Tr.s(R.string.su_pic_who), Tr.s(R.string.su_on_own)};
            case Tour.SAVED: return new String[] {Tr.s(R.string.hm_watchlist), Tr.s(R.string.hm_see_all)};
            case Tour.LOOK: return new String[] {"\u25c0", "\u25b6"}; // the buttons, as All apps shows them
            default: return new String[] {Tr.s(R.string.hm_cw_hidden), Tr.s(R.string.cw_continue_watching)};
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

    // ------------------------------------------------------------------ the Watchlist

    /** Home: a film, and below it the row with what you saved. */
    private void saved(FrameLayout in) {
        poster(in, 6, 0, 0, W, 132);
        put(in, bar(0xE6FFFFFF, 4), 20, 62, 138, 11);
        put(in, bar(0x80FFFFFF, 2), 20, 84, 96, 4);
        put(in, bar(0xB3FFFFFF, 2.5f), 20, 122, 58, 5);
        for (int i = 0; i < 6; i++) poster(in, i, 20 + i * 66, 138, 56, 80);
        ring(in, 20, 138, 56, 80, 6);
    }

    /** See all: every one of them, row after row. */
    private void all(FrameLayout in) {
        put(in, bar(0xB3FFFFFF, 2.5f), 20, 18, 78, 6);
        for (int i = 0; i < 21; i++) poster(in, i, 20 + i % 7 * 54, 38 + i / 7 * 70, 44, 62);
        ring(in, 20, 38, 44, 62, 6);
    }

    // ------------------------------------------------------------------ Ambient

    /** A film's picture over the whole screen, with the time. */
    private void film(FrameLayout in, int n) {
        poster(in, n, 0, 0, W, H);
        for (int i = 0; i < 3; i++) put(in, bar(U.mix(COLOURS[n], 0xFF0A0D18, 0.35f + i * 0.2f), 120), (n == 6 ? -40 : 90) + i * (n == 6 ? 130 : -70), 118 + i * 14, 260, 200); // hills
        put(in, bar(0x99FFFFFF, 2), 20, 200, 74, 4);
        put(in, middle("21:04", 15, 400, 0xD9FFFFFF), 330, 186, 56, 24);
    }

    // ------------------------------------------------------------------ Back to undo

    /** What you're watching; {@code hidden}: without the first one, gone a moment ago. */
    private void watching(FrameLayout in, boolean hidden) {
        poster(in, 4, 0, 0, W, H);
        put(in, bar(0x8C000000, 0), 0, 0, W, H);
        put(in, bar(0xE6FFFFFF, 4), 20, 62, 138, 11);
        put(in, bar(0x80FFFFFF, 2), 20, 84, 96, 4);
        put(in, bar(0xB3FFFFFF, 2.5f), 20, 122, 84, 5);
        for (int i = 0; i < 3; i++) {
            int n = hidden ? i + 1 : i;
            poster(in, n * 2 + 1, 20 + i * 130, 138, 118, 67);
            put(in, bar(V.themeAccent, 1.5f), 29 + i * 130, 194, 84 - n * 17, 3);
        }
        ring(in, 20, 138, 118, 67, 6);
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

    /** The highlight around a card, a little outside it. */
    private void ring(FrameLayout in, float x, float y, float w, float h, float radius) {
        View v = new View(getContext());
        GradientDrawable g = solid(0, radius + 3.5f, 0);
        g.setStroke(Math.max(1, V.dp(1.75f)), V.FOCUS);
        v.setBackground(g);
        put(in, v, x - 3.5f, y - 3.5f, w + 7, h + 7);
    }

    /** {@code v} at a place in the example, in dp; a size of -1 is as large as it needs. */
    private static void put(FrameLayout in, View v, float x, float y, float w, float h) {
        LayoutParams lp = new LayoutParams(w < 0 ? U.WRAP : V.dp(w), h < 0 ? U.WRAP : V.dp(h), Gravity.TOP | Gravity.LEFT);
        lp.leftMargin = V.dp(x);
        lp.topMargin = V.dp(y);
        in.addView(v, lp);
    }
}
