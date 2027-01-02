package com.vesper.home;

import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.service.dreams.DreamService;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Ambient as the TV's own screensaver (1.7.0): Android starts it when the TV has been idle, whatever app was in
 * front, also on a TV where Vesper isn't the home screen. It shows what Home's Ambient shows: your own wallpapers
 * when Home uses those, otherwise the spotlight's titles (from what Home already saved, with the TMDB key you
 * have), a new one every minute, with the clock and the title's name. With "Art-Frame backdrop rotation" off it's
 * a clock that travels over black. Started over Vesper's Home, it goes on with the picture that's up there. Left and
 * Right turn the pictures, any other button ends it, as with the TV's own; over Home, OK also opens the title on
 * screen there (1.7.1).
 *
 * It follows the two Ambient switches in Home & ambient. Which screensaver the TV uses is Android's setting:
 * Settings, Home & ambient, TV screensaver hands it to Vesper and back.
 *
 * Nothing here may stop Vesper: this runs in Home's process, so every entry point is guarded, and what goes wrong
 * ends the screensaver (or leaves a black screen) instead.
 */
public class AmbientDream extends DreamService {
    private static final String TAG = "VesperAmbient";
    private static final int FADE_MS = 2500, STEP_MS = 700; // a minute's own turn, and the one you asked for: as in Home's Ambient

    private final Object owner = new Object(), slot = new Object();
    private final Ambient.Deck<String> photos = new Ambient.Deck<>(new java.util.Random());
    private final Ambient.Deck<Nuvio.Item> titles = new Ambient.Deck<>(new java.util.Random());
    /** Each film's pictures: the normal one, then its clean alternate when it comes around again (1.9.0). */
    private final FilmPictures pictures = new FilmPictures();
    private SharedPreferences prefs;
    private FrameLayout root, art;
    private HeroWall wall;
    private LinearLayout clockBox;
    private TextView clock, date;
    /** The name or logo of the film on screen (1.9.2: as on Home). */
    private AmbientTitle credit;
    /** The album cover instead of the pictures while music plays, when chosen (1.9.4). */
    private AmbientCover cover;
    private boolean dreaming, timeRxOn, clock24, artShown;
    /** Only a small clock on black (1.10.1); null: not resting. And whether a button ended the screensaver. */
    private Rest rest;
    private int source = Ambient.NONE, token, step, retries, wallW = 1920, edge = 64;
    /** The title on screen; null for your own wallpapers, the clock alone, or before the first picture. */
    private Nuvio.Item shown;
    private long startedAt;
    /** The evening look fading in or out (1.9.0), and where it's going. */
    private ValueAnimator toneAnim;
    /** Where the clock and the name are ({@link Calm}). */
    private int place = Calm.LOW;
    /** The soft fades behind the text on a light picture (1.9.0), and which picture's measure may still land. */
    private AmbientFade fade;
    /** Read on the picture worker too: a measure no longer needed is skipped there. */
    private volatile int fadeSeq;
    /**
     * The picture turns (1.9.0, Codex): each new turn counts, even before its picture has come, so an older one still
     * being measured never goes up after it.
     */
    private volatile int artTurn;
    private float toneTo = -1f;
    /** Home, when this starts over it: what it shows goes on here. */
    static final class From {
        final HeroWall wall;
        final HomeActivity.Seen film;
        final String photo;
        final boolean cover;
        final int place;
        final Bitmap look;

        /** {@code film}, {@code photo}: what the picture is of, null for neither; {@code cover}: the album cover is over it; {@code place}: where its Ambient had the clock and the name, -1 for no Ambient; {@code look}: the whole screen. */
        From(HeroWall wall, HomeActivity.Seen film, String photo, boolean cover, int place, Bitmap look) {
            this.wall = wall;
            this.film = film;
            this.photo = photo;
            this.cover = cover;
            this.place = place;
            this.look = look;
        }
    }

