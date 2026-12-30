"""Runs the film pictures (FilmPictures.java, as it is in the app) against a pretend TMDB and pretend picture loading (1.9.3).

A normal picture with text on it gives way to TMDB's one without: known ahead, asked for first in Ambient, late, or not to
be had. The waits run on a pretend clock. What it can't tell: how often TMDB marks a picture that has text, and how it looks.
And the picture that leaves room for the words (Room.java, as it is too), with small copies drawn here.
"""
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"
code = (src / "FilmPictures.java").read_text(encoding="utf-8")

FAKES = {
"android/content/Context.java": "package android.content; public class Context { }",
"android/graphics/Bitmap.java": """package android.graphics;
public class Bitmap {
    static public int open; final int w, h; final int[] p;
    /** 'w': stripes behind the words, 'b': beside them, 'c': in colour; "tiny": a copy too small to look at. */
    Bitmap(String s) {
        w = s.equals("tiny") ? 40 : 300; h = w * 169 / 300; p = new int[w * h]; open++;
        for (int i = 0; i < p.length; i++) {
            int x = i % w, y = i / w; boolean words = x < w / 2 && y > h / 2, on = x / 10 % 2 == 0 && (words ? s.contains("w") : s.contains("b"));
            int v = on ? 180 : 60; p[i] = 0xFF000000 | Math.min(255, v + (s.contains("c") ? 60 : 0)) << 16 | v << 8 | v;
        }
    }
    public int getWidth() { return w; } public int getHeight() { return h; } public void recycle() { open--; }
    public void getPixels(int[] to, int offset, int stride, int x, int y, int w, int h) { if (offset != 0 || x != 0 || y != 0 || stride != this.w || w != this.w || h != this.h) throw new IllegalArgumentException(); System.arraycopy(p, 0, to, 0, p.length); }
}""",
"android/graphics/BitmapFactory.java": "package android.graphics; public class BitmapFactory { public static Bitmap decodeByteArray(byte[] b, int at, int n) { String s = new String(b, at, n); return s.equals(\"torn\") ? null : new Bitmap(s); } }",
"android/text/TextUtils.java": "package android.text; public class TextUtils { public static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; } }",
"com/vesper/home/Nuvio.java": """package com.vesper.home;
class Nuvio { static class Item { String name, poster; boolean tall; long id; Item(String n, long id) { name = n; this.id = id; } String art() { return poster; } String tmdbPath() { return id == 0 ? null : "movie/" + id; } } }""",
"com/vesper/home/Addons.java": "package com.vesper.home; class Addons { static String ownWide(Nuvio.Item it) { return it == null || it.tall ? null : it.poster; } }",
"com/vesper/home/HomeActivity.java": "package com.vesper.home; class HomeActivity { static String trendKey(Nuvio.Item it) { return \"trend:\" + it.name; } }",
"com/vesper/home/U.java": """package com.vesper.home;
import java.util.*;
class U {
    static class Main {
        long now; final TreeMap<Long, List<Runnable>> due = new TreeMap<>();
        void post(Runnable r) { postDelayed(r, 0); }
        void postDelayed(Runnable r, long ms) { due.computeIfAbsent(now + ms, k -> new ArrayList<>()).add(r); }
        void removeCallbacks(Runnable r) { for (List<Runnable> l : due.values()) l.removeIf(x -> x == r); }
        void run(long ms) {
            long end = now + ms;
            while (!due.isEmpty() && due.firstKey() <= end) {
                now = Math.max(now, due.firstKey());
                List<Runnable> l = due.get(due.firstKey());
                if (l.isEmpty()) { due.remove(due.firstKey()); continue; }
                l.remove(0).run();
            }
            now = end;
        }
    }
    static final Main MAIN = new Main();
    static final ArrayDeque<Runnable> WORK = new ArrayDeque<>();
    static class Io { void execute(Runnable r) { WORK.add(r); } }
    static final Io IO = new Io();
    /** The network answers: what was asked on the worker runs, and what it posts. */
    static void answer() { while (!WORK.isEmpty()) WORK.poll().run(); MAIN.run(0); }
}""",
"com/vesper/home/Img.java": """package com.vesper.home;
import java.util.*;
class Img {
    enum Lane { HERO }
    interface Cb { void done(String bm); }
    static final Set<String> broken = new HashSet<>();
    static final List<String> asked = new ArrayList<>();
    /** The small copies, by their file: what's drawn on them. */
    static final Map<String, String> small = new HashMap<>(); static final List<String> looked = new ArrayList<>();
    static byte[] bytes(android.content.Context c, String uri) {
        if (!uri.startsWith("https://image.tmdb.org/t/p/w300/")) throw new AssertionError("not a small copy: " + uri);
        String f = uri.substring(uri.lastIndexOf('/')), s = small.get(f); if (s != null) looked.add(f); return s == null ? null : s.getBytes();
    }
    static String sized(String uri, String size) { return uri == null ? null : uri.replaceFirst("/t/p/[^/]+/", "/t/p/" + size + "/"); }
    static void load(android.content.Context c, String url, int w, Lane l, Object owner, Object target, Cb cb) {
        asked.add(url.substring(url.lastIndexOf('/') + 1) + (url.contains("/w1280/") ? "" : " AT ANOTHER SIZE"));
        U.MAIN.post(() -> cb.done(broken.contains(url.substring(url.lastIndexOf('/'))) ? null : url.substring(url.lastIndexOf('/') + 1)));
    }
    static void forget(Object target) { }
}""",
"com/vesper/home/Streaming.java": """package com.vesper.home;
import java.util.*;
class Streaming {
    static class Art { static String backdrop(String p) { return p == null ? null : "https://image.tmdb.org/t/p/original" + p; } }
    static String key = "k";
    static boolean offline, crash;
    static int questions;
    static final Map<Long, List<FilmPictures.Backdrop>> lists = new HashMap<>();
    static final Map<Long, String> normal = new HashMap<>();
    static String tmdbKey(android.content.Context c) { return key; }
    static String tmdbLogo(android.content.Context c, Nuvio.Item it) {
        questions++;
        if (crash) throw new IllegalStateException("no answer");
        if (!offline) { FilmPictures.learn(Art.backdrop(normal.get(it.id)), lists.get(it.id), it.name.startsWith("episode")); U.IO.execute(() -> FilmPictures.room(c, Art.backdrop(normal.get(it.id)), lists.get(it.id))); }
        return null;
    }
    static String tmdbAlternate(android.content.Context c, Nuvio.Item it, String first) { return offline ? null : Art.backdrop(FilmPictures.choose(lists.get(it.id), first)); }
}""",
"com/vesper/home/Walk.java": """package com.vesper.home;
import java.util.*;
public class Walk {
    static int checks;
    static void same(Object want, Object got, String what) { checks++; if (!Objects.equals(want, got)) throw new AssertionError(what + ": wanted " + want + ", got " + got); }
    static FilmPictures.Backdrop b(String f, String lang, int votes) { return new FilmPictures.Backdrop(f, lang, 1920, 1.778, votes, 5); }
    static Nuvio.Item film(long id, String normal, FilmPictures.Backdrop... all) { Streaming.normal.put(id, normal); Streaming.lists.put(id, new ArrayList<>(Arrays.asList(all))); return new Nuvio.Item("film" + id, id); }
    static final Object OWNER = new Object(), SLOT = new Object();
    static final android.content.Context C = new android.content.Context();
    static final List<String> up = new ArrayList<>();
    static String pic(Nuvio.Item it) { return Streaming.Art.backdrop(Streaming.normal.get(it.id)); }
    static void ask(FilmPictures p, Nuvio.Item it) { p.load(C, it, pic(it), "w1280", 1920, OWNER, SLOT, bm -> { up.add(bm); if (bm != null) p.shown(it); }); }
    static String came; /** A picture you saw before, asked by its own address. */
    static String again(FilmPictures p, Nuvio.Item it, String was) { up.clear(); p.load(C, it, pic(it), "w1280", 1920, OWNER, SLOT, was, bm -> { up.add(bm); came = p.came(); }); U.answer(); U.answer(); U.MAIN.run(60_000); same(1, up.size(), it.name + ": one answer, back"); return up.get(0); }
    static String turn(FilmPictures p, Nuvio.Item it) { up.clear(); ask(p, it); U.answer(); U.answer(); U.MAIN.run(60_000); same(1, up.size(), it.name + ": one answer a turn"); return up.get(0); }

    /** Known about it after TMDB answered: which picture it has from then on. */
    static String settled(Nuvio.Item it) { Streaming.tmdbLogo(C, it); U.answer(); String n = FilmPictures.clean(pic(it)); n = n == null ? pic(it) : n; return n.substring(n.lastIndexOf('/') + 1); }
    static void room(long id, String what, String want, String... drawn) {
        String[] names = {"n", "calm", "more", "last"}; FilmPictures.Backdrop[] all = new FilmPictures.Backdrop[drawn.length];
        for (int i = 0; i < drawn.length; i++) { String f = "/" + names[i] + id + ".jpg"; all[i] = b(f, null, 90 - i); Img.small.put(f, drawn[i].replace("busy ", "")); }
        same((want.equals("own") ? "n" : want) + id + ".jpg", settled(film(id, "/n" + id + ".jpg", all)), what);
    }
    static String looks(long id) { List<String> l = new ArrayList<>(Img.looked); l.removeIf(f -> !f.endsWith(id + ".jpg")); return l.toString(); }

    public static void main(String[] a) {
        // --- the rule
        List<FilmPictures.Backdrop> l = Arrays.asList(b("/t.jpg", "en", 50), b("/c1.jpg", null, 9), b("/c2.jpg", null, 4), b("/own.jpg", "", 1));
        same(true, FilmPictures.hasText(l, "/t.jpg", false), "a language: text on it");
        same(true, FilmPictures.hasText(l, "/t.jpg", true), "also when it could have been an episode's");
        same(false, FilmPictures.hasText(l, "/c1.jpg", false), "no language: none");
        same(false, FilmPictures.hasText(l, "/own.jpg", false), "an empty language is none");
        same(true, FilmPictures.hasText(l, "/japanese.jpg", false), "not in the list: a language that wasn't asked for");
        same(false, FilmPictures.hasText(l, "/still.jpg", true), "an episode's picture is never in the list: it stays");
        String T = "https://image.tmdb.org/t/p/original/t.jpg";
        same(false, FilmPictures.known(T), "nothing known yet"); same(null, FilmPictures.clean(T), "so its own");
        FilmPictures.learn(T, null, false); FilmPictures.learn(T, new ArrayList<>(), false); same(false, FilmPictures.known(T), "no answer teaches nothing");
        FilmPictures.learn(T, l, false);
        same("https://image.tmdb.org/t/p/original/c1.jpg", FilmPictures.clean(T), "the one with the most votes");
        same("https://image.tmdb.org/t/p/original/c1.jpg", FilmPictures.clean("https://image.tmdb.org/t/p/w780/t.jpg"), "whatever size is asked for");
        FilmPictures.learn("https://image.tmdb.org/t/p/original/c2.jpg", l, false);
        same(null, FilmPictures.clean("https://image.tmdb.org/t/p/original/c2.jpg"), "a picture without text stays, also when another has more votes");
        same(true, FilmPictures.known("https://image.tmdb.org/t/p/original/c2.jpg"), "and isn't asked about again");
        same(true, FilmPictures.known("https://images.metahub.space/background/medium/tt1/img"), "not TMDB's: nothing to ask"); same(true, FilmPictures.known(null), "no picture either");
        same(null, FilmPictures.clean("https://images.metahub.space/background/medium/tt1/img"), "and it stays"); same(null, FilmPictures.clean(null), "nothing for nothing");

        // --- Ambient and the screensaver: asked first
        Nuvio.Item text = film(1, "/a-text.jpg", b("/a-text.jpg", "nl", 80), b("/a-clean.jpg", null, 8), b("/a-second.jpg", null, 3));
        FilmPictures p = new FilmPictures();
        same("a-clean.jpg", turn(p, text), "the first time already the one without text");
        same("a-second.jpg", turn(p, text), "the second time another one, never the same twice");
        same("a-clean.jpg", turn(p, text), "then the first again");
        same(1, Streaming.questions, "asked once");
        same("a-clean.jpg", turn(new FilmPictures(), text), "the screensaver has the same one"); same(1, Streaming.questions, "without asking again");
        Nuvio.Item fine = film(2, "/b.jpg", b("/b.jpg", null, 2), b("/b-more.jpg", null, 90));
        p = new FilmPictures(); same("b.jpg", turn(p, fine), "a picture without text stays"); same("b-more.jpg", turn(p, fine), "and its second picture is as before");
        Nuvio.Item only = film(3, "/c.jpg", b("/c.jpg", "en", 2), b("/c-de.jpg", "de", 90));
        p = new FilmPictures(); same("c.jpg", turn(p, only), "none without text: its own"); same("c.jpg", turn(p, only), "each time");

        // --- back to one you saw: that very picture (Codex's review of the ten)
        String w1280 = "https://image.tmdb.org/t/p/w1280/"; p = new FilmPictures(); same("b.jpg", turn(p, fine), "its first picture"); same(w1280 + "b.jpg", p.came(), "that's the one"); same("b-more.jpg", turn(p, fine), "later its second"); String second = p.came(); same(w1280 + "b-more.jpg", second, "and it says so"); same("a-clean.jpg", turn(p, text), "another film");
        int asked = Streaming.questions; same("b-more.jpg", again(p, fine, second), "back: the second, as you saw it, not its first"); same(second, came, "known by its address again"); same("b.jpg", again(p, fine, w1280 + "b.jpg"), "and the first when that was it"); same(asked, Streaming.questions, "nothing is looked up for it");
        Img.broken.add("/b-more.jpg"); same("b.jpg", again(p, fine, second), "it can't be had any more: its normal one"); same(w1280 + "b.jpg", came, "and that's what is noted"); Img.broken.remove("/b-more.jpg");
        Img.broken.add("/b-gone.jpg"); p = new FilmPictures(); turn(p, fine); same("b.jpg", again(p, fine, w1280 + "b-gone.jpg"), "its normal one, also when its second is the next turn");
        up.clear(); p.load(C, fine, pic(fine), "w1280", 1920, OWNER, SLOT, second, bm -> up.add(bm)); p.stop(); U.answer(); U.MAIN.run(60_000); same(0, up.size(), "Home came back meanwhile: nothing any more");
        up.clear(); p.load(C, fine, pic(fine), "w1280", 1920, OWNER, SLOT, second, bm -> up.add("old")); p.load(C, text, pic(text), "w1280", 1920, OWNER, SLOT, w1280 + "a-second.jpg", bm -> up.add(bm)); U.answer(); U.MAIN.run(60_000); same("[a-second.jpg]", up.toString(), "two presses: only the newest");

        // --- it doesn't load
        Nuvio.Item gone = film(4, "/d.jpg", b("/d.jpg", "en", 2), b("/d-clean.jpg", null, 9)); Img.broken.add("/d-clean.jpg");
        p = new FilmPictures(); same("d.jpg", turn(p, gone), "the one without text doesn't load: its own after all");
        same("d.jpg", turn(p, gone), "the next time too");
        Nuvio.Item none = film(5, "/e.jpg", b("/e.jpg", "en", 2), b("/e-clean.jpg", null, 9)); Img.broken.add("/e.jpg"); Img.broken.add("/e-clean.jpg");
        same(null, turn(new FilmPictures(), none), "neither loads: that's said, once");

        // --- a better picture than its own there may be (Addons.wideBackdrop, as a YouTube video's large one), and isn't
        String at = "https://image.tmdb.org/t/p/original/"; Nuvio.Item video = new Nuvio.Item("video", 0); video.poster = at + "small.jpg"; Streaming.normal.put(0L, "/large.jpg");
        Img.asked.clear(); same("large.jpg", turn(new FilmPictures(), video), "there it is"); same("[large.jpg]", Img.asked.toString(), "and nothing else is asked for");
        Img.broken.add("/large.jpg"); Img.asked.clear(); p = new FilmPictures(); same("small.jpg", turn(p, video), "no large one: its own after all, not a black screen"); same("[large.jpg, small.jpg]", Img.asked.toString(), "in that order"); same("small.jpg", turn(p, video), "the next time too");
        p = new FilmPictures(); up.clear(); Img.asked.clear(); ask(p, video); p.stop(); U.answer(); U.MAIN.run(60_000); same("[]", up.toString(), "Ambient ended meanwhile: nothing comes any more"); same("[large.jpg]", Img.asked.toString(), "nor is its own asked for: that would take a newer one's place");
        video.tall = true; Img.asked.clear(); same(null, turn(new FilmPictures(), video), "its own is a portrait poster: the picture before it stays"); same("[large.jpg]", Img.asked.toString(), "and it isn't asked for"); video.tall = false;
        Img.broken.add("/small.jpg"); same(null, turn(new FilmPictures(), video), "neither: that's said, once"); Streaming.normal.put(0L, "/small.jpg"); Img.asked.clear(); same(null, turn(new FilmPictures(), video), "only its own, and it doesn't load"); same("[small.jpg]", Img.asked.toString(), "asked for once");
        Nuvio.Item deep = film(10, "/w-text.jpg", b("/w-text.jpg", "en", 2), b("/w-clean.jpg", null, 9)); deep.poster = at + "w-own.jpg"; Img.broken.add("/w-text.jpg"); Img.broken.add("/w-clean.jpg"); Img.asked.clear();
        same("w-own.jpg", turn(new FilmPictures(), deep), "neither TMDB's one without text nor the other: its own"); same("[w-clean.jpg, w-text.jpg, w-own.jpg]", Img.asked.toString(), "in that order");

        // --- late, offline, no key, no sure id
        Nuvio.Item late = film(6, "/f.jpg", b("/f.jpg", "en", 2), b("/f-clean.jpg", null, 9));
        p = new FilmPictures(); up.clear(); ask(p, late); U.MAIN.run(FilmPictures.CLEAN_WAIT_MS - 1); same(0, up.size(), "waits for TMDB");
        U.MAIN.run(2); same("[f.jpg]", up.toString(), "a few seconds at most: then its own");
        U.answer(); U.MAIN.run(60_000); same("[f.jpg]", up.toString(), "the late answer changes nothing you're looking at");
        same("f-clean.jpg", turn(new FilmPictures(), late), "the next time it's known");
        Streaming.offline = true; Nuvio.Item off = film(7, "/g.jpg", b("/g.jpg", "en", 2), b("/g-clean.jpg", null, 9));
        p = new FilmPictures(); same("g.jpg", turn(p, off), "offline: its own"); Streaming.offline = false; same("g-clean.jpg", turn(new FilmPictures(), off), "back online: asked again");
        Streaming.crash = true; Nuvio.Item bad = film(8, "/h.jpg", b("/h.jpg", "en", 2)); p = new FilmPictures(); same("h.jpg", turn(p, bad), "a strange answer: its own"); Streaming.crash = false;
        int q = Streaming.questions; Streaming.key = ""; same("i.jpg", turn(new FilmPictures(), film(9, "/i.jpg", b("/i.jpg", "en", 2), b("/i2.jpg", null, 2))), "no key: its own"); Streaming.key = "k";
        Nuvio.Item guess = film(0, "/j.jpg", b("/j.jpg", "en", 2), b("/j2.jpg", null, 2)); same("j.jpg", turn(new FilmPictures(), guess), "no sure id: its own"); same(q, Streaming.questions, "and nothing asked for either");

        // --- the next film, or the end, while TMDB is still asked
        Nuvio.Item x = film(11, "/k.jpg", b("/k.jpg", "en", 2), b("/k-clean.jpg", null, 9)), y = film(12, "/m.jpg", b("/m.jpg", "en", 2), b("/m-clean.jpg", null, 9));
        int before = Img.asked.size(); p = new FilmPictures(); up.clear(); ask(p, x); ask(p, y); U.MAIN.run(0); same("[m.jpg]", up.toString(), "one question at a time: the next film takes its own");
        U.answer(); U.MAIN.run(60_000); same("[m.jpg]", up.toString(), "and the older film's answer never lands on it"); same("m.jpg", String.join(" ", Img.asked.subList(before, Img.asked.size())), "nor is its picture asked for any more: that would take the newer one's place");
        p = new FilmPictures(); up.clear(); ask(p, y); p.stop(); U.answer(); U.MAIN.run(60_000); same("[]", up.toString(), "Ambient ended: nothing comes any more");
        same("m-clean.jpg", turn(p, y), "and the next Ambient starts well");

        // --- room for the words
        room(20, "a much calmer one: that one", "calm", "busy wb", "b"); room(21, "calm where the words are: it stays", "own", "b", "b");
        room(22, "the calmer one has nothing to see: it stays", "own", "wb", ""); room(23, "the calmer one is grey: it stays", "own", "wbc", "b"); room(24, "busy too: it stays", "own", "wb", "wb");
        room(25, "the second other one", "more", "wb", "wb", "b"); room(26, "the third isn't looked at", "own", "wb", "wb", "wb", "b");
        room(27, "one that can't be read", "more", "wb", "torn", "b"); room(28, "or is too small", "more", "wb", "tiny", "b"); room(29, "its own can't be read: it stays", "own", "torn", "b");
        same("[/n20.jpg, /calm20.jpg]", looks(20), "both looked at"); same("[/n21.jpg]", looks(21), "calm enough: the others aren't fetched"); same("[/n26.jpg, /calm26.jpg, /more26.jpg]", looks(26), "three at most");
        same(0, android.graphics.Bitmap.open, "no copy stays in memory");
        Nuvio.Item both = film(30, "/both.jpg", b("/both.jpg", "en", 80), b("/both-clean.jpg", null, 50), b("/both-calm.jpg", null, 20)); Img.small.put("/both-clean.jpg", "wb"); Img.small.put("/both-calm.jpg", "b"); Img.small.put("/both.jpg", "b");
        same("both-calm.jpg", settled(both), "text on its own: from the ones without, the calmer one");
        Nuvio.Item still = film(31, "/still31.jpg", b("/b31.jpg", null, 50)); still.name = "episode31"; Img.small.put("/still31.jpg", "wb"); Img.small.put("/b31.jpg", "b"); same("still31.jpg", settled(still), "an episode's own picture stays");
        p = new FilmPictures(); Nuvio.Item first = film(32, "/n32.jpg", b("/n32.jpg", null, 80), b("/calm32.jpg", null, 50)); Img.small.put("/n32.jpg", "wb"); Img.small.put("/calm32.jpg", "b"); settled(first);
        same("calm32.jpg", turn(p, first), "Ambient: the calmer one first"); same("n32.jpg", turn(p, first), "and the one from before as its second");
        for (String s : Img.asked) same(false, s.contains("ANOTHER SIZE"), "every picture at the size the TV asked for: " + s);
        System.out.println("PASS Pictures without text: " + checks + " checks");
    }
}""",
}
FAKES["com/vesper/home/FilmPictures.java"] = code
FAKES["com/vesper/home/Room.java"] = (src / "Room.java").read_text(encoding="utf-8")

