package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

/**
 * Nuvio Connect (1.10): everyone on this TV has their own Continue watching from the Nuvio account, also what they watched
 * on a phone. Off until you connect; then a person in Vesper belongs to one profile in Nuvio, and the account takes the
 * place of what the Nuvio app in use puts on the TV. Other apps' titles stay as they are. Vesper writes nothing in Nuvio, but for
 * someone who said yes to {@link OneList}.
 *
 * A link is three things: whose account, the profile's own number and its place. Nuvio's lists go by place, and a place can
 * go to someone else, so every look asks who's where first, and again after the lists came in. A PIN closes it.
 *
 * Links and what was read are in a file of their own on this TV: never in a backup, a log or a bug report. All of it changes
 * under the lock of {@link Profiles}, and everything that asks Nuvio goes through one queue.
 *
 * Someone who has a {@link Tracker} gets that one's row instead, made and asked for in here as well. Who they are in Nuvio stays.
 */
final class NuvioConnect {
    /** How far back it goes, as Nuvio's own row does, and how many titles the row has at most. */
    static final long DAYS = 60 * 86_400_000L;
    static final int MAX = 12;
    /** Home comes up again within this: not asked again. And how long Nuvio gets to save what you just watched. */
    static final long REST = 60_000, AGAIN = 5_000;
    /**
     * Home stays on screen: what's new comes by itself. Nuvio doesn't say when there is (its own apps ask too), so at every
     * tick of Home Vesper asks for the one number that moves with it, and this often for everything. No button for so long
     * ({@link #AWAY}: longer than a film on a phone): only everything, and this often.
     */
    static final long ALL = 5 * 60_000, AWAY = 4 * 60 * 60_000, SLOW = 15 * 60_000;
    /** What's due then. */
    static final int NOTHING = 0, NUMBER = 1, EVERYTHING = 2;
    /** The number moved and the lists came: not sooner again than this. And without anything new the row is made again this often. */
    private static final long NEXT = 15_000, STALE = 60 * 60_000;
    private static final String FILE = "nuvio_connect", USER = "user", LINK = "link:", ROW = "row:", FRESH = "fresh", OLD = "old:", NEWS = "news:";
    static final String READ = "read:";
    /** What was watched longer ago (1.10.1): how far back, and how often that's asked for. For a series with a new season, and films you've seen. */
    private static final long LONG = 3 * 365 * 86_400_000L, WEEK = 7 * 86_400_000L;
    /** Whether a series has a new episode: how many of them are looked after, how many are asked at one look, and each once a day. */
    static final int SERIES = 80, A_LOOK = 6;
    private static final long DAY = 86_400_000L;

    private NuvioConnect() {}

    // ---------------------------------------------------------------- who is who

    /** What a link gives now: its lists; nothing, a PIN closed it; or nothing any more, that profile isn't there. */
    static final int OPEN = 0, PIN = 1, GONE = 2;

    static final class Link {
        final String id, name;
        final int place, state;

        Link(String id, int place, String name, int state) {
            this.id = id;
            this.place = place;
            this.name = name;
            this.state = state;
        }

        Link(NuvioAccount.Person p) { this(p.id, p.place, p.name, p.pin ? PIN : OPEN); }

        /** The same profile, whatever it's called. */
        boolean is(Link l) { return l != null && id.equals(l.id) && place == l.place; }

        /** How it is with it, now that these are the profiles. Its number at its place, or it isn't the same any more. */
        Link now(List<NuvioAccount.Person> all) {
            for (NuvioAccount.Person p : all) if (p.id.equals(id) && p.place == place) return new Link(p);
            return new Link(id, place, name, GONE);
        }

        String text() { return Profiles.Model.esc(id) + "|" + place + "|" + Profiles.Model.esc(name) + "|" + state; }

        static Link of(String s) {
            try {
                List<String> f = Profiles.Model.splitEscaped(s, '|');
                return new Link(f.get(0), Integer.parseInt(f.get(1)), f.get(2), Integer.parseInt(f.get(3)));
            } catch (RuntimeException e) {
                return null;
            }
        }
    }

    /** The Nuvio profile of someone in Vesper, or null. */
    static Link link(Context c, String person) {
        String s = prefs(c).getString(LINK + person, null);
        return s == null ? null : Link.of(s);
    }

    /** Everyone who's linked, by their number in Vesper. */
    static Map<String, Link> links(Context c) {
        Map<String, Link> out = new LinkedHashMap<>();
        synchronized (Profiles.class) {
            for (Profiles.Profile p : Profiles.list(c)) if (link(c, p.id) != null) out.put(p.id, link(c, p.id));
        }
        return out;
    }

    /** How it is with the whole of it: never connected, fine, signed out by Nuvio, or who is who isn't known (any more). */
    static final int OFF = 0, ON = 1, SIGN_IN = 2, WHO = 3;

    static int status(Context c) {
        if (!NuvioAccount.known()) return !prefs(c).contains(USER) ? OFF : links(c).isEmpty() ? WHO : ON; // Vesper just started and it's being read: never waited for here
        NuvioAccount.Pass p = NuvioAccount.pass(c);
        if (p == null) return prefs(c).contains(USER) ? SIGN_IN : OFF;
        if (!p.works()) return SIGN_IN;
        Map<String, Link> all = links(c);
        return all.isEmpty() ? WHO : ON;
    }

