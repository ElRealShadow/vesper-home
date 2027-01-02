package com.vesper.home;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityEvent;

/**
 * The remote's buttons, as far as Vesper needs them. Android TV sends the Home key to the system's own
 * home screen; an accessibility service that filters key events is the one supported way to get it first.
 * It started from Veil's HomeButtonService (github.com/trbrnt/Veil, Copyright trbrnt, GPL-3.0), by way of
 * Horizon Home Kit.
 * This service asks for key events and for "a different window is now in front", nothing more: it can't read
 * what's on the screen (canRetrieveWindowContent is off in res/xml/home_button_service.xml).
 *
 * Home button: opens Vesper. Two quick presses open recent apps and holding it opens All apps, as on the
 * stock home screen (Android only does that itself when it gets the key, and here it never does). If the
 * stock home screen still comes up some other way (a system dialog), Vesper is put back in front. An update
 * of Vesper itself is caught when this service starts again (see onServiceConnected).
 *
 * Fire TV (1.9.2): Amazon opens its own home screen and shows the Home button to no app, so there that same rule is all
 * of it: Vesper is put over Amazon's home, unless something else than Home opened it. See {@link FireHome}.
 *
 * "Ask who's watching on wake": when the screen turns on, or the TV is switched back on while this box stayed
 * awake (its HDMI comes back), Home comes to the front with the profile picker, unless a different app came up
 * with the wake (a cast from a phone). See Profiles.Wake.
 *
 * "Fix for holding Volume" (1.9.2, off until chosen): then this service doesn't ask for the buttons at all. The TV
 * opens its own home screen for Home, and the rule above puts Vesper in front of it. See {@link #askForKeys}.
 *
 * Netflix button: NVIDIA's system handles it before any app sees it. It starts Netflix, or, when Netflix
 * is switched off (Settings > Device & remote > Remote buttons > Disable Netflix button, or tools/mac/netflix-off.command), opens
 * Netflix's Play Store page. In that second case this sends you straight back to the app you were in.
 */
public class HomeButtonService extends AccessibilityService {
    private static final String TAG = "VesperHomeKey";
    private static final String PLAY_STORE = "com.android.vending";
    /** Stock home screens to replace: package, and how the class name of its main screen ends. */
    private static final String[][] STOCK_HOME_SCREENS = {
            {"com.google.android.tvlauncher", "MainActivity"},        // Android TV
            {"com.google.android.apps.tv.launcherx", "HomeActivity"}, // Google TV
            // Fire TV (1.9.2). Only its home: Fire OS's own settings live in the same app (MainSettingsActivity).
            {FireHome.LAUNCHER, ".ui.HomeActivity_vNext"},
    };

    /** A second Home press starting this soon after the first one ended opens recent apps. */
    private static final long DOUBLE_PRESS_MS = 280;

    private long netflixKeyAt;          // when the Netflix button was last pressed (uptime ms)
    private int bounces;                // how often we've sent you back since that press
    private String netflixJob;          // the Netflix button's job at that press (null: none), 1.7.0
    private boolean netflixJobDone;     // and whether it has run over Netflix since
    private String lastApp, appAtPress; // the app in front now / when the Netflix button was pressed
    private String lastCls, clsAtPress; // and its screen (Vesper's Settings comes back as Settings)