# --- Home and Details with the same pretend TMDB: their own methods, cut out as they are (Codex's second review of 1.9.3)
home, details, streaming = ((src / n).read_text(encoding="utf-8") for n in ("HomeActivity.java", "DetailsSheet.java", "Streaming.java"))


def block(text, start):
    """A whole member, from its first line to the brace that closes it."""
    assert text.count(start) == 1, "not exactly once: " + start
    i = text.index(start)
    depth, j = 0, text.index("{", i)
    while True:
        depth += {"{": 1, "}": -1}.get(text[j], 0)
        j += 1
        if depth == 0:
            return text[i:j]


def between(text, start, end):
    i = text.index(start)
    return text[i:text.index(end, i)]


HOUSE = dict(FAKES)
HOUSE["android/os/SystemClock.java"] = "package android.os; public class SystemClock { public static long now; public static long elapsedRealtime() { return now; } }"
HOUSE["android/content/Context.java"] = "package android.content; public class Context { public Context getApplicationContext() { return this; } }"
HOUSE["com/vesper/home/Nuvio.java"] = """package com.vesper.home;
class Nuvio { static class Item { String name, logo, poster, thumb, wide, episode; long id, tmdbId; Item(String n, long id) { name = n; this.id = tmdbId = id; }
    String tmdbPath() { return id == 0 ? null : "movie/" + id; } String art() { return poster != null ? poster : thumb != null ? thumb : wide; } } }"""
