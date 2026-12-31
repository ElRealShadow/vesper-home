"""Plays the rows with Only whole cards on (1.10, GitHub #29): the app's own AnchoredRow and Glide, with small stand-ins for
Android's scrolling row and its cards. Which cards show at rest, that one fades in as another fades out when the row sets off,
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
class MarginLayoutParams { int leftMargin, rightMargin; }
class View {
    static final int GONE = 8; int seen; MarginLayoutParams lp = new MarginLayoutParams(); int getVisibility() { return seen; } MarginLayoutParams getLayoutParams() { return lp; }
    int getMeasuredWidth() { return right - left; } int getMeasuredHeight() { return 100; } void measure(int w, int h) { right = left + w; }
    static class MeasureSpec { static final int EXACTLY = 1; static int makeMeasureSpec(int size, int mode) { return size; } static int getSize(int spec) { return spec; } }
    static final List<String> log = new ArrayList<>();
    String name = ""; int left, right, padL; float alpha = 1; boolean attached = true;
    int getLeft() { return left; } int getRight() { return right; } int getWidth() { return right - left; } int getHeight() { return 100; }
    float getAlpha() { return alpha; } int getPaddingLeft() { return padL; }
    Anim animate() { return new Anim(this); }
    boolean isAttachedToWindow() { return attached; }
    boolean requestFocus() { return true; }
    HorizontalScrollView in; /** Android asks the row around it to bring it on screen. */
    boolean requestRectangleOnScreen(android.graphics.Rect r, boolean now) {
        int d = in.computeScrollDeltaToGetChildRectOnScreen(new android.graphics.Rect(left + r.left, 0, left + r.right, 100)); if (d != 0) in.scrollTo(in.x + d, 0); return d != 0;
    }
}
class ViewGroup extends View {
    final List<View> kids = new ArrayList<>(); int natural;
    int getChildCount() { return kids.size(); } View getChildAt(int i) { return i < kids.size() ? kids.get(i) : null; }
}
/** Android's own row: what the app's builds on. */
class HorizontalScrollView extends ViewGroup {
    int x; boolean smooth = true, fades = true; Runnable posted;
    HorizontalScrollView(Context c) {}
    void setSmoothScrollingEnabled(boolean on) { smooth = on; } boolean isSmoothScrollingEnabled() { return smooth; }
    void setHorizontalFadingEdgeEnabled(boolean on) { fades = on; }
    int getScrollX() { return x; }
    int max() { return kids.isEmpty() ? 0 : Math.max(0, kids.get(0).getWidth() - getWidth()); }
    void scrollTo(int to, int y) { to = Math.max(0, Math.min(max(), to)); if (to == x) return; int o = x; x = to; onScrollChanged(x, 0, o, 0); }
    void smoothScrollBy(int dx, int dy) {}
    void removeCallbacks(Runnable r) { if (posted == r) posted = null; } void postDelayed(Runnable r, int ms) { posted = r; }
    void requestLayout() { asked = true; } boolean asked;
    void lay() { asked = false; right = Probe.W; if (!kids.isEmpty()) measureChildWithMargins(kids.get(0), Probe.W, 0, 100, 0); onLayout(true, 0, 0, getWidth(), 100); }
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
        for (int i = 0; i < widths.length; i++) { View c = new View(); c.name = "" + i; c.in = r; c.left = at; c.right = at + widths[i] + 2 * inset; c.lp.rightMargin = gap - 2 * inset; at = c.right + gap - 2 * inset; cards.kids.add(c); }
        cards.right = cards.natural = at - (gap - 2 * inset) + EDGE - inset; r.kids.clear(); r.kids.add(cards);
    }
    static int[] same(int n, int w) { int[] a = new int[n]; Arrays.fill(a, w); return a; }
    static List<View> cards(Home.AnchoredRow r) { return ((ViewGroup) r.kids.get(0)).kids; }
    static String shown(Home.AnchoredRow r) { String s = ""; for (View v : cards(r)) if (v.alpha == 1) s += " " + v.name; return s.trim(); }
    static String said() { String s = String.join(" ", View.log); View.log.clear(); return s; }
    /** Focus goes to card {@code i}: the row sets off; returns how far it slides. */
    static int focus(Home.AnchoredRow r, int i) { View c = cards(r).get(i); return r.computeScrollDeltaToGetChildRectOnScreen(new android.graphics.Rect(c.left, 0, c.right, 100)); }
    /** As Android 11 slides on a press (seen on the Shield): there at once, back to where it was, and only then step by step. */
    static void slide(Home.AnchoredRow r, int by, int steps) { int from = r.x; if (r.smooth) r.scrollTo(from + by, 0); for (int i = 1; i <= steps; i++) r.scrollTo(from + by * i / steps, 0); }
    static void rest(Home.AnchoredRow r) { if (r.posted != null) { Runnable p = r.posted; r.posted = null; p.run(); } }

    public static void main(String[] a) {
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
        by = focus(r, 1);
        is("0-160 4+160", said(), "as the row sets off: one goes, one comes"); is(cw + 24, by, "the row slides as before");
        slide(r, by, 7); is("", said(), "nothing more on the way"); rest(r); is("", said(), "nor at rest"); is("1 2 3 4", shown(r), "four again");
        by = focus(r, 0); is("0+160 4-160", said(), "and back"); slide(r, by, 4); rest(r); is("0 1 2 3", shown(r), "from the start");
        // laid out anew just as Android has jumped there and not yet back
        by = focus(r, 1); said(); r.scrollTo(by, 0); r.lay(); r.scrollTo(4, 0); r.lay(); r.scrollTo(by / 2, 0); r.scrollTo(by, 0); is("", said(), "still on its way: the fade goes on"); rest(r); is("1 2 3 4", shown(r), "and there");
        r.scrollTo(by / 2, 0); is("4-0", said(), "from rest, not asked by a press: at once"); is("1 2 3", shown(r), "what's whole there"); r.scrollTo(0, 0); rest(r); said();
        // the end of the row: the last card on the right margin
        by = focus(r, 8); slide(r, by, 3); rest(r); is("5 6 7 8", shown(r), "the last four"); said();
        is(0, focus(r, 6), "within the last four the row stays"); is("", said(), "so nothing changes");
        // to the start in one go, as when the shelves open
        r.scrollTo(0, 0); is("0+0 1+0 2+0 3+0 5-0 6-0 7-0 8-0", said(), "put back at once: no fade"); is("0 1 2 3", shown(r), "the first four");
        // a second press while it slides
        by = focus(r, 1); slide(r, by / 2, 2); by = focus(r, 2); slide(r, by, 3); rest(r); is("2 3 4 5", shown(r), "two presses in a row"); said();
        // stopped halfway by something else
        by = focus(r, 3); slide(r, by / 2, 2); rest(r); is("3 4 5 6", shown(r), "a slide that stopped halfway: a card on the left margin there too"); rest(r); is("3 4 5 6", shown(r), "and it stays");
        // an app goes while the row slides, and you moved off it: where it was going is inside a card now
        said(); r.scrollTo(0, 0); rest(r); by = focus(r, 3); slide(r, by / 2, 2); fill(r, 24, 0, 180, cw, cw, cw, cw, cw, cw, cw); r.lay(); r.scrollTo(by, 0); rest(r); rest(r); { boolean left = false; for (View c : cards(r)) left |= c.alpha == 1 && Math.abs(c.left - r.x - EDGE) <= 10; is(true, left, "at rest there's one on the left margin again"); } fill(r, 24, 0, same(9, cw)); r.scrollTo(0, 0); r.lay(); rest(r); said();
        // someone drags it with a mouse
        r.scrollTo(0, 0); said(); r.scrollTo(30, 0); r.scrollTo(60, 0); is("0-0", said(), "moved by hand: what's whole where it is");
        r.scrollTo(0, 0); said();
        // Reduced motion
        r.setSmoothScrollingEnabled(false); by = focus(r, 1); is("0-0 4+0", said(), "Reduced motion: at once"); slide(r, by, 1); r.setSmoothScrollingEnabled(true); rest(r); said();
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
        System.out.println("PASS: only whole cards (" + checks + " checks, " + looks + " looks at rows of every width)");
    }
}
"""
java = Path(os.environ["JAVA_HOME"]) / "bin" if os.environ.get("JAVA_HOME") else None
tool = lambda name: str(java / name) if java and (java / name).exists() else name
with tempfile.TemporaryDirectory(prefix="vesper-whole-") as folder:
    folder = Path(folder)
    (folder / "Rect.java").write_text(RECT, encoding="utf-8")
    (folder / "Probe.java").write_text(PROBE.replace("//ROW", row), encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", ".", "Rect.java", "Probe.java", str(src / "Glide.java")], cwd=folder, check=True)
    sys.exit(subprocess.run([tool("java"), "-cp", ".", "com.vesper.home.Probe"], cwd=folder).returncode)
