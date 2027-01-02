package com.vesper.home;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * What every account on this TV needs (1.10; Nuvio's and a {@link Tracker}'s): asking its service, and keeping the sign-in.
 *
 * Each sign-in is in a file of its own, encrypted with a key of its own that never leaves this TV: not in a backup, a log
 * or a bug report. No error in here says what was sent or answered.
 */
final class SignIn {
    /** An answer is never bigger than this. */
    private static final int MOST = 8 << 20;

    private SignIn() {}

    // ---------------------------------------------------------------- asking

    static final class Answer {
        final int code;
        final String body;
        /** So long the service wants to be left alone. 0: it doesn't say so. */
        long rest;
        /** How many questions are left today. -1: it doesn't say so. */
        int left = -1;

        Answer(int code, String body) {
            this.code = code;
            this.body = body;
        }

        IOException bad() { return new IOException(); }

        JSONArray list() throws IOException {
            try {
                return new JSONArray(body);
            } catch (JSONException e) {
                throw new IOException();
            }
        }

        JSONObject object() throws IOException {
            try {
                return new JSONObject(body);
            } catch (JSONException e) {
                throw new IOException();
            }
        }
    }

    /** Sends {@code body}, or only asks when that's null. {@code headers}: a name, what it says (null: left out), the next name. */
    static Answer send(String url, String body, String... headers) throws IOException {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setInstanceFollowRedirects(false); // a pass goes to its own service and nowhere else
            con.setConnectTimeout(8000);
            con.setReadTimeout(12000);
            con.setRequestProperty("User-Agent", "VesperHome/2.0 (Android TV)");
            for (int i = 0; i < headers.length; i += 2) if (headers[i + 1] != null) con.setRequestProperty(headers[i], headers[i + 1]);
            if (body != null) {
                con.setRequestMethod("POST");
                con.setDoOutput(true);
                try (OutputStream out = con.getOutputStream()) { out.write(body.getBytes(StandardCharsets.UTF_8)); }
            }
            int code = con.getResponseCode();
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try (InputStream in = code >= 400 ? con.getErrorStream() : con.getInputStream()) {
                byte[] buf = new byte[8192];
                for (int n; in != null && (n = in.read(buf)) > 0; ) {
                    b.write(buf, 0, n);
                    if (b.size() > MOST) throw new IOException();
                }
            }
            Answer a = new Answer(code, b.toString("UTF-8"));
            a.rest = rest(code, con.getHeaderField("Retry-After"), con.getHeaderFieldDate("Retry-After", 0) - System.currentTimeMillis());
            a.left = con.getHeaderFieldInt("X-RateLimit-Remaining", -1);
            return a;
        } catch (IOException | RuntimeException e) {
            throw new IOException(); // without what it was: that can have the address in it
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /** Too much asked: as long as it says, in seconds or as a date ({@code until} that), a day at most; a minute when it doesn't. */
    static long rest(int code, String said, long until) {
        if (code != 429 && (code != 503 || said == null)) return 0;
        long ms = said != null && said.trim().matches("\\d{1,9}") ? Long.parseLong(said.trim()) * 1000 : until > 0 ? until : 60_000;
        return Math.max(1000, Math.min(ms, 24 * 60 * 60_000));
    }

    // ---------------------------------------------------------------- on this TV

    private static AtomicFile file(Context c, String name) { return new AtomicFile(new File(c.getNoBackupFilesDir(), name)); }

    /** What's kept as {@code name}; it throws when there's nothing, or nothing this TV can read any more. */
    static JSONObject read(Context c, String name) throws Exception {
        return new JSONObject(new String(open(name, file(c, name).readFully()), StandardCharsets.UTF_8));
    }

    /** What's kept isn't one of ours. */
    static final class Gone extends Exception {}

    /** How often each couldn't be read, since Vesper started. */
    private static final java.util.Map<String, Integer> UNREAD = new java.util.HashMap<>();
    /** So often in a row is no moment any more. */
    static final int GIVE_UP = 20;

    /**
     * Why {@link #read} threw: true when what's kept as {@code name} is really gone. A TV that just started can be too busy to
     * open it (its key is with Android): then it's false, and it's read again later. Until 1.10.1 you were signed out for good.
     */
    static boolean lost(String name, Exception e) {
        if (e instanceof java.io.FileNotFoundException || e instanceof Gone || e instanceof JSONException || e instanceof javax.crypto.AEADBadTagException
                || e instanceof android.security.keystore.KeyPermanentlyInvalidatedException) return true;
        synchronized (UNREAD) { return UNREAD.merge(name, 1, Integer::sum) >= GIVE_UP; }
    }

    /** Keeps it; it throws when this TV can't write it down safely. Encrypting takes a TV a moment: off the main thread. */
    static void write(Context c, String name, JSONObject o) throws Exception {
        AtomicFile f = file(c, name);
        FileOutputStream out = null;
        try {
            byte[] shut = shut(name, o.toString().getBytes(StandardCharsets.UTF_8));
            out = f.startWrite();
            out.write(shut);
            f.finishWrite(out);
        } catch (Exception e) {
            if (out != null) f.failWrite(out);
            throw e;
        }
    }

    /** Forgets it; the next one gets a key of its own. */
    static void delete(Context c, String name) {
        file(c, name).delete();
        try { keys().deleteEntry(name); } catch (Exception ignored) {}
    }

    private static KeyStore keys() throws Exception {
        KeyStore k = KeyStore.getInstance("AndroidKeyStore");
        k.load(null);
        return k;
    }

    /** Encrypted: how it was mixed (12 bytes), then the text. */
    private static byte[] shut(String name, byte[] text) throws Exception {
        Cipher x = Cipher.getInstance("AES/GCM/NoPadding");
        try {
            x.init(Cipher.ENCRYPT_MODE, key(name));
        } catch (Exception e) { // a key the TV can't use any more: a new one
            keys().deleteEntry(name);
            x.init(Cipher.ENCRYPT_MODE, key(name));
        }
        byte[] iv = x.getIV(), body = x.doFinal(text), all = Arrays.copyOf(iv, iv.length + body.length);
        if (iv.length != 12) throw new IOException();
        System.arraycopy(body, 0, all, iv.length, body.length);
        return all;
    }

    private static byte[] open(String name, byte[] all) throws Exception {
        if (all.length < 12) throw new Gone();
        Key k = keys().getKey(name, null);
        if (k == null) throw new java.security.KeyStoreException(); // or Android can't look yet: it says the same ({@link #lost})
        Cipher x = Cipher.getInstance("AES/GCM/NoPadding");
        x.init(Cipher.DECRYPT_MODE, k, new GCMParameterSpec(128, all, 0, 12));
        return x.doFinal(all, 12, all.length - 12);
    }

    private static SecretKey key(String name) throws Exception {
        Key k = keys().getKey(name, null);
        if (k instanceof SecretKey) return (SecretKey) k;
        KeyGenerator g = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(name, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
}