HOUSE["com/vesper/home/Addons.java"] = "package com.vesper.home; class Addons { static String wideBackdrop(Nuvio.Item it) { return it.wide; } static String ownWide(Nuvio.Item it) { return it.art(); } }"
HOUSE["com/vesper/home/Img.java"] = FAKES["com/vesper/home/Img.java"].replace("enum Lane { HERO }", "enum Lane { HERO, AHEAD }").replace("    static void forget(", """    static final List<Object> places = new ArrayList<>();
    static void load(android.content.Context c, String url, int w, Lane l, Object owner, Object target, boolean download, Cb cb) {
        places.add(target); if (!download) { asked.add("(only on the TV) " + url.substring(url.lastIndexOf('/') + 1)); U.MAIN.post(() -> cb.done(null)); } else load(c, url, w, l, owner, target, cb); }
    static void forget(""")
HOUSE["com/vesper/home/Streaming.java"] = """package com.vesper.home;
import java.util.*; import android.content.Context; import android.text.TextUtils;
class Streaming {
    static final String TAG = ""; static int questions; static final Map<String, JSONObject> tmdb = new HashMap<>();
    static String tmdbKey(Context c) { return "k"; } static String contentLanguage(Context c) { return "en"; }
    static JSONObject cachedObj(Context c, String u, long ttl) { questions++; for (String k : tmdb.keySet()) if (u.contains("/3/" + k + "/images")) return tmdb.get(k); return null; }
    static class Art { static String backdrop(String f) { return f == null ? null : "https://image.tmdb.org/t/p/original" + f; } }
    static String tmdbAlternate(Context c, Nuvio.Item it, String first) { return null; }
//LOGO
}
class LocaleCfg { static String langCode(String s) { return s; } static String logoLanguages(String s) { return s + ",null"; } }
class Log { static void d(String a, String b) {} }
class JSONArray { final List<JSONObject> l = new ArrayList<>(); int length() { return l.size(); } JSONObject optJSONObject(int i) { return l.get(i); } }
class JSONObject { final Map<String, Object> m = new HashMap<>(); JSONObject put(String k, Object v) { m.put(k, v); return this; } boolean isNull(String k) { return m.get(k) == null; }
    String optString(String k, String d) { return m.get(k) == null ? d : String.valueOf(m.get(k)); } int optInt(String k, int d) { return m.get(k) instanceof Number ? ((Number) m.get(k)).intValue() : d; }
    double optDouble(String k, double d) { return m.get(k) instanceof Number ? ((Number) m.get(k)).doubleValue() : d; } JSONArray optJSONArray(String k) { return (JSONArray) m.get(k); } }
class V { static int dp(float x) { return (int) x; } }
class Finish { static float art(float f) { return f; } }
class Motion { static void fade(DetailsSheet.Card v, float to, int ms) { v.animate().alpha(to).setDuration(ms).start(); } }
//SPOT""".replace("//LOGO", block(streaming, "    static String tmdbLogo(") + "\n" + block(streaming, "    private static List<FilmPictures.Backdrop> backdrops(")).replace(
    "//SPOT", "class SpotSource {\n" + block((src / "SpotSource.java").read_text(encoding="utf-8"), "    static String picture(") + "\n}")
