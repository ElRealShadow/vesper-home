package com.vesper.home;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * tvOS Bento Control Center adapted for Vesper Home.
 *
 * Based on Lumiere TV ControlCenterSheet.
 * Copyright (C) 2026 Lumiere TV contributors.
 * Modifications licensed under GPL-3.0-only.
 */
final class ControlCenterSheet {

    interface Host {
        void openSettings();
        void openSleepTimer();
        void openRecents();
        void enterAmbient();
        void toggleNightDim();
        void boostRam();
        void onControlCenterClosed();
    }

    private final Activity act;
    private final FrameLayout root;
    private final Host host;

    private FrameLayout scrim;
    private FrameLayout sheet;
    private View returnFocus;

    private boolean open;

    private String wifiSummary() {
        try {
            android.net.ConnectivityManager cm =
                    (android.net.ConnectivityManager)
                    act.getSystemService(Context.CONNECTIVITY_SERVICE);

            if (cm == null) return "No disponible";

            android.net.Network network = cm.getActiveNetwork();

            android.net.NetworkCapabilities caps =
                    network != null
                            ? cm.getNetworkCapabilities(network)
                            : null;

            if (caps == null) return "Desconectado";

            if (caps.hasTransport(
                    android.net.NetworkCapabilities.TRANSPORT_ETHERNET)) {
                return "Ethernet";
            }

            if (caps.hasTransport(
                    android.net.NetworkCapabilities.TRANSPORT_WIFI)) {
                return "Conectado";
            }

            return "Desconectado";

        } catch (Throwable ignored) {
            return "No disponible";
        }
    }

    ControlCenterSheet(Activity act, FrameLayout root, Host host) {
        this.act = act;
        this.root = root;
        this.host = host;
    }

    /** Opens the Bento Control Center over Vesper Home. */
    void show() {
        show(false);
    }

    void showRecents() {
        show(true);
    }

