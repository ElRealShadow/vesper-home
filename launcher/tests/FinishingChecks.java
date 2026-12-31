package com.vesper.home;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The finishing touches after 1.10: one group per part of the plan. Plain sums and rules are tried here as they are;
 * what only a TV can draw is read in the code. How it looks was looked at on a pretend TV, not here.
 */
public final class FinishingChecks {
    private static int checks;

    public static void main(String[] args) throws Exception {
        V.base = 2f;
        V.scale = 2f;
        Tr.use(RefreshRegression.HostText.read("launcher/res/values/strings.xml"));
        wordSpace();
        oneRing();
        stillPages();
        filmNames();
        twoRows();
        filmPage();
        searchStrip();
        appsFirst();
        cardTitles();
        covers();
        tvGuide();
        System.out.println("PASS finishing touches: " + checks + " checks");
    }

    // ------------------------------------------------------------------ part 6: words that stand apart

    private static void wordSpace() throws Exception {
        ByteBuffer font = ByteBuffer.wrap(Files.readAllBytes(new File("launcher/assets/manrope.ttf").toPath()));
        int size = font.getShort(table(font, "head") + 18) & 0xFFFF;
        for (int c : new int[] {' ', 0xA0}) equal(Math.round(size * 0.26f), advance(font, c), "the space " + Integer.toHexString(c) + " is 0.26 of the letters");
        // the letters keep their widths: a few known ones, at the thinnest weight
        equal(1156, advance(font, '0'), "the 0 as it was");
        equal(716, advance(font, '1'), "the 1 as it was");
        equal(0xB1B0AFBA, sum(font), "the font's own sum is right, or a strict reader refuses it");
        String notice = file("NOTICE");
        truth(notice.contains("changed for Vesper Home") && notice.contains("launcher/word_space.py"), "NOTICE says what was changed in the font, and with what");
        // digits of one width: Ambient's clock (both), the TV guide's clock, its hours and times
        String home = src("HomeActivity.java"), dream = src("AmbientDream.java"), guide = src("GuideActivity.java");
        truth(home.contains("ambientClock.setFontFeatureSettings(V.SAME_DIGITS);"), "Ambient's clock");
        truth(dream.contains("clock.setFontFeatureSettings(V.SAME_DIGITS);"), "the screensaver's clock");
        for (String v : new String[] {"clock", "bTime", "small"}) truth(guide.contains(v + ".setFontFeatureSettings(V.SAME_DIGITS);"), "the TV guide: " + v);
        // each clock is as wide as its own digits need: 1.9.0's cut-off last digit doesn't come back
        truth(home.contains("ambientOverlay.addView(ambientClock, U.llp(U.WRAP, U.WRAP));") && dream.contains("clockBox.addView(clock, U.llp(U.WRAP, U.WRAP));"), "Ambient's clocks have a width of their own");
    }

    private static int table(ByteBuffer f, String name) {
        for (int i = 0; i < f.getShort(4); i++) {
            byte[] t = new byte[4];
            for (int k = 0; k < 4; k++) t[k] = f.get(12 + 16 * i + k);
            if (new String(t, StandardCharsets.US_ASCII).equals(name)) return f.getInt(20 + 16 * i);
        }
        throw new AssertionError("the font has a " + name);
    }

    /** How wide a character is, by the font's Unicode list (format 4). */
    private static int advance(ByteBuffer f, int c) {
        int cmap = table(f, "cmap");
        for (int i = 0; i < f.getShort(cmap + 2); i++) {
            if (f.getShort(cmap + 4 + 8 * i) != 3) continue;
            int s = cmap + f.getInt(cmap + 8 + 8 * i), n = (f.getShort(s + 6) & 0xFFFF) / 2;
            for (int k = 0; k < n; k++) {
                if (c > (f.getShort(s + 14 + 2 * k) & 0xFFFF)) continue;
                int first = f.getShort(s + 16 + 2 * n + 2 * k) & 0xFFFF, delta = f.getShort(s + 16 + 4 * n + 2 * k), at = s + 16 + 6 * n + 2 * k, off = f.getShort(at) & 0xFFFF;
                int g = (off == 0 ? c + delta : (f.getShort(at + off + 2 * (c - first)) & 0xFFFF) + delta) & 0xFFFF;
                return f.getShort(table(f, "hmtx") + 4 * g) & 0xFFFF;
            }
        }
        throw new AssertionError("no " + c + " in the font");
    }

    private static int sum(ByteBuffer f) {
        int s = 0;
        for (int i = 0; i + 4 <= f.limit(); i += 4) s += f.getInt(i);
        for (int i = f.limit() & ~3, shift = 24; i < f.limit(); i++, shift -= 8) s += (f.get(i) & 0xFF) << shift;
        return s;
    }

    // ------------------------------------------------------------------ part 5: film names on one line, equally heavy

    /** A made-up logo: letters as a block at x, y, w, h in a see-through picture (or on {@code bg}). */
    private static int[] logo(int w, int h, int bg, int x, int y, int iw, int ih) {
        int[] px = new int[w * h];
        java.util.Arrays.fill(px, bg);
        for (int r = y; r < y + ih; r++) java.util.Arrays.fill(px, r * w + x, r * w + x + iw, 0xFFF0E0D0);
        for (int r : new int[] {y, y + ih - 1}) for (int c : new int[] {x, x + iw - 1}) px[r * w + c] = bg; // letters have round corners
        return px;
    }

    private static int[] shown(int[] px, int w, int h, float more, int boxW, int boxH, boolean fills) {
        return LogoFit.placed(LogoFit.measure(px, w, h), w, h, more, 1f, boxW, boxH, fills);
    }

    private static void filmNames() throws Exception {
        final int W = 880, H = 184; // Home's box on a 1920 screen
        double heavy = LogoFit.AREA_SHARE * W * H;
        // a wide name in a picture without empty edges: never smaller than it was
        truth(!LogoFit.measure(logo(880, 110, 0, 0, 0, 880, 110), 880, 110).picture, "a logo, not a picture");
        int[] salt = shown(logo(880, 110, 0, 0, 0, 880, 110), 880, 110, 1f, W, H, false);
        truth(salt[0] == 0 && salt[4] == 880 && salt[5] == 110, "SALTWIND stays 880 wide, got " + salt[4] + "x" + salt[5]);
        for (int ih = 60; ih <= 184; ih += 4) truth(shown(logo(880, ih, 0, 0, 0, 880, ih), 880, ih, 1f, W, H, false)[4] == 880, "nor does any other wide one: 880x" + ih);
        // wide empty edges: it starts where its first letter does, and it's as heavy as the others
        int[] halden = shown(logo(800, 310, 0, 90, 120, 560, 80), 800, 310, 1f, W, H, false);
        truth(halden[0] >= 88 && halden[0] <= 90 && halden[1] >= 118 && halden[1] <= 120, "HALDEN starts at its H, not 90 pixels before it: " + halden[0]);
        truth(Math.abs(halden[4] * (double) halden[5] / heavy - 1) < 0.03, "and is as heavy as the others: " + halden[4] + "x" + halden[5]);
        double was = 560 * (184 / 310.0);
        truth(halden[4] > was * 1.5, "not the tiny one its empty edges made of it (" + Math.round(was) + " wide)");
        // three lines in a picture that's mostly empty: as high as there's room, and inside the box
        int[] half = shown(logo(700, 500, 0, 10, 180, 160, 170), 700, 500, 1f, W, H, false);
        truth(half[5] == 184 && half[4] < 200, "HALF PAST NINE: the whole height, " + half[4] + "x" + half[5]);
        // two tall lines: a bit smaller than they were, never more than a bit
        for (int iw = 200; iw < 600; iw += 10) {
            int[] two = shown(logo(iw * 2, 400, 0, 0, 0, iw * 2, 400), iw * 2, 400, 1f, W, H, false);
            truth(two[5] <= 184 && two[5] >= 184 * 0.92, "two lines, " + iw * 2 + "x400: " + two[5] + " high");
            if (iw == 540) truth(two[5] < 184, "a bit smaller where they were heavier than the rest");
        }
        // a small thin one: larger, but no blur (at most twice the pixels its file has)
        int[] thin = shown(logo(300, 24, 0, 0, 0, 300, 24), 300, 24, 1f, W, H, false), sharp = shown(logo(300, 24, 0, 0, 0, 300, 24), 300, 24, 4f, W, H, false);
        equal(600, thin[4], "a small file: twice its size and no more");
        truth(sharp[4] > 800, "the same one from a large file: as large as the others, " + sharp[4]);
        // whole ones: on a colour of their own, or filling their picture, they are as they were
        int[] box = shown(logo(600, 200, 0xFF102040, 100, 60, 400, 80), 600, 200, 1f, W, H, false);
        truth(box[0] == 0 && box[1] == 0 && box[2] == 600 && box[3] == 200 && box[4] == 552 && box[5] == 184, "one without see-through edges stays whole: " + java.util.Arrays.toString(box));
        int[] own = logo(300, 60, 0xFF102040, 0, 0, 150, 60);
        own[0] = 0xFFF0E0D0;
        equal("[0, 0, 300, 60, 300, 60]", java.util.Arrays.toString(shown(own, 300, 60, 1f, W, H, false)), "a picture that isn't a logo: whole, and not larger than it is");
        equal("[0, 0, 300, 60, 480, 96]", java.util.Arrays.toString(shown(own, 300, 60, 1f, 480, 128, true)), "Ambient filled its box with it, and still does");
        // always inside the box, whatever comes; on every page's own box
        int[][] boxes = {{880, 184}, {800, 160}, {680, 100}, {480, 128}};
        for (int[] b : boxes) for (int iw = 5; iw < 900; iw = iw * 3 / 2) for (int ih = 3; ih < 500; ih = ih * 2) for (boolean fills : new boolean[] {false, true}) {
            int[] s = LogoFit.name(iw, ih, iw + 40, ih + 30, 1f, b[0], b[1], fills);
            truth(s[0] >= 1 && s[1] >= 1 && s[0] <= b[0] + 1 && s[1] <= b[1] + 1, iw + "x" + ih + " fits in " + b[0] + "x" + b[1] + ": " + s[0] + "x" + s[1]);
            double now = LogoFit.whole(iw + 40, ih + 30, b[0], b[1], fills);
            if (iw / (double) ih >= b[0] / (double) b[1]) truth(s[0] >= Math.floor(iw * now), "a wide one never smaller: " + iw + "x" + ih);
        }
        // the four places ask for it, each with its own box, and nothing else puts a logo up as it came
        String home = src("HomeActivity.java"), svc = src("ServiceActivity.java"), film = src("DetailsSheet.java"), amb = src("AmbientTitle.java"), fit = src("LogoFit.java");
        truth(way(home, "private void loadHeroLogo(final String url) {").contains("LogoFit.name(this, url, V.dp(V.still(440)), logoHigh, false, Img.Lane.HERO, this, heroLogo, bm -> {"), "Home, for the height it gets there; only the last asking counts (finishing_probe.py)");
        equal(6, count(home, "loadHeroLogo("), "all five ways to it on Home, each with the same answer");
        truth(cut(home, "private void restorePictures() {", "\n    }\n").contains("if (heroLogo != null && heroLogo.getDrawable() == null && heroLogoUrl != null && shownToken == heroToken) loadHeroLogo(heroLogoUrl);") && in(cut(home, "private void setHeroNow(", "\n    }\n"), "final int token = ++heroToken;", "shownToken = token;", "heroLogo.setImageDrawable(null);"), "back from a player; not for a title that's on its way out");
        for (String way : new String[] {"private void placeTitle() {", "private void syncDockHero() {"}) truth(in(way(home, way), "heroLogo.setMaxHeight(V.dp(V.still(heroLogoMax(trend))));", "logoAgain();"), "which it does there: " + way);
        equal(4, count(home, "heroLogo.setMaxHeight("), "and with a new title, before its logo is asked for");
        // over Classic's four rows (52 dp) a long one with wide empty edges no longer outweighs the tall ones as much
        int[] tall = LogoFit.name(200, 200, 200, 200, 1, 880, 104, false), wide = LogoFit.name(400, 50, 800, 200, 2, 880, 104, false), full = LogoFit.name(400, 50, 800, 200, 2, 880, 184, false);
        truth(wide[0] * wide[1] < 0.6 * full[0] * full[1] && tall[1] == 104, "made for 52, not for 92: " + Arrays.toString(wide) + " instead of " + Arrays.toString(full) + ", next to " + Arrays.toString(tall));
        truth(way(svc, "private void loadLogo(String url, Img.Cb cb) {").contains("LogoFit.name(this, url, V.dp(V.still(400)), V.dp(V.still(80)), false, Img.Lane.HERO, this, logoSlot, cb);") && count(svc, "loadLogo(") == 4, "a service's page");
        truth(way(film, "private void loadLogo(String url, final int token) {").contains("LogoFit.name(act, url, V.dp(340), V.dp(50), false, Img.Lane.HERO, this, null, bm -> {"), "a film's page");
        truth(way(amb, "private void load(String url, Img.Cb done) {").contains("LogoFit.name(app, url, V.dp(MAX_W), V.dp(MAX_H), true, Img.Lane.SHOWN, owner, box, done);") && !amb.contains("logo.setLayoutParams("), "Ambient: in the size it comes in");
        // measured once, away from the main thread
        String name = way(fit, "static void name(Context c,");
        truth(in(name, "if (made != null) { cb.done(made); return; }", "new Img.Still(owner, target);", "U.ART.execute(() -> {", "if (!still.wanted()) return;", "made(app, url, bm, boxW, boxH, fills);", "boolean own = Img.there(app, url);", "if (turn == cleared && own) names.put(key, now);", "if (still.wanted()) cb.done(now);"), "measured off the main thread, once, and only while it's wanted (finishing_probe.py runs it)");
        truth(in(way(fit, "static void clear() {"), "cache.clear();", "names.clear();") && fit.contains("return size() > 12;"), "a few are kept, and let go with the other pictures");
    }

