package com.vesper.home;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Everyone's last Continue watching list (1.10). A Nuvio app puts one person's list on the TV, the one watching in it
 * last, so after a switch in Vesper the row stayed empty until the other had opened Nuvio. Vesper keeps what each
 * person's row was, at most {@link #MAX} titles, and adds those while the list on the TV is someone else's.
 *
 * It also keeps who opened each Nuvio app last: opened by someone else, it starts fresh, and asks who's watching. And
 * which title's page Vesper opened in it, with two people or one.
 *
 * In a file of its own on this TV: never in a backup, a log or a bug report. Only with two people or more, and only for
 * the titles of the Nuvio app in use; other apps' stay as they are.
 */
final class LastLists {
    static final int MAX = 12;
    /** Your own list with no more than this, and then empty: all finished. With more, Nuvio may just be busy. */
    static final int FEW = 2;
    private static final String FILE = "last_lists", LIST = "list:", BY = "by:";
    /** The title's page Vesper opened last in a Nuvio app; the same once you left it open; and the app Vesper opened last. */
    private static final String PAGE = "page:", OPEN = "open:", LAST = "last_app";

    private LastLists() {}

    /** What's kept for one Nuvio app. */
    static final class State {
        /** The titles on the TV at the last look that found any ({@link Profiles.CwOwners#titleKey}), with when each was last watched. */
        final Map<String, Long> last = new LinkedHashMap<>();
        /** Whose list that was, as far as Vesper can tell, and who was on in Vesper at the last look. */
        String of, by;
        final Map<String, List<Nuvio.Item>> kept = new LinkedHashMap<>();

        List<Nuvio.Item> kept(String id) {
            List<Nuvio.Item> l = kept.get(id);
            return l == null ? new ArrayList<Nuvio.Item>() : l;
        }
    }

    // ---------------------------------------------------------------- the rule (pure)

    /**
     * One look at {@code list}, the Nuvio titles on the TV now, with {@code me} on in Vesper. Returns me's Nuvio titles,
     * with others' still among them ({@link Profiles#filterCwForActive} takes those out), and keeps them in {@code s}.
     *
     * To Vesper, someone else's list and a list you finished look the same: your titles are gone. So: with half of last
     * time's titles still there it's the same list, and what's gone is finished. It's the list of the person who has most
     * of its titles, asked again whenever it changed. Yours: it's shown as it is, and kept. Someone else's: yours in it, plus
     * the ones kept. A title someone gave you ({@link #give}) is in their Nuvio, not in yours: your own list doesn't end it.
     */
    static List<Nuvio.Item> look(State s, List<Nuvio.Item> list, Map<String, Profiles.CwOwners.Entry> owners, String me, Map<String, Long> hidden) {
        final String before = s.by;
        s.by = me;
        if (list.isEmpty()) {
            List<Nuvio.Item> mine = s.kept(me);
            if (me.equals(s.of) && s.last.size() <= FEW) for (int i = mine.size() - 1; i >= 0; i--) if (!mine.get(i).given) mine.remove(i);
            return mine;
        }
        Map<String, Nuvio.Item> here = new LinkedHashMap<>();
        Map<String, Long> now = new LinkedHashMap<>();
        for (Nuvio.Item it : list) {
            here.put(Profiles.cwTitleKey(it), it);
            now.put(Profiles.cwTitleKey(it), it.engaged);
        }
        int stayed = 0;
        for (String k : s.last.keySet()) if (here.containsKey(k)) stayed++;
        if (!s.last.isEmpty() && stayed * 2 >= s.last.size()) {
            for (String k : s.last.keySet()) {
                if (here.containsKey(k)) continue;
                boolean one = onlyOne(owners.get(k)); // two people's, or everyone's: only this list's owner has finished it
                for (Map.Entry<String, List<Nuvio.Item>> e : s.kept.entrySet()) if (one || e.getKey().equals(s.of)) take(e.getValue(), k);
            }
        }
        if (s.of == null || !now.equals(s.last)) s.of = whose(here.keySet(), owners, me, s.of); // the same list is still the same person's
        List<Nuvio.Item> row = new ArrayList<>(), keep = new ArrayList<>();
        final boolean mine = me.equals(s.of);
        for (Map.Entry<String, Nuvio.Item> e : here.entrySet()) {
            String k = e.getKey();
            Nuvio.Item it = e.getValue();
            Profiles.CwOwners.Entry who = owners.get(k);
            Nuvio.Item own = mine ? null : find(s.kept(me), k);
            it.given = own != null && own.given;
            if (!mine && who != null && !onlyOne(who) && isOf(who, me)) { // you both watch it: your own place counts
                Long then = s.last.get(k);
                boolean watchedNow = me.equals(before) && then != null && it.engaged > then; // with you on: that was you
                if (own != null && !watchedNow) it = own;
            }
            row.add(it);
            if (mine || isOf(who, me)) keep.add(it);
        }
        for (Nuvio.Item own : s.kept(me)) if ((!mine || own.given) && !here.containsKey(Profiles.cwTitleKey(own))) { row.add(own); keep.add(own); }
        HomeActivity.tidyContinue(keep);
        List<Nuvio.Item> kept = new ArrayList<>();
        int shown = 0, away = 0;
        for (Nuvio.Item it : keep) { // hidden ones too, for when you show them again; they don't take the others' places
            if (!Profiles.CwOwners.isVisibleFor(owners, Profiles.cwTitleKey(it), me)) continue;
            if ((HomeActivity.isCwHidden(it, hidden) ? away++ : shown++) < MAX) kept.add(it);
        }
        s.kept.put(me, kept);
        s.last.clear();
        s.last.putAll(now);
        return row;
    }

