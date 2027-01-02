package com.vesper.home;

import java.io.BufferedReader;
import java.io.File;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The second half of 1.10.1: what was found next to another launcher (31 Dec 2026). Plain Java, off the TV. */
public final class MoreChecks {
    private static int checks;

    public static void main(String[] args) throws Exception {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"));
        Tr.use(RefreshRegression.HostText.read("launcher/res/values/strings.xml"));
        channelAgain();
        sleeps();
        shifted();
        slowSite();
        staysOut();
        androidSays();
        newSeason();
        passedBy();
        songRows();
        seeAllOnlyForMore();
        twoLines();
        roomForIt();
        nameOfThePlayer();
        logoByImdbNumber();
        threeTesters();
        System.out.println("PASS the rest of 1.10.1: " + checks + " checks");
    }

    // ------------------------------------------------------------------ three testers on two TVs (31 December)

    private static void threeTesters() throws Exception {
        String home = src("HomeActivity.java"), search = src("SearchSheet.java"), page = src("DetailsSheet.java"), wall = src("HeroWall.java");
        // a film you only pass while you hold the arrow doesn't fill the screen
        truth(HomeActivity.passing(true, 0) && HomeActivity.passing(true, 500) && HomeActivity.passing(true, 649), "the arrow is still down: it may be held, and Android's first repeat takes up to half a second");
        truth(!HomeActivity.passing(true, 650), "but at the end of a row it does come, held or not");
        truth(!HomeActivity.passing(false, 0), "let go: at once, as before");
        String keys = cut(home, "@Override public boolean dispatchKeyEvent(KeyEvent e) {", "\n    }\n"), hero = cut(home, "    private void setHero(final Object key", "\n    }\n");
        truth(ordered(keys, "if (e.getAction() == KeyEvent.ACTION_UP && isDpad(e.getKeyCode())) dpadDown = false;", "if (ambient) {", "if (chooser != null) {", "dpadDown = true;", "if (sheetOpen()) return super.dispatchKeyEvent(e);"), "its release is always heard, whatever else is up");
        truth(cut(home, "@Override protected void onPause() {", "\n    }\n").contains("dpadDown = false;") && cut(home, "@Override public void onWindowFocusChanged(boolean has) {", "\n    }\n").contains("else okHeld = dpadDown = false;"), "and when another window gets it: not down any more");
        truth(ordered(hero, "if (pendingHero != null) U.MAIN.removeCallbacks(pendingHero);", "if (!turn && passing(dpadDown, SystemClock.uptimeMillis() - since)) {", "U.MAIN.postDelayed(this, 40);", "return;", "setHeroNow(key,", "\"greet\".equals(key) ? 0 : 140);"), "it waits, and the next film takes its place; the Spotlight's own turn never waits");
        // the logo at once, not the letters first
        String now = cut(home, "    private void setHeroNow(", "\n    }\n"), logo = cut(home, "    private void loadHeroLogo(", "\n    }\n");
        truth(ordered(now, "hero.setTranslationY(V.dpf(12));", "if (!instant) {", "logoAwaited = null;", "if (token != heroToken) return;", "else hero.animate().alpha(ambient ? 0f : 1f)", "if (TextUtils.isEmpty(effectiveLogo)) logoAwaited.run();", "if (logoAwaited == wait) wait.run(); }, LOGO_WAIT_MS);", "} else logoAwaited = null;", "loadHeroLogo(effectiveLogo);"), "without a logo right away, else with it, and never later than that");
        truth(ordered(logo, "if (token != heroToken) return;", "heroTitle.setVisibility(logo ? View.GONE : View.VISIBLE);", "if (logoAwaited != null) logoAwaited.run();") && number(home, "LOGO_WAIT_MS = ") <= 250, "a black one or none: the letters, just as soon");
        truth(ordered(cut(home, "    private void exitAmbient(boolean animate) {", "\n    }\n"), "ambient = ambientUp = false;", "if (shownToken == heroToken) {", "hero.animate().cancel();", "hero.setTranslationY(0);", "hero.setAlpha(1f);"), "awake again while they still went for Ambient: they stay; ones that aren't written yet come by themselves");
        // Home is Home: the ring on its own starting point
        String pressed = cut(home, "@Override protected void onNewIntent(Intent intent) {", "\n    }\n");
        truth(ordered(pressed, "searchUnderDetails = false;", "searchSheet.gone();", "homeOverSearch = true;", "searchSheet.dismiss();", "lastDetailsFocus = startingPoint();", "lastDetailsRow = null;", "lastDetailsList = null;", "detailsSheet.dismiss();", "focusDefault();"), "also over Search and a film's page");
        truth(home.contains("if (homeOverSearch) {") && count(home, "                fromSearch();\n") == 1 && ordered(cut(home, "    private void openDetails(Nuvio.Item item, boolean fromSearch) {", "\n    }\n"), "if (fromSearch) {", "fromSearch();", "detailsSheet.show(item, true);", "return;", "getCurrentFocus()"), "a film or a person from Search: never what Android gave the ring meanwhile");
        truth(cut(home, "    private void fromSearch() {", "\n    }\n").contains("lastDetailsFocus = searchBtn != null ? searchBtn : spotBtn;"), "but Search's own button");
        truth(count(home, "wall.show(") == 1 && home.contains("        wall.show(picture, fadeMs);\n        if (detailsSheet != null) detailsSheet.homeShows();"), "whatever Home shows, the page over it hears of it");
        // Search
        truth(ordered(cut(search, "        input.setOnKeyListener((v, code, ev) -> {", "\n        });\n"), "if (downToResults.onKey(v, code, ev)) return true;", "ev.getAction() != KeyEvent.ACTION_DOWN", "if (at != input.getSelectionStart()) return false;", "KEYCODE_DPAD_RIGHT && at == input.length()", "clearBtn.getVisibility() == View.VISIBLE ? clearBtn : closeBtn", "KEYCODE_DPAD_LEFT && at <= 0 && phoneBtn.requestFocus()"), "Right past the end of the text and Left before it leave the field");
        truth(ordered(cut(search, "        final View.OnKeyListener barKeys = ", "\n        };\n"), "if (!typed(ch)) return false;", "if (before) input.setText(\"\");", "input.append("), "typing over last time's words: a new search");
        truth(SearchSheet.added("salt", "saltb").equals("b") && SearchSheet.added("salt", "salt blue").equals(" blue") && SearchSheet.added("salt", "sal").equals("sal") && SearchSheet.added("salt", "xsalt").equals("xsalt") && SearchSheet.added("salt", "salt").equals("salt") && SearchSheet.added("", "s").equals("s"), "also in the field itself, whatever the keyboard does: letters behind them are new, a change in them isn't");
        truth(ordered(cut(search, "@Override public void afterTextChanged(Editable s) {", "\n            }\n"), "own = before ? added(last, typed) : typed;", "before = false;", "if (made < 0 || made >= last.length()) s.delete(0, last.length());", "put(own);", "return;", "U.MAIN.postDelayed(runSearch, 420);") && count(search, "input.setText(") == 3 && count(search, "        put(") >= 5, "once, and never with words from your voice, your phone or an earlier search");
        truth(cut(search, "    void show() {", "\n    }\n").contains("before = !last.isEmpty();") && !cut(search, "    void reopen() {", "\n    }\n").contains("before") && cut(search, "@Override public void afterTextChanged(Editable s) {", "\n            }\n").contains("before = false;"), "not once you've typed, nor back from a film");
        truth(ordered(cut(search, "    void dismiss(boolean notifyDismiss) {", "\n    }\n"), "if (!notifyDismiss) {", "U.MAIN.postDelayed(under, Motion.reduced(act) ? 0 : FilmPage.OVER_MS * 3 / 4);", "return;", "Motion.close(") && cut(search, "    private void away() {", "\n").contains("if (!open && overlay.getParent() == host) host.removeView(overlay);") && cut(search, "    private void showOverlay() {", "\n    }\n").contains("U.MAIN.removeCallbacks(under);"), "the page comes over Search, and Home isn't seen in between");
        truth(FilmPage.cover(0.5f) == 1f && FilmPage.OVER_MS * 3 / 4 > FilmPage.OVER_MS / 2, "it goes once the page covers it");
        // a film's page
        truth(ordered(cut(page, "    private LinearLayout whole(boolean row) {", "\n    }\n"), "hasOverlappingRendering() { return false; }") && page.contains("upper = whole(false);"), "while the words fade, the ring of the first button isn't cut off");
        for (String row : new String[] {"eyeRow", "actionsRow", "lower", "personTop"}) truth(page.contains("        " + row + " = whole(true);"), "nor in " + row);
        truth(page.contains("((LinearLayout.LayoutParams) simCol.getLayoutParams()).leftMargin = d.cast.isEmpty() ? 0 : V.dp(42);"), "without a cast the films start where the page does");
        String node = cut(page, "    private void bindNode(NavNode node, boolean arrives) {", "\n    }\n");
        truth(ordered(node, "boolean again = node.seen && pictured != node.over;", "if (!node.seen) node.over = pictured;", "node.seen = true;", "bindPerson(node);", "if (again) behindPerson(node.over);"), "back on an actor from a film of theirs: the picture that was behind them");
        truth(ordered(cut(page, "    private void behindPerson(Nuvio.Item film) {", "\n    }\n"), "pictured = film;", "film(addresses(film), 0, loadToken);", "filmArt(was.current(), loadToken);", "noArt(loadToken);"), "the film's, else Home's, else none");
        truth(count(cut(page, "    private void tinted(", "\n    }\n"), "accent()") >= 1 && cut(page, "    private void tinted(", "\n    }\n").contains("if (c.hasFocus()) ((TextView) c.getChildAt(1)).setTextColor(accent());"), "and a name with the ring in that picture's colour");
        truth(ordered(cut(page, "    boolean handleBack() {", "\n    }\n"), "if (turning != null) turned();", "turnTo(history.pop());"), "Back while the words still go: that one is there first");
        truth(ordered(cut(page, "    private void nameToo() {", "\n    }\n"), "if (pictureIn && factsIn && !nameIn)", "nameIn(token), FilmPage.NAME_WAIT_MS") && FilmPage.NAME_WAIT_MS <= 400 && count(page, "        nameToo();\n") == 2, "a slow logo holds up the words only a moment");
        // the same picture loaded again: over the one that's up, not next to it
        truth(ordered(cut(wall, "    void same(Bitmap b, int fadeMs) {", "\n    }\n"), "final ImageView was = driftView;", "final int its = way;", "- driftStart;", "show(b, fadeMs);", "along = was;", "way = its;", "starts(System.currentTimeMillis() - been);", "place(driftView, been,"), "it goes on where the drift has the other");
        truth(cut(wall, "    private final Runnable driftTick = new Runnable() {", "\n    };\n").contains("if (along != null) place(along, elapsed, cycle(driftMs), getWidth(), getHeight());") && count(wall, "along = null;") == 3, "and they move together until the other is gone");
    }

