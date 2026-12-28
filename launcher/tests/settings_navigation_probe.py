from pathlib import Path
import os
import shutil
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
source = root / "launcher/src/com/vesper/home/SettingsActivity.java"
menu_source = (root / "launcher/src/com/vesper/home/GlassMenu.java").read_text()

def method(text, signature):
    a = text.index(signature)
    start = text.index("{", a)
    depth = 1
    i = start + 1
    while depth:
        if text[i] == "{":
            depth += 1
        elif text[i] == "}":
            depth -= 1
        i += 1
    return text[a:i]

menu_overloads = "\n".join(method(menu_source, s) for s in [
    "    void show(String title, String[] options, int initialFocus, final Pick pick)",
    "    void show(String title, String message, String[] options, int danger, final Pick pick)"
])

stub = r'''
import java.util.*;
public class NavProbe {
    static class View {
        java.util.function.Consumer<View> click;
        void setOnClickListener(java.util.function.Consumer<View> r) { click = r; }
        void click() { click.accept(this); }
        boolean hasFocus() { return true; }
    }
    static class LinearLayout extends View {
        static class LayoutParams { LayoutParams(int a,int b) {} }
        void addView(Object a,Object b) {}
    }
    static class TextView extends View {
        void setSingleLine(boolean b) {}
        void setEllipsize(Object b) {}
        void setGravity(int n) {}
        void setPadding(int a,int b,int c,int d) {}
        void setMaxWidth(int n) {}
        void setText(Object o) {}
        void setBackground(Object o) {}
        void setTextColor(int n) {}
    }
    static class U {
        static final int WRAP=-2; static final Object MED=null;
        static int s(int n) { return n; }
        static Object llp(int a,int b,int c,int d,int e,int f) { return null; }
    }
    static class TextUtils { static class TruncateAt { static final Object END=null; } }
    static class Gravity { static final int END=5; }
    static class Streaming { static void dropOpening() {} } // a menu calls off a film on its way (moved_on_probe.py plays that)
    static class SpannableStringBuilder {
        StringBuilder s=new StringBuilder();
        SpannableStringBuilder append(CharSequence t) { s.append(t); return this; }
    }
    interface Label { CharSequence of(int n,String label); }
    interface Num { int get(); }
    static class GlassMenu { interface Pick extends Menu.Pick { } }
    static class Prefs {
        int value=117;
        int getInt(String key,int fallback) { return value; }
        Prefs edit() { return this; }
        Prefs putInt(String k,int n) { value=n; return this; }
        void apply() {}
    }
    static class AppSize { String pkg,label; long total; AppSize(String p) {pkg=p;label=p;total=42;} }
    static class Formatter { static String formatShortFileSize(Object c,long n) { return ""+n; } }
    static class Intent { Intent(String a,Uri u) { uri=u; } Uri uri; }
    static class Uri { String value; static Uri parse(String s) { Uri u=new Uri();u.value=s;return u;} }
    static class Settings { static final String ACTION_APPLICATION_DETAILS_SETTINGS="app-info"; }
    static class Apps { static String opened; static boolean start(Object c,Intent i) {opened=i.uri.value;return true;} }
    static class SettingsIndex {
        static final Definition BIGGEST=new Definition();
        static class Definition { String title() {return "Biggest apps";} String help() {return "Sizes";} }
    }
    static class Menu {
        interface Pick { void onPick(int n); }
        int initialFocus, danger; Pick pick;
        void showInternal(String t,String message,String[] options,int f,int d,Pick p) {
            initialFocus=f;danger=d;pick=p;
        }
        //OVERLOADS
    }
    final Prefs prefs=new Prefs();
    final Menu glassMenu=new Menu();
    final List<Runnable> refreshers=new ArrayList<>();
    final Map<String,Label> labelFns=new HashMap<>();
    List<AppSize> bigApps=new ArrayList<>();
    boolean remeasureOnResume;
    LinearLayout rowBase(String title,String subtitle,boolean personal) {return new LinearLayout();}
    TextView settingsText(Object ctx,String t,float size,int colour,Object font) {return new TextView();}
    void focusStyle(View row,TextView value) {}
    void refreshAll() {}
    static String dot(String... parts) {return String.join(" ",parts);}
    //METHODS
    public static void main(String[] args) {
        NavProbe p=new NavProbe();
        LinearLayout row=p.choice("Size","Choose size","ui_size",100,new int[]{87,100,117},new String[]{"Compact","Normal","Large"},false);
        row.click();
        System.out.println("picker initialFocus="+p.glassMenu.initialFocus+" danger="+p.glassMenu.danger);
        if(p.glassMenu.initialFocus!=2 || p.glassMenu.danger!=-1)throw new AssertionError("current selection must have focus without warning colour");
        p.glassMenu.pick.onPick(p.glassMenu.initialFocus);
        System.out.println("OK without moving leaves size="+p.prefs.value);
        p.prefs.value=99; row.click(); // saved by a layout that offers other sizes
        if(p.glassMenu.initialFocus!=1)throw new AssertionError("a saved value the row doesn't offer opens on the default");
        p.prefs.value=117;
        p.bigApps.add(new AppSize("displayed-app"));
        p.openBiggestAppsMenu();
        p.bigApps=new ArrayList<>(Arrays.asList(new AppSize("replacement-app")));
        p.glassMenu.pick.onPick(0);
        System.out.println("App info for displayed option="+Apps.opened);
        if(args[0].equals("improved") && (p.prefs.value!=117 || p.glassMenu.danger!=-1 || !"package:displayed-app".equals(Apps.opened)))
            throw new AssertionError("Navigation regression");
        p.bigApps=new ArrayList<>(Arrays.asList(new AppSize("first"),new AppSize("second")));
        p.openBiggestAppsMenu();
        p.bigApps.clear();
        p.glassMenu.pick.onPick(1);
        if(!"package:second".equals(Apps.opened))throw new AssertionError("Shrinking measurement changed the selected app");
        System.out.println("PASS: Settings picker selection and storage callbacks");
    }
}
'''

methods = "\n".join(method(source.read_text(), s) for s in [
    "    private LinearLayout choice(final String title, final String subtitle, final String key, final int def,\n",
    "    private LinearLayout choice(final String title, final String subtitle, final String key, final int def, final Num now,",
    "    static int indexOf(int[] a, int v, int def)",
    "    private static int indexOf(int[] a, int v)",
    "    private void openBiggestAppsMenu()"
])
code = stub.replace("//OVERLOADS", menu_overloads).replace("//METHODS",methods)
code = code.replace("android.net.Uri.parse","Uri.parse")
java_home = os.environ.get("JAVA_HOME")
javac = str(Path(java_home)/"bin/javac") if java_home else shutil.which("javac")
java = str(Path(java_home)/"bin/java") if java_home else shutil.which("java")
if not javac or not java:
    raise SystemExit("Settings navigation probe needs a JDK on PATH or JAVA_HOME")
