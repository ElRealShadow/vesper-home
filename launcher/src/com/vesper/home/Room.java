package com.vesper.home;

import java.util.ArrayList;
import java.util.List;

/**
 * Room for the words: whether a film's picture is busy where Home writes the title, its line and the button, and whether
 * one of its other pictures without text is clearly calmer there. The picture everybody votes for stays unless it goes
 * wrong now, another is much calmer, and that one isn't dull: as much to see beside the words, and about as much colour.
 * It looks at small copies, once a film, and at the others only when today's is busy; {@link FilmPictures} remembers the
 * answer. Plain Java, for the checks.
 */
final class Room {
    private Room() {}

    /** How small it looks at them: what's left is what you notice behind the words, not the grain. */
    static final int W = 96, H = 54;
    /** Where the words are, and what's beside and above them: left, top, right, bottom as parts of the picture. */
    static final float[] WORDS = {0.03f, 0.50f, 0.50f, 0.82f}, BESIDE = {0.50f, 0.06f, 0.98f, 0.82f};
    /** So many of a film's other pictures are looked at: those with the most votes. */
    static final int OTHERS = 2;
    /** Below this it's calm enough as it is. */
    static final float BUSY = 0.045f;
    /** Another picture must be this much calmer behind the words... */
    static final float CALMER = 0.55f;
    /** ...with at least this part of what there is to see beside them, and of the colour. */
    static final float AS_FULL = 0.70f, AS_COLOURFUL = 0.60f;

    /** One picture: how much goes on behind the words and beside them (0 to 1), and how colourful it is. */
    static final class Look {
        final float words, beside, colour;

        Look(float words, float beside, float colour) {
            this.words = words;
            this.beside = beside;
            this.colour = colour;
        }
    }

    /** {@code argb}: a picture of {@code w} by {@code h}, at least {@link #W} by {@link #H}; made smaller here, each point the average of what's under it. */
    static Look look(int[] argb, int w, int h) {
        float[] luma = new float[W * H];
        double colour = 0;
        for (int i = 0; i < luma.length; i++) {
            int x0 = i % W * w / W, x1 = (i % W + 1) * w / W, y0 = i / W * h / H, y1 = (i / W + 1) * h / H, n = (x1 - x0) * (y1 - y0);
            float r = 0, g = 0, b = 0;
            for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
                int p = argb[y * w + x];
                r += p >> 16 & 255;
                g += p >> 8 & 255;
                b += p & 255;
            }
            luma[i] = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f / n;
            colour += (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b))) / 255f / n;
        }
        return new Look(busy(luma, WORDS), busy(luma, BESIDE), (float) (colour / luma.length));
    }

    /** How much each point differs from the one to its right and the one below, on average. */
    private static float busy(float[] luma, float[] part) {
        int x0 = Math.round(part[0] * W), y0 = Math.round(part[1] * H), x1 = Math.min(W - 1, Math.round(part[2] * W)), y1 = Math.min(H - 1, Math.round(part[3] * H));
        double sum = 0;
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            float at = luma[y * W + x];
            sum += Math.abs(at - luma[y * W + x + 1]) + Math.abs(at - luma[(y + 1) * W + x]);
        }
        return (float) (sum / ((x1 - x0) * (y1 - y0)));
    }

    /** Nothing more to look at: calm enough, or it can't be had now. */
    static boolean stays(Look now) { return now == null || now.words < BUSY; }

    /** Which one it is: 0 the first, today's; a null couldn't be looked at. */
    static int choose(List<Look> looks) {
        Look now = looks.isEmpty() ? null : looks.get(0);
        if (stays(now)) return 0;
        int best = 0;
        for (int i = 1; i < looks.size(); i++) {
            Look it = looks.get(i);
            if (it == null || it.words > now.words * CALMER || it.beside < now.beside * AS_FULL || it.colour < now.colour * AS_COLOURFUL) continue;
            if (best == 0 || it.words < looks.get(best).words) best = i;
        }
        return best;
    }

    /** The files to look at: {@code now} (today's) and the {@link #OTHERS} after it, in the order Ambient takes them. */
    static List<String> files(List<FilmPictures.Backdrop> all, String now) {
        List<FilmPictures.Backdrop> left = new ArrayList<>(all);
        List<String> out = new ArrayList<>();
        out.add(now);
        while (out.size() <= OTHERS) {
            String next = FilmPictures.choose(left, Streaming.Art.backdrop(now));
            if (next == null) break;
            out.add(next);
            left.removeIf(b -> b != null && next.equals(b.file));
        }
        return out;
    }
}
