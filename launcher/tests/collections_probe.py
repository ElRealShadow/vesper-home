"""Your Nuvio collections (1.9.2, GitHub #21): the file, what Vesper keeps of it, and the page of a folder.

The app's own Folders.java, whole, with a small org.json that behaves as Android's does where it matters (a null in the
file, a number where a text should be). A made-up file with everything in it, then thousands of odd ones: nothing may
crash, grow past the limits or let anything but an http(s) picture through, and what's kept reads back the same. Then
which add-on answers a folder's list, and ServiceActivity's own loading of a folder, with the answers in any order.
What it can't tell: how a real file from Nuvio differs from this one, and how it looks.
"""
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"


def block(text, start):
    """A whole member, from its first line to the brace that closes it."""
    i = text.index(start)
    depth, j = 0, text.index("{", i)
    while True:
        depth += {"{": 1, "}": -1}.get(text[j], 0)
        j += 1
        if depth == 0:
            return text[i:j]


addons = (src / "Addons.java").read_text(encoding="utf-8")
letters = block((src / "SettingsIndex.java").read_text(encoding="utf-8"), "static String letters(")
service = (src / "ServiceActivity.java").read_text(encoding="utf-8")
home = (src / "HomeActivity.java").read_text(encoding="utf-8")
lists = "\n".join(block(addons, s) for s in ("static String homeKey(", "static boolean homeType(", "static String listName(", "static HomeList folderList("))
page = "\n".join(block(service, s) for s in ("private void loadFolder() {", "private void folderAsk(", "private void loadFolderList(", "private void folderFocus(", "private void folderCame() {", "private void sayAtEnd(", "private static final class Poster {", "private void gridPictures("))
page = page.replace("private void folderFocus(", "void folderFocus(").replace("private void gridPictures(", "void around(").replace("private static final class Poster {", "static final class Poster {")
saved = "\n".join(block(addons, s) for s in ("static List<Nuvio.Item> shelfItems(", "private static boolean fresh(", "static boolean shelfFresh(",
                                             "static final class Reloads {", "private static File shelfFile(", "private static int after(", "private static List<String> keys(", "static String seeAllKey("))
metas = addons.index("private static JSONArray savedMetas(String body")
saved += "\n" + addons[metas:addons.index("\n    }\n", metas) + 6]  # it has a brace in a text
saved += "\n" + "\n".join(l for l in addons.split("\n") if "SHELF_TTL_MS =" in l or "String SAVED_METAS" in l or "Reloads RELOADS" in l or "AFTER_MS =" in l or "AFTER_LANES =" in l or "int SHELF_LANES =" in l)
i = addons.index("    private static final java.util.concurrent.ThreadPoolExecutor AFTER =")
saved += "\n" + addons[i:addons.index("AFTER.allowCoreThreadTimeOut(true); }", i) + 37]
sees = block(home, "static boolean seeAllOn(")
card = block(service, "private View addSeeAll(")
at = card.index("? new Intent(this") + 2
opens = card[at:card.index(": new Intent(this", at)]

JSON = {
    "JSONException": "public class JSONException extends Exception { public JSONException(String m) { super(m); } }",
    "JSONTokener": """
public class JSONTokener {
    public static int read; // how many values were made of a file
    final String s; int i;
    JSONTokener(String s) { this.s = s; }
    JSONException bad(String m) { return new JSONException(m + " at character " + i); }
    int next() { while (i < s.length() && " \\t\\r\\n".indexOf(s.charAt(i)) >= 0) i++; return i < s.length() ? s.charAt(i++) : -1; }
    Object value() throws JSONException {
        read++;
        int c = next();
        if (c == -1) throw bad("End of input");
        if (c == '{') { JSONObject o = new JSONObject(); o.read(this); return o; }
        if (c == '[') { JSONArray a = new JSONArray(); a.read(this); return a; }
        if (c == '"') return text();
        int from = --i;
        while (i < s.length() && "{}[],:\\" \\t\\r\\n".indexOf(s.charAt(i)) < 0) i++;
        String w = s.substring(from, i);
        if (w.isEmpty()) throw bad("Expected literal value");
        if (w.equals("null")) return JSONObject.NULL;
        if (w.equals("true") || w.equals("false")) return Boolean.valueOf(w);
        try { return Long.valueOf(w); } catch (NumberFormatException e) { try { return Double.valueOf(w); } catch (NumberFormatException f) { return w; } } // Android takes a bare word as a text
    }
    String text() throws JSONException {
        StringBuilder b = new StringBuilder();
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c != '\\\\') { b.append(c); continue; }
            if (i >= s.length()) break;
            c = s.charAt(i++);
            if (c == 'u') { try { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); } catch (RuntimeException e) { throw bad("Unterminated escape sequence"); } i += 4; }
            else b.append(c == 'n' ? '\\n' : c == 't' ? '\\t' : c == 'r' ? '\\r' : c);
        }
        throw bad("Unterminated string");
    }
    static String quote(String s) {
        StringBuilder b = new StringBuilder("\\"");
        for (char c : s.toCharArray()) if (c == '"' || c == '\\\\') b.append('\\\\').append(c); else if (c < 32) b.append(String.format("\\\\u%04x", (int) c)); else b.append(c);
        return b.append('"').toString();
    }
    static String write(Object o) { return o instanceof String ? quote((String) o) : String.valueOf(o); }
}""",
    "JSONObject": """
import java.util.*;
public class JSONObject {
    public static final Object NULL = new Object() { public String toString() { return "null"; } };
    final Map<String, Object> m = new LinkedHashMap<>();
    public JSONObject() {}
    public JSONObject(String s) throws JSONException { Object o = new JSONTokener(s).value(); if (!(o instanceof JSONObject)) throw new JSONException("not an object"); m.putAll(((JSONObject) o).m); }
    void read(JSONTokener t) throws JSONException {
        int c = t.next();
        if (c == '}') return;
        while (true) {
            if (c != '"') throw t.bad("Names must be strings");
            String k = t.text();
            if (t.next() != ':') throw t.bad("Expected ':'");
            m.put(k, t.value());
            c = t.next();
            if (c == '}') return;
            if (c != ',') throw t.bad("Unterminated object");
            c = t.next();
        }
    }
    public JSONObject put(String k, Object v) throws JSONException { if (v == null) m.remove(k); else m.put(k, v); return this; }
    public JSONObject put(String k, int v) throws JSONException { m.put(k, (long) v); return this; }
    public Object opt(String k) { return m.get(k); }
    public int optInt(String k, int d) { Object o = m.get(k); return o instanceof Number ? ((Number) o).intValue() : d; }
    public String optString(String k) { return optString(k, ""); }
    public String optString(String k, String d) { Object o = m.get(k); return o == null ? d : String.valueOf(o); }
    public JSONArray optJSONArray(String k) { Object o = m.get(k); return o instanceof JSONArray ? (JSONArray) o : null; }
    public JSONObject optJSONObject(String k) { Object o = m.get(k); return o instanceof JSONObject ? (JSONObject) o : null; }
    public String toString() { StringBuilder b = new StringBuilder("{"); for (Map.Entry<String, Object> e : m.entrySet()) b.append(b.length() > 1 ? "," : "").append(JSONTokener.quote(e.getKey())).append(':').append(JSONTokener.write(e.getValue())); return b.append('}').toString(); }
}""",
    "JSONArray": """
import java.util.*;
public class JSONArray {
    final List<Object> l = new ArrayList<>();
    public JSONArray() {}
    public JSONArray(String s) throws JSONException { Object o = new JSONTokener(s).value(); if (!(o instanceof JSONArray)) throw new JSONException("not an array"); l.addAll(((JSONArray) o).l); }
    void read(JSONTokener t) throws JSONException {
        int c = t.next();
        if (c == ']') return;
        t.i--;
        while (true) {
            l.add(t.value());
            c = t.next();
            if (c == ']') return;
            if (c != ',') throw t.bad("Unterminated array");
        }
    }
    public int length() { return l.size(); }
    public JSONArray put(Object v) { l.add(v); return this; }
    public Object opt(int i) { return i >= 0 && i < l.size() ? l.get(i) : null; }
    public JSONObject optJSONObject(int i) { Object o = opt(i); return o instanceof JSONObject ? (JSONObject) o : null; }
    public String toString() { StringBuilder b = new StringBuilder("["); for (Object o : l) b.append(b.length() > 1 ? "," : "").append(JSONTokener.write(o)); return b.append(']').toString(); }
}""",
}

STUBS = {
    "android/content/Context": "package android.content; public class Context { public static java.io.File cache; public java.io.File getCacheDir() { return cache; } public Context getApplicationContext() { return this; } }",
    "android/content/SharedPreferences": """package android.content;
public class SharedPreferences {
    public boolean dock = true; public boolean getBoolean(String k, boolean d) { if (!k.equals("dock")) throw new IllegalArgumentException(k); return dock; } // the layout, for Settings
    public final java.util.Map<String, String> m = new java.util.HashMap<>();
    public Runnable afterRead; public int reads;
    public String getString(String k, String d) { String s = m.getOrDefault(k, d); if (++reads == 2 && afterRead != null) { Runnable r = afterRead; afterRead = null; r.run(); } return s; }
    public Editor edit() { return new Editor(); }
    /** As Android's: nothing changes before apply or commit, and what's cleared goes first. */
    public class Editor {
        final java.util.Map<String, String> to = new java.util.LinkedHashMap<>(); boolean clear;
        public Editor putString(String k, String v) { to.put(k, v); return this; }
        public Editor remove(String k) { to.put(k, null); return this; }
        public Editor clear() { clear = true; return this; }
        public void apply() { if (clear) m.clear(); for (java.util.Map.Entry<String, String> e : to.entrySet()) if (e.getValue() == null) m.remove(e.getKey()); else m.put(e.getKey(), e.getValue()); }
        public boolean commit() { apply(); return true; }
    }
}""",
}

