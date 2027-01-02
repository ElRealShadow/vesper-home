package com.vesper.home;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;

/** Small helpers shared by the whole launcher. Sizes are written in "design units" on a 1280x720 board. */
final class U {
    static float k = 1.5f;
    static int W = 1920, H = 1080;

    static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** Separate pools, so a slow debugging command or a blur never holds up the network or the posters. */
    static final ExecutorService IO = Lanes.of(4);
    /** What's on the TV itself, like its apps and saved lists: internet that doesn't answer never holds those up. */
    static final ExecutorService HERE = Lanes.of(2);
    static final ExecutorService IMG = Lanes.of(3);
    static final ExecutorService ADB = Lanes.of(1);
    static final ExecutorService BLUR = Lanes.of(1);
    /** A backdrop that just came in: its colour and brightness, off the main thread and never behind a download. */
    static final ExecutorService ART = Lanes.of(1);

    /** {@code job} on {@code lane}; {@code lost} on the main thread when it went wrong halfway: whoever waits for it can ask again. */
    static void go(ExecutorService lane, Runnable job, Runnable lost) { lane.execute(Lanes.safe(job, () -> MAIN.post(lost))); }

    static final Typeface THIN = Typeface.create("sans-serif-thin", Typeface.NORMAL);
    static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    static final Typeface REG = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface MED = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    static final Typeface COND = Typeface.create("sans-serif-condensed", Typeface.BOLD);