    // ------------------------------------------------------------------ part 9: one ring, and Reduced motion on every page

    /** The pages besides Home that take a highlight. */
    private static final String[] PAGES = {"ServiceActivity.java", "SearchSheet.java", "DetailsSheet.java", "AllAppsActivity.java",
            "ProfileOverlay.java", "GuideActivity.java", "GlassMenu.java"};

    private static void oneRing() throws Exception {
        // no page draws a ring of its own around a picture: what fades in as "ring" is Home's
        for (String f : PAGES) {
            String page = src(f);
            for (String line : page.split("\n")) {
                truth(!line.matches(".*\\b(ring|orb)\\.setBackground\\((rg|g|V\\.shape).*"), f + " draws its own ring: " + line.trim());
                boolean white = line.contains("V.FOCUS") || line.contains("0xFFFFFFFF");
                truth(!line.contains("setStroke(") || !white || line.contains("setStroke(V.ringPx(), "), f + ", a button's ring that isn't as thick as Home's: " + line.trim());
            }
        }
        // each around its picture's own corners, the picture's room inside it given with it
        truth(src("ServiceActivity.java").contains("ring.setBackground(new EdgeRing(V.dpf(13), V.dp(CARD_PAD)));"), "a service's posters and See all");
        String search = src("SearchSheet.java"), film = src("DetailsSheet.java");
        truth(search.contains("ring.setBackground(new EdgeRing(V.dpf(12), pad));") && search.contains("ring.setBackground(new EdgeRing(V.dpf(26), V.dp(3)));"), "Search: posters and faces");
        truth(film.contains("ring.setBackground(new EdgeRing(V.dpf(12), V.dp(3)));") && film.contains("ring.setBackground(new EdgeRing(V.dpf(23), V.dp(3)));"), "a film's page: posters and the cast");
        // Who's watching: over the face, on its edge; the plus has no picture, so its ring is its own edge
        String who = src("ProfileOverlay.java");
        truth(who.contains("new EdgeRing(orbSize() / 2f, V.dp(RING_PAD));") && who.contains("new EdgeRing(orbSize() / 2f, 0);"), "Who's watching: the faces and the plus");
        equal(2, count(who, "ring.setForeground(has ? focusRing : null);"), "over the picture, or its dark line is behind it");
        String pick = cut(src("SettingsActivity.java"), "final String[] order = AvatarArt.PICKER_ORDER;", "tile.setOnClickListener(");
        truth(pick.contains("new EdgeRing((cell + V.dp(4) * 2) / 2f, V.dp(4));") && pick.contains("tile.setForeground(has ? ring : null);"), "the profile pictures in Settings");
        truth(src("V.java").contains("g.setStroke(focused ? ringPx() : Math.max(1, dp(.8f)), focused ? FOCUS : LINE);"), "Settings' rows and buttons");
        // the running light stays where it was
        for (String f : PAGES) truth(!src(f).contains("FocusLight") && !src(f).contains("FocusRing"), "no running light and no gliding ring on " + f);
    }

