"""The setup card on a new TV (1.9.3), played with HomeActivity's own code: when it's there, what its button does, Vesper's
sky behind it, and what comes when it's hidden, or a key or your own list brings films. Since 1.10 its button opens the
setup, and it's there as long as there's no key that works.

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
    "    private boolean needsSetup() {", "    private boolean setupCardDue() {", "    private void checkSetupCard() {", "    private void setOffCard(boolean on) {", "    private void offCardSeen() {", "    private boolean greets() {", "    private boolean skyDue() {",
    "    private void showSky() {", "    private void putSky() {", "    private void dressSpotBtn() {", "    private void showGreeting() {", "    private void showGreeting(boolean instant) {", "    private boolean spotReady() {",
    "    private void restoreSpotlightIfNeeded() {", "    private void leaveWallpapers() {", "    private void dropOwnTitles() {", "    private void applyTrending(", "    private void syncTrendHero() {", "    private void dropGoneTitle() {", "    private void greetWithoutPicture() {", "    private boolean gone(Nuvio.Item title) {", "    private void forgetArt() {", "    private void dropWall() {", "    Nuvio.Item titleOf(Object key) {", "    private boolean liveHeroUp() {", "    static boolean liveHero(", "    private static boolean isTrendKey(Object key)",
    "    private View startingPoint() {", "    private void focusDefault() {", "    private boolean takeFocus("))
parts += "\n    private boolean setupCard, offCard, offCounted;\n" + [l for l in home.split("\n") if "String OFF_CARD = " in l][0] + "\n"
parts += "".join(l + "\n" for l in home.split("\n") if "static boolean saysMore(" in l)
resume = home[home.index("        offCounted = false;\n        checkSetupCard();"):]; resume = resume[:resume.index("        updateAtmospherePause();")]
gate = block("        if (offCard) {\n            setHero(OFF_CARD, ")
side = block("            if (offCard && !setupCard && (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_LEFT)) {")
click = home[home.index("        btn.setOnClickListener(v -> {\n            if (setupCard) {"):]
click = click[:click.index("        });") + 11]
focus = home[home.index("        btn.setOnFocusChangeListener((v, has) -> {\n            styleSpotBtn(has);"):]
focus = focus[:focus.index("        });") + 11]
row = home[home.index('                spotRow.setVisibility(isTrend || ("greet".equals(key)'):]
row = "        boolean bare = minimal && !saysMore(key);\n" + row[:row.index(";") + 1]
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
    void resume() {
//RESUME
    }
    boolean key(int code) {
//SIDE
        return false;
    }
    void listen() { View btn = spotBtn;
//FOCUS
    }
    int film; void restorePictures() {
//RESTORE
    }
    // ------------------------------------------------------------------ stand-ins
    static class Context {} static String trendKey(Nuvio.Item i) { return "trend:" + i.t; } void showTrend(int i, boolean restart) { showTrend(i); }
    static class R { static class string { static final String hm_welcome = "Welcome to Vesper", hm_setup_title = "Make it yours", hm_setup_line = "A few short questions", su_wrong_later = "TMDB said no", hm_setup_button = "Set up Vesper", hm_off_label = "Home button", hm_off_title = "Switched off by the TV", hm_off_line = "Home may open the TV's own", hm_off_button = "Turn it on again", more_info = "More info", hm_more_info_desc = "More about it", hm_greeting_name = "name"; } }
    static class Tr { static String s(String t, Object... a) { return t; } static String datePattern(Locale l, String a, String b) { return a; } }
    static class TextUtils { static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; } }
    static class DateFormat { static CharSequence format(String p, Date d) { return "Saturday"; } }
    static class KeyEvent { static final int ACTION_DOWN = 0, KEYCODE_DPAD_RIGHT = 22, KEYCODE_DPAD_LEFT = 21; } final Runnable helperCheck = () -> {}; static class HomeButtonService { static final long START_MS = 60000; static int left; static boolean off; static void saysOff(Object c, int n) { left = n; } static void saidOff(Object c) { left--; } static boolean sayOff(Object c) { return left > 0 && off; } } static class U { static final String P_NAME = "name"; static final Q MAIN = new Q(main), ART = new Q(art); static final int GONE = 8, WRAP = -2; static void gone(View v, boolean g) { if (v != null) v.vis = g ? 8 : 0; } static boolean lowRam(Object c) { return false; } }
    static final List<Runnable> main = new ArrayList<>(), art = new ArrayList<>();
    static class Q { final List<Runnable> l; Q(List<Runnable> l) { this.l = l; } void post(Runnable r) { l.add(r); } void execute(Runnable r) { l.add(r); } void removeCallbacks(Runnable r) { l.remove(r); } void postDelayed(Runnable r, long ms) {} }
    static class Prefs { final Map<String, Object> m = new HashMap<>(); String getString(String k, String d) { return (String) m.getOrDefault(k, d); } boolean getBoolean(String k, boolean d) { return (Boolean) m.getOrDefault(k, d); } }
    static class SettingsActivity { static final String P_HIDE_SETUP = "setup_hidden", EXTRA_PAGE = "page", PAGE_HOME_BUTTON = "home button"; }
    /** As Setup.java, which setup_probe has as it is; {@code wrong}: TMDB said no to the key. */
    static class Setup { static final int ALL = 0; static boolean wrong; static boolean wrong(HomeActivity h) { return wrong; } static boolean keyless(HomeActivity h) { return wrong || h.prefs.getString("tmdb_key", "").isEmpty(); } static Runnable later; static void askAgain(Object c, Runnable wrong) { later = wrong; } static boolean cardDue(HomeActivity h) { return keyless(h) && !h.prefs.getBoolean("setup_hidden", false); } }
    static class SetupActivity { static Intent intent(HomeActivity h, int part) { return new Intent(h, null).putExtra("setup " + part, true); } }
    static class Intent { Intent(Object c, Class<?> k) {} String x; Intent putExtra(String k, boolean v) { x = k; return this; } Intent putExtra(String k, String v) { x = k + " " + v; return this; } }
    static View focused; interface F { void on(View v, boolean has); } interface C { void on(View v); } interface An { }
    static class View { static final int VISIBLE = 0, INVISIBLE = 4, GONE = 8, NO_ID = -1; int id = ++ids, vis; F f; C c; String says; String name; View(String n) { name = n; } int getId() { return id; } boolean hasFocus() { return focused == this; } int getVisibility() { return vis; } void setVisibility(int v) { vis = v; } void setContentDescription(String s) { says = s; } void setText(String t) { says = t; }
        boolean requestFocus() { if (focused == this) return true; View was = focused; focused = this; if (was != null && was.f != null) was.f.on(was, false); if (f != null) f.on(this, true); return true; } void post(Runnable r) { main.add(r); } void setOnClickListener(C c) { this.c = c; } void setOnFocusChangeListener(F f) { this.f = f; }
        final ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(); int left, right; ViewGroup.LayoutParams getLayoutParams() { return lp; } void setPadding(int l, int t, int r, int b) { left = l; right = r; } void requestLayout() {}
        View getParent() { return null; } boolean isAttachedToWindow() { return true; } Anim animate() { return new Anim(); } Object getBackground() { return null; } void setBackground(Object o) {} }
    static class LinearLayout extends View { int grav; LinearLayout(String n) { super(n); } void setGravity(int g) { grav = g; } }
    static class V { static int dp(float v) { return Math.round(v * 2); } } static class Gravity { static final int CENTER = 17, CENTER_VERTICAL = 16; }
    static class Anim { Anim scaleX(float f) { return this; } Anim scaleY(float f) { return this; } Anim setDuration(long l) { return this; } Anim setInterpolator(Object o) { return this; } void start() {} } static class DecelerateInterpolator {}
    static int ids = 100; int inputVersion; static class ViewGroup extends View { static class LayoutParams { int width, height; } ViewGroup() { super("group"); } } static class AnchoredRow extends View { AnchoredRow() { super("scroll"); } void glideTo(int x) {} } static class Row extends View { List<View> kids = new ArrayList<>(); Row(String n, View... v) { super(n); kids.addAll(Arrays.asList(v)); } View getChildAt(int i) { return i < kids.size() ? kids.get(i) : null; } int getChildCount() { return kids.size(); } }
    static class Bitmap {} static class IntroSky { static class Sky { static int drawn; static boolean full; static Bitmap picture(Object c, int w, int h, boolean low) { if (full) throw new OutOfMemoryError(); drawn++; return new Bitmap(); } } } static class Tone { static final Object NONE = "none"; }
    static class Wall { Bitmap up; boolean hasImage() { return up != null; } void release() { up = null; } }
    static class Nuvio { static class Item { String t; Object account; Item(String t) { this.t = t; } String key() { return "nuvio|" + t; } } static void open(Object c, Item i) {} }
    static class HeroState { Object key; String art; }
    // ------------------------------------------------------------------ Home, as far as this needs it
    List<Nuvio.Item> cwItems = new ArrayList<>(); Nuvio.Item cardItem, wallTitle, lastArtTitle; String cardKey, lastArt; Nuvio.Item findTrendItem(Object k) { for (Nuvio.Item i : trend) if (trendKey(i).equals(k)) return i; return null; }
    void title(String t, boolean account) { cardItem = wallTitle = new Nuvio.Item(t); if (account) cardItem.account = "theirs"; cardKey = cardItem.key(); lastArt = "art"; lastArtTitle = cardItem; wall.up = new Bitmap(); accent = 5; setHero(cardKey, "", t, null, "", 0, null, "art"); }
    Prefs prefs = new Prefs(); List<Nuvio.Item> trend = new ArrayList<>(); int trendIdx; boolean trendOwn, firstKeyDone, navigated, cinemaDock = true, wallpapers, away, destroyed, wpActive, wpAsked, artComing; int wpToken, heroToken; HeroState lastHero;
    Object heroKey, pendingHeroKey, displayedHeroKey; Nuvio.Item displayedTrendItem, pressed; Bitmap skyWallBitmap; Wall wall = new Wall(); View root = new View("root");
    static boolean bareHome; boolean minimal = bareHome; static final int SPOT_H = 26; View spotBtn = new LinearLayout("card"), spotBtnLabel = new View("label"), spotBtnInfo = new View("i"), spotBtnStar = new View("star"), spotDots = new View("dots"), spotRow = new View("row"), first = new View("app"), shelf = new View("shelf"); Row dockRow = new Row("dock", first), appsRow = new Row("apps"); int defaultFocusId = View.NO_ID;
    String label, title, line, opened; int greeted; Integer accent = 7; float shade; Object live = "live picture"; { listen(); click(); }
    View findViewById(int i) { for (View v : new View[] {spotBtn, first, shelf}) if (v.id == i) return v; return null; } View firstShelfItem() { return shelf; }
    boolean wallpaperMode() { return wallpapers; } boolean picturesAway() { return away; } boolean isDestroyed() { return destroyed; } Context getApplicationContext() { return null; } static String greeting(int h) { return "Good evening"; }
    void setHero(Object k, String l, String t, String g, String ln, float p, String r, String a) { if (k.equals(heroKey)) { pendingHeroKey = null; return; } pendingHeroKey = k; main.add(() -> { if (pendingHeroKey == k) setHeroNow(k, l, t, g, ln, p, r, a, false); }); }
    void setHeroNow(Object key, String l, String t, String g, String ln, float p, String r, String a, boolean now) { pendingHeroKey = null; heroKey = displayedHeroKey = key; label = l; title = t; line = ln; heroToken++; offCardSeen(); if ("greet".equals(key)) greeted++; boolean isTrend = isTrendKey(key);
//ROW
    }
    void showOnWall(Bitmap b, int ms, Object t) { wall.up = b; } void setShadeLevel(float f) { shade = f; } void setTextShade(Object o) {} void setAccent(Integer a) { accent = a; } void styleSpotBtn(boolean f) {} int cardZoom(View v, boolean b) { return 1; } int focusMs() { return 0; } void lightFocus(View v, boolean h, float f) {} void disarmTrend() {} void spotArm(boolean b) {} void updateDockCaption(Object o) {}
    static boolean callOffComing(Object a, Object b) { return false; } void showLiveBackdrop() { wall.up = new Bitmap(); } void showBackdrop(Object k, String a, int t) { film++; } static boolean isFolder(Object k) { return false; } void folderBackdrop(Object k, String a, int t) { film++; } void showWallpaper(boolean n) {} Nuvio.Item findInContinue(Nuvio.Item i) { return null; } void openDetails(Nuvio.Item i) { opened = "details " + i.t; } void openSettings(Intent i) { opened = i.x; }
    static String heroArt(Nuvio.Item i) { return "art of " + i.t; }
    void showTrend(int i) { if (trend.isEmpty()) return; Nuvio.Item it = trend.get(0);
//GATE
        displayedTrendItem = it; setHero("trend:" + it.t, "Popular", it.t, null, "", 0, null, "art"); } Nuvio.Item selectedTrendItem() { return null; } void mergePick(Nuvio.Item i, int n) {} void updateSpotDots() {} void prefetchTrendLogo(int i) {} View getCurrentFocus() { return focused; }

    static int checks;
    static void check(boolean ok, String what) { checks++; if (!ok) throw new AssertionError(what); }
    static void same(Object want, Object got, String what) { check(Objects.equals(want, got), what + ": " + got + ", not " + want); }
    static void rest() { while (!main.isEmpty() || !art.isEmpty()) (main.isEmpty() ? art : main).remove(0).run(); }
    static HomeActivity home(String key, boolean hidden) { Setup.wrong = false; main.clear(); art.clear(); focused = null; HomeActivity h = new HomeActivity(); h.prefs.m.put("tmdb_key", key); h.prefs.m.put("setup_hidden", hidden); h.defaultFocusId = h.first.id; h.showGreeting(); rest(); return h; }
    void card(String when) { same("Make it yours", title, when + ": the card"); same("Set up Vesper", spotBtnLabel.says, when + ": its button"); same("Set up Vesper", spotBtn.says, when + ": read out too"); check(spotRow.vis == 0 && spotBtnStar.vis == 0 && spotBtnInfo.vis == 8 && spotDots.vis == 8, when + ": the star, no dots"); check(spotReady(), when + ": Up from the dock goes there"); opened = null; spotBtn.c.on(spotBtn); same("setup 0", opened, when + ": OK opens the setup"); }
    void offCard(String when) { same("Home button / Switched off by the TV", label + " / " + title, when + ": it says so"); same("Turn it on again", spotBtnLabel.says, when + ": its button"); same("Turn it on again", spotBtn.says, when + ": read out too"); check(spotRow.vis == 0 && spotBtnStar.vis == 0 && spotBtnInfo.vis == 8 && spotDots.vis == 8 && spotReady(), when + ": the star, no dots, and reachable"); opened = null; spotBtn.c.on(spotBtn); same("page home button", opened, when + ": OK helps"); }
    void filmUp(String when) { same("Film", title, when); same("More info", spotBtnLabel.says, when + ": More info"); same("More about it", spotBtn.says, when + ": read out too"); check(spotRow.vis == 0 && spotBtnStar.vis == 8 && spotBtnInfo.vis == 0 && spotDots.vis == 0, when + ": its dots"); opened = null; spotBtn.c.on(spotBtn); same("details Film", opened, when + ": OK opens it"); }
    void worded(String when) { check(spotBtnLabel.vis == 0 && spotBtn.lp.width == -2 && spotBtn.left == 22 && spotBtn.right == 26 && ((LinearLayout) spotBtn).grav == 16 && spotBtnInfo.lp.width == 22, when + ": its words, at their own width"); }
    void plain(String when) { same("Good evening", title, when + ": the greeting"); check(spotRow.vis == 8 && !spotReady(), when + ": no button to reach"); same("More info", spotBtnLabel.says, when + ": the button is More info again"); opened = null; spotBtn.c.on(spotBtn); same(null, opened, when + ": and opens nothing"); }

    public static void main(String[] a) {
        for (boolean wrong : new boolean[] {false, true}) { HomeActivity h = home(wrong ? "k" : "", false); String line = h.line; if (wrong) { Setup.wrong = true; h.checkSetupCard(); rest(); line = h.line; } h.card(wrong ? "a key that turned out to be wrong" : "no key"); same(wrong ? "TMDB said no" : "A few short questions", line, "why"); check(wrong || focused == h.spotBtn, "the highlight starts on it"); check(h.wall.up != null && h.wall.up == h.skyWallBitmap, "Vesper's sky behind it"); same(null, h.accent, "Vesper's own colour"); }
        HomeActivity h = home("", true); h.plain("hidden"); check(h.wall.up != null, "without a key the sky stays"); check(focused == null, "the highlight isn't sent to a button that isn't there");
        h = home("key", false); h.plain("with a key"); check(h.wall.up == null && IntroSky.Sky.drawn > 0, "with a key nothing changes: no sky"); int same = h.greeted; h.checkSetupCard(); rest(); same(same, h.greeted, "nor when you're back");
        // back from the setup, or from Settings where it was hidden
        h = home("", false); h.firstKeyDone = true; int was = h.greeted; h.checkSetupCard(); rest(); same(was, h.greeted, "nothing done: nothing moves"); h.prefs.m.put("setup_hidden", true); h.checkSetupCard(); rest(); h.plain("just hidden"); check(focused == h.first && h.defaultFocusId == h.first.id, "the highlight goes to the dock, and Home starts there");
        // the remote's Home brings you back to the dock before Home looks at the card again (seen on a pretend TV, 26 Dec)
        h = home("", false); h.firstKeyDone = true; h.defaultFocusId = h.spotBtn.id; h.shelf.requestFocus(); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); h.prefs.m.put("setup_hidden", true); h.focusDefault(); h.restoreSpotlightIfNeeded(); h.checkSetupCard(); rest(); h.plain("back with it hidden"); check(focused == h.first, "the highlight goes to the dock, not to a button that does nothing: " + focused.name);
        h = home("", false); h.firstKeyDone = true; h.defaultFocusId = h.spotBtn.id; h.shelf.requestFocus(); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); h.prefs.m.put("setup_hidden", true); h.checkSetupCard(); h.focusDefault(); rest(); check(focused == h.first && !h.setupCard, "the other way round too"); same("Some film", h.title, "a title you were on stays");
        h = home("", true); h.firstKeyDone = true; h.first.requestFocus();
        h.prefs.m.put("setup_hidden", false); h.checkSetupCard(); rest(); h.card("no longer hidden"); check(focused == h.first, "the highlight stays where you are"); h.prefs.m.put("setup_hidden", true); h.checkSetupCard(); rest(); h.plain("hidden from the dock"); check(focused == h.first, "still there");
        h = home("", false); h.firstKeyDone = true; h.prefs.m.put("tmdb_key", "k"); h.trend.clear(); h.checkSetupCard(); rest(); h.card("a key just typed, its films on their way"); check(focused == h.spotBtn, "you stay on it");
        h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); same("Film", h.title, "then the films, by themselves (the second review of 1.9.3)"); same("More info", h.spotBtnLabel.says, "with More info"); check(h.spotDots.vis == 0 && h.spotBtnStar.vis == 8 && h.spotBtnInfo.vis == 0, "its own look"); check(h.skyWallBitmap == null, "the sky is let go"); h.spotBtn.c.on(h.spotBtn); same("details Film", h.opened, "OK: the film"); h.checkSetupCard(); same("Film", h.title, "and the card doesn't come over it");
        h = home("", false); h.firstKeyDone = true; h.prefs.m.put("tmdb_key", "saved offline"); h.checkSetupCard(); rest(); h.card("a key saved without a network"); h.prefs.m.put("setup_hidden", true); h.checkSetupCard(); rest(); h.plain("and then it hidden (Codex's first review of 1.9.3)"); check(focused == h.first, "the highlight goes to the dock"); was = h.greeted; h.checkSetupCard(); rest(); same(was, h.greeted, "once");
        h = home("", false); h.prefs.m.put("tmdb_key", "wrong"); h.checkSetupCard(); rest(); h.card("a key that brings nothing");
        // your own list without a key, and gone again
        h = home("", false); h.trendOwn = true; h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Mine")))); rest(); same("Mine", h.title, "your own list needs no key"); h.restoreSpotlightIfNeeded(); rest(); same("Mine", h.title, "and stays"); h.wall.up = null; h.dropOwnTitles(); rest(); h.card("your list ran empty"); check(h.wall.up != null, "with its sky");
        // the films come while you're on the dock, or on a card of a shelf
        h = home("", false); h.firstKeyDone = true; h.first.requestFocus(); h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); same("Film", h.title, "on the dock: the film too, not the card's words over More info"); check(focused == h.first, "you stay on the dock");
        h = home("", false); h.firstKeyDone = true; h.shelf.requestFocus(); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); same("Some film", h.title, "on a shelf: your title stays");
        h = home("", false); h.firstKeyDone = true; h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); h.setHero("svc:live", "", "Live", null, "", 0, null, null); rest(); h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); same("Live", h.title, "a later list of films: Live TV stays");
        // your own list runs empty while you're on More info, with no card to come (hidden)
        h = home("", true); h.firstKeyDone = true; h.trendOwn = true; h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Mine")))); h.spotBtn.requestFocus(); rest(); same("Mine", h.title, "your own list"); h.dropOwnTitles(); rest(); h.plain("the last one gone"); check(focused == h.first, "the highlight goes to the dock, not to a button that does nothing"); h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("New")))); rest(); same("New", h.title, "a new one: it's there");
        // the TV switched the Home button off: said before the films, over the picture of the one that was next
        h = home("key", false); HomeButtonService.left = 5; h.setOffCard(true); rest(); h.offCard("off, and no film yet (Codex)"); same(4, HomeButtonService.left, "seen: that was one"); h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); h.offCard("the films are here"); same(4, HomeButtonService.left, "the same visit: still one");
        h.firstKeyDone = true; h.restoreSpotlightIfNeeded(); h.syncTrendHero(); rest(); h.offCard("along the dock, and a new list of films"); same(false, h.key(20), "Down goes down"); HomeButtonService.left = 3;
        check(h.key(22), "Right is taken"); rest(); h.filmUp("Right: on to the films"); same(0, HomeButtonService.left, "and that was it"); same(false, h.key(22), "Right again: the next film, as ever");
        h.setOffCard(true); rest(); h.offCard("switched off once more, back on Home"); check(h.key(21), "Left too"); rest(); h.filmUp("Left: the films");
        h.setOffCard(true); rest(); h.setOffCard(false); rest(); h.filmUp("on again: the films, by themselves"); check(!h.wall.hasImage() || h.film >= 0, "nothing else moves");
        h.shelf.requestFocus(); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); h.setOffCard(true); rest(); same("Some film", h.title, "off while you're on a shelf: your title stays"); same(8, h.spotRow.vis, "with no button under it"); h.restoreSpotlightIfNeeded(); rest(); h.offCard("then up at the dock");
        h.setHero("svc:live", "", "Live", null, "", 0, null, null); rest(); h.setOffCard(false); rest(); same("Live", h.title, "on again while Live TV is up: it stays"); h.restoreSpotlightIfNeeded(); rest(); h.filmUp("and the films after it");
        h = home("", false); HomeButtonService.left = 5; h.setOffCard(true); rest(); h.card("without a key the setup card comes first: the Home button is one of its questions"); same(5, HomeButtonService.left, "and none of the five is spent"); same(false, h.key(22), "Right does nothing there"); check(h.offCard, "it waits its turn");
        // Home without any film: the setup hidden, or a TV without internet (Codex's review of the ten)
        for (String key : new String[] {"key", ""}) { h = home(key, true); h.plain("no films"); h.firstKeyDone = true; h.first.requestFocus(); HomeButtonService.left = 5; HomeButtonService.off = true;
            h.resume(); rest(); h.offCard("no films: it's said in place of the greeting"); check(focused == h.first, "the highlight stays at the dock"); same(4, HomeButtonService.left, "one");
            for (int i = 3; i >= 1; i--) { h.resume(); rest(); h.offCard("Home again"); same(i, HomeButtonService.left, "one more each time you come Home"); }
            h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); h.resume(); rest(); same("Some film", h.title, "on a shelf your title stays"); same(1, HomeButtonService.left, "not seen: not counted"); h.spotBtn.requestFocus(); rest(); h.offCard("up from there"); same(0, HomeButtonService.left, "seen now: the fifth");
            h.first.requestFocus(); h.resume(); rest(); h.plain("five times, and enough"); HomeButtonService.left = 5; h.resume(); rest(); h.spotBtn.requestFocus(); check(h.key(21), "Left"); rest(); h.plain("read, and gone"); same(0, HomeButtonService.left, "for good"); check(focused == h.first, "the highlight goes to the dock"); same(false, h.key(22), "Right there: nothing to turn to");
            HomeButtonService.left = 5; h.resume(); rest(); HomeButtonService.off = false; h.resume(); rest(); h.plain("on again: the greeting"); same(4, HomeButtonService.left, "that visit counted once"); }
        // the setup hidden while the setup card was up: one time, seen, not two (Codex's second look)
        h = home("", false); h.firstKeyDone = true; HomeButtonService.left = 5; HomeButtonService.off = true; h.resume(); rest(); h.card("the setup card first"); same(5, HomeButtonService.left, "nothing said yet"); h.prefs.m.put("setup_hidden", true); h.resume(); same(5, HomeButtonService.left, "on its way: not counted"); rest(); h.offCard("then this one"); same(4, HomeButtonService.left, "one"); h.resume(); rest(); same(3, HomeButtonService.left, "and the next");
        h = home("key", true); h.firstKeyDone = true; HomeButtonService.left = 5; h.resume(); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); same("Some film", h.title, "you went on before it came"); same(5, HomeButtonService.left, "not seen, not counted");
        // the key was only saved, and TMDB says no a moment after Home came up: the setup card takes over, and back once there's a good one
        h = home("key", false); h.firstKeyDone = true; HomeButtonService.left = 5; HomeButtonService.off = true; h.resume(); rest(); h.offCard("the key isn't known to be wrong yet"); Setup.wrong = true; Setup.later.run(); rest(); h.card("now it is: the setup first"); same(4, HomeButtonService.left, "said once"); Setup.wrong = false; h.resume(); rest(); h.card("a good key: it stays until there are films, as ever"); same(4, HomeButtonService.left, "and nothing is counted"); h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); h.offCard("the films are here: this one again"); same(3, HomeButtonService.left, "twice");
        // and with films, along the shelves: only when it was there
        h = home("key", false); h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); h.firstKeyDone = true; h.shelf.requestFocus(); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); HomeButtonService.left = 5; HomeButtonService.off = true; h.resume(); rest(); same(5, HomeButtonService.left, "on a shelf: nobody saw it"); h.restoreSpotlightIfNeeded(); rest(); h.offCard("up at the dock"); same(4, HomeButtonService.left, "now they did"); h.resume(); rest(); same(3, HomeButtonService.left, "and the next time Home comes"); HomeButtonService.off = false; HomeButtonService.left = 0;
        // a stick with no memory left
        h = home("", false); h.wall.up = null; h.skyWallBitmap = null; IntroSky.Sky.full = true; h.showSky(); rest(); check(h.wall.up == null && h.skyWallBitmap == null, "no room for the sky: Home goes on without it"); IntroSky.Sky.full = false; h.showSky(); rest(); check(h.wall.up != null, "and it comes when there is");
        // to a card's title, Live TV, and back
        h = home("", false); h.firstKeyDone = true; h.first.requestFocus(); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); same(8, h.spotRow.vis, "a card's title: no button under it"); h.restoreSpotlightIfNeeded(); rest(); h.card("back on the dock"); was = h.greeted; h.restoreSpotlightIfNeeded(); rest(); same(was, h.greeted, "along the dock: nothing moves");
        h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); h.spotBtn.requestFocus(); rest(); h.card("straight up to the button");
        h.setHero("svc:live", "", "Live", null, "", 0, null, null); rest(); h.accent = 5; h.showLiveBackdrop(); Bitmap live = h.wall.up; h.restoreSpotlightIfNeeded(); rest(); h.card("back from Live TV"); check(h.wall.up == h.skyWallBitmap && h.wall.up != live, "the sky again, not Live TV's"); same(null, h.accent, "nor its red");
        h.prefs.m.put("tmdb_key", "k"); h.setHero("svc:live", "", "Live", null, "", 0, null, null); rest(); h.accent = 5; h.showLiveBackdrop(); h.restoreSpotlightIfNeeded(); rest(); check(h.wall.up == null && h.accent == null, "with a key: the plain ground, as before");
        h = home("", true); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); h.restoreSpotlightIfNeeded(); rest(); same("Some film", h.title, "no card: a title stays, as before");
        // disconnected, or someone else in Nuvio: a title of that account is up behind the dock
        for (boolean shown : new boolean[] {true, false}) {
            h = home("k", false); h.title("Theirs", true); if (shown) rest(); h.dropGoneTitle(); rest(); h.plain("their title goes" + shown); check(h.wall.up == null && h.wallTitle == null && h.accent == null, "its picture, its name in Ambient and its colour too"); check(h.lastArt == null && h.lastArtTitle == null, "not back after Ambient either");
            h = home("k", false); h.title("Theirs", true); if (shown) rest(); h.cwItems.add(new Nuvio.Item("Theirs")); h.dropGoneTitle(); rest(); same("Theirs", h.title, "also on the list there is now: it stays"); check(h.wall.up != null && h.accent != null && h.lastArt != null, "with its picture");
            h = home("k", false); h.title("The TV's", false); if (shown) rest(); h.dropGoneTitle(); rest(); same("The TV's", h.title, "not from an account: as before");
            h = home("k", false); h.trend.add(new Nuvio.Item("Film")); h.title("Theirs", true); if (shown) rest(); h.dropGoneTitle(); rest(); same("Film", h.title, "with films: the film"); check(h.wall.up != null, "whose picture comes over it");
            h = home("k", false); h.wallpapers = true; h.title("Theirs", true); if (shown) rest(); h.dropGoneTitle(); rest(); h.plain("your own wallpaper"); check(h.wall.up != null && h.lastArt == null, "it stays, theirs doesn't come back");
        }
        // a game is in front, which has no picture of its own: theirs is still behind it (Codex, 29 December)
        for (boolean films : new boolean[] {true, false}) {
            h = home("k", false); if (films) h.trend.add(new Nuvio.Item("Film")); h.title("Theirs", true); rest(); h.setHero("gm:1", "Games", "A game", null, "", 0, null, null); rest(); check(h.wall.up != null && h.wallTitle != null, "up behind the game"); h.dropGoneTitle(); rest(); same("A game", h.title, "the game stays"); check(h.wall.up == null && h.wallTitle == null && h.accent == null && h.lastArt == null && h.lastArtTitle == null, "their picture goes, from Ambient too");
            h = home("k", false); h.title("Theirs", true); rest(); h.setHero("gm:1", "Games", "A game", null, "", 0, null, null); rest(); h.cwItems.add(new Nuvio.Item("Theirs")); h.dropGoneTitle(); rest(); check(h.wall.up != null && h.wallTitle != null && h.lastArt != null, "still on the list: it stays");
            h = home("k", false); h.title("Theirs", true); rest(); h.lastArt = "a service's"; h.lastArtTitle = null; h.setHero("svc:x", "", "A service", null, "", 0, null, null); rest(); h.dropGoneTitle(); rest(); check(h.wall.up == null && "a service's".equals(h.lastArt), "a service's own is on its way: that one is still asked for");
        }
        // the Spotlight shows Continue watching itself, and that was all there was: the list goes a moment later (a fresh review, 28 Dec)
        for (boolean account : new boolean[] {true, false}) { h = home("k", false); Nuvio.Item only = new Nuvio.Item("Theirs"); if (account) only.account = "theirs"; h.trendOwn = true; h.applyTrending(new ArrayList<>(Arrays.asList(only))); rest(); h.wall.up = new Bitmap(); h.lastArt = "art"; h.accent = 5; same("Theirs", h.title, "on Home"); h.dropOwnTitles(); rest(); h.plain("the last of your own list"); same(account, h.wall.up == null && h.lastArt == null && h.accent == null, "an account's: without its picture " + account); }
        h = home("k", false); h.title("Theirs", true); rest(); h.setHero("svc:x", "", "A service", null, "", 0, null, null); h.dropGoneTitle(); rest(); same("A service", h.title, "something else is on its way: that comes"); was = h.greeted; h.dropGoneTitle(); rest(); same(was, h.greeted, "nothing of theirs is up: nothing moves");
        // the sky while something else came up, out of sight, and with your own pictures
        h = new HomeActivity(); main.clear(); art.clear(); focused = null; Setup.wrong = false; h.firstKeyDone = true; h.showGreeting(); h.setHero("card:x", "", "Some film", null, "", 0, null, "art"); rest(); check(h.wall.up == null, "drawn too late: it doesn't come over a title"); h.heroKey = "greet"; h.restorePictures(); rest(); check(h.wall.up != null && h.film == 0, "back on the TV: the sky, not the last film");
        h.wall.up = null; h.heroKey = "card:x"; h.restorePictures(); same(1, h.film, "a title: its own picture");
        h = home("", false); h.wall.up = null; h.away = true; h.showSky(); rest(); check(h.wall.up == null, "out of sight: nothing is put up"); h.away = false; h.wallpapers = true; h.showSky(); rest(); check(h.wall.up == null, "your own wallpapers stay"); h.card("with wallpapers too"); h.wallpapers = false; h.leaveWallpapers(); rest(); check(h.wall.up != null, "wallpapers off: the sky");
        int drawn = IntroSky.Sky.drawn; h.wall.up = null; h.showSky(); rest(); same(drawn, IntroSky.Sky.drawn, "drawn once"); h = new HomeActivity(); h.showGreeting(); h.destroyed = true; rest(); check(h.wall.up == null, "Home is gone: nothing");
        // Classic, where a shelf comes first
        h = home("", false); h.cinemaDock = false; h.prefs.m.put("setup_hidden", true); h.checkSetupCard(); rest(); check(focused == h.shelf, "Classic: its first shelf");
        // Minimalist mode (1.10.2): More info is a round button with only the i, a card keeps its words, and the row keeps its room under a film's logo
        bareHome = true; h = home("", false); h.card("minimalist"); h.worded("minimalist, the card"); h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); h.filmUp("minimalist: a film"); check(h.spotBtnLabel.vis == 8 && h.spotBtn.lp.width == 52 && h.spotBtn.left == 0 && h.spotBtn.right == 0 && ((LinearLayout) h.spotBtn).grav == 17 && h.spotBtnInfo.lp.width == 27 && h.spotBtnInfo.lp.height == 27, "round, with the i in the middle");
        h.first.requestFocus(); h.setHero("svc:x", "", "A service", null, "", 0, null, null); rest(); check(h.spotRow.vis == 4, "in a row: out of sight, but its room stays"); h.setHero("svc:live", "", "Live TV", null, "", 0, null, null); rest(); check(h.spotRow.vis == 8, "Live TV keeps its lines, and needs the room"); h.showGreeting(); rest(); check(h.spotRow.vis == 8, "the greeting too");
        h = home("k", false); h.setOffCard(true); h.showGreeting(); rest(); h.offCard("minimalist, the Home button's card"); h.worded("minimalist, that card"); bareHome = false; h = home("k", false); h.applyTrending(new ArrayList<>(Arrays.asList(new Nuvio.Item("Film")))); rest(); h.worded("as it was"); h.first.requestFocus(); h.setHero("svc:x", "", "A service", null, "", 0, null, null); rest(); check(h.spotRow.vis == 8, "without it: the row goes, as before");
        System.out.println("PASS The setup card: " + checks + " checks");
    }
}
'''
code = CODE.replace("//PARTS", parts).replace("//CLICK", click).replace("//FOCUS", focus).replace("//ROW", row).replace("//RESTORE", restore).replace("//GATE", gate).replace("//SIDE", side).replace("//RESUME", resume)
java = os.environ.get("JAVA_HOME")
tool = lambda n: str(Path(java) / "bin" / n) if java else shutil.which(n) or "/opt/homebrew/opt/openjdk@17/bin/" + n
with tempfile.TemporaryDirectory() as d:
    f = Path(d) / "HomeActivity.java"
    f.write_text(code, encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-Xlint:none", "-encoding", "UTF-8", "-d", d, str(f)], check=True)
    sys.exit(subprocess.run([tool("java"), "-Dfile.encoding=UTF-8", "-cp", d, "HomeActivity"], timeout=120).returncode)  # a highlight sent round and round never ends
