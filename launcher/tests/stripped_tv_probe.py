"""A TV with parts missing, and a player that's gone or goes by another name: runs that with the app's own code (1.9.4).

Two presses of Home where the TV's own recent apps screen exists but never comes; Continue watching where the Nuvio app you chose
is no longer there, was renamed, or is one of two, and which of two Auto takes (1.10.1). The code is cut out of HomeButtonService, U and Nuvio as it is; Android's
clock, its package list and the TV's own lists are small stand-ins.
What it can't tell: what a real TV's recent apps screen does, and what a real Nuvio app shares.
"""
from pathlib import Path
import os
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"
read = lambda n: (src / n).read_text(encoding="utf-8")


def block(text, start):
    """A whole member, from its first line to the brace that closes it."""
    i = text.index(start)
    depth, j = 0, text.index("{", i)
    while True:
        depth += {"{": 1, "}": -1}.get(text[j], 0)
        j += 1
        if depth == 0:
            return text[i:j]


def between(text, a, b):
    i = text.index(a)
    return text[i:text.index(b, i)]


service, u, nuvio = read("HomeButtonService.java"), read("U.java"), read("Nuvio.java")
screen = between(service, "    private final BroadcastReceiver screenRx = ", "    /** Shortly after the screen comes on:")
for off in ("if (Intent.ACTION_SCREEN_OFF.equals(a)) {", 'if (!there) {'):
    assert "main.removeCallbacks(recentsNeverCame);" in block(screen, off), "the screen or the TV goes off: nothing waits for the recent apps screen any more"
event = block(service, "    @Override public void onAccessibilityEvent(AccessibilityEvent e) {")
assert 0 < event.index("seeRecents(pkg, cls);") < event.rindex("lastApp = pkg;"), "a screen that comes up is looked at while lastApp is still the one before (not Amazon's home: Vesper goes over that)"
PARTS = {
    "//RECENTS": between(service, "    private static final String SYSTEM_UI = ", "    @Override protected void onServiceConnected() {")
        + block(service, "    private void onHomeKey(KeyEvent e) {") + "\n" + "    static boolean atOnce(" + service.split("    static boolean atOnce(")[1].split("\n")[0],
    "//NAMES": between(u, "    static final String NUVIO_ARC = ", "    private U() {}"),
    "//FORKS": block(u, "    static final class Forks {") + "\n" + between(u, "    static boolean cameWithTv(", "    /** Human-readable name for a Nuvio package")
        + between(u, "    /** The app saved under {@code key}, installed or not;", "    static String playerLabel(")
        + block(u, "    static boolean isInstalled(") + "\n" + block(u, "    static boolean isNuvioPkg("),
    "//LOAD": between(nuvio, "    private static final String[] BOTH = {", "    /**\n     * When you last watched it;") + block(nuvio, "    static final class Result {") + "\n" + block(nuvio, "    static Result load(Context c, final String active, boolean fillFromOthers) {")
        + "\n" + block(nuvio, "    static String standIn(") + "\n" + block(nuvio, "    static Map<String, Integer> counts(") + "\n" + block(nuvio, "    static String told(")
        + "\n" + block(nuvio, "    static boolean mayFill(") + "\n" + block(nuvio, "    private static void dedupe("),
}

