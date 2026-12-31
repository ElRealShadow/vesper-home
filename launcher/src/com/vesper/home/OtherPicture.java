package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The pictures you chose yourself (1.10.1, "Another picture"): for a film or series, by its certain number, one of TMDB's.
 * It goes before every rule Vesper has for it, on Home, on the film's page, in Ambient and in the screensaver. For
 * everyone on this TV, and in the backup. The choosing is {@link PictureChooser}.
 */
final class OtherPicture {
    private OtherPicture() {}

    /** One a line, the oldest first: "movie/603 tt0133093 /abc.jpg", with a dash for a number that isn't known. */
    static final String P = "own_pictures_v1";
    /** So many titles; past it the oldest go. */
    static final int MOST = 300;
    /** Pictures to choose from, Vesper's own choice included. */
    static final int SHOWN = 12;
    private static final String NONE = "-";

    private static String read = "";
    /** By number, TMDB's and IMDb's both: the picture's file. */
    private static Map<String, String> byNumber = new HashMap<>();

    /** The picture you chose for this title (its address, original size), or null. */
    static String of(Context c, Nuvio.Item it) {
        if (it == null) return null;
        String file = file(U.prefs(c).getString(P, ""), it.surePath(), Addons.imdbOf(it.imdbId));
        return file == null ? null : Streaming.Art.backdrop(file);
    }

    static synchronized String file(String saved, String path, String imdb) {
        if (saved == null) saved = "";
        if (!saved.equals(read)) {
            Map<String, String> m = new HashMap<>();
            for (String[] l : lines(saved)) for (int i = 0; i < 2; i++) if (!NONE.equals(l[i])) m.put(l[i], l[2]);
            byNumber = m;
            read = saved;
        }
        String file = path == null ? null : byNumber.get(path);
        return file != null || imdb == null ? file : byNumber.get(imdb);
    }

    /** Keeps {@code file} for the title with these numbers (null: not known); null: Vesper chooses again. */
    static void keep(Context c, String path, String imdb, String file) {
        SharedPreferences p = U.prefs(c);
        p.edit().putString(P, with(p.getString(P, ""), path, imdb, file)).apply();
    }

    static String with(String saved, String path, String imdb, String file) {
        List<String[]> l = lines(saved);
        for (int i = l.size() - 1; i >= 0; i--) {
            String[] x = l.get(i);
            if (!x[0].equals(path) && !x[1].equals(imdb)) continue;
            l.remove(i);
            if (path == null && !NONE.equals(x[0])) path = x[0]; // its other number stays known: an add-on's list only has that one
            if (imdb == null && !NONE.equals(x[1])) imdb = x[1];
        }
        if (file != null && (path != null || imdb != null)) l.add(new String[] {path == null ? NONE : path, imdb == null ? NONE : imdb, file});
        StringBuilder s = new StringBuilder();
        for (String[] x : l.subList(Math.max(0, l.size() - MOST), l.size())) s.append(s.length() == 0 ? "" : "\n").append(x[0]).append(' ').append(x[1]).append(' ').append(x[2]);
        return s.toString();
    }

    /** What's written there, without a line this version can't read (a backup can be edited by hand). */
    private static List<String[]> lines(String saved) {
        List<String[]> out = new ArrayList<>();
        for (String l : (saved == null ? "" : saved).split("\n")) {
            String[] x = l.split(" ");
            if (x.length == 3 && x[0].matches("-|(movie|tv)/[1-9]\\d{0,11}") && x[1].matches("-|tt\\d{1,12}") && x[2].matches("/[A-Za-z0-9_-]{1,80}\\.(jpg|jpeg|png|webp)")) out.add(x);
        }
        return out;
    }

    /**
     * The pictures to choose from, by their address: first Vesper's own choice ({@code own}), then TMDB's without text that
     * count, the best first. The one you have now ({@code kept}, a file; null: none) is always among them. {@code own}
     * comes once, unless it's also the very one you keep.
     */
    static List<String> choices(List<String> fitting, String own, String kept) {
        String auto = FilmPictures.tmdbFile(own);
        List<String> l = new ArrayList<>();
        for (String f : fitting) if (l.size() < SHOWN - 1 && (!f.equals(auto) || f.equals(kept))) l.add(f);
        if (kept != null && !l.contains(kept)) {
            if (l.size() == SHOWN - 1) l.remove(l.size() - 1);
            l.add(kept);
        }
        List<String> out = new ArrayList<>(Collections.singletonList(own));
        for (String f : l) out.add(Streaming.Art.backdrop(f));
        return out;
    }
}