    private static int number(String s, String before) {
        int i = s.indexOf(before) + before.length(), j = i;
        while (Character.isDigit(s.charAt(j))) j++;
        return Integer.parseInt(s.substring(i, j));
    }

    // ------------------------------------------------------------------ a channel that stops by itself

    private static void channelAgain() throws Exception {
        GuideActivity.Again a = new GuideActivity.Again();
        long[] waits = new long[6];
        for (int i = 0; i < waits.length; i++) waits[i] = a.next();
        equal("[10000, 30000, 60000, 120000, 300000, -1]", java.util.Arrays.toString(waits), "\"not working\": five more tries in under ten minutes, then it's left alone");
        a.plays();
        equal(10_000L, a.next(), "a picture that stayed: from the start");
        a.next();
        a.fresh();
        equal(10_000L, a.next(), "and another channel too");
        a = new GuideActivity.Again();
        truth(a.sameLink(1_000), "frozen: the same link first");
        truth(!a.sameLink(1_000 + 60_000), "again a minute later: the next one");
        truth(!a.sameLink(1_000 + 60_000 + 179_000), "and again");
        truth(a.sameLink(1_000 + 60_000 + 179_000 + 181_000), "fine for three minutes: the same one gets its chance");
        a.fresh();
        truth(a.sameLink(1_000 + 60_000 + 179_000 + 182_000), "another channel: nothing counts");
        a.goesOn();
        truth(!a.still(0, 0) && !a.still(0, 60_000), "one that never moved can't tell");
        truth(!a.still(5_000, 65_000) && !a.still(5_000, 70_000) && !a.still(5_000, 79_999), "it moved, and stands still");
        truth(a.still(5_000, 80_000), "for a quarter of a minute: frozen, also when the player says nothing");
        truth(!a.still(900, 85_000) && a.still(900, 100_000), "a stream that begins to count again moves too");
        truth(!a.still(-1, 105_000) && !a.still(-1, 200_000) && !a.still(7, 205_000) && !a.still(7, 300_000), "not playing is no freeze");
        a.still(8, 301_000);
        a.goesOn();
        truth(!a.still(8, 400_000) && !a.still(8, 500_000), "after a stop it starts again");
        a = new GuideActivity.Again();
        truth(!a.still(1_000, 0) && !a.still(0, 5_000) && !a.still(0, 20_000) && !a.still(0, 60_000), "from somewhere back to nothing isn't going on");
        for (int i = 0; i < 3; i++) {
            a.goesOn();
            truth(!a.still(0, i * 60_000) && !a.still(9_000, i * 60_000 + 5_000) && a.still(9_000, i * 60_000 + 20_000), "a player that can't tell for long: opened again");
        }
        a.goesOn();
        truth(!a.still(0, 200_000) && !a.still(9_000, 205_000) && !a.still(9_000, 230_000) && !a.still(9_000, 900_000), "three times, and then it's left alone");
        a.goesOn();
        for (int i = 0; i <= 8; i++) truth(!a.still(i * 5_000, 1_000_000 + i * 5_000), "it goes on for half a minute");
        truth(a.still(40_000, 1_055_000), "so it can tell after all");
        for (int i = 0; i < 3; i++) {
            a.goesOn();
            a.still(0, 2_000_000 + i * 60_000);
            a.still(9_000, 2_005_000 + i * 60_000);
            a.still(9_000, 2_020_000 + i * 60_000);
        }
        a.fresh();
        a.goesOn();
        truth(!a.still(0, 0) && !a.still(1, 5_000) && a.still(1, 20_000), "another channel: from the start");
        equal(0L, a.closed(30_000), "closed after half a minute or more: it starts over at once");
        equal(3_000L, a.closed(0), "closed at once: not over and over");
        equal(3_000L, a.closed(2_000), "twice");
        equal(3_000L, a.closed(29_999), "three times");
        equal(-1L, a.closed(0), "the fourth time it's no stream: the next link");
        equal(3_000L, a.closed(0), "which gets its own chances");
        equal(0L, a.closed(40_000), "one that played");
        equal(3_000L, a.closed(0), "counts from the start");

        String g = src("GuideActivity.java");
        String play = cut(g, "    private void play(Ch c, int idx) {", "\n    }\n");
        truth(ordered(play, "dropZap();", "dropWaits();", "tuneAddon(c)", "tryOrder(c)"), "whatever is tuned: nothing of the last stream waits any more");
        truth(ordered(play, "if (links == 0) { quiet = false;", "gd_not_working", "tryLater();", "return;"), "every link failed: later again; without a link there's nothing to try");
        truth(ordered(cut(g, "    private void tuneAddon(final Ch c) {", "\n    }\n"), "quiet = false;", "gd_addon_no_links", "gd_addon_get_failed", "tryLater();"), "an add-on that didn't answer too");
        truth(play.contains("rendered = false;\n        heard = false;\n        startedAt = 0;"), "each stream starts at nothing");
        String waits2 = cut(g, "    private void dropWaits() {", "\n    }\n");
        for (String task : new String[] {"freezeTask", "againTask", "reopenTask"}) truth(waits2.contains("removeCallbacks(" + task + ")"), task + " is let go");
        truth(cut(g, "    private void anew() {", "\n    }\n").contains("dropWaits();"), "and when you choose");
        String stop = cut(g, "    private void stopVideo() {", "\n    }\n");
        truth(stop.contains("anew();") && stop.contains("removeCallbacks(playsTask)") && stop.contains("removeCallbacks(pulse)"), "the guide is gone: nothing of it stays");
        truth(play.contains("removeCallbacks(pulse);"), "nor while the next one comes");
        truth(ordered(cut(g, "    private final Runnable pulse = ", "\n    } };"), "if (stopped || playing == null) return;", "again.still(video.place(),", "froze();", "postDelayed(this, Again.PULSE_MS)"), "looked at while it plays");
        truth(ordered(cut(g, "    private void showCover(int kind, String title, String sub) {", "\n    }\n"), "removeCallbacks(pulse);", "if (plays) {", "again.goesOn();", "again.still(video.place(), SystemClock.elapsedRealtime());", "postDelayed(pulse, Again.PULSE_MS);"), "from its first picture on");
        truth(cut(g, "    private void closed() {", "\n    }\n").contains("play(playing, links < 2 ? 0 : same ? Math.min(streamIdx, links - 1) : (streamIdx + 1) % links);") && play.contains("if (idx == 0 && !byItself) c.streams = tryOrder(c);"), "one that keeps ending lets the next link have a go, and with one link it's that one");
        truth(g.contains("video.setOnErrorListener((mp, what, extra) -> { dropped(); return true; });") && g.contains("video.setOnCompletionListener(mp -> closed());"), "both ends of a stream");
        truth(ordered(cut(g, "MEDIA_INFO_BUFFERING_START)", "return false;"), "watchFreeze();", "MEDIA_INFO_BUFFERING_END", "removeCallbacks(freezeTask)", "COVER_NONE", "else if (heard) audioCheck.run();"),
                "a stop is timed, going on ends that, and a radio station has its own card back");
        String dropped = cut(g, "    private void dropped() {", "\n    }\n");
        truth(dropped.contains("(rendered || heard) && startedAt > 0") && dropped.contains(">= Again.PLAYED_MS) froze(); else failStream();"), "an error after a good while is a lost line, not a bad link");
        equal(4, count(g, "{ anew(); play(c, 0); }") + count(g, "anew();\n        goTo(c);") + count(g, "anew(); if (playing == in) nextStream();"), "chosen, previewed, zapped, or another link: from the start");
        truth(cut(g, "    private void watchFreeze() {", "\n    }\n").contains("if (rendered || heard) U.MAIN.postDelayed(freezeTask, Again.FREEZE_MS);"), "only what played can freeze");
        truth(cut(g, "    private void froze() {", "\n    }\n").contains("if (again.sameLink(SystemClock.elapsedRealtime())) reopen(); else failStream();"), "the same link, and then the next");
        truth(g.contains("            U.MAIN.postDelayed(playsTask, Again.PLAYED_MS);"), "a picture has to stay before it counts");
        truth(cut(g, "    private void tryLater() {", "\n    }\n").contains("long wait = again.next();\n        if (wait > 0 && !stopped) U.MAIN.postDelayed(againTask, wait);"), "later, a few times");
        truth(cut(g, "    private void anew() {", "\n    }\n").contains("again.fresh();"), "a channel you choose begins without the last one's waits");
        truth(g.contains("final boolean tell = !quiet && !byItself;"), "no banner for what goes by itself");
        truth(g.contains("grid.invalidate(); updateInfo(); keepFresh();"), "looked at every minute");
        String again = cut(g, "    private void tryAgain() {", "\n    }\n");
        truth(again.contains("stopped || paused || isFinishing() || playing == null || zapDue || coverKind != COVER_ERROR") && ordered(again, "quiet = true;", "play(playing, 0);"), "only while it says so, and not in the way of a channel you're on your way to");
        String net = cut(g, "    private void listenNetwork(boolean on) {", "\n    }\n");
        truth(ordered(net, "registerDefaultNetworkCallback(cb, U.MAIN)", "unregisterNetworkCallback(cb)"), "told when the internet is back, and only while the guide is there");
        truth(g.contains("paused = false;\n        listenNetwork(true);") && g.contains("paused = true; listenNetwork(false); }"), "from front to not in front");
        truth(!cut(g, "    static final class Again {", "\n    }\n").contains("Cur"), "no title or link in it");
        String fresh = cut(g, "    private void keepFresh() {", "\n    }\n");
        truth(fresh.contains("!loadDue(loadedAt, now, loadMissed ? misses + 1 : 0, all.isEmpty(), now - pressedAt) || busy()") && g.contains("private boolean busy() { return paused || glassMenu.isOpen() || dropOpen() || !find.isEmpty() || coverKind == COVER_ERROR"), "a guide left open is read again by the hour, never under your hands");
    }

