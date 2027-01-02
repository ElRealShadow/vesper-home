package com.vesper.home;

import android.app.Application;

/** Only here so the crash guard is in place before any screen starts (1.6.0-beta.5). Keep it this small. */
public class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        try {
            CrashGuard.install(this);
        } catch (Throwable ignored) {
            // the guard must never be the reason Vesper can't start
        }
        try {
            Tr.init(this); // text for the plain-Java helpers; the screens read their own
        } catch (Throwable ignored) {
            // never the reason Vesper can't start
        }
        try { // also while Home is away: a player on a USB drive comes or goes, and Auto picks again once you're back (1.10.2)
            registerReceiver(new android.content.BroadcastReceiver() {
                @Override public void onReceive(android.content.Context c, android.content.Intent i) { U.clearNuvioCache(); }
            }, Apps.onDrive());
        } catch (Throwable ignored) {
            // then it's noticed the next time Vesper starts, as before
        }
    }
}
