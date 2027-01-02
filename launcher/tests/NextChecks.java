package com.vesper.home;

import android.database.Cursor;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/** The version after 1.10.1: what was found next to thirty other launchers (31 Dec 2026). Plain Java, off the TV. */
public final class NextChecks {
    private static int checks;

    /** Always ends: a thread that still waits for work mustn't keep a check that failed from saying so. */
    public static void main(String[] args) {
        try {
            all();
            System.exit(0);
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(1);
        }
    }

    private static void all() throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        Tr.use(RefreshRegression.HostText.read("launcher/res/values/strings.xml"));
        sun();
        sunWithoutAPlace();
        placeBehindAVpn();
        takenOffTheTv();
        filmAtItsEnd();
        backOnline();
        stopped();
        uninstall();
        small();
        lastMinute();
        screensaverGoesOn();
        calmSide();
        rightFilm();
        oneFaultStaysOne();
        noAnswer();
        onceMore();
        askedAgain();
        noRoomLeft();
        wrongClock();
        ownDark();
        darkNames();
        starInSaved();
        pictureThenName();
        bookLetter();
        System.out.println("PASS after 1.10.1: " + checks + " checks");
    }

    // ------------------------------------------------------------------ v1.10.2's looks

    private static double lum(int c) { return 0.2126 * (c >> 16 & 255) + 0.7152 * (c >> 8 & 255) + 0.0722 * (c & 255); }

    /** The shade takes the film's colour, never its light. */
    private static void ownDark() throws Exception {
        int w = Tone.SAMPLE_W, h = Tone.SAMPLE_H, ember = 0xFF1B1411, slate = 0xFF15171C;
        int[] sea = new int[w * h], snow = new int[w * h], black = new int[w * h];
        for (int i = 0; i < sea.length; i++) {
            boolean shaded = i % w < w * 0.6f || i / w > h * 0.55f;
            sea[i] = !shaded ? 0xFF600800 : i % 3 == 0 ? 0xFF000000 : i % 3 == 1 ? 0xFF103A60 : 0xFFE0E0E0; // a red sun on the right doesn't count
            snow[i] = 0xFFF4F6FF;
            black[i] = 0xFF000000;
        }
        int c = Tone.asDark(Tone.ownDark(sea, w, h), ember);
        truth((c & 255) > (c >> 8 & 255) && (c >> 8 & 255) > (c >> 16 & 255) && c >>> 24 == 255, "the sea's own blue: " + Integer.toHexString(c));
        for (int like : new int[] {ember, slate}) for (int[] px : new int[][] {sea, snow, black})
            truth(Math.abs(lum(Tone.asDark(Tone.ownDark(px, w, h), like)) - lum(like)) < 1.2, "exactly as dark as the theme's");
        java.util.Random r = new java.util.Random(5);
        for (int n = 0; n < 500; n++) {
            int[] any = new int[w * h];
            int a = r.nextInt(0x1000000), b = r.nextInt(0x1000000);
            for (int i = 0; i < any.length; i++) any[i] = 0xFF000000 | (r.nextBoolean() ? a : b);
            int d = Tone.asDark(Tone.ownDark(any, w, h), ember);
            truth(lum(d) < lum(ember) + 1.2, "never lighter: " + Integer.toHexString(d));
        }
        int g = Tone.asDark(Tone.ownDark(black, w, h), ember);
        truth((g & 255) == (g >> 8 & 255) && (g & 255) == (g >> 16 & 255), "a black film stays without a colour");
        equal(ember, Tone.asDark(null, ember), "no picture, or Colours from artwork off: the theme's");
        truth(Tone.ownDark(null, w, h) == null && Tone.ownDark(new int[3], w, h) == null, "a picture that can't be read");
        String home = src("HomeActivity.java"), svc = src("ServiceActivity.java"), dream = src("AmbientDream.java");
        equal(2, home.split(java.util.regex.Pattern.quote("final float[] dark = useArtColours ? Tone.ownDark(px,")).length - 1, "Home: a film's and your own picture's");
        truth(home.contains("return ambient ? V.BG : Tone.asDark(ownDark, V.BG);"), "Ambient has the theme's, as the TV's screensaver");
        truth(home.contains("shade.animate().alpha(Ambient.SHADE)") && home.contains("shade.dark(shadeDark(), 900);") && home.contains("shade.dark(shadeDark(), d);"), "there and back");
        truth(svc.contains("darkNow = Tone.asDark(own, V.BG);") && svc.contains("shade.set(darkNow,"), "a service's page too");
        truth(dream.contains("shade.set(V.BG, null);") && dream.contains("shade.setAlpha(Ambient.SHADE);") && !dream.contains("0x52000000"), "the screensaver: Home's shade, not a veil over the whole picture");
    }

    private static int[] name(int w, int h, int ink, int every, int other) {
        int[] px = new int[w * h];
        for (int y = 4; y < h - 4; y++) for (int x = 4; x < w - 4; x++) if (x / 3 % 2 == 0) px[y * w + x] = every > 0 && x / 6 % every == 0 ? other : ink;
        return px;
    }

    private static int lit(int c, float[] k) {
        int out = c >>> 24;
        for (int s = 16; s >= 0; s -= 8) out = out << 8 | Math.max(0, Math.min(255, Math.round((c >> s & 255) * k[0] + k[1])));
        return out;
    }

    /** The star comes, turns and makes room for the tick; and only for what's written down. */
    private static void starInSaved() throws Exception {
        float[] at = Light.saved(0);
        truth(at[0] == 0 && at[2] == 0 && at[3] == 0 && at[4] == 1, "from nothing");
        truth(Math.abs(Light.saved(320)[0] - 1.35f) < 0.01f && Math.abs(Light.saved(700)[0] - 1) < 0.01f && Light.saved(500)[2] == 1 && Light.saved(1000)[3] == 0, "large, then the tick's size, with the word");
        at = Light.saved(Light.SAVED_MS);
        truth(at[0] == 0 && at[1] == 90 && at[2] == 1 && at[3] == 1 && Math.abs(at[4] - 1) < 0.001f, "and then as it always was");
        float[] was = Light.saved(0);
        for (int ms = 8; ms <= Light.SAVED_MS; ms += 8) {
            at = Light.saved(ms);
            for (int i = 0; i < 5; i++) truth(Math.abs(at[i] - was[i]) < (i == 1 ? 4 : 0.12f), "no jump, " + ms + " " + i);
            was = at;
        }
        String d = src("DetailsSheet.java");
        truth(d.contains("if (r == Watchlist.Result.SAVED && open && current != null && current.item == it) star();"), "once it's written down, for the film that's there");
        truth(ordered(cut(d, "    private void star() {", "\n    }\n"), "starring = Motion.run(act, Light.SAVED_MS, t -> {", "saveTick.setSaved(t < 1f ? at : null, colour);") && ordered(cut(src("Motion.java"), "    static Animator run(", "\n    }\n"), "if (reduced(c)) {", "at.at(1f);", "return null;"), "not with Reduced motion: the tick, at once");
        for (String gone : new String[] {"    private void shut() {", "    private void bindNode("}) truth(cut(d, gone, "\n    }\n").contains("noStar();"), "never on another page: " + gone);
    }

    private static int number(String s, String before) {
        int i = s.indexOf(before) + before.length(), j = i;
        while (Character.isDigit(s.charAt(j))) j++;
        return Integer.parseInt(s.substring(i, j));
    }

    /** The picture and the name as one, when Vesper changes the film; and the name always comes. */
    private static void pictureThenName() throws Exception {
        truth(HomeActivity.together(true, false, false, false, false, "b", "a") && HomeActivity.together(true, false, false, false, false, "b", null), "the Spotlight's own turn");
        truth(!HomeActivity.together(false, false, false, false, false, "b", "a"), "you walk along a row: the name first");
        for (int i = 0; i < 4; i++) truth(!HomeActivity.together(true, i == 0, i == 1, i == 2, i == 3, "b", "a"), "nor put back, with Reduced motion, over your wallpapers, or in Ambient: " + i);
        for (String art : new String[] {null, "", "a"}) truth(!HomeActivity.together(true, false, false, false, false, art, "a"), "no new picture to wait for");
        String h = src("HomeActivity.java"), wall = src("HeroWall.java");
        String set = cut(h, "    private void setHeroNow(", "\n    }\n");
        truth(ordered(set, "nameWaits = together ? token : 0;", "shownToken = token;", "else if (together) {", "wholeName();", "nameNext = apply;", "U.MAIN.postDelayed(() -> nameUp(token), NAME_LATEST_MS);", "LogoFit.name(this, soon,", "showBackdrop(key, art, token);"), "the one before it stays meanwhile; late or missing: the next one comes all the same");
        String up = cut(h, "    private void nameUp(final int token) {", "\n    }\n");
        truth(ordered(up, "if (nameWaits != token || token != heroToken) return;", "nameWaits = 0;", "fadeName(0f, NAME_OUT_MS, nameNext);"), "once, for the film that's next: the old name goes, then the new one is written");
        truth(ordered(set, "logoAwaited = () -> {", "if (token != heroToken) return;", "if (together) fadeName(1f, NAME_IN_MS - (int) Math.min(LOGO_WAIT_MS, SystemClock.uptimeMillis() - written), null);", "else hero.animate()"), "and comes up, with its logo; a slow one never makes it later than the picture (Codex, 1 January)");
        truth(number(h, "LOGO_WAIT_MS = ") < 740 - 300, "nor a flash then");
        String down = cut(h, "    @Override public boolean dispatchKeyEvent(KeyEvent e) {", "\n    }\n");
        truth(ordered(down, "okHeld = okHeldAfter(", "if (okHeld && !wasHeld) pressed = displayedTrendItem;", "else if (wasHeld && !okHeld) U.MAIN.post(() -> { if (!okHeld) pressed = null; });") && count(h, "cur = pressed != null ? pressed : displayedTrendItem;") == 2, "OK, or OK held: the film that was up when it went down, not the one that's just coming (Codex, 1 January)");
        String show = cut(h, "    private void showBackdrop(final Object key", "\n    }\n");
        truth(ordered(show, "final int fade = nameWaits == token ? HeroWall.TOGETHER_MS : 0;", "brightSvc, fade, () -> nameUp(token))", "public void none() {", "nameUp(token);", "nameWaits == token ? 120 : 420"), "with the picture, or at once when there is none");
        int out = number(h, "NAME_OUT_MS = "), all = number(wall, "TOGETHER_MS = ");
        truth(all == 1100 && out == 360 && h.contains("NAME_IN_MS = HeroWall.TOGETHER_MS - NAME_OUT_MS"), "they're there together, in about a second");
        truth(wall.contains("setInterpolator(fade == TOGETHER_MS ? new AccelerateDecelerateInterpolator() : new LinearInterpolator())") && cut(h, "    private void fadeName(", "\n    }\n").contains("new AccelerateDecelerateInterpolator()"), "softly in and softly out, both");
        truth(number(h, "NEXT_BACKDROP_MS = ") > all, "the next picture is made ready after it, not in the middle");
        truth(h.contains("private View[] nameParts() { return new View[] {heroLabel, heroLogo, heroTitle, heroLineRow, heroProgRow}; }"), "all but More info and its dots: the highlight never goes with the name");
        truth(h.contains("if (shownToken == heroToken) heroLabel.setTextColor(V.cinemaAccent());") && ordered(cut(h, "    private void showTrend(int i, boolean restart) {", "\n    }\n"), "if (!byItself) updateSpotDots();", "showTrendNow(idx);") && set.contains("if (isTrend) updateSpotDots();"), "and nothing of the next one before that");
        truth(set.contains("if (!together) wholeName();"), "walking on while it's away: the next name is whole");
        truth(count(h, "byItself = true;") == 1 && ordered(cut(h, "private final Runnable trendTick", "\n    };\n"), "byItself = true;", "showTrend(trendIdx + 1);", "byItself = false;"), "only its own countdown, not Left and Right");
    }

    /** Which names come in the book letter, and only when it has all of their letters. */
    private static void bookLetter() throws Exception {
        for (String s : new String[] {"The Long Way Home", "Amélie", "Łódź: Żółć", "Alien³", "WALL·E", "8½", "Preußen – “Übermut” …", "Сталкер", "Ζορμπάς", "Người vợ", "", null}) truth(V.inBook(s), "whole in the book letter: " + s);
        for (String s : new String[] {"千と千尋の神隠し", "기생충", "Star ★", "پدر", "Love 💔"}) truth(!V.inBook(s), "as everywhere: " + s);
        truth(file("launcher/src/com/vesper/home/V.java").contains("boolean own = big && inBook(s);"), "and a name with other letters gets none of it");
        for (String k : new String[] {"trend:movie:603", "co:one|two", "imdb:tt0133093", "nuvio|7"}) truth(HomeActivity.bookName(k), "a film or a collection: " + k);
        for (Object k : new Object[] {null, "greet", "svc:netflix", "svc:live", "gm:12", "off", 3}) truth(!HomeActivity.bookName(k) || "off".equals(k), "not a name: " + k);
        String h = src("HomeActivity.java"), v = src("V.java"), d = src("DetailsSheet.java"), s = src("ServiceActivity.java");
        truth(ordered(cut(h, "    private void setHeroNow(", "\n    }\n"), "V.name(heroTitle, title, bookName(key), -0.03f);", "sizeHeroTitle(title);"), "Home: the letter first, then its size");
        truth(count(d, "V.name(") == 3 && count(s, "V.name(") == 2 && s.contains("titleText.setText(svc.name);") && !d.contains("personName.setText(") && !d.contains("titleText.setText("), "a film's page, a person, a service page's films and a collection; not a service");
        truth(cut(v, "    static void name(", "\n    }\n").contains("t.setTypeface(own ? book : font(t.getContext(), 800));"), "and back to the other letter for the next one");
    }

    /** A dark name gets a quarter lighter; one you can read stays as it was made. */
    private static void darkNames() {
        int w = 90, h = 30;
        int[][] drawn = {{0xFF7C1420, 0xFF9A242F}, {0xFF21396F, 0xFF3E5892}};
        for (int[] d : drawn) {
            int[] px = name(w, h, d[0], 0, 0);
            float[] k = LogoFit.lighter(px, w, LogoFit.measure(px, w, h), 0.25f);
            int c = lit(d[0], k);
            for (int s = 0; s <= 16; s += 8) truth(Math.abs((c >> s & 255) - (d[1] >> s & 255)) <= 12, "as drawn: " + Integer.toHexString(c));
            truth(LogoFit.lighter(px, w, LogoFit.measure(px, w, h), 0f) == null, "0: as it was");
        }
        for (int c : new int[] {0xFFFFFFFF, 0xFFE50914, 0xFFFFD24A, 0xFF808080, 0xFF3C78FF}) {
            int[] px = name(w, h, c, 0, 0);
            truth(LogoFit.lighter(px, w, LogoFit.measure(px, w, h), 0.25f) == null, "one you can read: " + Integer.toHexString(c));
        }
        int[] part = name(w, h, 0xFF7C1420, 2, 0xFFFFFFFF);
        truth(LogoFit.lighter(part, w, LogoFit.measure(part, w, h), 0.25f) == null, "half of it white: you can read it");
        int[] few = name(w, h, 0xFF7C1420, 7, 0xFFFFFFFF);
        float[] k = LogoFit.lighter(few, w, LogoFit.measure(few, w, h), 0.25f);
        truth(k != null && lit(0xFFFFFFFF, k) == 0xFFFFFFFF && k[0] > 1, "a little white in it: lighter, and the white stays white");
        int[] block = new int[w * h];
        for (int y = 4; y < h - 4; y++) for (int x = 4; x < w - 4; x++) block[y * w + x] = 0xFF301015;
        for (int x = 20; x < 40; x++) block[15 * w + x] = 0xFFFFFFFF;
        truth(LogoFit.lighter(block, w, LogoFit.measure(block, w, h), 0.25f) == null, "a name on a filled block");
        equal(0.25f, LogoFit.LIGHTER, "a quarter (Kristof, 31 Dec)");
        // GitHub #35: dark by its brightness, as red counts for little there, but no black: TMDB's own of Clayface, Resident Evil, Knight Rider and The A-Team, and the two drawn
        for (int c : new int[] {0xA30A0F, 0xC20101, 0xBB0004, 0xBC1111, 0x7C1420, 0x21396F}) truth(LogoFit.coloured(c >> 16, c >> 8 & 255, c & 255), "its own colour: " + Integer.toHexString(c));
        for (int c : new int[] {0x000000, 0x070707, 0x3C3C3C, 0x470808, 0x000080, 0x0000C8, 0x0000FF, 0x5A008C}) truth(!LogoFit.coloured(c >> 16, c >> 8 & 255, c & 255), "its name in white: " + Integer.toHexString(c));
    }

    // ------------------------------------------------------------------ the sun

    private static Calendar day(String zone, int year, int month, int day) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone(zone));
        c.clear();
        c.set(year, month - 1, day, 12, 0);
        return c;
    }

    private static int at(int hour, int minute) { return hour * 60 + minute; }

    private static void near(int want, int got, String what) { truth(Math.abs(want - got) <= 6, what + ": " + want / 60 + ":" + want % 60 + ", got " + got / 60 + ":" + got % 60); }

    /** As the almanacs have it, on the TV's clock with summer time. */
    private static void sun() {
        Object[][] known = {
            {"Europe/Brussels", 50.85, 4.35, 2026, 12, 31, at(8, 45), at(16, 46)},
            {"Europe/Brussels", 50.85, 4.35, 2026, 6, 21, at(5, 29), at(22, 0)},
            {"America/New_York", 40.71, -74.0, 2026, 3, 20, at(6, 59), at(19, 9)},
            {"Australia/Sydney", -33.87, 151.21, 2026, 12, 21, at(5, 41), at(20, 5)},
            {"America/Bogota", 4.71, -74.07, 2026, 6, 21, at(5, 47), at(18, 10)},
            {"Asia/Tokyo", 35.68, 139.69, 2026, 9, 23, at(5, 30), at(17, 37)},
        };
        for (Object[] k : known) {
            int[] s = Sun.on((Double) k[1], (Double) k[2], day((String) k[0], (Integer) k[3], (Integer) k[4], (Integer) k[5]));
            near((Integer) k[6], s[0], k[0] + " " + k[4] + ": up");
            near((Integer) k[7], s[1], k[0] + " " + k[4] + ": down");
        }
        Calendar june = day("Europe/Oslo", 2026, 6, 21), december = day("Europe/Oslo", 2026, 12, 21);
        for (int m = 0; m < 1440; m += 10) {
            equal(0f, Sun.evening(m, Sun.on(69.65, 18.96, june)), "Tromsø in June: never evening, " + m);
            equal(1f, Sun.evening(m, Sun.on(69.65, 18.96, december)), "and in December always, " + m);
        }
        int[] iceland = Sun.on(64.15, -21.94, day("Atlantic/Reykjavik", 2026, 6, 21));
        near(at(2, 55), iceland[0], "Reykjavik up");
        near(at(0, 4), iceland[1], "Reykjavik down, after midnight");
        float most = 0;
        for (int m = 0; m < 24 * 60; m++) most = Math.max(most, Sun.evening(m, iceland));
        truth(Sun.evening(at(23, 30), iceland) == 0 && Sun.evening(at(4, 0), iceland) == 0 && most > 0.9f && most < 1f, "its evening is short, in the night, and never quite there: " + most);
        for (int m = 0; m < 24 * 60; m++) equal(0f, Sun.evening(m, new int[] {at(0, 5), at(23, 45)}), "twenty minutes of night: never evening, not all day, " + m);
        truth(Sun.morning(Sun.on(69.65, 18.96, june)) == -1 && Sun.morning(Sun.on(69.65, 18.96, december)) == -1 && Sun.morning(iceland) == iceland[0], "Night dim there: until half past seven, as without a sun");
        int[] winter = {at(8, 45), at(16, 46)};
        truth(Sun.evening(at(16, 45), winter) == 0 && Sun.evening(at(16, 46), winter) == 0 && Sun.evening(at(17, 31), winter) == 0.5f && Sun.evening(at(18, 16), winter) == 1 && Sun.evening(at(23, 59), winter) == 1 && Sun.evening(0, winter) == 1, "an hour and a half after it's down");
        truth(Sun.evening(at(7, 15), winter) == 1 && Sun.evening(at(8, 0), winter) == 0.5f && Sun.evening(at(8, 44), winter) < 0.02f && Sun.evening(at(8, 45), winter) == 0 && Sun.evening(at(12, 0), winter) == 0, "and gone when it's up");
        for (int m = 0; m < 24 * 60; m++) truth(Math.abs(Sun.evening(m, winter) - Sun.evening((m + 1) % 1440, winter)) < 0.012f, "never a jump, " + m);
        for (int month = 1; month <= 12; month++) for (double lat = -89; lat <= 89; lat += 7) {
            int[] s = Sun.on(lat, 4, day("UTC", 2028, month, 29));
            truth(s.length == 2 && s[0] <= 1440 && s[1] >= -30 && s[1] <= 1440, "a time, everywhere and always: " + lat + " in " + month);
        }
    }

    private static RefreshRegression.MapPrefs prefs(Object... kv) {
        RefreshRegression.MapPrefs p = new RefreshRegression.MapPrefs();
        for (int i = 0; i < kv.length; i += 2) p.m.put((String) kv[i], kv[i + 1]);
        return p;
    }

    private static void sunWithoutAPlace() {
        TimeZone brussels = TimeZone.getTimeZone("Europe/Brussels");
        equal("[45.0, 15.0]", Arrays.toString(Sun.about(brussels, 2026)), "Brussels by its time zone: the middle of Europe");
        equal("[-38.0, 150.0]", Arrays.toString(Sun.about(TimeZone.getTimeZone("Australia/Sydney"), 2026)), "summer time in January: the southern half");
        equal("[15.0, 82.5]", Arrays.toString(Sun.about(TimeZone.getTimeZone("Asia/Kolkata"), 2026)), "no summer time: not far from the equator");
        equal("[45.0, 0.0]", Arrays.toString(Sun.about(TimeZone.getTimeZone("Europe/Dublin"), 2026)), "Dublin, whatever Java calls its summer time");
        truth(Sun.about(TimeZone.getTimeZone("Africa/Casablanca"), 2026)[0] > 0, "Morocco has summer time in January too, and isn't south");
        double brusselsAt = Sun.about(brussels, 2026)[1];
        truth(Sun.fits(4.35, brusselsAt) && Sun.fits(-9, brusselsAt) && Sun.fits(24, brusselsAt), "a place in this clock's countries");
        truth(!Sun.fits(-74, brusselsAt) && !Sun.fits(103.8, brusselsAt), "a VPN in New York or Singapore isn't");
        truth(Sun.fits(-178.8, 12 * 15) && Sun.fits(-157.4, 14 * 15) && Sun.fits(87.6, 8 * 15) && Sun.fits(-22, 0), "over the date line, the west of China, Iceland");
        for (int month = 1; month <= 12; month++) {
            Calendar d = day("Europe/Brussels", 2026, month, 15);
            double[] about = Sun.about(brussels, 2026);
            int[] real = Sun.on(50.85, 4.35, d), guess = Sun.on(about[0], about[1], d);
            truth(Math.abs(real[1] - guess[1]) <= 95 && Math.abs(real[0] - guess[0]) <= 75, "Brussels in month " + month + ": the guess is near enough: " + Arrays.toString(real) + Arrays.toString(guess));
        }
        TimeZone own = TimeZone.getDefault();
        TimeZone.setDefault(brussels);
        Calendar now = Calendar.getInstance();
        equal(Arrays.toString(Sun.on(50.85, 4.35, now)), Arrays.toString(Sun.today(prefs("wx_lat", Double.doubleToRawLongBits(50.85), "wx_lon", Double.doubleToRawLongBits(4.35)))), "where Weather placed the TV");
        equal(Arrays.toString(Sun.today(prefs())), Arrays.toString(Sun.today(prefs("wx_lat", Double.doubleToRawLongBits(40.7), "wx_lon", Double.doubleToRawLongBits(-74)))), "with a VPN in New York: by the TV's own clock");
        for (String z : new String[] {"Asia/Tokyo", "America/Los_Angeles"}) {
            TimeZone.setDefault(TimeZone.getTimeZone(z));
            double[] at = Sun.about(TimeZone.getDefault(), 2026);
            equal(Arrays.toString(Sun.on(at[0], at[1], Calendar.getInstance())), Arrays.toString(Sun.today(prefs())), "never placed, in " + z);
        }
        TimeZone.setDefault(own);
        now = Calendar.getInstance();
        double[] utc = Sun.about(TimeZone.getDefault(), now.get(Calendar.YEAR));
        String without = Arrays.toString(Sun.on(utc[0], utc[1], now));
        equal(without, Arrays.toString(Sun.today(prefs())), "never placed: by its time zone");
        equal(without, Arrays.toString(Sun.today(prefs("wx_lat", Double.doubleToRawLongBits(50.85)))), "half a place is none");
        equal(without, Arrays.toString(Sun.today(prefs("wx_lat", Double.doubleToRawLongBits(500), "wx_lon", Double.doubleToRawLongBits(4)))), "nor one that can't be");
    }

    // ------------------------------------------------------------------ the weather's place

    private static void placeBehindAVpn() throws Exception {
        long old = System.currentTimeMillis() - 40L * 86_400_000;
        RefreshRegression.MapPrefs p = prefs("wx_lat", Double.doubleToRawLongBits(50.85), "wx_lon", Double.doubleToRawLongBits(4.35), "wx_city", "Brussels", "wx_loc_at", old, Weather.P_CC, "BE");
        Map<String, Object> before = new LinkedHashMap<>(p.m);
        Weather.Location l = Weather.resolveLocation(p, true);
        truth(l != null && l.lat == 50.85 && l.lon == 4.35, "behind a VPN the TV stays where it was, however long ago");
        equal(before, new LinkedHashMap<>(p.m), "and nothing is written");
        String w = src("Weather.java");
        truth(w.contains("if (hasSaved && prefs.contains(P_CC) && (vpn || locAt > 0L && now - locAt < LOC_TTL_MS)) {") && w.contains(".putLong(\"wx_loc_at\", vpn ? 0L : now)"), "a place found through the VPN is asked for again as soon as it's off");
        truth(src("HomeActivity.java").contains("Weather.resolveLocation(prefs, Vpn.ours(this))"), "asked at the time itself");
    }

    // ------------------------------------------------------------------ what's on Home

    private static Cursor row(Map<String, Object> cells) {
        return (Cursor) java.lang.reflect.Proxy.newProxyInstance(NextChecks.class.getClassLoader(), new Class<?>[] {Cursor.class}, (self, m, a) -> {
            String[] cols = cells.keySet().toArray(new String[0]);
            switch (m.getName()) {
                case "getColumnIndex": return Arrays.asList(cols).indexOf((String) a[0]);
                case "isNull": return cells.get(cols[(Integer) a[0]]) == null;
                case "getString": { Object v = cells.get(cols[(Integer) a[0]]); return v == null ? null : v.toString(); }
                case "getInt": return ((Number) cells.get(cols[(Integer) a[0]])).intValue();
                case "getLong": return ((Number) cells.get(cols[(Integer) a[0]])).longValue();
                default: throw new UnsupportedOperationException(m.getName());
            }
        });
    }

    private static Map<String, Object> film(Object browsable) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("package_name", "com.nuvio.tv");
        m.put("title", "Some film");
        m.put("type", 0);
        m.put("intent_uri", "nuvio://movie/tt1");
        m.put("last_playback_position_millis", 600_000);
        m.put("duration_millis", 6_000_000);
        if (browsable != null) m.put("browsable", browsable);
        return m;
    }

    /** The reader goes on with this row; off the TV Android's own helpers then stop it. */
    private static boolean goesOn(Map<String, Object> cells, boolean watchNext) {
        try {
            return Nuvio.read(row(cells), watchNext) != null;
        } catch (RuntimeException offTheTv) {
            return "Stub!".equals(offTheTv.getMessage());
        }
    }

    private static void takenOffTheTv() throws Exception {
        truth(goesOn(film(1), true), "on the TV's own home: on ours");
        truth(!goesOn(film(0), true), "taken off there: gone here too");
        truth(goesOn(film(null), true), "a TV that doesn't say: it stays");
        truth(goesOn(film(0), false), "an app's own row isn't about that");
        truth(Arrays.asList(Nuvio.WATCH_NEXT).contains("browsable") && !Arrays.asList(Nuvio.CARD).contains("browsable"), "asked for only there");
        String n = src("Nuvio.java");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\w+) = read\\(\\w+, true\\);\\s*(.{0,60})").matcher(n);
        int uses = 0;
        while (m.find()) { uses++; truth(m.group(2).contains(m.group(1) + " == null") || m.group(2).contains(m.group(1) + " != null"), "none is no fault: " + m.group()); }
        truth(uses > 0, "the reader's caller is found");
    }

    private static Nuvio.Item seen(String type, long at, long of) {
        Nuvio.Item it = new Nuvio.Item();
        it.type = type;
        it.positionMs = at;
        it.durationMs = of;
        return it;
    }

    private static void filmAtItsEnd() throws Exception {
        long two = 2 * 3600_000L;
        truth(HomeActivity.finished(seen("movie", two, two)) && HomeActivity.finished(seen("movie", two - 60_000, two)) && HomeActivity.finished(seen("movie", two * 98 / 100, two)), "at its end, or in the last credits");
        truth(!HomeActivity.finished(seen("movie", two * 97 / 100, two)) && !HomeActivity.finished(seen("movie", two / 2, two)), "with minutes to go: it stays");
        truth(!HomeActivity.finished(seen("series", two, two)), "an episode: its app puts the next one there");
        truth(!HomeActivity.finished(seen("movie", 0, 0)) && !HomeActivity.finished(seen("movie", 5_000, 0)) && !HomeActivity.finished(seen("movie", 5_000, -1)), "no length known: it stays");
        truth(count(src("HomeActivity.java"), "finished(it)") == 1, "one place decides");
    }

    // ------------------------------------------------------------------ the internet comes later than the TV

    private static void backOnline() throws Exception {
        String h = src("HomeActivity.java"), back = cut(h, "    private void backOnline() {", "\n    }\n");
        String o = src("Online.java");
        truth(ordered(cut(o, "    private void settle() {", "\n    }\n"), "int was = now;", "now = look();", "if (now <= was) return;", "times++;", "back.run();"), "only when it's better than it was, not on every word of Android's");
        truth(ordered(cut(o, "    private void changed() {", "\n    }\n"), "if (is < now) now = is;", "if (is <= now) return;", "postDelayed(settled"), "the internet went while the Wi-Fi stayed: that counts as gone");
        truth(o.contains("return nc == null ? NONE : nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? WORKS : THERE;") && o.contains("NONE = 0, THERE = 1, WORKS = 2"), "a Wi-Fi without internet is less than one that works");
        truth(ordered(back, "if (!started || isDestroyed()) return;", "backdropFailures.clear();", "artFailed.clear();", "cardsAgain();", "artMissed.equals(lastArt)", "trendFailAt = 0;", "if (trendInFlight) trendReloadQueued = true;", "else if (needsTrendBatch()) loadTrending();",
                "if (weatherFails > 0) weatherAt = weatherFails = 0;", "if (weatherInFlight) {", "weatherAt = 0;", "weatherReloadQueued = true;", "else if (weatherDue()) loadWeather();", "if (logoMissed) {", "fillServices();", "loadAddonShelf();", "loadForYou();"), "everything that can have missed it, and what's there stays");
        truth(ordered(cut(h, "    @Override protected void onStart() {", "\n    }\n"), "online = new Online(this, this::backOnline);", "online.start();") && cut(h, "    @Override protected void onStop() {", "\n    }\n").contains("if (online != null) online.stop();"), "listened to while Home is up");
        String load = cut(h, "    private void loadTrending() {", "\n    }\n");
        truth(ordered(load, "missed = Streaming.MISSED.get(), heard = Streaming.HEARD.get();", "Streaming.trending(", "old = Streaming.MISSED.get() != missed && Streaming.HEARD.get() == heard;", "trendFailAt = old ? System.currentTimeMillis() : 0;", "trendBatch = old ? -1 : batch;", "applyTrending(list);"), "the films the TV had saved do show, and are asked for again");
        truth(ordered(cut(h, "    private void loadArt(final ImageView iv, String uri, final int reqW, String instead) {", "\n    }\n"), "wide = uri;", "uri = instead;", "new Object[] {uri, reqW, instead, wide}"), "a poster in its place: what the card asked for first is kept");
        truth(ordered(cut(h, "    private void askArt(", "\n    }\n"), "loadArt(iv, (String) want[2], reqW);", "poster[3] = uri;"), "also when it just failed");
        truth(cut(h, "    private void artAgain(", "\n    }\n").contains("if (want[3] != null) loadArt(iv, (String) want[3], (Integer) want[1], (String) want[0]);") && cut(h, "    private void cardsAgain() {", "\n    }\n").contains("artAgain(iv, e.getValue());") && cut(h, "    private void refillRow(", "\n    }\n").contains("artAgain(iv, e.getValue());"), "and asked for first, wherever a card asks again");
        HomeActivity.BackdropFailures f = new HomeActivity.BackdropFailures();
        f.record("a", 0, false);
        truth(!f.retry("a", 1000), "failed a moment ago");
        f.clear();
        truth(f.retry("a", 1000) && f.size() == 0, "the internet is back: asked for again");
    }

    // ------------------------------------------------------------------ the Home button's service stands still

    private static void stopped() throws Exception {
        String h = src("HomeActivity.java"), s = src("SettingsActivity.java");
        truth(ordered(cut(h, "    private final Runnable helperCheck = () -> {", "\n    };\n"), "if (ambient) return;", "HomeButtonService.lookedAt(this);", "lastKeyAt < 10_000) return;", "setOffCard(HomeButtonService.sayOff(this));"), "never under your fingers");
        truth(cut(h, "    @Override protected void onPause() {", "\n    }\n").contains("U.MAIN.removeCallbacks(helperCheck);"), "only while Home is in front");
        truth(s.contains("HomeButtonService.stopped() ? Tr.s(R.string.hm_off_title)") && s.contains("vesperA11yOn() && HomeButtonService.stopped() ? Tr.s(R.string.a11y_again) : Tr.s(R.string.a11y_text)"), "Settings doesn't say On either, and tells how");
    }

    // ------------------------------------------------------------------ uninstall

    private static void uninstall() throws Exception {
        String s = src("SettingsActivity.java"), t = cut(s, "    private Map<String, String> tweaks() {", "\n    }\n"), u = cut(s, "    private void undoTweaks() {", "\n    }\n");
        truth(ordered(t, "if (dnsOn() && ((U.prefs(this).getString(\"nextdns_id\", \"\") + NEXTDNS).equals(dns) || dns.equals(", ".getString(\"dns_host\", null))))", "DNS_BACK", "if (U.isXgimi() && fullOff() && ours(\"power\"))", "POWER_BACK", "if (ours(\"anim\") && vespersAnim(", "ANIMATION_BACK", "if (!fireTv() && ambientIsScreensaver())", "Ambient.giveBackCommand(", "prefs.contains(U.P_QUIET_NETFLIX) && netflixButtonOff()", "pm enable"), "only what's Vesper's, and only what's on");
        truth(ordered(u, "openUninstall();\n            return;", "homeTv.run(TextUtils.join(\"; \", undo.values()));", "homeTv.settle();", "final Map<String, String> left = tweaks();", "R.string.uninst_stays", "openUninstall();"), "looked at again, and named when it stays");
        truth(ordered(cut(s, "    private void uninstallVesperSafely() {", "\n    }\n"), "restoreGoogleHome(", "if (why != null) {", "return;", "undoTweaks();"), "the home screen first; without it nothing else is touched");
        truth(cut(s, "    private void uninstallOnFireTv() {", "\n    }\n").contains("getString(R.string.uninstall_firetv_yes), this::undoTweaks);"), "a Fire TV gets its own ways back too");
        truth(SettingsActivity.vespersAnim(0.5f, 0.5f, 0.5f) && !SettingsActivity.vespersAnim(0f, 0f, 0f) && !SettingsActivity.vespersAnim(0.5f, 1f, 1f) && !SettingsActivity.vespersAnim(0f, 0.5f, 0.5f) && !SettingsActivity.vespersAnim(1f, 1f, 1f), "animations you set yourself stay yours");
        String rows = cut(s, "    private void buildTweaks() {", "\n    }\n");
        truth(ordered(rows, "POWER_BACK", "() -> full ? !fullOff() : fullOff(),", "() -> ours(\"power\", !full));", "ANIMATION_BACK", "() -> fast ? !fastAnim() : fastAnim(),", "() -> ours(\"anim\", !fast));"), "noted once it took, and no longer when Vesper put it back");
        truth(ordered(cut(s, "    private void ours(String what, boolean on) {", "\n    }\n"), "HomeButtonService.STATE", "putBoolean(\"own_\" + what, on)", "R.string.done") && s.contains("getBoolean(\"own_\" + what, false)"), "on this TV only, and never by itself: what Vesper didn't note isn't Vesper's");
        truth(count(s, "settings put global window_animation_scale 0.5; settings put global transition_animation_scale 0.5; settings put global animator_duration_scale 0.5") == 1, "the speed Vesper's own switch gives");
        truth(s.contains(": vespersDns(host) + \"settings put global private_dns_specifier \" + host") && cut(s, "    private String vespersDns(String host) {", "\n    }\n").contains("putString(\"dns_host\", host)"), "the one Vesper put on is remembered: another profile by the time you uninstall");
        truth(src("Streaming.java").contains("fireTv(c) ? Tr.s(R.string.st_no_player_fire) : Tr.s(R.string.st_no_player)"), "no Play Store on a Fire TV");
        for (String c : new String[] {"DNS_BACK", "POWER_BACK", "ANIMATION_BACK"}) equal(3, count(s, c), "the same words as the row's own way back: " + c);
    }

    // ------------------------------------------------------------------ the sleep timer's last minute

    private static final int DOWN = 0, UP = 1, OK = 23, LEFT = 21, RIGHT = 22;

    private static void lastMinute() throws Exception {
        Held h = new Held();
        truth(!h.rest(DOWN, OK, 0) && !h.rest(UP, OK, 0), "nothing taken: every press goes on");
        h.take(OK);
        truth(h.rest(DOWN, OK, 1) && h.rest(DOWN, OK, 2) && !h.rest(DOWN, LEFT, 0) && h.rest(UP, OK, 0), "held and let go: all of that press, and nothing of another");
        truth(!h.rest(DOWN, OK, 0) && !h.rest(UP, OK, 0), "the next one goes on again");
        h.take(OK);
        truth(!h.rest(DOWN, OK, 0) && !h.rest(UP, OK, 0), "a release that got lost doesn't cost the next press");

        String l = src("LastMinute.java"), s = src("HomeButtonService.java"), key = cut(l, "    boolean key(KeyEvent e) {", "\n    }\n");
        truth(ordered(key, "if (held.rest(", "return true;", "if (!asks || !up || !Ambient.opens(", "return false;", "held.take(", "asks = false;", "Sleep.more(service, MORE);", "postDelayed(go, SAID_MS);"), "only OK, once; the line says so and goes");
        h.take(OK);
        truth(h.down() && h.rest(DOWN, OK, 1) && h.down() && h.rest(UP, OK, 0) && !h.down(), "held down until it's let go");
        truth(ordered(cut(l, "    private void leave() {", "\n    }\n"), "if (held.down() && waited++ < 20) U.MAIN.postDelayed(go, 500);", "else away(FADE_MS);") && l.contains("private final Runnable go = this::leave;"), "OK held longer than the line says so: it stays for the release, or the film would get that");
        truth(l.contains("TYPE_ACCESSIBILITY_OVERLAY") && l.contains("FLAG_NOT_FOCUSABLE") && l.contains("FLAG_NOT_TOUCHABLE"), "the film keeps the remote");
        truth(l.contains("if (!up && ms > 0) return;") && ordered(cut(l, "    private void off() {", "\n    }\n"), "if (removed) return;", "removed = true;", "removeViewImmediate(line);"), "on Home it goes at once, also while it was fading, and only once");
        truth(l.contains("U.MAIN.postDelayed(go, Math.max(0, left) + LATE_MS);"), "it never outlives its minute");
        truth(ordered(cut(s, "    @Override public boolean onKeyEvent(KeyEvent e) {", "\n    }\n"), "watchVolume(e);", "fireHome.button(", "if (lastMinute.key(e)) return true;", "if (leaveKeys()) return false;", "case KeyEvent.KEYCODE_HOME:"), "with the fix for holding Volume every other button stays the TV's");
        truth(cut(s, "    private void askForKeys() {", "\n    }\n").contains("boolean leave = leaveKeys() && lastMinute == null;"), "asked for in that minute only");
        String show = cut(s, "    static boolean lastMinute(long at) {", "\n    }\n");
        truth(ordered(show, "if (s == null || homeUp && !HomeActivity.ambientUp) return false;", "if (s.lastMinute != it[0]) return;", "s.lastMinute = null;", "s.askForKeys();", "s.askForKeys();", "return true;", "return false;"), "Home with its buttons, or no service: the TV's own message");
        truth(src("SleepReceiver.java").contains("if (!HomeButtonService.lastMinute(at)) Toast.makeText("), "one or the other, never none");
        equal(3, count(s, "lastMinute.away(0);\n        if (screenRxOn") + count(s, "lastMinute.away(0);\n            } else if") + count(s, "clearCorner();\n        c.getShared"), "gone with the service, with the screen, and when Home comes");
        equal(count(src("HomeActivity.java"), "ambient = ambientUp = "), 3, "Ambient or not: said at each turn");
    }

    // ------------------------------------------------------------------ the screensaver goes on with your film

    /** A picture of w x h: dark, with a lot going on (a chessboard, four points a square) in the parts named. */
    private static int[] scene(int w, int h, float[]... rough) {
        int[] px = new int[w * h];
        for (int i = 0; i < px.length; i++) {
            float x = (i % w + 0.5f) / w, y = (i / w + 0.5f) / h;
            px[i] = 0xFF202020;
            for (float[] r : rough) if (x >= r[0] && x < r[2] && y >= r[1] && y < r[3] && ((int) (x * 48) + (int) (y * 27)) % 2 == 0) px[i] = 0xFFC0C0C0;
        }
        return px;
    }

    /** The clock and the name in Ambient on the calm side (after 1.10.1). */
    private static void calmSide() throws Exception {
        float[] rightLow = {0.6f, 0.6f, 1, 1}, leftLow = {0, 0.6f, 0.4f, 1}, leftHigh = {0, 0, 0.4f, 0.3f}, all = {0, 0, 1, 1};
        List<float[]> none = new ArrayList<>();
        for (int[] size : new int[][] {{480, 270}, {96, 54}, {100, 57}}) {
            int w = size[0], h = size[1];
            for (int turn : new int[] {Calm.LOW, Calm.HIGH}) {
                equal(turn, new Calm(new float[4], Calm.busy(scene(w, h), w, h, none)).place(true, true, turn), "calm everywhere: as it was");
                equal(turn, new Calm(new float[4], Calm.busy(scene(w, h, all), w, h, none)).place(true, true, turn), "the same everywhere: as it was");
                equal(Calm.LEFT, new Calm(new float[4], Calm.busy(scene(w, h, rightLow), w, h, none)).place(true, true, turn), "busy at the bottom right: the clock goes left, the name up");
                equal(Calm.LEFT, new Calm(new float[4], Calm.busy(scene(w, h, rightLow), w, h, none)).place(true, false, turn), "without a name too");
                equal(turn, new Calm(new float[4], Calm.busy(scene(w, h, rightLow), w, h, none)).place(false, true, turn), "no clock: nothing to move for");
                equal(Calm.HIGH, new Calm(new float[4], Calm.busy(scene(w, h, leftLow), w, h, none)).place(true, true, turn), "busy at the bottom left: the name goes up, the clock stays");
                equal(Calm.LOW, new Calm(new float[4], Calm.busy(scene(w, h, leftHigh), w, h, none)).place(true, true, turn), "busy at the top left: the name goes down");
                equal(turn, new Calm(new float[4], Calm.busy(scene(w, h, rightLow, leftLow, leftHigh), w, h, none)).place(true, true, turn), "nowhere better: it stays");
            }
        }
        // a face counts more than anything else
        List<float[]> right = new ArrayList<>(), left = new ArrayList<>(), middle = new ArrayList<>();
        right.add(Calm.face(400, 200, 30, 480, 270));
        left.add(Calm.face(60, 200, 30, 480, 270));
        middle.add(Calm.face(240, 100, 30, 480, 270));
        for (int turn : new int[] {Calm.LOW, Calm.HIGH}) {
            equal(Calm.LEFT, new Calm(new float[4], Calm.busy(scene(480, 270), 480, 270, right)).place(true, true, turn), "a face under the clock: it goes left");
            equal(Calm.LEFT, new Calm(new float[4], Calm.busy(scene(480, 270, leftLow), 480, 270, right)).place(true, true, turn), "also when much goes on there");
            equal(Calm.HIGH, new Calm(new float[4], Calm.busy(scene(480, 270), 480, 270, left)).place(true, true, turn), "a face at the bottom left: the name goes up");
            equal(turn, new Calm(new float[4], Calm.busy(scene(480, 270), 480, 270, middle)).place(true, true, turn), "a face in the middle is in nobody's way");
        }
        float[] face = Calm.face(240, 100, 30, 480, 270);
        truth(face[0] < 0.5f && face[2] > 0.5f && face[1] < 100 / 270f && face[3] - 100 / 270f > 100 / 270f - face[1], "from the eyes: further down than up, the chin is there");
        // a random picture never gives a place there isn't, and the clock never goes for less than it's worth
        java.util.Random dice = new java.util.Random(5);
        for (int i = 0; i < 20_000; i++) {
            float[] b = {dice.nextFloat() * 0.2f, dice.nextFloat() * 0.2f, dice.nextFloat() * 0.2f, dice.nextFloat() * 0.2f};
            Calm c = new Calm(new float[4], b);
            boolean clock = dice.nextBoolean(), name = dice.nextBoolean();
            int turn = dice.nextInt(2), at = c.place(clock, name, turn);
            float low = (clock ? b[0] : 0) + (name ? b[2] : 0), high = (clock ? b[0] : 0) + (name ? b[3] : 0), other = (clock ? b[1] : 0) + (name ? b[3] : 0);
            truth(at == Calm.LOW || at == Calm.HIGH || at == Calm.LEFT, "one of the three");
            truth((at == Calm.LEFT) == (Math.min(low, high) - other >= Calm.CLOCK), "the clock goes when that's clearly calmer, and only then");
            if (at != Calm.LEFT && at != turn) truth((at == Calm.LOW ? high - low : low - high) >= Calm.NAME, "and the name's turn is only skipped for a calmer one");
        }
        equal("[false, true, true] [false, false, true]", Arrays.toString(new boolean[] {Calm.nameOnTop(0), Calm.nameOnTop(1), Calm.nameOnTop(2)}) + " "
                + Arrays.toString(new boolean[] {Calm.clockLeft(0), Calm.clockLeft(1), Calm.clockLeft(2)}), "the name is never where the clock is");
        equal(Calm.HIGH, Calm.NONE.place(true, true, Calm.HIGH), "nothing known: as it was");
        // wired in, in both
        String d = src("AmbientDream.java"), h = src("HomeActivity.java"), c = src("Calm.java");
        truth(ordered(cut(d, "    private void stand(Nuvio.Item item, Calm look, int fadeMs, int known) {", "\n    }\n"), "known >= 0 ? known : look.place(clockBox != null, name,", "credit.show(item, fadeMs, Calm.nameOnTop(place));", "fade.stands(place, name);"), "the name, the clock and the fades: one place");
        truth(ordered(cut(d, "    private void placeClock(boolean animate) {", "\n    }\n"), "left = !alone && !coverUp() && Calm.clockLeft(place);", "(left ? 0 : roomX)", "left ? Gravity.START : Gravity.END;"), "the screensaver's clock: at the left, on its left edge; beside an album cover never");
        truth(ordered(cut(h, "    private void standClock() {", "\n    }\n"), "Calm.clockLeft(ambientPlace) && !coverUp();", "left == clockLeft) return;", "clockSide(left);", "alpha(0f)", "clockSide(", "if (ambient) ambientOverlay.animate().alpha(0.80f)"), "Home's: out, over and in");
        truth(cut(h, "        ambientCover = new AmbientCover(this, root, up -> {", "        });\n").contains("standClock();"), "back to the right when the album cover comes");
        truth(cut(h, "    static AmbientDream.From handOver(long now) {", "\n    }\n").contains("h.ambient ? h.ambientPlace : -1"), "the screensaver goes on where Home had them");
        String goOn = cut(d, "    private void goOn(From home) {", "\n    }\n");
        truth(ordered(goOn, "if (home.place >= 0) place = home.place;", "placeClock(false);", "Math.max(wait, LOOK_MS)", "stand(shown, need, GO_MS, home.place);", "placeClock(before == null || before.getAlpha() < 1f);", "beforeGoes.run();"), "the clock stands right before Home's look goes; later it never jumps");
        truth(ordered(cut(c, "    private static List<float[]> faces(Bitmap small) {", "\n    }\n"), "if (!finds) return out;", "catch (Throwable t)", "finds = false;"), "a TV without the finder: only what goes on counts");
    }

    private static void screensaverGoesOn() throws Exception {
        for (long been : new long[] {-2_000, 0, 1, 7_000, 14_000, 21_000, 27_999, 28_000, 100_000}) {
            long on = HeroWall.goneOn(been, 28_000, 48_000);
            if (been <= 0) equal(been, on, "still resting: as long to go");
            else truth(Math.abs((been % 28_000) / 28_000d - (on % 48_000) / 48_000d) < 0.0001 && on >= 0 && on <= 48_000, "the same place in its round: " + been + " " + on);
        }
        String d = src("AmbientDream.java"), h = src("HomeActivity.java"), build = cut(d, "    private void build() {", "\n    }\n");
        truth(ordered(build, "prefs.getBoolean(U.P_AMBIENT_ART, true)", "from = HomeActivity.handOver(", "wall.goOn(from.wall);", "art.setAlpha(1f);", "artShown = true;", "clockBox", "before.setImageBitmap(from.look);", "setContentView(r);"), "Home's picture is there before the first frame, its look over it");
        truth(ordered(cut(h, "    static AmbientDream.From handOver(long now) {", "\n    }\n"), "h.isDestroyed()", "h.rest != null", "h.wall.current() == null", "!Ambient.overHome(inFront, leftFrontAt, now)) return null;"), "not over another app, nor from a Home without a picture");
        String look = cut(h, "    private Bitmap look() {", "\n    }\n");
        truth(ordered(look, "PixelCopy.request(getWindow(), b,", "done.await(LOOK_MS,", "&& ok[0] ? b : null", "other.quitSafely();") && !look.contains("root.draw("), "off the screen, with its round corners, and never waited for long");
        truth(cut(d, "    private void start() {", "\n    }\n").contains("if (!artShown) nextArt(); // else"), "your film has its minute first");
        truth(ordered(cut(d, "    private void goOn(From home) {", "\n    }\n"), "shown = home.film == null ? null : home.film.it;", "seenFilms.add(home.film, 1);", "U.MAIN.postDelayed(beforeGoes,", "stand(shown, need, GO_MS, home.place);", "fade.show(need, GO_MS);"), "its name comes, OK opens it, Left finds it again");
        truth(ordered(cut(d, "    private boolean turn(int by) {", "\n    }\n"), "if (rest != null) return false;", "if (coverUp()) return cover.skip(by);", "< 2) return false;", "turnBy = by;", "nextArt();", "removeCallbacks(minute);", "postDelayed(minute, Ambient.ART_MS);"), "nothing to turn to: any button ends it");
        String keys = cut(d, "    @Override public boolean dispatchKeyEvent(KeyEvent e) {", "\n    }\n");
        truth(ordered(keys, "if (!dreaming) return;", "if (side.rest(", "ours[0] = true;", "press == Ambient.TURNS", "ours[0] = turn(", "if (ours[0]) side.take("), "the rest of that press doesn't end it either");
        truth(cut(d, "    private void stop() {", "\n    }\n").contains("beforeGone();") && cut(d, "    private void beforeGone() {", "\n    }\n").contains("was.setImageBitmap(null);") && ordered(cut(d, "    private void beforeGone() {", "\n    }\n"), "ImageView was = before;", "before = null;", "was.animate().cancel();"), "Home's look isn't kept, nor taken away twice");
        truth(d.contains("return ours[0] || super.dispatchKeyEvent(e);"), "a button taken here never reaches Android, which would end it");
        truth(ordered(cut(src("HeroWall.java"), "    void goOn(HeroWall other) {", "\n    }\n"), "setTone(other.tone);", "starts(now - goneOn(been, cycle(other.driftMs), cycle(driftMs)));", "place(n, been, cycle(other.driftMs), other.getWidth(), other.getHeight());"), "the picture stands where it stood on Home, in the same evening light, and goes on from there");
        truth(ordered(cut(src("HeroWall.java"), "    private final Runnable driftTick = new Runnable() {", "\n    };\n"), "if (getWidth() == 0) {", "return;", "place(driftView"), "not moved before it has a size: it would jump");
        equal(2, count(d, "HomeActivity.trendKey(") , "never the same film twice in a row");
        equal(Ambient.TURNS, Ambient.press(DOWN, LEFT, 0), "Left turns");
        equal(Ambient.TURNS, Ambient.press(DOWN, RIGHT, 0), "Right too");
    }

    // ------------------------------------------------------------------ the right film in Nuvio

    private static void rightFilm() throws Exception {
        String nuvio = "com.nuvio.tv", other = "com.nuvio.tv.test", dune = "nuvio://tmdb/movie/438631", smurfs = "nuvio://tmdb/movie/936108";
        RefreshRegression.MapPrefs p = prefs();
        truth(!LastLists.otherPage(p, nuvio, dune), "the first title: as before");
        LastLists.went(p, nuvio, dune, false);
        LastLists.back(p, true);
        LastLists.back(p, false); // Home is in front right after
        truth(LastLists.otherPage(p, nuvio, smurfs), "left with Home, then another film: afresh");
        truth(!LastLists.otherPage(p, nuvio, dune), "the same film: it's still open");
        truth(!LastLists.otherPage(p, nuvio, null), "Nuvio itself, or a film's streams: as before");
        truth(!LastLists.otherPage(p, other, smurfs), "another Nuvio has nothing open");
        LastLists.went(p, "com.netflix.ninja", null, false);
        LastLists.back(p, false);
        truth(LastLists.otherPage(p, nuvio, smurfs), "something else in between, left with Back: that page is still open");
        LastLists.went(p, nuvio, smurfs, true);
        truth(!LastLists.otherPage(p, nuvio, dune), "nothing is asked while it's in front");
        LastLists.back(p, true);
        truth(LastLists.otherPage(p, nuvio, dune) && !LastLists.otherPage(p, nuvio, smurfs), "and now this one is open");
        LastLists.went(p, nuvio, null, false);
        LastLists.back(p, true);
        truth(LastLists.otherPage(p, nuvio, dune), "Nuvio itself in between, left with Home: still");
        LastLists.went(p, nuvio, null, false);
        LastLists.back(p, false);
        truth(!LastLists.otherPage(p, nuvio, dune), "left with Back: nothing is open any more");
        LastLists.went(p, nuvio, dune, false);
        LastLists.back(p, false);
        LastLists.back(p, true); // Home pressed on Home
        truth(!LastLists.otherPage(p, nuvio, smurfs), "Back, and then Home on Home: closed is closed");
        LastLists.went(p, nuvio, dune, false);
        LastLists.back(p, true);
        LastLists.went(p, nuvio, null, true);
        truth(!LastLists.otherPage(p, nuvio, smurfs), "started afresh for someone else: nothing of before is left");
        p = prefs();
        LastLists.went(p, nuvio, dune, false);
        LastLists.went(p, "org.videolan.vlc", null, false); // a button of the remote with an app as its job, over Nuvio
        LastLists.back(p, true);
        truth(LastLists.otherPage(p, nuvio, smurfs), "another app opened over it: that page is still open");
        p = prefs();
        LastLists.went(p, nuvio, dune, false);
        LastLists.front(p, nuvio);
        LastLists.front(p, "com.netflix.ninja"); // the TV's own list of apps
        LastLists.back(p, false);
        truth(LastLists.otherPage(p, nuvio, smurfs), "Back out of an app the TV opened: Nuvio's page is still open");
        LastLists.went(p, nuvio, dune, false);
        LastLists.front(p, "org.videolan.vlc");
        LastLists.front(p, nuvio);
        truth(!LastLists.otherPage(p, nuvio, smurfs), "Nuvio is in front again: nothing is asked");
        LastLists.back(p, false);
        truth(!LastLists.otherPage(p, nuvio, smurfs), "a player in between, back in Nuvio, then Back: closed");
        LastLists.went(p, nuvio, dune, false);
        LastLists.front(p, "org.videolan.vlc");
        LastLists.front(p, nuvio);
        LastLists.back(p, true);
        truth(LastLists.otherPage(p, nuvio, smurfs), "and left with Home: open");
        LastLists.front(p = prefs(), "com.netflix.ninja");
        truth(p.m.isEmpty(), "no Nuvio, nothing noted");
        String a = src("Apps.java"), h = src("HomeActivity.java");
        truth(cut(a, "    static void noteFront(", "\n    }\n").contains("if (!pkg.equals(c.getPackageName()) && !HomeButtonService.homeUp) LastLists.front(LastLists.prefs(c), pkg);"), "an app you open, over another one; not a window that's told late, over Home");
        truth(ordered(cut(a, "    private static void go(", "\n    }\n"), "LastLists.fresh(c, nuvio) || LastLists.otherPage(", "FLAG_ACTIVITY_CLEAR_TASK", "c.startActivity(i, grow);", "LastLists.went(LastLists.prefs(c), LastLists.appIn(i), page, fresh);"), "noted once it has opened");
        truth(cut(h, "    @Override protected void onNewIntent(Intent intent) {", "\n    }\n").contains("LastLists.back(this, true);") && cut(h, "    @Override protected void onResume() {", "\n    }\n").contains("LastLists.back(this, false);"), "the Home button, or Back");
        truth(cut(h, "    @Override protected void onCreate(Bundle b) {", "\n    }\n").contains("if (b == null) LastLists.back(this, true);"), "a Home that Android had taken away: as if with the Home button");
        for (String s : new String[] {"ServiceActivity.java", "AllAppsActivity.java"}) truth(cut(src(s), "    @Override protected void onResume() {", "\n    }\n").contains("LastLists.back(this, false);"), "Back to where it was opened, " + s);
    }

    // ------------------------------------------------------------------ small

    private static void small() throws Exception {
        int h1 = 3600_000;
        truth(Weather.fahrenheit("US", -5 * h1) && Weather.fahrenheit("US", -8 * h1) && Weather.fahrenheit("US", -10 * h1) && Weather.fahrenheit("PR", -4 * h1), "Fahrenheit where they say it");
        truth(!Weather.fahrenheit("US", h1) && !Weather.fahrenheit("US", 0) && !Weather.fahrenheit("US", 9 * h1), "a TV in Europe or Japan set to English (United States)");
        truth(!Weather.fahrenheit("BE", h1) && !Weather.fahrenheit("CA", -5 * h1) && !Weather.fahrenheit("", -5 * h1), "nor anywhere else");
        truth(count(src("U.java"), "getBoolean(P_TEMP_F, false)") == 1 && cut(src("HomeActivity.java"), "    @Override protected void onCreate(Bundle b) {", "\n    }\n").contains("if (first && Weather.fahrenheit("), "only a new Vesper: one that's in use keeps what it shows");
        String h = src("HomeActivity.java");
        equal(1, count(h, "            clickFrom = null; // Android moves it, and clicks\n        }\n        return super.dispatchKeyEvent(e);"), "never two clicks");
        truth(cut(h, "    private void clicked() {", "\n    }\n").contains("if (clickFrom != null && now != null && now != clickFrom) now.playSoundEffect(clickSound);"), "only when the highlight moved");
    }

    // ------------------------------------------------------------------ what fails once (31 Dec 2026)

    private static void oneFaultStaysOne() throws Exception {
        List<String> went = java.util.Collections.synchronizedList(new ArrayList<>());
        String before = Lanes.told();
        java.util.concurrent.ExecutorService one = Lanes.of(1);
        Thread[] on = {null, null};
        one.execute(() -> { on[0] = Thread.currentThread(); throw new OutOfMemoryError("https://secret.example/x"); });
        one.execute(() -> { on[1] = Thread.currentThread(); went.add("next"); });
        one.submit(() -> {}).get(5, java.util.concurrent.TimeUnit.SECONDS);
        equal("[next]", "" + went, "the next job runs");
        truth(on[0] == on[1], "on the same thread: that one didn't end");
        truth(!before.equals(Lanes.told()) && Lanes.told().contains("OutOfMemoryError") && !Lanes.told().contains("secret"), "the bug report names the fault, never its message: " + Lanes.told());
        one.shutdown();
        went.clear();
        Lanes.safe(() -> { throw new IllegalStateException(); }, () -> went.add("told")).run();
        Lanes.safe(() -> went.add("fine"), () -> went.add("not this")).run();
        Lanes.safe(() -> { throw new IllegalStateException(); }, () -> { throw new IllegalStateException(); }).run();
        equal("[told, fine]", "" + went, "who waits for it hears of it, and only then");
        // the newest waits, the ones between don't
        Lanes newest = Lanes.newest();
        java.util.concurrent.CountDownLatch hold = new java.util.concurrent.CountDownLatch(1), begun = new java.util.concurrent.CountDownLatch(1), end = new java.util.concurrent.CountDownLatch(1);
        went.clear();
        newest.execute(() -> { begun.countDown(); try { hold.await(); } catch (InterruptedException ignored) {} });
        begun.await();
        for (String s : "a b c".split(" ")) newest.execute(() -> { went.add(s); if (s.equals("c")) end.countDown(); });
        hold.countDown();
        truth(end.await(5, java.util.concurrent.TimeUnit.SECONDS), "the newest runs");
        equal("[c]", "" + went, "only the newest");
        newest.shutdown();
        // no job of Vesper's own goes past it
        for (File f : new File("launcher/src/com/vesper/home").listFiles()) {
            String t = file(f.getPath());
            String own = f.getName().equals("LiveVideo.java") ? "        RELEASER.execute(Lanes.safe(job, null));" : f.getName().equals("PhoneSetup.java") ? "        } catch (Throwable ignored) {" : null; // these catch it themselves
            if (own != null) truth(t.contains(own) && count(t, "Executors.new") + count(t, "new ThreadPoolExecutor(") == 1, f.getName());
            else if (!f.getName().equals("Lanes.java")) truth(!t.contains("Executors.new") && !t.contains("new ThreadPoolExecutor("), f.getName() + ": its own threads, where one fault ends the Home screen");
        }
    }

    private static void noAnswer() throws Exception {
        Streaming.Silence s = new Streaming.Silence();
        truth(!s.now(5), "nothing asked yet");
        s.none(1000);
        truth(s.now(1000) && s.now(30_999) && !s.now(31_000), "not asked for half a minute");
        s.none(1000);
        s.heard();
        truth(!s.now(1001), "one answer, and it's asked again");
        String st = src("Streaming.java"), got = cut(st, "    private static String get(String url) {", "\n    }\n");
        truth(st.contains("static boolean down(int code) { return code >= 500 || code == 429; }") && ordered(got, "if (down(code)) throw", "SILENCE.heard();", "catch (Throwable t)", "SILENCE.none("), "a server in trouble doesn't say a film has no synopsis");
        truth(ordered(cut(st, "    private static JSONObject cachedObj(Context c, String url, long maxAgeMs) {", "\n    }\n"), "catch (Throwable notAnAnswer)", "SILENCE.none("), "nor does the sign-in page of a hotel's Wi-Fi");
        byte[] ten = "0123456789".getBytes(StandardCharsets.UTF_8);
        equal("0123456789", Http.text(new java.io.ByteArrayInputStream(ten), 10), "as long as it may be");
        boolean[] shut = {false};
        try {
            Http.text(new java.io.ByteArrayInputStream(ten) { @Override public void close() { shut[0] = true; } }, 9);
            truth(false, "longer");
        } catch (java.io.IOException e) { truth(shut[0], "and let go of"); }
        // Continue watching: with what's saved first, and only then what TMDB says now
        String h = src("HomeActivity.java"), read = cut(h, "    private void readNuvio(", "\n    }\n");
        truth(h.contains("(up == null ? U.HERE : U.IO).execute(() -> readNuvio(no, from, by, forProfile, forRestore, forRev, quiet, fill, new Streaming.Look(up != null), up));"), "never behind a download");
        final String wizard = file("launcher/src/com/vesper/home/SetupActivity.java"), adds = cut(wizard, "private void addLists(Page p) {", "\n    }\n");
        truth(!adds.contains("wait(") && !adds.contains("busy = ") && ordered(adds, "if (busy || adding == p) return;", "U.go(U.IO,", "if (gone()) return;", "if (page == p) {", "else go(true);"), "while lists are added Back and Skip work, and what comes later moves no other page");
        truth(ordered(cut(file("launcher/src/com/vesper/home/SettingsActivity.java"), "@Override public void onBackPressed() {", "\n    }\n"), "whatsNew.handleBack()", "glassMenu.handleBack()", "closeAvatarOverlay()", "closePhoneSetup()"), "a question on top of the code for your phone: Back answers that one first");
        truth(file("launcher/src/com/vesper/home/DetailsSheet.java").contains("personCreditsScroll.setFocusable(false);"), "an actor without films: Down doesn't go into an empty strip");
        truth(ordered(cut(file("launcher/src/com/vesper/home/GuideActivity.java"), "@Override public boolean dispatchKeyEvent(KeyEvent e) {", "\n    }\n"), "if (e.getKeyCode() == KeyEvent.KEYCODE_BACK && e.getRepeatCount() > 0) return true;", "super.dispatchKeyEvent(e)"), "a held Back in the TV Guide is one step, in its search field too");
        truth(ordered(cut(file("launcher/src/com/vesper/home/SettingsActivity.java"), "mine.moved = new Runnable() {", "\n        };"), "if (phoneSetup != mine) return;", "glassMenu.isOpen()) U.MAIN.postDelayed(this, 500);", "else showPhoneSetup(what);"), "a new code for your phone waits for the question over it");
        final String theApp = file("launcher/src/com/vesper/home/App.java"), menu = cut(h, "private void showTitleMenu(", "\n    }\n"), page = file("launcher/src/com/vesper/home/SettingsActivity.java");
        truth(theApp.contains("onReceive(android.content.Context c, android.content.Intent i) { U.clearNuvioCache(); }\n            }, Apps.onDrive());"), "a player on a USB drive comes or goes while Home is away: Auto picks again");
        truth(menu.contains("final Nuvio.Item there = findInContinue(it);") && menu.contains("there != null && !TextUtils.isEmpty(there.pkg) ? there.pkg : U.playerPkg(this)"), "a film you hold in the picture at the top: the menu names the app it opens");
        truth(ordered(page, "if (NuvioConnect.aside(this) || NuvioConnect.source(this) != null) {", "if (s.pkg != null) otherCw += s.titles;", "nuvioCount += s.titles;", "app = s.name;"), "Settings counts Simkl's and MDBList's titles too");
        truth(ordered(read, ".equals(shown)) return;", "applyNuvioResult(", "cwUp = row + (up == null ? \"\" : up.key());", "if (look.more) U.IO.execute(() -> readNuvio(", "new Streaming.Look(true), now));"), "shown, then asked");
        truth(ordered(read, "accountNews = true;", "if (shown != null) nuvioSig = null;", "return;"), "a second look that came at a bad moment isn't forgotten");
        truth(ordered(cut(h, "    private void backOnline() {", "\n    }\n"), "Streaming.SILENCE.heard();", "nuvioQuiet = true;", "readAgain(cwUp);"), "back on the internet: Continue watching too");
        String up = cut(src("Streaming.java"), "    private static JSONObject lookUp(", "\n    }\n");
        truth(ordered(up, "if (look.ask) return", "\n        look.more |= !Silence.fresh(", "return savedObj(c, url);"), "the first look asks nobody");
        String ids = cut(src("Streaming.java"), "    static String[] imdbNumbers(", "\n    }\n"), because = cut(src("Streaming.java"), "    static Nuvio.Item becauseYouWatched(", "\n    }\n");
        truth(ordered(ids, "if (look.ask) got = cachedObjAll(", "else for", "look.more |= (got[i] = savedObj(") && because.contains("5, unsure, look);") && because.contains("|| !look.ask && !unsure.isEmpty()) return null;"), "nor for what you've seen");
        String svc = src("ServiceActivity.java");
        truth(ordered(cut(svc, "    @Override protected void onStart() {", "\n    }\n"), "Streaming.SILENCE.heard();", "details.backOnline();", "online.start();") && cut(svc, "    @Override protected void onStop() {", "\n    }\n").contains("online.stop();"), "a film's page over a service's page asks again too");
    }

    private static void askedAgain() throws Exception {
        long min = 60_000L, t = 500 * min;
        truth(!GuideActivity.loadDue(0, t, 1, true, 9 * min), "the first load is still on its way");
        truth(!GuideActivity.loadDue(t, t + 64_000, 1, true, 0) && GuideActivity.loadDue(t, t + 65_000, 1, true, 0), "nothing on screen: every minute, also while someone presses");
        truth(!GuideActivity.loadDue(t, t + 119_000, 1, false, 9 * min) && GuideActivity.loadDue(t, t + 2 * min, 1, false, 9 * min), "something missed: after two minutes");
        truth(!GuideActivity.loadDue(t, t + 2 * min, 1, false, 59_000), "not under your fingers");
        truth(!GuideActivity.loadDue(t, t + 59 * min, 0, false, 9 * min) && GuideActivity.loadDue(t, t + 60 * min, 0, false, 9 * min), "all there: every hour");
        truth(!GuideActivity.loadDue(t, t + 59 * min, 0, true, 9 * min), "really none: no hurry");
        long[] on = {2, 4, 8, 16, 32, 60, 60}, off = {65, 130, 260, 300, 300, 300, 300};
        for (int i = 0; i < 7; i++) {
            truth(!GuideActivity.loadDue(t, t + on[i] * min - 1, i + 1, false, 9 * min) && GuideActivity.loadDue(t, t + on[i] * min, i + 1, false, 9 * min), "a service that's down: less and less often, " + i);
            truth(!GuideActivity.loadDue(t, t + off[i] * 1000 - 1, i + 1, true, 0) && GuideActivity.loadDue(t, t + off[i] * 1000, i + 1, true, 0), "with nothing on screen too, " + i);
        }
        String g = src("GuideActivity.java");
        truth(ordered(cut(g, "    private void load() {", "\n    }\n"), "misses = loadMissed ? misses + 1 : 0;", "loadMissed = false;") && ordered(cut(g, "    private final Runnable backTask = () -> {", "\n    };\n"), "Playlist.again();", "misses = 0;", "loadMissed = busy();", "if (!loadMissed) loadAgain();"), "counted, and forgotten when the internet is back");
        for (String good : new String[] {"[]", " [1]\n", "{\"a\":1}"}) truth(GuideActivity.whole(good), good);
        for (String bad : new String[] {null, "", "null", "<html>sign in</html>", "[{\"a\":", "{\"a\":[1]", "]["}) truth(!GuideActivity.whole(bad), "not a list: " + bad);
        equal(-50L, Playlist.trying(0, 50), "a guide begins to download");
        equal(90L, Playlist.trying(-50, 90), "the last one didn't end either: it rests after this one");
        equal(120L, Playlist.trying(90, 120), "and still");
        truth(!Addons.shelfDue(t, t + Addons.FIRST_RETRY_MS - 1, true) && Addons.shelfDue(t, t + Addons.FIRST_RETRY_MS, true), "a list that isn't there yet: soon");
        truth(!Addons.shelfDue(t, t + Addons.FIRST_RETRY_MS, false) && Addons.shelfDue(t, t + Addons.SHELF_CHECK_MS, false), "all there: as ever");
        truth(!HomeActivity.artRests(null, t) && HomeActivity.artRests(t, t) && HomeActivity.artRests(t, t + 5 * min - 1) && !HomeActivity.artRests(t, t + 5 * min), "a picture that failed: again after five minutes");
        // the dock is changed while an app is away for a moment
        java.util.function.Predicate<String> there = p -> !p.equals("usb");
        equal("[a, usb, b, c]", "" + Apps.withAway(Arrays.asList("a", "b", "c"), "a,usb,b", there), "it keeps its place");
        equal("[b, a, usb]", "" + Apps.withAway(Arrays.asList("b", "a"), "a,usb,b", there), "after the one it came after");
        equal("[usb, a]", "" + Apps.withAway(Arrays.asList("a"), "usb, a,", there), "at the start");
        equal("[a]", "" + Apps.withAway(Arrays.asList("a"), "a,b", there), "one you took out stays out");
        equal("[a]", "" + Apps.withAway(Arrays.asList("a"), null, there), "never ordered");
        StringBuilder gone = new StringBuilder();
        for (int i = 0; i < 300; i++) gone.append("x").append(i).append(',');
        truth(Apps.withAway(new ArrayList<>(), gone.toString(), p -> false).size() < 100, "no endless list of apps that are gone");
        List<String> ten = Arrays.asList("a", "b", "c", "d", "e", "f", "g", "h", "i", "new");
        equal("" + ten, "" + Apps.withAway(ten, "a,usb,b,c,d,e,f,g,h,i", there), "a full dock: the one you just picked stays, not the one on the drive");
        equal("[a, usb, b, c, d, e, f, g, h, i]", "" + Apps.withAway(ten.subList(0, 9), "a,usb,b,c,d,e,f,g,h,i", there), "nine, and there's its place");
        // a sign-in that can't be opened
        String n = "a check's own " + System.nanoTime();
        truth(SignIn.lost(n, new java.io.FileNotFoundException()) && SignIn.lost(n, new javax.crypto.AEADBadTagException()), "gone for good");
        int tries = 1;
        while (!SignIn.lost(n, new java.security.KeyStoreException())) tries++;
        equal(20, tries, "Android's key store isn't awake yet: that's no sign-out, until it never is");
        truth(!SignIn.lost(n + "b", new java.security.KeyStoreException()), "each its own");
    }

    private static void noRoomLeft() throws Exception {
        long mb = 1L << 20;
        equal(256 * mb, Img.Disk.room(100 * mb, 4000 * mb), "enough room");
        equal(150 * mb, Img.Disk.room(100 * mb, 250 * mb), "200 MB stays free");
        equal(48 * mb, Img.Disk.room(100 * mb, 0), "a full TV: little, but TMDB's answers fit");
        equal(4 * mb + 2_000_000, Backup.room(1_000_000), "what a backup needs");
        String b = src("Backup.java");
        truth(ordered(cut(b, "    static String restoreJson(Context c, String rawJson, char[] passphrase)", "\n    }\n"), "validate(c, root, shared);", "getUsableSpace() < room(rawJson.length())", "restoreLocked("), "looked at before anything is cleared");
        String r = cut(b, "    private static int restoreLocked(", "\n    }\n"); // what it does on a TV that turns out to be full is run in nuvio_connect_probe.py
        for (String l : r.split("\n")) if (l.contains(".commit()")) truth(l.contains("kept &= "), "each write counts: " + l.trim());
        String w = src("Watchlist.java");
        equal(2, count(w, "r == Result.NO_ROOM) Say.show(c, Tr.s(R.string.tv_full)"), "both say so");
        String one = src("OneList.java"), keep = cut(one, "    private static boolean keep(", "\n    }\n");
        equal(0, count(one, "Watchlist.Result.REMOVED : Watchlist.Result.FAILED"), "with one list for Nuvio and Vesper too");
        equal(2, count(one, "Watchlist.Result.REMOVED : Watchlist.Result.NO_ROOM"), "both ways to remove");
        truth(ordered(keep, "yours.edit().putString(Watchlist.PREF_KEY, was).apply();", "return false;", "nuvios.edit().putString(LIST + person, knew).apply();", "return false;"), "and it stays as it was");
    }

    /** What Codex found in the repairs themselves (31 Dec). */
    private static void onceMore() throws Exception {
        truth(Img.Disk.full(new java.io.IOException("write failed: ENOSPC (No space left on device)")) && Img.Disk.full(new java.io.IOException("No space left on device")) && Img.Disk.full(new Exception("x", new java.io.IOException("open failed: ENOSPC")))
                && !Img.Disk.full(new java.io.IOException("timeout")) && !Img.Disk.full(new Exception()) && !Img.Disk.full(null), "a full TV, and nothing else"); // the picture itself is fetched again in sharper_probe.py
        String set = src("PhoneSetup.java"), search = src("SearchSheet.java"), det = src("DetailsSheet.java"), home = src("HomeActivity.java"), guide = src("GuideActivity.java");
        truth(cut(set, "    private synchronized void look() {", "\n    }\n").contains("else U.MAIN.post(() -> { if (running) moved.run(); });") && ordered(cut(set, "    synchronized void stop() {", "\n    }\n"), "running = false;"), "a phone page that's closed stays closed");
        String read = cut(home, "    private void readNuvio(", "\n    }\n");
        truth(ordered(read, "lookedUpAt = System.currentTimeMillis();", "if (look.more) U.IO.execute(", "new Streaming.Look(true), now)") && ordered(cut(home, "    private final Runnable idleTick = new Runnable() {", "\n    };\n"), "if (!started) return;", "if (!ambient && cwUp != null && Math.abs(System.currentTimeMillis() - lookedUpAt) >= LOOK_AGAIN_MS) {", "nuvioQuiet = true;", "readAgain(cwUp);", "U.MAIN.postDelayed(this, 10000);"), "what TMDB didn't answer is asked again while Home stays up, also when nothing in the row changes");
        truth(cut(home, "    private void readAgain(final String up) {", "\n    }\n").contains("if (up != null) lookedUpAt = nuvioAt;") && HomeActivity.LOOK_AGAIN_MS >= 5 * 60_000L && HomeActivity.LOOK_AGAIN_MS <= 30 * 60_000L, "and that one counts too");
        truth(ordered(cut(search, "    private void performSearch() {", "\n    }\n"), "shownQuery = q;", "askedAt = Online.times;", "Streaming.searchMulti(") && ordered(cut(search, "    private void renderTmdbResults(", "\n    }\n"), "if (res.noAnswer && askedAt != Online.times) {", "Streaming.SILENCE.heard();", "performSearch();", "return;", "noAnswer = res.noAnswer;"), "the internet came back while Search was still waiting: once more");
        truth(ordered(cut(det, "    private void ask(final Nuvio.Item it, final int token) {", "\n    }\n"), "askedAt = Online.times;", "U.IO.execute(") && ordered(cut(det, "    private void noDetails(", "\n    }\n"), "if (noAnswer && askedAt != Online.times) {", "Streaming.SILENCE.heard();", "ask(it, loadToken);", "return;", "unanswered = "), "and a film's page");
        truth(guide.contains("public void run() { zone(); clock.setText(") && cut(guide, "    private void zone() {", "\n    }\n").contains("{HM24, HM12, DAY}) t.setTimeZone(java.util.TimeZone.getDefault());"), "the guide's times follow the TV's time zone while it's open");
        truth(cut(home, "    private void applyReducedMotion() {", "\n    }\n").contains("if (detailsSheet != null) detailsSheet.still(on);") && ordered(src("ServiceActivity.java"), "wall.setDriftOff(Motion.reduced(this)); // switched", "if (details != null) details.still(Motion.reduced(this));") && det.contains("void still(boolean on) { pics.setDriftOff(on); }"), "Reduced motion, with a film's page open");
    }

    private static void wrongClock() throws Exception {
        long h = 3600_000L, now = 900_000 * h;
        truth(Streaming.Silence.fresh(now - h, now, 2 * h) && !Streaming.Silence.fresh(now - 2 * h, now, 2 * h) && !Streaming.Silence.fresh(0, now, Long.MAX_VALUE), "by its age");
        truth(Streaming.Silence.fresh(now + 59_000, now, h) && !Streaming.Silence.fresh(now + 60_000, now, h), "one from the future isn't new");
        truth(Playlist.rests(now, now, h) && Playlist.rests(now - h + 1, now, h) && !Playlist.rests(now - h, now, h) && !Playlist.rests(0, now, Long.MAX_VALUE), "a while");
        truth(!Playlist.rests(now + 1, now, h), "and never because the clock was ahead");
        truth(Weather.known(now - 6 * h + 1, now) && !Weather.known(now - 6 * h, now) && Weather.known(now + 60_000, now) && !Weather.known(now + 60_001, now) && !Weather.known(0, now), "a temperature of today");
        truth(Updater.wished(now, now) && Updater.wished(now - 12 * h + 1, now) && !Updater.wished(now - 12 * h, now) && !Updater.wished(now + 1, now) && !Updater.wished(0, now), "an update asked for half a day ago isn't asked for");
        truth(!Updater.due(now, now) && !Updater.due(now - 6 * h + 1, now) && Updater.due(now - 6 * h, now) && Updater.due(now + 1, now) && Updater.due(0, now), "looking for an update: every six hours, and when the clock was ahead");
        equal(2, count(cut(src("HomeActivity.java"), "    private boolean weatherDue() {", "\n    }\n"), "Math.abs(now - weather"), "the weather too");
        truth(cut(src("HomeActivity.java"), "    private void hideWeather() {", "\n    }\n").contains("lastWeatherCode = -1;") && src("SettingsActivity.java").contains("|| !Weather.known(prefs)) return lab;"), "no rain from yesterday");
        String set = src("SettingsActivity.java"), resume = cut(set, "    @Override protected void onResume() {", "\n    }\n");
        truth(ordered(resume, "inFront = true;", "if (Updater.wished(this)) {", "canRequestPackageInstalls()) Updater.askNow(", "else if (!wasThere) U.MAIN.post(this::mayInstall);"), "an update that came in while you were elsewhere: Android's question, or how to allow it");
        truth(set.contains("final boolean in = Updater.waits(this);") && set.contains("if (in || Updater.isDownloading()) return;"), "never both at once");
        truth(ordered(cut(set, "    private void notIn() {", "\n    }\n"), "if (pressedOnHome && hasUpdate() && !Updater.isDownloading()) startInAppUpdate();", "pressedOnHome = false;"), "the file is gone: downloaded again, once");
        truth(ordered(cut(set, "public void onNeedPermission() {", "\n            }\n"), "if (!isFinishing() && !isDestroyed()) refreshAll();", "if (front != null) front.mayInstall();") && ordered(cut(set, "protected void onPause() {", "\n    }\n"), "inFront = false;", "front = null;"), "asked in the Settings you see, not in the one that was closed meanwhile");
        truth(ordered(cut(src("Updater.java"), "    static void askNow(", "\n    }\n"), "if (!SettingsActivity.inFront) {", "wish(act, true);", "return;", "launchInstaller(act)"), "never over a film");
        String later = cut(src("Updater.java"), "    private static BroadcastReceiver sessionReceiver(", "\n    }\n"), other = cut(src("Updater.java"), "    private static void installSession(", "\n    }\n");
        truth(ordered(later, "if (what == Meta.ASK) {", "if (!SettingsActivity.inFront) {", "wish(c, true);", "c.unregisterReceiver(this);", "abandon(pi, id);", "return;", "Apps.start(c, ask"), "also when Android only asks once you're watching: asked when you're back (Codex, 1.10.2)");
        truth(ordered(other, "abandon(pi, id);", "if (!SettingsActivity.inFront) wish(app, true);", "else if (!openApk(act)) sayFailed(app);"), "and the old way neither");
    }

    // ------------------------------------------------------------------

    static String src(String name) throws Exception { return file("launcher/src/com/vesper/home/" + name); }

    static String file(String name) throws Exception { return new String(Files.readAllBytes(new File(name).toPath()), StandardCharsets.UTF_8); }

    static String cut(String text, String a, String b) {
        int i = text.indexOf(a);
        if (i < 0 || text.indexOf(a, i + 1) >= 0) throw new AssertionError("not exactly once: " + a);
        int j = text.indexOf(b, i);
        if (j < 0) throw new AssertionError("no end: " + a);
        return text.substring(i, j);
    }

    static int count(String text, String what) {
        int n = 0;
        for (int i = text.indexOf(what); i >= 0; i = text.indexOf(what, i + what.length())) n++;
        return n;
    }

    static boolean ordered(String text, String... parts) {
        int at = 0;
        for (String p : parts) {
            int i = text.indexOf(p, at);
            if (i < 0) { System.err.println("missing or too early: " + p); return false; }
            at = i + p.length();
        }
        return true;
    }

    static void truth(boolean ok, String what) { checks++; if (!ok) throw new AssertionError(what); }

    static void equal(Object want, Object got, String what) { truth(java.util.Objects.equals(want, got), what + ": expected " + want + ", got " + got); }
}
