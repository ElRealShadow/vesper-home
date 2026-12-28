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
            case Tour.ORDER:
                rows(a, 0, 1, 2);
                rows(b, 2, 0, 1);
                break;
            case Tour.COLLECTION:
                classic(a, false);
                classic(b, true);
                break;
            case Tour.MUSIC:
                film(a);
                cover(b);
                break;
            case Tour.RECENT:
                gear(a);
                recent(b);
                break;
            default: // Settings
                settings(a, false);
                settings(b, true);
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
            case Tour.ORDER: return new String[] {Tr.s(R.string.hm_continue_action), Tr.s(R.string.hm_services_short)}; // what comes first
            case Tour.COLLECTION: return new String[] {Tr.s(R.string.hm_services), Tr.s(R.string.set_layout_collections)};
            case Tour.MUSIC: return new String[] {Tr.s(R.string.ambient_music_pictures), Tr.s(R.string.ambient_music_cover)};
            case Tour.RECENT: return new String[] {"OK", Tr.s(R.string.hm_quick_recents)};
            default: return new String[] {Tr.s(R.string.page_layout), Tr.s(R.string.sec_clock_weather)};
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

    // ------------------------------------------------------------------ the order of the rows

    /** Home's three rows below each other: 0 Continue watching, 1 the Watchlist, 2 the streaming services. */
    private void rows(FrameLayout in, int... order) {
        for (int at = 0; at < order.length; at++) {
            float y = 26 + at * 66; // clear of the label
            put(in, bar(0xB3FFFFFF, 2.5f), 20, y, order[at] == 0 ? 84 : order[at] == 1 ? 52 : 68, 5);
            for (int i = 0; i < 5; i++) {
                float x = 20 + i * 82;
                if (order[at] == 2) {
                    service(in, i, x, y + 13, 73, 42);
                    continue;
                }
                poster(in, i + order[at] * 5, x, y + 13, 73, 42);
                if (order[at] == 0) put(in, bar(V.themeAccent, 1.5f), x + 6, y + 48, 52 - i * 9, 3); // how far you are
            }
        }
        ring(in, 20, 39, 73, 42, 6);
    }

    /** A streaming service's tile: a mark on glass, nobody's logo. */
    private void service(FrameLayout in, int n, float x, float y, float w, float h) {
        put(in, bar(0x1FFFFFFF, 6), x, y, w, h);
        float mark = 24 + n % 3 * 8;
        put(in, bar(U.mix(COLOURS[(n * 3 + 1) % COLOURS.length], 0xFFFFFFFF, 0.55f), 3), x + (w - mark) / 2, y + h / 2 - 4, mark, 8);
    }

    // ------------------------------------------------------------------ a collection in Classic

    /** The Classic layout: your apps, then the streaming services or the folders of one collection, then a row of films. */
    private void classic(FrameLayout in, boolean collection) {
        for (int i = 0; i < 5; i++) {
            put(in, bar(0x1FFFFFFF, 11), 20 + i * 74, 42, 66, 22);
            put(in, bar(COLOURS[i + 3], 7), 24 + i * 74, 46, 14, 14);
            put(in, bar(0x80FFFFFF, 2), 43 + i * 74, 51, 32, 4);
        }
        put(in, bar(0xB3FFFFFF, 2.5f), 20, 82, collection ? 56 : 84, 5);
        for (int i = 0; i < 5; i++) {
            float x = 20 + i * 82;
            if (collection) poster(in, i * 2 + 1, x, 95, 73, 44);
            else service(in, i, x, 95, 73, 44);
            if (collection) put(in, bar(0xD9FFFFFF, 2), x + 8, 125, i % 2 == 0 ? 40 : 30, 5); // the folder's name, on its cover
        }
        put(in, bar(0xB3FFFFFF, 2.5f), 20, 158, 62, 5);
        for (int i = 0; i < 5; i++) poster(in, i + 6, 20 + i * 82, 171, 73, 44);
        ring(in, 20, 95, 73, 44, 6);
    }

    // ------------------------------------------------------------------ the album cover

    /** Ambient as it was: a film's picture over the whole screen. */
    private void film(FrameLayout in) {
        poster(in, 6, 0, 0, W, H);
        for (int i = 0; i < 3; i++) put(in, bar(U.mix(COLOURS[6], 0xFF0A0D18, 0.35f + i * 0.2f), 120), -40 + i * 130, 118 + i * 14, 260, 200); // hills
        put(in, bar(0x99FFFFFF, 2), 20, 200, 74, 4);
        clock(in);
    }

    /** With music on: the cover, its colours around it, the song and who made it below. */
    private void cover(FrameLayout in) {
        View glow = new View(getContext());
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0xFF5A2F2A, 0xFF24141F, 0xFF0A0D18});
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setGradientRadius(V.dp(230));
        g.setGradientCenter(0.5f, 0.42f);
        glow.setBackground(g);
        put(in, glow, 0, 0, W, H);
        put(in, bar(0xFFC4553A, 6), 146, 34, 108, 108);
        put(in, bar(0xFFF2D29A, 32), 168, 56, 64, 64);
        put(in, bar(0xFFC4553A, 12), 188, 76, 24, 24);
        put(in, bar(0xE6FFFFFF, 2.5f), 158, 155, 84, 6);
        put(in, bar(0x80FFFFFF, 2), 174, 169, 52, 5);
        clock(in);
    }

    private void clock(FrameLayout in) {
        put(in, middle("21:04", 15, 400, 0xD9FFFFFF), 330, 186, 56, 24);
    }

    // ------------------------------------------------------------------ recent apps

    /** The menu under the gear, the highlight on Recent apps. */
    private void gear(FrameLayout in) {
        poster(in, 4, 0, 0, W, H);
        put(in, bar(0x8C000000, 0), 0, 0, W, H);
        put(in, bar(0x33FFFFFF, 11), 322, 12, 22, 22);
        put(in, bar(0xFFFFFFFF, 5), 328, 18, 10, 10);
        ring(in, 322, 12, 22, 22, 11);
        panel(in, 158, 44, 186, 158, 12);
        for (int i = 0; i < 4; i++) put(in, bar(0x80FFFFFF, 2.5f), 176, 64 + i * 25, 92 - i % 3 * 18, 5);
        TextView t = V.text(getContext(), Tr.s(R.string.hm_quick_recents), 11, 700, V.TEXT);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(V.dp(10), 0, V.dp(6), 0);
        t.setBackground(solid(0x24FFFFFF, 7, 0));
        put(in, t, 166, 165, 170, 27);
        ring(in, 166, 165, 170, 27, 7);
    }

    /** The list: a sign and a name for each app, the latest first. */
    private void recent(FrameLayout in) {
        poster(in, 4, 0, 0, W, H);
        put(in, bar(0x8C000000, 0), 0, 0, W, H);
        panel(in, 105, 43, 190, 158, 12);
        for (int i = 0; i < 4; i++) {
            float y = 54 + i * 35;
            put(in, bar(i == 0 ? 0x24FFFFFF : 0x14FFFFFF, 7), 115, y, 170, 30);
            put(in, bar(U.mix(COLOURS[i * 2 + 1], 0xFFFFFFFF, 0.25f), 4), 124, y + 7, 16, 16);
            put(in, bar(0xB3FFFFFF, 2.5f), 149, y + 12, 84 - i % 3 * 20, 6);
        }
        ring(in, 115, 54, 170, 30, 7);
    }

    // ------------------------------------------------------------------ Settings

    /** The page list, and beside it the subjects with what's set, the highlight on the third; or that one's short page. */
    private void settings(FrameLayout in, boolean open) {
        panel(in, 22, 34, 356, 176, 12);
        put(in, bar(0x26FFFFFF, 0), 138, 35, 1, 174);
        for (int i = 0; i < 5; i++) {
            float y = 52 + i * 29;
            if (i == 1) put(in, bar(0x24FFFFFF, 7), 31, y - 8, 99, 23);
            put(in, bar(i == 1 ? V.themeAccent : 0x80FFFFFF, 2), 40, y, 7, 7);
            put(in, bar(i == 1 ? 0xE6FFFFFF : 0x80FFFFFF, 2.5f), 54, y + 1, 62 - i % 3 * 14, 5);
        }
        for (int i = 0; i < 4; i++) {
            float y = 48 + i * 38;
            put(in, bar(0xCCFFFFFF, 2.5f), 160, open ? y + 10 : y + 5, 92 - i % 3 * 18, 5);
            if (!open) put(in, bar(0x66FFFFFF, 2), 160, y + 17, 128 - i % 2 * 26, 4);
            else {
                put(in, bar(i == 2 ? 0x40FFFFFF : V.themeAccent, 6.5f), 333, y + 6, 24, 13);
                put(in, bar(i == 2 ? 0xB3FFFFFF : 0xFF10131E, 4.5f), i == 2 ? 335 : 346, y + 8, 9, 9);
            }
        }
        ring(in, 151, open ? 47 : 123, 214, 28, 7);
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
