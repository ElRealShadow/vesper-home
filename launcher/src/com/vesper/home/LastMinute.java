package com.vesper.home;

import android.accessibilityservice.AccessibilityService;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The sleep timer's last minute, Bedtime's too: one line in the corner over whatever plays, until the TV goes off. OK gives
 * a quarter of an hour more, and only OK isn't the player's then. Drawn by the Home button service: Android lets it draw over
 * other apps. Without it, the TV's own short message comes ({@link SleepReceiver}).
 */
final class LastMinute {
    /** What OK adds, in minutes. */
    static final int MORE = 15;
    /** How long it says so. */
    static final long SAID_MS = 3_000;
    /** The TV should be off by now: gone, whatever happened. */
    static final long LATE_MS = 5_000;
    private static final int FADE_MS = 400;

    private final AccessibilityService service;
    private final Runnable gone;
    private final WindowManager windows;
    private final LinearLayout line;
    private final Held held = new Held();
    private boolean asks = true, up = true;
    private int waited;
    private boolean removed;
    private final Runnable go = this::leave;

    /** Puts it up; throws when this TV doesn't let it. {@code left}: ms until the TV goes off; {@code gone}: told once it's away. */
    LastMinute(AccessibilityService s, long left, Runnable gone) {
        service = s;
        this.gone = gone;
        windows = (WindowManager) s.getSystemService(android.content.Context.WINDOW_SERVICE);
        U.initScreen(s); // Home may not have run in this process yet
        V.init(s);
        line = U.row(s);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(V.dp(13), 0, V.dp(16), 0);
        GradientDrawable back = new GradientDrawable();
        back.setColor(0xBD10121A);
        back.setCornerRadius(V.dpf(18));
        back.setStroke(Math.max(1, Math.round(V.dpf(0.75f))), 0x33FFFFFF);
        line.setBackground(back);
        line.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); // read aloud, as the TV's own message is
        Icon moon = new Icon(s, Icon.MOON);
        moon.setColor(V.TEXT);
        line.addView(moon, new LinearLayout.LayoutParams(V.dp(15), V.dp(15)));
        word(Tr.s(R.string.sl_off_soon), 600, V.TEXT, 9);
        View bar = new View(s);
        bar.setBackgroundColor(0x40FFFFFF);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(Math.max(1, V.dp(1)), V.dp(15));
        b.leftMargin = V.dp(12);
        line.addView(bar, b);
        word(Tr.s(R.string.ok), 600, V.TEXT, 12);
        word(Tr.s(R.string.sl_more, MORE), 500, U.alpha(V.TEXT, 0.72f), 4);

        WindowManager.LayoutParams p = new WindowManager.LayoutParams(U.WRAP, V.dp(36), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.RIGHT;
        p.x = V.px(V.edge(s));
        p.y = V.dp(34);
        line.setAlpha(0f);
        windows.addView(line, p);
        line.animate().alpha(1f).setDuration(Motion.ms(s, FADE_MS)).start();
        U.MAIN.postDelayed(go, Math.max(0, left) + LATE_MS);
    }

    private void word(String s, int weight, int color, float gap) {
        TextView t = V.text(service, s, 14.5f, weight, color);
        t.setSingleLine(true);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
        p.leftMargin = V.dp(gap);
        line.addView(t, p);
    }

    /** Whether this button is the line's: OK while it asks, and the rest of that press. */
    boolean key(KeyEvent e) {
        if (held.rest(e.getAction(), e.getKeyCode(), e.getRepeatCount())) return true;
        if (!asks || !up || !Ambient.opens(e.getAction(), e.getKeyCode(), e.getRepeatCount())) return false;
        held.take(e.getKeyCode());
        asks = false; // before the timer changes: this one stays to say so
        Sleep.more(service, MORE);
        while (line.getChildCount() > 1) line.removeViewAt(1);
        word(Tr.s(R.string.sl_more_added, MORE), 600, V.TEXT, 9);
        U.MAIN.removeCallbacks(go);
        U.MAIN.postDelayed(go, SAID_MS);
        return true;
    }

    /** The timer was changed or cancelled, or it's the end: nothing to ask any more. */
    void timerChanged() {
        if (asks) away(FADE_MS);
    }

    /** Its time is up; with OK still down it waits for the release, which would go to the film. Ten seconds at most: a release can get lost. */
    private void leave() {
        if (held.down() && waited++ < 20) U.MAIN.postDelayed(go, 500);
        else away(FADE_MS);
    }

    void away(int ms) {
        if (!up && ms > 0) return; // on its way already; with 0 it goes at once all the same
        up = asks = false;
        U.MAIN.removeCallbacks(go);
        line.animate().cancel();
        if (ms <= 0 || Motion.reduced(service)) {
            off();
            return;
        }
        line.animate().alpha(0f).setDuration(ms).withEndAction(this::off).start();
    }

    private void off() {
        if (removed) return;
        removed = true;
        try {
            windows.removeViewImmediate(line);
        } catch (Throwable already) { // the service stopped, and its windows with it
        }
        gone.run();
    }
}
