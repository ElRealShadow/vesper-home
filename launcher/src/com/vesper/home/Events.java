package com.vesper.home;

import android.content.Context;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Deque;
import java.util.Iterator;
import java.util.Locale;

/**
 * The last things that happened around Home, for a bug report: "Home does nothing after the night" says more with what came
 * before it. Only the sentences below can be in it, each with its time: never an app's name, a title or a link. It's on this
 * TV only, in no backup, and stands on the phone page to copy yourself ({@link PhoneSetup}). In English, as the rest there.
 */
final class Events {
    /** This many; an older one goes. */
    static final int KEPT = 40;

    enum What {
        HOME_STARTED("Vesper's Home started"),
        IN_FRONT("Vesper's Home in front"),
        LEFT("Vesper's Home left the screen"),
        OTHER_APP("Another app in front"),
        TV_HOME("The TV's own home screen in front"),
        HELPER_ON("Vesper Home button started"),
        HELPER_OFF("Vesper Home button stopped"),
        HOME("Home pressed"),
        HOME_TWICE("Home pressed twice"),
        HOME_HELD("Home held"),
        ASKED("Vesper asked to come in front"),
        REFUSED("The TV didn't let Vesper come in front"),
        AWAKE("Screen on"),
        ASLEEP("Screen off"),
        HDMI_ON("HDMI connected"),
        HDMI_OFF("HDMI disconnected"),
        SAVER("Screensaver started"),
        SAVER_END("Screensaver ended"),
        OPENED("A title opened in an app"),
        NOT_OPENED("A title didn't open");

        final String says;

        What(String says) { this.says = says; }

        /** What's in front: told again without anything in between, it's no news. */
        boolean place() { return this == IN_FRONT || this == LEFT || this == OTHER_APP; }
    }

    private static final class Event {
        final long at;
        final What what;

        Event(long at, What what) {
            this.at = at;
            this.what = what;
        }
    }

    private static final String FILE = "events", KEY = "last";
    /** Oldest first; null until the first one of this run is asked for. */
    private static Deque<Event> all;

    private Events() {}

    /** It happened now. Never in the way of what it's about. */
    static synchronized void note(Context c, What what) {
        try {
            if (all == null) all = read(c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, ""));
            if (!add(all, System.currentTimeMillis(), what)) return;
            c.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, write(all)).apply();
        } catch (Throwable ignored) {}
    }

    /** For the report, newest first; empty when nothing was noted yet. */
    static synchronized String told(Context c) {
        try {
            return told(all != null ? all : read(c.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, "")));
        } catch (Throwable t) {
            return "";
        }
    }

    private static boolean add(Deque<Event> to, long at, What what) {
        if (what.place() && !to.isEmpty() && to.getLast().what == what) return false;
        to.addLast(new Event(at, what));
        while (to.size() > KEPT) to.removeFirst();
        return true;
    }

    private static String told(Deque<Event> of) {
        if (of.isEmpty()) return "";
        SimpleDateFormat time = new SimpleDateFormat("d MMM HH:mm:ss", Locale.ENGLISH);
        StringBuilder b = new StringBuilder("\n\nThe last ").append(of.size()).append(" events, newest first:");
        for (Iterator<Event> i = of.descendingIterator(); i.hasNext(); ) {
            Event e = i.next();
            b.append('\n').append(time.format(new Date(e.at))).append("  ").append(e.what.says);
        }
        return b.toString();
    }

    private static String write(Deque<Event> of) {
        StringBuilder b = new StringBuilder();
        for (Event e : of) b.append(b.length() == 0 ? "" : " ").append(e.at).append(':').append(e.what.name());
        return b.toString();
    }

    /** What's no event of this version is left out. */
    private static Deque<Event> read(String s) {
        Deque<Event> out = new ArrayDeque<>();
        for (String one : s.split(" ")) {
            int colon = one.indexOf(':');
            try {
                add(out, Long.parseLong(one.substring(0, colon)), What.valueOf(one.substring(colon + 1)));
            } catch (RuntimeException ignored) {}
        }
        return out;
    }

    /** For the checks: what's told after these happened, a second apart, also once it's written down and read again. */
    static String tried(String written, long from, What... happened) {
        Deque<Event> d = read(written);
        for (int i = 0; i < happened.length; i++) add(d, from + i * 1000L, happened[i]);
        return told(read(write(d)));
    }
}
