package com.vesper.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dedicated Sports Hub activity containing the full 2-page Sports experience:
 *  - Page 1 (Hero): Back pill + Sports Hub logo + Sport/League/My Team glass dropdowns + full-bleed
 *    team hero with tinted gradient blur, NEXT MATCH info, crests, and Open Match CTA.
 *  - Page 2 (Standings & Live): 100% Gaussian-blurred Page 1 background + bold Standings heading +
 *    3 frosted glass-pill columns (Match Calendar, Primary Table, Secondary Table) + Sports Hub row +
 *    The Buzz (latest YouTube news & highlights for the selected team).
 */
public class SportsHubActivity extends Activity {
    private float EDGE = 48;
    private SharedPreferences prefs;

    // 2-page fade deck
    private FrameLayout pageDeck, heroWrap, page2Wrap;
    private ViewGroup[] pages;
    private int activePage = 0, pageAnimToken;

    // Page 1 views
    private ImageView heroBg, heroShade, teamCrest, oppCrest;
    private TextView kickerTv, titleTv, metaTv, compChip, btnText, vsTv, rankTv;
    private LinearLayout backBtn, spSportBtn, spLeagueBtn, spTeamBtn, heroBtn;
    private LinearLayout heroCal;
    private static final int HERO_CAL_DP = 320;
    private FrameLayout heroCalCard;
    private TextView spSportTxt, spLeagueTxt, spTeamTxt;

    // Page 2 views
    private ImageView page2Bg;
    private LinearLayout page2Body, colCalendar, colPrimary, colSecondary;
    private FrameLayout colCalendarCard, colPrimaryCard, colSecondaryCard;
    private LinearLayout sportsRow, buzzRow;
    private TextView sportsSub, buzzSub;

