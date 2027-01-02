"""Up to three playlists, shown as one (1.9.3): the app's own code against a small web server on this computer.

Playlist.java and PlaylistParser.java whole; the guide's loading, "on now" for Home, what the phone page saves and what a
backup holds are cut out of the app as they are. The saved settings, the screen and Android's own classes are small
stand-ins. The lists, guides and their addresses are made up. What it can't tell: how it looks, how a real player takes
a stream, and how much memory a TV has.
"""
from pathlib import Path
import os
import re
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"
read = lambda n: (src / n).read_text(encoding="utf-8")


def block(text, start):
    """A whole member, from its first line to the brace that closes it (strings, characters and comments skipped)."""
    assert text.count(start) == 1, "not exactly once: " + start
    i = text.index(start)
    depth, j = 0, text.index("{", i)
    while True:
        c = text[j]
        if text.startswith("//", j):
            j = text.index("\n", j)
            continue
        if text.startswith("/*", j):
            j = text.index("*/", j) + 2
            continue
        if c in "\"'":
            j += 1
            while text[j] != c:
                j += 2 if text[j] == "\\" else 1
        depth += {"{": 1, "}": -1}.get(c, 0)
        j += 1
        if depth == 0:
            return text[i:j]


def between(text, a, b):
    i = text.index(a)
    return text[i:text.index(b, i)]


guide, phone, backup, profiles = read("GuideActivity.java"), read("PhoneSetup.java"), read("Backup.java"), read("Profiles.java")
parts = "\n".join(block(guide, s) for s in (
    "static final class LiveNow {", "static final class Ch {", "private static LiveNow playlistOnNow(", "private boolean sourceGone() {", "private boolean sourceChanged() {", "private boolean plChanged(",
    "private void loadPlaylists(", "private static Map<String, List<PlaylistParser.Prog>> plGuide(", "private static int plGuides(", "private static List<Ch> together(",
    "private static List<Ch> playlistChannels(", "private static List<PlaylistParser.Entry> roomFor(", "private static Set<String> yours(", "static JSONObject streamJson(", "private void applyPlaylistGuide(", "private static List<Prog> toProgs(",
    "private Map<String, String[]> countryOptions() {", "static String clean(", "static String[] groupCats("))
parts += "\n" + re.search(r"    (private )?static (final )?class Prog \{.*?\n    \}|    (private )?static (final )?class Prog \{[^\n]*\}", guide, re.S).group(0)
fields = "\n".join(l for l in guide.split("\n") if l.startswith(("    private final Set<String> plBusy", "    private int shownAddonRev", "    private int shownProfileRev;", "    private final Map<String, List<Ch>> plParts", "    private final Map<String, String> shownPl",
                                                                  "    static final String P_SRC = ", "    static final String OTHER = ")))
begin = between(guide, "        plParts.clear();\n        plBusy.clear();\n", "        // which add-on list")
page = "\n".join(block(phone, s) for s in ("private boolean several(", "private void savePlaylist(", "private JSONObject playlistState("))
secret = block(backup, "static boolean isSecretKey(")
sealing = "\n".join([next(l for l in backup.split("\n") if "SEALED_MORE = " in l)] + [block(backup, s) for s in (
    "private static void apart(", "private static JSONObject secrets(", "private static void seal(JSONObject root, char[]", "private static void seal(JSONObject root, String part", "private static void take(")]).replace("private static", "static")
keeping = between(backup, "        SharedPreferences.Editor hed = home.edit();\n", "        for (String k : Policy.KEPT_ON_RESTORE) {")
restoring = block(backup, "private static int restoreLocked(")
settled = "        Playlist.restored();\n"
assert restoring.index("Folders.restore(c, hed,") < restoring.index(settled) < restoring.rindex("restores++;"), "once the settings are the backup's, before Home looks again"
assert "synchronized" not in block(read("Playlist.java"), "static void restored() {"), "a restore holds the profiles' lock: waiting for the playlists' too could hang both"
reload_now = block(read("SettingsActivity.java"), "private void reloadPlaylist(").replace("private void", "void", 1)
prune = block(profiles, "static synchronized void prunePlaylistFavs(")
gone = next(l for l in read("HomeActivity.java").split("\n") if "ln.gone(" in l).strip()
assert gone.startswith("return "), gone
ids = lambda kind: sorted(set(re.findall(r"R\." + kind + r"\.(\w+)", read("Playlist.java") + parts + page + reload_now)))
R = "package com.vesper.home;\nfinal class R {\n    static final class string { static final int " + ", ".join("%s = %d" % (n, i + 1) for i, n in enumerate(ids("string"))) + "; }\n"
R += "    static final class plurals { static final int " + ", ".join("%s = %d" % (n, i + 1001) for i, n in enumerate(ids("plurals"))) + "; }\n}\n"

head = re.search(r"    static Result parseM3u\([^\n]*\{\n", read("PlaylistParser.java")).group(0)
counted = read("PlaylistParser.java").replace(head, "    static int reads; // how often a list is read, from the web or the TV\n" + head + "        reads++;\n")
# the later playlists' links go apart before anything is locked, and are back before a restore looks at the settings; the phone page asks for the password
export, restore = block(backup, "static String exportJson(Context c, boolean includeSecrets, char[]"), block(backup, "static String restoreJson(Context c, String rawJson, char[]")
for text, order in ((export, ("exportLocked(", "apart(root);", "seal(root, passphrase);")), (restore, ("for (String part : new String[] {\"sealed\", SEALED_MORE}) if (root.has(part)) unseal(", "if (root.has(MORE)) take(root.optJSONObject(MORE), shared);", "validate("))):
    at = [text.find(x) for x in order]
    assert -1 not in at and at == sorted(at), order