    // Preference keys
    static final String P_AMBIENT_MIN = "ambient_min";
    static final String P_HERO_SECS = "hero_secs";
    static final String P_HERO_FILL = "hero_fill";
    static final String P_NAME = "name";
    /** No longer a setting: read for those who never put the rows in order since (and in older backups). */
    static final String P_APPS_FIRST = "apps_first";
    /** Classic: how many rows stand above the apps (Order of the rows). */
    static final String P_APPS_PLACE = "apps_place";
    static final String P_CINEMA_DOCK = "cinema_dock";
    /** Over the Cinema Dock, Down shows one shelf at a time (1.8.0); off: every shelf together, as in 1.7.2 (1.8.2). TV-wide. */
    static final String P_ONE_SHELF = "one_shelf";
    /** With one shelf at a time: the Watchlist, For you and each add-on list get a shelf of their own (1.9.2). Off until chosen, TV-wide. */
    static final String P_LIST_SHELVES = "list_shelves";
    /** See all before a row's first title instead of after its last (1.9.3, GitHub #10). Off until chosen, TV-wide. */
    static final String P_SEE_ALL_FIRST = "see_all_first";
    /** Only whole cards in the rows (1.10, GitHub #29): no part of the next one in the margins. Off unless chosen. */
    static final String P_WHOLE_CARDS = "whole_cards";
    /** Minimalist Mode: no row headings, and the Spotlight shows only the logo, an info button and its dots. */
    static final String P_MINIMAL = "minimal_mode";
    /** In Minimalist Mode: the info button and dots at the top left instead of under the logo. */
    static final String P_MINIMAL_INFO_TOP = "minimal_info_top";
    /** Which row comes first on Home (1.9.3): a place in {@link ShelfStage#ORDERS}. TV-wide. */
    static final String P_SHELF_ORDER = "shelf_order";
    /** The streaming services' shelf on Home (1.9.2, GitHub #21); on until switched off. */
    static final String P_SERVICES = "services_shelf";
    /** The shape of the apps in the Cinema Dock (1.9.2), see {@link Dock}; the TV's, like the dock itself. */
    static final String P_DOCK_SHAPE = "dock_shape";
    /**
     * The song that's playing, in a pill at the top of Home and over Ambient's clock (1.9.0): NowPlaying.OFF (until
     * chosen), WORDS, COVER or COVER_ONLY. A number, TV-wide.
     */
    static final String P_SONG_TOP = "song_top";
    static final String P_BRIGHT_SVC = "bright_svc";
    static final String P_AMBIENT_ART = "ambient_art";
    static final String P_AMBIENT_CLOCK = "ambient_clock";
    /** While music plays, Ambient shows the album cover instead of the pictures (1.9.4), see {@link AmbientCover}; off until chosen. */
    static final String P_AMBIENT_COVER = "ambient_cover";
    /** Ambient goes to rest (1.10.1), see {@link Rest}: never, after an hour, at night. TV-wide. */
    static final String P_AMBIENT_REST = "ambient_rest";
    static final String P_QUIET_NETFLIX = "quiet_netflix";
    /**
     * "Fix for holding Volume" (1.9.2, GitHub #5 and #19), off until chosen: Vesper's Home button service leaves every
     * button to the TV. This TV's only, as it's about how this TV treats its Volume button.
     */
    static final String P_NO_KEYS = "home_no_keys";
    /** Home shows its HDMI button (on a TV with HDMI inputs); TV-wide, 1.7.0. */
    /** Sporthub's name turns into the score while the chosen team plays; off until chosen. */
    static final String P_SPORTS_SCORES = "sports_live_scores";
    static final String P_HDMI_BUTTON = "hdmi_button";
    /** The input last picked in the HDMI button's menu, for a held OK (1.9.1): this TV's, not a setting. */
    static final String P_HDMI_LAST = "hdmi_last_input";
    /** When Night dim ends (1.9.1): the next sunrise after it was switched on; 0 or none for off. This TV's only. */
    static final String P_NIGHT_DIM = "night_dim_until";
    /** 1.7.0 (asked for on Reddit): what Live TV opens. Empty: Vesper's TV guide; else the package of the app chosen
     *  (one with its own guide). TV-wide, like Live TV on Home: the TV's apps, not a profile's. */
    static final String P_LIVE_OPENS = "live_opens";
    /** 1.7.0: apps that may not fill in Continue watching (and Home's picks) under "Fill in from other apps", one
     *  package per line. Empty: every app may, as before. TV-wide, like the switch itself. */
    static final String P_FILL_OFF = "fill_off";
    /** Recently opened (1.9.2), on until switched off. TV-wide, like the switches next to it. */
    static final String P_OPENED = "recently_opened";
    /** The apps that ever put a title in this TV's Continue watching, one package per line: see {@link Opened#shows}. */
    static final String P_CW_SHARED = "cw_shared_v1";
    static final String P_NUVIO_PKG = "nuvio_pkg";
    static final String P_PLAYER_PKG = "player_pkg";
    static final String P_TMDB_LANG = "tmdb_lang";
    static final String P_TMDB_REGION = "tmdb_region";
    /** A second country whose titles join the content region's (1.9.0, GitHub #17); "" = off. */
    static final String P_TMDB_REGION2 = "tmdb_region2";
    static final String P_CW_HIDDEN = "cw_hidden_v1";
    static final String P_FY_ON = "fy_on";
    static final String P_FY_CACHE = "fy_cache_v1";
    static final String P_FY_HIDDEN = "fy_hidden_v1";
    /** Which suggestions were on screen, and on how many days (1.10.1, ForYou.Passed). */
    static final String P_FY_SHOWN = "fy_shown_v1";
    /** The Watchlist shelf shows For you instead of saved titles (flipped by the switch tile). */
    static final String P_WL_FY = "wl_fy";
    /** Today's games from VesperTV on the Watchlist shelf (1.9.3, {@link Games}); off until switched on, for each profile. */
    static final String P_GAMES = "games_today";
    static final String P_SPOT_TYPE = "spot_type";
    /** Where the spotlight's titles come from (1.8.0, per profile): see {@link SpotSource}. */
    static final String P_SPOT_SOURCE = "spot_source";
    static final String P_SPOT_MIN_RATING = "spot_min_rating";
    static final String P_SPOT_REFRESH = "spot_refresh_min";
    static final String P_SPOT_MIX_FY = "spot_mix_fy";
    /** Reduced motion (1.6.0, per profile): no gliding ring, card zoom, sliding shelves, smooth row scrolling or drifting backdrop. */
    static final String P_REDUCED_MOTION = "reduced_motion";
    static final String P_CLOCK_24H = "clock_24h";
    /** The date in the pill at the top left (1.9.1), off until chosen. */
    static final String P_CLOCK_DATE = "clock_date";
    /** The welcome when the TV starts (1.6.0, IntroSky). Shared by every profile: it shows before one is picked. */
    static final String P_INTRO = "intro_on";
    static final String P_TEMP_F = "temp_f";
    static final String P_WX_REV = "wx_rev";
    static final String P_DOCK_ORDER = "dock_order";
    /** Your own order in All apps (1.8.0, {@link Apps#order}): packages, for the groups you changed. Shared by every profile, like the groups. */
    static final String P_APPS_ORDER = "apps_order";
    /** Live TV has a tile on Home (the dock, or the services row in Classic layout). Shared by every profile. */
    static final String P_LIVE_HOME = "live_home";
    static final String P_ATMOSPHERE = "atmosphere";
    static final String P_POSTER_LABELS = "poster_labels";
    static final String P_ICON_REV = "icon_rev";
    static final String P_AUTO_UPD_CHECK = "auto_upd_check";
    static final String P_PROFILES = "profiles_v1";
    static final String P_PROFILE_ACTIVE = "profile_active";
    static final String P_PROFILE_REV = "profile_rev";
    static final String P_PROFILE_WAKE = "profile_wake";
    static final String P_CW_OWNERS = "cw_owners_v1";
    static final String P_CW_SEEN = "cw_seen_v1";

