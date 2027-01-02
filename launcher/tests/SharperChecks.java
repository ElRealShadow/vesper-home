package com.vesper.home;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The second half of 1.10.1: sharper pictures and quiet nights, one group per part. Plain rules are tried here as they
 * are; what only a TV can do is read in the code, and was tried on a pretend TV.
 */
public final class SharperChecks {
    private static int checks;

    public static void main(String[] args) throws Exception {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"));
        Tr.use(RefreshRegression.HostText.read("launcher/res/values/strings.xml"));
        lessWorkAtRest();
        sharpEverywhere();
        anotherPicture();
        rest();
        tvSettings();
        albumCover();
        smallRepairs();
        collage();
        System.out.println("PASS sharper pictures, quiet nights: " + checks + " checks");
    }

    // ------------------------------------------------------------------ part 7: less work while the picture drifts

    private static void lessWorkAtRest() throws Exception {
        String wall = src("HeroWall.java"), glass = src("Glass.java");
        String drift = cut(wall, "private final Runnable driftTick", "\n    };\n");
        truth(drift.contains("Glass.drifted();") && !drift.contains("markDirty"), "a picture that drifts on isn't a new one for the glass");
        equal(5, count(wall, " dirty();") + count(wall, "a -> dirty())"), "a fade, a tone, letting go and drifting switched off still are");
        String update = cut(glass, "    static void update() {", "\n    }\n");
        truth(ordered(update, "if (moved && Finish.kind == Finish.CRYSTAL) invalidateAll();", "moved = false;", "if (source == null || inFlight || (!dirty && blurred != null)) return;"),
                "Crystal shows the picture itself in its edges: drawn again from the copy it has, before the look at whether there's a new one");
        truth(!cut(glass, "    static void drifted() {", "}").contains("dirty = true"), "and drifting never asks for a new copy");
    }

    // ------------------------------------------------------------------ part 1: sharp everywhere

    private static String tmdb(String size, String file) { return "https://image.tmdb.org/t/p/" + size + "/" + file; }

    private static void sharpEverywhere() throws Exception {
        equal(1920, Sizes.wallWidth(false), "full HD on every TV with room for it, the Fire TV with its 2 GB too");
        equal(1280, Sizes.wallWidth(true), "but not on a small one");
        equal("w1920_and_h1080_multi_faces", Sizes.wall(1920), "ready-made full HD, not a 4K file");
        equal("w1280", Sizes.wall(1280), "and for the smaller");
        // two full-screen pictures fit in what there is for them on a TV like the Fire TV, now that none is larger than asked
        int all = Img.Budget.kb(Img.Budget.MID, 256 * 1024), big = Img.Split.kb(all, Img.Split.wallKb(1920));
        truth(2 * Img.Split.wallKb(1920) <= big, "two of them stay in memory with 2 GB: " + 2 * Img.Split.wallKb(1920) + " of " + big + " KB");
        truth(2 * Img.Split.wallKb(1920 * 6 / 5) > big, "which they don't at a fifth wider, as was let through until now");
        String load = cut(src("Img.java"), "private static Bitmap loadSync(Context c, String uri, int reqW, boolean download) {", "\n    }\n");
        truth(load.contains("b.getWidth() > (reqW >= Split.BIG_W ? reqW : reqW * 1.2f)"), "so a full-screen one is exactly what was asked");

        // film names
        equal(tmdb("w1280", "a.png"), Sizes.name(tmdb("w500", "a.png")), "a name kept with its older address is sharp too");
        equal(tmdb("w1280", "a.png"), Sizes.name(tmdb("w1280", "a.png")), "a new one stays");
        equal(tmdb("w500", "a.jpg"), Sizes.name(tmdb("w500", "a.jpg")), "a poster isn't a name");
        equal("https://example.org/t/p/w500/a.png", Sizes.name("https://example.org/t/p/w500/a.png"), "another site's own address isn't touched");
        truth(Sizes.name(null) == null && Sizes.size(null) == null && Sizes.size("file:///x/y.png") == null, "nothing: nothing");

        // what comes when TMDB doesn't have the size
        equal(tmdb("original", "a.jpg"), Sizes.instead(tmdb(Sizes.FULL, "a.jpg")), "no full HD: the original");
        equal(tmdb("w500", "a.png"), Sizes.instead(tmdb("w1280", "a.png")), "no large name: as before");
        for (String u : new String[] {tmdb("w1280", "a.jpg"), tmdb("original", "a.jpg"), tmdb("w500", "a.png"), "https://example.org/x.png", null}) truth(Sizes.instead(u) == null, "nothing else to ask for: " + u);
        truth(Sizes.notThere(400) && Sizes.notThere(404), "TMDB says no");
        for (int code : new int[] {200, 301, 401, 403, 429, 500, 503}) truth(!Sizes.notThere(code), code + " isn't that");
        long now = 1_798_600_000_000L;
        truth(!Sizes.isMissing(tmdb(Sizes.FULL, "a.jpg"), now), "believed to be there at first");
        Sizes.missing(tmdb(Sizes.FULL, "a.jpg"), now);
        truth(Sizes.isMissing(tmdb(Sizes.FULL, "b.jpg"), now + Sizes.DAY_MS - 1), "after a no, not asked again for every film");
        truth(!Sizes.isMissing(tmdb(Sizes.FULL, "b.jpg"), now + Sizes.DAY_MS), "until tomorrow");
        truth(!Sizes.isMissing(tmdb("w1280", "b.jpg"), now) && !Sizes.isMissing(tmdb("w1280", "b.png"), now), "and only that size");
        Sizes.missing(tmdb("w1280", "a.png"), now);
        truth(Sizes.isMissing(tmdb("w1280", "z.png"), now) && !Sizes.isMissing(tmdb("w1280", "z.jpg"), now), "a name's size and a picture's are told apart");

        // the same picture in another size, for when it can't be had now
        equal(Arrays.asList(tmdb("original", "a.jpg"), tmdb("w1280", "a.jpg")), Sizes.others(tmdb(Sizes.FULL, "a.jpg"), 1920), "full screen: the original of before, else 1280; never a small one blown up");
        equal(Arrays.asList(tmdb("w1280", "a.png"), tmdb("original", "a.png"), tmdb("w780", "a.png"), tmdb("w500", "a.png")).toString(),
                without(Sizes.others(tmdb("w300", "a.png"), 880), Sizes.FULL).toString(), "a name: the one that's just large enough first");
        truth(Sizes.others(tmdb("w1280", "a.png"), 880).contains(tmdb("w500", "a.png")), "the first start after the update without internet: the name of before");
        truth(Sizes.others("https://example.org/x.jpg", 1920).isEmpty() && Sizes.others(tmdb("w185", "a.jpg"), 185).isEmpty() && Sizes.others(null, 1).isEmpty(), "anything else has none");

        // larger files, not larger names
        equal(0.390625f, LogoFit.asBefore(tmdb("w1280", "a.png"), 1280, 1280), "the 500 of its 1280 pixels");
        equal(1f, LogoFit.asBefore(tmdb("w1280", "a.png"), 420, 420), "a small name comes as small as it is");
        equal(1f, LogoFit.asBefore("https://example.org/x.png", 1280, 1280), "another site's: as before");
        // the same ink in the 500 of before and in the 1280 of now: as large on the screen, up to a pixel of rounding
        int[][] inks = {{500, 60}, {500, 135}, {320, 250}, {180, 60}, {90, 190}, {40, 30}};
        for (int[] k : inks) for (int[] box : new int[][] {{880, 184}, {800, 160}, {680, 100}, {480, 128}}) for (boolean fills : new boolean[] {false, true}) {
            int h = Math.max(k[1] + 20, 140), bw = Math.round(1280f), bh = Math.round(h * 2.56f);
            int[] was = LogoFit.placed(new LogoFit.Fit(0, 0, k[0], k[1], 0, false), 500, h, 1f, 1f, box[0], box[1], fills);
            // the large file is read at the size it's needed in: 1280 for a box from 640 on, 640 for the smaller
            int read = 1280;
            while (read / 2 >= box[0]) read /= 2;
            float up = read / 500f;
            int[] is = LogoFit.placed(new LogoFit.Fit(0, 0, Math.round(k[0] * up), Math.round(k[1] * up), 0, false), read, Math.round(h * up), 1280f / read,
                    LogoFit.asBefore(tmdb("w1280", "a.png"), read, 1280), box[0], box[1], fills);
            truth(Math.abs(was[4] - is[4]) <= 3 && Math.abs(was[5] - is[5]) <= 3, k[0] + "x" + k[1] + " in " + box[0] + "x" + box[1] + ": was " + was[4] + "x" + was[5] + ", is " + is[4] + "x" + is[5]);
        }

        // a picture that's used stays on the TV
        long day = 24L * 3600 * 1000;
        truth(Img.Disk.renews(true, now - day - 1, now) && !Img.Disk.renews(true, now - day, now), "used: counts from today again, once a day");
        truth(!Img.Disk.renews(false, now - 13 * day, now), "a channel's logo or an add-on's poster can change: fetched again after two weeks, as before");

        // every screen asks one place
        String home = src("HomeActivity.java"), film = src("DetailsSheet.java"), dream = src("AmbientDream.java"), service = src("ServiceActivity.java");
        for (File f : new File("launcher/src/com/vesper/home").listFiles()) {
            String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            if (f.getName().equals("Sizes.java")) continue;
            truth(!s.contains("? \"original\" : \"w1280\"") && !s.contains("\"w780\")") && !s.contains("t/p/w500\" + chosen"), f.getName() + " has no size of its own");
        }
        truth(home.contains("WALL_W = Sizes.wallWidth(U.lowRam(this));") && dream.contains("wallW = Sizes.wallWidth(U.lowRam(this));"), "Home and the screensaver: one rule");
        truth(film.contains("Img.sized(pictures[at], HomeActivity.tmdbWallSize()), HomeActivity.WALL_W, Img.Lane.HERO"),
                "a film's page asks for what Home asked for");
        truth(service.contains("Img.sized(it.art(), HomeActivity.tmdbWallSize())"), "so does a service's page");
        truth(home.contains("Img.load(this, Sizes.name(it.logo), V.dp(V.still(440)), Img.Lane.AHEAD"), "the next film's name, ahead, by the address it's shown by");
        truth(cut(src("LogoFit.java"), "    static void name(Context c,", "\n    }\n").contains("final String url = Sizes.name(link);"), "every name on every page");
        truth(src("Streaming.java").contains("String link = \"https://image.tmdb.org/t/p/\" + Sizes.NAME + (isSvg ? "), "and a new one is kept in the large size");
    }

