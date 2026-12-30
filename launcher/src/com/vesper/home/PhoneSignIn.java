package com.vesper.home;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Signing in on your phone (1.10), for an account that has no page of its own for that: email and password, and the TV
 * does the rest. {@link PhoneSetup} serves it, with its random address and limits; nothing else answers while it's up.
 *
 * Between the phone and the TV there's no https. So the page locks what you type, with a {@link #key} from the QR code: it's
 * after the #, which no browser ever sends. Whoever listens on your Wi-Fi sees the page and something unreadable.
 * Plain Java, without a Context, so the checks can ask it everything.
 */
final class PhoneSignIn implements PhoneSetup.Page {
    /** The TV's side, off the main thread. */
    interface Tv {
        /** Signs in; what to say when that didn't work, else null. Waits for the service. */
        String signIn(String email, String password);
        /** It worked, and the phone was told. */
        void done();
    }

    /** Goes after the # of the address in the QR code, and nowhere else. */
    final String key;
    private final byte[] secret = new byte[16];
    private final String name;
    private final Tv tv;
    /** The numbers of what has come in: each message counts once. */
    private final Set<String> had = new HashSet<>();
    private boolean done;

    /** {@code name}: of what you sign in to. */
    PhoneSignIn(String name, Tv tv) {
        this.name = name;
        this.tv = tv;
        new SecureRandom().nextBytes(secret);
        key = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
    }

    /** One at a time. Once it worked, it's over. */
    @Override public synchronized void answer(OutputStream out, String token, String method, String sub, String query, byte[] body) throws Exception {
        if (!done && "GET".equals(method) && "/".equals(sub)) {
            PhoneSetup.sendText(out, 200, PhoneSearch.HTML, page(token));
            return;
        }
        String sent = !done && "POST".equals(method) && body != null ? new String(body, StandardCharsets.US_ASCII) : "";
        String[] who = unlock(secret, sent);
        if (who == null || !had.add(sent.substring(0, 32))) { // not from this code's page, or somebody sends it again
            PhoneSetup.sendText(out, 404, PhoneSearch.HTML, closed());
            return;
        }
        String wrong = tv.signIn(who[0], who[1]);
        done = wrong == null;
        try {
            PhoneSetup.sendJson(out, 200, done ? "{\"ok\":true}" : "{\"wrong\":" + PhoneSetup.js(wrong) + "}");
        } finally {
            if (done) tv.done(); // also when the phone is gone
        }
    }

    // ---------------------------------------------------------------- the lock

