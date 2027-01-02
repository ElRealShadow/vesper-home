package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * "My playlist": your own M3U/M3U8 list (and optionally an XMLTV guide) as one more source in the Live TV
 * guide. Vesper ships no lists. Playlist links usually hold the provider's username and password, so they are
 * kept only in this app's private storage on the TV, never logged, and never shown again after saving.
 * Up to three (1.9.3), shown as one: the guide has all their channels together. Underneath each keeps its own link,
 * guide and last good copy, and its channels are only matched with its own guide. Removing one leaves the others their
 * number, which their favourites go by.
 */
final class Playlist {
    /** The first keeps the names 1.9.2 and earlier gave the only one: its settings, files and favourites. */
    private Playlist(int n) {
        this.n = n;
        cc = CC + (n == 1 ? "" : n);
    }

    /** Which one: 1 to 3. */
    final int n;
    /** What this playlist's channels go by (their key is "cc:id"): "playlist", "playlist2", "playlist3". */
    final String cc;

    /** Pseudo-country of the guide that holds all of them (no real country code is this long). */
    static final String CC = "playlist";
    /** Source key in the guide's source filter. */
    static final String SRC = "my";
    /** Its name, as Settings calls it (a text id). */
    static final int NAME = R.string.set_livetv_playlist;

    /** The settings as the first one has them; {@link #k} gives this one's, {@link #first} goes back. */
    static final String P_URL = "pl_url", P_GUIDE = "pl_guide_url";
    private static final String P_COUNT = "pl_count", P_AT = "pl_at", P_FP = "pl_fp";
    private static final String P_GUIDE_AT = "pl_guide_at", P_GUIDE_FP = "pl_guide_fp", P_GUIDE_N = "pl_guide_n";
    /** The last problem loading the list or its guide (showable, never the link), cleared by the next good load. */
    private static final String P_ERR = "pl_err", P_GUIDE_ERR = "pl_guide_err";
    /** When a guide download started and hasn't finished: if the app died meanwhile, don't try again right away. */
    private static final String P_GUIDE_TRY = "pl_guide_try";
    /** The guide's country before the playlists took its place, put back when the last one is removed. */
    private static final String P_PREV_CC = "pl_prev_cc";

    static final long REFRESH_MS = 24 * 3600_000L;
    private static final long RETRY_MS = 30 * 60_000L;
    /** With no list saved there's nothing to look at meanwhile: then it's a minute. */
    private static final long EMPTY_RETRY_MS = 60_000L;
    /** A guide that broke off, or a download the app didn't survive, is tried again after this long. */
    private static final long CUT_RETRY_MS = 3 * 3600_000L;
    /** Guide window kept on disk: what's on now through the next 30 hours (refreshed daily). */
    private static final long GUIDE_AHEAD_S = 30 * 3600L;
    /** Download caps: the list, the guide as sent (gzipped or not) and the guide's XML once unpacked. */
    private static final long MAX_LIST = 200L << 20, MAX_GUIDE_RAW = 1L << 30, MAX_GUIDE_XML = 1L << 30;
    private static final String UA = "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 Chrome/120 Safari/537.36";

    /**
     * Guide downloads can take a minute on a big list, so they get their own thread instead of the shared pool: one for
     * all playlists, one download after the other, as a small TV hasn't the memory for two big ones.
     */
    static final java.util.concurrent.ExecutorService BG = Lanes.of(1, r -> {
        Thread t = new Thread(r, "vesper-playlist");
        t.setDaemon(true);
        return t;
    });

    /** Guards the saved files and their prefs; held only for short reads and the final rename, never for a download. */
    private static final Object CH_LOCK = new Object();
    /** One channel-list download at a time (others wait, then find it fresh). */
    private static final Object FETCH_LOCK = new Object();
    private static final ReentrantLock GUIDE_LOCK = new ReentrantLock();
    /**
     * Bumped when the playlist is saved, replaced or removed ({@code listGen}), or when its guide link changes
     * ({@code guideGen}, also bumped with the list): downloads still running for the old one stop at their next read.
     */
    private final AtomicInteger listGen = new AtomicInteger(), guideGen = new AtomicInteger();
    private static final AtomicBoolean REFRESH_QUEUED = new AtomicBoolean();
    /** When this process started using the playlist: a guide attempt marked before this one didn't finish. */
    private static final long STARTED = System.currentTimeMillis();
    private volatile long chFailAt, guideFailAt;
    /** The list's last failure was one that passes ({@link Failure#soon}). */
    private volatile boolean chSoon;
    /** The channels last read, kept while all playlists' together aren't more than one may have ({@link #keep}). */
    private volatile PlaylistParser.Result memo;
    private volatile String memoTag;
    /** The saved copy that names no guide, once it was read ({@link #due}). */
    private volatile String noGuide;

    /** All of them, set or not, in order. */
    static final Playlist[] ALL = {new Playlist(1), new Playlist(2), new Playlist(3)};

    /** The playlist a channel's code stands for, or null (a country, an add-on list). */
    static Playlist of(String cc) {
        for (Playlist p : ALL) if (p.cc.equals(cc)) return p;
        return null;
    }

    /** Whether this is a channel of one of your playlists. */
    static boolean isCc(String cc) { return of(cc) != null; }

    /** Whether there's a playlist at all: then the guide has "My playlist". */
    static boolean any(Context c) { return !set(c).isEmpty(); }

    /** The ones that are set, in order. */
    static List<Playlist> set(Context c) {
        List<Playlist> l = new ArrayList<>();
        for (Playlist p : ALL) if (p.configured(c)) l.add(p);
        return l;
    }

