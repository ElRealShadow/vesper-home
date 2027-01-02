"""Classic's title beside the bar (1.10, GitHub #24): Home's own rules for the clock's side, the date, the song and the title, run
until they settle, with every mix of buttons, margins, sizes and rows (1.10.1: also with three rows, and where the title stands above them). The title and the clock never touch, the song gives way
before the date and the date before the title, it never matters in which order things came, and no picture on the way there is wrong.
What it can't tell: how it looks (Android's own measuring is a small stand-in here).
"""
from pathlib import Path
import os
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"
home = (src / "HomeActivity.java").read_text(encoding="utf-8")


def block(start):
    """A whole member of HomeActivity.java, from its first line to the brace that closes it."""
    assert home.count(start) == 1, "HomeActivity.java no longer has exactly one: " + start
    i = home.index(start)
    depth, j = 0, home.index("{", i)
    while True:
        depth += {"{": 1, "}": -1}.get(home[j], 0)
        j += 1
        if depth == 0:
            return home[i:j]


def line(start):
    found = [l for l in home.splitlines() if l.startswith(start)]
    assert len(found) == 1, "HomeActivity.java no longer has exactly one line: " + start
    return found[0]


real = "\n".join([block(s) for s in [
    "    private void refitDate()", "    private void fitBar(FrameLayout bar, View left, View right)", "    private static int barInner(View bar)", "    private int songWidth()", "    private int dateNow()",
    "    private static int buttonsWidth(View left, View right)", "    private int barClear()", "    private void fitTitle(FrameLayout bar, View left, View right)", "    private void placeTitle()",
    "    private void afterLayout(View bar, Runnable change)", "    private int titleWidth(float dp)", "    private int dateWidth()", "    private void fitDate(FrameLayout bar, View left, View right)", "    private void fitSong(FrameLayout bar, View left, View right)",
    "    static int songRoom(int barInner,", "    static int songWordsMax(int room,", "    static boolean songFits(int room,", "    private static int barTop()", "    private static int classicTop()",
    "    private boolean heroCompact()", "    private int heroLogoMax(boolean trend)", "    private void sizeHeroTitle(CharSequence title)", "    private void syncClassicStack()",
    "    private boolean midTitle()", "    static float[] evenGaps(int[] order,", "    private static View headingOf(LinearLayout row)", "    private void liftTitle(FitHero box)",
    "    private static void setAbove(View v, float dp)", "    private static void setSpace(View v, float dp)", "    private float heroScrimAlpha()", "    static final class HeroFit",
]] + [line(s) for s in [
    "    static final float DATE_GAP = ", "    static final float CAP_END = ", "    static final float SONG_INSET = ", "    private static final float[] TITLE_OVER_FOUR = ", "    private static final float TITLE_CLEAR = ", "    private static final float SPOT_H = ", "    private static int above(View v)", "    static final long BAR_WAIT_MS = ", "    private final List<Runnable> barAsks = ", "    private View barListens;", "    private long barWaits;", "    private boolean titleHigh;", "    private int titleRoom;",
]])

# what build() forgets when it makes Home again, just before the new bar
assert home.count("        titleHigh = false;\n        titleRoom = 0;\n") == 1
real += "\n    void again() {\n" + home[home.index("        titleHigh = false;\n        titleRoom = 0;\n"):home.index("        if (keep) setTextShade(tone);")] + "    }\n    boolean dateWanted;\n"

