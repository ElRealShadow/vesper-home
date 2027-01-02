package com.vesper.home;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;

/**
 * Everything that grows, fades or glides on the pages besides Home: Search, a film's page, the service pages, All
 * apps, Who's watching, the TV guide, the hold-OK menus and Settings. With Reduced motion each
 * of them is where it ends up at once. The switch is read every time, so it counts right after it's changed, and for
 * whoever is watching now. Home has its own (HomeActivity.reducedMotion).
 */
final class Motion {
    private Motion() {}

    /** Your own switch, once you touched it. Until then the TV's: animations can be off there altogether (1.10.1). */
    static boolean reduced(Context c) {
        SharedPreferences p = U.prefs(c);
        return p.contains(U.P_REDUCED_MOTION) ? p.getBoolean(U.P_REDUCED_MOTION, false) : off(tvSpeed(c));
    }

    /** Android's own speed of animations: 1 as it comes, .5 with Vesper's Faster animations, 0 when they're off. */
    static float tvSpeed(Context c) {
        try {
            return Settings.Global.getFloat(c.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (Throwable t) {
            return 1f;
        }
    }

    static boolean off(float tvSpeed) { return tvSpeed <= 0.01f; }

    /** How long something may take that has its own way of fading (a page's backdrop): 0, at once. */
    static int ms(Context c, int ms) { return reduced(c) ? 0 : ms; }

    /** What has the focus grows to {@code to}, the rest goes back to 1; with Reduced motion nothing grows. */
    static void zoom(View v, float to, int ms) {
        if (reduced(v.getContext())) {
            v.animate().cancel();
            v.setScaleX(1f);
            v.setScaleY(1f);
        } else {
            v.animate().scaleX(to).scaleY(to).setDuration(ms).setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    static void fade(View v, float to, int ms) {
        if (!reduced(v.getContext())) {
            v.animate().alpha(to).setDuration(ms).start();
            return;
        }
        v.animate().cancel();
        v.setAlpha(to);
    }

    /** A block of texts comes up from {@code from}, drawn once for the whole fade. */
    static void fadeIn(View v, float from, int ms) {
        boolean still = reduced(v.getContext());
        if (still) v.animate().cancel();
        v.setAlpha(still ? 1f : from);
        if (!still) v.animate().alpha(1f).setDuration(ms).setInterpolator(new DecelerateInterpolator()).withLayer().start();
    }

    /** A tile that has another place slides there from where it was seen: its translation goes back to nothing. */
    static void settle(View v, int ms) {
        if (reduced(v.getContext())) {
            v.animate().cancel();
            v.setTranslationX(0f);
            v.setTranslationY(0f);
        } else {
            v.animate().translationX(0f).translationY(0f).setDuration(ms).setInterpolator(new DecelerateInterpolator()).start();
        }
    }

    /** A sheet comes up: the dark behind it fades in, and its card (null: none) grows from {@code from}. */
    static void open(View dark, View card, float from, int fadeMs, int growMs) {
        boolean still = reduced(dark.getContext());
        dark.animate().cancel();
        dark.setAlpha(still ? 1f : 0f);
        if (!still) dark.animate().alpha(1f).setDuration(fadeMs).start();
        if (card == null) return;
        card.animate().cancel();
        card.setScaleX(still ? 1f : from);
        card.setScaleY(still ? 1f : from);
        if (!still) card.animate().scaleX(1f).scaleY(1f).setDuration(growMs).setInterpolator(new DecelerateInterpolator(1.6f)).start();
    }

    /** It goes again, and then {@code gone}: also with Reduced motion a moment later, never inside this call. */
    static void close(View dark, View card, int ms, Runnable gone) {
        boolean still = reduced(dark.getContext());
        dark.animate().cancel();
        if (still) dark.setAlpha(0f);
        dark.animate().alpha(0f).setDuration(still ? 0 : ms).withEndAction(gone).start();
        if (card == null) return;
        card.animate().cancel();
        if (!still) card.animate().scaleX(0.96f).scaleY(0.96f).setDuration(ms).start();
    }

    /** Something of its own that moves for {@code ms}: {@code at} hears where it is, 0 to 1, and always 1 last, also when it's stopped. Null: Reduced motion, it's there. */
    static Animator run(Context c, int ms, final At at) {
        if (reduced(c)) {
            at.at(1f);
            return null;
        }
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(ms);
        a.setInterpolator(null);
        a.addUpdateListener(v -> at.at((Float) v.getAnimatedValue()));
        a.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator done) { at.at(1f); }
        });
        a.start();
        return a;
    }

    interface At { void at(float t); }

    /** Every list in {@code v} glides to what has the focus, or jumps there: once a page opens or comes back. */
    static void lists(View v) {
        boolean glide = !reduced(v.getContext());
        if (v instanceof ScrollView) ((ScrollView) v).setSmoothScrollingEnabled(glide);
        else if (v instanceof HorizontalScrollView) ((HorizontalScrollView) v).setSmoothScrollingEnabled(glide);
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) lists(g.getChildAt(i));
    }

    static void scrollTo(ScrollView s, int y) {
        if (reduced(s.getContext())) s.scrollTo(0, y);
        else s.smoothScrollTo(0, y);
    }
}