    /** The TV's own sleep: Vesper only holds it off while something plays or is on its way. */
    private static void sleeps() throws Exception {
        String g = src("GuideActivity.java");
        String lv = src("LiveVideo.java");
        truth(lv.contains("mp.setScreenOnWhilePlaying(staysOn);") && lv.contains("private boolean staysOn = true;") && cut(src("HomeActivity.java"), "    private void ensureLiveVideo() {", "\n    }\n").contains("liveVideo.maySleep();") && !g.contains("maySleep"),
                "the channel behind Live TV on Home lets the TV sleep, the guide's own doesn't");
        equal(2, count(g, "{ playingIs(c); break; }"), "the list comes in again, a country's or a favourite's: on with the link that's on");
        truth(ordered(cut(g, "    private void play(Ch c, int idx) {", "\n    }\n"), "idx = Math.max(0, idx);", "tuneAddon(c)", "if (idx == 0 && !byItself) c.streams = tryOrder(c);", "playing = c; streamIdx = idx;"), "one that isn't in the list any more: the first of the new ones");
        truth(cut(g, "    private void nextStream() {", "\n    }\n").contains("play(playing, streamIdx + 1);"), "and after it failed too (-1 + 1)");
        GuideActivity.LinkMemory links = new GuideActivity.LinkMemory();
        java.util.List<String> two = java.util.Arrays.asList("http://a/1", "http://a/2");
        links.worked("us:1", "http://a/2"); links.worked("us:1", ""); links.failed("us:1", "", 5);
        equal("[1, 0]", java.util.Arrays.toString(links.order("us:1", two, 10)), "a link that's gone leaves the one that worked where it was: first");
        truth(!cut(g, "    protected void onCreate(Bundle b) {", "\n    }\n").contains("FLAG_KEEP_SCREEN_ON"), "not from the moment the guide opens");
        String show = cut(g, "    private void showCover(int kind, String title, String sub) {", "\n    }\n");
        truth(show.contains("if (kind == COVER_ERROR) getWindow().clearFlags(awake); else getWindow().addFlags(awake);"), "\"not working\" lets the TV sleep");
        truth(ordered(show, "if (quiet && (kind == COVER_TUNING || kind == COVER_BUFFERING)) return;", "coverKind = kind;", "FLAG_KEEP_SCREEN_ON"), "and a try behind it doesn't start that time over");
        String stop = cut(g, "    private void stopVideo() {", "\n    }\n");
        truth(stop.lastIndexOf("clearFlags(") > stop.lastIndexOf("showCover("), "nothing plays: nothing is held off");
        truth(g.contains("tuneStuck(rendered, quiet ? COVER_TUNING : coverKind)"), "a try behind it has a limit too");
        equal(2, count(g, "FLAG_KEEP_SCREEN_ON"), "and nowhere else");
    }

    // ------------------------------------------------------------------ a playlist's time shift

