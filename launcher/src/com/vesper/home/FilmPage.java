package com.vesper.home;

/**
 * A film's page without a box (v1.10.2): where everything is while it comes, while the cast comes up under it, and while it
 * goes again. The picture that was up stays and comes a little closer, Home goes, the film's name goes to its place, and then
 * the words come. Only sums, so the checks can try them: {@link DetailsSheet} puts it on the screen, {@link Motion} moves it.
 */
final class FilmPage {
    private FilmPage() {}

    /** How long the page takes to come and to go, the cast to come up and to go down, and the words to come. */
    static final int IN_MS = 1100, OUT_MS = 600, DOWN_MS = 600, UP_MS = 500, WORDS_MS = 420;
    /** Over Search, where nothing stays up: quicker. And how long the words take to go when you go on to another film or person. */
    static final int OVER_MS = 700, WORDS_OUT_MS = 160;
    /** The words wait for the film's logo this much longer than for its picture and its story. */
    static final int NAME_WAIT_MS = 400;
    /** The words wait for the page to be this far, and for the film's picture and story, but no longer than this. */
    static final float WORDS_FROM = 0.62f;
    static final int WORDS_LATEST_MS = 1500;
    /** A picture that wasn't up yet is seen this long before the words come onto it. */
    static final int PICTURE_FIRST_MS = 350;

    static float ease(float x) {
        x = Math.max(0f, Math.min(1f, x));
        return x * x * (3f - 2f * x);
    }

    /** How much of the page's picture lies over what was there, with the page at {@code p} (0 before it, 1 there). */
    static float cover(float p) { return ease(p / 0.5f); }

    /**
     * How much of the page's shade, with {@code cover} of its picture there. Home has the same picture under a shade as dark:
     * with both simply fading, the picture would light up on the left halfway. This keeps it as dark as it was.
     */
    static float shade(float cover) {
        float light = 1f - Tone.filmSide(0f);
        return (1f - light / ((1f - cover) * light + cover)) / (1f - light);
    }

    /** The picture comes this much closer, from where the eye is drawn: right of the words, above the middle. */
    static final float CLOSER = 0.045f, FROM_X = 0.62f, FROM_Y = 0.45f;

    static float closer(float p) { return 1f + CLOSER * ease(p); }

    /** How far the name is on its way from its place there (0) to its place here (1). */
    static float name(float p) { return ease(p / 0.72f); }

    /** The words come one after the other: what it is, the year, the story, the buttons ({@code i} from 0 to 3). */
    static float word(float s, int i) { return ease((s - 0.13f * i) / 0.61f); }

    /** And go together with the page. */
    static float leaving(float p, int i) { return ease((p - WORDS_FROM - 0.05f * i) / 0.23f); }

    /**
     * What a light picture gets behind the words reaches this much further at Large ({@code size} 1.17), where they do too,
     * and behind a person's, which start next to a photo ({@code person} from 0 to 1).
     */
    static float wider(float size, float person) { return 1f + Math.max(1.5f * (size - 1f), 0.6f * person); }

    /** The cast and the films, with the lower half at {@code q} (0 away, 1 there). */
    static float lower(float q) { return ease((q - 0.25f) / 0.6f); }

    /** The line that says there's more below: it goes first. */
    static float hint(float q) { return 1f - ease(q * 2f); }

    /**
     * From the top of the page, for words {@code upper} high and a lower half {@code low} high on a screen {@code high}: where
     * the words are, where they are with the lower half up, and where that is. {@code dp} is a dp that's the same at every size.
     * They stand low, as on Home, so a face above them stays free (Kristof, 1 January), and the buttons are in the same place
     * with every film. With the lower half up they're one block in the middle, without a hole in it.
     */
    static int[] rows(int upper, int low, int high, float dp) {
        int up = Math.round(Math.max(28 * dp, high - WORDS_END * dp - upper));
        float top = Math.min(up, Math.max(20 * dp, (high - upper - 36 * dp - low) / 2f));
        int under = Math.round(Math.min(high - 24 * dp - low, top + upper + 36 * dp));
        int down = Math.round(Math.max(20 * dp, Math.min(top, under - 28 * dp - upper)));
        return new int[] {up, down, under};
    }

    /** The buttons end this far from the bottom, just over the line that says there's more (dp). */
    static final int WORDS_END = 84;

    /** The most lines of a story on the page itself; "more" opens a longer one. */
    static final int LINES = 7;
    /** What stays free over, between and under a person's two halves (dp). */
    static final int PERSON_GAPS = 48;

    /** What the words have at most, so that both halves are on the screen ({@link #rows}). */
    static int room(int low, int high, float dp) { return Math.round(high - (24 + 28 + 20) * dp) - low; }

    /** How many lines of the story fit in {@code room}, next to the {@code rest} of the words. */
    static int lines(int rest, int line, int room) { return Math.max(3, Math.min(LINES, (room - rest) / Math.max(1, line))); }
}
