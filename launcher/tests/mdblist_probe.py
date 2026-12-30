"""The other service (1.10, MdbList.java): the app's own code against a pretend one and a pretend TMDB on this computer.

What it shares with Simkl (Tracker.java: the code, keeping the sign-in, who it's for) is simkl_probe's; in here is what's its
own: its addresses, what it calls things, what its answers mean, and going from one service to the other. The answers are
written down from its pages for other apps (docs.mdblist.com and api.mdblist.com, read on 28 December 2026). What it can't
tell: whether it really answers like its pages say. For a new code it doesn't: its own answer (29 December 2026) lasts half an
hour, not five minutes, and has no dash; that's the one in here. They don't say how the numbers of a paused episode are packed in: the four
ways its pages have elsewhere are all tried. No account, name or key in here is real.
"""
from pathlib import Path

here = Path(__file__).resolve()
simkl = (here.parent / "simkl_probe.py").read_text(encoding="utf-8")
first, at, rest = simkl.partition("main = main.replace(")
rest = at + rest
space = {"__file__": str(here), "__name__": "stand-ins"}
exec(first, space)

MDB = r"""    // ================================================================ the pretend other service
    static final Tracker M = Tracker.MDBLIST;
    static final String NUMBER = "another-number-that-isnt-real";
    static final Map<String, String> moved3 = new TreeMap<>();
    static final List<String> paused = new ArrayList<>(), upnext = new ArrayList<>();
    static String mDevice, mPass, mAgain, mPoll; static int mDown, mCount, mLasts; static String mRetry, mLeft; static String turns2 = "new";
    static void mdb(HttpExchange x) throws IOException {
        URI u = x.getRequestURI(); String path = u.getPath(), body = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8); Map<String, String> q = form(u.getRawQuery() == null ? "" : u.getRawQuery()), f = form(body);
        asked.add("m" + path + (f.containsKey("grant_type") ? " " + f.get("grant_type").replaceAll(".*:", "") : ""));
        if (!String.valueOf(x.getRequestHeaders().getFirst("User-Agent")).startsWith("VesperHome/")) wrong.add("no app's name");
        for (String secret : new String[] {mDevice, mPass, mAgain}) if (secret != null && u.toString().contains(secret)) wrong.add("a secret in the address: " + u);
        Runnable r = meantime.remove("m" + path); if (r != null) r.run();
        if (mLeft != null) x.getResponseHeaders().set("X-RateLimit-Remaining", mLeft);
        if (mDown != 0) { if (mRetry != null) x.getResponseHeaders().set("Retry-After", mRetry); say(x, mDown, "<html>no</html>"); return; }
        if (path.startsWith("/oauth/")) {
            if (!x.getRequestMethod().equals("POST") || !q.isEmpty() || !"application/x-www-form-urlencoded".equals(x.getRequestHeaders().getFirst("Content-Type")) || !NUMBER.equals(f.get("client_id")) || f.containsKey("client_secret")) wrong.add("not the way to sign in: " + path + " " + body);
            if (path.equals("/oauth/device-authorization/")) { if (!"write".equals(f.get("scope"))) wrong.add("no such scope: " + f.get("scope")); mDevice = "mdevice+" + ++mCount; mPoll = "authorization_pending"; say(x, 200, "{\"device_code\":\"" + mDevice + "\",\"user_code\":\"WDJBMJHT\",\"verification_uri\":\"https://mdblist.com/oauth/device/\",\"verification_uri_complete\":\"https://mdblist.com/oauth/device/?user_code=WDJBMJHT\",\"expires_in\":1800,\"interval\":5}"); return; }
            if (path.equals("/oauth/revoke_token/")) { ended.add("m " + f.get("token")); say(x, 200, ""); return; }
            if (!path.equals("/oauth/token/")) { wrong.add("not on its pages: " + path); say(x, 404, "{}"); return; }
            if ("refresh_token".equals(f.get("grant_type"))) { if (!f.get("refresh_token").equals(mAgain)) { say(x, 400, "{\"error\":\"invalid_grant\"}"); return; } }
            else if (!String.valueOf(f.get("device_code")).equals(mDevice)) { say(x, 400, "{\"error\":\"invalid_grant\"}"); return; }
            else if (mPoll != null) { say(x, 400, "{\"error\":\"" + mPoll + "\"}"); return; }
            mPass = "mpass+" + ++mCount; if (turns2.equals("new") || mAgain == null) mAgain = "magain+" + mCount;
            say(x, 200, "{\"access_token\":\"" + mPass + "\",\"expires_in\":" + mLasts + ",\"token_type\":\"Bearer\",\"scope\":\"write\"" + (turns2.equals("new") || !"refresh_token".equals(f.get("grant_type")) ? ",\"refresh_token\":\"" + mAgain + "\"" : turns2.equals("null") ? ",\"refresh_token\":null" : "") + "}"); return;
        }
        if (!x.getRequestMethod().equals("GET") || !body.isEmpty()) wrong.add("it only reads: " + path);
        if (!("Bearer " + mPass).equals(x.getRequestHeaders().getFirst("Authorization"))) { say(x, 401, "{\"detail\":\"no\"}"); return; }
        if (path.equals("/sync/last_activities") && q.isEmpty()) {
            StringBuilder b = new StringBuilder("{\"server_time\":\"" + when(0) + "\"");
            for (String k : new String[] {"watchlisted_at", "watched_at", "season_watched_at", "episode_watched_at", "rated_at", "journal_at", "collected_at", "dropped_at", "upnext_at", "paused_at", "episode_paused_at", "list_updated_at"}) b.append(",\"").append(k).append("\":").append(moved3.get(k) == null ? "null" : "\"" + moved3.get(k) + "\"");
            say(x, 200, b + "}"); return;
        }
        if (path.equals("/sync/playback") && q.isEmpty()) { say(x, 200, "[" + String.join(",", paused) + "]"); return; }
        if (path.equals("/upnext") && "100".equals(q.get("limit")) && q.size() == 1) { say(x, 200, "{\"items\":[" + String.join(",", upnext) + "],\"limit\":100,\"has_more\":false}"); return; }
        wrong.add("not on its pages: " + u); say(x, 404, "{}");
    }
    static void moves3(String... what) { for (String w : what) moved3.put(w, when(-1000L * ++clock)); }
    /** "tt1", "tmdb:1" or "both:tt1:1" as it has them: TMDB's is a number. */
    static String its(String id) { String[] p = id.split(":"); return "{\"mdblist\":\"a0\",\"tmdb\":" + (id.startsWith("tt") ? "null" : p[p.length - 1]) + ",\"imdb\":" + (id.startsWith("tmdb") ? "null" : "\"" + (id.startsWith("both") ? p[1] : id) + "\"") + "}"; }
    /** Paused at {@code share} percent; the numbers of an episode in one of the ways its pages have, or none (""). */
    static void pause(String id, int s, int e, double share, long ago, String how, String more) {
        boolean film = e == 0 && s == 0; String at = ",\"title\":\"x\",\"year\":2020,\"ids\":" + its(id);
        String show = how.equals("nested") ? "{\"season\":{\"number\":" + s + ",\"episode\":{\"number\":" + e + ",\"title\":\"x\"}}" + at + "}" : how.equals("in its season") ? "{\"season\":{\"number\":" + s + ",\"episode\":" + e + "}" + at + "}" : how.equals("flat") ? "{\"season\":" + s + ",\"episode\":" + e + at + "}" : "{" + at.substring(1) + "}";
        String ep = how.equals("next to it") ? "{\"season\":" + s + ",\"number\":" + e + ",\"title\":\"x\"}" : how.equals("like Up Next") ? "{\"season\":" + s + ",\"episode\":" + e + "}" : how.equals("long names") ? "{\"season_number\":" + s + ",\"episode_number\":" + e + "}" : how.equals("a name only") ? "{\"title\":\"x\"}" : "null";
        paused.add("{\"id\":" + (paused.size() + 1) + ",\"progress\":" + share + ",\"runtime\":45,\"paused_at\":\"" + when(ago) + "\",\"updated_at\":\"" + when(ago) + "\",\"type\":\"" + (film ? "movie" : "episode") + "\",\"movie\":" + (film ? "{" + at.substring(1) + "}" : "null") + ",\"show\":" + (film ? "null" : show) + ",\"episode\":" + (film ? "null" : ep) + ",\"tvdb\":{\"season\":9,\"episode\":9,\"name\":\"x\"}" + more + "}");
        moves3("paused_at", "episode_paused_at");
    }
    static void pause(String id, int s, int e, double share, long ago) { pause(id, s, e, share, ago, "next to it", ",\"past_watched_mark\":false"); }
    static void upnext(String id, String next, long ago) { upnext.add("{\"show\":{\"ids\":" + its(id) + ",\"title\":\"x\",\"year\":2020,\"poster\":null},\"next_episode\":" + next + ",\"progress\":{\"watched_episode_count\":3,\"total_episode_count\":10},\"last_watched_at\":" + (ago < 0 ? "null" : "\"" + when(ago) + "\"") + ",\"is_newly_aired\":false,\"rewatch\":null}"); moves3("episode_watched_at", "journal_at"); }
    static void upnext(String id, int s, int e, long ago) { upnext(id, "{\"ids\":{\"tmdb\":5},\"season\":" + s + ",\"episode\":" + e + ",\"display_code\":\"S09E09\",\"title\":\"x\",\"air_date\":\"2020-01-01\",\"runtime\":45}", ago); }

    static void tv2(String names) throws Exception {
        for (Profiles.Profile p : c == null ? new ArrayList<Profiles.Profile>() : Profiles.list(c)) M.forget(c, p.id);
        tv(names); java.lang.reflect.Field f = Tracker.class.getDeclaredField("passes"); f.setAccessible(true); ((Map) f.get(M)).clear();
        moved3.clear(); paused.clear(); upnext.clear(); mDown = 0; mLasts = 2592000; mAgain = null; turns2 = "new"; asked.clear();
    }
    static NuvioAccount.Pass yes3() throws Exception { Tracker.Code k = M.code(c); eq(null, M.yes(c, k), "not said yet"); mPoll = null; NuvioAccount.Pass p = M.yes(c, k); truth(p != null, "yes"); return p; }
    static void on3(String who) throws Exception { String id = ids.get(who); truth(M.connect(c, id, yes3(), Profiles.revision(c), Backup.restoreGeneration()), "kept"); if (id.equals(Profiles.activeId(c))) look(true); }
    static void again3() throws Exception { again2(); java.lang.reflect.Field f = Tracker.class.getDeclaredField("passes"); f.setAccessible(true); ((Map) f.get(M)).clear(); }

    static void codes3() throws Exception {
        tv2(""); eq(NuvioConnect.OFF, M.status(c, "p1"), "off"); eq(null, Tracker.of(c, "p1"), "none"); Tracker.Code k = M.code(c);
        eq("MDBList at mdblist.com", M.name + " at " + M.site, "what it's called on the screen");
        eq("WDJBMJHT mdblist.com/oauth/device/ https://mdblist.com/oauth/device/?user_code=WDJBMJHT 5000", k.text + " " + k.page + " " + k.link + " " + k.every, "what to show"); eq(up + 1_800_000, k.until, "as long as it says");
        eq(null, M.yes(c, k), "not yet"); mPoll = "slow_down"; eq(null, M.yes(c, k), "too quick"); eq(10_000L, k.every, "slower"); mDown = 429; eq(null, M.yes(c, k), "too busy: again"); mDown = 0;
        for (String over : new String[] {"access_denied", "expired_token"}) { mPoll = over; try { M.yes(c, k); truth(false, over); } catch (Tracker.Over ok) { n++; } }
        NuvioAccount.Pass p = yes3(); truth(Math.abs(p.until - System.currentTimeMillis() - 2_592_000_000L) < 5000, "thirty days"); eq("[]", "" + logged, "nothing in a log"); eq(0, dir("own").list().length, "a yes alone keeps nothing");
    }

    static void row3() throws Exception {
        tv2(""); onTv(NUVIO, "From the player", 3 * MIN); onTv(OTHER, "From another app", 4 * MIN);
        pause("tt1", 0, 0, 40, 5 * MIN); pause("both:tt100:100", 1, 4, 25.5, 6 * MIN); upnext("both:tt101:101", 1, 6, 7 * MIN); upnext("tt105", "null", 8 * MIN); on3("");
        eq("From another app, Film One, Show S1 E4, Ended S1 E6", row(), "paused, and what's next; not without a next one; in the place of the player's own");
        Nuvio.Item film = item("Film One"), show = item("Show"), next = item("Ended"); eq(true, film.shareOnly, "only the share is known"); truth(Math.abs(film.progress() - 0.4f) < 0.001 && Math.abs(show.progress() - 0.255f) < 0.001, "40%, 25.5%"); eq(Nuvio.Resume.CONTINUE, film.watchNextType, "go on"); eq(Nuvio.Resume.NEXT, next.watchNextType, "next"); eq("tt100:1:4 tt101:1:6", show.account.video + " " + next.account.video, "those episodes"); eq(NOW - 5 * MIN, film.engaged - film.engaged % 1000 + (NOW % 1000), "when it was");
        eq("[m/oauth/device-authorization/, m/oauth/token/ device_code, m/oauth/token/ device_code, m/sync/last_activities, m/sync/playback, m/upnext]", "" + asked, "what's asked");
        for (String how : new String[] {"next to it", "like Up Next", "long names", "flat", "nested"}) { paused.clear(); upnext.clear(); moves3("journal_at"); pause("tt100", 1, 4, 50, 5 * MIN, how, ""); later(); eq("Show S1 E4", theirs(), "an episode's numbers: " + how); eq("tt100:1:4", item("Show").account.video, "opens there: " + how); }
        for (String how : new String[] {"", "a name only"}) { paused.clear(); pause("tt100", 1, 4, 50, 5 * MIN, how, ""); later(); eq("Show", theirs(), "no numbers: " + how); eq("|0|0", item("Show").account.video + "|" + item("Show").account.season + "|" + item("Show").account.episode, "its page"); }
        // finished by its own mark or from 90% on, begun by mistake, specials, a title TMDB doesn't know
        String past = ",\"past_watched_mark\":true", not = ",\"past_watched_mark\":false";
        Object[][] one = {{"tt1", 0, 0, 82.0, past, ""}, {"tt1", 0, 0, 82.0, not, "Film One"}, {"tt1", 0, 0, 90.0, not, ""}, {"tt1", 0, 0, 1.9, not, ""}, {"tmdb:3", 0, 0, 50.0, not, "Film Three"}, {"tt100", 1, 4, 82.0, past, "Show S1 E5"}, {"tt100", 1, 4, 82.0, not, "Show S1 E4"}, {"tt100", 1, 10, 81.0, past, "Show S2 E1"}, {"tt100", 1, 4, 0.0, not, ""}, {"tt100", 0, 2, 50.0, not, "Show"}, {"tt100", 0, 2, 85.0, past, ""}, {"tt999", 1, 1, 50.0, not, ""}};
        for (Object[] x : one) { paused.clear(); upnext.clear(); moves3("journal_at"); pause((String) x[0], (Integer) x[1], (Integer) x[2], (Double) x[3], 5 * MIN, "next to it", (String) x[4]); later(); eq(x[5], theirs(), "paused " + Arrays.toString(x)); }
        paused.clear(); pause("tt1", 0, 0, 50, 5 * MIN); paused.set(0, paused.get(0).replaceFirst("\"paused_at\":\"[^\"]*\"", "\"paused_at\":null")); moves3("paused_at"); later(); eq("Film One", theirs(), "without when it was paused: when it was last there");
        // one title, both paused and next: the newest; under two numbers too
        Object[][] both = {{"tt100", 5, "both:tt100:100", 3, "Show S2 E2"}, {"tt100", 3, "tmdb:100", 5, "Show S1 E4"}, {"tmdb:100", 5, "tt100", 3, "Show S2 E2"}};
        for (Object[] x : both) { paused.clear(); upnext.clear(); pause((String) x[0], 1, 4, 50, (Integer) x[1] * MIN); upnext((String) x[2], 2, 2, (Integer) x[3] * MIN); later(); eq(x[4], theirs(), "the newest of the two: " + Arrays.toString(x)); }
        // the fourth way its pages have: the episode a number inside its season
        paused.clear(); upnext.clear(); moves3("journal_at"); pause("tt100", 1, 4, 50, 5 * MIN, "in its season", ",\"past_watched_mark\":false"); later(); eq("Show S1 E4", theirs(), "numbers in the fourth way");
        // not out yet, out today, no day known, specials, never watched, long ago
        paused.clear(); moves3("paused_at"); String day = java.time.LocalDate.now().toString(), soon = java.time.LocalDate.now().plusDays(1).toString();
        Object[][] air = {{"\"season\":1,\"episode\":5,\"air_date\":\"" + soon + "\"", 5L, ""}, {"\"season\":1,\"episode\":5,\"air_date\":\"" + day + "\"", 5L, "Show S1 E5"}, {"\"season\":1,\"episode\":5,\"air_date\":null", 5L, "Show S1 E5"}, {"\"season\":0,\"episode\":5,\"air_date\":\"2020-01-01\"", 5L, ""}, {"\"season\":1,\"episode\":null,\"air_date\":null", 5L, ""}, {"\"season\":1,\"episode\":5,\"air_date\":null", -1L, ""}, {"\"season\":1,\"episode\":5,\"air_date\":null", 61L * 24 * 60, ""}};
        for (Object[] x : air) { upnext.clear(); upnext("tt100", "{" + x[0] + "}", (Long) x[1] < 0 ? -1 : (Long) x[1] * MIN); later(); eq(x[2], theirs(), "next: " + x[0] + " " + x[1]); }
        // read the day before it was out, and nothing moved there since: a new day is asked about once (a fresh review, 28 Dec)
        upnext.clear(); upnext("tt100", "{\"season\":1,\"episode\":5,\"air_date\":\"" + soon + "\"}", 5 * MIN); later(); eq("", theirs(), "tomorrow's"); String went = upnext.get(0).replace(soon, day); upnext.set(0, went); asked.clear(); later(); eq("[m/sync/last_activities]", "" + asked, "the same day: not again"); eq("", theirs(), "still not");
        SharedPreferences read = c.getSharedPreferences("mdb_p1", 0); String seen = read.getString("seen:1", ""); truth(seen.endsWith(day), "which day it was read"); read.edit().putString("seen:1", seen.replace(day, java.time.LocalDate.now().minusDays(1).toString())).commit(); asked.clear(); later(); eq("[m/sync/last_activities, m/upnext]", "" + asked, "the next day"); eq("Show S1 E5", theirs(), "there it is");
        upnext.clear(); upnext.add("7"); upnext.add("{}"); upnext.add("{\"show\":null,\"next_episode\":{}}"); paused.add("7"); paused.add("{\"type\":\"episode\",\"show\":null}"); paused.add("{\"type\":\"movie\",\"movie\":{\"title\":\"x\"}}"); moves3("journal_at", "paused_at"); eq(NuvioConnect.CHANGED, later(), "read"); eq("", theirs(), "what makes no sense isn't there"); eq("[]", "" + logged, "nothing in a log");
        Nuvio.Item it = null; tv2(""); c.pm.has.clear(); c.pm.has.add(U.STREMIO); U.prefs(c).edit().putString(U.P_PLAYER_PKG, U.STREMIO).apply(); pause("tt1", 0, 0, 40, 5 * MIN); on3(""); eq("Film One", row(), "another player"); it = item("Film One"); eq(U.STREMIO, it.pkg, "it opens there");
    }

    static void asking3() throws Exception {
        tv2(""); on3(""); eq("[m/oauth/device-authorization/, m/oauth/token/ device_code, m/oauth/token/ device_code, m/sync/last_activities]", "" + asked, "never anything there: not asked for"); eq("", row(), "nothing");
        pause("tt1", 0, 0, 40, 5 * MIN); upnext("tt101", 1, 6, 7 * MIN); later(); asked.clear(); eq(9, look(false), "within two minutes it doesn't ask"); eq("", stays(10 * MIN, up), "Home stays on screen"); eq(5, asked.size(), "once in two minutes"); pause("tt2", 0, 0, 40, 0); moves3("paused_at"); String s = stays(2 * MIN, up); truth(s.endsWith("e") && s.indexOf(' ') < 0, "paused on a phone: there within two minutes: " + s); eq("Film Two, Film One, Ended S1 E6", row(), "in the row");
        final long key = up; stays(NuvioConnect.AWAY, key); asked.clear(); stays(60 * MIN, key); eq(4, asked.size(), "nobody at the remote, all night: four times an hour"); paused.remove(paused.size() - 1); moves3("paused_at"); later(); mDown = 429; mRetry = "3600"; asked.clear(); stays(30 * MIN, up); eq(1, asked.size(), "too much asked today: as long as it says, nothing"); eq(NuvioConnect.NO_ANSWER, look(true), "nor back on Home"); eq(1, asked.size(), "at all"); mDown = 0; mRetry = null; up += 31 * MIN; look(true); eq("Film One, Ended S1 E6", row(), "after that, as ever"); mDown = 429; mRetry = "3600"; up += 3 * MIN; look(true); mDown = 0; mRetry = null; on3(""); truth(look(true) != NuvioConnect.NO_ANSWER, "connected again: that wait was the other one's");
        later(); mDown = 500; asked.clear(); stays(20 * MIN, up); eq(10, asked.size(), "down: no more often than ever"); mDown = 0; stays(3 * MIN, up); mPass = "gone"; meantime.put("m/oauth/token/", () -> { mDown = 429; mRetry = "600"; }); up += 3 * MIN; eq(NuvioConnect.NO_ANSWER, look(true), "too much asked, just when it needed a new pass"); mDown = 0; mRetry = null; asked.clear(); stays(9 * MIN, up); eq(0, asked.size(), "then too as long as it says"); stays(4 * MIN, up); truth(asked.size() > 0, "and after that"); eq(NuvioConnect.ON, M.status(c, "p1"), "still signed in");
        mLeft = "299"; stays(3 * MIN, up); asked.clear(); stays(60 * MIN, up); eq(4, asked.size(), "not many left today: four times an hour, the rest is for the other apps"); mLeft = null; mDown = 500; stays(20 * MIN, up); mDown = 0; mLeft = "299"; stays(16 * MIN, up); mLeft = null; mDown = 500; asked.clear(); stays(60 * MIN, up); eq(4, asked.size(), "an error that doesn't say how many: still sparing"); mDown = 0; mLeft = "299"; stays(16 * MIN, up); asked.clear(); for (int i = 0; i < 60; i++) { button(); stays(MIN, up); } eq(4, asked.size(), "a button every minute doesn't change that"); mDown = 0; mLeft = "299"; stays(16 * MIN, up); mLeft = "300"; stays(15 * MIN, up); asked.clear(); stays(60 * MIN, up); eq(30, asked.size(), "a new day: as ever"); mLeft = null;
        asked.clear(); eq(NuvioConnect.SAME, later(), "after that"); eq("[m/sync/last_activities]", "" + asked, "only whether something changed");
        for (String k : new String[] {"paused_at", "episode_paused_at"}) { asked.clear(); moves3(k); later(); eq("[m/sync/last_activities, m/sync/playback]", "" + asked, k + ": one of the two moves"); }
        for (String k : new String[] {"watched_at", "season_watched_at", "episode_watched_at", "journal_at", "dropped_at", "upnext_at"}) { asked.clear(); moves3(k); later(); eq("[m/sync/last_activities, m/upnext]", "" + asked, k + ": watched or dropped somewhere else"); }
        asked.clear(); moves3("rated_at", "collected_at", "watchlisted_at", "list_updated_at"); later(); eq("[m/sync/last_activities]", "" + asked, "not ours"); eq("Film One, Ended S1 E6", row(), "still there");
        mDown = 429; moves3("paused_at"); eq(NuvioConnect.NO_ANSWER, later(), "too much asked today"); eq("Film One, Ended S1 E6", row(), "the last list stays"); eq(NuvioConnect.ON, M.status(c, "p1"), "still connected"); mDown = 0;
        // the pass: renewed, and what renews it can be new too, or not come back at all
        for (String t : new String[] {"new", "null", "not there"}) { tv2(""); turns2 = t; pause("tt1", 0, 0, 40, 5 * MIN); on3(""); String old = mPass; mPass = "another"; asked.clear(); eq(NuvioConnect.SAME, later(), "a new one is wanted"); eq("[m/sync/last_activities, m/oauth/token/ refresh_token, m/sync/last_activities]", "" + asked, "renewed once"); truth(!old.equals(mPass), "new"); mPass = "again another"; again3(); eq(NuvioConnect.SAME, later(), "and once more, after a restart: what came back is kept, " + t); }
        mPass = mAgain = "gone"; eq(NuvioConnect.NO_ANSWER, later(), "ended"); eq(NuvioConnect.SIGN_IN, M.status(c, "p1"), "sign in again"); eq("Film One", row(), "the last list stays"); asked.clear(); later(); eq("[]", "" + asked, "nothing to ask with");
        String token = mAgain = null; on3(""); eq(NuvioConnect.ON, M.status(c, "p1"), "back"); token = mAgain; ended.clear(); M.forget(c, "p1"); settle(); eq("[m " + token + "]", "" + ended, "Disconnect: ended there"); eq(0, dir("own").list().length, "nothing left"); eq("[]", "" + KEYS.keySet(), "nor the key"); eq("{}", "" + c.getSharedPreferences("mdb_p1", 0).getAll(), "nor the list");
    }

    /** One of the two at a time, for each person. */
    static void instead() throws Exception {
        tv2("Alex Sam"); onTv(NUVIO, "From the player", 3 * MIN); see("Sam"); eq("From the player", row(), "nobody has one yet"); see("Alex"); stop("tt1", 0, 0, 40, 5 * MIN); pause("tt2", 0, 0, 40, 5 * MIN); on("Alex"); eq("Film One", row(), "Simkl's"); String alex = ids.get("Alex"), sam = ids.get("Sam"), token = sAgain; ended.clear();
        on3("Alex"); settle(); eq("Film Two", row(), "the other one's, and nothing of Simkl's"); eq(M, Tracker.of(c, alex), "that one"); eq("0 1", S.status(c, alex) + " " + M.status(c, alex), "one of them"); eq("[" + token + "]", "" + ended, "Simkl ends its sign-in"); eq("[mdb_p1]", Arrays.toString(dir("own").list()), "one sign-in"); eq("{}", "" + c.getSharedPreferences("simkl_" + alex, 0).getAll(), "nothing kept of the first"); asked.clear(); later(); eq("[m/sync/last_activities]", "" + asked, "nor is it asked");
        Nuvio.Result r = last; Profiles.switchTo(c, sam); LastLists.atSwitch(c, r); eq("From the player", names(r), "Sam has none"); on("Sam"); eq("Film One", row(), "Sam's from Simkl"); eq("mdb simkl", Tracker.of(c, alex).app.equals(NUMBER) && Tracker.of(c, sam) == S ? "mdb simkl" : "", "each their own"); Profiles.switchTo(c, alex); LastLists.atSwitch(c, r); eq("Film Two", names(r), "at once after a switch");
        token = mAgain; ended.clear(); on("Alex"); settle(); eq("Film One", row(), "and back to Simkl"); eq("[m " + token + "]", "" + ended, "the other one ends"); eq(S, Tracker.of(c, alex), "Simkl");
        // too late, or not to be kept: the one that was there stays
        NuvioAccount.Pass late = yes3(); ended.clear(); eq(false, M.connect(c, alex, late, Profiles.revision(c) - 1, Backup.restoreGeneration()), "other people here since"); settle(); eq(S, Tracker.of(c, alex), "Simkl stays"); eq("Film One", row(), "with its list"); eq("[m " + late.refresh + "]", "" + ended, "and that yes is ended"); keyless = true; eq(false, M.connect(c, alex, yes3(), Profiles.revision(c), Backup.restoreGeneration()), "a TV that can't keep it"); keyless = false; settle(); eq(S, Tracker.of(c, alex), "Simkl stays"); later(); eq("Film One", row(), "and works");
        // a TV that's full: found out before the other one goes (a fresh review, 28 Dec)
        for (boolean now : new boolean[] {true, false}) { stuck = now; full = !now; ended.clear(); NuvioAccount.Pass no = yes3(); eq(false, M.connect(c, alex, no, Profiles.revision(c), Backup.restoreGeneration()), "no room"); stuck = full = false; settle(); eq(S, Tracker.of(c, alex), "Simkl stays" + now); eq("[m " + no.refresh + "]", "" + ended, "only that yes is ended" + now); eq("{}", "" + c.getSharedPreferences("mdb_" + alex, 0).getAll(), "nothing of it left" + now); again3(); row(); eq(S, Tracker.of(c, alex), "also after a restart" + now); eq(NuvioConnect.ON, S.status(c, alex), "still signed in" + now); }
        // while Simkl answers: its late answer isn't the other one's
        stop("tt3", 0, 0, 40, MIN); Thread[] t = {null}; NuvioAccount.Pass p = yes3(); meantime.put("/sync/playback", () -> { t[0] = new Thread(() -> M.connect(c, alex, p, Profiles.revision(c), Backup.restoreGeneration())); t[0].start(); try { Thread.sleep(50); } catch (InterruptedException e) { } }); later(); t[0].join(); settle(); look(true); eq("Film Two", row(), "its own only"); eq("{}", "" + c.getSharedPreferences("simkl_" + alex, 0).getAll(), "nothing left behind");
        // deleted, people off, a backup put back: both services'
        on3("Sam"); settle(); eq(M, Tracker.of(c, sam), "Sam too");        ended.clear(); Profiles.delete(c, alex); settle(); eq(null, Tracker.of(c, alex), "deleted"); eq(1, ended.size(), "ended there"); NuvioConnect.clear(c); settle(); eq(2, ended.size(), "Sam's too"); eq(0, dir("own").list().length, "a backup put back: everyone's, at both"); eq(null, Tracker.of(c, sam), "Sam's too");
        // Vesper stopped just when you disconnected
        tv2(""); on3(""); row(); File own = dir("own").listFiles()[0]; byte[] text = Files.readAllBytes(own.toPath()); Map<String, Key> keys = new HashMap<>(KEYS); M.forget(c, "p1"); settle(); Files.write(own.toPath(), text); KEYS.putAll(keys); ended.clear(); again3(); row(); settle(); eq("0 [m " + mAgain + "]", dir("own").list().length + " " + ended, "it goes when Vesper starts, and is ended there");
        // back from the player: at once here too
        on3(""); c.pm.has.add(U.STREMIO); U.prefs(c).edit().putString(U.P_PLAYER_PKG, U.STREMIO).apply(); NuvioConnect.cameBack(); Apps.launchPackage(c, U.STREMIO); eq(true, NuvioConnect.cameBack(), "back from the player");
    }

"""


