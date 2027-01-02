"""The finishing touches after 1.10, run with Vesper's own code: a film's logo that's made ready while its page lets go of
its pictures (LogoFit.name, Img.Still), the last rows of See all (ServiceActivity.AnchoredScroll), a cover whose words are
there before it's drawn (Cover), a story that ends in "more" and a film's pictures behind a player (DetailsSheet), See all's
line with a long name, Search's word about the actors, Home's logo with less room, and Reduced motion while something still
moves (Motion). The views, the letters and the threads are small stand-ins; how it looks is for a TV.
"""
from pathlib import Path
import os
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"
img, fit, page, film, search, home, nuvio = ((src / f).read_text(encoding="utf-8") for f in ("Img.java", "LogoFit.java", "ServiceActivity.java", "DetailsSheet.java", "SearchSheet.java", "HomeActivity.java", "Nuvio.java"))
filmpage = (src / "FilmPage.java").read_text(encoding="utf-8")


def block(text, start):
    """A whole member, from its first line to the brace that closes it."""
    assert text.count(start) == 1, "not exactly once: " + start
    i = text.index(start)
    depth, j = 0, text.index("{", i)
    while True:
        depth += {"{": 1, "}": -1}.get(text[j], 0)
        j += 1
        if depth == 0:
            return text[i:j]


def line(text, start):
    assert text.count(start) == 1, "not exactly once: " + start
    return text[text.index(start):text.index("\n", text.index(start))]


