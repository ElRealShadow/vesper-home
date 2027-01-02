"""The wall of posters behind a folder of your collections (Collage, whole as it is in the app, and Home's own part of it), with
pretend add-ons, a pretend internet and a real folder on disk: what's asked for, what's made, what's shown (1.10.1).
How it looks is for a TV; here the drawing only counts its posters."""
from pathlib import Path
import os
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"
home = (src / "HomeActivity.java").read_text(encoding="utf-8")


def part(text, start, last):
    """Everything from one line up to the end of the method that begins with {last}."""
    assert text.count(start) == 1 and text.count(last) == 1, "not exactly once: " + start
    return text[text.index(start):text.index("\n    }\n", text.index(last)) + 7]


G = "android.graphics."
ANDROID = {
    "android.content.Context": "public class Context { public static final int MODE_PRIVATE = 0; public static java.io.File dir; static final java.util.Map<String, SharedPreferences> p = new java.util.HashMap<>(); public java.io.File getFilesDir() { return dir; } public SharedPreferences getSharedPreferences(String n, int m) { return p.computeIfAbsent(n, k -> new SharedPreferences()); } public Context getApplicationContext() { return this; } }",
    "android.content.SharedPreferences": "public class SharedPreferences { public final java.util.Map<String, String> m = new java.util.concurrent.ConcurrentHashMap<>(); public String getString(String k, String d) { return m.getOrDefault(k, d); } public SharedPreferences edit() { return this; } public SharedPreferences putString(String k, String v) { m.put(k, v); return this; } public SharedPreferences clear() { m.clear(); return this; } public void apply() {} }",
    "android.os.SystemClock": "public class SystemClock { public static long elapsedRealtime() { return Later.IT.now; } }",
    "android.os.Process": "public class Process { public static final int THREAD_PRIORITY_BACKGROUND = 10; public static void setThreadPriority(int p) {} }",
    "android.os.Later": "import java.util.*; public class Later { public static final Later IT = new Later(); public volatile long now = 1000; static class Job { long at; Runnable r; } final List<Job> jobs = new ArrayList<>(); public void post(Runnable r) { postDelayed(r, 0); } public synchronized void postDelayed(Runnable r, long ms) { Job j = new Job(); j.at = now + ms; j.r = r; jobs.add(j); }"
        " synchronized Job next(long end) { Job n = null; for (Job j : jobs) if (j.at <= end && (n == null || j.at < n.at)) n = j; jobs.remove(n); return n; } public void go(long ms) { long end = now + ms; for (Job n; (n = next(end)) != null; ) { now = Math.max(now, n.at); n.r.run(); } now = end; } }",
    "android.util.Log": "public class Log { public static String last; public static int w(String t, String m) { last = m; return 0; } }",
    G + "Bitmap": "public class Bitmap { public enum Config { ARGB_8888 } public enum CompressFormat { JPEG } public final String of; final int w, h; public static int alive; boolean gone; public Bitmap(String of, int w, int h) { this.of = of; this.w = w; this.h = h; alive++; } public int getWidth() { if (gone) throw new AssertionError(of + \" was let go of\"); return w; } public int getHeight() { return h; } public void recycle() { if (gone) throw new AssertionError(of + \" twice\"); gone = true; alive--; } public void eraseColor(int c) {}"
        " public static Bitmap createBitmap(int w, int h, Config c) { return new Bitmap(\"wall\", w, h); } public static Bitmap createScaledBitmap(Bitmap b, int w, int h, boolean f) { b.getWidth(); return b.w == w && b.h == h ? b : new Bitmap(b.of, w, h); } public boolean compress(CompressFormat f, int q, java.io.OutputStream o) throws RuntimeException { try { o.write((\"wall \" + w + \" \" + Canvas.hung + \" \" + Canvas.on).getBytes()); } catch (java.io.IOException e) { return false; } return true; }"
        " public void getPixels(int[] p, int o, int s, int x, int y, int w, int h) { for (int i = 0; i < p.length; i++) p[i] = of.contains(\"photo\") && i % 7 == 0 ? -1 : 0xFF202020; } }",
    G + "BitmapFactory": "public class BitmapFactory { public static class Options { public boolean inJustDecodeBounds; public int outWidth, outHeight, inSampleSize; } public static int reading; public static Bitmap decodeFile(String f, Options op) { String s; try { s = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(f))); } catch (java.io.IOException e) { return null; } boolean wide = s.contains(\"wide\"), bad = s.contains(\"broken\"); op.outWidth = bad ? -1 : wide ? 450 : 300; op.outHeight = bad ? -1 : wide ? 300 : 450; return op.inJustDecodeBounds || bad ? null : new Bitmap(s, 300, 450); } }",
    G + "Shader": "public class Shader { public enum TileMode { CLAMP } public void setLocalMatrix(Matrix m) {} }",
    G + "BitmapShader": "public class BitmapShader extends Shader { public final Bitmap b; public BitmapShader(Bitmap b, TileMode x, TileMode y) { this.b = b; } }",
    G + "ComposeShader": "public class ComposeShader extends Shader { public ComposeShader(Shader a, Shader b, PorterDuff.Mode m) {} }",
    G + "LinearGradient": "public class LinearGradient extends Shader { public LinearGradient(float a, float b, float c, float d, int[] e, float[] f, TileMode t) { if (e.length != f.length) throw new AssertionError(); } }",
    G + "PorterDuff": "public class PorterDuff { public enum Mode { DST_IN } }",
    G + "Matrix": "public class Matrix { public void setValues(float[] v) { if (v.length != 9) throw new AssertionError(); } public void setScale(float x, float y) {} public void postTranslate(float x, float y) {} }",
    G + "ColorMatrix": "public class ColorMatrix { public void setScale(float a, float b, float c, float d) {} public void setSaturation(float f) {} public void postConcat(ColorMatrix m) {} }",
    G + "ColorMatrixColorFilter": "public class ColorMatrixColorFilter { public ColorMatrixColorFilter(ColorMatrix m) {} }",
    G + "RectF": "public class RectF { public void set(float a, float b, float c, float d) {} }",
    G + "Paint": "public class Paint { public static final int FILTER_BITMAP_FLAG = 1, ANTI_ALIAS_FLAG = 2, DITHER_FLAG = 4; Shader s; public Paint() {} public Paint(int f) {} public void setShader(Shader s) { this.s = s; } public void setColor(int c) {} public void setColorFilter(ColorMatrixColorFilter f) {} }",
    G + "Canvas": "public class Canvas { public static int hung; public static String on; public Canvas(Bitmap b) { hung = 0; on = \"plain\"; } public void drawColor(int c) {} public void drawPaint(Paint p) { if (hung == 0 && p.s instanceof BitmapShader) on = ((BitmapShader) p.s).b.of; } public void save() {} public void restore() {} public void concat(Matrix m) {} public void scale(float x, float y) {} public void drawRect(float a, float b, float c, float d, Paint p) {} public void drawRoundRect(RectF r, float a, float b, Paint p) { ((BitmapShader) p.s).b.getWidth(); hung++; } }",
}
VESPER = """package com.vesper.home;
import android.content.Context; import android.graphics.Bitmap; import java.util.*;
class U { static final android.os.Later MAIN = android.os.Later.IT; static final java.util.concurrent.Executor ART = Runnable::run; static boolean small; static boolean lowRam(Context c) { return false; } static boolean midRam(Context c) { return small; } }
class V { static int BG = 0xFF15171C; }
class Lanes { static java.util.concurrent.ExecutorService of(int n) { return java.util.concurrent.Executors.newFixedThreadPool(n); } static java.util.concurrent.ExecutorService of(int n, java.util.concurrent.ThreadFactory t) { return java.util.concurrent.Executors.newFixedThreadPool(n, t); } }
class ArtColor { static Integer extract(Bitmap b) { return b.of.contains("grey") ? null : 0xFF7A4A1C; } }
class TextUtils { static boolean isEmpty(String s) { return s == null || s.isEmpty(); } }
class Nuvio { static class Item { String imdbId, posterTall, wide, own; } }
class PlaylistParser { static String fingerprint(String s) { return Integer.toHexString(s.hashCode()) + s.length(); } }
class Img { static String sized(String u, String size) { return u.replace("/w500/", "/" + size + "/"); } static final Map<String, String> net = new HashMap<>(); static final List<String> asked = Collections.synchronizedList(new ArrayList<>()); static Runnable meanwhile;
    static Bitmap loadSync(Context c, String u, int w) { String s = net.get(u); return s == null ? null : new Bitmap(s, 1920, 1080); }
    static java.io.File saved(Context c, String u, long most) { asked.add(u); if (meanwhile != null) meanwhile.run(); String s = net.get(u); if (s == null || s.length() > 40 && most < 10_000_000) return null;
        java.io.File f = new java.io.File(Context.dir, "img" + Integer.toHexString(u.hashCode())); try { java.nio.file.Files.write(f.toPath(), s.getBytes()); } catch (java.io.IOException e) { return null; } return f; } }
class Folders { static class Source { String addon = "a", type = "movie", id, genre; } static class Folder { String key, back; List<Source> lists = new ArrayList<>(); } static final Map<String, Folder> all = new HashMap<>();
    static Folder folder(Context c, String k) { return all.get(k); } static boolean unread; static Addons.HomeList list(Context c, Source s) { if (unread || "gone".equals(s.addon)) return null; Addons.HomeList h = new Addons.HomeList(); h.key = s.id; return h; } }
class Addons { static String wideBackdrop(Nuvio.Item i) { return i.wide; } static String ownWide(Nuvio.Item i) { return i.own; } static class HomeList { String key; boolean answered; } static final Map<String, List<Nuvio.Item>> saved = new HashMap<>(), there = new HashMap<>(); static final List<String> asked = new ArrayList<>(); static Runnable meanwhile;
    static String imdbOf(String id) { return id != null && id.startsWith("tt") ? id : null; } static boolean publicArt(String u) { return u != null && u.startsWith("https://image.tmdb.org/"); } static boolean saved(Context c, HomeList h) { return saved.containsKey(h.key); }
    static List<Nuvio.Item> shelfItems(Context c, HomeList h, boolean network) { if (network) { asked.add(h.key); if (meanwhile != null) meanwhile.run(); h.answered = there.containsKey(h.key); if (h.answered) saved.put(h.key, there.get(h.key)); } return saved.getOrDefault(h.key, new ArrayList<>()); } }
class HomeActivity extends Context { static int WALL_W = 1920; static String tmdbWallSize() { return "w1280"; } final Map<String, String> backdropFallback = new HashMap<>(); static List<String> insteadOf(Map<String, String> m, String a) { return Arrays.asList("another title's"); } static class Failures { boolean retry(String a, long now) { return false; } } final Failures backdropFailures = new Failures();
    static class HeroState { Object key; String art; HeroState(Object k, String a) { key = k; art = a; } } Object heroKey; HeroState lastHero; String lastArt; int heroToken; boolean ambient, wallpapers, artComing, started = true; int slow; final List<String> shown = new ArrayList<>();
    boolean wallpaperMode() { return wallpapers; } void showBackdrop(Object key, String art, int token) { if (token != heroToken) throw new AssertionError("for another title"); lastArt = art; artComing = true; final int asked = token; Runnable up = () -> { if (asked != heroToken || !art.equals(lastArt) || wallWaits(art)) return; artComing = false; shown.add(art); }; if (slow == 0) up.run(); else U.MAIN.postDelayed(up, slow); }
    void to(String key, String art) { heroKey = key; lastHero = new HeroState(key, art); heroToken++; behindFolder++; if (isFolder(key)) folderBackdrop(key, art, heroToken); }
//HOME
}
public class Probe {
    static int checks; static void is(Object want, Object got, String what) { checks++; if (!Objects.equals(String.valueOf(want), String.valueOf(got))) throw new AssertionError(what + ": wanted " + want + ", got " + got); }
    static final HomeActivity h = new HomeActivity(); static java.util.concurrent.ExecutorService one;
    static Nuvio.Item film(String id) { Nuvio.Item i = new Nuvio.Item(); if (id.startsWith("tt")) i.imdbId = id; else i.posterTall = id; i.posterTall = i.posterTall == null ? "https://rating.example/KEY/" + id : i.posterTall; return i; }
    static List<Nuvio.Item> films(String p, int from, int n) { List<Nuvio.Item> l = new ArrayList<>(); for (int i = from; i < from + n; i++) { String id = "tt" + p + i; l.add(film(id)); Img.net.putIfAbsent(poster(id), "poster " + id); } return l; }
    static String poster(String id) { return "https://images.metahub.space/poster/medium/" + id + "/img"; }
    static Folders.Folder folder(String key, String back, String... lists) { Folders.Folder f = new Folders.Folder(); f.key = key; f.back = back; for (String l : lists) { Folders.Source s = new Folders.Source(); s.id = l; f.lists.add(s); } Folders.all.put(key, f); return f; }
    /** Time goes by, and the thread that makes walls gets its turn. */
    static void rest(long ms) throws Exception { for (int i = 0; i < 6; i++) { U.MAIN.go(ms / 6); one.submit(() -> {}).get(); } U.MAIN.go(0); }
    static void stand(String key) throws Exception { h.shown.clear(); Img.asked.clear(); Addons.asked.clear(); Folders.Folder f = Folders.all.get(key); h.to("co:" + key, f == null ? null : f.back); }
    /** What's behind the folder now: its own picture, plain, or how wide the wall is, how many posters hang there and on what. */
    static String behind() throws Exception { String a = h.lastArt; return !Collage.is(a) ? a : new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(a.substring(7)))); }
    static int walls() { java.io.File[] f = new java.io.File(Context.dir, "collage").listFiles(); return f == null ? 0 : f.length; }

    public static void main(String[] a) throws Exception {
        Context.dir = new java.io.File(a[0]); java.lang.reflect.Field f = Collage.class.getDeclaredField("ONE"); f.setAccessible(true); one = (java.util.concurrent.ExecutorService) f.get(null);
        Img.net.put("glow", "glow"); Img.net.put("glow2", "glow two"); Img.net.put("grey", "grey glow"); Img.net.put("photo", "photo");
        Addons.saved.put("A", films("1", 0, 30)); Addons.saved.put("B", films("2", 0, 30));

        // a glow and films enough
        folder("0/0", "glow", "A", "B"); stand("0/0"); is("glow", h.lastArt, "the glow first, as ever"); rest(600); is(0, Img.asked.size(), "nothing yet: you may only be passing"); rest(1200);
        is("wall 1920 36 glow", behind(), "then the wall, on its glow"); is(20, Img.asked.size(), "twenty posters"); is(poster("tt10"), Img.asked.get(0), "the first list's first"); is(poster("tt20"), Img.asked.get(1), "then the other list's"); is(0, Addons.asked.size(), "no add-on asked"); is(2, h.shown.size(), "one change"); is(0xFF7A4A1C, Collage.colour(h.lastArt), "with the glow's colour in its name");
        String first = h.lastArt; is(1, walls(), "kept"); int alive = Bitmap.alive; is(1, alive, "only the glow is still in memory");
        stand("0/0"); U.MAIN.go(0); is(first, h.lastArt, "the second time at once"); rest(3000); is(0, Img.asked.size(), "without asking for anything"); is(1, walls(), "or making it again"); is(alive, Bitmap.alive, "nor reading a poster");
        Map<String, String> net = new HashMap<>(Img.net); Img.net.clear(); stand("0/0"); rest(3000); is(first, h.lastArt, "without internet too"); Img.net.putAll(net);

        // a real picture stays
        folder("0/1", "photo", "A", "B"); stand("0/1"); rest(3000); is("photo", h.lastArt, "somebody's picture"); is(0, Img.asked.size(), "nothing asked"); stand("0/1"); rest(3000); is("[photo]", h.shown, "remembered"); is(1, walls(), "no wall");
        // none at all
        folder("0/2", null, "A"); stand("0/2"); is(Collage.PLAIN, h.lastArt, "no wide picture: plain, never the one before"); rest(3000); is("wall 1920 36 plain", behind(), "and its films on that"); is(null, Collage.colour(h.lastArt), "without a colour of its own");
        folder("0/3", "grey", "A"); stand("0/3"); rest(3000); is("wall 1920 36 grey glow", behind(), "a grey glow"); is(null, Collage.colour(h.lastArt), "has none either");
        // Classic's or another TV's size
        U.small = true; stand("0/0"); rest(3000); is("wall 1280 36 glow", behind(), "a 2 GB TV: smaller"); U.small = false;

        // too few films
        Addons.saved.put("few", films("3", 0, 5)); folder("1/0", "glow", "few"); stand("1/0"); rest(3000); is("glow", behind(), "five films without a picture: the glow"); is(0, Img.asked.size(), "and no poster fetched for nothing");
        // … the wide picture of the first film that has one (1.10.1)
        List<Nuvio.Item> three = films("L", 0, 3); three.get(1).own = "https://image.tmdb.org/t/p/w500/ring.jpg"; three.get(1).wide = ""; three.get(2).wide = "https://site.example/KEY/two.jpg"; Addons.saved.put("three", three);
        folder("5/0", "glow", "three"); stand("5/0"); U.MAIN.go(0); is("https://site.example/KEY/two.jpg", h.lastArt, "an empty link is none"); three.get(1).wide = null; three.get(2).own = "poster";
        stand("5/0"); U.MAIN.go(0); is("https://image.tmdb.org/t/p/w1280/ring.jpg", h.lastArt, "three films: the first one with a wide picture, as large as the screen, at once"); is("[glow, plain:]", h.instead(h.lastArt), "and the glow should that not be there"); is(false, h.askAgain(h.lastArt, h.instead(h.lastArt), 0), "not tried again at once when it wasn't there"); is(true, h.askAgain("glow", h.instead("glow"), 0), "its own is");
        rest(3000); is("[glow, https://image.tmdb.org/t/p/w1280/ring.jpg]", h.shown, "once"); is(0, Img.asked.size(), "no posters"); is("[]", Addons.asked, "and no add-on asked"); is(null, android.util.Log.last, "nothing in the log");
        folder("5/1", null, "three"); stand("5/1"); U.MAIN.go(0); is("https://image.tmdb.org/t/p/w1280/ring.jpg", h.lastArt, "a folder without a wide picture too"); is("[plain:]", h.instead(h.lastArt), "plain when it doesn't come: never the film before"); is("[]", h.instead(Collage.PLAIN), "and plain is always there"); is("{}", h.backdropFallback, "nothing kept with the film's picture: elsewhere it's that film's own");
        Img.net.put("photo2", "photo two"); folder("5/2", "photo2", "three"); stand("5/2"); rest(3000); is("photo2", h.lastArt, "somebody's own picture stays"); stand("5/2"); rest(3000); is("[photo2]", h.shown, "the next time too");
        folder("5/3", "unreachable", "three"); stand("5/3"); rest(3000); is("unreachable", h.lastArt, "its own picture doesn't come: it may be a real one");
        // never opened: once its lists were asked for
        Addons.there.put("new3", three); folder("5/4", "glow", "new3"); stand("5/4"); U.MAIN.go(0); is("glow", h.lastArt, "nothing known yet"); rest(600); is("[]", Addons.asked, "you may only be passing"); rest(1500); is("https://image.tmdb.org/t/p/w1280/ring.jpg", h.lastArt, "then the film"); is("[new3]", Addons.asked, "from its list");
        stand("5/4"); U.MAIN.go(0); is("https://image.tmdb.org/t/p/w1280/ring.jpg", h.lastArt, "the second time at once"); rest(3000); is("[]", Addons.asked, "without asking");
        // one list has a few, the other doesn't answer: the film meanwhile, and asked again after an hour
        folder("5/5", "glow", "three", "off9"); stand("5/5"); U.MAIN.go(0); is("glow", h.lastArt, "the other one may make it a wall"); rest(3000); is("[off9]", Addons.asked, "it's asked"); is(true, h.lastArt.endsWith("ring.jpg"), "no answer: the film");
        stand("5/5"); U.MAIN.go(0); is(true, h.lastArt.endsWith("ring.jpg"), "at once the next time"); rest(3000); is("[]", Addons.asked, "not asked again"); rest(3_700_000); Addons.there.put("off9", films("M", 0, 20)); stand("5/5"); rest(3000); is("[off9]", Addons.asked, "an hour later it is"); is("wall 1920 36 glow", behind(), "and there's the wall");
        // plenty of films, but their posters can't be had
        List<Nuvio.Item> many = films("N", 0, 30); many.get(0).wide = "https://site.example/KEY/many.jpg"; for (int i = 0; i < 30; i++) Img.net.remove(poster("ttN" + i)); Addons.saved.put("many", many); folder("5/6", "glow", "many"); stand("5/6"); U.MAIN.go(0); is("glow", h.lastArt, "a wall may come"); rest(3000); is("https://site.example/KEY/many.jpg", h.lastArt, "it doesn't: the first film");
        int asked = Img.asked.size(); stand("5/6"); U.MAIN.go(0); is("https://site.example/KEY/many.jpg", h.lastArt, "at once the next time"); rest(3000); is(0, Img.asked.size(), "without trying again"); is(19, asked, "it stopped once twelve couldn't be reached");
        // Ambient starts, or another app, while it's on its way
        h.slow = 420; stand("5/0"); U.MAIN.go(100); h.behindFolder++; h.ambient = true; rest(1000); is("[]", h.shown, "never over Ambient"); is("glow", h.lastArt, "Home comes back with the folder's own picture"); h.ambient = false; h.folderAgain(); rest(1000); is(true, h.lastArt.endsWith("ring.jpg"), "and then the film");
        stand("5/0"); U.MAIN.go(100); h.behindFolder++; h.started = false; rest(1000); is("[]", h.shown, "nor behind another app"); h.started = true; h.slow = 0;
        h.to("trend:1", "film"); h.lastArt = "film"; h.started = false; is(false, h.wallWaits("the same without text"), "a film's own picture never waits"); h.started = true;
        Addons.saved.put("twelve", films("4", 0, 12)); folder("1/1", "glow", "twelve", "few"); stand("1/1"); rest(3000); is("wall 1920 36 glow", behind(), "seventeen will do"); is(17, Img.asked.size(), "all of them");
        Addons.saved.put("empty", new ArrayList<>()); folder("1/2", "glow", "empty"); stand("1/2"); rest(3000); is("glow", behind(), "an empty list"); is(0, Addons.asked.size(), "was asked once already");
        List<Nuvio.Item> odd = new ArrayList<>(); for (int i = 0; i < 20; i++) odd.add(film("https://rating.example/KEY/" + i)); Addons.saved.put("odd", odd); folder("1/3", "glow", "odd"); stand("1/3"); rest(3000); is("glow", behind(), "posters from the add-on's own site"); is(0, Img.asked.size(), "aren't asked for: a link can hold your key");
        List<Nuvio.Item> tmdb = new ArrayList<>(); for (int i = 0; i < 14; i++) { String p = "https://image.tmdb.org/t/p/w500/" + i + ".jpg"; tmdb.add(film(p)); Img.net.put(p.replace("w500", "w342"), "poster " + i); } Addons.saved.put("tmdb", tmdb); folder("1/4", "glow", "tmdb"); stand("1/4"); rest(3000); is("wall 1920 36 glow", behind(), "public ones are");

        // never opened: its lists are asked for, three at most, and not again within the hour
        for (int i = 0; i < 5; i++) Addons.there.put("n" + i, films("5" + i, 0, 4)); folder("2/0", "glow", "n0", "n1", "n2", "n3", "n4"); stand("2/0"); rest(3000); is("[n0, n1, n2]", Addons.asked, "three lists"); is("wall 1920 36 glow", behind(), "twelve films came");
        folder("2/1", "glow", "off0", "off1", "off2"); stand("2/1"); rest(3000); is("[off0]", Addons.asked, "one that doesn't answer: no more"); is("glow", behind(), "the glow"); stand("2/1"); rest(3000); is("[]", Addons.asked, "moved off and back: not asked again"); rest(3_500_000); stand("2/1"); rest(3000); is("[]", Addons.asked, "nor within the hour");
        Addons.there.put("off0", films("6", 0, 20)); rest(200_000); stand("2/1"); rest(3000); is("[off0, off1]", Addons.asked, "after it, once more"); is("wall 1920 36 glow", behind(), "and now it's there");
        folder("2/2", "glow", "later"); stand("2/2"); rest(3000); is("glow", behind(), "no answer"); Addons.saved.put("later", films("7", 0, 20)); stand("2/2"); rest(3000); is("wall 1920 36 glow", behind(), "you opened it meanwhile: made at once, not after an hour");
        Folders.Folder away = folder("2/3", "glow", "x"); away.lists.get(0).addon = "gone"; stand("2/3"); rest(3000); is("glow", behind(), "its add-on isn't here"); is("[]", Addons.asked, "nobody to ask");

        // posters that can't be had
        Addons.saved.put("holes", films("8", 0, 30)); for (int i = 0; i < 30; i += 3) Img.net.remove(poster("tt8" + i)); Img.net.put(poster("tt81"), "wide"); Img.net.put(poster("tt82"), "broken"); folder("3/0", "glow", "holes"); stand("3/0"); rest(3000); is("wall 1920 36 glow", behind(), "eighteen left: the wall all the same"); String holes = h.lastArt; stand("3/0"); U.MAIN.go(0); is(holes, h.lastArt, "found again by the same name");
        Addons.saved.put("none", films("9", 0, 30)); for (int i = 0; i < 30; i++) Img.net.remove(poster("tt9" + i)); folder("3/1", "glow", "none"); stand("3/1"); rest(3000); is("glow", behind(), "no internet"); is(19, Img.asked.size(), "it stops once twelve can't be reached any more"); stand("3/1"); rest(3000); is(0, Img.asked.size(), "and waits an hour");

        Addons.saved.put("last", films("a", 0, 30)); for (int i = 0; i < 29; i++) if (i >= 11) Img.net.remove(poster("tta" + i)); folder("3/2", "glow", "last"); stand("3/2"); rest(3000); is("wall 1920 36 glow", behind(), "eleven, and then the very last one: twelve"); is(30, Img.asked.size(), "all asked for");
        Addons.saved.put("huge", films("b", 0, 12)); Img.net.put(poster("ttb4"), "poster of far too many bytes to be one, from somebody's own site"); folder("3/3", "glow", "huge"); stand("3/3"); rest(3000); is("glow", behind(), "too large for a poster: not read, so there are only eleven");
        Addons.saved.put("tidy", films("g", 0, 14)); folder("3/6", "glow", "tidy"); int kept = walls(); Img.meanwhile = () -> new java.io.File(Context.dir, "img" + Integer.toHexString(poster("ttg0").hashCode())).delete(); stand("3/6"); rest(3000); Img.meanwhile = null; is("glow", behind(), "a poster tidied away while the others came"); is(kept, walls(), "no wall with a hole in it is kept"); rest(3_700_000); stand("3/6"); rest(3000); is("wall 1920 36 glow", behind(), "the next time it's whole");
        // what it asked for changes what the folder is: the hour counts from there
        for (int i = 0; i < 5; i++) Addons.there.put("w" + i, films("c" + i, 0, 1)); folder("3/4", "glow", "w0", "w1", "w2", "w3", "w4"); stand("3/4"); rest(3000); is("[w0, w1, w2]", Addons.asked, "three lists, three films"); stand("3/4"); rest(3000); is("[]", Addons.asked, "moved off and back: not the next three");
        // Vesper has only just started: the add-ons weren't read yet
        Addons.there.put("x0", films("d", 0, 20)); folder("3/5", "glow", "x0"); Folders.unread = true; stand("3/5"); rest(3000); is("[]", Addons.asked, "nobody to ask yet"); Folders.unread = false; stand("3/5"); rest(3000); is("wall 1920 36 glow", behind(), "a moment later it's made, not after an hour");

        // you move on
        folder("4/0", "glow2", "A", "B"); folder("4/1", "photo", "A"); stand("4/0"); rest(300); stand("4/1"); rest(3000); is("[photo]", h.shown, "passed: nothing made, nothing shown behind the next"); int before = walls();
        final int[] n = {0}; Img.meanwhile = () -> { if (++n[0] == 5) { h.to("co:4/1", "photo"); } }; stand("4/0"); rest(3000); Img.meanwhile = null; is("photo", h.lastArt, "left halfway: never behind another folder"); is(5, n[0], "the rest isn't fetched"); is(before, walls(), "nor made"); stand("4/0"); rest(3000); is("wall 1920 36 glow two", behind(), "back on it: made after all, without waiting an hour");
        Addons.there.put("m0", films("10", 0, 4)); Addons.there.put("m1", films("11", 0, 20)); folder("4/2", "glow", "m0", "m1"); Addons.meanwhile = () -> h.behindFolder++; stand("4/2"); rest(3000); Addons.meanwhile = null; is("[m0]", Addons.asked, "Home left while a list is asked for: no more"); is("glow", behind(), "and nothing painted"); h.folderAgain(); rest(3000); is("wall 1920 36 glow", behind(), "back on Home: it comes");
        int shown = h.shown.size(); h.folderAgain(); rest(3000); is(shown, h.shown.size(), "and stays as it is, back once more"); h.to("trend:1", "film"); h.lastArt = "film"; h.folderAgain(); is(shown, h.shown.size(), "a film's picture isn't touched"); h.wallpapers = true; h.to("co:4/3", null); h.wallpapers = false;

        // it's ready, but the picture still has to come up: Ambient starts, or another app
        h.slow = 420; stand("4/0"); U.MAIN.go(100); is(true, Collage.is(h.lastArt), "on its way"); h.behindFolder++; h.ambient = true; rest(1000); is("[]", h.shown, "never over Ambient"); is("glow2", h.lastArt, "Home comes back with the folder's own picture"); is(false, h.artComing, "nothing is on its way"); h.ambient = false; h.folderAgain(); rest(1000); is("wall 1920 36 glow two", behind(), "and then its films"); is(1, h.shown.size(), "once");
        stand("4/0"); U.MAIN.go(100); h.behindFolder++; h.started = false; rest(1000); is("[]", h.shown, "nor behind another app"); h.started = true; h.slow = 0; h.folderAgain(); rest(1000); is(1, h.shown.size(), "back: it's there");
        // you opened the folder, and its lists have newer films
        Addons.saved.put("fresh", films("e", 0, 20)); folder("4/4", "glow", "fresh"); stand("4/4"); rest(3000); String films = h.lastArt; is(true, Collage.is(films), "a wall"); h.shown.clear(); Addons.saved.put("fresh", films("f", 0, 20)); h.folderAgain(); rest(3000); is(true, Collage.is(h.lastArt) && !films.equals(h.lastArt), "back on Home: the new films"); is(1, h.shown.size(), "straight from the one wall to the other, no glow between");

        // another Nuvio file, or none
        stand("0/0"); rest(3000); String old = h.lastArt; folder("0/0", "glow", "B", "twelve"); stand("0/0"); rest(3000); is(true, Collage.is(h.lastArt) && !old.equals(h.lastArt), "other films in the same place: another wall"); folder("0/0", "glow2", "A", "B"); stand("0/0"); rest(3000); is(false, old.equals(h.lastArt), "another glow too");
        Folders.all.remove("0/0"); stand("0/0"); rest(3000); is(Collage.PLAIN, h.lastArt, "a folder that's gone");
        for (int i = 0; i < 45; i++) { Addons.saved.put("k" + i, films("k" + i + "x", 0, 12)); folder("9/" + i, "glow", "k" + i); stand("9/" + i); rest(1500); } is(Collage.KEEP, walls(), "forty stay"); stand("9/44"); U.MAIN.go(0); is(true, Collage.is(h.lastArt), "the last ones");
        Collage.removeAll(h); rest(10); is(0, walls(), "collections removed: their walls too"); stand("9/44"); rest(1500); is("wall 1920 36 glow", behind(), "and one that comes back is made again");
        is(null, android.util.Log.last, "nothing went wrong on the way");
        System.out.println("PASS behind a folder: " + checks + " checks");
    }
}
""".replace("//HOME", part(home, "    /** Goes up when a wall of posters on its way", "    private boolean wallWaits(").replace("private ", ""))

java = Path(os.environ["JAVA_HOME"]) / "bin" if os.environ.get("JAVA_HOME") else Path("")
with tempfile.TemporaryDirectory() as tmp:
    names = []
    for key, text in ANDROID.items():
        package, name = key.rsplit(".", 1)
        names.append(Path(tmp) / package.replace(".", "/") / (name + ".java"))
        names[-1].parent.mkdir(parents=True, exist_ok=True)
        names[-1].write_text("package " + package + ";\n" + text, encoding="utf-8")
    for name, text in {"Probe": VESPER, **{n: (src / (n + ".java")).read_text(encoding="utf-8") for n in ("Collage", "Sizes", "Whole")}}.items():
        names.append(Path(tmp) / (name + ".java"))
        names[-1].write_text(text, encoding="utf-8")
    (Path(tmp) / "files").mkdir()
    subprocess.run([str(java / "javac"), "-nowarn", "-encoding", "UTF-8", "-d", tmp + "/out"] + [str(n) for n in names], check=True)
    subprocess.run([str(java / "java"), "-Dfile.encoding=UTF-8", "-cp", tmp + "/out", "com.vesper.home.Probe", tmp + "/files"], check=True)
