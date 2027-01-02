package com.vesper.home;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The ten improvements after 1.10: one group per part. Plain rules are tried here as they are; what only a TV can do is
 * read in the code, and was tried on a pretend TV.
 */
public final class TenChecks {
    private static int checks;

    public static void main(String[] args) throws Exception {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"));
        Tr.use(RefreshRegression.HostText.read("launcher/res/values/strings.xml"));
        lastEvents();
        everyFilmSaved();
        nameOnOpen();
        jellyfin();
        undoAfterHiding();
        arrowsInAmbient();
        whereTitlesComeFrom();
        switchedOffCard();
        appsOnADrive();
        roomForTheWords();
        System.out.println("PASS the ten after 1.10: " + checks + " checks");
    }

    // ------------------------------------------------------------------ part 4: a bug report with what happened last

    private static void lastEvents() throws Exception {
        final long noon = 1798545600000L; // 29 December 2026, 12:00 UTC
        equal("\n\nThe last 3 events, newest first:\n29 Dec 12:00:02  Vesper's Home in front\n29 Dec 12:00:01  Vesper asked to come in front\n29 Dec 12:00:00  Home pressed",
                Events.tried("", noon, Events.What.HOME, Events.What.ASKED, Events.What.IN_FRONT), "newest first, each with its time, also written down and read again");
        equal("", Events.tried("", noon), "nothing happened: nothing to say");
        Events.What[] many = new Events.What[70];
        for (int i = 0; i < many.length; i++) many[i] = i == 29 ? Events.What.HOME_HELD : i == 30 ? Events.What.HOME_TWICE : Events.What.HOME;
        String forty = Events.tried("", noon, many);
        equal(Events.KEPT, forty.split("\n").length - 3, "forty, no more");
        truth(forty.contains("last 40 events") && forty.endsWith("Home pressed twice") && !forty.contains("held"), "the oldest go first");
        equal(4, Events.tried("", noon, Events.What.OTHER_APP, Events.What.OTHER_APP, Events.What.OTHER_APP).split("\n").length, "still in front is no news");
        equal(5, Events.tried("", noon, Events.What.HOME, Events.What.HOME).split("\n").length, "a second press is");
        String odd = Events.tried(noon + ":IN_FRONT x " + noon + ":http://a.b/c " + noon + ": :HOME 12", noon + 1000, Events.What.HOME);
        equal("\n\nThe last 2 events, newest first:\n29 Dec 12:00:01  Home pressed\n29 Dec 12:00:00  Vesper's Home in front", odd, "what isn't one of the sentences never gets in");
        for (Events.What w : Events.What.values()) truth(w.says.matches("[A-Za-z' ]+"), "plain words: " + w.says);
        // whatever feeds it hands over one of the sentences, nothing of its own
        for (File f : new File("launcher/src/com/vesper/home").listFiles()) {
            String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            for (int i = s.indexOf("Events.note("); i >= 0; i = s.indexOf("Events.note(", i + 1)) {
                String call = s.substring(i, s.indexOf(';', i));
                truth(call.matches("(?s)Events\\.note\\((c|this|HomeButtonService\\.this), [^\"]*Events\\.What\\.[A-Z_]+\\)"), f.getName() + ": " + call);
            }
        }
        String details = cut(src("PhoneSetup.java"), "    private String tvDetails() {", "\n    }\n");
        truth(details.endsWith("\"Last stop of Home\", CrashGuard.lastNote(app), \"Android says\", CrashGuard.byAndroid(app), \"Went wrong behind it\", Lanes.told()) + Events.told(app);"), "under the TV's details, on the page to copy");
        truth(!src("Backup.java").contains("Events") && !src("Backup.java").contains("\"events\""), "never in a backup");
        String helper = src("HomeButtonService.java");
        for (String w : new String[] {"HOME", "HOME_TWICE", "HOME_HELD", "ASLEEP", "AWAKE", "HDMI_ON", "SAVER", "TV_HOME", "OTHER_APP", "ASKED", "REFUSED", "HELPER_ON", "HELPER_OFF", "IN_FRONT", "LEFT"})
            truth(helper.contains("Events.What." + w), "the Home helper tells: " + w);
        truth(ordered(helper, "Events.note(this, Events.What.ASKED);\n            startActivity(i);", "Events.note(this, Events.What.REFUSED);"), "asked, and whether the TV let it");
    }

    // ------------------------------------------------------------------ part 5: where Continue watching comes from

    private static Nuvio.Item row(String pkg, String title, long at) {
        Nuvio.Item it = new Nuvio.Item();
        it.pkg = pkg;
        it.title = title;
        it.type = "movie";
        it.watchNext = true;
        it.durationMs = 6_000_000;
        it.positionMs = 2_000_000;
        it.engaged = at;
        return it;
    }

    private static String told(List<Nuvio.Source> l) {
        StringBuilder b = new StringBuilder();
        for (Nuvio.Source s : l) b.append(s.pkg == null ? "[" + s.name + "]" : s.pkg).append(' ').append(s.titles).append('@').append(s.last).append("; ");
        return b.toString();
    }

