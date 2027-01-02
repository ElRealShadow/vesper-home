package com.vesper.home;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * The setup on screen (1.10): one question at a time, over Home, so the film behind it shows that it works. What's asked,
 * and in what order, is {@link Setup}'s. Every question can be skipped, and Back goes to the one before.
 */
public class SetupActivity extends Activity {
    private static final String EXTRA_PART = "part", EXTRA_AGAIN = "again", EXTRA_PERSON = "person";
    private static final int ASK_HOME = 1, ASK_APPS = 2;
    /** px at 1080p, halved: the width of a question, and of one without a code beside it. */
    private static final float WIDE = 505, WIDER = 760, TEXT = 450;

    /** Asks {@code part}, a number of {@link Setup}. */
    static Intent intent(Context c, int part) { return new Intent(c, SetupActivity.class).putExtra(EXTRA_PART, part); }

    /** Nuvio is connected, and {@code person} is new in Vesper: who is that there? */
    static Intent someone(Context c, String person) { return intent(c, Setup.SOMEONE).putExtra(EXTRA_PERSON, person); }

    /** Goes on where it stopped by itself ({@link Setup#halfway}). */
    static Intent again(Context c) { return intent(c, Setup.part(c)).putExtra(EXTRA_AGAIN, true); }

    private int part;
    private Setup.Q at;
    private Setup.Tv tv;
    /** The questions before this one, the last one first. */
    private final ArrayDeque<Setup.Q> before = new ArrayDeque<>();
    /** It opened by itself, at this question. */
    private boolean again;

    private FrameLayout root;
    private Page page;
    private GlassMenu menu;
    /** Something is on its way: buttons wait. */
    private boolean busy;
    /** Android's settings or another app is in front, sent there from here. */
    private boolean away;

    /** What's behind the code on screen, and what else goes with that. */
    private PhoneSetup phone;
    private boolean stopped;
    private Runnable noPhone;
    /** Simkl or MDBList: the one you chose, or that Settings asked for. */
    private Tracker site;
    /** Nobody came back from the TV's settings: the phone's page doesn't stay open for ever. */
    private final Runnable tooLong = () -> {
        endCode();
        stopped = true;
    };
    private final Runnable sleepAgain = () -> getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

    /** Android's page for the Home app was there: next is the switch. */
    private boolean askedHome;
    /** The Home button's steps were started from your phone: Wireless debugging can be on because of that. */
    private boolean phoneSteps;

