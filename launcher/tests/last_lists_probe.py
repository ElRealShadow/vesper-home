"""Everyone's last Continue watching list, and Nuvio opened fresh after a switch (1.10): the app's own code on a pretend TV.

LastLists.java, Profiles.java, Apps.java, Nuvio.java, HomeActivity.java and Backup.java are compiled as they are; the TV's Continue
watching list, the saved settings, the installed apps and starting one are small stand-ins. The homes are the ones the
rule was tried on (28 December 2026), with whose films they are written down by hand. What it can't tell: how Nuvio itself
fills that list, and whether it asks who's watching.
"""
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or (Path.home() / ("Library/Android/sdk" if sys.platform == "darwin" else "Android/Sdk")))
jars = sorted((sdk / "platforms").glob("android-3*/android.jar"))
jar = next((j for j in jars if "android-30" in str(j)), jars[-1])
classes = root / "launcher/build/classes"

FAKE = {}
FAKE["android/content/Context.java"] = """package android.content;
import java.util.*;
public class Context {
    public final Map<String, SharedPreferences> files = new TreeMap<>(); public final android.content.pm.PackageManager pm = new android.content.pm.PackageManager();
    public final List<Intent> opened = new ArrayList<>(); public boolean refuses, refusesGrow; public int access = 0;
    public Context getApplicationContext() { return this; } public String getPackageName() { return "com.vesper.home"; }
    public SharedPreferences getSharedPreferences(String n, int m) { if (!files.containsKey(n)) files.put(n, new com.vesper.home.Probe.Prefs()); return files.get(n); }
    public android.content.pm.PackageManager getPackageManager() { return pm; } public ContentResolver getContentResolver() { return new ContentResolver(); }
    public int checkSelfPermission(String p) { return access; } public java.io.File getFilesDir() { return new java.io.File("/nowhere"); }
    public java.io.File getNoBackupFilesDir() { return new java.io.File("/nowhere"); }
    public void startActivity(Intent i) { if (refuses) throw new ActivityNotFoundException(); opened.add(i); }
    public void startActivity(Intent i, android.os.Bundle b) { if (refusesGrow) throw new RuntimeException("no growing here"); startActivity(i); }
}
"""
FAKE["android/content/ActivityNotFoundException.java"] = "package android.content;\npublic class ActivityNotFoundException extends RuntimeException {}\n"
FAKE["android/content/ContentResolver.java"] = """package android.content;
public class ContentResolver {
    public android.database.Cursor query(android.net.Uri u, String[] a, String b, String[] c, String d) { return com.vesper.home.Probe.query(); }
}
"""
FAKE["android/content/ComponentName.java"] = "package android.content;\npublic class ComponentName { final String p; public ComponentName(String p, String c) { this.p = p; } public String getPackageName() { return p; } }\n"
FAKE["android/content/Intent.java"] = """package android.content;
public class Intent {
    public int flags; String action, pkg; ComponentName on;
    public Intent() {} public Intent(String a) { action = a; } public Intent(String a, android.net.Uri u) { action = a; }
    public Intent setPackage(String p) { pkg = p; return this; } public String getPackage() { return pkg; } public String getAction() { return action; }
    public Intent setComponent(ComponentName c) { on = c; return this; } public ComponentName getComponent() { return on; } public Intent addCategory(String c) { return this; }
    public Intent setClassName(String p, String c) { on = new ComponentName(p, c); return this; } public Intent addFlags(int f) { flags |= f; return this; }
}
"""
FAKE["android/content/pm/PackageInfo.java"] = "package android.content.pm;\npublic class PackageInfo { public String versionName; }\n"
FAKE["android/content/pm/PermissionInfo.java"] = "package android.content.pm;\npublic class PermissionInfo { public int protectionLevel = 1; }\n"
FAKE["android/content/pm/ProviderInfo.java"] = "package android.content.pm;\npublic class ProviderInfo {}\n"
FAKE["android/content/pm/PackageManager.java"] = """package android.content.pm;
import java.util.*;
public class PackageManager {
    public static class NameNotFoundException extends Exception {}
    public final Set<String> has = new TreeSet<>();
    public PackageInfo getPackageInfo(String p, int f) throws NameNotFoundException { if (!has.contains(p)) throw new NameNotFoundException(); return new PackageInfo(); }
    public ApplicationInfo getApplicationInfo(String p, int f) throws NameNotFoundException { if (!has.contains(p)) throw new NameNotFoundException(); return null; }
    public boolean hasSystemFeature(String f) { return false; }
    public PermissionInfo getPermissionInfo(String p, int f) { return new PermissionInfo(); }
    public ProviderInfo resolveContentProvider(String a, int f) { return new ProviderInfo(); }
    public List<ResolveInfo> queryIntentActivities(android.content.Intent i, int f) { List<ResolveInfo> l = new ArrayList<>(); if ("com.nox.nox_iptv".equals(i.getPackage()) && has.contains(i.getPackage())) l.add(new ResolveInfo()); return l; } // VesperTV takes titles
    public android.content.Intent getLeanbackLaunchIntentForPackage(String p) { return has.contains(p) ? new android.content.Intent("main").setPackage(p) : null; }
    public android.content.Intent getLaunchIntentForPackage(String p) { return null; }
}
"""
FAKE["android/text/TextUtils.java"] = """package android.text;
public class TextUtils {
    public static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; }
    public static boolean equals(CharSequence a, CharSequence b) { return java.util.Objects.equals(a, b); }
    public static String join(CharSequence d, Iterable l) { StringBuilder b = new StringBuilder(); for (Object o : l) b.append(b.length() == 0 ? "" : d).append(o); return b.toString(); }
}
"""
FAKE["android/os/Looper.java"] = "package android.os;\npublic class Looper { public static Looper getMainLooper() { return new Looper(); } public static Looper myLooper() { return null; } }\n"
FAKE["android/os/Handler.java"] = "package android.os;\npublic class Handler { public Handler() {} public Handler(Looper l) {} public final boolean post(Runnable r) { return true; } public final boolean postDelayed(Runnable r, long ms) { return true; } public final void removeCallbacks(Runnable r) {} }\n"
FAKE["android/graphics/Typeface.java"] = "package android.graphics;\npublic class Typeface { public static Typeface create(String n, int s) { return null; } }\n"
FAKE["android/util/LruCache.java"] = "package android.util;\npublic class LruCache<K, V> { public LruCache(int n) {} protected int sizeOf(K k, V v) { return 1; } public final V get(K k) { return null; } public final V put(K k, V v) { return null; } public final void evictAll() {} public final V remove(K k) { return null; } }\n"
FAKE["android/os/SystemClock.java"] = "package android.os;\npublic class SystemClock { public static long uptimeMillis() { return 1; } public static long elapsedRealtime() { return 1; } }\n"
FAKE["android/util/Log.java"] = "package android.util;\npublic class Log { public static int w(String a, String b, Throwable t) { throw new RuntimeException(b, t); } public static int w(String a, String b) { return 0; } public static int i(String a, String b) { return 0; } public static int d(String a, String b) { return 0; } }\n"

