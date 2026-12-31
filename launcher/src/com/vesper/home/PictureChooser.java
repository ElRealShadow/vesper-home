package com.vesper.home;

import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Choosing another picture for a film (1.10.1): Home steps aside, and Left and Right go through its pictures behind its name.
 * OK keeps the one you see, Back leaves it as it was. The first is Vesper's own choice: keep that one and yours is forgotten.
 * What it does and in which order; Home does the showing ({@link House}). Plain Java, for the host checks.
 */
final class PictureChooser {
    interface House {
        /** Puts the picture up; {@code came} hears whether it could be had. The newest asked for is the only one that answers. */
        void show(String address, boolean own, Consumer<Boolean> came);
        /** Where you are: {@code at} of {@code all}, from 0; 0 is Vesper's own choice. */
        void where(int at, int all);
        /** One you may want next: only fetched. */
        void ahead(String address);
        /** Done, and Home comes back. {@code address}: keep this one, null Vesper's own choice. */
        void keep(String address);
        /** Done, and Home comes back with what it had. */
        void asItWas();
    }

    /** Left or Right held: so long for each picture. */
    static final long HELD_MS = 220;

    private final House house;
    private final List<String> pictures;
    /** The one asked for, and the one you see (null: none of this film's is up yet). */
    private int at;
    private String seen;
    /** The picture asked for is up; OK before that waits for it: you never keep one you haven't seen. */
    private boolean here, wanted, over;
    private int turn;
    private long steppedAt;

    /** {@code from}: the one you have now. {@code up}: it's the one behind Home already. */
    PictureChooser(House house, List<String> pictures, int from, boolean up) {
        this.house = house;
        this.pictures = new ArrayList<>(pictures);
        at = Math.max(0, Math.min(from, pictures.size() - 1));
        if (up) {
            seen = this.pictures.get(at);
            here = true;
            house.where(at, pictures.size());
            ahead(1);
        } else {
            ask(1);
        }
    }

    boolean over() { return over; }

    /** A button while you choose. False: it goes on to Android (volume, the music buttons); nothing else reaches Home. */
    boolean key(int action, int code, int repeat, long now) {
        if (Ambient.press(action, code, repeat) == Ambient.GOES_ON) return false;
        if (over || action != KeyEvent.ACTION_DOWN) return true;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (repeat > 0 && now - steppedAt < HELD_MS) return true;
                steppedAt = now;
                step(code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: case KeyEvent.KEYCODE_BUTTON_A:
                if (repeat > 0) return true; // still held from the menu
                wanted = true;
                if (here) keep();
                return true;
            case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_ESCAPE: case KeyEvent.KEYCODE_BUTTON_B:
                if (repeat == 0) leave();
                return true;
            default:
                return true;
        }
    }

    private void step(int by) {
        if (at + by < 0 || at + by >= pictures.size()) return; // it ends there
        at += by;
        ask(by);
    }

    private void ask(final int by) {
        final int mine = ++turn;
        final String want = pictures.get(at);
        here = wanted = false;
        house.where(at, pictures.size());
        house.show(want, at == 0, came -> {
            if (over || mine != turn) return;
            if (came) {
                seen = want;
            } else { // TMDB doesn't have it any more, or there's no internet: the one you see, and this one isn't offered again
                wanted = false;
                boolean own = at == 0;
                if (!own) pictures.remove(at);
                if (want.equals(seen)) seen = null;
                at = seen == null ? 0 : pictures.lastIndexOf(seen);
                if (seen == null && !own) { // Vesper's own choice stands in for it
                    ask(1);
                    return;
                }
                house.where(at, pictures.size());
            }
            here = seen != null; // nothing of this film came at all: OK keeps nothing, and what you had stays
            if (wanted) keep();
            else if (came) ahead(by);
        });
    }

    private void ahead(int by) {
        if (at + by >= 0 && at + by < pictures.size()) house.ahead(pictures.get(at + by));
    }

    private void keep() {
        over = true;
        house.keep(at == 0 ? null : pictures.get(at));
    }

    /** Back, the Home button, another app or screen in front: nothing is kept. */
    void leave() {
        if (over) return;
        over = true;
        house.asItWas();
    }
}
