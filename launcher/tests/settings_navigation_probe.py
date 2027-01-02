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
        static final int WRAP=-2; static final Object MED=null, REG=null;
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
    static class Row extends LinearLayout { TextView val; void value(TextView v) {val=v;} }
    LinearLayout rowBase(String title,String subtitle,boolean personal) {return new Row();}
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
    forms = {n: dict(re.findall(r'<item quantity="(\w+)">(.*?)</item>', b, re.S)) for n, b in re.findall(r'<plurals name="(\w+)">(.*?)</plurals>', xml, re.S)}
    r = "final class R {\n static final class string {\n" + "".join("  static final int %s = %d;\n" % (n, i) for i, (n, _) in enumerate(texts, 1)) + " }\n"
    r += " static final class plurals {\n" + "".join("  static final int %s = %d;\n" % (n, i) for i, n in enumerate(plurals, 9001)) + " }\n}\n"
    halves = [texts[i:i + 400] for i in range(0, len(texts), 400)] # one method can't hold them all
    tr = "final class Tr {\n static final java.util.List<String> T = new java.util.ArrayList<>(java.util.Arrays.asList(\"\"));\n"
    tr += "".join(" private static void t%d() {%s}\n" % (i, "".join("T.add(%s);" % quote(t) for _, t in h)) for i, h in enumerate(halves))
    tr += " static { %s }\n" % " ".join("t%d();" % i for i in range(len(halves)))
    tr += " static String t(int id) { return T.get(id); }\n static String en(int id) { return T.get(id); }\n"
    tr += ' static String s(int id, Object... a) { return a.length == 0 ? T.get(id) : String.format(T.get(id), a); }\n static String n(int id, int n) { return n + "x"; }\n'
    tr += " static String n(int id, int n, Object... a) { List<Object> all = new ArrayList<>(Arrays.asList((Object) n)); all.addAll(Arrays.asList(a)); switch (id) {" + "".join(" case %d: return String.format(n == 1 ? %s : %s, all.toArray());" % (i, quote(unescape(forms[n].get("one", ""))), quote(unescape(forms[n]["other"]))) for i, n in enumerate(plurals, 9001)) + " default: return null; } }\n}\n"
    return r + tr


