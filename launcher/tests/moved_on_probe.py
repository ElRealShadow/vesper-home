"""You went on to something else: plays that with the app's own code (1.9.2, both reviews of 23 December).

A film is looked up before its player opens, and meanwhile you press Back, Home, open another, or hold OK for a menu
or another player; a film is tapped on the phone while "Open with..." of the one before is up; Settings comes over Search; Home is built again. The code that
decides is cut out of Streaming, Opening, SearchSheet, DetailsSheet, GlassMenu and HomeActivity as it is; the views, the network,
the phone's server and Android's clock are small stand-ins, moved by hand.
What it can't tell: how Android and a real player behave.
"""
from pathlib import Path
import os
import shutil
import subprocess
import sys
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


home, streaming, search, details = read("HomeActivity.java"), read("Streaming.java"), read("SearchSheet.java"), read("DetailsSheet.java")
menu, u = read("GlassMenu.java"), read("U.java")
pause = block(home, "@Override protected void onPause() {")
resume = block(home, "@Override protected void onResume() {")
stop = block(home, "@Override protected void onStop() {")
start = block(home, "@Override protected void onStart() {")


PARTS = {
    "//JELLYFIN": block(u, "    static Intent jellyfinSearch(Context c, String words) {"),
    "//OPENAPP": block(streaming, "    static boolean openApp(Context c, String pkg, String title) {").replace("boolean openApp(", "boolean realApp("),
    "//OPENING": between(streaming, "    /** What's on its way to a player: the last Open only (1.9.2). */", "    /** When a film goes straight to its list of streams (1.9.2). Plain Java. */")
        + between(streaming, "    /** How long finding that id may keep you waiting;", "    /** The start Nuvio's own Continue watching cards give it,"),
    "//PHONE": block(search, "    private void phonePressed() {") + "\n" + block(search, "    private void codeShow() {")
        + "\n" + block(search, "    private boolean codeAway() {") + "\n" + block(search, "    boolean handleBack() {") + "\n" + block(search, "    private void phoneStart() {") + "\n" + block(search, "    private void phoneIdleFromNow() {") + "\n" + block(search, "    void phoneStop() {")
        + "\n" + block(search, "    private void phoneOpen(Nuvio.Item it, String text) {"),
    "//DETAILS": block(details, "    private void openWith(NavNode node) {") + "\n" + block(details, "    boolean handleBack() {") + "\n" + block(details, "    void dismiss() {")
        + "\n" + block(details, "    private void bindNode(NavNode node) {") + "\n" + block(details, "    private void closeFullText() {")
        + "\n    private int chooserAsk;\n" + block(details, "    private void showPlayerChooser(final Nuvio.Item it) {"),
    "//MENU": block(menu, "    void show(String title, String[] options, final Pick pick) {") + "\n" + block(menu, "    void show(String title, String[] options, int initialFocus, final Pick pick) {"),
    "//BUILD": between(home, "        detailsSheet = new DetailsSheet(this, root, true, () -> {", "        glassMenu = new GlassMenu(this, root, this::menuChanged);"),
    "//PAUSE": "        inFront = false;\n" + pause[pause.index("        Streaming.dropOpening();"):pause.rindex("}")],
    "//RESUME": "        resumed = true;\n        inFront = true;\n" + "\n".join(l for l in resume.splitlines() if "searchSheet" in l),
    "//STARTSTOP": "\n".join(l for l in (start + stop).splitlines() if "searchSheet" in l),
    "//NEWINTENT": between(block(home, "@Override protected void onNewIntent(Intent intent) {"), "        Streaming.dropOpening();", "        if (ambient) exitAmbient(true);"),
    "//BACK": "\n".join(l for l in block(home, "@Override public void onBackPressed() {").splitlines()[1:] if "dropOpening" in l or "Sheet" in l and "//" not in l),
}