HOUSE["com/vesper/home/HomeActivity.java"] = """package com.vesper.home;
import java.util.*; import android.content.Context; import android.text.TextUtils;
class HomeActivity extends Context {
    static String trendKey(Nuvio.Item it) { return "trend:" + it.name; }
    static class HeroState { final String art; HeroState(String a) { art = a; } } HeroState lastHero;
    static class Wall { String up; boolean hasImage() { return up != null; } } Wall wall = new Wall();
    static final int WALL_W = 1920; static final String P_BRIGHT = "b";
    static class Prefs { boolean getBoolean(String k, boolean d) { return false; } } final Prefs prefs = new Prefs();
    final Map<String, String> backdropFallback = new LinkedHashMap<>(); final Object backdropSlot = new Object();
    Object heroKey; int heroToken; String lastArt, cameArt; Nuvio.Item lastArtTitle; boolean artComing, ambient, away; Runnable nextBackdrop = () -> {}; Nuvio.Item on;
    String tmdbWallSize() { return "w1280"; } boolean picturesAway() { return away; } boolean wallpaperMode() { return false; } boolean liveHeroUp() { return false; }
    void showOnWall(String bm, int ms, Nuvio.Item it) { wall.up = bm; } Nuvio.Item titleOf(Object key) { return on; }
    void postBackdrop(String bm, Nuvio.Item title, int token, boolean a, boolean b) { if (token == heroToken && !away) { artComing = false; showOnWall(bm, 0, title); } }
    /** You rest on a title, as Home's setHero does it. */
    void rest(Nuvio.Item it) { heroToken++; on = it; String art = heroArt(it); lastHero = new HeroState(art); showBackdrop(it.name, art, heroToken); U.MAIN.run(1000); U.answer(); U.MAIN.run(1000); }
    void back(boolean fromAway) { filmAgain(fromAway); U.answer(); }
//HOME
}""".replace("//HOME", "\n".join(block(home, s) for s in ("    private String heroArt(", "    interface BackdropSource<T> {", "    static <T> void backdropPictures(", "    private static <T> void nextPicture(",
    "    static List<String> insteadOf(", "    static final class BackdropFailures {", "    private void showBackdrop(final Object key", "    private void askAboutText(", "    private void filmAgain(")) + "\n    final BackdropFailures backdropFailures = new BackdropFailures();").replace("Bitmap", "String").replace("private void showBackdrop", "void showBackdrop").replace("private void filmAgain", "void filmAgain")