    private static void stillPages() throws Exception {
        for (String f : PAGES) {
            String page = src(f);
            // whatever moves goes through Motion; stopping something is fine anywhere
            truth(!page.replace(".animate().cancel()", "").contains(".animate()"), f + " moves something itself, not through Motion");
            for (String word : new String[] {"smoothScrollTo(", "ValueAnimator", "ObjectAnimator", "startAnimation(", "LayoutTransition", "animateLayoutChanges"})
                truth(!page.contains(word), f + " moves something itself: " + word);
            truth(!page.contains("P_REDUCED_MOTION"), f + " looks at the switch itself: Motion does that");
            equal(count(page, "if (isSmoothScrollingEnabled()) smoothScrollBy(0, by);"), count(page, "smoothScrollBy("), f + ": a list glides only where it may");
        }
        String settings = src("SettingsActivity.java");
        String pick = cut(settings, "final String[] order = AvatarArt.PICKER_ORDER;", "tile.setOnClickListener(");
        truth(pick.contains("Motion.zoom(tile, has ? 1.12f : 1f, V.FOCUS_MS);") && !pick.contains(".animate()"), "the profile pictures in Settings");
        truth(src("WhatsNew.java").contains("Motion.zoom(b, has ? 1.02f : 1f, V.FOCUS_MS);"), "What's new's buttons");

        // the helper: the switch as it is now, never remembered, and both ways written out
        String m = src("Motion.java");
        truth(way(m, "static boolean reduced(Context c) {").contains("return p.contains(U.P_REDUCED_MOTION) ? p.getBoolean(U.P_REDUCED_MOTION, false) : off(tvSpeed(c));"), "the switch as it is now");
        truth(!m.matches("(?s).*\\bstatic (?!final |boolean reduced|boolean off|float tvSpeed|int ms|void )\\w+ .*"), "nothing about it is remembered");
        String zoom = way(m, "static void zoom(View v, float to, int ms) {");
        truth(in(zoom, "if (reduced(v.getContext())) {", "v.animate().cancel();", "v.setScaleX(1f);", "v.setScaleY(1f);", "} else {", "v.animate()"), "nothing grows, and what had grown goes back");
        String fade = way(m, "static void fade(View v, float to, int ms) {");
        truth(in(fade, "if (!reduced(v.getContext())) {", "v.animate().alpha(to)", "return;", "}", "v.setAlpha(to);"), "a ring is there at once");
        String up = way(m, "static void fadeIn(View v, float from, int ms) {");
        truth(in(up, "boolean still = reduced(v.getContext());", "if (still) v.animate().cancel();", "v.setAlpha(still ? 1f : from);", "if (!still) v.animate()"), "a title is there at once");
        String settle = way(m, "static void settle(View v, int ms) {");
        truth(in(settle, "if (reduced(v.getContext())) {", "v.animate().cancel();", "v.setTranslationX(0f);", "v.setTranslationY(0f);", "} else {", "v.animate()"), "a moved tile is in its place at once");
        String open = way(m, "static void open(View dark, View card, float from, int fadeMs, int growMs) {");
        truth(in(open, "boolean still = reduced(dark.getContext());", "dark.setAlpha(still ? 1f : 0f);", "if (!still) dark.animate()", "card.setScaleX(still ? 1f : from);", "card.setScaleY(still ? 1f : from);", "if (!still) card.animate()"), "a sheet is there at once");
        String close = way(m, "static void close(View dark, View card, int ms, Runnable gone) {");
        truth(in(close, "boolean still = reduced(dark.getContext());", "if (still) dark.setAlpha(0f);", ".setDuration(still ? 0 : ms).withEndAction(gone).start();", "if (!still) card.animate()"), "and gone at once, its last step still after the call");
        String lists = way(m, "static void lists(View v) {");
        truth(in(lists, "boolean glide = !reduced(v.getContext());", "((ScrollView) v).setSmoothScrollingEnabled(glide);", "((HorizontalScrollView) v).setSmoothScrollingEnabled(glide);", "lists(g.getChildAt(i));"), "every list in a page jumps");
        truth(in(way(m, "static void scrollTo(ScrollView s, int y) {"), "if (reduced(s.getContext())) s.scrollTo(0, y);", "else s.smoothScrollTo(0, y);"), "and one that's sent somewhere");
        truth(m.contains("static int ms(Context c, int ms) { return reduced(c) ? 0 : ms; }"), "a fade of its own takes no time");

        // read again whenever a page opens or comes back: Search and a film's page are made once
        for (String f : new String[] {"SearchSheet.java", "DetailsSheet.java"}) truth(in(src(f), "if (!open) {", "Motion.lists(overlay);", "Motion.open(overlay, card, 0.95f,"), f + ": its lists each time it opens");
        truth(in(src("GlassMenu.java"), "private void present(", "Motion.lists(ov);", "if (!atOnce) Motion.open(ov, card, 0.94f, 160, 190);"), "a menu's list");
        String svc = src("ServiceActivity.java"), back = way(svc, "@Override protected void onResume() {");
        truth(in(back, "wall.setDriftOff(Motion.reduced(this));", "Motion.lists(root);") && way(svc, "private LinearLayout newRow() {").contains("hs.setSmoothScrollingEnabled(!Motion.reduced(this));"), "a service's rows, new ones too");
        truth(in(svc, "wall = new HeroWall(this);", "wall.setDriftOff(Motion.reduced(this));", "root.addView(wall"), "its picture stays still");
        truth(svc.contains("wall.show(bm, Motion.reduced(this) ? 1 : 0);") && svc.contains("null, Motion.ms(this, 700));"), "and the next one is there at once, with its colour");
        truth(way(src("AllAppsActivity.java"), "@Override protected void onResume() {").contains("Motion.lists(scroll);"), "All apps");
        truth(way(src("AllAppsActivity.java"), "@Override protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) {").length() > 0 && src("AllAppsActivity.java").contains("hs.setSmoothScrollingEnabled(!Motion.reduced(this));") && !src("AllAppsActivity.java").contains("setSmoothScrollingEnabled(true)"), "and the dock's order in it, made later");
        truth(in(src("GuideActivity.java"), "chipCount.setSingleLine(true);", "LinearLayout.LayoutParams rest = lp(0, -2, 14, 0, 10, 0);", "rest.weight = 1;", "chipBar.addView(chipCount, rest);", "chipBar.addView(clock);"), "the numbers at the top give way to the clock");
        truth(in(way(src("GuideActivity.java"), "private void showDrop("), "V.dp(chip == chipCc ? 356 : 280)", "Math.min(at[0] - rt[0], U.W - p.width - V.dp(16));"), "room for the drawn tick and the wider spaces, on the screen from every button");
        truth(in(way(src("GuideActivity.java"), "private void showDrop("), "dropScroll.scrollTo(0, 0);", "Motion.lists(dropScroll);", "requestFocus();"), "the guide's lists, each time one opens");
        String set = src("SettingsActivity.java");
        truth(way(set, "private void updatePeekMode() {").contains("Motion.lists(rootView);") && set.contains("if (U.P_REDUCED_MOTION.equals(key)) Motion.lists(rootView);") && set.contains("if (knob.isLaidOut() && !Motion.reduced(this)) knob.animate()"), "Settings: its lists on every page and right after the switch, and the switch itself");
        // a film's page and Search are gone through each time they open, after all of theirs are made
        for (File f : new File("launcher/src/com/vesper/home").listFiles()) if (!Arrays.asList("HomeActivity.java", "DetailsSheet.java", "SearchSheet.java").contains(f.getName())) truth(!src(f.getName()).contains("setSmoothScrollingEnabled(true)"), "no list that always glides: " + f.getName());
        truth(file("docs/features.md").contains("on every page: nothing grows, slides or fades"), "docs/features.md says so");
        // and so does the line under the switch, in every language: no longer only about Home
        String[][] says = {{"res/values", "Every page changes", "Home"}, {"translations/values-nl", "Elke pagina verandert", "tartscherm"}, {"translations/values-fr", "Toutes les pages changent", "ccueil"}, {"translations/values-de", "Jede Seite wechselt", "tartbildschirm"},
                {"translations/values-it", "Ogni pagina cambia", "Home"}, {"translations/values-es", "Todas las p\u00e1ginas cambian", "inicio"}, {"translations/values-pt", "Todas as p\u00e1ginas mudam", "inicial"}, {"translations/values-pl", "Ka\u017cda strona zmienia", "g\u0142\u00f3wny"}};
        for (String[] l : says) {
            String help = cut(file("launcher/" + l[0] + "/strings.xml"), "<string name=\"set_look_reduced_motion_help\">", "</string>");
            truth(help.contains(l[1]) && !help.contains(l[2]), "the help under Reduced motion: " + l[0]);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static String file(String path) throws Exception {
        return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.UTF_8);
    }

    /** A source file without its comments, so a line commented out doesn't count. */
    private static String src(String name) throws Exception {
        return RefreshRegression.code(file("launcher/src/com/vesper/home/" + name));
    }

    private static String cut(String src, String from, String to) {
        int a = src.indexOf(from), b = a < 0 ? -1 : src.indexOf(to, a + from.length());
        truth(b > 0, "still there: " + from);
        return src.substring(a, b + to.length());
    }

    /** One method, from its first line. */
    private static String way(String src, String head) {
        return cut(src, "    " + head, "\n    }\n");
    }

    /** These, in this order. */
    private static boolean in(String src, String... parts) {
        int at = 0;
        for (String p : parts) {
            at = src.indexOf(p, at);
            if (at < 0) return false;
            at += p.length();
        }
        return true;
    }

    private static int count(String src, String what) {
        int n = 0;
        for (int at = src.indexOf(what); at >= 0; at = src.indexOf(what, at + what.length())) n++;
        return n;
    }

    private static void truth(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }

    private static void equal(Object expected, Object actual, String what) {
        checks++;
        if (expected == null ? actual != null : !expected.equals(actual)) throw new AssertionError(what + ": expected " + expected + ", got " + actual);
    }

    // ------------------------------------------------------------------ part 1: more posters in view

    private static void twoRows() throws Exception {
        String svc = src("ServiceActivity.java"), create = cut(svc, "protected void onCreate(Bundle b) {", "\n    }\n"), poster = cut(svc, "private View addPoster(", "\n    }\n");
        // the sums in dp, as the page adds them up: Compact 87, Normal 100, Large 117 of a screen 540 high. What stays the
        // same size at Large (V.still) is worked out as V does it.
        float top = 112, line = 14.5f, caption = 4 + line + 1 + line, card = 136;
        truth(svc.contains("TOP_H = 264, LINE_TOP_H = 112;") && create.contains("final float top = seeAll ? LINE_TOP_H : TOP_H;"), "See all has a shorter top of its own, a service's page keeps its own");
        for (int size : V.SIZES) {
            float s = size / 100f, screen = 540 / s, start = Math.min(top, top / s);
            for (boolean labels : new boolean[] {false, true}) {
                float pitch = card + 28 + (labels ? caption : 0), second = start + 20 + pitch;
                String at = "See all at " + size + (labels ? " with labels" : "") + ": ";
                truth(second + card <= screen, at + "two whole rows of posters");
                if (size <= 100) truth(second + card + (labels ? caption : 0) <= screen, at + "and their names");
                if (!labels) truth(start + 20 + 2 * pitch < screen, at + "and the top of a third");
            }
            // a service's page: its first row, the next one's title and the top of its posters
            float row = Math.min(264, 264 / s) + 33 + card, next = row + 8 + 8, posters = next + 16.4f + 17 + 3;
            truth(posters + 10 < screen, "a service's page at " + size + ": the next row's posters show");
        }
        // one line: the name and its details, without a logo and without FILM above it
        for (String v : new String[] {"kicker", "titleLogo"}) truth(create.contains("if (!seeAll) info.addView(" + v), "not on See all: " + v);
        truth(in(create, "oneLine = seeAll;", "titleText.setMaxLines(seeAll ? 1 : 2);", "if (seeAll) np.weight = 1;", "if (seeAll) meta.setSingleLine(true);",
                "if (seeAll) info.setOrientation(LinearLayout.HORIZONTAL);", "ip.leftMargin = ip.rightMargin = V.px(EDGE);"), "one line, and a long name gives way to its details");
        String show = cut(svc, "private void show(final int i) {", "\n    }\n");
        truth(show.contains("if (!oneLine) showLogo(i, it);") && !show.contains("loadLogo("), "nor is its logo asked for");
        // the name under a poster: only with labels always on
        truth(create.contains("LinearLayout.LayoutParams np = lpm(U.WRAP, U.WRAP, 0, seeAll ? 0 : 6, 0, 0);") && create.contains("seeAll ? lpm(U.WRAP, U.WRAP, 14, 0, 0, 0)"), "with the gap those sums use");
        truth(poster.contains("final boolean labels = U.prefs(this).getInt(U.P_POSTER_LABELS, 1) == 2;") && poster.contains("captionBox = labels ? buildPosterCaption(it) : null;"),
                "no name under the highlighted poster, it's at the top; labels always on stay");
        // the end of the list: the last rows that fit stay in view together
        int[] rows = {16, 180, 344, 508};
        equal(328, SeeAll.atTheEnd(rows, 672, 428), "two fit: the third rests at the top, and the highlight goes down to the last");
        equal(164, SeeAll.atTheEnd(rows, 672, 520), "three fit, at Compact");
        equal(328, SeeAll.atTheEnd(rows, 672, 344), "just whole");
        equal(492, SeeAll.atTheEnd(rows, 672, 343), "a hair too little: not cut off at the bottom");
        equal(492, SeeAll.atTheEnd(rows, 672, 100), "none fits whole: the last one at the top, as ever");
        equal(0, SeeAll.atTheEnd(new int[] {16, 180}, 344, 428), "a short list stays where it is");
        equal(0, SeeAll.atTheEnd(new int[] {16}, 180, 428), "one row too");
        truth(in(svc, "if (ended) target = Math.min(target, atTheEnd((ViewGroup) getChildAt(0)));"), "only with nothing more to come");
        truth(in(cut(svc, "private void more() {", "\n    }\n"), "if (pager != null) scroll.end(pager.done());", "!pager.due(focusAt)) return;"), "which every answer and every step looks at");
        // bright pictures: the shade Home gives its title, measured where this page has its text
        int w = Tone.SAMPLE_W, h = Tone.SAMPLE_H;
        int[] white = new int[w * h], black = new int[w * h], low = new int[w * h];
        for (int i = 0; i < white.length; i++) { white[i] = 0xFFFFFFFF; black[i] = 0xFF101010; low[i] = i / w > h * 0.55f ? 0xFFFFFFFF : 0xFF101010; }
        for (float to : new float[] {0f, 0.7f, 1f}) { // 0: a service's page; else how far See all's line runs
            equal(1f, to == 0f ? Tone.page(white, w, h) : Tone.line(white, w, h, to), "a white picture: the whole shade");
            equal(0f, to == 0f ? Tone.page(black, w, h) : Tone.line(black, w, h, to), "a dark one: as before");
            equal(0f, to == 0f ? Tone.page(low, w, h) : Tone.line(low, w, h, to), "white only behind the posters: as before");
            equal(0f, to == 0f ? Tone.page(null, w, h) : Tone.line(null, w, h, to), "no picture: nothing");
        }
        truth(Tone.LINE_TO * 540 >= 102 && Tone.LINE_FROM * 540 <= 70 && Tone.PAGE[3] * 540 >= 280, "measured down to the last line of the text");
        // See all's line runs as far as its words do: all of it reads, also when only its end is over something bright
        int[] right = new int[w * h];
        for (int i = 0; i < right.length; i++) right[i] = i % w >= w * 0.7f ? 0xFFFFFFFF : 0xFF101010;
        equal(1f, Tone.line(right, w, h, 0.95f), "bright under the end of a long name: the whole shade");
        equal(0f, Tone.line(right, w, h, 0.5f), "a short name doesn't get there: the picture stays as it is");
        for (int i = 0; i < right.length; i++) right[i] = i % w >= w * 0.66f && i % w < w * 0.71f ? 0xFFFFFFFF : 0xFF101010;
        equal(1f, Tone.line(right, w, h, 0.95f), "and with a moon halfway, behind one word: by the piece, not the whole line at once");
        for (int light = 0; light <= 255; light += 5) for (float to : new float[] {0.15f, 0.3f, 0.45f, 0.6f, 0.8f, 0.95f}) {
            int[] all = new int[w * h];
            Arrays.fill(all, 0xFF000000 | light * 0x010101);
            float need = Tone.line(all, w, h, to);
            for (float u = 0.05f; u <= to; u += 0.05f) for (float v = 0f; v <= 0.5f; v += 0.1f) {
                double under = over(0x0C / 255.0, need * Tone.lineShade(v) / 255.0, over(0x0C / 255.0, Shade.left(u), light / 255.0));
                truth((light(over(0xF3 / 255.0, 0.86, under)) + 0.05) / (light(under) + 0.05) >= 4.5, "the year and the score read at 4.5 to 1 on a picture of " + light + ", at " + u + ", " + v + " of a line to " + to);
            }
        }
        truth(Tone.line(white, w, h, 0.25f) < 0.75f, "a short name has the dark there already, so less is added");
        equal(0, Tone.lineShade(1f), "nothing left at its end");
        for (int i = 1; i <= 100; i++) truth(Tone.lineShade(i / 100f) <= Tone.lineShade((i - 1) / 100f) && Tone.lineShade((i - 1) / 100f) - Tone.lineShade(i / 100f) <= 6, "and no edge on the way there");
        int[] band = Tone.linePixels(96, 0x0A0C10);
        truth(band.length == 96 && band[0] == (Tone.LINE_SHADE << 24 | 0x0A0C10) && band[95] >>> 24 <= 1, "drawn from the top down");
        truth(svc.contains("seeAll ? U.flp(U.MATCH, V.dp(V.still(2 * (top - LINE_AIR))), Gravity.TOP)") && svc.contains("Tone.linePixels(LINE_PX, 0x0A0C10), 1, LINE_PX,"), "as wide as the screen, and even down to the line's end");
        truth(in(cut(svc, "private float lineEnd() {", "\n    }\n"), "Math.min(1f, (V.px(EDGE) + lineWide(meta.getText().toString())) / U.W)"), "measured as far as its words go");
        truth(in(show, "titleText.setTextSize(", "titleText.setText(it.title);", "String m = behindName(it);", "meta.setText(TextUtils.isEmpty(m) ? \"\" : m);") && !show.contains("it.meta()"), "a long name comes before its details (finishing_probe.py), measured once it's there");
        truth(in(cut(svc, "private void showBack(", "\n    }\n"), "final int turn = ++colourTurn;", "final float to = oneLine ? lineEnd() : 0f;", "U.ART.execute(() -> {", "HomeActivity.sample(bm);", "oneLine ? Tone.line(some, Tone.SAMPLE_W, Tone.SAMPLE_H, to) : Tone.page(some, Tone.SAMPLE_W, Tone.SAMPLE_H);", "showColour(c, dark, turn)"),
                "off the main thread, and an older picture's never lands");
        String colour = cut(svc, "private void showColour(", "\n    }\n");
        truth(in(colour, "if (turn != colourTurn || isDestroyed()) return;", "artColour = c;", "Motion.fade(textShade, dark, 700);",
                "for (ImageView icon : seeAllIcons) icon.setColorFilter(pageColour());", "kicker.setTextColor(pageColour());"), "See all's icon takes the picture's colour, with FILM above the title");
        truth(in(cut(svc, "private View addSeeAll(", "\n    }\n"), "icon.setColorFilter(pageColour());", "seeAllIcons.add(icon);"), "also one that comes in later");
        truth(in(create, "root.addView(shade,", "root.addView(textShade,", "root.addView(shelfScrim,", "root.addView(info, ip);"), "the shade is under the text");
    }

    // ------------------------------------------------------------------ part 3: a film's page shows the film

    /** One colour channel over another, 0 to 1, as the screen mixes them. */
    private static double over(double top, double alpha, double under) { return top * alpha + under * (1 - alpha); }

    private static double light(double c) { return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4); }

