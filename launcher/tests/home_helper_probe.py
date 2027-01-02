"""The Home helper over a screensaver, and switched off by the TV: runs that with the app's own code.

The code is cut out of HomeButtonService as it is; Android's clock, its settings and the remote are small
stand-ins that do what a pretend Android TV 14 did on 29 December 2026.
What it can't tell: what a real TV's screensaver or its settings do.
"""
from pathlib import Path
import os
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
service = (root / "launcher/src/com/vesper/home/HomeButtonService.java").read_text(encoding="utf-8")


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


def between(text, a, b):
    i = text.index(a)
    return text[i:text.index(b, i)]


connected = block(service, "    @Override protected void onServiceConnected() {")
assert connected.rstrip("} \n").endswith("saysOff(this, SAY_OFF);"), "each start: the number back"
gone = block(service, "    @Override public void onDestroy() {")
assert gone.index("if (byHand(lastApp, lastCls)) saysOff(this, 0);") < gone.index("super.onDestroy();")
key = between(service, "            case KeyEvent.KEYCODE_HOME:\n", "            case KeyEvent.KEYCODE_BUTTON_12:")
PARTS = {
    "//RX": between(service, "    private final BroadcastReceiver screenRx = ", "    /** Shortly after the screen comes on:"),
    "//OFF": between(service, "    // ------------------------------------------------------------------ switched off, and not by you", "    /** Where Home notes whether it is on screen"),
    "//HOME": between(service, "    private boolean saver;     // a screensaver is on", "    /**\n     * Whether Home opens at the first press") + "    static boolean atOnce(" + service.split("    static boolean atOnce(")[1].split("\n")[0],
    "//KEY": "\n".join(key.split("\n")[1:]),
}