    /** Whose list this is: of who has most of its titles, counting those of one person only. A tie: {@code me}, else whoever it was. */
    static String whose(Iterable<String> keys, Map<String, Profiles.CwOwners.Entry> owners, String me, String was) {
        Map<String, Integer> n = new LinkedHashMap<>();
        for (String k : keys) {
            Profiles.CwOwners.Entry e = owners.get(k);
            if (!onlyOne(e)) continue;
            String id = e.owners.iterator().next();
            n.put(id, count(n, id) + 1);
        }
        String best = me;
        for (Map.Entry<String, Integer> e : n.entrySet()) if (e.getValue() > count(n, best)) best = e.getKey();
        return !best.equals(me) && was != null && count(n, was) == count(n, best) ? was : best;
    }

    private static int count(Map<String, Integer> n, String id) {
        Integer i = n.get(id);
        return i == null ? 0 : i;
    }

    private static boolean onlyOne(Profiles.CwOwners.Entry e) { return e != null && !e.shared && e.owners.size() == 1; }

    private static boolean isOf(Profiles.CwOwners.Entry e, String id) { return e != null && (e.shared || e.owners.contains(id)); }

    private static Nuvio.Item find(List<Nuvio.Item> list, String key) {
        for (Nuvio.Item it : list) if (Profiles.cwTitleKey(it).equals(key)) return it;
        return null;
    }

    private static void take(List<Nuvio.Item> list, String key) {
        for (int i = list.size() - 1; i >= 0; i--) if (Profiles.cwTitleKey(list.get(i)).equals(key)) list.remove(i);
    }

    // ---------------------------------------------------------------- Home

    /**
     * Continue watching as just read ({@code r}): new titles go to whoever is on, and yours from last time come back in.
     * Returns those, which still have to be looked up. Off the main thread.
     *
     * {@code asOf}: {@link Profiles#revision} from before the TV's list was read. Someone else on since, or a backup put
     * back: this list says nothing about who is on now, and Home reads it again.
     */
    static List<Nuvio.Item> read(Context c, Nuvio.Result r, int asOf) {
        synchronized (Profiles.class) {
            List<Nuvio.Item> all = new ArrayList<>(r.continueWatching), list = new ArrayList<>(), rest = new ArrayList<>(), back = new ArrayList<>();
            if (asOf != Profiles.revision(c)) return back;
            HomeActivity.tidyContinue(all);
            Map<String, Profiles.CwOwners.Entry> owners = Profiles.assignNew(c, all);
            if (!r.read || !Profiles.isMultiProfile(c) || !U.isInstalled(c.getPackageManager(), r.from)) return back;
            for (Nuvio.Item it : r.continueWatching) (r.from.equals(it.pkg) ? list : rest).add(it);
            HomeActivity.tidyContinue(list); // apart from the other apps': the same film in one of those isn't gone from here
            State s = load(c, r.from);
            for (Nuvio.Item it : look(s, list, owners, Profiles.activeId(c), hidden(c))) {
                rest.add(it);
                if (!list.contains(it)) back.add(it);
            }
            save(c, r.from, s);
            r.continueWatching.clear();
            r.continueWatching.addAll(rest);
            return back;
        }
    }

