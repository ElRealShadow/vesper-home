package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Someone's Continue watching from their own account at a service that keeps track of what they watch (1.10), for a player
 * that shares nothing with the TV: {@link Simkl} or {@link MdbList}. Off until they connect, with a code on their phone; then
 * it takes the place of the player's own list and of Nuvio Connect, for them alone. Everyone has one of them at most:
 * another one takes its place. It only reads. The row itself, and when it's asked for, are {@link NuvioConnect}'s.
 *
 * The sign-in is kept as {@link SignIn} does, one for each person; what was read is in a file of its own for each, never in
 * a backup, a log or a bug report. What a service calls things and what its answers mean is in its own class, which only
 * this one names.
 */
abstract class Tracker {
    static final Tracker SIMKL = new Simkl(), MDBLIST = new MdbList();
    /** As Settings has them. */
    static final Tracker[] ALL = {SIMKL, MDBLIST};
    /** Home comes up again within this: not asked again. Simkl's own rule for a TV. */
    static final long REST = 15 * 60_000;

    /** So long between two questions; and whether it may be asked while Home stays on screen, with nobody pressing a button. */
    long rest() { return REST; }
    boolean byItself() { return false; }
    /** Of what's kept the newest: the row has {@link NuvioConnect#MAX}. */
    private static final int MOST = 100;
    private static final String ON = "on", OVER = "over", ROOM = "room", SEEN = "seen:", PART = "part:";

    /** What it's called on the screen, and where someone's account is. */
    final String name, site;
    /** Vesper's number there. It may be seen by anyone, and opens nothing by itself. Without one nothing of this service shows. */
    final String app;
    /** What its files here start with. */
    private final String file;
    /** What Vesper may do there, and where: a code for a phone, a pass, the end of one, and "has anything changed?". */
    private final String scope, device, token, revoke, activities;
    /** What's asked for, its list in the answer ("": it is the list), and what has to have moved since the last time: "paused_at", or "movies.all" for one inside another. */
    private final String[][] parts;

    Tracker(String name, String site, String file, String app, String scope, String device, String token, String revoke, String activities, String[]... parts) {
        this.name = name;
        this.site = site;
        this.file = file;
        this.app = app;
        this.scope = scope;
        this.device = device;
        this.token = token;
        this.revoke = revoke;
        this.activities = activities;
        this.parts = parts;
    }

    /** The whole address of {@code path}, with who's asking if it wants to know. */
    abstract String url(Context c, String path) throws IOException;

    /** What the list of part {@code i} says. Pure. */
    abstract List<NuvioAccount.Entry> read(int i, JSONArray l);

    /** Whether Vesper can use it at all. */
    final boolean here() { return !app.isEmpty(); }

    /** The one this person has, or null. */
    static Tracker of(Context c, String person) {
        for (Tracker t : ALL) if (t.on(c, person)) return t;
        return null;
    }

    /** This code is over, or the service won't have it: a new one can work. */
    static final class Over extends Exception {}

    // ---------------------------------------------------------------- signing in, on the phone

    /** What to show, and what to ask with. */
    static final class Code {
        /** The short code, where to type it, and the link that has it filled in. */
        final String text, page, link;
        private final String device;
        /** When it's over, by the clock that never jumps; and how long to wait between two questions. */
        final long until;
        long every;

        Code(String text, String page, String link, String device, long until, long every) {
            this.text = text;
            this.page = page;
            this.link = link;
            this.device = device;
            this.until = until;
            this.every = every;
        }
    }

    /** A new code. Off the main thread. */
    final Code code(Context c) throws IOException {
        SignIn.Answer a = post(c, device, "client_id", app, "scope", scope);
        if (a.code != 200) throw a.bad();
        JSONObject o = a.object();
        String text = o.optString("user_code"), page = o.optString("verification_uri"), link = o.optString("verification_uri_complete"), device = o.optString("device_code");
        if (text.isEmpty() || device.isEmpty() || !page.startsWith("https://") || !link.startsWith("https://")) throw a.bad();
        return new Code(text, page.substring(8), link, device, SystemClock.elapsedRealtime() + o.optLong("expires_in", 900) * 1000, Math.max(5, o.optLong("interval", 5)) * 1000);
    }