    private static void whereTitlesComeFrom() throws Exception {
        final long now = System.currentTimeMillis();
        java.util.Map<String, Long> quiet = new java.util.TreeMap<>();
        List<Nuvio.Item> rows = new ArrayList<>();
        equal("", told(Nuvio.sources(rows, null, quiet)), "nothing anywhere: no list");
        rows.add(row("a.stremio", "One", 0));
        rows.add(row("a.nuvio", "Two", now - 5000));
        rows.add(row("a.nuvio", "Three", now - 90_000));
        rows.add(row("a.other", "Four", now - 1000));
        equal("a.other 1@" + (now - 1000) + "; a.nuvio 2@" + (now - 5000) + "; a.stremio 1@0; ", told(Nuvio.sources(rows, null, quiet)), "each app with its number, the one you watched last first; without a time last");
        quiet.put("a.jelly", now - 4 * 86_400_000L);
        quiet.put("a.nuvio", now - 7000);
        equal("a.other 1@" + (now - 1000) + "; a.nuvio 2@" + (now - 5000) + "; a.stremio 1@0; a.jelly 0@" + (now - 4 * 86_400_000L) + "; ", told(Nuvio.sources(rows, null, quiet)), "one that had something before and has nothing now: at the end, with since when");
        Nuvio.Item done = row("a.done", "Five", now);
        done.positionMs = 5_000; // only just started
        rows.add(done);
        equal(4, Nuvio.sources(rows, null, quiet).size(), "an app with only what Home leaves out was never one of them");
        Nuvio.Item acc = row("a.nuvio", "Six", now - 100);
        acc.account = new NuvioConnect.Spot("tt6", "movie", "", 0, 0);
        List<Nuvio.Item> mine = new ArrayList<>();
        mine.add(acc);
        mine.add(row("a.other", "Four", now - 1000));
        equal("[Simkl] 1@" + (now - 100) + "; a.other 1@" + (now - 1000) + "; ", told(Nuvio.sources(mine, "Simkl", new java.util.TreeMap<String, Long>())), "your account by its own name, not as the app it opens in");
        equal("a.other 1@" + (now - 1000) + "; [Nuvio Connect] 0@0; ", told(Nuvio.sources(mine.subList(1, 2), "Nuvio Connect", new java.util.TreeMap<String, Long>())), "also with nothing in it");

        // which ones may be called quiet at all: only what Home would show
        java.util.Set<String> none = new java.util.HashSet<>(), jelly = new java.util.HashSet<>(Arrays.asList("a.jelly"));
        truth(Nuvio.counts("a.jelly", "a.jelly", none, true, false) && Nuvio.counts("a.jelly", "", none, true, false) && Nuvio.counts("a.jelly", U.STREMIO, none, true, true), "another app, your player or not");
        truth(!Nuvio.counts("a.jelly", "", none, false, false) && !Nuvio.counts("a.jelly", U.STREMIO, none, false, false) && !Nuvio.counts(U.STREMIO, "a.jelly", none, false, false), "Fill in from other apps off: Home leaves it out itself");
        truth(Nuvio.counts("a.jelly", "a.jelly", none, false, false) && Nuvio.counts(U.STREMIO, U.STREMIO, none, false, false), "but not as your player");
        truth(!Nuvio.counts("a.jelly", "a.jelly", none, true, true) && !Nuvio.counts(U.STREMIO, U.STREMIO, none, true, true), "Simkl or MDBList took your player's place: it isn't quiet");
        truth(!Nuvio.counts("a.jelly", "a.jelly", jelly, true, false), "switched off in Apps that fill in");

        String nuvio = src("Nuvio.java"), settings = src("SettingsActivity.java");
        truth(nuvio.contains("if (it.pkg != null && !((it.episode == null || it.episode.isEmpty()) && HomeActivity.barelyStarted(it))) last.merge("), "a film Home leaves out isn't when you last watched there; an episode just started is on Home, so it is");
        truth(cut(settings, "    private String sourceChoice() {", "\n    }\n").contains("NuvioConnect.turn()") && count(settings, "what -> accountRead()") >= 1 && cut(settings, "    private void asked() {", "\n    }\n").contains("NuvioConnect.ONE.execute(() -> U.MAIN.post(this::accountRead));") && !settings.contains("what -> HomeActivity.accountChanged()")
                && ordered(cut(settings, "    private void accountRead() {", "\n    }\n"), "HomeActivity.accountChanged();", "if (!isFinishing() && !isDestroyed()) updateConnectionStatus();"), "another account, and what's in it: the rows follow without leaving Settings");
        truth(ordered(cut(nuvio, "    static List<Source> sources(Context c, Result r) {", "\n    }\n"), "mine.continueWatching.addAll(r.continueWatching);", "NuvioConnect.into(c, mine);", "NuvioConnect.source(c)", "U.isNuvioPkg(pkg) ? pkg.equals(r.from) && (aside ? fill && mayFill(pkg, off) : account == null) : counts(pkg, player, off, fill, tracked);", "U.isInstalled("),
                "what Settings already read stays as it was; an app that's switched off, not in use or gone isn't called quiet");
        truth(ordered(cut(settings, "    private void buildSources() {", "\n    }\n"), "SettingsIndex.HIDDEN_ITEMS", "buildSourceRows();"), "last on the page: nothing moves when they come");
        truth(ordered(cut(settings, "    private void showSources(List<Nuvio.Source> now) {", "\n    }\n"), "if (!\"player\".equals(topic)) return;", "if (here) focusRow(SettingsIndex.HIDDEN_ITEMS.title());", "list.removeView(v);", "buildSourceRows();", "v.requestFocus();"), "read again: the highlight stays on its row");
        String last = cut(src("Opened.java"), "    private static SharedPreferences lastFile(Context c)", "    /** A title goes to a player.");
        truth(last.contains("p.contains(e.getKey()) && p.getLong(e.getKey(), 0) >= e.getValue()) continue;"), "only a later time than the one that's kept");
        truth(settings.contains("paneHint.setText(row.hasOnClickListeners() ? dot(Tr.s(R.string.hint_ok_select), wayOut()) : wayOut());"), "a row that only tells doesn't promise that OK does something");
        truth(ordered(settings, "boolean permOk = hasTvListingsPerm() && result.error == null;", "if (!permOk) from.removeIf(s -> s.pkg != null);", "showSources(from);"), "without the permission, or when it couldn't be read: only your account's own, not a wrong one (Codex)");
        truth(ordered(cut(settings, "    private void updateConnectionStatus() {", "\n    }\n"), "connectionAgain = connectionLoading;", "if (connectionLoading) return;", "connectionLoading = true;", "sourcesOf = sourceChoice();", "connectionLoading = false;", "if (connectionAgain) { updateConnectionStatus(); return; }", "if (result.again) U.MAIN.postDelayed(this::updateConnectionStatus, StremioRow.WAIT);") && cut(settings, "    private void buildSources() {", "\n    }\n").contains("if (sourcesOf != null && !sourcesOf.equals(sourceChoice())) updateConnectionStatus();")
                && ordered(cut(settings, "    private String sourceChoice() {", "\n    }\n"), "U.nuvioPkg(this)", "U.P_HERO_FILL", "U.P_FILL_OFF", "U.playerPkg(this)"), "a switch on that page: read again, also when it was being read (Codex)");
        truth(last.contains("getSharedPreferences(\"cw_last\"") && !src("Backup.java").contains("cw_last"), "when, in a file of its own, never in a backup");
    }

