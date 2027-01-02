package com.vesper.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/** Full-screen artwork that slowly drifts (Ken Burns) and cross-fades cleanly without flashes. */
class HeroWall extends FrameLayout implements Glass.Source {
    private final ImageView[] iv = new ImageView[2];
    private int front = -1;
    private int showGen;
    private Bitmap currentBitmap;
    private final View fallback;
    private long driftMs = 14000;

    HeroWall(Context c) { this(c, false); }

    /** On a film's page (v1.10.2): nothing but the picture, so it can come and go over Home's; and it rests by itself while its page is away. */
    private final boolean bare;

    HeroWall(Context c, boolean bare) {
        super(c);
        this.bare = bare;
        if (!bare) setBackgroundColor(Color.BLACK);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xFF06070C, 0xFF151A3A, 0xFF3A1D3F, 0xFF8A4A2A});
        fallback = new View(c);
        if (!bare) fallback.setBackground(g);
        addView(fallback, new LayoutParams(U.MATCH, U.MATCH));
        for (int i = 0; i < 2; i++) {
            iv[i] = new ImageView(c);
            iv[i].setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv[i].setAlpha(0f);
            iv[i].setPivotX(U.W / 2f);
            iv[i].setPivotY(U.H / 2f);
            addView(iv[i], new LayoutParams(U.MATCH, U.MATCH));
        }
    }

    void setDriftMs(long ms) { driftMs = ms; }

    /** One picture at a time, or one coming over another that's whole: it fades as it is, without a copy of the screen for it. */
    @Override public boolean hasOverlappingRendering() { return !bare; }

    @Override protected void onWindowVisibilityChanged(int seen) {
        super.onWindowVisibilityChanged(seen);
        if (!bare) return;
        if (seen == VISIBLE) resume();
        else pause();
    }

    /** This one has no picture: what's up fades away, and goes. */
    void none(int ms) {
        if (front < 0) return;
        final int gen = ++showGen;
        for (ImageView v : iv) v.animate().alpha(0f).setDuration(ms).start();
        front = -1;
        currentBitmap = null;
        postDelayed(() -> { if (gen == showGen) release(); }, ms + 60);
    }

    /** Reduced motion (1.6.0): the picture stays still, no slow pan and zoom. */
    private boolean driftOff;

    void setDriftOff(boolean off) {
        if (off == driftOff) return;
        driftOff = off;
        removeCallbacks(driftTick);
        if (off && driftView != null) {
            driftView.setScaleX(1f);
            driftView.setScaleY(1f);
            driftView.setTranslationX(0f);
            driftView.setTranslationY(0f);
            dirty();
        } else if (!off && driftView != null && pausedAt == 0) {
            post(driftTick);
        }
    }

    /** The glass on Home looks through this: not at a film's page. */
    private void dirty() { if (!bare) Glass.markDirty(); }

    private float tone;

    /** Evening tone, 0 = as shot, 1 = about 15% dimmer and warmer (red kept most, blue least). */
    void setTone(float t) {
        t = Math.max(0f, Math.min(1f, t));
        if (Math.abs(t - tone) < 0.002f && (t > 0f || tone == 0f)) return;
        tone = t;
        ColorMatrixColorFilter cf = t <= 0f ? null : evening(t);
        for (ImageView v : iv) v.setColorFilter(cf);
        dirty();
    }

    /** The evening's colours at {@code t}: also over the album cover in Ambient (1.9.4). */
    static ColorMatrixColorFilter evening(float t) {
        return new ColorMatrixColorFilter(new ColorMatrix(new float[] {
                1f - 0.12f * t, 0, 0, 0, 0,
                0, 1f - 0.16f * t, 0, 0, 0,
                0, 0, 1f - 0.26f * t, 0, 0,
                0, 0, 0, 1, 0}));
    }

    float tone() { return tone; }

    /** The picture up now (or on its way in), null when none: Ambient measures it (1.9.0). */
    Bitmap current() { return currentBitmap; }

    boolean hasImage() { return front >= 0; }

    void show(Bitmap b) { show(b, 0); }

    /** A picture that comes with its film's name over it (1.10.2): softly in and softly out, as the name does. */
    static final int TOGETHER_MS = 1100;

    /** fadeMs 0 = the usual smooth cross-fade; ambient mode uses a slow one. */
    void show(Bitmap b, int fadeMs) {
        if (b == null || b == currentBitmap) return;
        along = null;
        currentBitmap = b;
        final int old = front;
        final int next = old < 0 ? 0 : 1 - old;
        final int fade = fadeMs > 0 ? fadeMs : old < 0 ? 500 : 700;
        final int gen = ++showGen;

        // Guarantee the outgoing layer stays 100% opaque underneath so rapid navigation never flashes
        // through to the background or fallback gradient.
        if (old >= 0) {
            final ImageView o = iv[old];
            o.animate().cancel();
            o.setAlpha(1f);
            if (fallback.getVisibility() != View.GONE) fallback.setVisibility(View.GONE);
        }

        final ImageView n = iv[next];
        n.animate().cancel();
        // Set alpha 0 BEFORE swapping bitmap and bringing to front so zero 1-frame flash can occur.
        n.setAlpha(0f);
        n.setScaleX(1f);
        n.setScaleY(1f);
        n.setTranslationX(0);
        n.setTranslationY(0);
        n.setImageBitmap(b);
        n.bringToFront();
        n.animate().alpha(1f).setDuration(fade).setInterpolator(fade == TOGETHER_MS ? new AccelerateDecelerateInterpolator() : new LinearInterpolator())
                .setUpdateListener(a -> dirty()).start();
        dirty();

        driftView = n;
        way = nextWay(way, (int) (Math.random() * 3));
        starts(System.currentTimeMillis() + 3000); // rest on the picture a moment first
        removeCallbacks(driftTick);
        postDelayed(driftTick, 3000);
        front = next;

        if (old >= 0) {
            final ImageView o = iv[old];
            postDelayed(() -> {
                if (gen == showGen && front != old) {
                    o.setAlpha(0f);
                    o.setImageDrawable(null); // let the old picture's memory go
                    along = null;
                }
            }, fade + 60);
        } else {
            postDelayed(() -> {
                if (gen == showGen) fallback.setVisibility(View.GONE);
            }, fade + 60);
        }
    }

    /** The one before it, while the same film's picture comes over it: they drift together, or you'd see it twice. */
    private ImageView along;

    /** The same film's picture, loaded anew, or its other one: over the one that's up, right where its drift has that, and on from there. */
    void same(Bitmap b, int fadeMs) {
        final ImageView was = driftView;
        final int its = way;
        final long been = (pausedAt > 0 ? pausedAt : System.currentTimeMillis()) - driftStart;
        show(b, fadeMs);
        if (was == null || driftView == was || driftOff) return;
        along = was;
        way = its;
        starts(System.currentTimeMillis() - been);
        place(driftView, been, cycle(driftMs), getWidth(), getHeight());
        removeCallbacks(driftTick);
        if (pausedAt == 0) post(driftTick);
    }

    /**
     * Goes on with the picture of {@code other}, at once and right where its slow drift has it: for a screen that takes
     * over from another without anything moving.
     */
    void goOn(HeroWall other) {
        if (other.currentBitmap == null) return;
        if (bare) driftMs = other.driftMs;
        show(other.currentBitmap);
        ImageView n = iv[front];
        n.animate().cancel();
        n.setAlpha(1f);
        fallback.setVisibility(View.GONE);
        setTone(other.tone);
        way = other.way;
        if (driftOff || other.driftOff || other.driftView == null) return;
        long now = System.currentTimeMillis();
        long been = (other.pausedAt > 0 ? other.pausedAt : now) - other.driftStart;
        starts(now - goneOn(been, cycle(other.driftMs), cycle(driftMs)));
        place(n, been, cycle(other.driftMs), other.getWidth(), other.getHeight());
        removeCallbacks(driftTick);
        post(driftTick);
    }

    private static long cycle(long driftMs) { return Math.max(4000, driftMs * 2); }

    /** How long a drift with a round of {@code to} ms has gone where one of {@code from} ms is after {@code been} ms; still resting: as long to go. */
    static long goneOn(long been, long from, long to) {
        return been <= 0 ? been : Math.round((been % from) / (double) from * to);
    }

    /** Puts {@code v} where the drift has it after {@code been} ms. */
    private void place(View v, long been, long cycle, int w, int h) {
        float t = Math.max(0, been) % cycle / (float) cycle;
        float d = t < 0.5f ? t * 2f : 2f - t * 2f;            // 0 -> 1 -> 0
        d = d * d * (3f - 2f * d);                              // ease in/out
        float[] at = drift(d, way);
        v.setScaleX(at[0]);
        v.setScaleY(at[0]);
        v.setTranslationX(w * at[1]);
        v.setTranslationY(h * at[2]);
    }

    /**
     * Lets go of the pictures (Home is out of sight on a low-RAM TV): the plain gradient shows until the next
     * {@link #show}, which fades in as on a first start.
     */
    void release() {
        removeCallbacks(driftTick);
        showGen++; // a cross-fade still running mustn't touch the layers afterwards
        for (ImageView v : iv) {
            v.animate().cancel();
            v.setAlpha(0f);
            v.setImageDrawable(null);
        }
        fallback.setVisibility(View.VISIBLE);
        front = -1;
        currentBitmap = null;
        driftView = along = null;
        dirty();
    }

    /**
     * Which way each picture drifts (1.9.2): left or right, up or down, as signs of today's left-and-up. Every next
     * picture takes another one, so Home doesn't pull the same way all evening.
     */
    static final int[][] WAYS = {{1, 1}, {-1, -1}, {-1, 1}, {1, -1}};
    private int way = -1;

    /** The next picture's way: one of the three others, by {@code roll} (0 to 2); the first of all goes left and up. */
    static int nextWay(int last, int roll) {
        return last < 0 ? 0 : (last + 1 + Math.floorMod(roll, WAYS.length - 1)) % WAYS.length;
    }

    /**
     * Where the drift has the picture at {@code d} (0 at rest, 1 at its end) going {@code way}: {larger by, to the
     * side, up or down}, the last two as parts of the screen. Growing always outruns moving, so no edge comes into view.
     */
    static float[] drift(float d, int way) {
        int[] w = WAYS[Math.max(0, way)];
        return new float[] {1f + 0.08f * d, -0.035f * d * w[0], -0.012f * d * w[1]};
    }

    private ImageView driftView;
    private long driftStart;
    /** Its screen is away; a film's page lies over it. */
    private boolean paused, under;

    /** Slow pan-and-zoom, stepped every other screen refresh: each step is a fraction of a pixel, so 30 fps is plenty. */
    private final Runnable driftTick = new Runnable() {
        @Override public void run() {
            if (pausedAt > 0 || driftView == null || driftOff) return;
            long elapsed = System.currentTimeMillis() - driftStart;
            if (elapsed <= 0) {
                postDelayed(this, Math.min(250, -elapsed + 16));
                return;
            }
            if (getWidth() == 0) { // not laid out yet: it stands where goOn put it
                postDelayed(this, 16);
                return;
            }
            place(driftView, elapsed, cycle(driftMs), getWidth(), getHeight());
            if (along != null) place(along, elapsed, cycle(driftMs), getWidth(), getHeight());
            if (!bare) Glass.drifted(); // not a change for the glass (1.10.1)
            postDelayed(this, 33);
        }
    };

    /**
     * The pictures on screen now, back to front, while one fades into the next: each with its place on the screen, its
     * strength and its evening tone. Crystal draws them in its bent edges. Returns how many.
     */
    int pictures(Bitmap[] b, Matrix[] place, float[] strength, ColorFilter[] tone) {
        int n = 0;
        for (int i = 0; i < getChildCount() && n < b.length; i++) {
            View v = getChildAt(i);
            float a = v.getAlpha() * getAlpha(); // the whole backdrop steps aside for a live channel
            if (!(v instanceof ImageView) || a < 0.01f) continue;
            Drawable d = ((ImageView) v).getDrawable();
            Bitmap bm = d instanceof BitmapDrawable ? ((BitmapDrawable) d).getBitmap() : null;
            if (bm == null || bm.isRecycled()) continue;
            b[n] = bm;
            place[n].set(((ImageView) v).getImageMatrix());
            place[n].preScale(d.getIntrinsicWidth() / (float) bm.getWidth(), d.getIntrinsicHeight() / (float) bm.getHeight());
            place[n].postConcat(v.getMatrix());
            strength[n] = Math.min(1f, a);
            tone[n++] = ((ImageView) v).getColorFilter();
        }
        return n;
    }

    /** Since when it stands still, or 0. */
    private long pausedAt;

    void pause() { rests(true, under); }

    void resume() { rests(false, under); }

    /** Under a film's page nobody sees it: it's away, and stands still until that goes, whatever its screen does meanwhile. */
    void under(boolean yes) {
        if (under == yes) return;
        setVisibility(yes ? INVISIBLE : VISIBLE);
        rests(paused, yes);
    }

    private void rests(boolean away, boolean covered) {
        paused = away;
        under = covered;
        long now = System.currentTimeMillis();
        removeCallbacks(driftTick);
        if (away || covered) {
            if (pausedAt == 0) pausedAt = now;
            return;
        }
        if (pausedAt > 0) driftStart += now - pausedAt; // on from where it stood
        pausedAt = 0;
        if (driftView != null) post(driftTick);
    }

    /** A picture's drift begins at {@code at}, also when it's put up while it stands still. */
    private void starts(long at) {
        driftStart = at;
        if (pausedAt > 0) pausedAt = System.currentTimeMillis();
    }

    @Override
    public boolean capture(Bitmap dst, Canvas canvas) {
        if (getWidth() == 0) return false;
        canvas.drawColor(Color.BLACK);
        canvas.save();
        canvas.scale(dst.getWidth() / (float) getWidth(), dst.getHeight() / (float) getHeight());
        try {
            draw(canvas);
        } catch (Throwable t) {
            canvas.restore();
            return false;
        }
        canvas.restore();
        return true;
    }
}
