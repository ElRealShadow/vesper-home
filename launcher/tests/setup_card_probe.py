"""The setup card on a new TV (1.9.3), played with HomeActivity's own code: when it's there, what its button does, Vesper's
sky behind it, and what comes when the steps are done, the checklist is hidden, a key or your own list brings films.

The views, the settings and the TV's own answers are small stand-ins. What it can't tell: how it looks, and how quick
the sky is drawn on a TV.
"""
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
home = (root / "launcher/src/com/vesper/home/HomeActivity.java").read_text(encoding="utf-8")


def block(start):
    """A whole member, from its first line to the brace that closes it."""
    assert home.count(start) == 1, "not exactly once: " + start
    i = home.index(start)
    depth, j = 0, home.index("{", i)
    while True:
        depth += {"{": 1, "}": -1}.get(home[j], 0)
        j += 1
        if depth == 0:
            return home[i:j]


parts = "\n".join(block(s) for s in (
    "    private boolean needsSetup() {", "    static boolean setupCardDue(", "    private boolean setupCardDue() {", "    private void checkSetupCard() {", "    private boolean greets() {", "    private boolean skyDue() {",
    "    private void showSky() {", "    private void putSky() {", "    private void dressSpotBtn() {", "    private void showGreeting() {", "    private void showGreeting(boolean instant) {", "    private boolean spotReady() {",
    "    private void restoreSpotlightIfNeeded() {", "    private void leaveWallpapers() {", "    private void dropOwnTitles() {", "    private void applyTrending(", "    private void syncTrendHero() {", "    private boolean liveHeroUp() {", "    static boolean liveHero(", "    private static boolean isTrendKey(Object key)",
    "    private View startingPoint() {", "    private void focusDefault() {", "    private boolean takeFocus("))
parts += "\n    private boolean setupCard;\n"
click = home[home.index("        btn.setOnClickListener(v -> {\n            if (setupCard) {"):]
click = click[:click.index("        });") + 11]
focus = home[home.index("        btn.setOnFocusChangeListener((v, has) -> {\n            styleSpotBtn(has);"):]
focus = focus[:focus.index("        });") + 11]
row = [l for l in home.split("\n") if 'spotRow.setVisibility(isTrend || ("greet".equals(key)' in l]
assert len(row) == 1
restore = home[home.index("        if (wall == null || wall.hasImage()) return;\n        if (wallpaperMode()) {"):]
restore = restore[:restore.index("        } else if (lastArt != null) {")] + "        } else film++;\n"