    private static void shifted() throws Exception {
        equal(3600, PlaylistParser.shift("1", 0), "an hour later");
        equal(3600, PlaylistParser.shift(" +1 ", 0), "with its sign");
        equal(-12600, PlaylistParser.shift("-3.5", 0), "earlier, and half an hour");
        equal(19800, PlaylistParser.shift("5,5", 0), "with a comma");
        for (String odd : new String[] {null, "", "  ", "soon", "300", "NaN", "Infinity"}) equal(7, PlaylistParser.shift(odd, 7), "left alone: " + odd);
        PlaylistParser.Result r = PlaylistParser.parseM3u(reader("#EXTM3U url-tvg=\"http://g/x.xml\" tvg-shift=\"2\"\n"
                + "#EXTINF:-1 tvg-id=\"one\" tvg-shift=\"0\",One\nhttp://s/1\n"
                + "#EXTINF:-1 tvg-id=\"one\" tvg-shift=\"+1\",One +1\nhttp://s/2\n"
                + "#EXTINF:-1 tvg-id=\"two\",Two\nhttp://s/3\n"
                + "#EXTINF:-1 tvg-shift=\"-1\",Three\nhttp://s/4\n"));
        String got = "";
        for (PlaylistParser.Entry e : r.channels) got += e.name + " " + e.shift + ", ";
        equal("One 0, One +1 3600, Two 7200, Three -3600, ", got, "its own, or the whole list's");
        StringWriter w = new StringWriter();
        PlaylistParser.writeM3u(r, w);
        PlaylistParser.Result back = PlaylistParser.parseM3u(reader(w.toString()));
        got = "";
        for (PlaylistParser.Entry e : back.channels) got += e.name + " " + e.shift + " " + PlaylistParser.guideKey(e) + ", ";
        equal("One 0 i:one, One +1 3600 i:one|3600, Two 7200 i:two|7200, Three -3600 n:three|-3600, ", got, "kept on the TV, each with a place of its own in the guide");
        equal("\ni:one|3600\ni:two|7200\nn:three|-3600", PlaylistParser.shifts(back), "which ones, and how much: another one is another guide");
        equal("", PlaylistParser.shifts(PlaylistParser.parseM3u(reader("#EXTM3U\n#EXTINF:-1 tvg-id=\"one\",One\nhttp://s/1\n"))), "a list without");

        long day = 1_767_139_200L, noon = day + 12 * 3600; // 31 Dec 2025
        StringBuilder x = new StringBuilder("<tv><channel id=\"three\"><display-name>Three</display-name></channel>");
        for (String id : new String[] {"one", "two", "three"}) for (int h = 6; h < 22; h++) x.append("<programme channel=\"").append(id).append("\" start=\"20251231").append(two(h)).append("0000 +0000\" stop=\"20251231")
                .append(two(h + 1)).append("0000 +0000\"><title>").append(id).append(h).append("</title></programme>");
        PlaylistParser.Want want = PlaylistParser.want(back.channels);
        equal("7200 3600", want.before + " " + want.after, "read as much further, both ways");
        Map<String, List<PlaylistParser.Prog>> g = PlaylistParser.parseXmltv(RefreshRegression.stax(x.append("</tv>").toString()), want, noon, noon + 2 * 3600, new String[1]);
        got = "";
        for (PlaylistParser.Entry e : back.channels) {
            got += e.name + ":";
            for (PlaylistParser.Prog p : g.get(PlaylistParser.guideKey(e))) got += " " + p.t + "@" + (p.s - day) / 3600 + "-" + (p.e - day) / 3600;
            got += ", ";
        }
        equal("One: one12@12-13 one13@13-14, One +1: one11@12-13 one12@13-14, Two: two10@12-13 two11@13-14, Three: three13@12-13 three14@13-14, ", got, "what's on at noon, on each of them");
        // found by its name, as most +1 channels without a number are
        back = PlaylistParser.parseM3u(reader("#EXTM3U\n#EXTINF:-1,Four HD\nhttp://s/1\n#EXTINF:-1 tvg-name=\"Four\" tvg-shift=\"1\",Four +1\nhttp://s/2\n#EXTINF:-1,Four\nhttp://s/3\n#EXTINF:-1 tvg-name=\"Four\" tvg-shift=\"1\",Four plus\nhttp://s/4\n"));
        g = PlaylistParser.parseXmltv(RefreshRegression.stax("<tv><channel id=\"4\"><display-name>Four</display-name></channel><programme channel=\"4\" start=\"20251231120000 +0000\" stop=\"20251231130000 +0000\"><title>Noon</title></programme></tv>"),
                PlaylistParser.want(back.channels), noon, noon + 2 * 3600, new String[1]);
        equal("{n:four=12, n:four|3600=13}", "{n:four=" + (g.get("n:four").get(0).s - day) / 3600 + ", n:four|3600=" + (g.get("n:four|3600").get(0).s - day) / 3600 + "}", "the channel and its +1, both by name");
        String p = src("Playlist.java");
        equal(0, count(p, "guideFp(c, gUrl)") + count(p, "guideFp(c, g)"), "a guide saved without the shift is read again");
        truth(p.contains("url(c) + PlaylistParser.shifts(r)"), "and only for a list that has one");
    }

    private static String two(int n) { return n < 10 ? "0" + n : "" + n; }

    // ------------------------------------------------------------------ one slow site

    private static void slowSite() throws Exception {
        equal("a.b:8", Img.Lane.site("http://A.b:8/x/y.png"), "where it comes from");
        equal("a.b", Img.Lane.site("https://a.b"), "without more");
        equal("", Img.Lane.site("file:///x/y.png") + Img.Lane.site("android.resource://a/b") + Img.Lane.site("x"), "one on the TV has none");
        Img.Lane l = new Img.Lane(32, 3);
        for (int i = 0; i < 5; i++) l.add("http://slow/" + i, Img.Lane.SHOWN, new Img.Lane.Waiter(null, null, null, 100), null);
        l.add("http://quick/1", Img.Lane.SHOWN, new Img.Lane.Waiter(null, null, null, 100), null);
        l.add("http://quick/2", Img.Lane.AHEAD, new Img.Lane.Waiter(null, null, null, 100), null);
        Img.Lane.Job a = l.poll(), b = l.poll(), c = l.poll(), d = l.poll();
        equal("http://slow/0 http://slow/1 http://slow/2 http://quick/1", a.key + " " + b.key + " " + c.key + " " + d.key, "three of a site that doesn't answer, and the next one is another's");
        l.finish(d);
        equal("http://quick/2", (d = l.poll()).key, "also one that's less urgent");
        truth(l.poll() == null, "nothing more for now");
        l.finish(a);
        equal("http://slow/3", (a = l.poll()).key, "one back: room for the next");
        l.slow("slow", Img.Lane.now());
        l.finish(a);
        l.finish(b);
        truth(l.poll() == null, "it didn't answer: one at a time");
        l.finish(c);
        equal("http://slow/4", l.poll().key, "and it still gets that one");
        l = new Img.Lane(32, 3);
        l.slow("slow", Img.Lane.now() - Img.Lane.SLOW_MS - 1);
        for (int i = 0; i < 4; i++) l.add("http://slow/" + i, Img.Lane.SHOWN, new Img.Lane.Waiter(null, null, null, 100), null);
        truth(l.poll() != null && l.poll() != null && l.poll() != null && l.poll() == null, "a minute later: three at a time again");
        final Img.Lane one = new Img.Lane(32, 1);
        for (int i = 0; i < 2; i++) one.add("http://a/" + i, Img.Lane.SHOWN, new Img.Lane.Waiter(null, null, null, 100), null);
        Img.Lane.Job first = one.take();
        final boolean[] came = {false};
        Thread t = new Thread(() -> { try { came[0] = one.take() != null; } catch (InterruptedException e) { } });
        t.setDaemon(true);
        t.start();
        Thread.sleep(50);
        truth(!came[0], "its site is full");
        one.finish(first);
        t.join(2_000);
        truth(came[0], "room again: the one that waited hears it");
        String img = src("Img.java");
        truth(img.contains("private static final Lane FETCH = new Lane(32, 3);") && img.contains("FETCH.slow(Lane.site(w.uri), Lane.now());"), "for what's fetched, and a site that doesn't answer is noted");
        Img.Lane was = new Img.Lane(32);
        for (int i = 0; i < 5; i++) was.add("http://slow/" + i, Img.Lane.SHOWN, new Img.Lane.Waiter(null, null, null, 100), null);
        for (int i = 0; i < 5; i++) truth(was.poll() != null, "making pictures ready has no such limit");
    }

    // ------------------------------------------------------------------ taken out of Continue watching

    private static void staysOut() throws Exception {
        Map<String, Long> m = new LinkedHashMap<>();
        for (int i = 0; i < 125; i++) m.put("movie:" + i, 1_000L + i);
        Map<String, Long> back = HomeActivity.parseHiddenCw(HomeActivity.formatHiddenCw(m));
        equal(120, back.size(), "as many as before");
        truth(back.containsKey("movie:124") && back.containsKey("movie:5") && !back.containsKey("movie:4"), "the newest stay, the oldest go");
        m.put("movie:0", 9_000L);
        back = HomeActivity.parseHiddenCw(HomeActivity.formatHiddenCw(m));
        truth(back.containsKey("movie:0") && !back.containsKey("movie:5"), "one hidden again is new");
        for (String k : m.keySet()) m.put(k, 5L);
        equal(120, HomeActivity.parseHiddenCw(HomeActivity.formatHiddenCw(m)).size(), "all at once: no more either");
        equal("", HomeActivity.formatHiddenCw(new LinkedHashMap<String, Long>()), "none");
        truth(ordered(cut(src("HomeActivity.java"), "    private void hideContinueItem(", "\n    }\n"), "final String was =", "undoHide = () -> {", "parseHiddenCw(was).entrySet()) now.putIfAbsent(", "if (before == null) now.remove(key);", "formatHiddenCw(now)"), "Back brings the oldest one back too, when this was one too many");
    }