    // ------------------------------------------------------------------ part 7: "Open in Nuvio" on a film's page

    /** Jellyfin as a player, next to the ten (Kristof, 29 December 2026). Its search and what opens: moved_on_probe.py. */
    private static void jellyfin() throws Exception {
        String u = src("U.java"), st = src("Streaming.java");
        truth(ordered(cut(u, "    static List<String> installedPlayerPkgs(Context c) {", "\n    }\n"), "installedNuvioPkgs(c)", "installedStremioPkgs(c)", "all.add(VESPERTV);", "addOwnLinkPkgs(c, scheme, all);", "if (jellyfinSearch(c, \"\") != null) all.add(JELLYFIN);", "return new ArrayList<>(all);"), "last: with any other player on the TV, Auto stays as it was");
        truth(cut(st, "    private static boolean isPlayer(", "\n    }\n").contains("|| U.JELLYFIN.equals(pkg) ||"), "a player: in Recently opened, and named when it doesn't open");
        truth("Jellyfin".equals(U.Forks.fallbackLabel("org.jellyfin.androidtv")) && U.Forks.scheme("org.jellyfin.androidtv") == null, "its name when it's gone from the TV; no links of its own");
        truth(!U.Forks.matches("org.jellyfin.androidtv") && !U.Forks.isStremio("org.jellyfin.androidtv") && !U.Forks.ownSwitch("org.jellyfin.androidtv"), "not taken for another, and it does share what you're watching");
        for (String f : new String[] {"docs/features.md", "launcher/res/values/strings.xml", "launcher/translations/values-de/strings.xml", "launcher/translations/values-es/strings.xml", "launcher/translations/values-fr/strings.xml", "launcher/translations/values-it/strings.xml", "launcher/translations/values-nl/strings.xml", "launcher/translations/values-pl/strings.xml", "launcher/translations/values-pt/strings.xml"}) {
            String said = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(f)), java.nio.charset.StandardCharsets.UTF_8);
            truth((f.endsWith(".xml") ? cut(said, "<string name=\"set_sources_player_help\">", "</string>") : said).contains("Jellyfin"), "named in " + f);
        }
    }

    private static void nameOnOpen() throws Exception {
        String sheet = src("DetailsSheet.java");
        String label = cut(sheet, "    private String openLabel() {", "\n    }\n");
        truth(ordered(label, "U.playerPkg(act)", "U.isInstalled(act.getPackageManager(), pkg) ? Tr.s(R.string.open_in, U.playerLabel(act, pkg)) : null;",
                "in != null && playBtnText.getPaint().measureText(in) <= V.dp(OPEN_W) ? in : Tr.s(R.string.ds_open);"), "the app by its name; a long name, or no app: Open");
        truth(sheet.contains("Nuvio.Resume.label(it.watchNextType, it.positionMs, U.nuvioLabel(act, it.pkg))\n                : openLabel());"), "a title you're watching keeps Continue");
        truth(ordered(cut(src("Streaming.java"), "    static boolean open(Context c, Nuvio.Item it) {", "\n    }\n"), "if (it.account != null", "return openIn(c, it, U.playerPkg(c), true);"), "and Open does go to that app");
    }

    // ------------------------------------------------------------------ part 8: "Back to undo" after hiding

    private static void undoAfterHiding() throws Exception {
        String home = src("HomeActivity.java");
        String hide = cut(home, "    private void hideContinueItem(final Nuvio.Item it) {", "\n    }\n");
        truth(ordered(hide, "final Long before = map.put(key, stamp);", "Say.show(this, Tr.s(R.string.hm_cw_hidden), Toast.LENGTH_LONG);", "if (Profiles.revision(this) != whose) return;",
                "if (before == null) now.remove(key);", "else now.put(key, before);", "cwWant = it.key();", "U.MAIN.removeCallbacks(undoOver);", "U.MAIN.postDelayed(undoOver, Say.time(Toast.LENGTH_LONG));"),
                "only the one you hid last, as it was before, for as long as the message is up, and never in someone else's row");
        equal(4000L, Say.time(android.widget.Toast.LENGTH_LONG), "about four seconds");
        for (int code : new int[] {android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_DOWN, android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_MENU})
            truth(HomeActivity.goesOn(code), "you went on: Back is Back again");
        for (int code : new int[] {android.view.KeyEvent.KEYCODE_BACK, android.view.KeyEvent.KEYCODE_VOLUME_UP, android.view.KeyEvent.KEYCODE_VOLUME_DOWN, android.view.KeyEvent.KEYCODE_VOLUME_MUTE})
            truth(!HomeActivity.goesOn(code), "Back itself and Volume aren't");
        truth(ordered(cut(home, "    @Override public boolean dispatchKeyEvent(KeyEvent e) {", "if (ambient) {"), "if (undoHide != null && e.getAction() == KeyEvent.ACTION_DOWN && goesOn(e.getKeyCode())) {", "undoOver.run();", "Say.hush(this);"),
                "and the message goes with it");
        truth(HomeActivity.tooLate(1, 2, false) && !HomeActivity.tooLate(2, 2, false) && !HomeActivity.tooLate(3, 2, false) && !HomeActivity.tooLate(1, 2, true) && !HomeActivity.tooLate(1, 0, false), "a slow read from before Back doesn't hide it again; the only one that came is shown");
        truth(ordered(cut(home, "    private void loadNuvio() {", "private void applyNuvioResult("), "final int no = ++cwAsked;", "if (quiet && same && shown == null && by.equals(goesBy(getApplicationContext()))) {", "cwIn = Math.max(cwIn, no)", "return;", "if (forRev != Profiles.revision(this)) return;", "if (tooLate(no, cwIn, sig.equals(nuvioSig))) return;", "cwIn = Math.max(cwIn, no);", "cwResult(by,"), "also when the later one found nothing new");
        truth(ordered(cut(home, "    private void applyNuvioResult(", "\n    }\n"), "final boolean here = cwWantAt == inputVersion, back = here && holds(r.continueWatching, cwWant);", "boolean onCw = back || f != null && f.getParent() == cwRow;", "String focusedKey = back ? cwWant :", "if (back || !here) cwWant = null;", "holdFocus(cwRow)", "if (onCw && (back || !cinemaDock || shelvesOpen)) {", "if (back) backToContinue();", "if (held != null || back) target.requestFocus();"), "the highlight goes back to it, also when it was the only one and the row went with it");
        truth(ordered(cut(home, "    private void backToContinue() {", "\n    }\n"), "if (!cinemaDock) return;", "if (!shelvesOpen) setShelvesOpen(true, true);", "if (shelvesOpen && allShelves) placeStack(cwRow);", "if (!shelvesOpen || allShelves || stage.open() == ShelfStage.CONTINUE) return;", "stage.to(ShelfStage.CONTINUE);", "showShelf(down, true);"), "and the row is on screen again, where another took its place or the dock did");
        List<Nuvio.Item> old = new ArrayList<>(), now = new ArrayList<>();
        old.add(row("a.nuvio", "Two", 5));
        now.addAll(old);
        now.add(row("a.nuvio", "One", 9));
        String key = now.get(1).key();
        truth(!HomeActivity.holds(old, key) && HomeActivity.holds(now, key) && !HomeActivity.holds(now, null), "a read from before Back doesn't have it yet: the highlight waits for the next one");
        ShelfStage st = new ShelfStage();
        boolean[] two = new boolean[5], left = new boolean[5];
        two[ShelfStage.CONTINUE] = two[ShelfStage.WATCHLIST] = left[ShelfStage.WATCHLIST] = true;
        st.start(two);
        equal(ShelfStage.WATCHLIST, st.settle(left), "its only title goes: the next row");
        equal(ShelfStage.CONTINUE, st.to(ShelfStage.CONTINUE), "it's back: so is its row");
        equal(ShelfStage.CONTINUE, st.settle(two), "and there it stays");
        truth(ordered(cut(home, "    @Override public void onBackPressed() {", "\n    }\n"), "glassMenu", "detailsSheet.handleBack()", "searchSheet.handleBack()", "if (undoHidden()) return;", "if (ambient) { exitAmbient(true); return; }", "setShelvesOpen(false, true)"),
                "what's open over the row closes first; undo comes before the row does");
        truth(home.contains("String focusedKey = back ? cwWant :") && home.contains("            cwWant = it.key();\n            cwWantAt = inputVersion;\n") && home.contains("        if (back || !here) cwWant = null;"), "the highlight goes to the title that's back, once");
        for (String l : new String[] {"", "-de", "-es", "-fr", "-it", "-nl", "-pl", "-pt"}) {
            String texts = new String(Files.readAllBytes(new File(l.isEmpty() ? "launcher/res/values/strings.xml" : "launcher/translations/values" + l + "/strings.xml").toPath()), StandardCharsets.UTF_8);
            truth(cut(texts, "<string name=\"hm_cw_hidden\">", "</string>").contains(" \u00b7 "), "the message names the button" + l);
        }
    }

    // ------------------------------------------------------------------ part 9: Left and Right in Ambient

    private static void arrowsInAmbient() throws Exception {
        final int down = android.view.KeyEvent.ACTION_DOWN, up = android.view.KeyEvent.ACTION_UP;
        for (int k : new int[] {android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_RIGHT}) {
            equal(Ambient.TURNS, Ambient.press(down, k, 0), "another picture");
            equal(Ambient.EATEN, Ambient.press(down, k, 4), "one for each press, not a film reel while it's held");
            equal(Ambient.EATEN, Ambient.press(up, k, 0), "letting go does nothing");
        }
        Ambient.Trail<String> t = new Ambient.Trail<>();
        equal("null null", t.go(-1) + " " + t.go(1), "nothing shown yet: a new one");
        t.add("a", 1); t.add("b", 1); t.add("c", 1);
        equal("null b a null", t.go(1) + " " + t.go(-1) + " " + t.go(-1) + " " + t.go(-1), "back the way you came; before the first there's a new one");
        t.add("z", -1);
        equal("a b c null", t.go(1) + " " + t.go(1) + " " + t.go(1) + " " + t.go(1), "and forward again, in the same order");
        equal("b a z", t.go(-1) + " " + t.go(-1) + " " + t.go(-1), "with the new one in front");
        t.go(1);
        t.keep(java.util.Arrays.asList("z", "c", "b")::contains);
        equal("b c null", t.go(1) + " " + t.go(1) + " " + t.go(1), "a title Home lost is stepped over");
        t.keep(x -> false);
        equal("null null", t.go(-1) + " " + t.go(1), "all gone: new ones");
        for (int i = 0; i < 100; i++) t.add("n" + i, 1);
        int back = 0;
        while (t.go(-1) != null) back++;
        equal(Ambient.Trail.MOST - 1, back, "it doesn't grow all evening");
        t.add("first", -1);
        int forth = 0;
        while (t.go(1) != null) forth++;
        equal(Ambient.Trail.MOST - 1, forth, "in front neither");

        String home = src("HomeActivity.java");
        String keys = cut(home, "            int press = Ambient.press(", "exitAmbient(true);");
        truth(ordered(keys, "if (press == Ambient.TURNS) {", "KEYCODE_DPAD_LEFT ? -1 : 1;", "if (coverUp() && ambientCover.skip(by)) return true;", "if (ambientTurns()) {", "ambientStep(by);", "return true;", "if (press != Ambient.EATEN) {"),
                "with nothing to turn to, Left and Right bring Home back as before");
        truth(ordered(cut(home, "    private boolean ambientTurns() {", "\n    }\n"), "prefs.getBoolean(U.P_AMBIENT_ART, true)", "!coverUp()", "wallpaperMode() ? wallpapers.size() : trend.size()) > 1"), "pictures off, an album cover or a single picture: nothing to turn to");
        truth(ordered(cut(home, "    private void ambientStep(int by) {", "\n    }\n"), "ambientBy = by;", "U.MAIN.removeCallbacks(ambientArtTick);", "ambientArtTick.run();"), "a minute again from there");
        String tick = cut(home, "    private final Runnable ambientArtTick = new Runnable() {", "    private void stopAmbientArt() {");
        truth(ordered(tick, "fade = ambientBy == 0 ? AMBIENT_FADE_MS : AMBIENT_STEP_MS;", "ambientBy = 0;", "seenPhotos.go(by)", "if (was == null) seenPhotos.add(id, by);", "seenFilms.keep(s -> s.it == seenFrom || trend.contains(s.it));", "seenFilms.go(by);", "was == null ? null : was.picture, bm -> {", "final Seen now = new Seen(next, ambientPictures.came());", "if (was == null) {\n                        seenFilms.add(now, by);"),
                "your own pictures and the films alike; noted once it's really up, and which of its pictures it was");
        truth(home.contains("            seenFrom = wallTitle;\n            seenFilms.add(onWall(), 1);"), "a title of Continue watching's too: it isn't one of the Spotlight's, and Left still comes back to it");
        truth(home.contains("return wallTitle == null ? null : new Seen(wallTitle, wallArt != null ? wallArt : Img.sized(SpotSource.picture(wallTitle), tmdbWallSize()));"), "the evening starts from the very picture on the wall");
        truth(count(home, "if (bm != null) cameArt = url;") == 2 && ordered(cut(home, "    private void showBackdrop(", "\n    }\n"), "if (token != heroToken) return;", "if (bm != null) cameArt = url;", "done.accept(bm);") && ordered(cut(home, "    private void filmAgain(", "\n    }\n"), "if (token != heroToken) return;", "if (bm != null) cameArt = url;", "done.accept(bm);"), "also when that's what stood in for it (Codex)");
        truth(ordered(cut(home, "    private void putOnWall(", "\n    }\n"), "wall.show(picture, fadeMs);", "wallTitle = title;", "wallArt = title != null && title == lastArtTitle ? cameArt : null;"), "noted when it's put there: the next film's picture can still fail");
        String dream = cut(src("AmbientDream.java"), "public boolean dispatchKeyEvent(KeyEvent e) {", "\n    }\n");
        truth(count(dream, "Ambient.TURNS") == 1 && count(dream, "KEYCODE_") == 1, "in the TV's own screensaver these two turn as well (after 1.10.1), and nothing else does");
    }

    // ------------------------------------------------------------------ part 1: every film you save stays saved

    private static Nuvio.Item film(int n) {
        Nuvio.Item it = new Nuvio.Item();
        it.title = "Film " + n;
        it.type = "movie";
        it.imdbId = "tt" + n;
        it.tmdbId = n;
        return it;
    }

    private static List<Nuvio.Item> films(int from, int many) {
        List<Nuvio.Item> out = new ArrayList<>();
        for (int i = 0; i < many; i++) out.add(film(from + i));
        return out;
    }

    private static void everyFilmSaved() throws Exception {
        equal("300 40", Watchlist.MAX + " " + Watchlist.ON_HOME, "a few hundred, and the newest 40 on Home");
        List<Nuvio.Item> many = films(1, 120);
        equal(40, Watchlist.newest(many).size(), "Home shows forty");
        equal("Film 1 Film 40", Watchlist.newest(many).get(0).title + " " + Watchlist.newest(many).get(39).title, "the newest ones");
        truth(Watchlist.newest(films(1, 40)).size() == 40 && Watchlist.newest(films(1, 3)).size() == 3, "and all of a shorter one");
        SeeAll all = new SeeAll(false, 9);
        all.whole(120);
        equal("120 true false 120", all.count() + " " + all.done() + " " + all.due(119) + " " + all.titles(0), "See all has all of them at once, says how many, and asks for nothing");
        all.whole(700);
        equal("700 true 700", all.count() + " " + all.done() + " " + all.titles(0), "more than an add-on's list goes: 300 here and 300 in Nuvio (Codex)");
        all.whole(500);
        equal(500, all.titles(0), "its own number, never \"or more\"");
        // shared with Nuvio: the same forty on Home, and all behind it; quick, also when both are full
        OneList.State s = new OneList.State("x");
        List<Nuvio.Item> own = films(1, 300);
        for (int i = 150; i < 650; i++) {
            NuvioAccount.Saved t = new NuvioAccount.Saved("tt" + i, "movie", i, i % 50 == 0);
            t.item = i < 450 ? film(i) : null;
            s.there.add(t);
        }
        for (int warm = 0; warm < 6; warm++) s.with(own);
        long t0 = System.nanoTime();
        int shown = s.with(own).size();
        long took = (System.nanoTime() - t0) / 1000;
        // what's in Nuvio and shown from there: 150-299 (yours too, once), 301-449, and 450 on without a name yet
        java.util.Set<String> want = new java.util.LinkedHashSet<>(), got = new java.util.LinkedHashSet<>();
        for (Nuvio.Item it : own) {
            NuvioAccount.Saved t = s.find(it); // the slow way, one at a time
            if (t == null || t.over || t.item == null && s.newest().contains(t)) want.add(it.title);
        }
        for (NuvioAccount.Saved t : s.newest()) if (t.item != null) want.add(t.item.title);
        for (Nuvio.Item it : s.with(own)) truth(got.add(it.title), "each once: " + it.title);
        equal(want, got, "the same as one at a time");
        equal(want.size(), shown, "and none left out");
        truth(took < 40_000, "two full lists, quick enough to do each time Home fills its row: " + took + " us");
        String svc = src("ServiceActivity.java"), home = src("HomeActivity.java");
        truth(home.contains("final List<Nuvio.Item> all = Watchlist.load(this), saved = Watchlist.newest(all);") && home.contains("Watchlist.newest(Watchlist.load(this)) : spotList;")
                && src("SpotSource.java").contains("from = Watchlist.newest(Watchlist.load(app));"), "Home's row, the Spotlight and the screensaver: the newest");
        truth(home.contains("wlSnap = Watchlist.load(app);"), "For you never proposes one you saved, however long ago");
        String load = cut(svc, "    private void loadSaved() {", "\n    }\n");
        truth(ordered(load, "final int turn = ++savedTurn;", "Watchlist.load(app)", "if (turn != savedTurn || isFinishing() || isDestroyed()) return;", "savedLater = glassMenu.isOpen();", "if (savedLater) return;", "if (its.isEmpty()) {", "finish();", "if (same) return;",
                "if (Watchlist.same(its.get(i), on)) { focusAt = i; break; }",
                "pager.whole(its.size());", "Img.forget(p.iv)", "posters.clear();", "gridCards.clear();", "grid.removeAllViews();", "shown = -1;", "gridAppend(0);", "more();"), "all of it, and again when it changed; the highlight on its title, and never under an open menu");
        truth(count(svc, "glassMenu.show(") == 1 && ordered(cut(svc, "    private void holdMenu(", "\n    }\n"), "glassMenu.show(title, options, pick);", "glassMenu.onClose(() -> U.MAIN.post(() -> { if (savedLater && !glassMenu.isOpen()) loadSaved(); }));"), "that waits until the menu is gone, the one with players too");
        truth(svc.contains("if (saved && key != null && (key.equals(Watchlist.PREF_KEY) || key.startsWith(OneList.LIST))) loadSaved();")
                && svc.contains("NuvioConnect.prefs(this).registerOnSharedPreferenceChangeListener(profileWatch)") && svc.contains("NuvioConnect.prefs(this).unregisterOnSharedPreferenceChangeListener(profileWatch)"),
                "removed there, in Details, or on a phone: it goes at once");
        truth(ordered(cut(svc, "    private void gridAppend(int from) {", "\n    }\n"), "lastFocusedCard = gridCards.get(Math.max(0, Math.min(focusAt, gridCards.size() - 1)));", "if (!details.isOpen()) first.post(first::requestFocus);"),
                "the highlight stays in its place, and Details keeps it while it's open");
        truth(ordered(src("OneList.java"), "for (int i = there.size() - 1; i >= 0; i--) {", "at.put(t.type + \"|\" + t.id, i);"), "from the last to the first: the first with a number is the one that counts, as in find()");
    }

    private static void switchedOffCard() throws Exception {
        String home = src("HomeActivity.java"), settings = src("SettingsActivity.java");
        truth(ordered(cut(home, "    @Override protected void onResume() {", "\n    }\n"), "offCounted = false;", "checkSetupCard();", "setOffCard(HomeButtonService.sayOff(this));", "offCardSeen();"), "asked each time Home is in front");
        truth(ordered(cut(home, "    private void setHeroNow(", "\n    }\n"), "if (token != heroToken) return;", "displayedHeroKey = key;", "V.name(heroTitle, title,", "offCardSeen();"), "one time less when its words are really there (Codex)");
        truth(count(home, "offCardSeen();") == 3 && home.contains("if (!offCard || offCounted || !java.util.Objects.equals(heroKey, displayedHeroKey)) return;"), "and nowhere else, nor while it's fading in");
        truth(ordered(home, "            if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;\n            if (offCard && !setupCard && (code == KeyEvent.KEYCODE_DPAD_RIGHT", "setOffCard(false);", "if (trend.isEmpty()) return false;", "showTrend(trendIdx + 1);"), "Left and Right put it away without films too");
        truth(ordered(cut(home, "    private void showTrendNow(int idx) {", "\n    }\n"), "Nuvio.Item it = trend.get(idx);", "if (offCard) {", "Tr.s(R.string.hm_off_title), null, Tr.s(R.string.hm_off_line), 0, null, heroArt(it));", "return;", "setHero(trendKey(it)"),
                "instead of the film, over its picture");
        truth(settings.contains("final boolean homeButton = PAGE_HOME_BUTTON.equals(ep);") && settings.contains("asked = homeButton ? SettingsIndex.HOME_SCREEN :")
                && ordered(settings, "} else if (homeButton) {", "postFocusThen(this::openGuidedAccessibility);"), "OK: the help, over the row it's about");
        truth(settings.contains("if (homeButton) getIntent().removeExtra(EXTRA_PAGE);") && ordered(settings, "jumpTo(asked);", "postFocusThen(this::openGuidedAccessibility);")
                && cut(settings, "    private void postFocusThen(Runnable r) {", "\n    }\n").contains("(pendingFocusHost != null ? pendingFocusHost : list).post("), "after the highlight is there, so Back comes back to it, and once: not again at another size or language");
    }

    private static void appsOnADrive() throws Exception {
        String home = src("HomeActivity.java"), all = src("AllAppsActivity.java"), apps = src("Apps.java");
        truth(ordered(cut(apps, "    static android.content.IntentFilter onDrive() {", "\n    }\n"), "ACTION_EXTERNAL_APPLICATIONS_AVAILABLE", "ACTION_EXTERNAL_APPLICATIONS_UNAVAILABLE"), "both ways");
        truth(!cut(apps, "    static android.content.IntentFilter onDrive() {", "\n    }\n").contains("Scheme"), "Android names no app in these: a filter that asks for one never hears them");
        truth(home.contains("        registerReceiver(pkgRx, pf);\n        registerReceiver(pkgRx, Apps.onDrive());\n") && all.contains("        registerReceiver(gone, f);\n        registerReceiver(gone, Apps.onDrive());\n"), "Home and All apps");
        truth(ordered(cut(home, "    @Override protected void onStart() {", "\n    }\n"), "if (Apps.changedSince(this, appsSeen)", "|| Apps.namesUnknown(prefs.getString(U.P_DOCK_ORDER, null), appPkgs(), this::installed)", "|| Apps.namesGone(Apps.dockPkgs(this, apps), p -> U.isInstalled(getPackageManager(), p))) {", "U.MAIN.postDelayed(quietAppsLoad, APPS_SETTLE_MS);"),
                "and one of the dock's that came or went while Home was away");
        List<String> shown = Arrays.asList("a.one", "a.two");
        truth(!Apps.namesGone(new ArrayList<String>(), p -> false) && !Apps.namesGone(shown, p -> true), "all there: nothing to do");
        truth(Apps.namesGone(shown, "a.one"::equals), "one went with its drive, also from a dock you never changed");
    }

    // ------------------------------------------------------------------ part 3: a picture that leaves room for the words

    /** A picture of flat grey with a fence in the parts named: 'w' behind the words, 'b' beside them; {@code step}: how much its posts differ. */
    private static int[] fence(String where, int step, int tint) {
        int[] p = new int[Room.W * Room.H];
        for (int y = 0; y < Room.H; y++) for (int x = 0; x < Room.W; x++) {
            boolean w = in(Room.WORDS, x, y) && where.contains("w"), b = in(Room.BESIDE, x, y) && where.contains("b");
            int v = 90 + ((w || b) && x % 2 == 0 ? step : 0);
            p[y * Room.W + x] = 0xFF000000 | v + tint << 16 | v << 8 | v;
        }
        return p;
    }

    private static boolean in(float[] part, int x, int y) {
        return x >= Math.round(part[0] * Room.W) && x <= Math.round(part[2] * Room.W) && y >= Math.round(part[1] * Room.H) && y <= Math.round(part[3] * Room.H);
    }

    private static Room.Look small(int[] argb) { return Room.look(argb, Room.W, Room.H); }
    private static Room.Look at(float words, float beside, float colour) { return new Room.Look(words, beside, colour); }

    private static void roomForTheWords() throws Exception {
        Room.Look flat = small(fence("", 0, 0)), words = small(fence("w", 80, 0)), beside = small(fence("b", 80, 0)), both = small(fence("wb", 80, 40));
        equal("0.0 0.0 0.0", flat.words + " " + flat.beside + " " + flat.colour, "an empty picture");
        truth(words.words > 0.2f && words.beside < 0.03f, "a fence behind the words"); truth(beside.beside > 0.2f && beside.words < 0.03f, "one beside them");
        truth(both.words > 0.2f && both.beside > 0.2f && Math.abs(both.colour - 40 / 255f) < 0.01f, "all over, in colour");
        int[] rows = new int[Room.W * Room.H]; for (int i = 0; i < rows.length; i++) rows[i] = i / Room.W % 2 == 0 ? 0xFFFFFFFF : 0xFF000000;
        truth(small(rows).words > 0.9f && small(rows).beside > 0.9f, "stripes lying down count too, right to the edges");
        int[] big = new int[300 * 169], fine = new int[300 * 169]; for (int i = 0; i < big.length; i++) { big[i] = i % 300 / 25 % 2 == 0 ? 0xFFFFFFFF : 0xFF000000; int v = 90 + (i * 7919 % 101) * 40 / 101; fine[i] = 0xFF000000 | v << 16 | v << 8 | v; }
        truth(Room.look(big, 300, 169).words > 0.1f && Room.stays(Room.look(fine, 300, 169)), "TMDB's small copy: broad stripes count, an old film's grain doesn't");
        // today's stays, unless another is clearly better
        truth(Room.stays(null) && Room.stays(at(0.04f, 1, 1)) && !Room.stays(at(0.05f, 1, 1)), "calm, or not to be had: the others aren't fetched");
        Room.Look busy = at(0.10f, 0.08f, 0.30f);
        equal(0, Room.choose(Arrays.asList()), "none"); equal(0, Room.choose(Arrays.asList(busy)), "only one"); equal(0, Room.choose(Arrays.asList(null, at(0, 1, 1))), "today's can't be seen now");
        equal(1, Room.choose(Arrays.asList(busy, at(0.04f, 0.08f, 0.30f))), "a much calmer one"); equal(0, Room.choose(Arrays.asList(busy, at(0.06f, 0.08f, 0.30f))), "a bit calmer: no");
        equal(0, Room.choose(Arrays.asList(at(0.04f, 0.08f, 0.30f), at(0.001f, 0.08f, 0.30f))), "calm enough as it is: the one everybody votes for");
        equal(0, Room.choose(Arrays.asList(busy, at(0.01f, 0.05f, 0.30f))), "an empty one: dull"); equal(0, Room.choose(Arrays.asList(busy, at(0.01f, 0.08f, 0.15f))), "a grey one: dull");
        equal(2, Room.choose(Arrays.asList(busy, at(0.05f, 0.08f, 0.30f), at(0.03f, 0.08f, 0.30f))), "two: the calmest"); equal(1, Room.choose(Arrays.asList(busy, at(0.03f, 0.08f, 0.30f), at(0.03f, 0.09f, 0.40f))), "as calm: the one with more votes");
        equal(2, Room.choose(Arrays.asList(busy, null, at(0.03f, 0.08f, 0.30f))), "one that didn't come is left out");
        // which ones are looked at
        List<FilmPictures.Backdrop> all = new ArrayList<>(Arrays.asList(drop("/text.jpg", "en", 99), drop("/now.jpg", null, 20), null, drop("/b.jpg", null, 9), drop("/c.jpg", null, 12), drop("/d.jpg", "", 3), drop("/small.jpg", null, 50, 1000)));
        equal(Arrays.asList("/now.jpg", "/c.jpg", "/b.jpg"), Room.files(all, "/now.jpg"), "today's and the two with the most votes, none with text or too small");
        equal(7, all.size(), "the list stays whole"); equal(Arrays.asList("/now.jpg"), Room.files(new ArrayList<>(Arrays.asList(drop("/now.jpg", null, 1))), "/now.jpg"), "a film with one");
        truth(FilmPictures.listed(all, "/now.jpg") && !FilmPictures.listed(all, "/still.jpg"), "an episode's own picture isn't in it");
        String pictures = src("FilmPictures.java"), room = cut(pictures, "    static void room(", "\n    }\n");
        truth(ordered(room, "if (clean == null) return;", "String now = clean.isEmpty() ? tmdbFile(normal) : clean;", "if (now == null || !listed(all, now)) return;", "if (files.size() < 2) return;", "if (Room.stays(looks.get(0))) return;", "if (best > 0) CLEAN.put(key, files.get(best));"), "from what's shown now, without text");
        truth(ordered(src("Streaming.java"), "FilmPictures.learn(key, own, all, ", "FilmPictures.ROOM.execute(() -> FilmPictures.room(c, key, own, all));"), "after the text, and the logo doesn't wait");
        truth(src("HomeActivity.java").contains("if (clean == null || art.equals(up)) return art;") && src("HomeActivity.java").contains("autoArt(it, lastHero == null ? null : lastHero.art)"), "never while you're looking at the other");
    }

    private static FilmPictures.Backdrop drop(String file, String lang, int votes) { return drop(file, lang, votes, 1920); }
    private static FilmPictures.Backdrop drop(String file, String lang, int votes, int width) { return new FilmPictures.Backdrop(file, lang, width, 1.78, votes, 5); }

    // ------------------------------------------------------------------ the tools

    private static String src(String name) throws Exception { return file("launcher/src/com/vesper/home/" + name); }

    private static String file(String path) throws Exception { return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.UTF_8); }

    /** From {@code from} up to {@code to}, which isn't in it. */
    private static String cut(String text, String from, String to) {
        int i = text.indexOf(from), j = i < 0 ? -1 : text.indexOf(to, i);
        if (j < 0) throw new AssertionError("not there: " + from);
        return text.substring(i, j);
    }

    private static boolean ordered(String text, String... parts) {
        int at = 0;
        for (String p : parts) {
            int i = text.indexOf(p, at);
            if (i < 0) return false;
            at = i + p.length();
        }
        return true;
    }

    private static int count(String in, String what) { return in.split(java.util.regex.Pattern.quote(what), -1).length - 1; }

    private static void truth(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }

    private static void equal(Object want, Object got, String what) {
        checks++;
        if (!want.equals(got)) throw new AssertionError(what + ": expected " + want + ", got " + got);
    }
}