PROBE = r"""package com.vesper.home;
import android.content.*;
import java.util.*;

public class Probe {
    /** The saved settings of one file. */
    public static class Prefs implements SharedPreferences {
        final Map<String, Object> m = new TreeMap<>();
        public Map<String, ?> getAll() { return new TreeMap<>(m); } public boolean contains(String k) { return m.containsKey(k); }
        @SuppressWarnings("unchecked") <T> T of(String k, T d) { return m.containsKey(k) ? (T) m.get(k) : d; }
        public String getString(String k, String d) { return of(k, d); } public Set<String> getStringSet(String k, Set<String> d) { return of(k, d); }
        public int getInt(String k, int d) { return of(k, d); } public long getLong(String k, long d) { return of(k, d); } public float getFloat(String k, float d) { return of(k, d); } public boolean getBoolean(String k, boolean d) { return of(k, d); }
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {} public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        public Editor edit() { return new Ed(); }
        class Ed implements Editor {
            final List<Runnable> l = new ArrayList<>(); boolean clear;
            Editor put(String k, Object v) { l.add(() -> { if (v == null) m.remove(k); else m.put(k, v); }); return this; }
            public Editor putString(String k, String v) { return put(k, v); } public Editor putStringSet(String k, Set<String> v) { return put(k, v); } public Editor putInt(String k, int v) { return put(k, v); }
            public Editor putLong(String k, long v) { return put(k, v); } public Editor putFloat(String k, float v) { return put(k, v); } public Editor putBoolean(String k, boolean v) { return put(k, v); }
            public Editor remove(String k) { return put(k, null); } public Editor clear() { clear = true; return this; }
            public boolean commit() { if (clear) m.clear(); for (Runnable r : l) r.run(); return true; } public void apply() { commit(); }
        }
    }

    // ---- the TV's Continue watching list: what a Nuvio app (or another) has put there
    static final String NUVIO = "com.nuvio.tv", ARC = "com.nuvio.tv.test", OTHER = "org.jellyfin.androidtv";
    static final long NOW = System.currentTimeMillis();
    static List<Map<String, Object>> tv = new ArrayList<>();
    static boolean broken, silent; // the list can't be read; Android answers nothing
    static int asked;
    static Runnable during; // happens while Continue watching is being read
    /** Home asks three times: the channels, the rows, then Continue watching. */
    public static android.database.Cursor query() {
        final boolean cw = ++asked % 3 == 0;
        if (cw && broken) throw new RuntimeException("busy");
        if (cw && silent) return null;
        final List<Map<String, Object>> rows = cw ? tv : new ArrayList<>();
        if (cw && during != null) { Runnable r = during; during = null; r.run(); } // the list was already asked for: this read has the old one
        final int[] at = {-1};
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
    static Map<String, Object> row(String pkg, String title, long ago, long at) {
        Map<String, Object> r = new HashMap<>();
        r.put("package_name", pkg); r.put("title", title); r.put("last_engagement_time_utc_millis", NOW - ago * 60_000L); r.put("last_playback_position_millis", at * 60_000L);
        r.put("duration_millis", 100 * 60_000L); r.put("watch_next_type", 0); r.put("type", 0); r.put("poster_art_uri", "https://private.example/KEY/" + title);
        return r;
    }
    /** "a1 a2": those films of the Nuvio app in use, the first watched last. */
    static void list(String films) {
        tv = new ArrayList<>();
        int i = 0;
        for (String t : films.split(" ")) if (!t.isEmpty()) tv.add(row(NUVIO, t, 10 + i++, 50));
    }

    // ---- the home
    static Context c;
    static final Map<String, String> ids = new HashMap<>();
    static void home(String people) {
        c = new Context();
        c.pm.has.add(NUVIO);
        U.clearNuvioCache();
        ids.clear();
        ids.put("A", "p1");
        for (String p : people.split("")) if (!p.equals("A")) ids.put(p, Profiles.add(c, p, 0, "").id);
        list("");
    }
    static void on(String p) { Profiles.switchTo(c, ids.get(p)); }
    static List<Nuvio.Item> items() { return HomeActivity.readContinue(c, U.nuvioPkg(c), true, new Streaming.Look(true)).continueWatching; }
    static String names(List<Nuvio.Item> l) { List<String> s = new ArrayList<>(); for (Nuvio.Item it : l) s.add(it.title); Collections.sort(s); return String.join(" ", s); }
    static String see(String p) { on(p); return names(items()); }
    static String see(String p, String films) { list(films); return see(p); }
    static Nuvio.Item item(String title) { for (Nuvio.Item it : items()) if (it.title.equals(title)) return it; throw new AssertionError(title + " isn't in the row"); }
    static String sorted(String s) { String[] a = s.split(" "); Arrays.sort(a); return String.join(" ", a); }
    static int n;
    static void eq(Object want, Object got, String what) { n++; if (!Objects.equals(want, got)) throw new AssertionError(what + ": expected [" + want + "], got [" + got + "]"); }
    static String kept() { return "" + c.getSharedPreferences("last_lists", 0).getAll(); }
    static final int CLEAR = 0x00008000, NEW_TASK = 0x10000000;
    static boolean fresh(Intent i) { return (i.flags & CLEAR) != 0; }
    static boolean opensFresh(String pkg) { Apps.launchPackage(c, pkg); return fresh(c.opened.get(c.opened.size() - 1)); }

    /** Name, whether the rule gets it right, then: what Nuvio has on the TV / who's on / what they should see / a series of theirs too. */
    static final String[][] HOMES = {
        {"Two Nuvio profiles: switch, nothing opened", "right", "old/A", "old a1 a2/A", "b1 b2/B", "b1 b2/A/a1 a2 old"},
        {"Then back to B", "right", "old/A", "old a1 a2/A", "b1 b2/B", "b1 b2/A/a1 a2 old", "b1 b2/B/b1 b2"},
        {"B finished a film on the phone", "right", "old/A", "b1 b2/B", "a1 a2 a3/A", "a1 a2 a3/B/b1 b2", "b2 b3/B/b2 b3", "b2 b3/A/a1 a2 a3"},
        {"A finishes the only title", "right", "old/A", "a1/A", "/A/"},
        {"A finishes the only title, then B", "right", "old/A", "b1/B", "a1/A", "/A/", "/B/b1", "/A/"},
        {"A finishes one, starts another", "right", "old/A", "a1/A", "a2/A/a2"},
        {"One Nuvio profile for the whole home: B finishes", "right", "old/A", "old a1 a2/A", "old a1 a2 b1/B/old b1", "old a1 a2/B/old", "old a1 a2/A/old a1 a2"},
        {"One Nuvio profile, B on another title later", "right", "old/A", "old a1 a2/A", "old a1 a2 b1/B/old b1", "old a1 a2 b1 b2/B/old b1 b2", "old a1 a2 b2/B/old b2"},
        {"One title filed under the wrong person", "right", "old/A", "a1 a2/A", "b1 b2 b3/B", "b1 b2 b3 x/A/x a1 a2", "b1 b2 x/B/b1 b2", "b1 b2 x/A/x a1 a2"},
        {"Nuvio empties the list, then writes the new one", "right", "old/A", "a1 a2/A", "b1 b2/B", "/A/a1 a2", "a1 a2/A/a1 a2", "a1 a2/B/b1 b2"},
        {"Same series started by both, B second", "wrong", "old/A", "s a1/A", "s b1/B/s b1"},
        {"Three people", "right", "old/A", "a1 a2/A", "b1/B", "c1 c2/C", "c1 c2/A/a1 a2", "c1 c2/B/b1", "b1 b2/B/b1 b2", "b1 b2/C/c1 c2"},
        {"A third person opens an empty Nuvio profile", "wrong", "old/A", "a1 a2 a3/A", "b1 b2/B", "/B/b1 b2", "/A/a1 a2 a3"},
        {"Nuvio empties the list for a moment", "right", "old/A", "b1/B", "a1 a2 a3/A", "/A/a1 a2 a3", "a1 a2 a3/A/a1 a2 a3"},
        {"B watches while A is on in Vesper", "wrong", "old/A", "b0/B", "a1 a2/A", "b0 b1 b2/A/a1 a2", "b0 b1 b2/B/b0 b1 b2", "a1 a2/A/a1 a2"},
        {"Half the list is shared", "wrong", "old/A", "s f/A", "s g/B/s g", "s g/A/s f"},
        {"Short lists, a switch that looks like a finish", "wrong", "old/A", "a1 s/A", "s/B/s", "s/A/a1 s"},
        {"A series of both: A finishes it, B hasn't", "right", "old/A", "s a1 a2/A", "s b1 b2/B/s b1 b2/s", "s a1 a2/A/s a1 a2", "a1 a2/A/a1 a2", "a1 a2/B/s b1 b2"},
        {"A and B tie while C is on", "right", "old/A", "a1/A", "b1 b2/B", "b1/B", "a1 b1/C/", "a1 b1/B/b1"},
    };

    static void homes() {
        for (String[] h : HOMES) {
            home("ABC");
            String wrong = "";
            for (int i = 2; i < h.length; i++) {
                String[] s = h[i].split("/", -1);
                if (s.length > 3) { // they watch that series too
                    SharedPreferences p = U.prefs(c);
                    Map<String, Profiles.CwOwners.Entry> o = Profiles.CwOwners.parse(p.getString(U.P_CW_OWNERS, ""));
                    Profiles.CwOwners.claim(o, NUVIO + "|" + s[3], ids.get(s[1]), 1);
                    p.edit().putString(U.P_CW_OWNERS, Profiles.CwOwners.format(o)).apply();
                }
                String got = see(s[1], s[0]);
                eq(got, names(items()), h[0] + ": looking twice changes nothing");
                if (s.length > 2 && !got.equals(sorted(s[2]))) wrong = s[1] + " with [" + s[0] + "] sees [" + got + "], not [" + s[2] + "]";
            }
            eq(h[1], wrong.isEmpty() ? "right" : "wrong", h[0] + " (" + wrong + ")");
        }
    }

    public static void main(String[] args) throws Exception {
        homes();

        // one person: nothing kept, nothing changed
        home("A");
        eq("a1 a2", see("A", "a1 a2"), "one person: the list as it is");
        eq("", see("A", ""), "and empty when it's empty");
        eq("{}", kept(), "nothing is kept for one person");

        // whose list it is: titles by their letter, "ab1" is A's and B's
        eq("A", whose("a1 b1", "A", "B"), "a tie: whoever is on");
        eq("A", whose("b1 a1", "A", "B"), "in any order");
        eq("B", whose("a1 b1", "C", "B"), "a tie of two others: whoever it was");
        eq("A", whose("a1 b1", "C", "A"), "either way round");
        eq("A", whose("b1 a1 a2", "B", "B"), "else whoever has most");
        eq("B", whose("ab1 ab2 ab3 b1", "C", "A"), "a title of two says nothing");
        eq("C", whose("ab1 ab2", "C", "A"), "nothing to go by: whoever is on");

        // half of last time's titles still there is the same list, so the others are finished
        home("AB");
        see("A", "old"); see("A", "a1 a2"); see("B", "a1"); see("B", "b1 b2 b3");
        eq("a1", see("A"), "A finished a2 while B was on");
        // and a title of both that A finished isn't finished for B
        home("AB");
        see("A", "old"); see("A", "s a1 a2"); on("B"); Profiles.shareCwForAll(c, itemOf("s")); see("B", "b1 b2 s");
        see("A", "s a1 a2"); see("B", "a1 a2");
        eq("b1 b2 s", see("B", "a1 a2"), "B still has it");
        eq("a1 a2", see("A", "b1 b2"), "A doesn't");

        // a title of nobody's (from before there were people) shows while it's on the TV, and is kept for whose list it's in
        home("AB");
        see("A", "old"); see("A", "a1 a2 a3 old"); see("B", "b1 b2");
        eq("b1 b2 old", see("B", "a1 a2 a3 old"), "B sees it in A's list");
        eq(false, kept().contains("K|" + ids.get("B") + "|old"), "and B doesn't keep it");
        eq("b1 b2", see("B", "a1 a2 a3"), "so not once it's gone from the TV");
        eq("a1 a2 a3", see("A"), "nor A, who finished it");

        // the titles that come back get their pictures too
        home("AB");
        see("A", "old"); see("A", "a1 a2"); see("B", "b1 b2"); on("A");
        Nuvio.Result back = Nuvio.load(c, NUVIO, true);
        eq("a1 a2", names(LastLists.read(c, back, Profiles.revision(c))), "those weren't in what the TV gave, so they're looked up apart");
        on("B");
        eq("", names(LastLists.read(c, Nuvio.load(c, NUVIO, true), Profiles.revision(c))), "nothing came back for B");

        // the switch itself, before the list is read again
        home("AB");
        see("A", "old"); see("A", "old a1 a2"); see("B", "b1 b2");
        Nuvio.Result r = HomeActivity.readContinue(c, NUVIO, true, new Streaming.Look(true));
        on("A");
        LastLists.atSwitch(c, r);
        eq("a1 a2 old", names(r.continueWatching), "at once A's own row, without B's");
        on("B");
        LastLists.atSwitch(c, r);
        eq("b1 b2", names(r.continueWatching), "and B's");
        LastLists.atSwitch(c, null); // nothing read yet
        list("b1 b2"); tv.add(row(OTHER, "j1", 1, 50));
        on("A"); r = HomeActivity.readContinue(c, NUVIO, true, new Streaming.Look(true));
        on("B"); LastLists.atSwitch(c, r);
        eq("b1 b2", names(r.continueWatching), "Jellyfin's is A's: not in B's row for a moment either");
        list("b1 b2"); r = HomeActivity.readContinue(c, NUVIO, true, new Streaming.Look(true));
        U.prefs(c).edit().putString(U.P_CW_HIDDEN, HomeActivity.cwHideKey(itemOf("b1")) + "=" + (NOW + 1)).apply();
        LastLists.atSwitch(c, r);
        eq("b2", names(r.continueWatching), "a title just hidden doesn't come by either");
        U.prefs(c).edit().remove(U.P_CW_HIDDEN).apply();
        eq("a1 a2 old", see("A"), "A, with B's list still on the TV");

        // hiding, on a kept title: it stays away, and isn't taken for finished
        Nuvio.Item a1 = item("a1");
        U.prefs(c).edit().putString(U.P_CW_HIDDEN, HomeActivity.cwHideKey(a1) + "=" + (NOW + 1)).apply();
        eq("a2 old", names(items()), "a kept title can be hidden");
        eq("b1 b2", see("B"), "hiding is A's own business");
        eq("a2 old", see("A", "old a1 a2"), "still hidden when A's own list is back");
        U.prefs(c).edit().remove(U.P_CW_HIDDEN).apply();
        eq("a1 a2 old", names(items()), "shown again: Nuvio still has it");
        U.prefs(c).edit().putString(U.P_CW_HIDDEN, HomeActivity.cwHideKey(a1) + "=" + (NOW + 1)).apply();
        items();
        eq("b1 b2", see("B", "b1 b2"), "B's list");
        eq(true, kept().contains("|a1|"), "a hidden title is kept too");
        eq("a2 old", see("A"), "and stays away, with B's list on the TV");
        LastLists.atSwitch(c, r = HomeActivity.readContinue(c, NUVIO, true, new Streaming.Look(true)));
        eq("a2 old", names(r.continueWatching), "at a switch as well");
        U.prefs(c).edit().remove(U.P_CW_HIDDEN).apply();
        eq("a1 a2 old", names(items()), "shown again while B's list is on the TV: it's back");
        U.prefs(c).edit().putString(U.P_CW_HIDDEN, HomeActivity.cwHideKey(a1) + "=" + (NOW + 1)).apply();
        see("A", "a2 old");
        U.prefs(c).edit().remove(U.P_CW_HIDDEN).apply();
        eq("a2 old", see("A", "b1 b2"), "finished while hidden: it doesn't come back");
        // many hidden ones don't take the others' places
        home("AB");
        see("A", "old");
        StringBuilder hide = new StringBuilder(), films = new StringBuilder();
        for (int i = 10; i < 40; i++) {
            films.append("a").append(i).append(' ');
            if (i < 25) hide.append(HomeActivity.cwHideKey(itemOf("a" + i))).append('=').append(NOW + 1).append('\n');
        }
        on("A");
        U.prefs(c).edit().putString(U.P_CW_HIDDEN, hide.toString()).apply();
        see("A", films.toString().trim());
        see("B", "b1 b2");
        eq("a25 a26 a27 a28 a29 a30 a31 a32 a33 a34 a35 a36", see("A"), "fifteen hidden, twelve others kept");
        eq(24, kept().split("K\\|p1\\|").length - 1, "and twelve hidden ones at most");

        // a read that began before a switch says nothing about who is on now
        home("AB");
        see("A", "old"); see("A", "a1 a2"); see("B", "b1 b2"); // B's own list, two titles
        on("A");
        list(""); // Nuvio is busy: nothing there for a moment
        during = () -> { list("b1 b2"); see("B"); }; // B comes on, and that read is the first to finish
        items();
        eq("b1 b2", see("B", "a1 a2"), "a slow read of an empty list, from when A was on, doesn't empty B's");
        on("A");
        list("a1 a2 new");
        during = () -> on("B");
        items();
        eq(false, U.prefs(c).getString(U.P_CW_OWNERS, "").contains("|new"), "what was new when A was on: not filed under B by that read");
        home("AB");
        see("A", "old"); see("A", "a1 a2"); see("B", "b1 b2"); on("A");
        String asItWas = kept(), owned = U.prefs(c).getString(U.P_CW_OWNERS, "");
        list("a1 x y");
        during = () -> { on("B"); on("A"); };
        items();
        eq(asItWas + owned, kept() + U.prefs(c).getString(U.P_CW_OWNERS, ""), "to someone and back while it reads: that read changes nothing either");
        eq("a1 x y", names(items()), "the next one does");
        during = () -> { Profiles.delete(c, ids.get("B")); Profiles.turnOff(c); };
        on("A"); items();
        eq("{}", kept(), "people switched off while it reads: nothing is kept again");

        // whose is this, on kept titles
        home("ABC");
        see("A", "old"); see("A", "a1 a2 a3"); see("B", "b1 b2");
        on("A");
        Profiles.assignCwTo(c, item("a1"), ids.get("C"));
        eq(false, kept().contains("K|p1|a1"), "given away: at once not kept here");
        eq("a2 a3", names(items()), "given away: gone here");
        eq("b1 b2", see("B"), "not B's");
        eq("a1", see("C"), "and in C's row, though it isn't on the TV now");
        on("A");
        Profiles.shareCwForAll(c, item("a2"));
        eq("a2 a3", see("A"), "for everyone: still A's too");
        eq("a2 b1 b2", see("B"), "and B's, next to B's own list");
        eq("a1 a2", see("C"), "C gets it");
        Profiles.markCwNotMine(c, item("a2"));
        eq(false, kept().contains("K|" + ids.get("C") + "|a2"), "at once not kept for C");
        eq("a1", see("C"), "not C's after all");
        eq("a2 a3", see("A"), "A keeps it");
        on("A");
        Profiles.markCwNotMine(c, item("a3"));
        eq("a2", names(items()), "Not mine on a kept title");

        // a title you were given is in the other's Nuvio, not in yours: your own list doesn't end it
        home("AB");
        see("A", "old"); see("A", "a1 a2 a3"); see("B", "b1 b2");
        on("A");
        Profiles.assignCwTo(c, item("a1"), ids.get("B"));
        eq("a2 a3", names(items()), "given to B: gone here");
        eq("a1 b1 b2", see("B"), "and in B's row, with B's own list on the TV");
        eq("a1 b1 b2", names(items()), "it stays there");
        eq("a1 b1 b3", see("B", "b1 b3"), "when B watches other things too");
        eq("a1 b1 b3", see("B", "a1 a2 a3"), "and with A's list on the TV, where it is");
        eq("a1 b4 b5", see("B", "b4 b5"), "and after that");
        eq("a1", see("B", ""), "B finished their own two: what was given stays");
        eq("a1 b6", see("B", "b6"), "and later");
        eq("a2 a3", see("A"), "it never comes back to A");
        see("B", "b6 a1"); // B watches it in their own Nuvio
        eq("b6", see("B", "b6"), "there it's finished like any other");
        eq("b6", see("B"), "for good");
        home("AB");
        see("A", "old"); see("A", "a1 a2 a3"); see("B", "b1 b2");
        on("A");
        Profiles.assignCwTo(c, item("a1"), ids.get("B"));
        see("B", "b1 b2 a1");
        eq("b7", see("B", "b7"), "once it's in B's own Nuvio, that decides");
        home("AB"); // the only title in A's Nuvio
        see("A", "old"); see("B", "b1 b2"); see("A", "a1");
        Profiles.assignCwTo(c, item("a1"), ids.get("B"));
        eq("a1 b1 b2", see("B"), "in B's row, with A's list on the TV");
        eq("a1 b1 b2", names(items()), "looked at twice");
        eq("a1 b1 b3", see("B", "b1 b3"), "B's own Nuvio, without it: it stays");
        home("AB");
        see("A", "old"); see("B", "b1 b2"); see("A", "a1");
        Profiles.assignCwTo(c, item("a1"), ids.get("B"));
        see("B");
        eq("a1 b1 b2", see("B", ""), "and A's list empty after that says nothing about B's titles");
        home("AB"); // for everyone, a title B already had
        see("A", "old"); see("A", "s a1 a2"); see("B", "b1 b2");
        on("A"); Profiles.shareCwForAll(c, item("s"));
        see("B", "s a1 a2");
        eq("b1 b2 s", names(items()), "B has it from A's list");
        see("B", "b1 b2 s"); eq("b1 b3 b4", see("B", "b1 b3 b4"), "B's own Nuvio had it, and finished it");
        home("AB");
        see("A", "old"); see("A", "s a1 a2"); see("B", "b1 b2");
        Map<String, Profiles.CwOwners.Entry> both = Profiles.CwOwners.parse(U.prefs(c).getString(U.P_CW_OWNERS, ""));
        Profiles.CwOwners.claim(both, NUVIO + "|s", ids.get("B"), 1);
        U.prefs(c).edit().putString(U.P_CW_OWNERS, Profiles.CwOwners.format(both)).apply();
        eq("b1 b2 s", see("B", "s a1 a2"), "a series of both");
        on("A"); Profiles.shareCwForAll(c, item("s"));
        eq("b1 b2 s", see("B", "b1 b2"), "and then for everyone: B's own list doesn't end it");
        eq("a1 a2 s", see("A"), "nor is it gone for A");
        eq("a4 a5", see("A", "a4 a5").replace(" a1 a2", ""), "in A's own Nuvio it's finished as always");
        home("AB");
        see("A", "old"); see("A", "a1 a2 a3");
        Profiles.assignCwTo(c, item("a1"), ids.get("B"));
        eq("a2 a3", names(items()), "given to B while it's in the list on the TV");
        eq(false, kept().contains("K|p1|a1"), "A doesn't keep it again at the next look");
        home("AB");
        see("A", "old"); see("A", "a1 a2 a3"); see("B", "b1 b2");
        on("A");
        Profiles.assignCwTo(c, item("a1"), ids.get("B"));
        see("B"); see("B", "a1 a2 a3");
        eq("b1 b2", see("B", "a2 a3"), "A's Nuvio finished it: gone for B too");
        home("AB");
        see("A", "old"); see("A", "a1 a2 a3"); see("B", "b1 b2");
        on("A");
        Profiles.assignCwTo(c, item("a1"), ids.get("B"));
        on("B");
        Profiles.markCwNotMine(c, item("a1"));
        eq("b1 b2", names(items()), "B says it isn't theirs: gone");
        on("A");
        Profiles.assignCwTo(c, item("a2"), ids.get("B"));
        on("B");
        Profiles.assignCwTo(c, item("a2"), "p1");
        eq("b1 b2", names(items()), "and given back");
        eq("a2 a3", see("A"), "it's A's again");

        // your own place in a series you both watch
        home("AB");
        see("A", "old"); see("A", "s a1");
        on("B");
        Profiles.shareCwForAll(c, itemOf("s"));
        tv = new ArrayList<>(Arrays.asList(row(NUVIO, "s", 5, 80), row(NUVIO, "b1", 6, 50), row(NUVIO, "b2", 7, 50)));
        eq(80 * 60_000L, at("B", "s"), "B's own list: B's place");
        eq(50 * 60_000L, at("A", "s"), "A's place, though B's list is on the TV");
        eq(80 * 60_000L, at("B", "s"), "and B's again");
        home("AB"); // one Nuvio profile for both: what B watches now counts
        see("A", "old"); see("A", "s a1 a2");
        Profiles.shareCwForAll(c, item("s"));
        eq("s", see("B"), "a series for both, in A's list");
        tv.get(0).put("last_engagement_time_utc_millis", NOW - 60_000L); tv.get(0).put("last_playback_position_millis", 90 * 60_000L);
        eq(90 * 60_000L, at("B", "s"), "watched on with B on: that's B's place now");

        // another app's titles stay out of it, also with the same name
        home("AB");
        see("A", "old"); see("A", "a1 a2 a3");
        tv.add(row(OTHER, "j1", 1, 50)); tv.add(row(OTHER, "a1", 1, 50));
        eq("a1 a2 a3 j1", see("A"), "Jellyfin's next to Nuvio's, a film in both once");
        list("b1 b2"); tv.add(row(OTHER, "j1", 1, 50));
        eq("b1 b2", see("B"), "Jellyfin's is A's");
        eq("a1 a2 a3 j1", see("A"), "A's kept Nuvio titles and Jellyfin's own");
        list("b1 b2");
        eq("a1 a2 a3", see("A"), "another app's title that's gone is gone");

        // two Nuvio apps, each with its own
        home("AB");
        c.pm.has.add(ARC);
        U.clearNuvioCache();
        String used = U.nuvioPkg(c), second = used.equals(NUVIO) ? ARC : NUVIO;
        U.prefs(c).edit().putLong("last_" + used, 1).apply(); // the one opened last
        tv = new ArrayList<>(Arrays.asList(row(used, "old", 9, 50)));
        see("A");
        tv = new ArrayList<>(Arrays.asList(row(used, "a1", 9, 50), row(used, "a2", 9, 50)));
        see("A");
        tv = new ArrayList<>(Arrays.asList(row(used, "b1", 9, 50), row(used, "b2", 9, 50), row(second, "x", 1, 50)));
        eq("b1 b2", see("B"), "the other Nuvio app's titles count nowhere");
        eq("a1 a2", see("A"), "A's, from the app in use");
        c.pm.has.remove(used);
        U.clearNuvioCache();
        eq("x", names(items()), "that app gone: nothing of it comes back");
        list("");
        eq("", names(HomeActivity.readContinue(c, used, true, new Streaming.Look(true)).continueWatching), "also when it's still the one asked for");

        // a list that can't be read says nothing
        home("AB");
        see("A", "old"); see("A", "a1"); see("B", "b1");
        on("A");
        String before = kept();
        c.access = -1; list("");
        eq("", names(items()), "no access: as it always was");
        c.access = 0; silent = true;
        eq("", names(items()), "no answer: the same");
        silent = false;
        eq(before, kept(), "and nothing kept is touched");
        eq("a1", see("A", "b1"), "read again: A's is there");

        // twelve at most, the newest
        home("AB");
        see("A", "old");
        StringBuilder many = new StringBuilder();
        for (int i = 10; i < 30; i++) many.append("a").append(i).append(' ');
        see("A", many.toString().trim());
        see("B", "b1 b2");
        eq(12, items().isEmpty() ? 0 : see("A").split(" ").length, "twelve kept");
        eq(true, see("A").startsWith("a10 a11") && see("A").endsWith("a21"), "the ones watched last");

        // much was watched on this TV: a kept title is still known, so it isn't new for whoever is on when it comes back
        home("AB");
        see("A", "old"); see("A", "a1 a2");
        Set<String> seen = new HashSet<>(U.prefs(c).getStringSet(U.P_CW_SEEN, new HashSet<>()));
        for (int i = 0; i <= Profiles.CwOwners.MAX_SEEN; i++) seen.add(NUVIO + "|z" + i);
        U.prefs(c).edit().putStringSet(U.P_CW_SEEN, seen).apply();
        see("B", "b1 b2");
        Set<String> known = U.prefs(c).getStringSet(U.P_CW_SEEN, new HashSet<>());
        eq(true, known.contains(NUVIO + "|a1") && known.contains(NUVIO + "|b1") && !known.contains(NUVIO + "|z7"), "the long list of seen titles is cut, not the kept ones");

        // people come and go
        home("ABC");
        see("A", "old"); see("A", "a1 a2"); see("C", "c1 c2"); see("B", "b1 b2");
        String gone = ids.get("C");
        Profiles.delete(c, gone);
        eq(false, kept().contains("c1"), "deleted: nothing kept of them");
        ids.put("D", Profiles.add(c, "D", 0, "").id);
        eq(gone, ids.get("D"), "a number that comes back");
        eq("", see("D"), "starts with nothing of who had it");
        eq("a1 a2", see("A"), "the others keep theirs");
        Profiles.delete(c, ids.get("D")); on("A"); Profiles.delete(c, ids.get("B"));
        Profiles.turnOff(c);
        eq("{}", kept(), "people switched off: all of it goes");

        // nothing private is stored
        home("AB");
        see("A", "old"); see("A", "a1 a2");
        eq(true, kept().contains("a1") && !kept().contains("KEY"), "a picture's link with a key isn't kept");
        for (Map.Entry<String, SharedPreferences> f : c.files.entrySet()) if (!f.getKey().equals("last_lists")) eq(false, ("" + f.getValue().getAll()).contains("K|p1|a1"), "only in its own file, not in " + f.getKey());

        // Nuvio opens fresh for someone else than the last time, once
        home("AB");
        eq(false, opensFresh(NUVIO), "A opens Nuvio: as always");
        on("B");
        eq(true, opensFresh(NUVIO), "B after that: fresh, so it asks");
        eq(false, opensFresh(NUVIO), "once");
        on("A"); on("B");
        eq(false, opensFresh(NUVIO), "to A and back without Nuvio: nothing asks");
        home("AB");
        on("B"); on("A");
        eq(false, opensFresh(NUVIO), "never opened from here, to B and back: it was A's before");
        on("B");
        eq(true, opensFresh(NUVIO) && (last().flags & NEW_TASK) != 0, "fresh needs a new task beside it, or Android ignores it");
        on("A");
        eq(false, opensFresh(OTHER.equals(NUVIO) ? "" : addOther()), "another app never starts fresh");
        eq(true, Apps.start(c, new Intent("view").setPackage(NUVIO)) && fresh(last()), "a title's link");
        eq(false, Apps.start(c, new Intent("view").setPackage(NUVIO)) && fresh(last()), "once");
        on("B");
        eq(true, Apps.start(c, new Intent().setClassName(NUVIO, "Screen")) && fresh(last()), "straight to the streams names the screen, not the app");
        on("A");
        Apps.App tile = new Apps.App();
        tile.pkg = NUVIO; tile.component = new ComponentName(NUVIO, "Screen");
        eq(true, Apps.launch(c, tile) && fresh(last()), "its tile");
        on("B");
        c.refuses = true;
        eq(false, Apps.start(c, new Intent("view").setPackage(NUVIO)), "it didn't open");
        c.refuses = false;
        eq(true, opensFresh(NUVIO), "so it's still to ask");
        c.pm.has.add(ARC);
        eq(true, opensFresh(ARC), "a Nuvio app not opened from Vesper yet counts as the one's who was on before the first switch");
        on("A");
        eq(true, opensFresh(ARC), "each Nuvio app on its own");

        home("A"); // alone, then someone comes
        opensFresh(NUVIO);
        ids.put("B", Profiles.add(c, "B", 0, "").id);
        eq(false, opensFresh(NUVIO), "a second person, but A is still on");
        on("B");
        eq(true, opensFresh(NUVIO), "B's first time: it asks");
        on("A");
        Profiles.delete(c, ids.get("B"));
        eq(false, opensFresh(NUVIO), "alone again: nothing asks");
        home("AB");
        on("B"); opensFresh(NUVIO); on("A");
        Profiles.delete(c, ids.get("B"));
        ids.put("B", Profiles.add(c, "B", 0, "").id);
        on("B");
        eq(true, opensFresh(NUVIO), "B's number is someone new: it asks, though that number opened it last");

        System.out.println("PASS: everyone's last list, and Nuvio opened fresh after a switch (" + n + " checks, " + HOMES.length + " homes)");
    }
    static String whose(String titles, String me, String was) {
        Map<String, Profiles.CwOwners.Entry> o = new HashMap<>();
        for (String t : titles.split(" ")) {
            o.put(t, new Profiles.CwOwners.Entry());
            for (char p : t.toCharArray()) if (Character.isLetter(p)) o.get(t).owners.add(("" + p).toUpperCase());
        }
        return LastLists.whose(Arrays.asList(titles.split(" ")), o, me, was);
    }
    static Intent last() { return c.opened.get(c.opened.size() - 1); }
    static String addOther() { c.pm.has.add(OTHER); return OTHER; }
    static long at(String p, String title) { on(p); return item(title).positionMs; }
    static Nuvio.Item itemOf(String title) { Nuvio.Item it = new Nuvio.Item(); it.pkg = NUVIO; it.title = title; it.watchNext = true; it.positionMs = 50 * 60_000L; it.durationMs = 100 * 60_000L; it.engaged = NOW - 600_000L; return it; }
}
"""

