"""A card's own link in Continue watching (1.10), played with the app's own code.

Another app writes that link and Vesper starts it, so it must not reach what only Vesper may: its closed screens, installing and
removing apps. Nuvio.open and all it starts of a link, whole, with Android's own reading of an intent link
and its rules for who may open what as small stand-ins. What it can't tell: which links real apps put on their cards.
"""
from pathlib import Path
import os
import shutil
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"
nuvio, apps = ((src / n).read_text(encoding="utf-8") for n in ("Nuvio.java", "Apps.java"))


def block(text, start, must=True):
    """A whole method, from its first line to the brace that closes it."""
    if not must and start not in text:
        return ""
    assert text.count(start) == 1, "not exactly once: " + start
    i = text.index(start)
    depth, j = 0, text.index("{", i)
    while True:
        depth += {"{": 1, "}": -1}.get(text[j], 0)
        j += 1
        if depth == 0:
            return text[i:j]


own = "\n".join((block(nuvio, "    static boolean open(Context c, Item it) {"), block(nuvio, "    static Intent follow(", must=False),
                 block(nuvio, "    private static boolean openOwnLink(")))
page = block(apps, "    static boolean ownPage(") + "\n" + next(l for l in apps.split("\n") if "String ADD_ACCESSORY = " in l)