    /** How far text of {@code alpha} white stands out at (u, v) of the page, over a completely white picture. */
    private static double contrast(double textAlpha, double u, double v) {
        double panel = 0x1E / 255.0, white = over(1, Tone.FILM_ART, panel); // the panel at its lightest
        double behind = over(((Tone.FILM_RGB >> 8) & 0xFF) / 255.0, Tone.filmShade((float) u, (float) v), white);
        double text = over(((V.TEXT >> 8) & 0xFF) / 255.0, textAlpha, behind);
        return (light(text) + 0.05) / (light(behind) + 0.05);
    }

    private static void filmPage() throws Exception {
        String det = src("DetailsSheet.java"), build = cut(det, "DetailsSheet(Activity a, FrameLayout host, boolean useHomeBlur, Runnable onDismiss) {", "\n    }\n");
        // the text on the left, over a white picture: every size of the page, along its whole width and height
        truth(build.contains("V.panel(960 * 0.82f), V.panelTall(438)") && build.contains("titlePage.setPadding(V.dp(28), V.dp(22), V.dp(28), V.dp(20));"), "the page's size and margins these sums use");
        for (int size : V.SIZES) {
            V.scale = 2f * size / 100f;
            double wide = V.panel(960 * 0.82f, 1920), high = V.panelTall(438, 1080), left = V.dp(28);
            for (double y = V.dp(22); y < high * 0.55; y += V.dp(4)) {
                for (double x = left; x <= left + V.dp(DetailsSheet.TEXT_W); x += V.dp(6)) {
                    truth(contrast(0.78, x / wide, y / high) >= 4.5, "the story reads at " + size + ", " + (x / wide) + " across: " + contrast(0.78, x / wide, y / high));
                }
                truth(contrast(1, (left + V.dp(DetailsSheet.TITLE_W)) / wide, y / high) >= 4.5, "the end of a long name too, at " + size);
            }
            // and the rows at the bottom, across the page
            for (double x = left; x < wide - left; x += V.dp(6)) truth(contrast(0.55, x / wide, 1 - V.dp(20 + 119) / high) >= 4.5, "the smallest words under it, at " + size + ", " + (x / wide));
        }
        V.scale = 2f;
        truth(contrast(1, 0.9, 0.2) < 1.6 && Tone.filmShade(0.9f, 0.2f) < 0.1f && Tone.filmShade(0.9f, 0.45f) < 0.1f, "and on the right the picture itself is there, nearly as it is");
        int[] px = Tone.filmPixels(120, 68);
        truth(px.length == 120 * 68 && (px[0] >>> 24) > 230 && (px[119] >>> 24) < 20 && (px[67 * 120 + 119] >>> 24) > 235, "baked as calculated: dark left, light right, dark at the bottom");
        // one layer, over a faint one: they come up together
        truth(in(build, "homeArt.setAlpha(Finish.art(0.24f));", "card.addView(homeArt,", "card.addView(veil,", "film.setAlpha(0f);", "cardArt.setAlpha(Tone.FILM_ART);", "film.addView(cardArt,", "Tone.filmPixels(", "film.addView(side,", "card.addView(film,",
                "card.addView(rim,", "card.addView(titlePage,"), "the film's picture with its shade, between the faint one and the text");
        for (String t : new String[] {"metaText.setMaxWidth(V.dp(TEXT_W));", "titleText.setMaxWidth(V.dp(TITLE_W));", "info.addView(synopsis, lp(V.dp(TEXT_W + 12), U.WRAP, -6, 4, 0, 0));", "logoView.setMaxWidth(V.dp(340));", "info.addView(logoView, lp(U.WRAP, U.WRAP, 0, 11, 0, 5));"})
            truth(build.contains(t), "the text stays on the dark side: " + t);
        // no flash: Home's blurred picture is never bright, and the film before goes out before this one comes up
        String bind = cut(det, "private void bindTitle(final Nuvio.Item it) {", "\n    }\n"), art = cut(det, "private void filmArt(Bitmap bm) {", "\n    }\n");
        truth(in(bind, "Glass.latestBlurred();", "homeArt.setImageBitmap(blurred); homeArt.setAlpha(Finish.art(0.24f));", "filmArt(null);", "pictures(it, token);") && cut(det, "private void film(final String[] pictures, final int at, final int token) {", "\n    }\n").contains("else if (token == loadToken) filmArt(bm);") && !bind.contains("cardArt"), "Home's picture stays faint");
        truth(in(art, "art = bm;", "film.removeCallbacks(putArt);", "if (film.getAlpha() == 0f) {", "putArt.run();", "return;", "Motion.fade(film, 0f, 140);", "film.postDelayed(putArt, Motion.ms(act, 140));"), "first out, then in");
        truth(in(det, "cardArt.setImageBitmap(art);", "if (art != null && Finish.art(1f) > 0f) Motion.fade(film, 1f, 240);"), "Basalt stays stone, and no picture means none");
        truth(in(cut(det, "private void openWith(NavNode node) {", "\n    }\n"), "if (!open) {", "noFilm();", "Motion.open(overlay,") && in(det, "private void noFilm() {", "film.removeCallbacks(putArt);", "film.animate().cancel();", "film.setAlpha(0f);"), "opened again: not with the film of last time");
        truth(in(cut(det, "private void bindNode(NavNode node) {", "\n    }\n"), "if (node.isPerson()) {", "faintFilm();") && in(det, "private void faintFilm() {", "homeArt.setImageBitmap(art);", "homeArt.setAlpha(Finish.art(0.24f));", "filmArt(null);"), "a person's page, with text from side to side, keeps it faint");
        // and out of memory again (finishing_probe.py has the rest): once the page is off the screen, and behind a player
        truth(in(cut(det, "void dismiss() {", "\n    }\n"), "Motion.close(overlay, card, 180, () -> {", "if (!open) {", "host.removeView(overlay);", "letGo();", "onDismiss.run();"), "closed and gone");
        String home = src("HomeActivity.java");
        truth(in(cut(home, "private void releasePictures() {", "\n    }\n"), "picturesReleased = true;", "if (detailsSheet != null) detailsSheet.letGo();", "Img.clear();"), "when Home hands back its own");
        truth(in(cut(home, "private void restorePictures() {", "\n    }\n"), "picturesReleased = false;", "if (detailsSheet != null) detailsSheet.picturesBack();"), "and there again with Home's");
        // the score is in the line, the votes are gone
        Streaming.Details d = new Streaming.Details();
        d.year = "2025"; d.voteText = "\u2605 7.4"; d.ageRating = "PG-13"; d.runtimeText = "2h 11m"; d.genres = "Adventure, Drama";
        equal("2025  \u00b7  \u2605 7.4  \u00b7  PG-13  \u00b7  2h 11m  \u00b7  Adventure, Drama", DetailsSheet.factLine(d, null), "after the year, where it was while the page loads; a long line loses its genres first");
        equal("2025  \u00b7  \u2605 7.4  \u00b7  PG-13  \u00b7  2h 11m  \u00b7  Adventure", DetailsSheet.factLine(d, null, DetailsSheet.oneLess(d.genres)), "a genre that doesn't fit is left out whole");
        equal("2025  \u00b7  \u2605 7.4  \u00b7  PG-13  \u00b7  2h 11m", DetailsSheet.factLine(d, null, DetailsSheet.oneLess("Adventure")), "and the only one too, with the dot before it");
        truth(in(cut(det, "private final Runnable showFacts", "\n    };\n"), "line = factLine(facts, done);", "while (!fits(line, genres)) line = factLine(facts, done, genres = oneLess(genres));", "metaText.setText(line);"), "measured before it's shown, every minute again");
        truth(cut(det, "private boolean fits(", "\n    }\n").contains("return TextUtils.isEmpty(genres) || metaText.getPaint().measureText(line) <= metaText.getMaxWidth();"), "by the line's own width; with no genre left it has to do");
        truth(!det.contains("scoreBox") && !det.toLowerCase(java.util.Locale.ROOT).contains("votes"), "no box and no votes");
        // the buttons
        truth(build.contains("playBtn = pill(true, Icon.PLAY,") && build.contains("trailerBtn = pill(false, Icon.TRAILER,"), "Trailer has a drawing of its own");
        truth(file("launcher/src/com/vesper/home/Icon.java").contains("case TRAILER:"), "which is drawn");
        truth(in(build, "saveBtn = pill(false, Icon.CHECK,", "saveTick = saveBtn.getChildAt(0);", "saveTick.setVisibility(View.GONE);"), "Saved has the drawn tick");
        truth(in(cut(det, "private void showSaveState(", "\n    }\n"), "saveBtnText.setText(Watchlist.saveLabel(s));", "saveTick.setVisibility(s == Watchlist.State.SAVED ? View.VISIBLE : View.GONE);"), "only when it is saved");
        for (String l : new String[] {"res/values", "translations/values-nl", "translations/values-fr", "translations/values-de", "translations/values-it", "translations/values-es", "translations/values-pt", "translations/values-pl"}) {
            String xml = file("launcher/" + l + "/strings.xml");
            truth(!cut(xml, "<string name=\"wl_saved\">", "</string>").contains("\u2713"), "no typed tick next to it: " + l);
        }
        String pill = cut(det, "private LinearLayout pill(", "\n    }\n");
        truth(count(pill, "p.setBackground(grounded(") == count(pill, "p.setBackground(") && count(pill, "p.setBackground(") == 3 && det.contains("V.shape(0xBE101420, 17, 0), over}"), "each button has its own ground, so it reads on the bright side too");
        double bright = over(1, Tone.FILM_ART, 0x1E / 255.0), ground = over(over(0x14 / 255.0, 0xBE / 255.0, bright), 1 - 0x16 / 255.0, 1);
        truth((light(over(0.96, 0.80, ground)) + 0.05) / (light(ground) + 0.05) >= 4.5, "its label over a white picture with no shade at all");
        // the line until the rest is known, and without internet: whole genres there too
        Nuvio.Item saved = new Nuvio.Item();
        saved.year = "2024"; saved.rating = "\u2605 7.1"; saved.genre = "Science Fiction, Adventure, Mystery";
        equal("2024  \u00b7  \u2605 7.1  \u00b7  Science Fiction, Adventure", DetailsSheet.known(saved, DetailsSheet.oneLess(saved.genre)), "one less");
        equal("2024  \u00b7  \u2605 7.1", DetailsSheet.known(saved, ""), "none");
        equal("", DetailsSheet.known(new Nuvio.Item(), null), "nothing known");
        truth(in(cut(det, "private void bindTitle(", "\n    }\n"), "known(it, genres);", "while (!fits(known, genres)) known = known(it, genres = oneLess(genres));", "metaText.setText(known);") && count(det, "metaText.setText(") == 2, "it fits before it's shown");
        // more, at the end of a description that is cut off
        equal("The night the maps no", DetailsSheet.whole("The night the maps no longer agree", 0, 23), "no half words");
        equal("The night the maps no", DetailsSheet.whole("The night the maps no longer agree", 0, 21), "right after a word");
        equal("Alone", DetailsSheet.whole("Alone, at sea, in the dark", 0, 8), "no loose comma");
        equal("Alone, at sea", DetailsSheet.whole("Alone, at sea, in the dark", 0, 14), "nor at its end");
        equal("He said \u201cno\u201d", DetailsSheet.whole("He said \u201cno\u201d to all of it", 0, 14), "a closing quote stays");
        equal("Short.", DetailsSheet.whole("Short.", 0, 6), "all of it");
        equal("Donaudampf", DetailsSheet.whole("Donaudampfschifffahrt", 0, 10), "one long word: cut anywhere");
        // never further back than its last line, and without spaces to look for: where it's full
        equal("2024 \u6d77\u8fba\u306e\u753a\u3067\u5144\u5f1f", DetailsSheet.whole("2024 \u6d77\u8fba\u306e\u753a\u3067\u5144\u5f1f\u304c\u8239\u3092\u51fa\u3059", 7, 12), "a Japanese story that starts with a year keeps its lines");
        equal("\u6d77\u8fba \u306e\u753a\u3067\u5144", DetailsSheet.whole("\u6d77\u8fba \u306e\u753a\u3067\u5144\u5f1f\u304c", 0, 7), "also with a space in its last line");
        equal("\u6d77\u8fba\u306e", DetailsSheet.whole("\u6d77\u8fba\u306eBatman\u3068", 0, 6), "but no half name in it");
        equal("\u304b\u3099", DetailsSheet.whole("\u304b\u3099Batman\u3068", 0, 6), "a sign keeps its mark (Codex, 29 December)");
        equal("\u51ac\u306e\u304b\u3099", DetailsSheet.whole("\u51ac\u306e\u304b\u3099, Batman\u3068", 0, 5), "also at the very end, with the comma gone");
        equal("\u30b9\u30fc\u30d1\u30fc", DetailsSheet.whole("\u30b9\u30fc\u30d1\u30fcBatman\u3068", 0, 8), "and its long sound");
        equal("\u51ac\ud842\udfb7", DetailsSheet.whole("\u51ac\ud842\udfb7Batman\u3068", 0, 6), "a rare sign of two halves stays whole");
        equal("One two Donaudampf", DetailsSheet.whole("One two Donaudampfschifffahrt", 8, 18), "one long word on the last line: the lines above stay");
        equal("One two.", DetailsSheet.flat(" One\n\n two. \r\n"), "a story in one piece");
        truth(in(bind, "fullSynopsis = it.desc == null ? \"\" : it.desc;", ": flat(it.desc));") && in(det, "fullSynopsis = d.overview;", "synopsis.setText(flat(d.overview));") && in(det, ": flat(pd.biography);", "pd.biography.trim();", "personBio.setText(bio);"), "a film's and a person's; opened, they keep their paragraphs");
        String more = cut(det, "private static void sayMore(", "\n    }\n"), expand = cut(det, "private void updateExpandableFocus(", "\n    }\n");
        truth(in(more, "lay.getLineStart(lay.getLineCount() - 1);", "- tv.getPaint().measureText(more)", "breakText(text, from, text.length(), true, room, null);", "whole(text, from, from + n) + more"), "in the last line, with room for the word");
        truth(in(expand, "if (truncated && !said && lay != null) sayMore(tv, lay);", "tv.setFocusable(truncated);"), "only when it's cut off, and then OK opens it");
        for (String t : new String[] {"synopsis", "personBio"}) truth(build.contains(t + ".setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);"), "the lines above stay as they are: " + t);
    }