java = os.environ.get("JAVA_HOME")
tool = lambda name: os.path.join(java, "bin", name) if java else shutil.which(name)
with tempfile.TemporaryDirectory() as d:
    fakes, own, probe = Path(d) / "fakes", Path(d) / "own", Path(d) / "probe"
    for p in (fakes, own, probe):
        p.mkdir()
    # the app's files as they are now, against the real Android; the stand-ins take over only when it runs
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-cp", f"{classes}:{jar}", "-d", str(own)]
                   + [str(src / f) for f in ("LastLists.java", "Profiles.java", "Apps.java", "Nuvio.java", "HomeActivity.java", "Backup.java")], check=True, capture_output=True)
    for name, text in FAKE.items():
        (fakes / "src" / name).parent.mkdir(parents=True, exist_ok=True)
        (fakes / "src" / name).write_text(text, encoding="utf-8")
    (probe / "Probe.java").write_text(PROBE, encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-cp", f"{own}:{classes}:{jar}", "-d", str(fakes)]
                   + [str(fakes / "src" / n) for n in FAKE] + [str(probe / "Probe.java")], check=True)
    sys.exit(subprocess.run([tool("java"), "-cp", f"{fakes}:{own}:{classes}:{jar}", "com.vesper.home.Probe"]).returncode)