HOUSE["com/vesper/home/U.java"] = FAKES["com/vesper/home/U.java"].replace("class U {", "class U { static final Io ART = new Io(); static final String P_BRIGHT_SVC = \"b\";", 1)
HOUSE["com/vesper/home/DetailsSheet.java"] = """package com.vesper.home;
import android.content.Context; import android.text.TextUtils;
class DetailsSheet {
    static class Card { String up; void setImageBitmap(String s) { up = s; } Card animate() { return this; } Card alpha(float a) { return this; } Card setDuration(long n) { return this; } void start() {} }
    final Context act = new Context(); int loadToken = 1; boolean open = true; final Card cardArt = new Card(); void filmArt(String s) { cardArt.up = s; } String logo; void loadLogo(String s, int token) { logo = s; }
    void open(final Nuvio.Item it) {
        final int token = loadToken; final Context app = act;
//ART
        U.IO.execute(() -> {
//LOGO
        });
        U.MAIN.run(0); U.answer(); U.MAIN.run(0);
    }
}""".replace("//ART", between(details, "        final String art = it.art();", "        if (logoView.getDrawable() == null").replace('"w780"', '"w1280"')).replace("//LOGO",
    between(details, "            final boolean noLogo = ", "            final Streaming.Details d = "))
HOUSE["com/vesper/home/Walk.java"] = """package com.vesper.home;
import java.util.*;
public class Walk {
    static int checks;
    static void same(Object want, Object got, String what) { checks++; if (!Objects.equals(want, got)) throw new AssertionError(what + ": wanted " + want + ", got " + got); }
    static String url(String f) { return "https://image.tmdb.org/t/p/original/" + f + ".jpg"; }
    /** TMDB's answer: "file" or "file:lang". */
    static void tmdb(long id, String... files) {
        JSONArray l = new JSONArray(); int votes = 99;
        for (String f : files) { String[] p = f.split(":"); l.l.add(new JSONObject().put("file_path", "/" + p[0] + ".jpg").put("iso_639_1", p.length > 1 ? p[1] : null).put("width", 1920).put("aspect_ratio", 1.778).put("vote_count", votes--)); }
        Streaming.tmdb.put("movie/" + id, new JSONObject().put("backdrops", l));
    }
    static Nuvio.Item film(long id, String poster, String wide, boolean logo) { Nuvio.Item it = new Nuvio.Item("film" + id, id); it.poster = poster == null ? null : url(poster); it.wide = wide == null ? null : url(wide); it.logo = logo ? url("logo") : null; return it; }
    static List<String> asked() { List<String> l = new ArrayList<>(Img.asked); Img.asked.clear(); return l; }

    public static void main(String[] a) {
        Nuvio.Item other = film(90, "other", null, true); tmdb(90, "other");
        // a film whose logo was saved with it: resting on it asks, once, and the next time the one without text is there
        HomeActivity h = new HomeActivity(); Nuvio.Item saved = film(1, "s-text", null, true); tmdb(1, "s-text:en", "s-clean");
        h.rest(saved); same("s-text.jpg", h.wall.up, "the first time its own"); same(1, Streaming.questions, "asked about while you rest on it"); same("s-text.jpg", h.wall.up, "and never swapped under your eyes");
        h.rest(saved); same("s-text.jpg", h.wall.up, "nor when the same title comes again"); h.rest(other); h.rest(saved); same("s-clean.jpg", h.wall.up, "you were elsewhere: the one without text"); same(2, Streaming.questions, "asked about once each");
        same(h.lastArt, "https://image.tmdb.org/t/p/w1280/s-clean.jpg", "at the TV's own size");
        Nuvio.Item plain = film(2, "p", null, false); tmdb(2, "p"); int q = Streaming.questions; h.rest(plain); same(q, Streaming.questions, "no logo yet: it's asked about along with that, not here too");
        Nuvio.Item own = film(0, "o", null, true); h.rest(own); same(q, Streaming.questions, "no sure number at TMDB: never");
        h.heroToken++; h.on = film(3, "gone-by", null, true); int was = h.heroToken; h.showBackdrop("x", url("gone-by"), was); h.heroToken++; U.MAIN.run(1000); U.answer(); same(q, Streaming.questions, "a title you only passed: not asked about");
        // Details on its own, for a saved film
        DetailsSheet d = new DetailsSheet(); Nuvio.Item shelf = film(4, "t-text", null, true); tmdb(4, "t-text:nl", "t-clean"); JSONArray logos = new JSONArray(); logos.l.add(new JSONObject().put("file_path", "/another-logo.png")); Streaming.tmdb.get("movie/4").put("logos", logos); d.open(shelf); same("t-text.jpg", d.cardArt.up, "Details: its own the first time"); same(null, d.logo, "the saved logo isn't loaded again");
        d.open(shelf); same("t-clean.jpg", d.cardArt.up, "then the one without text"); same(url("logo"), shelf.logo, "and it keeps its own logo"); Nuvio.Item bare = film(41, "u", null, false); tmdb(41, "u"); Streaming.tmdb.get("movie/41").put("logos", logos); d.open(bare); same(true, d.logo != null && d.logo.endsWith("/another-logo.png"), "one without a logo gets TMDB's"); d.logo = null; q = Streaming.questions; d.open(shelf); same(q, Streaming.questions, "known: not asked again");
        // Home has TMDB's picture, Details the app's own: both are known from one answer
        Nuvio.Item two = film(5, "a-text", "w-text", true); tmdb(5, "a-text:en", "w-text:en", "both-clean"); q = Streaming.questions; h.rest(two); h.rest(other); h.rest(two); same("both-clean.jpg", h.wall.up, "Home"); d.open(two); same("both-clean.jpg", d.cardArt.up, "and Details"); same(q + 1, Streaming.questions, "one question");
        Nuvio.Item ep = film(6, "still", "w2", true); ep.episode = "S1 E2"; tmdb(6, "w2:en", "w2-clean"); h.rest(ep); d.open(ep); d.open(ep); same("still.jpg", d.cardArt.up, "an episode's own picture stays"); h.rest(other); h.rest(ep); same("w2-clean.jpg", h.wall.up, "while Home's gives way");
        Nuvio.Item ep2 = film(7, "still2", null, true); ep2.episode = "S1 E3"; tmdb(7, "x:en", "y"); h.rest(ep2); h.rest(other); h.rest(ep2); same("still2.jpg", h.wall.up, "also as Home's only picture");
        // what doesn't load: the next one, and the next, until one does
        Nuvio.Item three = film(8, "own3", "wide3", true); tmdb(8, "wide3:en", "clean3"); h.rest(three); h.rest(other); Img.broken.addAll(Arrays.asList("/clean3.jpg", "/wide3.jpg")); asked(); h.rest(three);
        same("own3.jpg", h.wall.up, "neither without text nor TMDB's: the app's own after all"); same("[clean3.jpg, wide3.jpg, own3.jpg]", asked().toString(), "in that order");
        // back from a film (pictures let go), and out of Ambient: the one that worked, not the one that didn't
        h.wall.up = null; Img.places.clear(); h.back(true); same("own3.jpg", h.wall.up, "back on Home: it's there again"); same(true, h.cameArt.endsWith("own3.jpg"), "and that's the one Ambient starts from: " + h.cameArt); same(false, h.artComing, "nothing on its way any more"); same("[(only on the TV) clean3.jpg, wide3.jpg, own3.jpg]", asked().toString(), "the one that just failed isn't fetched again"); for (Object o : Img.places) same(h.backdropSlot, o, "in Home's own place in line");
        h.wall.up = "ambients.jpg"; Img.places.clear(); h.artComing = true; h.back(false); same("own3.jpg", h.wall.up, "Ambient ends: this film's own, not Ambient's last"); same(true, h.artComing, "and what else is on its way still is"); for (Object o : Img.places) same(null, o, "beside it");
        android.os.SystemClock.now += HomeActivity.BackdropFailures.RETRY_MS; Img.broken.clear(); h.wall.up = null; h.back(true); same("clean3.jpg", h.wall.up, "five minutes later it's tried again");
        h.wall.up = "newer.jpg"; h.back(true); same("newer.jpg", h.wall.up, "a picture that came meanwhile stays"); h.ambient = true; h.back(false); same("newer.jpg", h.wall.up, "Ambient again meanwhile: nothing"); h.ambient = false;
        h.wall.up = null; h.filmAgain(true); h.heroToken++; U.answer(); same(null, h.wall.up, "you moved on: not the film before"); h.heroToken--; h.away = true; h.back(true); same(null, h.wall.up, "away again: nothing"); h.away = false;
        Img.broken.addAll(Arrays.asList("/clean3.jpg", "/wide3.jpg", "/own3.jpg")); h.back(true); same(null, h.wall.up, "none of them: nothing"); same(false, h.artComing, "and that's known");
        // TMDB's picture has text and the app's own is the best one without: each stands in for the other, and it still ends
        Img.broken.clear(); Nuvio.Item round = film(9, "round-own", "round-wide", true); tmdb(9, "round-own", "round-wide:en"); h.rest(round); h.rest(other); h.rest(round); same("round-own.jpg", h.wall.up, "the app's own has none");
        Img.broken.addAll(Arrays.asList("/round-own.jpg", "/round-wide.jpg")); h.wall.up = null; asked(); h.back(true); same("[round-own.jpg, round-wide.jpg]", asked().toString(), "each tried once"); same(false, h.artComing, "and done");
        same("[]", HomeActivity.insteadOf(h.backdropFallback, url("nobody")).toString(), "nothing stands in for it");
        System.out.println("PASS Home and Details: " + checks + " checks");
    }
}"""

jdk = os.environ.get("JAVA_HOME")
javac = str(Path(jdk) / "bin/javac") if jdk else shutil.which("javac")
java = str(Path(jdk) / "bin/java") if jdk else shutil.which("java")
for files in (FAKES, HOUSE):
    work = Path(tempfile.mkdtemp())
    try:
        for name, text in files.items():
            p = work / "src" / name
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text(text, encoding="utf-8")
        subprocess.run([javac, "-nowarn", "-encoding", "UTF-8", "-d", str(work / "out")] + [str(p) for p in (work / "src").rglob("*.java")], check=True)
        failed = subprocess.run([java, "-cp", str(work / "out"), "com.vesper.home.Walk"], timeout=120).returncode
        if failed:
            sys.exit(failed)
    finally:
        shutil.rmtree(work, ignore_errors=True)
