"""What you're watching in Stremio (1.10): the app's own code on a pretend TV.

StremioRow.java, Nuvio.java, Profiles.java, LastLists.java and HomeActivity.java run as they are; the TV's lists, the saved
settings and the clock that never jumps are small stand-ins (most of them last_lists_probe.py's). The cards are made like the ones
seen on a Shield with Stremio 1.14.1 (28 December 2026), with made-up names. What it can't tell: when Stremio refills its row,
and what its link does.
"""
from pathlib import Path
import subprocess
import sys
import tempfile

here = Path(__file__).resolve()
last = (here.parent / "last_lists_probe.py").read_text(encoding="utf-8")
base = {"__file__": str(here), "__name__": "stand-ins"}
exec(last.split('PROBE = r"""')[0], base)
FAKE, src, classes, jar, os, shutil = (base[k] for k in ("FAKE", "src", "classes", "jar", "os", "shutil"))
PREFS = last.split("/** The saved settings of one file. */")[1].split("// ---- the TV's Continue watching list")[0]

FAKE["android/content/ContentResolver.java"] = """package android.content;
public class ContentResolver {
    public android.database.Cursor query(android.net.Uri u, String[] a, String b, String[] c, String d) { return com.vesper.home.Probe.query("" + u, a); }
}
"""
FAKE["android/net/Uri.java"] = "package android.net;\npublic class Uri { final String s; public Uri(String s) { this.s = s; } public static Uri parse(String s) { return new Uri(s); } public String toString() { return s; } }\n"
FAKE["android/media/tv/TvContract.java"] = """package android.media.tv;
import android.net.Uri;
public class TvContract {
    public static class Channels { public static final Uri CONTENT_URI = new Uri("channels"); }
    public static class PreviewPrograms { public static final Uri CONTENT_URI = new Uri("previews"); }
    public static class WatchNextPrograms { public static final Uri CONTENT_URI = new Uri("watching"); }
    public static Uri buildPreviewProgramsUriForChannel(long id) { return new Uri("row " + id); }
}
"""
FAKE["android/os/SystemClock.java"] = "package android.os;\npublic class SystemClock { public static long uptimeMillis() { return com.vesper.home.Probe.up; } public static long elapsedRealtime() { return com.vesper.home.Probe.up; } }\n"
FAKE["android/util/Log.java"] = "package android.util;\npublic class Log { public static int w(String a, String b, Throwable t) { return 0; } public static int w(String a, String b) { return 0; } public static int i(String a, String b) { return 0; } }\n"
FAKE["android/content/Intent.java"] = FAKE["android/content/Intent.java"].replace("public int flags;", """public static final int URI_INTENT_SCHEME = 1; String data;
    public static Intent parseUri(String s, int f) { Intent i = new Intent(); i.data = s.replaceAll("intent:(.*)#Intent;scheme=([a-z]+);.*", "$2:$1"); return i; } public String getDataString() { return data; }
    public int flags;""")

