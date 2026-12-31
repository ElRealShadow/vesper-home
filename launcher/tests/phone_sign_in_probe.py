"""Signing in on your phone (1.10): the page as the TV serves it, with its own script, against the TV's own code.

PhoneSignIn.java and PhoneSetup.java run as they are and answer over real connections; node plays the phone's browser, with
as much of a page as the script needs. Without node only the TV's half runs, with something the page once locked.
What it can't tell: how a real phone shows the page, and that its camera keeps what's after the #.
"""
import os
import re
import shutil
import subprocess
import tempfile
from pathlib import Path

root = Path(__file__).resolve().parents[2]
java_home = os.environ.get("JAVA_HOME")
tool = lambda n: str(Path(java_home) / "bin" / n) if java_home else shutil.which(n) or "/opt/homebrew/opt/openjdk@17/bin/" + n
android = sorted((Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or Path.home() / "Library/Android/sdk") / "platforms").glob("android-*/android.jar"), key=lambda j: j.parent.name == "android-30")[-1]  # 30 like the others: the newest may be too new for Java 17
classes = root / "launcher/build/classes"

PROBE = r'''
package com.vesper.home;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class PhoneProbe {
    static int n; static final List<String> did = Collections.synchronizedList(new ArrayList<>());
    static void eq(Object want, Object got, String what) { n++; if (!Objects.equals(want, got)) throw new AssertionError(what + ": expected [" + want + "], got [" + got + "]"); }
    static String[] ask(int port, String method, String path, String body) throws Exception {
        try (Socket s = new Socket("127.0.0.1", port)) {
            byte[] b = body.getBytes(StandardCharsets.UTF_8); s.setSoTimeout(8000);
            boolean only = b.length > PhoneSearch.MAX_BODY; // the TV hangs up without reading it: only said how much
            s.getOutputStream().write((method + " " + path + " HTTP/1.1\r\nHost: tv\r\n" + (method.equals("POST") ? "Content-Length: " + b.length + "\r\n" : "") + "\r\n").getBytes(StandardCharsets.US_ASCII)); if (method.equals("POST") && !only) s.getOutputStream().write(b); s.getOutputStream().flush();
            String all = new String(s.getInputStream().readAllBytes(), StandardCharsets.UTF_8); int i = all.indexOf("\r\n\r\n"); return new String[] {all.substring(9, 12), all.substring(i + 4)};
        }
    }
    static Process node; static BufferedReader says; static PrintStream tell;
    /** What the phone's page does with these fields: what it says, whether that's bad, and what went over the network. */
    static String[] phone(String... with) throws Exception { tell.println(String.join("\t", with)); String s = says.readLine(); if (s == null) throw new AssertionError("node stopped"); return s.split("\t", -1); }

    public static void main(String[] a) throws Exception {
        Tr.use(new Tr.Source() { public String text(int id, boolean e) { for (java.lang.reflect.Field f : R.string.class.getFields()) try { if (f.getInt(null) == id) return "<" + f.getName() + "'>"; } catch (Exception x) {} return "?"; } public String plural(int id, int c, boolean e) { return "?"; } public Locale locale() { return Locale.ROOT; } });
        // the TV's half, with what the page locked once
        byte[] key = new byte[16]; for (int i = 0; i < 16; i++) key[i] = (byte) (i * 17);
        eq("[alex@home.test, p\u00e4ss w\u00f6rd \u20ac\ud83c\udfac]", Arrays.toString(PhoneSignIn.unlock(key, ONCE)), "what the page locks, the TV opens");
        for (int i = 0; i < ONCE.length(); i += 7) { String bad = ONCE.substring(0, i) + (ONCE.charAt(i) == '0' ? '1' : '0') + ONCE.substring(i + 1); eq(null, PhoneSignIn.unlock(key, bad), "one letter changed on the way, at " + i); }
        key[15] ^= 1; eq(null, PhoneSignIn.unlock(key, ONCE), "another key"); key[15] ^= 1;
        for (String bad : new String[] {"", "00", ONCE.substring(2), ONCE.substring(0, ONCE.length() - 1), ONCE.substring(0, 96), ONCE.toUpperCase(Locale.ROOT), "alex@home.test\nsecret", ONCE + "00"}) eq(null, PhoneSignIn.unlock(key, bad), "not what the page makes: " + bad.length());

        final String[] wrong = {null}; final Runnable[] meanwhile = {null};
        PhoneSignIn page = new PhoneSignIn("Nuvio </script><b> Connect", new PhoneSignIn.Tv() {
            public String signIn(String m, String p) { did.add(m + "|" + p); if (meanwhile[0] != null) meanwhile[0].run(); return wrong[0]; } public void done() { did.add("done"); }
        });
        eq(true, page.key.matches("[\\w-]{22}"), "128 bits: " + page.key.length()); eq(false, page.key.equals(new PhoneSignIn("x", null).key), "a new one every time");
        PhoneSetup server = new PhoneSetup(page); eq(false, server.setup(), "a page of its own"); URL u = new URL(server.start()); int port = u.getPort(); String base = u.getPath();
        eq(true, QrCode.encode("http://192.168.100.200:65535" + base + "#" + page.key).length > 0, "it fits in the code");
        String[] r = ask(port, "GET", base, ""); eq("200", r[0], "the page"); eq(false, r[1].contains(page.key), "without its key"); eq(false, r[1].contains("</script><b>"), "a name can't break out of it"); eq(true, r[1].indexOf("</script>") == r[1].lastIndexOf("</script>"), "one script");
        eq("404", ask(port, "GET", "/deadbeef", "")[0], "another address"); for (String p : "//ROUTES".split(",")) eq("404", ask(port, p.split(" ")[0], base + p.split(" ")[1], "{}")[0], "nothing of the setup: " + p);
        eq("404", ask(port, "POST", base + "/sign-in", ONCE)[0], "locked with another key"); eq("404", ask(port, "POST", base + "/sign-in", String.join("", Collections.nCopies(3000, "a")))[0], "far too much"); eq("[]", did.toString(), "the TV tried nothing");
        if (a.length > 0) {
            node = new ProcessBuilder(a[0], "phone.cjs", "http://127.0.0.1:" + port + base).redirectError(ProcessBuilder.Redirect.INHERIT).start(); says = new BufferedReader(new InputStreamReader(node.getInputStream(), StandardCharsets.UTF_8)); tell = new PrintStream(node.getOutputStream(), true, "UTF-8");
            String[] p = phone("", "a", "b"); eq("<ph_over'>|msg err|none", p[0] + "|" + p[1] + "|" + p[2], "the address typed over: no key, so no fields");
            p = phone(page.key, "", ""); eq("m", p[4], "nothing typed: the email first"); eq("", p[3], "nothing sent"); p = phone(page.key, "alex@home.test", ""); eq("p", p[4], "then the password"); eq("", p[3], "nor now");
            wrong[0] = "No \"entry\""; p = phone(page.key, " alex@home.test ", "p\u00e4ss w\u00f6rd \u20ac\ud83c\udfac "); eq("[alex@home.test|p\u00e4ss w\u00f6rd \u20ac\ud83c\udfac ]", did.toString(), "as it was typed"); eq("No \"entry\"|msg err||enabled", p[0] + "|" + p[1] + "|" + p[2] + "|" + p[5], "what's wrong, and the fields stay"); eq("p\u00e4ss w\u00f6rd \u20ac\ud83c\udfac ", p[6], "also what was typed");
            String sent = p[3]; eq("404", ask(port, "POST", base + "/sign-in", sent)[0], "the same again, from someone who listened"); eq(1, did.size(), "isn't tried again"); eq(true, sent.matches("[0-9a-f]+"), "unreadable"); eq(352, sent.length(), "and it doesn't tell how long the password is"); eq(false, sent.equals(phone(page.key, "alex@home.test", "p\u00e4ss w\u00f6rd \u20ac\ud83c\udfac ")[3]), "never the same twice"); did.clear();
            eq("<ph_over'>|msg err", String.join("|", Arrays.copyOf(phone(new PhoneSignIn("x", null).key, "alex@home.test", "x"), 2)), "an older code"); eq("[]", did.toString(), "tried nothing");
            String mail = String.join("", Collections.nCopies(200, "m")), word = String.join("", Collections.nCopies(200, "w")); phone(page.key, mail, word); eq("[" + mail + "|" + word + "]", did.toString(), "as long as the fields let you"); did.clear();
            for (int len = 1; len < 140; len += 9) { word = String.join("", Collections.nCopies(len, "z")); phone(page.key, "a@b", word); eq("[a@b|" + word + "]", did.toString(), "any length: " + len); did.clear(); }
            wrong[0] = null; p = phone(page.key, "alex@home.test", "right"); eq("<ph_done'>|msg|none", p[0] + "|" + p[1] + "|" + p[2], "right: the fields go"); eq("", p[6], "and the password"); eq("[alex@home.test|right, done]", did.toString(), "and the TV goes on, once it was said"); did.clear();
            eq("404", ask(port, "GET", base, "")[0], "it worked: that's the end of the page"); eq("404", ask(port, "POST", base + "/sign-in", p[3])[0], "also for what was sent before"); eq("[]", did.toString(), "nothing again");
            java.lang.reflect.Field had = PhoneSignIn.class.getDeclaredField("had"); had.setAccessible(true); ((Collection<?>) had.get(page)).clear(); eq("404", ask(port, "POST", base + "/sign-in", p[3])[0], "and for one it never had: signing in is over"); eq("[]", did.toString(), "nothing tried");
            server.stop(); eq("<ph_over'>|msg err", String.join("|", Arrays.copyOf(phone(page.key, "alex@home.test", "x"), 2)), "the card on the TV closed"); node.destroy();
        }
        server.stop(); System.out.println("PASS: signing in on your phone (" + n + " checks" + (a.length > 0 ? "" : "; no node here, so only the TV's half") + ")"); System.exit(0);
    }
    /** Locked by LOCK with the key 00 11 22 … ff and 00 01 02 … 0f as its random numbers. */
    static final String ONCE = "//ONCE";
}
'''