with tempfile.TemporaryDirectory(prefix="vesper-settings-probe-") as work:
    folder=Path(work)
    (folder/"NavProbe.java").write_text(code, encoding="utf-8")
    subprocess.run([javac,"-encoding","UTF-8","NavProbe.java"],cwd=folder,check=True)
    subprocess.run([java,"NavProbe","improved"],cwd=folder,check=True)


# ---- 1.9.4: the short pages (1.9.1: rows that hide, your place on a page and Search), walked with the remote on the pages' own code
import re
from html import unescape

settings_source = source.read_text(encoding="utf-8")


def resources():
    """R and Tr made from strings.xml, so SettingsIndex runs as it is, with its English texts."""
    xml = (root / "launcher/res/values/strings.xml").read_text(encoding="utf-8")
    xml = re.sub(r"<!--.*?-->", "", xml, flags=re.S)
    texts = [(n, unescape(t).replace("\\'", "'").replace('\\"', '"')) for n, t in re.findall(r'<string name="(\w+)"[^>]*>(.*?)</string>', xml, re.S)]
    plurals = re.findall(r'<plurals name="(\w+)"', xml)
    quote = lambda t: '"' + t.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n") + '"'
    r = "final class R {\n static final class string {\n" + "".join("  static final int %s = %d;\n" % (n, i) for i, (n, _) in enumerate(texts, 1)) + " }\n"
    r += " static final class plurals {\n" + "".join("  static final int %s = %d;\n" % (n, i) for i, n in enumerate(plurals, 9001)) + " }\n}\n"
    halves = [texts[i:i + 400] for i in range(0, len(texts), 400)] # one method can't hold them all
    tr = "final class Tr {\n static final java.util.List<String> T = new java.util.ArrayList<>(java.util.Arrays.asList(\"\"));\n"
    tr += "".join(" private static void t%d() {%s}\n" % (i, "".join("T.add(%s);" % quote(t) for _, t in h)) for i, h in enumerate(halves))
    tr += " static { %s }\n" % " ".join("t%d();" % i for i in range(len(halves)))
    tr += " static String t(int id) { return T.get(id); }\n static String en(int id) { return T.get(id); }\n"
    tr += ' static String s(int id, Object... a) { return a.length == 0 ? T.get(id) : String.format(T.get(id), a); }\n static String n(int id, int n) { return n + "x"; }\n}\n'
    return r + tr