    // ------------------------------------------------------------------ what Android wrote down

    private static void androidSays() throws Exception {
        String got = "";
        for (int i = 0; i <= 14; i++) if (!CrashGuard.kind(i).isEmpty()) got += i + " " + CrashGuard.kind(i) + ", ";
        equal("3 too little memory, 4 crash, 5 crash in native code, 6 froze, 7 didn't start, 9 used too much, ", got, "only what's wrong");
        equal("GuideActivity.play:2410", CrashGuard.busyWith("Subject: Input dispatching timed out\n\n\"Signal Catcher\" daemon\n  at com.vesper.home.Other.x(Other.java:1)\n\n\"main\" prio=5 tid=1 Native\n"
                + "  | group=\"main\"\n  native: #00 pc 0001\n  at android.media.MediaPlayer._reset(Native method)\n  at com.vesper.home.GuideActivity.play(GuideActivity.java:2410)\n  at com.vesper.home.GuideActivity.watch(GuideActivity.java:2300)\n\n"), "where Vesper was");
        equal("", CrashGuard.busyWith("\"main\" prio=5\n  at android.os.MessageQueue.next(MessageQueue.java:1)\n\n\"x\"\n  at com.vesper.home.Other.x(Other.java:1)\n") + CrashGuard.busyWith(""), "nothing of another thread");
        String c = cut(src("CrashGuard.java"), "    static String byAndroid(Context c) {", "\n    }\n");
        truth(c.contains("SDK_INT < 30) return \"\";") && !c.contains("getDescription") && c.contains("catch (Throwable ignored)"), "from Android 11, without Android's own words, and never in the way");
    }

    // ------------------------------------------------------------------ a new season

    private static void newSeason() throws Exception {
        final long day = 86_400_000L, now = 1_000 * day;
        equal(990 * day, NuvioConnect.news(700 * day, 990 * day, now), "it came out after you watched, ten days ago");
        equal(0L, NuvioConnect.news(995 * day, 990 * day, now), "it was there when you watched the one before");
        equal(0L, NuvioConnect.news(700 * day, now + 1, now), "not yet");
        equal(0L, NuvioConnect.news(700 * day, now - 60 * day, now) + NuvioConnect.news(700 * day, 0, now), "too long ago, or nobody knows");
        equal(1_767_139_200_000L, NuvioConnect.day("2025-12-31"), "TMDB's day");
        equal(0L, NuvioConnect.day("") + NuvioConnect.day("soon") + NuvioConnect.day("2025-13-41"), "no day");
        Map<String, NuvioConnect.News> all = NuvioConnect.News.read("tt1|5|6|7\nodd\ntt2|x|6|7\ntmdb:3|1|0|2");
        equal("tt1|5|6|7\ntmdb:3|1|0|2", NuvioConnect.News.text(all), "kept as lines, an odd one left out");
        equal(0, NuvioConnect.News.read("").size(), "none");
        Nuvio.Item old = new Nuvio.Item(), film = new Nuvio.Item();
        old.title = "Back";
        old.engaged = System.currentTimeMillis() - 300 * day;
        old.positionMs = film.positionMs = 60 * 60_000L;
        old.durationMs = film.durationMs = 100 * 60_000L;
        film.title = "Film";
        film.engaged = System.currentTimeMillis() - 20 * day;
        java.util.ArrayList<Nuvio.Item> row = new java.util.ArrayList<>(java.util.Arrays.asList(film, old));
        HomeActivity.tidyContinue(row);
        equal(1, row.size(), "300 days ago: not in the row");
        old.news = System.currentTimeMillis() - 10 * day;
        row = new java.util.ArrayList<>(java.util.Arrays.asList(film, old));
        HomeActivity.tidyContinue(row);
        equal("Back Film", row.get(0).title + " " + row.get(1).title, "with a new episode it is, and where that belongs");
    }

    // ------------------------------------------------------------------ suggestions you keep passing by

    private static void passedBy() throws Exception {
        Map<String, long[]> m = new LinkedHashMap<>();
        for (int d : new int[] {100, 100, 103, 107, 110}) ForYou.Passed.saw(m, "movie:1", d);
        equal("[100, 110, 4]", java.util.Arrays.toString(m.get("movie:1")), "once a day");
        truth(!ForYou.Passed.rests(m.get("movie:1"), 111), "four days isn't enough");
        truth(ForYou.Passed.saw(m, "movie:1", 113), "the fifth is new");
        truth(!ForYou.Passed.rests(m.get("movie:1"), 113), "five within two weeks isn't either");
        ForYou.Passed.saw(m, "movie:1", 114);
        truth(ForYou.Passed.rests(m.get("movie:1"), 114) && ForYou.Passed.rests(m.get("movie:1"), 114 + 89), "two weeks: it rests, for three months");
        truth(!ForYou.Passed.rests(m.get("movie:1"), 114 + 90) && !ForYou.Passed.rests(m.get("movie:1"), 113), "then it may come back; and never with a clock that was ahead");
        ForYou.Passed.saw(m, "movie:1", 210);
        equal("[210, 210, 1]", java.util.Arrays.toString(m.get("movie:1")), "and counts from the start");
        ForYou.Passed.saw(m, "movie:1", 205);
        equal("[205, 205, 1]", java.util.Arrays.toString(m.get("movie:1")), "the clock went back: too");
        m.clear();
        for (int i = 0; i < 320; i++) m.put("tv:" + i, new long[] {400 + i, 400 + i, 1});
        m.put("tv:old", new long[] {1, 700 - 181, 2});
        Map<String, long[]> back = ForYou.Passed.read(ForYou.Passed.text(m, 720));
        truth(back.size() < 300 && !back.containsKey("tv:old") && back.containsKey("tv:319"), "what's long gone isn't kept");
        for (int i = 0; i < 320; i++) m.put("tv:" + i, new long[] {700, 719, 1});
        equal(ForYou.Passed.MOST, ForYou.Passed.read(ForYou.Passed.text(m, 720)).size(), "nor more than there's use for");
        equal(1, ForYou.Passed.read("odd\n=1,2,3\ntv:1=1,2\ntv:2=a,b,c\ntv:3=1,2,3").size(), "odd lines are left out");
        String fy = src("ForYou.java");
        truth(fy.contains("if (Passed.rests(e.getValue(), dayIndex)) resting.add(e.getKey());") && fy.contains("excludeKeys.addAll(resting);") && fy.contains("if (all.remove(k) != null) p.edit().putString(U.P_FY_SHOWN,"), "what rests isn't suggested, and opening ends the count");
        truth(fy.contains("(resting.isEmpty() ? \"\" : \"|\" + resting)") && src("HomeActivity.java").contains("if (ForYou.saw(this, on)) loadForYou();"), "one that starts to rest is gone the same day");
        truth(fy.contains("if (!unsure.isEmpty()) out.sig += \"?\";"), "with a lookup that failed it's made again");
        truth(fy.contains("seen.isEmpty() ? MAX_ITEMS : 3 * MAX_ITEMS"), "enough to choose from when seen ones go");
        truth(Backup.Policy.isTransientKey(U.P_FY_SHOWN) && java.util.Arrays.asList(Profiles.PERSONAL_STRINGS).contains(U.P_FY_SHOWN), "each person's own, and never in a backup");
        String h = src("HomeActivity.java"), saw = cut(h, "    private void sawIdeas() {", "\n    }\n");
        truth(saw.contains("startsWith(\"fy:\")") && saw.contains("getLocalVisibleRect(r)"), "only suggestions that are all on screen");
        truth(saw.contains("LinearLayout ideas = rowOf(SIDE_FY);") && saw.contains("if (ideas == null || !inWatchlistRow()) return;") && h.contains("if (has) U.MAIN.postDelayed(sawTask, 400);"), "while you're in the row, and where you rest");
        truth(cut(h, "    private void openDetails(Nuvio.Item item) {", "\n    }\n").contains("ForYou.opened(this, item);"), "opened: it wasn't passed by");
        String load = cut(h, "    private void loadNuvio() {", "private void applyNuvioResult(");
        truth(ordered(load, "NuvioConnect.seen(", "if (quiet && same && shown == null && by.equals(goesBy(getApplicationContext()))) {", "seenIs(forProfile, seen);", "return;", "seenIs(forProfile, seen);", "applyNuvioResult(r, up, sig);") && cut(h, "    private void seenIs(", "\n    }\n").contains("if (more) loadForYou();"), "a film you finish elsewhere goes from For you, also when Continue watching stays as it is");
    }