# A page as small as the script needs. A line in: the key after the #, the email, the password. A line out: what it says, how, whether the fields
# are gone, what was sent, what has the focus, whether the button works, the password that's left.
PHONE = r'''
const [,, url] = process.argv; let html;
async function visit(key, mail, word) {
  if (!html) html = await (await fetch(url)).text();
  const el = {}, sent = []; let focus = '', submit;
  for (const m of html.matchAll(/ id=(\w+)/g)) el[m[1]] = {id: m[1], value: '', style: {}, textContent: '', className: '', type: '', disabled: false, focus() { focus = this.id; }};
  Object.defineProperty(el.f, 'onsubmit', {set(f) { submit = f; }}); el.p.type = 'password';
  let answered = Promise.resolve(); const location = {hash: key ? '#' + key : ''}, document = {getElementById: i => el[i]};
  const ask = (to, o) => { sent.push(o.body); return answered = fetch(new URL(to, url), o); };
  new Function('location', 'document', 'fetch', html.match(/<script>([\s\S]*)<\/script>/)[1])(location, document, ask);
  el.eye.onclick(); if (el.p.type !== 'text') throw 'show'; el.eye.onclick(); if (el.p.type !== 'password') throw 'hide';
  if (el.all.style.display !== 'none') { el.m.value = mail; el.p.value = word; submit({preventDefault() {}}); if (sent.length) { if (!el.go.disabled) throw 'twice'; submit({preventDefault() {}}); if (sent.length > 1) throw 'sent twice'; } }
  await answered.catch(() => 0); await new Promise(r => setTimeout(r, 15));
  return [el.msg.textContent, el.msg.className, el.all.style.display || '', sent.join(), focus, el.go.disabled ? 'disabled' : 'enabled', el.p.value].join('\t');
}
if (process.argv[2] === 'once') {
  const LOCK = require('fs').readFileSync(0, 'utf8'), fixed = {getRandomValues: a => { a.forEach((_, i) => a[i] = i); return a; }};
  const own = new Function('crypto', LOCK + ';return [lock, sha, mac]')(fixed), c = require('crypto'); let bad = 0;
  for (let n = 0; n < 200; n++) { const b = [...c.randomBytes(n)], k = [...c.randomBytes(16)]; if (Buffer.from(own[1](b)).toString('hex') !== c.createHash('sha256').update(Buffer.from(b)).digest('hex') || Buffer.from(own[2](k, b)).toString('hex') !== c.createHmac('sha256', Buffer.from(k)).update(Buffer.from(b)).digest('hex')) bad++; }
  if (bad) { console.error('the page\'s SHA-256 is wrong: ' + bad + ' of 200'); process.exit(1); }
  process.stdout.write(own[0](Buffer.from([...Array(16).keys()].map(i => i * 17)).toString('base64url'), 'alex@home.test\np\u00e4ss w\u00f6rd \u20ac\ud83c\udfac'));
} else require('readline').createInterface({input: process.stdin}).on('line', l => { run = run.then(() => visit(...l.split('\t'))).then(s => console.log(s), e => { console.error(e); process.exit(1); }); });
let run = Promise.resolve();
'''