    private static List<String> without(List<String> all, String size) {
        List<String> out = new ArrayList<>();
        for (String s : all) if (!s.contains("/" + size + "/")) out.add(s);
        return out;
    }

    // ------------------------------------------------------------------ part 3: another picture

    /** Home while you choose: what it was asked, and the pictures that come when the check says so. */
    private static final class House implements PictureChooser.House {
        final List<String> told = new ArrayList<>();
        final java.util.Map<String, java.util.function.Consumer<Boolean>> coming = new java.util.LinkedHashMap<>();
        String up;
        @Override public void show(String address, boolean own, java.util.function.Consumer<Boolean> came) { told.add("show " + address + (own ? " (Vesper's)" : "")); coming.put(address, came); }
        @Override public void where(int at, int all) { told.add((at + 1) + " of " + all); }
        @Override public void ahead(String address) { told.add("ahead " + address); }
        @Override public void keep(String address) { told.add("keep " + address); }
        @Override public void asItWas() { told.add("as it was"); }
        void comes(String address, boolean there) { if (there) up = address; coming.remove(address).accept(there); }
        String told() { String s = String.join(", ", told); told.clear(); return s; }
    }

    private static final int LEFT = 21, RIGHT = 22, OK = 23, BACK = 4, DOWN = 0, UP = 1;

    private static boolean press(PictureChooser c, int code, long now) { return c.key(DOWN, code, 0, now); }