    private void show(boolean focusRecents) {
        if (open) return;

        returnFocus = act.getCurrentFocus();
        open = true;

        scrim = new FrameLayout(act);
        scrim.setBackgroundColor(0x66000000);
        scrim.setFocusableInTouchMode(true);
        scrim.setOnClickListener(v -> hide());

        sheet = new FrameLayout(act);
        sheet.setClipChildren(false);
        sheet.setClipToPadding(false);

        float radius = V.dpf(26);
        sheet.setBackground(Finish.panel(
                sheet,
                radius,
                new Glass.Panel(sheet, radius / U.k, 0xCC0C1018, 210)
        ));

        LinearLayout content = new LinearLayout(act);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(
                V.dp(12),
                V.dp(12),
                V.dp(12),
                V.dp(12)
        );

        TextView title = new TextView(act);
        title.setText("Control Center");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(15);
        title.setGravity(Gravity.CENTER);

        content.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                V.dp(48)
        ));

        // Large Settings tile, replacing Lumiere's original Power tile.
        LinearLayout settingsTile = new LinearLayout(act);
        settingsTile.setOrientation(LinearLayout.VERTICAL);
        settingsTile.setGravity(Gravity.CENTER);
        settingsTile.setFocusable(true);
        settingsTile.setFocusableInTouchMode(true);
        settingsTile.setContentDescription(Tr.s(R.string.hm_settings));

        settingsTile.setBackground(
                V.shape(0x2A000000, 18, 0x28FFFFFF)
        );

        Icon gear = new Icon(act, Icon.GEAR);
        gear.setColor(0xFFFFFFFF);

        settingsTile.addView(gear, new LinearLayout.LayoutParams(
                V.dp(50), V.dp(50)
        ));

        TextView settingsLabel = new TextView(act);
        settingsLabel.setText(Tr.s(R.string.hm_settings));
        settingsLabel.setTextColor(0xFFFFFFFF);
        settingsLabel.setTextSize(13);
        settingsLabel.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams labelParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
        labelParams.topMargin = V.dp(10);
        settingsTile.addView(settingsLabel, labelParams);

        settingsTile.setOnFocusChangeListener((v, focused) -> {
            settingsTile.setBackground(V.shape(
                    focused ? 0x44000000 : 0x2A000000,
                    18,
                    focused ? 0xB8FFFFFF : 0x28FFFFFF
            ));
            settingsTile.animate()
                    .scaleX(focused ? 1.04f : 1f)
                    .scaleY(focused ? 1.04f : 1f)
                    .setDuration(V.FOCUS_MS)
                    .start();
        });

        settingsTile.setOnClickListener(v -> {
            hide();
            host.openSettings();
        });

        // Top Bento row: large Settings tile on the left.
        // Wi-Fi and Night mode will be stacked on the right.
        LinearLayout topRow = new LinearLayout(act);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setClipChildren(false);
        topRow.setClipToPadding(false);

        topRow.addView(settingsTile, new LinearLayout.LayoutParams(
                0,
                V.dp(132),
                1f
        ));

        LinearLayout rightStack = new LinearLayout(act);
        rightStack.setOrientation(LinearLayout.VERTICAL);
        rightStack.setClipChildren(false);
        rightStack.setClipToPadding(false);

        LinearLayout.LayoutParams rightParams =
                new LinearLayout.LayoutParams(0, V.dp(132), 1f);
        rightParams.leftMargin = V.dp(10);

        topRow.addView(rightStack, rightParams);

        // Wi-Fi tile.
        TextView wifiTile = new TextView(act);
        wifiTile.setText(Tr.s(R.string.hm_quick_wifi));
        wifiTile.setTextColor(0xFFFFFFFF);
        wifiTile.setTextSize(13);
        wifiTile.setGravity(Gravity.CENTER);
        wifiTile.setFocusable(true);
        wifiTile.setFocusableInTouchMode(true);
        wifiTile.setBackground(V.shape(0x2A000000, 18, 0x28FFFFFF));

        wifiTile.setOnClickListener(v -> {
            hide();
            Apps.start(act, new Intent(Settings.ACTION_WIFI_SETTINGS));
        });

        wifiTile.setOnFocusChangeListener((v, focused) -> {
            wifiTile.setBackground(V.shape(
                    focused ? 0x44000000 : 0x2A000000,
                    18,
                    focused ? 0xB8FFFFFF : 0x28FFFFFF
            ));
        });

        FrameLayout wifiContainer = new FrameLayout(act);

        wifiContainer.addView(wifiTile, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        WifiGlyph wifiGlyph = new WifiGlyph(act);
        wifiGlyph.setFocusable(false);
        wifiGlyph.setClickable(false);

        FrameLayout.LayoutParams wifiIconParams =
                new FrameLayout.LayoutParams(
                        V.dp(20),
                        V.dp(20),
                        Gravity.TOP | Gravity.CENTER_HORIZONTAL
                );

        wifiIconParams.topMargin = V.dp(4);
        wifiContainer.addView(wifiGlyph, wifiIconParams);

        wifiTile.setPadding(0, V.dp(4), 0, 0);
        wifiTile.setTextSize(12);

        TextView wifiStatus = new TextView(act);
        wifiStatus.setText(wifiSummary());
        wifiStatus.setTextColor(0xB0FFFFFF);
        wifiStatus.setTextSize(10.5f);
        wifiStatus.setGravity(Gravity.CENTER);
        wifiStatus.setSingleLine(true);
        wifiStatus.setFocusable(false);
        wifiStatus.setClickable(false);

        FrameLayout.LayoutParams wifiStatusParams =
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        V.dp(16),
                        Gravity.BOTTOM
                );

        wifiStatusParams.bottomMargin = V.dp(5);
        wifiContainer.addView(wifiStatus, wifiStatusParams);

        rightStack.addView(wifiContainer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                V.dp(61)
        ));

        // Night Dim tile with original Lumiere-style icon and status.
        LinearLayout nightTile = new LinearLayout(act);
        nightTile.setOrientation(LinearLayout.HORIZONTAL);
        nightTile.setGravity(Gravity.CENTER_VERTICAL);
        nightTile.setPadding(V.dp(12), V.dp(8), V.dp(12), V.dp(8));
        nightTile.setFocusable(true);
        nightTile.setFocusableInTouchMode(true);
        nightTile.setBackground(V.shape(0x2A000000, 18, 0x28FFFFFF));

        FrameLayout nightBadge = new FrameLayout(act);
        nightBadge.setBackground(V.shape(0x3834D399, 14, 0));

        Icon nightIcon = new Icon(act, Icon.SUN);
        nightIcon.setColor(0xFF34D399);

        nightBadge.addView(nightIcon, new FrameLayout.LayoutParams(
                V.dp(15), V.dp(15), Gravity.CENTER
        ));

        nightTile.addView(nightBadge, new LinearLayout.LayoutParams(
                V.dp(28), V.dp(28)
        ));

        LinearLayout nightTexts = new LinearLayout(act);
        nightTexts.setOrientation(LinearLayout.VERTICAL);

        TextView nightTitle = new TextView(act);
        nightTitle.setText("Modo Noche");
        nightTitle.setTextColor(0xFFFFFFFF);
        nightTitle.setTextSize(12);
        nightTitle.setSingleLine(true);

        TextView nightStatus = new TextView(act);
        nightStatus.setText(
                NightDim.on(U.prefs(act))
                        ? Tr.s(R.string.on)
                        : Tr.s(R.string.off)
        );
        nightStatus.setTextColor(0xB0FFFFFF);
        nightStatus.setTextSize(10.5f);
        nightStatus.setSingleLine(true);

        nightTexts.addView(nightTitle);
        nightTexts.addView(nightStatus);

        LinearLayout.LayoutParams nightTextParams =
                new LinearLayout.LayoutParams(0, -2, 1f);
        nightTextParams.leftMargin = V.dp(10);
        nightTile.addView(nightTexts, nightTextParams);

        nightTile.setOnClickListener(v -> {
            host.toggleNightDim();
            nightStatus.setText(
                    NightDim.on(U.prefs(act))
                            ? Tr.s(R.string.on)
                            : Tr.s(R.string.off)
            );
        });

        nightTile.setOnFocusChangeListener((v, focused) -> {
            nightTile.setBackground(V.shape(
                    focused ? 0x44000000 : 0x2A000000,
                    18,
                    focused ? 0xB8FFFFFF : 0x28FFFFFF
            ));
        });

        LinearLayout.LayoutParams nightParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        V.dp(61)
                );
        nightParams.topMargin = V.dp(10);

        rightStack.addView(nightTile, nightParams);
        content.addView(topRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        if (!focusRecents) {
            settingsTile.post(settingsTile::requestFocus);
        }
        // Middle Bento row: Recent apps and Sleep timer.
        LinearLayout middleRow = new LinearLayout(act);
        middleRow.setOrientation(LinearLayout.HORIZONTAL);
        middleRow.setClipChildren(false);
        middleRow.setClipToPadding(false);

        LinearLayout recentsTile = new LinearLayout(act);
        recentsTile.setOrientation(LinearLayout.HORIZONTAL);
        recentsTile.setGravity(Gravity.CENTER_VERTICAL);
        recentsTile.setPadding(V.dp(12), V.dp(8), V.dp(12), V.dp(8));
        recentsTile.setFocusable(true);
        recentsTile.setFocusableInTouchMode(true);
        recentsTile.setBackground(V.shape(0x2A000000, 18, 0x28FFFFFF));

        FrameLayout ramBadge = new FrameLayout(act);
        ramBadge.setBackground(V.shape(0x3860A5FA, 14, 0));

        Icon ramIcon = new Icon(act, Icon.APPS);
        ramIcon.setColor(0xFF60A5FA);
        ramBadge.addView(ramIcon, new FrameLayout.LayoutParams(
                V.dp(15), V.dp(15), Gravity.CENTER
        ));

        recentsTile.addView(ramBadge, new LinearLayout.LayoutParams(
                V.dp(28), V.dp(28)
        ));

        LinearLayout ramTexts = new LinearLayout(act);
        ramTexts.setOrientation(LinearLayout.VERTICAL);

        TextView ramTitle = new TextView(act);
        ramTitle.setText("Recientes y RAM");
        ramTitle.setTextColor(0xFFFFFFFF);
        ramTitle.setTextSize(10);
        ramTitle.setSingleLine(true);

        MemStats.Snapshot ram = MemStats.snap(act, false);

        TextView ramStatus = new TextView(act);
        ramStatus.setText(ram.pct + "% RAM");
        ramStatus.setTextColor(0xB0FFFFFF);
        ramStatus.setTextSize(10.5f);

        FrameLayout ramTrack = new FrameLayout(act);
        ramTrack.setBackground(V.shape(0x28FFFFFF, 2, 0));

        View ramFill = new View(act);
        ramFill.setPivotX(0);
        ramFill.setBackground(V.shape(
                ram.pct >= 85 ? 0xFFFF5A5F :
                ram.pct >= 65 ? 0xFFF5A623 : 0xFF34D399,
                2, 0
        ));
        ramFill.setScaleX(Math.max(0.03f, Math.min(1f, ram.pct / 100f)));

        ramTrack.addView(ramFill, new FrameLayout.LayoutParams(
                -1, -1
        ));

        ramTexts.addView(ramTitle);
        ramTexts.addView(ramStatus);

        LinearLayout.LayoutParams trackParams =
                new LinearLayout.LayoutParams(-1, V.dp(3));
        trackParams.topMargin = V.dp(3);
        ramTexts.addView(ramTrack, trackParams);

        LinearLayout.LayoutParams ramTextParams =
                new LinearLayout.LayoutParams(0, -2, 1f);
        ramTextParams.leftMargin = V.dp(10);
        recentsTile.addView(ramTexts, ramTextParams);

        if (focusRecents) recentsTile.post(recentsTile::requestFocus);

        recentsTile.setOnClickListener(v -> {
            hide(false);
            host.openRecents();
        });

        recentsTile.setOnFocusChangeListener((v, focused) -> {
            recentsTile.setBackground(V.shape(
                    focused ? 0x44000000 : 0x2A000000,
                    18,
                    focused ? 0xB8FFFFFF : 0x28FFFFFF
            ));
        });

        middleRow.addView(recentsTile, new LinearLayout.LayoutParams(
                0, V.dp(62), 1f
        ));

        LinearLayout sleepTile = new LinearLayout(act);
        sleepTile.setOrientation(LinearLayout.HORIZONTAL);
        sleepTile.setGravity(Gravity.CENTER_VERTICAL);
        sleepTile.setPadding(V.dp(12), V.dp(8), V.dp(12), V.dp(8));
        sleepTile.setFocusable(true);
        sleepTile.setFocusableInTouchMode(true);
        sleepTile.setBackground(V.shape(0x2A000000, 18, 0x28FFFFFF));

        FrameLayout sleepBadge = new FrameLayout(act);
        sleepBadge.setBackground(V.shape(0x382DD4BF, 14, 0));

        Icon sleepIcon = new Icon(act, Icon.MOON);
        sleepIcon.setColor(0xFF2DD4BF);

        sleepBadge.addView(sleepIcon, new FrameLayout.LayoutParams(
                V.dp(15), V.dp(15), Gravity.CENTER
        ));

        sleepTile.addView(sleepBadge, new LinearLayout.LayoutParams(
                V.dp(28), V.dp(28)
        ));

        LinearLayout sleepTexts = new LinearLayout(act);
        sleepTexts.setOrientation(LinearLayout.VERTICAL);

        TextView sleepTitle = new TextView(act);
        sleepTitle.setText("Temporizador");
        sleepTitle.setTextColor(0xFFFFFFFF);
        sleepTitle.setTextSize(12);
        sleepTitle.setSingleLine(true);

        TextView sleepStatus = new TextView(act);
        sleepStatus.setText(
                Sleep.active(act)
                        ? Sleep.clock(act, Sleep.at(act))
                        : Tr.s(R.string.off)
        );
        sleepStatus.setTextColor(0xB0FFFFFF);
        sleepStatus.setTextSize(10.5f);
        sleepStatus.setSingleLine(true);

        sleepTexts.addView(sleepTitle);
        sleepTexts.addView(sleepStatus);

        LinearLayout.LayoutParams sleepTextParams =
                new LinearLayout.LayoutParams(0, -2, 1f);
        sleepTextParams.leftMargin = V.dp(10);
        sleepTile.addView(sleepTexts, sleepTextParams);

        sleepTile.setOnClickListener(v -> {
            hide();
            host.openSleepTimer();
        });

        sleepTile.setOnFocusChangeListener((v, focused) -> {
            sleepTile.setBackground(V.shape(
                    focused ? 0x44000000 : 0x2A000000,
                    18,
                    focused ? 0xB8FFFFFF : 0x28FFFFFF
            ));
        });

        LinearLayout.LayoutParams sleepParams =
                new LinearLayout.LayoutParams(0, V.dp(62), 1f);
        sleepParams.leftMargin = V.dp(10);

        middleRow.addView(sleepTile, sleepParams);

        LinearLayout.LayoutParams middleParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
        middleParams.topMargin = V.dp(10);

        content.addView(middleRow, middleParams);
        // Bottom Bento row: Boost RAM, Ambient, Bluetooth, Power.
        LinearLayout bottomRow = new LinearLayout(act);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setClipChildren(false);
        bottomRow.setClipToPadding(false);

        String[] labels = {
                "Boost RAM",
                Tr.s(R.string.set_device_ambient),
                Tr.s(R.string.hm_quick_bluetooth),
                Tr.s(R.string.hm_quick_off)
        };

        int[] icons = {
                Icon.APPS,
                Icon.WALL,
                Icon.GEAR,
                Icon.MOON
        };

        Runnable[] actions = {
                () -> host.boostRam(),
                () -> {
                    hide();
                    host.enterAmbient();
                },
                () -> {
                    hide();
                    if (!Apps.start(act, new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                            && !Apps.start(act, new Intent()
                                    .setClassName(
                                            "com.android.tv.settings",
                                            "com.android.tv.settings.slice.SliceActivity")
                                    .putExtra(
                                            "slice_uri",
                                            "content://com.android.tv.settings.accessories.sliceprovider/general"))) {
                        Apps.start(act, new Intent(Settings.ACTION_SETTINGS));
                    }
                },
                () -> {
                    hide();
                    Sleep.now(act, null);
                }
        };

        FrameLayout[] bottomTiles = new FrameLayout[4];

        for (int i = 0; i < labels.length; i++) {
            final int index = i;

            FrameLayout tile = new FrameLayout(act);
            tile.setFocusable(true);
            tile.setFocusableInTouchMode(true);
            tile.setId(View.generateViewId());
            bottomTiles[i] = tile;
            tile.setContentDescription(labels[i]);
            tile.setBackground(V.shape(0x2A000000, 18, 0x28FFFFFF));

            View icon;

            if (i == 0) {
                icon = new BoltGlyph(act);
            } else if (i == 2) {
                icon = new BluetoothGlyph(act);
            } else if (i == 3) {
                icon = new PowerGlyph(act);
            } else {
                Icon original = new Icon(act, icons[i]);
                original.setColor(0xFFFFFFFF);
                icon = original;
            }

            tile.addView(icon, new FrameLayout.LayoutParams(
                    V.dp(22), V.dp(22), Gravity.CENTER
            ));

            tile.setOnFocusChangeListener((v, focused) -> {
                tile.setBackground(V.shape(
                        focused ? 0x44000000 : 0x2A000000,
                        18,
                        focused ? 0xB8FFFFFF : 0x28FFFFFF
                ));
                tile.animate()
                        .scaleX(focused ? 1.06f : 1f)
                        .scaleY(focused ? 1.06f : 1f)
                        .setDuration(V.FOCUS_MS)
                        .start();
            });

            tile.setOnClickListener(v -> actions[index].run());

            LinearLayout.LayoutParams tileParams =
                    new LinearLayout.LayoutParams(0, V.dp(60), 1f);

            if (i > 0) tileParams.leftMargin = V.dp(10);

            bottomRow.addView(tile, tileParams);
        }

        for (int i = 0; i < bottomTiles.length; i++) {
            bottomTiles[i].setNextFocusLeftId(bottomTiles[Math.max(0, i - 1)].getId());
            bottomTiles[i].setNextFocusRightId(bottomTiles[Math.min(bottomTiles.length - 1, i + 1)].getId());
        }

        recentsTile.setId(View.generateViewId());
        sleepTile.setId(View.generateViewId());
        recentsTile.setNextFocusDownId(bottomTiles[0].getId());
        sleepTile.setNextFocusDownId(bottomTiles[2].getId());
        bottomTiles[0].setNextFocusUpId(recentsTile.getId());
        bottomTiles[1].setNextFocusUpId(recentsTile.getId());
        bottomTiles[2].setNextFocusUpId(sleepTile.getId());
        bottomTiles[3].setNextFocusUpId(sleepTile.getId());

        settingsTile.setId(View.generateViewId());
        wifiTile.setId(View.generateViewId());
        nightTile.setId(View.generateViewId());

        settingsTile.setNextFocusDownId(recentsTile.getId());
        wifiTile.setNextFocusDownId(nightTile.getId());
        nightTile.setNextFocusUpId(wifiTile.getId());
        nightTile.setNextFocusDownId(sleepTile.getId());
        recentsTile.setNextFocusUpId(settingsTile.getId());
        sleepTile.setNextFocusUpId(nightTile.getId());

        recentsTile.setNextFocusRightId(sleepTile.getId());
        sleepTile.setNextFocusLeftId(recentsTile.getId());

        settingsTile.setNextFocusRightId(wifiTile.getId());
        wifiTile.setNextFocusLeftId(settingsTile.getId());
        nightTile.setNextFocusLeftId(settingsTile.getId());

        settingsTile.setNextFocusLeftId(settingsTile.getId());
        settingsTile.setNextFocusUpId(settingsTile.getId());
        wifiTile.setNextFocusUpId(wifiTile.getId());
        wifiTile.setNextFocusRightId(wifiTile.getId());
        nightTile.setNextFocusRightId(nightTile.getId());
        recentsTile.setNextFocusLeftId(recentsTile.getId());
        sleepTile.setNextFocusRightId(sleepTile.getId());
        bottomTiles[0].setNextFocusDownId(bottomTiles[0].getId());
        bottomTiles[1].setNextFocusDownId(bottomTiles[1].getId());
        bottomTiles[2].setNextFocusDownId(bottomTiles[2].getId());
        bottomTiles[3].setNextFocusDownId(bottomTiles[3].getId());

        LinearLayout.LayoutParams bottomParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );

        bottomParams.topMargin = V.dp(10);
        content.addView(bottomRow, bottomParams);
        sheet.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
        ));

        FrameLayout.LayoutParams panelParams =
                new FrameLayout.LayoutParams(
                        V.dp(344),
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.RIGHT
                );

        panelParams.setMargins(
                0,
                V.dp(90),
                V.dp(32),
                0
        );

        scrim.addView(sheet, panelParams);

        root.addView(scrim, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        sheet.requestFocus();
    }
    boolean isOpen() {
        return open;
    }

    boolean handleBack() {
        if (!open) return false;
        hide();
        return true;
    }

    void hide() {
        hide(true);
    }

    void hide(boolean restoreFocus) {
        if (!open) return;

        open = false;

        if (scrim != null) {
            root.removeView(scrim);
            scrim = null;
        }

        sheet = null;

        if (restoreFocus && returnFocus != null) {
            View focus = returnFocus;
            returnFocus = null;
            focus.post(focus::requestFocus);
        }

        host.onControlCenterClosed();
    }

    private static final class WifiGlyph extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF arc = new RectF();
        WifiGlyph(Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(0xFF38BDF8);
            dot.setColor(0xFF38BDF8);
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h * 0.80f;
            p.setStrokeWidth(Math.max(1.6f, w * 0.11f));
            float[] rs = {w * 0.72f, w * 0.46f};
            for (float r : rs) {
                arc.set(cx - r, cy - r, cx + r, cy + r);
                c.drawArc(arc, -135f, 90f, false, p);
            }
            c.drawCircle(cx, cy - w * 0.04f, Math.max(1.5f, w * 0.09f), dot);
        }
    }

    private static final class BoltGlyph extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();
        BoltGlyph(Context c) {
            super(c);
            p.setColor(0xFF34D399);
            p.setStyle(Paint.Style.FILL);
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            path.reset();
            path.moveTo(w * 0.56f, h * 0.08f);
            path.lineTo(w * 0.22f, h * 0.54f);
            path.lineTo(w * 0.48f, h * 0.54f);
            path.lineTo(w * 0.42f, h * 0.92f);
            path.lineTo(w * 0.78f, h * 0.46f);
            path.lineTo(w * 0.52f, h * 0.46f);
            path.close();
            c.drawPath(path, p);
        }
    }

    private static final class BluetoothGlyph extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();
        BluetoothGlyph(Context c) {
            super(c);
            p.setColor(0xFF60A5FA);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            p.setStrokeWidth(Math.max(1.6f, w * 0.095f));
            path.reset();
            path.moveTo(w * 0.28f, h * 0.30f);
            path.lineTo(w * 0.72f, h * 0.68f);
            path.lineTo(w * 0.48f, h * 0.88f);
            path.lineTo(w * 0.48f, h * 0.12f);
            path.lineTo(w * 0.72f, h * 0.32f);
            path.lineTo(w * 0.28f, h * 0.70f);
            c.drawPath(path, p);
        }
    }

    private static final class PowerGlyph extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        PowerGlyph(Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(0xD8FFFFFF);
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float s = Math.min(w, h) * 0.09f;
            p.setStrokeWidth(s);
            float r = Math.min(w, h) * 0.34f;
            float cx = w / 2f, cy = h / 2f + s * 0.3f;
            oval.set(cx - r, cy - r, cx + r, cy + r);
            c.drawArc(oval, -52f, 284f, false, p);
            c.drawLine(cx, cy - r - s * 0.45f, cx, cy - s * 0.1f, p);
        }
    }

}