HOME = "package com.vesper.home;\nimport android.content.*; import android.graphics.*; import android.view.*; import android.widget.*; import java.util.*;\n"
FILES = {
    "Img": HOME + "class Img {\n static boolean there(Context c, String u) { return true; }\n static boolean gone(String u) { return u != null && u.startsWith(\"gone\"); }\n interface Cb { void done(Bitmap b); }\n" + "\n".join([line(img, "    private static final Map<Object, Long> CURRENT"), line(img, "    private static long lastId;"),
        line(img, "    private static final Map<Object, int[]> OWNER_GEN"), "static final Lane DECODE = new Lane(64), FETCH = new Lane(32);", block(img, "    static final class Lane {"), block(img, "    static final class Still {"),
        block(img, "    private static boolean wanted(Lane.Waiter w) {"), block(img, "    static void forget(Object target) {"), block(img, "    static void cancel(Object owner) {")]) + """
    static int asked; static boolean none; static Bitmap same; static List<Runnable> slow; static String sized(String uri, String size) { return uri; }
    /** The picture is there at once, as one from the cache; or later, as one from the internet. */
    static void load(Context c, String uri, int reqW, int prio, Object owner, Object target, Cb cb) {
        synchronized (CURRENT) { if (target != null) CURRENT.put(target, ++lastId); }
        asked++;
        if (slow == null) { cb.done(uri == null || none ? null : same != null ? same : new Bitmap(uri)); return; }
        Still still = new Still(owner, target);
        slow.add(() -> { if (still.wanted()) cb.done(none ? null : new Bitmap(uri)); });
    }
}
""",
    "LogoFit": HOME + "class LogoFit {\n static int made; static Bitmap made(Context app, String url, Bitmap bm, int w, int h, boolean fills) { made++; Bitmap b = new Bitmap(\"cut \" + url); b.high = h; return b; }\n static boolean coloured(Bitmap b) { return b.name.endsWith(\"red\"); }\n static String second; static int asked; static void ask(Context c, Nuvio.Item it, java.util.function.Consumer<String> then) { asked++; then.accept(second); }\n static final Map<String, Object> cache = new HashMap<>();\n"
        + fit[fit.index("    private static final Map<String, Bitmap> names"):fit.index("    private LogoFit() {}")] + line(fit, "    private static final java.util.Set<String> unfit") + line(fit, "    static boolean unfit(String link)") + line(fit, "    static boolean none(String link)") + line(fit, "    static boolean other(String link)") + block(fit, "    static void clear() {") + block(fit, "    static void name(Context c,") + "\n}\n",
    "GuideActivity": HOME + "class GuideActivity { static boolean darkLogo(Bitmap b) { return b.name.startsWith(\"dark\"); } }\n",
    "Sizes": (src / "Sizes.java").read_text(encoding="utf-8"),
    "HomeActivity": HOME + "class HomeActivity { static final int WALL_W = 1920; static String tmdbWallSize() { return Sizes.wall(WALL_W); } }\n",
    "SeeAll": HOME + "class SeeAll {\n" + block((src / "SeeAll.java").read_text(encoding="utf-8"), "    static int atTheEnd(") + "\n}\n",
    "Page": HOME + "class Page {\n" + block(page, "    static final class AnchoredScroll extends ScrollView {") + "\n}\n",
    "Cover": (src / "Cover.java").read_text(encoding="utf-8"),
    "V": HOME + "class V { static final int TEXT = -1, BG = 0; static final float SMALL = 9; static int dp(float d) { return Math.round(d * 2); } static float dpf(float d) { return d * 2; } static Typeface font(Context c, int w) { return null; } static float still(float v) { return v; } static int px(float v) { return dp(v); } static int accent() { return -2; } " + "".join(line((src / "V.java").read_text(encoding="utf-8"), s) for s in ("    private static final float NARROWEST =", "    static float narrower(")) + " }\n",
    "U": HOME + """class U {
    static final List<Runnable> art = new ArrayList<>(), main = new ArrayList<>();
    static final java.util.concurrent.Executor ART = art::add;
    static final class Main { void post(Runnable r) { main.add(r); } void postDelayed(Runnable r, long ms) { main.add(r); } void removeCallbacks(Runnable r) { main.remove(r); } } static final Main MAIN = new Main();
    static void run(List<Runnable> l) { List<Runnable> now = new ArrayList<>(l); l.clear(); for (Runnable r : now) r.run(); }
    static int alpha(int c, float a) { return c; }
    static final int W = 1920; static final String P_REDUCED_MOTION = "reduced"; static boolean still; static Prefs prefs(Context c) { return new Prefs(); }
    static class Prefs implements android.content.SharedPreferences { public boolean contains(String k) { return true; } public boolean getBoolean(String k, boolean d) { return still; } }
}
""",
    "Motion": (src / "Motion.java").read_text(encoding="utf-8"),
    "R": "package com.vesper.home;\nclass R { static class string { static final int ds_more = 1; } }\n",
    "Tr": "package com.vesper.home;\nclass Tr { static String s(int id) { return \"more\"; } }\n",
    "Finish": "package com.vesper.home;\nclass Finish { static float art(float a) { return a; } }\n",
    "SystemClock": "package com.vesper.home;\nclass SystemClock { static long now = 1000; static long uptimeMillis() { return now; } }\n",
    "OtherPicture": "package com.vesper.home;\nclass OtherPicture { static String of(Object c, Nuvio.Item it) { return null; } }\n",
    "FilmPictures": "package com.vesper.home;\nclass FilmPictures { static boolean known(Nuvio.Item it) { return true; } static String clean(Nuvio.Item it, String a) { return null; } }\n",
    "Nuvio": HOME + "import android.text.TextUtils;\nclass Nuvio { static class Item { String title, year, genre, runtime, contentRating, rating, art, logo; long durationMs; String art() { return art; } boolean minutesKnown() { return durationMs > 0; } String duration(long ms) { return ms / 60000 + \"m\"; }\n"
        + line(nuvio, "        String meta() {") + "\n" + block(nuvio, "        String meta(String genres, boolean all) {") + "\n} }\n",
    # a film's page: its story, its pictures and letting go of them
    "DetailsSheet": HOME + "import android.util.TypedValue; import android.text.TextUtils;\nclass DetailsSheet {\n static class NavNode { Nuvio.Item item; boolean person; boolean isPerson() { return person; } }\n boolean open = true, nameIn = true, pictureIn, floor, art, factsIn = true; final Way page = new Way(), words = new Way(); int said() { return words.times; } interface Behind { HeroWall wall(); } HeroWall home; final Behind behind = () -> home; int loadToken, shadeTurn, shaded, placed; Integer tint; NavNode current; final Context act = new Context(); final ImageView logoView = new ImageView(); View nameThere, itsName; NavNode turning; void nameToo() {} void behindPerson(Nuvio.Item it) {} final TextView titleText = new TextView(act), synopsis = new TextView(act); String fullSynopsis, fullBio;\n static final int LOGO_W = 400, LOGO_H = 66;\n"
        # the page's own wall, and what the page does with a picture
        + " static class HeroWall { Bitmap bm; int shown, none; Bitmap current() { return bm; } boolean hasImage() { return bm != null; } void show(Bitmap b, int ms) { bm = b; shown++; } int same; void same(Bitmap b, int ms) { bm = b; shown++; same++; } void none(int ms) { bm = null; none++; } void release() { bm = null; } } final HeroWall pics = new HeroWall(); static class Way { float to, at = 1; int times; void go(float t, int ms, Runnable r) { to = t; times++; } } final Way light = new Way();\n void shadeFor(Bitmap b) { shaded++; } void dark(int c, int ms) {} void tinted(Integer c) { tint = c; } void place() { placed++;\n" + line(film, "        if (words.to == 0f && open && turning == null && pictureIn") + "\n } int accent() { return 0; }\n void styleTextFocus(TextView t, boolean has) {}\n"
        + "\n".join([block(film, s) for s in ("    private String[] addresses(", "    private void film(final String[] pictures,", "    private void updateExpandableFocus(", "    private void cutOff(", "    private boolean fit(", "    private void sayMore(", "    private final class Accent ", "    static String whole(", "    private static boolean follows(", "    private void loadLogo(", "    private void nameIn(int token) {", "    private void filmArt(", "    private void noArt(", "    private void plain(", "    private void pictureIn(", "    private void say(", "    void letGo() {", "    void picturesBack() {", "    private void pictures(")]
            + [film[(at := film.index("    private final Runnable late = () -> {")):film.index("\n    };\n", at) + 8].replace("private final Runnable late", "final Runnable late")] + [line(film, s) for s in ("    private long goneAt;", "    private Nuvio.Item pictured;", "    static String flat(", "    static String oneLess(")]) + "\n int keeps; void keep(int n) { keeps = n; synopsis.setMinLines(n); } boolean fits(TextView t, int words, int room) { return fit(t, words, room); } void ask(TextView t, String story) { t.setText(flat(story)); updateExpandableFocus(t, story); } void again(TextView t, String story) { updateExpandableFocus(t, story); } void show(NavNode n) { current = n; loadToken++; if (n.person) return; art = pictureIn = false; nameIn = TextUtils.isEmpty(n.item.logo); words.to = 0; logoView.setImageDrawable(null); pictured = n.item; pictures(n.item, loadToken); }\n}\nclass FilmPage { static final int PICTURE_FIRST_MS = 350, WORDS_MS = 420; static final float WORDS_FROM = 0.62f;\n" + line(filmpage, "    static final int LINES = ") + "\n" + line(filmpage, "    static int lines(") + "\n}\n",
    "Line": HOME + "import android.text.TextUtils;\nclass Line {\n static final float EDGE = 64; boolean oneLine = true; final TextView titleText = new TextView(new Context()), meta = new TextView(new Context());\n"
        + "\n".join([block(page, s) for s in ("    private String behindName(", "    private float lineWide(", "    private float lineEnd(")] + [line(page, "    private boolean lineFits(")]) + "\n String of(Nuvio.Item it) { titleText.setText(it.title); String m = behindName(it); meta.setText(m == null ? \"\" : m); return m; } boolean whole() { return titleText.getPaint().measureText(titleText.getText().toString()) <= 1920 - 256 - V.dp(14) - (float) Math.ceil(meta.getPaint().measureText(meta.getText().toString())); } float end() { return lineEnd(); }\n}\n",
    "Strip": HOME + "class Strip {\n final LinearLayout peopleSec = new LinearLayout(); final View peopleCue = new View(); final ScrollView found = new ScrollView(new Context());\n" + block(search, "    private void peopleBelow() {") + block(search, "    static int rowTo(") + "\n boolean says() { peopleBelow(); return peopleCue.vis == View.VISIBLE; }\n}\n",
    "Home": HOME + "class Home {\n Object heroKey = \"h\"; Nuvio.Item it; Nuvio.Item titleOf(Object k) { return it; } boolean isTrendKey(Object k) { return false; } void storeTrendLogo(Nuvio.Item i, String k, String l) {} int asks; java.util.function.Consumer<String> answer; void ask(Nuvio.Item i, java.util.function.Consumer<String> then) { asks++; answer = then; }\n boolean minimal, cinemaDock, classicFull, classicThree, away; int heroToken; String heroLogoUrl; final ImageView heroLogo = new ImageView(); final View heroTitle = new View(); final Context c = new Context(); boolean heroCompact() { return classicFull; } boolean picturesAway() { return away; }\n"
        + "\n".join([block(home, s) for s in ("    private void loadHeroLogo(", "    private void otherLogo(", "    private void logoAgain() {")] + [line(home, "    private static final int LOGO_LATE_MS"), line(home, "    private int logoHigh;"), line(home, "    private Runnable logoAwaited;"), line(home, "    private int shownToken;"), line(home, "    private int heroLogoMax(")]).replace("LogoFit.name(this,", "LogoFit.name(c,").replace("LogoFit.ask(this,", "ask(").replace("private void loadHeroLogo(", "void loadHeroLogo(")
        + "\n void room() { heroLogo.setMaxHeight(V.dp(heroLogoMax(false))); logoAgain(); } void film(String url) { heroToken++; shown(url); } void shown(String url) { shownToken = heroToken; heroLogo.setImageDrawable(null); heroLogoUrl = null; heroLogo.setMaxHeight(V.dp(heroLogoMax(false))); heroLogo.setVisibility(View.GONE); heroTitle.setVisibility(View.VISIBLE); if (url != null) loadHeroLogo(url); } int high() { return heroLogo.bm == null ? 0 : heroLogo.bm.high; }\n}\n",
    "Probe": HOME + r"""
public class Probe {
    static int checks;
    static void is(Object want, Object got, String what) { checks++; if (!String.valueOf(want).equals(String.valueOf(got))) throw new AssertionError(what + ": wanted " + want + ", got " + got); }
    static final List<String> got = new ArrayList<>();
    static final Context c = new Context();
    static void ask(String url, Object owner, Object target) { LogoFit.name(c, url, 440, 92, false, 2, owner, target, b -> got.add(b == null ? "none" : b.name)); }
    static void fresh() { U.art.clear(); U.main.clear(); LogoFit.clear(); LogoFit.made = 0; got.clear(); }
    static void work() { U.run(U.art); U.run(U.main); }

    static void logos() {
        Object home = new Object(), slot = new Object();
        fresh(); ask("a", home, null); is("[]", got, "nothing on the main thread"); work(); is("[cut a]", got, "made ready, then shown");
        ask("a", home, null); is("[cut a, cut a]", got, "the next time at once"); is(1, LogoFit.made, "and made once");
        fresh(); ask("dark", home, null); work(); is("[none]", got, "a black one: the name in white"); is(true, LogoFit.unfit("dark"), "and it's not tried again"); is(false, LogoFit.unfit("a"), "a good one is"); ask("dark", home, null); is("[none, none]", got, "at once the next time"); fresh(); Img.none = true; ask("b", home, null); ask("gone b", home, null); work(); Img.none = false; is("[none, none]", got, "nothing came"); is(false, LogoFit.unfit("b"), "no answer: asked for again"); is(true, LogoFit.unfit("gone b"), "its site says it isn't there: not again"); fresh(); ask("dark red", home, null); work(); is("[cut dark red]", got, "a dark red one isn't black (GitHub #35)");
        fresh(); ask(null, home, null); is("[none]", got, "no logo: the name stays");
        // a player opens while it's made ready: Home cancels and hands back its pictures
        fresh(); ask("a", home, null); Img.cancel(home); LogoFit.clear(); work(); is("[]", got, "not brought to a Home that let go"); is(0, LogoFit.made, "nor made at all");
        ask("a", home, null); is(1, U.art.size(), "and not kept: asked for again, it's made again"); work(); is("[cut a]", got, "and shown then");
        // in between: made, on its way to the main thread
        fresh(); ask("a", home, null); U.run(U.art); Img.cancel(home); LogoFit.clear(); U.run(U.main); is("[]", got, "let go just before it's shown");
        // only the pictures handed back, the page still there
        fresh(); ask("a", home, null); LogoFit.clear(); work(); is("[cut a]", got, "shown all the same"); ask("a", home, null); is(1, U.art.size(), "but not kept in memory"); work();
        // a service's page: the next title's logo for the same place
        fresh(); ask("a", home, slot); ask("b", home, slot); work(); is("[cut b]", got, "the last one asked for, never the one before"); is(1, LogoFit.made, "and only that one made");
        fresh(); ask("a", home, slot); Img.forget(slot); work(); is("[]", got, "a place that's gone gets nothing");
        fresh(); ask("a", home, null); Img.cancel(new Object()); work(); is("[cut a]", got, "another page's cancel is not ours");
    }

    static void lastRows() {
        for (boolean glide : new boolean[] {true, false}) for (int rows = 1; rows <= 8; rows++) {
            Page.AnchoredScroll s = new Page.AnchoredScroll(new Context(), 40); s.height = 820; s.smooth = glide;
            LinearLayout grid = new LinearLayout(); s.child = grid; View[] row = new View[rows];
            for (int i = 0; i < rows; i++) { row[i] = new View(); row[i].top = 40 + i * 330; row[i].height = 300; grid.children.add(row[i]); }
            grid.height = 40 + rows * 330 + 700; // the room under the last row, so any row can stand at the top
            View last = row[rows - 1]; s.go(last); s.focus = last;
            is(Math.max(0, last.top - 40), s.y, "with more to come the row you're on is at the top");
            s.end(true); is(0, s.posted.size() - 1, "once everything is in its place"); s.run();
            is(Math.max(0, rows - 2) * 330, s.y, rows + " rows, nothing more: the last ones are together, with you on the last already"); is(glide, s.glided, "gliding there, or at once with Reduced motion");
            s.end(true); is(0, s.posted.size(), "said again: nothing moves");
            s.end(false); s.run(); is(Math.max(0, rows - 2) * 330, s.y, "more after all: it stays until you move"); s.focus = null; s.end(true); s.run(); is(Math.max(0, rows - 2) * 330, s.y, "nobody there: it stays too");
        }
    }

    static void words() {
        String[][] names = {{"The Last Aurora", "The |Last |Aurora"}, {"Halden", "Halden"}, {"Spider-Man: No Way Home", "Spider-Man: |No |Way |Home"}, {"", ""}, {"Se7en  Up", "Se7en  |Up"}, {"\u041e\u0441\u0442\u0440\u043e\u0432", "\u041e\u0441\u0442\u0440\u043e\u0432"}};
        for (String[] n : names) is(n[1], String.join("|", Cover.parts(n[0])), "by its words: " + n[0]);
        // Spirited Away, and Crouching Tiger, Hidden Dragon, as they're written there
        for (String n : new String[] {"\u5343\u3068\u5343\u5c0b\u306e\u795e\u96a0\u3057", "\u81e5\u864e\u85cf\u9f8d", "\u5343\u3068\u5343\u5c0b 2"}) {
            String[] p = Cover.parts(n); is(n, String.join("", p), "nothing lost"); checks++; if (p.length < 4) throw new AssertionError("still one long word: " + n + " " + p.length);
        }
        float[] nine = {1, 1, 1, 1, 1, 1, 1, 1, 1}, none = new float[9], gap = {.26f, .26f, 0};
        is(3, Cover.lines(nine, none, 30, 100), "nine of them, three on a line"); is(2, Cover.lines(new float[] {1, 1, 1}, gap, 30, 70), "words with their spaces"); is(1, Cover.lines(new float[] {1, 1}, gap, 30, 68), "the space behind the last one doesn't count");
        is(28f, Cover.size(nine, none, 28, 18, 17, 108, 160), "large, on three lines"); is(17f, Cover.size(new float[] {9}, new float[1], 28, 18, 17, 108, 160), "as one word it would be the smallest there is");
    }

    static void covers() {
        for (String title : new String[] {"The Orchard at the End of the Line", "Halden", "", "\u5343\u3068\u5343\u5c0b\u306e\u795e\u96a0\u3057"}) {
            ImageView iv = new ImageView(); View label = new View(); Cover.ready(iv, 136, 200, title, "2019", label);
            is(0, android.text.StaticLayout.made, "with a picture coming nothing is laid out"); Cover.answer(iv, new Bitmap("p")); is(0, android.text.StaticLayout.made + RadialGradient.made, "nor when it's there"); is(false, Cover.up(iv), "no cover");
            Cover.answer(iv, null); int laid = android.text.StaticLayout.made, light = RadialGradient.made; is(2, laid, "no picture: its words are laid out as it goes up"); is(1, light, "and its colour made"); is(View.GONE, label.vis, "the label goes");
            iv.draw(136, 200); iv.draw(136, 200); is(laid + "/" + light, android.text.StaticLayout.made + "/" + RadialGradient.made, "nothing is made while it's drawn, the first time neither"); is(true, iv.drawn > 0, "and it's drawn");
            iv.layout(136, 200); is(laid + "/" + light, android.text.StaticLayout.made + "/" + RadialGradient.made, "laid out at the same size: nothing new");
            iv.layout(160, 220); is(2 * laid + "/" + 2 * light, android.text.StaticLayout.made + "/" + RadialGradient.made, "another size: made for that, before it's drawn"); iv.draw(160, 220); is(2 * laid + "/" + 2 * light, android.text.StaticLayout.made + "/" + RadialGradient.made, "and not while it's drawn");
            Cover.answer(iv, null); is(1, iv.laid.size(), "one listener, also when it's asked twice"); iv.draw(160, 220); is(2 * laid + "/" + 2 * light, android.text.StaticLayout.made + "/" + RadialGradient.made, "no picture once more: it keeps the size its place has now");
            ImageView late = new ImageView(); Cover.ready(late, 136, 200, title, "2019"); late.layout(160, 220); Cover.answer(late, null); int now = android.text.StaticLayout.made; late.draw(160, 220); is(now, android.text.StaticLayout.made, "nor when its place changed while the picture was still coming");
            Cover.answer(iv, new Bitmap("late")); is(null, iv.bg, "a picture after all takes its place"); is(View.VISIBLE, label.vis, "with its label"); is(0, iv.laid.size(), "and nothing left listening");
            android.text.StaticLayout.made = RadialGradient.made = 0;
        }
    }

    /** A cover that's squeezed for its size and then gets another one looks as one made for that size. */
    static void coverAgain() {
        for (String title : new String[] {"Donaudampfschifffahrt", "Halden", "The Unforgettable Extraordinariness"}) for (int[] to : new int[][] {{120, 176}, {150, 220}, {240, 340}, {110, 60}}) {
            ImageView iv = new ImageView(), fresh = new ImageView(); Cover.ready(iv, 104, 150, title, ""); Cover.answer(iv, null); iv.layout(104, 150); iv.layout(to[0], to[1]); String now = android.text.StaticLayout.how();
            Cover.ready(fresh, to[0], to[1], title, ""); Cover.answer(fresh, null); is(android.text.StaticLayout.how(), now, title + " at " + to[0] + ": measured as it is, not as the size before squeezed it");
        }
    }

    static void story() {
        DetailsSheet page = new DetailsSheet(); Context c = new Context(); String open = "Two brothers row out before dawn to fetch the last of the winter nets. ", more = "\u2026 more";
        String en = "", ja = "2024 ", jaLate = "", word = "";
        while (en.length() < 700) en += open; while (ja.length() < 400) ja += "\u6d77\u8fba\u306e\u753a\u3067\u5144\u5f1f\u304c\u8239\u3092\u51fa\u3059\u3002"; for (int i = 0; i < 400; i++) jaLate += i == 125 ? " " : "\u6d77"; while (word.length() < 400) word += "abcdefghij";
        for (String story : new String[] {en, ja, jaLate, word, open + "\n\n" + en, open + "\r\n" + open + "\n\n" + en, "A.\n\nB.\n\nC.\n\n" + en}) {
            TextView t = new TextView(c); page.ask(t, story); View.turn(); String now = t.getText().toString(); int last = t.getLayout().getLineStart(t.getLayout().getLineCount() - 1);
            is(true, now.endsWith(more), "cut off: it says so"); is(true, t.focusable, "and OK opens it"); is(3, t.getLayout().getLineCount(), "on the third line"); is(0, t.getLayout().getEllipsisCount(2), "all of it in sight");
            is(true, now.length() - last > 40, "and that line is well filled, not emptied: " + now.substring(last)); is(false, now.contains("\n"), "no half empty lines"); is(true, DetailsSheet.flat(story).startsWith(now.substring(0, now.length() - more.length())), "nothing else changed");
            page.again(t, story); View.turn(); is(now, t.getText().toString(), "looked at again: the same words"); is(true, t.focusable, "and still to be opened");
            TextView twice = new TextView(c); page.ask(twice, story); page.again(twice, story); View.turn(); is(true, twice.focusable, "asked twice before it's drawn: the same");
        }
        // the word is only ours when we put it there: a story may end in it by itself
        TextView own = new TextView(c); page.ask(own, "He wants " + more); View.turn(); is(false, own.focusable, "a short story that ends so itself: nothing more to open");
        page.ask(own, en + more); View.turn(); is(true, own.getText() instanceof android.text.Spanned && own.focusable, "a long one: cut off like any other"); is(3, own.getLayout().getLineCount(), "on its third line"); is(0, own.getLayout().getEllipsisCount(2), "in sight");
        TextView all = new TextView(c); page.ask(all, open + "\n\n" + open); View.turn(); is(false, all.focusable, "a story that fits is all there"); is(open.trim() + " " + open.trim(), all.getText().toString(), "in one piece");
        TextView less = new TextView(c); page.ask(less, en); View.turn(); page.ask(less, open); View.turn(); is(false, less.focusable, "a short one after a long one"); is(open.trim(), less.getText().toString(), "without the word");

        // as many lines as there's room for (1.10.2): the whole story when it fits, and "more" only for what doesn't
        for (int lines = 1; lines <= 12; lines++) for (int room : new int[] {2, 3, 4, 5, 6, 7, 9}) {
            TextView s = page.synopsis; s.setMaxLines(FilmPage.LINES); String tale = ""; while (true) { s.setMaxLines(99); s.setText(DetailsSheet.flat(tale + open)); if (s.getLayout().getLineCount() > lines) break; tale += open; }
            s.setMaxLines(FilmPage.LINES); page.fullSynopsis = tale; page.ask(s, tale); int had = s.getLayout().getLineCount(), fits = Math.max(3, Math.min(7, room)); String at = had + " lines, room for " + room;
            for (int go = 0; go < 3; go++) { boolean again = page.fits(s, 200 + s.getMeasuredHeight(), 200 + 6 + 30 * room + 29); is(go == 0 && fits != 7, again, "measured again once, never round and round: " + at); if (go == 1) View.turn(); }
            s.setMaxLines(99); int long_ = DetailsSheet.flat(tale).length(); boolean whole = s.getText().length() == long_; s.setMaxLines(fits); is(fits, s.getMaxLines(), at); is(whole, !s.focusable, "more when it isn't all there: " + at); is(true, whole == !s.getText().toString().endsWith(more), "and it says so: " + at);
            page.fits(s, 200 + s.getMeasuredHeight(), 200 + 6 + 30 * 7); View.turn(); s.setMaxLines(99); int needs = 0; { TextView full = new TextView(c); full.setMaxLines(99); full.setText(DetailsSheet.flat(tale)); needs = full.getLayout().getLineCount(); } is(needs <= 7, s.getText().length() == long_, "more room again: what fits is whole again: " + at); is(needs > 7, s.focusable, "without the word then: " + at);
        }
        // another one comes when the words are up: in as many lines as the one before had, never more than fit, and it settles
        for (int had = 1; had <= 7; had++) for (int room : new int[] {3, 5, 7}) for (String late : new String[] {open, en}) {
            page.keep(had); page.synopsis.setMaxLines(FilmPage.LINES); page.fullSynopsis = late; page.ask(page.synopsis, late); int want = Math.min(had, room); String at = had + " lines, room for " + room;
            page.fits(page.synopsis, 200 + page.synopsis.getMeasuredHeight(), 200 + 6 + 30 * room + 29); View.turn(); is(want + "/" + want, page.synopsis.getMinLines() + "/" + page.synopsis.getMaxLines(), "its own lines: " + at); int asked = TextView.asked;
            for (int go = 0; go < 3; go++) is(false, page.fits(page.synopsis, 200 + page.synopsis.getMeasuredHeight(), 200 + 6 + 30 * room + 29), "and that's that: " + at); is(asked, TextView.asked, "nothing asked for again, or it would be laid out for ever"); is(true, page.synopsis.getLayout().getLineCount() <= want, at);
        }
        page.keep(0);
        page.fullSynopsis = ""; page.synopsis.setMaxLines(7); page.ask(page.synopsis, "Loading"); View.turn(); is(true, page.fits(page.synopsis, 236, 300), "no story yet: only its lines"); View.turn(); is(false, page.synopsis.focusable, "nothing to open");
    }

    static String up(DetailsSheet p) { return (p.pics.bm == null ? "none" : p.pics.bm.name) + "/" + (p.logoView.bm == null ? "none" : p.logoView.bm.name); }
    static void filmPictures() {
        Img.asked = 0; DetailsSheet p = new DetailsSheet(); DetailsSheet.NavNode film = new DetailsSheet.NavNode(), who = new DetailsSheet.NavNode(), bare = new DetailsSheet.NavNode(); film.item = new Nuvio.Item(); film.item.art = "still"; film.item.logo = "logo"; bare.item = new Nuvio.Item(); who.person = true;
        fresh(); p.show(film); work(); View.turn(); work(); is("still/cut logo", up(p), "the film's picture and its logo"); is(true, p.pictureIn, "its words may come"); is("1 1", p.pics.shown + " " + p.shaded, "shown once, and its shade made for it");
        // it's up already: Home had it, and the page took it over
        DetailsSheet had = new DetailsSheet(); had.pics.bm = p.pics.bm; Img.same = p.pics.bm; had.show(film); work(); View.turn(); work(); is(0, had.pics.shown, "the one that's up isn't shown again"); is(true, had.pictureIn, "and the words needn't wait"); Img.same = null;
        // behind a player, the page still open
        p.letGo(); is("none/cut logo", up(p), "Home hands back its pictures: so does the page; the logo keeps the text where it is");
        int asked = Img.asked; p.picturesBack(); work(); View.turn(); is("still/cut logo", up(p), "back: there again"); is(asked + 1, Img.asked, "and only that one asked for");
        p.picturesBack(); is(asked + 1, Img.asked, "there already: nothing asked");
        // left while it was still on its way
        Img.slow = new ArrayList<>(); p.pics.bm = null; p.show(film); String[] actor = {null}; Img.load(p.act, "actor", 88, 0, p, null, b -> actor[0] = b.name); p.letGo(); is("none/none", up(p), "left before it came"); U.run(Img.slow); work(); View.turn(); is("actor", actor[0], "an actor's photo on its way still comes: nobody would ask for it again"); is("still/cut logo", up(p), "and so do these two"); asked = Img.asked; p.picturesBack(); is(asked, Img.asked, "so back there's nothing to ask");
        p.show(film); p.letGo(); p.picturesBack(); U.run(Img.slow); work(); View.turn(); is("still/cut logo", up(p), "back before it came: there too");
        // you're on another film by then
        p.show(film); int shown = p.pics.shown; p.pics.bm = null; p.show(bare); U.run(Img.slow); work(); View.turn(); is(shown, p.pics.shown, "the film before's never comes onto this one"); Img.slow = null;
        // no picture at all: plain dark, and its words come; what stood in for it on Home may stay
        p.pics.bm = new Bitmap("before"); int none = p.pics.none; int said = p.said(); p.show(bare); work(); is(said, p.said(), "the words wait till it's gone"); SystemClock.now += 400; work(); View.turn(); is(said + 1, p.said(), "and come then"); is("none/none", up(p), "not the picture of the film before"); is(none + 1, p.pics.none, "it fades"); is(true, p.pictureIn, "and the words come");
        is(true, p.floor, "the dark under it comes along, so Home never shines through"); p.home = new DetailsSheet.HeroWall(); p.home.bm = p.pics.bm = new Bitmap("greeting"); p.itsName = new View(); p.floor = false; p.show(bare); is("greeting/none", up(p), "what Home had up for it stays"); is(false, p.floor, "as it was");
        p.pics.bm = new Bitmap("another film"); p.show(bare); is("none/none", up(p), "back from another film, whose picture is up by now: not that one"); p.itsName = null; p.home = null;
        // it takes longer than the words wait (Codex, 1.10.2): they never come over another film's picture
        Img.slow = new ArrayList<>(); p.pics.bm = new Bitmap("another film"); none = p.pics.none; said = p.said(); p.show(film); p.late.run(); is("none/none", up(p), "the film before's fades"); is(said, p.said(), "the words wait till it's gone"); SystemClock.now += 399; work(); is(said, p.said(), "all of it"); SystemClock.now++; work(); is(said + 1, p.said(), "and then they come"); is(none + 1, p.pics.none, "it fades once"); is(false, p.pictureIn, "its own isn't there yet");
        U.run(Img.slow); work(); View.turn(); is("still/none", up(p), "and comes when it's here; its name stays in letters, or the words would move"); is(said + 1, p.said(), "the words are there already"); none = p.pics.none; p.words.to = 0; p.pictureIn = false; p.late.run(); is(none, p.pics.none, "one that's just fading in stays");
        // its own comes while the one before is still fading
        p.pics.bm = new Bitmap("another film"); said = p.said(); p.show(film); p.late.run(); SystemClock.now += 10; U.run(Img.slow); SystemClock.now += 350; work(); View.turn(); is(true, p.pictureIn, "its own is there"); is(said, p.said(), "the other not gone yet"); SystemClock.now += 40; work(); is(said + 1, p.said(), "now it is"); Img.slow = null;
        // it turns out to have none, just before the words would have come anyway
        p.pics.bm = new Bitmap("another film"); said = p.said(); p.show(bare); SystemClock.now += 100; p.late.run(); is(said, p.said(), "they wait for the fade that's going on"); SystemClock.now += 300; work(); is(said + 1, p.said(), "and come after it"); said = p.said(); p.show(bare); is(said + 1, p.said(), "nothing up: no need to wait");
        p.home = new DetailsSheet.HeroWall(); p.home.bm = p.pics.bm = new Bitmap("its own on Home"); p.itsName = new View(); Img.slow = new ArrayList<>(); p.show(film); p.late.run(); is("its own on Home", p.pics.bm.name, "what Home had of this very film stays"); U.run(Img.slow); work(); View.turn(); Img.slow = null; p.itsName = null; p.home = null;
        // a person: the film's picture stays behind the words, also after a player
        p.show(film); work(); View.turn(); p.show(who); is("still/cut logo", up(p), "a person: the film stays behind"); p.letGo(); asked = Img.asked; p.picturesBack(); work(); View.turn(); is("still", p.pics.bm.name, "and it's there again after a player"); is(asked + 1, Img.asked, "that one only");
        // closed and gone
        for (DetailsSheet.NavNode n : new DetailsSheet.NavNode[] {film, who}) { p.open = true; p.show(film); work(); View.turn(); if (n == who) p.show(who); p.nameThere = new View(); p.tint = 5; p.open = false; p.letGo(); is("none/none null null", up(p) + " " + p.nameThere + " " + p.tint, "closed: nothing stays in memory"); asked = Img.asked; p.picturesBack(); is(asked, Img.asked, "Home comes back without the page: nothing is asked for"); }
    }

    static void longName() {
        Line l = new Line(); l.titleText.px = 50; l.meta.px = 25; Nuvio.Item it = new Nuvio.Item(); it.year = "2022"; it.genre = "Sci-Fi & Fantasy, Action & Adventure"; it.durationMs = 70 * 60000L; it.contentRating = "TV-14"; it.rating = "\u2605 7.3";
        String all = it.meta(), s = "  \u00b7  "; is("2022" + s + it.genre + s + "70m" + s + "TV-14" + s + it.rating, all, "all of it, as ever");
        String[] want = {all, "2022" + s + "Sci-Fi & Fantasy, Action & Adventure" + s + it.rating, "2022" + s + "Sci-Fi & Fantasy" + s + it.rating, "2022" + s + it.rating}; int at = 0; Set<Integer> seen = new TreeSet<>();
        for (int n = 1; n <= 46; n++) { it.title = new String(new char[n]).replace('\0', 'x'); String got = l.of(it); int now = Arrays.asList(want).indexOf(got); is(true, now >= at, "a longer name never gets more behind it: " + got); at = now; seen.add(now); is(true, l.whole(), "the name is whole: " + n + " letters, " + got); if (at > 0) { String was = want[at - 1]; is(true, l.titleText.p.measureText(it.title) + V.dp(14) + l.meta.p.measureText(was) > 1920 - 256 - 4, "and nothing goes that had room"); } }
        is("[0, 1, 2, 3]", seen, "how long and the age rating first, then a genre at a time"); it.title = new String(new char[90]).replace('\0', 'x'); is(want[3], l.of(it), "far too long: it ends in dots, with the year and the score behind it");
        is(1f, l.end(), "the shade as far as the words"); it.genre = null; it.durationMs = 0; it.runtime = "1h 10m"; is("2022" + s + it.rating, l.of(it), "without genres"); it.title = "x"; is("2022" + s + "1h 10m" + s + "TV-14" + s + it.rating, l.of(it), "and all of it with a short name"); it.year = it.rating = it.runtime = it.contentRating = null; is("", l.of(it), "nothing known"); is((128 + 28f) / 1920, l.end(), "only the name");
        l.oneLine = false; it.genre = "Drama"; it.contentRating = "TV-14"; it.title = new String(new char[90]).replace('\0', 'x'); is("Drama" + s + "TV-14", l.of(it), "a service's page has a line for it: nothing goes");
    }

    static void actors() {
        for (int high : new int[] {325 - 84, 331 - 84}) for (boolean apps : new boolean[] {true, false}) { // the sums of FinishingChecks: apps 72, films 170, people 136
            Strip s = new Strip(); s.found.height = high; View heading = new View(); heading.height = 12; s.peopleSec.children.add(heading); int films = apps ? 72 : 0; s.peopleSec.top = films + 170 + 10; s.peopleSec.height = 136; s.peopleSec.vis = View.GONE;
            is(false, s.says(), "no actors: nothing said"); s.peopleSec.vis = View.VISIBLE; is(apps, s.says(), "with apps and films over them they're out of sight, and it says so; without apps their heading shows");
            s.found.y = Strip.rowTo(s.peopleSec.top, s.peopleSec.top + 136, 0, high); is(false, s.says(), "down there: it's gone"); s.found.y = Strip.rowTo(films, films + 170, s.found.y, high); is(false, s.says(), "back up at the films their heading stays in sight"); s.found.y = 0; is(apps, s.says(), "at the apps again: said again");
        }
    }

    static void lessRoom() {
        fresh(); Img.asked = 0; Home h = new Home(); h.film("a"); work(); is(184, h.high(), "full size: made for 92 dp"); h.room(); is(1, Img.asked, "the same room: nothing asked"); h.classicFull = true; h.room(); work(); is(104, h.high(), "a fourth row: made for the 52 it gets"); h.film("b"); work(); is(104, h.high(), "the next film too"); h.classicFull = false; h.room(); work(); is(184, h.high(), "the row goes: full size again");
        fresh(); h.film("a"); h.classicFull = true; h.room(); work(); is(104, h.high(), "the row came while the logo was on its way: the last one stands"); h.film(null); int asked = Img.asked; h.classicFull = false; h.room(); is(asked, Img.asked, "no logo: nothing to ask"); is(0, h.high(), "and none comes");
        h.film("a"); work(); h.away = true; asked = Img.asked; h.classicFull = true; h.room(); is(asked, Img.asked, "behind a player: not now"); h.away = false; h.classicFull = false; h.room(); h.classicFull = true; h.room(); h.film("c"); work(); is("cut c", h.heroLogo.bm.name, "an older film's logo never lands");
        h = new Home(); fresh(); h.film("a"); h.classicFull = true; h.room(); h.film("b"); h.heroLogo.setImageDrawable(null); U.run(U.art); U.run(U.main); is("cut b", h.heroLogo.bm.name, "nor one made again for it");
        // the next film's logo is there at once (made before, for this height), while the last one's is still being made again
        h = new Home(); fresh(); h.classicFull = true; h.film("b"); work(); h.classicFull = false; h.film("a"); work(); h.classicFull = true; h.room(); h.film("b"); is("cut b", h.heroLogo.bm.name, "at once"); work(); is("cut b", h.heroLogo.bm.name, "and it stays: the other film's comes too late");
        // the same film: more room, and less again before that one was ready, or the other way round
        h = new Home(); fresh(); h.film("a"); work(); h.classicFull = true; h.room(); h.classicFull = false; h.room(); is(184, h.high(), "back to the room it had: at once"); work(); is(184, h.high(), "and the one in between comes too late");
        fresh(); h.classicFull = true; h.film("a"); work(); h.classicFull = false; h.film("a"); h.classicFull = true; h.room(); is(104, h.high(), "the first asking still on its way"); work(); is(104, h.high(), "it comes too late as well");
        // back from a player without internet
        h.heroLogo.setImageDrawable(null); h.loadHeroLogo("a"); work(); is(104, h.high(), "back: its logo"); is(View.GONE, h.heroTitle.getVisibility(), "instead of the name");
        Img.none = true; h.loadHeroLogo("a"); is(104, h.high(), "asked again in vain: it stays"); is(View.GONE, h.heroTitle.getVisibility(), "still without the name");
        h.heroLogo.setImageDrawable(null); Img.slow = new ArrayList<>(); h.loadHeroLogo("a"); h.loadHeroLogo("a"); for (Runnable r : new ArrayList<>(Img.slow)) r.run(); is(View.VISIBLE, h.heroTitle.getVisibility(), "nothing to be had, asked twice: the name"); is(View.GONE, h.heroLogo.getVisibility(), "instead of it"); Img.slow = null; Img.none = false;
        // a film without a logo right after one with; and one that comes while Home is away
        fresh(); h.film("a"); h.film(null); work(); is(0, h.high(), "never the logo of the film before"); is(View.VISIBLE, h.heroTitle.getVisibility(), "its own name");
        fresh(); h.classicFull = false; h.film("a"); work(); h.heroToken++; h.classicFull = true; h.room(); h.shown(null); work(); is(0, h.high(), "nor when there was less room while that one faded out"); is(View.VISIBLE, h.heroTitle.getVisibility(), "its own name again");
        h.film("b"); h.away = true; work(); is(0, h.high(), "not put up behind a player"); is("b", h.heroLogoUrl, "but remembered"); h.away = false;
        // GitHub #35: a logo's site that gives no answer, as Nuvio's own links in Continue watching can
        final String tmdb = "https://image.tmdb.org/t/p/w1280/t.png", other = "https://image.tmdb.org/t/p/w1280/o.png";
        h = new Home(); h.it = new Nuvio.Item(); h.it.logo = "a"; fresh(); Img.none = true; h.film("a"); work(); is(true, h.asks > 0, "no answer: TMDB is asked"); is(View.VISIBLE, h.heroTitle.getVisibility(), "meanwhile its name"); is(false, LogoFit.unfit("a"), "and the next time it's tried again");
        Img.none = false; h.answer.accept(tmdb); work(); is("cut " + tmdb, h.heroLogo.bm.name, "TMDB's in its place"); is(tmdb, h.it.logo, "kept"); is(View.GONE, h.heroTitle.getVisibility(), "instead of the name");
        h.asks = 0; fresh(); Img.none = true; h.film(other); work(); U.run(U.main); is(0, h.asks, "TMDB's own without an answer: not asked again and again"); Img.none = false;
        h = new Home(); h.it = new Nuvio.Item(); h.it.logo = "a"; fresh(); Img.slow = new ArrayList<>(); h.film("a"); work(); is(1, h.asks, "nothing heard for a while: asked too"); for (Runnable r : new ArrayList<>(Img.slow)) r.run(); Img.slow = null; work(); is("cut a", h.heroLogo.bm.name, "but its own came first"); h.answer.accept(tmdb); work(); is("cut a", h.heroLogo.bm.name, "then that one stays, no second one over it"); is("a", h.it.logo, "also the next time");
        h = new Home(); h.it = new Nuvio.Item(); fresh(); Img.slow = new ArrayList<>(); h.film("a"); h.film(null); work(); is(0, h.asks, "and not for the title before"); h.film("a"); h.away = true; work(); is(0, h.asks, "nor behind a player"); Img.slow = null;
    }

    static void stopped() {
        View v = new View(); U.still = false; Motion.zoom(v, 1.1f, 150); U.still = true; Motion.zoom(v, 1.1f, 150); v.frame(); is("1.0/1.0", v.scaleX + "/" + v.scaleY, "still growing as Reduced motion goes on: it stops, and stays small");
        v = new View(); U.still = false; Motion.fadeIn(v, .35f, 240); v.animate().alpha(.5f); U.still = true; Motion.fadeIn(v, .35f, 240); v.frame(); is(1f, v.alpha, "a title that was fading is there, whole");
        v = new View(); v.moveX = 40; v.moveY = 9; U.still = false; v.animate().translationX(20).translationY(20).start(); U.still = true; Motion.settle(v, 200); v.frame(); is("0.0/0.0", v.moveX + "/" + v.moveY, "a tile on its way is in its place");
        v = new View(); U.still = false; Motion.fade(v, .4f, 140); U.still = true; Motion.fade(v, 1f, 140); v.frame(); is(1f, v.alpha, "a ring"); U.still = false;
        Motion.zoom(v, 1.1f, 150); Motion.fade(v, .2f, 150); v.frame(); is("1.1/0.2", v.scaleX + "/" + v.alpha, "without it, growing and fading go together as ever");
    }

    public static void main(String[] a) { logos(); lastRows(); words(); covers(); coverAgain(); story(); filmPictures(); longName(); actors(); lessRoom(); stopped(); System.out.println("PASS finishing touches, run: " + checks + " checks"); }
}
""",
}
FAKE = {
    "android/content/Context": "public class Context { public Context getApplicationContext() { return this; } public Object getContentResolver() { return this; } }",
    "android/content/SharedPreferences": "public interface SharedPreferences { boolean contains(String k); boolean getBoolean(String k, boolean d); }",
    "android/provider/Settings": "public class Settings { public static class Global { public static final String ANIMATOR_DURATION_SCALE = \"a\"; public static float getFloat(Object r, String k, float d) { return d; } } }",
    "android/graphics/Bitmap": "public class Bitmap { public final String name; public int high; public Bitmap(String n) { name = n; } }",
    "android/graphics/Canvas": "public class Canvas { public int calls; public void drawRect(Rect r, Paint p) { calls++; } public void save() {} public void restore() {} public void translate(float x, float y) {} }",
    "android/graphics/ColorFilter": "public class ColorFilter {}",
    "android/graphics/Typeface": "public class Typeface {}",
    "android/graphics/PixelFormat": "public class PixelFormat { public static final int OPAQUE = -1; }",
    "android/graphics/Shader": "public class Shader { public enum TileMode { CLAMP } }",
    "android/graphics/RadialGradient": "public class RadialGradient extends Shader { public static int made; public RadialGradient(float x, float y, float r, int a, int b, TileMode m) { made++; } }",
    "android/graphics/Paint": "public class Paint { public static final int ANTI_ALIAS_FLAG = 1, SUBPIXEL_TEXT_FLAG = 128; public float size = 1, narrow = 1; public Paint() {} public Paint(int f) {} public void setTypeface(Typeface t) {} public void setColor(int c) {} public void setShader(Shader s) {} public void setTextSize(float s) { size = s; } public void setTextScaleX(float s) { narrow = s; } public int breakText(CharSequence s, int from, int to, boolean f, float room, float[] w) { int n = 0; while (from + n < to && measureText(s.subSequence(from, from + n + 1).toString()) <= room) n++; return n; }"
        " public float measureText(String s) { float w = 0; for (int i = 0; i < s.length(); i++) w += s.charAt(i) == ' ' ? .26f : s.charAt(i) > 0x2E80 ? 1f : .56f; return w * size * narrow; } }",
    "android/graphics/Rect": "public class Rect { public int left, top, right, bottom; public Rect() {} public Rect(int l, int t, int r, int b) { set(l, t, r, b); } public void set(int l, int t, int r, int b) { left = l; top = t; right = r; bottom = b; } public int width() { return right - left; } public int height() { return bottom - top; } }",
    "android/graphics/drawable/Drawable": "import android.graphics.*;\npublic abstract class Drawable { private final Rect b = new Rect(); public final Rect getBounds() { return b; } public void setBounds(int l, int t, int r, int m) { if (b.left == l && b.top == t && b.right == r && b.bottom == m) return; b.set(l, t, r, m); onBoundsChange(b); }"
        " protected void onBoundsChange(Rect r) {} public abstract void draw(Canvas c); public abstract void setAlpha(int a); public abstract void setColorFilter(ColorFilter f); public abstract int getOpacity(); }",
    "android/text/TextPaint": "public class TextPaint extends android.graphics.Paint { public TextPaint(int f) { super(f); } }",
    "android/text/TextUtils": "public class TextUtils { public enum TruncateAt { END } public static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; } public static String join(CharSequence d, Iterable<String> p) { return String.join(d, p); } }",
    "android/text/Layout": "public class Layout { public enum Alignment { ALIGN_CENTER, ALIGN_NORMAL } public static final int BREAK_STRATEGY_SIMPLE = 0; public java.util.List<Integer> starts = new java.util.ArrayList<>(); public int cut; public int getLineCount() { return starts.size(); } public int getLineStart(int i) { return starts.get(i); } public int getEllipsisCount(int i) { return i == starts.size() - 1 ? cut : 0; } public int getHeight() { return 20; } public void draw(android.graphics.Canvas c) { c.calls++; } }",
    "android/text/StaticLayout": "public class StaticLayout extends Layout { public static int made; static TextPaint last; /** How large and how squeezed the last words are. */ public static String how() { return String.join(\"x\", String.valueOf(last.size), String.valueOf(last.narrow)); } public static class Builder { public static Builder obtain(CharSequence s, int a, int b, TextPaint p, int w) { last = p; return new Builder(); } public Builder setAlignment(Alignment a) { return this; } public Builder setIncludePad(boolean b) { return this; }"
        " public Builder setMaxLines(int n) { return this; } public Builder setLineSpacing(float a, float b) { return this; } public Builder setBreakStrategy(int s) { return this; } public Builder setEllipsize(TextUtils.TruncateAt t) { return this; } public StaticLayout build() { made++; return new StaticLayout(); } } }",
    "android/text/SpannableString": "public class SpannableString implements Spanned { final String s; public SpannableString(CharSequence c) { s = c.toString(); } public void setSpan(Object o, int a, int b, int f) { if (!s.substring(a, b).equals(\"more\")) throw new AssertionError(\"the colour is on: \" + s.substring(a, b)); } public int length() { return s.length(); } public char charAt(int i) { return s.charAt(i); } public CharSequence subSequence(int a, int b) { return s.substring(a, b); } public String toString() { return s; } }",
    "android/text/Spanned": "public interface Spanned extends CharSequence {}",
    "android/text/style/CharacterStyle": "public abstract class CharacterStyle { public abstract void updateDrawState(android.text.TextPaint p); }",
    "android/util/TypedValue": "public class TypedValue {}",
    "android/animation/Animator": "public class Animator { }",
    "android/animation/AnimatorListenerAdapter": "public class AnimatorListenerAdapter { public void onAnimationEnd(Animator a) {} }",
    "android/animation/ValueAnimator": "public class ValueAnimator extends Animator { public interface AnimatorUpdateListener { void onAnimationUpdate(ValueAnimator a); } public static ValueAnimator ofFloat(float... f) { return new ValueAnimator(); }"
        " public ValueAnimator setDuration(long d) { return this; } public void setInterpolator(Object i) {} public void addUpdateListener(AnimatorUpdateListener l) {} public void addListener(AnimatorListenerAdapter l) {} public Object getAnimatedValue() { return 1f; } public void start() {} }",
    "android/view/animation/DecelerateInterpolator": "public class DecelerateInterpolator { public DecelerateInterpolator() {} public DecelerateInterpolator(float f) {} }",
    "android/view/ViewPropertyAnimator": "public class ViewPropertyAnimator { final java.util.Map<String, Float> to = new java.util.TreeMap<>(); private ViewPropertyAnimator go(String p, float v) { to.put(p, v); return this; } public ViewPropertyAnimator scaleX(float v) { return go(\"scaleX\", v); } public ViewPropertyAnimator scaleY(float v) { return go(\"scaleY\", v); } public ViewPropertyAnimator alpha(float v) { return go(\"alpha\", v); } public ViewPropertyAnimator translationX(float v) { return go(\"x\", v); } public ViewPropertyAnimator translationY(float v) { return go(\"y\", v); }"
        " public ViewPropertyAnimator setDuration(long d) { return this; } public ViewPropertyAnimator setInterpolator(android.view.animation.DecelerateInterpolator i) { return this; } public ViewPropertyAnimator withLayer() { return this; } public ViewPropertyAnimator withEndAction(Runnable r) { return this; } public void start() {} public void cancel() { to.clear(); } }",
    "android/widget/TextView": "import android.text.*;\npublic class TextView extends android.view.View { public final TextPaint p = new TextPaint(0); public float px = 20; private String s = \"\"; private CharSequence is = s; private Layout lay = new Layout(); public TextView(android.content.Context c) { width = 1000; } public TextPaint getPaint() { p.size = px; return p; } public CharSequence getText() { return is; } public int getPaddingLeft() { return 12; } public int getPaddingRight() { return 12; } public Layout getLayout() { return lay; } private int max = 3, min; public static int asked; public int getMinLines() { return min; } public void setMinLines(int n) { min = n; asked++; } public int getMaxLines() { return max; } public void setMaxLines(int n) { max = n; setText(is); } public int getLineHeight() { return 30; } public int getPaddingTop() { return 3; } public int getPaddingBottom() { return 3; } public int getMeasuredHeight() { return 6 + 30 * lay.getLineCount(); }"
        " /** {@code max} lines, broken where Android does: at a space, between two Japanese signs, at a new line, or in a word that's longer than a line. */ public void setText(CharSequence c) { is = c; s = c.toString(); lay = new Layout(); int from = 0; float room = width - 24; getPaint(); while (from < s.length() || from == 0) { if (lay.starts.size() == max) { lay.cut = s.length() - from + 1; return; } lay.starts.add(from); int nl = s.indexOf('\\n', from), end = nl < 0 ? s.length() : nl, n = from + p.breakText(s, from, end, true, room, null); if (n >= end) { if (nl < 0) return; from = nl + 1; continue; }"
        " int at = n; while (at > from && s.charAt(at) != ' ' && s.charAt(at - 1) != ' ' && s.charAt(at - 1) < 0x2E80) at--; if (at == from) at = n; while (at < s.length() && s.charAt(at) == ' ') at++; from = at; } } }",
    "android/view/View": "public class View { public static final java.util.List<Runnable> queue = new java.util.ArrayList<>(); /** What was posted, in turn. */ public static void turn() { while (!queue.isEmpty()) queue.remove(0).run(); } public boolean post(Runnable r) { queue.add(r); return true; } public boolean postDelayed(Runnable r, long ms) { return post(r); } public boolean removeCallbacks(Runnable r) { queue.removeIf(q -> q == r); return true; } public boolean focusable; public void setFocusable(boolean b) { focusable = b; } public void setFocusableInTouchMode(boolean b) {} public boolean hasFocus() { return false; } public static final int INVISIBLE = 4; public int getVisibility() { return vis; }"
        " public float scaleX = 1, scaleY = 1, alpha = 1, moveX, moveY; private final ViewPropertyAnimator moves = new ViewPropertyAnimator(); public ViewPropertyAnimator animate() { return moves; } public float to(String p) { return moves.to.getOrDefault(p, -1f); } public void setScaleX(float f) { scaleX = f; } public void setScaleY(float f) { scaleY = f; } public void setAlpha(float f) { alpha = f; } public float getAlpha() { return alpha; } public void setTranslationX(float f) { moveX = f; } public void setTranslationY(float f) { moveY = f; }"
        " /** The next frame: what still moves has its way. */ public void frame() { for (java.util.Map.Entry<String, Float> e : moves.to.entrySet()) switch (e.getKey()) { case \"scaleX\": scaleX = e.getValue(); break; case \"scaleY\": scaleY = e.getValue(); break; case \"alpha\": alpha = e.getValue(); break; case \"x\": moveX = e.getValue(); break; default: moveY = e.getValue(); } moves.to.clear(); } public interface OnLayoutChangeListener { void onLayoutChange(View v, int l, int t, int r, int b, int wl, int wt, int wr, int wb); } public final java.util.List<OnLayoutChangeListener> laid = new java.util.ArrayList<>(); public void addOnLayoutChangeListener(OnLayoutChangeListener o) { laid.add(o); } public void removeOnLayoutChangeListener(OnLayoutChangeListener o) { laid.remove(o); } public void layout(int w, int h) { width = w; height = h; for (OnLayoutChangeListener o : new java.util.ArrayList<>(laid)) o.onLayoutChange(this, 7, 9, 7 + w, 9 + h, 0, 0, 0, 0); } public android.graphics.drawable.Drawable getBackground() { return null; } public static final int VISIBLE = 0, GONE = 8, FOCUS_UP = 33, FOCUS_DOWN = 130; public int top, height, vis; public Object tag; public int getTop() { return top; } public int getBottom() { return top + height; } public int getHeight() { return height; } public int width; public int getWidth() { return width; } public void setVisibility(int v) { vis = v; }"
        " public void setTag(Object o) { tag = o; } public Object getTag() { return tag; } public android.content.Context getContext() { return null; } public boolean isLaidOut() { return true; } public boolean requestFocus() { return true; } public void getDrawingRect(android.graphics.Rect r) { r.set(0, 0, 100, height); } }",
    "android/view/ViewGroup": "public class ViewGroup extends View { public final java.util.List<View> children = new java.util.ArrayList<>(); public int getChildCount() { return children.size(); } public View getChildAt(int i) { return children.get(i); } }",
    "android/view/FocusFinder": "public class FocusFinder { public static FocusFinder getInstance() { return new FocusFinder(); } public View findNextFocus(ViewGroup g, View v, int d) { return v; } }",
    "android/widget/LinearLayout": "public class LinearLayout extends android.view.ViewGroup {}",
    "android/widget/ImageView": "import android.graphics.*;\npublic class ImageView extends android.view.View { public android.graphics.drawable.Drawable bg; public int drawn; public Bitmap bm; private int most; public void setMaxHeight(int h) { most = h; } public int getMaxHeight() { return most; } public void setImageBitmap(Bitmap b) { bm = b; } public Object getDrawable() { return bm; } public void setImageDrawable(Object o) { bm = null; } public void setBackground(android.graphics.drawable.Drawable d) { bg = d; } public android.graphics.drawable.Drawable getBackground() { return bg; }"
        " /** As Android: a background gets its size when it's drawn. */ public void draw(int w, int h) { Canvas c = new Canvas(); if (bg != null) { bg.setBounds(0, 0, w, h); bg.draw(c); } drawn += c.calls; } }",
    "android/widget/HorizontalScrollView": "public class HorizontalScrollView extends android.view.ViewGroup { public void setSmoothScrollingEnabled(boolean b) {} }",
    "android/widget/ScrollView": "import android.view.*; import android.graphics.Rect;\npublic class ScrollView extends ViewGroup { public ViewGroup child; public View focus; public int y; public boolean smooth = true, glided; public final java.util.List<Runnable> posted = new java.util.ArrayList<>(); public ScrollView(android.content.Context c) {}"
        " @Override public int getChildCount() { return child == null ? 0 : 1; } @Override public View getChildAt(int i) { return child; } public int getScrollY() { return y; } public int getVerticalFadingEdgeLength() { return 0; } public boolean isSmoothScrollingEnabled() { return smooth; } public void setSmoothScrollingEnabled(boolean b) { smooth = b; } public void scrollTo(int x, int y) {} public void smoothScrollTo(int x, int y) {} public View findFocus() { return focus; }"
        " public void smoothScrollBy(int x, int by) { glided = true; to(by); } public void scrollBy(int x, int by) { glided = false; to(by); } private void to(int by) { y = Math.max(0, Math.min(Math.max(0, child.getHeight() - height), y + by)); }"
        " public void offsetDescendantRectToMyCoords(View v, Rect r) { r.set(r.left, r.top + v.getTop(), r.right, r.bottom + v.getTop()); } public boolean arrowScroll(int d) { return true; } protected int computeScrollDeltaToGetChildRectOnScreen(Rect r) { return 0; } protected float getBottomFadingEdgeStrength() { return 1f; }"
        " public boolean post(Runnable r) { posted.add(r); return true; } public void run() { java.util.List<Runnable> now = new java.util.ArrayList<>(posted); posted.clear(); for (Runnable r : now) r.run(); } }",
}
java = Path(os.environ["JAVA_HOME"]) / "bin" if os.environ.get("JAVA_HOME") else Path("")
with tempfile.TemporaryDirectory() as tmp:
    names = []
    for path, text in FAKE.items():
        names.append(Path(tmp) / (path + ".java"))
        names[-1].parent.mkdir(parents=True, exist_ok=True)
        names[-1].write_text("package " + path.rsplit("/", 1)[0].replace("/", ".") + ";\n" + text, encoding="utf-8")
    for name, text in FILES.items():
        names.append(Path(tmp) / (name + ".java"))
        names[-1].write_text(text, encoding="utf-8")
    subprocess.run([str(java / "javac"), "-nowarn", "-encoding", "UTF-8", "-d", tmp + "/out"] + [str(n) for n in names], check=True)
    subprocess.run([str(java / "java"), "-Dfile.encoding=UTF-8", "-cp", tmp + "/out", "com.vesper.home.Probe"], check=True)
