package com.vesper.home;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

/**
 * Tells Home when the internet has come (back): many TVs start before their Wi-Fi does, and what Home asked for by then
 * stayed empty until you left Home and came back. Android tells it, so nothing is asked of the network itself.
 */
final class Online {
    /** No network; one, though perhaps without internet yet; one that Android has seen working (behind some filters it never says so). */
    static final int NONE = 0, THERE = 1, WORKS = 2;
    /** It has an address by then, and the news of one connection is one piece of news. */
    static final long SETTLE_MS = 1500;

    private final Context app;
    private final Runnable back;
    private ConnectivityManager.NetworkCallback watch;
    private int now;
    /** How often it came back, for a question that was out meanwhile and got no answer: then it's asked once more. */
    static int times;
    private final Runnable settled = this::settle;

    Online(Context c, Runnable back) {
        app = c.getApplicationContext();
        this.back = back;
    }

    /** Home is up. What's there already is no news. */
    void start() {
        if (watch != null) return;
        now = look();
        ConnectivityManager.NetworkCallback cb = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) { changed(); }
            @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities nc) { changed(); }
            @Override public void onLost(Network n) { now = NONE; }
        };
        try {
            manager().registerDefaultNetworkCallback(cb, U.MAIN);
            watch = cb;
        } catch (Throwable t) {
            android.util.Log.w("VesperOnline", "not told when the internet is back", t);
        }
    }

    /** Home went away. */
    void stop() {
        ConnectivityManager.NetworkCallback cb = watch;
        watch = null;
        U.MAIN.removeCallbacks(settled);
        if (cb == null) return;
        try {
            manager().unregisterNetworkCallback(cb);
        } catch (Throwable ignored) {}
    }

    private void changed() {
        int is = look();
        if (is < now) now = is; // the Wi-Fi is still there, the internet behind it isn't: worth telling when it's back
        if (is <= now) return; // Android says it again with every change of the signal
        U.MAIN.removeCallbacks(settled);
        U.MAIN.postDelayed(settled, SETTLE_MS);
    }

    private void settle() {
        if (watch == null) return;
        int was = now;
        now = look();
        if (now <= was) return;
        times++;
        back.run();
    }

    private int look() {
        try {
            ConnectivityManager cm = manager();
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc == null ? NONE : nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? WORKS : THERE;
        } catch (Throwable unknown) {
            return NONE;
        }
    }

    private ConnectivityManager manager() { return (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE); }
}
