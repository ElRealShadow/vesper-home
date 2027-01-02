package com.vesper.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The album cover in Ambient while music plays (1.9.4): large and still, in a dark, soft glow of its
 * own colours, with the song and the artist under it. It lies over the pictures and the film's name, under the clock.
 * Home's Ambient and the TV's screensaver both use it; only with the choice made (Settings, While music plays) and
 * Android's notification access allowed. It shows what the music app hands over, keeps it in memory only and sends
 * nothing: a song without a picture of its own leaves the pictures up. Over another song's cover it waits a moment first
 * (1.10.1): many apps send a song first and its picture a second or two later.
 */
final class AmbientCover {
    /** Told when the cover comes up, and when it goes. */
    interface Up {
        void up(boolean up);
    }

    /** The music stopped (paused, or on its way to the next album): the cover stays this long, then the pictures are back. */
    static final long LINGER_MS = 8_000;
    /** A song without a picture (yet): so long the cover before it stays (1.10.1). */
    static final long LATE_MS = 3_000;
    private static final int FADE_MS = 900, SWAP_MS = 400;
    /** The cover's side, as part of the screen's height, and the most the words take of its width: clear of the clock's corner. */
    static final float SIDE = 0.50f, WORDS_W = 0.46f;
    /** The glow's own size: a few pixels, blurred, stretched over the screen. */
    static final int GLOW_W = 96, GLOW_H = 54;
    /** How much of the cover's light the glow keeps, behind the cover and in the corners: white words read on a white cover's glow. */
    static final float GLOW_MID = 0.40f, GLOW_EDGE = 0.14f;

    private final Up tell;
    private final Context context;
    private final FrameLayout layer, inner;
    private final LinearLayout card;
    private final ImageView glow, cover;
    private final TextView song, artist;
    private final NowPlaying playing;
    private final int most;
    private boolean on, up, swapping, late;
    /** Each song told: a glow still being made for an earlier one is dropped. */
    private int gen;
    private String title, by;
    private Bitmap art, light;

    /** Added to {@code into} on top of what's there, hidden. */
    AmbientCover(Context c, FrameLayout into, Up tell) {
        this.tell = tell;
        context = c;
        most = Math.round(U.H * SIDE);
        layer = new FrameLayout(c);
        layer.setBackgroundColor(Color.BLACK);
        inner = new FrameLayout(c);
        layer.addView(inner, U.flp(U.MATCH, U.MATCH, Gravity.CENTER));
        glow = V.image(c, ImageView.ScaleType.FIT_XY);
        inner.addView(glow, U.flp(U.MATCH, U.MATCH, Gravity.CENTER));
        card = U.col(c);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        cover = V.image(c, ImageView.ScaleType.CENTER_CROP);
        V.round(cover, 10);
        card.addView(cover, new LinearLayout.LayoutParams(most, most));
        song = words(c, 21, 600, V.TEXT, 20);
        artist = words(c, 14, 500, U.alpha(V.TEXT, 0.72f), 4);
        inner.addView(card, U.flp(U.WRAP, U.WRAP, Gravity.CENTER));
        layer.setAlpha(0f);
        layer.setVisibility(View.GONE);
        into.addView(layer, U.flp(U.MATCH, U.MATCH, Gravity.CENTER));
        playing = new NowPlaying(c, this::song);
    }

    private TextView words(Context c, float sp, int weight, int color, float gap) {
        TextView t = V.text(c, "", sp, weight, color);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setMaxWidth(Math.round(U.W * WORDS_W));
        t.setShadowLayer(V.dpf(10), 0, V.dpf(1.5f), 0x99000000);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
        p.topMargin = V.dp(gap);
        card.addView(t, p);
        return t;
    }

    /** The cover is on screen, instead of the pictures. */
    boolean up() {
        return up;
    }

    /** Any of it is still to be seen, also while it fades: OK opens nothing behind it. */
    boolean seen() {
        return layer.getVisibility() == View.VISIBLE;
    }

    /** Left (-1) and Right (1) while the cover is up: the song before, or the next one. False: its app can't be told. */
    boolean skip(int by) {
        return up && playing.skip(by);
    }

    /** Ambient begins: listens to the music until {@link #stop}. */
    void start() {
        on = true;
        playing.covers(most);
        playing.start();
    }

    /** Ambient ends: lets go of the music, and of the cover once it's out of sight. */
    void stop(int fadeMs) {
        on = false;
        gen++;
        U.MAIN.removeCallbacks(away);
        playing.stop();
        go(fadeMs);
    }

    /** Each minute, like the clock: a little to the side, so nothing stays in one place on the screen. */
    void nudge(int step) {
        if (!up) return;
        float[] n = Ambient.nudge(step);
        card.animate().translationX(V.dpf(n[0])).translationY(V.dpf(n[1])).setDuration(1800).start();
        evening();
    }

    /**
     * How large a cover shows that came {@code source} pixels wide: at most {@code most}, and at most half as large
     * again as it came, so a small one stays sharp; never smaller than two fifths of {@code most}: the glow does the rest.
     */
    static int side(int source, int most) {
        return Math.max(most * 2 / 5, Math.min(most, source * 3 / 2));
    }

    private final Runnable away = () -> go(FADE_MS);