PROBE = r"""package com.vesper.home;
import java.util.*;

class Runs implements Comparable<Runs> { long at; int nr; Runnable r; public int compareTo(Runs o) { return at != o.at ? Long.compare(at, o.at) : nr - o.nr; } }
class Handler {
    static long now; static int nr;
    final List<Runs> due = new ArrayList<>();
    boolean post(Runnable r) { return postDelayed(r, 0); }
    boolean postDelayed(Runnable r, long ms) { Runs x = new Runs(); x.at = now + ms; x.nr = nr++; x.r = r; due.add(x); return true; }
    void removeCallbacks(Runnable r) { due.removeIf(d -> d.r == r); }
    /** Time passes, and all that was due by then runs, in order. */
    void run(long ms) {
        long end = now + ms;
        while (true) {
            Runs first = null;
            for (Runs d : due) if (d.at <= end && (first == null || d.compareTo(first) < 0)) first = d;
            if (first == null) break;
            due.remove(first);
            now = Math.max(now, first.at);
            first.r.run();
        }
        now = end;
    }
}
class Later { final List<Runnable> waiting = new ArrayList<>(); void execute(Runnable r) { waiting.add(r); } }
class View {
    static final int VISIBLE = 0, GONE = 8;
    int vis = VISIBLE; float alpha = 1f; Runnable end;
    void setVisibility(int v) { vis = v; } int getVisibility() { return vis; }
    void setAlpha(float a) { alpha = a; } void setScaleX(float f) {} void setScaleY(float f) {}
    void bringToFront() {} ViewGroup getParent() { return null; }
    boolean isAttachedToWindow() { return true; }
    /** The highlight leaves one place for another, and the place it left hears it. */
    Runnable left; boolean hasFocus() { return Probe.focus == this; }
    boolean requestFocus() { View was = Probe.focus; Probe.focus = this; if (was != null && was != this && was.left != null) was.left.run(); return true; } boolean post(Runnable r) { return U.MAIN.post(r); }
    View animate() { return this; } View alpha(float a) { return this; } View scaleX(float f) { return this; } View scaleY(float f) { return this; }
    View setInterpolator(Object o) { return this; } View setDuration(long ms) { took = ms; return this; } long took;
    View withEndAction(Runnable r) { end = r; return this; }
    void start() { Runnable r = end; end = null; if (r != null) U.MAIN.postDelayed(r, took); }
    void cancel() { end = null; }
}
class ViewGroup extends View {
    static final int FOCUS_BLOCK_DESCENDANTS = 1, FOCUS_AFTER_DESCENDANTS = 2;
    int getChildCount() { return 0; } View getChildAt(int i) { return null; } void addView(View v, Object lp) {} void removeView(View v) {}
    int getDescendantFocusability() { return 0; } void setDescendantFocusability(int f) {}
}
class FrameLayout extends ViewGroup { static class LayoutParams { LayoutParams(int w, int h) {} } }
class Motion { // as Motion itself does it, without Reduced motion
    static void lists(View v) {}
    static void open(View dark, View card, float from, int fadeMs, int growMs) { dark.animate().alpha(1f).setDuration(fadeMs).start(); }
    static void close(View dark, View card, int ms, Runnable gone) { dark.animate().alpha(0f).setDuration(ms).withEndAction(gone).start(); }
}
class ImageView extends View { Object d; void setImageBitmap(Bitmap b) { d = b; } void setImageDrawable(Object o) { d = o; } Object getDrawable() { return d; } }
class Apps { static class App { String pkg, label, category; } static final String WATCH = "watch"; static List<App> load(Context c) { return new ArrayList<>(); }
    static int launches; static void noteLaunch(Context c, String pkg) { launches++; }
    static boolean start(Context c, Intent i) { Probe.opened.add(i.action + " " + i.extra + " in " + i.pkg + i.cls); return Probe.searchWorks; }
    static boolean launchPackage(Context c, String pkg) { Probe.opened.add("just opens"); if (Probe.works) launches++; return Probe.works; } }
/** Only what a search needs. */
class Intent {
    static final String ACTION_SEARCH = "search"; String action, pkg, cls = "", extra; Intent(String a) { action = a; }
    Intent setPackage(String p) { pkg = p; return this; } Intent putExtra(String k, String v) { extra = k + "=" + v; return this; }
    Intent setClassName(String p, String n) { pkg = p; cls = n; return this; }
}
class ActivityInfo { String name = "/.Startup"; } class ResolveInfo { ActivityInfo activityInfo; ResolveInfo(ActivityInfo a) { activityInfo = a; } }
class Bitmap { final String url; Bitmap(String u) { url = u; } }
class QrCode { static Bitmap toBitmap(String url, int px) { return new Bitmap(url); } }
class V { static int dp(float f) { return (int) f; } }
class Img { static void cancel(Object o) {} static byte[] bytes(Context c, String u) { return null; } }
class Context {
    Context getApplicationContext() { return this; }
    PackageManager getPackageManager() { return new PackageManager(); }
}
class PackageInfo { String versionName = "1.1.1"; }
class PackageManager {
    PackageInfo getPackageInfo(String p, int f) { return new PackageInfo(); }
    List<ResolveInfo> queryIntentActivities(Intent i, int f) {
        if (Probe.takes == null) throw new RuntimeException("the TV gives no answer");
        return !i.action.equals("search") || !i.pkg.equals("org.jellyfin.androidtv") || !Probe.takes ? new ArrayList<>() : Arrays.asList(new ResolveInfo(null), new ResolveInfo(new ActivityInfo()));
    }
}
class TextUtils { static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; } }
class R { static class string { static final int st_opening_in = 0, open_with = 1, phone_needs_network = 2; } }
class Toast { static final int LENGTH_LONG = 1; }
/** Vesper's own message. */
class Say { static void show(Context c, String s, int n) { Probe.told.add(s); } }
class Tr { static String s(int id, Object... a) { return id == R.string.phone_needs_network ? "no network" : ""; } }
class U {
    static final Handler MAIN = new Handler(); static final Later IO = new Later();
    static final int MATCH = -1; static final String VESPERTV = "com.nox.nox_iptv", JELLYFIN = "org.jellyfin.androidtv";
//JELLYFIN
    static String player = "com.nuvio.tv";
    static String playerPkg(Context c) { return player; } static String playerLabel(Context c, String p) { return p; }
    static List<String> installedPlayerPkgs(Context c) { return Arrays.asList("com.nuvio.tv", "com.stremio.one", VESPERTV); }
    static boolean isInstalled(PackageManager m, String p) { return true; }
    static boolean isNuvioPkg(String p) { return p.startsWith("com.nuvio"); } static boolean isStremioPkg(String p) { return p.startsWith("com.stremio"); }
    static class Forks { static String scheme(String p) { return p.startsWith("app.wuplay") ? "wuplay" : null; } }
}
class Profiles { static void claimCwOnOpen(Context c, Nuvio.Item it) {} }
class Events { static class What { static final Object OPENED = null, NOT_OPENED = null; } static void note(Object c, Object what) {} }
class Opened { static void note(Context c, Nuvio.Item it) { Probe.noted.add(it.title); } }
class Addons { static long tmdbOf(String s) { return s != null && s.startsWith("tmdb:") ? Long.parseLong(s.substring(5)) : 0; } static String imdbOf(String s) { return s != null && s.startsWith("tt") ? s.split(":")[0] : null; } }
class NuvioConnect { static class Spot { final String id; String video = "v"; Spot(String i) { id = i; } } }
class Nuvio {
    static class Item {
        String type = "movie", title, imdbId, pkg; long tmdbId; NuvioConnect.Spot account;
        Item(String t, long id, String imdb) { title = t; tmdbId = id; imdbId = imdb; }
        String key() { return "null|" + title + "|null"; } long linkId() { return tmdbId; }
    }
}
/** The phone's server: which are up now, and what an earlier one still had on its way. */
class PhoneSetup {
    static final List<PhoneSetup> up = new ArrayList<>(); static int count; static boolean net = true;
    final PhoneSearch search; int nr;
    PhoneSetup(PhoneSearch s) { search = s; }
    String start() { if (!net) return null; up.add(this); nr = ++count; return "http://tv/" + nr; }
    void stop() { up.remove(this); }
}
class PhoneSearch {
    interface Tv { void typed(String t); List<Nuvio.Item> search(String t); byte[] poster(Nuvio.Item it); void open(Nuvio.Item it, String t); void asked(); boolean hasKey(); }
    final Tv tv; PhoneSearch(Tv t) { tv = t; }
}

class Streaming {
    static class Found { List<Nuvio.Item> titles; } static Found searchMulti(Context c, String t) { return new Found(); }
    static String tmdbKey(Context c) { return "k"; }
    static class LocaleCfg { static boolean missesAnId(String imdb, long id) { return imdb == null || id <= 0; } }
    static class Streams {
        static boolean now(Nuvio.Item it) { return "movie".equals(it.type) && it.imdbId != null; } static boolean afterLookup(Nuvio.Item it) { return "movie".equals(it.type) && it.imdbId == null && it.tmdbId > 0; }
        static boolean takes(String p, String v) { return p.equals("com.nuvio.tv") || p.equals(Probe.KE); }
        static boolean byImdb(String p, String v) { return p.equals(Probe.KE); }
    }
    static boolean isPlayer(Context c, String p) { return true; } static void sayNotOpened(Context c, String p, String t) { Probe.told.add("not opened: " + t); }
    static boolean open(Context c, Nuvio.Item it) { return openIn(c, it, U.playerPkg(c), true); }
    static boolean openIn(Context c, Nuvio.Item it, String p) { return openIn(c, it, p, false); }
    static boolean play(Context c, Nuvio.Item it, String p) { return openIn(c, it, p, true); }
    static void resolveTmdb(Context c, Nuvio.Item it) { if (it.tmdbId <= 0) it.tmdbId = 77; }
    static String resolveImdbId(Context c, Nuvio.Item it) { if (Probe.offline) throw new RuntimeException("no network"); return it.imdbId != null && it.imdbId.startsWith("tt") ? it.imdbId : "tt" + it.tmdbId; }
    static boolean went(String how) { Probe.opened.add(how); return Probe.works; }
    static boolean launchStremio(Context c, String p, String type, String imdb, String t) { return went("stremio " + t); }
    static boolean startStreams(Context c, String t, String p, String imdb) { return went("streams " + t); }
    static boolean startStreams(Context c, String t, String p, NuvioConnect.Spot at) { return went("streams " + t + " at " + at.id); }
    static boolean launchTitle(Context c, Nuvio.Item it, String p, boolean byImdb, String imdb) { return went("page " + it.title + (imdb == null || U.VESPERTV.equals(p) ? "" : " by " + imdb)); }
    static boolean openApp(Context c, String p, String t) { return p.equals(U.JELLYFIN) ? realApp(c, p, t) : went("app " + t); }
//OPENAPP
//OPENING
}
class android { static class app { static class SearchManager { static final String QUERY = "query"; } } static class widget { static class Toast { static final int LENGTH_SHORT = 0; static Toast makeText(Context c, String s, int n) { return new Toast(); } void show() { Probe.said++; } } } }

class SearchSheet {
    interface Callbacks { void onOpenTitle(Nuvio.Item it); void onPhone(); void onDismiss(); void onOpenPerson(long id, String n, String p, String r); List<Apps.App> installedApps(); void onVoiceRequest(); }
    static final long PHONE_IDLE_MS = 10 * 60_000L; static final float PHONE_CODE = 100;
    final Context act; final Callbacks cb; final ImageView phoneCode = new ImageView();
    PhoneSetup phone; volatile int phoneSession; final Runnable phoneIdle = this::phoneStop; boolean open, listening;
    final View voiceBtn = new View(), phoneBtn = new View(), phoneBox = new View(), found = new View(), about = new View();
    SearchSheet(HomeActivity a, FrameLayout root, Callbacks c) { act = a; cb = c; phoneBox.vis = View.GONE; phoneBtn.left = this::codeAway; }
    /** OK on Phone. */
    void press() { phoneBtn.requestFocus(); phonePressed(); }
    boolean code() { truth(found.alpha == (phoneBox.vis == View.VISIBLE ? 0f : 1f), "the code or the results, never both, never neither"); return phoneBox.vis == View.VISIBLE; }
    static void truth(boolean ok, String what) { Probe.truth(ok, what); }
    boolean isOpen() { return open; }
    void showOverlay() { if (!open) { open = true; Streaming.dropOpening(); voiceBtn.requestFocus(); } }
    void reopen() { if (!open) { showOverlay(); Probe.back++; } }
    void dismiss() { dismiss(true); }
    void dismiss(boolean notify) { if (!open) return; open = false; if (notify) phoneStop(); }
    void stopVoiceListening() { listening = false; } void destroyVoice() {} void saveRecent(String t) {}
    void phoneTyped(String t) { if (phone != null) { Probe.typed.add(t); codeAway(); } }
    static String posterOf(Nuvio.Item it) { return null; }
//PHONE
}

/** A hold-OK menu, and the chooser of a player over Details: what's chosen from, and the pick it was opened with. */
class Menu {
    interface Pick { void pick(int which); } Pick up; String[] rows;
//MENU
    private void showInternal(String t, String m, String[] o, int at, int danger, Pick p) { rows = o; up = p; }
    void choose(String row) { Pick p = up; int n = Arrays.asList(rows).indexOf(row); up = null; p.pick(n); }
    void dismiss(boolean f) { up = null; } void dismissImmediate(boolean f) { up = null; }
    boolean handleBack() { boolean was = up != null; up = null; return was; }
}
class DetailsSheet {
    static class NavNode { final Nuvio.Item item; NavNode(Nuvio.Item it) { item = it; } boolean isPerson() { return false; } }
    final HomeActivity act; final FrameLayout host; final Runnable onDismiss; final Menu playerMenu = new Menu();
    final View overlay = new View(), card = new View(), textOverlay = new View(), synopsis = new View(), playBtn = new View(); final ViewGroup titlePage = new ViewGroup(), personPage = new ViewGroup();
    final ArrayDeque<NavNode> history = new ArrayDeque<>(); final List<ViewGroup> blockedSiblings = new ArrayList<>(); final List<Integer> savedFocusability = new ArrayList<>();
    boolean open, closedByBack; int loadToken; NavNode current; Object facts; View textReturnFocus; final Runnable showFacts = () -> {};
    DetailsSheet(HomeActivity a, FrameLayout root, boolean b, Runnable d) { act = a; host = root; onDismiss = d; textOverlay.vis = View.GONE; }
    boolean isOpen() { return open; } boolean closedByBack() { return closedByBack; }
    void show(Nuvio.Item it) { openWith(new NavNode(it)); } void showPerson(long id, String n, String p, String r) {}
    void bindPerson(NavNode n) {} void noFilm() {} void faintFilm() {} void letGo() {} void bindTitle(Nuvio.Item it) { loadToken++; playBtn.post(playBtn::requestFocus); }
    /** OK on Open, a hold on it and OK on a player, and the story in full. */
    void pressOpen() { Streaming.open(act, current.item); }
    void hold() { showPlayerChooser(current.item); }
    void more() { textOverlay.vis = View.VISIBLE; textReturnFocus = synopsis; }
//DETAILS
}

class HomeActivity extends Context {
    static volatile boolean inFront; boolean resumed, searchUnderDetails, ambient; Object lastDetailsFocus, lastDetailsRow; View searchBtn = new View(), spotBtn = new View();
    final FrameLayout root = new FrameLayout(); final Menu glassMenu = new Menu(); DetailsSheet detailsSheet; SearchSheet searchSheet; final List<Apps.App> apps = new ArrayList<>();
    void updateAtmospherePause() {} View detailsReturnTarget() { return null; } void startVoiceSearch() {} void noteInput() {} void exitAmbient(boolean b) {} View getCurrentFocus() { return null; }
    void openDetails(Nuvio.Item it) { detailsSheet.show(it); }
    void build() {
//BUILD
    }
    void onPause() {
//PAUSE
    }
    void onResume() {
//RESUME
    }
    /** What onStart and onStop still say about it: the two above have done it already. */
    void onStartStop() {
//STARTSTOP
    }
    void onNewIntent() {
//NEWINTENT
    }
    void onBackPressed() {
//BACK
    }
    /** The Home button on the remote, with Home in front. */
    void homeButton() { onPause(); onNewIntent(); onResume(); }
}

public class Probe {
    /** A Nuvio app that can't look a TMDB id up: its pages open by the IMDb id. */
    static final String KE = "com.nuvio.tv.ke";
    static Nuvio.Item series(Nuvio.Item it) { it.type = "series"; return it; }
    static boolean works = true; // the player comes up
    static final List<String> opened = new ArrayList<>(), noted = new ArrayList<>(), typed = new ArrayList<>(), told = new ArrayList<>();
    static int said, back, checks; static boolean offline; static View focus; static HomeActivity home;
    static void truth(boolean ok, String what) { checks++; if (!ok) throw new AssertionError("FAIL: " + what + "   opened: " + opened + " noted: " + noted + " servers: " + PhoneSetup.up.size()); }
    static void went(String want, String what) { truth(opened.toString().equals("[" + want + "]"), what + ": expected " + want); }
    /** The n-th question that's out gets its answer (the network), and Vesper hears it. */
    static void answer(int n) { U.IO.waiting.remove(n).run(); U.MAIN.run(1); }
    static void answers() { while (!U.IO.waiting.isEmpty()) answer(0); }
    static void fresh() { U.MAIN.run(700_000); answers(); U.MAIN.run(700_000); Streaming.dropOpening(); opened.clear(); noted.clear(); typed.clear(); told.clear(); said = 0; back = 0; offline = false; works = true; PhoneSetup.net = true; U.player = "com.nuvio.tv"; }
    static Nuvio.Item slow(String t, long id) { return new Nuvio.Item(t, id, null); }
    static Nuvio.Item account(String id, String pkg) { Nuvio.Item it = series(known("A", 1)); it.account = new NuvioConnect.Spot(id); it.pkg = pkg; return it; }
    static Nuvio.Item known(String t, long id) { return new Nuvio.Item(t, id, "tt" + id); }
    static void newHome() { home = new HomeActivity(); home.build(); home.onResume(); fresh(); }
    static PhoneSetup server() { truth(PhoneSetup.up.size() == 1, "the phone's page answers, once"); return PhoneSetup.up.get(0); }
    static void quiet(String what) { answers(); U.MAIN.run(5); truth(PhoneSetup.up.isEmpty(), what); }

    // ---------------------------------------------------------------- a film on its way to a player
    static void opening() {
        for (String player : new String[] {"com.nuvio.tv", "com.stremio.one", "app.wuplay.androidtv", U.VESPERTV}) {
            final boolean nuvio = player.equals("com.nuvio.tv");
            final String how = nuvio ? "streams " : player.equals("com.stremio.one") || player.startsWith("app.wuplay") ? "stremio " : "page ";
            newHome(); U.player = player;
            Streaming.open(home, known("B", 2));
            went(how + "B", player + ": known, at once");

            newHome(); U.player = player;
            Streaming.open(home, slow("A", 1));
            went("", "looked up first"); truth(noted.isEmpty(), "and not in Recently opened yet");
            Streaming.open(home, slow("A", 1));
            truth(U.IO.waiting.size() == 1, "OK on it again doesn't ask twice");
            answer(0); U.MAIN.run(9000);
            went(how + "A", "found: once"); truth(noted.toString().equals("[A]"), "now it is");
            Streaming.open(home, slow("A", 1)); answers();
            went(how + "A, " + how + "A", "and again later");

            // Back, Home, Search, another screen
            for (int way = 0; way < 5; way++) {
                newHome(); U.player = player;
                home.openDetails(slow("A", 1)); home.detailsSheet.pressOpen(); U.MAIN.run(100);
                if (way == 0) home.onBackPressed(); if (way == 1) home.homeButton(); if (way == 2) home.onPause(); if (way == 3) home.searchSheet.showOverlay(); if (way == 4) home.detailsSheet.dismiss();
                int before = said;
                answers(); U.MAIN.run(9000);
                went("", "you went away (" + way + "): it doesn't come up over that"); truth(noted.isEmpty() && said == before, "nothing said or noted either");
            }
            // another film: known, or looked up itself, answered in either order
            newHome(); U.player = player;
            Streaming.open(home, slow("A", 1)); Streaming.open(home, known("B", 2)); answers(); U.MAIN.run(9000);
            went(how + "B", "B at once, and A never on top of it"); truth(noted.toString().equals("[B]"), "only B was opened");
            for (int first = 0; first < 2; first++) {
                newHome(); U.player = player;
                Streaming.open(home, slow("A", 1)); Streaming.open(home, slow("B", 2)); answer(first); answers(); U.MAIN.run(9000);
                went(how + "B", "the last one you chose, whichever answer comes first");
            }
            // two films of one name
            newHome(); U.player = player;
            Streaming.open(home, slow("Dune", 1984)); Streaming.open(home, slow("Dune", 2021));
            truth(U.IO.waiting.size() == 2, "a namesake isn't the same film"); answers();
            truth(opened.size() == 1, "one of the two");
            // another title on Details
            newHome(); U.player = player;
            home.openDetails(slow("A", 1)); home.detailsSheet.pressOpen(); home.detailsSheet.show(slow("B", 2)); answers(); U.MAIN.run(9000);
            went("", "Details shows another film: the one before doesn't open");
        }
        // Open, then hold OK for another player: the list comes up, and nothing over it (Codex's second review)
        for (String player : new String[] {"com.nuvio.tv", "com.stremio.one", "app.wuplay.androidtv", U.VESPERTV}) for (int late = 0; late < 2; late++) {
            newHome(); U.player = player;
            home.openDetails(slow("A", 1)); home.detailsSheet.pressOpen(); U.MAIN.run(650);
            int before = said;
            home.detailsSheet.hold(); answer(1);
            truth(home.detailsSheet.playerMenu.up != null, "Open with\u2026 is up");
            if (late == 0) answers();
            U.MAIN.run(9000); answers(); U.MAIN.run(9000);
            went("", player + ", held for another player: the first Open is off, " + (late == 0 ? "also when its answer comes" : "also when it takes too long"));
            truth(noted.isEmpty() && said == before, "nothing said or noted either");
            home.detailsSheet.playerMenu.choose("com.stremio.one"); answers(); U.MAIN.run(9000);
            went("stremio A", "and the player you choose opens it, once"); truth(noted.toString().equals("[A]"), "that one counts");
        }
        // the first Open is off from the hold on, also while the TV still reads which apps there are
        newHome();
        home.openDetails(slow("A", 1)); home.detailsSheet.pressOpen(); U.MAIN.run(650); home.detailsSheet.hold(); answer(0); U.MAIN.run(9000);
        went("", "held: off at once, before the list is there");
        // Open again before the list is there: then the list calls that one off
        home.detailsSheet.pressOpen(); answer(0); truth(home.detailsSheet.playerMenu.up != null, "the list"); answers(); U.MAIN.run(9000);
        went("", "a list over it: nothing opens behind your back");
        // any menu you open yourself: a card held on Home or on a service's page
        for (int kind = 0; kind < 2; kind++) {
            newHome();
            Streaming.open(home, slow("A", 1)); U.MAIN.run(650);
            if (kind == 0) home.glassMenu.show("B", new String[] {"Details", "Open"}, which -> {}); else home.glassMenu.show("B", new String[] {"Details", "Open"}, 1, which -> {});
            answers(); U.MAIN.run(9000);
            went("", "a card held: nothing opens over its menu"); truth(home.glassMenu.up != null && noted.isEmpty(), "and the menu stays");
        }
        // too slow, or no network: its page, once
        newHome();
        Streaming.open(home, slow("A", 1));
        U.MAIN.run(500); truth(said == 0, "no word yet"); U.MAIN.run(200); truth(said == 1, "\u201cOpening in\u2026\u201d after a moment");
        U.MAIN.run(1700); went("", "still waiting"); U.MAIN.run(200); went("page A", "two and a half seconds: its page");
        answers(); U.MAIN.run(9000); went("page A", "the late answer opens nothing");
        newHome(); offline = true;
        Streaming.open(home, slow("A", 1)); answers(); went("page A", "no network: its page, at once"); U.MAIN.run(9000); went("page A", "once");
        // too slow for Stremio: no page to fall back on, so it waits, as before
        newHome(); U.player = "com.stremio.one";
        Streaming.open(home, slow("A", 1)); U.MAIN.run(20_000); went("", "Stremio has no page to fall back on"); answers(); went("stremio A", "so it waits for the id");
        // Open with…: the page, also while Open itself is still looking
        newHome();
        Streaming.open(home, slow("A", 1)); Streaming.openIn(home, slow("A", 1), "com.nuvio.tv"); went("page A", "Open with\u2026 is another wish"); answers(); U.MAIN.run(9000); went("page A", "and the only one");
        // a series in Nuvio: its page, by the TMDB id, at once
        newHome(); Streaming.open(home, series(slow("A", 1))); went("page A", "by the id it has"); truth(U.IO.waiting.isEmpty(), "nothing looked up");
        newHome(); Streaming.open(home, series(known("A", 1))); went("page A", "also when both are known");
        // a Nuvio app that knows no TMDB ids: films to their streams, every page by the IMDb id
        newHome(); U.player = KE; Streaming.open(home, known("B", 2)); went("streams B", "a film: its streams"); opened.clear();
        Streaming.open(home, slow("A", 1)); went("", "looked up first"); answers(); went("streams A", "then its streams");
        newHome(); U.player = KE; Streaming.open(home, series(known("B", 2))); went("page B by tt2", "a series: its page, by its own IMDb id, at once"); truth(noted.toString().equals("[B]"), "noted once");
        newHome(); U.player = KE; Streaming.open(home, series(new Nuvio.Item("B", 2, "tt2:3:4"))); went("page B by tt2", "an episode: its series");
        newHome(); U.player = KE; Streaming.open(home, series(slow("A", 1))); went("", "that id looked up first"); answers(); U.MAIN.run(9000); went("page A by tt1", "then its page, once");
        newHome(); Streaming.openIn(home, slow("A", 1), KE); answers(); went("page A by tt1", "Open with\u2026 on a film: its page, by that id too");
        newHome(); U.player = KE; Streaming.open(home, series(new Nuvio.Item("A", 0, null))); answers(); went("page A by tt77", "known by name only: found first, then by that one's id");
        newHome(); U.player = KE; Streaming.open(home, series(new Nuvio.Item("A", 0, "tmdb:9"))); answers(); went("page A by tt9", "an add-on named it by its TMDB id only: the IMDb id of that one");
        newHome(); U.player = KE; offline = true; Streaming.open(home, series(slow("A", 1))); answers(); U.MAIN.run(9000); went("page A", "no network: the TMDB id after all, once");
        newHome(); U.player = KE; Streaming.open(home, series(slow("A", 1))); U.MAIN.run(2600); went("page A", "too slow: the same"); answers(); U.MAIN.run(9000); went("page A", "the late answer opens nothing");
        // from the Nuvio account (1.10): that very episode, by Nuvio's own number, with nothing to look up; only in the app it's of
        newHome(); Streaming.play(home, account("tt1:2:4", "com.nuvio.tv"), "com.nuvio.tv"); went("streams A at tt1:2:4", "that episode"); truth(noted.toString().equals("[A]") && U.IO.waiting.isEmpty(), "at once, and noted");
        newHome(); Streaming.play(home, account("tmdb:1", "com.nuvio.tv"), "com.nuvio.tv"); went("streams A at tmdb:1", "by a TMDB number too");
        newHome(); Streaming.play(home, account("tmdb:1", KE), KE); went("page A by tt1", "an app that knows no TMDB numbers: its page");
        newHome(); Streaming.play(home, account("tt1", KE), KE); went("streams A at tt1", "but an IMDb number it knows");
        newHome(); Nuvio.Item which = account("tt1", "com.nuvio.tv"); which.account.video = ""; Streaming.play(home, which, "com.nuvio.tv"); went("page A", "which episode isn't known: its page (Simkl's anime)");
        newHome(); Streaming.play(home, account("tt1", "com.nuvio.other"), "com.nuvio.other"); went("page A", "a Nuvio app whose streams were never tried: its page");
        newHome(); Streaming.openIn(home, account("tt1", "com.nuvio.tv"), "com.nuvio.tv"); went("page A", "Open with\u2026 is another wish: its page");
        newHome(); works = false; Streaming.play(home, account("tt1", "com.nuvio.tv"), "com.nuvio.tv"); truth(opened.toString().equals("[streams A at tt1, page A]") && noted.isEmpty(), "doesn't come up: its page, else nothing");
        newHome(); U.player = KE; home.openDetails(series(slow("A", 1))); home.detailsSheet.pressOpen(); U.MAIN.run(100); home.onBackPressed(); answers(); U.MAIN.run(9000); went("", "Back meanwhile: nothing"); truth(noted.isEmpty(), "nor noted");
    }

    /** A player that doesn't come up: not in Recently opened (1.9.3). At once, after a lookup, and by the TV's own clock. */
    static void wontOpen() {
        String[] players = {"com.nuvio.tv", KE, "com.stremio.one", "app.wuplay.androidtv", U.VESPERTV, U.JELLYFIN, "org.example.player"};
        for (String player : players) for (int film = 0; film < 2; film++) for (int known = 0; known < 2; known++) for (int ok = 0; ok < 2; ok++) {
            newHome(); U.player = player; works = searchWorks = ok == 1;
            Nuvio.Item it = known == 1 ? known("A", 1) : slow("A", 1);
            boolean said = Streaming.open(home, film == 1 ? it : series(it)); int asked = U.IO.waiting.size();
            answers(); U.MAIN.run(9000);
            String what = player + (film == 1 ? " film" : " series") + (known == 1 ? " known" : " looked up") + (ok == 1 ? "" : ", doesn't come up");
            truth(!opened.isEmpty(), what + ": tried"); truth(noted.toString().equals(ok == 1 ? "[A]" : "[]"), what + ": in Recently opened only when it came up, and once");
            if (asked == 0) truth(said == works, what + ": and the screen that asked hears it");
        }
        // too slow, then the page doesn't open either; and known by name only
        newHome(); works = false; Streaming.open(home, slow("A", 1)); U.MAIN.run(2600); answers(); U.MAIN.run(9000); truth(opened.size() == 1 && noted.isEmpty(), "after waiting: not noted");
        for (String player : players) { newHome(); U.player = player; works = searchWorks = false; Streaming.open(home, new Nuvio.Item("A", 0, null)); answers(); U.MAIN.run(9000); truth(noted.isEmpty(), player + ": by name only: not noted"); }
        works = searchWorks = true;
    }

    static Boolean takes = true; static boolean searchWorks = true;

    /** Jellyfin: no page to send a film to, so its own search with the title in it (after 1.10). */
    static void jellyfin() {
        String s = "search query=%s in org.jellyfin.androidtv/.Startup";
        for (int way = 0; way < 6; way++) {
            newHome(); U.player = way == 5 ? "com.nuvio.tv" : U.JELLYFIN; Apps.launches = 0;
            Nuvio.Item it = way == 0 ? known("A: B & C", 1) : way == 1 ? series(slow("A: B & C", 1)) : way == 2 ? new Nuvio.Item("A: B & C", 0, null) : slow("A: B & C", 1);
            truth(way == 5 ? Streaming.openIn(home, it, U.JELLYFIN) : Streaming.open(home, it), "it opens");
            truth(U.IO.waiting.isEmpty(), "at once: nothing to look up"); U.MAIN.run(9000);
            went(String.format(s, "A: B & C"), "the title as it is, once"); truth(noted.toString().equals("[A: B & C]") && Apps.launches == 1 && told.isEmpty(), "in Recently opened, and counted once");
        }
        // one that takes no search, a TV that doesn't say, and a card without a title: Jellyfin just opens
        for (int way = 0; way < 3; way++) {
            newHome(); U.player = U.JELLYFIN; Apps.launches = 0; takes = way == 0 ? Boolean.FALSE : way == 1 ? null : Boolean.TRUE;
            truth(Streaming.openApp(home, U.JELLYFIN, way == 2 ? "" : "A"), "it opens"); went("just opens", "without a search"); truth(Apps.launches == 1, "counted once");
        }
        newHome(); truth(Streaming.realApp(home, "org.example.player", "A"), "another app"); went("just opens", "with Jellyfin on the TV too: only Jellyfin gets a search");
        takes = false; truth(U.jellyfinSearch(home, "") == null, "not offered as a player either"); takes = null; truth(U.jellyfinSearch(home, "") == null, "nor then"); takes = true; truth(U.jellyfinSearch(home, "") != null, "this one is");
        // the search doesn't start: Jellyfin opens; and when that fails too, it says so
        newHome(); U.player = U.JELLYFIN; Apps.launches = 0; searchWorks = false; truth(Streaming.open(home, known("A", 1)), "opens after all");
        went(String.format(s, "A") + ", just opens", "its search, else the app"); truth(Apps.launches == 1 && told.isEmpty(), "counted once, nothing said");
        newHome(); U.player = U.JELLYFIN; works = false; truth(!Streaming.open(home, known("A", 1)), "nothing opens"); truth(told.toString().equals("[not opened: A]") && noted.isEmpty(), "and it says so, once");
        works = searchWorks = true;
        // a film still on its way to another player doesn't come after it
        newHome(); Streaming.open(home, slow("B", 2)); Streaming.openIn(home, slow("A", 1), U.JELLYFIN); answers(); U.MAIN.run(9000); went(String.format(s, "A"), "only the last one you asked for");
    }

    // ---------------------------------------------------------------- the phone's page
    static void phone() {
        newHome();
        truth(PhoneSetup.up.isEmpty(), "Home alone: nothing answers");
        SearchSheet s = home.searchSheet;
        s.showOverlay(); quiet("nor does opening Search"); U.MAIN.run(60_000); quiet("also a minute later");
        truth(s.phoneBtn.vis == View.VISIBLE && !s.code(), "the button is there, no code");
        s.press(); truth(!s.code(), "not before its page is up"); answers();
        PhoneSetup one = server(); truth(s.code() && s.phoneCode.d != null, "OK on Phone: the code");
        home.onBackPressed(); truth(s.open && !s.code(), "Back puts the code away, and Search stays"); truth(server() == one, "the phone that scanned it goes on");
        s.press(); answers(); truth(s.code() && server() == one, "OK again: the same code");
        s.press(); truth(!s.code() && server() == one, "and once more: away");
        s.press(); s.voiceBtn.requestFocus(); truth(!s.code() && server() == one, "the highlight elsewhere: away");
        s.press(); one.search.tv.typed("du"); U.MAIN.run(1); truth(typed.toString().equals("[du]") && !s.code(), "the phone types: the results are back");
        s.listening = true; s.press(); truth(!s.listening && s.code(), "it was listening: not any more");
        // Settings over Search: Home pauses and doesn't stop
        one.search.tv.typed("dune"); home.onPause(); U.MAIN.run(5);
        quiet("Settings in front: the page has gone, so Setup from phone has the TV to itself"); truth(typed.size() == 1 && !s.code() && s.phoneCode.d == null, "nor does what was on its way still type, and the code went with it");
        s.press(); quiet("nor can anything start it from behind");
        home.onStartStop(); quiet("another app in front: neither");
        home.onResume(); quiet("back in front: not by itself"); truth(!s.code(), "and no old code");
        s.press(); answers(); PhoneSetup two = server(); truth(two != one && s.code(), "OK on Phone: a new address");
        one.search.tv.typed("old"); one.search.tv.open(slow("Old", 9), "old"); U.MAIN.run(5);
        truth(typed.size() == 1 && !home.detailsSheet.isOpen(), "the earlier address does nothing any more");
        home.onBackPressed(); home.onBackPressed(); truth(!s.open, "Back, and Back again: Search closes"); quiet("and its page with it");
        // you went on before the code was up; Search closed before it was
        newHome(); s = home.searchSheet; s.showOverlay(); s.press(); s.voiceBtn.requestFocus(); answers(); truth(!s.code(), "you went on meanwhile: no code comes up"); server();
        newHome(); s = home.searchSheet; s.showOverlay(); s.press(); s.dismiss(); quiet("Search closed first: its page never stays"); truth(!s.code(), "nor its code");
        // no network: it says so, the button and the highlight stay, and once it's back OK works (Codex's eighth review)
        for (int when = 0; when < 2; when++) {
            newHome(); s = home.searchSheet; if (when == 0) PhoneSetup.net = false; s.showOverlay(); PhoneSetup.net = false;
            truth(told.isEmpty(), "nothing said before you ask for it");
            for (int n = 1; n < 3; n++) {
                s.press(); quiet("no network: no page"); truth(!s.code() && told.size() == n && told.get(0).equals("no network"), "no code, and it says why, each time");
                truth(s.phoneBtn.vis == View.VISIBLE && focus == s.phoneBtn, "the button stays, with the highlight on it");
            }
            PhoneSetup.net = true; s.press(); answers(); server(); truth(s.code() && told.size() == 2, "the network is back: OK shows the code, Search still open");
        }
        newHome(); s = home.searchSheet; s.showOverlay(); PhoneSetup.net = false; s.press(); s.dismiss(); quiet("Search closed meanwhile"); truth(told.isEmpty(), "then there's nothing to say either");
        // it was still starting when Settings came
        newHome(); home.searchSheet.showOverlay(); home.searchSheet.press(); home.onPause(); quiet("up only after Settings came: closed at once");
        home.onResume(); home.searchSheet.press(); answers(); server();
        // ten minutes of nothing; a late request of an earlier page doesn't keep or cut the new one
        U.MAIN.run(9 * 60_000L); server(); server().search.tv.asked(); U.MAIN.run(9 * 60_000L); server(); U.MAIN.run(61_000); quiet("ten minutes without the phone"); truth(!home.searchSheet.code(), "and no code that leads nowhere");
        home.searchSheet.press(); answers(); server();

        // a film from the phone, and the next one over it
        newHome(); home.searchSheet.showOverlay(); home.searchSheet.press(); answers();
        server().search.tv.open(slow("A", 1), "a"); U.MAIN.run(5);
        truth(home.detailsSheet.isOpen() && home.searchUnderDetails, "a tap opens Details over Search"); server();
        home.detailsSheet.hold(); answers(); truth(home.detailsSheet.playerMenu.up != null, "Open with\u2026 is up");
        server().search.tv.open(known("B", 2), "b"); U.MAIN.run(5);
        truth(home.detailsSheet.current.item.title.equals("B") && home.detailsSheet.playerMenu.up == null, "another film: the menu of the one before is gone");
        home.detailsSheet.pressOpen(); went("streams B", "and OK opens the film you see"); opened.clear();
        home.detailsSheet.more(); server().search.tv.open(slow("C", 3), "c"); U.MAIN.run(5);
        truth(focus == home.detailsSheet.playBtn && home.detailsSheet.textOverlay.vis == View.GONE, "the story in full closes too, and the highlight is on Open");
        // Settings over Details over Search, and back
        home.onPause(); quiet("Settings over Details: closed"); home.onResume(); quiet("and it stays closed");
        home.onBackPressed(); U.MAIN.run(500); answers(); truth(back == 1 && home.searchSheet.isOpen(), "Back shows Search again"); quiet("without a page");
        home.searchSheet.press(); answers(); server().search.tv.open(slow("E", 5), "e"); U.MAIN.run(5); home.onBackPressed(); U.MAIN.run(500); server(); truth(home.searchSheet.isOpen(), "Back from a film off the phone: Search, and the phone goes on");
        home.searchSheet.dismiss(); quiet("Search closes: closed");

        // Home pressed with Details over Search
        newHome(); home.searchSheet.showOverlay(); home.searchSheet.press(); answers(); server().search.tv.open(slow("A", 1), "a"); U.MAIN.run(5);
        PhoneSetup last = server();
        last.search.tv.open(slow("B", 2), "b"); home.homeButton(); last.search.tv.open(slow("C", 3), "c"); U.MAIN.run(100); last.search.tv.open(slow("D", 4), "d"); U.MAIN.run(500);
        truth(!home.detailsSheet.isOpen() && home.detailsSheet.current.item.title.equals("A"), "a tap just then opens nothing over Home"); quiet("and the page has gone");
        home.onPause(); home.onResume(); quiet("also after the next app"); truth(!home.searchSheet.isOpen(), "Search stays closed");

        // Home is built again with Details open from Search: another profile, a theme
        newHome(); home.searchSheet.showOverlay(); home.searchSheet.press(); answers(); server().search.tv.open(slow("A", 1), "a"); U.MAIN.run(5);
        home.build(); quiet("built again: closed"); home.onPause(); home.onStartStop(); home.onResume();
        quiet("and it doesn't start again with nothing to see it by");
    }

    public static void main(String[] a) {
        opening();
        wontOpen();
        jellyfin();
        phone();
        System.out.println("PASS: you went on to something else, " + checks + " checks (a film on its way to its player, and the page on your phone)");
    }
}
"""


def run():
    java = os.environ.get("JAVA_HOME")
    tool = lambda n: str(Path(java) / "bin" / n) if java else n
    work = Path(tempfile.mkdtemp(prefix="vesper-moved-on-"))
    try:
        code = PROBE
        for mark, text in PARTS.items():
            assert code.count(mark + "\n") == 1, mark
            code = code.replace(mark + "\n", text + "\n")
        code = code.replace("android.os.", "")
        (work / "Probe.java").write_text(code, encoding="utf-8")
        (work / "Opening.java").write_text(read("Opening.java"), encoding="utf-8")
        subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", str(work / "out"), str(work / "Probe.java"), str(work / "Opening.java")], check=True)
        done = subprocess.run([tool("java"), "-cp", str(work / "out"), "com.vesper.home.Probe"])
        sys.exit(done.returncode)
    finally:
        shutil.rmtree(work, ignore_errors=True)


run()