def changed(text, was, now):
    if text.count(was) != 1:
        raise SystemExit("FAILED: simkl_probe isn't as it was: " + was)
    return text.replace(was, now)


rest = changed(rest, "titles(); codes(); row2(); cartoons(); asking2(); passes2(); waiting(); leaving(); people2(); same();", "titles(); codes3(); row3(); asking3(); instead();")
rest = changed(rest, "everything asked the way Simkl's pages say", "everything asked the way both services' pages say")
rest = changed(rest, "Simkl, against a pretend Simkl and a pretend TMDB", "The other service, against a pretend one, a pretend Simkl and a pretend TMDB")
rest = changed(rest, "i < 3; i++) {\\n            final int n = i;", "i < 4; i++) {\\n            final int n = i;")
rest = changed(rest, "else simkl(x);\")", "else if (n == 2) simkl(x); else mdb(x);\")")
rest = changed(rest, "\"ports = port(), port(), port()\"", "\"ports = port(), port(), port(), port()\"")
rest = changed(rest, "(\\'String APP = \"\"\\', None)')", "(\\'String APP = \"\"\\', None), (\\'HOST = \"api.mdblist.com\"\\', None), (\\'\"https://\" + HOST\\', None)')")
rest = changed(rest, "if p else \\'String APP = \"a-number-that-isnt-real\"\\')')", "if p else own_words(f, host, ports))')")
rest = changed(rest, "\"Tracker.java\", \"Simkl.java\"):", "\"Tracker.java\", \"Simkl.java\", \"MdbList.java\"):")
rest = changed(rest, "\"str(ports[1]), str(ports[2])]\"", "\"str(ports[1]), str(ports[2]), str(ports[3])]\"")
rest = changed(rest, " or 'String APP = \"a-' not in rest or \"simkl(x)\" not in main", " or \"own_words(f\" not in rest or \"mdb(x)\" not in main or \"str(ports[3])]\" not in rest")
rest = changed(rest, "PROBE + SIMKL + main", "PROBE + SIMKL + MDB + main")
space["MDB"] = MDB
space["space"]["own_words"] = lambda f, was, ports: {"HOST": f'HOST = "127.0.0.1:{ports[3]}"', '"http': '"http://" + HOST'}.get(was[:4] if was[0] == "H" else was[:5]) or 'String APP = "%s"' % ("a-number-that-isnt-real" if f == "Simkl.java" else "another-number-that-isnt-real")
exec(rest, space)
