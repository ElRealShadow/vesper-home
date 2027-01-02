"""Today's games from VesperTV on the Watchlist shelf (1.9.3, GitHub #16), played with the app's own code.

Games.java whole, against a small TV with other apps' rows in it, and HomeActivity's own filling of the shelf, its switch,
what waits while you're in the row and how a new score reaches a card. The rows follow the format VesperTV's maker wrote
down in the issue; the views and Android are small stand-ins. What it can't tell: how VesperTV's real rows differ from
that, how they look, and what VesperTV does with a link.
"""
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"
home = (src / "HomeActivity.java").read_text(encoding="utf-8")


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
    "    private void fillWatchlist() {", "    private List<String> sides() {", "    private void nameList(", "    private void addList(", "    private LinearLayout rowOf(", "    private boolean isListRow(", "    private void showGames(", "    private void newScore(", "    private void gameHero(", "    private FrameLayout makeGameTile(", "    private void loadGames() {", "    static boolean ofChannels(",
    "    private void takeWaitingLists() {", "    private void takeWaitingGames() {", "    private void applyFyPendingOnLeave() {", "    private boolean inWatchlistRow() {", "    private void menuChanged() {", "    private void showAddonShelf(", "    private String savedSide() {", "    private void saveSide(", "    private String sideName(",
    "    private Addons.HomeList aoListOf(", "    private Folders.Shelf collectionOf(", "    private static boolean isCollection(", "    private String rowShelf() {", "    static List<String> listShelves(",
    "    private static final class PictureTile extends FrameLayout {", "    private static final class HeroState {"))
parts += "\n" + "\n".join(l for l in home.split("\n") if l.startswith(("    private static final String SIDE_WL = ", "    private static final String SIDE_GAMES = ", "    private static final String SIDE_CO = ",
    "    private List<Games.Game> games", "    private int gamesLoads;", "    static final String SEE_ALL = ", "    static final String WL_SWITCH = ", "    private static final String WL_SWITCH = ")))

ANDROID = {
    "android/content/ComponentName": "public class ComponentName { final String p; public ComponentName(String p) { this.p = p; } public String getPackageName() { return p; } }",
    "android/content/Context": "public class Context { public ContentResolver getContentResolver() { return ContentResolver.TV; } public Object getPackageManager() { return null; } public Context getApplicationContext() { return this; } }",
    "android/content/ContentResolver": """public class ContentResolver { public static final ContentResolver TV = new ContentResolver();
        public java.util.List<java.util.Map<String, String>> channels = new java.util.ArrayList<>(), cards = new java.util.ArrayList<>(); public String fail = ""; public int asked;
        public android.database.Cursor query(android.net.Uri u, String[] cols, String a, String[] b, String s) { asked++; if (cols == null) throw new RuntimeException("no such column: split_id"); // a TV brought up to Android 12: asked for everything it says nothing
            if (fail.equals("no")) throw new SecurityException("not allowed"); if (fail.equals("null")) return null;
            if (u.s.equals("content://android.media.tv/channel")) return new android.database.Cursor(channels, cols);
            java.util.List<java.util.Map<String, String>> l = new java.util.ArrayList<>(); for (java.util.Map<String, String> m : cards) if (u.s.equals("cards/" + m.get("channel_id"))) l.add(m); return new android.database.Cursor(l, cols); } }""",
    "android/database/Cursor": """public class Cursor { final java.util.List<java.util.Map<String, String>> l; final java.util.List<String> cols; int at = -1; public static int open;
        public Cursor(java.util.List<java.util.Map<String, String>> l, String[] c) { this.l = l; open++; java.util.TreeSet<String> all = new java.util.TreeSet<>(); for (java.util.Map<String, String> m : l) all.addAll(m.keySet()); cols = c == null ? new java.util.ArrayList<>(all) : java.util.Arrays.asList(c); }
        public boolean moveToNext() { return ++at < l.size(); } public String getString(int i) { return l.get(at).get(cols.get(i)); } public long getLong(int i) { return Long.parseLong(getString(i)); } public int getColumnIndex(String c) { return cols.indexOf(c); } boolean shut; public void close() { if (!shut) open--; shut = true; } }""",
    "android/media/tv/TvContract": """public class TvContract { public static class Channels { public static final android.net.Uri CONTENT_URI = new android.net.Uri("content://android.media.tv/channel"); public static final String _ID = "_id", COLUMN_PACKAGE_NAME = "package_name", COLUMN_INTERNAL_PROVIDER_ID = "internal_provider_id"; }
        public static android.net.Uri buildPreviewProgramsUriForChannel(long id) { return new android.net.Uri("cards/" + id); } }""",
    "android/net/Uri": """public class Uri { public final String s; public Uri(String s) { this.s = s; } public String toString() { return s; } public boolean isHierarchical() { return s.contains("//"); }
        public String getQueryParameter(String k) { int q = s.indexOf('?'); if (q < 0) return null; for (String p : s.substring(q + 1).split("&")) if (p.startsWith(k + "=")) return p.substring(k.length() + 1); return null; } }""",
    "android/content/Intent": """public class Intent { public static final int URI_INTENT_SCHEME = 1, FLAG_GRANT_READ_URI_PERMISSION = 1, FLAG_GRANT_WRITE_URI_PERMISSION = 2, FLAG_GRANT_PERSISTABLE_URI_PERMISSION = 64, FLAG_GRANT_PREFIX_URI_PERMISSION = 128;
        public String pkg, data, action; public String getAction() { return action; } public ComponentName to; public Intent selector; public int flags;
        /** intent://…#Intent;package=…;component=p/c;launchFlags=0x..;end */
        public static Intent parseUri(String s, int f) throws java.net.URISyntaxException { if (!s.startsWith("intent:")) throw new java.net.URISyntaxException(s, "bad"); Intent i = new Intent(); int h = s.indexOf("#Intent;"); i.data = "vespertv:" + s.substring(7, h);
            for (String p : s.substring(h + 8).split(";")) { if (p.startsWith("package=")) i.pkg = p.substring(8); if (p.startsWith("action=")) i.action = p.substring(7); if (p.startsWith("component=")) i.to = new ComponentName(p.substring(10).split("/")[0]); if (p.startsWith("launchFlags=")) i.flags = Integer.decode(p.substring(12)); if (p.equals("SEL")) i.selector = new Intent(); } return i; }
        public android.net.Uri getData() { return new android.net.Uri(data); } public ComponentName getComponent() { return to; } public void setSelector(Intent s) { selector = s; } public void setPackage(String p) { if (selector != null) throw new IllegalArgumentException("selector"); pkg = p; } public int getFlags() { return flags; } public void setFlags(int f) { flags = f; } }""",
    "android/util/Log": "public class Log { public static int w(String t, String m, Throwable e) { return 0; } }",
}