    /** Right after a switch, before the TV's list is read again: the new person's own titles, not the last one's. */
    static void atSwitch(Context c, Nuvio.Result r) {
        if (r == null) return;
        synchronized (Profiles.class) {
            NuvioConnect.out(r);
            List<Nuvio.Item> kept = r.from == null ? new ArrayList<Nuvio.Item>() : load(c, r.from).kept(Profiles.activeId(c));
            if (!kept.isEmpty()) for (int i = r.continueWatching.size() - 1; i >= 0; i--) if (r.from.equals(r.continueWatching.get(i).pkg)) r.continueWatching.remove(i);
            r.continueWatching.addAll(kept);
            NuvioConnect.atSwitch(c, r); // for someone who's linked, their own from the account
            Profiles.filterCwForActive(c, r.continueWatching); // as in readContinue
            HomeActivity.tidyContinue(r.continueWatching);
            HomeActivity.filterHiddenCw(r.continueWatching, hidden(c));
        }
    }

    private static Map<String, Long> hidden(Context c) {
        return HomeActivity.parseHiddenCw(U.prefs(c).getString(U.P_CW_HIDDEN, ""));
    }

    /** Hold OK, "Whose is this?": a title goes to {@code id}'s list and leaves the others', or goes to everyone's (null). */
    static void give(Context c, Nuvio.Item it, String id) {
        change(c, it, s -> {
            String k = Profiles.cwTitleKey(it), me = Profiles.activeId(c);
            for (Profiles.Profile p : Profiles.list(c)) {
                List<Nuvio.Item> l = s.kept(p.id);
                Nuvio.Item own = find(l, k);
                if (id != null && !id.equals(p.id)) take(l, k);
                else if (own == null) {
                    it.given = true;
                    l.add(it);
                } else if (!me.equals(p.id)) {
                    own.given = true; // their own place in it stays
                }
                s.kept.put(p.id, l);
            }
        });
    }

    /** "Not mine", for whoever is on. */
    static void drop(Context c, Nuvio.Item it) {
        change(c, it, s -> take(s.kept(Profiles.activeId(c)), Profiles.cwTitleKey(it)));
    }

    private interface Change { void on(State s); }

    private static void change(Context c, Nuvio.Item it, Change what) {
        if (!U.isNuvioPkg(it.pkg)) return;
        State s = load(c, it.pkg);
        what.on(s);
        save(c, it.pkg, s);
    }

    // ---------------------------------------------------------------- who opened Nuvio last

    /** The Nuvio app this opens, by its package or by its screen's name; null when it's another app's. */
    static String nuvioIn(Intent i) {
        String pkg = appIn(i);
        return U.isNuvioPkg(pkg) ? pkg : null;
    }

    static String appIn(Intent i) { return i.getPackage() != null ? i.getPackage() : i.getComponent() != null ? i.getComponent().getPackageName() : null; }

    /**
     * Whether a Nuvio app has to start fresh: someone else opened it last. It then asks who's watching, and opens the
     * title after that; left open in the background it stays on the last person, and what you watch counts for them.
     */
    static boolean fresh(String openedBy, String me, boolean several) { return several && openedBy != null && !openedBy.equals(me); }

    static boolean fresh(Context c, String nuvio) {
        SharedPreferences p = prefs(c);
        return NuvioConnect.fresh(c) || fresh(p.getString(BY + nuvio, p.getString(BY, null)), Profiles.activeId(c), Profiles.isMultiProfile(c));
    }

    /** It opened, for whoever is on; also with one person, who may add someone later. */
    static void openedBy(Context c, String nuvio) {
        NuvioConnect.opened(c);
        String me = Profiles.activeId(c);
        if (!me.equals(prefs(c).getString(BY + nuvio, null))) prefs(c).edit().putString(BY + nuvio, me).apply();
    }

    /** At a switch: a Nuvio app Vesper hasn't opened yet counts as {@code id}'s, who was on until now. */
    static void leaving(Context c, String id) {
        if (!prefs(c).contains(BY)) prefs(c).edit().putString(BY, id).apply();
    }

    // ---------------------------------------------------------------- the title's page that's still open in Nuvio

    /** The link of a title's page in {@code i}; null for anything else: the app itself, or a film's streams. */
    static String page(Intent i) {
        return Intent.ACTION_VIEW.equals(i.getAction()) && i.getData() != null && "nuvio".equals(i.getData().getScheme()) ? i.getData().toString() : null;
    }

    /**
     * Whether Nuvio would show another title than {@code page}: one Vesper opened is still open in it, and a link reuses that
     * page without reading the new title (seen on a Chromecast, 28 Dec 2026; github.com/NuvioMedia/NuvioTV/issues/5519). So it
     * starts fresh. Not after Back, which closes the page, and not for the same title. Out again once Nuvio reads it anew.
     */
    static boolean otherPage(SharedPreferences p, String nuvio, String page) {
        String open = p.getString(OPEN + nuvio, null);
        return page != null && open != null && !open.equals(page);
    }

