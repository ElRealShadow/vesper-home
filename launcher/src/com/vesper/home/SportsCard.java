package com.vesper.home;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Tarjeta deportiva compatible con el sistema visual Liquid Glass de Vesper.
 * No modifica las clases originales del launcher.
 */
final class SportsCard extends FrameLayout {

    final FrameLayout body;
    private final float radiusDp;
    private Drawable idleBackground;

    SportsCard(Context context, float radiusDp) {
        super(context);

        this.radiusDp = radiusDp;

        setFocusable(true);
        setFocusableInTouchMode(true);
        setClipChildren(false);
        setClipToPadding(false);

        body = new FrameLayout(context);
        V.round(body, radiusDp);

        addView(body, new LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
        ));

        idleBackground = Finish.panel(
                body,
                U.f(radiusDp),
                new Glass.Panel(
                        body,
                        V.dpf(radiusDp),
                        0xCC111622,
                        235
                )
        );

        body.setBackground(idleBackground);
    }

    void setCardBackground(Drawable background) {
        idleBackground = background;
        body.setBackground(background);
    }

    void setGlowFocused(boolean focused) {
        if (!focused) {
            body.setBackground(idleBackground);
            return;
        }

        float radiusPx = V.dpf(radiusDp);

        GradientDrawable glow = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x28FFFFFF, 0x760C1018}
        );

        glow.setCornerRadius(radiusPx);

        body.setBackground(new LayerDrawable(new Drawable[] {
                Finish.onPicture(body, radiusPx, true, glow),
                new EdgeRing(radiusPx, 0)
        }));
    }
}