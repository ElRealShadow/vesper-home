package com.vesper.home;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.net.Uri;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Today's games (1.9.3, GitHub #16): the row VesperTV shares with the TV's home screen, as one more list on the Watchlist
 * shelf. Vesper shows its cards as they are: names, scores and pictures come only from there, and a game is never looked
 * up, saved or counted as a film. The format is VesperTV's, agreed in that issue.
 */
final class Games {
    private static final String TAG = "VesperGames";
    /** The row's id (its name is translated). VesperTV's other row, "live", has some of the same games: left alone. */
    static final String ROW = "today";
    static final int MAX = 20;

    /** Whether VesperTV shares the row, as last read: then Settings has the switch. */
    static volatile boolean here;

    static final class Game {
        /** Its own number, the same while the score changes; two games between the same teams have two. */
        final String id;
        final String title, line, art, link;
        /** 0 while it's on, 1 before it, 2 once it's over; and when it starts, "" when not known. */
        final int when;
        final String start;

        Game(String id, String title, String line, String art, String link, int when, String start) {
            this.id = id; this.title = title; this.line = line; this.art = art; this.link = link; this.when = when; this.start = start;
        }

        boolean looksLike(Game o) {
            return title.equals(o.title) && line.equals(o.line) && java.util.Objects.equals(art, o.art) && java.util.Objects.equals(link, o.link);
        }

        /** For a screen reader. */
        String says() { return line.isEmpty() ? title : title + ", " + line; }
    }

    private Games() {}

    /**
     * The games now; none without VesperTV, without its row, or when they aren't {@code wanted} (then only {@link #here}
     * is found out). Null: wanted, but the TV can't say just now, so what's on screen stays. Off the main thread.
     */
    static List<Game> load(Context c, boolean wanted) {
        final List<Game> out = new ArrayList<>();
        if (!U.isInstalled(c.getPackageManager(), U.VESPERTV)) {
            here = false;
            return out;
        }
        Cursor cur = null;
        try {
            long row = -1;
            cur = c.getContentResolver().query(TvContract.Channels.CONTENT_URI, new String[] {TvContract.Channels._ID,
                    TvContract.Channels.COLUMN_PACKAGE_NAME, TvContract.Channels.COLUMN_INTERNAL_PROVIDER_ID}, null, null, null);
            if (cur == null) return wanted ? null : out;
            while (row < 0 && cur.moveToNext()) if (isRow(cur.getString(1), cur.getString(2))) row = cur.getLong(0);
            here = row >= 0;
            if (row < 0 || !wanted) return out;
            cur.close();
            cur = c.getContentResolver().query(TvContract.buildPreviewProgramsUriForChannel(row), Nuvio.CARD, null, null, null);
            if (cur == null) return null;
            while (cur.moveToNext()) {
                Game g = isRow(get(cur, "package_name"), ROW) ? read(cur) : null;
                if (g != null) out.add(g);
            }
            return order(out);
        } catch (Throwable t) { // no access to what apps share, or a TV without such rows
            Log.w(TAG, "games", t);
            return wanted ? null : out;
        } finally {
            if (cur != null) cur.close();
        }
    }

    /** The TV itself notes which app a row is from; an app can't. */
    static boolean isRow(String pkg, String id) { return U.VESPERTV.equals(pkg) && ROW.equals(id); }

    private static Game read(Cursor c) {
        String link = get(c, "intent_uri"), id = get(c, "internal_provider_id"), start = null, state = null;
        try {
            Uri data = link == null ? null : Intent.parseUri(link, Intent.URI_INTENT_SCHEME).getData();
            if (data != null && data.isHierarchical()) {
                if (id == null || id.isEmpty()) id = data.getQueryParameter("k"); // the same number
                start = data.getQueryParameter("start");
                state = data.getQueryParameter("state");
            }
        } catch (Throwable ignored) {
            // no start or state then: its place is among the ones to come
        }
        return game(id, get(c, "title"), get(c, "short_description"), get(c, "poster_art_uri"), link, state, "1".equals(get(c, "live")), start);
    }

    /** One card, or null when it has no number or no name. Pure. */
    static Game game(String id, String title, String line, String art, String link, String state, boolean live, String start) {
        if (id == null || id.isEmpty() || title == null || title.trim().isEmpty()) return null;
        int when = live || "live".equals(state) ? 0 : "final".equals(state) ? 2 : 1;
        return new Game(id, cut(title.trim(), 200), line == null ? "" : cut(line.trim(), 300), picture(art), link, when, start == null ? "" : start);
    }

    private static String cut(String s, int max) { return s.length() <= max ? s : s.substring(0, max); }

    /** VesperTV serves its pictures itself, or gives a logo's web address; anything else isn't opened. Pure. */
    static String picture(String s) {
        return s != null && (s.startsWith("content://" + U.VESPERTV + ".") || s.startsWith("https://") || s.startsWith("http://")) ? s : null;
    }

    /** What's on first, then what's to come by its start (a day without a time after that day's others), then what's over. Pure. */
    static List<Game> order(List<Game> all) {
        List<Game> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Game g : all) if (seen.add(g.id)) out.add(g);
        Collections.sort(out, (a, b) -> a.when != b.when ? Integer.compare(a.when, b.when) : byStart(a).compareTo(byStart(b)));
        return out.size() > MAX ? new ArrayList<>(out.subList(0, MAX)) : out;
    }

    private static String byStart(Game g) { return g.start.isEmpty() ? "~" : g.start.length() <= 10 ? g.start + "T~" : g.start; }

    /** The same games in the same places, whatever their scores. Pure. */
    static boolean sameCards(List<Game> a, List<Game> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!a.get(i).id.equals(b.get(i).id)) return false;
        return true;
    }

    /** The cards of {@code shown} where they are, each with its newest score out of {@code now}. Pure. */
    static List<Game> follow(List<Game> shown, List<Game> now) {
        List<Game> out = new ArrayList<>();
        for (Game g : shown) {
            Game n = find(now, g.id);
            out.add(n != null ? n : g);
        }
        return out;
    }

    static Game find(List<Game> all, String id) {
        for (Game g : all) if (g.id.equals(id)) return g;
        return null;
    }

    /** Starts the card's own link, and only inside VesperTV: it plays the game's channel, or opens its sports page. */
    static boolean open(Context c, Game g) {
        if (g == null || g.link == null) return false;
        try {
            Intent i = Intent.parseUri(g.link, Intent.URI_INTENT_SCHEME);
            ComponentName to = i.getComponent();
            if (to != null && !U.VESPERTV.equals(to.getPackageName())) return false;
            if (Apps.ownPage(i.getAction())) return false; // Apps.start may have a page of Amazon's for it
            i.setSelector(null);
            i.setPackage(U.VESPERTV);
            i.setFlags(i.getFlags() & ~(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION));
            if (!Apps.start(c, i)) return false;
            Apps.noteLaunch(c, U.VESPERTV);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "open", t);
            return false;
        }
    }

    private static String get(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        return i < 0 ? null : c.getString(i);
    }
}
