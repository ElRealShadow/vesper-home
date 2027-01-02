package com.vesper.home;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.PointF;
import android.media.FaceDetector;

import java.util.ArrayList;
import java.util.List;

/**
 * One picture in Ambient (after 1.10.1): the soft fade each corner needs ({@link Tone#ambient}), and where the clock and the
 * film's name stand on it. They keep their places, the clock bottom right and the name bottom left or top left in turns,
 * unless a face is there or much goes on, and another place is clearly calmer. Home's Ambient and the TV's screensaver
 * both use it. Which place it is, is plain Java, for the checks.
 */
final class Calm {
    /** Where they stand: the name bottom left, or top left; or top left with the clock bottom left, where the name was. */
    static final int LOW = 0, HIGH = 1, LEFT = 2;

    static boolean nameOnTop(int place) { return place != LOW; }

    static boolean clockLeft(int place) { return place == LEFT; }

    /** How small it looks: what's left is what you notice behind the words, not the grain. */
    static final int W = 96, H = 54;
    /** The clock bottom right and bottom left, the name bottom left and top left: left, top, right, bottom, as parts of the screen. */
    static final float[][] AT = {{0.73f, 0.70f, 0.96f, 0.97f}, {0.04f, 0.70f, 0.27f, 0.97f}, {0.04f, 0.77f, 0.33f, 0.96f}, {0.04f, 0.04f, 0.33f, 0.23f}};
    /** Another place must be this much calmer for the clock to go there; the name takes turns anyway, so it goes sooner. */
    static final float CLOCK = 0.03f, NAME = 0.015f;

    static final Calm NONE = new Calm(new float[4], new float[AT.length]);

    /** 0 to 1: how much of the fade the bottom left, bottom right and top left need, and the bottom left with the clock there. */
    final float[] need;
    /** How much goes on at each of {@link #AT}; above 1: a face. */
    final float[] busy;

    Calm(float[] need, float[] busy) {
        this.need = need;
        this.busy = busy;
    }

    /** Where they stand on this picture. {@code turn}: {@link #LOW} or {@link #HIGH}, when nothing is in the way. */
    int place(boolean clock, boolean name, int turn) {
        float low = cost(LOW, clock, name), high = cost(HIGH, clock, name);
        if (Math.min(low, high) - cost(LEFT, clock, name) >= CLOCK) return LEFT;
        return low - high >= NAME ? HIGH : high - low >= NAME ? LOW : turn;
    }

    private float cost(int place, boolean clock, boolean name) {
        return (clock ? busy[clockLeft(place) ? 1 : 0] : 0) + (name ? busy[nameOnTop(place) ? 3 : 2] : 0);
    }

    /** {@code argb}: the picture as the screen shows it, {@code w} by {@code h}, at least {@link #W} by {@link #H}; {@code faces}: left, top, right, bottom of each, as parts of it. */
    static float[] busy(int[] argb, int w, int h, List<float[]> faces) {
        float[] luma = new float[W * H];
        for (int i = 0; i < luma.length; i++) { // each point the average of what's under it
            int x0 = i % W * w / W, x1 = (i % W + 1) * w / W, y0 = i / W * h / H, y1 = (i / W + 1) * h / H;
            float sum = 0;
            for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
                int p = argb[y * w + x];
                sum += 0.2126f * (p >> 16 & 255) + 0.7152f * (p >> 8 & 255) + 0.0722f * (p & 255);
            }
            luma[i] = sum / 255f / ((x1 - x0) * (y1 - y0));
        }
        float[] out = new float[AT.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = busy(luma, AT[i]);
            for (float[] f : faces) out[i] += over(f, AT[i]);
        }
        return out;
    }

    /** How much each point differs from the one to its right and the one below, on average. */
    private static float busy(float[] luma, float[] at) {
        int x0 = Math.round(at[0] * W), y0 = Math.round(at[1] * H), x1 = Math.min(W - 1, Math.round(at[2] * W)), y1 = Math.min(H - 1, Math.round(at[3] * H));
        double sum = 0;
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            float l = luma[y * W + x];
            sum += Math.abs(l - luma[y * W + x + 1]) + Math.abs(l - luma[(y + 1) * W + x]);
        }
        return (float) (sum / ((x1 - x0) * (y1 - y0)));
    }

    /** 0: the face is clear of it; else 1, and more the more of it is under the words. */
    private static float over(float[] face, float[] at) {
        float w = Math.min(face[2], at[2]) - Math.max(face[0], at[0]), h = Math.min(face[3], at[3]) - Math.max(face[1], at[1]);
        return w <= 0 || h <= 0 ? 0 : 1 + w * h / ((at[2] - at[0]) * (at[3] - at[1]));
    }

    /** From between the eyes, and how far apart those are: the whole face, from the forehead to the chin. */
    static float[] face(float midX, float midY, float eyes, int w, int h) {
        return new float[] {(midX - 1.2f * eyes) / w, (midY - 1.1f * eyes) / h, (midX + 1.2f * eyes) / w, (midY + 2.1f * eyes) / h};
    }

    // ------------------------------------------------------------------ on the TV

    /** How big it looks for faces: the finder wants an even width, and eyes some 20 px apart. */
    private static final int FACE_W = 480, FACE_H = 270, FACES = 4;
    /** The finder is on the TV, and it works. */
    private static volatile boolean finds = true;

    /** On a picture worker: what goes on where in {@code bm}, as a {@code sw} x {@code sh} screen shows it. */
    static float[] busy(Bitmap bm, int sw, int sh) {
        int[] r = Tone.shown(bm.getWidth(), bm.getHeight(), sw, sh);
        Matrix m = new Matrix();
        m.setScale(FACE_W / (float) (r[2] - r[0]), FACE_H / (float) (r[3] - r[1]));
        Bitmap small = Bitmap.createBitmap(bm, r[0], r[1], r[2] - r[0], r[3] - r[1], m, true);
        if (small.getWidth() != FACE_W || small.getHeight() != FACE_H) { // a pixel off, rounding
            Bitmap exact = Bitmap.createScaledBitmap(small, FACE_W, FACE_H, true);
            if (small != bm && small != exact) small.recycle();
            small = exact;
        }
        int[] px = new int[FACE_W * FACE_H];
        small.getPixels(px, 0, FACE_W, 0, 0, FACE_W, FACE_H);
        List<float[]> faces = faces(small);
        if (small != bm) small.recycle();
        return busy(px, FACE_W, FACE_H, faces);
    }

    /** Android's own finder: it only sees faces that look at you, so it's a help and no promise. */
    private static List<float[]> faces(Bitmap small) {
        List<float[]> out = new ArrayList<>();
        if (!finds) return out;
        Bitmap b = null;
        try {
            b = small.copy(Bitmap.Config.RGB_565, false); // the only kind it reads
            if (b == null) return out;
            FaceDetector.Face[] found = new FaceDetector.Face[FACES];
            int n = new FaceDetector(FACE_W, FACE_H, FACES).findFaces(b, found);
            for (int i = 0; i < n; i++) {
                if (found[i] == null || found[i].confidence() < FaceDetector.Face.CONFIDENCE_THRESHOLD) continue;
                PointF mid = new PointF();
                found[i].getMidPoint(mid);
                out.add(face(mid.x, mid.y, found[i].eyesDistance(), FACE_W, FACE_H));
            }
        } catch (OutOfMemoryError full) {
            // not for this picture
        } catch (Throwable t) { // a TV without it: what goes on there still counts
            finds = false;
        } finally {
            if (b != null) b.recycle();
        }
        return out;
    }
}