    private static void anotherPicture() throws Exception {
        // the list that's kept
        String s = OtherPicture.with("", "movie/603", "tt0133093", "/a.jpg");
        equal("movie/603 tt0133093 /a.jpg", s, "one line a title");
        equal("/a.jpg", OtherPicture.file(s, "movie/603", null), "by TMDB's number");
        equal("/a.jpg", OtherPicture.file(s, null, "tt0133093"), "by IMDb's: a title of an add-on's list has only that one after a restart");
        truth(OtherPicture.file(s, "tv/603", null) == null, "a series with the same number is another title");
        truth(OtherPicture.file(s, null, null) == null && OtherPicture.file(null, "movie/603", null) == null, "found by name only: nothing");
        s = OtherPicture.with(s, "tv/603", null, "/b.png");
        equal("/b.png", OtherPicture.file(s, "tv/603", null), "both are kept"); equal("/a.jpg", OtherPicture.file(s, "movie/603", null), "each its own");
        s = OtherPicture.with(s, "movie/603", null, "/c.jpg");
        equal("/c.jpg", OtherPicture.file(s, "movie/603", null), "the newest counts"); equal(2, s.split("\n").length, "and takes the older one's place");
        s = OtherPicture.with(s, "movie/7", "tt7", "/d.jpg"); s = OtherPicture.with(s, null, "tt7", null);
        truth(OtherPicture.file(s, "movie/7", "tt7") == null, "Automatic: forgotten, by whichever number it's known");
        equal(s, OtherPicture.with(s, null, null, "/e.jpg"), "without a number nothing is kept"); equal(2, s.split("\n").length, "and the rest stays");
        String many = "";
        for (int i = 1; i <= OtherPicture.MOST + 5; i++) many = OtherPicture.with(many, "movie/" + i, null, "/" + i + ".jpg");
        equal(300, many.split("\n").length, "300 titles at most"); truth(OtherPicture.file(many, "movie/5", null) == null && OtherPicture.file(many, "movie/6", null) != null, "the oldest go first");
        String torn = "movie/1 - /ok.jpg\nnonsense\nmovie/2 - https://example.org/x.jpg\nmovie/3 - /../x.jpg\nmovie/0 - /z.jpg\n\nfilm/4 - /y.jpg\nmovie/5 tt5 /five.webp";
        equal("movie/1 - /ok.jpg\nmovie/5 tt5 /five.webp\ntv/9 - /n.jpg", OtherPicture.with(torn, "tv/9", null, "/n.jpg"), "a line that isn't one of ours (a backup edited by hand) is left out");
        equal("s", Backup.Policy.expectedType(OtherPicture.P), "it comes back from a backup"); truth(Backup.Policy.shouldExportSharedKey(OtherPicture.P, false) && Backup.Policy.shouldRestoreKey(OtherPicture.P), "and goes into one");

        // what you choose from
        List<String> files = new ArrayList<>(); for (int i = 1; i <= 20; i++) files.add("/f" + i + ".jpg");
        String own = tmdb("w1280", "f2.jpg");
        List<String> l = OtherPicture.choices(files, own, null);
        equal(12, l.size(), "twelve at most"); equal(own, l.get(0), "Vesper's own choice first"); equal(tmdb("original", "f1.jpg"), l.get(1), "then the best"); equal(tmdb("original", "f3.jpg"), l.get(2), "its own not twice");
        l = OtherPicture.choices(files, own, "/f19.jpg"); equal(12, l.size(), "still twelve"); equal(tmdb("original", "f19.jpg"), l.get(11), "the one you have now is always there"); equal(own, l.get(0), "with Vesper's first");
        l = OtherPicture.choices(files, own, "/f2.jpg"); equal(2, l.lastIndexOf(tmdb("original", "f2.jpg")), "you keep the very one Vesper takes too: it's there as yours");
        equal(1, OtherPicture.choices(Arrays.asList("/f2.jpg"), own, null).size(), "no other: nothing to choose"); equal(1, OtherPicture.choices(new ArrayList<>(), "https://example.org/x.jpg", null).size(), "nor when TMDB has none");
        equal(2, OtherPicture.choices(Arrays.asList("/f2.jpg"), "https://example.org/x.jpg", null).size(), "an app's own picture, and TMDB's one");

        // choosing
        List<String> p = Arrays.asList("own", "a", "b", "c");
        House h = new House(); PictureChooser c = new PictureChooser(h, p, 0, true);
        equal("1 of 4, ahead a", h.told(), "it opens on the one you have, and fetches the next");
        truth(press(c, RIGHT, 0), "taken"); equal("2 of 4, show a", h.told(), "Right: the next"); h.comes("a", true); equal("ahead b", h.told(), "and the one after it is fetched");
        press(c, OK, 0); equal("keep a", h.told(), "OK keeps it"); truth(c.over(), "done"); press(c, RIGHT, 0); press(c, BACK, 0); c.leave(); equal("", h.told(), "once");
        h = new House(); c = new PictureChooser(h, p, 2, true); h.told(); press(c, BACK, 0); equal("as it was", h.told(), "Back: nothing is kept"); truth(c.over(), "done");
        h = new House(); c = new PictureChooser(h, p, 1, true); h.told(); press(c, LEFT, 0); equal("1 of 4, show own (Vesper's)", h.told(), "Automatic"); press(c, OK, 0); equal("", h.told(), "not kept before you see it"); h.comes("own", true); equal("keep null", h.told(), "Automatic kept: yours is forgotten");
        // fast
        h = new House(); c = new PictureChooser(h, p, 0, true); press(c, RIGHT, 0); press(c, RIGHT, 1); press(c, RIGHT, 2); h.told();
        java.util.function.Consumer<Boolean> late = h.coming.get("a"); h.comes("c", true); equal("", h.told(), "the last one, and there's none after it"); late.accept(true); h.comes("b", false); equal("", h.told(), "a late one changes nothing"); press(c, OK, 9); equal("keep c", h.told(), "the one you see");
        h = new House(); c = new PictureChooser(h, p, 0, true); press(c, LEFT, 0); equal("1 of 4, ahead a", h.told(), "it ends there"); press(c, RIGHT, 0); press(c, RIGHT, 0); press(c, RIGHT, 0); h.comes("c", true); h.told(); press(c, RIGHT, 0); equal("", h.told(), "and there");
        h = new House(); c = new PictureChooser(h, p, 0, true); h.told(); c.key(DOWN, RIGHT, 0, 1000); c.key(DOWN, RIGHT, 1, 1050); c.key(DOWN, RIGHT, 2, 1100); equal("2 of 4, show a", h.told(), "held: not a picture for every repeat"); c.key(DOWN, RIGHT, 3, 1000 + PictureChooser.HELD_MS); equal("3 of 4, show b", h.told(), "but on it goes");
        // it doesn't come
        h = new House(); c = new PictureChooser(h, p, 0, true); press(c, RIGHT, 0); press(c, OK, 0); h.told(); h.comes("a", false); equal("1 of 3", h.told(), "TMDB doesn't have it any more: you're back at the one you see, nothing is kept"); truth(!c.over(), "and you go on"); press(c, RIGHT, 0); equal("2 of 3, show b", h.told(), "it isn't offered again"); h.comes("b", true); h.told(); press(c, OK, 0); equal("keep b", h.told(), "the right one");
        h = new House(); c = new PictureChooser(h, p, 2, false); equal("3 of 4, show b", h.told(), "yours isn't up (Vesper's stood in): it's asked for"); h.comes("b", false); equal("1 of 3, show own (Vesper's)", h.told(), "and it's gone: Vesper's own choice"); h.comes("own", true); equal("ahead a", h.told(), "as from the start");
        h = new House(); c = new PictureChooser(h, p, 0, false); equal("1 of 4, show own (Vesper's)", h.told(), "nothing of this film is up yet"); press(c, RIGHT, 0); h.told(); h.comes("a", false); equal("1 of 3, show own (Vesper's)", h.told(), "you went on, and that one can't be had: its own is asked for again, or the film before it stays up"); press(c, OK, 0); equal("", h.told(), "OK waits for it"); h.comes("own", true); equal("keep null", h.told(), "and keeps what you see");
        h = new House(); c = new PictureChooser(h, p, 0, false); h.told(); h.comes("own", false); equal("1 of 4", h.told(), "no internet: you stay where you are"); press(c, OK, 0); equal("", h.told(), "OK keeps nothing you haven't seen: a picture you chose before isn't forgotten"); press(c, BACK, 0); equal("as it was", h.told(), "and Back works");
        // buttons
        h = new House(); c = new PictureChooser(h, p, 0, true); h.told();
        for (int code : new int[] {19, 20, 82, 84, 3, 131}) { truth(c.key(DOWN, code, 0, 0) && c.key(UP, code, 0, 0), code + ": Home doesn't hear it"); }
        truth(c.key(UP, OK, 0, 0) && c.key(DOWN, OK, 1, 0) && c.key(UP, BACK, 0, 0), "OK still held from the menu, and its release"); equal("", h.told(), "none of them does anything"); truth(!c.over(), "you're still choosing");
        for (int code : new int[] {24, 25, 164, 85, 126, 127}) truth(!c.key(DOWN, code, 0, 0), code + ": volume and music go on");

        // its numbers: only sure ones, and both are kept
        Nuvio.Item sure = new Nuvio.Item(); sure.type = "movie"; sure.tmdbId = 42; equal("movie/42", sure.surePath(), "TMDB's own number"); equal("movie/42", FilmPictures.number(sure), "good for its pictures");
        sure.byName = true; equal(null, sure.surePath(), "a title on your Watchlist that was found by its name"); equal("movie/42", sure.tmdbPath(), "still opens with it"); equal(null, FilmPictures.number(sure), "but no other film's pictures"); sure.imdbId = "tt42"; equal("tt42", FilmPictures.number(sure), "its IMDb number is sure");
        String both = OtherPicture.with("", "movie/42", "tt42", "/a.jpg"); equal("/a.jpg", OtherPicture.file(both, null, "tt42"), "chosen in an add-on's list");
        both = OtherPicture.with(both, "movie/42", null, "/b.jpg"); equal("/b.jpg", OtherPicture.file(both, null, "tt42"), "changed in the Spotlight, where it has no IMDb number: the add-on's list shows the new one"); equal("/b.jpg", OtherPicture.file(both, "movie/42", null), "and the Spotlight");
        both = OtherPicture.with(both, null, "tt42", "/c.jpg"); equal("/c.jpg", OtherPicture.file(both, "movie/42", null), "the other way round too"); equal("", OtherPicture.with(both, "movie/42", null, null), "Vesper's own again: gone in both");

        // on Home
        String home = src("HomeActivity.java");
        truth(cut(home, "    private boolean sheetOpen() {", "\n    }\n").contains("chooser != null"), "the Spotlight and Ambient don't move on");
        truth(cut(home, "    @Override protected void onPause() {", "\n    }\n").contains("if (chooser != null) chooser.leave();"), "another app, or the TV goes to sleep: nothing kept");
        truth(cut(home, "    @Override protected void onNewIntent(Intent intent) {", "\n    }\n").contains("if (chooser != null) chooser.leave();"), "the Home button too");
        truth(ordered(home, "if (chooser != null) chooser.leave(); // before anything it stands on goes", "final HeroState replay = keep ? lastHero : null;"), "and Home built again");
        truth(ordered(cut(home, "    private void setHeroNow(Object key", "\n    }\n"), "if (chooser != null) {", "afterChoosing = new HeroState(key, label, title, logoUrl, line, progress, remaining, art);", "return;", "heroKey = key;"), "another title waits until you're done");
        truth(ordered(cut(home, "    private void chosen() {", "\n    }\n"), "chooser = null;", "spotArm(true);", "boolean same = next.key != null && lastHero != null && next.key.equals(lastHero.key);", "setHeroNow(next.key,", "same ? lastHero.art : next.art, false);"), "and comes then; the same title with the picture it has now, not the one from before");
        String choose = cut(home, "    private void choosePicture(", "\n    }\n"), ask = cut(home, "    private void otherPictures(", "\n    }\n");
        truth(ordered(choose, "pictureTurn++;", "boolean other = was != null && (artComing || !was.equals(lastArt));", "lastArt = was;", "chosen();", "if (other && was.equals(lastArt)) pictureNow(wasOf, was, true, came -> {});"), "Back while the next one is still coming: that one doesn't come up after all, nor when Home changes its colours");
        truth(ordered(cut(home, "    private void pictureNow(", "\n    }\n"), "turn = ++pictureTurn;", "if (token != heroToken || turn != pictureTurn) return;", "postBackdrop(bm, art, title, token, turn, got,", "came.accept(true)"), "nor one you had gone past already; only the one you see is Home's picture");
        truth(ordered(cut(home, "    private void postBackdrop(", "\n    }\n"), "if (turn == 0 ? chooser != null || !art.equals(lastArt) : turn != pictureTurn) return;", "artComing = false;", "if (turn != 0) {", "lastArt = art;", "lastArtTitle = title;", "cameArt = got;", "if (!ambient || !ambientArtShown) showOnWall(", "setTextShade(t);", "setAccent("), "nor one that was only waiting for its colours; and what's written down for Ambient is the one that's up; a late one doesn't take the place of Ambient's, and Home has its colours after it");
        truth(!cut(home, "    private void pictureNow(", "\n    }\n").contains("lastArt"), "asked for only: not Home's yet");
        truth(ordered(cut(src("AtmosphereView.java"), "    void setEffect(int eff) {", "\n    }\n"), "checkAnimScale();", "setVisibility(eff == EFF_NONE || !animationsAllowed ? GONE : VISIBLE);", "if (this.effect == eff) {"), "snow and rain are gone with the TV's animations off, not standing still in the air");
        truth(ordered(ask, "token = heroToken, ask = ++picturesAsked;", "disarmTrend();", "U.IO.execute(", "Streaming.imdbNumber(app, Streaming.tmdbKey(app), path[0])", "if (!resumed || isDestroyed()) return;", "spotArm(true);", "ask != picturesAsked", "token != heroToken", "pendingHeroKey != null", "choosePicture("), "no pictures for a title that isn't up any more; the Spotlight waits for the answer and always goes on");
        for (String gone : new String[] {"    @Override protected void onPause() {", "    @Override protected void onNewIntent(Intent intent) {"}) truth(cut(home, gone, "\n    }\n").contains("picturesAsked++;"), "Home pressed or left while they're asked for: they don't come up after all");
        truth(count(home, "setDuration(chooserMs())") == 5 && home.contains("private int chooserMs() { return reducedMotion ? 0 : ChooserView.FADE_MS; }") && src("ChooserView.java").contains("setDuration(Motion.reduced(c) ? 0 : FADE_MS)"), "Reduced motion: it doesn't fade");
        truth(ordered(cut(home, "    @Override public boolean dispatchKeyEvent(KeyEvent e) {", "\n    }\n"), "if (chooser != null) {", "if (chooser == null) swallowUp = true;", "return true;", "if (sheetOpen()) return super.dispatchKeyEvent(e);"), "the button that ends it does nothing else");
        truth(ordered(cut(home, "    private void showFilmMenu(", "\n    }\n"), "if (TextUtils.isEmpty(Streaming.tmdbKey(this)) || wallpaperMode()) {", "glassMenu.show(it.title, opts, pick);", "all.add(at, Tr.s(R.string.op_another));"), "not without a key, nor with your own wallpapers");
        equal(5, count(home, "        showFilmMenu("), "the Spotlight, Watchlist, For you, add-on lists and Continue watching");
        truth(ordered(cut(home, "    private String heroArt(Nuvio.Item it) {", "\n    }\n"), "OtherPicture.of(this, it)", "backdropFallback.put(own, auto);", "return own;"), "Home: yours first, Vesper's when it can't be had");
        String page = src("DetailsSheet.java");
        truth(page.contains("return new String[] {OtherPicture.of(act, it), FilmPictures.clean(it, art), TextUtils.isEmpty(art) ? null : art};") && page.contains("        film(addresses(it), 0, token);") && page.contains("if (film != null) film(addresses(film), 0, loadToken);"), "a film's page: the same, and behind an actor");
        truth(ordered(cut(src("FilmPictures.java"), "              final Object owner, final Object target, final String again, final Img.Cb cb) {", "\n    }\n"), "if (again != null) {", "final String mine = OtherPicture.of(app, it);", "if (looking || known("), "Ambient and the screensaver: the same");
    }

