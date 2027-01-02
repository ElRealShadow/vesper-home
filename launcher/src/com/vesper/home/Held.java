package com.vesper.home;

import android.view.KeyEvent;

/** A button whose press was taken here: its repeats and its release are too, so nothing else gets half a press. */
final class Held {
    private int code;

    void take(int keyCode) { code = keyCode; }

    /** Not let go yet. */
    boolean down() { return code != 0; }

    /** Whether this event is the rest of that press. */
    boolean rest(int action, int keyCode, int repeat) {
        if (code == 0 || keyCode != code) return false;
        boolean anew = action == KeyEvent.ACTION_DOWN && repeat == 0; // the release got lost
        if (anew || action == KeyEvent.ACTION_UP) code = 0;
        return !anew;
    }
}
