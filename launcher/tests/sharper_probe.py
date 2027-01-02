"""How a picture is downloaded (Img.fetch, as it is in the app) when TMDB doesn't have the size that was asked for, and what
stands in for one that can't be had now (Img.here), with a pretend internet and a real folder (1.10.1)."""
from pathlib import Path
import os
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"
img = (src / "Img.java").read_text(encoding="utf-8")


def block(text, start):
    """A whole method or class, from its first line to its closing brace."""
    assert text.count(start) == 1, "not exactly once: " + start
    i = text.index(start)
    return text[i:text.index("\n    }\n", i) + 7]


PROBE = """package com.vesper.home;
import java.io.*; import java.net.*; import java.nio.file.*; import java.util.*;
public class Probe {
    static final java.util.Set<String> GONE = new java.util.HashSet<>();
    static class Context { InputStream open(Uri u) { throw new AssertionError("not from here"); } Context getContentResolver() { return this; } File getCacheDir() { return dir.getParentFile(); } InputStream openInputStream(Uri u) { return open(u); } }
    static class Uri { static Uri parse(String s) { return new Uri(); } }
//DISK
    static final Set<String> activeParts = new HashSet<>(); static File dir; static int published;
    static void trimSoon(Context c) {} static int noRoom, tidied; static final Object DISK_LOCK = new Object(); static void used(Context c) { tidied++; if (noRoom < 9) noRoom = 0; } static void publish(File tmp, File out) throws IOException { published++; Files.move(tmp.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING); }
    static File file(Context c, String uri) { return new File(dir, Integer.toHexString(uri.hashCode())); }
//HERE
    static final Map<String, Object> net = new HashMap<>(); static final List<String> asked = new ArrayList<>();
    /** The pretend internet: an answer's number, or the bytes. Nothing known: no connection. */
    static class Con extends HttpURLConnection {
        final Object answer; Con(URL u) { super(u); String s = u.toString(); asked.add(s.substring(s.indexOf("/p/") + 3)); answer = net.get(s); }
        public void connect() {} public void disconnect() {} public boolean usingProxy() { return false; }
        public int getResponseCode() throws IOException { if (answer == null) throw new IOException("no internet"); return answer instanceof Integer ? (Integer) answer : ((String) answer).startsWith("to ") ? 302 : 200; }
        public String getHeaderField(String n) { return answer instanceof String && ((String) answer).startsWith("to ") ? ((String) answer).substring(3) : null; }
        public InputStream getInputStream() throws IOException { if (noRoom > 0) throw new IOException("write failed: ENOSPC (No space left on device)"); if (getResponseCode() != 200) throw new IOException("no"); return new ByteArrayInputStream(((String) answer).getBytes()); }
    }
    static int checks; static void is(Object want, Object got, String what) { checks++; if (!Objects.equals(String.valueOf(want), String.valueOf(got))) throw new AssertionError(what + ": wanted " + want + ", got " + got); }
    static String at(String size, String f) { return "https://image.tmdb.org/t/p/" + size + "/" + f; }
    static final Context c = new Context();
    /** What's on the TV after asking for it: the bytes, or why not. */
    static String get(String uri) { asked.clear(); File f = file(c, uri); f.delete(); try { fetch(c, uri, f); return new String(Files.readAllBytes(f.toPath())); } catch (Exception e) { return "no: " + e.getMessage(); } }
    static int left() { return dir.listFiles((d, n) -> n.endsWith(".part")).length; }

    public static void main(String[] a) throws Exception {
        dir = new File(a[0], "img"); dir.mkdir(); URL.setURLStreamHandlerFactory(p -> new URLStreamHandler() { protected URLConnection openConnection(URL u) { return new Con(u); } });
        String full = Sizes.FULL;
        net.put(at(full, "a.jpg"), "full"); net.put(at("original", "a.jpg"), "whole");
        is("full", get(at(full, "a.jpg")), "it's there"); is("[" + full + "/a.jpg]", asked, "asked for once");
        // a picture that's gone: no reason to give the size up
        net.put(at(full, "gone.jpg"), 404); net.put(at("original", "gone.jpg"), 404);
        is("no: HTTP 404", get(at(full, "gone.jpg")), "a picture that isn't there at all"); is("[" + full + "/gone.jpg, original/gone.jpg]", asked, "both tried");
        is("full", get(at(full, "a.jpg")), "and the next film is asked for in full HD again");
        // no connection, or TMDB is busy: that says nothing about the size
        is("no: no internet", get(at(full, "nowhere.jpg")), "no internet"); is("[" + full + "/nowhere.jpg]", asked, "nothing else tried");
        net.put(at(full, "busy.jpg"), 503); net.put(at("original", "busy.jpg"), "whole"); is("no: HTTP 503", get(at(full, "busy.jpg")), "too busy: an ordinary failure"); is(1, asked.size(), "the original isn't fetched for that");
        // the size went away
        net.put(at(full, "b.jpg"), 400); net.put(at("original", "b.jpg"), "whole b");
        is("whole b", get(at(full, "b.jpg")), "the original, under the address it was asked by"); is("[" + full + "/b.jpg, original/b.jpg]", asked, "one question more");
        net.put(at(full, "d.jpg"), 400); net.put(at("original", "d.jpg"), "whole d"); is("whole d", get(at(full, "d.jpg")), "the next one"); is("[original/d.jpg]", asked, "and from then on straight away");
        is("no: no internet", get(at("w1280", "d.jpg")), "the smaller size is another matter");
        // a film's name
        net.put(at("w1280", "n.png"), 404); net.put(at("w500", "n.png"), "name"); is("name", get(at("w1280", "n.png")), "a name as it was before"); get(at("w1280", "m.png")); is("[w500/m.png]", asked, "and the next one too");
        net.put(at("w780", "x.jpg"), 404); is("no: HTTP 404", get(at("w780", "x.jpg")), "other sizes: as before"); is(1, asked.size(), "asked once");
        net.put("https://example.org/p/x.jpg", "to https://image.tmdb.org/t/p/w300/x.jpg"); net.put(at("w300", "x.jpg"), "moved"); is("moved", get("https://example.org/p/x.jpg"), "sent on to another address, as before");
        // the TV is full: room is made, and this picture comes all the same
        noRoom = 1; is("whole", get(at(full, "a.jpg")), "once there's room"); is(1, tidied, "made at once"); is(2, asked.size(), "asked for once more");
        noRoom = 9; is("no: write failed: ENOSPC (No space left on device)", get(at(full, "a.jpg")), "still full: not for ever"); is(2, asked.size(), "twice"); noRoom = 0;
        // hardly any pictures here: some of them go all the same, the oldest
        for (File f : dir.listFiles()) f.delete();
        for (int i = 0; i < 8; i++) { File f = file(c, "old" + i); Files.write(f.toPath(), new byte[1000]); f.setLastModified(System.currentTimeMillis() - (20 - i) * 60_000L); }
        noRoom = 1; get(at(full, "a.jpg")); String kept = ""; for (int i = 0; i < 8; i++) if (file(c, "old" + i).exists()) kept += i; is("4567", kept, "half of them made room"); tidy(c, false); is(5, dir.listFiles().length, "without that nothing goes");
        tidied = 0; get(at(full, "nowhere.jpg")); is(0, tidied, "without internet nothing is thrown away");
        is(0, left(), "no half files left behind"); is(0, activeParts.size(), "and none believed to be on its way");
        // can't be had now: another size that's on this TV
        for (File f : dir.listFiles()) f.delete();
        is("null", here(c, at(full, "a.jpg"), 1920), "none on the TV"); Files.write(file(c, at("w780", "a.jpg")).toPath(), "x".getBytes()); is("null", here(c, at(full, "a.jpg"), 1920), "a small one isn't blown up to the whole screen");
        Files.write(file(c, at("w1280", "a.jpg")).toPath(), "x".getBytes()); is(at("w1280", "a.jpg"), here(c, at(full, "a.jpg"), 1920), "1280 will do"); Files.write(file(c, at("original", "a.jpg")).toPath(), "x".getBytes()); is(at("original", "a.jpg"), here(c, at(full, "a.jpg"), 1920), "the original is better");
        Files.write(file(c, at("w500", "n.png")).toPath(), "x".getBytes()); is(at("w500", "n.png"), here(c, at("w1280", "n.png"), 880), "the name of before the update"); Files.write(file(c, at("w500", "e.png")).toPath(), new byte[0]); is("null", here(c, at("w1280", "e.png"), 880), "an empty file isn't one");
        is("null", here(c, "https://example.org/x.jpg", 1920), "another site's: nothing");
        System.out.println("PASS TMDB's sizes: " + checks + " checks");
    }
//FETCH
}
""".replace("//HERE", block(img, "    private static String here(Context c,") + block(img, "    private static boolean needsDownload(Context c,")).replace("//DISK", block(img, "    static final class Disk {")).replace("//FETCH", "".join(block(img, "    " + m) for m in ("private static void fetch(Context c, String uri, File out)", "private static File part(", "private static void fetchOnce(", "private static void tidy(")))

java = Path(os.environ["JAVA_HOME"]) / "bin" if os.environ.get("JAVA_HOME") else Path("")
with tempfile.TemporaryDirectory() as tmp:
    files = {"Probe": PROBE, "Sizes": (src / "Sizes.java").read_text(encoding="utf-8")}
    names = []
    for name, text in files.items():
        names.append(Path(tmp) / (name + ".java"))
        names[-1].write_text(text, encoding="utf-8")
    (Path(tmp) / "pictures").mkdir()
    subprocess.run([str(java / "javac"), "-nowarn", "-encoding", "UTF-8", "-d", tmp + "/out"] + [str(n) for n in names], check=True)
    subprocess.run([str(java / "java"), "-Dfile.encoding=UTF-8", "-cp", tmp + "/out", "com.vesper.home.Probe", tmp + "/pictures"], check=True)