    // ------------------------------------------------------------------ part 4: rest

    /** An evening of Ambient, minute by minute from {@code hour}:{@code minute}: after how many minutes it rests, or -1 within {@code most}. */
    private static int rests(int when, int hour, int minute, int most, java.util.function.IntPredicate sound) {
        Rest.Watch w = new Rest.Watch();
        long start = 5_000_000L, right = Rest.RIGHT_MS + 86_400_000L;
        w.begin("home", start);
        for (int m = 1; m <= most; m++) {
            if (w.tick(when, start + m * 60_000L, right, (hour + (minute + m) / 60) % 24, sound.test(m))) { truth(w.resting(), "and it stays"); return m; }
            truth(!w.resting(), "not before");
        }
        return -1;
    }

    private static void rest() throws Exception {
        java.util.function.IntPredicate quiet = m -> false;
        equal(-1, rests(Rest.NEVER, 22, 0, 600, quiet), "never, until it's chosen");
        equal(60, rests(Rest.HOUR, 14, 0, 600, quiet), "after an hour, in the afternoon too");
        equal(-1, rests(Rest.NIGHT, 14, 0, 480, quiet), "at night: not in the afternoon, nor in the evening");
        equal(120, rests(Rest.NIGHT, 21, 0, 600, quiet), "at eleven, when Ambient was up long before");
        equal(11, rests(Rest.NIGHT, 22, 49, 60, quiet), "22:59 not yet, 23:00 it is"); equal(10, rests(Rest.NIGHT, 22, 55, 60, quiet), "ten minutes after Ambient began"); equal(10, rests(Rest.NIGHT, 2, 0, 60, quiet), "in the middle of the night too");
        equal(-1, rests(Rest.NIGHT, 5, 51, 600, quiet), "at six it doesn't begin any more"); equal(10, rests(Rest.NIGHT, 5, 49, 60, quiet), "just before it does");
        equal(-1, rests(Rest.HOUR, 20, 0, 600, m -> true), "never while music plays"); equal(-1, rests(Rest.NIGHT, 23, 0, 300, m -> true), "at night neither");
        equal(100, rests(Rest.HOUR, 20, 0, 600, m -> m <= 40), "it stopped: an hour from there"); equal(-1, rests(Rest.HOUR, 20, 0, 600, m -> m % 50 == 0), "a song now and then: the time starts again");
        truth(!Rest.due(Rest.NIGHT, 3_600_000L, 1_400_000_000_000L, 23), "a TV that thinks it's years ago waits until the time is right"); truth(Rest.due(Rest.HOUR, 3_600_000L, 0, 1), "an hour is an hour, whatever the clock says"); truth(!Rest.due(9, Long.MAX_VALUE, Long.MAX_VALUE, 23), "a value from a newer version: nothing");

        // Home's Ambient, and Android's screensaver that comes over it
        Rest.Watch w = new Rest.Watch(); long right = Rest.RIGHT_MS + 1, at = 1_000_000L, m = 60_000L;
        w.begin("home", at); w.tick(Rest.HOUR, at + 40 * m, right, 20, false); w.begin("dream", at + 41 * m); w.end("home", at + 41 * m + 200, false);
        truth(!w.tick(Rest.HOUR, at + 59 * m, right, 20, false) && w.tick(Rest.HOUR, at + 60 * m, right, 21, false), "it takes over: the hour isn't started again, also when Home stops only after it began");
        w = new Rest.Watch(); w.begin("home", at); w.tick(Rest.HOUR, at + 60 * m, right, 21, false); w.end("home", at + 70 * m, false); w.begin("dream", at + 70 * m + 900); truth(w.resting(), "it rested already: the screensaver doesn't light the room up");
        w.end("dream", at + 99 * m, true); truth(!w.resting(), "a button: over"); w.begin("home", at + 99 * m + 10); truth(!w.resting() && !w.tick(Rest.HOUR, at + 100 * m, right, 22, false), "Ambient again: from the start");
        w = new Rest.Watch(); w.begin("dream", at); w.tick(Rest.NIGHT, at + 10 * m, right, 23, false); truth(w.resting(), "it rests"); truth(!w.tick(Rest.NIGHT, at + 500 * m, right, 7, false) && w.resting(), "at seven in the morning still"); w.end("home", at + 501 * m, true); truth(w.resting(), "Home behind it has no say"); w.end("dream", at + 502 * m, false);
        w.begin("dream2", at + 502 * m + Rest.SAME_MS + 1); truth(!w.resting(), "the TV slept in between: anew");

        equal("i", Backup.Policy.expectedType(U.P_AMBIENT_REST), "a backup keeps the choice");
        String home = src("HomeActivity.java"), dream = src("AmbientDream.java"), view = src("Rest.java");
        String keys = cut(home, "            int press = Ambient.press(", "        // The button that ended Ambient, still held");
        truth(ordered(keys, "if (press == Ambient.GOES_ON) return super.dispatchKeyEvent(e);", "press == Ambient.OPENS && rest == null && (", "exitAmbient(true);"), "volume and music go on; the first button opens nothing");
        truth(cut(home, "    private boolean ambientTurns() {", "\n    }\n").contains("rest == null"), "Left and Right only wake too");
        String black = cut(home, "    private void rest(int fadeMs) {", "\n    }\n");
        truth(ordered(black, "ambientArtToken++;", "ambientTurn++;", "ambientPictures.stop();", "U.MAIN.removeCallbacks(ambientArtTick);", "if (rest == null) return;", "ambientArtShown = false;", "releasePictures();"), "nothing asked, late ones thrown away, and in the black the pictures go");
        truth(black.contains("ambientCover.stop("), "music from a phone brings no cover up");
        truth(ordered(cut(home, "    private void exitAmbient(boolean animate) {", "\n    }\n"), "Rest.WATCH.end(this, SystemClock.elapsedRealtime(), animate);", "stopAmbientArt();", "rest = null;", "if (started) restorePictures();"), "awake: Home's own picture, always");
        truth(home.contains("return picturesReleased && (!started || rest != null);"), "nothing is loaded for a screen that's black");
        equal(2, count(home, "Rest.WATCH.end("), "and with Home built again");
        String tick = cut(home, "    private final Runnable ambientShiftTick = new Runnable() {", "\n    };\n");
        truth(ordered(tick, "if (rest != null) {", "rest.move(ambientShiftStep);", "return;", "Rest.sound(HomeActivity.this)", "rest(Rest.FADE_MS);", "return;", "ambientOverlay.animate()"), "each minute: the clock moves, or is it time?");
        truth(ordered(black, "ambientArtShown = false;", "ambientOverlay.setVisibility(View.GONE);"), "nothing is drawn under the black");
        truth(ordered(cut(home, "    private void build(", "\n    }\n"), "rest = null;", "if (started) picturesReleased = false;", "behindFolder++;"), "Home built again meanwhile: it loads its own pictures, and no folder's wall from before");
        String saver = cut(dream, "    private void rest(int fadeMs) {", "\n    }\n");
        truth(ordered(saver, "shown = null;", "artTurn++;", "fadeSeq++;", "pictures.stop();", "wall.release();", "Img.clear();") && saver.contains("cover.stop("), "the screensaver: OK opens no film you couldn't see, and the same peace");
        truth(ordered(cut(dream, "    private void start() {", "\n    }\n"), "Rest.WATCH.begin(this, SystemClock.elapsedRealtime());", "if (Rest.WATCH.resting()) {", "rest(0);", "return;", "cover.start();"), "straight on from Home's, dark");
        truth(cut(dream, "    private void nextArt() {", "\n    }\n").contains("rest != null"), "a list that comes late brings no picture"); truth(cut(dream, "    private void stop() {", "\n    }\n").contains("Rest.WATCH.end(this, SystemClock.elapsedRealtime(), true);") && !dream.contains("pressed"), "and whatever ended it, Home and Power too, starts afresh next time");
        truth(!view.contains("P_AMBIENT_CLOCK"), "its clock is there with Clock in Ambient off too, or the TV looks broken");
        truth(ordered(cut(view, "    Rest(Context c, FrameLayout into,", "\n    }\n"), "if (still || fadeMs <= 0) {", "black.run();", "return;"), "Reduced motion: without a fade");
    }

