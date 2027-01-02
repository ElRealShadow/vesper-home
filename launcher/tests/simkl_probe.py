"""Simkl (1.10): the app's own code against a pretend Simkl and a pretend TMDB on this computer.

Tracker.java, Simkl.java, SignIn.java and all of nuvio_connect_probe's files run as they are, over real connections; only the addresses and
Vesper's number there are changed. The rest of the TV is nuvio_connect_probe's. The answers are written down from Simkl's pages
for other apps (api.simkl.org, read on 28 December 2026). What it can't tell: whether Simkl really answers like its pages say.
No account, name or key in here is real.
"""
from pathlib import Path

here = Path(__file__).resolve()
nuvio = (here.parent / "nuvio_connect_probe.py").read_text(encoding="utf-8")
checks, at, rest = nuvio.partition("\n\ndef port():")
space = {"__file__": str(here), "__name__": "stand-ins"}
exec(checks, space)
PROBE, at2, main = space["PROBE"].partition("    // ================================================================ the checks\n")
start = main.index("    public static void main(")
main = main[start:]
if not at or not at2 or main.count("titles(); rule(); history(); seasons(); seen(); asking(); passes(); turns(); people(); opening(); yourLists();") != 1:
    raise SystemExit("FAILED: nuvio_connect_probe isn't as it was")