    /**
     * Who most likely is who: a name that's the same, and only once on both sides. Never a guess beyond that. Profiles with
     * a PIN stay out. From the person's number in Vesper to the profile's in Nuvio.
     */
    static Map<String, String> guess(List<Profiles.Profile> here, List<NuvioAccount.Person> there) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Profiles.Profile p : here) {
            NuvioAccount.Person found = null;
            int n = 0;
            for (NuvioAccount.Person q : there) if (same(p.name, q.name)) { n++; found = q; }
            for (Profiles.Profile o : here) if (o != p && same(p.name, o.name)) n++;
            if (n == 1 && found != null && !found.pin) out.put(p.id, found.id);
        }
        return out;
    }

    static boolean same(String a, String b) {
        return !a.trim().isEmpty() && a.trim().toLowerCase(java.util.Locale.ROOT).equals(b.trim().toLowerCase(java.util.Locale.ROOT));
    }

    static NuvioAccount.Person find(List<NuvioAccount.Person> all, String id) {
        for (NuvioAccount.Person p : all) if (p.id.equals(id)) return p;
        return null;
    }

    /** Goes up when who is who changes, or what someone may see: what was read before that is no longer theirs. */
    private static int turn;

    /** Whoever gets a new one can read what belongs to it: changes hold the same lock until everything is written down. */
    static int turn() {
        synchronized (Profiles.class) { return turn; }
    }

    private static final Runnable HOME = HomeActivity::accountChanged;

    /** Under the lock of {@link Profiles}. Home hears it whatever asked for it, also when that screen is closed by now. */
    private static void turned() {
        turn++;
        U.MAIN.removeCallbacks(HOME);
        U.MAIN.post(HOME);
    }

    /** Everything about who is who goes, and what was read; also of people who aren't here any more. */
    private static SharedPreferences.Editor empty(Context c) {
        for (String k : prefs(c).getAll().keySet()) {
            if (!k.startsWith(LINK)) continue;
            noIdeas(c, k.substring(LINK.length()));
            U.prefs(c).edit().remove(U.P_FY_CACHE).apply(); // people switched off: Home still has what it had, under another number
        }
        ASKED.clear();
        turned();
        return prefs(c).edit().clear();
    }

    /** The same, on this TV for good. False: it couldn't be done. */
    private static boolean wipe(Context c) {
        synchronized (Profiles.class) { return empty(c).commit() || c.deleteSharedPreferences(FILE); } // a TV that's full can't write an empty one, but it can throw one away
    }

    /** One person's: the link, and what was read. */
    private static void drop(Context c, SharedPreferences.Editor ed, String person) {
        changed(c, person);
        ed.remove(LINK + person).remove(READ + person).remove(OLD + person).remove(NEWS + person).remove(ROW + person).remove(OneList.LIST + person);
    }

    /** What {@code person} sees comes from somewhere else now. Under the lock of {@link Profiles}. */
    static void changed(Context c, String person) {
        noIdeas(c, person);
        ASKED.remove(person);
        turned();
    }

    /** For you is made of someone's list too, and says so ("Because you watched…"): it's made again from what there is then. */
    private static void noIdeas(Context c, String person) {
        if (person.equals(Profiles.activeId(c))) U.prefs(c).edit().remove(U.P_FY_CACHE).apply();
        Profiles.profilePrefs(c, person).edit().remove(U.P_FY_CACHE).apply();
    }

    /**
     * A sign-in is kept; who is who comes right after, with {@link #connect}. What an earlier account gave goes first: a TV
     * that's switched off in between never shows it under the new one. Off the main thread. False: this TV can't keep it safe,
     * so nobody is signed in.
     */
    static boolean start(Context c, NuvioAccount.Pass pass) {
        if (pass == NuvioAccount.pass(c)) return true; // still signed in, only who is who was lost
        if (wipe(c) && NuvioAccount.keep(c, pass)) return true;
        NuvioAccount.keep(c, null);
        return false;
    }

    /** Connected: this account, and these people ({@code who}, as {@link #guess}). */
    static void connect(Context c, NuvioAccount.Pass pass, Map<String, String> who, List<NuvioAccount.Person> all) {
        synchronized (Profiles.class) {
            SharedPreferences.Editor ed = empty(c).putString(USER, pass.user).putBoolean(FRESH, true);
            for (Map.Entry<String, String> e : who.entrySet()) {
                NuvioAccount.Person p = find(all, e.getValue());
                if (p != null && !p.pin) ed.putString(LINK + e.getKey(), new Link(p).text());
            }
            ed.commit();
        }
    }

    /** Whether it's the account from before: then everyone is still who they were, and only the sign-in is new. */
    static boolean same(Context c, NuvioAccount.Pass pass) { return pass.user.equals(prefs(c).getString(USER, null)) && !links(c).isEmpty(); }

    /** Signed in again, to the {@link #same}. Off the main thread. False: as {@link #start}. */
    static boolean back(Context c, NuvioAccount.Pass pass) {
        if (!NuvioAccount.keep(c, pass)) {
            NuvioAccount.keep(c, null);
            return false;
        }
        ASKED.clear();
        return true;
    }

    /** One person is someone else in Nuvio, or nobody (null). Whoever had that profile lets it go; both start clean. */
    static void choose(Context c, String person, NuvioAccount.Person p) {
        synchronized (Profiles.class) {
            SharedPreferences.Editor ed = prefs(c).edit();
            if (p != null) for (Map.Entry<String, Link> e : links(c).entrySet()) if (e.getValue().id.equals(p.id)) drop(c, ed, e.getKey());
            drop(c, ed, person);
            if (p != null) ed.putString(LINK + person, new Link(p).text()).putBoolean(FRESH, true);
            ed.commit();
        }
    }

    /** {@code p} comes to Vesper as someone new; null: it's full. {@code all}: everyone in Nuvio, for the name of who was alone here. */
    static Profiles.Profile add(Context c, NuvioAccount.Person p, List<NuvioAccount.Person> all) {
        synchronized (Profiles.class) {
            Link mine = Profiles.hasProfiles(c) ? null : link(c, Profiles.DEFAULT_ID);
            Profiles.Profile added = Profiles.add(c, p.name, p.color, "");
            if (added == null) return null;
            NuvioAccount.Person me = mine == null ? null : find(all, mine.id);
            if (me != null) Profiles.update(c, Profiles.DEFAULT_ID, me.name, me.color == 0 ? null : me.color, null); // now that there are people here
            choose(c, added.id, p);
            return added;
        }
    }

    /** Disconnected: the sign-in, the links and everything that was read, here on this TV. Nothing changes in Nuvio. Off the main thread. */
    static void disconnect(Context c) {
        NuvioAccount.keep(c, null);
        wipe(c);
    }

    /** People switched off, or a backup put back: who is who doesn't fit any more. The sign-in stays. */
    static void clear(Context c) {
        for (Tracker t : Tracker.ALL) t.clear(c);
        if (prefs(c).getAll().isEmpty()) return; // never connected
        String user = prefs(c).getString(USER, null);
        SharedPreferences.Editor ed = empty(c);
        if (user != null) ed.putString(USER, user);
        ed.commit();
    }

    /** Someone is deleted, or new: their number can have been someone else's. */
    static void forget(Context c, String person) {
        for (Tracker t : Tracker.ALL) t.forget(c, person);
        if (!prefs(c).contains(LINK + person)) return;
        SharedPreferences.Editor ed = prefs(c).edit();
        drop(c, ed, person);
        ed.commit();
    }

    // ---------------------------------------------------------------- asking Nuvio

    interface Done { void done(int what); }
    /** What a look gives: something in the row can be different, nothing is, or Nuvio didn't answer. */
    static final int CHANGED = 1, SAME = 0, NO_ANSWER = -1;

    /** Everything that asks Nuvio, one after the other. */
    static final ExecutorService ONE = Lanes.of(1);
    /** When each person's lists were last asked for, by the clock that never jumps. */
    private static final Map<String, Long> ASKED = Collections.synchronizedMap(new HashMap<String, Long>());
    /** Vesper opened Nuvio: back on Home there may be something new at once. */
    private static volatile boolean opened;
    /** How many times a look brought something new. */
    private static volatile int changes;
    /** When each person's row was last made, by the same clock. */
    private static final Map<String, Long> MADE = Collections.synchronizedMap(new HashMap<String, Long>());
    /** When there was no answer last, and when the number brought the lists. */
    private static volatile long failed = -REST, moved = -NEXT;
    /** What a tick asked for isn't all there yet: Nuvio is slow, or something longer goes first. The next ticks wait. */
    private static volatile boolean busy;

    /**
     * Home came up, or someone else is on: has anything changed for them? At most once a minute; {@code now}: at once.
     * {@code done} on the main thread; not at all when there's nothing to ask, so nobody who isn't connected sends anything.
     */
    static void look(Context c, boolean now, Done done) { look(c, now, false, done); }

    /** {@code calm}: Home was there all the time, so without anything new its row is left alone. */
    static void look(Context c, boolean now, boolean calm, Done done) {
        final String me = Profiles.activeId(c);
        final long time = SystemClock.elapsedRealtime();
        Long last = ASKED.get(me);
        final Tracker t = Tracker.of(c, me);
        final boolean tracker = t != null;
        final long rest = tracker ? t.rest() : REST;
        if (!tracker && link(c, me) == null || !now && last != null && time - last < rest) return;
        ASKED.put(me, time);
        final int before = changes; // what an earlier look, still on its way, brings is new to Home too
        ONE.execute(() -> {
            final int here = look(c, me, calm), what = changes != before ? CHANGED : here;
            failed = here == NO_ANSWER ? SystemClock.elapsedRealtime() : -REST;
            if (tracker && !t.byItself() && here == NO_ANSWER) ASKED.put(me, time - rest + REST); // not a quarter of an hour without
            if (done != null) U.MAIN.post(() -> done.done(what));
        });
    }

    /**
     * Home is there, and in front: what to ask for whoever is on. {@code key}: when a button was last pressed; {@code button}:
     * one is right now, which some services want to see.
     */
    static int due(Context c, long key, boolean button) {
        final String me = Profiles.activeId(c);
        final Tracker t = Tracker.of(c, me);
        if (t == null && link(c, me) == null) return NOTHING;
        final long time = SystemClock.elapsedRealtime();
        if (time - failed < REST || t != null && !button && !t.byItself()) return NOTHING;
        final Long last = ASKED.get(me);
        final boolean away = !button && away(key) || t != null && t.sparing(me);
        if (last == null || time - last >= Math.max(away ? SLOW : 0, t != null ? t.rest() : ALL)) return EVERYTHING;
        return away || t != null ? NOTHING : NUMBER;
    }

    /** Nobody has pressed a button for so long that hardly anything is asked. */
    static boolean away(long key) { return SystemClock.elapsedRealtime() - key >= AWAY; }

    /**
     * A tick of Home, or a button there: asks for what's due. The Watchlist ({@link OneList}) at most once a minute, also next
     * to a tracker. {@code done} on the main thread.
     */
    static void watch(Context c, long key, boolean button, Done done) {
        if (busy) return;
        final int due = due(c, key, button);
        final boolean list = (button || due == EVERYTHING || !away(key)) && OneList.on(c, Profiles.activeId(c));
        if (due == NOTHING && !list) return;
        busy = true;
        if (due == NUMBER) peek(c, done);
        if (list) OneList.look(c, false);
        if (due == EVERYTHING) look(c, false, true, done);
        ONE.execute(() -> busy = false); // behind them
    }

    /** Only the number, and the lists when it's another one than theirs: then {@code done}. */
    private static void peek(Context c, Done done) {
        final String me = Profiles.activeId(c);
        ONE.execute(() -> {
            int what = SAME;
            try {
                final Link l = link(c, me);
                final long time = SystemClock.elapsedRealtime();
                if (l == null || l.state != OPEN || time - moved < NEXT) return;
                final Read had = Read.of(prefs(c).getString(READ + me, null));
                if (had != null && had.progress == NuvioAccount.cursor(c, "watch_progress", l.place)) return;
                moved = time;
                what = look(c, me, true); // who's there is asked first, as always
            } catch (Exception e) {
                what = NO_ANSWER;
            } finally {
                if (what == NO_ANSWER) failed = SystemClock.elapsedRealtime();
                if (what == CHANGED) U.MAIN.post(() -> done.done(CHANGED));
            }
        });
    }

    /**
     * Right after connecting: everyone's lists, so a switch has them at once. Whoever is on goes first. {@code done} as soon
     * as theirs is there, and at the end: with all of it it could take half a minute, and Home had nothing new until then.
     */
    static void lookAll(Context c, Done done) {
        final List<String> all = new ArrayList<>(links(c).keySet());
        final String me = Profiles.activeId(c);
        if (all.remove(me)) all.add(0, me);
        for (String person : all) ASKED.put(person, SystemClock.elapsedRealtime());
        ONE.execute(() -> {
            int what = SAME;
            for (String person : all) {
                what = Math.max(what, look(c, person));
                final int now = what;
                if (done != null && person.equals(Profiles.activeId(c))) U.MAIN.post(() -> done.done(now));
                OneList.sync(c, person);
            }
            final int last = what;
            if (done != null) U.MAIN.post(() -> done.done(last));
        });
    }

    interface Got { void got(List<NuvioAccount.Person> all); }

    /** Nuvio's profiles as they are now, for Settings; null: no answer. What that means for everyone's link is written down too. */
    static void people(Context c, Got got) {
        ONE.execute(() -> {
            List<NuvioAccount.Person> all = null;
            final List<String> open = new ArrayList<>(); // their PIN is off again, or their profile is back
            try {
                all = NuvioAccount.people(c);
                for (Map.Entry<String, Link> e : links(c).entrySet()) {
                    Link was = e.getValue(), now = was.now(all);
                    note(c, e.getKey(), was, now, null);
                    if (was.state != OPEN && now.state == OPEN) open.add(e.getKey());
                }
            } catch (Exception ignored) {
                // no answer: null
            }
            final List<NuvioAccount.Person> out = all;
            U.MAIN.post(() -> got.got(out));
            if (open.isEmpty()) return;
            for (String person : open) look(c, person); // nothing was kept of it
            U.MAIN.post(HOME);
        });
    }

    /** Back on Home: whether Nuvio was opened from here since the last time. */
    static boolean cameBack() {
        boolean b = opened;
        opened = false;
        return b;
    }

    private static int look(Context c, String person) { return look(c, person, false); }

    private static int look(Context c, String person, boolean calm) {
        try {
            Tracker t = Tracker.of(c, person);
            boolean changed = t != null ? t.fetch(c, person) : fetch(c, person);
            SharedPreferences p = t != null ? t.prefs(c, person) : prefs(c);
            changed |= newEpisodes(c, p, person);
            String had = p.getString(ROW + person, "");
            final Long made = MADE.get(person);
            if (calm && !changed && made != null && SystemClock.elapsedRealtime() - made < STALE) return SAME;
            MADE.put(person, SystemClock.elapsedRealtime());
            row(c, p, person, true); // names, pictures and what aired since: from TMDB here, so Home never waits for it
            if (!changed && had.equals(p.getString(ROW + person, ""))) return SAME;
            changes++;
            return CHANGED;
        } catch (Exception e) {
            return NO_ANSWER; // the last list stays; signed out shows in Settings
        }
    }

    /** One look for one person. True when what the row is made of changed. */
    private static boolean fetch(Context c, String person) throws Exception {
        final Link l = link(c, person);
        if (l == null) return false;
        Link now = l.now(NuvioAccount.people(c));
        if (now.state != OPEN) return note(c, person, l, now, null);
        Read had = Read.of(prefs(c).getString(READ + person, null));
        // from before the lists: what changes while they come in gives another number the next time
        long progress = NuvioAccount.cursor(c, "watch_progress", l.place), history = NuvioAccount.cursor(c, "watched_items", l.place);
        final long time = System.currentTimeMillis();
        long since = time - DAYS; // earlier than the last time: the TV's clock was ahead then, and too little was asked
        // what's longer ago hardly changes: once a week, and not at the very first look, which has to be quick (1.10.1)
        final Read old = Read.of(prefs(c).getString(OLD + person, null));
        final boolean longer = had != null && (old == null || Math.abs(time - old.since) >= WEEK);
        if (had != null && had.progress == progress && had.history == history && had.since <= since && !longer) return note(c, person, l, now, null);
        List<NuvioAccount.Entry> all = new ArrayList<>(NuvioAccount.progress(c, l.place, since)), done = NuvioAccount.history(c, l.place, longer ? time - LONG : since);
        for (NuvioAccount.Entry e : done) if (e.at >= since) all.add(e);
        now = l.now(NuvioAccount.people(c)); // the lists came by place: still the same one there?
        if (now.state != OPEN) return note(c, person, l, now, null);
        return note(c, person, l, now, new Read(progress, history, since, newest(all)), longer ? new Read(0, 0, time, newest(done)) : null);
    }

    /** All that's known of what someone watched, the newest entry of each title: {@code read}, and what's longer ago. */
    private static List<NuvioAccount.Entry> all(SharedPreferences p, String person, Read read) { return all(read, Read.of(p.getString(OLD + person, null))); }

    private static List<NuvioAccount.Entry> all(Read read, Read old) {
        if (old == null) return read.all;
        List<NuvioAccount.Entry> all = new ArrayList<>(read.all);
        all.addAll(old.all);
        return newest(all);
    }

    /**
     * What {@code person} has seen, as far as their accounts say (1.10.1): the films they finished and every series they watched, as
     * "movie|tt1234567" or "series|tmdb:42". Only what's kept for their row anyway, so it goes when that goes. Off the main thread.
     */
    static java.util.Set<String> seen(Context c, String person) {
        java.util.Set<String> out = new java.util.TreeSet<>();
        final Tracker t = Tracker.of(c, person);
        final String[] kept = new String[4];
        synchronized (Profiles.class) { // the two halves of one read; taking them apart is for after it, or Home waits
            final Link l = link(c, person);
            final SharedPreferences a = t == null ? null : t.prefs(c, person), b = l != null && l.state == OPEN ? prefs(c) : null;
            if (a != null) {
                kept[0] = a.getString(READ + person, null);
                kept[1] = a.getString(OLD + person, null);
            }
            if (b != null) {
                kept[2] = b.getString(READ + person, null);
                kept[3] = b.getString(OLD + person, null);
            }
        }
        for (int i = 0; i < kept.length; i += 2) {
            Read read = Read.of(kept[i]);
            if (read != null) for (NuvioAccount.Entry e : all(read, Read.of(kept[i + 1]))) if (e.done || "series".equals(e.type)) out.add(e.type + "|" + e.id);
        }
        return out;
    }

    // ---------------------------------------------------------------- a new season (1.10.1)

    /** When the episode after what you watched came out (0: no telling), for what you watched {@code at}, as it was {@code asked}. */
    static final class News {
        final long at, out, asked;

        News(long at, long out, long asked) {
            this.at = at;
            this.out = out;
            this.asked = asked;
        }

        static Map<String, News> read(String s) {
            Map<String, News> all = new LinkedHashMap<>();
            for (String line : s.split("\n")) {
                String[] f = line.split("\\|");
                try {
                    if (f.length == 4) all.put(f[0], new News(Long.parseLong(f[1]), Long.parseLong(f[2]), Long.parseLong(f[3])));
                } catch (NumberFormatException ignored) {
                    // asked again
                }
            }
            return all;
        }

        static String text(Map<String, News> all) {
            StringBuilder b = new StringBuilder();
            for (Map.Entry<String, News> e : all.entrySet()) {
                if (e.getKey().indexOf('|') < 0) b.append(b.length() == 0 ? "" : "\n").append(e.getKey()).append('|').append(e.getValue().at).append('|').append(e.getValue().out).append('|').append(e.getValue().asked);
            }
            return b.toString();
        }
    }

    /** Whether an episode that came {@code out} is news to who watched the one before {@code at}: it came after that, and not long ago. Its day, or 0. */
    static long news(long at, long out, long now) { return out > at && out <= now && now - out < DAYS ? out : 0; }

    private static boolean any(Map<String, News> all, long now) {
        for (News n : all.values()) if (news(n.at, n.out, now) > 0) return true;
        return false;
    }

    /** A day of TMDB's as a time here; 0 for none. */
    static long day(String iso) {
        try {
            return iso.isEmpty() ? 0 : java.time.LocalDate.parse(iso).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /**
     * Someone's series, a few at each look: did the episode after what they watched come out since? True when the row can be
     * different. What they stopped halfway is no news, nor is one far behind, whose next episode came out long ago.
     */
    private static boolean newEpisodes(Context c, SharedPreferences p, String person) {
        final String from = p.getString(READ + person, null);
        final Read read = Read.of(from);
        if (read == null) return false;
        final long now = System.currentTimeMillis();
        final String was = p.getString(NEWS + person, "");
        final Map<String, News> had = News.read(was), all = new LinkedHashMap<>();
        boolean changed = false;
        int n = 0, asked = 0;
        for (NuvioAccount.Entry e : all(p, person, read)) {
            if (!"series".equals(e.type) || e.season < 1 || !e.done && e.position > 0) continue;
            if (++n > SERIES) break;
            News old = had.get(e.id);
            if (old != null && old.at != e.at) old = null; // watched on since
            if (old != null && Math.abs(now - old.asked) < DAY || asked == A_LOOK) {
                if (old != null) all.put(e.id, old);
                continue;
            }
            asked++;
            Streaming.AccountTitle t = Streaming.accountTitle(c, e.id, true, true);
            int[] next = t == null ? null : e.done ? next(e.season, e.episode, t.seasons, t.last) : new int[] {e.season, e.episode};
            long out = next == null ? 0 : day(t.day(next[0], next[1]));
            // a weekly one that has gone on since: its season's own list knows. Only when something of it came out lately
            boolean told = t != null;
            if (next != null && out == 0 && news(e.at, day(t.lately), now) > 0) {
                String d = Streaming.episodeDay(c, t.id, next[0], next[1]);
                told = d != null;
                out = told ? day(d) : 0;
            }
            News is = told || old == null ? new News(e.at, out, now) : new News(old.at, old.out, now); // no answer: as it was
            changed |= news(e.at, is.out, now) != (old == null ? 0 : news(e.at, old.out, now));
            all.put(e.id, is);
        }
        final String text = News.text(all);
        synchronized (Profiles.class) {
            if (!text.equals(was) && from.equals(p.getString(READ + person, null))) p.edit().putString(NEWS + person, text).apply();
        }
        return changed;
    }

    /**
     * Who {@code person} is in Nuvio, when that's still so: asked right before and after everything that goes by place. Null: nobody
     * they can look at now, and that's written down.
     */
    static Link open(Context c, String person) throws Exception {
        Link l = link(c, person);
        if (l == null) return null;
        Link now = l.now(NuvioAccount.people(c));
        note(c, person, l, now, null);
        return now.state == OPEN ? now : null;
    }

    /** Writes down what a look found, if {@code was} is still their link. True when the row can be different. */
    private static boolean note(Context c, String person, Link was, Link now, Read read) { return note(c, person, was, now, read, null); }

    private static boolean note(Context c, String person, Link was, Link now, Read read, Read old) {
        synchronized (Profiles.class) {
            Link l = link(c, person);
            if (!was.is(l)) return false; // they're someone else by now, or nobody: a late answer
            SharedPreferences.Editor ed = prefs(c).edit();
            if (!now.text().equals(l.text())) ed.putString(LINK + person, now.text());
            if (now.state != l.state) turned();
            if (now.state != OPEN && l.state == OPEN) noIdeas(c, person);
            if (now.state != OPEN) ed.remove(READ + person).remove(OLD + person).remove(NEWS + person).remove(ROW + person).remove(OneList.LIST + person); // a PIN: what was kept goes too
            else if (read != null) ed.putString(READ + person, read.text());
            if (now.state == OPEN && old != null) ed.putString(OLD + person, old.text());
            ed.commit();
            return read != null || now.state != l.state;
        }
    }

    // ---------------------------------------------------------------- the rule (pure)

    /** The newest entry of each title, newest first. At the same moment (a season marked at once) the furthest episode. */
    static List<NuvioAccount.Entry> newest(List<NuvioAccount.Entry> all) {
        List<NuvioAccount.Entry> sorted = new ArrayList<>(all), out = new ArrayList<>();
        Collections.sort(sorted, NuvioConnect::order);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (NuvioAccount.Entry e : sorted) if (seen.add(e.type + "|" + e.id)) out.add(e);
        return out;
    }

    /** Newest first, then the furthest, then finished before halfway. */
    static int order(NuvioAccount.Entry a, NuvioAccount.Entry b) {
        if (a.at != b.at) return Long.compare(b.at, a.at);
        if (a.season != b.season) return Integer.compare(b.season, a.season);
        if (a.episode != b.episode) return Integer.compare(b.episode, a.episode);
        return Boolean.compare(b.done, a.done);
    }

    /**
     * What's after an episode: {season, episode}, or null when nothing is, or it hasn't aired yet. {@code seasons}: how many
     * episodes each has; {@code last}: the last one that aired. An episode the page doesn't have says nothing about the next.
     */
    static int[] next(int season, int episode, Map<Integer, Integer> seasons, int[] last) {
        Integer n = seasons.get(season);
        if (n == null || episode > n || last == null) return null;
        int[] to = null;
        if (episode < n) to = new int[] {season, episode + 1};
        else for (Map.Entry<Integer, Integer> s : seasons.entrySet()) if (s.getKey() > season && s.getValue() > 0 && (to == null || s.getKey() < to[0])) to = new int[] {s.getKey(), 1};
        return to == null || to[0] > last[0] || to[0] == last[0] && to[1] > last[1] ? null : to;
    }

    /** The season of an episode that came without one: when there's only one, with as many episodes as where it was counted. Else 0: not known. */
    static int alone(NuvioAccount.Entry e, Map<Integer, Integer> seasons) {
        Map.Entry<Integer, Integer> one = seasons.size() == 1 ? seasons.entrySet().iterator().next() : null;
        return one != null && e.of > 0 && one.getValue() == e.of ? one.getKey() : 0;
    }

    /** What was read for one person: the two numbers from before it, from when on was asked, and the newest of each title. */
    static final class Read {
        final long progress, history, since;
        final List<NuvioAccount.Entry> all;

        Read(long progress, long history, long since, List<NuvioAccount.Entry> all) {
            this.progress = progress;
            this.history = history;
            this.since = since;
            this.all = all;
        }

        String text() {
            StringBuilder b = new StringBuilder("1|").append(progress).append('|').append(history).append('|').append(since);
            for (NuvioAccount.Entry e : all) {
                b.append('\n').append(e.type).append('|').append(Profiles.Model.esc(e.id)).append('|').append(Profiles.Model.esc(e.video)).append('|').append(e.season).append('|').append(e.episode)
                        .append('|').append(e.at).append('|').append(e.position).append('|').append(e.duration).append('|').append(e.done ? 1 : 0).append('|').append(e.of);
            }
            return b.toString();
        }

        /** Null when nothing was read yet, or it's no use. */
        static Read of(String s) {
            if (s == null || !s.startsWith("1|")) return null;
            try {
                String[] lines = s.split("\n");
                String[] first = lines[0].split("\\|");
                Read r = new Read(Long.parseLong(first[1]), Long.parseLong(first[2]), Long.parseLong(first[3]), new ArrayList<NuvioAccount.Entry>());
                for (int i = 1; i < lines.length; i++) {
                    Iterator<String> f = Profiles.Model.splitEscaped(lines[i], '|').iterator();
                    NuvioAccount.Entry e = new NuvioAccount.Entry();
                    e.type = f.next();
                    e.id = f.next();
                    e.video = f.next();
                    e.season = Integer.parseInt(f.next());
                    e.episode = Integer.parseInt(f.next());
                    e.at = Long.parseLong(f.next());
                    e.position = Long.parseLong(f.next());
                    e.duration = Long.parseLong(f.next());
                    e.done = "1".equals(f.next());
                    if (f.hasNext()) e.of = Integer.parseInt(f.next());
                    r.all.add(e);
                }
                return r;
            } catch (RuntimeException e) {
                return null;
            }
        }
    }

    // ---------------------------------------------------------------- the row

    /** Where a title of the account opens: its number there, and the very film or episode; without that (""), its page. */
    static final class Spot {
        final String id, type, video;
        final int season, episode;

        Spot(String id, String type, String video, int season, int episode) {
            this.id = id;
            this.type = type;
            this.video = video;
            this.season = season;
            this.episode = episode;
        }

        String text() { return Profiles.Model.esc(id) + "|" + type + "|" + Profiles.Model.esc(video) + "|" + season + "|" + episode; }

        static Spot of(String s) {
            List<String> f = Profiles.Model.splitEscaped(s, '|');
            return new Spot(f.get(0), f.get(1), f.get(2), Integer.parseInt(f.get(3)), Integer.parseInt(f.get(4)));
        }
    }

    /**
     * Someone's row, worked out from what was read: an episode that aired since, or two months that went by, change nothing in
     * Nuvio. Names, pictures and what's next come from TMDB ({@code ask}, or what this TV saved of it); without an answer, what
     * the row had. {@code p}: what was read for them, and the row. Off the main thread.
     */
    private static List<Nuvio.Item> row(Context c, SharedPreferences p, String person, boolean ask) {
        final String from, had, older;
        final Map<String, Long> hidden;
        final Map<String, News> news;
        final List<NuvioAccount.Entry> all;
        synchronized (Profiles.class) {
            from = p.getString(READ + person, null);
            older = p.getString(OLD + person, null);
            news = News.read(p.getString(NEWS + person, ""));
            had = p.getString(ROW + person, "");
            hidden = HomeActivity.parseHiddenCw((person.equals(Profiles.activeId(c)) ? U.prefs(c) : Profiles.profilePrefs(c, person)).getString(U.P_CW_HIDDEN, ""));
        }
        Read read = Read.of(from);
        List<Nuvio.Item> before = LastLists.parse(null, had).kept(person), out = new ArrayList<>();
        if (read == null) return out;
        final long now = System.currentTimeMillis(), since = now - DAYS;
        final Map<NuvioAccount.Entry, Long> fresh = new HashMap<>(); // the series with a new episode, and its day
        for (NuvioAccount.Entry e : all = any(news, now) ? all(read, Read.of(older)) : read.all) { // what's longer ago only counts with news
            News n = "series".equals(e.type) ? news.get(e.id) : null;
            if (n != null && n.at == e.at && news(e.at, n.out, now) > 0) fresh.put(e, n.out);
        }
        List<NuvioAccount.Entry> row = new ArrayList<>(all);
        Collections.sort(row, (a, b) -> Long.compare(fresh.containsKey(b) ? fresh.get(b) : b.at, fresh.containsKey(a) ? fresh.get(a) : a.at)); // equal ones stay as they were
        for (NuvioAccount.Entry e : row) {
            if (out.size() == MAX) break;
            final Long day = fresh.get(e);
            if (day == null && e.at < since || e.done && "movie".equals(e.type)) continue;
            Nuvio.Item it = item(e, Streaming.accountTitle(c, e.id, "series".equals(e.type), ask), all, before);
            if (it != null && it.news > 0) { // as it was the last time
                it.news = 0;
                it.watchNextType = Nuvio.Resume.NEXT;
            }
            if (it != null && day != null && it.watchNextType != Nuvio.Resume.CONTINUE) {
                it.news = day;
                it.watchNextType = Nuvio.Resume.NEW;
            }
            if (it != null && !(it.episode == null && HomeActivity.barelyStarted(it)) && !HomeActivity.isCwHidden(it, hidden)) out.add(it);
        }
        LastLists.State s = new LastLists.State();
        s.kept.put(person, out);
        String text = LastLists.format(s);
        synchronized (Profiles.class) { // not over what a switch of profile, or a newer look, left since
            if (!text.equals(had) && from.equals(p.getString(READ + person, null))) p.edit().putString(ROW + person, text).apply();
        }
        return out;
    }

    /** One title of the row, or null: finished, nothing next, without a name, or the same title under its other number is newer. */
    private static Nuvio.Item item(NuvioAccount.Entry e, Streaming.AccountTitle t, List<NuvioAccount.Entry> all, List<Nuvio.Item> before) {
        if (t == null) { // no answer from TMDB: as it was
            for (Nuvio.Item old : before) if (old.account != null && old.account.id.equals(e.id) && old.account.type.equals(e.type)) return old.engaged == e.at ? old : further(old, e);
            return null;
        }
        for (NuvioAccount.Entry o : all) if (o != e && o.type.equals(e.type) && t.numbers.contains(o.id) && (order(o, e) < 0 || order(o, e) == 0 && all.indexOf(o) < all.indexOf(e))) return null;
        Nuvio.Item it = t.item;
        int[] at = {e.season, e.episode};
        String video = e.video;
        final boolean series = "series".equals(e.type), next = e.done || e.position <= 0;
        if (e.done) {
            at = next(e.season, e.episode, t.seasons, t.last);
            if (at == null) return null;
            video = "";
        } else if (!next) {
            it.positionMs = e.position;
            it.durationMs = e.duration;
            it.shareOnly = Nuvio.Resume.shareOnly(true, e.duration);
        }
        if (series && at[0] < 1) at = new int[] {alone(e, t.seasons), at[1]};
        final boolean known = !series || at[0] > 0;
        it.watchNext = true;
        it.watchNextType = next ? Nuvio.Resume.NEXT : Nuvio.Resume.CONTINUE;
        it.engaged = e.at;
        if (series && known) {
            it.numbered = true;
            it.episode = Tr.s(R.string.episode_code, at[0], at[1]);
        }
        if (video.isEmpty() && known) video = series ? e.id + ":" + at[0] + ":" + at[1] : e.id;
        it.account = new Spot(e.id, e.type, video, known ? at[0] : 0, known ? at[1] : 0);
        return it;
    }

    /** {@code old}, watched on since then: where you are by now, the rest as it was (1.10.2). Null: finished, and what's next only TMDB knows. */
    private static Nuvio.Item further(Nuvio.Item old, NuvioAccount.Entry e) {
        final boolean series = "series".equals(e.type), next = e.position <= 0, known = !series || e.season > 0 && e.episode > 0;
        if (e.done) return null;
        old.positionMs = next ? 0 : e.position;
        old.durationMs = next ? 0 : e.duration;
        old.shareOnly = !next && Nuvio.Resume.shareOnly(true, e.duration);
        old.watchNextType = next ? Nuvio.Resume.NEXT : Nuvio.Resume.CONTINUE;
        old.news = 0;
        old.engaged = e.at;
        if (series) old.numbered = known; // an episode without its season: the series' own page
        if (series) old.episode = known ? Tr.s(R.string.episode_code, e.season, e.episode) : null;
        String video = !e.video.isEmpty() || !known ? e.video : series ? e.id + ":" + e.season + ":" + e.episode : e.id;
        old.account = new Spot(e.id, e.type, video, series && known ? e.season : 0, series && known ? e.episode : 0);
        return old;
    }

    // ---------------------------------------------------------------- on Home

    /** Once, when Vesper starts. */
    private static volatile boolean tidy;

    /**
     * Continue watching as the TV has it ({@code r}), after everything that goes by the TV's own list: for someone who's linked
     * the account takes the place of the Nuvio app in use. Off the main thread.
     */
    static void into(Context c, Nuvio.Result r) {
        if (!tidy) for (Tracker t : Tracker.ALL) t.tidy(c);
        tidy = true;
        String me = Profiles.activeId(c);
        if (prefs(c).contains(USER)) NuvioAccount.pass(c); // read from the TV here, once, so Settings doesn't have to
        Link l = link(c, me);
        Tracker t = Tracker.of(c, me);
        if (t != null) instead(c, r, row(c, t.prefs(c, me), me, false));
        else if (l != null && l.state != GONE) replace(c, r, l.state == PIN ? new ArrayList<Nuvio.Item>() : row(c, prefs(c), me, false));
        makeWay(c, r);
    }

    /** Whether Simkl or MDBList takes the player's place for whoever is on ({@link #instead}). Off the main thread. */
    static boolean tracked(Context c) { return Tracker.of(c, Profiles.activeId(c)) != null; }

    /** The account whose list takes the app's place for whoever is on, by name; null: none. Off the main thread. */
    static String source(Context c) {
        String me = Profiles.activeId(c);
        Tracker t = Tracker.of(c, me);
        if (t != null) return t.name;
        Link l = link(c, me);
        return l != null && l.state != GONE ? Tr.s(R.string.set_sources_nuvio_connect) : null;
    }

    /** The same right after a switch, with the row as it was: nothing of the last person, and no waiting. */
    static void atSwitch(Context c, Nuvio.Result r) {
        r.turn = turn();
        String me = Profiles.activeId(c);
        Link l = link(c, me);
        Tracker t = Tracker.of(c, me);
        if (t != null) instead(c, r, LastLists.parse(null, t.prefs(c, me).getString(ROW + me, "")).kept(me));
        else if (l != null && l.state != GONE) replace(c, r, LastLists.parse(null, prefs(c).getString(ROW + me, "")).kept(me));
        makeWay(c, r);
    }

    /**
     * Whether a Nuvio app is just one of the other apps here, for whoever is on (1.10.2): your player isn't one. Not with Nuvio
     * Connect, unless Simkl or MDBList goes before it: then its titles are what you asked for.
     */
    static boolean aside(Context c) {
        U.knowNuvio(c);
        return !U.isNuvioPkg(U.playerPkg(c)) && (tracked(c) || source(c) == null);
    }

    /** {@link #aside}: its titles come only with Fill in from other apps on, and what your player has too opens there. */
    private static void makeWay(Context c, Nuvio.Result r) {
        if (r.from == null || !aside(c)) return;
        final SharedPreferences p = U.prefs(c);
        final String player = U.playerPkg(c);
        final boolean fill = p.getBoolean(U.P_HERO_FILL, true) && Nuvio.mayFill(r.from, Apps.fillOff(p.getString(U.P_FILL_OFF, "")));
        final List<Nuvio.Item> own = new ArrayList<>();
        for (Nuvio.Item it : r.continueWatching) if (player.equals(it.pkg)) own.add(it);
        Profiles.filterCwForActive(c, own); // someone else's pushes nothing of yours aside
        HomeActivity.tidyContinue(own); // as Home shows them: one that's left out there takes nothing away here
        HomeActivity.filterHiddenCw(own, HomeActivity.parseHiddenCw(p.getString(U.P_CW_HIDDEN, "")));
        r.continueWatching.removeIf(it -> r.from.equals(it.pkg) && (!fill || own.stream().anyMatch(o -> HomeActivity.oneTitle(o, it))));
    }

    /** A tracker's, in place of what the player puts on the TV, whichever that is; they open there too. */
    private static void instead(Context c, Nuvio.Result r, List<Nuvio.Item> mine) {
        String player = app(c);
        replace(r, U.isNuvioPkg(player) ? r.from : null, player, mine);
    }

    /**
     * The app the account's titles open in, for whoever is on: with Simkl or MDBList your player, else the Nuvio app in use
     * (1.10.1), or your player where that goes by the Nuvio account too (1.10.2).
     */
    static String app(Context c) {
        String player = U.playerPkg(c);
        return tracked(c) || U.Forks.nuvioAccount(player) ? player : U.nuvioPkg(c);
    }

    /** A TV episode title is usable only for the exact account series and episode. */
    private static String localEpisodeName(Nuvio.Item local, Nuvio.Item account) {
        if (local == null || account == null || account.account == null) return null;
        if (!"series".equals(account.account.type)) return null;
        if (local.seasonNumber < 1 || local.episodeNumber < 1) return null;
        if (local.seasonNumber != account.account.season
                || local.episodeNumber != account.account.episode) return null;

        String id = account.account.id;
        if (id == null || local.guess()) return null;

        boolean same = id.startsWith("tt") && id.equals(local.imdbId);

        if (!same && id.startsWith("tmdb:")) {
            long number = Addons.tmdbOf(id);
            same = number > 0 && "series".equals(local.type) && !local.guessed && (number == local.tmdbId
                    || number == local.matchId && "tv".equals(local.matchType));
        }

        if (!same || local.episode == null) return null;

        String code = Tr.s(R.string.episode_code,
                local.seasonNumber, local.episodeNumber);

        String prefix = code + "  ";
        if (!local.episode.startsWith(prefix)) return null;

        String name = local.episode.substring(prefix.length()).trim();
        return name.isEmpty() ? null : name;
    }
    /** Takes the account's titles out: at a switch they were the last person's. */
    static void out(Nuvio.Result r) {
        for (int i = r.continueWatching.size() - 1; i >= 0; i--) if (r.continueWatching.get(i).account != null) r.continueWatching.remove(i);
    }

    /** Also in the place of another Nuvio app's titles, that stood in for this one's on the TV's list ({@link Nuvio#standIn}). */
    private static void replace(Context c, Nuvio.Result r, List<Nuvio.Item> mine) { replace(r, r.from, app(c), mine); }

    /** {@code mine} come in the place of the titles of {@code from} and {@code app}, and open in {@code app}. */
    private static void replace(Nuvio.Result r, String from, String app, List<Nuvio.Item> mine) {
        // Preserve only matching episode names from Android TV before replacing its row.
        for (Nuvio.Item account : mine) {
            if (account.account == null || !"series".equals(account.account.type)) continue;

            for (Nuvio.Item local : r.continueWatching) {
                if (local.pkg == null || !(app.equals(local.pkg)
                        || from != null && from.equals(local.pkg))) continue;

                String name = localEpisodeName(local, account);
                if (name != null && account.episode != null && !account.episode.endsWith("  " + name)) {
                    account.episode = account.episode + "  " + name;
                    break;
                }
            }
        }
        for (int i = r.continueWatching.size() - 1; i >= 0; i--) {
            String pkg = r.continueWatching.get(i).pkg;
            if (app.equals(pkg) || from != null && from.equals(pkg)) r.continueWatching.remove(i);
        }
        for (Nuvio.Item it : mine) it.pkg = app;
        r.continueWatching.addAll(mine);
    }

    // ---------------------------------------------------------------- opening Nuvio

    /**
     * Just connected, or someone chose another profile: Nuvio starts fresh once, so it asks who's watching. What
     * {@link LastLists#fresh} goes by, who opened it last, says nothing about that.
     */
    static boolean fresh(Context c) { return prefs(c).getBoolean(FRESH, false); }

    /** Vesper opens {@code app}: back from their player, a tracker can have something new at once. */
    static void opening(Context c, String app) { if (app != null && app.equals(U.playerPkg(c)) && Tracker.of(c, Profiles.activeId(c)) != null) opened = true; }

    /** A Nuvio app opened from Vesper. */
    static void opened(Context c) {
        opened = true;
        if (fresh(c)) prefs(c).edit().remove(FRESH).apply();
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(FILE, Context.MODE_PRIVATE); }
}
