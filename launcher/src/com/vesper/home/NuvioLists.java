package com.vesper.home;

import android.content.Context;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;

/**
 * The film and series lists of the add-ons someone has in Nuvio, for one page of the setup (after 1.10.1): which of them on
 * Home, beside the Watchlist? Asked once, for whoever is on; it only reads. Only the add-ons of what you tick come to
 * Vesper ({@link Addons}), and nothing changes in Nuvio.
 *
 * An add-on's address can hold someone's own key: it goes to that add-on and nowhere else, and is never shown or logged.
 */
final class NuvioLists {
    /** So many add-ons are read, and so many lists shown, at most. */
    static final int ADDONS = 20, MOST = 60;

    static final class Found {
        /** Its add-on, and what that calls itself. */
        final String url, addon;
        /** {@link Addons.HomeList#key}. */
        final String key, name;
        final boolean series;

        Found(String url, String addon, Stremio.Catalog cat) {
            this.url = url;
            this.addon = addon;
            key = Addons.homeKey(PlaylistParser.fingerprint(url), cat.type, cat.id);
            name = cat.name.isEmpty() ? addon : cat.name;
            series = "series".equals(cat.type);
        }

        /** What's in it; and whose it is, when there's another one like it. */
        String under(List<Found> all) {
            String kind = series ? Tr.s(R.string.series) : Tr.s(R.string.films);
            for (Found f : all) if (f != this && f.series == series && f.name.equalsIgnoreCase(name)) return kind + "  \u00b7  " + addon;
            return kind;
        }
    }

    // On the main thread, all of it: what each add-on has, in Nuvio's order; and how many are still being read (-1: Nuvio itself is).
    private final List<List<Found>> read = new ArrayList<>();
    private int left = -1;
    /** Runs once, when everything is there. */
    Runnable came;
    /** Whose they are. */
    private final String me;

    NuvioLists(Context c) {
        final Context app = c.getApplicationContext();
        me = Profiles.activeId(app);
        NuvioConnect.ONE.execute(() -> {
            final List<String> urls = new ArrayList<>();
            try {
                NuvioConnect.Link l = NuvioConnect.link(app, me);
                List<NuvioAccount.Person> all = l == null ? new ArrayList<>() : NuvioAccount.people(app);
                if (l != null && l.now(all).state == NuvioConnect.OPEN) for (String s : NuvioAccount.addons(app, NuvioConnect.find(all, l.id).addons)) {
                    String url = Stremio.baseUrl(s);
                    if (url != null && !urls.contains(url) && urls.size() < ADDONS) urls.add(url);
                }
            } catch (Exception none) {
                // no answer: then there's no question
            }
            U.MAIN.post(() -> read(urls));
        });
    }

    private void read(List<String> urls) {
        left = urls.size();
        ExecutorService some = Lanes.of(6); // a slow one doesn't keep the others
        for (final String url : urls) {
            final List<Found> its = new ArrayList<>();
            read.add(its);
            some.execute(() -> {
                final List<Found> got = of(url);
                U.MAIN.post(() -> {
                    its.addAll(got);
                    left--;
                    if (done()) tell();
                });
            });
        }
        some.shutdown();
        if (done()) tell();
    }

    private void tell() {
        if (came != null) came.run();
        came = null;
    }

    boolean done() { return left == 0; }

    private static List<Found> of(String url) {
        try {
            return of(url, Stremio.parseManifest(new JSONObject(Stremio.fetch(Stremio.manifestUrl(url), Stremio.MAX_MANIFEST))));
        } catch (Throwable t) { // it doesn't answer, or it's none
            return new ArrayList<>();
        }
    }

    /** The lists of one add-on that can be on Home: as {@link Addons#homeLists}. */
    static List<Found> of(String url, Stremio.Manifest m) {
        List<Found> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (!m.id.isEmpty() && !m.name.isEmpty() && !m.configurationRequired) for (Stremio.Catalog cat : m.catalogs) {
            if (!Addons.homeType(cat.type) || cat.otherRequired || cat.genreRequired) continue;
            Found f = new Found(url, m.name, cat);
            if (seen.add(f.key)) out.add(f);
        }
        return out;
    }

    /** What's there by now, in Nuvio's order, without the ones that are on Home already or have no room there. */
    List<Found> all(Context c) {
        List<Found> out = new ArrayList<>();
        List<String> had = shelf(c);
        if (had.size() >= Addons.MAX_SHELF) return out;
        Set<String> urls = urls(c);
        for (List<Found> its : read) for (Found f : its) if (!had.contains(f.key) && (urls.size() < Addons.MAX || urls.contains(f.url)) && out.size() < MOST) out.add(f);
        return out;
    }

    /** The add-ons in Vesper. */
    private static Set<String> urls(Context c) {
        Set<String> out = new HashSet<>();
        for (Addons.Addon a : Addons.list(c)) out.add(a.url);
        return out;
    }

    /** What's beside the Watchlist now, as Settings counts it. */
    private static List<String> shelf(Context c) {
        List<String> had = Addons.parseShelf(U.prefs(c).getString(Addons.P_SHELF, "")), kept = Addons.keepPicked(c, had);
        return kept != null ? kept : had;
    }

    /** Why {@code f} can't come too, next to {@code picked}; null: it can. */
    static String full(Context c, Collection<Found> picked, Found f) {
        if (shelf(c).size() + picked.size() >= Addons.MAX_SHELF) return Tr.s(R.string.shelf_full, Addons.MAX_SHELF);
        Set<String> urls = urls(c);
        for (Found p : picked) urls.add(p.url);
        return urls.add(f.url) && urls.size() > Addons.MAX ? Tr.s(R.string.su_lists_full, Addons.MAX) : null;
    }

    /** Puts them on Home, with their add-ons in Vesper; off the main thread. What went wrong with one, or null; {@code added} gets the ones that are there. */
    String add(Context c, List<Found> picked, List<Found> added) {
        String wrong = null;
        Set<String> here = urls(c), tried = new HashSet<>();
        for (Found f : picked) {
            if (!me.equals(Profiles.activeId(c))) break; // Home was pressed, and someone else is on by now
            if (!here.contains(f.url) && tried.add(f.url)) try {
                Addons.add(c, f.url, true);
                here.add(f.url);
            } catch (Stremio.Failure e) {
                wrong = f.addon + ": " + e.getMessage();
            }
            if (here.contains(f.url)) added.add(f);
        }
        synchronized (Profiles.class) {
            if (!me.equals(Profiles.activeId(c))) added.clear();
            List<String> keys = shelf(c);
            for (java.util.Iterator<Found> i = added.iterator(); i.hasNext(); ) {
                String key = i.next().key;
                if (keys.contains(key)) continue;
                if (keys.size() < Addons.MAX_SHELF) keys.add(key);
                else { // more came meanwhile (the setup left and opened again): it says so, and doesn't count it
                    i.remove();
                    wrong = Tr.s(R.string.shelf_full, Addons.MAX_SHELF);
                }
            }
            if (!added.isEmpty()) Addons.saveShelf(c, keys);
        }
        return wrong;
    }
}