    // ------------------------------------------------------------------ part 5: the TV's own settings

    private static void tvSettings() throws Exception {
        truth(Motion.off(0f), "animations off on the TV"); truth(!Motion.off(1f) && !Motion.off(.5f) && !Motion.off(2f), "normal, Vesper's own Faster animations, or slower: on");
        truth(V.startsLarge(true, 1.15f) && V.startsLarge(true, 1.3f) && V.startsLarge(true, 2f), "a new Vesper, large letters on the TV: Large"); truth(!V.startsLarge(true, 1f) && !V.startsLarge(true, .85f) && !V.startsLarge(true, 1.1f), "as they come, or only a little larger: Normal");
        for (float f : new float[] {.85f, 1f, 1.15f, 1.3f, 2f}) truth(!V.startsLarge(false, f), "one that's in use: nothing changes");
        // the switch is read in one place
        int readers = 0;
        for (java.io.File f : new File("launcher/src/com/vesper/home").listFiles()) {
            if (!f.getName().endsWith(".java")) continue;
            String s = src(f.getName());
            readers += count(s, "Motion.reduced(");
            equal(f.getName().equals("Motion.java") ? 1 : 0, count(s, "getBoolean(U.P_REDUCED_MOTION"), f.getName() + ": read by Motion alone, or the TV's own choice doesn't count there");
        }
        truth(readers >= 10, "and asked for everywhere it was: " + readers);
        String motion = cut(src("Motion.java"), "    static boolean reduced(Context c) {", "\n    }\n");
        truth(ordered(motion, "p.contains(U.P_REDUCED_MOTION)", "p.getBoolean(U.P_REDUCED_MOTION, false)", ": off(tvSpeed(c))"), "your own switch wins, on or off");
        String set = src("SettingsActivity.java");
        String row = cut(set, "    private View toggle(String title, String subtitle, final String key, final boolean def, boolean personal) {", "\n    }\n");
        truth(ordered(row, "() -> Motion.reduced(this)", "switchRow(title, subtitle, now,", "putBoolean(key, !now.get())"), "the switch says what happens, and one press changes that");
        String home = src("HomeActivity.java");
        truth(ordered(cut(home, "    @Override protected void onStart() {", "\n    }\n"), "started = true;", "applyReducedMotion();", "wall.resume();"), "changed on the TV while Vesper is open: seen when Home is back");
        truth(ordered(cut(home, "    @Override protected void onCreate(Bundle b) {", "\n    }\n"), "final boolean first = U.prefs(this).getAll().isEmpty();", "V.startsLarge(first, getResources().getConfiguration().fontScale)", "V.init(this);", "\"v4_ambient_off\""), "looked at before anything is saved or measured");
        String loud = cut(src("U.java"), "    static boolean readAloud(Context c) {", "\n    }\n");
        truth(loud.contains("getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN)") && !loud.contains("FEEDBACK_ALL"), "only one that speaks");
        truth(file("launcher/res/xml/home_button_service.xml").contains("accessibilityFeedbackType=\"feedbackGeneric\""), "Vesper's own Home button says nothing");
        truth(home.contains("spotTurn(started, spotPlaceNow(), spotCovered() || U.readAloud(HomeActivity.this), "), "the Spotlight waits then");
    }