    static final String NUVIO_ARC = "com.nuvio.tv.test";
    static final String NUVIO_STD = "com.nuvio.tv";
    static final String NUVIO_KE = "com.nuvio.tv.ke";
    static final String NUVIO_ENHANCED = "com.nuvio.enhanced";
    /** The same Nuvio TV code published under another package name; it shares home rows too. */
    static final String NUVIO_APP = "com.nuvio.app";
    static final String STREMIO = "com.stremio.one";
    static final String STREMIO_ALT = "com.stremio.android";
    /** VesperTV, a separate app by another maker that happens to share the name (GitHub #9). */
    static final String VESPERTV = "com.nox.nox_iptv";
    static final String JELLYFIN = "org.jellyfin.androidtv";
    /** Nuvio RS (NuvioTV Reshaped), and the name it had before; the official Nuvio's test builds have that one too. */
    static final String NUVIO_RS = "com.nuvioreshaped.tv", NUVIO_DEBUG = "com.nuviodebug.com";
    static final String NUVIO = NUVIO_ARC;
    private static final String[] KNOWN_NUVIO = {NUVIO_ARC, NUVIO_STD, NUVIO_KE, NUVIO_ENHANCED, NUVIO_APP, NUVIO_RS, NUVIO_DEBUG};
    private static final String[] KNOWN_STREMIO = {STREMIO, STREMIO_ALT};

    private static volatile List<String> resolvedNuvio; // the Nuvio apps on this TV, in the usual order
    private static volatile String always; // Android's own default among them: "" when it asks, null when that's to be asked again
    private static volatile String resolvedPlayer;
    private static volatile Set<String> discoveredNuvio = Collections.emptySet();
    private static volatile boolean nuvioKnown; // that set is this TV's, as it is since the last change of apps (1.9.4)
    private static volatile Set<String> discoveredStremio = Collections.emptySet();

    private U() {}

    static boolean isXgimi() {
        return Build.MANUFACTURER != null && Build.MANUFACTURER.toLowerCase(Locale.ROOT).contains("xgimi");
    }

    private static Boolean lowRam;
    private static long totalMem;
    static final long LOW_RAM_BYTES = 1600L << 20;
    /** Under this (as Android reports it), a TV that isn't low-RAM has about 2 GB: see {@link #midRam}. */
    static final long MID_RAM_BYTES = 2300L << 20;

