#!/usr/bin/env python3
"""Which logos count as black (GuideActivity.darkLogo, block) and which of those are a colour after all (LogoFit.coloured): the real code, on
painted ones. GitHub #35: a dark red film's name isn't black; letters in a dark badge don't go white with it."""
import os, pathlib, subprocess, sys, tempfile

home = pathlib.Path(__file__).resolve().parents[2]
src = home / "launcher/src/com/vesper/home"
java = pathlib.Path(os.environ["JAVA_HOME"]) / "bin" if os.environ.get("JAVA_HOME") else None
tool = lambda n: str(java / n) if java else n
guide, fit = ((src / f).read_text(encoding="utf-8") for f in ("GuideActivity.java", "LogoFit.java"))
def block(text, start): at = text.index(start); return text[at:text.index("\n    }\n", at) + 7]
def line(text, start): at = text.index(start); return text[at:text.index("\n", at) + 1]
CODE = """import java.util.*;
public class Probe {
    static class Bitmap { final int w, h; final int[] p; Bitmap(int w, int h) { this.w = w; this.h = h; p = new int[w * h]; } boolean hasAlpha() { return true; } int getWidth() { return w; } int getHeight() { return h; } int getPixel(int x, int y) { return p[y * w + x]; }
        Bitmap box(int x0, int y0, int x1, int y1, int c) { for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) p[y * w + x] = 0xFF000000 | c; return this; } }
    static class GuideActivity { static boolean block(Bitmap b, float share) { return Probe.block(b, share); } }
    static final Map<Bitmap, Boolean> DARK_LOGOS = new WeakHashMap<>();
//CODE
    /** Seven letters with room between them: a name. */
    static Bitmap name(int c) { Bitmap b = new Bitmap(480, 160); for (int i = 0; i < 7; i++) b.box(20 + i * 64, 40, 58 + i * 64, 120, c).box(32 + i * 64, 60, 46 + i * 64, 100, 0); for (int i = 0; i < b.p.length; i++) if (b.p[i] == 0xFF000000 && c != 0) b.p[i] = 0; return b; }
    /** A filled badge with empty room around it, and letters in it. */
    static Bitmap badge(int c, int letters) { Bitmap b = new Bitmap(480, 320).box(100, 60, 380, 260, c); for (int i = 0; i < 4; i++) b.box(130 + i * 60, 110, 165 + i * 60, 210, letters); return b; }
    /** The same with round ends: it fills a bit less of its box. */
    static Bitmap capsule(int c, int letters) { Bitmap b = badge(c, letters); for (int y = 60; y < 260; y++) for (int x = 100; x < 380; x++) { int mx = x < 200 ? 200 : x >= 280 ? 279 : x; if ((x - mx) * (x - mx) + (y - 160) * (y - 160) > 10000) b.p[y * 480 + x] = 0; } return b; }
    static int checks;
    static void is(String want, Bitmap b, String what) { checks++; String got = !darkLogo(b) ? "as it is" : coloured(b) ? "in colour" : "white"; if (!want.equals(got)) throw new AssertionError(what + ": wanted " + want + ", got " + got); }
    public static void main(String[] a) {
        is("white", name(0x070707), "a black name"); is("white", name(0x3C3C3C), "a dark grey one"); is("as it is", name(0xF5F5F5), "a white one"); is("as it is", name(0xD51B24), "a bright red one");
        is("in colour", name(0xA30A0F), "a dark red one (Clayface)"); is("in colour", name(0xC20101), "and another (Resident Evil)"); is("in colour", name(0x7C1420), "the deep red one that was drawn");
        is("white", name(0x470808), "nearly black red"); is("white", name(0x0000A0), "deep blue: hard to read"); is("in colour", name(0x21396F), "a blue you can read once it's lighter");
        is("as it is", badge(0x101010, 0xFFFFFF), "a black badge with white letters: not one white block"); is("as it is", badge(0x8C0A0F, 0xFFFFFF), "a dark red one"); is("white", badge(0x101010, 0x303030), "black on black");
        is("white", badge(0x8C0A0F, 0x400000), "dark letters in a dark red block, which isn't made lighter: its name"); is("white", capsule(0x8C0A0F, 0x400000), "the same with round ends (Codex)"); is("as it is", capsule(0x8C0A0F, 0xFFFFFF), "and with letters you can read");
        if (!block(badge(0x8C0A0F, 0xFFFFFF)) || block(name(0xA30A0F)) || block(new Bitmap(40, 40))) throw new AssertionError("a badge is a block, a name isn't, nor is nothing"); checks += 3;
        System.out.println("PASS logos, black or a colour: " + checks + " checks");
    }
}
""".replace("//CODE", "".join([block(guide, "    static boolean darkLogo("), line(guide, "    static boolean block(Bitmap b) {"), block(guide, "    static boolean block(Bitmap b, float share) {"), line(fit, "    static final float PICTURE_SHARE"), block(fit, "    private static float[] gain("), line(fit, "    static final int COLOUR"), line(fit, "    static final double SEEN"), line(fit, "    static final double READS"), line(fit, "    static final float LIGHTER"),
    block(fit, "    static boolean coloured(int r,"), line(fit, "    private static int lit(int c,"), block(fit, "    private static boolean coloured(Bitmap bm)"), line(fit, "    private static double light(int p)"), line(fit, "    private static double linear("), line(fit, "    private static int alpha(") if "    private static int alpha(" in fit else "    static int alpha(int p) { return p >>> 24; }\n"]))
with tempfile.TemporaryDirectory() as tmp:
    p = pathlib.Path(tmp) / "Probe.java"; p.write_text(CODE, encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", tmp, str(p)], check=True)
    sys.exit(subprocess.run([tool("java"), "-Dfile.encoding=UTF-8", "-cp", tmp, "Probe"]).returncode)