PROBE = r"""
import java.util.*;

class Handler {
    static long now;
    final List<Object[]> due = new ArrayList<>();
    void postDelayed(Runnable r, long ms) { due.add(new Object[] {now + ms, r}); }
    void removeCallbacks(Runnable r) { due.removeIf(d -> d[1] == r); }
    void run(long ms) {
        long end = now + ms;
        while (true) {
            Object[] first = null;
            for (Object[] d : due) if ((Long) d[0] <= end && (first == null || (Long) d[0] < (Long) first[0])) first = d;
            if (first == null) break;
            due.remove(first); now = (Long) first[0]; ((Runnable) first[1]).run();
        }
        now = end;
    }
}
class SystemClock { static long elapsedRealtime() { return Handler.now; } static long uptimeMillis() { return Handler.now; } }
class SharedPreferences { final Map<String, Object> m = new HashMap<>(); int getInt(String k, int d) { return m.containsKey(k) ? (Integer) m.get(k) : d; } SharedPreferences edit() { return this; } SharedPreferences putInt(String k, int v) { m.put(k, v); return this; } void apply() {} }
class Context { static final int MODE_PRIVATE = 0; static final SharedPreferences PREFS = new SharedPreferences(); SharedPreferences getSharedPreferences(String n, int mode) { return PREFS; } }
class Intent { static final String ACTION_SCREEN_OFF = "off", ACTION_SCREEN_ON = "on", ACTION_DREAMING_STARTED = "dream", ACTION_DREAMING_STOPPED = "undream"; final String a; Intent(String a) { this.a = a; } String getAction() { return a; } boolean getBooleanExtra(String k, boolean d) { return d; } }
class BroadcastReceiver { public void onReceive(Context c, Intent i) {} boolean isInitialStickyBroadcast() { return false; } }
class Profiles { static class Wake { static final long WAKE_SETTLE_MS = 1500; static boolean tvOnCountsAsWake(long a, long b, long c) { return false; } } }
class Events { enum What { ASLEEP, AWAKE, SAVER, SAVER_END, HDMI_ON, HDMI_OFF, HOME_TWICE, HOME } static void note(Object c, What w) {} }
class HomeUnlock { static boolean on; static boolean serviceOn(Context c) { throw new AssertionError("only the list, not whether Accessibility is on at all"); } }
class SettingsActivity { static boolean home, chosen; static boolean isHome(Context c) { return home; } static boolean chosenHome(Context c) { return home || chosen; } static boolean serviceOn(Context c) { return HomeUnlock.on; } }
class VolumeHold { void stop() {} }
class LastMinute { void away(int ms) {} }
class HomeActivity { static final String EXTRA_RECENT = "r"; static boolean ready() { return false; } }
class ViewConfiguration { static int getLongPressTimeout() { return 500; } }
class KeyEvent { static final int ACTION_DOWN = 0, ACTION_UP = 1; final int a, r; KeyEvent(int a, int r) { this.a = a; this.r = r; } int getAction() { return a; } int getRepeatCount() { return r; } boolean isCanceled() { return gone; } static boolean gone; static long took = 60; long getDownTime() { return 1000; } long getEventTime() { return 1000 + took; } }
class android { static class util { static class Log { static void i(String a, String b) {} } } }

class HomeButtonService extends Context {
    static HomeButtonService live = new HomeButtonService(0); HomeButtonService(int x) {} HomeButtonService() {}
    static final String STATE = "s", TAG = "t", ACTION_HDMI_PLUGGED = "hdmi"; static final long DOUBLE_PRESS_MS = 280;
    final Handler main = new Handler(); final List<String> did = new ArrayList<>();
    boolean on = true, homeWaitingSecond, homeIsSecond, homeHeld; String lastApp, lastCls, appAtSleep; long tvOffAt, lastAskAt; VolumeHold volumeHold; LastMinute lastMinute; long homeAt = -1; String homeFrom; static boolean homeUp = true; static boolean hasRecents(Object c) { return true; }
    final Runnable wakeAsk = () -> {}, recentsNeverCame = () -> {}, onHomeHeld = () -> did.add("held");
    final Runnable pendingHome = () -> { homeWaitingSecond = false; did.add("Vesper"); };
    boolean screenOn() { return on; } boolean askOnWake() { return false; } void openRecents() { did.add("recent"); } void openVesper(String ask, String from) { did.add(ask); }
    /** What Android calls: whether this service kept the key. */
    boolean home(int action, int repeat) { KeyEvent e = new KeyEvent(action, repeat);
//KEY
    }
    void rx(String a) { screenRx.onReceive(this, new Intent(a)); }
//RX
//OFF
//HOME
}

public class Probe {
    static int n;
    static void same(Object want, Object got, String what) { n++; if (!Objects.equals(want, got)) throw new AssertionError(what + ": expected " + want + ", got " + got); }

    static String press(HomeButtonService s, int repeats, boolean dreamEnds) {
        s.did.clear(); StringBuilder kept = new StringBuilder().append(s.home(0, 0));
        for (int i = 1; i <= repeats; i++) { s.main.run(300); kept.append(' ').append(s.home(0, i)); }
        s.main.run(60); if (dreamEnds) s.rx("undream"); kept.append(' ').append(s.home(1, 0)); s.main.run(2000);
        return kept + " " + s.did;
    }
    static void saver() {
        HomeButtonService s = new HomeButtonService();
        same("true true [Vesper]", press(s, 0, false), "no screensaver: the key stays here, as ever");
        s.rx("dream");
        same("false false [Vesper]", press(s, 0, false), "over a screensaver Android gets it, which ends it, and Vesper comes");
        s.rx("undream");
        same("true true [Vesper]", press(s, 0, false), "it's over: the key stays here again");
        s.rx("dream");
        same("false false [Vesper]", press(s, 0, true), "it ends while Home is down: Android gets the whole press, never half of one");
        same("true true [Vesper]", press(s, 0, false), "and the next one stays here");
        s.rx("dream");
        same("false false false false []", press(s, 2, false), "held: Android's too, and Vesper doesn't go over what that opens"); KeyEvent.took = 900;
        same("false false []", press(s, 0, false), "held on a TV whose repeats never come by here: the same, by the clock"); KeyEvent.took = 60;
        same("false false [Vesper]", press(s, 0, false), "pressed again: Vesper"); KeyEvent.gone = true;
        same("false false []", press(s, 0, false), "Android took it back: nothing"); KeyEvent.gone = false;
        s.rx("off"); s.rx("on");
        same("true true [Vesper]", press(s, 0, false), "it went off with the screen");
        s.did.clear(); s.home(0, 0); s.main.run(60); s.home(1, 0); s.main.run(100); s.home(0, 0); s.main.run(60); s.home(1, 0); s.main.run(2000);
        same("[recent]", s.did.toString(), "twice: the recent apps, as ever");
    }

    static String says(int times) { StringBuilder b = new StringBuilder(); for (int i = 0; i < times; i++) { boolean due = HomeButtonService.sayOff(new Context()); same(due, HomeButtonService.sayOff(new Context()), "asking costs nothing"); if (due) HomeButtonService.saidOff(new Context()); b.append(due ? 'x' : '-'); } return b.toString(); }
    static void off() {
        Context c = new Context(); String own = SettingsActivity.class.getName();
        for (int left = -1; left < 3; left++) for (boolean on : new boolean[] {true, false}) for (boolean home : new boolean[] {true, false})
            same(left > 0 && !on && !home, HomeButtonService.sayOff(left, on, home), "due: " + left + on + home);
        Context.PREFS.m.clear(); HomeUnlock.on = false; SettingsActivity.home = false;
        same("---", says(3), "never on: nothing to say");
        HomeButtonService.saysOff(c, HomeButtonService.SAY_OFF); HomeUnlock.on = true;
        same("--------", says(8), "on"); HomeUnlock.on = false;
        same("xxxxx---", says(8), "off since: five times, and enough");
        HomeButtonService.saysOff(c, HomeButtonService.SAY_OFF); SettingsActivity.home = true;
        same("---", says(3), "Vesper is the home app: Home opens it anyway"); SettingsActivity.home = false;
        SettingsActivity.chosen = true; same("x", says(1), "chosen as the home app, and the TV's own still comes first (the Shield): Home doesn't open it"); SettingsActivity.chosen = false;
        same("x", says(1), "not any more"); HomeUnlock.on = true; same("-", says(1), "on again"); HomeButtonService.saysOff(c, HomeButtonService.SAY_OFF); HomeUnlock.on = false;
        same("xxxxx-", says(6), "and off once more: five again");
        // on in the TV's list, and still not running
        HomeButtonService.saysOff(c, HomeButtonService.SAY_OFF); HomeUnlock.on = true; HomeButtonService runs = HomeButtonService.live; HomeButtonService.live = null;
        same("-", says(1), "Home just came up: it may still be starting"); HomeButtonService.lookedAt(c);
        same(true, HomeButtonService.stopped(), "a minute later it isn't there"); same("x", says(1), "on, but it doesn't run: said");
        HomeButtonService.live = runs; same("-", says(1), "it runs after all"); same(false, HomeButtonService.stopped(), "and isn't stopped");
        HomeButtonService.lookedAt(c); HomeButtonService.live = null; same("-", says(1), "gone since: only after another minute"); HomeUnlock.on = false; HomeButtonService.lookedAt(c); HomeUnlock.on = true; same(false, HomeButtonService.stopped(), "off a minute ago and just switched on: starting, not stopped"); HomeButtonService.live = runs; HomeUnlock.on = false;
        HomeButtonService.saysOff(c, HomeButtonService.SAY_OFF); HomeButtonService.saysOff(c, 0); same("--", says(2), "seen, or switched off by hand");
        for (String app : new String[] {"com.android.tv.settings", "com.android.settings", "com.amazon.tv.settings.v2", "com.xiaomi.mitv.settings"}) same(true, HomeButtonService.byHand(app, "x"), "in the TV's settings: by hand, " + app);
        same(true, HomeButtonService.byHand("com.vesper.home", own), "in Vesper's, back to the TV's own home");
        for (String app : new String[] {null, "com.vesper.home", "com.google.android.youtube.tv", "com.google.android.tvlauncher"}) same(false, HomeButtonService.byHand(app, "x"), "by the TV: " + app);
        same(false, HomeButtonService.byHand(null, null), "nothing known: by the TV");
    }

    public static void main(String[] a) { saver(); off(); System.out.println("PASS Home helper: " + n + " checks"); }
}
"""

for mark, code in PARTS.items():
    assert PROBE.count(mark + "\n") == 1, mark
    PROBE = PROBE.replace(mark + "\n", code + "\n")
java = Path(os.environ["JAVA_HOME"]) / "bin" if os.environ.get("JAVA_HOME") else None
tool = lambda n: str(java / n) if java else n
with tempfile.TemporaryDirectory() as d:
    (Path(d) / "Probe.java").write_text(PROBE, encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", d, str(Path(d) / "Probe.java")], check=True)
    subprocess.run([tool("java"), "-cp", d, "Probe"], check=True)