    /** Whether they said yes: the pass, or null while they haven't. Saying no on the phone ends the code, or gives no answer at all. Off the main thread. */
    final NuvioAccount.Pass yes(Context c, Code k) throws Over {
        if (SystemClock.elapsedRealtime() >= k.until) throw new Over();
        try {
            SignIn.Answer a = post(c, token, "client_id", app, "grant_type", "urn:ietf:params:oauth:grant-type:device_code", "device_code", k.device);
            if (a.code == 200) return pass(a, "");
            String why = why(a);
            if ("slow_down".equals(why)) k.every += 5000;
            else if (a.code < 500 && a.code != 429 && !"authorization_pending".equals(why)) throw new Over();
        } catch (IOException ignored) {
            // no answer: asked again in a moment
        }
        return null;
    }

    /** {@code again}: what renewed so far; it can come back new, or not at all. */
    private static NuvioAccount.Pass pass(SignIn.Answer a, String again) throws IOException {
        JSONObject o = a.object();
        String access = NuvioAccount.text(o, "access_token"), refresh = NuvioAccount.text(o, "refresh_token");
        if (refresh.isEmpty()) refresh = again;
        if (access.isEmpty() || refresh.isEmpty()) throw a.bad();
        return new NuvioAccount.Pass(access, refresh, System.currentTimeMillis() + Math.max(0, o.optLong("expires_in", 0)) * 1000, "", "");
    }

    private static String why(SignIn.Answer a) {
        try {
            return a.object().optString("error");
        } catch (IOException e) {
            return "";
        }
    }

    // ---------------------------------------------------------------- whose it is

    final boolean on(Context c, String person) { return prefs(c, person).contains(ON); }

    /** {@link NuvioConnect#OFF}, {@link NuvioConnect#ON}, or {@link NuvioConnect#SIGN_IN}: it ended, and what was last read stays. */
    final int status(Context c, String person) {
        return !on(c, person) ? NuvioConnect.OFF : prefs(c, person).contains(OVER) ? NuvioConnect.SIGN_IN : NuvioConnect.ON;
    }

    /** What the row is made of, and the row; both under {@link NuvioConnect}'s names. */
    final SharedPreferences prefs(Context c, String person) { return c.getSharedPreferences(file + person, Context.MODE_PRIVATE); }

    /**
     * Theirs from now on; what an earlier account gave goes, there or at the other service. {@code people} and
     * {@code restores}: {@link Profiles#revision} and {@link Backup#restoreGeneration} when they pressed, as a number can be
     * someone else's since. Off the main thread. False: this TV can't keep it safe, or other people are here now.
     */
    final boolean connect(Context c, String person, NuvioAccount.Pass p, int people, int restores) {
        try {
            return NuvioConnect.ONE.submit(() -> connected(c, person, p, people, restores)).get();
        } catch (Exception e) {
            return false;
        }
    }

    private boolean connected(Context c, String person, NuvioAccount.Pass p, int people, int restores) {
        final boolean kept = keep(c, person, p); // first: whoever is on has a sign-in
        boolean on = false;
        synchronized (Profiles.class) {
            final SharedPreferences mine = prefs(c, person);
            if (kept && people == Profiles.revision(c) && restores == Backup.restoreGeneration()
                    && mine.edit().putBoolean(ROOM, true).commit()) { // on a TV that's full the other one stays
                for (Tracker t : ALL) if (t != this) t.drop(c, person); // before this one is on: never two
                on = mine.edit().clear().putBoolean(ON, true).commit();
            }
            if (on) {
                quiet.remove(person); // that was the account before
                NuvioConnect.changed(c, person);
            } else {
                mine.edit().remove(ROOM).apply();
                drop(c, person);
            }
        }
        if (!on) gone(c, person, p);
        for (Tracker t : ALL) if (t != this) t.tidy(c); // the sign-in of the one before
        return on;
    }

