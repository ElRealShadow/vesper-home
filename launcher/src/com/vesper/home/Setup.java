package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The setup, one question after the other (1.10; Kristof, 29 Dec 2026): first what Vesper needs to be ready, then the apps
 * you already use, one page for each, and the Home button. After the update to 1.10 those pages come once by themselves, with
 * a first page that says what's possible. Which page comes next, and who is who in Nuvio, is plain Java here, for the checks;
 * {@link SetupActivity} shows them.
 */
final class Setup {
    private Setup() {}

    /** The pages, in the order they come. Their names are kept while you're halfway ({@link #save}). */
    enum Q {
        /** After the update: everything that can be connected, in one look. */
        NEWS,
        /** The basics: the TMDB key; it couldn't be checked; which film app; and that's enough to be ready. */
        KEY, SAVED, APP, READY,
        /** Nuvio: do you have an account; signing in; another account than the one there is; everyone there has a PIN. */
        ACCOUNT, SIGN_IN, OTHER, PINS,
        /** Nobody in Vesper yet: who are you, and the others too? */
        YOU, REST,
        /** People in Vesper: who's who, one at a time; whoever is only in Nuvio; and is it right? */
        WHO, ADD, RIGHT,
        /** It's connected: who has no profile in Nuvio yet, or that someone else can come too. */
        SOMEONE,
        /** One Watchlist; and the lists of your add-ons there. */
        ONE, LISTS,
        /** What you're watching in Stremio, and what it shares. */
        STREMIO, FOUND,
        /** Should films open in Jellyfin? */
        JELLYFIN,
        /** What you're watching in any app here, when no page before this one asked for that; and what those share. */
        WATCH, SEEN,
        /** Simkl or MDBList, and the code for your phone. */
        SITES, SITE,
        /** The Home button: do you want that; its switch (Android 8 to 12); your phone shows how (13 and newer). */
        HOME, SWITCH, PHONE,
        DONE,
        /** The last page asked for a press of Home, and that isn't Vesper's. */
        MISSED
    }

    /**
     * What's asked for: everything; the pages about your apps, after the update; or one of them, from Settings. NUVIO, and
     * SITE with the service's place in {@link Tracker#ALL} added: also from Settings › Connections. SOMEONE: one more person, once Nuvio is connected.
     */
    static final int ALL = 0, KEY = 1, WATCH = 2, NUVIO = 3, HOME = 4, NEWS = 5, STREMIO = 6, JELLYFIN = 7, SITES = 8, SOMEONE = 9, SITE = 10;

    /** How this TV is now. Looked at again for every page, so what's done isn't asked. */
    static class Tv {
        /** There's a TMDB key; TMDB couldn't be asked about it; TMDB doesn't know it. */
        boolean key, unchecked, wrong;
        /** Two film apps or more, and you haven't said which; or you said so just now. */
        boolean choose, chose;
        /** A Nuvio app is here; apps on this TV can share what you're watching, and Vesper may see it. */
        boolean nuvio, shares, allowed;
        /** An app whose own list would be on Home if Vesper may see it, the one you use before any other; or null. */
        String list;
        /** Someone's list comes from their Nuvio account; or that's signed in to, and only who is who is still open. */
        boolean account, who;
        /** Stremio is here; what you're watching in it would be on Home; or you switched that off yourself. */
        boolean stremioHere, stremio, stremioOff;
        /** Jellyfin is here; and another app plays your films. */
        boolean jellyfinHere, jellyfin;
        /** Simkl or MDBList can be asked; whoever is on has one; a film app is here, to open what comes from there. */
        boolean sites, site, app;
        /** Home opens Vesper; or it can't be set up on the TV itself (a Fire TV). */
        boolean home, fire;
        /** Android 13 or newer: the phone does it. */
        boolean byPhone;

        /** There's a key, and TMDB never said it's wrong. */
        boolean ready() { return key && !wrong; }
    }

    static Q first(int part, Tv tv) {
        switch (part) {
            case NEWS: return Q.NEWS;
            case HOME: return tv.home ? Q.DONE : Q.HOME;
            case STREMIO: return Q.STREMIO;
            case JELLYFIN: return Q.JELLYFIN;
            case WATCH: return Q.WATCH;
            case SOMEONE: return Q.SOMEONE;
            default:
        }
        if (part == KEY || !tv.ready()) return Q.KEY; // names and pictures of what's in an account need it too
        return part == NUVIO ? tv.account || tv.who ? Q.SIGN_IN : Q.ACCOUNT : part == SITES ? Q.SITES : part >= SITE ? Q.SITE : ready(tv);
    }