assert "sealed=!!(o.sealed||o.sealedMore);" in phone, "the phone page asks for the password of a backup with only a second playlist's link"
FILES = {"com/vesper/home/R.java": R, "com/vesper/home/Playlist.java": read("Playlist.java"), "com/vesper/home/PlaylistParser.java": counted}
FILES["android/content/Context.java"] = """package android.content;
public class Context {
    public static final String CONNECTIVITY_SERVICE = "connectivity"; public java.io.File dir;
    public java.io.File getCacheDir() { return dir; } public Context getApplicationContext() { return this; } public Object getSystemService(String s) { return null; }
}
"""
FILES["android/content/SharedPreferences.java"] = """package android.content;
import java.util.*;
public class SharedPreferences {
    public final Map<String, Object> m = Collections.synchronizedMap(new TreeMap<>());
    public String getString(String k, String d) { return m.containsKey(k) ? (String) m.get(k) : d; }
    public int getInt(String k, int d) { return m.containsKey(k) ? (Integer) m.get(k) : d; }
    public long getLong(String k, long d) { return m.containsKey(k) ? (Long) m.get(k) : d; }
    @SuppressWarnings("unchecked") public Set<String> getStringSet(String k, Set<String> d) { return m.containsKey(k) ? (Set<String>) m.get(k) : d; }
    public Map<String, ?> getAll() { synchronized (m) { return new TreeMap<>(m); } }
    public Editor edit() { return new Editor(); }
    public class Editor {
        final List<Runnable> l = new ArrayList<>();
        Editor put(String k, Object v) { l.add(() -> m.put(k, v)); return this; }
        public Editor putString(String k, String v) { return put(k, v); } public Editor putInt(String k, int v) { return put(k, v); } public Editor putLong(String k, long v) { return put(k, v); }
        public Editor putStringSet(String k, Set<String> v) { return put(k, new TreeSet<>(v)); } public Editor remove(String k) { l.add(() -> m.remove(k)); return this; }
        public Editor clear() { l.add(0, m::clear); return this; }
        public boolean commit() { synchronized (m) { for (Runnable r : l) r.run(); } return true; } public void apply() { commit(); }
    }
}
"""
FILES["android/text/TextUtils.java"] = """package android.text;
public class TextUtils {
    public static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; }
    public static String join(CharSequence d, Iterable<?> l) { StringBuilder b = new StringBuilder(); for (Object o : l) b.append(b.length() == 0 ? "" : d).append(o); return b.toString(); }
}
"""
FILES["android/net/ConnectivityManager.java"] = "package android.net;\npublic class ConnectivityManager { public Network getActiveNetwork() { return null; } public NetworkCapabilities getNetworkCapabilities(Network n) { return null; } }\n"
FILES["android/net/Network.java"] = "package android.net;\npublic class Network {}\n"
FILES["android/net/NetworkCapabilities.java"] = "package android.net;\npublic class NetworkCapabilities { public static final int NET_CAPABILITY_VALIDATED = 16; public boolean hasCapability(int c) { return true; } }\n"
FILES["org/xmlpull/v1/XmlPullParserException.java"] = "package org.xmlpull.v1;\npublic class XmlPullParserException extends Exception { public XmlPullParserException(String m) { super(m); } }\n"
FILES["org/xmlpull/v1/XmlPullParser.java"] = """package org.xmlpull.v1;
public interface XmlPullParser {
    int START_DOCUMENT = 0, END_DOCUMENT = 1, START_TAG = 2, END_TAG = 3, TEXT = 4; String FEATURE_PROCESS_NAMESPACES = "ns";
    int getEventType() throws XmlPullParserException; String getName(); String getText(); String getAttributeValue(String ns, String n);
    int next() throws XmlPullParserException, java.io.IOException; void setFeature(String n, boolean v) throws XmlPullParserException; void setInput(java.io.InputStream in, String enc) throws XmlPullParserException;
}
"""
FILES["android/util/Xml.java"] = """package android.util;
import javax.xml.stream.*;
import org.xmlpull.v1.*;
public class Xml {
    public static XmlPullParser newPullParser() {
        return new XmlPullParser() {
            XMLStreamReader x; int ev;
            public void setFeature(String n, boolean v) {}
            public void setInput(java.io.InputStream in, String enc) throws XmlPullParserException {
                XMLInputFactory f = XMLInputFactory.newInstance(); f.setProperty(XMLInputFactory.SUPPORT_DTD, false); f.setProperty(XMLInputFactory.IS_COALESCING, true);
                try { x = f.createXMLStreamReader(in); } catch (XMLStreamException e) { throw new XmlPullParserException("" + e.getMessage()); }
            }
            public int getEventType() { return ev; } public String getName() { return x.getLocalName(); } public String getText() { return x.getText(); }
            public String getAttributeValue(String ns, String n) { return x.getAttributeValue(null, n); }
            public int next() throws XmlPullParserException {
                try {
                    while (x.hasNext()) switch (x.next()) {
                        case XMLStreamConstants.START_ELEMENT: return ev = START_TAG;
                        case XMLStreamConstants.END_ELEMENT: return ev = END_TAG;
                        case XMLStreamConstants.CHARACTERS: case XMLStreamConstants.CDATA: case XMLStreamConstants.SPACE: return ev = TEXT;
                        case XMLStreamConstants.END_DOCUMENT: return ev = END_DOCUMENT;
                    }
                } catch (XMLStreamException e) { throw new XmlPullParserException("" + e.getMessage()); }
                return ev = END_DOCUMENT;
            }
        };
    }
}
"""
FILES["org/json/JSONException.java"] = "package org.json;\npublic class JSONException extends Exception { public JSONException(String m) { super(m); } }\n"
FILES["org/json/JSONArray.java"] = "package org.json;\npublic class JSONArray { public final java.util.List<Object> l = new java.util.ArrayList<>(); public JSONArray put(Object o) { l.add(o); return this; } public int length() { return l.size(); } public Object get(int i) { return l.get(i); } public String toString() { return l.toString(); } }\n"
FILES["org/json/JSONObject.java"] = """package org.json;
import java.util.*;
public class JSONObject {
    final Map<String, Object> m = new LinkedHashMap<>();
    public JSONObject() {} public JSONObject(Map<?, ?> o) { for (Map.Entry<?, ?> e : o.entrySet()) m.put((String) e.getKey(), e.getValue()); }
    public JSONObject put(String k, Object v) throws JSONException { m.put(k, v); return this; } public Object get(String k) throws JSONException { return m.get(k); }
    public JSONObject getJSONObject(String k) throws JSONException { return (JSONObject) m.get(k); } public boolean has(String k) { return m.containsKey(k); } public Object remove(String k) { return m.remove(k); }
    public Iterator<String> keys() { return m.keySet().iterator(); } public int length() { return m.size(); }
    public String optString(String k, String d) { return m.containsKey(k) ? String.valueOf(m.get(k)) : d; } public int optInt(String k, int d) { return m.get(k) instanceof Integer ? (Integer) m.get(k) : d; }
    public String toString() { return m.toString(); }
}
"""
FILES["com/vesper/home/PlaylistsProbe.java"] = r'''
package com.vesper.home;
import android.content.*;
import android.text.TextUtils;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

class Tr {
    /** A text is its number and what fills it in: nothing here depends on the words. */
    static String s(int id, Object... a) { return "t" + id + (a.length == 0 ? "" : Arrays.toString(a)); }
    static String t(int id) { return "t" + id; } static String en(int id) { return "t" + id; } static String n(int id, int n) { return n + "x"; } static String lowerFirst(String s) { return s; }
}
class Lanes { static java.util.concurrent.ExecutorService of(int n) { return java.util.concurrent.Executors.newFixedThreadPool(n); } static java.util.concurrent.ExecutorService of(int n, java.util.concurrent.ThreadFactory t) { return java.util.concurrent.Executors.newFixedThreadPool(n, t); } }
class U {
    static final SharedPreferences HOME = new SharedPreferences(); static SharedPreferences prefs(Context c) { return HOME; }
    static class Main { final Queue<Runnable> q = new ConcurrentLinkedQueue<>(); void post(Runnable r) { q.add(r); } void run() { for (Runnable r; (r = q.poll()) != null; ) r.run(); } } static final Main MAIN = new Main();
}
class Profiles {
    static class Profile { final String id; Profile(String id) { this.id = id; } }
    static final SharedPreferences KID = new SharedPreferences();
    static int rev; static int revision(Context c) { return rev; } static String activeId(Context c) { return "me"; } static List<Profile> list(Context c) { return Arrays.asList(new Profile("me"), new Profile("kid")); }
    static SharedPreferences profilePrefs(Context c, String id) { return KID; }
//PRUNE
}
class Stremio { static class Manifest {} }
class Addons {
    static class Addon { String name; } static List<Addon> list(Context c) { return new ArrayList<>(); } static Stremio.Manifest manifest(Context c, Addon a) { return null; } static String uses(Stremio.Manifest m) { return ""; }
    static class TvList { String cc, label; } static boolean isTvCc(String cc) { return cc != null && cc.startsWith("ao."); } static TvList find(List<TvList> l, String cc) { return null; } static int knownCount(String cc) { return 0; }
    static int revision(Context c) { return 0; } static boolean warmed(Context c) { return true; } static void warmThen(Context c, Runnable r) {} static List<TvList> tvLists(Context c) { return new ArrayList<>(); }
}
class Phone {
    final Context app; Phone(Context c) { app = c; }
//PAGE
    /** What a save on the phone page did: saved | cleared | errors | notes. */
    String save(String... kv) throws Exception {
        JSONObject o = new JSONObject(); for (int i = 0; i < kv.length; i += 2) o.put(kv[i], kv[i].equals("xmltv_clear") ? (Object) Integer.valueOf(kv[i + 1]) : kv[i + 1]);
        List<String> up = new ArrayList<>(), cl = new ArrayList<>(), er = new ArrayList<>(), no = new ArrayList<>(); boolean[] s = new boolean[3], g = new boolean[3];
        for (Playlist p : Playlist.ALL) savePlaylist(o, p, s, g, up, cl, er, no);
        state = playlistState(new JSONObject(), s, g).toString();
        return up + "|" + cl + "|" + er + "|" + no;
    }
    String state;
}
class Backup {
    static final Set<String> SECRET_KEYS = new HashSet<>(Arrays.asList("tmdb_key", Playlist.P_URL, Playlist.P_GUIDE));
    static class Policy {
//SECRET
    }
    static class Seal { static final String KDF = "k", CIPHER = "c"; static class Box { int iterations; String salt, iv, data; }
        static Box seal(String plain, char[] p, java.security.SecureRandom r) { Box b = new Box(); b.data = "locked:" + plain; return b; } }
//SEALING
    static String damaged() { return "damaged"; }
    static JSONObject sealed(JSONObject shared) throws Exception { JSONObject root = new JSONObject().put("shared", shared); apart(root); seal(root, "x".toCharArray()); return root; }
    /** The start of a restore: the settings go, this TV's own links stay unless the backup has them. */
    static void restore(SharedPreferences home, JSONObject shared) throws Exception {
        Map<String, ?> prevAll = home.getAll();
//KEEPING
        for (Iterator<String> it = shared.keys(); it.hasNext(); ) { String k = it.next(); hed.putString(k, (String) shared.get(k)); }
        hed.commit();
//RESTORED
    }
    static int restoreGeneration() { return 0; }
}
class SettingsActivity extends Context {
    final Set<Playlist> plReloading = new HashSet<>(); final Map<Playlist, String> plNote = new HashMap<>(); final List<Runnable> refreshers = new ArrayList<>(); boolean isFinishing() { return false; } boolean isDestroyed() { return false; }
//RELOAD
}
class HomeActivity { static boolean liveNowGone(Context c, GuideActivity.LiveNow ln) {
//GONE
    } }
class GuideActivity extends Context {
//FIELDS
    final List<Ch> all = new ArrayList<>(); String country = Playlist.CC; int loadToken, sets, missed; void missed(int token) { missed++; } boolean addonsReady; List<Addons.TvList> tvLists = new ArrayList<>(); final Map<String, String[]> countries = new LinkedHashMap<>(); String pendingCh; boolean pendingWatch, softPending;
    static class Line { String text = ""; void setText(String t) { text = t; } } final Line iTitle = new Line(), iMeta = new Line();
    class Grid { void invalidate() { drawn = plBusy.toString(); } } final Grid grid = new Grid(); String drawn = "", told = ""; static String plain(String s) { return s; } void updateCount() {} void updateChips() {} void updateInfo() { told = plBusy.toString(); }
    void setChannels(String cc, List<Ch> l) { sets++; all.clear(); all.addAll(l); }
    static LiveNow onNow(Context c) { return playlistOnNow(c, U.prefs(c)); }
//PARTS
    /** The guide is opened: what load() does for My playlist, until everything is in. */
    GuideActivity open() throws Exception { start(); PlaylistsProbe.settle(); return this; }
    void start() {
        String cc = Playlist.CC; loadToken++;
//BEGIN
        loadPlaylists(loadToken);
    }
    void addonsRead() {} boolean back() { return sourceChanged(); }
    boolean changed() { for (Playlist p : Playlist.ALL) if (plChanged(p.cc)) return true; return false; } boolean goneNow() { return sourceGone(); } String row() { String[] r = countryOptions().get(Playlist.CC); return r == null ? "none" : r[2] + " " + r[3]; }
    /** "1 playlist:One [Morning, Noon]" for each channel. */
    String shows() { StringBuilder b = new StringBuilder(); for (Ch c : all) { List<String> t = new ArrayList<>(); for (Prog p : c.progs) t.add(p.t); b.append(b.length() == 0 ? "" : "; ").append(c.num).append(' ').append(c.key()).append(t.isEmpty() ? "" : " " + t); } return b.toString(); }
    int programmes() { int n = 0; for (Ch c : all) n += c.progs.size(); return n; }
    String busy() { return new TreeSet<>(plBusy).toString(); }
}
public class PlaylistsProbe {
    static int checks;
    static void same(Object want, Object got, String what) { checks++; if (!String.valueOf(want).equals(String.valueOf(got))) throw new AssertionError(what + "\n  expected " + want + "\n  got      " + got); }
    static void check(boolean ok, String what) { checks++; if (!ok) throw new AssertionError(what); }
    static final long DAY = 24 * 3600_000L;
    /** The made-up provider: what it answers per address (null: an error), how often it was asked, and by how many at once. */
    static final Map<String, String> SITE = new ConcurrentHashMap<>(); static final Map<String, Integer> CODE = new ConcurrentHashMap<>(); static final List<String> ASKED = Collections.synchronizedList(new ArrayList<>());
    static final java.util.concurrent.atomic.AtomicInteger NOW = new java.util.concurrent.atomic.AtomicInteger(), MOST = new java.util.concurrent.atomic.AtomicInteger();
    static final Map<String, CountDownLatch> HOLD = new ConcurrentHashMap<>(); static String base;
    static String asked() { synchronized (ASKED) { List<String> l = new ArrayList<>(ASKED); ASKED.clear(); return l.toString(); } }
    static final Context TV = new Context();
    static final SharedPreferences P = U.HOME;
    static final Playlist A = Playlist.ALL[0], B = Playlist.ALL[1], C = Playlist.ALL[2];

    /** Everything queued is done: the playlist thread, then the screen. */
    static void settle() throws Exception { for (int i = 0; i < 3; i++) { Playlist.BG.submit(() -> {}).get(20, TimeUnit.SECONDS); U.MAIN.run(); } }
    static String m3u(String guide, String... name_id_group) {
        StringBuilder b = new StringBuilder("#EXTM3U" + (guide == null ? "" : " url-tvg=\"" + base + guide + "\"") + "\n");
        for (int i = 0; i < name_id_group.length; i += 3) b.append("#EXTINF:-1 tvg-id=\"" + name_id_group[i + 1] + "\" group-title=\"" + name_id_group[i + 2] + "\"," + name_id_group[i] + "\n" + base + "/live/" + name_id_group[i].replace(" ", "") + i + ".m3u8\n");
        return b.toString();
    }
    static String at(long ms) { return new java.text.SimpleDateFormat("yyyyMMddHHmmss Z").format(new Date(ms)); }
    /** A guide: each channel with these programmes, one hour each, the first one on now. */
    static String xml(String... id_titles) {
        StringBuilder b = new StringBuilder("<tv>"); long from = System.currentTimeMillis() - 600_000;
        for (int i = 0; i < id_titles.length; i += 2) b.append("<channel id=\"" + id_titles[i] + "\"><display-name>" + id_titles[i] + "</display-name></channel>");
        for (int i = 0; i < id_titles.length; i += 2) { long t = from; for (String s : id_titles[i + 1].split(",")) { b.append("<programme start=\"" + at(t) + "\" stop=\"" + at(t + 3600_000) + "\" channel=\"" + id_titles[i] + "\"><title>" + s + "</title></programme>"); t += 3600_000; } }
        return b.append("</tv>").toString();
    }
    /** It failed so many ms ago. */
    static void failed(Playlist p, String field, long ago) throws Exception { java.lang.reflect.Field f = Playlist.class.getDeclaredField(field); f.setAccessible(true); f.setLong(p, System.currentTimeMillis() - ago); }
    static void old(Playlist p, String what) { String k = (p.n == 1 ? "pl_" : "pl" + p.n + "_") + what; P.edit().putLong(k, P.getLong(k, 0) - 2 * DAY).commit(); }
    static String files() { String[] l = TV.dir.list(); Arrays.sort(l); return Arrays.toString(l); }
    static Set<String> set(String... s) { return new TreeSet<>(Arrays.asList(s)); }
    static void fresh() throws Exception { settle(); for (Playlist p : Playlist.ALL) p.clear(TV); P.m.clear(); Profiles.KID.m.clear(); for (File f : TV.dir.listFiles()) f.delete(); SITE.clear(); CODE.clear(); asked(); MOST.set(0); }

    public static void main(String[] args) throws Exception {
        TV.dir = new File(args[0]); TV.dir.mkdirs();
        HttpServer web = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0); web.setExecutor(Executors.newCachedThreadPool(r -> { Thread t = new Thread(r); t.setDaemon(true); return t; }));
        base = "http://127.0.0.1:" + web.getAddress().getPort();
        web.createContext("/", x -> {
            String path = x.getRequestURI().toString(); ASKED.add(path); MOST.accumulateAndGet(NOW.incrementAndGet(), Math::max);
            try {
                CountDownLatch h = HOLD.get(path); if (h != null) h.await(20, TimeUnit.SECONDS); else Thread.sleep(3);
            } catch (InterruptedException ignored) {
            } finally { NOW.decrementAndGet(); } // before the answer goes out: with its last byte the next download may begin
            String body = SITE.get(path); int code = CODE.getOrDefault(path, body == null ? 404 : 200); byte[] b = (body == null ? "" : body).getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(code, b.length == 0 ? -1 : b.length); if (b.length > 0) x.getResponseBody().write(b); x.close();
        });
        web.start();
        try { run(); } finally { web.stop(0); }
        System.out.println("PASS My playlist from up to three links: " + checks + " checks");
        System.exit(0);
    }

    static void run() throws Exception {
        // ---- 1.9.2's only playlist: its settings and files, word for word as that version left them
        String one = base + "/one.m3u?user=me&pass=secret1", two = base + "/two.m3u?user=me&pass=secret2", three = base + "/three.m3u?user=me&pass=secret3";
        String p1 = "/one.m3u?user=me&pass=secret1", p2 = "/two.m3u?user=me&pass=secret2", p3 = "/three.m3u?user=me&pass=secret3";
        long now = System.currentTimeMillis();
        P.edit().putString("pl_url", one).putString("pl_guide_url", base + "/g1.xml").putInt("pl_count", 2).putLong("pl_at", now - 3600_000).putString("pl_fp", PlaylistParser.fingerprint(one))
                .putLong("pl_guide_at", now - 3600_000).putString("pl_guide_fp", PlaylistParser.fingerprint(base + "/g1.xml\n" + one)).putInt("pl_guide_n", 1).putString("pl_prev_cc", "be")
                .putString("guide_cc", "playlist").putString("guide_cat_playlist", "g:News").putString("guide_last", "playlist:One").putStringSet("guide_fav", set("playlist:One", "playlist:News", "be:vrt1")).commit();
        Profiles.KID.edit().putStringSet("guide_fav", set("playlist:One", "be:vrt1")).commit();
        Files.write(new File(TV.dir, "playlist_channels.m3u").toPath(), m3u(null, "One", "one.tv", "News", "News", "n.tv", "News").getBytes(StandardCharsets.UTF_8));
        Map<String, List<PlaylistParser.Prog>> g0 = new HashMap<>(); PlaylistParser.Prog q = new PlaylistParser.Prog(); q.s = now / 1000 - 600; q.e = now / 1000 + 3000; q.t = "Old guide"; g0.put(PlaylistParser.guideKey(A.cached(TV).channels.get(0)), new ArrayList<>(Arrays.asList(q)));
        try (Writer w = new FileWriter(new File(TV.dir, "playlist_guide.tsv"))) { PlaylistParser.writeGuide(g0, w); }
        Map<String, ?> before = P.getAll(); String had = files();
        same("true false false 2 one of them", A.configured(TV) + " " + B.configured(TV) + " " + C.configured(TV) + " " + A.count(TV) + " one of them", "the update: that's the first playlist");
        GuideActivity g = new GuideActivity(); g.dir = TV.dir; g.open();
        same("1 playlist:One [Old guide]; 2 playlist:News", g.shows(), "its channels, their names and its guide"); same("[]", asked(), "nothing is fetched again"); same(before, P.getAll(), "and nothing it saved changes"); same(had, files(), "nor its files");
        GuideActivity.LiveNow ln = GuideActivity.onNow(TV); settle(); same("One Old guide playlist:One", ln.channel + " " + ln.program + " " + ln.chKey, "on Home as before"); check(!HomeActivity.liveNowGone(TV, ln), "and there to stay");
        same("true false false", Playlist.offered(Playlist.which(TV), 0) + " " + false + " " + Playlist.offered(Playlist.which(TV), 2), "Settings and the phone: the first"); check(Playlist.offered(Playlist.which(TV), 1), "and a place for the second");

        // ---- a second one next to it, from the phone: the same names, the same group, the same id in its own guide
        SITE.put(p1, m3u("/own1.xml", "One", "one.tv", "News", "News", "n.tv", "News")); SITE.put("/g1.xml", xml("one.tv", "Morning,Noon")); SITE.put("/own1.xml", xml("one.tv", "Its own"));
        SITE.put(p2, m3u("/own2.xml", "One", "one.tv", "News", "Two", "two.tv", "Films", "One", "one.tv", "News")); SITE.put("/own2.xml", xml("one.tv", "Other,Later", "two.tv", "A film")); SITE.put("/g2.xml", xml("two.tv", "By hand"));
        Phone ph = new Phone(TV);
        same("[" + B.name() + " (2x)]|[]|[]|[]", ph.save("playlist", "", "playlist2", two), "saved, by its own name"); same(A.name() + " 2", B.name(), "My playlist 2");
        check(!ph.state.contains("127.0.0.1") && !ph.state.contains("secret"), "no link goes back to the page"); same("[{set=true, label=2x, guide=true, saved=false, gsaved=false}, {set=true, label=2x, guide=false, saved=true, gsaved=false}, {set=false, label=, guide=false, saved=false, gsaved=false}]", ph.state.substring(5, ph.state.indexOf(", addons")), "only what's set");
        same("[" + p2 + "]", asked(), "only the new one was asked for"); check(g.changed(), "the guide on screen notices"); check(!g.goneNow(), "and stays on My playlist");
        g.open(); String mixed = "1 playlist:One [Old guide]; 2 playlist:News; 3 playlist2:One [Other, Later]; 4 playlist2:Two [A film]";
        same(mixed, g.shows(), "one list: both, numbered through; a channel in both shows twice, each with its own guide"); same("[/own2.xml]", asked(), "only its guide was still to come"); same("[]", g.busy(), "all in"); same("4 3", g.row(), "in the country list: one row, both counted"); GuideActivity abroad = new GuideActivity(); abroad.dir = TV.dir; abroad.country = "be"; same("4 3", abroad.row(), "also while the guide is on a country");
        List<String> cats = new ArrayList<>(); for (GuideActivity.Ch c : g.all) cats.add(String.join("+", c.cats)); same("[g:News, g:News, g:News, g:Films]", cats, "the same group is one category");
        same(set("playlist:One", "playlist:News", "be:vrt1"), P.getStringSet("guide_fav", null), "your favourites are still the first one's"); check(!g.changed(), "nothing changed since");
        same("playlist", P.getString("guide_cc", ""), "the guide: My playlist"); same("be", P.getString("pl_prev_cc", ""), "the country from before is still known");
        same(before.get("pl_at") + " " + before.get("pl_guide_at"), P.getLong("pl_at", 0) + " " + P.getLong("pl_guide_at", 0), "and nothing of the first one's");
        // its own guide link, and its own guide again
        same("[" + B.name() + ": " + Tr.s(R.string.ps_f_guide) + "]|[]|[]|[]", ph.save("xmltv2", base + "/g2.xml"), "a guide link for the second"); g.open(); same("1 playlist:One [Old guide]; 2 playlist:News; 3 playlist2:One; 4 playlist2:Two [By hand]", g.shows(), "only the second one's guide is another one");
        same("[]|[" + B.name() + ": " + Tr.s(R.string.ps_f_guide) + "]|[]|[]", ph.save("xmltv_clear", "2"), "its own guide again"); same(base + "/g1.xml", A.guideUrl(TV), "the first one's link stays"); g.open(); same(mixed, g.shows(), "as it was"); asked();

        // ---- a third, that can't be reached yet; and mistakes, each said of the right one
        CODE.put(p3, 503); same("[" + C.name() + "]|[]|[]|[" + C.name() + ": " + Tr.s(R.string.ps_pl_later, Tr.s(R.string.pl_http, 503)) + "]", ph.save("playlist3", three), "kept for later, and said so"); g.open();
        same(mixed, g.shows(), "the others show"); same("", g.iTitle.text, "without a word about it in the guide"); check(!C.lastError(TV).isEmpty() && A.lastError(TV).isEmpty() && B.lastError(TV).isEmpty(), "only its own line in Settings says why");
        same("[]|[]|[" + C.name() + ": " + Tr.s(R.string.ps_err_pl_url) + "]|[]", ph.save("playlist3", "ftp://x"), "not a link"); same(three, C.url(TV), "the one that was there stays");
        same("[]|[]|[" + A.name() + ": " + Tr.s(R.string.ps_pl_failed, Tr.s(R.string.pl_http_not_found, 404)) + ", " + A.name() + ": " + Tr.s(R.string.ps_err_guide_with) + "]|[]", ph.save("playlist", base + "/none", "xmltv", base + "/g9.xml"), "a wrong link for the first, with a guide"); same(one + " " + base + "/g1.xml", A.url(TV) + " " + A.guideUrl(TV), "it stays as it was");
        CODE.remove(p3); SITE.put(p3, m3u("/own3.xml", "Three", "3.tv", "Films")); SITE.put("/own3.xml", xml("3.tv", "Third")); C.reload(TV); g.open(); String all3 = mixed + "; 5 playlist3:Three [Third]"; same(all3, g.shows(), "Reload now brings the third in");
        for (File f : TV.dir.listFiles()) check(f.getName().startsWith("playlist"), "only its own files: " + f.getName());
        same("[playlist2_channels.m3u, playlist2_guide.tsv, playlist3_channels.m3u, playlist3_guide.tsv, playlist_channels.m3u, playlist_guide.tsv]", files(), "each its own files");
        for (Map.Entry<String, ?> e : P.getAll().entrySet()) if (!e.getKey().matches("pl[23]?_(url|guide_url)")) check(!String.valueOf(e.getValue()).contains("secret"), "no login outside the link itself: " + e.getKey());

        // ---- a day later: each is fetched again, one after the other; one that's down keeps its channels
        for (Playlist p : Playlist.ALL) { old(p, "at"); old(p, "guide_at"); } asked(); MOST.set(0);
        CODE.put(p2, 500); SITE.put(p1, m3u("/own1.xml", "One", "one.tv", "News", "New", "new.tv", "News")); SITE.put("/own3.xml", xml("3.tv", "Today")); SITE.put("/own2.xml", xml("one.tv", "Fresh", "two.tv", "Fresh film"));
        g.open(); same("1 playlist:One [Morning, Noon]; 2 playlist:New; 3 playlist2:One [Fresh]; 4 playlist2:Two [Fresh film]; 5 playlist3:Three [Today]", g.shows(), "the second is down: its channels and guide stay, the others are fresh");
        same("[" + p1 + ", " + p2 + ", " + p3 + ", /g1.xml, /own2.xml, /own3.xml]", asked(), "first the channels, then the guides"); same(1, MOST.get(), "one download at a time"); check(!B.lastError(TV).isEmpty() && A.lastError(TV).isEmpty() && C.lastError(TV).isEmpty(), "Settings says it of the second only");
        g.open(); same("[]", asked(), "opened again: nothing to fetch, and the one that's down isn't bothered"); CODE.clear();
        // Reload now of one
        B.reload(TV); same("[" + p2 + ", /own2.xml]", asked(), "Reload now: only that one"); check(B.lastError(TV).isEmpty(), "and it's fine again");
        // Home: every list, but one guide at a time
        for (Playlist p : Playlist.ALL) { old(p, "at"); old(p, "guide_at"); }
        GuideActivity.onNow(TV); settle(); same(set("[" + p1, "/g1.xml", p2, p3 + "]"), set(asked().split(", ")), "Home: the lists, and one guide"); GuideActivity.onNow(TV); settle(); same("[/own2.xml]", asked(), "the next time the next guide"); GuideActivity.onNow(TV); settle(); same("[/own3.xml]", asked(), "and the next"); GuideActivity.onNow(TV); settle(); same("[]", asked(), "then it's all fresh");
        // the same round when the first can't be reached and has no saved copy: the others still come. Asked for twice before it began: one round, so one guide
        for (Playlist p : Playlist.ALL) { old(p, "at"); old(p, "guide_at"); } CODE.put(p1, 500); File kept = new File(TV.dir, "playlist_channels.m3u"), aside = new File(TV.dir, "aside"); check(kept.renameTo(aside), "its saved copy is gone");
        CountDownLatch gate = new CountDownLatch(1); Playlist.BG.execute(() -> { try { gate.await(20, TimeUnit.SECONDS); } catch (InterruptedException ignored) {} }); Playlist.refreshLater(TV); Playlist.refreshLater(TV); same("[]", asked(), "it doesn't keep Home waiting"); gate.countDown(); settle();
        same("[" + p1 + ", " + p2 + ", /own2.xml, " + p3 + "]", asked(), "Home: the first is down, the others come all the same, with one guide"); check(!A.lastError(TV).isEmpty() && B.lastError(TV).isEmpty() && C.lastError(TV).isEmpty(), "Settings says it of the first only");
        CODE.remove(p1); check(aside.renameTo(kept), "back again"); A.reload(TV); GuideActivity.onNow(TV); settle(); GuideActivity.onNow(TV); settle(); asked(); check(!A.due(TV) && !B.due(TV) && !C.due(TV), "all fresh again");
        // Home shows the channel you left, whichever playlist it's from; or a favourite; its name and guide from its own list
        P.edit().putString("guide_last", "playlist2:One").commit(); ln = GuideActivity.onNow(TV); same("playlist2:One Fresh 3", ln.chKey + " " + ln.program + " " + ln.lists.size(), "the second one's One, with its own programme"); check(!HomeActivity.liveNowGone(TV, ln), "it's there");
        P.edit().putString("guide_last", "be:vrt1").putStringSet("guide_fav", set("playlist3:Three", "playlist:One")).commit(); ln = GuideActivity.onNow(TV); same("playlist:One", ln.chKey, "else your first favourite"); P.edit().putStringSet("guide_fav", set("playlist3:Three")).commit(); ln = GuideActivity.onNow(TV); same("playlist3:Three Today", ln.chKey + " " + ln.program, "in any of them");
        settle(); asked();

        // ---- a backup: no link in the open, every one in the sealed part; and back
        JSONObject shared = new JSONObject(P.getAll()); shared.put("tmdb_key", "k"); JSONObject root = Backup.sealed(shared);
        check(!String.valueOf(root.get("shared")).contains("secret") && !String.valueOf(root.get("shared")).contains("127.0.0.1"), "no link in the readable part"); String box = String.valueOf(root.get("sealed")); check(box.contains("secret1") && box.contains("tmdb_key") && !box.contains("pl2_") && !box.contains("pl3_"), "the locked part holds what 1.9.2 knows: it calls anything else damaged"); String more = String.valueOf(root.get("sealedMore")); check(more.contains("secret2") && more.contains("secret3") && !more.contains("secret1") && !root.has("moreLinks"), "the later ones' links are locked too, in a part of their own");
        shared = new JSONObject(P.getAll()); root = new JSONObject().put("shared", shared); Backup.apart(root); check(shared.has("pl_url") && !String.valueOf(shared).contains("secret2") && !String.valueOf(shared).contains("secret3"), "with the links but not locked: 1.9.2 would keep the later ones as ordinary settings"); more = String.valueOf(root.get("moreLinks")); check(more.contains("secret2") && more.contains("secret3"), "so those are apart there too");
        Backup.take((JSONObject) root.get("moreLinks"), shared); Map<String, Object> back = new TreeMap<>(); for (Iterator<String> it = shared.keys(); it.hasNext(); ) { String k = it.next(); back.put(k, shared.get(k)); } same(new TreeMap<>(P.getAll()), back, "and back with the rest"); for (String bad : new String[] {"theme", "pl2_url"}) try { Backup.take(new JSONObject().put(bad, "x"), shared); check(false, "taken: " + bad); } catch (IllegalArgumentException e) { checks++; } try { Backup.take(null, shared); check(false, "no part at all"); } catch (IllegalArgumentException e) { checks++; }
        root = new JSONObject().put("shared", new JSONObject().put("theme", "x")); Backup.apart(root); same("{shared={theme=x}}", root.toString(), "no later playlist: nothing extra in the file"); root = Backup.sealed(new JSONObject().put("pl2_url", two)); check(!root.has("sealed") && root.has("sealedMore"), "only a second one: only its part");
        for (String k : new String[] {"pl_url", "pl2_url", "pl3_url", "pl_guide_url", "pl2_guide_url", "pl3_guide_url"}) check(Backup.Policy.isSecretKey(k), "a secret: " + k); for (String k : new String[] {"pl2_count", "plx_url", "pl2url", "theme", ""}) check(!Backup.Policy.isSecretKey(k), "not one: " + k);
        SharedPreferences other = new SharedPreferences(); other.edit().putString("pl_url", "mine").putString("pl2_url", "mine2").putString("pl3_url", "mine3").putString("theme", "x").putInt("pl2_count", 5).commit();
        Backup.restore(other, new JSONObject().put("pl2_url", "theirs")); same("{pl2_url=theirs, pl3_url=mine3, pl_url=mine}", other.getAll(), "put back: links the backup doesn't have stay on this TV; the rest is the backup's");
        other.edit().putString("pl_guide_url", "myguide").putString("pl2_guide_url", "myguide2").putString("pl3_guide_url", "myguide3").commit(); Backup.restore(other, new JSONObject().put("pl2_url", "new").put("pl3_url", "new3").put("pl3_guide_url", "newguide3"));
        same("{pl2_url=new, pl3_guide_url=newguide3, pl3_url=new3, pl_guide_url=myguide, pl_url=mine}", other.getAll(), "a playlist from the backup doesn't get the guide of the one that was here"); Backup.restore(other, new JSONObject().put("pl_url", "new")); same("{pl2_url=new, pl3_guide_url=newguide3, pl3_url=new3, pl_url=new}", other.getAll(), "nor does the first");

        // ---- removing the first while the others stay
        P.edit().putStringSet("guide_fav", set("playlist:One", "playlist2:One", "playlist3:Three", "be:vrt1")).putString("guide_last", "playlist:One").putString("guide_cat_playlist", "g:Films").commit(); Profiles.KID.edit().putStringSet("guide_fav", set("playlist:One", "playlist2:Two", "be:vrt1")).commit();
        String b0 = B.url(TV) + B.updatedAt(TV) + B.count(TV) + B.guideCount(TV); g.open(); ln = GuideActivity.onNow(TV); P.edit().putString("guide_last", "playlist2:Two").commit(); GuideActivity.LiveNow ln2 = GuideActivity.onNow(TV); P.edit().putString("guide_last", "playlist:One").commit(); settle();
        A.clear(TV); check(g.changed() && !g.goneNow(), "the guide loads again, and stays"); check(HomeActivity.liveNowGone(TV, ln), "Home lets go of a channel of the one removed"); same("playlist2:Two", ln2.chKey, "a channel of the second"); check(HomeActivity.liveNowGone(TV, ln2), "also when it's only among the others that are live"); ln2 = GuideActivity.onNow(TV); check(ln2.lists.size() == 2 && !HomeActivity.liveNowGone(TV, ln2), "read again: without it");
        same(b0, B.url(TV) + B.updatedAt(TV) + B.count(TV) + B.guideCount(TV), "nothing of the second changes"); same("false true true", A.configured(TV) + " " + B.configured(TV) + " " + C.configured(TV), "2 stays 2 and 3 stays 3"); same("playlist be g:Films", P.getString("guide_cc", "") + " " + P.getString("pl_prev_cc", "") + " " + P.getString("guide_cat_playlist", ""), "the guide stays on My playlist, on your category");
        same(set("playlist2:One", "playlist3:Three", "be:vrt1") + " " + set("playlist2:Two", "be:vrt1"), P.getStringSet("guide_fav", null) + " " + Profiles.KID.getStringSet("guide_fav", null), "only its own favourites go, in every profile"); same("gone", P.getString("guide_last", "gone"), "and the channel you left");
        same("[playlist2_channels.m3u, playlist2_guide.tsv, playlist3_channels.m3u, playlist3_guide.tsv]", files(), "and its files"); for (String k : P.getAll().keySet()) check(!k.startsWith("pl_") || k.equals("pl_prev_cc"), "nothing of it is left: " + k);
        g.open(); same("1 playlist2:One [Fresh]; 2 playlist2:Two [Fresh film]; 3 playlist3:Three [Today]", g.shows(), "what's left, numbered through"); same("[]", asked(), "nothing fetched for that"); check(Playlist.offered(Playlist.which(TV), 0), "a new one goes in the free place");
        P.edit().putString("guide_last", "playlist3:Three").commit(); B.clear(TV); same("playlist3:Three", P.getString("guide_last", ""), "the channel you left, of one that stays, is still known"); C.clear(TV);
        same("be none", P.getString("guide_cc", "") + " " + P.getString("pl_prev_cc", "none"), "the last one removed: the country from before"); check(g.goneNow(), "the guide leaves My playlist"); g.open(); same("none", g.row(), "and it's off the list"); same("[]", files(), "no file left"); for (String k : P.getAll().keySet()) check(!k.matches("pl\\d?_.*"), "no setting left: " + k);

        // ---- the first time, nothing saved: the second is quick, the first doesn't answer yet
        fresh(); SITE.put(p1, m3u(null, "One", "", "A")); SITE.put(p2, m3u(null, "Two", "", "A")); P.edit().putString("guide_cc", "be").commit(); A.saveUnchecked(TV, one); B.saveUnchecked(TV, two); same("playlist be", P.getString("guide_cc", "") + " " + P.getString("pl_prev_cc", ""), "the country is remembered once, not My playlist itself");
        HOLD.put(p1, new CountDownLatch(1)); CODE.put(p1, 500); g = new GuideActivity(); g.dir = TV.dir; g.start(); U.MAIN.run(); same("[playlist, playlist2]", g.busy(), "both still to come"); HOLD.remove(p1).countDown(); settle();
        same("1 playlist2:Two", g.shows(), "the one that works"); same("", g.iTitle.text, "no message over it"); same("[]", g.busy(), "nothing left to wait for");
        fresh(); CODE.put(p1, 500); CODE.put(p2, 500); A.saveUnchecked(TV, one); B.saveUnchecked(TV, two); g = new GuideActivity(); g.dir = TV.dir; g.open(); same(Tr.s(R.string.gd_playlist_failed_title), g.iTitle.text, "none of them: then it says so");
        // Home, with one that can't be reached at all: the others are kept fresh
        fresh(); CODE.put(p1, 500); A.saveUnchecked(TV, one); B.saveUnchecked(TV, two); SITE.put(p2, m3u("/own2.xml", "Two", "2", "A")); SITE.put("/own2.xml", xml("2", "On two")); asked(); GuideActivity.onNow(TV); settle(); check(asked().contains(p2), "the second is fetched, though the first can't be"); same("On two", GuideActivity.onNow(TV).program, "and Home shows it");
        // a list that comes in while another one is asked for does nothing
        fresh(); SITE.put(p1, m3u(null, "One", "", "A")); SITE.put(p2, m3u(null, "Two", "", "A")); A.saveUnchecked(TV, one); B.saveUnchecked(TV, two); HOLD.put(p1, new CountDownLatch(1)); g = new GuideActivity(); g.dir = TV.dir; g.start(); while (ASKED.isEmpty()) Thread.sleep(5); g.loadToken++; HOLD.remove(p1).countDown(); settle(); same(" 0", g.shows() + " " + g.sets, "you went to another country: nothing lands there"); same("[" + p1 + "]", asked(), "and the second isn't fetched for it");
        // removed while its download runs: it doesn't come back, and the other one's goes on
        fresh(); SITE.put(p1, m3u(null, "One", "", "A")); SITE.put(p2, m3u(null, "Two", "", "A")); A.saveUnchecked(TV, one); B.saveUnchecked(TV, two); HOLD.put(p1, new CountDownLatch(1)); g = new GuideActivity(); g.dir = TV.dir; g.start(); while (ASKED.isEmpty()) Thread.sleep(5); A.clear(TV); HOLD.remove(p1).countDown(); settle(); same("1 playlist2:Two", g.shows(), "only the second"); same("[playlist2_channels.m3u]", files(), "nothing saved of the one that's gone");

        // a backup is put back while a playlist rests because it couldn't be reached, and its guide too: they're tried at once
        fresh(); CODE.put(p1, 500); A.saveUnchecked(TV, one); g = new GuideActivity(); g.dir = TV.dir; g.open(); CODE.clear(); SITE.put(p1, m3u("/own1.xml", "One", "one.tv", "News")); g.open(); same("", g.shows(), "it rests");
        Backup.restore(P, new JSONObject().put("pl_url", one)); g.open(); same("1 playlist:One", g.shows(), "put back: its channels"); SITE.put("/own1.xml", xml("one.tv", "Back")); g.open(); same("1 playlist:One", g.shows(), "the guide rests"); Backup.restore(P, new JSONObject().put("pl_url", one)); g.open(); same("1 playlist:One [Back]", g.shows(), "put back: the guide too");
        // nothing saved and it fails: again after a minute, not after half an hour; with a list to look at it rests longer. The clock was ahead: not at all
        fresh(); CODE.put(p1, 500); A.saveUnchecked(TV, one); g = new GuideActivity(); g.dir = TV.dir; g.open(); same("[" + p1 + "]", asked(), "asked"); check(g.missed > 0, "and the guide knows it missed that"); check(Playlist.resting(), "it rests"); g.open(); same("[]", asked(), "not again at once");
        failed(A, "chFailAt", 61_000); failed(A, "guideFailAt", 0); g.missed = 0; g.open(); check(g.missed > 0, "also while its guide rests"); same("[" + p1 + "]", asked(), "the list"); failed(A, "guideFailAt", DAY);
        failed(A, "chFailAt", 61_000); CODE.clear(); SITE.put(p1, m3u("/own1.xml", "One", "one.tv", "News")); g.open(); same("1 playlist:One", g.shows(), "a minute later"); check(Playlist.resting(), "its guide failed"); failed(A, "guideFailAt", 1_790_000); asked(); g.open(); same("[]", asked(), "a guide: half an hour"); failed(A, "guideFailAt", 1_800_000); SITE.put("/own1.xml", xml("one.tv", "On")); g.open(); same("1 playlist:One [On]", g.shows(), "then again"); check(!Playlist.resting(), "all well");
        // and what doesn't get better by itself (it ended, or the link is wrong) isn't asked for every minute, nor does the guide load again for it
        fresh(); CODE.put(p1, 403); A.saveUnchecked(TV, one); g = new GuideActivity(); g.dir = TV.dir; g.open(); same("[" + p1 + "]", asked(), "asked once"); same(0, g.missed, "nothing to come back for"); failed(A, "chFailAt", 61_000); g.open(); same("[]", asked(), "a minute later: no"); same(0, g.missed, "still nothing"); failed(A, "chFailAt", 1_800_000); g.open(); same("[" + p1 + "]", asked(), "half an hour later");
        fresh(); CODE.put(p1, 403); A.saveUnchecked(TV, one); String why = ""; for (int i = 0; i < 2; i++) { String w = ""; try { A.channels(TV, true); } catch (Playlist.Failure f) { w = f.getMessage(); } check(!w.isEmpty() && (i == 0 || w.equals(why)), "it says why, also while it rests: " + w); why = w; } same("[" + p1 + "]", asked(), "asked once");
        // a full TV: what came in can't be saved, but it's there when you open Live TV again
        fresh(); check(new File(TV.dir, "playlist_channels.m3u").mkdir(), "nothing can be saved"); SITE.put(p1, m3u(null, "One", "", "A")); A.saveUnchecked(TV, one); g = new GuideActivity(); g.dir = TV.dir; g.open(); same("1 playlist:One", g.shows(), "its channels"); g = new GuideActivity(); g.dir = TV.dir; g.open(); same("1 playlist:One", g.shows(), "and again"); same("[" + p1 + "]", asked(), "downloaded once"); A.saveUnchecked(TV, two); CODE.put(p2, 500); g = new GuideActivity(); g.dir = TV.dir; g.open(); same("", g.shows(), "never another link's");
        fresh(); CODE.clear(); SITE.put(p1, m3u("/own1.xml", "One", "one.tv", "News")); SITE.put("/own1.xml", xml("one.tv", "On")); A.saveUnchecked(TV, one); g = new GuideActivity(); g.dir = TV.dir; g.open(); asked();
        old(A, "at"); CODE.put(p1, 500); g.open(); asked(); failed(A, "chFailAt", 61_000); g.open(); same("[]", asked(), "with a saved list: not every minute"); check(g.shows().startsWith("1 playlist:One"), "that one shows"); failed(A, "chFailAt", -DAY); CODE.clear(); g.open(); same("[" + p1 + "]", asked(), "failed tomorrow, says the clock: asked now");
        P.edit().putLong("pl_at", System.currentTimeMillis() + 300 * DAY).putLong("pl_guide_at", System.currentTimeMillis() + 300 * DAY).commit(); check(A.listDue(TV), "a list from next year isn't new"); g.open(); same("[" + p1 + ", /own1.xml]", asked(), "both again"); check(!A.due(TV), "and then they are");
        // a guide download that was cut short by the plug: once is no reason to wait, twice is
        java.lang.reflect.Field began = Playlist.class.getDeclaredField("STARTED"); began.setAccessible(true); long earlier = began.getLong(null) - 60_000; old(A, "guide_at"); P.edit().putLong("pl_guide_try", -earlier).commit(); g.open(); same("[/own1.xml]", asked(), "once"); check(!P.getAll().containsKey("pl_guide_try"), "it ended well");
        old(A, "guide_at"); P.edit().putLong("pl_guide_try", earlier).commit(); g.open(); same("[]", asked(), "twice: it rests"); P.edit().remove("pl_guide_try").commit();
        // and while the old one's download runs: that one failing says nothing about the new one
        fresh(); SITE.put(p2, m3u(null, "Two", "", "A")); A.saveUnchecked(TV, one); CODE.put(p1, 500); HOLD.put(p1, new CountDownLatch(1)); g = new GuideActivity(); g.dir = TV.dir; g.start(); while (ASKED.isEmpty()) Thread.sleep(5); Backup.restore(P, new JSONObject().put("pl_url", two)); HOLD.remove(p1).countDown(); settle(); g.open(); same("1 playlist:Two", g.shows(), "the backup's playlist");
        // Settings: Reload now, and the playlist is replaced or removed before it's done: nothing is said under the new one
        for (int how = 0; how < 3; how++) { fresh(); SITE.put(p1, m3u(null, "One", "", "A")); SITE.put(p2, m3u(null, "Two", "", "A")); A.saveUnchecked(TV, one); HOLD.put(p1, new CountDownLatch(1)); SettingsActivity s = new SettingsActivity(); s.dir = TV.dir; s.reloadPlaylist(A); while (ASKED.isEmpty()) Thread.sleep(5);
            if (how == 1) A.saveUnchecked(TV, two); else if (how == 2) A.clear(TV); HOLD.remove(p1).countDown(); settle(); same(how == 0 ? "1 []" : "0 []", s.plNote.size() + " " + s.plReloading, how == 0 ? "left alone: what came of it" : "nothing about the one from before"); }
        // the country list counts what's on screen, not what the list from before had
        fresh(); SITE.put(p1, m3u("/own1.xml", "One", "one.tv", "News")); SITE.put("/own1.xml", xml("one.tv", "On")); A.save(TV, one); g = new GuideActivity(); g.dir = TV.dir; g.open(); same("1 1", g.row(), "one, with a guide");
        SITE.put(p2, m3u("/own2.xml", "Two", "2", "A", "Deux", "3", "A")); SITE.put("/own2.xml", xml("2", "On two", "3", "On three")); A.save(TV, two); HOLD.put("/own2.xml", new CountDownLatch(1)); asked(); g.start(); while (!ASKED.contains("/own2.xml")) { U.MAIN.run(); Thread.sleep(5); } U.MAIN.run(); same("2 0", g.row(), "another list, its guide still on its way"); HOLD.remove("/own2.xml").countDown(); settle(); same("2 2", g.row(), "and there it is");
        // someone else's profile: the guide loads again when you're back in it, once; a country's channels don't
        check(!g.back(), "nothing changed"); Profiles.rev++; check(g.back(), "another profile: their favourites"); g.open(); check(!g.back(), "once"); Profiles.rev++; g.country = "be"; check(!g.back(), "a country has all its channels anyway"); g.country = Playlist.CC;

        // ---- together no more than one playlist may have
        same("[0, 0, 0]", Arrays.toString(PlaylistParser.share(new int[] {0, 0, 0}, 20000)), "nothing"); same("[20000, 0, 0]", Arrays.toString(PlaylistParser.share(new int[] {25000, 0, 0}, 20000)), "alone: all of it"); same("[100, 9950, 9950]", Arrays.toString(PlaylistParser.share(new int[] {100, 15000, 20000}, 20000)), "a short one whole, the long ones the rest"); same("[6666, 6667, 6667]", Arrays.toString(PlaylistParser.share(new int[] {20000, 20000, 20000}, 20000)), "three long ones: a third each");
        same("[9000, 5000, 6000]", Arrays.toString(PlaylistParser.share(new int[] {9000, 5000, 6000}, 20000)), "together they just fit: all of them");
        // programmes: a playlist by itself has room for 30 a channel; with a bigger one next to it, each gets what fits for both
        fresh(); String[] half = new String[30]; Arrays.fill(half, "x"); for (int i = 0; i < 2; i++) { int many = i == 0 ? 1000 : 3000; String[] l = new String[many * 3], x = new String[many * 2]; for (int k = 0; k < many; k++) { l[k * 3] = "Ch " + k; l[k * 3 + 1] = x[k * 2] = "c" + k; l[k * 3 + 2] = "G"; x[k * 2 + 1] = String.join(",", i == 0 ? half : Arrays.copyOf(half, 12)); } SITE.put("/mid" + i, m3u("/mid" + i + ".xml", l)); SITE.put("/mid" + i + ".xml", xml(x)); }
        A.saveUnchecked(TV, base + "/mid0"); g = new GuideActivity(); g.dir = TV.dir; g.open(); check(g.programmes() > 28000, "alone: about 30 each, " + g.programmes()); B.saveUnchecked(TV, base + "/mid1"); g.open(); check(g.programmes() <= PlaylistParser.MAX_PROGS && g.programmes() > 35000, "with the second: both within the limit, " + g.programmes()); g.open(); check(g.programmes() <= PlaylistParser.MAX_PROGS, "and from what's saved: " + g.programmes());
        fresh(); int[] n = {15000, 300, 12000}; for (int i = 0; i < 3; i++) { String[] l = new String[n[i] * 3]; StringBuilder x = new StringBuilder("<tv>"); long t = System.currentTimeMillis() - 600_000; String[] slot = new String[7]; for (int k = 0; k < 7; k++) slot[k] = "start=\"" + at(t + k * 3600_000L) + "\" stop=\"" + at(t + (k + 1) * 3600_000L) + "\"";
            for (int k = 0; k < n[i]; k++) { l[k * 3] = "Ch " + k; l[k * 3 + 1] = "c" + k; l[k * 3 + 2] = "G" + k % 40; x.append("<channel id=\"c" + k + "\"/>"); } for (int k = 0; k < n[i]; k++) for (int h = 0; h < 7; h++) x.append("<programme " + slot[h] + " channel=\"c" + k + "\"><title>P" + i + "</title></programme>");
            SITE.put("/big" + i, m3u("/big" + i + ".xml", l)); SITE.put("/big" + i + ".xml", x.append("</tv>").toString()); Playlist.ALL[i].saveUnchecked(TV, base + "/big" + i); }
        long t0 = System.nanoTime(); g = new GuideActivity(); g.dir = TV.dir; g.open(); long ms = (System.nanoTime() - t0) / 1_000_000; int[] shown = new int[3]; for (GuideActivity.Ch c : g.all) shown[Playlist.of(c.cc).n - 1]++; same("20000 [9850, 300, 9850]", g.all.size() + " " + Arrays.toString(shown), "27,300 channels: 20,000 show, a fair share of each"); same("20000", g.row().split(" ")[0], "and the country list says so");
        check(g.programmes() <= PlaylistParser.MAX_PROGS && g.programmes() > 20000, "programmes for all of them together: " + g.programmes()); same(20000, g.all.get(19999).num, "numbered to the end"); int bare = 0; for (GuideActivity.Ch c : g.all) if (c.progs.isEmpty()) bare++; same(0, bare, "and every one has what's on");
        for (GuideActivity.Ch c : g.all) check(c.progs.get(0).t.equals("P" + (Playlist.of(c.cc).n - 1)), "each its own guide: " + c.key()); Set<String> keys = new HashSet<>(); for (GuideActivity.Ch c : g.all) keys.add(c.key()); same(20000, keys.size(), "no two channels share a key");
        g.open(); check(g.programmes() <= PlaylistParser.MAX_PROGS, "opened again, from what's saved: " + g.programmes()); same(20000, g.all.size(), "the same number");
        // your favourites and the channel you left show, wherever they are in the list; the guide and Home agree
        P.edit().putString("guide_last", "playlist:Ch 14990").putStringSet("guide_fav", set("playlist:Ch 14000", "playlist3:Ch 11999", "playlist2:Ch 5", "be:vrt1")).commit(); g.open(); keys.clear(); shown = new int[3]; for (GuideActivity.Ch c : g.all) { keys.add(c.key()); shown[Playlist.of(c.cc).n - 1]++; }
        same("20000 [9850, 300, 9850]", g.all.size() + " " + Arrays.toString(shown), "still as many of each"); check(keys.containsAll(set("playlist:Ch 14990", "playlist:Ch 14000", "playlist3:Ch 11999", "playlist2:Ch 5")), "all of yours are there"); check(keys.contains("playlist:Ch 9847") && !keys.contains("playlist:Ch 9848") && keys.contains("playlist3:Ch 9848") && !keys.contains("playlist3:Ch 9849"), "in the place of the last others"); same("playlist:Ch 14990", g.all.get(9849).key(), "in the list's own order");
        ln = GuideActivity.onNow(TV); same("playlist:Ch 14990", ln.chKey, "Home shows the one you left"); check(keys.contains(ln.chKey), "and the guide has it"); settle();
        same("20000 20000", g.row(), "the country list on My playlist"); GuideActivity away = new GuideActivity(); away.dir = TV.dir; away.country = "be"; same("20000 20000", away.row(), "and from a country: never more with a guide than there are");
        // you watched another one since, and OK on Home still asks for the one from before
        P.edit().putString("guide_last", "playlist:Ch 3").commit(); g = new GuideActivity(); g.dir = TV.dir; g.pendingCh = "playlist:Ch 14990"; g.open(); same("20000 playlist:Ch 14990", g.all.size() + " " + g.all.get(9849).key(), "what Home asks for is there"); P.edit().putString("guide_last", "playlist:Ch 14990").commit();
        // too many to keep in memory: read once to show them, not again to find there's nothing new
        PlaylistParser.reads = 0; asked(); g.open(); check(PlaylistParser.reads <= 3, "the guide opens: each list read once, not " + PlaylistParser.reads); PlaylistParser.reads = 0; GuideActivity.onNow(TV); settle(); check(PlaylistParser.reads <= 3, "Home: the same, not " + PlaylistParser.reads); same("[]", asked(), "nothing fetched");
        for (Playlist p : Playlist.ALL) old(p, "guide_at"); PlaylistParser.reads = 0; g.open(); check(PlaylistParser.reads <= 6, "only the guides are a day old: each list read to show it and once for its guide, not " + PlaylistParser.reads); same("[/big0.xml, /big1.xml, /big2.xml]", asked(), "the guides are fetched");
        // another profile has favourites far down the list: they're there when you're back
        Profiles.rev++; P.edit().putStringSet("guide_fav", set("playlist3:Ch 11990")).commit(); check(g.back(), "another profile"); g.open(); keys.clear(); for (GuideActivity.Ch c : g.all) keys.add(c.key()); check(keys.contains("playlist3:Ch 11990"), "their favourite"); P.edit().putStringSet("guide_fav", set("playlist:Ch 14000", "playlist3:Ch 11999", "playlist2:Ch 5", "be:vrt1")).commit(); g.open(); asked();
        // Home reads a big list and has its guide fetched: not both at once
        Playlist.restored(); old(A, "guide_at"); P.edit().remove("pl2_url").remove("pl3_url").commit(); String l2 = base + "/big1", l3 = base + "/big2"; PlaylistParser.reads = 0; GuideActivity.onNow(TV); settle(); same("1 [/big0.xml]", PlaylistParser.reads + " " + asked(), "the list is read once for both"); P.edit().putString("pl2_url", l2).putString("pl3_url", l3).commit();
        // the second and third lose their saved copy and can't be reached: the first has all the room
        for (int i = 1; i < 3; i++) { new File(TV.dir, Playlist.ALL[i].cc + "_channels.m3u").delete(); CODE.put("/big" + i, 500); } g.open(); shown = new int[3]; for (GuideActivity.Ch c : g.all) shown[Playlist.of(c.cc).n - 1]++; same("[15000, 0, 0]", Arrays.toString(shown), "all of the first one's channels"); CODE.clear(); P.edit().putString("guide_last", "").commit();
        // Home fetches a list's guide while you open the guide: it lands there too, though by then nothing is due
        fresh(); SITE.put(p1, m3u("/own1.xml", "One", "one.tv", "News")); SITE.put("/own1.xml", xml("one.tv", "Just in")); A.save(TV, one); CountDownLatch wait = new CountDownLatch(1); HOLD.put("/own1.xml", wait); asked(); GuideActivity.onNow(TV); while (ASKED.isEmpty()) Thread.sleep(5); g = new GuideActivity(); g.dir = TV.dir; g.start(); U.MAIN.run(); same("1 playlist:One", g.shows(), "no guide yet"); HOLD.clear(); wait.countDown(); settle(); same("1 playlist:One [Just in]", g.shows(), "there it is"); same("[/own1.xml]", asked(), "fetched once");
        // a list that comes in again and names another guide: that one is fetched, though the old one isn't a day old
        old(A, "at"); SITE.put(p1, m3u("/new1.xml", "One", "one.tv", "News")); SITE.put("/new1.xml", xml("one.tv", "Elsewhere")); g.open(); same("1 playlist:One [Elsewhere]", g.shows(), "the new guide"); same("[" + p1 + ", /new1.xml]", asked(), "the list and that guide"); check(!A.due(TV), "and then there's nothing due");
        // a list without a guide isn't read over and over to find that out; one whose guide just failed rests
        old(A, "at"); old(A, "guide_at"); SITE.put(p1, m3u(null, "One", "one.tv", "News")); g.open(); check(!A.due(TV), "no guide: nothing due"); g = new GuideActivity(); g.dir = TV.dir; g.open(); same("[] [] []", g.busy() + " " + g.drawn + " " + g.told, "and with nothing to do the screen is drawn again: no guide, not still loading"); SITE.put(p2, m3u("/none.xml", "Two", "", "A")); B.save(TV, two); check(B.due(TV), "its guide is still to come"); g.open(); check(!B.due(TV), "it can't be had: not right away again"); check(!C.due(TV), "no playlist: nothing"); SITE.put("/own9.xml", xml("one.tv", "By hand")); new Phone(TV).save("xmltv", base + "/own9.xml"); check(A.due(TV), "a guide link of your own: there is one to fetch now"); g.open(); check(g.shows().startsWith("1 playlist:One [By hand]"), "and it's fetched"); check(!A.due(TV), "once");
        // a big one alone shows whole; when a second big one comes in, yours stay among what's left of it. And Home shows nothing that the guide hasn't
        fresh(); for (int i = 0; i < 2; i++) { String[] l = new String[n[i * 2] * 3]; for (int k = 0; k < n[i * 2]; k++) { l[k * 3] = "Ch " + k; l[k * 3 + 1] = "c" + k; l[k * 3 + 2] = "G"; } SITE.put(i == 0 ? "/big0" : "/big2", m3u(i == 0 ? "/far.xml" : null, l)); } SITE.put("/far.xml", xml("c14500", "Far down"));
        A.save(TV, base + "/big0"); g = new GuideActivity(); g.dir = TV.dir; g.open(); same(15000, g.all.size(), "alone: all of it"); ln = GuideActivity.onNow(TV); same("playlist:Ch 14500 Far down", ln.chKey + " " + ln.program, "on Home too"); P.edit().putString("guide_last", "playlist:Ch 14990").commit(); B.saveUnchecked(TV, base + "/big2"); g.open(); keys.clear(); for (GuideActivity.Ch c : g.all) keys.add(c.key());
        check(g.all.size() == 20000 && keys.contains("playlist:Ch 14990") && !keys.contains("playlist:Ch 14500"), "the second came in meanwhile: the one you left is still there"); same("20000 0", g.row(), "the only one with a guide isn't on screen, so none has one"); same(null, GuideActivity.onNow(TV), "the only one with a guide isn't: nothing on Home, or OK would lead nowhere"); P.edit().putStringSet("guide_fav", set("playlist:Ch 14500")).commit(); same("playlist:Ch 14500", GuideActivity.onNow(TV).chKey, "a favourite: it is"); settle();
        System.out.println("three big lists and guides: " + ms + " ms the first time (on this computer)");
        fresh();
    }
}
'''.replace("//PRUNE", prune).replace("//PAGE", page).replace("//SECRET", secret).replace("//SEALING", sealing).replace("//KEEPING", keeping).replace("//RESTORED", settled).replace("//RELOAD", reload_now).replace("//GONE", "        " + gone.replace("(this)", "(c)")).replace("//FIELDS", fields).replace("//PARTS", parts).replace("//BEGIN", begin)

java = os.environ.get("JAVA_HOME")
tool = lambda n: str(Path(java) / "bin" / n) if java else shutil.which(n) or "/opt/homebrew/opt/openjdk@17/bin/" + n
with tempfile.TemporaryDirectory() as d:
    names = []
    for name, text in FILES.items():
        f = Path(d) / "src" / name
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_text(text, encoding="utf-8")
        names.append(str(f))
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", d + "/out", *names], check=True)
    sys.exit(subprocess.run([tool("java"), "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Xmx400m", "-cp", d + "/out", "com.vesper.home.PlaylistsProbe", d + "/cache"]).returncode)
