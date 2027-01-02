"""Every player Vesper knows (1.10.2): which app it takes for what, where a title opens, and what's left when that app goes.

Streaming.java, Nuvio.java, Apps.java, Opened.java and U.java run as they are, on nuvio_connect_probe's stand-in for the TV, with a
pretend TMDB on this computer. Which links each player takes is written down from its own manifest or from what was seen on a TV
(design/vesper-1.9 and design/vesper-github). What it can't tell: what the player does with the link.
"""
from pathlib import Path

here = Path(__file__).resolve()
nuvio = (here.parent / "nuvio_connect_probe.py").read_text(encoding="utf-8")
checks, at, rest = nuvio.partition("\n\ndef port():")
space = {"__file__": str(here), "__name__": "stand-ins"}
exec(checks, space)
PROBE, at2, main = space["PROBE"].partition("    // ================================================================ the checks\n")
main = main[main.index("    public static void main("):]
CALLS = "titles(); rule(); history(); seasons(); seen(); asking(); passes(); turns(); people(); opening(); yourLists();"
if not at or not at2 or main.count(CALLS) != 1:
    raise SystemExit("FAILED: nuvio_connect_probe isn't as it was")
FAKE = space["FAKE"]


def put(name, a, b):
    if FAKE[name].count(a) != 1:
        raise SystemExit(f"FAILED: {name} isn't as it was: {a}")
    FAKE[name] = FAKE[name].replace(a, b)


put("android/os/Handler.java", "postDelayed(Runnable r, long ms) { return true; }", "postDelayed(Runnable r, long ms) { if (ms == 0) com.vesper.home.Probe.main.add(r); return true; }")
put("android/content/Intent.java", "public Intent(String a, android.net.Uri u) { action = a; }", """public Intent(String a, android.net.Uri u) { action = a; data = u; } public android.net.Uri data; public static final int URI_INTENT_SCHEME = 1;
    public Intent(Intent i) { action = i.action; pkg = i.pkg; data = i.data; on = i.on; } public android.net.Uri getData() { return data; } public void setSelector(Intent i) {} public android.content.ClipData getClipData() { return null; } public String getType() { return null; } public String getScheme() { return data == null ? null : ("" + data).split(":")[0]; }
    public static Intent parseUri(String s, int f) { return new Intent("view", android.net.Uri.parse(s)); } """)