    private From from;
    /** Home as it looked, over everything: it fades, so its buttons go and the picture stays. */
    private ImageView before;
    /** What was up, for Left; which way you asked for (0: the minute's own turn); and that press, till it's let go. */
    private final Ambient.Trail<HomeActivity.Seen> seenFilms = new Ambient.Trail<>();
    private final Ambient.Trail<String> seenPhotos = new Ambient.Trail<>();
    private int turnBy;
    private final Held side = new Held();
    /** Your wallpaper that's up. */
    private String shownPhoto;

    /** The title OK asked for, for Home to open once it's back in front. */
    static final Ambient.Pick<Nuvio.Item> PICK = new Ambient.Pick<>();

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        try {
            setInteractive(false); // any button ends it, but Left and Right when there's something to turn to
            setFullscreen(true);
            setScreenBright(true);
            build();
        } catch (Throwable t) {
            Log.w(TAG, "couldn't build it: black instead", t);
            root = null;
            wall = null;
            clockBox = null;
            credit = null;
            cover = null;
            from = null;
            before = null;
            try {
                View black = new View(this);
                black.setBackgroundColor(Color.BLACK);
                setContentView(black);
            } catch (Throwable ignored) {}
        }
    }

    private void build() {
        U.initScreen(this);
        V.init(this);
        prefs = U.prefs(this);
        wallW = Sizes.wallWidth(U.lowRam(this));
        HomeActivity.WALL_W = wallW; // Home's own rule, for when Home hasn't run in this process: Img.fitTo reads it
        Img.fitTo(U.lowRam(this), U.midRam(this));
        clock24 = prefs.getBoolean(U.P_CLOCK_24H, true);
        edge = V.edge(this);

        FrameLayout r = new FrameLayout(this);
        r.setBackgroundColor(Color.BLACK);
        if (prefs.getBoolean(U.P_AMBIENT_ART, true)) {
            // The picture and its shade wait unseen until a first picture is there: until then it's black, not a gradient.
            art = new FrameLayout(this);
            art.setAlpha(0f);
            wall = new HeroWall(this);
            wall.setDriftMs(24000);
            wall.setDriftOff(Motion.reduced(this));
            art.addView(wall, U.flp(U.MATCH, U.MATCH, Gravity.CENTER));
            Shade shade = new Shade(this); // as in Home's Ambient (v1.10.2; it was an even veil over the whole picture)
            shade.set(V.BG, null);
            shade.setAlpha(Ambient.SHADE);
            art.addView(shade, U.flp(U.MATCH, U.MATCH, Gravity.CENTER));
            // With the picture, never on black: dark in a corner only where a light picture needs it (1.9.0)
            fade = new AmbientFade(this, art, art.getChildCount(), U.W, U.H);
            r.addView(art, U.flp(U.MATCH, U.MATCH, Gravity.CENTER));

            credit = new AmbientTitle(this, r, edge, owner);
            from = HomeActivity.handOver(SystemClock.uptimeMillis());
            if (from != null) { // before the first frame: no black in between
                wall.goOn(from.wall);
                art.setAlpha(1f);
                artShown = true;
            }
        }
        if (prefs.getBoolean(U.P_AMBIENT_COVER, false)) cover = new AmbientCover(this, r, up -> guarded(() -> coverTurned(up)));
        if (prefs.getBoolean(U.P_AMBIENT_CLOCK, true)) {
            clockBox = U.col(this);
            clockBox.setGravity(Gravity.END);
            clock = V.text(this, "", 38, 300, V.TEXT);
            clock.setLetterSpacing(0.01f);
            clock.setFontFeatureSettings(V.SAME_DIGITS);
            clock.setShadowLayer(V.dpf(14), 0, V.dpf(2), 0xB3000000);
            clockBox.addView(clock, U.llp(U.WRAP, U.WRAP)); // its own width, not the date's (1.9.0: see Home's Ambient)
            date = V.text(this, "", 11, 500, U.alpha(V.TEXT, 0.65f));
            date.setShadowLayer(V.dpf(10), 0, V.dpf(1.5f), 0xB3000000);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
            dlp.topMargin = V.dp(4);
            clockBox.addView(date, dlp);
            clockBox.setAlpha(0.80f);
            r.addView(clockBox, U.flp(U.WRAP, U.WRAP, Gravity.TOP | Gravity.START));
            // The time got wider or narrower, or the first layout: keep it in its place, without a glide
            clockBox.addOnLayoutChangeListener((v, l, t, rt, b, ol, ot, or, ob) -> {
                if (rt - l != or - ol || b - t != ob - ot) guarded(() -> placeClock(false));
            });
        }
        if (from != null && from.look != null) {
            before = V.image(this, ImageView.ScaleType.FIT_XY);
            before.setImageBitmap(from.look);
            r.addView(before, U.flp(U.MATCH, U.MATCH, Gravity.CENTER));
        }
        setContentView(r);
        root = r;
    }

    @Override public void onDreamingStarted() {
        super.onDreamingStarted();
        guarded(this::start);
    }

    /**
     * Left and Right turn the pictures, or the songs under an album cover, as in Home's Ambient. Every other button ends the
     * screensaver (Android does that); OK over Vesper's Home leaves word which title to open.
     */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        final boolean[] ours = {false};
        guarded(() -> {
            if (!dreaming) return;
            int press = Ambient.press(e.getAction(), e.getKeyCode(), e.getRepeatCount());
            if (side.rest(e.getAction(), e.getKeyCode(), e.getRepeatCount())) {
                ours[0] = true;
            } else if (press == Ambient.TURNS) {
                ours[0] = turn(e.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
                if (ours[0]) side.take(e.getKeyCode());
            } else if (press == Ambient.OPENS && shown != null && (cover == null || !cover.seen())
                    && Ambient.overHome(HomeActivity.inFront, HomeActivity.leftFrontAt, startedAt)) {
                PICK.offer(shown, SystemClock.uptimeMillis());
            }
        });
        return ours[0] || super.dispatchKeyEvent(e);
    }

    /** Left ({@code by} -1): the picture, or the song, before; Right (1): the next one. False: there's none to turn to. */
    private boolean turn(int by) {
        if (rest != null) return false;
        if (coverUp()) return cover.skip(by);
        if (wall == null || (source == Ambient.TITLES ? titles.size() : source == Ambient.PHOTOS ? photos.size() : 0) < 2) return false;
        turnBy = by;
        nextArt();
        U.MAIN.removeCallbacks(minute); // from here on it's a minute again
        U.MAIN.postDelayed(minute, Ambient.ART_MS);
        return true;
    }

    private void start() {
        if (root == null) return;
        Img.trim(getApplicationContext()); // the picture cache keeps to its size here too: the screensaver can run for days (1.9.0)
        dreaming = true;
        shown = null;
        startedAt = SystemClock.uptimeMillis();
        final int t = ++token;
        step = 0;
        retries = 0;
        updateClock();
        if (!timeRxOn) {
            IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
            f.addAction(Intent.ACTION_TIME_CHANGED);
            f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            registerReceiver(timeRx, f);
            timeRxOn = true;
        }
        U.MAIN.removeCallbacks(minute);
        U.MAIN.postDelayed(minute, Ambient.ART_MS);
        final From home = from;
        from = null; // Home's own from here on
        Rest.WATCH.begin(this, SystemClock.elapsedRealtime());
        if (Rest.WATCH.resting()) { // Home's Ambient was: it stays dark
            beforeGone();
            rest(0);
            return;
        }
        if (cover != null) cover.start();
        if (wall == null) return; // the clock alone
        followEvening(true); // after sunset the pictures are dimmer and warmer, as on Home, from the first one (1.9.0)
        wall.resume();
        if (home != null) goOn(home);
        final Context app = getApplicationContext();
        final boolean photosMode = Wallpapers.MODE_PHOTOS.equals(prefs.getString(Wallpapers.P_MODE, Wallpapers.MODE_TITLES));
        // a list of your own (Settings › Titles from) needs no TMDB key
        final boolean key = !TextUtils.isEmpty(Streaming.tmdbKey(app)) || SpotSource.own(app);
        U.IO.execute(() -> {
            List<String> ids = new ArrayList<>();
            final List<Nuvio.Item> list = new ArrayList<>();
            int src = Ambient.NONE;
            try {
                ids = Wallpapers.ids(app);
                src = Ambient.source(true, photosMode, ids.size(), key);
                if (src == Ambient.TITLES) {
                    // The same titles as Home's spotlight; mostly from what Home saved, the network only when that's old
                    for (Nuvio.Item it : SpotSource.forScreensaver(app)) if (SpotSource.picture(it) != null) list.add(it);
                    if (list.isEmpty()) src = Ambient.withoutTitles(ids.size());
                }
            } catch (Throwable e) {
                Log.w(TAG, "no pictures", e);
                src = Ambient.NONE;
            }
            final int found = src;
            final List<String> foundIds = ids;
            U.MAIN.post(() -> guarded(() -> {
                if (!dreaming || t != token) return;
                source = found;
                photos.set(foundIds);
                titles.set(list);
                if (!artShown) nextArt(); // else Home's picture has its minute first
            }));
        });
    }

    /** How long Home's buttons take to go: as when Home's own Ambient comes. */
    private static final int GO_MS = 900;
    /** Home showed an album cover: so long its look waits for the same one here. */
    private static final int COVER_MS = 1500;

    /** Home's look waits this long at most for the clock and the name to know their place. */
    private static final int LOOK_MS = 500;

    /** Home's picture is up already: its name and the soft fades come, and Home's look goes. */
    private void goOn(From home) {
        shown = home.film == null ? null : home.film.it;
        shownPhoto = home.photo;
        seenFilms.add(home.film, 1);
        seenPhotos.add(home.photo, 1);
        if (home.place >= 0) place = home.place; // under Home's look already
        placeClock(false);
        final int wait = home.cover && cover != null ? COVER_MS : 0;
        U.MAIN.postDelayed(beforeGoes, Math.max(wait, LOOK_MS));
        final Bitmap up = wall.current();
        final int seq = ++fadeSeq;
        U.ART.execute(() -> {
            if (seq != fadeSeq) return;
            final Calm need = AmbientFade.measure(up, U.W, U.H);
            U.MAIN.post(() -> guarded(() -> {
                if (!dreaming || seq != fadeSeq || fade == null) return;
                stand(shown, need, GO_MS, home.place);
                placeClock(before == null || before.getAlpha() < 1f); // under Home's look nobody sees it move
                fade.show(need, GO_MS);
                if (before == null || wait > 0) return;
                U.MAIN.removeCallbacks(beforeGoes);
                beforeGoes.run();
            }));
        });
    }

    /** The name comes up and the clock goes where this picture is calm; {@code known}: where that is, when Home knew already. */
    private void stand(Nuvio.Item item, Calm look, int fadeMs, int known) {
        boolean name = !AmbientTitle.line(item).isEmpty();
        place = known >= 0 ? known : look.place(clockBox != null, name, name && credit.turn() ? Calm.HIGH : Calm.LOW);
        credit.show(item, fadeMs, Calm.nameOnTop(place));
        fade.stands(place, name);
    }

    private final Runnable beforeGoes = () -> guarded(() -> {
        if (before != null) before.animate().alpha(0f).setDuration(GO_MS).withEndAction(this::beforeGone).start();
    });

    /** Its memory goes with it. */
    private void beforeGone() {
        U.MAIN.removeCallbacks(beforeGoes);
        if (before == null) return;
        ImageView was = before;
        before = null;
        was.animate().cancel();
        was.setImageBitmap(null);
        was.setVisibility(View.GONE);
    }

    /** Every minute: the clock moves on and the next picture comes. */
    private final Runnable minute = new Runnable() {
        @Override public void run() {
            guarded(() -> {
                if (!dreaming) return;
                step++;
                if (rest != null) {
                    rest.move(step);
                    U.MAIN.postDelayed(this, Ambient.ART_MS);
                    return;
                }
                if (Rest.WATCH.tick(prefs.getInt(U.P_AMBIENT_REST, Rest.NEVER), SystemClock.elapsedRealtime(), System.currentTimeMillis(),
                        java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY), Rest.sound(AmbientDream.this))) {
                    rest(Rest.FADE_MS);
                    U.MAIN.postDelayed(this, Ambient.ART_MS);
                    return;
                }
                placeClock(true);
                if (credit != null) credit.nudge(step);
                if (cover != null) cover.nudge(step);
                followEvening(false); // sunset (or sunrise) can pass while it runs
                nextArt();
                U.MAIN.postDelayed(this, Ambient.ART_MS);
            });
        }
    };

    /** Nothing is asked for or drawn any more but the clock; OK opens no film you couldn't see. */
    private void rest(int fadeMs) {
        shown = null;
        artTurn++;
        fadeSeq++;
        pictures.stop();
        U.MAIN.removeCallbacks(retry);
        if (toneAnim != null) toneAnim.cancel();
        boolean still = Motion.reduced(this);
        rest = new Rest(this, root, step, still, fadeMs, () -> U.MAIN.post(() -> guarded(() -> {
            if (rest == null) return;
            Img.cancel(owner);
            if (credit != null) credit.hide(0);
            if (clockBox != null) clockBox.setVisibility(View.GONE);
            if (art != null) art.setVisibility(View.GONE);
            if (wall != null) wall.release();
            Img.clear();
        })));
        if (cover != null) cover.stop(still ? 0 : fadeMs);
    }

    private final Runnable retry = () -> guarded(this::nextArt);

    private boolean coverUp() {
        return cover != null && cover.up();
    }

    /** The album cover came up or went (1.9.4): the pictures behind it stand still, and the clock keeps clear of it. */
    private void coverTurned(boolean up) {
        if (!dreaming || rest != null) return;
        if (up && before != null) {
            U.MAIN.removeCallbacks(beforeGoes);
            beforeGoes.run();
        }
        placeClock(true);
        if (wall == null) return;
        if (up) wall.pause();
        else {
            wall.resume();
            if (!artShown) nextArt(); // none came while the cover was up
        }
    }

    private void nextArt() {
        if (!dreaming || rest != null || wall == null || source == Ambient.NONE || coverUp()) return;
        final int by = turnBy < 0 ? -1 : 1, fadeMs = turnBy == 0 ? FADE_MS : STEP_MS;
        turnBy = 0;
        final HomeActivity.Seen was = source == Ambient.TITLES ? seenFilms.go(by) : null;
        final String wasId = source == Ambient.PHOTOS ? seenPhotos.go(by) : null;
        final Nuvio.Item item = was != null ? was.it : source == Ambient.TITLES ? nextTitle() : null;
        final String id = wasId != null ? wasId : source == Ambient.PHOTOS ? nextPhoto() : null;
        final String uri = item != null ? SpotSource.picture(item) : id != null ? Wallpapers.uri(this, id) : null;
        if (uri == null) return;
        final int t = token;
        final int turn = ++artTurn; // the one before, still being measured, is dropped now
        final Img.Cb done = bm -> guarded(() -> {
            if (!dreaming || t != token || turn != artTurn || wall == null) return;
            if (bm == null) {
                // No first picture yet: try another soon, a few times, instead of a minute of black
                if (!artShown && retries++ < Ambient.RETRIES) {
                    U.MAIN.removeCallbacks(retry);
                    U.MAIN.postDelayed(retry, Ambient.RETRY_MS);
                }
                return;
            }
            final HomeActivity.Seen now = item == null ? null : new HomeActivity.Seen(item, pictures.came());
            showArt(bm, item, turn, fadeMs, () -> {
                shownPhoto = id;
                if (was != null || wasId != null) return;
                pictures.shown(item); // really on the wall: next time round it may take its other picture
                seenFilms.add(now, by);
                seenPhotos.add(id, by);
            });
        });
        if (item != null) pictures.load(getApplicationContext(), item, uri, Sizes.wall(wallW), wallW, owner, slot, was == null ? null : was.picture, done);
        else Img.load(getApplicationContext(), uri, wallW, Img.Lane.HERO, owner, slot, done);
    }

    /** The next film; not the one Home left here. */
    private Nuvio.Item nextTitle() {
        Nuvio.Item it = titles.next();
        return it != null && shown != null && HomeActivity.trendKey(it).equals(HomeActivity.trendKey(shown)) && titles.size() > 1 ? titles.next() : it;
    }

    private String nextPhoto() {
        String id = photos.next();
        return id != null && id.equals(shownPhoto) && photos.size() > 1 ? photos.next() : id;
    }

    /**
     * Home's evening look on the screensaver's pictures (1.9.0), as far as the evening is ({@link V#eveningNow}). Only the pictures: the clock, the name and the credit stay as they are.
     */
    private void followEvening(boolean first) {
        if (wall == null) return;
        float target = V.eveningNow(this);
        if (toneAnim != null && toneAnim.isRunning() && toneTo == target) return; // on its way there already
        int fade = Ambient.toneFade(wall.tone(), target, Motion.reduced(this), first);
        if (fade < 0) return;
        if (toneAnim != null) toneAnim.cancel();
        toneAnim = null;
        toneTo = target;
        if (fade == 0) {
            wall.setTone(target);
            return;
        }
        ValueAnimator a = ValueAnimator.ofFloat(wall.tone(), target);
        a.setDuration(fade);
        a.addUpdateListener(v -> guarded(() -> { if (wall != null) wall.setTone((Float) v.getAnimatedValue()); }));
        toneAnim = a;
        a.start();
    }

    /**
     * A picture for the wall: measured first, then it and its corners' fade come together (1.9.0); dropped if a newer
     * picture or turn ({@code turn}) came meanwhile, or the screensaver ended. {@code up}: run once it's really up.
     */
    private void showArt(final Bitmap bm, final Nuvio.Item item, final int turn, final int fadeMs, final Runnable up) {
        final int seq = ++fadeSeq;
        if (fade == null) { putArt(bm, item, Calm.NONE, fadeMs); up.run(); return; }
        U.ART.execute(() -> {
            if (seq != fadeSeq || turn != artTurn) return; // a newer one came: not measured
            final Calm need = AmbientFade.measure(bm, U.W, U.H);
            U.MAIN.post(() -> guarded(() -> {
                if (!dreaming || seq != fadeSeq || turn != artTurn || wall == null) return;
                putArt(bm, item, need, fadeMs);
                up.run();
            }));
        });
    }

    private void putArt(Bitmap bm, Nuvio.Item item, Calm need, int fadeMs) {
        shown = item;
        if (credit != null && fade != null) stand(item, need, 600, -1);
        if (!artShown) {
            artShown = true;
            wall.show(bm, 1); // in place at once; the whole picture layer fades in from black
            art.animate().alpha(1f).setDuration(FADE_MS).start();
            if (fade != null) fade.show(need, 0); // fades in with the whole layer
        } else {
            wall.show(bm, fadeMs);
            if (fade != null) fade.show(need, fadeMs);
        }
        placeClock(true); // from travelling over black to its corner, or to this picture's calm side
    }

    /** Over a picture: its corner, or the other one below ({@link Calm}), nudged each minute. Alone on black: one of six places across the screen. */
    private void placeClock(boolean animate) {
        if (clockBox == null || root == null || clockBox.getWidth() == 0) return;
        int w = root.getWidth() > 0 ? root.getWidth() : U.W, h = root.getHeight() > 0 ? root.getHeight() : U.H;
        float padX = V.px(edge), padY = V.dp(38);
        float roomX = Math.max(0f, w - 2 * padX - clockBox.getWidth()), roomY = Math.max(0f, h - 2 * padY - clockBox.getHeight());
        final boolean alone = !artShown && !coverUp(), left = !alone && !coverUp() && Calm.clockLeft(place);
        final float x, y;
        if (alone) {
            float[] at = Ambient.roam(step);
            x = padX + at[0] * roomX;
            y = padY + at[1] * roomY;
        } else {
            float[] n = Ambient.nudge(step);
            x = padX + (left ? 0 : roomX) + V.dpf(n[0]);
            y = padY + roomY + V.dpf(n[1]);
        }
        clockBox.animate().cancel();
        final int side = left ? Gravity.START : Gravity.END; // the date under the time, on the edge it stands on
        if (!animate) {
            clockBox.setGravity(side);
            clockBox.setTranslationX(x);
            clockBox.setTranslationY(y);
            clockBox.setAlpha(0.80f);
        } else if (alone || Math.abs(clockBox.getTranslationX() - x) > V.dp(40) || Math.abs(clockBox.getTranslationY() - y) > V.dp(40)) {
            // far away: out, over, in
            clockBox.animate().alpha(0f).setDuration(alone ? 700 : 300).withEndAction(() -> { // over a picture, before a name comes up in that corner
                if (!dreaming) return;
                clockBox.setGravity(side);
                clockBox.setTranslationX(x);
                clockBox.setTranslationY(y);
                clockBox.animate().alpha(0.80f).setDuration(700).start();
            }).start();
        } else {
            clockBox.animate().alpha(0.80f).translationX(x).translationY(y).setDuration(1800).start();
        }
    }

    private void updateClock() {
        if (rest != null) rest.time();
        if (clock == null) return;
        Date now = new Date();
        clock.setText(clock24 ? DateFormat.format("HH:mm", now).toString() : DateFormat.getTimeFormat(this).format(now));
        date.setText(DateFormat.format(Tr.datePattern(java.util.Locale.getDefault(), "EEEE, d MMMM", "EEEEdMMMM"), now));
    }

    private final BroadcastReceiver timeRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            guarded(AmbientDream.this::updateClock);
        }
    };

    @Override public void onDreamingStopped() {
        guarded(this::stop);
        super.onDreamingStopped();
    }

    @Override public void onDetachedFromWindow() {
        guarded(() -> {
            stop();
            letGo();
        });
        super.onDetachedFromWindow();
    }

    /**
     * Android itself keeps a screensaver that has ended, and its window, in memory (its DreamActivityCallbacks; seen on
     * Android 11 and 14, 1 January 2027). So nothing of ours stays on it: no pictures, no views.
     */
    private void letGo() {
        if (wall != null) wall.release();
        if (art != null) art.removeAllViews();
        if (root != null) root.removeAllViews();
        root = art = null;
        wall = null;
        clockBox = null;
        clock = date = null;
        credit = null;
        cover = null;
        fade = null;
        shown = null;
    }

    private void stop() {
        Rest.WATCH.end(this, SystemClock.elapsedRealtime(), true); // whatever ended it (Home isn't heard here): next time the pictures
        dreaming = false;
        rest = null;
        token++;
        fadeSeq++; // a measure still on its way is dropped
        artTurn++;
        from = null;
        beforeGone();
        pictures.stop(); // a film's picture still on its way, or standing by, is dropped
        U.MAIN.removeCallbacks(minute);
        U.MAIN.removeCallbacks(retry);
        if (timeRxOn) {
            timeRxOn = false;
            try {
                unregisterReceiver(timeRx);
            } catch (Throwable ignored) {}
        }
        Img.cancel(owner);
        if (clockBox != null) clockBox.animate().cancel();
        if (art != null) art.animate().cancel();
        if (credit != null) credit.hide(0);
        if (cover != null) cover.stop(0);
        if (toneAnim != null) toneAnim.cancel(); // the evening fade stops with it
        toneAnim = null;
        if (wall != null) wall.pause();
    }

    /** Runs {@code r}; whatever it throws ends the screensaver instead of Vesper. */
    private void guarded(Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            Log.w(TAG, "ending the screensaver", t);
            try {
                dreaming = false;
                token++;
                U.MAIN.removeCallbacks(minute);
                U.MAIN.removeCallbacks(retry);
                finish();
            } catch (Throwable ignored) {}
        }
    }
}