# made by the page's own script, so the TV's half can be checked where there's no node
ONCE = "000102030405060708090a0b0c0d0e0ff7f3b026dc5262681054407735cd9a96bca1bce046b0610adcea26e8f35f50bcc45c5dd1014037340985f86b6feddec50760c7e2c47225a9e56a626a01a9b890514a36a419a09f71c9383370b7a6892df52ebd75d0391db36b273cba06d1eb2002f99ffe23cbd689386edb9d23bd307960d5b7f265e7c1dc2920d877c92df9a70e9c38b1c3c28c354cf10dd8a1f11841971e88afc6d57dfc5646b7ab0b16607f"

source = (root / "launcher/src/com/vesper/home/PhoneSignIn.java").read_text(encoding="utf-8")
lock = "".join(eval(p) for p in re.findall(r'"(?:[^"\\]|\\.)*"', source[source.index("static final String LOCK ="):source.index("// ---------------------------------------------------------------- the page")]))
setup = (root / "launcher/src/com/vesper/home/PhoneSetup.java").read_text(encoding="utf-8")
routes = [m + " " + p for m, p in re.findall(r'"(GET|POST)"\.equals\(method\) && "(/[a-z-]+)"\.equals\(sub\)', setup)] + ["POST /", "PUT /sign-in", "GET /sign-in", "POST /sign-in/x"]
assert len(routes) >= 22 and "GET /backup" in routes and "POST /config" in routes, routes
node = shutil.which("node")
with tempfile.TemporaryDirectory(prefix="vesper-phone-sign-in-") as work:
    folder = Path(work)
    (folder / "phone.cjs").write_text(PHONE, encoding="utf-8")
    if node:
        now = subprocess.run([node, "phone.cjs", "once"], cwd=folder, input=lock, capture_output=True, text=True, encoding="utf-8")
        if now.returncode or now.stdout != ONCE:
            raise SystemExit("FAILED: the page locks another way than it did: " + (now.stderr or now.stdout))
    (folder / "PhoneProbe.java").write_text(PROBE.replace("//ONCE", ONCE).replace("//ROUTES", ",".join(routes)), encoding="utf-8")
    home = root / "launcher/src/com/vesper/home"
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-cp", f"{classes}{os.pathsep}{android}", "-d", ".", "PhoneProbe.java", home / "PhoneSignIn.java", home / "PhoneSetup.java", home / "PhoneSearch.java"], cwd=folder, check=True, stderr=subprocess.DEVNULL)
    subprocess.run([tool("java"), "-Dfile.encoding=UTF-8", "-cp", os.pathsep.join([".", str(classes), str(android)]), "com.vesper.home.PhoneProbe"] + ([node] if node else []), cwd=folder, check=True, timeout=90)
