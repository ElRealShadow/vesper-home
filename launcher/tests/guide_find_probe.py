"""Find channel and Favourites in the TV guide (1.9.3): plays both with the guide's own code.

The filters, the search, the category menu, the grid's rows and highlight, zapping and the buttons are cut out of
GuideActivity as they are; the views, the glass field and the saved settings are small stand-ins. Then a playlist of
10,000 made-up channels. Favourites from other countries (GitHub #25) come from made-up lists, one step at a time.
What it can't tell: how a TV's keyboard behaves, how it looks and what the real lists hold.
"""
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"
guide = (src / "GuideActivity.java").read_text(encoding="utf-8")
index = (src / "SettingsIndex.java").read_text(encoding="utf-8")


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


parts = "\n".join(block(guide, s) for s in (
    "static final class Ch {", "private void playingIs(", "private void failStream() {", "private void setChannels(", "private void focusPending() {", "private boolean plWaits() {", "private void chose() {", "private boolean matchCat(", "private boolean matchSrc(",
    "private boolean matchLang(", "static String plain(String s) {", "private boolean matchFind(", "private void endFind() {", "private void leaveFind() {",
    "private boolean findAnywhere() {", "private int foundAnywhere() {", "private void applyGroup() {", "private void noChannels(", "private void showCover(", "private void updateChips() {",
    "private String typed() {", "private String savedSrcF() {", "private Ch current(", "private void openMenu(", "private void openDrop(", "private View findRow() {", "private void closeDrop() {",
    "private void loadFilters() {", "private void zap(", "private void startZapIn(", "private void dropZap() {", "private void loadAgain() {", "private int goTo(", "private void watch(", "private void openSources() {", "private void previewFocused() {", "private void landOnFound() {", "private void relisted(", "private void stopVideo() {", "protected void onStop() {", "protected void onRestart() {",
    "private static boolean isCountry(", "static Set<String> favCountries(", "private void loadFavs() {", "private boolean favsFrom(", "private void favsIn(", "private List<Ch> pool() {", "private int favCount() {", "private String tag(Ch c) {", "private String place(Ch c) {", "static void carryOver(",
    "protected void onNewIntent(", "public boolean onKeyDown(", "public boolean onKeyUp(", "public boolean onKeyLongPress(")).replace("android.os.SystemClock.", "SystemClock.")
ask = guide.index("    private void askFind() {")
parts += "\n" + guide[ask:guide.index("\n    }\n", ask) + 6]
zap = next(l for l in guide.split("\n") if l.startswith("    private final Runnable zapStart = "))
fields = "\n".join(l for l in guide.split("\n") if l.startswith(("    private String find = ", "    private boolean findWide;", "    private boolean away;", "    private String cat = ", "    private final List<Ch> all =", "    private final List<Ch> rows =", "    private TextView openChip;", "    private final Map<String, List<Ch>> favParts", "    private final Set<String> favBusy", "    private int favFor;", "    private volatile int favToken;", "    private boolean ownIn;", "    private static final long CHANNELS_MS", "    private static final long ADDON_LINKS_MS", "    private int zapKey;", "    private long zapLet;", "    private boolean zapOn;", "    private boolean zapDue;", "    private boolean paused;", "    static final long ZAP_ON_MS")))
keys = "\n".join(l for l in guide.split("\n") if l.startswith(("    static final String P_SRC = ", "    static final int COVER_NONE = ", "    private int coverKind;")))
grid = "\n".join(block(guide, s) for s in ("        void setRows(List<Ch> l) {", "        boolean atTop() {", "        Ch sel() {", "        void focus(Ch c) {", "        void move(int d) {", "        private void ensureVisible() {"))