    /** After {@code at}, with yes (or the answer given) or no; null: that was it. Who's who in between is {@link People}'s. */
    static Q next(Q at, boolean yes, int part, Tv tv) {
        switch (at) {
            case NEWS: return !yes ? null : tv.ready() ? after(at, part, tv) : Q.KEY;
            case KEY:
                if (!yes) return part == NEWS ? after(at, part, tv) : null; // the card on Home stays; what works without the key still comes
                if (tv.unchecked) return Q.SAVED;
                // fall through
            case SAVED: return part == KEY ? null : part == NEWS ? after(at, part, tv) : part != ALL ? first(part, tv) : tv.choose ? Q.APP : ready(tv);
            case APP: return ready(tv);
            case READY: return yes ? after(at, part, tv) : null;
            case ACCOUNT: return yes ? Q.SIGN_IN : part == NUVIO ? null : tv.account ? Q.LISTS : after(at, part, tv);
            case SIGN_IN: return yes && part != SOMEONE ? Q.LISTS : after(at, part, tv); // the same account as before
            case OTHER: return yes ? Q.WHO : after(at, part, tv);
            case SOMEONE: return Q.ONE;
            case ONE: return part == SOMEONE ? null : Q.LISTS;
            case STREMIO: return yes ? Q.FOUND : after(at, part, tv);
            case WATCH: return yes ? Q.SEEN : after(at, part, tv);
            case SITES: return yes ? Q.SITE : after(at, part, tv);
            case HOME: return !yes ? home(part) : tv.byPhone ? Q.PHONE : Q.SWITCH;
            case SWITCH:
            case PHONE: return home(part);
            case DONE: return null;
            default: return after(at, part, tv);
        }
    }

    /** "Vesper is ready", once that's sure: with a key that couldn't be checked it isn't said (you heard that it's saved). */
    private static Q ready(Tv tv) { return tv.unchecked ? after(Q.READY, ALL, tv) : Q.READY; }

    /** The first page behind {@code at} that this TV needs. From Settings it was only that one. */
    private static Q after(Q at, int part, Tv tv) {
        if (part != ALL && part != NEWS) return part == NUVIO ? Q.DONE : null;
        for (Q q : new Q[] {Q.ACCOUNT, Q.STREMIO, Q.JELLYFIN, Q.WATCH, Q.SITES, Q.HOME}) if (q.compareTo(at) > 0 && comes(q, part, tv)) return q == Q.ACCOUNT && tv.who ? Q.SIGN_IN : q; // signed in already: straight to who is who
        return Q.DONE;
    }

    /**
     * Whether there's something to ask here. The guide after the update tells about every app it names on its first page, also
     * one that's connected or not on this TV: skipped, those left most people a single page (Kristof, beta 14).
     */
    static boolean comes(Q q, int part, Tv tv) {
        final boolean every = part == NEWS;
        switch (q) {
            case ACCOUNT: return tv.ready() && (every || tv.nuvio && !tv.account);
            case STREMIO: return every ? tv.shares && !tv.stremioOff : tv.stremio && !tv.allowed;
            case JELLYFIN: return every || tv.jellyfin && !tv.chose;
            case WATCH: return tv.shares && !tv.allowed && !tv.stremio && tv.list != null;
            case SITES: return tv.sites && tv.ready() && (every || tv.app && !tv.site);
            default: return part == ALL && !tv.home && !tv.fire; // the Home button
        }
    }

    /** Which page of the guide {@code q} is, and how many there are: 2 of 4. Null: it isn't about one of the apps. */
    static int[] place(Q q, Tv tv) {
        int all = 0, here = 0;
        for (Q x : new Q[] {Q.ACCOUNT, Q.STREMIO, Q.JELLYFIN, Q.SITES}) if (comes(x, NEWS, tv)) {
            all++;
            if (x == q) here = all;
        }
        return here == 0 ? null : new int[] {here, all};
    }

    private static Q home(int part) { return part == HOME ? null : Q.DONE; }

    /** What the question may say about the rest, once Vesper is ready. */
    static final int BOTH = 0, ONLY_APPS = 1, ONLY_HOME = 2, NOTHING = 3;