    /** Vesper opened {@code app}: a title's page in it, or something else ({@code page} null). {@code anew}: with nothing left of before. */
    static void went(SharedPreferences p, String app, String page, boolean anew) {
        if (app == null) return;
        SharedPreferences.Editor ed = p.edit().putString(LAST, app);
        aside(p, ed, app);
        if (anew || page != null) ed.remove(OPEN + app).remove(PAGE + app);
        if (page != null) ed.putString(PAGE + app, page);
        ed.apply();
    }

    /** {@code app} comes over the last one, which stays open behind it, with its page. */
    private static void aside(SharedPreferences p, SharedPreferences.Editor ed, String app) {
        String last = p.getString(LAST, null), page = last == null || last.equals(app) ? null : p.getString(PAGE + last, null);
        if (page != null) ed.putString(OPEN + last, page).remove(PAGE + last);
    }

    /**
     * An app came to the front without Vesper: from the TV's own list of apps, or a player Nuvio opens. The page behind it
     * stays open; a Nuvio that comes back has its page in front again.
     */
    static void front(SharedPreferences p, String app) {
        String last = p.getString(LAST, null), open = p.getString(OPEN + app, null);
        if (app.equals(last) || last == null && open == null) return;
        SharedPreferences.Editor ed = p.edit();
        aside(p, ed, app);
        if (open != null) ed.putString(LAST, app).putString(PAGE + app, open).remove(OPEN + app);
        else ed.remove(LAST);
        ed.apply();
    }

    /** You're back on Home: with the Home button ({@code button}) the page stays open, with Back it's closed. Counts for the last app, once. */
    static void back(SharedPreferences p, boolean button) {
        String app = p.getString(LAST, null);
        if (app == null) return;
        SharedPreferences.Editor ed = p.edit().remove(LAST);
        String page = p.getString(PAGE + app, null);
        if (!button) ed.remove(OPEN + app);
        else if (page != null) ed.putString(OPEN + app, page);
        ed.remove(PAGE + app).apply();
    }

    static void back(Context c, boolean button) { back(prefs(c), button); }

