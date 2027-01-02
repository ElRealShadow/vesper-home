"""Nuvio Connect (1.10): the app's own code against a pretend Nuvio and a pretend TMDB on this computer.

NuvioAccount.java, NuvioConnect.java, Streaming.java, LastLists.java, Profiles.java, Apps.java, Nuvio.java, HomeActivity.java
and ForYou.java run as they are, over real connections; only the two addresses are changed. The TV's own list, the saved settings, the
clock and the place the key is kept are small stand-ins. The answers are written down from Nuvio's page for other apps
(nuvio.tv/docs/server-api, v1.3, read on 28 December 2026). The add-ons are small ones, on this computer too. What it can't tell: whether Nuvio really answers like its page
says, and what its app does with the start it gets. No account, name or key in here is real.
"""
from pathlib import Path
import re
import socket
import subprocess
import sys
import tempfile

here = Path(__file__).resolve()
last = (here.parent / "last_lists_probe.py").read_text(encoding="utf-8")
base = {"__file__": str(here), "__name__": "stand-ins"}
exec(last.split('PROBE = r"""')[0], base)
FAKE, src, classes, jar, os, shutil = (base[k] for k in ("FAKE", "src", "classes", "jar", "os", "shutil"))
PREFS = last.split("/** The saved settings of one file. */")[1].split("// ---- the TV's Continue watching list")[0]
saved = PREFS.replace("for (Runnable r : l) r.run(); return true; }", "for (Runnable r : l) r.run(); return written(); }").replace("        public Editor edit()", """        Map<String, Object> disk = new TreeMap<>(); // what's there after a restart
        boolean written() { if (writing != null) { Runnable w = writing; writing = null; w.run(); } if (stuck) return false; disk = new TreeMap<>(m); return true; }
        void restart() { m.clear(); m.putAll(disk); }
        public Editor edit()""")
if saved.count("written()") != 2:
    sys.exit("FAILED: the stand-in for the saved settings isn't as it was")
PREFS = saved
lists = (here.parent / "collections_probe.py").read_text(encoding="utf-8")
exec(lists[lists.index("JSON = {"):].split("\n}\n")[0] + "\n}\n", base)
JSON = base["JSON"]


def put(text, after, more):
    if text.count(after) != 1:
        sys.exit("FAILED: the stand-in isn't as it was: " + after)
    return text.replace(after, after + "\n" + more)


JSON["JSONObject"] = put(JSON["JSONObject"], "    public Object opt(String k) { return m.get(k); }", """    public Iterator<String> keys() { return new ArrayList<>(m.keySet()).iterator(); } public boolean isNull(String k) { Object o = m.get(k); return o == null || o == NULL; } public boolean has(String k) { return m.containsKey(k); }
    public long optLong(String k) { return optLong(k, 0); } public long optLong(String k, long d) { Object o = m.get(k); return o instanceof Number ? ((Number) o).longValue() : d; }
    public int optInt(String k) { return optInt(k, 0); } public double optDouble(String k, double d) { Object o = m.get(k); return o instanceof Number ? ((Number) o).doubleValue() : d; }
    public boolean optBoolean(String k) { return optBoolean(k, false); } public boolean optBoolean(String k, boolean d) { Object o = m.get(k); return o instanceof Boolean ? (Boolean) o : d; } public JSONObject put(String k, long v) { m.put(k, v); return this; } public JSONObject put(String k, double v) { m.put(k, v); return this; } public JSONObject put(String k, boolean v) { m.put(k, v); return this; }""")
JSON["JSONArray"] = put(JSON["JSONArray"], "    public JSONArray() {}", """    public JSONArray(Collection<?> c) { l.addAll(c); }
    public int optInt(int i) { Object o = opt(i); return o instanceof Number ? ((Number) o).intValue() : 0; }""")

FAKE["android/content/Context.java"] = FAKE["android/content/Context.java"].replace("    public java.io.File getNoBackupFilesDir() { return new java.io.File(\"/nowhere\"); }\n", "").replace("public java.io.File getFilesDir()", """public java.io.File getNoBackupFilesDir() { return com.vesper.home.Probe.dir("own"); } public java.io.File getCacheDir() { return com.vesper.home.Probe.dir("cache"); }
    public boolean deleteSharedPreferences(String n) { if (com.vesper.home.Probe.sealed) return false; files.remove(n); return true; }
    public java.io.File getFilesDir()""").replace('new java.io.File("/nowhere")', 'com.vesper.home.Probe.dir("files")')
FAKE["android/os/Handler.java"] = """package android.os;
public class Handler { public Handler() {} public Handler(Looper l) {} public final boolean post(Runnable r) { com.vesper.home.Probe.main.add(r); return true; } public final boolean postDelayed(Runnable r, long ms) { return true; } public final void removeCallbacks(Runnable r) { com.vesper.home.Probe.main.removeIf(x -> x == r); } }
"""
FAKE["android/os/SystemClock.java"] = "package android.os;\npublic class SystemClock { public static long uptimeMillis() { return com.vesper.home.Probe.up; } public static long elapsedRealtime() { return com.vesper.home.Probe.up; } }\n"
FAKE["android/util/Log.java"] = "package android.util;\npublic class Log { public static int w(String a, String b, Throwable t) { com.vesper.home.Probe.logged.add(b + \" \" + t); return 0; } public static int w(String a, String b) { com.vesper.home.Probe.logged.add(b); return 0; } public static int i(String a, String b) { return 0; } public static int d(String a, String b) { return 0; } }\n"
FAKE["android/util/AtomicFile.java"] = """package android.util;
import java.io.*;
import java.nio.file.*;
public class AtomicFile {
    final File f; public AtomicFile(File f) { this.f = f; }
    File next() { return new File(f + ".new"); }
    /** The TV is too busy to open it (it just started). */ public static boolean busy; public byte[] readFully() throws IOException { if (busy) throw new IOException("busy"); if (!f.exists()) throw new FileNotFoundException(); return Files.readAllBytes(f.toPath()); } public void delete() { f.delete(); next().delete(); }
    public FileOutputStream startWrite() throws IOException { if (com.vesper.home.Probe.full) throw new IOException("full"); return new FileOutputStream(next()); }
    public void finishWrite(FileOutputStream o) { try { o.close(); Files.move(next().toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING); } catch (IOException e) { throw new RuntimeException(e); } }
    public void failWrite(FileOutputStream o) { try { o.close(); } catch (IOException e) {} next().delete(); }
}
"""
FAKE["android/security/keystore/KeyProperties.java"] = "package android.security.keystore;\npublic class KeyProperties { public static final int PURPOSE_ENCRYPT = 1, PURPOSE_DECRYPT = 2; public static final String BLOCK_MODE_GCM = \"GCM\", ENCRYPTION_PADDING_NONE = \"NoPadding\"; }\n"
FAKE["android/security/keystore/KeyGenParameterSpec.java"] = """package android.security.keystore;
public class KeyGenParameterSpec implements java.security.spec.AlgorithmParameterSpec {
    public final String name; KeyGenParameterSpec(String n) { name = n; }
    public static class Builder { final String n; public Builder(String n, int p) { this.n = n; } public Builder setBlockModes(String... m) { return this; } public Builder setEncryptionPaddings(String... p) { return this; } public KeyGenParameterSpec build() { return new KeyGenParameterSpec(n); } }
}
"""
FAKE["android/content/Intent.java"] = FAKE["android/content/Intent.java"].replace("public int flags;", """public static final String ACTION_VIEW = "view"; public final java.util.Map<String, Object> extras = new java.util.TreeMap<>();
    public Intent putExtra(String k, String v) { extras.put(k, v); return this; } public Intent putExtra(String k, int v) { extras.put(k, v); return this; } public String getStringExtra(String k) { Object o = extras.get(k); return o instanceof String ? (String) o : null; }
    public int flags;""")
FAKE["android/content/pm/ActivityInfo.java"] = "package android.content.pm;\npublic class ActivityInfo { public String name = \"com.nuvio.tv.MainActivity\"; }\n"
FAKE["android/content/pm/ResolveInfo.java"] = "package android.content.pm;\npublic class ResolveInfo { public ActivityInfo activityInfo = new ActivityInfo(); }\n"
FAKE["android/content/pm/PackageInfo.java"] = "package android.content.pm;\npublic class PackageInfo { public String versionName = \"1.4.0\"; }\n"
FAKE["android/content/pm/PackageManager.java"] = FAKE["android/content/pm/PackageManager.java"].replace("public final Set<String> has", """public static final int MATCH_DEFAULT_ONLY = 1; public ResolveInfo resolveActivity(android.content.Intent i, int f) { return has.contains(i.getPackage()) ? new ResolveInfo() : null; }
    public final Set<String> has""")
FAKE["android/net/Uri.java"] = "package android.net;\npublic class Uri { final String s; Uri(String s) { this.s = s; } public static Uri parse(String s) { return new Uri(s); } public static String encode(String s) { return s; } public String toString() { return s; } }\n"