    // ------------------------------------------------------------------ part 6: the album cover stays (run in ambient_probe.py)

    private static void albumCover() throws Exception {
        equal(3_000L, AmbientCover.LATE_MS, "three seconds"); equal(8_000L, AmbientCover.LINGER_MS, "a pause: as before");
        String now = src("NowPlaying.java");
        truth(ordered(cut(now, "    private static Bitmap cover(MediaMetadata m) {", "\n    }\n"), "METADATA_KEY_ALBUM_ART", "METADATA_KEY_ART)") && !now.contains("DISPLAY_ICON"), "a small icon can be the app's own logo: no cover");
        truth(!now.contains("_URI"), "a cover from a link isn't fetched");
    }

    // ------------------------------------------------------------------ part 8: small repairs

    private static void smallRepairs() throws Exception {
        for (String l : new String[] {"res/values", "translations/values-de", "translations/values-es", "translations/values-fr", "translations/values-it", "translations/values-nl", "translations/values-pl", "translations/values-pt"}) {
            String about = cut(file("launcher/" + l + "/strings.xml"), "<string name=\"about_text\">", "</string>");
            truth(about.contains("JustWatch") && about.contains("TMDB"), l + ": TMDB asks for JustWatch's name where its where-to-watch is used");
        }
        truth(file("docs/help-and-privacy.md").contains("[JustWatch]("), "in the docs too");

        // the Home button's key: beside the old one first, and a broken one is made again
        java.security.KeyPairGenerator g = java.security.KeyPairGenerator.getInstance("RSA"); g.initialize(2048);
        java.security.KeyPair one = g.generateKeyPair(), two = g.generateKeyPair(); java.security.KeyFactory kf = java.security.KeyFactory.getInstance("RSA");
        byte[] pri = one.getPrivate().getEncoded(), pub = one.getPublic().getEncoded();
        java.security.KeyPair kept = AdbLocal.pair(kf, pri, pub); truth(kept != null && kept.getPrivate().equals(one.getPrivate()) && kept.getPublic().equals(one.getPublic()), "a whole one is used as it is: the TV doesn't ask again");
        truth(AdbLocal.pair(kf, new byte[0], pub) == null && AdbLocal.pair(kf, pri, new byte[0]) == null, "an empty file"); truth(AdbLocal.pair(kf, java.util.Arrays.copyOf(pri, pri.length / 2), pub) == null && AdbLocal.pair(kf, pri, java.util.Arrays.copyOf(pub, pub.length - 3)) == null, "cut off halfway");
        truth(AdbLocal.pair(kf, pri, two.getPublic().getEncoded()) == null, "halves of two keys: every question would fail"); truth(AdbLocal.pair(kf, new byte[pri.length], new byte[pub.length]) == null, "only zeros, as after a power cut");
        String keys = cut(src("AdbLocal.java"), "    private static KeyPair keys(Context c) throws Exception {", "\n    }\n");
        truth(ordered(keys, "KeyPair kept = pair(kf, readAll(pri), readAll(pub));", "if (kept != null) return kept;", "generateKeyPair();", "Whole.write(pri,", "Whole.write(pub,"), "then a new one, which isn't thrown away for a file that can't be read just now");

        File dir = Files.createTempDirectory("vesper").toFile(), f = new File(dir, "me.png"), next = new File(dir, "me.png.new");
        Whole.write(f, new byte[] {1, 2, 3}); Whole.write(f, new byte[] {4, 5}); equal("[4, 5]", java.util.Arrays.toString(Files.readAllBytes(f.toPath())), "the new one is there"); truth(!next.exists(), "and nothing beside it");
        Files.write(next.toPath(), new byte[] {9}); Whole.write(f, new byte[] {6}); equal("[6]", java.util.Arrays.toString(Files.readAllBytes(f.toPath())), "what was left of last time doesn't matter");
        truth(next.mkdir(), "no room to write"); boolean failed = false; try { Whole.write(f, new byte[] {7}); } catch (java.io.IOException e) { failed = true; } truth(failed, "it says so"); equal("[6]", java.util.Arrays.toString(Files.readAllBytes(f.toPath())), "and the old one is still whole");
        next.delete(); f.delete(); dir.delete();
        String photo = cut(src("AvatarArt.java"), "    static synchronized boolean savePhoto(", "\n    }\n");
        truth(ordered(photo, "if (!out.compress(Bitmap.CompressFormat.PNG, 95, png)) return false;", "Whole.write(f, png.toByteArray());", "photoMem.put(profileId, out);"), "a profile photo the same way, and two from the phone at once one after the other");
        // two at once: never the one's bytes under the other's
        File both = new File(Files.createTempDirectory("vesper").toFile(), "me.png"); byte[] a = new byte[200_000], b = new byte[90_000]; java.util.Arrays.fill(a, (byte) 1); java.util.Arrays.fill(b, (byte) 2);
        java.util.concurrent.ExecutorService four = java.util.concurrent.Executors.newFixedThreadPool(4); List<java.util.concurrent.Future<?>> writes = new java.util.ArrayList<>();
        for (int i = 0; i < 60; i++) { byte[] d = i % 2 == 0 ? a : b; writes.add(four.submit(() -> { Whole.write(both, d); byte[] now = Files.readAllBytes(both.toPath()); if (!java.util.Arrays.equals(now, a) && !java.util.Arrays.equals(now, b)) throw new AssertionError("half of one"); return null; })); }
        four.shutdown(); for (java.util.concurrent.Future<?> w : writes) w.get(); both.delete(); both.getParentFile().delete();

        String link = cut(src("GuideActivity.java"), "    private void handle(Intent i) {", "\n    }\n");
        truth(!link.contains("prefs.edit()"), "a link shows a country, and saves nothing (run in RefreshRegression)");
    }

    // ------------------------------------------------------------------ part 9: a collage behind your collections (what's asked and made: collage_probe.py)

    private static int[] picture(java.util.function.IntBinaryOperator light) {
        int[] p = new int[Collage.LOOK_W * Collage.LOOK_H];
        for (int y = 0; y < Collage.LOOK_H; y++) for (int x = 0; x < Collage.LOOK_W; x++) p[y * Collage.LOOK_W + x] = 0xFF000000 | Math.max(0, Math.min(255, light.applyAsInt(x, y))) * 0x10101;
        return p;
    }