    /** Disconnected, or someone who isn't here any more: all that was read goes at once, the sign-in right behind it, and the service ends it too. */
    final void forget(Context c, String person) {
        if (!on(c, person)) return;
        synchronized (Profiles.class) { drop(c, person); }
        tidy(c);
    }

    /** A sign-in that's nobody's any more goes. Also when Vesper starts: it can have stopped right after a Disconnect. */
    final void tidy(Context c) {
        if (!kept(c).isEmpty()) NuvioConnect.ONE.execute(() -> { for (String one : kept(c)) if (!on(c, one)) gone(c, one); });
    }

    private void gone(Context c, String person) {
        NuvioAccount.Pass p = null;
        try { p = pass(c, person); } catch (IOException e) { /* it goes, and ends by itself, some time */ }
        gone(c, person, p);
    }

    private void drop(Context c, String person) {
        if (!on(c, person)) return;
        if (!prefs(c, person).edit().clear().commit()) c.deleteSharedPreferences(file + person); // a TV that's full can still throw it away
        NuvioConnect.changed(c, person);
    }

    /** People switched off, or a backup put back: everyone's, also of who isn't in the list any more. */
    final void clear(Context c) {
        for (String person : kept(c)) {
            forget(c, person);
            U.prefs(c).edit().remove(U.P_FY_CACHE).apply(); // people switched off: Home still has what it had, under another number
        }
    }

    /** The service ends this sign-in, and no other of theirs. It never says whether it did. */
    final void end(Context c, NuvioAccount.Pass p) {
        NuvioConnect.ONE.execute(() -> {
            try {
                post(c, revoke, "client_id", app, "token", p.refresh);
            } catch (IOException ignored) {
                // it ends by itself, some time
            }
        });
    }

    // ---------------------------------------------------------------- the sign-in: only on NuvioConnect.ONE, as it can take a TV a moment

    private final Map<String, NuvioAccount.Pass> passes = new HashMap<>();
    /** Whose new pass this TV couldn't write down (it's full, say): tried again, as the one it has is worth nothing any more. */
    private final java.util.Set<String> unsaved = new java.util.HashSet<>();

    /** Whose sign-in is on this TV. */
    private List<String> kept(Context c) {
        List<String> out = new ArrayList<>();
        String[] all = c.getNoBackupFilesDir().list();
        for (String f : all == null ? new String[0] : all) if (f.matches(file + "\\w+")) out.add(f.substring(file.length()));
        return out;
    }

    /** Null for none, or when the TV lost the key to it. It throws when it can't be opened right now ({@link SignIn#lost}). */
    private NuvioAccount.Pass pass(Context c, String person) throws IOException {
        NuvioAccount.Pass p = passes.get(person);
        if (p != null && unsaved.contains(person)) keep(c, person, p);
        if (p != null) return p;
        try {
            JSONObject o = SignIn.read(c, file + person);
            passes.put(person, p = new NuvioAccount.Pass(o.optString("a"), o.optString("r"), o.optLong("t"), "", ""));
            return p;
        } catch (Exception e) {
            if (!SignIn.lost(file + person, e)) throw new IOException();
            return null;
        }
    }

    /** False: this TV can't write it down safely; it counts until Vesper starts again. */
    private boolean keep(Context c, String person, NuvioAccount.Pass p) {
        passes.put(person, p);
        try {
            SignIn.write(c, file + person, new JSONObject().put("a", p.access).put("r", p.refresh).put("t", p.until));
            unsaved.remove(person);
            return true;
        } catch (Exception e) {
            unsaved.add(person);
            return false;
        }
    }

    /** Nobody's any more. */
    private void gone(Context c, String person, NuvioAccount.Pass p) {
        passes.remove(person);
        unsaved.remove(person);
        SignIn.delete(c, file + person);
        if (p != null) end(c, p);
    }