PROBE = r"""package com.vesper.home;
import android.content.*;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class Probe {
    /** The saved settings of one file. */""" + PREFS + r"""
    static final String NUVIO = "com.nuvio.tv", OTHER = "org.jellyfin.androidtv", MAIL = "someone@example.com", WORD = "not-a-real-password";
    static final long MIN = 60_000L, DAY = 86_400_000L, NOW = System.currentTimeMillis();
    public static long up = 1_000_000;
    public static boolean full, stuck, sealed; // no room for a file; or for the saved settings; or they can't be thrown away either
    public static final List<Runnable> main = Collections.synchronizedList(new ArrayList<Runnable>());
    public static final List<String> logged = Collections.synchronizedList(new ArrayList<String>());
    static File work; static int homes;
    public static File dir(String n) { File f = new File(work, homes + "/" + n); f.mkdirs(); return f; }

    // ---------------------------------------------------------------- where Android keeps a key
    static final Map<String, Key> KEYS = new HashMap<>(); static java.util.function.Consumer<String> atKeys = a -> { };
    static boolean keyless; // a TV whose key store doesn't work
    public static class Store extends KeyStoreSpi {
        public Key engineGetKey(String a, char[] p) { atKeys.accept(a); return KEYS.get(a); } public void engineDeleteEntry(String a) { atKeys.accept(a); KEYS.remove(a); } public void engineLoad(InputStream i, char[] p) throws IOException { if (keyless) throw new IOException("no keys here"); }
        public java.security.cert.Certificate[] engineGetCertificateChain(String a) { return null; } public java.security.cert.Certificate engineGetCertificate(String a) { return null; } public Date engineGetCreationDate(String a) { return null; }
        public void engineSetKeyEntry(String a, Key k, char[] p, java.security.cert.Certificate[] c) {} public void engineSetKeyEntry(String a, byte[] k, java.security.cert.Certificate[] c) {} public void engineSetCertificateEntry(String a, java.security.cert.Certificate c) {}
        public Enumeration<String> engineAliases() { return Collections.enumeration(KEYS.keySet()); } public boolean engineContainsAlias(String a) { return KEYS.containsKey(a); } public int engineSize() { return KEYS.size(); } public boolean engineIsKeyEntry(String a) { return true; }
        public boolean engineIsCertificateEntry(String a) { return false; } public String engineGetCertificateAlias(java.security.cert.Certificate c) { return null; } public void engineStore(OutputStream o, char[] p) {}
    }
    public static class Maker extends javax.crypto.KeyGeneratorSpi {
        String name; protected void engineInit(SecureRandom r) {} protected void engineInit(int n, SecureRandom r) {} protected void engineInit(java.security.spec.AlgorithmParameterSpec s, SecureRandom r) { name = ((android.security.keystore.KeyGenParameterSpec) s).name; }
        protected javax.crypto.SecretKey engineGenerateKey() { byte[] b = new byte[32]; new SecureRandom().nextBytes(b); javax.crypto.SecretKey k = new javax.crypto.spec.SecretKeySpec(b, "AES"); KEYS.put(name, k); return k; }
    }
    static class Android extends Provider { Android() { super("AndroidKeyStore", 1.0, "a stand-in"); put("KeyStore.AndroidKeyStore", Store.class.getName()); put("KeyGenerator.AES", Maker.class.getName()); } }

    // ---------------------------------------------------------------- the pretend Nuvio, as its page describes it
    static final Map<String, String> people = new LinkedHashMap<>(); // a profile's number -> place|name|pin
    static final Map<Integer, List<String>> places = new HashMap<>(), history = new HashMap<>(); // JSON, newest first
    static final Map<Integer, Integer> cursors = new HashMap<>();
    static final List<String> asked = Collections.synchronizedList(new ArrayList<String>());
    static final List<String> wrong = Collections.synchronizedList(new ArrayList<String>());
    static String access, refresh, account = "acc-1"; static int passes, seconds = 3600, down, sayWhenRenewing; static String retry; static String because = "";
    static final Map<Integer, Integer> finished = new HashMap<>(); static boolean cut, moved;
    static final Map<String, Runnable> during = new ConcurrentHashMap<>(); // happens while Nuvio answers that

    static void nuvio(HttpExchange x) throws IOException {
        if (x.getRequestURI().getPath().startsWith("/addon/")) { String its = x.getRequestURI().getPath().substring(7); addonAsked.add(its); Runnable slow = whileSlow; whileSlow = null; if (slow != null) slow.run(); if (x.getRequestHeaders().getFirst("Authorization") != null || x.getRequestHeaders().getFirst("apikey") != null) wrong.add("Nuvio's pass to an add-on"); say(x, manifests.containsKey(its) ? 200 : 503, manifests.getOrDefault(its, "")); return; }
        if (x.getRequestMethod().equals("GET")) { table(x); return; }
        String path = x.getRequestURI().toString(), body = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8), what = path.substring(path.lastIndexOf('/') + 1);
        asked.add(what + (body.equals("{}") ? "" : " " + body));
        if (!x.getRequestMethod().equals("POST") || !"application/json".equals(x.getRequestHeaders().getFirst("Content-Type")) || x.getRequestHeaders().getFirst("apikey") == null) wrong.add("not the way its page says: " + path);
        if (path.contains(WORD) || path.contains("someone")) wrong.add("in the address: " + path);
        Runnable r = during.remove(what); if (r != null) r.run();
        if (cut) return; // the line breaks: no answer at all
        if (moved) { x.getResponseHeaders().add("Location", "/v/elsewhere"); say(x, 302, ""); return; }
        if (down != 0) { if (retry != null) x.getResponseHeaders().set("Retry-After", retry); say(x, down, "{\"message\":\"no\"}"); return; }
        try {
            JSONObject o = new JSONObject(body);
            if (what.equals("token?grant_type=password")) {
                if (!o.optString("password").equals(WORD)) { say(x, 400, "{\"code\":400,\"error_code\":\"invalid_credentials\",\"msg\":\"Invalid login credentials\"}"); return; }
                pass(x); return;
            }
            if (what.equals("token?grant_type=refresh_token")) {
                if (sayWhenRenewing != 0) { say(x, sayWhenRenewing, "{\"error_code\":\"" + because + "\"}"); return; }
                if (!o.optString("refresh_token").equals(refresh)) { say(x, 400, "{\"error_code\":\"refresh_token_already_used\"}"); return; }
                pass(x); return;
            }
            if (!("Bearer " + access).equals(x.getRequestHeaders().getFirst("Authorization"))) { say(x, 401, "{\"code\":\"PGRST301\",\"message\":\"JWT expired\"}"); return; }
            int at = o.optInt("p_profile_id", -1);
            if (what.equals("sync_pull_profiles")) {
                List<String> l = new ArrayList<>();
                for (Map.Entry<String, String> e : people.entrySet()) { String[] f = e.getValue().split("\\|"); l.add("{\"id\":\"" + e.getKey() + "\",\"user_id\":\"" + account + "\",\"profile_index\":" + f[0] + ",\"name\":\"" + f[1] + "\",\"avatar_color_hex\":\"#1E88E5\",\"avatar_id\":null,\"uses_primary_addons\":" + shares.contains(e.getKey()) + ",\"pin_enabled\":" + (f.length > 2) + "}"); }
                say(x, 200, "[" + String.join(",", l) + "]"); return;
            }
            if (at < 1) { wrong.add("without a place: " + what); say(x, 400, "{}"); return; }
            if (what.endsWith("_delta_cursor")) { Map<Integer, Integer> m = what.contains("watched_items") ? finished : cursors; say(x, 200, m.containsKey(at) ? "" + m.get(at) : "null"); return; }
            boolean progress = what.equals("sync_pull_watch_progress");
            List<String> all = (progress ? places : history).getOrDefault(at, new ArrayList<>()), out = new ArrayList<>();
            int size = progress ? o.optInt("p_limit") : o.optInt("p_page_size"), page = progress ? 1 : o.optInt("p_page");
            for (String s : all) if (!progress || new JSONObject(s).optLong("last_watched") >= o.optLong("p_since_last_watched")) out.add(s);
            say(x, 200, "[" + String.join(",", out.subList(Math.min(out.size(), (page - 1) * size), Math.min(out.size(), page * size))) + "]");
        } catch (JSONException e) { wrong.add("" + e); say(x, 400, "{}"); }
    }
    // the add-ons at a place: "name|on"; what they say themselves; and who uses the first place's
    static final Map<Integer, List<String>> addons = new HashMap<>(); static final Map<String, String> manifests = new HashMap<>(); static final Set<String> shares = new HashSet<>(); static volatile Runnable whileSlow; static final List<String> addonAsked = Collections.synchronizedList(new ArrayList<String>()); static String host;
    /** One of its lists, only read: GET /rest/v1/addons?select=...&profile_id=eq.1 */
    static void table(HttpExchange x) throws IOException {
        String q = x.getRequestURI().toString(); asked.add("GET " + q.substring(q.lastIndexOf('/') + 1)); Runnable r = during.remove("addons"); if (r != null) r.run();
        if (!q.startsWith("/rest/v1/addons?") || !q.contains("order=sort_order") || !q.contains("profile_id=eq.") || x.getRequestHeaders().getFirst("apikey") == null) wrong.add("not the way its page says: " + q);
        if (down != 0) { say(x, down, "{}"); return; }
        if (!("Bearer " + access).equals(x.getRequestHeaders().getFirst("Authorization"))) { say(x, 401, "{\"code\":\"PGRST301\"}"); return; }
        List<String> l = new ArrayList<>(); for (String s : addons.getOrDefault(Integer.parseInt(q.substring(q.indexOf("eq.") + 3)), new ArrayList<>())) { String[] f = s.split("\\|"); l.add("{\"url\":\"" + (f[0].contains("://") ? f[0] : host + f[0]) + "\",\"enabled\":" + f[1] + "}"); }
        say(x, 200, "[" + String.join(",", l) + "]");
    }
    static void pass(HttpExchange x) throws IOException {
        passes++; access = "pass-" + passes; refresh = "again-" + passes;
        say(x, 200, "{\"access_token\":\"" + access + "\",\"token_type\":\"bearer\",\"expires_in\":" + seconds + ",\"refresh_token\":\"" + refresh + "\",\"user\":{\"id\":\"" + account + "\",\"email\":\"" + MAIL + "\"}}");
    }
    static void say(HttpExchange x, int code, String s) throws IOException { byte[] b = s.getBytes(StandardCharsets.UTF_8); x.sendResponseHeaders(code, b.length); try (OutputStream o = x.getResponseBody()) { o.write(b); } }
    static void sort(List<String> l, String by) { l.sort((a, b) -> { try { return Long.compare(new JSONObject(b).optLong(by), new JSONObject(a).optLong(by)); } catch (JSONException e) { throw new RuntimeException(e); } }); }
    static String ids(String id, int s, int e) { return "\"content_id\":\"" + id + "\",\"content_type\":\"" + (s == 0 && e == 0 ? "movie" : "series") + "\",\"season\":" + (s == 0 && e == 0 ? "null" : s) + ",\"episode\":" + (s == 0 && e == 0 ? "null" : e); }
    /** Watched up to {@code share} of an hour, so long ago. */
    static void watch(int place, String id, int s, int e, double share, long ago) {
        List<String> l = places.computeIfAbsent(place, k -> new ArrayList<>());
        l.removeIf(o -> o.contains(ids(id, s, e)));
        l.add("{" + ids(id, s, e) + ",\"video_id\":\"" + id + (s == 0 ? "" : ":" + s + ":" + e) + "\",\"progress_key\":\"k\",\"position\":" + (long) (share * 60 * MIN) + ",\"duration\":" + 60 * MIN + ",\"last_watched\":" + (NOW - ago) + "}");
        sort(l, "last_watched");
        if (share >= 0.9) finish(place, id, s, e, ago);
        cursors.merge(place, 1, Integer::sum);
    }
    static void finish(int place, String id, int s, int e, long ago) {
        List<String> l = history.computeIfAbsent(place, k -> new ArrayList<>());
        l.add("{" + ids(id, s, e) + ",\"title\":\"x\",\"watched_at\":" + (NOW - ago) + "}");
        sort(l, "watched_at");
        finished.merge(place, 1, Integer::sum);
    }

    // ---------------------------------------------------------------- the pretend TMDB
    static final Map<String, String> tmdb = new HashMap<>(); static boolean tmdbDown; static int tmdbAsked; static long tmdbTakes; static Runnable writing; // happens while something is being written down
    static Runnable meanwhile; // happens while an answer is on its way
    static void tmdb(HttpExchange x) throws IOException {
        tmdbAsked++; up += tmdbTakes;
        String p = x.getRequestURI().getPath().substring(3);
        if (tmdbDown || !tmdb.containsKey(p)) { say(x, tmdbDown ? 503 : 404, "{}"); return; }
        if (meanwhile != null && p.endsWith("/recommendations")) { Runnable m = meanwhile; meanwhile = null; m.run(); }
        say(x, 200, tmdb.get(p));
    }
    static void film(int n, String imdb, String title) {
        tmdb.put("movie/" + n, "{\"id\":" + n + ",\"title\":\"" + title + "\",\"overview\":\"o\",\"backdrop_path\":\"/b" + n + ".jpg\",\"poster_path\":\"/p" + n + ".jpg\",\"release_date\":\"2020-01-01\",\"genres\":[{\"id\":28}],\"external_ids\":{\"imdb_id\":" + (imdb == null ? "null" : "\"" + imdb + "\"") + "}}");
        if (imdb != null) tmdb.put("find/" + imdb, "{\"movie_results\":[{\"id\":" + n + "}],\"tv_results\":[]}");
    }
    /** "100:2" and "100:last": the day that season began, or the last episode came out. */
    static final Map<String, String> days = new HashMap<>();
    static String daysAgo(int n) { return java.time.LocalDate.now().minusDays(n).toString(); }
    /** {@code seasons}: "0:3 1:10 2:8", the last episode that aired: "2:5". */
    static void show(int n, String imdb, String title, String seasons, String last, String next, int genre) {
        List<String> l = new ArrayList<>();
        for (String s : seasons.split(" ")) l.add("{\"season_number\":" + s.split(":")[0] + ",\"episode_count\":" + s.split(":")[1] + (days.containsKey(n + ":" + s.split(":")[0]) ? ",\"air_date\":\"" + days.get(n + ":" + s.split(":")[0]) + "\"" : "") + "}");
        tmdb.put("tv/" + n, "{\"id\":" + n + ",\"name\":\"" + title + "\",\"overview\":\"o\",\"backdrop_path\":\"/b" + n + ".jpg\",\"poster_path\":null,\"first_air_date\":\"2020-01-01\",\"genres\":[{\"id\":" + genre + "}],\"seasons\":[" + String.join(",", l) + "],\"last_episode_to_air\":" + aired(last).replace("}", days.containsKey(n + ":last") ? ",\"air_date\":\"" + days.get(n + ":last") + "\"}" : "}") + ",\"next_episode_to_air\":" + aired(next) + ",\"external_ids\":{\"imdb_id\":\"" + imdb + "\"}}");
        tmdb.put("find/" + imdb, "{\"movie_results\":[],\"tv_results\":[{\"id\":" + n + "}]}");
    }
    static String aired(String s) { return s == null ? "null" : "{\"season_number\":" + s.split(":")[0] + ",\"episode_number\":" + s.split(":")[1] + "}"; }

    // ---------------------------------------------------------------- the TV
    static List<Map<String, Object>> tv = new ArrayList<>(); static int asks; static boolean always; // the third of what one look asks is Continue watching; always: every question is
    public static android.database.Cursor query() {
        final List<Map<String, Object>> rows = ++asks % 3 == 0 || always ? tv : new ArrayList<>(); final int[] at = {-1};
        final List<String> cols = Arrays.asList("package_name", "title", "episode_title", "season_display_number", "episode_display_number", "last_engagement_time_utc_millis", "last_playback_position_millis", "duration_millis", "watch_next_type", "type", "poster_art_uri");
        return (android.database.Cursor) java.lang.reflect.Proxy.newProxyInstance(Probe.class.getClassLoader(), new Class<?>[] {android.database.Cursor.class}, (p, m, a) -> {
            switch (m.getName()) {
                case "moveToNext": return ++at[0] < rows.size();
                case "getColumnIndex": return cols.indexOf((String) a[0]);
                case "isNull": return rows.get(at[0]).get(cols.get((Integer) a[0])) == null;
                case "getString": { Object v = rows.get(at[0]).get(cols.get((Integer) a[0])); return v == null ? null : "" + v; }
                case "getInt": return ((Number) rows.get(at[0]).get(cols.get((Integer) a[0]))).intValue();
                case "getLong": return ((Number) rows.get(at[0]).get(cols.get((Integer) a[0]))).longValue();
                default: return null;
            }
        });
    }
    static void onTv(String pkg, String title, long ago) {
        Map<String, Object> r = new HashMap<>();
        r.put("package_name", pkg); r.put("title", title); r.put("last_engagement_time_utc_millis", NOW - ago); r.put("last_playback_position_millis", 30 * MIN); r.put("duration_millis", 100 * MIN); r.put("watch_next_type", 0); r.put("type", 0);
        tv.add(r);
    }

    static Context c;
    static final Map<String, String> ids = new HashMap<>();
    /** A TV with these people in Vesper ("" for nobody), and Alex, Sam, Mila and Eli (with a PIN) in Nuvio. */
    static void home(String names) throws Exception {
        homes++;
        c = new Context(); c.pm.has.add(NUVIO); U.clearNuvioCache(); U.prefs(c).edit().putString("tmdb_key", "k").apply();
        KEYS.clear(); forget(); keyless = full = stuck = sealed = tmdbDown = false; down = sayWhenRenewing = 0; tmdbTakes = 0; seconds = 3600; account = "acc-1"; tv = new ArrayList<>(); up += 10 * MIN; during.clear(); main.clear(); logged.clear();
        people.clear(); places.clear(); history.clear(); cursors.clear(); finished.clear(); asked.clear(); NuvioConnect.cameBack(); addons.clear(); manifests.clear(); shares.clear(); addonAsked.clear();
        people.put("n-alex", "1|Alex"); people.put("n-sam", "2|Sam"); people.put("n-mila", "3|Mila"); people.put("n-eli", "4|Eli|pin");
        ids.clear(); ids.put("", "p1");
        String[] all = names.isEmpty() ? new String[0] : names.split(" ");
        for (int i = 0; i < all.length; i++) {
            if (i == 0) { Profiles.update(c, "p1", all[0], null, null); ids.put(all[0], "p1"); }
            else ids.put(all[i], Profiles.add(c, all[i], 0, "").id);
        }
        asked.clear();
    }
    /** What Vesper has in memory about the sign-in goes, as when it starts again. */
    static void forget() throws Exception { for (String f : new String[] {"pass", "read", "unsaved", "shut"}) { java.lang.reflect.Field x = NuvioAccount.class.getDeclaredField(f); x.setAccessible(true); x.set(null, f.equals("read") ? (Object) false : f.equals("shut") ? (Object) 0L : null); } }
    /** Vesper starts again: only what's on the TV counts. */
    static void restart() throws Exception { for (SharedPreferences p : c.files.values()) ((Prefs) p).restart(); forget(); NuvioAccount.pass(c); }
    static <T> T soon(Callable<T> r) throws Exception { try { return NuvioConnect.ONE.submit(r).get(); } catch (ExecutionException e) { throw (Exception) e.getCause(); } }
    static NuvioAccount.Pass signIn() throws Exception { return soon(() -> NuvioAccount.signIn(MAIL, WORD)); }
    /** Signed in, and these people: "Alex=n-alex Noor=n-mila". */
    static void connect(String who) throws Exception {
        NuvioAccount.Pass p = signIn(); final List<NuvioAccount.Person> all = soon(() -> NuvioAccount.people(p));
        Map<String, String> m = new LinkedHashMap<>();
        for (String s : who.split(" ")) m.put(ids.get(s.split("=", -1)[0]), s.split("=")[1]);
        truth(NuvioConnect.start(c, p), "kept"); NuvioConnect.connect(c, p, m, all);
        final int[] said = {9, 0}; NuvioConnect.lookAll(c, w -> { said[0] = w; said[1]++; }); settle();
        for (String who1 : m.keySet()) longAgo(who1, NOW); // what's longer ago is asked for at the second look: apart, in longer()
        truth(said[0] != 9, "it says when it's done"); eq(m.containsKey(Profiles.activeId(c)) ? 2 : 1, said[1], "and before that, when whoever is on has theirs");
    }
    /** As if everything longer ago was read {@code at} that moment, and there was nothing. */
    static void longAgo(String person, long at) { NuvioConnect.prefs(c).edit().putString("old:" + person, new NuvioConnect.Read(0, 0, at, new ArrayList<>()).text()).apply(); }
    /** Signed in again: as Settings does it. */
    static boolean again() throws Exception { NuvioAccount.Pass p = signIn(); return NuvioConnect.same(c, p) && NuvioConnect.back(c, p); }
    static void settle() throws Exception { for (int i = 0; i < 3; i++) soon(() -> null); while (!main.isEmpty()) main.remove(0).run(); }
    /** Home comes up a minute later: what the look gives, or 9 when nothing was asked. */
    static int look() throws Exception { up += NuvioConnect.REST; return look(false); }
    static int look(boolean now) throws Exception { final int[] said = {9}; NuvioConnect.look(c, now, w -> said[0] = w); settle(); return said[0]; }
    static final long TICK = 10_000; // Home's own
    /** Home stays on screen for so long, with a tick as often as there; {@code key}: when a button was last pressed. What brought news: "10 n" is the number after ten seconds, "e" everything. */
    static String stays(long ms, long key) throws Exception {
        List<String> news = new ArrayList<>();
        for (long t = TICK; t <= ms; t += TICK) { up += TICK; int due = NuvioConnect.due(c, key, false); if (tick(key, false)) news.add(t / 1000 + (due == NuvioConnect.NUMBER ? "n" : "e")); }
        return String.join(" ", news);
    }
    /** A button now. */
    static boolean button() throws Exception { return tick(up, true); }
    static boolean tick(long key, boolean button) throws Exception { final boolean[] said = {false}; NuvioConnect.watch(c, key, button, w -> said[0] |= w == NuvioConnect.CHANGED); settle(); return said[0]; }
    static Nuvio.Result last;
    static String row() { last = HomeActivity.readContinue(c, U.nuvioPkg(c), true, new Streaming.Look(true)); return names(last); }
    static String names(Nuvio.Result r) { List<String> s = new ArrayList<>(); for (Nuvio.Item it : r.continueWatching) s.add(it.title + (it.episode == null ? "" : " " + it.episode)); return String.join(", ", s); }
    static String see(String who) { Profiles.switchTo(c, ids.get(who)); return row(); }
    static Nuvio.Item item(String title) { row(); for (Nuvio.Item it : last.continueWatching) if (it.title.equals(title)) return it; throw new AssertionError(title + " isn't in the row: " + names(last)); }
    static String file() { return "" + c.getSharedPreferences("nuvio_connect", 0).getAll(); }
    static int n;
    static void eq(Object want, Object got, String what) { n++; if (!Objects.equals(want, got)) throw new AssertionError(what + ": expected [" + want + "], got [" + got + "]"); }
    static void truth(boolean ok, String what) { n++; if (!ok) throw new AssertionError(what + "   row: " + (last == null ? "" : names(last)) + "   asked last: " + asked.subList(Math.max(0, asked.size() - 6), asked.size())); }
    static int count(String what) { int k = 0; for (String s : asked) if (s.startsWith(what)) k++; return k; }

    static void titles() {
        film(1, "tt1", "Film One"); film(2, "tt2", "Film Two"); film(3, null, "Film Three");
        for (int i = 10; i < 40; i++) film(i, "tt" + i, "Film " + i);
        show(100, "tt100", "Show", "0:3 1:10 2:8", "2:5", "2:6", 18); show(101, "tt101", "Ended", "1:6 2:6", "2:6", null, 18);
        show(102, "tt102", "Cartoon", "1:20", "1:20", null, 10762); show(103, "tt103", "Special last", "0:1 1:8", "0:1", null, 18); show(104, "tt104", "Special between", "0:1 1:8", "0:1", "1:5", 18); show(105, "tt105", "Gap", "1:3 2:0 4:6", "4:6", null, 18);
    }

    // ================================================================ the checks
    static void rule() throws Exception {
        home("");
        watch(1, "tt1", 0, 0, 0.5, 5 * MIN); watch(1, "tmdb:2", 0, 0, 0.95, 6 * MIN); watch(1, "tt100", 1, 4, 0.4, 7 * MIN);
        connect("=n-alex");
        eq("Film One, Show S1 E4", row(), "a film and an episode half watched; a finished film isn't there");
        Nuvio.Item it = item("Show");
        eq("tt100/series/tt100:1:4/1/4", it.account.id + "/" + it.account.type + "/" + it.account.video + "/" + it.account.season + "/" + it.account.episode, "it opens on that episode");
        eq(24 * MIN, it.positionMs, "with its place"); eq(100L, it.tmdbId, "known to TMDB"); eq("tt100", it.imdbId, "and by its IMDb number"); eq(NUVIO, it.pkg, "a title of the Nuvio app in use"); eq(false, it.kids, "drama isn't for children"); truth(it.wide != null, "with a large picture");

        Object[][] next = {{"tt100", 1, 4, 1.0, "Show S1 E5"}, {"tt100", 1, 10, 1.0, "Show S2 E1"}, {"tt100", 2, 4, 1.0, "Show S2 E5"}, {"tt100", 2, 5, 1.0, ""}, {"tt100", 2, 5, 0.89, "Show S2 E5"}, {"tt100", 2, 5, 0.9, ""}, {"tt100", 3, 1, 1.0, ""}, {"tt100", 1, 11, 1.0, ""},
                {"tt101", 2, 6, 1.0, ""}, {"tmdb:101", 1, 6, 0.95, "Ended S2 E1"}, {"tt103", 1, 3, 1.0, "Special last S1 E4"}, {"tt103", 1, 8, 1.0, ""}, {"tt104", 1, 3, 1.0, "Special between S1 E4"}, {"tt104", 1, 4, 1.0, ""}, {"tt105", 1, 3, 1.0, "Gap S4 E1"}, {"tt100", 0, 2, 0.5, ""}, {"tt999", 1, 1, 0.5, ""}, {"kitsu:7", 1, 1, 0.5, ""}, {"tmdb:3", 0, 0, 0.5, "Film Three"}};
        for (Object[] x : next) {
            places.clear(); history.clear();
            watch(1, (String) x[0], (Integer) x[1], (Integer) x[2], (Double) x[3], 5 * MIN);
            look(); eq(x[4], row(), "watched " + x[0] + " " + x[1] + ":" + x[2] + " up to " + x[3]);
            if (((String) x[4]).contains(" S") && (Double) x[3] >= 0.9) { Nuvio.Item i = last.continueWatching.get(0); eq(x[0] + ":" + i.account.season + ":" + i.account.episode, i.account.video, "the next one's own number"); eq(0L, i.positionMs, "from the start"); eq(Nuvio.Resume.NEXT, i.watchNextType, "called next"); }
        }
        places.clear(); history.clear(); watch(1, "tt100", 1, 2, 0.5, 60 * MIN); for (int e = 1; e <= 7; e++) finish(1, "tt100", 1, e, 5 * MIN);
        look(); eq("Show S1 E8", row(), "a season marked as watched at once: after the furthest");
        watch(1, "tt100", 1, 3, 0.3, MIN); look(); eq("Show S1 E3", row(), "back to an earlier one: that's where you are");
        finish(1, "tmdb:100", 1, 3, 0); look(); eq("Show S1 E4", row(), "finished since, under its other number: one title, and the newest counts");
        places.clear(); history.clear(); watch(1, "tt1", 0, 0, 0.5, 5 * MIN); finish(1, "tt1", 0, 0, 4 * MIN); look(); eq("", row(), "a film marked as watched after you stopped"); watch(1, "tt1", 0, 0, 0.2, 0); look(); eq("Film One", row(), "and started again"); places.clear(); history.clear(); watch(1, "tt2", 0, 0, 0.5, 5 * MIN); finish(1, "tmdb:2", 0, 0, 4 * MIN); look(); eq("", row(), "a film finished under its other number");
        places.clear(); history.clear(); watch(1, "tt1", 0, 0, 0.5, 61 * DAY); watch(1, "tt2", 0, 0, 0.5, 59 * DAY); look(); eq("Film Two", row(), "two months");
        places.clear(); history.clear(); watch(1, "tt1", 0, 0, 0.5, 60 * DAY - 1500 - (System.currentTimeMillis() - NOW)); look(); eq("Film One", row(), "just within them"); Thread.sleep(1600); eq("", row(), "and then not: nothing new is needed for that");
        places.clear(); history.clear(); watch(1, "tt1", 0, 0, 0.92, MIN); watch(1, "tt100", 1, 4, 0.92, MIN); history.clear(); look(); eq("Show S1 E5", row(), "nine tenths is finished, also when the history doesn't have it");
        places.clear(); history.clear(); watch(1, "tt1", 0, 0, 0.03, MIN); watch(1, "tt100", 1, 1, 0.03, MIN); look(); eq("Show S1 E1", row(), "a film opened by mistake isn't there; an episode is");
        places.clear(); history.clear(); for (int i = 10; i < 40; i++) watch(1, "tt" + i, 0, 0, i % 2 == 0 ? 0.5 : 0.95, i * MIN); look();
        eq("Film 10, Film 12, Film 14, Film 16, Film 18, Film 20, Film 22, Film 24, Film 26, Film 28, Film 30, Film 32", row(), "first what doesn't belong goes, then the newest twelve");
        U.prefs(c).edit().putString(U.P_CW_HIDDEN, HomeActivity.formatHiddenCw(new HashMap<>(Collections.singletonMap(HomeActivity.cwHideKey(item("Film 10")), NOW)))).apply();
        truth(row().startsWith("Film 12, ") && row().endsWith("Film 32"), "a hidden one is gone at once"); eq(NuvioConnect.CHANGED, look(), "and makes room"); truth(row().endsWith("Film 32, Film 34"), "for the next");
        places.clear(); history.clear(); places.put(1, new ArrayList<>(Arrays.asList("{\"content_id\":\"tt1\",\"content_type\":\"movie\",\"video_id\":\"tt1\",\"season\":null,\"episode\":null,\"position\":0,\"duration\":0,\"last_watched\":" + NOW + "}", "{\"content_id\":\"x\",\"content_type\":\"channel\",\"position\":5,\"duration\":9,\"last_watched\":" + NOW + "}", "{\"content_id\":\"tt100\",\"content_type\":\"series\",\"season\":null,\"episode\":null,\"position\":5,\"duration\":9,\"last_watched\":" + NOW + "}")));
        cursors.merge(1, 1, Integer::sum); eq(NuvioConnect.CHANGED, look(), "read"); eq("", row(), "no place, a channel, an episode without numbers: none of them");
        places.clear(); watch(1, "tt102", 1, 1, 0.5, MIN); look(); eq(true, item("Cartoon").kids, "for children");
    }

    static void history() throws Exception {
        home(""); for (int i = 0; i < 1300; i++) finish(1, "tmdb:" + (5000 + i), 0, 0, (i + 1) * MIN); finish(1, "tt100", 1, 1, 1301 * MIN); finish(1, "tt101", 1, 1, 70 * DAY);
        connect("=n-alex"); eq("Show S1 E2", row(), "on the third page"); eq(3, count("sync_pull_watched_items"), "three pages: no more than there are");
        home(""); for (int i = 0; i < 600; i++) finish(1, "tmdb:" + (5000 + i), 0, 0, (i < 400 ? 1 : 70) * DAY + i); connect("=n-alex"); eq(1, count("sync_pull_watched_items"), "older than two months: no next page");
        home(""); for (int i = 0; i < 2600; i++) finish(1, "tmdb:" + (5000 + i), 0, 0, (i + 1) * MIN); connect("=n-alex"); eq(4, count("sync_pull_watched_items"), "never more than four");
    }

    /** Home stays on screen: what's new comes without a button. */
    static void byItself() throws Exception {
        final String cur = "sync_get_watch_progress_delta_cursor";
        home("Alex Sam"); eq(NuvioConnect.NOTHING, NuvioConnect.due(c, up, true), "not connected"); eq("", stays(10 * MIN, up), "nothing"); eq(0, asked.size(), "at all");
        watch(1, "tt1", 0, 0, 0.5, 5 * MIN); connect("Alex=n-alex Sam=n-sam"); eq("Film One", row(), "to begin with"); asked.clear();
        eq("", stays(MIN, up), "nothing new"); eq("[" + String.join(", ", Collections.nCopies(6, cur + " {\"p_profile_id\":1}")) + "]", "" + asked, "six times one number in a minute, and nothing else");
        watch(1, "tt2", 0, 0, 0.5, 0); eq("10n", stays(TICK, up), "stopped on a phone: there at the next tick"); eq("Film Two, Film One", row(), "in the row");
        // a number that keeps moving
        asked.clear(); for (int i = 0; i < 12; i++) { watch(1, "tt2", 0, 0, 0.5 + i / 100.0, -i * TICK); stays(TICK, up); }
        int lists = count("sync_pull_watch_progress"); truth(lists >= 5 && lists <= 6, "two minutes: the lists three times a minute at most, not twelve times: " + lists);
        // it moves with something that isn't in the row: once, and then it's known
        stays(MIN, up); asked.clear(); cursors.put(1, cursors.get(1) + 1); String as = row(); stays(2 * MIN, up); eq(1, count("sync_pull_watch_progress"), "one look at it"); eq(as, row(), "the same as it was: Home draws nothing");
        // what the number doesn't say comes with everything
        stays(6 * MIN, up); finish(1, "tt2", 0, 0, -10 * MIN); String s = stays(5 * MIN, up); truth(s.endsWith("e") && s.indexOf(' ') < 0, "marked as watched on a phone: with everything, within five minutes: " + s); eq("Film One", row(), "gone");
        people.put("n-alex", "1|Alex|pin"); s = stays(5 * MIN, up); truth(s.endsWith("e"), "a PIN too: " + s); eq("", row(), "closed"); asked.clear(); stays(MIN, up); eq(0, count("sync_get"), "nothing of someone with a PIN is asked for"); people.put("n-alex", "1|Alex"); truth(!stays(5 * MIN, up).isEmpty(), "open again"); eq("Film One", row(), "back");
        // names and pictures: not again and again when nothing is new
        stays(5 * MIN, up); tmdbAsked = 0; stays(50 * MIN, up); eq(0, tmdbAsked, "nothing new for most of an hour: TMDB isn't asked");
        // nobody at the remote: still there, also after a long film
        final long key = up; stays(3 * 60 * MIN, key); watch(1, "tt3", 0, 0, 0.5, -200 * MIN); eq("10n", stays(TICK, key), "three hours without a button: just as quick");
        stays(NuvioConnect.AWAY, key); asked.clear(); eq("", stays(60 * MIN, key), "nothing new"); eq(4, count("sync_pull_profiles"), "all night: four times an hour"); eq(12, asked.size(), "and only that");
        watch(1, "tt12", 0, 0, 0.5, -500 * MIN); up += MIN; truth(button(), "a button: at once"); truth(row().startsWith("Film 12"), "in the row: " + row()); stays(MIN, up); asked.clear(); stays(MIN, up); eq(6, count(cur), "and as often as ever");
        // down
        stays(2 * MIN, up); down = 503; asked.clear(); eq("", stays(3 * MIN, up), "down"); truth(asked.size() <= 4, "asked less while it's down: " + asked.size()); down = 0; watch(1, "tt10", 0, 0, 0.5, -600 * MIN); s = stays(2 * MIN, up); truth(!s.isEmpty(), "and there when it's back"); truth(row().startsWith("Film 10"), "in the row");
        // it says how long
        stays(MIN, up); down = 429; retry = "600"; stays(TICK, up); down = 0; asked.clear(); up += MIN; eq(NuvioConnect.NO_ANSWER, look(true), "back from Nuvio: it still wants its rest"); try { NuvioAccount.people(c); truth(false, "Settings too"); } catch (Exception ok) { n++; } stays(8 * MIN, up); eq(0, asked.size(), "ten minutes: nothing at all"); up += MIN; retry = null; truth(look(true) != NuvioConnect.NO_ANSWER, "after that"); truth(asked.size() > 0, "as ever");
        eq(0L, SignIn.rest(200, "60", 0), "all right"); eq(0L, SignIn.rest(503, null, 0), "down, nothing said"); eq(30_000L, SignIn.rest(503, "30", 0), "down, half a minute"); eq(60_000L, SignIn.rest(429, null, 0), "too much, nothing said"); eq(600_000L, SignIn.rest(429, "Wed, 30 Dec 2026 09:00:00 GMT", 600_000), "a date"); eq(60_000L, SignIn.rest(429, "Wed, 30 Dec 2026 09:00:00 GMT", -5_000), "one that's over"); eq(86_400_000L, SignIn.rest(429, "999999999", 0), "a day at most"); eq(1000L, SignIn.rest(429, "0", 0), "none"); eq(60_000L, SignIn.rest(429, "-5", 0), "nonsense");
        stays(MIN, up); down = 429; retry = java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC).plusMinutes(10)); stays(TICK, up); down = 0; retry = null; asked.clear(); stays(9 * MIN, up); eq(0, asked.size(), "until a moment it names"); stays(3 * MIN, up); truth(asked.size() > 0, "and after it");
        // someone else is on by the time it answers
        stays(6 * MIN, up); watch(1, "tt11", 0, 0, 0.5, -700 * MIN); during.put(cur, () -> Profiles.switchTo(c, ids.get("Sam"))); stays(TICK, up); eq("", row(), "Sam's is Sam's"); during.clear();
        Profiles.switchTo(c, "p1"); eq("[]", "" + logged, "nothing in a log");
        // Nuvio takes its time: one question at a time
        final java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1); up += MIN; asked.clear(); NuvioConnect.ONE.execute(() -> { try { go.await(); } catch (InterruptedException e) { } });
        for (int i = 0; i < 5; i++) NuvioConnect.watch(c, up, false, w -> {}); go.countDown(); settle(); eq(1, count(cur), "five ticks behind something slow: asked once");
        final java.util.concurrent.CountDownLatch on = new java.util.concurrent.CountDownLatch(1); up += 6 * MIN; asked.clear(); NuvioConnect.ONE.execute(() -> { try { on.await(); } catch (InterruptedException e) { } });
        for (int i = 0; i < 5; i++) { NuvioConnect.watch(c, up, false, w -> {}); up += 6 * MIN; } on.countDown(); settle(); eq(1, count("sync_pull_profiles"), "half an hour behind it: everything once, not five times"); asked.clear(); up += MIN; NuvioConnect.watch(c, up, false, w -> {}); settle(); truth(asked.size() > 0, "and then as ever");
    }

    static void asking() throws Exception {
        byItself();
        home("");
        eq(9, look(), "not connected: nothing is asked"); eq(0, asked.size(), "at all");
        watch(1, "tt1", 0, 0, 0.5, 5 * MIN); connect("=n-alex"); asked.clear();
        eq(NuvioConnect.SAME, look(), "nothing new"); eq("[sync_pull_profiles, sync_get_watch_progress_delta_cursor {\"p_profile_id\":1}, sync_get_watched_items_delta_cursor {\"p_profile_id\":1}]", "" + asked, "then it only asks who's where and whether something changed");
        eq(9, look(false), "within a minute it doesn't ask again"); eq(NuvioConnect.SAME, look(true), "unless you come from Nuvio");
        watch(1, "tt2", 0, 0, 0.5, 0); eq(NuvioConnect.CHANGED, look(true), "something new"); eq("Film Two, Film One", row(), "there");
        down = 503; eq(NuvioConnect.NO_ANSWER, look(), "down"); eq("Film Two, Film One", row(), "the last list stays"); down = 429; eq(NuvioConnect.NO_ANSWER, look(), "too busy"); down = 0; eq(NuvioConnect.ON, NuvioConnect.status(c), "still connected");
        moved = true; asked.clear(); eq(NuvioConnect.NO_ANSWER, look(), "sent elsewhere"); eq(1, asked.size(), "not followed: the pass is for Nuvio only"); moved = false;
        finish(1, "tt2", 0, 0, -MIN); eq(NuvioConnect.CHANGED, look(), "only the history has something new"); eq("Film One", row(), "finished"); history.clear(); finished.merge(1, 1, Integer::sum); look(); eq("Film Two, Film One", row(), "and back");
        people.clear(); eq(NuvioConnect.NO_ANSWER, look(), "no profiles at all is no answer"); eq("Film Two, Film One", row(), "nothing lost");
        eq("[]", "" + logged, "nothing in a log");

        // two looks on their way: Home hears about the first one's news from the second too
        people.put("n-alex", "1|Alex"); up += 9 * MIN; watch(1, "tt1", 0, 0, 0.6, -MIN);
        final List<Integer> said = new ArrayList<>(); final java.util.concurrent.CountDownLatch both = new java.util.concurrent.CountDownLatch(1); NuvioConnect.ONE.execute(() -> { try { both.await(); } catch (InterruptedException e) {} }); NuvioConnect.look(c, true, null); NuvioConnect.look(c, true, said::add); both.countDown(); settle(); eq("[1]", "" + said, "an earlier look brought it, this one tells");

        // TMDB doesn't answer
        home(""); watch(1, "tt1", 0, 0, 0.5, 5 * MIN); connect("=n-alex"); row(); int before = tmdbAsked; row(); row(); eq(before, tmdbAsked, "Home never asks TMDB for these");
        for (File f : new File(dir("cache"), "img").listFiles()) f.delete(); tmdbDown = true; logged.clear();
        eq("Film One", row(), "nothing saved any more and no answer: as it was"); watch(1, "tt2", 0, 0, 0.5, MIN); look(); eq("Film One", row(), "a new one can't be named yet"); tmdbDown = false; eq(NuvioConnect.CHANGED, look(), "then it can"); eq("Film Two, Film One", row(), "and is there");
        // an episode aired since
        home(""); show(200, "tt200", "Weekly", "1:9", "1:3", "1:4", 18); watch(1, "tt200", 1, 3, 1, 3 * DAY); connect("=n-alex"); eq("", row(), "nothing yet");
        show(200, "tt200", "Weekly", "1:9", "1:4", "1:5", 18); for (File f : new File(dir("cache"), "img").listFiles()) f.setLastModified(NOW - 7 * 3_600_000L);
        eq(NuvioConnect.CHANGED, look(), "it aired, though Nuvio has nothing new"); eq("Weekly S1 E4", row(), "there");
    }

    /** What the TV kept of TMDB is gone. */
    static void uncached() { File[] l = new File(dir("cache"), "img").listFiles(); if (l != null) for (File x : l) x.delete(); }
    static final String[] IDEAS = {"Alex", "Sam", "Noor"};
    static void ideas() { for (String who : IDEAS) { Profiles.profilePrefs(c, ids.get(who)).edit().putString(U.P_FY_CACHE, who).apply(); if (ids.get(who).equals(Profiles.activeId(c))) U.prefs(c).edit().putString(U.P_FY_CACHE, who).apply(); } }
    /** Whose For you is still there, and with a star the one on Home now. */
    static String idea() { String s = ""; for (String who : IDEAS) if (Profiles.profilePrefs(c, ids.get(who)).contains(U.P_FY_CACHE)) s += who + " "; return s.trim() + (U.prefs(c).contains(U.P_FY_CACHE) ? "*" : ""); }
    /** What was read before one of these is no longer theirs: Home reads again (the number it goes by), and For you is made again. */
    static void turns() throws Exception {
        home("Alex Sam Noor"); watch(1, "tt1", 0, 0, 0.5, 5 * MIN); watch(2, "tt2", 0, 0, 0.5, 4 * MIN); connect("Alex=n-alex Sam=n-sam"); see("Alex");
        int t = NuvioConnect.turn(); watch(1, "tt100", 1, 1, 0.5, MIN); look(); row(); people.put("n-alex", "1|Alexander"); look(); eq(t, NuvioConnect.turn(), "something new, or another name: what was read is still theirs");
        ideas(); eq("Alex Sam Noor*", idea(), "For you"); NuvioConnect.choose(c, ids.get("Sam"), null); truth(t != (t = NuvioConnect.turn()), "nobody any more"); eq("Alex Noor*", idea(), "Sam's is made again");
        NuvioConnect.choose(c, ids.get("Noor"), new NuvioAccount.Person("n-alex", 1, "Alex", 0, false)); truth(t != (t = NuvioConnect.turn()), "someone else's profile"); eq("", idea(), "both, also the one on Home now");
        connect("Alex=n-alex Sam=n-sam"); ideas(); t = NuvioConnect.turn(); people.put("n-sam", "2|Sam|pin"); int heard = HomeActivity.heard; NuvioConnect.people(c, all -> {}); settle();
        truth(t != (t = NuvioConnect.turn()), "Settings sees a PIN"); eq(heard + 1, HomeActivity.heard, "Home hears it at once"); eq("Alex Noor*", idea(), "and For you doesn't tell"); NuvioConnect.people(c, all -> {}); settle(); eq(heard + 1, HomeActivity.heard, "once"); eq(t, NuvioConnect.turn(), "nothing new");
        people.put("n-sam", "2|Sam"); see("Sam"); eq("", row(), "closed"); heard = HomeActivity.heard; NuvioConnect.people(c, all -> {}); settle(); truth(t != (t = NuvioConnect.turn()), "open again"); eq("Film Two", row(), "and Settings has the list back at once"); eq(heard + 2, HomeActivity.heard, "Home hears it when it's in"); see("Alex"); people.remove("n-alex"); look(); truth(t != (t = NuvioConnect.turn()), "a profile that's gone");
        ideas(); NuvioConnect.disconnect(c); truth(t != (t = NuvioConnect.turn()), "disconnected"); eq("Noor", idea(), "For you of whoever was linked");
        // Home hears every change by itself, also when Settings is closed by then
        home("Alex Sam"); connect("Alex=n-alex Sam=n-sam"); heard = HomeActivity.heard; NuvioConnect.choose(c, ids.get("Sam"), new NuvioAccount.Person("n-alex", 1, "Alex", 0, false)); settle(); eq(heard + 1, HomeActivity.heard, "someone else, once"); NuvioConnect.start(c, signIn()); settle(); eq(heard + 2, HomeActivity.heard, "another sign-in: the old titles go"); connect("Alex=n-alex"); heard = HomeActivity.heard; NuvioConnect.disconnect(c); settle(); eq(heard + 1, HomeActivity.heard, "disconnected");
        // someone who asks for the number while it's all being written down waits for that
        home("Alex Sam"); connect("Alex=n-alex Sam=n-sam"); final boolean[] early = {false}; final int[] got = {-1}; final Thread[] asks = {null}; writing = () -> { asks[0] = new Thread(() -> got[0] = NuvioConnect.turn()); asks[0].start(); try { asks[0].join(150); } catch (InterruptedException e) {} early[0] = !asks[0].isAlive(); };
        NuvioConnect.choose(c, ids.get("Sam"), null); eq(null, writing, "it was written"); asks[0].join(5000); eq("false " + NuvioConnect.turn(), early[0] + " " + got[0], "the new number only with everything that belongs to it");
        // For you that was still being made of a list that isn't theirs any more: not kept, not shown
        home("Alex Sam"); watch(1, "tt1", 0, 0, 0.5, MIN); connect("Alex=n-alex Sam=n-sam"); see("Alex"); List<Nuvio.Item> had0 = new ArrayList<>(last.continueWatching); int then = last.turn, rev = Profiles.revision(c); String alex = ids.get("Alex"); eq(NuvioConnect.turn(), then, "the row knows when it was read");
        StringBuilder more = new StringBuilder(); for (int i = 50; i < 58; i++) more.append(i > 50 ? "," : "").append("{\"id\":" + i + ",\"title\":\"Like " + i + "\",\"backdrop_path\":\"/b.jpg\",\"release_date\":\"2020-01-01\",\"vote_average\":7.5,\"vote_count\":900,\"media_type\":\"movie\"}"); tmdb.put("movie/1/recommendations", "{\"results\":[" + more + "]}");
        meanwhile = () -> NuvioConnect.disconnect(c); eq(0, ForYou.build(c, had0, null, rev, alex, then).items.size(), "disconnected while it was being made: nothing"); eq(null, meanwhile, "it was"); truth(!U.prefs(c).contains(U.P_FY_CACHE), "nothing is kept of it"); connect("Alex=n-alex Sam=n-sam"); row(); then = last.turn;
        eq(8, ForYou.build(c, had0, null, rev, alex, then).items.size(), "For you"); truth(U.prefs(c).contains(U.P_FY_CACHE), "kept"); eq(8, ForYou.build(c, had0, null, rev, alex, then).items.size(), "and again, from what was kept");
        String was = U.prefs(c).getString(U.P_FY_CACHE, ""); NuvioConnect.disconnect(c); truth(!U.prefs(c).contains(U.P_FY_CACHE), "gone"); eq(0, ForYou.build(c, had0, null, rev, alex, then).items.size(), "a late one shows nothing"); truth(!U.prefs(c).contains(U.P_FY_CACHE), "and isn't kept"); U.prefs(c).edit().putString(U.P_FY_CACHE, was).apply(); eq(0, ForYou.build(c, had0, null, rev, alex, then).items.size(), "nor from what was kept");
        // people switched off, from someone with another number than the first
        for (int linked = 1; linked >= 0; linked--) { home("Alex Sam"); if (linked == 1) connect("Alex=n-alex Sam=n-sam"); see("Sam"); Profiles.delete(c, ids.get("Alex")); U.prefs(c).edit().putString(U.P_FY_CACHE, "Because").apply(); t = NuvioConnect.turn(); truth(Profiles.turnOff(c), "off"); eq(linked == 0, U.prefs(c).contains(U.P_FY_CACHE), linked == 1 ? "it was made of Sam's list" : "never connected: nothing changes"); eq(linked == 1, t != NuvioConnect.turn(), "nor does Home read again"); }
        // the first look with the clock of the TV far ahead: too little was asked, and Nuvio says nothing changed
        home("Alex"); watch(1, "tt1", 0, 0, 0.5, MIN); connect("Alex=n-alex"); SharedPreferences f = c.getSharedPreferences("nuvio_connect", 0); String had = f.getString("read:p1", ""), first = had.split("\n")[0]; f.edit().putString("read:p1", first.substring(0, first.lastIndexOf('|') + 1) + (NOW + 40 * DAY)).remove("row:p1").apply(); eq("", row(), "nothing in it"); eq(NuvioConnect.CHANGED, look(), "the clock is right again: asked again"); eq("Film One", row(), "and there it is"); asked.clear(); eq(NuvioConnect.SAME, look(), "after that as always"); eq(0, count("sync_pull_watch"), "no lists");
    }
    static String show(Nuvio.Item it) { return it.watchNextType + " " + (it.news == 0 ? "-" : (NOW - it.news) / DAY) + " " + (NOW - it.engaged + MIN) / DAY; }
    /** A season that came out after you finished the last one (1.10.1): back in the row, also from longer ago than the row goes. */
    static void seasons() throws Exception {
        days.put("200:3", daysAgo(10)); days.put("200:last", daysAgo(3)); show(200, "tt200", "Back", "1:10 2:8 3:8", "3:2", "3:3", 18);
        days.put("201:3", daysAgo(70)); show(201, "tt201", "Long back", "1:10 2:8 3:8", "3:8", null, 18);
        days.put("202:last", daysAgo(1)); show(202, "tt202", "Weekly", "1:10", "1:5", "1:6", 18);
        show(206, "tt206", "After the break", "1:20", "1:11", "1:12", 18); days.put("206:last", daysAgo(2)); show(206, "tt206", "After the break", "1:20", "1:11", "1:12", 18);
        tmdb.put("tv/206/season/1", "{\"episodes\":[{\"episode_number\":8,\"air_date\":\"" + daysAgo(120) + "\"},{\"episode_number\":9,\"air_date\":\"" + daysAgo(16) + "\"},{\"episode_number\":10,\"air_date\":null}]}");
        days.put("203:2", daysAgo(4)); show(203, "tt203", "Halfway", "1:10 2:8", "2:2", "2:3", 18);
        days.put("204:2", daysAgo(-9)); show(204, "tt204", "Soon", "1:10 2:8", "1:10", "2:1", 18);
        days.put("205:2", daysAgo(5)); show(205, "tt205", "Behind", "1:10 2:8", "2:2", "2:3", 18);
        home("Alex Sam"); String me = ids.get("Alex"); SharedPreferences f = c.getSharedPreferences("nuvio_connect", 0);
        watch(1, "tt1", 0, 0, 0.5, 5 * DAY); watch(1, "tt2", 0, 0, 0.5, 20 * DAY);
        finish(1, "tt200", 2, 8, 300 * DAY); finish(1, "tt201", 2, 8, 300 * DAY); finish(1, "tt204", 1, 10, 200 * DAY); finish(1, "tt205", 1, 4, 200 * DAY); finish(1, "tt50", 0, 0, 400 * DAY);
        finish(1, "tt202", 1, 4, 8 * DAY); watch(1, "tt203", 2, 1, 0.4, 2 * DAY); finish(1, "tt203", 1, 10, 100 * DAY);
        connect("Alex=n-alex Sam=n-sam"); see("Alex"); f.edit().remove("old:" + me).apply(); asked.clear();
        eq("Weekly S1 E5, Halfway S2 E1, Film One, Film Two", row(), "the first look: the row as always, and the weekly one is new");
        eq(NuvioConnect.CHANGED, look(), "the next one reads what's longer ago"); eq(1, count("sync_pull_watched_items"), "once for both"); truth(asked.toString().contains("\"p_page\":1"), "from the start");
        eq("Weekly S1 E5, Halfway S2 E1, Film One, Back S3 E1, Film Two", row(), "the new season is in, at the day it came out; one of two months ago isn't, nor one still to come, nor one you're far behind in");
        eq("2 10 300", show(item("Back")).replace("9 300", "10 300"), "new episode, its day, and when you watched it stays as it was"); eq(Nuvio.Resume.NEW + " 1 8", show(item("Weekly")).replace(" 0 8", " 1 8"), "the weekly one too"); eq(Nuvio.Resume.CONTINUE + " - 2", show(item("Halfway")), "what you stopped halfway is just that");
        LastLists.State kept0 = new LastLists.State(); kept0.kept.put("p1", new ArrayList<>(Arrays.asList(item("Back")))); eq(item("Back").news, LastLists.parse(null, LastLists.format(kept0)).kept("p1").get(0).news, "its day is written down"); truth(item("Back").news > 0, "and there is one");
        asked.clear(); int t0 = tmdbAsked; eq(NuvioConnect.SAME, look(), "nothing new"); eq(0, count("sync_pull_watch"), "no lists again"); eq(t0, tmdbAsked, "and each series once a day");
        restart(); tmdbDown = true; eq("Weekly S1 E5, Halfway S2 E1, Film One, Back S3 E1, Film Two", row(), "after a restart without internet: as it was"); eq(Nuvio.Resume.NEW + " 10 300", show(item("Back")).replace(" 9 300", " 10 300"), "with its label and its day"); tmdbDown = false;
        eq("", see("Sam"), "Sam didn't watch it"); eq("Weekly S1 E5, Halfway S2 E1, Film One, Back S3 E1, Film Two", see("Alex"), "Alex's is theirs");
        // you watch it: from then on it's an ordinary one
        watch(1, "tt200", 3, 1, 1, 0); eq(NuvioConnect.CHANGED, look(), "watched"); eq("Back S3 E2, Weekly S1 E5, Halfway S2 E1, Film One, Film Two", row(), "the next one, first"); eq(Nuvio.Resume.NEXT + " - 0", show(item("Back")), "no news");
        // a week later what's longer ago is read again, also when nothing else changed
        longAgo(me, NOW - 8 * DAY); asked.clear(); look(); eq(1, count("sync_pull_watched_items"), "a week on"); asked.clear(); look(); eq(0, count("sync_pull_watched_items"), "and then not");
        // your account goes, and so does all of it
        truth(file().contains("old:") && file().contains("news:"), "kept while you're connected"); people.put("n-alex", "1|Alex|pin"); look(); truth(!f.contains("old:" + me) && !f.contains("news:" + me), "a PIN in Nuvio: nothing left of it"); people.put("n-alex", "1|Alex"); connect("Alex=n-alex Sam=n-sam"); look(); NuvioConnect.disconnect(c); truth(!file().contains("old:") && !file().contains("news:"), "nor after disconnecting");
        // weekly again after a break: the one you're at came out in between, and stays news when the next one has come too
        home("Alex"); finish(1, "tt206", 1, 8, 100 * DAY); connect("Alex=n-alex"); c.getSharedPreferences("nuvio_connect", 0).edit().remove("old:p1").apply(); look(); eq("After the break S1 E9", row(), "nine is new, though eleven is out"); eq(Nuvio.Resume.NEW + " 16 100", show(item("After the break")), "at its own day");
        home("Alex"); finish(1, "tt206", 1, 7, 100 * DAY); connect("Alex=n-alex"); c.getSharedPreferences("nuvio_connect", 0).edit().remove("old:p1").apply(); look(); eq("", row(), "one behind: that one came out long ago"); home("Alex"); finish(1, "tt206", 1, 9, 100 * DAY); connect("Alex=n-alex"); c.getSharedPreferences("nuvio_connect", 0).edit().remove("old:p1").apply(); look(); eq("", row(), "a day nobody knows");
        // a day on, and TMDB doesn't answer: as it was; and when only the season's own list doesn't
        home("Alex"); finish(1, "tt206", 1, 8, 100 * DAY); connect("Alex=n-alex"); f = c.getSharedPreferences("nuvio_connect", 0); f.edit().remove("old:p1").apply(); look(); String kept = f.getString("news:p1", ""); truth(NOW - Long.parseLong(kept.replaceAll(".*\\|", "")) < MIN, "an answer is good for a day");
        for (int i = 0; i < 2; i++) { f.edit().putString("news:p1", kept.substring(0, kept.lastIndexOf('|') + 1) + (NOW - 2 * DAY)).apply(); uncached(); String list = i == 0 ? null : tmdb.remove("tv/206/season/1"); tmdbDown = i == 0;
            look(); tmdbDown = false; if (list != null) tmdb.put("tv/206/season/1", list); truth(!f.getString("news:p1", "").endsWith("|" + (NOW - 2 * DAY)), "asked again"); eq("After the break S1 E9", row(), "no answer: as it was"); }
        // a special that aired last says nothing about the next one, nor does its season's first day
        days.put("207:last", daysAgo(2)); show(207, "tt207", "Specials", "0:5 1:20", "0:5", "1:10", 18); days.put("208:1", daysAgo(4)); show(208, "tt208", "First day", "1:10", "1:3", "1:4", 18);
        home("Alex"); finish(1, "tt207", 1, 8, 100 * DAY); finish(1, "tt208", 1, 1, 100 * DAY); connect("Alex=n-alex"); f = c.getSharedPreferences("nuvio_connect", 0); f.edit().remove("old:p1").apply(); look(); truth(f.contains("old:p1"), "what is longer ago is in"); eq("", row(), "neither is news");
        // suggestions: a film and a series can have the same number, and one without a number stays
        tmdb.put("movie/1/external_ids", "{\"imdb_id\":\"tt1\"}"); tmdb.put("movie/2/external_ids", "{\"imdb_id\":\"tt2\"}"); tmdb.put("movie/3/external_ids", "{\"imdb_id\":null}"); tmdb.put("tv/200/external_ids", "{\"imdb_id\":\"tt200\"}");
        java.util.Set<String> seen = new java.util.HashSet<>(Arrays.asList("series|tmdb:3", "movie|tt1", "series|tt200")); List<Nuvio.Item> some = new ArrayList<>(); for (int i = 1; i <= 3; i++) some.add(Streaming.accountTitle(c, "tmdb:" + i, false, true).item); some.add(Streaming.accountTitle(c, "tt200", true, true).item);
        List<Nuvio.Item> left = new ArrayList<>(); List<Nuvio.Item> unsure = new ArrayList<>(); left.addAll(ForYou.unseen(c, some, seen, 9, unsure, new Streaming.Look(true))); eq(0, unsure.size(), "each had its answer"); String l = ""; for (Nuvio.Item x : left) l += x.title + " "; eq("Film Two Film Three ", l, "the one you saw and the series you started go");
        uncached(); tmdbDown = true; eq(2, ForYou.unseen(c, some.subList(0, 3), seen, 2, unsure, new Streaming.Look(true)).size(), "no answer: only to fill what's left"); eq(2, unsure.size(), "it's known that nobody knows, and the rest isn't asked for"); tmdbDown = false;
        // many of them: a few at each look
        home("Alex"); for (int i = 0; i < 10; i++) { days.put((210 + i) + ":2", daysAgo(3 + i)); show(210 + i, "tt" + (210 + i), "Old " + i, "1:3 2:8", "2:1", "2:2", 18); finish(1, "tt" + (210 + i), 1, 3, (100 + i) * DAY); }
        connect("Alex=n-alex"); f = c.getSharedPreferences("nuvio_connect", 0); f.edit().remove("old:p1").apply(); eq("", row(), "nothing yet"); look(); eq(NuvioConnect.A_LOOK, row().split(", ").length, "six at a look"); eq(NuvioConnect.CHANGED, look(), "the rest with the next, though Nuvio has nothing new"); eq("Old 0 S2 E1, Old 1 S2 E1, Old 2 S2 E1, Old 3 S2 E1, Old 4 S2 E1, Old 5 S2 E1, Old 6 S2 E1, Old 7 S2 E1, Old 8 S2 E1, Old 9 S2 E1", row(), "the newest season first");
        // taken out of the row, it stays out
        Map<String, Long> h = new LinkedHashMap<>(); Nuvio.Item gone = item("Old 3"); h.put(HomeActivity.cwHideKey(gone), gone.engaged); U.prefs(c).edit().putString(U.P_CW_HIDDEN, HomeActivity.formatHiddenCw(h)).apply(); truth(!row().contains("Old 3"), "hidden: it stays that way");
    }
    /** What you've seen isn't suggested again, as far as your account says (1.10.1). */
    static void seen() throws Exception {
        home("Alex Sam"); watch(1, "tt1", 0, 0, 0.5, MIN); finish(1, "tt50", 0, 0, 10 * DAY); finish(1, "tmdb:51", 0, 0, 20 * DAY); watch(1, "tt53", 0, 0, 0.5, 30 * DAY); finish(1, "tt54", 1, 1, 40 * DAY); connect("Alex=n-alex Sam=n-sam"); String alex = see("Alex").isEmpty() ? "" : ids.get("Alex");
        eq("[movie|tmdb:51, movie|tt50, series|tt54]", "" + NuvioConnect.seen(c, alex), "finished films and every series"); eq("[]", "" + NuvioConnect.seen(c, ids.get("Sam")), "nobody else's");
        StringBuilder more = new StringBuilder(); for (int i = 50; i < 62; i++) { more.append(i > 50 ? "," : "").append("{\"id\":" + i + ",\"title\":\"Like " + i + "\",\"backdrop_path\":\"/b.jpg\",\"release_date\":\"2020-01-01\",\"vote_average\":7.5,\"vote_count\":900,\"media_type\":\"movie\"}"); tmdb.put("movie/" + i + "/external_ids", "{\"imdb_id\":\"tt" + i + "\"}"); }
        tmdb.put("movie/1/recommendations", "{\"results\":[" + more + "]}"); row(); List<Nuvio.Item> had = new ArrayList<>(last.continueWatching); int rev = Profiles.revision(c), then = last.turn;
        String got = ""; for (Nuvio.Item it : ForYou.build(c, had, null, rev, alex, then).items) got += it.tmdbId + " "; TreeSet<String> all = new TreeSet<>(Arrays.asList(got.trim().split(" "))); eq("[52, 53, 54, 55, 56, 57, 58, 59, 60, 61]", "" + all, "without what you finished; one you stopped halfway and a film with a series' number stay");
        int t0 = tmdbAsked; eq(10, ForYou.build(c, had, null, rev, alex, then).items.size(), "again"); eq(t0, tmdbAsked, "from what was kept");
        finish(1, "tt60", 0, 0, 0); look(); row(); got = ""; for (Nuvio.Item it : ForYou.build(c, had, null, rev, alex, last.turn).items) got += it.tmdbId + " "; truth(!got.contains("60") && got.contains("61"), "one you just finished goes: " + got);
        // on screen on five days, two weeks apart, and never opened
        long today = ForYou.currentDayIndex(); Map<String, long[]> passed = new LinkedHashMap<>(); passed.put("movie:61", new long[] {today - 15, today - 1, 5}); passed.put("movie:59", new long[] {today - 15, today - 1, 4}); U.prefs(c).edit().putString(U.P_FY_SHOWN, ForYou.Passed.text(passed, today)).remove(U.P_FY_CACHE).apply();
        got = ""; for (Nuvio.Item it : ForYou.build(c, had, null, rev, alex, last.turn).items) got += it.tmdbId + " "; truth(!got.contains("61") && got.contains("59"), "it rests, one of four days doesn't: " + got);
        NuvioConnect.disconnect(c); eq("[]", "" + NuvioConnect.seen(c, alex), "disconnected: nothing is known");
    }
    static void passes() throws Exception {
        home("");
        try { soon(() -> NuvioAccount.signIn(MAIL, "wrong")); truth(false, "a wrong password"); } catch (NuvioAccount.Refused ok) { n++; }
        down = 500; try { signIn(); truth(false, "down"); } catch (IOException ok) { n++; } down = 0;
        cut = true; try { signIn(); truth(false, "no answer"); } catch (IOException ok) { eq("null null", ok.getMessage() + " " + ok.getCause(), "the error doesn't say what was asked, or where"); } cut = false;
        eq(null, NuvioAccount.pass(c), "signing in keeps nothing yet"); NuvioAccount.Pass first = signIn(); eq(null, NuvioAccount.pass(c), "not even when it's right"); eq(0, dir("own").list().length, "nor on the TV");
        watch(1, "tt1", 0, 0, 0.5, 5 * MIN); connect("=n-alex");
        String raw = new String(Files.readAllBytes(dir("own").listFiles()[0].toPath()), StandardCharsets.ISO_8859_1);
        for (String s : new String[] {MAIL, WORD, access, refresh, account}) truth(!raw.contains(s) && !file().contains(WORD) && !file().contains(MAIL) && !file().contains(access), "not to be read on the TV: " + s);
        forget(); eq(MAIL, NuvioAccount.pass(c).email, "after a restart it's still signed in"); eq(access, NuvioAccount.pass(c).access, "with the same pass");
        // the TV just started and can't open it for a moment: that's not signed out
        android.util.AtomicFile.busy = true; forget(); eq(null, NuvioAccount.pass(c), "not there yet"); truth(!NuvioAccount.known(), "and it isn't known"); eq(NuvioConnect.ON, NuvioConnect.status(c), "so it doesn't say to sign in"); asked.clear(); eq(NuvioConnect.NO_ANSWER, look(), "nothing to ask with"); eq(0, asked.size(), "so it doesn't");
        android.util.AtomicFile.busy = false; eq(null, NuvioAccount.pass(c), "not tried again at once"); up += 10_000; eq(MAIL, NuvioAccount.pass(c).email, "ten seconds later it's there"); eq(NuvioConnect.ON, NuvioConnect.status(c), "as before");
        // Nuvio ended the first pass before its time
        int p = passes; access = "another"; asked.clear(); eq(NuvioConnect.SAME, look(), "renewed, and asked again"); eq(p + 1, passes, "once"); eq(1, count("token"), "one question"); forget(); eq(access, NuvioAccount.pass(c).access, "the new one is on the TV");
        // about to end by the TV's clock: renewed before asking
        seconds = 30; access = "x"; look(); seconds = 3600; asked.clear(); look(); truth(asked.get(0).startsWith("token?grant_type=refresh_token"), "a pass about to end renews first"); eq(1, count("token"), "and once");
        // no answer to that, too busy, a fault: still signed in
        for (int code : new int[] {500, 429, 400}) { access = "gone"; sayWhenRenewing = code; because = "unexpected_failure"; eq(NuvioConnect.NO_ANSWER, look(), "renewing gives " + code); eq(NuvioConnect.ON, NuvioConnect.status(c), "that ends nothing"); } sayWhenRenewing = 0; eq(NuvioConnect.SAME, look(), "and later it works again");
        // Nuvio says it's over
        access = "gone"; sayWhenRenewing = 400; because = "refresh_token_not_found"; eq(NuvioConnect.NO_ANSWER, look(), "over"); eq(NuvioConnect.SIGN_IN, NuvioConnect.status(c), "sign in again"); eq("Film One", row(), "the last list stays"); eq(MAIL, NuvioAccount.pass(c).email, "whose account it was stays"); eq("", NuvioAccount.pass(c).access + NuvioAccount.pass(c).refresh, "the passes don't");
        asked.clear(); eq(NuvioConnect.NO_ANSWER, look(), "nothing to ask with"); eq(0, asked.size(), "so it doesn't"); forget(); NuvioAccount.pass(c); eq(NuvioConnect.SIGN_IN, NuvioConnect.status(c), "also after a restart"); sayWhenRenewing = 0;
        eq(true, again(), "the same account: everyone is who they were"); eq(NuvioConnect.ON, NuvioConnect.status(c), "connected"); watch(1, "tt2", 0, 0, 0.5, 0); eq(NuvioConnect.CHANGED, look(false), "asked at once"); eq("Film Two, Film One", row(), "and right");
        account = "acc-2"; eq(false, again(), "another account: who is who starts again"); eq("acc-1", NuvioAccount.pass(c).user, "and until then it's the first one");
        // disconnected while Nuvio answers
        account = "acc-1"; access = "gone"; during.put("token?grant_type=refresh_token", () -> NuvioConnect.disconnect(c)); look(); eq(NuvioConnect.OFF, NuvioConnect.status(c), "disconnected stays disconnected"); eq("{}", file(), "nothing kept"); forget(); eq(null, NuvioAccount.pass(c), "nor on the TV"); eq(0, KEYS.size(), "nor its key"); eq(0, dir("own").list().length, "no file");
        eq("", row(), "Continue watching is the TV's again");
        // a TV that lost its key, can't keep one, or is full
        connect("=n-alex"); KEYS.clear(); forget(); NuvioAccount.pass(c); eq(false, NuvioConnect.SIGN_IN == NuvioConnect.status(c), "no key: Android may not be awake yet"); for (int i = 0; i < SignIn.GIVE_UP; i++) { up += 10_000; NuvioAccount.pass(c); } eq(NuvioConnect.SIGN_IN, NuvioConnect.status(c), "the key is lost: sign in again"); eq("Film Two, Film One", row(), "with the list"); eq(true, again(), "and that works"); forget(); eq(NuvioConnect.ON, NuvioConnect.status(c), "for good");
        for (int i = 0; i < 2; i++) { home(""); keyless = i == 0; full = i == 1; NuvioAccount.Pass q = signIn(); eq(false, NuvioConnect.start(c, q), "it can't be kept safe"); eq(null, NuvioAccount.pass(c), "so nobody is signed in"); eq("{}", file(), "or linked"); }
        // signed in again on a TV that's full: nobody is signed in, and who is who stays
        home(""); connect("=n-alex"); access = "gone"; sayWhenRenewing = 400; because = "invalid_grant"; look(); sayWhenRenewing = 0; full = true; eq(false, again(), "it can't be kept"); eq(NuvioConnect.SIGN_IN, NuvioConnect.status(c), "so: sign in again"); full = false; eq(true, again(), "and with room it works"); eq(NuvioConnect.ON, NuvioConnect.status(c), "everyone still is who they were");
        // a new pass that can't be written down, and there's room again later: also after a restart it's the right one
        full = true; access = "gone"; eq(NuvioConnect.SAME, look(), "it works until then"); String kept = access; full = false; eq(NuvioConnect.SAME, look(), "with room"); forget(); eq(kept, NuvioAccount.pass(c).access, "it's on the TV after all"); eq(NuvioConnect.SAME, look(), "and good");
        full = true; access = "gone"; look(); full = false; during.put("sync_pull_profiles", () -> NuvioConnect.disconnect(c)); look(); look(); forget(); eq(null, NuvioAccount.pass(c), "not after you disconnected"); eq(0, dir("own").list().length, "nothing is written down again");
        java.lang.reflect.Method again = NuvioAccount.class.getDeclaredMethod("again", Context.class, NuvioAccount.Pass.class); again.setAccessible(true); again.invoke(null, c, signIn()); eq(null, NuvioAccount.pass(c), "nor by a question that was just being asked"); eq(0, dir("own").list().length, "not on the TV either");
        // just started: how it is with it is said without waiting for the file, and Home reads it off the main thread
        home("Alex"); connect("Alex=n-alex"); forget(); eq(NuvioConnect.ON, NuvioConnect.status(c), "connected"); eq(false, NuvioAccount.known(), "nothing was opened for that"); row(); eq(true, NuvioAccount.known(), "Home did"); NuvioConnect.choose(c, "p1", null); forget(); eq(NuvioConnect.WHO, NuvioConnect.status(c), "who is who"); NuvioConnect.disconnect(c); forget(); eq(NuvioConnect.OFF, NuvioConnect.status(c), "off");
        // only who is who was lost: the sign-in is there already, nothing to write down again
        home("Alex"); connect("Alex=n-alex"); full = true; eq(true, NuvioConnect.start(c, NuvioAccount.pass(c)), "also on a full TV"); full = false; eq(MAIL, NuvioAccount.pass(c).email, "still signed in");
        // a TV that has no room to write down that the first account's lists are gone
        for (int i = 0; i < 2; i++) { home("Alex"); watch(1, "tt1", 0, 0, 0.5, MIN); connect("Alex=n-alex"); eq("Film One", row(), "the first account's"); account = "acc-2"; NuvioAccount.Pass q = signIn(); stuck = true; sealed = i == 1; eq(i == 0, NuvioConnect.start(c, q), "thrown away then, or no new account"); restart(); eq(i == 0 ? "acc-2 {}" : "null", NuvioAccount.pass(c) == null ? "null" : NuvioAccount.pass(c).user + " " + file(), "after a restart never the one's titles under the other"); if (i == 1) eq("acc-1", c.getSharedPreferences("nuvio_connect", 0).getString("user", ""), "they're still the first one's, who can sign in again"); stuck = sealed = false; }
        home("Alex"); watch(1, "tt1", 0, 0, 0.5, MIN); connect("Alex=n-alex"); row(); stuck = true; NuvioConnect.disconnect(c); restart(); eq("null {}", NuvioAccount.pass(c) + " " + file(), "Disconnect on a full TV: gone for good"); stuck = false;
        // another account, and the TV is switched off right after its sign-in was kept
        home("Alex Sam"); watch(1, "tt1", 0, 0, 0.5, MIN); onTv(NUVIO, "On the TV", 2 * MIN); connect("Alex=n-alex Sam=n-sam"); eq("Film One", row(), "the first account's"); account = "acc-2"; eq(true, NuvioConnect.start(c, signIn()), "kept"); forget(); eq("acc-2", NuvioAccount.pass(c).user, "started again: the new one"); eq(NuvioConnect.WHO, NuvioConnect.status(c), "who is who is asked"); eq("{}", file(), "nothing of the first is left"); eq("On the TV", row(), "nor on Home");
        eq(true, NuvioConnect.start(c, NuvioAccount.pass(c)), "that one still counts"); eq(NuvioConnect.WHO, NuvioConnect.status(c), "without signing in again"); NuvioConnect.disconnect(c); eq(NuvioConnect.OFF, NuvioConnect.status(c), "off");
        for (Object[] g : new Object[][] {{400, "{\"error\":\"invalid_grant\"}", true}, {403, "{\"error_code\":\"session_not_found\"}", true}, {401, "{\"code\":\"session_expired\"}", true}, {500, "{\"error_code\":\"session_not_found\"}", false}, {429, "{\"error_code\":\"invalid_grant\"}", false}, {400, "", false}, {400, "<html>", false}, {401, "{\"code\":401}", false}}) eq(g[2], NuvioAccount.gone((Integer) g[0], (String) g[1]), "over? " + g[0] + " " + g[1]);
    }

    /** Who else was asked for: the last one's place, the other way round. */
    static int last(List<String> asked) { for (int i = asked.size() - 1; i >= 0; i--) if (asked.get(i).contains("p_profile_id")) return asked.get(i).contains(":2") ? 1 : 2; return 0; }
    static void people() throws Exception {
        home("Alex Sam Noor");
        watch(1, "tt1", 0, 0, 0.5, 5 * MIN); watch(2, "tt2", 0, 0, 0.5, 4 * MIN); watch(3, "tt100", 1, 1, 0.5, 3 * MIN); onTv(NUVIO, "On the TV", MIN); onTv(OTHER, "Elsewhere", 2 * MIN);
        NuvioAccount.Pass p = signIn(); List<NuvioAccount.Person> all = soon(() -> NuvioAccount.people(p));
        eq(4, all.size(), "everyone in Nuvio"); eq(0xFF1E88E5, all.get(0).color, "with their colour"); eq(0, NuvioAccount.color("blue") | NuvioAccount.color("#12345"), "or none");
        eq("{p1=n-alex, p2=n-sam}", "" + NuvioConnect.guess(Profiles.list(c), all), "the same names");
        String[][] who = {{"alex ", "Alex", "yes"}, {"Alexa", "Alex", "no"}, {"Alex", "Alex,alex", "no"}, {"Alex,ALEX", "Alex", "no"}, {"", "", "no"}, {"Eli", "Eli!", "no"}};
        for (String[] w : who) { List<Profiles.Profile> h = new ArrayList<>(); List<NuvioAccount.Person> t = new ArrayList<>(); int k = 0; for (String s : w[0].split(",")) { Profiles.Profile x = new Profiles.Profile("p" + ++k, "x", 0, ""); x.name = s; h.add(x); } for (String s : w[1].split(",")) t.add(new NuvioAccount.Person("n" + ++k, k, s.replace("!", ""), 0, s.endsWith("!"))); eq(w[2].equals("yes") ? 1 : 0, NuvioConnect.guess(h, t).size(), w[0] + " and " + w[1]); }

        NuvioConnect.connect(c, p, Collections.singletonMap("p1", "n-eli"), all); eq("{}", "" + NuvioConnect.links(c), "a PIN: no link, whoever asks for it"); NuvioConnect.disconnect(c);
        connect("Alex=n-alex Sam=n-sam");
        eq("Elsewhere, Film One", see("Alex"), "Alex's, and other apps stay"); eq("Elsewhere, Film Two", see("Sam"), "Sam's"); eq("On the TV, Elsewhere", see("Noor"), "not linked: the TV's own, as before");
        for (int i = 1; i < 3; i++) { Profiles.switchTo(c, ids.get(i == 1 ? "Alex" : "Sam")); asked.clear(); NuvioConnect.lookAll(c, null); settle(); String first = ""; for (String a : asked) if (first.isEmpty() && a.contains("p_profile_id")) first = a; truth(first.contains("\"p_profile_id\":" + i), "whoever is on goes first: " + first); eq(i, last(asked), "and nobody is left out: " + asked); }
        Profiles.switchTo(c, ids.get("Alex")); row(); Nuvio.Result home = last; Profiles.switchTo(c, ids.get("Sam")); home.turn = -1; LastLists.atSwitch(c, home); eq("Elsewhere, Film Two", names(home), "right at the switch, nothing of Alex"); eq(NuvioConnect.turn(), home.turn, "and For you goes by these from now on");
        Profiles.switchTo(c, ids.get("Noor")); LastLists.atSwitch(c, home); truth(!names(home).contains("Film"), "and nothing of Sam");
        see("Alex"); Nuvio.Item film = item("Film One"); eq("", U.prefs(c).getString(U.P_CW_OWNERS, "").contains("Film One") ? "written down" : "", "not in who watches what"); String whose = U.prefs(c).getString(U.P_CW_OWNERS, ""); Map<String, Profiles.CwOwners.Entry> say = new HashMap<>(); Profiles.CwOwners.autoAssignNew(say, new HashSet<>(Collections.singletonList("x")), Collections.singletonList(Profiles.cwTitleKey(film)), ids.get("Sam"), true, NOW); String sams = Profiles.CwOwners.format(say); truth(sams.contains(ids.get("Sam")), "once Sam's, in the TV's own list"); U.prefs(c).edit().putString(U.P_CW_OWNERS, sams).apply(); eq("Elsewhere, Film One", row(), "that doesn't hide it"); Profiles.claimCwOnOpen(c, film); eq(sams, U.prefs(c).getString(U.P_CW_OWNERS, ""), "nor does opening it change whose it was"); U.prefs(c).edit().putString(U.P_CW_OWNERS, whose).apply(); truth(!("" + c.getSharedPreferences("last_lists", 0).getAll()).contains("Film One"), "nor in the lists kept of the TV's own");

        // chosen again: a taken one moves
        NuvioConnect.choose(c, ids.get("Noor"), NuvioConnect.find(all, "n-sam")); eq("[p1, p3]", "" + NuvioConnect.links(c).keySet(), "Sam's goes to Noor"); eq("Elsewhere", see("Noor"), "clean at first"); truth(!file().contains("read:p2") && !file().contains("row:p2"), "nothing of it stays with Sam"); eq(NuvioConnect.CHANGED, look(false), "asked at once"); eq("Elsewhere, Film Two", row(), "hers now");
        NuvioConnect.choose(c, ids.get("Noor"), null); eq(null, NuvioConnect.link(c, ids.get("Noor")), "or nobody"); eq("On the TV, Elsewhere", see("Noor"), "as without");

        // chosen again while the lists come in
        see("Alex"); watch(1, "tt10", 0, 0, 0.5, 0); up += 9 * MIN; List<NuvioAccount.Person> now = all; during.put("sync_pull_watched_items", () -> NuvioConnect.choose(c, "p1", NuvioConnect.find(now, "n-mila"))); look(true); truth(!file().contains("tt10"), "a late answer is thrown away"); eq(NuvioConnect.CHANGED, look(true), "the next look"); eq("Elsewhere, Show S1 E1", row(), "is the new one's");
        // Nuvio gives a place to someone else, before a look and while the lists come in
        people.put("n-mila", "1|Mila"); people.put("n-alex", "3|Alex"); look(); eq(NuvioConnect.GONE, NuvioConnect.link(c, "p1").state, "at another place: choose again"); truth(!file().contains("read:p1"), "nothing kept"); truth(row().contains("On the TV"), "as without Connect");
        people.put("n-mila", "3|Mila"); people.put("n-alex", "1|Alex"); look(); eq(NuvioConnect.OPEN, NuvioConnect.link(c, "p1").state, "back where it was"); eq("Elsewhere, Show S1 E1", row(), "right again");
        watch(3, "tt11", 0, 0, 0.5, 0); during.put("sync_pull_watched_items", () -> { people.remove("n-mila"); people.put("n-new", "3|New"); }); look(); truth(!file().contains("tt11"), "someone new at that place: their list isn't kept"); eq(NuvioConnect.GONE, NuvioConnect.link(c, "p1").state, "choose again"); people.remove("n-new"); people.put("n-mila", "3|Mila"); look();
        // a PIN
        people.put("n-mila", "3|Mila|pin"); eq(NuvioConnect.CHANGED, look(), "closed"); eq("Elsewhere", row(), "nothing of it, also not from the TV"); truth(!file().contains("read:p1") && !file().contains("row:p1"), "nor kept"); eq(NuvioConnect.PIN, NuvioConnect.link(c, "p1").state, "the link stays"); asked.clear(); look(); eq(1, asked.size(), "then it only asks whether that changed"); people.put("n-mila", "3|Mila"); eq(NuvioConnect.CHANGED, look(), "open again"); truth(row().contains("Show S1 E1"), "with everything");
        people.put("n-mila", "3|Milla"); look(); eq("Milla", NuvioConnect.link(c, "p1").name, "another name");
        eq(false, NuvioConnect.guess(Profiles.list(c), soon(() -> NuvioAccount.people(c))).containsValue("n-eli"), "someone with a PIN is never filled in");

        // people in Vesper come and go
        Profiles.delete(c, "p2"); Profiles.delete(c, "p1"); eq("{}", "" + NuvioConnect.links(c), "deleted: not linked"); truth(!file().contains("p1"), "nothing left of them"); eq(NuvioConnect.WHO, NuvioConnect.status(c), "nobody linked: who is who?");
        NuvioConnect.connect(c, NuvioAccount.pass(c), Collections.singletonMap("p3", "n-alex"), all); eq(NuvioConnect.ON, NuvioConnect.status(c), "chosen"); Profiles.turnOff(c); eq(NuvioConnect.WHO, NuvioConnect.status(c), "people switched off"); eq(MAIL, NuvioAccount.pass(c).email, "still signed in"); truth(!file().contains("link:"), "no links");
        LastLists.clear(c); eq(NuvioConnect.WHO, NuvioConnect.status(c), "a backup put back: the same"); eq(true, file().contains("acc-1"), "whose account stays known");
    }

    /** What a start gives along of a title's pictures, as Nuvio's own cards do (1.10.2, GitHub #35). */
    static String pictures(Intent i, Nuvio.Item it) { Streaming.withPictures(i, it); return i.extras.toString().replace("https://image.tmdb.org/t/p/", ""); }

    static String bare(Intent i) { Map<String, Object> m = new TreeMap<>(i.extras); m.keySet().removeAll(Arrays.asList("logo", "poster", "backdrop")); return "" + m; }

    static void pictures() {
        String t = "https://image.tmdb.org/t/p/";
        Nuvio.Item it = new Nuvio.Item(); it.title = "Film"; it.type = "movie"; it.tmdbId = 1; it.imdbId = "tt1";
        eq("{}", pictures(new Intent(), it), "nothing known: nothing given, and it starts as before");
        it.logo = t + "w1280/l.png"; it.poster = t + "original/b.jpg"; it.posterTall = t + "w342/p.jpg";
        eq("{backdrop=w1280/b.jpg, logo=w500/l.png, poster=w500/p.jpg}", pictures(new Intent(), it), "its logo and pictures, in the sizes Nuvio asks for itself");
        it.wide = t + "w1280/wide.jpg"; eq("{backdrop=w1280/wide.jpg, logo=w500/l.png, poster=w500/p.jpg}", pictures(new Intent(), it), "TMDB's own wide one first");
        eq("{backdrop=theirs, logo=theirs too, poster=w500/p.jpg}", pictures(new Intent().putExtra("backdrop", "theirs").putExtra("logo", "theirs too").putExtra("poster", ""), it), "what its app's own card says stays; only what's missing is filled in");
        it.guessed = true; it.tmdbId = 0; it.matchId = 9; it.matchType = "movie"; eq("{}", pictures(new Intent(), it), "found by its name only: they could be a namesake's");
        it = new Nuvio.Item(); it.title = "Film"; it.addonArt = true; it.logo = "https://api.ratings.example/KEY/logo.png"; it.poster = "https://api.ratings.example/KEY/b.jpg"; it.posterTall = "https://addon.example/cfg=SECRET/p.jpg";
        eq("{}", pictures(new Intent(), it), "a link that may hold somebody's key goes nowhere");
        it.logo = "https://live.metahub.space/logo/medium/tt1/img"; it.poster = it.posterTall = "https://images.metahub.space/poster/medium/tt1/img";
        eq("{logo=https://live.metahub.space/logo/medium/tt1/img, poster=https://images.metahub.space/poster/medium/tt1/img}", pictures(new Intent(), it), "an add-on's public ones do; its poster isn't a wide picture too");
        it.posterTall = null; it.intentUri = "intent:x"; eq("{logo=https://live.metahub.space/logo/medium/tt1/img}", pictures(new Intent(), it), "another app's own picture can be a tall one");
        it.wide = t + "w1280/wide.jpg"; eq("{backdrop=w1280/wide.jpg, logo=https://live.metahub.space/logo/medium/tt1/img}", pictures(new Intent(), it), "TMDB's wide one then");
    }

    static void opening() throws Exception {
        pictures();
        home("Alex Sam"); watch(1, "tt100", 1, 10, 1, 5 * MIN); watch(1, "tt1", 0, 0, 0.5, 6 * MIN); watch(2, "tt2", 0, 0, 0.5, 4 * MIN);
        Apps.launchPackage(c, NUVIO); connect("Alex=n-alex Sam=n-sam"); see("Alex"); NuvioConnect.cameBack();
        eq(true, Nuvio.open(c, item("Show")), "it opens");
        Intent i = c.opened.get(c.opened.size() - 1);
        eq("{contentId=tt100, contentType=series, episode=1, launchMode=stream, name=Show, season=2, videoId=tt100:2:1}", bare(i), "on the next episode, as Nuvio's own cards start it"); eq(NUVIO, i.getComponent().getPackageName(), "in Nuvio");
        truth((i.flags & 0x8000) != 0, "fresh, once after connecting: it asks who's watching"); eq(true, NuvioConnect.cameBack(), "back from Nuvio: look at once"); eq(false, NuvioConnect.cameBack(), "once");
        Nuvio.open(c, item("Film One")); i = c.opened.get(c.opened.size() - 1); eq("{contentId=tt1, contentType=movie, launchMode=stream, name=Film One, videoId=tt1}", bare(i), "a film"); truth((i.flags & 0x8000) == 0, "not fresh again: Alex opened it last"); eq("https://image.tmdb.org/t/p/w1280/b1.jpg https://image.tmdb.org/t/p/w500/p1.jpg null", i.extras.get("backdrop") + " " + i.extras.get("poster") + " " + i.extras.get("logo"), "with its pictures; its logo isn't known yet, and nothing waits for it");
        Nuvio.Item named = item("Film One"); named.logo = "https://image.tmdb.org/t/p/w1280/l1.png"; Nuvio.open(c, named); eq("https://image.tmdb.org/t/p/w500/l1.png", c.opened.get(c.opened.size() - 1).extras.get("logo"), "once Home has shown it, with its logo");
        watch(1, "tmdb:3", 0, 0, 0.5, MIN); look(true); Nuvio.open(c, item("Film Three")); eq("tmdb:3", c.opened.get(c.opened.size() - 1).extras.get("contentId"), "a film without an IMDb number opens too");
        U.prefs(c).edit().putString(U.P_PLAYER_PKG, OTHER).apply(); c.pm.has.add(OTHER); Streaming.open(c, item("Film One")); eq(NUVIO, c.opened.get(c.opened.size() - 1).getComponent().getPackageName(), "also with another app as your player: your place is in Nuvio"); U.prefs(c).edit().remove(U.P_PLAYER_PKG).apply();
        // a Nuvio app that only goes by IMDb numbers: a film it can't have opens the way it always did
        String ke = "com.nuvio.tv.ke"; c.pm.has.remove(NUVIO); c.pm.has.add(ke); U.clearNuvioCache(); Nuvio.open(c, item("Film One")); i = c.opened.get(c.opened.size() - 1); eq(ke + " tt1", i.getComponent().getPackageName() + " " + i.extras.get("contentId"), "one it can have: its streams");
        int had = c.opened.size(); Nuvio.open(c, item("Film Three")); for (Intent o : c.opened.subList(had, c.opened.size())) eq(null, o.extras.get("contentId"), "one it can't: not by a number it doesn't know");
        // both here: the one used last, also when only the other one's titles are on the TV's own list (1.10.1)
        c.pm.has.add(NUVIO); U.clearNuvioCache(); List<Map<String, Object>> was = tv;
        for (String[] w : new String[][] {{ke, NUVIO}, {NUVIO, ke}}) {
            tv = new ArrayList<>(); onTv(w[1], "Theirs", MIN);
            U.prefs(c).edit().putLong("last_" + w[0], 9).putLong("last_" + w[1], 8).apply();
            Nuvio.Item one = item("Film One");
            eq(w[0], one.pkg, "an account's title goes to the one used last"); eq(w[1], last.from, "the TV's list has the other's"); truth(!names(last).contains("Theirs"), "which the account's take the place of");
            Nuvio.open(c, one); eq(w[0], c.opened.get(c.opened.size() - 1).getComponent().getPackageName(), "and it opens there"); eq(w[0], NuvioConnect.app(c), "which a page that stays up asks for again");
        }
        U.prefs(c).edit().remove("last_" + ke).remove("last_" + NUVIO).apply(); tv = was; c.pm.has.remove(ke); U.clearNuvioCache();
        NuvioConnect.choose(c, "p1", new NuvioAccount.Person("n-mila", 3, "Mila", 0, false)); Apps.launchPackage(c, NUVIO); truth((c.opened.get(c.opened.size() - 1).flags & 0x8000) != 0, "another profile chosen: fresh once"); Apps.launchPackage(c, NUVIO); truth((c.opened.get(c.opened.size() - 1).flags & 0x8000) == 0, "once");
        // no Nuvio on this TV: the row is there, and opens in your player
        see("Sam"); c.pm.has.remove(NUVIO); c.pm.has.add("com.stremio.one"); U.clearNuvioCache(); eq("Film Two", row(), "without the Nuvio app too"); Nuvio.Result home = last; Profiles.switchTo(c, "p1"); LastLists.atSwitch(c, home); eq("", names(home), "and a switch takes it out there too"); see("Sam"); int k = c.opened.size(); Nuvio.open(c, item("Film Two")); eq(k + 1, c.opened.size(), "it opens"); eq("com.stremio.one", c.opened.get(k).getPackage(), "in the player there is");
    }

    /** An add-on: "Name; type id name; type id name!" ("!": it needs a genre, "?": a word to search for). */
    static void addon(String at, String says) {
        String[] s = says.split("; "); List<String> l = new ArrayList<>();
        for (int i = 1; i < s.length; i++) { String[] f = s[i].split(" ", 3); String name = f[2].replaceAll("[!?]$", ""); l.add("{\"type\":\"" + f[0] + "\",\"id\":\"" + f[1] + "\",\"name\":\"" + name + "\"" + (f[2].endsWith("!") ? ",\"extra\":[{\"name\":\"genre\",\"isRequired\":true}]" : f[2].endsWith("?") ? ",\"extra\":[{\"name\":\"search\",\"isRequired\":true}]" : "") + "}"); }
        manifests.put(at + "/manifest.json", "{\"id\":\"id." + at + "\",\"name\":\"" + s[0].replace("*", "") + "\",\"version\":\"1\",\"resources\":[\"catalog\"],\"types\":[\"movie\",\"series\"],\"catalogs\":[" + String.join(",", l) + "]" + (s[0].endsWith("*") ? ",\"behaviorHints\":{\"configurationRequired\":true}" : "") + "}");
    }
    static NuvioLists lists() throws Exception { NuvioLists l = new NuvioLists(c); final boolean[] came = {false}; l.came = () -> came[0] = true; asking(l); truth(came[0], "it says when it's there"); return l; }
    static void asking(NuvioLists l) throws Exception { for (int i = 0; i < 3000 && !l.done(); i++) { settle(); if (!l.done()) Thread.sleep(2); } truth(l.done(), "it ends"); settle(); }
    static String shown(NuvioLists l) { List<String> s = new ArrayList<>(); List<NuvioLists.Found> all = l.all(c); for (NuvioLists.Found f : all) s.add(f.name + (f.series ? " (s" : " (f") + (f.under(all).contains(f.addon) ? ", " + f.addon : "") + ")"); return String.join(", ", s); }
    static NuvioLists.Found found(NuvioLists l, String name) { for (NuvioLists.Found f : l.all(c)) if (f.name.equals(name)) return f; throw new AssertionError(name + " isn't in " + shown(l)); }
    static String saved() { return "" + U.prefs(c).getAll() + logged; }

    static void yourLists() throws Exception {
        home("Alex Sam"); addons.put(1, new ArrayList<>(Arrays.asList("one-SECRET|true", "off|false", "down|true", "two/manifest.json|true", "one-SECRET/manifest.json|true", "three|true"))); addons.put(2, new ArrayList<>(Arrays.asList("sam|true")));
        addon("one-SECRET", "One; movie top Top; series top Top; movie s Search?; tv news News; movie g By genre!; series x Nordic"); addon("off", "Off; movie o Off"); addon("two", "Two; movie top Top; anime a Anime; movie calm Calm"); addon("three", "Three*; movie n Not set up"); addon("sam", "Sams; movie sam For Sam");
        eq(0, lists().all(c).size(), "nobody's connected"); eq("[]", "" + asked, "then nothing is asked");
        connect("Alex=n-alex Sam=n-sam"); Profiles.switchTo(c, "p1"); asked.clear(); addonAsked.clear(); NuvioLists l = lists();
        eq("Top (f, One), Top (s), Nordic (s), Top (f, Two), Calm (f)", shown(l), "films and series, in Nuvio's order: not what's off, down, for television, not set up yet, or needs an answer first; two alike say whose they are");
        eq(1, count("GET addons"), "the add-ons once"); eq(4, addonAsked.size(), "and each of them once: " + addonAsked.size()); eq(null, U.prefs(c).getString("addons_list", null), "looking keeps nothing");
        // picked
        List<NuvioLists.Found> got = new ArrayList<>(); String wrong1 = l.add(c, new ArrayList<>(Arrays.asList(found(l, "Calm"), found(l, "Nordic"))), got); eq(null, wrong1, "nothing went wrong"); eq(2, got.size(), "both"); eq("[Two, One]", names(Addons.list(c)), "only their add-ons are here now"); eq(2, Addons.parseShelf(U.prefs(c).getString(Addons.P_SHELF, "")).size(), "and only those two lists");
        List<Addons.HomeList> on = new ArrayList<>(); List<String> keys = Addons.parseShelf(U.prefs(c).getString(Addons.P_SHELF, "")); for (String k : keys) for (Addons.HomeList h : Addons.homeLists(c)) if (h.key.equals(k)) on.add(h); eq("Calm Nuvio, Nordic Nuvio", on.stream().map(h -> h.name.split(" \u00b7")[0] + " " + h.addonName).collect(java.util.stream.Collectors.joining(", ")), "the very lists Home knows, from Nuvio, in the order you ticked them");
        eq("Top (f, One), Top (s), Top (f, Two)", shown(l), "what's on Home isn't asked again"); eq("Top (f, One), Top (s), Top (f, Two)", shown(lists()), "nor another time"); restart(); eq("Nuvio", Addons.homeLists(c).get(0).addonName, "also after a restart");
        truth(asked.stream().noneMatch(s -> s.contains("push") || s.contains("set_") || s.contains("delete")), "nothing changes in Nuvio"); truth(!("" + logged).contains("SECRET"), "an address is never written in the log"); truth(!("" + asked).contains("SECRET"), "nor sent to Nuvio");
        // one you added yourself keeps its own name
        home("Alex"); addons.put(1, new ArrayList<>(Arrays.asList("one-SECRET|true"))); addon("one-SECRET", "One; movie top Top; movie calm Calm"); connect("Alex=n-alex"); Addons.add(c, host + "one-SECRET"); l = lists(); eq("Top (f), Calm (f)", shown(l), "its lists are offered too"); got.clear(); eq(null, l.add(c, l.all(c), got), "added"); eq("One", Addons.homeLists(c).get(0).addonName, "from the add-on you know");
        // it went down since; the other still comes
        home("Alex"); addons.put(1, new ArrayList<>(Arrays.asList("one-SECRET|true", "two|true"))); addon("one-SECRET", "One; movie top Top; movie calm Calm"); addon("two", "Two; series n Nordic"); connect("Alex=n-alex"); l = lists(); manifests.remove("one-SECRET/manifest.json"); addonAsked.clear(); got.clear(); wrong1 = l.add(c, l.all(c), got); eq("One: text", wrong1, "whose, and what"); eq("[Nordic]", "[" + got.get(0).name + "]", "the other is there"); eq(1, got.size(), "only that one"); eq("[one-SECRET/manifest.json, two/manifest.json]", "" + addonAsked, "one that doesn't answer isn't asked for each of its lists"); eq("[Two]", names(Addons.list(c)), "and isn't kept");
        // someone who uses the first one's add-ons; someone else's stay theirs; a PIN; Nuvio down
        home("Alex Sam"); addons.put(1, new ArrayList<>(Arrays.asList("one|true"))); addons.put(2, new ArrayList<>(Arrays.asList("sam|true"))); addon("one", "One; movie top Top"); addon("sam", "Sams; movie sam For Sam"); connect("Alex=n-alex Sam=n-sam"); Profiles.switchTo(c, ids.get("Sam")); eq("For Sam (f)", shown(lists()), "Sam's own"); shares.add("n-sam"); eq("Top (f)", shown(lists()), "the first one's, as in Nuvio");
        people.put("n-sam", "2|Sam|pin"); eq("", shown(lists()), "a PIN since: not opened"); people.remove("n-sam"); eq("", shown(lists()), "gone there"); Profiles.switchTo(c, "p1"); down = 503; eq("", shown(lists()), "down: no lists, no fuss"); down = 0; access = "gone"; eq("Top (f)", shown(lists()), "an old pass is renewed first");
        // room
        home("Alex"); List<String> many = new ArrayList<>(); for (int i = 0; i < 9; i++) { many.add("m" + i + "|true"); addon("m" + i, "M" + i + "; movie a A" + i + "; movie b B" + i); } addons.put(1, many); connect("Alex=n-alex"); l = lists(); eq(18, l.all(c).size(), "all of nine add-ons"); List<NuvioLists.Found> picked = new ArrayList<>(); for (int i = 0; i < 6; i++) { eq(null, NuvioLists.full(c, picked, found(l, "A" + i)), "room for " + i); picked.add(found(l, "A" + i)); }
        truth(NuvioLists.full(c, picked, found(l, "A6")) != null, "a seventh add-on: no"); eq(null, NuvioLists.full(c, picked, found(l, "B0")), "one more of an add-on that comes already: yes"); for (int i = 0; i < 4; i++) picked.add(found(l, "B" + i)); truth(NuvioLists.full(c, picked, found(l, "B4")) != null, "an eleventh list: no"); got.clear(); NuvioLists.Found b4 = found(l, "B4"); eq(null, l.add(c, picked, got), "ten lists"); eq("10 6", got.size() + " " + Addons.list(c).size(), "all there"); truth(NuvioLists.full(c, new ArrayList<>(), b4) != null, "and that's it");
        eq("", shown(l), "with ten lists on Home nothing is asked"); U.prefs(c).edit().putString(Addons.P_SHELF, "").apply(); eq("A0 B0 A1 B1 A2 B2 A3 B3 A4 B4 A5 B5", l.all(c).stream().map(f -> f.name).collect(java.util.stream.Collectors.joining(" ")), "six add-ons are here: only what those have");
        // the setup left and opened again meanwhile: two batches that fitted each by itself
        home("Alex"); addons.put(1, new ArrayList<>(Arrays.asList("one|true"))); String twelve = "One"; for (int i = 0; i < 12; i++) twelve += "; movie l" + i + " L" + i; addon("one", twelve); connect("Alex=n-alex"); l = lists(); List<NuvioLists.Found> all12 = l.all(c); eq(12, all12.size(), "twelve");
        got.clear(); eq(null, l.add(c, new ArrayList<>(all12.subList(0, 8)), got), "the first eight"); eq(8, got.size(), "all of them"); got.clear(); truth(l.add(c, new ArrayList<>(all12.subList(8, 12)), got) != null, "no room for four more: said"); eq("2 10", got.size() + " " + Addons.parseShelf(U.prefs(c).getString(Addons.P_SHELF, "")).size(), "only what's there counts");
        // Home was pressed while an add-on was slow, and someone else is on by then
        for (int when = 0; when < 2; when++) { home("Alex Sam"); addons.put(1, new ArrayList<>(Arrays.asList("one|true", "two|true"))); addon("one", "One; movie top Top"); addon("two", "Two; movie calm Calm"); connect("Alex=n-alex Sam=n-sam"); Profiles.switchTo(c, "p1"); l = lists(); List<NuvioLists.Found> both = l.all(c); eq(2, both.size(), "two"); got.clear();
            if (when == 0) Profiles.switchTo(c, ids.get("Sam")); else whileSlow = () -> Profiles.switchTo(c, ids.get("Sam")); addonAsked.clear(); eq(null, l.add(c, both, got), "nothing to say"); eq("[] " + when, got + " " + addonAsked.size(), "none of them, and no more is asked: " + when); eq("", U.prefs(c).getString(Addons.P_SHELF, ""), "Sam's Home stays Sam's"); Profiles.switchTo(c, "p1"); eq("", U.prefs(c).getString(Addons.P_SHELF, ""), "nor half of it at Alex"); }
        // a great many
        home("Alex"); many = new ArrayList<>(); for (int i = 0; i < 40; i++) { many.add("k" + i + "|true"); addon("k" + i, "K" + i + "; movie a A; movie b B; movie c C; movie d D; movie e E"); } addons.put(1, many); connect("Alex=n-alex"); addonAsked.clear(); l = lists(); eq(NuvioLists.ADDONS + " " + NuvioLists.MOST, addonAsked.size() + " " + l.all(c).size(), "only so many are read, and shown");
        fullTv();
    }
    static String names(List<Addons.Addon> l) { List<String> s = new ArrayList<>(); for (Addons.Addon x : l) s.add(x.name); return "" + s; }

    /** A backup is put back on a TV that turns out to be full at write {@code at}: how it ended, and what's on the TV now and after a restart. */
    static String restoreFull(int at, boolean once) throws Exception {
        home("Alex Sam"); String sam = ids.get("Sam");
        Profiles.profilePrefs(c, "p1").edit().putString("watchlist", "Alex's").putStringSet("some", new HashSet<>(Arrays.asList("a", "b"))).putLong("when", 5L).putBoolean("yes", true).putFloat("half", 0.5f).commit(); Profiles.profilePrefs(c, sam).edit().putString("watchlist", "Sam's").commit();
        U.prefs(c).edit().putString("home_mark", "before").putInt("n", 3).commit();
        for (SharedPreferences p : c.files.values()) ((Prefs) p).written();
        final String was = all(); final int[] writes = {0};
        writing = new Runnable() { public void run() { stuck = once ? ++writes[0] == at : ++writes[0] >= at; writing = this; } };
        org.json.JSONObject shared = new org.json.JSONObject("{\"home_mark\":{\"t\":\"s\",\"v\":\"backup\"}}"), root = new org.json.JSONObject("{\"profileStores\":{\"p1\":{\"watchlist\":{\"t\":\"s\",\"v\":\"the backup's\"}}}}");
        java.lang.reflect.Method m = Backup.class.getDeclaredMethod("restoreLocked", Context.class, org.json.JSONObject.class, org.json.JSONObject.class); m.setAccessible(true);
        int g = Backup.restoreGeneration(); String end;
        try { m.invoke(null, c, root, shared); end = "done"; } catch (java.lang.reflect.InvocationTargetException e) { end = e.getCause() instanceof IllegalArgumentException ? "refused" : "" + e.getCause(); }
        writing = null; stuck = false; eq("refused", end, "it says so"); eq(2, Backup.restoreGeneration() - g, "Home reads it all again");
        String now = all().equals(was) ? "as it was" : all(); restart(); if (once) eq(was, all(), "and after a restart, all of it"); return end + ", " + now + ", Sam after a restart: " + Profiles.profilePrefs(c, sam).getString("watchlist", "gone") + ", Home: " + U.prefs(c).getString("home_mark", "gone");
    }
    static String all() { return U.prefs(c).getAll() + " " + Profiles.profilePrefs(c, "p1").getAll() + " " + Profiles.profilePrefs(c, ids.get("Sam")).getAll(); }
    static void fullTv() throws Exception {
        // 1 the first list, 2 Home's settings, 3 whoever is on, 4 the lists of who isn't in the backup
        for (int at = 1; at <= 4; at++) {
            eq("refused, as it was, Sam after a restart: Sam's, Home: before", restoreFull(at, true), "no room for a moment, at write " + at);
            eq("refused, as it was", restoreFull(at, false).split(", Sam")[0], "no room from write " + at + " on");
        }
    }

    public static void main(String[] a) throws Exception {
        host = "http://127.0.0.1:" + a[1] + "/addon/"; work = new File(a[0]); Security.addProvider(new Android());
        Tr.use(new Tr.Source() {
            public String text(int id, boolean english) { return id == R.string.episode_code ? "S%1$s E%2$s" : "text"; } public String plural(int id, int count, boolean english) { return "text"; } public Locale locale() { return Locale.ROOT; }
        });
        for (int i = 0; i < 2; i++) {
            final boolean n = i == 0; HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", Integer.parseInt(a[1 + i])), 0);
            s.createContext("/", x -> { try { if (n) nuvio(x); else tmdb(x); } catch (RuntimeException e) { wrong.add("" + e); } finally { x.close(); } }); s.setExecutor(Executors.newFixedThreadPool(4)); s.start();
        }
        try {
            titles(); rule(); history(); seasons(); seen(); asking(); passes(); turns(); people(); opening(); yourLists();
            eq("[]", "" + wrong, "everything asked the way Nuvio's page says");
            System.out.println("PASS: Nuvio Connect, against a pretend Nuvio and a pretend TMDB (" + n + " checks)");
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(1); // the two servers would keep it waiting
        }
        System.exit(0);
    }
}
"""


