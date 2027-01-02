"""One Watchlist with Nuvio (1.10): the app's own code against a pretend Nuvio and a pretend TMDB on this computer.

OneList.java, Watchlist.java and all of nuvio_connect_probe's files run as they are, over real connections; only the addresses are
changed. The rest of the TV is nuvio_connect_probe's. How the pretend Nuvio keeps what's saved, and that it answers 204 without a
text, was seen with a test account on 29 December 2026. What it can't tell: what other versions of Nuvio make of it.
No account, name or key in here is real.
"""
from pathlib import Path

here = Path(__file__).resolve()
nuvio = (here.parent / "nuvio_connect_probe.py").read_text(encoding="utf-8")
checks, at, rest = nuvio.partition("\n\ndef port():")
space = {"__file__": str(here), "__name__": "stand-ins"}
exec(checks, space)
code = (here.parent.parent / "src/com/vesper/home/OneList.java").read_text(encoding="utf-8")
for part, what in (("private static boolean send(", "NuvioAccount.save(c, user, "), ("private static Watchlist.Result remove(", "NuvioAccount.remove(c, user, ")):
    part = code[code.index(part):].partition("\n    }\n")[0]
    if not 0 < part.find("final String user = NuvioAccount.user(c);") < part.find("state(c, person, start)" if "save" in what else "asItIs(") < part.find(what):
        raise SystemExit("FAILED: whose list it is has to be known before it's looked at: " + what)
PROBE, at2, main = space["PROBE"].partition("    // ================================================================ the checks\n")
main = main[main.index("    public static void main("):]
if not at or not at2:
    raise SystemExit("FAILED: nuvio_connect_probe isn't as it was")


def swap(text, *pairs):
    for a, b in pairs:
        if text.count(a) != 1:
            raise SystemExit("FAILED: nuvio_connect_probe isn't as it was: " + a)
        text = text.replace(a, b)
    return text


space["JSON"]["JSONArray"] = space["put"](space["JSON"]["JSONArray"], "    public JSONArray() {}", "    public String optString(int i) { return \"\" + opt(i); }")
space["FAKE"]["android/widget/Toast.java"] = "package android.widget;\npublic class Toast { public static final int LENGTH_SHORT = 0, LENGTH_LONG = 1; static CharSequence t; public static Toast makeText(android.content.Context c, CharSequence s, int d) { t = s; return new Toast(); } public void show() { com.vesper.home.Probe.said.add(\"\" + t); } }\n"
PROBE = swap(PROBE,
    ('            if (what.endsWith("_delta_cursor")) {', '            if (what.contains("library")) { library(x, what, at, o); return; }\n            if (what.endsWith("_delta_cursor")) {'),
    ("asked.clear(); NuvioConnect.cameBack();", "asked.clear(); NuvioConnect.cameBack(); fresh();"))