STUBS = r'''
class KeyEvent {
    static final int ACTION_DOWN = 0, KEYCODE_DPAD_UP = 19, KEYCODE_DPAD_DOWN = 20, KEYCODE_DPAD_LEFT = 21, KEYCODE_DPAD_RIGHT = 22;
    int again; int getAction() { return ACTION_DOWN; } int getRepeatCount() { return again; }
}
class View {
    static final int VISIBLE = 0, GONE = 8;
    static View focused; // the highlight
    static int lost; // times the page took it away with a row, when Android picks a place of its own
    int visibility; boolean focusable, selected; Object tag; ViewGroup parent; Click click; Has has; Keys keys;
    interface Click { void on(View v); } interface Has { void on(View v, boolean has); } interface Keys { boolean on(View v, int code, KeyEvent e); }
    boolean shown() { for (View v = this; v != null; v = v.parent) if (v.visibility != VISIBLE) return false; return true; }
    boolean requestFocus() {
        if (!focusable || !shown()) return false;
        View was = focused; if (was == this) return true;
        focused = this;
        if (was != null && was.has != null) was.has.on(was, false);
        if (PagesProbe.moved != null) PagesProbe.moved.on(null, this);
        if (has != null) has.on(this, true);
        return true;
    }
    boolean hasFocus() { return focused == this; }
    boolean isAttachedToWindow() { return parent != null; }
    boolean isSelected() { return selected; }
    boolean isFocusable() { return focusable; } void setFocusable(boolean b) { focusable = b; } void setFocusableInTouchMode(boolean b) {}
    int getVisibility() { return visibility; }
    void setVisibility(int v) { visibility = v; if (focused != null && !focused.shown()) { focused = null; lost++; } }
    Object getTag() { return tag; } void setTag(Object t) { tag = t; }
    void setOnClickListener(Click c) { click = c; } void setOnFocusChangeListener(Has h) { has = h; } void setOnKeyListener(Keys k) { keys = k; }
    void setBackground(Object o) {} void setPadding(int a, int b, int c, int d) {}
    ViewGroup getParent() { return parent; }
}
class ViewGroup extends View {
    final List<View> kids = new ArrayList<>();
    void addView(View v, Object p) { v.parent = this; kids.add(v); }
    void removeAllViews() { for (View v : kids) v.parent = null; if (focused != null && kids.contains(focused)) { focused = null; lost++; } kids.clear(); }
    int getChildCount() { return kids.size(); } View getChildAt(int i) { return kids.get(i); }
    void setGravity(int g) {}
}
class LinearLayout extends ViewGroup { static class LayoutParams { LayoutParams(int w, int h) {} LayoutParams(int w, int h, float f) {} } }
class TextView extends View { CharSequence text = ""; int colour; CharSequence getText() { return text; } void setText(CharSequence t) { text = t; } void setTextColor(int c) { colour = c; } }
class ScrollView { void scrollTo(int x, int y) {} }
class Gravity { static final int CENTER_VERTICAL = 0; }
class Toast { static final int LENGTH_LONG = 1, LENGTH_SHORT = 0; static Toast makeText(Object c, CharSequence t, int n) { return new Toast(); } void show() {} }
class Formatter { static String formatShortFileSize(Object c, long n) { return n + " GB"; } }
class V {
    static int size = 100; static int size(Object c) { return size; }
    static final int TEXT = 0, NORMAL = 100; static final String P_SIZE = "ui_size"; static int dp(float n) { return (int) n; } static float still(float n) { return n; }
    static final int[] SIZES = {87, 100, 117};
    static Object shape(int a, int b, int c) { return null; } static Object cinemaSurface(boolean a, int b) { return null; }
    static TextView text(Object c, String t, float s, int w, int col) { TextView v = new TextView(); v.text = t; return v; } static void ellipsize(TextView t) {} static void unclip(View v) {}
}
class Intent { Intent(String a) {} Intent(Object a, Class<?> b) {} void removeExtra(String k) {} }
class GuideActivity {}
class Settings { static final String ACTION_SETTINGS = "", ACTION_WIFI_SETTINGS = ""; static class Global { static String getString(Object r, String k) { return null; } } }
class Main { static void post(Runnable r) { r.run(); } }
class U {
    static final Main MAIN = new Main(); static final int WRAP = -2, MATCH = -1;
    static final String P_SPOT_TYPE = "a", P_SPOT_MIN_RATING = "b", P_HERO_SECS = "c", P_SPOT_REFRESH = "d", P_SPOT_MIX_FY = "e", P_FY_ON = "f", P_GAMES = "games_today",
            P_HERO_FILL = "g", P_OPENED = "op", P_LIVE_HOME = "h", P_ATMOSPHERE = "at", P_POSTER_LABELS = "pl", P_CINEMA_DOCK = "dock", P_DOCK_SHAPE = "ds", P_APPS_FIRST = "af", P_HDMI_BUTTON = "hd",
            P_ONE_SHELF = "os", P_LIST_SHELVES = "ls", P_SERVICES = "sv", P_SEE_ALL_FIRST = "sa", P_TEMP_F = "tf", P_CLOCK_24H = "c24", P_CLOCK_DATE = "cd", P_AMBIENT_MIN = "am", P_AMBIENT_ART = "aa",
            P_AMBIENT_CLOCK = "ac", P_AMBIENT_COVER = "cover", P_REDUCED_MOTION = "rm", P_INTRO = "in";
    static int s(float n) { return (int) n; } static int alpha(int c, float a) { return c; }
    static Object llp(int w, int h, int l, int t, int r, int b) { return null; }
    static LinearLayout row(Object c) { return new LinearLayout(); } static LinearLayout col(Object c) { return new LinearLayout(); }
    static boolean isXgimi() { return PagesProbe.xgimi; }
    static Prefs prefs(Object c) { return PagesProbe.prefs; }
    static boolean isValidNextDnsId(String s) { return true; }
    static String playerPkg(Object c) { return ""; }
}
class Prefs {
    final Map<String, Object> m = new HashMap<>();
    int getInt(String k, int d) { return m.containsKey(k) ? (Integer) m.get(k) : d; }
    boolean getBoolean(String k, boolean d) { return m.containsKey(k) ? (Boolean) m.get(k) : d; }
    String getString(String k, String d) { return m.containsKey(k) ? (String) m.get(k) : d; }
    Prefs edit() { return this; } Prefs putString(String k, String v) { m.put(k, v); return this; } void apply() {}
}
class Glyphs { static Object appIcon(Object c, String p, int s) { return null; } static CharSequence with(Object i, CharSequence t) { return t; } }
class SpotSource { static boolean own; static boolean own(Object c) { return own; } static String name(Object c) { return own ? "Mine" : "Vesper"; } }
class Folders { static boolean any(Object c) { return true; } static class Shelf { String title = "Studios"; } static class Kept { List<Shelf> shown = new ArrayList<>(), shelves = shown, inClassic = shown; } static Kept load(Object c) { return new Kept(); } }
class HomeActivity { static boolean hasHdmiInput(Object c) { return true; } }
class Weather { static String locationValue(Object p) { return "Automatic"; } }
class NowPlaying { static boolean allowed = true; static boolean allowed(Object c) { return allowed; } }
class AtmosphereView { static final int MODE_OFF = 0, MODE_LIVE_WEATHER = 1, MODE_SPECIAL_DAYS = 2, MODE_CHRISTMAS = 3, MODE_STORM = 4, MODE_COSY = 5, MODE_CINEMA = 6, MODE_AUTUMN = 7; }
class Dock { static final int SQUARE = 0, ROUND = 1, WIDE = 2, PILL = 3; }
class Playlist {
    static boolean set, two; final int n; Playlist(int n) { this.n = n; } static final Playlist[] ALL = {new Playlist(1), new Playlist(2), new Playlist(3)};
    String name() { return SettingsIndex.PLAYLIST.title() + (n == 1 ? "" : " " + n); } static boolean[] which(Object c) { return new boolean[] {set, two, false}; }
//OFFERED
}
class Apps { static String guide; static String liveTvApp(Object c) { return guide; } static boolean start(Object c, Intent i) { return true; } static String labelOf(Object c, String p) { return p; } }
class Finish { static final String[] NAMES = {"Frost", "Crystal"}; static final String P_KIND = "finish"; static final int FROST = 0; static int of(int n) { return n; } static int of(Object c) { return 0; } }
class Screen { int left; public void onBackPressed() { left++; } }
class Card { boolean handleBack() { return false; } }

public class PagesProbe extends Screen {
    interface Text { CharSequence get(); } interface On { boolean get(); } interface Moved { void on(View was, View now); }
    static class Tree { void addOnGlobalFocusChangeListener(Moved m) { moved = m; } }
    static class Root { Tree getViewTreeObserver() { return new Tree(); } }
    static class Cat { final String id, label, subtitle; Cat(String i, int l, int s) { id = i; label = Tr.s(l); subtitle = Tr.s(s); } }
    static final Cat[] CATS = {new Cat("look", R.string.page_look, R.string.page_look_about), new Cat("layout", R.string.page_layout, R.string.page_layout_about),
            new Cat("spotlight", R.string.page_spotlight, R.string.page_spotlight_about), new Cat("sources", R.string.page_sources, R.string.page_sources_about),
            new Cat("device", R.string.page_device, R.string.page_device_about), new Cat("backup", R.string.page_backup, R.string.page_backup_about)};
    static Cat findCategory(String id) { for (Cat c : CATS) if (c.id.equals(id)) return c; throw new AssertionError("no category " + id); }
    static Moved moved; static boolean xgimi, recs = true, saver; static final Prefs prefs = new Prefs();
    static final String TVREC = "rec", P_LAST_PAGE = "settings_page";
    final Root root = new Root(); final LinearLayout list = new LinearLayout(), rail = new LinearLayout(); final ScrollView scroll = new ScrollView();
    final List<Runnable> refreshers = new ArrayList<>(); final List<Object> sectionHeaders = new ArrayList<>(); final Map<View, String> rowHelp = new HashMap<>();
    final TextView helpText = new TextView(), paneHint = new TextView(), railSystemBtn = new TextView(), railSleepBtn = new TextView(), drawerTitle = new TextView(), detailSubtitle = new TextView(), crumb = new TextView();
    final Map<String, String> places = new HashMap<>(); final Map<String, View> railCatViews = new LinkedHashMap<>(); final List<View> railFocusOrder = new ArrayList<>();
    Object statusValue, statusRow; Card whatsNew, glassMenu; Object avatarOverlay, phoneOverlay; void closeAvatarOverlay() {} void closePhoneSetup() {}
    boolean rebuilding, showSetupCat = true; String page = "layout", topic, said; int rebuilt;
    PagesProbe() {
        View.focused = null;
        //LISTENER
        for (Cat c : CATS) { LinearLayout row = new LinearLayout(); row.focusable = true; row.tag = c.id; rail.addView(row, null); wireRailCategory(row, c); }
        open(page, null); focusRailCategory(page);
    }
    View getCurrentFocus() { return View.focused; } boolean isInDetail(View v) { return isDescendantOf(v, list); }
    void buildRail() {} void updateRailSelectionStyle() {} void updatePeekMode() {} boolean rebuilt() { rebuilt++; return false; }
    void buildSetupChecklist() {} void buildProfiles() {} void buildBackupUpdates() { action(SettingsIndex.TMDB_KEY, null, null); }
    void tile(String tag, boolean sel) { LinearLayout t = rowBox(tag, "", 30); t.selected = sel; }
    void buildLook() { tile("Finish:Frost", false); tile("Finish:Crystal", true); tile("Theme:veil", false); tile("Theme:ember", false); action(SettingsIndex.ART_COLOURS, null, null); action(SettingsIndex.ICON_PACK, null, null); }
    void buildBackdrop() {
        tile("Atmosphere:Off", false); tile("Atmosphere:Storm", true); action(SettingsIndex.BACKDROP, null, null);
        final View wallpapersRow = action(SettingsIndex.WALLPAPERS, null, null);
        //WALLPAPERS
        action(SettingsIndex.EVENING, null, null); action(SettingsIndex.BRIGHT, null, null);
    }
    boolean photos; boolean photosBackdrop() { return photos; } String backdropLabel() { return "Films"; } String themeName() { return "Ember"; }
    void refreshAll() { for (Runnable r : new ArrayList<>(refreshers)) r.run(); }
    LinearLayout rowBase(String title, String help) { return rowBox(title, help, ROW); }
    LinearLayout action(SettingsIndex.Def d, Text t, Runnable r) { return rowBase(d.title(), ""); }
    LinearLayout action(String title, String help, Text t, Runnable r) { return rowBase(title, help); }
    LinearLayout choice(SettingsIndex.Def d, String key, int def, int[] v, String[] l) { is(v.length, l.length, "a name for every value of " + d.id); return rowBase(d.title(), ""); }
    boolean gamesHere() { return true; }
    View toggle(SettingsIndex.Def d, String key, boolean def) { return rowBase(d.title(), ""); }
    View boolChoice(SettingsIndex.Def d, String key, boolean def, String off, String on) { return rowBase(d.title(), ""); }
    TextView arrow() { return new TextView(); }
    void cancelPendingFocus() {} void postFocus(View host, Runnable r) { r.run(); } void say(String s, int n) { said = s; }
    String device() { return "hdmi collections games" + (xgimi ? " xgimi" : ""); }
    static String dot(String... p) { return String.join(" · ", p); }
    static boolean isDescendantOf(View v, View p) { for (; v != null; v = v.parent) if (v == p) return true; return false; }
    // what the rows do and say, not looked at here
    void pickSpotSource() {} void pickContentLang() {} void pickContentRegion() {} void pickSecondRegion() {} void addonsMenu() {} void pickShelfLists() {} void pickCollections(int n) {} void pickClassicCollection() {} void chooseWeatherLocation() {}
    String contentLangLabel() { return "English"; } String contentRegionLabel() { return "Belgium"; } String secondRegionLabel() { return ""; } String addonsLabel() { return "None"; } String shelfListsLabel() { return "None"; }
    CharSequence playerChoiceLabel() { return "Auto"; } void pickPlayerChoice() {} String fillAppsLabel() { return ""; } void pickFillApps() {} void buildNuvioStatus() { action(SettingsIndex.CW_ACCESS, null, null); }
    String liveOpensLabel() { return ""; } void pickLiveOpens() {} void startActivity(Intent i) {} String playlistHelp(Playlist p) { return ""; } CharSequence playlistValue(Playlist p) { return ""; } void playlistMenu(Playlist p) {}
    void installLiveTv() {} String hiddenItemsLabel() { return "None"; } void openHiddenItemsMenu() {}
    void shelfOrderRow() { action(SettingsIndex.SHELF_ORDER, null, null); } String shelfOrderNames() { return "Watchlist · Services"; }
    int songTop() { return 0; } void songTopRow(SettingsIndex.Def d) { action(d, null, null); } void ambientMusicRow(SettingsIndex.Def d) { action(d, null, null); }
    boolean ambientIsScreensaver() { return saver; } String screensaverValue() { return "Vesper"; } void tvScreensaver() {}
    boolean fireTv() { return false; } String rowHelp(SettingsIndex.Def d) { return ""; } boolean vesperIsHome() { return true; } boolean vesperA11yOn() { return true; }
    String homeScreenLabel(boolean a, boolean b, boolean c) { return ""; } void homeScreenMenu() {} CharSequence remoteButtonsValue() { return ""; } void remoteButtons() {}
    CharSequence bedtimeValue() { return ""; } void pickBedtime() {} void uninstallOnFireTv() {} void uninstallVesperSafely() {} long freeBytes() { return 4; } long totalBytes() { return 12; }
    int measured, measureTicket, measuringTicket = -1; Object bigApps; boolean usage = true; boolean usageAccess() { return usage; } void remeasure() {} CharSequence biggestAppsSummary() { return ""; } void openBiggestAppsMenu() {} String getPackageName() { return ""; }
    void measureStorage() {
        //MEASURE
        measured++;
    }
    void buildStorageRows() {
        rowBase(SettingsIndex.CACHES.tag(), "");
        //STORAGE
    }
    // built again at another size or finish: the real rebuilt() of the old screen, and the real start of the new one
    static class Pill { TextView text = new TextView(); int getVisibility() { return View.GONE; } } Pill sayPill; View phoneReturnFocus; int builtSize, builtFinish, recreated;
    static String reopenOn, reopenPage, reopenTopic; static Map<String, String> reopenPlaces; static final String EXTRA_PAGE = "", EXTRA_ROW = "", EXTRA_SETUP_CHECKLIST = "", EXTRA_PHONE_SETUP = "";
    Intent getIntent() { return null; } Object getApplicationContext() { return null; } boolean isFinishing() { return false; } boolean isDestroyed() { return false; } void recreate() { recreated++; }
    //REBUILT
    static PagesProbe again(PagesProbe old, String first) {
        is(true, old.rebuiltNow(), "another size: built again"); is(1, old.recreated, "once");
        prefs.putString(P_LAST_PAGE, first); // Android can hand the highlight to the page list in between, and that writes this
        PagesProbe p = new PagesProbe(); p.page = first; p.start(); return p;
    }
    void start() {
        builtSize = V.size(this); builtFinish = Finish.of(this);
        //START
        if (backPage != null) page = backPage;
        open(page, backTopic);
        if (backPage == null) focusRailCategory(page);
        if (backPage != null) focusRow(back);
    }
    boolean dnsOn() { return false; } Object getContentResolver() { return null; } static String otherDns(String a, String b) { return null; }
    void confirmRun(String a, String b, java.util.function.Supplier<String> c, On d, Runnable e) {}
    boolean fullOff() { return false; } boolean fastAnim() { return false; } boolean googleHomeHere() { return false; } boolean installed(String p) { return true; } boolean enabled(String p) { return true; }
    static boolean withRecommendations(boolean g, boolean i) { return recs; }
    //METHODS

    static int count;
    static void is(Object want, Object got, String what) { count++; if (!Objects.equals(want, got)) throw new AssertionError(what + ": expected " + want + ", got " + got); }
    static String at() { return View.focused == null ? "nowhere" : String.valueOf(View.focused.tag); }
    static final int UP = 19, DOWN = 20, LEFT = 21, RIGHT = 22, OK = 23, BACK = 4;
    /** The remote: what the row in front does with the button, and no button may be left to Android. */
    PagesProbe press(int... codes) {
        for (int c : codes) {
            View f = View.focused; if (f == null) throw new AssertionError("the highlight is gone, before " + c);
            if (c == BACK) onBackPressed(); else if (c == OK) f.click.on(f); else is(true, f.keys.on(f, c, new KeyEvent()), "button " + c + " on " + f.tag);
        }
        return this;
    }
    static boolean of(SettingsIndex.Def d, View v) {
        if (d == SettingsIndex.THEME) return String.valueOf(v.tag).startsWith("Theme:");
        for (String t : SettingsIndex.tags(d)) if (t.endsWith(":") ? String.valueOf(v.tag).startsWith(t) : t.equals(v.tag)) return true;
        return false;
    }
    View row(SettingsIndex.Def d) { for (View v : list.kids) if (of(d, v)) return v; throw new AssertionError("no row at all for " + d.id + " on " + place()); }
    boolean on(SettingsIndex.Def d) { return row(d).shown(); }
    boolean pl(int n) { for (View v : list.kids) if ((SettingsIndex.PLAYLIST.title() + " " + n).equals(v.tag)) return v.shown(); throw new AssertionError("no row for playlist " + n); }
    static SettingsIndex.Topic t(String id) { return SettingsIndex.topic(id); }
    PagesProbe go(String id) { open(t(id).cat, id); return this; }
    CharSequence sum(String id) { for (View v : list.kids) if (t(id).tag().equals(v.tag)) return ((TextView) ((ViewGroup) ((ViewGroup) v).kids.get(0)).kids.get(1)).text; throw new AssertionError("no row for " + id); }

    public static void main(String[] args) {
        // the map: every setting of these four categories is on one short page of its own category; the others' are where they were
        List<SettingsIndex.Def> seen = new ArrayList<>(); Set<String> ids = new HashSet<>();
        for (Cat c : CATS) ids.add(c.id);
        for (SettingsIndex.Topic t : SettingsIndex.TOPICS) {
            is(true, ids.add(t.id), "a short page's name is its own: " + t.id);
            is(true, t.holds.size() <= 6, "at most six on " + t.id);
            for (SettingsIndex.Def d : t.holds) { is(false, seen.contains(d), d.id + " once"); seen.add(d); is(t.cat, d.cat, d.id + " with its category"); is(t.id, SettingsIndex.topicOf(d).id, "found: " + d.id); }
        }
        List<String> direct = new ArrayList<>();
        for (SettingsIndex.Def d : SettingsIndex.defs()) if (!seen.contains(d)) { direct.add(d.id); is(null, SettingsIndex.topicOf(d), d.id + " isn't on one"); }
        is("[device.home_screen, device.remote, device.bedtime, device.uninstall, backup.phone, sources.tmdb_key, sources.checklist, backup.auto_update, backup.whats_new, backup.about, profiles.add, profiles.wake, device.system, rail.sleep]",
                direct.toString(), "right on their category's page, or in the page list");
        is(80, SettingsIndex.defs().size(), "none got lost"); is(66, seen.size(), "on the short pages");

        // every short page with the remote: in with OK, out with Back, and Left to the page list
        PagesProbe p = new PagesProbe(); xgimi = true; prefs.m.put(U.P_AMBIENT_MIN, 5);
        is("layout", at(), "Settings opens on the page list"); is("Home & ambient", p.drawerTitle.text, "the category's own page"); is(false, p.crumb.shown(), "no small line above it"); is(true, p.detailSubtitle.shown(), "its line below");
        for (Cat c : CATS) {
            p.railCatViews.get(c.id).requestFocus(); is(c.id, p.page, "the page list shows " + c.id); is(null, p.topic, "its own page");
            p.press(RIGHT); int down = 0;
            for (SettingsIndex.Topic t : SettingsIndex.TOPICS) {
                if (!t.cat.equals(c.id)) continue;
                while (!t.tag().equals(at())) { p.press(DOWN); if (++down > 12) throw new AssertionError("can't reach " + t.id); }
                is(true, p.sum(t.id).length() > 2, "it says what's set: " + t.id); is(SettingsIndex.inside(t, p.device()), String.valueOf(p.helpText.text), "and what's on it: " + t.id);
                is("OK Open · ← Categories", String.valueOf(p.paneHint.text), "the buttons, on its row");
                boolean read = p.measured > 0; p.press(OK); is(read || t.id.equals("storage") ? 1 : 0, p.measured, "the big reading of the storage starts on its own page, once: " + t.id); is(t.id, p.topic, "opened"); is(topicTitle(t), p.drawerTitle.text, "its name"); is("Settings / " + c.label, p.crumb.text, "where you are"); is(true, p.crumb.shown() && !p.detailSubtitle.shown(), "the small line in place of the other");
                int last = -1; int rows = 0;
                for (View v : p.list.kids) if (t.id.equals("livetv") && String.valueOf(v.tag).matches(".* [23]")) continue; else {
                    int i = 0; while (i < t.holds.size() && !of(t.holds.get(i), v)) i++;
                    is(true, i < t.holds.size(), "nothing else on " + t.id + ": " + v.tag); is(true, i == last || i == last + 1, "in the order of the map: " + v.tag); last = i; if (v.shown()) rows++;
                }
                is(t.holds.size() - 1, last, "all of them: " + t.id);
                is(true, of(t.holds.get(0), View.focused) || !p.on(t.holds.get(0)), "the highlight on its first: " + t.id);
                for (int i = 1; i < rows; i++) p.press(DOWN); String end = at(); p.press(DOWN); is(end, at(), "the last one: Down stays"); for (int i = 0; i < rows; i++) p.press(UP);
                p.press(BACK); is(t.tag(), at(), "Back: on its row again"); is(null, p.topic, "the category's own page"); is(c.id, p.page, "the same one");
                p.press(OK); is(t.id, p.topic, "in again"); p.press(LEFT); is(c.id, at(), "Left: the page list"); is(null, p.topic, "with the category's own page beside it");
                p.press(RIGHT); is(t.tag(), at(), "Right: back on its row"); p.press(RIGHT); is(t.id, p.topic, "Right again: into it, like OK"); p.press(BACK);
            }
            p.press(BACK); is(c.id, at(), "Back: the page list"); is(0, p.left, "still in Settings");
        }
        p.press(BACK); is(1, p.left, "Back there: out of Settings");
        KeyEvent held = new KeyEvent(); held.again = 3; p.railCatViews.get("layout").requestFocus(); p.press(RIGHT); View.focused.keys.on(View.focused, RIGHT, held); is(null, p.topic, "Right held down doesn't rush on into the next");
        is("Projector changes", topicTitle(t("tweaks")), "a projector's own word"); xgimi = false; is("TV changes", topicTitle(t("tweaks")), "a TV's");
        is("backup", prefs.getString(P_LAST_PAGE, "").equals("layout") ? "backup" : "", "Settings opens next time on the category, whatever was open in it"); prefs.m.clear();

        // what's set, in short
        p = new PagesProbe(); prefs.m.put(U.P_ONE_SHELF, false); p.refreshAll();
        is("Cinema Dock layout: On · Dock shape: Square", p.sum("dock"), "the dock"); is("Weather: On · 24-hour clock: On", p.sum("clock"), "the clock"); is("Song at the top: Off · While music plays: Film pictures", p.sum("music"), "music"); is("Ambient mode after: Never · TV screensaver: Vesper", p.sum("ambient"), "Ambient");
        prefs.m.put(U.P_CINEMA_DOCK, false); prefs.m.put("weather", false); prefs.m.put(U.P_AMBIENT_COVER, true); prefs.m.put(U.P_AMBIENT_MIN, 10); p.refreshAll();
        is("Cinema Dock layout: Off · Apps row first: On", p.sum("dock"), "Classic has no dock to shape"); is("Weather: Off · 24-hour clock: On", p.sum("clock"), "at once"); is("Song at the top: Off · While music plays: Album cover", p.sum("music"), "the cover"); is("Ambient mode after: 10 min · TV screensaver: Vesper", p.sum("ambient"), "ten minutes");
        NowPlaying.allowed = false; p.refreshAll(); is("Song at the top: Off · While music plays: Film pictures", p.sum("music"), "Android's access taken back: the pictures, as on Home"); NowPlaying.allowed = true;
        p.selectCategory("spotlight", false); is("Vesper · Films & series · 6.5+ ★ · 12 s", p.sum("titles"), "the spotlight"); SpotSource.own = true; p.refreshAll(); is("Mine · 12 s", p.sum("titles"), "a list of your own: the rest says nothing about it"); SpotSource.own = false;
        p.selectCategory("look", false); is("Interface size: Normal · Poster labels: Focused", p.sum("size"), "sizes"); prefs.m.put(V.P_SIZE, 117); p.refreshAll(); is("Interface size: Large · Poster labels: Focused", p.sum("size"), "Large in Classic too (1.9.4)"); prefs.m.put(U.P_CINEMA_DOCK, true); p.refreshAll(); is("Interface size: Large · Poster labels: Focused", p.sum("size"), "and there it is");
        is("Atmosphere: Off · Backdrop: Films", p.sum("backdrop"), "the atmosphere"); p.selectCategory("device", false); is("4 GB free of 12 GB", p.sum("storage"), "the free space, without opening it"); prefs.m.clear();

        // your place: in again goes back to the row you left, on every page; a new visit starts at the top
        p = new PagesProbe(); p.press(RIGHT, DOWN, DOWN, OK, DOWN, DOWN, BACK, UP, OK); is(SettingsIndex.ONE_SHELF.title(), at(), "a page not seen yet: its first row");
        p.press(BACK, DOWN, OK); is(SettingsIndex.WEATHER_PLACE.title(), at(), "back to the row you left"); p.press(BACK, BACK, DOWN, DOWN, UP, UP, RIGHT); is(t("clock").tag(), at(), "each category its own too");
        p.rebuilding = true; p.list.kids.get(4).requestFocus(); p.rebuilding = false; is(t("clock").tag(), p.places.get("layout"), "where Android puts the highlight while a page is built again isn't your place");
        p = new PagesProbe(); p.press(RIGHT); is(t("dock").tag(), at(), "a new visit: the first row");
        // built again as it is (another profile, the size): the same page, the highlight back on its row
        p.go("clock"); p.row(SettingsIndex.TEMP_UNIT).requestFocus(); p.open(p.page, p.topic); is("clock", p.topic, "the same short page"); p.focusRow(SettingsIndex.TEMP_UNIT.tag()); is(SettingsIndex.TEMP_UNIT.title(), at(), "and row");

        // Search goes to the setting itself, on its own page, and Back from there to its category
        for (SettingsIndex.Def d : SettingsIndex.defs()) {
            if ("rail".equals(d.cat) || "profiles".equals(d.cat) || "backup".equals(d.cat)) continue;
            PagesProbe q = new PagesProbe(); q.photos = true; xgimi = d == SettingsIndex.POWER; prefs.m.put(U.P_AMBIENT_MIN, 5); prefs.m.put(U.P_CINEMA_DOCK, d != SettingsIndex.APPS_FIRST);
            q.jumpTo(d); is(true, View.focused != null && of(d, View.focused), "Search lands on " + d.id + ", not on " + at()); is(null, q.said, "and there's nothing to explain: " + d.id);
            SettingsIndex.Topic t = SettingsIndex.topicOf(d); is(t == null ? null : t.id, q.topic, "on its page: " + d.id);
            if (t != null) { q.press(BACK); is(t.tag(), at(), "Back: its page's row"); q.press(LEFT, RIGHT); is(t.tag(), at(), "Right finds it too"); } else is(d.cat, q.page, "its category");
        }
        xgimi = false; prefs.m.clear();
        p = new PagesProbe(); p.jumpTo(SettingsIndex.FINISH); is("Finish:Crystal", at(), "on the one in use"); p.jumpTo(SettingsIndex.THEME); is("Theme:ember", at(), "the theme in use"); p.jumpTo(SettingsIndex.ATMOSPHERE); is("Atmosphere:Storm", at(), "the atmosphere in use");
        p.press(BACK, UP, OK); is("Theme:ember", at(), "your place there, too"); p = new PagesProbe(); p.jumpTo(SettingsIndex.page(t("music"))); is(SettingsIndex.NOW_PLAYING.title(), at(), "a short page by its name"); is(null, p.said, "nothing to say");
        p.jumpTo(SettingsIndex.page("device", R.string.page_device, R.string.page_device_about)); is(SettingsIndex.HOME_SCREEN.title(), at(), "a category by its name"); is(null, p.topic, "its own page");

        // the Spotlight: a list of your own shows as it is, only its speed is left
        SettingsIndex.Def[] picks = {SettingsIndex.SPOT_TYPE, SettingsIndex.SPOT_RATING, SettingsIndex.SPOT_REFRESH};
        p.go("titles"); for (SettingsIndex.Def d : picks) is(true, p.on(d), d.id + " with Vesper's picks");
        SpotSource.own = true; p.refreshAll(); for (SettingsIndex.Def d : picks) is(false, p.on(d), d.id + " says nothing about your own list"); is(true, p.on(SettingsIndex.SPOT_SPEED) && p.on(SettingsIndex.SPOT_SOURCE), "the speed stays");
        p.said = null; p.jumpTo(SettingsIndex.SPOT_RATING); is(SettingsIndex.SPOT_SOURCE.title(), at(), "Search: to the setting that brings it back"); is(SettingsIndex.SPOT_RATING.needs(), p.said, "and it says so");
        p.said = null; p.jumpTo(SettingsIndex.MIX_FY); is(SettingsIndex.SPOT_SOURCE.title(), at(), "that one is on another page: there"); is("titles", p.topic, "the Spotlight"); is(SettingsIndex.MIX_FY.needs(), p.said, "and why");
        p.go("foryou"); is(true, p.on(SettingsIndex.FOR_YOU) && !p.on(SettingsIndex.MIX_FY), "For you picks stays"); SpotSource.own = false; p.refreshAll(); is(true, p.on(SettingsIndex.MIX_FY), "and back again");

        // the dock and the shelves, in both layouts
        p.go("dock"); is(true, p.on(SettingsIndex.DOCK_SHAPE) && !p.on(SettingsIndex.APPS_FIRST) && p.on(SettingsIndex.HDMI), "the Cinema Dock"); p.row(SettingsIndex.DOCK).requestFocus(); is(0, p.rebuilt, "nothing to build again");
        prefs.m.put(U.P_CINEMA_DOCK, false); p.refreshAll(); is(true, !p.on(SettingsIndex.DOCK_SHAPE) && p.on(SettingsIndex.APPS_FIRST), "Classic"); is(1, p.rebuilt, "Large goes with the dock: Settings looks at its size"); is(SettingsIndex.DOCK.title(), at(), "the highlight stays on the switch");
        p.go("shelves"); is(true, !p.on(SettingsIndex.ONE_SHELF) && !p.on(SettingsIndex.LIST_SHELVES) && p.on(SettingsIndex.SERVICES), "Classic's rows"); p.focusRow(null); is(SettingsIndex.SERVICES.title(), at(), "the first one there is");
        p.said = null; p.jumpTo(SettingsIndex.LIST_SHELVES); is(SettingsIndex.DOCK.title(), at(), "Search: One shelf at a time is hidden too, so to the dock"); is(SettingsIndex.ONE_SHELF.needs(), p.said, "and what to turn on");
        prefs.m.clear(); p.go("shelves"); is(true, p.on(SettingsIndex.ONE_SHELF) && p.on(SettingsIndex.LIST_SHELVES), "the dock's"); prefs.m.put(U.P_ONE_SHELF, false); p.refreshAll(); is(false, p.on(SettingsIndex.LIST_SHELVES), "a shelf for each list: one at a time"); prefs.m.clear();

        // the clock, Ambient and music
        p.go("clock"); is(true, p.on(SettingsIndex.TEMP_UNIT) && p.on(SettingsIndex.WEATHER_PLACE), "with the weather"); prefs.m.put("weather", false); p.refreshAll(); is(true, !p.on(SettingsIndex.TEMP_UNIT) && !p.on(SettingsIndex.WEATHER_PLACE) && p.on(SettingsIndex.CLOCK_24H), "without"); prefs.m.clear();
        p.go("ambient"); is(true, !p.on(SettingsIndex.AMBIENT_ART) && !p.on(SettingsIndex.AMBIENT_CLOCK) && p.on(SettingsIndex.SCREENSAVER), "Ambient never shows"); saver = true; p.refreshAll(); is(true, p.on(SettingsIndex.AMBIENT_ART) && p.on(SettingsIndex.AMBIENT_CLOCK), "it's the TV's screensaver");
        saver = false; prefs.m.put(U.P_AMBIENT_MIN, 5); p.refreshAll(); is(true, p.on(SettingsIndex.AMBIENT_ART) && p.on(SettingsIndex.AMBIENT_CLOCK), "or after five minutes"); prefs.m.clear(); p.go("music"); is(true, p.on(SettingsIndex.AMBIENT_MUSIC), "While music plays is always there: what it waits for is on another page");

        // Live TV: what's only for Vesper's own guide hides while another app opens it
        Playlist.set = false; Apps.guide = null; p.go("livetv");
        is(true, p.on(SettingsIndex.PLAYLIST) && p.on(SettingsIndex.NUVIO_LIVE) && p.on(SettingsIndex.GUIDE), "Vesper's guide: all there");
        Apps.guide = "app"; p.refreshAll();
        is(true, !p.on(SettingsIndex.PLAYLIST) && !p.on(SettingsIndex.NUVIO_LIVE) && p.on(SettingsIndex.GUIDE), "another app's: only Open TV guide");
        p.said = null; p.jumpTo(SettingsIndex.NUVIO_LIVE); is(SettingsIndex.LIVE_OPENS.title(), at(), "Search: to Live TV opens"); is(SettingsIndex.NUVIO_LIVE.needs(), p.said, "and why");
        prefs.m.put(U.P_LIVE_HOME, false); p.refreshAll();
        p.said = null; p.jumpTo(SettingsIndex.PLAYLIST); is(SettingsIndex.LIVE_HOME.title(), at(), "Live TV opens is hidden too: to Live TV on Home"); is(SettingsIndex.LIVE_OPENS.needs(), p.said, "and what to turn on");
        prefs.m.clear(); Playlist.set = true; p.refreshAll();
        is(true, p.on(SettingsIndex.PLAYLIST) && !p.on(SettingsIndex.NUVIO_LIVE), "a playlist that's set up can still be changed or removed");
        is("false false", p.pl(2) + " " + p.pl(3), "no next one offered while another app opens Live TV");
        Playlist.two = true; p.refreshAll(); is("true false", p.pl(2) + " " + p.pl(3), "a second that's set stays too");
        Apps.guide = null; p.refreshAll(); is("true true", p.pl(2) + " " + p.pl(3), "Vesper's guide: the third is where a new one goes");
        Playlist.set = false; p.refreshAll(); is("true true false", p.on(SettingsIndex.PLAYLIST) + " " + p.pl(2) + " " + p.pl(3), "the first removed: a new one goes there");
        Playlist.two = false; p.refreshAll(); is("true false false", p.on(SettingsIndex.PLAYLIST) + " " + p.pl(2) + " " + p.pl(3), "none: only the first");
        Apps.guide = "app"; Playlist.set = true; p.refreshAll();
        p.row(SettingsIndex.PLAYLIST).requestFocus(); Playlist.set = false; p.refreshAll();
        is(SettingsIndex.GUIDE.title(), at(), "removed: the highlight goes to the row above, not out of the page");
        p.press(BACK); p.places.put("livetv", SettingsIndex.PLAYLIST.title()); p.press(OK); is(SettingsIndex.LIVE_HOME.title(), at(), "the row you left is hidden now: the first one");
        Apps.guide = null; p.refreshAll(); is(true, p.on(SettingsIndex.PLAYLIST) && p.on(SettingsIndex.NUVIO_LIVE), "and back again");
        p.go("player"); is(true, p.on(SettingsIndex.FILL_APPS), "which apps to fill in from"); prefs.m.put(U.P_HERO_FILL, false); p.refreshAll(); is(false, p.on(SettingsIndex.FILL_APPS), "only while that's on"); prefs.m.clear();

        // Your wallpapers: only while they're the backdrop
        p.go("backdrop"); is(false, p.on(SettingsIndex.WALLPAPERS), "films and series: no wallpapers row");
        p.said = null; p.jumpTo(SettingsIndex.WALLPAPERS); is(SettingsIndex.BACKDROP.title(), at(), "Search: to Backdrop"); is(SettingsIndex.WALLPAPERS.needs(), p.said, "and why");
        p.photos = true; p.refreshAll(); is(true, p.on(SettingsIndex.WALLPAPERS), "your wallpapers: there it is");
        // the storage page: no reading without the permission, none when there is one already
        p = new PagesProbe(); p.usage = false; p.go("storage"); is(0, p.measured, "nothing to read without the permission"); is(true, p.on(SettingsIndex.BIGGEST), "its row asks for it");
        p.usage = true; p.buildDetail(); is(1, p.measured, "allowed: it reads"); p.buildDetail(); is(1, p.measured, "drawn again meanwhile: not twice"); p.bigApps = ""; p.buildDetail(); is(1, p.measured, "it's there: not again");

        // built again (another size or finish): the same page and row, also from under the phone's card, which takes the highlight
        p = new PagesProbe(); p.go("music"); p.row(SettingsIndex.NOW_PLAYING).requestFocus(); p.phoneReturnFocus = View.focused; View.focused = null; V.size = 117;
        p = again(p, "look"); is("layout music", p.page + " " + p.topic, "a restore from the phone: the short page you were on"); is(SettingsIndex.NOW_PLAYING.title(), at(), "and its row");
        p.phoneReturnFocus = new View(); View.focused = null; V.size = 100; // that row was drawn again under the card
        p = again(p, "look"); is("layout music", p.page + " " + p.topic, "still that page"); is(SettingsIndex.NOW_PLAYING.title(), at(), "the row by its name");
        p.press(BACK); V.size = 117; p = again(p, "look"); is("layout null", p.page + " " + p.topic, "from a category's own page"); is(t("music").tag(), at(), "on its row");
        p.press(LEFT); V.size = 100; p = again(p, "device"); is("device null", p.page + " " + p.topic, "from the page list: where Settings was left"); is("device", at(), "in the page list");
        is(false, p.rebuiltNow(), "nothing changed: it stays");

        // a screen reader presses a page's name while a short page is open, without the highlight there first
        p.go("clock"); p.first().requestFocus(); View name = p.railCatViews.get("layout"); name.click.on(name); is("layout null", p.page + " " + p.topic, "its own category: the subjects again"); is(t("clock").tag(), at(), "on the row it came from");
        p.go("clock"); p.first().requestFocus(); name = p.railCatViews.get("device"); name.click.on(name); is("device null", p.page + " " + p.topic, "another one");
        is(0, View.lost, "no page ever took the highlight away with a row");
        System.out.println("PASS: " + count + " checks of the short pages, hidden rows, your place and Search in Settings");
    }
}
'''

