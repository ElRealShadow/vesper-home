package com.vesper.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** What stands over the picture while you choose another one (1.10.1): the film's name where it always is, and one line at the bottom. */
final class ChooserView extends FrameLayout {
    static final int FADE_MS = 250;
    private static final float BOTTOM = 35, TEXT = 17;
    private final TextView where, before, after;

    /** {@code name}: the film's name or its logo on Home, copied as it stands there, for Home itself fades out. */
    ChooserView(Context c, View name, View root) {
        super(c);
        setFocusable(false);
        if (name != null && name.getVisibility() == VISIBLE && name.getWidth() > 0 && name.getHeight() > 0) {
            int[] at = new int[2], from = new int[2];
            name.getLocationInWindow(at);
            root.getLocationInWindow(from);
            float size = 1; // with many rows Home draws it smaller than it is
            for (View v = name; v != root && v.getParent() instanceof View; v = (View) v.getParent()) size *= v.getScaleX();
            int room = V.dp(16); // for its shadow
            Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(name.getWidth() * size)) + 2 * room, Math.max(1, Math.round(name.getHeight() * size)) + 2 * room, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(b);
            canvas.translate(room, room);
            canvas.scale(size, size);
            name.draw(canvas);
            ImageView copy = new ImageView(c);
            copy.setImageBitmap(b);
            LayoutParams p = new LayoutParams(b.getWidth(), b.getHeight(), Gravity.TOP | Gravity.LEFT);
            p.leftMargin = at[0] - from[0] - room;
            p.topMargin = at[1] - from[1] - room;
            addView(copy, p);
        }
        LinearLayout pill = U.row(c);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(V.dp(25), 0, V.dp(25), 0);
        pill.setBackground(V.shape(0xDB10121A, 25, 0x3DFFFFFF));
        before = V.text(c, "\u2039", TEXT, 600, V.TEXT);
        where = V.text(c, "", TEXT, 600, V.TEXT);
        where.setFontFeatureSettings(V.SAME_DIGITS);
        after = V.text(c, "\u203a", TEXT, 600, V.TEXT);
        add(pill, before, 0);
        add(pill, where, 11);
        add(pill, after, 11);
        View line = new View(c);
        line.setBackgroundColor(0x3DFFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.max(1, V.dp(0.75f)), V.dp(20));
        lp.leftMargin = V.dp(22);
        pill.addView(line, lp);
        hint(c, pill, Tr.s(R.string.ok), Tr.s(R.string.op_keep));
        hint(c, pill, Tr.s(R.string.op_back), Tr.s(R.string.op_as_it_was));
        LayoutParams p = new LayoutParams(U.WRAP, V.dp(50), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.bottomMargin = V.px(BOTTOM);
        addView(pill, p);
        setAlpha(0f);
        animate().alpha(1f).setDuration(Motion.reduced(c) ? 0 : FADE_MS).start();
    }

    private static void hint(Context c, LinearLayout pill, String button, String does) {
        add(pill, V.text(c, button, TEXT, 600, V.TEXT), 22);
        add(pill, V.text(c, does, TEXT, 500, U.alpha(V.TEXT, 0.72f)), 5);
    }

    private static void add(LinearLayout pill, View v, float left) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
        p.leftMargin = V.dp(left);
        pill.addView(v, p);
    }

    /** {@code at} of {@code all}, from 0; the first is Vesper's own choice. No arrow where it ends. */
    void where(int at, int all) {
        String s = at == 0 ? Tr.s(R.string.op_automatic) : Tr.s(R.string.hm_cw_position, at + 1, all);
        where.setText(s);
        before.setTextColor(at > 0 ? V.TEXT : Color.TRANSPARENT);
        after.setTextColor(at < all - 1 ? V.TEXT : Color.TRANSPARENT);
        announceForAccessibility(s);
    }
}