CODE = r'''
import java.util.*;
import java.util.function.*;

public class HomeActivity {
//PARTS
    void click() { View btn = spotBtn;
//CLICK
    }
    void listen() { View btn = spotBtn;
//FOCUS
    }
    int film; void restorePictures() {
//RESTORE
    }
    // ------------------------------------------------------------------ stand-ins
    static class Context {} static String trendKey(Nuvio.Item i) { return "trend:" + i.t; } void showTrend(int i, boolean restart) { showTrend(i); }
    static class R { static class string { static final String hm_welcome = "Welcome to Vesper", hm_setup_title = "Make it yours", hm_setup_line = "Four short steps", hm_setup_button = "Set up Vesper", more_info = "More info", hm_more_info_desc = "More about it", hm_greeting_name = "name"; } }
    static class Tr { static String s(String t, Object... a) { return t; } static String datePattern(Locale l, String a, String b) { return a; } }
    static class TextUtils { static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; } }
    static class DateFormat { static CharSequence format(String p, Date d) { return "Saturday"; } }
    static class KeyEvent { static final int ACTION_DOWN = 0; } static class U { static final String P_NAME = "name"; static final Q MAIN = new Q(main), ART = new Q(art); static final int GONE = 8; static void gone(View v, boolean g) { if (v != null) v.vis = g ? 8 : 0; } static boolean lowRam(Object c) { return false; } }
    static final List<Runnable> main = new ArrayList<>(), art = new ArrayList<>();
    static class Q { final List<Runnable> l; Q(List<Runnable> l) { this.l = l; } void post(Runnable r) { l.add(r); } void execute(Runnable r) { l.add(r); } void removeCallbacks(Runnable r) { l.remove(r); } }
    static class Prefs { final Map<String, Object> m = new HashMap<>(); String getString(String k, String d) { return (String) m.getOrDefault(k, d); } boolean getBoolean(String k, boolean d) { return (Boolean) m.getOrDefault(k, d); } }
    static class SettingsActivity { static final String P_HIDE_SETUP = "setup_hidden", EXTRA_SETUP_CHECKLIST = "list"; static int others; static int asked; static int setupDone(Object c, Prefs p) { asked++; return others + (p.getString("tmdb_key", "").isEmpty() ? 0 : 1); } }
    static class Intent { Intent(Object c, Class<?> k) {} String x; Intent putExtra(String k, boolean v) { x = k; return this; } }
    static View focused; interface F { void on(View v, boolean has); } interface C { void on(View v); } interface An { }
    static class View { static final int VISIBLE = 0, GONE = 8, NO_ID = -1; int id = ++ids, vis; F f; C c; String says; String name; View(String n) { name = n; } int getId() { return id; } boolean hasFocus() { return focused == this; } int getVisibility() { return vis; } void setVisibility(int v) { vis = v; } void setContentDescription(String s) { says = s; } void setText(String t) { says = t; }
        boolean requestFocus() { if (focused == this) return true; View was = focused; focused = this; if (was != null && was.f != null) was.f.on(was, false); if (f != null) f.on(this, true); return true; } void post(Runnable r) { main.add(r); } void setOnClickListener(C c) { this.c = c; } void setOnFocusChangeListener(F f) { this.f = f; }
        View getParent() { return null; } boolean isAttachedToWindow() { return true; } Anim animate() { return new Anim(); } Object getBackground() { return null; } void setBackground(Object o) {} }
    static class Anim { Anim scaleX(float f) { return this; } Anim scaleY(float f) { return this; } Anim setDuration(long l) { return this; } Anim setInterpolator(Object o) { return this; } void start() {} } static class DecelerateInterpolator {}
    static int ids = 100; int inputVersion; static class ViewGroup extends View { ViewGroup() { super("group"); } } static class HorizontalScrollView extends View { HorizontalScrollView() { super("scroll"); } void smoothScrollTo(int x, int y) {} } static class Row extends View { List<View> kids = new ArrayList<>(); Row(String n, View... v) { super(n); kids.addAll(Arrays.asList(v)); } View getChildAt(int i) { return i < kids.size() ? kids.get(i) : null; } int getChildCount() { return kids.size(); } }
    static class Bitmap {} static class IntroSky { static class Sky { static int drawn; static boolean full; static Bitmap picture(Object c, int w, int h, boolean low) { if (full) throw new OutOfMemoryError(); drawn++; return new Bitmap(); } } } static class Tone { static final Object NONE = "none"; }
    static class Wall { Bitmap up; boolean hasImage() { return up != null; } void release() { up = null; } }
    static class Nuvio { static class Item { String t; Item(String t) { this.t = t; } } static void open(Object c, Item i) {} }
    static class HeroState { Object key; String art; }
    // ------------------------------------------------------------------ Home, as far as this needs it
    Prefs prefs = new Prefs(); List<Nuvio.Item> trend = new ArrayList<>(); int trendIdx; boolean trendOwn, firstKeyDone, navigated, cinemaDock = true, wallpapers, away, destroyed, wpActive, wpAsked, artComing; int wpToken, heroToken; HeroState lastHero;
    Object heroKey, pendingHeroKey, displayedHeroKey; Nuvio.Item displayedTrendItem; Bitmap skyWallBitmap; Wall wall = new Wall(); View root = new View("root");
    View spotBtn = new View("card"), spotBtnLabel = new View("label"), spotBtnInfo = new View("i"), spotBtnStar = new View("star"), spotDots = new View("dots"), spotRow = new View("row"), first = new View("app"), shelf = new View("shelf"); Row dockRow = new Row("dock", first), appsRow = new Row("apps"); int defaultFocusId = View.NO_ID;
    String label, title, opened; int greeted; Integer accent = 7; float shade; Object live = "live picture"; { listen(); click(); }
    View findViewById(int i) { for (View v : new View[] {spotBtn, first, shelf}) if (v.id == i) return v; return null; } View firstShelfItem() { return shelf; }
    boolean wallpaperMode() { return wallpapers; } boolean picturesAway() { return away; } boolean isDestroyed() { return destroyed; } Context getApplicationContext() { return null; } static String greeting(int h) { return "Good evening"; }
    void setHero(Object k, String l, String t, String g, String ln, float p, String r, String a) { if (k.equals(heroKey)) { pendingHeroKey = null; return; } pendingHeroKey = k; main.add(() -> { if (pendingHeroKey == k) setHeroNow(k, l, t, g, ln, p, r, a, false); }); }
    void setHeroNow(Object key, String l, String t, String g, String ln, float p, String r, String a, boolean now) { pendingHeroKey = null; heroKey = displayedHeroKey = key; label = l; title = t; heroToken++; if ("greet".equals(key)) greeted++; boolean isTrend = isTrendKey(key);
//ROW
    }
    void showOnWall(Bitmap b, int ms, Object t) { wall.up = b; } void setShadeLevel(float f) { shade = f; } void setTextShade(Object o) {} void setAccent(Integer a) { accent = a; } void styleSpotBtn(boolean f) {} int cardZoom(View v, boolean b) { return 1; } int focusMs() { return 0; } void lightFocus(View v, boolean h, float f) {} void disarmTrend() {} void spotArm(boolean b) {} void updateDockCaption(Object o) {}
    static boolean callOffComing(Object a, Object b) { return false; } void showLiveBackdrop() { wall.up = new Bitmap(); } void showBackdrop(Object k, String a, int t) { film++; } void showWallpaper(boolean n) {} Nuvio.Item findInContinue(Nuvio.Item i) { return null; } void openDetails(Nuvio.Item i) { opened = "details " + i.t; } void openSettings(Intent i) { opened = i.x; }
    void showTrend(int i) { if (trend.isEmpty()) return; Nuvio.Item it = trend.get(0); displayedTrendItem = it; setHero("trend:" + it.t, "Popular", it.t, null, "", 0, null, "art"); } Nuvio.Item selectedTrendItem() { return null; } void mergePick(Nuvio.Item i, int n) {} void updateSpotDots() {} void prefetchTrendLogo(int i) {} View getCurrentFocus() { return focused; }

    static int checks;
    static void check(boolean ok, String what) { checks++; if (!ok) throw new AssertionError(what); }
    static void same(Object want, Object got, String what) { check(Objects.equals(want, got), what + ": " + got + ", not " + want); }
    static void rest() { while (!main.isEmpty() || !art.isEmpty()) (main.isEmpty() ? art : main).remove(0).run(); }
    static HomeActivity home(String key, boolean hidden, int others) { main.clear(); art.clear(); focused = null; HomeActivity h = new HomeActivity(); h.prefs.m.put("tmdb_key", key); h.prefs.m.put("setup_hidden", hidden); SettingsActivity.others = others; h.defaultFocusId = h.first.id; h.showGreeting(); rest(); return h; }
    void card(String when) { same("Make it yours", title, when + ": the card"); same("Set up Vesper", spotBtnLabel.says, when + ": its button"); same("Set up Vesper", spotBtn.says, when + ": read out too"); check(spotRow.vis == 0 && spotBtnStar.vis == 0 && spotBtnInfo.vis == 8 && spotDots.vis == 8, when + ": the star, no dots"); check(spotReady(), when + ": Up from the dock goes there"); opened = null; spotBtn.c.on(spotBtn); same("list", opened, when + ": OK opens the checklist"); }
    void plain(String when) { same("Good evening", title, when + ": the greeting"); check(spotRow.vis == 8 && !spotReady(), when + ": no button to reach"); same("More info", spotBtnLabel.says, when + ": the button is More info again"); opened = null; spotBtn.c.on(spotBtn); same(null, opened, when + ": and opens nothing"); }

    public static void main(String[] a) {
        for (int d = 0; d < 5; d++) for (boolean k : new boolean[] {true, false}) for (boolean hid : new boolean[] {true, false}) same(!k && !hid && d < 3, setupCardDue(k, hid, d), "due: " + k + hid + d);
        for (int n = 0; n < 3; n++) { HomeActivity h = home("", false, n); h.card(n + " steps done"); check(focused == h.spotBtn, "the highlight starts on it"); check(h.wall.up != null && h.wall.up == h.skyWallBitmap, "Vesper's sky behind it"); same(null, h.accent, "Vesper's own colour"); }
        HomeActivity h = home("", false, 3); h.plain("three steps done"); check(h.wall.up != null, "without a key the sky stays"); check(focused == null, "the highlight isn't sent to a button that isn't there");
        h = home("", true, 0); h.plain("checklist hidden"); check(h.wall.up != null, "hidden: the sky too");
        SettingsActivity.asked = 0; h = home("key", false, 0); h.plain("with a key"); check(h.wall.up == null && IntroSky.Sky.drawn > 0, "with a key nothing changes: no sky"); same(0, SettingsActivity.asked, "nor is the TV asked about the steps"); h.checkSetupCard(); rest(); same(0, SettingsActivity.asked, "also not when you're back");
        // back from the checklist
        h = home("", false, 2); h.firstKeyDone = true; int was = h.greeted; h.checkSetupCard(); rest(); same(was, h.greeted, "nothing done: nothing moves"); SettingsActivity.others = 3; h.checkSetupCard(); rest(); h.plain("the third step just done"); check(focused == h.first && h.defaultFocusId == h.first.id, "the highlight goes to the dock, and Home starts there");
        // the step was done outside Vesper: the remote's Home brings you back to the dock before Home looks at the steps again (seen on a pretend TV, 26 Dec)
        h = home("", false, 2); h.firstKeyDone = true; h.defaultFocusId = h.spotBtn.id; h.shelf.requestFocus(); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); SettingsActivity.others = 3; h.focusDefault(); h.restoreSpotlightIfNeeded(); h.checkSetupCard(); rest(); h.plain("back with the third step done"); check(focused == h.first, "the highlight goes to the dock, not to a button that does nothing: " + focused.name);
        h = home("", false, 2); h.firstKeyDone = true; h.defaultFocusId = h.spotBtn.id; h.shelf.requestFocus(); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); SettingsActivity.others = 3; h.checkSetupCard(); h.focusDefault(); rest(); check(focused == h.first && !h.setupCard, "the other way round too"); same("Some film", h.title, "a title you were on stays");
        h = home("", false, 3); h.firstKeyDone = true; h.first.requestFocus();
        SettingsActivity.others = 1; h.checkSetupCard(); rest(); h.card("a step undone"); check(focused == h.first, "the highlight stays where you are"); h.prefs.m.put("setup_hidden", true); h.checkSetupCard(); rest(); h.plain("hidden from the dock"); check(focused == h.first, "still there");
        h = home("", false, 0); h.firstKeyDone = true; h.prefs.m.put("tmdb_key", "k"); h.trend.clear(); h.checkSetupCard(); rest(); h.card("a key just typed, its films on their way"); check(focused == h.spotBtn, "you stay on it");
        h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); same("Film", h.title, "then the films, by themselves (the second review of 1.9.3)"); same("More info", h.spotBtnLabel.says, "with More info"); check(h.spotDots.vis == 0 && h.spotBtnStar.vis == 8 && h.spotBtnInfo.vis == 0, "its own look"); check(h.skyWallBitmap == null, "the sky is let go"); h.spotBtn.c.on(h.spotBtn); same("details Film", h.opened, "OK: the film"); h.checkSetupCard(); same("Film", h.title, "and the card doesn't come over it");
        h = home("", false, 2); h.firstKeyDone = true; h.prefs.m.put("tmdb_key", "saved offline"); h.checkSetupCard(); rest(); h.card("a key saved without a network"); h.prefs.m.put("setup_hidden", true); h.checkSetupCard(); rest(); h.plain("and then the checklist hidden (Codex's first review of 1.9.3)"); check(focused == h.first, "the highlight goes to the dock"); was = h.greeted; h.checkSetupCard(); rest(); same(was, h.greeted, "once");
        h = home("", false, 0); h.prefs.m.put("tmdb_key", "wrong"); h.checkSetupCard(); rest(); h.card("a key that brings nothing");
        // your own list without a key, and gone again
        h = home("", false, 0); h.trendOwn = true; h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Mine")))); rest(); same("Mine", h.title, "your own list needs no key"); h.restoreSpotlightIfNeeded(); rest(); same("Mine", h.title, "and stays"); h.wall.up = null; h.dropOwnTitles(); rest(); h.card("your list ran empty"); check(h.wall.up != null, "with its sky");
        // the films come while you're on the dock, or on a card of a shelf
        h = home("", false, 0); h.firstKeyDone = true; h.first.requestFocus(); h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); same("Film", h.title, "on the dock: the film too, not the card's words over More info"); check(focused == h.first, "you stay on the dock");
        h = home("", false, 0); h.firstKeyDone = true; h.shelf.requestFocus(); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); same("Some film", h.title, "on a shelf: your title stays");
        h = home("", false, 0); h.firstKeyDone = true; h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); h.setHero("svc:live", "", "Live", null, "", 0, null, null); rest(); h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); same("Live", h.title, "a later list of films: Live TV stays");
        // your own list runs empty while you're on More info, with no card to come (checklist hidden)
        h = home("", true, 0); h.firstKeyDone = true; h.trendOwn = true; h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Mine")))); h.spotBtn.requestFocus(); rest(); same("Mine", h.title, "your own list"); h.dropOwnTitles(); rest(); h.plain("the last one gone"); check(focused == h.first, "the highlight goes to the dock, not to a button that does nothing"); h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("New")))); rest(); same("New", h.title, "a new one: it's there");
        // a stick with no memory left
        h = home("", false, 3); h.wall.up = null; h.skyWallBitmap = null; IntroSky.Sky.full = true; h.showSky(); rest(); check(h.wall.up == null && h.skyWallBitmap == null, "no room for the sky: Home goes on without it"); IntroSky.Sky.full = false; h.showSky(); rest(); check(h.wall.up != null, "and it comes when there is");
        // to a card's title, Live TV, and back
        h = home("", false, 0); h.firstKeyDone = true; h.first.requestFocus(); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); same(8, h.spotRow.vis, "a card's title: no button under it"); h.restoreSpotlightIfNeeded(); rest(); h.card("back on the dock"); was = h.greeted; h.restoreSpotlightIfNeeded(); rest(); same(was, h.greeted, "along the dock: nothing moves");
        h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); h.spotBtn.requestFocus(); rest(); h.card("straight up to the button");
        h.setHero("svc:live", "", "Live", null, "", 0, null, null); rest(); h.accent = 5; h.showLiveBackdrop(); Bitmap live = h.wall.up; h.restoreSpotlightIfNeeded(); rest(); h.card("back from Live TV"); check(h.wall.up == h.skyWallBitmap && h.wall.up != live, "the sky again, not Live TV's"); same(null, h.accent, "nor its red");
        h.prefs.m.put("tmdb_key", "k"); h.setHero("svc:live", "", "Live", null, "", 0, null, null); rest(); h.accent = 5; h.showLiveBackdrop(); h.restoreSpotlightIfNeeded(); rest(); check(h.wall.up == null && h.accent == null, "with a key: the plain ground, as before");
        h = home("", true, 0); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); h.restoreSpotlightIfNeeded(); rest(); same("Some film", h.title, "no card: a title stays, as before");
        // the sky while something else came up, out of sight, and with your own pictures
        h = new HomeActivity(); main.clear(); art.clear(); focused = null; SettingsActivity.others = 0; h.firstKeyDone = true; h.showGreeting(); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); check(h.wall.up == null, "drawn too late: it doesn't come over a title"); h.heroKey = "greet"; h.restorePictures(); rest(); check(h.wall.up != null && h.film == 0, "back on the TV: the sky, not the last film");
        h.wall.up = null; h.heroKey = "card:x"; h.restorePictures(); same(1, h.film, "a title: its own picture");
        h = home("", false, 0); h.wall.up = null; h.away = true; h.showSky(); rest(); check(h.wall.up == null, "out of sight: nothing is put up"); h.away = false; h.wallpapers = true; h.showSky(); rest(); check(h.wall.up == null, "your own wallpapers stay"); h.card("with wallpapers too"); h.wallpapers = false; h.leaveWallpapers(); rest(); check(h.wall.up != null, "wallpapers off: the sky");
        int drawn = IntroSky.Sky.drawn; h.wall.up = null; h.showSky(); rest(); same(drawn, IntroSky.Sky.drawn, "drawn once"); h = new HomeActivity(); h.showGreeting(); h.destroyed = true; rest(); check(h.wall.up == null, "Home is gone: nothing");
        // Classic, where a shelf comes first
        h = home("", false, 2); h.cinemaDock = false; SettingsActivity.others = 3; h.checkSetupCard(); rest(); check(focused == h.shelf, "Classic: its first shelf");
        System.out.println("PASS The setup card: " + checks + " checks");
    }
}
'''
code = CODE.replace("//PARTS", parts).replace("//CLICK", click).replace("//FOCUS", focus).replace("//ROW", row[0]).replace("//RESTORE", restore)
java = os.environ.get("JAVA_HOME")
tool = lambda n: str(Path(java) / "bin" / n) if java else shutil.which(n) or "/opt/homebrew/opt/openjdk@17/bin/" + n
with tempfile.TemporaryDirectory() as d:
    f = Path(d) / "HomeActivity.java"
    f.write_text(code, encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-Xlint:none", "-encoding", "UTF-8", "-d", d, str(f)], check=True)
    sys.exit(subprocess.run([tool("java"), "-Dfile.encoding=UTF-8", "-cp", d, "HomeActivity"], timeout=120).returncode)  # a highlight sent round and round never ends
