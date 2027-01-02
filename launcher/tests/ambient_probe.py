"""The album cover in Ambient (AmbientCover) and Rest, both whole as they are in the app, with a pretend clock, screen and
music app: what's on the screen, second by second (1.10.1)."""
from pathlib import Path
import os
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"


def block(name, start):
    text = (src / (name + ".java")).read_text(encoding="utf-8")
    assert text.count(start) == 1, "not exactly once: " + start
    i = text.index(start)
    return text[i:text.index("\n    }\n", i) + 7]


def line(name, start):
    return next(row for row in (src / (name + ".java")).read_text(encoding="utf-8").splitlines() if row.startswith(start))


ANDROID = {
    "android.content": "public class Context { public static final String AUDIO_SERVICE = \"audio\"; public static boolean plays; public Object getSystemService(String n) { return new android.media.AudioManager(); } }",
    "android.media": "public class AudioManager { public boolean isMusicActive() { return android.content.Context.plays; } }",
    "android.graphics.Bitmap": "public class Bitmap { public enum Config { ARGB_8888 } public final String of; public final int w; public static int compared; public Bitmap(String of, int w) { this.of = of; this.w = w; } public int getWidth() { return w; } public void recycle() {} public boolean sameAs(Bitmap b) { compared++; return b != null && of.equals(b.of) && w == b.w; }"
        " public void getPixels(int[] p, int o, int s, int x, int y, int w, int h) {} public static Bitmap createScaledBitmap(Bitmap b, int w, int h, boolean f) { return new Bitmap(\"small\", w); } public static Bitmap createBitmap(int[] p, int w, int h, Config c) { return new Bitmap(\"glow\", w); } }",
    "android.graphics.Color": "public class Color { public static final int BLACK = 0xFF000000; }",
    "android.graphics.ColorFilter": "public class ColorFilter {}",
    "android.text.TextUtils": "public class TextUtils { public enum TruncateAt { END } public static boolean isEmpty(CharSequence s) { return s == null || s.length() == 0; } }",
    "android.view.Gravity": "public class Gravity { public static final int CENTER = 1, CENTER_HORIZONTAL = 2, TOP = 3, LEFT = 4; }",
    "android.view.View": """public class View {
        public static final int VISIBLE = 0, GONE = 8;
        public static class MeasureSpec { public static final int UNSPECIFIED = 0; public static int makeMeasureSpec(int a, int b) { return 0; } }
        protected final android.content.Context c; public float alpha = 1f, x, y; public int visible; public Object params; private Move move;
        public View(android.content.Context c) { this.c = c; } public android.content.Context getContext() { return c; }
        public void setAlpha(float a) { alpha = a; } public void setVisibility(int v) { visible = v; } public int getVisibility() { return visible; }
        public void setBackgroundColor(int c) {} public void setTranslationX(float v) { x = v; } public void setTranslationY(float v) { y = v; }
        public void measure(int w, int h) {} public int getMeasuredWidth() { return 200; } public int getMeasuredHeight() { return 80; }
        public Object getLayoutParams() { return params; } public void setLayoutParams(Object p) { params = p; }
        public Move animate() { if (move == null) move = new Move(this); return move; }
        /** Where it goes is there at the end; before that it's on its way. */
        public static class Move {
            final View v; Float to; Runnable end, run; long ms; Move(View v) { this.v = v; }
            public Move alpha(float a) { to = a; return this; } public Move translationX(float x) { return this; } public Move translationY(float y) { return this; }
            public Move setDuration(long d) { ms = d; return this; } public Move withEndAction(Runnable r) { end = r; return this; }
            public void cancel() { if (run != null) android.os.Later.IT.removeCallbacks(run); run = null; end = null; to = null; }
            public void start() { final Float t = to; final Runnable e = end; to = null; end = null; if (run != null) android.os.Later.IT.removeCallbacks(run); if (t != null && t != v.alpha) moving++; run = () -> { run = null; if (t != null) v.alpha = t; if (e != null) e.run(); }; android.os.Later.IT.postDelayed(run, ms); }
        }
        public static int moving; }""",
    "android.os.Later": """public class Later {
    public static final Later IT = new Later();
    public static class Job { final long at; final Runnable r; Job(long at, Runnable r) { this.at = at; this.r = r; } } public final java.util.List<Job> jobs = new java.util.ArrayList<>(); long now;
    public void post(Runnable r) { postDelayed(r, 0); } public void postDelayed(Runnable r, long ms) { jobs.add(new Job(now + ms, r)); } public void removeCallbacks(Runnable r) { jobs.removeIf(j -> j.r == r); }
    public void go(long ms) { long end = now + ms; for (;;) { Job next = null; for (Job j : jobs) if (j.at <= end && (next == null || j.at < next.at)) next = j; if (next == null) break; jobs.remove(next); now = Math.max(now, next.at); next.r.run(); } now = end; }
}""",
    "android.widget.FrameLayout": "public class FrameLayout extends android.view.View { public final java.util.List<android.view.View> in = new java.util.ArrayList<>(); public FrameLayout(android.content.Context c) { super(c); } public void addView(android.view.View v, Object p) { v.params = p; in.add(v); } public void removeView(android.view.View v) { in.remove(v); } }",
    "android.widget.ImageView": "public class ImageView extends android.view.View { public enum ScaleType { FIT_XY, CENTER_CROP } public android.graphics.Bitmap shows; public ImageView(android.content.Context c) { super(c); } public void setImageBitmap(android.graphics.Bitmap b) { shows = b; } public void setImageDrawable(Object o) { shows = null; } public void setColorFilter(android.graphics.ColorFilter f) {} }",
    "android.widget.LinearLayout": "public class LinearLayout extends FrameLayout { public static class LayoutParams { public int width, height, topMargin; public LayoutParams(int w, int h) { width = w; height = h; } } public LinearLayout(android.content.Context c) { super(c); } public void setGravity(int g) {} }",
    "android.widget.TextView": "public class TextView extends android.view.View { public String text = \"\"; public TextView(android.content.Context c) { super(c); } public void setText(CharSequence s) { text = s.toString(); } public void setSingleLine(boolean b) {} public void setEllipsize(android.text.TextUtils.TruncateAt a) {} public void setGravity(int g) {} public void setMaxWidth(int w) {} public void setShadowLayer(float a, float b, float c, int d) {} public void setFontFeatureSettings(String s) {} }",
}
HOME = """package com.vesper.home;
import android.content.Context; import android.graphics.*; import android.view.View; import android.widget.*; import java.util.*;
class U { static final int W = 1920, H = 1080, WRAP = -2, MATCH = -1; static final android.os.Later MAIN = android.os.Later.IT; static final java.util.concurrent.Executor ART = r -> MAIN.postDelayed(r, 40); static Object flp(int w, int h, int g) { return new LinearLayout.LayoutParams(w, h); } static LinearLayout col(Context c) { return new LinearLayout(c); } static int alpha(int c, float a) { return c; } }
class V { static final int TEXT = -1; static final String SAME_DIGITS = "tnum"; static float eveningNow(Context c) { return 0f; } static int dp(float v) { return Math.round(v * 2); } static float dpf(float v) { return v * 2; } static int px(float v) { return Math.round(v * 2); } static int edge(Context c) { return 64; }
    static ImageView image(Context c, ImageView.ScaleType t) { return new ImageView(c); } static void round(View v, float r) {} static TextView text(Context c, String s, float sp, int w, int col) { return new TextView(c); } }
class HeroWall { static ColorFilter evening(float f) { return null; } }
class Glass { static void boxBlur(int[] a, int[] b, int w, int h, int r) {} }
class Sleep { static String clock(Context c, long ms) { return "23:24"; } }
class NowPlaying { interface Tell { void song(String name, String who, Bitmap picture); } static NowPlaying it; final Tell t; boolean on; NowPlaying(Context c, Tell t) { this.t = t; it = this; } void covers(int n) {} boolean canSkip; int skipped; boolean skip(int by) { if (canSkip) skipped += by; return canSkip; } void start() { on = true; } void stop() { on = false; } }
class Ambient {
//AMBIENT
}
public class Probe {
    static int checks; static void is(Object want, Object got, String what) { checks++; if (!Objects.equals(String.valueOf(want), String.valueOf(got))) throw new AssertionError(what + ": wanted " + want + ", got " + got); }
    static final Context c = new Context(); static FrameLayout root; static AmbientCover cover; static List<Boolean> told; static int blinks;
    static FrameLayout layer() { return (FrameLayout) root.in.get(0); } static FrameLayout inner() { return (FrameLayout) layer().in.get(0); } static LinearLayout card() { return (LinearLayout) inner().in.get(1); }
    /** What's to be seen: the cover and its words, or the film's picture. */
    static String seen() { if (layer().visible != View.VISIBLE || layer().alpha == 0) return "film"; ImageView i = (ImageView) card().in.get(0); return i.shows.of + " / " + ((TextView) card().in.get(1)).text; }
    static void begin() { U.MAIN.jobs.clear(); root = new FrameLayout(c); told = new ArrayList<>(); cover = new AmbientCover(c, root, told::add); cover.start(); }
    static void song(String name, Bitmap b) { NowPlaying.it.t.song(name, "Artist", b); } static Bitmap pic(String of) { return new Bitmap(of, 540); }

    public static void main(String[] a) {
        begin(); is("film", seen(), "no music"); song("One", null); U.MAIN.go(10_000); is("film", seen(), "a song without a cover never brings anything up"); is("[]", told, "nothing said either");
        song("One", pic("red")); U.MAIN.go(2_000); is("red / One", seen(), "its cover"); is("[true]", told, "the pictures stop");
        // the next album: the song first, its cover two seconds later
        song("Two", null); is("red / Two", seen(), "the words change at once"); U.MAIN.go(2_000); is("red / Two", seen(), "the cover waits"); song("Two", pic("blue")); U.MAIN.go(2_000); is("blue / Two", seen(), "and becomes the new one"); is("[true]", told, "never the films in between");
        U.MAIN.go(20_000); is("blue / Two", seen(), "and stays");
        // the same album, whose cover comes along once more as a new picture
        View.moving = 0; song("Three", null); U.MAIN.go(1_500); song("Three", pic("blue")); U.MAIN.go(10_000); is("blue / Three", seen(), "the same cover"); is(0, View.moving, "and it never blinked"); is("[true]", told, "nothing said");
        View.moving = 0; song("Four", pic("blue")); U.MAIN.go(3_000); is("blue / Four", seen(), "straight away too"); is(0, View.moving, "without a blink");
        // one that never sends a cover
        song("Bare", null); U.MAIN.go(2_990); is("blue / Bare", seen(), "not yet"); song("Bare 2", null); is("blue / Bare 2", seen(), "another one without"); U.MAIN.go(1_000); is("film", seen(), "three seconds after the first: the films, however many come"); is("[true, false]", told, "they start again");
        song("Late", pic("green")); U.MAIN.go(2_000); is("green / Late", seen(), "a cover after all"); is("[true, false, true]", told, "so it comes up");
        // it comes just as the old one fades out
        song("X", null); U.MAIN.go(3_100); is("[true, false, true, false]", told, "on its way out"); song("X", pic("green")); U.MAIN.go(3_000); is("green / X", seen(), "the same cover, back up"); is(true, told.get(told.size() - 1), "said so");
        song("Y", null); U.MAIN.go(2_990); song("Y", pic("green")); U.MAIN.go(5); is("green / Y", seen(), "at the very last moment"); U.MAIN.go(9_000); is("green / Y", seen(), "it stays");
        // stopped: as before
        song(null, null); U.MAIN.go(7_000); is("green / Y", seen(), "a pause: eight seconds"); song("Z", null); U.MAIN.go(2_000); is("green / Z", seen(), "then a song without: from there"); U.MAIN.go(3_000); is("film", seen(), "gone");
        song("One", pic("red")); U.MAIN.go(2_000); song(null, null); U.MAIN.go(9_000); is("film", seen(), "stopped: the films");
        song("One", pic("red")); U.MAIN.go(2_000); song("Two", null); cover.stop(0); is("film", seen(), "Ambient over"); int said = told.size(); U.MAIN.go(20_000); is(said, told.size(), "and nothing comes after"); song("Three", pic("blue")); U.MAIN.go(5_000); is("film", seen(), "no late cover either");

        // Rest: black over everything, and only its clock moves
        root = new FrameLayout(c); View under = new View(c); root.addView(under, null); final int[] black = {0}; U.MAIN.jobs.clear();
        Rest r = new Rest(c, root, 0, false, Rest.FADE_MS, () -> black[0]++); TextView clock = (TextView) r.in.get(0);
        is(2, root.in.size(), "over it"); is(0f, r.alpha, "it comes slowly"); is(0, black[0], "the pictures aren't let go of while they can be seen"); is("23:24", clock.text, "the time is there from the start"); U.MAIN.go(Rest.FADE_MS + 10); is(1f, r.alpha, "black"); is(1, black[0], "now they can go");
        Set<String> at = new HashSet<>(); String was = clock.x + "," + clock.y; at.add(was); for (int i = 1; i < 6; i++) { r.move(i); U.MAIN.go(100); is(was, clock.x + "," + clock.y, "it goes out first"); U.MAIN.go(3_000); String now = clock.x + "," + clock.y; is(true, !now.equals(was), "another place"); is(1f, clock.alpha, "and it's back"); was = now; at.add(now);
            is(true, clock.x >= 0 && clock.x + 200 <= U.W && clock.y >= 0 && clock.y + 80 <= U.H, "wholly on the screen"); }
        is(6, at.size(), "six places in six minutes"); r.go(root, 300); U.MAIN.go(400); is("[" + under + "]", root.in, "a button: away with it"); is(1, black[0], "told once");
        r = new Rest(c, root, 3, true, Rest.FADE_MS, () -> black[0]++); is(1f, r.alpha, "Reduced motion: at once"); is(2, black[0], "black already"); clock = (TextView) r.in.get(0); was = clock.x + "," + clock.y; r.move(4); is(true, !was.equals(clock.x + "," + clock.y), "it jumps"); r.go(root, 300); is(1, root.in.size(), "and it's gone at once");
        r = new Rest(c, root, 3, false, Rest.FADE_MS, () -> black[0]++); U.MAIN.go(1_000); r.go(root, 300); U.MAIN.go(9_000); is(2, black[0], "a button while it fades in: the pictures stay"); is(1, root.in.size(), "and nothing is left over them");
        Context.plays = true; is(true, Rest.sound(c), "Android says something plays"); Context.plays = false; is(false, Rest.sound(c), "and that it's quiet");
        System.out.println("PASS the cover and Rest: " + checks + " checks");
    }
}
""".replace("//AMBIENT", block("Ambient", "    static float[] nudge(int step)") + block("Ambient", "    static float[] roam(int step)") + line("Ambient", "    private static final float[][] ROAM"))

java = Path(os.environ["JAVA_HOME"]) / "bin" if os.environ.get("JAVA_HOME") else Path("")
with tempfile.TemporaryDirectory() as tmp:
    names = []
    for key, text in ANDROID.items():
        package, name = key.rsplit(".", 1) if key.rsplit(".", 1)[1][0].isupper() else (key, "Context" if key.endswith("content") else "AudioManager")
        names.append(Path(tmp) / package.replace(".", "/") / (name + ".java"))
        names[-1].parent.mkdir(parents=True, exist_ok=True)
        names[-1].write_text("package " + package + ";\n" + text, encoding="utf-8")
    for name, text in {"Probe": HOME, "AmbientCover": (src / "AmbientCover.java").read_text(encoding="utf-8"), "Rest": (src / "Rest.java").read_text(encoding="utf-8")}.items():
        names.append(Path(tmp) / (name + ".java"))
        names[-1].write_text(text, encoding="utf-8")
    subprocess.run([str(java / "javac"), "-nowarn", "-encoding", "UTF-8", "-d", tmp + "/out"] + [str(n) for n in names], check=True)
    subprocess.run([str(java / "java"), "-Dfile.encoding=UTF-8", "-cp", tmp + "/out", "com.vesper.home.Probe"], check=True)