    static int more(Tv tv) {
        Q first = after(Q.READY, ALL, tv);
        return first == Q.DONE ? NOTHING : first == Q.HOME ? ONLY_HOME : comes(Q.HOME, ALL, tv) ? BOTH : ONLY_APPS;
    }

    // ------------------------------------------------------------------ who is who

    /**
     * Everyone in Vesper, and everyone in Nuvio without a PIN: who is who, one person at a time. The same name once on both
     * sides isn't asked; whoever is chosen is gone from the next question. Nothing is kept until it's right.
     */
    static final class People {
        final List<Profiles.Profile> here;
        private final List<NuvioAccount.Person> there;
        private final int room;
        /** The same by name; and what you said, in order: who in Vesper is who in Nuvio (null: not there), or whether someone comes. */
        private final Map<String, String> same;
        /** In Nuvio, and you've said about them already that they don't come. */
        private final Set<String> known;
        private final List<Object[]> said = new ArrayList<>();

        /** {@code room}: how many people Vesper has room for in all. */
        People(List<Profiles.Profile> here, List<NuvioAccount.Person> there, int room) { this(here, there, room, new HashSet<>()); }

        People(List<Profiles.Profile> here, List<NuvioAccount.Person> there, int room, Set<String> known) {
            this.known = known;
            this.here = here;
            this.there = there;
            this.room = room;
            same = NuvioConnect.guess(here, there);
        }

        /** Whom to ask about now, or null: everyone is known, or nobody is left in Nuvio. */
        Profiles.Profile asks() {
            Map<String, String> who = answers();
            if (!left().isEmpty()) for (Profiles.Profile p : here) if (!who.containsKey(p.id)) return p;
            return null;
        }

        /** Nobody in Vesper is these yet. */
        List<NuvioAccount.Person> left() {
            List<NuvioAccount.Person> out = new ArrayList<>();
            Map<String, String> who = answers();
            for (NuvioAccount.Person p : there) if (!who.containsValue(p.id)) out.add(p);
            return out;
        }

        /** The one asked about is {@code p}; null: not in Nuvio. */
        void is(NuvioAccount.Person p) { said.add(new Object[] {asks().id, p == null ? null : p.id}); }

        /** Who's only in Nuvio, not asked about yet, with room for them here; or null. */
        NuvioAccount.Person comes() {
            if (asks() != null || full()) return null;
            for (NuvioAccount.Person p : left()) if (coming(p) == null) return p;
            return null;
        }

        void comes(boolean yes) { said.add(new Object[] {comes(), yes}); }

        private Boolean coming(NuvioAccount.Person p) {
            if (known.contains(p.id)) return false;
            for (Object[] s : said) if (s[0] == p) return (Boolean) s[1];
            return null;
        }

        private boolean full() { return here.size() + more().size() >= room; }

        /** Someone in Nuvio couldn't be asked about: Vesper is full. */
        boolean noRoom() {
            if (full()) for (NuvioAccount.Person p : left()) if (coming(p) == null) return true;
            return false;
        }

        /** You said that this one isn't in Nuvio. */
        boolean isnt(String person) { return answers().containsKey(person) && answers().get(person) == null; }

        /** Someone is who they are by their name alone: you haven't said so. */
        boolean guessed() { return !same.isEmpty(); }

        /** Takes the last answer back; false: there's none. */
        boolean back() { return !said.isEmpty() && said.remove(said.size() - 1) != null; }

        /** Something isn't right: now everyone is asked, also who has the same name. */
        void again() {
            said.clear();
            same.clear();
        }

        private Map<String, String> answers() {
            Map<String, String> out = new LinkedHashMap<>(same);
            for (Object[] s : said) if (s[0] instanceof String) out.put((String) s[0], (String) s[1]);
            return out;
        }

        /** From the person's number in Vesper to the profile's in Nuvio: only who's there. */
        Map<String, String> who() {
            Map<String, String> out = answers();
            out.values().removeAll(java.util.Collections.singleton((String) null));
            return out;
        }

        /** New here. */
        List<NuvioAccount.Person> more() {
            List<NuvioAccount.Person> out = new ArrayList<>();
            for (Object[] s : said) if (s[0] instanceof NuvioAccount.Person && (Boolean) s[1]) out.add((NuvioAccount.Person) s[0]);
            return out;
        }
    }