PROBE = """package com.vesper.home;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.Normalizer;
import java.util.*;
import org.json.*;

class R {
    static class string { static final int ps_col_title = 1, ps_col_bad = 2, ps_col_none = 3, ps_col_state = 4, films = 5, series = 6, sv_folder_empty = 7, sv_load_failed = 8, search_rail_page = 9, page_backup = 10, set_backup_phone = 11, ps_f_x = 12, done = 13, wall_add_remove = 14, hm_services = 15, none = 16, count_of_max = 17, set_layout_collections_classic = 18, phone_sub_collections = 19; }
    static class plurals { static final int ps_col_shelves = 1, ps_col_folders = 2, ps_col_left = 3, sv_needs_addons = 4; }
}
class Tr {
    static final String[] T = {"", "Nuvio collections", "BAD FILE", "NOTHING TO SHOW", "%s, %s.", "Films", "Series", "nothing in %s", "%s didn't load", "", "", "", "", "done", "wall_add_remove", "hm_services", "none", "count_of_max %s %s", "classic", "phone_sub_collections"};
    static String s(int id, Object... a) { return String.format(T[id], a); }
    static String n(int id, int n, Object... a) { return id == 4 ? String.format(n == 1 ? "needs %s at %s" : "needs all of %s at %s", a) : n + (id == 1 ? " collections" : id == 2 ? " folders" : " left"); }
}
class PhoneSetup { static String path(int... n) { return "Settings > phone"; } }
class TextUtils { static String join(String d, Iterable<String> l) { return String.join(d, l); } }
class Queue {
    final List<Runnable> waiting = new ArrayList<>();
    void execute(Runnable r) { waiting.add(r); }
    void post(Runnable r) { r.run(); }
    final List<Runnable> later = new ArrayList<>();
    void postDelayed(Runnable r, int ms) { Probe.yes(ms >= 1000 && ms <= 5000, "a few seconds"); later.add(r); }
}
class SettingsIndex {
    static class Def { String title() { return "Nuvio collections"; } String help() { return "help"; } }
    static final Def COLLECTIONS = new Def();
    //LETTERS
}
class U {
    static final int WRAP = -2;
    static final String P_CINEMA_DOCK = "dock";
    static final SharedPreferences prefs = new SharedPreferences();
    static SharedPreferences prefs(Context c) { return prefs; }
    static final Queue IO = new Queue(), MAIN = new Queue();
}
class Stremio {
    static class Catalog { String type = "", id = "", name = ""; boolean skip; Catalog() {} Catalog(String t, String i, String n) { type = t; id = i; name = n; skip = true; } }
    static class Failure extends Exception { Failure(String m) { super(m); } }
    static String net; static volatile int calls; // what the add-on sends; null: it can't be reached
    static volatile String next = "[]"; static volatile long slow; static final List<Integer> skips = Collections.synchronizedList(new ArrayList<>()); // and after its first page
    static JSONArray pageOrNone(String base, Catalog c, String genre, int skip, int wait) throws Exception { calls++; if (wait <= 0 || wait > 5000) throw new AssertionError("waits as long as for a list: " + wait); skips.add(skip); Thread.sleep(slow); if (next == null) throw new Failure("no answer"); return next.isEmpty() ? null : new JSONArray(next); }
    static JSONArray catalogPage(String base, Catalog c, String genre, int skip) throws Exception { calls++; if (skip > 0) throw new AssertionError("asked as if no list is an empty one"); if (net == null) throw new Failure("no answer"); return new JSONArray(net); }
    static class Manifest { String id = ""; final List<Catalog> catalogs = new ArrayList<>(); Manifest(String id, Catalog... c) { this.id = id; catalogs.addAll(Arrays.asList(c)); } }
}
class Nuvio { static class Item { final String t; String imdbId, type, title; Item(String t) { this.t = title = t; } } }
class Addons {
    static final int SHELF_ITEMS = 30;
    static class Addon { String url, fp, name; Addon(String n) { name = n; fp = "fp" + n; url = "https://" + n + ".example/secret"; } }
    static class HomeList { String key, name, addonName, base, genre; Stremio.Catalog catalog; int firstPage, after = -1; boolean answered; }
    static final Map<Addon, Stremio.Manifest> here = new LinkedHashMap<>(), later = new HashMap<>();
    static int stale;
    static boolean down; static Runnable meanwhile;
    static int asked;
    static List<Addon> list(Context c) { return new ArrayList<>(here.keySet()); }
    static Stremio.Manifest manifest(Context c, Addon a) { return here.get(a); }
    static boolean refresh(Context c, Addon a, boolean always) { stale++; if (!always) throw new IllegalStateException("a folder's add-on is read at once"); if (down) return false; if (meanwhile != null) { Runnable r = meanwhile; meanwhile = null; r.run(); } if (later.containsKey(a)) here.put(a, later.remove(a)); return true; }
    static List<Nuvio.Item> shelfItems(Context c, HomeList h, boolean network) {
        asked++;
        if (h.catalog.id.equals("boom")) throw new IllegalStateException("odd titles");
        List<Nuvio.Item> l = new ArrayList<>();
        int n = h.catalog.id.equals("empty") || h.catalog.id.equals("dead") ? 0 : h.catalog.id.equals("few") ? 3 : SHELF_ITEMS;
        h.firstPage = n == SHELF_ITEMS ? 100 : n; h.answered = !h.catalog.id.equals("dead");
        for (int i = 0; i < n; i++) l.add(new Nuvio.Item(h.key + "#" + i));
        return l;
    }
//LISTS
}
class Collage { static void removeAll(Object c) {} }
class PlaylistParser { static String fingerprint(String s) { return String.format("%016x", (long) s.hashCode()); } }
/** The app's own way with a list's saved copy, on this computer's disk. */
class Saved extends Addons {
    static void noteOk(String base) {} static void noteFailed(String base, String why, boolean copy) {}
    static Nuvio.Item shelfItem(JSONObject o, HomeList h) { return new Nuvio.Item(o.optString("id")); }
//SAVED
}
class HomeActivity {
//SEES
}
class Streaming {
    static class Row { final String title, id, from; final List<Nuvio.Item> items; Row(String t, List<Nuvio.Item> i) { this(t, i, null, null); } Row(String t, List<Nuvio.Item> i, String id, String from) { title = t; items = i; this.id = id; this.from = from; } }
}
class Intent {
    final Map<String, String> extras = new LinkedHashMap<>();
    Intent(Object a, Class<?> c) {}
    Intent putExtra(String k, String v) { extras.put(k, v); return this; }
}
class View {
    static final int GONE = 8, VISIBLE = 0;
    static View focused; static int asked;
    String text = ""; int vis;
    void setText(String t) { text = t; } int max; Object at; void setMaxWidth(int w) { max = w; } void setVisibility(int v) { vis = v; }
    void post(Runnable r) { r.run(); } boolean requestFocus() { focused = this; asked++; return true; }
    void addView(View v, Object p) { text += v.text; v.at = p; }
}
class TextView extends View {}
class ImageView extends View { Object pic; boolean cover; void setImageBitmap(Object b) { pic = b; } void setImageDrawable(Object d) { pic = d; } }
class Cover { static void answer(ImageView iv, Object b) { if (b != null) iv.setImageBitmap(b); iv.cover = b == null; } static boolean up(ImageView iv) { return iv.cover; } }
class SparseIntArray { final Map<Integer, Integer> m = new HashMap<>(); void put(int k, int v) { m.put(k, v); } int get(int k) { return m.getOrDefault(k, 0); } }
class Bitmap {}
class Img {
    interface Cb { void done(Bitmap b); }
    static class Lane { static final int SHOWN = 1; }
    /** What's on its way, the oldest first. */
    static final Map<Object, Cb> way = new LinkedHashMap<>();
    static void load(Object c, String uri, int w, int prio, Object owner, Object target, Cb cb) { way.remove(target); way.put(target, cb); }
    static void forget(Object target) { way.remove(target); }
    static void in(int n, Bitmap b) { for (Iterator<Map.Entry<Object, Cb>> i = way.entrySet().iterator(); n-- > 0 && i.hasNext(); ) { Cb cb = i.next().getValue(); i.remove(); cb.done(b); } }
}
class LinearLayout extends View { static class LayoutParams { int leftMargin, rightMargin; } }
class V { static void unclip(View v) {} static TextView text(Object c, String t, float s, int w, int col) { TextView v = new TextView(); v.text = t; return v; } static TextView dim(TextView v, float a) { return v; } static final int TEXT = 0; static int dp(float v) { return (int) v; } static int px(float v) { return (int) v; } }

/** The page of a folder: the app's own loading, the views left out. */
class ServiceActivity extends Context {
    static final int EDGE = 40;
    static final String EXTRA_FOLDER = "folder", EXTRA_LIST = "list", EXTRA_NAME = "list_name", EXTRA_FROM = "list_from";
    final Folders.Folder folder;
    final String listName;
    final List<Nuvio.Item> items = new ArrayList<>();
    final List<Poster> posters = new ArrayList<>();
    final View status = new View(), grid = new View();
    TextView gridEnd;
    int shown = -1, folderRows, folderLeft, folderAt, pictures = -1;
    boolean gone, folderLate, folderFailed;
    static final Queue ASK = new Queue(); // lanes of its own
    static final int FOLDER_WAIT_MS = 3000;
    static final Streaming.Row DRAWN = new Streaming.Row("", new ArrayList<>());
    Streaming.Row[] folderGot;
    final Set<String> folderMissing = new LinkedHashSet<>();
    final List<String> rows = new ArrayList<>(), ids = new ArrayList<>();
    final List<View> firsts = new ArrayList<>();
    ServiceActivity(Folders.Folder f) { folder = f; listName = f.title; status.text = "loading"; View.focused = null; View.asked = 0; U.MAIN.later.clear(); loadFolder(); }
    boolean isFinishing() { return gone; }
    boolean isDestroyed() { return false; }
    SeeAll pager; final SparseIntArray folderCol = new SparseIntArray();
    void gridPictures(int row) { pictures = row; around(row); }
    /** The posters whose pictures were asked for, by row: "0:0-10 1:0-10". */
    String on() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < posters.size(); i++) {
            Poster p = posters.get(i); if (!p.on) continue;
            int j = i; while (j + 1 < posters.size() && posters.get(j + 1).on && posters.get(j + 1).row == p.row) j++;
            b.append(b.length() == 0 ? "" : " ").append(p.row).append(":").append(p.col).append("-").append(posters.get(j).col); i = j;
        }
        return b.toString();
    }
    LinearLayout.LayoutParams lpm(int w, int h, float l, float t, float r, float b) { return new LinearLayout.LayoutParams(); }
    View section(Streaming.Row r, List<Integer> idx) {
        if (idx.isEmpty()) return null;
        rows.add(r.title); ids.add(r.id);
        for (int i : idx) { Probe.is(posters.size(), i, "a title's number is its poster's"); posters.add(new Poster(new ImageView(), new TextView(), "p" + i, 87, folderRows, idx.indexOf(i))); }
        folderRows++;
        View v = new View(); firsts.add(v); return v;
    }
    Intent opens(final Streaming.Row r) { return //OPENS;
    }
//PAGE
}

public class Probe {
    static int checks;
    static final Context C = new Context();
    static void is(Object want, Object got, String what) { checks++; if (!String.valueOf(want).equals(String.valueOf(got))) throw new AssertionError(what + ": wanted " + want + ", got " + got); }
    static void yes(boolean b, String what) { is(true, b, what); }
    static String q(String s) { return s.replace('\\'', '"'); }
    static String src(String addon, String type, String id) { return q("{'addonId':'" + addon + "','type':'" + type + "','catalogId':'" + id + "'}"); }
    static String folder(String id, String title, String... sources) { return q("{'id':'" + id + "','title':'" + title + "','sources':[") + String.join(",", sources) + "]}"; }
    static String shelf(String id, String title, String... folders) { return q("{'id':'" + id + "','title':'" + title + "','folders':[") + String.join(",", folders) + "]}"; }
    static String file(String... shelves) { return "[" + String.join(",", shelves) + "]"; }
    static Folders.Kept read(String f) { try { return Folders.read(f); } catch (Folders.Bad e) { throw new AssertionError("a good file: " + e.getMessage() + " " + f.substring(0, Math.min(200, f.length()))); } }
    static void bad(String f, String want, String what) { try { Folders.read(f); } catch (Folders.Bad e) { is(want, e.getMessage(), what); return; } throw new AssertionError(what + ": taken"); }
    /** Everything kept, as one text. */
    static String all(Folders.Kept k) {
        StringBuilder b = new StringBuilder();
        for (Folders.Shelf s : k.shelves) {
            b.append("[").append(s.title).append(s.hidden ? " HIDDEN" : "");
            for (Folders.Folder f : s.folders) {
                b.append(" (").append(f.title).append(" ").append(f.cover).append(" ").append(f.back);
                for (Folders.Source l : f.lists) b.append(" ").append(l.addon).append("/").append(l.type).append("/").append(l.id).append("/").append(l.genre);
                b.append(")");
            }
            b.append("]");
        }
        return b + "-" + k.left;
    }
    static Folders.Kept back(Folders.Kept k, String what) {
        String kept = Folders.write(k);
        Folders.Kept again = Folders.parse(kept);
        is(all(k), all(again), what + ": what's kept reads back the same");
        for (int s = 0; s < again.shelves.size(); s++) for (int f = 0; f < again.shelves.get(s).folders.size(); f++) is(s + "/" + f, again.shelves.get(s).folders.get(f).key, "a folder's place");
        return again;
    }

    public static void main(String[] a) throws Exception {
        reading(); odd(); random(); keeping(); choosing(); inClassic(); inSettings(); addons(); page(); newer();
        System.out.println("PASS: your Nuvio collections, " + checks + " checks (the file, what's kept, the add-ons and a folder's page)");
    }

    static void reading() {
        String full = q("[{'id':'c1','title':'  Film \\\\n nights ','backdropImageUrl':'https://p.example/wide.jpg','pinToTop':true,'viewMode':'TABS','folders':["
                + "{'id':'f1','title':'Nineties','coverImageUrl':'HTTPS://p.example/90.png?key=1','focusGifUrl':'https://p.example/x.gif','coverEmoji':'x','tileShape':'LANDSCAPE','hideTitle':true,"
                + "'heroBackdropUrl':'http://p.example/90w.jpg','sources':[{'provider':'addon','addonId':'org.a','type':'movie','catalogId':'top','genre':'Drama'},"
                + "{'addonId':'org.a','type':'series','catalogId':'top','genre':'None'},{'provider':'ADDON','addonId':'org.b','type':'anime','catalogId':'new','genre':null},"
                + "{'provider':'tmdb','tmdbSourceType':'LIST','tmdbId':5},{'provider':'Tracker','trackerListId':'x'},{'provider':'tmdb','addonId':'org.a','type':'movie','catalogId':'top'},{'addonId':'org.a','type':'series','catalogId':'top'}]},"
                + "{'id':'f2','title':'Only TMDB','sources':[{'provider':'tmdb','tmdbId':5}]},"
                + "{'id':'f3','title':'Older','catalogSources':[{'addonId':'org.a','type':'movie','catalogId':'old'}]},"
                + "{'id':'f4','title':'Channels','sources':[{'addonId':'org.a','type':'tv','catalogId':'c'},{'addonId':'org.a','type':'channel','catalogId':'c'},{'addonId':'org.a','type':'events','catalogId':'c'}]}]},"
                + "{'id':'c2','title':'Empty','folders':[]},"
                + "{'id':'c3','title':'','folders':[{'id':'f','title':null,'coverImageUrl':'file:///data/x.png','heroBackdropUrl':'content://x','sources':[{'addonId':'org.a','type':'movie','catalogId':'x'}]}]}]");
        Folders.Kept k = read(full);
        is("[Film nights (Nineties HTTPS://p.example/90.png?key=1 http://p.example/90w.jpg org.a/movie/top/Drama org.a/series/top/null org.b/anime/new/null)"
                + " (Older null https://p.example/wide.jpg org.a/movie/old/null)][Nuvio collections (Nuvio collections null null org.a/movie/x/null)]-2", all(k), "a file with everything in it");
        is(3, k.folders(), "folders shown");
        is("2 collections, 3 folders. 2 left", Folders.state(k), "what the phone page says");
        back(k, "the whole file");
        is("1 collections, 1 folders.", Folders.state(read(file(shelf("c", "T", folder("f", "F", src("a", "movie", "x")))))), "nothing left out: nothing said about it");
        is("", Folders.state(new Folders.Kept()), "no collections, no line");

        // twice the same
        k = read(file(shelf("c", "Old", folder("f", "F", src("a", "movie", "x"))), shelf("d", "Other", folder("f", "F", src("a", "movie", "x"))), shelf("c", "New", folder("g", "G", src("a", "movie", "x")))));
        is("[New (G null null a/movie/x/null)][Other (F null null a/movie/x/null)]-0", all(k), "the same collection again: the last one, in the first one's place");
        k = read(file(shelf("c", "T", folder("f", "First", src("a", "movie", "x")), folder("f", "Again", src("a", "movie", "y")), folder("g", "Other", src("a", "movie", "x")))));
        is("[T (First null null a/movie/x/null) (Other null null a/movie/x/null)]-0", all(k), "the same folder again: once, and not counted as left out");
        k = read(q("[{'title':'No id','folders':[{'title':'A','sources':[") + src("a", "movie", "x") + q("]},{'title':'B','sources':[") + src("a", "movie", "x") + "]}]}," + shelf("", "Blank id", folder("", "C", src("a", "movie", "x"))) + "]");
        is(3, k.folders(), "no ids: all of them stay");

        // the limits
        List<String> many = new ArrayList<>(), lots = new ArrayList<>(), sources = new ArrayList<>();
        for (int i = 0; i < 25; i++) sources.add(src("a", "movie", "x" + i));
        for (int i = 0; i < 63; i++) many.add(folder("f" + i, "F" + i, src("a", "movie", "x")));
        for (int i = 0; i < 22; i++) lots.add(shelf("c" + i, "C" + i, folder("f", "F", src("a", "movie", "x"))));
        k = read(file(shelf("c", "T", many.toArray(new String[0]))));
        is("60 3", k.folders() + " " + k.left, "60 folders on a shelf, the rest counted");
        k = read(file(lots.toArray(new String[0])));
        is("20 2 C0 C19", k.shelves.size() + " " + k.left + " " + k.shelves.get(0).title + " " + k.shelves.get(19).title, "20 shelves, the first ones");
        is(20, read(file(shelf("c", "T", folder("f", "F", sources.toArray(new String[0]))))).shelves.get(0).folders.get(0).lists.size(), "20 lists in a folder");
        StringBuilder big = new StringBuilder(); for (int i = 0; i < 500; i++) big.append("x");
        many.clear(); lots.clear();
        for (int i = 0; i < 60; i++) many.add(q("{'id':'f" + i + "','title':'F','coverImageUrl':'https://p/" + big + "','heroBackdropUrl':'https://q/" + big + "','sources':[") + src("a", "movie", "x") + "]}");
        for (int i = 0; i < 10; i++) lots.add(shelf("c" + i, "C" + i, many.toArray(new String[0])));
        k = read(file(lots.toArray(new String[0])));
        is(600, k.folders() + k.left, "every folder shown or counted");
        yes(k.folders() > 150 && k.left > 300 && Folders.write(k).length() < Folders.MAX_KEPT * 1.1, "long links: it stops at about 200,000 characters: " + Folders.write(k).length());
        back(k, "a big one");
        // the first real file (24 December 2026): two add-ons of one maker, each with the same eight collections; every other field null
        lots.clear();
        for (int c = 0; c < 16; c++) {
            StringBuilder fs = new StringBuilder();
            for (int f = 0; f < 13; f++) {
                String src = q("{'type':'movie','genre':'None','title':'','addonId':'app.maker." + c / 8 + "','provider':'addon','addonName':null,'catalogId':'list_" + c % 8 + "_" + f + "','catalogName':null,'addonBaseUrl':null,'tmdbSourceType':null,'tmdbId':null,'mediaType':null,'filters':null}");
                fs.append(f == 0 ? "" : ",").append(q("{'id':'" + c + "-" + f + "','title':'Folder " + f + "','sources':[")).append(src).append(q("],'hideTitle':true,'tileShape':'LANDSCAPE','coverEmoji':null,'focusGifUrl':null,'heroVideoUrl':null,'coverImageUrl':'https://p/" + f + ".webp?v=7','heroBackdropUrl':'https://q/" + f + ".webp?v=7','catalogSources':[")).append(src).append("]}");
            }
            lots.add(q("{'id':'id" + c + "','title':'C" + c % 8 + "','folders':[") + fs + q("],'pinToTop':false,'viewMode':'FOLLOW_LAYOUT','showAllTab':true,'backdropImageUrl':null,'focusGlowEnabled':null}"));
        }
        k = read(file(lots.toArray(new String[0])));
        is("16 208 0", k.shelves.size() + " " + k.folders() + " " + k.left, "a real file's sixteen collections: all of them");
        is("Folder 12 https://p/12.webp?v=7 https://q/12.webp?v=7 app.maker.1/movie/list_7_12/null", k.shelves.get(15).folders.get(12).title + " " + k.shelves.get(15).folders.get(12).cover + " " + k.shelves.get(15).folders.get(12).back + " " + k.shelves.get(15).folders.get(12).lists.get(0).addon + "/movie/" + k.shelves.get(15).folders.get(12).lists.get(0).id + "/" + k.shelves.get(15).folders.get(12).lists.get(0).genre, "and each folder as it is there");
        back(k, "a real one");
        // a file that would fill the TV's memory: refused before any of it is read
        StringBuilder flood = new StringBuilder("[{\\"folders\\":[]}"); for (int i = 0; i < 60000; i++) flood.append(",{\\"folders\\":[]}");
        org.json.JSONTokener.read = 0;
        bad(flood.append("]").toString(), "BAD FILE", "sixty thousand empty collections"); is(0, org.json.JSONTokener.read, "not one of them made");
        yes(!Folders.tooMuch(",;{[", 4) && Folders.tooMuch(",;{[", 3) && Folders.tooMuch("\\",,,,\\"", 3) && !Folders.tooMuch("]}:\\"x", 0), "each comma, semicolon and opening bracket, inside a text too");
        yes(Folders.MAX_MARKS >= 5 * 18469 && 2 * Folders.MAX_MARKS <= 200000, "five times the first real file, and never what fills a small TV");
        k = read(file(shelf("c", "T" + big, folder("f", "\\uD83C\\uDFAC" + big, src("a", "movie", "x")))));
        is(60, k.shelves.get(0).title.length(), "a long title is cut"); yes(k.shelves.get(0).title.endsWith("\\u2026"), "and says so");
        String emoji = String.join("", Collections.nCopies(70, "\\uD83C\\uDFAC"));
        String cut = read(file(shelf("c", emoji, folder("f", "F", src("a", "movie", "x"))))).shelves.get(0).title;
        yes(cut.length() <= 2 * Folders.MAX_TITLE && !Character.isHighSurrogate(cut.charAt(cut.length() - 2)), "never through the middle of an emoji");
        k = read(q("[{'title':'T','folders':[{'title':'F','coverImageUrl':'https://p/" + big + big + "','sources':[") + src("a", "movie", "x") + "," + src(big.toString(), "movie", "x") + "," + src("a", "movie", big.toString()) + "]}]}]");
        is("[T (F null null a/movie/x/null)]-0", all(k), "a link or id that's far too long is left out");
    }

    static void odd() {
        for (String f : new String[] {"", "null", "{}", "[]", "[1,2]", "[{}]", "nonsense", "[{\\"folders\\":3}]", "[[]]", "[{\\"title\\":\\"x\\"}]", "{\\"collections\\":[]}", "[{\\"folders\\":[]}", "\\uFEFF"}) bad(f, "BAD FILE", "not a collections file: " + f);
        bad(q("[{'folders':[]}]"), "NOTHING TO SHOW", "collections without folders");
        bad(file(shelf("c", "T", folder("f", "F", "{\\"provider\\":\\"tmdb\\"}"))), "NOTHING TO SHOW", "only lists it can't show");
        bad(file(shelf("c", "T", folder("f", "F", src("", "movie", "x"), src("a", "", "x"), src("a", "movie", "")))), "NOTHING TO SHOW", "lists that name nothing");
        is("[7 (F null null a/movie/x/null)]-0".replace("7", "Nuvio collections"), all(read(q("[{'id':7,'title':7,'folders':[4,null,{'id':[],'title':'F','coverImageUrl':{},'sources':[null,2,") + src("a", "movie", "x") + "]}]}]")), "numbers and nulls where texts should be");
    }

    static void random() {
        String[] bits = {"{", "}", "[", "]", ",", ":", "null", "7", "\\"id\\"", "\\"title\\"", "\\"folders\\"", "\\"sources\\"", "\\"addonId\\"", "\\"type\\"", "\\"catalogId\\"", "\\"movie\\"", "\\"x\\"", "\\"https://p/x\\"", "\\"coverImageUrl\\"", "\\"javascript:x\\"", "\\"catalogSources\\"", "\\"provider\\""};
        String good = file(shelf("c", "T", folder("f", "F", src("a", "movie", "x"), src("b", "series", "y")), folder("g", "G", src("a", "movie", "z"))), shelf("d", "U", folder("h", "H", src("c", "movie", "x"))));
        int taken = 0;
        for (int seed = 0; seed < 20000; seed++) {
            Random r = new Random(seed);
            StringBuilder b = new StringBuilder(good);
            for (int i = r.nextInt(4) + 1; i > 0; i--) {
                int at = r.nextInt(b.length()), n = r.nextInt(12);
                if (r.nextBoolean()) b.delete(at, Math.min(b.length(), at + n)); else b.insert(at, bits[r.nextInt(bits.length)]);
                if (b.length() == 0) b.append("[");
            }
            try {
                Folders.Kept k = Folders.read(b.toString());
                taken++;
                yes(k.folders() > 0, "a file that's taken shows something: " + b);
                for (Folders.Shelf s : k.shelves) for (Folders.Folder f : s.folders) yes(!f.lists.isEmpty() && f.title != null && (f.cover == null || f.cover.startsWith("http")) && (f.back == null || f.back.startsWith("http")), "whole folders only: " + b);
                back(k, "seed " + seed);
            } catch (Folders.Bad ok) { checks++; }
        }
        yes(taken > 2000 && taken < 19000, "some were still good: " + taken);
        String kept = Folders.write(read(good));
        for (int seed = 0; seed < 5000; seed++) { // a backup changed by hand
            Random r = new Random(seed);
            StringBuilder b = new StringBuilder(kept);
            for (int i = r.nextInt(3) + 1; i > 0; i--) { int at = r.nextInt(b.length()); if (r.nextBoolean()) b.deleteCharAt(at); else b.insert(at, bits[r.nextInt(bits.length)]); }
            for (Folders.Shelf s : Folders.parse(b.toString()).shelves) for (Folders.Folder f : s.folders) yes(!f.lists.isEmpty() && f.title != null && f.key != null && (f.cover == null || f.cover.startsWith("http")), "whole folders only: " + b);
        }
    }

    static void keeping() throws Exception {
        String good = file(shelf("c", "T", folder("f", "F", src("a", "movie", "x"))), shelf("d", "U", folder("g", "G", src("a", "movie", "y")), folder("h", "H", src("a", "movie", "z"))));
        yes(!Folders.any(C) && Folders.load(C).shelves.isEmpty(), "none at first");
        Folders.save(C, good);
        yes(Folders.any(C), "there they are");
        is("[T (F null null a/movie/x/null)][U (G null null a/movie/y/null) (H null null a/movie/z/null)]-0", all(Folders.load(C)), "kept");
        yes(Folders.load(C) == Folders.load(C), "read once");
        is("H", Folders.folder(C, "1/1").title, "a folder by its place"); is("U", Folders.shelfOf(C, Folders.folder(C, "1/1")), "and its shelf");
        is(null, Folders.folder(C, "1/2"), "one that isn't there"); is(null, Folders.folder(C, null), "or none asked for");
        String was = U.prefs.getString(Folders.P_FILE, "");
        try { Folders.save(C, "[]"); throw new AssertionError("taken"); } catch (Folders.Bad e) { is(was, U.prefs.getString(Folders.P_FILE, ""), "a wrong file changes nothing"); }
        Folders.save(C, file(shelf("e", "V", folder("f", "F", src("a", "movie", "x")))));
        is("[V (F null null a/movie/x/null)]-0", all(Folders.load(C)), "a new file takes the old one's place");
        Folders.remove(C);
        yes(!Folders.any(C) && Folders.load(C).shelves.isEmpty() && !U.prefs.m.containsKey(Folders.P_FILE), "Remove: nothing stays behind");
        for (String odd : new String[] {"x", "[]", "{}", "{\\"s\\":4}", "{\\"x\\":-3,\\"s\\":[{\\"f\\":[{\\"t\\":\\"F\\",\\"l\\":[]}]}]}"}) { U.prefs.m.put(Folders.P_FILE, odd); is("-0", all(Folders.load(C)), "damaged: none, no crash: " + odd); }
        // a backup changed by hand: the same limits as for Nuvio's own file
        StringBuilder many = new StringBuilder("{\\"t\\":\\"empty\\",\\"l\\":[]}");
        for (int i = 0; i < Folders.MAX_FOLDERS + 9; i++) many.append(",{\\"t\\":\\"F").append(i).append("\\",\\"c\\":\\"file:///x\\",\\"b\\":\\"content://x\\",\\"l\\":[{\\"a\\":\\"org.a\\",\\"t\\":\\"movie\\",\\"i\\":\\"x\\"}]}");
        U.prefs.m.put(Folders.P_FILE, "{\\"x\\":0,\\"s\\":[{\\"t\\":\\"E\\",\\"f\\":[]},{\\"t\\":\\"S\\",\\"f\\":[" + many + "]}]}");
        Folders.Kept k = Folders.load(C);
        is(1, k.shelves.size(), "an empty shelf is none"); is(Folders.MAX_FOLDERS, k.folders(), "no more folders than from a file");
        for (int i = 0; i < Folders.MAX_FOLDERS; i++) { Folders.Folder f = k.shelves.get(0).folders.get(i); is("F" + i + " 0/" + i + " null null", f.title + " " + f.key + " " + f.cover + " " + f.back, "each at its place on the shelf, and only pictures from the web"); }
        // and the same room in memory
        StringBuilder id = new StringBuilder(), fat = new StringBuilder(); for (int i = 0; i < 290; i++) id.append("i");
        for (int f = 0; f < 60; f++) { fat.append(f == 0 ? "" : ",").append("{\\"t\\":\\"F" + f + "\\",\\"l\\":["); for (int l = 0; l < 20; l++) fat.append(l == 0 ? "" : ",").append("{\\"a\\":\\"" + id + "\\",\\"t\\":\\"movie\\",\\"i\\":\\"" + id + l + "\\"}"); fat.append("]}"); }
        k = Folders.parse("{\\"x\\":2,\\"s\\":[{\\"t\\":\\"S\\",\\"f\\":[" + fat + "]}]}");
        yes(k.folders() > 10 && k.folders() < 20 && Folders.write(k).length() < Folders.MAX_KEPT * 1.1, "it stops at about 200,000 characters: " + k.folders());
        is(62, k.folders() + k.left, "and counts the rest"); is("0/" + (k.folders() - 1), k.shelves.get(0).folders.get(k.folders() - 1).key, "their places run on");
        String one = "{\\"x\\":0,\\"s\\":[{\\"t\\":\\"S\\",\\"f\\":[{\\"t\\":\\"F\\",\\"l\\":[{\\"a\\":\\"a\\",\\"t\\":\\"movie\\",\\"i\\":\\"x\\"}]}]}]";
        is(1, Folders.parse(one + "}").folders(), "a small one");
        is(0, Folders.parse(one + ",\\"y\\":\\"" + String.join("", Collections.nCopies(Folders.MAX_RAW / 290 + 1, id)) + "\\"}").folders(), "far too long: none of it");
        org.json.JSONTokener.read = 0; is(0, Folders.parse(one + ",\\"y\\":[" + String.join("", Collections.nCopies(2 * Folders.MAX_MARKS, "1,")) + "1]}").folders(), "far too much in it: none of it"); is(0, org.json.JSONTokener.read, "nor read");
        U.prefs.m.clear();
    }

    static Stremio.Catalog cat(String t, String i, String n) { return new Stremio.Catalog(t, i, n); }
    static Folders.Source s(String addon, String type, String id, String genre) { return new Folders.Source(addon, type, id, genre); }

    static String names(List<Folders.Shelf> l) { StringBuilder b = new StringBuilder(); for (Folders.Shelf s : l) b.append(s.title).append(" "); return b.toString().trim(); }

    /** Which collections are on Home (1.9.3, GitHub #21). */
    static void choosing() throws Exception {
        String f = folder("f", "F", src("a", "movie", "x")), three = file(shelf("1", "One", f), shelf("2", "Two", f), shelf("3", "Three", f));
        Folders.save(C, three);
        Folders.Kept k = Folders.load(C);
        is("One Two Three", names(k.shown), "all of them at first");
        String asWas = U.prefs.getString(Folders.P_FILE, "");
        yes(Folders.show(C, k, 1, false), "hidden");
        is("One Two Three false", names(k.shown) + " " + k.shelves.get(1).hidden, "what Home is reading meanwhile isn't touched");
        k = Folders.load(C);
        is("One Three", names(k.shown), "the second one is gone from Home"); is(3, k.shelves.size(), "and still in the list");
        is("Three", Folders.shelfOf(C, Folders.folder(C, "2/0")), "the others keep their place, so a folder that's open stays the same one");
        yes(Folders.load(C).shown == k.shown, "the same ones again: Home has nothing to do");
        Folders.Kept old = k;
        Folders.save(C, file(shelf("3", "Three", f), shelf("4", "Four", f), shelf("2", "Two, renamed", f)));
        k = Folders.load(C);
        is("Three Four", names(k.shown), "another file: the hidden one stays hidden, also under a new name; a new one shows");
        yes(!Folders.show(C, old, 0, false), "the list in Settings was of the file before"); is("Three Four", names(Folders.load(C).shown), "then nothing changes");
        yes(Folders.show(C, k, 2, true), "back"); is("Three Four Two, renamed", names(Folders.load(C).shown), "ticked again");
        for (int i = 0; i < 3; i++) yes(Folders.show(C, Folders.load(C), i, false), "one by one");
        is("", names(Folders.load(C).shown), "all hidden: none on Home"); yes(Folders.any(C), "and the file is still here");
        String before = U.prefs.getString(Folders.P_FILE, "");
        try { Folders.save(C, "[]"); throw new AssertionError("taken"); } catch (Folders.Bad e) { is(before, U.prefs.getString(Folders.P_FILE, ""), "a wrong file changes nothing here either"); }
        Folders.remove(C); Folders.save(C, three); is(asWas, U.prefs.getString(Folders.P_FILE, ""), "taken away and added again: a fresh start");
        // a file from 1.9.2: no ids. Two add-ons of one maker, each with a collection "Films"
        String l = "'f':[{'t':'F','c':'https://p/1.png','l':[{'a':'a','t':'movie','i':'x'}]}]";
        U.prefs.m.put(Folders.P_FILE, q("{'x':0,'s':[{'t':'Films'," + l + "},{'t':'Films'," + l + "},{'t':'Kids'," + l + "}]}"));
        k = Folders.load(C);
        is("Films Films Kids", names(k.shown), "all on Home, as before");
        Folders.show(C, k, 1, false);
        is("Films Kids", names(Folders.load(C).shown), "the second");
        Folders.save(C, file(shelf("a", "Films", f), shelf("b", "Films", folder("g", "G", src("a", "movie", "y"))), shelf("c", "Kids", f)));
        k = Folders.load(C);
        is("Films Kids", names(k.shown), "found by name, and only one of the two"); yes(k.shelves.get(1).hidden && !k.shelves.get(0).hidden, "the second is still the hidden one");
        // Nuvio made the ids anew: by name then; an id goes before a name
        Folders.save(C, file(shelf("z", "Films", f), shelf("b", "Mine", f)));
        k = Folders.load(C); is("Films", names(k.shown), "by its id, whatever it's called now");
        Folders.save(C, file(shelf("new", "Mine", f), shelf("y", "Films", f)));
        k = Folders.load(C); is("Films", names(k.shown), "a new id, the same name");
        Folders.save(C, file(shelf("y", "Mine", f), shelf("q", "Films", f)));
        k = Folders.load(C); is("Mine", names(k.shown).split(" ")[0], "an id goes before a name: the one that showed, by its id");
        is("", names(Folders.parse("damaged").shown), "damaged: none");
        // the phone sends another file just while you tick one (Codex's first review of 1.9.3): one after the other
        for (String next : new String[] {file(shelf("1", "One", f)), three}) {
            Folders.remove(C); Folders.save(C, three); Folders.Kept seen = Folders.load(C); Throwable[] wrong = {null};
            Thread phone = new Thread(() -> { try { Folders.save(C, next); } catch (Throwable e) { wrong[0] = e; } });
            U.prefs.reads = 0; U.prefs.afterRead = () -> { phone.start(); try { phone.join(150); } catch (InterruptedException e) { throw new AssertionError(e); } };
            yes(Folders.show(C, seen, 2, false), "unticked"); phone.join(5000); is(null, wrong[0], "no crash");
            is(next == three ? "One Two" : "One", names(Folders.load(C).shown), "the new file, and what you just hid stays hidden");
        }
        // a backup is put back just then (Codex's second review of 1.9.3)
        String fewer = Folders.write(Folders.read(file(shelf("9", "Restored", f)))), asIs;
        for (String in : new String[] {fewer, null}) {
            Folders.remove(C); Folders.save(C, three); Folders.Kept seen = Folders.load(C); Throwable[] wrong = {null}; asIs = U.prefs.m.get(Folders.P_FILE);
            SharedPreferences.Editor ed = U.prefs.edit().clear().putString("other", "1").putString(Folders.P_FILE, in == null ? asIs : in); // a backup without them has what was here when it began
            Thread phone = new Thread(() -> { try { Folders.restore(C, ed, in != null); } catch (Throwable e) { wrong[0] = e; } });
            U.prefs.reads = 0; U.prefs.afterRead = () -> { phone.start(); try { phone.join(150); } catch (InterruptedException e) { throw new AssertionError(e); } };
            yes(Folders.show(C, seen, 2, false), "unticked"); phone.join(5000); is(null, wrong[0], "no crash");
            is(in == null ? "One Two" : "Restored", names(Folders.load(C).shown), in == null ? "a backup without collections: they stay, and so does what you just hid" : "the backup's own collections"); is("1", U.prefs.m.get("other"), "and the rest of the backup");
        }
        Folders.remove(C); Folders.restore(C, U.prefs.edit().clear().putString(Folders.P_FILE, "left over"), false); is(null, U.prefs.m.get(Folders.P_FILE), "none here and none in the backup: none");
        U.prefs.m.clear();
    }

    /** The one that stands in for the services in Classic (1.9.4, GitHub #21). */
    static void inClassic() throws Exception {
        String f = folder("f", "F", src("a", "movie", "x")), three = file(shelf("1", "One", f), shelf("2", "Two", f), shelf("3", "Three", f));
        Folders.save(C, three); String fresh = U.prefs.getString(Folders.P_FILE, "");
        Folders.Kept k = Folders.load(C); is("", names(k.inClassic), "none until you choose: Classic as it was");
        yes(Folders.inClassic(C, k, 1), "chosen"); is("", names(k.inClassic), "what Home is reading meanwhile isn't touched");
        k = Folders.load(C); is("Two", names(k.inClassic), "that one"); is("One Two Three", names(k.shown), "the dock keeps all of them");
        yes(k.inClassic.get(0) == k.shelves.get(1), "the same one, so the list in Settings can find it");
        yes(Folders.inClassic(C, k, 2), "another"); k = Folders.load(C); is("Three", names(k.inClassic), "never two");
        yes(Folders.show(C, k, 2, false), "hidden over the dock"); k = Folders.load(C); is("Three | One Two", names(k.inClassic) + " | " + names(k.shown), "the two are chosen apart");
        yes(Folders.show(C, k, 2, true), "and back"); Folders.Kept old = Folders.load(C); is("Three", names(old.inClassic), "ticking leaves it alone");
        Folders.save(C, file(shelf("3", "Three, renamed", f), shelf("4", "Four", f)));
        k = Folders.load(C); is("Three, renamed", names(k.inClassic), "another file: still the same collection");
        yes(!Folders.inClassic(C, old, 0), "the list in Settings was of the file before"); is("Three, renamed", names(Folders.load(C).inClassic), "then nothing changes");
        yes(Folders.inClassic(C, k, -1), "the services again"); is("", names(Folders.load(C).inClassic), "none");
        Folders.save(C, three); is(fresh, U.prefs.getString(Folders.P_FILE, ""), "and nothing of it stays behind in what's kept");
        Folders.inClassic(C, Folders.load(C), 0); Folders.save(C, file(shelf("8", "Eight", f))); is("", names(Folders.load(C).inClassic), "it isn't in the new file: the services come back");
        String l = "'f':[{'t':'F','l':[{'a':'a','t':'movie','i':'x'}]}]"; // a backup changed by hand: two of them, or no yes or no
        is("B", names(Folders.parse(q("{'x':0,'s':[{'t':'A','k':1," + l + "},{'t':'B','k':true," + l + "},{'t':'C','k':true," + l + "}]}")).inClassic), "the first that says so");
        yes(!Folders.parse(q("{'x':0,'s':[{'t':'A','k':true," + l + "},{'t':'B','k':true," + l + "}]}")).shelves.get(1).classic, "and the other one is none any more");
        Folders.remove(C); is("", names(Folders.load(C).inClassic), "Remove: none"); U.prefs.m.clear();
    }

    /** Settings' own row and its two lists (1.10, GitHub #21): what each line does, before there are any too. */
    static void inSettings() throws Exception {
        String f = folder("f", "F", src("a", "movie", "x")), three = file(shelf("1", "One", f), shelf("2", "Two", f), shelf("3", "Three", f));
        for (boolean dock : new boolean[] {true, false}) {
            InSettings s = new InSettings(dock);
            is("none", s.value.get(), "none yet, and it says so");
            s.ok.run(); is("phone: phone_sub_collections", s.did(), "OK is the QR code, with where to go on the phone"); yes(s.menu == null, "and no empty list");
            yes(s.servicesShelf(), "the services keep their switch");
            Folders.save(C, three); // chosen on the phone, with Settings still open
            is(dock ? "count_of_max 3 3" : "hm_services", s.value.get(), "the row knows at once");
            s.ok.run(); is("", s.did(), "now it's the list");
            is(dock ? "+One +Two +Three wall_add_remove done" : "+hm_services One Two Three wall_add_remove", s.lines(), "the phone's line comes after them");
            s.pick.on(dock ? 3 : 4); is("phone: phone_sub_collections", s.did(), "that line");
            is("One Two Three |", names(Folders.load(C).shown) + " |" + names(Folders.load(C).inClassic), "changes nothing itself");
            if (dock) {
                s.ok.run(); s.pick.on(4); is("", s.did(), "Done"); is("One Two Three", names(Folders.load(C).shown), "changes nothing");
                s.pick.on(2); is("again 2", s.did(), "a tick: the list stays open there"); is("One Two", names(Folders.load(C).shown), "the last one, unticked");
                is("count_of_max 2 3", s.value.get(), "and counted"); Folders.inClassic(C, Folders.load(C), 0); yes(s.servicesShelf(), "over the dock both have a shelf, whatever Classic shows");
            } else {
                s.ok.run(); s.pick.on(3); is("again", s.did(), "the page follows"); is("Three", names(Folders.load(C).inClassic), "the last collection is a collection, not the phone's line");
                is("Three", s.value.get(), "named"); yes(!s.servicesShelf(), "it has the services' place: their switch goes");
                s.ok.run(); is("hm_services One Two +Three wall_add_remove", s.lines(), "the tick is there");
                s.pick.on(0); s.did(); is("hm_services", s.value.get(), "the services again"); yes(s.servicesShelf(), "and their switch is back");
                s.ok.run(); s.pick.on(1); s.did(); yes(!s.servicesShelf(), "once more, and then");
            }
            s.ok.run(); Folders.remove(C); // on the phone, with the list open
            s.pick.on(0); s.did(); is("none", s.value.get(), "taken away on the phone meanwhile: none, and no crash"); yes(s.servicesShelf(), "the services' switch is back too");
            U.prefs.m.clear();
        }
    }

    /** That part of Settings, as it is in the app. */
    static class InSettings {
        interface Pick { void on(int which); }
        final boolean dock; String[] menu; int at; Pick pick; String did = ""; java.util.function.Supplier<String> value; Runnable ok;
        final InSettings glassMenu = this; final List<Runnable> refreshers = new ArrayList<>();
        InSettings(boolean dock) { this.dock = dock; U.prefs.dock = dock; refreshers.add(() -> did += "again "); row(); }
        void show(String title, String[] opts, int at, Pick p) { menu = opts; this.at = at; pick = p; }
        void showPhoneSetup(String what) { did += "phone: " + what; }
        void refreshAll() { did += "again "; }
        void action(String title, String help, java.util.function.Supplier<String> v, Runnable r) { value = v; ok = r; }
        String did() { String d = did.trim() + (did.contains("again") && dock && menu != null ? " " + at : ""); did = ""; return d; }
        String lines() { StringBuilder b = new StringBuilder(); for (String o : menu) b.append(o.replace("\u2713   ", "+").replaceAll("  \u00b7.*", "")).append(' '); return b.toString().trim(); }
        void row() {
//ROW
        }
//SETTINGS
    }

    /** A folder's list, as its page asks for it. */
    static Addons.HomeList list(Folders.Source s) { return Folders.list(C, s); }
    static String named(String type, String name) { return Addons.listName(cat(type, "x", name)); }
    static String toRead(Folders.Source... l) { StringBuilder b = new StringBuilder(); for (Addons.Addon a : Folders.toRead(C, folderOf(l))) b.append(a.name).append(" "); return b.toString().trim(); }

    /** A list that isn't in the saved copy of what its add-on offers (1.9.3, GitHub #21): read again, once. */
    static void newer() throws Exception {
        Addons.Addon one = new Addons.Addon("A"), two = new Addons.Addon("B");
        Folders.Source fresh = s("org.a", "movie", "nuevas", null), old = s("org.a", "movie", "top", null), gone = s("org.a", "movie", "never", null), other = s("org.b", "movie", "new", null);
        Stremio.Manifest was = new Stremio.Manifest("org.a", cat("movie", "top", "Popular")), now = new Stremio.Manifest("org.a", cat("movie", "top", "Popular"), cat("movie", "nuevas", "Nuevas Peliculas")), b = new Stremio.Manifest("org.b", cat("movie", "new", "New movies"));
        Runnable start = () -> { Addons.here.clear(); Addons.later.clear(); Addons.here.put(two, b); Addons.here.put(one, was); Addons.stale = 0; Addons.down = false; };
        String file = file(shelf("1", "One", folder("f", "F", src("a", "movie", "x"))));
        Folders.save(C, file); start.run();
        is("", toRead(old, other), "all its lists are in the copies: nothing to read"); is("", toRead(s("org.zz", "movie", "x", null)), "an add-on that isn't here can't be read");
        is("A", toRead(old, fresh, gone, other), "the one that lacks a list, once"); is("Films", list(fresh).name, "until then it only has its kind");
        // the page: the rows that are sure come at once, the other when its add-on has answered, with its name and See all
        Addons.later.put(one, now); ServiceActivity p = new ServiceActivity(folderOf(old, fresh, other));
        ServiceActivity.ASK.waiting.remove(0).run(); is(3, ServiceActivity.ASK.waiting.size(), "two lists, and the add-on that's read again");
        ServiceActivity.ASK.waiting.remove(0).run(); ServiceActivity.ASK.waiting.remove(0).run(); is("[Popular \u00b7 Films]", p.rows, "the first one shows, the third waits for the second");
        run(null); is("[Popular \u00b7 Films, Nuevas Peliculas, New movies]", p.rows, "each by its own name"); is("[fpA|movie|top, fpA|movie|nuevas, fpB|movie|new]", p.ids, "with See all"); is(1, Addons.stale, "one add-on read, once");
        is("", toRead(old, fresh, gone), "read just now: a list it still doesn't have doesn't ask again");
        p = new ServiceActivity(folderOf(gone, old)); run(null); is("[Films, Popular \u00b7 Films]", p.rows, "that one keeps its kind, as in Nuvio"); is(1, Addons.stale, "and nothing is read for it");
        Folders.save(C, file); is("A", toRead(gone), "another file: once more, its lists can be new"); is("", toRead(old), "not for the ones it has"); Folders.read(C, one);
        is("", toRead(gone), "until then not"); Folders.read(C, one); is("", toRead(gone), "read"); Folders.restore(C, U.prefs.edit(), true); is("A", toRead(gone), "a backup put back: once more too");
        // two set-ups of one add-on, and one list is in neither copy: the first may get both, so nothing is asked of the second before (Codex's second review of 1.9.3)
        for (int seed = 0; seed < 20; seed++) for (boolean gets : new boolean[] {true, false}) {
            Addons.Addon t1 = new Addons.Addon("T1"), t2 = new Addons.Addon("T2"); Folders.restore(C, U.prefs.edit(), true); Addons.here.clear(); Addons.later.clear();
            Addons.here.put(t1, new Stremio.Manifest("org.t", cat("movie", "else", "Else"))); Addons.here.put(t2, new Stremio.Manifest("org.t", cat("movie", "one", "One of two")));
            Addons.later.put(t1, gets ? new Stremio.Manifest("org.t", cat("movie", "else", "Else"), cat("movie", "one", "One"), cat("movie", "two", "Two")) : new Stremio.Manifest("org.t", cat("movie", "else", "Else"), cat("movie", "two", "Two")));
            Folders.save(C, file(shelf("c", "T", folder("f", "F", src("org.t", "movie", "else"), src("org.t", "movie", "one"), src("org.t", "movie", "two")))));
            p = new ServiceActivity(Folders.folder(C, "0/0")); ServiceActivity.ASK.waiting.remove(0).run(); is(3, ServiceActivity.ASK.waiting.size(), "the first list is certain; both are read again"); run(new Random(seed));
            is(gets ? "[fpT1|movie|else, fpT1|movie|one, fpT1|movie|two]" : "[fpT1|movie|else, fpT2|movie|one, fpT1|movie|two]", p.ids, "each from the first that has it");
            for (String id : p.ids) yes(Folders.list(C, "0/0", id) != null, "See all finds it: " + id);
        }
        // the first set-up had the list, and lost it when it was read again: its row is there already, and See all takes the other's
        for (boolean other2 : new boolean[] {true, false}) {
            Addons.Addon t1 = new Addons.Addon("T1"), t2 = new Addons.Addon("T2"); Addons.here.clear(); Addons.later.clear();
            Addons.here.put(t1, new Stremio.Manifest("org.t", cat("movie", "one", "One"))); if (other2) Addons.here.put(t2, new Stremio.Manifest("org.t", cat("movie", "one", "Other one"))); Addons.later.put(t1, new Stremio.Manifest("org.t", cat("movie", "two", "Two")));
            Folders.save(C, file(shelf("c", "T", folder("f", "F", src("org.t", "movie", "one"), src("org.t", "movie", "two"))))); p = new ServiceActivity(Folders.folder(C, "0/0")); ServiceActivity.ASK.waiting.remove(0).run(); while (ServiceActivity.ASK.waiting.size() > (other2 ? 2 : 1)) ServiceActivity.ASK.waiting.remove(ServiceActivity.ASK.waiting.size() - 1).run(); // the row's own list last, or it waits
            run(null); is(2, p.ids.size(), "both rows"); for (String id : p.ids) yes(Folders.list(C, "0/0", id) != null, "See all still finds it: " + id);
            is(null, Folders.list(C, "0/0", "fpGone|movie|one"), "not for an add-on that's gone"); is(null, Folders.list(C, "0/0", "fpT1|movie|three"), "nor for a list the folder doesn't have");
            is(other2 ? "https://T2.example/secret" : "https://T1.example/secret", Folders.list(C, "0/0", "fpT1|movie|one").base, "from the one that has it, else its own, by name");
        }
        // a backup put back while an add-on was being read for the file before: it's read once more for the new one
        start.run(); Addons.meanwhile = () -> Folders.restore(C, U.prefs.edit(), true); Folders.read(C, one); is("A", toRead(gone), "that read was for the old file"); Folders.read(C, one); is("", toRead(gone), "this one counts");
        // the first set-up isn't read again: then the second's row doesn't wait for some other add-on
        Addons.Addon t1 = new Addons.Addon("T1"), t2 = new Addons.Addon("T2"), slow = new Addons.Addon("S"); Folders.restore(C, U.prefs.edit(), true); Addons.here.clear(); Addons.later.clear();
        Addons.here.put(t1, new Stremio.Manifest("org.t", cat("movie", "else", "Else"))); Addons.here.put(t2, new Stremio.Manifest("org.t", cat("movie", "one", "One"))); Addons.here.put(slow, null); Addons.later.put(slow, new Stremio.Manifest("org.s", cat("movie", "s", "Slow")));
        p = new ServiceActivity(folderOf(s("org.t", "movie", "one", null), s("org.s", "movie", "s", null))); ServiceActivity.ASK.waiting.remove(0).run(); ServiceActivity.ASK.waiting.remove(0).run(); is("[fpT2|movie|one]", p.ids, "it's there while the slow one is still being read"); run(null); is("[fpT2|movie|one, fpS|movie|s]", p.ids, "and then the slow one");
        // it can't be reached: the row shows as before, and another time it's tried again
        start.run(); Addons.down = true; p = new ServiceActivity(folderOf(old, fresh)); run(null); is("[Popular \u00b7 Films, Films]", p.rows, "no answer: what there is"); is(1, Addons.stale, "tried"); is("A", toRead(fresh), "and it will be again");
        // the same add-on twice, set up two ways: the one that has the list is enough
        start.run(); Addons.Addon twin = new Addons.Addon("T"); Addons.here.put(twin, now); is("", toRead(fresh), "one of the two has it"); is("A T", toRead(gone), "neither: both");
        Addons.here.put(twin, null); is("T", toRead(old), "not read yet: always"); is("A T", toRead(fresh), "with the other");
        Addons.here.clear(); Addons.later.clear(); Addons.stale = 0; Addons.down = false; Folders.remove(C); U.prefs.m.clear();
    }

    static void addons() {
        Stremio.Manifest a = new Stremio.Manifest("org.a", cat("movie", "top", "Popular"), cat("series", "top", "Popular")), b = new Stremio.Manifest("org.b", cat("movie", "new", "New movies"), cat("movie", "top", "Mine"));
        is(0, Folders.from(Arrays.asList(a, b), s("org.a", "movie", "top", null)), "the add-on the file names");
        is(1, Folders.from(Arrays.asList(b, a), s("org.a", "movie", "top", null)), "also when another before it has the list too");
        is(1, Folders.from(Arrays.asList(a, b), s("org.a", "movie", "new", null)), "it hasn't got the list: another that does");
        is(-1, Folders.from(Arrays.asList(a, b), s("org.gone", "movie", "new", null)), "it isn't here: another's list of the same name can be other films");
        is(0, Folders.from(Arrays.asList(a, b), s("org.a", "movie", "hidden", null)), "nobody offers it: the one the file names is asked anyway");
        is(-1, Folders.from(Arrays.asList(a, b), s("org.gone", "movie", "hidden", null)), "not here at all");
        is(-1, Folders.from(Arrays.asList(a, b), s("org.gone", "series", "new", null)), "films aren't series");
        is(1, Folders.from(Arrays.asList(a, a, b), s("org.a", "movie", "x", null)) + 1, "the same add-on twice: the first");
        is(1, Folders.from(Arrays.asList(new Stremio.Manifest("org.a"), a), s("org.a", "movie", "top", null)), "or the one of the two that has it");
        is(-1, Folders.from(Arrays.asList((Stremio.Manifest) null), s("org.a", "movie", "top", null)), "not read yet");
        is(1, Folders.from(Arrays.asList(null, a), s("org.a", "movie", "top", null)), "that doesn't stop the others");
        is(1, Folders.from(Arrays.asList(b, a), s("org.a", "movie", "hidden", null)), "nobody offers it: never another one");

        Addons.here.clear(); Addons.here.put(new Addons.Addon("A"), a); Addons.here.put(new Addons.Addon("B"), b);
        Addons.HomeList h = list(s("org.a", "movie", "top", null));
        is("fpA|movie|top Popular \\u00b7 Films A null", h.key + " " + h.name + " " + h.addonName + " " + h.genre, "as a list of the Watchlist shelf");
        h = list(s("org.a", "series", "top", "Crime"));
        is("fpA|series|top|Crime Popular \\u00b7 Series \\u00b7 Crime Crime", h.key + " " + h.name + " " + h.genre, "a genre has its own key, and says so");
        h = list(s("org.b", "movie", "new", null)); is("New movies", h.name, "it says films already");
        h = list(s("org.b", "series", "hidden", null));
        is("Series fpB|series|hidden false", h.name + " " + h.key + " " + h.catalog.skip, "one that isn't offered: asked by name, one page, and its kind for a name");
        is("Films \\u00b7 Drama", list(s("org.b", "movie", "hidden", "Drama")).name, "with its genre");
        // the kind isn't said twice, whatever language the add-on speaks (1.9.3)
        for (String n : new String[] {"New movies", "Nuevas Peliculas", "Netflix Pelis", "Pel\\u00edculas", "Films d'action", "FILMY", "Filme"}) is(n, named("movie", n), "it says films itself");
        for (String n : new String[] {"Nuevas Series", "S\\u00e9ries", "Serien", "Serie TV", "Seriale", "TV shows"}) is(n, named("series", n), "it says series itself");
        is("Popular \\u00b7 Films", named("movie", "Popular"), "one that doesn't"); is("Serial killers \\u00b7 Films", named("movie", "Serial killers"), "nearly isn't"); is("Series", named("series", ""), "no name at all: the kind");
        is(null, list(s("org.gone", "movie", "hidden", null)), "not here");
        yes(!h.key.contains("secret") && !h.key.contains("http"), "the key never holds the add-on's link");
    }

    static Folders.Folder folderOf(Folders.Source... l) { Folders.Folder f = new Folders.Folder(); f.key = "0/0"; f.title = "Folder"; f.lists.addAll(Arrays.asList(l)); return f; }
    /** The work waiting off the main thread, in any order; the first task asks for the others. */
    static void run(Random r) { while (!ServiceActivity.ASK.waiting.isEmpty()) ServiceActivity.ASK.waiting.remove(r == null ? 0 : r.nextInt(ServiceActivity.ASK.waiting.size())).run(); }

    static void page() throws Exception {
        for (int seed = 0; seed < 200; seed++) {
            ServiceActivity p = new ServiceActivity(folderOf(s("org.a", "movie", "top", null), s("org.a", "movie", "empty", null), s("org.a", "series", "top", "Crime"), s("org.b", "movie", "few", null), s("org.b", "movie", "boom", null), s("org.b", "movie", "new", null)));
            is(0, p.rows.size(), "nothing yet, and nothing asked on the main thread");
            Random r = new Random(seed);
            ServiceActivity.ASK.waiting.remove(0).run();
            while (!ServiceActivity.ASK.waiting.isEmpty()) {
                List<String> before = new ArrayList<>(p.rows);
                ServiceActivity.ASK.waiting.remove(r.nextInt(ServiceActivity.ASK.waiting.size())).run();
                is(before, p.rows.subList(0, before.size()), "a row never comes in above one that's there");
                if (seed % 2 == 0 && p.shown < 0 && !p.posters.isEmpty()) p.shown = 0;
            }
            is("[Popular \\u00b7 Films, Popular \\u00b7 Series \\u00b7 Crime, Films, New movies]", p.rows, "the folder's order, whatever came first; an empty one and an odd one leave no gap");
            is("[fpA|movie|top, fpA|series|top|Crime, null, fpB|movie|new]", p.ids, "See all where there's more");
            is(View.GONE, p.status.vis, "no line in the middle any more");
            yes(View.focused == p.firsts.get(0) && View.asked == 1, "the first title, once: you may have moved on since");
            is(null, p.gridEnd, "nothing missing, nothing said"); is(0, p.pictures, "the pictures around the highlight");
            is(93, p.items.size(), "all titles");
        }
        // a list that takes long: the others wait for it, but not for good
        for (int seed = 0; seed < 100; seed++) {
            ServiceActivity p = new ServiceActivity(folderOf(s("org.b", "movie", "new", null), s("org.a", "movie", "top", null), s("org.x", "movie", "zz", null), s("org.a", "series", "top", null)));
            ServiceActivity.ASK.waiting.remove(0).run();
            Runnable slow = ServiceActivity.ASK.waiting.remove(0);
            boolean early = seed % 2 == 0; // the wait is over before the others are in, or after
            if (early) { U.MAIN.later.remove(0).run(); is(0, p.rows.size(), "nothing in yet, nothing to show"); }
            run(new Random(seed));
            if (!early) { is(0, p.rows.size(), "they wait for the one before them"); U.MAIN.later.remove(0).run(); run(null); is("[Popular \u00b7 Films, Popular \u00b7 Series]", p.rows, "then they're shown, in their order"); }
            is(2, p.rows.size(), "both"); is(null, p.gridEnd, "still one on its way: nothing said yet"); is("0 1", p.posters.get(0).row + " " + p.posters.get(59).row, "their rows by number");
            p.shown = 0; p.folderFocus(1, 0); is(1, p.pictures, "the pictures around the row you're on"); p.pictures = -1; slow.run();
            is(1, p.pictures, "and still, whichever title the top of the screen shows");
            is("New movies", p.rows.get(2), "the slow one comes in below"); is(3, p.rows.size(), "each once"); yes(View.asked == 1 && View.focused == p.firsts.get(0), "and you stay where you are");
            is("needs org.x at Settings > phone", p.gridEnd.text, "all in: what's missing");
            LinearLayout.LayoutParams line = (LinearLayout.LayoutParams) p.gridEnd.at;
            yes(line.leftMargin > 0 && line.rightMargin == line.leftMargin && p.gridEnd.max > 0 && p.gridEnd.max < 960, "as far from the right edge as from the left, and in two lines rather than one long one");
        }
        // the posters: what's on screen and a little further, never all thirty of a row (a slow picture server)
        ServiceActivity w = new ServiceActivity(folderOf(s("org.a", "movie", "top", null), s("org.a", "series", "top", null), s("org.a", "movie", "top", "Drama"), s("org.a", "series", "top", "Crime"), s("org.a", "movie", "top", "Crime"), s("org.a", "series", "top", "Drama")));
        Img.way.clear(); run(null); is(6, w.rows.size(), "six lists"); is(180, w.posters.size(), "of thirty");
        is("0:0-10 1:0-10 2:0-10", w.on(), "at the start: three rows, a screen's width of each"); is(33, Img.way.size(), "asked for once each");
        Img.in(5, new Bitmap());
        for (int r = 1; r < 6; r++) { w.folderFocus(r, 0); yes(Img.way.size() <= 44, "hurrying down: only what's around you is still waited for"); }
        is("4:0-10 5:0-10", w.on(), "at the bottom: the rows passed on the way are let go"); is(22, Img.way.size(), "and don't keep these waiting");
        w.folderFocus(4, 0); w.folderFocus(3, 0); Img.in(999, new Bitmap()); w.folderFocus(4, 0); w.folderFocus(5, 0);
        is("3:0-10 4:0-10 5:0-10", w.on(), "a row that's in stays while you're close"); is(0, Img.way.size(), "nothing twice");
        for (int col = 1; col <= 30; col++) w.folderFocus(5, col); // the thirty-first is See all
        is("3:0-10 4:0-10 5:0-29", w.on().replace("5:0-10 5:20-29", "5:0-29"), "along the row to its end");
        yes(w.on().endsWith("5:0-10 5:20-29"), "the ones you hurried past are let go too: " + w.on());
        w.folderFocus(5, 29); Img.in(999, null); w.folderFocus(5, 30); w.folderFocus(5, 29); is(0, Img.way.size(), "a picture that isn't there isn't asked for at every step");
        w.folderFocus(4, 5); w.folderFocus(3, 5); w.folderFocus(2, 5); w.folderFocus(1, 5); Img.way.clear(); w.folderFocus(3, 5);
        yes(w.on().contains("5:19-29"), "back near a row you left at its end: the end is what's on screen there: " + w.on());
        for (Object o : w.posters) { ServiceActivity.Poster p = (ServiceActivity.Poster) o; yes(p.on || p.iv.pic == null && (p.name.vis == View.VISIBLE) != p.iv.cover, "let go: no picture, its name again; or the cover, which says it already"); }

        ServiceActivity left = new ServiceActivity(folderOf(s("org.b", "movie", "new", null), s("org.a", "movie", "top", null)));
        ServiceActivity.ASK.waiting.remove(0).run(); ServiceActivity.ASK.waiting.remove(1).run(); left.gone = true; U.MAIN.later.remove(0).run();
        is(0, left.rows.size(), "closed while a list waits for the one before it: it isn't drawn when the wait is over"); run(null);
        ServiceActivity shut = new ServiceActivity(folderOf(s("org.a", "movie", "top", null))); shut.gone = true; U.MAIN.later.remove(0).run(); run(null); is(0, shut.rows.size(), "closed before the wait is over");

        ServiceActivity p = new ServiceActivity(folderOf(s("org.a", "movie", "top", null), s("org.x", "movie", "zz", null), s("org.x", "movie", "yy", null), s("org.a", "series", "top", null)));
        run(null);
        is("needs org.x at Settings > phone", p.gridEnd.text, "an add-on that isn't here: said once, under the rows that are"); is(2, p.rows.size(), "which show");
        p = new ServiceActivity(folderOf(s("org.x", "movie", "zz", null)));
        run(null);
        is("needs org.x at Settings > phone " + View.VISIBLE, p.status.text + " " + p.status.vis, "nothing else on it: in the middle"); is(null, p.gridEnd, "and only there");
        p = new ServiceActivity(folderOf(s(String.join("", Collections.nCopies(20, "long")), "movie", "zz", null)));
        run(null); is(40, p.status.text.replace(" at Settings > phone", "").replace("needs ", "").length(), "a long name is cut");
        p = new ServiceActivity(folderOf(s("org.b", "movie", "empty", null), s("org.b", "movie", "boom", null)));
        run(null); is("Folder didn't load", p.status.text, "nothing came: it says so, never Loading for good");
        p = new ServiceActivity(folderOf(s("org.b", "movie", "dead", null))); run(null); is("Folder didn't load", p.status.text, "no answer: that's not an empty list");
        p = new ServiceActivity(folderOf(s("org.b", "movie", "empty", null), s("org.b", "series", "empty", null))); run(null);
        is("nothing in Folder", p.status.text, "answered, without titles: not the internet's fault"); yes(p.status.max > 0, "in lines of a readable length");
        p = new ServiceActivity(folderOf(s("org.x", "movie", "zz", null), s("org.y", "movie", "zz", null), s("org.x", "movie", "yy", null))); run(null);
        is("needs all of org.x, org.y at Settings > phone", p.status.text, "two add-ons that aren't here: both, each once");
        p = new ServiceActivity(folderOf(s("org.a", "movie", "top", null))); p.gone = true; run(null); is(0, p.rows.size(), "closed meanwhile: nothing happens");
        p = new ServiceActivity(folderOf(s("org.a", "movie", "top", null), s("org.a", "series", "top", null), s("org.b", "movie", "new", null)));
        ServiceActivity.ASK.waiting.remove(0).run(); ServiceActivity.ASK.waiting.remove(0).run(); Addons.asked = 0; p.gone = true; run(null);
        is(0, Addons.asked, "closed halfway: the lists still waiting aren't asked for any more");
        yes(U.IO.waiting.isEmpty(), "and none of it in the lanes the rest of Vesper uses");

        // right after a restore no add-on has been read yet
        Addons.Addon late = new Addons.Addon("L"); Addons.here.put(late, null); Addons.later.put(late, new Stremio.Manifest("org.l", cat("movie", "l", "Late movies"))); Addons.stale = 0;
        p = new ServiceActivity(folderOf(s("org.l", "movie", "l", null))); run(null);
        is("[Late movies] 1", p.rows + " " + Addons.stale, "it's read first");
        // one that has nothing to do with the folder isn't waited for, or even asked
        Addons.here.put(late, null); Addons.later.put(late, new Stremio.Manifest("org.l", cat("movie", "l", "Late movies"))); Addons.stale = 0;
        p = new ServiceActivity(folderOf(s("org.a", "movie", "top", null))); run(null);
        is("[Popular \\u00b7 Films] 0", p.rows + " " + Addons.stale, "a folder whose own add-ons are here");
        // some here, some still to be read, one that isn't here: each comes as soon as it can
        for (int seed = 0; seed < 60; seed++) {
            Addons.Addon more = new Addons.Addon("M"); Addons.here.put(late, null); Addons.here.put(more, null); Addons.stale = 0;
            Addons.later.put(late, new Stremio.Manifest("org.l", cat("movie", "l", "Late movies"))); Addons.later.put(more, new Stremio.Manifest("org.m", cat("movie", "m", "More movies")));
            p = new ServiceActivity(folderOf(s("org.a", "movie", "top", null), s("org.l", "movie", "l", null), s("org.x", "movie", "zz", null), s("org.m", "movie", "m", null)));
            ServiceActivity.ASK.waiting.remove(0).run();
            is(3, ServiceActivity.ASK.waiting.size(), "the list that can be asked, then the two add-ons to read"); is(0, Addons.stale, "each in a lane of its own");
            ServiceActivity.ASK.waiting.remove(0).run(); is("[Popular \\u00b7 Films]", p.rows, "it's there while the others are still being read");
            ServiceActivity.ASK.waiting.remove(seed % 2).run();
            is(seed % 2 == 0 ? 2 : 1, ServiceActivity.ASK.waiting.size(), "the first one read: its list at once, not when the second is in too; the second one read first: that waits, the first may be the same add-on"); is(null, p.gridEnd, "nothing said yet");
            run(new Random(seed));
            is("[Popular \\u00b7 Films, Late movies, More movies]", p.rows, "all of them, in their order"); is("needs org.x at Settings > phone", p.gridEnd.text, "only now: what isn't here");
            is(2, Addons.stale, "each read once"); Addons.here.remove(more);
        }
        Addons.here.put(late, null); Addons.stale = 0; p = new ServiceActivity(folderOf(s("org.l", "movie", "l", null))); ServiceActivity.ASK.waiting.remove(0).run(); p.gone = true; run(null);
        is(0, Addons.stale, "closed meanwhile: not even read");
        Addons.here.put(late, null); Addons.later.put(late, new Stremio.Manifest("org.l")); Addons.down = true;
        p = new ServiceActivity(folderOf(s("org.l", "movie", "l", null))); run(null);
        is("Folder didn't load", p.status.text, "no internet: not that it's missing, as nobody knows"); Addons.down = false; Addons.here.remove(late);

        // two set-ups of the same add-on, the second one has the list; another add-on has one of the same name
        for (int seed = 0; seed < 40; seed++) {
            Addons.Addon one = new Addons.Addon("T1"), two = new Addons.Addon("T2"), other = new Addons.Addon("O"); boolean oneHere = seed % 4 < 2;
            Stremio.Manifest without = new Stremio.Manifest("org.t", cat("movie", "else", "Something else")), with = new Stremio.Manifest("org.t", cat("movie", "mine", "The right one"));
            Addons.here.put(other, new Stremio.Manifest("org.o", cat("movie", "mine", "Of the same name"))); Addons.here.put(one, oneHere ? without : null); Addons.here.put(two, null);
            if (!oneHere) Addons.later.put(one, without); Addons.later.put(two, with);
            p = new ServiceActivity(folderOf(s("org.t", "movie", "mine", null), s("org.t", "movie", "else", null), s("org.a", "movie", "top", null))); Addons.asked = 0;
            if (oneHere) { ServiceActivity.ASK.waiting.remove(0).run(); is(seed == 0 ? 4 : 3, ServiceActivity.ASK.waiting.size(), "two lists that are sure, one add-on to read, and the first time the other set-up once more (1.9.3)"); }
            run(new Random(seed));
            is("[The right one \\u00b7 Films, Something else \\u00b7 Films, Popular \\u00b7 Films]", p.rows, "the one the file means, whichever add-on is read first"); is(3, Addons.asked, "each asked once");
            // and when that one never answers: the next best, as before
            Addons.here.put(two, null); p = new ServiceActivity(folderOf(s("org.t", "movie", "mine", null))); run(new Random(seed));
            is("[Of the same name \\u00b7 Films]", p.rows, "it can't be read: then the other one after all");
            Addons.here.remove(one); Addons.here.remove(two); Addons.here.remove(other); Addons.later.clear();
        }

        // two set-ups of the same add-on that both have the list: always the first one's, also when only the second has been read (Codex's eighth review)
        for (int seed = 0; seed < 60; seed++) {
            Addons.Addon one = new Addons.Addon("T1"), two = new Addons.Addon("T2"), dead = new Addons.Addon("D"); boolean gone = seed % 3 == 0;
            Stremio.Manifest first = new Stremio.Manifest("org.t", cat("movie", "mine", "First")), second = new Stremio.Manifest("org.t", cat("movie", "mine", "Second"));
            if (gone) Addons.here.put(dead, null); Addons.here.put(one, null); Addons.here.put(two, second); Addons.later.put(one, first); Addons.asked = 0;
            p = new ServiceActivity(folderOf(s("org.t", "movie", "mine", null), s("org.a", "movie", "top", null)));
            ServiceActivity.ASK.waiting.remove(0).run(); is(1 + (gone ? 2 : 1), ServiceActivity.ASK.waiting.size(), "one before them is still to be read: only the list that can't be its own is asked for");
            run(new Random(seed));
            is("[First \\u00b7 Films, Popular \\u00b7 Films]", p.rows, "the first one's, whatever comes first"); is(2, Addons.asked, "each asked once");
            // the first one is slow: after a few seconds the other rows show, but this list waits until the first has answered or given up (Codex's ninth review)
            for (int gaveUp = 0; gaveUp < 2; gaveUp++) {
                Addons.here.put(one, null); Addons.later.clear(); if (gaveUp == 0) Addons.later.put(one, first); Addons.asked = 0;
                Folders.save(C, file(shelf("c", "T", folder("f", "F", src("org.t", "movie", "mine"), src("org.a", "movie", "top"), src("org.u", "movie", "none")))));
                p = new ServiceActivity(Folders.folder(C, "0/0")); if (!gone) Addons.here.put(dead, null);
                ServiceActivity.ASK.waiting.remove(0).run(); List<Runnable> reading = new ArrayList<>(ServiceActivity.ASK.waiting.subList(1, ServiceActivity.ASK.waiting.size())); ServiceActivity.ASK.waiting.subList(1, ServiceActivity.ASK.waiting.size()).clear();
                run(null); is(0, p.rows.size(), "still reading"); U.MAIN.later.remove(0).run(); run(new Random(seed));
                is("[Popular \\u00b7 Films]", p.rows, "the wait is over for the others only"); is(1, Addons.asked, "the second one isn't asked in its place"); is(2, p.folderLeft, "this one and what isn't here may still come");
                if (seed % 2 == 1) Collections.reverse(reading);
                for (Runnable r : reading) { r.run(); run(new Random(seed)); }
                String mine = gaveUp == 0 ? "First" : "Second";
                is("[Popular \\u00b7 Films, " + mine + " \\u00b7 Films]", p.rows, "the first one's when it answers, the second one's when it can't be read; below what's there"); is(2, Addons.asked, "asked once"); is(0, p.folderLeft, "all settled");
                yes(Folders.list(C, "0/0", gaveUp == 0 ? "fpT1|movie|mine" : "fpT2|movie|mine") != null, "See all finds that row's own list back");
                if (!gone) Addons.here.remove(dead);
            }
            Addons.here.remove(dead); Addons.here.remove(one); Addons.here.remove(two); Addons.later.clear();
        }

        // a list without titles: did the add-on say so, or is it an old copy and no internet?
        Context.cache = Files.createTempDirectory("shelf").toFile();
        Addons.HomeList l = new Addons.HomeList(); l.key = "fpA|movie|none"; l.base = "b"; l.catalog = new Stremio.Catalog("movie", "none", "None");
        Stremio.net = null; is(0, Saved.shelfItems(C, l, true).size(), "never reached"); yes(!l.answered, "nothing saved, no answer: it didn't load");
        Stremio.net = "[]"; is(0, Saved.shelfItems(C, l, true).size(), "it answers with nothing"); yes(l.answered, "then it's empty");
        int calls = Stremio.calls; Stremio.net = null; Saved.shelfItems(C, l, true); is(calls, Stremio.calls, "that answer is still new: not asked again"); yes(l.answered, "and it still counts");
        File kept = Context.cache.listFiles()[0]; yes(kept.setLastModified(System.currentTimeMillis() - 31 * 60_000L), "half an hour goes by");
        Saved.shelfItems(C, l, true); is(calls + 1, Stremio.calls, "asked again, no internet"); yes(!l.answered, "an old empty copy is no answer: it didn't load");
        Stremio.net = "[]"; Saved.shelfItems(C, l, true); yes(l.answered, "back again, still nothing: empty");
        // an answer that can't be saved, for lack of room say, is an answer (Codex's eighth review)
        File full = kept.getParentFile(); byte[] old = q("{'first':1,'metas':[{'id':'old'}]}").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        for (int n = 0; n < 2; n++) {
            boolean copy = n == 1; yes(kept.delete(), "gone"); if (copy) { Files.write(kept.toPath(), old); yes(kept.setLastModified(System.currentTimeMillis() - 31 * 60_000L), "an old copy with a title"); }
            yes(full.setWritable(false), "no room"); boolean stuck = !full.canWrite(); yes(stuck, "really");
            Stremio.net = "[]"; l.answered = false; is(0, Saved.shelfItems(C, l, true).size(), "it says there's nothing"); yes(l.answered, "so it's empty, saved or not");
            Stremio.net = q("[{'id':'new'}]"); is("new", Saved.shelfItems(C, l, true).get(0).t, "its titles show, saved or not"); yes(l.answered, "an answer");
            Stremio.net = null; is(copy ? 1 : 0, Saved.shelfItems(C, l, true).size(), "no internet: the old copy, if any"); yes(!l.answered, "and that's no answer");
            yes(full.setWritable(true), "room again"); if (!copy) yes(kept.createNewFile(), "for the next");
        }
        // what comes after a first page that's here whole (1.10.1): See all only when there's more
        java.util.function.Function<String, Boolean> sees = answer -> { Stremio.net = answer; Stremio.skips.clear(); kept.delete(); l.after = 7; Saved.shelfItems(C, l, true); return HomeActivity.seeAllOn(l); };
        java.util.function.BiFunction<Integer, Integer, String> page = (from, n) -> { StringBuilder b = new StringBuilder("["); for (int i = from; i < from + n; i++) b.append(i > from ? "," : "").append("{'id':'x").append(i).append("'}"); return q(b.append("]").toString()); };
        Stremio.next = "[]"; is(false, sees.apply(page.apply(0, 3)), "three films and nothing after them: no See all"); is("[3]", Stremio.skips, "asked once, as See all would");
        HomeActivity.seeAllOn(l); l.after = 7; is(3, Saved.shelfItems(C, l, false).size(), "from the copy"); is(false, HomeActivity.seeAllOn(l), "which remembers it"); is("[3]", Stremio.skips, "without asking again"); l.after = 7; Saved.shelfItems(C, l, true); is(false, HomeActivity.seeAllOn(l), "nor while it's fresh"); is("[3]", Stremio.skips, "really");
        Stremio.next = page.apply(3, 2); is(true, sees.apply(page.apply(0, 3)), "a short page, and more after it: See all"); is(SeeAll.MORE, l.after, "known");
        Stremio.next = page.apply(0, 3); is(false, sees.apply(page.apply(0, 3)), "it sends the same three again: nothing more");
        Stremio.next = page.apply(2, 2); is(true, sees.apply(page.apply(0, 3)), "one of them is new");
        Stremio.next = ""; is(true, sees.apply(page.apply(0, 3)), "an answer without a list, like an error: as before"); is(SeeAll.UNKNOWN, l.after, "nothing known from that");
        Stremio.next = null; is(true, sees.apply(page.apply(0, 3)), "no answer: as before"); is(SeeAll.UNKNOWN, l.after, "not known"); is(3, Saved.shelfItems(C, l, false).size(), "and the titles are kept all the same");
        Stremio.next = "[]"; Stremio.slow = 60_000; long before = System.nanoTime(); is(true, sees.apply(page.apply(0, 3)), "too slow: as before"); long took = (System.nanoTime() - before) / 1_000_000; yes(took >= 1_900 && took < 10_000, "after two seconds: " + took); yes(l.answered, "the list itself did answer"); Stremio.slow = 0;
        is(true, sees.apply(page.apply(0, 20)), "TMDB's twenty"); is("[]", Stremio.skips, "aren't asked"); is(true, sees.apply(page.apply(0, 31)), "more than the shelf keeps"); is("[]", Stremio.skips, "nor these"); is(false, sees.apply(page.apply(0, 23)), "a series of 23 films"); is("[23]", Stremio.skips, "is"); is(false, sees.apply(page.apply(0, 30)), "and one of thirty");
        l.catalog.skip = false; is(false, sees.apply(page.apply(0, 3)), "an add-on without pages"); is("[]", Stremio.skips, "isn't asked for one"); l.catalog.skip = true;
        Files.write(kept.toPath(), page.apply(0, 3).getBytes()); l.after = 0; Saved.shelfItems(C, l, false); is(true, HomeActivity.seeAllOn(l), "a copy from before: as before");
        yes(kept.delete() && Context.cache.delete(), "tidied up");

        // See all of a row: found again by its key
        Folders.save(C, file(shelf("c", "T", folder("f", "F", src("org.a", "movie", "top"), q("{'addonId':'org.a','type':'movie','catalogId':'top','genre':'Drama'}")))));
        Addons.HomeList h = Folders.list(C, "0/0", "fpA|movie|top|Drama");
        is("Drama", h.genre, "the one with the genre"); is(null, Folders.list(C, "0/0", "fpA|movie|top").genre, "and the one without");
        is(null, Folders.list(C, "0/0", "fpA|movie|gone"), "gone"); is(null, Folders.list(C, "4/4", "fpA|movie|top"), "or the whole folder");
        p = new ServiceActivity(Folders.folder(C, "0/0")); run(null);
        Intent i = p.opens(new Streaming.Row(h.name, p.items, h.key, null));
        is("{folder=0/0, list=fpA|movie|top|Drama, list_name=Popular \\u00b7 Films \\u00b7 Drama, list_from=F}", i.extras, "what its card hands over: no link of an add-on");
    }
}
"""