LIST = r"""    // ---------------------------------------------------------------- the pretend Nuvio's library, as it was seen with a test account
    public static final List<String> said = Collections.synchronizedList(new ArrayList<String>());
    /** By place: what's saved, "movie|tt1" -> {when, how, its name}. */
    static final Map<Integer, Map<String, String[]>> library = new HashMap<>();
    static final Map<Integer, Integer> changed = new HashMap<>();
    static final List<String> written = Collections.synchronizedList(new ArrayList<String>()); // everything Vesper changed there
    static final Set<String> lost = Collections.synchronizedSet(new HashSet<String>()); // done, and then the line breaks
    static boolean deaf; // says yes and keeps nothing
    static int most, emptyFor; static String lastSaved = "", left; static final List<String> leaves = Collections.synchronizedList(new ArrayList<String>()); // what the next answers leave out, one each
    static void fresh() { library.clear(); changed.clear(); written.clear(); lost.clear(); said.clear(); deaf = false; most = 500; emptyFor = 0; leaves.clear(); left = null; HomeActivity.saw = 0; try { java.lang.reflect.Field f = Watchlist.class.getDeclaredField("changes"); f.setAccessible(true); f.set(null, null); } catch (Exception e) { throw new RuntimeException(e); } }
    static Map<String, String[]> lib(int place) { return library.computeIfAbsent(place, k -> new LinkedHashMap<>()); }
    static void moves(int place) { changed.merge(place, 2, Integer::sum); }
    static final List<Long> turns = Collections.synchronizedList(new ArrayList<Long>());
    static void library(HttpExchange x, String what, int at, JSONObject o) throws IOException, JSONException {
        if (what.endsWith("library_delta_cursor")) turns.add(up); // each turn begins with this
        if (what.equals("sync_get_library_delta_cursor")) { say(x, 200, "" + changed.getOrDefault(at, 0)); return; }
        if (what.equals("sync_pull_library")) {
            List<Map.Entry<String, String[]>> all = new ArrayList<>(lib(at).entrySet()); all.sort((a, b) -> Long.compare(Long.parseLong(b.getValue()[0]), Long.parseLong(a.getValue()[0])));
            if (emptyFor > 0) { emptyFor--; all.clear(); }
            if (o.optInt("p_offset") == 0) left = leaves.isEmpty() ? null : leaves.remove(0);
            final String out = left; all.removeIf(e -> e.getKey().equals(out));
            int from = o.optInt("p_offset"); if (o.optInt("p_limit") != 500) wrong.add("how many?"); List<String> l = new ArrayList<>();
            for (Map.Entry<String, String[]> e : all.subList(Math.min(from, all.size()), Math.min(from + most, all.size()))) { String[] k = e.getKey().split("\\|"), v = e.getValue(); l.add("{\"content_id\":\"" + k[1] + "\",\"content_type\":\"" + k[0] + "\",\"name\":\"in Nuvio\",\"poster\":\"https://somewhere.example/key=secret/p.jpg\",\"added_at\":" + v[0] + (v[1].isEmpty() ? "" : ",\"status\":" + (v[1].equals("null") ? "null" : "\"" + v[1] + "\"")) + "}"); }
            say(x, 200, "[" + String.join(",", l) + "]"); return;
        }
        if (!String.valueOf(o.optString("p_origin_client_id")).matches("[0-9a-f-]{36}")) wrong.add("who's asking? " + o.optString("p_origin_client_id"));
        if (what.equals("sync_push_library_items")) {
            JSONArray a = o.optJSONArray("p_items"); lastSaved = "";
            for (int i = 0; i < a.length(); i++) { JSONObject t = a.optJSONObject(i); String k = t.optString("content_type") + "|" + t.optString("content_id"); written.add(at + "+" + k); lastSaved += t.optString("name") + "/" + t.optString("poster", null) + "/" + t.optString("release_info", null) + " "; if (Math.abs(t.optLong("added_at") - System.currentTimeMillis()) > 600_000) wrong.add("not from today");
                if (lib(at).containsKey(k)) wrong.add("written over what was there: " + k); if (!deaf) lib(at).put(k, new String[] {"" + t.optLong("added_at"), "plantowatch", t.optString("name")}); }
            if (!deaf) moves(at);
        } else if (what.equals("sync_delete_library_items")) {
            JSONArray a = o.optJSONArray("p_keys"); boolean any = false;
            for (int i = 0; i < a.length(); i++) { JSONObject t = a.optJSONObject(i); String k = t.optString("content_type") + "|" + t.optString("content_id"); written.add(at + "-" + k); any |= lib(at).remove(k) != null; }
            if (any) moves(at);
        } else { wrong.add("not one Vesper should use: " + what); say(x, 404, "{}"); return; }
        if (lost.remove(what)) return;
        x.sendResponseHeaders(204, -1);
    }
    /** Saved in Nuvio itself, on a phone say, so long ago. */
    static void phone(int place, String kind, String id, String how, long ago) { lib(place).put(kind + "|" + id, new String[] {"" + (System.currentTimeMillis() - ago), how, "x"}); moves(place); }
    static void gone(int place, String kind, String id) { truth(lib(place).remove(kind + "|" + id) != null, id + " was there"); moves(place); }
    static String there(int place) { return "" + new TreeSet<>(lib(place).keySet()); }

    // ---------------------------------------------------------------- the TV
    static void rest() throws Exception { for (int i = 0; i < 4; i++) { Watchlist.WRITER.submit(() -> null).get(); settle(); } }
    static Nuvio.Item title(String name, String kind, String imdb, long tmdb) { Nuvio.Item it = new Nuvio.Item(); it.title = name; it.type = kind; it.imdbId = imdb; it.tmdbId = tmdb; it.year = "2020"; return it; }
    static Nuvio.Item film(int n) { return title("Film " + n, "movie", null, n); }
    static Watchlist.Result end;
    static Watchlist.Result save(Nuvio.Item it) throws Exception { end = null; Watchlist.add(c, it, r -> end = r); rest(); return end; }
    static Watchlist.Result remove(Nuvio.Item it) throws Exception { end = null; Watchlist.remove(c, it, r -> end = r); rest(); return end; }
    static String wl() { List<String> l = new ArrayList<>(); for (Nuvio.Item it : Watchlist.load(c)) l.add(it.title); return String.join(", ", l); }
    /** Only what was saved in Vesper, as it's on the TV: what goes in a backup. */
    static String own(String who) { List<String> l = new ArrayList<>(); String p = ids.get(who); for (Nuvio.Item it : Watchlist.read((p.equals(Profiles.activeId(c)) ? U.prefs(c) : Profiles.profilePrefs(c, p)).getString(Watchlist.PREF_KEY, ""))) l.add(it.title); return String.join(", ", l); }
    /** Home comes up a minute later. */
    static void up() throws Exception { up += NuvioConnect.REST; OneList.look(c, false); rest(); }
    static void yes(String who) throws Exception { OneList.start(c, ids.get(who)); NuvioConnect.lookAll(c, null); rest(); }
    static Nuvio.Item shown(String name) { for (Nuvio.Item it : Watchlist.load(c)) if (it.title.equals(name)) return it; throw new AssertionError(name + " isn't on it: " + wl()); }
    static boolean kept() { return file().contains("list:"); }

    // ================================================================ the checks
    static void both() throws Exception {
        home("Alex Sam"); connect("Alex=n-alex Sam=n-sam"); see("Alex");
        for (int i : new int[] {10, 11, 12}) eq(Watchlist.Result.SAVED, save(film(i)), "saved");
        up(); eq("[]", "" + written, "before a yes nothing goes to Nuvio"); eq(0, count("sync_pull_library") + count("sync_get_library"), "nor is it asked for"); eq(false, OneList.on(c, "p1"), "off"); eq(3, OneList.along(c, "p1"), "three would go along"); eq(0, OneList.along(c, ids.get("Sam")), "Sam saved nothing");
        phone(1, "movie", "tt20", "plantowatch", DAY); phone(1, "series", "tt100", "watching", 2 * DAY); phone(2, "movie", "tt30", "", DAY);
        yes("Alex"); eq("[movie|tt10, movie|tt11, movie|tt12, movie|tt20, series|tt100]", there(1), "they're in Nuvio, by IMDb's numbers"); eq("[movie|tt30]", there(2), "Sam's isn't touched");
        eq("Film 12, Film 11, Film 10, Film 20, Show", wl(), "one list: yours at the front, in the order they had"); eq("Film 12, Film 11, Film 10", own("Alex"), "what's Vesper's own stays apart");
        truth(lastSaved.startsWith("Film 12/https://image.tmdb.org/t/p/w500/p12.jpg/2020 "), "with its name, a picture of TMDB's and the year: " + lastSaved); truth(!file().contains("secret") && !file().contains("in Nuvio"), "names and pictures aren't Nuvio's");
        eq("tt12", Watchlist.read(U.prefs(c).getString(Watchlist.PREF_KEY, "")).get(0).imdbId, "the number that was looked up is kept"); eq(3, written.size(), "each sent once");
        asked.clear(); int saw = HomeActivity.saw; up(); eq("[sync_pull_profiles, sync_get_library_delta_cursor {\"p_profile_id\":1}]", "" + asked, "nothing new: only who's where, and whether it changed"); eq(saw, HomeActivity.saw, "and Home isn't drawn again");
        asked.clear(); OneList.look(c, false); rest(); eq(0, asked.size(), "not twice in a minute"); OneList.look(c, true); rest(); truth(asked.size() == 2, "back from Nuvio: at once");
        saw = HomeActivity.saw; phone(1, "movie", "tt20", "watching", DAY); up(); eq(saw, HomeActivity.saw, "started there: it looks the same, so Home stays as it is");
        // one more, here and there
        saw = HomeActivity.saw; eq(Watchlist.Result.SAVED, save(film(13)), "saved"); truth(there(1).contains("tt13"), "at once in Nuvio too"); eq("Film 13, Film 12, Film 11, Film 10, Film 20, Show", wl(), "at the front");
        phone(1, "movie", "tt14", "plantowatch", 0); up(); eq("Film 14, Film 13, Film 12, Film 11, Film 10, Film 20, Show", wl(), "saved on a phone"); truth(HomeActivity.saw > saw, "Home hears it"); eq(false, own("Alex").contains("14"), "not in what's Vesper's own"); eq(true, Watchlist.contains(c, film(14)), "it's saved");
        eq(Watchlist.State.SAVED, Watchlist.state(c, film(14), null), "and says so");
        // removed, here and there
        written.clear(); eq(Watchlist.Result.REMOVED, remove(shown("Film 14")), "removed"); eq("[1-movie|tt14]", "" + written, "in Nuvio, that one"); eq("Film 13, Film 12, Film 11, Film 10, Film 20, Show", wl(), "and here");
        eq(Watchlist.Result.REMOVED, remove(film(12)), "one of yours, from its card somewhere else"); truth(!there(1).contains("tt12"), "in Nuvio"); eq("Film 13, Film 11, Film 10", own("Alex"), "and yours");
        gone(1, "movie", "tt11"); gone(1, "movie", "tt20"); up(); eq("Film 13, Film 10, Show", wl(), "removed on a phone: gone here"); eq("Film 13, Film 10", own("Alex"), "also from yours");
        eq(2, written.size(), "nothing else was ever removed there"); restart(); eq("Film 13, Film 10, Show", wl(), "the same when Vesper starts again"); eq("Alex", Profiles.active(c).name, "for Alex");
        see("Sam"); eq("", wl(), "Sam said nothing: no list"); yes("Sam"); eq("Film 30", wl(), "and has their own"); eq(true, see("Alex") != null && wl().equals("Film 13, Film 10, Show"), "Alex has theirs");
    }

    static void numbers() throws Exception {
        home(""); connect("=n-alex");
        save(film(10)); save(title("Film One", "movie", "tt1", 0)); save(film(3)); save(title("Only a name", "movie", null, 0)); eq(3, OneList.along(c, "p1"), "a title without a number can't go along");
        phone(1, "movie", "tmdb:10", "plantowatch", DAY); phone(1, "movie", "tmdb:1", "", DAY + MIN); phone(1, "series", "tmdb:3", "", 2 * DAY); phone(1, "anime", "kitsu:7", "", 0); phone(1, "movie", "kitsu:8", "", 0); phone(1, "movie", "tt999", "", 0); phone(1, "anime", "tt19", "", 0);
        show(3, "tt300", "Series Three", "1:5", "1:5", null, 18);
        yes(""); eq("[1+movie|tmdb:3]", "" + written, "there already under the other number: not sent. No IMDb number: TMDB's. A series with that number is another one"); eq("Only a name, Film 3, Film 10, Film One, Series Three", wl(), "each once; not what TMDB doesn't know, or what's no film or series");
        truth(!file().contains("kitsu"), "nor is it kept");
        up(); up(); eq(1, written.size(), "and that's that"); gone(1, "movie", "tmdb:10"); up(); eq("Only a name, Film 3, Film One, Series Three", wl(), "it counts as gone there: removed there is removed here");
        written.clear(); eq(Watchlist.Result.REMOVED, remove(shown("Only a name")), "known by its name: gone"); eq("[]", "" + written, "without Nuvio"); eq(Watchlist.Result.REMOVED, remove(shown("Series Three")), "the series"); eq("[1-series|tmdb:3]", "" + written, "only the series"); truth(there(1).contains("movie|tmdb:3"), "the film with that number stays");
        // one film under both its numbers
        phone(1, "movie", "tt15", "", 0); phone(1, "movie", "tmdb:15", "", MIN); up(); eq("Film 15, Film 3, Film One", wl(), "shown once"); written.clear(); remove(shown("Film 15")); eq("[1-movie|tmdb:15, 1-movie|tt15]", "" + new TreeSet<>(written), "and removed under both");
        phone(1, "movie", "tt15", "completed", 0); phone(1, "movie", "tmdb:15", "", MIN); up(); eq("Film 3, Film 15, Film One", wl(), "finished under one, to watch under the other: it's on it"); eq(true, Watchlist.contains(c, title("Film 15", "movie", "tt15", 15)), "and saved, under both its numbers"); written.clear(); remove(shown("Film 15")); eq("[1-movie|tmdb:15]", "" + written, "only the one to watch goes"); gone(1, "movie", "tt15"); up();
        OneList.State s = new OneList.State("x"); NuvioAccount.Saved far = new NuvioAccount.Saved("tmdb:15", "movie", 2, false), near = new NuvioAccount.Saved("tt15", "movie", 1, false); near.item = title("Film 15", "movie", "tt15", 15); s.there.addAll(Arrays.asList(far, near)); eq("[movie|tmdb:15, movie|tt15]", "" + new TreeSet<>(s.under(title("Film 15", "movie", "tt15", 0), Collections.singleton("tt15"), new ArrayList<Nuvio.Item>())), "the second number comes from the other one, whichever is first");
        phone(1, "movie", "tt16", "", 0); up(); written.clear(); eq(Watchlist.Result.NOT_SAVED, remove(title("Film 16", "movie", null, 0)), "the same name, and no number"); eq("[]", "" + written, "never by name"); Nuvio.Item g = title("Something", "movie", null, 0); g.matchId = 16; g.matchType = "movie"; g.guessed = true; eq(false, Watchlist.contains(c, g), "nor by a guess"); remove(g); eq("[]", "" + written, "not that one either");
        g.guessed = false; eq(true, Watchlist.contains(c, g), "TMDB's number for sure"); remove(g); eq("[1-movie|tt16]", "" + written, "that's the one");
        // TMDB doesn't answer
        tmdbDown = true; written.clear(); save(film(17)); eq("[]", "" + written, "its IMDb number isn't known yet: it waits"); truth(wl().startsWith("Film 17"), "and it's saved"); tmdbDown = false; up(); eq("[1+movie|tt17]", "" + written, "the next time");
        Nuvio.Item own = title("Film 18", "movie", "tt18", 18); own.posterTall = "https://somewhere.example/key=mine/p.jpg"; save(own); truth(lastSaved.startsWith("Film 18/https://image.tmdb.org/"), "never someone else's picture link: " + lastSaved);
    }

    static void finished() throws Exception {
        home(""); connect("=n-alex"); save(film(10)); save(film(11)); phone(1, "movie", "tt11", "completed", DAY); phone(1, "movie", "tt12", "completed", DAY); phone(1, "series", "tt100", "dropped", DAY); phone(1, "series", "tt101", "hold", DAY); phone(1, "series", "tt102", "null", 2 * DAY);
        yes(""); eq("Film 11, Film 10, Ended, Cartoon", wl(), "what's finished or stopped there isn't on it; on hold is, and without a word too. What you had finished there stays yours"); eq("[1+movie|tt10]", "" + written, "and isn't sent");
        phone(1, "movie", "tt10", "completed", 0); up(); eq("Film 11, Ended, Cartoon", wl(), "finished since: gone"); eq("Film 11", own(""), "from yours too"); eq(false, Watchlist.contains(c, film(10)), "it can be saved again");
        written.clear(); eq(Watchlist.Result.SAVED, save(film(10)), "to see it again"); up(); eq("Film 10, Film 11, Ended, Cartoon", wl(), "then it's there"); eq("[]", "" + written, "and Nuvio's own is left alone"); eq(Watchlist.Result.REMOVED, remove(film(10)), "and removed"); eq("[]", "" + written, "here only"); truth(there(1).contains("tt10"), "Nuvio still knows it's finished");
        phone(1, "movie", "tt11", "plantowatch", 0); up(); eq("Film 11, Ended, Cartoon", wl(), "on it again there: one list again"); gone(1, "movie", "tt11"); up(); eq("Ended, Cartoon", wl(), "so removed there is removed here"); phone(1, "movie", "tt12", "watching", 0); up(); eq("Film 12, Ended, Cartoon", wl(), "started again");
    }

    static void offline() throws Exception {
        home(""); connect("=n-alex"); save(film(10)); yes(""); written.clear(); said.clear();
        cut = true; eq(Watchlist.Result.SAVED, save(film(11)), "no internet: saved here"); eq("Film 11, Film 10", wl(), "at once"); eq(Watchlist.Result.REMOVED, remove(film(11)), "and removed, since it never went"); save(film(12));
        eq(Watchlist.Result.NO_ANSWER, remove(film(10)), "one that's in Nuvio: not without Nuvio"); eq("[stays]", "" + said, "and it says so"); eq("Film 12, Film 10", wl(), "it's still there"); eq(Watchlist.State.SAVED, Watchlist.state(c, film(10), null), "and its button says so");
        cut = false; eq("[]", "" + written, "nothing yet"); up(); eq("[1+movie|tt12]", "" + written, "with internet: what waited goes"); eq("[movie|tt10, movie|tt12]", there(1), "both there"); eq(Watchlist.Result.REMOVED, remove(film(10)), "now it can");
        down = 503; eq(Watchlist.Result.NO_ANSWER, remove(film(12)), "Nuvio is down: the same"); down = 0;
        // the answer gets lost
        written.clear(); lost.add("sync_push_library_items"); save(film(13)); eq("[1+movie|tt13]", "" + written, "sent, and no answer"); eq("Film 13, Film 12", wl(), "it's here"); up(); eq(1, written.size(), "it did arrive: not sent again"); gone(1, "movie", "tt13"); up(); eq("Film 12", wl(), "and counts as there from then on");
        lost.add("sync_push_library_items"); deaf = true; save(film(14)); deaf = false; eq("[movie|tt12]", there(1), "sent, and it didn't arrive"); up(); eq("[movie|tt12, movie|tt14]", there(1), "sent again");
        lost.add("sync_push_library_items"); deaf = true; save(film(15)); deaf = false; written.clear(); eq(Watchlist.Result.REMOVED, remove(film(15)), "removed before that's known"); eq("[1-movie|tt15]", "" + written, "Nuvio hears it, in case"); up(); eq("Film 14, Film 12", wl(), "gone for good");
        lost.add("sync_delete_library_items"); eq(Watchlist.Result.NO_ANSWER, remove(film(14)), "removed there, and no answer"); eq("Film 14, Film 12", wl(), "so it stays"); up(); eq("Film 12", wl(), "until the next look");
        // it says yes and keeps nothing: never at the cost of yours
        deaf = true; save(film(16)); up(); up(); eq("Film 16, Film 12", wl(), "yours stays"); moves(1); up(); eq("Film 16, Film 12", wl(), "also when its list comes in without it"); eq("Film 16", own("").contains("Film 16") ? "Film 16" : own(""), "it was never seen there"); deaf = false; up(); truth(there(1).contains("tt16"), "and goes once it can");
        // the sign-in is over
        said.clear(); sayWhenRenewing = 400; because = "session_expired"; access = "x"; eq(Watchlist.Result.NO_ANSWER, remove(film(16)), "Nuvio ended the sign-in"); eq("[again]", "" + said, "then that's what it says"); eq("Film 16, Film 12", wl(), "the list stays"); save(film(17)); eq("Film 17, Film 16, Film 12", wl(), "and saving works"); sayWhenRenewing = 0; truth(again(), "signed in again"); NuvioConnect.lookAll(c, null); rest(); truth(there(1).contains("tt17"), "it goes then"); eq(true, OneList.on(c, "p1"), "still one list");
        // a TV that's full
        written.clear(); stuck = true; String full = wl(); eq(Watchlist.Result.NO_ROOM, save(film(18)), "it says so"); eq(full, wl(), "and not that it's saved"); eq("[]", "" + written, "what can't be written down first isn't sent"); stuck = false; eq(Watchlist.Result.SAVED, save(film(18)), "with room again"); up(); eq("[1+movie|tt18]", "" + written, "later it is");
    }

    static void many() throws Exception {
        for (int i = 200; i < 280; i++) film(i, "tt" + i, "Film " + i);
        home(""); connect("=n-alex"); for (int i = 200; i < 260; i++) phone(1, "movie", (i % 2 == 0 ? "tt" : "tmdb:") + i, "", (i - 199) * DAY); yes("");
        eq(40, Watchlist.load(c).size(), "as many as a Watchlist has"); truth(wl().startsWith("Film 200, Film 201,") && wl().endsWith("Film 239"), "Nuvio's newest"); eq(true, Watchlist.contains(c, title("Film 250", "movie", "tt250", 250)), "one further back is saved too"); eq(true, Watchlist.contains(c, film(251)), "by either number"); eq(false, Watchlist.contains(c, film(250)), "until TMDB said that it's the same one");
        written.clear(); save(film(250)); eq("[]", "" + written, "saved again: it was there"); remove(film(250)); eq("[1-movie|tt250]", "" + written, "and out"); truth(!Watchlist.contains(c, title("Film 250", "movie", "tt250", 250)), "gone");
        // more than 40 of yours, waiting
        cut = true; for (int i = 10; i < 40; i++) save(film(i)); for (int i = 260; i < 275; i++) save(film(i)); truth(own("").split(", ").length == 45, "none is pushed out while it waits"); cut = false; written.clear(); up(); eq(45, written.size(), "all of them go"); eq(1, count("sync_push_library_items {\"p_profile_id\":1,\"p_items\":[{\"content_id\":\"tt274\""), "at once, the newest first");
        save(film(275)); eq(46, own("").split(", ").length, "all of yours stay yours, also what's in Nuvio by now"); eq(40, Watchlist.load(c).size(), "you see the newest 40"); truth(!there(1).contains("removed") && lib(1).size() == 59 + 46, "and nothing left Nuvio for it: " + lib(1).size()); eq(0L, new ArrayList<>(written).stream().filter(s -> s.contains("-")).count(), "nothing was removed"); truth(wl().startsWith("Film 275, Film 274, Film 273"), "the newest first");
        // pages, also when Nuvio gives fewer at a time than it was asked for
        home(""); connect("=n-alex"); most = 7; for (int i = 10; i < 40; i++) phone(1, "movie", "tt" + i, "", (40 - i) * MIN); save(film(12)); yes(""); eq(30, Watchlist.load(c).size(), "all of it"); truth(own("").equals("Film 12") && written.isEmpty(), "nothing looks removed"); most = 500;
    }

    /** A list as long as a Watchlist can be (the ten, part 1): first what Home shows, then the rest in short turns, so who removes a title meanwhile waits seconds. */
    static void big() throws Exception {
        Watchlist.MAX = 300; home(""); connect("=n-alex");
        for (int i = 1000; i < 1320; i++) { film(i, "", "Film " + i); phone(1, "movie", "tmdb:" + i, "", (i - 999) * MIN); }
        tmdbTakes = 1_000; turns.clear(); yes(""); for (int i = 0; i < 40 && wl().split(", ").length < 300; i++) rest(); truth(HomeActivity.saw > 2, "Home hears of it on the way: " + HomeActivity.saw);
        eq(300, wl().split(", ").length, "all that a Watchlist holds"); truth(wl().startsWith("Film 1000, ") && wl().endsWith("Film 1299"), "Nuvio's newest"); eq("[]", "" + written, "nothing changed there");
        List<Long> took = new ArrayList<>(); for (int i = 1; i < turns.size(); i++) if (turns.get(i) > turns.get(i - 1)) took.add(turns.get(i) - turns.get(i - 1));
        truth(took.size() > 30 && took.get(0) == OneList.FEW * 1_000, "the first few at once: " + took); truth(took.get(1) > 15_000 && took.get(1) <= 17_000, "then what Home shows, in long turns: " + took); truth(Collections.max(took.subList(3, took.size())) <= 7_000, "and the rest in short ones: " + took);
        tmdbTakes = 0; List<Nuvio.Item> one = Watchlist.load(c), two = Watchlist.load(c); truth(one.get(7) != two.get(7), "each time its own copies: what one screen writes on them isn't another's");
        one.get(7).title = "Else"; eq("Film 1007", Watchlist.load(c).get(7).title, "nor the next one's"); remove(film(1007)); truth(!wl().contains("Film 1007"), "one goes"); up(); eq(300, wl().split(", ").length, "full again"); truth(wl().endsWith("Film 1300"), "with the next one in line"); Watchlist.MAX = 40;
    }

    static void changing() throws Exception {
        home(""); connect("=n-alex"); save(film(10)); phone(1, "movie", "tt11", "", DAY); yes(""); eq("Film 10, Film 11", wl(), "to begin with");
        phone(1, "movie", "tt12", "", 0); during.put("sync_pull_library", () -> phone(1, "movie", "tt13", "", 0)); up(); truth(wl().contains("Film 12") && wl().contains("Film 13"), "it changed while it came in: asked again");
        String was = wl(); phone(1, "movie", "tt14", "", 0); Runnable[] again = new Runnable[1]; again[0] = () -> { moves(1); during.put("sync_pull_library", again[0]); }; during.put("sync_pull_library", again[0]); asked.clear(); up(); eq(3, count("sync_pull_library {\"p_profile_id\":1,\"p_limit\":500,\"p_offset\":0}"), "three times at most"); eq(was, wl(), "then the last one stays"); during.clear(); up(); truth(wl().startsWith("Film 14"), "and the next time it's right");
        emptyFor = 1; moves(1); up(); truth(wl().startsWith("Film 14"), "nothing in it, once: asked again"); was = wl(); lib(1).clear(); moves(1); asked.clear(); up(); eq("", wl(), "really nothing"); eq("", own(""), "yours went there, so that too"); eq(2, count("sync_pull_library"), "after asking twice");
        for (int i = 10; i < 20; i++) phone(1, "movie", "tt" + i, "", i * MIN); up(); was = wl(); most = 4; phone(1, "movie", "tt20", "", 0); during.put("sync_pull_library", () -> during.put("sync_pull_library", () -> cut = true)); up(); cut = false; eq(was, wl(), "the second page doesn't come: the last list stays whole"); up(); truth(wl().startsWith("Film 20"), "later");
        // ten or more of yours, and then nothing at all: rather a fault there than you
        for (int n : new int[] {9, 10}) {
            home(""); connect("=n-alex"); for (int i = 0; i < n; i++) save(title("Mine " + i, "movie", "tt3" + i, 300 + i)); phone(1, "movie", "tt11", "", DAY); yes(""); up(); was = wl(); String mine = own(""); Map<String, String[]> before = new LinkedHashMap<>(lib(1)); eq(n + 1, before.size(), "all of them there");
            lib(1).clear(); moves(1); written.clear(); up(); eq(n < 10 ? "" : was, wl(), n + " gone at once"); eq(n < 10 ? "" : mine, own(""), "yours, " + n); if (n < 10) continue;
            asked.clear(); restart(); up(); eq(2, count("sync_pull_library"), "asked again, also with the same number"); eq(was + mine, wl() + own(""), "still not believed"); eq("[]", "" + written, "and nothing goes there by itself");
            eq(Watchlist.Result.REMOVED, remove(shown("Mine 3")), "you can take one off"); truth(!wl().contains("Mine 3") && !own("").contains("Mine 3"), "it's off");
            before.remove("movie|tt33"); lib(1).putAll(before); up(); eq(was.replace("Mine 3, ", ""), wl(), "it was a fault: all of it again"); eq(mine.replace("Mine 3, ", ""), own(""), "yours too"); for (String k : new ArrayList<>(lib(1).keySet())) if (!k.endsWith("tt11")) gone(1, "movie", k.substring(6)); up(); eq("Film 11", wl(), "all but one gone: that's you"); eq("", own(""), "so yours go");
        }
        // it's there under both its numbers, and one of the two goes
        for (String how : new String[] {"gone", "completed", "dropped"}) {
            home(""); connect("=n-alex"); save(title("Film 10", "movie", "tt10", 10)); yes(""); up(); phone(1, "movie", "tmdb:10", "", 0); up(); written.clear(); eq("Film 10", own(""), "yours is there");
            if (how.equals("gone")) gone(1, "movie", "tt10"); else phone(1, "movie", "tt10", how, 0); up(); eq("Film 10", own(""), how + ": the other one still is, so yours stays"); eq("Film 10", wl(), "once"); restart(); up(); eq("[]", "" + written, "nothing goes there"); gone(1, "movie", "tmdb:10"); up(); eq("", wl() + own(""), "that one too: gone");
        }
        // someone else signed in just now: nothing meant for the first account goes to theirs
        home(""); connect("=n-alex"); phone(1, "movie", "tt10", "", 0); yes(""); written.clear(); String me = NuvioAccount.user(c), run = "00000000-0000-0000-0000-000000000000"; truth(!me.isEmpty(), "an account"); List<JSONObject> one = Collections.singletonList(new JSONObject().put("content_id", "tt12").put("content_type", "movie").put("added_at", System.currentTimeMillis()));
        for (boolean other : new boolean[] {true, false}) for (boolean out : new boolean[] {true, false}) {
            String went = "sent"; try { if (out) NuvioAccount.remove(c, other ? "acc-9" : me, 1, Collections.singleton("movie|tt10"), run); else NuvioAccount.save(c, other ? "acc-9" : me, 1, one, run); } catch (NuvioAccount.SignedOut e) { went = "stopped"; }
            eq(other ? "stopped" : "sent", went, "to " + (other ? "another account" : "yours")); eq(other ? "[]" : out ? "[1-movie|tt10]" : "[1-movie|tt10, 1+movie|tt12]", "" + written, "what Nuvio heard");
        }
    }

    /** What ends it, by name, on a TV where Alex and Sam have one list with Nuvio. */
    static void ends() throws Exception {
        Map<String, Runnable> all = new LinkedHashMap<>();
        all.put("switched off", () -> OneList.stop(c, "p1")); all.put("another profile", () -> NuvioConnect.choose(c, "p1", new NuvioAccount.Person("n-mila", 3, "Mila", 0, false))); all.put("nobody", () -> NuvioConnect.choose(c, "p1", null)); all.put("Sam gets Alex's", () -> NuvioConnect.choose(c, ids.get("Sam"), new NuvioAccount.Person("n-alex", 1, "Alex", 0, false)));
        all.put("disconnected", () -> NuvioConnect.disconnect(c)); all.put("a backup put back", () -> LastLists.clear(c)); all.put("people switched off", () -> { Profiles.delete(c, "p2"); if (!Profiles.turnOff(c)) throw new AssertionError("not switched off"); });
        all.put("a PIN", () -> people.put("n-alex", "1|Alex|pin")); all.put("gone from Nuvio", () -> people.remove("n-alex")); all.put("someone else in that place", () -> { people.put("n-alex", "6|Alex"); people.put("n-new", "1|New"); });
        for (Map.Entry<String, Runnable> e : all.entrySet()) for (String when : new String[] {"", "before a look", "sync_get_library_delta_cursor", "sync_pull_library", "sync_push_library_items", "sync_delete_library_items"}) {
            String what = e.getKey() + (when.isEmpty() ? "" : ", during " + when);
            home("Alex Sam"); connect("Alex=n-alex Sam=n-sam"); see("Alex"); save(film(10)); phone(1, "movie", "tt11", "", DAY); phone(2, "movie", "tt30", "", DAY); yes("Alex"); yes("Sam"); see("Alex"); eq("Film 10, Film 11", wl(), what + ": before"); written.clear();
            if (when.isEmpty()) { e.getValue().run(); up(); NuvioConnect.look(c, true, null); rest(); }
            else if (when.startsWith("before")) { e.getValue().run(); remove(film(11)); save(film(13)); eq("[]", "" + written, what + ": Nuvio is asked who's there before anything goes"); remove(film(13)); }
            else { during.put(when, e.getValue()); if (when.contains("pull")) { phone(1, "movie", "tt12", "", 0); up(); eq(false, wl().contains("Film 12"), what + ": what came in meanwhile isn't shown"); } else if (when.contains("cursor")) { save(film(13)); eq("[]", "" + written, what + ": it isn't sent"); remove(film(13)); } else if (when.contains("push")) save(film(13)); else remove(film(11)); }
            up(); NuvioConnect.look(c, true, null); rest();
            eq(false, OneList.on(c, "p1"), what + ": it's over"); eq("Film 13, Film 10".substring(when.contains("push") ? 0 : 9), wl(), what + ": yours stays, and nothing of Nuvio's");
            truth(!file().contains("list:p1"), what + ": nothing of it is kept"); eq(!what.startsWith("Sam gets") && !what.startsWith("disconnected") && !what.startsWith("a backup") && !what.startsWith("people"), OneList.on(c, "p2"), what + ": Sam's");
            for (String w : written) truth(w.equals("1+movie|tt13") && when.contains("push") || w.equals("1-movie|tt11") && when.contains("delete"), what + ": nothing else was changed there: " + written);
            written.clear(); save(film(14)); eq(Watchlist.Result.REMOVED, remove(film(10)), what + ": a Watchlist as it always was"); eq("[]", "" + written, what + ": Nuvio hears nothing any more");
        }
        // another profile, and yes again, while an answer for the first one is on its way
        for (String when : new String[] {"sync_pull_library", "sync_push_library_items", "sync_delete_library_items"}) {
            home("Alex"); connect("Alex=n-alex"); save(film(10)); phone(1, "movie", "tt11", "", DAY); phone(3, "movie", "tt30", "", DAY); yes("Alex"); written.clear();
            during.put(when, () -> { NuvioConnect.choose(c, "p1", new NuvioAccount.Person("n-mila", 3, "Mila", 0, false)); OneList.start(c, "p1"); });
            if (when.contains("pull")) { phone(1, "movie", "tt12", "", 0); up(); } else if (when.contains("push")) save(film(12)); else remove(film(11));
            eq(when.contains("push") ? "Film 12, Film 10" : "Film 10", wl(), when + ": nothing of the first one's in the second's"); up(); eq((when.contains("push") ? "Film 12, " : "") + "Film 10, Film 30", wl(), when + ": then the second's comes"); eq(when.contains("push") ? "[movie|tt10, movie|tt12, movie|tt30]" : "[movie|tt10, movie|tt30]", there(3), when + ": and yours goes there");
        }
        // and it starts again only when you say so, from what there is then
        home("Alex"); connect("Alex=n-alex"); save(film(10)); save(film(11)); yes("Alex"); OneList.stop(c, "p1"); gone(1, "movie", "tt11"); remove(film(10)); written.clear(); yes("Alex"); eq("[1+movie|tt11]", "" + written, "yours goes along again"); eq("Film 11, Film 10", wl(), "and what's in Nuvio comes back"); OneList.start(c, "p1"); eq("Film 11, Film 10", wl(), "yes twice is once");
        people.put("n-alex", "1|Alex|pin"); up(); OneList.start(c, "p1"); eq(false, OneList.on(c, "p1"), "not for a profile that's closed"); people.put("n-alex", "1|Alex"); up(); eq(false, OneList.on(c, "p1"), "and not by itself when it opens again");
        // someone's number comes back for another
        home("Alex Sam"); connect("Alex=n-alex Sam=n-sam"); see("Sam"); save(film(10)); yes("Sam"); see("Alex"); Profiles.delete(c, "p2"); truth(!kept(), "deleted: nothing left"); Profiles.Profile noor = Profiles.add(c, "Noor", 0, ""); eq(false, OneList.on(c, noor.id), "someone new doesn't get it");
    }

    static void switching() throws Exception {
        home("Alex Sam"); connect("Alex=n-alex Sam=n-sam"); see("Alex"); save(film(10)); yes("Alex"); see("Sam"); save(film(30)); yes("Sam"); save(film(10)); see("Alex"); written.clear();
        // someone else comes on while Nuvio answers: what it says is for whom it was asked
        during.put("sync_delete_library_items", () -> Profiles.switchTo(c, "p2")); remove(film(10)); eq("Sam", Profiles.active(c).name, "Sam is on by now"); eq("[1-movie|tt10]", "" + written, "Alex's was removed"); eq("", own("Alex"), "from what Alex has put away"); eq("Film 10, Film 30", own("Sam"), "and not from Sam's"); eq("Film 10, Film 30", wl(), "nor on screen");
        see("Alex"); eq("", wl(), "Alex sees it's gone"); during.put("sync_push_library_items", () -> Profiles.switchTo(c, "p2")); save(film(11)); truth(there(1).contains("tt11") && !there(2).contains("tt11"), "saved for Alex"); eq("Film 10, Film 30", wl(), "Sam's is as it was"); see("Alex"); up(); eq("Film 11", wl(), "Alex has it"); eq(1L, new ArrayList<>(written).stream().filter(s -> s.equals("1+movie|tt11")).count(), "sent once");
        people.put("n-alex", "2|Alex"); people.put("n-sam", "1|Sam"); written.clear(); save(film(12)); eq("[]", "" + written, "they changed places: nothing goes to the other"); eq(false, OneList.on(c, "p1"), "it asks again"); eq("Film 12, Film 11", wl(), "yours stays");
        // saved and removed right after each other: in that order there too
        home(""); connect("=n-alex"); yes(""); Watchlist.add(c, film(10), null); settleMain(); Watchlist.remove(c, film(10), null); rest(); up(); eq("", wl(), "gone"); eq("[]", there(1), "there too"); eq("", own(""), "and here");
    }
    /** What's on it stays on it, whatever TMDB says about it. */
    static void names() throws Exception {
        for (int i = 10; i < 20; i++) film(i, "tt" + i, "Film " + i);
        // TMDB is down at the first yes
        home(""); connect("=n-alex"); for (int i = 12; i >= 10; i--) { Nuvio.Item it = title("Film " + i, "movie", "tt" + i, i); it.posterTall = "https://image.tmdb.org/t/p/w342/p" + i + ".jpg"; save(it); }
        phone(1, "movie", "tt15", "", DAY); tmdbDown = true; yes(""); eq("[1+movie|tt10, 1+movie|tt11, 1+movie|tt12]", "" + new TreeSet<>(written), "sent: Vesper knows all about them"); eq("Film 10, Film 11, Film 12", wl(), "none of yours is away for want of a name");
        restart(); up(); eq("Film 10, Film 11, Film 12", wl(), "nor later"); eq(true, Watchlist.contains(c, film(11)), "and it's saved"); tmdbDown = false; up(); eq("Film 10, Film 11, Film 12, Film 15", wl(), "Nuvio's own comes with its name, in its place");
        // titles TMDB doesn't know, from an add-on: there before the yes, and after it
        home(""); connect("=n-alex"); for (int i = 1; i <= 3; i++) { save(title("Rare " + i, "movie", "tt900" + i, 0)); phone(1, "movie", "tt900" + i, "", (4 - i) * MIN); }
        yes(""); eq("Rare 3, Rare 2, Rare 1", wl(), "all three, not one"); eq("[]", "" + written, "they were there"); save(title("Rare 4", "movie", "tt9004", 0)); eq("[1+movie|tt9004]", "" + written, "sent"); up(); restart(); up(); eq("Rare 4, Rare 3, Rare 2, Rare 1", wl(), "each has its place");
        eq(Watchlist.Result.REMOVED, remove(shown("Rare 2")), "removed"); eq("Rare 4, Rare 3, Rare 1", wl(), "that one"); eq("[movie|tt9001, movie|tt9003, movie|tt9004]", there(1), "in Nuvio too");
        // Nuvio's has no name yet, and yours has: yours is shown, but not one that's further back than a Watchlist goes
        OneList.State s = new OneList.State("x"); for (int i = 0; i < 45; i++) s.there.add(new NuvioAccount.Saved("tt" + (500 + i), "movie", 100 - i, false));
        eq("[A]", names(s.with(Arrays.asList(title("A", "movie", "tt510", 0), title("B", "movie", "tt544", 0)))), "only the one that belongs on it"); s.there.get(12).item = title("A", "movie", "tt510", 510); s.there.get(12).item.tmdbId = 510; eq("[A]", names(s.with(Arrays.asList(title("A", "movie", "tt510", 510)))), "and once, when it's there under its other number too");
        // a picture of yours stays when TMDB has none
        tmdb.put("movie/19", tmdb.get("movie/19").replace("\"/p19.jpg\"", "null")); Nuvio.Item own = title("Film 19", "movie", null, 19); own.posterTall = "https://somewhere.example/p.jpg"; save(own); eq(true, U.prefs(c).getString(Watchlist.PREF_KEY, "").contains("somewhere.example/p.jpg"), "your picture is kept"); eq(false, lastSaved.contains("somewhere"), "and not sent"); film(19, "tt19", "Film 19");
        // someone else's names wait for them: they come in the language of whoever is on
        home("Alex Sam"); connect("Alex=n-alex Sam=n-sam"); see("Alex"); phone(1, "movie", "tt10", "", 0); phone(2, "movie", "tt11", "", 0); yes("Sam"); yes("Alex"); eq("Film 10", wl(), "Alex's"); eq(false, file().contains("Film 11"), "nothing of Sam's in Alex's language"); see("Sam"); up(); eq("Film 11", wl(), "Sam's, once it's Sam");
    }
    static String names(List<Nuvio.Item> l) { List<String> n = new ArrayList<>(); for (Nuvio.Item it : l) n.add(it.title); return "" + n; }

    /** Someone does something in Nuvio while Vesper is busy: what counts is what's there when it's about to change something. */
    static void meanwhile() throws Exception {
        for (String how : new String[] {"plantowatch", "completed"}) { // while TMDB was asked about what's going to be sent
            home(""); connect("=n-alex"); yes(""); during.put("sync_pull_profiles", () -> during.put("sync_pull_profiles", () -> phone(1, "movie", "tt10", how, 3 * DAY))); save(film(10));
            eq("[]", "" + written, how + " there meanwhile: not written over"); eq(how, lib(1).get("movie|tt10")[1], "it's as it was"); eq("Film 10", wl(), "and it's on it"); up(); eq("[]", "" + written, "later either");
        }
        // finished on the phone while the TV was on: Remove leaves that alone
        home(""); connect("=n-alex"); phone(1, "movie", "tt10", "", 0); save(film(11)); yes(""); eq("Film 11, Film 10", wl(), "before"); written.clear(); phone(1, "movie", "tt10", "completed", 0); phone(1, "movie", "tt11", "completed", 0);
        eq(Watchlist.Result.NOT_SAVED, remove(shown("Film 10")), "not on it any more"); eq("[]", "" + written, "without touching it there"); eq("", wl(), "the other was finished as well"); eq("[movie|tt10, movie|tt11]", there(1), "both still there");
        phone(1, "movie", "tt12", "", 0); up(); gone(1, "movie", "tt12"); eq(Watchlist.Result.NOT_SAVED, remove(shown("Film 12")), "removed on the phone first"); eq("[]", "" + written, "then there's nothing left to do");
        // it ends while Nuvio says who's where: nothing is removed, and nothing goes to the other one
        for (String how : new String[] {"off", "another", "another and yes"}) {
            home("Alex"); connect("Alex=n-alex"); phone(1, "movie", "tt10", "", 0); phone(3, "movie", "tt10", "", 0); yes("Alex"); written.clear();
            during.put("sync_pull_profiles", () -> { if (how.equals("off")) OneList.stop(c, "p1"); else NuvioConnect.choose(c, "p1", new NuvioAccount.Person("n-mila", 3, "Mila", 0, false)); if (how.endsWith("yes")) OneList.start(c, "p1"); });
            eq(Watchlist.Result.PROFILE_CHANGED, remove(film(10)), how + ": not removed"); eq("[]", "" + written, how + ": nothing went");
        }
        // one that's there twice, the other one too far back to have a name
        home(""); connect("=n-alex"); for (int i = 200; i < 245; i++) film(i, "tt" + i, "Film " + i); for (int i = 200; i < 245; i++) phone(1, "movie", "tt" + i, "", (i - 199) * DAY); phone(1, "movie", "tmdb:244", "", 0); tmdb.put("movie/244", tmdb.get("movie/244").replace("\"tt244\"", "null")); yes("");
        film(244, "tt244", "Film 244"); for (File f : new File(dir("cache"), "img").listFiles()) f.delete(); written.clear(); remove(title("Film 244", "movie", null, 244)); eq("[1-movie|tmdb:244, 1-movie|tt244]", "" + new TreeSet<>(written), "both go");
        // a card with only a name, and two films with that name
        home(""); connect("=n-alex"); Nuvio.Item old = title("Dune", "movie", "tt11", 11); old.year = "1984"; save(old); save(title("Dune", "movie", "tt12", 12)); save(title("Heat", "movie", "tt13", 13)); yes(""); written.clear();
        Nuvio.Item bare = title("Dune", "movie", null, 0); bare.year = ""; remove(bare); eq("[]", "" + written, "which of the two isn't known: nothing goes out of Nuvio"); eq("[movie|tt11, movie|tt12, movie|tt13]", there(1), "both still there"); bare = title("Heat", "movie", null, 0); remove(bare); eq("[1-movie|tt13]", "" + written, "with only one it is");
        // Nuvio says once that there's nothing, right after the first one was seen
        home(""); connect("=n-alex"); save(film(10)); save(film(11)); phone(1, "movie", "tt10", "", DAY); during.put("sync_push_library_items", () -> emptyFor = 1); yes(""); eq("Film 11, Film 10", wl(), "it isn't believed at once"); eq("Film 11, Film 10", own(""), "and yours stays"); eq(1, written.size(), "sent once");
        // or only half of it
        home(""); connect("=n-alex"); most = 4; for (int i = 10; i < 18; i++) phone(1, "movie", "tt" + i, "", i * MIN); save(film(16)); yes(""); String was = wl(); eq("Film 16", own(""), "yours is there"); moves(1); during.put("sync_pull_library", () -> during.put("sync_pull_library", () -> emptyFor = 1)); up(); eq(was, wl(), "half a list isn't believed either"); eq("Film 16", own(""), "yours stays");
        // two halves that each miss another one: neither is believed (Codex, 29 December)
        home(""); connect("=n-alex"); for (int i = 10; i < 13; i++) { phone(1, "movie", "tt" + i, "", i * MIN); save(film(i)); } yes(""); was = wl(); eq("Film 10, Film 11, Film 12", was, "all three"); moves(1); leaves.addAll(Arrays.asList("movie|tt10", "movie|tt12")); up(); eq(was, wl(), "nothing goes"); restart(); up(); eq(was, wl(), "nor later"); eq("Film 12, Film 11, Film 10", own(""), "yours neither");
        moves(1); leaves.addAll(Arrays.asList("movie|tt10", "movie|tt12", "movie|tt11")); up(); eq(was, wl(), "three different ones: it waits"); up(); eq(was, wl(), "and is right the next time"); gone(1, "movie", "tt11"); leaves.add("movie|tt10"); up(); eq("Film 10, Film 12", wl(), "one of them really gone"); eq("Film 12, Film 10", own(""), "for you too");
        // you press Add on a menu that was open while it came in from Nuvio: later it goes from the phone, and here (Codex, 29 December)
        home(""); connect("=n-alex"); phone(1, "movie", "tt10", "", 0); yes(""); eq("Film 10", wl(), "it came in"); eq(Watchlist.Result.SAVED, save(film(10)), "and you saved it"); eq("Film 10", wl(), "once"); eq("[]", "" + written, "it was there"); restart(); gone(1, "movie", "tt10"); up(); eq("", wl(), "gone there: gone here"); up(); eq("[]", "" + written, "and it doesn't go back"); eq("", own(""), "nothing left");
        // the same with the numbers the other way round, and a menu that knows both
        home(""); connect("=n-alex"); phone(1, "movie", "tmdb:10", "", 0); phone(1, "movie", "tt11", "", DAY); yes(""); save(title("Film 10", "movie", "tt10", 0)); save(title("Film 11", "movie", "tt11", 11)); eq("Film 10, Film 11", wl(), "both came in, and are saved"); restart(); gone(1, "movie", "tmdb:10"); up(); eq("Film 11", wl(), "gone there: gone here"); gone(1, "movie", "tt11"); up(); up(); eq("", wl() + own("") + String.join("", written), "that one too, and nothing goes back");
        // Home stays on screen: saved or removed on a phone, and it's there without a button
        final String cur = "sync_get_library_delta_cursor"; home("Alex"); connect("Alex=n-alex"); yes("Alex"); stays(11 * MIN, up); asked.clear(); stays(MIN, up); eq(1, count(cur), "once a minute its number"); eq(6, count("sync_get_watch_progress_delta_cursor"), "the row's as often as ever"); eq(8, asked.size(), "who's who, and nothing else");
        phone(1, "movie", "tt10", "", 0); stays(MIN, up); rest(); truth(wl().contains("Film 10"), "saved on a phone: there within a minute: " + wl()); gone(1, "movie", "tt10"); stays(MIN, up); rest(); eq(false, wl().contains("Film 10"), "removed there: gone just as quick");
        asked.clear(); down = 500; phone(1, "movie", "tt11", "", 0); stays(3 * MIN, up); truth(asked.size() <= 7, "down: hardly asked: " + asked.size()); down = 0; stays(MIN, up); rest(); truth(wl().contains("Film 11"), "and there when it's back: " + wl());
        during.put("sync_pull_library", () -> down = 503); phone(1, "movie", "tt12", "", 0); stays(MIN, up); rest(); down = 0; during.clear(); stays(MIN, up); rest(); truth(wl().contains("Film 12"), "it stopped halfway: the next minute again: " + wl());
        final long key = up; stays(NuvioConnect.AWAY, key); asked.clear(); stays(60 * MIN, key); eq(4, count(cur), "all night: four times an hour");
        // someone else is in that place while the list comes in: it's not for the new start
        home("Alex"); connect("Alex=n-alex"); yes("Alex"); phone(1, "movie", "tt10", "", 0); during.put("sync_pull_library", () -> { NuvioConnect.choose(c, "p1", new NuvioAccount.Person("n-mila", 3, "Mila", 0, false)); OneList.start(c, "p1"); }); OneList.look(c, true); rest(); eq(true, OneList.on(c, "p1"), "another start"); eq(false, file().contains("tt10"), "without the other one's titles");
        // one by its number, and another of that name that has none
        home(""); film(11, "tt11", "Dune"); connect("=n-alex"); old = title("Dune", "movie", "tt11", 11); old.year = "1984"; save(old); Nuvio.Item loose = title("Dune", "movie", null, 0); loose.year = "2021"; eq(Watchlist.Result.SAVED, save(loose), "not the same year"); yes(""); written.clear(); bare = title("Dune", "movie", "tt11", 0); bare.year = ""; remove(bare); eq("[1-movie|tt11]", "" + written, "that one"); eq("Dune", own(""), "the other one is still yours");
        // two films with one name, each by its own number (Codex, 29 December)
        for (int turn = 0; turn < 4; turn++) {
            home(""); film(11, "tt11", "Dune"); film(12, "tt12", "Dune"); connect("=n-alex"); phone(1, "movie", "tmdb:11", "", DAY); phone(1, "movie", "tmdb:12", "", 0); old = title("Dune", "movie", null, 11); old.year = "1984"; Nuvio.Item recent = title("Dune", "movie", null, 12); recent.year = "2021"; if (turn != 1) save(old); save(recent); yes(""); written.clear();
            if (turn == 1) { gone(1, "movie", "tmdb:11"); up(); }
            bare = title("Dune", "movie", "tt11", 0); bare.year = ""; tmdbDown = turn == 2; if (turn == 3) { OneList.stop(c, "p1"); for (String k : new ArrayList<>(lib(1).keySet())) gone(1, "movie", k.substring(6)); down = 503; OneList.start(c, "p1"); up(); down = 0; }
            Watchlist.Result r = remove(bare); String how = new String[] {"both there", "only the other one", "TMDB is down", "not there yet"}[turn];
            eq(turn == 2 ? Watchlist.Result.FAILED : turn == 1 ? Watchlist.Result.NOT_SAVED : Watchlist.Result.REMOVED, r, how); if (turn != 3) eq(turn == 0 ? "[1-movie|tmdb:11]" : "[]", "" + written, how + ": this one, or none"); tmdbDown = false; up();
            eq(turn == 2 ? "Dune, Dune" : "Dune", wl(), how + ": the other one stays"); eq(12L, Watchlist.load(c).get(0).tmdbId, "that one"); eq(turn == 2, own("").contains(","), "in your own list too");
        }
        // only the other one is saved, and TMDB can't say it's another (a fresh review, 29 December)
        for (String why : new String[] {"down", "a series there"}) { home(""); film(12, "tt12", "Dune"); connect("=n-alex"); phone(1, "movie", "tmdb:12", "", 0); save(title("Dune", "movie", null, 12)); yes(""); written.clear(); tmdbDown = why.equals("down"); bare = title("Dune", "movie", "tt4711", 0); eq(Watchlist.Result.FAILED, remove(bare), why + ": it can be another one"); tmdbDown = false; eq("[]", "" + written, why + ": so nothing goes"); eq("Dune", own(""), why + ": here either"); eq(Watchlist.Result.REMOVED, remove(shown("Dune")), why + ": from the Watchlist it does"); eq("[1-movie|tmdb:12]", "" + written, why + ": there too"); }
        // an add-on calls a series a film: the same number, so it's the same title
        for (boolean both : new boolean[] {false, true}) { home(""); connect("=n-alex"); save(title("Show", "series", "tt100", 100)); yes(""); eq("[series|tt100]", there(1), "a series"); if (both) { phone(1, "series", "tmdb:100", "", DAY); up(); } written.clear(); eq(Watchlist.Result.REMOVED, remove(title("Show", "movie", "tt100", 0)), "removed on a card that says film"); eq(both ? "[1-series|tmdb:100, 1-series|tt100]" : "[1-series|tt100]", "" + new TreeSet<>(written), "in Nuvio too"); up(); eq("", wl(), "and it stays away"); }
        // a number that was only found by a name is good enough to open it here, not to send it
        home(""); film(18, "tt18", "Film 18"); tmdb.put("search/movie", "{\"results\":[{\"id\":18,\"title\":\"Film 18\"}]}"); connect("=n-alex"); yes(""); Nuvio.Item vague = title("Film 18", "movie", "kitsu:18", 0); vague.addonArt = true; save(vague); for (int i = 0; i < 400 && end == null; i++) { Thread.sleep(5); rest(); } eq(Watchlist.Result.SAVED, end, "looked up, then saved"); eq(18L, Watchlist.load(c).get(0).tmdbId, "found by its name"); eq("[]", "" + written, "a guess isn't sent"); restart(); up(); eq("[]", "" + written, "nor later"); save(film(19)); up(); eq("[1+movie|tt19]", "" + written, "nor once another one is saved"); gone(1, "movie", "tt19"); up(); written.clear(); eq("Film 18", wl(), "it's yours"); phone(1, "movie", "tt18", "", 0); up(); written.clear(); eq(Watchlist.Result.REMOVED, remove(Watchlist.read(U.prefs(c).getString(Watchlist.PREF_KEY, "")).get(0)), "and goes"); eq("[]", "" + written, "without touching the one in Nuvio"); tmdb.remove("search/movie");
        eq(true, U.prefs(c).getString(Watchlist.PREF_KEY, "").equals("[]"), "nothing left of it"); eq("Film 18", wl(), "Nuvio's own is still there");
        // its page was open: that finds an IMDb number with the guess, which is as much of a guess
        for (boolean there : new boolean[] {true, false}) { home(""); film(18, "tt18", "Film 18"); connect("=n-alex"); yes(""); Nuvio.Item opened = title("Vague", "movie", null, 18); opened.guessed = true; opened.matchId = 18; opened = Watchlist.read(Watchlist.write(Arrays.asList(opened))).get(0); opened.imdbId = "tt18"; save(opened); up(); eq("[]", "" + written, "not sent with that either"); eq("Vague", wl(), "it's here"); if (there) { phone(1, "movie", "tt18", "", 0); up(); } opened = Watchlist.read(U.prefs(c).getString(Watchlist.PREF_KEY, "")).get(0); eq(Watchlist.Result.REMOVED, remove(opened), "removed after its page was open"); eq("[]", "" + written, "in Nuvio nothing goes"); eq(there ? "Film 18" : "", wl(), "and here it's that one"); }
        // no internet, two of one name that never went: only the one you press
        home(""); connect("=n-alex"); yes(""); down = 503; old = title("Dune", "movie", "tt11", 11); old.year = "1984"; save(old); loose = title("Dune", "movie", null, 12); loose.year = "2021"; save(loose); eq("Dune, Dune", wl(), "two, not sent yet"); bare = title("Dune", "movie", "tt11", 0); bare.year = ""; eq(Watchlist.Result.REMOVED, remove(bare), "at once, without internet"); eq(12L, Watchlist.load(c).get(0).tmdbId, "the other one stays"); eq("Dune", wl(), "alone"); eq(Watchlist.Result.NOT_SAVED, remove(title("Else", "movie", "tt4712", 0)), "one that isn't on it"); down = 0;
        // TMDB gave it another IMDb number since you saved it: still the same one when it goes from the phone
        home(""); connect("=n-alex"); phone(1, "movie", "tt10", "", 0); yes(""); up(); save(title("Film 10", "movie", "tt99", 10)); restart(); up(); eq("[]", "" + written, "it's there"); eq("Film 10", wl(), "once"); gone(1, "movie", "tt10"); up(); up(); eq("", wl() + own(""), "gone there: gone here"); eq("[]", "" + written, "it doesn't go back");
        // TMDB doesn't answer, and takes its time: not one after the other for all of them
        home(""); connect("=n-alex"); for (int i = 200; i < 230; i++) { film(i, "tt" + i, "Film " + i); phone(1, "movie", "tt" + i, "", i * MIN); } tmdbDown = true; tmdbTakes = 8_000; int before = tmdbAsked; yes(""); int some = tmdbAsked - before; truth(some > 0 && some < 7, "it stops after a while: " + some); for (int i = 200; i < 230; i++) if (i % 3 == 0) save(title("Mine " + i, "movie", null, 1000 + i)); before = tmdbAsked; up(); some = tmdbAsked - before; truth(some < 14, "yours too: " + some); tmdbDown = false; tmdbTakes = 0; for (int i = 0; i < 3; i++) up(); truth(wl().contains("Film 229"), "and all of it comes once it answers");
        // TMDB answers, slowly: all of it comes by itself, in turns, and what wasn't asked for yet isn't sent under its other number
        home(""); connect("=n-alex"); for (int i = 200; i < 230; i++) { film(i, "tt" + i, "Film " + i); phone(1, "movie", (i < 210 ? "tmdb:" : "tt") + i, "", i * MIN); if (i < 210) save(title("Film " + i, "movie", "tt" + i, 0)); } tmdbTakes = 4_000; yes(""); String first = wl(); for (int i = 0; i < 12; i++) rest(); eq(30, wl().split(", ").length, "all of them, without coming back to Home"); eq("[]", "" + written, "they were all there"); tmdbTakes = 0; asked.clear(); before = tmdbAsked; rest(); rest(); eq(0, tmdbAsked - before + asked.size(), "and then it's quiet");
        // it says yes and keeps nothing, and TMDB is slow about the rest: not sent over and over
        home(""); connect("=n-alex"); yes(""); film(240, "", "Film 240"); Nuvio.Item kept = title("Film 240", "movie", null, 240); save(kept); up(); remove(title("Film 240", "movie", null, 240)); eq("", wl(), "TMDB's answer is on the TV now"); tmdbDown = true; for (int i = 241; i < 246; i++) save(title("Film " + i, "movie", null, i)); up(); written.clear(); deaf = true; tmdbTakes = 8_000; save(title("Film 240", "movie", null, 240)); up(); for (int i = 0; i < 12; i++) rest(); truth(!written.isEmpty() && written.size() < 5, "sent a few times at most: " + written.size()); deaf = tmdbDown = false; tmdbTakes = 0;
        // known by its name only: that's yours, never one that's only in Nuvio
        for (boolean mine : new boolean[] {true, false}) for (boolean two : new boolean[] {false, true}) {
            home(""); film(13, "tt13", "Heat"); film(14, "tt14", "Heat"); connect("=n-alex"); phone(1, "movie", "tt13", "", 0); if (two) phone(1, "movie", "tt14", "", DAY); if (mine) save(title("Heat", "movie", "tt13", 13)); yes(""); written.clear(); was = wl();
            eq(mine ? Watchlist.Result.REMOVED : Watchlist.Result.NOT_SAVED, remove(title("Heat", "movie", null, 0)), "by its name, " + mine + two); eq(mine ? "[1-movie|tt13]" : "[]", "" + written, "in Nuvio"); eq(!mine ? was : two ? "Heat" : "", wl(), "and here");
        }
        // one without any number is yours alone, also next to one of that name in Nuvio
        home(""); film(13, "tt13", "Heat"); connect("=n-alex"); save(title("Heat", "movie", null, 0)); phone(1, "movie", "tt13", "", 0); yes(""); written.clear(); eq("Heat, Heat", wl(), "two"); eq(Watchlist.Result.REMOVED, remove(shown("Heat")), "the first"); up(); eq("Heat", wl(), "one left"); eq(Watchlist.Result.REMOVED, remove(shown("Heat")), "the other"); up(); eq("", wl(), "and that goes too");
        for (int i = 11; i < 15; i++) film(i, "tt" + i, "Film " + i);
        // a TV that's full can't switch it off
        home(""); connect("=n-alex"); yes(""); stuck = true; OneList.stop(c, "p1"); eq(true, OneList.on(c, "p1"), "it says so"); restart(); eq(true, OneList.on(c, "p1"), "and that's how it is"); stuck = false; OneList.stop(c, "p1"); restart(); eq(false, OneList.on(c, "p1"), "off is off");
    }
    static void settleMain() { for (int i = 0; i < 200 && wl().isEmpty(); i++) try { Thread.sleep(5); } catch (InterruptedException e) { throw new RuntimeException(e); } while (!main.isEmpty()) main.remove(0).run(); }

"""
main = swap(main, ("work = new File(a[0]);", 'System.setProperty("sun.net.http.retryPost", "false"); work = new File(a[0]);'),  # this Java sends it twice by itself, a TV doesn't
            ("titles(); rule(); history(); seasons(); seen(); asking(); passes(); turns(); people(); opening(); yourLists();", "titles(); both(); numbers(); finished(); offline(); many(); changing(); ends(); switching(); names(); meanwhile(); big();"),
            ("Nuvio Connect, against a pretend Nuvio and a pretend TMDB", "One Watchlist with Nuvio, against a pretend Nuvio and a pretend TMDB"),
            ('? "S%1$s E%2$s" : "text"', '? "S%1$s E%2$s" : id == R.string.nc_one_stays ? "stays" : id == R.string.nc_one_again ? "again" : "text"'))
rest = swap(rest, ('"SignIn.java"):', '"SignIn.java", "OneList.java", "Watchlist.java"):'), ('        (copy / f).write_text(text, encoding="utf-8")', '        text = text.replace("static final int MAX = 300;", "static int MAX = 40;"); text = text.replace("static void savedChanged() {", "static int saw; static void savedChanged() { saw++;")\n        (copy / f).write_text(text, encoding="utf-8")'))
space["PROBE"] = PROBE + LIST + main
exec("def port():" + rest, space)