STUB = r'''
package com.vesper.home;
import java.text.Normalizer;
import java.util.*;
class SettingsIndex {
//LETTERS
}
public class GuideActivity extends Act {
//KEYS
//FIELDS
//PARTS
    // ------------------------------------------------------------------ stand-ins
    static final int GRID = 0, PLAYER = 1, OVERLAY = 2;
    static final String OTHER = "g:";
    static final Map<String, String> SOURCES = new LinkedHashMap<>();
    static class Prog {}
    static class JSONArray { final List<String> l = new ArrayList<>(); JSONArray(String... u) { l.addAll(Arrays.asList(u)); } int length() { return l.size(); } }
    static String good; // the link that last showed a picture: tried first
    static String urlAt(Ch c, int i) { return c.streams == null || i < 0 || i >= c.streams.length() ? "" : c.streams.l.get(i); }
    static JSONArray tryOrder(Ch c) { if (good == null || !c.streams.l.contains(good)) return c.streams; List<String> l = new ArrayList<>(c.streams.l); l.remove(good); l.add(0, good); return new JSONArray(l.toArray(new String[0])); }
    static class Playlist { static final String CC = "my", SRC = "my"; static boolean isCc(String c) { return CC.equals(c); } }
    final Set<String> plBusy = new HashSet<>(); final Map<String, List<Ch>> plParts = new HashMap<>(); boolean plChanged(String cc) { return false; }
    static class Addons { static boolean isTvCc(String cc) { return cc.startsWith("ao."); } }
    // each country's saved lists and the ones online, as the channels' ids; "!": can't be read. young: saved a moment ago
    static class Context {} static class Log { static void w(String t, String s, Throwable e) {} } static final String TAG = "";
    static final Map<String, String> disk = new TreeMap<>(), online = new TreeMap<>(); static final Set<String> young = new HashSet<>(); static final List<String> asked2 = new ArrayList<>(); static int reads;
    Context getApplicationContext() { return new Context(); } final Map<String, String[]> countries = new HashMap<>(); int loadToken = 1;
    static boolean fresh(Context c, String kind, String cc, long ms) { check(ms == (kind.equals("c") ? 43_200_000L : 600_000L), "as old as Home lets them get"); return young.contains(kind + ":" + cc); }
    static String freshList(Context c, String kind, String cc, long ms) { return ms == Long.MAX_VALUE || fresh(c, kind, cc, ms) ? disk.get(kind + ":" + cc) : null; }
    static String countryList(Context c, String kind, String cc, long ms) {
        String s = freshList(c, kind, cc, ms), k = kind + ":" + cc; if (s != null) return s;
        asked2.add(k); if (online.get(k) == null) return disk.get(k); disk.put(k, online.get(k)); young.add(k); return online.get(k);
    }
    static List<Ch> countryChannels(String cc, String ch, String now, List<Ch> was, Set<String> only) {
        reads++; List<Ch> l = new ArrayList<>(); if (ch.equals("!")) throw new IllegalStateException("unreadable");
        for (String id : ch.split(",")) { Ch c = ch(id.replace("-", ""), cc.toUpperCase() + " " + id, "news", id.equals("4") ? "eng" : "deu", !id.endsWith("-")); c.cc = cc; c.guide = true; if (only.contains(c.key())) l.add(c); }
        return l;
    }
    static class Tr {
        static String s(String t, Object... a) { return a.length == 0 ? t : t + " " + a[0]; }
    }
    static class R { static class string { static final String gd_tuning = "Tuning", gd_find = "Find channel", gd_find_hint = "Channel name", search = "Search", gd_find_none = "No channel with that name",
        gd_find_elsewhere = "With all filters off", gd_find_back = "Press Back", gd_no_channels = "No channels for this choice", gd_pick_other_filter = "Pick another", gd_fav_remove = "Remove", gd_fav_add = "Add", gd_watch_full = "Watch", open_in = "Open in", gd_category = "Category", gd_language = "Language", gd_try_link = "Try link", gd_loading_channels = "Loading channels", gd_load_failed = "Can't reach"; } }
    static class V { static final int TEXT = 1; static int accent() { return 2; } static int dp(float x) { return (int) x; } static float dpf(float x) { return x; } static Object font(Object c, int w) { return null; } static Object shape(int a, int b, int c) { return null; }
        static TextView text(Object c, String s, float z, int w, int col) { TextView t = new TextView(); t.setText(s); return t; } }
    static class Gravity { static final int CENTER_VERTICAL = 1; }
    static class TextUtils { static boolean isEmpty(String s) { return s == null || s.isEmpty(); } }
    interface Click { void onClick(View v); }
    interface FocusChange { void onFocusChange(View v, boolean has); }
    static class View {
        static final int VISIBLE = 0, INVISIBLE = 4, GONE = 8;
        int vis; Click click; List<View> kids = new ArrayList<>(); String id = "";
        void setVisibility(int v) { vis = v; } int getVisibility() { return vis; }
        void setGravity(int g) {} void setPadding(int a, int b, int c, int d) {} void setFocusable(boolean b) {} void setBackground(Object o) {} void setBackgroundColor(int c) {}
        void setOnFocusChangeListener(FocusChange f) {} void setOnClickListener(Click c) { click = c; }
        void addView(View v) { kids.add(v); } void addView(View v, Object lp) { kids.add(v); } void removeAllViews() { kids.clear(); }
        View getChildAt(int i) { return i < 0 || i >= kids.size() ? null : kids.get(i); } int getChildCount() { return kids.size(); } View getFocusedChild() { return kids.contains(focused) ? focused : null; }
        void requestFocus() { focused = this; }
        boolean hasFocus() { return focused == this || kids.contains(focused); }
        void setImageDrawable(Object o) {}
        String says() { StringBuilder b = new StringBuilder(); for (View k : kids) b.append(b.length() > 0 ? " | " : "").append(k.says()); return b.toString(); }
    }
    static class LinearLayout extends View { LinearLayout(Object c) {} static class LayoutParams { LayoutParams(int a, int b) {} LayoutParams(int a, int b, float w) {} } }
    static class TextView extends View { String text = ""; int mark = -1; String says() { return (mark == Icon.CHECK ? "✓  " : mark == Icon.STAR ? "★  " : "") + text; } void setText(String s) { text = s; } void setTextSize(int u, float s) {} void setTypeface(Object f) {} void setTextColor(int c) {} }
    static class android { static class graphics { static class drawable { static class Drawable {} } } static class util { static class TypedValue { static final int COMPLEX_UNIT_PX = 0; } } static class view { static class ViewConfiguration { static int getKeyRepeatTimeout() { return 500; } } } }
    static class KeyEvent {
        static final int KEYCODE_BACK = 4, KEYCODE_DPAD_UP = 19, KEYCODE_DPAD_DOWN = 20, KEYCODE_DPAD_LEFT = 21, KEYCODE_DPAD_RIGHT = 22, KEYCODE_DPAD_CENTER = 23, KEYCODE_ENTER = 66,
            KEYCODE_NUMPAD_ENTER = 160, KEYCODE_CHANNEL_UP = 166, KEYCODE_CHANNEL_DOWN = 167, KEYCODE_INFO = 165, KEYCODE_MENU = 82, KEYCODE_PAGE_UP = 92, KEYCODE_PAGE_DOWN = 93;
        static long now; final int code; KeyEvent() { this(0); } KeyEvent(int c) { code = c; } int getKeyCode() { return code; } long getEventTime() { return now += 1000; } // one press at a time
        int getRepeatCount() { return 0; } void startTracking() {} boolean isCanceled() { return false; }
    }
    static class Intent {}
    static class Edit { final Map<String, String> m; Edit(Map<String, String> m) { this.m = m; } Edit putString(String k, String v) { m.put(k, v); return this; } Edit putStringSet(String k, Set<String> v) { kept = v; return this; } static Set<String> kept; void apply() {} }
    static class Prefs { final Map<String, String> m = new TreeMap<>(); String getString(String k, String d) { return m.getOrDefault(k, d); } Edit edit() { return new Edit(m); } Set<String> getStringSet(String k, Set<String> d) { return saved != null ? saved : mine.favs; } GuideActivity mine; Set<String> saved; }
    interface Text { void onText(String s); }
    /** The glass field: what it opened with, and typing into it. */
    static class GlassMenu {
        boolean open; String title, initial; Text cb; View back; final GuideActivity act; GlassMenu(GuideActivity act) { this.act = act; }
        interface Pick { void onPick(int which); }
        /** The menu with a drawing before each choice: it closes, then does it, and what had the focus gets it back when nothing took it. */
        void showIcons(String title, String[] options, android.graphics.drawable.Drawable[] icons, int first, boolean middle, Pick pick) {
            check(!open && middle && icons.length == options.length, "one menu, a drawing for each choice"); back = focused; act.menu.kids.clear(); act.icons.clear();
            TextView t = new TextView(); t.setText(title); act.menu.addView(t);
            for (int i = 0; i < options.length; i++) { final int which = i; TextView o = new TextView(); o.setText(options[i]); o.click = v -> { View was = back; open = false; act.menu.vis = View.GONE; focused = null; pick.onPick(which); if (focused == null) focused = was; }; act.menu.addView(o); act.icons.add(((Icon.Mark) icons[i]).type); }
            open = true; act.menu.vis = View.VISIBLE; act.menu.getChildAt(1 + first).requestFocus();
        }
        void prompt(String title, String hint, String initial, String ok, Text cb) { this.title = title; this.initial = initial; this.cb = cb; open = true; back = focused; focused = null; }
        boolean isOpen() { return open; } void dismissImmediate(boolean restore) { open = false; act.menu.vis = View.GONE; }
        boolean handleBack() { if (!open) return false; open = false; act.menu.vis = View.GONE; focused = back; return true; }
        void type(String s) { if (s.trim().isEmpty()) return; open = false; focused = back; cb.onText(s.trim()); }
    }
    static View focused;
    final Prefs prefs = new Prefs(); { prefs.mine = this; }
    // what a channel that stops by itself does isn't played here (MoreChecks has its times): only that nothing of it is in the way
    static class WindowManager { static class LayoutParams { static final int FLAG_KEEP_SCREEN_ON = 128; } } static class Win { int flags; void addFlags(int f) { flags |= f; } void clearFlags(int f) { flags &= ~f; } } final Win win = new Win(); Win getWindow() { return win; }
    static class Again { static final long PLAYED_MS = 30_000, PULSE_MS = 5_000; void goesOn() {} boolean still(int ms, long now) { return false; } } final Again again = new Again(); static class SystemClock { static long elapsedRealtime() { return 0; } } boolean quiet; final Runnable playsTask = () -> {}, pulse = () -> {}; int fresh; void anew() { quiet = false; fresh++; }
    static final long STALE_GUIDE_MS = 1; long loadedAt; boolean loadMissed; int misses, playToken, reloads; Runnable previewTask, audioCheck;
    static class U { static class Main { void removeCallbacks(Runnable r) {} void postDelayed(Runnable r, long ms) {} void post(Runnable r) { main.add(r); Runnable b = between; between = null; if (b != null) b.run(); } } static Runnable between; static final Main MAIN = new Main(); static class Io { void execute(Runnable r) { io.add(r); } } static final Io IO = new Io(); }
    static final List<Runnable> main = new ArrayList<>(), io = new ArrayList<>();
    /** The other thread runs through; then its answers come in, {@code n} of them. */
    static void work() { while (!io.isEmpty()) io.remove(0).run(); } static void in(int n) { for (int i = 0; i < n && !main.isEmpty(); i++) main.remove(0).run(); } static void all() { work(); in(999); }
    void schedulePreview(long ms) { moved = true; } void load() { reloads++; loadToken++; favToken++; ownIn = false; }
    Set<String> favs = new HashSet<>();
    Map<String, String> catNames = new HashMap<>();
    GlassMenu glassMenu = new GlassMenu(this);
    TextView chipCc = new TextView(), chipCat = new TextView(), chipLang = new TextView(), chipSrc = new TextView();
    String starred = ""; void star(Ch c) { starred = c != null && favs.contains(c.key()) ? c.key() : ""; }
    TextView iTitle = new TextView(), iMeta = new TextView(), iDesc = new TextView(), iNext = new TextView(), iChan = new TextView(), status = new TextView(), statusSub = new TextView();
    View cover = new View(), coverIcon = new View();
    View iLogo = new View(), iBar = new View(), root = new View(), drop = new View(), dropScroll = new View(), chipBar = new View();
    { dropScroll.vis = View.GONE; for (View v : new View[] {chipCc, chipCat, chipLang, chipSrc}) chipBar.kids.add(v); }
    int mode = GRID; boolean okDown, stopped, finished, pendingWatch, softPending, sourceChanged;
    String pendingCh, playingQuality; Ch playing; int tuned, asked, streamIdx; boolean moved, rendered;
//ZAP
    static class Video { boolean plays = true; boolean isPlaying() { return plays; } void stopPlayback() { plays = false; } int place() { return -1; } } Video video = new Video();
    Map<String, String[]> countryOptions() { return new HashMap<>(); }
    String catName(String k) { return k; } String langName(String k) { return k; } String srcName(String k) { return k; }
    void updateCount() {} String told = ""; void updateInfo() { told = grid.sel() == null ? "" : grid.sel().key(); }
    void openCountries() {} void showBanner() {} View menu = new View(); { menu.vis = View.GONE; } final List<Integer> icons = new ArrayList<>(); boolean menuOpen() { return menu.vis == View.VISIBLE; } void openInNuvio(Ch c) {} int nexts; void nextStream() { nexts++; } static final class Links { String bad; void failed(String ch, String url, long at) { bad = url; } } final Links LINKS = new Links(); Object lp(int... a) { return null; }
    void soften(Ch c) { soft = c; } Ch soft;
    static class Icon { static final int PLAY = 1, CHECK = 2, STAR = 3, STAR_LINE = 4, LIST = 5, SWAP = 6, GLOBE = 7, OUT = 8; static class Mark extends android.graphics.drawable.Drawable { final int type; Mark(Object c, int type, int color, int size) { this.type = type; } } }
    /** The drawing before a text: * a star, v a tick. */
    void mark(TextView t, int icon) { t.mark = icon; }
    TextView option(String name, boolean on, boolean favourites) { TextView t = new TextView(); t.setText(name); mark(t, on ? Icon.CHECK : favourites ? Icon.STAR : -1); return t; }
    boolean dropOpen() { return dropScroll.vis == View.VISIBLE; }
    void showDrop(TextView chip, int n, View f) { check(n == drop.kids.size(), "the menu is as tall as its rows"); dropScroll.vis = View.VISIBLE; openChip = chip; (f != null ? f : drop.getChildAt(0)).requestFocus(); }
    void focusChips() { mode = GRID; chipCc.requestFocus(); } void focusGrid() { root.requestFocus(); }
    void setMode(int m) { mode = m; }
    protected void onStart() { stopped = false; }
    void play(Ch c, int i) { playing = c; tuned++; if (stopped) return; video.plays = true; showCover(COVER_NONE, null, null); } // the real one starts nothing while the guide is away
    void gone() { video.plays = false; showCover(COVER_ERROR, "Not working", null); }
    void onFocusChanged() {
//MOVED
        moved = true; if (grid.sel() != null) iTitle.setText(grid.sel().name); star(grid.sel()); }
    boolean isFinishing() { return finished; } void finish() { finished = true; }
    boolean sourceChanged() { return sourceChanged; } void reloadAfterPlaylistChange() {} void handle(Intent i) {}
    /** The guide's 1.5 seconds after the highlight moved. */
    void later() { if (moved) { moved = false; previewFocused(); } }
    final Grid grid = new Grid();
    class Grid {
        private List<Ch> list = new ArrayList<>(); private int sel = 0, top = 0; private long cursor; boolean off;
//GRID
        long now() { return 0; } void invalidate() {} int visibleRows() { return 7; } boolean step(int d) { return false; } boolean offNow() { return off; } void toNow() { off = false; }
    }

    // ------------------------------------------------------------------ the walks
    static int checks;
    static void check(boolean ok, String what) { checks++; if (!ok) throw new AssertionError(what); }
    static void same(Object want, Object got, String what) { check(Objects.equals(want, got), what + ": " + got + ", not " + want); }
    static Ch ch(String id, String name, String cat, String lang, boolean works) {
        Ch c = new Ch(); c.cc = "us"; c.id = id; c.name = name; c.cats = new String[] {cat}; c.langs = new String[] {lang}; c.srcs = new String[] {"iptv"}; c.works = works; return c;
    }
    static List<Ch> list() {
        return new ArrayList<>(Arrays.asList(ch("1", "World News", "news", "eng", true), ch("2", "Télé Sport", "sports", "eng", true), ch("3", "TELE 5", "news", "eng", true),
            ch("4", "News Tele-Five", "news", "eng", false), ch("5", "Tele Musica", "music", "spa", true), ch("6", "Первый канал", "news", "eng", true), ch("7", "TF1 HD", "news", "eng", true),
            ch("8", "Tele 5", "news", "eng", true), ch("9", "हिंदी समाचार", "news", "eng", true), ch("10", "Łódź TV", "news", "eng", true)));
    }
    static GuideActivity guide(String cat) {
        GuideActivity g = new GuideActivity();
        g.country = "us"; if (cat != null) g.prefs.m.put(P_CAT + "_us", cat);
        g.srcF = g.savedSrcF(); g.loadFilters();
        g.setChannels("us", list()); g.later(); g.focusGrid();
        return g;
    }
    /** Your filters, on TF1, which plays. */
    static GuideActivity tf1() { GuideActivity g = guide("news"); g.grid.focus(g.rows.get(3)); g.onFocusChanged(); g.later(); same("7 7", g.on() + " " + g.playing.id, "TF1"); return g; }
    void key(int k) { onKeyDown(k, new KeyEvent(k)); onKeyUp(k, new KeyEvent(k)); }
    void ok() { if (focused != root && focused != null && focused.click != null) focused.click.onClick(focused); else key(KeyEvent.KEYCODE_DPAD_CENTER); }
    void open(TextView chip) { chip.requestFocus(); openDrop(chip); }
    View row(String says) { for (View v : drop.kids) if (v.says().contains(says)) return v; throw new AssertionError("no row " + says + " in the menu"); }
    void search(String s) { open(chipCat); drop.getChildAt(0).requestFocus(); ok(); check(glassMenu.open, "the field opens"); glassMenu.type(s); }
    String shown() { StringBuilder b = new StringBuilder(); for (Ch c : rows) b.append(b.length() > 0 ? "," : "").append(c.id); return b.toString(); }
    String on() { return grid.sel() == null ? "-" : grid.sel().id; }

    public static void main(String[] args) {
        // names: capitals, accents, spaces and signs don't count; any alphabet does
        same("tele5", plain("TÉLÉ 5"), "accents"); same("canal", plain("Canal +"), "signs"); same("lodztv", plain("Łódź TV"), "letters that don't come apart"); same("vrt1hd", plain("VRT 1 ᴴᴰ"), "small raised letters");
        same("первыиканал", plain("Первый канал"), "Cyrillic"); same("ﷺ".isEmpty(), plain("東京ＭＸ").isEmpty(), "wide letters"); same("東京mx", plain("東京ＭＸ"), "Japanese"); same("", plain("+ - !"), "only signs"); same("", plain(null), "no name");
        check(!plain("हिंदी").isEmpty() && plain("हिंदी समाचार").contains(plain("हिंदी")), "Hindi"); check(plain("ช่อง 7").contains(plain("ช่อง")), "Thai"); check(plain("الجزيرة").contains(plain("جزيرة")), "Arabic");
        same(plain("KADIR"), plain("kadir"), "small and capital"); same("weiss", plain("Weiß"), "German");

        GuideActivity g = guide("news");
        same("1,3,6,7,8,9,10", g.shown(), "your filters: news, English, working");
        g.grid.focus(g.rows.get(3)); g.onFocusChanged(); g.later(); same("7", g.playing.id, "TF1 plays"); int tuned = g.tuned;
        g.open(g.chipCat); same("Find channel", g.drop.getChildAt(0).says(), "the category menu's first row"); same("✓  news | 7", focused.says(), "but the highlight is on your category, as it was");
        g.drop.getChildAt(0).requestFocus(); check(g.onKeyDown(KeyEvent.KEYCODE_DPAD_UP, new KeyEvent()) && g.dropOpen(), "Up on the first row stays there, not on a button behind the menu"); check(!g.onKeyDown(KeyEvent.KEYCODE_DPAD_DOWN, new KeyEvent()), "Down goes on"); g.drop.getChildAt(g.drop.getChildCount() - 1).requestFocus(); check(g.onKeyDown(KeyEvent.KEYCODE_DPAD_DOWN, new KeyEvent()) && g.dropOpen(), "nor past the last"); check(!g.onKeyDown(KeyEvent.KEYCODE_DPAD_UP, new KeyEvent()), "Up goes back");
        g.drop.getChildAt(0).requestFocus(); g.ok(); check(!g.dropOpen() && g.glassMenu.open && g.glassMenu.initial.isEmpty(), "OK: the field, the menu gone"); same("Find channel", g.glassMenu.title, "its title");
        for (int k : new int[] {KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER}) g.key(k);
        g.later(); same("7", g.on(), "no button moves the guide behind the field"); same(tuned, g.tuned, "what's playing plays on while you type");
        g.glassMenu.type("  "); check(g.glassMenu.open, "nothing typed: nothing happens");
        g.key(KeyEvent.KEYCODE_BACK); check(!g.glassMenu.open && !g.finished && focused == g.chipCat, "Back closes the field, on the category again"); same("1,3,6,7,8,9,10", g.shown(), "and nothing changed");
        Map<String, String> saved = new TreeMap<>(g.prefs.m);

        g.search("tele"); same("3,8", g.shown(), "every channel with that name, within your filters; two of the same name stay two"); same("3", g.on(), "on the first one"); check(focused == g.root, "in the guide");
        same("“tele”", g.chipCat.text, "the chip shows what you typed"); same(saved, g.prefs.m, "nothing is saved"); g.later(); same("7", g.playing.id, "what's playing plays on (the rule of 20 December)"); g.setChannels("us", list()); g.later(); same("3 7", g.on() + " " + g.playing.id, "also when the list comes in again");
        g.grid.focus(g.rows.get(1)); g.onFocusChanged(); g.later(); same("8", g.playing.id, "you move: it shows where you rest"); g.grid.focus(g.rows.get(0)); g.onFocusChanged(); g.later(); same("3", g.playing.id, "and so does the first one now");
        g.playing = g.all.get(6); g.gone(); g.search("tele"); g.later(); same("3", g.playing.id, "nothing plays: then the first one shows"); g.video.plays = true;
        g.open(g.chipCat); same("✓  Find channel | “tele”", focused.says(), "the menu: on what you typed"); check(!g.drop.says0().contains("✓  news"), "no category is on"); g.ok(); same("tele", g.glassMenu.initial, "to change it");
        g.glassMenu.type("TF 1"); same("7", g.shown(), "another name, straight away");
        g.setChannels("us", list()); same("7", g.shown(), "the list comes in again: the search stays"); same("7", g.on(), "and so do you");
        // the list comes in again under a channel that plays: the same link is on, the others after it (1.10.1)
        for (int how = 0; how < 5; how++) {
            GuideActivity h = tf1(); h.playing.streams = how == 4 ? null : new JSONArray("c", "a", "b"); h.streamIdx = how == 1 || how == 2 ? 2 : 0; good = how == 2 ? null : "c";
            List<Ch> again = list(); Ch now = null; for (Ch c : again) if (c.key().equals(h.playing.key())) now = c;
            now.streams = how == 1 ? new JSONArray("a", "x") : how == 3 ? null : new JSONArray("a", "b", "c"); h.setChannels("us", again);
            check(h.playing == now, "the new copy"); same(new String[] {"0 c c,a,b", "-1  a,x", "1 b a,b,c", "0  -", "0 c c,a,b"}[how], h.streamIdx + " " + urlAt(h.playing, h.streamIdx) + " " + (now.streams == null ? "-" : String.join(",", now.streams.l)), "the link that's on, " + how);
            if (how == 1) { // once more, and it still isn't there
                again = list(); for (Ch c : again) if (c.key().equals(h.playing.key())) { now = c; c.streams = new JSONArray("a", "x"); }
                h.setChannels("us", again); check(h.playing == now && h.streamIdx == -1, "the list comes in twice: still none of these");
            }
            h.LINKS.bad = null; int went = h.nexts; h.failStream(); same(new String[] {"c", "", "b", "", "c"}[how] + " 1", h.LINKS.bad + " " + (h.nexts - went), "it fails: only the link that was on gets the blame, " + how);
            good = null;
        }
        // the channel you're on isn't in your filters any more (Codex's first review of 1.9.3): the search stays within them
        g.glassMenu.open = false; g.search("tele"); same("3", g.on(), "on the first"); List<Ch> worse = list(); worse.get(2).works = false; g.setChannels("us", worse);
        same("8", g.shown(), "still news, English and working"); same("news eng working", g.cat + " " + g.lang + " " + g.srcF, "your filters as they were"); same("8", g.on(), "on the one that's left");
        g.setChannels("us", list()); g.search("TF 1"); same("7", g.on(), "as before");
        g.key(KeyEvent.KEYCODE_BACK); same("1,3,6,7,8,9,10", g.shown(), "Back: every channel of your category"); same("7", g.on(), "where you were"); check(!g.finished, "and still in the guide"); same("news", g.chipCat.text, "the chip too");
        g.key(KeyEvent.KEYCODE_BACK); check(g.finished, "Back again leaves it, as ever");

        g = guide("news"); g.grid.focus(g.rows.get(6)); g.search("tele"); g.key(KeyEvent.KEYCODE_BACK); same("10", g.on(), "nothing chosen: back where you were");
        g.search("tele"); g.key(KeyEvent.KEYCODE_DPAD_DOWN); same("8", g.on(), "Down"); g.ok(); same("8", g.playing.id, "OK plays it");
        g.mode = PLAYER; g.key(KeyEvent.KEYCODE_DPAD_DOWN); same("3", g.playing.id, "Up and Down go through what was found"); g.key(KeyEvent.KEYCODE_BACK); g.key(KeyEvent.KEYCODE_BACK); same("3", g.on(), "chosen: the search ends on that channel"); check(!g.finished, "not the guide");
        g.search("tf1"); g.grid.off = true; g.key(KeyEvent.KEYCODE_BACK); same("7", g.shown(), "Back first goes back to now, as ever"); g.key(KeyEvent.KEYCODE_BACK); same("1,3,6,7,8,9,10", g.shown(), "then the search ends");

        // no channel starts by itself while you search (Codex's second review of 1.9.3)
        g = tf1(); g.search("tele"); g.later(); worse = list(); worse.get(2).works = false; g.setChannels("us", worse); g.later(); same("8 7", g.on() + " " + g.playing.id, "the one the highlight was on is gone from a fresh list: 7 plays on");
        g.key(KeyEvent.KEYCODE_BACK); g.later(); same("7 7", g.on() + " " + g.playing.id, "Back: on 7");
        g = tf1(); g.search("tele"); g.key(KeyEvent.KEYCODE_DPAD_DOWN); g.later(); same("8 8", g.on() + " " + g.playing.id, "you moved, so 8 shows"); worse = list(); worse.get(7).works = false; g.setChannels("us", worse); g.later(); same("3 8", g.on() + " " + g.playing.id, "gone from a fresh list too: it plays on");
        g = tf1(); g.search("tele"); g.key(KeyEvent.KEYCODE_DPAD_DOWN); g.setChannels("us", list()); g.later(); same("8 8", g.on() + " " + g.playing.id, "you moved just before a fresh list with it: it shows");
        g = tf1(); g.search("tele"); g.video.plays = false; g.showCover(COVER_TUNING, "Tuning", null); g.later(); same("7", g.playing.id, "still tuning when you search: it goes on");
        g = tf1(); worse = list(); worse.get(2).works = worse.get(7).works = false; g.setChannels("us", worse); g.search("tele"); g.later(); same("- 7", g.on() + " " + g.playing.id, "nothing found"); g.setChannels("us", list()); g.later(); same("3 7", g.on() + " " + g.playing.id, "and then it comes in: 7 plays on"); g.key(KeyEvent.KEYCODE_DPAD_DOWN); g.later(); same("8", g.playing.id, "until you move");
        g = tf1(); g.prefs.m.put(P_SRC_F, "all"); g.srcF = g.savedSrcF(); g.applyGroup(); g.search("tele"); g.later(); same("3 7", g.on() + " " + g.playing.id, "every source"); worse = list(); worse.get(2).works = false; g.setChannels("us", worse); g.open(g.chipSrc); g.row("working").requestFocus(); g.ok(); g.later(); same("8 7", g.on() + " " + g.playing.id, "another source picked: 7 plays on");
        g.open(g.chipLang); g.row("all").requestFocus(); g.ok(); g.later(); same("8 7", g.on() + " " + g.playing.id, "another language: the same");
        g = tf1(); g.search("tele"); g.key(KeyEvent.KEYCODE_DPAD_DOWN); g.open(g.chipLang); g.row("all").requestFocus(); g.ok(); g.later(); same("8 8", g.on() + " " + g.playing.id, "you were on one you moved to, and it's still there: it shows");
        // away and back
        g = tf1(); tuned = g.tuned; g.search("tele"); g.later(); g.onStop(); check(!g.video.plays, "away: nothing plays"); g.onRestart(); g.later(); same("3 7 " + (tuned + 1), g.on() + " " + g.playing.id + " " + g.tuned, "back: 7 again, not the one found"); g.later(); g.setChannels("us", list()); g.later(); same(tuned + 1, g.tuned, "once"); g.key(KeyEvent.KEYCODE_DPAD_DOWN); g.later(); same("8", g.playing.id, "until you move");
        g = tf1(); g.search("tele"); g.later(); g.onStop(); g.onRestart(); g.key(KeyEvent.KEYCODE_DPAD_DOWN); g.later(); same("8 8", g.on() + " " + g.playing.id, "you move at once: that one"); tuned = g.tuned; g.search("tf1"); g.later(); same("7 8 " + tuned, g.on() + " " + g.playing.id + " " + g.tuned, "and the next search leaves it alone");
        for (boolean search : new boolean[] {true, false}) { g = tf1(); if (search) g.search("tele"); g.later(); g.onStop(); g.setChannels("us", list()); g.later(); check(!g.video.plays, "a list comes in while you're away: nothing plays"); tuned = g.tuned; g.onRestart(); g.later(); same("7 true " + (tuned + 1), g.playing.id + " " + g.video.plays + " " + g.tuned, "back: 7 plays, started once"); }
        g = tf1(); g.search("nowhere"); g.later(); g.onStop(); g.onRestart(); g.later(); same("- 7 true", g.on() + " " + g.playing.id + " " + g.video.plays, "nothing found, away and back: 7 again");
        g = tf1(); g.search("tele"); g.ok(); same("3 1", g.playing.id + " " + g.mode, "you watch it"); g.onStop(); g.onRestart(); g.later(); same("3 3 0 true", g.on() + " " + g.playing.id + " " + g.mode + " " + g.video.plays, "away and back: still that one, in the guide");
        g = tf1(); g.search("tele"); g.later(); g.onStop(); g.onRestart(); g.ok(); g.later(); tuned = g.tuned; g.key(KeyEvent.KEYCODE_BACK); g.search("tf1"); g.later(); same("7 3 " + tuned, g.on() + " " + g.playing.id + " " + g.tuned, "OK at once: then nothing tunes again by itself");
        g = tf1(); g.onStop(); g.onRestart(); g.later(); same("7 7 true", g.on() + " " + g.playing.id + " " + g.video.plays, "no search: as before");

        // nothing with your filters
        g = guide("news"); g.grid.focus(g.rows.get(2)); g.onFocusChanged(); g.later(); tuned = g.tuned;
        g.search("musica"); same("", g.shown(), "none in the news"); same("No channel with that name", g.iTitle.text, "it says so"); same("With all filters off 1", g.iMeta.text, "and how many there are without them");
        same("news", g.cat, "your category stays"); same("eng", g.lang, "your language"); same("working", g.srcF, "your source"); g.later(); same(tuned, g.tuned, "what's playing plays on"); same("6", g.playing.id, "that one");
        g.setChannels("us", list()); same("", g.shown(), "the list comes in again: the same"); same("No channel with that name", g.iTitle.text, "still says so");
        g.ok(); same("5", g.shown(), "OK: with all filters off"); same("Tele Musica", g.iTitle.text, "it's there"); same("all", g.chipLang.text, "the chips say so"); same("all", g.chipSrc.text, "both"); same(saved, g.prefs.m, "not saved");
        g.setChannels("us", list()); same("5", g.shown(), "and stays when the list comes in again");
        g.key(KeyEvent.KEYCODE_BACK); same("1,3,6,7,8,9,10", g.shown(), "Back: your own filters"); same("6", g.on(), "where you were"); same("eng", g.lang, "the language too");
        // you watch the one found outside your filters (the review of 26 December)
        g.search("musica"); g.ok(); g.ok(); same("5", g.playing.id, "OK watches it"); g.key(KeyEvent.KEYCODE_BACK); g.later(); same("5", g.shown(), "back in the guide: still what you found"); g.key(KeyEvent.KEYCODE_BACK); g.later();
        same("", g.find, "the search ends"); same("5 5", g.on() + " " + g.playing.id, "and you stay on the one you chose"); same(10, g.rows.size(), "with all filters off, as for a channel from Home"); same(saved, g.prefs.m, "not saved");
        // more than one search, and Back without choosing (the recheck of 26 December)
        g = guide("news"); g.grid.focus(g.rows.get(6)); g.onFocusChanged(); g.later(); g.search("tele"); g.key(KeyEvent.KEYCODE_DPAD_DOWN); g.ok(); g.key(KeyEvent.KEYCODE_BACK); g.onFocusChanged(); g.later(); same("8 8", g.on() + " " + g.playing.id, "you chose 8");
        g.search("tf1"); g.later(); same("8", g.playing.id, "the next search: 8 plays on"); g.key(KeyEvent.KEYCODE_BACK); g.later(); same("8 8", g.on() + " " + g.playing.id, "Back: on 8 again, not on the first one found"); same("1,3,6,7,8,9,10", g.shown(), "your own filters");
        g.search("nowhere"); g.later(); g.key(KeyEvent.KEYCODE_BACK); g.later(); same("8 8", g.on() + " " + g.playing.id, "nothing found: on 8 too");
        g = guide("news"); g.search("musica"); g.ok(); g.ok(); g.key(KeyEvent.KEYCODE_BACK); g.onFocusChanged(); g.later(); g.search("tf1"); g.later(); g.key(KeyEvent.KEYCODE_BACK); g.later(); same("5 5", g.on() + " " + g.playing.id, "chosen outside your filters, then another search: back on that one");
        g = guide("fav"); g.search("tf1"); g.ok(); g.later(); same("7", g.shown(), "from empty favourites, all filters off"); g.key(KeyEvent.KEYCODE_BACK); g.later(); same("fav", g.cat, "Back without choosing: your favourites again"); same("", g.shown(), "still empty");
        g = new GuideActivity(); g.country = "us"; g.prefs.m.put(P_CAT + "_us", "news"); g.srcF = g.savedSrcF(); g.loadFilters(); String own = g.cat + g.lang + g.srcF; g.search("musica"); g.setChannels("us", list()); g.ok(); g.key(KeyEvent.KEYCODE_BACK); g.later(); same(own, g.cat + g.lang + g.srcF, "searched before the list was in: your own filters again");
        g = guide("all"); g.grid.focus(g.rows.get(1)); g.onFocusChanged(); g.later(); same("2", g.playing.id, "every category, your own language"); g.search("tele"); g.open(g.chipLang); g.row("spa").requestFocus(); g.ok(); g.focusGrid(); g.key(KeyEvent.KEYCODE_BACK); g.later(); same("", g.find, "Back ends the search"); same("spa", g.lang, "another language picked while you search, then Back: it stays"); same("5", g.shown(), "its channels");
        g = guide("all"); g.prefs.m.put(P_LANG + "_us", "all"); g.prefs.m.put(P_SRC_F, "all"); g.srcF = g.savedSrcF(); g.loadFilters(); g.applyGroup(); g.focusPending(); g.later(); same(10, g.rows.size(), "all filters off for good"); g.search("tele"); g.open(g.chipLang); g.row("spa").requestFocus(); g.ok(); g.focusGrid(); g.key(KeyEvent.KEYCODE_BACK); g.later(); same("", g.find, "Back ends the search"); same("spa", g.lang, "then too"); same("5", g.shown(), "its channels");
        g = guide("all"); g.prefs.m.put(P_LANG + "_us", "all"); g.prefs.m.put(P_SRC_F, "all"); g.srcF = g.savedSrcF(); g.loadFilters(); g.applyGroup(); g.grid.focus(g.rows.get(3)); g.onFocusChanged(); g.later(); same("4", g.playing.id, "one that isn't known to work"); g.search("tele"); g.open(g.chipSrc); g.row("working").requestFocus(); g.ok(); g.focusGrid(); g.key(KeyEvent.KEYCODE_BACK); g.later(); same("", g.find, "Back ends the search"); same("working", g.srcF, "another source picked while you search: it stays");
        g = guide("news"); g.pendingCh = "us:5"; g.softPending = false; g.focusPending(); g.later(); same("5", g.playing.id, "from Home, on one your filters leave out"); g.search("tele"); g.later(); g.key(KeyEvent.KEYCODE_BACK); g.later(); same("5 5", g.on() + " " + g.playing.id, "Back: still there");
        g = guide("news"); g.grid.focus(g.rows.get(2)); g.onFocusChanged(); g.later(); g.search("musica"); g.ok(); g.later(); same("6", g.playing.id, "all filters off: what's playing plays on, until you choose"); g.key(KeyEvent.KEYCODE_BACK); g.later();
        g = guide("news"); g.grid.focus(g.rows.get(2)); g.onFocusChanged(); g.later();
        g.search("nowhere"); same("Press Back", g.iMeta.text, "nowhere at all: how to get out"); g.ok(); check(focused == g.chipCc, "OK goes to the top bar, as with any empty list"); same("", g.shown(), "nothing opens up");
        g.focusGrid(); g.key(KeyEvent.KEYCODE_BACK); same("1,3,6,7,8,9,10", g.shown(), "Back: every channel");
        g.search("+++"); same("", g.shown(), "only signs find nothing, not everything"); g.key(KeyEvent.KEYCODE_BACK);

        // the channel you're on doesn't work, and the search finds nothing: its message, with an OK of its own, goes away (seen on the Shield, 26 December)
        g = guide("news"); g.grid.focus(g.rows.get(2)); g.onFocusChanged(); g.later(); g.gone(); g.showCover(COVER_ERROR, "Not working", "Press OK to try again"); same("Not working", g.status.text, "it says so"); same(View.VISIBLE, g.coverIcon.vis, "with its sign");
        g.search("tele"); same("Not working", g.status.text, "something found: it stays until that one shows"); g.key(KeyEvent.KEYCODE_BACK); g.search("musica");
        same("  8 8", g.status.text + " " + g.statusSub.text + " " + g.coverIcon.vis + " " + g.statusSub.vis, "nothing found: only what the search says"); same(View.VISIBLE, g.cover.vis, "the picture stays dark");
        g.showCover(COVER_ERROR, "Not working", "Press OK to try again"); same("", g.status.text, "it gives up only now: the same"); tuned = g.tuned;
        g.key(KeyEvent.KEYCODE_BACK); g.later(); same("6 " + (tuned + 1), g.on() + " " + g.tuned, "Back: on it again, and it's tried again"); g.showCover(COVER_ERROR, "Not working", "Press OK to try again"); same("Not working 0", g.status.text + " " + g.coverIcon.vis, "still not: it says so again");
        g.search("musica"); g.mode = PLAYER; g.showCover(COVER_ERROR, "Not working", "Another"); same("Not working", g.status.text, "full screen it always says so"); g.mode = GRID;

        // the other menus while you search
        g = guide("all"); g.search("tele"); same("2,3,8", g.shown(), "in every category"); g.open(g.chipSrc); same("all | 4", g.row("all").says(), "the source menu counts what you'll see"); g.closeDrop(); g.open(g.chipLang); same("all | 4", g.row("all").says(), "the language menu counts what you'll see"); g.row("spa").requestFocus(); g.ok(); same("5", g.shown(), "another language: the search stays");
        g.open(g.chipSrc); same("all | 1", g.row("all").says(), "the source menu too"); g.closeDrop();
        g.open(g.chipCat); same("all | 1", g.row("all").says(), "a category ends the search, so its number is the whole of it"); g.row("all").requestFocus(); g.ok(); same("", g.find, "All categories ends it"); same("5", g.shown(), "in the language you picked since"); same("all", g.chipCat.text, "the chip"); same("5", g.on(), "still on the channel you found");
        g = guide("news"); g.search("tele"); g.key(KeyEvent.KEYCODE_DPAD_DOWN); g.open(g.chipCat); g.row("news").requestFocus(); g.ok(); same("1,3,6,7,8,9,10", g.shown(), "your own category ends it too"); same("8", g.on(), "on the channel you found");
        g = guide("news"); g.search("musica"); g.ok(); g.open(g.chipCat); g.row("music").requestFocus(); g.ok(); same("eng", g.lang.equals("all") ? "eng" : g.lang, "your language again (or wide, as it goes when it leaves nothing)"); same("5", g.shown(), "another category");
        g.prefs.m.clear(); g = guide("fav"); g.favs.add("us:3"); g.applyGroup(); g.search("tf1"); same("With all filters off 1", g.iMeta.text, "within your favourites"); g.ok(); same("7", g.shown(), "or without");
        // opened again from Home, or for a channel: everything
        g = guide("news"); g.search("tele"); g.onNewIntent(new Intent()); same("", g.find, "opened again: no search"); same("1,3,6,7,8,9,10", g.shown(), "all of it");
        g.open(g.chipCat); g.drop.getChildAt(0).requestFocus(); g.ok(); g.onNewIntent(new Intent()); check(!g.glassMenu.open && focused == g.root, "the field was still open: gone, and the buttons are the guide's again"); g.open(g.chipSrc); g.onNewIntent(new Intent()); check(!g.dropOpen() && focused == g.root, "an open menu too"); g.openMenu(g.grid.sel()); check(g.menuOpen(), "it opens"); g.onNewIntent(new Intent()); check(!g.menuOpen() && focused == g.root, "and a held OK's menu");
        g.chipCat.requestFocus(); g.onNewIntent(new Intent()); check(focused == g.chipCat, "nothing open: you stay where you are");
        // before the list is in
        g = new GuideActivity(); g.country = "us"; g.loadFilters(); g.iTitle.setText("Loading"); g.search("tele"); same("Loading", g.iTitle.text, "no list yet: it's still loading"); g.setChannels("us", list()); same("2,3,8", g.shown(), "then what you typed");
        // a filter that leaves nothing without a search widens, as before
        g = guide("cooking"); same(10, g.rows.size(), "an empty category: all of them, as before"); same("cooking", g.prefs.m.get(P_CAT + "_us"), "what's saved stays");
        // a long text on the chip
        g.search("a very long name of a channel"); same("“a very long name…”", g.chipCat.text, "short on the chip"); g.search("📺📺📺📺📺📺📺📺📺📺📺"); check(!Character.isHighSurrogate(g.chipCat.text.charAt(g.chipCat.text.indexOf('…') - 1)), "never half a sign");

        // Home asked for a channel of the second playlist, and only the first one is in yet: it waits for it
        g = new GuideActivity(); g.country = "my"; g.loadFilters(); g.plBusy.add("my"); g.plBusy.add("my2"); List<Ch> first1 = new ArrayList<>(), both = new ArrayList<>(); for (Ch c : list()) { c.cc = "my"; first1.add(c); both.add(c); } for (Ch c : list()) { c.cc = "my2"; both.add(c); }
        g.pendingCh = "my2:7"; g.pendingWatch = true; g.plParts.put("my", first1); g.setChannels("my", first1); same("my2:7 0", g.pendingCh + " " + g.mode, "the first one's channels show, it isn't dropped");
        g.plParts.put("my2", both); g.setChannels("my", both); same("my2:7 my2:7 1 null", g.grid.sel().key() + " " + g.playing.key() + " " + g.mode + " " + g.pendingCh, "there it is: it plays");
        g = new GuideActivity(); g.country = "my"; g.loadFilters(); g.plBusy.add("my2"); g.pendingCh = "my:7"; g.plParts.put("my", first1); g.setChannels("my", first1); same("my:7", g.grid.sel().key(), "one that's in: at once"); g.plParts.put("my2", both); g.setChannels("my", both); same("my:7", g.grid.sel().key(), "and you stay on it when the next playlist comes in");
        g = new GuideActivity(); g.country = "my"; g.loadFilters(); g.prefs.m.put(P_LAST, "my2:7"); g.prefs.m.put(P_CAT + "_my", "docs2"); List<Ch> late = new ArrayList<>(first1); for (Ch c : list()) { c.cc = "my2"; if (c.id.equals("7")) c.cats = new String[] {"docs2"}; late.add(c); } g.loadFilters(); g.plBusy.add("my2"); g.plParts.put("my", first1); g.setChannels("my", first1); same("my2:7 all", g.pendingCh + " " + g.cat, "the channel you left is of the second: it's waited for, and the first one's show meanwhile"); g.later(); g.onStop(); same("my2:7", g.prefs.m.get(P_LAST), "you leave before it's in: it stays the one you left");
        g.plParts.put("my2", late); g.setChannels("my", late); same("my2:7 docs2 null", g.grid.sel().key() + " " + g.cat + " " + g.pendingCh, "there it is, in the category you left it in");
        // you don't wait for it: moving or choosing yourself counts, and nothing takes you away from there
        // nothing is on screen yet, and you open a menu: the channel Home asked for is there when it's in, but doesn't start behind it
        for (int how = 0; how < 3; how++) { g = new GuideActivity(); g.country = "my"; g.loadFilters(); g.plBusy.add("my2"); g.pendingCh = "my2:7"; g.pendingWatch = true; if (how == 0) g.open(g.chipCat); else if (how == 1) g.glassMenu.open = true; g.plParts.put("my2", both); g.setChannels("my", both); same("my2:7 " + (how == 2 ? PLAYER : GRID) + " null", g.grid.sel().key() + " " + g.mode + " " + g.pendingCh, how == 2 ? "no menu: it plays" : "highlighted, and the menu stays in front"); check(!g.pendingWatch, "nor later"); }
        // another profile's favourites, back in a country's channels
        g = new GuideActivity(); g.country = "us"; g.prefs.m.put(P_CAT + "_us", "fav"); g.favs.add("us:1"); g.favs.add("us:3"); g.srcF = g.savedSrcF(); g.loadFilters(); g.setChannels("us", list()); same("1,3", g.shown(), "yours"); g.onStop(); g.prefs.saved = new HashSet<>(Arrays.asList("us:7", "us:8")); g.onRestart(); same("7,8 7", g.shown() + " " + g.on(), "theirs");
        g.grid.focus(g.rows.get(1)); g.onStop(); g.onRestart(); same("7,8 8", g.shown() + " " + g.on(), "the same ones: you stay where you are");
        for (int how = 0; how < 9; how++) { g = new GuideActivity(); g.country = "my"; g.loadFilters(); g.plBusy.add("my2"); g.pendingCh = "my2:7"; g.pendingWatch = true; g.key(KeyEvent.KEYCODE_DPAD_DOWN); same("my2:7", g.pendingCh, "nothing on screen yet: a key says nothing"); g.plParts.put("my", first1); g.setChannels("my", first1);
            if (how == 0) g.key(KeyEvent.KEYCODE_DPAD_DOWN); else if (how == 1) g.key(KeyEvent.KEYCODE_CHANNEL_DOWN); else if (how == 2) g.watch(first1.get(3)); else if (how == 4) g.search("tele"); else if (how == 5) { g.open(g.chipCat); g.row("news").requestFocus(); g.ok(); same("news", g.cat, "the category you pick"); } else if (how == 6) g.openMenu(g.grid.sel()); else if (how == 7) g.open(g.chipCc); else if (how == 8) g.open(g.chipSrc); else { g.search("tele"); g.key(KeyEvent.KEYCODE_DPAD_CENTER); check(g.playing != null && g.mode == PLAYER, "found, and it plays"); } String here = how == 2 ? first1.get(3).key() : how == 3 ? g.playing.key() : g.grid.sel().key(); int m0 = g.mode; same(null, g.pendingCh, "not waited for any more"); g.plParts.put("my2", both); g.setChannels("my", both); same((how == 2 ? "" : here + " ") + m0, (how == 2 ? "" : g.grid.sel().key() + " ") + g.mode, "you stay where you are"); if (how == 5) same("news", g.cat, "in your category"); if (how == 2 || how == 3) same(here, g.playing.key(), "on what you're watching"); }

        favourites();

        // 10,000 channels
        List<Ch> many = new ArrayList<>(); Random r = new Random(7); String[] w = {"Télé", "News", "Спорт", "Kanal", "映画", "Música", "Şov", "World", "समाचार", "One"};
        for (int i = 0; i < 10000; i++) many.add(ch("n" + i, w[r.nextInt(w.length)] + " " + w[r.nextInt(w.length)] + " " + i, "g" + r.nextInt(300), "eng", true));
        g = guide("all"); g.setChannels("us", many); long t = System.nanoTime(); g.search("tele news 77"); long first = System.nanoTime() - t; t = System.nanoTime(); g.search("9999"); long next = System.nanoTime() - t;
        same("n9999", g.rows.get(0).id, "found among 10,000"); same(1, g.rows.size(), "only that one"); check(first < 1_500_000_000L && next < 500_000_000L, "quick: " + first / 1_000_000 + " and " + next / 1_000_000 + " ms");
        System.out.println("PASS Find channel and Favourites: " + checks + " checks; 10,000 channels: " + first / 1_000_000 + " ms the first time, then " + next / 1_000_000 + " ms (on this computer)");
    }

    // ------------------------------------------------------------------ favourites from every country
    String keys() { StringBuilder b = new StringBuilder(); for (Ch c : rows) b.append(b.length() > 0 ? " " : "").append(c.key()); return b.toString(); }
    /** Favourites open in "us", its own list in; nothing from elsewhere yet. */
    static GuideActivity favs(String last, String... mine) {
        main.clear(); io.clear(); asked2.clear(); GuideActivity g = new GuideActivity(); g.country = "us"; g.prefs.m.put(P_CAT + "_us", "fav"); if (last != null) g.prefs.m.put(P_LAST, last);
        g.favs.addAll(Arrays.asList(mine)); g.srcF = g.savedSrcF(); g.loadFilters(); g.setChannels("us", list()); g.focusGrid(); return g;
    }
    static void world(boolean saved) {
        disk.clear(); online.clear(); young.clear();
        for (String cc : new String[] {"de", "in", "fr"}) for (String k : new String[] {"c:", "now:"}) { online.put(k + cc, "1,2,3-,4"); if (saved) { disk.put(k + cc, "1,2,3-"); } }
    }
    static void favourites() {
        same("[de, uk]", favCountries(new HashSet<>(Arrays.asList("us:1", "uk:3", "de:1", "de:2", "my:3", "ao.x:5", "no colon", ":4", "DE:3", "playlist:3", "")), "us").toString(), "the other countries, each once; never a playlist or an add-on's list");
        for (String own : new String[] {"my", "ao.x", "playlist2", null}) same("[]", favCountries(new HashSet<>(Arrays.asList("us:1", "de:1")), own).toString(), "on " + own + ": it keeps its own");

        // nothing saved yet: this country's at once, the others as they come in; the highlight and what plays stay
        world(false); GuideActivity g = favs(null, "us:3", "us:5", "de:2", "in:4", "de:1", "de:3", "my:1");
        same("us:3 us:5", g.keys(), "this country's at once, in any language"); g.later(); same("us:3", g.playing.key(), "it plays"); int tuned = g.tuned;
        g.grid.focus(g.rows.get(1)); g.onFocusChanged(); g.later(); same(tuned + 1, g.tuned, "Down"); tuned = g.tuned;
        g.open(g.chipCat); same("✓  fav | 6", g.row("fav").says(), "the menu's number: all you starred there, while it isn't known yet"); g.closeDrop(); g.focusGrid();
        work(); same("[c:de, now:de, c:in, now:in]", asked2.toString(), "only the countries you starred something in, each once"); in(3); same("us:3 us:5 de:1 de:2", g.keys(), "Germany is in; its third one doesn't work now, as this country's wouldn't show"); same("us:5", g.grid.sel().key(), "you stay where you are");
        in(1); same("us:3 us:5 de:1 de:2 in:4", g.keys(), "then India"); g.later(); same("us:5 " + tuned, g.playing.key() + " " + g.tuned, "what plays plays on"); check(g.favBusy.isEmpty() && g.pendingCh == null, "all in");
        g.open(g.chipCat); same("✓  fav | 5", g.row("fav").says(), "the number is what you see"); g.closeDrop(); g.open(g.chipSrc); same("all | 6", g.row("all").says(), "the source menu counts them too"); g.row("all").requestFocus(); g.ok(); same("us:3 us:5 de:1 de:2 de:3 in:4", g.keys(), "all sources: also the one that doesn't work"); same("us:5", g.grid.sel().key(), "on the same channel");
        same("3 DE Germany", g.tagged(0) + " " + g.tagged(2) + " " + g.placed(2, "Germany"), "its number, or its country"); g.countries.clear(); same("DE", g.place(g.rows.get(2)), "letters while the names aren't in"); check(g.chipLang.vis == View.GONE && g.chipSrc.vis == View.VISIBLE, "no language to pick here");
        // up and down through all of them, round
        g.focusGrid(); g.playing = g.rows.get(1); g.mode = PLAYER; StringBuilder way = new StringBuilder(); for (int i = 0; i < 6; i++) { g.key(KeyEvent.KEYCODE_DPAD_DOWN); way.append(g.playing.key()).append(' '); } same("de:1 de:2 de:3 in:4 us:3 us:5 ", way.toString(), "Down over the picture"); g.key(KeyEvent.KEYCODE_CHANNEL_DOWN); same("us:3", g.playing.key(), "CH- is the one before (after 1.10.1: it was the other way round)"); g.key(KeyEvent.KEYCODE_CHANNEL_UP); same("us:5", g.playing.key(), "and CH+ the next, as Down"); g.key(KeyEvent.KEYCODE_DPAD_UP); same("us:3", g.playing.key(), "Up is back"); g.mode = GRID;
        // taken off again, also one from elsewhere
        Edit.kept = null; g.grid.focus(g.rows.get(2)); g.openMenu(g.grid.sel()); same("DE 1", ((TextView) g.menu.kids.get(0)).text, "hold OK on Germany's"); same("Remove", focused.kids.isEmpty() ? ((TextView) focused).text : "", "Remove"); same("[3, 1, 8, 5]", g.icons.toString(), "a star, a play button, the way out and a list before them"); check(!g.menuSays().contains("Language"), "no language to pick"); g.ok(); same("us:3 us:5 de:2 de:3 in:4", g.keys(), "gone from the list"); same("de:2 de:2", g.on2() + " " + g.told, "you're on the one that took its place, and the text above is about that one"); check(!Edit.kept.contains("de:1") && Edit.kept.contains("de:2") && Edit.kept.contains("my:1"), "and from what's saved, only that one");
        g.grid.focus(g.rows.get(4)); g.openMenu(g.grid.sel()); g.ok(); same("us:3 us:5 de:2 de:3 on de:3", g.keys() + " on " + g.on2(), "the last one: on the one before"); g.favs.add("in:4"); g.applyGroup();
        // another category: this country again, in your language
        g.open(g.chipCat); g.row("news").requestFocus(); g.ok(); check(g.chipLang.vis == View.VISIBLE, "the language is back"); for (Ch c : g.rows) same("us", c.cc, "only this country"); same("eng", g.lang, "in your language"); int before = asked2.size(); g.open(g.chipCat); g.row("fav").requestFocus(); g.ok(); same("us:3 us:5 de:2 de:3 in:4", g.keys(), "Favourites again: all there"); check(io.isEmpty() && asked2.size() == before, "and not fetched again");
        g.search("de 2"); same("de:2", g.keys(), "Find channel looks there too"); g.key(KeyEvent.KEYCODE_BACK); g.find = "";

        // not fetched before you open it
        world(false); main.clear(); io.clear(); asked2.clear(); g = new GuideActivity(); g.country = "us"; g.favs.addAll(Arrays.asList("us:3", "de:1")); g.loadFilters(); g.setChannels("us", list()); check(io.isEmpty(), "All categories: nothing from elsewhere is fetched");
        g.open(g.chipCat); same("★  fav | 2", g.row("fav").says(), "but the menu counts them"); g.row("fav").requestFocus(); g.ok(); all(); same("us:3 de:1", g.keys(), "until you open Favourites");

        // saved lists: there at once, then a new one where it's old
        world(true); g = favs(null, "us:3", "de:1", "de:4", "in:2"); io.remove(0).run(); in(2); same("us:3 de:1 in:2", g.keys(), "the saved ones first"); in(9); same("us:3 de:1 de:4 in:2", g.keys(), "then what's new"); same("[c:de, now:de, c:in, now:in]", asked2.toString(), "asked once each");
        reads = 0; g = favs(null, "us:3", "de:1", "de:4", "in:2"); all(); same("us:3 de:1 de:4 in:2", g.keys(), "opened again a moment later"); same("[] 2", asked2 + " " + reads, "nothing is fetched, and each list is read once");
        young.remove("now:in"); g = favs(null, "us:3", "de:1", "in:2"); all(); same("[now:in]", asked2.toString(), "only what's old: what's on in India");
        // a full schedule that was fetched for one of them stays
        world(true); g = favs(null, "us:3", "de:1"); work(); in(1); Ch de = g.rows.get(1); de.full = true; de.fullAt = System.currentTimeMillis() + 60_000; /* STALE_GUIDE_MS is 1 here */ de.progs = new ArrayList<>(Arrays.asList(new Prog())); g.playing = de; g.grid.focus(de); in(9); check(g.rows.get(1) != de && g.rows.get(1).full && g.rows.get(1).progs == de.progs, "a new list keeps the schedule"); check(g.playing == g.rows.get(1) && g.grid.sel() == g.playing, "and what plays is the new list's own");

        // another load saves this country's lists between the two rounds (Codex's sixth review of 1.9.3): they're read all the same, and not fetched again
        for (boolean saved : new boolean[] {false, true}) { world(saved); g = favs(null, "us:3", "de:1", "de:4"); U.between = () -> { for (String k : new String[] {"c:de", "now:de"}) { disk.put(k, "1,2,3-,4"); young.add(k); } }; all(); same("us:3 de:1 de:4 []", g.keys() + " " + asked2, "just saved by another"); check(g.favBusy.isEmpty(), "and all in"); }
        world(false); young.addAll(Arrays.asList("c:de", "now:de")); g = favs(null, "us:3", "de:1"); all(); same("us:3 de:1", g.keys(), "a saved list that turns out to be empty is fetched");

        // holding OK: the menu the other pages use, and the guide has its buttons back after it
        world(false); g = guide("news"); g.grid.focus(g.rows.get(1)); g.onFocusChanged(); g.later(); same(g.rows.get(1), g.soft, "you rest on a channel: its colours behind the guide"); g.focusGrid(); Ch mine = g.grid.sel(); mine.streams = new JSONArray() { int length() { return 3; } };
        g.okDown = true; check(g.onKeyLongPress(KeyEvent.KEYCODE_DPAD_CENTER, new KeyEvent()) && g.menuOpen(), "it opens"); same("[4, 1, 8, 5, 7, 6]", g.icons.toString(), "an open star, a play button, the way out, a list, a globe and two arrows"); same("Add", ((TextView) focused).text, "on the first choice");
        int plays = g.tuned; g.onKeyUp(KeyEvent.KEYCODE_DPAD_CENTER, new KeyEvent()); check(g.menuOpen() && g.tuned == plays && g.mode == GRID, "letting go of OK does nothing"); String at0 = g.on(); g.onKeyDown(KeyEvent.KEYCODE_CHANNEL_DOWN, new KeyEvent()); same(at0, g.on(), "no button moves the guide behind it"); g.onKeyDown(KeyEvent.KEYCODE_MENU, new KeyEvent()); check(g.menuOpen(), "the menu button neither");
        check(g.onKeyDown(KeyEvent.KEYCODE_BACK, new KeyEvent()) && !g.menuOpen() && !g.finished && focused == g.root, "Back: the menu gone, the guide has the buttons"); g.openMenu(mine); g.ok(); check(g.favs.contains(mine.key()) && focused == g.root && !g.menuOpen(), "a favourite, and back in the guide");
        g.openMenu(mine); same("[3, 1, 8, 5, 7, 6]", g.icons.toString(), "a full star now"); g.menu.getChildAt(4).requestFocus(); g.ok(); check(g.dropOpen() && g.openChip == g.chipCat && !g.menuOpen(), "Category: the categories open"); g.key(KeyEvent.KEYCODE_BACK); g.focusGrid(); g.openMenu(mine); g.menu.getChildAt(5).requestFocus(); g.ok(); check(g.dropOpen() && g.openChip == g.chipLang, "Language: the languages"); g.closeDrop();
        same("", mine.streams.length() == 3 ? "" : "?", "its links"); g.focusGrid(); g.playing = mine; int next0 = g.nexts; g.openMenu(mine); g.menu.getChildAt(6).requestFocus(); g.ok(); same(next0 + 1, g.nexts, "another link");
        // the new list comes in while a channel's menu is open (the same review)
        world(true); g = favs(null, "us:3", "de:1", "de:2", "in:2"); work(); in(2); g.grid.focus(g.rows.get(1)); g.onFocusChanged(); g.openMenu(g.grid.sel()); Ch held = g.grid.sel(); in(9); check(g.menuOpen() && g.grid.sel() != held, "a new one, the menu still open"); g.ok(); same("us:3 de:2 in:2 on de:2", g.keys() + " on " + g.on2(), "Remove: on the one that took its place, not at the top");
        world(true); g = favs(null, "us:3", "de:1", "in:2"); work(); in(2); g.grid.focus(g.rows.get(1)); held = g.grid.sel(); held.streams = new JSONArray() { int length() { return 2; } }; g.playing = held; g.openMenu(held); in(9); tuned = g.tuned; g.menu.kids.get(g.menu.kids.size() - 1).requestFocus(); g.ok(); same("1 " + tuned, g.nexts + " " + g.tuned, "Try another link: the next one of what plays, not its second again");
        world(true); g = favs(null, "us:3", "de:1", "in:2"); work(); in(2); held = g.rows.get(1); held.streams = new JSONArray() { int length() { return 2; } }; g.playing = g.rows.get(0); g.openMenu(held); in(9); g.menu.kids.get(g.menu.kids.size() - 1).requestFocus(); g.ok(); check(g.nexts == 0 && g.playing == g.rows.get(1), "another link of one that isn't playing: the list's own channel too");
        world(true); g = favs(null, "us:3", "de:1", "in:2"); work(); in(2); g.grid.focus(g.rows.get(1)); g.openMenu(g.grid.sel()); in(9); g.menu.kids.get(2).requestFocus(); g.ok(); check(g.playing != null && g.playing == g.rows.get(1), "Watch full screen: the list's own channel, so Up and Down go on from there");

        // the one you're on is gone from the new list
        world(true); online.put("c:de", "2,4"); g = favs(null, "us:3", "de:1", "de:2"); work(); in(1); g.grid.focus(g.rows.get(1)); g.onFocusChanged(); same("de:1", g.on2(), "on Germany's first"); in(9); same("us:3 de:2 fav", g.keys() + " " + g.cat, "it's gone, and you're still in Favourites"); check(g.rows.contains(g.grid.sel()) && g.pendingCh == null, "on one that's there");
        // one country doesn't answer, or can't be read
        for (String bad : new String[] {null, "!"}) for (int saved = 0; saved < 2; saved++) { world(saved == 1); if (bad == null) { online.remove("c:de"); } else online.put("c:de", bad); g = favs(null, "us:3", "de:1", "in:2"); all(); same(saved == 1 ? "us:3 de:1 in:2" : "us:3 in:2", g.keys(), "the others don't notice; what was saved stays"); check(g.favBusy.isEmpty(), "nothing is waited for"); }
        // nothing starred here
        world(false); g = favs(null, "de:1"); same("Loading channels ", g.iTitle.text + " " + g.iMeta.text, "nothing here: it says it's loading"); all(); same("de:1", g.keys(), "then there it is"); same("de:1", g.grid.sel().key(), "highlighted"); g.later(); same("de:1", g.playing.key(), "and it plays");
        online.clear(); disk.clear(); young.clear(); g = favs(null, "de:1"); all(); same("No channels for this choice", g.iTitle.text, "nothing at all: it says so");
        g = favs(null); check(io.isEmpty(), "no favourites: nothing to fetch"); same("No channels for this choice", g.iTitle.text, "as before");
        world(false); g = favs(null, "us:3"); g.openMenu(g.grid.sel()); g.ok(); same("No channels for this choice", g.iTitle.text, "your only one taken off: it says there are none"); same("", g.starred, "and its star goes with it"); g = guide("all"); g.grid.focus(g.rows.get(2)); g.openMenu(g.grid.sel()); g.ok(); check(g.favs.contains(g.on2()) && g.rows.indexOf(g.grid.sel()) == 2, "starred in another category: you stay there");
        // this country can't be reached: the others still come
        world(false); g = favs(null, "us:3", "de:1"); g.all.clear(); g.rows.clear(); g.grid.setRows(g.rows); main.clear(); io.clear(); g.load(); g.applyGroup(); check(io.isEmpty(), "its own list first"); g.ownIn = true; g.applyGroup(); all(); same("de:1", g.keys(), "it failed: then the others");

        world(false); g = favs(null, "us:3", "de:1"); g.all.clear(); g.rows.clear(); g.grid.setRows(g.rows); main.clear(); io.clear(); g.load(); online.clear(); g.applyGroup(); check(!g.iTitle.text.equals("Can't reach"), "still asking"); g.ownIn = true; g.applyGroup(); same("Loading channels", g.iTitle.text, "the others may still come"); all(); same("Can't reach " + g.rows, g.iTitle.text + " []", "nothing can be reached: it says so, and doesn't go on loading for ever");
        g = favs(null, "us:3"); g.all.clear(); g.rows.clear(); g.grid.setRows(g.rows); g.iTitle.setText("Loading channels"); g.load(); g.applyGroup(); same("Loading channels", g.iTitle.text, "not before this country has answered"); g.ownIn = true; g.applyGroup(); same("Can't reach", g.iTitle.text, "also when you only starred here");
        // the channel you watched last is in another country: it's waited for, unless you move
        world(false); g = favs("in:2", "us:3", "de:1", "in:2"); same("us:3 in:2", g.on2() + " " + g.pendingCh, "not in yet"); work(); in(3); same("us:3 in:2", g.on2() + " " + g.pendingCh, "Germany came: still waiting"); in(1); same("in:2 null", g.on2() + " " + g.pendingCh, "there it is");
        world(true); g = favs("in:2", "us:3", "de:1", "in:2"); work(); in(2); same("in:2", g.on2(), "with a saved list: straight away"); in(9); same("in:2", g.on2(), "and it stays");
        world(false); g = favs("in:2", "us:3", "us:1", "in:2"); g.key(KeyEvent.KEYCODE_DPAD_DOWN); same("us:3 null", g.on2() + " " + g.pendingCh, "you move"); all(); same("us:3", g.on2(), "nothing takes you away");
        world(false); online.remove("c:in"); g = favs("in:2", "us:3", "in:2"); all(); same("us:3 null", g.on2() + " " + g.pendingCh, "it doesn't come: no more waiting");
        world(false); g = favs("in:3", "us:3", "in:2"); all(); same("us:3 null", g.on2() + " " + g.pendingCh, "nor for one that isn't a favourite");
        // left while it's still waited for: what you watched last isn't replaced by what happened to play
        world(false); g = favs("in:2", "us:3", "in:2"); g.playing = g.rows.get(0); g.onStop(); same("in:2", g.prefs.m.get(P_LAST), "still the one you watched"); g = favs("in:2", "us:3", "in:2"); all(); g.later(); g.onStop(); same("in:2", g.prefs.m.get(P_LAST), "and the one from elsewhere is remembered");

        // this country's list comes in again (every quarter of an hour): you stay on Germany's
        world(false); g = favs(null, "us:3", "de:1", "de:2"); all(); g.grid.focus(g.rows.get(2)); g.onFocusChanged(); g.later(); tuned = g.tuned; g.load(); g.setChannels("us", list()); same("us:3 de:1 de:2 on de:2", g.keys() + " on " + g.on2(), "never gone meanwhile"); same(1, io.size(), "and looked at again"); all(); g.later(); same("de:2 de:2 " + tuned, g.on2() + " " + g.playing.key() + " " + g.tuned, "still there, still playing"); same("fav", g.cat, "in Favourites");
        // another country at the top
        world(false); g = favs(null, "us:3", "de:1", "fr:2"); work(); g.country = "de"; g.load(); g.prefs.m.put(P_CAT + "_de", "fav"); g.loadFilters(); g.all.clear(); g.rows.clear(); g.grid.setRows(g.rows); in(99); same("", g.keys(), "what was on its way for the one before is dropped");
        online.put("c:us", "3,5"); online.put("now:us", "3"); List<Ch> own = countryChannels("de", "1,2,4", null, null, new HashSet<>(Arrays.asList("de:1", "de:2", "de:4"))); g.setChannels("de", own); same("de:1", g.keys(), "Germany's own"); all(); same("de:1 fr:2 us:3", g.keys(), "then the others: none twice"); same("1 US", g.tag(g.rows.get(0)).length() + " " + g.tag(g.rows.get(2)), "a number here, letters there");
        world(false); g = favs(null, "us:3", "de:1", "de:2"); all(); g.country = "de"; g.load(); g.prefs.m.put(P_CAT + "_de", "fav"); g.loadFilters(); g.all.clear(); g.rows.clear(); g.grid.setRows(g.rows); g.setChannels("de", own); same("de:1 de:2", g.keys(), "Germany's were in already: still not twice");
        world(false); g = favs(null, "us:3", "de:1", "fr:2"); g.country = "in"; g.load(); all(); same("[]", asked2.toString(), "you pick another country at once: nothing is fetched for the one before");
        world(false); g = favs("de:2", "us:3", "de:2"); g.country = "fr"; g.load(); g.prefs.m.put(P_CAT + "_fr", "all"); g.loadFilters(); g.all.clear(); g.rows.clear(); g.grid.setRows(g.rows); List<Ch> fr = list(); for (Ch c : fr) c.cc = "fr"; g.pendingCh = null; g.setChannels("fr", fr); check(g.pendingCh == null && g.on2().startsWith("fr:"), "all of France: the last one you watched isn't waited for there");
        // someone else's favourites
        world(false); g = favs(null, "us:3", "de:1"); all(); g.onStop(); g.prefs.saved = new HashSet<>(Arrays.asList("us:1", "fr:2")); g.onRestart(); for (Ch c : g.rows) check(!c.cc.equals("de"), "Germany was someone else's"); all(); same("us:1 fr:2", g.keys(), "theirs, from their countries");
        // a playlist: its own only
        world(false); main.clear(); io.clear(); g = new GuideActivity(); g.country = "my"; g.prefs.m.put(P_CAT + "_my", "fav"); g.favs.addAll(Arrays.asList("my:3", "de:1")); g.loadFilters(); List<Ch> pl = list(); for (Ch c : pl) c.cc = "my"; g.setChannels("my", pl); all(); same("my:3", g.keys(), "My playlist keeps its own"); same("3", g.shown(), "and nothing is fetched"); check(asked2.stream().noneMatch(s -> s.endsWith(":my")), "nor asked for"); g.open(g.chipCat); same("✓  fav | 1", g.row("fav").says(), "its number too");
    }
    String on2() { return grid.sel() == null ? "-" : grid.sel().key(); } String tagged(int i) { Ch c = rows.get(i); c.num = 3; return tag(c); } String placed(int i, String name) { countries.put(rows.get(i).cc, new String[] {"", name}); return place(rows.get(i)); }
    String menuSays() { StringBuilder b = new StringBuilder(); for (View v : menu.kids) b.append(((TextView) v).text).append('|'); return b.toString(); }
}
class Act {
    protected void onNewIntent(GuideActivity.Intent i) {} protected void onStop() {} protected void onStart() {} protected void onRestart() { onStart(); }
    public boolean onKeyDown(int code, GuideActivity.KeyEvent e) { return false; }
    public boolean onKeyUp(int code, GuideActivity.KeyEvent e) { return false; }
    public boolean onKeyLongPress(int code, GuideActivity.KeyEvent e) { return false; }
}
'''
moved = next(l for l in block(guide, "private void onFocusChanged() {").split("\n") if "findOn = null" in l)
code = STUB.replace("//LETTERS", block(index, "static String letters(String s) {")).replace("//KEYS", keys).replace("//ZAP", zap).replace("//FIELDS", fields).replace("//PARTS", parts.replace("@Override", "")).replace("//GRID", grid).replace("//MOVED", moved)
code = code.replace("g.drop.says0()", "rowsOf(g)").replace("    static int checks;", '    static int checks;\n    static String rowsOf(GuideActivity g) { StringBuilder b = new StringBuilder(); for (View v : g.drop.kids) b.append(v.says()).append(\'\\n\'); return b.toString(); }', 1)

java = os.environ.get("JAVA_HOME")
tool = lambda n: str(Path(java) / "bin" / n) if java else shutil.which(n) or "/opt/homebrew/opt/openjdk@17/bin/" + n
with tempfile.TemporaryDirectory() as d:
    f = Path(d) / "com/vesper/home/GuideActivity.java"
    f.parent.mkdir(parents=True)
    f.write_text(code, encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", d, str(f)], check=True)
    sys.exit(subprocess.run([tool("java"), "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-cp", d, "com.vesper.home.GuideActivity"]).returncode)