one = lambda s: settings_source[settings_source.index(s):settings_source.index("\n", settings_source.index(s))]
whole = lambda s: settings_source[settings_source.index(s):settings_source.index(";\n", settings_source.index(s)) + 2] # a constant
listener = settings_source[settings_source.index("        root.getViewTreeObserver().addOnGlobalFocusChangeListener("):]
listener = listener[:listener.index("        });\n") + len("        });\n")]
page_methods = "\n".join([whole("    private static final int" + s) for s in [" ROW =", "[] ATMOSPHERES =", "[] POSTER_LABELS =", "[] SPOT_TYPES =", "[] DOCK_SHAPES =", "[] AMBIENT_AFTER ="]]
    + [method(settings_source, "    " + s + "(") for s in ["private String place", "@Override public void onBackPressed", "private void openFor", "private void selectCategory", "private void open", "private void openTopic",
        "private void closeTopic", "private static String topicTitle", "private void buildDetail", "private void buildDetailRows", "private void buildTopic", "private CharSequence topicValue",
        "private static String is", "private String onOff", "private void buildTopicRows", "private void topicRow", "private String wayOut", "private LinearLayout rowBox", "private void wireRailCategory",
        "private boolean stepRailFocus", "private void focusRailCategory", "private void show", "private void enterPage", "private void focusRow", "private View first", "private View findFocusable", "private void collectFocusables",
        "private View findByTagPrefix", "private void wireDetailRowKeys", "private void jumpTo", "private View findRow", "private static String[] atmoNames", "private static String[] sizeNames", "private static String[] posterLabelNames",
        "private static String[] spotTypeNames", "private static String[] spotRatingNames", "private static String[] spotSpeedNames", "private static String[] dockShapeNames", "private static String[] ambientNames",
        "private static String[] ambientMusicNames", "private int ambientMusic", "private boolean ambientOn", "static String[] songTopLabels", "private void buildSizeMotion", "private void buildDock", "private void buildShelfRows",
        "private void buildClockWeather", "private void buildMusic", "private void buildAmbient", "private void buildSpotlight", "private void buildForYou", "private void buildLanguageRegion", "private void buildAddons",
        "private void buildSources", "private void buildLiveTv", "private void buildDevice", "private void buildTweaks", "static int indexOf", "private static int indexOf"]])