    // ------------------------------------------------------------------ part 4: Search says which film it is

    private static void searchStrip() throws Exception {
        String sea = src("SearchSheet.java"), build = cut(sea, "SearchSheet(Activity a, FrameLayout host, Callbacks cb) {", "\n    }\n"), show = cut(sea, "private void renderTmdbResults(", "\n    }\n");
        Nuvio.Item it = new Nuvio.Item();
        it.type = "movie"; it.title = "The Keeper of Harbour Lights"; it.year = "2025"; it.rating = "\u2605 7.9"; it.genre = "Drama, Mystery";
        equal("Film  \u00b7  2025  \u00b7  \u2605 7.9  \u00b7  Drama, Mystery", SearchSheet.facts(it), "the line of a film");
        it.type = "series"; it.rating = null; it.genre = ""; it.year = null;
        equal("Series", SearchSheet.facts(it), "and of a series nothing more is known of");
        // the rows: 331 dp under the bar (325 at Large), the strip takes 84 of them
        int high = 325 - SearchSheet.ABOUT_DP, apps = 72, films = apps + 170, people = films + 10 + 136;
        equal(0, SearchSheet.rowTo(0, 68, 0, high), "the apps: nowhere to go");
        equal(films - high, SearchSheet.rowTo(apps, films, 0, high), "the films: as little as shows them whole, names and all");
        equal(people - high, SearchSheet.rowTo(films + 10, people, 0, high), "the people: the same");
        equal(apps, SearchSheet.rowTo(apps, films, people - high, high), "back up: with their heading");
        equal(0, SearchSheet.rowTo(0, 68, people - high, high), "and all the way");
        equal(0, SearchSheet.rowTo(2, 171, 0, high), "films without apps: nothing moves");
        equal(300, SearchSheet.rowTo(300, 700, 0, high), "a row that's higher than the room: its top");
        truth(170 <= high && films - high <= 2, "a row of films fits whole over the strip at Large, with apps above it too");
        truth(build.contains("content.addView(div, lp(U.MATCH, Math.max(1, V.dp(1)), 0, 12, 0, 6));") && build.contains("results.addView(appsSec, lp(U.MATCH, U.WRAP, 0, 0, 0, 4));"), "the gaps that make that fit");
        truth(build.contains("results.setPadding(0, V.dp(2), 0, 0);") && build.contains("results.addView(titlesSec, lp(U.MATCH, U.WRAP, 0, 0, 0, 0));") && build.contains("results.addView(peopleSec, lp(U.MATCH, U.WRAP, 0, 10, 0, 0));"), "nothing under the last row, so Down there moves nothing");
        truth(in(build, "return rowTo(sec.getTop() - rows.getPaddingTop(), sec.getBottom(), getScrollY(), getHeight()) - getScrollY();"), "worked out for the row the highlight is in");
        // one height while there are films; what a film says, an app or a person doesn't
        truth(build.contains("under.addView(about, U.flp(U.MATCH, V.dp(ABOUT_DP), Gravity.BOTTOM));") && !sea.contains("about.addView(aboutStory, lp(V.dp(620), U.WRAP, 0, 3, 0, 0));\n        about.setMin"), "always this high");
        truth(in(cut(sea, "private void aboutRoom(boolean films) {", "\n    }\n"), "about(null);", "about.setVisibility(films ? View.VISIBLE : View.GONE);", "p.bottomMargin = films ? V.dp(ABOUT_DP) : 0;", "found.setLayoutParams(p);"), "the rows end above it");
        truth(in(show, "if (!res.titles.isEmpty()) {", "aboutRoom(true);", "about(has ? it : null);", "if (!res.people.isEmpty()) {") && count(show, "about(") == 1 && count(sea, "aboutRoom(true)") == 1, "only films and series fill it");
        truth(in(cut(sea, "private void performSearch() {", "\n    }\n"), "titlesSec.setVisibility(View.GONE);", "aboutRoom(false);", "if (q.length() < 2) {"), "a new search starts without");
        truth(build.contains("aboutStory.setMaxLines(2);") && in(cut(sea, "private void about(Nuvio.Item it) {", "\n    }\n"), "aboutName.setText(name);", "it.desc == null"), "the name and two lines of story, from the answer itself");
        truth(in(cut(sea, "private void about(Nuvio.Item it) {", "\n    }\n"), "aboutName.setTextSize(TypedValue.COMPLEX_UNIT_PX, V.dpf(16));", "measureText(name) > found.getWidth();", "if (two) aboutName.setTextSize(TypedValue.COMPLEX_UNIT_PX, V.dpf(ABOUT_TWO_SP));", "aboutName.setMaxLines(two ? 2 : 1);", "aboutStory.setMaxLines(two ? 1 : 2);") && !build.contains("aboutName.setSingleLine("), "a name too long for one line is whole on two, and the story gives one up");
        truth(1 + 9 + 2 * SearchSheet.ABOUT_TWO_SP * 1.37 * 0.92 + 2 + 11 * 1.37 + 3 + 11 * 1.37 <= SearchSheet.ABOUT_DP && SearchSheet.ABOUT_TWO_SP > 11, "in the same strip, and still easy to read");
        truth(!cut(sea, "private void about(Nuvio.Item it) {", "\n    }\n").contains("Streaming."), "nothing is asked for it");
        truth(cut(sea, "private void about(Nuvio.Item it) {", "\n    }\n").contains(": DetailsSheet.flat(it.desc));"), "its two lines of story without a paragraph's empty one");
        truth(!show.contains("V.marquee("), "the name is whole in the strip, so the small one under the poster stands still");
        // actors and directors under the strip: the strip says so while they're out of sight (finishing_probe.py)
        truth(films + 10 + 12 > high && films + 10 + 12 > 331 - SearchSheet.ABOUT_DP, "with apps and films over them not even their heading shows, at any size");
        truth(in(build, "facts.addView(aboutLine, new LinearLayout.LayoutParams(0, U.WRAP, 1f));", "peopleCue = V.text(a, \"\\u2193  \" + Tr.s(R.string.sr_people),", "facts.addView(peopleCue,", "about.addView(facts, lp(U.MATCH, U.WRAP, 0, 2, 0, 0));", "about.addView(aboutStory,"), "in the words of their heading, at the end of the line of facts: the strip stays as high");
        truth(in(build, "found.setOnScrollChangeListener((v, x, y, wasX, wasY) -> peopleBelow());", "results.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> peopleBelow());"), "looked at with every answer and every step");
        truth(in(build, "v.setClipBounds(new android.graphics.Rect(", "-V.dp(26), -V.dp(6), r - l + V.dp(26), b - t + (aboutShows() ? 0 : V.dp(18))"), "no row runs through the strip or through the bar");
        // the code for your phone needs the whole panel
        truth(in(cut(sea, "private void codeShow() {", "\n    }\n"), "found.setAlpha(0f);", "about.setAlpha(0f);") && in(cut(sea, "private boolean codeAway() {", "\n    }\n"), "found.setAlpha(1f);", "about.setAlpha(1f);"), "away with the results while the code shows, and back");
        // it all fits in that height: the name, the line and two lines of story, at Manrope's 1.37 a line
        truth(1 + 9 + 16 * 1.37 + 2 + 11 * 1.37 + 3 + 2 * 11 * 1.37 <= SearchSheet.ABOUT_DP, "two lines of story fit");
    }

