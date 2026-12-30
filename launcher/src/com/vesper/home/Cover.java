package com.vesper.home;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;

import java.util.Locale;

/**
 * A poster or card that has no picture, or whose picture couldn't be had: a dark colour made from its name, the name large and
 * its year. The same every time, and a row of them isn't stamped: twelve colours, and three ways to set the words. Not while a
 * picture is on its way, nor for one Home let go of: only {@link #answer} puts it up. It stands behind the picture's place, and
 * its words are laid out as it goes up (and again when that place gets another size), so a card that has a picture costs
 * nothing more, and nothing is made while drawing.
 */
final class Cover extends Drawable implements View.OnLayoutChangeListener {
    /** The light in the corner; the rest of the cover is {@link #ground} of it. */
    static final int[] LIGHT = {0xFF33486B, 0xFF5A3347, 0xFF2C5548, 0xFF5E4527, 0xFF453764, 0xFF225468,
            0xFF693A32, 0xFF42542F, 0xFF3A4877, 0xFF573062, 0xFF245657, 0xFF67502B};
    /** Where the words stand: name and year at the bottom; the name at the top; both in the middle. */
    static final int BOTTOM = 0, TOP = 1, MIDDLE = 2, PLACES = 3;
    /** From one line to the next, in letters' sizes, and in the font's own lines. */
    static final float LINE = 1.16f, FONT_LINE = 1.366f;
    /** Only a word that's too long for a narrow poster makes the name this small (dp). */
    static final float LEAST = 8.5f;

