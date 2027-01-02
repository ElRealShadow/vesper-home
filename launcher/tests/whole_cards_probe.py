"""Plays the rows of Home: the app's own AnchoredRow and Glide, with small stand-ins for Android's scrolling row, its cards and
its frames. How a row slides (after 1.10.1): one movement for quick presses, a held key and turning back, with the ring where the
card will be. And Only whole cards (1.10, GitHub #29): which cards show at rest, that one fades in as another fades out when the row sets off,
that nothing changes on the way, that a card stands on the left margin wherever the row rests (1.10.1), and that with the
switch off none of it runs. What it can't tell: how it looks, and how quick
a real TV draws it.
"""
from pathlib import Path
import os
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"


def block(text, start):
    """A whole member, from its first line to the brace that closes it."""
    i = text.index(start)
    depth, j = 0, text.index("{", i)
    while True:
        depth += {"{": 1, "}": -1}.get(text[j], 0)
        j += 1
        if depth == 0:
            return text[i:j]


row = block((src / "HomeActivity.java").read_text(encoding="utf-8"), "static final class AnchoredRow extends HorizontalScrollView {")

RECT = """package android.graphics;
public class Rect { public int left, top, right, bottom; public Rect(int l, int t, int r, int b) { left = l; top = t; right = r; bottom = b; } }
"""
PARENT = """package android.view;
public interface ViewParent { ViewParent getParent(); }
"""
FRAMES = """package android.view.animation;
public class AnimationUtils { public static long now = 1000; public static long currentAnimationTimeMillis() { return now; } }
"""
PROBE = """package com.vesper.home;
import java.util.*;

class Context {}
class V { static final int FOCUS_MS = 160; static int dp(float v) { return Math.round(v * 2); } }
class Anim {
    final View of; float to; int ms;
    Anim(View v) { of = v; }
    Anim alpha(float a) { to = a; return this; }
    Anim setDuration(int d) { ms = d; return this; }
    void start() { View.log.add(of.name + (to == 1 ? "+" : "-") + ms); of.alpha = to; }
}
class SystemClock { static long uptimeMillis() { return android.view.animation.AnimationUtils.now; } }
class View implements android.view.ViewParent {
    android.view.ViewParent up; public android.view.ViewParent getParent() { return up; }
    int getMeasuredWidth() { return right - left; } int getMeasuredHeight() { return 100; } void measure(int w, int h) { right = left + w; }
    static class MeasureSpec { static final int EXACTLY = 1; static int makeMeasureSpec(int size, int mode) { return size; } static int getSize(int spec) { return spec; } }
    static final List<String> log = new ArrayList<>();
    String name = ""; int left, right, padL; float alpha = 1; boolean attached = true;
    int getLeft() { return left; } int getRight() { return right; } int getWidth() { return right - left; } int getHeight() { return 100; }
    float getAlpha() { return alpha; } int getPaddingLeft() { return padL; }
    Anim animate() { return new Anim(this); }
    boolean isAttachedToWindow() { return attached; }
    static final int GONE = 8;
    ViewGroup.MarginLayoutParams lp = new ViewGroup.MarginLayoutParams();
    ViewGroup.MarginLayoutParams getLayoutParams() { return lp; } int getVisibility() { return 0; }
    int getPaddingRight() { return padR; } int padR;
    boolean requestFocus() { return true; }
    HorizontalScrollView in; /** Android asks the row around it to bring it on screen. */
    boolean requestRectangleOnScreen(android.graphics.Rect r, boolean now) {
        int d = in.computeScrollDeltaToGetChildRectOnScreen(new android.graphics.Rect(left + r.left, 0, left + r.right, 100)); if (d != 0) in.scrollTo(in.x + d, 0); return d != 0;
    }
}
class MeasureSpec { static final int EXACTLY = 1; static int makeMeasureSpec(int size, int mode) { return size; } }
class ViewGroup extends View {
    static class MarginLayoutParams { int leftMargin, rightMargin; }
    final List<View> kids = new ArrayList<>(); int natural;
    int getChildCount() { return kids.size(); } View getChildAt(int i) { return i < kids.size() ? kids.get(i) : null; }
}
/** Android's own row: what the app's builds on. */
class HorizontalScrollView extends ViewGroup {
    int x; boolean its, fades = true, due; Runnable posted;
    HorizontalScrollView(Context c) {}
    public void setSmoothScrollingEnabled(boolean on) { its = on; } public boolean isSmoothScrollingEnabled() { return its; }
    static final int VISIBLE = 0; boolean seen = true; int window = VISIBLE; boolean isShown() { return seen; } int getWindowVisibility() { return window; }
    View focusIn = this; View getFocusedChild() { return focusIn; } void postInvalidateOnAnimation() { due = true; } public void computeScroll() {}
    void post(Runnable r) { asks++; } int asks;
    void setHorizontalFadingEdgeEnabled(boolean on) { fades = on; }
    int getScrollX() { return x; }
    int max() { return kids.isEmpty() ? 0 : Math.max(0, kids.get(0).getWidth() - getWidth()); }
    public void scrollBy(int by, int y) { scrollTo(x + by, y); }
    public void scrollTo(int to, int y) { to = Math.max(0, Math.min(max(), to)); if (to == x) return; int o = x; x = to; onScrollChanged(x, 0, o, 0); }
    void removeCallbacks(Runnable r) { if (posted == r) posted = null; } void postDelayed(Runnable r, int ms) { posted = r; }
    void requestLayout() { asked = true; } boolean asked;
    void lay() { asked = false; right = Probe.W; if (!kids.isEmpty()) measureChildWithMargins(kids.get(0), Probe.W, 0, 100, 0); onMeasure(Probe.W, 100); onLayout(true, 0, 0, getWidth(), 100); }
    protected void onMeasure(int w, int h) {}
    protected void measureChildWithMargins(View c, int w, int wu, int h, int hu) { c.right = ((ViewGroup) c).natural; }
    protected void onScrollChanged(int l, int t, int ol, int ot) {}
    protected void onLayout(boolean c, int l, int t, int r, int b) { scrollTo(x, 0); }
    /** As Android has it: no further than needed, up to the edge of the screen. */
    protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) {
        int fade = fades ? 104 : 0, l = x + (r.left > 0 ? fade : 0), q = x + getWidth() - (r.right < kids.get(0).getWidth() ? fade : 0);
        if (r.right > q && r.left > l) return Math.min(r.right - r.left > q - l ? r.left - l : r.right - q, kids.get(0).getRight() - (x + getWidth()));
        if (r.left < l && r.right < q) return Math.max(r.right - r.left > q - l ? r.right - q : r.left - l, -x);
        return 0;
    }
}
class Home {
    static int lead; static int leads(ViewGroup cards) { return lead; }
//ROW
}
public class Probe {
    static final int W = 1920, EDGE = 128;
    static int checks;
    static void is(Object want, Object got, String what) { checks++; if (!String.valueOf(want).equals(String.valueOf(got))) throw new AssertionError(what + ": wanted " + want + ", got " + got); }

    /** A row as Home makes it: {@code inset} the frame around the art, the last card stops on the right margin. */
    static Home.AnchoredRow row(int gap, int inset, int... widths) {
        Home.AnchoredRow r = new Home.AnchoredRow(new Context()); // no width before it's laid out
        fill(r, gap, inset, widths); return r;
    }
    static void fill(Home.AnchoredRow r, int gap, int inset, int... widths) {
        ViewGroup cards = new ViewGroup(); cards.padL = EDGE - inset; int at = cards.padL;
        for (int i = 0; i < widths.length; i++) { View c = new View(); c.name = "" + i; c.in = r; c.up = cards; c.left = at; c.right = at + widths[i] + 2 * inset; c.lp.rightMargin = gap - 2 * inset; at = c.right + gap - 2 * inset; cards.kids.add(c); }
        cards.up = r; cards.right = cards.natural = at - (gap - 2 * inset) + EDGE - inset; r.kids.clear(); r.kids.add(cards);
    }
    static int[] same(int n, int w) { int[] a = new int[n]; Arrays.fill(a, w); return a; }
    static List<View> cards(Home.AnchoredRow r) { return ((ViewGroup) r.kids.get(0)).kids; }
    static String shown(Home.AnchoredRow r) { String s = ""; for (View v : cards(r)) if (v.alpha == 1) s += " " + v.name; return s.trim(); }
    static String said() { String s = String.join(" ", View.log); View.log.clear(); return s; }
    static int start;
    /** Focus goes to card {@code i}: the row sets off; returns how far it slides. */
    static int focus(Home.AnchoredRow r, int i) {
        View c = cards(r).get(i); start = r.x; is(0, r.computeScrollDeltaToGetChildRectOnScreen(new android.graphics.Rect(c.left, 0, c.right, 100)), "the row sees to it itself"); return r.rest() - start;
    }
    /** One frame, {@code ms} after the last. */
    static void frame(Home.AnchoredRow r, int ms) { android.view.animation.AnimationUtils.now += ms; r.due = false; r.computeScroll(); }
    /** It slides: all the way, in {@code steps} frames or so, or {@code by} px and then something stops it there. */
    static void slide(Home.AnchoredRow r, int by, int steps) {
        boolean far = by != r.rest() - start;
        for (int i = 0; r.due && i < 2000; i++) { frame(r, far ? 4 : 300 / steps); if (far && Math.abs(r.x - start) >= Math.abs(by)) { r.scrollTo(r.x, 0); return; } }
    }
    static void rest(Home.AnchoredRow r) { if (r.posted != null) { Runnable p = r.posted; r.posted = null; p.run(); } }

    /** The card's place on screen where the ring waits for it. */
    static int ring(Home.AnchoredRow r, int i) { View c = cards(r).get(i); return c.left - r.x + Home.AnchoredRow.ahead(c); }

    static void glides() {
        int cw = 217, step = cw + 24;
        for (int fps : new int[] {60, 30}) for (int every : new int[] {50, 120, 200, 240, 400}) {
            int ms = 1000 / fps;
            Home.AnchoredRow r = row(24, 0, same(30, cw)); r.onSettled = () -> {}; r.lay(); is(false, r.its, "Android's own slide is never used");
            // eight presses: never a jump, never back, and the ring stays put
            float most = 0; int before = 0, was = 0; double fast = 0;
            for (int t = 0, i = 0; t < 8 * every + 800; t += ms) {
                if (i < 8 && t >= i * every) { focus(r, ++i); is(i * step, r.rest(), "where it's going: card " + i); }
                was = r.x; if (r.due) frame(r, ms); else android.view.animation.AnimationUtils.now += ms;
                int by = r.x - was; is(true, by >= 0, "never back"); is(EDGE, ring(r, i), "the ring waits on the left margin"); most = Math.max(most, by);
                is(true, Math.abs(by - before) <= step * .3f * ms / 16f, "no jerk at " + every + " ms: from " + before + " to " + by); before = by;
            }
            is(8 * step, r.x, "and it's there, exactly"); is(false, r.due, "at rest nothing runs"); is(true, r.x == r.rest(), "at rest");
            is(true, most <= step * 1.6f * ms * Math.max(1f / every, 1f / 100), "one even movement at " + every + " ms, at most " + most + " px a frame");
            is(every == 400 ? 0 : 1, Math.min(1, r.asks), "on a long way the cards ask for their pictures too: " + every + " " + r.asks);
        }
        // how long one press takes
        Home.AnchoredRow r = row(24, 0, same(30, cw)); r.lay(); focus(r, 1); int n = 0; while (r.due) { frame(r, 16); n++; if (n * 16 == 160) is(true, r.x > step * 8 / 10, "most of the way in the time a card takes to grow: " + r.x); } is(true, n * 16 >= 200 && n * 16 <= 420, "one press: " + n * 16 + " ms");
        // turned round on the way: it slows down, turns and comes to rest
        focus(r, 5); for (int i = 0; i < 6; i++) frame(r, 16); int at = r.x; focus(r, 4); frame(r, 16); is(true, r.x >= at, "it doesn't turn on the spot"); while (r.due) { at = r.x; frame(r, 16); is(true, Math.abs(r.x - at) < 90, "without a jump"); } is(4 * step, r.x, "there");
        focus(r, 5); is(5 * step, r.rest(), "off"); focus(r, 4); is(4 * step, r.rest(), "and back before the first frame"); while (r.due) frame(r, 16); is(4 * step, r.x, "it doesn't go on without you");
        // Right at the end while it's still on its way there: Android asks for what's left
        focus(r, 29); int end = r.rest(); frame(r, 16); r.scrollBy(end - r.x, 0); is(end, r.rest(), "the end stays the end"); while (r.due) frame(r, 16); is(end, r.x, "there");
        // the end of the row: the ring goes along to the card
        focus(r, 27); is(end, r.x, "it stands still"); is(cards(r).get(27).left - end, ring(r, 27), "the ring goes to the card");
        // from another row: in its place at once, as before; back on it while it still slides: it goes on
        r = row(24, 0, same(30, cw)); r.lay(); r.focusIn = null; focus(r, 3); is(3 * step, r.x, "at once"); is(false, r.due, "no slide");
        r.focusIn = r; focus(r, 6); frame(r, 16); r.focusIn = null; at = r.x; focus(r, 6); is(at, r.x, "Down and Up again: no jump"); is(6 * step, r.rest(), "it goes on"); while (r.due) frame(r, 16); is(6 * step, r.x, "there");
        // put somewhere else: that's the end of it
        r.focusIn = r; focus(r, 9); frame(r, 16); r.scrollTo(0, 0); is(0, r.rest(), "the shelves open anew"); frame(r, 16); is(0, r.x, "nothing carries it off again");
        focus(r, 9); frame(r, 16); r.setSmoothScrollingEnabled(false); is(9 * step, r.x, "Reduced motion on: it's there"); focus(r, 2); is(2 * step, r.x, "and at once from then on"); r.scrollBy(-step, 0); is(step, r.x, "also by hand"); r.setSmoothScrollingEnabled(true);
        // out of sight for a while: there when it's drawn again; a slow moment on the way isn't rest
        focus(r, 9); frame(r, 5000); is(9 * step, r.x, "there"); is(false, r.due, "done");
        r.onSettled = () -> {}; focus(r, 3); frame(r, 16); at = r.x; rest(r); is(at, r.x, "not put on a card halfway"); is(true, r.posted != null, "it looks again later"); while (r.due) frame(r, 16); rest(r); is(3 * step, r.x, "at rest");
        // Down, Back or another app before it's there: nothing is drawn any more, and nothing keeps running
        for (int how = 0; how < 2; how++) { focus(r, 9); frame(r, 16); if (how == 0) r.seen = false; else r.window = 8; for (int i = 0; i < 4 && r.posted != null; i++) rest(r); is(9 * step, r.x, "it's where it was going"); is(null, r.posted, "and that's all"); r.seen = true; r.window = 0; r.computeScroll(); is(9 * step, r.x, "seen again: it stands there"); focus(r, 3); while (r.due) frame(r, 16); rest(r); is(3 * step, r.x, "and slides as before"); }
        // the row becomes shorter on the way: it ends at the new end, and turns there at once
        for (boolean on : new boolean[] {false, true}) { Home.AnchoredRow q = row(24, 0, same(30, cw)); q.onSettled = () -> {}; q.wholeCards(on, EDGE); q.lay(); focus(q, 25); for (int i = 0; i < 8; i++) frame(q, 16); ViewGroup all = (ViewGroup) q.kids.get(0); while (all.kids.size() > 12) all.kids.remove(12); all.natural -= 18 * step; q.lay(); int last = q.max(); is(last, q.rest(), "the new end"); while (q.due) frame(q, 16); is(last, q.x, "there"); if (on) for (View v : all.kids) if (v.left - last >= EDGE && v.right - last <= Probe.W - EDGE) is(1f, v.alpha, "what's whole there is seen: " + v.name); }
        View.log.clear();
        // turned round right there: it doesn't wait for a place that isn't there any more
        Home.AnchoredRow q = row(24, 0, same(30, cw)); q.lay(); focus(q, 25); for (int i = 0; i < 8; i++) frame(q, 16); ViewGroup all = (ViewGroup) q.kids.get(0); while (all.kids.size() > 12) all.kids.remove(12); all.natural -= 18 * step; q.lay(); int max = q.max(); focus(q, 1); for (int i = 0; i < 3; i++) frame(q, 16); is(true, q.x < max - 40, "back at once: " + q.x + " of " + max);
        // stopped halfway: the next slide starts from standing still
        q = row(24, 0, same(30, cw)); q.lay(); focus(q, 1); frame(q, 16); int first = q.x; while (q.due) frame(q, 16); focus(q, 20); for (int i = 0; i < 4; i++) frame(q, 16); q.scrollTo(5 * step, 0); focus(q, 6); frame(q, 16); is(5 * step + first, q.x, "no speed left from before");
        // shorter while it slides
        focus(r, 25); frame(r, 16); fill(r, 24, 0, same(12, cw)); r.lay(); is(r.max(), r.rest(), "no further than there is"); while (r.due) frame(r, 16); is(r.max(), r.x, "there");
        // its cards come and go while nothing moves: a layout starts no slide
        r = row(24, 0, same(30, cw)); r.lay(); r.scrollTo(5 * step, 0); r.lay(); is(5 * step + " false", r.x + " " + r.due, "still");
        Random z = new Random(8); for (int t = 0; t < 3000; t++) { r = row(24, 0, same(5 + z.nextInt(30), 120 + z.nextInt(400))); r.lay(); int last = cards(r).size() - 1, on = 0;
            for (int k = 0; k < 12; k++) { on = Math.max(0, Math.min(last, on + z.nextInt(3) - 1)); focus(r, on); for (int i = z.nextInt(20); i > 0 && r.due; i--) frame(r, 8 + z.nextInt(30)); if (z.nextInt(5) == 0) r.lay(); }
            int goal = r.rest(); for (int i = 0; r.due; i++) { frame(r, 16); is(true, i < 60, "it ends"); } is(goal, r.x, "where the last press sent it"); is(Math.min(r.max(), cards(r).get(on).left - EDGE), r.x, "the card you're on in its place"); }
    }

    public static void main(String[] a) {
        glides(); int slid = checks; checks = 0;
        // off: as it was
        int cw = (W - 2 * EDGE - 3 * 24) / 4;
        Home.AnchoredRow r = row(24, 0, same(9, cw));
        r.wholeCards(false, EDGE); r.lay();
        int by = focus(r, 1); slide(r, by, 5);
        is(null, r.posted, "off: nothing waits for the row to rest"); is(cw + 24, by, "a card further"); is("", said(), "off: no card is touched"); is(true, r.fades, "off: the peek fades in the margin");
        r.scrollTo(4 * (cw + 24), 0); by = r.x; fill(r, 24, 0, same(8, cw)); r.restoreFocusAfterRefresh(cards(r).get(3), by, () -> true); r.lay(); rest(r);
        is(cards(r).get(3).left - 104, r.x, "off, a title before it gone: where Android puts it, as before"); is("", said(), "off: and no card is touched");
        // Continue watching: four whole ones
        r = row(24, 0, same(9, cw)); r.wholeCards(true, EDGE);
        is("", said(), "not laid out yet"); is(false, r.fades, "nothing left to fade in the margins");
        r.lay();
        is("4-0 5-0 6-0 7-0 8-0", said(), "the rest is away at once"); is("0 1 2 3", shown(r), "four whole cards");
        for (int i = 1; i <= 3; i++) is(0, focus(r, i), "right over the cards on screen: the row stays");
        is("", said(), "and no card changes");
        by = focus(r, 4);
        is("0-160 4+160", said(), "as the row sets off: one goes, one comes"); is(cw + 24, by, "the row slides as before");
        slide(r, by, 7); is("", said(), "nothing more on the way"); rest(r); is("", said(), "nor at rest"); is("1 2 3 4", shown(r), "four again");
        for (int i = 3; i >= 1; i--) is(0, focus(r, i), "left over the cards on screen: the row stays");
        by = focus(r, 0); is(-(cw + 24), by, "off the left: a card back"); is("0+160 4-160", said(), "and back"); slide(r, by, 4); rest(r); is("0 1 2 3", shown(r), "from the start");
        // laid out anew just as Android has jumped there and not yet back
        by = focus(r, 4); said(); r.scrollTo(by, 0); r.lay(); r.scrollTo(4, 0); r.lay(); r.scrollTo(by / 2, 0); r.scrollTo(by, 0); is("", said(), "still on its way: the fade goes on"); rest(r); is("1 2 3 4", shown(r), "and there");
        r.scrollTo(by / 2, 0); is("4-0", said(), "from rest, not asked by a press: at once"); is("1 2 3", shown(r), "what's whole there"); r.scrollTo(0, 0); rest(r); said();
        // the end of the row: the last card on the right margin
        by = focus(r, 8); slide(r, by, 3); rest(r); is("5 6 7 8", shown(r), "the last four"); said();
        is(0, focus(r, 6), "within the last four the row stays"); is("", said(), "so nothing changes");
        // to the start in one go, as when the shelves open
        r.scrollTo(0, 0); is("0+0 1+0 2+0 3+0 5-0 6-0 7-0 8-0", said(), "put back at once: no fade"); is("0 1 2 3", shown(r), "the first four");
        // a second press while it slides
        by = focus(r, 4); slide(r, by / 2, 2); by = focus(r, 5); slide(r, by, 3); rest(r); is("2 3 4 5", shown(r), "two presses in a row"); said();
        // stopped halfway by something else
        by = focus(r, 6); slide(r, by / 2, 2); rest(r); is("3 4 5 6", shown(r), "a slide that stopped halfway: a card on the left margin there too"); rest(r); is("3 4 5 6", shown(r), "and it stays");
        // an app goes while the row slides, and you moved off it: where it was going is inside a card now
        said(); r.scrollTo(0, 0); rest(r); by = focus(r, 6); slide(r, by / 2, 2); fill(r, 24, 0, 180, cw, cw, cw, cw, cw, cw, cw); r.lay(); r.scrollTo(by, 0); rest(r); rest(r); { boolean left = false; for (View c : cards(r)) left |= c.alpha == 1 && Math.abs(c.left - r.x - EDGE) <= 10; is(true, left, "at rest there's one on the left margin again"); } fill(r, 24, 0, same(9, cw)); r.scrollTo(0, 0); r.lay(); rest(r); said();
        // someone drags it with a mouse
        r.scrollTo(0, 0); said(); r.scrollTo(30, 0); r.scrollTo(60, 0); is("0-0", said(), "moved by hand: what's whole where it is");
        r.scrollTo(0, 0); said();
        // Reduced motion
        r.setSmoothScrollingEnabled(false); by = focus(r, 4); is("0-0 4+0", said(), "Reduced motion: at once"); slide(r, by, 1); r.setSmoothScrollingEnabled(true); rest(r); said();
        // a refill in place: the new cards are away at once, the row stays
        fill(r, 24, 0, same(7, cw)); r.lay(); is("0-0 5-0 6-0", said(), "new cards"); is("1 2 3 4", shown(r), "the row where it was");
        fill(r, 24, 0, same(2, cw)); r.lay(); is("0 1", shown(r), "a short row"); is(0, r.x, "back at the start"); said();
        // the focus comes back after a refill, further on
        fill(r, 24, 0, same(9, cw)); r.lay(); said(); r.restoreFocusAfterRefresh(cards(r).get(4), Home.AnchoredRow.AT_CARD, () -> true); r.lay(); is("4 5 6 7", shown(r), "the card that had it on the left margin");
        // a title before it is gone after a refresh: the card you're on keeps its place on the margin, it's never away (Codex)
        for (int on = 0; on < 8; on++) for (int gone = 1; gone <= 3; gone++) for (int at = 0; at < 6; at++) {
            fill(r, 24, 0, same(9, cw)); r.scrollTo(0, 0); r.lay(); r.scrollTo(at * (cw + 24), 0); int was = r.x;
            fill(r, 24, 0, same(9 - gone, cw)); final View c = cards(r).get(Math.min(on, 8 - gone)); r.restoreFocusAfterRefresh(c, was, () -> true); r.lay(); rest(r);
            is(1f, c.alpha, "after a refresh the card with focus is there"); is(true, c.left - r.x >= EDGE - 10 && c.right - r.x <= W - EDGE + 10, "and whole"); is(4, shown(r).split(" ").length, "with three others");
        }
        fill(r, 24, 0, same(9, cw)); r.scrollTo(0, 0); r.lay(); r.scrollTo(2 * (cw + 24), 0); int stays = r.x; fill(r, 24, 0, same(9, cw)); r.restoreFocusAfterRefresh(cards(r).get(4), stays, () -> true); r.lay(); is(stays, r.x, "nothing gone: the row stays where it was"); said();
        // refilled while it was on its way elsewhere: what counts is where it's put
        r.scrollTo(0, 0); by = focus(r, 5); slide(r, by / 5, 1); fill(r, 24, 0, same(9, cw)); r.restoreFocusAfterRefresh(cards(r).get(2), Home.AnchoredRow.AT_CARD, () -> true); r.lay(); is("2 3 4 5", shown(r), "at once, not where it was going");
        r.restoreFocusAfterRefresh(cards(r).get(4), Home.AnchoredRow.AT_CARD, () -> true); r.lay();
        // switched off again, while it's further on
        said(); r.wholeCards(false, EDGE); is(true, r.asked, "the room at the end goes"); r.lay(); is(8, cards(r).size() - 1, "nine cards"); is("0 1 2 3 4 5 6 7 8", shown(r), "all back"); is(true, r.fades, "with the fade"); for (String s : said().split(" ")) is(true, s.endsWith("+0"), "at once");
        by = focus(r, 1); slide(r, by, 3); rest(r); is("", said(), "off again: nothing runs");
        r.wholeCards(true, EDGE); is(true, r.asked, "and comes"); r.lay(); is("1 2 3 4", shown(r), "on again, where the row is");
        // posters and services: a frame around the art, sizes that don't come out in whole pixels
        for (int n = 5; n <= 9; n++) { int w = (W - 2 * EDGE - (n - 1) * 24) / n; r = row(24, 6, same(20, w)); r.wholeCards(true, EDGE); r.lay();
            for (int i = 0; i < 20; i++) { slide(r, focus(r, i), 4); rest(r); is(n, shown(r).split(" ").length, n + " posters, on card " + i); is(1f, cards(r).get(i).alpha, "the one you're on"); } }
        // a service's page: small posters, one more would stick out
        r = row(14, 0, same(20, 185)); r.wholeCards(true, EDGE); r.lay(); is("0 1 2 3 4 5 6 7", shown(r), "eight, the ninth would be cut");
        slide(r, focus(r, 19), 3); rest(r); is("12 13 14 15 16 17 18 19", shown(r), "and at the end");
        // Classic's apps: every width; the list switch or See all at the start stays with the first title
        Home.lead = 1; r = row(24, 0, same(9, cw)); r.wholeCards(true, EDGE); r.lay(); is(0, focus(r, 1), "what stands before the first title stays"); is("0 1 2 3", shown(r), "whole"); Home.lead = 0;
        // See all and the list switch before the titles: each press past the screen moves one element, as with none
        for (int lead = 0; lead <= 2; lead++) for (int small = 0; small <= 1; small++) {
            int[] w = same(12, cw); for (int i = 0; i < lead; i++) if (small == 1) w[i] = 90;
            Home.lead = lead; r = row(24, 0, w); r.wholeCards(true, EDGE); r.lay();
            for (int i = 1; i < w.length; i++) {
                int was = r.x; boolean there = cards(r).get(i).alpha == 1; slide(r, focus(r, i), 4); rest(r);
                String what = lead + " before the titles" + (small == 1 ? ", narrow" : "") + ", right to " + i;
                if (there) { is(was, r.x, what + ": on screen, the row stays"); continue; }
                int want = -1; for (View c : cards(r)) { int x = Math.min(r.max(), c.left - (EDGE)); if (x > was && cards(r).get(i).right - x <= W - EDGE + 10) { want = x; break; } }
                is(want, r.x, what + ": only as far as it takes, element by element");
            }
            for (int i = w.length - 2; i >= 0; i--) {
                int was = r.x; boolean there = cards(r).get(i).alpha == 1; slide(r, focus(r, i), 4); rest(r);
                is(there ? was : Math.max(0, cards(r).get(i).left - EDGE), r.x, lead + " before the titles, left to " + i + ": element by element too");
                is(1f, cards(r).get(i).alpha, "and whole");
            }
            is(0, r.x, "back at the start");
        }
        Home.lead = 0;
        // the apps, each as wide as its name: the one at the left is on the left margin all the way, at the end too
        Random names = new Random(31);
        for (int t = 0; t < 300; t++) {
            int[] w = new int[2 + names.nextInt(16)]; for (int i = 0; i < w.length; i++) w[i] = 150 + names.nextInt(330);
            r = row(20, 0, w); r.alignEnd = true; r.wholeCards(true, EDGE); r.lay();
            for (int k = 0; k < 2 * w.length - 1; k++) {
                int i = k < w.length ? k : 2 * w.length - 2 - k; slide(r, focus(r, i), 3); rest(r);
                boolean aligned = false; for (View c : cards(r)) aligned |= c.left - r.x == EDGE;
                is(true, aligned, "a card on the left margin, at " + i);
                View c = cards(r).get(i); is(1f, c.alpha, "the one you're on is whole"); is(true, c.right - r.x <= W - EDGE + 10, "inside the right margin");
            }
            r.wholeCards(false, EDGE); r.lay(); is(true, r.max() == Math.max(0, cards(r).get(w.length - 1).right + EDGE - W), "switch off: the row ends where it did");
        }
        r = row(20, 0, 300, 2000, 300); r.wholeCards(true, EDGE); r.lay(); is("0", shown(r), "wider than there's room, and not on it");
        slide(r, focus(r, 1), 3); rest(r); is("1", shown(r), "on it: there, though it doesn't fit"); said();
        for (int at = 0; at < 3; at++) for (int from = 0; from <= 2400; from += 300) { fill(r, 20, 0, at == 0 ? new int[] {2000, 300, 300} : at == 1 ? new int[] {300, 2000, 300} : new int[] {300, 300, 2000});
            r.restoreFocusAfterRefresh(cards(r).get(at), from, () -> true); r.lay(); rest(r); is(1f, cards(r).get(at).alpha, "also after a refresh"); is(EDGE, cards(r).get(at).left - r.x, "from the margin on"); }
        // the end of the apps: as wide as their name, and still one on the left margin (1.10.1)
        r = row(20, 0, 300, 420, 260, 380, 500, 340, 280); r.wholeCards(true, EDGE); r.lay(); // the row is 2600 wide, there's room for 1664: at 936 the third is cut off
        slide(r, focus(r, 6), 4); rest(r); is(EDGE, cards(r).get(3).left - r.x, "the fourth on the left margin"); is("3 4 5 6", shown(r), "and the others behind it"); is(1040, r.x, "the room that's left is on the right");
        is(0, focus(r, 4), "nothing moves among them"); is(320 - 1040, focus(r, 1), "and back"); said();
        r.wholeCards(false, EDGE); r.lay(); is(936, r.x, "off: the last one on the right margin again"); is(2856, cards(r).get(0).in.kids.get(0).getWidth(), "no room after it"); is(0, focus(r, 6), "as before"); said();
        r.wholeCards(true, EDGE); r.lay(); is(1040, r.x, "on while it stands there: it moves up"); is("3 4 5 6", shown(r), "whole"); said();
        fill(r, 20, 0, 420, 260, 380, 500, 340, 280); r.restoreFocusAfterRefresh(cards(r).get(5), r.x, () -> true); r.lay(); is(EDGE, cards(r).get(2).left - r.x, "an app gone: still one on the margin"); is(1f, cards(r).get(5).alpha, "with the one you're on"); said();
        r = row(20, 0, 300, 420, 260); r.wholeCards(true, EDGE); r.lay(); is(0, focus(r, 2), "they fit: nothing moves"); is(1276, r.kids.get(0).getWidth(), "nor any room"); said();
        r = row(20, 0, 2400); r.wholeCards(true, EDGE); r.lay(); is(0, focus(r, 0), "one very wide one: nothing moves"); is(2656, r.kids.get(0).getWidth(), "nor any room"); said();
        r = row(24, 0, same(9, cw)); r.wholeCards(true, EDGE); r.lay(); is(9 * cw + 8 * 24 + 2 * EDGE, r.kids.get(0).getWidth(), "cards of one width: no room needed"); said();
        Random z = new Random(29); int looks = 0;
        for (int t = 0; t < 400; t++) {
            int[] w = new int[1 + z.nextInt(18)]; for (int i = 0; i < w.length; i++) w[i] = 120 + z.nextInt(420);
            r = row(20, 0, w); r.wholeCards(true, EDGE); r.lay();
            for (int k = 0; k < 40; k++) {
                int i = z.nextInt(w.length), d = focus(r, i), goal = r.x + d; View.log.clear();
                boolean stop = z.nextInt(6) == 0; slide(r, stop ? d / 3 : d, 1 + z.nextInt(5)); if (!stop) is("", said(), "decided as it set off");
                if (z.nextInt(3) == 0) r.lay();
                rest(r); looks++;
                for (View c : cards(r)) { int l = c.left - r.x, q = c.right - r.x; boolean fits = l >= EDGE - 10 && q <= W - EDGE + 10; is(fits ? 1f : 0f, c.alpha, "at rest: whole or not there"); }
                if (!stop) is(1f, cards(r).get(i).alpha, "the one you're on is always there");
                if (!stop) { int first = 0; while (cards(r).get(first).alpha == 0) first++; int off = cards(r).get(first).left - r.x - EDGE; is(true, off <= 0 && off >= -10, "the first one you see stands on the left margin (or its frame just over it): " + off); }
            }
        }
        for (int t = 0; t < 2000; t++) {
            int[] w = new int[4 + z.nextInt(14)]; for (int i = 0; i < w.length; i++) w[i] = 120 + z.nextInt(420);
            r = row(20, 0, w); r.wholeCards(true, EDGE); r.lay(); slide(r, focus(r, z.nextInt(w.length)), 3); rest(r);
            int[] less = Arrays.copyOfRange(w, z.nextInt(2), w.length - z.nextInt(2)); fill(r, 20, 0, less); int on = z.nextInt(less.length);
            if (z.nextBoolean()) { r.restoreFocusAfterRefresh(cards(r).get(on), r.x, () -> true); r.lay(); is(1f, cards(r).get(on).alpha, "after a refresh: the one you're on"); } else r.lay();
            int first = 0; while (cards(r).get(first).alpha == 0) first++; int off = cards(r).get(first).left - r.x - EDGE; is(true, off <= 0 && off >= -10, "after a refresh: one on the left margin: " + off); looks++;
        }
        System.out.println("PASS: rows slide as one (" + slid + " checks)"); System.out.println("PASS: only whole cards (" + checks + " checks, " + looks + " looks at rows of every width)");
    }
}
"""
java = Path(os.environ["JAVA_HOME"]) / "bin" if os.environ.get("JAVA_HOME") else None
tool = lambda name: str(java / name) if java and (java / name).exists() else name
with tempfile.TemporaryDirectory(prefix="vesper-whole-") as folder:
    folder = Path(folder)
    (folder / "Rect.java").write_text(RECT, encoding="utf-8")
    (folder / "ViewParent.java").write_text(PARENT, encoding="utf-8")
    (folder / "AnimationUtils.java").write_text(FRAMES, encoding="utf-8")
    (folder / "Probe.java").write_text(PROBE.replace("//ROW", row), encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", ".", "Rect.java", "ViewParent.java", "AnimationUtils.java", "Probe.java", str(src / "Glide.java")], cwd=folder, check=True)
    sys.exit(subprocess.run([tool("java"), "-cp", ".", "com.vesper.home.Probe"], cwd=folder).returncode)
