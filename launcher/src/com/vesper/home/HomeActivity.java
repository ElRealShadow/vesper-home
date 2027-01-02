package com.vesper.home;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.Locale;

/**
 * Vesper Home, Veil-style: artwork (or a living XGIMI scene) fills the wall, a calm hero tells you
 * what's next, a dock holds your apps, and the shelves below hold Continue watching, your lists and the services.
 */
public class HomeActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener, Say.Lines {
    static float EDGE = 64;
    /** How wide a full-screen picture is on this TV ({@link Sizes#wallWidth}). */
    static int WALL_W = 1920;

    static String tmdbWallSize() { return Sizes.wall(WALL_W); }

    private SharedPreferences prefs;
    private FrameLayout root, ui;
    /** tvOS Bento Control Center adapted from Lumiere TV. */
    private ControlCenterSheet controlCenter;
    private boolean reopenBentoRecents;
    private boolean reopenBentoSleep;

    /** Restore Bento after returning from its Recent apps screen. */
    private void restoreBentoRecents() {
        if (!reopenBentoRecents || !resumed || isFinishing() || isDestroyed()) return;
        if (controlCenter == null) return;

        U.MAIN.post(() -> {
            if (!reopenBentoRecents || !resumed || isFinishing() || isDestroyed()) return;
            if (controlCenter == null) return;

            reopenBentoRecents = false;
            controlCenter.showRecents();
        });
    }
    private HeroWall wall;
    private Shade shade;
    private float shadeLevel = 1f;
    private boolean showHdmi;
    private Bitmap liveWallBitmap;
    /** Vesper's own sky, while there's no key (1.9.3); drawn when it's needed. */
    private Bitmap skyWallBitmap;
    /** Card pictures (link and width by view), so they can be let go while a film plays and loaded again after. */
    private final Map<ImageView, Object[]> cardArt = new WeakHashMap<>();
    /** The backdrop and card pictures were let go while Home was out of sight; onStart brings them back. */
    private boolean picturesReleased;
    /** The spotlight's title logo on screen (link and width), loaded again after {@link #releasePictures}. */
    private String heroLogoUrl;
    /** Goes up each time Home lets go of its pictures: a picture asked for before then isn't put up after. */
    private int pictureGen;
    /** Goes up with each load of the apps; see {@link #loadApps}. */
    private int appsGen;
    /** What the screen shows of the apps ({@link Apps#signature}), and whether a load that must redraw is still due. */
    private String appsSig;
    private boolean appsForce;
    /** How long Android's app changes must be quiet before Home loads the apps again (a burst is one load). */
    static final long APPS_SETTLE_MS = 700;
    private final Runnable quietAppsLoad = () -> { if (!isDestroyed()) loadApps(true); };
    /**
     * Android's count of app changes when Home last read its apps ({@link Apps#changeCount}). Home hears of app
     * changes only while it's started, so one made while it was away is caught when it's back (1.6.1: an app
     * installed from another app, Nuvio on a Chromecast, was left out of the dock; one removed stayed in it).
     */
    private int appsSeen = -1;
    /**
     * The same count when Home last forgot the player Auto picked ({@link #forgetPlayer}). Kept apart from
     * {@link #appsSeen}: a quiet load that runs while Home is away moves that one on, and the pick must still be made
     * again when Home is back (Codex's beta.6 review, F1).
     */
    private int playersSeen = -1;
    /** What Continue watching was last read by ({@link #goesBy}): something else after an app change reads it again. */
    private String cwFrom;
    /** The Nuvio app it's read from, and your player: whose titles come first, and where Simkl's open (1.10.2; until then only the Nuvio app). */
    static String goesBy(Context c) { return U.nuvioPkg(c) + "|" + U.playerPkg(c); }
    /** Your wallpapers on the TV (ids), the one shown last and since when, and whether the backdrop shows one now. */
    private List<String> wallpapers = new ArrayList<>();
    private String wpShownId;
    private long wpShownAt;
    private boolean wpActive;
    /**
     * A wallpaper is asked for and not up yet. Leaving wallpapers then must bring the film back too: the film in focus
     * wasn't asked for while wallpapers were on (1.6.0-beta.7: Codex's review of beta.6).
     */
    private boolean wpAsked;
    private int wpToken;
    private final java.util.Random wpRandom = new java.util.Random();

    // top bar
    private TextView clock, weatherText;
    /** The date in the pill at the top left, in front of the time (1.9.1, off until chosen). */
    private TextView clockDate;
    private boolean dateWanted;
    /** The top bar and its two sides, for fitting the date again when its setting changes. */
    private FrameLayout barView;
    private LinearLayout topLeftRow;
    private View barLeft, barRight;
    private WeatherGlyph weatherIcon;
    private View weatherDivider;
    private long weatherAt;

    // hero
    private LinearLayout hero;
    private View heroScrim, shelvesScrim;
    /** 1.6.0: the one focus ring of the content shelves (see Glide), and Reduced motion for this profile. */
    private FocusRing focusRing;
    /** Over Home beside the ring: the light that runs once around the highlight's ring when it lands (1.9.1). */
    private FocusLight focusLight;
    /** The places with the light (the dock's tiles, More info, the top bar), each with its corners in px (-1: round). */
    private final java.util.WeakHashMap<View, Float> lightPlaces = new java.util.WeakHashMap<>();
    /**
     * Holds focus for the moment a shelf is refilled under the focused card (see {@link #holdFocus}). Without it,
     * Android hands focus to the first button on screen, Search, as soon as the card goes (1.6.1: reported on a
     * Fire TV, where Home's refreshes and Fire OS's bursts of app changes kept it on Search for seconds).
     * Invisible, and focusable only while it holds focus, so the D-pad never lands on it.
     */
    private View focusPark;
    private boolean reducedMotion;
    /** When the last D-pad key went down, and its repeat count: a run of presses doesn't glide. */
    private long lastDpadAt;
    /** 1.6.0: a soft scrim behind the top bar, only over a bright top band (see Tone). */
    private View topScrim;
    /** How much extra shade the backdrop on screen needs behind the hero's text and the top bar. */
    private Tone.Levels tone = Tone.NONE;
    private TextView heroLabel, heroTitle, heroLine, heroRemaining;
    private ImageView heroLogo;
    private LinearLayout heroProgRow;
    private View heroProgFill;
    private Object heroKey, pendingHeroKey, displayedHeroKey;
    private Nuvio.Item displayedTrendItem;
    private int heroToken;
    private GuideActivity.LiveNow liveNow;
    private long liveNowAt;
    // Live preview: the channel on now plays muted behind Live TV once it has had focus for a moment.
    private LiveVideo liveVideo;
    private boolean livePlaying;
    private int liveToken;
    private View liveFocusView;
    private final Runnable liveStart = this::startLivePreview;
    private List<String[]> liveChips;
    private LinearLayout heroLineRow, heroChips;
    // Evening cinema mode and the sleep timer's moon chip.
    private boolean evening;
    private ValueAnimator toneAnim;
    private LinearLayout sleepChip;
    private TextView sleepChipText;

    // ambient screensaver clock overlay (burn-in safe)
    private LinearLayout ambientOverlay;
    private TextView ambientClock, ambientDate, ambientWeatherText;
    /** Ambient's corner: the name or logo of the film whose picture is up. */
    private AmbientTitle ambientCredit;
    /** Ambient's soft fades behind its text on a light picture (1.9.0), and which picture's measure may still land. */
    private AmbientFade ambientFade;
    /** Where the clock and the name are in Ambient ({@link Calm}), and whether the clock is at the left now. */
    private int ambientPlace = Calm.LOW;
    private boolean clockLeft;
    /** The album cover instead of the pictures while music plays, when chosen (1.9.4). */
    private AmbientCover ambientCover;
    /** Read on the picture worker too: a measure no longer needed is skipped there. */
    private volatile int ambientFadeSeq;
    /**
     * Ambient's picture turns (1.9.0, Codex): each new turn counts, even before its picture has come, so an older
     * one still being measured never goes up after it.
     */
    private volatile int ambientTurn;
    private WeatherGlyph ambientWeatherIcon;
    private int ambientShiftStep;
    private static final int REQ_VOICE = 7401;
    private static final int REQ_BENTO_RECENTS = 7403;
    private static final int REQ_MIC_PERM = 7402;
    private DetailsSheet detailsSheet;
    private SearchSheet searchSheet;
    private GlassMenu glassMenu;
    private View searchBtn, lastDetailsFocus, heroGap;
    private boolean detailsFromSpotlight = false;
    private boolean detailsClosedByHome = false;
    private FrameLayout sportsBtn;
    private ImageView sportsLogo;
    private TextView sportsText, sportsLiveDot;
    private RealMadrid.Fixture sportsLive;
    private int sportsRound; // an answer asked for before the latest one is dropped
    private final Runnable sportsTick = this::loadSportsScore;
    private static final int SPORTS_GREEN = 0xFF39E75F;
    private static final int SPORTS_RED = 0xFFFF5252;
    /**
     * Classic layout with four rows under the hero ({@link #syncClassicStack}): the apps, Continue watching, the Watchlist and
     * the services; or with three of them (1.10.1). {@link #classicMidGap}, {@link #cwTail}, {@link #wlTail} and
     * {@link #svcTail} are the gaps it tightens; {@link #classicStack} is which rows it did that for last (-1: none yet).
     */
    private boolean classicFull, classicThree;
    private int classicStack;
    private View classicMidGap, cwTail, wlTail, svcTail;
    private final List<View> topBarBtns = new ArrayList<>();

    // rows & Cinema Dock
    private LinearLayout cwBlock, cwRow, wlBlock, wlRow, svcBlock, svcRow, appsRow;
    /**
     * Whether Continue watching, your lists and, one shelf at a time, your collections have something: the last two take
     * turns in the Watchlist's row. Not the same as being on screen (ShelfStage).
     */
    private boolean cwHas, wlHas, coHas;
    private TextView svcSub; // "on Nuvio" beside Streaming services
    /**
     * The Watchlist shelf's heading, and its side on screen: {@link #SIDE_WL}, {@link #SIDE_FY}, or {@link #SIDE_AO}
     * and the key of an add-on list (the switch tile goes round them).
     */
    private TextView wlTitle, wlExtra;
    private String wlSide = SIDE_WL;
    /**
     * Each list its own row (after 1.10.1): only with all the dock's shelves at once. The Watchlist's row holds the first
     * list, and these the others, one below the other. Like your collections' they have cards only while they're on screen.
     */
    private boolean ownRows;
    private final List<ListRow> listRows = new ArrayList<>();
    /** The side the shared shelf with the switch shows, also while the row holds one of your collections (1.9.2). */
    private String mixSide = SIDE_WL;
    /**
     * Your Nuvio collections on Home (1.9.2, {@link Folders}): over the Cinema Dock each a shelf, in your lists' row; in
     * Classic the one that stands in for the streaming services (1.9.4). Mostly empty.
     */
    private List<Folders.Shelf> collections = new ArrayList<>();
    private Folders.Kept kept = new Folders.Kept();
    private int collectionLoads;
    /**
     * With all the dock's shelves at once: a row for each collection (1.9.2), its folders in it only while it's on screen.
     * None with one shelf at a time, where they come by in the Watchlist's row, and none in Classic.
     */
    private final List<LinearLayout> coRows = new ArrayList<>();
    /** The first of the rows on screen then, and its place among them; null: the very first. */
    private LinearLayout stackTop;
    private int stackAt;
    /** How high each of those rows is, once there are more than fit: the title over them never moves then. */
    private int stackHigh;
    private String fyKeys;
    private LinearLayout dockArea, dockRow, shelvesBox;
    private TextView dockCaption;
    private boolean cinemaDock, shelvesOpen;
    /** Over the Cinema Dock one shelf is on screen at a time (1.8.0), with the name of the next one under it. */
    private final ShelfStage stage = new ShelfStage();
    /**
     * One shelf at a time switched off (1.8.2): Down from the dock shows every shelf with titles, one above the other,
     * as in 1.7.2, and Up and Down go from row to row as in Classic. The stage then only says open or not.
     */
    private boolean allShelves;
    /** Each list on its own shelf (1.9.2): only with one shelf at a time over the Cinema Dock. */
    private boolean ownShelves;
    private TextView shelfCue;
    private TextView cwCount;
    /** Continue watching's heading (with cwCount): left out over the dock's stacked rows, as in 1.7.2. */
    private View cwHead;
    private TextView cwName;
    private int defaultFocusId = View.NO_ID;
    private boolean firstFocusDone;
    /** No button pressed yet since Home started: late-loading rows may still move the focus to the spotlight. */
    private boolean firstKeyDone;
    /** A D-pad move on Home itself: not a wake, the welcome's skip or a key inside a sheet. After one, Home's own
     *  start-up work (apps, spotlight) no longer moves focus (1.6.1, Codex's beta.3 review). */
    private boolean navigated;
    private int inputVersion;

    // data
    private List<Apps.App> apps = new ArrayList<>();
    private Nuvio.Result nuvio;
    private long nuvioAt;
    private final List<Nuvio.Item> cwItems = new ArrayList<>();
    /** Recently opened (1.9.2), when it's in Continue watching's place; never in cwItems: opened isn't watched. */
    private final List<Nuvio.Item> openedItems = new ArrayList<>();
    private final List<Nuvio.Item> fyItems = new ArrayList<>();
    private List<Nuvio.Item> fyPending;
    /** {@link NuvioConnect#turn} that For you on screen, and what's waiting, was last held against (1.10). */
    private int fyTurn;
    private boolean fyInFlight, fyReloadQueued;
    private long fyDayIndex = -1;
    /** Stremio add-on lists picked for the Watchlist shelf (this profile), and their titles by list key. */
    private List<Addons.HomeList> aoLists = new ArrayList<>();
    private final Map<String, List<Nuvio.Item>> aoItems = new HashMap<>();
    /** Newer add-on lists wait while the viewer is in the shelf, like {@link #fyPending}. */
    private List<Addons.HomeList> aoListsPending;
    private Map<String, List<Nuvio.Item>> aoItemsPending;
    private String aoSig = "";
    /** Today's games (1.9.3, {@link Games}), and the newest ones while you're in the row: other cards wait until you leave it. */
    private List<Games.Game> games = new ArrayList<>();
    private List<Games.Game> gamesPending;
    private int gamesLoads;
    private final ShelfLoads aoLoads = new ShelfLoads();

    /**
     * The order of the add-on shelf's loads, apart from the screen (the host checks run it). Each load has a number,
     * and only the newest one's lists go on screen. The TV's saved copies are read for every load at once; the
     * add-ons are asked by one load at a time, and a load asked for meanwhile is asked next.
     */
    static final class ShelfLoads {
        private int gen, netShownGen = -1;
        private boolean netInFlight, netQueued;

        /** A new load: its number. */
        int begin() {
            return ++gen;
        }

        /** The add-ons may be asked now, for load {@link #newest}; false: busy, the newest load is asked next. */
        boolean startNet() {
            if (netInFlight) {
                netQueued = true;
                return false;
            }
            netInFlight = true;
            netQueued = false;
            return true;
        }

        /** The add-ons answered (the load that asked held the turn): whether the next load asks them now. */
        boolean netDone() {
            netInFlight = false;
            return netQueued;
        }

        int newest() {
            return gen;
        }

        /** Load {@code g}'s saved copies go on screen: the newest load, whose add-ons' answer isn't up yet. */
        boolean savedWanted(int g) {
            return g == gen && netShownGen != g;
        }

        /** Load {@code g}'s answer from the add-ons goes on screen: the newest load. */
        boolean netWanted(int g) {
            return g == gen;
        }

        void netShown(int g) {
            netShownGen = g;
        }
    }
    private long aoAskedAt;

    // state
    private boolean ambient, started, swallowUp, receiversOn, hasStartedOnce;
    /** The last button (or Home coming to the front), on the clock that never jumps. */
    private long lastKeyAt = SystemClock.elapsedRealtime();
    /** When a button last had the account looked at; and what's new waits: Continue watching until Home is in front, the Watchlist until a menu is closed (1.10). */
    private long watchedAt = -NuvioConnect.REST;
    private boolean accountNews, savedNews;
    private long trendBatch = -1, trendFailAt;
    private int trendRefreshMin = -1;
    private boolean trendInFlight, trendReloadQueued;
    /** The spotlight is up to a list of your own ({@link SpotSource}) that has titles, and what of it ({@link SpotSource#sig}). */
    private boolean spotOwn;
    /** The titles in {@link #trend} are from such a list: nothing of Vesper's goes in between. */
    private boolean trendOwn;
    private String spotOwnSig;
    /** Continue watching has been read for this profile. */
    private boolean cwRead;
    /** The add-on list picked for the spotlight; null while it's still being read. */
    private List<Nuvio.Item> spotList;
    private long weatherOkAt;
    private int weatherFails;
    private boolean weatherInFlight, weatherReloadQueued;
    private int lastWeatherCode = -1;
    private boolean lastWeatherDay = true;
    private AtmosphereView atmosphere;
    private View atmoGreetingDiv, dockPillView;
    private android.graphics.drawable.Drawable dockSnow;
    private TextView atmoGreeting;
    private android.database.ContentObserver tvObserver;
    private volatile String nuvioSig;
    private boolean nuvioQuiet;

    private final Runnable staggerNuvio = () -> { if (started) loadNuvio(); };
    /** A home row changed in the TV provider while Home is showing: reload, and redraw only if it differs. */
    private final Runnable observedNuvio = () -> { if (started) { nuvioQuiet = true; loadNuvio(); } };
    /** The same, once more, while Stremio may still be filling its row (1.10). */
    private final Runnable stremioAgain = observedNuvio::run;
    private final Runnable accountAgain = () -> { if (started) askAccount(true, false); };
    private final Runnable staggerTrend = () -> {
        if (started && needsTrendBatch()) loadTrending();
    };
    private final Runnable staggerLiveWeather = () -> {
        if (started) { loadLiveNow(false); loadWeather(); }
    };

    private boolean needsTrendBatch() {
        if (trendInFlight || spotOwn || prefs == null) return false;
        int mins = Math.max(60, prefs.getInt(U.P_SPOT_REFRESH, 360));
        long batch = Streaming.Spot.currentBatch(mins);
        if (!trend.isEmpty() && batch == trendBatch && mins == trendRefreshMin) return false;
        if (trendFailAt > 0 && Math.abs(System.currentTimeMillis() - trendFailAt) < 5 * 60_000L) return false;
        return true;
    }

    private boolean weatherDue() {
        if (weatherInFlight || prefs == null || !prefs.getBoolean("weather", true)) return false;
        long now = System.currentTimeMillis();
        if (weatherOkAt > 0 && Math.abs(now - weatherOkAt) < Weather.REFRESH_OK_MS) return false; // (also when the clock was wrong)
        if (weatherAt > 0 && Math.abs(now - weatherAt) < Weather.retryDelayMs(weatherFails)) return false;
        return true;
    }

    /** A sheet or card is over Home: profiles, What's new, a menu, Details or search. They sit outside {@code ui}. */
    private boolean sheetOpen() {
        return introUp()
                || chooser != null
                || (profileOverlay != null && profileOverlay.isOpen())
                || (whatsNew != null && whatsNew.isOpen())
                || (glassMenu != null && glassMenu.isOpen())
                || (detailsSheet != null && detailsSheet.isOpen())
                || (searchSheet != null && searchSheet.isOpen());
    }

    /**
     * Whether the art frame starts now: switched on, idle long enough, and only while Home itself is in front. Behind
     * Settings (a glass panel, so Home is still started) it would come up around the panel, and Settings' keys don't
     * count as input here (1.6.0-beta.5). Nor while a sheet is open ({@code reading}, 1.6.0-beta.7).
     */
    static boolean ambientDue(boolean ambient, boolean reading, boolean resumed, boolean settingsOver, int mins, long idleMs) {
        return !ambient && !reading && resumed && !settingsOver && mins > 0 && idleMs > mins * 60000L;
    }

    private final Runnable idleTick = new Runnable() {
        @Override public void run() {
            if (!started) return;
            int mins = prefs.getInt(U.P_AMBIENT_MIN, 0);
            // a sheet over Home waits for you: the art frame would come up around it (1.6.0-beta.7: Codex's review
            // of beta.6), and What's new waits for you
            boolean reading = sheetOpen();
            // idle on the clock that never jumps: a TV that sets its clock late doesn't start Ambient while you browse
            if (ambientDue(ambient, reading, resumed, settingsOver, mins, SystemClock.elapsedRealtime() - lastKeyAt)) enterAmbient();
            if (weatherDue()) loadWeather();
            if (!ambient && needsTrendBatch()) loadTrending();
            if (!ambient && prefs.getBoolean(U.P_FY_ON, true) && fyDayIndex >= 0 && ForYou.currentDayIndex() != fyDayIndex) loadForYou();
            final boolean without = Addons.missing(HomeActivity.this, aoLists.size());
            if (!ambient && (without || !aoLists.isEmpty() || SpotSource.isAddonList(SpotSource.of(prefs)))
                    && Addons.shelfDue(aoAskedAt, SystemClock.elapsedRealtime(), without)) loadAddonShelf();
            if (!ambient && wallpaperMode() && wallpapers.size() > 1 && !(whatsNew != null && whatsNew.isOpen()) // Home stays still behind What's new (1.9.1)
                    && System.currentTimeMillis() - wpShownAt > Wallpapers.ROTATE_MS) showWallpaper(true);
            if (!ambient && cwUp != null && Math.abs(System.currentTimeMillis() - lookedUpAt) >= LOOK_AGAIN_MS) { // what TMDB didn't answer; what it did is still here
                nuvioQuiet = true;
                readAgain(cwUp);
            }
            watchAccount(false);
            U.MAIN.postDelayed(this, 10000);
        }
    };

    private final Runnable resumeWall = () -> {
        if (started && !ambient && !introUp()) {
            if (wall != null) wall.resume();
            updateAtmospherePause();
        }
    };

    private final BroadcastReceiver timeRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            updateClock();
            updateEvening(true);
            updateSleepChip();
            NightDim.apply(HomeActivity.this, reducedMotion, true); // it ends in the morning, also with Home in front (1.9.1)
            if (vpn != null) vpn.look(); // 1.9.2
        }
    };
    private final BroadcastReceiver pkgRx = new BroadcastReceiver() {
        // Fire OS sends these in bursts for its own parts: one quiet load once a burst settles, and only a change
        // you'd see redraws Home (1.6.1)
        @Override public void onReceive(Context c, Intent i) {
            forgetPlayer();
            U.MAIN.removeCallbacks(quietAppsLoad);
            U.MAIN.postDelayed(quietAppsLoad, APPS_SETTLE_MS);
        }
    };

    // ================================================================== lifecycle

    /** Extra for {@link #homeIntent}: open All apps on top of Home (holding the Home button). */
    static final String EXTRA_ALL_APPS = "open_all_apps";
    /** Two quick presses of Home, on a TV without a recent apps screen of its own (1.9.4); and the app they were pressed in. */
    static final String EXTRA_RECENT = "open_recent", EXTRA_FROM = "from_app";
    /** Sent by the Home button service when the TV wakes: show "Who's watching?" (if that's switched on). */
    static final String EXTRA_WAKE_PICKER = "wake_picker";

    /** Opens Home the way the system does, so Android reuses the one home-screen task. */
    static Intent homeIntent(Context c) {
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(c.getPackageName());
    }

    /** Started by class name (old install scripts, adb "am start -n")? Then this is a second, ordinary copy of
     *  Home next to the real one: hand over to the home screen and close, so only one Home ever runs. */
    private boolean strayCopy() {
        Intent i = getIntent();
        if (i == null || i.hasCategory(Intent.CATEGORY_HOME) || i.hasCategory(Intent.CATEGORY_LAUNCHER)
                || i.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)) return false;
        try {
            Intent home = homeIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.getExtras() != null) home.putExtras(i.getExtras());
            startActivity(home);
        } catch (Throwable ignored) {
            return false; // never leave the screen empty
        }
        finish();
        return true;
    }

    /** Set when this copy stepped aside for the plain screen in onCreate: nothing of Home was set up. */
    private boolean heldBack;

    /**
     * Home stopped again and again in this version ({@link CrashGuard}): show the plain screen instead and close,
     * before anything of Home is set up. The plain screen that's already there is reused, so pressing Home again
     * doesn't stack them.
     */
    private boolean heldBack() {
        if (!CrashGuard.holds(this)) return false;
        try {
            startActivity(new Intent(this, SafeActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        } catch (Throwable t) {
            return false; // no plain screen: a Home that may stop is still better than an empty screen
        }
        heldBack = true;
        finish();
        return true;
    }

    /**
     * The language Home was built in. Home keeps running through a configuration change (the manifest lists locale),
     * so a new TV language, or Vesper's own on Android 13+, would leave what's on screen in the old one, half and half
     * with the new texts: build Home again instead (1.7.0). Only a real change of language does it.
     */
    private String builtIn;

    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        String now = c.getLocales().get(0).toLanguageTag();
        if (builtIn != null && !builtIn.equals(now) && !isFinishing()) recreate();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        builtIn = getResources().getConfiguration().getLocales().get(0).toLanguageTag();
        if (strayCopy()) return;
        if (heldBack()) return;
        CrashGuard.homeUp(this, true);
        U.init(this);
        Screens.setOnNoneShown(noneShown);
        final boolean first = U.prefs(this).getAll().isEmpty();
        if (first && Weather.fahrenheit(java.util.Locale.getDefault().getCountry(), java.util.TimeZone.getDefault().getRawOffset())) U.prefs(this).edit().putBoolean(U.P_TEMP_F, true).apply();
        if (V.startsLarge(first, getResources().getConfiguration().fontScale)) U.prefs(this).edit().putInt(V.P_SIZE, V.LARGE).apply();
        V.init(this);
        WALL_W = Sizes.wallWidth(U.lowRam(this));
        Img.fitTo(U.lowRam(this), U.midRam(this));
        prefs = U.prefs(this);
        if (b == null) LastLists.back(this, true); // Home is made anew: with the Home button or with Back, nobody says. Open is the safe guess
        if (!prefs.getBoolean("v4_ambient_off", false)) {
            prefs.edit().putInt(U.P_AMBIENT_MIN, 0).putBoolean("v4_ambient_off", true).apply();
        }
        if (!prefs.getBoolean("v41_artframe", false)) {
            prefs.edit().putBoolean(U.P_AMBIENT_ART, true).putBoolean("v41_artframe", true).apply();
        }
        applyIntentExtras(getIntent());
        shownProfileId = Profiles.activeId(this);
        shownProfileRev = Profiles.revision(this);
        shownRestoreGen = Backup.restoreGeneration();
        if (!coldStartWakeHandled) {
            coldStartWakeHandled = true;
            // Only a start right after boot is the TV starting; a later cold start is Android restarting Vesper
            // (killed in the background, an update, an adb install) and shouldn't ask who's watching.
            long now = SystemClock.elapsedRealtime();
            if (Profiles.Wake.isBootStart(now)) wakeAt = Math.max(1L, now);
            if (IntroSky.bootStart(now)) introAt = Math.max(1L, now); // the welcome: only right after the box started
        }
        try {
            registerReceiver(screenOnRx, new IntentFilter(Intent.ACTION_SCREEN_ON));
            screenOnReg = true;
        } catch (Throwable ignored) {}
        Events.note(this, Events.What.HOME_STARTED);
        prefs.registerOnSharedPreferenceChangeListener(this);
        ForYou.Result cachedFy = ForYou.loadCached(this);
        fyItems.addAll(cachedFy.items);
        fyKeys = keysOf(fyItems);
        if (cachedFy.dayIndex > 0) fyDayIndex = cachedFy.dayIndex;
        // add-on lists on the Watchlist shelf come from loadAddonShelf (below), read off the main thread
        wallpapers = Wallpapers.ids(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(V.BG);
        setContentView(root);

        // tvOS Bento Control Center adapted from Lumiere TV.
        controlCenter = new ControlCenterSheet(this, root, new ControlCenterSheet.Host() {
            @Override public void openSettings() {
                HomeActivity.this.openSettings(
                        new Intent(HomeActivity.this, SettingsActivity.class));
            }

            @Override public void openSleepTimer() {
                reopenBentoSleep = true;
                if (glassMenu != null && searchBtn != null) glassMenu.positionNextFrom(searchBtn);
                HomeActivity.this.openSleepTimer();
            }

            @Override public void openRecents() {
                Intent intent = new Intent(
                        HomeActivity.this,
                        RecentsActivity.class
                );
                startActivityForResult(intent, REQ_BENTO_RECENTS);
            }

            @Override public void enterAmbient() {
                HomeActivity.this.enterAmbient();
            }

            @Override public void toggleNightDim() {
                NightDim.toggle(prefs);
                NightDim.apply(HomeActivity.this, reducedMotion, true);
            }

            @Override public void boostRam() {
                boostBentoRam();
            }

            @Override public void onControlCenterClosed() {
                // Home retains its existing focus and navigation.
            }
        });
        getWindow().setBackgroundDrawable(null); // root paints the background; skip one full-screen fill per frame
        V.unclipAll(root);
        build();
        watchInputs(); // the HDMI button: inputs the TV registers after Home has started (1.9.0, GitHub #18)
        loadApps();
        loadAddonShelf();
        loadCollections();
        Img.trim(this);
    }

    /** The copy of Home started last: Settings asks it whether Home is the screen behind its panel (1.7.0). */
    private static java.lang.ref.WeakReference<HomeActivity> startedCopy;

    /** Home is on screen (perhaps under Settings' see-through window), not stopped behind another app. */
    static boolean onScreen() {
        HomeActivity h = startedCopy == null ? null : startedCopy.get();
        return h != null && h.started && !h.isFinishing();
    }

    /**
     * Settings is in front, whichever way it was opened. Home's own things step aside for it in {@link #openSettings},
     * but a remote button or another app opens it too, and on a slow start they had come back by then (1.9.2). They
     * return in onResume.
     */
    static void underSettings() {
        HomeActivity h = startedCopy == null ? null : startedCopy.get();
        if (h == null || !h.started || h.resumed || h.settingsOver || h.isFinishing()) return;
        h.settingsOver = true;
        if (!h.ambient) h.fadeUi(false);
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        StremioRow.homeSince = System.currentTimeMillis();
        songWatch(); // the song at the top, with the setting on (1.9.0)
        loadSportsScore();
        if (vpn == null) vpn = new Vpn(this, on -> { vpnOn = on; showVpn(); });
        vpn.start(); // 1.9.2
        if (online == null) online = new Online(this, this::backOnline);
        online.start();
        startedCopy = new java.lang.ref.WeakReference<>(this);
        U.MAIN.removeCallbacks(awayCheck);
        noteInput();
        U.MAIN.removeCallbacks(staggerNuvio);
        U.MAIN.removeCallbacks(staggerTrend);
        U.MAIN.removeCallbacks(staggerLiveWeather);
        registerReceivers();
        if (Apps.changedSince(this, playersSeen)) forgetPlayer(); // before Continue watching is read below: Auto may pick another player now
        if (Apps.changedSince(this, appsSeen) // an app added, removed or updated while Home was away, or its USB drive is there now
                || Apps.namesUnknown(prefs.getString(U.P_DOCK_ORDER, null), appPkgs(), this::installed)
                || Apps.namesGone(Apps.dockPkgs(this, apps), p -> U.isInstalled(getPackageManager(), p))) { // or went
            U.MAIN.removeCallbacks(quietAppsLoad);
            U.MAIN.postDelayed(quietAppsLoad, APPS_SETTLE_MS);
        }
        updateClock();
        updateEvening(false);
        applyReducedMotion(); // the TV's own animations can be off by now (1.10.1)
        Sleep.arm(this);
        updateSleepChip();
        if (wall != null) { wall.resume(); Glass.setSource(wall); Glass.start(); }
        restorePictures();
        if (!artFailed.isEmpty() && !picturesAway()) cardsAgain();
        updateAtmosphere();
        if (!hasStartedOnce) {
            hasStartedOnce = true;
            loadWeather();
            loadNuvio();
            loadTrending();
            loadLiveNow(false);
        } else {
            // Returning from a film or app: let the cached Home frame paint immediately, then stagger refreshes.
            U.MAIN.postDelayed(staggerNuvio, 240);
            U.MAIN.postDelayed(staggerTrend, 560);
            U.MAIN.postDelayed(staggerLiveWeather, 880);
        }
        if (savedNews) watchlistChanged();
        askAccount(NuvioConnect.cameBack(), true); // 1.10
        spotArm(true); // back from a film or an app: a fresh countdown where the films change (1.9.0: the dock's apps too)
        U.MAIN.removeCallbacks(idleTick);
        U.MAIN.postDelayed(idleTick, 10000);
    }

    @Override protected void onResume() {
        super.onResume();
        LastLists.back(this, false); // Back, unless onNewIntent just heard otherwise
        CrashGuard.homeUp(this, true);
        HomeButtonService.noteHomeInFront(this, true);
        U.askAlways();
        followPlayer(); // Auto goes by the Nuvio app you were in just now: its titles at once (1.10.1)
        noteInput();
        offCounted = false;
        checkSetupCard();
        Setup.askAgain(getApplicationContext(), () -> { if (!isDestroyed()) checkSetupCard(); });
        setOffCard(HomeButtonService.sayOff(this));
        offCardSeen(); // still there: once more
        U.MAIN.removeCallbacks(helperCheck);
        U.MAIN.postDelayed(helperCheck, HomeButtonService.START_MS);
        updateAtmospherePause();
        songWatch(); // back in front (from Settings, or Android's Notification access page): the access as it is now (1.9.0)
        if (hasStartedOnce && nuvioAt > 0 && Math.abs(System.currentTimeMillis() - nuvioAt) > 45000) {
            U.MAIN.removeCallbacks(staggerNuvio);
            U.MAIN.postDelayed(staggerNuvio, 240);
        }
        if (liveNowGone()) {
            // the playlist it came from was removed or replaced (Settings): don't show or play that channel
            liveNow = null;
            stopLivePreview();
            if ("svc:live".equals(heroKey)) { heroKey = null; showLiveHero(); } // also loads what's on now
            else loadLiveNow(true);
        } else if (hasStartedOnce && liveNowAt > 0 && (Math.abs(System.currentTimeMillis() - liveNowAt) > 5 * 60_000L || (liveNow != null && !liveNow.isCurrent()))) {
            U.MAIN.removeCallbacks(staggerLiveWeather);
            U.MAIN.postDelayed(staggerLiveWeather, 600);
        }
        refreshUpdateBadge();
        Updater.check(this, false, (ok, hasNew, ver) -> {
            if (isDestroyed()) return;
            refreshUpdateBadge();
        });
        askWhatsNew();
        if (shownProfileRev != Profiles.revision(this) || shownRestoreGen != Backup.restoreGeneration()) {
            // Switched in Settings (or restored from the phone) while Home was away: Settings already said so.
            handleProfileChange(false);
        } else {
        refreshProfileChip();
        }
        resumed = true;
        inFront = true;
        ambientUp = ambient;
        latest = new java.lang.ref.WeakReference<>(this);
        folderAgain();
        U.MAIN.post(ambientPick);
        spotArm(true); // in front again (Settings closed, say): a fresh countdown, not the one that waited behind it (1.9.0)
        hereDue = stoppedSinceFront; // back from an app, All apps or the TV's sleep; not from Settings, which doesn't stop Home
        stoppedSinceFront = false;
        hereInput = inputVersion;
        U.MAIN.removeCallbacks(hereYouAre);
        if (hereDue) U.MAIN.postDelayed(hereYouAre, Light.HERE_DELAY_MS); // "here you are" (1.9.1)
        NightDim.apply(this, reducedMotion); // still on after a film, a restart of Home or the TV, until the morning (1.9.1)
        if (settingsOver) { // back from Settings: Home's own things return
            settingsOver = false;
            U.MAIN.removeCallbacks(settingsDidntOpen);
            if (ambient) exitAmbient(true); // came up anyway (it can't any more): coming back is input
            else fadeUi(true);
        }
        if (wakeAt != 0) U.MAIN.post(wakePicker);
        restoreBentoRecents();
    }

    /** Home was stopped since it was last in front: the next onResume shows where you are (1.9.1). */
    private boolean stoppedSinceFront, hereDue;
    /** {@link #inputVersion} when Home came back: a button pressed since means you know where you are. */
    private int hereInput;

    /** "Here you are" (1.9.1): the light runs once on what has the highlight, and one soft ring grows out of it. */
    private final Runnable hereYouAre = this::showHere;

    private void showHere() {
        boolean due = hereDue;
        hereDue = false;
        if (!resumed || focusLight == null || inputVersion != hereInput) return;
        View f = getCurrentFocus();
        Float corner = f == null ? null : lightPlaces.get(f);
        if (Light.hereYouAre(due, introUp(), wakeAt != 0, sheetOpen(), ambient, reducedMotion, corner != null)) {
            focusLight.here(f, corner, lightColour(), reducedMotion);
        }
    }

    /**
     * The highlight came to (or left) a place with the light (1.9.1): it runs once around the ring, afresh; leaving
     * drops it. Also notes the place, for "here you are" and the dip.
     */
    private void lightFocus(View v, boolean has, float cornerPx) {
        lightPlaces.put(v, cornerPx);
        if (focusLight == null) return;
        if (has && movingPkg == null) focusLight.light(v, cornerPx, lightColour(), reducedMotion); // an app being moved has a ring of its own
        else if (focusLight.target() == v) focusLight.stop();
    }

    /** The place that dipped while OK was down, to come back up when it's let go. */
    private View dipped;

    /**
     * A press you can see (1.9.1): while OK is down, the place with the highlight (the dock, More info, the top bar)
     * dips a little, and comes back up when it's let go, or when Home loses the key. A dock tile's sheen flashes.
     * Nothing with Reduced motion.
     */
    private void pressDip(boolean down) {
        View v = down ? getCurrentFocus() : dipped;
        if (!down) dipped = null;
        if (v == null || !lightPlaces.containsKey(v)) return;
        if (down) {
            if (reducedMotion) return;
            dipped = v;
        }
        float to = Light.dip(cardZoom(v, v.isFocused()), down, reducedMotion);
        v.animate().scaleX(to).scaleY(to).setDuration(down ? Light.DIP_IN_MS : Light.DIP_OUT_MS)
                .setInterpolator(new DecelerateInterpolator()).start();
        View sheen = down ? v.findViewWithTag(CAP_TAG) : null;
        if (sheen != null) { // only a dock tile has one: back to full for a moment, inside the tile
            sheen.animate().cancel();
            sheen.setAlpha(1f);
            sheen.animate().alpha(0.40f).setDuration(Light.FLASH_MS).start();
        }
    }

    /**
     * The top bar's icons move a little, once, when their button gets the highlight, and back when it leaves (1.9.1,
     * from Gemini's drawing): the gear turns, Search and HDMI shift up. The profile picture, the sleep chip and an
     * uploaded Settings icon stay still.
     */
    private void iconMove(Icon icon, boolean has) {
        float turn = 0f, dx = 0f, dy = 0f, shift = V.dpf(Light.ICON_SHIFT);
        switch (icon.type()) {
            case Icon.GEAR: turn = has ? Light.GEAR_TURN : 0f; break;
            case Icon.SEARCH: dx = has ? -shift : 0f; dy = dx; break;
            case Icon.HDMI: dy = has ? -shift : 0f; break;
            default: return;
        }
        icon.animate().rotation(turn).translationX(dx).translationY(dy).setDuration(reducedMotion ? 0 : Light.ICON_MS)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    /**
     * Settings floats over Home as a glass panel. While it's open, Home's own clock, buttons, spotlight text and
     * shelves step back, so only the backdrop and atmosphere show around the panel, not a second, sharper copy of Home
     * peeking out at its edges (1.6.0-beta.4). They come back when Home is in front again.
     */
    private boolean settingsOver;
    /** Settings didn't open after all (Home was never left): Home's things come back. */
    private final Runnable settingsDidntOpen = this::settingsDidntOpen;

    private void settingsDidntOpen() {
        if (!resumed || !settingsOver) return;
        settingsOver = false;
        if (!ambient) fadeUi(true);
    }

    private void openSettings(Intent i) {
        settingsOver = true;
        fadeUi(false);
        U.MAIN.removeCallbacks(settingsDidntOpen);
        try {
            startActivity(i);
        } catch (Throwable t) {
            settingsOver = false;
            fadeUi(true);
            return;
        }
        U.MAIN.postDelayed(settingsDidntOpen, 1500);
    }

    /** Home's own layer (clock, buttons, spotlight text, dock, shelves) in or out; the backdrop stays. */
    private void fadeUi(boolean in) {
        if (ui == null) return;
        if (!in) Say.hush(this);
        ui.animate().cancel();
        if (reducedMotion) { ui.setAlpha(in ? 1f : 0f); return; }
        ui.animate().alpha(in ? 1f : 0f).setDuration(in ? 260 : 180).withLayer().start();
    }

    @Override protected void onPause() {
        super.onPause();
        CrashGuard.homeUp(this, false); // from here on only a fault in Home's own code counts as Home's
        resumed = false;
        inFront = false;
        leftFrontAt = SystemClock.uptimeMillis();
        U.MAIN.removeCallbacks(helperCheck);
        behindFolder++; // a wall of posters isn't made for a Home you can't see (1.10.1)
        picturesAsked++;
        okHeld = false; // its release goes to whatever is in front now (1.9.0)
        dpadDown = false;
        pressDip(false);
        U.MAIN.removeCallbacks(hereYouAre);
        U.MAIN.removeCallbacks(wakePicker);
        U.MAIN.removeCallbacks(amazonInputs); // the HDMI input came up (1.10.1), or something else did
        HomeButtonService.noteHomeInFront(this, false);
        stopLivePreview();
        stopDockMove(); // leaving Home ends moving an app
        if (chooser != null) chooser.leave(); // and choosing a picture: nothing is kept (1.10.1)
        Streaming.dropOpening(); // a film still being looked up doesn't open over what's in front now (1.9.2)
        if (searchSheet != null) {
            searchSheet.stopVoiceListening();
            searchSheet.phoneStop(); // the page on your phone only answers while Search is in front: Settings doesn't stop Home (1.9.2)
        }
    }

    @Override protected void onStop() {
        super.onStop();
        CrashGuard.homeUp(this, false); // a newer copy of Home already up stays up
        started = false;
        U.MAIN.removeCallbacks(sportsTick);
        sportsRound++;
        StremioRow.homeSince = 0;
        stoppedSinceFront = true; // "here you are" when Home is in front again (1.9.1)
        recentAskAt = 0; // you went elsewhere (1.9.4)
        if (focusLight != null) focusLight.stop();
        songWatch(); // lets go of the music while Home is away (1.9.0)
        if (vpn != null) vpn.stop();
        if (online != null) online.stop();
        if (wall != null) wall.pause();
        if (atmosphere != null) atmosphere.setPaused(true, false);
        stopLivePreview();
        U.MAIN.removeCallbacks(idleTick);
        U.MAIN.removeCallbacks(resumeWall);
        disarmTrend();
        dropColumnWait();
        U.MAIN.removeCallbacks(ambientShiftTick);
        U.MAIN.removeCallbacks(staggerNuvio);
        U.MAIN.removeCallbacks(accountAgain);
        U.MAIN.removeCallbacks(staggerTrend);
        U.MAIN.removeCallbacks(staggerLiveWeather);
        Glass.stop();
        unregisterReceivers();
        if (ambient) exitAmbient(false);
        dropIntro(); // the TV went to sleep (or another app came up) with the welcome still up
        if (whatsNew != null) whatsNew.takenOver(); // the same (1.9.1)
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        letGo(Away.onTrim(level, started, Screens.shown(), smallTv()));
    }

    /** A moment after the last of Vesper's screens left the TV (a film is playing, or the screensaver is on). */
    private final Runnable awayCheck = () -> {
        if (started || isDestroyed() || Screens.shown() > 0) return;
        letGo(Away.whenHidden(smallTv()));
    };

    /** Up to about 2 GB: Home lets go of all its pictures behind a film (1.9.4: until then only below 1.6 GB). */
    private boolean smallTv() {
        return U.lowRam(this) || U.midRam(this);
    }

    /** Told by Screens when the last of Vesper's screens leaves: a quick trip to an app and back keeps everything. */
    private final Runnable noneShown = () -> {
        U.MAIN.removeCallbacks(awayCheck);
        U.MAIN.postDelayed(awayCheck, Away.HIDDEN_MS);
    };

    /** Hands back pictures as {@link Away} says; Home loads them again when it's back (from the TV's storage). */
    private void letGo(int what) {
        if (what == Away.TRIM_HALF) Img.trimHalf();
        if (what == Away.CACHE || what == Away.ALL) Img.clear();
        if (what == Away.ALL && !started) releasePictures();
    }

    private void releasePictures() {
        if (picturesReleased) return;
        picturesReleased = true;
        pictureGen++;
        if (wall != null) wall.release();
        wallTitle = null;
        Finish.release(); // Crystal draws with the same picture
        wpActive = false;
        wpAsked = false;
        artComing = false; // asked for again when Home is back
        wpToken++; // a wallpaper still loading isn't put up behind the film
        liveWallBitmap = null; // drawn again when Live TV has focus
        skyWallBitmap = null;
        for (ImageView iv : cardArt.keySet()) iv.setImageDrawable(null);
        if (heroLogo != null) heroLogo.setImageDrawable(null); // the title's logo: heroLogoUrl brings it back
        if (detailsSheet != null) detailsSheet.letGo(); // a film's page stays open behind its player
        Img.cancel(this); // pictures still on their way: restorePictures asks again
        Img.clear();
        android.util.Log.i("VesperHome", "Out of sight: pictures handed back");
        // Their memory goes back at the next garbage collection, which a Home sitting idle behind a film may not
        // have for a long time: ask for one now, off the main thread.
        U.IO.execute(() -> Runtime.getRuntime().gc());
    }

    /** True while Home is out of sight with its pictures let go: nothing is loaded for the screen until it's back. */
    private boolean picturesAway() {
        return picturesReleased && (!started || rest != null);
    }

    /**
     * Puts the spotlight title's logo up in place of its name. Only the last one asked for is answered; when there's none to
     * be had, or a black one, which can't be read on Home (1.9.2), the name stays, or comes back.
     */
    private void loadHeroLogo(final String url) {
        final int token = heroToken;
        heroLogoUrl = url; // from the asking on: gone to a player before it's there, restorePictures asks for it again
        logoHigh = heroLogo.getMaxHeight();
        LogoFit.name(this, url, V.dp(V.still(440)), logoHigh, false, Img.Lane.HERO, this, heroLogo, bm -> {
            if (token != heroToken) return;
            heroLogoUrl = url;
            if (picturesAway()) return; // restorePictures puts it up when Home is back
            if (bm != null) heroLogo.setImageBitmap(bm);
            boolean logo = heroLogo.getDrawable() != null;
            heroLogo.setVisibility(logo ? View.VISIBLE : View.GONE);
            heroTitle.setVisibility(logo ? View.GONE : View.VISIBLE);
            if (logoAwaited != null) logoAwaited.run();
            if (bm == null) otherLogo(url);
        });
        if (LogoFit.other(url)) U.MAIN.postDelayed(() -> { if (token == heroToken && url.equals(heroLogoUrl)) otherLogo(url); }, LOGO_LATE_MS);
    }

    /** So long a logo's site has to answer, before TMDB is asked for another one. */
    private static final int LOGO_LATE_MS = 2500;

    /** The title's logo isn't there, is black on the dark, or its site doesn't answer: another one, when TMDB has it (1.10.2). Until then its name in letters. */
    private void otherLogo(String bad) {
        final Object key = heroKey;
        final Nuvio.Item it = titleOf(key);
        if (heroLogo.getDrawable() != null || picturesAway() || !LogoFit.other(bad) || it == null || !FilmPictures.known(it)) return;
        LogoFit.ask(this, it, l -> {
            if (l == null || key.equals(heroKey) && heroLogo.getDrawable() != null) return; // or its own came after all
            it.logo = l;
            if (isTrendKey(key)) storeTrendLogo(it, (String) key, l);
            else if (key.equals(heroKey)) loadHeroLogo(l);
        });
    }

    /** A title's words, still to come up: they wait this long for its logo at most. */
    private Runnable logoAwaited;
    private static final int LOGO_WAIT_MS = 240;

    /** The height the title's logo was last made for. */
    private int logoHigh;
    /** The {@link #heroToken} of the title that's up: another one while it fades out for the next, and then its logo isn't asked for again. */
    private int shownToken;

    /** The title got more or less room: its logo, up or on its way, is made again for that height, or a tall one comes out too light next to a wide one. */
    private void logoAgain() {
        if (heroLogoUrl != null && heroLogo.getMaxHeight() != logoHigh && shownToken == heroToken && !picturesAway()) loadHeroLogo(heroLogoUrl);
    }

    private Online online;

    /** The internet came (back) while Home is up: what it couldn't have is asked for again, and what's there stays. */
    private volatile boolean logoMissed; // a streaming service's: its name stands there instead

    private void backOnline() {
        if (!started || isDestroyed()) return;
        android.util.Log.i("VesperHome", "Back on the internet: what's missing is asked for again");
        backdropFailures.clear();
        artFailed.clear();
        Streaming.SILENCE.heard();
        Addons.again();
        Playlist.again();
        cardsAgain();
        if (searchSheet != null) searchSheet.backOnline();
        if (detailsSheet != null) detailsSheet.backOnline();
        if (artMissed != null && artMissed.equals(lastArt) && !wallpaperMode() && !liveHeroUp() && !ambient && chooser == null) leaveWallpapers(); // the picture in focus, asked for anew
        trendFailAt = 0;
        if (trendInFlight) trendReloadQueued = true;
        else if (needsTrendBatch()) loadTrending();
        if (weatherFails > 0) weatherAt = weatherFails = 0;
        if (weatherInFlight) { // asked while there was nothing: again at once, not after a while
            weatherAt = 0;
            weatherReloadQueued = true;
        }
        else if (weatherDue()) loadWeather();
        if (logoMissed) {
            logoMissed = false;
            refillKeepingFocus(svcRow, () -> {
                fillServices();
                V.unclip(svcRow);
            });
        }
        loadAddonShelf();
        loadForYou();
        if (cwUp != null) { // its pictures, logos and "Because you watched" (one read already on its way asks by itself)
            nuvioQuiet = true;
            readAgain(cwUp);
        }
    }

    /** The big picture that couldn't be had, or only something in its place. */
    private String artMissed;

    /** Cards in their row without a picture ask for it, and so does the title for its logo. */
    private void cardsAgain() {
        for (Map.Entry<ImageView, Object[]> e : new ArrayList<>(cardArt.entrySet())) {
            ImageView iv = e.getKey();
            // cards dropped from their row since then are gone; refilled ones already loaded their own
            if (iv == null || !iv.isAttachedToWindow() || iv.getDrawable() != null || artRests(iv)) continue;
            artAgain(iv, e.getValue());
        }
        if (heroLogo != null && heroLogo.getDrawable() == null && heroLogoUrl != null && shownToken == heroToken) loadHeroLogo(heroLogoUrl); // also one that arrived while Home was away
    }

    private void restorePictures() {
        if (!picturesReleased) return;
        picturesReleased = false;
        android.util.Log.i("VesperHome", "Back on the TV: pictures loaded again");
        if (detailsSheet != null) detailsSheet.picturesBack();
        cardsAgain();
        if (wall == null || wall.hasImage()) return;
        if (wallpaperMode()) {
            showWallpaper(false);
        } else if ("svc:live".equals(heroKey)) {
            showLiveBackdrop();
        } else if (skyDue()) {
            showSky();
        } else if (lastArt != null) {
            filmAgain(true);
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        CrashGuard.homeUp(this, false); // a copy that's gone is never left marked (the guard keeps no closed Home)
        unwatchInputs();
        if (heldBack) return; // nothing was set up, and nothing of Home may run while it's held back
        Screens.clearOnNoneShown(noneShown);
        Img.cancel(this);
        U.MAIN.removeCallbacks(awayCheck);
        U.MAIN.removeCallbacks(wakePicker);
        dropIntro();
        if (screenOnReg) {
            screenOnReg = false;
            try { unregisterReceiver(screenOnRx); } catch (Throwable ignored) {}
        }
        if (searchSheet != null) {
            searchSheet.destroyVoice();
            searchSheet.phoneStop();
        }
        if (Glass.wall() == wall) Glass.setSource(null); // the glass keeps no Home that's gone (and its pictures)
        U.MAIN.removeCallbacks(restoreReload);
        U.MAIN.removeCallbacks(quietAppsLoad);
        U.MAIN.removeCallbacks(nextBackdrop);
        U.MAIN.removeCallbacks(recentWait);
        if (detailsSheet != null) detailsSheet.gone();
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(this); // null for a stray copy
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        LastLists.back(this, true); // the Home button: what was open stays open
        U.MAIN.removeCallbacks(amazonInputs); // Home pressed: no list of inputs over it any more (1.10.1)
        picturesAsked++;
        boolean wakeAsk = intent != null && intent.getBooleanExtra(EXTRA_WAKE_PICKER, false);
        // Home pressed on the welcome lifts it (the remote's Home never reaches its window). Not the helper's wake
        // intent: that's the same TV start, and the welcome asks who's watching when it lifts.
        if (!wakeAsk && introUp()) intro.skip();
        applyIntentExtras(intent);
        // Home pressed while "Who's watching?" is open closes it (keeps the profile), like the other sheets.
        // Not on the wake intent itself: that's the one asking.
        if (!wakeAsk && profileOverlay != null && profileOverlay.isOpen()) profileOverlay.dismiss();
        if (!wakeAsk && whatsNew != null) whatsNew.homeButton(); // an answer; the helper's wake intent isn't one
        if (!wakeAsk) Setup.home(this, intent != null && (intent.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) || intent.hasCategory(Intent.CATEGORY_LAUNCHER))); // and so it is in the setup (1.10)
        if (whatsNew != null) whatsNew.takenOver();
        reopenBentoSleep = false;
        reopenBentoRecents = false;

        if (controlCenter != null && controlCenter.isOpen()) {
            controlCenter.hide(false);
        }
        if (glassMenu != null && glassMenu.isOpen()) glassMenu.dismiss(false);
        if (chooser != null) chooser.leave();
        Streaming.dropOpening();
        // before Details has faded out: a film tapped on your phone just then would open it again, over Home (1.9.2)
        if (searchSheet != null) searchSheet.phoneStop();
        searchUnderDetails = false;
        if (searchSheet != null) searchSheet.gone();
        if (searchSheet != null && searchSheet.isOpen()) {
            homeOverSearch = true;
            searchSheet.dismiss();
        }
        if (detailsSheet != null && detailsSheet.isOpen()) {
            detailsClosedByHome = true;
            lastDetailsFocus = startingPoint(); // Home is Home: not back to the film it was opened from, nor to Search
            lastDetailsRow = null;
            lastDetailsList = null;
            detailsSheet.dismiss();
        }
        if (ambient) exitAmbient(true);
        if (cinemaDock && shelvesOpen) setShelvesOpen(false, false);
        if (cinemaDock) {
            if (infoTop) {
                spotlightExpanded = false;
                if (spotRow != null) spotRow.setVisibility(View.GONE);
            }
            if (dockRow != null && dockRow.getChildCount() > 0) {
                View first = dockRow.getChildAt(0);
                Object tag = first.getTag();
                if (tag instanceof String && ((String) tag).startsWith(DOCK_TAG)) {
                    defaultFocusId = first.getId();
                }
            }
        } else if (infoTop && sportsBtn != null && sportsBtn.isShown()) {
            spotlightExpanded = false;
            if (spotRow != null) spotRow.setVisibility(View.GONE);
            defaultFocusId = sportsBtn.getId();
        }
        focusDefault();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_BENTO_RECENTS) {
            reopenBentoRecents = res == RESULT_OK
                    && data != null
                    && data.getBooleanExtra("return_to_bento", false);

            if (reopenBentoRecents) restoreBentoRecents();
        }
        if (req == REQ_VOICE && res == RESULT_OK && data != null) {
            java.util.ArrayList<String> matches = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty() && searchSheet != null) {
                searchSheet.setVoiceQuery(matches.get(0));
            }
        }
    }

    @Override public void onBackPressed() {
        if (controlCenter != null && controlCenter.handleBack()) return;
        Streaming.dropOpening(); // Back while a film is looked up: it stays here (1.9.2)
        if (whatsNew != null && whatsNew.handleBack()) return;
        if (profileOverlay != null && profileOverlay.handleBack()) return;
        if (glassMenu != null && glassMenu.handleBack()) {
            if (reopenBentoSleep) {
                reopenBentoSleep = false;
                if (controlCenter != null) {
                    U.MAIN.post(() -> controlCenter.show());
                }
            }
            return;
        }
        // Details opens on top of Search (a result, a person), so it closes first and Search stays with its results.
        if (detailsSheet != null && detailsSheet.handleBack()) return;
        if (searchSheet != null && searchSheet.handleBack()) return;
        if (undoHidden()) return;
        if (ambient) { exitAmbient(true); return; }
        if (cinemaDock && shelvesOpen) { setShelvesOpen(false, true); return; }
        View f = getCurrentFocus();
        if (f != null && f != startingPoint()) focusDefault();
        else if (prefs.getInt(U.P_AMBIENT_MIN, 0) > 0) enterAmbient();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        noteInput();
        // The button that skipped the welcome, still held after it has gone: its repeats and release aren't Home's
        if (introKeys.swallow(e.getAction(), e.getKeyCode(), e.getDeviceId(), e.getDownTime())) return true;
        // A key before the welcome's own window has the focus reaches Home: it's the welcome's all the same (it skips
        // it, and moves or opens nothing behind it; RC5-RC6 review). Volume and mute go on.
        if (introUp() && introKeys.take(e.getAction(), e.getKeyCode(), e.getDeviceId(), e.getDownTime())) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) intro.skip();
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) U.MAIN.removeCallbacks(amazonInputs); // you went on (1.10.1)
        if (e.getAction() == KeyEvent.ACTION_UP && isDpad(e.getKeyCode())) dpadDown = false;
        boolean wasHeld = okHeld;
        okHeld = okHeldAfter(okHeld, e.getAction(), e.getKeyCode()); // past the welcome's own: the Spotlight holds a change while OK is down (1.9.0)
        // a press you can see (1.9.1); not behind Ambient, nor when OK puts down an app being moved
        if (okHeld && !wasHeld) pressed = displayedTrendItem;
        else if (wasHeld && !okHeld) U.MAIN.post(() -> { if (!okHeld) pressed = null; });
        if (okHeld != wasHeld) pressDip(okHeld && !ambient && movingPkg == null);
        // A repeat of the Up/Down that's waiting for its rows' layout: that press moves once, when they're laid out
        // (Codex's beta.6 review, F2: each repeat started the wait over, so a held key could stall). Its release, a
        // new press, focus moving and Home stopping still end the wait as before.
        if (columnWait != null && e.getAction() == KeyEvent.ACTION_DOWN
                && Glide.sameHeldPress(e.getRepeatCount(), e.getKeyCode(), e.getDownTime(), columnWaitCode, columnWaitDownTime)) return true;
        if (e.getAction() == KeyEvent.ACTION_DOWN) { firstKeyDone = true; inputVersion++; dropColumnWait(); }
        if (e.getAction() == KeyEvent.ACTION_DOWN && !ambient && lastKeyAt - watchedAt >= NuvioConnect.REST) {
            watchedAt = lastKeyAt;
            U.MAIN.post(() -> watchAccount(true));
        }
        if (undoHide != null && e.getAction() == KeyEvent.ACTION_DOWN && goesOn(e.getKeyCode())) {
            undoOver.run(); // Back is Back again, and the message doesn't say otherwise
            Say.hush(this);
        }
        if (atmosphere != null && e.getAction() == KeyEvent.ACTION_DOWN) {
            int k = e.getKeyCode();
            if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN
                    || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) atmosphere.rest(); // rows scroll
        }
        if (ambient) {
            int press = Ambient.press(e.getAction(), e.getKeyCode(), e.getRepeatCount());
            // Volume, and the music buttons (1.9.0): on to Android, which hands them to the music app; Ambient stays
            if (press == Ambient.GOES_ON) return super.dispatchKeyEvent(e);
            if (press == Ambient.TURNS) {
                int by = e.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
                if (coverUp() && ambientCover.skip(by)) return true; // the song before, or the next one
                if (ambientTurns()) {
                    ambientStep(by);
                    return true;
                }
            }
            if (press != Ambient.EATEN) {
                // OK opens the title on screen (1.7.1), none behind an album cover or at rest; any other button only brings Home back
                final Nuvio.Item open = press == Ambient.OPENS && rest == null && (ambientCover == null || !ambientCover.seen()) ? wallTitle : null;
                exitAmbient(true);
                swallowUp = true;
                if (open != null) openFromAmbient(open);
            }
            return true;
        }
        if (chooser != null) {
            if (!chooser.key(e.getAction(), e.getKeyCode(), e.getRepeatCount(), SystemClock.uptimeMillis())) return super.dispatchKeyEvent(e);
            if (chooser == null) swallowUp = true; // that button ended it
            return true;
        }
        // The button that ended Ambient, still held: its repeats aren't Home's, nor the page's it opened
        if (swallowUp && e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() > 0) return true;
            swallowUp = false; // a new press: that button's release never came here
        }
        if (U.isNetflixButton(e)) return true; // see U.isNetflixButton
        if (e.getAction() == KeyEvent.ACTION_DOWN && isDpad(e.getKeyCode())) {
            long now = android.os.SystemClock.uptimeMillis();
            lastDpadRun = Glide.repeating(e.getRepeatCount(), lastDpadAt == 0 ? -1 : now - lastDpadAt);
            lastDpadAt = now;
            dpadDown = true;
        }
        if (swallowUp && e.getAction() == KeyEvent.ACTION_UP) { swallowUp = false; return true; }
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (wall != null) wall.pause();
            U.MAIN.removeCallbacks(resumeWall);
            U.MAIN.postDelayed(resumeWall, 1500);
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (sheetOpen()) return super.dispatchKeyEvent(e);
            int code = e.getKeyCode();
            if (isDpad(code)) navigated = true;
            if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) {
                clickFrom = getCurrentFocus();
                clickSound = code == KeyEvent.KEYCODE_DPAD_UP ? android.view.SoundEffectConstants.NAVIGATION_UP : android.view.SoundEffectConstants.NAVIGATION_DOWN;
                U.MAIN.removeCallbacks(click);
                U.MAIN.post(click);
            }
            View f = getCurrentFocus();
            if (f != null && f == focusPark && !shelvesOpen) {
                // Only between a shelf's refill and the card taking focus back, so practically never: Home's starting
                // point rather than whatever lies nearest the screen's corner
                View d = startingPoint();
                if (d == null || !takeFocus(d)) focusPark.setFocusable(false);
                return true;
            }
            if (movingPkg != null && dockMoveKey(code, f)) return true;
            // Sports Hub navigation.
            if (f == sportsBtn && sportsBtn != null && sportsBtn.isShown()) {
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    takePill();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_LEFT && !infoTop) return true;
                if (code == KeyEvent.KEYCODE_DPAD_LEFT && infoTop && spotReady()) {
                    spotlightExpanded = true;
                    spotRow.setVisibility(View.VISIBLE);
                    spotBtn.requestFocus();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && !infoTop && spotReady()) {
                    spotRow.setVisibility(View.VISIBLE);
                    spotBtn.requestFocus();
                    return true;
                }
            }
            // Left from clock returns to Sports Hub.
            if (code == KeyEvent.KEYCODE_DPAD_LEFT
                    && f == songCap && sportsBtn != null && sportsBtn.isShown()) {
                sportsBtn.requestFocus();
                return true;
            }
            // The pill at the top left (1.9.1): Left at the bar's left end reaches it; Left and Up stay on it
            if (songCap != null && f != null && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
                    || code == KeyEvent.KEYCODE_DPAD_UP)) {
                int to = TopPill.key(code == KeyEvent.KEYCODE_DPAD_LEFT, code == KeyEvent.KEYCODE_DPAD_RIGHT,
                        code == KeyEvent.KEYCODE_DPAD_UP, f == songCap, f == sleepChip, f == barFirst(), sleepShown());
                if (to != TopPill.AS_BEFORE) {
                    pillKey(to);
                    return true;
                }
            }
            // A shelf ends at its first and last card. Left/Right there used to leak out of the row (Right on the
            // last For you card landed on the Settings gear); now focus stays and the card nudges.
            if ((code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) && isShelfCard(f)) {
                boolean right = code == KeyEvent.KEYCODE_DPAD_RIGHT;
                if (f == rowEnd((ViewGroup) f.getParent(), !right)) {
                    nudge(f, right);
                    return true;
                }
            }
            // Classic: top bar goes down to the first visible shelf.
            if (infoTop && !cinemaDock
                    && code == KeyEvent.KEYCODE_DPAD_DOWN
                    && f != null && f != sportsBtn
                    && topBarBtns.contains(f)) {
                View target = firstShelfItem();
                if (target != null && target.isShown()
                        && target.requestFocus()) {
                    return true;
                }
            }

            // Deterministic Top-Bar <-> Spotlight / Shelves D-pad routing
            if (code == KeyEvent.KEYCODE_DPAD_DOWN && f != null && f != sportsBtn && topBarBtns.contains(f) && (!infoTop || cinemaDock)) {
                if (cinemaDock && shelvesOpen) {
                    View target = firstShelfItem();
                    if (target != null) { target.requestFocus(); return true; }
                } else if (cinemaDock && !shelvesOpen) {
                    View target = dockEnd(true);
                    if (target != null && target.requestFocus()) return true;
                } else if (spotReady()) {
                    spotRow.setVisibility(View.VISIBLE);
                    spotBtn.requestFocus();
                    return true;
                }
            }
            // Up from More info: the clock right above it (24 Dec; it was Search, now to the right of the clock)
            if (f == spotBtn && sportsBtn != null && sportsBtn.isShown() && ((infoTop && code == KeyEvent.KEYCODE_DPAD_RIGHT) || (!infoTop && code == KeyEvent.KEYCODE_DPAD_UP))) {
                sportsBtn.requestFocus();
                return true;
            }
            if (cinemaDock) {
                if (!shelvesOpen) {
                    if (code == KeyEvent.KEYCODE_DPAD_DOWN && !infoTop && f == spotBtn && dockRow != null && dockRow.getChildCount() > 0) {
                        dockRow.getChildAt(0).requestFocus();
                        return true;
                    }
                    if (f != null && f.getParent() == dockRow) {
                        // The dock ends at its first and last tile: Left/Right there would leak up to More info or Search.
                        if (code == KeyEvent.KEYCODE_DPAD_LEFT && f == dockEnd(true)
                                && !infoTop && spotReady() && spotBtn != null) {
                            spotRow.setVisibility(View.VISIBLE);
                            spotBtn.requestFocus();
                            return true;
                        }
                        if ((code == KeyEvent.KEYCODE_DPAD_LEFT && f == dockEnd(true))
                                || (code == KeyEvent.KEYCODE_DPAD_RIGHT && f == dockEnd(false))) {
                            nudge(f, code == KeyEvent.KEYCODE_DPAD_RIGHT);
                            return true;
                        }
                        if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                            setShelvesOpen(true, true);
                            return true;
                        }
                        if (code == KeyEvent.KEYCODE_DPAD_UP && (sportsBtn == null || !sportsBtn.isShown())
                                && spotReady() && spotBtn != null) {
                            spotRow.setVisibility(View.VISIBLE);
                            spotBtn.requestFocus();
                            return true;
                        }
                        if (code == KeyEvent.KEYCODE_DPAD_UP && f == dockEnd(true)
                                && !infoTop && spotReady() && spotBtn != null) {
                            spotRow.setVisibility(View.VISIBLE);
                            spotBtn.requestFocus();
                            return true;
                        }
                        if (code == KeyEvent.KEYCODE_DPAD_UP && sportsBtn != null && sportsBtn.isShown()) {
                            spotlightExpanded = false;
                            if (spotRow != null && infoTop) spotRow.setVisibility(View.GONE);
                            sportsBtn.requestFocus();
                            return true;
                        }
                    }
                } else if (allShelves ? stackKey(code, f) : shelfKey(code, f)) {
                    return true;
                }
            } else if (code == KeyEvent.KEYCODE_DPAD_UP && spotReady()) {
                if (f != null && f.getParent() == classicTopRow()) {
                    if (infoTop && sportsBtn != null && sportsBtn.isShown()) {
                        spotlightExpanded = false;
                        spotRow.setVisibility(View.GONE);
                        sportsBtn.requestFocus();
                    } else {
                        spotRow.setVisibility(View.VISIBLE);
                        spotBtn.requestFocus();
                    }
                    return true;
                }
            }
            if ((code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) && isShelfCard(f)) {
                columnWaitCode = code; // the press a wait for the layout belongs to
                columnWaitDownTime = e.getDownTime();
                if (moveByColumn(f, code == KeyEvent.KEYCODE_DPAD_DOWN, 0)) return true;
            }
            clickFrom = null; // Android moves it, and clicks
        }
        return super.dispatchKeyEvent(e);
    }

    /** The TV's own click (when it's on there) for an Up or Down that Home moves itself; Android does it for the others. */
    private final Runnable click = this::clicked;
    private View clickFrom;
    private int clickSound;

    private void clicked() {
        View now = getCurrentFocus();
        if (clickFrom != null && now != null && now != clickFrom) now.playSoundEffect(clickSound);
        clickFrom = null;
    }

    private static boolean isDpad(int k) {
        return k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN
                || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT;
    }

    /**
     * Up or Down from a shelf card: to the row above or below on screen, onto the card under this one (by where its
     * middle is), not wherever Android's search lands after a row has scrolled. False when there's no such row
     * (the usual routes, to the spotlight or the dock, take over). {@code waited}: frames this move has already
     * waited for a layout ({@link #waitForColumn}); a key starts at 0.
     */
    private boolean moveByColumn(final View f, final boolean down, int waited) {
        List<LinearLayout> rows = new ArrayList<>();
        for (LinearLayout r : cardRows()) if (r.getChildCount() > 0 && r.isShown()) rows.add(r);
        int current = rows.indexOf((LinearLayout) f.getParent());
        if (current < 0) return false;
        int[] tops = new int[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).getLocationInWindow(locA);
            tops[i] = locA[1];
        }
        // all the dock's shelves at once: in their own order, as a row that's just coming on screen has no place yet (1.9.2)
        int next = !allShelves ? Glide.nextRow(tops, current, down) : down ? current + 1 : current - 1;
        if (next < 0 || next >= rows.size()) return false;
        LinearLayout row = rows.get(next);
        List<View> cards = new ArrayList<>();
        for (int i = 0; i < row.getChildCount(); i++) {
            View c = row.getChildAt(i);
            if (c.isFocusable() && c.getVisibility() == View.VISIBLE) cards.add(c);
        }
        if (cards.isEmpty()) return false;
        LinearLayout from = rows.get(current);
        if (waited < Glide.LAYOUT_WAITS
                && Glide.awaitLayout(from.isLayoutRequested() || row.isLayoutRequested(), f.getWidth(), widthsOf(cards))) {
            // A row was just refilled and isn't laid out yet: its new cards sit 0 wide at the row's start, so the card
            // you're on (Codex's beta.4 review) or the ones under it (beta.3) would count as the first column.
            waitForColumn(f, down, waited + 1);
            return true;
        }
        int[] lefts = new int[cards.size()], rights = new int[cards.size()];
        for (int i = 0; i < cards.size(); i++) {
            View c = cards.get(i);
            c.getLocationInWindow(locA);
            // where the card sits, or will in a moment (its row slides), without its own zoom
            lefts[i] = Math.round(locA[0] + AnchoredRow.ahead(c) + (c.getScaleX() - 1f) * c.getPivotX());
            rights[i] = lefts[i] + c.getWidth();
        }
        f.getLocationInWindow(locB);
        locB[0] += AnchoredRow.ahead(f);
        int centre = Glide.centreOf(locB[0], f.getWidth(), f.getScaleX());
        int pick = Glide.column(lefts, rights, centre);
        int fromLeft = Math.round(locB[0] + (f.getScaleX() - 1f) * f.getPivotX()); // without its zoom, as the cards above
        int under = Glide.firstUnder(lefts, rights, fromLeft, fromLeft + f.getWidth()); // GitHub #14
        if (under >= 0) pick = under;
        return pick >= 0 && cards.get(pick).requestFocus();
    }

    /** An Up/Down waiting for its rows' layout ({@link #waitForColumn}): one at a time. */
    private ViewTreeObserver.OnPreDrawListener columnWait;
    private ViewTreeObserver columnWaitTree;
    /** The key and press (its down time) the waiting move came from: its repeats wait with it ({@link Glide#sameHeldPress}). */
    private int columnWaitCode;
    private long columnWaitDownTime;

    /**
     * Makes the move just before the next frame is drawn: by then the layout has run and the row's scroll is back
     * (a posted retry could still run before the layout, Codex's beta.4 review). It goes only if no other key came
     * first and the card still has the focus on a Home in front; a newer key or Home stopping drops it.
     */
    private void waitForColumn(final View f, final boolean down, final int waited) {
        dropColumnWait();
        final int at = inputVersion;
        final ViewTreeObserver tree = f.getViewTreeObserver();
        if (!tree.isAlive()) return;
        columnWait = new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                dropColumnWait();
                if (inputVersion == at && started && f.isAttachedToWindow() && f.isFocused()) moveByColumn(f, down, waited);
                return true;
            }
        };
        columnWaitTree = tree;
        tree.addOnPreDrawListener(columnWait);
        f.invalidate(); // a frame to wait for, even if nothing else asked for one
    }

    private void dropColumnWait() {
        if (columnWait != null && columnWaitTree != null && columnWaitTree.isAlive()) columnWaitTree.removeOnPreDrawListener(columnWait);
        columnWait = null;
        columnWaitTree = null;
    }

    private static int[] widthsOf(List<View> cards) {
        int[] w = new int[cards.size()];
        for (int i = 0; i < w.length; i++) w[i] = cards.get(i).getWidth();
        return w;
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if (Profiles.isSwapping()) return;
        // A restore from the phone changes nearly every key at once, and Android hands them to Home one by one
        // afterwards. The first one queues a single full reload; the rest wait for it instead of each rebuilding
        // a part of Home.
        if (restoreReloadQueued) return;
        if (shownRestoreGen != Backup.restoreGeneration()) {
            restoreReloadQueued = true;
            U.MAIN.post(restoreReload);
            return;
        }
        // pin_ flags only mirror the saved dock order (U.P_DOCK_ORDER redraws the dock once).
        if (key == null || key.startsWith("last_") || key.startsWith("count_") || key.startsWith("pin_")) return;
        if (U.P_PROFILE_REV.equals(key)) {
            handleProfileChange(true);
            return;
        }
        if (U.P_CW_OWNERS.equals(key)) {
            nuvioSig = null;
            loadNuvio();
            return;
        }
        if ("edge".equals(key) || V.P_SIZE.equals(key) || Finish.P_KIND.equals(key) || "theme".equals(key) || "art_colours".equals(key)
                || U.P_ONE_SHELF.equals(key) || U.P_LIST_SHELVES.equals(key) || U.P_SHELF_ORDER.equals(key) || U.P_APPS_PLACE.equals(key)
                || U.P_MINIMAL.equals(key) || U.P_MINIMAL_INFO_TOP.equals(key) || "hide_sportshub".equals(key)
                || U.P_APPS_FIRST.equals(key) || U.P_CINEMA_DOCK.equals(key) || U.P_HDMI_BUTTON.equals(key)) {
            V.loadTheme(this);
            build(true);
            if (started) startBackground();
            fillRows();
        } else if (U.P_DOCK_SHAPE.equals(key)) {
            fillDock(); // chosen in Settings, over Home (1.9.2)
        } else if (U.P_SPORTS_SCORES.equals(key)) {
            loadSportsScore();
        } else if (U.P_SONG_TOP.equals(key)) {
            songWatch(); // chosen in Settings, over Home (1.9.0)
        } else if (U.P_BRIGHT_SVC.equals(key)) {
            setShadeLevel(1f);
        } else if ("weather".equals(key) || U.P_WX_REV.equals(key)) {
            weatherAt = 0;
            weatherOkAt = 0;
            weatherFails = 0;
            if (weatherInFlight) weatherReloadQueued = true;
            else loadWeather();
        } else if (U.P_TEMP_F.equals(key)) {
            if (prefs.getBoolean("weather", true) && Weather.known(prefs)) {
                showWeather(prefs.getInt("wx_code", 0), prefs.getBoolean("wx_day", true), prefs.getInt("wx_temp", 0));
            }
        } else if (U.P_ATMOSPHERE.equals(key)) {
            updateAtmosphere();
        } else if (U.P_POSTER_LABELS.equals(key) || U.P_SEE_ALL_FIRST.equals(key)) {
            fillWatchlist();
            if (wlRow != null) V.unclip(wlRow);
        } else if (U.P_HERO_SECS.equals(key)) {
            spotArm(true); // a new speed starts a new countdown
        } else if ("evening".equals(key)) {
            updateEvening(true);
        } else if (Sleep.P_AT.equals(key)) {
            updateSleepChip();
        } else if (U.P_CLOCK_24H.equals(key)) {
            updateClock();
            updateSleepChip();
        } else if (U.P_CLOCK_DATE.equals(key)) {
            updateClock(); // the date in the pill, or not (1.9.1)
        } else if (U.P_TMDB_LANG.equals(key) || U.P_TMDB_REGION.equals(key) || U.P_TMDB_REGION2.equals(key)
                || (Weather.P_CC.equals(key) && prefs.getString(U.P_TMDB_REGION, "").isEmpty())) {
            // The weather location's country changes what "Auto" region means.
            Streaming.clearMemCache();
            trendLogos.clear();
            trendIdx = 0;
            trendBatch = -1;
            trendFailAt = 0;
            if (trendInFlight) trendReloadQueued = true;
            else loadTrending();
            if (U.P_TMDB_LANG.equals(key)) loadForYou();
            fillRows();
        } else if (U.P_FY_ON.equals(key)) {
            if (!prefs.getBoolean(U.P_FY_ON, true)) {
                fyItems.clear();
                fyPending = null;
                fyKeys = null;
                fillWatchlist();
                if (wlRow != null) V.unclip(wlRow);
            } else {
                loadForYou();
            }
        } else if (U.P_FY_HIDDEN.equals(key)) {
            loadForYou();
        } else if (U.P_PLAYER_PKG.equals(key)) {
            U.clearNuvioCache();
            showPlayerName();
            nuvioSig = null;
            loadNuvio(); // whose titles come first, and where they open, goes by your player
        } else if (Opened.PREF_KEY.equals(key) || U.P_OPENED.equals(key)) {
            openedChanged();
        } else if (U.P_CW_HIDDEN.equals(key)) {
            nuvioSig = null;
            loadNuvio();
        } else if (U.P_SPOT_REFRESH.equals(key)) {
            trendFailAt = 0;
            U.MAIN.removeCallbacks(staggerTrend);
            U.MAIN.postDelayed(staggerTrend, 800);
        } else if (U.P_SPOT_TYPE.equals(key) || U.P_SPOT_MIN_RATING.equals(key) || U.P_SPOT_MIX_FY.equals(key)) {
            trendIdx = 0;
            trendBatch = -1;
            trendFailAt = 0;
            if (trendInFlight) trendReloadQueued = true;
            else loadTrending();
        } else if (U.P_SPOT_SOURCE.equals(key)) {
            trendIdx = 0;
            trendBatch = -1;
            trendFailAt = 0;
            spotOwn = false;
            spotList = null;
            if (SpotSource.isAddonList(SpotSource.of(prefs))) loadAddonShelf(); // the titles up now stay until it's read
            else loadTrending();
        } else if (U.P_GAMES.equals(key)) {
            loadGames(); // switched on or off in Settings (1.9.3)
        } else if (U.P_FILL_OFF.equals(key)) {
            loadNuvio(); // apps turned on or off under Apps that fill in (1.7.0): Continue watching follows
        } else if (U.P_HERO_FILL.equals(key) || "tmdb_key".equals(key) || U.P_NUVIO_PKG.equals(key)) {
            if (U.P_NUVIO_PKG.equals(key)) { U.clearNuvioCache(); showPlayerName(); }
            trendBatch = -1;
            trendFailAt = 0;
            loadNuvio();
            if (trendInFlight) trendReloadQueued = true;
            else loadTrending();
            if ("tmdb_key".equals(key)) {
                Streaming.clearMemCache(); // a service page asked without a key (or with the old one) is asked again
                loadForYou();
            }
            fillRows();
        } else if (Watchlist.PREF_KEY.equals(key)) {
            watchlistChanged();
        } else if (U.P_DOCK_ORDER.equals(key)) {
            if (cinemaDock) fillApps(); // the dock keeps its own focus
            else refillKeepingFocus(appsRow, this::fillApps);
            // Pinned from an app Home hasn't read yet (All apps knew it): read the apps again, on boxes whose change
            // record never says an app came (Codex's beta.6 review, F4). Only for an app that's really installed.
            if (Apps.namesUnknown(prefs.getString(U.P_DOCK_ORDER, null), appPkgs(), this::installed)) {
                forgetPlayer();
                U.MAIN.removeCallbacks(quietAppsLoad);
                U.MAIN.postDelayed(quietAppsLoad, APPS_SETTLE_MS);
            }
        } else if (Wallpapers.P_MODE.equals(key) || Wallpapers.P_REV.equals(key)) {
            wallpapersChanged();
        } else if (Addons.P_SHELF.equals(key) || Addons.P_REV.equals(key)) {
            loadAddonShelf(); // lists picked or dropped in Settings, or an add-on added, reloaded or removed
        } else if (Folders.P_FILE.equals(key)) {
            loadCollections(); // a file added or taken away on the phone page (1.9.2)
        } else if (U.P_LIVE_HOME.equals(key)) {
            liveHomeChanged();
        } else if (U.P_LIVE_OPENS.equals(key)) {
            liveOpensChanged();
        } else if (U.P_ICON_REV.equals(key)) {
            loadApps();
            refreshSettingsButtonIcon();
        } else if (key.startsWith("cat_") || key.startsWith("hide_")) {
            loadApps();
        } else if (key.startsWith("svc_hide_") || key.startsWith("svc_pin_") || U.P_SERVICES.equals(key)) {
            refillKeepingFocus(svcRow, () -> {
                fillServices();
                V.unclip(svcRow);
            });
        } else if (U.P_WHOLE_CARDS.equals(key)) {
            for (LinearLayout r : cardRows()) ((AnchoredRow) r.getParent()).wholeCards(prefs.getBoolean(U.P_WHOLE_CARDS, false), V.px(EDGE));
        } else if (U.P_REDUCED_MOTION.equals(key)) {
            applyReducedMotion();
        }
    }

    private void applyIntentExtras(Intent i) {
        if (i == null) return;
        // Secrets and setup values are handled only by the DUMP-protected ConfigReceiver.
        if (i.getBooleanExtra(EXTRA_ALL_APPS, false)) {
            i.removeExtra(EXTRA_ALL_APPS); // once: not again when Home is recreated with this intent
            startActivity(new Intent(this, AllAppsActivity.class));
        }
        recentAskAt = i.getBooleanExtra(EXTRA_RECENT, false) ? Math.max(1L, SystemClock.elapsedRealtime()) : 0;
        if (recentAskAt != 0) {
            i.removeExtra(EXTRA_RECENT);
            recentFrom = i.getStringExtra(EXTRA_FROM);
            U.MAIN.removeCallbacks(recentWait);
            U.MAIN.post(recentWait);
        }
        if (i.getBooleanExtra(EXTRA_WAKE_PICKER, false)) {
            i.removeExtra(EXTRA_WAKE_PICKER);
            wakeAt = introAt = Math.max(1L, SystemClock.elapsedRealtime()); // shown from onResume, which follows
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_MIC_PERM) {
            if (results != null && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                startVoiceSearch();
            } else {
                Say.show(this, Tr.s(R.string.hm_mic_needed), Toast.LENGTH_LONG);
            }
        }
    }

    // ================================================================== build

    private void build() { build(false); }

    /**
     * Builds Home. restyle: a theme or layout setting changed. Then the backdrop (artwork, shade and weather
     * layer) stays as it is and the hero keeps its title, so the change shows no empty frame and no greeting.
     */
    private void build(boolean restyle) {
        U.initScreen(this); // the interface size may have changed
        V.init(this);
        EDGE = V.edge(this);
        stopLivePreview();
        final boolean keep = restyle && !ambient && wall != null && wall.hasImage()
                && shade != null && heroScrim != null && topScrim != null && atmosphere != null;
        if (chooser != null) chooser.leave(); // before anything it stands on goes
        if (detailsSheet != null) detailsSheet.leave(); // the same: it has Home's picture at rest
        final HeroState replay = keep ? lastHero : null;
        // A rebuild (another profile, a restore, a setting changed from the phone) ends What's new (1.9.1), first of
        // all: the highlight goes back to where it was, so the new Home finds it there. Not answered yet: offered again.
        if (whatsNew != null) whatsNew.takenOver();
        whatsNew = null;
        if (!whatsNewChecked) {
            U.MAIN.removeCallbacks(whatsNewCheck);
            U.MAIN.postDelayed(whatsNewCheck, 1200);
        }
        // Settings is opened from the gear: after a restyle, focus goes back to the same top-bar button
        // (not to More info, which would start the spotlight turning behind the Settings panel).
        final int barFocus = restyle ? topBarBtns.indexOf(getCurrentFocus()) : -1;
        if (keep) {
            for (int i = root.getChildCount() - 1; i >= 0; i--) {
                View c = root.getChildAt(i);
                if (c != wall && c != shade && c != heroScrim && c != topScrim && c != atmosphere) root.removeViewAt(i);
            }
        } else {
            root.removeAllViews();
            root.setBackgroundColor(V.BG);
            wall = null;
            liveSetRaw = null; // no picture yet: the theme's colour, as everywhere on Home
            wallTitle = null;
            shadeLevel = 1f;
            tone = Tone.NONE;
        }
        heroKey = null;
        displayedHeroKey = null;
        displayedTrendItem = null;
        ambient = ambientUp = false;
        rest = null; // it went with the rest of the old Home
        if (started) picturesReleased = false; // let go for it; the new Home loads its own
        behindFolder++;
        Rest.WATCH.end(this, SystemClock.elapsedRealtime(), true);
        ambientArtToken++;
        ambientPictures.stop(); // a rebuild ends Ambient: a film's picture on its way, or standing in for a late one, too (1.9.0)
        if (ambientCover != null) ambientCover.stop(0); // and the music is let go of (1.9.4)
        ambientArtShown = false;
        U.MAIN.removeCallbacks(ambientArtTick);
        U.MAIN.removeCallbacks(ambientShiftTick);
        V.artAccent = null;

        if (!keep) {
            wall = new HeroWall(this);
            wall.setDriftMs(24000);
            root.addView(wall, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        }
        Glass.setSource(wall);
        if (!keep) wpActive = false;
        // a new backdrop, or a profile switch to one who picked their wallpapers
        if (wallpaperMode() && !wpActive) showWallpaper(false);
        liveVideo = null;
        livePlaying = false;
        updateEvening(false);
        reducedMotion = Motion.reduced(this);
        wall.setDriftOff(reducedMotion);

        if (!keep) {
            shade = new Shade(this);
            root.addView(shade, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            shade.set(V.BG, null);

            // Localized soft scrim behind hero text when brighter service backdrops are active
            // (baked with soft top and right edges: a plain gradient box drew straight lines across bright art)
            ImageView scrim = new ImageView(this);
            scrim.setScaleType(ImageView.ScaleType.FIT_XY);
            scrim.setImageBitmap(Bitmap.createBitmap(Tone.scrimPixels(Tone.SCRIM_PX_W, Tone.SCRIM_PX_H, 0x0A0C10),
                    Tone.SCRIM_PX_W, Tone.SCRIM_PX_H, Bitmap.Config.ARGB_8888));
            heroScrim = scrim;
            heroScrim.setAlpha(0f);
            root.addView(heroScrim, scrimPlace());
            // ... and behind the clock and buttons when the top of the picture is bright (snow, a white sky)
            topScrim = new View(this);
            topScrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[] {0x8C0A0C10, 0x400A0C10, 0x000A0C10}));
            topScrim.setAlpha(0f);
            root.addView(topScrim, U.flp(U.MATCH, V.dp(130), Gravity.TOP));

            // 30fps Canvas ambient weather & seasonal Atmosphere layer (behind UI pills & text)
            atmosphere = new AtmosphereView(this);
            atmosphere.setLowRam(U.lowRam(this));
            root.addView(atmosphere, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        }

        if (keep) { // kept from before: they follow a new interface size too
            heroScrim.setLayoutParams(scrimPlace());
            topScrim.setLayoutParams(U.flp(U.MATCH, V.dp(130), Gravity.TOP));
        }

        ui = new FrameLayout(this);
        if (settingsOver) ui.setAlpha(0f); // rebuilt behind Settings (a theme or layout change): stays out of its way
        root.addView(ui, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        // Clear over the top half, then darkening under the hero and shelves so their text stays readable.
        shelvesScrim = new View(this);
        // From the title's height down: a long title ends past the left shade, and reads on a white picture too (3:1)
        shelvesScrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x0006080C, 0x0006080C, 0x0006080C, 0x6E06080C, 0x8006080C, 0x9406080C}));
        shelvesScrim.setAlpha(0f);
        ui.addView(shelvesScrim, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        Finish.under(shade, heroScrim, topScrim, shelvesScrim);
        Glass.clearHosts(this); // Home's old views only: Settings over Home keeps its own
        cinemaDock = prefs.getBoolean(U.P_CINEMA_DOCK, true); // first: the clock's place in the bar depends on it (1.10)
        minimal = prefs.getBoolean(U.P_MINIMAL, false); // before the rows and the hero are made
        infoTop = !prefs.getBoolean("hide_sportshub", false) && minimal && prefs.getBoolean(U.P_MINIMAL_INFO_TOP, false);
        titleHigh = false;
        titleRoom = 0;
        barAsks.clear(); // what the old bar still asked for
        barListens = null;
        barWaits = 0;
        if (keep) setTextShade(tone); // nothing up there now: the dock doesn't keep the shade of Classic's high title
        buildTopBar();

        buildAmbientOverlay();
        showSong(); // a rebuilt Home keeps the song that's playing (1.9.0)

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        ui.addView(col, U.flp(U.MATCH, cinemaDock ? U.WRAP : U.MATCH, Gravity.BOTTOM, 0, 0, 0, 0));
        // over the shelves: one ring that follows focus from card to card (1.6.0)
        focusRing = new FocusRing(this);
        ui.addView(focusRing, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        focusLight = new FocusLight(this);
        ui.addView(new FocusLight.Frame(this, focusLight), new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        // 1 x 1 and empty: Android 9+ won't focus a view with no size, and nothing about it is ever drawn
        focusPark = new View(this);
        focusPark.setFocusable(false);
        focusPark.setOnFocusChangeListener((v, has) -> { if (!has) v.setFocusable(false); });
        ui.addView(focusPark, U.flp(1, 1, Gravity.TOP | Gravity.START));
        col.setPadding(0, 0, 0, V.px(22 + (EDGE - 48) / 2));
        allShelves = cinemaDock && !prefs.getBoolean(U.P_ONE_SHELF, true);
        ownShelves = cinemaDock && !allShelves && prefs.getBoolean(U.P_LIST_SHELVES, false);
        ownRows = allShelves && prefs.getBoolean(U.P_LIST_SHELVES, false);
        // Classic: the column stops below the bar (beside it over four rows, placeTitle), and the hero gets what the rows leave (FitHero)
        if (!cinemaDock) ((FrameLayout.LayoutParams) col.getLayoutParams()).topMargin = classicTop();
        classicFull = classicThree = false;
        classicStack = -1;
        classicMidGap = null; cwTail = null; wlTail = null; svcTail = null;
        buildHero(col);
        shelvesOpen = false;
        stage.close();
        stage.order(prefs.getInt(U.P_SHELF_ORDER, 0));
        stage.lists(new ArrayList<>(), new ArrayList<>()); // the ones of before the switch went off: Down stopped at each (1.9.2)
        cwHas = false; wlHas = false; coHas = false;
        collections = cinemaDock ? kept.shown : kept.inClassic;
        coRows.clear();
        listRows.clear();
        stackTop = null;
        // the old Home's icons go with it: fillDock and Classic's row set the new ones
        if (starAnim != null) starAnim.cancel();
        if (liveAnim != null) liveAnim.cancel();
        starAnim = liveAnim = null;
        allStar = liveSet = classicStar = null;
        classicAll = liveFocusView = null;
        dockArea = null; dockRow = null; shelvesBox = null; shelfCue = null; dockCaption = null; dockPillView = null; dockSnow = null; heroGap = null;
        if (cinemaDock) {
            heroGap = space(18);
            col.addView(heroGap);
            buildCinemaDock(col);
        } else {
            heroGap = space(18);
            col.addView(heroGap);
            buildShelves(col);
        }
        closeRows();
        V.unclip(root);
        detailsSheet = new DetailsSheet(this, root, new DetailsSheet.Behind() {
            @Override public HeroWall wall() { return wall; }
            @Override public int dark() { return shadeDark(); }
            @Override public View shade() { return shade; }
            @Override public View name(Nuvio.Item it) { return nameUp(it); }
        }, () -> {
            // Opened from Search and closed with Back: return to the search results, not to Home.
            boolean backToSearch = searchUnderDetails && searchSheet != null && detailsSheet != null && detailsSheet.closedByBack();
            searchUnderDetails = false;
            if (backToSearch) {
                lastDetailsFocus = null;
                lastDetailsRow = null;
                searchSheet.reopen();
                updateAtmospherePause();
                return;
            }
            if (searchSheet != null) searchSheet.phoneStop(); // Search under it has closed with it
            updateAtmospherePause();
            boolean restoreSpotlight = detailsFromSpotlight && !detailsClosedByHome
                    && detailsSheet != null && detailsSheet.closedByBack();
            boolean closedByHome = detailsClosedByHome;
            detailsFromSpotlight = false;
            detailsClosedByHome = false;
            if (restoreSpotlight && spotRow != null && spotBtn != null) {
                spotlightExpanded = true;
                spotRow.setVisibility(View.VISIBLE);
            }
            View target = restoreSpotlight ? spotBtn : detailsReturnTarget();
            lastDetailsFocus = null;
            lastDetailsRow = null;
            if (!closedByHome && target != null) target.post(target::requestFocus);
        });
        if (searchSheet != null) { // the one replaced lets go of its speech recognizer, and of the phone
            searchSheet.destroyVoice();
            searchSheet.phoneStop();
        }
        searchUnderDetails = false; // nor is it under the new Details (1.9.2)
        searchSheet = new SearchSheet(this, root, new SearchSheet.Callbacks() {
            @Override public List<Apps.App> installedApps() { return apps; }
            @Override public void onVoiceRequest() { startVoiceSearch(); }
            @Override public void onOpenTitle(Nuvio.Item item) {
                if (detailsSheet.isOpen()) detailsSheet.show(item); // the next one from your phone (1.9.2): the way back stays
                else openDetails(item, true);
                searchUnderDetails = true;
            }
            @Override public void onPhone() {
                noteInput();
                if (ambient) exitAmbient(true);
            }
            @Override public void onOpenPerson(long id, String name, String photoUrl, String role) {
                fromSearch();
                if (detailsSheet != null) detailsSheet.showPerson(id, name, photoUrl, role);
                searchUnderDetails = true;
                updateAtmospherePause();
            }
            @Override public void onDismiss() {
                updateAtmospherePause();
                if (homeOverSearch) { // the Home button: its own starting point keeps the highlight
                    homeOverSearch = false;
                    return;
                }
                View target = searchBtn != null ? searchBtn : spotBtn;
                if (target != null) target.post(target::requestFocus);
            }
        });
        glassMenu = new GlassMenu(this, root, this::menuChanged);
        glassMenu.near = new GlassMenu.Near() { // next to what you hold (1.9.2)
            @Override public boolean now() { return !livePlaying; }
            @Override public float corner(View item) {
                Float own = lightPlaces.get(item);
                return own == null ? V.dpf(14) : own; // the shelves' gliding ring has 14
            }
            @Override public float ring() { return V.ring(); }
            @Override public int pad(View item) {
                Float own = lightPlaces.get(item);
                return own != null && own < 0 || item.getParent() == cwRow ? 0 : V.dp(CARD_PAD); // a button is its own edge
            }
            @Override public boolean rightSide(View item) { return item == songCap && !cinemaDock; } // Classic's clock grows to the left
        };
        profileOverlay = new ProfileOverlay(this, root, new ProfileOverlay.Listener() {
            @Override public void onSelected(Profiles.Profile profile, boolean changed) {
                updateAtmospherePause();
                U.MAIN.postDelayed(whatsNewCheck, 600); // "What's new" waited for the picker
                if (changed) handleProfileChange(true);
                // A new profile's Home starts on the spotlight too. After a switch, build() gave focus back to the
                // top-bar button Android picked when the picker closed, so the first Down only reached More info.
                focusDefault();
            }
            @Override public void onManage() {
                updateAtmospherePause();
                Intent i = new Intent(HomeActivity.this, SettingsActivity.class);
                i.putExtra(SettingsActivity.EXTRA_PAGE, "profiles");
                openSettings(i);
            }
            @Override public void onAdd() {
                updateAtmospherePause();
                Intent i = new Intent(HomeActivity.this, SettingsActivity.class);
                i.putExtra(SettingsActivity.EXTRA_PAGE, "add_profile");
                openSettings(i);
            }
            @Override public void onClosed() {
                updateAtmospherePause();
                U.MAIN.postDelayed(whatsNewCheck, 600);
                if (profileBtn != null && profileBtn.getVisibility() == View.VISIBLE) profileBtn.post(profileBtn::requestFocus);
                else focusDefault();
            }
        });
        if (keep) {
            // The kept shade moves to the new theme's colour; the glow and accent stay with the artwork.
            if (prefs.getBoolean("art_colours", true)) setAccent(lastArtRaw, null);
            else setAccent(null);
        }
        if (replay == null) showGreeting();
        else if ("greet".equals(replay.key)) showGreeting(true);
        else setHeroNow(replay.key, replay.label, replay.title, replay.logoUrl, replay.line,
                replay.progress, replay.remaining, replay.art, true);
        updateClock();
        updateSleepChip();
        updateAtmosphere();
        loadWeather();
        if (barFocus >= 0 && barFocus < topBarBtns.size()) focusBar(topBarBtns.get(barFocus));
    }

    /** Where focus goes when Details closes: the tile it was opened from. If Continue watching or the Watchlist was
     *  redrawn meanwhile (Nuvio refreshed), the same title in that row, else the tile in its place. */
    private View detailsReturnTarget() {
        LinearLayout now = lastDetailsList == null ? null : rowOf(lastDetailsList);
        if (now == null || now == lastDetailsRow) return returnTarget(lastDetailsFocus, lastDetailsRow, lastDetailsTag, lastDetailsIndex);
        if (allShelves && shelvesOpen) placeStack(now); // your Watchlist got its first title in there, or lost its last: the lists moved a row
        return returnTarget(null, now, lastDetailsTag, lastDetailsIndex);
    }

    /** {@code t}, or what stands in its place in {@code row} by now: the one with its tag, else the one at its place. */
    private View returnTarget(View t, ViewGroup row, Object tag, int index) {
        if (t != null && t.isAttachedToWindow() && t.isShown() && (t != spotBtn || spotReady())) return t;
        if (row != null && row.isAttachedToWindow() && row.isShown() && row.getChildCount() > 0) {
            View same = tag == null ? null : row.findViewWithTag(tag);
            if (same != null && same.getParent() == row) return same;
            if (index >= 0) return row.getChildAt(Math.min(index, row.getChildCount() - 1));
        }
        if (cinemaDock && shelvesOpen) { View s = firstShelfItem(); if (s != null) return s; }
        return spotReady() ? spotBtn : startingPoint(); // the last film went while you were in its Details (1.9.3)
    }

    /** The open details sheet was opened from Search (which waits, hidden, to come back on Back). */
    private boolean searchUnderDetails;
    /** Search is on its way out because Home was pressed. */
    private boolean homeOverSearch;

    /** The row a Details sheet was opened from, with the tile's tag and place, to find it again after a redraw. */
    private ViewGroup lastDetailsRow;
    /** The list that row had to itself, or null. */
    private String lastDetailsList;
    private Object lastDetailsTag;
    private int lastDetailsIndex;

    /** Where this film's name is on Home now, its logo or its letters: it goes to its page from there (v1.10.2). Null: it isn't up. */
    private View nameUp(Nuvio.Item it) {
        if (it == null || nameWaits != 0 || shownToken != heroToken || !TextUtils.equals(it.title, heroTitle.getText())) return null;
        View v = heroLogo.getVisibility() == View.VISIBLE ? heroLogo : heroTitle;
        return v.isShown() && v.getAlpha() == 1f && hero.getAlpha() == 1f && ui.getAlpha() == 1f ? v : null;
    }

    private void openDetails(Nuvio.Item item) { openDetails(item, false); }

    private void openDetails(Nuvio.Item item, boolean fromSearch) {
        if (item == null || detailsSheet == null) return;
        ForYou.opened(this, item);
        searchUnderDetails = false;
        if (fromSearch) {
            fromSearch();
            detailsSheet.show(item, true);
            updateAtmospherePause();
            return;
        }
        View f = getCurrentFocus();
        detailsFromSpotlight = infoTop && f == spotBtn && spotlightExpanded;
        detailsClosedByHome = false;
        lastDetailsFocus = (f != null && f.isAttachedToWindow()) ? f : spotBtn;
        lastDetailsRow = f != null && f.getParent() instanceof ViewGroup ? (ViewGroup) f.getParent() : null;
        lastDetailsList = lastDetailsRow instanceof LinearLayout ? ownList((LinearLayout) lastDetailsRow) : null;
        lastDetailsTag = f == null ? null : f.getTag();
        lastDetailsIndex = lastDetailsRow == null ? -1 : lastDetailsRow.indexOfChild(f);
        detailsSheet.show(item);
        updateAtmospherePause();
    }

    /** A page opened from Search: once it closes without Search coming back, the highlight is on Search's button. Not on whatever Android gave it meanwhile (the profile). */
    private void fromSearch() {
        lastDetailsFocus = searchBtn != null ? searchBtn : spotBtn;
        lastDetailsRow = null;
        lastDetailsList = null;
        lastDetailsTag = null;
        lastDetailsIndex = -1;
    }

    /** Updates live Atmosphere particles, top-bar holiday greeting, and Cinema Dock snow rim. */
    private void updateAtmosphere() {
        int mode = prefs.getInt(U.P_ATMOSPHERE, AtmosphereView.MODE_OFF);
        int eff = AtmosphereView.resolveEffect(mode, lastWeatherCode, lastWeatherCode >= 0, lastWeatherDay);
        if (atmosphere != null) atmosphere.setEffect(eff);
        String greet = AtmosphereView.specialGreeting(mode);
        boolean showGreet = !TextUtils.isEmpty(greet);
        if (atmoGreetingDiv != null) atmoGreetingDiv.setVisibility(showGreet ? View.VISIBLE : View.GONE);
        if (atmoGreeting != null) {
            atmoGreeting.setText(showGreet ? greet : "");
            atmoGreeting.setVisibility(showGreet ? View.VISIBLE : View.GONE);
        }
        if (dockSnow != null) {
            dockSnow.setAlpha(AtmosphereView.hasSnowRim(eff) ? 255 : 0);
            if (dockPillView != null) dockPillView.invalidate();
        }
        updateAtmospherePause();
    }

    private void updateAtmospherePause() {
        if (accountNews && !sheetOpen()) U.MAIN.post(() -> watchAccount(false)); // nothing over Home any more: what waited comes now (1.10)
        if (atmosphere == null) return;
        boolean pause = !started || ambient || introUp()
                || (profileOverlay != null && profileOverlay.isOpen())
                || (whatsNew != null && whatsNew.isOpen())
                || (detailsSheet != null && detailsSheet.isOpen())
                || (searchSheet != null && searchSheet.isOpen());
        atmosphere.setPaused(pause, started);
    }

    private View space(float dp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, V.dp(dp)));
        return v;
    }

    // ------------------------------------------------------------------ top bar

    /** Dark hairline that keeps the top bar's clear glass visible over bright artwork. */
    private static final int TOP_BAR_EDGE = 0x2E000000;
    /** Dark tint shared by the clock capsule, the sleep chip and the round top-bar buttons: enough that white text
     *  and icons stay readable over a bright sky or poster (the old 2% glass all but vanished there). */
    private static final int TOP_GLASS = 0x9E0E131D;

    /** Focused glass button (sleep chip, round top-bar buttons, the spotlight's More info): lighter glass + ring. */
    private static Drawable focusGlass(View host, float radiusPx) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0x28FFFFFF, 0x760C1018});
        g.setCornerRadius(radiusPx);
        return new android.graphics.drawable.LayerDrawable(new Drawable[] {Finish.onPicture(host, radiusPx, true, g), new EdgeRing(radiusPx, 0)});
    }

    /** Sporthub has no capsule: a shadow keeps it readable on a picture, and a glow marks the highlight. */
    private void lightSports(boolean has) {
        if (sportsText == null) return;
        if (has) {
            int glow = sportsLive != null ? 0xCCFF5252 : 0xCC39E75F;
            sportsText.setShadowLayer(V.dpf(U.lowRam(this) ? 6 : 12), 0f, 0f, glow);
        } else {
            sportsText.setShadowLayer(V.dpf(6), 0, V.dpf(1.5f), 0xCC000000);
        }
    }

    private boolean sportsScoresOn() {
        return !prefs.getBoolean("hide_sportshub", false) && prefs.getBoolean(U.P_SPORTS_SCORES, false);
    }

    /** Asks once a minute while Home is up and the setting is on; otherwise nothing is asked at all. */
    private void loadSportsScore() {
        U.MAIN.removeCallbacks(sportsTick);
        final int round = ++sportsRound;
        if (!started || !sportsScoresOn()) {
            sportsLive = null;
            showSportsScore();
            return;
        }
        RealMadrid.loadLiveForTeam(RealMadrid.saved(this), live -> {
            if (round != sportsRound || isDestroyed()) return;
            sportsLive = live;
            showSportsScore();
            U.MAIN.postDelayed(sportsTick, 60_000L);
        });
    }

    private void showSportsScore() {
        if (sportsText == null || sportsLogo == null || sportsLiveDot == null) return;
        boolean live = sportsLive != null && sportsScoresOn();
        sportsLiveDot.setVisibility(live ? View.VISIBLE : View.GONE);
        sportsLogo.setVisibility(live ? View.GONE : View.VISIBLE);
        sportsText.setVisibility(live ? View.VISIBLE : View.GONE);
        sportsText.setText(live ? sportsLive.scoreLine() : "");
        sportsBtn.setContentDescription(live ? "Sporthub, " + sportsLive.scoreLine() : "Sporthub");
        lightSports(sportsBtn.hasFocus());
    }

    private void buildTopBar() {
        final float barH = 28;
        FrameLayout bar = new FrameLayout(this);
        bar.setClipChildren(false);
        ui.addView(bar, U.flp(U.MATCH, V.dp(barH), Gravity.TOP, 0, 0, 0, 0));
        ((FrameLayout.LayoutParams) bar.getLayoutParams()).topMargin = barTop();
        bar.setPadding(V.px(EDGE), 0, V.px(EDGE), 0);

        // Left-side container for Spotlight and Sports Hub in Classic.
        topLeftRow = null;
        if (!cinemaDock) {
            topLeftRow = U.row(this);
            topLeftRow.setGravity(Gravity.TOP);
            topLeftRow.setClipChildren(false);
            bar.addView(topLeftRow,
                    U.flp(U.WRAP, U.WRAP, Gravity.START | Gravity.TOP));
        }

        // The clock's side: compact Apple-style liquid-glass capsule (clock + weather), on the left; in Classic in front of
        // the buttons on the right, so a film's title has the left to itself (1.10, GitHub #24)
        LinearLayout cap = U.row(this);
        cap.setGravity(Gravity.CENTER_VERTICAL);
        cap.setPadding(V.dp(13), 0, V.dp(CAP_END), 0);
        Glass.Panel capGlass = new Glass.Panel(cap, V.dp(barH / 2f) / U.k, TOP_GLASS, 14);
        capGlass.setEdge(TOP_BAR_EDGE);
        final Drawable capIdle = Finish.onPicture(cap, V.dpf(barH / 2f), false, capGlass);
        cap.setBackground(capIdle);
        cap.setElevation(0f);
        // the date in front of the time, a little dimmer and lighter (1.9.1): shown in fitDate, where it fits
        clockDate = V.text(this, "", 13.5f * V.rowText, 500, U.alpha(V.TEXT, 0.72f)); // these three grow with the rows' words (#24)
        clockDate.setSingleLine(true);
        clockDate.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        clockDate.setVisibility(View.GONE);
        dateWanted = false;
        cap.addView(clockDate, lp(U.WRAP, U.WRAP, 0, 0, DATE_GAP, 0));
        clock = V.text(this, "", 13.5f * V.rowText, 600, V.TEXT);
        clock.setLetterSpacing(0.01f);
        if (!cinemaDock) clock.setFontFeatureSettings(V.SAME_DIGITS); // on the right the bar's side stands still, and what fits next to it doesn't come and go
        clock.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        cap.addView(clock);
        weatherDivider = new View(this);
        weatherDivider.setBackgroundColor(0x3DFFFFFF);
        weatherDivider.setVisibility(View.GONE);
        cap.addView(weatherDivider, lp(V.dp(1), V.dp(12), 10, 0, 9, 0));
        weatherIcon = new WeatherGlyph(this);
        weatherIcon.setVisibility(View.GONE);
        cap.addView(weatherIcon, lp(V.dp(16 * V.rowText), V.dp(16 * V.rowText), 0, 0, 5, 0));
        weatherText = V.text(this, "", 13 * V.rowText, 600, V.TEXT);
        weatherText.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        cap.addView(weatherText);
        atmoGreetingDiv = new View(this);
        atmoGreetingDiv.setBackgroundColor(0x3DFFFFFF);
        atmoGreetingDiv.setVisibility(View.GONE);
        cap.addView(atmoGreetingDiv, lp(V.dp(1), V.dp(12), 10, 0, 9, 0));
        atmoGreeting = V.text(this, "", 10.5f, 600, 0xF2FFE6B8);
        atmoGreeting.setSingleLine(true);
        atmoGreeting.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        atmoGreeting.setVisibility(View.GONE);
        cap.addView(atmoGreeting);
        // A VPN is on (1.9.2, GitHub #20): three small letters, only then, and never a stop for the highlight. The date
        // and the song measure what's left beside them, so they give way first.
        vpnMark = U.row(this);
        vpnMark.setGravity(Gravity.CENTER_VERTICAL);
        View vpnDivider = new View(this);
        vpnDivider.setBackgroundColor(0x3DFFFFFF);
        vpnMark.addView(vpnDivider, lp(V.dp(1), V.dp(12), 10, 0, 9, 0));
        TextView vpnWord = V.text(this, "VPN", 10.5f, 700, U.alpha(V.TEXT, 0.82f)); // the same letters in every language
        vpnWord.setLetterSpacing(0.06f);
        vpnWord.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        vpnMark.addView(vpnWord);
        cap.addView(vpnMark);
        // The song that's playing (1.9.0, asked on Reddit), in this capsule after a hairline like the weather's
        // (Kristof, 21 Dec: Option A of song-pill-mockups.html): never focused, only while music plays, only where it fits
        songPart = U.row(this);
        songPart.setGravity(Gravity.CENTER_VERTICAL);
        songPart.setFocusable(false);
        View songDivider = new View(this);
        songDivider.setBackgroundColor(0x3DFFFFFF);
        songPart.addView(songDivider, lp(V.dp(1), V.dp(12), 10, 0, 9, 0));
        songCover = new ImageView(this); // the cover, when chosen (Kristof, 20 Dec): a small rounded square
        songCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        V.round(songCover, SONG_COVER_R);
        songCover.setVisibility(View.GONE);
        songPart.addView(songCover, new LinearLayout.LayoutParams(V.dp(SONG_COVER), V.dp(SONG_COVER)));
        songText = V.text(this, "", 12.5f, 600, V.TEXT);
        songText.setSingleLine(true);
        songText.setEllipsize(TextUtils.TruncateAt.END);
        songText.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        songPart.addView(songText);
        songPart.setVisibility(View.GONE);
        cap.addView(songPart);
        songCap = cap;
        // 1.9.1: the pill takes the highlight, one stop at the far left, reached with Left (TopPill) or Up from More info. It's
        // focusable only while it has the highlight (or its menu is up), so Android never hands it one by itself.
        cap.setId(View.generateViewId());
        cap.setContentDescription(Tr.s(R.string.hm_pill_title));
        showVpn(); // and says so in the name, when there's one (1.9.2)
        if (cinemaDock) { // in Classic it dips around its middle, between its neighbours
            cap.setPivotX(0f); // a press's dip stays clear of the screen's edge
            cap.setPivotY(V.dp(barH) / 2f); // its middle: with only the other set, Android takes the top edge
        }
        cap.setOnFocusChangeListener((v, has) -> {
            cap.setBackground(has ? focusGlass(cap, V.dpf(barH / 2f)) : capIdle);
            lightFocus(cap, has, -1f);
            topBarFocus(has);
            if (!has) cap.post(() -> {
                if (!cap.hasFocus() && (glassMenu == null || !glassMenu.isOpen())) pillLetGo(cap);
            });
        });
        cap.setOnClickListener(v -> openPillMenu()); // OK and a held OK: the same menu
        cap.setOnLongClickListener(v -> { openPillMenu(); return true; });
        pillLetGo(cap); // a click listener makes a view focusable by itself on Android 8 and later
        LinearLayout left = U.row(this);
        left.setGravity(Gravity.CENTER_VERTICAL);
        left.setClipChildren(false);
        left.addView(cap, new LinearLayout.LayoutParams(U.WRAP, V.dp(barH)));
        // Sleep timer: interactive moon capsule with the target time (only while a timer is set).
        sleepChip = U.row(this);
        sleepChip.setId(View.generateViewId());
        sleepChip.setFocusable(true);
        sleepChip.setFocusableInTouchMode(true);
        sleepChip.setContentDescription(Tr.s(R.string.hm_sleep_timer));
        sleepChip.setGravity(Gravity.CENTER_VERTICAL);
        sleepChip.setPadding(V.dp(11), 0, V.dp(12), 0);
        final Glass.Panel sleepGlass = new Glass.Panel(sleepChip, V.dp(barH / 2f) / U.k, TOP_GLASS, 14);
        sleepGlass.setEdge(TOP_BAR_EDGE);
        final Drawable sleepBg = Finish.onPicture(sleepChip, V.dpf(barH / 2f), false, sleepGlass);
        sleepChip.setBackground(sleepBg);
        sleepChip.setOnFocusChangeListener((v, has) -> {
            sleepChip.setBackground(has ? focusGlass(sleepChip, V.dpf(barH / 2f)) : sleepBg);
            sleepChip.animate().scaleX(cardZoom(sleepChip, has)).scaleY(cardZoom(sleepChip, has)).setDuration(focusMs()).start();
            lightFocus(sleepChip, has, -1f);
            topBarFocus(has);
        });
        sleepChip.setOnClickListener(v -> openSleepMenu());
        Icon moonIcon = new Icon(this, Icon.MOON);
        moonIcon.setColor(V.TEXT);
        moonIcon.setShadow(V.dpf(3), V.dpf(1), 0x80000000);
        sleepChip.addView(moonIcon, lp(V.dp(13), V.dp(13), 0, 0, 6, 0));
        sleepChipText = V.text(this, "", 13.5f, 600, V.TEXT);
        if (!cinemaDock) sleepChipText.setFontFeatureSettings(V.SAME_DIGITS);
        sleepChipText.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        sleepChip.addView(sleepChipText);
        sleepChip.setVisibility(View.GONE);
        left.addView(sleepChip, lp(U.WRAP, V.dp(barH), 8, 0, 0, 0));
        if (cinemaDock) bar.addView(left, U.flp(U.WRAP, U.WRAP, Gravity.START | Gravity.TOP));

        // Right: ultra-clear Liquid Glass circular icon buttons aligned with the left capsule
        LinearLayout right = cinemaDock ? U.row(this) : new BarRow(this);
        right.setGravity(Gravity.CENTER_VERTICAL);
        right.setClipChildren(false);
        if (!cinemaDock) right.addView(left, lp(U.WRAP, V.dp(barH), 0, 0, BAR_GAP, 0));
        topBarBtns.clear();
        topBarBtns.add(songCap); // the pill (1.9.1): in front of the sleep chip
        topBarBtns.add(sleepChip);
        showHdmi = prefs.getBoolean(U.P_HDMI_BUTTON, true) && hasHdmiInput(this); // 1.7.0: it can be hidden
        profileAvatarView = new AvatarArt.AvatarView(this);
        profileBtn = glassProfileButton(profileAvatarView, barH, v -> {
            if (profileOverlay != null) { profileOverlay.show(false); updateAtmospherePause(); }
        });
        profileBtn.setId(View.generateViewId());
        profileBtn.setOnLongClickListener(v -> { switchProfileHeld(); return true; }); // 1.9.1: a hold switches
        topBarBtns.add(makeUpdatePill(barH));
        right.addView(updatePill, lp(U.WRAP, V.dp(barH), 0, 0, 8, 0));
        topBarBtns.add(profileBtn);
        right.addView(profileBtn, lp(V.dp(barH), V.dp(barH), 0, 0, 8, 0));

        searchBtn = glassIconButton(new Icon(this, Icon.SEARCH), Tr.s(R.string.search), barH, v -> {
            if (searchSheet != null) { searchSheet.show(); updateAtmospherePause(); }
        });
        searchBtn.setOnLongClickListener(v -> { startVoiceSearch(); return true; }); // 1.9.1: a hold listens
        topBarBtns.add(searchBtn);
        searchBtn.setId(View.generateViewId());
        right.addView(searchBtn, new LinearLayout.LayoutParams(V.dp(barH), V.dp(barH)));
        // Sporthub: its logo straight on the picture, no capsule (look taken from Lumiere TV, GPL-3.0).
        sportsBtn = new FrameLayout(this);
        sportsBtn.setFocusable(true);
        sportsBtn.setFocusableInTouchMode(true);
        sportsBtn.setContentDescription("Sporthub");
        sportsBtn.setClipChildren(false);
        sportsBtn.setClipToPadding(false);
        sportsBtn.setPadding(V.dp(8), 0, V.dp(8), 0);
        sportsBtn.setAlpha(0.85f);

        LinearLayout sportsContent = U.row(this);
        sportsContent.setGravity(Gravity.CENTER_VERTICAL);
        sportsContent.setClipChildren(false);
        sportsLiveDot = V.text(this, "\u25cf LIVE", 8.5f, 700, SPORTS_RED);
        sportsLiveDot.setSingleLine(true);
        sportsContent.addView(sportsLiveDot, lp(U.WRAP, U.WRAP, 0, 0, 6, 0));
        sportsLogo = V.image(this, ImageView.ScaleType.FIT_CENTER);
        try (java.io.InputStream stream = getAssets().open("sports_hub_logo.png")) {
            sportsLogo.setImageBitmap(BitmapFactory.decodeStream(stream));
        } catch (java.io.IOException e) {
            android.util.Log.w("SportsHub", "Cannot load Sports Hub logo", e);
        }
        sportsContent.addView(sportsLogo, lp(V.dp(110), V.dp(22), 0, 0, 0, 0));
        sportsText = V.text(this, "Sporthub", 12.5f, 700, V.TEXT);
        sportsText.setLetterSpacing(-0.01f);
        sportsText.setSingleLine(true);
        sportsContent.addView(sportsText);
        sportsBtn.addView(sportsContent, U.flp(U.WRAP, U.WRAP, Gravity.CENTER));
        lightSports(false);
        showSportsScore();

        sportsBtn.setOnFocusChangeListener((v, has) -> {
            float scale = has ? 1.07f : 1f;
            v.animate().scaleX(scale).scaleY(scale).alpha(has ? 1f : 0.85f).setDuration(focusMs()).start();
            lightSports(has);
            // The same ring and running light as everywhere else; no capsule behind it.
            v.setBackground(has ? new EdgeRing(V.dpf(barH / 2f), 0) : null);
            lightFocus(v, has, -1f);
            topBarFocus(has);
        });

        sportsBtn.setOnClickListener(v ->
                startActivity(
                        new Intent(this, SportsHubActivity.class)
                )
        );

        sportsBtn.setId(View.generateViewId());
        if (!prefs.getBoolean("hide_sportshub", false)) {
            topBarBtns.add(sportsBtn);
        } else {
            sportsBtn.setVisibility(View.GONE);
        }

        if (cinemaDock) {
            left.addView(sportsBtn, 0, lp(U.WRAP, V.dp(barH), 0, 0, 8, 0));
        } else {
            topLeftRow.addView(sportsBtn, lp(U.WRAP, V.dp(barH), 0, 0, 0, 0));
        }

        refreshProfileChip();
        // Always made, shown only where it belongs (1.9.0, GitHub #18): an HDMI input the TV registers later shows it
        // without building Home again, and the top bar's buttons keep their places for the highlight
        hdmiBtn = glassIconButton(new Icon(this, Icon.HDMI), "HDMI", barH, v -> openHdmi());
        hdmiBtn.setVisibility(showHdmi ? View.VISIBLE : View.GONE);
        hdmiBtn.setOnLongClickListener(v -> { openHdmi(true); return true; }); // 1.9.1: the input picked last
        topBarBtns.add(hdmiBtn);
        right.addView(hdmiBtn, lp(V.dp(barH), V.dp(barH), 8, 0, 0, 0));
        settingsGearIcon = new Icon(this, Icon.GEAR);
        View settingsBtn = glassIconButton(settingsGearIcon, Tr.s(R.string.hm_settings), barH, v -> { if (controlCenter != null) controlCenter.show(); });
        settingsBtnView = (FrameLayout) settingsBtn;
        settingsCustomIcon = V.image(this, ImageView.ScaleType.CENTER_CROP);
        settingsCustomIcon.setVisibility(View.GONE);
        settingsBtnView.addView(settingsCustomIcon, U.flp(V.dp(20), V.dp(20), Gravity.CENTER));
        settingsUpdateDot = new View(this);
        settingsUpdateDot.setBackground(V.shape(V.cinemaAccent(), 3.5f, 0xCC0A0D14));
        settingsUpdateDot.setVisibility(View.GONE);
        settingsBtnView.addView(settingsUpdateDot, U.flp(V.dp(6.5f), V.dp(6.5f), Gravity.TOP | Gravity.END, 0, 5, 5, 0));
        refreshSettingsButtonIcon();
        refreshUpdateBadge();
        topBarBtns.add(settingsBtn);
        settingsBtn.setId(View.generateViewId());
        settingsBtn.setNextFocusRightId(settingsBtn.getId());
        settingsBtn.setOnLongClickListener(v -> {
            openQuickMenu();
            return true;
        });
        right.addView(settingsBtn, lp(V.dp(barH), V.dp(barH), 8, 0, 0, 0));
        bar.addView(right, U.flp(U.WRAP, V.dp(barH), Gravity.END | Gravity.CENTER_VERTICAL));

        // the song in the clock's capsule: fitted again whenever either side or the bar gets a new width
        songRoom = -1;
        barView = bar;
        barLeft = left;
        barRight = right;
        View.OnLayoutChangeListener fit = (v, l, t, r, b, ol, ot, or, ob) -> fitBar(bar, left, right);
        bar.addOnLayoutChangeListener(fit);
        left.addOnLayoutChangeListener(fit);
        right.addOnLayoutChangeListener(fit);
    }

    // ------------------------------------------------------------------ the clock's pill (1.9.1; at the top left, in Classic on the right since 1.10)

    /** The mark for a VPN in the pill, and whether one is on ({@link Vpn}). */
    private LinearLayout vpnMark;
    private Vpn vpn;
    private boolean vpnOn;

    private void showVpn() {
        if (vpnMark == null || songCap == null) return;
        vpnMark.setVisibility(vpnOn ? View.VISIBLE : View.GONE);
        songCap.setContentDescription(Tr.s(R.string.hm_pill_title) + (vpnOn ? ", VPN" : "")); // it speaks for all that's in it
    }

    /**
     * Classic's bar, with the clock's side and the buttons in one row (1.10): each as wide as it wants to be, so
     * {@link #fitBar} knows what has to give way. Android's own would squeeze the last ones when it's too full.
     */
    private static final class BarRow extends LinearLayout {
        BarRow(Context c) { super(c); }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            super.onMeasure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), heightSpec);
        }
    }

    /** dp: the gap between the date and the time, and between the clock's side and the buttons in Classic. */
    static final float DATE_GAP = 7, BAR_GAP = 8;

    /** The first of the top bar's buttons that shows: the update pill, the profile button, else Search. */
    private View barFirst() {
        return updateShown() ? updatePill : barButton();
    }

    private View barButton() {
        return profileBtn != null && profileBtn.getVisibility() == View.VISIBLE ? profileBtn : searchBtn;
    }

    private boolean sleepShown() {
        return sleepChip != null && sleepChip.getVisibility() == View.VISIBLE;
    }

    /** Where {@link TopPill#key} sends the highlight. */
    private void pillKey(int to) {
        if (to == TopPill.TO_PILL) takePill();
        else if (to == TopPill.TO_SLEEP && sleepShown()) sleepChip.requestFocus();
        else if (to == TopPill.TO_FIRST && barFirst() != null) barFirst().requestFocus();
        // STAY: it stays
    }

    /** The highlight to the pill: focusable for as long as it has it (and while its menu is up). */
    private void takePill() {
        if (songCap == null) return;
        songCap.setFocusable(true);
        songCap.setFocusableInTouchMode(true);
        if (!songCap.requestFocus()) pillLetGo(songCap);
    }

    private static void pillLetGo(View cap) {
        cap.setFocusableInTouchMode(false);
        cap.setFocusable(false);
    }

    /** A restyle puts the highlight back on the top bar by its place: the pill the way it's reached. */
    private void focusBar(View v) {
        if (v == songCap) takePill();
        else v.requestFocus();
    }

    /**
     * OK on the pill, short or held: a short menu of what it shows (1.9.1, Kristof: "selectable, long press and other
     * things show up"). Every row is a shortcut to a setting Settings has, through the same stored value, and Home
     * follows through its listener. The titles and names are Settings' own.
     */
    private void openPillMenu() {
        if (glassMenu == null) return;
        pillSays = pillRows();
        glassMenu.showStaying(Tr.s(R.string.hm_pill_title), pillSays, TopPill.PAUSE, this::pillPick, pick -> {
            // the rows that leave it: the song's app, the song without Android's access, and Settings itself (under Clock & weather)
            if (pick == TopPill.OPEN) Apps.launchPackage(this, songApp);
            else openSettingsAt(pick == TopPill.SONG ? SettingsIndex.NOW_PLAYING : SettingsIndex.CLOCK_24H);
        });
        glassMenu.onClose(() -> pillSays = null);
    }

    /** What the pill's menu says while it's up, else null: it follows the song (1.10.1). And the app it opens. */
    private String[] pillSays;
    private String songApp;
    private final Runnable pillFollow = () -> { if (pillSays != null) glassMenu.now(pillSays = pillRows()); };
    /** Between two songs there's none for a moment: its rows stay that long, or your next OK would be on another row. */
    private static final long SONG_GONE_MS = 2000;

    /**
     * Its app said something while the menu is open: a row that's still there says so at once. One that would go waits a moment, or
     * the highlight jumps between two songs; until then it does nothing, or opens the app it names.
     */
    private void pillTold() {
        String[] now = pillRows();
        boolean goes = false;
        for (int i = 0; i < now.length; i++) if (now[i] == null && pillSays[i] != null) {
            now[i] = pillSays[i];
            goes = true;
        }
        glassMenu.now(pillSays = now);
        if (goes) U.MAIN.postDelayed(pillFollow, SONG_GONE_MS);
    }

    /** What the rows say now. */
    private String[] pillRows() {
        final int song = TopPill.songShown(songChoice, NowPlaying.allowed(this)); // Home's own copy of the setting, kept by songWatch
        String on = Tr.s(R.string.on), off = Tr.s(R.string.off);
        String[] rows = new String[TopPill.ROWS];
        final String app = songTitle == null || nowPlaying == null ? null : nowPlaying.app();
        if (app != null) {
            if (nowPlaying.canPause()) rows[TopPill.PAUSE] = nowPlaying.paused() ? Tr.s(R.string.hm_song_play) : Tr.s(R.string.hm_song_pause);
            if (nowPlaying.canNext()) rows[TopPill.NEXT] = Tr.s(R.string.hm_song_next);
            if (Apps.opens(this, app)) {
                rows[TopPill.OPEN] = Tr.s(R.string.remote_job_open_app, U.playerLabel(this, app));
                songApp = app; // the one it names
            }
        }
        rows[TopPill.DATE] = SettingsActivity.dot(SettingsIndex.CLOCK_DATE.title(), prefs.getBoolean(U.P_CLOCK_DATE, false) ? on : off);
        rows[TopPill.WEATHER] = SettingsActivity.dot(SettingsIndex.WEATHER.title(), prefs.getBoolean("weather", true) ? on : off);
        rows[TopPill.SONG] = SettingsActivity.dot(SettingsIndex.NOW_PLAYING.title(), SettingsActivity.songTopLabels()[song]);
        rows[TopPill.CLOCK_24H] = SettingsActivity.dot(SettingsIndex.CLOCK_24H.title(), prefs.getBoolean(U.P_CLOCK_24H, true) ? on : off);
        rows[TopPill.SETTINGS] = Tr.s(R.string.hm_pill_settings);
        return rows;
    }

    /** OK on a row: its setting changes and the menu stays, with what the rows say now; null for a row that leaves it. */
    private String[] pillPick(int pick) {
        switch (pick) {
            case TopPill.PAUSE:
                nowPlaying.pauseOrPlay(); // the row turns when its app says it did
                return pillSays;
            case TopPill.NEXT:
                nowPlaying.next();
                return pillSays;
            case TopPill.DATE:
                prefs.edit().putBoolean(U.P_CLOCK_DATE, !prefs.getBoolean(U.P_CLOCK_DATE, false)).apply();
                break;
            case TopPill.WEATHER:
                prefs.edit().putBoolean("weather", !prefs.getBoolean("weather", true)).apply();
                break;
            case TopPill.SONG: {
                final boolean allowed = NowPlaying.allowed(this);
                int next = TopPill.nextSong(TopPill.songShown(songChoice, allowed));
                if (TopPill.songNeedsSettings(next, allowed)) return null; // the asking lives in Settings (a Fire TV says there it can't)
                prefs.edit().putInt(U.P_SONG_TOP, next).apply();
                break;
            }
            case TopPill.CLOCK_24H:
                prefs.edit().putBoolean(U.P_CLOCK_24H, !prefs.getBoolean(U.P_CLOCK_24H, true)).apply();
                break;
            default:
                return null;
        }
        return pillSays = pillRows();
    }

    /** Settings on the page {@code setting} is on (Home & ambient's), the highlight on its row. */
    private void openSettingsAt(SettingsIndex.Def setting) {
        openSettings(new Intent(this, SettingsActivity.class).putExtra(SettingsActivity.EXTRA_PAGE, "layout")
                .putExtra(SettingsActivity.EXTRA_ROW, setting.id));
    }

    /** The date's width in the pill, its gap included (measured also while it's hidden). */
    private int dateWidth() {
        if (clockDate == null) return 0;
        return Math.round(clockDate.getPaint().measureText(clockDate.getText().toString())) + V.dp(DATE_GAP);
    }

    private void refitDate() {
        if (barView != null && barLeft != null && barRight != null) fitDate(barView, barLeft, barRight);
    }

    /** The bar or something in it has another width: the title's place beside it (Classic), then the date (1.9.1) and the song. */
    private void fitBar(FrameLayout bar, View left, View right) {
        fitTitle(bar, left, right);
        fitDate(bar, left, right);
        fitSong(bar, left, right);
    }

    /** px: what the bar has between its margins. */
    private static int barInner(View bar) { return bar.getWidth() - bar.getPaddingLeft() - bar.getPaddingRight(); }

    /** px: the song's part of the clock's side now, and the date's. */
    private int songWidth() {
        return songPart == null || songPart.getVisibility() == View.GONE ? 0
                : songPart.getWidth() + songCap.getPaddingRight() - V.dp(CAP_END);
    }

    private int dateNow() { return clockDate == null || clockDate.getVisibility() == View.GONE ? 0 : clockDate.getWidth() + V.dp(DATE_GAP); }

    /** px: the buttons' side of the bar. In Classic the clock's side is in it too (1.10): it counts once. */
    private static int buttonsWidth(View left, View right) {
        return left.getParent() == right ? right.getWidth() - left.getWidth() - V.dp(BAR_GAP) : right.getWidth();
    }

    /**
     * px: what the date and the song leave free: the clear gap to the buttons. In Classic the clock is next to those; what
     * has to stay free is the title's room, while it's beside the bar.
     */
    private int barClear() {
        if (cinemaDock) return V.dp(SONG_GAP);
        return V.dp(BAR_GAP) + (infoTop ? V.dp(SPOT_TOP_W) : 0)
                + (titleHigh ? V.dp(TopPill.TITLE_GAP) + V.dp(TopPill.TITLE_MIN) : 0);
    }

    // ------------------------------------------------------------------ Classic: the title beside the bar (1.10, GitHub #24)

    /**
     * Classic with four rows or three: the title starts at the bar's height, to the left of the clock; else it's below the bar.
     * And the widest it may be there (px; 0: not known yet, or no limit).
     */
    private boolean titleHigh;
    private int titleRoom;

    /**
     * Over those rows the title goes beside the bar if that leaves it room enough without the song and the date: those give
     * way first. With a bar too full for that (a sleep timer, a new version and more at once) it stays below it.
     */
    private void fitTitle(FrameLayout bar, View left, View right) {
        if (cinemaDock || hero == null || bar.getWidth() == 0) return;
        int inner = barInner(bar), gap = V.dp(TopPill.TITLE_GAP), least = V.dp(TopPill.TITLE_MIN);
        boolean high = !infoTop && (classicFull || classicThree) && TopPill.titleFits(inner, right.getWidth() - songWidth() - dateNow(), least, gap);
        int room = high ? TopPill.titleRoom(inner, right.getWidth(), least, gap) : 0;
        if (high == titleHigh && room == titleRoom) return;
        titleHigh = high;
        titleRoom = room;
        afterLayout(bar, this::placeTitle);
    }

    /**
     * What the bar's new width asks for: never from inside the layout pass that said so. In Classic the title is next to
     * the bar, so there it's done before anything is drawn (else a sleep timer that comes up covers the end of a wide logo
     * for a moment), and the picture waits until nothing is asked any more; {@link #BAR_WAIT_MS} at most, whatever happens.
     */
    private void afterLayout(View bar, Runnable change) {
        if (cinemaDock) { U.MAIN.post(change); return; }
        barAsks.add(change);
        bar.invalidate(); // so there is a next picture
        if (barListens == bar) return;
        barListens = bar;
        ViewTreeObserver screen = bar.getViewTreeObserver();
        screen.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                long now = SystemClock.uptimeMillis();
                boolean mine = barListens == bar; // not when Home was built again
                if (!mine || barAsks.isEmpty()) { // all in its place: this picture is drawn
                    if (mine) {
                        barWaits = 0;
                        barListens = null;
                    }
                    (screen.isAlive() ? screen : bar.getViewTreeObserver()).removeOnPreDrawListener(this); // the bar may be gone by now
                    return true;
                }
                List<Runnable> asked = new ArrayList<>(barAsks);
                barAsks.clear();
                for (Runnable r : asked) r.run();
                if (barWaits == 0) barWaits = now;
                return now - barWaits > BAR_WAIT_MS; // never settled: drawn as it is
            }
        });
    }

    static final long BAR_WAIT_MS = 300;
    /** What still has to be done before the next picture, the bar whose screen is listened to, and since when a picture waits (0: none does). */
    private final List<Runnable> barAsks = new ArrayList<>();
    private View barListens;
    private long barWaits;

    /** The title's place and size for {@link #titleHigh}, {@link #titleRoom} and the number of rows. */
    private void placeTitle() {
        if (cinemaDock || !(hero instanceof FitHero) || !(hero.getParent() instanceof View)) return;
        FitHero box = (FitHero) hero;
        int top = titleHigh ? barTop() : classicTop();
        boolean moved = box.topLimit != top || box.middle != midTitle(); // to or from the middle: another part of the picture behind it
        if (box.topLimit != top) {
            box.topLimit = top;
            View col = (View) hero.getParent();
            ((FrameLayout.LayoutParams) col.getLayoutParams()).topMargin = top;
            col.requestLayout();
            hero.requestLayout();
        }
        liftTitle(box);
        if (moved && heroScrim != null && !ambient) setTextShade(tone);
        boolean trend = displayedHeroKey instanceof String && ((String) displayedHeroKey).startsWith("trend:");
        heroLogo.setMaxHeight(V.dp(V.still(heroLogoMax(trend))));
        logoAgain();
        heroLogo.setMaxWidth(titleWidth(440));
        heroLogo.requestLayout(); // a picture doesn't measure itself again for those two
        heroTitle.setMaxWidth(titleWidth(560));
        heroLabel.setMaxWidth(titleHigh && titleRoom > 0 ? titleRoom : Integer.MAX_VALUE); // "Because you watched" with a long name
        sizeHeroTitle(heroTitle.getText());
    }

    /** px: the title's or its logo's widest, {@code dp} at most, and never into the clock beside it. */
    private int titleWidth(float dp) {
        int w = V.dp(V.still(dp));
        return titleHigh && titleRoom > 0 ? Math.min(w, titleRoom) : w;
    }

    /**
     * The date shows while its setting is on and it fits: the song gives way first (by its own rule), the date before
     * the pill reaches the buttons on the right (a long weekday in another language at Large, say).
     */
    private void fitDate(FrameLayout bar, View left, View right) {
        if (clockDate == null || bar.getWidth() == 0) return;
        boolean show = prefs.getBoolean(U.P_CLOCK_DATE, false) && TopPill.dateFits(barInner(bar),
                left.getWidth() - songWidth() - dateNow(), dateWidth(), buttonsWidth(left, right), barClear());
        dateWanted = show; // also when one that's still waiting would do the opposite
        if (show == (clockDate.getVisibility() == View.VISIBLE)) return;
        afterLayout(bar, () -> U.gone(clockDate, !dateWanted));
    }

    // ------------------------------------------------------------------ the song that's playing (1.9.0)

    /**
     * dp: the clock capsule's end (its padding on the right), the hairline with its space on both sides, the clear gap
     * the capsule keeps to the buttons, the least room the words show in, the words' widest in the capsule (with the
     * cover, Option A: 260 to 280), and Ambient's line's widest.
     */
    static final float CAP_END = 14, SONG_DIVIDER = 1 + 10 + 9, SONG_GAP = 48, SONG_MIN = 120, SONG_WORDS = 280, SONG_MAX = 420, SONG_BOTH = 180;
    /**
     * dp: the cover's square fills the bar's height (28) but for a rim, its rounded corners clear of the capsule's round
     * end (the cover alone: the capsule's end tightens to this rim, around it); the gap to the words.
     */
    static final float SONG_INSET = 4, SONG_COVER = 20, SONG_COVER_R = 5, SONG_COVER_GAP = 8;
    /** The song's part of the clock capsule: the hairline, the cover, the words. */
    private LinearLayout songPart, songCap;
    private ImageView songCover;
    private TextView songText, ambientSong;
    /** The room the song's part has between the clock's side (without it) and the buttons (px); -1 before the bar is laid out. */
    private int songRoom = -1;
    private String songTitle, songArtist;
    private Bitmap songArt;
    /** How bright a paused song is (1.10.1), and how bright the one shown is, or is about to be. */
    private static final float SONG_PAUSED = 0.5f;
    private float songLight = 1f;
    /** Settings → Song at the top: NowPlaying.OFF, WORDS, COVER or COVER_ONLY. */
    private int songChoice = NowPlaying.OFF;
    private NowPlaying nowPlaying;

    /**
     * The widest the song's part may be: the bar less the clock's side without it (the clock, the weather, the
     * greeting, the sleep timer's chip), the buttons' side and a clear gap to them.
     */
    static int songRoom(int barInner, int leftWithout, int right, int gap) {
        return barInner - leftWithout - right - gap;
    }

    /**
     * px: the widest the words may be (the gap to the cover is part of them): the room less the hairline, at most
     * {@code max}; beside the cover, the cover comes off both, so the capsule grows no wider with it.
     */
    static int songWordsMax(int room, int max, int divider, int cover, boolean withCover) {
        return Math.max(0, withCover ? Math.min(room - divider - cover, max - cover) : Math.min(room - divider, max));
    }

    /** Whether the song shows at all: the hairline and the words (at least {@code min}), or the cover alone. */
    static boolean songFits(int room, int divider, int min, int cover, boolean words) {
        return room - divider >= (words ? min : cover);
    }

    private void fitSong(FrameLayout bar, View left, View right) {
        // the clock's side as without the song (its part, and the capsule's end as usual), so the room never depends on it
        int room = songRoom(barInner(bar), left.getWidth() - songWidth(), buttonsWidth(left, right), barClear());
        if (room == songRoom) return;
        songRoom = room;
        afterLayout(bar, this::showSong);
    }

    /**
     * Settings switched the access on (1.9.0): the copy of Home that's up looks again. The choice may be the one stored
     * already (chosen before, the access taken back since), and then no setting changes to tell it.
     */
    static void songAccessChanged() {
        HomeActivity h = startedCopy == null ? null : startedCopy.get();
        if (h != null && h.started && !h.isFinishing()) h.songWatch();
    }

    /** Watches the music while Home is up and the setting is on; otherwise lets go of it (and the song goes). */
    private void songWatch() {
        if (nowPlaying == null) nowPlaying = new NowPlaying(this, (title, artist, cover) -> {
            songTitle = title;
            songArtist = artist;
            songArt = cover;
            showSong();
            U.MAIN.removeCallbacks(pillFollow);
            if (pillSays != null) pillTold();
        }).keep();
        songChoice = NowPlaying.choice(prefs.getInt(U.P_SONG_TOP, NowPlaying.OFF));
        nowPlaying.covers(NowPlaying.wantsCover(songChoice) ? V.dp(SONG_COVER) : 0); // the words alone: no cover read
        if (started && songChoice != NowPlaying.OFF) nowPlaying.start();
        else nowPlaying.stop();
        showSong(); // another choice, same song (Settings opens over Home, which keeps watching): the new look at once
    }

    /** The song in Home's clock capsule (the words, the cover with them, or the cover alone), the line over Ambient's clock: both show the song, or nothing. */
    private void showSong() {
        boolean has = songTitle != null, paused = has && nowPlaying != null && nowPlaying.paused();
        int look = has ? NowPlaying.look(songChoice, songArt != null) : NowPlaying.OFF;
        if (songText != null && songPart != null && songCover != null && songCap != null) {
            boolean cover = look == NowPlaying.COVER || look == NowPlaying.COVER_ONLY, words = look != NowPlaying.COVER_ONLY;
            // the capsule stays small: a long title ends in ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â¦
            int wordsMax = songWordsMax(songRoom, V.dp(SONG_WORDS), V.dp(SONG_DIVIDER), V.dp(SONG_COVER), cover);
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
            if (has) {
                int room = wordsMax - (cover ? V.dp(SONG_COVER_GAP) : 0) - V.dp(2); // the gap to the cover isn't room
                String artist = NowPlaying.beside(songTitle, songArtist, room, V.dp(SONG_BOTH), songText.getPaint()::measureText);
                String rest = NowPlaying.line(songTitle, artist).substring(songTitle.length());
                // and gives way first, so the artist still shows, as over Ambient's clock
                String fitted = NowPlaying.fit(songTitle, artist, room, songText.getPaint()::measureText);
                sb.append(fitted, 0, fitted.length() - rest.length());
                if (!rest.isEmpty()) {
                    int at = sb.length();
                    sb.append(rest);
                    sb.setSpan(new android.text.style.ForegroundColorSpan(U.alpha(V.TEXT, 0.68f)), at, sb.length(),
                            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            songText.setText(sb);
            songCover.setImageBitmap(cover ? songArt : null);
            songCover.setVisibility(cover ? View.VISIBLE : View.GONE);
            songText.setVisibility(words ? View.VISIBLE : View.GONE);
            songText.setPadding(cover ? V.dp(SONG_COVER_GAP) : 0, 0, 0, 0);
            songText.setMaxWidth(wordsMax);
            boolean show = look != NowPlaying.OFF && songFits(songRoom, V.dp(SONG_DIVIDER), V.dp(SONG_MIN), V.dp(SONG_COVER), words);
            // the cover alone: the capsule's end tightens to the rim, so the cover sits in its round end
            songCap.setPadding(songCap.getPaddingLeft(), 0, show && !words ? V.dp(SONG_INSET) : V.dp(CAP_END), 0);
            final float light = paused ? SONG_PAUSED : 1f;
            if (show && songPart.getVisibility() != View.VISIBLE) {
                songPart.setAlpha(reducedMotion ? light : 0f);
                songPart.setVisibility(View.VISIBLE);
                if (!reducedMotion) songPart.animate().alpha(light).setDuration(300).start();
            } else if (!show) {
                songPart.setVisibility(View.GONE);
            } else if (songLight != light) {
                songPart.animate().cancel();
                if (reducedMotion) songPart.setAlpha(light);
                else songPart.animate().alpha(light).setDuration(300).start();
            }
            songLight = light;
        }
        if (ambientSong != null) {
            // a long title gives way, so the artist still shows: "Instant Crush (feat. Jul…  ·  Daft Punk, …"
            has &= !paused; // over Ambient only what you hear
            ambientSong.setText(has ? NowPlaying.fit(songTitle, songArtist, ambientSong.getMaxWidth() - V.dp(2), ambientSong.getPaint()::measureText) : "");
            ambientSong.setVisibility(has && !coverUp() ? View.VISIBLE : View.GONE); // the album cover has it under it (1.9.4)
        }
    }

    private FrameLayout settingsBtnView;
    private Icon settingsGearIcon;
    private ImageView settingsCustomIcon;
    private View settingsUpdateDot;
    private ProfileOverlay profileOverlay;
    /** What's new after an update (WhatsNew), offered once per release, when nothing else is open. */
    private WhatsNew.Card whatsNew;
    /** Nothing more to offer: it was answered, or there was nothing to say. Until then every return looks again. */
    private boolean whatsNewChecked;
    private final Runnable whatsNewCheck = this::maybeOfferWhatsNew;

    /** Home is in front, settled, and nothing else is open or about to ask. */
    private boolean whatsNewFits() {
        return resumed && hasWindowFocus() && !isFinishing() && !isDestroyed() && root != null && !ambient && !settingsOver
                && wakeAt == 0 && movingPkg == null && !sheetOpen();
    }

    /**
     * Offers What's new once after Vesper was updated (1.9.1; a card with everything on it before): when Home is in
     * front with nothing else open (the profile picker first, if it asks on a start). Not now: when Home is next in
     * front, or once the picker closes.
     */
    private void maybeOfferWhatsNew() {
        if (!whatsNewFits()) return;
        if (Setup.halfway(this) != null) { // the TV went off, or Android closed Vesper: on where you were, once (1.10)
            openSettings(SetupActivity.again(this));
            return;
        }
        if (WhatsNew.wanted) {
            WhatsNew.wanted = false;
            openWhatsNew(false);
            return;
        }
        if (whatsNewChecked) return;
        if (!WhatsNew.due(this)) {
            whatsNewChecked = true;
            return;
        }
        if (Setup.newsDue(this)) openSettings(SetupActivity.intent(this, Setup.NEWS)); // the apps you already use, once (1.10)
        else openWhatsNew(true);
    }

    /** In a moment: after the first frames (and a profile picker that asks on a start); sooner when you just asked for it. */
    private void askWhatsNew() {
        U.MAIN.removeCallbacks(whatsNewCheck);
        U.MAIN.postDelayed(whatsNewCheck, WhatsNew.wanted ? 400 : 1200);
    }

    /** {@code offer}: a small card first, for whoever didn't ask for it. Without: you come from the guide to connecting your apps. */
    private void openWhatsNew(boolean offer) {
        // where the highlight is now, also if its row is filled again behind the card
        final View at = getCurrentFocus();
        final ViewGroup row = at != null && at.getParent() instanceof ViewGroup ? (ViewGroup) at.getParent() : null;
        final Object tag = at == null ? null : at.getTag();
        final int index = row == null ? -1 : row.indexOfChild(at);
        whatsNew = new WhatsNew.Card(this, root, Tour.STEPS, offer, new WhatsNew.Host() {
            @Override public void answered() {
                whatsNewChecked = true;
                WhatsNew.markSeen(HomeActivity.this);
            }
            @Override public void closed(boolean taken) {
                noteInput(); // Ambient counts from now
                updateAtmospherePause();
                backFromWhatsNew(at == null ? null : returnTarget(at, row, tag, index));
            }
            @Override public FrameLayout lineOn() { return ui; } // it fades with it, for Ambient and Settings
        });
        whatsNew.show();
        updateAtmospherePause();
    }

    /** The highlight back where it was; if that's gone, Home's starting point. The shelves and their scroll weren't touched. */
    private void backFromWhatsNew(View t) {
        if (t != null && t == songCap) takePill();
        else if (t != null) takeFocus(t);
        View now = getCurrentFocus();
        if (t == null || now != t) focusDefault();
    }
    private FrameLayout profileBtn;
    private AvatarArt.AvatarView profileAvatarView;
    private String shownProfileId = Profiles.DEFAULT_ID;
    private int shownProfileRev;
    private int shownRestoreGen;
    private boolean restoreReloadQueued;
    private final Runnable restoreReload = () -> handleProfileChange(false);
    private static boolean coldStartWakeHandled;
    /** When the TV woke (elapsedRealtime), 0 = no pending "who's watching?" ask. */
    private long wakeAt;
    private boolean resumed;
    private boolean screenOnReg;
    private final BroadcastReceiver screenOnRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!Intent.ACTION_SCREEN_ON.equals(i.getAction())) return;
            wakeAt = introAt = Math.max(1L, SystemClock.elapsedRealtime());
            // Home may already be resumed when the broadcast lands (it can come after onResume): ask now.
            if (resumed) {
                U.MAIN.removeCallbacks(wakePicker);
                U.MAIN.post(wakePicker);
            }
        }
    };
    /** The welcome when the TV starts (IntroSky), while it's up. */
    private IntroSky.Intro intro;
    /**
     * When the TV started in a way that gets the welcome (elapsedRealtime, 0 = none): the screen came on, the
     * helper's wake intent, or Vesper's first Home right after the box started ({@link IntroSky#bootStart}).
     */
    private long introAt;
    /** The start the welcome is up for: who's watching is asked for it when Home is back, if it lifted while Home was away. */
    private long introWake;
    /** The button that skipped the welcome, while it's held: Home drops its repeats and its release. */
    private final IntroSky.KeyGate introKeys = new IntroSky.KeyGate();
    /** The welcome's note of when it last showed ({@link IntroSky#lastShown}): this TV's own file, kept when Android restarts Vesper. */
    static final String INTRO_PREFS = "intro", K_INTRO_SHOWN = "shown";

    /**
     * Once per TV start/wake, only while Home is in front and the wake is recent: the welcome (1.6.0) if it's due,
     * then "Who's watching?" once it has lifted (or at once without it).
     */
    private final Runnable wakePicker = () -> {
        if (wakeAt == 0 || !resumed || isFinishing() || isDestroyed()) return; // not in front: next onResume
        long now = SystemClock.elapsedRealtime(), at = wakeAt, introStart = introAt;
        boolean fresh = Profiles.Wake.isFresh(at, now);
        wakeAt = 0;
        introAt = 0;
        if (introUp()) return; // the same start told twice (the screen, then the helper): the welcome asks when it lifts
        if (!fresh) return;
        if (IntroSky.due(prefs.getBoolean(U.P_INTRO, true), introStart, now, introLastShown(now)) && showIntro(at)) return;
        askWhosWatching();
    };

    /** "Who's watching?" after a TV start, if this TV asks; false when it doesn't. */
    private boolean askWhosWatching() {
        if (!Profiles.isMultiProfile(this) || !prefs.getBoolean(U.P_PROFILE_WAKE, false)) return false;
        if (profileOverlay == null || profileOverlay.isOpen()) return false;
        profileOverlay.show(true);
        updateAtmospherePause();
        return true;
    }

    private boolean introUp() {
        return intro != null && intro.isShowing();
    }

    /** The welcome over Home, in its own window, for the start at {@code wake}; false when it couldn't open (Home goes on without it). */
    private boolean showIntro(long wake) {
        IntroSky.Intro in = new IntroSky.Intro(this, reducedMotion, U.lowRam(this), introKeys, underIntro);
        if (!in.show()) return false;
        intro = in;
        introWake = wake;
        getSharedPreferences(INTRO_PREFS, MODE_PRIVATE).edit()
                .putString(K_INTRO_SHOWN, IntroSky.shownNote(CrashGuard.bootId(this), SystemClock.elapsedRealtime())).apply();
        restUnderIntro(true);
        updateAtmospherePause();
        return true;
    }

    /** When the welcome's star lands on the All apps tile (uptime ms), 0: it isn't on its way. A tile built meanwhile hears it too. */
    private long starLandsAt;

    /** What the welcome asks of Home for its ending (1.9.1): the star lands on the All apps tile, over Home with its film. */
    private final IntroSky.Under underIntro = new IntroSky.Under() {
        @Override public boolean filmComing() { return HomeActivity.this.filmComing(); }

        @Override public float[] landing() { return starSpot(); }

        @Override public void starLands(long at) {
            starLandsAt = at;
            if (allStar != null) allStar.landAt(at);
        }

        @Override public void gone() { introGone(); }
    };

    /** Home has no picture up yet, and one is on its way: a film's, the spotlight's list it comes from, or a wallpaper. */
    private boolean filmComing() {
        if (wall == null || wall.hasImage() || picturesAway()) return false;
        if (wallpaperMode()) return artComing;
        return !liveHeroUp() && (artComing || trendInFlight);
    }

    /**
     * Where the All apps tile's star is on the screen, for the welcome's star to land on: its middle, the size of one
     * step of Icon's grid and how strongly it shows. Null without that star (your own icon, Classic), while it isn't
     * all there to see (the shelves are open, say), and with the highlight on it, which makes its star bigger than the
     * one that lands: then the welcome only fades.
     */
    private float[] starSpot() {
        final Icon star = allStar;
        if (!cinemaDock || star == null || !star.isShown() || star.getWidth() <= 0 || star.lit() > 0f) return null;
        android.graphics.Rect seen = new android.graphics.Rect();
        if (!star.getGlobalVisibleRect(seen) || seen.width() < star.getWidth() - 1 || seen.height() < star.getHeight() - 1) return null;
        float shows = 1f;
        for (View v = star; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) shows *= v.getAlpha();
        if (shows < 0.5f) return null;
        return new float[] {seen.exactCenterX(), seen.exactCenterY(), Math.min(seen.width(), seen.height()) / 24f, shows};
    }

    /**
     * While the welcome covers Home, Home's own motion rests: the backdrop's drift and the glass blur. On a Fire TV
     * Stick they kept the graphics busy behind the sky (RC3 on the Fire TV, 12 Dec). They pick up again when it lifts.
     */
    private void restUnderIntro(boolean rest) {
        if (rest) {
            if (wall != null) wall.pause();
            Glass.stop();
        } else if (started && !ambient && wall != null) {
            wall.resume();
            Glass.start();
        }
    }

    /** When the welcome last showed this start of the box (elapsedRealtime, 0 = not since it started). */
    private long introLastShown(long now) {
        return IntroSky.lastShown(getSharedPreferences(INTRO_PREFS, MODE_PRIVATE).getString(K_INTRO_SHOWN, null),
                CrashGuard.bootId(this), now);
    }

    /** The welcome has lifted: "Who's watching?" if this TV asks, else What's new may come. */
    private void introGone() {
        intro = null;
        restUnderIntro(false);
        noteInput(); // it was just in front: no art frame straight away
        updateAtmospherePause();
        if (!resumed || isFinishing() || isDestroyed()) {
            keepWakeForLater(); // Home is away: who's watching is asked when it's back
            return;
        }
        introWake = 0;
        if (!askWhosWatching()) {
            U.MAIN.removeCallbacks(whatsNewCheck);
            U.MAIN.postDelayed(whatsNewCheck, 500);
        }
    }

    // ------------------------------------------------------------------ a newer Vesper is out (1.9.4)

    /** "1.9.4 is out", a small pill at the front of the top bar's buttons; gone after Later, until the version after. */
    private LinearLayout updatePill;
    private TextView updatePillText;
    private ImageView updateStar; // follows the artwork, as the stars in the dock do

    private View makeUpdatePill(float barH) {
        updatePill = U.row(this);
        updatePill.setId(View.generateViewId());
        updatePill.setFocusable(true);
        updatePill.setFocusableInTouchMode(true);
        updatePill.setGravity(Gravity.CENTER_VERTICAL);
        updatePill.setPadding(V.dp(10), 0, V.dp(13), 0);
        final Glass.Panel glass = new Glass.Panel(updatePill, V.dp(barH / 2f) / U.k, TOP_GLASS, 14);
        glass.setEdge(TOP_BAR_EDGE);
        final Drawable idle = Finish.onPicture(updatePill, V.dpf(barH / 2f), false, glass);
        updatePill.setBackground(idle);
        updatePill.setOnFocusChangeListener((v, has) -> {
            updatePill.setBackground(has ? focusGlass(updatePill, V.dpf(barH / 2f)) : idle);
            updatePill.animate().scaleX(cardZoom(updatePill, has)).scaleY(cardZoom(updatePill, has)).setDuration(focusMs()).start();
            lightFocus(updatePill, has, -1f);
            topBarFocus(has);
        });
        updatePill.setOnClickListener(v -> openUpdateMenu());
        updatePill.setOnLongClickListener(v -> { openUpdateMenu(); return true; });
        updateStar = new ImageView(this);
        updateStar.setImageDrawable(Glyphs.star(V.dp(11), V.cinemaAccent()));
        updatePill.addView(updateStar, lp(V.dp(11), V.dp(11), 0, 0, 6, 0));
        updatePillText = V.text(this, "", 12.5f, 600, V.TEXT);
        updatePillText.setSingleLine(true);
        updatePillText.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        updatePill.addView(updatePillText);
        updatePill.setVisibility(View.GONE);
        return updatePill;
    }

    private boolean updateShown() {
        return updatePill != null && updatePill.getVisibility() == View.VISIBLE;
    }

    /**
     * The pill as things are now. It never takes the highlight; when it goes while it has it (Later, or GitHub took the
     * release back), the button after it does.
     */
    private void refreshUpdatePill() {
        if (updatePill == null) return;
        final String latest = Updater.latestRelease(this);
        boolean show = Updater.Meta.offerDue(prefs.getBoolean(U.P_AUTO_UPD_CHECK, true), Updater.currentVersion(this), latest, Updater.offered(this));
        if (show) {
            updatePillText.setText(Tr.s(R.string.hm_update_pill, latest));
            updatePill.setContentDescription(Tr.s(R.string.hm_update_title, latest));
        } else if (updatePill.hasFocus()) barButton().requestFocus();
        updatePill.setVisibility(show ? View.VISIBLE : View.GONE);
        linkBar();
    }

    /**
     * OK on the pill: Install now starts the one-click update in Settings; Later puts this version off. The dot on
     * the Settings button and the row in Settings ÃƒÂ¢Ã¢â€šÂ¬Ã‚Âº Backup &amp; updates stay.
     */
    private void openUpdateMenu() {
        if (glassMenu == null) return;
        final String latest = Updater.latestRelease(this);
        glassMenu.showBeside(Tr.s(R.string.hm_update_title, latest), Tr.s(R.string.hm_update_text),
                new String[] {Tr.s(R.string.upd_install_now_button), Tr.s(R.string.later)}, which -> {
                    if (which == 0) {
                        Intent i = new Intent(this, SettingsActivity.class);
                        i.putExtra(SettingsActivity.EXTRA_INSTALL_UPDATE, Updater.issueInstallTicket()); // only Home's Install now starts it
                        openSettings(i);
                    } else {
                        Updater.markOffered(this, latest);
                        refreshUpdateBadge();
                    }
                });
    }

    /**
     * Home is going away (the TV sleeps, another app comes up, Home is rebuilt): the welcome goes at once, without
     * what follows it. Who's watching is still asked when Home is back in front soon enough after that start.
     */
    private void dropIntro() {
        if (intro == null) return;
        intro.dismissNow();
        intro = null;
        introKeys.clear();
        keepWakeForLater();
    }

    /**
     * The welcome went while Home wasn't in front, so who's watching wasn't asked (Codex, RC4): the start it was up
     * for waits for Home's next onResume, which asks if that start is still recent ({@link Profiles.Wake#isFresh}).
     * A newer start (the screen on again) comes first. The welcome isn't shown twice: it has no start of its own now.
     */
    private void keepWakeForLater() {
        if (wakeAt == 0) wakeAt = introWake;
        introWake = 0;
    }

    /** A button, or Home coming to the front. */
    private void noteInput() {
        lastKeyAt = SystemClock.elapsedRealtime();
    }

    private FrameLayout glassProfileButton(AvatarArt.AvatarView av, float barH, View.OnClickListener click) {
        final FrameLayout b = new FrameLayout(this);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        b.setContentDescription(Tr.s(R.string.hm_switch_profile));
        final Glass.Panel gp = new Glass.Panel(b, V.dp(barH / 2f) / U.k, TOP_GLASS, 14);
        gp.setEdge(TOP_BAR_EDGE);
        final Drawable idle = Finish.onPicture(b, V.dpf(barH / 2f), false, gp);
        b.setBackground(idle);
        // The avatar fills the glass button (inset just enough for the focus rim) in see-through glass colours,
        // so it reads as one more glass button next to Search and Settings rather than a solid disc inside one.
        av.setGlass(true);
        float avDp = barH - 3f;
        b.addView(av, U.flp(V.dp(avDp), V.dp(avDp), Gravity.CENTER));
        b.setOnFocusChangeListener((v, has) -> {
            b.setBackground(has ? focusGlass(b, V.dpf(barH / 2f)) : idle);
            b.animate().scaleX(cardZoom(b, has)).scaleY(cardZoom(b, has)).setDuration(focusMs()).start();
            lightFocus(b, has, -1f);
            topBarFocus(has);
        });
        b.setOnClickListener(click);
        return b;
    }

    private void refreshProfileChip() {
        if (profileBtn == null || profileAvatarView == null) return;
        boolean multi = Profiles.isMultiProfile(this);
        profileBtn.setVisibility(multi ? View.VISIBLE : View.GONE);
        if (multi) {
            Profiles.Profile active = Profiles.active(this);
            profileAvatarView.bind(this, active);
            profileBtn.setContentDescription(Tr.s(R.string.hm_profile_desc, active == null ? "" : active.name));
        }
        linkBar();
    }

    /** Left and Right along the top bar, from the sleep chip to Search: each to the next one that shows, Left on the first stays. */
    private void linkBar() {
        View before = null;
        for (View v : new View[] {sleepChip, updatePill, profileBtn, searchBtn}) {
            if (v == null || v.getVisibility() != View.VISIBLE) continue;
            v.setNextFocusLeftId((before == null ? v : before).getId());
            if (before != null) before.setNextFocusRightId(v.getId());
            before = v;
        }
    }

    private void handleProfileChange(boolean toastIfSwitched) {
        U.MAIN.removeCallbacks(restoreReload);
        restoreReloadQueued = false;
        int rev = Profiles.revision(this);
        String nextId = Profiles.activeId(this);
        int restoreGen = Backup.restoreGeneration();
        boolean switched = !nextId.equals(shownProfileId);
        // A restore replaces Watchlist, theme, For you and the rest even when the active profile stays the same.
        boolean restored = restoreGen != shownRestoreGen;
        shownProfileRev = rev;
        shownProfileId = nextId;
        shownRestoreGen = restoreGen;
        refreshProfileChip();
        if (!switched && !restored) {
            // Avatar/name/count changed: re-filter Continue watching in case we went 1 -> 2 profiles
            nuvioSig = null;
            loadNuvio();
            return;
        }
        Streaming.dropOpening(); // it was the profile before's (1.9.2)
        Profiles.Profile active = Profiles.active(this);
        V.loadTheme(this);
        Streaming.clearMemCache();
        if (restored) U.clearNuvioCache(); // the player app may have changed too
        fyItems.clear();
        fyPending = null;
        fyKeys = null;
        fyDayIndex = -1;
        ForYou.Result cachedFy = ForYou.loadCached(this);
        fyItems.addAll(cachedFy.items);
        fyKeys = keysOf(fyItems);
        if (cachedFy.dayIndex > 0) fyDayIndex = cachedFy.dayIndex;
        games = new ArrayList<>(); // each profile chooses: loadGames, with loadNuvio (1.9.3)
        gamesPending = null;
        setAddonShelf(null, null); // each profile picks its own lists: loadAddonShelf (below) brings them
        if (trendOwn) trend = new ArrayList<>(); // the last profile's own titles don't wait on screen for this one's
        trendOwn = false;
        spotOwn = false;
        spotList = null;
        cwRead = false;
        LastLists.atSwitch(this, nuvio); // For you and the rows below go by it (1.10)
        trendLogos.clear();
        trendIdx = 0;
        trendBatch = -1;
        trendFailAt = 0;
        nuvioSig = null;
        Img.cancel(this); // the last profile's pictures still on their way (cards, backdrop): the new one asks for its own
        artComing = false;
        liveSetRaw = null; // and the little TV doesn't keep the last profile's film colour
        build(true);
        if (started) startBackground();
        fillRows();
        // the new profile picked films and series while the last one had wallpapers: don't leave its picture up
        if (leavingWallpapers(wallpaperMode(), wpActive, wpAsked)) leaveWallpapers();
        loadNuvio();
        askAccount(false, true);
        if (trendInFlight) trendReloadQueued = true;
        else loadTrending();
        loadForYou();
        loadAddonShelf();
        loadCollections(); // a restore can bring them, or none
        // Atmosphere follows the profile; build(true) keeps the same layer, so set the new profile's effect here.
        updateAtmosphere();
        if (restored) {
            // A restore also brings back TV-wide settings that a profile switch never touches.
            loadApps();
            refreshSettingsButtonIcon();
            updateClock();
            updateSleepChip();
            updateEvening(true);
            weatherAt = 0;
            weatherOkAt = 0;
            weatherFails = 0;
            if (weatherInFlight) weatherReloadQueued = true;
            else loadWeather();
        }
        // Only between profiles: turning profiles off also changes the active id, but nobody switched.
        if (switched && !restored && toastIfSwitched && active != null && Profiles.isMultiProfile(this)) {
            Say.show(this, Tr.s(R.string.hm_switched_to, active.name), Toast.LENGTH_SHORT);
        }
    }

    /**
     * A held OK on the profile button (1.9.1): with two profiles, the other one; with more, a menu of the names on
     * the one in use. The same switch and notice as the picker's.
     */
    private void switchProfileHeld() {
        List<Profiles.Profile> all = Profiles.list(this);
        final List<String> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (Profiles.Profile p : all) {
            ids.add(p.id);
            names.add(p.name);
        }
        String active = Profiles.activeId(this);
        String other = Holds.otherProfile(ids, active);
        if (other != null) {
            switchProfileTo(other);
        } else if (ids.size() > 2 && glassMenu != null) {
            glassMenu.show(Tr.s(R.string.po_title), names.toArray(new String[0]), Holds.profileMenuStart(ids, active),
                    which -> switchProfileTo(ids.get(which)));
        } else if (profileOverlay != null) { // one profile: what OK does
            profileOverlay.show(false);
            updateAtmospherePause();
        }
    }

    /** The picker's switch, after which the highlight stays on the profile button: a second hold switches back. */
    private void switchProfileTo(String id) {
        if (Profiles.switchTo(this, id)) handleProfileChange(true);
        U.MAIN.post(() -> {
            if (profileBtn != null && profileBtn.getVisibility() == View.VISIBLE) profileBtn.requestFocus();
        });
    }

    private void refreshUpdateBadge() {
        if (settingsUpdateDot == null) return;
        boolean show = prefs != null && prefs.getBoolean(U.P_AUTO_UPD_CHECK, true) && Updater.hasUpdate(this);
        settingsUpdateDot.setBackground(V.shape(V.cinemaAccent(), 3.5f, 0xCC0A0D14));
        settingsUpdateDot.setVisibility(show ? View.VISIBLE : View.GONE);
        refreshUpdatePill();
    }

    private void refreshSettingsButtonIcon() {
        if (settingsGearIcon == null || settingsCustomIcon == null) return;
        Drawable custom = Apps.loadCustomIcon(this, Apps.ICON_SETTINGS);
        if (custom != null) {
            settingsCustomIcon.setImageDrawable(custom);
            settingsCustomIcon.setVisibility(View.VISIBLE);
            settingsGearIcon.setVisibility(View.GONE);
        } else {
            settingsCustomIcon.setImageDrawable(null);
            settingsCustomIcon.setVisibility(View.GONE);
            settingsGearIcon.setVisibility(View.VISIBLE);
        }
    }

    private void startVoiceSearch() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            try {
                requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, REQ_MIC_PERM);
            } catch (Throwable t) {
                Say.show(this, Tr.s(R.string.hm_mic_app_info), Toast.LENGTH_LONG);
            }
            return;
        }
        if (searchSheet != null && android.speech.SpeechRecognizer.isRecognitionAvailable(this)) {
            searchSheet.toggleVoiceListening();
            updateAtmospherePause(); // a held Search opens the sheet here (1.9.1)
            return;
        }
        try {
            Intent vi = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            vi.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            vi.putExtra(android.speech.RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
            vi.putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 5);
            vi.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, Tr.s(R.string.voice_prompt_home));
            startActivityForResult(vi, REQ_VOICE);
        } catch (Throwable t) {
            Say.show(this, Tr.s(R.string.hm_voice_missing), Toast.LENGTH_SHORT);
        }
    }

    // ------------------------------------------------------------------ the HDMI button after a restart (1.9.0)
    // GitHub #18 (a Xiaomi Google TV, Android 11): at boot Vesper can start before the TV has registered its HDMI
    // inputs, and the top bar was built without the button until something built Home again. Android says when an
    // input comes or goes: the button shows or hides then, without building Home again (Codex, 21 Dec: a rebuild would
    // close Search or Details and could move the highlight).

    private TvInputManager.TvInputCallback inputsChanged;
    /** The top bar's HDMI button: always made, shown only while {@link #showHdmi}. */
    private View hdmiBtn;

    private void watchInputs() {
        try {
            TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
            if (tim != null) {
                TvInputManager.TvInputCallback cb = new TvInputManager.TvInputCallback() {
                    @Override public void onInputAdded(String id) { hdmiCheck(); }
                    @Override public void onInputRemoved(String id) { hdmiCheck(); }
                    @Override public void onInputUpdated(String id) { hdmiCheck(); }
                };
                tim.registerCallback(cb, U.MAIN);
                inputsChanged = cb;
            }
        } catch (Throwable ignored) { // no TV inputs on this box: nothing to listen to
        }
        U.MAIN.post(this::hdmiCheck); // an input that came between building the bar and listening
    }

    private void unwatchInputs() {
        if (inputsChanged == null) return;
        try {
            TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
            if (tim != null) tim.unregisterCallback(inputsChanged);
        } catch (Throwable ignored) {
        }
        inputsChanged = null;
    }

    /** Shows or hides the HDMI button when an input coming or going changed whether it belongs there. */
    private void hdmiCheck() {
        if (isFinishing() || isDestroyed() || prefs == null || hdmiBtn == null) return;
        boolean show = prefs.getBoolean(U.P_HDMI_BUTTON, true) && hasHdmiInput(this);
        if (show == showHdmi) return;
        showHdmi = show;
        if (!show && hdmiBtn.hasFocus() && settingsBtnView != null) settingsBtnView.requestFocus(); // its neighbour
        hdmiBtn.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    /** This TV has HDMI inputs (an XGIMI projector always): Home can show its HDMI button, Settings its switch. */
    static boolean hasHdmiInput(Context c) {
        if (U.isXgimi()) return true;
        try {
            TvInputManager tim = (TvInputManager) c.getSystemService(TV_INPUT_SERVICE);
            if (tim != null) for (TvInputInfo info : tim.getTvInputList()) {
                if (info.isPassthroughInput() && info.getType() == TvInputInfo.TYPE_HDMI) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    /** Original clear navigation glass with Cinema Glass's neutral focus edge. */
    private View glassIconButton(final Icon icon, String label, final float sizeDp, View.OnClickListener onClick) {
        final FrameLayout b = new FrameLayout(this);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        b.setContentDescription(label);
        final float r = sizeDp / 2f;
        final Glass.Panel glassBg = new Glass.Panel(b, V.dp(r) / U.k, TOP_GLASS, 14);
        glassBg.setEdge(TOP_BAR_EDGE);
        final Drawable idle = Finish.onPicture(b, V.dpf(r), false, glassBg);
        b.setBackground(idle);
        b.setElevation(0f);
        // Same 12dp glyph as before; the padding gives its shadow room so it is not cut off.
        icon.setPadding(V.dp(3), V.dp(3), V.dp(3), V.dp(3));
        b.addView(icon, U.flp(V.dp(18), V.dp(18), Gravity.CENTER));
        icon.setColor(V.TEXT);
        icon.setShadow(V.dpf(3), V.dpf(1), 0x80000000); // same shadow as the clock text
        b.setOnFocusChangeListener((v, has) -> {
            b.setBackground(has ? focusGlass(b, V.dpf(r)) : idle);
            b.animate().scaleX(cardZoom(b, has)).scaleY(cardZoom(b, has)).setDuration(focusMs()).start();
            lightFocus(b, has, -1f);
            iconMove(icon, has);
            topBarFocus(has);
        });
        b.setOnClickListener(onClick);
        return b;
    }

    private LinearLayout.LayoutParams lp(int w, int h, float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(V.dp(l), V.dp(t), V.dp(r), V.dp(b));
        return p;
    }

    // ------------------------------------------------------------------ hero

    /** Top of the bar, in px. */
    private static int barTop() { return V.px(26 + (EDGE - 48) / 2); }

    /** Top of the Classic layout's column, in px: under the bar, with a 10 dp gap (at the bar's own top while {@link #titleHigh}). */
    private static int classicTop() { return barTop() + V.dp(28 + 10); }

    private void buildHero(LinearLayout col) {
        FitHero fitHero = new FitHero(this);
        fitHero.topLimit = classicTop();
        hero = fitHero;
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(V.px(EDGE), 0, V.px(EDGE), 0);
        heroLabel = V.caps(this, "", 10, V.cinemaAccent());
        heroLabel.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        if (!cinemaDock) { // one line, as it can stand next to the clock (1.10)
            heroLabel.setMaxLines(1);
            heroLabel.setEllipsize(TextUtils.TruncateAt.END);
        }
        hero.addView(heroLabel, lp(U.WRAP, U.WRAP, 0, 0, 0, 0)); // as wide as its words: across the whole column a limit wouldn't count
        heroLogo = V.image(this, ImageView.ScaleType.FIT_START);
        heroLogo.setAdjustViewBounds(true);
        heroLogo.setMaxHeight(V.dp(V.still(92)));
        heroLogo.setMaxWidth(V.dp(V.still(440)));
        heroLogo.setVisibility(View.GONE);
        hero.addView(heroLogo, lp(U.WRAP, U.WRAP, 0, 8, 0, 0));
        heroTitle = V.text(this, "", V.still(42), 800, V.TEXT);
        heroTitle.setLetterSpacing(-0.03f);
        heroTitle.setMaxLines(2);
        heroTitle.setEllipsize(TextUtils.TruncateAt.END);
        heroTitle.setLineSpacing(0, 0.94f);
        heroTitle.setMaxWidth(V.dp(V.still(560)));
        heroTitle.setShadowLayer(V.dpf(12), 0, V.dpf(2.5f), 0xBF000000);
        hero.addView(heroTitle, lp(U.WRAP, U.WRAP, 0, 6, 0, 0));
        heroLine = V.text(this, "", 13.5f, 400, U.alpha(V.TEXT, 0.85f));
        V.ellipsize(heroLine);
        heroLine.setMaxWidth(V.dp(560));
        heroLine.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        heroLineRow = U.row(this);
        heroLineRow.setGravity(Gravity.CENTER_VERTICAL);
        heroLineRow.addView(heroLine);
        heroChips = U.row(this);
        heroChips.setGravity(Gravity.CENTER_VERTICAL);
        heroChips.setVisibility(View.GONE);
        heroLineRow.addView(heroChips, lp(U.WRAP, U.WRAP, 10, 0, 0, 0));
        hero.addView(heroLineRow, lp(U.WRAP, U.WRAP, 0, 7, 0, 0));
        heroProgRow = U.row(this);
        FrameLayout track = new FrameLayout(this);
        track.setBackground(V.shape(0x40FFFFFF, 2, 0));
        heroProgFill = new View(this);
        heroProgFill.setBackground(V.shape(V.cinemaAccent(), 2, 0));
        heroProgFill.setPivotX(0);
        track.addView(heroProgFill, new FrameLayout.LayoutParams(V.dp(120), U.MATCH));
        heroProgRow.addView(track, new LinearLayout.LayoutParams(V.dp(120), V.dp(2.5f)));
        heroRemaining = V.text(this, "", 11, 400, U.alpha(V.TEXT, 0.8f));
        heroRemaining.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        heroProgRow.addView(heroRemaining, lp(U.WRAP, U.WRAP, 9, 0, 0, 0));
        hero.addView(heroProgRow, lp(U.WRAP, U.WRAP, 0, 9, 0, 0));
        buildSpotlight();
        // Classic: all the room over the rows (1.10.1). A title that fades is drawn no further than its box, so it stands inside it
        col.addView(hero, cinemaDock ? new LinearLayout.LayoutParams(U.MATCH, V.dp(180))
                : new LinearLayout.LayoutParams(U.MATCH, 0, 1f));
        hero.setGravity(Gravity.BOTTOM);
    }

    /** With the arrow still down after {@code ms} you may be holding it, and only pass this title: it doesn't fill the screen yet. Longer than Android waits before it repeats. */
    static boolean passing(boolean down, long ms) { return down && ms < 650; }

    /** Hero text glides in: old fades out quickly, new fades in and rises 12 dp. */
    private Runnable pendingHero;

    private void setHero(final Object key, final String label, final String title, final String logoUrl, final String line,
                         final float progress, final String remaining, final String art) {
        afterChoosing = null; // this one is newer
        if (backBeforeLive(heroKey, pendingHeroKey, key)) heroKey = null; // Live TV's picture may be up: the title comes back whole
        if (key != null && key.equals(heroKey)) {
            if (pendingHero != null) U.MAIN.removeCallbacks(pendingHero);
            pendingHeroKey = null;
            syncHeroEyebrow(key);
            return;
        }
        if (pendingHero != null) U.MAIN.removeCallbacks(pendingHero);
        pendingHeroKey = key;
        final boolean turn = byItself;
        final long since = SystemClock.uptimeMillis();
        pendingHero = new Runnable() {
            @Override public void run() {
                if (!turn && passing(dpadDown, SystemClock.uptimeMillis() - since)) {
                    U.MAIN.postDelayed(this, 40);
                    return;
                }
                byItself = turn;
                setHeroNow(key, label, title, logoUrl, line, progress, remaining, art, false);
                byItself = false;
            }
        };
        U.MAIN.postDelayed(pendingHero, heroKey == null && "greet".equals(key) ? 0 : 140);
    }

    /** A film, a series or one of your collections: its name in the book letter. Not the greeting, a card, a service, Live TV or a game. */
    static boolean bookName(Object key) {
        return key instanceof String && !"greet".equals(key) && !OFF_CARD.equals(key) && !((String) key).startsWith("svc:") && !((String) key).startsWith("gm:");
    }

    /** The hero as last shown, to put back as it was when a theme change rebuilds Home. */
    private static final class HeroState {
        final Object key;
        final String label, title, logoUrl, line, remaining, art;
        final float progress;

        HeroState(Object key, String label, String title, String logoUrl, String line, float progress,
                  String remaining, String art) {
            this.key = key; this.label = label; this.title = title; this.logoUrl = logoUrl; this.line = line;
            this.progress = progress; this.remaining = remaining; this.art = art;
        }
    }
    private HeroState lastHero;

    /** Nobody asked for this film: the Spotlight's own turn. */
    private boolean byItself;
    /** The title ({@link #heroToken}) that waits for its picture, with the one before it still up (0: none), and what writes it. */
    private int nameWaits;
    private Runnable nameNext;
    /** In the picture's own time ({@link HeroWall#TOGETHER_MS}): the old name goes, the new one comes. One that's late or missing keeps it waiting no longer than the last. */
    private static final int NAME_OUT_MS = 360, NAME_IN_MS = HeroWall.TOGETHER_MS - NAME_OUT_MS, NAME_LATEST_MS = 2500;

    /** The picture and the name as one: only when Vesper changes the film itself, with a new picture. More info stays where it is. */
    static boolean together(boolean byItself, boolean instant, boolean still, boolean wallpapers, boolean ambient, String art, String was) {
        return byItself && !instant && !still && !wallpapers && !ambient && art != null && !art.isEmpty() && !art.equals(was);
    }

    private void nameUp(final int token) {
        if (nameWaits != token || token != heroToken) return;
        nameWaits = 0;
        fadeName(0f, NAME_OUT_MS, nameNext);
        nameNext = null;
    }

    private void fadeName(float to, int ms, Runnable end) {
        for (View v : nameParts()) {
            v.animate().alpha(to).setDuration(ms).setInterpolator(new AccelerateDecelerateInterpolator()).withLayer().withEndAction(v == heroLabel ? end : null).start();
        }
    }

    private View[] nameParts() { return new View[] {heroLabel, heroLogo, heroTitle, heroLineRow, heroProgRow}; }

    private void wholeName() {
        for (View v : nameParts()) {
            v.animate().cancel();
            v.setAlpha(1f);
        }
    }
    /** Minimalist mode: what still has its words under the title. A card, the greeting and Live TV say something you can't see elsewhere; a film's are on its page. */
    static boolean saysMore(Object key) { return "greet".equals(key) || OFF_CARD.equals(key) || "svc:live".equals(key); }

    /** Colour taken from the artwork now shown (null = none, or artwork colours are off). */
    private Integer lastArtRaw;

    /** instant: show the text at once, without the fade out and glide in (a restyle putting back the same title). */
    private void setHeroNow(Object key, String label, String title, String logoUrl, String line,
                            float progress, String remaining, String art, boolean instant) {
        if (key != null && key.equals(heroKey)) return;
        if (chooser != null) { // Home changed under it: the title waits until you're done (1.10.1)
            afterChoosing = new HeroState(key, label, title, logoUrl, line, progress, remaining, art);
            return;
        }
        heroKey = key;
        lastHero = new HeroState(key, label, title, logoUrl, line, progress, remaining, art);
        if (key != null && key.equals(pendingHeroKey)) pendingHeroKey = null;
        final int token = ++heroToken;
        final Nuvio.Item renderTrendItem = findTrendItem(key);
        final boolean together = together(byItself, instant, reducedMotion, wallpaperMode(), ambient, art, lastArt);
        nameWaits = together ? token : 0;
        nameNext = null;
        hero.animate().cancel();
        final Runnable apply = () -> {
            if (token != heroToken) return;
            shownToken = token;
            displayedHeroKey = key;
            displayedTrendItem = renderTrendItem;
            heroLabel.setText(label);
            syncHeroEyebrow(key);
            heroLabel.setTextColor(V.cinemaAccent());
            V.name(heroTitle, title, bookName(key), -0.03f);
            sizeHeroTitle(title);
            heroTitle.setVisibility(View.VISIBLE);
            heroLogo.setVisibility(View.GONE);
            heroLogo.setImageDrawable(null);
            heroLogoUrl = null;
            heroLine.setText(line == null ? "" : line);
            U.gone(heroLine, TextUtils.isEmpty(line));
            offCardSeen();
            fillHeroChips("svc:live".equals(key) ? liveChips : null);
            final boolean bare = minimal && !cinemaDock && !saysMore(key);
            U.gone(heroLineRow, bare || TextUtils.isEmpty(line) && heroChips.getVisibility() != View.VISIBLE);
            heroProgRow.setVisibility(!bare && (progress > 0 || !TextUtils.isEmpty(remaining)) ? View.VISIBLE : View.GONE);
            heroProgFill.setScaleX(Math.max(0.01f, progress));
            heroProgFill.setVisibility(progress > 0 ? View.VISIBLE : View.INVISIBLE);
            ((View) heroProgFill.getParent()).setVisibility(progress > 0 ? View.VISIBLE : View.GONE);
            heroRemaining.setText(remaining == null ? "" : remaining);
            boolean isTrend = key instanceof String && ((String) key).startsWith("trend:");
            if (minimal && isTrend) { // the logo speaks for itself (its name in words when it has none)
                heroLineRow.setVisibility(View.GONE);
                heroProgRow.setVisibility(View.GONE);
            }
            if (isTrend) updateSpotDots();
            heroLogo.setMaxHeight(V.dp(V.still(heroLogoMax(isTrend))));
            if (spotRow != null) {
                spotRow.setVisibility(infoTop ? (spotlightExpanded ? View.VISIBLE : View.GONE) : (isTrend || ("greet".equals(key) && (setupCard || offCard)) || OFF_CARD.equals(key) || (spotBtn != null && spotBtn.hasFocus()) ? View.VISIBLE : bare ? View.INVISIBLE : View.GONE)); // Minimalist mode keeps its room
            }
            if (instant) {
                hero.setTranslationY(0);
                hero.setAlpha(ambient ? 0f : 1f);
            } else if (!together) hero.setTranslationY(V.dpf(12));
            if (!together) wholeName();
            String effectiveLogo = logoUrl;
            if (TextUtils.isEmpty(effectiveLogo) && isTrend) effectiveLogo = trendLogo(key);
            else if (TextUtils.isEmpty(effectiveLogo) && titleOf(key) != null) effectiveLogo = titleOf(key).logo; // it came while the title before this one faded out
            if (!instant) {
                final long written = SystemClock.uptimeMillis();
                logoAwaited = () -> {
                    logoAwaited = null;
                    if (token != heroToken) return;
                    if (together) fadeName(1f, NAME_IN_MS - (int) Math.min(LOGO_WAIT_MS, SystemClock.uptimeMillis() - written), null); // with a slow logo quicker: there with the picture all the same
                    else hero.animate().alpha(ambient ? 0f : 1f).translationY(0).setStartDelay(60).setDuration(420)
                            .setInterpolator(new DecelerateInterpolator(1.6f)).withLayer().start();
                };
                if (TextUtils.isEmpty(effectiveLogo)) logoAwaited.run();
                else { // its logo is nearly always here in a moment: not the letters first, and then that in their place
                    final Runnable wait = logoAwaited;
                    U.MAIN.postDelayed(() -> { if (logoAwaited == wait) wait.run(); }, LOGO_WAIT_MS);
                }
            } else logoAwaited = null;
            if (!TextUtils.isEmpty(effectiveLogo)) loadHeroLogo(effectiveLogo);
        };
        if (instant) apply.run();
        else if (together) { // the one before it stays until the picture is here
            hero.setAlpha(1f);
            hero.setTranslationY(0);
            wholeName();
            nameNext = apply;
            U.MAIN.postDelayed(() -> nameUp(token), NAME_LATEST_MS);
            String soon = TextUtils.isEmpty(logoUrl) ? trendLogo(key) : logoUrl; // ready by then
            if (!TextUtils.isEmpty(soon)) LogoFit.name(this, soon, V.dp(V.still(440)), V.dp(V.still(heroLogoMax(true))), false, Img.Lane.HERO, this, null, bm -> {});
        } else hero.animate().alpha(0f).setDuration(140).withLayer().withEndAction(apply).start();
        // With your wallpapers as the backdrop, the title in focus changes only the text.
        if (wallpaperMode()) return;
        behindFolder++;
        if (isFolder(key)) folderBackdrop(key, art, token);
        else if (!TextUtils.isEmpty(art)) showBackdrop(key, art, token);
        else artComing = false; // the one before it isn't wanted any more
    }

    // ------------------------------------------------------------------ behind a folder of your collections (1.10.1)

    /** Goes up when a wall of posters on its way isn't wanted any more: another highlight, Home left, Ambient, another file. */
    private volatile int behindFolder;
    /** So long on a folder before its wall is made: nothing for one you only pass. */
    private static final int FOLDER_REST_MS = 700;

    static boolean isFolder(Object key) { return key instanceof String && ((String) key).startsWith("co:"); }

    /** Its own picture, as ever; when that's only a glow, or missing, the wall of its films ({@link Collage}): at once when it's there, else once it's made. */
    private void folderBackdrop(final Object key, final String art, final int token) {
        showBackdrop(key, TextUtils.isEmpty(art) ? Collage.PLAIN : art, token);
        folderWall(key, token);
    }

    private void folderWall(final Object key, final int token) {
        final int turn = ++behindFolder;
        final Context app = getApplicationContext();
        final int width = U.lowRam(this) || U.midRam(this) ? 1280 : 1920;
        final java.util.function.Consumer<String> up = art -> {
            if (art.equals(lastArt)) return;
            showBackdrop(key, art, token);
        };
        U.ART.execute(() -> {
            final Collage.Wall wall = Collage.look(app, ((String) key).substring(3), width);
            if (wall == null || wall.real) return;
            U.MAIN.post(() -> {
                if (turn != behindFolder) return;
                if (wall.ready != null) up.accept(wall.ready);
                else U.MAIN.postDelayed(() -> {
                    if (turn == behindFolder) Collage.make(app, wall, () -> turn == behindFolder, up);
                }, FOLDER_REST_MS);
            });
        });
    }

    /** Back on Home, or out of Ambient: a folder's wall that wasn't there yet, or the one of the films it has by now. */
    private void folderAgain() {
        if (isFolder(heroKey) && !wallpaperMode() && !ambient) folderWall(heroKey, heroToken);
    }

    /** The folder's own picture, or the plain one where it has none. */
    private String folderOwn() { return lastHero == null || TextUtils.isEmpty(lastHero.art) ? Collage.PLAIN : lastHero.art; }

    /** What comes when {@code art} doesn't load behind a folder ({@code own}: its own picture): that one, else plain, never the title before it. */
    static List<String> insteadBehind(String art, String own) {
        List<String> l = new ArrayList<>();
        for (String a : new String[] {own, Collage.PLAIN}) if (!a.equals(art) && !l.contains(a)) l.add(a);
        return l;
    }

    private List<String> instead(String art) {
        return isFolder(heroKey) ? insteadBehind(art, folderOwn()) : insteadOf(backdropFallback, art);
    }

    /** Whether to ask for {@code art} again: a folder's own picture always, as one with nothing to stand in for it. */
    private boolean askAgain(String art, List<String> instead, long now) {
        return instead.isEmpty() || isFolder(heroKey) && art.equals(folderOwn()) || backdropFailures.retry(art, now);
    }

    /** What comes by itself behind a folder doesn't come up over Ambient, nor behind another app: what was up stays, and {@link #folderAgain} asks for it. */
    private boolean wallWaits(String art) {
        if (!isFolder(heroKey) || art.equals(folderOwn()) || started && !ambient) return false;
        artComing = false;
        lastArt = folderOwn();
        return true;
    }

    // ------------------------------------------------------------------ your wallpapers

    /** This profile shows its own wallpapers as the backdrop (Look & feel), and there are some on the TV. */
    private boolean wallpaperMode() {
        return prefs != null && !wallpapers.isEmpty()
                && Wallpapers.MODE_PHOTOS.equals(prefs.getString(Wallpapers.P_MODE, Wallpapers.MODE_TITLES));
    }

    /** Shows the wallpaper on screen again (next: another one) as the backdrop, with its colours. */
    private void showWallpaper(boolean next) {
        String id = !next && wpShownId != null && wallpapers.contains(wpShownId) ? wpShownId
                : Wallpapers.next(wallpapers, wpShownId, wpRandom);
        showWallpaperId(id);
    }

    private void showWallpaperId(final String id) {
        if (wall == null || id == null) return;
        if (picturesAway()) { // shown by restorePictures when Home is back
            wpShownId = id;
            return;
        }
        final String uri = Wallpapers.uri(this, id);
        if (uri == null) return;
        final int token = ++wpToken;
        wpAsked = artComing = true;
        wpShownId = id;
        wpShownAt = System.currentTimeMillis();
        final boolean useArtColours = prefs.getBoolean("art_colours", true);
        // through the picture lanes like the films' backdrops: first in line, and a newer one replaces it
        Img.load(this, uri, WALL_W, Img.Lane.HERO, this, backdropSlot, bm -> {
            if (token != wpToken) return;
            if (bm == null) { // can't be read: wpAsked stays, so the films come back when wallpapers go off
                artComing = false;
                return;
            }
            U.ART.execute(() -> {
                final Integer rawColor = useArtColours ? ArtColor.extract(bm) : null;
                final Bitmap glowBm = rawColor == null ? null : Shade.bakeGlow(Shade.GLOW_W, Shade.GLOW_H, ArtColor.asGlow(rawColor));
                final int[] px = sample(bm);
                final Tone.Levels t = Tone.of(px, Tone.SAMPLE_W, Tone.SAMPLE_H);
                final float[] dark = useArtColours ? Tone.ownDark(px, Tone.SAMPLE_W, Tone.SAMPLE_H) : null;
                U.MAIN.post(() -> {
                    if (token != wpToken || wall == null || !wallpaperMode() || isDestroyed() || picturesAway()) return;
                    if (ambient && ambientArtShown) return; // the Art-Frame has the backdrop
                    showOnWall(bm, 0, null);
                    wpActive = true;
                    wpAsked = artComing = false;
                    if (root.getBackground() != null) root.setBackground(null);
                    setShadeLevel(1f);
                    setTextShade(t);
                    ownDark = dark;
                    if (useArtColours) setAccent(rawColor, glowBm);
                    else lastArtRaw = null;
                });
            });
        });
    }

    /** Wallpapers added or removed on the phone, or this profile turned them on or off (Look & feel). */
    private void wallpapersChanged() {
        List<String> before = wallpapers;
        wallpapers = Wallpapers.ids(this);
        if (wallpaperMode()) {
            String added = null;
            for (String id : wallpapers) if (!before.contains(id)) added = id; // the newest upload
            if (picturesAway()) {
                // uploads while Home is away with its pictures let go: restorePictures shows the newest on return
                if (added != null) wpShownId = added;
                return;
            }
            if (added != null) showWallpaperId(added); // see it at once
            else if (!wpActive || !wallpapers.contains(wpShownId)) showWallpaper(false);
        } else if (leavingWallpapers(false, wpActive, wpAsked)) {
            leaveWallpapers();
        }
    }

    /** Wallpapers are off now and one is up or still on its way: back to the film (or Live TV) in focus. */
    static boolean leavingWallpapers(boolean wallpaperMode, boolean shown, boolean asked) {
        return !wallpaperMode && (shown || asked);
    }

    /** Back to the films and series after wallpapers: the backdrop of the title (or Live TV) in focus. */
    private void leaveWallpapers() {
        wpToken++;
        wpActive = false;
        wpAsked = false;
        artComing = false; // the wallpaper's; a film asked for now says so itself
        if ("svc:live".equals(heroKey)) showLiveBackdrop();
        else if (skyDue()) showSky();
        else if (lastHero != null && isFolder(lastHero.key)) folderBackdrop(lastHero.key, lastHero.art, heroToken);
        else if (lastHero != null && !TextUtils.isEmpty(lastHero.art)) showBackdrop(lastHero.key, lastHero.art, heroToken);
    }

    /** A picture for the whole screen; behind a folder without one it's plain. */
    private void wallPicture(String url, Object slot, boolean download, Img.Cb cb) {
        if (Collage.PLAIN.equals(url)) cb.done(Collage.plainPicture());
        else Img.load(this, url, WALL_W, Img.Lane.HERO, this, slot, download, cb);
    }

    /** The backdrop of the title (or service) in focus, once focus has rested on it. */
    private void showBackdrop(final Object key, final String art, final int token) {
        final Nuvio.Item title = titleOf(key);
        lastArt = art;
        lastArtTitle = title;
        artComing = true;
        U.MAIN.removeCallbacks(nextBackdrop); // the next one first waits for this one
        // Full-screen fades are the heaviest thing this GPU draws, so the backdrop only changes once
        // focus has rested; flicking along a row moves just the text. The colour glow follows after
        // the backdrop has finished fading, never at the same time.
        final boolean first = wall == null || !wall.hasImage();
        final boolean useArtColours = prefs.getBoolean("art_colours", true);
        final boolean brightSvc = prefs.getBoolean(U.P_BRIGHT_SVC, false)
                && key instanceof String && ((String) key).startsWith("svc:");
        U.MAIN.postDelayed(() -> {
            // Wallpapers turned on while this waited (a profile switch, Look & feel): asking now would take the
            // wallpaper's place in the shared slot and leave the old picture up (1.6.0-beta.5). Live TV's own picture
            // is up (the highlight moved there): a film's or service's never takes its place.
            // Or a folder's wall was there after all; Another picture asks for this one itself.
            if (token != heroToken || wallpaperMode() || liveHeroUp() || chooser != null || !art.equals(lastArt) || wallWaits(art)) return;
            // Through the picture lanes (1.6.0-beta.3): first in line, from disk without waiting behind downloads,
            // a newer backdrop or wallpaper replaces this request, and a profile switch or Home closing drops it.
            askAboutText(title);
            final List<String> instead = instead(art);
            final long now = android.os.SystemClock.elapsedRealtime();
            final boolean retry = askAgain(art, instead, now);
            backdropPictures(art, instead, retry, new BackdropSource<Bitmap>() {
                @Override public void load(String url, boolean download, java.util.function.Consumer<Bitmap> done) {
                    wallPicture(url, backdropSlot, download, bm -> {
                        if (token != heroToken) return;
                        if (bm != null) cameArt = url;
                        done.accept(bm);
                    });
                }
                @Override public void show(Bitmap bm) {
                    final int fade = nameWaits == token ? HeroWall.TOGETHER_MS : 0;
                    U.ART.execute(() -> postBackdrop(bm, art, title, token, 0, null, useArtColours, brightSvc, fade, () -> nameUp(token)));
                }
                @Override public void none() {
                    if (token == heroToken) artComing = false;
                    nameUp(token);
                }
            }, found -> {
                artMissed = found ? null : art;
                if (!instead.isEmpty() && (retry || found)) backdropFailures.record(art, now, found);
            });
        }, first ? 0 : nameWaits == token ? 120 : 420);
    }

    /**
     * Whether the picture you rest on has text on it, or there's a sharper one, for the next time (1.9.3, 1.10.1). A title
     * whose logo isn't known yet is asked about along with that.
     */
    private void askAboutText(final Nuvio.Item it) {
        if (it == null || FilmPictures.known(it, SpotSource.picture(it)) || TextUtils.isEmpty(it.logo) && FilmPictures.known(it)) return;
        final Context c = getApplicationContext();
        U.IO.execute(() -> Streaming.askPictures(c, it));
    }

    /**
     * The film's picture back on the wall, or what stood in for it: Home had let go of its pictures ({@code away}), or
     * Ambient showed another film.
     */
    private void filmAgain(final boolean away) {
        final String art = lastArt;
        final int token = heroToken;
        final Nuvio.Item title = lastArtTitle;
        final List<String> instead = instead(art);
        final long now = android.os.SystemClock.elapsedRealtime();
        final boolean retry = askAgain(art, instead, now);
        if (away) artComing = true;
        backdropPictures(art, instead, retry, new BackdropSource<Bitmap>() {
            @Override public void load(String url, boolean download, java.util.function.Consumer<Bitmap> done) { // a newer one replaces it, as everywhere
                wallPicture(url, away ? backdropSlot : null, download, bm -> {
                    if (token != heroToken) return;
                    if (bm != null) cameArt = url;
                    done.accept(bm);
                });
            }
            @Override public void show(Bitmap bm) {
                none();
                if (wall != null && !picturesAway() && (away ? !wall.hasImage() : !ambient)) showOnWall(bm, 0, title);
            }
            @Override public void none() {
                if (away) artComing = false; // here, or not to be had
            }
        }, found -> {
            if (!instead.isEmpty() && (retry || found)) backdropFailures.record(art, now, found);
        });
    }

    /**
     * The Spotlight's next picture comes while the one before it is up (1.9.2), so it's there when the film changes:
     * exactly what {@link #showBackdrop} will ask for, after everything a screen waits for ({@link Img.Lane#AHEAD}).
     * It takes the second place the backdrops' cache has ({@link Img.Split}). On a low-RAM TV it's only downloaded, not
     * made ready in memory.
     */
    private void loadNextBackdrop() {
        if (!backdropAhead(isTrendKey(heroKey), trend.size(), wallpaperMode(), picturesAway() || !started, ambient)) return;
        final String art = heroArt(trend.get((trendIdx + 1) % trend.size()));
        if (TextUtils.isEmpty(art)) return;
        final List<String> instead = insteadOf(backdropFallback, art);
        final long now = android.os.SystemClock.elapsedRealtime();
        final boolean retry = instead.isEmpty() || backdropFailures.retry(art, now);
        if (U.lowRam(this)) {
            Img.toDisk(this, retry ? art : instead.get(0));
            return;
        }
        backdropPictures(art, instead, retry, new BackdropSource<Bitmap>() {
            @Override public void load(String url, boolean download, java.util.function.Consumer<Bitmap> done) {
                Img.load(HomeActivity.this, url, WALL_W, Img.Lane.AHEAD, HomeActivity.this, null, download, done::accept);
            }
            @Override public void show(Bitmap bm) {} // it waits in the cache
        }, found -> {
            if (!instead.isEmpty() && (retry || found)) backdropFailures.record(art, now, found);
        });
    }

    private final Runnable nextBackdrop = this::loadNextBackdrop;
    /** After the picture's own fade, and the colour glow that follows it. */
    private static final int NEXT_BACKDROP_MS = 1500;

    /** Whether the next film's picture is fetched ahead: only while the Spotlight is what you see and changes the backdrop. */
    static boolean backdropAhead(boolean spotlightUp, int films, boolean wallpapers, boolean away, boolean ambient) {
        return spotlightUp && films > 1 && !wallpapers && !away && !ambient;
    }

    /** The one full-screen picture on its way (a backdrop or a wallpaper): a newer request replaces it in the lanes. */
    private final Object backdropSlot = new Object();

    interface BackdropSource<T> {
        /** {@code url}'s picture, or null; {@code download} false: only one already on the TV. */
        void load(String url, boolean download, java.util.function.Consumer<T> done);
        void show(T picture);
        /** Neither the backdrop nor the poster is to be had: nothing is on its way any more. */
        default void none() {}
    }

    /**
     * The backdrop (from disk, or the network unless it failed in the last five minutes); the poster only when there
     * is none. Not the poster first: a 182 px poster shown full screen and then replaced is the blocky flash this
     * backdrop is meant to avoid, and HeroWall.show snaps a half-faded layer to full before the next fade.
     * {@code others}: what comes instead, one after the other until one loads ({@link #insteadOf}).
     * {@code found} hears whether the backdrop itself came.
     */
    static <T> void backdropPictures(String primary, final List<String> others, boolean retry, final BackdropSource<T> source,
                                     final java.util.function.Consumer<Boolean> found) {
        source.load(primary, retry, picture -> {
            if (picture != null) {
                source.show(picture);
                found.accept(true);
                return;
            }
            nextPicture(others, 0, source);
            found.accept(false);
        });
    }

    private static <T> void nextPicture(final List<String> others, final int at, final BackdropSource<T> source) {
        if (at >= others.size()) source.none();
        else source.load(others.get(at), true, picture -> { if (picture != null) source.show(picture); else nextPicture(others, at + 1, source); });
    }

    /** What comes when {@code art} doesn't load, in order: the same picture with text on it, then its app's own (1.9.3). */
    static List<String> insteadOf(Map<String, String> fallback, String art) {
        List<String> l = new ArrayList<>();
        for (String a = fallback.get(art); a != null && !a.equals(art) && !l.contains(a); a = fallback.get(a)) l.add(a);
        return l;
    }

    /** Bounded, memory-only retry suppression for optional public backdrops. */
    static final class BackdropFailures {
        static final long RETRY_MS = 5 * 60_000L;
        private final LinkedHashMap<String, Long> until = new LinkedHashMap<String, Long>(16, .75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, Long> e) { return size() > 48; }
        };
        synchronized boolean retry(String url, long now) {
            Long at = until.get(url);
            return at == null || now >= at;
        }
        synchronized void record(String url, long now, boolean found) {
            if (found) until.remove(url); else until.put(url, now + RETRY_MS);
        }
        synchronized int size() { return until.size(); }
        synchronized void clear() { until.clear(); }
    }

    private final BackdropFailures backdropFailures = new BackdropFailures();

    /** On U.ART; every UI publication retains the hero and lifecycle guards. {@code up}: run once it's on the wall. */
    private void postBackdrop(final Bitmap bm, final String art, final Nuvio.Item title, final int token, final int turn, final String got, boolean useArtColours, boolean brightSvc, final int fadeMs, final Runnable up) {
        // a wall of posters has its folder's colour, not one of theirs (1.10.1)
        final Integer rawColor = !useArtColours ? null : Collage.is(art) ? Collage.colour(art) : ArtColor.extract(bm);
        final Bitmap glowBm = rawColor == null ? null : Shade.bakeGlow(Shade.GLOW_W, Shade.GLOW_H, ArtColor.asGlow(rawColor));
        final int[] px = sample(bm);
        final Tone.Levels t = Tone.of(px, Tone.SAMPLE_W, Tone.SAMPLE_H);
        final float[] dark = useArtColours ? Tone.ownDark(px, Tone.SAMPLE_W, Tone.SAMPLE_H) : null;
        U.MAIN.post(() -> {
            if (token != heroToken || wallpaperMode() || picturesAway() || liveHeroUp() || wallWaits(art)) return;
            // you went on, or back, while its colours were worked out (turn: one of Another picture, which asks for its own)
            if (turn == 0 ? chooser != null || !art.equals(lastArt) : turn != pictureTurn) return;
            artComing = false;
            if (turn != 0) { // now, not before: one you go past never becomes Home's picture
                lastArt = art;
                lastArtTitle = title;
                cameArt = got;
            }
            if (wall != null) {
                if (!ambient || !ambientArtShown) showOnWall(bm, fadeMs, title); // Ambient shows another film by now: Home asks for its own again after it, in these colours
                wpActive = false;
                wpAsked = false;
                if (root.getBackground() != null) root.setBackground(null);
                setShadeLevel(brightSvc ? 0.55f : 1f);
                setTextShade(t);
                U.MAIN.removeCallbacks(nextBackdrop);
                U.MAIN.postDelayed(nextBackdrop, NEXT_BACKDROP_MS);
            }
            ownDark = dark;
            if (useArtColours) setAccent(rawColor, glowBm);
            else lastArtRaw = null;
            if (up != null) up.run();
        });
    }

    private void setShadeLevel(float level) {
        if (level == shadeLevel) return;
        shadeLevel = level;
        if (ambient || shade == null) return;
        shade.animate().cancel();
        shade.animate().alpha(level).setDuration(700).start();
        if (heroScrim != null) {
            heroScrim.animate().cancel();
            heroScrim.animate().alpha(heroScrimAlpha()).setDuration(700).start();
        }
    }

    /** The hero's scrim: full behind a brighter service wall, else as much as the backdrop's brightness asks where the title is. */
    private float heroScrimAlpha() {
        return Math.max(shadeLevel < 0.9f ? 1f : 0f, cinemaDock ? tone.hero : Math.max(tone.hero, Math.max(titleHigh ? tone.high : 0f, titleHigh && !midTitle() ? 0f : tone.mid)));
    }

    /** Its place: bottom left, and as high as Classic's title stands (1.10.1). */
    private FrameLayout.LayoutParams scrimPlace() {
        boolean dock = prefs.getBoolean(U.P_CINEMA_DOCK, true);
        return U.flp(V.dp(Tone.SCRIM_W_DP), V.dp(dock ? Tone.SCRIM_H_DP : Tone.SCRIM_HIGH_DP), Gravity.BOTTOM | Gravity.START);
    }

    /** The backdrop on screen changed: give the hero's text and the top bar the extra shade it needs (often none). */
    private void setTextShade(Tone.Levels t) {
        tone = t == null ? Tone.NONE : t;
        if (ambient) return;
        if (heroScrim != null) {
            heroScrim.animate().cancel();
            heroScrim.animate().alpha(heroScrimAlpha()).setDuration(700).start();
        }
        if (topScrim != null) {
            topScrim.animate().cancel();
            topScrim.animate().alpha(chooser != null ? 0f : tone.top).setDuration(700).start();
        }
    }

    /** On the picture worker: a 48 x 27 copy's pixels, for {@link Tone}; null when it can't be made (nothing extra). */
    static int[] sample(Bitmap bm) {
        try {
            Bitmap small = Bitmap.createScaledBitmap(bm, Tone.SAMPLE_W, Tone.SAMPLE_H, true);
            int[] px = new int[Tone.SAMPLE_W * Tone.SAMPLE_H];
            small.getPixels(px, 0, Tone.SAMPLE_W, 0, 0, Tone.SAMPLE_W, Tone.SAMPLE_H);
            if (small != bm) small.recycle();
            return px;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Live TV's own red: all of Home takes it there, except the little TV on its tile and All apps' star (Kristof, 23 Dec). */
    static final int LIVE_RED = 0xFFFF5A5A;
    /** The last colour a film or wallpaper gave, null when it had none: the little TV's and the star's, also while Home is red (Kristof, 22 Dec). */
    private Integer liveSetRaw;

    /** The little TV's colour after Home got {@code raw}: that one, unless it's Live TV's red. */
    static Integer withoutLiveRed(Integer before, Integer raw) {
        return raw != null && raw == LIVE_RED ? before : raw;
    }

    /** What the little TV and All apps' star are drawn in. */
    private int liveSetColour() {
        boolean art = liveSetRaw != null && prefs.getBoolean("art_colours", true); // switched off: the theme's at once
        return art ? ArtColor.asAccent(liveSetRaw) : V.themeAccent;
    }

    /** The light's tail: the artwork's colour like the little TV's, so never Live TV's red; white when there is none. */
    private int lightColour() {
        return liveSetRaw == null || !prefs.getBoolean("art_colours", true) ? 0xFFFFFFFF : liveSetColour();
    }

    /** The dark of the picture that's up ({@link Tone#ownDark}); null: the theme's. */
    private float[] ownDark;

    /** The shade's colour. In Ambient the theme's: other pictures come by there. */
    private int shadeDark() { return ambient ? V.BG : Tone.asDark(ownDark, V.BG); }

    private void setAccent(Integer raw) {
        ownDark = null;
        setAccent(raw, null);
    }

    private void setAccent(Integer raw, Bitmap prebakedGlow) {
        lastArtRaw = raw;
        V.artAccent = raw == null ? null : ArtColor.asAccent(raw);
        shade.set(shadeDark(), raw == null ? null : ArtColor.asGlow(raw), prebakedGlow, 700);
        if (shownToken == heroToken) heroLabel.setTextColor(V.cinemaAccent()); // else with the name that's coming
        heroProgFill.setBackground(V.shape(V.cinemaAccent(), 2, 0));
        liveSetRaw = withoutLiveRed(liveSetRaw, raw);
        if (allStar != null) allStar.setAccentColor(liveSetColour()); // the star follows the artwork (1.9.1)
        if (liveSet != null) liveSet.setAccentColor(liveSetColour());
        if (classicStar != null) classicStar.setAccentColor(classicStarColour(classicAll != null && classicAll.isFocused()));
        if (updateStar != null) updateStar.setImageDrawable(Glyphs.star(V.dp(11), V.cinemaAccent()));
        updateSpotDots();
        if (spotBtn != null) styleSpotBtn(spotBtn.hasFocus());
    }

    /** No key for film pictures, or one that turned out to be wrong. */
    private boolean needsSetup() { return prefs != null && Setup.keyless(this); }

    /**
     * The setup card (1.9.3, "Card first"): what the Spotlight has while there's no key and so no film, unless you hid it;
     * then Home greets you as it does with a key.
     */
    private boolean setupCardDue() { return prefs != null && Setup.cardDue(this); }

    /** The card is what the Spotlight has now: its button opens the setup. Films take it away ({@link #applyTrending}). */
    private boolean setupCard;

    /**
     * Back on Home, perhaps from the setup: is the card still due? With a key just typed it stays until the films are here,
     * unless you hid it.
     */
    private void checkSetupCard() {
        if (!needsSetup() && !prefs.getBoolean(SettingsActivity.P_HIDE_SETUP, false)) return;
        if (!trend.isEmpty() || spotBtn == null || setupCard == setupCardDue()) return;
        if (greets() || spotBtn.hasFocus()) showGreeting();
        else setupCard = !setupCard; // the next time you're at the dock
    }

    /**
     * The TV switched Vesper's Home button off ({@link HomeButtonService#sayOff}): the Spotlight says so before its films, over
     * the picture of the one that was next, or in place of the greeting without films (the setup card goes first). OK helps to
     * turn it on again; Left or Right goes on, and that was it.
     */
    private boolean offCard;
    /** This time that Home came up it has been there: counted once. */
    private boolean offCounted;
    private static final String OFF_CARD = "helper:off";

    /** Home has been in front for a minute: by now the service runs, if it's on. */
    private final Runnable helperCheck = () -> {
        if (ambient) return; // nothing to read there: the next time Home comes up
        HomeButtonService.lookedAt(this);
        if (SystemClock.elapsedRealtime() - lastKeyAt < 10_000) return; // not under your fingers: the next time Home comes up
        setOffCard(HomeButtonService.sayOff(this));
        offCardSeen();
    };

    private void setOffCard(boolean on) {
        if (offCard == on) return;
        offCard = on;
        dressSpotBtn();
        Object up = pendingHeroKey != null ? pendingHeroKey : heroKey;
        if (isTrendKey(up) || OFF_CARD.equals(up)) showTrend(trendIdx);
        else if (trend.isEmpty() && greets()) showGreeting();
    }

    /** If those are the words on screen, not still on their way: that was one of the times. */
    private void offCardSeen() {
        if (!offCard || offCounted || !java.util.Objects.equals(heroKey, displayedHeroKey)) return;
        if (!OFF_CARD.equals(heroKey) && (setupCard || !"greet".equals(heroKey))) return;
        offCounted = true;
        HomeButtonService.saidOff(this);
    }

    /** The greeting, or the card, is up or about to be. */
    private boolean greets() { return "greet".equals(pendingHeroKey != null ? pendingHeroKey : heroKey); }

    /** No key, so no film: behind the greeting comes Vesper's own sky. */
    private boolean skyDue() { return needsSetup() && trend.isEmpty() && greets(); }

    private void showSky() {
        if (wallpaperMode() || picturesAway()) return; // your wallpaper stays; restorePictures asks again
        if (skyWallBitmap != null) {
            putSky();
            return;
        }
        final Context app = getApplicationContext();
        U.ART.execute(() -> {
            final Bitmap bm;
            try {
                bm = IntroSky.Sky.picture(app, 1280, 720, U.lowRam(app));
            } catch (OutOfMemoryError e) { // a very full stick: without the sky then
                return;
            }
            U.MAIN.post(() -> {
                if (picturesAway() || isDestroyed()) return;
                skyWallBitmap = bm;
                if (skyDue() && !wallpaperMode()) putSky(); // unless the highlight went on to something else
            });
        });
    }

    private void putSky() {
        if (wall == null) return;
        showOnWall(skyWallBitmap, 0, null);
        wpActive = false;
        if (root.getBackground() != null) root.setBackground(null);
        setShadeLevel(1f);
        setTextShade(Tone.NONE); // dark by itself
        setAccent(null);
    }

    /** The Spotlight's button: a card's, or More info with its dots. */
    private void dressSpotBtn() {
        final String card = setupCard ? Tr.s(R.string.hm_setup_button) : offCard ? Tr.s(R.string.hm_off_button) : null;
        if (spotBtnLabel != null) spotBtnLabel.setText(card != null ? card : Tr.s(R.string.more_info));
        if (spotBtn != null) spotBtn.setContentDescription(card != null ? card : Tr.s(R.string.hm_more_info_desc));
        U.gone(spotBtnInfo, card != null);
        U.gone(spotBtnStar, card == null);
        U.gone(spotDots, card != null);
        if (spotBtn != null) {
            boolean round = minimal && card == null; // just the i; a card keeps its words
            U.gone(spotBtnLabel, round);
            spotBtn.setPadding(round ? 0 : V.dp(11), 0, round ? 0 : V.dp(13), 0);
            ((LinearLayout) spotBtn).setGravity(round ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
            spotBtn.getLayoutParams().width = round ? V.dp(SPOT_H) : U.WRAP;
            ViewGroup.LayoutParams i = spotBtnInfo.getLayoutParams();
            i.width = i.height = V.dp(round ? 13 : 11);
            spotBtn.requestLayout();
            styleSpotBtn(spotBtn.hasFocus());
        }
    }

    private void showGreeting() { showGreeting(false); }

    /** instant: put the greeting back at once (a restyle while it was showing), with the time of day brought up to date. */
    private void showGreeting(boolean instant) {
        String label, hi, line;
        setupCard = trend.isEmpty() && setupCardDue();
        dressSpotBtn();
        if (setupCard) {
            label = Tr.s(R.string.hm_welcome);
            hi = Tr.s(R.string.hm_setup_title);
            line = Setup.wrong(this) ? Tr.s(R.string.su_wrong_later) : Tr.s(R.string.hm_setup_line);
        } else if (offCard) {
            label = Tr.s(R.string.hm_off_label);
            hi = Tr.s(R.string.hm_off_title);
            line = Tr.s(R.string.hm_off_line);
        } else {
            Calendar cal = Calendar.getInstance();
            String name = prefs.getString(U.P_NAME, "");
            String greet = greeting(cal.get(Calendar.HOUR_OF_DAY));
            hi = TextUtils.isEmpty(name) ? greet : Tr.s(R.string.hm_greeting_name, greet, name);
            label = "Vesper";
            line = DateFormat.format(Tr.datePattern(Locale.getDefault(), "EEEE, d MMMM", "EEEEdMMMM"), new Date()).toString();
        }
        heroKey = null;
        if (instant) setHeroNow("greet", label, hi, null, line, 0, null, null, true);
        else setHero("greet", label, hi, null, line, 0, null, null);
        if (skyDue()) showSky();
        if ((setupCard || offCard) && spotBtn != null && !firstKeyDone) {
            defaultFocusId = spotBtn.getId();
            spotBtn.post(spotBtn::requestFocus);
        }
        if (!spotReady() && spotBtn != null && spotBtn.hasFocus()) focusDefault(); // its button went with the card, or with the last film
    }

    // ------------------------------------------------------------------ rows

    /** The grey text after a row heading ("on Nuvio", "because you liked ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â¦", "2 of 6"): big and light enough
     *  to read over bright backdrops. */
    private static final float EXTRA_SP = V.SMALL, EXTRA_ALPHA = 0.78f;

    private TextView header(LinearLayout block, String title) {
        LinearLayout h = U.row(this);
        h.setGravity(Gravity.BOTTOM);
        h.setPadding(V.px(EDGE), 0, V.px(EDGE), 0);
        h.addView(V.caps(this, title, 9.5f * V.rowText, U.alpha(V.TEXT, 0.85f)));
        TextView extra = V.text(this, "", V.row(EXTRA_SP), 500, U.alpha(V.TEXT, EXTRA_ALPHA));
        h.addView(extra, lp(U.WRAP, U.WRAP, 9, 0, 0, 0));
        block.addView(h, U.llp(U.MATCH, U.WRAP, 0, 0, 0, 0));
        growUp(h, extra);
        U.gone(h, minimal);
        return extra;
    }

    /** Larger words in Classic (1.9.4): a heading takes what it grows from the gap above it, so the film's title keeps its room. */
    private static void growUp(View heading, TextView words) {
        ((ViewGroup.MarginLayoutParams) heading.getLayoutParams()).topMargin = -Math.round(words.getLineHeight() * (1 - 1 / V.rowText));
    }

    // ------------------------------------------------------------------ shelf grid

    /**
     * Every shelf uses one grid: whole cards from the left margin to the right one, {@link #SHELF_GAP} apart,
     * then the same peek of the next card in the right margin. {@link #CARD_PAD} is the frame around poster and
     * service art that holds the focus ring; rows of such cards start that much earlier so the art itself lines
     * up with the row headings.
     */
    static final float SHELF_GAP = 12, CARD_PAD = 3;

    /** Width between the two side margins, in px. */
    static int shelfW() { return V.px(960) - 2 * V.px(EDGE); }

    /** Poster and service art width in px: as many whole ~112 dp cards as fit between the margins (7 on most TVs). */
    static int tileW() {
        int w = shelfW(), gap = V.dp(SHELF_GAP);
        int n = Math.max(1, Math.round((w + gap) / (float) (V.dp(112) + gap)));
        return (w - (n - 1) * gap) / n;
    }

    private static int tileH() { return Math.round(tileW() * 9f / 16f); }

    /** Continue watching card width in px: four whole cards between the margins, three at Large (their titles need the room). */
    static int cwW() {
        int n = Math.min(4, V.across(4));
        return (shelfW() - (n - 1) * V.dp(SHELF_GAP)) / n;
    }

    /**
     * Loads {@code uri} into {@code iv}. A picture already in memory shows at once (no flicker when a shelf is
     * rebuilt); one that has to come from disk or the network fades in instead of popping in.
     */
    private void loadArt(final ImageView iv, final String uri, final int reqW) {
        loadArt(iv, uri, reqW, null);
    }

    /** {@code instead}: the picture for when there is none at {@code uri} (null: the card stays as it is). */
    private void loadArt(final ImageView iv, String uri, final int reqW, String instead) {
        String wide = null; // the one it takes the place of: asked for again with the poster, once the internet is back
        if (instead != null && !backdropFailures.retry(uri, android.os.SystemClock.elapsedRealtime())) { // not there a moment ago
            wide = uri;
            uri = instead;
            instead = null;
        }
        if (!cardArt.containsKey(iv)) iv.addOnAttachStateChangeListener(artInRow);
        cardArt.put(iv, new Object[] {uri, reqW, instead, wide});
        artFailed.remove(iv);
        if (picturesAway()) return; // a card filled while Home is away gets its picture in restorePictures
        if (!iv.isAttachedToWindow()) {
            // A new card, not in its row yet. In memory, it shows at once; else it asks once it's in its row
            // (artInRow), so cards further along wait their turn and can be dropped. Before 1.6.0-beta.3 every new
            // card asked as if it were on screen.
            Bitmap hit = Img.cached(uri, reqW);
            if (hit != null) {
                Img.forget(iv);
                Cover.answer(iv, hit);
            }
            return;
        }
        askArt(iv, uri, reqW);
    }

    /**
     * A card's way into and out of its row: in it, it asks for its picture if it has none (its place in the row says
     * how soon); taken off (refilled, another side, another profile), it lets go of what it asked for.
     */
    private final View.OnAttachStateChangeListener artInRow = new View.OnAttachStateChangeListener() {
        @Override public void onViewAttachedToWindow(View v) {
            Object[] want = cardArt.get(v);
            if (want == null || !(v instanceof ImageView) || ((ImageView) v).getDrawable() != null || artRests(v)) return;
            askArt((ImageView) v, (String) want[0], (Integer) want[1]);
        }

        @Override public void onViewDetachedFromWindow(View v) {
            Img.forget(v);
        }
    };

    private void askArt(final ImageView iv, String uri, int reqW) {
        if (picturesAway()) return;
        final int gen = pictureGen;
        final boolean[] later = {false};
        // cards on screen first; ones further along their row wait, and may be dropped until their row scrolls there
        Img.load(this, uri, reqW, cardPrio(iv), this, iv, b -> {
            Object[] want = cardArt.get(iv);
            if (b == null && want != null && want[2] != null && uri.equals(want[0])) { // no wide picture: the poster
                backdropFailures.record(uri, android.os.SystemClock.elapsedRealtime(), false);
                loadArt(iv, (String) want[2], reqW);
                Object[] poster = cardArt.get(iv);
                if (poster != null) poster[3] = uri;
                return;
            }
            // asked for before Home let go of its pictures: restorePictures asks again when it's back, or the card once it's in its row
            if (gen != pictureGen || picturesAway()) return;
            if (b == null) artFailed.put(iv, SystemClock.elapsedRealtime()); // a broken link: not asked for again on every scroll
            Cover.answer(iv, b);
            if (b != null && later[0]) fadeIn(iv);
        });
        later[0] = true;
    }

    /** Cards whose picture couldn't be had (no answer from its link). */
    private final Map<ImageView, Long> artFailed = new WeakHashMap<>();
    /** One that didn't come once isn't gone for good: until 1.10.1 the card stayed without it until its row changed. */
    static final long ART_RESTS_MS = 5 * 60_000L;

    static boolean artRests(Long failedAt, long now) { return failedAt != null && now - failedAt < ART_RESTS_MS; }

    private boolean artRests(View iv) { return artRests(artFailed.get(iv), SystemClock.elapsedRealtime()); }

    /** How soon a card's picture is wanted: on screen, or further along its row (see Img.Lane#cardPrio). */
    private static int cardPrio(View iv) {
        View child = iv;
        android.view.ViewParent parent = iv.getParent();
        while (parent instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) parent;
            if (g.getParent() instanceof AnchoredRow) {
                AnchoredRow hs = (AnchoredRow) g.getParent();
                boolean laidOut = hs.getWidth() > 0 && child.getWidth() > 0;
                int sx = hs.rest();
                boolean visible = laidOut && Img.Lane.onScreen(child.getLeft(), child.getRight(), sx, sx + hs.getWidth(), hs.getWidth() / 3);
                return Img.Lane.cardPrio(laidOut, visible, g.indexOfChild(child));
            }
            child = g;
            parent = g.getParent();
        }
        return Img.Lane.SHOWN;
    }

    /** A row came to rest: cards now on screen that still have no picture ask for it (again), on screen first. */
    private void refillRow(AnchoredRow hs) {
        if (picturesAway() || !hs.isAttachedToWindow()) return;
        for (Map.Entry<ImageView, Object[]> e : new ArrayList<>(cardArt.entrySet())) {
            ImageView iv = e.getKey();
            if (iv == null || iv.getDrawable() != null || artRests(iv) || !iv.isAttachedToWindow()) continue;
            if (!isInside(iv, hs) || cardPrio(iv) != Img.Lane.SHOWN) continue;
            artAgain(iv, e.getValue());
        }
    }

    /** A card asks once more, for its own picture first: its poster stood in while that couldn't be had. */
    private void artAgain(ImageView iv, Object[] want) {
        if (want[3] != null) loadArt(iv, (String) want[3], (Integer) want[1], (String) want[0]);
        else loadArt(iv, (String) want[0], (Integer) want[1], (String) want[2]);
    }

    private static boolean isInside(View v, View ancestor) {
        for (android.view.ViewParent p = v.getParent(); p instanceof View; p = p.getParent()) if (p == ancestor) return true;
        return false;
    }

    private static void fadeIn(View v) {
        v.setAlpha(0f);
        v.animate().alpha(1f).setDuration(V.FADE_MS).start();
    }

    /**
     * A shelf row. {@code gapDp} is the visible gap between cards; {@code insetDp} the frame around each card
     * (see {@link #CARD_PAD}). The right padding leaves room for the last card's margin, so a row scrolled to its
     * end stops with the last card on the right margin.
     */
    private LinearLayout row(LinearLayout block, float gapDp, float insetDp) {
        final AnchoredRow hs = new AnchoredRow(this);
        hs.onSettled = () -> refillRow(hs);
        hs.setSmoothScrollingEnabled(!reducedMotion);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setHorizontalFadingEdgeEnabled(true);
        // The fade covers just the peek in the margin, so whole cards are never dimmed.
        hs.setFadingEdgeLength(Math.max(V.dp(8), V.px(EDGE) - V.dp(SHELF_GAP)));
        hs.wholeCards(prefs.getBoolean(U.P_WHOLE_CARDS, false), V.px(EDGE)); // or no peek at all (1.10)
        hs.setFocusable(false);
        hs.setClipToPadding(false);
        LinearLayout r = U.row(this);
        int inset = V.dp(insetDp), margin = V.dp(gapDp) - 2 * inset;
        r.setPadding(V.px(EDGE) - inset, V.dp(minimal ? 4 : 6), Math.max(0, V.px(EDGE) - inset - margin), V.dp(minimal ? 4 : 8));
        r.setClipChildren(false);
        r.setTag(margin);
        hs.addView(r, new FrameLayout.LayoutParams(U.WRAP, U.WRAP));
        block.addView(hs, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        return r;
    }

    private void buildContinue(ViewGroup col) {
        cwBlock = U.col(this);
        LinearLayout h = U.row(this);
        h.setGravity(Gravity.BOTTOM);
        h.setPadding(V.px(EDGE), 0, V.px(EDGE), 0);
        cwName = V.caps(this, continueName(), 9.5f * V.rowText, U.alpha(V.TEXT, 0.85f));
        h.addView(cwName);
        cwCount = V.text(this, "", V.row(EXTRA_SP), 500, U.alpha(V.TEXT, EXTRA_ALPHA));
        h.addView(cwCount, lp(U.WRAP, U.WRAP, 9, 0, 0, 0));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(U.MATCH, U.WRAP);
        hp.bottomMargin = V.dp(CARD_PAD); // these cards have no frame around them: as far under their name as the other rows' (1.10)
        cwBlock.addView(h, hp);
        growUp(h, cwCount);
        cwHead = h;
        U.gone(h, minimal);
        cwRow = row(cwBlock, SHELF_GAP, 0);
        cwTail = space(8);
        cwBlock.addView(cwTail);
        col.addView(cwBlock, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        cwBlock.setVisibility(View.GONE);
    }

    /** One shelf for the Watchlist and For you; a switch tile at its start flips between them. */
    private void buildWatchlist(ViewGroup col) {
        wlBlock = U.col(this);
        wlExtra = listHeader(wlBlock);
        wlTitle = (TextView) ((ViewGroup) wlBlock.getChildAt(0)).getChildAt(0);
        wlRow = row(wlBlock, SHELF_GAP, CARD_PAD);
        wlTail = space(6);
        wlBlock.addView(wlTail);
        col.addView(wlBlock, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        wlBlock.setVisibility(View.GONE);
    }

    /** The heading of your lists: the name, and what it returns, where they're from. */
    private TextView listHeader(LinearLayout block) {
        TextView extra = header(block, Tr.s(R.string.hm_watchlist));
        extra.setText(Tr.s(R.string.hm_saved));
        // One line, so a long "because you liked …" can't make the shelf jump.
        extra.setSingleLine(true);
        extra.setEllipsize(TextUtils.TruncateAt.END);
        oneLine((TextView) ((ViewGroup) block.getChildAt(0)).getChildAt(0));
        return extra;
    }

    /**
     * A shelf's title of someone's own choosing, an add-on list's or a collection's, can be long: one line, so the shelf
     * keeps its height. setSingleLine swaps out the all-caps the other shelf titles have, so that's put back after it.
     */
    static void oneLine(TextView title) {
        title.setSingleLine(true);
        title.setAllCaps(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setMaxWidth(V.dp(380));
    }

    private void buildServices(ViewGroup col) {
        svcBlock = U.col(this);
        svcSub = header(svcBlock, Tr.s(R.string.hm_services));
        showPlayerName();
        svcRow = row(svcBlock, SHELF_GAP, CARD_PAD);
        col.addView(svcBlock, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
    }

    /** The shelves one above the other, in the order you chose (1.9.3); in Classic the apps are one of them. */
    private void buildShelves(LinearLayout col) {
        List<Integer> rows = homeRows();
        for (int i = 0; i < rows.size(); i++) {
            int shelf = rows.get(i);
            if (shelf == ShelfStage.COLLECTIONS) continue; // over the dock buildCollections', in Classic in the services' place
            if (shelf == ShelfStage.CONTINUE) buildContinue(col);
            else if (shelf == ShelfStage.WATCHLIST) buildWatchlist(col);
            else if (shelf == ShelfStage.APPS) buildApps(col);
            else buildServices(col);
            if (cinemaDock) {
                if (shelf == ShelfStage.SERVICES && !lastShelf(shelf)) { // room for the shelf under it, gone with an empty row
                    svcTail = space(8);
                    svcBlock.addView(svcTail);
                }
            } else if (shelf == ShelfStage.APPS || shelf == ShelfStage.SERVICES) {
                // Neither has room of its own under it. Side by side they're a pair: a gap between, one under both.
                int other = shelf == ShelfStage.APPS ? ShelfStage.SERVICES : ShelfStage.APPS;
                boolean more = i < rows.size() - 1;
                boolean pairStarts = more && rows.get(i + 1) == other, pairEnds = i > 0 && rows.get(i - 1) == other;
                if (pairStarts || (more && !pairEnds && shelf == ShelfStage.APPS)) {
                    classicMidGap = space(10);
                    col.addView(classicMidGap);
                } else if (more) {
                    svcTail = space(8);
                    (shelf == ShelfStage.APPS ? col : svcBlock).addView(svcTail); // the services' goes when they do
                }
            }
        }
    }

    /** The rows top to bottom: the shelves, and in Classic the apps where you put them. */
    private List<Integer> homeRows() {
        if (!cinemaDock) return ShelfStage.classicRows(stage.order(), prefs.getInt(U.P_APPS_PLACE, -1), prefs.getBoolean(U.P_APPS_FIRST, true));
        List<Integer> out = new ArrayList<>();
        for (int shelf : stage.order()) out.add(shelf);
        return out;
    }

    /** Whether no other shelf comes below this one; your collections are one only over the Cinema Dock. */
    private boolean lastShelf(int shelf) {
        for (int other : stage.order()) if (stage.below(other, shelf) && (cinemaDock || other != ShelfStage.COLLECTIONS)) return false;
        return true;
    }

    private void buildApps(LinearLayout col) {
        LinearLayout block = U.col(this);
        appsRow = row(block, 10, 0);
        ((AnchoredRow) appsRow.getParent()).alignEnd = true;
        col.addView(block, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
    }

    /** Cinema Dock: centered Apple Liquid Glass dock at rest; press Down to slide up Continue Watching & Streaming Services. */
    private void buildCinemaDock(LinearLayout col) {
        FrameLayout area = new FrameLayout(this);
        area.setClipChildren(false);
        area.setClipToPadding(false);

        dockArea = U.col(this);
        dockArea.setGravity(Gravity.CENTER_HORIZONTAL);
        dockArea.setClipChildren(false);
        dockArea.setClipToPadding(false);

        FrameLayout dockWrap = new FrameLayout(this);
        dockWrap.setClipChildren(false);
        dockWrap.setClipToPadding(false);

        LinearLayout dockPill = U.row(this);
        dockPill.setGravity(Gravity.CENTER_VERTICAL);
        dockPill.setPadding(V.dp(Dock.END), V.dp(7), V.dp(Dock.END), V.dp(7));
        dockPill.setBackground(Finish.dock(dockPill, V.dpf(20), new Glass.Panel(dockPill, V.dp(20) / U.k, 0x0A0C121A, 34)));
        dockPill.setElevation(0f);
        dockPill.setClipChildren(false);
        dockPill.setClipToPadding(false);

        dockRow = U.row(this);
        dockRow.setGravity(Gravity.CENTER_VERTICAL);
        dockRow.setClipChildren(false);
        dockRow.setClipToPadding(false);
        dockPill.addView(dockRow, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));
        dockWrap.addView(dockPill, new FrameLayout.LayoutParams(U.WRAP, U.WRAP));

        // Soft frosted ice-white top glow drawn over the dock's full rounded geometry (inset inside the hairline rim)
        // so the top-left and top-right curves match Glass.Panel's exact 20dp radius pixel-for-pixel.
        final float dockR = V.dp(20);
        final float frostH = V.dpf(18);
        final float rimInset = Math.max(1f, U.f(0.95f));
        final android.graphics.drawable.Drawable snow = new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.RectF rf = new android.graphics.RectF();
            private int alpha = 0;
            private int lastH = -1;
            @Override public void draw(android.graphics.Canvas c) {
                if (alpha <= 0) return;
                android.graphics.Rect b = getBounds();
                if (b.width() <= 0 || b.height() <= 0) return;
                if (lastH != b.height()) {
                    lastH = b.height();
                    p.setShader(new android.graphics.LinearGradient(0, b.top, 0, b.top + frostH,
                            new int[] {0x40EEF6FF, 0x1ADCEEFF, 0x05DCEEFF, 0x00DCEEFF},
                            new float[] {0f, 0.36f, 0.72f, 1f}, android.graphics.Shader.TileMode.CLAMP));
                }
                p.setAlpha(alpha);
                rf.set(b.left + rimInset, b.top + rimInset, b.right - rimInset, b.bottom - rimInset);
                float r = Math.max(0f, dockR - rimInset);
                c.drawRoundRect(rf, r, r, p);
            }
            @Override public void setAlpha(int a) { alpha = a; invalidateSelf(); }
            @Override public void setColorFilter(android.graphics.ColorFilter cf) { p.setColorFilter(cf); }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        };
        dockPill.getOverlay().add(snow);
        dockPill.addOnLayoutChangeListener((v, left, top, right, bottom, ol, ot, or, ob) ->
                snow.setBounds(0, 0, Math.max(0, right - left), Math.max(0, bottom - top)));
        dockSnow = snow;
        dockPillView = dockPill;

        dockArea.addView(dockWrap, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));

        dockCaption = V.text(this, "\u2193  " + Tr.s(R.string.hm_cw) + " \u00b7 " + Tr.s(R.string.hm_services), 9.5f, 500, U.alpha(V.TEXT, 0.78f));
        dockCaption.setGravity(Gravity.CENTER);
        dockCaption.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        dockArea.addView(dockCaption, lp(U.WRAP, U.WRAP, 0, 8, 0, 0));

        area.addView(dockArea, U.flp(U.MATCH, U.WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));

        shelvesBox = U.col(this);
        shelvesBox.setClipChildren(false);
        shelvesBox.setClipToPadding(false);
        if (allShelves) {
            // One above the other, as in 1.7.2: an empty one takes no room. The line for a next shelf is only there
            // when they don't all fit (1.9.2, your collections).
            buildShelves(shelvesBox);
            // Also as in 1.7.2: no heading over Continue watching (its cards say what they are, and the title above
            // them is the one you're on), and Classic's tighter gaps. That room keeps the title full size at Large.
            cwHead.setVisibility(View.GONE);
            setSpace(cwTail, 4);
            setSpace(wlTail, 1);
            setSpace(svcTail, 3);
            closeRows();
            cwBlock.setGravity(Gravity.BOTTOM); // made as high as the others, its cards stay on the row under it (placeStack)
            buildCollections();
            buildShelfCue();
        } else {
            buildOneShelfPlace();
        }
        shelvesBox.setVisibility(View.GONE);
        shelvesBox.setAlpha(0f);
        area.addView(shelvesBox, U.flp(U.MATCH, U.WRAP, Gravity.BOTTOM));

        col.addView(area, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
    }

    /** One shelf at a time (1.8.0): the three share one place, with the line naming the next one under them. */
    private void buildOneShelfPlace() {
        // The shelves share one place: as high as the highest, so the film above and the line below never shift.
        FrameLayout place = new FrameLayout(this);
        buildContinue(place);
        buildWatchlist(place);
        buildServices(place);
        for (int i = 0; i < place.getChildCount(); i++) { // their cards stand on one line, however high they are
            ((FrameLayout.LayoutParams) place.getChildAt(i).getLayoutParams()).gravity = Gravity.BOTTOM;
        }
        setSpace(cwTail, 0); // room for the shelf under them, in Classic
        setSpace(wlTail, 0);
        shelvesBox.addView(place, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        buildShelfCue();
    }

    /** The line under the shelves, naming the next one. */
    private void buildShelfCue() {
        shelfCue = V.text(this, "", 9.5f, 500, U.alpha(V.TEXT, 0.78f));
        shelfCue.setGravity(Gravity.CENTER);
        V.ellipsize(shelfCue); // an add-on list's name can be long
        shelfCue.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        shelvesBox.addView(shelfCue, lp(U.MATCH, U.WRAP, 120, 6, 120, 0));
    }

    /** How high a row is with its cards, while it has none yet. */
    private int highWithCards(View block) {
        block.measure(0, 0);
        return block.getMeasuredHeight() + tileH() + 2 * V.dp(CARD_PAD);
    }

    /** All the dock's shelves at once: a row for each of your collections (1.9.2), where your order has them. */
    private void buildCollections() {
        int at = 0;
        for (int shelf : stage.order()) if (stage.below(ShelfStage.COLLECTIONS, shelf)) at = shelvesBox.indexOfChild(shelf == ShelfStage.WATCHLIST ? lastListBlock() : shelfBlock(shelf)) + 1;
        for (Folders.Shelf s : collections) {
            LinearLayout block = U.col(this);
            header(block, s.title);
            oneLine((TextView) ((ViewGroup) block.getChildAt(0)).getChildAt(0));
            coRows.add(row(block, SHELF_GAP, CARD_PAD));
            block.addView(space(3)); // as under the Watchlist here
            if (minimal) setSpace(block.getChildAt(block.getChildCount() - 1), 0);
            stackHigh = highWithCards(block);
            block.setVisibility(View.GONE);
            shelvesBox.addView(block, at++, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        }
    }

    /** Which shelves have something in them, by ShelfStage's names. */
    private boolean[] filledShelves() {
        return new boolean[] {cwHas, wlHas, svcRow != null && svcRow.getChildCount() > 0, coHas || !coRows.isEmpty()};
    }

    /** Every row with something in it, top to bottom, on screen or waiting its turn (1.9.2). */
    private List<LinearLayout> stackRows() {
        List<LinearLayout> out = shelfRows();
        if (!cwHas) out.remove(cwRow);
        if (!wlHas) out.remove(wlRow);
        if (svcRow != null && svcRow.getChildCount() == 0) out.remove(svcRow);
        return out;
    }

    /** Classic, and all the dock's shelves at once: the rows on screen with something in them, top to bottom. */
    private List<LinearLayout> visibleShelves() {
        List<LinearLayout> out = new ArrayList<>();
        for (LinearLayout r : stackRows()) if (r.getChildCount() > 0 && (!allShelves || blockOf(r).getVisibility() == View.VISIBLE)) out.add(r);
        return out;
    }

    /** The content shelves' rows there are now, top to bottom in the order you chose, on screen or not, empty or not. */
    private List<LinearLayout> shelfRows() {
        List<LinearLayout> out = new ArrayList<>();
        for (int shelf : stage.order()) {
            if (shelf == ShelfStage.COLLECTIONS) out.addAll(coRows);
            else if (shelfRow(shelf) != null) out.add(shelfRow(shelf));
            if (shelf == ShelfStage.WATCHLIST) for (ListRow l : listRows) out.add(l.row);
        }
        return out;
    }

    /** Classic's top row, where Up goes to the film: the first in your order with something in it, the apps included. */
    private LinearLayout classicTopRow() {
        List<LinearLayout> shelves = visibleShelves();
        for (int shelf : homeRows()) {
            if (shelf == ShelfStage.APPS) return appsRow; // never empty: All apps is in it
            if (shelves.contains(shelfRow(shelf))) return shelfRow(shelf);
        }
        return appsRow;
    }

    /** Those, and Classic's apps. */
    private List<LinearLayout> cardRows() {
        List<LinearLayout> out = shelfRows();
        if (appsRow != null) out.add(appsRow);
        return out;
    }

    /** What a row of cards sits in, its heading included. */
    private static View blockOf(LinearLayout row) { return (View) row.getParent().getParent(); }

    /** Whether your collections take turns with your lists in one row: with one shelf at a time over the Cinema Dock. */
    private boolean sharedRow() { return cinemaDock && !allShelves; }

    private LinearLayout shelfRow(int shelf) {
        if (shelf == ShelfStage.COLLECTIONS) return sharedRow() ? wlRow : null;
        return shelf == ShelfStage.CONTINUE ? cwRow : shelf == ShelfStage.WATCHLIST ? wlRow : shelf == ShelfStage.SERVICES ? svcRow : null;
    }

    private LinearLayout shelfBlock(int shelf) {
        if (shelf == ShelfStage.COLLECTIONS) return sharedRow() ? wlBlock : null;
        return shelf == ShelfStage.CONTINUE ? cwBlock : shelf == ShelfStage.WATCHLIST ? wlBlock : shelf == ShelfStage.SERVICES ? svcBlock : null;
    }

    /**
     * Where focus belongs on the shelves: over the Cinema Dock the open shelf's card (none on the dock), in Classic and
     * with all the dock's shelves at once the top row's.
     */
    private View firstShelfItem() {
        if (cinemaDock && !allShelves) {
            LinearLayout row = shelfRow(stage.open());
            if (row == null) return null;
            List<String> tags = new ArrayList<>();
            List<View> cards = focusableCards(row, tags);
            int i = stage.card(tags, WL_SWITCH);
            return i < 0 ? null : cards.get(i);
        }
        List<LinearLayout> shelves = visibleShelves();
        if (shelves.isEmpty()) return null;
        LinearLayout top = shelves.get(0);
        return top.getChildAt(top.getChildCount() > 1 && WL_SWITCH.equals(top.getChildAt(0).getTag()) ? 1 : 0); // as stage.card
    }

    /** How many cards stand before a row's first title: the list switch, and See all when it's at the start (1.9.3). */
    static int leads(ViewGroup row) {
        List<String> tags = new ArrayList<>();
        for (int i = 0; i < Math.min(3, row.getChildCount()); i++) tags.add(String.valueOf(row.getChildAt(i).getTag()));
        return ShelfStage.leads(tags, WL_SWITCH, SEE_ALL);
    }

    /**
     * A key while a shelf is on screen over the Cinema Dock; true when it's done. Up and Down go by the shelf that's
     * open, wherever focus is: the other shelves are out of sight, so Android's own search can't find them, and a
     * quick second press comes before the first one's card has focus. Left, Right and OK from anywhere else only bring
     * focus back to the shelf. The top bar (Search closes onto it) keeps its own way down.
     */
    private boolean shelfKey(int code, View f) {
        if (topBarBtns.contains(f)) return false;
        if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) {
            moveShelf(code == KeyEvent.KEYCODE_DPAD_DOWN);
            return true;
        }
        if (f != null && f.getParent() == shelfRow(stage.open())) return false;
        if (!isDpad(code) && code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) return false;
        View card = firstShelfItem();
        if (card != null) card.requestFocus();
        return true;
    }

    /**
     * A key while all the shelves are on screen over the Cinema Dock (1.8.2); true when it's done. Up from the top row
     * goes back to the dock, Down on the bottom row stays; between rows Classic's columns take over (moveByColumn, with
     * 1.8.1's Down at Compact). A key from anywhere else (focus parked during a refill) brings focus back to the rows.
     */
    private boolean stackKey(int code, View f) {
        if (topBarBtns.contains(f)) return false;
        List<LinearLayout> rows = stackRows();
        int at = f == null ? -1 : rows.indexOf(f.getParent());
        if (at < 0) {
            if (!isDpad(code) && code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) return false;
            View card = firstShelfItem();
            if (card != null) card.requestFocus();
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_UP && at == 0) {
            setShelvesOpen(false, true);
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_DOWN && at == rows.size() - 1) return true;
        if (code == KeyEvent.KEYCODE_DPAD_UP) bringRow(rows.get(at - 1), false);
        else if (code == KeyEvent.KEYCODE_DPAD_DOWN) bringRow(rows.get(at + 1), true);
        return false;
    }

    /** The row you're going to comes on screen, if it was waiting (1.9.2): the rows move up a place, or down, and it slides in with them. */
    private void bringRow(LinearLayout to, boolean down) {
        if (blockOf(to).getVisibility() == View.VISIBLE) return;
        placeStack(to);
        for (LinearLayout row : visibleShelves()) {
            View block = blockOf(row);
            block.animate().cancel();
            block.setTranslationY((down ? stackHigh : -stackHigh) * shelfRise());
            if (row == to) block.setAlpha(0f);
            block.animate().alpha(1f).translationY(0f).setDuration(lastDpadRun ? 110 : 200).setInterpolator(new DecelerateInterpolator(1.5f)).start();
        }
    }

    /**
     * All the dock's shelves at once: as many rows on screen as fit ({@link ShelfStage#fits}). With your collections there
     * can be more (1.9.2): the others wait above and below, and come by as you go Up or Down, the line under the rows
     * naming the next one. {@code to}: the row you're going to; null: you stay where you are. A collection's folders are
     * made as its row comes on screen and go with it: twenty rows of pictures at once are too much for a small TV.
     */
    private void placeStack(LinearLayout to) {
        List<LinearLayout> rows = stackRows();
        View f = getCurrentFocus();
        int at = to != null ? rows.indexOf(to) : f == null ? -1 : rows.indexOf(f.getParent());
        int was = stackTop == null ? 0 : rows.contains(stackTop) ? rows.indexOf(stackTop) : stackAt;
        int fits = stackFits();
        int top = ShelfStage.top(rows.size(), fits, was, at), next = top + fits;
        boolean more = rows.size() > fits;
        stackAt = top;
        stackTop = top == 0 ? null : rows.get(top);
        for (LinearLayout row : shelfRows()) {
            int i = rows.indexOf(row), c = coRows.indexOf(row);
            boolean on = i >= top && i < next;
            View block = blockOf(row);
            if ((c >= 0 || ownList(row) != null) && !on) row.removeAllViews();
            if (ownList(row) != null && on && row.getChildCount() == 0) {
                addList(row, ownList(row));
                V.unclip(row);
            }
            if (c >= 0 && on && row.getChildCount() == 0) {
                for (Folders.Folder folder : collections.get(c).folders) addToRow(row, makeFolderTile(collections.get(c), folder));
                V.unclip(row);
            }
            if (!on) { // not halfway its slide when it's back
                block.animate().cancel();
                block.setAlpha(1f);
                block.setTranslationY(0f);
            }
            int want = on ? View.VISIBLE : View.GONE;
            if (block.getVisibility() != want) block.setVisibility(want);
        }
        for (LinearLayout row : shelfRows()) blockOf(row).setMinimumHeight(more ? stackHigh : 0);
        cwHead.setVisibility(more || rows.indexOf(cwRow) > 0 ? View.VISIBLE : View.GONE); // there's room for it then, or it needs its name between the others (1.9.3)
        if (minimal) U.gone(cwHead, true); // no headings at all in Minimalist Mode
        shelfCue.setVisibility(!more ? View.GONE : next < rows.size() ? View.VISIBLE : View.INVISIBLE);
        if (next < rows.size()) shelfCue.setText("\u2193  " + rowName(rows.get(next)));
    }

    private int stackFits() { return ShelfStage.fits(!coRows.isEmpty() || !listRows.isEmpty(), V.size(this) == V.LARGE); }

    /** What a row under another is called: a collection, your lists' shelf, Continue watching or the services. */
    private String rowName(LinearLayout row) {
        int c = coRows.indexOf(row);
        return ownList(row) != null ? sideName(ownList(row)) : c >= 0 ? collections.get(c).title : row == wlRow ? sideName(wlSide) : row == cwRow ? continueName() : Tr.s(R.string.hm_services);
    }

    /** Up or Down on the open shelf: straight to the next one that has something, or back to the dock. */
    private void moveShelf(boolean down) {
        LinearLayout row = shelfRow(stage.open());
        View f = getCurrentFocus();
        if (f != null && f.getParent() == row) {
            stage.keep(f.getTag() instanceof String ? (String) f.getTag() : null, focusableCards(row, null).indexOf(f));
        }
        int turn = stage.turn(), to = stage.move(filledShelves(), down);
        if (to == ShelfStage.DOCK) setShelvesOpen(false, true);
        else if (stage.turn() != turn) showShelf(down, true); // another shelf, or another list on its own shelf
    }

    /**
     * Each list on its own shelf (1.9.2), and your collections: the row is filled with the one that's to be on screen, if
     * it holds another; true when it was. Between two of them, and after another shelf when the row waits with the one on
     * its other side: it holds what's next going down.
     */
    private boolean bringList() {
        if (!ShelfStage.shared(stage.open()) || stage.list() == null || stage.list().equals(rowShelf())) return false;
        HeldFocus held = holdFocus(cwRow, svcRow); // the shelf you come from goes out of sight in the refill
        try {
            takeWaitingLists();
            fillWatchlist();
            V.unclip(wlRow);
        } finally {
            releaseFocus(held);
        }
        return true;
    }

    /** Puts the stage's shelf on screen in place of the one before; {@code focus}: on the card you were on there. */
    private void showShelf(boolean down, boolean focus) {
        if (focusRing != null) focusRing.hide(0); // it comes up with its new card, not gliding there from a shelf that's gone
        if (bringList() && stage.open() == ShelfStage.DOCK) return; // what was waiting took the last list away
        View block = shelfBlock(stage.open());
        block.setVisibility(View.VISIBLE);
        View card = focus ? firstShelfItem() : null;
        // First the focus, then the other shelf goes: hidden with the focus in it, Android would put that on Search.
        if (card != null) focusNow(card);
        placeShelves();
        block.animate().cancel();
        block.setAlpha(0f);
        block.setTranslationY(V.dpf(down ? 12 : -12) * shelfRise());
        block.animate().alpha(1f).translationY(0f).setDuration(200).setInterpolator(new DecelerateInterpolator(1.5f)).start();
    }

    /**
     * On screen: in Classic every row with something in it; over the Cinema Dock only the open shelf. The others wait behind
     * it, laid out but out of sight (going there is instant, and the place keeps its height); an empty one takes no
     * room. All the dock's shelves at once (1.8.2) have their own way ({@link #placeStack}). On the dock nothing
     * changes: opening the shelves comes here again.
     */
    private void placeShelves() {
        if (cinemaDock && !shelvesOpen) return;
        if (allShelves) {
            placeStack(null);
            return;
        }
        boolean[] filled = filledShelves();
        for (int i : new int[] {ShelfStage.CONTINUE, ShelfStage.WATCHLIST, ShelfStage.SERVICES}) {
            View block = shelfBlock(i);
            boolean both = i == ShelfStage.WATCHLIST && sharedRow(); // your collections' too
            boolean has = filled[i] || both && filled[ShelfStage.COLLECTIONS];
            boolean on = !cinemaDock || i == stage.open() || both && stage.open() == ShelfStage.COLLECTIONS;
            int want = !has ? View.GONE : on ? View.VISIBLE : View.INVISIBLE;
            if (block.getVisibility() != want) block.setVisibility(want);
        }
        syncClassicStack();
        if (shelfCue != null) {
            String list = stage.listBelow(filled); // the next one with a shelf of its own (1.9.2)
            LinearLayout next = shelfRow(stage.next(filled, stage.open(), true));
            shelfCue.setVisibility(list == null && next == null ? View.INVISIBLE : View.VISIBLE);
            if (list != null || next != null) shelfCue.setText("\u2193  " + (list != null ? sideName(list) : rowName(next)));
        }
    }

    /**
     * A row was filled again. It never brings another shelf on screen, unless the open one has nothing left: then the
     * next one, the one before, or the dock. Focus is left to whoever held it for the refill.
     */
    private void shelvesChanged() {
        if (cinemaDock && shelvesOpen && allShelves) {
            // all of them at once: the dock only when none has anything left; focus stays with the refill's own hold
            if (stage.next(filledShelves(), ShelfStage.DOCK, true) == ShelfStage.DOCK) {
                setShelvesOpen(false, true);
                return;
            }
        } else if (cinemaDock && shelvesOpen) {
            int was = stage.open(), now = stage.settle(filledShelves());
            if (now == ShelfStage.DOCK) {
                setShelvesOpen(false, true);
                return;
            }
            if (now != was) {
                showShelf(stage.below(now, was), false);
                return;
            }
        }
        placeShelves();
    }

    /** Focus to {@code target} at once, so the next key already starts there; if it can't have it yet, after the next layout. */
    private void focusNow(View target) {
        focusAsk++;
        if (!target.requestFocus()) focusSoon(target);
    }

    /** Counts requests for focus: only the newest one that's still waiting goes ahead. */
    private int focusAsk;

    /**
     * Focus to {@code target} after the next layout, unless a newer request or a sheet came first, or a key that
     * brought it back already. Never to a card that's out of sight by then: if its row was filled again, to the
     * card that took its place.
     */
    private void focusSoon(final View target) {
        final int ask = ++focusAsk;
        target.post(() -> {
            if (ask != focusAsk || sheetOpen() || focusInPlace()) return;
            View t = target.isShown() ? target : shelvesOpen ? firstShelfItem() : null;
            if (t != null) t.requestFocus();
        });
    }

    /** Focus is where the remote is at work: on the open shelf (any of them, with all at once), or on the dock. */
    private boolean focusInPlace() {
        View f = getCurrentFocus();
        if (f == null) return false;
        if (shelvesOpen && allShelves) return visibleShelves().contains(f.getParent());
        return f.getParent() == (shelvesOpen ? shelfRow(stage.open()) : dockRow);
    }

    /** The stage's turn when the menu on screen came up: another one by the time it closes means the shelf changed under it. */
    private int menuTurn;

    /**
     * A menu came up or closed. It gives focus back to the card it was opened from, but that can be gone by then
     * (removed, or its row was filled again): the open shelf's card instead, or the dock when the last shelf went.
     */
    private void menuChanged() {
        updateAtmospherePause();
        if (glassMenu.isOpen()) {
            menuTurn = stage.turn();
            return;
        }
        U.MAIN.post(this::applyFyPendingOnLeave); // lists that waited behind the menu, when the highlight isn't back in the row by then
        // whichever menu it was (its own, or another that took its place), and however it went: the pill at
        // the top left lets go, unless the highlight came back to it or a menu opened again
        U.MAIN.post(() -> {
            if (songCap != null && !songCap.hasFocus() && !glassMenu.isOpen()) pillLetGo(songCap);
        });
        U.MAIN.post(() -> { if (savedNews) watchlistChanged(); }); // saved on a phone meanwhile (1.10)
        if (!cinemaDock) return;
        U.MAIN.post(() -> {
            if (ambient || sheetOpen() || focusInPlace()) return;
            // the shelf is the same, and the menu was one of the dock, More info or the top bar: focus is fine there
            if (menuTurn == stage.turn() && (!shelvesOpen || topBarBtns.contains(getCurrentFocus()))) return;
            View t = shelvesOpen ? firstShelfItem() : dockStart();
            if (t != null) t.requestFocus();
        });
    }

    /** Where focus goes on the dock when the shelves close. */
    private View dockStart() {
        return dockRow != null && dockRow.getChildCount() > 0 ? dockRow.getChildAt(0) : spotBtn;
    }

    /**
     * Live TV (or a service) still on its way while a film's title is up ({@code shown}): the highlight came back to the
     * films first, along the dock or up to More info. The one coming is called off and the film comes back whole, its
     * picture over the one Live TV may have put up already (1.9.0, Codex's recheck and second recheck).
     */
    static boolean callOffComing(Object shown, Object pending) {
        return isTrendKey(shown) && pending != null && !isTrendKey(pending);
    }

    /**
     * Back on the title still up ({@code shown}) before Live TV's title came, Live TV having put its picture up at
     * once: the title is shown again whole, its picture over Live TV's (Classic's shelves; Codex's fifth recheck).
     */
    static boolean backBeforeLive(Object shown, Object pending, Object coming) {
        return coming != null && coming.equals(shown) && "svc:live".equals(pending);
    }

    /** Restores Spotlight hero & backdrop whenever returning from Live TV or Shelves to the Cinema Dock. */
    private void restoreSpotlightIfNeeded() {
        // no films (no key, offline): Live TV's picture and its red go when you leave it for the dock, as Home looks
        // without films; your wallpaper stays (sweep, 21 Dec; Codex's fifth recheck)
        if (trend.isEmpty()) {
            if (liveHeroUp()) {
                greetWithoutPicture();
            } else if (setupCard && !greets()) {
                showGreeting(); // the setup card is what the films' place has (1.9.3)
            }
            return;
        }
        if (callOffComing(heroKey, pendingHeroKey)) heroKey = null; // the film comes back whole
        boolean onTrend = heroKey instanceof String && ((String) heroKey).startsWith("trend:");
        if (!onTrend) {
            showTrend(trendIdx); // with a fresh countdown (1.9.0), on All apps too (1.9.1)
            if (spotRow != null) spotRow.setVisibility(!infoTop || spotlightExpanded ? View.VISIBLE : View.GONE);
        } else {
            spotArm(true); // the highlight moved along the dock: a fresh countdown, so a film never flips under your thumb
        }
    }

    /**
     * The title is compact over the Classic layout's four rows, and over all the Cinema Dock's shelves at once (1.8.2,
     * as in 1.7.2). One shelf over the Cinema Dock leaves room enough for it at full size.
     */
    private boolean heroCompact() { return classicFull || (allShelves && shelvesOpen); }

    /** The title's logo: smaller when the title is compact. */
    private int heroLogoMax(boolean trend) { return minimal && !cinemaDock ? classicFull ? 64 : classicThree ? 76 : 86 : classicFull ? 52 : classicThree ? 68 : heroCompact() ? 50 : (trend ? 86 : 92); }

    /** The title in plain text beside the bar, over Classic's four rows or three (1.10.1): one line, the first of these sizes it fits in (1.10). */
    private static final float[] TITLE_OVER_FOUR = {36f, 28f, 22f, 19f}, TITLE_OVER_THREE = {42f, 36f, 28f, 22f, 19f};

    private void sizeHeroTitle(CharSequence title) {
        if (classicFull || classicThree) {
            int w = titleWidth(560);
            String words = title == null ? "" : title.toString();
            for (float sp : classicFull && !minimal ? TITLE_OVER_FOUR : TITLE_OVER_THREE) {
                heroTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, V.dpf(V.still(sp)));
                if (heroTitle.getPaint().measureText(words) <= w) break;
            }
            heroTitle.setMaxLines(1);
            return;
        }
        boolean compact = heroCompact();
        int tLen = title == null ? 0 : title.length();
        float tSp = compact ? (tLen > 24 ? 22f : 28f) : (tLen > 30 ? 32f : (tLen > 22 ? 36f : 42f));
        heroTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, V.dpf(V.still(tSp)));
        heroTitle.setMaxLines(compact ? 1 : 2);
    }

    /**
     * Classic layout: with Continue watching, the Watchlist and the services all up there are four rows under the hero, and
     * a full-size hero has no room there (Reddit report). Then the gaps tighten, the title goes beside the bar (1.10,
     * GitHub #24; until then everything in it shrank to two thirds) and its logo and name are a little smaller; FitHero
     * shrinks whatever still doesn't fit. With three rows, whichever: still beside the bar, and less small (1.10.1).
     */
    private void syncClassicStack() {
        if (cinemaDock || hero == null || cwBlock == null || wlBlock == null || svcBlock == null) return;
        boolean cw = cwBlock.getVisibility() == View.VISIBLE, wl = wlBlock.getVisibility() == View.VISIBLE;
        boolean services = svcBlock.getVisibility() == View.VISIBLE, appsFirst = prefs.getBoolean(U.P_APPS_FIRST, true);
        int stack = (cw ? 1 : 0) + (wl ? 2 : 0) + (services ? 4 : 0) + (headingOf(svcRow) != null ? 8 : 0);
        if (stack == classicStack) return;
        classicStack = stack;
        boolean full = classicFull = cw && wl && services, three = classicThree = !full && (cw ? wl || services : wl && services); // under the apps
        setSpace(heroGap, full ? 11 : 18); // the same room above every row, and under every row's name (1.10)
        setSpace(classicMidGap, full ? 3 : 10);
        setSpace(cwTail, full || three ? 4 : 8);
        setSpace(wlTail, full || three ? 0 : 6);
        setSpace(svcTail, full ? 1 : 8);
        closeRows();
        setAbove(heroLogo, full ? 4 : three ? 5 : 8);
        setAbove(heroLineRow, full ? 5 : three ? 6 : 7);
        if (!infoTop) setAbove(spotRow, minimal ? 13 : full ? 8 : three ? 10 : 12);
        if (barView != null && barView.getWidth() > 0) fitBar(barView, barLeft, barRight);
        else titleHigh = full || three; // the bar isn't laid out yet: beside it, as it nearly always is, and then looked at again
        if (infoTop) titleHigh = false; // the info button has the top left
        placeTitle();
    }

    /**
     * Minimalist mode, in dp: what goes under Continue watching, under the Watchlist, and under the first and the second of
     * the apps and the services, so every picture is as far from the next, in any order of the rows. Nothing under the last one.
     */
    static float[] evenGaps(int[] order, boolean cw, boolean wl, boolean services, boolean appsFirst, float gap) {
        float[] under = new float[4];
        int above = -1;
        float pad = 0; // the room around its cards: the Watchlist and the services have it, above and below
        for (int shelf : order) {
            int first = shelf == ShelfStage.CONTINUE ? 0 : shelf == ShelfStage.WATCHLIST ? 1 : shelf == ShelfStage.SERVICES ? 2 : 4;
            for (int i = first; i < (first == 2 ? 4 : Math.min(first + 1, 4)); i++) {
                boolean apps = i > 1 && (i == 2) == appsFirst;
                if (!(i == 0 ? cw : i == 1 ? wl : apps || services)) continue;
                float own = i == 0 || apps ? 0 : CARD_PAD;
                if (above >= 0) under[above] = gap - pad - own;
                above = i;
                pad = own;
            }
        }
        return under;
    }

    /** The name above a row of cards; null while it has none (1.10.1: Classic's services). */
    private static View headingOf(LinearLayout row) {
        View first = ((ViewGroup) blockOf(row)).getChildAt(0);
        return first == row.getParent() || first.getVisibility() == View.GONE ? null : first;
    }

    /** dp: what stays free between the title and the first row under it, where there's room (1.10.1). */
    private static final float TITLE_CLEAR = 36;

    /**
     * How far Classic's title stands above its rows (1.10.1, GitHub #31): over three rows or fewer in the middle of the room
     * there is, over four where it stood, with the room of the services' old name under it. Worked out for the tallest title,
     * so More info and the dots stay where they are when the film changes.
     */
    private void liftTitle(FitHero box) {
        int spare = 0;
        boolean mid = midTitle();
        if (!mid && headingOf(svcRow) == null) {
            View name = ((ViewGroup) blockOf(svcRow)).getChildAt(0);
            name.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED); // out of sight, so never measured
            spare = name.getMeasuredHeight() + ((ViewGroup.MarginLayoutParams) name.getLayoutParams()).topMargin;
        }
        box.middle = mid;
        box.spare = !mid ? spare : V.dp(TITLE_CLEAR) - heroGap.getLayoutParams().height;
        box.tallest = heroLabel.getLineHeight() + above(heroLogo) + V.dp(V.still(heroLogoMax(false)))
                + (minimal ? 0 : above(heroLineRow) + heroLine.getLineHeight()) + above(spotRow) + V.dp(SPOT_H);
        box.requestLayout();
    }

    /** Whether Classic's title stands in the middle of its room: over four rows only in Minimalist mode, where they leave it some. */
    private boolean midTitle() { return minimal || !classicFull; }

    private static int above(View v) { return ((ViewGroup.MarginLayoutParams) v.getLayoutParams()).topMargin; }

    private static void setAbove(View v, float dp) {
        if (v == null || !(v.getLayoutParams() instanceof LinearLayout.LayoutParams)) return;
        ((LinearLayout.LayoutParams) v.getLayoutParams()).topMargin = V.dp(dp);
        v.requestLayout();
    }

    /**
     * All the dock's shelves at once (1.8.2): the title's box and the gap under it shrink while they're open, as in
     * 1.7.2, and the logo and title go compact; FitHero shrinks whatever still doesn't fit under the clock.
     */
    private void syncDockHero() {
        if (!allShelves || hero == null) return;
        boolean compact = heroCompact();
        setSpace(hero, compact ? 112 : 180);
        int top = stage.order()[stage.order()[0] == ShelfStage.COLLECTIONS && coRows.isEmpty() ? 1 : 0];
        setSpace(heroGap, !compact ? 18 : top == ShelfStage.CONTINUE ? 6 : 12); // another row on top starts with its name
        boolean trend = displayedHeroKey instanceof String && ((String) displayedHeroKey).startsWith("trend:");
        if (heroLogo != null) {
            heroLogo.setMaxHeight(V.dp(V.still(heroLogoMax(trend))));
            logoAgain();
        }
        if (heroTitle != null) sizeHeroTitle(heroTitle.getText());
    }

    private static void setSpace(View v, float dp) {
        if (v == null || v.getLayoutParams() == null) return;
        v.getLayoutParams().height = V.dp(dp);
        v.requestLayout();
    }

    /**
     * With the shelves open the row a card sits in already says what it is, so the hero drops its eyebrow
     * line. Live TV keeps it: "On now" isn't shown anywhere else.
     */
    private void syncHeroEyebrow(Object key) {
        if (heroLabel == null) return;
        boolean hide = cinemaDock && shelvesOpen && !"svc:live".equals(key) || minimal && isTrendKey(key);
        heroLabel.setVisibility(hide ? View.GONE : View.VISIBLE);
    }

    private void setShelvesOpen(boolean open, boolean animate) {
        if (!cinemaDock || shelvesBox == null || dockArea == null || shelvesOpen == open) return;
        if (open && stage.start(filledShelves()) == ShelfStage.DOCK) return; // nothing on any shelf: the dock stays
        if (open && bringList() && stage.settle(filledShelves()) == ShelfStage.DOCK) return; // nor in the lists that were waiting
        if (!open) stage.close();
        shelvesOpen = open;
        syncDockHero();
        if (open) {
            stackTop = null; // from the top again
            placeShelves();
            // Opening hides the eyebrow at once; closing leaves it to the spotlight that fades in next,
            // so the old card's label doesn't flash above it.
            syncHeroEyebrow(displayedHeroKey);
            startRowsOver();
        }
        final float rise = shelfRise(); // Reduced motion: the shelves and dock fade in place, no slide
        if (shelvesScrim != null) {
            shelvesScrim.animate().cancel();
            shelvesScrim.animate().alpha(open ? 1f : 0f).setDuration(open ? 260 : 180).start();
        }
        if (open) {
            dockArea.animate().cancel();
            shelvesBox.animate().cancel();
            if (animate) {
                dockArea.animate().alpha(0f).translationY(V.dpf(22) * rise).setDuration(180).withEndAction(() -> {
                    if (shelvesOpen) dockArea.setVisibility(View.GONE);
                }).start();
                shelvesBox.setVisibility(View.VISIBLE);
                shelvesBox.setAlpha(0f);
                shelvesBox.setTranslationY(V.dpf(24) * rise);
                shelvesBox.animate().alpha(1f).translationY(0f).setDuration(260)
                        .setInterpolator(new DecelerateInterpolator(1.5f)).start();
            } else {
                dockArea.setAlpha(0f);
                dockArea.setVisibility(View.GONE);
                shelvesBox.setVisibility(View.VISIBLE);
                shelvesBox.setAlpha(1f);
                shelvesBox.setTranslationY(0f);
            }
            final View target = firstShelfItem();
            if (target != null) focusNow(target);
        } else {
            // The shared ring goes with them at once (1.6.0-beta.10): waiting for another card and then fading, it
            // stayed behind as an empty frame over the spotlight for a moment after the shelves had gone.
            if (focusRing != null) focusRing.hide(0);
            dockArea.animate().cancel();
            shelvesBox.animate().cancel();
            if (animate) {
                shelvesBox.animate().alpha(0f).translationY(V.dpf(22) * rise).setDuration(180).withEndAction(() -> {
                    if (!shelvesOpen) shelvesBox.setVisibility(View.GONE);
                }).start();
                dockArea.setVisibility(View.VISIBLE);
                dockArea.setAlpha(0f);
                dockArea.setTranslationY(V.dpf(18) * rise);
                dockArea.animate().alpha(1f).translationY(0f).setDuration(240)
                        .setInterpolator(new DecelerateInterpolator(1.5f)).start();
            } else {
                shelvesBox.setAlpha(0f);
                shelvesBox.setVisibility(View.GONE);
                dockArea.setVisibility(View.VISIBLE);
                dockArea.setAlpha(1f);
                dockArea.setTranslationY(0f);
            }
            restoreSpotlightIfNeeded();
            // No hero change on the way (already on the spotlight, or none to show): bring the eyebrow back now.
            if (pendingHeroKey == null && java.util.Objects.equals(heroKey, displayedHeroKey)) {
                syncHeroEyebrow(displayedHeroKey);
            }
            final View target = dockStart();
            if (target != null) focusNow(target);
        }
    }

    /**
     * The shelves open (1.8.2): every row starts at its first card again, where focus starts too (opening forgets each
     * shelf's card), with one shelf at a time or all at once. They're out of sight until now, so nothing is seen to
     * move. A slide still under way (Right just before Back) is stopped too.
     */
    private void startRowsOver() {
        for (LinearLayout row : shelfRows()) {
            if (row.getParent() instanceof AnchoredRow) ((AnchoredRow) row.getParent()).scrollTo(0, 0);
        }
    }

    /** How far the shelves and dock slide as they swap: all the way, or not at all with Reduced motion (1.6.0-beta.2). */
    private float shelfRise() {
        return reducedMotion ? 0f : 1f;
    }

    private void updateDockCaption(String focusedName) {
        if (dockCaption == null) return;
        if (movingPkg != null && !TextUtils.isEmpty(focusedName)) {
            dockCaption.setTextColor(V.accent());
            dockCaption.setText("\u25c0  \u25b6  " + Tr.s(R.string.hm_move_app, focusedName) + "  \u00b7  " + Tr.s(R.string.hm_ok_done));
            return;
        }
        if (livePlaying && Tr.s(R.string.hm_live_guide).equals(focusedName)) focusedName = Tr.s(R.string.hm_ok_watch);
        boolean has = !TextUtils.isEmpty(focusedName);
        List<String> names = new ArrayList<>();
        boolean[] filled = filledShelves();
        for (int shelf : stage.order()) {
            if (!filled[shelf]) continue;
            names.add(shelf == ShelfStage.CONTINUE ? continueName() : shelf == ShelfStage.SERVICES ? Tr.s(R.string.hm_services_short)
                    : shelf == ShelfStage.COLLECTIONS ? collections.get(0).title : sideName(stage.firstList() != null ? stage.firstList() : wlSide));
        }
        dockCaption.setTextColor(U.alpha(V.TEXT, has ? 0.90f : 0.78f));
        if (names.isEmpty()) dockCaption.setText(has ? focusedName : ""); // nothing below the dock
        else dockCaption.setText(has
                ? focusedName + "  \u00b7  \u2193 " + names.get(0)
                : "\u2193  " + TextUtils.join(" \u00b7 ", names));
    }

    /** A message comes in place of the line under the dock or the open shelf (1.9.2). */
    @Override public View[] sayLines() {
        return new View[] {dockCaption, shelfCue};
    }

    private void refreshDockCaption() {
        View focus = getCurrentFocus();
        CharSequence label = focus != null && focus.getParent() == dockRow ? focus.getContentDescription() : null;
        updateDockCaption(label == null ? null : label.toString());
    }

    private void addToRow(LinearLayout r, View v) {
        int sp = (Integer) r.getTag();
        if (v.getId() == View.NO_ID) v.setId(View.generateViewId());
        LinearLayout.LayoutParams p = v.getLayoutParams() instanceof LinearLayout.LayoutParams
                ? (LinearLayout.LayoutParams) v.getLayoutParams()
                : new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
        p.rightMargin = sp;
        r.addView(v, p);
    }

    private void fillRows() {
        if (cwRow == null) return;
        boolean hadFocus = getCurrentFocus() != null && ui.hasFocus();
        // Continue watching, the services and the classic apps row don't keep focus themselves while refilled (the
        // Watchlist and the dock do): hold it, so it isn't dropped on Search (1.6.1)
        HeldFocus held = holdFocus(cwRow, svcRow, cinemaDock ? null : appsRow);
        try {
            fillContinue();
            fillWatchlist();
            fillServices();
            fillApps();
            V.unclip(root);
            if (cinemaDock) {
                defaultFocusId = spotReady() ? spotBtn.getId()
                        : (dockRow != null && dockRow.getChildCount() > 0 ? dockRow.getChildAt(0).getId() : View.NO_ID);
            } else {
                View topShelf = firstShelfItem();
                defaultFocusId = spotReady() ? spotBtn.getId()
                        : (topShelf != null ? topShelf.getId()
                        : (appsRow.getChildCount() > 0 ? appsRow.getChildAt(0).getId() : View.NO_ID));
            }
        } finally {
            releaseFocus(held);
        }
        // The first app list puts focus on Home's starting point, over Android's own first pick (a top-bar button).
        // Not when you already went on to a card or More info while the apps loaded (1.6.1: a Fire TV often starts
        // Home afresh when you come back from an app, and an early Down was pulled back).
        View now = getCurrentFocus();
        boolean youMoved = navigated && now != null && now != focusPark && ui.hasFocus(); // the top bar too, if you went there
        if (!hadFocus || (!firstFocusDone && !apps.isEmpty() && !youMoved)) focusDefault();
        if (!apps.isEmpty()) firstFocusDone = true;
    }

    /**
     * Where Home starts. A row that was drawn again has new cards with new ids: then it's whatever is first now
     * (until 1.8.0 nothing was, so Back did nothing and the top bar got the highlight; Classic layout without a TMDB key).
     */
    private View startingPoint() {
        if (defaultFocusId == View.NO_ID) return null;
        View v = findViewById(defaultFocusId);
        if (v != null && v.isShown() && (v != spotBtn || spotReady())) return v; // no film and no setup card: that button does nothing (1.9.3)
        v = null;
        if (spotReady()) v = spotBtn;
        else if (cinemaDock) v = dockRow == null ? null : dockRow.getChildAt(0);
        else v = firstShelfItem();
        if (v == null && !cinemaDock && appsRow != null) v = appsRow.getChildAt(0);
        if (v != null) defaultFocusId = v.getId();
        return v;
    }

    private void focusDefault() {
        final View v = startingPoint();
        final int at = inputVersion;
        if (v != null) v.post(() -> {
            if (inputVersion == at && v == spotBtn && !spotReady()) { // the setup card went meanwhile (1.9.3)
                focusDefault();
                return;
            }
            // a key pressed since decides where focus goes; a Home rebuilt meanwhile has its own starting point
            if (inputVersion != at || !v.isAttachedToWindow() || v.getId() != defaultFocusId) return;
            if (!takeFocus(v)) return; // More info shows only as it takes focus
            ViewGroup p = (ViewGroup) v.getParent();
            if (p != null && p.getParent() instanceof AnchoredRow) ((AnchoredRow) p.getParent()).glideTo(0);
        });
    }

    // --- continue watching (from Nuvio's own Continue Watching list)

    private void fillContinue() {
        cwRow.removeAllViews();
        cwItems.clear();
        if (nuvio != null) for (Nuvio.Item it : nuvio.continueWatching) { if (cwItems.size() < 12) cwItems.add(it); }
        openedItems.clear();
        openedItems.addAll(Opened.shelf(this, nuvio != null && nuvio.looked, cwItems.isEmpty()));
        final boolean opened = !openedItems.isEmpty();
        final List<Nuvio.Item> cards = opened ? openedItems : cwItems;
        cwName.setText(continueName());
        cwHas = !cards.isEmpty();
        shelvesChanged();
        syncClassicStack();
        final boolean fiveCompactCards =
                V.size(this) == V.COMPACT
                && prefs.getBoolean(U.P_WHOLE_CARDS, false);
        final int cardWidth = fiveCompactCards
                ? (shelfW() - 4 * V.dp(SHELF_GAP)) / 5
                : cwW();
        for (int i = 0; i < cards.size(); i++) {
            final Nuvio.Item it = cards.get(i);
            final int idx = i;
            LinearLayout p = V.pill(this, 54, 6, 12);
            p.setLayoutParams(new LinearLayout.LayoutParams(cardWidth, V.dp(54)));
            p.setTag(it.key());
            styleCw(p, false);
            FrameLayout thumb = new FrameLayout(this);
            thumb.setBackground(V.shape(0x1AFFFFFF, 10, 0));
            V.round(thumb, 10);
            ImageView iv = V.image(this, ImageView.ScaleType.CENTER_CROP);
            thumb.addView(iv, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            final String[] art = cardPictures(it); // Stremio gives some titles only a standing poster (1.10)
            loadArt(iv, Img.sized(art[0], "w500"), V.dp(80), Img.sized(art[1], "w500"));
            if (it.progress() > 0) p.setForeground(watchedLine(it.progress(), cardWidth));
            p.addView(thumb, new LinearLayout.LayoutParams(V.dp(66), V.dp(42)));
            LinearLayout tx = U.col(this);
            // Equal-width cards keep the shelf calm: what doesn't fit on two lines, or on one, ends in "ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â¦".
            int tw = cardWidth - V.dp(6 + 66 + 10 + 12); // padding, thumbnail, gap, padding
            TextView t = V.text(this, it.title, V.row(12), 700, V.TEXT);
            t.setShadowLayer(V.dpf(4), 0, V.dpf(1), 0xB3000000);
            final boolean two = twoLines(t, tw);
            String sub = !TextUtils.isEmpty(it.episode) ? it.episode : remainingLine(it);
            if (opened) {
                sub = "series".equals(it.type) ? Tr.s(R.string.one_series) : Tr.s(R.string.film);
                if (!TextUtils.isEmpty(it.year)) sub += " \u00b7 " + it.year;
            }
            TextView s = V.dim(V.text(this, sub == null ? Tr.s(R.string.hm_movie) : sub, V.row(9.5f), 500, V.TEXT), 0.85f);
            s.setShadowLayer(V.dpf(4), 0, V.dpf(1), 0xB3000000);
            V.ellipsize(s);
            tx.addView(t, new LinearLayout.LayoutParams(tw, U.WRAP));
            tx.addView(s, lp(tw, U.WRAP, 0, two ? 1 : 3, 0, 0));
            if (two && it.progress() > 0 && V.rowText > 1f) { t.setTranslationY(-V.dp(TITLE_LIFT)); s.setTranslationY(-V.dp(LINE_LIFT)); }
            p.addView(tx, lp(U.WRAP, U.WRAP, 10, 0, 0, 0));
            p.setOnFocusChangeListener((v, has) -> {
                styleCw(p, has);
                glideFocus(p, has);
                if (!two) V.marquee(t, has); // two lines can't pass by: the big name above says the rest
                V.marquee(s, has);
                cwCount.setText(has && cards.size() > 1 ? Tr.s(R.string.hm_cw_position, idx + 1, cards.size()) : ""); // gone once you leave the row: in Classic its heading stays on screen (1.10)
                if (has) {
                    showItem(it, opened ? continueName() : Nuvio.Resume.heroLabel(it.watchNextType));
                }
            });
            p.setOnClickListener(v -> {
                if (opened) Streaming.open(this, it);
                else Nuvio.open(this, it);
            });
            p.setOnLongClickListener(v -> {
                if (opened) showOpenedMenu(it);
                else showContinueMenu(it);
                return true;
            });
            addToRow(cwRow, p);
        }
        refreshDockCaption();
    }

    /** A title on two lines: a touch smaller (sp) and closer together, so the card stays as high as it is. */
    static final float TWO_SP = 11.5f, TWO_LINE = 0.84f;
    /** The same before larger text makes it bigger: two lines, an episode and the progress line have to fit in one card (1.10.2). */
    static final float TWO_LARGE_SP = 10.9f;

    /** A card's title: whole on one line where it fits {@code width}, else on two. Whether it's on two. */
    private static boolean twoLines(TextView t, int width) {
        float word = 0f;
        for (String p : Cover.parts(t.getText().toString())) word = Math.max(word, t.getPaint().measureText(p));
        if (!splits(t.getPaint().measureText(t.getText().toString()), word, width)) {
            V.ellipsize(t);
            return false;
        }
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, V.dpf(V.row(V.rowText > 1f ? TWO_LARGE_SP : TWO_SP)));
        t.setLineSpacing(0, TWO_LINE);
        t.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE); // as much as fits on the first
        t.setMaxLines(2);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return true;
    }

    /** Too long for one line, and its longest word fits on one: else that word would break in the middle. */
    static boolean splits(float title, float word, int width) { return title > width && word <= width; }

    /** So much higher (dp) go two lines of title, and the episode under them, in larger text: it'd touch the line. No further, or an Å touches the ring. */
    static final float TITLE_LIFT = 0.5f, LINE_LIFT = 2.5f;

    /**
     * How far you are, along the inside of a card's bottom edge: only the part you've watched, and the whole way is from one
     * round corner to the other (1.10.2, GitHub #36; a thin line in the small picture before).
     */
    private static Drawable watchedLine(float progress, int card) {
        int side = V.dp(14), high = V.dp(3), edge = (int) Math.ceil(V.ringIn(0) + V.ring() / 2f); // just inside the ring, or it covers a bit of it
        return new android.graphics.drawable.InsetDrawable(V.shape(V.cinemaAccent(), 1.5f, 0), side, V.dp(54) - edge - high,
                card - side - barFill(progress, card - 2 * side, high), edge);
    }

    /** How much of a bar {@code wide} is filled: never less than its round end, never more than all of it. */
    static int barFill(float progress, int wide, int high) {
        return Math.max(high, Math.min(wide, Math.round(wide * progress)));
    }

    /** What the first shelf is called now. */
    private String continueName() {
        return openedItems.isEmpty() ? Tr.s(R.string.hm_cw) : Tr.s(R.string.hm_opened);
    }

    /** Something Recently opened goes by has changed: looked at again, but only while Continue watching has nothing to show. */
    private void openedChanged() {
        if (!cwItems.isEmpty()) return;
        nuvioSig = null;
        loadNuvio();
    }

    /** Dark grey-blue glass behind Continue watching cards: keeps the text readable over bright artwork. */
    private static final int CW_GLASS = 0xB81A1F2B, CW_GLASS_FOCUS = 0xD12E3444;

    /** Dark glass fill with Cinema Glass's equal widths and neutral focus edge. */
    private void styleCw(LinearLayout p, boolean focused) {
        GradientDrawable surface = V.shape(focused ? CW_GLASS_FOCUS : CW_GLASS, 14, 0);
        // on its shelf the gliding ring is the focus edge
        boolean ownEdge = focused && (focusRing == null || !glideRow(p));
        surface.setStroke(ownEdge ? V.ringPx() : Math.max(1, V.dp(1f)), ownEdge ? V.FOCUS : V.LINE);
        p.setBackground(Finish.card(p, V.dpf(14), ownEdge, surface));
        p.animate().scaleX(cardZoom(p, focused)).scaleY(cardZoom(p, focused))
                .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
    }

    /** The content shelves, whose cards share the gliding ring (the dock and the apps row keep their own). */
    private boolean glideRow(View card) {
        Object p = card.getParent();
        return p != null && (p == cwRow || isListRow(p) || p == svcRow || coRows.contains(p));
    }

    /**
     * A focused card's zoom: subtler on the content shelves, where the ring shows focus (none there with Reduced
     * motion); the top bar, dock and apps keep theirs, as it is their focus mark. The pill at the top left has none.
     */
    private float cardZoom(View v, boolean has) {
        if (!has || v == songCap) return 1f;
        if (!glideRow(v)) return V.FOCUS_ZOOM;
        return reducedMotion ? 1f : Glide.ZOOM;
    }

    /** Focus fades and zooms: at once with Reduced motion. */
    private int focusMs() {
        return reducedMotion ? 0 : V.FOCUS_MS;
    }

    /**
     * Focus came to (or left) a card. On a content shelf the shared ring glides to it, or fades once focus has
     * left the shelves; false for other cards, which show their own ring. Focus itself has already moved.
     */
    private boolean glideFocus(View card, boolean has) {
        if (focusRing == null || !glideRow(card)) return false;
        if (has) {
            View from = focusRing.target();
            focusRing.glideTo(card, card.getParent() == cwRow ? 0 : V.dp(CARD_PAD), Glide.glideMs(reducedMotion, focusRing.isShowing(), lastDpadRun && (from == null || from.getParent() != card.getParent() || AnchoredRow.ahead(card) == 0), // along a row that moves, it goes with it
                    centreDistance(from, card), card.getWidth()), reducedMotion);
        } else if (focusRing.target() == card) {
            focusRing.lose(focusMs()); // the next card on a shelf cancels this; elsewhere the ring fades
        }
        return true;
    }

    /** True when the key that moved focus came within a run of presses (see dispatchKeyEvent). */
    private boolean lastDpadRun;
    /** An arrow is down now. */
    private boolean dpadDown;

    /** Reduced motion changed (Settings, a profile switch, or on the TV itself while Home was away): the backdrop, the rows' scrolling and the ring. */
    private void applyReducedMotion() {
        boolean on = Motion.reduced(this);
        if (on == reducedMotion) return;
        reducedMotion = on;
        if (wall != null) wall.setDriftOff(on);
        if (detailsSheet != null) detailsSheet.still(on);
        for (LinearLayout r : cardRows()) {
            if (r.getParent() instanceof HorizontalScrollView) {
                ((HorizontalScrollView) r.getParent()).setSmoothScrollingEnabled(!on);
            }
        }
        View f = getCurrentFocus();
        if (f != null && f.isFocused()) {
            f.setScaleX(cardZoom(f, true));
            f.setScaleY(cardZoom(f, true));
        }
    }

    private final int[] locA = new int[2], locB = new int[2];

    /** How far apart two cards' centres are on screen (0 if one is missing). */
    private float centreDistance(View a, View b) {
        if (a == null || b == null) return 0f;
        a.getLocationInWindow(locA);
        b.getLocationInWindow(locB);
        float dx = (locA[0] + a.getWidth() / 2f) - (locB[0] + b.getWidth() / 2f);
        float dy = (locA[1] + a.getHeight() / 2f) - (locB[1] + b.getHeight() / 2f);
        return (float) Math.hypot(dx, dy);
    }

    /** Shared 16:9 landscape poster card (one grid column, see tileW) used by Watchlist and For you shelves. */
    private FrameLayout makeTitleCard(final Nuvio.Item it, final String heroLabel, float progress,
                                      final Runnable onLongPress, final Runnable onBlur) {
        int tw = tileW(), th = tileH(), pad = V.dp(CARD_PAD);
        final FrameLayout wrap = new FrameLayout(this);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(tw + pad * 2, th + pad * 2));

        final FrameLayout t = new FrameLayout(this);
        V.round(t, 11);
        t.setBackground(V.shape(0xFF151822, 11, 0));
        final ImageView iv = V.image(this, ImageView.ScaleType.CENTER_CROP);
        t.addView(iv, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        final int lblMode = prefs.getInt(U.P_POSTER_LABELS, 1);
        final View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[] {0xCC06080E, 0x0006080E}));
        t.addView(scrim, U.flp(U.MATCH, V.dp(30), Gravity.BOTTOM));
        String cap = !TextUtils.isEmpty(it.year) ? it.title + " \u00b7 " + it.year : it.title;
        final TextView name = V.text(this, cap, V.row(9.5f), 700, V.TEXT);
        if (name.getPaint().measureText(cap) > tw - V.dp(14)) name.setText(it.title); // no half a year ("Dune: Part Two Ãƒâ€šÃ‚Â· 20ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â¦")
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setShadowLayer(V.dpf(4), 0, V.dpf(1), 0xB3000000);
        t.addView(name, U.flp(U.MATCH, U.WRAP, Gravity.BOTTOM, 7, 0, 7, progress > 0 ? 8 : 5));
        if (lblMode == 0) {
            scrim.setVisibility(View.GONE);
            name.setVisibility(View.GONE);
        } else if (lblMode == 1) {
            scrim.setAlpha(0f);
            name.setAlpha(0f);
        }
        if (progress > 0) {
            FrameLayout bar = new FrameLayout(this);
            bar.setBackground(V.shape(0x59FFFFFF, 1.5f, 0));
            View fill = new View(this);
            fill.setBackground(V.shape(V.accent(), 1.5f, 0));
            fill.setPivotX(0);
            fill.setScaleX(progress);
            bar.addView(fill, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            t.addView(bar, U.flp(U.MATCH, V.dp(2.5f), Gravity.BOTTOM, 7, 0, 7, 3));
        }
        final String[] art = cardPictures(it);
        Cover.ready(iv, tw, th, it.title, it.year, lblMode == 0 ? new View[0] : new View[] {scrim, name});
        if (!TextUtils.isEmpty(art[0])) loadArt(iv, art[0].equals(it.thumb) ? art[0] : Img.sized(art[0], "w300"), tw, Img.sized(art[1], "w300"));
        else Cover.answer(iv, null);
        wrap.addView(t, new FrameLayout.LayoutParams(tw, th, Gravity.CENTER));

        final View ring = new View(this);
        ring.setBackground(new EdgeRing(V.dpf(14), pad));
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setContentDescription(it.title);
        wrap.setOnFocusChangeListener((v, has) -> {
            wrap.animate().scaleX(cardZoom(wrap, has)).scaleY(cardZoom(wrap, has))
                    .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
            if (!glideFocus(wrap, has)) ring.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
            if (lblMode == 1) {
                scrim.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
                name.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
            }
            if (has) {
                showItem(it, heroLabel);
            } else if (onBlur != null) {
                onBlur.run();
            }
        });
        wrap.setOnClickListener(v -> openDetails(it));
        wrap.setOnLongClickListener(v -> {
            if (onLongPress != null) onLongPress.run();
            return true;
        });
        return wrap;
    }

    /**
     * A list card's picture, and what to show when that one isn't to be had (null: nothing else). A title with only its
     * portrait poster gets the wide picture Home puts behind it (1.9.2): the card showed the poster's middle, half a
     * face and no name. The poster stays its stand-in.
     */
    static String[] cardPictures(Nuvio.Item it) {
        boolean thumb = it.thumb != null && !it.thumb.isEmpty(), poster = it.poster != null && !it.poster.isEmpty();
        String own = thumb ? it.thumb : poster ? it.poster : it.posterTall;
        if (thumb || (poster && !it.poster.equals(it.posterTall))) return new String[] {own, null};
        String wide = Addons.wideBackdrop(it);
        if (wide == null || wide.equals(own)) return new String[] {own, null};
        return new String[] {wide, own == null || own.isEmpty() ? null : own};
    }

    private static final String WL_SWITCH = "wl:switch";
    /** The See all card's tag (1.9.1): no title's tag starts so ("wl:", "fy:", "ao:"). */
    static final String SEE_ALL = "see:all";

    /** Home's greeting for this hour. From 20:00 a text of its own: Spanish says "buenas tardes" until about 20:00. */
    static String greeting(int hour) {
        if (hour < 5) return Tr.s(R.string.hm_good_night);
        if (hour < 12) return Tr.s(R.string.hm_good_morning);
        if (hour < 17) return Tr.s(R.string.hm_good_afternoon);
        if (hour < 20) return Tr.s(R.string.hm_good_evening);
        return Tr.s(R.string.hm_good_late_evening);
    }

    /**
     * "Because you liked Dune" reads as "because you liked Dune" after the FOR YOU heading, in any language
     * (Tr.lowerFirst: German keeps its capital); null = no reason.
     */
    static String fyReasonPhrase(String channel) {
        if (channel == null || channel.isEmpty() || "For you".equals(channel)) return null; // not TextUtils: the host checks run this
        return Tr.lowerFirst(channel);
    }

    private final Runnable sawTask = this::sawIdeas;

    /** You're in For you: the ones that are all on screen now count as seen today ({@link ForYou.Passed}, 1.10.1). */
    private void sawIdeas() {
        LinearLayout ideas = rowOf(SIDE_FY);
        if (ideas == null || !inWatchlistRow()) return;
        List<String> on = new ArrayList<>();
        android.graphics.Rect r = new android.graphics.Rect();
        for (int i = 0; i < ideas.getChildCount(); i++) {
            View v = ideas.getChildAt(i);
            Object tag = v.getTag();
            if (tag instanceof String && ((String) tag).startsWith("fy:") && v.getLocalVisibleRect(r) && r.width() >= v.getWidth() - 2 * V.dp(CARD_PAD)) on.add(((String) tag).substring(3));
        }
        if (ForYou.saw(this, on)) loadForYou(); // one has had its chance: another comes once you're out of the row
    }

    /** Puts the focused pick's reason next to the For you heading, or the usual line when none is focused. */
    private void showFyReason(String why) {
        TextView extra = rowOf(SIDE_FY) == null ? null : rowOf(SIDE_FY) == wlRow ? wlExtra : listRowOf(SIDE_FY).extra;
        if (extra == null) return;
        boolean has = !TextUtils.isEmpty(why);
        extra.setText(has ? why : Tr.s(R.string.hm_fy_extra));
    }

    /** Sides of the Watchlist shelf: the Watchlist, For you, and "ao:" with the key of an add-on list. */
    private static final String SIDE_WL = "wl", SIDE_FY = "fy", SIDE_AO = "ao:";
    /** Today's games (1.9.3): a side of its own after the add-on lists, also saved as such. */
    private static final String SIDE_GAMES = "games";

    /** One of your collections (1.9.2): "co:" and its place. And the shared shelf with the switch, as one of the stage's lists. */
    private static final String SIDE_CO = "co:", SIDE_MIX = "mix";

    private static boolean isCollection(String side) { return side != null && side.startsWith(SIDE_CO); }

    private Folders.Shelf collectionOf(String side) {
        for (int i = 0; i < collections.size(); i++) if ((SIDE_CO + i).equals(side)) return collections.get(i);
        return null;
    }

    /** Which of the stage's lists the row holds now ({@link ShelfStage#lists}). */
    private String rowShelf() {
        return ownShelves || isCollection(wlSide) ? wlSide : SIDE_MIX;
    }

    /**
     * The shelves your lists have ({@code sides}), top to bottom: each its own, or one shared by the switch, which needs a
     * name only next to your collections. None: one shared shelf, as before 1.9.2.
     */
    static List<String> listShelves(List<String> sides, boolean own, int collections) {
        List<String> out = new ArrayList<>();
        if (own) out.addAll(sides);
        else if (collections > 0 && !sides.isEmpty()) out.add(SIDE_MIX);
        return out;
    }

    /**
     * The shelves your collections have in the Watchlist's row: with one shelf at a time over the Cinema Dock. With all of
     * them at once they have rows of their own ({@link #buildCollections}), and in Classic one has the services' ({@link #fillServices}).
     */
    static List<String> collectionShelves(int collections) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < collections; i++) out.add(SIDE_CO + i);
        return out;
    }

    /** Your collections as kept on this TV, off the main thread; without a file there's nothing to read. */
    private void loadCollections() {
        final int load = ++collectionLoads;
        if (!Folders.any(this)) {
            showCollections(new Folders.Kept());
            return;
        }
        final Context app = getApplicationContext();
        U.HERE.execute(() -> {
            final Folders.Kept now = Folders.load(app);
            U.MAIN.post(() -> { if (load == collectionLoads && !isDestroyed()) showCollections(now); });
        });
    }

    private void showCollections(Folders.Kept all) {
        kept = all;
        final List<Folders.Shelf> now = cinemaDock ? all.shown : all.inClassic;
        if (now == collections || now.isEmpty() && collections.isEmpty()) return; // Folders.load gives the same ones again
        behindFolder++;
        if (isFolder(heroKey)) heroKey = null; // another folder can be in its place by now, with a picture of its own (1.10.1)
        if (allShelves) {
            stackCollections(now);
            return;
        }
        collections = now;
        if (!cinemaDock) { // in the services' place (1.9.4)
            if (svcRow == null) return;
            refillKeepingFocus(svcRow, this::fillServices);
            V.unclip(svcRow);
            return;
        }
        fillWatchlist();
        if (wlRow != null) V.unclip(wlRow);
    }

    /** Another file, or none, with all the dock's shelves at once: their rows are made again; on a folder you stay at that place. */
    private void stackCollections(List<Folders.Shelf> now) {
        View f = getCurrentFocus();
        int at = f == null ? -1 : coRows.indexOf(f.getParent());
        HeldFocus held = at < 0 ? null : holdFocus(coRows.get(at));
        try {
            for (LinearLayout row : coRows) shelvesBox.removeView(blockOf(row));
            coRows.clear();
            collections = now;
            buildCollections();
            syncDockHero(); // one more on top, or one less
            if (held != null && !coRows.isEmpty()) held = new HeldFocus(coRows.get(Math.min(at, coRows.size() - 1)), held.tag, held.at, held.scrollX);
            shelvesChanged();
            refreshDockCaption();
        } finally {
            releaseFocus(held);
        }
    }

    /** The add-on list of a side, or null for the Watchlist and For you (or a list that's gone). */
    private Addons.HomeList aoListOf(String side) {
        if (side == null || !side.startsWith(SIDE_AO)) return null;
        String key = side.substring(SIDE_AO.length());
        for (Addons.HomeList h : aoLists) if (h.key.equals(key)) return h;
        return null;
    }

    /** A pick's own reason, or For you (also for a pick an older Vesper kept with the English "For you"). */
    static String fyLabel(String channel) {
        return channel == null || channel.isEmpty() || "For you".equals(channel) ? Tr.s(R.string.hm_for_you) : channel;
    }

    private String sideName(String side) {
        if (SIDE_MIX.equals(side)) side = mixSide;
        if (SIDE_FY.equals(side)) return Tr.s(R.string.hm_for_you);
        if (SIDE_GAMES.equals(side)) return Tr.s(R.string.hm_games);
        if (side != null && side.startsWith(SIDE_CO)) {
            Folders.Shelf s = collectionOf(side);
            return s == null ? "" : s.title;
        }
        Addons.HomeList h = aoListOf(side);
        return h != null ? h.name : Tr.s(R.string.hm_watchlist);
    }

    /** The side the viewer last picked (this profile). */
    private String savedSide() {
        String ao = prefs.getString(Addons.P_SHELF_SIDE, "");
        if (SIDE_GAMES.equals(ao)) return SIDE_GAMES;
        if (!ao.isEmpty()) return SIDE_AO + ao;
        return prefs.getBoolean(U.P_WL_FY, false) ? SIDE_FY : SIDE_WL;
    }

    private void saveSide(String side) {
        SharedPreferences.Editor ed = prefs.edit();
        if (side.startsWith(SIDE_AO)) ed.putString(Addons.P_SHELF_SIDE, side.substring(SIDE_AO.length()));
        else if (SIDE_GAMES.equals(side)) ed.putString(Addons.P_SHELF_SIDE, SIDE_GAMES);
        else ed.putString(Addons.P_SHELF_SIDE, "").putBoolean(U.P_WL_FY, SIDE_FY.equals(side));
        ed.apply();
    }

    /** Your lists that have something, in their order: the Watchlist, For you, the add-on lists you picked, today's games. */
    private List<String> sides() {
        final List<String> sides = new ArrayList<>();
        if (!Watchlist.newest(Watchlist.load(this)).isEmpty()) sides.add(SIDE_WL);
        if (prefs.getBoolean(U.P_FY_ON, true) && !fyItems.isEmpty()) sides.add(SIDE_FY);
        for (Addons.HomeList h : aoLists) {
            List<Nuvio.Item> l = aoItems.get(h.key);
            if (l != null && !l.isEmpty()) sides.add(SIDE_AO + h.key);
        }
        if (!games.isEmpty()) sides.add(SIDE_GAMES); // 1.9.3
        return sides;
    }

    /** The heading of a row with this one in it, and where it's from. */
    private void nameList(TextView title, TextView extra, String side) {
        final Addons.HomeList aoList = aoListOf(side);
        if (title != null) title.setText(sideName(side));
        if (extra != null) {
            extra.setText(isCollection(side) ? "" : SIDE_FY.equals(side) ? Tr.s(R.string.hm_fy_extra)
                    : SIDE_GAMES.equals(side) ? Tr.s(R.string.hm_from_addon, "VesperTV")
                    : aoList != null ? Tr.s(R.string.hm_from_addon, aoList.addonName) : Tr.s(R.string.hm_saved));
        }
    }

    /** The cards of one of your lists. */
    private void addList(LinearLayout row, String side) {
        final Addons.HomeList aoList = aoListOf(side);
        if (SIDE_GAMES.equals(side)) {
            for (Games.Game g : games) addToRow(row, makeGameTile(g));
        } else if (SIDE_FY.equals(side)) {
            for (final Nuvio.Item it : fyItems) {
                final String reason = fyLabel(it.channel);
                FrameLayout wrap = makeTitleCard(it, reason, 0f, () -> showForYouMenu(it), this::applyFyPendingOnLeave);
                wrap.setTag("fy:" + ForYou.itemKey(it));
                final View.OnFocusChangeListener base = wrap.getOnFocusChangeListener();
                final String why = fyReasonPhrase(it.channel);
                wrap.setOnFocusChangeListener((v, has) -> {
                    base.onFocusChange(v, has);
                    // The hero drops its eyebrow while the shelves are open, so the heading carries the reason.
                    if (cinemaDock) showFyReason(has ? why : null);
                    U.MAIN.removeCallbacks(sawTask);
                    if (has) U.MAIN.postDelayed(sawTask, 400); // where you rest, with the row at its place
                });
                addToRow(row, wrap);
            }
        } else if (aoList != null) {
            final boolean seeAllFirst = prefs.getBoolean(U.P_SEE_ALL_FIRST, false);
            if (seeAllFirst && seeAllOn(aoList)) addToRow(row, makeSeeAll(aoList, aoItems.get(aoList.key).get(0))); // before the titles (1.9.3)
            for (final Nuvio.Item it : aoItems.get(aoList.key)) {
                FrameLayout wrap = makeTitleCard(it, aoList.name, 0f, () -> showAddonItemMenu(it), this::applyFyPendingOnLeave);
                wrap.setTag("ao:" + aoItemKey(it));
                addToRow(row, wrap);
            }
            if (!seeAllFirst && seeAllOn(aoList)) addToRow(row, makeSeeAll(aoList, null)); // the row's last card (1.9.1)
        } else {
            final List<Nuvio.Item> all = Watchlist.load(this), saved = Watchlist.newest(all);
            final boolean seeAll = all.size() > saved.size(), seeAllFirst = prefs.getBoolean(U.P_SEE_ALL_FIRST, false);
            if (seeAll && seeAllFirst) addToRow(row, makeSeeAll(null, saved.get(0)));
            for (final Nuvio.Item it : saved) {
                final Nuvio.Item cwInit = findInContinue(it);
                final float cwProg = cwInit != null ? cwInit.progress() : 0f;
                FrameLayout wrap = makeTitleCard(it, Tr.s(R.string.hm_watchlist), cwProg, () -> showWatchlistMenu(it), this::applyFyPendingOnLeave);
                wrap.setTag("wl:" + ForYou.itemKey(it));
                addToRow(row, wrap);
            }
            if (seeAll && !seeAllFirst) addToRow(row, makeSeeAll(null, null));
        }
    }

    /** One of your lists' own rows, under the first one (after 1.10.1). */
    private static final class ListRow {
        final LinearLayout block, row;
        final TextView title, extra;
        String side = "";

        ListRow(LinearLayout block, LinearLayout row, TextView extra) {
            this.block = block;
            this.row = row;
            this.extra = extra;
            title = (TextView) ((ViewGroup) extra.getParent()).getChildAt(0);
        }
    }

    private ListRow listRowOf(String side) {
        for (ListRow l : listRows) if (l.side.equals(side)) return l;
        return null;
    }

    /** The row that holds this one of your lists now, on screen or not; null: it has none, or another list is in it. */
    private LinearLayout rowOf(String side) {
        ListRow l = listRowOf(side);
        return l != null ? l.row : side.equals(wlSide) ? wlRow : null;
    }

    /** The list a row has to itself; null: it's another row, or one that lists share. */
    private String ownList(LinearLayout row) {
        if (ownRows && row == wlRow) return wlHas ? wlSide : null;
        for (ListRow l : listRows) if (l.row == row) return l.side;
        return null;
    }

    private boolean isListRow(Object row) {
        if (row != null && row == wlRow) return true;
        for (ListRow l : listRows) if (l.row == row) return true;
        return false;
    }

    /** What's under this in the column comes under all your lists. */
    private View lastListBlock() { return listRows.isEmpty() ? wlBlock : listRows.get(listRows.size() - 1).block; }

    /**
     * Each list its own row (after 1.10.1): as many as there are lists with something in them. You stay on the list and the
     * title you were on, wherever its row is now. The cards come once a row is on screen ({@link #placeStack}); while the dock
     * is there, the ones you'd see first are made already, so Down shows them at once.
     */
    private void fillLists() {
        final View f = getCurrentFocus();
        final List<LinearLayout> was = new ArrayList<>();
        was.add(wlRow);
        for (ListRow l : listRows) was.add(l.row);
        final int at = f == null ? -1 : was.indexOf(f.getParent());
        final String side = at < 0 ? "" : at == 0 ? wlSide : listRows.get(at - 1).side;
        HeldFocus held = at < 0 ? null : holdFocus(was.get(at));
        try {
            final List<String> sides = sides();
            wlHas = !sides.isEmpty();
            while (listRows.size() > Math.max(0, sides.size() - 1)) shelvesBox.removeView(listRows.remove(listRows.size() - 1).block);
            while (listRows.size() < sides.size() - 1) {
                LinearLayout block = U.col(this);
                TextView extra = listHeader(block);
                ListRow l = new ListRow(block, row(block, SHELF_GAP, CARD_PAD), extra);
                block.addView(space(1)); // as under the Watchlist here
                stackHigh = highWithCards(block);
                block.setVisibility(View.GONE);
                shelvesBox.addView(block, shelvesBox.indexOfChild(lastListBlock()) + 1, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
                listRows.add(l);
            }
            wlRow.removeAllViews();
            String first = wlHas ? sides.get(0) : SIDE_WL;
            if (!first.equals(wlSide)) fromTheStart(wlRow);
            wlSide = mixSide = first;
            nameList(wlTitle, wlExtra, first);
            for (int i = 0; i < listRows.size(); i++) {
                ListRow l = listRows.get(i);
                l.row.removeAllViews();
                if (!sides.get(i + 1).equals(l.side)) fromTheStart(l.row);
                l.side = sides.get(i + 1);
                nameList(l.title, l.extra, l.side);
            }
            if (!shelvesOpen) {
                List<LinearLayout> rows = stackRows();
                for (LinearLayout r : rows.subList(0, Math.min(rows.size(), stackFits()))) if (ownList(r) != null) addList(r, ownList(r));
            }
            if (held != null && wlHas) {
                LinearLayout now = rowOf(side);
                int place = Math.min(at, listRows.size());
                held = now != null ? new HeldFocus(now, held.tag, held.at, held.scrollX)
                        : new HeldFocus(place == 0 ? wlRow : listRows.get(place - 1).row, null, 0, 0); // that list went: what took its place, from its start
            }
            V.unclip(shelvesBox);
            shelvesChanged();
            refreshDockCaption();
        } finally {
            releaseFocus(held);
        }
    }

    private static void fromTheStart(LinearLayout row) {
        if (row.getParent() instanceof AnchoredRow) ((AnchoredRow) row.getParent()).scrollTo(0, 0);
    }

    /**
     * Fills the shared Watchlist / For you shelf, which can also show up to ten Stremio add-on lists. When it has
     * more than one side, a switch tile leads the row and goes round them. A refill while the row has focus keeps
     * it on the same side and title (or the nearest one, or the switch).
     */
    private void fillWatchlist() {
        if (wlRow == null || wlBlock == null) return;
        if (ownRows) {
            fillLists();
            return;
        }
        View cur = getCurrentFocus();
        final boolean hadFocus = cur != null && cur.getParent() == wlRow;
        final Object focusTag = hadFocus ? cur.getTag() : null;
        final int focusIdx = hadFocus ? wlRow.indexOfChild(cur) : -1;
        final AnchoredRow scroll = wlRow.getParent() instanceof AnchoredRow ? (AnchoredRow) wlRow.getParent() : null;
        final int scrollX = scroll != null ? scroll.rest() : 0;
        final String wasSide = wlSide, wasShelf = rowShelf();
        // 1.6.1: its own hand-back below waited for the next layout, and Android put focus on Search meanwhile: a
        // Down pressed in between (held, say) went on from Search. Held now, like the other shelves (holdFocus).
        final HeldFocus held = hadFocus ? holdFocus(wlRow) : null;
        try {
            wlRow.removeAllViews();
            final List<String> sides = sides();
            final int cos = sharedRow() ? collections.size() : 0;
            stage.lists(listShelves(sides, ownShelves, cos), collectionShelves(cos));
            wlHas = !sides.isEmpty();
            coHas = cos > 0;
            if (!wlHas && !coHas) {
                wlSide = mixSide = SIDE_WL;
                shelvesChanged();
                refreshDockCaption();
                if (hadFocus) {
                    View next = firstShelfItem();
                    if (next != null && held != null) next.requestFocus();
                    else if (next != null) focusSoon(next);
                }
                return;
            }
            // Keep the side the viewer is on while they are in the row (e.g. adding a For you title to the Watchlist).
            // Each list on its own shelf: the one that's open, or the one you'd come to; your saved side stays as it is.
            final String shelf = stage.list();
            if (!ownShelves && !sides.isEmpty()) {
                final boolean stay = hadFocus && !isCollection(wasSide);
                String want = stay ? wasSide : savedSide();
                // a list that's gone (or not loaded yet) falls back to the Watchlist / For you choice
                if (!sides.contains(want) && !stay) want = prefs.getBoolean(U.P_WL_FY, false) ? SIDE_FY : SIDE_WL;
                mixSide = sides.contains(want) ? want : sides.get(0);
            }
            wlSide = shelf == null || SIDE_MIX.equals(shelf) ? mixSide : shelf;
            final Folders.Shelf collection = collectionOf(wlSide); // 1.9.2: null on your lists
            shelvesChanged();
            nameList(wlTitle, wlExtra, wlSide);
            if (sides.size() > 1 && !ownShelves && collection == null) {
                String next = sides.get((sides.indexOf(wlSide) + 1) % sides.size());
                addToRow(wlRow, makeShelfSwitch(next));
            }
            if (collection == null) addList(wlRow, wlSide);
            else for (Folders.Folder f : collection.folders) addToRow(wlRow, makeFolderTile(collection, f));
            refreshDockCaption();
            if (hadFocus) {
                // another list on this shelf now (1.9.2): the card you were on there, at the left as ever
                final boolean other = !rowShelf().equals(wasShelf);
                View target = other ? firstShelfItem() : null;
                if (focusTag != null && !other) {
                    for (int i = 0; i < wlRow.getChildCount() && target == null; i++) {
                        if (focusTag.equals(wlRow.getChildAt(i).getTag())) target = wlRow.getChildAt(i);
                    }
                }
                if (target == null && wlRow.getChildCount() > 0) {
                    target = wlRow.getChildAt(Math.max(0, Math.min(focusIdx, wlRow.getChildCount() - 1)));
                }
                if (target != null && target.getParent() != wlRow) { // the last list went, and what's below isn't in this row (1.9.4)
                    if (held == null || !target.requestFocus()) focusSoon(target);
                } else if (target != null && held != null && target.requestFocus()) {
                    // back at once; the row's scroll follows once the new cards are laid out
                    if (scroll != null) scroll.restoreFocusAfterRefresh(target, other ? AnchoredRow.AT_CARD : WL_SWITCH.equals(focusTag) ? 0 : scrollX, target::isFocused);
                } else if (target != null && scroll != null) {
                    final int restoreInput = inputVersion;
                    scroll.restoreFocusAfterRefresh(target, other ? AnchoredRow.AT_CARD : WL_SWITCH.equals(focusTag) ? 0 : scrollX,
                            () -> inputVersion == restoreInput && started && (!cinemaDock || shelvesOpen));
                } else if (target != null) {
                    target.post(target::requestFocus);
                }
            }
        } finally {
            releaseFocus(held); // only acts if nothing above took focus
        }
    }

    /**
     * A folder of your collections (1.9.2): a tile like the streaming services', with the picture you gave it in Nuvio, or
     * its name. OK opens its lists. A picture that isn't wide is shown whole.
     */
    private FrameLayout makeFolderTile(final Folders.Shelf shelf, final Folders.Folder f) {
        // no wide picture: what's there stays, never a small cover blown up
        return pictureTile("cf:" + f.key, f.title, f.cover, () -> setHero("co:" + f.key, shelf.title, f.title, null, "", 0, null, f.back),
                () -> startActivity(new Intent(this, ServiceActivity.class).putExtra(ServiceActivity.EXTRA_FOLDER, f.key)));
    }

    /** One of today's games (1.9.3): VesperTV's own picture, with the logos and the time or score. OK opens it there. */
    private FrameLayout makeGameTile(Games.Game g) {
        final String id = g.id; // the game as it is by then: its score goes on while the card stays
        FrameLayout tile = pictureTile("gm:" + id, g.title, g.art, () -> gameHero(Games.find(games, id)), () -> {
            if (!Games.open(this, Games.find(games, id))) Say.show(this, Tr.s(R.string.ap_open_failed, "VesperTV"), Toast.LENGTH_SHORT);
        });
        tile.setContentDescription(g.says());
        return tile;
    }

    /** A game's names and VesperTV's line under them; the picture behind stays, as theirs is a small one. */
    private void gameHero(Games.Game g) {
        if (g != null) setHero("gm:" + g.id, Tr.s(R.string.hm_games), g.title, null, g.line, 0, null, null);
    }

    /** What VesperTV shares now, off the main thread; with every read of what apps share. */
    private void loadGames() {
        final int load = ++gamesLoads;
        final Context app = getApplicationContext();
        final boolean on = prefs.getBoolean(U.P_GAMES, false);
        U.HERE.execute(() -> {
            final List<Games.Game> now = Games.load(app, on);
            if (now != null) U.MAIN.post(() -> { if (load == gamesLoads && !isDestroyed()) showGames(now); });
        });
    }

    /**
     * Games change every few minutes while one is on. The cards on screen get their new score where they are, without
     * being made again; other cards, or another order, wait while you're in the row. None any more: then the list goes at once.
     */
    private void showGames(List<Games.Game> now) {
        gamesPending = null;
        if (!now.isEmpty() && inWatchlistRow() && !Games.sameCards(games, now)) {
            gamesPending = now;
            now = Games.follow(games, now);
        }
        final List<Games.Game> was = games;
        games = now;
        final LinearLayout its = rowOf(SIDE_GAMES);
        final boolean up = its != null && (its == wlRow || its.getChildCount() > 0); // in a row of its own that waits it has no cards
        if (!Games.sameCards(was, now)) {
            if (!up && !was.isEmpty() && !now.isEmpty()) return; // another list is up, and this one stays one of them
            fillWatchlist();
            if (wlRow != null) V.unclip(wlRow);
        } else if (up) {
            for (int i = 0; i < now.size(); i++) if (!now.get(i).looksLike(was.get(i))) newScore(its, now.get(i), was.get(i));
        }
    }

    private void newScore(LinearLayout row, final Games.Game g, Games.Game was) {
        final String tag = "gm:" + g.id;
        for (int i = 0; i < row.getChildCount(); i++) {
            if (!tag.equals(row.getChildAt(i).getTag())) continue;
            final PictureTile tile = (PictureTile) row.getChildAt(i);
            tile.setContentDescription(g.says());
            tile.name.setText(g.title);
            if (g.art != null && !g.art.equals(was.art)) Img.load(this, g.art, tileW(), b -> { // the one up stays until this one is there
                Games.Game last = Games.find(games, g.id);
                if (b != null && last != null && g.art.equals(last.art)) loadArt(tile.cover, g.art, tileW());
            });
        }
        if (tag.equals(pendingHeroKey)) {
            gameHero(g);
        } else if (tag.equals(heroKey)) { // you're on it: only its line, nothing glides in again
            lastHero = new HeroState(tag, Tr.s(R.string.hm_games), g.title, null, g.line, 0, null, null);
            // from no line to one (the first score) the whole title comes again: without a line its place is gone
            if (tag.equals(displayedHeroKey) && g.title.equals(was.title) && g.line.isEmpty() == was.line.isEmpty()) heroLine.setText(g.line);
            else {
                heroKey = null;
                gameHero(g);
            }
        }
    }

    /** A tile with a picture of its own, and its name until that's there. */
    private static final class PictureTile extends FrameLayout {
        ImageView cover;
        TextView name;

        PictureTile(Context c) { super(c); }
    }

    /** {@code hero}: what the top of Home says once the highlight is on it. */
    private PictureTile pictureTile(String tag, String title, String picture, final Runnable hero, final Runnable ok) {
        final int tw = tileW(), th = tileH(), pad = V.dp(CARD_PAD);
        final PictureTile wrap = new PictureTile(this);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        wrap.setTag(tag);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(tw + pad * 2, th + pad * 2));

        final FrameLayout t = new FrameLayout(this);
        V.round(t, 11);
        final GradientDrawable bg = V.shape(SVC_FILL, 11, V.HAIRLINE);
        t.setBackground(bg);
        final TextView name = V.text(this, title, V.row(12), 800, V.TEXT);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(name, U.flp(U.MATCH, U.WRAP, Gravity.CENTER, 6, 0, 6, 0));
        final ImageView cover = new ImageView(this) {
            @Override public void setImageDrawable(android.graphics.drawable.Drawable d) {
                super.setImageDrawable(d);
                boolean wide = d != null && d.getIntrinsicWidth() >= d.getIntrinsicHeight() * 1.3f;
                setScaleType(wide ? ScaleType.CENTER_CROP : ScaleType.FIT_CENTER);
                name.setVisibility(d == null ? View.VISIBLE : View.INVISIBLE); // back while Home let its pictures go
            }
        };
        t.addView(cover, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        wrap.cover = cover;
        wrap.name = name;
        if (picture != null) loadArt(cover, picture, tw);
        wrap.addView(t, new FrameLayout.LayoutParams(tw, th, Gravity.CENTER));

        final View ring = new View(this);
        ring.setBackground(new EdgeRing(V.dpf(14), pad));
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setContentDescription(title);
        wrap.setOnFocusChangeListener((v, has) -> {
            wrap.animate().scaleX(cardZoom(wrap, has)).scaleY(cardZoom(wrap, has))
                    .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
            if (!glideFocus(wrap, has)) ring.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
            bg.setColor(has ? SVC_FILL_FOCUS : SVC_FILL);
            if (has) hero.run();
            else applyFyPendingOnLeave(); // newer lists waiting for the row: once the highlight leaves it
        });
        wrap.setOnClickListener(v -> ok.run());
        return wrap;
    }

    /** An add-on title's card tag: its IMDb (or TMDB) id, else its name. */
    private static String aoItemKey(Nuvio.Item it) {
        return !TextUtils.isEmpty(it.imdbId) ? it.imdbId : "t:" + (it.title == null ? "" : it.title.toLowerCase(Locale.ROOT));
    }

    /**
     * Switch tile at the start of the Watchlist shelf: shows which side OK goes to. It takes a whole grid column,
     * so the titles after it line up with the streaming services below.
     */
    private FrameLayout makeShelfSwitch(final String toSide) {
        int tw = tileW(), th = tileH(), pad = V.dp(CARD_PAD);
        final FrameLayout wrap = new FrameLayout(this);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        wrap.setTag(WL_SWITCH);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(tw + pad * 2, th + pad * 2));

        LinearLayout t = U.col(this);
        t.setGravity(Gravity.CENTER);
        t.setPadding(V.dp(6), 0, V.dp(6), 0);
        t.setBackground(V.shape(0x24FFFFFF, 11, V.LINE));
        int ic = V.dp(17);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(SIDE_FY.equals(toSide) ? Glyphs.sparkle(ic, V.accent())
                : SIDE_GAMES.equals(toSide) ? Glyphs.ball(ic, V.accent()) : SIDE_WL.equals(toSide) ? Glyphs.bookmark(ic, V.accent()) : Glyphs.poster(ic, V.accent()));
        t.addView(icon, new LinearLayout.LayoutParams(ic, ic)); // these drawings have no size of their own: WRAP put them right of the middle (1.10)
        final String name = sideName(toSide);
        TextView label = V.text(this, name, V.row(10.5f), 700, V.TEXT);
        label.setGravity(Gravity.CENTER);
        // an add-on list's name can be long: two lines, then "ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â¦"
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(label, lp(U.WRAP, U.WRAP, 0, 5, 0, 0));
        if (label.getPaint().measureText(name) > tw - V.dp(12)) { // two lines and the hint fill the card (1.9.2)
            icon.setVisibility(View.GONE);
            ((ViewGroup.MarginLayoutParams) label.getLayoutParams()).topMargin = 0; // in the middle, without the icon's gap (1.9.4)
        }
        TextView hint = V.text(this, Tr.s(R.string.hm_ok_switch), V.row(8.5f), 600, U.alpha(V.TEXT, EXTRA_ALPHA));
        V.ellipsize(hint);
        hint.setTextScaleX(V.narrower(hint.getPaint().measureText(hint.getText().toString()), tw - V.dp(12))); // a longer language (1.9.2)
        t.addView(hint, lp(U.WRAP, U.WRAP, 0, 2, 0, 0));
        wrap.addView(t, new FrameLayout.LayoutParams(tw, th, Gravity.CENTER));

        final View ring = new View(this);
        ring.setBackground(new EdgeRing(V.dpf(14), pad));
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setContentDescription(Tr.s(R.string.hm_show_side, name));
        wrap.setOnFocusChangeListener((v, has) -> {
            wrap.animate().scaleX(cardZoom(wrap, has)).scaleY(cardZoom(wrap, has))
                    .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
            if (!glideFocus(wrap, has)) ring.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
            if (!has) applyFyPendingOnLeave();
        });
        wrap.setOnClickListener(v -> {
            saveSide(toSide);
            wlSide = toSide;
            takeWaitingLists();
            fillWatchlist();
            V.unclip(wlRow);
            wlRow.setAlpha(0.35f);
            wlRow.animate().alpha(1f).setDuration(200).start();
        });
        return wrap;
    }

    /**
     * Whether an add-on list's row ends in a See all card (1.9.1, GitHub #10): only where there is more to see than the
     * shelf shows (SeeAll.offered). Never on the For you side; the Watchlist has its own, with more than it shows here.
     */
    static boolean seeAllOn(Addons.HomeList h) {
        return h != null && h.catalog != null && SeeAll.offered(h.catalog.skip, h.firstPage, Addons.SHELF_ITEMS, h.after);
    }

    /**
     * See all, at the end of an add-on list's row and the Watchlist's, or at its start (1.9.3): the size of a title card, a grid of posters and the words. OK opens
     * the whole list as a poster grid (the service page, given the list instead of a service). {@code h}: null for the Watchlist. Its tag keeps the
     * highlight on it through a refill of the row; Right on it stays put, as at any row's end.
     */
    private FrameLayout makeSeeAll(final Addons.HomeList h, final Nuvio.Item first) {
        int tw = tileW(), th = tileH(), pad = V.dp(CARD_PAD);
        final FrameLayout wrap = new FrameLayout(this);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        wrap.setTag(SEE_ALL);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(tw + pad * 2, th + pad * 2));

        wrap.addView(seeAllFace(this, 11, V.row(10.5f)), new FrameLayout.LayoutParams(tw, th, Gravity.CENTER));

        final View ring = new View(this);
        ring.setBackground(new EdgeRing(V.dpf(14), pad));
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setContentDescription(Tr.s(R.string.hm_see_all));
        wrap.setOnFocusChangeListener((v, has) -> {
            wrap.animate().scaleX(cardZoom(wrap, has)).scaleY(cardZoom(wrap, has))
                    .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
            if (!glideFocus(wrap, has)) ring.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
            if (has && first != null) showItem(first, h != null ? h.name : Tr.s(R.string.hm_watchlist)); // the row starts here (1.9.4), so with its first title behind it
            if (!has) applyFyPendingOnLeave(); // newer lists waiting for the row: once the highlight leaves it
        });
        wrap.setOnClickListener(v -> openSeeAll(h));
        return wrap;
    }

    /** What a See all card shows: a grid of posters and the words. Also at the end of a streaming page's rows (1.9.2). */
    static View seeAllFace(Context c, float corner, float sp) {
        LinearLayout t = U.col(c);
        t.setGravity(Gravity.CENTER);
        t.setPadding(V.dp(6), 0, V.dp(6), 0);
        t.setBackground(V.shape(0x24FFFFFF, corner, V.LINE));
        int ic = V.dp(17);
        ImageView icon = new ImageView(c);
        android.graphics.drawable.Drawable grid = Glyphs.grid(ic, V.accent());
        icon.setImageDrawable(grid);
        // its own width: a glyph has no size of its own, and an ImageView that wraps one is a pixel wide
        t.addView(icon, new LinearLayout.LayoutParams(grid.getBounds().width(), ic));
        TextView label = V.text(c, Tr.s(R.string.hm_see_all), sp, 700, V.TEXT);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2); // "Zobacz wszystkie" is wider than a poster
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
        p.topMargin = V.dp(5);
        t.addView(label, p);
        return t;
    }

    /** The whole of an add-on list, or (null) of the Watchlist, as a poster grid; Back comes back to See all, the row where it was. */
    private void openSeeAll(Addons.HomeList h) {
        startActivity(new Intent(this, ServiceActivity.class).putExtra(ServiceActivity.EXTRA_LIST, h != null ? h.key : SpotSource.WL)
                .putExtra(ServiceActivity.EXTRA_NAME, h != null ? h.name : Tr.s(R.string.hm_watchlist)).putExtra(ServiceActivity.EXTRA_FROM, h != null ? h.addonName : ""));
    }

    /** The menu of a film or series, with "Another picture" after its ways to open it (1.10.1). */
    private void showFilmMenu(final Nuvio.Item it, String[] opts, final GlassMenu.Pick pick) {
        if (TextUtils.isEmpty(Streaming.tmdbKey(this)) || wallpaperMode()) { // none to choose from, or it wouldn't show
            glassMenu.show(it.title, opts, pick);
            return;
        }
        final int at = Math.min(opts.length, U.installedPlayerPkgs(this).size() > 1 ? 3 : 2); // after Open in and Open with
        final List<String> all = new ArrayList<>(java.util.Arrays.asList(opts));
        all.add(at, Tr.s(R.string.op_another));
        glassMenu.show(it.title, all.toArray(new String[0]), which -> {
            if (which == at) otherPictures(it);
            else pick.onPick(which > at ? which - 1 : which);
        });
    }

    private void showWatchlistMenu(final Nuvio.Item it) {
        if (it == null || glassMenu == null) return;
        final Nuvio.Item cwMatch = findInContinue(it);
        final List<String> players = U.installedPlayerPkgs(this);
        final boolean multi = players.size() > 1;
        final String openLbl = cwMatch != null
                ? Nuvio.Resume.label(cwMatch.watchNextType, cwMatch.positionMs, U.nuvioLabel(this, cwMatch.pkg))
                : Tr.s(R.string.open_in, U.playerLabel(this, U.playerPkg(this)));
        String[] opts = multi
                ? new String[] {Tr.s(R.string.details), openLbl, Tr.s(R.string.open_with), Tr.s(R.string.wl_remove)}
                : new String[] {Tr.s(R.string.details), openLbl, Tr.s(R.string.wl_remove)};
        showFilmMenu(it, opts, which -> {
            if (which == 0) {
                openDetails(cwMatch != null ? cwMatch : it);
            } else if (which == 1) {
                if (cwMatch != null) Nuvio.open(this, cwMatch);
                else Streaming.open(this, it);
            } else if (multi && which == 2) {
                showOpenWithMenu(cwMatch != null ? cwMatch : it, players);
            } else {
                Watchlist.remove(this, it, null);
            }
        });
    }

    /** Newer picks and lists that waited while you were in the row: another list comes up in it, so now's the time. */
    private void takeWaitingLists() {
        if (fyPending != null) {
            fyItems.clear();
            fyItems.addAll(fyPending);
            fyKeys = keysOf(fyPending);
            fyPending = null;
        }
        if (aoItemsPending != null) setAddonShelf(aoListsPending, aoItemsPending);
        takeWaitingGames();
    }

    private void takeWaitingGames() {
        if (gamesPending == null) return;
        games = gamesPending;
        gamesPending = null;
    }

    /** The highlight is on the Watchlist shelf, or on the menu held open on one of its cards: closing that brings it back there. */
    private boolean inWatchlistRow() {
        View at = glassMenu == null ? null : glassMenu.openedFrom();
        if (at == null) at = getCurrentFocus();
        return at != null && isListRow(at.getParent());
    }

    /** New For you picks and add-on lists wait while the viewer is in the shelf, then land once focus leaves it. */
    private void applyFyPendingOnLeave() {
        if (fyPending == null && aoItemsPending == null && gamesPending == null) return;
        U.MAIN.post(() -> {
            if ((fyPending != null || aoItemsPending != null || gamesPending != null) && wlRow != null && !inWatchlistRow()) {
                if (fyPending != null) {
                    List<Nuvio.Item> next = fyPending;
                    fyPending = null;
                    fyItems.clear();
                    fyItems.addAll(next);
                    fyKeys = keysOf(next);
                }
                if (aoItemsPending != null) setAddonShelf(aoListsPending, aoItemsPending);
                takeWaitingGames();
                fillWatchlist();
                V.unclip(wlRow);
            }
        });
    }

    /** What the For you cards show (not just which titles), so a language change or new reason still redraws. */
    private static String keysOf(List<Nuvio.Item> items) {
        StringBuilder sb = new StringBuilder();
        for (Nuvio.Item it : items) {
            sb.append(ForYou.itemKey(it)).append('|').append(it.title).append('|')
                    .append(it.channel).append('|').append(it.thumb).append(';');
        }
        return sb.toString();
    }

    private void showForYouMenu(final Nuvio.Item it) {
        if (it == null || glassMenu == null) return;
        final List<String> players = U.installedPlayerPkgs(this);
        final boolean multi = players.size() > 1;
        final String openLbl = Tr.s(R.string.open_in, U.playerLabel(this, U.playerPkg(this)));
        final boolean saved = Watchlist.contains(this, it);
        final String wlLbl = saved ? Tr.s(R.string.wl_remove) : Tr.s(R.string.wl_add);
        String[] opts = multi
                ? new String[] {Tr.s(R.string.details), openLbl, Tr.s(R.string.open_with), wlLbl, Tr.s(R.string.not_interested)}
                : new String[] {Tr.s(R.string.details), openLbl, wlLbl, Tr.s(R.string.not_interested)};
        showFilmMenu(it, opts, which -> {
            if (which == 0) {
                openDetails(it);
            } else if (which == 1) {
                ForYou.opened(this, it);
                Streaming.open(this, it);
            } else if (multi && which == 2) {
                ForYou.opened(this, it);
                showOpenWithMenu(it, players);
            } else if ((!multi && which == 2) || (multi && which == 3)) {
                if (saved) Watchlist.remove(this, it, null); // as the menu said
                else Watchlist.add(this, it, null);
            } else {
                ForYou.hide(this, it);
                String rk = ForYou.itemKey(it);
                for (int i = fyItems.size() - 1; i >= 0; i--) {
                    if (rk.equals(ForYou.itemKey(fyItems.get(i)))) fyItems.remove(i);
                }
                fyKeys = keysOf(fyItems);
                fyPending = null;
                fillWatchlist();
                if (wlRow != null) V.unclip(wlRow);
                Say.show(this, Tr.s(R.string.hm_fy_fewer), Toast.LENGTH_SHORT);
            }
        });
    }

    private void showAddonItemMenu(final Nuvio.Item it) {
        if (it == null || glassMenu == null) return;
        final List<String> players = U.installedPlayerPkgs(this);
        final boolean multi = players.size() > 1;
        final String openLbl = Tr.s(R.string.open_in, U.playerLabel(this, U.playerPkg(this)));
        final boolean saved = Watchlist.contains(this, it);
        final String wlLbl = saved ? Tr.s(R.string.wl_remove) : Tr.s(R.string.wl_add);
        String[] opts = multi
                ? new String[] {Tr.s(R.string.details), openLbl, Tr.s(R.string.open_with), wlLbl}
                : new String[] {Tr.s(R.string.details), openLbl, wlLbl};
        showFilmMenu(it, opts, which -> {
            if (which == 0) {
                openDetails(it);
            } else if (which == 1) {
                Streaming.open(this, it);
            } else if (multi && which == 2) {
                showOpenWithMenu(it, players);
            } else if (saved) {
                Watchlist.remove(this, it, null);
            } else {
                saveAddonItem(it);
            }
        });
    }

    /**
     * Saves a title from an add-on list once it's found on TMDB: with its TMDB id (For you can use it then) and
     * TMDB's pictures in place of add-on ones that can't be saved (see Watchlist.save).
     */
    private void saveAddonItem(final Nuvio.Item it) {
        // the Watchlist shelf shows it once it's written (the Watchlist pref changes); a profile switch meanwhile
        // drops it (Watchlist.Result.PROFILE_CHANGED): nothing more for Home to do either way
        Watchlist.add(this, it, null);
    }

    // ------------------------------------------------------------------ Stremio add-on lists on the Watchlist shelf

    private void setAddonShelf(List<Addons.HomeList> lists, Map<String, List<Nuvio.Item>> items) {
        aoListsPending = null;
        aoItemsPending = null;
        aoLists = lists == null ? new ArrayList<>() : lists;
        aoItems.clear();
        if (items != null) aoItems.putAll(items);
        aoSig = addonShelfSig(aoLists, aoItems);
    }

    /** Puts loaded add-on lists on the shelf, or keeps them for when the shelf loses focus. */
    private void showAddonShelf(List<Addons.HomeList> lists, Map<String, List<Nuvio.Item>> items) {
        if (addonShelfSig(lists, items).equals(aoSig)) {
            aoListsPending = null; // what's on screen is the newest; drop an older queued one
            aoItemsPending = null;
            return;
        }
        if (inWatchlistRow()) {
            aoListsPending = lists;
            aoItemsPending = items;
            return;
        }
        setAddonShelf(lists, items);
        fillWatchlist();
        if (wlRow != null) V.unclip(wlRow);
    }

    /** What the add-on sides show, so an unchanged reload doesn't redraw the shelf. */
    private static String addonShelfSig(List<Addons.HomeList> lists, Map<String, List<Nuvio.Item>> items) {
        StringBuilder sb = new StringBuilder();
        for (Addons.HomeList h : lists) {
            sb.append(h.key).append('|').append(h.name).append('|').append(h.addonName).append('|').append(seeAllOn(h)).append('{');
            List<Nuvio.Item> l = items.get(h.key);
            if (l != null) for (Nuvio.Item it : l) sb.append(aoItemKey(it)).append('|').append(it.title).append('|').append(it.thumb).append(';');
            sb.append('}');
        }
        return sb.toString();
    }

    /** Reads the picked add-on lists again (each from the add-on when its saved copy isn't fresh: Addons.shelfFresh). */
    private void loadAddonShelf() {
        if (prefs == null) return;
        aoAskedAt = SystemClock.elapsedRealtime(); // from the asking: a slow add-on isn't asked again while it answers
        final int gen = aoLoads.begin();
        final Context app = getApplicationContext();
        final int expectedRev = Profiles.revision(app);
        final String expectedId = Profiles.activeId(app);
        // The TV's saved copies (no network), at once for every load: after a profile switch the new profile's lists
        // don't wait for the add-ons still answering for the one before.
        U.HERE.execute(() -> {
            Addons.warm(app); // every manifest read once here, so the guide and Settings find them in memory
            showSavedShelf(app, gen, expectedRev, expectedId);
        });
        loadAddonShelfFromAddons();
    }

    /** Load {@code gen}'s lists as the TV has them saved, until the add-ons' own answer is up. On a background thread. */
    private void showSavedShelf(final Context app, final int gen, final int expectedRev, final String expectedId) {
        final List<Addons.HomeList> lists = Addons.shelfLists(app);
        final Map<String, List<Nuvio.Item>> saved = new HashMap<>();
        for (Addons.HomeList h : lists) saved.put(h.key, Addons.shelfItems(app, h, false));
        final String src = SpotSource.of(U.prefs(app));
        final List<Nuvio.Item> spot = readSpotList(app, src, saved, false);
        U.MAIN.post(() -> {
            // a newer load is under way, or this one's answer from the add-ons is up already
            if (isDestroyed() || !aoLoads.savedWanted(gen)) return;
            if (!ForYou.sameProfile(expectedRev, expectedId, Profiles.revision(app), Profiles.activeId(app))) return;
            showAddonShelf(lists, saved);
            if (!spot.isEmpty()) spotListRead(src, spot); // nothing saved says nothing yet: the add-on's answer follows
        });
    }

    /** The add-on shelf from the add-ons (for lists whose saved copy isn't fresh), one load at a time. */
    private void loadAddonShelfFromAddons() {
        if (!aoLoads.startNet()) return; // asked next, for the newest load
        final int gen = aoLoads.newest();
        final Context app = getApplicationContext();
        final int expectedRev = Profiles.revision(app);
        final String expectedId = Profiles.activeId(app);
        U.go(U.IO, () -> {
            Addons.warm(app);
            final List<Addons.HomeList> lists = Addons.shelfLists(app);
            final Map<String, List<Nuvio.Item>> items = Addons.askAll(lists, h -> Addons.shelfItems(app, h, true),
                    () -> showSavedShelf(app, gen, expectedRev, expectedId)); // one doesn't answer: the others are saved by now, and show (1.9.3)
            final String src = SpotSource.of(U.prefs(app));
            final List<Nuvio.Item> spot = readSpotList(app, src, items, true);
            U.MAIN.post(() -> {
                boolean next = aoLoads.netDone(); // this one held the turn
                if (isDestroyed()) return;
                if (next) loadAddonShelfFromAddons(); // for the newest load
                // an older load's answer (another profile, other lists): the newest one's follows
                if (!aoLoads.netWanted(gen)) return;
                if (!ForYou.sameProfile(expectedRev, expectedId, Profiles.revision(app), Profiles.activeId(app))) return;
                aoLoads.netShown(gen);
                showAddonShelf(lists, items);
                spotListRead(src, spot);
            });
            // A day-old manifest (or one a restore left out) is read again: new lists, a new name. Each one read
            // comes back as Addons.P_REV, which loads the shelf again.
            Lanes.safe(() -> Addons.refreshStale(app), null).run();
        }, () -> {
            if (aoLoads.netDone() && !isDestroyed()) loadAddonShelfFromAddons();
        });
    }

    /** The titles of the add-on list picked for the spotlight; {@code read}: the shelf's lists, read just now. Empty when there's none. */
    private static List<Nuvio.Item> readSpotList(Context app, String src, Map<String, List<Nuvio.Item>> read, boolean network) {
        if (read.containsKey(src)) return read.get(src);
        Addons.HomeList h = SpotSource.isAddonList(src) ? Addons.homeList(app, src) : null;
        return h == null ? new ArrayList<>() : Addons.shelfItems(app, h, network);
    }

    private void spotListRead(String src, List<Nuvio.Item> items) {
        if (!SpotSource.isAddonList(src) || !src.equals(SpotSource.of(prefs))) return; // another source since
        spotList = items;
        ownListChanged();
    }

    /**
     * Who is who in Nuvio is different now, or what someone may see (1.10): For you as it's kept, also while you're in it. That's
     * nothing when it was made of a list that isn't theirs any more, and the same as before for everybody else.
     */
    private void ideasAgain() {
        int turn = NuvioConnect.turn();
        if (turn == fyTurn) return;
        fyTurn = turn;
        fyPending = null;
        List<Nuvio.Item> kept = ForYou.loadCached(this).items;
        String keys = keysOf(kept);
        if (keys.equals(fyKeys)) return;
        fyItems.clear();
        fyItems.addAll(kept);
        fyKeys = keys;
        if (prefs.getBoolean(U.P_SPOT_MIX_FY, true)) {
            mergePick();
            syncTrendHero(); // one of them can be the film on screen
        }
        fillWatchlist();
        if (wlRow != null) V.unclip(wlRow);
    }

    private void loadForYou() {
        if (prefs == null || !prefs.getBoolean(U.P_FY_ON, true)) return;
        if (fyInFlight) { fyReloadQueued = true; return; }
        fyInFlight = true;
        fyReloadQueued = false;
        final Context app = getApplicationContext();
        final List<Nuvio.Item> cwSnap = new ArrayList<>(cwItems);
        final int turn = nuvio == null ? NuvioConnect.turn() : nuvio.turn; // of when those were read (1.10)
        final int expectedRev;
        final String expectedId;
        final List<Nuvio.Item> wlSnap;
        synchronized (Profiles.class) {
            expectedRev = Profiles.revision(app);
            expectedId = Profiles.activeId(app);
            wlSnap = Watchlist.load(app);
        }
        U.go(U.IO, () -> {
            final ForYou.Result res = ForYou.build(app, cwSnap, wlSnap, expectedRev, expectedId, turn);
            U.MAIN.post(() -> {
                fyInFlight = false;
                if (isDestroyed()) return;
                if (fyReloadQueued) {
                    fyReloadQueued = false;
                    loadForYou();
                    return;
                }
                if (!ForYou.still(app, expectedRev, expectedId, turn)) {
                    return;
                }
                if (!prefs.getBoolean(U.P_FY_ON, true)) return;
                fyDayIndex = res.dayIndex > 0 ? res.dayIndex : ForYou.currentDayIndex();
                String nextKeys = keysOf(res.items);
                if (nextKeys.equals(fyKeys)) {
                    fyPending = null; // the newest picks are already on screen; drop any older queued list
                    return;
                }
                if (inWatchlistRow()) {
                    fyPending = new ArrayList<>(res.items);
                    return;
                }
                fyPending = null;
                fyItems.clear();
                fyItems.addAll(res.items);
                fyKeys = nextKeys;
                if (prefs.getBoolean(U.P_SPOT_MIX_FY, true)) mergePick();
                fillWatchlist();
                if (wlRow != null) V.unclip(wlRow);
            });
        }, () -> fyInFlight = false);
    }

    private void showOpenWithMenu(final Nuvio.Item it, final List<String> players) {
        if (it == null || glassMenu == null || players == null || players.isEmpty()) return;
        String[] labels = new String[players.size()];
        for (int i = 0; i < players.size(); i++) labels[i] = U.playerLabel(this, players.get(i));
        glassMenu.show(Tr.s(R.string.open_with), labels, pi -> Streaming.openIn(this, it, players.get(pi)));
    }

    private void showContinueMenu(final Nuvio.Item it) {
        if (it == null || glassMenu == null) return;
        final List<String> players = U.installedPlayerPkgs(this);
        final boolean multiPlayer = players.size() > 1;
        final String openLbl = Nuvio.Resume.label(it.watchNextType, it.positionMs, U.nuvioLabel(this, it.pkg));
        final List<String> opts = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        opts.add(Tr.s(R.string.details));
        acts.add(() -> openDetails(it));
        opts.add(openLbl);
        acts.add(() -> Nuvio.open(this, it));
        if (multiPlayer) {
            opts.add(Tr.s(R.string.open_with));
            acts.add(() -> showOpenWithMenu(it, players));
        }
        if (it.account == null && Profiles.isMultiProfile(this)) { // the account knows whose it is
            opts.add(Tr.s(R.string.hm_cw_whose));
            acts.add(() -> showWhoseMenu(it));
        }
        opts.add(Tr.s(R.string.hm_cw_hide));
        acts.add(() -> hideContinueItem(it));
        showFilmMenu(it, opts.toArray(new String[0]), which -> acts.get(which).run());
    }

    /** Hold OK on a card of Recently opened (1.9.2). */
    private void showOpenedMenu(final Nuvio.Item it) {
        if (glassMenu == null) return;
        final List<String> players = U.installedPlayerPkgs(this);
        final List<String> opts = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        opts.add(Tr.s(R.string.details));
        acts.add(() -> openDetails(it));
        if (players.size() > 1) {
            opts.add(Tr.s(R.string.open_with));
            acts.add(() -> showOpenWithMenu(it, players));
        }
        if (!Watchlist.contains(this, it)) {
            opts.add(Tr.s(R.string.wl_add));
            acts.add(() -> Watchlist.add(this, it, null));
        }
        opts.add(Tr.s(R.string.hm_opened_remove));
        acts.add(() -> Opened.remove(this, it));
        opts.add(Tr.s(R.string.hm_opened_clear));
        acts.add(() -> Opened.clear(this));
        glassMenu.show(it.title, opts.toArray(new String[0]), which -> acts.get(which).run());
    }

    /** "Whose is this?" (1.9.2, one row instead of three): each other profile by name, Everyone, Not mine. */
    private void showWhoseMenu(final Nuvio.Item it) {
        final String activeId = Profiles.activeId(this);
        final List<String> opts = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        for (final Profiles.Profile p : Profiles.list(this)) {
            if (p.id.equals(activeId)) continue;
            opts.add(p.name);
            acts.add(() -> {
                Profiles.assignCwTo(this, it, p.id);
                Say.show(this, Tr.s(R.string.hm_cw_moved, p.name), Toast.LENGTH_SHORT);
            });
        }
        opts.add(Tr.s(R.string.hm_cw_everyone));
        acts.add(() -> {
            Profiles.shareCwForAll(this, it);
            Say.show(this, Tr.s(R.string.hm_cw_shared), Toast.LENGTH_SHORT);
        });
        opts.add(Tr.s(R.string.hm_cw_not_mine));
        acts.add(() -> {
            Profiles.markCwNotMine(this, it);
            Say.show(this, Tr.s(R.string.hm_cw_removed), Toast.LENGTH_SHORT);
        });
        glassMenu.show(Tr.s(R.string.hm_cw_whose), opts.toArray(new String[0]), which -> acts.get(which).run());
    }

    /** "Back to undo": puts back the title you hid last. Null once the message has gone or you went on. */
    private Runnable undoHide;
    private final Runnable undoOver = () -> undoHide = null;
    /** The card the highlight goes to when Continue watching fills again, by its tag; null: the one it's on. */
    private String cwWant;
    /** {@link #inputVersion} then: after another button it stays where you are. */
    private int cwWantAt;

    /** Back, while the message is up: the title is there again. */
    private boolean undoHidden() {
        Runnable undo = undoHide;
        if (undo == null) return false;
        undoOver.run();
        Say.hush(this);
        undo.run();
        return true;
    }

    /** Whether a button means that you went on: any but Back itself, and Volume. */
    static boolean goesOn(int code) {
        return code != KeyEvent.KEYCODE_BACK && code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN && code != KeyEvent.KEYCODE_VOLUME_MUTE;
    }

    private void hideContinueItem(final Nuvio.Item it) {
        if (it == null || prefs == null) return;
        String key = cwHideKey(it);
        if (key.isEmpty()) return;
        final String was = prefs.getString(U.P_CW_HIDDEN, "");
        java.util.Map<String, Long> map = parseHiddenCw(was);
        long stamp = Math.max(it.engaged, System.currentTimeMillis());
        final Long before = map.put(key, stamp);
        prefs.edit().putString(U.P_CW_HIDDEN, formatHiddenCw(map)).apply();
        Say.show(this, Tr.s(R.string.hm_cw_hidden), Toast.LENGTH_LONG);
        final int whose = Profiles.revision(this);
        undoHide = () -> {
            if (Profiles.revision(this) != whose) return;
            java.util.Map<String, Long> now = parseHiddenCw(prefs.getString(U.P_CW_HIDDEN, ""));
            for (java.util.Map.Entry<String, Long> e : parseHiddenCw(was).entrySet()) now.putIfAbsent(e.getKey(), e.getValue()); // the oldest one, when this was one too many
            if (before == null) now.remove(key);
            else now.put(key, before);
            cwWant = it.key();
            cwWantAt = inputVersion;
            prefs.edit().putString(U.P_CW_HIDDEN, formatHiddenCw(now)).apply();
        };
        U.MAIN.removeCallbacks(undoOver);
        U.MAIN.postDelayed(undoOver, Say.time(Toast.LENGTH_LONG));
    }

    /** Clean Liquid Glass long-press menu: Details, Continue watching / Open in <player>, optional Open with…. */
    private void showTitleMenu(final Nuvio.Item it, final Nuvio.Item shown, boolean isWatching, final Runnable onLaunch) {
        if (it == null || glassMenu == null) return;
        final List<String> players = U.installedPlayerPkgs(this);
        final boolean multi = players.size() > 1;
        final Nuvio.Item there = findInContinue(it); // then it opens where you were watching it, as onLaunch does
        final String openLbl = isWatching ? Tr.s(R.string.hm_continue_action) : Tr.s(R.string.open_in, U.playerLabel(this, there != null && !TextUtils.isEmpty(there.pkg) ? there.pkg : U.playerPkg(this)));
        String[] opts = multi
                ? new String[] {Tr.s(R.string.details), openLbl, Tr.s(R.string.open_with)}
                : new String[] {Tr.s(R.string.details), openLbl};
        showFilmMenu(shown, opts, which -> {
            if (which == 0) openDetails(it);
            else if (which == 1) onLaunch.run();
            else if (multi && which == 2) showOpenWithMenu(it, players);
        });
    }

    private Nuvio.Item findInContinue(Nuvio.Item it) {
        if (it == null) return null;
        for (Nuvio.Item c : cwItems) {
            if (sameContinueTitle(it, c)) return c;
        }
        return null;
    }

    static boolean sameContinueTitle(Nuvio.Item title, Nuvio.Item candidate) {
        if (!mediaType(title).equals(mediaType(candidate))) return false;
        final String ti = imdb(title), ci = imdb(candidate);
        if (ti != null && ci != null) return ti.equals(ci); // two films can share a name (1.10.2)
        final long tn = tmdb(title), cn = tmdb(candidate); // not one that was only found by its name
        if (tn > 0 && cn > 0) return tn == cn;
        if (title.tmdbId > 0 && (candidate.tmdbId == title.tmdbId || candidate.matchId == title.tmdbId)) return true;
        String ct = candidate.title == null ? "" : candidate.title.trim();
        if (ct.isEmpty()) return false;
        if (title.title != null && ct.equalsIgnoreCase(title.title.trim())) return true;
        return title.origTitle != null && !title.origTitle.trim().isEmpty()
                && ct.equalsIgnoreCase(title.origTitle.trim());
    }

    static String cwHideKey(Nuvio.Item it) {
        if (it == null) return "";
        long id = it.tmdbId > 0 ? it.tmdbId : it.matchId;
        if (id > 0) return mediaType(it) + ":id:" + id;
        String t = it.title == null ? "" : it.title.trim().toLowerCase(java.util.Locale.ROOT);
        t = t.replace('|', ' ').replace('=', ' ').replace('\n', ' ');
        return t.isEmpty() ? "" : mediaType(it) + ":t:" + t;
    }

    static java.util.Map<String, Long> parseHiddenCw(String raw) {
        java.util.Map<String, Long> out = new java.util.LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            int eq = line.lastIndexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            if (k.isEmpty()) continue;
            try { out.put(k, Long.parseLong(line.substring(eq + 1).trim())); } catch (Throwable ignored) {}
        }
        return out;
    }

    /** This many titles taken out of Continue watching are remembered. */
    static final int CW_HIDDEN_MAX = 120;

    static String formatHiddenCw(java.util.Map<String, Long> map) {
        if (map == null || map.isEmpty()) return "";
        // the newest ones: until 1.10.1 the first 120 stayed, and a title hidden after that came back
        List<java.util.Map.Entry<String, Long>> newest = new ArrayList<>(map.entrySet());
        java.util.Collections.sort(newest, (a, b) -> Long.compare(b.getValue(), a.getValue()));
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, Long> e : newest.subList(0, Math.min(CW_HIDDEN_MAX, newest.size()))) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    /** True when the user hid this item and hasn't re-watched it since. */
    static boolean isCwHidden(Nuvio.Item it, java.util.Map<String, Long> hidden) {
        if (it == null || hidden == null || hidden.isEmpty()) return false;
        Long at = hidden.get(cwHideKey(it));
        if (at == null && it.title != null && !it.title.trim().isEmpty()) {
            String titleKey = mediaType(it) + ":t:" + it.title.trim().toLowerCase(java.util.Locale.ROOT)
                    .replace('|', ' ').replace('=', ' ').replace('\n', ' ');
            at = hidden.get(titleKey);
        }
        if (at == null) return false;
        return it.engaged <= 0 || it.engaged <= at;
    }

    static void filterHiddenCw(List<Nuvio.Item> list, java.util.Map<String, Long> hidden) {
        if (list == null || list.isEmpty() || hidden == null || hidden.isEmpty()) return;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (isCwHidden(list.get(i), hidden)) list.remove(i);
        }
    }

    private String remainingLine(Nuvio.Item it) {
        if (!it.minutesKnown()) {
            String pct = it.percentLine(); // only the share watched is known
            return pct != null ? pct : it.meta();
        }
        return it.leftLine();
    }

    private void showItem(Nuvio.Item it, String label) {
        String line = !TextUtils.isEmpty(it.episode) ? it.episode : it.meta();
        String remaining = it.percentLine(); // only the share watched known: no minutes, no "done by"
        if (it.minutesKnown()) {
            remaining = it.leftLine() + " \u00b7 " + Sleep.doneBy(this, it.leftMs());
        }
        String logo = LogoFit.none(it.logo) ? null : it.logo;
        final String k = it.key();
        String art = heroArt(it);
        cardItem = it;
        cardKey = k;
        setHero(k, label, it.title, logo, line, it.progress(), remaining, art);
        if (TextUtils.isEmpty(logo) && FilmPictures.known(it)) { // also one its app only gave an IMDb number of (1.10.1)
            U.IO.execute(() -> {
                String l = Streaming.tmdbLogo(getApplicationContext(), it);
                if (l != null) U.MAIN.post(() -> {
                    it.logo = l;
                    if (k.equals(heroKey)) loadHeroLogo(l);
                });
            });
        }
    }

    // --- streaming services (Nuvio Personalized folders)

    /** The services heading: "on" the player Auto picks now, or the one chosen. And Open, on a film's page that's still up. */
    private void showPlayerName() {
        if (detailsSheet != null) detailsSheet.nameOpen();
        if (lastHero != null && lastHero.key instanceof String && ((String) lastHero.key).startsWith("svc:") && !"svc:live".equals(lastHero.key)) { // on a service
            lastHero = new HeroState(lastHero.key, Tr.s(R.string.sv_streaming_on, U.playerLabel(this, U.playerPkg(this))), lastHero.title, lastHero.logoUrl, lastHero.line, lastHero.progress, lastHero.remaining, lastHero.art);
            if (lastHero.key.equals(displayedHeroKey)) heroLabel.setText(lastHero.label);
        }
        if (svcSub != null) svcSub.setText(Tr.s(R.string.hm_on_player, U.playerLabel(this, U.playerPkg(this))));
    }

    /**
     * Forgets the player Auto picked, so the next look picks from the apps installed now (Codex's beta.6 review, F1:
     * Nuvio installed while Home was away reached the dock, but Open and Continue watching still used the old pick).
     * The count is read first, so a change after it is seen on the next return. A chosen player stays chosen.
     */
    private void forgetPlayer() {
        playersSeen = Apps.changeCount(this);
        U.clearNuvioCache();
    }

    private void fillServices() {
        showPlayerName(); // the app list changed: Auto's player may have too
        svcRow.removeAllViews();
        int tw = tileW(), th = tileH();
        // 1.9.4 (GitHub #21): in Classic one of your collections can stand in for them, under its own name
        final Folders.Shelf instead = cinemaDock || collections.isEmpty() ? null : collections.get(0);
        final boolean shown = instead == null && prefs.getBoolean(U.P_SERVICES, true); // 1.9.2: the whole row off, GitHub #21
        final ViewGroup heading = (ViewGroup) svcSub.getParent();
        final TextView head = (TextView) heading.getChildAt(0);
        if (instead != null) oneLine(head);
        head.setText(instead != null ? instead.title : Tr.s(R.string.hm_services));
        svcSub.setVisibility(shown ? View.VISIBLE : View.GONE);
        heading.setVisibility(!minimal && (cinemaDock || instead != null) ? View.VISIBLE : View.GONE); // in Classic the logos say it (1.10.1)
        List<Streaming.Service> ordered = new ArrayList<>();
        for (Streaming.Service sv : Streaming.ALL) {
            if (!prefs.getBoolean("svc_hide_" + sv.key, false) && prefs.getBoolean("svc_pin_" + sv.key, false)) ordered.add(sv);
        }
        for (Streaming.Service sv : Streaming.ALL) {
            if (!prefs.getBoolean("svc_hide_" + sv.key, false) && !prefs.getBoolean("svc_pin_" + sv.key, false)) ordered.add(sv);
        }
        if (!shown) ordered.clear();
        for (final Streaming.Service sv : ordered) {
            final int pad = V.dp(3);
            final FrameLayout wrap = new FrameLayout(this);
            wrap.setFocusable(true);
            wrap.setFocusableInTouchMode(true);
            wrap.setClipChildren(false);
            wrap.setClipToPadding(false);
            wrap.setLayoutParams(new LinearLayout.LayoutParams(tw + pad * 2, th + pad * 2));

            final FrameLayout t = new FrameLayout(this);
            V.round(t, 11);
            // Clear glass (or the flat colour of the service's own cover) and the brand logo, with a neutral rim.
            final int[] tileFill = {SVC_FILL, SVC_FILL_FOCUS};
            final GradientDrawable tileBg = V.shape(tileFill[0], 11, V.HAIRLINE);
            t.setBackground(tileBg);
            final TextView name = V.text(this, sv.name, V.row(12), 800, V.TEXT);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            t.addView(name, U.flp(U.MATCH, U.WRAP, Gravity.CENTER, 4, 0, 4, 0));
            final boolean hasLogo = !TextUtils.isEmpty(sv.logo);
            final ImageView cover = V.image(this, hasLogo ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
            if (hasLogo) {
                // Until it is measured (and if it turns out to be a picture), a logo fits the tile's logo box.
                int px = Math.round(tw * (1 - LogoFit.BOX_W) / 2), py = Math.round(th * (1 - LogoFit.BOX_H) / 2);
                cover.setPadding(px, py, px, py);
            }
            t.addView(cover, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            final String art = hasLogo ? sv.logo : sv.cover;
            final LogoFit.Art ready = LogoFit.cached(art, tw, th);
            if (ready != null) {
                showLogo(wrap, tileBg, tileFill, name, cover, ready, false);
            } else if (!TextUtils.isEmpty(art)) {
                final Context app = getApplicationContext();
                U.IMG.execute(() -> {
                    final LogoFit.Art a = LogoFit.load(app, art, tw, th);
                    if (a != null) U.MAIN.post(() -> showLogo(wrap, tileBg, tileFill, name, cover, a, true));
                    else logoMissed = true;
                });
            }
            FrameLayout.LayoutParams innerLp = new FrameLayout.LayoutParams(tw, th, Gravity.CENTER);
            wrap.addView(t, innerLp);

            final View ring = new View(this);
            ring.setBackground(new EdgeRing(V.dpf(14), pad));
            ring.setAlpha(0f);
            wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

            wrap.setContentDescription(sv.name);
            // Focus keeps the logo as it is (no brand animation): a lighter tile and the ring, like the other cards.
            wrap.setOnFocusChangeListener((v, has) -> {
                wrap.animate().scaleX(cardZoom(wrap, has)).scaleY(cardZoom(wrap, has))
                        .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
                if (!glideFocus(wrap, has)) ring.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
                tileBg.setColor(tileFill[has ? 1 : 0]);
                if (has) {
                    setHero("svc:" + sv.key, Tr.s(R.string.sv_streaming_on, U.playerLabel(this, U.playerPkg(this))), sv.name, sv.logo,
                            Tr.s(R.string.hm_svc_line), 0, null, sv.hero);
                }
            });
            wrap.setTag("svc:" + sv.key); // focus and Details' return find the same service after a refill
            wrap.setOnClickListener(v -> openService(sv.key));
            wrap.setOnLongClickListener(v -> { serviceMenu(sv); return true; });
            addToRow(svcRow, wrap);
        }
        if (instead != null) for (Folders.Folder f : instead.folders) addToRow(svcRow, makeFolderTile(instead, f));
        shelvesChanged();
        refreshDockCaption();
    }

    /** Service tile glass, unfocused and focused. */
    private static final int SVC_FILL = 0x12FFFFFF, SVC_FILL_FOCUS = 0x24FFFFFF;

    /**
     * Puts a fitted logo on its service tile: a trimmed logo at its exact size in the middle (on its cover's flat
     * colour, if it came from one); a picture as before. Fades in unless it was ready in memory.
     */
    private static void showLogo(View wrap, GradientDrawable tileBg, int[] tileFill, TextView name, ImageView cover,
                                 LogoFit.Art a, boolean fade) {
        cover.setImageBitmap(a.bitmap);
        if (a.trimmed) {
            cover.setScaleType(ImageView.ScaleType.FIT_XY);
            cover.setPadding(0, 0, 0, 0);
            cover.setLayoutParams(new FrameLayout.LayoutParams(a.bitmap.getWidth(), a.bitmap.getHeight(), Gravity.CENTER));
            if (a.bg != 0) {
                tileFill[0] = a.bg;
                tileFill[1] = LogoFit.lighten(a.bg, 0.14f);
                tileBg.setColor(tileFill[wrap.hasFocus() ? 1 : 0]);
            }
        }
        name.setVisibility(View.GONE);
        if (fade) fadeIn(cover);
    }

    private void serviceMenu(final Streaming.Service sv) {
        final boolean pinned = prefs.getBoolean("svc_pin_" + sv.key, false);
        int hiddenCount = 0;
        for (Streaming.Service s : Streaming.ALL) if (prefs.getBoolean("svc_hide_" + s.key, false)) hiddenCount++;
        final String pin = pinned ? Tr.s(R.string.hm_svc_unpin) : Tr.s(R.string.hm_svc_pin);
        final String[] items = hiddenCount > 0
                ? new String[] {pin, Tr.s(R.string.hide_from_home), Tr.s(R.string.hm_svc_show_hidden, hiddenCount)}
                : new String[] {pin, Tr.s(R.string.hide_from_home)};
        glassMenu.show(sv.name, items, which -> {
            if (which == 0) prefs.edit().putBoolean("svc_pin_" + sv.key, !pinned).apply();
            else if (which == 1) prefs.edit().putBoolean("svc_hide_" + sv.key, true).apply();
            else {
                SharedPreferences.Editor e = prefs.edit();
                for (Streaming.Service s : Streaming.ALL) e.remove("svc_hide_" + s.key);
                e.apply();
            }
        });
    }

    /** Shows currently airing Live TV program in the hero when the Live TV tile is focused. */
    private void showLiveHero() {
        String app = Apps.liveTvApp(this);
        if (app != null) {
            // Live TV opens another app (1.7.0): its name, no "on now" from Vesper's guide
            liveChips = null;
            setHero("svc:live", Tr.s(R.string.hm_live_tv), Apps.labelOf(this, app), null,
                    Tr.s(R.string.hm_live_app_line), 0, null, null);
            return;
        }
        GuideActivity.LiveNow ln = liveNow;
        if (ln != null && ln.isCurrent()) {
            liveChips = ln.others.isEmpty() ? null : ln.others;
            setHero("svc:live", "\u25cf " + Tr.s(R.string.hm_live_tv) + "  \u00b7  " + Tr.s(R.string.hm_on_now), ln.titleLine(), null,
                    ln.subtitleShort(), ln.progress(), ln.remainingLine(), null);
        } else {
            liveChips = null; // not the channels of a playlist that was removed meanwhile
            setHero("svc:live", Tr.s(R.string.hm_live_tv), Tr.s(R.string.hm_tv_guide), null,
                    Tr.s(R.string.hm_live_line), 0, null, null);
        }
        if (ln == null || !ln.isCurrent() || Math.abs(System.currentTimeMillis() - liveNowAt) > 5 * 60_000L) {
            loadLiveNow(false);
        }
    }

    private void loadLiveNow(boolean force) {
        if (!liveOnHome()) return; // nothing on Home shows what's on now
        if (Apps.liveTvApp(this) != null) return; // Live TV opens another app: Vesper's guide isn't read (1.7.0)
        if (!force && liveNow != null && liveNow.isCurrent() && Math.abs(System.currentTimeMillis() - liveNowAt) < 5 * 60_000L) return;
        liveNowAt = System.currentTimeMillis();
        final Context app = getApplicationContext();
        U.IO.execute(() -> {
            final GuideActivity.LiveNow ln = GuideActivity.loadOnNow(app);
            U.MAIN.post(() -> {
                if (ln == null && liveNow == null) return;
                liveNow = ln; // nothing on now any more (or its playlist is gone): the plain Live TV tile
                if (liveHeroUp()) { // not when the highlight is leaving Live TV (1.9.0, Codex)
                    heroKey = null;
                    showLiveHero();
                }
            });
        });
    }

    /** Dedicated dark atmospheric crimson/indigo broadcast backdrop when the TV Guide tile is focused. */
    private void showLiveBackdrop() {
        if (wallpaperMode()) return; // your wallpaper stays
        if (picturesAway()) return; // restorePictures draws it when Home is back
        if (liveWallBitmap != null && !liveWallBitmap.isRecycled()) {
            if (wall != null) {
                showOnWall(liveWallBitmap, 0, null);
                wpActive = false;
                if (root.getBackground() != null) root.setBackground(null);
                setTextShade(Tone.NONE); // Vesper's own dark picture
            }
            if (prefs.getBoolean("art_colours", true)) setAccent(LIVE_RED);
            return;
        }
        U.HERE.execute(() -> {
            final Bitmap bm = bakeLiveBackdrop(1280, 720); // sharper than the old 960x540 when stretched to 4K
            U.MAIN.post(() -> {
                if (picturesAway()) return; // Home let go of its pictures meanwhile: drawn again when it's back
                liveWallBitmap = bm; // kept for next time either way
                if (!liveHeroUp() || wallpaperMode()) return; // the highlight left Live TV meanwhile (1.9.0)
                if (wall != null) {
                    showOnWall(bm, 0, null);
                    wpActive = false;
                    if (root.getBackground() != null) root.setBackground(null);
                    setTextShade(Tone.NONE);
                }
                if (prefs.getBoolean("art_colours", true)) setAccent(LIVE_RED);
            });
        });
    }

    // ------------------------------------------------------------------ live preview behind Live TV

    /** After Live TV has had focus for a moment, the channel on now starts playing muted behind it. */
    private void queueLivePreview() {
        U.MAIN.removeCallbacks(liveStart);
        U.MAIN.postDelayed(liveStart, 1500);
    }

    /** What's on now is from a playlist that has been removed or replaced since: the channel itself, or one under "Also live". */
    private boolean liveNowGone() {
        GuideActivity.LiveNow ln = liveNow;
        return ln != null && ln.gone(this);
    }

    private void startLivePreview() {
        final GuideActivity.LiveNow ln = liveNow;
        if (!started || ambient || ln == null || !ln.isCurrent() || ln.streams == null || ln.streams.length() == 0) return;
        if (Apps.liveTvApp(this) != null) return; // Live TV opens another app: no preview of Vesper's channels (1.7.0)
        if (liveNowGone()) return;
        if (liveFocusView == null || !liveFocusView.hasFocus()) return;
        JSONObject st = ln.streams.optJSONObject(0);
        if (st == null) return;
        final String url = st.optString("u");
        if (TextUtils.isEmpty(url)) return;
        final java.util.Map<String, String> h = GuideActivity.headers(st);
        final int token = ++liveToken;
        U.IO.execute(() -> {
            // A 720p variant is plenty behind the Home text and keeps the Shield light. Links from your own playlist
            // are only looked into when they're HLS (one-connection and one-time-token providers).
            String cc = ln.chKey != null && ln.chKey.indexOf(':') > 0 ? ln.chKey.substring(0, ln.chKey.indexOf(':')) : "";
            final String[] best = GuideActivity.shouldProbe(cc, url) ? GuideActivity.bestVariant(url, h, 720, Playlist.isCc(cc)) : new String[] {url, null};
            U.MAIN.post(() -> {
                if (token != liveToken || !started || liveFocusView == null || !liveFocusView.hasFocus()) return;
                ensureLiveVideo();
                try {
                    liveVideo.setVisibility(View.VISIBLE);
                    liveVideo.setVideoURI(Uri.parse(best[0]), h);
                    liveVideo.start();
                } catch (Throwable t) {
                    stopLivePreview();
                }
            });
        });
    }

    private void ensureLiveVideo() {
        if (liveVideo != null) return;
        liveVideo = new LiveVideo(this);
        // Never take focus or sound from Home: the remote stays on Live TV and other audio keeps playing.
        liveVideo.setFocusable(false);
        liveVideo.setFocusableInTouchMode(false);
        liveVideo.setAudioFocusRequest(AudioManager.AUDIOFOCUS_NONE);
        liveVideo.maySleep();
        liveVideo.setOnPreparedListener(mp -> { mp.setVolume(0f, 0f); mp.setLooping(false); });
        liveVideo.setOnInfoListener((mp, what, extra) -> {
            if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) revealLive();
            return false;
        });
        liveVideo.setOnErrorListener((mp, what, extra) -> { stopLivePreview(); return true; });
        liveVideo.setOnCompletionListener(mp -> stopLivePreview());
        liveVideo.setVisibility(View.GONE);
        // Behind the backdrop: the backdrop fading out is what reveals the picture.
        int at = wall == null ? 0 : Math.max(0, root.indexOfChild(wall));
        root.addView(liveVideo, at, new FrameLayout.LayoutParams(U.MATCH, U.MATCH, Gravity.CENTER));
    }

    private void revealLive() {
        if (livePlaying || liveVideo == null || liveVideo.getVisibility() != View.VISIBLE) return;
        livePlaying = true;
        if (wall != null) wall.animate().alpha(0f).setDuration(900).setInterpolator(new DecelerateInterpolator()).start();
        refreshDockCaption();
    }

    private void stopLivePreview() {
        U.MAIN.removeCallbacks(liveStart);
        liveToken++;
        boolean was = livePlaying;
        livePlaying = false;
        if (liveVideo != null) {
            try { liveVideo.stopPlayback(); } catch (Throwable ignored) {}
            liveVideo.setVisibility(View.GONE);
        }
        if (wall != null && wall.getAlpha() < 1f) wall.animate().alpha(1f).setDuration(was ? 350 : 0).start();
        if (was) refreshDockCaption();
    }

    /**
     * OK on Live TV: the app chosen under Settings ÃƒÂ¢Ã¢â€šÂ¬Ã‚Âº Live TV ÃƒÂ¢Ã¢â€šÂ¬Ã‚Âº Live TV opens (1.7.0); otherwise full screen on the
     * channel already playing, or the TV guide. An app that won't open falls back to the guide.
     */
    private void openLiveGuide() {
        String app = Apps.liveTvApp(this);
        if (app != null) {
            stopLivePreview();
            if (Apps.launchPackage(this, app)) return;
        }
        Intent i = new Intent(this, GuideActivity.class);
        GuideActivity.LiveNow ln = liveNow;
        if (livePlaying && ln != null && ln.chKey != null && ln.chKey.indexOf(':') > 0 && !liveNowGone()) {
            String[] k = ln.chKey.split(":", 2);
            i.setData(Uri.parse("vesper://guide?cc=" + Uri.encode(k[0]) + "&ch=" + Uri.encode(k[1]) + "&play=1"));
        }
        stopLivePreview();
        startActivity(i);
    }

    /** "Also live" channels as small glass chips; logos on a clear background become white silhouettes. */
    private void fillHeroChips(List<String[]> chans) {
        if (heroChips == null) return;
        heroChips.removeAllViews();
        if (chans == null || chans.isEmpty()) { heroChips.setVisibility(View.GONE); return; }
        for (int k = 0; k < chans.size() && k < 3; k++) {
            final String[] ch = chans.get(k);
            final FrameLayout chip = new FrameLayout(this);
            chip.setBackground(V.shape(0x1CFFFFFF, 11, V.EDGE_LIGHT));
            chip.setPadding(V.dp(9), 0, V.dp(9), 0);
            chip.setContentDescription(ch[0]);
            TextView name = V.text(this, ch[0], 10.5f, 600, U.alpha(V.TEXT, 0.92f));
            name.setSingleLine(true);
            chip.addView(name, new FrameLayout.LayoutParams(U.WRAP, U.WRAP, Gravity.CENTER));
            heroChips.addView(chip, lp(U.WRAP, V.dp(22), k == 0 ? 0 : 6, 0, 0, 0));
            if (!TextUtils.isEmpty(ch[1])) {
                Img.load(this, ch[1], V.dp(96), bm -> {
                    if (bm == null || !clearLogo(bm) || chip.getParent() != heroChips) return;
                    ImageView iv = new ImageView(this);
                    iv.setAdjustViewBounds(true);
                    iv.setMaxWidth(V.dp(58));
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    iv.setImageBitmap(bm);
                    iv.setColorFilter(0xEBFFFFFF, PorterDuff.Mode.SRC_IN);
                    chip.removeAllViews();
                    chip.addView(iv, new FrameLayout.LayoutParams(U.WRAP, V.dp(12), Gravity.CENTER));
                });
            }
        }
        heroChips.setVisibility(View.VISIBLE);
    }

    private static boolean clearLogo(Bitmap b) {
        if (!b.hasAlpha() || b.getWidth() < 4 || b.getHeight() < 4 || GuideActivity.block(b)) return false;
        int w = b.getWidth() - 1, h = b.getHeight() - 1;
        int[] corners = {b.getPixel(0, 0), b.getPixel(w, 0), b.getPixel(0, h), b.getPixel(w, h)};
        for (int p : corners) if ((p >>> 24) > 24) return false;
        // A wordmark is mostly see-through; a badge (solid block with rounded corners) is not,
        // and would turn into a plain white tile once tinted, so it keeps its name instead.
        int clear = 0, n = 0;
        for (int y = 0; y < 12; y++)
            for (int x = 0; x < 24; x++, n++)
                if ((b.getPixel(x * w / 23, y * h / 11) >>> 24) <= 24) clear++;
        return clear >= n * 0.3f;
    }

    // ------------------------------------------------------------------ evening, sleep chip

    private void updateEvening(boolean animate) {
        float target = V.eveningNow(this);
        evening = target > 0.33f; // from half an hour after sunset
        if (wall == null) return;
        int fade = Ambient.toneFade(wall.tone(), target, false, !animate);
        if (fade < 0) return;
        if (toneAnim != null) toneAnim.cancel();
        if (fade == 0) { setTone(target); return; }
        toneAnim = ValueAnimator.ofFloat(wall.tone(), target);
        toneAnim.setDuration(fade);
        toneAnim.addUpdateListener(a -> { if (wall != null) setTone((Float) a.getAnimatedValue()); });
        toneAnim.start();
    }

    private void setTone(float tone) {
        wall.setTone(tone);
        if (detailsSheet != null) detailsSheet.tone(tone);
    }


    private void updateSleepChip() {
        if (sleepChip == null) return;
        long at = Sleep.at(this);
        boolean on = Sleep.active(this); // also just after its time, while the alarm is on its way (Android 12 and 13)
        if (on) sleepChipText.setText(Sleep.clock(this, at));
        boolean wasFocused = sleepChip.hasFocus();
        U.gone(sleepChip, !on);
        refreshProfileChip();
        if (!on && wasFocused) {
            View next = profileBtn != null && profileBtn.getVisibility() == View.VISIBLE ? profileBtn
                    : (searchBtn != null ? searchBtn : spotBtn);
            if (next != null) next.post(next::requestFocus);
        }
    }

    /**
     * 1.8.0 (a Reddit ask): hold OK on the gear for the few things you otherwise look for all over the TV. Only what
     * works on this TV is listed. Wi-Fi and Sound are the TV's own pages (an app can't switch them), and the TV's
     * settings, which this hold opened in 1.7.0, come last.
     */
    /** Boost RAM adapted from Lumiere TV (GPL-3.0-only). */
    private void boostBentoRam() {
        U.IO.execute(() -> {
            long freedKb = MemStats.freeUp(getApplicationContext());
            MemStats.trimCaches(getApplicationContext());

            U.MAIN.post(() -> {
                if (isFinishing() || isDestroyed()) return;

                String message = freedKb >= 1024
                        ? "RAM liberada: " + MemStats.mb(freedKb)
                        : "Limpieza de RAM completada";

                android.widget.Toast.makeText(
                        HomeActivity.this,
                        message,
                        android.widget.Toast.LENGTH_SHORT
                ).show();
            });
        });
    }
    private void openQuickMenu() {
        if (glassMenu == null) return;
        final List<String> opts = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        if (Sleep.possible(this)) {
            opts.add(Tr.s(R.string.hm_quick_off));
            acts.add(() -> Sleep.now(this, null));
            opts.add(Sleep.active(this) ? SettingsActivity.dot(Tr.s(R.string.hm_sleep_timer), Sleep.clock(this, Sleep.at(this)))
                    : Tr.s(R.string.hm_sleep_timer));
            acts.add(this::openSleepTimer);
        }
        if (Apps.mayOpen(this, Settings.ACTION_WIFI_SETTINGS)) {
            opts.add(Tr.s(R.string.hm_quick_wifi));
            acts.add(() -> openSetting(Settings.ACTION_WIFI_SETTINGS));
        }
        // Not on a Shield: its settings (Android 11) list a sound page that isn't in them, and stop when it's opened
        if (Apps.mayOpen(this, Settings.ACTION_SOUND_SETTINGS) && !U.isShield()) {
            opts.add(Tr.s(R.string.hm_quick_sound));
            acts.add(() -> openSetting(Settings.ACTION_SOUND_SETTINGS));
        }
        final String bluetooth = Apps.firstToOpen(this, Apps.BLUETOOTH); // 1.9.1, with the same guard as Wi-Fi's
        if (bluetooth != null) {
            opts.add(Tr.s(R.string.hm_quick_bluetooth));
            acts.add(() -> openSetting(bluetooth));
        }
        // 1.9.1: a dark layer over the whole screen until the morning, on every TV
        opts.add(SettingsActivity.dot(Tr.s(R.string.hm_quick_night_dim), NightDim.on(prefs) ? Tr.s(R.string.on) : Tr.s(R.string.off)));
        acts.add(() -> {
            NightDim.toggle(prefs);
            NightDim.apply(this, reducedMotion, true);
        });
        final boolean own = !HomeButtonService.hasRecents(this); // the TV's own screen, else Vesper's list (1.9.4)
        if (!own || !recentApps().isEmpty()) {
            opts.add(Tr.s(R.string.hm_quick_recents));
            acts.add(() -> { if (own) openRecent(null, false); else HomeButtonService.recents(); });
        }
        opts.add(SettingsIndex.shownTitle(SettingsIndex.SYSTEM, U.isShield() ? "shield" : U.isXgimi() ? "xgimi" : ""));
        acts.add(() -> openSetting(Settings.ACTION_SETTINGS));
        glassMenu.show(null, opts.toArray(new String[0]), which -> acts.get(which).run());
    }

    /** Sets a timer, or changes the one that's running. */
    private void openSleepTimer() {
        if (Sleep.active(this)) {
            openSleepMenu();
            return;
        }
        final int[] minutes = {30, 60, 90};
        String[] opts = new String[minutes.length + 1];
        for (int i = 0; i < minutes.length; i++) opts[i] = Tr.s(R.string.unit_minutes, minutes[i]);
        opts[minutes.length] = Tr.s(R.string.hm_sleep_at);
        glassMenu.show(Tr.s(R.string.hm_sleep_timer), opts, which -> {
            if (which == minutes.length) {
                pickSleepTime();
                return;
            }
            Sleep.start(this, minutes[which]);
            Sleep.check(this);
            updateSleepChip();
        });
    }

    /** GitHub #8: a time of the day, the coming twelve hours in half hours (the timer's own menu adds fifteen minutes). */
    private void pickSleepTime() {
        final long[] at = Sleep.halfHours(System.currentTimeMillis(), 24, java.util.TimeZone.getDefault());
        String[] opts = new String[at.length];
        for (int i = 0; i < opts.length; i++) opts[i] = Sleep.clock(this, at[i]);
        glassMenu.show(Tr.s(R.string.hm_sleep_timer), opts, which -> {
            Sleep.startAt(this, at[which]);
            Sleep.check(this);
            updateSleepChip();
        });
    }

    private void openSleepMenu() {
        if (glassMenu == null || !Sleep.active(this)) return;
        String label = Sleep.label(this);
        String heading = TextUtils.isEmpty(label) ? Tr.s(R.string.hm_sleep_timer) : Tr.s(R.string.hm_sleep_timer) + "  \u00b7  " + label;
        glassMenu.show(heading, new String[] {Tr.s(R.string.hm_sleep_15), Tr.s(R.string.hm_sleep_30), Tr.s(R.string.hm_sleep_cancel)}, which -> {
            if (which == 0 || which == 1) {
                Sleep.more(this, which == 0 ? 15 : 30);
            } else if (which == 2) {
                Sleep.stop(this);
            }
            updateSleepChip();
        });
    }

    private static Bitmap bakeLiveBackdrop(int w, int h) {
        int[] px = new int[w * h];
        java.util.Random rnd = new java.util.Random(77);
        // Aurora ribbons: three soft bands of crimson, magenta and violet light sweeping from the lower
        // left to the upper right on a slow wave, each with a long faint "curtain" above it. They fade
        // out towards the left so the title stays on calm, dark ground. Distances are in screen-width
        // units so the shapes keep their form; the wall's slow pan makes them drift a little.
        final float inv = 1f / w, ar = h * inv;
        final float[][] col = {{235, 45, 70}, {200, 50, 150}, {110, 60, 220}};
        final float[] amp = {0.62f, 0.42f, 0.36f};
        for (int y = 0; y < h; y++) {
            float v = y / (float) h, vy = v * ar;
            for (int x = 0; x < w; x++) {
                float u = x / (float) w;
                float r = 7f + 3f * v, g = 8f + 2f * v, b = 14f + 4f * v;
                float fade = liveSmooth(0.08f, 0.55f, u) * (0.55f + 0.45f * liveSmooth(0.2f, 0.9f, u));
                for (int k = 0; k < 3; k++) {
                    float cy = (0.62f - 0.50f * u + 0.07f * k) * ar
                            + 0.040f * (float) Math.sin(6.2f * u + 1.7f * k)
                            + 0.018f * (float) Math.sin(13.0f * u + 0.6f + k);
                    float th = 0.030f + 0.020f * (float) Math.sin(4.0f * u + k * 2.1f + 1f);
                    float d = (vy - cy) / th;
                    float band = (float) Math.exp(-d * d);
                    float curtain = d < 0 ? (float) Math.exp(d * 0.22f) * 0.42f : (float) Math.exp(-d * 1.4f) * 0.42f;
                    float e = (band * 0.65f + curtain * 0.35f) * amp[k] * fade;
                    r += col[k][0] * e;
                    g += col[k][1] * e;
                    b += col[k][2] * e;
                }
                float n = (rnd.nextFloat() - 0.5f) * 2.2f;             // grain keeps gradients free of banding
                px[y * w + x] = livePack(r + n, g + n, b + n);
            }
        }
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bm.setPixels(px, 0, w, 0, 0, w, h);
        return bm;
    }

    private static float liveSmooth(float e0, float e1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - e0) / (e1 - e0)));
        return t * t * (3f - 2f * t);
    }

    private static int livePack(float r, float g, float b) {
        int R = Math.max(0, Math.min(255, Math.round(r)));
        int G = Math.max(0, Math.min(255, Math.round(g)));
        int B = Math.max(0, Math.min(255, Math.round(b)));
        return 0xFF000000 | (R << 16) | (G << 8) | B;
    }

    private void openService(String key) {
        Streaming.Service s = Streaming.find(key);
        if (!Streaming.canBrowse(this, s)) {
            String player = U.playerPkg(this);
            if (!U.isNuvioPkg(player) || !Apps.launchPackage(this, player)) { // not a Nuvio app next to the player you picked (1.10.2)
                // what's missing is the key for this service's titles, not Nuvio: the viewer may use another player
                Say.show(this, (s == null ? "" : s.name + " \u00b7 ") + Tr.s(R.string.tmdb_needed), Toast.LENGTH_SHORT);
            }
            return;
        }
        startActivity(new Intent(this, ServiceActivity.class).putExtra("service", key));
    }

    // --- apps (pinned) + All apps (or Cinema Dock icons)

    private void fillApps() {
        if (cinemaDock) { fillDock(); return; }
        if (appsRow == null) return;
        appsRow.removeAllViews();
        for (final Apps.App a : pinned()) {
            LinearLayout p = V.pill(this, 42, 6, 16);
            ImageView ic = V.image(this, ImageView.ScaleType.CENTER_CROP);
            ic.setImageDrawable(a.icon);
            ic.setBackground(V.shape(V.GLASS_STRONG, 15, 0));
            V.circle(ic);
            p.addView(ic, new LinearLayout.LayoutParams(V.dp(30), V.dp(30)));
            p.addView(V.text(this, a.label, V.row(11.5f), 600, V.TEXT), lp(U.WRAP, U.WRAP, 10, 0, 0, 0));
            p.setContentDescription(a.label);
            p.setTag("app:" + a.pkg);
            p.setOnClickListener(v -> Apps.launch(this, a, v, reducedMotion));
            p.setOnLongClickListener(v -> { appMenu(a); return true; });
            leavesLive(p, null);
            addToRow(appsRow, p);
        }
        if (liveOnHome()) addLivePill();
        final LinearLayout all = V.pill(this, 42, 6, 18);
        FrameLayout dot = new FrameLayout(this);
        dot.setBackground(V.shape(0x24FFFFFF, 15, 0));
        // the dock's star among the dots (1.9.1), as large as the circle allows, standing still
        Icon g = new Icon(this, Icon.STAR_GRID);
        g.setAccentColor(classicStarColour(false));
        classicStar = g;
        classicAll = all;
        dot.addView(g, U.flp(V.dp(26), V.dp(26), Gravity.CENTER));
        all.addView(dot, new LinearLayout.LayoutParams(V.dp(30), V.dp(30)));
        all.addView(V.text(this, Tr.s(R.string.hm_all_apps), V.row(11.5f), 600, V.TEXT), lp(U.WRAP, U.WRAP, 10, 0, 0, 0));
        V.tint(all, V.TEXT);
        leavesLive(all, has -> g.setAccentColor(classicStarColour(has)));
        all.setTag("app:*all");
        all.setOnClickListener(v -> startFrom(v, new Intent(this, AllAppsActivity.class)));
        all.setOnLongClickListener(v -> allAppsHeld(v, false)); // 1.9.1: the app opened last (Classic shows no uploaded icon)
        addToRow(appsRow, all);
    }

    /** V.pill's own focus look, and {@code also}; next to TV Guide, so its title and picture make way for the film again (1.10.1). */
    private void leavesLive(LinearLayout pill, java.util.function.Consumer<Boolean> also) {
        pill.setOnFocusChangeListener((v, has) -> {
            V.stylePill(pill, has, 21, null);
            if (also != null) also.accept(has);
            if (has && liveHeroUp()) restoreSpotlightIfNeeded();
        });
    }

    /**
     * Classic's TV Guide (1.10.1, GitHub #30; until then a tile among the services): right before All apps, so that Down from
     * More info doesn't start a channel. Your own Live TV icon, or the dock's little TV with a red dot where its star is.
     */
    private void addLivePill() {
        final LinearLayout p = V.pill(this, 42, 6, 16);
        Drawable own = Apps.loadCustomIcon(this, Apps.ICON_LIVETV);
        View sign;
        if (own != null) {
            ImageView ic = V.image(this, ImageView.ScaleType.CENTER_CROP);
            ic.setImageDrawable(own);
            V.circle(ic);
            sign = ic;
        } else {
            FrameLayout disc = new FrameLayout(this);
            Icon set = new Icon(this, Icon.LIVE_DOT);
            set.setAccentColor(0xFFFF6B6B);
            disc.addView(set, U.flp(V.dp(18), V.dp(18), Gravity.CENTER));
            sign = disc;
        }
        sign.setBackground(V.shape(V.GLASS_STRONG, 15, 0));
        p.addView(sign, new LinearLayout.LayoutParams(V.dp(30), V.dp(30)));
        p.addView(V.text(this, Tr.s(R.string.hm_tv_guide), V.row(11.5f), 600, V.TEXT), lp(U.WRAP, U.WRAP, 10, 0, 0, 0));
        V.tint(p, V.TEXT);
        p.setContentDescription(Tr.s(R.string.hm_live_guide_desc));
        p.setOnFocusChangeListener((v, has) -> {
            V.stylePill(p, has, 21, null);
            if (has) {
                showLiveHero();
                showLiveBackdrop();
                liveFocusView = p;
                queueLivePreview();
            } else {
                stopLivePreview();
            }
        });
        p.setTag("app:*live");
        p.setOnClickListener(v -> openLiveGuide());
        p.setOnLongClickListener(v -> { liveTileMenu(); return true; });
        addToRow(appsRow, p);
    }

    private static final String DOCK_TAG = "dock:";
    private static final String RING_TAG = "dock-ring";
    /** A dock tile's sheen, which comes back to full for a moment when the tile is pressed (1.9.1). */
    private static final String CAP_TAG = "dock-cap";

    private void fillDock() {
        if (dockRow == null) return;
        // A redraw (an app reordered, installed or updated) must not throw focus out of the dock.
        View had = getCurrentFocus();
        boolean keepFocus = had != null && had.getParent() == dockRow;
        Object keepTag = keepFocus ? had.getTag() : null;
        int keepIndex = keepFocus ? dockRow.indexOfChild(had) : -1;
        dockRow.removeAllViews();
        int count = 0;
        boolean movingFound = false;
        final List<Apps.App> apps = pinned();
        dockShape = Dock.shape(prefs.getInt(U.P_DOCK_SHAPE, Dock.SQUARE)); // 1.9.2
        dockTall = Dock.tall(dockShape, Math.min(apps.size(), Apps.DOCK_MAX), liveOnHome(), U.W - 2 * V.px(EDGE));
        for (final Apps.App a : apps) {
            if (count >= Apps.DOCK_MAX) break;
            count++;
            FrameLayout item = dockIconWrap(dockPicture(a), Dock.broad(dockShape, dockTall), a.label, this::restoreSpotlightIfNeeded, null);
            item.setTag(DOCK_TAG + a.pkg);
            if (a.pkg.equals(movingPkg)) { markMoving(item); movingFound = true; }
            item.setOnClickListener(v -> Apps.launch(this, a, v, reducedMotion));
            item.setOnLongClickListener(v -> { appMenu(a); return true; });
            dockRow.addView(item, lp(item.getLayoutParams().width, item.getLayoutParams().height, count == 1 ? 0 : Dock.GAP, 0, 0, 0));
        }
        if (!movingFound) movingPkg = null;
        if (count > 0) {
            // A thin divider sets Live TV and All apps apart from your apps; the gaps on both sides match the
            // gaps between apps (10 dp from art to art).
            View div = new View(this);
            div.setBackground(V.shape(0x33FFFFFF, 0.5f, 0));
            div.setFocusable(false);
            dockRow.addView(div, lp(Dock.divider(), V.dp(22), 7, 0, 7, 0));
        }

        liveFocusView = null;
        if (liveAnim != null) liveAnim.cancel();
        liveSet = null;
        if (liveOnHome()) addLiveDockTile();

        // All Apps dock icon (custom icon if uploaded, else Vesper's star among eight dots on glass, 1.9.1)
        View allInner;
        if (starAnim != null) starAnim.cancel();
        allStar = null;
        Drawable customAll = Apps.loadCustomIcon(this, Apps.ICON_ALLAPPS);
        if (customAll != null) {
            ImageView aic = V.image(this, ImageView.ScaleType.CENTER_CROP);
            aic.setImageDrawable(customAll);
            aic.setBackground(dockGround(0x22FFFFFF));
            allInner = aic;
        } else {
            FrameLayout defAll = new FrameLayout(this);
            defAll.setBackground(dockGround(0x1DFFFFFF));
            Icon gridIcon = new Icon(this, Icon.STAR_GRID);
            gridIcon.setColor(V.TEXT);
            gridIcon.setAccentColor(liveSetColour()); // the artwork's colour, or the theme's with art colours off
            defAll.addView(gridIcon, U.flp(dockSign(), dockSign(), Gravity.CENTER));
            gridIcon.landAt(starLandsAt); // the welcome's star may be on its way here
            allStar = gridIcon;
            allInner = defAll;
        }
        FrameLayout allItem = dockIconWrap(allInner, Tr.s(R.string.hm_all_apps), () -> {
            restoreSpotlightIfNeeded();
            starLit(true);
        }, () -> starLit(false));
        allItem.setOnClickListener(v -> startFrom(v, new Intent(this, AllAppsActivity.class)));
        allItem.setOnLongClickListener(v -> allAppsHeld(v, true)); // 1.9.1: the app opened last, and Reset icon
        dockRow.addView(allItem);
        allItem.setTag(DOCK_TAG + "all");

        if (keepFocus && dockRow.getChildCount() > 0) {
            View t = keepTag == null ? null : dockRow.findViewWithTag(keepTag);
            if (t == null) t = dockTileAt(keepIndex);
            if (t != null) t.requestFocus();
        }
    }

    /** How the dock's tiles are now (1.9.2): the shape chosen, and their height in px. */
    private int dockShape = Dock.SQUARE, dockTall;

    /** An app's picture for the dock: its icon, or in a wide tile its own wide picture. Without one: its icon in the tile's shape, on its colour. */
    private View dockPicture(Apps.App a) {
        boolean wide = Dock.wide(dockShape);
        ImageView ic = V.image(this, ImageView.ScaleType.CENTER_CROP);
        ic.setImageDrawable(wide && a.banner != null ? a.banner : a.icon);
        if (!wide || a.banner != null) {
            ic.setBackground(dockGround(wide ? 0x88141822 : 0x22FFFFFF)); // under a picture that's see-through
            return ic;
        }
        int small = dockTall * 5 / 7;
        V.round(ic, Dock.iconCorner(dockShape, small));
        FrameLayout t = new FrameLayout(this);
        t.setBackground(a.tint());
        t.addView(ic, new FrameLayout.LayoutParams(small, small, Gravity.CENTER));
        return t;
    }

    /** Live TV dock icon (custom icon if uploaded, else a small TV with Vesper's star on glass, 1.9.1). */
    private void addLiveDockTile() {
        View liveInner;
        Drawable customLive = Apps.loadCustomIcon(this, Apps.ICON_LIVETV);
        if (customLive != null) {
            ImageView lic = V.image(this, ImageView.ScaleType.CENTER_CROP);
            lic.setImageDrawable(customLive);
            lic.setBackground(dockGround(0x22FFFFFF));
            liveInner = lic;
        } else {
            FrameLayout defLive = new FrameLayout(this);
            defLive.setBackground(dockGround(0x1DFFFFFF));
            Icon set = new Icon(this, Icon.LIVE_SET);
            set.setColor(V.TEXT);
            set.setAccentColor(liveSetColour());
            defLive.addView(set, U.flp(dockSign(), dockSign(), Gravity.CENTER));
            liveSet = set;
            liveInner = defLive;
        }
        final FrameLayout[] liveRef = new FrameLayout[1];
        final FrameLayout liveItem = dockIconWrap(liveInner, Tr.s(R.string.hm_live_guide), () -> {
            liveFocusView = liveRef[0];
            showLiveHero();
            showLiveBackdrop();
            queueLivePreview();
            liveLit(true);
        }, () -> {
            stopLivePreview();
            liveLit(false);
        });
        liveRef[0] = liveItem;
        liveFocusView = liveItem;
        liveItem.setOnClickListener(v -> openLiveGuide());
        liveItem.setOnLongClickListener(v -> { liveTileMenu(); return true; });
        liveItem.setTag(DOCK_TAG + "live");
        dockRow.addView(liveItem, lp(liveItem.getLayoutParams().width, liveItem.getLayoutParams().height, 0, 0, Dock.GAP, 0));
    }

    /** Whether Live TV has a tile on Home (Settings ÃƒÂ¢Ã¢â€šÂ¬Ã‚Âº Live TV, or long-press Live TV ÃƒÂ¢Ã¢â€šÂ¬Ã‚Âº Hide from Home). */
    private boolean liveOnHome() {
        return prefs == null || prefs.getBoolean(U.P_LIVE_HOME, true);
    }

    /** Long-press on Live TV: hide it from Home, or reset its custom icon. */
    private void liveTileMenu() {
        final boolean custom = Apps.hasCustomIcon(this, Apps.ICON_LIVETV);
        final String[] items = custom ? new String[] {Tr.s(R.string.hide_from_home), Tr.s(R.string.reset_icon)} : new String[] {Tr.s(R.string.hide_from_home)};
        glassMenu.show(Tr.s(R.string.hm_live_tv), items, which -> {
            if (which == 0) {
                stopLivePreview();
                prefs.edit().putBoolean(U.P_LIVE_HOME, false).apply(); // the change listener redraws the dock or row
                Say.show(this, Tr.s(R.string.hm_live_hidden), Toast.LENGTH_LONG);
            } else {
                Apps.clearCustomIcon(this, Apps.ICON_LIVETV);
                Say.show(this, Tr.s(R.string.icon_restored, Tr.s(R.string.hm_live_tv)), Toast.LENGTH_SHORT);
            }
        });
    }

    /**
     * Live TV now opens another app, or Vesper's guide again (1.7.0): the preview and "on now" of Vesper's channels
     * go (or come back when the tile next has focus), and the spotlight text follows at once if it's on Live TV.
     */
    private void liveOpensChanged() {
        stopLivePreview();
        liveNow = null;
        liveNowAt = 0;
        liveChips = null;
        if ("svc:live".equals(heroKey)) {
            heroKey = null;
            showLiveHero(); // also reads what's on now again when it's the guide
        }
    }

    /** Live TV was hidden or shown again: redraw where its tile lives, keeping focus in that row. */
    private void liveHomeChanged() {
        if (!liveOnHome()) {
            stopLivePreview();
            liveFocusView = null;
        }
        if (cinemaDock) {
            fillDock(); // keeps focus in the dock: a hidden Live TV hands it to the tile that takes its place
            return;
        }
        if (appsRow != null) refillKeepingFocus(appsRow, this::fillApps);
    }

    /** Where focus was on a shelf about to be refilled: the row, the card's tag and place, and the row's scroll. */
    private static final class HeldFocus {
        final LinearLayout row;
        final String tag;
        final int at, scrollX;

        HeldFocus(LinearLayout row, String tag, int at, int scrollX) {
            this.row = row;
            this.tag = tag;
            this.at = at;
            this.scrollX = scrollX;
        }
    }

    /**
     * Call right before refilling any of {@code rows}. If the focused card is in one of them, focus moves to
     * {@link #focusPark} until {@link #releaseFocus} gives it back; null when focus is elsewhere or can't be held
     * (the refill then goes on as before 1.6.1). Every hold must be released, in a finally.
     */
    private HeldFocus holdFocus(LinearLayout... rows) {
        View f = getCurrentFocus();
        if (f == null || focusPark == null || !focusPark.isAttachedToWindow()) return null;
        for (LinearLayout row : rows) {
            if (row == null || f.getParent() != row) continue;
            String tag = f.getTag() instanceof String ? (String) f.getTag() : null;
            int at = focusableCards(row, null).indexOf(f);
            int scrollX = row.getParent() instanceof AnchoredRow ? ((AnchoredRow) row.getParent()).rest() : 0;
            focusPark.setFocusable(true);
            if (focusPark.requestFocus()) return new HeldFocus(row, tag, at, scrollX);
            focusPark.setFocusable(false);
            return null;
        }
        return null;
    }

    /**
     * After the refill, in the same frame: the same card takes focus back (by its tag) wherever it is now, or the
     * card that took its place; a row that is now empty or hidden hands it to the top shelf, then to Home's
     * starting point. Search never gets it, and the ring (which waits {@link FocusRing#LOSE_MS} for the next card)
     * stays put. A fill that already put focus somewhere itself is left alone.
     */
    private void releaseFocus(HeldFocus h) {
        if (h == null || focusPark == null || !focusPark.isFocused()) return;
        if (allShelves && shelvesOpen) placeStack(h.row); // empty for a moment, it may have lost its place on screen (1.9.2)
        List<View> tries = new ArrayList<>();
        if (h.row.isShown()) {
            List<String> keys = new ArrayList<>();
            List<View> cards = focusableCards(h.row, keys);
            int i = preservedIndex(keys, h.tag, h.at);
            if (i >= 0) tries.add(cards.get(i));
        }
        View top = firstShelfItem();
        if (top != null) tries.add(top);
        View start = startingPoint();
        if (start != null) tries.add(start);
        for (View t : tries) {
            if (!takeFocus(t)) continue;
            if (t.getParent() == h.row && h.row.getParent() instanceof AnchoredRow) {
                // the row's scroll as it was, once the new cards are laid out (as Continue watching did already)
                ((AnchoredRow) h.row.getParent()).restoreFocusAfterRefresh(t, h.scrollX, t::isFocused);
            }
            return; // the park lost focus, and with it its focusability (its listener)
        }
        focusPark.setFocusable(false); // nothing could take it: Android picks, as before 1.6.1
    }

    /**
     * Focus to {@code t}. More info (with its dots) is shown only when it's the one that takes focus: shown while
     * just looking for a fallback, it stayed up over a service that kept focus (Codex's beta.3 review).
     */
    private boolean takeFocus(View t) {
        int was = spotRow != null ? spotRow.getVisibility() : View.VISIBLE;
        boolean reveal = t == spotBtn && spotReady() && was != View.VISIBLE && (!infoTop || spotlightExpanded);
        if (reveal) spotRow.setVisibility(View.VISIBLE);
        if (t.requestFocus()) return true;
        if (reveal) spotRow.setVisibility(was);
        return false;
    }

    /**
     * Refills {@code row}; if a card in it had focus, focus stays with the same one (by its tag) wherever it
     * is now, or goes to the card that took its place.
     */
    private void refillKeepingFocus(LinearLayout row, Runnable fill) {
        View f = getCurrentFocus();
        boolean had = row != null && f != null && f.getParent() == row;
        String tag = had && f.getTag() instanceof String ? (String) f.getTag() : null;
        int at = had ? focusableCards(row, null).indexOf(f) : -1;
        fill.run();
        if (!had) return;
        List<String> keys = new ArrayList<>();
        List<View> cards = focusableCards(row, keys);
        int i = preservedIndex(keys, tag, at);
        View t = i >= 0 ? cards.get(i) : cinemaDock ? firstShelfItem() : appsRow.getChildAt(0); // none left: the shelf that took its place, in Classic the apps
        if (t != null) focusSoon(t);
        if (i >= 0 || cinemaDock) return;
        if (trend.isEmpty()) greetWithoutPicture(); // and what's gone leaves the title (1.10.1: its row goes too)
        else restoreSpotlightIfNeeded();
    }

    /** A row's focusable cards in order, and their tags ("" for none) into {@code tags} when given. */
    private static List<View> focusableCards(LinearLayout row, List<String> tags) {
        List<View> out = new ArrayList<>();
        for (int i = 0; i < row.getChildCount(); i++) {
            View c = row.getChildAt(i);
            if (!c.isFocusable() || c.getVisibility() != View.VISIBLE) continue;
            out.add(c);
            if (tags != null) tags.add(c.getTag() instanceof String ? (String) c.getTag() : "");
        }
        return out;
    }

    /**
     * After an app leaves the dock, focus whatever now fills its place (the next app, or Live TV after the
     * last one). The menu that removed it has already closed, and Android would otherwise hand focus to the
     * first button on screen, up in the top bar.
     */
    private void focusDockSlot(final int slot) {
        if (!cinemaDock || dockRow == null || slot < 0) return;
        dockRow.post(() -> {
            View t = dockTileAt(slot);
            if (t == null) return;
            t.requestFocus();
            refreshDockCaption();
        });
    }

    /** The All apps tile's star (dock, Classic), null with an uploaded icon; its movement when the highlight comes. */
    private Icon allStar, classicStar;
    /** Classic's All apps pill, which {@link #classicStar} is in. */
    private View classicAll;

    /** Classic's star: the artwork's colour; dark like the dots while its pill is selected, which makes the pill white. */
    private int classicStarColour(boolean selected) {
        return selected ? V.INK : liveSetColour();
    }

    /** The dock's Live TV tile, the little TV; null with an uploaded icon or without the tile. */
    private Icon liveSet;
    private android.animation.ValueAnimator starAnim, liveAnim;

    /**
     * The highlight came to the All apps tile (or left it): the eight dots move out and the star makes half a turn
     * while it grows, and stays so; back when the highlight leaves (1.9.1). Reduced motion: no movement, the end at once.
     */
    private void starLit(boolean on) { starAnim = tileLit(allStar, starAnim, on); }

    /** The same for Live TV: the little TV switches on (its screen opens in the artwork's colour), and off again. */
    private void liveLit(boolean on) { liveAnim = tileLit(liveSet, liveAnim, on); }

    /** {@code was}: this tile's movement still going on, if any. The new one, or null when there's none. */
    private android.animation.ValueAnimator tileLit(final Icon tile, android.animation.ValueAnimator was, boolean on) {
        if (was != null) was.cancel();
        if (tile == null) return null;
        if (on) tile.rise(); else tile.fall();
        if (reducedMotion) { tile.setLit(on ? 1f : 0f); return null; }
        android.animation.ValueAnimator move = android.animation.ValueAnimator.ofFloat(tile.lit(), on ? 1f : 0f);
        move.setDuration(on ? Light.STAR_MS : V.FOCUS_MS);
        move.setInterpolator(on ? new android.view.animation.LinearInterpolator() : new DecelerateInterpolator());
        move.addUpdateListener(a -> tile.setLit((Float) a.getAnimatedValue()));
        move.start();
        return move;
    }

    /** Opens one of Vesper's own screens out of the tile that was pressed (1.9.1), or plainly. */
    private void startFrom(View tile, Intent i) {
        android.os.Bundle grow = Apps.grow(tile, reducedMotion);
        if (grow != null) {
            try {
                startActivity(i, grow);
                return;
            } catch (Throwable t) {
                // the growing, not the screen: plainly below
            }
        }
        startActivity(i);
    }

    /** The app being moved: an accent ring, so it reads as "picked up". */
    private void markMoving(FrameLayout item) {
        View ring = item.findViewWithTag(RING_TAG);
        if (ring == null) return;
        GradientDrawable rg = V.shape(0, Dock.corner(dockShape, dockTall) + Dock.RING, 0);
        rg.setStroke(V.dp(2), V.accent());
        ring.setBackground(rg);
        ring.setAlpha(1f);
    }

    /** What's under a tile's picture or drawing, with the tile's own corners. */
    private GradientDrawable dockGround(int fill) { return V.shape(fill, Dock.corner(dockShape, dockTall), 0); }

    /** The drawing on Live TV's and All apps' own tiles, in px: 30 dp in a tile of 38. */
    private int dockSign() { return dockTall * 30 / Dock.TALL; }

    /** Live TV and All apps: as wide as they are high, in every shape. */
    private FrameLayout dockIconWrap(final View inner, final String label, final Runnable extraOnFocus, final Runnable onBlur) {
        return dockIconWrap(inner, dockTall, label, extraOnFocus, onBlur);
    }

    /** Concentric outer-ring translucent Liquid Glass icon for the Cinema Dock (38 dp art inside a 3 dp focus frame; its shape since 1.9.2). */
    private FrameLayout dockIconWrap(final View inner, final int broad, final String label, final Runnable extraOnFocus, final Runnable onBlur) {
        final int sz = dockTall, pad = V.dp(Dock.RING);
        final float corner = Dock.corner(dockShape, dockTall);
        final FrameLayout wrap = new FrameLayout(this);
        wrap.setId(View.generateViewId());
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        wrap.setContentDescription(label);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(broad + pad * 2, sz + pad * 2));

        V.round(inner, corner);
        inner.setAlpha(0.82f);
        wrap.addView(inner, new FrameLayout.LayoutParams(broad, sz, Gravity.CENTER));

        // A thin light edge on each tile, no shine over the picture (1.9.2)
        final View glassCap = new View(this);
        glassCap.setBackground(Finish.tile(glassCap, corner, 0.75f, V.EDGE_LIGHT));
        glassCap.setTag(CAP_TAG);
        wrap.addView(glassCap, new FrameLayout.LayoutParams(broad, sz, Gravity.CENTER));

        final View ring = new View(this);
        ring.setTag(RING_TAG);
        ring.setBackground(new EdgeRing(V.dpf(corner + Dock.RING), pad));
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setOnFocusChangeListener((v, has) -> {
            // from its middle, as much room above as below (1.10.1; it was lifted 2 dp as well)
            wrap.animate().scaleX(cardZoom(wrap, has)).scaleY(cardZoom(wrap, has))
                    .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
            inner.animate().alpha(has ? 1f : 0.82f).setDuration(focusMs()).start();
            glassCap.animate().alpha(has ? 0.40f : 1f).setDuration(focusMs()).start();
            if (!glideFocus(wrap, has)) ring.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
            lightFocus(wrap, has, V.dpf(corner + Dock.RING));
            if (has) {
                updateDockCaption(label);
                if (extraOnFocus != null) extraOnFocus.run();
            } else {
                if (onBlur != null) onBlur.run();
                // Focus left this tile: if it went somewhere other than the dock, drop the app name from the caption.
                wrap.post(this::refreshDockCaption);
            }
        });
        return wrap;
    }

    /** A card in one of the shelf rows (Continue watching, Watchlist / For you, services, apps). */
    private boolean isShelfCard(View f) {
        if (f == null) return false;
        Object p = f.getParent();
        return p != null && (p == cwRow || isListRow(p) || p == svcRow || p == appsRow || coRows.contains(p));
    }

    /** The first (start=true) or last focusable card of a row. */
    private static View rowEnd(ViewGroup row, boolean start) {
        int n = row.getChildCount();
        for (int k = 0; k < n; k++) {
            View c = row.getChildAt(start ? k : n - 1 - k);
            if (c.isFocusable() && c.getVisibility() == View.VISIBLE) return c;
        }
        return null;
    }

    /** A short sideways bump on the focused card when its row has nothing further that way. */
    private void nudge(final View v, boolean right) {
        if (reducedMotion) return;
        v.animate().translationX(V.dpf(right ? 3 : -3)).setDuration(70).setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> v.animate().translationX(0f).setDuration(140)
                        .setInterpolator(new DecelerateInterpolator()).start())
                .start();
    }

    /** The dock tile at {@code index}, or the next one after it (the divider before Live TV is not a tile). */
    private View dockTileAt(int index) {
        if (dockRow == null || dockRow.getChildCount() == 0) return null;
        int n = dockRow.getChildCount();
        for (int k = Math.max(0, Math.min(index, n - 1)); k < n; k++) {
            if (dockRow.getChildAt(k).isFocusable()) return dockRow.getChildAt(k);
        }
        return dockEnd(false);
    }

    /** The first (start=true) or last focusable tile in the Cinema dock. */
    private View dockEnd(boolean start) {
        return dockRow == null ? null : rowEnd(dockRow, start);
    }

    /** Pinned apps: your custom Cinema Dock order first, then other pins, then most-used apps. */
    private List<Apps.App> pinned() {
        return Apps.dock(this, apps);
    }

    /**
     * A held OK on All apps (1.9.1): "Last opened" and the app's name first, then the apps you hid, then Reset icon
     * where an icon was uploaded ({@code icon}: the dock's tile, which shows it). With none of them, no menu, as before.
     * The name of a hidden app comes from that app itself, one by one: never on the main thread (1.10.2, Codex).
     */
    private boolean allAppsHeld(final View tile, final boolean icon) {
        if (Apps.hiddenPkgs(prefs.getAll()).isEmpty()) return allAppsMenu(tile, icon, new ArrayList<>());
        final boolean lit = tile.hasFocus(); // with an air mouse you can hold a tile that isn't lit
        final Context app = getApplicationContext();
        U.HERE.execute(() -> {
            final List<Apps.App> hidden = Apps.hidden(app);
            U.MAIN.post(() -> {
                if (!resumed || lit && !tile.hasFocus() || glassMenu.isOpen()) return; // you went on meanwhile
                if (!allAppsMenu(tile, icon, hidden)) tile.performClick(); // what you hid is gone from the TV: as with none
            });
        });
        return true;
    }

    private boolean allAppsMenu(final View tile, boolean icon, final List<Apps.App> hidden) {
        final Apps.App last = lastOpenedApp();
        if (last == null && hidden.isEmpty()) return icon && tileIconMenu(Apps.ICON_ALLAPPS, Tr.s(R.string.hm_all_apps));
        List<String> rows = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        if (last != null) {
            rows.add(SettingsActivity.dot(Tr.s(R.string.hm_last_opened), last.label));
            acts.add(() -> Apps.launch(this, last, tile, reducedMotion));
        }
        if (!hidden.isEmpty()) {
            rows.add(SettingsActivity.dot(Tr.s(R.string.hm_hidden_apps), String.valueOf(hidden.size())));
            acts.add(() -> openHidden(hidden, tile));
        }
        if (icon && Apps.hasCustomIcon(this, Apps.ICON_ALLAPPS)) {
            rows.add(Tr.s(R.string.reset_icon));
            acts.add(() -> {
                Apps.clearCustomIcon(this, Apps.ICON_ALLAPPS);
                Say.show(this, Tr.s(R.string.icon_restored, Tr.s(R.string.hm_all_apps)), Toast.LENGTH_SHORT);
            });
        }
        glassMenu.show(Tr.s(R.string.hm_all_apps), rows.toArray(new String[0]), which -> acts.get(which).run());
        return true;
    }

    /** The apps you hid, by name: OK opens one, and it stays hidden. */
    private void openHidden(final List<Apps.App> hidden, final View tile) {
        String[] names = new String[hidden.size()];
        for (int i = 0; i < names.length; i++) names[i] = hidden.get(i).label;
        glassMenu.show(Tr.s(R.string.hm_hidden_apps), names, which -> Apps.launch(this, hidden.get(which), tile, reducedMotion));
    }

    /** When two quick presses of Home asked for the recent apps (elapsedRealtime), 0: they didn't; and the app they were in. */
    private long recentAskAt;
    private String recentFrom;
    /** How long they wait for Home, and how often they look. */
    private static final long RECENT_ASK_MS = 30_000, RECENT_LOOK_MS = 250;
    private final Runnable recentWait = this::recentAsked;

    /**
     * Opens the list they asked for once Home is free: its apps are known, and the welcome, who's watching or What's new
     * has gone. After half a minute it's forgotten: nothing comes up that you no longer expect.
     */
    private void recentAsked() {
        if (recentAskAt == 0 || isFinishing() || isDestroyed()) return;
        if (SystemClock.elapsedRealtime() - recentAskAt > RECENT_ASK_MS) {
            recentAskAt = 0;
            return;
        }
        if (apps.isEmpty() || !resumed || wakeAt != 0 || ambient || settingsOver || sheetOpen()) {
            U.MAIN.postDelayed(recentWait, RECENT_LOOK_MS);
            return;
        }
        recentAskAt = 0;
        openRecent(recentFrom, true);
    }

    /** The apps you used last, the latest first: OK opens one as you left it. No pictures of them, and it closes none (1.9.4). */
    private void openRecent(String from, boolean middle) {
        final List<Apps.App> recent = recentApps();
        if (glassMenu == null || recent.isEmpty()) return;
        String[] names = new String[recent.size()];
        Drawable[] icons = new Drawable[names.length];
        List<String> pkgs = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            Apps.App a = recent.get(i);
            pkgs.add(a.pkg);
            names[i] = a.label;
            Drawable.ConstantState own = a.icon == null ? null : a.icon.getConstantState(); // a copy: the dock draws the other
            icons[i] = own == null ? Glyphs.appIcon(this, a.pkg, V.dp(20)) : own.newDrawable(getResources());
            if (icons[i] != null) icons[i].setBounds(0, 0, V.dp(20), V.dp(20));
        }
        glassMenu.showIcons(Tr.s(R.string.hm_quick_recents), names, icons, Holds.recentStart(pkgs, from), middle,
                which -> Apps.launch(this, recent.get(which), null, reducedMotion));
    }

    private List<Apps.App> recentApps() {
        Map<String, Apps.App> known = new HashMap<>();
        Map<String, Long> last = new HashMap<>();
        for (Apps.App a : apps) {
            if (Apps.unusedPart(prefs, a)) continue;
            known.put(a.pkg, a);
            last.put(a.pkg, prefs.getLong("last_" + a.pkg, 0));
        }
        List<Apps.App> out = new ArrayList<>();
        for (String pkg : Holds.recent(new ArrayList<>(known.keySet()), last, null)) if (out.size() < Holds.RECENT) out.add(known.get(pkg));
        return out;
    }

    /** The app opened last that isn't on the dock, is installed and isn't hidden; null for none. */
    private Apps.App lastOpenedApp() {
        List<String> pkgs = new ArrayList<>();
        Map<String, Long> last = new HashMap<>();
        Set<String> hidden = new HashSet<>();
        for (Apps.App a : apps) {
            if (Apps.unusedPart(prefs, a)) continue;
            pkgs.add(a.pkg);
            long at = prefs.getLong("last_" + a.pkg, 0);
            if (at > 0) last.put(a.pkg, at);
            if (prefs.getBoolean("hide_" + a.pkg, false)) hidden.add(a.pkg);
        }
        String pkg = Holds.lastOpened(pkgs, last, new HashSet<>(Apps.dockPkgs(this, apps)), hidden);
        if (pkg != null) for (Apps.App a : apps) if (a.pkg.equals(pkg)) return a;
        return null;
    }

    private boolean tileIconMenu(final String tileId, final String label) {
        if (!Apps.hasCustomIcon(this, tileId)) return false;
        glassMenu.show(label, new String[] {Tr.s(R.string.reset_icon)}, which -> {
            Apps.clearCustomIcon(this, tileId);
            Say.show(this, Tr.s(R.string.icon_restored, label), Toast.LENGTH_SHORT);
        });
        return true;
    }

    /** Long-press menu of an app on Home. In the Cinema Dock it also offers to move the app left or right. */
    private void appMenu(final Apps.App a) {
        final List<String> dock = Apps.dockPkgs(this, apps);
        final boolean inDock = dock.contains(a.pkg);
        final boolean canMove = cinemaDock && inDock && dock.size() > 1;
        final List<String> items = new ArrayList<>();
        final List<Integer> ids = new ArrayList<>(); // what each item does, by its text: the label is in the TV's language
        if (canMove) ids.add(R.string.hm_app_move);
        ids.add(inDock ? (cinemaDock ? R.string.hm_app_dock_remove : R.string.hm_app_unpin)
                : (cinemaDock ? R.string.hm_app_dock_add : R.string.hm_app_pin));
        if (Apps.hasCustomIcon(this, a.pkg)) ids.add(R.string.reset_icon);
        ids.add(R.string.hm_app_hide);
        ids.add(R.string.hm_app_info);
        for (int id : ids) items.add(Tr.t(id));
        glassMenu.show(a.label, items.toArray(new String[0]), which -> {
            final int pick = ids.get(which);
            if (pick == R.string.hm_app_move) {
                startDockMove(a.pkg);
            } else if (pick == R.string.hm_app_dock_remove || pick == R.string.hm_app_unpin) {
                int at = dock.indexOf(a.pkg);
                dock.remove(a.pkg);
                Apps.saveDock(this, dock);
                focusDockSlot(at);
            } else if (pick == R.string.hm_app_dock_add || pick == R.string.hm_app_pin) {
                if (dock.size() >= Apps.DOCK_MAX) {
                    Say.show(this, Tr.s(R.string.hm_dock_full), Toast.LENGTH_SHORT);
                    return;
                }
                dock.add(a.pkg);
                Apps.saveDock(this, dock);
            } else if (pick == R.string.reset_icon) {
                Apps.clearCustomIcon(this, a.pkg);
                Say.show(this, Tr.s(R.string.icon_restored, a.label), Toast.LENGTH_SHORT);
            } else if (pick == R.string.hm_app_hide) {
                // Hidden apps leave the dock too, and nothing takes their place.
                int at = dock.indexOf(a.pkg);
                if (dock.remove(a.pkg)) Apps.saveDock(this, dock);
                prefs.edit().putBoolean("hide_" + a.pkg, true).apply();
                if (at >= 0) focusDockSlot(at);
            } else {
                Apps.start(this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg)));
            }
        });
    }

    // --- moving a dock app with Left/Right (long-press an app ÃƒÂ¢Ã¢â‚¬Â Ã¢â‚¬â„¢ "Move left or right")

    /** Package of the dock app being moved, or null. */
    private String movingPkg;

    private void startDockMove(String pkg) {
        movingPkg = pkg;
        fillDock();
        View t = dockRow == null ? null : dockRow.findViewWithTag(DOCK_TAG + pkg);
        if (t != null) t.post(t::requestFocus);
        refreshDockCaption();
    }

    private void stopDockMove() {
        if (movingPkg == null) return;
        movingPkg = null;
        fillDock();
        refreshDockCaption();
    }

    /** Handles a key while an app is being moved. Returns true when the key was used. */
    private boolean dockMoveKey(int code, View f) {
        if (movingPkg == null) return false;
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN
                || code == KeyEvent.KEYCODE_VOLUME_MUTE) return false;
        if (f == null || f.getParent() != dockRow || !(DOCK_TAG + movingPkg).equals(f.getTag())) {
            movingPkg = null; // focus went elsewhere (a menu, an app): moving ends
            return false;
        }
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
            List<String> dock = Apps.dockPkgs(this, apps);
            int i = dock.indexOf(movingPkg), j = code == KeyEvent.KEYCODE_DPAD_LEFT ? i - 1 : i + 1;
            if (i >= 0 && j >= 0 && j < dock.size()) {
                dock.set(i, dock.get(j));
                dock.set(j, movingPkg);
                Apps.saveDock(this, dock); // the change listener redraws the dock; fillDock keeps focus on this app
            }
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) return true;
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
                || code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            stopDockMove();
            swallowUp = true; // the key's release must not also open the app or leave Home
            return true;
        }
        return true;
    }

    // ================================================================== data

    private void loadApps() { loadApps(false); }

    /**
     * {@code onlyIfChanged}: from Android's app changes. Home is redrawn only when something it shows changed (an
     * app added, removed, updated, renamed or hidden); a redraw a forced load still owes is never skipped.
     */
    private void loadApps(boolean onlyIfChanged) {
        // Loads can overlap (an icon pack picked, then None): only the newest one's apps go on screen, so a slower
        // older load can't bring back icons that were just switched off.
        final int gen = ++appsGen;
        if (!onlyIfChanged) appsForce = true; // a newer quiet load replaces this one: it must still redraw
        appsSeen = Apps.changeCount(this); // before reading: a change while it reads is seen again
        U.HERE.execute(() -> {
            final List<Apps.App> list = Apps.load(getApplicationContext());
            final String sig = Apps.signature(list);
            U.MAIN.post(() -> {
                if (gen != appsGen) return;
                followPlayer(); // before the check below: a Nuvio app you've hidden changes the pick, not what Home shows
                if (!appsRedraw(appsForce, sig, appsSig)) return;
                appsForce = false;
                appsSig = sig;
                apps = list;
                fillRows();
                if (searchSheet != null) searchSheet.appsChanged(); // a search on screen follows the new list (F3)
            });
        });
    }

    private java.util.Set<String> appPkgs() {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (Apps.App a : apps) out.add(a.pkg);
        return out;
    }

    /** An app Home's list would have: installed, and hidden neither by you nor by Vesper. */
    private boolean installed(String pkg) {
        return !Apps.HIDDEN.contains(pkg) && !prefs.getBoolean("hide_" + pkg, false) && U.isInstalled(getPackageManager(), pkg);
    }

    /**
     * After an app change, or back on Home: the services heading names Auto's pick as it is now, and Continue watching is read again
     * when it was read from another Nuvio app, or for another player (Codex's beta.6 review, F1). Also when Home's list stays the same: a
     * Nuvio app you've hidden from Home, installed or removed, still changes the pick (Codex's final review).
     */
    private void followPlayer() {
        showPlayerName();
        if (started && cwFrom != null && !cwFrom.equals(goesBy(this))) {
            nuvioSig = null;
            loadNuvio();
        }
    }

    /** A finished Continue watching read: shown, dropped, or read again from the Nuvio app Auto picks now. */
    static final int CW_SHOW = 0, CW_DROP = 1, CW_READ_AGAIN = 2;

    /**
     * What a finished Continue watching read does. Reads can finish out of order, so a slow read from an app that
     * was just removed could land after the new app's and put its row back (Codex's final review, F1). A read is
     * shown only when it's from the app the newest read is from, and Auto still picks that app; when Auto picks
     * another one since, and no newer read is on its way, it's read again from that one.
     */
    static int cwResult(String readFrom, String newestFrom, String pickedNow) {
        if (!java.util.Objects.equals(readFrom, newestFrom)) return CW_DROP; // a newer read, from another app, is on its way
        return java.util.Objects.equals(readFrom, pickedNow) ? CW_SHOW : CW_READ_AGAIN;
    }

    /** Whether a load of the apps redraws Home: when forced, the first time, or when what it shows changed. */
    static boolean appsRedraw(boolean force, String sig, String shownSig) {
        return force || shownSig == null || !shownSig.equals(sig);
    }

    /** Continue watching as Home shows it, for the active profile: read, looked up, tidied, and without hidden titles. */
    static Nuvio.Result readContinue(Context app, String from, boolean fill, Streaming.Look look) {
        int asOf = Profiles.revision(app), turn = NuvioConnect.turn(); // a switch while this reads: it's the last one's (1.10)
        Nuvio.Result r = Nuvio.load(app, from, fill);
        r.turn = turn;
        Streaming.classify(app, r.continueWatching, look);
        Streaming.classify(app, LastLists.read(app, r, asOf), look); // before anything is taken out, or a hidden title looks finished (1.10)
        NuvioConnect.into(app, r); // after both: they go by the TV's own list, and new titles on it still belong to whoever is on (1.10)
        Profiles.filterCwForActive(app, r.continueWatching); // before doubles go: someone else's newer one must not take yours with it
        tidyContinue(r.continueWatching);
        filterHiddenCw(r.continueWatching, parseHiddenCw(U.prefs(app).getString(U.P_CW_HIDDEN, "")));
        return r;
    }

    /** Reads of Continue watching: how many were asked for, and the newest that came in. */
    private int cwAsked, cwIn;

    /** Whether read {@code no} comes in after a later one ({@code in}): what it says is older. Not when it says what's up anyway. */
    static boolean tooLate(int no, int in, boolean same) { return no < in && !same; }

    private void loadNuvio() {
        loadGames(); // 1.9.3: from the same place, on their own
        readAgain(null);
    }

    /** What Continue watching was filled with last; null: it wasn't yet. */
    private String cwUp;
    /** When TMDB was last asked about it, and how long that counts while the row stays the same. */
    private long lookedUpAt;
    static final long LOOK_AGAIN_MS = 10 * 60_000L;

    /** {@code up}: what's in it already, when only TMDB is to be asked again ({@link #backOnline}); null: all of it. */
    private void readAgain(final String up) {
        final int no = ++cwAsked;
        nuvioAt = System.currentTimeMillis();
        // The Nuvio app this read is from, noted once: the read below uses the same one (Codex's final review)
        final String from = U.nuvioPkg(this), by = goesBy(this);
        cwFrom = by;
        // Continue watching is filtered for the profile on screen now; a switch or restore before this comes back
        // starts its own load (handleProfileChange), so this one's result is then dropped.
        final String forProfile = shownProfileId;
        final int forRestore = shownRestoreGen, forRev = shownProfileRev;
        final boolean quiet = nuvioQuiet;
        nuvioQuiet = false;
        final boolean fill = prefs.getBoolean(U.P_HERO_FILL, true);
        if (up != null) lookedUpAt = nuvioAt;
        (up == null ? U.HERE : U.IO).execute(() -> readNuvio(no, from, by, forProfile, forRestore, forRev, quiet, fill, new Streaming.Look(up != null), up));
    }

    /**
     * Continue watching, off the main thread. First with what this TV has saved, so the row is there at once; when something
     * in it is old or new, TMDB is asked ({@code look}) and the row follows if that says something else than {@code shown}.
     */
    private void readNuvio(final int no, final String from, final String by, final String forProfile, final int forRestore, final int forRev, final boolean quiet,
                           final boolean fill, final Streaming.Look look, final String shown) {
            final Nuvio.Result r = readContinue(getApplicationContext(), from, fill, look);
            if (r.again) {
                U.MAIN.removeCallbacks(stremioAgain);
                U.MAIN.postDelayed(stremioAgain, StremioRow.WAIT);
            }
            final StringBuilder sb = new StringBuilder();
            for (Nuvio.Item it : r.continueWatching) sb.append(it.key()).append('@').append(it.positionMs).append(';');
            final String sig = sb.append(r.picks.size()).append(r.looked).toString(); // access given: Recently opened may come
            // Apps rewrite their rows on a timer even when nothing changed; don't rebuild (and move focus) for that.
            final boolean same = sig.equals(nuvioSig);
            final int seen = NuvioConnect.seen(getApplicationContext(), forProfile).hashCode();
            if (quiet && same && shown == null && by.equals(goesBy(getApplicationContext()))) { // and Auto still picks that one
                U.MAIN.post(() -> {
                    cwIn = Math.max(cwIn, no);
                    seenIs(forProfile, seen);
                });
                return;
            }
            final Nuvio.Item pick = Streaming.becauseYouWatched(getApplicationContext(), r.continueWatching, look);
            for (Nuvio.Item it : r.continueWatching) sb.append(it.matchType).append(it.matchId).append(it.wide).append(it.kids).append(it.guessed).append(it.logo).append(';');
            final String row = sb.toString();
            if ((row + (pick == null ? "" : pick.key())).equals(shown)) return; // TMDB says the same: the row stays as it is
            U.MAIN.post(() -> {
                if (isDestroyed() || !TextUtils.equals(forProfile, shownProfileId) || forRestore != shownRestoreGen) return;
                if (forRev != Profiles.revision(this)) return; // someone renamed, say: LastLists.read left it alone, and handleProfileChange reads again (1.10)
                if (r.turn != NuvioConnect.turn()) { // disconnected, someone else in Nuvio, or a PIN since: these titles aren't theirs any more (1.10)
                    loadNuvio();
                    return;
                }
                if (tooLate(no, cwIn, sig.equals(nuvioSig))) return; // it would hide a title again that's just back
                if (quiet && (!inSight() || menuUp())) { // a film started, say, or a menu opened, while this was being read (1.10)
                    accountNews = true;
                    if (shown != null) nuvioSig = null; // and the next read doesn't stop at "nothing new"
                    return;
                }
                cwIn = Math.max(cwIn, no);
                int next = cwResult(by, cwFrom, goesBy(this));
                seenIs(forProfile, seen);
                if (next == CW_SHOW) {
                    final Nuvio.Item up = pick == null && look.more && forProfile.equals(becauseFor) ? becausePick : pick;
                    applyNuvioResult(r, up, sig);
                    becauseFor = forProfile;
                    final String now = cwUp = row + (up == null ? "" : up.key());
                    lookedUpAt = System.currentTimeMillis();
                    if (look.more) U.IO.execute(() -> readNuvio(no, from, by, forProfile, forRestore, forRev, quiet, fill, new Streaming.Look(true), now));
                }
                else if (next == CW_READ_AGAIN) followPlayer(); // Auto picks another app now: read from that one
            });
    }

    /** What whoever is on has seen ({@link NuvioConnect#seen}), and who that is: a film they finished since isn't suggested any more (1.10.1). */
    private int seenNow;
    private String seenBy;

    private void seenIs(String who, int seen) {
        if (isDestroyed() || !TextUtils.equals(who, shownProfileId)) return;
        boolean more = TextUtils.equals(who, seenBy) && seen != seenNow; // the first time For you is being made anyway
        seenBy = who;
        seenNow = seen;
        if (more) loadForYou();
    }

    /** Something changed about the Nuvio account in Settings, with Home behind it or not: Continue watching follows. */
    static void accountChanged() {
        HomeActivity h = startedCopy == null ? null : startedCopy.get();
        if (h == null || h.isDestroyed()) return;
        h.ideasAgain();
        h.watchlistChanged();
        h.nuvioQuiet = false;
        if (h.started) h.loadNuvio();
        else h.nuvioAt = 1; // as soon as it comes up, however short it was away
    }

    /** What's on the Watchlist is different in Nuvio ({@link OneList}, 1.10). */
    static void savedChanged() {
        HomeActivity h = startedCopy == null ? null : startedCopy.get();
        if (h != null && !h.isDestroyed()) h.watchlistChanged();
    }

    private void watchlistChanged() {
        savedNews = !started || menuUp(); // behind a film no pictures, and the card a menu was opened from stays where it is
        if (savedNews) return;
        fillWatchlist();
        if (wlRow != null) V.unclip(wlRow);
        loadForYou();
        ownListChanged();
    }

    /**
     * Whether there's anything new in the Nuvio account of whoever is on (1.10): when Home comes up or you switch, at most
     * once a minute. {@code back} from Nuvio at once, and it may still be saving: then {@code more}, one more time in a moment.
     */
    private void askAccount(boolean back, boolean more) {
        U.MAIN.removeCallbacks(accountAgain);
        final String who = shownProfileId;
        OneList.look(getApplicationContext(), back);
        NuvioConnect.look(getApplicationContext(), back, what -> {
            if (!stillFor(who)) return;
            if (what == NuvioConnect.CHANGED) loadNuvio();
            else if (more && (back || what == NuvioConnect.NO_ANSWER)) U.MAIN.postDelayed(accountAgain, NuvioConnect.AGAIN);
        });
    }

    /** Home itself is what you see: not another app, Settings or Ambient. */
    private boolean inSight() { return started && resumed && !ambient && !settingsOver; }

    private boolean menuUp() { return glassMenu != null && glassMenu.isOpen(); }

    private boolean stillFor(String who) { return started && !isDestroyed() && TextUtils.equals(who, shownProfileId); }

    /**
     * Home stays on screen: what you watched or saved on your phone comes without a button (1.10). Every ten seconds, and at
     * {@code button}. Not behind Settings or Ambient, and nothing moves under a menu: it waits until that's closed.
     */
    private void watchAccount(boolean button) {
        if (!inSight() || isDestroyed()) return;
        if (accountNews && !sheetOpen()) {
            accountNews = false;
            observedNuvio.run();
        }
        final String who = shownProfileId;
        NuvioConnect.watch(getApplicationContext(), lastKeyAt, button, what -> {
            if (what != NuvioConnect.CHANGED || !stillFor(who)) return;
            if (inSight() && !sheetOpen()) observedNuvio.run();
            else accountNews = true;
        });
    }

    private void applyNuvioResult(Nuvio.Result r, Nuvio.Item pick, String sig) {
        final boolean turned = nuvio != null && nuvio.turn != r.turn;
        nuvioSig = sig;
        nuvio = r;
        cwRead = true;
        becausePick = pick;
        mergePick();
        View f = getCurrentFocus();
        final boolean here = cwWantAt == inputVersion, back = here && holds(r.continueWatching, cwWant); // after undo: also when it was the only one, and its row went with it
        boolean onCw = back || f != null && f.getParent() == cwRow;
        String focusedKey = back ? cwWant : onCw && f.getTag() instanceof String ? (String) f.getTag() : null; // the one that's back after undo
        if (back || !here) cwWant = null; // a read from before Back doesn't have it yet: the next one does
        int focusedIndex = 0;
        final List<Nuvio.Item> cards = openedItems.isEmpty() ? cwItems : openedItems;
        for (int i = 0; i < cards.size(); i++) {
            if (cards.get(i).key().equals(focusedKey)) { focusedIndex = i; break; }
        }
        AnchoredRow cwScroll = (AnchoredRow) cwRow.getParent();
        int scrollX = cwScroll.rest();
        int restoreInput = inputVersion;
        // Held from here: until 1.6.1 focus sat on Search from the refill until the next layout, and stayed there
        // when a key came in between (or Home wasn't started)
        HeldFocus held = onCw ? holdFocus(cwRow) : null;
        try {
            fillContinue();
            ownListChanged();
            if (wlHas && (f == null || !isListRow(f.getParent()))) {
                fillWatchlist();
                if (wlRow != null) V.unclip(wlRow);
            }
            loadForYou();
            if (cinemaDock) {
                defaultFocusId = spotReady() ? spotBtn.getId()
                        : (dockRow != null && dockRow.getChildCount() > 0 ? dockRow.getChildAt(0).getId() : defaultFocusId);
            } else {
                View first = firstShelfItem();
                defaultFocusId = spotReady() ? spotBtn.getId() : first != null ? first.getId() : defaultFocusId;
            }
            if (onCw && (back || !cinemaDock || shelvesOpen)) {
                View target = continueFocusTarget(focusedKey, focusedIndex);
                if (target != null) {
                    if (back) backToContinue();
                    if (held != null || back) target.requestFocus(); // at once; the layout pass below only puts the scroll back
                    cwScroll.restoreFocusAfterRefresh(target, scrollX,
                            () -> inputVersion == restoreInput && started && (!cinemaDock || shelvesOpen));
                } else {
                    View nextShelf = firstShelfItem();
                    if (nextShelf != null && held != null) nextShelf.requestFocus();
                    else if (nextShelf != null) nextShelf.post(() -> {
                        if (inputVersion == restoreInput && started) nextShelf.requestFocus();
                    });
                    else if (!cinemaDock) focusDefault(); // no shelf left at all: the dock has it already
                }
            } else if (getCurrentFocus() == null || !firstKeyDone) focusDefault();
        } finally {
            releaseFocus(held); // only acts if nothing above took focus
        }
        syncTrendHero();
        if (turned) dropGoneTitle();
        if (!firstKeyDone && !trendOwn && becausePick != null && spotBtn != null && spotBtn.hasFocus()) showTrend(0, trendIdx != 0);
    }

    /** Whether {@code list} has the title with this key. */
    static boolean holds(List<Nuvio.Item> list, String key) {
        for (Nuvio.Item it : list) if (it.key().equals(key)) return true;
        return false;
    }

    /** Continue watching on screen again: over the Cinema Dock another row took its place with its only title gone, or the dock did. */
    private void backToContinue() {
        if (!cinemaDock) return;
        if (!shelvesOpen) setShelvesOpen(true, true);
        if (shelvesOpen && allShelves) placeStack(cwRow); // more rows than fit: it may wait above or below
        if (!shelvesOpen || allShelves || stage.open() == ShelfStage.CONTINUE) return;
        final boolean down = stage.below(ShelfStage.CONTINUE, stage.open());
        stage.to(ShelfStage.CONTINUE);
        showShelf(down, true);
    }

    /** Restore by program, with the nearest remaining card when that program disappeared. */
    private View continueFocusTarget(String key, int previousIndex) {
        List<View> cards = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < cwRow.getChildCount(); i++) {
            View card = cwRow.getChildAt(i);
            if (card.isFocusable() && card.getTag() instanceof String) {
                cards.add(card);
                keys.add((String) card.getTag());
            }
        }
        int index = preservedIndex(keys, key, previousIndex);
        return index < 0 ? null : cards.get(index);
    }

    static int preservedIndex(List<String> keys, String selectedKey, int previousIndex) {
        if (keys.isEmpty()) return -1;
        if (selectedKey != null && previousIndex >= 0 && previousIndex < keys.size() && selectedKey.equals(keys.get(previousIndex))) return previousIndex; // two with one name
        int match = selectedKey == null ? -1 : keys.indexOf(selectedKey);
        return match >= 0 ? match : Math.max(0, Math.min(keys.size() - 1, previousIndex));
    }

    private void hideWeather() {
        weatherIcon.setVisibility(View.GONE);
        weatherDivider.setVisibility(View.GONE);
        weatherText.setText("");
        if (ambientWeatherIcon != null) {
            ambientWeatherIcon.setVisibility(View.GONE);
            ambientWeatherText.setText("");
        }
        if (lastWeatherCode < 0) return;
        lastWeatherCode = -1; // nor does it rain on
        updateAtmosphere();
    }

    private void loadWeather() {
        if (!prefs.getBoolean("weather", true)) {
            weatherAt = 0;
            weatherOkAt = 0;
            weatherFails = 0;
            hideWeather();
            return;
        }
        // A redraw of the top bar (theme, layout or other look settings) creates an empty weather capsule: show the
        // last known weather at once, so the icon never goes missing while the next fetch is not due yet.
        if (Weather.known(prefs)) showWeather(prefs.getInt("wx_code", 0), prefs.getBoolean("wx_day", true), prefs.getInt("wx_temp", 0));
        else hideWeather();
        if (!weatherDue()) return;
        weatherInFlight = true;
        weatherReloadQueued = false;
        weatherAt = System.currentTimeMillis();
        final int startRev = prefs.getInt(U.P_WX_REV, 0);
        U.go(U.IO, () -> {
            Weather.Location loc = Weather.resolveLocation(prefs, Vpn.ours(this));
            if (loc == null) {
                if (prefs.getInt(U.P_WX_REV, 0) == startRev) {
                    prefs.edit().putString("wx_fail", "location").apply();
                }
                U.MAIN.post(() -> {
                    weatherInFlight = false;
                    if (weatherReloadQueued || prefs.getInt(U.P_WX_REV, 0) != startRev) {
                        weatherReloadQueued = false;
                        if (!isDestroyed()) loadWeather();
                        return;
                    }
                    weatherFails++;
                });
                return;
            }
            try {
                JSONObject all = new JSONObject(Http.get("https://api.open-meteo.com/v1/forecast?latitude=" + loc.lat + "&longitude=" + loc.lon
                        + "&current=temperature_2m,weather_code,is_day&timezone=auto&forecast_days=1",
                        5000, 5000));
                JSONObject w = all.getJSONObject("current");
                final int temp = (int) Math.round(w.getDouble("temperature_2m"));
                final int code = w.optInt("weather_code");
                final boolean day = w.optInt("is_day", 1) == 1;
                if (prefs.getInt(U.P_WX_REV, 0) == startRev) {
                    prefs.edit()
                            .putInt("wx_code", code).putBoolean("wx_day", day).putInt("wx_temp", temp).putLong(Weather.P_TEMP_AT, System.currentTimeMillis())
                            .remove("wx_fail").remove("wx_fail_at").apply();
                }
                U.MAIN.post(() -> {
                    weatherInFlight = false;
                    if (weatherReloadQueued || prefs.getInt(U.P_WX_REV, 0) != startRev) {
                        weatherReloadQueued = false;
                        if (!isDestroyed()) loadWeather();
                        return;
                    }
                    weatherOkAt = System.currentTimeMillis();
                    weatherFails = 0;
                    if (isDestroyed() || !prefs.getBoolean("weather", true)) return;
                    showWeather(code, day, temp);
                    updateAtmosphere();
                });
            } catch (Throwable ignored) {
                if (prefs.getInt(U.P_WX_REV, 0) == startRev) {
                    prefs.edit().putString("wx_fail", "forecast").apply();
                }
                U.MAIN.post(() -> {
                    weatherInFlight = false;
                    if (weatherReloadQueued || prefs.getInt(U.P_WX_REV, 0) != startRev) {
                        weatherReloadQueued = false;
                        if (!isDestroyed()) loadWeather();
                        return;
                    }
                    weatherFails++;
                });
            }
        }, () -> {
            weatherInFlight = false;
            weatherFails++;
        });
    }

    private void showWeather(int code, boolean day, int temp) {
        lastWeatherCode = code;
        lastWeatherDay = day;
        if (weatherIcon != null) {
            weatherIcon.set(code, day);
            weatherIcon.setVisibility(View.VISIBLE);
        }
        String tempStr = U.formatTemp(this, temp);
        if (weatherDivider != null) weatherDivider.setVisibility(View.VISIBLE);
        if (weatherText != null) weatherText.setText(tempStr);
        if (ambientWeatherIcon != null) {
            ambientWeatherIcon.set(code, day);
            ambientWeatherIcon.setVisibility(View.VISIBLE);
            ambientWeatherText.setText(tempStr + "  \u00B7  " + WeatherGlyph.describe(code));
        }
    }

    // ================================================================== background

    private void startBackground() {
        if (wall != null && !introUp()) wall.resume(); // the welcome keeps it resting until it lifts
        loadNuvio();
    }

    // ================================================================== trending spotlight
    // The hero opens on TMDB's trending films and series this week, or on a list of your own (SpotSource):
    // a new title every few seconds (hero_secs) while More info, a dock app or the top bar has the highlight;
    // left/right to flip, OK opens it.

    private long trendMs() {
        return spotlightMs(prefs.contains(U.P_HERO_SECS), prefs.getInt(U.P_HERO_SECS, 12), evening);
    }

    /**
     * How long a spotlight title stays. Evening mode slows an untouched spotlight to 20 s after sunset; a speed
     * picked in Settings (Change title every) is kept as it is, 12 s included (1.6.1: 8 s and 12 s looked broken
     * at night). Whether it was picked is whether the profile has the key: profile swaps and backups keep a missing
     * key missing.
     */
    static long spotlightMs(boolean picked, int secs, boolean evening) {
        int s = Math.max(5, secs);
        return (evening && !picked ? Math.max(20, s) : s) * 1000L; // calmer after sunset, unless you chose
    }
    private List<Nuvio.Item> trend = new ArrayList<>();
    /** Title wordmarks by spotlight key, kept across list refreshes (a refresh brings new items without logos).
     *  A key present with a null value means a lookup is under way. */
    private final java.util.Map<String, String> trendLogos = new java.util.HashMap<>();
    private int trendIdx;
    private LinearLayout spotRow, spotDots;
    private boolean spotlightExpanded = false;
    /** Minimalist Mode, and its info button at the top left: as Home was last built. */
    private boolean minimal, infoTop;
    /** The room the info button and seven dots take in the bar, dp. */
    private static final float SPOT_TOP_W = 130;

    /** Minimalist Mode: the rows stand close together, with no extra room under them. */
    private void closeRows() {
        if (minimal) for (View gap : new View[] {classicMidGap, cwTail, wlTail, svcTail}) setSpace(gap, 0);
    }
    private View spotBtn;
    private TextView spotBtnLabel;
    private Icon spotBtnInfo, spotBtnStar;

    private final Runnable trendTick = new Runnable() {
        @Override public void run() {
            trendClock.stop(); // this countdown is over; whatever comes next starts its own
            int turn = spotTurn(started, spotPlaceNow(), spotCovered() || U.readAloud(HomeActivity.this), trend.isEmpty() || offCard, okHeld);
            if (turn == TURN_STOP) return; // the highlight is where the films stay still: its next move starts one again
            if (turn == TURN_WAIT) { armTrend(trendMs()); return; } // something is over Home: no new picture behind it
            if (turn == TURN_HOLD) { armTrend(OK_HOLD_MS); return; } // OK is down: what it opens is what's on screen
            byItself = true;
            showTrend(trendIdx + 1);
            byItself = false;
        }
    };

    /** Up from the dock has somewhere to go: a film's More info, or a card's button (1.9.3). */
    private boolean spotReady() { return spotBtn != null && (!trend.isEmpty() || setupCard || offCard); }

    private Nuvio.Item becausePick;
    /** Who that was for: until TMDB is asked it stays, but never someone else's. */
    private String becauseFor;

    private static boolean isPick(Nuvio.Item it) { return it.watchedPick; }

    /** TMDB film and series IDs occupy separate namespaces; row position is never an identity. */
    static String trendKey(Nuvio.Item it) {
        return "trend:" + mediaType(it) + ":" + (it.tmdbId > 0 ? Long.toString(it.tmdbId) : Addons.imdbOf(it.imdbId) != null ? Addons.imdbOf(it.imdbId) : it.title + "|" + it.year);
    }

    static String mediaType(Nuvio.Item it) {
        String type = it.type != null ? it.type : it.matchType;
        if ("series".equals(type) || "tv".equals(type)) return "series";
        if ("movie".equals(type)) return "movie";
        return it.episode != null && !it.episode.isEmpty() ? "series" : "movie";
    }

    private static boolean isTrendKey(Object key) {
        return key instanceof String && ((String) key).startsWith("trend:");
    }

    private Nuvio.Item selectedTrendItem() {
        return trendIdx >= 0 && trendIdx < trend.size() ? trend.get(trendIdx) : null;
    }

    private Nuvio.Item findTrendItem(Object key) {
        if (!isTrendKey(key)) return null;
        for (Nuvio.Item item : trend) if (trendKey(item).equals(key)) return item;
        return displayedTrendItem != null && trendKey(displayedTrendItem).equals(key) ? displayedTrendItem : null;
    }

    static List<Nuvio.Item> mergedTrendItems(List<Nuvio.Item> source, Nuvio.Item pick) {
        List<Nuvio.Item> list = new ArrayList<>();
        if (pick != null) list.add(pick);
        for (Nuvio.Item item : source) {
            if (isPick(item) || (pick != null && trendKey(item).equals(trendKey(pick)))) continue;
            list.add(item);
        }
        return list;
    }

    /** Optionally weaves up to 5 personalized For you picks into the spotlight every 4th slot (no duplicates). */
    static List<Nuvio.Item> mixForYouIntoTrend(List<Nuvio.Item> base, List<Nuvio.Item> forYou) {
        if (base == null || base.isEmpty()) return base;
        // Picks woven in earlier come out first: the spotlight is re-woven whenever For you changes, and old
        // picks would otherwise pile up and push trending titles off the end.
        List<Nuvio.Item> clean = new ArrayList<>(base.size());
        for (Nuvio.Item it : base) if (it != null && !it.mixedIn) clean.add(it);
        base = clean;
        if (base.isEmpty() || forYou == null || forYou.isEmpty()) return base;
        List<Nuvio.Item> extras = new ArrayList<>();
        java.util.Set<String> existing = new java.util.HashSet<>();
        for (Nuvio.Item it : base) existing.add(trendKey(it));
        for (Nuvio.Item fy : forYou) {
            if (extras.size() >= 5) break;
            if (fy == null) continue;
            boolean hasArt = (fy.poster != null && !fy.poster.isEmpty()) || (fy.thumb != null && !fy.thumb.isEmpty());
            if (!hasArt) continue;
            String k = trendKey(fy);
            if (!existing.add(k)) continue;
            Nuvio.Item copy = new Nuvio.Item();
            copy.pkg = fy.pkg; copy.type = fy.type; copy.tmdbId = fy.tmdbId; copy.imdbId = fy.imdbId;
            copy.title = fy.title; copy.origTitle = fy.origTitle; copy.desc = fy.desc;
            copy.poster = fy.poster; copy.thumb = fy.thumb; copy.posterTall = fy.posterTall;
            copy.year = fy.year; copy.vote = fy.vote; copy.rating = fy.rating; copy.genre = fy.genre;
            copy.logo = fy.logo;
            copy.channel = fy.channel;
            copy.spot = fyLabel(fy.channel);
            copy.mixedIn = true;
            extras.add(copy);
        }
        if (extras.isEmpty()) return base;
        List<Nuvio.Item> out = new ArrayList<>(base.size() + extras.size());
        int fi = 0;
        for (int i = 0; i < base.size() && out.size() < 26; i++) {
            out.add(base.get(i));
            if (i >= 2 && (i + 1) % 4 == 0 && fi < extras.size() && out.size() < 26) {
                out.add(extras.get(fi++));
            }
        }
        return out;
    }

    /** Puts the "Because you watched" title in front of the trending ones (once), keeping the shown title in place. */
    private void mergePick() {
        mergePick(selectedTrendItem(), trendIdx);
    }

    private void mergePick(Nuvio.Item selected, int previousIndex) {
        if (trend.isEmpty()) return;
        if (trendOwn) { // your own list, as it is
            restoreTrendLogos();
            trendIdx = Math.max(0, keptIndex(selected, previousIndex));
            return;
        }
        boolean wasPick = isPick(trend.get(0));
        List<Nuvio.Item> merged = mergedTrendItems(trend, becausePick);
        // Always through the weave: with Mix off (or no For you picks) it takes earlier woven picks back out.
        boolean mix = prefs != null && prefs.getBoolean(U.P_SPOT_MIX_FY, true);
        merged = mixForYouIntoTrend(merged, mix ? fyItems : null);
        trend = merged;
        restoreTrendLogos();
        if (becausePick != null && !wasPick && !firstKeyDone) selected = becausePick;
        trendIdx = Math.max(0, keptIndex(selected, previousIndex));
    }

    /** Where {@code selected} is in the spotlight now, or what to show in its place. */
    private int keptIndex(Nuvio.Item selected, int previousIndex) {
        List<String> keys = new ArrayList<>();
        for (Nuvio.Item item : trend) keys.add(trendKey(item));
        return preservedIndex(keys, selected == null ? null : trendKey(selected), previousIndex);
    }

    /** Your own list for the spotlight, as Home has it now; null while it's still being read. */
    private List<Nuvio.Item> ownTitles(String src) {
        List<Nuvio.Item> from = SpotSource.CW.equals(src) ? (cwRead ? cwItems : null)
                : SpotSource.WL.equals(src) ? Watchlist.newest(Watchlist.load(this)) : spotList;
        return from == null ? null : SpotSource.titles(src, from);
    }

    /**
     * Puts the list picked under Titles from in the spotlight. True while the spotlight is that list's, also while
     * it's still being read; false leaves the spotlight to Vesper's picks: no list picked, or nothing in it.
     */
    private boolean ownSpotlight() {
        String src = SpotSource.of(prefs);
        List<Nuvio.Item> own = SpotSource.PICKS.equals(src) ? new ArrayList<>() : ownTitles(src);
        if (own == null) return true;
        if (own.isEmpty()) {
            spotOwn = false;
            return false;
        }
        String sig = SpotSource.sig(own);
        if (spotOwn && sig.equals(spotOwnSig)) return true;
        spotOwn = true;
        spotOwnSig = sig;
        trendBatch = -1; // Vesper's picks are loaded again when the list runs empty
        final Nuvio.Item before = displayedTrendItem;
        trendOwn = true;
        applyTrending(own);
        // The same title can be at another episode, or further on: its line and its bar follow
        Nuvio.Item now = selectedTrendItem();
        if (pendingHeroKey == null && before != null && now != null && trendKey(now).equals(heroKey) && trendKey(before).equals(heroKey)
                && !SpotSource.sig(java.util.Collections.singletonList(before)).equals(SpotSource.sig(java.util.Collections.singletonList(now)))) {
            heroKey = null;
            showTrendNow(trendIdx);
        }
        return true;
    }

    /** One of the lists the spotlight can show was read again or changed. */
    private void ownListChanged() {
        if (SpotSource.PICKS.equals(SpotSource.of(prefs))) return;
        if (!ownSpotlight() && (trendOwn || needsTrendBatch())) loadTrending(); // trendOwn: its last title is gone, don't leave it up
    }

    /** Gives refreshed spotlight items the wordmarks already found for them, and remembers new ones. */
    private void restoreTrendLogos() {
        for (Nuvio.Item item : trend) {
            String key = trendKey(item);
            if (LogoFit.unfit(trendLogos.get(key))) trendLogos.remove(key); // not there, or black: asked about again
            if (LogoFit.none(item.logo)) item.logo = trendLogos.get(key); // an app can give an empty one: none, so it's looked up
            else trendLogos.put(key, item.logo);
        }
    }

    /** Stores a looked-up wordmark; a miss is forgotten so the title is tried again next time it shows. */
    private void storeTrendLogo(Nuvio.Item it, String key, String logo) {
        if (logo == null) { trendLogos.remove(key); return; }
        it.logo = logo;
        trendLogos.put(key, logo);
        rememberTrendLogo(key, logo);
    }

    /** A data refresh must not replace a pending service/shelf hero, or leave a stale spotlight. */
    private void syncTrendHero() {
        Object requested = pendingHeroKey != null ? pendingHeroKey : heroKey;
        if (trend.isEmpty() || !isTrendKey(requested)) return;
        int n = trend.size();
        String now = trendKey(trend.get(((trendIdx % n) + n) % n));
        showTrend(trendIdx, !now.equals(requested)); // the same title stays up: its countdown goes on
    }

    /** Disconnected, or someone else in Nuvio: what was read there doesn't stay up behind the dock either, nor its picture (1.10). */
    private void dropGoneTitle() {
        if (gone(titleOf(pendingHeroKey != null ? pendingHeroKey : heroKey))) {
            if (trend.isEmpty()) greetWithoutPicture();
            else showTrend(trendIdx);
            return;
        }
        if (gone(lastArtTitle)) forgetArt();
        if (gone(wallTitle)) dropWall(); // still up behind a game, say, which has no picture of its own
    }

    /** Read in an account, and not on the list there is now. */
    private boolean gone(Nuvio.Item title) {
        if (title == null || title.account == null) return false;
        for (Nuvio.Item it : cwItems) if (it.key().equals(title.key())) return false;
        return true;
    }

    /** No films, and what the title names is gone: the greeting, on Home's own background or your wallpaper. */
    private void greetWithoutPicture() {
        showGreeting();
        forgetArt();
        if (wallpaperMode() || needsSetup()) return; // your own picture stays, or its sky comes
        dropWall();
    }

    /** It doesn't come back after Ambient, or a while away. */
    private void forgetArt() {
        lastArt = null;
        lastArtTitle = null;
    }

    private void dropWall() {
        if (wall != null) wall.release();
        wallTitle = null;
        setAccent(null);
    }

    /** Continue watching without clutter: most recent first, each title once (both Nuvio apps report them), films just
     *  started (see {@link #barelyStarted}) or finished, and anything untouched for 90 days, without a new episode, left out. The order is the order watched,
     *  Kids or not (GitHub #7: TMDB's genres mark much anime and animation as Kids, which sent the newest to the end). */
    static void tidyContinue(List<Nuvio.Item> list) {
        long now = System.currentTimeMillis();
        List<Nuvio.Item> sorted = new ArrayList<>(list);
        java.util.Collections.sort(sorted, (a, b) -> Long.compare(b.when(), a.when()));
        List<Nuvio.Item> kept = new ArrayList<>();
        next: for (Nuvio.Item it : sorted) {
            boolean film = it.episode == null || it.episode.isEmpty(); // not TextUtils: the host checks run this
            if (film && (barelyStarted(it) || finished(it))) continue;
            if (it.when() > 0 && now - it.when() > 90L * 86400000L) continue;
            for (Nuvio.Item newer : kept) if (oneTitle(newer, it)) continue next;
            kept.add(it);
        }
        list.clear();
        list.addAll(kept);
    }

    /**
     * Whether two cards are the same title: by their numbers where both have one, whatever each app calls it (1.10); by name
     * where one doesn't. A number found by name is none. Of one app's own list a name comes once, as ever: whose a title is
     * goes by its name there ({@link Profiles#cwTitleKey}).
     */
    static boolean oneTitle(Nuvio.Item a, Nuvio.Item b) {
        final String ai = imdb(a), bi = imdb(b);
        final long at = tmdb(a), bt = tmdb(b);
        final boolean imdb = ai != null && bi != null, tmdb = at > 0 && bt > 0;
        if (imdb && ai.equals(bi) || tmdb && at == bt && mediaType(a).equals(mediaType(b))) return true;
        if ((imdb || tmdb) && (a.account != null || b.account != null || a.pkg == null || !a.pkg.equals(b.pkg))) return false;
        return a.title.trim().toLowerCase(java.util.Locale.ROOT).equals(b.title.trim().toLowerCase(java.util.Locale.ROOT));
    }

    private static String imdb(Nuvio.Item it) { return it.imdbId != null && it.imdbId.startsWith("tt") ? it.imdbId : null; }

    private static long tmdb(Nuvio.Item it) { return it.guess() ? 0 : it.tmdbId > 0 ? it.tmdbId : it.matchId; }

    /**
     * Started for under 3 minutes (opened by mistake, say). When its length is known, also under a tenth of it: a
     * short video watched halfway isn't "barely started". Never when only the share watched is known: its position
     * is that share, not minutes (see Nuvio.Resume.shareOnly).
     */
    static boolean barelyStarted(Nuvio.Item it) {
        if (it.shareOnly || it.positionMs <= 0 || it.positionMs >= 180000) return false;
        return it.durationMs <= 0 || it.positionMs * 10 < it.durationMs;
    }

    /** At its very end, in the last fiftieth: some apps leave it there, and it stayed with a full bar. An episode is its app's to follow up. */
    static boolean finished(Nuvio.Item it) { return !"series".equals(it.type) && it.durationMs > 0 && it.positionMs * 50 >= it.durationMs * 49; }

    /** dp: how high More info is. */
    private static final float SPOT_H = 22;

    private void buildSpotlight() {
        spotRow = U.row(this);
        spotRow.setOrientation(infoTop ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        spotRow.setGravity(infoTop ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL);
        spotRow.setClipChildren(false);
        final LinearLayout btn = U.row(this);
        btn.setId(View.generateViewId());
        btn.setGravity(Gravity.CENTER_VERTICAL);
        btn.setPadding(V.dp(11), 0, V.dp(13), 0);
        btn.setFocusable(true);
        btn.setFocusableInTouchMode(true);
        btn.setElevation(0f);
        btn.addView(spotBtnInfo = new Icon(this, Icon.INFO), new LinearLayout.LayoutParams(V.dp(11), V.dp(11)));
        btn.addView(spotBtnStar = new Icon(this, Icon.VESPER_STAR), new LinearLayout.LayoutParams(V.dp(11), V.dp(11)));
        spotBtnStar.setVisibility(View.GONE); // the setup card's (1.9.3)
        TextView btnTxt = V.text(this, Tr.s(R.string.more_info), 10.5f, 600, V.TEXT);
        btnTxt.setShadowLayer(V.dpf(4), 0, V.dpf(1), 0xB3000000);
        spotBtnLabel = btnTxt;
        btn.addView(btnTxt, lp(U.WRAP, U.WRAP, 6, 0, 0, 0));
        btn.setContentDescription(Tr.s(R.string.hm_more_info_desc));
        btn.setOnClickListener(v -> {
            if (setupCard) {
                openSettings(SetupActivity.intent(this, Setup.ALL));
                return;
            }
            if (offCard) {
                openSettings(new Intent(this, SettingsActivity.class).putExtra(SettingsActivity.EXTRA_PAGE, SettingsActivity.PAGE_HOME_BUTTON));
                return;
            }
            // The selection can advance before its fade completes. Act on the title still visible.
            if (!isTrendKey(displayedHeroKey) || displayedTrendItem == null) return;
            Nuvio.Item cur = pressed != null ? pressed : displayedTrendItem;
            Nuvio.Item cwMatch = findInContinue(cur);
            openDetails(cwMatch != null ? cwMatch : cur);
        });
        btn.setOnLongClickListener(v -> {
            if (!isTrendKey(displayedHeroKey) || displayedTrendItem == null) return false;
            final Nuvio.Item cur = pressed != null ? pressed : displayedTrendItem;
            final Nuvio.Item cwMatch = findInContinue(cur);
            showTitleMenu(cwMatch != null ? cwMatch : cur, cur, cwMatch != null && cwMatch.positionMs > 0, () -> {
                if (cwMatch != null) Nuvio.open(this, cwMatch);
                else Streaming.open(this, cur);
            });
            return true;
        });
        btn.setOnKeyListener((v, code, ev) -> {
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (offCard && !setupCard && (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_LEFT)) {
                HomeButtonService.saysOff(this, 0);
                setOffCard(false);
                return true;
            }
            if (trend.isEmpty()) return false;
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) { if (infoTop && sportsBtn != null && sportsBtn.isShown()) { sportsBtn.requestFocus(); spotlightExpanded = false; spotRow.setVisibility(View.GONE); return true; } showTrend(trendIdx + 1); return true; }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT && !infoTop) { showTrend(trendIdx - 1); return true; }
            if (infoTop && code == KeyEvent.KEYCODE_DPAD_DOWN) { showTrend(trendIdx + 1); return true; }
            if (infoTop && code == KeyEvent.KEYCODE_DPAD_UP) { showTrend(trendIdx - 1); return true; }
            return false;
        });
        btn.setOnFocusChangeListener((v, has) -> {
            styleSpotBtn(has);
            btn.animate().scaleX(cardZoom(btn, has)).scaleY(cardZoom(btn, has))
                    .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
            lightFocus(btn, has, -1f);
            disarmTrend();
            if (has) { // focus gained: a fresh countdown
                updateDockCaption(null);
                if (callOffComing(heroKey, pendingHeroKey)) heroKey = null; // up from Live TV before its title came
                if ((setupCard || offCard && trend.isEmpty()) && !greets()) showGreeting(); // up from the dock with a card's title still there (1.9.3)
                showTrend(trendIdx);
            } else if (infoTop) {
                spotlightExpanded = false;
                spotRow.setVisibility(View.GONE);
            } else if (!spotReady()) {
                spotRow.setVisibility(View.GONE); // the setup card is done: nothing to come back to (1.9.3)
            }
        });
        spotBtn = btn;
        styleSpotBtn(false);
        spotRow.addView(btn, new LinearLayout.LayoutParams(U.WRAP, V.dp(SPOT_H)));

        // Top left, the dots sit in a column under the i, inside the 28 dp top bar: measured there they'd get 0 dp
        // of height, and centering would then push half of them up over the i. So the column takes its own height.
        spotDots = !infoTop ? U.row(this) : new LinearLayout(this) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                super.onMeasure(widthSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            }
        };
        spotDots.setOrientation(infoTop ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        spotDots.setGravity(Gravity.CENTER);
                if (infoTop) {
            spotRow.addView(spotDots, lp(U.WRAP, U.WRAP, 0, 6, 0, 0));
        } else {
            spotRow.addView(spotDots, lp(U.WRAP, U.WRAP, 14, 0, 0, 0));
        }

        spotRow.setVisibility(View.GONE);
        dressSpotBtn(); // built again with the setup card up: its own words, not More info (1.9.3)
        if (infoTop) placeSpotTop();
        else hero.addView(spotRow, lp(U.WRAP, U.WRAP, 0, 12, 0, 0));
    }

    /**
     * Minimalist Mode's other place for the info button and dots: the top left, on the line of the bar's buttons, in
     * front of the clock over the Cinema Dock. Not one of {@code topBarBtns}: it's still the spotlight's button.
     */
    private void placeSpotTop() {
        spotRow.setClipToPadding(false);
        if (cinemaDock) {
            ((LinearLayout) barLeft).addView(spotRow, 0, lp(U.WRAP, U.WRAP, 0, 0, 10, 0));
        } else {
            topLeftRow.addView(spotRow, 0, lp(U.WRAP, U.WRAP, 0, 0, 8, 0));
        }
    }

    /** Original hero-action fill with Cinema Glass's neutral focus edge. */
    private void styleSpotBtn(boolean focused) {
        if (spotBtn == null) return;
        Drawable surface;
        if (focused) {
            surface = focusGlass(spotBtn, V.dpf(minimal ? 14 : 13));
        } else {
            GradientDrawable g = V.shape(0x280A0E16, minimal ? 14 : 13, 0);
            g.setStroke(Math.max(1, V.dp(0.85f)), V.LINE);
            surface = Finish.onPicture(spotBtn, V.dpf(minimal ? 14 : 13), false, g);
        }
        spotBtn.setBackground(surface);
        V.tint(spotBtn, focused ? V.TEXT : U.alpha(V.TEXT, 0.70f));
        if (spotBtnStar != null) spotBtnStar.setColor(V.cinemaAccent());
    }

    private void updateSpotDots() {
        if (spotDots == null || trend.isEmpty()) return;
        spotDots.removeAllViews();

        int n = trend.size();
        int count = Math.min(infoTop ? 7 : 5, n);
        int active = n <= count ? trendIdx
                : Math.round(trendIdx * (count - 1f) / Math.max(1, n - 1));

        for (int i = 0; i < count; i++) {
            boolean on = i == active;

            View d = new View(this);
            d.setBackground(V.shape(
                    on ? V.cinemaAccent() : 0x73FFFFFF,
                    2.5f,
                    0
            ));

            LinearLayout.LayoutParams dp;

            if (infoTop) {
                dp = new LinearLayout.LayoutParams(
                        V.dp(5),
                        V.dp(on ? 16 : 5)
                );

                if (i > 0) dp.topMargin = V.dp(6);
            } else {
                dp = new LinearLayout.LayoutParams(
                        V.dp(on ? 16 : 5),
                        V.dp(5)
                );

                if (i > 0) dp.leftMargin = V.dp(6);
            }

            spotDots.addView(d, dp);
        }
    }
    private void loadTrending() {
        if (spotBtn == null || ownSpotlight()) return;
        if (trendInFlight) { trendReloadQueued = true; return; }
        trendInFlight = true;
        trendReloadQueued = false;
        final Context app = getApplicationContext();
        final int expectedRev;
        final String expectedId;
        final int mins;
        final long batch;
        synchronized (Profiles.class) {
            expectedRev = Profiles.revision(app);
            expectedId = Profiles.activeId(app);
            mins = Math.max(60, prefs.getInt(U.P_SPOT_REFRESH, 360));
            batch = Streaming.Spot.currentBatch(mins);
        }
        U.go(U.IO, () -> {
            final int missed = Streaming.MISSED.get(), heard = Streaming.HEARD.get();
            final List<Nuvio.Item> list = Streaming.trending(app, expectedRev, expectedId);
            final boolean old = Streaming.MISSED.get() != missed && Streaming.HEARD.get() == heard; // no answer at all: these are the ones it had saved
            U.MAIN.post(() -> {
                trendInFlight = false;
                if (isDestroyed()) return;
                if (trendReloadQueued) {
                    trendReloadQueued = false;
                    loadTrending();
                    return;
                }
                if (!ForYou.sameProfile(expectedRev, expectedId, Profiles.revision(app), Profiles.activeId(app))) {
                    return;
                }
                if (ownSpotlight()) return; // a list of your own was picked, or got titles, meanwhile
                if (list.isEmpty()) {
                    trendFailAt = System.currentTimeMillis();
                    if (trendOwn) dropOwnTitles();
                    return;
                }
                trendOwn = false;
                trendFailAt = old ? System.currentTimeMillis() : 0;
                trendBatch = old ? -1 : batch;
                trendRefreshMin = mins;
                applyTrending(list);
            });
        }, () -> {
            trendInFlight = false;
            trendFailAt = System.currentTimeMillis();
        });
    }

    /** Your list is empty or no longer picked, and Vesper has no picks to show (no TMDB key, say): back to the greeting. */
    private void dropOwnTitles() {
        final Object on = pendingHeroKey != null ? pendingHeroKey : heroKey;
        final Nuvio.Item up = titleOf(on); // while it's still in the list
        trendOwn = false;
        trend = new ArrayList<>();
        trendIdx = 0;
        disarmTrend();
        if (!isTrendKey(on)) return;
        if (up != null && up.account != null) greetWithoutPicture(); // read in an account that's disconnected now (1.10)
        else showGreeting();
    }

    private void applyTrending(List<Nuvio.Item> list) {
        if (list.isEmpty() || spotBtn == null) return;
        boolean first = trend.isEmpty() && greets();
        setupCard = false;
        skyWallBitmap = null;
        dressSpotBtn();
        boolean had = !trend.isEmpty();
        Nuvio.Item selected = selectedTrendItem();
        int previousIndex = trendIdx;
        trend = list;
        mergePick(selected, previousIndex);
        if (!had) trendIdx = 0;
        updateSpotDots();
        prefetchTrendLogo(trendIdx);
        if (trend.size() > 1) prefetchTrendLogo((trendIdx + 1) % trend.size());
        int oldDefault = defaultFocusId;
        defaultFocusId = spotBtn.getId();
        View f = getCurrentFocus();
        if (!had && (!firstKeyDone || f == null || (!navigated && f.getId() == oldDefault))) focusDefault();
        // the greeting (or the setup card) only stood in for them: its words go with its button (1.9.3)
        if (first) showTrend(trendIdx);
        else syncTrendHero();
    }

    /**
     * The spotlight's countdown to its next title. A refresh that leaves the same
     * title up keeps it (1.6.1, Codex's beta.3 review: a Continue watching result every 7 s kept an 8 s or 12 s
     * spotlight from ever moving on; possibly the "starts only after one manual change" report). Focus arriving on
     * More info, a new speed and every new title start a fresh one.
     */
    private final Countdown trendClock = new Countdown();

    /**
     * The spotlight's countdown on a clock it's handed (uptime ms): when the next change is due, 0 while none runs.
     * A class of its own so the checks can drive it with a made-up clock (Codex's beta.4 recheck).
     */
    static final class Countdown {
        private long dueAt;

        /** A countdown of {@code ms} from {@code now}; returns the wait to post. */
        long arm(long now, long ms) {
            dueAt = now + ms;
            return ms;
        }

        void stop() { dueAt = 0; }

        /** The wait for the one that goes on: what's left of it, at most {@code fullMs}; a full one when none runs. */
        long left(long now, long fullMs) { return trendLeft(dueAt, now, fullMs); }
    }

    // ------------------------------------------------------------------ when the films change (1.9.0)
    // Asked on r/NuvioForks: the films also change while the highlight rests on one of your own apps in the closed
    // Cinema Dock, not only on More info; and (asked again, 20 Dec) on the buttons of the top bar. One rule arms the
    // countdown, starts it again and fires it.

    /** Where the highlight rests, for the Spotlight: More info, one of your own apps on the closed dock, a button of the top bar, or where the films stay still. */
    static final int SPOT_STILL = 0, SPOT_MORE_INFO = 1, SPOT_DOCK_APP = 2, SPOT_TOP_BAR = 3;
    /** What a countdown that's due does: nothing more, a full one again, a short wait for OK's release, the next film. */
    static final int TURN_STOP = 0, TURN_WAIT = 1, TURN_HOLD = 2, TURN_NEXT = 3;
    /** How soon a change held back while OK is down looks again. */
    static final long OK_HOLD_MS = 300;
    /** OK is down (its release hasn't come): a change waits, so OK opens what's on screen. */
    private boolean okHeld;
    /** The film that was up when OK went down: that's the one you mean, also when it's just making way for the next (1.10.2). */
    private Nuvio.Item pressed;

    /**
     * Where the films change: More info, in both layouts as before; one of your own apps or All apps (1.9.1) on the
     * Cinema Dock, or a button of its top bar (the clock, profiles, Search, HDMI, Settings), while its shelves are
     * closed and no app is being moved. Not Live TV (1.9.0): Home shows the channel there.
     */
    static int spotPlace(boolean onMoreInfo, Object dockTag, boolean onTopBar, boolean cinemaDock, boolean shelvesOpen, boolean moving) {
        if (onMoreInfo) return SPOT_MORE_INFO;
        if (!cinemaDock || shelvesOpen || moving) return SPOT_STILL;
        return dockAppTag(dockTag) ? SPOT_DOCK_APP : onTopBar ? SPOT_TOP_BAR : SPOT_STILL;
    }

    /** A button of the top bar got the highlight: a fresh countdown where the films change (1.9.0), none elsewhere. */
    private void topBarFocus(boolean has) {
        if (has) spotArm(true);
        if (has && !cinemaDock && liveHeroUp()) restoreSpotlightIfNeeded(); // straight up from TV Guide when there are no films (1.10.1)
    }

    /** A tile on the dock where the films change: your own apps' and All apps' (Kristof, 23 Dec), not Live TV's. */
    static boolean dockAppTag(Object tag) {
        if (!(tag instanceof String)) return false;
        String t = (String) tag;
        return t.startsWith(DOCK_TAG) && t.length() > DOCK_TAG.length() && !t.equals(DOCK_TAG + "live");
    }

    /**
     * The one rule. Elsewhere: no countdown. Home not in front, or something over it: wait a full countdown and look
     * again. OK down: look again shortly. Otherwise the next film.
     */
    static int spotTurn(boolean started, int place, boolean covered, boolean noTitles, boolean okHeld) {
        if (!started || place == SPOT_STILL) return TURN_STOP;
        if (covered || noTitles) return TURN_WAIT;
        return okHeld ? TURN_HOLD : TURN_NEXT;
    }

    /** OK (or Enter) down and up, wherever it goes: whether it's held now. */
    static boolean okHeldAfter(boolean held, int action, int keyCode) {
        if (keyCode != KeyEvent.KEYCODE_DPAD_CENTER && keyCode != KeyEvent.KEYCODE_ENTER && keyCode != KeyEvent.KEYCODE_NUMPAD_ENTER) return held;
        if (action == KeyEvent.ACTION_DOWN) return true;
        return action == KeyEvent.ACTION_UP ? false : held;
    }

    /** Where the highlight is now: the dock's tiles are its own children, tagged with their app. */
    private int spotPlaceNow() {
        View f = getCurrentFocus();
        Object tag = f != null && dockRow != null && f.getParent() == dockRow ? f.getTag() : null;
        return spotPlace(spotBtn != null && spotBtn.hasFocus(), tag, f != null && topBarBtns.contains(f), cinemaDock, shelvesOpen, movingPkg != null);
    }

    /**
     * Something over Home, or Home not in front with the window's focus: sheets and cards (sheetOpen, which has the
     * update's menu too, a glass menu), Settings, Ambient.
     */
    private boolean spotCovered() {
        return ambient || sheetOpen() || settingsOver || !resumed || !hasWindowFocus();
    }

    /** A countdown where the films change ({@code restart}: a fresh one, else the running one goes on), none elsewhere. */
    private void spotArm(boolean restart) {
        if (spotTurn(started, spotPlaceNow(), false, false, false) == TURN_STOP) disarmTrend();
        else armTrend(restart ? trendMs() : trendClock.left(SystemClock.uptimeMillis(), trendMs()));
    }

    private void armTrend(long delayMs) {
        U.MAIN.removeCallbacks(trendTick);
        U.MAIN.postDelayed(trendTick, trendClock.arm(SystemClock.uptimeMillis(), delayMs));
    }

    private void disarmTrend() {
        U.MAIN.removeCallbacks(trendTick);
        trendClock.stop();
    }

    /** The wait for a countdown that goes on: what's left of it, at most a full one; a full one when none ran. */
    static long trendLeft(long dueAt, long now, long fullMs) {
        if (dueAt <= 0) return fullMs;
        return Math.max(0, Math.min(fullMs, dueAt - now));
    }

    private void showTrend(int i) { showTrend(i, true); }

    /** {@code restart}: a fresh countdown; otherwise one already running goes on (the same title, refreshed). */
    private void showTrend(int i, boolean restart) {
        if (trend.isEmpty()) return;
        int n = trend.size();
        trendIdx = ((i % n) + n) % n;
        final int idx = trendIdx;
        final Nuvio.Item it = trend.get(idx);
        final String key = trendKey(it);
        spotArm(restart);
        if (!byItself) updateSpotDots(); // else with its name
        // Update hero immediately instead of waiting on a TMDB logo HTTP round-trip
        showTrendNow(idx);
        if (n > 1) prefetchTrendLogo((idx + 1) % n);
        if (it.logo != null || trendLogos.containsKey(key)) return;
        trendLogos.put(key, null);
        final Context app = getApplicationContext();
        U.IO.execute(() -> {
            final String logo = Streaming.tmdbLogo(app, it);
            U.MAIN.post(() -> storeTrendLogo(it, key, logo));
        });
    }

    /** Prefetches TMDB wordmark logo & warms bitmap cache for the upcoming spotlight item. */
    private void prefetchTrendLogo(int idx) {
        if (idx < 0 || idx >= trend.size()) return;
        final Nuvio.Item it = trend.get(idx);
        if (it.logo != null) {
            Img.load(this, Sizes.name(it.logo), V.dp(V.still(440)), Img.Lane.AHEAD, this, null, bm -> {}); // the next title's logo, ahead
            askAboutText(it);
            return;
        }
        final String key = trendKey(it);
        if (!FilmPictures.known(it) || trendLogos.containsKey(key)) return;
        trendLogos.put(key, null);
        final Context app = getApplicationContext();
        U.IO.execute(() -> {
            final String logo = Streaming.tmdbLogo(app, it);
            U.MAIN.post(() -> storeTrendLogo(it, key, logo));
        });
    }

    private void showTrendNow(int idx) {
        if (idx >= trend.size()) return;
        Nuvio.Item it = trend.get(idx);
        if (offCard) {
            setHero(OFF_CARD, Tr.s(R.string.hm_off_label), Tr.s(R.string.hm_off_title), null, Tr.s(R.string.hm_off_line), 0, null, heroArt(it));
            return;
        }
        List<String> parts = new ArrayList<>();
        if (!TextUtils.isEmpty(it.episode)) {
            parts.add(it.episode); // a series you're watching (Titles from ÃƒÂ¢Ã¢â€šÂ¬Ã‚Âº Continue watching)
        } else {
            parts.add("series".equals(mediaType(it)) ? Tr.s(R.string.one_series) : Tr.s(R.string.film));
            if (!TextUtils.isEmpty(it.year)) parts.add(it.year);
            if (!TextUtils.isEmpty(it.rating)) parts.add(it.rating);
            if (!TextUtils.isEmpty(it.genre)) parts.add(it.genre);
        }
        // Classic with its four rows has no room for the bar, and Continue watching right below shows it
        setHero(trendKey(it), isPick(it) ? it.channel : !TextUtils.isEmpty(it.spot) ? it.spot : Tr.t(Streaming.SPOT_TRENDING),
                it.title, it.logo, TextUtils.join("  \u00B7  ", parts), classicFull ? 0 : it.progress(),
                classicFull ? null : it.minutesKnown() ? it.leftLine() : it.percentLine(), heroArt(it));
    }

    /**
     * A title's backdrop for Home: the better one there may be ({@link Addons#wideBackdrop}), its own when that doesn't
     * load. With text on it, TMDB's one without comes instead (1.9.3), but never while you're looking at the first. The one
     * you chose goes before both (1.10.1).
     */
    private String heroArt(Nuvio.Item it) {
        String auto = autoArt(it, lastHero == null ? null : lastHero.art), own = Img.sized(OtherPicture.of(this, it), tmdbWallSize());
        if (own == null || own.equals(auto)) return auto;
        if (!TextUtils.isEmpty(auto)) backdropFallback.put(own, auto);
        return own;
    }

    /** Vesper's own choice; {@code up}: the one you're looking at. */
    private String autoArt(Nuvio.Item it, String up) {
        String art = Img.sized(it.art(), tmdbWallSize());
        String wide = Img.sized(Addons.wideBackdrop(it), tmdbWallSize());
        if (wide != null && !wide.equals(art)) {
            if (!TextUtils.isEmpty(art)) backdropFallback.put(wide, art);
            art = wide;
        }
        String clean = Img.sized(FilmPictures.clean(it, art), tmdbWallSize());
        if (clean == null || art.equals(up)) return art;
        backdropFallback.put(clean, art);
        return clean;
    }

    // ================================================================== another picture (1.10.1)

    /** While you choose a picture for the film; null: you're not. Then Home shows only the picture and the film's name. */
    private PictureChooser chooser;
    private ChooserView chooserView;
    /** The title that came under it meanwhile. */
    private HeroState afterChoosing;

    /** "Another picture": TMDB's of this film are looked up, and you choose. Did you go on meanwhile, then it doesn't come up. */
    /** Goes up when Another picture is asked for, and when Home is pressed or left meanwhile: then the answer comes too late. */
    private int picturesAsked;

    private void otherPictures(final Nuvio.Item it) {
        final int asked = inputVersion, token = heroToken, ask = ++picturesAsked;
        final Context app = getApplicationContext();
        disarmTrend(); // the Spotlight waits for the answer
        U.IO.execute(() -> {
            final String[] path = {null};
            final List<FilmPictures.Backdrop> all = Streaming.pictures(app, it, path);
            // its IMDb number too: that's the only one an add-on's list has for it
            final String own = Addons.imdbOf(it.imdbId);
            final String imdb = own != null || path[0] == null ? own : Addons.imdbOf(Streaming.imdbNumber(app, Streaming.tmdbKey(app), path[0]));
            U.MAIN.post(() -> {
                if (!resumed || isDestroyed()) return;
                spotArm(true);
                // another title came up meanwhile, or another person: the names and the pictures wouldn't belong together
                if (ask != picturesAsked || asked != inputVersion || token != heroToken || pendingHeroKey != null || heroKey == null || spotCovered() || wallpaperMode()) return;
                if (all == null) {
                    Say.show(this, Tr.s(R.string.sv_load_failed, it.title), Toast.LENGTH_LONG);
                    return;
                }
                final String auto = autoArt(it, null);
                final String kept = OtherPicture.file(prefs.getString(OtherPicture.P, ""), path[0], imdb);
                final List<String> choices = OtherPicture.choices(FilmPictures.fitting(all), auto, kept);
                if (choices.size() < 2 || TextUtils.isEmpty(auto)) {
                    Say.show(this, Tr.s(R.string.op_none), Toast.LENGTH_SHORT);
                    return;
                }
                choosePicture(it, path[0], imdb, choices, kept == null ? 0 : choices.lastIndexOf(Streaming.Art.backdrop(kept)));
            });
        });
    }

    private void choosePicture(final Nuvio.Item it, final String path, final String imdb, List<String> pictures, int from) {
        final String was = lastArt;
        final Nuvio.Item wasOf = lastArtTitle;
        disarmTrend();
        Say.hush(this);
        final ChooserView view = new ChooserView(this, heroLogo.getVisibility() == View.VISIBLE ? heroLogo : heroTitle, root);
        chooserView = view;
        root.addView(view, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        final boolean up = !artComing && lastArt != null && lastArt.equals(Img.sized(pictures.get(from), tmdbWallSize())) && lastArt.equals(cameArt);
        chooser = new PictureChooser(new PictureChooser.House() {
            @Override public void show(String address, boolean own, java.util.function.Consumer<Boolean> came) {
                pictureNow(it, Img.sized(address, tmdbWallSize()), own, came);
            }
            @Override public void where(int at, int all) { view.where(at, all); }
            @Override public void ahead(String address) {
                String art = Img.sized(address, tmdbWallSize());
                if (U.lowRam(HomeActivity.this)) Img.toDisk(HomeActivity.this, art);
                else Img.load(HomeActivity.this, art, WALL_W, Img.Lane.AHEAD, HomeActivity.this, null, bm -> {});
            }
            @Override public void keep(String address) {
                OtherPicture.keep(HomeActivity.this, path, imdb, FilmPictures.tmdbFile(address));
                chosen();
            }
            @Override public void asItWas() {
                pictureTurn++; // one still on its way doesn't come up after all
                boolean other = was != null && (artComing || !was.equals(lastArt));
                if (other) { // first: also what comes back when Home is left now, or changes its colours
                    lastArt = was;
                    lastArtTitle = wasOf;
                }
                chosen();
                if (other && was.equals(lastArt)) pictureNow(wasOf, was, true, came -> {});
            }
        }, pictures, from, up);
        view.setOnClickListener(v -> { // a pointer's click is its OK
            if (chooser != null) chooser.key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0, SystemClock.uptimeMillis());
        });
        ui.animate().cancel();
        ui.animate().alpha(0f).setDuration(chooserMs()).withLayer().start();
        topScrim.animate().cancel();
        topScrim.animate().alpha(0f).setDuration(chooserMs()).start();
    }

    private int chooserMs() { return reducedMotion ? 0 : ChooserView.FADE_MS; }

    /** Done choosing: Home comes back, the highlight where it was. */
    private void chosen() {
        chooser = null;
        lastHero = lastHero == null ? null : new HeroState(lastHero.key, lastHero.label, lastHero.title, lastHero.logoUrl, lastHero.line, lastHero.progress, lastHero.remaining, lastArt);
        final ChooserView view = chooserView;
        chooserView = null;
        view.setOnClickListener(null);
        view.animate().alpha(0f).setDuration(chooserMs()).withEndAction(() -> root.removeView(view)).start();
        ui.animate().cancel();
        ui.animate().alpha(settingsOver ? 0f : 1f).setDuration(chooserMs()).withLayer().start();
        topScrim.animate().cancel();
        topScrim.animate().alpha(tone.top).setDuration(chooserMs()).start();
        spotArm(true);
        HeroState next = afterChoosing;
        afterChoosing = null;
        if (next == null) return;
        boolean same = next.key != null && lastHero != null && next.key.equals(lastHero.key); // with the picture it has now
        setHeroNow(next.key, next.label, next.title, next.logoUrl, next.line, next.progress, next.remaining, same ? lastHero.art : next.art, false);
    }

    /** Goes up with every picture you look at in Another picture, and when you leave it with Back. */
    private int pictureTurn;

    /** A picture behind Home at once, with the colours and the shade that go with it; {@code came} hears whether it could be had. */
    private void pictureNow(final Nuvio.Item title, final String art, boolean orInstead, final java.util.function.Consumer<Boolean> came) {
        final int token = heroToken, turn = ++pictureTurn;
        final boolean colours = prefs.getBoolean("art_colours", true);
        artComing = true;
        backdropPictures(art, orInstead ? insteadOf(backdropFallback, art) : new ArrayList<>(), true, new BackdropSource<Bitmap>() {
            private String from;
            @Override public void load(String url, boolean download, java.util.function.Consumer<Bitmap> done) {
                Img.load(HomeActivity.this, url, WALL_W, Img.Lane.HERO, HomeActivity.this, backdropSlot, download, bm -> {
                    if (token != heroToken || turn != pictureTurn) return;
                    from = url;
                    done.accept(bm);
                });
            }
            @Override public void show(Bitmap bm) {
                final String got = from;
                U.ART.execute(() -> postBackdrop(bm, art, title, token, turn, got, colours, false, reducedMotion ? 1 : 300, () -> came.accept(true)));
            }
            @Override public void none() {
                artComing = false;
                came.accept(false);
            }
        }, found -> {});
    }

    private String trendLogo(Object key) {
        Nuvio.Item item = findTrendItem(key);
        return item == null ? null : item.logo;
    }

    private void rememberTrendLogo(String key, String logo) {
        if (logo == null) return;
        for (Nuvio.Item item : trend) if (trendKey(item).equals(key)) item.logo = logo;
        if (displayedTrendItem != null && trendKey(displayedTrendItem).equals(key)) displayedTrendItem.logo = logo;
        if (key.equals(displayedHeroKey) && key.equals(heroKey)) loadHeroLogo(logo);
    }

    // ================================================================== ambient

    private void buildAmbientOverlay() {
        ambientOverlay = U.col(this);
        ambientOverlay.setGravity(Gravity.END);
        // The song that's playing, over the clock (1.9.0): it moves with the clock, so it never stays in one place
        ambientSong = V.text(this, "", 13, 500, U.alpha(V.TEXT, 0.85f));
        ambientSong.setSingleLine(true);
        ambientSong.setEllipsize(TextUtils.TruncateAt.END);
        // at most the corner the light-picture fade measures (Tone.AMBIENT_SONG_W): a long title ends in ÃƒÂ¢Ã¢â€šÂ¬Ã‚Â¦ there
        ambientSong.setMaxWidth(Math.min(V.dp(SONG_MAX), Math.round(U.W * Tone.AMBIENT_SONG_W)));
        ambientSong.setShadowLayer(V.dpf(10), 0, V.dpf(1.5f), 0xB3000000);
        ambientSong.setVisibility(View.GONE);
        ambientOverlay.addView(ambientSong, lp(U.WRAP, U.WRAP, 0, 0, 0, 2));
        ambientClock = V.text(this, "", 38, 300, V.TEXT);
        ambientClock.setLetterSpacing(0.01f);
        ambientClock.setFontFeatureSettings(V.SAME_DIGITS);
        ambientClock.setShadowLayer(V.dpf(14), 0, V.dpf(2), 0xB3000000);
        // Its own width (1.9.0): added bare, the clock was as wide as the date (and weather) below it, and a time wider
        // than those wrapped its last digit onto a second line that was cut off: "09:4" at 09:40 beside "Friday, 18 December".
        ambientOverlay.addView(ambientClock, U.llp(U.WRAP, U.WRAP));

        LinearLayout aw = U.row(this);
        aw.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        ambientWeatherIcon = new WeatherGlyph(this);
        ambientWeatherIcon.setVisibility(View.GONE);
        aw.addView(ambientWeatherIcon, lp(V.dp(18), V.dp(18), 0, 0, 6, 0));
        ambientWeatherText = V.text(this, "", 13, 500, U.alpha(V.TEXT, 0.85f));
        ambientWeatherText.setShadowLayer(V.dpf(10), 0, V.dpf(1.5f), 0xB3000000);
        aw.addView(ambientWeatherText);
        ambientOverlay.addView(aw, lp(U.WRAP, U.WRAP, 0, 4, 0, 0));

        ambientDate = V.text(this, "", 11, 500, U.alpha(V.TEXT, 0.65f));
        ambientDate.setShadowLayer(V.dpf(10), 0, V.dpf(1.5f), 0xB3000000);
        ambientOverlay.addView(ambientDate, lp(U.WRAP, U.WRAP, 0, 4, 0, 0));

        // Under the clock and the film's name, over the picture and its shade: dark only where a light picture needs it (1.9.0)
        ambientFade = new AmbientFade(this, root, root.getChildCount(), U.W, U.H);

        FrameLayout.LayoutParams alp = U.flp(U.WRAP, U.WRAP, Gravity.BOTTOM | Gravity.END);
        alp.leftMargin = alp.rightMargin = V.px(EDGE);
        alp.bottomMargin = V.dp(38);
        ambientOverlay.setAlpha(0f);
        ambientOverlay.setVisibility(View.GONE);

        ambientCredit = new AmbientTitle(this, root, EDGE, this);
        // over the picture and the film's name, under the clock (1.9.4); the picture behind it stands still meanwhile
        ambientCover = new AmbientCover(this, root, up -> {
            showSong();
            standClock();
            if (wall == null) return;
            if (up) wall.pause();
            else if (started) wall.resume();
        });
        root.addView(ambientOverlay, alp);
    }

    /** The album cover is what Ambient shows now. */
    private boolean coverUp() {
        return ambientCover != null && ambientCover.up();
    }

    private final Runnable ambientShiftTick = new Runnable() {
        @Override public void run() {
            if (!ambient || ambientOverlay == null) return;
            ambientShiftStep = (ambientShiftStep + 1) % 6;
            if (rest != null) {
                rest.move(ambientShiftStep);
                U.MAIN.postDelayed(this, 60000);
                return;
            }
            if (Rest.WATCH.tick(prefs.getInt(U.P_AMBIENT_REST, Rest.NEVER), SystemClock.elapsedRealtime(), System.currentTimeMillis(),
                    Calendar.getInstance().get(Calendar.HOUR_OF_DAY), Rest.sound(HomeActivity.this))) {
                rest(Rest.FADE_MS);
                U.MAIN.postDelayed(this, 60000);
                return;
            }
            float dx = (ambientShiftStep % 3 - 1) * V.dpf(14);
            float dy = (ambientShiftStep / 3 == 0 ? 0 : -1) * V.dpf(12);
            ambientOverlay.animate().translationX(dx).translationY(dy).setDuration(1800).start();
            if (ambientCredit != null) ambientCredit.nudge(ambientShiftStep);
            if (ambientCover != null) ambientCover.nudge(ambientShiftStep);
            updateClock();
            U.MAIN.postDelayed(this, 60000);
        }
    };

    /** Ambient went to rest (1.10.1): black, with only a small clock. Null: it didn't. */
    private Rest rest;

    /** Nothing is asked for or drawn any more but the clock; {@link #exitAmbient} brings it all back. */
    private void rest(int fadeMs) {
        ambientArtToken++;
        ambientTurn++;
        ambientPictures.stop();
        U.MAIN.removeCallbacks(ambientArtTick);
        rest = new Rest(this, root, ambientShiftStep, reducedMotion, fadeMs, () -> U.MAIN.post(() -> {
            if (rest == null) return;
            ambientArtShown = false; // Home's own picture comes back with all the others
            if (ambientCredit != null) ambientCredit.hide(0);
            if (ambientOverlay != null) ambientOverlay.setVisibility(View.GONE); // nothing is drawn under the black
            releasePictures();
        }));
        if (ambientCover != null) ambientCover.stop(reducedMotion ? 0 : fadeMs); // music from a phone doesn't light it up again
    }

    private void enterAmbient() {
        if (ambient) return;
        // The Control Center lies over everything on Home: it closes, or it would stay over the screensaver.
        if (controlCenter != null && controlCenter.isOpen()) controlCenter.hide();
        stopLivePreview();
        ambient = ambientUp = true;
        Glass.stop();
        updateAtmospherePause();
        Say.hush(this);
        ui.animate().cancel();
        ui.animate().alpha(0f).setDuration(900).withLayer().start();
        shade.animate().alpha(Ambient.SHADE).setDuration(900).start();
        shade.dark(shadeDark(), 900);
        if (heroScrim != null) { heroScrim.animate().cancel(); heroScrim.animate().alpha(0f).setDuration(900).start(); }
        if (topScrim != null) { topScrim.animate().cancel(); topScrim.animate().alpha(0f).setDuration(900).start(); }
        ambientPlace = Calm.LOW;
        clockSide(false);
        fadeFor(wall != null ? wall.current() : null, 900); // the picture already up gets its fade and its name too, as Ambient comes in
        if (ambientOverlay != null && prefs.getBoolean(U.P_AMBIENT_CLOCK, true)) {
            updateClock();
            ambientOverlay.setVisibility(View.VISIBLE);
            ambientOverlay.animate().cancel();
            ambientOverlay.setAlpha(0f); // still on its way out, when you're back at once
            clockWaits = true;
            U.MAIN.postDelayed(clockComes, 600);
        }
        U.MAIN.removeCallbacks(ambientShiftTick);
        U.MAIN.postDelayed(ambientShiftTick, 60000); // also without the clock: the film's name moves too (1.9.2)
        if (ambientCover != null && prefs.getBoolean(U.P_AMBIENT_COVER, false)) ambientCover.start();
        if (wall != null && prefs.getBoolean(U.P_AMBIENT_ART, true)) {
            seenFilms = new Ambient.Trail<>(); // from the picture that's up already
            seenPhotos = new Ambient.Trail<>();
            seenFrom = wallTitle;
            seenFilms.add(onWall(), 1);
            if (wpActive) seenPhotos.add(wpShownId, 1);
            ambientArtToken++;
            U.MAIN.removeCallbacks(ambientArtTick);
            U.MAIN.postDelayed(ambientArtTick, AMBIENT_ART_MS);
        }
        behindFolder++;
        Rest.WATCH.begin(this, SystemClock.elapsedRealtime());
        if (Rest.WATCH.resting()) rest(0);
    }

    /**
     * The title whose picture is up now; null for your own wallpapers, a service or Live TV. Only {@link #showOnWall}
     * sets it, with the picture: one that doesn't load leaves the picture before it up, and that one's title.
     * In Ambient its name is in the corner and OK opens it.
     */
    private Nuvio.Item wallTitle;
    /** And its address when it's the one Home asked for; null: not known. */
    private String wallArt;
    /** The shelf card last shown in the hero, and its key there. */
    private Nuvio.Item cardItem;
    private String cardKey;
    /** Home is the screen in front, or when it stopped being that (uptime): for the screensaver's OK. */
    static volatile boolean inFront;
    /** Home shows Ambient: no buttons (the sleep timer's last minute has the corner then). */
    static volatile boolean ambientUp;
    static volatile long leftFrontAt;

    /** This Home, for the screensaver that starts over it. */
    private static java.lang.ref.WeakReference<HomeActivity> latest;

    /** Home is still there, behind what's in front: it comes at once. */
    static boolean ready() {
        HomeActivity h = latest == null ? null : latest.get();
        return h != null && !h.isDestroyed() && !h.isFinishing();
    }

    /**
     * What the screensaver goes on with when it starts over Home: the picture that's up, its title, and Home as it looks now,
     * to fade away over it. Null: it started over another app, or Home has no picture up, or rests.
     */
    static AmbientDream.From handOver(long now) {
        HomeActivity h = latest == null ? null : latest.get();
        if (h == null || h.isDestroyed() || h.rest != null || h.wall == null || h.wall.current() == null || !Ambient.overHome(inFront, leftFrontAt, now)) return null;
        return new AmbientDream.From(h.wall, h.onWall(), h.wpActive ? h.wpShownId : null, h.coverUp(), h.ambient ? h.ambientPlace : -1,
                h.started ? h.look() : null); // stopped already: its Ambient was put away, so its buttons would come up
    }

    /** The film whose picture is up, and which one; null for none. */
    private Seen onWall() {
        return wallTitle == null ? null : new Seen(wallTitle, wallArt != null ? wallArt : Img.sized(SpotSource.picture(wallTitle), tmdbWallSize()));
    }

    /** How long the screensaver may wait for it; later, the picture alone goes on. */
    private static final int LOOK_MS = 200;

    /**
     * Home as the TV shows it now, buttons and all; null when that can't be had in a moment. Off the screen itself: drawn a
     * second time, every round corner would come out square.
     */
    private Bitmap look() {
        try {
            int w = root.getWidth(), h = root.getHeight();
            if (w <= 0 || h <= 0) return null;
            float s = Math.min(1f, 1920f / w);
            final Bitmap b = Bitmap.createBitmap(Math.round(w * s), Math.round(h * s), Bitmap.Config.ARGB_8888);
            final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
            final boolean[] ok = {false};
            android.os.HandlerThread other = new android.os.HandlerThread("look"); // this one waits
            other.start();
            try {
                android.view.PixelCopy.request(getWindow(), b, result -> {
                    ok[0] = result == android.view.PixelCopy.SUCCESS;
                    done.countDown();
                }, new android.os.Handler(other.getLooper()));
                return done.await(LOOK_MS, java.util.concurrent.TimeUnit.MILLISECONDS) && ok[0] ? b : null;
            } finally {
                other.quitSafely();
            }
        } catch (Throwable t) { // short of memory: the picture alone goes on
            return null;
        }
    }

    /** The title a hero is about: the spotlight's or a shelf card's. Null for a service, Live TV and the greeting. */
    Nuvio.Item titleOf(Object key) {
        if (isTrendKey(key)) return findTrendItem(key);
        return key != null && key.equals(cardKey) ? cardItem : null;
    }

    /**
     * Puts a picture up, with the title it belongs to (null: none). Every picture behind Home goes through here. In
     * Ambient it's measured first, then the picture and its corners' fade start together (1.9.0); a newer picture, or
     * Ambient ending, drops it.
     */
    void showOnWall(Bitmap picture, int fadeMs, Nuvio.Item title) {
        showOnWall(picture, fadeMs, title, null, 0);
    }

    /**
     * {@code up}: run once the picture is really up (a film's turn in Ambient counts only then). {@code turn}: the
     * Ambient turn it belongs to (0: none); once a newer turn began it's dropped, measured or not.
     */
    private void showOnWall(final Bitmap picture, final int fadeMs, final Nuvio.Item title, final Runnable up, final int turn) {
        if (!ambient || ambientFade == null || picture == null) {
            putOnWall(picture, fadeMs, title, null);
            if (up != null) up.run();
            return;
        }
        final int seq = ++ambientFadeSeq;
        U.ART.execute(() -> {
            if (seq != ambientFadeSeq || (turn != 0 && turn != ambientTurn)) return; // a newer one came: not measured
            final Calm need = AmbientFade.measure(picture, U.W, U.H);
            U.MAIN.post(() -> {
                if (!ambient || seq != ambientFadeSeq || (turn != 0 && turn != ambientTurn) || wall == null) return;
                putOnWall(picture, fadeMs, title, need);
                if (up != null) up.run();
            });
        });
    }

    /** {@code need}: Ambient's corners' fade for it (null outside Ambient), with the picture's own fade (HeroWall's 700 ms when none is asked). */
    private void putOnWall(Bitmap picture, int fadeMs, Nuvio.Item title, Calm need) {
        wall.show(picture, fadeMs);
        if (detailsSheet != null) detailsSheet.homeShows();
        wallTitle = title;
        wallArt = title != null && title == lastArtTitle ? cameArt : null;
        if (ambient) {
            if (need == null) need = Calm.NONE;
            showCredit(600, need);
            if (ambientFade != null) ambientFade.show(need, fadeMs > 0 ? fadeMs : 700);
        }
    }

    /**
     * Ambient's corners get the fade this picture needs (1.9.0) and its name comes up, measured on the picture worker, then with
     * the picture's own fade. Dropped if another picture took over meanwhile, or Ambient ended.
     */
    private void fadeFor(final Bitmap picture, final int ms) {
        if (ambientFade == null) return;
        final int seq = ++ambientFadeSeq;
        if (picture == null) { showCredit(ms, Calm.NONE); ambientFade.hide(ms); return; }
        U.ART.execute(() -> {
            if (seq != ambientFadeSeq) return; // a newer picture came: not measured
            final Calm need = AmbientFade.measure(picture, U.W, U.H);
            U.MAIN.post(() -> {
                if (!ambient || seq != ambientFadeSeq || wall == null || ambientFade == null) return;
                Calm look = wall.current() == picture ? need : Calm.NONE;
                showCredit(ms, look);
                ambientFade.show(look, ms);
            });
        });
    }

    /** Ambient's corners: the name of the title whose picture is up, if it has one, and the clock, each where this picture is calm. */
    private void showCredit(int fadeMs, Calm look) {
        if (ambientCredit == null || ambientFade == null) return;
        boolean name = !AmbientTitle.line(wallTitle).isEmpty();
        ambientPlace = look.place(prefs.getBoolean(U.P_AMBIENT_CLOCK, true), name, name && ambientCredit.turn() ? Calm.HIGH : Calm.LOW);
        ambientCredit.show(wallTitle, fadeMs, Calm.nameOnTop(ambientPlace));
        ambientFade.stands(ambientPlace, name);
        standClock();
    }

    /** The clock goes to its side: out, over and in when it's to be seen. An album cover leaves it at the right. */
    private void standClock() {
        final boolean left = Calm.clockLeft(ambientPlace) && !coverUp();
        if (clockWaits) {
            clockSide(left);
            clockComes.run();
            return;
        }
        if (ambientOverlay == null || left == clockLeft) return;
        if (ambientOverlay.getVisibility() != View.VISIBLE || ambientOverlay.getAlpha() < 0.15f) {
            clockSide(left);
            return;
        }
        ambientOverlay.animate().alpha(0f).setDuration(300).withEndAction(() -> {
            clockSide(Calm.clockLeft(ambientPlace) && !coverUp());
            if (ambient) ambientOverlay.animate().alpha(0.80f).setDuration(600).withEndAction(null).start();
        }).start();
    }

    /** As Ambient comes in, the clock waits a moment until its side is known. */
    private boolean clockWaits;
    private final Runnable clockComes = () -> {
        U.MAIN.removeCallbacks(this.clockComes);
        if (clockWaits && ambient) ambientOverlay.animate().alpha(0.80f).setDuration(900).withEndAction(null).start();
        clockWaits = false;
    };

    private void clockSide(boolean left) {
        clockLeft = left;
        if (ambientOverlay == null) return;
        int side = left ? Gravity.START : Gravity.END;
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) ambientOverlay.getLayoutParams();
        p.gravity = Gravity.BOTTOM | side;
        ambientOverlay.setLayoutParams(p);
        ambientOverlay.setGravity(side);
    }

    private void openFromAmbient(Nuvio.Item it) {
        Nuvio.Item cwMatch = findInContinue(it);
        openDetails(cwMatch != null ? cwMatch : it);
    }

    /** OK in the TV's screensaver (Vesper's Ambient) over Home: the title it showed opens here, once Home is back. */
    private final Runnable ambientPick = () -> {
        if (!resumed || !hasWindowFocus() || isFinishing() || isDestroyed()) return; // not back yet: the focus tells
        Nuvio.Item it = AmbientDream.PICK.take(SystemClock.uptimeMillis());
        if (it == null || wakeAt != 0 || settingsOver || sheetOpen()) return; // something of yours is open: it stays
        if (ambient) exitAmbient(true);
        openFromAmbient(it);
    };

    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) U.MAIN.post(ambientPick);
        if (has && (!whatsNewChecked || WhatsNew.wanted)) askWhatsNew(); // it waits for Home to have the keys (1.9.1)
        if (has) spotArm(true); // back from a panel over Home (Settings, the TV's own): a fresh countdown (1.9.0)
        else okHeld = dpadDown = false;
        if (!has) pressDip(false); // the dip comes back up with it (1.9.1)
        if (!has) pressed = null;
    }

    // Art-Frame Ambient Mode: rotates high-res cinema backdrops smoothly every 60 seconds
    // (never blank streaming service banners). Restores the focused item's backdrop on wake.
    private static final long AMBIENT_ART_MS = 60000;
    private static final int AMBIENT_FADE_MS = 2500;
    /** Quicker when you asked for it, with Left or Right. */
    private static final int AMBIENT_STEP_MS = 700;
    /** What Ambient showed since it came up, for Left; and which way you asked for (0: the minute's own turn). */
    private Ambient.Trail<Seen> seenFilms = new Ambient.Trail<>();
    private Ambient.Trail<String> seenPhotos = new Ambient.Trail<>();
    /** The title that was up when Ambient came: from Continue watching, say, so not one of the Spotlight's. */
    private Nuvio.Item seenFrom;
    private int ambientBy;

    /** A film that was up in Ambient, and which of its pictures. */
    static final class Seen {
        final Nuvio.Item it;
        final String picture;

        Seen(Nuvio.Item it, String picture) {
            this.it = it;
            this.picture = picture;
        }
    }


    /** Whether there's another picture to turn to: else Left and Right bring Home back, as every button. */
    private boolean ambientTurns() {
        return wall != null && rest == null && prefs.getBoolean(U.P_AMBIENT_ART, true) && !coverUp() && (wallpaperMode() ? wallpapers.size() : trend.size()) > 1;
    }

    /** Left ({@code by} -1): the picture before; Right (1): the next one. From there on it's a minute again. */
    private void ambientStep(int by) {
        ambientBy = by;
        U.MAIN.removeCallbacks(ambientArtTick);
        ambientArtTick.run();
    }

    /** The backdrop last asked for, and its title: put back when Home returns or Ambient ends. */
    private String lastArt;
    /** And the one that came: itself, or what stood in for it. */
    private String cameArt;
    /** A backdrop or wallpaper was asked for and hasn't come or turned out missing yet (the welcome waits a moment for it). */
    private boolean artComing;
    private Nuvio.Item lastArtTitle;
    /** A backdrop that may not exist (Addons.wideBackdrop), and the picture to show instead: read on picture threads. */
    private final Map<String, String> backdropFallback = java.util.Collections.synchronizedMap(
            new LinkedHashMap<String, String>(16, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, String> e) { return size() > 48; }
            });
    private boolean ambientArtShown;
    private int ambientArtToken;
    private final List<Nuvio.Item> ambientArt = new ArrayList<>();
    /** Each film's pictures in Ambient: the normal one, then its alternate (1.9.0); one target, so only the newest lands. */
    private final FilmPictures ambientPictures = new FilmPictures();
    private final Object ambientSlot = new Object();

    private final Runnable ambientArtTick = new Runnable() {
        @Override public void run() {
            if (!ambient || wall == null) return;
            if (coverUp()) { // no new picture behind the album cover (1.9.4)
                U.MAIN.postDelayed(this, AMBIENT_ART_MS);
                return;
            }
            final int turn = ++ambientTurn; // the one before, still being measured, is dropped now
            final int by = ambientBy < 0 ? -1 : 1, fade = ambientBy == 0 ? AMBIENT_FADE_MS : AMBIENT_STEP_MS;
            ambientBy = 0;
            if (wallpaperMode()) {
                // Art-Frame with your own pictures: the next wallpaper, no film credit
                if (wallpapers.size() > 1) {
                    seenPhotos.keep(wallpapers::contains);
                    final String was = seenPhotos.go(by), id = was != null ? was : Wallpapers.next(wallpapers, wpShownId, wpRandom);
                    final int token = ambientArtToken;
                    Img.load(HomeActivity.this, Wallpapers.uri(HomeActivity.this, id), WALL_W, Img.Lane.HERO, HomeActivity.this, null, bm -> {
                        if (!ambient || token != ambientArtToken || turn != ambientTurn || bm == null || wall == null || !wallpaperMode()) return;
                        ambientArtShown = true; // from here on, not once it's measured: Home's own, landing just then, would push it out
                        showOnWall(bm, fade, null, () -> {
                            if (was == null) seenPhotos.add(id, by);
                            wpShownId = id;
                            wpShownAt = System.currentTimeMillis();
                            wpActive = true;
                        }, turn);
                    });
                }
                U.MAIN.postDelayed(this, AMBIENT_ART_MS);
                return;
            }
            ambientArt.retainAll(trend); // only titles Home has now: a profile switch or a new batch drops the rest
            seenFilms.keep(s -> s.it == seenFrom || trend.contains(s.it));
            final Seen was = seenFilms.go(by);
            if (ambientArt.isEmpty()) {
                for (Nuvio.Item it : trend) if (SpotSource.picture(it) != null) ambientArt.add(it);
                java.util.Collections.shuffle(ambientArt);
            }
            if (was == null && ambientArt.isEmpty()) return;
            if (was == null && ambientArt.size() > 1 && ambientArt.get(0) == wallTitle) ambientArt.add(ambientArt.remove(0)); // it's up now
            final Nuvio.Item next = was != null ? was.it : ambientArt.remove(0);
            final int token = ambientArtToken;
            // its normal picture; when it comes around again, its clean alternate if it has one (1.9.0)
            ambientPictures.load(HomeActivity.this, next, SpotSource.picture(next), tmdbWallSize(), WALL_W, HomeActivity.this, ambientSlot, was == null ? null : was.picture, bm -> {
                if (!ambient || token != ambientArtToken || turn != ambientTurn || bm == null || wall == null) return;
                final Seen now = new Seen(next, ambientPictures.came());
                ambientArtShown = true; // as above
                showOnWall(bm, fade, next, () -> {
                    if (was == null) {
                        seenFilms.add(now, by);
                        ambientPictures.shown(next);
                    }
                }, turn);
            });
            U.MAIN.postDelayed(this, AMBIENT_ART_MS);
        }
    };

    private void stopAmbientArt() {
        ambientArtToken++; // a picture of Ambient's still on its way is dropped
        ambientTurn++; // and one still being measured
        ambientPictures.stop(); // and a normal picture waiting to stand in for a late alternate
        U.MAIN.removeCallbacks(ambientArtTick);
        int back = afterAmbient(ambientArtShown, wallpaperMode(), liveHeroUp(), lastArt != null && wall != null);
        ambientArtShown = false;
        if (back == BACK_WALLPAPER) {
            showWallpaper(false); // the one the Art-Frame ended on (it's on screen already) sets the colours
        } else if (back == BACK_LIVE) {
            showLiveBackdrop(); // Live TV's own picture, not the last film's (1.9.0)
        } else if (back == BACK_FILM) {
            filmAgain(false);
        }
    }

    /** What goes back behind Home when Ambient ends. */
    static final int BACK_NOTHING = 0, BACK_WALLPAPER = 1, BACK_LIVE = 2, BACK_FILM = 3;

    /**
     * What goes back behind Home when Ambient ends, if Ambient changed the picture ({@code changed}): your wallpaper,
     * Live TV's own picture while the title says Live TV (1.9.0: it used to be the last film's), else the film's.
     */
    static int afterAmbient(boolean changed, boolean wallpapers, boolean live, boolean film) {
        if (!changed) return BACK_NOTHING;
        if (wallpapers) return BACK_WALLPAPER;
        if (live) return BACK_LIVE;
        return film ? BACK_FILM : BACK_NOTHING;
    }

    /** The title says Live TV, or is about to: its tile on the dock or between Classic's apps has the highlight. */
    private boolean liveHeroUp() {
        return liveHero(heroKey, pendingHeroKey);
    }

    /**
     * Whether the title is Live TV's: the one coming, while one is on its way ({@code pending}; the highlight moved
     * there), else the one shown. A Live TV title that's about to go doesn't count (1.9.0, Codex: a late picture).
     */
    static boolean liveHero(Object shown, Object pending) {
        return "svc:live".equals(pending != null ? pending : shown);
    }

    private void exitAmbient(boolean animate) {
        ambient = ambientUp = false;
        HomeButtonService.clearCorner();
        Rest.WATCH.end(this, SystemClock.elapsedRealtime(), animate); // without a button the screensaver goes on with it
        stopAmbientArt();
        if (rest != null) {
            Rest was = rest;
            rest = null;
            was.go(root, animate ? 300 : 0);
            if (started) restorePictures(); // else when Home is back
        }
        if (resumed) folderAgain();
        // Ambient stopped the small live channel behind Live TV (enterAmbient): it comes back while Live TV still has the
        // highlight (1.9.0). startLivePreview checks the rest: Home in front, Vesper's own guide, something on now.
        if (liveFocusView != null && liveFocusView.hasFocus() && liveHeroUp()) queueLivePreview();
        spotArm(true); // Home is back: a fresh countdown, so the film doesn't change the moment you wake it (1.9.0)
        ambientFadeSeq++; // a measure still on its way is dropped
        if (ambientFade != null) ambientFade.hide(animate ? 300 : 0);
        updateAtmospherePause();
        U.MAIN.removeCallbacks(ambientShiftTick);
        if (ambientOverlay != null) {
            ambientOverlay.animate().cancel();
            clockWaits = false;
            U.MAIN.removeCallbacks(clockComes);
            if (animate) ambientOverlay.animate().alpha(0f).setDuration(300).withEndAction(() -> {
                if (!ambient) ambientOverlay.setVisibility(View.GONE);
            }).start();
            else { ambientOverlay.setAlpha(0f); ambientOverlay.setVisibility(View.GONE); }
        }
        if (ambientCredit != null) ambientCredit.hide(animate ? 300 : 0);
        if (ambientCover != null) ambientCover.stop(animate ? 300 : 0);
        if (started && wall != null) Glass.start();
        int d = animate ? 420 : 0;
        ui.animate().cancel();
        ui.animate().alpha(settingsOver ? 0f : 1f).setDuration(d).withLayer().start(); // still out of Settings' way
        if (shownToken == heroToken) { // its words were on their way to nothing, for Ambient
            hero.animate().cancel();
            hero.setTranslationY(0);
        }
        hero.setAlpha(1f);
        shade.animate().alpha(shadeLevel).setDuration(d).start();
        shade.dark(shadeDark(), d);
        if (heroScrim != null) heroScrim.animate().alpha(heroScrimAlpha()).setDuration(d).start();
        if (topScrim != null) topScrim.animate().alpha(tone.top).setDuration(d).start();
        if (getCurrentFocus() == null) focusDefault();
        U.MAIN.post(() -> watchAccount(animate)); // that was a button; the Home button's comes before Home is in front again
    }

    // ================================================================== top bar data

    private void updateClock() {
        if (clock == null) return;
        Date now = new Date();
        String tm = prefs.getBoolean(U.P_CLOCK_24H, true)
                ? DateFormat.format("HH:mm", now).toString()
                : DateFormat.getTimeFormat(this).format(now);
        clock.setText(tm);
        if (clockDate != null) { // "Tue 22 Dec"; other languages get Android's own form of the same (1.9.1)
            clockDate.setText(DateFormat.format(Tr.datePattern(Locale.getDefault(), "EEE d MMM", "EEEdMMM"), now));
            refitDate();
        }
        if (rest != null) rest.time();
        if (ambientClock != null) {
            ambientClock.setText(tm);
            ambientDate.setText(DateFormat.format(Tr.datePattern(Locale.getDefault(), "EEEE, d MMMM", "EEEEdMMMM"), now));
        }
    }

    /** The change is in the TV's list of channels, where a whole row of an app goes when it takes it away. */
    static boolean ofChannels(Uri uri) {
        return uri != null && uri.toString().startsWith(TvContract.Channels.CONTENT_URI.toString());
    }

    private void registerReceivers() {
        if (receiversOn) return;
        receiversOn = true;
        IntentFilter tf = new IntentFilter();
        tf.addAction(Intent.ACTION_TIME_TICK);
        tf.addAction(Intent.ACTION_TIME_CHANGED);
        tf.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(timeRx, tf);
        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(pkgRx, pf);
        registerReceiver(pkgRx, Apps.onDrive());
        // Nuvio writes its rows a few seconds after you press Home; without this they'd only show on the next visit.
        try {
            tvObserver = new android.database.ContentObserver(U.MAIN) {
                @Override public void onChange(boolean selfChange, Uri uri) {
                    if (ofChannels(uri) && !prefs.getBoolean(U.P_GAMES, false) && !StremioRow.on()) return; // only for today's games, and Stremio's row
                    onChange(selfChange);
                }
                @Override public void onChange(boolean selfChange) {
                    U.MAIN.removeCallbacks(observedNuvio);
                    U.MAIN.postDelayed(observedNuvio, 1500);
                }
            };
            getContentResolver().registerContentObserver(TvContract.WatchNextPrograms.CONTENT_URI, true, tvObserver);
            getContentResolver().registerContentObserver(TvContract.PreviewPrograms.CONTENT_URI, true, tvObserver);
            // a whole row taken away says so only there (seen on a pretend TV, 26 Dec)
            getContentResolver().registerContentObserver(TvContract.Channels.CONTENT_URI, true, tvObserver);
        } catch (Throwable t) {
            tvObserver = null;
        }
    }

    private void unregisterReceivers() {
        if (!receiversOn) return;
        receiversOn = false;
        try { unregisterReceiver(timeRx); } catch (Throwable ignored) {}
        try { unregisterReceiver(pkgRx); } catch (Throwable ignored) {}
        U.MAIN.removeCallbacks(observedNuvio);
        U.MAIN.removeCallbacks(stremioAgain);
        try { if (tvObserver != null) getContentResolver().unregisterContentObserver(tvObserver); } catch (Throwable ignored) {}
        tvObserver = null;
    }

    // ================================================================== actions

    private void openSetting(String action) {
        if (!Apps.start(this, new Intent(action))) Apps.start(this, new Intent(Settings.ACTION_SETTINGS));
    }

    private void openHdmi() {
        openHdmi(false);
    }

    /** {@code held}: a held OK (1.9.1), which opens the input last picked in the menu below while it's still offered. */
    private void openHdmi(boolean held) {
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.setComponent(new ComponentName("com.xgimi.xhplayer", "com.xgimi.xhplayer.InputActivity"));
        if (Apps.start(this, i)) return;
        final List<String> ids = new ArrayList<>(), parents = new ArrayList<>(), names = new ArrayList<>();
        try {
            TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
            if (tim != null) for (TvInputInfo info : tim.getTvInputList()) {
                if (!info.isPassthroughInput() || info.getType() != TvInputInfo.TYPE_HDMI || info.isHidden(this)) continue;
                CharSequence custom = info.loadCustomLabel(this), label = info.loadLabel(this);
                ids.add(info.getId());
                parents.add(info.getParentId());
                names.add(!TextUtils.isEmpty(custom) ? custom.toString() : label == null ? "" : label.toString());
            }
        } catch (Throwable ignored) {}
        final List<Integer> pick = hdmiChoices(ids, parents, names);
        if (!pick.isEmpty() && makersHdmi(ids.get(pick.get(0)))) return;
        int last = held ? Holds.heldInput(ids, pick, prefs.getString(U.P_HDMI_LAST, null)) : -1;
        if (last >= 0) {
            openHdmiInput(ids.get(last));
            return;
        }
        if (pick.size() == 1) {
            openHdmiInput(ids.get(pick.get(0)));
        } else if (pick.size() > 1) {
            // a TV with more than one: Android's own order can start anywhere (HDMI 4), so the viewer picks
            String[] opts = new String[pick.size()];
            for (int n = 0; n < opts.length; n++) {
                String name = names.get(pick.get(n));
                opts[n] = TextUtils.isEmpty(name) ? Tr.s(R.string.hm_hdmi_n, n + 1) : name;
            }
            glassMenu.show(Tr.s(R.string.hm_hdmi_title), opts, which -> {
                String id = ids.get(pick.get(which));
                prefs.edit().putString(U.P_HDMI_LAST, id).apply(); // for a held OK next time (1.9.1): this TV's, not a setting
                openHdmiInput(id);
            });
        } else {
            noHdmi(); // the button is there, and Android hides every input
        }
    }

    /**
     * HDMI apps of makers whose TV has inputs, but nothing that takes Android's request for one (1.10.1): projectors sold as
     * HY300 and HY320. The names come from what others found on theirs; not tried on a real one. They open HDMI 1.
     */
    private static final String[] HDMI_APPS = {
            "com.softwinner.awlivetv/.MainActivity", "com.softwinner.awsource/.MainActivity", "com.hisilicon.tvsetting/.main.QuickSourceActivity"};

    /** Whether the maker's own app opened HDMI: only where nothing else would. */
    private boolean makersHdmi(String id) {
        try {
            if (new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id)).resolveActivity(getPackageManager()) != null) return false;
        } catch (Throwable unsure) {
            return false;
        }
        return makersHdmi();
    }

    private boolean makersHdmi() {
        if (SettingsActivity.isFireTv(Build.MANUFACTURER, getPackageManager().hasSystemFeature("amazon.hardware.fire_tv"))) return false;
        for (String app : HDMI_APPS) if (Apps.start(this, new Intent(Intent.ACTION_MAIN).setComponent(ComponentName.unflattenFromString(app)))) return true;
        return false;
    }

    /** Android's own way gave nothing: the maker's app after all, or a word that it didn't work. */
    private void noHdmi() {
        if (!makersHdmi()) Say.show(this, Tr.s(R.string.hm_hdmi_failed), Toast.LENGTH_SHORT);
    }

    private void openHdmiInput(String id) {
        if (SettingsActivity.isFireTv(Build.MANUFACTURER, getPackageManager().hasSystemFeature("amazon.hardware.fire_tv"))) {
            openAmazonInput(id);
        } else if (!Apps.start(this, new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id)))) {
            noHdmi(); // something takes the request, and then doesn't open
        }
    }

    /** On a Fire TV (1.10.1): Amazon's own switch; when it can't, or Home is still there a moment later, Amazon's list of inputs. */
    private void openAmazonInput(String id) {
        U.MAIN.removeCallbacks(amazonInputs);
        int number = FireHome.inputNumber(portName(id));
        if (number > 0 && switchInput(number)) U.MAIN.postDelayed(amazonInputs, FireHome.SWITCH_MS); // onPause, a key and Home call it off
        else amazonInputs.run();
    }

    private final Runnable amazonInputs = () -> {
        FireHome.opening(FireHome.INPUTS, SystemClock.uptimeMillis());
        if (!Apps.start(this, new Intent().setClassName(FireHome.INPUTS, FireHome.CHOOSER))) {
            Say.show(this, Tr.s(R.string.hm_hdmi_failed), Toast.LENGTH_SHORT);
        }
    };

    /** The TV's own name for the port of input {@code id} (not the one you gave it: Amazon goes by the TV's); null: none. */
    private String portName(String id) {
        try {
            TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
            TvInputInfo info = tim.getTvInputInfo(id), port = info.getParentId() == null ? null : tim.getTvInputInfo(info.getParentId());
            return String.valueOf((port == null ? info : port).loadLabel(this)); // a device behind a port: that port's
        } catch (Throwable t) {
            return null;
        }
    }

    private boolean switchInput(int number) {
        Intent i = new Intent().setClassName(FireHome.INPUTS, FireHome.SWITCH).putExtra(FireHome.SWITCH_TO, number);
        FireHome.opening(FireHome.INPUTS, SystemClock.uptimeMillis());
        try {
            return startService(i) != null;
        } catch (IllegalStateException asleep) { // Android starts a sleeping app's service only as one that shows itself, as Amazon's does in its onCreate
            try {
                return startForegroundService(i) != null;
            } catch (Throwable t) {
                return false;
            }
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Which of the TV's HDMI inputs the HDMI button offers, as indexes into {@code ids} (with {@code parents}: each
     * input's parent id or null, and {@code names}: what it's called), in number order: "HDMI 2" before "HDMI 10",
     * as Android's own order can start anywhere. A device behind a port (its HDMI-CEC input, whose parent is that
     * port) isn't offered next to the port itself.
     */
    static List<Integer> hdmiChoices(List<String> ids, List<String> parents, List<String> names) {
        List<Integer> out = new ArrayList<>();
        if (ids == null) return out;
        for (int n = 0; n < ids.size(); n++) {
            String parent = parents == null || n >= parents.size() ? null : parents.get(n);
            if (ids.get(n) == null || (parent != null && ids.contains(parent))) continue;
            out.add(n);
        }
        java.util.Collections.sort(out, (a, b) -> {
            int c = naturalCompare(nameAt(names, a), nameAt(names, b));
            return c != 0 ? c : Integer.compare(a, b);
        });
        return out;
    }

    private static String nameAt(List<String> names, int n) {
        String s = names == null || n >= names.size() ? null : names.get(n);
        return s == null ? "" : s;
    }

    /** Compares names with their numbers as numbers ("HDMI 2" before "HDMI 10"), case left out. */
    static int naturalCompare(String a, String b) {
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            char x = a.charAt(i), y = b.charAt(j);
            if (Character.isDigit(x) && Character.isDigit(y)) {
                int si = i, sj = j;
                while (i < a.length() && Character.isDigit(a.charAt(i))) i++;
                while (j < b.length() && Character.isDigit(b.charAt(j))) j++;
                String na = a.substring(si, i).replaceFirst("^0+(?=\\d)", ""), nb = b.substring(sj, j).replaceFirst("^0+(?=\\d)", "");
                if (na.length() != nb.length()) return na.length() - nb.length();
                int c = na.compareTo(nb);
                if (c != 0) return c;
            } else {
                int c = Character.compare(Character.toLowerCase(x), Character.toLowerCase(y));
                if (c != 0) return c;
                i++;
                j++;
            }
        }
        return (a.length() - i) - (b.length() - j);
    }

    /**
     * The hero over the rows or the dock. Its box gets what those leave; its content keeps its own height and grows
     * upwards (a logo, an episode, a progress bar and More info), and when that is more than the box plus the free space above it,
     * the content is scaled down from its bottom-left corner so its top stays below the clock. A transform, so it
     * can't start another layout pass.
     */
    static final class FitHero extends LinearLayout {
        /** Highest the content may reach, in px from the top of the column's parent (just below the bar, or its top beside it). */
        int topLimit;
        /** Classic (1.10.1): the content's height with the tallest title (0: it stands on the box's bottom), and what {@link HeroFit#lift} needs. */
        int tallest, spare;
        boolean middle;
        private int natural;

        FitHero(Context c) { super(c); }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            if (MeasureSpec.getMode(heightSpec) != MeasureSpec.EXACTLY) {
                super.onMeasure(widthSpec, heightSpec);
                natural = getMeasuredHeight();
                return;
            }
            // Children at their own height: an exact box would squeeze the last ones (More info, the dots).
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            natural = getMeasuredHeight();
            setMeasuredDimension(getMeasuredWidthAndState(), MeasureSpec.getSize(heightSpec));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            float s = 1f;
            int up = 0, over = 0;
            if (natural > 0 && getParent() instanceof View) {
                int above = ((View) getParent()).getTop() + t - topLimit; // space between the limit and the box (below 0: over it)
                if (tallest > 0) {
                    up = HeroFit.lift(b - t + above - tallest, middle, spare);
                    over = HeroFit.over(natural, up, b - t);
                }
                s = HeroFit.scale(natural, b - t, above - up);
            }
            if (over > 0) setTop(t - over);
            super.onLayout(changed, l, t - over, r, b);
            // what's in it, not the box: that one slides when the title changes (setHeroNow)
            if (up != 0) for (int i = 0; i < getChildCount(); i++) getChildAt(i).offsetTopAndBottom(-up);
            setPivotX(getPaddingLeft()); // the content's left edge stays on the rows' margin
            setPivotY(b - t + over - up);
            if (getScaleX() != s || getScaleY() != s) {
                setScaleX(s);
                setScaleY(s);
            }
        }
    }

    /**
     * What Home hands back while it's out of sight, apart so the host tests can run it. Android says a Home is out
     * of sight with onTrimMemory(UI_HIDDEN), and that it's short of memory with BACKGROUND, only while the
     * Home-button helper is off. With the helper on, Android keeps Vesper in the foreground: it never says
     * UI_HIDDEN or BACKGROUND, and says RUNNING_LOW or RUNNING_CRITICAL instead, so Home also counts its own
     * screens (see Screens).
     */
    static final class Away {
        private Away() {}

        /** Nothing, half the picture cache, all of the cache, or the cache plus the backdrop and card pictures. */
        static final int KEEP = 0, TRIM_HALF = 1, CACHE = 2, ALL = 3;

        /** How long none of Vesper's screens is on the TV before Home hands pictures back. */
        static final long HIDDEN_MS = 3000;

        /** None of Vesper's screens on the TV for HIDDEN_MS: the cache goes; a TV of 2 GB or less also lets go of the rest. */
        static int whenHidden(boolean smallTv) {
            return smallTv ? ALL : CACHE;
        }

        /**
         * Android's memory signal {@code level}. {@code homeShown}: Home is on the TV. {@code screens}: how many of
         * Vesper's screens are on the TV (Home included).
         */
        static int onTrim(int level, boolean homeShown, int screens, boolean smallTv) {
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
                return !homeShown && (smallTv || level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
                        ? ALL : CACHE;
            }
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                // Out of sight with memory running low: all of it, on any TV. On the TV: the older pictures only.
                return !homeShown && screens == 0 ? ALL : TRIM_HALF;
            }
            return KEEP;
        }
    }

    /** FitHero's sum, apart so the host tests can run it. */
    static final class HeroFit {
        private HeroFit() {}

        /**
         * Scale for content {@code natural} px tall, bottom-aligned in a {@code box} px tall with {@code above} px
         * free over it: 1 when it fits, else just small enough that its top meets the limit. {@code above} is below 0
         * when the box itself passes the limit: the dock's open shelves at Large with the widest margins (1.8.0).
         */
        static float scale(int natural, int box, int above) {
            if (natural <= 0) return 1f;
            int room = Math.max(0, Math.max(0, box) + above);
            return natural <= room ? 1f : room / (float) natural;
        }

        /**
         * px: how far the content stands above its box's bottom (1.10.1), of the {@code free} px the tallest title leaves: to the
         * middle of them, at least {@code spare}; or just {@code spare}. Never past the limit.
         */
        static int lift(int free, boolean middle, int spare) {
            return Math.max(0, Math.min(free, middle ? Math.max(spare, free / 2) : spare));
        }

        /** px: how much higher the box has to be to hold content that's still to shrink (1.10.1): what fades is drawn no further than its box. */
        static int over(int natural, int up, int box) { return Math.max(0, natural + up - box); }
    }

    /**
     * Rows scroll so the focused card always sits at the left margin (like Google TV / Apple TV),
     * so nothing is ever pushed against the screen edge where the focus ring and scale get clipped.
     * With Only whole cards the focus travels over the cards on screen instead, and the row moves only for one that
     * isn't whole there ({@link #reach}).
     */
    static final class AnchoredRow extends HorizontalScrollView {
        /** For {@link #restoreFocusAfterRefresh}: not a place of its own, but the card on the left margin. */
        static final int AT_CARD = -1;
        private View restoreTarget;
        private int restoreScrollX;
        private java.util.function.BooleanSupplier restoreAllowed;
        private boolean restoringFocus;
        AnchoredRow(Context c) { super(c); setSmoothScrollingEnabled(true); }

        /**
         * The row's own slide ({@link Glide#pull}). Android's starts anew at every press, and jumps when the next one comes
         * within a quarter of a second. {@code smooth}: false with Reduced motion, and then it's there at once.
         */
        private final float[] slide = new float[2];
        private boolean smooth, gliding, laying;
        private int target;
        private long frame, filled;
        /** Quick presses keep a row going: this often its cards ask for their pictures on the way. */
        private static final int FILL_MS = 400;

        @Override public void setSmoothScrollingEnabled(boolean on) {
            super.setSmoothScrollingEnabled(false); // never both
            smooth = on;
            if (!on && gliding) scrollTo(target, 0);
        }

        @Override public boolean isSmoothScrollingEnabled() { return smooth; }

        /** Where the row is, or is on its way to. */
        int rest() { return gliding ? target : getScrollX(); }

        /** px that {@code card} still moves (to the right) before its row is at rest: the ring waits for it there. */
        static int ahead(View card) {
            android.view.ViewParent row = card.getParent() == null ? null : card.getParent().getParent();
            return row instanceof AnchoredRow ? ((AnchoredRow) row).getScrollX() - ((AnchoredRow) row).rest() : 0;
        }

        void glideTo(int x) {
            x = Math.max(0, Math.min(getChildCount() == 0 ? 0 : getChildAt(0).getWidth() - getWidth(), x));
            if (!smooth || !gliding && x == getScrollX()) {
                scrollTo(x, 0);
                return;
            }
            target = x;
            if (!gliding) {
                slide[0] = getScrollX();
                slide[1] = 0;
                frame = android.view.animation.AnimationUtils.currentAnimationTimeMillis() - 16; // it moves in this frame already
                filled = SystemClock.uptimeMillis();
                gliding = true;
            }
            postInvalidateOnAnimation();
        }

        @Override public void computeScroll() {
            super.computeScroll();
            if (!gliding) return;
            long now = android.view.animation.AnimationUtils.currentAnimationTimeMillis();
            boolean there = Glide.pull(slide, target, Math.max(0, now - frame) / 1000f);
            frame = now;
            super.scrollTo(there ? target : Math.round(slide[0]), 0);
            gliding = !there;
            if (gliding) postInvalidateOnAnimation();
        }

        /** Put somewhere: that ends its slide. A layout only says where it is already. */
        @Override public void scrollTo(int x, int y) {
            if (!laying || x != getScrollX()) gliding = false;
            super.scrollTo(x, y);
        }

        @Override public void scrollBy(int x, int y) {
            if (smooth && !laying) glideTo(getScrollX() + x);
            else super.scrollBy(x, y);
        }

        /** Run once the row stops scrolling (cards that came on screen get their pictures). */
        Runnable onSettled;
        private final Runnable settle = () -> {
            if (gliding && (!isShown() || getWindowVisibility() != VISIBLE)) scrollTo(target, 0); // nobody sees it: no more frames come
            if (gliding) { // a slow moment, not the end of it
                postDelayed(this.settle, 90);
                return;
            }
            stand(); // the cards can have changed on the way
            from = getScrollX();
            goTo(getScrollX()); // also where a slide was stopped halfway
            if (onSettled != null) onSettled.run();
        };

        /**
         * Only whole cards (1.10, GitHub #29): a card that isn't whole where the row comes to rest fades out as the row
         * sets off, and the one that is by then fades in: one comes in as another goes out. They keep their place and
         * can be reached as always. Off, none of this runs.
         */
        private boolean whole;
        /**
         * The apps: each as wide as its name, so with the last one on the right margin the left one is rarely on the left.
         * With Only whole cards this row has room after its last card to stop on the left margin there too.
         */
        boolean alignEnd;
        /** The left and right margin; where the row set off, and where it's going (at rest both are where it is). */
        private int margin, from, goal;
        private final java.util.Set<View> hidden = java.util.Collections.newSetFromMap(new WeakHashMap<>());

        void wholeCards(boolean on, int margin) {
            this.margin = margin;
            if (on == whole) return;
            whole = on;
            setHorizontalFadingEdgeEnabled(!on); // nothing left in the margins to fade
            if (alignEnd) requestLayout(); // the room after the last card comes and goes with the switch
            if (on) goTo(getScrollX());
            else for (View card : new ArrayList<>(hidden)) show(card, true, 0);
            requestLayout(); // the room at the end comes, or goes
        }

        /** Room after the last card, so that at its end the row also has a card on the left margin (1.10.1, {@link Glide#stand}). */
        @Override protected void measureChildWithMargins(View child, int widthSpec, int widthUsed, int heightSpec, int heightUsed) {
            super.measureChildWithMargins(child, widthSpec, widthUsed, heightSpec, heightUsed);
            if (!whole || !(child instanceof ViewGroup)) return;
            int wide = child.getMeasuredWidth(), end = wide - MeasureSpec.getSize(widthSpec);
            int more = end <= 0 ? 0 : Glide.stand(lefts((ViewGroup) child), end, V.dp(5)) - end;
            if (more > 0) child.measure(MeasureSpec.makeMeasureSpec(wide + more, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(child.getMeasuredHeight(), MeasureSpec.EXACTLY));
        }

        /** Where the row stands with each card on the left margin, also before they're laid out. */
        private static int[] lefts(ViewGroup cards) {
            int[] lefts = new int[cards.getChildCount()];
            int at = 0;
            for (int i = 0; i < lefts.length; i++) {
                View card = cards.getChildAt(i);
                MarginLayoutParams p = (MarginLayoutParams) card.getLayoutParams();
                boolean gone = card.getVisibility() == GONE;
                lefts[i] = gone ? at : at + p.leftMargin;
                if (!gone) at = lefts[i] + card.getMeasuredWidth() + p.rightMargin;
            }
            return lefts;
        }

        /** At rest, with other cards or with the switch just on: a card on the left margin. */
        private void stand() {
            if (!whole || !(getChildAt(0) instanceof ViewGroup)) return;
            int max = Math.max(0, getChildAt(0).getWidth() - getWidth());
            int x = Math.min(max, Glide.stand(lefts((ViewGroup) getChildAt(0)), getScrollX(), V.dp(5)));
            if (x == getScrollX()) return;
            scrollTo(x, 0);
        }

        private void goTo(int x) {
            if (x != goal) from = getScrollX();
            goal = x;
            if (!whole || getWidth() == 0 || !(getChildAt(0) instanceof ViewGroup)) return;
            ViewGroup cards = (ViewGroup) getChildAt(0);
            // at once where the row doesn't slide: cards that are new, or with Reduced motion
            int ms = x == getScrollX() || !isSmoothScrollingEnabled() ? 0 : V.FOCUS_MS;
            for (int i = 0; i < cards.getChildCount(); i++) {
                View card = cards.getChildAt(i);
                show(card, fits(card, x), ms);
            }
        }

        /** Whether {@code card} is whole with the row at {@code x}. */
        private boolean fits(View card, int x) {
            return Glide.whole(card.getLeft() - x, card.getRight() - x, margin, getWidth() - margin, V.dp(5));
        }

        private void show(View card, boolean on, int ms) {
            if (on ? hidden.remove(card) : hidden.add(card)) card.animate().alpha(on ? 1f : 0f).setDuration(ms).start();
        }

        @Override protected void onScrollChanged(int l, int t, int oldl, int oldt) {
            super.onScrollChanged(l, t, oldl, oldt);
            // Not on its way there: put elsewhere, or by hand
            if (whole && !gliding && (l < Math.min(from, goal) || l > Math.max(from, goal))) goTo(l);
            if (onSettled == null && !whole) return;
            if (gliding && onSettled != null && SystemClock.uptimeMillis() - filled >= FILL_MS) {
                filled = SystemClock.uptimeMillis();
                post(onSettled);
            }
            removeCallbacks(settle);
            postDelayed(settle, 90);
        }

        void restoreFocusAfterRefresh(View target, int scrollX, java.util.function.BooleanSupplier allowed) {
            restoreTarget = target;
            restoreScrollX = scrollX;
            restoreAllowed = allowed;
            requestLayout();
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            View target = restoreTarget;
            boolean restore = target != null && restoreAllowed != null && restoreAllowed.getAsBoolean();
            restoreTarget = null;
            restoreAllowed = null;
            restoringFocus = restore;
            boolean still = restore || from == goal && goal == getScrollX();
            try {
                laying = true;
                super.onLayout(changed, l, t, r, b);
                laying = false;
                if (restore && target.isAttachedToWindow()) {
                    int max = getChildCount() == 0 ? 0 : Math.max(0, getChildAt(0).getWidth() - getWidth());
                    int x = restoreScrollX == AT_CARD ? anchor(target.getLeft()) : restoreScrollX;
                    scrollTo(Math.max(0, Math.min(max, x)), 0);
                    boolean smooth = isSmoothScrollingEnabled();
                    setSmoothScrollingEnabled(false);
                    target.requestFocus();
                    target.requestRectangleOnScreen(new android.graphics.Rect(0, 0, target.getWidth(), target.getHeight()), true);
                    // a title before it went, or it's a very wide app: in the margin it would be away, with focus on it (1.10)
                    if (whole && !fits(target, getScrollX())) scrollTo(Math.max(0, Math.min(max, anchor(target.getLeft()))), 0);
                    setSmoothScrollingEnabled(smooth);
                }
            } finally {
                restoringFocus = laying = false;
            }
            if (gliding) { // it may have become shorter
                slide[0] = Math.min(slide[0], Math.max(0, getChildAt(0).getWidth() - getWidth()));
                glideTo(this.target);
            }
            if (still) stand();
            if (whole) goTo(gliding ? this.target : still ? getScrollX() : goal);
        }

        @Override protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) {
            if (restoringFocus) return super.computeScrollDeltaToGetChildRectOnScreen(r);
            if (getChildCount() == 0) return 0;
            int max = Math.max(0, getChildAt(0).getWidth() - getWidth());
            int x = whole && getWidth() > 0 ? reach(r, max) : anchor(r.left);
            x = Math.max(0, Math.min(max, x));
            if (whole) goTo(x);
            // From card to card it slides; focus that comes from another row finds it in its place
            if (!laying && (getFocusedChild() != null || gliding)) glideTo(x);
            else scrollTo(x, 0);
            return 0;
        }

        /**
         * Only whole cards: where the row goes for the card at {@code r}. Nowhere while it's whole where the row is (or
         * is going). Off the left, it comes to the left margin; off the right, the row moves on card by card until it's
         * whole, so the focus stays at that end. Both go by where things really are, not {@link #anchor}: that one counts
         * See all, the list switch and the first title all as the row's start, so one press would pass them all.
         */
        private int reach(android.graphics.Rect r, int max) {
            int at = Math.min(goal, max), slack = V.dp(5);
            if (Glide.whole(r.left - at, r.right - at, margin, getWidth() - margin, slack)) return at;
            if (r.left - at > margin && getChildAt(0) instanceof ViewGroup) {
                ViewGroup cards = (ViewGroup) getChildAt(0);
                for (int i = 0; i < cards.getChildCount(); i++) {
                    int x = Math.min(max, cards.getChildAt(i).getLeft() - cards.getPaddingLeft());
                    if (x > at && Glide.whole(r.left - x, r.right - x, margin, getWidth() - margin, slack)) return x;
                }
            }
            return r.left - getChildAt(0).getPaddingLeft();
        }

        /**
         * Where the row scrolls to for the card at {@code left}: its left padding puts the card's art on the left margin
         * (see row()). With the first title, the list switch or See all before it stays whole on screen.
         */
        private int anchor(int left) {
            if (getChildAt(0) instanceof ViewGroup) {
                ViewGroup cards = (ViewGroup) getChildAt(0);
                int n = leads(cards);
                if (n > 0 && left <= cards.getChildAt(n).getLeft()) return 0;
            }
            return left - getChildAt(0).getPaddingLeft();
        }
    }
}