# the two pages of tiles aren't run here: that each builds the settings the map gives it, in that order
for name, wanted in {"buildLook": "FINISH THEME ART_COLOURS ICON_PACK", "buildBackdrop": "ATMOSPHERE BACKDROP WALLPAPERS EVENING BRIGHT"}.items():
    body, at = method(settings_source, "    private void %s(" % name).replace('"Theme:"', "SettingsIndex.THEME"), -1
    for d in wanted.split():
        now = body.index("SettingsIndex.%s" % d)
        assert now > at, "%s: %s in its place" % (name, d)
        at = now
    assert set(re.findall(r"SettingsIndex\.([A-Z_]+)", body)) == set(wanted.split()), name + " builds another page's setting"
playlist = (root / "launcher/src/com/vesper/home/Playlist.java").read_text(encoding="utf-8")
offered = playlist[playlist.index("    static boolean offered("):playlist.index("    /** Which are set, for {@link #offered}. */")]
storage, reading = method(settings_source, "    private void buildStorageRows("), method(settings_source, "    private void measureStorage(")
starts = settings_source[settings_source.index("        final String back = reopenOn,"):settings_source.index("        root.getViewTreeObserver().addOnGlobalFocusChangeListener(")]
for line in ["if (backPage != null) page = backPage;", "open(page, backTopic);", "if (backPage == null) focusRailCategory(page);", "if (backPage != null) {\n            focusRow(back);"]: assert settings_source.count("        " + line) == 1, line
pages = STUBS.replace("//OFFERED", offered).replace("//STORAGE", storage[storage.index("        if (!usageAccess()) {"):storage.rindex("}")]).replace("//MEASURE", reading[reading.index("        final int ticket"):reading.index("        final android.content.Context")])
pages = pages.replace("//REBUILT", method(settings_source, "    private boolean rebuilt(").replace("boolean rebuilt(", "boolean rebuiltNow(")).replace("//START", starts)
pages = pages.replace("//LISTENER", listener).replace("//WALLPAPERS", one("refreshers.add(() -> show(wallpapersRow,")).replace("//METHODS", page_methods)
with tempfile.TemporaryDirectory(prefix="vesper-pages-probe-") as work:
    folder = Path(work)
    (folder / "PagesProbe.java").write_text("package com.vesper.home;\nimport java.util.*;\n" + pages + resources(), encoding="utf-8")
    shutil.copy(root / "launcher/src/com/vesper/home/SettingsIndex.java", folder / "SettingsIndex.java")
    subprocess.run([javac, "-nowarn", "-encoding", "UTF-8", "-d", ".", "PagesProbe.java", "SettingsIndex.java"], cwd=folder, check=True)
    subprocess.run([java, "-Dfile.encoding=UTF-8", "com.vesper.home.PagesProbe"], cwd=folder, check=True)