    /** The ones Settings and the phone page show: those that are set and the first free one, where a new link goes. */
    static boolean offered(boolean[] set, int i) {
        if (set[i]) return true;
        for (int k = 0; k < i; k++) if (!set[k]) return false;
        return true;
    }

    /** Which are set, for {@link #offered}. */
    static boolean[] which(Context c) {
        boolean[] b = new boolean[ALL.length];
        for (int i = 0; i < b.length; i++) b[i] = ALL[i].configured(c);
        return b;
    }

    /** How Settings and the phone page tell them apart: "My playlist", "My playlist 2", "My playlist 3". */
    String name() { return Tr.t(NAME) + (n == 1 ? "" : " " + n); }

    /** This playlist's own setting for one of the first's: pl_url, pl2_url, pl3_url. */
    private String k(String key) { return n == 1 ? key : "pl" + n + key.substring(2); }

    /** The first playlist's setting of the same kind (pl2_url: pl_url), any other setting as it is: for {@link Backup}. */
    static String first(String key) { return key != null && key.matches("pl[2-9]_.+") ? "pl" + key.substring(3) : key; }

    /** A failure whose message is safe to show (it never contains the link). */
    static final class Failure extends Exception {
        /** Temporary (offline, timeout, server error): worth keeping the link and trying again later. */
        final boolean temporary;
        /** Worth trying again in a minute: what doesn't get better by itself (an ended subscription, a wrong link) isn't. */
        final boolean soon;
        Failure(String msg, boolean temporary) { this(msg, temporary, temporary); }
        Failure(String msg, boolean temporary, boolean soon) {
            super(msg);
            this.temporary = temporary;
            this.soon = soon;
        }
    }

    boolean configured(Context c) { return !url(c).isEmpty(); }
    String url(Context c) { return U.prefs(c).getString(k(P_URL), ""); }
    String guideUrl(Context c) { return U.prefs(c).getString(k(P_GUIDE), ""); }
    int count(Context c) { return U.prefs(c).getInt(k(P_COUNT), 0); }
    /** The same, of its saved copy: 0 while there's none. A list that can't be reached takes no room from the others. */
    int saved(Context c) { String u = url(c); return !u.isEmpty() && hasCopy(c, u) ? count(c) : 0; }
    /** Channels with a guide in the last guide that was read (0 when none). */
    int guideCount(Context c) { return U.prefs(c).getInt(k(P_GUIDE_N), 0); }
    /** When the channel list was last downloaded (ms), 0 if never. */
    long updatedAt(Context c) { return U.prefs(c).getLong(k(P_AT), 0); }
    /** When its guide was last downloaded (ms), 0 if never. */
    long guideAt(Context c) { return U.prefs(c).getLong(k(P_GUIDE_AT), 0); }
    /** Why the last reload of the list failed, or "" (the saved channels keep working meanwhile). */
    String lastError(Context c) { return U.prefs(c).getString(k(P_ERR), ""); }
    /** Why the last guide download failed or came up short, or "". */
    String lastGuideError(Context c) { return U.prefs(c).getString(k(P_GUIDE_ERR), ""); }
    /** Which playlist is set: a one-way fingerprint of its link, or "" when none. Changes when it's replaced. */
    String id(Context c) { String u = url(c); return u.isEmpty() ? "" : PlaylistParser.fingerprint(u); }

    private File chFile(Context c) { return new File(c.getCacheDir(), cc + "_channels.m3u"); }
    private File guideFile(Context c) { return new File(c.getCacheDir(), cc + "_guide.tsv"); }
    private File guideTmp(Context c) { return new File(c.getCacheDir(), cc + "_guide.tmp"); }
    private String chTmp() { return cc + "_channels-"; }
    private static final int STORE_FAILED = R.string.pl_store_failed;

    /** For Settings and the phone page: how many channels, never any part of the link. */
    String label(Context c) {
        if (!configured(c)) return "";
        int n = count(c);
        return n > 0 ? Tr.n(R.plurals.pl_channels, n) : "";
    }

    /** "155 channels · 20 with guide" (or just the channels), "" before the first load. */
    String summary(Context c) {
        String l = label(c);
        if (l.isEmpty()) return "";
        int g = guideCount(c);
        return g > 0 ? l + "  \u00b7  " + Tr.n(R.plurals.pl_with_guide, g) : l;
    }

    // ------------------------------------------------------------------ saving

    /**
     * Checks a new playlist link (download + parse) and saves it with its channels when it works. Throws with a
     * showable reason otherwise; a {@link Failure#temporary} one means the link may still be fine (background thread).
     * A different link drops the guide link that went with the old one.
     */
    int save(Context c, String url) throws Failure {
        PlaylistParser.Result r = download(c, url, listGen, listGen.get());
        synchronized (CH_LOCK) {
            boolean other = !url.equals(url(c));
            SharedPreferences.Editor ed = rememberCountry(c).putString(k(P_URL), url).putString(GuideActivity.P_CC, CC)
                    .remove(GuideActivity.P_CAT + "_" + CC).remove(GuideActivity.P_LANG + "_" + CC)
                    .putLong(k(P_GUIDE_AT), 0).putString(k(P_GUIDE_FP), "").remove(k(P_GUIDE_N)).remove(k(P_ERR)).remove(k(P_GUIDE_ERR)).remove(k(P_GUIDE_TRY));
            if (other) ed.remove(k(P_GUIDE)).putInt(k(P_COUNT), 0).putLong(k(P_AT), 0).putString(k(P_FP), "");
            ed.commit();
            listGen.incrementAndGet();
            guideGen.incrementAndGet();
            guideFile(c).delete();
            chFailAt = 0;
            guideFailAt = 0;
            if (other) {
                memo = null;
                memoTag = null;
                chFile(c).delete();
            }
        }
        // written outside the lock; writeChannels checks again that this link is still the one set
        if (!writeChannels(c, url, r) && url.equals(url(c))) throw new Failure(Tr.t(STORE_FAILED), true);
        return r.channels.size();
    }

