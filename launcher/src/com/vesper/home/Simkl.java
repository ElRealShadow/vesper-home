package com.vesper.home;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** {@link Tracker} at Simkl: what's paused, and what's next of what someone is watching. As its pages for other apps say it (api.simkl.org). */
final class Simkl extends Tracker {
    private static final String HOST = "https://api.simkl.com";
    /** Vesper's own number there. It isn't a secret: this kind of app has none. */
    private static final String APP = "df659fb643980ff84c9fa5ad91ccc3a3dc186a4d6abaecab4303a2565049ce08";

    Simkl() {
        super("Simkl", "simkl.com", "simkl_", APP, "media:read", "/oauth2/device", "/oauth2/token", "/oauth2/revoke", "/sync/activities",
                new String[] {"/sync/playback", "", "movies.all tv_shows.all anime.all"},
                new String[] {"/sync/all-items/shows/watching", "shows", "tv_shows.watching tv_shows.plantowatch tv_shows.completed tv_shows.hold tv_shows.dropped tv_shows.removed_from_list"},
                new String[] {"/sync/all-items/anime/watching", "anime", "anime.watching anime.plantowatch anime.completed anime.hold anime.dropped anime.removed_from_list"});
    }

    /** Who's asking, as Simkl wants it in every address: Vesper, and which one. Nothing about you. */
    @Override String url(Context c, String path) throws IOException {
        String v = Updater.currentVersion(c);
        return HOST + path + "?client_id=" + form(APP) + "&app-name=vesper-home&app-version=" + form(v.isEmpty() ? "1" : v);
    }

    @Override List<NuvioAccount.Entry> read(int i, JSONArray l) { return i == 0 ? paused(l) : next(l); }

    /** What was stopped halfway. */
    private static List<NuvioAccount.Entry> paused(JSONArray l) {
        List<NuvioAccount.Entry> out = new ArrayList<>();
        for (int i = 0; i < l.length(); i++) {
            JSONObject o = l.optJSONObject(i), t = null;
            if (o == null) continue;
            for (String k : new String[] {"movie", "show", "anime"}) if (t == null) t = o.optJSONObject(k);
            if (t == null) continue;
            boolean film = "movie".equals(o.optString("type")) || "movie".equals(t.optString("anime_type"));
            NuvioAccount.Entry e = entry(t, film, NuvioAccount.text(o, "paused_at"));
            JSONObject at = film ? null : o.optJSONObject("episode");
            if (e != null && at != null) { // an anime's own numbers start again with every part: those of the whole series, or none
                String whose = o.optJSONObject("anime") == null ? "" : "tvdb_";
                e.season = at.optInt(whose + "season");
                e.episode = at.optInt(whose + "number");
            }
            if (e != null) e = halfway(e, o.optDouble("progress", 0), false);
            if (e != null) out.add(e);
        }
        return out;
    }

    private static final Pattern EPISODE = Pattern.compile("(?:S(\\d{1,4}))?E(\\d{1,5})");

    /** What's next of what they're watching: neither what they're up to date with, nor what they never began. */
    private static List<NuvioAccount.Entry> next(JSONArray l) {
        List<NuvioAccount.Entry> out = new ArrayList<>();
        for (int i = 0; i < l.length(); i++) {
            JSONObject o = l.optJSONObject(i), t = o == null ? null : o.optJSONObject("show");
            if (t == null || NuvioAccount.text(o, "last_watched").isEmpty() || "movie".equals(o.optString("anime_type"))) continue;
            Matcher m = EPISODE.matcher(NuvioAccount.text(o, "next_to_watch"));
            NuvioAccount.Entry e = m.matches() ? entry(t, false, NuvioAccount.text(o, "last_watched_at")) : null;
            if (e == null) continue;
            e.season = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
            e.episode = Integer.parseInt(m.group(2));
            e.of = e.season > 0 ? 0 : o.optInt("total_episodes_count");
            out.add(e);
        }
        return out;
    }
}