    /** A new pass in place of {@code old}. One that can't be written down counts until Vesper starts again. */
    private NuvioAccount.Pass renewed(Context c, String person, NuvioAccount.Pass old) throws Exception {
        SignIn.Answer a = post(c, token, "client_id", app, "grant_type", "refresh_token", "refresh_token", old.refresh);
        if ("invalid_grant".equals(why(a))) throw new NuvioAccount.SignedOut();
        heard(person, a);
        if (a.code != 200) throw a.bad();
        NuvioAccount.Pass next = pass(a, old.refresh);
        keep(c, person, next);
        return next;
    }

    // ---------------------------------------------------------------- asking

    /** What has a part read again without the service saying that something changed. */
    String alsoWhen(int part) { return ""; }

    /** One look for one person, from {@link NuvioConnect#ONE}. True when what the row is made of changed. */
    final boolean fetch(Context c, String person) throws Exception {
        final SharedPreferences p = prefs(c, person);
        if (p.contains(OVER)) throw new NuvioAccount.SignedOut();
        Map<String, String> got = new HashMap<>();
        try {
            JSONObject moved = ask(c, person, activities).object();
            for (int i = 0; i < parts.length; i++) {
                StringBuilder now = new StringBuilder();
                boolean any = false;
                for (String k : parts[i][2].split(" ")) {
                    int dot = k.indexOf('.');
                    JSONObject o = dot < 0 ? moved : moved.optJSONObject(k.substring(0, dot));
                    String at = o == null ? "" : NuvioAccount.text(o, k.substring(dot + 1));
                    any |= !at.isEmpty();
                    now.append(at).append(' ');
                }
                now.append(alsoWhen(i));
                if (now.toString().equals(p.getString(SEEN + i, null))) continue;
                JSONArray l = any ? list(ask(c, person, parts[i][0]), parts[i][1]) : new JSONArray(); // never anything there: not asked for
                got.put(SEEN + i, now.toString());
                got.put(PART + i, new NuvioConnect.Read(0, 0, 0, newest(read(i, l))).text());
            }
        } catch (NuvioAccount.SignedOut e) {
            synchronized (Profiles.class) { if (p.contains(ON)) p.edit().putBoolean(OVER, true).commit(); }
            throw e;
        }
        if (got.isEmpty()) return false;
        synchronized (Profiles.class) {
            if (!p.contains(ON)) return false; // disconnected meanwhile
            SharedPreferences.Editor ed = p.edit();
            for (Map.Entry<String, String> e : got.entrySet()) ed.putString(e.getKey(), e.getValue());
            List<NuvioAccount.Entry> all = new ArrayList<>();
            for (int i = 0; i < parts.length; i++) {
                NuvioConnect.Read r = NuvioConnect.Read.of(got.containsKey(PART + i) ? got.get(PART + i) : p.getString(PART + i, null));
                if (r != null) all.addAll(r.all);
            }
            ed.putString(NuvioConnect.READ + person, new NuvioConnect.Read(0, 0, 0, NuvioConnect.newest(all)).text()).commit();
        }
        return true;
    }

    /** Until then a service wants to be left alone, for each person: everyone has their own account. */
    private final Map<String, Long> quiet = new java.util.concurrent.ConcurrentHashMap<>();

    private void heard(String person, SignIn.Answer a) {
        if (a.rest > 0) quiet.put(person, SystemClock.elapsedRealtime() + a.rest);
        else quiet.remove(person);
        if (a.left >= 0) left.put(person, a.left);
        else if (a.code == 200) left.remove(person);
    }

    /** How many questions someone's account has left today, when the service says so: it counts all their apps and TVs. */
    private final Map<String, Integer> left = new java.util.concurrent.ConcurrentHashMap<>();

    /** Not many any more: the rest is for their other apps, so by itself Vesper hardly asks. */
    final boolean sparing(String person) {
        Integer n = left.get(person);
        return n != null && n < 300;
    }