    // ------------------------------------------------------------------ part 7: All apps starts with the apps

    private static void appsFirst() throws Exception {
        String all = src("AllAppsActivity.java"), build = cut(all, "private void build(List<Apps.App> apps, String refocusKey) {", "\n    }\n"), strip = cut(all, "private boolean rebuildDockStrip(", "\n    }\n");
        truth(in(build, "list.addView(hdr);", "dockApps = resolveDockApps(apps);", "for (int c = 0; c < cats.length; c++) {", "View t = tile(appItem, w, ht, pad);", "if (!dockApps.isEmpty()) {", "list.addView(strip, stp);", "V.unclip(list);"),
                "the groups first, then the dock's order; which apps are in the dock is known before the tiles are made (their dot)");
        truth(count(build, "list.addView(") == 4 && count(build, "list.addView(strip, stp);") == 1, "the header, a heading and its group, the dock's order: nothing else");
        // the focus: on the chip it was on, else on the app it was on, else on the first app
        truth(in(build, "dockFocused = rebuildDockStrip(onDock ? refocusPkg : null);", "int at = dockFocused ? -1 : focusAt(tilePkgs, onDock ? null : refocusPkg);", "target.post(target::requestFocus);"), "the focus is worked out when both are there");
        equal(0, AllAppsActivity.focusAt(java.util.Arrays.asList("a", "b", "c"), null), "the page opens on the first app");
        equal(2, AllAppsActivity.focusAt(java.util.Arrays.asList("a", "b", "c"), "c"), "after adding one to the dock: still on it");
        // on a chip the page goes to its end, where the whole box is
        truth(strip.contains("if (has && scroll != null) scroll.post(() -> Motion.scrollTo(scroll, list.getHeight() - scroll.getHeight()));") && !strip.contains("Motion.scrollTo(scroll, 0)"), "a chip in focus shows the whole box, at the end of the page");
        String to = cut(src("Motion.java"), "static void scrollTo(", "\n    }\n");
        truth(!to.isEmpty(), "Motion's own scroll");
        // Down from the last app: nothing keeps it (only Left and Right are stopped at the ends of a row)
        String keys = cut(build, "t.setOnKeyListener((v, code, ev) -> {", "});");
        truth(!keys.contains("KEYCODE_DPAD_DOWN") && in(keys, "if (v == movingTile) return moveKey(group, at, code, ev);", "KEYCODE_DPAD_LEFT", "KEYCODE_DPAD_RIGHT"), "Down goes on to the dock's order");
    }

    // ------------------------------------------------------------------ part 2: Continue watching, whole titles and a clear bar

    /** Fifteen names, and how wide each of their words is in our font at 700, in thousandths of its size (measured on the Mac). */
    private static final Object[][] NAMES = {
            {"The Marvelous Mrs. Maisel", 1834, 5031, 2079, 3136}, {"Guardians of the Galaxy Vol. 3", 4963, 996, 1661, 3278, 1782, 581},
            {"The Handmaid's Tale", 1834, 5626, 1995}, {"Only Murders in the Building", 2214, 4009, 906, 1661, 3956},
            {"A Knight of the Seven Kingdoms", 671, 3228, 996, 1661, 2985, 4844}, {"House of the Dragon", 3109, 996, 1661, 3523},
            {"Avatar: The Last Airbender", 3481, 1834, 2084, 4789}, {"Star Trek: Strange New Worlds", 2066, 2428, 3897, 2102, 3372},
            {"What We Do in the Shadows", 2610, 1518, 1318, 906, 1661, 4398}, {"Indiana Jones and the Dial of Destiny", 3572, 2880, 1810, 1661, 1837, 996, 3722},
            {"The Lord of the Rings: The Rings of Power", 1834, 2157, 996, 1661, 3066, 1834, 2723, 996, 3012}, {"Everything Everywhere All at Once", 5282, 5683, 1231, 1009, 2529},
            {"The Hunger Games: The Ballad of Songbirds & Snakes", 1834, 3590, 3685, 1834, 2961, 996, 4961, 668, 3531},
            {"Mission: Impossible - The Final Reckoning", 4085, 5263, 420, 1834, 2286, 5131}, {"Harry Potter and the Deathly Hallows: Part 2", 2639, 3056, 1810, 1661, 3767, 4123, 2034, 595}};
    private static final int SPACE = 260;

    /** On how many lines a name comes, filled one by one; at {@code px} a letter's size. */
    private static int lines(Object[] name, float px, int width) {
        int n = 1;
        float at = 0;
        for (int i = 1; i < name.length; i++) {
            float w = (Integer) name[i] * px / 1000f;
            if (at > 0 && at + SPACE * px / 1000f + w > width) { n++; at = w; } else at += (at > 0 ? SPACE * px / 1000f : 0) + w;
        }
        return n;
    }

    private static void cardTitles() throws Exception {
        String home = src("HomeActivity.java"), fill = cut(home, "private void fillContinue() {", "\n    }\n"), two = cut(home, "private static boolean twoLines(", "\n    }\n");
        float scale = V.scale;
        for (int size : V.SIZES) {
            V.scale = V.base * size / 100f;
            int width = HomeActivity.cwW() - V.dp(6 + 66 + 10 + 12), whole = 0;
            for (Object[] n : NAMES) {
                float all = 0, word = 0;
                for (int i = 1; i < n.length; i++) { all += (Integer) n[i] + (i > 1 ? SPACE : 0); word = Math.max(word, (Integer) n[i]); }
                float px = V.dpf(12) / 1000f;
                boolean splits = HomeActivity.splits(all * px, word * px, width);
                truth(splits || all * px <= width, n[0] + ": one line only where it fits, at " + size);
                if (lines(n, V.dpf(splits ? HomeActivity.TWO_SP : 12), width) <= 2) whole++;
            }
            truth(whole >= 10, "ten of these fifteen are whole without selecting them, at " + size + ": " + whole);
            // the bar: 1% is a dot, 99% not quite the end, and it never leaves its track
            int wide = V.dp(66 - 2 * 6), high = V.dp(3);
            equal(high, HomeActivity.barFill(0.01f, wide, high), "1%: its round end, whole, at " + size);
            truth(HomeActivity.barFill(0.99f, wide, high) >= wide - 2 && HomeActivity.barFill(0.99f, wide, high) < wide, "99%: nearly the end, at " + size);
            equal(wide, HomeActivity.barFill(1f, wide, high), "all of it, at " + size);
            equal(Math.round(wide / 2f), HomeActivity.barFill(0.5f, wide, high), "half, at " + size);
        }
        V.scale = scale;
        truth(!HomeActivity.splits(100, 60, 100) && HomeActivity.splits(101, 60, 100) && !HomeActivity.splits(150, 101, 100), "two lines only when it's too long for one, and never with a word broken in the middle");
        // as high as the card allows (54), also in Classic at Large, where only the words grow
        for (float words : new float[] {1f, 1.17f}) {
            double high = HomeActivity.TWO_SP * words * 1.366 * (1 + HomeActivity.TWO_LINE) + 1 + V.SMALL * words * 1.366;
            truth(high <= 52, "two lines and the episode fit in the card: " + high);
        }
        truth(HomeActivity.TWO_LINE * 1.366 >= 1.1, "and the lines don't touch");
        truth(fill.contains("LinearLayout p = V.pill(this, 54, 6, 12);") && fill.contains("final int cardWidth = cwW();"), "the card doesn't grow");
        truth(in(two, "if (!splits(", "V.ellipsize(t);", "return false;", "V.dpf(V.row(TWO_SP))", "t.setLineSpacing(0, TWO_LINE);", "BREAK_STRATEGY_SIMPLE", "t.setMaxLines(2);", "t.setEllipsize(TextUtils.TruncateAt.END);", "return true;"), "on two lines, the end cut off with \"\u2026\"");
        truth(in(fill, "final boolean two = twoLines(t, tw);", "tx.addView(s, lp(tw, U.WRAP, 0, two ? 1 : 3, 0, 0));", "if (!two) V.marquee(t, has);", "V.marquee(s, has);"), "one line still passes by; two can't, and the episode line is as it was");
        truth(fill.contains("String sub = !TextUtils.isEmpty(it.episode) ? it.episode : remainingLine(it);"), "with the episode's name");
        // the bar inside the picture, with room around it; the fill's width set, not stretched
        truth(in(fill, "int wide = V.dp(66 - 2 * 6), high = V.dp(3);", "V.shape(0x73FFFFFF, 1.5f, 0)", "V.shape(V.cinemaAccent(), 1.5f, 0)", "new FrameLayout.LayoutParams(barFill(it.progress(), wide, high), U.MATCH)", "Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL", "bp.bottomMargin = V.dp(4);") && !fill.contains("setScaleX(it.progress())"), "round ends, inside the picture's own corners");
        // its corners: 10 round, and the bar's ends 6 in and 4 up stay inside them
        for (double x = 6; x < 10; x += 0.5) truth(Math.hypot(10 - x, 10 - 4) <= 10, "the corner doesn't cut the bar at " + x);
    }

    // ------------------------------------------------------------------ part 8: a poster without a picture