    /**
     * {email, password} from what {@link #LOCK} made, or null when that wasn't done with this key. In it: 16 bytes that are
     * new every time, the seal over all of it (32), and the text, in whole pieces so its length doesn't tell.
     */
    static String[] unlock(byte[] secret, String hex) {
        if (hex.length() % 2 != 0 || !hex.matches("[0-9a-f]{100,}")) return null;
        byte[] all = new byte[hex.length() / 2];
        for (int i = 0; i < all.length; i++) all[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        byte[] once = Arrays.copyOf(all, 16), text = Arrays.copyOfRange(all, 48, all.length);
        if (!MessageDigest.isEqual(Arrays.copyOfRange(all, 16, 48), mac(secret, 2, once, text))) return null;
        for (int i = 0; i < text.length; i += 32) {
            byte[] over = mac(secret, 1, once, new byte[] {(byte) (i / 32)});
            for (int j = i; j < text.length && j < i + 32; j++) text[j] ^= over[j - i];
        }
        String[] who = new String(text, StandardCharsets.UTF_8).split("[\n\0]", 3);
        return who.length < 2 ? null : new String[] {who[0].trim(), who[1]};
    }

    /** HMAC-SHA256 of {@code kind} (1: to lock with, 2: the seal), {@code once} and {@code more}. */
    private static byte[] mac(byte[] secret, int kind, byte[] once, byte[] more) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(secret, "HmacSHA256"));
            m.update((byte) kind);
            m.update(once);
            return m.doFinal(more);
        } catch (Exception e) {
            throw new IllegalStateException(); // every Android has it
        }
    }

    /**
     * The other half, on the phone: lock(key, text). A browser keeps its own encryption for https, so SHA-256 is written out
     * here; its random numbers it does give. The two are checked against each other in phone_sign_in_probe.
     */
    static final String LOCK = "function sha(m){var K=[],H=[],w=[],n=2,c=0,i,j,l=m.length*8;"
            + "for(;c<64;n++){for(i=2;i*i<=n&&n%i;)i++;if(i*i>n){if(c<8)H[c]=Math.pow(n,1/2)*4294967296|0;K[c++]=Math.pow(n,1/3)*4294967296|0}}"
            + "m=m.concat(128);while(m.length%64!=56)m.push(0);m.push(0,0,0,0,l>>>24,l>>>16&255,l>>>8&255,l&255);"
            + "function r(x,b){return x>>>b|x<<32-b}"
            + "for(i=0;i<m.length;i+=64){var h=H.slice();for(j=0;j<64;j++){var a=w[j-15],b=w[j-2];"
            + "w[j]=j<16?m[i+4*j]<<24|m[i+4*j+1]<<16|m[i+4*j+2]<<8|m[i+4*j+3]:w[j-16]+(r(a,7)^r(a,18)^a>>>3)+w[j-7]+(r(b,17)^r(b,19)^b>>>10)|0;"
            + "var e=h[4],t=h[7]+(r(e,6)^r(e,11)^r(e,25))+(e&h[5]^~e&h[6])+K[j]+w[j]|0,f=h[0];"
            + "h=[t+(r(f,2)^r(f,13)^r(f,22))+(f&h[1]^f&h[2]^h[1]&h[2])|0,f,h[1],h[2],h[3]+t|0,e,h[5],h[6]]}"
            + "for(j=0;j<8;j++)H[j]=H[j]+h[j]|0}"
            + "var o=[];H.forEach(function(x){o.push(x>>>24,x>>>16&255,x>>>8&255,x&255)});return o}"
            + "function mac(k,m){k=k.slice();while(k.length<64)k.push(0);function x(v){return k.map(function(b){return b^v})}return sha(x(92).concat(sha(x(54).concat(m))))}"
            + "function lock(key,text){var k=atob(key.replace(/-/g,'+').replace(/_/g,'/')).split('').map(function(c){return c.charCodeAt(0)}),"
            + "once=[].slice.call(crypto.getRandomValues(new Uint8Array(16))),t=[].slice.call(new TextEncoder().encode(text)),i,o;while(t.length%128)t.push(0);"
            + "for(i=0;i<t.length;i++){if(i%32==0)o=mac(k,[1].concat(once,i/32));t[i]^=o[i%32]}"
            + "return once.concat(mac(k,[2].concat(once,t)),t).map(function(b){return(b<16?'0':'')+b.toString(16)}).join('')}";

    // ---------------------------------------------------------------- the page

    private String page(String token) {
        String field = " autocapitalize=off autocorrect=off spellcheck=false maxlength=200 placeholder='";
        return PhoneSearch.LOOK + "<style>input{margin:0 0 10px}button{width:100%;padding:14px;border-radius:12px;border:0;font:inherit;font-size:16px;font-weight:600;margin:0 0 10px;background:#ffb36b;color:#1a1208}"
                + "button[type=button]{background:rgba(255,255,255,.08);color:#f3f5fa}button:disabled{opacity:.5}.msg{font-size:15px;margin:4px 2px 14px}</style>"
                + "<h1>" + PhoneSetup.html(name) + "</h1><div id=all><p>" + PhoneSetup.html(Tr.s(R.string.ph_sub)) + "</p>"
                + "<form id=f novalidate><input id=m type=email autocomplete=username" + field + PhoneSetup.html(Tr.s(R.string.nc_email)) + "'>"
                + "<input id=p type=password autocomplete=current-password" + field + PhoneSetup.html(Tr.s(R.string.nc_password)) + "'>"
                + "<button id=go>" + PhoneSetup.html(Tr.s(R.string.nc_sign_in)) + "</button><button id=eye type=button>" + PhoneSetup.html(Tr.s(R.string.nc_show)) + "</button></form></div>"
                + "<div id=msg class=msg></div><p id=safe>" + PhoneSetup.html(Tr.s(R.string.ph_lock)) + "</p></div><script>" + LOCK
                + "var to=" + PhoneSetup.js("/" + token + "/sign-in") + ",busy=" + PhoneSetup.js(Tr.s(R.string.nc_busy)) + ",done=" + PhoneSetup.js(Tr.s(R.string.ph_done)) + ",over=" + PhoneSetup.js(Tr.s(R.string.ph_over))
                + ",show=" + PhoneSetup.js(Tr.s(R.string.nc_show)) + ",hide=" + PhoneSetup.js(Tr.s(R.string.nc_hide)) + ",key=location.hash.slice(1);"
                + "function el(i){return document.getElementById(i)}var m=el('m'),p=el('p'),go=el('go'),eye=el('eye');"
                + "function say(t,bad){el('msg').textContent=t;el('msg').className=bad?'msg err':'msg'}"
                + "function end(t,bad){p.value='';el('all').style.display=el('safe').style.display='none';say(t,bad)}"
                + "eye.onclick=function(){var s=p.type=='password';p.type=s?'text':'password';eye.textContent=s?hide:show};"
                + "el('f').onsubmit=function(e){e.preventDefault();if(go.disabled)return;if(!m.value.trim()){m.focus();return}if(!p.value){p.focus();return}"
                + "go.disabled=true;say(busy);fetch(to,{method:'POST',body:lock(key,m.value.trim()+'\\n'+p.value)}).then(function(r){if(!r.ok)throw 0;return r.json()})"
                + ".then(function(d){if(d.ok)end(done);else{go.disabled=false;say(d.wrong,true)}}).catch(function(){end(over,true)})};"
                + "if(!/^[\\w-]{22}$/.test(key))end(over,true)</script></body></html>"; // the address typed over: without its key
    }

    /** It has closed since, or the address is from another time. */
    @Override public String closed() { return PhoneSearch.LOOK + "<h1>Vesper Home</h1><p>" + PhoneSetup.html(Tr.s(R.string.ph_over)) + "</p></div></body></html>"; }
}
