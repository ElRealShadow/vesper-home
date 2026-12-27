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
    /** What's typed to find the invented channels. */
    private static final String TYPED = "Tide";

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
            case Tour.COLLECTIONS:
                shelves(a, 3);
                shelves(b, 2);
                break;
            case Tour.SEE_ALL:
                seeAll(a, false);
                seeAll(b, true);
                break;
            case Tour.CHANNEL:
                menu(a);
                found(b);
                break;
            default: // today's games
                watchlist(a);
                games(b);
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
            case Tour.COLLECTIONS: return new String[] {Tr.s(R.string.count_of_max, 3, 3), Tr.s(R.string.count_of_max, 2, 3)};
            case Tour.SEE_ALL: return new String[] {Tr.s(R.string.see_all_end), Tr.s(R.string.see_all_start)};
            case Tour.CHANNEL: return new String[] {"OK", Tr.s(R.string.gd_find)};
            default: return new String[] {Tr.s(R.string.off), Tr.s(R.string.on)};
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

    // ------------------------------------------------------------------ your collections

    /** A shelf for each collection that shows, a tile for each of its folders. */
    private void shelves(FrameLayout in, int n) {
        for (int row = 0; row < n; row++) {
            float y = 22 + row * 66;
            put(in, bar(0xB3FFFFFF, 2.5f), 20, y, row == 0 ? 84 : row == 1 ? 62 : 74, 5);
            for (int i = 0; i < 5; i++) {
                float x = 20 + i * 82;
                poster(in, i + row * 4, x, y + 13, 73, 41);
                put(in, bar(0xD9FFFFFF, 2), x + 7, y + 42, i % 2 == 0 ? 38 : 28, 4);
            }
        }
        ring(in, 20, 35, 73, 41, 6);
    }

    // ------------------------------------------------------------------ See all

    /** A row with the See all card behind its last title, or before its first. */
    private void seeAll(FrameLayout in, boolean first) {
        put(in, bar(0xD9FFFFFF, 3), 20, 66, 96, 7);
        for (int i = 0; i < 5; i++) poster(in, i + 2, first ? 94 + i * 74 : i * 74 - 54, 88, 63, 95);
        float x = first ? 20 : 316;
        TextView all = middle(Tr.s(R.string.hm_see_all), 10.5f, 700, V.TEXT);
        all.setSingleLine(false);
        all.setMaxLines(2); // "Alles bekijken" is wider than a poster, as on the real card
        all.setPadding(V.dp(3), 0, V.dp(3), 0);
        all.setBackground(solid(0x14FFFFFF, 6, 0x4DFFFFFF));
        put(in, all, x, 88, 63, 95);
        ring(in, x, 88, 63, 95, 6);
    }

    // ------------------------------------------------------------------ a channel by its name

    /** The TV guide with its second menu open, the highlight on Find channel. */
    private void menu(FrameLayout in) {
        guide(in, 6);
        panel(in, 92, 44, 170, 158, 12);
        TextView t = V.text(getContext(), Tr.s(R.string.gd_find), 12, 700, V.TEXT);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(V.dp(9), 0, V.dp(6), 0);
        t.setBackground(solid(0x24FFFFFF, 7, 0));
        put(in, t, 100, 53, 154, 26);
        ring(in, 100, 53, 154, 26, 7);
        for (int i = 0; i < 4; i++) put(in, bar(0x80FFFFFF, 2.5f), 109, 95 + i * 25, 82 - i % 3 * 16, 5);
    }

    /** The guide with only the channels that have what's typed in their name. */
    private void found(FrameLayout in) {
        guide(in, 2);
        put(in, middle("\u201c" + TYPED + "\u201d", 11, 700, V.TEXT), 92, 16, 64, 22);
        ring(in, 20, 62, 360, 24, 6);
    }

    /** The guide: its menus along the top, and a line for each channel. */
    private void guide(FrameLayout in, int channels) {
        for (int i = 0; i < 3; i++) put(in, bar(i == 1 ? 0x33FFFFFF : 0x1FFFFFFF, 11), 20 + i * 72, 16, 64, 22);
        for (int i = 0; i < channels; i++) {
            float y = 62 + i * 27;
            put(in, bar(COLOURS[i + 1], 4), 20, y, 62, 24);
            float x = 88;
            for (int p = 0; p < 3; p++) {
                float w = p == (i + 1) % 3 ? 126 : 80;
                put(in, bar(0x1FFFFFFF, 4), x, y, w, 24);
                put(in, bar(0x73FFFFFF, 2), x + 8, y + 10, w * 0.45f, 4);
                x += w + 3;
            }
        }
    }

    // ------------------------------------------------------------------ today's games

    /** The shelf as it was: your Watchlist. */
    private void watchlist(FrameLayout in) {
        label(in, Tr.s(R.string.hm_watchlist), 12, 20, 52);
        for (int i = 0; i < 5; i++) poster(in, i, 20 + i * 74, 81, 63, 95);
        ring(in, 20, 81, 63, 95, 6);
    }

    /** The same shelf with the games: one that's on, with its score, and three that start later. */
    private void games(FrameLayout in) {
        label(in, Tr.s(R.string.hm_games), 12, 20, 52);
        String[] says = {"2 \u2013 1", "19:00", "20:45", "21:00"};
        for (int i = 0; i < 4; i++) {
            float x = 20 + i * 112;
            poster(in, i + 3, x, 81, 101, 57);
            put(in, middle(says[i], 13, 700, V.TEXT), x, 100, 101, 19);
        }
        ring(in, 20, 81, 101, 57, 6);
        put(in, bar(0xD9FFFFFF, 2.5f), 20, 158, 118, 6);
        put(in, bar(0x73FFFFFF, 2), 20, 172, 78, 5);
    }

    private TextView middle(String s, float size, int weight, int colour) {
        TextView t = V.text(getContext(), s, size, weight, colour);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        return t;
    }

    private void panel(FrameLayout in, float x, float y, float w, float h, float radius) {
        View v = new View(getContext());
        v.setBackground(solid(0xF510131E, radius, 0x40FFFFFF));
        put(in, v, x, y, w, h);
    }

    // ------------------------------------------------------------------ pieces

    private void label(FrameLayout in, String s, float size, float x, float y) {
        TextView t = V.text(getContext(), s, size, 700, V.TEXT);
        t.setSingleLine(true);
        put(in, t, x, y, -1, -1);
    }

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