put("android/content/Context.java", "public void startActivity(Intent i) { if (refuses) throw new ActivityNotFoundException();", "public void startActivity(Intent i) { if (refuses || !pm.takes(i)) throw new ActivityNotFoundException();")
FAKE["android/content/pm/ApplicationInfo.java"] = "package android.content.pm;\npublic class ApplicationInfo { public static final int FLAG_SYSTEM = 1; public int flags; public String packageName; public boolean enabled = true; }\n"
FAKE["android/content/pm/ActivityInfo.java"] = "package android.content.pm;\npublic class ActivityInfo { public String name = \"Main\", packageName; public ApplicationInfo applicationInfo; }\n"
FAKE["android/content/pm/PackageManager.java"] = """package android.content.pm;
import java.util.*;
import android.content.*;
public class PackageManager {
    public static final int MATCH_DEFAULT_ONLY = 1;
    public static class NameNotFoundException extends Exception {}
    /** The apps on the TV, each with the links it takes ("nuvio", or "search"). */
    public final Map<String, Set<String>> apps = new LinkedHashMap<>(); public final Map<String, String> version = new HashMap<>(); public final Set<String> withTv = new HashSet<>(), off = new HashSet<>(), deaf = new HashSet<>(); public String always; public final Set<String> has = new HashSet<String>();
    String wants(Intent i) { return "android.intent.action.SEARCH".equals(i.getAction()) ? "search" : i.data == null ? null : ("" + i.data).split(":")[0]; }
    /** Whether something starts: a page by its name is there, a link only where it's taken. */
    public boolean takes(Intent i) { String p = i.getPackage() != null ? i.getPackage() : i.getComponent() != null ? i.getComponent().getPackageName() : null, w = wants(i); return p == null ? !queryIntentActivities(i, 0).isEmpty() : apps.containsKey(p) && !off.contains(p) && !(deaf.contains(p) && w != null) && (i.getComponent() != null || w == null || apps.get(p).contains(w)); }
    ApplicationInfo app(String p) { ApplicationInfo a = new ApplicationInfo(); a.packageName = p; a.flags = withTv.contains(p) ? 1 : 0; a.enabled = !off.contains(p); return a; }
    ResolveInfo of(String p) { ResolveInfo r = new ResolveInfo(); r.activityInfo.packageName = p; r.activityInfo.applicationInfo = app(p); return r; }
    public PackageInfo getPackageInfo(String p, int f) throws NameNotFoundException { if (!apps.containsKey(p)) throw new NameNotFoundException(); PackageInfo i = new PackageInfo(); i.versionName = version.getOrDefault(p, "1.0"); return i; }
    public ApplicationInfo getApplicationInfo(String p, int f) throws NameNotFoundException { if (!apps.containsKey(p)) throw new NameNotFoundException(); return app(p); }
    public CharSequence getApplicationLabel(ApplicationInfo a) { return null; }
    public List<ApplicationInfo> getInstalledApplications(int f) { List<ApplicationInfo> l = new ArrayList<>(); for (String p : apps.keySet()) l.add(app(p)); return l; }
    public boolean hasSystemFeature(String f) { return false; }
    public PermissionInfo getPermissionInfo(String p, int f) { return new PermissionInfo(); }
    public ProviderInfo resolveContentProvider(String a, int f) { return new ProviderInfo(); }
    public ResolveInfo resolveActivity(Intent i, int f) { List<ResolveInfo> l = queryIntentActivities(i, f); for (ResolveInfo r : l) if (l.size() == 1 || r.activityInfo.packageName.equals(always)) return r; return l.isEmpty() ? null : of("android"); }
    public List<ResolveInfo> queryIntentActivities(Intent i, int f) { List<ResolveInfo> l = new ArrayList<>(); for (String p : apps.keySet()) if (!off.contains(p) && (i.getPackage() == null || i.getPackage().equals(p)) && apps.get(p).contains(wants(i))) l.add(of(p)); return l; }
    public Intent getLeanbackLaunchIntentForPackage(String p) { return apps.containsKey(p) && !off.contains(p) ? new Intent("main").setPackage(p) : null; }
    public Intent getLaunchIntentForPackage(String p) { return null; }
}
"""
put("android/net/Uri.java", "public String toString()", "public String getScheme() { return s.split(\":\")[0]; } public String toString()")
FAKE["android/app/SearchManager.java"] = "package android.app;\npublic class SearchManager { public static final String QUERY = \"query\"; }\n"
FAKE["android/content/ClipData.java"] = "package android.content;\npublic class ClipData {}\n"
FAKE["android/widget/Toast.java"] = "package android.widget;\npublic class Toast { public static final int LENGTH_SHORT = 0, LENGTH_LONG = 1; public static Toast makeText(android.content.Context c, CharSequence t, int n) { com.vesper.home.Probe.said.add(\"\" + t); return new Toast(); } public void show() {} }\n"