    /**
     * Keeps a link that couldn't be checked right now (offline); its channels load the next time the guide opens.
     * The same link again keeps what's saved.
     */
    void saveUnchecked(Context c, String url) {
        synchronized (CH_LOCK) {
            chFailAt = 0;
            if (url.equals(url(c))) return;
            rememberCountry(c).putString(k(P_URL), url).putString(GuideActivity.P_CC, CC)
                    .remove(GuideActivity.P_CAT + "_" + CC).remove(GuideActivity.P_LANG + "_" + CC)
                    .putInt(k(P_COUNT), 0).putLong(k(P_AT), 0).putString(k(P_FP), "").remove(k(P_GUIDE))
                    .putLong(k(P_GUIDE_AT), 0).putString(k(P_GUIDE_FP), "").remove(k(P_GUIDE_N)).remove(k(P_ERR)).remove(k(P_GUIDE_ERR)).remove(k(P_GUIDE_TRY))
                    .commit();
            listGen.incrementAndGet();
            guideGen.incrementAndGet();
            guideFailAt = 0;
            memo = null;
            memoTag = null;
            chFile(c).delete();
            guideFile(c).delete();
        }
    }

    private static SharedPreferences.Editor rememberCountry(Context c) {
        SharedPreferences p = U.prefs(c);
        SharedPreferences.Editor ed = p.edit();
        String was = p.getString(GuideActivity.P_CC, null);
        if (was != null && !CC.equals(was)) ed.putString(P_PREV_CC, was);
        return ed;
    }

    /** Sets the guide link, or with "" goes back to the guide named inside the playlist. */
    void setGuideUrl(Context c, String url) {
        synchronized (CH_LOCK) {
            U.prefs(c).edit().putString(k(P_GUIDE), url == null ? "" : url).putLong(k(P_GUIDE_AT), 0).putString(k(P_GUIDE_FP), "")
                    .remove(k(P_GUIDE_N)).remove(k(P_GUIDE_ERR)).remove(k(P_GUIDE_TRY)).commit();
            guideGen.incrementAndGet();
            guideFailAt = 0;
            guideFile(c).delete();
        }
    }

    /**
     * Forgets the playlist: both links, the cached channels and guide, its favourites, the guide's place in it and
     * any download still running for it. Nothing of another playlist's changes; when it was the last one, the guide goes
     * back to the country from before.
     */
    void clear(Context c) {
        synchronized (CH_LOCK) {
            listGen.incrementAndGet();
            guideGen.incrementAndGet();
            SharedPreferences p = U.prefs(c);
            SharedPreferences.Editor ed = p.edit().remove(k(P_URL)).remove(k(P_GUIDE)).remove(k(P_COUNT)).remove(k(P_AT)).remove(k(P_FP))
                    .remove(k(P_GUIDE_AT)).remove(k(P_GUIDE_FP)).remove(k(P_GUIDE_N)).remove(k(P_ERR)).remove(k(P_GUIDE_ERR)).remove(k(P_GUIDE_TRY));
            boolean only = true; // no other one is set
            for (Playlist o : ALL) if (o != this && o.configured(c)) only = false;
            if (only) {
                ed.remove(GuideActivity.P_CAT + "_" + CC).remove(GuideActivity.P_LANG + "_" + CC);
                if (CC.equals(p.getString(GuideActivity.P_CC, null))) {
                    String prev = p.getString(P_PREV_CC, null);
                    if (prev != null) ed.putString(GuideActivity.P_CC, prev);
                    else ed.remove(GuideActivity.P_CC);
                }
                ed.remove(P_PREV_CC);
            }
            String last = p.getString(GuideActivity.P_LAST, "");
            if (last.startsWith(cc + ":")) ed.remove(GuideActivity.P_LAST);
            Set<String> favs = p.getStringSet(GuideActivity.P_FAV, Collections.<String>emptySet());
            Set<String> keep = new HashSet<>();
            for (String f : favs) if (!f.startsWith(cc + ":")) keep.add(f);
            if (keep.size() != favs.size()) ed.putStringSet(GuideActivity.P_FAV, keep);
            if (SRC.equals(p.getString(GuideActivity.P_SRC_F, null))) ed.remove(GuideActivity.P_SRC_F);
            ed.commit();
            Profiles.prunePlaylistFavs(c, cc);
            chFailAt = 0;
            guideFailAt = 0;
            memo = null;
            memoTag = null;
            chFile(c).delete();
            guideFile(c).delete();
            guideTmp(c).delete();
            File[] tmps = c.getCacheDir().listFiles();
            if (tmps != null) for (File f : tmps) if (f.getName().startsWith(chTmp())) f.delete();
        }
    }

    /**
     * The settings come from a backup now: downloads for the links from before stop, and one that just failed says nothing
     * about these. Without this a playlist could stay empty for half an hour ({@link #RETRY_MS}). It takes no lock: a restore
     * holds the profiles' one, and {@link #clear} takes that one while it holds {@link #CH_LOCK}.
     */
    static void restored() {
        for (Playlist p : ALL) {
            p.listGen.incrementAndGet();
            p.guideGen.incrementAndGet();
            p.chFailAt = 0;
            p.guideFailAt = 0;
            p.memo = null;
        }
    }