    /** "Alex, Sam and Mila". */
    static String names(List<String> all) {
        int last = all.size() - 1;
        return last == 0 ? all.get(0) : Tr.s(R.string.nc_and, TextUtils.join(", ", all.subList(0, last)), all.get(last));
    }

    /**
     * Who in Vesper has no profile in Nuvio that they could be: not linked, or it's gone there. Someone with the name of a profile
     * with a PIN has one, unless there's another with that name for them. {@code only}: just that person, or null.
     */
    static List<Profiles.Profile> without(List<Profiles.Profile> here, Map<String, NuvioConnect.Link> links, List<NuvioAccount.Person> there, String only) {
        List<Profiles.Profile> out = new ArrayList<>();
        List<NuvioAccount.Person> free = free(links, there);
        for (Profiles.Profile p : here) if ((only == null || only.equals(p.id)) && loose(links, p.id) && (!closed(p, there) || named(p, free, false))) out.add(p);
        return out;
    }

    /** That profile in Nuvio has a PIN, so it stays out. */
    static boolean closed(Profiles.Profile p, List<NuvioAccount.Person> there) { return named(p, there, true); }

    private static boolean named(Profiles.Profile p, List<NuvioAccount.Person> there, boolean pin) {
        for (NuvioAccount.Person q : there) if (q.pin == pin && NuvioConnect.same(p.name, q.name)) return true;
        return false;
    }

    /** Not linked, or that profile is gone in Nuvio. */
    static boolean loose(Map<String, NuvioConnect.Link> links, String person) {
        NuvioConnect.Link l = links.get(person);
        return l == null || l.state == NuvioConnect.GONE;
    }

    /** What you said can still be kept: none of them was linked to something else since, here or in Nuvio. */
    static boolean still(Map<String, String> who, List<NuvioAccount.Person> more, Map<String, NuvioConnect.Link> links, List<NuvioAccount.Person> there) {
        Set<String> wanted = new HashSet<>(who.values());
        for (NuvioAccount.Person p : more) wanted.add(p.id);
        for (NuvioAccount.Person p : free(links, there)) wanted.remove(p.id);
        for (String person : who.keySet()) if (!loose(links, person)) return false;
        return wanted.isEmpty();
    }

    /** Nobody in Vesper is these, and they have no PIN. */
    static List<NuvioAccount.Person> free(Map<String, NuvioConnect.Link> links, List<NuvioAccount.Person> there) {
        Set<String> taken = new HashSet<>();
        for (NuvioConnect.Link l : links.values()) if (l.state != NuvioConnect.GONE) taken.add(l.id);
        List<NuvioAccount.Person> out = new ArrayList<>();
        for (NuvioAccount.Person p : there) if (!p.pin && !taken.contains(p.id)) out.add(p);
        return out;
    }

    /**
     * Just connected: is there something to say about who else can come? Someone here has no profile in Nuvio; or there's one
     * person on both sides, who may not know that everyone can have their own. Not where people were switched off here on
     * purpose ({@code off}).
     */
    static boolean saysMore(int here, int without, int free, boolean off) { return without > 0 || here == 1 && free == 0 && !off; }

    /** Whether it's one of the questions about who is who. */
    static boolean asksPeople(Q q) { return q == Q.YOU || q == Q.REST || q == Q.WHO || q == Q.ADD || q == Q.RIGHT; }

    /** Whether Back from the next page comes to this one again: not when its answer can't be taken back there, or it's gone by then. */
    static boolean comesBack(Q q) {
        return q != Q.KEY && q != Q.SAVED && q != Q.SIGN_IN && q != Q.OTHER && q != Q.PINS && !asksPeople(q) && q != Q.SOMEONE && q != Q.ONE && q != Q.LISTS && q != Q.SITE && q != Q.SWITCH && q != Q.PHONE && q != Q.MISSED;
    }

    /** It's been done since: Back goes past it. In the guide its page says how it is by now. */
    static boolean past(Q q, int part, Tv tv) { return q == Q.WATCH ? tv.allowed : part != NEWS && (q == Q.ACCOUNT ? tv.account : q == Q.JELLYFIN ? !tv.jellyfin : q == Q.SITES && tv.site); }

    // ------------------------------------------------------------------ halfway