    /** What the music does now; {@code name} null: it stopped. */
    private void song(String name, String who, Bitmap picture) {
        if (!on) return;
        final int g = ++gen;
        boolean bare = name != null && picture == null;
        if (bare && late) { // still waiting, since the first song without one
            words(name, who);
            return;
        }
        late = bare && up;
        U.MAIN.removeCallbacks(away);
        if (name == null) {
            if (up) U.MAIN.postDelayed(away, LINGER_MS);
            return;
        }
        if (picture == null) { // no picture from the music app: another song's cover doesn't stay over it for long
            if (!up) return;
            words(name, who);
            U.MAIN.postDelayed(away, LATE_MS);
            return;
        }
        if (up && picture == art) { // the same album: only the words
            words(name, who);
            return;
        }
        final Bitmap was = up ? art : null;
        U.ART.execute(() -> {
            final boolean same = was != null && same(picture, was); // the album's cover came once more, as a new picture
            final Bitmap made = same ? null : glow(picture);
            U.MAIN.post(() -> {
                if (!on || g != gen) return;
                if (same && up && art == was) {
                    words(name, who);
                    return;
                }
                if (same) { // it faded out meanwhile
                    song(name, who, picture);
                    return;
                }
                title = name;
                by = who;
                art = picture;
                light = made;
                come();
            });
        });
    }

    private void words(String name, String who) {
        title = name;
        by = who;
        if (up && !swapping) fill();
    }

    private static boolean same(Bitmap a, Bitmap b) {
        try { return a.sameAs(b); } catch (Throwable t) { return false; }
    }

    private void come() {
        if (up) { // another album: this one out, that one in
            swapping = true;
            inner.animate().cancel();
            inner.animate().alpha(0f).setDuration(SWAP_MS).withEndAction(() -> {
                swapping = false;
                fill();
                inner.animate().alpha(1f).setDuration(SWAP_MS).start();
            }).start();
            return;
        }
        up = true;
        fill();
        layer.setVisibility(View.VISIBLE);
        layer.animate().cancel();
        layer.animate().alpha(1f).setDuration(FADE_MS).start();
        tell.up(true);
    }

    private void go(int fadeMs) {
        if (!up) return;
        up = late = false;
        layer.animate().cancel();
        if (fadeMs > 0) layer.animate().alpha(0f).setDuration(fadeMs).withEndAction(this::empty).start();
        else empty();
        tell.up(false);
    }

    /** Out of sight: the pictures' memory goes. */
    private void empty() {
        if (up) return;
        inner.animate().cancel();
        inner.setAlpha(1f);
        swapping = false;
        layer.setAlpha(0f);
        layer.setVisibility(View.GONE);
        glow.setImageDrawable(null);
        cover.setImageDrawable(null);
        art = light = null;
    }

    private void fill() {
        int side = side(art.getWidth(), most);
        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) cover.getLayoutParams();
        if (p.width != side) {
            p.width = p.height = side;
            cover.setLayoutParams(p);
        }
        cover.setImageBitmap(art);
        glow.setImageBitmap(light);
        song.setText(title);
        boolean named = !TextUtils.isEmpty(by) && !by.equals(title);
        artist.setText(named ? by : "");
        artist.setVisibility(named ? View.VISIBLE : View.GONE);
        evening();
    }

    /** After sunset a little dimmer and warmer, as the pictures. */
    private void evening() {
        float t = V.eveningNow(context);
        ColorFilter f = t > 0f ? HeroWall.evening(t) : null;
        cover.setColorFilter(f);
        glow.setColorFilter(f);
    }

    /** On a picture worker: the cover's colours, blurred and dark; null when Android can't: black behind the cover. */
    private static Bitmap glow(Bitmap b) {
        try {
            Bitmap small = Bitmap.createScaledBitmap(b, GLOW_W, GLOW_H, true);
            int[] p = new int[GLOW_W * GLOW_H], t = new int[p.length];
            small.getPixels(p, 0, GLOW_W, 0, 0, GLOW_W, GLOW_H);
            if (small != b) small.recycle();
            for (int i = 0; i < 3; i++) Glass.boxBlur(p, t, GLOW_W, GLOW_H, 9);
            dim(p, GLOW_W, GLOW_H);
            return Bitmap.createBitmap(p, GLOW_W, GLOW_H, Bitmap.Config.ARGB_8888);
        } catch (Throwable e) {
            return null;
        }
    }

    /** Darker, most of all towards the corners: {@link #GLOW_MID} of the light in the middle, {@link #GLOW_EDGE} there. */
    static void dim(int[] p, int w, int h) {
        for (int y = 0; y < h; y++) {
            float dy = 2f * y / (h - 1) - 1f;
            for (int x = 0; x < w; x++) {
                float dx = 2f * x / (w - 1) - 1f;
                float d = Math.min(1f, (float) Math.sqrt((dx * dx + dy * dy) / 2f));
                d = d * d * (3f - 2f * d);
                float k = GLOW_MID + (GLOW_EDGE - GLOW_MID) * d;
                int c = p[y * w + x];
                p[y * w + x] = 0xFF000000 | Math.round(((c >> 16) & 255) * k) << 16 | Math.round(((c >> 8) & 255) * k) << 8
                        | Math.round((c & 255) * k);
            }
        }
    }
}