    private static double lum(int c) {
        double l = 0;
        double[] part = {0.2126, 0.7152, 0.0722};
        for (int i = 0; i < 3; i++) {
            double v = (c >> 16 - 8 * i & 0xFF) / 255.0;
            l += part[i] * (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
        }
        return l;
    }

    private static void covers() throws Exception {
        String cover = src("Cover.java"), home = src("HomeActivity.java"), service = src("ServiceActivity.java"), search = src("SearchSheet.java"), det = src("DetailsSheet.java");
        // the look comes from the name: the same every time, and a row of them isn't stamped
        java.util.Set<Integer> colours = new java.util.HashSet<>(), places = new java.util.HashSet<>(), looks = new java.util.HashSet<>();
        for (Object[] n : NAMES) {
            String t = (String) n[0];
            equal(Cover.light(t), Cover.light(" " + t.toUpperCase(java.util.Locale.ROOT) + " "), "the same colour for the same name: " + t);
            equal(Cover.place(t), Cover.place(t), "and the same place");
            colours.add(Cover.light(t));
            places.add(Cover.place(t));
            looks.add(Cover.light(t) ^ Cover.place(t));
        }
        truth(colours.size() >= 7, "fifteen names, many colours: " + colours.size());
        equal(Cover.PLACES, places.size(), "each way to set the words is used");
        truth(looks.size() >= 9, "and few look alike: " + looks.size());
        truth(Cover.light("") != 0 && Cover.place("") >= 0, "no name at all: a colour all the same");
        for (int light : Cover.LIGHT) {
            truth(1.05 / (lum(light) + 0.05) >= 7, "dark enough for white words: " + Integer.toHexString(light));
            truth(lum(Cover.ground(light)) < lum(light) / 2 && Cover.ground(light) >>> 24 == 0xFF, "and darker away from the light: " + Integer.toHexString(Cover.ground(light)));
        }
        // the name: as large as fits, never under the smallest that reads from the couch, unless one word is too long
        float scale = V.scale;
        for (int size : V.SIZES) {
            V.scale = V.base * size / 100f;
            for (int[] box : new int[][] {{68, 100}, {56, 74}, {72, 104}, {104, 156}, {112, 63}}) {
                int w = V.dp(box[0]), h = V.dp(box[1]), pad = Math.max(V.dp(5), Math.min(V.dp(9), Math.round(w * 0.11f))), wide = w - 2 * pad, whole = 0;
                float high = h - pad - Math.max(pad, V.dp(9)) - V.dpf(V.SMALL) * 1.366f - V.dp(1), big = Math.min(V.dpf(20), h > w ? w * 0.21f : h * 0.27f);
                for (Object[] n : NAMES) {
                    float[] words = new float[n.length - 1], gaps = new float[n.length - 1];
                    Arrays.fill(gaps, SPACE / 1000f);
                    float longest = 0;
                    for (int i = 0; i < words.length; i++) { words[i] = (Integer) n[i + 1] / 1000f; longest = Math.max(longest, words[i]); }
                    float px = Cover.size(words, gaps, big, V.dpf(V.SMALL), V.dpf(Cover.LEAST), wide, high);
                    truth(px >= V.dpf(V.SMALL) - 0.01f || longest * V.dpf(V.SMALL) > wide, n[0] + " isn't too small to read, at " + size);
                    truth(longest * px * V.narrower(longest * px, wide) <= wide, n[0] + ": no word broken in the middle, on " + box[0] + " at " + size);
                    int room = Cover.room(px, high);
                    if (Cover.lines(words, gaps, px, wide) > room) { // then the year goes
                        float more = h - pad - Math.max(pad, V.dp(9));
                        px = Cover.size(words, gaps, big, V.dpf(V.SMALL), V.dpf(Cover.LEAST), wide, more);
                        room = Cover.room(px, more);
                        truth(room * Cover.LINE * px + (Cover.FONT_LINE - Cover.LINE) * px <= more + 0.5f, n[0] + ": nor without the year");
                    } else {
                    truth(room * Cover.LINE * px + (Cover.FONT_LINE - Cover.LINE) * px <= high + 0.5f, n[0] + ": the lines stay in the cover");
                    }
                    if (Cover.lines(words, gaps, px, wide) <= room) whole++;
                }
                truth(whole >= (box[0] == 104 ? 15 : box[0] == 56 ? 10 : 14), "nearly every name is whole, on " + box[0] + "x" + box[1] + " at " + size + ": " + whole);
            }
            float[] dune = {1f, 1f}, gap = {0.26f, 0f};
            equal(V.dpf(14), Cover.size(dune, gap, V.dpf(14), V.dpf(V.SMALL), V.dpf(Cover.LEAST), V.dp(60), V.dpf(80)), "a short name is large");
        }
        V.scale = scale;
        truth(in(cover, "if (when != null && lines(words, gaps, px, wide) > room(px, high)) {", "when = null;", "whenH = 0;", "high = h - pad - below;", "px = size("), "a long name on a small card goes before the year");
        truth(!cover.contains("STROKE") && !cover.contains("drawLine") && !cover.contains("accent") && count(cover, "c.draw") == 1, "no dash and no outline");
        String draw = cut(cover, "@Override public void draw(Canvas c) {", "\n    }\n");
        truth(!draw.contains("new ") && !draw.contains("obtain(") && !draw.contains("measureText"), "nothing is made while drawing");
        truth(!cut(cover, "private Cover(", "\n    }\n").contains("StaticLayout"), "and nothing laid out for a card that has a picture");
        truth(cut(home, "private static boolean twoLines(", "\n    }\n").contains("for (String p : Cover.parts(t.getText().toString())) word ="), "a title without spaces goes on two lines too (finishing_probe.py has the rest)");
        // when: no picture, or it couldn't be had; never while it loads, nor for one Home let go of
        truth(in(cut(cover, "static void answer(ImageView iv, Bitmap b) {", "\n    }\n"), "if (b != null) iv.setImageBitmap(b);", "if (b == null) {", "c.setBounds(0, 0, there ? iv.getWidth() : c.w, there ? iv.getHeight() : c.h);", "iv.addOnLayoutChangeListener(c);", "iv.setBackground(b == null ? c : null);", "v.setVisibility(b == null ? View.GONE : View.VISIBLE);"), "a picture that comes later takes the cover's place");
        truth(in(cut(home, "private void loadHeroLogo(", "\n    }\n"), "heroLogoUrl = url;", "LogoFit.name("), "Home remembers the logo it asked for: left before it's there, it's asked for again");
        truth(in(src("SettingsActivity.java"), "float x = on ? U.f(20) : 0;", "knob.animate().cancel();", "if (knob.isLaidOut() && !Motion.reduced(this))"), "a switch pressed twice quickly ends on the right side");
        String ask = cut(home, "private void askArt(final ImageView iv, String uri, int reqW) {", "\n    }\n"), let = cut(home, "private boolean picturesAway() {", "private void restorePictures() {");
        truth(in(ask, "if (gen != pictureGen || picturesAway()) return;", "if (b == null) artFailed.put(iv, Boolean.TRUE);", "Cover.answer(iv, b);", "if (b != null && later[0]) fadeIn(iv);"), "Home: only the answer decides, and not while its pictures are away: one that failed just then is asked for again, or its card stays empty");
        truth(in(ask, "loadArt(iv, (String) want[2], reqW);", "return;", "Cover.answer(iv, b);"), "the poster is tried first");
        truth(!let.contains("Cover") && count(home, "Cover.answer(") == 3 && count(home, "Cover.ready(") == 1, "nowhere else on Home");
        String card = cut(home, "private FrameLayout makeTitleCard(", "\n    }\n");
        truth(in(card, "Cover.ready(iv, tw, th, it.title, it.year, lblMode == 0 ? new View[0] : new View[] {scrim, name});", "if (!TextUtils.isEmpty(art[0])) loadArt(", "else Cover.answer(iv, null);"), "Home's cards, with Poster labels off too; the label goes while the cover says it");
        truth(in(cut(service, "private View posterCard(", "\n    }\n"), "Cover.ready(iv, w, h, it.title, it.year);", "b -> { Cover.answer(iv, b); t.setVisibility(View.GONE); }"), "the service pages");
        truth(in(cut(service, "private void gridPictures(int focusRow) {", "\n    }\n"), "if (!p.on) return;", "Cover.answer(p.iv, b);", "p.name.setVisibility(View.GONE);", "p.iv.setImageDrawable(null);", "if (!Cover.up(p.iv)) p.name.setVisibility(View.VISIBLE);"), "See all and folders: one let go of keeps no name over its cover");
        truth(in(cut(search, "private void renderTmdbResults(", "\n    }\n"), "Cover.ready(iv, pw, ph, it.title, it.year);", "Img.load(act, posterOf(it), pw, bm -> {", "if (token != searchToken) return;", "Cover.answer(iv, bm);", "fb.setVisibility(View.GONE);"), "Search");
        truth(in(cut(det, "private FrameLayout posterTile(", "\n    }\n"), "Cover.ready(iv, pw, ph, rec.title, rec.year);", "if (token != loadToken) return;", "Cover.answer(iv, bm);", "fb.setVisibility(View.GONE);"), "a film's page");
        truth(in(cut(src("Img.java"), "static void load(Context c, String uri, int reqW, int prio, Object owner, Object target, boolean download, Cb cb) {", "\n    }\n"), "if (TextUtils.isEmpty(uri)) { cb.done(null); return; }"), "no picture at all is answered at once");
    }

    // ------------------------------------------------------------------ part 10: the TV guide belongs to the rest

    /** A method or class however deep it stands, from its first line to the brace that closes it. */
    private static String member(String src, String head) {
        truth(count(src, head) == 1, "still there, once: " + head);
        int from = src.indexOf(head), at = src.indexOf('{', from), deep = 0;
        do {
            char c = src.charAt(at++);
            if (c == '{') deep++;
            else if (c == '}') deep--;
        } while (deep > 0);
        return src.substring(from, at);
    }

    /** {@code top} (with its own see-through) over {@code under}. */
    private static int over(int top, int under) {
        int c = 0;
        double a = (top >>> 24) / 255.0;
        for (int s = 16; s >= 0; s -= 8) c = c << 8 | (int) Math.round((top >> s & 0xFF) * a + (under >> s & 0xFF) * (1 - a));
        return c;
    }

    private static double contrast(int words, int ground) {
        double a = lum(over(words, ground)) + 0.05, b = lum(ground) + 0.05;
        return Math.max(a, b) / Math.min(a, b);
    }

    private static void tvGuide() throws Exception {
        String g = src("GuideActivity.java"), draw = member(member(g, "final class Grid extends View {"), "protected void onDraw(Canvas cv) {"), icon = src("Icon.java");
        // an hour that would touch the time of now isn't written, one beside it is
        for (long at : new long[] {0, 1, 14000, 29999, 30000, 30001, 59000, 59999}) { // the clock at the top and the time on the line: the same minute
            long next = at + GuideActivity.nextTick(at);
            truth(next > at && next - at <= 30000 && (at < 30000 || next == 60000), "every half minute at most, and on the minute itself: " + at + " -> " + next);
        }
        truth(src("GuideActivity.java").contains("U.MAIN.postDelayed(this, nextTick(System.currentTimeMillis()));"), "the guide keeps to it");
        truth(GuideActivity.touches(100, 130, 110, 140, 5) && GuideActivity.touches(100, 130, 134, 160, 5) && GuideActivity.touches(170, 200, 134, 166, 5) && GuideActivity.touches(90, 180, 110, 140, 5), "over it, just before it, just after it, around it");
        equal(10f, GuideActivity.NOW_ROOM, "room between the red time and the hour beside it");
        truth(!GuideActivity.touches(100, 130, 135, 160, 5) && !GuideActivity.touches(171, 200, 134, 166, 5), "with the gap between them: both");
        for (int size : V.SIZES) {
            V.scale = V.base * size / 100f;
            float min = V.dpf(4.2f), hour = V.dpf(29), half = hour / 2 + V.dpf(6);
            for (int m = 0; m < 30; m++) {
                float now = m * min;
                int seen = 0;
                for (int k = 0; k <= 5; k++) {
                    float from = k * 30 * min + V.dpf(6);
                    if (GuideActivity.touches(from, from + hour, now - half, now + half, V.dpf(GuideActivity.NOW_ROOM))) continue;
                    seen++;
                    truth(from + hour <= now - half - V.dpf(10) || from >= now + half + V.dpf(10), "minute " + m + ": clear of the time of now");
                }
                truth(seen >= 4 && seen <= 6, "and only what's near it goes: " + seen + " of 6 at minute " + m);
            }
        }
        V.scale = V.base;
        truth(in(draw, "if (n / 60 != minute) {", "time = fmt(n);", "if (!nowShown || !touches(x + V.dpf(6), x + V.dpf(6) + small.measureText(hour), nx - half, nx + half, V.dpf(NOW_ROOM)))", "cv.drawText(hour,"), "the hours ask it");
        truth(in(draw, "fill.setColor(NOW);", "cv.drawRoundRect(r, V.dpf(8.25f), V.dpf(8.25f), fill);", "small.setColor(0xFFFFFFFF);", "cv.drawText(time,"), "the time stands on the red line");
        truth(contrast(0xFFFFFFFF, GuideActivity.NOW & 0xFFFFFF) >= 4.5, "and reads: " + contrast(0xFFFFFFFF, GuideActivity.NOW & 0xFFFFFF));

        // the programme you're on: a light ground and Home's ring, no block of colour; readable over the brightest channel
        int white = over(GuideActivity.CHOSEN, over(GuideActivity.CHOSEN_GROUND, over(0x8007080B, 0xFFFFFF))), dark = over(GuideActivity.CHOSEN, Tone.GUIDE_RGB);
        for (int ground : new int[] {white, dark}) {
            truth(contrast(0xFFFFFFFF, ground) >= 7, "its name reads: " + contrast(0xFFFFFFFF, ground));
            truth(contrast(GuideActivity.CHOSEN_TIMES, ground) >= 4.5, "and its times: " + contrast(GuideActivity.CHOSEN_TIMES, ground));
        }
        truth(lum(dark) > lum(over(0x1FFFFFFF, Tone.GUIDE_RGB)) * 1.8, "clearly lighter than one that's on now");
        String chosen = member(g, "private void chosen(Canvas cv, float left, float right, float y) {");
        for (int behind : new int[] {over(0x73FF5A5A, Tone.GUIDE_RGB), over(0x73FF5A5A, 0x808080)}) equal(dark, over(GuideActivity.CHOSEN, over(GuideActivity.CHOSEN_GROUND, behind)), "nothing of the red line in it, in the guide or over a playing channel");
        truth(in(chosen, "box.set(left, y + V.dpf(2), Math.max(right, left + V.dpf(6)), y + rowH - V.dpf(2));", "fill.setColor(CHOSEN_GROUND);", "cv.drawRoundRect(box, V.dpf(8), V.dpf(8), fill);", "fill.setColor(CHOSEN);", "cv.drawRoundRect(box, V.dpf(8), V.dpf(8), fill);", "box.inset(-out, -out);") && !chosen.contains("if (") && in(draw, "cv.drawRect(nx - V.dpf(1), headH, nx + V.dpf(1), H, fill);", "chosen(cv,"), "dark under it first, over the line of now");
        equal(2, count(draw, "chosen(cv, "), "a programme, and a channel without any");
        truth(draw.contains("chosen(cv, Math.max(x1, gx) + V.dpf(2), Math.min(x2, W - padX) - V.dpf(2), y);"), "all of it on the screen: a programme that began hours ago has a whole ring too");
        truth(in(draw, "for (int i = 0; i < vis", "cv.clipRect(gx, y, W - padX, y + rowH);", "if (!any) {", "cv.restore();", "if (ring && here) EdgeRing.draw(cv, box, V.dpf(8) + out, V.ring(), true, V.FOCUS, line);", "if (nowShown) {"), "Home's ring, over the edge of its row, once the row is drawn");
        truth(draw.contains("here = !chipBar.hasFocus() && !dropOpen();") && member(g, "private TextView chip() {").contains("grid.invalidate();"), "one highlight at a time: the ring goes while you're on the buttons above");
        truth(!in(draw, "focused ? accent") && !in(draw, "isSel ? accent") && !draw.contains("V.INK"), "no block of colour with black words any more");
        // what it writes while it draws is what 1.10 wrote: the hours, a programme's times. The time of now is made once a minute
        truth(!draw.replaceAll("final String u = c\\.logo;", "").contains("new ") && count(draw, "fmt(") == 4 && in(draw, "if (n / 60 != minute) { minute = n / 60; time = fmt(n); }"), "these touches make nothing more while it draws: no objects, and one time a minute");
        // the ring keeps between two programmes: the room there is, 4 dp, holds it
        for (int size : V.SIZES) {
            V.scale = V.base * size / 100f;
            float outer = V.dpf(2) - V.ringIn(V.dp(2)) + V.ring() / 2;
            truth(outer > 0 && outer <= V.dpf(4), "the ring stays off the next programme's words: " + outer);
        }
        V.scale = V.base;
        truth(g.contains("private final float out = V.dpf(2) - V.ringIn(V.dp(2));") && !chosen.contains("new "), "that far, and nothing made for it");

        // the soft colours: gentle whatever the colour, gone where the rows fade out, no edge anywhere
        int[] lights = {0xFFD200, 0xFFFFFF, 0x1F4BFF, 0xE50914, 0x1DB954, 0x9B51FF, 0x00E5FF, 0xFFC36B, 0x7F7F7F};
        int w = Tone.GUIDE_PX_W, h = Tone.GUIDE_PX_H;
        for (int own : lights) for (int theme : lights) {
            int[] px = Tone.guidePixels(own, theme, w, h);
            double most = 0;
            int jump = 0;
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int c = px[y * w + x];
                truth(c >>> 24 == 0xFF, "no holes in it");
                c &= 0xFFFFFF;
                most = Math.max(most, lum(c));
                if (y >= h - 3) equal(Tone.GUIDE_RGB, c, "nothing at the bottom, where the rows fade out");
                if (x > 0) jump = Math.max(jump, apart(c, px[y * w + x - 1]));
                if (y > 0) jump = Math.max(jump, apart(c, px[(y - 1) * w + x]));
                // what's written there: "Then ..." and the small grey words above, the hours, and the rows
                double part = (y + 0.5) / h;
                if (part < 0.66) truth(contrast(0x80FFFFFF, c) >= 4.4, "small grey words read on " + Integer.toHexString(c) + ": " + contrast(0x80FFFFFF, c));
                else {
                    truth(contrast(0x99FFFFFF, c) >= 4.5, "the hours read: " + contrast(0x99FFFFFF, c));
                    truth(contrast(0x80FFFFFF, over(0x1FFFFFFF, c)) >= 4, "and the times of what's on: " + contrast(0x80FFFFFF, over(0x1FFFFFFF, c)));
                }
            }
            truth(most <= 0.036, "never bright: " + most);
            truth(most >= 0.008, "but there: " + most);
            truth(jump <= 6, "no edge: " + jump);
        }
        int[] red = Tone.guidePixels(0xE50914, 0xFFC36B, w, h);
        int at = red[4 * w + 18];
        truth((at >> 16 & 0xFF) > 3 * (at & 0xFF) && (at >> 16 & 0xFF) >= 50, "a red channel, a red glow: " + Integer.toHexString(at));
        truth(Tone.gentle(0xFFD200) < Tone.gentle(0x1F4BFF), "less of a yellow than of a blue");
        String soften = member(g, "private void soften(final Ch c) {");
        truth(soften.contains("final int theme = V.themeAccent, turn = ++softTurn;"), "the theme's own colour, never that of Home's film, and every asking its own turn");
        truth(in(soften, "Img.load(this, c == null ? null : c.logo, V.dp(64), b -> U.IO.execute(() -> {", "ArtColor.extract(b);", "ArtColor.asGlow(own == null ? theme : own), other = ArtColor.asGlow(theme);", "(long) color << 32 | other & 0xFFFFFFFFL;", "if (both == softNow) return;", "Tone.guidePixels(", "U.MAIN.post(() -> {", "if (turn != softTurn || grid.sel() != c || isDestroyed()) return;", "Motion.ms(this, 500)"), "from the channel's logo, off the main thread, and only for the one you're still on");
        equal(2, count(g, " soften(") - count(g, "void soften("), "once you rest on a channel, and back from full screen: not with every step");
        truth(in(member(g, "private void previewFocused() {"), "if (mode != GRID || isFinishing()) return;", "Ch c = grid.sel();", "soften(c);"), "with the channel's own picture");
        truth(!member(g, "private void onFocusChanged() {").contains("soften"), "a step up or down stays as quick as it was");
        truth(in(soften, "was = soft, next = new", "soft = next;", "if (mode != GRID) return;", "final int ms = Motion.ms(this, 500);", "root.setBackground(t);", "t.startTransition(ms);"), "the page's own background, and never put there full screen");
        truth(in(soften, "t.startTransition(ms);", "U.MAIN.postDelayed(() -> { if (root.getBackground() == t) root.setBackground(next); }, ms + 50);"), "after the fade one layer is left, not the colours before it as well");
        equal(0, count(g, "addView(soft"), "no layer of its own over the background");
        truth(in(member(g, "private void setMode(int m) {"), "boolean g = m == GRID;", "root.setBackground(g && soft != null ? soft : new android.graphics.drawable.ColorDrawable(0xFF000000 | Tone.GUIDE_RGB));"), "gone full screen, and back at once after it");
        for (String no : new String[] {"PixelCopy", "getBitmap(", "MediaMetadataRetriever", "TextureView"}) truth(!g.contains(no), "never from the live picture: " + no);

        // drawings of our own: each TV had its own idea of these signs, for the font has none of them
        for (String sign : new String[] {"\u25be", "\u2605", "\u2606", "\u25b6", "\u25c6", "\u2630", "\u21c4", "\u2713", "\u6587"}) {
            truth(!g.contains(sign) && !g.toLowerCase(java.util.Locale.ROOT).contains("\\u" + Integer.toHexString(sign.charAt(0))), "no " + sign + " in the guide any more");
        }
        String shapes = member(icon, "protected void onDraw(Canvas c) {");
        for (String s : new String[] {"DOWN", "STAR", "STAR_LINE", "LIST", "SWAP", "GLOBE", "OUT", "CHECK", "PLAY"}) equal(1, count(shapes, "case " + s + ":"), "drawn once: " + s);
        String mark = cut(icon, "static final class Mark", "getOpacity()");
        truth(in(mark, "icon.layout(0, 0, size, size);", "setBounds(0, 0, size, size);", "c.translate(getBounds().left, getBounds().top);", "icon.draw(c);", "c.restore();"), "it's as large as asked, where the text puts it");
        truth(in(member(g, "private TextView chip() {"), "new Icon.Mark(this, Icon.DOWN,", "((Icon.Mark) d).setColor(has ? V.INK : V.TEXT);"), "dark on a white button, like its words");
        truth(in(member(g, "private void updateChips() {"), "mark(chipCat, find.isEmpty() && \"fav\".equals(cat) ? Icon.STAR : -1);", "mark(chipSrc, \"working\".equals(srcF) ? Icon.CHECK : -1);"), "a star with your favourites, a tick with what works");
        truth(in(draw, "if (favs.contains(c.key())) {", "cv.drawPath(favStar, fill);", "nameX += V.dpf(15);", "nameW -= V.dpf(15);", "drawName(cv, c.name, nameX, y, nameW, isSel);"), "a star before a favourite's name, and the name has less room");
        truth(member(g, "private void updateInfo() {").contains("star(c);") && member(g, "private void star(Ch c) {").contains("c != null && favs.contains(c.key()) ? iFav : null"), "and after it above");
        equal(3, count(g, "iChan.setText(\"\");"), "no channel there, or not yet: three ways");
        truth(member(g, "private void noChannels(String title, String meta) {").contains("star(null);") && count(g, "iChan.setText(\"\"); star(null);") == 2, "and each takes the star away too");

        // holding OK: the menu the other pages use
        String menu = member(g, "private void openMenu(final Ch c) {");
        truth(in(menu, "chose();", "fav ? Tr.s(R.string.gd_fav_remove) : Tr.s(R.string.gd_fav_add)", "Tr.s(R.string.gd_watch_full)", "Tr.s(R.string.open_in, \"Nuvio\")", "Tr.s(R.string.gd_category)", "Tr.s(R.string.gd_language)", "Tr.s(R.string.gd_try_link, c.streams.length())", "glassMenu.showIcons(c.name,"), "the same choices in the same order");
        equal(count(menu, "says.add("), count(menu, "icons.add("), "a drawing for each");
        equal(count(menu, "says.add("), count(menu, "does.add("), "and something it does");
        truth(menu.contains("which -> { focusGrid(); does.get(which).run(); }"), "the guide has the buttons again before it does it");
        truth(!g.contains("menuOpen()") && !g.contains("menuItem("), "the guide's own menu is gone");
    }

    /** The largest step between two colours, in any of red, green and blue. */
    private static int apart(int a, int b) {
        int most = 0;
        for (int s = 16; s >= 0; s -= 8) most = Math.max(most, Math.abs((a >> s & 0xFF) - (b >> s & 0xFF)));
        return most;
    }
}