    // Its own small file: not in a backup, and no profile's.
    private static final String FILE = "setup", AT = "at", PART = "part", AGAIN = "again", AWAY = "away", CHOSE = "chose", DOUBT = "key";

    /** You're at {@code at}. {@code again}: Home opened it there by itself, and does that once. */
    static void save(Context c, int part, Q at, boolean again) {
        file(c).edit().putInt(PART, part).putString(AT, at.name()).putBoolean(AGAIN, again).apply();
    }

    /** You ended it, or it's done. */
    static void over(Context c) { file(c).edit().remove(PART).remove(AT).remove(AGAIN).remove(AWAY).remove(CHOSE).apply(); }

    /** You said which app plays your films: the page about Jellyfin would ask it once more. */
    static void chose(Context c) { file(c).edit().putBoolean(CHOSE, true).apply(); }

    /** From here you went to the TV's settings or to an app: Home pressed there means that you're back. */
    static void away(Context c, boolean on) { file(c).edit().putBoolean(AWAY, on).apply(); }

    /**
     * Home was pressed. That ends it, unless you were sent away, or it was the last step that brought Home up. On the first page it's an answer.
     * {@code icon}: Vesper was opened from the TV's apps instead, so Home on the remote still isn't its.
     */
    static void home(Context c, boolean icon) {
        Q at = stopped(c);
        if (at == Q.MISSED) {
            if (!icon) over(c);
            return;
        }
        if (at == Q.NEWS && SetupActivity.up) WhatsNew.markSeen(c); // not from another app over it, nor when the TV went off
        if (at != null && !file(c).getBoolean(AWAY, false) && !(at == Q.PHONE && HomeUnlock.serviceOn(c))) over(c);
    }

    static int part(Context c) { return file(c).getInt(PART, ALL); }

    /** The question it stopped at, or null. */
    static Q stopped(Context c) {
        try {
            String at = file(c).getString(AT, null);
            return at == null ? null : Q.valueOf(at);
        } catch (IllegalArgumentException older) {
            return null;
        }
    }

    /** Where to go on after it stopped by itself (the TV went off, Android closed Vesper), or null. */
    static Q halfway(Context c) { return resume(stopped(c), file(c).getBoolean(AGAIN, false), HomeUnlock.serviceOn(c)); }

    /**
     * At the Home button's last step Home itself comes up once it works, so then that's not a stop. A code for your phone is over by
     * then: the question before it. The first page is Home's to show, and the last one says nothing that's still to do.
     */
    static Q resume(Q at, boolean again, boolean homeWorks) {
        if ((at == Q.PHONE || at == Q.SWITCH || at == Q.HOME) && homeWorks) return Q.DONE;
        return again || at == Q.NEWS || at == Q.DONE ? null : at == Q.SITE ? Q.SITES : at;
    }

    /** Why Home on the remote isn't Vesper's: its switch is off; it's on, and Android doesn't run it; or the TV keeps that button. */
    static final int OFF = 0, STOPPED = 1, KEEPS = 2;

    static int missed(boolean on, boolean runs) { return !on ? OFF : !runs ? STOPPED : KEEPS; }

    /** Home on the remote comes to Vesper: its service runs, or Android opens Vesper for it by itself. */
    static boolean homeComes(Context c) { return HomeButtonService.runs() || SettingsActivity.isHome(c); }

    private static SharedPreferences file(Context c) { return c.getSharedPreferences(FILE, Context.MODE_PRIVATE); }

    // ------------------------------------------------------------------ the TMDB key

    /** What TMDB said about a key when it was saved ({@link PhoneSetup#verifyTmdbKeyOnline}): nothing, or later that it's wrong. For that key only. */
    private static final int UNCHECKED = 1, WRONG = 2;

    static boolean refused(int code) { return code == 401 || code == 403; }

    /** Why a new key isn't kept, or null: it's wrong; or nobody can say, and there's a good one already. */
    static String refusal(Context c, int code) {
        if (refused(code)) return Tr.s(R.string.su_wrong);
        return code != 200 && !key(c).isEmpty() && !doubt(c, UNCHECKED) && !wrong(c) ? Tr.s(R.string.sk_down, "TMDB") : null;
    }