PROBE = r"""
import java.util.*;

class Handler {
    static long now;
    final List<Object[]> due = new ArrayList<>();
    void postDelayed(Runnable r, long ms) { due.add(new Object[] {now + ms, r}); }
    void removeCallbacks(Runnable r) { due.removeIf(d -> d[1] == r); }
    void run(long ms) {
        long end = now + ms;
        while (true) {
            Object[] first = null;
            for (Object[] d : due) if ((Long) d[0] <= end && (first == null || (Long) d[0] < (Long) first[0])) first = d;
            if (first == null) break;
            due.remove(first);
            now = (Long) first[0];
            ((Runnable) first[1]).run();
        }
        now = end;
    }
}
class SharedPreferences {
    final Map<String, Object> m = new HashMap<>();
    int getInt(String k, int d) { return m.containsKey(k) ? (Integer) m.get(k) : d; }
    long getLong(String k, long d) { return m.containsKey(k) ? (Long) m.get(k) : d; }
    String getString(String k, String d) { return m.containsKey(k) ? (String) m.get(k) : d; }
    Editor edit() { return new Editor(); }
    class Editor { Editor putInt(String k, int v) { m.put(k, v); return this; } Editor putString(String k, String v) { m.put(k, v); return this; } void apply() {} }
}
class ComponentName { final String cls; ComponentName(String p, String c) { cls = c; } }
class ApplicationInfo { static final int FLAG_SYSTEM = 1; String packageName; int flags; boolean enabled = true; }
class ActivityInfo { String packageName, name; ApplicationInfo applicationInfo; }
class ResolveInfo { ActivityInfo activityInfo; }
class Uri { final String s; Uri(String s) { this.s = s; } static Uri parse(String s) { return new Uri(s); } }
class Intent { static final String ACTION_VIEW = "view", ACTION_SEARCH = "search"; final Uri uri; Intent(String a) { uri = null; } Intent putExtra(String k, String v) { return this; } Intent setClassName(String p, String n) { return this; } Intent(String a, Uri u) { uri = u; } Intent setPackage(String p) { return this; } }
class PackageManager {
    static class NameNotFoundException extends Exception {}
    static final int MATCH_DEFAULT_ONLY = 1;
    static boolean screen = true;                                     // the recent apps screen is in the TV's software
    static final Map<String, String> apps = new LinkedHashMap<>();    // package: the links it takes
    static int scans;
    static String always;                                             // chosen in Android for good
    ResolveInfo resolveActivity(Intent i, int f) {
        if ("broken".equals(always)) throw new RuntimeException("the TV's own fault");
        List<ResolveInfo> l = queryIntentActivities(i, f);
        for (ResolveInfo r : l) if (r.activityInfo.packageName.equals(always)) return r;
        if (l.size() < 2) return l.isEmpty() ? null : l.get(0);       // the only one, chosen or not
        ResolveInfo asks = new ResolveInfo(); asks.activityInfo = new ActivityInfo(); asks.activityInfo.packageName = "android"; return asks;
    }
    Object getActivityInfo(ComponentName c, int f) throws NameNotFoundException { if (!screen) throw new NameNotFoundException(); return c; }
    Object getPackageInfo(String p, int f) throws NameNotFoundException { if (!apps.containsKey(p)) throw new NameNotFoundException(); return p; }
    ApplicationInfo getApplicationInfo(String p, int f) throws NameNotFoundException { getPackageInfo(p, f); return new ApplicationInfo(); }
    List<ApplicationInfo> getInstalledApplications(int f) {
        scans++;
        List<ApplicationInfo> out = new ArrayList<>();
        for (String p : apps.keySet()) { ApplicationInfo a = new ApplicationInfo(); a.packageName = p; out.add(a); }
        return out;
    }
    List<ResolveInfo> queryIntentActivities(Intent i, int f) {
        List<ResolveInfo> out = new ArrayList<>();
        for (Map.Entry<String, String> e : apps.entrySet()) if (Arrays.asList(e.getValue().split(" ")).contains(i.uri.s.substring(0, i.uri.s.indexOf(':')))) {
            ResolveInfo r = new ResolveInfo(); r.activityInfo = new ActivityInfo(); r.activityInfo.packageName = e.getKey(); out.add(r);
        }
        return out;
    }
}
class Context {
    static final int MODE_PRIVATE = 0;
    static final SharedPreferences PREFS = new SharedPreferences();
    PackageManager getPackageManager() { return new PackageManager(); }
    SharedPreferences getSharedPreferences(String n, int mode) { return PREFS; }
    ContentResolver getContentResolver() { return new ContentResolver(); }
}
class Cursor {
    final List<Item> rows; int at = -1; Cursor(List<Item> r) { rows = r; }
    boolean moveToNext() { return ++at < rows.size(); } void close() {}
    String getString(int i) { return rows.get(at).pkg; } long getLong(int i) { return 0; }
}
class ContentResolver {
    static final Map<String, List<Item>> lists = new HashMap<>();
    static boolean gone;                                              // the TV's own provider isn't there
    Cursor query(String uri, String[] cols, Object a, Object b, Object c) { if (cols == null) throw new RuntimeException("no such column: split_id"); return gone ? null : new Cursor(lists.getOrDefault(uri, new ArrayList<>())); }
}
class TvContract {
    static class Channels { static final String CONTENT_URI = "channels", _ID = "id", COLUMN_DISPLAY_NAME = "name"; }
    static class PreviewPrograms { static final String CONTENT_URI = "rows"; }
    static class WatchNextPrograms { static final String CONTENT_URI = "next"; }
}
class TextUtils { static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; } }
class Log { static void w(String a, String b, Throwable t) { throw new RuntimeException(t); } }
class Item {
    String pkg, title, channel, episode; long engaged; Item(String p, String t, long e) { pkg = p; title = t; engaged = e; }
    String art() { return "x"; } String key() { return pkg + title; }
}
class Apps { static Set<String> fillOff(String s) { return new HashSet<>(Arrays.asList(s.split("\n"))); } }
class Events { static class What { static final Object HOME_TWICE = null; } static void note(Object c, Object what) {} }
class Opened {
    static boolean looked(boolean h, boolean a, boolean f) { return !f; } static boolean listHere(Context c) { return true; } static boolean allowed(Context c) { return true; }
    static void noteSharing(Context c, Set<String> now) {} static final Map<String, Long> watched = new HashMap<>();
    static void noteLast(Context c, Map<String, Long> now) { for (String p : now.keySet()) watched.merge(p, now.get(p), Math::max); } static Map<String, Long> last(Context c) { return watched; }
}
class StremioRow { // no Stremio here: its row has a check of its own
    static class Row { List<Item> titles = new ArrayList<>(); boolean shares, again; }
    static Row load(Context c, boolean wanted) { return new Row(); } static List<Item> now(Context c) { return new ArrayList<>(); }
}
class android { static class app { static class SearchManager { static final String QUERY = "query"; } } static class util { static class Log { static void i(String a, String b) {} } } }
class KeyEvent {
    static final int ACTION_DOWN = 0, ACTION_UP = 1; final int a; KeyEvent(int a) { this.a = a; }
    final long at = Handler.now; long getEventTime() { return at; }
    int getAction() { return a; } int getRepeatCount() { return 0; } boolean isCanceled() { return false; }
}
class ViewConfiguration { static int getLongPressTimeout() { return 500; } }
class HomeActivity { static final String EXTRA_RECENT = "recent"; static boolean there; static boolean ready() { return there; } static boolean barelyStarted(Item it) { return false; } }

final class U {
    static final String P_NUVIO_PKG = "nuvio_pkg", P_PLAYER_PKG = "player_pkg", P_FILL_OFF = "fill_off";
    static boolean shield; static boolean isShield() { return shield; }
    static SharedPreferences prefs(Context c) { return Context.PREFS; }
    static boolean isValidPackageName(String p) { return p.indexOf('.') > 0; }
//NAMES
//FORKS
}
final class Nuvio {
    static final String TAG = "t";
    static Item read(Cursor c, boolean next) { return c.rows.get(c.at); }
    static long getLong(Cursor c, String col) { return col.startsWith("last") ? c.rows.get(c.at).engaged : 0; }
//LOAD
}
class HomeButtonService extends Context {
    static final int GLOBAL_ACTION_RECENTS = 3; static final long DOUBLE_PRESS_MS = 300; static final String STATE = "s", TAG = "t";
    static HomeButtonService live; final Handler main = new Handler();
    boolean homeWaitingSecond, homeIsSecond, homeHeld, on = true, says = true; String lastApp = "tv.player"; long homeAt = -1; String homeFrom; static boolean homeUp;
    long comesAfter = -1;                                             // when the TV's own screen comes up; never below 0
    final List<String> did = new ArrayList<>();
    final Runnable pendingHome = () -> { homeWaitingSecond = false; did.add("home"); };
    final Runnable onHomeHeld = () -> { homeHeld = true; did.add("held"); };
    boolean screenOn() { return on; } boolean isActivity(String p, String c) { return !c.startsWith("window"); }
    void openVesper() { did.add("home"); } void openVesper(String what, String from) { did.add(what + " from " + from); }
    boolean performGlobalAction(int what) {
        did.add("tv");
        if (says && comesAfter >= 0) main.postDelayed(() -> { did.add("tv's own"); up("com.android.systemui", "com.android.systemui.recents.tv.RecentsTvActivity"); }, comesAfter);
        return says;
    }
    /** As onAccessibilityEvent does it. */
    void up(String pkg, String cls) { seeRecents(pkg, cls); if (isActivity(pkg, cls)) lastApp = pkg; }
    void press() { onHomeKey(new KeyEvent(0)); main.run(60); onHomeKey(new KeyEvent(1)); }
    void hold(long ms) { onHomeKey(new KeyEvent(0)); main.run(ms); onHomeKey(new KeyEvent(1)); main.run(5000); }
    String twice(long wait) { did.clear(); lastApp = "tv.player"; press(); main.run(100); press(); main.run(wait); return did.toString(); }
//RECENTS
}

public class Probe {
    static int n;
    static void same(Object want, Object got, String what) { n++; if (!Objects.equals(want, got)) throw new AssertionError(what + ": expected " + want + ", got " + got); }
    static final String STD = "com.nuvio.tv", RS = "com.nuvioreshaped.tv", OLD = "com.nuviodebug.com", OWN = "org.example.fork", OTHER = "tv.other";
    static Context c = new Context();

    static HomeButtonService tv(boolean shield, boolean screen, long comesAfter) {
        Context.PREFS.m.clear(); U.shield = shield; PackageManager.screen = screen;
        HomeButtonService s = HomeButtonService.live = new HomeButtonService(); s.comesAfter = comesAfter; return s;
    }
    static void home() {
        String list = "recent from tv.player";
        HomeButtonService s = tv(false, false, -1);
        same("[" + list + "]", s.twice(5000), "no such screen: Vesper's list at once");
        s = tv(false, true, 400);
        same("[tv, tv's own]", s.twice(9000), "it comes: Vesper's list doesn't");
        s.comesAfter = 6000;
        same("[tv, tv's own]", s.twice(9000), "seen before: never both, however slow it is this time");
        s = tv(false, true, -1);
        same("[tv]", s.twice(1900), "not there yet: it gets its time");
        s.main.run(200);
        same("[tv, " + list + "]", s.did.toString(), "it never came: Vesper's list");
        same("[" + list + "]", s.twice(5000), "and from then on at once");
        same(false, HomeButtonService.hasRecents(s), "the gear's menu opens Vesper's list there too");
        s = tv(false, true, 3000);
        same("[tv, " + list + ", tv's own]", s.twice(9000), "slower than that, the first time");
        same("[tv, tv's own]", s.twice(9000), "it's there after all: never again both");
        s = tv(true, true, 9000);
        same("[tv, tv's own]", s.twice(12000), "a Shield: never both, not even the first time");
        s = tv(false, true, -1); s.says = false;
        same("[tv, " + list + "]", s.twice(5000), "the TV says it can't: Vesper's list, at once");
        // meanwhile you do something else
        s = tv(false, true, -1); s.twice(500); s.up("tv.another", "Main"); s.main.run(5000);
        same("[tv]", s.did.toString(), "another app came up: no list over it");
        same(0, Context.PREFS.getInt("recents_here", 0), "and nothing learned from it");
        s = tv(false, true, -1); s.twice(500); s.up("tv.player", "Other"); s.up("com.android.systemui", "window: volume"); s.main.run(5000);
        same("[tv, " + list + "]", s.did.toString(), "the same app's next screen, or the volume: still waiting");
        s = tv(false, true, -1); s.twice(500); s.press(); s.main.run(5000);
        same("[tv, home]", s.did.toString(), "Home pressed since: Home, no list over it");
        s = tv(false, true, -1); s.twice(500); s.on = false; s.main.run(5000);
        same("[tv]", s.did.toString(), "the TV went off: nothing");
        s = tv(false, true, -1); s.did.clear(); HomeButtonService.recents(); s.main.run(5000);
        same("[tv, " + list + "]", s.did.toString(), "the gear's Recent apps, the same way");
        HomeButtonService.live = null; HomeButtonService.recents();
        s = tv(false, true, -1); s.press(); s.main.run(5000);
        same("[home]", s.did.toString(), "one press: Home, as ever");
        // Home opens at the first press where the recent apps are Vesper's own (after 1.10.1)
        HomeActivity.there = true;
        s = tv(false, false, -1); s.did.clear(); s.press();
        same("[home]", s.did.toString(), "at once, without the wait");
        s.main.run(5000);
        same("[home]", s.did.toString(), "and only once");
        same("[home, " + list + "]", s.twice(5000), "a second press right after: the list, over Home, from the app you were in");
        s.did.clear(); s.lastApp = "tv.player"; s.press(); s.lastApp = "com.vesper.home"; s.main.run(100); s.press(); s.main.run(5000);
        same("[home, " + list + "]", s.did.toString(), "also when Home is in front by then");
        s.did.clear(); s.lastApp = "tv.player"; s.press(); s.main.run(400); s.press(); s.main.run(5000);
        same("[home, home]", s.did.toString(), "a slow second press: just Home again");
        s.did.clear(); s.press(); s.main.run(100); s.press(); s.main.run(100); s.press(); s.main.run(5000);
        same("[home, " + list + ", home]", s.did.toString(), "a third one starts over");
        s.did.clear(); s.hold(5000);
        same("[held]", s.did.toString(), "held: All apps, no Home first");
        s = tv(true, true, 400); s.did.clear(); s.press();
        same("[]", s.did.toString(), "a Shield waits: two presses open its own screen, and Vesper mustn't flash by");
        s.main.run(5000);
        same("[home]", s.did.toString(), "then Home");
        s = tv(false, false, -1); HomeButtonService.homeUp = true; s.did.clear(); s.press();
        same("[]", s.did.toString(), "on Home itself: as before"); HomeButtonService.homeUp = false; HomeActivity.there = false; s.main.run(5000);
    }

    static void apps(String chosen, String player, String... here) {
        Context.PREFS.m.clear(); Context.PREFS.m.put("nuvio_pkg", chosen); Context.PREFS.m.put("player_pkg", player);
        PackageManager.apps.clear(); PackageManager.always = null; Opened.watched.clear();
        for (String p : here) PackageManager.apps.put(p, p.contains("stremio") ? "stremio" : p.equals(OTHER) ? "x" : "nuvio stremio");
        U.clearNuvioCache();
    }
    static void players() {
        apps(OLD, OLD, OLD, STD);
        same(OLD, U.nuvioPkg(c), "your choice, while it's here"); same(OLD, U.playerPkg(c), "to open too"); same(OLD, U.chosenPlayer(c), "and Settings says so");
        same(false, U.nuvioByItself(c), "chosen");
        apps(OLD, OLD, RS);
        same(RS, U.nuvioPkg(c), "renamed: the one that's here"); same(RS, U.playerPkg(c), "to open too");
        apps(OLD, OLD, STD, RS);
        same(STD, U.nuvioPkg(c), "two are here: no guess which one it became, the usual order"); same("", U.chosenPlayer(c), "Settings says Auto");
        same(OLD, Context.PREFS.getString("nuvio_pkg", ""), "the setting stays as you left it");
        apps(STD, STD, RS);
        same(RS, U.nuvioPkg(c), "gone: the one that's here"); same(RS, U.playerPkg(c), "to open too"); same("", U.chosenPlayer(c), "Settings says Auto"); same(true, U.nuvioByItself(c), "Vesper picks");
        PackageManager.apps.put(STD, "nuvio"); U.clearNuvioCache();
        same(STD, U.nuvioPkg(c), "back after its update: your choice again"); same(STD, U.playerPkg(c), "to open too");
        apps("com.nuvio.tv.ke", "com.stremio.one", STD);
        same(STD, U.playerPkg(c), "both choices gone"); same("", U.chosenPlayer(c), "Auto");
        apps(STD, "com.stremio.one", STD);
        same(STD, U.playerPkg(c), "the player gone, your Nuvio still here"); same(STD, U.chosenPlayer(c), "and named");
        apps(STD, "com.stremio.one", STD, "com.stremio.one");
        same("com.stremio.one", U.playerPkg(c), "another player than Continue watching's: kept"); same(STD, U.nuvioPkg(c), "both");
        apps("", "", OTHER);
        same("com.nuvio.tv.test", U.nuvioPkg(c), "nothing here, nothing chosen: as it was"); same("com.nuvio.tv.test", U.playerPkg(c), "to open too"); same("", U.chosenPlayer(c), "Auto");
        apps(STD, "com.stremio.one", OTHER);
        same(STD, U.nuvioPkg(c), "nothing here: your choice is the one to install"); same("com.stremio.one", U.playerPkg(c), "to open too"); same("com.stremio.one", U.chosenPlayer(c), "and Settings keeps naming it");
        apps("", "", RS, STD);
        same(STD, U.nuvioPkg(c), "the order between two stays"); same(Arrays.asList(STD, RS), U.installedNuvioPkgs(c), "both known");
        for (String p : new String[] {RS, OLD}) same(true, U.Forks.matches(p) && U.Forks.answers(p, true) && !U.Forks.acceptStremioHandler(p, null), "a Nuvio by its name: " + p);
        for (String p : new String[] {"com.nuviodebug", "com.nuvioreshaped.tv2", "org.nuvio.tv", null}) same(false, U.Forks.matches(p), "not by a name that's nearly it: " + p);
        same("Nuvio RS", U.Forks.fallbackLabel(RS), "its name when it's gone"); same("Nuvio", U.Forks.fallbackLabel(OLD), "the official test builds have this one too");
    }

    /** Opened, or in front, at that time (Apps.noteLaunch, noteFront). */
    static void used(String pkg, long at) { Context.PREFS.m.put("last_" + pkg, at); }
    static void takes(String want, String what) { same(want, U.nuvioPkg(c), what); same(want, U.playerPkg(c), what + ": to open too"); }
    static void auto() {
        final String ARC = "com.nuvio.tv.test", STREMIO = "com.stremio.one";
        apps("", "", ARC, STD, RS, STREMIO);
        takes(ARC, "nothing used yet: the usual order");
        used(STD, 5); int scans = PackageManager.scans;
        takes(STD, "the one you used last"); used(RS, 9); takes(RS, "and now that one"); used(ARC, 7); takes(RS, "not the first because it's Arc");
        same(scans, PackageManager.scans, "without looking for the apps again"); same("", U.chosenPlayer(c), "Settings says Auto"); same(RS, U.autoPlayer(c), "and in its list");
        used(OLD, 99); takes(RS, "one that's gone doesn't count"); used(STREMIO, 100); takes(RS, "nor another player: that has to be chosen");
        PackageManager.always = STD; takes(RS, "asked once"); U.askAlways(); takes(STD, "back on Home: the one Android always opens their links with goes first");
        PackageManager.always = "broken"; U.askAlways(); takes(RS, "Android says nothing: the one used last");
        PackageManager.always = null; PackageManager.apps.put(ARC, "stremio"); PackageManager.apps.put(RS, "stremio"); U.clearNuvioCache();
        takes(RS, "the only one that takes links wasn't chosen for that");
        Context.PREFS.m.put("nuvio_pkg", ARC); takes(ARC, "your own choice in Vesper goes before all that"); same(RS, U.autoPlayer(c), "what Auto would take, for its list");
        Context.PREFS.m.put("nuvio_pkg", ""); Context.PREFS.m.put("player_pkg", STREMIO); same(STREMIO, U.playerPkg(c), "another player chosen: that one opens"); same(RS, U.nuvioPkg(c), "and Continue watching is from the Nuvio used last");
        apps("", "", ARC, STD); used(STD, 5); PackageManager.apps.remove(STD); U.clearNuvioCache(); takes(ARC, "it's gone: the one that's here");
        apps("", "", ARC, STD, RS); Opened.watched.put(RS, 3L); Opened.watched.put(STD, 2L); Opened.watched.put(OLD, 8L);
        takes(RS, "none opened since Vesper is here: the one you watched in last"); used(STD, 1); takes(STD, "until you open one");
        apps("", "", STREMIO); same(STREMIO, U.playerPkg(c), "no Nuvio here: the first player");
        // how Kristof judges it: you watch in the one that isn't Arc, and go Home
        apps("", "", ARC, STD); used(ARC, 1); next(ARC, "a", 1, STD, "s", 2);
        same(ARC + " 1: a", shows(true), "Arc's titles"); used(STD, 3); same(STD + " 1: s", shows(true), "back from the other one: its titles, and not both"); same(STD, U.playerPkg(c), "which open there");
        next(ARC, "a", 1); same(ARC + " 1: a", shows(true), "it has nothing to continue: Arc's stand in"); same(STD + " 0:", shows(false), "but not with Fill in from other apps off (1.10.2)"); same(STD, U.playerPkg(c), "a new title still opens in the one used last");
        ContentResolver.lists.clear();
    }

    static void next(Object... rows) {
        List<Item> l = new ArrayList<>();
        for (int i = 0; i < rows.length; i += 3) l.add(new Item((String) rows[i], (String) rows[i + 1], (Integer) rows[i + 2]));
        ContentResolver.lists.put("next", l);
    }
    static String shows(boolean others) {
        Nuvio.Result r = Nuvio.load(c, U.nuvioPkg(c), others);
        StringBuilder b = new StringBuilder(r.from).append(' ').append(r.nuvioContinue).append(':');
        for (Item it : r.continueWatching) b.append(' ').append(it.title);
        return b.toString();
    }
    static void rows() {
        apps(OLD, OLD, RS);
        next(RS, "a", 1, RS, "b", 5, OTHER, "o", 9);
        same(RS + " 2: b a o", shows(true), "renamed: its rows are back, before the other apps'");
        // a Nuvio with a name of its own, chosen: the other builds are known from the first read
        apps(STD, STD, STD, OWN);
        next(STD, "s", 1, OWN, "copy", 2, OTHER, "o", 3);
        same(STD + " 1: s o", shows(true), "a second Nuvio isn't one of the other apps");
        int scans = PackageManager.scans; shows(true); same(scans, PackageManager.scans, "looked for once");
        next(OWN, "copy", 2);
        same(STD + " 0:", shows(true), "you chose this one: nothing from another");
        // two, and Vesper picks
        apps("", "", STD, RS, OWN);
        next(RS, "a", 1, RS, "b", 5, OWN, "x", 2, OTHER, "o", 9);
        same(RS + " 2: b a o", shows(true), "the first shares nothing: the one that does"); same(RS + " 2: b a", shows(false), "without the other apps");
        apps("", "", STD, RS, OWN); used(STD, 1);
        next(OLD, "old", 3, RS, "b", 5, RS, "a", 4);
        same(RS + " 2: b a", shows(true), "of two more: the one you watched in last, and only that one");
        next(STD, "s", 1, RS, "a", 9);
        same(STD + " 1: s", shows(true), "the one in use shares: only that one, a copy on the same account isn't added");
        next(RS, "a", 9);
        same(RS + " 1: a", shows(true), "you went on in the other one: that one, also when the first did share before");
        ContentResolver.lists.put("rows", Arrays.asList(new Item(RS, "row", 0), new Item(OLD, "old", 0)));
        Nuvio.Result r = Nuvio.load(c, STD, true);
        same("row 1", r.picks.get(0).title + " " + r.picks.size(), "its rows come with it");
        ContentResolver.lists.put("rows", Arrays.asList(new Item(RS, "row", 0), new Item(STD, "tip", 0)));
        r = Nuvio.load(c, STD, true);
        same("tip 1", r.picks.get(0).title + " " + r.picks.size(), "but the first keeps its own");
        ContentResolver.lists.clear();
        same(null, Nuvio.standIn(new ArrayList<>()), "nobody");
        // for a bug report
        apps("", "", STD, RS); Set<String> nuvios = new HashSet<>(U.installedNuvioPkgs(c));
        next(RS, "a secret title", 1, RS, "b", 5, OTHER, "o", 9, "tv.third", "p", 9);
        String told = Nuvio.told(STD, Nuvio.counts(c), nuvios);
        same("allowed, com.nuvio.tv 0, com.nuvioreshaped.tv 2, other apps 2", told, "numbers, the Nuvio apps by name, the others not");
        next(); same("allowed, com.nuvio.tv 0, other apps 0", Nuvio.told(STD, Nuvio.counts(c), nuvios), "nothing shared");
        ContentResolver.gone = true;
        same(null, Nuvio.counts(c), "no list on this TV"); same("allowed, but unreadable", Nuvio.told(STD, null, nuvios), "said");
        same(STD + " 0:", shows(true), "and Home stands without it");
        ContentResolver.gone = false;
    }

    public static void main(String[] a) { home(); players(); auto(); rows(); System.out.println("PASS stripped TV: " + n + " checks"); }
}
"""

for mark, code in PARTS.items():
    assert PROBE.count(mark + "\n") == 1, mark
    PROBE = PROBE.replace(mark + "\n", code + "\n")
java = Path(os.environ["JAVA_HOME"]) / "bin" if os.environ.get("JAVA_HOME") else None
tool = lambda n: str(java / n) if java else n
with tempfile.TemporaryDirectory() as d:
    (Path(d) / "Probe.java").write_text(PROBE, encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", d, str(Path(d) / "Probe.java")], check=True)
    subprocess.run([tool("java"), "-cp", d, "Probe"], check=True)