    /** The internet is back: what couldn't be had without it is tried now, not half an hour later. */
    static void again() {
        for (Playlist p : ALL) {
            p.chFailAt = 0;
            p.guideFailAt = 0;
        }
    }

    /** From when a download that just failed counts: without a network it says nothing about the playlist, so it needn't rest. */
    private static long failedNow(Context c) {
        try {
            if (((android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE)).getActiveNetwork() == null) return 0;
        } catch (Throwable ignored) {}
        return System.currentTimeMillis();
    }

    /**
     * "Reload now" in Settings: fetches the channels and the guide again, ignoring the daily schedule, and says
     * "412 channels · 380 with guide" (playlist thread). Throws when the list can't be downloaded (the saved
     * channels keep working); a guide that fails is named in the result.
     */
    String reload(Context c) throws Failure {
        String url = url(c);
        if (url.isEmpty()) throw new Failure(Tr.s(R.string.pl_none), false);
        PlaylistParser.Result r;
        synchronized (FETCH_LOCK) {
            int mine = listGen.get();
            try {
                r = download(c, url, listGen, mine);
            } catch (Failure f) {
                if (mine == listGen.get()) { // not one stopped by a new link or Remove
                    chFailAt = failedNow(c);
                    chSoon = f.soon;
                    note(c, url, k(P_ERR), f.getMessage());
                }
                throw f;
            }
            if (!writeChannels(c, url, r)) {
                if (!url.equals(url(c))) throw new Failure(Tr.s(R.string.pl_changed), false);
                note(c, url, k(P_ERR), Tr.t(STORE_FAILED));
                throw new Failure(Tr.t(STORE_FAILED), true);
            }
            chFailAt = 0;
        }
        String gUrl = guideLink(c, r);
        if (gUrl == null) return label(c) + "  \u00b7  " + Tr.s(R.string.pl_no_guide);
        guideFailAt = 0;
        String gErr = ensureGuide(c, r, gUrl, true, true);
        Map<String, List<PlaylistParser.Prog>> g = guide(c, r, false, false, true);
        int n = 0;
        for (PlaylistParser.Entry e : r.channels) if (g.containsKey(PlaylistParser.guideKey(e))) n++;
        String s = label(c) + "  \u00b7  " + Tr.n(R.plurals.pl_with_guide, n);
        return gErr == null ? s : s + "  \u00b7  " + Tr.s(R.string.pl_guide_problem, Tr.lowerFirst(gErr));
    }

    /** Records a problem for Settings, unless the playlist was replaced or removed meanwhile. */
    private void note(Context c, String url, String key, String msg) {
        synchronized (CH_LOCK) {
            if (!url.isEmpty() && url.equals(url(c))) U.prefs(c).edit().putString(key, msg == null ? "" : msg).apply();
        }
    }

    // ------------------------------------------------------------------ channels

    /**
     * The playlist's channels from the disk cache, downloaded again when a day old or when the link changed.
     * Falls back to the last good copy when the download fails (Settings shows why); throws only when there is
     * nothing to show. With {@code allowFetch} it may download, so call it on {@link #BG} or another worker.
     */
    PlaylistParser.Result channels(Context c, boolean allowFetch) throws Failure {
        String url = url(c);
        if (url.isEmpty()) throw new Failure(Tr.s(R.string.pl_none), false);
        Failure failed = null;
        if (allowFetch && stale(c, url)) {
            synchronized (FETCH_LOCK) {
                long now = System.currentTimeMillis();
                int mine = listGen.get();
                if (listDue(c) && url.equals(url(c))) {
                    try {
                        PlaylistParser.Result r = download(c, url, listGen, mine);
                        if (writeChannels(c, url, r)) { chFailAt = 0; return r; }
                        if (!url.equals(url(c))) throw new Failure(Tr.s(R.string.pl_changed), false);
                        chFailAt = now; // a full disk: don't download again right away, but show what came in
                        chSoon = false;
                        unsaved = new java.lang.ref.SoftReference<>(r);
                        unsavedFor = url;
                        return r;
                    } catch (Failure e) {
                        // a download stopped by a new link or Remove says nothing about the new one
                        if (mine == listGen.get()) {
                            chFailAt = failedNow(c);
                            chSoon = e.soon;
                            note(c, url, k(P_ERR), e.getMessage());
                        }
                        failed = e;
                    }
                }
            }
        }
        PlaylistParser.Result m = cached(c, url);
        if (m != null) return m;
        PlaylistParser.Result r = url.equals(unsavedFor) ? unsaved.get() : null;
        if (r != null) return r;
        String why = chFailAt == 0 || chSoon ? "" : lastError(c); // it rests: what it said
        throw failed != null ? failed : new Failure(why.isEmpty() ? Tr.s(R.string.pl_not_loaded_yet) : why, true, chSoon || chFailAt == 0);
    }

    /** What came in and couldn't be saved, on a TV that's full: still there when you open the guide again, unless the memory is needed. */
    private java.lang.ref.SoftReference<PlaylistParser.Result> unsaved;
    private volatile String unsavedFor;

    /** The saved copy of the current list without downloading anything, or null when there is none yet. */
    PlaylistParser.Result cached(Context c) {
        String url = url(c);
        if (url.isEmpty()) return null;
        try { return cached(c, url); } catch (Failure f) { return null; }
    }