PROBE = r"""package com.vesper.home;
import android.content.*;
import java.util.*;

public class Probe {
    /** The saved settings of one file. */""" + PREFS + r"""
    static final String S = U.STREMIO, NUVIO = "com.nuvio.tv", OTHER = "org.jellyfin.androidtv";
    static final long MIN = 60_000L, NOW = System.currentTimeMillis();
    /** Moved by hand. */
    public static long up = 1_000_000;
    static List<Map<String, Object>> watching = new ArrayList<>(), row = new ArrayList<>();
    static boolean rowThere = true, broken, silent;

    public static android.database.Cursor query(String what, String[] cols) {
        if (cols == null) throw new RuntimeException("no such column: split_id"); // a TV brought up to Android 12: asked for everything it says nothing
        if (broken && !what.equals("watching")) throw new RuntimeException("busy");
        if (silent && !what.equals("watching")) return null;
        List<Map<String, Object>> rows = new ArrayList<>();
        if (what.equals("watching")) rows = watching;
        else if (what.equals("channels")) {
            rows.add(channel(3, S, "library_movies_channel")); // Stremio's library: not this one
            rows.add(channel(4, "app.other", StremioRow.ROW)); // another app that calls a row the same
            if (rowThere) rows.add(channel(7, S, StremioRow.ROW));
        } else if (what.equals("row 7") || what.equals("previews")) rows = new ArrayList<>(row);
        else throw new AssertionError("asked for " + what);
        final List<Map<String, Object>> l = rows;
        final List<String> all = cols != null ? Arrays.asList(cols) : Arrays.asList("package_name", "title", "episode_title", "season_display_number", "episode_display_number", "last_engagement_time_utc_millis",
                "last_playback_position_millis", "duration_millis", "type", "poster_art_uri", "thumbnail_uri", "intent_uri", "internal_provider_id", "live", "channel_id");
        final int[] at = {-1};
        return (android.database.Cursor) java.lang.reflect.Proxy.newProxyInstance(Probe.class.getClassLoader(), new Class<?>[] {android.database.Cursor.class}, (p, m, a) -> {
            Object v = a != null && a.length == 1 && a[0] instanceof Integer && (Integer) a[0] >= 0 ? l.get(at[0]).get(all.get((Integer) a[0])) : null;
            switch (m.getName()) {
                case "moveToNext": return ++at[0] < l.size();
                case "getColumnIndex": return all.indexOf((String) a[0]);
                case "isNull": return v == null;
                case "getString": return v == null ? null : "" + v;
                case "getInt": return ((Number) v).intValue();
                case "getLong": return ((Number) v).longValue();
                default: return null;
            }
        });
    }
    static Map<String, Object> channel(long id, String pkg, String name) { Map<String, Object> r = new HashMap<>(); r.put("_id", id); r.put("package_name", pkg); r.put("internal_provider_id", name); r.put("display_name", "Continue Watching"); return r; }

    /** A film or episode in Stremio's row: {@code link} is what comes after detail/. */
    static Map<String, Object> card(String title, String id, String link, double at, long of, Object... more) {
        Map<String, Object> r = new HashMap<>();
        r.put("package_name", S); r.put("title", title); r.put("internal_provider_id", id); r.put("intent_uri", link == null ? null : "stremio:///detail/" + link); r.put("live", 0);
        r.put("type", link != null && link.startsWith("series") ? 3 : 0); r.put("poster_art_uri", "https://p.example/" + title);
        if (at > 0) r.put("last_playback_position_millis", at < 0.001 ? 1L : (long) (at * MIN));
        if (of > 0) r.put("duration_millis", of * MIN);
        for (int i = 0; i < more.length; i += 2) r.put((String) more[i], more[i + 1]);
        return r;
    }
    static final double NEXT = 0.00001;
    /** The film numbered {@code n}, {@code at} minutes in. */
    static Map<String, Object> film(int n, double at) { return card("f" + n, "tt" + n, "movie/tt" + n + "/tt" + n + "?autoPlay=true", at, 100); }
    static Map<String, Object> show(int n, int ep, double at) { return card("s" + n, "tt" + n, "series/tt" + n + "/tt" + n + "%3A1%3A" + ep + "?autoPlay=true", at, 50, "season_display_number", "1", "episode_display_number", "" + ep); }
    @SafeVarargs static void put(Map<String, Object>... cards) { row = new ArrayList<>(Arrays.asList(cards)); }
    static Map<String, Object> nuvio(String pkg, String title, long ago) {
        Map<String, Object> r = new HashMap<>();
        r.put("package_name", pkg); r.put("title", title); r.put("last_engagement_time_utc_millis", NOW - ago * MIN); r.put("last_playback_position_millis", 50 * MIN); r.put("duration_millis", 100 * MIN); r.put("type", 0);
        return r;
    }

    static String counts(boolean fill) { List<String> o = new ArrayList<>(); for (Nuvio.Source s : Nuvio.sources(c, Nuvio.load(c, U.nuvioPkg(c), fill))) o.add(s.pkg + " " + s.titles); Collections.sort(o); return String.join(", ", o); }
    static Context c;
    static final Map<String, String> ids = new HashMap<>();
    static void home(String people) {
        c = new Context();
        c.pm.has.add(NUVIO); c.pm.has.add(S);
        U.clearNuvioCache();
        restart();
        StremioRow.homeSince = 0;
        rowThere = true; broken = silent = false;
        watching = new ArrayList<>(); put();
        ids.clear(); ids.put("A", "p1");
        for (String p : people.split("")) if (!p.equals("A")) ids.put(p, Profiles.add(c, p, 0, "").id);
    }
    /** Vesper starts again: what it only had in mind is gone. */
    static void restart() { try { java.lang.reflect.Field f = StremioRow.class.getDeclaredField("state"); f.setAccessible(true); f.set(null, null); } catch (Exception e) { throw new AssertionError(e); } }
    static void on(String p) { Profiles.switchTo(c, ids.get(p)); }
    static Nuvio.Result read() { return HomeActivity.readContinue(c, U.nuvioPkg(c), U.prefs(c).getBoolean(U.P_HERO_FILL, true), new Streaming.Look(true)); }
    /** What Home shows, in its order. */
    static String see() { StringBuilder b = new StringBuilder(); for (Nuvio.Item it : read().continueWatching) b.append(b.length() == 0 ? "" : " ").append(it.title); return b.toString(); }
    static String seeAs(String p) { on(p); return see(); }
    static void later() { up += StremioRow.WAIT; }
    /** The row stayed the same for a moment. */
    static String settled() { pause(); see(); later(); return see(); }
    static Nuvio.Item item(String t) { for (Nuvio.Item it : read().continueWatching) if (it.title.equals(t)) return it; throw new AssertionError(t + " isn't there"); }
    static void hide(String t) { Nuvio.Item it = item(t); U.prefs(c).edit().putString(U.P_CW_HIDDEN, HomeActivity.cwHideKey(it) + "=" + Math.max(it.engaged, System.currentTimeMillis())).apply(); }
    static String notes() { return "" + c.getSharedPreferences("stremio_row", 0).getAll(); }
    static String owners() { return U.prefs(c).getString(U.P_CW_OWNERS, ""); }
    static void set(String k, Object v) { SharedPreferences.Editor e = U.prefs(c).edit(); if (v instanceof Boolean) e.putBoolean(k, (Boolean) v); else e.putString(k, (String) v); e.apply(); U.clearNuvioCache(); }
    /** Longer than the cards of one look are apart (a thousandth of a second each). */
    static void pause() { try { Thread.sleep(12); } catch (InterruptedException e) {} }
    static int n;
    static void eq(Object want, Object got, String what) { n++; if (!Objects.equals(want, got)) throw new AssertionError(what + ": expected [" + want + "], got [" + got + "]"); }

    /** One card by itself: what kind, which number, which episode, how far, what Home says about it. */
    static String as(Map<String, Object> card) {
        home("A"); put(card); settled();
        List<Nuvio.Item> l = read().continueWatching;
        if (l.isEmpty()) return "";
        Nuvio.Item it = l.get(0);
        return it.type + " " + (it.imdbId != null ? it.imdbId : it.matchId > 0 ? it.matchType + it.matchId : "-") + " " + it.episode + " " + it.positionMs / 1000 + "/" + it.durationMs / 1000 + " " + it.watchNextType;
    }

    public static void main(String[] args) throws Exception {
        Tr.use(new Tr.Source() {
            public Locale locale() { return Locale.ROOT; }
            public String text(int id, boolean english) { return id == R.string.episode_code ? "S%s E%s" : "?"; } public String plural(int id, int n, boolean english) { return "?"; }
        });
        // the cards, one by one
        eq("movie tt5 null 1800/6000 0", as(film(5, 30)), "a film, half an hour in");
        eq("movie tt5 null 1800/6000 0", as(card("x", "tmdb:77", "movie/tmdb%3A77/tt5?autoPlay=true", 30, 100)), "a TMDB number on the row, the IMDb one in the link");
        eq("movie tt5 null 1800/6000 0", as(card("x", "tt5", "movie/tt5", 30, 100)), "a link without the last part");
        eq("movie movie77 null 1800/6000 0", as(card("x", "tmdb:77", "movie/tmdb:77/tmdb:77", 30, 100)), "only a TMDB number: a film's");
        eq("series tv77 null 1800/6000 0", as(card("x", "tmdb:77", "series/tmdb:77/", 30, 100)), "a series'");
        eq("series - null 1800/6000 0", as(card("x", "kitsu:77", "series/kitsu%3A77/kitsu%3A77", 30, 100)), "a number Vesper doesn't know: found by name");
        eq("series tt6 " + ep(1, 3) + " 1200/3000 0", as(show(6, 3, 20)), "an episode");
        eq("series tt6 " + ep(2, 4) + "  Four 1200/3000 0", as(card("x", "tt6", "series/tt6/tt6%3A2%3A4", 20, 50, "episode_title", "Four")), "which one, from the link when the row doesn't say");
        eq("series tt6 " + ep(1, 4) + " 0/0 1", as(show(6, 4, NEXT)), "one thousandth of a second: the next episode, not started");
        eq("", as(film(5, NEXT)), "a film that says so isn't started");
        eq("", as(film(5, 0)), "no position: not started");
        eq("", as(show(6, 4, 0)), "an episode without one neither");
        eq("movie tt5 null 5640/6000 0", as(film(5, 94)), "94% is still to finish");
        eq("", as(film(5, 95)), "95% is finished");
        eq("", as(show(6, 4, 49)), "an episode too");
        eq("movie tt5 null 1800/0 0", as(card("x", "tt5", "movie/tt5/tt5", 30, 0)), "a length that isn't known");
        eq("", as(card("x", "ch1", "tv/ch1/ch1", 30, 100)), "Live TV stays out");
        eq("", as(card("x", "ch1", "channel/ch1/ch1", 30, 100)), "a channel too");
        eq("", as(card("x", "tt5", "movie/tt5/tt5", 30, 100, "live", 1)), "and what says it's live");
        eq("movie tt5 null 1800/6000 0", as(card("x", "tt5", null, 30, 100)), "no link: its own number and kind");
        eq("", as(card("x", "tt5", null, 30, 100, "type", 4)), "no link and no film or series");
        eq("movie tt5 null 1800/6000 0", as(card("x", "tt5", null, 30, 100, "internal_provider_id", "tmdb:77", "intent_uri", "intent:///detail/movie/tt5/tt5#Intent;scheme=stremio;package=com.stremio.one;end")), "the link as Android writes it out");
        eq("", as(card("x", "tt5", "movie/tt5/tt5", 30, 100, "package_name", "app.other")), "a card that isn't Stremio's");

        // its pictures: the poster stands, so the wide one is used where there is one
        home("A");
        put(film(1, 30), card("f2", "tt2", "movie/tt2/tt2", 30, 100, "thumbnail_uri", "https://wide.example/2"));
        settled();
        eq("[https://images.metahub.space/background/medium/tt1/img, https://p.example/f1]", Arrays.toString(HomeActivity.cardPictures(item("f1"))), "only a poster: a wide one from its number, else the poster");
        eq("[https://wide.example/2, null]", Arrays.toString(HomeActivity.cardPictures(item("f2"))), "Stremio's own wide one");
        eq("https://wide.example/2 https://p.example/f2", item("f2").art() + " " + item("f2").tileArt(), "behind Home the wide one, on a poster tile the poster");
        eq(true, Nuvio.Resume.useOwnLink(item("f1").watchNext, item("f1").positionMs, item("f1").intentUri), "it opens by Stremio's own link");

        // the same film under two numbers
        home("A");
        put(card("f1", "tt1", "movie/tt1/tt1", 30, 100), film(2, 30), card("f one", "tmdb:9", "movie/tmdb%3A9/tt1", 60, 100));
        eq("f1 f2", settled(), "once, the first in the row");
        row.get(2).put("last_playback_position_millis", 70 * MIN);
        eq("f one f2", see(), "watched on under the other: that one, and in front");
        row.get(2).put("last_playback_position_millis", 99 * MIN);
        eq("f2", see(), "finished there: the old one doesn't come back");
        row.remove(2);
        eq("f2", settled(), "nor when Stremio takes the finished one out");
        restart();
        eq("f2", see(), "nor after a start");
        pause();
        row.get(0).put("last_playback_position_millis", 31 * MIN);
        eq("f1 f2", see(), "watched again there: it's back");
        home("A");
        put(card("f one", "tmdb:9", "movie/tmdb%3A9/tt1", 99, 100), film(1, 30), film(2, 30));
        eq("f2", settled(), "on the first look, with no times: the one in front counts, finished or not");
        home("A");
        put(card("s one", "tmdb:9", "series/tmdb%3A9/tt1%3A1%3A1", 40, 50), card("s1", "tt1", "series/tt1/tt1%3A1%3A1", 30, 50), film(2, 30)); settled();
        row.get(0).put("intent_uri", "stremio:///detail/series/tmdb%3A9/tt1%3A1%3A2"); see();
        row.remove(0);
        eq("f2", settled(), "a series too");
        pause();
        put(film(2, 30), card("s1", "tt1", "series/tt1/tt1%3A1%3A2", 40, 50));
        eq("s1 f2", see(), "until it's at another episode");
        home("A");
        put(film(1, 30), film(2, 30)); settled();
        c.getSharedPreferences("stremio_row", 0).edit().putString("notes", "1\nmovie tt1|0|1|tt1@1800000\nmovie tt2|0|1|tt2@1800000\nmovie|9|0|x\nx|9|0|tt1\ny|9|0|tt2@5\nmovie q|9|0|@5").apply(); restart();
        eq("f1 f2", see(), "notes that say nothing change nothing");
        home("A");
        put(card("Fargo", "tt1", "movie/tt1/tt1", 30, 100), card("Fargo (series)", "tt2", "series/tt2/tt2%3A1%3A1", 30, 50));
        eq("Fargo Fargo (series)", settled(), "a film and a series are two");
        home("A");
        put(card("Nine", "tmdb:9", "movie/tmdb%3A9/tmdb%3A9", 30, 100), card("Nine lives", "tmdb:9", "series/tmdb%3A9/tmdb%3A9%3A1%3A1", 30, 50));
        eq("Nine Nine lives", settled(), "also under one number: TMDB counts them apart");

        // the first look: nobody gets everything, and no time
        home("AB");
        watching.add(nuvio(NUVIO, "n1", 60));
        put(film(1, 30), film(2, 30), show(3, 1, 10), film(4, 30), film(5, 99));
        eq("n1", see(), "a whole list arrives: not until it has been the same for a moment");
        eq(true, read().again, "so Home looks again");
        up += StremioRow.WAIT - 1;
        eq("n1", see(), "nor just before that");
        up += 1;
        eq("n1 f1 f2 s3 f4", see(), "after what has a time, in Stremio's order");
        eq(false, read().again, "and it's quiet");
        eq("n1 f1 f2 s3 f4", seeAs("B").equals("n1 f1 f2 s3 f4") ? seeAs("A") : "", "B sees them too");
        eq("", owners(), "nobody's");
        // then something new, and something watched on
        on("B");
        put(film(6, 5), film(1, 30), film(2, 30), show(3, 1, 10), film(4, 30), film(5, 99));
        eq("n1 f1 f2 s3 f4", see(), "a new one: more could come with it");
        eq(true, read().again, "so Home looks again");
        later();
        eq("f6 n1 f1 f2 s3 f4", see(), "it's the only one, with B on: in front");
        eq("n1 f1 f2 s3 f4", seeAs("A"), "B's, not A's");
        on("B");
        put(show(3, 2, 5), film(6, 5), film(1, 30), film(2, 30), film(4, 30), film(5, 99));
        eq("s3 f6 n1 f1 f2 f4", see(), "another episode: in front");
        eq("s3 n1 f1 f2 f4", seeAs("A"), "and still everyone's");

        // the first look ever, on a TV where Vesper knows no titles yet
        home("AB");
        put(film(1, 30), film(2, 30)); watching.add(nuvio(NUVIO, "n1", 60));
        settled();
        eq("", owners(), "nothing is given to anyone, not Nuvio's either");
        watching.add(nuvio(NUVIO, "n2", 1));
        see();
        eq("n1 f1 f2", seeAs("B"), "what's new after that is A's");
        // one film in an empty row, then more
        home("AB");
        eq("", settled(), "an empty row");
        put(film(1, 30));
        eq("", see(), "the first film ever: it could be a list that's just starting to arrive");
        put(film(1, 30), film(2, 30), film(3, 30), film(4, 30), film(5, 30));
        see(); later();
        eq("f1 f2 f3 f4 f5", see(), "there it is");
        eq("", owners(), "nobody's");
        // a backup put back: Vesper knows no titles any more, Stremio's notes are still there
        watching.add(nuvio(NUVIO, "n1", 60)); see();
        U.prefs(c).edit().remove(U.P_CW_SEEN).remove(U.P_CW_OWNERS).apply();
        see();
        eq("", owners(), "the first look after that gives nobody anything, not Nuvio's title either");
        watching.clear(); see();
        // someone else's list: another Stremio account
        put(); settled();
        put(film(11, 30), film(12, 30), film(13, 30), film(14, 30));
        eq("", see(), "another account's list waits too");
        later();
        eq("f11 f12 f13 f14", see(), "and is nobody's");
        eq("", owners(), "again");
        put(film(15, 30), film(16, 30), film(17, 30), film(11, 30), film(12, 30), film(13, 30), film(14, 30));
        eq("f15 f16 f17 f11 f12 f13 f14", settled(), "three at once can be an evening");
        eq(3, owners().split("f1[567]").length - 1, "and are theirs who's on");

        // an empty row, for longer; then a list that comes one by one
        home("AB");
        put(film(1, 30), film(2, 30)); settled();
        put(); eq("", settled(), "emptied, and it stays so");
        put(film(11, 30));
        eq("", see(), "one title: the first of more?");
        put(film(11, 30), film(12, 30), film(13, 30), film(14, 30), film(15, 30));
        see(); later();
        eq("f11 f12 f13 f14 f15", seeAs("B"), "yes, so B sees them all");
        eq("", owners(), "and nobody got the first one");

        // someone else comes on while the row isn't quiet yet
        home("ABC");
        watching.add(nuvio(NUVIO, "n1", 60));
        put(film(1, 30), film(2, 30)); settled();
        put(film(6, 5), film(1, 30), film(2, 30));
        see(); on("B"); see(); later();
        eq("n1 f1 f2", see(), "started with A on: not B's");
        eq("f6 n1 f1 f2", seeAs("A"), "but A's");
        put(film(7, 5), film(6, 5), film(1, 30), film(2, 30));
        see(); later(); on("B");
        eq("n1 f1 f2", see(), "also when the wait ends with the switch");
        eq("f7 f6 n1 f1 f2", seeAs("A"), "A's again");
        put(film(9, 5), film(7, 5), film(6, 5), film(1, 30), film(2, 30)); see(); on("B");
        put(); see();
        put(film(9, 5), film(7, 5), film(6, 5), film(1, 30), film(2, 30)); see(); later();
        eq("n1 f1 f2", see(), "with the row empty in between: still not B's");
        eq("f9 f7 f6 n1 f1 f2", seeAs("A"), "but A's");
        put(film(7, 5), film(6, 5), film(1, 30), film(2, 30)); settled();
        put(film(12, 5), film(7, 5), film(6, 5), film(1, 30), film(2, 30)); see(); on("B");
        put(film(7, 5), film(6, 5), film(1, 30), film(2, 30));
        eq("n1 f1 f2", see(), "only the new one away again");
        eq(true, read().again, "that's no quiet row either");
        put(film(12, 5), film(7, 5), film(6, 5), film(1, 30), film(2, 30)); see(); later();
        eq("n1 f1 f2", see(), "and back: not B's");
        eq("f12 f7 f6 n1 f1 f2", seeAs("A"), "A's");
        put(film(7, 5), film(6, 5), film(1, 30), film(2, 30)); settled();
        eq(false, read().again, "away for good: quiet");
        // C leaves before the row is quiet, and D gets C's number
        on("C"); put(film(10, 5), film(7, 5), film(6, 5), film(1, 30), film(2, 30));
        see(); on("A"); Profiles.delete(c, ids.get("C"));
        String d = Profiles.add(c, "D", 0, "").id;
        eq(ids.get("C"), d, "the number is given again"); later();
        eq("f10 f7 f6 n1 f1 f2", see(), "A is on: A's");
        on("A"); ids.put("C", d);
        // the same when only Settings has read it, and the row is being filled again
        put(film(7, 5), film(6, 5), film(1, 30), film(2, 30)); settled(); on("C");
        put(film(13, 5), film(7, 5), film(6, 5), film(1, 30), film(2, 30));
        StremioRow.load(c, true); later(); StremioRow.load(c, true);
        on("A"); Profiles.delete(c, d); eq(d, Profiles.add(c, "E", 0, "").id, "the number once more"); put(film(13, 5));
        eq("f13 f7 f6 n1 f1 f2", see(), "A is on: A's too");
        put(film(7, 5), film(6, 5), film(1, 30), film(2, 30)); settled();
        on("C"); put(film(8, 5), film(7, 5), film(6, 5), film(1, 30), film(2, 30));
        see(); on("A"); Profiles.delete(c, ids.get("C")); later();
        eq("f8 f7 f6 n1 f1 f2", see(), "someone who's gone from Vesper since: it's whose turn it is");
        // or leaves while Home is still reading
        home("AB");
        put(film(1, 30), film(2, 30)); settled(); on("B");
        put(film(3, 5), film(1, 30), film(2, 30)); see(); later();
        Nuvio.Result half = Nuvio.load(c, U.nuvioPkg(c), true);
        on("A"); Profiles.delete(c, ids.get("B"));
        Profiles.add(c, "C", 0, ""); Profiles.add(c, "D", 0, "");
        for (Nuvio.Item it : half.continueWatching) if ("f3".equals(it.title)) it.by = "p9";
        Profiles.assignNew(c, half.continueWatching);
        eq("f3 f1 f2", see(), "never someone who isn't there");
        home("AB");
        put(film(1, 30)); settled(); on("B");
        U.prefs(c).edit().remove(U.P_CW_SEEN).remove(U.P_CW_OWNERS).apply();
        watching.add(nuvio(NUVIO, "n1", 60));
        put(film(3, 5), film(1, 30)); StremioRow.load(c, true); on("A"); later(); see();
        eq("", owners(), "on the very first look nobody gets anything, not by this either");

        home("AB");
        put(film(1, 30), film(2, 30)); settled(); on("B");
        put(film(3, 5), film(1, 30), film(2, 30)); see(); on("A"); LastLists.clear(c); later();
        eq("f3 f1 f2", see(), "a backup put back: the people can be others");
        home("A");
        put(film(1, 30), film(2, 30)); settled();
        put(film(3, 5), film(1, 30), film(2, 31)); see();
        put(film(3, 5), film(1, 30), film(2, 30)); see(); later();
        eq("f3 f1 f2", see(), "back to where it was before the row was quiet: nothing changed");

        // Where your titles come from, in Settings: Fill in from other apps off, and on again (seen on a pretend TV: "0 titles")
        home("A"); watching.add(nuvio(NUVIO, "n1", 60)); put(film(1, 30), film(2, 30)); settled(); see();
        eq("com.nuvio.tv 1, com.stremio.one 2", counts(true), "both");
        U.prefs(c).edit().putBoolean(U.P_HERO_FILL, false).apply(); eq("com.nuvio.tv 1", counts(false), "off: Stremio is out");
        U.prefs(c).edit().putBoolean(U.P_HERO_FILL, true).apply(); eq("com.nuvio.tv 1, com.stremio.one 2", counts(true), "on again: its number at once, though Home still waits");
        eq(true, Nuvio.load(c, U.nuvioPkg(c), true).again, "it does"); later(); eq("com.nuvio.tv 1, com.stremio.one 2", counts(true), "and then it's the same"); eq(false, Nuvio.load(c, U.nuvioPkg(c), true).again, "for good");

        // Stremio empties its row and fills it again
        home("AB");
        put(film(1, 30), film(2, 30), film(3, 30), film(4, 30), film(5, 30));
        settled(); hide("f2");
        eq("f1 f3 f4 f5", see(), "one taken off");
        put();
        eq("f1 f3 f4 f5", see(), "empty for a moment: nothing disappears");
        eq(true, read().again, "Home looks again");
        up += StremioRow.WAIT - 1;
        put(film(1, 40), film(2, 30));
        eq("f1 f3 f4 f5", see(), "half filled: still");
        up += StremioRow.WAIT - 1;
        eq("f1 f3 f4 f5", see(), "it changed, so the moment starts over");
        eq(30 * MIN, item("f1").positionMs, "as it was");
        put(film(1, 40), film(2, 30), film(3, 30), film(4, 30), film(5, 30));
        eq("f1 f3 f4 f5", see(), "whole again: the removed one stays removed");
        eq(40 * MIN, item("f1").positionMs, "and what was watched on is");
        eq(false, read().again, "nothing to wait for");
        eq("", owners(), "nothing counted as new");
        put(film(1, 40));
        see(); later();
        eq("f1", see(), "gone for longer: finished, or taken off in Stremio");
        put(film(1, 40), film(2, 30), film(3, 30));
        eq("f1 f3", see(), "back later: not new, and still removed");
        eq("", owners(), "nor anyone's");
        put(film(2, 31), film(1, 40), film(3, 30));
        eq("f2 f1 f3", see(), "watched on: it's back");
        pause(); hide("f2"); pause();
        eq("f1 f3", see(), "and taken off again: it stays off");
        put(); settled();
        eq("", see(), "all finished");
        // the same with Vesper just started
        home("AB");
        put(film(1, 30), film(2, 30), film(3, 30), film(4, 30), film(5, 30));
        settled(); hide("f2"); restart();
        put(film(3, 30), film(2, 30), film(9, 30));
        eq("f3", see(), "just started, half filled: what's there and known");
        put(film(9, 30), film(1, 30), film(2, 30), film(3, 30), film(4, 30), film(5, 30));
        eq("f1 f3 f4 f5", see(), "then all of it, still without the removed one");
        later();
        eq("f9 f1 f3 f4 f5", see(), "and the new one a moment later");
        restart();
        eq("f9 f1 f3 f4 f5", see(), "and at once after a start with nothing changed");

        // taken off just after coming back from Stremio, which writes its row a moment later
        home("A");
        put(film(1, 30), film(2, 30)); settled();
        StremioRow.homeSince = System.currentTimeMillis(); pause();
        hide("f1"); pause();
        put(film(1, 35), film(2, 30));
        eq("f2", see(), "what was watched before you came back stays off");
        StremioRow.homeSince = System.currentTimeMillis();
        put(film(1, 45), film(2, 30));
        eq("f1 f2", see(), "watched after that: back");
        put(film(2, 60), film(1, 45));
        eq("f2 f1", see(), "another one in the same visit");
        put(film(1, 46), film(2, 61));
        eq("f1 f2", see(), "two at once: Stremio's order");
        // the same while something else in the row is new: what was watched further is from when it was seen
        put(film(3, 5), film(1, 47), film(2, 61));
        eq("f1 f2", see(), "a new one, and one watched further: a moment"); pause();
        hide("f1"); pause();
        StremioRow.homeSince = System.currentTimeMillis(); pause(); later();
        eq("f3 f2", see(), "taken off, away and back: it stays off");
        put(film(3, 5), film(1, 48), film(2, 61));
        eq("f1 f3 f2", see(), "until it's watched again");
        put(film(4, 5), film(3, 5), film(1, 49), film(2, 61)); see(); pause();
        hide("f1"); pause();
        put(); see();
        StremioRow.homeSince = System.currentTimeMillis(); pause();
        put(film(4, 5), film(3, 5), film(1, 49), film(2, 61)); see(); later();
        eq("f4 f3 f2", see(), "also with the row empty in between");
        put(film(5, 5), film(4, 5), film(3, 5), film(1, 49), film(2, 62)); see(); pause();
        hide("f2"); pause();
        StremioRow.homeSince = System.currentTimeMillis();
        put(film(5, 5), film(4, 5), film(3, 5), film(1, 49), film(2, 63)); see(); later();
        eq(true, see().startsWith("f2 "), "watched further meanwhile: that counts, from then");
        put(film(3, 5), film(1, 49), film(2, 63)); settled();
        StremioRow.homeSince = 0; pause();
        put(film(1, 50), film(2, 60), film(3, 5));
        eq("f1 f2 f3", see(), "with Home away: now");

        // one you took off comes in under another number too
        home("A");
        put(film(1, 30), film(2, 30)); settled(); hide("f1"); pause();
        put(film(1, 30), film(2, 30), card("f one", "tmdb:9", "movie/tmdb%3A9/tt1", 30, 100));
        eq("f2", settled(), "no further than it was: it stays off");
        put(film(1, 30), film(2, 30), card("f one", "tmdb:9", "movie/tmdb%3A9/tt1", 31, 100));
        eq("f one f2", see(), "watched on: it's back");
        home("A");
        put(film(1, 30), film(2, 30)); settled(); hide("f1"); pause();
        put(card("f1", "tmdb:9", "movie/tmdb%3A9/tt1", 30, 100), film(2, 30));
        eq("f2", settled(), "under the other number only: it stays off too");
        put(card("f four", "tt4", null, 30, 100), film(2, 30)); settled(); pause();
        put(card("f five", "tt5", null, 30, 100), card("f four", "tt4", null, 30, 100), film(2, 30));
        eq("f five f four f2", settled(), "two films without a link, as far as each other");
        eq(true, item("f five").engaged > item("f four").engaged, "are two");

        // next to other apps, by when
        home("A");
        put(film(1, 30), film(2, 30)); settled();
        watching.add(nuvio(OTHER, "j1", 5)); watching.add(nuvio(NUVIO, "n1", 60));
        eq("j1 n1 f1 f2", see(), "what has a time first");
        put(film(2, 31), film(1, 30));
        eq("f2 j1 n1 f1", see(), "watched just now: in front of all");
        watching.add(nuvio(NUVIO, "f1", 90));
        eq("f2 j1 n1 f1", see(), "a film that's in Nuvio too: once");

        // who says so: the player, the switch, the ticks
        home("A");
        put(film(1, 30)); settled();
        set(U.P_HERO_FILL, false);
        eq("", see(), "Fill in from other apps off");
        eq("{}", notes(), "and what was noted is forgotten");
        eq(false, StremioRow.on(), "a row that comes or goes is no news");
        set(U.P_HERO_FILL, true);
        eq("f1", settled(), "on again");
        eq(true, StremioRow.on(), "now it is");
        set(U.P_PLAYER_PKG, S); set(U.P_HERO_FILL, false);
        eq("f1", see(), "Stremio is your player: also with it off");
        watching.add(nuvio(OTHER, "j1", 5));
        eq("f1", see(), "the others stay out");
        set(U.P_FILL_OFF, S);
        eq("", see(), "but not when you ticked it off");
        set(U.P_HERO_FILL, true);
        eq("j1", see(), "nor with the others on");
        eq("{}", notes(), "nothing noted");
        set(U.P_FILL_OFF, "");
        eq("j1 f1", settled(), "ticked again");
        eq("[" + S + ", " + OTHER + "]", "" + Nuvio.otherApps(c), "it's in the list of apps that fill in");
        eq("{" + S + "=1, " + OTHER + "=1}", "" + Nuvio.counts(c), "and in a bug report's number");
        String was = notes();
        Nuvio.otherApps(c); Nuvio.counts(c);
        eq(was, notes(), "asking that notes nothing");
        put(film(1, 99));
        eq("[" + OTHER + "]", "" + Nuvio.otherApps(c), "nothing to carry on with: not in that list");

        // Recently opened makes way once Stremio has shared something
        home("A");
        set(U.P_PLAYER_PKG, S);
        eq(false, shared(), "an empty row says nothing yet");
        see();
        eq(false, shared(), "still");
        put(film(1, 99)); settled();
        eq(true, shared(), "a finished film says so too");
        eq("", see(), "though there's nothing to carry on with");

        // a TV without the row, without access, or that can't say
        home("A");
        watching.add(nuvio(NUVIO, "n1", 60));
        rowThere = false; put(film(1, 30));
        eq("n1", settled(), "no row: as it always was");
        rowThere = true; settled();
        eq("n1 f1", see(), "it's there");
        was = notes();
        c.access = -1;
        eq("n1", see(), "access taken back");
        eq("[" + "]", "" + Nuvio.otherApps(c).stream().filter(p -> p.equals(S)).collect(java.util.stream.Collectors.toList()), "nor in Settings");
        c.access = 0;
        eq(was, notes(), "what was noted stays");
        broken = true;
        eq("n1 f1", see(), "it can't be read just now: what was there stays");
        broken = false; silent = true;
        eq("n1 f1", see(), "or there's no answer");
        later();
        eq("n1 f1", see(), "however long");
        silent = false; broken = true; see(); later();
        eq("n1 f1", see(), "the same for the first");
        broken = false; put(film(2, 30), film(1, 30)); see(); later();
        broken = true;
        eq("n1 f1", see(), "no answer just when Home looks again");
        eq(true, read().again, "so it looks once more");
        broken = false;
        eq("f2 n1 f1", see(), "there it is");
        put(film(1, 30)); settled();
        silent = false; restart(); broken = true;
        eq("n1", see(), "and nothing when Vesper just started");
        broken = false;
        eq("n1 f1", see(), "read again");
        c.pm.has.remove(S);
        eq("n1", see(), "Stremio removed: gone at once");
        eq("{}", notes(), "the notes too");

        // the notes: by number, in their own file, never too many
        home("AB");
        put(film(1, 30), card("A | B\nc", null, null, 30, 100)); settled();
        eq(true, notes().contains("tt1@") && !notes().contains("f1"), "by its number, no name");
        eq(2, StremioRow.parse(StremioRow.format(StremioRow.parse((String) c.getSharedPreferences("stremio_row", 0).getAll().get("notes")))).notes.size(), "what's noted reads back whole");
        for (Map.Entry<String, SharedPreferences> f : c.files.entrySet()) if (!f.getKey().equals("stremio_row")) eq(false, ("" + f.getValue().getAll()).contains("tt1@"), "not in " + f.getKey());
        eq(1, StremioRow.parse("1\nmovie tt1|5|1|x").notes.size(), "a whole one");
        eq(0, StremioRow.parse("1\nmovie tt1|5|1|x\nmovie tt2|5|1").notes.size(), "half a file: as if it's the first look");
        eq(0, StremioRow.parse("2\nmovie tt1|5|1|x").notes.size(), "nor one of another kind");
        home("A");
        for (int k = 0; k < 40; k++) { put(film(100 + 3 * k, 5), film(101 + 3 * k, 5), film(102 + 3 * k, 5)); settled(); }
        eq(StremioRow.GONE + 3, StremioRow.parse((String) c.getSharedPreferences("stremio_row", 0).getAll().get("notes")).notes.size(), "a hundred that are gone, and what's there");
        eq(false, notes().contains("tt100@"), "the oldest first");

        System.out.println("PASS: what you're watching in Stremio (" + n + " checks)");
    }
    static boolean shared() { return Apps.fillOff(U.prefs(c).getString(U.P_CW_SHARED, "")).contains(S); }
    static String ep(int s, int e) { return "S" + s + " E" + e; }
}
"""

java = os.environ.get("JAVA_HOME")
tool = lambda name: os.path.join(java, "bin", name) if java else shutil.which(name)
with tempfile.TemporaryDirectory() as d:
    fakes, own = Path(d) / "fakes", Path(d) / "own"
    fakes.mkdir()
    own.mkdir()
    # the app's files as they are now, against the real Android; the stand-ins take over only when it runs
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-cp", f"{classes}:{jar}", "-d", str(own)]
                   + [str(src / f) for f in ("StremioRow.java", "Nuvio.java", "Profiles.java", "LastLists.java", "HomeActivity.java")], check=True, capture_output=True)
    for name, text in FAKE.items():
        (fakes / "src" / name).parent.mkdir(parents=True, exist_ok=True)
        (fakes / "src" / name).write_text(text, encoding="utf-8")
    (fakes / "src/Probe.java").write_text(PROBE, encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-cp", f"{own}:{classes}:{jar}", "-d", str(fakes)]
                   + [str(fakes / "src" / n) for n in FAKE] + [str(fakes / "src/Probe.java")], check=True)
    sys.exit(subprocess.run([tool("java"), "-cp", f"{fakes}:{own}:{classes}:{jar}", "com.vesper.home.Probe"]).returncode)