    // ------------------------------------------------------------------ the song's rows under the clock

    private static void songRows() throws Exception {
        equal("[0, 1, 2]", "[" + TopPill.PAUSE + ", " + TopPill.NEXT + ", " + TopPill.OPEN + "]", "on top");
        equal(600_000L, NowPlaying.left(5_000, 5_000), "ten minutes");
        equal(1L, NowPlaying.left(5_000, 5_000 + 599_999), "to the end");
        equal(0L, NowPlaying.left(5_000, 5_000 + 600_000) + NowPlaying.left(0, 5_000) + NowPlaying.left(6_000, 5_000), "over, or nobody knows since when");
        java.util.Map<String, String> music = new java.util.HashMap<>();
        music.put("app", "Song");
        truth(NowPlaying.heard(music, null, "app", "Song") && !NowPlaying.heard(music, null, "app", "Film") && NowPlaying.heard(music, "app", "app", "Film") && !NowPlaying.heard(music, "app", "other", "Song"), "the song it played on Home, or what it plays while Home stays");
        String h = src("HomeActivity.java"), rows = cut(h, "    private String[] pillRows() {", "\n    }\n"), pick = cut(h, "    private String[] pillPick(int pick) {", "\n    }\n");
        truth(ordered(rows, "if (app != null) {", "if (nowPlaying.canPause()) rows[TopPill.PAUSE] = nowPlaying.paused() ? Tr.s(R.string.hm_song_play) : Tr.s(R.string.hm_song_pause);", "if (nowPlaying.canNext()) rows[TopPill.NEXT]",
                "if (Apps.opens(this, app)) {", "rows[TopPill.OPEN]", "}", "rows[TopPill.DATE]"), "each only when it does something; without a song the menu is as it was");
        truth(ordered(pick, "case TopPill.PAUSE:", "nowPlaying.pauseOrPlay();", "return pillSays;", "case TopPill.NEXT:", "nowPlaying.next();", "return pillSays;"), "OK twice in a row is twice the same row");
        truth(rows.contains("songApp = app; // the one it names\n            }\n") && count(h, "songApp = ") == 1, "OK opens the app the row names");
        truth(src("NuvioConnect.java").contains("fresh.containsKey(b) ? fresh.get(b) : b.at, fresh.containsKey(a) ? fresh.get(a) : a.at"), "a new season counts from its own day, also for which ones still fit");
        String told = cut(h, "    private void pillTold() {", "\n    }\n");
        truth(ordered(h, "effectiveLogo = trendLogo(key);", "&& titleOf(key) != null) effectiveLogo = titleOf(key).logo;", "if (!TextUtils.isEmpty(effectiveLogo)) loadHeroLogo(effectiveLogo);"), "a logo that came while the title before it faded out isn't lost");
        truth(ordered(told, "if (now[i] == null && pillSays[i] != null) {", "now[i] = pillSays[i];", "goes = true;", "glassMenu.now(pillSays = now);", "if (goes) U.MAIN.postDelayed(pillFollow, SONG_GONE_MS);") && told.contains("\n        glassMenu.now(pillSays = now);") && h.contains("if (pillSays != null) pillTold();"),
                "what's still there says so at once; only a row that goes waits");
        truth(cut(h, "    private void openPillMenu() {", "\n    }\n").contains("pillSays, TopPill.PAUSE, this::pillPick"), "the highlight begins at the first row there is");
        truth(cut(h, "    private void openPillMenu() {", "\n    }\n").contains("if (pick == TopPill.OPEN) Apps.launchPackage(this, songApp);"), "Open leaves the menu");
        truth(ordered(cut(h, "    private void songWatch() {", "\n    }\n"), "U.MAIN.removeCallbacks(pillFollow);", "if (pillSays != null) pillTold();", "}).keep();"), "the menu follows the song");
        equal(1, count(h, ").keep()"), "Home's only");
        equal(0, count(src("AmbientCover.java"), ".keep()"), "Ambient shows what you hear");
        truth(ordered(cut(h, "    private void showSong() {", "\n    }\n"), "nowPlaying.paused()", "SONG_PAUSED", "has &= !paused;", "ambientSong.setText("), "paused: half as bright in the pill, and not over Ambient");
        String g = src("GlassMenu.java"), all = cut(g, "    private void sayAll(String[] now) {", "\n    }\n");
        truth(all.contains("if (went) fitRows();") && ordered(cut(g, "    private void fitRows() {", "\n    }\n"), "p.topMargin = first ? 0 : V.dp(7);", "rowsBox.getLayoutParams().height = listHeight(", "rowsBox.requestLayout();"), "and the card gets as high as what's left");
        truth(ordered(all, "now[n] == null && rowsNow[n].isFocused()", "requestFocus();", "setVisibility(now[n] == null ? View.GONE : View.VISIBLE)"), "a row that goes gives the highlight to the next one first");
    }

    // ------------------------------------------------------------------ small tools

    static BufferedReader reader(String s) { return new BufferedReader(new StringReader(s)); }

    static String src(String name) throws Exception { return file("launcher/src/com/vesper/home/" + name); }