settings = (src / "SettingsActivity.java").read_text(encoding="utf-8")
start = settings.index("        action(SettingsIndex.COLLECTIONS.title(),")
rows = settings[start:settings.index("\n        });\n", start) + 12]
picks = "\n".join(block(settings, s) for s in ("private boolean servicesShelf() {", "private void collectionsByPhone() {", "private void pickCollections(", "private void pickClassicCollection() {"))
picks, rows = (x.replace("Folders.load(this)", "Folders.load(C)").replace("(this, all", "(C, all").replace("prefs.", "U.prefs.") for x in (picks, rows))
probe = PROBE.replace("//ROW", rows).replace("//SETTINGS", picks).replace("//LISTS", lists).replace("//LETTERS", letters).replace("//SAVED", saved).replace("//SEES", sees).replace("//PAGE", page).replace("//OPENS", opens.strip())

work = Path(tempfile.mkdtemp())
try:
    (work / "org/json").mkdir(parents=True)
    files = []
    for name, text in JSON.items():
        f = work / "org/json" / (name + ".java")
        f.write_text("package org.json;\n" + text, encoding="utf-8")
        files.append(str(f))
    for name, text in STUBS.items():
        f = work / (name + ".java")
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_text(text, encoding="utf-8")
        files.append(str(f))
    (work / "Probe.java").write_text(probe, encoding="utf-8")
    shutil.copy(src / "SeeAll.java", work / "SeeAll.java")
    shutil.copy(src / "Folders.java", work / "Folders.java")
    java = os.environ.get("JAVA_HOME")
    if not java and Path("/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home").is_dir():
        java = "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
    tool = (lambda n: str(Path(java) / "bin" / n)) if java else (lambda n: n)
    built = subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", str(work), str(work / "Probe.java"), str(work / "Folders.java"), str(work / "SeeAll.java")] + files,
                           capture_output=True, text=True)
    if built.returncode:
        print(built.stdout + built.stderr)
        sys.exit("FAILED: the probe doesn't compile with the app's own code")
    ran = subprocess.run([tool("java"), "-Dfile.encoding=UTF-8", "-cp", str(work), "com.vesper.home.Probe"], capture_output=True, text=True)
    print((ran.stdout + ran.stderr).strip())
    sys.exit(ran.returncode)
finally:
    shutil.rmtree(work, ignore_errors=True)
