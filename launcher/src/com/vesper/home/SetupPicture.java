package com.vesper.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * How a step of the setup looks, on your TV or on your phone (1.10), above the words that say it. Drawn here, as the examples of
 * What's new are ({@link TourExample}): made-up films, nobody's logo, a code that leads nowhere. Only the words you have to look for
 * are written; the rest are bars.
 */
final class SetupPicture extends View {
    static final int SCAN = 0, SIGN_IN = 1, WHO = 2, KEEPS = 3, ALLOW = 4, ON_HOME = 5, FILM = 6, OPEN = 7, SEARCH = 8, YES = 9, LIST = 10;
    /** A film that doesn't exist. */
    private static final String TITLE = "The Last Aurora";
    /** It's drawn at this size, and made to fit. */
    private static final float W = 548, H = 308;
    private static final int WHITE = 0xFFFFFFFF, DARK = 0xFF10131A, WORDS = 0xBFFFFFFF, SMALL = 0x59FFFFFF, SCREEN = 0xFF0E1320, FIELD = 0xFF232A38;
    /** A sky each: north, space, sea, night. */
    private static final int[][] SKY = {{0xFF0B1B2E, 0xFF23705F, 0xFF0A1420}, {0xFF17153A, 0xFF553A86, 0xFF0D0E1C}, {0xFF2C4160, 0xFFC08355, 0xFF1D2535}, {0xFF0F1A33, 0xFF33578A, 0xFF0A101D}};
    private static final int NORTH = 0, SPACE = 1, SEA = 2, NIGHT = 3;

    private final int what;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    SetupPicture(Context c, int what) {
        super(c);
        this.what = what;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // the words under it say it
        V.round(this, 10);
    }

    @Override protected void onDraw(Canvas c) {
        c.scale(getWidth() / W, getHeight() / H);
        switch (what) {
            case SCAN:
                screen(c, SPACE);
                bar(c, 36, 92, 190, 14, WORDS);
                bar(c, 36, 122, 150, 9, SMALL);
                bar(c, 36, 141, 120, 9, SMALL);
                code(c, 320, 66, 176);
                c.save();
                c.rotate(9, 306, 236);
                box(c, 250, 138, 112, 196, 20, 0xFFE8EAF0);
                box(c, 257, 145, 98, 182, 14, SCREEN);
                edge(c, 271, 177, 70, 70, 12, 4, V.accent());
                c.restore();
                break;
            case SIGN_IN:
                phone(c);
                box(c, 182, 89, 184, 38, 9, FIELD);
                box(c, 182, 139, 184, 38, 9, FIELD);
                press(c, Tr.s(R.string.nc_sign_in), 190);
                break;
            case YES:
                phone(c);
                bar(c, 182, 89, 110, 11, SMALL);
                press(c, Tr.s(R.string.su_yes), 120);
                box(c, 182, 190, 184, 38, 9, FIELD);
                break;
            case WHO:
                screen(c, NIGHT);
                text(c, "Nuvio", 150, 92, 30, 700, WHITE, 200, true);
                text(c, "Vesper", 398, 92, 30, 700, WHITE, 200, true);
                pair(c, 153, "A", 0xFF7A5CF0);
                pair(c, 245, "S", 0xFF3F8CE0);
                break;
            case KEEPS:
                room(c);
                text(c, "Stremio", 34, 60, 28, 700, WHITE, 480, false);
                bar(c, 36, 78, 120, 9, SMALL);
                row(c, 104, true);
                bar(c, 36, 226, 170, 9, SMALL);
                break;
            case ALLOW:
                screen(c, SEA);
                box(c, 79, 32, 390, 244, 18, 0xFF2A2F3B);
                bar(c, 109, 62, 257, 15, WORDS);
                bar(c, 109, 89, 198, 11, SMALL);
                box(c, 109, 122, 330, 56, 10, WHITE);
                text(c, Tr.s(R.string.value_allow_plain), 127, 160, 28, 700, DARK, 294, false);
                box(c, 109, 188, 330, 56, 10, 0xFF363D4B);
                break;
            case FILM:
                screen(c, NORTH);
                text(c, TITLE, 34, 163, 40, 800, WHITE, 480, false);
                bar(c, 36, 186, 210, 9, SMALL);
                button(c, Tr.s(R.string.more_info), 223);
                break;
            case OPEN:
                screen(c, NORTH);
                text(c, TITLE, 34, 109, 40, 800, WHITE, 480, false);
                bar(c, 36, 134, 330, 9, SMALL);
                bar(c, 36, 154, 290, 9, SMALL);
                box(c, 34 + button(c, Tr.s(R.string.open_in, "Jellyfin"), 201) + 14, 201, 110, 55, 28, 0x33FFFFFF);
                break;
            case SEARCH:
                room(c);
                box(c, 34, 30, 480, 56, 12, 0x29FFFFFF);
                text(c, TITLE, 52, 68, 28, 600, WHITE, 444, false);
                film(c, NORTH, 34, 112, 172, 97, 12);
                edge(c, 32, 110, 176, 101, 13, 4, WHITE);
                bar(c, 36, 226, 130, 9, SMALL);
                break;
            default: // on Home, and the Watchlist there
                screen(c, what == LIST ? SPACE : NORTH);
                text(c, TITLE, 34, 84, 40, 800, WHITE, 480, false);
                bar(c, 36, 102, 150, 9, SMALL);
                text(c, what == LIST ? Tr.s(R.string.hm_watchlist) : Tr.s(R.string.cw_continue_watching), 34, 160, 28, 700, WHITE, 480, false);
                row(c, 177, what != LIST);
        }
        edge(c, 1, 1, W - 2, H - 2, 19, 2, 0x38FFFFFF);
    }