    static String file(String path) throws Exception { return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.UTF_8); }

    /** From {@code from} up to {@code to}, which isn't in it. */
    static String cut(String text, String from, String to) {
        int i = text.indexOf(from), j = i < 0 ? -1 : text.indexOf(to, i);
        if (j < 0) throw new AssertionError("not there: " + from);
        return text.substring(i, j);
    }

    static int count(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) n++;
        return n;
    }

    static boolean ordered(String text, String... parts) {
        int at = 0;
        for (String p : parts) {
            int i = text.indexOf(p, at);
            if (i < 0) return false;
            at = i + p.length();
        }
        return true;
    }

    // ------------------------------------------------------------------ small collections, and names that were cut off

    private static void seeAllOnlyForMore() throws Exception {
        truth(!SeeAll.offered(true, 3, 30, SeeAll.NOTHING), "three films, nothing after them");
        truth(SeeAll.offered(true, 3, 30, SeeAll.MORE) && SeeAll.offered(true, 3, 30, SeeAll.UNKNOWN), "more, or not known: See all");
        truth(SeeAll.offered(true, 40, 30, SeeAll.NOTHING), "one page, but more than the row has");
        truth(!SeeAll.offered(false, 3, 30, SeeAll.UNKNOWN) && !SeeAll.offered(false, 3, 30, SeeAll.MORE), "no pages, all on the row");
        truth(SeeAll.asks(true, 1, 30) && SeeAll.asks(true, 19, 30) && SeeAll.asks(true, 21, 30) && SeeAll.asks(true, 30, 30), "asked when it's all on the row");
        truth(!SeeAll.asks(true, 0, 30) && !SeeAll.asks(true, -1, 30) && !SeeAll.asks(true, 20, 30) && !SeeAll.asks(true, 31, 30) && !SeeAll.asks(false, 3, 30), "not for nothing");
        List<String> first = java.util.Arrays.asList("a", null, "b");
        equal(SeeAll.NOTHING, SeeAll.after(first, java.util.Collections.emptyList()), "an empty page");
        equal(SeeAll.NOTHING, SeeAll.after(first, java.util.Arrays.asList("b", null, "a")), "nothing new, or none it can show");
        equal(SeeAll.NOTHING, SeeAll.after(java.util.Arrays.asList("a", "b"), java.util.Arrays.asList(null, "a")), "one it can't show, after a page it could");
        equal(SeeAll.MORE, SeeAll.after(first, java.util.Arrays.asList("b", "c")), "a new one");
        equal("Films", ServiceActivity.withoutFolder("Lord of the Rings \u00b7 Films", "Lord of the Rings"), "the folder's name once");
        equal("Lord of the Rings", ServiceActivity.withoutFolder("Lord of the Rings", "Lord of the Rings"), "all it's called");
        equal("Lord of the Rings \u00b7 ", ServiceActivity.withoutFolder("Lord of the Rings \u00b7 ", "Lord of the Rings"), "never nothing");
        equal("Popular \u00b7 Films", ServiceActivity.withoutFolder("Popular \u00b7 Films", "Pop"), "another name stays");
        equal("Popular \u00b7 Films", ServiceActivity.withoutFolder("Popular \u00b7 Films", null), "a folder without one");
        String page = src("ServiceActivity.java");
        truth(cut(page, "    private View section(", "return start;").contains("V.text(this, folder == null ? r.title : withoutFolder(r.title, folder.title), 12, 700, V.TEXT)"), "above the posters");
        String home = src("HomeActivity.java");
        for (String m : new String[] {"    private void showBackdrop(final Object key", "    private void filmAgain("})
            truth(ordered(cut(home, m, "\n    }\n"), "instead = instead(art);", "retry = askAgain(art, instead, now);"), "a folder's own ones, not another title's");
        truth(cut(src("Stremio.java"), "    static JSONArray catalogPage(", "\n    }\n").contains("return a == null ? new JSONArray() : a;"), "everywhere else no list is an empty one, as before");
        truth(cut(src("Stremio.java"), "    static JSONArray catalogPage(", "\n    }\n").contains("pageOrNone(base, c, genre, skip, 0);") && ordered(src("Stremio.java"), "con.setConnectTimeout(wait > 0 ? wait : 8000);", "con.setReadTimeout(wait > 0 ? wait : 15000);"), "and waited for as long as before");
        truth(src("DetailsSheet.java").contains("personCreditsRow.setGravity(Gravity.TOP);"), "an actor's posters in line, also next to a title of two lines");
    }

    private static void twoLines() throws Exception {
        java.util.List<Integer> tried = new java.util.ArrayList<>();
        equal(94, V.smaller(p -> { tried.add(p); return p <= 95; }), "Chocoladefabriek: the first size it fits at");
        equal("[100, 97, 94]", tried.toString(), "and no smaller");
        equal(100, V.smaller(p -> true), "after a hyphen it goes on below: as it was");
        equal(85, V.smaller(p -> p <= 85), "85 at the least");
        equal(100, V.smaller(p -> p < 85), "one that breaks all the same isn't made smaller for it");
        equal("[Sjakie, en, de, Chocoladefabriek]", V.unbroken("Sjakie en de Chocoladefabriek").toString(), "a word stays whole");
        equal("[Tomas, Okonjo-, Bright]", V.unbroken("Tomas Okonjo-Bright").toString(), "after a hyphen it may go on below");
        truth(V.unbroken("\u5343\u3068\u5343\u5c0b\u306e\u795e\u96a0\u3057").size() > 4, "Japanese breaks anywhere: it never gets smaller");
        equal("[]", V.unbroken("").toString(), "a tile without a name");
        truth(ordered(cut(src("V.java"), "    static void fitWords(", "\n    }\n"), "t.setTextScaleX(s);", "if (s <= NARROWEST) wholeWords(t, width);"), "narrower first; that's enough for most, and then nothing more is measured");
        truth(ordered(cut(src("V.java"), "    private static void wholeWords(", "\n    }\n"), "unbroken(t.getText().toString())", "size * smaller(percent -> {", "size * percent / 100);", "return t.getPaint().measureText(word) < width;", "}) / 100);"), "measured at that size, not worked out");
        String details = src("DetailsSheet.java"), search = src("SearchSheet.java");
        String cast = cut(details, "for (int i = 0; i < d.cast.size(); i++) {", "castRow.addView(c,"), people = cut(search, "for (int i = 0; i < res.people.size(); i++) {", "peopleRow.addView(c,");
        for (String s : new String[] {cast, people}) truth(s.contains("rl.setMaxLines(2);") && s.contains("V.fitWords(rl, V.dp(") && !s.contains("rl.setSingleLine("), "a role has two lines too");
        String known = cut(details, "TextView t = V.text(act, cr.title,", "col.addView(t,"), found = cut(search, "col.addView(wrap, new LinearLayout.LayoutParams(pw + pad * 2, ph + pad * 2));", "col.addView(t,");
        for (String s : new String[] {known, found}) truth(s.contains("t.setMaxLines(2);") && s.contains("V.fitWords(t, pw + pad * 2);") && !s.contains("t.setSingleLine("), "and a title, on an actor's page and in Search");
        String who = src("ProfileOverlay.java");
        truth(ordered(who, "nameLines = 1;", "measureText(p.name) > V.dp(V.still(CARD_W))) nameLines = 2;", "buildProfileCard(p, isActive,"), "one long name gives them all two lines");
        truth(cut(who, "private View buildProfileCard(", "statusSlot(").replaceAll("\\s+", " ").matches(".* nameHeight\\(name\\); .*V\\.fitWords\\(name, .*") && cut(who, "private View buildAddCard(", "statusSlot(").contains("nameHeight(label);"), "Add profile too, or the faces don't line up; and before a long word gets smaller letters");
        truth(ordered(cut(who, "private void nameHeight(TextView t) {", "\n    }\n"), "t.setMaxLines(nameLines);", "t.setMinHeight(t.getLineHeight() * nameLines);"), "as high for a short name");
    }

    /** A title's logo on Home, also when its app only gave an IMDb number: the number found with that, never one found by name. */
    private static void logoByImdbNumber() throws Exception {
        String home = src("HomeActivity.java"), show = cut(home, "    private void showItem(Nuvio.Item it, String label) {", "\n    }\n");
        truth(ordered(show, "String logo = LogoFit.none(it.logo) ? null : it.logo;", "if (TextUtils.isEmpty(logo) && FilmPictures.known(it)) {", "Streaming.tmdbLogo(getApplicationContext(), it);", "it.logo = l;", "if (k.equals(heroKey)) loadHeroLogo(l);"), "looked up for every title with a certain number");
        truth(cut(home, "    private void askAboutText(final Nuvio.Item it) {", "\n    }\n").contains("|| TextUtils.isEmpty(it.logo) && FilmPictures.known(it)) return;"), "and not asked twice");
        // 1.10.2, GitHub #35: the lookup itself stopped at a title with only an IMDb number
        String logo = cut(src("Streaming.java"), "    static String tmdbLogo(", "\n    }\n"), known = cut(src("FilmPictures.java"), "    static boolean known(Nuvio.Item it) {", "}");
        truth(ordered(logo, "if (TextUtils.isEmpty(k)) return null;", "String title = certainPath(c, k, it);", "boolean sure = !TextUtils.isEmpty(title);", "if (!sure) title = it.tmdbPath();", "if (TextUtils.isEmpty(title)) return null;", "images(c, k, title);", "learnPictures(c, it, images, sure);"), "TMDB's number for it is looked up, never by name");
        truth(known.contains("return it.tmdbPath() != null || number(it) != null;"), "one of the two numbers");
        truth(cut(home, "    private void prefetchTrendLogo(int idx) {", "\n    }\n").contains("if (!FilmPictures.known(it) || trendLogos.containsKey(key)) return;"), "the next film of the Spotlight too");
        String page = src("ServiceActivity.java");
        truth(ordered(page, "if (LogoFit.none(nx.logo) && FilmPictures.known(nx)) LogoFit.ask(this, nx,", "private void logoIn(final int i, final Nuvio.Item it) {", "if (LogoFit.none(it.logo)) {", "otherLogo(i, it);", "private void otherLogo(final int i, final Nuvio.Item it) {", "if (FilmPictures.known(it)) LogoFit.ask(this, it, l -> {"), "and on a service's or a collection's page");
        secondLogo(home, page, logo);
    }

    /** A logo that isn't there, or black on the dark, isn't the end of it: TMDB is asked for another one, three at most (1.10.2). Nor one whose site doesn't answer. */
    private static void secondLogo(String home, String page, String tmdb) throws Exception {
        String fit = src("LogoFit.java"), img = src("Img.java");
        truth(ordered(cut(fit, "    static void name(Context c,", "\n    }\n"), "if (unfit(link)) { cb.done(null); return; }", "if (bm == null || GuideActivity.darkLogo(bm) && !coloured(bm)) {", "if (bm != null || Img.gone(url)) synchronized (unfit) { unfit.add(url); }", "cb.done(null);"), "black, or its site says it isn't there; without an answer it's asked for again");
        truth(ordered(img, "if (Sizes.notThere(code) && instead != null) {", "if (Sizes.notThere(code)) synchronized (GONE)", "if (code != 200) throw"), "and only when no other size of it is there either");
        truth(ordered(tmdb, "if (LogoFit.unfit(link)) {", "if (++bad >= LogoFit.TRIES) return null;", "continue;", "if (score > most) { most = score; best = link; }", "return best;"), "never one that was tried, and not for ever");
        truth(ordered(cut(home, "    private void otherLogo(String bad) {", "\n    }\n"), "if (heroLogo.getDrawable() != null || picturesAway() || !LogoFit.other(bad) || it == null || !FilmPictures.known(it)) return;", "LogoFit.ask(this, it, l -> {", "if (l == null || key.equals(heroKey) && heroLogo.getDrawable() != null) return;", "storeTrendLogo(it, (String) key, l);", "else if (key.equals(heroKey)) loadHeroLogo(l);"), "Home");
        truth(cut(home, "    private void loadHeroLogo(", "\n    }\n").contains("if (logoAwaited != null) logoAwaited.run();\n            if (bm == null) otherLogo(url);"), "its name in letters doesn't wait for it");
        truth(cut(home, "    private void loadHeroLogo(", "\n    }\n").contains("if (LogoFit.other(url)) U.MAIN.postDelayed(() -> { if (token == heroToken && url.equals(heroLogoUrl)) otherLogo(url); }, LOGO_LATE_MS);") && home.contains("LOGO_LATE_MS = 2500;"), "a site that says nothing isn't waited for until it gives up");
        truth(cut(fit, "    static boolean other(String link) {", "\n").contains("return unfit(link) || link != null && Sizes.size(link) == null;"), "TMDB's own without an answer isn't asked for again and again");
        truth(ordered(cut(home, "    private void restoreTrendLogos() {", "\n    }\n"), "if (LogoFit.unfit(trendLogos.get(key))) trendLogos.remove(key);", "if (LogoFit.none(item.logo)) item.logo = trendLogos.get(key);", "else trendLogos.put(key, item.logo);"), "the list read again doesn't bring the bad one back");
        truth(ordered(cut(page, "    private void logoIn(", "\n    }\n"), "loadLogo(it.logo, bm -> {", "if (shown != i) return;", "if (bm == null) {", "if (LogoFit.other(it.logo)) otherLogo(i, it);", "return;"), "a service's page");
        truth(ordered(cut(page, "    private void otherLogo(", "\n    }\n"), "if (l == null) return;", "it.logo = l;", "if (shown == i) logoIn(i, it);"), "where the title is still up");
        truth(ordered(cut(src("DetailsSheet.java"), "    private void loadLogo(", "\n    }\n"), "if (token != loadToken) return;", "if (bm == null && words.to == 0f && LogoFit.other(url) && it != null && FilmPictures.known(it)) {", "if (l != null) loadLogo(l, token);", "else nameIn(token);", "return;"), "a film's page, which doesn't wait for it longer than for any logo");
        String amb = src("AmbientTitle.java");
        truth(amb.contains("if (bm == null && g == gen && LogoFit.other(url)) askTmdb(it, g, done);") && !cut(amb, "    private void askTmdb(", "\n    }\n").contains("load(it.logo") && amb.contains("if (!LogoFit.none(it.logo)) {"), "Ambient");
        truth(ordered(src("ForYou.java"), "asked < 6 &&", "String path = Streaming.certainPath(c, k, it);", "asked = path == null ? 6 : asked + 1;") && src("FilmPictures.java").contains("if (again || looking || number(it) == null || "), "For you and another picture also know a title by its IMDb number");
        // the same words in your language, and the TV's own parts
        truth(src("Addons.java").contains("sb.append(Streaming.genreWord(v));") && src("Nuvio.java").contains("nice.add(Streaming.genreWord(") && src("Streaming.java").contains("new CastMember(pid, nm, DetailsSheet.job(dept,"), "genres and jobs");
        truth(src("HomeActivity.java").split("if \\(Apps\\.unusedPart\\(prefs, a\\)\\) continue;", -1).length == 3 && src("Apps.java").contains("for (App a : all) if (!unusedPart(p, a)) yours.add(a);"), "the recent apps, the last one, and a dock nobody changed");
    }

    /** Auto goes by the Nuvio app used last (stripped_tv_probe runs that): the names on screen follow when you're back. */
    private static void nameOfThePlayer() throws Exception {
        String home = src("HomeActivity.java"), service = src("ServiceActivity.java"), details = src("DetailsSheet.java");
        truth(cut(home, "    private void showPlayerName() {", "\n    }\n").contains("if (detailsSheet != null) detailsSheet.nameOpen();"), "Open, on a film's page over Home");
        truth(ordered(cut(service, "@Override protected void onResume() {", "\n    }\n"), "if (onPlayer != null) onPlayer.setText(Tr.s(R.string.sv_on, U.playerLabel(this, U.playerPkg(this))));", "if (details != null) details.nameOpen();"), "a service's page, and a film's page over that");
        truth(service.contains("if (rowId == null && folder == null && svc != null) onPlayer = badgeSub;"), "only where it says the app");
        truth(cut(details, "    void nameOpen() {", "\n    }\n").contains("if (open && current != null && current.item != null) nameOpen(current.item);"), "a film's page that's up, not an actor's");
        truth(ordered(cut(details, "    private void nameOpen(Nuvio.Item it) {", "\n    }\n"), "if (it.account != null) it.pkg = NuvioConnect.app(act);", "playBtnText.setText("), "an account's title opens where it says, also on a page you go back to");
        truth(cut(service, "@Override protected void onResume() {", "\n    }\n").contains("U.askAlways();") && ordered(cut(src("SettingsActivity.java"), "@Override protected void onResume() {", "\n    }\n"), "U.askAlways();", "refreshAll();"), "a default set in Android meanwhile counts there too");
        truth(ordered(cut(service, "        Streaming.load(this, svc.key, rs -> {", "buildGrid();"), "if (!TextUtils.isEmpty(fb) || noKey != null) onPlayer = null;", "R.string.sv_catalog", "R.string.sv_key_needed"), "not over what it says about the country or the key");
        String shown = cut(home, "    private void showPlayerName() {", "\n    }\n");
        truth(ordered(shown, "startsWith(\"svc:\") && !\"svc:live\".equals(lastHero.key)", "lastHero = new HeroState(lastHero.key, Tr.s(R.string.sv_streaming_on, U.playerLabel(this, U.playerPkg(this))), lastHero.title,", "if (lastHero.key.equals(displayedHeroKey)) heroLabel.setText(lastHero.label);"), "above a service you were on, also when Home is drawn again");
        truth(src("SettingsActivity.java").contains("String autoPkg = installed.isEmpty() ? U.NUVIO_ARC : U.autoPlayer(this);"), "Settings' own list names the same one");
        truth(cut(details, "    private void bindTitle(final Nuvio.Item it) {", "final Context app = ").contains("nameOpen(it);"), "the same words as when it came up");
    }

    private static void roomForIt() throws Exception {
        String guide = src("GuideActivity.java"), settings = src("SettingsActivity.java");
        String says = cut(guide, "    private void sayCount() {", "\n    }\n");
        truth(says.contains("room <= 0 || chipCount.getPaint().measureText(count + readAt) <= room ? count + readAt : count);"), "the time only where it fits whole");
        String update = cut(guide, "    private void updateCount() {", "\n    }\n");
        truth(ordered(update, "readAt = \"\";", "if (at > 0) readAt = ", "count = s;", "sayCount();"), "from the start each time");
        truth(guide.contains("if (r - l != or - ol) v.post(this::sayCount);"), "and again when the buttons leave it another width");
        String row = cut(settings, "    private static final class Row extends LinearLayout {", "super.onMeasure(w, h);");
        truth(ordered(row, "int room = MeasureSpec.getSize(w) - getPaddingLeft() - getPaddingRight();", "room -= p.leftMargin + p.rightMargin;", "if (v == value) continue;", "room -= v.getMeasuredWidth();", "room = Math.max(U.s(VALUE), room);", "if (room != value.getMaxWidth()) value.setMaxWidth(room);"), "a value gets what the name leaves, and never less than before");
        equal(2, settings.split(java.util.regex.Pattern.quote("((Row) row).value(val);"), -1).length - 1, "both kinds of rows");
        truth(settings.contains("final LinearLayout row = new Row(this);"), "every row is one");
    }

    static void truth(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }

    static void equal(Object want, Object got, String what) {
        checks++;
        if (!java.util.Objects.equals(want, got)) throw new AssertionError(what + ": expected " + want + ", got " + got);
    }
}