SIMKL = r"""    // ---------------------------------------------------------------- the pretend Simkl, as its pages describe it
    static final Tracker S = Tracker.SIMKL;
    static final String CLIENT = "a-number-that-isnt-real";
    static final Map<String, String> moved2 = new TreeMap<>(); // "movies.all" -> when
    static final List<String> stopped = new ArrayList<>(), shows = new ArrayList<>(), anime = new ArrayList<>(), ended = Collections.synchronizedList(new ArrayList<String>());
    static String device, sPass, sAgain, poll; static int sDown, sPasses, lasts, clock; static boolean sEmpty, renews; static String wrongNumber;
    static final Map<String, Runnable> meantime = new ConcurrentHashMap<>();
    static String when(long ago) { return java.time.Instant.ofEpochMilli(NOW - ago).truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString(); }
    static void moves(String... what) { for (String w : what) moved2.put(w, when(-1000L * ++clock)); }
    static Map<String, String> form(String s) { Map<String, String> m = new TreeMap<>(); if (!s.isEmpty()) for (String p : s.split("&")) { int i = p.indexOf('='); m.put(p.substring(0, i), java.net.URLDecoder.decode(p.substring(i + 1), StandardCharsets.UTF_8)); } return m; }
    static void simkl(HttpExchange x) throws IOException {
        URI u = x.getRequestURI(); String path = u.getPath(), body = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8); Map<String, String> q = form(u.getRawQuery() == null ? "" : u.getRawQuery()), f = form(body);
        asked.add(path + (f.containsKey("grant_type") ? " " + f.get("grant_type").replaceAll(".*:", "") : ""));
        if (!CLIENT.equals(q.get("client_id")) || !"vesper-home".equals(q.get("app-name")) || q.get("app-version") == null || q.size() != 3) wrong.add("not who's asking: " + u);
        if (!String.valueOf(x.getRequestHeaders().getFirst("User-Agent")).startsWith("VesperHome/")) wrong.add("no app's name");
        for (String secret : new String[] {device, sPass, sAgain}) if (secret != null && u.toString().contains(secret)) wrong.add("a secret in the address: " + u);
        Runnable r = meantime.remove(path); if (r != null) r.run();
        if (sDown != 0) { say(x, sDown, "<html>no</html>"); return; }
        if (path.startsWith("/oauth2/")) {
            if (!x.getRequestMethod().equals("POST") || !"application/x-www-form-urlencoded".equals(x.getRequestHeaders().getFirst("Content-Type")) || !CLIENT.equals(f.get("client_id")) || f.containsKey("client_secret")) wrong.add("not the way to sign in: " + path + " " + body);
            if (wrongNumber != null) { say(x, 401, "{\"error\":\"invalid_client\"}"); return; }
            if (path.equals("/oauth2/device")) {
                if (!"media:read".equals(f.get("scope"))) wrong.add("asks for more than reading: " + f.get("scope"));
                device = "device+secret/" + ++sPasses; poll = "authorization_pending";
                say(x, 200, "{\"device_code\":\"" + device + "\",\"user_code\":\"BDWP-HQPK\",\"verification_uri\":\"https://simkl.com/pin\",\"verification_uri_complete\":\"https://simkl.com/pin?user_code=BDWP-HQPK\",\"expires_in\":900,\"interval\":5}"); return;
            }
            if (path.equals("/oauth2/revoke")) { ended.add(f.get("token")); say(x, 200, "{}"); return; }
            if ("refresh_token".equals(f.get("grant_type"))) { if (!f.get("refresh_token").equals(sAgain)) { say(x, 400, "{\"error\":\"invalid_grant\"}"); return; } pass2(x, false); return; }
            if (!String.valueOf(f.get("device_code")).equals(device)) { say(x, 400, "{\"error\":\"invalid_grant\"}"); return; }
            if (poll != null) { say(x, 400, "{\"error\":\"" + poll + "\",\"error_description\":\"x\"}"); return; }
            pass2(x, true); return;
        }
        if (!x.getRequestMethod().equals("GET") || !body.isEmpty()) wrong.add("it only reads: " + path);
        if (!("Bearer " + sPass).equals(x.getRequestHeaders().getFirst("Authorization"))) { say(x, 401, "{\"error\":\"user_token_failed\"}"); return; }
        if (path.equals("/sync/activities")) {
            StringBuilder b = new StringBuilder("{\"all\":\"" + when(0) + "\"");
            for (String k : new String[] {"tv_shows", "anime", "movies"}) { b.append(",\"").append(k).append("\":{"); String s = ""; for (String w : new String[] {"all", "rated_at", "playback", "plantowatch", "watching", "completed", "hold", "dropped", "removed_from_list"}) { String v = moved2.get(k + "." + w); b.append(s).append('"').append(w).append("\":").append(v == null ? "null" : "\"" + v + "\""); s = ","; } b.append('}'); }
            say(x, 200, b + "}"); return;
        }
        if (path.equals("/sync/playback")) { say(x, 200, sEmpty ? "null" : "[" + String.join(",", stopped) + "]"); return; }
        if (path.equals("/sync/all-items/shows/watching")) { say(x, 200, sEmpty ? "null" : "{\"shows\":[" + String.join(",", shows) + "]}"); return; }
        if (path.equals("/sync/all-items/anime/watching")) { say(x, 200, sEmpty ? "[]" : "{\"anime\":[" + String.join(",", anime) + "]}"); return; }
        wrong.add("not on its pages: " + path); say(x, 404, "{}");
    }
    static void pass2(HttpExchange x, boolean first) throws IOException { sPass = "pass+" + ++sPasses; if (first) sAgain = "again+" + sPasses; say(x, 200, "{\"access_token\":\"" + sPass + "\",\"token_type\":\"Bearer\",\"expires_in\":" + lasts + ",\"refresh_token\":\"" + sAgain + "\",\"scope\":\"media:read\"}"); }

    /** "tt1" or "tmdb:1" as Simkl has it: every number is a text. */
    static String numbers(String id) { return "\"ids\":{\"simkl\":53536,\"slug\":\"x\"," + (id.startsWith("tt") ? "\"imdb\":\"" + id + "\"" : id.startsWith("tmdb:") ? "\"tmdb\":\"" + id.substring(5) + "\"" : "\"mal\":\"7\"") + "}"; }
    /** Stopped at {@code share} percent, so long ago. A film without a season; {@code more}: what an anime has too. */
    static void stop(String kind, String id, int s, int e, double share, long ago, String more) {
        boolean film = e == 0 && s == 0;
        stopped.add("{\"id\":" + (stopped.size() + 1) + ",\"progress\":" + share + ",\"paused_at\":\"" + when(ago) + "\",\"type\":\"" + (film ? "movie" : "episode") + "\"" + (film ? "" : ",\"episode\":{\"season\":" + s + ",\"number\":" + e + ",\"title\":\"x\"" + more + "}") + ",\"" + kind + "\":{\"title\":\"x\",\"year\":2020," + numbers(id) + "}}");
        moves(kind.equals("movie") ? "movies.all" : kind.equals("show") ? "tv_shows.all" : "anime.all");
    }
    static void stop(String id, int s, int e, double share, long ago) { stop(e == 0 && s == 0 ? "movie" : "show", id, s, e, share, ago, ""); }
    /** Watched up to {@code did}, and {@code next} (null: up to date). */
    static void watching(boolean isAnime, String id, String did, String next, long ago, int of, String kind) {
        (isAnime ? anime : shows).add("{\"added_to_watchlist_at\":\"" + when(90 * DAY) + "\",\"last_watched_at\":" + (did == null ? "null" : "\"" + when(ago) + "\"") + ",\"user_rated_at\":null,\"status\":\"watching\",\"user_rating\":null,\"last_watched\":" + (did == null ? "null" : "\"" + did + "\"") + ",\"next_to_watch\":" + (next == null ? "null" : "\"" + next + "\"") + ",\"watched_episodes_count\":3,\"total_episodes_count\":" + of + ",\"not_aired_episodes_count\":0" + (kind == null ? "" : ",\"anime_type\":\"" + kind + "\"") + ",\"show\":{\"title\":\"x\",\"year\":2020," + numbers(id) + "}}");
        moves(isAnime ? "anime.watching" : "tv_shows.watching", isAnime ? "anime.all" : "tv_shows.all");
    }
    static void watching(String id, String did, String next, long ago) { watching(false, id, did, next, ago, 10, null); }

    static void tv(String names) throws Exception {
        for (Profiles.Profile p : c == null ? new ArrayList<Profiles.Profile>() : Profiles.list(c)) S.forget(c, p.id);
        settle(); home(names); java.lang.reflect.Field f = Tracker.class.getDeclaredField("passes"); f.setAccessible(true); ((Map) f.get(S)).clear();
        moved2.clear(); stopped.clear(); shows.clear(); anime.clear(); ended.clear(); meantime.clear(); sDown = 0; lasts = 604800; sEmpty = false; wrongNumber = null; up += Tracker.REST; asked.clear(); asks = 0;
    }
    static void again2() throws Exception { for (SharedPreferences p : c.files.values()) ((Prefs) p).restart(); java.lang.reflect.Field f = Tracker.class.getDeclaredField("passes"); f.setAccessible(true); ((Map) f.get(S)).clear(); f = NuvioConnect.class.getDeclaredField("tidy"); f.setAccessible(true); f.set(null, false); }
    static NuvioAccount.Pass yes() throws Exception { Tracker.Code k = S.code(c); eq(null, S.yes(c, k), "not said yet"); poll = null; NuvioAccount.Pass p = S.yes(c, k); truth(p != null, "yes"); return p; }
    static boolean join(String id, NuvioAccount.Pass p) { return S.connect(c, id, p, Profiles.revision(c), Backup.restoreGeneration()); }
    static void on(String who) throws Exception { String id = ids.get(who); truth(join(id, yes()), "kept"); if (id.equals(Profiles.activeId(c))) look(true); }
    static int later() throws Exception { up += Tracker.REST; return look(false); }
    static String box() { return dir("own").list().length + " " + c.getSharedPreferences("simkl_p1", 0).getAll().keySet(); }

    // ================================================================ the checks
    static void codes() throws Exception {
        tv(""); eq(9, look(true), "not connected: nothing is asked"); eq(0, asked.size(), "at all"); eq(NuvioConnect.OFF, S.status(c, "p1"), "off");
        Tracker.Code k = S.code(c); eq("BDWP-HQPK simkl.com/pin https://simkl.com/pin?user_code=BDWP-HQPK 5000", k.text + " " + k.page + " " + k.link + " " + k.every, "what to show"); eq(up + 900_000, k.until, "a quarter of an hour, by the clock that doesn't jump");
        eq(null, S.yes(c, k), "not yet"); poll = "slow_down"; eq(null, S.yes(c, k), "too quick"); eq(10_000L, k.every, "slower from now on"); sDown = 503; eq(null, S.yes(c, k), "down: again in a moment"); sDown = 429; eq(null, S.yes(c, k), "too busy: again"); sDown = 0;
        for (String over : new String[] {"expired_token", "invalid_grant"}) { poll = over; try { S.yes(c, k); truth(false, over); } catch (Tracker.Over ok) { n++; } }
        poll = "authorization_pending"; int before = asked.size(); up += 900_000; try { S.yes(c, k); truth(false, "a no isn't said either: over by itself"); } catch (Tracker.Over ok) { n++; } eq(before, asked.size(), "without asking");
        wrongNumber = "x"; try { S.code(c); truth(false, "Simkl doesn't know Vesper's number"); } catch (IOException ok) { n++; } wrongNumber = null; sDown = 500; try { S.code(c); truth(false, "down"); } catch (IOException ok) { eq("null null", ok.getMessage() + " " + ok.getCause(), "the error says nothing"); } sDown = 0;
        k = S.code(c); wrongNumber = "x"; try { S.yes(c, k); truth(false, "its number was taken away"); } catch (Tracker.Over ok) { n++; } wrongNumber = null;
        NuvioAccount.Pass p = yes(); eq("0 []", box(), "a yes alone keeps nothing"); truth(Math.abs(p.until - System.currentTimeMillis() - 604_800_000L) < 5000, "a week"); eq("[]", "" + logged, "nothing in a log");
    }

    static void row2() throws Exception {
        tv(""); onTv(NUVIO, "From the player", 3 * MIN); onTv(OTHER, "From another app", 4 * MIN);
        stop("tt1", 0, 0, 40, 5 * MIN); stop("tt100", 1, 4, 25.5, 6 * MIN); watching("tt101", "S01E05", "S01E06", 7 * MIN); watching("tt105", "S04E06", null, 8 * MIN); watching("tt102", null, "S01E01", 9 * MIN); on("");
        eq("From another app, Film One, Show S1 E4, Ended S1 E6", row(), "stopped halfway, and what's next; not what they're up to date with or never began; in the place of the player's own");
        Nuvio.Item film = item("Film One"), show = item("Show"), next = item("Ended"); eq(true, film.shareOnly, "only the share is known"); truth(Math.abs(film.progress() - 0.4f) < 0.001 && Math.abs(show.progress() - 0.255f) < 0.001, "40%, 25.5%"); eq(Nuvio.Resume.CONTINUE, film.watchNextType, "go on"); eq(Nuvio.Resume.NEXT, next.watchNextType, "next"); eq(0L, next.positionMs, "from the start");
        eq("tt100/series/tt100:1:4/1/4 tt101:1:6", show.account.id + "/" + show.account.type + "/" + show.account.video + "/" + show.account.season + "/" + show.account.episode + " " + next.account.video, "it opens on that episode"); eq(NUVIO, film.pkg, "in their player"); eq(NOW - 5 * MIN, film.engaged - film.engaged % 1000 + (NOW % 1000), "when it was");
        eq("[/oauth2/device, /oauth2/token device_code, /oauth2/token device_code, /sync/activities, /sync/playback, /sync/all-items/shows/watching]", "" + asked, "no anime ever: not asked for");
        // one title, both stopped and next: the newest; under two numbers too
        Object[][] both = {{"tt100", 5, "tt100", 3, "Show S2 E2"}, {"tt100", 3, "tt100", 5, "Show S1 E4"}, {"tt100", 3, "tmdb:100", 5, "Show S1 E4"}, {"tmdb:100", 5, "tt100", 3, "Show S2 E2"}};
        for (Object[] x : both) { stopped.clear(); shows.clear(); stop((String) x[0], 1, 4, 50, (Integer) x[1] * MIN); watching((String) x[2], "S02E01", "S02E02", (Integer) x[3] * MIN); later(); eq(x[4], theirs(), "the newest of the two: " + Arrays.toString(x)); }
        // finished, begun by mistake, specials, unknown
        Object[][] one = {{"tt1", 0, 0, 90.0, ""}, {"tt1", 0, 0, 89.9, "Film One"}, {"tt1", 0, 0, 1.9, ""}, {"tt1", 0, 0, 2.0, "Film One"}, {"tt100", 1, 4, 1.0, "Show S1 E4"}, {"tt100", 1, 4, 0.0, ""}, {"tt100", 1, 4, 90.0, "Show S1 E5"}, {"tt100", 1, 10, 97.0, "Show S2 E1"}, {"tt100", 2, 5, 95.0, ""}, {"tt100", 0, 2, 50.0, "Show"}, {"tt100", 0, 2, 95.0, ""}, {"tt999", 1, 1, 50.0, ""}, {"mal", 1, 1, 50.0, ""}, {"tmdb:3", 0, 0, 50.0, "Film Three"}};
        for (Object[] x : one) { stopped.clear(); shows.clear(); moves("tv_shows.watching"); stop((String) x[0], (Integer) x[1], (Integer) x[2], (Double) x[3], 5 * MIN); later(); eq(x[4], theirs(), "stopped " + Arrays.toString(x)); }
        stopped.clear(); stop("tt100", 0, 2, 50, MIN); later(); show = item("Show"); eq("", show.account.video, "a special: no episode to open on, its page"); eq(false, show.numbered, "nor a number to read");
        watching("tt100", "S01E04", "S01E05", 9 * MIN); stopped.clear(); stop("tt100", 0, 2, 95, MIN); later(); eq("Show S1 E5", theirs(), "a special you finished: on with the series"); shows.clear(); moves("tv_shows.watching");
        stopped.clear(); stop("tt100", 1, 0, 50, MIN); later(); eq("Show", theirs(), "an episode without its number"); eq("|0|0", item("Show").account.video + "|" + item("Show").account.season + "|" + item("Show").account.episode, "its page");
        watching("tt101", "", "S01E01", MIN); later(); eq("Show", theirs(), "on the list, never begun");
        // long ago, and no more than twelve
        stopped.clear(); stop("tt1", 0, 0, 50, 61 * DAY); stop("tt2", 0, 0, 50, 59 * DAY); later(); eq("From another app, Film Two", row(), "two months"); stopped.clear(); for (int i = 10; i < 40; i++) stop("tt" + i, 0, 0, 50, i * MIN); later(); eq("Film 10, Film 11, Film 12, Film 13, Film 14, Film 15, Film 16, Film 17, Film 18, Film 19, Film 20, Film 21", theirs(), "the newest twelve"); row(); eq(13, last.continueWatching.size(), "next to the other app's");
        // an account with nothing in it can say null
        sEmpty = true; moves("movies.all", "tv_shows.watching", "anime.watching"); later(); eq("From another app", row(), "nothing in it: nothing of the player's either"); sEmpty = false;
        tv(""); watching("tt101", "S01E05", "S01E06", 7 * MIN); c.pm.has.clear(); on(""); eq("Ended S1 E6", row(), "no player here at all"); eq(U.NUVIO, item("Ended").pkg, "as every title from TMDB");
        tv(""); c.pm.has.clear(); c.pm.has.add(U.STREMIO); U.prefs(c).edit().putString(U.P_PLAYER_PKG, U.STREMIO).apply(); onTv(U.STREMIO, "From Stremio", MIN); onTv(OTHER, "From another app", 2 * MIN); stop("tt1", 0, 0, 40, 5 * MIN); on(""); eq("From another app, Film One", row(), "another player: its own list makes place"); eq(U.STREMIO, item("Film One").pkg, "and it opens there");
        for (int bad = 0; bad < 4; bad++) { tv(""); stop("tt1", 0, 0, 40, 5 * MIN); on(""); eq("Film One", row(), "there"); stopped.set(0, bad == 0 ? "{\"progress\":50}" : bad == 1 ? "7" : bad == 2 ? stopped.get(0).replaceFirst("\"paused_at\":\"[^\"]*\"", "\"paused_at\":\"soon\"") : stopped.get(0).replace("\"tt1\"", "null")); moves("movies.all"); eq(NuvioConnect.CHANGED, later(), "read"); eq("", row(), "what makes no sense isn't there: " + bad); }
    }
    /** The titles from the account alone. */
    static String theirs() { row(); last.continueWatching.removeIf(it -> it.account == null); return names(last); }

    static void cartoons() throws Exception {
        tv(""); show(300, "tt300", "One season", "1:24", "1:24", null, 16); show(301, "tt301", "Two seasons", "1:12 2:12", "2:12", null, 16);
        watching(true, "tt300", "E4", "E5", 5 * MIN, 24, "tv"); watching(true, "tt301", "E4", "E5", 6 * MIN, 12, "tv"); watching(true, "tt1", "E1", "E2", 7 * MIN, 1, "movie"); on("");
        eq("One season S1 E5, Two seasons", row(), "a number only when there's one season with as many episodes; a film isn't next"); Nuvio.Item two = item("Two seasons"); eq("|false|0|0", two.account.video + "|" + two.numbered + "|" + two.account.season + "|" + two.account.episode, "its page"); eq("tt300:1:5", item("One season").account.video, "that episode");
        anime.clear(); watching(true, "tmdb:100", "E1", "E2", MIN, 1, "movie"); later(); eq("", row(), "a film's number isn't that of the series that happens to have it"); anime.clear(); watching(true, "tt300", "E4", "E5", 5 * MIN, 12, "tv"); later(); eq("One season", row(), "as many as TMDB has, or it's another part of it");
        anime.clear(); moves("anime.watching"); stop("anime", "tt301", 1, 3, 40, MIN, ",\"tvdb_season\":2,\"tvdb_number\":3"); later(); eq("Two seasons S2 E3", row(), "stopped halfway: the numbers of the whole series"); stopped.clear(); stop("anime", "tt301", 1, 3, 40, MIN, ""); later(); two = item("Two seasons"); eq("|false|0|0", two.account.video + "|" + two.numbered + "|" + two.account.season + "|" + two.account.episode, "its own can be any part's: no number, and its page"); stopped.clear(); stop("anime", "tt301", 1, 3, 40, MIN, ",\"tvdb_season\":0,\"tvdb_number\":3"); later(); eq("Two seasons", row(), "half a number is none"); stopped.clear(); stop("anime", "tt301", 1, 3, 95, MIN, ""); later(); eq("", row(), "finished, and nothing says what's after it");
        stopped.clear(); stopped.add("{\"id\":1,\"progress\":50,\"paused_at\":\"" + when(MIN) + "\",\"type\":\"episode\",\"episode\":{\"season\":1,\"number\":1},\"anime\":{\"title\":\"x\",\"anime_type\":\"movie\"," + numbers("tt1") + "}}"); moves("anime.all"); later(); eq("Film One", row(), "an anime film is a film");
    }

    static void asking2() throws Exception {
        tv(""); stop("tt1", 0, 0, 40, 5 * MIN); watching("tt101", "S01E05", "S01E06", 7 * MIN); on(""); asked.clear();
        eq("", stays(40 * MIN, 0), "Home stays on screen, nobody at the remote"); eq(0, asked.size(), "Simkl doesn't want that: nothing");
        button(); eq(1, asked.size(), "a button after more than a quarter of an hour: at once"); stays(40 * MIN, up); eq(1, asked.size(), "and not again without one"); asked.clear(); for (int i = 0; i < 60; i++) { button(); stays(MIN, up); } eq(4, asked.size(), "a button every minute, for an hour: four times"); up += Tracker.REST; look(); asked.clear();
        // the row is Simkl's, and the Watchlist is one with Nuvio's: that one still comes by itself
        tv("Alex"); connect("Alex=n-alex"); on("Alex"); OneList.start(c, "p1"); NuvioConnect.lookAll(c, null); settle(); stays(10 * MIN, up); asked.clear(); stays(MIN, up); eq(1, count("sync_get_library_delta_cursor"), "the Watchlist's number"); eq(2, asked.size(), "and nothing of Simkl's, nor Nuvio's row");
        asked.clear(); OneList.stop(c, "p1"); NuvioConnect.disconnect(c); settle(); stays(20 * MIN, up); eq(0, count("/sync"), "Nuvio disconnected in Settings: Simkl still only at a button"); button(); truth(count("/sync") > 0, "and then at once");
        tv(""); stop("tt1", 0, 0, 40, 5 * MIN); watching("tt101", "S01E05", "S01E06", 7 * MIN); on(""); asked.clear();
        eq(9, look(), "within a quarter of an hour it doesn't ask"); eq(0, asked.size(), "anything"); eq(NuvioConnect.SAME, later(), "after that"); eq("[/sync/activities]", "" + asked, "only whether something changed"); asked.clear();
        eq(NuvioConnect.SAME, look(true), "back from the player: at once"); stop("tt2", 0, 0, 40, MIN); asked.clear(); eq(NuvioConnect.CHANGED, look(true), "something new"); eq("[/sync/activities, /sync/playback]", "" + asked, "only that list"); eq("Film Two, Film One, Ended S1 E6", row(), "there, next to the rest");
        for (String k : new String[] {"tv_shows.completed", "tv_shows.hold", "tv_shows.dropped", "tv_shows.removed_from_list", "tv_shows.watching", "tv_shows.plantowatch"}) { asked.clear(); moves(k); later(); eq("[/sync/activities, /sync/all-items/shows/watching]", "" + asked, k + ": off the list somewhere else"); }
        asked.clear(); moves("tv_shows.rated_at", "movies.rated_at"); later(); eq("[/sync/activities]", "" + asked, "a rating isn't ours");
        shows.clear(); moves("tv_shows.dropped"); eq(NuvioConnect.CHANGED, later(), "dropped on simkl.com"); eq("Film Two, Film One", row(), "gone here"); stopped.clear(); moves("movies.all"); later(); eq("", row(), "all of it");
        // down, halfway down, sent elsewhere
        stop("tt1", 0, 0, 40, 5 * MIN); later(); sDown = 503; moves("movies.all"); eq(NuvioConnect.NO_ANSWER, later(), "down"); eq("Film One", row(), "the last list stays"); asked.clear(); eq(NuvioConnect.NO_ANSWER, look(), "no answer: again after a minute, not a quarter of an hour"); eq(9, look(false), "not sooner"); sDown = 0; eq(NuvioConnect.ON, S.status(c, "p1"), "still connected");
        stopped.clear(); stop("tt2", 0, 0, 40, 5 * MIN); watching("tt101", "S01E05", "S01E06", 7 * MIN); meantime.put("/sync/all-items/shows/watching", () -> sDown = 500); eq(NuvioConnect.NO_ANSWER, later(), "down in the middle"); eq("Film One", row(), "nothing half"); sDown = 0; eq(NuvioConnect.CHANGED, look(), "then all of it"); eq("Film Two, Ended S1 E6", row(), "at once");
        // nothing opened: Home comes up without asking. The player opened from Vesper: at once
        c.pm.has.add(OTHER); NuvioConnect.cameBack(); Apps.launchPackage(c, OTHER); eq(false, NuvioConnect.cameBack(), "another app"); Apps.launchPackage(c, NUVIO); eq(true, NuvioConnect.cameBack(), "the player"); eq("[]", "" + logged, "nothing in a log");
        tv(""); c.pm.has.add(U.STREMIO); U.prefs(c).edit().putString(U.P_PLAYER_PKG, U.STREMIO).apply(); Apps.launchPackage(c, U.STREMIO); eq(false, NuvioConnect.cameBack(), "nobody connected"); on(""); Apps.launchPackage(c, U.STREMIO); eq(true, NuvioConnect.cameBack(), "Stremio as the player");
    }

    static void passes2() throws Exception {
        tv(""); stop("tt1", 0, 0, 40, 5 * MIN); on(""); String raw = new String(Files.readAllBytes(dir("own").listFiles()[0].toPath()), StandardCharsets.ISO_8859_1); truth(!raw.contains(sPass) && !raw.contains(sAgain) && !raw.contains("again"), "not readable on the TV"); eq(1, dir("own").list().length, "one file"); eq("[simkl_p1]", "" + KEYS.keySet(), "its own key"); for (String f : c.files.keySet()) truth(!("" + c.getSharedPreferences(f, 0).getAll()).contains(sAgain), "nor in " + f);
        again2(); eq(NuvioConnect.SAME, later(), "Vesper started again: still signed in"); eq("Film One", row(), "with the list");
        String old = sPass; sPass = "another"; asked.clear(); eq(NuvioConnect.SAME, later(), "Simkl wants a new one"); eq("[/sync/activities, /oauth2/token refresh_token, /sync/activities]", "" + asked, "renewed once"); truth(!old.equals(sPass), "new"); again2(); asked.clear(); later(); eq("[/sync/activities]", "" + asked, "and kept");
        tv(""); lasts = 30; stop("tt1", 0, 0, 40, 5 * MIN); on(""); asked.clear(); lasts = 604800; later(); eq("[/oauth2/token refresh_token, /sync/activities]", "" + asked, "about to end: renewed first");
        sPass = "another"; meantime.put("/oauth2/token", () -> sDown = 503); eq(NuvioConnect.NO_ANSWER, later(), "down just when it's renewed"); sDown = 0; eq(NuvioConnect.ON, S.status(c, "p1"), "down isn't the end"); eq(NuvioConnect.SAME, look(), "and goes on");
        full = true; sPass = "yet another"; eq(NuvioConnect.SAME, later(), "a full TV: it works"); full = false; again2(); eq(NuvioConnect.SAME, later(), "and after a restart it's renewed again, with what was kept");
        full = true; sPass = "one more"; eq(NuvioConnect.SAME, later(), "full again"); full = false; asked.clear(); eq(NuvioConnect.SAME, later(), "there's room"); eq("[/sync/activities]", "" + asked, "nothing to renew"); again2(); asked.clear(); eq(NuvioConnect.SAME, later(), "started again"); eq("[/sync/activities]", "" + asked, "the one it had is written down by then");
        again2(); keyless = true; eq(NuvioConnect.NO_ANSWER, later(), "Android's keys aren't there yet, just after a start"); eq(NuvioConnect.ON, S.status(c, "p1"), "that's no sign-out"); eq("Film One", row(), "and the list stays"); keyless = false; eq(NuvioConnect.SAME, later(), "there they are");
        // Simkl ended it
        sPass = sAgain = "gone"; eq(NuvioConnect.NO_ANSWER, later(), "ended"); eq(NuvioConnect.SIGN_IN, S.status(c, "p1"), "sign in again"); eq("Film One", row(), "the last list stays"); asked.clear(); later(); eq("[]", "" + asked, "nothing to ask with"); again2(); eq(NuvioConnect.SIGN_IN, S.status(c, "p1"), "also after a restart"); on(""); eq(NuvioConnect.ON, S.status(c, "p1"), "back"); eq("Film One", row(), "again");
        KEYS.clear(); again2(); eq(NuvioConnect.NO_ANSWER, later(), "the TV has no key to it"); eq(false, NuvioConnect.SIGN_IN == S.status(c, "p1"), "Android may not be awake yet"); for (int i = 0; i < SignIn.GIVE_UP; i++) later(); eq(NuvioConnect.SIGN_IN, S.status(c, "p1"), "sign in again");
        for (int i = 0; i < 3; i++) { tv(""); keyless = i == 0; full = i == 1; stuck = i == 2; NuvioAccount.Pass p = yes(); eq(false, join("p1", p), "it can't be kept safe"); keyless = full = stuck = false; settle(); again2(); eq("0 []", box(), "so nothing is: " + i); eq(NuvioConnect.OFF, S.status(c, "p1"), "off"); eq("[" + p.refresh + "]", "" + ended, "and Simkl ends it"); }
    }

    /** What takes a TV a moment never holds up Home: not on the thread that asks, and never under the lock Home needs. */
    static void waiting() throws Exception {
        tv(""); stop("tt1", 0, 0, 40, 5 * MIN); Thread one = NuvioConnect.ONE.submit(Thread::currentThread).get(); List<String> bad = Collections.synchronizedList(new ArrayList<>()); int[] times = {0}; boolean[] first = {true};
        atKeys = a -> { times[0]++; if (Thread.currentThread() != one) bad.add("on another thread"); if (Thread.holdsLock(Profiles.class)) bad.add("under the lock"); if (first[0] && S.on(c, "p1")) bad.add("connected before its sign-in is there"); };
        try {
            on(""); first[0] = false; again2(); later(); CountDownLatch go = new CountDownLatch(1); NuvioConnect.ONE.execute(() -> { try { go.await(); } catch (InterruptedException e) { } });
            S.forget(c, "p1"); eq("1 []", box(), "gone at once, the sign-in in a moment"); eq("", row(), "Home doesn't wait for it"); go.countDown(); settle(); eq("0 []", box(), "there");
            on(""); settle(); NuvioConnect.clear(c); settle(); eq("[]", "" + bad, "never in the way"); truth(times[0] >= 5, "and it was looked at");
        } finally { atKeys = a -> { }; }
    }

    static void leaving() throws Exception {
        tv(""); onTv(NUVIO, "From the player", 3 * MIN); stop("tt1", 0, 0, 40, 5 * MIN); on(""); eq("Film One", row(), "Simkl's"); String token = sAgain; int t = NuvioConnect.turn(), heard = HomeActivity.heard; U.prefs(c).edit().putString(U.P_FY_CACHE, "Because").apply();
        S.forget(c, "p1"); settle(); eq("From the player", row(), "disconnected: the player's own again"); eq("0 []", box(), "nothing left"); eq("[]", "" + KEYS.keySet(), "nor the key"); java.lang.reflect.Field f = Tracker.class.getDeclaredField("passes"); f.setAccessible(true); eq("{}", "" + f.get(S), "nor in memory"); eq("[" + token + "]", "" + ended, "ended there"); truth(t != NuvioConnect.turn() && HomeActivity.heard == heard + 1, "Home reads again"); truth(!U.prefs(c).contains(U.P_FY_CACHE), "and For you is made again"); eq(9, look(true), "nothing is asked");
        tv(""); stop("tt1", 0, 0, 40, 5 * MIN); on(""); stuck = true; S.forget(c, "p1"); settle(); stuck = false; again2(); eq("0 []", box(), "also on a full TV");
        // Vesper stopped just when you disconnected: the sign-in is still there when it starts
        tv(""); on(""); row(); File own = dir("own").listFiles()[0]; byte[] text = Files.readAllBytes(own.toPath()); Map<String, Key> keys = new HashMap<>(KEYS); S.forget(c, "p1"); settle(); Files.write(own.toPath(), text); KEYS.putAll(keys); ended.clear(); row(); settle(); eq("1 []", box(), "only when it starts"); again2(); row(); settle(); eq("0 [] [" + sAgain + "]", box() + " " + ended, "it goes then, and Simkl ends it"); eq("[]", "" + KEYS.keySet(), "its key too");
        // disconnected, or connected as someone else, while Simkl answers
        for (String at : new String[] {"/sync/activities", "/sync/playback", "/oauth2/token"}) { tv(""); stop("tt1", 0, 0, 40, 5 * MIN); on(""); moves("movies.all"); if (at.startsWith("/oauth2")) sPass = "another"; meantime.put(at, () -> S.forget(c, "p1")); asked.clear(); later(); if (at.equals("/sync/activities")) eq(0, count("/sync/playback"), "nothing more is asked"); settle(); again2(); eq("0 []", box(), "stays disconnected: " + at); eq("", row(), "nothing"); }
        tv(""); stop("tt1", 0, 0, 40, 5 * MIN); on(""); NuvioAccount.Pass other = new NuvioAccount.Pass(sPass, sAgain, NOW + DAY, "", ""); moves("movies.all"); Thread[] second = {null}; meantime.put("/sync/playback", () -> { second[0] = new Thread(() -> join("p1", other)); second[0].start(); try { Thread.sleep(50); } catch (InterruptedException e) { } }); later(); second[0].join(); eq("", row(), "a late answer of the first isn't the second's"); stopped.clear(); stop("tt2", 0, 0, 40, 5 * MIN); look(true); eq("Film Two", row(), "its own is");
    }

    static void people2() throws Exception {
        tv("Alex Sam"); onTv(NUVIO, "From the player", 3 * MIN); row(); stop("tt1", 0, 0, 40, 5 * MIN); see("Sam"); on("Sam"); eq("Film One", row(), "Sam's"); see("Alex"); eq("From the player", row(), "Alex has their own"); asked.clear(); eq(9, look(true), "and isn't asked for"); eq(0, asked.size(), "at all");
        Nuvio.Result r = last; Profiles.switchTo(c, ids.get("Sam")); LastLists.atSwitch(c, r); eq("Film One", names(r), "a switch: at once, without waiting"); Profiles.switchTo(c, ids.get("Alex")); LastLists.atSwitch(c, r); eq("From the player", names(r), "and back: nothing of Sam's");
        // Sam watched the same film in another app, and later: that's Sam's, and Alex keeps their own (Codex, 29 December)
        tv("Alex Sam"); onTv(OTHER, "Of everyone", 9 * MIN); row(); stop("tt1", 0, 0, 40, 5 * MIN); see("Alex"); on("Alex"); eq("Film One, Of everyone", row(), "Alex's, from Simkl"); see("Sam"); row(); onTv(OTHER, "Film One", MIN); eq("Film One, Of everyone", row(), "Sam's, in the other app"); truth(last.continueWatching.get(0).account == null, "from there"); r = last; Profiles.switchTo(c, ids.get("Alex")); LastLists.atSwitch(c, r); eq("Film One, Of everyone", names(r), "a switch: Alex has theirs"); truth(r.continueWatching.get(0).account != null, "from Simkl"); eq("Film One, Of everyone", row(), "and when it's read"); truth(last.continueWatching.get(0).account != null, "from Simkl too"); see("Sam"); eq("Film One, Of everyone", row(), "Sam's stays Sam's"); truth(last.continueWatching.get(0).account == null, "from the app");
        // Nuvio Connect stays underneath
        tv("Alex Sam"); watch(1, "tt2", 0, 0, 0.5, MIN); watch(2, "tt100", 1, 1, 0.5, MIN); connect("Alex=n-alex Sam=n-sam"); see("Alex"); eq("Film Two", row(), "from Nuvio"); stop("tt1", 0, 0, 40, 5 * MIN); on("Alex"); eq("Film One", row(), "Simkl instead, for Alex"); see("Sam"); eq("Show S1 E1", row(), "Sam's still from Nuvio"); see("Alex"); asked.clear(); later(); eq("[/sync/activities]", "" + asked, "Nuvio isn't asked for Alex"); S.forget(c, ids.get("Alex")); eq("Film Two", row(), "disconnected: Nuvio's again");
        on("Alex"); asked.clear(); NuvioConnect.lookAll(c, null); settle(); truth(count("/sync/activities") == 1 && count("sync_pull_profiles") > 0, "everyone at once: each from their own");
        // someone goes, people switched off, a backup put back
        tv("Alex Sam"); on("Alex"); on("Sam"); S.forget(c, ids.get("Sam")); settle(); eq("[simkl_p1]", Arrays.toString(dir("own").list()), "Sam disconnects: Alex's stays"); eq(1, ended.size(), "also at Simkl");
        tv("Alex Sam"); stop("tt1", 0, 0, 40, 5 * MIN); see("Sam"); on("Sam"); String sam = ids.get("Sam"); see("Alex"); Profiles.delete(c, sam); settle(); eq(0, dir("own").list().length, "deleted: the sign-in too"); eq("{}", "" + c.getSharedPreferences("simkl_" + sam, 0).getAll(), "and the list"); eq(1, ended.size(), "Simkl ends it"); Profiles.Profile fresh = Profiles.add(c, "New", 0, ""); eq(sam, fresh.id, "the same number"); eq(false, S.on(c, fresh.id), "starts with nothing"); settle();
        // other people here since you pressed: the number can be someone else's
        tv("Alex Sam"); sam = ids.get("Sam"); int rev = Profiles.revision(c), put = Backup.restoreGeneration(); NuvioAccount.Pass late = yes(); Profiles.delete(c, sam); eq(sam, Profiles.add(c, "New", 0, "").id, "Sam's number is New's now"); eq(false, S.connect(c, sam, late, rev, put), "Sam's yes comes too late"); settle(); eq(false, S.on(c, sam), "New has nothing of it"); eq(0, dir("own").list().length, "nothing is kept"); eq("[" + late.refresh + "]", "" + ended, "and Simkl ends it");
        eq(false, S.connect(c, "p1", yes(), Profiles.revision(c), put - 1), "or a backup was put back"); settle(); eq(0, dir("own").list().length, "the same");
        tv("Alex Sam"); see("Sam"); on("Sam"); Profiles.delete(c, ids.get("Alex")); U.prefs(c).edit().putString(U.P_FY_CACHE, "Because Sam watched").apply(); truth(Profiles.turnOff(c), "people off"); settle(); truth(!U.prefs(c).contains(U.P_FY_CACHE), "nor what was made of it, on the Home everyone has now"); eq(0, dir("own").list().length, "the sign-in of who isn't in the list any more either"); eq("{}", "" + c.getSharedPreferences("simkl_" + ids.get("Sam"), 0).getAll(), "nothing left");
        tv("Alex"); on("Alex"); NuvioConnect.clear(c); settle(); eq("0 []", box(), "a backup put back");
        tv(""); eq("0 []", box(), "never connected"); NuvioConnect.clear(c); S.forget(c, "p1"); settle(); eq(0, asked.size(), "nothing is asked, or written");
    }

    static final String FY = "casa.nuviofy.tv", BEACON = "com.nuvio.livetv", WUPLAY = "app.wuplay.androidtv", STRMR = "com.strmr.tv";
    /** A TV with a player that isn't a Nuvio app, and a Nuvio app next to it that has titles too (Nuviofy and Beacon, Reddit, 31 December). */
    static void beside(String names, String player, boolean fill) throws Exception {
        tv(names); c.pm.has.clear(); c.pm.has.addAll(Arrays.asList(player, BEACON)); U.prefs(c).edit().putString(U.P_NUVIO_PKG, BEACON).putBoolean(U.P_HERO_FILL, fill).apply();
        U.choosePlayer(c, player); eq(player + " " + BEACON, U.playerPkg(c) + " " + U.nuvioPkg(c), "the player, and the Nuvio app");
    }
    /** What "Apps that fill in" lists. */
    static String others() { always = true; try { return "" + Nuvio.otherApps(c); } finally { always = false; asks = 0; } }
    static void off(String pkg) { U.prefs(c).edit().putString(U.P_FILL_OFF, pkg).apply(); }
    static void fill(boolean on) { U.prefs(c).edit().putBoolean(U.P_HERO_FILL, on).apply(); }
    /** The row as Home reads it, each with the app it opens in: f(uviofy), b(eacon), or its name. */
    static String where() { last = HomeActivity.readContinue(c, U.nuvioPkg(c), U.prefs(c).getBoolean(U.P_HERO_FILL, true), new Streaming.Look(true)); return where(last); }
    static String where(Nuvio.Result r) { List<String> s = new ArrayList<>(); for (Nuvio.Item it : r.continueWatching) s.add((it.pkg.equals(FY) ? "f" : it.pkg.equals(BEACON) ? "b" : it.pkg.equals(OTHER) ? "o" : it.pkg) + ":" + it.title); return String.join(", ", s); }
    /** What Settings says it comes from. */
    static String from() { List<String> s = new ArrayList<>(); for (Nuvio.Source x : Nuvio.sources(c, Nuvio.load(c, U.prefs(c).getBoolean(U.P_HERO_FILL, true)))) s.add((x.pkg == null ? x.name : x.pkg.equals(FY) ? "f" : x.pkg.equals(BEACON) ? "b" : "o") + " " + x.titles); Collections.sort(s); return String.join(", ", s); }

    static void notANuvio() throws Exception {
        // the report: Nuviofy, Simkl, Fill in off, and Beacon on the same TV
        beside("", FY, false); onTv(BEACON, "In Beacon", 2 * MIN); onTv(BEACON, "Film One", MIN); onTv(OTHER, "From another app", 3 * MIN); stop("tt1", 0, 0, 40, 5 * MIN); on("");
        eq("f:Film One", where(), "only Simkl's, and it opens in Nuviofy"); eq("Simkl 1", from(), "Settings says the same");
        fill(true); eq("b:In Beacon, o:From another app, f:Film One", where(), "Fill in on: Beacon's too, as any other app's, but what's on both lists opens in Nuviofy");
        eq("Simkl 1, b 1, o 1", from(), "in Settings too"); eq("[" + BEACON + ", " + OTHER + "]", others(), "and it can be turned off there");
        off(BEACON); eq("o:From another app, f:Film One", where(), "turned off there"); eq("Simkl 1, o 1", from(), "not in Settings either"); off(""); fill(false); eq("Simkl 1", from(), "nor with Fill in off"); fill(true);
        stopped.clear(); stop("tt1", 0, 0, 97, 5 * MIN); look(true); eq("b:Film One, b:In Beacon, o:From another app", where(), "finished in Simkl: that takes nothing away"); stopped.clear(); stop("tt1", 0, 0, 40, 5 * MIN); look(true);
        where(); Nuvio.Item film = last.continueWatching.get(2); U.prefs(c).edit().putString(U.P_CW_HIDDEN, HomeActivity.cwHideKey(film) + "=" + (NOW - 2 * MIN)).apply(); eq("b:Film One, b:In Beacon, o:From another app", where(), "taken off Home, and watched in Beacon since: it's back, from there"); fill(false); eq("", where(), "but not with Fill in off");
        stopped.clear(); sEmpty = true; look(true); eq("", where(), "nothing in Simkl: nothing of Beacon's either"); sEmpty = false; S.forget(c, "p1"); settle(); eq("", where(), "no Simkl any more: Fill in off still means off"); eq("", from(), "as Settings says"); fill(true); eq("b:Film One, b:In Beacon, o:From another app", where(), "on: they come"); eq("b 2, o 1", from(), "as Settings says");

        // without Simkl, every player that isn't a Nuvio app: its own titles on the TV
        for (String player : new String[] {FY, OTHER, WUPLAY, STRMR, U.VESPERTV}) for (boolean fill : new boolean[] {false, true}) {
            beside("", player, fill); String its = (player.equals(FY) ? "f" : player.equals(OTHER) ? "o" : player) + ":"; onTv(BEACON, "In Beacon", 2 * MIN); onTv(BEACON, "On both", MIN); onTv("tv.tubi", "On Tubi", 9 * MIN);
            eq(fill ? "b:On both, b:In Beacon, tv.tubi:On Tubi" : "", where(), player + " puts nothing on the TV: Beacon's fill in, or not"); eq(true, NuvioConnect.aside(c), "Beacon is one of the other apps");
            onTv(player, "Its own", 3 * MIN); onTv(player, "On both", 4 * MIN);
            eq(fill ? "b:In Beacon, " + its + "Its own, " + its + "On both, tv.tubi:On Tubi" : its + "Its own, " + its + "On both", where(), player + " has titles of its own: they come either way, and open there");
            tv.removeIf(r -> player.equals(r.get("package_name"))); eq(fill ? "b:On both, b:In Beacon, tv.tubi:On Tubi" : "", where(), "all finished there: Beacon's don't come in their place");
            onTv(player, "Its own", 3 * MIN); off(player); eq(fill ? "b:On both, b:In Beacon, tv.tubi:On Tubi" : "", where(), player + " turned off under the apps that fill in"); off("");
            U.choosePlayer(c, BEACON); eq("b:On both, b:In Beacon" + (fill ? ", " + its + "Its own, tv.tubi:On Tubi" : ""), where(), "Beacon picked: its own row again"); off(BEACON); truth(where().contains("b:On both"), "also when it was turned off before");
        }
        // Simkl goes before all of them, and a Nuvio app as player stays as it was
        for (String player : new String[] {FY, U.STREMIO, OTHER, WUPLAY, STRMR, U.VESPERTV}) { beside("", player, false); onTv(BEACON, "In Beacon", MIN); onTv(player, "Its own", 2 * MIN); stop("tt1", 0, 0, 40, 5 * MIN); on(""); where(); eq("Film One in " + player, names(last) + " in " + last.continueWatching.get(0).pkg, "only Simkl's"); }
        beside("", FY, false); U.choosePlayer(c, BEACON); onTv(BEACON, "In Beacon", MIN); onTv(FY, "In Nuviofy", 2 * MIN); stop("tt1", 0, 0, 40, 5 * MIN); on(""); eq("b:Film One", where(), "Beacon picked: Simkl's open there"); fill(true); eq("f:In Nuviofy, b:Film One", where(), "and Nuviofy's fill in");

        // Vesper picks the Nuvio app itself, and another stands in for it
        beside("", FY, false); U.prefs(c).edit().putString(U.P_NUVIO_PKG, "").apply(); c.pm.has.add(NUVIO); U.clearNuvioCache(); onTv(BEACON, "In Beacon", MIN); onTv(FY, "In Nuviofy", 2 * MIN); eq("f:In Nuviofy", where(), "neither of them"); fill(true); eq("b:In Beacon, f:In Nuviofy", where(), "the one with titles fills in"); eq("[" + FY + ", " + BEACON + "]", others(), "and is the one to turn off");

        // one film under two names: someone else's in the player pushes nothing of yours aside
        for (boolean sams : new boolean[] {false, true}) {
            beside("Alex Sam", FY, true); see("Alex"); Nuvio.Result r = new Nuvio.Result(); r.from = BEACON; r.read = true;
            for (String[] t : new String[][] {{FY, "De Film"}, {BEACON, "Film One"}}) { Nuvio.Item it = new Nuvio.Item(); it.pkg = t[0]; it.title = t[1]; it.type = "movie"; it.imdbId = "tt1"; it.watchNext = true; it.engaged = NOW; it.positionMs = 30 * MIN; it.durationMs = 100 * MIN; r.continueWatching.add(it); if (sams && t[0].equals(FY)) Profiles.markCwNotMine(c, it); }
            NuvioConnect.atSwitch(c, r); Profiles.filterCwForActive(c, r.continueWatching); eq(sams ? "b:Film One" : "f:De Film", where(r), sams ? "Nuviofy's is Sam's: Beacon's stays for Alex" : "both Alex's: the one in Nuviofy");
        }

        // everyone their own: Alex with Simkl, Sam without, Mila with Nuvio Connect
        for (boolean fill : new boolean[] {false, true}) {
            beside("Alex Sam", FY, fill); see("Alex"); onTv(BEACON, "Of both", 9 * MIN); where(); onTv(BEACON, "In Beacon", 2 * MIN); where(); stop("tt1", 0, 0, 40, 5 * MIN); on("Alex");
            String alex = fill ? "b:In Beacon, f:Film One, b:Of both" : "f:Film One", sam = fill ? "b:Sam's, b:Of both" : ""; eq(alex, where(), "Alex's: Simkl's, and Beacon's only with Fill in on"); see("Sam"); eq(fill ? "b:Of both" : "", where(), "Sam has no Simkl, nor what came while Alex was on"); onTv(BEACON, "Sam's", MIN); eq(sam, where(), "Sam's, from Beacon");
            Nuvio.Result r = last; Profiles.switchTo(c, ids.get("Alex")); LastLists.atSwitch(c, r); eq(alex, where(r), "a switch: at once Alex's"); eq(alex, where(), "and when it's read"); r = last; Profiles.switchTo(c, ids.get("Sam")); LastLists.atSwitch(c, r); eq(sam, where(r), "back to Sam: at once"); eq(sam, where(), "and when it's read");
            tv.clear(); eq(fill ? "b:Sam's" : "", where().replace(", b:Of both", ""), "Beacon's row empty: Sam's own stays, kept for Sam, but not with Fill in off"); see("Alex"); eq(fill ? "b:In Beacon, f:Film One" : "f:Film One", where().replace(", b:Of both", ""), "the same for Alex");
        }
        // TMDB says nothing at all, and you watch on: where you are now, and nothing goes
        beside("", FY, false); stop("tt1", 0, 0, 40, 9 * MIN); watching("tt101", "S01E05", "S01E06", 7 * MIN); on(""); eq("f:Ended, f:Film One", where(), "before"); eq("E6", last.continueWatching.get(0).episode.replaceAll(".*(E\\d+).*", "$1"), "its next one");
        U.prefs(c).edit().remove("tmdb_key").apply(); stopped.clear(); shows.clear(); stop("tt1", 0, 0, 60, 5 * MIN); watching("tt101", "S01E06", "S01E07", 3 * MIN); eq(NuvioConnect.CHANGED, look(true), "watched on"); eq("f:Ended, f:Film One", where(), "both still there without TMDB");
        eq("E7", last.continueWatching.get(0).episode.replaceAll(".*(E\\d+).*", "$1"), "the one after that"); eq("7 of tt101", last.continueWatching.get(0).account.episode + " of " + last.continueWatching.get(0).account.id, "and OK opens that one"); eq(60, Math.round(100 * last.continueWatching.get(1).progress()), "the film's line too"); eq((NOW - 5 * MIN) / 1000, last.continueWatching.get(1).engaged / 1000, "and when");
        shows.clear(); watching("tt101", "S01E07", "E8", 2 * MIN); look(true); eq("f:Ended, f:Film One", where(), "an episode without its season: it stays"); eq("null 0", last.continueWatching.get(0).episode + " " + last.continueWatching.get(0).account.episode, "and its own page opens"); shows.clear(); watching("tt101", "S01E06", "S01E07", MIN); look(true);
        where(); eq("E7", last.continueWatching.get(0).episode.replaceAll(".*(E\\d+).*", "$1"), "kept so"); U.prefs(c).edit().putString("tmdb_key", "k").apply(); eq("f:Ended, f:Film One", where(), "TMDB back: the same");

        beside("Alex", FY, false); onTv(BEACON, "In Beacon", 2 * MIN); onTv(FY, "In Nuviofy", 3 * MIN); watch(1, "tt2", 0, 0, 0.5, MIN); connect("Alex=n-alex"); see("Alex"); eq("f:Film Two", where(), "Nuvio Connect: Nuviofy goes by that account too, so they open there, in the place of what either puts on the TV");
        U.choosePlayer(c, OTHER); c.pm.has.add(OTHER); onTv(OTHER, "In Jellyfin", 4 * MIN); eq("b:Film Two, o:In Jellyfin", where(), "Jellyfin picked: what you asked for stays and opens in the Nuvio app, where your place is");
    }

    /** The same title in two apps (for everyone): by its number, else by its name. */
    static Nuvio.Item card(String pkg, String title, String kind, String imdb, long tmdb, boolean guessed, long ago) { Nuvio.Item it = new Nuvio.Item(); it.pkg = pkg; it.title = title; it.imdbId = imdb; it.engaged = NOW - ago; if (tmdb > 0) it.matched(tmdb, kind.equals("series")); else it.type = kind; it.guessed = guessed; if (kind.equals("series")) { it.episode = "S1 E1"; it.numbered = true; } return it; }
    static String tidy(Nuvio.Item... all) { List<Nuvio.Item> l = new ArrayList<>(Arrays.asList(all)); HomeActivity.tidyContinue(l); List<String> s = new ArrayList<>(); for (Nuvio.Item it : l) s.add(it.pkg + ":" + it.title); return String.join(" ", s); }
    static void same() throws Exception {
        Object[][] two = { // what the second has, and whether it's the same as "Dune", a film with tt1 and 1
                {"Dune", "movie", "tt1", 1L, false, true}, {"Duin", "movie", "tt1", 0L, false, true}, {"Duin", "movie", null, 1L, false, true}, {"Duin", "movie", "tt9", 1L, false, true}, {"Dune", "movie", "tt2", 2L, false, false}, {"Dune", "movie", "tt2", 0L, false, false}, {"Dune", "movie", null, 2L, false, false}, {"Dune", "series", null, 1L, false, false},
                {"Dune", "movie", null, 2L, true, true}, {"dune ", "movie", null, 0L, false, true}, {"Duin", "movie", null, 0L, false, false}, {"Duin", "movie", null, 1L, true, false}, {"Dune", "movie", "tmdb:2", 0L, false, true}, {"Dune", "series", null, 0L, false, true}};
        for (Object[] x : two) for (int turn = 0; turn < 2; turn++) {
            Nuvio.Item a = card("a", "Dune", "movie", "tt1", 1, false, 5 * MIN), b = card("b", (String) x[0], (String) x[1], (String) x[2], (Long) x[3], (Boolean) x[4], (turn == 0 ? 9 : 1) * MIN);
            eq((Boolean) x[5] ? (turn == 0 ? "a:Dune" : "b:" + x[0]) : turn == 0 ? "a:Dune b:" + x[0] : "b:" + x[0] + " a:Dune", tidy(a, b), "Dune and " + Arrays.toString(x) + ": the one watched last");
        }
        Nuvio.Item a = card("a", "Dune", "movie", "tt1", 1, false, MIN), b = card("a", "Dune", "movie", "tt2", 2, false, 2 * MIN); eq("a:Dune", tidy(a, b), "one app's own list: a name once, as ever"); b.account = new NuvioConnect.Spot("tt2", "movie", "tt2", 0, 0); eq("a:Dune a:Dune", tidy(a, b), "an account's are told apart");
        Nuvio.Item none = card(null, "Dune", "movie", "tt2", 2, false, 3 * MIN); eq("a:Dune null:Dune", tidy(a, none), "without an app");
        // through the row: another app's film that TMDB found by the same number under another name; the newest stays
        tv(""); stop("tt1", 0, 0, 40, 5 * MIN); on(""); film(77, "tt77", "Film One"); onTv(OTHER, "Film One", MIN); tmdb.put("search/movie", "{\"results\":[{\"id\":77,\"title\":\"Film One\"}]}"); eq("Film One", row(), "found by its name only: that's no number, so the name counts"); eq(OTHER, last.continueWatching.get(0).pkg, "watched there last"); tmdb.remove("search/movie");
    }

"""
main = main.replace("titles(); rule(); history(); seasons(); seen(); asking(); passes(); turns(); people(); opening(); yourLists();", "titles(); codes(); row2(); cartoons(); asking2(); passes2(); waiting(); leaving(); people2(); same(); notANuvio();") \
    .replace("everything asked the way Nuvio's page says", "everything asked the way Simkl's pages say") \
    .replace("Nuvio Connect, against a pretend Nuvio and a pretend TMDB", "Simkl, against a pretend Simkl and a pretend TMDB") \
    .replace("i < 2; i++) {\n            final boolean n = i == 0;", "i < 3; i++) {\n            final int n = i;").replace("if (n) nuvio(x); else tmdb(x);", "if (n == 0) nuvio(x); else if (n == 1) tmdb(x); else simkl(x);")
rest = rest.replace("ports = port(), port()", "ports = port(), port(), port()").replace('("https://api.themoviedb.org", ports[1])', '("https://api.themoviedb.org", ports[1]), ("https://api.simkl.com", ports[2]), (\'String APP = ""\', None)') \
    .replace('text = text.replace(host, f"http://127.0.0.1:{p}")', 'text = text.replace(host, f"http://127.0.0.1:{p}" if p else \'String APP = "a-number-that-isnt-real"\')') \
    .replace('"SignIn.java"):', '"SignIn.java", "Tracker.java", "Simkl.java"):').replace("str(ports[1])]", "str(ports[1]), str(ports[2])]")
if rest.count("ports[2]") != 2 or 'String APP = "a-' not in rest or "simkl(x)" not in main:
    raise SystemExit("FAILED: nuvio_connect_probe starts its servers another way now")
space["PROBE"] = PROBE + SIMKL + main
exec("def port():" + rest, space)