    /** Whether a poster's middle is on the screen. */
    private static boolean shows(float[] p) { double[] at = seen(Collage.TILT, p[0] + 142, p[1] + 213); return at[0] > -100 && at[0] < 2050 && at[1] > -170 && at[1] < 900; }

    /** Where a point of the flat wall comes on the screen. */
    private static double[] seen(float[] m, double x, double y) { double w = m[6] * x + m[7] * y + m[8]; return new double[] {(m[0] * x + m[1] * y + m[2]) / w, (m[3] * x + m[4] * y + m[5]) / w}; }

    private static void collage() throws Exception {
        // a glow or a picture
        float glow = Collage.sharpness(picture((x, y) -> (int) (150 * Math.exp(-((x - 30) * (x - 30) + (y - 20) * (y - 20)) / 900.0))), Collage.LOOK_W, Collage.LOOK_H);
        truth(glow > .5f && glow < Collage.SHARP, "a glow is soft: " + glow); equal(0f, Collage.sharpness(picture((x, y) -> 30), Collage.LOOK_W, Collage.LOOK_H), "plain");
        float photo = Collage.sharpness(picture((x, y) -> (x / 9 + y / 7) % 2 == 0 ? 40 : 170), Collage.LOOK_W, Collage.LOOK_H); truth(photo > 43, "a picture has edges: " + photo);
        truth(Collage.sharpness(picture((x, y) -> x > 44 && x < 58 && y > 14 && y < 40 ? 200 : 20), Collage.LOOK_W, Collage.LOOK_H) > Collage.SHARP, "a small statue on black too"); truth(Collage.sharpness(picture((x, y) -> x == 5 && y == 5 ? 255 : 20), Collage.LOOK_W, Collage.LOOK_H) < Collage.SHARP, "one odd dot is no picture");

        // the films: the lists take turns, each film once
        List<List<Nuvio.Item>> lists = new ArrayList<>();
        for (String[] l : new String[][] {{"tt1", "tt2", "tt3"}, {"tt4"}, {"tt2", "tt5", "tmdb:7", "tt6", "tt7", "tt8"}}) { List<Nuvio.Item> of = new ArrayList<>(); for (String id : l) { Nuvio.Item it = new Nuvio.Item(); it.imdbId = id; it.posterTall = "https://posters.example/KEY/4k/" + id; of.add(it); } lists.add(of); }
        List<String> got = Collage.posters(lists, 30); StringBuilder order = new StringBuilder(); for (String u : got) { truth(u.startsWith("https://images.metahub.space/poster/medium/tt") && u.endsWith("/img"), "the plain poster, not the add-on's: " + u); order.append(u.replaceAll(".*(tt\\d+).*", "$1 ")); }
        equal("tt1 tt4 tt2 tt5 tt3 tt6 tt7 tt8 ", order.toString(), "in turn, each once; one without a number and with the add-on's own link is left out"); equal(3, Collage.posters(lists, 3).size(), "no more than asked");
        Nuvio.Item it = new Nuvio.Item(); it.posterTall = "https://image.tmdb.org/t/p/original/a.jpg"; equal("https://image.tmdb.org/t/p/w342/a.jpg", Collage.poster(it), "TMDB's own, in a small size"); it.posterTall = "https://image.tmdb.org/t/p/w500/a.jpg?key=1"; equal(null, Collage.poster(it), "a link with something behind it isn't followed"); it.posterTall = null; equal(null, Collage.poster(it), "none");

        // the name
        List<String> films = Arrays.asList("a", "b"); String name = Collage.name(films, "glow", 1920, 0xFF7A4A1C), at = "file:///data/x/files/collage/";
        truth(name.matches("[0-9a-f]{16}_7a4a1c\\.jpg"), name); equal(name, Collage.name(new ArrayList<>(films), "glow", 1920, 0x7A4A1C), "the same films find the same wall");
        for (String other : new String[] {Collage.name(Arrays.asList("b", "a"), "glow", 1920, 0xFF7A4A1C), Collage.name(films, "glow2", 1920, 0xFF7A4A1C), Collage.name(films, "glow", 1280, 0xFF7A4A1C), Collage.name(films, null, 1920, 0xFF7A4A1C)}) truth(!other.equals(name), "anything else is another");
        truth(!Collage.name(films, "https://x.example/KEY/g.png", 1920, null).contains("KEY"), "no link in it"); equal(0xFF7A4A1C, Collage.colour(at + name), "its colour comes back"); equal(0xFF000000, Collage.colour(at + Collage.name(films, "g", 1, 0xFF000000)), "black too"); equal(null, Collage.colour(at + Collage.name(films, "g", 1, null)), "or that it has none");
        truth(Collage.is(at + name) && !Collage.is("file:///data/x/files/wallpapers/a_ffffff.jpg") && !Collage.is("https://x.example/collage/a.jpg") && !Collage.is(null) && !Collage.is(Collage.PLAIN), "known by its place");

        // where they hang
        for (int n = Collage.LEAST; n <= Collage.MOST; n++) {
            java.util.Map<Integer, List<float[]>> hung = new java.util.HashMap<>();
            for (int c = 0; c < Collage.COLUMNS; c++) for (int r = 0; r < Collage.ROWS; r++) hung.computeIfAbsent(Collage.film(c, r, n), k -> new ArrayList<>()).add(Collage.place(c, r));
            equal(n, hung.size(), n + " films: all of them hang there"); for (int k = 0; k < n; k++) truth(hung.containsKey(k), "and no other"); equal(0, Collage.film(6, 1, n), "the first film in plain sight");
            for (List<float[]> same : hung.values()) for (float[] p : same) for (float[] q : same) truth(p == q || !shows(p) || !shows(q) || Math.hypot(p[0] - q[0], p[1] - q[1]) > 780, n + " films: the same one is never close by");
        }
        // as in the drawing Kristof chose: where seven points of its wall were found in that picture, to the half pixel
        for (double[] p : new double[][] {{700, 500, 578, 60.5}, {1220, 692.8, 969.9, 273}, {1700, 900, 1323.2, 494.8}, {1000, 1000, 687.4, 528.6}, {1800, 500, 1529.6, 147.1}, {700, 1100, 398, 593.9}, {2100, 700, 1729.2, 348.5}}) { double[] is = seen(Collage.TILT, p[0], p[1]); truth(Math.abs(is[0] - p[2]) < .6 && Math.abs(is[1] - p[3]) < .6, "leaning as it was drawn: " + Arrays.toString(is)); }
        // no edge of the wall in sight
        for (int c = 0; c < Collage.COLUMNS; c++) for (int x = 0; x <= 284; x += 284) { float[] p = Collage.place(c, 0); truth(seen(Collage.TILT, p[0] + x, p[1])[1] < 0 && seen(Collage.TILT, p[0] + x, p[1] + 4 * 442 - 16)[1] > 864, "column " + c + " goes from above the screen to where it's gone"); }
        for (double y = -60; y < 1700; y += 5) { double[] l = seen(Collage.TILT, 0, y), r = seen(Collage.TILT, 2684, y); truth(l[1] < 0 || l[1] > 864 || l[0] < 0, "no edge at the left"); truth(r[1] < 0 || r[1] > 864 || r[0] > 1920, "nor at the right"); }
        // from left to right it only gets clearer, from top to bottom only fainter
        for (int i = 1; i < Collage.ACROSS.length; i++) truth(Collage.ACROSS[i] >= Collage.ACROSS[i - 1] && Collage.ACROSS_AT[i] > Collage.ACROSS_AT[i - 1], "across");
        for (int i = 1; i < Collage.FADES.length; i++) truth(Collage.FADES[i] <= Collage.FADES[i - 1] && Collage.DOWN_AT[i] > Collage.DOWN_AT[i - 1], "down");
        truth(Collage.ACROSS[0] == .07f && Collage.ACROSS[5] == 1 && Collage.ACROSS_AT[5] == .7f && Collage.FADES[1] == 1 && Collage.DOWN_AT[1] == .44f && Collage.FADES[3] == 0 && Collage.DOWN_AT[3] == .8f, "as it was drawn");

        File dir = Files.createTempDirectory("vesper").toFile(); File[] f = new File[5]; for (int i = 0; i < 5; i++) { f[i] = new File(dir, "w" + i); Files.write(f[i].toPath(), new byte[1]); f[i].setLastModified(1_000_000_000_000L + (i * 7 % 5) * 60_000L); }
        List<File> old = Collage.old(f, 3); equal(2, old.size(), "two too many"); truth(old.contains(f[0]) && old.contains(f[3]), "the ones seen longest ago: " + old); equal(0, Collage.old(f, 5).size(), "enough room"); equal(0, Collage.old(null, 5).size(), "no folder yet"); for (File x : f) x.delete(); dir.delete();

        // HDMI where only the maker's own app opens it: after XGIMI's own page and before the menu, never on a Fire TV or where something takes Android's request
        String hdmi = cut(src("HomeActivity.java"), "    private void openHdmi(boolean held) {", "\n    }\n"), maker = cut(src("HomeActivity.java"), "    private boolean makersHdmi(String id) {", "\n    }\n");
        truth(ordered(hdmi, "if (Apps.start(this, i)) return;", "final List<Integer> pick = hdmiChoices(ids, parents, names);", "if (!pick.isEmpty() && makersHdmi(ids.get(pick.get(0)))) return;", "int last = held ? ", "if (pick.size() == 1) {"), "the maker's app: before the menu, also when held");
        truth(ordered(maker, "TvContract.buildChannelUriForPassthroughInput(id)).resolveActivity(getPackageManager()) != null) return false;", "} catch (Throwable unsure) {", "return false;", "return makersHdmi();"), "only where nothing else opens it");
        String makers = cut(src("HomeActivity.java"), "    private boolean makersHdmi() {", "\n    }\n"), none = cut(src("HomeActivity.java"), "    private void noHdmi() {", "\n    }\n"), one = cut(src("HomeActivity.java"), "    private void openHdmiInput(String id) {", "\n    }\n");
        truth(ordered(makers, "if (SettingsActivity.isFireTv(", "return false;", "for (String app : HDMI_APPS) if (Apps.start(", "return true;", "return false;"), "never on a Fire TV");
        truth(none.contains("if (!makersHdmi()) Say.show(this, Tr.s(R.string.hm_hdmi_failed)"), "never the message before the maker's app was tried");
        truth(hdmi.trim().endsWith("noHdmi(); // the button is there, and Android hides every input\n        }") && !hdmi.contains("hm_hdmi_failed"), "also when every input is hidden");
        truth(ordered(one, "openAmazonInput(id);", "TvContract.buildChannelUriForPassthroughInput(id)))) {", "noHdmi();") && !one.contains("hm_hdmi_failed"), "and when something takes the request and doesn't open");
        truth(ordered(src("HomeActivity.java"), "HDMI_APPS = {", "\"com.softwinner.awlivetv/.MainActivity\"", "\"com.softwinner.awsource/.MainActivity\"", "\"com.hisilicon.tvsetting/.main.QuickSourceActivity\"};"), "the three we know, the one tried by others first");
        truth(file("launcher/AndroidManifest.xml").contains("android.permission.QUERY_ALL_PACKAGES"), "so Vesper sees what opens an input (or it would take the maker's app too easily)");

        // three that the planted mistakes found unguarded
        String all = src("HomeActivity.java"), menu = cut(all, "    private void showFilmMenu(", "\n    }\n");
        truth(ordered(menu, "all.add(at, Tr.s(R.string.op_another));", "if (which == at) otherPictures(it);", "else pick.onPick(which > at ? which - 1 : which);"), "the rows after Another picture still do their own work");
        truth(ordered(cut(src("Streaming.java"), "    static String certainPath(", "\n    }\n"), "boolean tv = \"series\".equals(it.type);", "new boolean[] {tv, !tv}", "kind ? \"tv_results\" : \"movie_results\"", "(kind ? \"tv/\" : \"movie/\")"), "an IMDb number: the kind its list says first");
        truth(cut(all, "    private void rest(int fadeMs) {", "\n    }\n").contains("        if (ambientCover != null) ambientCover.stop(") && cut(src("AmbientDream.java"), "    private void rest(int fadeMs) {", "\n    }\n").contains("        if (cover != null) cover.stop("), "resting: music from a phone brings no cover up");

        String home = src("HomeActivity.java");
        truth(ordered(cut(home, "    private void setHeroNow(Object key,", "\n    }\n"), "if (wallpaperMode()) return;", "behindFolder++;", "if (isFolder(key)) folderBackdrop(key, art, token);", "else if (!TextUtils.isEmpty(art)) showBackdrop("), "not with your own wallpapers, and any other highlight ends it");
        for (String way : new String[] {"    @Override protected void onPause() {", "    private void enterAmbient() {", "    private void showCollections(Folders.Kept all) {"}) truth(cut(home, way, "\n    }\n").contains("behindFolder++;"), way.trim() + " no wall comes after it");
        truth(ordered(cut(home, "    @Override protected void onResume() {", "\n    }\n"), "resumed = true;", "folderAgain();") && ordered(cut(home, "    private void exitAmbient(boolean animate) {", "\n    }\n"), "ambient = ambientUp = false;", "folderAgain();"), "back: it's made after all");
        truth(ordered(cut(home, "    private void showCollections(Folders.Kept all) {", "\n    }\n"), "now == collections", "if (isFolder(heroKey)) heroKey = null;", "fillWatchlist();"), "another file: the folder you're on is shown anew");
        truth(cut(home, "    private void postBackdrop(", "\n    }\n").contains("Collage.is(art) ? Collage.colour(art) : ArtColor.extract(bm)"), "the light has the folder's colour, whenever the picture comes back");
        truth(cut(home, "    private void leaveWallpapers() {", "\n    }\n").contains("isFolder(lastHero.key)) folderBackdrop("), "wallpapers off: the same");
        truth(cut(home, "    private void wallPicture(", "\n    }\n").contains("if (Collage.PLAIN.equals(url)) cb.done(Collage.plainPicture());"), "without a picture: plain"); truth(cut(home, "    private FrameLayout makeFolderTile(", "\n    }\n").contains("setHero(\"co:\" + f.key"), "a folder's name for Home");
        truth(cut(src("Folders.java"), "    static void remove(Context c) {", "\n    }\n").contains("Collage.removeAll(c);"), "taken away with the collections"); truth(!src("Backup.java").contains("collage"), "not in a backup");
    }

    // ------------------------------------------------------------------ the same helpers as the other checks

    private static String src(String name) throws Exception { return file("launcher/src/com/vesper/home/" + name); }

    private static String file(String path) throws Exception { return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.UTF_8); }

    /** From {@code from} up to {@code to}, which isn't in it. */
    private static String cut(String text, String from, String to) {
        int i = text.indexOf(from), j = i < 0 ? -1 : text.indexOf(to, i);
        if (j < 0) throw new AssertionError("not there: " + from);
        return text.substring(i, j);
    }

    private static int count(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) n++;
        return n;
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

    private static void truth(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }

    private static void equal(Object want, Object got, String what) {
        checks++;
        if (!java.util.Objects.equals(want, got)) throw new AssertionError(what + ": expected " + want + ", got " + got);
    }
}