    // ------------------------------------------------------------------ pieces

    /** A TV with a film's picture on it, dark enough for words. */
    private void screen(Canvas c, int sky) {
        film(c, sky, 0, 0, W, H, 0, sky == SEA || sky == NIGHT ? 0.93f : 0.84f, 0.22f); // its moon where no words are, nor the TV's question
        paint.setColor(U.alpha(SKY[sky][2], 0.75f));
        c.drawCircle(W * 0.2f, H * 1.75f, H, paint); // hills
        c.drawCircle(W * 0.85f, H * 1.9f, H * 1.2f, paint);
        box(c, 0, 0, W, H, 0, 0x73060810);
    }

    /** No film: a dark screen, or a phone in your hand. */
    private void room(Canvas c) {
        paint.setShader(new LinearGradient(0, 0, 0, H, 0xFF1B2130, 0xFF10141E, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, paint);
        paint.setShader(null);
    }

    private void film(Canvas c, int sky, float x, float y, float w, float h, float round) {
        film(c, sky, x, y, w, h, round, 0.58f + sky * 0.09f, 0.3f);
    }

    /** {@code across} and {@code down}: where its moon or sun stands. */
    private void film(Canvas c, int sky, float x, float y, float w, float h, float round, float across, float down) {
        rect.set(x, y, x + w, y + h);
        paint.setColor(WHITE);
        paint.setShader(new LinearGradient(0, y, 0, y + h, SKY[sky], new float[] {0, 0.62f, 1}, Shader.TileMode.CLAMP));
        c.drawRoundRect(rect, round, round, paint);
        paint.setShader(null);
        paint.setColor(sky == SPACE ? 0xFFB59CEB : sky == SEA ? 0xFFF3CE9C : 0xFFD9E4EC);
        c.drawCircle(x + w * across, y + h * down, h * (sky == SPACE ? 0.17f : 0.09f), paint);
    }

    /** Three films, the first with the highlight; {@code far}: with how far you are in each. */
    private void row(Canvas c, float y, boolean far) {
        for (int i = 0; i < 3; i++) {
            float x = 34 + i * 186;
            film(c, far ? SPACE + i : i * 2 % 3, x, y, 172, 97, 12);
            if (far) bar(c, x + 10, y + 83, 96 - i % 2 * 52 + i / 2 * 24, 5, V.accent());
        }
        edge(c, 32, y - 2, 176, 101, 13, 4, WHITE);
    }

    private void phone(Canvas c) {
        room(c);
        box(c, 156, 22, 236, 330, 32, 0xFFE8EAF0);
        box(c, 164, 30, 220, 314, 25, SCREEN);
        bar(c, 182, 56, 143, 15, WORDS);
    }

    /** The button to press on the phone. */
    private void press(Canvas c, String s, float y) {
        box(c, 182, y, 184, 58, 11, V.accent());
        text(c, s, 274, y + 39, 28, 700, 0xFF231002, 164, true);
    }

    /** The button to press on the TV; how wide it is. */
    private float button(Canvas c, String s, float y) {
        font(28, 700);
        float w = Math.min(330, paint.measureText(s)) + 48;
        box(c, 34, y, w, 55, 28, WHITE);
        text(c, s, 58, y + 37, 28, 700, DARK, w - 48, false);
        return w;
    }

    /** Someone's profile in Nuvio and theirs in Vesper, with a line between them. */
    private void pair(Canvas c, float y, String letter, int colour) {
        bar(c, 205, y - 2.5f, 138, 5, V.accent());
        for (float x : new float[] {150, 398}) {
            paint.setColor(colour);
            c.drawCircle(x, y, 38, paint);
            text(c, letter, x, y + 12, 34, 700, WHITE, 70, true);
        }
    }

    /** Looks like a code, and is none. */
    private void code(Canvas c, float x, float y, float size) {
        box(c, x, y, size, size, 14, WHITE);
        final float one = (size - 28) / 25;
        paint.setColor(DARK);
        for (int row = 0, r = 7; row < 25; row++) for (int col = 0; col < 25; col++) {
            r = (r * 73 + 41) % 1009;
            boolean corner = row < 8 && (col < 8 || col > 16) || row > 16 && col < 8;
            if (!corner && r % 2 == 1) c.drawRect(x + 14 + col * one, y + 14 + row * one, x + 14 + (col + 1) * one, y + 14 + (row + 1) * one, paint);
        }
        for (int i = 0; i < 3; i++) {
            float cx = x + 14 + (i == 1 ? 18 * one : 0), cy = y + 14 + (i == 2 ? 18 * one : 0);
            box(c, cx, cy, 7 * one, 7 * one, 0, DARK);
            box(c, cx + one, cy + one, 5 * one, 5 * one, 0, WHITE);
            box(c, cx + 2 * one, cy + 2 * one, 3 * one, 3 * one, 0, DARK);
        }
    }

    /** A line that stands for words. */
    private void bar(Canvas c, float x, float y, float w, float h, int colour) { box(c, x, y, w, h, h / 2, colour); }

    private void box(Canvas c, float x, float y, float w, float h, float round, int colour) {
        rect.set(x, y, x + w, y + h);
        paint.setColor(colour);
        c.drawRoundRect(rect, round, round, paint);
    }

    private void edge(Canvas c, float x, float y, float w, float h, float round, float thick, int colour) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(thick);
        box(c, x, y, w, h, round, colour);
        paint.setStyle(Paint.Style.FILL);
    }

    private void font(float size, int weight) {
        paint.setTypeface(V.font(getContext(), weight));
        paint.setTextSize(size);
    }

    /** {@code y}: where the letters stand on. Longer than {@code room} in another language: smaller. */
    private void text(Canvas c, String s, float x, float y, float size, int weight, int colour, float room, boolean middle) {
        font(size, weight);
        paint.setTextSize(size * Math.min(1f, room / Math.max(1f, paint.measureText(s))));
        paint.setTextAlign(middle ? Paint.Align.CENTER : Paint.Align.LEFT);
        paint.setColor(colour);
        c.drawText(s, x, y, paint);
        paint.setTextAlign(Paint.Align.LEFT);
    }
}
