package com.vesper.home;

import android.view.KeyEvent;

/**
 * The What's new walkthrough (1.9.1, part 2 of the build brief; Kristof, 22 Dec: "Yes build it"): which steps a TV
 * gets, what each button does, how it ends and when it may be offered again. Plain Java, for the host checks;
 * {@link WhatsNew.Card} draws it.
 */
final class Tour {
    private Tour() {}

    /**
     * The steps of 1.9.3: which of your collections show, See all first in a row, a channel by its name, today's games
     * from VesperTV.
     */
    static final int COLLECTIONS = 0, SEE_ALL = 1, CHANNEL = 2, GAMES = 3;

    /** The longest a step's title and its line may be, in any language, so the card fits a TV at every size. */
    static final int MAX_TITLE = 32, MAX_TEXT = 140;

    /** How long an example shows one of its two states before the other. */
    static final long FLIP_MS = 2600;

    /**
     * The steps this TV gets, in order: only what it has. {@code collections}: Nuvio's are here and can show, on the
     * Cinema Dock; {@code rows}: there are rows with See all, from the streaming services (they need the TMDB key) or an
     * add-on; {@code guide}: Live TV is on Home and opens Vesper's own guide; {@code games}: VesperTV shares today's.
     * Finding a channel is also the step where there'd be nothing else to show: the guide is always there to bring back.
     */
    static int[] steps(boolean collections, boolean rows, boolean guide, boolean games) {
        int[] all = new int[4];
        int n = 0;
        if (collections) all[n++] = COLLECTIONS;
        if (rows) all[n++] = SEE_ALL;
        if (guide || n == 0 && !games) all[n++] = CHANNEL;
        if (games) all[n++] = GAMES;
        return java.util.Arrays.copyOf(all, n);
    }

    /** A step's title: the thing's own name, as it's on screen. */
    static int title(int step) {
        switch (step) {
            case COLLECTIONS: return R.string.set_layout_collections;
            case SEE_ALL: return R.string.hm_see_all;
            case CHANNEL: return R.string.gd_find;
            default: return R.string.hm_games;
        }
    }

    static int line(int step) {
        switch (step) {
            case COLLECTIONS: return R.string.wn_collections;
            case SEE_ALL: return R.string.wn_see_all;
            case CHANNEL: return R.string.wn_channel;
            default: return R.string.wn_games;
        }
    }

    // ------------------------------------------------------------------ the buttons

    /** A button that isn't the walkthrough's (volume, Home, sleep, the music), one it keeps but does nothing with, and its own. */
    static final int PASS = 0, KEPT = 1, OK = 2, LEFT = 3, RIGHT = 4, BACK = 5;

    static int key(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_SPACE:
                return OK;
            case KeyEvent.KEYCODE_DPAD_LEFT: return LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return RIGHT;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE:
                return BACK;
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_VOLUME_MUTE:
            case KeyEvent.KEYCODE_MUTE:
            case KeyEvent.KEYCODE_HOME:
            case KeyEvent.KEYCODE_POWER:
            case KeyEvent.KEYCODE_TV_POWER:
            case KeyEvent.KEYCODE_SLEEP:
            case KeyEvent.KEYCODE_SOFT_SLEEP:
            case KeyEvent.KEYCODE_WAKEUP:
            case KeyEvent.KEYCODE_ASSIST:
            case KeyEvent.KEYCODE_VOICE_ASSIST:
            // a game controller's A and B: let through, Android sends them again as OK and Back
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_BUTTON_B:
                return PASS;
            default:
                return Ambient.music(code) ? PASS : KEPT;
        }
    }

    /** What a button did: nothing, another step (or the other of the offer's two buttons), or the end. */
    static final int STAY = 0, MOVED = 1, ENDED = 2;

    /** One walk: the offer (on Home), then the steps. */
    static final class Walk {
        final int[] steps;
        private final boolean onHome;
        /** The place in {@link #steps}; -1 is the offer. */
        private int at;
        private boolean later, over, taken, answered;

        /** {@code onHome}: starts with the offer, else (from Settings) at the first step. */
        Walk(int[] steps, boolean onHome) {
            this.steps = steps;
            this.onHome = onHome;
            at = onHome ? -1 : 0;
        }

        int count() { return steps.length; }
        boolean offer() { return at < 0; }
        /** The place in the row, from 1. */
        int place() { return at + 1; }
        int step() { return steps[at]; }
        boolean last() { return at == steps.length - 1; }
        /** The offer's highlight is on Later (else on See what's new). */
        boolean onLater() { return later; }
        boolean over() { return over; }

        /** The highlight on one of the offer's two buttons (also a screen reader's press on it). */
        void light(boolean onLater) { if (offer()) later = onLater; }

        int press(int key) {
            if (over) return STAY;
            if (key == BACK) {
                answered = true;
                return end();
            }
            if (offer()) {
                if (key == OK) {
                    answered = true;
                    if (later) return end();
                    at = 0;
                    return MOVED;
                }
                if (key != LEFT && key != RIGHT) return STAY;
                boolean was = later;
                later = key == RIGHT;
                return later == was ? STAY : MOVED;
            }
            if (key == LEFT && at > 0) {
                at--;
                return MOVED;
            }
            if (key != OK) return STAY;
            if (last()) return end();
            at++;
            return MOVED;
        }

        private int end() {
            over = true;
            return ENDED;
        }

        /** Something else took over (the Home button, another profile, sleep, another app): it's over, quietly. */
        void takenOver() {
            if (over) return;
            over = true;
            taken = true;
        }

        /** The Home button: an answer, like Back; then it's taken over. */
        void homeButton() { if (!over) answered = true; }

        /**
         * You answered the offer: See what's new, Later, Back or the Home button. Only that keeps it from coming back; one
         * that something else took over is offered again (the Shield, 23 Dec: gone for good behind the screensaver).
         * On Home only: from Settings nothing counts.
         */
        boolean answered() { return onHome && answered; }

        /** The line that says where to find it again: after you ended it yourself on Home. */
        boolean closingLine() { return over && !taken && onHome; }
    }
}