    /**
     * Whether there's anything to fetch now, the list or its guide: told from what's noted, without reading the list. Home
     * asks every few minutes, and lists too big to keep in memory together ({@link #keep}) take a small TV a moment to read.
     */
    boolean due(Context c) {
        String url = url(c);
        if (url.isEmpty()) return false;
        if (listDue(c)) return true;
        if (!hasCopy(c, url) || guideRests(c) || guideFresh(c)) return false; // without a list there's nothing to have a guide for
        return !guideUrl(c).isEmpty() || !tag(PlaylistParser.fingerprint(url), updatedAt(c)).equals(noGuide);
    }

    /** The same for the list only: when it's just the guide's turn, the saved list needn't be read for it twice. */
    boolean listDue(Context c) {
        String url = url(c);
        return !url.isEmpty() && stale(c, url) && !rests(chFailAt, System.currentTimeMillis(), hasCopy(c, url) || !chSoon ? RETRY_MS : EMPTY_RETRY_MS);
    }

    /** Whether something of {@code at} is younger than {@code ms}. One from the future isn't: the clock was wrong then, or is now. Plain Java. */
    static boolean rests(long at, long now, long ms) { return at > 0 && now >= at && now - at < ms; }

    /** One of them couldn't be had, and is left alone for a while ({@link #again}). */
    static boolean resting() {
        for (Playlist p : ALL) if (p.chFailAt > 0 || p.guideFailAt > 0) return true;
        return false;
    }

    private boolean stale(Context c, String url) {
        return !hasCopy(c, url) || !rests(U.prefs(c).getLong(k(P_AT), 0), System.currentTimeMillis(), REFRESH_MS + 1);
    }

    private boolean hasCopy(Context c, String url) {
        return PlaylistParser.fingerprint(url).equals(U.prefs(c).getString(k(P_FP), "")) && chFile(c).exists();
    }

    /** Which saved copy {@link #memo} is: this playlist's, of this link, from then. */
    private static String tag(String fp, long at) { return fp + "@" + at; }

    /**
     * Remembers the channels just read, so Home and the guide needn't read the file each time. Together the playlists
     * keep no more than one may have: with more, the others' are read again when they're needed.
     */
    private void keep(PlaylistParser.Result r, String tag) {
        noGuide = r.tvgUrl == null ? tag : null;
        memo = r;
        memoTag = tag;
        int sum = 0;
        for (Playlist p : ALL) if (p.memo != null) sum += p.memo.channels.size();
        if (sum > PlaylistParser.MAX_CHANNELS) for (Playlist p : ALL) if (p != this) p.memo = null;
    }

