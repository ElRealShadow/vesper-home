package com.vesper.home;

import android.content.Context;
import android.graphics.Color;
import android.media.AudioManager;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * Rest (1.10.1): after an hour of Ambient, or at night, the picture fades out and only a small, dim clock is left on black. It
 * changes place every minute, and any button brings the TV back. Home's Ambient and the TV's screensaver both use it: the
 * black with its clock ({@link Rest}), and when it's time ({@link Watch}). Off until chosen.
 */
final class Rest extends FrameLayout {
    /** {@link U#P_AMBIENT_REST}. */
    static final int NEVER = 0, HOUR = 1, NIGHT = 2;
    /** So long after Ambient began; at night sooner. */
    static final long HOUR_MS = 3_600_000L, NIGHT_MS = 600_000L;
    /** At night it can begin from this hour until that one. Once it rests, it stays until you press a button. */
    static final int FROM = 23, UNTIL = 6;
    /** A TV that has just started can think it's years ago: at night waits until the time is right. */
    static final long RIGHT_MS = 1_798_000_000_000L;
    /** The screensaver that starts while Home's Ambient is up goes on where that was. */
    static final long SAME_MS = 5_000L;
    static final int FADE_MS = 4000;
    private static final int MOVE_MS = 700;

    /** Whether it's time, {@code since} ms after Ambient began or the last sound stopped. */
    static boolean due(int when, long since, long time, int hour) {
        if (when == HOUR) return since >= HOUR_MS;
        return when == NIGHT && since >= NIGHT_MS && time >= RIGHT_MS && (hour >= FROM || hour < UNTIL);
    }

    /** Whether the TV rests, for Home's Ambient and the screensaver together. {@code now}: ms since the TV started. Main thread. */
    static final class Watch {
        private Object who;
        private long since, left;
        private boolean resting;

        /** Ambient begins on {@code w}: anew, or straight on from the other one. */
        void begin(Object w, long now) {
            boolean on = who != null || left > 0 && now - left <= SAME_MS;
            if (!on) {
                since = now;
                resting = false;
            }
            who = w;
            left = 0;
        }

        boolean resting() { return resting; }

        /** Each minute; true: rest begins now. While there's sound there's none, and the time starts again. */
        boolean tick(int when, long now, long time, int hour, boolean sound) {
            if (resting) return false;
            if (sound) since = now;
            return resting = due(when, now - since, time, hour);
        }

        /** Ambient ends on {@code w}: a button did it, or something else came up. Not the newest one's: nothing changes. */
        void end(Object w, long now, boolean button) {
            if (w != who) return;
            who = null;
            left = button ? 0 : now;
            if (button) resting = false;
        }
    }

    static final Watch WATCH = new Watch();

    /** Whether something plays, by Android's own word: it needs no permission. */
    static boolean sound(Context c) {
        try {
            AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            return a != null && a.isMusicActive();
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------ the black, with its clock

    private final TextView clock;
    private final int edge;
    private final boolean still;

    /** Comes up over everything in {@code into}, in {@code fadeMs} (0: at once); {@code black}: nothing else is seen from then on. */
    Rest(Context c, FrameLayout into, int step, boolean still, int fadeMs, final Runnable black) {
        super(c);
        this.still = still;
        edge = V.px(V.edge(c));
        setBackgroundColor(Color.BLACK);
        clock = V.text(c, "", 30, 400, 0x85D6CCBC);
        clock.setFontFeatureSettings(V.SAME_DIGITS);
        addView(clock, U.flp(U.WRAP, U.WRAP, Gravity.TOP | Gravity.LEFT));
        into.addView(this, U.flp(U.MATCH, U.MATCH, Gravity.CENTER));
        time();
        place(step);
        if (still || fadeMs <= 0) {
            black.run();
            return;
        }
        setAlpha(0f);
        animate().alpha(1f).setDuration(fadeMs).withEndAction(black).start();
    }

    /** The time as it is now. */
    void time() {
        clock.setText(Sleep.clock(getContext(), System.currentTimeMillis()));
    }

    /** Each minute another place, well away from the one before. */
    void move(final int step) {
        time();
        clock.animate().cancel();
        if (still) {
            place(step);
            return;
        }
        clock.animate().alpha(0f).setDuration(MOVE_MS).withEndAction(() -> {
            place(step);
            clock.animate().alpha(1f).setDuration(MOVE_MS).start();
        }).start();
    }

    private void place(int step) {
        clock.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        float[] at = Ambient.roam(step);
        clock.setTranslationX(edge + at[0] * Math.max(0, U.W - 2 * edge - clock.getMeasuredWidth()));
        clock.setTranslationY(V.dp(38) + at[1] * Math.max(0, U.H - 2 * V.dp(38) - clock.getMeasuredHeight()));
    }

    /** A button: away with it. */
    void go(final FrameLayout from, int fadeMs) {
        animate().cancel();
        if (still || fadeMs <= 0) from.removeView(this);
        else animate().alpha(0f).setDuration(fadeMs).withEndAction(() -> from.removeView(this)).start();
    }
}
