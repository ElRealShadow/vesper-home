package com.vesper.home;

import android.content.Context;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ambient's pictures of a film (1.9.0): its normal picture first; when the film comes around again, one clean
 * alternate from TMDB if it has one ({@link Streaming#tmdbAlternate}), else the normal picture again. At most
 * {@link #PER_FILM} pictures a film. Home's Ambient and the TV's screensaver each keep one. The Spotlight keeps its one
 * picture. Main thread, except the lookup, which runs one at a time.
 *
 * <p>And which normal pictures have text on them (1.9.3): TMDB gives those a language. Then its best picture without
 * one comes instead ({@link #clean}), the same in the Spotlight, Ambient, the screensaver and Details. The marks come
 * from TMDB's users, so a picture with text can still slip through.
 *
 * <p>And one of its other pictures when that leaves more room for the words ({@link Room}), from the next time it comes up.
 *
 * <p>Never a soft one when the film has a sharp one (1.10.1): with one of {@link #SHARP_W} pixels or wider among the pictures
 * without text, only those count, for all of the above. A normal picture that's narrower steps aside for them, and so does
 * one that isn't TMDB's (from the Watchlist, or an add-on's list) when the title's number is certain ({@link #number}).
 *
 * <p>The one you chose yourself ({@link OtherPicture}) goes before all of that.
 */
final class FilmPictures {
    /** Pictures a film can have in Ambient: its normal one and one alternate. */
    static final int PER_FILM = 2;
    /** An alternate not on the TV by then is late: the normal picture comes instead. */
    static final long ALT_WAIT_MS = 12_000L;
    /** Whether a film's normal picture has text isn't known by then: the normal one comes. */
    static final long CLEAN_WAIT_MS = 4_000L;
    /** What a clean alternate must be: this wide or more, and this widescreen or more (width over height). */
    static final int MIN_W = 1280, SHARP_W = 1920;
    static final double MIN_ASPECT = 1.65;

    /** How many times each film was really on the wall here: not its turn in the shuffle, not a picture that failed. */
    private final Map<String, Integer> shown = new LinkedHashMap<String, Integer>(32, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Integer> e) { return size() > 256; }
    };
    /** A lookup is on its way: the next film takes its normal picture (one at a time, never a burst). */
    private boolean looking;
    /** The normal picture that comes if the alternate is late; taken away when it isn't needed. */
    private Runnable plainLater;
    /** Which turn is the newest: an older one's answers are dropped. */
    private int gen;
    /** Where the last turn's picture goes: a new turn, or {@link #stop}, takes it back at once (Img.forget). */
    private Object lastTarget;
    /**
     * The alternate each film got, with the normal picture it was chosen beside: the same one next time while that
     * picture stays (TMDB's answer, asked again after six hours, could rank another first).
     */
    private final Map<String, String[]> alternates = new LinkedHashMap<String, String[]>(32, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String[]> e) { return size() > 256; }
    };

    /** For each normal picture TMDB answered about ({@link #key}): the one that comes instead, by its file, or "" to keep it. */
    private static final Map<String, String> CLEAN = java.util.Collections.synchronizedMap(new LinkedHashMap<String, String>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> e) { return size() > 256; }
    });

    /**
     * The title's certain number: TMDB's with its kind ("tv/42"), else IMDb's. Null when it was only found by name: a
     * namesake's picture never comes.
     */
    static String number(Nuvio.Item it) {
        String path = it == null ? null : it.surePath();
        return path != null || it == null ? path : Addons.imdbOf(it.imdbId);
    }

    /**
     * What an answer about a normal picture is kept under: its file when it's TMDB's; else the title's number (1.10.1), but
     * not for an episode: its own picture stays, and says nothing about the series. Null: nothing to ask.
     */
    static String key(Nuvio.Item it, String normal) {
        String file = tmdbFile(normal);
        if (file != null) return file;
        return it == null || normal == null || normal.isEmpty() || it.episode != null && !it.episode.isEmpty() ? null : number(it);
    }

    /** The picture that comes instead of this normal one (its address, original size); null: keep the normal one, or nothing known yet. */
    static String clean(Nuvio.Item it, String normal) {
        String key = key(it, normal), found = key == null ? null : CLEAN.get(key);
        return found == null || found.isEmpty() ? null : Streaming.Art.backdrop(found);
    }

    /** Whether there's nothing more to ask about this normal picture: TMDB answered, or can't be asked. */
    static boolean known(Nuvio.Item it, String normal) {
        String key = key(it, normal);
        return key == null || CLEAN.containsKey(key) || !known(it);
    }

    /** Whether TMDB can be asked about this title: by its number there, or by IMDb's. */
    static boolean known(Nuvio.Item it) { return it.tmdbPath() != null || number(it) != null; }

    /**
     * TMDB's list of a title's backdrops came, with its logos: whether its normal picture has text or is a soft one, and
     * what comes instead. {@code still}: it may be a picture of the episode, which that list never has; then it stays.
     * {@code key}: see {@link #key}.
     */
    static void learn(String key, String normal, List<Backdrop> all, boolean still) {
        if (key == null || all == null || all.isEmpty()) return;
        String file = tmdbFile(normal), instead = null;
        if (sharp(all) && (file == null || soft(all, file)) || file != null && hasText(all, file, still)) instead = best(all, file);
        CLEAN.put(key, instead == null ? "" : instead);
    }

    /** Whether TMDB says this picture is narrower than the screen. One it doesn't list (an episode's): not known, so no. */
    private static boolean soft(List<Backdrop> all, String file) {
        for (Backdrop b : all) if (b != null && file.equals(b.file)) return b.width < SHARP_W;
        return false;
    }

    /** Whether there's one without text that fills a full-HD screen. */
    static boolean sharp(List<Backdrop> all) {
        for (Backdrop b : all) if (fits(b, SHARP_W)) return true;
        return false;
    }

    private static boolean fits(Backdrop b, int width) {
        return b != null && b.file != null && b.file.startsWith("/") && b.file.length() > 1 && (b.lang == null || b.lang.isEmpty())
                && b.width >= width && b.aspect >= MIN_ASPECT;
    }

    /**
     * The files of the pictures that count, the best first: without text, {@link #MIN_ASPECT} or wider, and {@link #SHARP_W}
     * pixels wide or more; only when there's none of those, {@link #MIN_W}. By their votes, then by their rating. Plain Java.
     */
    static List<String> fitting(List<Backdrop> all) {
        List<Backdrop> l = new java.util.ArrayList<>();
        int width = sharp(all) ? SHARP_W : MIN_W;
        for (Backdrop b : all) if (fits(b, width)) l.add(b);
        java.util.Collections.sort(l, (a, b) -> a.votes != b.votes ? Integer.compare(b.votes, a.votes) : Double.compare(b.rating, a.rating));
        List<String> files = new java.util.ArrayList<>();
        for (Backdrop b : l) files.add(b.file);
        return files;
    }

    private static String best(List<Backdrop> all, String butNot) {
        for (String f : fitting(all)) if (!f.equals(butNot)) return f;
        return null;
    }

    /**
     * Whether TMDB gives the picture a language, so there's text on it. The list has the pictures without one, in
     * English and in your language: one that isn't in it has another language, unless it's an episode's. Plain Java.
     */
    static boolean hasText(List<Backdrop> all, String file, boolean still) {
        for (Backdrop b : all) if (b != null && file.equals(b.file)) return b.lang != null && !b.lang.isEmpty();
        return !still;
    }

    /** One at a time and behind everything else: on a slow line these small pictures would hold up Details and Search. */
    static final java.util.concurrent.ExecutorService ROOM = Lanes.of(1, r -> {
        Thread t = new Thread(r, "vesper-room");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    /**
     * After {@link #learn}: whether another picture leaves more room for the words. Small copies of three at most, so on a
     * thread of its own; what's on the wall meanwhile stays, and the answer counts from the next time. An episode's own
     * picture isn't in TMDB's list of the series, and stays.
     */
    static void room(Context c, String key, String normal, List<Backdrop> all) {
        String clean = key == null ? null : CLEAN.get(key);
        if (clean == null) return; // nothing learned about it
        String now = clean.isEmpty() ? tmdbFile(normal) : clean;
        if (now == null || !listed(all, now)) return;
        List<String> files = Room.files(all, now);
        if (files.size() < 2) return;
        List<Room.Look> looks = new java.util.ArrayList<>();
        for (String f : files) {
            looks.add(look(c, "https://image.tmdb.org/t/p/w300" + f));
            if (Room.stays(looks.get(0))) return;
        }
        int best = Room.choose(looks);
        if (best > 0) CLEAN.put(key, files.get(best));
    }

    static boolean listed(List<Backdrop> all, String file) {
        for (Backdrop b : all) if (b != null && file.equals(b.file)) return true;
        return false;
    }

    /** Null: it can't be had now. Not through the pictures in memory: those are for what's on the screen. */
    private static Room.Look look(Context c, String uri) {
        byte[] bytes = Img.bytes(c, uri);
        android.graphics.Bitmap b = bytes == null ? null : android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if (b == null) return null;
        int w = b.getWidth(), h = b.getHeight();
        int[] argb = new int[w * h];
        b.getPixels(argb, 0, w, 0, 0, w, h);
        b.recycle();
        return w < Room.W || h < Room.H ? null : Room.look(argb, w, h);
    }

    /** One of TMDB's backdrops of a title, as its /images answer lists it. */
    static final class Backdrop {
        final String file, lang;
        final int width, votes;
        final double aspect, rating;

        Backdrop(String file, String lang, int width, double aspect, int votes, double rating) {
            this.file = file;
            this.lang = lang;
            this.width = width;
            this.aspect = aspect;
            this.votes = votes;
            this.rating = rating;
        }
    }

    /** Whether a film shown this many times takes its alternate now: never the first time, then every other time. */
    static boolean alternateTurn(int timesShown) {
        return PER_FILM > 1 && timesShown > 0 && timesShown % PER_FILM != 0;
    }

    /**
     * The file of a TMDB picture's address ("/abc.jpg"), whatever size it asks for; null for another address. Plain
     * Java, for the host checks.
     */
    /** Whether {@code url} is one of TMDB's pictures of this title: then the answer is about the right one. */
    static boolean among(List<Backdrop> all, String url) {
        String file = tmdbFile(url);
        if (file != null) for (Backdrop b : all) if (file.equals(b.file)) return true;
        return false;
    }

    static String tmdbFile(String url) {
        if (url == null) return null;
        String at = "image.tmdb.org/t/p/";
        int i = url.indexOf(at);
        if (i < 0) return null;
        int slash = url.indexOf('/', i + at.length());
        if (slash < 0) return null;
        int end = url.length();
        int q = url.indexOf('?', slash), h = url.indexOf('#', slash);
        if (q >= 0) end = Math.min(end, q);
        if (h >= 0) end = Math.min(end, h);
        return end - slash > 1 ? url.substring(slash, end) : null;
    }

    /**
     * The alternate's file among a title's backdrops: the best one that counts ({@link #fitting}), but not the file of the
     * {@code first} picture. Null when none fits, or when the first picture isn't TMDB's (its file can't be told apart).
     */
    static String choose(List<Backdrop> all, String first) {
        String firstFile = tmdbFile(first);
        return all == null || firstFile == null ? null : best(all, firstFile);
    }

    /** A film was on the wall, really: the next time it comes, it may take its other picture. */
    void shown(Nuvio.Item it) {
        if (it == null) return;
        String k = HomeActivity.trendKey(it);
        Integer n = shown.get(k);
        shown.put(k, n == null ? 1 : n + 1);
    }

    int times(Nuvio.Item it) {
        Integer n = it == null ? null : shown.get(HomeActivity.trendKey(it));
        return n == null ? 0 : n;
    }

    /**
     * Loads the film's picture for this turn into {@code cb}: its normal one ({@code picture}, asked for at {@code size}),
     * or, when it's the alternate's turn, the alternate at the same size. Missing, offline or late: the normal one.
     * The same {@code owner} and {@code target} for both, so only the newest is answered; a newer turn, or
     * {@link #stop}, drops what this one still had on its way. Whether the normal one has text is asked first when
     * TMDB hasn't said so yet (1.9.3), a few seconds at most.
     */
    void load(final Context app, final Nuvio.Item it, String picture, final String size, final int reqW,
              final Object owner, final Object target, final Img.Cb cb) {
        load(app, it, picture, size, reqW, owner, target, null, cb);
    }

    /** {@code again}: the very picture it had when you saw it, when you go back to it ({@link #came}); its normal one if that can't be had. */
    void load(final Context app, final Nuvio.Item it, String picture, final String size, final int reqW,
              final Object owner, final Object target, final String again, final Img.Cb cb) {
        stop();
        lastTarget = target;
        final int g = gen;
        if (again != null) {
            get(app, again, reqW, owner, target, bm -> {
                if (g != gen) return;
                if (bm != null) cb.done(bm);
                else turn(app, it, picture, size, reqW, owner, target, g, true, cb);
            });
            return;
        }
        final String mine = OtherPicture.of(app, it); // the one you chose goes before every rule (1.10.1)
        if (mine != null) {
            get(app, Img.sized(mine, size), reqW, owner, target, bm -> {
                if (g != gen) return;
                if (bm != null) cb.done(bm);
                else turn(app, it, picture, size, reqW, owner, target, g, false, cb);
            });
            return;
        }
        if (looking || known(it, picture) || android.text.TextUtils.isEmpty(Streaming.tmdbKey(app))) {
            turn(app, it, picture, size, reqW, owner, target, g, false, cb);
            return;
        }
        final boolean[] gone = {false};
        final Runnable go = () -> {
            if (gone[0] || g != gen) return;
            gone[0] = true;
            dropPlain();
            turn(app, it, picture, size, reqW, owner, target, g, false, cb);
        };
        plainLater = go;
        U.MAIN.postDelayed(go, CLEAN_WAIT_MS);
        looking = true;
        U.IO.execute(() -> {
            try {
                Streaming.askPictures(app, it); // the answer with its logo, which Ambient shows too
            } catch (Throwable ignored) {
            }
            U.MAIN.post(() -> {
                looking = false;
                go.run();
            });
        });
    }

    /** The address of the picture that came last. */
    private String came;

    /** Asked in the answer itself: which picture that is. */
    String came() { return came; }

    private void get(Context app, final String uri, int reqW, Object owner, Object target, final Img.Cb cb) {
        Img.load(app, uri, reqW, Img.Lane.HERO, owner, target, bm -> {
            came = uri;
            cb.done(bm);
        });
    }

    /** The turn itself, once it's known (or late) whether the normal picture has text. */
    private void turn(final Context app, final Nuvio.Item it, final String picture, final String size, final int reqW,
              final Object owner, final Object target, final int g, final boolean again, final Img.Cb cb) {
        final String clean = clean(it, picture);
        final String normal = Img.sized(clean == null ? picture : clean, size);
        // every answer of this turn, the normal picture's too, only while it's still the newest turn
        final Img.Cb mine = bm -> { if (g == gen) cb.done(bm); };
        // a better picture than its own, and there's none (Addons.wideBackdrop, as of some YouTube videos): its own, unless
        // that's a portrait poster (1.9.3)
        final String own = Img.sized(Addons.ownWide(it), size);
        final Img.Cb last = own == null || own.equals(Img.sized(picture, size)) ? mine : bm -> {
            if (g != gen) return;
            if (bm != null) mine.done(bm);
            else get(app, own, reqW, owner, target, mine);
        };
        // the one without text doesn't load: the normal one after all
        final Img.Cb first = clean == null ? last : bm -> {
            if (g != gen) return;
            if (bm != null) mine.done(bm);
            else get(app, Img.sized(picture, size), reqW, owner, target, last);
        };
        if (again || looking || number(it) == null || !alternateTurn(times(it)) || android.text.TextUtils.isEmpty(Streaming.tmdbKey(app))) {
            get(app, normal, reqW, owner, target, first);
            return;
        }
        final String film = HomeActivity.trendKey(it);
        final boolean[] settled = {false};
        final Runnable plain = () -> {
            if (settled[0] || g != gen) return;
            settled[0] = true;
            dropPlain();
            get(app, normal, reqW, owner, target, first);
        };
        plainLater = plain;
        U.MAIN.postDelayed(plain, ALT_WAIT_MS);
        String[] had = alternates.get(film);
        if (had != null && had[0].equals(normal)) { // chosen before, beside this same picture: that one again
            alternate(app, had[1], size, reqW, owner, target, g, settled, plain, mine);
            return;
        }
        looking = true;
        U.IO.execute(() -> {
            String alt = null;
            try {
                alt = Streaming.tmdbAlternate(app, it, normal);
            } catch (Throwable ignored) {
            }
            final String found = alt;
            U.MAIN.post(() -> {
                looking = false;
                if (settled[0] || g != gen) return;
                if (found == null) { plain.run(); return; }
                alternates.put(film, new String[] {normal, found});
                alternate(app, found, size, reqW, owner, target, g, settled, plain, mine);
            });
        });
    }

    /** The alternate at the turn's size into {@code cb}; missing or late: {@code plain}, the normal picture. */
    private void alternate(Context app, String alt, String size, int reqW, Object owner, Object target, final int g,
                           final boolean[] settled, final Runnable plain, final Img.Cb cb) {
        get(app, Img.sized(alt, size), reqW, owner, target, bm -> {
            if (settled[0] || g != gen) return;
            if (bm == null) { plain.run(); return; }
            settled[0] = true;
            dropPlain();
            cb.done(bm);
        });
    }

    /**
     * Ambient ended, or another turn began: what the last turn still had on its way is dropped, its picture's place
     * taken back at once (a new turn still looking up its alternate hasn't asked for a picture yet).
     */
    void stop() {
        gen++;
        dropPlain();
        if (lastTarget != null) Img.forget(lastTarget);
        lastTarget = null;
    }

    private void dropPlain() {
        if (plainLater != null) U.MAIN.removeCallbacks(plainLater);
        plainLater = null;
    }
}