    private final Handler main = new Handler(Looper.getMainLooper());
    private String appAtSleep;          // the app in front when the screen (or the TV) went off
    private long tvOffAt, lastAskAt;    // elapsedRealtime: HDMI went away / we last asked who's watching
    private boolean screenRxOn, hdmiRxOn;
    /** Context.RECEIVER_NOT_EXPORTED (API 33); Vesper compiles against an older SDK. */
    static final int RECEIVER_NOT_EXPORTED_FLAG = 0x4;
    /** Android's (hidden) HDMI hotplug broadcast, sticky, extra "state": the TV on the other end on or off. */
    private static final String ACTION_HDMI_PLUGGED = "android.intent.action.HDMI_PLUGGED";
    private final BroadcastReceiver screenRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                main.removeCallbacks(wakeAsk);
                main.removeCallbacks(recentsNeverCame);
                saver = false;
                Events.note(HomeButtonService.this, Events.What.ASLEEP);
                appAtSleep = lastApp;
                if (volumeHold != null) volumeHold.stop(); // no volume steps in the dark (1.9.0)
                if (lastMinute != null) lastMinute.away(0);
            } else if (Intent.ACTION_SCREEN_ON.equals(a)) {
                Events.note(HomeButtonService.this, Events.What.AWAKE);
                main.removeCallbacks(wakeAsk);
                if (askOnWake()) main.postDelayed(wakeAsk, Profiles.Wake.WAKE_SETTLE_MS);
            } else if (Intent.ACTION_DREAMING_STARTED.equals(a) || Intent.ACTION_DREAMING_STOPPED.equals(a)) {
                saver = Intent.ACTION_DREAMING_STARTED.equals(a);
                Events.note(HomeButtonService.this, saver ? Events.What.SAVER : Events.What.SAVER_END);
            } else if (ACTION_HDMI_PLUGGED.equals(a) && !isInitialStickyBroadcast()) {
                long now = SystemClock.elapsedRealtime();
                boolean there = i.getBooleanExtra("state", true);
                Events.note(HomeButtonService.this, there ? Events.What.HDMI_ON : Events.What.HDMI_OFF);
                if (!there) {
                    // The TV went off (or to another input). If this box stays awake, it's back when HDMI is.
                    if (screenOn()) appAtSleep = lastApp;
                    tvOffAt = now;
                    main.removeCallbacks(wakeAsk);
                    main.removeCallbacks(recentsNeverCame);
                } else {
                    boolean wake = screenOn() && askOnWake() && Profiles.Wake.tvOnCountsAsWake(tvOffAt, now, lastAskAt);
                    tvOffAt = 0;
                    if (wake) {
                        android.util.Log.i(TAG, "TV back on while awake");
                        main.removeCallbacks(wakeAsk);
                        main.postDelayed(wakeAsk, Profiles.Wake.WAKE_SETTLE_MS);
                    }
                }
            }
        }
    };
    /** Shortly after the screen comes on: Home + "Who's watching?", unless something new came up meanwhile. */
    private final Runnable wakeAsk = () -> {
        if (!askOnWake()) return;
        if (!Profiles.Wake.takeOverOnWake(appAtSleep, lastApp, getPackageName())) {
            android.util.Log.i(TAG, "woke into another app: who's watching waits for Home");
            return;
        }
        android.util.Log.i(TAG, "woke: who's watching");
        lastAskAt = SystemClock.elapsedRealtime();
        openVesper(HomeActivity.EXTRA_WAKE_PICKER, null);
    };
    /** The sleep timer's last minute, while it's on screen. */
    private LastMinute lastMinute;

    /**
     * The TV goes off at {@code at}, in a minute: says so in the corner. False: it can't, so the TV's short message comes. On
     * Home with its buttons that one comes too: the corner has buttons, and the moon beside the clock has the time.
     */
    static boolean lastMinute(long at) {
        HomeButtonService s = live;
        if (s == null || homeUp && !HomeActivity.ambientUp) return false;
        try {
            if (s.lastMinute != null) s.lastMinute.away(0);
            final LastMinute[] it = new LastMinute[1];
            it[0] = s.lastMinute = new LastMinute(s, at - System.currentTimeMillis(), () -> {
                if (s.lastMinute != it[0]) return; // a newer one is up
                s.lastMinute = null;
                s.askForKeys();
            });
            s.askForKeys();
            return true;
        } catch (Throwable t) {
            android.util.Log.w(TAG, "last minute: " + t);
            s.lastMinute = null;
            return false;
        }
    }

    /** Home's buttons are there: the corner is theirs. */
    static void clearCorner() {
        HomeButtonService s = live;
        if (s != null && s.lastMinute != null) s.lastMinute.away(0);
    }

    private boolean homeWaitingSecond;  // waiting briefly after a single Home press for a second press
    private boolean homeIsSecond;       // the Home press going on is the second of two quick presses
    private long homeAt = -1;           // Vesper was opened at once for the last press, let go then; -1: it wasn't
    private String homeFrom;            // over this app, for a second press right after
    private boolean homeHeld;           // ... and has been held long enough to open All apps
    private final Runnable pendingHome = () -> {
        homeWaitingSecond = false;
        Events.note(this, Events.What.HOME);
        openVesper();
    };
    private final Runnable onHomeHeld = () -> {
        homeHeld = true;
        homeWaitingSecond = false;
        main.removeCallbacks(pendingHome);
        Events.note(this, Events.What.HOME_HELD);
        openVesper(HomeActivity.EXTRA_ALL_APPS, null);
    };

    // ------------------------------------------------------------------ switched off, and not by you

    /** Home says that this service is off, this many times it comes up at most. */
    static final int SAY_OFF = 5;
    private static final String K_SAY_OFF = "say_off";

    /** Whether Home has it to say: some times left, the service off, and Android doesn't open Vesper for Home by itself (chosen as the home app isn't enough: the Shield's own home still comes first). */
    static boolean sayOff(int left, boolean on, boolean homeApp) { return left > 0 && !on && !homeApp; }

    /**
     * Asked as Home comes up. This service puts the number back each time it starts, and takes it away when it's switched off
     * from a settings screen: that was you. Some TVs do it themselves (after stopping Vesper, say), and Home on the remote just stops working.
     */
    static boolean sayOff(Context c) {
        int left = c.getSharedPreferences(STATE, Context.MODE_PRIVATE).getInt(K_SAY_OFF, 0);
        return left > 0 && sayOff(left, SettingsActivity.serviceOn(c) && !stopped(), SettingsActivity.isHome(c));
    }

    /** How long after Home comes up it surely runs, also while a TV is still starting. */
    static final long START_MS = 60_000;
    /** It wasn't running when Home had been up that long. */
    private static boolean missing;

    static void lookedAt(Context c) { missing = live == null && SettingsActivity.serviceOn(c); }

    /** On in the TV's settings, and still not running: Android stops one that failed too often, and then says it's on. */
    static boolean stopped() { return missing && live == null; }

    /** It was there to read: one time less. */
    static void saidOff(Context c) { saysOff(c, c.getSharedPreferences(STATE, Context.MODE_PRIVATE).getInt(K_SAY_OFF, 0) - 1); }

    /** {@code left} more times; 0: you've seen it. */
    static void saysOff(Context c, int left) {
        c.getSharedPreferences(STATE, Context.MODE_PRIVATE).edit().putInt(K_SAY_OFF, left).apply();
    }

    /** Switched off with one of these in front, it was by hand: the TV's settings, or Vesper's (back to the TV's own home). */
    static boolean byHand(String app, String screen) {
        return app != null && app.contains("settings") || SettingsActivity.class.getName().equals(screen);
    }

    /** Where Home notes whether it is on screen (its own small file, so Home's settings listener never sees it). */
    static final String STATE = "home_state", K_IN_FRONT = "home_in_front";
    static volatile boolean homeUp; // the same, while Vesper runs
    private final FireHome fireHome = new FireHome();

    /** How soon after an update this service must be back for it to count as "the update just stopped Home". */
    static final long REOPEN_WINDOW_MS = 30_000;

    /** Called by Home from onResume (true) and onPause (false). An update stops Vesper without an onPause. */
    static void noteHomeInFront(Context c, boolean inFront) {
        homeUp = inFront;
        if (inFront || live == null) Events.note(c, inFront ? Events.What.IN_FRONT : Events.What.LEFT); // else the app that comes tells
        if (inFront) FireHome.vesperUp(SystemClock.uptimeMillis());
        if (inFront && !HomeActivity.ambientUp) clearCorner();
        c.getSharedPreferences(STATE, Context.MODE_PRIVATE).edit().putBoolean(K_IN_FRONT, inFront).apply();
    }

    /** When Settings handed an update to Android's installer (1-click update), so Home comes back after it. */
    private static final String K_SELF_UPDATE_AT = "self_update_at";
    /** How long after "Install now" the update may land and still count as that one (time to confirm Android's dialog). */
    static final long SELF_UPDATE_WINDOW_MS = 15 * 60_000L;

    static void noteSelfUpdate(Context c) {
        c.getSharedPreferences(STATE, Context.MODE_PRIVATE).edit().putLong(K_SELF_UPDATE_AT, System.currentTimeMillis()).apply();
    }

    /** Home was on screen when Vesper was updated, and that update was just now. */
    static boolean reopenAfterUpdate(boolean homeWasInFront, long updatedAtMs, long nowMs) {
        return reopenAfterUpdate(homeWasInFront, 0L, updatedAtMs, nowMs);
    }

    /**
     * The update was just now, and either Home was on screen or the update is the one Vesper's own
     * "Install now" started (from Settings, so Home wasn't on screen, but that's where you want to land).
     */
    static boolean reopenAfterUpdate(boolean homeWasInFront, long selfUpdateAtMs, long updatedAtMs, long nowMs) {
        long since = nowMs - updatedAtMs;
        if (since < 0 || since >= REOPEN_WINDOW_MS) return false;
        if (homeWasInFront) return true;
        long asked = updatedAtMs - selfUpdateAtMs;
        return selfUpdateAtMs > 0 && asked >= 0 && asked < SELF_UPDATE_WINDOW_MS;
    }

    /** This service while Android runs it; null while it's switched off. */
    private static volatile HomeButtonService live;

    /** Whether {@link #turnOff} can work here: Android 9 and later let the service do it. */
    static boolean canTurnOff() { return live != null && Build.VERSION.SDK_INT >= 28; }

    /** Android runs it now: a press of Home comes here. */
    static boolean runs() { return live != null; }

    /** Puts the device to sleep (Android calls it locking the screen), and the TV with it. Only when you asked for it. */
    static boolean turnOff() {
        HomeButtonService s = live;
        return s != null && Build.VERSION.SDK_INT >= 28 && s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
    }

    private static final String SYSTEM_UI = "com.android.systemui", RECENTS = "com.android.systemui.recents.tv.RecentsTvActivity";

    /**
     * Whether {@link #recents} has something to open: Android TV's own recent apps screen, as on a Shield (seen there,
     * 3 Dec). Google's Android TV 14 image has none, and then nothing happens (seen in the emulator, 16 Dec). Nor has a TV
     * where it was asked for and never came up ({@link #openRecents}).
     */
    static boolean hasRecents(Context c) {
        if (live == null || recentsNoted(c) == RECENTS_NEVER) return false;
        try {
            c.getPackageManager().getActivityInfo(new ComponentName(SYSTEM_UI, RECENTS), 0);
            return true;
        } catch (PackageManager.NameNotFoundException none) {
            return false;
        }
    }

    /** What two presses of Home taught us about this TV's own recent apps screen: nothing yet, it comes up, or it doesn't (1.9.4). */
    static final int RECENTS_UNKNOWN = 0, RECENTS_COME = 1, RECENTS_NEVER = 2;
    private static final String K_RECENTS = "recents_here";
    /** How long that screen gets the first time. Late is fine too: it's noted whenever it comes, and then nothing waits for it again. */
    static final long RECENTS_MS = 2000;

    private static int recentsNoted(Context c) {
        return c.getSharedPreferences(STATE, Context.MODE_PRIVATE).getInt(K_RECENTS, RECENTS_UNKNOWN);
    }

    private void noteRecents(int what) {
        if (recentsNoted(this) != what) getSharedPreferences(STATE, MODE_PRIVATE).edit().putInt(K_RECENTS, what).apply();
    }

    /** Whether to look if the TV's screen came up: not on a Shield, where it does, nor where it was seen before. */
    static boolean watchRecents(boolean shield, int noted) { return !shield && noted != RECENTS_COME; }

    /** The TV has that screen, says it opens it, and nothing came (a TV with parts taken out, say): Vesper's own list. */
    private final Runnable recentsNeverCame = () -> {
        if (!screenOn()) return; // going off cancels it too: here for when that's told late
        android.util.Log.i(TAG, "the TV's own recent apps didn't come up: Vesper's list");
        noteRecents(RECENTS_NEVER);
        openVesper(HomeActivity.EXTRA_RECENT, lastApp);
    };

    /** Recent apps, as two quick presses of Home open them. */
    static void recents() {
        HomeButtonService s = live;
        if (s != null) s.openRecents();
    }

    /** The TV's own screen without flashing Vesper first; where it has none, or it doesn't come, Vesper's own list, over Home (1.9.4). */
    private void openRecents() {
        main.removeCallbacks(recentsNeverCame);
        if (!hasRecents(this) || !performGlobalAction(GLOBAL_ACTION_RECENTS)) openVesper(HomeActivity.EXTRA_RECENT, lastApp);
        else if (watchRecents(U.isShield(), recentsNoted(this))) main.postDelayed(recentsNeverCame, RECENTS_MS);
    }

    /** A screen came up: the TV's own recent apps, or you're somewhere else by now. Either way nothing waits for them any more. */
    private void seeRecents(String pkg, String cls) {
        boolean came = SYSTEM_UI.equals(pkg) && RECENTS.equals(cls);
        if (came) noteRecents(RECENTS_COME);
        if (came || !pkg.equals(lastApp) && isActivity(pkg, cls)) main.removeCallbacks(recentsNeverCame);
    }

    @Override protected void onServiceConnected() {
        android.util.Log.i(TAG, "connected");
        live = this;
        Events.note(this, Events.What.HELPER_ON);
        askForKeys();
        loadRemap();
        try {
            U.prefs(this).registerOnSharedPreferenceChangeListener(remapChanged);
        } catch (Throwable ignored) {}
        if (!screenRxOn) {
            try {
                IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
                f.addAction(Intent.ACTION_SCREEN_OFF);
                f.addAction(Intent.ACTION_DREAMING_STARTED);
                f.addAction(Intent.ACTION_DREAMING_STOPPED);
                registerReceiver(screenRx, f);
                screenRxOn = true;
            } catch (Throwable ignored) {}
        }
        if (!hdmiRxOn) {
            // On its own: HDMI_PLUGGED is a hidden action. Where a ROM doesn't list it as a system-only broadcast,
            // Android 14+ refuses an unflagged registration, and that must not cost the screen on/off one above.
            // Not exported: only Android itself (and Vesper) can send it to us.
            try {
                IntentFilter f = new IntentFilter(ACTION_HDMI_PLUGGED);
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenRx, f, RECEIVER_NOT_EXPORTED_FLAG);
                else registerReceiver(screenRx, f);
                hdmiRxOn = true;
            } catch (Throwable t) {
                android.util.Log.w(TAG, "no HDMI events: " + t.getClass().getSimpleName());
            }
        }
        // An update stops Vesper, and Android puts its own home screen in front about a second before this
        // service is running again, so the "stock home came up" event below is missed and the TV stays there.
        // If Home was on screen when the update came, or Vesper's own "Install now" started it, put Home back.
        try {
            android.content.SharedPreferences st = getSharedPreferences(STATE, MODE_PRIVATE);
            boolean wasInFront = st.getBoolean(K_IN_FRONT, false);
            long selfUpdateAt = st.getLong(K_SELF_UPDATE_AT, 0L);
            if (selfUpdateAt != 0L) st.edit().remove(K_SELF_UPDATE_AT).apply(); // counts for one update only
            long updatedAt = getPackageManager().getPackageInfo(getPackageName(), 0).lastUpdateTime;
            if (reopenAfterUpdate(wasInFront, selfUpdateAt, updatedAt, System.currentTimeMillis())) {
                android.util.Log.i(TAG, wasInFront ? "updated while Home was on screen: back to Home"
                        : "updated from Vesper's Install now: back to Home");
                openVesper();
            }
        } catch (Throwable ignored) {
            // Never take the service down over this; the next Home press still brings Vesper.
        }
        Sleep.arm(this); // after a restart of a TV where Vesper isn't the home app
        saysOff(this, SAY_OFF);
    }

    @Override public void onDestroy() {
        if (live == this) live = null;
        Events.note(this, Events.What.HELPER_OFF);
        if (byHand(lastApp, lastCls)) saysOff(this, 0);
        try {
            U.prefs(this).unregisterOnSharedPreferenceChangeListener(remapChanged);
        } catch (Throwable ignored) {}
        Remap.current = java.util.Collections.emptyMap();
        main.removeCallbacks(onHomeHeld);
        main.removeCallbacks(pendingHome);
        main.removeCallbacks(recentsNeverCame);
        main.removeCallbacks(wakeAsk);
        if (volumeHold != null) volumeHold.stop();
        if (lastMinute != null) lastMinute.away(0);
        if (screenRxOn || hdmiRxOn) {
            // One receiver for both registrations: unregistering it removes both.
            screenRxOn = false;
            hdmiRxOn = false;
            try { unregisterReceiver(screenRx); } catch (Throwable ignored) {}
        }
        super.onDestroy();
    }

    @Override public boolean onKeyEvent(KeyEvent e) {
        watchVolume(e); // never takes the key: every event below still goes where it went before
        fireHome.button(e.getKeyCode(), SystemClock.uptimeMillis()); // nor does this
        if (lastMinute != null) {
            if (lastMinute.key(e)) return true;
            if (leaveKeys()) return false; // asked for only for that OK: every other button stays the TV's
        }
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_HOME:
                if (homeInSaver(e)) return false;
                onHomeKey(e);
                return true; // the system never sees Home, so its own home screen can't start
            case KeyEvent.KEYCODE_BUTTON_12: // the Netflix button on the SHIELD remote; elsewhere a button like any other
                if (!U.isShield()) return otherKey(e);
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                    // NVIDIA's system may act on it whatever we do: what it opens in the next 4 s answers this press
                    // (onAccessibilityEvent). Settings asking which button: Netflix coming up is undone, back to it.
                    netflixKeyAt = SystemClock.uptimeMillis();
                    bounces = 0;
                    appAtPress = lastApp;
                    clsAtPress = lastCls;
                    netflixJob = Remap.netflixJobAtPress(ask != null, screenOn(), Remap.current.get(KeyEvent.KEYCODE_BUTTON_12));
                    netflixJobDone = false;
                }
                // Like any button (1.7.0): a job fires, Settings' question gets its answer, no job passes untouched
                return otherKey(e);
            default:
                return otherKey(e);
        }
    }

    // ------------------------------------------------------------------ held volume (1.9.0, GitHub #19 and #5)

    /**
     * What to ask Android for: {@code flags} with the buttons, or without them ("Fix for holding Volume"). While any
     * service asks for the buttons, Android gives a volume button to the sound once and drops its repeats, so holding
     * it moves one step (read in the code of Android 11, 12 and 14; tried on a pretend Android 14 TV, 23 Dec 2026).
     */
    static int keyFlags(int flags, boolean leaveKeys) {
        int keys = android.accessibilityservice.AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        return leaveKeys ? flags & ~keys : flags | keys;
    }

    /** Asks for the buttons, or stops asking, as chosen. Android starts this service asking for them (its xml). */
    private void askForKeys() {
        try {
            android.accessibilityservice.AccessibilityServiceInfo info = getServiceInfo();
            if (info == null) return;
            boolean leave = leaveKeys() && lastMinute == null; // for that one minute they're asked for: OK gives more time
            int flags = keyFlags(info.flags, leave);
            if (flags == info.flags) return; // each change makes Android drop the presses going on: only when needed
            info.flags = flags;
            setServiceInfo(info);
            // the release of a button that's down now may never get here: nothing may still be waiting for it
            main.removeCallbacks(onHomeHeld);
            main.removeCallbacks(pendingHome);
            homeWaitingSecond = homeIsSecond = homeHeld = false;
            homeAt = -1;
            if (volumeHold != null) volumeHold.stop();
            android.util.Log.i(TAG, "fix for holding Volume: " + (leave ? "on, every button is the TV's" : "off"));
        } catch (Throwable t) { // the service goes on as it was
            android.util.Log.w(TAG, "fix for holding Volume: " + t);
        }
    }

    /** "Fix for holding Volume" is on. */
    private boolean leaveKeys() { return U.prefs(this).getBoolean(U.P_NO_KEYS, false); }

    private VolumeHold volumeHold;

    /** Holding Volume where Android loses the repeats of keys this service sees: see {@link VolumeHold}. */
    private void watchVolume(KeyEvent e) {
        try {
            if (volumeHold == null) volumeHold = makeVolumeHold();
            // the screen asked only when a hold starts or steps, not at every button press
            volumeHold.key(e.getKeyCode(), e.getAction() == KeyEvent.ACTION_DOWN, e.getRepeatCount(), this::screenOn);
        } catch (Throwable t) { // never at the cost of the key itself
            try {
                android.util.Log.i(TAG, "held volume: couldn't watch it, " + t);
                if (volumeHold != null) volumeHold.stop();
            } catch (Throwable ignored) {}
            volumeHold = null;
        }
    }

    private VolumeHold makeVolumeHold() {
        final android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        final int music = android.media.AudioManager.STREAM_MUSIC;
        VolumeHold.Audio audio = new VolumeHold.Audio() {
            @Override public int volume() { return am.getStreamVolume(music); }
            @Override public int max() { return am.getStreamMaxVolume(music); }
            @Override public boolean fixed() { return am.isVolumeFixed(); }
            @Override public void step(int dir) {
                am.adjustStreamVolume(music, dir > 0 ? android.media.AudioManager.ADJUST_RAISE
                        : android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI);
            }
            @Override public void ended(String line) { android.util.Log.i(TAG, line); } // once per press (1.9.2)
        };
        VolumeHold.Clock clock = new VolumeHold.Clock() {
            @Override public long now() { return SystemClock.uptimeMillis(); }
            @Override public void after(Runnable r, long ms) { main.postDelayed(r, ms); }
            @Override public void cancel(Runnable r) { main.removeCallbacks(r); }
        };
        return new VolumeHold(audio, clock, ViewConfiguration.getKeyRepeatTimeout(), ViewConfiguration.getKeyRepeatDelay());
    }

    // ------------------------------------------------------------------ remote buttons with a job (1.7.0)

    /** Settings asking which button to give a job: the next press is the answer, and no app sees that press. */
    interface KeyAsk { void pressed(int keyCode); }

    static volatile KeyAsk ask;
    /** What each key event gets: a press taken for {@link #ask}, a job, or nothing (see {@link Remap.Gate}). */
    private final Remap.Gate gate = new Remap.Gate();
    /**
     * Settings changes the list; a restore replaces every setting, also when the backup has no list at all. Then
     * Android names no key (a cleared file, from Android 11) or none of ours (before), but a restore always moves
     * the profile counter on, as does a profile switch.
     */
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener remapChanged = (p, key) -> {
        if (key == null || Remap.P_MAP.equals(key) || U.P_PROFILE_REV.equals(key)) loadRemap();
        if (key == null || U.P_NO_KEYS.equals(key)) askForKeys();
        if ((key == null || Sleep.P_AT.equals(key)) && lastMinute != null) lastMinute.timerChanged();
    };

    private void loadRemap() {
        try {
            Remap.current = Remap.parse(U.prefs(this).getString(Remap.P_MAP, ""), U.isShield());
        } catch (Throwable t) {
            Remap.current = java.util.Collections.emptyMap();
        }
    }

    /**
     * Any button but Home and the Netflix button. One without a job passes untouched (that's every button, until
     * you give one a job in Settings); see {@link Remap#decide}.
     */
    private boolean otherKey(KeyEvent e) {
        final int code = e.getKeyCode();
        final boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        final KeyAsk a = ask;
        final java.util.Map<Integer, String> map = Remap.current;
        int verdict = gate.key(map, code, down, e.getRepeatCount(), a != null, this::screenOn);
        if (verdict == Remap.ANSWER) {
            ask = null;
            try {
                a.pressed(code);
            } catch (Throwable ignored) {}
        } else if (verdict == Remap.FIRE) {
            doJob(code, map.get(code));
        }
        return verdict != Remap.PASS;
    }

    private void doJob(int code, String job) {
        try {
            String pkg = Remap.appOf(job);
            if (pkg != null) {
                if (!Apps.launchPackage(this, pkg)) {
                    // uninstalled, or turned off: say so, or the button just seems broken
                    android.widget.Toast.makeText(this, Tr.s(R.string.remote_app_cant_open,
                            Remap.buttonName(code, KeyEvent.keyCodeToString(code), U.isShield())), android.widget.Toast.LENGTH_LONG).show();
                }
            } else if (Remap.ALL_APPS.equals(job)) {
                openVesper(HomeActivity.EXTRA_ALL_APPS, null);
            } else if (Remap.HOME.equals(job)) {
                openVesper();
            } else if (Remap.GUIDE.equals(job)) {
                // "Live TV" opens what Live TV on Home opens (1.7.0): the app chosen for it, else Vesper's guide
                String app = Apps.liveTvApp(this);
                if (app == null || !Apps.launchPackage(this, app)) Apps.start(this, new Intent(this, GuideActivity.class));
            } else if (Remap.SETTINGS.equals(job)) {
                // the open one if there is one: pressed again, it never piles up a second Settings
                Apps.start(this, new Intent(this, SettingsActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP));
            } // Remap.NOTHING: the press is swallowed, that's all
        } catch (Throwable ignored) {
            // never take the service down over a button
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (e.getPackageName() == null || e.getClassName() == null) return;
        String pkg = e.getPackageName().toString(), cls = e.getClassName().toString();

        if (netflixKeyAt != 0) {
            int after = Remap.afterNetflixButton(pkg, SystemClock.uptimeMillis() - netflixKeyAt, netflixJob, netflixJobDone,
                    bounces, quietNetflix());
            if (after == Remap.AFTER_JOB) { // Netflix came up anyway: the button's job, over it, once
                netflixJobDone = true;
                if (Remap.NOTHING.equals(netflixJob)) bounceBack(appAtPress, clsAtPress);
                else doJob(KeyEvent.KEYCODE_BUTTON_12, netflixJob);
                return;
            }
            if (after == Remap.AFTER_BACK) {
                bounces++;
                bounceBack(appAtPress, clsAtPress);
                return;
            }
        }
        final long now = SystemClock.uptimeMillis();
        fireHome.window(pkg, now);
        if (FireHome.LAUNCHER.equals(pkg) && isStockHomeScreen(pkg, cls)) {
            // the plain screen after a crash: whatever you do there, Amazon's home stays, or you'd never get away from it
            String leave = SafeActivity.class.getName().equals(lastCls) ? "crash" : fireHome.leave(homeUp, lastApp, now);
            Events.note(this, Events.What.TV_HOME);
            android.util.Log.i(TAG, "Amazon's home came up: " + (leave == null ? "Vesper goes over it" : "left alone, " + leave));
            // in front of it: Vesper, so it isn't the app in front either; after a crash, still the plain screen as far as this
            // goes, or Amazon's second word would bring Vesper back over it
            if (homeUp || "crash".equals(leave)) return;
            lastApp = pkg;
            lastCls = cls;
            if (leave == null) openVesper();
            return;
        }
        seeRecents(pkg, cls);
        if (isActivity(pkg, cls)) {
            if (!pkg.equals(getPackageName()) && !pkg.equals(FireHome.LAUNCHER)) FireHome.offItsWay();
            if (!pkg.equals(lastApp) && !isStockHomeScreen(pkg, cls)) Apps.noteFront(this, pkg);
            if (!pkg.equals(getPackageName())) Events.note(this, isStockHomeScreen(pkg, cls) ? Events.What.TV_HOME : Events.What.OTHER_APP);
            lastApp = pkg;
            lastCls = cls;
        }
        if (isStockHomeScreen(pkg, cls)) openVesper();
    }

    @Override public void onInterrupt() {}

    private boolean saver;     // a screensaver is on, as Android told
    private boolean saverHome; // Home went down over it
    private boolean saverHeld; // and was held: that's Android's own

    /**
     * Over a screensaver, Home goes on to Android: only Android can end it, and Vesper came up unseen behind it (seen on a
     * pretend Android TV 14, over a screensaver of another app). Android ends it and stays where it was; Vesper comes too.
     */
    private boolean homeInSaver(KeyEvent e) {
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (down && e.getRepeatCount() == 0) saverHome = saver;
        if (!saverHome) return false;
        if (down) saverHeld = e.getRepeatCount() > 0;
        else {
            saverHome = false;
            // by the clock too: Android makes a held key's repeats after this, so they often never come by here
            boolean held = saverHeld || e.getEventTime() - e.getDownTime() >= ViewConfiguration.getLongPressTimeout();
            if (!held && !e.isCanceled()) pendingHome.run();
        }
        return true;
    }

    /**
     * One press: Vesper. Two quick presses: recent apps (the TV's own screen without flashing Vesper first). Hold: All apps.
     *
     * <p>Where the recent apps are Vesper's own list, over Home, the first press doesn't wait for a second one (after 1.10.1):
     * Home is right either way. The second counts by the times Android gives the buttons: Home coming up holds this up for a moment.
     */
    private void onHomeKey(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() != 0) return;
            main.removeCallbacks(recentsNeverCame);
            main.removeCallbacks(pendingHome);
            main.removeCallbacks(onHomeHeld);
            homeHeld = false;
            if (homeAt >= 0 && e.getEventTime() - homeAt > DOUBLE_PRESS_MS) homeAt = -1;
            if (homeWaitingSecond || homeAt >= 0) {
                homeWaitingSecond = false;
                homeIsSecond = true;
            } else {
                homeIsSecond = false;
                main.postDelayed(onHomeHeld, ViewConfiguration.getLongPressTimeout());
            }
            return;
        }
        if (e.getAction() != KeyEvent.ACTION_UP) return;
        main.removeCallbacks(onHomeHeld);
        if (e.isCanceled() || homeHeld) {
            homeWaitingSecond = false;
            homeIsSecond = false;
            homeAt = -1;
        } else if (homeIsSecond) {
            homeIsSecond = false;
            homeWaitingSecond = false; // a third quick press starts over
            Events.note(this, Events.What.HOME_TWICE);
            if (homeAt >= 0) openVesper(HomeActivity.EXTRA_RECENT, homeFrom);
            else openRecents();
            homeAt = -1;
        } else if (atOnce(homeUp, HomeActivity.ready(), hasRecents(this))) {
            homeAt = e.getEventTime();
            homeFrom = lastApp;
            pendingHome.run();
        } else {
            homeWaitingSecond = true;
            main.postDelayed(pendingHome, DOUBLE_PRESS_MS);
        }
    }

    /**
     * Whether Home opens at the first press: over another app, with Home still there (building it anew takes so long that
     * Android would keep a second press for itself), and not where two presses open the TV's own screen: Vesper would flash by.
     */
    static boolean atOnce(boolean homeInFront, boolean homeReady, boolean tvsRecents) { return !homeInFront && homeReady && !tvsRecents; }

    private boolean screenOn() {
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            return pm == null || pm.isInteractive();
        } catch (Throwable t) {
            return true;
        }
    }

    private boolean askOnWake() {
        try {
            return U.prefs(this).getBoolean(U.P_PROFILE_WAKE, false) && Profiles.isMultiProfile(this);
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean quietNetflix() {
        return U.prefs(this).getBoolean(U.P_QUIET_NETFLIX, true);
    }

    /** Only the stock home screen itself, not its other screens such as its app list. */
    static boolean isStockHomeScreen(String pkg, String cls) {
        for (String[] home : STOCK_HOME_SCREENS) {
            if (pkg.equals(home[0]) && cls.endsWith(home[1])) return true;
        }
        return false;
    }

    private boolean isActivity(String pkg, String cls) {
        try {
            getPackageManager().getActivityInfo(new ComponentName(pkg, cls), 0);
            return true;
        } catch (Throwable notAnActivity) { // dialogs, keyboards and other windows
            return false;
        }
    }

    /** Brings back the app that was in front, as it was (like picking it on a launcher). */
    private void bounceBack(String pkg, String cls) {
        android.util.Log.i(TAG, "netflix button: back to " + pkg);
        if (pkg != null && pkg.equals(getPackageName()) && SettingsActivity.class.getName().equals(cls)) {
            try { // Vesper's own Settings, as it was (Press the button waits there for an answer)
                startActivity(new Intent(this, SettingsActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                return;
            } catch (Throwable t) {
                // Home, below
            }
        }
        if (pkg == null || pkg.equals(PLAY_STORE) || pkg.equals(Remap.NETFLIX_APP) || pkg.equals(getPackageName())) { openVesper(); return; }
        try {
            PackageManager pm = getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i == null) i = pm.getLaunchIntentForPackage(pkg);
            if (i == null) { performGlobalAction(GLOBAL_ACTION_BACK); return; }
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        } catch (Throwable t) {
            openVesper();
        }
    }

    private void openVesper() {
        openVesper(null, null);
    }

    /**
     * Brings Home to the front. {@code ask}: one of Home's extras, for what opens on top of it (All apps, the recent apps,
     * who's watching), or null; {@code from}: the app that was in front, for the recent apps.
     */
    private void openVesper(String ask, String from) {
        try {
            // The HOME intent with our package, not an explicit class: only then does Android reuse the real
            // home-screen task. An explicit start opens a second, ordinary copy of Home next to it.
            Intent i = HomeActivity.homeIntent(this).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (ask != null) i.putExtra(ask, true).putExtra(HomeActivity.EXTRA_FROM, from);
            Events.note(this, Events.What.ASKED);
            startActivity(i);
        } catch (Throwable ignored) {
            Events.note(this, Events.What.REFUSED);
            // If this fails the stock home screen simply stays; never take the service down with it.
            FireHome.offItsWay();
        }
    }
}