    // Backgrounds & data
    private Bitmap currentSportsBm;
    private Integer currentSportsGlow;
    private int bgToken, page2BgToken;
    private String bgLoadedKey;
    private RealMadrid.Selection spSel;
    private RealMadrid.Data rmData;
    private SportsHub.Result sportsData;
    private List<TeamBuzz.Video> buzzData = new ArrayList<>();
    private long rmAt, sportsAt, buzzAt;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.init(this);
        V.init(this);
        prefs = U.prefs(this);
        EDGE = V.edge(this);
        spSel = RealMadrid.saved(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(V.BG);
        getWindow().setBackgroundDrawable(null);

        pageDeck = new FrameLayout(this);
        pageDeck.setClipChildren(false);
        root.addView(pageDeck, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        buildHeroPage();
        buildStandingsPage();

        pages = new ViewGroup[] {heroWrap, page2Wrap};
        activePage = 0;
        for (int i = 0; i < pages.length; i++) {
            boolean show = (i == activePage);
            pages[i].setVisibility(show ? View.VISIBLE : View.INVISIBLE);
            pages[i].setAlpha(show ? 1f : 0f);
            pages[i].setDescendantFocusability(show ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }

        setContentView(root);
        V.unclipAll(root);

        fillRealMadrid();
        fillSports();
        fillBuzz();
        wireFocus();

        if (heroBtn != null) heroBtn.post(heroBtn::requestFocus);
    }

    @Override protected void onStart() {
        super.onStart();
        loadRealMadrid(false);
        loadSports(false);
        loadBuzz(false);
    }

    @Override protected void onResume() {
        super.onResume();
        if (currentSportsBm != null) ;
        if (System.currentTimeMillis() - rmAt > 900000) loadRealMadrid(false);
        if (System.currentTimeMillis() - sportsAt > 180000) loadSports(false);
        if (System.currentTimeMillis() - buzzAt > 900000) loadBuzz(false);
    }

    @Override public void onBackPressed() {
        if (activePage == 1) {
            showPage(0, true, heroBtn);
            return;
        }
        finish();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN && handlePageDpad(e.getKeyCode())) return true;
        return super.dispatchKeyEvent(e);
    }

    /** Deterministic 1-press Up/Down navigation across the 2 fade-in/fade-out Sports pages. */
    private boolean handlePageDpad(int keyCode) {
        // Nothing lies to the right of the last card of a line: the highlight stays where it is.
        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && activePage == 1) {
            View at = getCurrentFocus();
            return at != null && (at == colSecondaryCard || at == lastChild(sportsRow) || at == lastChild(buzzRow));
        }
        if (keyCode != KeyEvent.KEYCODE_DPAD_DOWN && keyCode != KeyEvent.KEYCODE_DPAD_UP) return false;
        View f = getCurrentFocus();
        if (f == null) return false;

        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (activePage == 0) {
                if (f == backBtn || f == spSportBtn || f == spLeagueBtn || f == spTeamBtn) {
                    if (heroBtn != null) { heroBtn.requestFocus(); return true; }
                } else if (f == heroBtn || f == heroCalCard) {
                    showPage(1, true, colCalendarCard);
                    return true;
                }
            } else { // activePage == 1
                if (f == colCalendarCard || f == colPrimaryCard || f == colSecondaryCard) {
                    View t = firstChild(sportsRow);
                    if (t != null) { t.requestFocus(); return true; }
                    View b = firstChild(buzzRow);
                    if (b != null) { b.requestFocus(); return true; }
                } else if (isDescendant(sportsRow, f)) {
                    View b = firstChild(buzzRow);
                    if (b != null) { b.requestFocus(); return true; }
                    return true;
                } else if (isDescendant(buzzRow, f)) {
                    return true;
                }
            }
        } else { // KEYCODE_DPAD_UP
            if (activePage == 0) {
                if (f == heroCalCard) {
                    spTeamBtn.requestFocus();
                    return true;
                } else if (f == heroBtn) {
                    if (spSportBtn != null) { spSportBtn.requestFocus(); return true; }
                } else if (f == backBtn || f == spSportBtn || f == spLeagueBtn || f == spTeamBtn) {
                    return true; // stay on top bar
                }
            } else { // activePage == 1
                if (f == colCalendarCard || f == colPrimaryCard || f == colSecondaryCard) {
                    showPage(0, true, heroBtn);
                    return true;
                } else if (isDescendant(sportsRow, f)) {
                    if (colCalendarCard != null) { colCalendarCard.requestFocus(); return true; }
                } else if (isDescendant(buzzRow, f)) {
                    View t = firstChild(sportsRow);
                    if (t != null) { t.requestFocus(); return true; }
                    if (colCalendarCard != null) { colCalendarCard.requestFocus(); return true; }
                }
            }
        }
        return false;
    }

    private void showPage(int targetIdx, boolean animate, final View focusTarget) {
        if (pages == null || pages.length == 0) return;
        targetIdx = Math.max(0, Math.min(pages.length - 1, targetIdx));
        final int prev = activePage;
        final boolean changed = (targetIdx != prev);
        activePage = targetIdx;
        final int tok = ++pageAnimToken;

        if (changed) {
            final ViewGroup out = pages[prev];
            final ViewGroup in = pages[targetIdx];
            out.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            in.setVisibility(View.VISIBLE);
            in.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            in.bringToFront();

            if (animate) {
                out.animate().cancel();
                out.animate().alpha(0f).setDuration(200)
                        .setInterpolator(new DecelerateInterpolator())
                        .withEndAction(() -> { if (tok == pageAnimToken && activePage != prev) out.setVisibility(View.INVISIBLE); })
                        .start();
                in.animate().cancel();
                in.setAlpha(0f);
                in.animate().alpha(1f).setDuration(260)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            } else {
                out.animate().cancel();
                out.setAlpha(0f);
                out.setVisibility(View.INVISIBLE);
                in.animate().cancel();
                in.setAlpha(1f);
            }
        } else {
            pages[targetIdx].setVisibility(View.VISIBLE);
            pages[targetIdx].setAlpha(1f);
            pages[targetIdx].setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        }
        if (focusTarget != null) focusTarget.post(focusTarget::requestFocus);
    }

    private boolean heroBlackTint() {
        return prefs != null && prefs.getBoolean("hero_black_tint", false);
    }

    // ================================================================== Page 1: Hero

    private void buildHeroPage() {
        heroWrap = new FrameLayout(this);
        heroWrap.setClipChildren(true);
        heroWrap.setBackgroundColor(V.BG);

        heroBg = V.image(this, ImageView.ScaleType.CENTER_CROP);
        heroWrap.addView(heroBg, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        heroShade = new ImageView(this);
        heroShade.setScaleType(ImageView.ScaleType.FIT_XY);
        heroWrap.addView(heroShade, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        View topFade = Ui.gradient(this, GradientDrawable.Orientation.TOP_BOTTOM, U.alpha(V.BG, 0.36f), 0x00000000);
        heroWrap.addView(topFade, U.flp(U.MATCH, V.dp(52), Gravity.TOP));

        // Top Header Bar (matches Home top bar V.pill glass guidelines)
        LinearLayout spBar = U.row(this);
        spBar.setGravity(Gravity.CENTER_VERTICAL);
        spBar.setPadding(V.dp(EDGE), V.dp(26 + (EDGE - 48) / 2), V.dp(EDGE), 0);
        spBar.setClipChildren(false);
        spBar.setClipToPadding(false);

        // Back pill to return directly to Home
        backBtn = V.pill(this, 34, 12, 14);
        backBtn.setId(View.generateViewId());
        Icon bi = new Icon(this, Icon.NEXT);
        bi.setRotation(180f); backBtn.addView(bi, new LinearLayout.LayoutParams(V.dp(14), V.dp(14)));
        TextView bt = V.text(this, "Volver", 12, 700, V.TEXT);
        bt.setSingleLine(true);
        int btw = (int) Math.ceil(bt.getPaint().measureText("Volver")) + V.dp(6);
        backBtn.addView(bt, lp(btw, U.WRAP, 6, 0, 0, 0));
        V.tint(backBtn, V.TEXT);
        backBtn.setContentDescription("Volver al inicio");
        backBtn.setOnFocusChangeListener((v, has) -> V.stylePill(backBtn, has, 17, null));
        backBtn.setOnClickListener(v -> finish());
        spBar.addView(backBtn, lp(U.WRAP, V.dp(34), 0, 0, 14, 0));

        // Custom Sports Hub Logo
        final ImageView spLogo = V.image(this, ImageView.ScaleType.FIT_START);
        spLogo.setAdjustViewBounds(true);
        spBar.addView(spLogo, new LinearLayout.LayoutParams(U.WRAP, V.dp(28)));
        U.IO.execute(() -> {
            Bitmap bm = null;
            try (InputStream is = getAssets().open("sports_hub_logo.png")) {
                bm = BitmapFactory.decodeStream(is);
            } catch (Throwable ignored) {}
            final Bitmap fbm = bm;
            U.MAIN.post(() -> { if (fbm != null) spLogo.setImageBitmap(fbm); });
        });

        View spSpacer = new View(this);
        spBar.addView(spSpacer, new LinearLayout.LayoutParams(0, 1, 1f));

        // Right-side Sport / League / My Team dropdown pills
        LinearLayout spDrops = U.row(this);
        spDrops.setClipChildren(false);
        spDrops.setClipToPadding(false);

        spSportTxt = V.text(this, "Fútbol", 11.5f, 700, V.TEXT);
        spSportBtn = makeDropdown(spSportTxt, this::openSportPicker);
        spDrops.addView(spSportBtn, lp(U.WRAP, V.dp(34), 0, 0, 10, 0));

        spLeagueTxt = V.text(this, "LaLiga", 11.5f, 700, V.TEXT);
        spLeagueBtn = makeDropdown(spLeagueTxt, this::openLeaguePicker);
        spDrops.addView(spLeagueBtn, lp(U.WRAP, V.dp(34), 0, 0, 10, 0));

        spTeamTxt = V.text(this, "Mi equipo: Real Madrid", 11.5f, 700, V.TEXT);
        spTeamBtn = makeDropdown(spTeamTxt, this::openTeamPicker);
        spDrops.addView(spTeamBtn, new LinearLayout.LayoutParams(U.WRAP, V.dp(34)));

        spBar.addView(spDrops, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));
        heroWrap.addView(spBar, U.flp(U.MATCH, U.WRAP, Gravity.TOP));

        updateDropdownLabels();
        applyHeroBackground(spSel != null && spSel.isDefaultRealMadrid() ? RealMadrid.ASSET_RM_BG : null, 0xFF147A3C);

        // Foreground: NEXT MATCH eyebrow, crests, <My Team> vs <Opponent>, meta, CTA pill
        LinearLayout fg = U.col(this);
        fg.setPadding(V.dp(EDGE), 0, V.dp(EDGE), V.dp(56));
        fg.setClipChildren(false);

        kickerTv = V.caps(this, "PRÓXIMO PARTIDO", 12, 0xFFFFD166);
        fg.addView(kickerTv);

        LinearLayout crestRow = U.row(this);
        teamCrest = V.image(this, ImageView.ScaleType.FIT_CENTER);
        crestRow.addView(teamCrest, new LinearLayout.LayoutParams(V.dp(42), V.dp(42)));
        vsTv = V.dim(V.text(this, "vs", 13, 700, V.TEXT), 0.75f);
        crestRow.addView(vsTv, lp(U.WRAP, U.WRAP, 12, 0, 12, 0));
        oppCrest = V.image(this, ImageView.ScaleType.FIT_CENTER);
        crestRow.addView(oppCrest, new LinearLayout.LayoutParams(V.dp(42), V.dp(42)));
        compChip = V.caps(this, "REAL MADRID", 9, V.TEXT);
        compChip.setSingleLine(true);
        compChip.setPadding(V.dp(11), V.dp(4), V.dp(11), V.dp(4));
        compChip.setBackground(V.shape(V.GLASS, 10, V.LINE));
        crestRow.addView(compChip, lp(U.WRAP, U.WRAP, 16, 0, 0, 0));
        fg.addView(crestRow, lp(U.WRAP, U.WRAP, 0, 14, 0, 0));

        titleTv = V.text(this, spSel != null ? spSel.teamName : "Real Madrid", 46, 800, V.TEXT);
        titleTv.setLetterSpacing(-0.025f);
        titleTv.setMaxLines(2);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleTv.setLineSpacing(0, 0.94f);
        titleTv.setMaxWidth(V.dp(720));
        fg.addView(titleTv, lp(U.WRAP, U.WRAP, 0, 12, 0, 0));

        metaTv = V.dim(V.text(this, "Cargando calendario\u2026", 14.5f, 500, V.TEXT), 0.85f);
        V.ellipsize(metaTv);
        metaTv.setMaxWidth(V.dp(680));
        fg.addView(metaTv, lp(U.WRAP, U.WRAP, 0, 10, 0, 0));

        rankTv = V.text(this, "", 13, 700, 0xFFFFD166);
        V.ellipsize(rankTv);
        rankTv.setMaxWidth(V.dp(680));
        rankTv.setVisibility(View.GONE);
        fg.addView(rankTv, lp(U.WRAP, U.WRAP, 0, 8, 0, 0));

        heroBtn = V.pill(this, 38, 18, 20);
        heroBtn.setId(View.generateViewId());
        Icon pi = new Icon(this, Icon.PLAY);
        heroBtn.addView(pi, new LinearLayout.LayoutParams(V.dp(12), V.dp(12)));
        btnText = V.text(this, "Abrir partido en Nuvio", 12.5f, 700, V.TEXT);
        btnText.setSingleLine(true);
        int bw = (int) Math.ceil(btnText.getPaint().measureText("Abrir partido en Nuvio")) + V.dp(6);
        heroBtn.addView(btnText, lp(bw, U.WRAP, 8, 0, 0, 0));
        V.tint(heroBtn, V.TEXT);
        heroBtn.setOnFocusChangeListener((v, has) -> V.stylePill(heroBtn, has, 19, null));
        heroBtn.setOnClickListener(v -> openTeamMatch());
        fg.addView(heroBtn, lp(U.WRAP, V.dp(38), 0, 18, 0, 0));

        heroWrap.addView(fg, U.flp(U.MATCH, U.WRAP, Gravity.BOTTOM | Gravity.START));
        heroCal = U.col(this);
        heroCalCard = makeColumnCard(heroCal, this::showFullCalendar);
        FrameLayout.LayoutParams clp = U.flp(V.dp(HERO_CAL_DP), U.WRAP, Gravity.BOTTOM | Gravity.END);
        clp.setMargins(0, 0, V.dp(EDGE), V.dp(56));
        heroWrap.addView(heroCalCard, clp);
        // the match's own lines stop before the card
        int room = getResources().getDisplayMetrics().widthPixels - V.dp(2 * EDGE + HERO_CAL_DP + 24);
        titleTv.setMaxWidth(room);
        metaTv.setMaxWidth(room);
        rankTv.setMaxWidth(room);

        pageDeck.addView(heroWrap, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
    }

    // ================================================================== Page 2: Standings, Sports Hub & The Buzz

    private void buildStandingsPage() {
        page2Wrap = new FrameLayout(this);
        page2Wrap.setClipChildren(true);
        page2Wrap.setBackgroundColor(V.BG);

        page2Bg = V.image(this, ImageView.ScaleType.CENTER_CROP);
        page2Wrap.addView(page2Bg, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        page2Body = new LinearLayout(this);
        page2Body.setOrientation(LinearLayout.VERTICAL);
        page2Body.setGravity(Gravity.CENTER_VERTICAL);
        page2Body.setClipChildren(false);
        page2Body.setClipToPadding(false);
        page2Body.setPadding(0, V.dp(10), 0, V.dp(10));

        // Bold page heading on top
        TextView standHeading = V.text(this, "Información", 18, 800, V.TEXT);
        standHeading.setLetterSpacing(-0.02f);
        standHeading.setPadding(V.dp(EDGE), 0, V.dp(EDGE), 0);
        page2Body.addView(standHeading, lp(U.WRAP, U.WRAP, 0, 0, 0, 6));

        LinearLayout cols = U.row(this);
        cols.setGravity(Gravity.TOP);
        cols.setClipChildren(false);
        cols.setClipToPadding(false);
        cols.setPadding(V.dp(EDGE), 0, V.dp(EDGE), 0);

        colCalendar = U.col(this);
        colCalendarCard = makeColumnCard(colCalendar, this::showFullCalendar);
        colPrimary = U.col(this);
        colPrimaryCard = makeColumnCard(colPrimary, () -> {
            RealMadrid.Data d = rmData != null ? rmData : RealMadrid.cached(spSel);
            if (d != null) showFullTable(d.primaryTableTitle, d.primaryTable, d);
        });
        colSecondary = U.col(this);
        colSecondaryCard = makeColumnCard(colSecondary, () -> {
            RealMadrid.Data d = rmData != null ? rmData : RealMadrid.cached(spSel);
            if (d != null) showFullTable(d.secondaryTableTitle, d.secondaryTable, d);
        });

        cols.addView(colCalendarCard, new LinearLayout.LayoutParams(0, U.WRAP, 1f));
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, U.WRAP, 1f);
        p2.leftMargin = V.dp(14);
        cols.addView(colPrimaryCard, p2);
        LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(0, U.WRAP, 1f);
        p3.leftMargin = V.dp(14);
        cols.addView(colSecondaryCard, p3);
        page2Body.addView(cols, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        page2Body.addView(space(6));
        LinearLayout sportsBlock = U.col(this);
        sportsSub = header(sportsBlock, "Sports Hub");
        sportsSub.setText("Cargando partidos en directo y próximos\u2026");
        sportsRow = makeRow(sportsBlock, 12);
        page2Body.addView(sportsBlock, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        page2Body.addView(space(4));
        LinearLayout buzzBlock = U.col(this);
        buzzSub = header(buzzBlock, "Resúmenes oficiales");
        buzzSub.setText("Resúmenes oficiales de partidos\u2026");
        buzzRow = makeRow(buzzBlock, 12);
        page2Body.addView(buzzBlock, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        page2Wrap.addView(page2Body, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        pageDeck.addView(page2Wrap, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
    }

    private LinearLayout makeDropdown(final TextView labelTv, final Runnable onClick) {
        final LinearLayout pill = V.pill(this, 34, 12, 12);
        pill.setId(View.generateViewId());
        labelTv.setSingleLine(true);
        labelTv.setEllipsize(TextUtils.TruncateAt.END);
        pill.addView(labelTv, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));
        Icon chev = new Icon(this, Icon.DOWN);
        pill.addView(chev, lp(V.dp(11), V.dp(11), 6, 0, 0, 0));
        V.tint(pill, V.TEXT);
        pill.setOnFocusChangeListener((v, has) -> V.stylePill(pill, has, 17, null));
        pill.setOnClickListener(v -> onClick.run());
        return pill;
    }

    private FrameLayout makeColumnCard(final LinearLayout content, final Runnable onClick) {
        final SportsCard card = new SportsCard(this, 20);
        card.setId(View.generateViewId());
        

        content.setPadding(V.dp(14), V.dp(10), V.dp(14), V.dp(9));
        card.body.addView(content, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));

        card.setOnFocusChangeListener((v, has) -> {
            card.animate().scaleX(has ? 1.025f : 1f).scaleY(has ? 1.025f : 1f)
                    .setDuration(160).setInterpolator(new DecelerateInterpolator()).start();
            card.setGlowFocused(has);
        });
        card.setOnClickListener(v -> onClick.run());
        return card;
    }

    private void wireFocus() {
        if (heroBtn == null || colCalendarCard == null || colPrimaryCard == null || colSecondaryCard == null) return;
        int bId = backBtn.getId(), sId = spSportBtn.getId(), lId = spLeagueBtn.getId(), tId = spTeamBtn.getId();
        int hId = heroBtn.getId(), cId = colCalendarCard.getId();

        backBtn.setNextFocusLeftId(bId);
        backBtn.setNextFocusRightId(sId);
        spSportBtn.setNextFocusLeftId(bId);
        spSportBtn.setNextFocusRightId(lId);
        spLeagueBtn.setNextFocusLeftId(sId);
        spLeagueBtn.setNextFocusRightId(tId);
        spTeamBtn.setNextFocusLeftId(lId);
        spTeamBtn.setNextFocusRightId(tId);
        for (LinearLayout d : new LinearLayout[] {backBtn, spSportBtn, spLeagueBtn, spTeamBtn}) {
            d.setNextFocusDownId(hId);
        }
        heroBtn.setNextFocusUpId(sId);
        heroBtn.setNextFocusDownId(cId);
        int hcId = heroCalCard.getId();
        heroBtn.setNextFocusRightId(hcId);
        heroCalCard.setNextFocusLeftId(hId);
        heroCalCard.setNextFocusRightId(hcId);
        heroCalCard.setNextFocusUpId(tId);

        int firstSport = (sportsRow != null && sportsRow.getChildCount() > 0) ? sportsRow.getChildAt(0).getId() : View.NO_ID;
        for (FrameLayout c : new FrameLayout[] {colCalendarCard, colPrimaryCard, colSecondaryCard}) {
            c.setNextFocusUpId(hId);
            if (firstSport != View.NO_ID) c.setNextFocusDownId(firstSport);
        }
        if (sportsRow != null) {
            for (int i = 0; i < sportsRow.getChildCount(); i++) sportsRow.getChildAt(i).setNextFocusUpId(cId);
        }
    }

    // ================================================================== Dropdown Pickers

    private void updateDropdownLabels() {
        if (spSel == null) spSel = RealMadrid.saved(this);
        if (spSportTxt != null) setMeasuredLabel(spSportTxt, RealMadrid.sportLabel(spSel.sport), V.dp(110));
        if (spLeagueTxt != null) {
            RealMadrid.League lg = RealMadrid.findLeague(spSel.sport, spSel.leagueSlug);
            setMeasuredLabel(spLeagueTxt, lg.name, V.dp(165));
        }
        if (spTeamTxt != null) {
            String tn = TextUtils.isEmpty(spSel.teamName) ? "Seleccionar equipo" : spSel.teamName;
            setMeasuredLabel(spTeamTxt, "Mi equipo: " + tn, V.dp(230));
        }
    }

    private void setMeasuredLabel(TextView tv, String text, int maxPx) {
        tv.setText(text);
        int w = Math.min(maxPx, (int) Math.ceil(tv.getPaint().measureText(text)) + V.dp(6));
        ViewGroup.LayoutParams p = tv.getLayoutParams();
        if (p != null) { p.width = w; tv.setLayoutParams(p); }
    }

    private void openSportPicker() {
        final android.app.Dialog dlg = new android.app.Dialog(this);
        LinearLayout rows = U.col(this);
        View current = null;
        for (final String[] sport : RealMadrid.SPORTS) {
            boolean cur = sport[0].equals(spSel.sport);
            String icon = RealMadrid.SPORT_BASKETBALL.equals(sport[0]) ? "\ud83c\udfc0"
                    : RealMadrid.SPORT_MLB.equals(sport[0]) ? "\u26be" : "\u26bd";
            View row = pickRow(rows, null, icon, sport[1], cur, () -> {
                dlg.dismiss();
                if (sport[0].equals(spSel.sport)) return;
                RealMadrid.League defLg = RealMadrid.leaguesFor(sport[0])[0];
                spSel.sport = sport[0];
                spSel.leagueSlug = defLg.slug;
                spSel.teamId = defLg.defaultTeamId;
                spSel.teamName = defLg.defaultTeamName;
                spSel.teamLogo = spSel.isDefaultRealMadrid() ? RealMadrid.RM_LOGO : null;
                RealMadrid.restoreTeam(this, spSel);
                RealMadrid.save(this, spSel);
                onSelectionChanged();
            });
            if (cur) current = row;
        }
        showPanel(dlg, "Seleccionar deporte", null, null, rows, current, 0.42f);
    }

    private void openLeaguePicker() {
        final RealMadrid.League[] leagues = RealMadrid.leaguesFor(spSel.sport);
        final android.app.Dialog dlg = new android.app.Dialog(this);
        LinearLayout rows = U.col(this);
        View current = null;
        for (final RealMadrid.League pick : leagues) {
            boolean cur = pick.slug.equals(spSel.leagueSlug);
            View row = pickRow(rows, leagueLogo(pick.slug), pick.name, pick.displayLabel(), cur, () -> {
                dlg.dismiss();
                if (pick.slug.equals(spSel.leagueSlug)) return;
                spSel.leagueSlug = pick.slug;
                spSel.teamId = pick.defaultTeamId;
                spSel.teamName = pick.defaultTeamName;
                spSel.teamLogo = spSel.isDefaultRealMadrid() ? RealMadrid.RM_LOGO : null;
                RealMadrid.restoreTeam(this, spSel);
                RealMadrid.save(this, spSel);
                onSelectionChanged();
            });
            if (cur) current = row;
        }
        showPanel(dlg, RealMadrid.sportLabel(spSel.sport) + (leagues.length >= 5 ? " \u00b7 5 ligas principales" : " \u00b7 Campeonatos"),
                null, null, rows, current, 0.5f);
    }

    private static String leagueLogo(String slug) {
        String soccer = "esp.1".equals(slug) ? "15" : "eng.1".equals(slug) ? "23" : "ita.1".equals(slug) ? "12"
                : "ger.1".equals(slug) ? "10" : "fra.1".equals(slug) ? "9" : null;
        if (soccer != null) return "https://a.espncdn.com/i/leaguelogos/soccer/500/" + soccer + ".png";
        if ("nba".equals(slug) || "wnba".equals(slug) || "mlb".equals(slug)) {
            return "https://a.espncdn.com/i/teamlogos/leagues/500/" + slug + ".png";
        }
        return null;
    }

    /** One choice of a picker: its logo, its name, and a tick on the one in use. */
    private View pickRow(LinearLayout rows, String logo, String badgeText, String label, boolean current, Runnable pick) {
        LinearLayout row = panelRow(current);
        FrameLayout badge = teamBadge(logo, badgeText, 28);
        // an emoji stands for a sport as it is, not cut down to initials
        if (badgeText.length() <= 2) ((TextView) badge.getChildAt(0)).setText(badgeText);
        row.addView(badge);
        TextView name = V.text(this, label, 14, current ? 800 : 600, V.TEXT);
        V.ellipsize(name);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, U.WRAP, 1f);
        nlp.leftMargin = V.dp(12);
        row.addView(name, nlp);
        if (current) row.addView(V.text(this, "\u2713", 14, 800, V.TEXT));
        row.setOnClickListener(v -> pick.run());
        rows.addView(row, lp(U.MATCH, U.WRAP, 0, 2, 0, 2));
        return row;
    }

    private void openTeamPicker() {
        RealMadrid.Data cur = rmData != null ? rmData : RealMadrid.cached(spSel);
        final List<RealMadrid.Team> teams = new ArrayList<>();
        if (cur != null && cur.teams != null) teams.addAll(cur.teams);
        if (teams.isEmpty()) {
            Toast.makeText(this, "Cargando equipos de esta liga\u2026", Toast.LENGTH_SHORT).show();
            loadRealMadrid(true);
            return;
        }
        RealMadrid.League lg = RealMadrid.findLeague(spSel.sport, spSel.leagueSlug);
        final android.app.Dialog dlg = new android.app.Dialog(this);
        LinearLayout rows = U.col(this);
        View current = null;
        for (final RealMadrid.Team t : teams) {
            boolean sel = RealMadrid.matchesTeam(spSel, t.id, t.name);
            View row = pickRow(rows, t.logo, t.name, t.name, sel, () -> {
                dlg.dismiss();
                spSel.teamId = t.id;
                spSel.teamName = t.name;
                spSel.teamLogo = t.logo;
                RealMadrid.save(this, spSel);
                onSelectionChanged();
            });
            if (sel) current = row;
        }
        showPanel(dlg, "Mi equipo \u00b7 " + lg.name, null, null, rows, current != null ? current : rows.getChildAt(0), 0.5f);
    }

    private void onSelectionChanged() {
        updateDropdownLabels();
        rmData = RealMadrid.cached(spSel);
        fillRealMadrid();
        fillSports();
        fillBuzz();
        loadRealMadrid(true);
        loadBuzz(true);
    }

    // ================================================================== Backgrounds (Tinted Blur + 100% Blur)

    private void applyHeroBackground(final String url, final int fallbackGlow) {
        final String key = url != null ? url : ("fallback:" + (spSel != null ? spSel.cacheKey() : ""));
        if (key.equals(bgLoadedKey)) return;
        bgLoadedKey = key;
        final int token = ++bgToken;
        final int heroH = U.H;

        if (RealMadrid.ASSET_RM_BG.equals(url)) {
            U.IO.execute(() -> {
                Bitmap bm = null;
                try (InputStream is = getAssets().open("rm_hero.jpg")) {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inPreferredConfig = Bitmap.Config.RGB_565;
                    bm = BitmapFactory.decodeStream(is, null, o);
                } catch (Throwable ignored) {}
                final Bitmap fbm = bm;
                final boolean bt = heroBlackTint();
                Integer ext = fbm != null ? ArtColor.extract(fbm) : null;
                final int glow = ext != null ? ArtColor.asGlow(ext) : 0xFF147A3C;
                final Bitmap sh = fbm != null
                        ? SportsBackground.bakeSoft(fbm, 640, 360, V.BG, glow, bt)
                        : SportsBackground.bake(Math.max(320, U.W / 2), Math.max(180, heroH / 2), V.BG, glow);
                U.MAIN.post(() -> {
                    if (token != bgToken) return;
                    currentSportsBm = fbm;
                    currentSportsGlow = glow;
                    if (fbm != null) ;
                    if (heroBg != null && fbm != null) heroBg.setImageBitmap(fbm);
                    if (heroShade != null && sh != null) heroShade.setImageBitmap(sh);
                    refreshPage2Bg();
                });
            });
            return;
        }

        if (!TextUtils.isEmpty(url)) {
            Img.load(this, url, HomeActivity.WALL_W, bm -> {
                if (token != bgToken) return;
                if (bm != null) {
                    if (heroBg != null) heroBg.setImageBitmap(bm);
                    final boolean bt = heroBlackTint();
                    U.IO.execute(() -> {
                        Integer ext = ArtColor.extract(bm);
                        final int glow = ext != null ? ArtColor.asGlow(ext) : fallbackGlow;
                        final Bitmap sh = SportsBackground.bakeSoft(bm, 640, 360, V.BG, glow, bt);
                        U.MAIN.post(() -> {
                            if (token != bgToken) return;
                            currentSportsBm = bm;
                            currentSportsGlow = glow;
                            ;
                            if (heroShade != null && sh != null) heroShade.setImageBitmap(sh);
                            refreshPage2Bg();
                        });
                    });
                } else {
                    bakeGradientFallback(token, heroH, fallbackGlow);
                }
            });
        } else {
            bakeGradientFallback(token, heroH, fallbackGlow);
        }
    }

    private void bakeGradientFallback(final int token, final int heroH, final int glowColor) {
        currentSportsBm = null;
        currentSportsGlow = glowColor;
        if (heroBg != null) heroBg.setImageDrawable(null);
        U.IO.execute(() -> {
            final Bitmap sh = SportsBackground.bake(Math.max(320, U.W / 2), Math.max(180, heroH / 2), V.BG, glowColor);
            U.MAIN.post(() -> {
                if (token != bgToken) return;
                if (heroShade != null && sh != null) heroShade.setImageBitmap(sh);
                if (page2Bg != null && sh != null) page2Bg.setImageBitmap(sh);
            });
        });
    }

    private void refreshPage2Bg() {
        if (page2Bg == null || currentSportsBm == null || currentSportsBm.isRecycled()) return;
        final Bitmap src = currentSportsBm;
        final Integer glow = currentSportsGlow;
        final boolean bt = heroBlackTint();
        final int tok = ++page2BgToken;
        U.IO.execute(() -> {
            final Bitmap blurred = SportsBackground.bakeFullBlur(src, 320, 180, V.BG, glow, bt);
            U.MAIN.post(() -> {
                if (tok == page2BgToken && page2Bg != null && blurred != null) page2Bg.setImageBitmap(blurred);
            });
        });
    }

    // ================================================================== Data Load & Render

    private void loadRealMadrid(boolean force) {
        if (spSel == null) spSel = RealMadrid.saved(this);
        rmAt = System.currentTimeMillis();
        final String reqKey = spSel.cacheKey();
        RealMadrid.load(this, spSel, force, d -> {
            if (spSel == null || !reqKey.equals(spSel.cacheKey())) return;
            rmData = d;
            updateDropdownLabels();
            fillRealMadrid();
            loadBuzz(false);
        });
    }

    private void loadSports(boolean force) {
        sportsAt = System.currentTimeMillis();
        SportsHub.load(this, force, r -> {
            sportsData = r;
            fillSports();
        });
    }

    private void loadBuzz(boolean force) {
        if (spSel == null) spSel = RealMadrid.saved(this);
        buzzAt = System.currentTimeMillis();
        final String reqKey = TeamBuzz.queryKey(spSel);
        TeamBuzz.load(spSel, force, list -> {
            if (spSel == null || !reqKey.equals(TeamBuzz.queryKey(spSel))) return;
            buzzData = list != null ? list : new ArrayList<>();
            fillBuzz();
        });
    }

    private void fillRealMadrid() {
        if (titleTv == null) return;
        if (spSel == null) spSel = RealMadrid.saved(this);
        updateDropdownLabels();
        RealMadrid.Data d = rmData != null ? rmData : RealMadrid.cached(spSel);
        String teamName = !TextUtils.isEmpty(spSel.teamName) ? spSel.teamName : RealMadrid.DEFAULT_TEAM_NAME;
        String teamLogo = (d != null && !TextUtils.isEmpty(d.teamLogo)) ? d.teamLogo : spSel.teamLogo;

        if (!TextUtils.isEmpty(teamLogo)) {
            Img.load(this, teamLogo, V.dp(48), bm -> { if (bm != null && teamCrest != null) teamCrest.setImageBitmap(bm); });
        } else if (teamCrest != null) {
            teamCrest.setImageDrawable(null);
        }

        String bgUrl = spSel.isDefaultRealMadrid() ? RealMadrid.ASSET_RM_BG : (d != null ? d.heroBgUrl : null);
        applyHeroBackground(bgUrl, 0xFF147A3C);

        boolean isMotor = spSel.isMotorsport();
        if (vsTv != null) vsTv.setVisibility(isMotor ? View.GONE : View.VISIBLE);
        if (oppCrest != null) oppCrest.setVisibility(isMotor ? View.GONE : View.VISIBLE);
        if (teamCrest != null) teamCrest.setVisibility(isMotor && TextUtils.isEmpty(teamLogo) ? View.GONE : View.VISIBLE);
        if (btnText != null) setMeasuredLabel(btnText, isMotor ? "Abrir carrera en Nuvio" : "Abrir partido en Nuvio", V.dp(220));

        if (d != null && d.nextMatch() != null) {
            RealMadrid.Fixture nx = d.nextMatch();
            kickerTv.setText(nx.live ? (nx.isRace ? "\u25cf CARRERA EN DIRECTO" : "\u25cf EN DIRECTO")
                    : (nx.isRace ? "PRÓXIMA CARRERA" : "PRÓXIMO PARTIDO"));
            kickerTv.setTextColor(nx.live ? 0xFFFF5252 : 0xFFFFD166);
            titleTv.setText(nx.heroTitle());
            metaTv.setText(nx.heroMeta());
            compChip.setText(!TextUtils.isEmpty(nx.league) ? nx.league : teamName);
            if (!nx.isRace && !TextUtils.isEmpty(nx.opponentLogo)) {
                Img.load(this, nx.opponentLogo, V.dp(48), bm -> { if (bm != null && oppCrest != null) oppCrest.setImageBitmap(bm); });
            } else if (oppCrest != null) {
                oppCrest.setImageDrawable(null);
            }
        } else {
            kickerTv.setText(isMotor ? "PRÓXIMA CARRERA" : "PRÓXIMO PARTIDO");
            kickerTv.setTextColor(0xFFFFD166);
            titleTv.setText(teamName);
            RealMadrid.League lg = RealMadrid.findLeague(spSel.sport, spSel.leagueSlug);
            compChip.setText(lg.name);
            metaTv.setText(d == null ? "Cargando calendario de " + teamName + "\u2026" : "No hay próximos eventos programados");
            if (oppCrest != null) oppCrest.setImageDrawable(null);
        }

        // Where the chosen team stands now, under its next match.
        RealMadrid.Standing mine = null;
        if (d != null) for (RealMadrid.Standing s : d.primaryTable) if (s.isSelected) { mine = s; break; }
        if (rankTv != null) {
            if (mine != null) rankTv.setText(d.primaryTableTitle + ": " + mine.rank + ".\u00ba  \u00b7  " + mine.col3 + " " + d.col3Head);
            rankTv.setVisibility(mine != null ? View.VISIBLE : View.GONE);
        }

        fillCalendarCol(heroCal, d != null ? d.calendar : null, teamName, d != null ? d.calendarTitle : (isMotor ? "Calendario de carreras" : "Calendario de partidos"));
        fillCalendarCol(colCalendar, d != null ? d.calendar : null, teamName, d != null ? d.calendarTitle : (isMotor ? "Calendario de carreras" : "Calendario de partidos"));
        String t1 = d != null ? d.primaryTableTitle : RealMadrid.findLeague(spSel.sport, spSel.leagueSlug).name + " - Clasificación";
        String t2 = d != null ? d.secondaryTableTitle : "Clasificación";
        fillStandingCol(colPrimary, t1, d != null ? d.primaryTable : null, d != null ? d.rankIn(d.primaryTable) : 0, d, false);
        fillStandingCol(colSecondary, t2, d != null ? d.secondaryTable : null, d != null ? d.rankIn(d.secondaryTable) : 0, d, true);
    }

    private void fillCalendarCol(LinearLayout box, List<RealMadrid.Fixture> list, String teamName, String calTitle) {
        if (box == null) return;
        box.removeAllViews();
        LinearLayout head = U.row(this);
        head.addView(V.text(this, calTitle, 12.5f, 800, V.TEXT), new LinearLayout.LayoutParams(0, U.WRAP, 1f));
        TextView chip = V.caps(this, teamName, 7.5f, V.TEXT);
        chip.setSingleLine(true);
        chip.setEllipsize(TextUtils.TruncateAt.END);
        chip.setMaxWidth(V.dp(115));
        chip.setPadding(V.dp(9), V.dp(3), V.dp(9), V.dp(3));
        chip.setBackground(V.shape(V.GLASS_STRONG, 10, V.LINE));
        head.addView(chip);
        box.addView(head, lp(U.MATCH, U.WRAP, 0, 0, 0, 7));

        if (list == null || list.isEmpty()) {
            box.addView(V.dim(V.text(this, rmData == null ? "Cargando calendario\u2026" : "No hay próximos eventos", 10, 500, V.TEXT), 0.65f));
            return;
        }
        int shown = 0;
        for (RealMadrid.Fixture f : list) {
            if (shown >= 5) break;
            LinearLayout row = U.row(this);
            row.setPadding(V.dp(7), V.dp(3.5f), V.dp(7), V.dp(3.5f));
            if (shown == 0) row.setBackground(V.shape(0x26FFFFFF, 10, V.LINE));
            if (!f.isRace) {
                final ImageView crest = V.image(this, ImageView.ScaleType.FIT_CENTER);
                row.addView(crest, new LinearLayout.LayoutParams(V.dp(15), V.dp(15)));
                if (!TextUtils.isEmpty(f.opponentLogo)) {
                    Img.load(this, f.opponentLogo, V.dp(30), bm -> { if (bm != null) crest.setImageBitmap(bm); });
                }
            }
            String rowLabel = f.isRace ? f.opponent : ((f.home ? "vs " : "@ ") + f.opponent);
            TextView opp = V.text(this, rowLabel, 10, shown == 0 ? 700 : 600, V.TEXT);
            V.ellipsize(opp);
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0, U.WRAP, 1f);
            olp.leftMargin = f.isRace ? 0 : V.dp(6);
            olp.rightMargin = V.dp(6);
            row.addView(opp, olp);

            TextView lg = V.caps(this, f.leagueShort, 6.8f, "UCL".equals(f.leagueShort) ? 0xFF8FD3FF : U.alpha(V.TEXT, 0.72f));
            lg.setSingleLine(true);
            row.addView(lg, lp(U.WRAP, U.WRAP, 0, 0, 6, 0));

            String dt = f.live ? "EN DIRECTO" : (f.dateLabel != null ? f.dateLabel : "");
            TextView dtTv = V.dim(V.text(this, dt, 9, 600, f.live ? 0xFFFF5252 : V.TEXT), f.live ? 1f : 0.75f);
            dtTv.setSingleLine(true);
            row.addView(dtTv);
            box.addView(row, lp(U.MATCH, U.WRAP, 0, 1, 0, 1));
            shown++;
        }
        String unit = (spSel != null && spSel.isMotorsport()) ? "carreras" : "partidos";
        TextView foot = V.dim(V.text(this, "Pulsa OK para ver el calendario completo (" + list.size() + " " + unit + ")", 8, 500, V.TEXT), 0.55f);
        box.addView(foot, lp(U.WRAP, U.WRAP, 4, 5, 0, 0));
    }

    private void fillStandingCol(LinearLayout box, String title, List<RealMadrid.Standing> table, int teamRank, RealMadrid.Data meta, boolean secondary) {
        if (box == null) return;
        box.removeAllViews();
        LinearLayout head = U.row(this);
        TextView tTv = V.text(this, title, 12.5f, 800, V.TEXT);
        V.ellipsize(tTv);
        head.addView(tTv, new LinearLayout.LayoutParams(0, U.WRAP, 1f));
        if (teamRank > 0 && spSel != null) {
            TextView chip = V.caps(this, spSel.shortTeamTag() + " #" + teamRank, 7.5f, V.INK);
            chip.setSingleLine(true);
            chip.setPadding(V.dp(9), V.dp(3), V.dp(9), V.dp(3));
            chip.setBackground(V.shape(V.TEXT, 10, 0));
            head.addView(chip);
        }
        box.addView(head, lp(U.MATCH, U.WRAP, 0, 0, 0, 6));

        if (table == null || table.isEmpty()) {
            box.addView(V.dim(V.text(this, meta == null ? "Cargando clasificación\u2026" : "Clasificación no disponible fuera de temporada", 10, 500, V.TEXT), 0.65f));
            return;
        }
        String entH = (secondary && meta != null && !TextUtils.isEmpty(meta.secondaryEntityHead))
                ? meta.secondaryEntityHead : (meta != null ? meta.entityHead : "Club");
        String h1 = meta != null ? meta.col1Head : "P";
        String h2 = meta != null ? meta.col2Head : "GD";
        String h3 = meta != null ? meta.col3Head : "PTS";

        LinearLayout ch = U.row(this);
        ch.setPadding(V.dp(7), 0, V.dp(7), V.dp(3));
        ch.addView(tableCell("#", 20, Gravity.START, 8, 600, U.alpha(V.TEXT, 0.55f)));
        TextView clubH = V.dim(V.caps(this, entH, 7.5f, V.TEXT), 0.55f);
        ch.addView(clubH, new LinearLayout.LayoutParams(0, U.WRAP, 1f));
        ch.addView(tableCell(h1, 22, Gravity.END, 8, 600, U.alpha(V.TEXT, 0.55f)));
        ch.addView(tableCell(h2, 28, Gravity.END, 8, 600, U.alpha(V.TEXT, 0.55f)));
        ch.addView(tableCell(h3, 32, Gravity.END, 8, 700, U.alpha(V.TEXT, 0.7f)));
        box.addView(ch);

        List<RealMadrid.Standing> pick = new ArrayList<>();
        boolean hasMine = false;
        for (int i = 0; i < Math.min(5, table.size()); i++) {
            RealMadrid.Standing s = table.get(i);
            pick.add(s);
            if (s.isSelected) hasMine = true;
        }
        if (!hasMine) {
            for (RealMadrid.Standing s : table) if (s.isSelected) { pick.set(pick.size() - 1, s); break; }
        }
        for (RealMadrid.Standing s : pick) {
            LinearLayout r = U.row(this);
            r.setPadding(V.dp(7), V.dp(3.5f), V.dp(7), V.dp(3.5f));
            if (s.isSelected) r.setBackground(V.shape(0x26FFFFFF, 10, V.LINE));
            r.addView(tableCell(String.valueOf(s.rank), 20, Gravity.START, 9.5f, s.isSelected ? 800 : 600,
                    s.isSelected ? V.TEXT : U.alpha(V.TEXT, 0.72f)));
            if (!TextUtils.isEmpty(s.logo)) {
                final ImageView crest = V.image(this, ImageView.ScaleType.FIT_CENTER);
                r.addView(crest, lp(V.dp(14), V.dp(14), 0, 0, 5, 0));
                Img.load(this, s.logo, V.dp(28), bm -> { if (bm != null) crest.setImageBitmap(bm); });
            }
            TextView name = V.text(this, s.name, 9.8f, s.isSelected ? 800 : 500, s.isSelected ? V.TEXT : U.alpha(V.TEXT, 0.9f));
            V.ellipsize(name);
            r.addView(name, new LinearLayout.LayoutParams(0, U.WRAP, 1f));
            r.addView(tableCell(s.col1, 22, Gravity.END, 9, 500, U.alpha(V.TEXT, 0.75f)));
            r.addView(tableCell(s.col2, 28, Gravity.END, 9, 500, U.alpha(V.TEXT, 0.75f)));
            r.addView(tableCell(s.col3, 32, Gravity.END, 9.8f, 800, V.TEXT));
            box.addView(r, lp(U.MATCH, U.WRAP, 0, 1, 0, 1));
        }
        TextView foot = V.dim(V.text(this, "Pulsa OK para ver la clasificación completa (" + table.size() + " equipos)", 8, 500, V.TEXT), 0.55f);
        box.addView(foot, lp(U.WRAP, U.WRAP, 4, 5, 0, 0));
    }

    private void fillSports() {
        if (sportsRow == null) return;
        sportsRow.removeAllViews();
        SportsHub.Result raw = sportsData != null ? sportsData : SportsHub.cached();
        SportsHub.Result r = (raw != null && spSel != null)
                ? SportsHub.prioritize(raw, spSel.sport, spSel.teamName) : raw;
        int cw = V.dp(188), ch = V.dp(78);
        if (r == null || r.matches.isEmpty()) {
            sportsSub.setText(sportsAt == 0 ? "Cargando partidos en directo y próximos\u2026" : "No hay partidos ahora \u00b7 vuelve a consultar pronto");
        } else {
            StringBuilder sb = new StringBuilder();
            if (r.liveCount > 0) sb.append(r.liveCount).append(" en directo");
            if (r.upcomingCount > 0) {
                if (sb.length() > 0) sb.append(" \u00b7 ");
                sb.append(r.upcomingCount).append(" próximos");
            }
            sb.append(" \u00b7 disponible en Nuvio");
            sportsSub.setText(sb.toString());

            for (final SportsHub.Match m : r.matches) {
                final SportsCard card = new SportsCard(this, 16);
                card.setLayoutParams(new LinearLayout.LayoutParams(cw, ch));
                if (m.live) card.setCardBackground(V.shape(0x40FF5252, 16, 0));

                LinearLayout body = U.col(this);
                body.setPadding(V.dp(10), V.dp(6), V.dp(10), V.dp(6));

                LinearLayout top = U.row(this);
                TextView badge = V.caps(this, m.badgeText(), 7.5f, m.live ? 0xFFFFFFFF : U.alpha(V.TEXT, 0.9f));
                badge.setSingleLine(true);
                badge.setPadding(V.dp(6), V.dp(2), V.dp(6), V.dp(2));
                badge.setBackground(V.shape(m.live ? 0xFFE53935 : 0x26FFFFFF, 6, 0));
                top.addView(badge, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));
                String lg = !TextUtils.isEmpty(m.league) ? m.league : (m.category != null ? m.category.toUpperCase(Locale.ROOT) : "");
                TextView lgTv = V.dim(V.text(this, lg, 8.5f, 600, V.TEXT), 0.72f);
                V.ellipsize(lgTv);
                lgTv.setGravity(Gravity.END);
                LinearLayout.LayoutParams lgLp = new LinearLayout.LayoutParams(0, U.WRAP, 1f);
                lgLp.leftMargin = V.dp(6);
                top.addView(lgTv, lgLp);
                body.addView(top, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

                LinearLayout logos = U.row(this);
                logos.setGravity(Gravity.CENTER);
                if (!TextUtils.isEmpty(m.team1) && !TextUtils.isEmpty(m.team2)) {
                    logos.addView(teamBadge(m.logo1, m.team1, 26));
                    TextView vs = V.dim(V.text(this, "vs", 9, 700, V.TEXT), 0.55f);
                    logos.addView(vs, lp(U.WRAP, U.WRAP, 9, 0, 9, 0));
                    logos.addView(teamBadge(m.logo2, m.team2, 26));
                } else {
                    String singleLogo = !TextUtils.isEmpty(m.leagueBadge) ? m.leagueBadge : m.logo1;
                    logos.addView(teamBadge(singleLogo, m.title, 28));
                }
                LinearLayout.LayoutParams midLp = new LinearLayout.LayoutParams(U.MATCH, 0, 1f);
                midLp.topMargin = V.dp(3);
                body.addView(logos, midLp);

                TextView tTv = V.text(this, m.title, 10.5f, 700, V.TEXT);
                V.ellipsize(tTv);
                tTv.setGravity(Gravity.CENTER);
                body.addView(tTv, lp(U.MATCH, U.WRAP, 0, 2, 0, 0));
                card.body.addView(body, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

                card.setContentDescription(m.title);
                card.setOnFocusChangeListener((v, has) -> {
                    card.animate().scaleX(has ? 1.07f : 1f).scaleY(has ? 1.07f : 1f)
                            .setDuration(160).setInterpolator(new DecelerateInterpolator()).start();
                    card.setGlowFocused(has);
                });
                card.setOnClickListener(v -> chooseMatchApp(m));
                addToRow(sportsRow, card);
            }
        }

        final SportsCard setup = new SportsCard(this, 16);
        setup.setLayoutParams(new LinearLayout.LayoutParams(V.dp(152), ch));
        
        LinearLayout sc = U.col(this);
        sc.setGravity(Gravity.CENTER);
        sc.setPadding(V.dp(12), V.dp(8), V.dp(12), V.dp(8));
        sc.addView(V.caps(this, "Complemento de Nuvio", 8, V.accent()));
        TextView st = V.text(this, "Instalar Live Sports", 11, 700, V.TEXT);
        st.setGravity(Gravity.CENTER);
        sc.addView(st, lp(U.WRAP, U.WRAP, 0, 4, 0, 0));
        TextView ss = V.dim(V.text(this, "Un clic en Nuvio", 9, 500, V.TEXT), 0.65f);
        ss.setGravity(Gravity.CENTER);
        sc.addView(ss, lp(U.WRAP, U.WRAP, 0, 3, 0, 0));
        setup.body.addView(sc, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        setup.setOnFocusChangeListener((v, has) -> {
            setup.animate().scaleX(has ? 1.07f : 1f).scaleY(has ? 1.07f : 1f)
                    .setDuration(160).setInterpolator(new DecelerateInterpolator()).start();
            setup.setGlowFocused(has);
        });
        setup.setOnClickListener(v -> SportsHub.installAddon(this));
        addToRow(sportsRow, setup);
        wireFocus();
    }

    private void fillBuzz() {
        if (buzzRow == null) return;
        buzzRow.removeAllViews();
        if (spSel == null) spSel = RealMadrid.saved(this);
        String team = TextUtils.isEmpty(spSel.teamName) ? RealMadrid.DEFAULT_TEAM_NAME : spSel.teamName;
        String key = TeamBuzz.queryKey(spSel);
        List<TeamBuzz.Video> list = !buzzData.isEmpty() ? buzzData : TeamBuzz.cached(key);
        if (list == null || list.isEmpty()) {
            if (buzzSub != null) buzzSub.setText(buzzAt == 0 ? "Cargando resúmenes de " + team + "..." : "No hay resúmenes oficiales disponibles de " + team);
            return;
        }
        if (buzzSub != null) buzzSub.setText("Resúmenes oficiales de partidos \u00b7 " + team);

        int cw = V.dp(186), ch = V.dp(104);
        for (final TeamBuzz.Video vid : list) {
            final SportsCard card = new SportsCard(this, 16);
            card.setLayoutParams(new LinearLayout.LayoutParams(cw, ch));
            

            final ImageView thumb = V.image(this, ImageView.ScaleType.CENTER_CROP);
            card.body.addView(thumb, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            if (!TextUtils.isEmpty(vid.thumb)) {
                Img.load(this, vid.thumb, cw, bm -> { if (bm != null) thumb.setImageBitmap(bm); });
            }

            View scrimV = Ui.gradient(this, GradientDrawable.Orientation.TOP_BOTTOM, 0x00000000, 0xEB07090F);
            card.body.addView(scrimV, U.flp(U.MATCH, V.dp(66), Gravity.BOTTOM));

            if (!TextUtils.isEmpty(vid.duration)) {
                TextView dur = V.text(this, vid.duration, 8, 700, V.TEXT);
                dur.setSingleLine(true);
                dur.setPadding(V.dp(6), V.dp(2), V.dp(6), V.dp(2));
                dur.setBackground(V.shape(0xB30A0C12, 8, 0));
                FrameLayout.LayoutParams dlp = U.flp(U.WRAP, U.WRAP, Gravity.TOP | Gravity.END);
                dlp.setMargins(0, V.dp(7), V.dp(7), 0);
                card.body.addView(dur, dlp);
            }

            LinearLayout tx = U.col(this);
            tx.setPadding(V.dp(9), 0, V.dp(9), V.dp(7));
            TextView tTv = V.text(this, vid.title, 9.5f, 700, V.TEXT);
            tTv.setMaxLines(2);
            tTv.setEllipsize(TextUtils.TruncateAt.END);
            tTv.setLineSpacing(V.dpf(1), 1f);
            tx.addView(tTv);
            String m = vid.meta();
            if (!TextUtils.isEmpty(m)) {
                TextView mTv = V.dim(V.text(this, m, 8, 500, V.TEXT), 0.78f);
                V.ellipsize(mTv);
                tx.addView(mTv, lp(U.MATCH, U.WRAP, 0, 2, 0, 0));
            }
            card.body.addView(tx, U.flp(U.MATCH, U.WRAP, Gravity.BOTTOM));

            card.setContentDescription(vid.title);
            card.setOnFocusChangeListener((v, has) -> {
                card.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f)
                        .setDuration(160).setInterpolator(new DecelerateInterpolator()).start();
                card.body.setForeground(has ? new EdgeRing(V.dpf(16), 0) : null);
            });
            card.setOnClickListener(v -> TeamBuzz.open(this, vid));
            addToRow(buzzRow, card);
        }
    }

    // ================================================================== Modals & Actions

    private void showFullCalendar() {
        final RealMadrid.Data d = rmData != null ? rmData : RealMadrid.cached(spSel);
        if (d == null || d.calendar.isEmpty()) return;
        final android.app.Dialog dlg = new android.app.Dialog(this);
        String team = spSel != null && !TextUtils.isEmpty(spSel.teamName) ? spSel.teamName : "Equipo";
        LinearLayout rows = U.col(this);
        View first = null;
        for (RealMadrid.Fixture f : d.calendar) {
            LinearLayout row = panelRow(false);
            if (!f.isRace) row.addView(teamBadge(f.opponentLogo, f.opponent, 24));
            TextView opp = V.text(this, f.isRace ? f.opponent : ((f.home ? "vs " : "@ ") + f.opponent), 13, 700, V.TEXT);
            V.ellipsize(opp);
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0, U.WRAP, 1f);
            olp.leftMargin = f.isRace ? 0 : V.dp(10);
            olp.rightMargin = V.dp(10);
            row.addView(opp, olp);
            TextView lg = V.caps(this, f.leagueShort, 8.5f, "UCL".equals(f.leagueShort) ? 0xFF8FD3FF : U.alpha(V.TEXT, 0.72f));
            lg.setSingleLine(true);
            row.addView(lg, lp(U.WRAP, U.WRAP, 0, 0, 14, 0));
            String date = f.live ? "EN DIRECTO" : f.fullDateLabel != null ? f.fullDateLabel : f.dateLabel != null ? f.dateLabel : "";
            TextView dt = V.text(this, date, 11, 600, f.live ? 0xFFFF5252 : U.alpha(V.TEXT, 0.8f));
            dt.setSingleLine(true);
            row.addView(dt);
            row.setOnClickListener(v -> { dlg.dismiss(); openTeamMatch(); });
            rows.addView(row, lp(U.MATCH, U.WRAP, 0, 2, 0, 2));
            if (first == null) first = row;
        }
        showPanel(dlg, d.calendarTitle, team, null, rows, first, 0.62f);
    }

    private void showFullTable(String title, List<RealMadrid.Standing> table, RealMadrid.Data meta) {
        if (table == null || table.isEmpty()) return;
        final android.app.Dialog dlg = new android.app.Dialog(this);
        boolean secondary = meta != null && table == meta.secondaryTable;
        String entity = meta == null ? "Club" : secondary && !TextUtils.isEmpty(meta.secondaryEntityHead)
                ? meta.secondaryEntityHead : meta.entityHead;

        LinearLayout head = U.row(this);
        head.setPadding(V.dp(10), 0, V.dp(10), V.dp(4));
        int dim = U.alpha(V.TEXT, 0.6f);
        head.addView(tableCell("#", 30, Gravity.START, 10, 700, dim));
        head.addView(V.text(this, entity, 10, 700, dim), new LinearLayout.LayoutParams(0, U.WRAP, 1f));
        head.addView(tableCell(meta != null ? meta.col1Head : "P", 40, Gravity.END, 10, 700, dim));
        head.addView(tableCell(meta != null ? meta.col2Head : "GD", 48, Gravity.END, 10, 700, dim));
        head.addView(tableCell(meta != null ? meta.col3Head : "PTS", 52, Gravity.END, 10, 700, dim));

        LinearLayout rows = U.col(this);
        View first = null, mine = null;
        for (RealMadrid.Standing s : table) {
            LinearLayout row = panelRow(s.isSelected);
            int weight = s.isSelected ? 800 : 600;
            row.addView(tableCell(String.valueOf(s.rank), 30, Gravity.START, 12.5f, weight, V.TEXT));
            row.addView(teamBadge(s.logo, s.name, 22));
            TextView name = V.text(this, s.name, 13, weight, V.TEXT);
            V.ellipsize(name);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, U.WRAP, 1f);
            nlp.leftMargin = V.dp(8);
            row.addView(name, nlp);
            row.addView(tableCell(s.col1, 40, Gravity.END, 12, 500, U.alpha(V.TEXT, 0.8f)));
            row.addView(tableCell(s.col2, 48, Gravity.END, 12, 500, U.alpha(V.TEXT, 0.8f)));
            row.addView(tableCell(s.col3, 52, Gravity.END, 13, 800, V.TEXT));
            rows.addView(row, lp(U.MATCH, U.WRAP, 0, 2, 0, 2));
            if (first == null) first = row;
            if (s.isSelected && mine == null) mine = row;
        }
        showPanel(dlg, title, spSel != null ? spSel.teamName : null, head, rows, mine != null ? mine : first, 0.62f);
    }

    /** One line of a full list: it lights up under the highlight; the chosen team keeps a soft mark. */
    private LinearLayout panelRow(final boolean marked) {
        final LinearLayout row = U.row(this);
        row.setId(View.generateViewId());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(V.dp(10), V.dp(6), V.dp(10), V.dp(6));
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        final Drawable idle = marked ? V.shape(0x26FFFFFF, 10, V.LINE) : null;
        row.setBackground(idle);
        row.setOnFocusChangeListener((v, has) -> row.setBackground(has
                ? new android.graphics.drawable.LayerDrawable(new Drawable[] {
                        V.shape(0x2EFFFFFF, 10, 0), new EdgeRing(V.dpf(10), 0)})
                : idle));
        return row;
    }

    /** The full calendar or table in the same rounded box as its card on the page. */
    private void showPanel(android.app.Dialog dlg, String title, String chipText, View head, LinearLayout rows, View focus, float width) {
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout panel = U.col(this);
        panel.setPadding(V.dp(18), V.dp(16), V.dp(18), V.dp(16));
        panel.setBackground(V.shape(0xF5111622, 20, V.LINE));

        LinearLayout top = U.row(this);
        TextView t = V.text(this, title, 17, 800, V.TEXT);
        V.ellipsize(t);
        top.addView(t, new LinearLayout.LayoutParams(0, U.WRAP, 1f));
        if (!TextUtils.isEmpty(chipText)) {
            TextView chip = V.caps(this, chipText, 9, V.TEXT);
            chip.setSingleLine(true);
            chip.setPadding(V.dp(10), V.dp(4), V.dp(10), V.dp(4));
            chip.setBackground(V.shape(V.GLASS_STRONG, 10, V.LINE));
            top.addView(chip);
        }
        panel.addView(top, lp(U.MATCH, U.WRAP, 0, 0, 0, 10));
        if (head != null) panel.addView(head, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(rows);
        panel.addView(scroll, new LinearLayout.LayoutParams(U.MATCH,
                rows.getChildCount() > 9 ? (int) (dm.heightPixels * 0.62f) : U.WRAP));

        dlg.setContentView(panel);
        android.view.Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            w.setDimAmount(0.65f);
        }
        dlg.show();
        if (w != null) w.setLayout((int) (dm.widthPixels * width), ViewGroup.LayoutParams.WRAP_CONTENT);
        if (focus != null) focus.post(focus::requestFocus);
    }

    private void chooseMatchApp(SportsHub.Match m) { new AlertDialog.Builder(this).setTitle("Abrir partido con").setItems(new String[]{"Nuvio Live Sports","SportzX"},(d,n)->{if(n==0)SportsHub.open(this,m);else Apps.launchPackage(this,"com.sportzx.live");}).show(); }
    private void openTeamMatch() {
        String teamLow = (spSel != null && !TextUtils.isEmpty(spSel.teamName))
                ? spSel.teamName.toLowerCase(Locale.ROOT) : "real madrid";
        SportsHub.Result sr = sportsData != null ? sportsData : SportsHub.cached();
        if (sr != null) {
            for (SportsHub.Match m : sr.matches) {
                if (m.title != null && m.title.toLowerCase(Locale.ROOT).contains(teamLow)) {
                    chooseMatchApp(m);
                    return;
                }
            }
        }
        Apps.launchPackage(this, U.NUVIO);
    }

    // ================================================================== UI Helpers

    private TextView header(LinearLayout parent, String title) {
        LinearLayout h = U.row(this);
        h.setPadding(V.dp(EDGE), 0, V.dp(EDGE), V.dp(6));
        h.addView(V.text(this, title, 14, 700, V.TEXT));
        TextView sub = V.dim(V.text(this, "", 10.5f, 500, V.TEXT), 0.55f);
        h.addView(sub, lp(U.WRAP, U.WRAP, 12, 0, 0, 0));
        parent.addView(h);
        return sub;
    }

    private LinearLayout makeRow(LinearLayout parent, float spacingDp) {
        HorizontalScrollView hs = new HomeActivity.AnchoredRow(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipChildren(false);
        hs.setClipToPadding(false);
        hs.setFocusable(false);
        LinearLayout r = U.row(this);
        r.setPadding(V.dp(EDGE), V.dp(8), V.dp(EDGE), V.dp(10));
        r.setClipChildren(false);
        r.setClipToPadding(false);
        r.setTag(spacingDp);
        hs.addView(r);
        parent.addView(hs, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        return r;
    }

    private void addToRow(LinearLayout r, View v) {
        float sp = (Float) r.getTag();
        if (v.getId() == View.NO_ID) v.setId(View.generateViewId());
        LinearLayout.LayoutParams p = v.getLayoutParams() instanceof LinearLayout.LayoutParams
                ? (LinearLayout.LayoutParams) v.getLayoutParams()
                : new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
        p.rightMargin = V.dp(sp);
        r.addView(v, p);
    }

    private FrameLayout teamBadge(String url, String teamName, float sizeDp) {
        int px = V.dp(sizeDp);
        FrameLayout box = new FrameLayout(this);
        box.setLayoutParams(new LinearLayout.LayoutParams(px, px));
        box.setBackground(V.shape(0x1EFFFFFF, sizeDp / 2f, 0));
        final TextView fb = V.text(this, SportsHub.initials(teamName), 9.5f, 800, U.alpha(V.TEXT, 0.85f));
        fb.setGravity(Gravity.CENTER);
        box.addView(fb, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        if (!TextUtils.isEmpty(url)) {
            final ImageView iv = V.image(this, ImageView.ScaleType.FIT_CENTER);
            int pad = V.dp(3);
            iv.setPadding(pad, pad, pad, pad);
            box.addView(iv, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            Img.load(this, url, V.dp(48), bm -> {
                if (bm != null) {
                    iv.setImageBitmap(bm);
                    fb.setVisibility(View.GONE);
                }
            });
        }
        return box;
    }

    private TextView tableCell(String text, float wDp, int gravity, float sp, int weight, int color) {
        TextView tv = V.text(this, text == null ? "" : text, sp, weight, color);
        tv.setSingleLine(true);
        tv.setGravity(gravity);
        tv.setLayoutParams(new LinearLayout.LayoutParams(V.dp(wDp), U.WRAP));
        return tv;
    }

    private View focusRing() {
        View ring = new View(this);
        GradientDrawable rg = V.shape(0, 12, 0);
        rg.setStroke(V.dp(2), V.TEXT);
        ring.setBackground(new android.graphics.drawable.InsetDrawable(rg, V.dp(1)));
        ring.setAlpha(0f);
        return ring;
    }

    private View space(float dp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, V.dp(dp)));
        return v;
    }

    private View firstChild(ViewGroup g) {
        return (g != null && g.getChildCount() > 0) ? g.getChildAt(0) : null;
    }

    private View lastChild(ViewGroup g) {
        return (g != null && g.getChildCount() > 0) ? g.getChildAt(g.getChildCount() - 1) : null;
    }

    private static boolean isDescendant(ViewGroup parent, View v) {
        if (parent == null || v == null) return false;
        View cur = v;
        while (cur != null) {
            if (cur == parent) return true;
            cur = cur.getParent() instanceof View ? (View) cur.getParent() : null;
        }
        return false;
    }

    private static LinearLayout.LayoutParams lp(int w, int h, float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(V.dp(l), V.dp(t), V.dp(r), V.dp(b));
        return p;
    }
}