STUBS = r'''
class KeyEvent {
    static final int ACTION_DOWN = 0, KEYCODE_DPAD_UP = 19, KEYCODE_DPAD_DOWN = 20, KEYCODE_DPAD_LEFT = 21, KEYCODE_DPAD_RIGHT = 22;
    int again; int getAction() { return ACTION_DOWN; } int getRepeatCount() { return again; }
}
class View {
    static final int VISIBLE = 0, INVISIBLE = 4, GONE = 8;
    static View focused; // the highlight
    static int lost; // times the page took it away with a row, when Android picks a place of its own
    int visibility; boolean focusable, selected; Object tag; String name; /* as it reads */ ViewGroup parent; Click click; Has has; Keys keys;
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
    void addView(View v, Object p) { v.parent = this; kids.add(v); } void addView(View v, int i, Object p) { v.parent = this; kids.add(i, v); }
    void removeAllViews() { for (View v : kids) v.parent = null; if (focused != null && kids.contains(focused)) { focused = null; lost++; } kids.clear(); }
    int getChildCount() { return kids.size(); } View getChildAt(int i) { return kids.get(i); }
    void setGravity(int g) {}
}
class LinearLayout extends ViewGroup { static class LayoutParams { LayoutParams(int w, int h) {} LayoutParams(int w, int h, float f) {} } }
class Row extends LinearLayout { Row(Object c) {} }
class TextView extends View { void setSingleLine(boolean b) {} CharSequence text = ""; int colour; CharSequence getText() { return text; } void setText(CharSequence t) { text = t; } void setTextColor(int c) { colour = c; } }
class ScrollView { void scrollTo(int x, int y) {} }
class Gravity { static final int CENTER_VERTICAL = 0; }
class Toast { static final int LENGTH_LONG = 1, LENGTH_SHORT = 0; static Toast makeText(Object c, CharSequence t, int n) { return new Toast(); } void show() {} }
class Formatter { static String formatShortFileSize(Object c, long n) { return n + " GB"; } }
class V {
    static int size = 100; static int size(Object c) { return size; }
    static final int TEXT = 0, NORMAL = 100; static final String P_SIZE = "ui_size"; static int dp(float n) { return (int) n; } static float still(float n) { return n; }
    static final int[] SIZES = {87, 100, 117}; static int cinemaAccent() { return 0; }
    static Object shape(int a, int b, int c) { return null; } static Object cinemaSurface(boolean a, int b) { return null; }
    static TextView text(Object c, String t, float s, int w, int col) { TextView v = new TextView(); v.text = t; return v; } static void ellipsize(TextView t) {} static void unclip(View v) {}
}
class Intent { int part; Intent(String a) {} Intent(Object a, Class<?> b) {} void removeExtra(String k) {} }
class GuideActivity {}
class Settings { static final String ACTION_SETTINGS = "", ACTION_WIFI_SETTINGS = ""; static class Global { static String getString(Object r, String k) { return null; } } }
/** What comes a moment later waits until you say so. */
class Main { static List<Runnable> soon = new ArrayList<>(); static int posts; static void removeCallbacks(Runnable r) { soon.remove(r); } static void post(Runnable r) { posts++; r.run(); } static void postDelayed(Runnable r, long ms) { PagesProbe.wait = ms; soon.add(r); } static void later() { List<Runnable> all = soon; soon = new ArrayList<>(); for (Runnable r : all) r.run(); } }
/** Work off the main thread: at once, or when you say so. */
class Off { static List<Runnable> held; void execute(Runnable r) { if (held == null) r.run(); else held.add(r); } static void go() { List<Runnable> all = held; held = null; for (Runnable r : all) r.run(); } }
class U {
    static final Off IO = new Off(), HERE = IO;
    static void go(Off lane, Runnable job, Runnable lost) { lane.execute(job); }
    static final Main MAIN = new Main(); static final Object REG = null; static final int WRAP = -2, MATCH = -1;
    static final String P_SPOT_TYPE = "a", P_SPOT_MIN_RATING = "b", P_HERO_SECS = "c", P_SPOT_REFRESH = "d", P_SPOT_MIX_FY = "e", P_FY_ON = "f", P_GAMES = "games_today",
            P_HERO_FILL = "g", P_OPENED = "op", P_LIVE_HOME = "h", P_ATMOSPHERE = "at", P_POSTER_LABELS = "pl", P_CINEMA_DOCK = "dock", P_DOCK_SHAPE = "ds", P_APPS_FIRST = "af", P_MINIMAL = "mm", P_HDMI_BUTTON = "hd",
            P_ONE_SHELF = "os", P_LIST_SHELVES = "ls", P_SERVICES = "sv", P_SEE_ALL_FIRST = "sa", P_TEMP_F = "tf", P_CLOCK_24H = "c24", P_CLOCK_DATE = "cd", P_AMBIENT_MIN = "am", P_AMBIENT_ART = "aa",
            P_AMBIENT_CLOCK = "ac", P_AMBIENT_COVER = "cover", P_AMBIENT_REST = "rest", P_REDUCED_MOTION = "rm", P_WHOLE_CARDS = "wc", P_INTRO = "in";
    static int s(float n) { return (int) n; } static int alpha(int c, float a) { return c; }
    static Object llp(int w, int h, int l, int t, int r, int b) { return null; }
    static LinearLayout row(Object c) { return new LinearLayout(); } static LinearLayout col(Object c) { return new LinearLayout(); }
    static boolean isXgimi() { return PagesProbe.xgimi; }
    static Prefs prefs(Object c) { return PagesProbe.prefs; }
    static boolean isValidNextDnsId(String s) { return true; }
    static String playerPkg(Object c) { return ""; } static final String STREMIO = "stremio", JELLYFIN = "jellyfin"; static String plays = ""; static String playerLabel(Object c, String p) { return p.substring(0, 1).toUpperCase() + p.substring(1); } static final List<String> players = new ArrayList<>(); static List<String> installedPlayerPkgs(Object c) { return players; }
}
class Prefs {
    final Map<String, Object> m = new HashMap<>();
    int getInt(String k, int d) { return m.containsKey(k) ? (Integer) m.get(k) : d; }
    boolean getBoolean(String k, boolean d) { return m.containsKey(k) ? (Boolean) m.get(k) : d; }
    String getString(String k, String d) { return m.containsKey(k) ? (String) m.get(k) : d; }
    Prefs edit() { return this; } Prefs putString(String k, String v) { m.put(k, v); return this; } void apply() {}
}
class Glyphs { static Object appIcon(Object c, String p, int s) { return null; } static CharSequence with(Object i, CharSequence t) { return t; } }
class Motion { static float tv = 1f; static boolean reduced(PagesProbe p) { return p.prefs.m.containsKey(U.P_REDUCED_MOTION) ? p.prefs.getBoolean(U.P_REDUCED_MOTION, false) : tv == 0f; } }
class Rest { static final int NEVER = 0, HOUR = 1, NIGHT = 2; }
class SpotSource { static boolean own; static boolean own(Object c) { return own; } static String name(Object c) { return own ? "Mine" : "Vesper"; } }
class Folders { static boolean any(Object c) { return true; } static class Shelf { String title = "Studios"; } static class Kept { List<Shelf> shown = new ArrayList<>(), shelves = shown, inClassic = shown; } static Kept load(Object c) { return new Kept(); } }
/** A backup put back. */
class Backup { static int restores; static int restoreGeneration() { return restores; } }
class HomeActivity { static int told; static void accountChanged() { told++; } static boolean hasHdmiInput(Object c) { return true; } }
class Weather { static boolean fahrenheit(String c) { return false; } static String locationValue(Object p) { return "Automatic"; } }
class TextUtils { static String join(String s, List<String> l) { return String.join(s, l); } }
class AvatarArt { static class AvatarView extends View { AvatarView(Object c) {} void bind(Object c, Profiles.Profile p) {} void setRing(boolean b) {} } }
/** The people in Vesper; none until one is added, and then the TV's own is the first. */
class Profiles {
    static final String DEFAULT_ID = "p1"; static final int MAX_PROFILES = 6; static List<Profile> all = new ArrayList<>();
    static class Profile { String id, name; int color; Profile(String i, String n, int c) { id = i; name = n; color = c; } }
    static List<Profile> list(Object c) { return all.isEmpty() ? new ArrayList<>(Arrays.asList(new Profile("p1", "You", 1))) : new ArrayList<>(all); }
    static int rev; static int revision(Object c) { return rev; }
    static boolean hasProfiles(Object c) { return !all.isEmpty(); } static int on; static Profile active(Object c) { return list(c).get(on); } static String activeId(Object c) { return active(c).id; }
    static Profile add(Object c, String n, int color, String a) { if (list(c).size() >= MAX_PROFILES) return null; all = list(c); Profile p = new Profile("p" + (all.size() + 1), n, color); all.add(p); return p; }
    static boolean update(Object c, String id, String n, Integer color, String a) { for (Profile p : all) if (p.id.equals(id)) { p.name = n; if (color != null) p.color = color; return true; } return false; }
    static void people(String... names) { all = new ArrayList<>(); for (String n : names) all.add(new Profile("p" + (all.size() + 1), n, 1)); }
}
class NuvioAccount {
    static class Pass { final String user, email; Pass(String u) { user = u; email = u + "@example.com"; } }
    static class Person { final String id, name; final int color; boolean pin; Person(String i, String n, int c, boolean p) { id = i; name = n; color = c; pin = p; } }
    static Pass kept; static boolean down; static List<Person> there = new ArrayList<>(); static Pass pass(Object c) { return kept; }
    /** "Sam", or "Eli!" for one with a PIN; the number is its place. */
    static void nuvio(String... names) { there = new ArrayList<>(); for (String n : names) there.add(new Person("n" + (there.size() + 1), n.replace("!", ""), 7 + there.size(), n.endsWith("!"))); }
}
/** What OneList.java does, without its list: one_list_probe has the real one. */
class OneList {
    static final Set<String> on = new TreeSet<>(); static final Map<String, Integer> saved = new HashMap<>();
    static boolean on(Object c, String p) { return on.contains(p); } static int along(Object c, String p) { return saved.containsKey(p) ? saved.get(p) : 0; }
    static void start(Object c, String p) { on.add(p); } static void stop(Object c, String p) { on.remove(p); }
}
class NuvioConnect {
    static boolean tracked(Object c) { return Tracker.of(c, "p1") != null; }
    static final int OFF = 0, ON = 1, SIGN_IN = 2, WHO = 3, OPEN = 0, PIN = 1, GONE = 2; static int looked; static String user; static boolean ended;
    static class Link { String id, name; int state; Link() {} Link(NuvioAccount.Person p) { id = p.id; name = p.name; } } static Map<String, Link> links = new LinkedHashMap<>();
    interface Got { void got(List<NuvioAccount.Person> all); } interface Done { void done(int what); }
    static int status(Object c) { return user == null ? OFF : ended || NuvioAccount.kept == null ? SIGN_IN : links.isEmpty() ? WHO : ON; } static Map<String, Link> links(Object c) { return new LinkedHashMap<>(links); }
    static void choose(Object c, String person, NuvioAccount.Person p) { if (p != null) links.values().removeIf(l -> l.id.equals(p.id)); links.remove(person); if (p != null) links.put(person, new Link(p)); HomeActivity.accountChanged(); }
    static void disconnect(Object c) { links.clear(); user = null; NuvioAccount.kept = null; HomeActivity.accountChanged(); }
    static void lookAll(Object c, Done d) { looked++; if (d != null) d.done(1); } static int mine; static void look(Object c, boolean now, Done d) { is(true, now); mine++; d.done(1); } static void is(boolean a, boolean b) { if (a != b) throw new AssertionError("at once"); }
    static Got later; static boolean slow; static final Off ONE = new Off();
    static void people(Object c, Got g) { if (slow) { later = g; return; } List<NuvioAccount.Person> all = NuvioAccount.down || ended ? null : new ArrayList<>(NuvioAccount.there); if (all != null) for (Link l : links.values()) { NuvioAccount.Person p = find(all, l.id); l.state = p == null ? GONE : p.pin ? PIN : OPEN; } g.got(all); }
    //GUESS
    //ADD
    static Link link(Object c, String person) { return links.get(person); }
    static String now() { String s = ""; for (String k : new TreeSet<>(links.keySet())) s += k + "=" + links.get(k).name + " "; return s.trim(); }
}
class Bitmap { final String link; Bitmap(String l) { link = l; } }
class QrCode { static Bitmap toBitmap(String t, int px) { return new Bitmap(t); } }
class PhoneSetup { void stop() {} }
/** The setup, which setup_probe has as it is: here only what was asked, and how it says that things are. */
class Setup { static final int KEY = 1, WATCH = 2, NUVIO = 3, HOME = 4, NEWS = 5, STREMIO = 6, JELLYFIN = 7, SITES = 8, SOMEONE = 9, SITE = 10; static class Tv { boolean shares, stremio, jellyfin; String list = "x"; } static Tv tv = new Tv(); static Tv look(Object c) { return tv; } static List<String> onHome(List<Nuvio.Source> all) { List<String> l = new ArrayList<>(); for (Nuvio.Source x : all) l.add(x.pkg); return l; } static String apps(Object c, List<String> home) { return "Connected: " + home; } static String app(Object c, String app, boolean home) { return home ? "On Home" : app.equals(U.plays) ? "Plays your films" : null; } static String pictures(Object c) { return "From TMDB"; } static String people(Object c) { return "Only you"; } static String homeButton(Object c) { return "Opens Vesper"; } static boolean bad; static boolean keyless(Object c) { return bad || !PagesProbe.tmdb; } }
class SetupActivity { static Intent intent(Object c, int part) { Intent i = new Intent(""); i.part = part; return i; } static Intent someone(Object c, String person) { Intent i = intent(c, Setup.SOMEONE); PagesProbe.about = person; return i; } }
/** What Tracker.java does, without a service: simkl_probe and mdblist_probe have the real one, setup_probe the page with the code. */
class Tracker {
    static final Tracker SIMKL = new Tracker("Simkl", "simkl.com"), MDBLIST = new Tracker("MDBList", "mdblist.com"), ALL[] = {SIMKL, MDBLIST};
    final String name, site; Tracker(String n, String s) { name = n; site = s; } boolean here; final Set<String> on = new TreeSet<>(), over = new TreeSet<>();
    static Tracker of(Object c, String p) { for (Tracker t : ALL) if (t.on.contains(p)) return t; return null; }
    boolean here() { return here; } int status(Object c, String p) { return !on.contains(p) ? 0 : over.contains(p) ? 2 : 1; } void forget(Object c, String p) { on.remove(p); over.remove(p); }
}
class Nuvio { static class Source { final String pkg; Source(String p) { pkg = p; } } } class Opened { static boolean allowed; static boolean allowed(Object c) { return allowed; } }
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
class Screen { static final int RESULT_FIRST_USER = 1; int left; public void onBackPressed() { left++; } }
class Card {
    interface Pick { void pick(int which); } interface Said { void said(boolean yes); }
    boolean open; String title, message, note, line; List<String> options = new ArrayList<>(); int at; int[] colors; Pick pick; Said done;
    boolean handleBack() { boolean was = open; open = false; Said d = done; done = null; if (was && d != null) d.said(false); return was; } boolean isOpen() { return open; }
    void show(String t, String m, String[] o, int danger, Pick p) { open = true; title = t; message = m; options = Arrays.asList(o); pick = p; note = null; done = null; }
    void showPeople(String t, String m, String[] o, int[] c, String n, int focus, Pick p) { show(t, m, o, -1, p); note = n; at = focus; colors = c; }
    void confirm(String t, String m, String yes, Runnable r) { show(t, m, new String[] {yes, Tr.s(R.string.cancel)}, -1, w -> { if (w == 0) r.run(); }); }
    static int asked; /** A question with what it would do now under it; Back is no. */
    void ask(String t, String m, String line, String n, String yes, String no, Said done) { asked++; show(t, m, new String[] {yes, no}, -1, w -> { Said d = this.done; this.done = null; d.said(w == 0); }); note = n; this.line = line; this.done = done; }
    /** OK on this one; the card is gone before it acts, as the real one. */
    void ok(String o) { int i = options.indexOf(o); if (i < 0) throw new AssertionError("no " + o + " in " + options); open = false; if (pick != null) pick.pick(i); }
}

public class PagesProbe extends Screen {
    interface Text { CharSequence get(); } interface On { boolean get(); } interface Moved { void on(View was, View now); }
    static class Tree { void addOnGlobalFocusChangeListener(Moved m) { moved = m; } }
    static class Root { Tree getViewTreeObserver() { return new Tree(); } }
    static class Cat { final String id, label, subtitle; Cat(String i, int l, int s) { id = i; label = Tr.s(l); subtitle = Tr.s(s); } }
    static final Cat[] CATS = {new Cat("look", R.string.page_look, R.string.page_look_about), new Cat("layout", R.string.page_layout, R.string.page_layout_about),
            new Cat("spotlight", R.string.page_spotlight, R.string.page_spotlight_about), new Cat("sources", R.string.page_sources, R.string.page_sources_about),
            new Cat("device", R.string.page_device, R.string.page_device_about), new Cat("backup", R.string.page_backup, R.string.page_backup_about)}, MORE = {new Cat("setup", R.string.page_setup, R.string.page_setup_about), new Cat("profiles", R.string.page_profiles, R.string.page_profiles_about)};
    static Cat findCategory(String id) { for (Cat[] all : new Cat[][] {CATS, MORE}) for (Cat c : all) if (c.id.equals(id)) return c; throw new AssertionError("no category " + id); }
    static Moved moved; static boolean xgimi, recs = true, saver; static final Prefs prefs = new Prefs();
    static final String TVREC = "rec", P_LAST_PAGE = "settings_page";
    final Root root = new Root(); final LinearLayout list = new LinearLayout(), rail = new LinearLayout(); final ScrollView scroll = new ScrollView();
    final List<Runnable> refreshers = new ArrayList<>(); final List<Object> sectionHeaders = new ArrayList<>(); final Map<View, String> rowHelp = new HashMap<>();
    final TextView helpText = new TextView(), paneHint = new TextView(), railSystemBtn = new TextView(), railSleepBtn = new TextView(), drawerTitle = new TextView(), detailSubtitle = new TextView(), crumb = new TextView();
    final Map<String, String> places = new HashMap<>(); final Map<String, View> railCatViews = new LinkedHashMap<>(); final List<View> railFocusOrder = new ArrayList<>();
    Object statusValue, statusRow; Card whatsNew, glassMenu = new Card(); Object avatarOverlay; Shown phoneOverlay; void closeAvatarOverlay() {} PhoneSetup phoneSetup; Runnable phoneHintTick; static int closed = -1; void closePhoneSetup() { closed = Main.posts; if (phoneHintTick != null) Main.removeCallbacks(phoneHintTick); phoneOverlay = null; if (phoneSetup != null) { phoneSetup.stop(); phoneSetup = null; } } static long wait; boolean front = true; boolean hasWindowFocus() { return front; } boolean overlayOpen() { return glassMenu.open || phoneOverlay != null; }
    static class Shown extends View { boolean awake; String reads; Bitmap qr; TextView[] buttons; void setKeepScreenOn(boolean b) { awake = b; } } Shown code() { return phoneOverlay; }
    TextView qrCard(String name, String what, Bitmap qr, String line, float size, String more, TextView... b) { phoneOverlay = new Shown(); code().reads = name + " | " + what + " | " + line + " | " + more; code().qr = qr; code().buttons = b; return null; }
    TextView modalButton(String label, Runnable r) { TextView t = new TextView(); t.text = label; t.setOnClickListener(v -> r.run()); return t; }
    boolean rebuilding; String page = "layout", topic, said; int rebuilt;
    PagesProbe() {
        View.focused = null;
        //LISTENER
        for (Cat c : CATS) { LinearLayout row = new LinearLayout(); row.focusable = true; row.tag = c.id; rail.addView(row, null); wireRailCategory(row, c); }
        for (Cat c : MORE) { LinearLayout row = new LinearLayout(); row.focusable = true; row.tag = c.id; rail.addView(row, null); railCatViews.put(c.id, row); } // the two whose pages aren't walked here
        open(page, null); focusRailCategory(page);
    }
    View getCurrentFocus() { return View.focused; } boolean isInDetail(View v) { return isDescendantOf(v, list); }
    void build(boolean top) { Object tag = View.focused == null ? null : View.focused.tag; open(page, topic); focusRow(tag instanceof String ? (String) tag : null); }
    static boolean tmdb = true; int phones; boolean hasTmdbKey() { return tmdb; } void showPhoneSetup() { phones++; } static final List<String> heads = new ArrayList<>(); static final int ROW_IN = 10; static LinearLayout.LayoutParams asRows(int w, float above, float under) { return new LinearLayout.LayoutParams(w, U.WRAP); } void section(String t) { heads.add(t); } static TextView settingsText(Object c, String t, int s, int col, Object f) { return new TextView(); } void focusStyle(View r, TextView... t) {}
    void buildRail() {} void updateRailSelectionStyle() {} void updatePeekMode() {} boolean rebuilt() { rebuilt++; return false; }
    void buildProfiles() {} void buildBackupUpdates() { action(SettingsIndex.TMDB_KEY, null, null); }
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
    LinearLayout action(String title, String help, Text t, Runnable r) { return action(title, help, t, r, false, true); }
    final Map<Object, Text> values = new HashMap<>();
    LinearLayout action(String title, String help, Text t, Runnable r, boolean personal, boolean opens) { LinearLayout row = rowBase(title, help); values.put(row, t); row.name = title; row.setOnClickListener(v -> r.run()); return row; }
    /** The page as it reads: "Alex: Sam". */
    String reads() { String s = ""; for (View v : list.kids) if (v.tag != null && !("" + v.tag).startsWith("one:")) s += (s.isEmpty() ? "" : " | ") + (v.name != null ? v.name : v.tag) + (values.get(v) == null ? "" : ": " + values.get(v).get()); return s; }
    PagesProbe on(String row) { View v = named(row); if (v != null) v.requestFocus(); else focusRow(row); is(row, at(), "there's a row " + row); return press(OK); }
    View named(String row) { for (View v : list.kids) if (row.equals(v.name)) return v; return null; }
    LinearLayout choice(SettingsIndex.Def d, String key, int def, int[] v, String[] l) { is(v.length, l.length, "a name for every value of " + d.id); return rowBase(d.title(), ""); }
    boolean gamesHere() { return true; }
    View toggle(SettingsIndex.Def d, String key, boolean def) { return rowBase(d.title(), ""); }
    View toggle(String title, String help, String key, boolean def) { return switchRow(title, help, () -> prefs.getBoolean(key, def), () -> prefs.m.put(key, !prefs.getBoolean(key, def)), false); } static final String P_HIDE_SETUP = "setup_hidden";
    View boolChoice(SettingsIndex.Def d, String key, boolean def, String off, String on) { return rowBase(d.title(), ""); }
    View switchRow(String title, String help, On on, Runnable r, boolean personal) { return action(title, help, () -> on.get() ? "On" : "Off", r, personal, false); } int switchFill() { return 1; }
    /** Who has One Watchlist with Nuvio, as the switches say. */
    String ones() { String s = ""; for (View v : list.kids) if (v.tag != null && ("" + v.tag).startsWith("one:")) s += (s.isEmpty() ? "" : " | ") + v.name + ": " + values.get(v).get(); return s; }
    void flip(String who) { for (View v : list.kids) if (v.tag != null && ("" + v.tag).startsWith("one:") && who.equals(v.name)) { v.requestFocus(); press(OK); return; } throw new AssertionError("no switch for " + who + ": " + ones()); }
    TextView arrow() { return new TextView(); }
    /** Back from another screen: a window without a highlight gives it to the first thing, before what was put off gets its turn. */
    void returned() { soon = new ArrayList<>(); asked(); if (View.focused == null) open("profiles", null); List<Runnable> all = soon; soon = null; for (Runnable r : all) r.run(); } List<Runnable> soon;
    void cancelPendingFocus() { if (soon != null) soon.clear(); } void postFocus(View host, Runnable r) { if (soon == null) r.run(); else soon.add(r); } void say(String s, int n) { said = s; }
    static String words(View v) { String s = v instanceof TextView ? ((TextView) v).text + " " : ""; if (v instanceof ViewGroup) for (View k : ((ViewGroup) v).kids) s += words(k); return s; }
    static final Tracker simkl = Tracker.SIMKL, mdb = Tracker.MDBLIST;
    String device() { return "hdmi collections games" + (xgimi ? " xgimi" : "") + (simkl.here ? " simkl" : "") + (mdb.here ? " mdb" : ""); }
    static String dot(String... p) { return String.join(" · ", p); }
    static boolean isDescendantOf(View v, View p) { for (; v != null; v = v.parent) if (v == p) return true; return false; }
    // what the rows do and say, not looked at here
    void pickSpotSource() {} void pickContentLang() {} void pickContentRegion() {} void pickSecondRegion() {} void addonsMenu() {} void pickShelfLists() {} void pickCollections(int n) {} void pickClassicCollection() {} void collectionsByPhone() {} boolean servicesShelf() { return true; } void chooseWeatherLocation() {}
    String contentLangLabel() { return "English"; } String contentRegionLabel() { return "Belgium"; } String secondRegionLabel() { return ""; } String addonsLabel() { return "None"; } String shelfListsLabel() { return "None"; }
    CharSequence playerChoiceLabel() { return "Auto"; } void pickPlayerChoice() {} String fillAppsLabel() { return ""; } void pickFillApps() {} final List<View> sourceViews = new ArrayList<>(); void buildSourceRows() {} String sourcesOf; final List<Nuvio.Source> sources = new ArrayList<>(); boolean sourcesKnown; String sourceChoice() { return ""; } int reads; void updateConnectionStatus() { reads++; } void buildNuvioStatus() { action(SettingsIndex.CW_ACCESS, null, null); }
    String liveOpensLabel() { return ""; } void pickLiveOpens() {} void startActivity(Intent i) {} String playlistHelp(Playlist p) { return ""; } CharSequence playlistValue(Playlist p) { return ""; } void playlistMenu(Playlist p) {}
    void installLiveTv() {} String hiddenItemsLabel() { return "None"; } void openHiddenItemsMenu() {}
    void shelfOrderRow() { action(SettingsIndex.SHELF_ORDER, null, null); } String shelfOrderNames() { return "Watchlist · Services"; }
    int songTop() { return 0; } void songTopRow(SettingsIndex.Def d) { action(d, null, null); } void ambientMusicRow(SettingsIndex.Def d) { action(d, null, null); }
    boolean ambientIsScreensaver() { return saver; } String screensaverValue() { return "Vesper"; } void tvScreensaver() {}
    static boolean fire; boolean fireTv() { return fire; } int computer; void fireTvHomeButton() { computer++; } String rowHelp(SettingsIndex.Def d) { return ""; } boolean vesperIsHome() { return true; } boolean vesperA11yOn() { return true; }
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
    String camePage, cameTopic; static String reopenOn, reopenPage, reopenTopic; static Map<String, String> reopenPlaces; static final String EXTRA_PAGE = "", EXTRA_ROW = "", EXTRA_PHONE_SETUP = "";
    Intent getIntent() { return null; } Object getApplicationContext() { return null; } boolean isFinishing() { return false; } boolean destroyed; boolean isDestroyed() { return destroyed; } void recreate() { recreated++; }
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
    boolean dnsOn() { return false; } Object getContentResolver() { return null; } static String otherDns(String a, String b) { return null; } String vespersDns(String host) { return ""; }
    void confirmRun(String a, String b, java.util.function.Supplier<String> c, On d, Runnable e) {}
    static final String NEXTDNS = "", DNS_BACK = "", POWER_BACK = "", ANIMATION_BACK = ""; boolean fullOff() { return false; } boolean fastAnim() { return false; } void ours(String w, boolean on) {} boolean googleHomeHere() { return false; } boolean installed(String p) { return true; } boolean enabled(String p) { return true; }
    static boolean withRecommendations(boolean g, boolean i) { return recs; }
    // over to the setup, and back
    /** Out of sight nothing has the highlight; in sight again, Android puts it on the first thing in Settings: Profiles, which opens its page. */
    final View sheet = new View() { void setVisibility(int v) { visibility = v; if (v != VISIBLE) focused = null; else if (focused == null && !rebuilding) open("profiles", null); } }, behind = new View(); final Glass drawerGlass = new Glass(); static class Glass { void setGlassTint(int c) {} } boolean peekActive; int accent; int glassTint(boolean p) { return 0; } void themeAgain() {}
    static final List<Integer> asks = new ArrayList<>(); void startActivityForResult(Intent i, int r) { is(REQ_SETUP, r, "Settings knows it again"); asks.add(i.part); }
    /** What was asked since the last time. */
    static String about; Profiles.Profile looks; void showAvatarPicker(Profiles.Profile p) { looks = p; } interface NameCb { void onName(String n); } NameCb named; void promptProfileName(String t, String was, NameCb cb) { named = cb; }
    static String asks() { String s = asks.toString(); asks.clear(); return s; }
    /** Connected, as the setup leaves it: "p1=Alex". */
    static void link(String... who) { NuvioAccount.kept = new NuvioAccount.Pass("me"); NuvioConnect.user = "me"; NuvioConnect.ended = false; NuvioConnect.links.clear(); for (String s : who) for (NuvioAccount.Person q : NuvioAccount.there) if (s.endsWith("=" + q.name)) NuvioConnect.links.put(s.substring(0, 2), new NuvioConnect.Link(q)); is(who.length, NuvioConnect.links.size(), "everyone is there"); }
    //METHODS

    static int count;
    static void is(Object want, Object got, String what) { count++; if (!Objects.equals(want, got)) throw new AssertionError(what + ": expected " + want + ", got " + got); }
    static String at() { return View.focused == null ? "nowhere" : View.focused.name != null ? View.focused.name : String.valueOf(View.focused.tag); }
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
    View row(SettingsIndex.Topic t) { return list.kids.get(0); }
    boolean has(SettingsIndex.Def d) { for (View v : list.kids) if (of(d, v)) return true; return false; }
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
        is("[device.home_screen, device.remote, device.bedtime, device.uninstall, backup.phone, sources.tmdb_key, backup.auto_update, backup.whats_new, backup.about, profiles.add, profiles.wake, device.system, rail.sleep]",
                direct.toString(), "right on their category's page, or in the page list");
        is(85, SettingsIndex.defs().size(), "none got lost"); is(72, seen.size(), "on the short pages");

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
                is(t.holds.size() - 1, last + (t.id.equals("connections") && !simkl.here ? 2 : 0), "all of them: " + t.id); // the two services are the last there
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
            simkl.here = d == SettingsIndex.SIMKL; mdb.here = d == SettingsIndex.MDB; PagesProbe q = new PagesProbe(); q.photos = true; xgimi = d == SettingsIndex.POWER; prefs.m.put(U.P_AMBIENT_MIN, 5); prefs.m.put(U.P_CINEMA_DOCK, d != SettingsIndex.APPS_FIRST && d != SettingsIndex.MINIMAL);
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
        p.go("dock"); is(true, p.on(SettingsIndex.DOCK_SHAPE) && !p.on(SettingsIndex.APPS_FIRST) && !p.on(SettingsIndex.MINIMAL) && p.on(SettingsIndex.HDMI), "the Cinema Dock"); p.row(SettingsIndex.DOCK).requestFocus(); is(0, p.rebuilt, "nothing to build again");
        prefs.m.put(U.P_CINEMA_DOCK, false); p.refreshAll(); is(true, !p.on(SettingsIndex.DOCK_SHAPE) && p.on(SettingsIndex.APPS_FIRST) && p.on(SettingsIndex.MINIMAL), "Classic"); is(1, p.rebuilt, "Large goes with the dock: Settings looks at its size"); is(SettingsIndex.DOCK.title(), at(), "the highlight stays on the switch");
        p.go("shelves"); is(true, !p.on(SettingsIndex.ONE_SHELF) && !p.on(SettingsIndex.LIST_SHELVES) && p.on(SettingsIndex.SERVICES), "Classic's rows"); p.focusRow(null); is(SettingsIndex.SERVICES.title(), at(), "the first one there is");
        p.said = null; p.jumpTo(SettingsIndex.LIST_SHELVES); is(SettingsIndex.DOCK.title(), at(), "Search: One shelf at a time is hidden too, so to the dock"); is(SettingsIndex.ONE_SHELF.needs(), p.said, "and what to turn on");
        prefs.m.clear(); p.go("shelves"); is(true, p.on(SettingsIndex.ONE_SHELF) && p.on(SettingsIndex.LIST_SHELVES), "the dock's"); prefs.m.put(U.P_ONE_SHELF, false); p.refreshAll(); is(true, p.on(SettingsIndex.LIST_SHELVES), "a shelf for each list: with all of them at once too (after 1.10.1)"); prefs.m.put(U.P_CINEMA_DOCK, false); p.go("shelves"); is(false, p.on(SettingsIndex.LIST_SHELVES), "not in Classic"); prefs.m.clear();

        // the clock, Ambient and music
        p.go("clock"); is(true, p.on(SettingsIndex.TEMP_UNIT) && p.on(SettingsIndex.WEATHER_PLACE), "with the weather"); prefs.m.put("weather", false); p.refreshAll(); is(true, !p.on(SettingsIndex.TEMP_UNIT) && !p.on(SettingsIndex.WEATHER_PLACE) && p.on(SettingsIndex.CLOCK_24H), "without"); prefs.m.clear();
        p.go("ambient"); is(true, !p.on(SettingsIndex.AMBIENT_ART) && !p.on(SettingsIndex.AMBIENT_CLOCK) && !p.on(SettingsIndex.AMBIENT_REST) && p.on(SettingsIndex.SCREENSAVER), "Ambient never shows"); saver = true; p.refreshAll(); is(true, p.on(SettingsIndex.AMBIENT_ART) && p.on(SettingsIndex.AMBIENT_CLOCK), "it's the TV's screensaver");
        saver = false; prefs.m.put(U.P_AMBIENT_MIN, 5); p.refreshAll(); is(true, p.on(SettingsIndex.AMBIENT_ART) && p.on(SettingsIndex.AMBIENT_CLOCK) && p.on(SettingsIndex.AMBIENT_REST), "or after five minutes"); prefs.m.clear(); p.go("music"); is(true, p.on(SettingsIndex.AMBIENT_MUSIC), "While music plays is always there: what it waits for is on another page");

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

        // Nuvio Connect's page is one step further than the others: in from Connections, and Back goes there
        p = new PagesProbe(); p.go("connections"); p.first().requestFocus(); is("Nuvio Connect: Not connected", p.topicValue("connections"), "its row on Apps & Live TV says how it is"); is("Back Overview", p.wayOut(), "Connections is a short page as the others");
        p.open(p.page, "nuvio"); is("connections", p.topic, "off: there's nothing to land on, as when Settings is built again halfway"); is(true, SettingsIndex.topicOf(SettingsIndex.NUVIO_CONNECT) == t("connections") && !Arrays.asList(SettingsIndex.TOPICS).contains(SettingsIndex.NUVIO), "it has no row of its own on the category's page");
        // not connected: that's the setup's to ask, over Home; Settings steps aside and is up to date afterwards
        Card card = p.glassMenu; NuvioAccount.nuvio("Alex"); p.on("Nuvio Connect"); is("[3] connections false", asks() + " " + p.topic + " " + card.open, "the setup asks"); is("4 4", p.sheet.visibility + " " + p.behind.visibility, "nothing of Settings over its film");
        p.returned(); is("Nuvio Connect connections 0 0", at() + " " + p.topic + " " + p.sheet.visibility + " " + p.behind.visibility, "you stopped: as it was, on its row"); is("Nuvio Connect: Not connected", p.topicValue("connections"), "not connected");
        p.press(OK); link("p1=Alex"); Off.held = new ArrayList<>(); p.reads = 0; p.returned(); is(0, p.reads, "their lists are still coming"); Off.go(); is(1, p.reads, "in: what Continue watching comes from is read again"); is("Nuvio Connect: Connected", p.topicValue("connections"), "connected: that's what it says"); is("Nuvio Connect", at(), "on its row"); is(true, words(p.row(SettingsIndex.NUVIO_CONNECT)).contains(" Connected"), "the row too"); asks();
        p.press(OK); is("nuvio []", p.topic + " " + asks(), "connected: in"); is("Settings / Apps & Live TV / Connections", String.valueOf(p.crumb.text), "where you are"); is("Nuvio Connect", String.valueOf(p.drawerTitle.text), "its name"); is("This TV: Alex | Add someone else | Disconnect", p.reads(), "one row for the TV"); is("This TV", at(), "on it"); is("Back Connections", p.wayOut(), "where Back goes");
        p.press(DOWN, DOWN, DOWN, BACK); is("connections", p.topic, "there"); is("Nuvio Connect", at(), "on its row"); p.press(OK); is("Disconnect", at(), "in again: your place"); p.press(LEFT); is("sources", at(), "Left: the page list"); is(null, p.topic, "with the category's own page"); p.press(RIGHT); is(t("connections").tag(), at(), "Right: on the row of Connections"); p.press(OK, OK, BACK, BACK); is(t("connections").tag(), at(), "Back twice too"); p.press(BACK); is("sources", at(), "and out");
        p.go("nuvio"); p.on("Disconnect"); is("Continue watching comes from this TV again. What you saved in Vesper stays in your Watchlist. Nothing changes in Nuvio.", card.message, "asked first"); card.ok("Cancel"); is("p1=Alex", NuvioConnect.now(), "no"); p.press(OK); int before = HomeActivity.told; card.ok("Disconnect"); is(true, NuvioAccount.kept == null && NuvioConnect.now().isEmpty(), "yes: gone"); is(before + 1, HomeActivity.told, "and Home hears it"); is("connections Nuvio Connect", p.topic + " " + at(), "back on its row"); is("Nuvio Connect: Not connected", p.topicValue("connections"), "off");
        // connected on your own, and someone new in Nuvio since: they can come along, and only then this TV's Home has a name
        link("p1=Alex"); p.build(false); NuvioAccount.nuvio("Alex", "Sam", "Eli!"); p.on("Nuvio Connect"); p.named("This TV").requestFocus(); is("This TV: Alex | Add Sam: Only in Nuvio | Add someone else | Disconnect", p.reads(), "someone new in Nuvio"); is(false, Profiles.hasProfiles(null), "nobody here yet"); p.on("Add Sam"); card.ok("No, keep two lists"); is("p1=Alex p2=Sam", NuvioConnect.now(), "each their own"); is("Alex 7, Sam 8", Profiles.all.get(0).name + " " + Profiles.all.get(0).color + ", " + Profiles.all.get(1).name + " " + Profiles.all.get(1).color, "in their name and colour"); is("Sam", at(), "on the new one");
        Profiles.all.clear(); NuvioAccount.nuvio("Alex", "Sam"); link("p1=Alex"); p.go("connections"); p.on("Nuvio Connect"); p.on("This TV"); card.ok("Not linked"); is("connections Nuvio Connect: Choose who is who", p.topic + " " + p.topicValue("connections"), "nobody left there: that's the setup's to ask again"); NuvioConnect.disconnect(null);
        // taking the sign-in out takes a moment: the keys go on, and Back breaks nothing
        Profiles.all.clear(); link("p1=Alex"); p.go("connections"); p.on("Nuvio Connect"); p.on("Disconnect"); Off.held = new ArrayList<>(); card.ok("Disconnect"); p.on("Disconnect"); card.ok("Disconnect"); is(1, Off.held.size(), "pressed twice: once"); p.destroyed = true; Off.go(); is("nuvio", p.topic, "Settings closed meanwhile: nothing is drawn any more"); p.destroyed = false;
        Profiles.all.clear(); link("p1=Alex"); p.go("connections"); p.on("Nuvio Connect"); p.on("Disconnect"); Off.held = new ArrayList<>(); card.ok("Disconnect"); is("p1=Alex", NuvioConnect.now(), "not on the main thread"); p.press(BACK); is("connections", p.topic, "Back meanwhile"); p.press(OK); is("connections []", p.topic + " " + asks(), "one thing at a time"); View old = p.row(SettingsIndex.NUVIO_CONNECT); Off.go(); is("connections Nuvio Connect", p.topic + " " + at(), "stays where you are"); is(true, old != p.row(SettingsIndex.NUVIO_CONNECT), "and the row is drawn again, or it still says Connected");

        // with several people: every choice counts at once, and a profile is one person's
        Profiles.people("Sam", "Alex", "Mila"); NuvioAccount.nuvio("Alex", "Sam", "Mila", "Eli!"); link("p1=Sam", "p2=Alex", "p3=Mila"); p.build(false);
        p.press(OK); is("nuvio Disconnect", p.topic + " " + at(), "your place"); p.press(BACK); NuvioConnect.disconnect(null); p.press(OK); link("p1=Sam", "p2=Alex", "p3=Mila"); p.returned(); p.press(OK); is("person:p1", View.focused.tag, "connected anew: at the top again, not on Disconnect"); is("Sam: Sam | Alex: Alex | Mila: Mila | Add someone else | Disconnect", p.reads(), "who is who; Eli isn't offered"); is("Keep “Remember last profile” off in Nuvio, so it asks who’s watching after a switch", String.valueOf(p.rowHelp.get(View.focused)), "with several people");
        p.on("Alex"); is("Who is Alex in Nuvio? [Alex, Sam, Mila, Not linked] 0 [7, 8, 9]", card.title + " " + card.options + " " + card.at + " " + Arrays.toString(card.colors), "the ones without a PIN in their colour, on the one it is"); int told = HomeActivity.told; card.ok("Mila"); is("Share your Watchlist with Nuvio?", card.title, "another list there: so that's asked"); p.press(BACK); is("p1=Sam p2=Mila", NuvioConnect.now(), "moved: the other one lets it go"); is("Alex", at(), "still on the row"); is("Sam: Sam | Alex: Mila | Mila: Not linked | Add Alex: Only in Nuvio | Add someone else | Disconnect", p.reads(), "the page follows, and the profile nobody has can come along too");
        is(true, HomeActivity.told > told, "Home too"); p.press(OK); is(2, card.at, "on the one it is now"); card.ok("Not linked"); is("p1=Sam", NuvioConnect.now(), "nobody"); p.press(OK); is(3, card.at, "on Not linked"); p.press(BACK); is("p1=Sam", NuvioConnect.now(), "Back: as it was"); is("Alex", at(), "on its row");
        p.on("Add Mila"); p.press(BACK); is("p1=Sam p4=Mila", NuvioConnect.now(), "someone who's only in Nuvio comes to Vesper too"); is("Sam: Sam | Alex: Not linked | Mila: Not linked | Mila: Mila | Add Alex: Only in Nuvio | Add someone else | Disconnect", p.reads(), "with a Home of their own"); is("Sam", Profiles.all.get(0).name, "nobody else is called anything else");
        is("person:p4", View.focused.tag, "the highlight is on the new Mila, not on the one who was here already"); p.press(OK); is("Who is Mila in Nuvio?", card.title, "and OK is about her"); is(2, card.at, "on Mila; the other one is on Not linked"); p.press(BACK); is("person:p4", View.focused.tag, "still");
        // someone's profile goes, gets a PIN, another name: seen when the page opens
        Profiles.people("Alex", "Sam", "mila", "Noor"); NuvioAccount.nuvio("Alex", "Mila", "Noor", "Samuel"); link("p1=Alex", "p2=Samuel", "p3=Mila", "p4=Noor"); p.go("connections"); p.row(SettingsIndex.NUVIO_CONNECT).requestFocus();
        NuvioAccount.nuvio("Alex", "Mila!", "Noor", "Sammy"); p.press(OK); is("Alex: Alex | Sam: Samuel | mila: Closed by a PIN | Noor: Noor | Add someone else | Disconnect", p.reads(), "a PIN since"); NuvioAccount.there.remove(3); p.press(BACK, OK); is("Alex: Alex | Sam: Choose again | mila: Closed by a PIN | Noor: Noor | Add someone else | Disconnect", p.reads(), "a profile that's gone"); p.press(BACK); is("Nuvio Connect: Choose again", p.topicValue("connections"), "and that's said outside");
        p.press(OK); p.on("Sam"); is("[Alex, Noor, Not linked] 2", card.options + " " + card.at, "only who's there and open"); card.ok("Not linked"); is("p1=Alex p3=Mila p4=Noor", NuvioConnect.now(), "chosen again"); p.press(BACK); is("Nuvio Connect: Connected", p.topicValue("connections"), "fine again");
        // Nuvio doesn't answer: the page is there, a choice waits for the names
        p = new PagesProbe(); card = p.glassMenu; NuvioAccount.down = true; p.go("connections"); p.on("Nuvio Connect"); is("Alex: Alex | Sam: Not linked | mila: Closed by a PIN | Noor: Noor | Add someone else | Disconnect", p.reads(), "what was known"); p.said = null; p.on("Sam"); is("false Nuvio doesn’t answer.", card.open + " " + p.said, "nothing to choose from"); NuvioAccount.down = false; p.press(OK); is(true, card.open, "it answers again: the card"); card.handleBack();
        // slow: an answer only opens the card if you're still there
        p = new PagesProbe(); card = p.glassMenu; NuvioConnect.slow = true; p.go("connections"); p.on("Nuvio Connect"); is("nuvio", p.topic, "the page doesn't wait"); NuvioConnect.later = null; p.on("Alex"); is(false, card.open, "waiting for the names"); NuvioConnect.Got late = NuvioConnect.later; p.press(BACK); late.got(NuvioAccount.there); is(false, card.open, "gone meanwhile: nothing opens on another page"); is("Nuvio Connect", at(), "and the highlight stays"); NuvioConnect.slow = false;
        // signed out by Nuvio, a backup put back, or people switched off here: the setup again
        NuvioConnect.ended = true; is("Nuvio Connect: Sign in again", p.topicValue("connections"), "said outside"); p.press(OK); is("Sign in again | Disconnect", p.reads(), "two things to do"); asks(); p.on("Sign in again"); is("[3]", asks(), "the setup asks"); p.returned(); is("Sign in again nuvio", at() + " " + p.topic, "not now: still there");
        p.press(OK); NuvioConnect.ended = false; NuvioAccount.nuvio("Alex", "Mila", "Noor"); p.returned(); is("Alex: Alex | Sam: Not linked | mila: Mila | Noor: Noor | Add someone else | Disconnect", p.reads(), "in again: who is who, as it is by now"); is("Alex", at(), "on the first of it");
        NuvioConnect.ended = true; p.go("nuvio"); p.on("Sign in again"); NuvioConnect.disconnect(null); NuvioConnect.ended = false; p.returned(); is("connections", p.topic, "another account, and stopped halfway: nobody to show"); asks();
        link(); is("Nuvio Connect: Choose who is who", p.topicValue("connections"), "only who is who is lost"); p.on("Nuvio Connect"); is("Nuvio Connect Not linked [Choose who is who, Disconnect, Cancel] []", card.title + " " + card.message + " " + card.options + " " + asks(), "nobody is linked: two things to do"); card.ok("Cancel"); is("Nuvio Connect []", at() + " " + asks(), "or none"); p.on("Nuvio Connect"); card.ok("Choose who is who"); is("[3] connections", asks() + " " + p.topic, "that's what the setup asks then"); p.returned();
        String user0 = NuvioConnect.user; p.on("Nuvio Connect"); card.ok("Disconnect"); is("Disconnect from Nuvio?", card.title, "asked first"); card.ok("Cancel"); is(user0, NuvioConnect.user, "nothing happened"); p.on("Nuvio Connect"); card.ok("Disconnect"); card.ok("Disconnect"); is("null Nuvio Connect: Not connected connections Nuvio Connect", NuvioConnect.user + " " + p.topicValue("connections") + " " + p.topic + " " + at(), "the sign-in can go too when nobody is linked"); NuvioConnect.user = user0; NuvioAccount.kept = new NuvioAccount.Pass(user0); p.build(false);
        // someone else: its row; and someone who's new in Vesper is asked about at once, before how they look (Kristof, 30 Dec 2026)
        Profiles.all.clear(); NuvioAccount.nuvio("Alex"); link("p1=Alex"); p.go("connections"); p.on("Nuvio Connect"); asks(); p.on("Add someone else"); is("[9] null", asks() + " " + PagesProbe.about, "the setup's page about that"); NuvioAccount.nuvio("Alex", "Sam"); NuvioConnect.choose(null, Profiles.add(null, "Sam", 8, "").id, NuvioAccount.there.get(1)); p.returned(); is("nuvio Add someone else true", p.topic + " " + at() + " " + p.reads().contains("Sam: Sam | Add someone else"), "back on its row, and Sam is there"); is(null, p.looks, "that's all");
        Profiles.people("Alex", "Sam"); NuvioAccount.nuvio("Alex", "Sam", "Kim", "Mila", "Noor", "Robin"); link("p1=Alex", "p2=Sam"); p.go("connections"); p.on("Nuvio Connect"); is("Alex: Alex | Sam: Sam | Add Kim: Only in Nuvio | Add Mila: Only in Nuvio | Add Noor: Only in Nuvio | Add Robin: Only in Nuvio | Disconnect", p.reads(), "Nuvio is full: only who's there already"); p.press(BACK); NuvioAccount.there.remove(5); p.on("Nuvio Connect"); is(true, p.reads().contains("| Add someone else | Disconnect"), "there's room"); p.on("Add someone else"); NuvioAccount.there.remove(4); p.returned(); is("Add someone else Alex: Alex | Sam: Sam | Add Kim: Only in Nuvio | Add Mila: Only in Nuvio | Add someone else | Disconnect", at() + " " + p.reads(), "back: who's only in Nuvio is still there, up to date"); p.press(BACK); Profiles.people("A", "B", "C", "D", "E", "Eli"); NuvioAccount.nuvio("A", "B", "C", "D", "Eli!"); link("p1=A", "p2=B", "p3=C", "p4=D"); p.on("Nuvio Connect"); is(true, p.reads().contains("| Add someone else |"), "E can still be linked"); p.press(BACK); NuvioAccount.down = true; NuvioAccount.nuvio("A", "B", "C", "D", "E", "F"); link("p1=A", "p2=B", "p3=C", "p4=D", "p5=E", "p6=F"); p = new PagesProbe(); card = p.glassMenu; p.go("connections"); p.on("Nuvio Connect"); is(false, p.reads().contains("Add someone else"), "everyone is linked and Vesper is full, also while Nuvio says nothing"); p.press(BACK); NuvioAccount.down = false;
        for (int how = 0; how < 4; how++) { Profiles.people("Alex"); NuvioAccount.nuvio("Alex"); link("p1=Alex"); if (how == 1) NuvioConnect.disconnect(null); if (how == 2) NuvioConnect.ended = true; if (how == 3) { Profiles.people("A", "B", "C", "D", "E", "F"); } p.open("profiles", null); p.looks = null; asks(); PagesProbe.about = null; p.startAddProfile(); p.named.onName("Kim"); String id = how == 3 ? null : Profiles.all.get(1).id;
            if (how == 0) { is("[9] " + id + " null", asks() + " " + PagesProbe.about + " " + p.looks, "who's Kim in Nuvio, first"); p.returned(); is("Kim", p.looks.name, "and then how Kim looks"); p.looks = null; p.returned(); is(null, p.looks, "once"); }
            else is("[] null " + (how == 3 ? null : "Kim"), asks() + " " + PagesProbe.about + " " + (p.looks == null ? null : p.looks.name), "not connected, signed out, or full: as it always was " + how);
            NuvioConnect.ended = false; NuvioConnect.disconnect(null); }
        // six is all Vesper has
        Profiles.people("A", "B", "C", "D", "E"); NuvioAccount.nuvio("X", "Y", "Z"); link("p1=X"); p.go("connections"); p.on("Nuvio Connect"); is(true, p.reads().contains("Add Y: Only in Nuvio | Add Z: Only in Nuvio"), "one more fits"); p.on("Add Y"); p.press(BACK); is(true, p.reads().contains("Y: Y | Add someone else | Disconnect"), "and then it's full: " + p.reads()); NuvioConnect.disconnect(null); Profiles.all.clear(); NuvioAccount.there.clear(); prefs.m.clear();

        // One Watchlist with Nuvio (1.10): its switches, and the question when one goes on
        Profiles.people("Alex", "Sam", "Mila"); OneList.on.clear(); OneList.on.addAll(Arrays.asList("p1", "p3")); OneList.saved.put("p1", 3); OneList.saved.put("p2", 1); NuvioAccount.nuvio("Alex", "Sam", "Mila"); link("p1=Alex", "p2=Sam", "p3=Mila"); p = new PagesProbe(); card = p.glassMenu; p.go("connections");
        heads.clear(); p.on("Nuvio Connect"); is("[Who is who in Nuvio, One Watchlist with Nuvio, Account]", heads.subList(0, 3).toString(), "its place on the page"); is("Alex: On | Sam: Off | Mila: On", p.ones(), "as it was answered"); int asks1 = NuvioConnect.looked, told1; p.flip("Alex"); is("Alex: Off | Sam: Off | Mila: On", p.ones(), "off: at once, without a question"); is("false one:p1 " + asks1, card.open + " " + View.focused.tag + " " + NuvioConnect.looked, "and nothing is asked of Nuvio");
        p.flip("Sam"); is("Share your Watchlist with Nuvio? [Yes, share it, No, keep two lists] 1x", card.title + " " + card.options + " " + card.line, "on: what goes along first"); is("What you save or remove in Vesper or Nuvio counts in both.", card.message, "what it means"); is(true, card.note.contains("Simkl"), "and when not to"); is("Alex: Off | Sam: Off | Mila: On", p.ones(), "not yet"); p.press(BACK); is("Alex: Off | Sam: Off | Mila: On nuvio one:p2", p.ones() + " " + p.topic + " " + View.focused.tag, "Back is no, and you're still there"); p.press(OK); told1 = HomeActivity.told; card.ok("Yes, share it"); is("Alex: Off | Sam: On | Mila: On one:p2", p.ones() + " " + View.focused.tag, "yes"); is(told1 + 1, HomeActivity.told, "and Home hears of it"); is(asks1 + 1, NuvioConnect.looked, "and it's fetched");
        // another profile: that one is asked about
        OneList.on.remove("p1"); p.on("Alex"); card.ok("Not linked"); is(false, card.open, "nobody: nothing to ask"); is("Sam: On | Mila: On", p.ones(), "no switch without a profile"); int each = Card.asked; p.on("Alex"); card.ok("Alex"); is(each + 1, Card.asked, "asked"); is("3x", card.line, "Alex's"); is(true, NuvioConnect.now().startsWith("p1=Alex"), "chosen meanwhile"); card.ok("No, keep two lists"); is("Alex: Off | Sam: On | Mila: On person:p1", p.ones() + " " + View.focused.tag, "no");
        // someone who's only in Nuvio, and a profile with a PIN
        Profiles.all.remove(2); NuvioConnect.links.remove("p3"); OneList.on.remove("p3"); p.press(BACK, OK); p.on("Add Mila"); is("Nothing saved here yet nuvio", card.line + " " + p.topic, "Mila is new here"); card.ok("Yes, share it"); is(true, p.ones().endsWith("Mila: On"), "on for her"); is("Mila", at(), "on her row");
        NuvioAccount.nuvio("Alex", "Sam!", "Mila"); p.press(BACK, OK); is("Alex: Off | Mila: On", p.ones(), "a PIN: no switch while it's closed"); each = Card.asked; NuvioConnect.disconnect(null); OneList.on.clear();
        // nobody in Vesper: the TV's own
        Profiles.all.clear(); NuvioAccount.nuvio("Alex"); link("p1=Alex"); p = new PagesProbe(); card = p.glassMenu; p.go("nuvio"); is("This TV: Off", p.ones(), "one TV, one list"); NuvioConnect.disconnect(null); OneList.saved.clear(); NuvioAccount.there.clear();

        // the Setup page (1.10): how each thing is, and OK asks that one question
        p = new PagesProbe(); card = p.glassMenu; asks(); tmdb = false; p.open("setup", null); is("Film pictures: From TMDB | Player app: Not set up | Your apps: Connected: [] | Connect your apps:  | People: Only you | Home button: Opens Vesper | Hide this on Home: Off", p.reads(), "what there is");
        p.on("Hide this on Home"); is("Hide this on Home: On true", p.reads().substring(p.reads().lastIndexOf("Hide")) + " " + prefs.m.get("setup_hidden"), "hidden on Home"); tmdb = true; p.build(false); is(false, p.reads().contains("Hide"), "with a key there's no card on Home to hide"); Setup.bad = true; p.build(false); is(true, p.reads().contains("Hide"), "a wrong key has that card too"); Setup.bad = false; p.build(false); U.players.add("app"); p.refreshAll(); is(true, p.reads().contains("Player app: Auto"), "a film app is here"); U.players.clear();
        for (String[] w : new String[][] {{"Film pictures", "[1]"}, {"Connect your apps", "[5]"}, {"Home button", "[4]"}}) { p.on(w[0]); is(w[1], asks(), w[0]); p.returned(); is(w[0] + " setup", at() + " " + p.page, "back on it"); }
        fire = true; p.on("Home button"); is("[] 1", asks() + " " + p.computer, "a Fire TV: how it works with a computer"); fire = false;
        p.on("People"); is("profiles []", p.page + " " + asks(), "without Nuvio: Profiles"); NuvioAccount.nuvio("Alex"); link("p1=Alex"); p.open("setup", null); p.on("People"); is("sources nuvio []", p.page + " " + p.topic + " " + asks(), "with it: where that is"); p.press(BACK); is("setup null People", p.page + " " + p.topic + " " + at(), "Back: Setup again, on its row"); NuvioConnect.disconnect(null);
        // Your apps: what's here, how each is, and OK asks what isn't connected yet or goes where it's set
        p.open("setup", null); p.on("Your apps"); is("setup apps", p.page + " " + p.topic, "its own short page"); is("Nuvio: Not connected", p.reads(), "no film app: an account can be there without one"); p.press(BACK); is("setup null Your apps", p.page + " " + p.topic + " " + at(), "Back: on its row"); Setup.tv.shares = Setup.tv.stremio = Setup.tv.jellyfin = true; U.players.addAll(Arrays.asList("nuvio", "stremio", "jellyfin")); U.plays = "nuvio"; simkl.here = mdb.here = true;
        p.press(OK); is("Nuvio: Not connected | Stremio:  | Jellyfin:  | Simkl: Not connected | MDBList: Not connected", p.reads(), "each app; the TV's list isn't read yet, so nothing about that"); p.sourcesKnown = true; p.refreshAll(); is(true, p.reads().contains("Stremio: Nothing on Home yet | Jellyfin: Nothing on Home yet"), "read: nothing there");
        for (String[] w : new String[][] {{"Nuvio", "[3]"}, {"Stremio", "[6]"}, {"Jellyfin", "[7]"}, {"Simkl", "[8]"}, {"MDBList", "[8]"}}) { p.on(w[0]); is(w[1] + " apps", asks() + " " + p.topic, w[0] + ": its question"); p.returned(); is(w[0] + " setup apps", at() + " " + p.page + " " + p.topic, "back on it"); }
        p.sources.add(new Nuvio.Source("stremio")); p.refreshAll(); is(true, p.reads().contains("Stremio: On Home"), "titles from it are there"); p.on("Stremio"); is("sources player []", p.page + " " + p.topic + " " + asks(), "nothing to ask: where it's set"); p.build(false); p.press(BACK); is("setup apps Stremio", p.page + " " + p.topic + " " + at(), "Back: Your apps again, on its row"); p.press(BACK); is("setup null Your apps", p.page + " " + p.topic + " " + at(), "and then Setup"); p.open("sources", null); p.on(p.t("player").tag()); p.press(BACK); is("sources null", p.page + " " + p.topic, "opened from its own page: Back goes there"); p.open("setup", "apps"); p.on("Stremio"); p.open("look", null); p.open("sources", null); p.on(p.t("player").tag()); p.press(BACK); is("sources null", p.page + " " + p.topic, "you went elsewhere since: forgotten"); NuvioAccount.nuvio("Alex"); link("p1=Alex"); p.open("setup", "apps"); p.on("Nuvio"); is("sources nuvio []", p.page + " " + p.topic + " " + asks(), "connected: its own page"); is("Back Overview", p.wayOut(), "and the hint doesn't name another page"); p.press(BACK); is("setup apps Nuvio", p.page + " " + p.topic + " " + at(), "and back"); NuvioConnect.disconnect(null); Setup.tv.jellyfin = false; U.plays = "jellyfin"; p.open("setup", "apps"); is(true, p.reads().contains("Jellyfin: Plays your films"), "it plays them"); p.on("Jellyfin"); is("player []", p.topic + " " + asks(), "nothing to ask either");
        Setup.tv.stremio = false; p.sources.clear(); p.open("setup", "apps"); p.on("Stremio"); is("player []", p.topic + " " + asks(), "you switched it off there"); simkl.on.add("p1"); p.open("setup", "apps"); is(true, p.reads().contains("Simkl: Connected"), "connected"); p.on("MDBList"); is("[11] apps", asks() + " " + p.topic, "in the place of Simkl: the code, whose page says so"); p.returned(); p.on("Simkl"); is("Simkl [Disconnect, Cancel] []", card.title + " " + card.options + " " + asks(), "how to stop"); p.press(BACK);
        U.players.remove("stremio"); Opened.allowed = false; p.open("setup", "apps"); is(true, p.reads().contains("From the apps on this TV: Not set"), "another app: what the TV shares"); p.on("From the apps on this TV"); is("[2]", asks(), "asked"); p.returned(); Opened.allowed = true; p.refreshAll(); is(true, p.reads().contains("From the apps on this TV: Allowed"), "allowed"); p.on("From the apps on this TV"); is("player []", p.topic + " " + asks(), "where it's set"); Setup.tv.list = null; p.open("setup", "apps"); is(false, p.reads().contains("From the apps"), "nothing of theirs would be on Home: not asked"); Setup.tv.list = "x"; Setup.tv.shares = false; simkl.on.clear(); simkl.here = mdb.here = false; U.plays = ""; U.players.add("stremio"); p.open("setup", "apps"); is("Nuvio: Not connected | Jellyfin: Nothing on Home yet", p.reads(), "a TV that shares nothing: nothing about Stremio");
        NuvioAccount.nuvio("Alex"); link("p1=Alex"); p.open("setup", "apps"); is(true, p.reads().startsWith("Nuvio: Connected"), "an account without its app"); p.on("Nuvio"); is("nuvio []", p.topic + " " + asks(), "who is who"); NuvioConnect.disconnect(null); U.players.clear(); Setup.tv = new Setup.Tv(); p.sourcesKnown = false; Opened.allowed = false;
        simkl.on.clear(); simkl.here = mdb.here = false; prefs.m.clear();

        // Simkl (1.10): only once Vesper has a number there, and always for whoever is on
        Profiles.all.clear(); NuvioConnect.disconnect(null); NuvioConnect.ended = false; NuvioAccount.down = false; p = new PagesProbe(); card = p.glassMenu; p.go("connections"); is("false false", p.has(SettingsIndex.SIMKL) + " " + p.has(SettingsIndex.MDB), "no number there yet: nothing of it"); is("Nuvio Connect: Not connected", p.topicValue("connections"), "nor outside");
        simkl.here = true; heads.clear(); p = new PagesProbe(); card = p.glassMenu; p.go("connections"); is("[For everyone on this TV]", heads.toString(), "nobody in Vesper: the TV's own"); is("Nuvio Connect: Not connected", p.topicValue("connections"), "outside only what they have");
        Profiles.people("Alex", "Sam"); Profiles.on = 1; heads.clear(); p.open("sources", "connections"); is("[For everyone on this TV, For Sam]", heads.toString(), "whose it is");
        asks(); p.on("Simkl"); is("[10] false", asks() + " " + card.open, "the setup's page with the code"); simkl.on.add("p2"); p.returned(); is("Simkl Nuvio Connect: Not connected \u00b7 Simkl: Connected", at() + " " + p.topicValue("connections"), "Sam's: back on its row, and said outside too");
        Profiles.on = 0; is("Nuvio Connect: Not connected", p.topicValue("connections"), "Alex hasn't"); Profiles.on = 1;
        p.on("Simkl"); is("Disconnect, and Continue watching no longer comes from Simkl. Nothing changes in your account there. [Disconnect, Cancel]", card.message + " " + card.options, "how to stop"); card.ok("Cancel"); is("[p2] []", simkl.on + " " + asks(), "or not");
        simkl.over.add("p2"); is("Nuvio Connect: Not connected \u00b7 Simkl: Sign in again", p.topicValue("connections"), "it ended"); p.press(OK); is("Simkl ended the sign-in. What was last read stays until you\u2019re back. [Sign in again, Disconnect, Cancel]", card.message + " " + card.options, "two things to do"); card.ok("Sign in again"); is("[10]", asks(), "a new code"); p.returned(); p.press(OK); card.ok("Cancel"); is("[] [p2]", asks() + " " + simkl.on, "or nothing");
        p.press(OK); card.ok("Disconnect"); is("[] []", simkl.on + " " + asks(), "disconnected"); simkl.on.add("p2"); p.build(false); p.press(OK); card.ok("Disconnect"); is("[] []", simkl.on + " " + asks(), "also when it hadn't ended");
        for (String q : new String[] {"simkl", "tracker", "history"}) is(true, SettingsIndex.find(SettingsIndex.defs(), q, p.device(), 6).contains(SettingsIndex.SIMKL), "Search finds it with: " + q); is(false, SettingsIndex.find(SettingsIndex.defs(), "simkl", "hdmi", 6).contains(SettingsIndex.SIMKL), "not where there's no row");
        // one thing at a time: who is who isn't asked while something else is on its way
        p = new PagesProbe(); card = p.glassMenu; p.go("connections"); link(); NuvioAccount.nuvio("Alex", "Mila"); simkl.on.add("p2"); p.build(false); asks(); Off.held = new ArrayList<>(); p.on("Simkl"); card.ok("Disconnect"); p.on("Nuvio Connect"); p.on("Simkl"); is("[] connections false", asks() + " " + p.topic + " " + card.open, "nothing opens"); Off.go(); is("[]", "" + simkl.on, "Simkl is off first"); NuvioConnect.disconnect(null);

        // the other service: its own row, and one of the two at a time
        simkl.here = false; mdb.here = true; heads.clear(); p = new PagesProbe(); card = p.glassMenu; p.go("connections"); is("[For everyone on this TV, For Sam]", heads.toString(), "on its own too"); is("false true", p.has(SettingsIndex.SIMKL) + " " + p.has(SettingsIndex.MDB), "without Simkl");
        simkl.here = true; heads.clear(); p = new PagesProbe(); card = p.glassMenu; p.go("connections"); is("[For everyone on this TV, For Sam]", heads.toString(), "both: said once"); is("Nuvio Connect: Not connected", p.topicValue("connections"), "outside only what they have"); is(true, words(p.row(SettingsIndex.SIMKL)).contains("Continue watching from your simkl.com account") && words(p.row(SettingsIndex.MDB)).contains("Continue watching from your mdblist.com account"), "which one it is, on the row: " + words(p.row(SettingsIndex.MDB)));
        p.on("MDBList"); is("[11]", asks(), "its own code"); mdb.on.add("p2"); p.returned(); is("Nuvio Connect: Not connected \u00b7 MDBList: Connected", p.topicValue("connections"), "outside"); is("true true", words(p.row(SettingsIndex.MDB)).contains(" Connected") + " " + words(p.row(SettingsIndex.SIMKL)).contains(" Not connected"), "each row says how it is: " + words(p.row(SettingsIndex.MDB))); p.on("Simkl"); is("[10]", asks(), "Simkl instead: its page says what that takes the place of"); p.returned();
        mdb.over.add("p2"); p.build(false); p.on("MDBList"); is("MDBList | MDBList ended the sign-in. What was last read stays until you\u2019re back. [Sign in again, Disconnect, Cancel]", card.title + " | " + card.message + " " + card.options, "it ended"); card.ok("Sign in again"); is("[11]", asks(), "that one's code"); p.returned();
        mdb.over.clear(); p.press(OK); is("Disconnect, and Continue watching no longer comes from MDBList. Nothing changes in your account there. [Disconnect, Cancel]", card.message + " " + card.options, "how to stop"); card.ok("Disconnect"); is("[]", "" + mdb.on, "disconnected");
        is(true, SettingsIndex.find(SettingsIndex.defs(), "tracker", p.device(), 6).contains(SettingsIndex.MDB), "Search finds it"); is(false, SettingsIndex.find(SettingsIndex.defs(), "tracker", "hdmi simkl", 6).contains(SettingsIndex.MDB), "not where there's no row"); mdb.here = false;
        simkl.here = false; Profiles.on = 0; Profiles.all.clear();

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
        "private void buildSetup", "private void buildApps", "private String appLabel", "private void buildSources", "private void buildLiveTv", "private TextView twoLines", "private void buildConnections", "private void connection", "private void buildNuvio", "private void buildDevice", "private void buildTweaks", "static int indexOf", "private static int indexOf"]])
# the two pages of tiles aren't run here: that each builds the settings the map gives it, in that order
for name, wanted in {"buildLook": "FINISH THEME ART_COLOURS ICON_PACK", "buildBackdrop": "ATMOSPHERE BACKDROP WALLPAPERS EVENING BRIGHT"}.items():
    body, at = method(settings_source, "    private void %s(" % name).replace('"Theme:"', "SettingsIndex.THEME"), -1
    for d in wanted.split():
        now = body.index("SettingsIndex.%s" % d)
        assert now > at, "%s: %s in its place" % (name, d)
        at = now
    assert set(re.findall(r"SettingsIndex\.([A-Z_]+)", body)) == set(wanted.split()), name + " builds another page's setting"
nuvio = settings_source[settings_source.index("    private String connectLabel("):settings_source.index("    /** Who is who, where every choice counts at once. */")] + settings_source[settings_source.index("    private static String personTag("):settings_source.index("    private CharSequence hiddenItemsLabel(")] + settings_source[settings_source.index("    private static final int REQ_SETUP ="):settings_source.index("    private void openGuidedAccessibility(")]
connect = (root / "launcher/src/com/vesper/home/NuvioConnect.java").read_text(encoding="utf-8")
guess = "\n".join(method(connect, "    " + m + "(").replace("java.util.Locale", "Locale") for m in ["static NuvioAccount.Person find"])
playlist = (root / "launcher/src/com/vesper/home/Playlist.java").read_text(encoding="utf-8")
offered = playlist[playlist.index("    static boolean offered("):playlist.index("    /** Which are set, for {@link #offered}. */")]
storage, reading = method(settings_source, "    private void buildStorageRows("), method(settings_source, "    private void measureStorage(")
starts = settings_source[settings_source.index("        final String back = reopenOn,"):settings_source.index("        root.getViewTreeObserver().addOnGlobalFocusChangeListener(")]
for line in ["if (backPage != null) page = backPage;", "open(page, backTopic);", "if (backPage == null) focusRailCategory(page);", "if (backPage != null) {\n            focusRow(back);", "if (phoneSetup != null && phoneSetup.setup()) phoneSetup.onTv = false;\n        else closePhoneSetup();"]: assert settings_source.count("        " + line) == 1, line
pages = STUBS.replace("//OFFERED", offered).replace("//STORAGE", storage[storage.index("        if (!usageAccess()) {"):storage.rindex("}")]).replace("//MEASURE", reading[reading.index("        final int ticket"):reading.index("        final android.content.Context")])
pages = pages.replace("//REBUILT", method(settings_source, "    private boolean rebuilt(").replace("boolean rebuilt(", "boolean rebuiltNow(")).replace("//START", starts)
pages = pages.replace("//LISTENER", listener).replace("//WALLPAPERS", one("refreshers.add(() -> show(wallpapersRow,")).replace("//METHODS", page_methods + nuvio + method(settings_source, "    private void startAddProfile(")).replace("//GUESS", guess).replace("//ADD", method(connect, "    static Profiles.Profile add(").replace("Context c", "Object c"))
with tempfile.TemporaryDirectory(prefix="vesper-pages-probe-") as work:
    folder = Path(work)
    (folder / "PagesProbe.java").write_text("package com.vesper.home;\nimport java.util.*;\n" + pages + resources(), encoding="utf-8")
    shutil.copy(root / "launcher/src/com/vesper/home/SettingsIndex.java", folder / "SettingsIndex.java")
    subprocess.run([javac, "-nowarn", "-encoding", "UTF-8", "-d", ".", "PagesProbe.java", "SettingsIndex.java"], cwd=folder, check=True)
    subprocess.run([java, "-Dfile.encoding=UTF-8", "com.vesper.home.PagesProbe"], cwd=folder, check=True)