    /**
     * A TV with under 2 GB of memory (Fire TV Sticks with 1 or 1.5 GB, Chromecast with Google TV HD) or one Android
     * calls low-RAM. Home keeps less in memory there: a smaller picture cache, and its pictures go while a film plays.
     * Android leaves memory the system keeps for itself out of totalMem, so a 2 GB TV reports a little under 2 GB
     * and a 1.5 GB one a little under 1.5: hence the cut at 1.6 GB, which keeps 2 GB TVs out.
     */
    static boolean lowRam(Context c) {
        if (lowRam == null) {
            boolean low = true;
            try {
                android.app.ActivityManager am = (android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
                android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                totalMem = mi.totalMem;
                low = am.isLowRamDevice() || mi.totalMem < LOW_RAM_BYTES;
            } catch (Throwable ignored) {}
            lowRam = low;
        }
        return lowRam;
    }

    /**
     * A TV with about 2 GB of memory that isn't low-RAM (a Fire TV Stick 4K Max, say): a middle-sized picture cache
     * there (see Img.Budget), where a 3 GB Shield keeps the full one.
     */
    static boolean midRam(Context c) {
        return !lowRam(c) && totalMem > 0 && totalMem < MID_RAM_BYTES;
    }

    static boolean isShield() {
        return Build.MANUFACTURER != null && Build.MANUFACTURER.toLowerCase(Locale.ROOT).contains("nvidia");
    }

    static String deviceLabel() {
        if (isXgimi()) return "XGIMI";
        if (isShield()) return "NVIDIA Shield";
        return "Android TV";
    }

    /** Pure helpers kept in a nested class so host-JVM regression checks don't trigger U's Android static fields. */
    static final class Forks {
        static boolean matches(String pkg) {
            return pkg != null && (pkg.startsWith("com.nuvio.") || pkg.equals(NUVIO_RS) || pkg.equals(NUVIO_DEBUG));
        }
        static boolean isStremio(String pkg) {
            return pkg != null && (pkg.equals("com.stremio.one") || pkg.equals("com.stremio.android") || pkg.startsWith("com.stremio."));
        }
        /** True when a stremio:// intent handler is actually Stremio (Nuvio also handles stremio:// for addon installs). */
        static boolean acceptStremioHandler(String pkg, Set<String> nuvioPkgs) {
            if (pkg == null || pkg.isEmpty() || ("com.vesper.home".equals(pkg) || "com.vesper.minimalist".equals(pkg))) return false;
            return !matches(pkg) && (nuvioPkgs == null || !nuvioPkgs.contains(pkg));
        }
        /**
         * Whether an app counts as a player only because it answers a player's link: not one that came with the TV. On a
         * Fire TV, apps of Amazon's own answer it too (1.9.3). A player we know always counts.
         */
        static boolean answers(String pkg, boolean cameWithTv) {
            if (pkg == null || pkg.isEmpty() || ("com.vesper.home".equals(pkg) || "com.vesper.minimalist".equals(pkg))) return false;
            return !cameWithTv || matches(pkg) || isStremio(pkg);
        }
        static String fallbackLabel(String pkg) {
            if ("com.nuvio.tv.test".equals(pkg)) return "Nuvio Arc";
            if ("com.nuvio.tv.ke".equals(pkg)) return "Nuvio KE";
            if ("com.nuvio.enhanced".equals(pkg)) return "Nuvio Enhanced";
            if (NUVIO_RS.equals(pkg)) return "Nuvio RS";
            if (isStremio(pkg)) return "Stremio";
            if (VESPERTV.equals(pkg)) return "VesperTV";
            if (JELLYFIN.equals(pkg)) return "Jellyfin";
            if (scheme(pkg) != null) return "wuplay".equals(scheme(pkg)) ? "WuPlay" : "STRMR";
            return "Nuvio";
        }
        /**
         * A player that tells the TV what you're watching only once a switch of its own is on (1.10), so starting something
         * in it isn't enough: Nuviofy, since its 2.1.7, not on a Fire TV (read in its code, 29 Dec 2026).
         */
        static boolean ownSwitch(String pkg) { return "casa.nuviofy.tv".equals(pkg); }
        /** A player that isn't a Nuvio app and still goes by someone's Nuvio account, so your place is there too: Nuviofy (signed in to one on a pretend TV, 30 Dec 2026). */
        static boolean nuvioAccount(String pkg) { return "casa.nuviofy.tv".equals(pkg); }
        /** A player with links of its own (1.9.3, GitHub #23), which open a title's page by its IMDb id: how those start. Null for the others. */
        static String scheme(String pkg) {
            if (pkg == null) return null;
            return pkg.startsWith("app.wuplay.") ? "wuplay" : pkg.startsWith("com.strmr") ? "strmr" : null;
        }
    }

    /** Converts Celsius from Open-Meteo to the user's preferred unit. */
    static String formatTemp(Context c, int tempC) {
        return WeatherGlyph.formatTemp(tempC, prefs(c).getBoolean(P_TEMP_F, false));
    }

    static boolean cameWithTv(ApplicationInfo a) { return a != null && (a.flags & ApplicationInfo.FLAG_SYSTEM) != 0; }

    /** Every installed Nuvio app / fork (known packages, any com.nuvio.*, and any app you installed that takes nuvio:// links). */
    static List<String> installedNuvioPkgs(Context c) {
        PackageManager pm = c.getPackageManager();
        LinkedHashSet<String> found = new LinkedHashSet<>();
        for (String pkg : KNOWN_NUVIO) if (isInstalled(pm, pkg)) found.add(pkg);
        try {
            Intent probe = new Intent(Intent.ACTION_VIEW, Uri.parse("nuvio://tmdb/movie/1"));
            for (ResolveInfo ri : pm.queryIntentActivities(probe, 0)) {
                if (ri.activityInfo != null && Forks.answers(ri.activityInfo.packageName, cameWithTv(ri.activityInfo.applicationInfo))) found.add(ri.activityInfo.packageName);
            }
        } catch (Throwable ignored) {}
        try {
            for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                if (Forks.matches(ai.packageName) && ai.enabled) found.add(ai.packageName);
            }
        } catch (Throwable ignored) {}
        discoveredNuvio = new HashSet<>(found);
        nuvioKnown = true;
        return new ArrayList<>(found);
    }