    // ---------------------------------------------------------------- the file

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(FILE, Context.MODE_PRIVATE); }

    /** People switched off, or a backup put back: nothing in here fits any more. */
    static void clear(Context c) {
        StremioRow.forgetWho();
        NuvioConnect.clear(c);
        prefs(c).edit().clear().commit();
    }

    /** Someone is deleted, or new: their number can have been someone else's. */
    static void forget(Context c, String id) {
        StremioRow.forgetWho();
        NuvioConnect.forget(c, id);
        SharedPreferences.Editor ed = prefs(c).edit();
        for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet()) {
            String k = e.getKey();
            if (k.startsWith(LIST)) {
                State s = parse(k.substring(LIST.length()), String.valueOf(e.getValue()));
                s.kept.remove(id);
                if (id.equals(s.of)) s.of = null;
                if (id.equals(s.by)) s.by = null;
                ed.putString(k, format(s));
            } else if (id.equals(e.getValue())) {
                ed.putString(k, ""); // nobody here now: whoever opens Nuvio next is someone else
            }
        }
        ed.apply();
    }

    /** The kept titles' names, so {@link Profiles.CwOwners#capSeen} still knows them. */
    static List<String> keys(Context c) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, ?> e : prefs(c).getAll().entrySet()) {
            if (!e.getKey().startsWith(LIST)) continue;
            for (List<Nuvio.Item> l : parse(e.getKey().substring(LIST.length()), String.valueOf(e.getValue())).kept.values()) {
                for (Nuvio.Item it : l) out.add(Profiles.cwTitleKey(it));
            }
        }
        return out;
    }

    private static State load(Context c, String pkg) { return parse(pkg, prefs(c).getString(LIST + pkg, "")); }

    private static void save(Context c, String pkg, State s) {
        String text = format(s);
        if (!text.equals(prefs(c).getString(LIST + pkg, ""))) prefs(c).edit().putString(LIST + pkg, text).apply();
    }

    /** One line for whose it is, one per title on the TV, one per kept title. */
    static String format(State s) {
        StringBuilder b = new StringBuilder("1|").append(esc(s.of)).append('|').append(esc(s.by));
        for (Map.Entry<String, Long> e : s.last.entrySet()) b.append("\nT|").append(esc(e.getKey())).append('|').append(e.getValue());
        for (Map.Entry<String, List<Nuvio.Item>> e : s.kept.entrySet()) {
            for (Nuvio.Item it : e.getValue()) {
                b.append("\nK|").append(esc(e.getKey()));
                String[] f = {it.title, it.episode, it.numbered ? "1" : "", it.type, "" + it.watchNextType, "" + it.engaged, "" + it.positionMs,
                        "" + it.durationMs, it.shareOnly ? "1" : "", link(it.intentUri), "" + it.tmdbId, it.imdbId, "" + it.matchId, it.matchType,
                        it.guessed ? "1" : "", it.kids ? "1" : "", it.given ? "1" : "", it.year, it.genre, it.rating, it.contentRating, it.desc, it.wide,
                        Watchlist.keepArt(it, it.poster), Watchlist.keepArt(it, it.thumb), Watchlist.keepArt(it, it.logo), it.account == null ? "" : it.account.text(), it.news == 0 ? "" : "" + it.news};
                for (String x : f) b.append('|').append(esc(x));
            }
        }
        return b.toString();
    }

    static State parse(String pkg, String raw) {
        State s = new State();
        if (raw == null || !raw.startsWith("1|")) return s;
        try {
            for (String line : raw.split("\n")) {
                Iterator<String> f = Profiles.Model.splitEscaped(line, '|').iterator();
                String kind = f.next();
                if ("1".equals(kind)) {
                    s.of = text(f);
                    s.by = text(f);
                } else if ("T".equals(kind)) {
                    s.last.put(f.next(), number(f));
                } else if ("K".equals(kind)) {
                    String id = f.next();
                    Nuvio.Item it = new Nuvio.Item();
                    it.pkg = pkg;
                    it.watchNext = true;
                    it.addonArt = true;
                    it.title = f.next();
                    it.episode = text(f);
                    it.numbered = text(f) != null;
                    it.type = text(f);
                    it.watchNextType = (int) number(f);
                    it.engaged = number(f);
                    it.positionMs = number(f);
                    it.durationMs = number(f);
                    it.shareOnly = text(f) != null;
                    it.intentUri = text(f);
                    it.tmdbId = number(f);
                    it.imdbId = text(f);
                    it.matchId = number(f);
                    it.matchType = text(f);
                    it.guessed = text(f) != null;
                    it.kids = text(f) != null;
                    it.given = text(f) != null;
                    it.year = text(f);
                    it.genre = text(f);
                    it.rating = text(f);
                    it.contentRating = text(f);
                    it.desc = text(f);
                    it.wide = text(f);
                    it.poster = text(f);
                    it.thumb = text(f);
                    it.logo = text(f);
                    String account = f.hasNext() ? text(f) : null; // since beta 4; only in the lists NuvioConnect keeps
                    if (account != null) it.account = NuvioConnect.Spot.of(account);
                    String news = f.hasNext() ? text(f) : null; // since 1.10.1
                    if (news != null) it.news = Long.parseLong(news);
                    if (!s.kept.containsKey(id)) s.kept.put(id, new ArrayList<Nuvio.Item>());
                    s.kept.get(id).add(it);
                }
            }
        } catch (RuntimeException e) {
            return new State(); // half a file: as if nothing was kept
        }
        return s;
    }

    /**
     * The link a kept title opens by. Nuvio puts its pictures' links in there too, and an add-on's can hold a key: every
     * link inside that isn't on a public picture host goes. With one in the title's own ids there's nothing to keep.
     */
    static String link(String uri) {
        if (uri == null || !uri.startsWith("intent:")) return uri == null || uri.startsWith("http") ? null : uri;
        int from = uri.indexOf("#Intent;");
        if (from < 0) return null;
        StringBuilder b = new StringBuilder(uri.substring(0, from)).append("#Intent;");
        for (String part : uri.substring(from + 8).split(";")) {
            int eq = part.indexOf('=');
            String value;
            try {
                value = eq < 0 ? "" : java.net.URLDecoder.decode(part.substring(eq + 1), "UTF-8");
            } catch (Exception e) {
                return null;
            }
            if (value.contains("://") && !Addons.publicArt(value)) {
                if (part.startsWith("S.contentId=") || part.startsWith("S.videoId=")) return null;
                continue;
            }
            b.append(part);
            if (!"end".equals(part)) b.append(';');
        }
        return b.toString();
    }

    private static String esc(String s) { return Profiles.Model.esc(s); }

    private static String text(Iterator<String> f) {
        String s = f.next();
        return s.isEmpty() ? null : s;
    }

    private static long number(Iterator<String> f) { return Long.parseLong(f.next()); }
}