    /** Before the key itself is saved: Home reads both then. */
    static void checked(Context c, String key, int code) {
        if (code == 200) file(c).edit().remove(DOUBT).apply();
        else file(c).edit().putString(DOUBT, (refused(code) ? WRONG : UNCHECKED) + ":" + key.hashCode()).apply();
    }

    private static boolean doubt(Context c, int what) {
        String key = key(c), said = file(c).getString(DOUBT, null);
        return said != null && !key.isEmpty() && said.equals(what + ":" + key.hashCode());
    }

    static String key(Context c) { return U.prefs(c).getString("tmdb_key", ""); }

    /** Without a key, or with a wrong one: no film pictures. */
    static boolean keyless(Context c) { return key(c).isEmpty() || wrong(c); }

    static boolean wrong(Context c) { return doubt(c, WRONG); }

    /** The card on Home, and Settings' first page: Vesper isn't ready, and you didn't hide it. */
    static boolean cardDue(Context c) { return keyless(c) && !U.prefs(c).getBoolean(SettingsActivity.P_HIDE_SETUP, false); }

    /** A key that was saved without an answer is asked about once more. {@code wrong}: it's no good. */
    static void askAgain(Context c, Runnable wrong) {
        if (!doubt(c, UNCHECKED)) return;
        final String key = key(c);
        U.IO.execute(() -> {
            int code = PhoneSetup.verifyTmdbKeyOnline(key);
            if (code != 200 && !refused(code) || !key.equals(key(c))) return;
            checked(c, key, code);
            if (code != 200) U.MAIN.post(wrong);
        });
    }

    /** A key typed on the TV: kept unless it's wrong; what you typed stays then. */
    static GlassMenu.Try keyTyped(Context c, Runnable kept) {
        return (typed, answer) -> {
            final String key = PhoneSetup.cleanTmdbKey(typed), bad = PhoneSetup.validateTmdbKeyFormat(key);
            if (bad != null) {
                answer.is(bad, false);
                return;
            }
            U.IO.execute(() -> {
                final int code = PhoneSetup.verifyTmdbKeyOnline(key);
                U.MAIN.post(() -> {
                    String no = refusal(c, code);
                    if (!answer.is(no, false) || no != null) return;
                    checked(c, key, code);
                    U.prefs(c).edit().putString("tmdb_key", key).apply();
                    kept.run();
                });
            });
        };
    }

    // ------------------------------------------------------------------ this TV

    static Tv look(Context c) {
        Tv t = new Tv();
        List<String> apps = U.installedPlayerPkgs(c);
        t.key = !key(c).isEmpty();
        t.unchecked = doubt(c, UNCHECKED);
        t.wrong = wrong(c);
        t.choose = apps.size() > 1 && U.chosenPlayer(c).isEmpty();
        t.chose = file(c).getBoolean(CHOSE, false);
        t.site = NuvioConnect.tracked(c);
        final String player = apps.isEmpty() ? "" : U.playerPkg(c);
        final java.util.Set<String> off = Apps.fillOff(U.prefs(c).getString(U.P_FILL_OFF, ""));
        final boolean fill = U.prefs(c).getBoolean(U.P_HERO_FILL, true), theirs = NuvioConnect.source(c) != null; // an account takes the place of Nuvio's own list
        for (String app : apps) {
            final boolean nuvio = U.isNuvioPkg(app);
            t.nuvio |= nuvio;
            if ((nuvio ? !theirs && app.equals(U.nuvioPkg(c)) : Nuvio.counts(app, player, off, fill, t.site)) && (t.list == null || app.equals(player))) t.list = app;
        }
        t.app = !apps.isEmpty();
        t.shares = Opened.listHere(c);
        t.allowed = Opened.allowed(c);
        t.account = !NuvioConnect.links(c).isEmpty();
        t.who = NuvioConnect.status(c) == NuvioConnect.WHO;
        for (Tracker k : Tracker.ALL) t.sites |= k.here();
        t.stremioHere = apps.contains(U.STREMIO);
        t.stremio = t.shares && t.stremioHere && Nuvio.counts(U.STREMIO, player, off, fill, t.site);
        t.stremioOff = t.stremioHere && !Nuvio.counts(U.STREMIO, player, off, fill, false); // that Simkl or MDBList has its place isn't
        t.jellyfinHere = apps.contains(U.JELLYFIN);
        t.jellyfin = t.jellyfinHere && !U.JELLYFIN.equals(player);
        t.fire = SettingsActivity.isFireTv(Build.MANUFACTURER, c.getPackageManager().hasSystemFeature("amazon.hardware.fire_tv"));
        t.home = HomeUnlock.serviceOn(c);
        t.byPhone = HomeUnlock.offered(c);
        return t;
    }