    /** Human-readable name for a Nuvio package (reads its actual Android app label when installed). */
    static String nuvioLabel(Context c, String pkg) {
        if (TextUtils.isEmpty(pkg)) return "Nuvio";
        if (c != null) {
            try {
                PackageManager pm = c.getPackageManager();
                CharSequence lab = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
                if (lab != null && lab.length() > 0) {
                    String s = lab.toString().trim();
                    // Nuvio Arc sometimes labels itself "Nuvio TV" or "Nuvio"; distinguish Arc cleanly when standard Nuvio is also present
                    if (NUVIO_ARC.equals(pkg) && "Nuvio".equalsIgnoreCase(s)) return "Nuvio Arc";
                    return s;
                }
            } catch (Throwable ignored) {}
        }
        return Forks.fallbackLabel(pkg);
    }

    /** The app saved under {@code key}, installed or not; "" when there's none. */
    private static String savedName(Context c, String key) {
        String pkg = prefs(c).getString(key, "");
        return !TextUtils.isEmpty(pkg) && isValidPackageName(pkg) ? pkg : "";
    }

    /**
     * That app, when it's on this TV; "" otherwise (1.9.4: until then an app that was gone stayed the one to read and to open, and
     * Continue watching was empty). The setting itself stays: an app is gone for a moment while it updates.
     */
    private static String saved(Context c, String key) {
        String pkg = savedName(c, key);
        return !pkg.isEmpty() && isInstalled(c.getPackageManager(), pkg) ? pkg : "";
    }

    /** The Nuvio app in use: the one you chose while it's here, else {@link #autoNuvio}. */
    static String nuvioPkg(Context c) {
        String saved = saved(c, P_NUVIO_PKG);
        return !saved.isEmpty() ? saved : pick(autoNuvio(c), savedName(c, P_NUVIO_PKG));
    }

    /**
     * Auto's Nuvio app, for Open and for Continue watching: the one Android always opens their links with, if you chose one
     * there; else the one you used last; else the first of {@link #installedNuvioPkgs} (1.10.1: until then always that
     * one, so Nuvio Arc). "" when there's none on this TV.
     */
    private static String autoNuvio(Context c) {
        List<String> here = resolvedNuvio;
        if (here == null) resolvedNuvio = here = installedNuvioPkgs(c);
        if (here.size() < 2) return here.isEmpty() ? "" : here.get(0);
        String pkg = always;
        if (pkg == null) always = pkg = alwaysOpens(c, here);
        if (!pkg.isEmpty()) return pkg;
        SharedPreferences p = prefs(c);
        pkg = latest(here, app -> p.getLong("last_" + app, 0)); // as the recent apps have it
        if (pkg == null) { // none opened since Vesper is here: as the TV's list has it
            java.util.Map<String, Long> watched = Opened.last(c);
            pkg = latest(here, app -> watched.containsKey(app) ? watched.get(app) : 0);
        }
        return pkg != null ? pkg : here.get(0);
    }