    /** Asks as {@code person}: with a new pass when this one is about to end, or when the service says it has. */
    private SignIn.Answer ask(Context c, String person, String path) throws Exception {
        NuvioAccount.Pass p = on(c, person) ? pass(c, person) : null; // disconnected meanwhile: nothing more
        if (p == null) throw new NuvioAccount.SignedOut(); // or the TV lost the key to it
        final Long q = quiet.get(person);
        if (q != null && SystemClock.elapsedRealtime() < q) throw new IOException(); // too much asked: it says how long
        if (System.currentTimeMillis() > p.until - 60_000) p = renewed(c, person, p);
        SignIn.Answer a = get(c, path, p);
        if (a.code == 401) a = get(c, path, renewed(c, person, p));
        heard(person, a);
        if (a.code != 200) throw a.bad();
        return a;
    }

    private SignIn.Answer get(Context c, String path, NuvioAccount.Pass p) throws IOException { return SignIn.send(url(c, path), null, "Authorization", "Bearer " + p.access); }

    /** {@code with}: a name, what it says, the next name. Never in the address: some of it is secret. */
    private SignIn.Answer post(Context c, String path, String... with) throws IOException {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < with.length; i += 2) b.append(i == 0 ? "" : "&").append(with[i]).append('=').append(form(with[i + 1]));
        return SignIn.send(url(c, path), b.toString(), "Content-Type", "application/x-www-form-urlencoded");
    }

    static String form(String s) throws IOException { return URLEncoder.encode(s, "UTF-8"); }

    /** An account without anything in it can say null, [] or {}. */
    private static JSONArray list(SignIn.Answer a, String name) throws IOException {
        String s = a.body.trim();
        if (s.equals("null") || s.equals("[]") || s.equals("{}")) return new JSONArray();
        JSONArray l = name.isEmpty() ? a.list() : a.object().optJSONArray(name);
        if (l == null) throw a.bad();
        return l;
    }

    // ---------------------------------------------------------------- what it says (pure)

    /** {@code e}, stopped at {@code share} percent; or null: a film just begun was opened by mistake. {@code done}: finished all the same. */
    static NuvioAccount.Entry halfway(NuvioAccount.Entry e, double share, boolean done) {
        final boolean film = "movie".equals(e.type);
        if (!(share > 0) || film && share < 2) return null;
        if (!film && (e.season < 1 || e.episode < 1)) e.season = e.episode = 0; // a special
        e.done = done || share >= 90;
        if (e.done && !film && e.season == 0) return null; // nothing says what's after it
        e.position = Math.min(Math.round(share * 1000), Nuvio.PERCENT_ONLY_MS); // only the share is known
        e.duration = Nuvio.PERCENT_ONLY_MS;
        return e;
    }

    /** Which title, and when; null without a number that TMDB knows. */
    static NuvioAccount.Entry entry(JSONObject title, boolean film, String when) {
        JSONObject ids = title.optJSONObject("ids");
        if (ids == null) return null;
        String imdb = NuvioAccount.text(ids, "imdb"), tmdb = NuvioAccount.text(ids, "tmdb");
        NuvioAccount.Entry e = new NuvioAccount.Entry();
        e.id = imdb.matches("tt\\d+") ? imdb : tmdb.matches("\\d{1,9}") ? "tmdb:" + tmdb : "";
        e.type = film ? "movie" : "series";
        e.video = "";
        try {
            e.at = OffsetDateTime.parse(when).toInstant().toEpochMilli();
        } catch (RuntimeException ignored) {
            return null;
        }
        return e.id.isEmpty() ? null : e;
    }

    private static List<NuvioAccount.Entry> newest(List<NuvioAccount.Entry> all) {
        List<NuvioAccount.Entry> l = NuvioConnect.newest(all);
        return l.size() <= MOST ? l : new ArrayList<>(l.subList(0, MOST));
    }
}