PROBE = r'''package com.vesper.home;
import java.util.*;

class V { static float scale = 2, base = 2, rowText = 1; static int px(float v) { return Math.round(v * base); } static int dp(float v) { return Math.round(v * scale); } static float dpf(float v) { return v * scale; } static float still(float v) { return scale > base ? v * base / scale : v; } }
class ShelfStage { static final int CONTINUE = 0, WATCHLIST = 1, SERVICES = 2, COLLECTIONS = 3; }
class U {
    static final String P_CLOCK_DATE = "clock_date", P_APPS_FIRST = "apps_first"; static final int H = 1080;
    static class Main { final ArrayDeque<Runnable> q = new ArrayDeque<>(); void post(Runnable r) { q.add(r); } }
    static Main MAIN = new Main();
    static void gone(View v, boolean g) { v.setVisibility(g ? View.GONE : View.VISIBLE); }
}
class Light { static float whiteOn(int c) { return 21; } } // Tone asks it for the TV guide only
class Shade { static float left(float x) { return 0; } } // and this for See all only
class SystemClock { static long now = 5; static long uptimeMillis() { return now; } }
/** The screen: what wants a word before a picture is drawn. */
class ViewTreeObserver {
    interface OnPreDrawListener { boolean onPreDraw(); }
    final List<OnPreDrawListener> all = new ArrayList<>(); boolean isAlive() { return true; } void addOnPreDrawListener(OnPreDrawListener l) { all.add(l); } void removeOnPreDrawListener(OnPreDrawListener l) { all.remove(l); }
    static int frame = 16;
    /** Whether the picture is drawn now. */
    boolean draws() { boolean yes = true; SystemClock.now += frame; for (OnPreDrawListener l : new ArrayList<>(all)) yes &= l.onPreDraw(); return yes; }
}
class ViewGroup extends View { static class MarginLayoutParams { int height, topMargin; } final List<View> kids = new ArrayList<>(); View getChildAt(int i) { return kids.get(i); } <T extends View> T add(T v) { kids.add(v); v.parent = this; return v; } }
class View {
    static class MeasureSpec { static final int UNSPECIFIED = 0; } int tall, measured; void measure(int w, int h) { measured = tall; } int getMeasuredHeight() { return measured; } // nothing until it's asked, as with a view that's out of sight
    static final int VISIBLE = 0, GONE = 8; int w, padL, padR, vis; boolean asked = true; Object parent; ViewGroup.MarginLayoutParams lp = new LinearLayout.LayoutParams();
    ViewTreeObserver screen = new ViewTreeObserver(); int asks; ViewTreeObserver getViewTreeObserver() { return screen; } void invalidate() { asks++; }
    int getWidth() { return w; } int getPaddingLeft() { return padL; } int getPaddingRight() { return padR; } int getVisibility() { return vis; } void setVisibility(int v) { vis = v; }
    Object getParent() { return parent; } ViewGroup.MarginLayoutParams getLayoutParams() { return lp; } void requestLayout() { asked = true; }
}
class FrameLayout extends ViewGroup { static class LayoutParams extends ViewGroup.MarginLayoutParams {} }
class LinearLayout extends ViewGroup { static class LayoutParams extends ViewGroup.MarginLayoutParams {} }
class Paint { float px; float measureText(String s) { return s.length() * px * 0.55f; } }
class TextView extends View {
    String text = ""; int maxW, lines; int getLineHeight() { return Math.round(p.px * 1.366f); } final Paint p = new Paint();
    Paint getPaint() { return p; } CharSequence getText() { return text; } void setTextSize(int unit, float px) { p.px = px; asked = true; } void setMaxLines(int n) { lines = n; asked = true; } void setMaxWidth(int m) { maxW = m; asked = true; }
    float sp() { return p.px / V.scale; } int wide() { return Math.min(maxW, Math.round(p.measureText(text))); }
}
/** As Android has it: another limit alone doesn't measure the picture again. */
class ImageView extends View {
    int maxW, maxH, shown; float shape = 5; void setMaxWidth(int m) { maxW = m; } void setMaxHeight(int m) { maxH = m; }
    void measure() { if (asked) shown = Math.min(maxW, Math.round(maxH * shape)); asked = false; }
}
class Prefs { boolean date, appsFirst = true; boolean getBoolean(String k, boolean d) { return k.equals(U.P_APPS_FIRST) ? appsFirst : date; } }

class Home {
    static float EDGE = 64;
    boolean cinemaDock, classicFull, classicThree, allShelves, shelvesOpen, ambient; float shadeLevel = 1; Tone.Levels tone = Tone.NONE; int shades;
    static boolean less; boolean minimal = less; // Minimalist mode (1.10.2, GitHub #34)
    static final float CARD_PAD = 3; static class Stage { int[] order() { return new int[] {0, 1, 2, 3}; } } Stage stage = new Stage();
    int classicStack = -1; static class FitHero extends LinearLayout { int topLimit, tallest, spare; boolean middle; }
    Object displayedHeroKey = "trend:1";
    FrameLayout barView = new FrameLayout(); View barLeft = new LinearLayout(), barRight = new LinearLayout(), hero = new FitHero(), col = new LinearLayout();
    View heroScrim = new View(), heroLineRow = new View(), spotRow = new View(), heroGap = new View(), classicMidGap = new View(), cwTail = new View(), wlTail = new View(), svcTail = new View(), cwBlock = new View(), wlBlock = new View();
    LinearLayout svcBlock = new LinearLayout(), svcName = svcBlock.add(new LinearLayout()), svcRow = svcBlock.add(new LinearLayout()).add(new LinearLayout()); TextView heroLine = new TextView();
    LinearLayout songPart = new LinearLayout(), songCap = new LinearLayout(); TextView clockDate = new TextView(), heroTitle = new TextView(), heroLabel = new TextView(); ImageView heroLogo = new ImageView(); Prefs prefs = new Prefs(); int songRoom = -1;
    void setTextShade(Tone.Levels t) { shades++; } void logoAgain() {} // finishing_probe.py
    // what's in the bar, px; the words of the song (0: silent), and what shows of it: OFF, WORDS, COVER, COVER_ONLY
    int clock, sleep, buttons, words, look;

    /** showSong, as far as its width goes. */
    void showSong() {
        boolean cover = look >= 2, text = look != 3; int max = songWordsMax(songRoom, V.dp(SONG_WORDS), V.dp(SONG_DIVIDER), V.dp(SONG_COVER), cover);
        boolean show = words > 0 && look > 0 && songFits(songRoom, V.dp(SONG_DIVIDER), V.dp(SONG_MIN), V.dp(SONG_COVER), text);
        songPart.w = V.dp(SONG_DIVIDER) + (cover ? V.dp(SONG_COVER) : 0) + (text ? Math.min(max, words) : 0); songCap.padR = show && !text ? V.dp(SONG_INSET) : V.dp(CAP_END); songPart.vis = show ? 0 : 8;
    }
    int cap() { return clock - V.dp(CAP_END) + songCap.padR + dateNow() + (songPart.vis == 0 ? songPart.w : 0); }
    /** One layout of the bar: everything as wide as it wants to be (BarRow). */
    void layout() {
        clockDate.w = Math.round(clockDate.p.measureText(clockDate.text)); barLeft.w = cap() + sleep; barRight.w = cinemaDock ? buttons : barLeft.w + V.dp(BAR_GAP) + buttons;
    }
    /** Picture after picture, until nothing changes any more. What's drawn on the way is never wrong. */
    int settle() {
        int n = 0; barView.w = 1920; SystemClock.now += APART[turn++ % APART.length]; // right after each other, just inside and just past the wait, or much later
        while (true) {
            layout(); fitBar(barView, barLeft, barRight); /* Android says so after every layout, also of one as wide */ heroLogo.measure();
            if (barView.screen.draws()) {
                pictures++; if (!cinemaDock && ((FitHero) hero).topLimit == barTop()) Probe.truth(widest() + V.dp(24) <= barInner(barView) - barRight.w, "no picture with the title in the clock");
                if (U.MAIN.q.isEmpty()) return n;
            }
            if (++n > 20) throw new AssertionError("it never settles"); for (int k = U.MAIN.q.size(); k > 0; k--) U.MAIN.q.poll().run();
        }
    }
    static int pictures, turn; static final int[] APART = {0, 16, 285, 301, 317, 40, 900, 120, 5000}; int widest() { return Math.max(heroLogo.shown, Math.max(heroTitle.wide(), heroLabel.wide())); }
    Home(boolean dock, float edge) {
        EDGE = edge; cinemaDock = dock; barView.padL = barView.padR = V.px(edge); barLeft.parent = dock ? barView : barRight; hero.parent = col; col.lp = new FrameLayout.LayoutParams(); ((FitHero) hero).topLimit = col.lp.topMargin = classicTop();
        songPart.vis = 8; clockDate.vis = 8; clockDate.p.px = V.dpf(13.5f * V.rowText); songCap.padR = V.dp(CAP_END); cwBlock.vis = wlBlock.vis = 8; heroLogo.maxH = V.dp(V.still(86)); heroLogo.maxW = V.dp(V.still(440)); heroTitle.maxW = V.dp(V.still(560)); heroLabel.maxW = Integer.MAX_VALUE; heroLabel.p.px = V.dpf(11); heroLabel.text = "BECAUSE YOU WATCHED THE LORD OF THE RINGS: THE FELLOWSHIP OF THE RING"; heroLine.p.px = V.dpf(13.5f);
        svcName.lp = new LinearLayout.LayoutParams(); svcName.lp.topMargin = -Math.round(V.dp(13) * (V.rowText - 1)); svcName.tall = Math.round(V.dp(13) * V.rowText); svcName.vis = 8; heroGap.lp.height = V.dp(18);
        heroLogo.lp.topMargin = V.dp(8); heroLineRow.lp.topMargin = V.dp(7); spotRow.lp.topMargin = V.dp(12);
    }
    static View blockOf(LinearLayout row) { return (View) ((View) row.getParent()).getParent(); }
    static final int FOUR = 4, ONE_LIST = 3, CONTINUE_ONLY = 31, NO_SERVICES = 30, LIST_ONLY = 2, SERVICES_ONLY = 20, APPS_ONLY = 1;
    /** Which rows are up. As placeShelves does: the look at them comes after. */
    void rows(int n) { cwBlock.vis = n == FOUR || n == NO_SERVICES || n == CONTINUE_ONLY ? 0 : 8; wlBlock.vis = n == APPS_ONLY || n == CONTINUE_ONLY || n == SERVICES_ONLY ? 8 : 0; svcBlock.vis = n == FOUR || n == ONE_LIST || n == CONTINUE_ONLY || n == SERVICES_ONLY ? 0 : 8; syncClassicStack(); }
//REAL
}

public class Probe {
    static int checks, looks, high, low, songs, dates, most;
    static void is(Object want, Object got, String what) { checks++; if (!String.valueOf(want).equals(String.valueOf(got))) throw new AssertionError(what + ": expected " + want + ", got " + got + " with " + at); }
    static void truth(boolean ok, String what) { is(true, ok, what); }
    static String at = "";

    static String state(Home h) {
        return h.titleHigh + " " + h.titleRoom + " " + ((Home.FitHero) h.hero).topLimit + " " + h.col.lp.topMargin + " " + ((Home.FitHero) h.hero).tallest + "/" + ((Home.FitHero) h.hero).spare + ((Home.FitHero) h.hero).middle + " date" + h.clockDate.vis + " song" + (h.songPart.vis == 0 ? h.songPart.w : -1) + " bar" + h.barRight.w
                + " logo" + h.heroLogo.shown + " title" + h.heroTitle.maxW + "/" + h.heroTitle.sp() + "/" + h.heroTitle.lines + " " + h.heroLogo.lp.topMargin + "," + h.heroLineRow.lp.topMargin + "," + h.spotRow.lp.topMargin + " " + h.heroGap.lp.height + "," + h.classicMidGap.lp.height + "," + h.cwTail.lp.height + "," + h.wlTail.lp.height + "," + h.svcTail.lp.height;
    }

    /** What has to be true of any bar at rest in Classic. */
    static void look(Home h, int rows) {
        boolean four = rows == Home.FOUR, three = rows == Home.NO_SERVICES || rows == Home.ONE_LIST || rows == Home.CONTINUE_ONLY, lists = four || three, services = four || three && rows != Home.NO_SERVICES || rows == Home.SERVICES_ONLY; Home.FitHero box = (Home.FitHero) h.hero;
        looks++; int inner = Home.barInner(h.barView), gap = V.dp(24), least = V.dp(360), bare = h.clock + h.sleep + V.dp(8) + h.buttons; boolean text = h.look != 3, wants = h.words > 0 && h.look > 0;
        truth(h.barRight.w <= inner, "everything fits in the bar");
        is(lists && bare + gap + least <= inner, h.titleHigh, "beside the bar: over four rows or three, when it has room there without the song and the date"); is(four, h.classicFull, "four rows are four rows"); is(three, h.classicThree, "and three are three, whichever");
        int top = V.px(26 + (Home.EDGE - 48) / 2) + (h.titleHigh ? 0 : V.dp(38)); is(top, ((Home.FitHero) h.hero).topLimit, "it reaches as high as it may"); is(top, h.col.lp.topMargin, "and so does its column");
        if (h.titleHigh) { high++; truth(h.widest() + gap <= inner - h.barRight.w, "the title and the clock never touch"); truth(h.heroTitle.maxW >= least, "and it has its room"); is(h.titleRoom, h.heroLabel.maxW, "the small line above it too"); } else { low++; is(Integer.MAX_VALUE, h.heroLabel.maxW, "under the bar that line has no end"); }
        int free = inner - bare - (h.titleHigh ? gap + least : 0), date = h.prefs.date ? Math.round(h.clockDate.p.measureText(h.clockDate.text)) + V.dp(7) : 0; boolean dated = date > 0 && date <= free; if (dated) dates++;
        is(dated, h.clockDate.vis == 0, "the date shows when it fits, with a song too"); if (dated) free -= date;
        boolean sung = wants && free - V.dp(20) >= V.dp(text ? 120 : 20); is(sung, h.songPart.vis == 0, "the song has what's left"); if (sung) songs++;
        if (sung && text && h.prefs.date) truth(dated, "the words never take the date's place");
        // what's in the title block
        is((four ? V.dp(4) + "," + V.dp(5) + "," + V.dp(8) : three ? V.dp(5) + "," + V.dp(6) + "," + V.dp(10) : V.dp(8) + "," + V.dp(7) + "," + V.dp(12)).replaceAll(h.minimal ? "[0-9]+$" : "$", h.minimal ? "" + V.dp(13) : ""), h.heroLogo.lp.topMargin + "," + h.heroLineRow.lp.topMargin + "," + h.spotRow.lp.topMargin, "the gaps in it"); is(V.dp(h.minimal ? four ? 64 : three ? 76 : 86 : four ? 52 : three ? 68 : 86), h.heroLogo.maxH, "its logo's height: a bit larger in Minimalist mode");
        // the gaps between the rows, and how the title stands above them: the same for every film
        int[] gaps = four ? new int[] {11, 3, 4, 0, 1} : three ? new int[] {18, services ? 10 : 4, 4, 0, services ? 8 : 4} : services ? new int[] {18, 10, 8, 6, 8} : new int[] {18, 4, 8, 6, 4}; if (!h.prefs.appsFirst && !services) gaps[1] = 0;
        if (h.minimal) { float[] u = Home.evenGaps(h.stage.order(), h.cwBlock.vis == 0, h.wlBlock.vis == 0, services, h.prefs.appsFirst, four ? 7 : 11); gaps = new int[] {four ? 11 : 18, (int) u[2], (int) u[0], (int) u[1], (int) u[3]}; }
        View[] of = {h.heroGap, h.classicMidGap, h.cwTail, h.wlTail, h.svcTail}; for (int i = 0; i < 5; i++) is(V.dp(gaps[i]), of[i].lp.height, "gap " + i);
        is(!four || h.minimal, box.middle, "in the middle, unless there are four rows with their names"); is(four && !h.minimal ? h.svcName.vis == 0 ? 0 : V.dp(13) : V.dp(36) - V.dp(gaps[0]), box.spare, "over four, the room of the name that's gone; else 36 dp to the row");
        int tall = h.heroLabel.getLineHeight() + V.dp(four ? 4 : three ? 5 : 8) + (h.minimal ? V.dp(four ? 64 : three ? 76 : 86) + V.dp(13) : V.dp(four ? 52 : three ? 68 : 92) + V.dp(four ? 5 : three ? 6 : 7) + h.heroLine.getLineHeight() + V.dp(four ? 8 : three ? 10 : 12)) + V.dp(26); is(tall, box.tallest, "worked out for the tallest logo");
        float sp = h.heroTitle.sp(); int n = h.heroTitle.text.length();
        if (lists) {
            is(1, h.heroTitle.lines, "its name: one line"); float want = 19; for (float s : four && !h.minimal ? new float[] {22, 28, 36} : new float[] {22, 28, 36, 42}) if (n * s * V.scale * 0.55f <= h.heroTitle.maxW) want = s; is(want, Math.round(sp * 10) / 10f, "as large as fits");
        } else { is(2, h.heroTitle.lines, "its name: two lines"); is(n > 30 ? 32f : n > 22 ? 36f : 42f, Math.round(sp * 10) / 10f, "at the size of before"); is(V.dp(560), h.heroTitle.maxW, "as wide as before"); }
    }

    static Home make(boolean dock, float edge, int four, int clock, int sleep, int buttons, int date, int words, int look, String title, float shape) {
        U.MAIN.q.clear(); Home h = new Home(dock, edge); h.clock = clock; h.sleep = sleep; h.buttons = buttons; h.prefs.date = date > 0; h.clockDate.text = "Mon 28 December".substring(0, date > 1 ? 15 : 10); h.words = words; h.look = look; h.heroTitle.text = title; h.heroLogo.shape = shape;
        h.rows(four); h.sizeHeroTitle(title); most = Math.max(most, h.settle()); return h;
    }

    public static void main(String[] a) {
        float[][] sizes = {{1.74f, 1}, {2, 1}, {2, 1.17f}}; String[] titles = {"Nova", "Harbour Lights Two", "Eternal Sunshine of the Mind", "The Lord of the Rings: The Fellowship of the Ring"}; float[] shapes = {2.5f, 8.6f, 12, 21};
        for (float edge : new float[] {48, 64, 96}) for (float[] z : sizes) { V.scale = z[0]; V.rowText = z[1];
            for (int has = 0; has < 64; has++) for (int date = 0; date < 3; date++) for (int song = 0; song < 7; song++) for (int t = 0; t < 4; t++) {
                int clock = Math.round(V.dp(120) * z[1]) + ((has & 1) != 0 ? V.dp(45) : 0) + ((has & 2) != 0 ? V.dp(110) : 0), sleep = (has & 4) != 0 ? V.dp(84) : 0, buttons = V.dp(64) + ((has & 8) != 0 ? V.dp(36) : 0) + ((has & 16) != 0 ? V.dp(36) : 0) + ((has & 32) != 0 ? V.dp(112) : 0);
                int look = song == 0 ? 0 : 1 + (song - 1) % 3, words = song == 0 ? 0 : song > 3 ? V.dp(400) : V.dp(90); at = "margin " + edge + ", size " + z[0] + "/" + z[1] + ", bar " + has + ", date " + date + ", song " + song + ", title " + t;
                Home h = make(false, edge, 4, clock, sleep, buttons, date, words, look, titles[t], shapes[t]); look(h, 4); String full = state(h);
                Home u = make(false, edge, 3, clock, sleep, buttons, date, words, look, titles[t], shapes[t]); look(u, 3); String three = state(u);
                Home n = make(false, edge, 30, clock, sleep, buttons, date, words, look, titles[t], shapes[t]); look(n, 30); String none = state(n); n.rows(2); n.settle(); look(n, 2); n.rows(30); n.settle(); is(none, state(n), "the services gone, and a list gone and back"); n.rows(4); n.settle(); is(full, state(n), "the services back"); n.rows(30); n.settle(); is(none, state(n), "and gone again"); n.rows(1); n.settle(); look(n, 1);
                // things come and go in any order: it ends as if they had been there from the start
                h.rows(3); h.settle(); is(three, state(h), "a row gone"); h.words = 0; h.showSong(); h.rows(4); h.settle(); h.words = words; h.showSong(); h.settle(); is(full, state(h), "the row back, and then the song");
                h.sleep = 0; h.buttons = V.dp(64); h.settle(); h.sleep = sleep; h.settle(); h.buttons = buttons; h.settle(); is(full, state(h), "the sleep timer and the buttons back");
                h.prefs.date = !h.prefs.date; h.refitDate(); h.settle(); h.prefs.date = !h.prefs.date; h.refitDate(); h.settle(); is(full, state(h), "the date off and on");
                h.clock += V.dp(1); h.settle(); look(h, 4); h.clock -= V.dp(1); h.settle(); is(full, state(h), "another minute");
                // Minimalist mode: the same rules, with its own sizes and gaps
                Home.less = true; Home m = make(false, edge, 4, clock, sleep, buttons, date, words, look, titles[t], shapes[t]); look(m, 4); String four4 = state(m); m.rows(30); m.settle(); look(m, 30); m.rows(2); m.settle(); look(m, 2); m.rows(4); m.settle(); is(four4, state(m), "minimalist: rows come and go"); Home.less = false;
                // the Cinema Dock: as it was
                Home d = make(true, edge, 4, clock, sleep, buttons, date, words, look, titles[t], shapes[t]); int inner = Home.barInner(d.barView), bare = d.clock + d.sleep + (d.clockDate.vis == 0 ? d.dateWidth() : 0);
                truth(!d.titleHigh && !d.classicFull && !d.classicThree && ((Home.FitHero) d.hero).tallest == 0 && d.titleRoom == 0 && d.heroLogo.maxH == V.dp(86) && ((Home.FitHero) d.hero).topLimit == Home.classicTop(), "the dock's title: untouched");
                is(inner - bare - buttons - V.dp(48), d.songRoom, "the song's room there"); is(date > 0 && d.clock + d.sleep + d.dateWidth() + buttons + V.dp(48) <= inner, d.clockDate.vis == 0, "and the date's");
            }
        }
        // the shade: what's behind the title where it is now
        V.scale = 2; V.rowText = 1; at = "the shade"; Home h = make(false, 64, 4, 240, 0, 200, 0, 0, 0, "Nova", 3); truth(h.titleHigh && h.shades > 0, "looked at again when the title goes up");
        h.tone = Tone.levels(0f, 0f, 1f, 0f); is(1f, h.heroScrimAlpha(), "a bright top left: full behind a title there"); h.rows(30); h.settle(); is(1f, h.heroScrimAlpha(), "and with three rows and the clock on the right"); h.rows(2); h.settle(); is(0f, h.heroScrimAlpha(), "and none while it's lower"); h.tone = Tone.levels(0f, 0f, 0f, 1f); is(1f, h.heroScrimAlpha(), "bright in the middle: full there"); for (int three : new int[] {30, 3, 31}) { h.rows(4); h.settle(); is(0f, h.heroScrimAlpha(), "over four rows the middle doesn't count"); int before = h.shades; h.rows(three); h.settle(); is(1f, h.heroScrimAlpha(), "over three rows too: it stands in the middle, beside the bar or not"); truth(h.shades > before, "and it's looked at again then"); before = h.shades; h.rows(4); h.settle(); truth(h.shades > before, "and on the way back"); before = h.shades; h.rows(4); h.settle(); is(before, h.shades, "not when nothing moved"); } h.rows(4); h.settle(); is(0f, h.heroScrimAlpha(), "and none for a title above that"); h.rows(3); h.settle(); h.cinemaDock = true; is(0f, h.heroScrimAlpha(), "the dock's title is lower down"); h.cinemaDock = false; h.tone = Tone.levels(1f, 0f, 0f, 0f); is(1f, h.heroScrimAlpha(), "bright lower down: as before"); h.rows(4); h.settle(); is(1f, h.heroScrimAlpha(), "over four rows too: their names are there");
        // what the bar asks for comes before the next picture; also when the bar is gone by then, once; and nothing keeps a picture away for long
        at = "waiting"; Home w = make(false, 64, 4, 240, 0, 200, 0, 0, 0, "Nova", 3); int[] runs = {0}; int asked = w.barView.asks; ViewTreeObserver screen = w.barView.screen; truth(screen.draws() && screen.all.isEmpty(), "at rest nobody listens");
        w.afterLayout(w.barView, () -> runs[0]++); w.afterLayout(w.barView, () -> runs[0]++); is(asked + 2, w.barView.asks, "it asks for a picture"); is(0, runs[0], "not from inside the layout"); is(1, screen.all.size(), "one listens for all");
        View old = w.barView; w.barView = new FrameLayout(); w.barView.screen = screen; old.screen = new ViewTreeObserver(); w.afterLayout(w.barView, () -> runs[0]++); truth(!screen.draws(), "that picture waits"); is(3, runs[0], "all done, the new bar's too"); truth(screen.draws() && screen.draws(), "the next ones don't"); is(3, runs[0], "done once"); truth(screen.all.isEmpty(), "and nobody is left listening");
        for (int apart : new int[] {1, 100, 299, 300, 301, 317, 600, 5000}) { w.afterLayout(w.barView, () -> {}); truth(!screen.draws(), "the first change waits"); truth(screen.draws(), "and is there"); SystemClock.now += apart; w.afterLayout(w.barView, () -> {}); truth(!screen.draws(), "a second one, " + apart + " ms later, waits too"); truth(screen.draws(), "and is there"); }
        for (int frame : new int[] {16, 33, 90, 317, 700}) {
            ViewTreeObserver.frame = frame; Runnable[] again = new Runnable[1]; again[0] = () -> w.afterLayout(w.barView, again[0]); again[0].run(); int drawn = 0; long last = SystemClock.now, longest = 0; for (int i = 0; i < 300; i++) if (screen.draws()) { drawn++; longest = Math.max(longest, SystemClock.now - last); last = SystemClock.now; }
            truth(drawn > 0 && longest <= 300 + 3 * frame, "even if it never settled, a picture comes: " + drawn + " of 300, " + longest + " ms without one, " + frame + " ms each"); w.barAsks.clear(); truth(screen.draws() && screen.all.isEmpty(), "and then it's over");
        }
        // Home built again on the same screen while a change waits: the old bar's isn't done any more, and holds nothing up
        ViewTreeObserver.frame = 16; at = "built again"; runs[0] = 0; w.afterLayout(w.barView, () -> runs[0]++); w.again(); w.barView = new FrameLayout(); w.barView.screen = screen; truth(screen.draws(), "the new Home's first picture comes at once"); is(0, runs[0], "the old bar asks for nothing any more"); truth(screen.all.isEmpty(), "and doesn't listen");
        w.afterLayout(w.barView, () -> runs[0]++); w.again(); w.barView = new FrameLayout(); w.barView.screen = screen; w.afterLayout(w.barView, () -> runs[0] += 10); is(2, screen.all.size(), "the old one hasn't gone yet"); truth(!screen.draws(), "the new bar's own change: before the picture"); is(10, runs[0], "only that one"); is(1, screen.all.size(), "one left"); truth(screen.draws() && screen.all.isEmpty(), "and then none");
        w.afterLayout(w.barView, () -> {}); w.again(); w.barView = new FrameLayout(); w.barView.screen = screen; int shown = 0; for (int i = 0; i < 300; i++) { w.afterLayout(w.barView, () -> {}); if (screen.draws()) shown++; } truth(shown > 250, "a bar that never settles, also with the old one still there: pictures from 300 ms on, " + shown); truth(screen.draws() && screen.all.isEmpty(), "over");
        // the date taken away and given back (or the other way round) before a picture: the last wish counts
        for (boolean first : new boolean[] {true, false}) { Home d = make(false, 64, 3, 240, 0, 200, 0, 0, 0, "Nova", 3); d.clockDate.text = "Mon 28 Dec"; d.prefs.date = first; d.settle(); int was = d.clockDate.vis; is(first ? 0 : 8, was, "the date"); d.prefs.date = !first; d.refitDate(); d.prefs.date = first; d.refitDate(); d.settle(); is(was, d.clockDate.vis, "the date, as asked last"); d.prefs.date = !first; d.refitDate(); d.barView.screen.draws(); is(8 - was, d.clockDate.vis, "and once it's really asked"); }
        // at the usual margin nothing shrinks any more: the block's height at Normal against its room (161 dp, where the rows start, less the bar's top)
        truth(Home.HeroFit.scale(2 * (14 + 4 + 52 + 5 + 18 + 8 + 26), 0, 2 * (161 - 34)) == 1f, "a logo at its tallest, the details and More info at full size");
        // and in Minimalist mode, with the larger logo: its rows give back their names' room (two times 13 dp and the gap above), at any size of the words
        truth(Home.HeroFit.scale(2 * (14 + 4 + 64 + 13 + 26), 0, 2 * (161 - 34)) == 1f, "the larger logo, its small line and the round button too"); Home.less = true;
        at = "minimalist rows"; for (boolean first : new boolean[] {true, false}) for (int rows : new int[] {4, 3, 31, 30, 2, 20, 1}) { Home r = make(false, 64, 4, 240, 0, 200, 0, 0, 0, "Nova", 3); r.prefs.appsFirst = first; r.classicStack = -1; r.rows(rows); r.settle(); look(r, rows); }
        { Home l = make(false, 64, 4, 240, 0, 200, 0, 0, 0, "Nova", 3); l.svcTail = null; l.rows(2); is(0, l.classicMidGap.lp.height, "the apps as the last row: nothing under them"); }
        // from picture to picture the same, in every order of the rows, whichever are there, with the apps above or below the services: put below each other as buildShelves does
        int walked = 0; for (int[] order : new int[][] {{0, 1, 2, 3}, {0, 2, 3, 1}, {1, 3, 0, 2}, {1, 2, 0, 3}, {3, 2, 0, 1}, {2, 1, 3, 0}}) for (int there = 0; there < 16; there++) for (float gap : new float[] {7, 11}) {
            boolean cw = (there & 1) > 0, wl = (there & 2) > 0, sv = (there & 4) > 0, first = (there & 8) > 0; float[] u = Home.evenGaps(order, cw, wl, sv, first, gap); List<float[]> col = new ArrayList<>(); // {1, frame} a row, {0, dp} a gap
            for (int shelf : order) { if (shelf == 0 && cw) { col.add(new float[] {1, 0}); col.add(new float[] {0, u[0]}); } if (shelf == 1 && wl) { col.add(new float[] {1, 3}); col.add(new float[] {0, u[1]}); }
                if (shelf == 2) { if (first || sv) col.add(new float[] {1, first ? 0 : 3}); col.add(new float[] {0, u[2]}); if (!first || sv) col.add(new float[] {1, first ? 3 : 0}); if (!first || sv) col.add(new float[] {0, u[3]}); } }
            float since = -1, frame = 0; int rows = 0; for (float[] it : col) if (it[0] == 0) { truth(it[1] >= 0, "no gap below nothing"); if (since >= 0) since += it[1]; else is(0f, it[1], "nothing above the first row"); } else { if (since >= 0) is(gap, since + frame + it[1], "from picture to picture, " + Arrays.toString(order) + " " + there); since = 0; frame = it[1]; rows++; }
            is(0f, since, "nothing under the last row"); is(1 + (cw ? 1 : 0) + (wl ? 1 : 0) + (sv ? 1 : 0), rows, "all rows seen"); walked++; }
        is(192, walked, "all of them");
        for (int rows : new int[] {4, 3, 31, 30, 2, 20, 1}) { Home l = make(false, 64, 4, 240, 0, 200, 0, 0, 0, "Nova", 3); l.rows(rows); is(l.heroLogoMax(true), l.heroLogoMax(false), "a film's logo is as large in the Spotlight as in a row, so it doesn't move"); }
        at = "the shade, minimalist"; { Home b = make(false, 64, 4, 240, 0, 200, 0, 0, 0, "Nova", 3); b.tone = Tone.levels(0f, 0f, 0f, 1f); is(1f, b.heroScrimAlpha(), "a title in the middle of its room has the middle's shade too"); } Home.less = false;
        // the services above the apps; and a collection in the services' place, which keeps its name
        at = "the rows"; for (int rows : new int[] {4, 3, 31, 30, 2, 20, 1}) { Home r = make(false, 64, 4, 240, 0, 200, 0, 0, 0, "Nova", 3); r.prefs.appsFirst = false; r.classicStack = -1; r.rows(rows); r.settle(); look(r, rows); }
        for (int rows : new int[] {30, 2}) { Home l = make(false, 64, 4, 240, 0, 200, 0, 0, 0, "Nova", 3); l.svcTail = null; l.rows(rows); is(0, l.classicMidGap.lp.height, "the apps as the last row: nothing under them"); }
        Home c = make(false, 64, 4, 240, 0, 200, 0, 0, 0, "Nova", 3); is(V.dp(13), ((Home.FitHero) c.hero).spare, "the name's room"); c.svcName.vis = 0; c.rows(4); c.settle(); look(c, 4); is(0, ((Home.FitHero) c.hero).spare, "with its name: nothing over"); c.svcName.vis = 8; c.rows(4); c.settle(); look(c, 4);
        // the box holds its content, also what still has to shrink: a title that fades is drawn no further than its box
        for (int box = 0; box < 700; box += 7) for (int tall = 0; tall < 700; tall += 5) for (int up = 0; up < 200; up += 13) {
            int over = Home.HeroFit.over(tall, up, box); at = tall + " px, " + up + " up, in " + box; truth(box + over - up - tall >= 0, "all of it inside the box"); is(tall + up <= box, over == 0, "and no higher than it has to be");
        }
        // four rows and a bar with no room beside it: the title stands under the clock, and there the shade is the middle's
        at = "a full bar"; Home f = make(false, 96, 4, 1100, 0, 300, 0, 0, 0, "Nova", 3); truth(!f.titleHigh && f.classicFull, "no room beside the bar"); f.tone = Tone.levels(0f, 0f, 0f, 1f); is(1f, f.heroScrimAlpha(), "the shade under the clock"); f.tone = Tone.levels(0f, 0f, 1f, 0f); is(0f, f.heroScrimAlpha(), "not what's behind the bar");
        // how far up: every room there can be
        for (int free = -300; free < 900; free++) for (int spare = 0; spare < 60; spare += 7) {
            int mid = Home.HeroFit.lift(free, true, spare), top = Home.HeroFit.lift(free, false, spare); at = free + " free, " + spare;
            truth(mid >= 0 && top >= 0 && (free <= 0 ? mid == 0 && top == 0 : mid <= free && top <= free), "never past the clock, never into the rows");
            if (free >= 2 * spare) truth(Math.abs(free - 2 * mid) <= 1, "as much above as under it"); else if (free > 0) is(Math.min(free, spare), mid, "36 dp first");
            is(Math.max(0, Math.min(free, spare)), top, "over four rows: no more than the name left");
        }
        truth(high > 9999 && low > 9999 && songs > 9999 && dates > 9999, "all of it was seen: " + high + " " + low + " " + songs + " " + dates);
        System.out.println("PASS: Classic's title beside the clock (" + looks + " bars, " + checks + " checks, " + Home.pictures + " pictures, settled in " + most + " steps at most)");
    }
}
'''
java = Path(os.environ["JAVA_HOME"]) / "bin" if os.environ.get("JAVA_HOME") else None
tool = lambda name: str(java / name) if java and (java / name).exists() else name
with tempfile.TemporaryDirectory(prefix="vesper-title-") as folder:
    folder = Path(folder)
    (folder / "Probe.java").write_text(PROBE.replace("//REAL", real.replace("private ", "")), encoding="utf-8")
    fake = folder / "android/util"
    fake.mkdir(parents=True)
    (fake / "TypedValue.java").write_text("package android.util; public class TypedValue { public static final int COMPLEX_UNIT_PX = 0; }", encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", ".", "android/util/TypedValue.java", "Probe.java", str(src / "TopPill.java"), str(src / "Tone.java")], cwd=folder, check=True)
    sys.exit(subprocess.run([tool("java"), "-cp", ".", "com.vesper.home.Probe"], cwd=folder).returncode)