    // Nuvio: from signing in until it's connected. Until you've said who is who it's only here, so nothing stays on the TV
    // when you stop, or it goes off: then you sign in again.
    private List<NuvioAccount.Person> inNuvio;
    private NuvioAccount.Pass pass;
    /** Nobody was linked when it began: people were switched off in Vesper. */
    private boolean switchedOff;
    private Setup.People people;
    private NuvioAccount.Person me;
    private int revision, restored;
    /** Who came from Nuvio as someone new, by their number here. */
    private final Set<String> came = new LinkedHashSet<>();
    /** It's connected, and who is who is kept: from here on it's about whoever comes after that. */
    private boolean linked;
    /** Only about this person in Vesper; null: everyone. */
    private String only;
    /** The page about who isn't in Nuvio has been there. */
    private boolean saidSo;
    /** In Nuvio, and asked about already; in Vesper, and you said that they aren't in Nuvio; and linked on that page. */
    private final Set<String> known = new HashSet<>(), notThere = new HashSet<>(), since = new HashSet<>();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.init(this);
        V.init(this);
        root = new FrameLayout(this);
        root.setClipChildren(false);
        if (HomeActivity.onScreen()) root.setBackground(shade());
        else root.setBackgroundColor(V.BG);
        menu = new GlassMenu(this, root);
        setContentView(root);
        part = getIntent().getIntExtra(EXTRA_PART, Setup.ALL);
        only = getIntent().getStringExtra(EXTRA_PERSON);
        tv = Setup.look(this);
        switchedOff = NuvioConnect.status(this) == NuvioConnect.WHO;
        Setup.Q from = b != null || getIntent().getBooleanExtra(EXTRA_AGAIN, false) ? Setup.halfway(this) : null;
        if (b != null && from == null && Setup.stopped(this) != Setup.Q.NEWS) { // Android brings back a screen that was done, or came back once already
            finish();
            return;
        }
        if (from != null) {
            again = true;
            if (Setup.stopped(this) == Setup.Q.PHONE) phoneSteps = true;
        }
        ask(from != null ? from : Setup.first(part, tv));
    }

    /** Dark at the left, where the words are, and at the bottom; the film stays at the right. */
    private static LayerDrawable shade() {
        return new LayerDrawable(new GradientDrawable[] {
                new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0xED05070D, 0xE005070D, 0xB805070D, 0x4D05070D, 0x1F05070D}),
                new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[] {0xB305070D, 0x2605070D, 0x0005070D, 0x0005070D})});
    }

    // ------------------------------------------------------------------ from one question to the next

    private void ask(Setup.Q q) {
        endCode();
        noPress();
        menu.dismiss(false); // what you were typing for the last one
        if (inNuvio == null && (Setup.asksPeople(q) || q == Setup.Q.OTHER || q == Setup.Q.PINS)) q = Setup.Q.SIGN_IN; // the TV was off in between
        at = q;
        Setup.save(this, part, q, again);
        switch (q) {
            case NEWS: news(); break;
            case KEY: key(); break;
            case SAVED:
                new Page(Tr.s(R.string.su_basics), Tr.s(R.string.su_saved)).text(Tr.s(R.string.su_saved_text))
                        .button(Tr.s(R.string.su_go_on), () -> go(true)).show();
                break;
            case APP: whichApp(); break;
            case READY: ready(); break;
            case ACCOUNT: account(); break;
            case STREMIO: stremio(null); break;
            case JELLYFIN: jellyfin(); break;
            case WATCH: watch(); break;
            case FOUND:
            case SEEN: seen(1); break;
            case SITES: sites(); break;
            case SITE: site(); break;
            case SIGN_IN: signIn(); break;
            case OTHER:
                nuvio(Tr.s(R.string.su_other)).text(Tr.s(R.string.su_other_text))
                        .button(Tr.s(R.string.su_yes_on), this::who).button(Tr.s(R.string.su_not_now), this::nobody).show();
                break;
            case PINS:
                nuvio(Tr.s(R.string.su_all_pins)).text(Tr.s(R.string.nc_all_pins))
                        .button(Tr.s(R.string.su_go_on), this::nobody).show();
                break;
            case YOU:
            case WHO:
            case ADD:
            case RIGHT:
            case REST: who(); break;
            case SOMEONE: someone(); break;
            case ONE: oneList(); break;
            case LISTS: lists(); break;
            case HOME:
                new Page(Tr.s(R.string.su_like), Tr.s(R.string.su_home)).text(Tr.s(R.string.su_home_text))
                        .button(Tr.s(R.string.su_yes), () -> go(true)).button(Tr.s(R.string.su_not_now), () -> go(false)).show();
                break;
            case SWITCH: homeSwitch(); break;
            case PHONE:
                Page p = new Page(Tr.s(R.string.su_like), Tr.s(R.string.su_phone)).text(Tr.s(R.string.su_phone_text))
                        .button(Tr.s(R.string.later), () -> go(false));
                code(p, new PhoneSetup(this, PhoneSetup.HOME, new PhoneSetup.Listener() {
                    @Override public void onEvent(String msg) {}
                    @Override public void onStatus(String status) { found(); }
                }), "", false);
                p.show();
                break;
            case MISSED: missed(); break;
            default: done();
        }
    }

    /** You left it: whatever was still on its way counts no more. */
    private boolean gone() { return isFinishing() || isDestroyed(); }

    /** The answer to this question: yes (or a choice), or no. */
    private void go(boolean yes) {
        if (gone() || busy) return; // the next page is on its way
        seenNews();
        tv = Setup.look(this);
        Setup.Q next = Setup.next(at, yes, part, tv);
        if (next == null) {
            end();
            return;
        }
        if (Setup.comesBack(at)) before.push(at);
        again = false;
        ask(next);
    }

    /** The first page came by itself, and you answered it: like What's new's card, it doesn't come back. */
    private void seenNews() { if (at == Setup.Q.NEWS && Setup.newsDue(this)) WhatsNew.markSeen(this); }

    @Override public void onBackPressed() {
        if (menu.handleBack() || busy) return;
        if (at == Setup.Q.ONE || at == Setup.Q.SOMEONE || at == Setup.Q.LISTS && linked) go(false); // by now it's connected: the same as keeping them apart, or not now
        else if (at == Setup.Q.REST) ask(Setup.Q.YOU);
        else if (Setup.asksPeople(at) && people != null && people.back()) who();
        else if (linked && Setup.asksPeople(at)) {
            if (saidSo || part != Setup.SOMEONE) ask(Setup.Q.SOMEONE);
            else end();
        }
        else if (Setup.asksPeople(at) || at == Setup.Q.PINS || at == Setup.Q.OTHER) {
            forget();
            back();
        } else if (at == Setup.Q.READY || at == Setup.Q.DONE || at == Setup.Q.MISSED) end();
        else if (at == Setup.Q.NEWS) later();
        else back();
    }

    private void back() {
        if (busy) return; // it's being connected
        again = false;
        tv = Setup.look(this);
        while (!before.isEmpty() && Setup.past(before.peek(), part, tv)) before.pop();
        if (before.isEmpty()) end();
        else ask(before.pop());
    }

    /** That was it, or you've had enough: Home, or Settings, where it was opened. */
    private void end() {
        if (isFinishing()) return;
        endCode();
        String on = at == Setup.Q.DONE ? "" : leftOn(); // that page said it
        if (on.isEmpty()) on = bye;
        Setup.over(this);
        forget();
        if (!on.isEmpty()) Toast.makeText(this, on, Toast.LENGTH_LONG).show(); // this screen goes, and a Say with it
        finish();
    }

    /** It's on the screen: Home pressed now is pressed here. */
    static boolean up;

    @Override protected void onStart() {
        super.onStart();
        up = true;
        U.MAIN.removeCallbacks(tooLong);
        if (phone != null) phone.onTv = true;
        if (stopped) { // the TV was off: a new code
            stopped = false;
            ask(at);
        }
    }

    @Override protected void onStop() {
        super.onStop();
        up = false;
        if (at == Setup.Q.SITE) stopped = true; // its code isn't asked about any more
        if (phone == null) return;
        if (at == Setup.Q.PHONE) { // its steps are in the TV's own settings
            phone.onTv = false;
            if (phone.homeStarted && !isFinishing()) leaves(); // your phone sent you there
            U.MAIN.postDelayed(tooLong, 900_000);
            return;
        }
        endCode();
        stopped = true;
    }

    @Override protected void onResume() {
        super.onResume();
        HomeActivity.underSettings();
        if (at == Setup.Q.SWITCH || at == Setup.Q.PHONE) {
            if (HomeUnlock.serviceOn(this)) go(true);
            else if (away && at == Setup.Q.SWITCH) homeSwitch(); // what's still missing
        } else if (away && at == Setup.Q.MISSED) {
            tv = Setup.look(this);
            again = pressed = false;
            ask(HomeUnlock.serviceOn(this) ? Setup.Q.DONE : at); // on now: press it once more
        } else if (asking) {
            U.MAIN.removeCallbacks(runsYet);
            U.MAIN.postDelayed(runsYet, RUNS_MS);
        } else if (away && (at == Setup.Q.SEEN || at == Setup.Q.FOUND || at == Setup.Q.STREMIO)) {
            ask(at);
        }
        Setup.away(this, away = false); // also when Android closed this one while you were there
    }

    /** Something to say as this screen goes. */
    private String bye = "";

    /** Someone else's screen comes now, and Home pressed there isn't an answer. */
    private void leaves() {
        Setup.save(this, part, at, again = false); // so it comes back here, also if it came by itself before
        Setup.away(this, away = true);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        noPress();
        endCode();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        return U.isNetflixButton(e) || super.dispatchKeyEvent(e);
    }

    // ------------------------------------------------------------------ the basics

    private void key() {
        Page p = new Page(Tr.s(R.string.su_basics), Tr.s(R.string.su_pictures)).text(Tr.s(R.string.su_key) + " " + Tr.s(R.string.su_key_scan))
                .button(Tr.s(R.string.nc_type_here), this::typeKey).button(tv.ready() ? Tr.s(R.string.su_not_now) : Tr.s(R.string.su_skip), () -> go(false));
        code(p, new PhoneSetup(this, PhoneSetup.KEY, new PhoneSetup.Listener() {
            @Override public void onEvent(String msg) {
                if (gone() || at != Setup.Q.KEY) return;
                V.init(SetupActivity.this); // a backup can bring another size
                found();
                if (phone != null && phone.gaveKey && Setup.look(SetupActivity.this).ready()) go(true); // not for a picture or an app's icon from the big page
                else Say.show(SetupActivity.this, msg, Toast.LENGTH_LONG);
            }
            @Override public void onStatus(String status) { found(); }
        }), "", true);
        p.show();
    }

    private void typeKey() {
        menu.prompt(Tr.s(R.string.su_pictures), Tr.s(R.string.tmdb_message), Tr.s(R.string.tmdb_hint), "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, false, Tr.s(R.string.save), Tr.s(R.string.tmdb_checking), Setup.keyTyped(this, () -> go(true)));
    }

    private void whichApp() {
        Page p = new Page(Tr.s(R.string.su_basics), Tr.s(R.string.su_which_app)).text(Tr.s(R.string.su_which_app_text));
        for (String pkg : U.installedPlayerPkgs(this)) p.button(U.playerLabel(this, pkg), () -> {
            U.choosePlayer(this, pkg);
            Setup.chose(this);
            go(true);
        });
        p.show();
    }

    private void ready() {
        int more = Setup.more(tv);
        String player = player(), can = player.isEmpty() ? Tr.s(R.string.su_ready_no_app) : Tr.s(R.string.su_ready_app, U.playerLabel(this, player));
        Page p = new Page(Tr.s(R.string.su_basics), Tr.s(R.string.su_ready));
        if (more == Setup.NOTHING) {
            p.text(can).button(Tr.s(R.string.su_to_home), () -> go(false)).show();
            return;
        }
        p.text(can + " " + (more == Setup.BOTH ? Tr.s(R.string.su_ask_both) : more == Setup.ONLY_APPS ? Tr.s(R.string.su_ask_apps) : Tr.s(R.string.su_ask_home)))
                .button(Tr.s(R.string.su_yes_on), () -> go(true)).button(Tr.s(R.string.su_not_now), () -> go(false))
                .note(Tr.s(R.string.su_later, where())).show();
    }

    /** The app that plays films here, or "". */
    private String player() { return U.installedPlayerPkgs(this).isEmpty() ? "" : U.playerPkg(this); }

    /** "Settings → Setup". */
    private static String where() { return PhoneSetup.path(R.string.search_rail_page, R.string.page_setup); }

    // ------------------------------------------------------------------ the apps you already use

    /** After the update, and from Settings: everything that can be connected, and how each is now. */
    private void news() {
        final String here = Tr.s(R.string.su_on_tv), on = Tr.s(R.string.nc_on), none = null;
        final String me = Profiles.activeId(this);
        final boolean stremio = Setup.comes(Setup.Q.STREMIO, Setup.NEWS, tv); // a Fire TV shares nothing Vesper can see
        final Page p = new Page(fromHome() ? Tr.s(R.string.su_new, "1.10") : Tr.s(R.string.su_your_apps), Tr.s(R.string.su_new_title)).text(Tr.s(R.string.su_new_text));
        p.group(Tr.s(R.string.su_with)).app("Nuvio", 0xFF6A55E0, Tr.s(R.string.su_new_nuvio), NuvioConnect.status(this) == NuvioConnect.ON ? on : tv.nuvio ? here : none);
        if (stremio) p.app("Stremio", 0xFF8A4FD3, Tr.s(R.string.su_new_stremio), tv.stremioHere ? here : none);
        p.app("Jellyfin", 0xFF2B8FB8, Tr.s(R.string.su_new_opens), tv.jellyfinHere ? here : none);
        if (tv.sites) p.group(Tr.s(R.string.su_track));
        if (Tracker.SIMKL.here()) p.app(Tracker.SIMKL.name, 0xFF3C4453, Tr.s(R.string.su_new_site), Tracker.SIMKL.status(this, me) == NuvioConnect.ON ? on : none);
        if (Tracker.MDBLIST.here()) p.app(Tracker.MDBLIST.name, 0xFF3A78D6, Tracker.SIMKL.here() ? Tr.s(R.string.su_new_same, Tracker.MDBLIST.name) : Tr.s(R.string.su_new_site), Tracker.MDBLIST.status(this, me) == NuvioConnect.ON ? on : none);
        p.button(Tr.s(R.string.su_show), () -> go(true)).button(fromHome() ? Tr.s(R.string.later) : Tr.s(R.string.su_not_now), this::later).show();
        if (tv.stremio && tv.allowed) U.IO.execute(() -> { // its titles come along already: said as soon as that's known
            if (!StremioRow.now(getApplicationContext()).isEmpty()) U.MAIN.post(() -> { if (!gone() && page == p) p.now("Stremio", on); });
        });
    }

    /** Not now: where it is from now on. */
    private void later() {
        if (gone()) return;
        seenNews();
        if (fromHome()) bye = Tr.s(R.string.su_later, where()); // in Settings you're where it is
        end();
    }

    /** A page about one app you use, and about no other; in the guide with how far you are. */
    private Page guide(String title) {
        final String head = at == Setup.Q.SITES ? Tr.s(R.string.su_track) : Tr.s(R.string.su_with);
        final int[] n = part == Setup.NEWS ? Setup.place(at, tv) : null;
        return new Page(n == null ? head : head + "  \u00b7  " + Tr.s(R.string.count_of_max, n[0], n[1]), title);
    }

    /** Nothing to answer on this one. */
    private void next(Page p) { p.button(Tr.s(R.string.wn_next), () -> go(false)).show(); }

    /** The service ended the sign-in. */
    private void again(String why, Runnable yes) { guide(Tr.s(R.string.nc_again)).text(why).button(Tr.s(R.string.nc_sign_in), yes).button(Tr.s(R.string.su_not_now), () -> go(false)).show(); }

    private void account() {
        final int now = NuvioConnect.status(this);
        if (now == NuvioConnect.SIGN_IN) again(Tr.s(R.string.nc_again_help), () -> go(true));
        else if (now == NuvioConnect.ON) {
            askLists();
            next(guide(Tr.s(R.string.su_is_on, "Nuvio")).text(Tr.s(R.string.su_nuvio_on))
                .picture(SetupPicture.WHO, Tr.s(R.string.su_on_who)).picture(SetupPicture.ON_HOME, Tr.s(R.string.su_on_own)).picture(SetupPicture.LIST, Tr.s(R.string.su_on_list)).note(many() ? Tr.s(R.string.su_tip) : Tr.s(R.string.su_change_in, PhoneSetup.path(R.string.search_rail_page, R.string.page_setup, R.string.su_your_apps))));
        } else guide(Tr.s(R.string.su_nuvio)).text(Tr.s(R.string.su_nuvio_text))
                .picture(SetupPicture.SCAN, Tr.s(R.string.su_pic_scan)).picture(SetupPicture.SIGN_IN, Tr.s(R.string.su_pic_sign)).picture(SetupPicture.WHO, Tr.s(R.string.su_pic_who))
                .button(Tr.s(R.string.su_yes_connect), () -> go(true)).button(no(), () -> go(false)).show();
    }

    /** "No, next"; from Settings there's nothing next. */
    private String no() { return part == Setup.ALL || part == Setup.NEWS ? Tr.s(R.string.su_no_next) : Tr.s(R.string.su_not_now); }

    /** What Home shows under Continue watching now, for whoever is on. Off the main thread. */
    private Nuvio.Result onHome() { return HomeActivity.readContinue(getApplicationContext(), U.nuvioPkg(this), U.prefs(this).getBoolean(U.P_HERO_FILL, true), new Streaming.Look(false)); }

    /** "It can take some seconds." */
    private Page looking(String head, boolean yes) {
        Page p = new Page(head, Tr.s(R.string.cw_continue_watching)).text(Tr.s(R.string.su_looking)).button(Tr.s(R.string.su_go_on), () -> go(yes));
        p.show();
        return p;
    }

    /**
     * What you're watching there needs the TV's Allow, and nothing else. Given before? Then it's on Home already, or Stremio has
     * nothing yet. {@code looking}: the page that said it's being looked at, when Home was still waiting for its row; it's the last look then.
     */
    private void stremio(final Page looking) {
        final String name = tv.stremioHere ? U.playerLabel(this, U.STREMIO) : "Stremio";
        final Tracker by = tv.stremioHere && !tv.stremio && !tv.stremioOff ? Tracker.of(this, Profiles.activeId(this)) : null;
        if (by != null) { // it plays your films, and its own list isn't on Home
            next(guide(Tr.s(R.string.su_plays_yours, name)).text(Tr.s(R.string.su_in_place, by.name, name)).picture(SetupPicture.ON_HOME, null));
            return;
        }
        if (!tv.stremioHere || !tv.allowed) {
            final Page how = guide(tv.stremioHere ? Tr.s(R.string.su_do_you, name) : Tr.s(R.string.su_too, name)).text(Tr.s(R.string.su_stremio_text, name))
                    .picture(SetupPicture.KEEPS, Tr.s(R.string.su_pic_keeps, name)).picture(SetupPicture.ALLOW, Tr.s(R.string.su_pic_allow)).picture(SetupPicture.ON_HOME, Tr.s(R.string.su_pic_home));
            if (!tv.stremioHere) next(how.note(Tr.s(R.string.su_not_here, name, where())));
            else how.button(Tr.s(R.string.su_yes_show), this::askApps).button(no(), () -> go(false)).show();
            return;
        }
        final Page p = looking != null ? looking : looking(name, false); // titles it doesn't know yet are looked up: that can take a while
        U.HERE.execute(() -> {
            final Nuvio.Result r = onHome();
            final boolean shares = !StremioRow.now(getApplicationContext()).isEmpty();
            U.MAIN.post(() -> {
                if (gone() || page != p) return;
                boolean there = false;
                for (Nuvio.Item it : r.continueWatching) there |= it.account == null && U.STREMIO.equals(it.pkg);
                if (there) next(guide(Tr.s(R.string.su_on_your_home, name)).text(Tr.s(R.string.su_by_itself)).picture(SetupPicture.ON_HOME, null));
                else if (r.again && looking == null) U.MAIN.postDelayed(() -> { if (!gone() && page == p) stremio(p); }, StremioRow.WAIT); // it empties its row for a moment to fill it again
                else if (!shares) nothing(U.STREMIO, Tr.s(R.string.su_once, name));
                else next(guide(Tr.s(R.string.su_is_on, name)).text(Tr.s(R.string.su_by_itself)).picture(SetupPicture.ON_HOME, null)); // the same ones as in Nuvio, or someone else's
            });
        });
    }

    /** Should your films open there? What you're watching in it comes along by itself, so that isn't asked. */
    private void jellyfin() {
        final String it = tv.jellyfinHere ? U.playerLabel(this, U.JELLYFIN) : "Jellyfin";
        if (!tv.jellyfin) { // it plays them already, or isn't here: nothing to choose
            next(guide(tv.jellyfinHere ? Tr.s(R.string.su_plays_yours, it) : Tr.s(R.string.su_too, it)).text(Tr.s(R.string.su_jellyfin_can))
                    .picture(SetupPicture.FILM, Tr.s(R.string.su_pic_film)).picture(SetupPicture.OPEN, Tr.s(R.string.su_pic_open, Tr.s(R.string.open_in, it))).picture(SetupPicture.SEARCH, Tr.s(R.string.su_pic_found))
                    .note(tv.jellyfinHere ? null : Tr.s(R.string.su_not_here, it, where())));
            return;
        }
        final String now = U.playerLabel(this, player());
        guide(Tr.s(R.string.su_open_ask, it)).text(Tr.s(R.string.su_jellyfin_text, now))
                .picture(SetupPicture.FILM, Tr.s(R.string.su_pic_film)).picture(SetupPicture.OPEN, Tr.s(R.string.su_pic_open, Tr.s(R.string.open_in, it))).picture(SetupPicture.SEARCH, Tr.s(R.string.su_pic_found))
                .button(Tr.s(R.string.su_keep, now), () -> go(false)).button(Tr.s(R.string.su_yes_app, it), () -> {
                    U.choosePlayer(this, U.JELLYFIN);
                    go(true);
                }).note(Tr.s(R.string.su_both, Tr.s(R.string.open_with))).show();
    }

    private void watch() {
        guide(Tr.s(R.string.su_watch)).text(Tr.s(R.string.su_watch_text, U.playerLabel(this, tv.list == null ? player() : tv.list)))
                .button(Tr.s(R.string.su_yes_show), this::askApps).button(no(), () -> go(false)).show();
    }

    /** Whom the question about Simkl and MDBList was about; null: nobody was asked yet. A backup from your phone can bring others meanwhile. */
    private String whom;

    private static String whom(String person, int rev, int backups) { return person + " " + rev + " " + backups; }

    /** One of the two, for whoever is on; what it takes the place of stands above the answers, and OK in passing is no. */
    private void sites() {
        whom = whom(Profiles.activeId(this), Profiles.revision(this), Backup.restoreGeneration());
        final Tracker had = part == Setup.NEWS ? Tracker.of(this, Profiles.activeId(this)) : null;
        if (had != null) {
            if (had.status(this, Profiles.activeId(this)) == NuvioConnect.SIGN_IN) again(Tr.s(R.string.sk_again_help, had.name), () -> {
                site = had;
                to(Setup.Q.SITE);
            });
            else next(guide(Tr.s(R.string.su_is_on, had.name)).text(Tr.s(R.string.su_site_on)).picture(SetupPicture.ON_HOME, null).note(alone()));
            return;
        }
        final String own = player();
        final boolean linked = Setup.linked(this, Profiles.activeId(this)); // whoever is on, not anyone here
        List<String> lists = new ArrayList<>();
        if (linked) lists.add("Nuvio");
        if (!own.isEmpty() && !(linked && U.isNuvioPkg(own))) lists.add(U.playerLabel(this, own));
        String place = lists.isEmpty() ? "Nuvio" : Setup.names(lists);
        Page p = guide(Tr.s(R.string.su_sites_ask)).text(linked ? Tr.s(R.string.su_sites_linked, place) : Tr.s(R.string.su_sites_text, place))
                .picture(SetupPicture.SCAN, Tr.s(R.string.su_pic_scan)).picture(SetupPicture.YES, Tr.s(R.string.su_pic_yes)).picture(SetupPicture.ON_HOME, Tr.s(R.string.su_pic_home))
                .button(Tr.s(R.string.su_no_thanks), () -> go(false));
        for (Tracker t : Tracker.ALL) if (t.here() && t.status(this, Profiles.activeId(this)) != NuvioConnect.ON) p.button(t.name, () -> {
            site = t;
            to(Setup.Q.SITE);
        });
        p.note(alone()).show();
    }

    /** That it's for whoever is on; null: there's nobody else. */
    private String alone() { return Profiles.hasProfiles(this) ? Tr.s(R.string.su_alone, Profiles.active(this).name) : null; }

    /** The code for your phone, and for as long as it's on screen the question whether you said yes there. */
    private void site() {
        final int rev = Profiles.revision(this), backups = Backup.restoreGeneration();
        final String person = Profiles.activeId(this); // after those two, and read once: with someone else on in between, connect() says no
        if (whom != null && !whom.equals(whom(person, rev, backups))) { // someone else is on by now, and the question named a person
            if (before.peek() == Setup.Q.SITES) before.pop();
            ask(Setup.Q.SITES);
            return;
        }
        whom = whom(person, rev, backups);
        if (site == null) site = Tracker.ALL[Math.max(0, part - Setup.SITE)];
        final Tracker t = site;
        final Tracker had = Tracker.of(this, person);
        final Page p = new Page(t.name, Tr.s(R.string.su_connect, t.name)).text(had == null || had == t ? Tr.s(R.string.sk_text) : Tr.s(R.string.sk_text) + " " + Tr.s(R.string.sk_instead, had.name))
                .button(Tr.s(R.string.su_not_now), this::notNow);
        p.side();
        p.show();
        U.IO.execute(() -> {
            Tracker.Code code = null;
            Bitmap picture = null;
            try {
                code = t.code(getApplicationContext());
                picture = QrCode.toBitmap(code.link, V.px(210));
            } catch (Exception ignored) {
                // no answer: no picture
            }
            final Tracker.Code k = code;
            final Bitmap qr = picture;
            U.MAIN.post(() -> {
                if (gone() || page != p || stopped) return;
                if (qr == null) {
                    noCode(t, Tr.s(R.string.sk_down, t.name));
                    return;
                }
                p.code(qr, null, Tr.s(R.string.sk_type, k.page));
                p.typed(k.text);
                lit();
                saidYes(t, k, p, pass -> wait(() -> t.connect(getApplicationContext(), person, pass, rev, backups), () -> {
                    NuvioConnect.look(getApplicationContext(), true, what -> HomeActivity.accountChanged());
                    if (part >= Setup.SITES) bye = Tr.s(R.string.sk_done, t.name); // back in Settings
                    go(true);
                }));
            });
        });
    }

    private interface Yes { void said(NuvioAccount.Pass pass); }

    /** Did they say yes? Until they do, the code is over, or {@code on} isn't the page any more. */
    private void saidYes(final Tracker t, final Tracker.Code k, final Page on, final Yes yes) {
        U.MAIN.postDelayed(() -> {
            if (gone() || page != on || stopped) return;
            U.IO.execute(() -> {
                NuvioAccount.Pass got = null;
                boolean ended = false;
                try {
                    got = t.yes(getApplicationContext(), k);
                } catch (Tracker.Over e) {
                    ended = true;
                }
                final NuvioAccount.Pass pass = got;
                final boolean over = ended;
                U.MAIN.post(() -> {
                    if (gone() || page != on || stopped) {
                        if (pass != null) t.end(getApplicationContext(), pass); // you went on just then
                    } else if (pass != null) yes.said(pass);
                    else if (over) noCode(t, Tr.s(R.string.sk_over, Tr.s(R.string.nc_retry)));
                    else saidYes(t, k, on, yes);
                });
            });
        }, k.every);
    }

    /** No answer, or that code is over: another one when you say so. */
    private void noCode(Tracker t, String why) {
        endCode();
        new Page(t.name, Tr.s(R.string.su_connect, t.name)).text(why).button(Tr.s(R.string.nc_retry), () -> ask(Setup.Q.SITE)).button(Tr.s(R.string.su_not_now), this::notNow).show();
    }

    /** To a question that isn't simply the next one. */
    private void to(Setup.Q q) {
        if (busy) return;
        tv = Setup.look(this);
        if (Setup.comesBack(at) && !(tv.allowed && (q == Setup.Q.FOUND || q == Setup.Q.SEEN))) before.push(at); // after Allow there's nothing to ask there
        again = false;
        ask(q);
    }

    /** Android's own question, unless it's allowed already. */
    private void askApps() {
        if (busy) return;
        final Setup.Q then = at == Setup.Q.STREMIO ? Setup.Q.FOUND : Setup.Q.SEEN;
        if (Opened.allowed(this)) {
            to(then);
            return;
        }
        try {
            requestPermissions(new String[] {"com.android.providers.tv.permission.READ_EPG_DATA", "android.permission.READ_TV_LISTINGS"}, ASK_APPS);
        } catch (Throwable none) {
            to(then);
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] asked, int[] answers) {
        super.onRequestPermissionsResult(code, asked, answers);
        if (code != ASK_APPS || answers == null || answers.length == 0 || gone()) return; // empty: something came in between
        if (Opened.allowed(this)) HomeActivity.accountChanged();
        if (at == Setup.Q.STREMIO) to(Setup.Q.FOUND);
        else if (at == Setup.Q.WATCH) to(Setup.Q.SEEN);
    }

    /** Which look at it this is: only the last one is shown. */
    private int looks;

    /**
     * What the apps share, or only Stremio when it was about that: looked at first, and said as it is. {@code tries}: how often to
     * look again when an app is still filling its row.
     */
    private void seen(int tries) {
        final Setup.Q here = at;
        final String only = here == Setup.Q.FOUND ? U.STREMIO : null, head = only != null ? U.playerLabel(this, only) : Tr.s(R.string.su_with);
        if (!Opened.allowed(this)) {
            int why = SettingsActivity.watchNextAnswer(this);
            Page p = new Page(head, Tr.s(R.string.su_refused));
            if (why == SettingsActivity.CW_APP_INFO) p.text(Tr.s(R.string.cw_app_info)).button(Tr.s(R.string.open_app_info), () -> {
                leaves();
                SettingsActivity.appInfo(this);
            });
            else p.text(why == SettingsActivity.CW_NOT_HERE ? Tr.s(R.string.cw_not_here) : why == SettingsActivity.CW_POLICY ? Tr.s(R.string.cw_policy) : Tr.s(R.string.su_refused_text, where()));
            p.button(Tr.s(R.string.su_go_on), () -> go(true)).show();
            return;
        }
        if (tries > 0) looking(head, true);
        final int mine = ++looks;
        U.HERE.execute(() -> {
            final Nuvio.Result r = onHome();
            U.MAIN.postDelayed(() -> {
                if (gone() || at != here || mine != looks) return;
                int n = 0;
                Set<String> apps = new LinkedHashSet<>();
                for (Nuvio.Item it : r.continueWatching) if (it.account == null && (only == null || only.equals(it.pkg))) {
                    n++;
                    apps.add(it.pkg);
                }
                if (n == 0 && r.again && tries > 0) seen(tries - 1);
                else if (n == 0) nothing(only != null ? only : tv.list == null ? player() : tv.list, Tr.s(R.string.su_nothing));
                else new Page(head, apps.size() == 1 ? Tr.n(R.plurals.su_found, n, U.playerLabel(this, apps.iterator().next())) : Tr.n(R.plurals.su_found_apps, n))
                        .text(Tr.s(R.string.su_found_text)).button(Tr.s(R.string.su_go_on), () -> go(true)).show();
            }, r.again && tries > 0 ? StremioRow.WAIT : 0);
        });
    }

    /** {@code app} shares nothing yet. */
    private void nothing(final String app, String title) {
        final String name = app.isEmpty() ? "Stremio" : U.playerLabel(this, app);
        Page p = at == Setup.Q.FOUND ? new Page(name, title) : guide(title);
        p.text(U.Forks.ownSwitch(app) ? Tr.s(R.string.cw_player_switch, name) : Tr.s(R.string.su_nothing_text, name));
        if (!app.isEmpty()) p.button(Tr.s(R.string.remote_job_open_app, name), () -> {
            leaves();
            Apps.launchPackage(this, app);
        });
        p.button(Tr.s(R.string.su_go_on), () -> go(at != Setup.Q.STREMIO)).show();
    }

    // ------------------------------------------------------------------ Nuvio

    private Page nuvio(String title) { return new Page(SettingsIndex.NUVIO_CONNECT.title(), title); }

    /** {@code work} takes the TV a moment, so not on the main thread; then {@code then}, if it worked. */
    private void wait(SettingsActivity.On work, Runnable then) {
        busy = true;
        U.go(U.IO, () -> {
            final boolean ok = work.get();
            U.MAIN.post(() -> {
                busy = false;
                if (gone()) return;
                if (ok) {
                    then.run();
                    return;
                }
                if (at == Setup.Q.SIGN_IN || at == Setup.Q.SITE) ask(at); // with a new code
                Say.show(this, Tr.s(R.string.nc_unsafe), Toast.LENGTH_LONG);
            });
        }, () -> {
            busy = false;
            if (!gone()) Say.show(this, Tr.s(R.string.nc_unsafe), Toast.LENGTH_LONG);
        });
    }

    /** To the question this came from, which has the other ways too; there was none (started again here after the TV was off, or signed in already): on to the next one. */
    private void notNow() {
        final Setup.Q from = before.peek();
        if ((part == Setup.ALL || part == Setup.NEWS) && from != Setup.Q.ACCOUNT && from != Setup.Q.SITES) nobody();
        else back();
    }

    /** With the phone, or typed here. Still signed in and only who's who is gone: straight to that. */
    private void signIn() {
        if (linked) { // it was connected, a few pages ago: from the start
            linked = false;
            forget();
            known.clear();
            notThere.clear();
        }
        if (NuvioConnect.status(this) == NuvioConnect.WHO && inNuvio == null) {
            nuvio(Tr.s(R.string.su_sign_in)).text(Tr.s(R.string.nc_busy)).button(Tr.s(R.string.su_not_now), this::notNow).show();
            NuvioConnect.people(getApplicationContext(), all -> {
                if (gone() || at != Setup.Q.SIGN_IN || busy) return;
                inNuvio = all == null ? new ArrayList<>() : all;
                pass = NuvioAccount.pass(this);
                if (all == null) signIn(); // no answer, or signed out
                else who();
            });
            return;
        }
        final NuvioAccount.Pass was = NuvioAccount.pass(this);
        final String email = was == null ? "" : was.email;
        Page p = nuvio(Tr.s(R.string.su_sign_in)).text(Tr.s(R.string.su_sign_in_text))
                .button(Tr.s(R.string.nc_type_here), () -> typeSignIn(email)).button(Tr.s(R.string.su_not_now), this::notNow).note(Tr.s(R.string.su_by_vesper));
        final PhoneSignIn on = new PhoneSignIn(Tr.s(R.string.su_sign_in), new PhoneSignIn.Tv() {
            private volatile Tried last;

            @Override public String signIn(String mail, String word) {
                last = new Tried(mail, word);
                return last.wrong();
            }

            @Override public void done() {
                final Tried got = last;
                U.MAIN.post(() -> signedIn(got));
            }
        });
        code(p, new PhoneSetup(on), "#" + on.key, false);
        p.show();
    }

    private void typeSignIn(String email) {
        menu.signIn(Tr.s(R.string.su_sign_in), Tr.s(R.string.nc_text), email, Tr.s(R.string.nc_tip), (mail, word, answer) -> NuvioConnect.ONE.execute(() -> {
            final Tried got = new Tried(mail, word);
            final String wrong = got.wrong();
            U.MAIN.post(() -> { if (answer.is(wrong, got.refused) && wrong == null) signedIn(got); });
        }));
    }

    /** One try at Nuvio. */
    private static final class Tried {
        NuvioAccount.Pass pass;
        List<NuvioAccount.Person> all = new ArrayList<>();
        /** It's the email or the password. */
        boolean refused;

        /** Waits for Nuvio: off the main thread. */
        Tried(String mail, String word) {
            try {
                pass = NuvioAccount.signIn(mail, word);
                all = NuvioAccount.people(pass);
            } catch (NuvioAccount.Refused e) {
                refused = true;
            } catch (Exception ignored) {
                // no answer: nobody in it
            }
        }

        /** What to say when it didn't work, else null. */
        String wrong() { return refused ? Tr.s(R.string.nc_refused) : all.isEmpty() ? Tr.s(R.string.nc_down) : null; }
    }

    private void signedIn(Tried got) {
        if (gone() || at != Setup.Q.SIGN_IN || busy) return; // you went on meanwhile
        endCode();
        menu.dismiss(false);
        pass = got.pass;
        inNuvio = got.all;
        if (NuvioConnect.same(this, pass)) { // everyone is still who they were
            wait(() -> NuvioConnect.back(getApplicationContext(), pass), () -> {
                lists = null; // signed out, Nuvio had no answer
                lookAll();
                go(true);
            });
        } else if (!NuvioConnect.links(this).isEmpty()) {
            ask(Setup.Q.OTHER);
        } else {
            who();
        }
    }

    /** You stopped before saying who is who. */
    private void forget() {
        inNuvio = null;
        people = null;
        pass = null;
    }

    /** Nobody is linked: on without it. */
    private void nobody() {
        if (busy) return; // it's being connected
        forget();
        go(false);
    }

    /** Whoever has no PIN: the others stay out. */
    private List<NuvioAccount.Person> open() {
        List<NuvioAccount.Person> out = new ArrayList<>();
        for (NuvioAccount.Person p : inNuvio) if (!p.pin) out.add(p);
        return out;
    }

    /** "Eli has a PIN in Nuvio, so that profile stays out."; null when nobody has. */
    private String closed() {
        List<String> names = new ArrayList<>();
        for (NuvioAccount.Person p : inNuvio) if (p.pin) names.add(p.name);
        return names.isEmpty() ? null : Tr.n(R.plurals.nc_pin, names.size(), Setup.names(names));
    }

    /** Who is who, as far as there's anything to ask: the next question about that. */
    private void who() {
        final List<NuvioAccount.Person> open = open();
        if (linked) {
            Profiles.Profile who = people.asks();
            NuvioAccount.Person comes = people.comes();
            if (who != null) which(who);
            else if (comes != null) add(comes);
            else if (people.guessed()) right();
            else link();
        } else if (open.isEmpty()) {
            ask(Setup.Q.PINS);
        } else if (!Profiles.hasProfiles(this)) {
            count();
            if (open.size() == 1) connect(open.get(0), new LinkedHashMap<>(), new ArrayList<>());
            else if (at == Setup.Q.REST && me != null) rest(open);
            else you(open);
        } else {
            if (people == null) {
                count();
                people = new Setup.People(Profiles.list(this), open, Profiles.MAX_PROFILES);
            }
            Profiles.Profile who = people.asks();
            NuvioAccount.Person comes = people.comes();
            if (who != null) which(who);
            else if (comes != null) add(comes);
            else right();
        }
    }

    /** This is how it was when you were asked. */
    private void count() {
        revision = Profiles.revision(this);
        restored = Backup.restoreGeneration();
    }

    private void step(Setup.Q q) {
        at = q;
        Setup.save(this, part, linked ? Setup.Q.SOMEONE : q, again);
    }

    /** Nobody in Vesper yet, and several in Nuvio. */
    private void you(List<NuvioAccount.Person> open) {
        step(Setup.Q.YOU);
        Page p = nuvio(Tr.s(R.string.nc_who_are_you)).text(Tr.s(R.string.su_who_text));
        for (NuvioAccount.Person x : open) p.face(x, () -> {
            me = x;
            again = false;
            ask(Setup.Q.REST);
        });
        p.note(closed()).show();
    }

    private void rest(List<NuvioAccount.Person> open) {
        step(Setup.Q.REST);
        final List<NuvioAccount.Person> others = new ArrayList<>(open);
        others.remove(me);
        final boolean one = others.size() == 1;
        final List<String> names = new ArrayList<>(); // whoever would come: five of them fit
        for (NuvioAccount.Person x : others) if (names.size() < Profiles.MAX_PROFILES - 1) names.add(x.name);
        final String who = Setup.names(names);
        Page p = nuvio(one ? Tr.s(R.string.su_add, who) : Tr.s(R.string.su_others))
                .text(one ? Tr.s(R.string.su_add_text, who) : Tr.s(R.string.su_others_text, who))
                .button(one ? Tr.s(R.string.su_yes) : Tr.s(R.string.su_everyone), () -> connect(me, new LinkedHashMap<>(), others))
                .button(Tr.s(R.string.su_only_me), () -> connect(me, new LinkedHashMap<>(), new ArrayList<>()));
        if (others.size() >= Profiles.MAX_PROFILES) p.note(Tr.s(R.string.su_full, Profiles.MAX_PROFILES)); // you, and five of them
        if (switchedOff) p.first = p.last; // people were switched off here on purpose
        p.show();
    }

    private void which(Profiles.Profile who) {
        step(Setup.Q.WHO);
        Page p = nuvio(Tr.s(R.string.nc_who_is, who.name)).avatar(who).text(Tr.s(R.string.su_same));
        for (NuvioAccount.Person x : people.left()) p.face(x, () -> said(() -> people.is(x)));
        p.button(Tr.s(R.string.su_not_there), () -> said(() -> people.is(null))).show();
    }

    private void add(NuvioAccount.Person x) {
        step(Setup.Q.ADD);
        nuvio(Tr.s(R.string.su_add, x.name)).text(Tr.s(R.string.su_add_text, x.name))
                .button(Tr.s(R.string.su_yes), () -> said(() -> people.comes(true))).button(Tr.s(R.string.su_no), () -> said(() -> people.comes(false))).show();
    }

    private void said(Runnable what) {
        if (busy) return;
        what.run();
        again = false;
        who();
    }

    private void right() {
        step(Setup.Q.RIGHT);
        final Map<String, String> who = people.who();
        final List<NuvioAccount.Person> more = people.more();
        Page p = nuvio(Tr.s(R.string.su_right));
        for (Profiles.Profile x : people.here) {
            NuvioAccount.Person q = NuvioConnect.find(inNuvio, who.get(x.id));
            p.line(x.name, q == null ? unlinked(x) : Tr.s(R.string.su_is, q.name), q != null);
        }
        for (NuvioAccount.Person x : more) p.line(x.name, Tr.s(R.string.su_is_new), true);
        String closed = closed(), full = people.noRoom() ? Tr.s(R.string.su_full, Profiles.MAX_PROFILES) : null;
        p.text(Tr.s(R.string.su_right_text)).button(Tr.s(R.string.nc_right), () -> {
            if (linked) link();
            else if (who.isEmpty() && more.isEmpty()) nobody();
            else connect(null, who, more);
        }).button(Tr.s(R.string.su_change), () -> said(people::again));
        p.note(closed == null ? full : full == null ? closed : closed + " " + full).show();
    }

    /** Why someone's row has nothing beside it. */
    private String unlinked(Profiles.Profile p) { return inNuvio == null || Setup.closed(p, inNuvio) ? Tr.s(R.string.su_unlinked) : Tr.s(R.string.su_none_yet); }

    /**
     * That's who is who: connected. {@code you}: whom this TV's own Home belongs to, where Vesper has no people yet;
     * {@code more} come to Vesper as new people.
     */
    private void connect(NuvioAccount.Person you, Map<String, String> who, List<NuvioAccount.Person> more) {
        if (busy) return;
        final Context c = getApplicationContext();
        final List<NuvioAccount.Person> all = inNuvio;
        final NuvioAccount.Pass account = pass;
        final boolean[] done = {false};
        wait(() -> { // all of it here, so it's also finished when you leave right after saying so
            if (!asAsked()) return true;
            if (!NuvioConnect.start(c, account)) return false; // kept safe first: before anyone is added
            synchronized (Profiles.class) {
                done[0] = asAsked();
                if (done[0]) {
                    if (you != null) who.put(Profiles.DEFAULT_ID, you.id);
                    for (NuvioAccount.Person x : more) {
                        Profiles.Profile added = Profiles.add(c, x.name, x.color, "");
                        if (added == null) continue;
                        who.put(added.id, x.id);
                        came.add(added.id);
                    }
                    if (you != null && !more.isEmpty()) Profiles.update(c, Profiles.DEFAULT_ID, you.name, you.color == 0 ? null : you.color, null);
                    NuvioConnect.connect(c, account, who, all);
                }
            }
            if (done[0]) U.MAIN.post(this::lookAll);
            else NuvioConnect.disconnect(c);
            return true;
        }, () -> {
            if (!done[0]) { // other people here since: asked again
                people = null;
                who();
                return;
            }
            again = false;
            linked = true;
            people = null;
            final Map<String, NuvioConnect.Link> links = NuvioConnect.links(this);
            for (NuvioAccount.Person p : open()) known.add(p.id);
            ask(Setup.saysMore(Profiles.list(this).size(), Setup.without(Profiles.list(this), links, inNuvio, null).size(), Setup.free(links, inNuvio).size(), switchedOff)
                    ? Setup.Q.SOMEONE : Setup.Q.ONE);
        });
    }

    // ------------------------------------------------------------------ someone who comes later

    /**
     * Nuvio is connected, so what's on these pages is about whoever isn't in it yet (Kristof, 30 Dec 2026: "it should be really
     * clear how to achieve these separate profiles"). Leaving loses nothing: everyone who's linked stays that.
     */
    private void someone() {
        linked = true;
        people = null;
        final int how = NuvioConnect.status(this);
        if (how != NuvioConnect.ON) { // signed out by Nuvio, or who is who is gone: a backup, or people switched off
            leave(how == NuvioConnect.SIGN_IN ? Tr.s(R.string.nc_again) : null);
        } else if (inNuvio == null) look(); // from Settings, or the TV was off in between
        else missing();
    }

    /** Nobody can be added: on to the next page, or back to Settings with the reason. */
    private void leave(String why) {
        if (part == Setup.SOMEONE) bye = why == null ? "" : why;
        go(false);
    }

    private void missing() {
        List<Profiles.Profile> all = Setup.without(Profiles.list(this), NuvioConnect.links(this), inNuvio, only), without = new ArrayList<>();
        for (Profiles.Profile p : all) if (!notThere.contains(p.id)) without.add(p);
        if (without.isEmpty()) without = all; // you came back to it
        final boolean none = without.isEmpty();
        final String closed = closed();
        final boolean full = none && Profiles.list(this).size() >= Profiles.MAX_PROFILES;
        if (none && only != null || full || inNuvio.size() >= Profiles.MAX_PROFILES) { // that one is linked, gone or has a PIN there; or it's full, here or in Nuvio: that has room for as many
            String why = only != null ? null : full ? Tr.s(R.string.su_full, Profiles.MAX_PROFILES) : closed != null ? closed : Tr.s(R.string.su_no_new);
            for (Profiles.Profile p : Profiles.list(this)) if (p.id.equals(only) && Setup.loose(NuvioConnect.links(this), only) && Setup.closed(p, inNuvio)) why = closed;
            leave(why);
            return;
        }
        boolean tracked = false; // their Continue watching stays their tracker's
        for (Profiles.Profile p : without) tracked |= Tracker.of(this, p.id) != null;
        final List<String> names = new ArrayList<>();
        for (Profiles.Profile p : without) names.add(p.name);
        final String who = none ? "" : Setup.names(names);
        final boolean first = !saidSo, one = names.size() == 1;
        saidSo = true;
        final String later = part == Setup.SOMEONE ? null : Tr.s(R.string.su_later_in, PhoneSetup.path(R.string.search_rail_page, R.string.page_setup, R.string.su_people));
        Page p = nuvio(none ? Tr.s(R.string.su_someone) : one ? Tr.s(R.string.su_none, who) : Tr.s(R.string.su_none_all))
                .text(none || tracked ? Tr.s(R.string.su_someone_text) : one ? Tr.s(R.string.su_none_text, who) : Tr.s(R.string.su_none_all_text, who))
                .button(Tr.s(R.string.su_did), this::look).button(Tr.s(R.string.su_not_now), () -> go(false));
        if (none && first && part != Setup.SOMEONE) p.first = p.last; // most TVs have one person, who only learns here that there can be more
        p.note(closed == null ? later : later == null ? closed : later + " " + closed).show();
    }

    /** Who's in Nuvio by now? */
    private void look() {
        if (busy) return;
        final Page p = nuvio(Tr.s(R.string.su_asking)).button(Tr.s(R.string.su_not_now), () -> go(false));
        p.show();
        NuvioConnect.people(getApplicationContext(), all -> {
            if (gone() || page != p) return;
            final int how = NuvioConnect.status(this);
            final String why = how == NuvioConnect.SIGN_IN ? Tr.s(R.string.nc_again) : how == NuvioConnect.ON && all == null ? Tr.s(R.string.nc_down) : null;
            if (how != NuvioConnect.ON || all == null && inNuvio == null) { // not connected any more, or nothing can be said about anyone
                leave(why);
                return;
            }
            if (inNuvio == null) {
                inNuvio = all;
                if (!round()) missing();
                return;
            }
            final int pins = pins();
            if (all != null) inNuvio = all;
            if (all != null && round()) return;
            missing();
            if (!gone() && at == Setup.Q.SOMEONE && (why != null || pins() == pins)) Say.show(this, why != null ? why : Tr.s(R.string.su_no_new), Toast.LENGTH_LONG); // a new one with a PIN: the page itself says so
        });
    }

    private int pins() { return inNuvio.size() - open().size(); }

    /** Someone is in Nuvio who wasn't, or whom you weren't asked about: who's that? False: nobody. */
    private boolean round() {
        final Map<String, NuvioConnect.Link> links = NuvioConnect.links(this);
        final List<Profiles.Profile> all = Profiles.list(this), here = Setup.without(all, links, inNuvio, only);
        final List<NuvioAccount.Person> free = Setup.free(links, inNuvio);
        final Set<String> were = new HashSet<>(known);
        boolean fresh = false;
        for (NuvioAccount.Person p : free) {
            fresh |= !known.contains(p.id);
            if (only != null) were.add(p.id); // it's about one person: nobody else comes along
        }
        if (!fresh) return false;
        people = new Setup.People(here, free, Profiles.MAX_PROFILES - all.size() + here.size(), were);
        if (people.asks() == null && people.comes() == null && !people.guessed()) return false; // Vesper is full
        count();
        who();
        return true;
    }

    /** What you said about them is kept. Nobody who was linked already is touched. */
    private void link() {
        if (busy) return;
        final Context c = getApplicationContext();
        final List<NuvioAccount.Person> all = inNuvio, more = people.more();
        final Map<String, String> who = people.who();
        for (NuvioAccount.Person p : open()) known.add(p.id);
        for (Profiles.Profile p : people.here) if (people.isnt(p.id)) notThere.add(p.id);
        at = Setup.Q.SOMEONE;
        if (who.isEmpty() && more.isEmpty()) {
            if (part == Setup.SOMEONE && !saidSo) missing();
            else go(false);
            return;
        }
        final boolean[] done = {false};
        wait(() -> {
            synchronized (Profiles.class) {
                done[0] = asAsked() && NuvioConnect.status(c) == NuvioConnect.ON && Setup.still(who, more, NuvioConnect.links(c), all);
                if (!done[0]) return true;
                for (Map.Entry<String, String> e : who.entrySet()) {
                    NuvioConnect.choose(c, e.getKey(), NuvioConnect.find(all, e.getValue()));
                    since.add(e.getKey());
                }
                for (NuvioAccount.Person x : more) {
                    Profiles.Profile added = NuvioConnect.add(c, x, all);
                    if (added == null) continue;
                    came.add(added.id);
                    since.add(added.id);
                }
            }
            U.MAIN.post(this::lookAll);
            return true;
        }, () -> {
            people = null;
            if (!done[0]) { // other people or links since, or signed out: asked again
                known.clear();
                notThere.clear();
                inNuvio = null;
                ask(Setup.Q.SOMEONE);
                return;
            }
            for (Profiles.Profile p : Setup.without(Profiles.list(this), NuvioConnect.links(this), inNuvio, only)) if (!notThere.contains(p.id)) {
                ask(Setup.Q.SOMEONE);
                return;
            }
            go(false);
        });
    }

    /** Whether the people in Vesper are still the ones you were asked about. */
    private boolean asAsked() { return revision == Profiles.revision(this) && restored == Backup.restoreGeneration(); }

    /** Nuvio's lists are on their way to Home: said on the last page. */
    private boolean coming;

    /** Whether that's so for whoever is on: a tracker's titles take the place of Nuvio's, and then only a shared Watchlist comes. */
    private boolean comes() {
        final String me = Profiles.activeId(this);
        return coming && Setup.linked(this, me) && (Tracker.of(this, me) == null || OneList.on(this, me));
    }

    private void lookAll() {
        coming = true;
        askLists(); // before everything else that Nuvio is asked now
        NuvioConnect.lookAll(getApplicationContext(), what -> HomeActivity.accountChanged());
    }

    private void oneList() {
        final List<String> ids = new ArrayList<>();
        int along = 0;
        for (Map.Entry<String, NuvioConnect.Link> e : NuvioConnect.links(this).entrySet()) if (e.getValue().state == NuvioConnect.OPEN && !OneList.on(this, e.getKey())
                && (part != Setup.SOMEONE || since.contains(e.getKey()))) { // the others said so before
            ids.add(e.getKey());
            along += OneList.along(this, e.getKey());
        }
        if (ids.isEmpty() || NuvioConnect.status(this) != NuvioConnect.ON) { // or signed out by Nuvio, a page ago
            go(false);
            return;
        }
        nuvio(Tr.s(R.string.nc_one_ask)).text(Tr.s(R.string.su_one_text) + (ids.size() > 1 ? " " + Tr.s(R.string.su_one_own) : ""))
                .option(Tr.s(R.string.su_one_yes), along == 0 ? Tr.s(R.string.nc_one_none) : Tr.n(R.plurals.nc_one_along, along), () -> {
                    if (busy) return;
                    for (String id : ids) OneList.start(this, id);
                    lookAll();
                    go(true);
                })
                .option(Tr.s(R.string.nc_one_no), Tr.s(R.string.su_one_note), () -> go(false)).show();
    }

    /** So long the page about your lists waits for the add-ons that are slow. */
    private static final int LISTS_MS = 12_000;
    /** The lists of your add-ons in Nuvio; asked as early as can be, so mostly they're there by the time you are. */
    private NuvioLists lists;
    /** The profile in Nuvio they're of. */
    private String listsOf;
    private boolean longEnough;
    private final Set<NuvioLists.Found> ticked = new LinkedHashSet<>();

    private void askLists() {
        final NuvioConnect.Link l = NuvioConnect.link(this, Profiles.activeId(this));
        final String of = l == null ? "" : l.id;
        if (part == Setup.SOMEONE || lists != null && of.equals(listsOf)) return;
        listsOf = of;
        longEnough = false;
        lists = new NuvioLists(this);
    }

    /** Which of them on Home? Nothing is asked when there are none, or none that aren't there yet. */
    private void lists() {
        askLists();
        if (!lists.done() && !longEnough) {
            final Page p = nuvio(Tr.s(R.string.su_asking)).button(Tr.s(R.string.su_not_now), () -> go(false));
            p.show();
            final Runnable on = () -> {
                if (gone() || page != p) return;
                longEnough = true; // with what's there
                lists();
            };
            lists.came = on;
            U.MAIN.postDelayed(on, LISTS_MS);
            return;
        }
        final List<NuvioLists.Found> all = lists.all(this);
        if (all.isEmpty()) {
            go(false);
            return;
        }
        ticked.clear();
        final Page p = nuvio(Tr.s(R.string.su_lists)).text(Tr.s(R.string.su_lists_text));
        for (NuvioLists.Found f : all) p.tick(f.name, f.under(all), () -> flip(f));
        p.button(Tr.n(R.plurals.su_lists_add, 1), () -> addLists(p)).button(Tr.s(R.string.su_lists_skip), () -> go(false)).show();
        p.ticked(0);
    }

    /** It has a tick now, or not (any more). */
    private boolean flip(NuvioLists.Found f) {
        if (adding == page) return ticked.contains(f); // they're on their way
        if (ticked.remove(f)) return false;
        String full = NuvioLists.full(this, ticked, f);
        if (full == null) return ticked.add(f);
        Say.show(this, full, Toast.LENGTH_LONG);
        return false;
    }

    /** The page whose lists are on their way to Home. */
    private Page adding;

    /** A slow add-on can take a while: Back and Skip go on meanwhile, and then the lists come all the same (1.10.2). */
    private void addLists(Page p) {
        if (busy || adding == p) return;
        adding = p;
        final List<NuvioLists.Found> picked = new ArrayList<>(ticked), added = new ArrayList<>();
        p.adding();
        U.go(U.IO, () -> {
            final String wrong = lists.add(getApplicationContext(), picked, added);
            U.MAIN.post(() -> {
                if (gone()) return;
                if (page == p) { // else you went on by yourself: nothing moves
                    if (added.isEmpty()) lists(); // nothing came: the same question
                    else go(true);
                }
                if (wrong != null && !gone()) Say.show(this, wrong, Toast.LENGTH_LONG);
            });
        }, () -> {
            adding = null;
            if (!gone()) Say.show(this, Tr.s(R.string.nc_unsafe), Toast.LENGTH_LONG);
        });
    }

    // ------------------------------------------------------------------ the Home button

    /** Android 8 to 12: which app is Home, then Vesper's switch; only what's still missing. */
    private void homeSwitch() {
        final boolean which = !askedHome && !SettingsActivity.chosenHome(this);
        new Page(Tr.s(R.string.su_like), which ? Tr.s(R.string.su_choose) : Tr.s(R.string.su_switch)).text(which ? Tr.s(R.string.su_choose_text) : Tr.s(R.string.su_switch_text))
                .button(Tr.s(R.string.su_go_on), () -> {
                    if (away) return;
                    leaves();
                    if (!which) SettingsActivity.accessibilityPage(this);
                    else {
                        askedHome = true;
                        SettingsActivity.askHome(this, ASK_HOME);
                    }
                }).button(Tr.s(R.string.later), () -> go(false)).show();
    }

    // ------------------------------------------------------------------ the end

    /** How it is now, never what was pressed. What's on Home is looked at first. */
    private void done() {
        Setup.over(this); // nothing's left to go on with
        if (part != Setup.ALL && part != Setup.NEWS) {
            done(new ArrayList<>(), false);
            return;
        }
        busy = true;
        U.go(U.HERE, () -> {
            final Context c = getApplicationContext();
            final List<String> onHome = !Opened.allowed(c) ? new ArrayList<>() : Setup.onHome(Nuvio.sources(c, HomeActivity.readContinue(c, U.nuvioPkg(c), U.prefs(c).getBoolean(U.P_HERO_FILL, true), new Streaming.Look(false))));
            final boolean keeps = tv.stremio && !StremioRow.now(c).isEmpty(); // connected, though Home has its titles from Nuvio, or they're someone else's
            U.MAIN.post(() -> {
                busy = false;
                if (!gone() && at == Setup.Q.DONE) done(onHome, keeps);
            });
        }, () -> {
            busy = false;
            if (!gone() && at == Setup.Q.DONE) done(new ArrayList<>(), false);
        });
    }

    private void done(List<String> onHome, boolean keeps) {
        Page p = new Page(null, Tr.s(R.string.su_done));
        final boolean press = part == Setup.ALL && tv.home; // the last step is a real one
        if (part == Setup.NUVIO) {
            Map<String, NuvioConnect.Link> links = NuvioConnect.links(this);
            if (!Profiles.hasProfiles(this)) p.line("Nuvio", Setup.nuvio(this), Setup.nuvio(this) != null);
            else for (Profiles.Profile x : Profiles.list(this)) {
                NuvioConnect.Link l = links.get(x.id);
                p.line(x.name, l == null ? unlinked(x) : came.contains(x.id) ? Tr.s(R.string.su_has_home) : Tr.s(R.string.su_is, l.name), l != null);
            }
        } else if (part != Setup.HOME) {
            if (part == Setup.ALL) p.line(Tr.s(R.string.su_pictures), Setup.pictures(this), tv.ready());
            if (tv.nuvio || tv.account) p.line("Nuvio", NuvioConnect.status(this) == NuvioConnect.SIGN_IN ? Tr.s(R.string.nc_again) : Setup.nuvio(this), Setup.nuvio(this) != null);
            final List<String> apps = U.installedPlayerPkgs(this);
            for (String app : new String[] {U.STREMIO, U.JELLYFIN}) if (apps.contains(app)) {
                String does = Setup.app(this, app, onHome.contains(app));
                if (does == null && keeps && U.STREMIO.equals(app)) does = Tr.s(R.string.nc_on);
                if (does != null || tv.shares) p.line(U.playerLabel(this, app), does == null ? Tr.s(R.string.su_not_home) : does, does != null); // on a Fire TV nobody can tell
            }
            Tracker t = Tracker.of(this, Profiles.activeId(this));
            if (t != null || tv.sites && part == Setup.NEWS) p.line(t == null ? Tr.s(R.string.su_sites) : t.name, t == null ? null : Tr.s(R.string.nc_on), t != null);
            String watching = Setup.watching(this, onHome);
            p.line(Tr.s(R.string.cw_continue_watching), watching == null ? Tr.s(R.string.su_not_set) : watching, watching != null);
        }
        if (part != Setup.NUVIO && part != Setup.NEWS && !tv.fire && !press) p.line(Tr.s(R.string.ps_home_title), Setup.homeButton(this), tv.home);
        final String on = leftOn();
        if ((part == Setup.ALL || part == Setup.NEWS || part == Setup.NUVIO) && many()) p.text(Tr.s(R.string.su_tip)); // or someone else's list gets what you watch
        if (on.isEmpty() && !press) p.text(tv.fire && !tv.home && part == Setup.ALL ? Tr.s(R.string.su_fire, where()) : part == Setup.NEWS ? Tr.s(R.string.su_see_again, where()) : Tr.s(R.string.su_change_in, where()));
        if (press) p.press(Tr.s(R.string.su_press), () -> go(true)); // OK goes there too: nobody is stuck
        else p.button(fromHome() ? Tr.s(R.string.su_to_home) : Tr.s(R.string.done), () -> go(true));
        if (part == Setup.NEWS && fromHome()) p.button(Tr.s(R.string.su_else), () -> {
            WhatsNew.wanted = true; // Home opens it
            go(true);
        });
        p.note(!on.isEmpty() ? on : comes() ? Tr.s(R.string.su_coming) : null).show();
        if (press) askPress();
    }

    // Home pressed on the last page opens Vesper's Home, over this one. If it isn't Vesper's, you hear that here.

    /** Its switch has been on this long, and Android still doesn't run it: it won't. */
    private static final long RUNS_MS = 3000;
    /** By then what Home opened is there. */
    private static final long OPENED_MS = 2000;
    /** Android says that it opens a home screen for Home. When Vesper takes the button itself, it doesn't. */
    private BroadcastReceiver homeKey;
    private boolean asking, pressed;
    private final Runnable runsYet = () -> { if (!gone() && up && !Setup.homeComes(this)) ask(Setup.Q.MISSED); }; // not under another screen: then the press tells
    private final Runnable opened = () -> {
        if (gone() || at != Setup.Q.DONE || up) return; // Vesper's Home came: that closes this one
        pressed = true;
        again = false; // if Android doesn't let it come back now, it's there when you open Vesper
        ask(Setup.Q.MISSED);
        try {
            for (ActivityManager.AppTask t : ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getAppTasks()) if (t.getTaskInfo().id == getTaskId()) t.moveToFront();
        } catch (Throwable ignored) {}
    };

    private void askPress() {
        asking = true;
        pressed = false;
        U.MAIN.postDelayed(runsYet, RUNS_MS);
        homeKey = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                if (!"homekey".equals(i.getStringExtra("reason"))) return;
                U.MAIN.removeCallbacks(opened);
                U.MAIN.postDelayed(opened, OPENED_MS);
            }
        };
        try {
            IntentFilter f = new IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(homeKey, f, HomeButtonService.RECEIVER_NOT_EXPORTED_FLAG);
            else registerReceiver(homeKey, f);
        } catch (Throwable t) {
            homeKey = null;
        }
    }

    private void noPress() {
        asking = false;
        U.MAIN.removeCallbacks(runsYet);
        U.MAIN.removeCallbacks(opened);
        if (homeKey != null) unregisterReceiver(homeKey);
        homeKey = null;
    }

    private void missed() {
        final int why = tv.fire ? Setup.KEEPS : Setup.missed(HomeUnlock.serviceOn(this), HomeButtonService.runs());
        final boolean came = pressed || again; // from Home: it was pressed the time before
        final String not = Tr.s(R.string.su_missed_yet);
        Page p = new Page(null, came ? Tr.s(R.string.su_missed) : not);
        if (why == Setup.KEEPS) {
            p.text(tv.fire ? Tr.s(R.string.su_fire, where()) : Tr.s(R.string.su_keeps)).button(Tr.s(R.string.su_to_home), this::end).show();
            return;
        }
        p.text((came ? not + ". " : "") + (why == Setup.OFF ? Tr.s(R.string.su_one_off) : Tr.s(R.string.a11y_again))).button(Tr.s(R.string.su_show_switch), () -> {
            if (away) return;
            leaves();
            SettingsActivity.accessibilityPage(this);
        }).button(Tr.s(R.string.later), this::end).show();
    }

    /** More than one here is someone in Nuvio, so it matters whom Nuvio opens as. */
    private boolean many() { return NuvioConnect.links(this).size() > 1; }

    /** That Wireless debugging is still on after the phone's steps, in the TV's words; or "". */
    private String leftOn() { return phoneSteps ? HomeUnlock.leftOn(this) : ""; }

    private boolean fromHome() { return HomeActivity.class.getName().equals(from()); }

    /** The screen this was opened from by {@code startActivityForResult}; Home doesn't wait for an answer. */
    private String from() { return getCallingActivity() == null ? HomeActivity.class.getName() : getCallingActivity().getClassName(); }

    // ------------------------------------------------------------------ the phone

    /** Makes a code for {@code p}. Without a network there's none, and that's said. {@code address}: it's under the code too. */
    private void code(final Page p, final PhoneSetup served, final String more, final boolean address) {
        phone = served;
        p.side();
        if (noPhone != null) U.MAIN.removeCallbacks(noPhone);
        served.moved = () -> { if (!gone() && phone == served) code(p, served, more, address); };
        U.IO.execute(() -> {
            String url = served.start();
            Bitmap picture = null;
            try {
                if (url != null) picture = QrCode.toBitmap(url + more, V.px(210));
            } catch (Exception tooLong) {
                // no code then
            }
            final Bitmap qr = picture;
            U.MAIN.post(() -> {
                if (gone() || phone != served) {
                    served.stop();
                    return;
                }
                p.code(qr, qr != null && address ? url.replace("http://", "") : null, Tr.s(R.string.su_wifi));
                if (qr == null) return;
                lit();
                U.MAIN.postDelayed(noPhone = () -> p.small.setText(Tr.s(R.string.su_no_phone) + (at == Setup.Q.PHONE ? "" : " " + Tr.s(R.string.su_or_type))), 45_000);
            });
        });
    }

    /** No screensaver over a code while you're on your phone; nor lit for ever. */
    private void lit() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        U.MAIN.postDelayed(sleepAgain, 600_000);
    }

    /** The phone is there: nothing to help with. */
    private void found() {
        U.MAIN.removeCallbacks(noPhone);
        if (page != null && page.small != null && at != Setup.Q.SIGN_IN) page.small.setText("\u2713  " + Tr.s(R.string.ps_phone_connected));
    }

    private void endCode() {
        if (noPhone != null) U.MAIN.removeCallbacks(noPhone);
        U.MAIN.removeCallbacks(tooLong);
        U.MAIN.removeCallbacks(sleepAgain);
        sleepAgain.run();
        final PhoneSetup was = phone;
        phone = null;
        if (was != null && was.homeStarted) phoneSteps = true;
        if (was != null) U.IO.execute(was::stop); // it can be starting there
    }

    // ------------------------------------------------------------------ a question on the screen

    private interface Tell { void tell(boolean on); }

    private final class Page {
        private final FrameLayout all = new FrameLayout(SetupActivity.this);
        private final LinearLayout col = U.col(SetupActivity.this);
        private final TextView title;
        private LinearLayout buttons, faces, pictures, lines, side, box;
        private FrameLayout card;
        private TextView small, told;
        private final Map<String, TextView> states = new HashMap<>();
        private String said;
        /** What has the highlight first, and the button added last. */
        private View first, last;
        private LinearLayout ticks;
        private ScrollView scroll;

        Page(String head, String name) {
            col.setClipChildren(false);
            col.setClipToPadding(false);
            if (head != null) col.addView(V.text(SetupActivity.this, head, 11.5f, 700, V.accent()), U.llp(U.WRAP, U.WRAP, 0, 0, 0, 7));
            title = V.text(SetupActivity.this, name, 38, 800, 0xFFFFFFFF);
            title.setLetterSpacing(-0.025f);
            V.evenLines(title);
            col.addView(title, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
            said = name;
        }

        /** Whom it's about, before the title: their colour tells two with the same name apart. */
        Page avatar(Profiles.Profile p) {
            AvatarArt.AvatarView v = new AvatarArt.AvatarView(SetupActivity.this);
            v.bind(SetupActivity.this, p);
            LinearLayout row = U.row(SetupActivity.this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int i = col.indexOfChild(title);
            col.removeView(title);
            row.addView(v, U.llp(V.dp(38), V.dp(38), 0, 0, 13, 0));
            row.addView(title, new LinearLayout.LayoutParams(0, U.WRAP, 1));
            col.addView(row, i, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
            return this;
        }

        Page text(String s) {
            TextView t = V.text(SetupActivity.this, s, 15.5f, 400, 0xE0FFFFFF);
            t.setLineSpacing(0, 1.14f);
            t.setMaxWidth(V.px(TEXT));
            add(told = t, 11);
            said += ". " + s;
            return this;
        }

        Page note(String s) {
            if (TextUtils.isEmpty(s)) return this;
            TextView t = V.text(SetupActivity.this, s, 12, 400, 0xA8FFFFFF);
            t.setLineSpacing(0, 1.12f);
            t.setMaxWidth(V.px(TEXT));
            add(t, 12);
            said += ". " + s;
            return this;
        }

        private void add(View v, float above) { col.addView(v, U.llp(U.WRAP, U.WRAP, 0, above, 0, 0)); }

        /** How a step goes, drawn, with a few words under it; {@code words} null: one large picture that only says how it looks. */
        Page picture(int what, String words) {
            if (pictures == null) {
                smaller();
                if (told != null) {
                    told.setMaxWidth(V.px(620)); // more of it on a line, and the pictures higher up
                    V.evenLines(told);
                }
                pictures = U.row(SetupActivity.this);
                pictures.setGravity(Gravity.TOP);
                col.addView(pictures, U.llp(U.MATCH, U.WRAP, 0, 15, 0, 1));
            }
            final int gap = V.px(21), wide = words == null ? V.px(400) : (V.px(960 - 2 * V.edge(SetupActivity.this)) - 2 * gap) / 3;
            LinearLayout one = U.col(SetupActivity.this);
            one.addView(new SetupPicture(SetupActivity.this, what), new LinearLayout.LayoutParams(wide, wide * 9 / 16));
            if (words != null) {
                LinearLayout under = U.row(SetupActivity.this);
                under.setGravity(Gravity.TOP);
                under.setBaselineAligned(false); // else the number goes down a little, and loses its edge
                TextView n = V.text(SetupActivity.this, String.valueOf(pictures.getChildCount() + 1), 11, 800, 0xFF231002);
                n.setGravity(Gravity.CENTER);
                GradientDrawable dot = new GradientDrawable();
                dot.setShape(GradientDrawable.OVAL);
                dot.setColor(V.accent());
                n.setBackground(dot);
                under.addView(n, U.llp(V.dp(19), V.dp(19), 0, 0, 7.5f, 0));
                under.addView(V.text(SetupActivity.this, words, 13.5f, 600, 0xFFFFFFFF), new LinearLayout.LayoutParams(0, U.WRAP, 1));
                one.addView(under, U.llp(U.MATCH, U.WRAP, 0, 9, 0, 0));
                said += ". " + (pictures.getChildCount() + 1) + ": " + words;
            }
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(wide, U.WRAP);
            p.leftMargin = pictures.getChildCount() == 0 ? 0 : gap;
            pictures.addView(one, p);
            return this;
        }

        /** At the right: apps that belong together, under one heading. */
        Page group(String head) {
            if (side == null) {
                smaller();
                side = U.col(SetupActivity.this);
            }
            box = U.col(SetupActivity.this);
            box.setBackground(V.shape(0xC712151E, 15, 0x2EFFFFFF));
            box.setPadding(V.dp(17), V.dp(13), V.dp(17), V.dp(7));
            box.addView(V.text(SetupActivity.this, head, 12, 700, V.accent()), U.llp(U.WRAP, U.WRAP, 0, 0, 0, 3));
            side.addView(box, U.llp(U.MATCH, U.WRAP, 0, side.getChildCount() == 0 ? 0 : 11, 0, 0));
            said += ". " + head;
            return this;
        }

        /** One of them: what it gives you, and how it is now; {@code now} null: not on this TV. */
        Page app(String name, int colour, String what, String now) {
            if (box.getChildCount() > 1) {
                View line = new View(SetupActivity.this);
                line.setBackgroundColor(0x1AFFFFFF);
                box.addView(line, new LinearLayout.LayoutParams(U.MATCH, 1));
            }
            LinearLayout row = U.row(SetupActivity.this), words = U.col(SetupActivity.this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, V.dp(6.5f), 0, V.dp(6.5f));
            TextView letter = V.text(SetupActivity.this, name.substring(0, 1), 14, 800, 0xFFFFFFFF);
            letter.setGravity(Gravity.CENTER);
            letter.setBackground(V.shape(colour, 8.5f, 0));
            row.addView(letter, U.llp(V.dp(31), V.dp(31), 0, 0, 11, 0));
            words.addView(V.text(SetupActivity.this, name, 14.5f, 650, 0xFFFFFFFF));
            words.addView(V.text(SetupActivity.this, what, 11.5f, 500, 0xBDFFFFFF), U.llp(U.WRAP, U.WRAP, 0, 1, 0, 0));
            row.addView(words, new LinearLayout.LayoutParams(0, U.WRAP, 1));
            if (now != null) {
                TextView state = V.text(SetupActivity.this, now, 10.5f, 600, 0xC7FFFFFF);
                row.addView(state, U.llp(U.WRAP, U.WRAP, 9, 0, 0, 0));
                states.put(name, state);
            }
            box.addView(row, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
            said += ". " + name + ": " + what + (now == null ? "" : ". " + now);
            return this;
        }

        /** How that app is after all. */
        void now(String name, String now) { states.get(name).setText(now); }

        /** The title, on a page with more to see. */
        private void smaller() { title.setTextSize(TypedValue.COMPLEX_UNIT_PX, title.getTextSize() * 0.88f); }

        private Icon tick() {
            Icon t = new Icon(SetupActivity.this, Icon.CHECK);
            t.setColor(V.accent());
            return t;
        }

        /** An answer in a list, with what it means under it. */
        Page option(String name, String what, Runnable run) {
            LinearLayout o = U.col(SetupActivity.this);
            o.addView(V.text(SetupActivity.this, name, 15.5f, 600, 0xFFFFFFFF));
            if (what != null) o.addView(V.text(SetupActivity.this, what, 12, 400, 0xB3FFFFFF), U.llp(U.WRAP, U.WRAP, 0, 2, 0, 0));
            press(o, 12, run);
            o.setPadding(V.dp(14), V.dp(9), V.dp(14), V.dp(9));
            col.addView(o, U.llp(V.px(430), U.WRAP, 0, last == null ? 17 : 6.5f, 0, 0));
            taken(o);
            return this;
        }

        /** Something to tick; {@code run} says whether it has one now. Four are to be seen at once, and half of the next: the rest scrolls. */
        Page tick(String name, String what, BooleanSupplier run) {
            if (ticks == null) {
                ticks = U.col(SetupActivity.this);
                scroll = new ScrollView(SetupActivity.this);
                scroll.setFocusable(false);
                scroll.setVerticalScrollBarEnabled(false);
                scroll.setFadingEdgeLength(V.dp(26));
                // nothing on this page cuts what's drawn in it, for the ring round a button; what scrolls has to
                scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> v.setClipBounds(new android.graphics.Rect(-V.dp(8), 0, r - l + V.dp(8), b - t)));
                scroll.addView(ticks, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
                col.addView(scroll, U.llp(V.px(430), U.WRAP, 0, 17, 0, 0));
            }
            final LinearLayout row = U.row(SetupActivity.this);
            LinearLayout words = U.col(SetupActivity.this);
            final Icon tick = tick();
            final FrameLayout box = new FrameLayout(SetupActivity.this);
            box.addView(tick, U.flp(V.dp(12), V.dp(12), Gravity.CENTER));
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(box, U.llp(V.dp(19), V.dp(19), 0, 0, 12, 0));
            TextView n = V.text(SetupActivity.this, name, 15.5f, 600, 0xFFFFFFFF), w = V.text(SetupActivity.this, what, 12, 400, 0xB3FFFFFF);
            for (TextView t : new TextView[] {n, w}) {
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
            }
            words.addView(n);
            words.addView(w, U.llp(U.WRAP, U.WRAP, 0, 1, 0, 0));
            row.addView(words, new LinearLayout.LayoutParams(0, U.WRAP, 1));
            final Tell has = on -> {
                box.setBackground(V.shape(on ? V.accent() : 0, 5, on ? 0 : 0x80FFFFFF));
                tick.setColor(on ? 0xFF10141C : 0);
                row.setContentDescription(name + ". " + what + ". " + (on ? Tr.s(R.string.on) : Tr.s(R.string.off)));
            };
            has.tell(false);
            press(row, 12, () -> {
                if (busy) return;
                boolean on = run.getAsBoolean();
                has.tell(on);
                ticked(ticked.size());
                row.announceForAccessibility(on ? Tr.s(R.string.on) : Tr.s(R.string.off));
            });
            row.setId(View.generateViewId());
            row.setPadding(V.dp(14), V.dp(8), V.dp(14), V.dp(8));
            ticks.addView(row, U.llp(U.MATCH, U.WRAP, 0, ticks.getChildCount() == 0 ? 0 : 6.5f, 0, 0));
            taken(row);
            return this;
        }

        /** So many have one: the first button says so, and isn't there without any. Right goes there from every row. */
        void ticked(int n) {
            final TextView add = (TextView) buttons.getChildAt(0), skip = (TextView) buttons.getChildAt(1);
            add.setVisibility(n == 0 ? View.GONE : View.VISIBLE);
            if (n > 0) add.setText(Tr.n(R.plurals.su_lists_add, n));
            ((LinearLayout.LayoutParams) skip.getLayoutParams()).leftMargin = n == 0 ? 0 : V.dp(8.5f);
            buttons.getLayoutParams().width = U.WRAP;
            buttons.requestLayout();
            for (View b : new View[] {add, skip}) if (b.getId() == View.NO_ID) b.setId(View.generateViewId());
            for (int i = 0; i < ticks.getChildCount(); i++) ticks.getChildAt(i).setNextFocusRightId(n == 0 ? skip.getId() : add.getId());
        }

        /** They're on their way to Home. */
        void adding() { ((TextView) buttons.getChildAt(0)).setText(Tr.s(R.string.su_adding)); }

        Page button(String name, Runnable run) {
            if (buttons == null) {
                buttons = U.row(SetupActivity.this);
                buttons.setClipChildren(false);
                add(buttons, pictures == null ? 17 : 24);
            }
            TextView b = V.text(SetupActivity.this, name, 14.5f, 600, 0xFFFFFFFF);
            b.setSingleLine(true);
            b.setPadding(V.dp(17), V.dp(9), V.dp(17), V.dp(9));
            press(b, 18, run);
            buttons.addView(b, U.llp(U.WRAP, U.WRAP, buttons.getChildCount() == 0 ? 0 : 8.5f, 0, 0, 0));
            taken(b);
            return this;
        }

        /** The button to press on the remote, with what it says next to it. OK on it does {@code run}. */
        Page press(String name, Runnable run) {
            LinearLayout row = U.row(SetupActivity.this);
            row.setClipChildren(false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            FrameLayout b = new FrameLayout(SetupActivity.this);
            Icon house = new Icon(SetupActivity.this, Icon.HOUSE);
            b.addView(house, new FrameLayout.LayoutParams(V.dp(23), V.dp(23), Gravity.CENTER));
            press(b, 25, run);
            b.setContentDescription(name);
            row.addView(b, U.llp(V.dp(50), V.dp(50), 0, 0, 14, 0));
            row.addView(V.text(SetupActivity.this, name, 18, 650, 0xFFFFFFFF));
            add(row, 19);
            said += ". " + name;
            taken(b);
            return this;
        }

        /** Someone in Nuvio: their name and colour there. */
        Page face(NuvioAccount.Person p, Runnable run) {
            if (faces == null) {
                faces = U.row(SetupActivity.this);
                faces.setClipChildren(false);
                add(faces, 12.5f);
            }
            final AvatarArt.AvatarView v = new AvatarArt.AvatarView(SetupActivity.this);
            v.bindRaw(p.color, Profiles.Model.initial(p.name), null, null);
            final LinearLayout f = U.col(SetupActivity.this);
            f.setGravity(Gravity.CENTER_HORIZONTAL);
            final FrameLayout box = new FrameLayout(SetupActivity.this); // with room for the ring around it
            box.addView(v, new FrameLayout.LayoutParams(V.dp(82), V.dp(82), Gravity.CENTER));
            f.addView(box, U.llp(V.dp(91), V.dp(91), 0, 0, 0, 2.5f));
            final GradientDrawable ring = new GradientDrawable();
            ring.setShape(GradientDrawable.OVAL);
            ring.setStroke(V.ringPx(), V.FOCUS);
            TextView name = V.text(SetupActivity.this, p.name, 14.5f, 600, 0xFFFFFFFF);
            name.setSingleLine(true);
            V.ellipsize(name);
            name.setGravity(Gravity.CENTER);
            f.addView(name, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
            f.setFocusable(true);
            f.setFocusableInTouchMode(true);
            f.setAlpha(0.8f);
            f.setContentDescription(p.name);
            f.setOnFocusChangeListener((x, has) -> {
                box.setForeground(has ? ring : null);
                f.setAlpha(has ? 1f : 0.8f);
            });
            f.setOnClickListener(x -> run.run());
            faces.addView(f, U.llp(V.dp(95), U.WRAP, faces.getChildCount() == 0 ? -6.5f : 13, 0, 0, 0)); // the first circle starts where the words do
            taken(f);
            return this;
        }

        /** How it is with one thing, or one person; {@code good}: with a tick. Null: not connected. */
        Page line(String name, String how, boolean good) {
            if (how == null) how = Tr.s(R.string.nc_off);
            if (lines == null) {
                lines = U.col(SetupActivity.this);
                col.addView(lines, U.llp(V.px(TEXT), U.WRAP, 0, 11, 0, 0));
            }
            LinearLayout l = U.row(SetupActivity.this);
            l.setGravity(Gravity.CENTER_VERTICAL);
            l.setPadding(0, V.dp(6), 0, V.dp(6));
            Icon tick = tick();
            tick.setVisibility(good ? View.VISIBLE : View.INVISIBLE);
            l.addView(tick, U.llp(V.dp(13), V.dp(13), 0, 0, 10, 0));
            TextView n = V.text(SetupActivity.this, name, 15, 600, 0xFFFFFFFF), h = V.text(SetupActivity.this, how, 15, 400, 0xC7FFFFFF);
            n.setPadding(0, 0, V.dp(10), 0);
            l.addView(n, new LinearLayout.LayoutParams(0, U.WRAP, 1));
            l.addView(h, new LinearLayout.LayoutParams(0, U.WRAP, 1));
            lines.addView(l, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
            View under = new View(SetupActivity.this);
            under.setBackgroundColor(0x21FFFFFF);
            lines.addView(under, new LinearLayout.LayoutParams(U.MATCH, 1));
            said += ". " + name + " " + how;
            return this;
        }

        private void taken(View v) {
            if (first == null) first = v;
            last = v;
        }

        private void press(View v, float round, Runnable run) {
            v.setFocusable(true);
            v.setFocusableInTouchMode(true);
            final GradientDrawable idle = V.shape(0xA8141822, round, 0x2BFFFFFF), lit = V.shape(0xC74A5060, round, 0);
            lit.setStroke(V.ringPx(), V.FOCUS);
            v.setBackground(idle);
            v.setOnFocusChangeListener((x, has) -> v.setBackground(has ? lit : idle));
            v.setOnClickListener(x -> run.run());
        }

        /** Room for a code, which comes in a moment; or for another one, when the TV's address changed under the first. */
        void side() {
            if (side != null) {
                for (int i = side.getChildCount() - 1; i >= 0; i--) if (side.getChildAt(i) != card && side.getChildAt(i) != small) side.removeViewAt(i);
                card.removeAllViews();
                card.setBackground(V.shape(0x14FFFFFF, 15, 0));
                small.setText("");
                return;
            }
            side = U.col(SetupActivity.this);
            side.setGravity(Gravity.CENTER_HORIZONTAL);
            card = new FrameLayout(SetupActivity.this);
            card.setBackground(V.shape(0x14FFFFFF, 15, 0));
            side.addView(card, new LinearLayout.LayoutParams(V.px(210), V.px(210)));
            side.addView(small = under("", 11.5f, 500, 0xB3FFFFFF), U.llp(U.MATCH, U.WRAP, 0, 12, 0, 0));
        }

        private TextView under(String s, float size, int weight, int color) {
            TextView t = V.text(SetupActivity.this, s, size, weight, color);
            t.setGravity(Gravity.CENTER);
            t.setLineSpacing(0, 1.12f);
            V.evenLines(t);
            return t;
        }

        /** The code; null: no network. {@code address}: for who can't scan it; {@code more}: in small letters under it. */
        void code(Bitmap qr, String address, String more) {
            if (qr == null) {
                small.setText(Tr.s(R.string.phone_needs_network));
                return;
            }
            GradientDrawable white = new GradientDrawable();
            white.setColor(0xFFFFFFFF);
            white.setCornerRadius(V.pxf(15));
            card.setBackground(white);
            ImageView v = new ImageView(SetupActivity.this);
            v.setImageBitmap(qr);
            v.setContentDescription(Tr.s(R.string.su_scan));
            FrameLayout.LayoutParams in = new FrameLayout.LayoutParams(U.MATCH, U.MATCH);
            in.setMargins(V.px(14), V.px(14), V.px(14), V.px(14));
            card.addView(v, in);
            int i = 1;
            if (address != null) side.addView(under(address, 11.5f, 500, V.accent()), i++, U.llp(U.MATCH, U.WRAP, 0, 10, 0, 0));
            side.addView(under(Tr.s(R.string.su_scan), 13.5f, 500, 0xE0FFFFFF), i, U.llp(U.MATCH, U.WRAP, 0, address == null ? 12 : 5, 0, 0));
            ((LinearLayout.LayoutParams) small.getLayoutParams()).topMargin = V.dp(3);
            small.setText(more);
            appear(card, 0);
        }

        /** The short code itself, to read from the couch and type on another screen. */
        void typed(String code) {
            TextView t = under(code, 20, 700, 0xFFFFFFFF);
            t.setLetterSpacing(0.08f);
            side.addView(t, U.llp(U.MATCH, U.WRAP, 0, 5, 0, 0));
        }

        void show() {
            final boolean with = side != null, apps = box != null;
            final int left = V.px(V.edge(SetupActivity.this)), wide = pictures != null ? V.px(960) - 2 * left : V.px(apps ? 425 : with ? WIDE : WIDER), room = U.H - 2 * V.px(36);
            if (HomeActivity.onScreen()) root.setBackground(pictures != null || apps ? new ColorDrawable(0xBD06080E) : shade()); // words all over the screen: dark all over
            all.setClipChildren(false);
            FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(wide, U.WRAP, Gravity.CENTER_VERTICAL | Gravity.START);
            cp.leftMargin = left;
            all.addView(col, cp);
            if (with) {
                final int across = apps ? V.px(960) - 2 * left - wide - V.px(26) : V.px(270);
                FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(across, U.WRAP, Gravity.CENTER_VERTICAL | Gravity.END);
                sp.rightMargin = apps ? left : V.px(56);
                all.addView(side, sp);
                if (apps) {
                    side.measure(View.MeasureSpec.makeMeasureSpec(across, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                    sp.height = side.getMeasuredHeight();
                    fit(side, across, Math.min(1f, room / (float) sp.height), sp.height);
                }
            }
            if (ticks != null && ticks.getChildCount() > 4) {
                ticks.measure(View.MeasureSpec.makeMeasureSpec(V.px(430), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                scroll.getLayoutParams().height = Math.round(ticks.getMeasuredHeight() * 4.5f / ticks.getChildCount());
                scroll.setVerticalFadingEdgeEnabled(true);
            }
            // large text, or a long language: a touch smaller rather than off the screen
            col.measure(View.MeasureSpec.makeMeasureSpec(wide, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            cp.height = col.getMeasuredHeight(); // also when that's more than the screen: its last line isn't squeezed before it's made smaller
            int across = 0;
            for (LinearLayout row : new LinearLayout[] {buttons, faces}) if (row != null) {
                row.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                across = Math.max(across, row.getMeasuredWidth());
                row.getLayoutParams().width = row.getMeasuredWidth(); // as wide as it is: made smaller as a whole, not its last button
            }
            float fit = Math.min(1f, Math.min(room / (float) col.getMeasuredHeight(), wide / (float) Math.max(1, across)));
            fit(col, 0, fit, cp.height);

            final Page was = page;
            page = this;
            root.addView(all, 0, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            if (first != null) first.requestFocus(); // before the old one goes, or Android picks where it lands
            if (was != null) root.removeView(was.all);
            appear(all, V.px(8));
            root.announceForAccessibility(said);
        }

        private void fit(View v, float x, float size, int tall) {
            v.setPivotX(x);
            v.setPivotY(tall / 2f);
            v.setScaleX(size);
            v.setScaleY(size);
        }

        private void appear(View v, float from) {
            if (Motion.reduced(SetupActivity.this)) return;
            v.setAlpha(0f);
            v.setTranslationY(from);
            v.animate().alpha(1f).translationY(0f).setDuration(260).start();
        }
    }
}
