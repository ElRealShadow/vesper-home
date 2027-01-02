package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * One Watchlist with Nuvio (1.10), for whoever says yes to it: what you save or remove in Vesper is saved or removed in Nuvio
 * too, and the other way round. Two lists that look like one, so nothing that comes in can ever write over what you just saved:
 *
 * Yours is Vesper's own Watchlist as it always was, with what you saved in Vesper, also in a backup. Nuvio's is a copy of what's
 * there, and next to it which of yours went there. That's in the file of {@link NuvioConnect}, for each person, and in no backup.
 * What you see is yours that isn't in Nuvio's yet, then Nuvio's newest ({@link State#with}).
 *
 * Whatever ends it (switched off, another profile in Nuvio or none, a PIN, disconnected, a backup put back) throws all of
 * Nuvio's away; yours stays. Each start has a name of its own, and an answer for another start counts for nothing.
 *
 * A title goes by its IMDb or TMDB number and whether it's a film or a series, never by what it's called. Everything that asks
 * Nuvio comes from {@link NuvioConnect#ONE}; everything that's written down is under the lock of {@link Profiles}.
 */
final class OneList {
    /** In the file of {@link NuvioConnect}: there means it's on. */
    static final String LIST = "list:";
    /** How often a list that changes while it comes in is asked for again. */
    private static final int TRIES = 3;

    /** As long as TMDB may take in one go: a removal waits behind it. */
    private static final class Turn {
        /** For what Home shows; and for the rest of a long list, or who removes a title meanwhile would wait that long each time. */
        private static final long LONG = 15_000, SHORT = 5_000;
        private long since;
        /** It ran out before every title was asked for; TMDB did answer for one. */
        boolean out, got;

        boolean over() { return over(LONG); }

        boolean over(long most) {
            if (since == 0) since = SystemClock.elapsedRealtime(); // from the first title: Nuvio's own time doesn't count
            out |= SystemClock.elapsedRealtime() - since > most;
            return out;
        }
    }

    private OneList() {}

    // ---------------------------------------------------------------- the two lists, and what counts (pure)

    static final class State {
        /** The name of this start. Nuvio gets it too, as who it was that saved something. */
        final String start;
        /** Nuvio's own number for its list when it was read: another one, and something changed. -1: never read. */
        long read = -1;
        /** Nuvio's films and series, newest first. */
        List<NuvioAccount.Saved> there = new ArrayList<>();
        /**
         * Which of yours went there, by {@link NuvioAccount.Saved#key}. True: it was seen there, so when it isn't any more, it was
         * removed there. False: it was sent, and no list came in since; not in the next one, and it's sent again.
         */
        final Map<String, Boolean> went = new LinkedHashMap<>();

        State(String start) { this.start = start; }

        /** Which of Nuvio's this is, under either number; one that's still to watch before one that's over. Null: none. */
        NuvioAccount.Saved find(Nuvio.Item it) {
            Set<String> mine = numbers(it);
            String kind = Watchlist.Ident.kindOf(it);
            NuvioAccount.Saved over = null;
            for (NuvioAccount.Saved t : there) {
                if (!t.type.equals(kind) || !shares(t, mine)) continue;
                if (!t.over) return t;
                over = t;
            }
            return over;
        }

        /** Whether Nuvio has it to watch. */
        boolean has(Nuvio.Item it) {
            NuvioAccount.Saved t = find(it);
            return t != null && !t.over;
        }

        /** How this one of yours is called in {@link #went}; null: it never went. */
        String went(Nuvio.Item it) {
            for (String n : numbers(it)) if (went.containsKey(Watchlist.Ident.kindOf(it) + "|" + n)) return Watchlist.Ident.kindOf(it) + "|" + n;
            return null;
        }

        /** The ones that are shown: still to watch, and as many as a Watchlist has. */
        List<NuvioAccount.Saved> newest() {
            List<NuvioAccount.Saved> out = new ArrayList<>();
            for (NuvioAccount.Saved t : there) if (!t.over && out.size() < Watchlist.MAX) out.add(t);
            return out;
        }

        /** What someone sees who saved {@code own}. Yours goes for as long as Nuvio's has no name yet: TMDB may not know it, or not answer. */
        List<Nuvio.Item> with(List<Nuvio.Item> own) {
            List<Nuvio.Item> out = new ArrayList<>();
            List<NuvioAccount.Saved> top = newest();
            Set<NuvioAccount.Saved> shown = new HashSet<>(top);
            Map<String, Integer> at = new HashMap<>(); // where the first with each number is, to watch: as {@link #find}, for hundreds at once
            for (int i = there.size() - 1; i >= 0; i--) {
                NuvioAccount.Saved t = there.get(i);
                if (t.over) continue;
                at.put(t.type + "|" + t.id, i);
                for (String n : numbers(t.item)) at.put(t.type + "|" + n, i);
            }
            Set<String> had = new HashSet<>(); // one film can be there under both its numbers
            for (Nuvio.Item it : own) {
                int first = there.size();
                for (String n : numbers(it)) first = Math.min(first, at.getOrDefault(Watchlist.Ident.kindOf(it) + "|" + n, first));
                NuvioAccount.Saved t = first == there.size() ? null : there.get(first);
                if (t != null && (t.item != null || !shown.contains(t))) continue;
                out.add(it);
                for (String n : numbers(it)) had.add(Watchlist.Ident.kindOf(it) + n);
            }
            for (NuvioAccount.Saved t : top) {
                if (t.item == null) continue;
                boolean once = had.add(t.type + t.id);
                for (String n : numbers(t.item)) if (!n.equals(t.id)) once &= had.add(t.type + n);
                if (once) out.add(t.item);
            }
            return out;
        }

        /**
         * Nuvio's list as it is now. Takes out of {@code own} what went there and isn't there any more, or was finished or stopped
         * there since. {@link OneList#seen} comes right after.
         */
        void take(List<NuvioAccount.Saved> all, long number, List<Nuvio.Item> own) {
            Map<String, NuvioAccount.Saved> now = new HashMap<>();
            for (NuvioAccount.Saved t : all) now.put(t.key(), t);
            for (NuvioAccount.Saved old : there) if (now.get(old.key()) != null) now.get(old.key()).item = old.item;
            there = all;
            read = number;
            Set<String> still = new HashSet<>();
            for (Iterator<Nuvio.Item> i = own.iterator(); i.hasNext(); ) {
                Nuvio.Item it = i.next();
                String k = went(it);
                if (k == null) continue;
                NuvioAccount.Saved t = now.get(k);
                if (t == null ? went.get(k) : t.over) {
                    NuvioAccount.Saved twin = find(it);
                    if (twin == null || twin.over) i.remove(); // else it's there under its other number too, and that one still is
                    continue;
                }
                still.add(k);
            }
            went.keySet().retainAll(still);
        }

        /**
         * Yours that still has to go there, by what it will be called; what's there already counts as gone. Not in line: what's
         * over there (you want it again, and Nuvio keeps it as it was), and what has no number to go by. {@code asked}: TMDB
         * was, so one that still has no IMDb number goes by TMDB's. {@code later}: not in this round.
         */
        Map<String, Nuvio.Item> line(List<Nuvio.Item> own, Set<String> asked, Set<String> later) {
            Map<String, Nuvio.Item> out = new LinkedHashMap<>();
            for (Nuvio.Item it : own) {
                String k = went(it), kind = Watchlist.Ident.kindOf(it);
                NuvioAccount.Saved t = find(it);
                if (t != null) {
                    if (t.over) continue;
                    if (t.item == null) t.item = it; // as you saved it
                    if (k != null && went.get(k)) continue;
                    if (t.id.startsWith("tt")) it.imdbId = t.id; // the number it has there, or it wouldn't be known by it later
                    else it.tmdbId = Long.parseLong(t.id.substring(5));
                    went.remove(k);
                    went.put(t.key(), true);
                    continue;
                }
                String imdb = null, tmdb = null;
                for (String n : numbers(it)) if (n.startsWith("tt")) imdb = n; else tmdb = n;
                String id = imdb != null ? imdb : asked.contains(kind + "|" + tmdb) ? tmdb : null;
                if (id != null && Collections.disjoint(names(it), later)) out.put(kind + "|" + id, it);
            }
            return out;
        }

        /**
         * What goes out of Nuvio's list with {@code it}: every one that's to watch under a number of it, and what yours went there
         * as. Takes yours out of {@code own}. By its {@code known} numbers. By its name only when one of yours can be it; null when
         * two can, or when each has a number the other hasn't: then it can be another title.
         */
        Set<String> under(Nuvio.Item it, Set<String> known, List<Nuvio.Item> own) {
            Set<String> all = new HashSet<>(), out = new HashSet<>();
            for (String n : known) all.add(name(Watchlist.Ident.kindOf(it), n));
            boolean byNumber = false;
            for (NuvioAccount.Saved t : there) byNumber |= !t.over && !Collections.disjoint(names(t), all);
            for (Nuvio.Item x : own) byNumber |= !Collections.disjoint(names(x), all);
            Nuvio.Item named = null;
            if (!byNumber) for (Nuvio.Item x : own) {
                if (!Watchlist.Ident.of(it).same(Watchlist.Ident.of(x)) || another(known, numbers(x))) continue;
                if (named != null || !known.isEmpty() && !numbers(x).isEmpty()) return null;
                named = x;
            }
            all.addAll(names(named));
            for (int had = -1; had != all.size(); ) { // the one it finds can have the number of another
                had = all.size();
                for (Nuvio.Item x : own) if (!Collections.disjoint(names(x), all)) all.addAll(names(x));
                for (NuvioAccount.Saved t : there) {
                    if (t.over || Collections.disjoint(names(t), all)) continue;
                    out.add(t.key());
                    all.addAll(names(t));
                }
            }
            for (Iterator<Nuvio.Item> i = own.iterator(); i.hasNext(); ) {
                Nuvio.Item x = i.next();
                if (x != named && Collections.disjoint(names(x), all)) continue;
                if (went(x) != null) out.add(went(x));
                i.remove();
            }
            return out;
        }

        String text() {
            try {
                JSONArray list = new JSONArray(), sent = new JSONArray();
                for (NuvioAccount.Saved t : there) {
                    JSONObject o = new JSONObject().put("i", t.id).put("k", t.type).put("a", t.at).put("o", t.over ? 1 : 0);
                    if (t.item != null) o.put("w", Watchlist.json(t.item));
                    list.put(o);
                }
                for (Map.Entry<String, Boolean> e : went.entrySet()) sent.put((e.getValue() ? "+" : "-") + e.getKey());
                return new JSONObject().put("s", start).put("r", read).put("t", list).put("w", sent).toString();
            } catch (JSONException e) {
                throw new IllegalStateException(e); // a list of numbers and texts always can
            }
        }

        /** What was read last. With hundreds of titles that takes a while, and Home asks each time it fills its row: only taken apart again once it changed, as {@link Watchlist}'s own. */
        private static volatile Object[] lastRead;

        /** {@code s} taken apart. Only ever read from. */
        private static JSONObject parsed(String s) throws JSONException {
            Object[] was = lastRead;
            if (was != null && s.equals(was[0])) return (JSONObject) was[1];
            JSONObject o = new JSONObject(s);
            lastRead = new Object[] {s, o};
            return o;
        }

        /** Null when there's none, or it's no use. */
        static State of(String s) {
            if (s == null) return null;
            try {
                JSONObject o = parsed(s);
                State out = new State(o.optString("s"));
                out.read = o.optLong("r");
                JSONArray list = o.optJSONArray("t"), sent = o.optJSONArray("w");
                for (int i = 0; i < list.length(); i++) {
                    JSONObject t = list.optJSONObject(i);
                    NuvioAccount.Saved one = new NuvioAccount.Saved(t.optString("i"), t.optString("k"), t.optLong("a"), t.optInt("o") == 1);
                    if (t.optJSONObject("w") != null) one.item = Watchlist.item(t.optJSONObject("w"));
                    out.there.add(one);
                }
                for (int i = 0; i < sent.length(); i++) out.went.put(sent.optString(i).substring(1), sent.optString(i).startsWith("+"));
                return out;
            } catch (JSONException | RuntimeException e) {
                return null;
            }
        }
    }

    private static final java.util.regex.Pattern IMDB = java.util.regex.Pattern.compile("tt\\d+");

    /** What Nuvio can call it by: tt…, tmdb:… Not a number that's only a guess by its name, nor what Details found with that. */
    static Set<String> numbers(Nuvio.Item it) {
        Set<String> out = new HashSet<>();
        if (it == null || it.byName) return out;
        if (it.imdbId != null && IMDB.matcher(it.imdbId).matches()) out.add(it.imdbId);
        long n = it.guess() ? 0 : it.tmdbId > 0 ? it.tmdbId : it.matchId;
        if (n > 0) out.add("tmdb:" + n);
        return out;
    }

    /** A number of TMDB's is only one title together with its kind, one of IMDb's always: an add-on can call a series a film. */
    private static String name(String kind, String number) { return number.startsWith("tt") ? number : kind + "|" + number; }

    private static Set<String> names(Nuvio.Item it) {
        Set<String> out = new HashSet<>();
        for (String n : numbers(it)) out.add(name(Watchlist.Ident.kindOf(it), n));
        return out;
    }

    private static Set<String> names(NuvioAccount.Saved t) {
        Set<String> out = names(t.item);
        out.add(name(t.type, t.id));
        return out;
    }

    /** Two that share no number: another title when both have one of the same sort. */
    private static boolean another(Set<String> a, Set<String> b) {
        for (String x : a) for (String y : b) if (x.startsWith("tt") == y.startsWith("tt")) return true;
        return false;
    }

    private static boolean shares(NuvioAccount.Saved t, Set<String> numbers) { return numbers.contains(t.id) || !Collections.disjoint(numbers(t.item), numbers); }

    // ---------------------------------------------------------------- on this TV

    static boolean on(Context c, String person) { return NuvioConnect.prefs(c).contains(LIST + person); }

    private static State state(Context c, String person) { return State.of(NuvioConnect.prefs(c).getString(LIST + person, null)); }

    /** The same, when it's still of this start. */
    private static State state(Context c, String person, String start) {
        State s = state(c, person);
        return s != null && s.start.equals(start) ? s : null;
    }

    /** Yes, one list: from here on, and what {@code person} has goes along. Not for someone whose profile is closed or gone. */
    static void start(Context c, String person) {
        synchronized (Profiles.class) {
            NuvioConnect.Link l = NuvioConnect.link(c, person);
            if (l == null || l.state != NuvioConnect.OPEN || on(c, person)) return;
            ASKED.remove(person);
            NuvioConnect.prefs(c).edit().putString(LIST + person, new State(UUID.randomUUID().toString()).text()).commit();
        }
    }

    /** Two lists again. Nothing changes in Nuvio. A TV that's full can't write it down: then it stays on, or it would only be off until the next start. */
    static void stop(Context c, String person) {
        synchronized (Profiles.class) {
            SharedPreferences all = NuvioConnect.prefs(c);
            String was = all.getString(LIST + person, null);
            NuvioConnect.changed(c, person);
            if (!all.edit().remove(LIST + person).commit()) all.edit().putString(LIST + person, was).apply();
        }
    }

    /** How many of someone's titles would go along. */
    static int along(Context c, String person) {
        int n = 0;
        for (Nuvio.Item it : own(c, person)) if (!numbers(it).isEmpty()) n++;
        return n;
    }

    /** What whoever is on sees, who saved {@code own}. */
    static List<Nuvio.Item> with(Context c, List<Nuvio.Item> own) {
        State s = state(c, Profiles.activeId(c));
        return s == null ? own : s.with(own);
    }

    private static String from;
    private static State last;

    /** Whether whoever is on has it in Nuvio. Asked for every title you hold, so the list is only read again when it's another. */
    static synchronized boolean has(Context c, Nuvio.Item it) {
        String now = NuvioConnect.prefs(c).getString(LIST + Profiles.activeId(c), null);
        if (now == null || !now.equals(from)) {
            last = State.of(now);
            from = now;
        }
        return last != null && last.has(it);
    }

    /** Wherever that is now: someone who isn't on has theirs put away. */
    private static SharedPreferences prefs(Context c, String person) { return person.equals(Profiles.activeId(c)) ? U.prefs(c) : Profiles.profilePrefs(c, person); }

    private static List<Nuvio.Item> own(Context c, String person) { return Watchlist.read(prefs(c, person).getString(Watchlist.PREF_KEY, "")); }

    /**
     * Writes both down, under the lock. Yours first: when the TV goes off in between, the next look finds the same again, and
     * nothing you removed goes back to Nuvio. False: this TV can't, it's full.
     */
    private static boolean keep(Context c, String person, State s, List<Nuvio.Item> own) {
        List<Nuvio.Item> had = own(c, person);
        String saw = Watchlist.write(state(c, person).with(had)), mine = Watchlist.write(own);
        if (mine == null) return false;
        SharedPreferences yours = prefs(c, person), nuvios = NuvioConnect.prefs(c);
        String was = yours.getString(Watchlist.PREF_KEY, null), knew = nuvios.getString(LIST + person, null);
        if (!mine.equals(Watchlist.write(had)) && !yours.edit().putString(Watchlist.PREF_KEY, mine).commit()) {
            yours.edit().putString(Watchlist.PREF_KEY, was).apply(); // or it's so until Vesper starts again, and then it isn't
            return false;
        }
        if (!nuvios.edit().putString(LIST + person, s.text()).commit()) {
            yours.edit().putString(Watchlist.PREF_KEY, was).apply();
            nuvios.edit().putString(LIST + person, knew).apply();
            return false;
        }
        if (person.equals(Profiles.activeId(c)) && !Watchlist.write(s.with(own)).equals(saw)) {
            U.MAIN.removeCallbacks(HOME);
            U.MAIN.post(HOME);
        }
        return true;
    }

    private static final Runnable HOME = HomeActivity::savedChanged;

    // ---------------------------------------------------------------- with Nuvio

    /** When each person's was last asked for, by the clock that never jumps. */
    private static final Map<String, Long> ASKED = Collections.synchronizedMap(new HashMap<String, Long>());

    /** Home came up, or someone else is on: at most once a minute; {@code now}: at once. */
    static void look(Context c, boolean now) {
        final String me = Profiles.activeId(c);
        Long last = ASKED.get(me);
        if (!on(c, me) || !now && last != null && SystemClock.elapsedRealtime() - last < NuvioConnect.REST) return;
        ASKED.put(me, SystemClock.elapsedRealtime());
        NuvioConnect.ONE.execute(() -> sync(c, me));
    }

    /** Both ways, for one person. Whatever doesn't get an answer waits for the next time. Only from {@link NuvioConnect#ONE}. */
    static void sync(Context c, String person) {
        try {
            State s = state(c, person);
            NuvioConnect.Link l = s == null ? null : NuvioConnect.open(c, person);
            if (l == null || asItIs(c, person, l, s.start) == null) return;
            final Turn turn = new Turn();
            if (send(c, person, s.start, turn)) asItIs(c, person, l, s.start); // only what's seen there is there
            if (person.equals(Profiles.activeId(c))) pictures(c, person, s.start, turn); // names are in the language of whoever is on
            if (turn.out && turn.got) NuvioConnect.ONE.execute(() -> sync(c, person)); // the rest, after whoever waits. Without an answer: next time
        } catch (Exception ignored) {
            // no answer
        }
    }

    /**
     * Nuvio's list as it is at this moment: someone can save or finish something on a phone while Vesper is busy, and nothing is
     * sent or removed by an older one. (Nuvio can't be told "only if it isn't there yet", so what happens in the blink between
     * this and that isn't seen.) Null: it ended meanwhile.
     */
    private static State asItIs(Context c, String person, NuvioConnect.Link l, String start) throws Exception {
        State s = state(c, person, start);
        if (s != null && NuvioAccount.cursor(c, "library", l.place) != s.read) fetch(c, person, l, start);
        return seen(c, person, start);
    }

    /** Notes which of yours are there: those go from here too when they go there. Also one you saved after the list came in. */
    private static State seen(Context c, String person, String start) throws IOException {
        synchronized (Profiles.class) {
            State s = state(c, person, start);
            if (s == null) return null;
            List<Nuvio.Item> own = own(c, person);
            String was = s.text() + Watchlist.write(own);
            s.line(own, Collections.<String>emptySet(), Collections.<String>emptySet());
            if (!was.equals(s.text() + Watchlist.write(own)) && !keep(c, person, s, own)) throw new IOException();
            return s;
        }
    }

    /** From this many of yours on, a list with nothing in it any more isn't believed. */
    private static final int LOT = 10;

    /** Nuvio's list, whole or not at all: not one that changed while it came in, and one that misses something only when it says the same twice. */
    private static void fetch(Context c, String person, NuvioConnect.Link l, String start) throws Exception {
        State s = state(c, person, start);
        if (s == null) return;
        final Set<String> had = keys(s.there);
        List<NuvioAccount.Saved> all = null;
        Set<String> less = null;
        long number = -1, at = -1;
        for (int i = 0; i < TRIES && all == null; i++) {
            number = NuvioAccount.cursor(c, "library", l.place);
            List<NuvioAccount.Saved> got = NuvioAccount.library(c, l.place);
            if (NuvioAccount.cursor(c, "library", l.place) != number) continue;
            if (keys(got).containsAll(had) || number == at && keys(got).equals(less)) all = got;
            less = keys(got);
            at = number;
        }
        if (all == null) throw new IOException();
        if (all.isEmpty() && s.went.size() >= LOT) return; // all of them at once: rather a fault there than you. The last list stays, and it's asked again each time until there's something in it
        if (NuvioConnect.open(c, person) == null) return; // it came by place: still the same one there?
        synchronized (Profiles.class) {
            State now = state(c, person, start);
            if (now == null) return;
            List<Nuvio.Item> own = own(c, person);
            now.take(all, number, own);
            if (!keep(c, person, now, own)) throw new IOException();
        }
    }

    private static Set<String> keys(List<NuvioAccount.Saved> all) {
        Set<String> out = new HashSet<>();
        for (NuvioAccount.Saved t : all) out.add(t.key());
        return out;
    }

    /** Sends what Nuvio doesn't have yet. True when it did. */
    private static boolean send(Context c, String person, String start, Turn turn) throws Exception {
        final String user = NuvioAccount.user(c); // whose list this is
        final Map<String, Nuvio.Item> tmdb = new HashMap<>(); // what TMDB says, by what the title is called here
        final Set<String> asked = new HashSet<>();
        State s = state(c, person, start);
        if (s == null) return false;
        final Set<String> later = new HashSet<>(); // not asked yet: Nuvio can have it under its other number
        for (Nuvio.Item it : own(c, person)) {
            NuvioAccount.Saved t = s.find(it);
            Set<String> n = numbers(it);
            if (t != null || n.isEmpty() || n.size() == 2 && poster(it) != null) continue;
            if (turn.over()) {
                later.addAll(names(it));
                continue;
            }
            String one = n.iterator().next(), kind = Watchlist.Ident.kindOf(it);
            Streaming.AccountTitle a = Streaming.accountTitle(c, one, "series".equals(kind), true);
            if (a == null) continue;
            if (s.went(it) == null) turn.got = true; // one that Nuvio didn't keep is no progress
            tmdb.put(kind + "|" + one, a.item);
            asked.add(kind + "|" + "tmdb:" + a.item.tmdbId);
        }
        if (s.line(own(c, person), asked, later).isEmpty()) return false;
        NuvioConnect.Link l = NuvioConnect.open(c, person);
        if (l == null || asItIs(c, person, l, start) == null) return false; // TMDB can have taken a while
        final List<JSONObject> out = new ArrayList<>();
        synchronized (Profiles.class) {
            s = state(c, person, start);
            if (s == null) return false;
            List<Nuvio.Item> own = own(c, person);
            for (Nuvio.Item it : own) for (String n : numbers(it)) {
                Nuvio.Item a = tmdb.get(Watchlist.Ident.kindOf(it) + "|" + n);
                if (a == null) continue;
                if (it.tmdbId <= 0) it.tmdbId = a.tmdbId;
                if (numbers(a).size() == 2) it.imdbId = a.imdbId; // kept with your title
                if (poster(it) == null && a.posterTall != null) it.posterTall = a.posterTall;
            }
            Map<String, Nuvio.Item> line = s.line(own, asked, later);
            final long at = System.currentTimeMillis();
            for (Map.Entry<String, Nuvio.Item> e : line.entrySet()) {
                Nuvio.Item it = e.getValue();
                s.went.remove(s.went(it));
                s.went.put(e.getKey(), false);
                String type = e.getKey().substring(0, e.getKey().indexOf('|')), id = e.getKey().substring(type.length() + 1);
                out.add(new JSONObject().put("content_id", id).put("content_type", type).put("name", it.title).put("poster", poster(it))
                        .put("release_info", Watchlist.Ident.yearOf(it.year)).put("added_at", at - out.size() * 1000L)); // in the order it has here
            }
            if (!keep(c, person, s, own)) throw new IOException(); // written down before it goes
        }
        if (out.isEmpty()) return false;
        NuvioAccount.save(c, user, l.place, out, start);
        return true;
    }

    /** TMDB's own, as big as Nuvio has them; null for another one: whoever looks at that list can see where it comes from. */
    private static String poster(Nuvio.Item it) {
        String p = it.posterTall;
        return p != null && p.startsWith("https://image.tmdb.org/") ? p.replace("/w342/", "/w500/") : null;
    }

    static final int FEW = 8;

    /** Names and pictures for what's shown, from TMDB: Nuvio's own links can have someone's key in them. */
    private static void pictures(Context c, String person, String start, Turn turn) throws IOException {
        State s = state(c, person, start);
        if (s == null) return;
        Map<String, Nuvio.Item> got = new HashMap<>();
        int nr = 0;
        boolean first = true; // nothing has a name yet
        for (NuvioAccount.Saved t : s.newest()) first &= t.item == null;
        for (NuvioAccount.Saved t : s.newest()) {
            boolean home = nr++ < Watchlist.ON_HOME;
            if (t.item != null) continue;
            if (turn.over(home ? Turn.LONG : Turn.SHORT)) break;
            Streaming.AccountTitle a = Streaming.accountTitle(c, t.id, "series".equals(t.type), true);
            if (a != null) got.put(t.key(), a.item);
            if (first && got.size() == FEW) turn.out = true; // what the screen has room for: written down now, and the rest right after
        }
        if (got.isEmpty()) return;
        turn.got = true;
        synchronized (Profiles.class) {
            s = state(c, person, start);
            if (s == null) return;
            for (NuvioAccount.Saved t : s.there) if (t.item == null) t.item = got.get(t.key());
            Set<NuvioAccount.Saved> shown = new HashSet<>(s.newest());
            for (NuvioAccount.Saved t : s.there) if (!shown.contains(t)) t.item = null; // too far back by now
            if (!keep(c, person, s, own(c, person))) throw new IOException();
        }
    }

    /**
     * Whoever is on removes {@code it}. False: they don't have one list. What never went to Nuvio goes at once, also without
     * internet; anything else Nuvio has to hear first. Under the lock.
     */
    static boolean remove(Context c, Nuvio.Item it, java.util.function.Consumer<Watchlist.Result> end) {
        final String me = Profiles.activeId(c);
        final State s = state(c, me);
        if (s == null) return false;
        List<Nuvio.Item> own = own(c, me);
        int had = own.size();
        Set<String> out = s.under(it, numbers(it), own);
        if (out == null || !out.isEmpty()) NuvioConnect.ONE.execute(() -> end.accept(remove(c, me, s.start, it)));
        else end.accept(own.size() == had ? Watchlist.Result.NOT_SAVED : keep(c, me, s, own) ? Watchlist.Result.REMOVED : Watchlist.Result.NO_ROOM);
        return true;
    }

    /** Removes it in Nuvio, and then here. Only from {@link NuvioConnect#ONE}, so after whatever was still on its way there. */
    private static Watchlist.Result remove(Context c, String person, String start, Nuvio.Item it) {
        try {
            final String user = NuvioAccount.user(c); // whose list this is
            Set<String> known = numbers(it);
            Streaming.AccountTitle a = known.size() != 1 ? null : Streaming.accountTitle(c, known.iterator().next(), "series".equals(Watchlist.Ident.kindOf(it)), true);
            if (a != null) known.addAll(numbers(a.item)); // it can be there under its other number too
            NuvioConnect.Link l = NuvioConnect.open(c, person);
            State s = l == null ? null : asItIs(c, person, l, start);
            if (s == null) return Watchlist.Result.PROFILE_CHANGED; // closed or switched off just now, so it's only yours again
            Set<String> out = s.under(it, known, own(c, person));
            if (out == null) return Watchlist.Result.FAILED; // it can be another one: nothing goes
            if (!out.isEmpty()) NuvioAccount.remove(c, user, l.place, out, start);
            synchronized (Profiles.class) {
                s = state(c, person, start);
                if (s == null) return Watchlist.Result.PROFILE_CHANGED;
                List<Nuvio.Item> own = own(c, person);
                int had = own.size();
                s.under(it, known, own); // yours
                for (Iterator<Nuvio.Item> i = own.iterator(); i.hasNext(); ) if (out.contains(s.went(i.next()))) i.remove();
                for (Iterator<NuvioAccount.Saved> i = s.there.iterator(); i.hasNext(); ) if (out.contains(i.next().key())) i.remove();
                s.went.keySet().removeAll(out);
                if (out.isEmpty() && own.size() == had) return Watchlist.Result.NOT_SAVED; // not any more, or it was another one
                return keep(c, person, s, own) ? Watchlist.Result.REMOVED : Watchlist.Result.NO_ROOM;
            }
        } catch (Exception e) {
            return Watchlist.Result.NO_ANSWER;
        }
    }
}