    /** The one with the newest time; null when none has one. Pure. */
    static String latest(List<String> pkgs, java.util.function.ToLongFunction<String> at) {
        String best = null;
        for (String pkg : pkgs) if (at.applyAsLong(pkg) > (best == null ? 0 : at.applyAsLong(best))) best = pkg;
        return best;
    }

    /** You're back in Vesper: that default can be another one by now. */
    static void askAlways() { always = null; }

    /** Which of these Android opens a nuvio:// link with, without asking; "" when it asks. With only one that takes them nobody chose. */
    private static String alwaysOpens(Context c, List<String> nuvios) {
        try {
            Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("nuvio://tmdb/movie/1"));
            ResolveInfo ri = c.getPackageManager().resolveActivity(link, PackageManager.MATCH_DEFAULT_ONLY);
            String pkg = ri == null || ri.activityInfo == null ? null : ri.activityInfo.packageName;
            if (!nuvios.contains(pkg)) return ""; // Android's own question
            for (ResolveInfo other : c.getPackageManager().queryIntentActivities(link, PackageManager.MATCH_DEFAULT_ONLY)) {
                if (other.activityInfo != null && !pkg.equals(other.activityInfo.packageName)) return pkg;
            }
        } catch (Throwable ignored) {}
        return "";
    }

    /** What's here; with nothing here, the one you chose is still the one to install. */
    private static String pick(String auto, String named) { return !auto.isEmpty() ? auto : !named.isEmpty() ? named : NUVIO_ARC; }

    /** No Nuvio app of your choice is on this TV, so Vesper picks (1.9.4). */
    static boolean nuvioByItself(Context c) { return saved(c, P_NUVIO_PKG).isEmpty(); }

    /** Finds this TV's Nuvio apps once, so {@link #isNuvioPkg} knows those with a name of their own. Off the main thread. */
    static void knowNuvio(Context c) { if (!nuvioKnown) installedNuvioPkgs(c); }

    static void clearNuvioCache() { resolvedNuvio = null; resolvedPlayer = null; always = null; nuvioKnown = false; }

    /** Every installed Stremio app / fork (known packages and any app you installed that takes stremio:// links, excluding Nuvio). */
    static List<String> installedStremioPkgs(Context c) {
        // Nuvio registers stremio:// for addon installs; discover Nuvio first so no Nuvio build is misclassified as Stremio.
        knowNuvio(c);
        PackageManager pm = c.getPackageManager();
        LinkedHashSet<String> found = new LinkedHashSet<>();
        for (String pkg : KNOWN_STREMIO) if (isInstalled(pm, pkg)) found.add(pkg);
        try {
            Intent probe = new Intent(Intent.ACTION_VIEW, Uri.parse("stremio:///detail/movie/tt0133093"));
            for (ResolveInfo ri : pm.queryIntentActivities(probe, 0)) {
                if (ri.activityInfo != null && Forks.answers(ri.activityInfo.packageName, cameWithTv(ri.activityInfo.applicationInfo))
                        && Forks.acceptStremioHandler(ri.activityInfo.packageName, discoveredNuvio)) found.add(ri.activityInfo.packageName);
            }
        } catch (Throwable ignored) {}
        discoveredStremio = new HashSet<>(found);
        return new ArrayList<>(found);
    }

    /** All installed playback apps supported by "Open with…": Nuvio forks, Stremio, VesperTV, then WuPlay, STRMR and Jellyfin. */
    static List<String> installedPlayerPkgs(Context c) {
        LinkedHashSet<String> all = new LinkedHashSet<>();
        all.addAll(installedNuvioPkgs(c));
        all.addAll(installedStremioPkgs(c));
        if (vesperTvTakesTitles(c)) all.add(VESPERTV);
        for (String scheme : new String[] {"wuplay", "strmr"}) addOwnLinkPkgs(c, scheme, all);
        if (jellyfinSearch(c, "") != null) all.add(JELLYFIN);
        return new ArrayList<>(all);
    }

    /**
     * Jellyfin's own search with these words in it; null when it isn't on this TV, or takes no search. It has no link to a film's
     * page: that goes by the number the film has on someone's own server.
     */
    static Intent jellyfinSearch(Context c, String words) {
        try {
            Intent i = new Intent(Intent.ACTION_SEARCH).setPackage(JELLYFIN).putExtra(android.app.SearchManager.QUERY, words);
            for (ResolveInfo ri : c.getPackageManager().queryIntentActivities(i, 0)) {
                if (ri.activityInfo != null) return i.setClassName(JELLYFIN, ri.activityInfo.name);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    /** The app these links belong to, when the version on this TV says it takes them. */
    private static void addOwnLinkPkgs(Context c, String scheme, Set<String> all) {
        try {
            Intent probe = new Intent(Intent.ACTION_VIEW, Uri.parse(scheme + "://movie/tt0133093"));
            for (ResolveInfo ri : c.getPackageManager().queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)) {
                if (ri.activityInfo != null && scheme.equals(Forks.scheme(ri.activityInfo.packageName))) all.add(ri.activityInfo.packageName);
            }
        } catch (Throwable ignored) {}
    }

    /** Whether the VesperTV on this TV opens a title from a link. Older versions don't, and aren't offered as a player. */
    private static boolean vesperTvTakesTitles(Context c) {
        try {
            Intent probe = new Intent(Intent.ACTION_VIEW, Uri.parse("vespertv://title?type=movie&tmdb=1")).setPackage(VESPERTV);
            return !c.getPackageManager().queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY).isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean isStremioPkg(String pkg) {
        if (pkg == null || isNuvioPkg(pkg)) return false;
        return Forks.isStremio(pkg) || discoveredStremio.contains(pkg);
    }

    /** The app "Open in …" opens: the one you chose while it's here, else {@link #autoPlayer}. */
    static String playerPkg(Context c) {
        String chosen = chosenPlayer(c);
        return !chosen.isEmpty() ? chosen : pick(autoPlayer(c), "");
    }

    /** The player you chose, for as long as it's on this TV or there's no other; "" when Vesper picks. */
    static void choosePlayer(Context c, String pkg) {
        SharedPreferences.Editor ed = prefs(c).edit().putString(P_PLAYER_PKG, pkg);
        // Only update the Continue Watching source when the user explicitly picks Auto or a Nuvio fork.
        if (pkg.isEmpty() || isNuvioPkg(pkg)) ed.putString(P_NUVIO_PKG, pkg);
        ed.apply();
        clearNuvioCache();
    }

    static String chosenPlayer(Context c) {
        String saved = saved(c, P_PLAYER_PKG);
        if (VESPERTV.equals(saved) && !vesperTvTakesTitles(c)) saved = ""; // an old one, and it isn't offered either (1.10.2)
        if (saved.isEmpty()) saved = saved(c, P_NUVIO_PKG);
        if (!saved.isEmpty()) return saved;
        String named = savedName(c, P_PLAYER_PKG);
        if (named.isEmpty()) named = savedName(c, P_NUVIO_PKG);
        return named.isEmpty() || !autoPlayer(c).isEmpty() ? "" : named;
    }

    /** What Auto opens: {@link #autoNuvio}; without a Nuvio app the first of {@link #installedPlayerPkgs}. "" with none on this TV. */
    static String autoPlayer(Context c) {
        String nuvio = autoNuvio(c);
        if (!nuvio.isEmpty()) return nuvio;
        String auto = resolvedPlayer;
        if (auto == null) {
            List<String> installed = installedPlayerPkgs(c);
            resolvedPlayer = auto = installed.isEmpty() ? "" : installed.get(0);
        }
        return auto;
    }

    static String playerLabel(Context c, String pkg) {
        return nuvioLabel(c, pkg);
    }

    /** On this TV, and not switched off in its settings: Android still lists that one, but starts nothing of it (1.10.2). */
    static boolean isInstalled(PackageManager pm, String pkg) {
        try {
            ApplicationInfo a = pm.getApplicationInfo(pkg, 0);
            return a == null || a.enabled;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean isNuvioPkg(String pkg) {
        return Forks.matches(pkg) || (pkg != null && discoveredNuvio.contains(pkg));
    }

    static boolean isValidNextDnsId(String id) {
        return id != null && id.matches("[a-zA-Z0-9_-]{4,16}");
    }

    /**
     * The Netflix button on the SHIELD remote. NVIDIA's system handles it (see HomeButtonService), and
     * Vesper has no use for it. Every Vesper screen swallows it: a key no screen takes is turned by
     * Android into an OK press, which would open or start whatever has focus.
     */
    static boolean isNetflixButton(KeyEvent e) {
        return e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_12;
    }

    static boolean isValidPackageName(String pkg) {
        return pkg != null && pkg.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+");
    }

    /** A screen reader is on, one that speaks: the films don't change by themselves then (1.10.1). Vesper's own Home button is a help service too, but says nothing. */
    static boolean readAloud(Context c) {
        try {
            android.view.accessibility.AccessibilityManager a = (android.view.accessibility.AccessibilityManager) c.getSystemService(Context.ACCESSIBILITY_SERVICE);
            return a != null && a.isEnabled() && !a.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN).isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    static void init(Activity a) {
        Screens.watch(a.getApplication()); // every screen calls this first: counts what's on the TV (see Screens)
        measure(a, a.getWindowManager().getDefaultDisplay());
    }

    /** The screen's size for something that isn't one of Vesper's screens (the screensaver): no counting. */
    static void initScreen(Context c) {
        measure(c, ((android.view.WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay());
    }

    private static void measure(Context c, android.view.Display display) {
        DisplayMetrics dm = new DisplayMetrics();
        display.getRealMetrics(dm);
        W = Math.max(dm.widthPixels, dm.heightPixels);
        H = Math.min(dm.widthPixels, dm.heightPixels);
        k = W / 1280f * V.size(c) / 100f;
    }

    static int s(float v) { return Math.round(v * k); }
    static float f(float v) { return v * k; }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("home", Context.MODE_PRIVATE);
    }

    static TextView text(Context c, String s, float size, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, f(size));
        t.setTextColor(color);
        int w = tf == THIN || tf == LIGHT ? 300 : tf == MED ? 600 : tf == BOLD ? 800 : tf == COND ? 700 : 450;
        t.setTypeface(V.font(c, w));
        t.setIncludeFontPadding(false);
        return t;
    }

    static int alpha(int color, float a) {
        return Color.argb(Math.round(Math.max(0, Math.min(1, a)) * 255), Color.red(color), Color.green(color), Color.blue(color));
    }

    static int mix(int a, int b, float t) {
        return Color.argb(
                Math.round(Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t),
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    static GradientDrawable round(int color, float radiusUnits) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(f(radiusUnits));
        return g;
    }

    static GradientDrawable ring(int fill, int stroke, float strokeUnits, float radiusUnits) {
        GradientDrawable g = round(fill, radiusUnits);
        g.setStroke(Math.max(1, s(strokeUnits)), stroke);
        return g;
    }

    static FrameLayout.LayoutParams flp(int w, int h, int gravity) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h);
        p.gravity = gravity;
        return p;
    }

    static FrameLayout.LayoutParams flp(int w, int h, int gravity, float l, float t, float r, float b) {
        FrameLayout.LayoutParams p = flp(w, h, gravity);
        p.setMargins(s(l), s(t), s(r), s(b));
        return p;
    }

    static LinearLayout.LayoutParams llp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    static LinearLayout.LayoutParams llp(int w, int h, float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(s(l), s(t), s(r), s(b));
        return p;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static final int WRAP = FrameLayout.LayoutParams.WRAP_CONTENT;
    static final int MATCH = FrameLayout.LayoutParams.MATCH_PARENT;

    static void gone(View v, boolean gone) { if (v != null) v.setVisibility(gone ? View.GONE : View.VISIBLE); }

}
