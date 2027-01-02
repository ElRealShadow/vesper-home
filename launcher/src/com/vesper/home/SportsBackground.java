package com.vesper.home;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

/**
 * Fondos deportivos independientes del sistema visual principal de Vesper.
 */
final class SportsBackground {

    private SportsBackground() {}

    static Bitmap bake(int w, int h, int bg, Integer glow) {
        Bitmap result = Shade.bakeBase(w, h, bg);

        if (glow != null) {
            Bitmap light = Shade.bakeGlow(w, h, glow);

            Canvas canvas = new Canvas(result);
            canvas.drawBitmap(light, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG));

            light.recycle();
        }

        return result;
    }

    static Bitmap bakeTintedBlur(Bitmap src, int w, int h, int bg, Integer tint, boolean blackTint) {
        return blur(src, w, h, bg, tint, blackTint, 3, 8);
    }

    static Bitmap bakeFullBlur(Bitmap src, int w, int h, int bg, Integer tint, boolean blackTint) {
        return blur(src, w, h, bg, tint, blackTint, 5, 12);
    }

    /** Only a touch of blur: the team's picture stays recognisable. */
    static Bitmap bakeSoft(Bitmap src, int w, int h, int bg, Integer tint, boolean blackTint) {
        return blur(src, w, h, bg, tint, blackTint, 1, 2);
    }

    private static Bitmap blur(Bitmap src, int w, int h, int bg, Integer tint, boolean blackTint, int passes, int radius) {
        if (src == null || src.isRecycled()) {
            return bake(w, h, bg, tint);
        }

        Bitmap small = Bitmap.createScaledBitmap(src, w, h, true);
        Bitmap result = small.copy(Bitmap.Config.ARGB_8888, true);

        int[] pixels = new int[w * h];
        int[] temp = new int[w * h];

        result.getPixels(pixels, 0, w, 0, 0, w, h);

        for (int i = 0; i < passes; i++) {
            Glass.boxBlur(pixels, temp, w, h, radius);
        }

        result.setPixels(pixels, 0, w, 0, 0, w, h);

        Canvas canvas = new Canvas(result);

        Paint overlay = new Paint();
        overlay.setColor(blackTint ? 0xAA000000 : 0x66000000);
        canvas.drawRect(0, 0, w, h, overlay);

        Bitmap shade = Shade.bakeBase(w, h, bg);
        canvas.drawBitmap(shade, 0, 0, null);
        shade.recycle();

        if (tint != null) {
            Bitmap glow = Shade.bakeGlow(w, h, tint);
            canvas.drawBitmap(glow, 0, 0, null);
            glow.recycle();
        }

        if (small != src && small != result) small.recycle();

        return result;
    }
}