def port():
    with socket.socket() as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


java = os.environ.get("JAVA_HOME")
tool = lambda name: os.path.join(java, "bin", name) if java else shutil.which(name)
with tempfile.TemporaryDirectory() as d:
    copy, fakes, own, probe = (Path(d) / n for n in ("copy", "fakes", "own", "probe"))
    for p in (copy, fakes, own, probe):
        p.mkdir()
    ports = port(), port()
    for f in ("NuvioAccount.java", "NuvioConnect.java", "Streaming.java", "LastLists.java", "Profiles.java", "Apps.java", "Nuvio.java", "HomeActivity.java", "ForYou.java", "SignIn.java"):
        text = re.sub(r'String APP = "\w+"', 'String APP = ""', (src / f).read_text(encoding="utf-8"))  # nothing in here asks as Vesper
        for host, p in (("https://api.nuvio.tv", ports[0]), ("https://api.themoviedb.org", ports[1])):
            text = text.replace(host, f"http://127.0.0.1:{p}")
        text = text.replace("static void accountChanged() {", "static int heard; static void accountChanged() { heard++;")
        (copy / f).write_text(text, encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-cp", f"{classes}:{jar}", "-d", str(own)] + [str(f) for f in sorted(copy.iterdir())], check=True, stderr=subprocess.DEVNULL)
    for name, text in {**FAKE, **{f"org/json/{k}.java": "package org.json;\n" + v for k, v in JSON.items()}}.items():
        (fakes / "src" / name).parent.mkdir(parents=True, exist_ok=True)
        (fakes / "src" / name).write_text(text, encoding="utf-8")
    (probe / "Probe.java").write_text(PROBE, encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-cp", f"{own}:{classes}:{jar}", "-d", str(fakes)]
                   + [str(fakes / "src" / n) for n in FAKE] + [str(fakes / f"src/org/json/{k}.java") for k in JSON] + [str(probe / "Probe.java")], check=True)
    # nodelay: without it Java's little server holds back every answer for 40 ms on Linux, and there are thousands (GitHub's computer)
    sys.exit(subprocess.run([tool("java"), "-Dsun.net.httpserver.nodelay=true", "-cp", f"{fakes}:{own}:{classes}:{jar}", "com.vesper.home.Probe", str(Path(d) / "tv"), str(ports[0]), str(ports[1])], timeout=180).returncode)