    private final String title, year;
    private final int w, h;
    private final View[] over;
    private final TextPaint namePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG), yearPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint paint = new Paint();
    private StaticLayout name, when;
    private float x, nameY, whenY;

    private Cover(ImageView iv, int w, int h, String title, String year, View[] over) {
        this.w = w;
        this.h = h;
        this.title = title == null ? "" : title.trim();
        this.year = year == null ? "" : year;
        this.over = over;
        namePaint.setTypeface(V.font(iv.getContext(), 700));
        namePaint.setColor(V.TEXT);
        yearPaint.setTypeface(V.font(iv.getContext(), 500));
        yearPaint.setColor(U.alpha(V.TEXT, 0.72f));
    }

    /** The cover of {@code iv}, {@code w} x {@code h}, for if it needs one. {@code over}: words over the picture that say the same, away while the cover's up. */
    static void ready(ImageView iv, int w, int h, String title, String year, View... over) {
        iv.setTag(new Cover(iv, w, h, title, year, over));
    }

    /** The answer for {@code iv}: its picture, also in place of a cover that was up; or none (null): its cover. */
    static void answer(ImageView iv, Bitmap b) {
        if (b != null) iv.setImageBitmap(b);
        if (!(iv.getTag() instanceof Cover)) return;
        Cover c = (Cover) iv.getTag();
        if (up(iv)) iv.removeOnLayoutChangeListener((Cover) iv.getBackground());
        if (b == null) {
            boolean there = iv.getWidth() > 0 && iv.getHeight() > 0; // else its place comes as it was asked for
            c.setBounds(0, 0, there ? iv.getWidth() : c.w, there ? iv.getHeight() : c.h); // lays out its words now; the view asks for the same size when it's drawn
            iv.addOnLayoutChangeListener(c);
        }
        iv.setBackground(b == null ? c : null);
        for (View v : c.over) v.setVisibility(b == null ? View.GONE : View.VISIBLE);
    }

    @Override public void onLayoutChange(View v, int l, int t, int r, int b, int wasL, int wasT, int wasR, int wasB) {
        if (v.getBackground() == this) setBounds(0, 0, r - l, b - t); // the same size: nothing happens
    }

    static boolean up(ImageView iv) { return iv.getBackground() instanceof Cover; }

    // ---- what it looks like: from the name alone

    private static int pick(String title) {
        int h = title.trim().toLowerCase(Locale.ROOT).hashCode();
        h = (h ^ h >>> 16) * 0x45D9F3B;
        return (h ^ h >>> 16) & 0x7FFFFFFF;
    }

    static int light(String title) { return LIGHT[pick(title) % LIGHT.length]; }

    static int place(String title) { return pick(title) / LIGHT.length % PLACES; }

    /** The dark of it: a good third of its light. */
    static int ground(int light) {
        int c = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) c = c << 8 | Math.round((light >> shift & 0xFF) * 0.38f + (0x0A0C12 >> shift & 0xFF) * 0.62f);
        return c;
    }

    /**
     * What a line can break between: words, each but the last with its space. Japanese, Chinese and Thai have none, so those
     * go by their own rules: 千と千尋の神隠し isn't one long word.
     */
    static String[] parts(String title) {
        java.util.List<String> all = new java.util.ArrayList<>();
        for (String word : title.trim().split("(?<=\\s)(?=\\S)")) {
            if (!word.codePoints().anyMatch(Cover::spaceless)) { all.add(word); continue; }
            java.text.BreakIterator at = java.text.BreakIterator.getLineInstance(Locale.ROOT);
            at.setText(word);
            for (int from = at.first(), to = at.next(); to != java.text.BreakIterator.DONE; from = to, to = at.next()) all.add(word.substring(from, to));
        }
        return all.toArray(new String[0]);
    }

    static boolean spaceless(int c) {
        if (c < 0x0E00) return false;
        Character.UnicodeScript s = Character.UnicodeScript.of(c);
        return s == Character.UnicodeScript.HAN || s == Character.UnicodeScript.HIRAGANA || s == Character.UnicodeScript.KATAKANA || s == Character.UnicodeScript.THAI;
    }

    /** On how many lines words this wide (at size 1), with these gaps behind them, come at {@code px}. */
    static int lines(float[] words, float[] gaps, float px, int width) {
        int n = 1;
        float at = 0f;
        for (int i = 0; i < words.length; i++) {
            if (at > 0f && at + words[i] * px > width) {
                n++;
                at = 0f;
            }
            at += (words[i] + gaps[i]) * px;
        }
        return n;
    }

    /** How many lines there's room for. */
    static int room(float px, float high) { return Math.max(1, (int) Math.floor((high - (FONT_LINE - LINE) * px) / (LINE * px))); }

    /** The name's size: the largest, from {@code big} to {@code small}, at which all of it fits; a word that's too long makes it smaller still. */
    static float size(float[] words, float[] gaps, float big, float small, float least, int width, float high) {
        float longest = 0f;
        for (float w : words) longest = Math.max(longest, w);
        float px = Math.max(big, small);
        while (px > small && (longest * px > width || lines(words, gaps, px, width) > room(px, high))) px = Math.max(small, px - 1f);
        return longest * px > width ? Math.max(least, width / longest) : px;
    }

    @Override protected void onBoundsChange(Rect b) {
        name = when = null;
        int w = b.width(), h = b.height(), pad = Math.max(V.dp(5), Math.min(V.dp(9), Math.round(w * 0.11f))), wide = w - 2 * pad;
        if (wide <= 0 || h <= 0) return;
        int light = light(title), place = place(title);
        float gx = place == BOTTOM ? 0.8f : place == TOP ? 0.9f : 0.5f, gy = place == TOP ? 0.95f : 0.04f;
        paint.setShader(new RadialGradient(b.left + w * gx, b.top + h * gy, Math.max(w, h) * 0.95f, light, ground(light), Shader.TileMode.CLAMP));
        Layout.Alignment to = place == MIDDLE ? Layout.Alignment.ALIGN_CENTER : Layout.Alignment.ALIGN_NORMAL;
        int below = Math.max(pad, V.dp(9)); // a card's progress runs under it
        yearPaint.setTextSize(V.dpf(V.SMALL));
        if (!year.isEmpty()) when = StaticLayout.Builder.obtain(year, 0, year.length(), yearPaint, wide).setAlignment(to).setIncludePad(false).setMaxLines(1).build();
        int whenH = when == null ? 0 : when.getHeight() + V.dp(1);
        String[] parts = parts(title);
        float[] words = new float[parts.length], gaps = new float[parts.length];
        namePaint.setTextSize(100f);
        namePaint.setTextScaleX(1f); // the size before this one may have squeezed it
        float space = namePaint.measureText(" ") / 100f;
        for (int i = 0; i < parts.length; i++) {
            String word = parts[i].trim();
            words[i] = namePaint.measureText(word) / 100f;
            if (word.length() < parts[i].length()) gaps[i] = space;
        }
        float big = Math.min(V.dpf(20), h > w ? w * 0.21f : h * 0.27f), high = h - pad - below - whenH, longest = 0f;
        float px = size(words, gaps, big, V.dpf(V.SMALL), V.dpf(LEAST), wide, high);
        if (when != null && lines(words, gaps, px, wide) > room(px, high)) { // a long name on a small card: the year makes room for it
            when = null;
            whenH = 0;
            high = h - pad - below;
            px = size(words, gaps, big, V.dpf(V.SMALL), V.dpf(LEAST), wide, high);
        }
        for (float one : words) longest = Math.max(longest, one * px);
        namePaint.setTextSize(px);
        namePaint.setTextScaleX(V.narrower(longest, wide));
        name = StaticLayout.Builder.obtain(title, 0, title.length(), namePaint, wide).setAlignment(to).setIncludePad(false)
                .setLineSpacing(0f, LINE / FONT_LINE).setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                .setMaxLines(room(px, high)).setEllipsize(TextUtils.TruncateAt.END).build();
        x = b.left + pad;
        float all = name.getHeight() + whenH;
        nameY = b.top + (place == TOP ? pad : place == MIDDLE ? (h - all) / 2f : h - below - all);
        whenY = place == TOP ? b.top + h - below - whenH : nameY + name.getHeight() + V.dp(1);
    }

    @Override public void draw(Canvas c) {
        if (name == null) return;
        c.drawRect(getBounds(), paint);
        c.save();
        c.translate(x, nameY);
        name.draw(c);
        if (when != null) {
            c.translate(0f, whenY - nameY);
            when.draw(c);
        }
        c.restore();
    }

    @Override public void setAlpha(int a) {}
    @Override public void setColorFilter(ColorFilter f) {}
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