PLAYERS = r"""    public static final List<String> said = new ArrayList<>();
    static final String BEACON = "com.nuvio.livetv", FORK = "com.notflix.tv", NUVIOFY = "casa.nuviofy.tv", WUPLAY = "app.wuplay.androidtv", STRMR = "com.strmr.tv", TUBI = "com.tubitv";
    /** Each player, and the links it takes. */
    static final Map<String, String> ALL = new LinkedHashMap<>();
    static {
        for (String n : new String[] {U.NUVIO_ARC, U.NUVIO_STD, U.NUVIO_KE, U.NUVIO_ENHANCED, U.NUVIO_APP, U.NUVIO_RS, U.NUVIO_DEBUG, BEACON, FORK}) ALL.put(n, "nuvio stremio");
        ALL.put(U.STREMIO, "stremio"); ALL.put(U.STREMIO_ALT, "stremio"); ALL.put(NUVIOFY, "stremio nuviofy"); ALL.put(U.VESPERTV, "vespertv"); ALL.put(WUPLAY, "wuplay"); ALL.put(STRMR, "strmr"); ALL.put(U.JELLYFIN, "search");
    }
    static boolean isNuvio(String p) { return ALL.get(p).startsWith("nuvio"); }
    /** A TV with these. */
    static void with(String... players) throws Exception {
        home(""); for (String p : players) add(p); U.prefs(c).edit().putString("tmdb_key", "k").apply(); said.clear(); gone();
    }
    static void add(String p) { c.pm.apps.put(p, new HashSet<>(Arrays.asList(ALL.getOrDefault(p, "").split(" ")))); gone(); }
    static void remove(String p) { c.pm.apps.remove(p); gone(); }
    /** An app came or went: Home asks again. */
    static void gone() { U.clearNuvioCache(); }
    /** What one OK starts: "the app link", or "the app" for its own start page; "-" for nothing. */
    static String starts(Callable<Boolean> ok) throws Exception {
        int had = c.opened.size(); boolean yes = ok.call();
        for (int i = 0; yes && i < 3000 && c.opened.size() == had; i++) { while (!main.isEmpty()) { Runnable r = main.remove(0); if (r != null) r.run(); } if (c.opened.size() == had) Thread.sleep(1); } // what TMDB has to say first
        if (c.opened.size() == had) return "-"; if (c.opened.size() > had + 1) return "twice: " + c.opened.subList(had, c.opened.size());
        Intent i = c.opened.get(had); String p = i.getPackage() != null ? i.getPackage() : i.getComponent().getPackageName();
        return p + (i.data != null ? " " + i.data : i.extras.isEmpty() ? "" : " " + i.extras);
    }
    static Nuvio.Item title(String name, String type, String imdb, long tmdb) { Nuvio.Item it = new Nuvio.Item(); it.title = name; it.type = type; it.imdbId = imdb; it.tmdbId = tmdb; return it; }

    /** What TMDB says about the two titles in here. */
    static void links() {
        tmdb.put("movie/1/external_ids", "{\"imdb_id\":\"tt1\"}"); tmdb.put("tv/100/external_ids", "{\"imdb_id\":\"tt100\"}");
        tmdb.put("search/movie", "{\"results\":[{\"id\":1,\"title\":\"Film One\"}]}"); tmdb.put("search/tv", "{\"results\":[{\"id\":100,\"name\":\"Show\"}]}");
    }
    static final String[] TITLES = {"film imdb", "film tmdb", "film both", "series imdb", "series tmdb", "film name", "series name"};
    static Nuvio.Item a(String what) {
        switch (what) {
            case "film imdb": return title("Film One", "movie", "tt1", 0); case "film tmdb": return title("Film One", "movie", null, 1); case "film both": return title("Film One", "movie", "tt1", 1);
            case "series imdb": return title("Show", "series", "tt100", 0); case "series tmdb": return title("Show", "series", null, 100); case "film name": return title("Film One", "movie", null, 0); case "series name": return title("Show", "series", null, 0);
            default: throw new AssertionError(what);
        }
    }
    /** What {@code p} has to get for that title: its own kind of link, to that title, by a number it can use. */
    static String wants(String p, String what) {
        boolean film = what.startsWith("film"); String kind = film ? "movie" : "series", imdb = film ? "tt1" : "tt100"; int tmdb = film ? 1 : 100;
        if (p.equals(U.JELLYFIN)) return p + " {query=" + (film ? "Film One" : "Show") + "}";
        if (p.equals(U.VESPERTV)) return p + " vespertv://title?type=" + kind + "&imdb=" + imdb + "&tmdb=" + tmdb;
        if (!isNuvio(p)) return p + " " + (p.equals(WUPLAY) ? "wuplay://" : p.equals(STRMR) ? "strmr://" : "stremio:///detail/") + kind + "/" + imdb;
        return p + " nuvio://" + (what.endsWith("imdb") || p.equals(U.NUVIO_KE) ? kind + "/" + imdb : "tmdb/" + kind + "/" + tmdb); // Nuvio KE can't look a TMDB number up
    }
    /** The first of these Auto takes: a Nuvio app, else in the order they're found. */
    static String auto(String... here) { if ((BEACON + FORK).contains(here[0]) && (BEACON + FORK).contains(here[1])) return here[0]; // neither is one Vesper knows by name: as the TV lists them
        for (String p : ALL.keySet()) if (Arrays.asList(here).contains(p)) return p; throw new AssertionError("none"); }
    static void choose(String p) { U.choosePlayer(c, p); }

    static void oneByOne() throws Exception {
        for (String p : ALL.keySet()) {
            with(p); eq("[" + p + "]", "" + U.installedPlayerPkgs(c), p + ": found"); eq(p, U.playerPkg(c), "and by itself the one"); eq(isNuvio(p), U.isNuvioPkg(p), "a Nuvio app, or not"); eq("", U.chosenPlayer(c), "on Auto");
            for (String what : TITLES) eq(wants(p, what), starts(() -> Streaming.open(c, a(what))), p + ", " + what);
            choose(p); eq(p, U.chosenPlayer(c), "picked"); for (String what : TITLES) eq(wants(p, what), starts(() -> Streaming.open(c, a(what))), p + " picked, " + what);
            U.prefs(c).edit().remove("tmdb_key").apply(); eq(p.equals(U.VESPERTV) ? p + " vespertv://title?type=movie&imdb=tt1" : wants(p, "film imdb"), starts(() -> Streaming.open(c, a("film imdb"))), "without a TMDB key: with an IMDb number it needs none");
        }
        with(U.VESPERTV, U.STREMIO); choose(U.VESPERTV); eq(U.VESPERTV, U.playerPkg(c), "VesperTV picked"); c.pm.apps.put(U.VESPERTV, new HashSet<>()); gone(); eq(U.STREMIO, U.playerPkg(c), "an older one that takes no titles, from a backup say: the other one plays them"); eq("[" + U.STREMIO + "]", "" + U.installedPlayerPkgs(c), "it isn't offered either"); c.pm.apps.get(U.VESPERTV).add("vespertv"); gone(); eq(U.VESPERTV, U.playerPkg(c), "updated: yours again");
        with(); eq("[]", "" + U.installedPlayerPkgs(c), "no player"); eq("-", starts(() -> Streaming.open(c, a("film imdb"))), "nothing starts"); eq(1, said.size(), "and it says so, once");
    }

    /** Any two next to each other. */
    static void twoByTwo() throws Exception {
        for (String p : ALL.keySet()) for (String q : ALL.keySet()) if (!p.equals(q)) {
            with(p, q, TUBI); String both = p + " next to " + q; eq(new HashSet<>(Arrays.asList(p, q)), new HashSet<>(U.installedPlayerPkgs(c)), both + ": both found, and nothing else");
            eq(auto(p, q), U.playerPkg(c), both + ": Auto"); eq(wants(auto(p, q), "film both"), starts(() -> Streaming.open(c, a("film both"))), "opens there");
            choose(p); eq(p, U.playerPkg(c), both + ": picked"); for (String what : new String[] {"film both", "series imdb"}) eq(wants(p, what), starts(() -> Streaming.open(c, a(what))), both + ": only in the one you picked");
            eq(isNuvio(p) ? p : isNuvio(q) ? q : U.NUVIO_ARC, U.nuvioPkg(c), both + ": whose row is read"); eq(!isNuvio(p), NuvioConnect.aside(c), both + ": a Nuvio app is one of the others, or the one");
            eq(wants(q, "film both"), starts(() -> Streaming.openIn(c, a("film both"), q)), "Open with the other"); eq(p, U.playerPkg(c), "once"); eq(wants(p, "film both"), starts(() -> Streaming.open(c, a("film both"))), "then yours again");
            // a card goes to the app it's from, by its own link; when that fails, to its page there
            for (String from : new String[] {p, q}) {
                Nuvio.Item card = a("film imdb"); card.pkg = from; card.watchNext = true; card.positionMs = 5; card.intentUri = (ALL.get(from).split(" ")[0].equals("search") ? "jelly" : ALL.get(from).split(" ")[0]) + "://its/own"; c.pm.apps.get(from).add("jelly");
                eq(from + " " + card.intentUri, starts(() -> Nuvio.open(c, card)), both + ": a card of " + from); card.intentUri = null;
                eq(wants(from, "film imdb"), starts(() -> Nuvio.open(c, card)), both + ": and without its link, its page there all the same");
                Nuvio.Item byTmdb = a("film tmdb"); byTmdb.pkg = from; byTmdb.watchNext = true; byTmdb.intentUri = card.intentUri; eq(wants(from, "film tmdb"), starts(() -> Nuvio.open(c, byTmdb)), "and with TMDB's number only");
                Nuvio.Item inLink = title("Film One", "movie", null, 0); inLink.matched(1, false); inLink.pkg = from; inLink.watchNext = true; eq(wants(from, "film tmdb"), starts(() -> Nuvio.open(c, inLink)), "also when that was in its own link");
            }
            // the one you picked takes no links: that one's own start page, never another player
            c.pm.deaf.add(p); eq(p, starts(() -> Streaming.open(c, a("film imdb"))), both + ": it won't take the title"); c.pm.deaf.clear();
            // the one you picked goes, and comes back
            remove(p); eq(q, U.playerPkg(c), both + ": the first removed"); eq("", U.chosenPlayer(c), "then Vesper picks"); Thread.sleep(2); eq(wants(q, "film both"), starts(() -> Streaming.open(c, a("film both"))), "the other opens it"); eq(!isNuvio(q), NuvioConnect.aside(c), "and whose row it is goes by that one");
            add(p); eq(p, U.playerPkg(c), both + ": back, as it was while it was updated"); c.pm.off.add(p); gone(); eq(q + " [" + q + "]", U.playerPkg(c) + " " + U.installedPlayerPkgs(c), "switched off in the TV's settings: as if it's gone"); c.pm.off.clear(); gone(); eq(p, U.playerPkg(c), "on again"); choose(""); eq(isNuvio(p) && isNuvio(q) ? q : auto(p, q), U.playerPkg(c), "Auto again: of two Nuvio apps the one you used last");
            remove(p); remove(q); eq("[]", "" + U.installedPlayerPkgs(c), "both gone"); said.clear(); eq("-", starts(() -> Streaming.open(c, a("film both"))), "nothing starts"); eq(1, said.size(), "it says so");
        }
    }

    /** What Home goes by, to read Continue watching again: every change that changes a title or where it opens. */
    static void again3() throws Exception {
        with(BEACON, NUVIOFY); String was = HomeActivity.goesBy(c); choose(NUVIOFY); truth(!was.equals(was = HomeActivity.goesBy(c)), "another player: read again"); remove(NUVIOFY); truth(!was.equals(was = HomeActivity.goesBy(c)), "that one removed, the Nuvio app the same: too"); add(NUVIOFY); truth(!was.equals(was = HomeActivity.goesBy(c)), "and back"); choose(BEACON); truth(!was.equals(HomeActivity.goesBy(c)), "the other way");
    }
"""
main = main.replace(CALLS, "titles(); links(); oneByOne(); twoByTwo(); again3();") \
    .replace("everything asked the way Nuvio's page says", "everything asked the way the pages say") \
    .replace("Nuvio Connect, against a pretend Nuvio and a pretend TMDB", "every player, which app opens what")
kept = "final Map<String, Object> m = new TreeMap<>()"
if PROBE.count(kept) != 1:
    raise SystemExit("FAILED: the stand-in for the saved settings isn't as it was")
PROBE = PROBE.replace(kept, "final Map<String, Object> m = new ConcurrentSkipListMap<>()")  # a title is looked up on a thread of its own here
space["PROBE"] = PROBE + PLAYERS + main
exec("def port():" + rest, space)