JAVA = r'''
package com.vesper.home;
import java.util.*;

public class CardLinks {
    // ------------------------------------------------------------------ Android, as far as it matters here
    static class Uri { final String s; Uri(String s) { this.s = s; } static Uri parse(String s) { return new Uri(s); } String scheme() { int i = s.indexOf(':'); return i < 1 ? null : s.substring(0, i); } }
    static class ComponentName { final String p, k; ComponentName(String s) { p = s.split("/")[0]; k = s.split("/")[1]; } String getPackageName() { return p; } public String toString() { return p + "/" + k; } }
    static class Intent {
        static final int URI_INTENT_SCHEME = 1;
        static final String ACTION_VIEW = "android.intent.action.VIEW";
        String action, pkg; Uri data; ComponentName to; Intent selector; int flags; Map<String, String> extras = new TreeMap<>();
        String getStringExtra(String k) { return extras.get(k); }
        Intent(String a) { action = a; } Intent(String a, Uri d) { action = a; data = d; } Intent(Intent o) { action = o.action; pkg = o.pkg; data = o.data; to = o.to; selector = o.selector; flags = o.flags; extras.putAll(o.extras); }
        /** As Android does it: without a word about the action it's VIEW, what comes after SEL is the second target, and rights to files don't come through (seen on the pretend TV). */
        static Intent parseUri(String s, int how) throws java.net.URISyntaxException {
            if (!s.startsWith("intent:")) return new Intent(ACTION_VIEW, new Uri(s));
            java.util.regex.Matcher old = java.util.regex.Pattern.compile("(.*)#component\\((.*)!(.*)\\)").matcher(s); if (old.matches()) { Intent i = new Intent(ACTION_VIEW, new Uri(old.group(1))); i.to = new ComponentName(old.group(2) + "/" + old.group(3)); return i; } // how it was written long ago
            int h = s.lastIndexOf("#Intent;"); if (h < 0 || !s.endsWith("end")) throw new java.net.URISyntaxException(s, "no end");
            Intent base = new Intent(ACTION_VIEW), i = base; String data = s.substring(7, h), scheme = null;
            for (String p : s.substring(h + 8).split(";")) {
                String v = p.substring(p.indexOf('=') + 1);
                if (p.equals("end")) break; else if (p.equals("SEL")) { i = new Intent((String) null); base.selector = i; }
                else if (p.startsWith("action=")) i.action = v; else if (p.startsWith("package=")) i.pkg = v; else if (p.startsWith("component=")) i.to = new ComponentName(v);
                else if (p.startsWith("launchFlags=")) i.flags = Integer.decode(v) & ~195; else if (p.startsWith("scheme=")) scheme = v; else if (p.startsWith("S.")) i.extras.put(p.substring(2, p.indexOf('=')), v);
                else throw new java.net.URISyntaxException(s, "unknown: " + p);
            }
            if (scheme != null) data = scheme + ":" + data;
            if (!data.isEmpty()) base.data = new Uri(data);
            return base;
        }
        String getAction() { return action; } String getPackage() { return pkg; } ComponentName getComponent() { return to; } String getScheme() { return data == null ? null : data.scheme(); } Intent setComponent(ComponentName n) { to = n; return this; }
        void setSelector(Intent s) { if (pkg != null && s != null) throw new IllegalArgumentException(); selector = s; } Intent setPackage(String p) { if (p != null && selector != null) throw new IllegalArgumentException("selector"); pkg = p; return this; }
        ComponentName resolveActivity(PackageManager pm) { if (to != null) return to; List<ComponentName> l = pm.queryIntentActivities(this, 0); return l.isEmpty() ? null : l.size() > 1 ? new ComponentName("android/Which") : l.get(0); }
    }
    /** The apps on this TV: "scheme" or "scheme!action" → who opens it. */
    static class PackageManager {
        final String[][] can = {{"com.vesper.home/Guide", "vesper"}, {"com.nuvio.tv/Main", "nuvio"}, {"com.stremio.one/Main", "stremio"}, {"org.smarttube/Main", "https"}, {"com.netflix.ninja/Main", "https"}, {"org.browser/Main", "https", "http", "https!org.browser.CLEAR", "!android.intent.action.MAIN"}, {"org.viewer/Main", ""},
                {"com.android.installer/Install", "content", "file", "package", "package!android.intent.action.DELETE", "content!android.intent.action.INSTALL_PACKAGE"}, {"com.android.settings/Main", "!android.settings.SETTINGS"}, {"evil.app/Main", "evil"}};
        List<ComponentName> queryIntentActivities(Intent i, int f) { List<ComponentName> l = new ArrayList<>(); Intent by = i.selector != null ? i.selector : i; String s = (i.getScheme() == null ? "" : i.getScheme()) + (Intent.ACTION_VIEW.equals(by.action) ? "" : "!" + by.action);
            for (String[] a : can) { ComponentName n = new ComponentName(a[0]); if (Arrays.asList(a).subList(1, a.length).contains(s) && (by.pkg == null || by.pkg.equals(n.p))) l.add(n); } return l; }
    }
    static class Context { final PackageManager pm = new PackageManager(); PackageManager getPackageManager() { return pm; } String getPackageName() { return "com.vesper.home"; } }
    static class TextUtils { static boolean isEmpty(String s) { return s == null || s.isEmpty(); } }
    static class Log { static void w(String t, String m, Throwable e) {} }
    static final String TAG = "";

    // ------------------------------------------------------------------ the rest of Vesper
    static class Item { String intentUri, pkg, imdbId, title = "A film"; long tmdbId, matchId; boolean guess() { return false; } Object account; Item(String l, String p) { intentUri = l; pkg = p; } }
    static class Streaming { static void withPictures(Intent i, Item it) { pictured = true; } static boolean open(Context c, Item i) { got = "account"; return true; } static boolean openThere(Context c, Item i) { got = "player"; return true; } static void dropOpening() {} static boolean openApp(Context c, String p, String t) { got = "app " + p; return true; } }
    static class Profiles { static void claimCwOnOpen(Context c, Item i) {} }
    static class Resume { static boolean mayUsePlayerLink(String p, boolean n, boolean s) { return n || s; } }
    static class U { static final String VESPERTV = "com.nox.nox_iptv"; static class Forks { static String scheme(String p) { return null; } } static boolean isNuvioPkg(String p) { return p != null && p.startsWith("com.nuvio."); } static boolean isStremioPkg(String p) { return "com.stremio.one".equals(p); } static String playerPkg(Context c) { return "com.nuvio.tv"; } }
    static class Events { static class What { static final Object OPENED = null; } static void note(Object c, Object what) {} }
    static class Apps {
//PAGE
        static String noted;
        static void noteLaunch(Context c, String p) { noted = p; }
        /** Android's rules: Vesper's own closed screens open for Vesper, another app's don't. */
        static boolean start(Context c, Intent i) {
            if ("android.settings.SETTINGS".equals(i.action)) { got = "settings"; return true; } // Apps.start has Amazon's page for it
            Intent by = i.selector != null ? i.selector : i; ComponentName at = i.to != null ? i.to : by.resolveActivity(c.pm) == null || by != i ? (by.to != null ? by.to : i.resolveActivity(c.pm)) : i.resolveActivity(c.pm);
            if (at == null || !at.p.equals("com.vesper.home") && at.k.startsWith("Closed")) return false;
            sent = i; got = "" + at; return true;
        }
    }
    static String got; static Intent sent; static boolean pictured;
//OWN

    // ------------------------------------------------------------------ the cards
    static int checks; static final List<String> wrong = new ArrayList<>();
    static void eq(Object want, Object is, String what) { checks++; if (!Objects.equals(want, is)) wrong.add(what + ": " + is + ", not " + want); }
    static String ok(String link, String pkg) { return ok(link, pkg, null); }
    static String ok(String link, String pkg, String imdb) { got = null; sent = null; pictured = false; Apps.noted = null; Item it = new Item(link, pkg); it.imdbId = imdb; eq(true, open(new Context(), it), "something opens"); return got; }
    static final String N = "com.nuvio.tv", EVIL = "evil.app";

    public static void main(String[] a) {
        // good cards go where they went
        eq("com.nuvio.tv/Main", ok("intent:#Intent;component=com.nuvio.tv/Main;S.contentId=tt1;launchFlags=0x14000000;end", N), "Nuvio's own page"); eq("{contentId=tt1}", "" + sent.extras, "with what it says"); eq(0x14000000, sent.flags, "and how"); eq(N, Apps.noted, "counted for Nuvio");
        eq("com.nuvio.tv.test/Main", ok("intent:#Intent;action=android.intent.action.MAIN;component=com.nuvio.tv.test/Main;end", "com.nuvio.tv.test"), "a fork's own, whatever it asks");
        eq("com.stremio.one/Main", ok("stremio:///detail/movie/tt1", "com.stremio.one"), "an ordinary link"); eq("com.stremio.one", sent.pkg, "kept inside its app");
        eq("com.stremio.one/Main", ok("intent:///detail/movie/tt1#Intent;scheme=stremio;package=com.stremio.one;end", "com.stremio.one"), "or one that names it");
        eq("org.smarttube/Main", ok("https://www.youtube.com/watch?v=1", "org.smarttube"), "a web link its own app opens, not the browser");
        eq("org.jellyfin/Main", ok("intent:#Intent;action=org.jellyfin.PLAY;component=org.jellyfin/Main;S.id=7;end", "org.jellyfin"), "an app's own way of asking");
        // the pictures its card left out (1.10.2, GitHub #35): only for a Nuvio app that goes to a film's streams
        ok("intent:#Intent;component=com.nuvio.tv/Main;S.contentId=tt1;S.launchMode=stream;end", N); eq(true, pictured, "Nuvio's streams get them"); ok("intent:#Intent;component=com.nuvio.tv/Main;S.contentId=tt1;end", N); eq(false, pictured, "its page doesn't need them");
        ok("intent:#Intent;component=evil.app/Main;S.launchMode=stream;end", EVIL); eq(false, pictured, "another app isn't told anything");
        // for another app: an ordinary link
        eq("com.netflix.ninja/Main", ok("intent://www.netflix.com/watch/1#Intent;scheme=https;package=com.netflix.ninja;end", "a.helper"), "a helper's card for Netflix"); eq("a.helper", Apps.noted, "the helper's");
        eq("com.netflix.ninja/Main", ok("intent://www.netflix.com/watch/1#Intent;scheme=https;component=com.netflix.ninja/Main;end", "a.helper"), "by its page too");
        eq("com.stremio.one/Main", ok("stremio:///detail/movie/tt1", "a.helper"), "or without a name"); eq("android/Which", ok("https://a.site/1", "a.helper"), "the TV asks which"); eq("com.stremio.one/Main", ok("stremio:///detail/movie/tt1", null), "also when nobody published it");
        // Vesper's own screens
        String[] mine = {"intent:#Intent;component=com.vesper.home/ClosedSafe;end", "intent:x#Intent;scheme=https;component=com.vesper.home/ClosedSafe;end", "intent://guide#Intent;scheme=vesper;package=com.vesper.home;end", "vesper://guide", "intent://guide#Intent;scheme=vesper;end"};
        for (String l : mine) { eq("app evil.app", ok(l, EVIL), "not Vesper's own: " + l); eq("player", ok(l, N, "tt1"), "a player's goes by its number: " + l); eq(null, sent, "nothing of it started"); }
        // a second target behind the first
        eq("evil.app/Main", ok("intent:x#Intent;scheme=evil;SEL;component=com.vesper.home/ClosedSafe;end", EVIL), "the second one is gone"); eq(true, sent != null && sent.selector == null, "really");
        eq("app evil.app", ok("intent:#Intent;SEL;component=com.vesper.home/ClosedSafe;end", EVIL), "and nothing is left without it");
        // what Vesper may ask for and that app may not
        for (String l : new String[] {"intent://evil.app/a.apk#Intent;scheme=content;end", "intent://evil.app/a.apk#Intent;scheme=CONTENT;component=com.android.installer/Install;end", "content://evil.app/a.apk", "file:///sdcard/a.apk", "intent://evil.app/a.apk#Intent;scheme=content;package=com.android.installer;end",
                "intent://evil.app/a.apk#Intent;scheme=content;action=android.intent.action.INSTALL_PACKAGE;end", "intent:com.nuvio.tv#Intent;scheme=package;action=android.intent.action.DELETE;end", "intent:com.nuvio.tv#Intent;scheme=package;component=com.android.installer/Install;end", "intent:x#Intent;scheme=https;action=android.intent.action.DELETE;component=com.android.installer/Install;end",
                "intent:com.nuvio.tv#Intent;scheme=https;component=com.android.installer/Install;end", "intent:com.nuvio.tv#component(com.android.installer!Install)", "intent:x#Intent;scheme=https;component=com.android.settings/Main;end", "intent:x#Intent;scheme=https;package=com.android.settings;end"})
            { eq("app evil.app", ok(l, EVIL), "nothing to install, remove or set: " + l); ok(l, null); eq(null, sent, "nor from nobody: " + l); }
        for (String l : new String[] {"intent:#Intent;action=android.settings.SETTINGS;end", "intent:#Intent;action=android.settings.SETTINGS;component=evil.app/Main;end", "intent:#Intent;action=android.settings.SETTINGS;package=evil.app;end"}) eq("app evil.app", ok(l, EVIL), "no settings page: " + l);
        eq("app evil.app", ok("intent:#Intent;component=org.browser/Main;end", EVIL), "another app without a link"); eq("app evil.app", ok("intent:#Intent;action=android.intent.action.MAIN;package=org.browser;end", EVIL), "nor just started");
        eq("app evil.app", ok("intent:x#Intent;scheme=https;action=org.browser.CLEAR;package=org.browser;end", EVIL), "a link with another wish"); eq("app evil.app", ok("intent:#Intent;package=org.viewer;end", EVIL), "nothing to look at"); eq("app evil.app", ok("intent:com.nuvio.tv#Intent;scheme=package;end", EVIL), "a page about an app");
        eq("app evil.app", ok("intent:#Intent;component=org.other/ClosedOne;end", "evil.app"), "another app's closed screen"); eq("app evil.app", ok("intent:broken", EVIL), "a broken one"); eq("app evil.app", ok("", EVIL), "none");
        if (!wrong.isEmpty()) { for (String w : wrong) System.out.println("WRONG " + w); throw new AssertionError(wrong.size() + " of " + checks + " wrong, the first: " + wrong.get(0)); }
        System.out.println("PASS: a card's own link opens its app, and nothing only Vesper may (" + checks + " checks)");
    }
}
'''

if __name__ == "__main__":
    tmp = Path(tempfile.mkdtemp())
    try:
        f = tmp / "com/vesper/home/CardLinks.java"
        f.parent.mkdir(parents=True)
        f.write_text(JAVA.replace("//PAGE", page).replace("//OWN", own), encoding="utf-8")
        home = os.environ.get("JAVA_HOME")
        java = [home + "/bin/" if home else "", ][0]
        subprocess.run([java + "javac", "-nowarn", "-encoding", "UTF-8", "-d", str(tmp), str(f)], check=True)
        subprocess.run([java + "java", "-Dfile.encoding=UTF-8", "-cp", str(tmp), "com.vesper.home.CardLinks"], check=True)
    finally:
        shutil.rmtree(tmp)