    private PlaylistParser.Result cached(Context c, String url) throws Failure {
        String fp = PlaylistParser.fingerprint(url);
        String tag;
        synchronized (CH_LOCK) {
            if (!hasCopy(c, url)) return null;
            tag = tag(fp, U.prefs(c).getLong(k(P_AT), 0));
            PlaylistParser.Result m = memo;
            if (m != null && tag.equals(memoTag)) return m;
        }
        // read without the lock (a big list takes a moment); a file replaced meanwhile is still read whole
        PlaylistParser.Result m;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(chFile(c)), StandardCharsets.UTF_8), 65536)) {
            m = PlaylistParser.parseM3u(br);
        } catch (IOException e) {
            if (!url.equals(url(c))) return null; // removed or replaced meanwhile
            throw new Failure(Tr.s(R.string.pl_saved_unreadable), true);
        } catch (OutOfMemoryError e) {
            throw new Failure(Tr.s(R.string.pl_too_big), false);
        }
        m.srcFp = fp;
        synchronized (CH_LOCK) {
            if (!hasCopy(c, url)) return null;
            String now = tag(fp, U.prefs(c).getLong(k(P_AT), 0));
            if (!now.equals(tag)) { // a newer copy was written meanwhile
                PlaylistParser.Result n = memo;
                return n != null && now.equals(memoTag) ? n : m;
            }
            keep(m, tag);
            return m;
        }
    }

    /**
     * Refreshes day-old lists and a guide on the playlist thread, without waiting (Home). Queued once at a time. One
     * guide each time: three big ones in a row would keep a small TV busy for minutes while you browse.
     */
    static void refreshLater(Context c) {
        final Context app = c.getApplicationContext();
        if (!any(app) || !REFRESH_QUEUED.compareAndSet(false, true)) return;
        BG.execute(() -> {
            REFRESH_QUEUED.set(false);
            boolean guide = false;
            for (Playlist p : set(app)) {
                if (!p.due(app)) continue;
                try {
                    PlaylistParser.Result r = p.channels(app, true);
                    String g = p.guideLink(app, r);
                    if (guide || g == null || p.skipGuide(app, p.guideFp(app, g, r))) continue;
                    guide = true;
                    p.ensureGuide(app, r, g, false, false);
                } catch (Failure ignored) {
                    // shown in Settings; the next one may work
                }
            }
        });
    }

    /**
     * Stores a downloaded list as the compact cache, unless the link was changed or removed meanwhile (checked
     * again under the lock that Remove takes, so a late download can't bring anything back).
     */
    private boolean writeChannels(Context c, String url, PlaylistParser.Result r) {
        if (!url.equals(url(c))) return false;
        String fp = PlaylistParser.fingerprint(url);
        r.srcFp = fp;
        File tmp = null;
        try {
            tmp = File.createTempFile(chTmp(), ".tmp", c.getCacheDir());
            try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8), 65536)) {
                PlaylistParser.writeM3u(r, w);
            }
        } catch (IOException e) {
            if (tmp != null) tmp.delete();
            return false;
        }
        synchronized (CH_LOCK) {
            if (!url.equals(url(c)) || !tmp.renameTo(chFile(c))) { tmp.delete(); return false; }
            long at = System.currentTimeMillis();
            SharedPreferences.Editor ed = U.prefs(c).edit().putString(k(P_FP), fp).putLong(k(P_AT), at).putInt(k(P_COUNT), r.channels.size()).remove(k(P_ERR));
            String g = guideLink(c, r);
            if (g == null) ed.remove(k(P_GUIDE_N)).remove(k(P_GUIDE_ERR)); // the provider dropped its guide
            else if (!guideFp(c, g, r).equals(U.prefs(c).getString(k(P_GUIDE_FP), ""))) ed.putLong(k(P_GUIDE_AT), 0); // or names another one
            ed.commit();
            keep(r, tag(fp, at));
            return true;
        }
    }

    private static PlaylistParser.Result download(Context c, String url, AtomicInteger gen, int mine) throws Failure {
        HttpURLConnection con = null;
        try {
            con = open(url, 30000);
            PlaylistParser.Result r;
            // closed, not only disconnected: a gzipped list holds an Inflater that only close() lets go of
            try (InputStream in = PlaylistParser.maybeGunzip(new PlaylistParser.Capped(guard(con.getInputStream(), gen, mine), MAX_LIST))) {
                r = PlaylistParser.parseM3u(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 65536));
            }
            if (r.notPlaylist) throw new Failure(Tr.s(R.string.pl_not_m3u), false);
            if (r.hlsStream) throw new Failure(Tr.s(R.string.pl_single_stream), false);
            if (r.channels.isEmpty()) throw new Failure(r.skippedVod > 0 ? Tr.s(R.string.pl_only_vod) : Tr.s(R.string.pl_no_channels), false);
            r.srcFp = PlaylistParser.fingerprint(url);
            return r;
        } catch (Failure f) {
            throw f;
        } catch (IOException e) {
            throw failure(c, e);
        } catch (OutOfMemoryError e) {
            throw new Failure(Tr.s(R.string.pl_too_big), false);
        } catch (Exception e) {
            throw new Failure(Tr.s(R.string.pl_unreadable), true);
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /**
     * A showable reason for a failed download. Only what may pass on its own (offline, timeouts, a dropped
     * connection) is temporary; a typo in the address or a certificate problem won't fix itself.
     */
    private static Failure failure(Context c, IOException e) {
        String m = e.getMessage();
        if ("too large".equals(m)) return new Failure(Tr.s(R.string.pl_too_large), false);
        if ("aborted".equals(m)) return new Failure(Tr.s(R.string.pl_changed), false);
        if (e instanceof MalformedURLException) return new Failure(Tr.s(R.string.pl_bad_address), false);
        if (e instanceof UnknownHostException) {
            return online(c) ? new Failure(Tr.s(R.string.pl_no_server), false, true) // or the internet behind the Wi-Fi isn't there yet
                    : new Failure(Tr.s(R.string.pl_offline), true);
        }
        if (e instanceof javax.net.ssl.SSLException && !dropped(e)) {
            return new Failure(Tr.s(R.string.pl_secure_failed), false, true); // or the TV's clock isn't right yet
        }
        return new Failure(Tr.s(R.string.pl_unreachable), true);
    }

    /**
     * Whether a TLS error is really a dropped connection (Wi-Fi gone, the server hung up), which may pass, unlike a
     * certificate problem or a server that doesn't speak https at all. Android reports a reset mid-download as a
     * plain SSLException ("Read error ... Connection reset by peer").
     */
    static boolean dropped(Throwable e) {
        boolean plain = e.getClass() == javax.net.ssl.SSLException.class;
        Throwable t = e;
        for (int i = 0; t != null && i < 8; t = t.getCause(), i++) {
            String m = t.getMessage() == null ? "" : t.getMessage().toLowerCase(Locale.ROOT);
            if (t instanceof java.security.cert.CertificateException || m.contains("wrong_version_number")
                    || m.contains("plaintext") || m.contains("unrecognized ssl message")) return false;
            if (t instanceof java.net.SocketException || t instanceof java.io.EOFException
                    || t instanceof java.io.InterruptedIOException) return true;
            if (m.contains("reset by peer") || m.contains("closed by peer") || m.contains("broken pipe")
                    || m.contains("connection closed")) return true;
        }
        return plain;
    }

    /** Whether the TV has a working internet connection (so a name that doesn't resolve is a typo, not a hiccup). */
    private static boolean online(Context c) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            android.net.Network n = cm.getActiveNetwork();
            android.net.NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            return nc != null && nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception e) {
            return true;
        }
    }

    /** Stops a download at its next read once the playlist or guide link it was for has changed. */
    private static InputStream guard(InputStream in, final AtomicInteger gen, final int mine) {
        return new FilterInputStream(in) {
            @Override public int read() throws IOException {
                if (gen.get() != mine) throw new IOException("aborted");
                return super.read();
            }
            @Override public int read(byte[] b, int off, int len) throws IOException {
                if (gen.get() != mine) throw new IOException("aborted");
                return super.read(b, off, len);
            }
        };
    }

    /** Opens a link, following redirects between http and https too (HttpURLConnection won't by itself). */
    private static HttpURLConnection open(String url, int readMs) throws IOException, Failure {
        String u = url;
        for (int hop = 0; hop < 6; hop++) {
            URL target;
            try {
                target = new URL(u);
            } catch (MalformedURLException e) {
                throw new Failure(hop == 0 ? Tr.s(R.string.pl_bad_address) : Tr.s(R.string.pl_bad_redirect), false);
            }
            String proto = target.getProtocol();
            if (!"http".equals(proto) && !"https".equals(proto)) throw new Failure(Tr.s(R.string.pl_not_web), false);
            HttpURLConnection con;
            int code;
            try {
                con = (HttpURLConnection) target.openConnection();
            } catch (IllegalArgumentException e) {
                throw new Failure(Tr.s(R.string.pl_bad_address), false);
            }
            try {
                con.setInstanceFollowRedirects(false);
                con.setConnectTimeout(12000);
                con.setReadTimeout(readMs);
                con.setRequestProperty("User-Agent", UA);
                code = con.getResponseCode();
            } catch (IOException | RuntimeException e) {
                con.disconnect();
                if (e instanceof IOException) throw (IOException) e;
                throw new Failure(Tr.s(R.string.pl_bad_address), false);
            }
            if (code >= 300 && code < 400 && code != 304) {
                String loc = con.getHeaderField("Location");
                con.disconnect();
                if (loc == null) throw new Failure(Tr.s(R.string.pl_empty_redirect), false);
                try {
                    u = new URL(target, loc).toString();
                } catch (MalformedURLException e) {
                    throw new Failure(Tr.s(R.string.pl_bad_redirect), false);
                }
                continue;
            }
            if (code != 200) {
                con.disconnect();
                boolean again = code >= 500 || code == 408 || code == 429;
                throw new Failure(code == 401 || code == 403 ? Tr.s(R.string.pl_http_login, code)
                        : code == 404 ? Tr.s(R.string.pl_http_not_found, code) : Tr.s(R.string.pl_http, code), again);
            }
            return con;
        }
        throw new Failure(Tr.s(R.string.pl_too_many_redirects), false);
    }

    // ------------------------------------------------------------------ guide

    /**
     * Programmes for the playlist's channels, keyed by {@link PlaylistParser#guideKey}: from the guide link set in
     * phone setup, else the one named inside the playlist. Downloaded when a day old; streamed, so a guide of tens
     * of MB (gzipped or not) only keeps the matching channels for now..+30 h. {@code nowOnly} keeps what's on and
     * what's next. With {@code wait} false, a download already running elsewhere isn't waited for.
     */
    Map<String, List<PlaylistParser.Prog>> guide(Context c, PlaylistParser.Result r, boolean allowFetch, boolean wait, boolean nowOnly) {
        if (!current(c, r)) return Collections.emptyMap();
        String gUrl = guideLink(c, r);
        if (gUrl == null) return Collections.emptyMap();
        if (allowFetch) ensureGuide(c, r, gUrl, wait, false);
        String fp = guideFp(c, gUrl, r);
        File f = guideFile(c);
        if (!fp.equals(U.prefs(c).getString(k(P_GUIDE_FP), "")) || !f.exists()) return Collections.emptyMap();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8), 65536)) {
            return PlaylistParser.readGuide(br, System.currentTimeMillis() / 1000, nowOnly);
        } catch (IOException | OutOfMemoryError e) {
            return Collections.emptyMap();
        }
    }

    /** Whether a list still belongs to the playlist that is set (not one removed or replaced meanwhile). */
    private boolean current(Context c, PlaylistParser.Result r) {
        String u = url(c);
        return r != null && !u.isEmpty() && PlaylistParser.fingerprint(u).equals(r.srcFp);
    }

    /** Which guide of which list a saved one is; one from before a channel's shift counted (1.10.1) isn't it. */
    private String guideFp(Context c, String gUrl, PlaylistParser.Result r) {
        return PlaylistParser.fingerprint(gUrl + "\n" + url(c) + PlaylistParser.shifts(r));
    }

    /** The guide link set in phone setup, else the one named inside the playlist, else null. */
    private String guideLink(Context c, PlaylistParser.Result r) {
        String g = guideUrl(c);
        if (g.isEmpty() && r != null && r.tvgUrl != null) g = r.tvgUrl;
        return g.isEmpty() || r == null ? null : g;
    }

    /**
     * Downloads the guide when it is missing or a day old ({@code force}: always). Returns a showable reason when
     * that failed, else null. Work queued for a playlist that was removed or replaced meanwhile does nothing.
     */
    private String ensureGuide(Context c, PlaylistParser.Result r, String gUrl, boolean wait, boolean force) {
        int gen = guideGen.get();
        if (!current(c, r)) return null;
        String fp = guideFp(c, gUrl, r);
        if (!force && skipGuide(c, fp)) return null;
        if (!(wait ? lock() : GUIDE_LOCK.tryLock())) return null;
        try {
            if (gen != guideGen.get() || !current(c, r)) return null;
            if (!force && skipGuide(c, fp)) return null;
            U.prefs(c).edit().putLong(k(P_GUIDE_TRY), trying(U.prefs(c).getLong(k(P_GUIDE_TRY), 0), System.currentTimeMillis())).commit();
            String why;
            try {
                why = downloadGuide(c, gUrl, fp, r, gen);
                if (why == null) guideFailAt = 0;
                return why;
            } catch (Failure f) {
                why = f.getMessage();
            } catch (OutOfMemoryError e) {
                why = Tr.s(R.string.pl_guide_too_big);
            } catch (IOException e) {
                why = failure(c, e).getMessage();
            } catch (Exception e) {
                why = Tr.s(R.string.pl_guide_unreadable); // nothing logged: the message could name the link
            }
            if (gen == guideGen.get()) { // not one stopped by a new link or Remove
                guideFailAt = failedNow(c);
                if (current(c, r)) note(c, url(c), k(P_GUIDE_ERR), why);
            }
            return why;
        } finally {
            U.prefs(c).edit().remove(k(P_GUIDE_TRY)).apply();
            GUIDE_LOCK.unlock();
        }
    }

    private boolean skipGuide(Context c, String fp) {
        return guideRests(c) || fp.equals(U.prefs(c).getString(k(P_GUIDE_FP), "")) && guideFresh(c);
    }

    /** Its guide isn't tried now: it just failed. */
    private boolean guideRests(Context c) {
        long now = System.currentTimeMillis();
        if (rests(guideFailAt, now, RETRY_MS)) return true;
        // the app didn't survive the last two attempts (out of memory, say): don't crash-loop on it
        long tried = U.prefs(c).getLong(k(P_GUIDE_TRY), 0);
        return tried < STARTED && rests(tried, now, CUT_RETRY_MS);
    }

    /**
     * What's noted while a guide downloads, {@code before}: what an attempt that never ended left. Once is no crash: the TV was
     * unplugged, or Android closed Vesper behind a film. Below 0 it says so, and only the next one that doesn't end makes it rest.
     */
    static long trying(long before, long now) { return before == 0 ? -now : now; }

    private boolean guideFresh(Context c) {
        return guideFile(c).exists() && rests(guideAt(c), System.currentTimeMillis(), REFRESH_MS);
    }

    private static boolean lock() {
        try { GUIDE_LOCK.lockInterruptibly(); return true; } catch (InterruptedException e) { return false; }
    }

    private static final int GUIDE_CUT = R.string.pl_guide_cut, GUIDE_CUT_AGAIN = R.string.pl_guide_cut_again, GUIDE_BIG = R.string.pl_guide_big;

    /** Whether a saved note is this text: in the TV's language, or in English (as 1.6 and earlier saved it). */
    static boolean said(String note, int id) {
        return note != null && !note.isEmpty() && (note.equals(Tr.t(id)) || note.equals(Tr.en(id)));
    }

    /** Returns null when the whole guide was read, or why it came up short (what was read is still kept). */
    private String downloadGuide(Context c, String gUrl, String fp, PlaylistParser.Result r, int gen) throws Exception {
        PlaylistParser.Want want = PlaylistParser.want(r.channels);
        Map<String, List<PlaylistParser.Prog>> g;
        String[] cut = {null};
        HttpURLConnection con = open(gUrl, 60000);
        // caps on what is sent and on the unpacked XML: a plain (not gzipped) guide may be several hundred MB.
        // Both closed: the gzip layer holds an Inflater that only its own close() lets go of.
        try (InputStream raw = guard(con.getInputStream(), guideGen, gen);
             InputStream in = new PlaylistParser.Capped(PlaylistParser.maybeGunzip(new PlaylistParser.Capped(raw, MAX_GUIDE_RAW)), MAX_GUIDE_XML)) {
            XmlPullParser xp = Xml.newPullParser();
            try { xp.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false); } catch (Exception ignored) {}
            // tolerate stray HTML entities (&nbsp; ...) that some guides contain
            try { xp.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true); } catch (Exception ignored) {}
            xp.setInput(in, null);
            long now = System.currentTimeMillis() / 1000;
            g = PlaylistParser.parseXmltv(xp, want, now, now + GUIDE_AHEAD_S, cut);
        } finally {
            con.disconnect();
        }
        if (gen != guideGen.get()) return null; // link changed or playlist removed meanwhile
        int matched = 0;
        for (PlaylistParser.Entry e : r.channels) if (g.containsKey(PlaylistParser.guideKey(e))) matched++;
        File tmp = guideTmp(c);
        try {
            try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8), 65536)) {
                PlaylistParser.writeGuide(g, w);
            }
            synchronized (CH_LOCK) {
                if (gen != guideGen.get() || !current(c, r) || !fp.equals(guideFp(c, gUrl, r))) return null;
                if (!tmp.renameTo(guideFile(c))) throw new IOException("rename");
                // a guide that broke off is kept and tried again in a few hours, once; one over the size cap
                // or that broke off twice in a row waits the usual day (or Reload now)
                SharedPreferences p = U.prefs(c);
                String before = fp.equals(p.getString(k(P_GUIDE_FP), "")) ? p.getString(k(P_GUIDE_ERR), "") : "";
                String why;
                boolean soon = false;
                if (cut[0] == null) why = null;
                else if ("big".equals(cut[0])) why = Tr.t(GUIDE_BIG);
                else if (said(before, GUIDE_CUT) || said(before, GUIDE_CUT_AGAIN)) why = Tr.t(GUIDE_CUT_AGAIN);
                else { why = Tr.t(GUIDE_CUT); soon = true; }
                long at = System.currentTimeMillis() - (soon ? REFRESH_MS - CUT_RETRY_MS : 0);
                SharedPreferences.Editor ed = U.prefs(c).edit().putString(k(P_GUIDE_FP), fp).putLong(k(P_GUIDE_AT), at).putInt(k(P_GUIDE_N), matched);
                if (why == null) ed.remove(k(P_GUIDE_ERR)); else ed.putString(k(P_GUIDE_ERR), why);
                ed.commit();
                return why;
            }
        } finally {
            tmp.delete();
        }
    }
}