    /** After the update to 1.10, once, the first page takes the place of What's new's small card, for whoever has a film app. */
    static boolean newsDue(Context c) { return WhatsNew.RELEASE.startsWith("1.10.") && !WhatsNew.last(c).startsWith("1.10.") && !U.installedPlayerPkgs(c).isEmpty(); }

    // How it is now, for the last screen and Settings › Setup.

    static String pictures(Context c) { return key(c).isEmpty() ? Tr.s(R.string.su_not_set) : wrong(c) ? Tr.s(R.string.su_check_key) : Tr.s(R.string.su_from_tmdb); }

    /** Who's connected to Nuvio; or null: nobody, or the sign-in has ended. */
    static String nuvio(Context c) {
        if (NuvioConnect.status(c) != NuvioConnect.ON) return null;
        List<String> who = new ArrayList<>();
        for (Profiles.Profile p : Profiles.list(c)) if (linked(c, p.id)) who.add(p.name);
        if (who.isEmpty()) return Tr.s(R.string.nc_on);
        return !Profiles.hasProfiles(c) ? Tr.s(R.string.su_linked_you) : Tr.s(R.string.su_linked, who.size() < 3 ? names(who) : Tr.n(R.plurals.su_people_n, who.size()));
    }

    /** Their list comes from Nuvio: not when the profile there has a PIN by now, or is gone. */
    static boolean linked(Context c, String person) {
        NuvioConnect.Link l = NuvioConnect.links(c).get(person);
        return l != null && l.state == NuvioConnect.OPEN;
    }

    /** What an app here does; {@code onHome}: titles from it are there now. Null: nothing. */
    static String app(Context c, String app, boolean onHome) {
        boolean plays = app.equals(U.playerPkg(c));
        return onHome && !(plays && U.JELLYFIN.equals(app)) ? Tr.s(R.string.su_on_home) : plays ? Tr.s(R.string.su_plays) : null;
    }

    /** The apps with titles on Home now. {@code all}: {@link Nuvio#sources}, which leaves out what Vesper may not see. */
    static List<String> onHome(List<Nuvio.Source> all) {
        List<String> out = new ArrayList<>();
        for (Nuvio.Source s : all) if (s.pkg != null && s.titles > 0) out.add(s.pkg);
        return out;
    }

    /** "From Nuvio and Stremio", or null. An account counts from the moment it's connected. */
    static String watching(Context c, List<String> onHome) {
        List<String> from = new ArrayList<>();
        Tracker t = Tracker.of(c, Profiles.activeId(c));
        if (t != null) from.add(t.name);
        else if (linked(c, Profiles.activeId(c))) from.add("Nuvio");
        for (String app : onHome) if (!from.contains(U.playerLabel(c, app))) from.add(U.playerLabel(c, app));
        return from.isEmpty() ? null : Tr.s(R.string.su_site, names(from));
    }

    /** "Nuvio, Stremio, Simkl": what's connected or on Home, for Settings › Setup; or that Nuvio waits for you. */
    static String apps(Context c, List<String> onHome) {
        if (NuvioConnect.status(c) == NuvioConnect.SIGN_IN) return Tr.s(R.string.nc_again);
        List<String> all = new ArrayList<>();
        if (nuvio(c) != null) all.add("Nuvio");
        for (String app : onHome) if (!all.contains(U.playerLabel(c, app))) all.add(U.playerLabel(c, app));
        Tracker t = Tracker.of(c, Profiles.activeId(c));
        if (t != null) all.add(t.name);
        return all.isEmpty() ? Tr.s(R.string.su_nothing_yet) : TextUtils.join(", ", all);
    }

    static String people(Context c) {
        int n = Profiles.list(c).size();
        return !Profiles.hasProfiles(c) ? Tr.s(R.string.su_only_you) : Tr.n(R.plurals.su_people_n, n);
    }

    static String homeButton(Context c) {
        return HomeUnlock.serviceOn(c) ? Tr.s(R.string.su_opens) : look(c).fire ? Tr.s(R.string.su_computer) : Tr.s(R.string.su_not_set);
    }
}