HOME = r'''
package com.vesper.home;
import android.content.*;
import android.media.tv.TvContract;
import android.net.Uri;
import java.util.*;

class Apps { static final List<Intent> started = new ArrayList<>(); static boolean refuse; static String noted; static boolean start(Context c, Intent i) { if (refuse) return false; if ("android.settings.SETTINGS".equals(i.action)) { i = new Intent(); i.pkg = "com.amazon.tv.launcher"; } started.add(i); return true; } static void noteLaunch(Context c, String p) { noted = p; }
//OWN
}
public class HomeActivity extends Context {
//PARTS
    // ------------------------------------------------------------------ stand-ins
    static class Tr { static String s(String t, Object... a) { return a.length == 0 ? t : t.replace("%s", String.valueOf(a[0])); } }
    static class R { static class string { static final String hm_for_you = "For you", hm_watchlist = "Watchlist", hm_games = "Today's games", hm_from_addon = "from %s", hm_fy_extra = "picked", hm_saved = "saved", ap_open_failed = "Couldn't open %s"; } }
    static class Edit { final Map<String, Object> m; Edit(Map<String, Object> m) { this.m = m; } Edit putString(String k, String v) { m.put(k, v); return this; } Edit putBoolean(String k, boolean v) { m.put(k, v); return this; } void apply() {} }
    interface SharedPreferences { interface E {} }
    static class Prefs { final Map<String, Object> m = new HashMap<>(); String getString(String k, String d) { return (String) m.getOrDefault(k, d); } boolean getBoolean(String k, boolean d) { return (Boolean) m.getOrDefault(k, d); } Edit edit() { return new Edit(m); } }
    interface Focus { void onFocusChange(View v, boolean has); }
    static View focused;
    static class View { boolean gone; Object tag; ViewGroup parent; Focus f; Runnable click; String says; Object getTag() { return tag; } void setTag(Object t) { tag = t; } ViewGroup getParent() { return parent; } void setContentDescription(String s) { says = s; }
        void setOnFocusChangeListener(Focus f) { this.f = f; } Focus getOnFocusChangeListener() { return f; }
        boolean isFocused() { return focused == this; } boolean hasFocus() { return focused == this; } void post(Runnable r) { r.run(); }
        boolean requestFocus() { if (gone) return false; View was = focused; focused = this; if (was != this) { if (was != null && was.f != null) was.f.onFocusChange(was, false); if (f != null) f.onFocusChange(this, true); } return true; } }
    static class ViewGroup extends View { final List<View> kids = new ArrayList<>(); int getChildCount() { return kids.size(); } View getChildAt(int i) { return kids.get(i); } int indexOfChild(View v) { return kids.indexOf(v); }
        void removeAllViews() { made = 0; for (View v : kids) { v.parent = null; if (focused == v) focused = null; } kids.clear(); } void add(View v) { v.parent = this; kids.add(v); made++; } int made; }
    static class LinearLayout extends ViewGroup {}
    static class FrameLayout extends ViewGroup { FrameLayout(Context c) {} }
    static class AnchoredRow extends ViewGroup { static final int AT_CARD = -1; int rest() { return 0; } void restoreFocusAfterRefresh(View t, int x, java.util.function.BooleanSupplier ok) { if (ok.getAsBoolean()) t.requestFocus(); } }
    static class TextView extends View { String text = ""; void setText(String s) { text = s; } }
    static class ImageView extends View { String shows; }
    static class V { static void unclip(View v) {} }
    static class Img { interface Cb { void done(Object b); } static final Map<String, Cb> coming = new LinkedHashMap<>(); static void load(Context c, String u, int w, Cb cb) { coming.put(u, cb); } }
    static class Toast { static final int LENGTH_SHORT = 0; } static class Say { static String last; static void show(Context c, String s, int n) { last = s; } }
    static class Nuvio { static class Item { String title, channel; float progress() { return 0; } Item(String t) { title = t; } } }
    static class Watchlist { static List<Nuvio.Item> l = new ArrayList<>(); static List<Nuvio.Item> load(Context c) { return l; } static List<Nuvio.Item> newest(List<Nuvio.Item> a) { return a; } }
    static class ForYou { static String itemKey(Nuvio.Item it) { return it.title; } }
    final Runnable sawTask = () -> {};
    // each list its own row, with all the shelves at once (after 1.10.1): shelf_stage_probe.py plays those; here the lists share the one row
    static class ListRow { LinearLayout row; } boolean ownRows; List<ListRow> listRows = new ArrayList<>(); ListRow listRowOf(String side) { return null; } void fillLists() { throw new AssertionError("a row each"); }
    static class Addons { static final String P_SHELF_SIDE = "side"; static class HomeList { String key, name, addonName; HomeList(String k) { key = k; name = "List " + k; addonName = "An add-on"; } } }
    static class Folders { static class Folder {} static class Shelf { String title; List<Folder> folders = new ArrayList<>(); } }
    static class ShelfStage { List<String> l = new ArrayList<>(); String at; void lists(List<String> n, List<String> co) { if (!co.isEmpty()) throw new AssertionError("no collections here"); l = n; if (!n.contains(at)) at = n.isEmpty() ? null : n.get(0); } String list() { return at; } int turn() { return 0; } }
    static class HeldFocus {}
    static class Main { void post(Runnable r) { posted.add(r); } void postDelayed(Runnable r, long ms) {} void removeCallbacks(Runnable r) {} } static class Io { void execute(Runnable r) { io.add(r); } }
    static final List<Runnable> posted = new ArrayList<>(), io = new ArrayList<>();
    static class U { static final Main MAIN = new Main(); static final Io IO = new Io(), HERE = IO; static final String P_WL_FY = com.vesper.home.U.P_WL_FY, P_FY_ON = "fy_on", P_GAMES = com.vesper.home.U.P_GAMES, P_SEE_ALL_FIRST = "s"; }
    final Prefs prefs = new Prefs();
    final ShelfStage stage = new ShelfStage();
    LinearLayout wlRow = new LinearLayout(), wlBlock = new LinearLayout(); AnchoredRow scroll = new AnchoredRow(); { wlRow.parent = scroll; }
    View dock = new View();
    static class Menu { View from, line = new View(); boolean open; boolean isOpen() { return open; } View openedFrom() { return from; } }
    final Menu glassMenu = new Menu(); View songCap; int menuTurn; boolean ambient; List<View> topBarBtns = new ArrayList<>(); void pillLetGo(View v) {} void updateAtmospherePause() {} View dockStart() { return dock; }
    boolean sheetOpen() { return glassMenu.isOpen(); } boolean focusInPlace() { return focused != null && focused.parent == wlRow; }
    /** OK held on the card you're on: the menu comes up, takes the highlight and tells Home; and it closes, giving it back or not. */
    boolean savedNews; void watchlistChanged() { throw new AssertionError("nothing waited"); } // 1.10
    void menuUp() { glassMenu.from = focused; glassMenu.open = true; glassMenu.line.requestFocus(); menuChanged(); }
    void menuGone(boolean back) { View from = glassMenu.from; glassMenu.open = false; if (!back) glassMenu.from = null; else { posted.add(() -> { if (from.parent != null) from.requestFocus(); }); posted.add(() -> { if (!glassMenu.open) glassMenu.from = null; }); } menuChanged(); }
    String aoSig = ""; static String addonShelfSig(List<Addons.HomeList> l, Map<String, List<Nuvio.Item>> i) { StringBuilder b = new StringBuilder(); for (Addons.HomeList h : l) for (Nuvio.Item it : i.get(h.key)) b.append(it.title).append(','); return b.toString(); }
    TextView wlTitle = new TextView(), wlExtra = new TextView(), heroLine = new TextView();
    String wlSide = "wl", mixSide = "wl", fyKeys, hero = ""; boolean ownShelves, allShelves, cinemaDock = true, shelvesOpen = true, wlHas, coHas, started = true, destroyed; int inputVersion, fills;
    List<Folders.Shelf> collections = new ArrayList<>(); List<Nuvio.Item> fyItems = new ArrayList<>(), fyPending; List<Addons.HomeList> aoLists = new ArrayList<>(), aoListsPending; Map<String, List<Nuvio.Item>> aoItems = new HashMap<>(), aoItemsPending;
    Object heroKey, pendingHeroKey, displayedHeroKey; HeroState lastHero;
    static final String AT_START = "s";
    View getCurrentFocus() { return focused; } boolean isDestroyed() { return destroyed; } int tileW() { return 100; }
    HeldFocus holdFocus(LinearLayout r) { return new HeldFocus(); } void releaseFocus(HeldFocus h) { if (h != null && focused == null) dock.requestFocus(); }
    void shelvesChanged() {} void syncClassicStack() {} void refreshDockCaption() { fills++; } void focusSoon(View v) { v.requestFocus(); }
    View firstShelfItem() { return wlRow.kids.isEmpty() ? null : wlRow.getChildAt(leads()); } int leads() { return wlRow.kids.size() > 1 && "wl:switch".equals(wlRow.getChildAt(0).tag) ? 1 : 0; }
    void setAddonShelf(List<Addons.HomeList> l, Map<String, List<Nuvio.Item>> i) { aoLists = l; aoItems = i; aoListsPending = null; aoItemsPending = null; }
    static String keysOf(List<Nuvio.Item> l) { return ""; } static String fyLabel(String c) { return c; } static String fyReasonPhrase(String c) { return c; } void showFyReason(String w) {} static String aoItemKey(Nuvio.Item i) { return i.title; } Nuvio.Item findInContinue(Nuvio.Item i) { return null; }
    void showForYouMenu(Nuvio.Item i) {} void showAddonItemMenu(Nuvio.Item i) {} void showWatchlistMenu(Nuvio.Item i) {} static boolean seeAllOn(Addons.HomeList h) { return false; } FrameLayout makeSeeAll(Addons.HomeList h, Nuvio.Item first) { return null; } boolean sharedRow() { return cinemaDock && !allShelves; } static List<String> collectionShelves(int n) { return new ArrayList<>(); } FrameLayout makeFolderTile(Folders.Shelf s, Folders.Folder f) { return null; }
    FrameLayout card() { FrameLayout f = new FrameLayout(this); f.setOnFocusChangeListener((v, has) -> { if (!has) applyFyPendingOnLeave(); }); return f; }
    FrameLayout makeTitleCard(Nuvio.Item it, String cap, float p, Runnable hold, Runnable leave) { films++; return card(); } int films;
    FrameLayout makeShelfSwitch(String to) { FrameLayout f = card(); f.tag = "wl:switch"; f.says = "to " + to; f.click = () -> { saveSide(to); wlSide = to; takeWaitingLists(); fillWatchlist(); }; return f; }
    void addToRow(LinearLayout r, View v) { r.add(v); }
    PictureTile pictureTile(String tag, String title, String picture, Runnable hero, Runnable ok) { PictureTile t = new PictureTile(this); t.cover = new ImageView(); t.name = new TextView(); t.name.text = title; t.tag = tag; t.click = ok; if (picture != null) loadArt(t.cover, picture, 100);
        t.setOnFocusChangeListener((v, has) -> { if (has) hero.run(); else applyFyPendingOnLeave(); }); return t; }
    void loadArt(ImageView v, String u, int w) { v.shows = u; }
    void setHero(Object key, String label, String title, String logo, String line, float p, String rest, String art) { if (key.equals(heroKey)) return; heroKey = displayedHeroKey = key; hero = title; heroes++; heroLine.text = line; check(art == null && p == 0, "no wide picture, no progress"); } int heroes;

    // ------------------------------------------------------------------ the walks
    static int checks;
    static void check(boolean ok, String what) { checks++; if (!ok) throw new AssertionError(what); }
    static void same(Object want, Object got, String what) { check(Objects.equals(want, got), what + ": " + got + ", not " + want); }
    static void rest() { while (!io.isEmpty() || !posted.isEmpty()) { if (!io.isEmpty()) io.remove(0).run(); else posted.remove(0).run(); } }
    static final String V_PKG = com.vesper.home.U.VESPERTV;
    static Map<String, String> row(String... kv) { Map<String, String> m = new HashMap<>(); for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]); return m; }
    static Map<String, String> card(String id, String title, String line, String pic, String state, String start) {
        return row("channel_id", "7", "package_name", V_PKG, "internal_provider_id", "today:" + id, "title", title, "short_description", line, "poster_art_uri", "content://com.nox.nox_iptv.launcherart/" + pic + ".png", "live", "live".equals(state) ? "1" : "0",
            "intent_uri", "intent://game?league=nhl&start=" + start + "&state=" + state + "&k=today:" + id + "#Intent;package=" + V_PKG + ";end");
    }
    static ContentResolver tv = ContentResolver.TV;
    static void tv(Map<String, String>... cards) {
        tv.fail = ""; tv.channels = new ArrayList<>(Arrays.asList(row("_id", "3", "package_name", "com.other", "internal_provider_id", "today"), row("_id", "6", "package_name", V_PKG, "internal_provider_id", "live"), row("_id", "7", "package_name", V_PKG, "internal_provider_id", "today")));
        tv.cards = new ArrayList<>(Arrays.asList(row("channel_id", "3", "package_name", "com.other", "internal_provider_id", "x", "title", "Not a game"), row("channel_id", "6", "package_name", V_PKG, "internal_provider_id", "live:1", "title", "The live row's")));
        tv.cards.addAll(Arrays.asList(cards));
    }
    String shown() { StringBuilder b = new StringBuilder(); for (View v : wlRow.kids) b.append(b.length() > 0 ? " " : "").append(v.tag); return b.toString(); }
    void read() { loadGames(); rest(); }
    static HomeActivity home(boolean on) { focused = null; posted.clear(); io.clear(); Img.coming.clear(); HomeActivity h = new HomeActivity(); h.prefs.m.put(U.P_GAMES, on); h.dock.requestFocus(); return h; }
    static List<String> ids(List<Games.Game> l) { List<String> o = new ArrayList<>(); for (Games.Game g : l) o.add(g.id.substring(6)); return o; }

    @SuppressWarnings("unchecked")
    public static void main(String[] a) {
        Context c = new Context();
        // the row and its cards
        tv(card("a", "Canadiens at Blue Jackets", "19:00 · NHL · TSN 2", "a1", "pre", "2026-12-26T18:00:00.000Z"), card("b", "Lakers at Suns", "LAL 80 – 78 PHX", "b1", "live", "2026-12-26T16:00:00.000Z"),
            card("c", "PDC World Championship", "Darts", "c1", "pre", "2026-12-26"), card("d", "Ajax - PSV", "2 – 1", "d1", "final", "2026-12-26T11:00:00.000Z"), card("f", "No start known", "", "f1", "pre", ""), card("e", "Leafs at Bruins", "17:00", "e1", "pre", "2026-12-26T16:30:00.000Z"));
        same(Arrays.asList("b", "e", "a", "c", "f", "d"), ids(Games.load(c, true)), "on now, then by start with a day without a time after that day's others and no start at all last, then what's over"); check(Games.here, "VesperTV shares the row"); same(0, android.database.Cursor.open, "nothing left open");
        Games.Game g = Games.load(c, true).get(0); same("Lakers at Suns", g.title, "the names"); same("LAL 80 – 78 PHX", g.line, "VesperTV's own line"); same("content://com.nox.nox_iptv.launcherart/b1.png", g.art, "its picture");
        tv.asked = 0; same(0, Games.load(c, false).size(), "switched off: none"); check(Games.here && tv.asked == 1, "only whether the row is there is asked, so Settings can offer it");
        tv.fail = "no"; check(Games.load(c, true) == null && Games.here, "no access: not known, so nothing changes"); check(Games.load(c, false).isEmpty(), "not wanted: none, also without access"); tv.fail = "null"; check(Games.load(c, true) == null, "nor without an answer"); check(Games.load(c, false).isEmpty(), "not wanted: none then too"); tv.fail = "";
        tv.channels.remove(2); same(0, Games.load(c, true).size(), "only the live row, or another app's 'today': none"); check(!Games.here, "and no switch");
        com.vesper.home.U.vesperTv = false; Games.here = true; tv(); tv.asked = 0; same(0, Games.load(c, true).size(), "no VesperTV: none"); check(!Games.here && tv.asked == 0, "and nothing is asked"); com.vesper.home.U.vesperTv = true;
        tv(card("a", "One", "", "p", "pre", ""), card("a", "One again", "", "p", "pre", ""), card("b", " ", "", "p", "pre", "")); same(Arrays.asList("a"), ids(Games.load(c, true)), "a number counts once, and a card needs a name");
        Map<String, String> odd = card("z", "Odd", null, "p", "pre", ""); odd.put("internal_provider_id", null); odd.put("poster_art_uri", "file:///data/x"); Map<String, String> bad = card("y", "Bad link", "x", "p", "pre", ""); bad.put("intent_uri", "nonsense"); bad.put("poster_art_uri", "content://com.vesper.home.apk/x");
        Map<String, String> none = row("channel_id", "7", "package_name", V_PKG, "title", "No number"); tv(odd, bad, none); List<Games.Game> l = Games.load(c, true); same(Arrays.asList("z", "y"), ids(l), "its number from the link; without one it's left out"); check(l.get(0).art == null && l.get(1).art == null && l.get(0).line.isEmpty(), "only VesperTV's own pictures, or the web's");
        List<Map<String, String>> lots = new ArrayList<>(); for (int i = 0; i < 40; i++) lots.add(card("n" + i, "Game " + i, "", "p", "pre", "2026-12-26T" + (10 + i % 10) + ":00")); tv(lots.toArray(new Map[0])); same(20, Games.load(c, true).size(), "twenty at most");
        check(Games.game("today:1", "T", String.join("", Collections.nCopies(999, "x")), null, null, null, false, null).line.length() == 300, "a very long line is cut");

        // OK: the card's own link, only inside VesperTV
        Apps.started.clear(); check(Games.open(c, g) && Apps.started.get(0).pkg.equals(V_PKG) && V_PKG.equals(Apps.noted), "it starts in VesperTV");
        for (String[] t : new String[][] {{"intent://x#Intent;component=com.vesper.home/.Secret;end", "no"}, {"intent://x#Intent;component=com.other/.A;end", "no"}, {"intent://x#Intent;package=com.other;end", "vt"}, {"intent://x#Intent;SEL;end", "vt"}, {"intent://x#Intent;component=" + V_PKG + "/.Main;launchFlags=0xC3;end", "vt"}, {"intent://x#Intent;action=android.settings.SETTINGS;package=" + V_PKG + ";end", "no"}, {"intent://x#Intent;action=android.intent.action.VIEW;end", "vt"}, {"https://x", "no"}, {"", "no"}, {null, "no"}}) {
            Apps.started.clear(); boolean ok = Games.open(c, new Games.Game("1", "t", "", null, t[0], 0, "")); same("vt".equals(t[1]), ok, "link " + t[0]); check(ok ? Apps.started.get(0).pkg.equals(V_PKG) && (Apps.started.get(0).flags & 0xC3) == 0 : Apps.started.isEmpty(), "never another app, never Vesper itself, and nothing lent with it: " + t[0]);
        }
        check(!Games.open(c, null), "a game that's gone");

        // on the shelf: one more side
        tv(card("a", "A", "19:00", "a1", "pre", "2026-12-26T18"), card("b", "B", "1 – 0", "b1", "live", "2026-12-26T16"));
        HomeActivity h = home(false); Watchlist.l = new ArrayList<>(Arrays.asList(new Nuvio.Item("w1"), new Nuvio.Item("w2"))); h.fillWatchlist(); String before = h.shown(); int fills = h.fills; h.read(); same(before, h.shown(), "off: the shelf as it was"); same(fills, h.fills, "and not made again"); same("wl:w1 wl:w2", before, "no switch for one list");
        h.prefs.m.put(U.P_GAMES, true); h.read(); same("wl:switch wl:w1 wl:w2", h.shown(), "on: the switch comes"); same("to games", h.wlRow.getChildAt(0).says, "to the games"); int films = h.films;
        h.wlRow.getChildAt(0).requestFocus(); h.wlRow.getChildAt(0).click.run(); same("wl:switch gm:today:b gm:today:a", h.shown(), "OK: the games"); same("Today's games", h.wlTitle.text, "the heading"); same("from VesperTV", h.wlExtra.text, "whose"); same("games", h.savedSide(), "kept for next time"); same(films, h.films, "no card of a film among them"); same("to wl", h.wlRow.getChildAt(0).says, "and round again");
        View b = h.wlRow.getChildAt(1); b.requestFocus(); same("B", h.hero, "its names at the top"); same("1 – 0", h.heroLine.text, "and the score"); same("B, 1 – 0", b.says, "read out too"); rest();

        for (String[] u : new String[][] {{"content://android.media.tv/channel", "yes"}, {"content://android.media.tv/channel/12", "yes"}, {"content://android.media.tv/preview_program/3", "no"}, {"content://android.media.tv/watch_next_program", "no"}}) same(u[1], HomeActivity.ofChannels(new Uri(u[0])) ? "yes" : "no", "the TV's channels: " + u[0]); check(!HomeActivity.ofChannels(null), "no address: as before");
        // a new score, every few minutes
        fills = h.fills; int heroes = h.heroes; tv(card("a", "A", "19:00", "a1", "pre", "2026-12-26T18"), card("b", "B", "2 – 0", "b2", "live", "2026-12-26T16")); h.read();
        same(fills, h.fills, "the row isn't made again"); check(h.wlRow.getChildAt(1) == b && focused == b, "the same card, still on it"); same("2 – 0", h.heroLine.text, "the new score at the top"); same(heroes, h.heroes, "without gliding in again"); same("B, 2 – 0", b.says, "read out"); same("2 – 0", h.lastHero.line, "also when Home is drawn again");
        tv(card("a", "A", "19:00", "a1", "pre", "2026-12-26T18"), card("b", "B", "", "b2", "live", "2026-12-26T16")); h.read(); same(++heroes, h.heroes, "no line any more: the title comes again, without its place"); same("", h.heroLine.text, "empty"); tv(card("a", "A", "19:00", "a1", "pre", "2026-12-26T18"), card("b", "B", "2 – 0", "b2", "live", "2026-12-26T16")); h.read(); same(++heroes, h.heroes, "the first score: its line needs its place back"); same("2 – 0", h.heroLine.text, "there it is"); rest();
        ImageView pic = ((PictureTile) b).cover; same("content://com.nox.nox_iptv.launcherart/b1.png", pic.shows, "the old picture stays until the new one is there"); same("[content://com.nox.nox_iptv.launcherart/b2.png]", h.coming(), "only that one is asked for"); Img.coming.values().iterator().next().done("bitmap"); same("content://com.nox.nox_iptv.launcherart/b2.png", pic.shows, "then the new one");
        fills = h.fills; Img.coming.clear(); h.read(); same(fills, h.fills, "nothing new: nothing happens"); tv(card("a", "A", "19:00", "a1", "pre", "2026-12-26T18"), card("b", "B", "2 – 0, half-time", "b2", "live", "2026-12-26T16")); h.read(); same("B, 2 – 0, half-time", b.says, "a new line, the same picture"); same(0, Img.coming.size(), "no picture asked again");
        Img.coming.clear(); tv(card("a", "A", "19:00", "a1", "pre", "2026-12-26T18"), card("b", "B", "3 – 0", "b3", "live", "2026-12-26T16")); h.read(); Img.Cb late = Img.coming.get("content://com.nox.nox_iptv.launcherart/b3.png"); tv(card("a", "A", "19:00", "a1", "pre", "2026-12-26T18"), card("b", "B", "4 – 0", "b4", "live", "2026-12-26T16")); h.read(); Img.coming.get("content://com.nox.nox_iptv.launcherart/b4.png").done("x"); late.done("x"); same("content://com.nox.nox_iptv.launcherart/b4.png", pic.shows, "an older score never comes over a newer one");
        Img.coming.clear(); tv(card("a", "A", "19:00", "a1", "pre", "2026-12-26T18"), card("b", "B", "5 – 0", "b5", "live", "2026-12-26T16")); h.read(); Img.coming.values().iterator().next().done(null); same("content://com.nox.nox_iptv.launcherart/b4.png", pic.shows, "a picture that won't come: the old one stays");

        // others come and go while you're in the row
        tv(card("a", "A", "0 – 0", "a2", "live", "2026-12-26T15"), card("n", "New", "21:00", "n1", "pre", "2026-12-26T20")); fills = h.fills; h.read(); same("wl:switch gm:today:b gm:today:a", h.shown(), "the cards stay as they are"); same("A, 0 – 0", h.wlRow.getChildAt(2).says, "with their new score"); same(fills, h.fills, "nothing made again"); check(focused == b, "you stay");
        h.wlRow.getChildAt(2).requestFocus(); rest(); same("wl:switch gm:today:b gm:today:a", h.shown(), "also on the next card"); h.dock.requestFocus(); rest(); same("wl:switch gm:today:a gm:today:n", h.shown(), "once you leave: the games as they are now"); check(focused == h.dock, "and you're where you went");
        h.wlRow.getChildAt(2).requestFocus(); rest(); tv(); h.read(); same("wl:w1 wl:w2", h.shown(), "none any more: back to the Watchlist, at once"); check(focused != null && focused.parent == h.wlRow, "the highlight on a card there"); same("games", h.savedSide(), "your choice is kept");
        h.dock.requestFocus(); rest(); tv(card("t", "Tomorrow", "20:00", "t1", "pre", "")); h.read(); same("wl:switch gm:today:t", h.shown(), "games again: your side comes back");
        h.wlRow.getChildAt(1).requestFocus(); h.read(); tv.fail = "no"; h.read(); same("wl:switch gm:today:t", h.shown(), "the TV can't say: they stay"); tv.fail = "";
        tv.fail = "no"; h.read(); String still = h.shown(); check(still.contains("gm:"), "the TV can't say just now: they stay"); h.prefs.m.put(U.P_GAMES, false); h.read(); same("wl:w1 wl:w2", h.shown(), "switched off: gone, also then (Codex's second review of 1.9.3)"); tv.fail = ""; h.prefs.m.put(U.P_GAMES, true); h.read();
        h.prefs.m.put(U.P_GAMES, false); h.read(); same("wl:w1 wl:w2", h.shown(), "switched off: gone");
        // another list up: new games don't touch it
        h = home(true); Watchlist.l = new ArrayList<>(Arrays.asList(new Nuvio.Item("w1"))); tv(card("a", "A", "", "a1", "pre", "")); h.read(); same("wl:switch wl:w1", h.shown(), "the Watchlist, and the switch"); fills = h.fills; tv(card("b", "B", "", "b1", "pre", "")); h.read(); same(fills, h.fills, "other games behind the switch: this list isn't made again"); h.wlRow.getChildAt(0).requestFocus(); h.wlRow.getChildAt(0).click.run(); same("wl:switch gm:today:b", h.shown(), "the newest ones once you go there");
        h.wlRow.getChildAt(0).requestFocus(); h.wlRow.getChildAt(0).click.run(); h.wlRow.getChildAt(1).requestFocus(); rest(); tv(card("b", "B", "", "b1", "pre", ""), card("c", "C", "", "c1", "live", "")); fills = h.fills; h.read(); same(fills, h.fills, "while you're in the Watchlist too"); h.wlRow.getChildAt(0).click.run(); same("wl:switch gm:today:c gm:today:b", h.shown(), "what waited is there when you switch");
        // OK held on a card (1.10): the menu over the row is still the row, so nothing is made again behind it and the highlight comes back to that card
        for (String side : new String[] {"games", "fy", "ao:1"}) for (String when : new String[] {"waiting", "arriving", "just closing"}) for (String how : new String[] {"back", "gone"}) {
            final String at = side + ", " + when + ", " + how + ": ";
            h = home(true); Watchlist.l = new ArrayList<>(Arrays.asList(new Nuvio.Item("w1"))); tv(card("a", "A", "", "a1", "pre", ""), card("b", "B", "", "b1", "pre", "")); h.fyItems.addAll(Arrays.asList(new Nuvio.Item("f1"), new Nuvio.Item("f2"))); h.aoLists.add(new Addons.HomeList("1")); h.aoItems.put("1", Arrays.asList(new Nuvio.Item("i1"), new Nuvio.Item("i2")));
            h.wlSide = side; h.saveSide(side); h.read(); h.fillWatchlist(); String was = h.shown(); check(was.split(" ").length == 3, at + was); View held = h.wlRow.getChildAt(2); held.requestFocus(); rest();
            if (!when.equals("waiting")) h.menuUp(); if (when.equals("just closing")) rest(); // then the answer is in the queue already when Back closes the menu
            if (side.equals("games")) { tv(card("n", "New", "", "n1", "pre", ""), card("a", "A", "", "a1", "pre", "")); h.loadGames(); io.remove(0).run(); }
            else if (side.equals("fy")) { h.fyPending = new ArrayList<>(Arrays.asList(new Nuvio.Item("n1"), new Nuvio.Item("f1"))); if (!when.equals("waiting")) h.applyFyPendingOnLeave(); }
            else { Map<String, List<Nuvio.Item>> now = new HashMap<>(); now.put("1", Arrays.asList(new Nuvio.Item("n1"), new Nuvio.Item("i1"))); final HomeActivity on = h; posted.add(() -> on.showAddonShelf(new ArrayList<>(on.aoLists), now)); }
            if (when.equals("waiting")) { rest(); h.menuUp(); }
            if (!when.equals("just closing")) { rest(); same(was, h.shown(), at + "the row behind the menu stays as it is"); check(held.parent == h.wlRow, at + "with the card you held"); }
            h.topBarBtns.add(h.dock); h.menuGone(how.equals("back")); if (how.equals("gone")) h.dock.requestFocus(); rest();
            if (how.equals("back")) { same(was, h.shown(), at + "nor once it's closed"); check(focused == held, at + "the highlight is back on that card"); h.dock.requestFocus(); rest(); }
            check(!was.equals(h.shown()) && h.shown().contains(side.equals("games") ? "gm:today:n" : ":n1"), at + "the new list is there once you've left: " + h.shown()); check(focused == h.dock, at + "and you're where you went");
        }
        // Back, then Home, just as new games arrive: they wait for the card's highlight, that card is out of sight by then, and so they come in after all (Codex's second look at beta 12)
        h = home(true); tv(card("a", "A", "", "a1", "pre", "")); h.wlSide = "games"; h.saveSide("games"); h.read(); h.wlRow.getChildAt(1).requestFocus(); rest(); h.menuUp(); rest(); tv(card("n", "New", "", "n1", "pre", "")); h.loadGames(); io.remove(0).run(); h.topBarBtns.add(h.dock); h.wlRow.getChildAt(1).gone = true; h.menuGone(true); h.dock.requestFocus(); rest();
        same("wl:switch gm:today:n", h.shown(), "Back and Home as they arrive: the new games are there"); check(focused == h.dock && h.gamesPending == null, "and nothing is left waiting");
        // a menu of something else, the dock here: new games come in behind it, and it goes on
        h = home(true); tv(card("a", "A", "", "a1", "pre", "")); h.wlSide = "games"; h.saveSide("games"); h.read(); h.dock.requestFocus(); h.menuUp(); tv(card("n", "New", "", "n1", "pre", "")); h.read(); check(h.shown().contains("gm:today:n") && !h.shown().contains("gm:today:a"), "a menu of something else: the row follows at once: " + h.shown()); check(focused == h.glassMenu.line, "and the menu keeps the highlight");
        // the only list there is; and for the first time while you're in the row
        h = home(true); Watchlist.l = new ArrayList<>(); tv(card("a", "A", "", "a1", "pre", "")); h.read(); same("gm:today:a", h.shown(), "no other list: the games alone, without a switch"); h.wlRow.getChildAt(0).requestFocus(); rest(); tv(); h.read(); same("", h.shown(), "and gone again"); check(focused == h.dock && !h.wlHas, "the shelf goes, the highlight has somewhere to go");
        h = home(true); Watchlist.l = new ArrayList<>(Arrays.asList(new Nuvio.Item("w1"))); h.fillWatchlist(); h.wlRow.getChildAt(0).requestFocus(); tv(card("a", "A", "", "a1", "pre", "")); fills = h.fills; h.read(); same("wl:w1", h.shown(), "you're in the row: no switch jumps in front of you"); h.dock.requestFocus(); rest(); same("wl:switch wl:w1", h.shown(), "once you leave");
        // each list on its own shelf; the add-on lists keep their three places
        h = home(true); h.ownShelves = true; for (String k : new String[] {"1", "2", "3"}) { h.aoLists.add(new Addons.HomeList(k)); h.aoItems.put(k, Arrays.asList(new Nuvio.Item("i" + k))); } h.read(); same("[wl, ao:1, ao:2, ao:3, games]", h.stage.l.toString(), "a shelf of its own, after the others"); h.stage.at = "games"; h.takeWaitingLists(); h.fillWatchlist(); same("gm:today:a", h.shown(), "only the games on it");
        h.wlRow.getChildAt(0).requestFocus(); rest(); Apps.started.clear(); h.wlRow.getChildAt(0).click.run(); check(Apps.started.size() == 1, "OK opens it"); Apps.refuse = true; h.wlRow.getChildAt(0).click.run(); same("Couldn't open VesperTV", Say.last, "or says it can't"); Apps.refuse = false;
        // answers out of order, and Home gone
        h = home(true); Watchlist.l = new ArrayList<>(); tv(card("old", "Old", "", "o", "pre", "")); h.loadGames(); Runnable first = io.remove(0); h.loadGames(); Runnable second = io.remove(0); first.run(); tv(card("new", "New", "", "n", "pre", "")); second.run(); Collections.reverse(posted); rest(); same("gm:today:new", h.shown(), "the newest answer counts"); h.destroyed = true; tv(card("x", "X", "", "n", "pre", "")); h.read(); same("gm:today:new", h.shown(), "Home is gone: nothing");
        System.out.println("PASS Today's games: " + checks + " checks");
    }
    String coming() { return Img.coming.keySet().toString(); }
}
'''
U = '''package com.vesper.home;
class U { static final String VESPERTV = "com.nox.nox_iptv", P_WL_FY = "wl_fy", P_GAMES = "games_today"; static boolean vesperTv = true; static boolean isInstalled(Object pm, String p) { return vesperTv && VESPERTV.equals(p); } }'''
rows = (src / "Nuvio.java").read_text(encoding="utf-8")
NUVIO = "package com.vesper.home;\nclass Nuvio {\n" + rows[rows.index("    private static final String[] BOTH = {"):rows.index("    /**\n     * When you last watched it;")] + "}"
apps = (src / "Apps.java").read_text(encoding="utf-8")
own = apps[apps.index("    static boolean ownPage(String action) {"):]
own = own[:own.index("\n    }\n") + 6] + "\n" + next(l for l in apps.split("\n") if l.startswith("    private static final String ADD_ACCESSORY = "))
code = HOME.replace("//OWN", own).replace("//PARTS", parts).replace("SharedPreferences.Editor ed", "Edit ed").replace("View.OnFocusChangeListener", "Focus")

java = os.environ.get("JAVA_HOME")
tool = lambda n: str(Path(java) / "bin" / n) if java else shutil.which(n) or "/opt/homebrew/opt/openjdk@17/bin/" + n
with tempfile.TemporaryDirectory() as d:
    files = {"com/vesper/home/HomeActivity": code, "com/vesper/home/U": U, "com/vesper/home/Games": (src / "Games.java").read_text(encoding="utf-8"), "com/vesper/home/Nuvio": NUVIO}
    for n, t in ANDROID.items():
        files[n] = "package " + n.rsplit("/", 1)[0].replace("/", ".") + ";\n" + t
    for n, t in files.items():
        f = Path(d) / (n + ".java")
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_text(t, encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-Xlint:none", "-encoding", "UTF-8", "-d", d] + [str(Path(d) / (n + ".java")) for n in files], check=True)
    sys.exit(subprocess.run([tool("java"), "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-cp", d, "com.vesper.home.HomeActivity"]).returncode)
