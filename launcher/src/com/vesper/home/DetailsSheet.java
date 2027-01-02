package com.vesper.home;

import android.app.Activity;
import android.content.Context;
import android.animation.Animator;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Fully navigable Liquid Glass Cinema Explorer Overlay:
 * - Title View: logo/title, clickable Director/Creator pill, runtime/seasons, full synopsis,
 *   Play in Nuvio, Watch Trailer, clickable Top Cast avatars, and clickable More Like This posters.
 * - Person View: Actor/Director headshot, biography, and clickable Known-For Movies & Series filmography.
 * - Full Back history stack walks cleanly back step-by-step through everything you explored.
 */
final class DetailsSheet {
    private static final class NavNode {
        final Nuvio.Item item;       // non-null for title view
        final long personId;         // >0 for person view
        final String personName, personPhoto, personRole;

        NavNode(Nuvio.Item it) {
            this.item = it;
            this.personId = 0;
            this.personName = it == null ? "" : it.title;
            this.personPhoto = null;
            this.personRole = null;
        }

        NavNode(long id, String name, String photo, String role) {
            this.item = null;
            this.personId = id;
            this.personName = name == null ? "" : name;
            this.personPhoto = photo;
            this.personRole = role;
        }

        /** Tag of the poster or cast member that led onwards from this page; Back focuses it again. */
        String returnTag;
        /** Active filmography filter tab on a person page, preserved across Back navigation. */
        String savedFilter;
        /** The film whose picture is up behind a person; null: what the screen under the page has. And whether they were on already. */
        Nuvio.Item over;
        boolean seen;

        boolean isPerson() { return item == null && personId > 0; }
        String label() { return item != null ? (item.title == null ? "" : item.title) : personName; }
    }

    private final Activity act;
    private final FrameLayout host;
    private final Behind behind;
    private final Runnable onDismiss;
    private final FrameLayout overlay;
    /** Under the picture: the theme's own dark, for a film without one. */
    private final View ground;
    /** The picture that was up already, in its very place, until the film's own is there. The same one in memory, not a copy. */
    private final HeroWall pics;
    /** Behind the words, in the film's own dark: the page's shade, more of it on a light picture, and the one under the cast. */
    private final Shade shade, more, low;
    /** The width of a film's text (dp): what {@link Tone#filmShade} keeps dark enough. */
    static final int TEXT_W = 420, TITLE_W = 465;
    private final GlassMenu playerMenu;

    // Expandable full-text reader layer over the page (for long synopses & actor bios)
    private final LinearLayout textOverlay;
    private final TextView textOverlayTitle, textOverlayBody;
    private final LinearLayout textOverlayClose;
    private View textReturnFocus;
    private String fullSynopsis = "", fullBio = "";

    // Focus-trapping state for siblings behind modal
    private final List<ViewGroup> blockedSiblings = new ArrayList<>();
    private final List<Integer> savedFocusability = new ArrayList<>();

    // Title view widgets
    private final FrameLayout titlePage;
    /** What the film is and its buttons; the cast and films like this, which come up from below; and the line that says so. */
    private final LinearLayout upper, lower, eyeRow;
    private final TextView hint;
    private final TextView eyebrow, titleText, metaText, synopsis, closeBtnText, saveBtnText, playBtnText;
    private final LinearLayout creditPill, actionsRow, castRow, simRow, castCol, simCol;
    /** "More from <collection>": its own group at the start of the More Like This strip, with its own heading. */
    private final LinearLayout franchiseCol, franchiseRow, simGroup;
    private final TextView simCaps, simCapsInner, franchiseCaps;
    private final HorizontalScrollView simScroll;
    /** A poster in the strip (and on a person's page) grows this much with focus. */
    static final float POSTER_ZOOM = 1.07f;
    /**
     * How far the strip may draw past its own sides (dp): room for a focused poster's {@link #POSTER_ZOOM}, and less
     * than the gap to Top Cast, so nothing scrolled off the strip's edge shows over the cast. Above and below: more.
     */
    static final int STRIP_SIDE_DP = 4, STRIP_LIFT_DP = 12;
    private final TextView creditPillText;
    private final ImageView logoView;
    private final LinearLayout playBtn, trailerBtn, saveBtn, closeBtn;
    private final Icon saveTick;
    /** The drawing in a button, and the gap to its label. */
    private static final int TICK = 11, TICK_GAP = 7;
    private static final float PILL_ZOOM = 1.04f;

    // Person view widgets
    private final LinearLayout personPage, personTop, personRows;
    private final ImageView personPhoto;
    private final TextView personInit, personEyebrow, personName, personBio, personBackText;
    private final LinearLayout personBackBtn, personFilterRow, personCreditsRow;
    private final HorizontalScrollView personCreditsScroll;
    private final List<Nuvio.Item> personAllCredits = new ArrayList<>();
    private String personFilter = "all";

    private final Deque<NavNode> history = new ArrayDeque<>();
    private NavNode current;
    private String currentTrailer;
    private long currentCreditId;
    private String currentCreditName;
    private int loadToken;
    private boolean open;

    /** What the page opens over (v1.10.2): its picture stays up, and the film's name goes from its place there to its place here. */
    interface Behind {
        HeroWall wall();
        /** The colour of the shade over it. */
        int dark();
        View shade();
        /** Where this film's name is now, its logo or its letters; null: not on the screen. */
        View name(Nuvio.Item it);
    }

    DetailsSheet(Activity a, FrameLayout host, Behind behind, Runnable onDismiss) {
        this.act = a;
        this.host = host;
        this.behind = behind;
        this.onDismiss = onDismiss;

        overlay = new FrameLayout(a) {
            @Override public boolean dispatchKeyEvent(android.view.KeyEvent e) { return unseen(e.getKeyCode()) || super.dispatchKeyEvent(e); }

            @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
                super.onLayout(changed, l, t, r, b);
                place();
            }
        };
        overlay.setClickable(true);
        overlay.setFocusable(false);
        playerMenu = new GlassMenu(a, overlay);

        ground = new View(a);
        pics = new HeroWall(a, true);
        shade = new Shade(a, Shade.FILM);
        more = new Shade(a, Shade.MORE);
        low = new Shade(a, Shade.LOW);
        for (View v : new View[] {ground, pics, shade, more, low}) overlay.addView(v, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        final int side = V.px(V.edge(a)); // as far from the screen's edge as Home

        // ------------------------------------------------------------ TITLE VIEW
        titlePage = new Page(a);
        titlePage.setClipChildren(false);

        upper = whole(false);
        upper.setClipChildren(false);

        // Eyebrow row: FILM / SERIES + clickable Director / Creator pill
        eyeRow = whole(true);
        eyeRow.setGravity(Gravity.CENTER_VERTICAL);
        eyeRow.setClipChildren(false);
        eyebrow = V.caps(a, "", 10, V.accent());
        eyebrow.setShadowLayer(V.dpf(6), 0, V.dpf(1), 0xB3000000);
        eyeRow.addView(eyebrow);

        creditPill = U.row(a);
        creditPill.setGravity(Gravity.CENTER_VERTICAL);
        creditPill.setPadding(V.dp(9), V.dp(3), V.dp(9), V.dp(3));
        creditPill.setFocusable(true);
        creditPill.setFocusableInTouchMode(true);
        final GradientDrawable cpIdle = V.shape(0x18FFFFFF, 11, 0);
        cpIdle.setStroke(Math.max(1, V.dp(0.8f)), 0x3CFFFFFF);
        creditPill.setBackground(cpIdle);
        creditPillText = V.caps(a, "", 9, V.accent());
        creditPill.addView(creditPillText);
        creditPill.setOnFocusChangeListener((v, has) -> {
            if (has) {
                GradientDrawable foc = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[] {0x26FFFFFF, 0x6E0C1018});
                foc.setCornerRadius(V.dpf(11));
                foc.setStroke(V.ringPx(), V.FOCUS);
                creditPill.setBackground(foc);
                creditPillText.setTextColor(V.TEXT);
            } else {
                creditPill.setBackground(cpIdle);
                creditPillText.setTextColor(accent());
            }
            Motion.zoom(creditPill, has ? 1.05f : 1f, V.FOCUS_MS);
        });
        creditPill.setTag(RET + "credit");
        creditPill.setOnClickListener(v -> {
            if (currentCreditId > 0) navigateTo(new NavNode(currentCreditId, currentCreditName, null, Tr.s(R.string.ds_creator_director)));
        });
        creditPill.setVisibility(View.GONE);
        eyeRow.addView(creditPill, lp(U.WRAP, U.WRAP, 8, 0, 0, 0));
        upper.addView(eyeRow);

        logoView = V.image(a, ImageView.ScaleType.FIT_START);
        logoView.setAdjustViewBounds(true);
        logoView.setMaxHeight(V.dp(V.still(LOGO_H)));
        logoView.setMaxWidth(V.dp(V.still(LOGO_W)));
        logoView.setVisibility(View.GONE);
        upper.addView(logoView, lp(U.WRAP, U.WRAP, 0, 12, 0, 8)); // its own empty edge, which was the air here, is cut off (LogoFit)

        titleText = V.text(a, "", V.still(42), 800, V.TEXT);
        titleText.setLetterSpacing(-0.02f);
        titleText.setMaxLines(2);
        titleText.setMaxWidth(V.dp(V.still(TITLE_W)));
        titleText.setEllipsize(TextUtils.TruncateAt.END);
        titleText.setLineSpacing(0, 0.96f);
        titleText.setShadowLayer(V.dpf(10), 0, V.dpf(2), 0xB3000000);
        upper.addView(titleText, lp(U.WRAP, U.WRAP, 0, 5, 0, 0));

        metaText = V.text(a, "", 13, 500, U.alpha(V.TEXT, 0.90f));
        metaText.setShadowLayer(V.dpf(5), 0, V.dpf(1), 0x99000000);
        metaText.setSingleLine(true);
        metaText.setMaxWidth(V.dp(TEXT_W));
        metaText.setEllipsize(TextUtils.TruncateAt.END);
        upper.addView(metaText, lp(U.WRAP, U.WRAP, 0, 8, 0, 0));

        synopsis = V.text(a, "", 12.5f, 400, U.alpha(V.TEXT, TEXT_ALPHA));
        synopsis.setShadowLayer(V.dpf(5), 0, V.dpf(1), 0x99000000);
        synopsis.setMaxLines(FilmPage.LINES); // and no more than fit: Page
        synopsis.setEllipsize(TextUtils.TruncateAt.END);
        synopsis.setLineSpacing(V.dpf(2), 1f);
        synopsis.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE); // its first lines stay as they are when "more" goes in the last
        synopsis.setFocusable(false);
        synopsis.setFocusableInTouchMode(false);
        synopsis.setPadding(V.dp(6), V.dp(3), V.dp(6), V.dp(3));
        synopsis.setOnFocusChangeListener((v, has) -> styleTextFocus(synopsis, has));
        synopsis.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(fullSynopsis)) {
                openFullText(current != null ? current.label() : Tr.s(R.string.ds_synopsis), fullSynopsis, synopsis);
            }
        });
        upper.addView(synopsis, lp(V.dp(TEXT_W + 12), U.WRAP, -6, 5, 0, 0));

        // Action Pills Row
        actionsRow = whole(true);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);
        actionsRow.setClipChildren(false);
        final TextView[] playRef = new TextView[1];
        playBtn = pill(true, Icon.PLAY, Tr.s(R.string.ds_open), playRef, v -> {
            if (current != null && current.item != null) {
                Nuvio.Item ci = current.item;
                if (Nuvio.Resume.useOwnLink(ci.watchNext, ci.positionMs, ci.intentUri)) Nuvio.open(act, ci);
                else Streaming.open(act, ci);
            }
        });
        playBtn.setContentDescription(Tr.s(R.string.ds_open_hold));
        playBtn.setOnLongClickListener(v -> {
            if (current != null && current.item != null) {
                showPlayerChooser(current.item);
                return true;
            }
            return false;
        });
        playBtnText = playRef[0];
        actionsRow.addView(playBtn, new LinearLayout.LayoutParams(U.WRAP, V.dp(34)));

        trailerBtn = pill(false, Icon.TRAILER, Tr.s(R.string.ds_trailer), null, v -> {
            if (!TextUtils.isEmpty(currentTrailer)) Streaming.openTrailer(act, currentTrailer);
        });
        trailerBtn.setVisibility(View.GONE);
        actionsRow.addView(trailerBtn, lp(U.WRAP, V.dp(34), 10, 0, 0, 0));

        final TextView[] saveRef = new TextView[1];
        saveBtn = pill(false, Icon.CHECK, Watchlist.saveLabel(Watchlist.State.NOT_SAVED), saveRef, v -> {
            if (current == null || current.item == null) return;
            final Nuvio.Item it = current.item;
            Watchlist.State s = Watchlist.state(act, it, null);
            if (s == Watchlist.State.SAVING || s == Watchlist.State.REMOVING) return; // the label says so until it's done
            // saved (a title from an add-on list is looked up on TMDB first, for its id and pictures) or removed off
            // the main thread: "Saving…" or "Removing…" until it's written; whatever comes of it (or nothing: another
            // profile is on), the label then shows what the Watchlist holds, for the title on screen by then
            // (showSaveState waits for the end).
            if (s == Watchlist.State.SAVED) Watchlist.remove(act, it, null);
            else Watchlist.add(act, it, r -> {
                if (r == Watchlist.Result.SAVED && open && current != null && current.item == it) star();
            });
            showSaveState(it);
        });
        saveBtnText = saveRef[0];
        saveTick = (Icon) saveBtn.getChildAt(0);
        saveTick.setVisibility(View.GONE);
        saveBtn.setClipChildren(false); // the star's light goes past the tick's place
        // keeps the width of its longest label, so Close beside it doesn't move when "+ Watchlist" turns into the
        // shorter "Saved" behind its tick (1.7.0)
        float widest = 0;
        for (String l : Watchlist.saveLabels()) {
            int tick = l.equals(Watchlist.saveLabel(Watchlist.State.SAVED)) ? V.dp(TICK + TICK_GAP) : 0;
            widest = Math.max(widest, saveBtnText.getPaint().measureText(l) + tick);
        }
        saveBtn.setMinimumWidth((int) Math.ceil(widest) + saveBtn.getPaddingLeft() + saveBtn.getPaddingRight());
        saveBtn.setGravity(Gravity.CENTER);
        actionsRow.addView(saveBtn, lp(U.WRAP, V.dp(34), 10, 0, 0, 0));

        final TextView[] closeRef = new TextView[1];
        closeBtn = pill(false, -1, Tr.s(R.string.close), closeRef, v -> handleBack());
        closeBtnText = closeRef[0];
        actionsRow.addView(closeBtn, lp(U.WRAP, V.dp(34), 10, 0, 0, 0));
        upper.addView(actionsRow, lp(U.WRAP, U.WRAP, 0, 12, 0, 0));
        FrameLayout.LayoutParams up = U.flp(U.WRAP, U.WRAP, Gravity.TOP | Gravity.START);
        up.leftMargin = side;
        titlePage.addView(upper, up);

        // Bottom: Clickable Top Cast (left) + Clickable More Like This (right)
        lower = whole(true);
        lower.setGravity(Gravity.TOP);
        lower.setClipChildren(false);

        castCol = U.col(a);
        castCol.setClipChildren(false);
        castCol.addView(V.caps(a, Tr.s(R.string.ds_top_cast), 9.5f, U.alpha(V.TEXT, 0.65f)));
        castRow = U.row(a);
        castRow.setGravity(Gravity.TOP);
        castRow.setClipChildren(false);
        castCol.addView(castRow, lp(U.WRAP, U.WRAP, -(CAST_W - 4 - CAST_PIC) / 2f, 7, 0, 0)); // the first face under the first letter
        lower.addView(castCol, new LinearLayout.LayoutParams(V.dp(CAST_W * 5 - 12), U.WRAP));

        simCol = U.col(a);
        simCol.setClipChildren(false);
        simCaps = V.caps(a, Tr.s(R.string.ds_more_like_this), 9.5f, U.alpha(V.TEXT, 0.65f));
        simCol.addView(simCaps);
        simScroll = new HorizontalScrollView(a);
        simScroll.setHorizontalScrollBarEnabled(false);
        simScroll.setHorizontalFadingEdgeEnabled(false);
        simScroll.setClipChildren(false);
        simScroll.setClipToPadding(false);
        // No parent clips the strip, so it clips its own sides: with More from in front it scrolls, and films scrolled
        // off its left edge drew over Top Cast (1.6.0 RC on the Chromecast). Room on every side for the focus zoom.
        simScroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                v.setClipBounds(new android.graphics.Rect(-V.dp(STRIP_SIDE_DP), -V.dp(STRIP_LIFT_DP),
                        (r - l) + V.dp(STRIP_SIDE_DP), (b - t) + V.dp(STRIP_LIFT_DP))));
        // One strip, so Left and Right walk from the collection's films straight on to the similar ones.
        LinearLayout strip = U.row(a);
        strip.setGravity(Gravity.TOP);
        strip.setClipChildren(false);
        strip.setPadding(0, 0, side, 0); // it runs on to the screen's edge, and its last one comes away from it
        franchiseCol = U.col(a);
        franchiseCol.setClipChildren(false);
        franchiseCol.setVisibility(View.GONE);
        franchiseCaps = V.caps(a, "", 9.5f, U.alpha(V.TEXT, 0.65f));
        franchiseCaps.setSingleLine(true);
        franchiseCaps.setAllCaps(true); // after setSingleLine, which swaps out the capitals of V.caps
        franchiseCol.addView(franchiseCaps, lp(U.WRAP, U.WRAP, 3, 0, 0, 5));
        franchiseRow = U.row(a);
        franchiseRow.setPadding(V.dp(3), V.dp(4), V.dp(4), V.dp(4));
        franchiseRow.setClipChildren(false);
        // WRAP, not the default MATCH_PARENT: a vertical group sized to its heading would squeeze the posters (1.6.0-beta.1)
        franchiseCol.addView(franchiseRow, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));
        strip.addView(franchiseCol);
        simGroup = U.col(a);
        simGroup.setClipChildren(false);
        simCapsInner = V.caps(a, Tr.s(R.string.ds_more_like_this), 9.5f, U.alpha(V.TEXT, 0.65f));
        simCapsInner.setVisibility(View.GONE);
        simGroup.addView(simCapsInner, lp(U.WRAP, U.WRAP, 3, 0, 0, 5));
        simRow = U.row(a);
        simRow.setPadding(V.dp(3), V.dp(4), V.dp(4), V.dp(4));
        simRow.setClipChildren(false);
        simGroup.addView(simRow, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));
        strip.addView(simGroup);
        simScroll.addView(strip);
        simCol.addView(simScroll, lp(U.MATCH, U.WRAP, -3, 5, 0, 0));
        lower.addView(simCol, lp(0, U.WRAP, 42, 0, 0, 0));
        ((LinearLayout.LayoutParams) simCol.getLayoutParams()).weight = 1f;
        FrameLayout.LayoutParams lo = U.flp(U.MATCH, U.WRAP, Gravity.TOP);
        lo.leftMargin = side;
        titlePage.addView(lower, lo);

        hint = V.text(a, "", 10.5f, 500, U.alpha(V.TEXT, 0.85f)); // as Home says it under its shelf
        hint.setShadowLayer(V.dpf(6), 0, V.dpf(1), 0xB3000000);
        titlePage.addView(hint, U.flp(U.WRAP, U.WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 0, 0, V.px(25)));
        overlay.addView(titlePage, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        // ------------------------------------------------------------ PERSON VIEW (Actor / Director)
        personPage = new LinearLayout(a) {
            @Override protected void onMeasure(int w, int h) {
                super.onMeasure(w, h);
                int room = bioLate ? 0 : getMeasuredHeight() - getPaddingTop() - getPaddingBottom() - personRows.getMeasuredHeight() - V.px(FilmPage.PERSON_GAPS);
                if (fit(personBio, personTop.getMeasuredHeight(), room)) super.onMeasure(w, h);
            }
        };
        personPage.setOrientation(LinearLayout.VERTICAL);
        personPage.setPadding(side, V.px(20), 0, V.px(20)); // its row runs on to the screen's edge
        personPage.setClipChildren(false);
        personPage.setClipToPadding(false);
        personPage.setVisibility(View.GONE);

        personTop = whole(true);
        personTop.setGravity(Gravity.TOP);
        personTop.setClipChildren(false);

        FrameLayout pAv = new FrameLayout(a);
        pAv.setBackground(V.shape(0x1EFFFFFF, 49, 0));
        V.circle(pAv);
        personInit = V.text(a, "", 25, 800, U.alpha(V.TEXT, 0.85f));
        personInit.setGravity(Gravity.CENTER);
        pAv.addView(personInit, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        personPhoto = V.image(a, ImageView.ScaleType.CENTER_CROP);
        pAv.addView(personPhoto, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        View pRing = new View(a);
        GradientDrawable prg = V.shape(0, 49, 0);
        prg.setStroke(V.dp(1.5f), 0x55FFFFFF);
        pRing.setBackground(prg);
        pAv.addView(pRing, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        personTop.addView(pAv, new LinearLayout.LayoutParams(V.dp(98), V.dp(98)));

        LinearLayout pInfo = U.col(a);
        pInfo.setClipChildren(false);
        LinearLayout pHeader = U.row(a);
        pHeader.setGravity(Gravity.CENTER_VERTICAL);
        personEyebrow = V.caps(a, "", 9, V.accent());
        pHeader.addView(personEyebrow, new LinearLayout.LayoutParams(0, U.WRAP, 1f));
        final TextView[] pBackRef = new TextView[1];
        personBackBtn = pill(false, -1, Tr.s(R.string.ds_back), pBackRef, v -> handleBack());
        personBackText = pBackRef[0];
        pHeader.addView(personBackBtn, lp(U.WRAP, V.dp(28), 10, 0, 0, 0));
        pInfo.addView(pHeader, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        personName = V.text(a, "", V.still(42), 800, V.TEXT);
        personName.setSingleLine(true);
        personName.setEllipsize(TextUtils.TruncateAt.END);
        personName.setLetterSpacing(-0.02f);
        personName.setShadowLayer(V.dpf(10), 0, V.dpf(2), 0xB3000000);
        pInfo.addView(personName, lp(U.WRAP, U.WRAP, 0, 3, 0, 0));

        personBio = V.text(a, "", 12.5f, 400, U.alpha(V.TEXT, TEXT_ALPHA));
        personBio.setShadowLayer(V.dpf(5), 0, V.dpf(1), 0x99000000);
        personBio.setMaxLines(FilmPage.LINES);
        personBio.setMinLines(3);
        personBio.setEllipsize(TextUtils.TruncateAt.END);
        personBio.setLineSpacing(V.dpf(2), 1f);
        personBio.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        personBio.setFocusable(false);
        personBio.setFocusableInTouchMode(false);
        personBio.setPadding(V.dp(6), V.dp(3), V.dp(6), V.dp(3));
        personBio.setOnFocusChangeListener((v, has) -> styleTextFocus(personBio, has));
        personBio.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(fullBio)) {
                openFullText(personName.getText().toString(), fullBio, personBio);
            }
        });
        pInfo.addView(personBio, lp(V.dp(TEXT_W + 12), U.WRAP, -6, 2, 0, 0));

        personTop.addView(pInfo, lp(0, U.WRAP, 22, 0, 0, 0));
        ((LinearLayout.LayoutParams) pInfo.getLayoutParams()).weight = 1f;
        ((LinearLayout.LayoutParams) pInfo.getLayoutParams()).rightMargin = side;
        // the room that's left, over, between and under the two halves: as drawn at Normal, and in the same parts at every size
        personPage.addView(new View(a), new LinearLayout.LayoutParams(1, 0, 65f));
        personPage.addView(personTop, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        personPage.addView(new View(a), new LinearLayout.LayoutParams(1, 0, 48f));

        personRows = U.col(a);
        personRows.setClipChildren(false);
        LinearLayout filterHeader = U.row(a);
        filterHeader.setGravity(Gravity.CENTER_VERTICAL);
        filterHeader.setClipChildren(false);
        filterHeader.setMinimumHeight(V.dp(CHIP_H)); // nor when these come
        filterHeader.addView(V.caps(a, Tr.s(R.string.ds_known_for), 9.5f, U.alpha(V.TEXT, 0.65f)));
        personFilterRow = U.row(a);
        personFilterRow.setGravity(Gravity.CENTER_VERTICAL);
        personFilterRow.setClipChildren(false);
        filterHeader.addView(personFilterRow, lp(U.WRAP, U.WRAP, 12, 0, 0, 0));
        personRows.addView(filterHeader, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        personCreditsScroll = new HorizontalScrollView(a) {
            @Override protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) {
                if (getChildCount() == 0) return 0;
                int max = Math.max(0, getChildAt(0).getWidth() - getWidth());
                int target = Math.max(0, Math.min(max, r.left - V.dp(12)));
                return target - getScrollX();
            }
        };
        personCreditsScroll.setFocusable(false); // only its films: without them there's nothing to stand on (1.10.2)
        personCreditsScroll.setSmoothScrollingEnabled(true);
        personCreditsScroll.setHorizontalScrollBarEnabled(false);
        personCreditsScroll.setHorizontalFadingEdgeEnabled(false); // it ended before the panel does: a hard strip after the fade
        personCreditsScroll.setClipChildren(false);
        personCreditsScroll.setClipToPadding(false);
        personCreditsRow = U.row(a);
        personCreditsRow.setGravity(Gravity.TOP); // the posters in line, whether a title has one line or two
        personCreditsRow.setPadding(V.dp(4), V.dp(8), side, V.dp(6));
        personCreditsRow.setClipChildren(false);
        personCreditsScroll.addView(personCreditsRow);
        personCreditsScroll.setMinimumHeight(V.dp(PERSON_H + 6 + 14 + 48)); // before they're there too: a title may have two lines
        personRows.addView(personCreditsScroll, lp(U.MATCH, U.WRAP, -7, 7, 0, 0)); // the first picture under the first letter
        personPage.addView(personRows, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        personPage.addView(new View(a), new LinearLayout.LayoutParams(1, 0, 58f));

        overlay.addView(personPage, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        // ------------------------------------------------------------ FULL-TEXT READER OVERLAY
        textOverlay = U.col(a);
        textOverlay.setPadding(V.px(114), V.px(56), V.px(114), V.px(50));
        textOverlay.setBackgroundColor(0xEB0B0E16);
        textOverlay.setVisibility(View.GONE);
        LinearLayout th = U.row(a);
        th.setGravity(Gravity.CENTER_VERTICAL);
        textOverlayTitle = V.text(a, "", 18, 800, V.TEXT);
        th.addView(textOverlayTitle, new LinearLayout.LayoutParams(0, U.WRAP, 1f));
        textOverlayClose = pill(false, -1, Tr.s(R.string.ds_back), null, v -> closeFullText());
        th.addView(textOverlayClose, lp(U.WRAP, V.dp(30), 12, 0, 0, 0));
        textOverlay.addView(th, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        final ScrollView tsv = new ScrollView(a);
        tsv.setVerticalScrollBarEnabled(true);
        tsv.setFocusable(true);
        tsv.setPadding(V.dp(14), V.dp(12), V.dp(14), V.dp(12));
        final GradientDrawable tsvIdle = V.shape(0x10FFFFFF, 12, 0);
        tsvIdle.setStroke(Math.max(1, V.dp(0.8f)), 0x22FFFFFF);
        tsv.setBackground(tsvIdle);
        tsv.setOnFocusChangeListener((v, has) -> {
            if (has) {
                GradientDrawable tf = V.shape(0x16FFFFFF, 12, 0);
                tf.setStroke(V.ringPx(), V.FOCUS);
                tsv.setBackground(tf);
            } else {
                tsv.setBackground(tsvIdle);
            }
        });
        textOverlayBody = V.text(a, "", 13, 400, U.alpha(V.TEXT, 0.88f));
        textOverlayBody.setLineSpacing(V.dpf(3.5f), 1f);
        tsv.addView(textOverlayBody, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
        textOverlay.addView(tsv, lp(U.MATCH, 0, 0, 14, 0, 0));
        ((LinearLayout.LayoutParams) tsv.getLayoutParams()).weight = 1f;
        overlay.addView(textOverlay, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        V.unclip(titlePage);
        V.unclip(personPage);
    }

    private void styleTextFocus(TextView tv, boolean has) {
        if (has) {
            GradientDrawable bg = V.shape(0x18FFFFFF, 10, 0);
            bg.setStroke(V.ringPx(), V.FOCUS);
            tv.setBackground(bg);
            tv.setTextColor(V.TEXT);
        } else {
            tv.setBackground(null);
            tv.setTextColor(U.alpha(V.TEXT, TEXT_ALPHA));
        }
    }

    /** How white a story is. */
    static final float TEXT_ALPHA = 0.86f;
    /** The most room for a film's logo (dp), and what a face and its name take under the page. */
    static final int LOGO_W = 400, LOGO_H = 66, CAST_W = 82, CAST_PIC = 54, LOW_H = 130;
    /** A poster under a film, and on a person's page. */
    static final int FILM_W = 66, FILM_H = 98, PERSON_W = 80, PERSON_H = 117, CHIP_H = 25;

    /** Makes a synopsis/biography focusable ONLY when it actually overflows its line limit. */
    private void updateExpandableFocus(final TextView tv, final String raw) {
        if (TextUtils.isEmpty(raw) || !tv.hasFocus()) { // you're on it: until it's known to fit
            tv.setFocusable(false);
            tv.setFocusableInTouchMode(false);
        }
        if (!TextUtils.isEmpty(raw)) tv.post(() -> cutOff(tv, raw));
    }

    private void cutOff(TextView tv, String raw) {
        android.text.Layout lay = tv.getLayout();
        boolean said = tv.getText() instanceof android.text.Spanned, truncated; // only sayMore puts a colour in it
        if (said) {
            truncated = true; // looked at again: that it fits now doesn't make it whole
        } else if (lay != null && lay.getLineCount() > 0) {
            truncated = lay.getEllipsisCount(lay.getLineCount() - 1) > 0;
        } else {
            truncated = raw.length() > 210;
        }
        if (truncated && !said && lay != null) sayMore(tv, lay);
        tv.setFocusable(truncated);
        tv.setFocusableInTouchMode(truncated);
        if (!truncated && tv.hasFocus()) {
            styleTextFocus(tv, false);
        }
    }

    /** The film's words are up: a story that comes later takes the lines kept for it, and nothing moves. 0: as many as it needs. */
    private int keeps;

    private void keep(int lines) {
        keeps = lines;
        synopsis.setMinLines(lines);
        synopsis.requestLayout();
    }

    /**
     * As many lines of a story as there's {@code room} for, with all it stands between {@code words} high (1.10.2). True: that's not
     * as many as before, so it's measured again, and looked at again for its "more".
     */
    private boolean fit(TextView story, int words, int room) {
        int line = story.getLineHeight(), rest = words - story.getMeasuredHeight() + story.getPaddingTop() + story.getPaddingBottom();
        int lines = FilmPage.lines(rest, line, room);
        if (story == synopsis && keeps > 0 && (lines = Math.min(lines, keeps)) != synopsis.getMinLines()) synopsis.setMinLines(lines); // only then: it asks for another round
        if (lines == story.getMaxLines()) return false;
        String whole = story == synopsis ? fullSynopsis : fullBio;
        story.setMaxLines(lines);
        if (TextUtils.isEmpty(whole)) return true;
        if (story.getText() instanceof android.text.Spanned) story.setText(flat(whole)); // it was cut off for the room before
        story.post(() -> { if (whole.equals(story == synopsis ? fullSynopsis : fullBio)) cutOff(story, whole); });
        return true;
    }

    /** A story in one piece: with paragraphs its three lines were half empty, and "more" could land on one that isn't shown. The whole of it keeps them. */
    static String flat(String story) { return story.trim().replaceAll("\\s*[\\r\\n]\\s*", " "); }

    /** In the page's colour, whichever that is by then. */
    private final class Accent extends android.text.style.CharacterStyle {
        @Override public void updateDrawState(android.text.TextPaint p) { p.setColor(accent()); }
    }

    /** A text that's cut off ends in "… more": OK on it opens the whole. */
    private void sayMore(TextView tv, android.text.Layout lay) {
        String text = tv.getText().toString(), more = "\u2026 " + Tr.s(R.string.ds_more);
        int from = lay.getLineStart(lay.getLineCount() - 1);
        float room = tv.getWidth() - tv.getPaddingLeft() - tv.getPaddingRight() - tv.getPaint().measureText(more) - V.dp(2);
        int n = room <= 0 ? 0 : tv.getPaint().breakText(text, from, text.length(), true, room, null);
        android.text.SpannableString s = new android.text.SpannableString(whole(text, from, from + n) + more);
        s.setSpan(new Accent(), s.length() - more.length() + 2, s.length(), 0);
        tv.setText(s);
    }

    /**
     * {@code text} up to {@code end}, without half a word or a loose comma at its end. No further back than {@code from}, where
     * its last line starts: one long word there is cut in two. Japanese has no spaces to look for, so that ends anywhere.
     */
    static String whole(String text, int from, int end) {
        if (end >= text.length()) return text;
        int at = end;
        while (at > from && !Character.isWhitespace(text.charAt(at)) && !Character.isWhitespace(text.charAt(at - 1)) && !Cover.spaceless(text.codePointBefore(at))) at--;
        while (at < end && follows(text.codePointAt(at))) at += Character.charCount(text.codePointAt(at));
        if (at == from) at = end; // one long word
        for (int c; at > 0 && !Character.isLetterOrDigit(c = text.codePointBefore(at)) && !follows(c) && ")\"\u201d\u00bb!?".indexOf(c) < 0; ) at -= Character.charCount(c);
        return text.substring(0, at);
    }

    /** A mark that belongs to the sign before it: \u304b with its \u3099 is another sign, and so is \u30ab with its \u30fc. */
    private static boolean follows(int c) {
        int t = Character.getType(c);
        return t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK || t == Character.ENCLOSING_MARK || t == Character.MODIFIER_LETTER;
    }

    private void openFullText(String heading, String body, View returnTo) {
        textReturnFocus = returnTo;
        textOverlayTitle.setText(heading == null ? "" : heading);
        textOverlayBody.setText(body == null ? "" : body);
        titlePage.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        personPage.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        titlePage.setAlpha(0f); // words shining through words
        personPage.setAlpha(0f);
        textOverlay.setVisibility(View.VISIBLE);
        textOverlay.bringToFront();
        Motion.open(textOverlay, null, 1f, 170, 0);
        textOverlayClose.post(textOverlayClose::requestFocus);
    }

    private void closeFullText() {
        if (textOverlay.getVisibility() != View.VISIBLE) return;
        textOverlay.setVisibility(View.GONE);
        titlePage.setAlpha(1f);
        personPage.setAlpha(1f);
        titlePage.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        personPage.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (textReturnFocus != null) {
            final View rf = textReturnFocus;
            textReturnFocus = null;
            rf.post(rf::requestFocus);
        }
    }

    boolean isOpen() { return open; }

    void show(Nuvio.Item item) { show(item, false); }

    /** {@code fromSearch}: Search was over Home, so Home isn't seen going: the page's picture is there at once. */
    void show(Nuvio.Item item, boolean fromSearch) {
        if (item != null) openWith(new NavNode(item), fromSearch);
    }

    void showPerson(long personId, String name, String photoUrl, String role) {
        if (personId <= 0) return;
        openWith(new NavNode(personId, name, photoUrl, role), true);
    }

    /** True when the last close was Back (remote or the Back pill), not playing a title or pressing Home. */
    private boolean closedByBack;
    boolean closedByBack() { return closedByBack; }

    private void openWith(NavNode node, boolean atOnce) {
        history.clear();
        closedByBack = false;
        playerMenu.dismissImmediate(false); // "Open with…" of the film before: another one was tapped on your phone (1.9.2)
        textReturnFocus = null;
        closeFullText();
        turning = null;
        final boolean arrives = !open;
        if (arrives) {
            open = true;
            pictured = null; // a person's page says itself what's up behind it
            // Trap D-pad focus inside modal by blocking focus on all sibling views behind overlay
            blockedSiblings.clear();
            savedFocusability.clear();
            for (int i = 0; i < host.getChildCount(); i++) {
                View ch = host.getChildAt(i);
                if (ch != overlay && ch instanceof ViewGroup) {
                    ViewGroup vg = (ViewGroup) ch;
                    blockedSiblings.add(vg);
                    savedFocusability.add(vg.getDescendantFocusability());
                    vg.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                }
            }
            if (overlay.getParent() == null) host.addView(overlay, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            overlay.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS); // it was still going, perhaps
            overlay.bringToFront();
            Motion.lists(overlay);
            begin(node, atOnce);
        }
        bindNode(node, arrives);
    }

    // ------------------------------------------------------------------ coming and going (v1.10.2)

    /** Something on its way from 0 to 1 or back: from where it is, also when it was still going the other way. */
    private final class Way {
        float at, to;
        private int turn;
        private Animator run;

        void go(final float to, int ms, final Runnable there) {
            final int mine = ++turn;
            if (run != null) run.cancel();
            this.to = to;
            final float from = at;
            run = Motion.run(act, Math.max(1, Math.round(ms * Math.abs(to - from))), t -> {
                if (mine != turn) return;
                at = from + (to - from) * t;
                place();
                if (t < 1f) return;
                turn++;
                if (there != null) there.run();
            });
        }

        /** There at once. */
        void is(float v) {
            turn++;
            if (run != null) run.cancel();
            at = to = v;
        }
    }

    /** The page itself, its words, its lower half (also: a person is on), a person, and how much more shade a light picture needs. */
    private final Way page = new Way(), words = new Way(), half = new Way(), person = new Way(), light = new Way();
    /** The film's name where the page came from, on its way with the page; null: it comes with the other words. */
    private View nameThere;
    /** And that name as it stands there, also back on the film from another page: then it no longer moves. */
    private View itsName;
    /** No picture was up, or none is: the dark under it fades with the page. */
    private boolean floor;
    /** From Search: what was under that isn't this film's, so its own picture comes first, on plain dark. */
    private boolean blank;
    /** It came from the screen under it, not from Search: a film that's up there brings its name along. */
    private boolean overHome;

    private void begin(NavNode node, boolean atOnce) {
        overHome = !atOnce;
        if (page.at == 0f) { // and not still on its way out: then it only turns round
            HeroWall was = behind.wall();
            blank = atOnce && !node.isPerson();
            floor = blank || was == null || was.current() == null;
            pics.release();
            pics.setDriftOff(Motion.reduced(act));
            half.is(node.isPerson() ? 1f : 0f); // as dark as it gets, from the start
            person.is(node.isPerson() ? 1f : 0f);
            light.is(0f);
            dark(blank ? V.BG : behind.dark(), 0);
            if (!floor) {
                pics.goOn(was);
                shadeFor(was.current());
            }
        }
        overlay.post(() -> { if (open) page.go(1f, atOnce ? FilmPage.OVER_MS : FilmPage.IN_MS, null); });
    }

    /** What the screen under it has of this film: only of the one it came with, never of one you went on to from there. */
    private void under(NavNode node, boolean arrives) {
        if (nameThere != null) nameThere.setAlpha(1f);
        itsName = overHome && history.isEmpty() && !node.isPerson() ? behind.name(node.item) : null;
        nameThere = arrives ? itsName : null; // back on it: its name waits for its picture, as the other words do
    }

    /** OK while the buttons aren't there yet, or hardly: nobody sees what it would press. */
    private boolean unseen(int code) {
        return open && (turning != null || FilmPage.word(words.at, 3) < 0.5f) && (code == android.view.KeyEvent.KEYCODE_DPAD_CENTER || code == android.view.KeyEvent.KEYCODE_ENTER
                || code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER || code == android.view.KeyEvent.KEYCODE_BUTTON_A);
    }

    /** Reduced motion was switched on or off while it's up. */
    void still(boolean on) { pics.setDriftOff(on); }

    /** As warm as the screen under it in the evening, also while it's up. */
    void tone(float t) { if (open) pics.setTone(t); }

    /** Everything where it belongs now. */
    private void place() {
        if (overlay.getWidth() == 0) return;
        float cover = FilmPage.cover(page.at), up = FilmPage.ease(half.at);
        boolean there = page.at >= 1f;
        ground.setAlpha(there ? 1f : blank || floor ? cover : 0f);
        pics.setAlpha(cover);
        closer(pics, FilmPage.closer(page.at));
        HeroWall was = behind.wall();
        if (was != null) closer(was, there ? 1f : FilmPage.closer(page.at)); // the same picture under it: one picture, not two
        rests(there);
        shade.setAlpha(FilmPage.shade(cover));
        more.setAlpha(light.at * cover);
        more.setPivotX(0f);
        more.setScaleX(FilmPage.wider(V.scale / V.base, person.at));
        low.setAlpha(up * cover);

        View[] said = {eyeRow, metaText, synopsis, actionsRow};
        float[] seen = new float[said.length];
        for (int i = 0; i < said.length; i++) {
            seen[i] = Math.min(FilmPage.word(words.at, i), open ? 1f : FilmPage.leaving(page.at, i));
            said[i].setAlpha(seen[i]);
        }
        lower.setAlpha(seen[3] * FilmPage.lower(half.at));
        lower.setTranslationY(Math.max(V.px(35), upAt - downAt) * (1f - up)); // as far as the words, so they never cross
        hint.setAlpha(seen[3] * FilmPage.hint(half.at));
        upper.setTranslationY((upAt - downAt) * (1f - up));
        personTop.setAlpha(seen[0]);
        personRows.setAlpha(seen[2]);
        fly(seen[0]);
        if (words.to == 0f && open && turning == null && pictureIn && factsIn && nameIn && page.at >= FilmPage.WORDS_FROM) say();
    }

    /** The page is there: the picture under it, which nobody sees, needn't be drawn, nor drift on. */
    private void rests(boolean yes) {
        HeroWall was = behind.wall();
        View its = behind.shade();
        if (its != null) its.setVisibility(yes ? View.INVISIBLE : View.VISIBLE);
        if (was != null) was.under(yes);
    }

    private static void closer(View v, float by) {
        v.setPivotX(v.getWidth() * FilmPage.FROM_X);
        v.setPivotY(v.getHeight() * FilmPage.FROM_Y);
        v.setScaleX(by);
        v.setScaleY(by);
    }

    /** The name on its way from there to here; without a place there it's one of the words. */
    private void fly(float seen) {
        View here = logoView.getVisibility() == View.VISIBLE ? logoView : titleText;
        boolean flies = nameThere != null && nameThere.isAttachedToWindow() && nameThere.getHeight() > 0 && here.getHeight() > 0
                && nameThere instanceof TextView == (here == titleText);
        float way = flies ? FilmPage.name(page.at) : 1f, by = 1f, x = 0f, y = 0f;
        if (way < 1f) {
            by = here == titleText ? ((TextView) nameThere).getTextSize() / titleText.getTextSize() : nameThere.getHeight() / (float) here.getHeight();
            int[] from = new int[2], page = new int[2];
            nameThere.getLocationInWindow(from);
            overlay.getLocationInWindow(page);
            x = from[0] - page[0] - upper.getLeft() - here.getLeft();
            y = from[1] - page[1] - upper.getTop() - upper.getTranslationY() - here.getTop();
            if (here == titleText) y += nameThere.getBaseline() - titleText.getBaseline() * by; // on the same line
        }
        here.setPivotX(0f);
        here.setPivotY(0f);
        here.setTranslationX(x * (1f - way));
        here.setTranslationY(y * (1f - way));
        here.setScaleX(by + (1f - by) * way);
        here.setScaleY(by + (1f - by) * way);
        here.setAlpha(flies && turning == null ? 1f : seen);
        if (nameThere != null) nameThere.setAlpha(flies && page.at > 0f && page.at < 1f ? 0f : 1f);
    }

    /** The film's picture is up, its story known, and its logo there (or it has none): what the words wait for. */
    private boolean pictureIn, factsIn, nameIn;
    /** Its picture is on its way in, or there; or another film's is on its way out. */
    private boolean art;
    /** When another film's picture is gone: no words before that. */
    private long goneAt;

    /** It took too long: the words come without it, on plain dark. Another film's picture is gone first. */
    private final Runnable late = () -> {
        if (open && !art) {
            art = true;
            plain();
        }
        say();
    };

    private void say() {
        U.MAIN.removeCallbacks(late);
        if (!open) return;
        long going = goneAt - SystemClock.uptimeMillis();
        if (going > 0) U.MAIN.postDelayed(late, going);
        else words.go(1f, FilmPage.WORDS_MS, null);
        if (!current.isPerson() && TextUtils.isEmpty(fullSynopsis) && !factsIn) keep(3);
    }

    /** Another film or person: its words wait for their turn. */
    private void hush(boolean picture, boolean facts) {
        if (behind.wall() != null) pics.setTone(behind.wall().tone()); // as warm as Home is in the evening, also without a picture there
        words.is(0f);
        art = pictureIn = nameIn = picture;
        factsIn = facts;
        U.MAIN.removeCallbacks(late);
        U.MAIN.postDelayed(late, FilmPage.WORDS_LATEST_MS); // with Reduced motion too: waiting isn't moving
        place();
    }

    private void factsIn() {
        factsIn = true;
        nameToo();
        place();
    }

    /** All there but its logo, or but TMDB's story while it has one already: that gets a moment more, no longer. */
    private void nameToo() {
        final int token = loadToken;
        if (pictureIn && !factsIn && !current.isPerson() && !TextUtils.isEmpty(fullSynopsis)) U.MAIN.postDelayed(() -> { if (token == loadToken && !factsIn) factsIn(); }, FilmPage.NAME_WAIT_MS);
        if (pictureIn && factsIn && !nameIn) U.MAIN.postDelayed(() -> nameIn(token), FilmPage.NAME_WAIT_MS);
    }

    /** Its logo is there, or it has none: its name comes once, not in letters first and then as the logo. */
    private void nameIn(int token) {
        if (token != loadToken || nameIn) return;
        nameIn = true;
        place();
    }

    /** The words, and under them the cast and films like this. */
    private final class Page extends FrameLayout {
        Page(Activity a) { super(a); }

        @Override protected void onMeasure(int w, int h) {
            super.onMeasure(w, h);
            int low = Math.max(lower.getMeasuredHeight(), V.dp(LOW_H)); // also before there's anything in it: the story keeps its lines when that comes
            if (fit(synopsis, upper.getMeasuredHeight(), FilmPage.room(low, getMeasuredHeight(), V.pxf(1f)))) super.onMeasure(w, h);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            int[] at = FilmPage.rows(upper.getHeight(), lower.getHeight(), b - t, V.pxf(1f));
            upAt = at[0];
            downAt = at[1];
            // laid out as they are with the lower half up, one under the other: that's how the remote finds its way
            upper.offsetTopAndBottom(at[1] - upper.getTop());
            lower.offsetTopAndBottom(at[2] - lower.getTop());
        }

        @Override public void requestChildFocus(View child, View focused) {
            super.requestChildFocus(child, focused);
            if (child == lower) stays = false;
            if (child == lower || child == upper && !stays) halfUp(child == lower);
        }
    }

    private int upAt, downAt;
    /** Back on a page whose poster or face you had picked: the lower half stays up until the highlight is there again. */
    private boolean stays;

    private void halfUp(boolean up) {
        if (half.to != (up ? 1f : 0f)) half.go(up ? 1f : 0f, up ? FilmPage.DOWN_MS : FilmPage.UP_MS, null);
    }

    /**
     * The Save button as the Watchlist is: "Saving…" or "Removing…" while that's under way on this profile (it says
     * "Saved" only once it's written), then saved or not. A change under way when the title is shown tells the label
     * its end.
     */
    private void showSaveState(Nuvio.Item it) {
        if (saveBtnText == null || it == null) return;
        Watchlist.State s = Watchlist.state(act, it, r -> showSavedState());
        saveBtnText.setText(Watchlist.saveLabel(s));
        saveTick.setVisibility(s == Watchlist.State.SAVED ? View.VISIBLE : View.GONE);
        if (s != Watchlist.State.SAVED) noStar();
    }

    /** It's written down: a star where the tick comes, for a second. */
    private Animator starring;

    private void star() {
        noStar();
        final int colour = accent();
        starring = Motion.run(act, Light.SAVED_MS, t -> {
            float[] at = Light.saved(t * Light.SAVED_MS);
            saveTick.setSaved(t < 1f ? at : null, colour);
            saveBtnText.setAlpha(at[2]);
            if (starring != null && (t < 0.25f || t == 1f) && saveBtn.isFocused()) { // pressed: it gives way a little
                saveBtn.setScaleX(PILL_ZOOM * at[4]);
                saveBtn.setScaleY(PILL_ZOOM * at[4]);
            }
        });
    }

    /** Another title, or it's gone again: as it is, at once. */
    private void noStar() {
        if (starring != null) starring.cancel(); // and its end tidies up
        starring = null;
    }

    /** The label for the title on screen now (a save ended; the sheet may show another title by then, or be shut). */
    private void showSavedState() {
        if (open && current != null && !current.isPerson() && current.item != null) showSaveState(current.item);
    }

    private void navigateTo(NavNode next) {
        if (current != null) {
            View f = act.getCurrentFocus();
            current.returnTag = f != null && f.getTag() instanceof String && ((String) f.getTag()).startsWith(RET)
                    ? (String) f.getTag() : null;
            if (current.isPerson()) current.savedFilter = personFilter;
            history.push(current);
        }
        turnTo(next);
    }

    /** Where the page is going while the words of the one before still go. */
    private NavNode turning;

    /** On to another film or person, or back: the words that are up go first, so they aren't gone from one moment to the next. */
    private void turnTo(NavNode next) {
        turning = next;
        U.MAIN.removeCallbacks(late);
        words.go(0f, FilmPage.WORDS_OUT_MS, this::turned);
    }

    private void turned() {
        NavNode next = turning;
        turning = null;
        if (open && next != null) bindNode(next, false);
    }

    private static final String RET = "ret:";

    /** The bottom rows are the last thing on the page: Down stays put instead of jumping sideways to the other row. */
    private static final View.OnKeyListener STAY_ON_DOWN = (v, code, ev) -> code == android.view.KeyEvent.KEYCODE_DPAD_DOWN;

    /** Back from a title or person opened here: focus the poster or portrait that was picked, once it is drawn. */
    private boolean restoreReturnFocus(ViewGroup... rows) {
        if (current == null || current.returnTag == null) return false;
        for (ViewGroup row : rows) {
            final View v = row.findViewWithTag(current.returnTag);
            if (v != null && v.isFocusable()) {
                current.returnTag = null;
                v.post(v::requestFocus);
                return true;
            }
        }
        return false;
    }

    boolean handleBack() {
        if (!open) return false;
        if (turning != null) turned(); // pressed again before the words were gone: that one is there, and this is its Back
        if (playerMenu != null && playerMenu.handleBack()) return true;
        if (textOverlay.getVisibility() == View.VISIBLE) {
            closeFullText();
            return true;
        }
        if (!history.isEmpty()) {
            turnTo(history.pop());
            return true;
        }
        closedByBack = true;
        dismiss();
        return true;
    }

    void dismiss() {
        if (!open) return;
        shut();
        // The remote is Home's again at once; the page goes over it.
        overlay.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        U.MAIN.post(() -> { if (!open && onDismiss != null) onDismiss.run(); });
        rests(false);
        HeroWall was = behind.wall();
        if (was != null && was.current() == pics.current()) was.goOn(pics); // where its slow drift is by now
        blank = false;
        floor = !pics.hasImage();
        if (nameThere != null) nameThere.setAlpha(1f);
        boolean away = nameThere == null && words.at == 0f; // its name wasn't up yet: Home's own is, under the page
        nameThere = away || current == null || current.isPerson() ? null : behind.name(current.item);
        page.go(0f, FilmPage.OUT_MS, () -> U.MAIN.post(() -> {
            if (open) return;
            host.removeView(overlay);
            letGo();
        }));
    }

    /** The screen under it is made anew: gone at once, with what it had put to rest there back. Before that one lets go of its picture. */
    void leave() {
        if (open) shut();
        shadeTurn++;
        for (Way w : new Way[] {page, words, half, person, light}) w.is(0f);
        rests(false);
        if (behind.wall() != null) closer(behind.wall(), 1f);
        if (nameThere != null) nameThere.setAlpha(1f);
        host.removeView(overlay);
        letGo();
    }

    /**
     * Its screen is gone for good, with this page still open (Home pressed on a film of a streaming page): the time it
     * would be done no longer comes every minute, which kept that screen and its pictures in memory (1.10.2, Codex).
     * Only what is its own: a film you meanwhile asked for on another screen still opens.
     */
    void gone() {
        open = false;
        loadToken++;
        U.MAIN.removeCallbacks(showFacts);
        U.MAIN.removeCallbacks(late);
        Img.cancel(this);
    }

    /** Nothing it was waiting for comes any more, and the screen under it has the remote. */
    private void shut() {
        open = false;
        turning = null;
        noStar();
        loadToken++;
        Streaming.dropOpening();
        U.MAIN.removeCallbacks(showFacts);
        Img.cancel(this); // pictures still on their way for this title
        U.MAIN.removeCallbacks(late);
        if (playerMenu != null) playerMenu.dismiss(false);
        closeFullText();
        for (int i = 0; i < blockedSiblings.size(); i++) {
            blockedSiblings.get(i).setDescendantFocusability(savedFocusability.get(i));
        }
        blockedSiblings.clear();
        savedFocusability.clear();
    }

    /** A row (or a column) that fades as it is: faded as one picture, Android cuts off what stands outside it, like the ring of its first button. */
    private LinearLayout whole(boolean row) {
        LinearLayout l = new LinearLayout(act) {
            @Override public boolean hasOverlappingRendering() { return false; }
        };
        l.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if (row) l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private String backLabel() {
        if (history.isEmpty()) return Tr.s(R.string.close);
        NavNode prev = history.peek();
        return backTo(prev.label(), prev.item != null ? prev.item.year : null, current != null ? current.label() : null);
    }

    /**
     * "‹ Back to <previous>", cut to 18 characters. A previous title with the same name as the one on screen (a
     * remake under More like this) gets its year, so the button doesn't read "Back to" the page you're on.
     */
    static String backTo(String prev, String prevYear, String now) {
        if (prev == null) prev = "";
        boolean same = now != null && prev.trim().equalsIgnoreCase(now.trim());
        if (prev.length() > 18) prev = prev.substring(0, 17) + "\u2026";
        if (same && prevYear != null && !prevYear.isEmpty()) prev += " (" + prevYear + ")";
        return Tr.s(R.string.ds_back_to, prev);
    }

    private void bindNode(NavNode node, boolean arrives) {
        Streaming.dropOpening(); // the one before, if it was still being looked up (1.9.2)
        current = node;
        under(node, arrives);
        unanswered = null; // a person's page asks for itself
        noStar();
        facts = null; // the line's clock stops with the title it was about
        person.go(node.isPerson() ? 1f : 0f, FilmPage.DOWN_MS, null);
        if (node.isPerson()) { // over the picture that's up: the film you came from
            boolean again = node.seen && pictured != node.over; // back from a film of theirs: that one's picture is up
            if (!node.seen) node.over = pictured;
            node.seen = true;
            hush(!again, false); // with their story: nothing moves when it comes
            nameIn = true;
            halfUp(true);
            titlePage.setVisibility(View.GONE);
            personPage.setVisibility(View.VISIBLE);
            bindPerson(node);
            if (again) behindPerson(node.over);
        } else {
            hush(false, false);
            stays = node.returnTag != null && !node.returnTag.equals(RET + "credit");
            halfUp(stays);
            personPage.setVisibility(View.GONE);
            titlePage.setVisibility(View.VISIBLE);
            bindTitle(node.item);
        }
    }

    /** The picture a person's page had: of the film you came to them from, or what the screen under it has. */
    private void behindPerson(Nuvio.Item film) {
        pictured = film;
        HeroWall was = behind.wall();
        if (film != null) film(addresses(film), 0, loadToken);
        else if (was != null && was.current() != null) filmArt(was.current(), loadToken);
        else noArt(loadToken);
    }

    /** The film's logo in place of its name. A black one can't be read on the dark behind it: then the name stays, as in Ambient (1.9.2). */
    private void loadLogo(final String url, final int token) {
        LogoFit.name(act, url, V.dp(V.still(LOGO_W)), V.dp(V.still(LOGO_H)), false, Img.Lane.HERO, this, null, bm -> {
            if (token != loadToken) return;
            final Nuvio.Item it = current.item;
            if (bm == null && words.to == 0f && LogoFit.other(url) && it != null && FilmPictures.known(it)) { // another one, when TMDB has it
                LogoFit.ask(act, it, l -> {
                    if (l != null) it.logo = l;
                    if (token != loadToken || !open) return;
                    if (l != null) loadLogo(l, token);
                    else nameIn(token);
                });
                return;
            }
            if (bm != null && words.to == 0f) { // with the words up already its name stays: nothing moves
                logoView.setImageBitmap(bm);
                logoView.setVisibility(View.VISIBLE);
                titleText.setVisibility(View.GONE);
            }
            nameIn(token);
        });
    }

    /** The film's picture is here: the one that's up already, or it comes over it. */
    private void filmArt(Bitmap bm, final int token) {
        boolean up = bm == pics.current();
        art = true;
        if (!up) {
            HeroWall was = behind.wall();
            boolean its = itsName != null && was != null && was.current() != null && was.current() == pics.current();
            int ms = Motion.reduced(act) ? 1 : 0; // 0: the usual cross-fade
            if (its) pics.same(bm, ms);
            else pics.show(bm, ms);
            shadeFor(bm);
        }
        U.MAIN.postDelayed(() -> pictureIn(token), up ? 0 : Motion.ms(act, FilmPage.PICTURE_FIRST_MS));
    }

    /** It has none. */
    private void noArt(int token) {
        art = true;
        plain();
        pictureIn(token);
    }

    /** The page is plain dark, or keeps what stood in for the film's picture where it came from. */
    private void plain() {
        HeroWall was = behind.wall();
        if (itsName != null && was != null && was.current() == pics.current()) return;
        if (pics.current() != null) goneAt = SystemClock.uptimeMillis() + Motion.ms(act, 400);
        floor = true; // or what's under the page shines through until it's there
        pics.none(Motion.reduced(act) ? 1 : 400);
        shadeTurn++;
        light.go(0f, 400, null);
        dark(V.BG, 400);
        tinted(null);
    }

    private void pictureIn(int token) {
        if (token != loadToken) return;
        pictureIn = true;
        nameToo();
        place();
    }

    private int shadeTurn;
    /** The picture's own colour, for the small words; null: the theme's, or Home's. */
    private Integer tint;

    private int accent() { return tint != null ? tint : V.accent(); }

    private void dark(int c, int ms) {
        for (Shade s : new Shade[] {shade, more, low}) s.dark(c, Motion.ms(act, ms));
        ground.setBackgroundColor(c);
    }

    /** The shade takes the picture's own dark, and gets as much more as its light parts need; the small words take its colour. */
    private void shadeFor(final Bitmap bm) {
        final int turn = ++shadeTurn;
        final boolean colours = U.prefs(act).getBoolean("art_colours", true);
        U.ART.execute(() -> {
            final int[] some = HomeActivity.sample(bm);
            final float need = Tone.film(some, Tone.SAMPLE_W, Tone.SAMPLE_H, V.scale / V.base);
            final float[] own = colours ? Tone.ownDark(some, Tone.SAMPLE_W, Tone.SAMPLE_H) : null;
            final Integer c = colours ? ArtColor.extract(bm) : null;
            U.MAIN.post(() -> {
                if (turn != shadeTurn || !open) return;
                dark(Tone.asDark(own, V.BG), 700);
                light.go(need, 400, null);
                tinted(c == null ? null : ArtColor.asAccent(c));
            });
        });
    }

    private void tinted(Integer colour) {
        tint = colour;
        for (TextView t : new TextView[] {eyebrow, creditPillText, personEyebrow}) if (t != creditPillText || !creditPill.hasFocus()) t.setTextColor(accent());
        for (int i = 0; i < castRow.getChildCount(); i++) { // whoever has the highlight, too: they had the picture's before
            ViewGroup c = (ViewGroup) castRow.getChildAt(i);
            if (c.hasFocus()) ((TextView) c.getChildAt(1)).setTextColor(accent());
        }
        for (int i = 0; i < personFilterRow.getChildCount(); i++) {
            TextView chip = (TextView) personFilterRow.getChildAt(i);
            styleFilterChip(chip, personFilter.equals(chip.getTag()), chip.hasFocus());
        }
        synopsis.invalidate(); // their "more" is written in it
        personBio.invalidate();
    }

    /**
     * Its large pictures go out of memory: the page is closed and gone, or Home hands back its own behind a player. Still open
     * then, only the film's picture goes: its logo is small and keeps the text in its place, and what's on its way may come,
     * as nobody would ask for the actors and the posters again.
     */
    void letGo() {
        pics.release();
        if (open) return;
        logoView.setImageDrawable(null);
        if (nameThere != null) nameThere.setAlpha(1f); // it was still on its way back: Home's own is there when you are
        nameThere = itsName = null;
        tint = null;
    }

    /** Home has its pictures again: so has the page that was left open, also behind a person. */
    void picturesBack() {
        if (!open || pics.hasImage()) return;
        if (pictured != null) pictures(pictured, loadToken);
        else if (current != null && current.isPerson() && behind.wall() != null && behind.wall().current() != null) behindPerson(null); // Home's, once that has it again
    }

    /** Home has a picture up, however late: a person's page left open over it has that one behind it. A film's page asks for its own. */
    void homeShows() {
        if (pictured == null) picturesBack();
    }

    /** The last film the page was about. */
    private Nuvio.Item pictured;

    // ---------------------------------------------------------------- TITLE VIEW

    /** The line until the rest is known, and without internet: what was saved with the title. */
    static String known(Nuvio.Item it, String genres) {
        StringBuilder s = new StringBuilder();
        for (String part : new String[] {it.year, it.rating, genres})
            if (part != null && !part.isEmpty()) s.append(s.length() > 0 ? "  \u00b7  " : "").append(part);
        return s.toString();
    }

    /** Asks for the film's picture, and for its logo if that isn't up. */
    private void pictures(Nuvio.Item it, final int token) {
        film(addresses(it), 0, token);
        if (current.item == it && logoView.getDrawable() == null && !TextUtils.isEmpty(it.logo)) loadLogo(it.logo, token);
    }

    /** The one you chose (1.10.1), then without text, as in the Spotlight (1.9.3), then its own: the first that loads. */
    private String[] addresses(Nuvio.Item it) {
        final String art = it.art();
        return new String[] {OtherPicture.of(act, it), FilmPictures.clean(it, art), TextUtils.isEmpty(art) ? null : art};
    }

    private void film(final String[] pictures, final int at, final int token) {
        if (token != loadToken) return;
        if (at >= pictures.length) {
            noArt(token);
            return;
        }
        if (pictures[at] == null) {
            film(pictures, at + 1, token);
            return;
        }
        // in the very size Home asks for (1.10.1): it's shown as large, and a film Home shows is there already
        Img.load(act, Img.sized(pictures[at], HomeActivity.tmdbWallSize()), HomeActivity.WALL_W, Img.Lane.HERO, this, null, bm -> {
            if (bm == null) film(pictures, at + 1, token);
            else if (token == loadToken) filmArt(bm, token);
        });
    }

    private void bindTitle(final Nuvio.Item it) {
        currentTrailer = null;
        currentCreditId = 0;
        currentCreditName = null;
        final int token = ++loadToken;
        Img.cancel(this); // the previous title's pictures that hadn't come yet

        eyebrow.setTextColor(accent());
        eyebrow.setText(kind(it));
        creditPill.setVisibility(View.GONE);
        if (closeBtnText != null) closeBtnText.setText(backLabel());

        int tLen = it.title == null ? 0 : it.title.length();
        titleText.setTextSize(TypedValue.COMPLEX_UNIT_PX, V.dpf(V.still(tLen > 28 ? 32f : 42f)));
        V.name(titleText, it.title == null ? "" : it.title, true, -0.02f);
        titleText.setVisibility(View.VISIBLE);
        logoView.setVisibility(View.GONE);
        logoView.setImageDrawable(null);
        if (itsName instanceof ImageView && ((ImageView) itsName).getDrawable() instanceof BitmapDrawable) { // the logo that's up: here at once
            logoView.setImageBitmap(((BitmapDrawable) ((ImageView) itsName).getDrawable()).getBitmap());
            logoView.setVisibility(View.VISIBLE);
            titleText.setVisibility(View.GONE);
            nameIn = true;
        }

        String genres = it.genre, known = known(it, genres);
        while (!fits(known, genres)) known = known(it, genres = oneLess(genres));
        metaText.setText(known);
        fullSynopsis = it.desc == null ? "" : it.desc;
        keep(0);
        synopsis.setText(TextUtils.isEmpty(it.desc) ? Tr.s(R.string.ds_loading) : flat(it.desc));
        updateExpandableFocus(synopsis, fullSynopsis);

        trailerBtn.setVisibility(View.GONE);
        castRow.removeAllViews();
        simRow.removeAllViews();
        showFranchise(null, token);
        castCol.setVisibility(View.INVISIBLE);
        simCol.setVisibility(View.INVISIBLE);

        hint.setVisibility(View.INVISIBLE);
        pictured = it;
        pictures(it, token);

        nameOpen(it);
        showSaveState(it);
        playBtn.post(playBtn::requestFocus);
        ask(it, token);
    }

    /** The title whose details didn't come: asked again once the internet is back. */
    private Nuvio.Item unanswered;
    /** {@link Online#times} when it was asked. */
    private int askedAt;

    void backOnline() {
        if (open && unanswered != null) ask(unanswered, loadToken);
    }

    /** Nothing about it: TMDB has nothing, or didn't answer. */
    private void noDetails(Nuvio.Item it, boolean noAnswer) {
        if (noAnswer && askedAt != Online.times) { // the internet came back while this was still waiting for nothing
            Streaming.SILENCE.heard();
            ask(it, loadToken);
            return;
        }
        unanswered = noAnswer ? it : null;
        if (TextUtils.isEmpty(it.logo)) nameIn(loadToken);
        if (noAnswer && TextUtils.isEmpty(fullSynopsis)) keep(3); // it may still come, with the internet
        if (TextUtils.isEmpty(fullSynopsis)) synopsis.setText(noAnswer ? Tr.s(R.string.sk_down, "TMDB") : Tr.s(R.string.ds_no_synopsis));
        nothingBelow();
        factsIn();
    }

    private void ask(final Nuvio.Item it, final int token) {
        unanswered = null;
        askedAt = Online.times;
        final Context app = act.getApplicationContext();
        U.IO.execute(() -> {
            if (it.tmdbId <= 0) Streaming.resolveTmdb(app, it);
            if (it.tmdbId <= 0) {
                final boolean noAnswer = Streaming.silent(app);
                U.MAIN.post(() -> { if (token == loadToken && open) noDetails(it, noAnswer); });
                return;
            }
            final boolean noLogo = TextUtils.isEmpty(it.logo);
            if (noLogo) {
                final String l = Streaming.tmdbLogo(app, it);
                if (l != null) it.logo = l;
                U.MAIN.post(() -> {
                    if (token != loadToken || !open) return;
                    if (l != null) loadLogo(l, token);
                    else nameIn(token);
                });
            } else if (!FilmPictures.known(it, it.art())) Streaming.askPictures(app, it); // its logo was saved with it, and whether its picture has text isn't known yet (1.9.3)
            final Streaming.Details d = Streaming.tmdbDetails(app, it);
            final boolean noAnswer = d == null && Streaming.silent(app);
            // A film in a collection ("More from …"): the copy already on the TV comes with the details, which never
            // wait for the network for it (1.6.0-beta.3); a new or changed one is put in when it arrives.
            final boolean inCollection = d != null && d.collectionId > 0;
            final Streaming.Collection saved = inCollection && token == loadToken
                    ? Streaming.tmdbCollection(app, d.collectionId, d.collectionName, it.tmdbId, true) : null;
            U.MAIN.post(() -> {
                if (token != loadToken || !open) return;
                if (d == null) {
                    noDetails(it, noAnswer);
                    return;
                }
                showSaveState(it);
                applyDetails(it, d, saved, token);
            });
            if (!inCollection || token != loadToken) return;
            // The network copy on its own thread (1.6.0-beta.5): a slow or stuck request can't hold one of the
            // shared workers the next title's details (and everything else) need; a newer title skips the waiting.
            // Let in from the main thread, where a newer title changes loadToken, so a late worker for an older
            // title can't push out the refresh of the one on screen (1.6.0-beta.9: Codex's review of beta.8).
            admit(U.MAIN::post, () -> token == loadToken && open, MORE, () -> {
                if (token != loadToken || !open) return;
                final Streaming.Collection col = Streaming.tmdbCollection(app, d.collectionId, d.collectionName, it.tmdbId);
                if (col == null || Streaming.Franchise.same(saved, col)) return; // nothing new (or no answer: keep the saved one)
                U.MAIN.post(() -> {
                    if (token != loadToken || !open) return;
                    refillStrip(d, col, token);
                });
            });
        });
    }

    /** "More from" refreshes: one at a time, apart from {@link U#IO}; a request for a title no longer shown is skipped. */
    static final java.util.concurrent.ExecutorService MORE = newestOnly();

    /**
     * Puts {@code job} in {@code queue} from {@code main} (the main thread, where the title on screen changes), and
     * only if it's still {@code current} there. So the newest job let in is always the newest title's: with
     * {@link #newestOnly}, a job for an older title that's late can't take the place of the current one's.
     */
    static void admit(java.util.concurrent.Executor main, java.util.function.BooleanSupplier current,
            java.util.concurrent.Executor queue, Runnable job) {
        main.execute(() -> {
            if (current.getAsBoolean()) queue.execute(job);
        });
    }

    /**
     * One thread with room for one waiting job: a newer one takes the place of the one waiting, so browsing quickly
     * never builds a queue of refreshes for titles that are long gone (1.6.0-beta.7: Codex's review of beta.6). The
     * one running finishes; its result is skipped by the title check if it's stale.
     */
    static java.util.concurrent.ThreadPoolExecutor newestOnly() { return Lanes.newest(); }

    /**
     * The collection came after the details: the strip again with it. Focus on a poster stays on the same film (it
     * may have moved into the collection's group); a poster picked before Back is found now if it's in the
     * collection, unless you've moved on from Open meanwhile.
     */
    private void refillStrip(Streaming.Details d, Streaming.Collection col, int token) {
        View f = act.getCurrentFocus();
        boolean inStrip = f != null && (isInside(f, franchiseRow) || isInside(f, simRow));
        String was = inStrip && f.getTag() instanceof String ? (String) f.getTag() : null;
        if (current != null && current.returnTag != null && f != null && f != playBtn && !inStrip) current.returnTag = null;
        fillStrip(d, col, token);
        if (!inStrip) return;
        View again = was == null ? null : franchiseRow.findViewWithTag(was);
        if (again == null && was != null) again = simRow.findViewWithTag(was);
        if (again == null) again = franchiseRow.getChildCount() > 0 ? franchiseRow : simRow;
        final View target = again;
        target.post(target::requestFocus);
    }

    private static boolean isInside(View v, View group) {
        for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) if (p == group) return true;
        return v == group;
    }

    /** The last "Open with" asked: two long presses in a row show the menu once (Codex's fifth recheck). */
    private int chooserAsk;

    private void showPlayerChooser(final Nuvio.Item it) {
        final int token = loadToken, ask = ++chooserAsk;
        Streaming.dropOpening(); // you want another player: Open's own film doesn't come up over the list (1.9.2, Codex)
        final Context app = act.getApplicationContext();
        U.HERE.execute(() -> { // every installed app's name and icon is read: never on the main thread
            final List<String> pkgs = new ArrayList<>();
            final List<String> labels = new ArrayList<>();
            final java.util.Set<String> seen = new java.util.HashSet<>();
            // Direct-link players (Nuvio forks, Stremio, VesperTV) first, then the other apps you watch with.
            for (String pkg : U.installedPlayerPkgs(app)) {
                if (seen.add(pkg)) {
                    pkgs.add(pkg);
                    labels.add(U.playerLabel(app, pkg));
                }
            }
            for (Apps.App a : Apps.load(app)) {
                if (Apps.forFilms(app, a) && seen.add(a.pkg)) {
                    pkgs.add(a.pkg);
                    labels.add(a.label);
                }
            }
            U.MAIN.post(() -> {
                if (token != loadToken || !open || ask != chooserAsk) return; // another title, More info closed, or asked again
                if (pkgs.isEmpty()) { Streaming.open(act, it); return; }
                playerMenu.show(Tr.s(R.string.open_with), labels.toArray(new String[0]), which -> Streaming.openIn(act, it, pkgs.get(which)));
            });
        });
    }

    /** "Film", and whose word it is that you were watching it: Simkl asks to be named, so both are (1.10). */
    private String kind(Nuvio.Item it) {
        String kind = "series".equals(it.type) ? Tr.s(R.string.one_series) : Tr.s(R.string.film);
        Tracker t = it.account == null ? null : Tracker.of(act, Profiles.activeId(act));
        return t == null ? kind : kind + "  \u00b7  " + Tr.s(R.string.sk_source, t.name);
    }

    /** What the line under the title says, and about which title; null until TMDB answered. */
    private Streaming.Details facts;
    private Nuvio.Item factsOf;

    /** Writes that line; again as each minute begins while it says "done by" (1.9.2). */
    private final Runnable showFacts = new Runnable() {
        @Override public void run() {
            U.MAIN.removeCallbacks(this);
            if (!open || facts == null || factsOf == null) return;
            long takes = facts.minutes > 0 ? factsOf.toWatchMs(facts.minutes) : 0;
            String done = takes > 0 ? Sleep.doneBy(act, takes) : null, genres = facts.genres, line = factLine(facts, done);
            while (!fits(line, genres)) line = factLine(facts, done, genres = oneLess(genres));
            for (int less = 1; less <= 3 && wide(line); less++) line = factLine(facts, done, genres, less);
            if (!line.isEmpty() && !line.contentEquals(metaText.getText())) metaText.setText(line);
            if (takes > 0) U.MAIN.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000 + 20);
        }
    };

    /** Whether the line fits as it is; false: a genre goes, whole, not cut to "Adve…". With none left it has to. */
    private boolean fits(String line, String genres) {
        return TextUtils.isEmpty(genres) || !wide(line);
    }

    private boolean wide(String line) { return metaText.getPaint().measureText(line) > metaText.getMaxWidth(); }

    /** {@code genres} without the last one; nothing left after the only one. */
    static String oneLess(String genres) { return genres.substring(0, Math.max(0, genres.lastIndexOf(", "))); }

    /** The line under the title: year, score, date note, age, how long, {@code doneBy} (null: not said) and genres. */
    static String factLine(Streaming.Details d, String doneBy) { return factLine(d, doneBy, d.genres); }

    static String factLine(Streaming.Details d, String doneBy, String genres) { return factLine(d, doneBy, genres, 0); }

    /** {@code less}: what a long line ("New episode on …") does without, whole: when it's done, then also how long it is, then the age too. */
    static String factLine(Streaming.Details d, String doneBy, String genres, int less) {
        StringBuilder line = new StringBuilder();
        // dateNote: "At home since 14 Oct", "New episode …" (see Dates); the age rating is the content region's, else the US one
        for (String part : new String[] {d.year, d.voteText, d.dateNote, less > 2 ? null : d.ageRating, less > 1 ? null : d.runtimeText, d.minutes > 0 && less == 0 ? doneBy : null, genres}) {
            if (part == null || part.isEmpty()) continue;
            if (line.length() > 0) line.append("  \u00b7  ");
            line.append(part);
        }
        return line.toString();
    }

    private void applyDetails(Nuvio.Item it, Streaming.Details d, Streaming.Collection col, final int token) {
        String baseType = kind(it);
        eyebrow.setText(baseType);
        if (!TextUtils.isEmpty(d.credit)) {
            currentCreditId = d.creditId;
            currentCreditName = d.credit;
            if (d.creditId > 0) {
                creditPillText.setText(d.credit + "  \u203a");
                creditPillText.setTextColor(creditPill.hasFocus() ? V.TEXT : accent());
                creditPill.setVisibility(View.VISIBLE);
            } else {
                eyebrow.setText(baseType + "  \u00b7  " + d.credit);
            }
        }

        facts = d;
        factsOf = it;
        showFacts.run();

        if (!TextUtils.isEmpty(d.overview) && !d.overview.equals(fullSynopsis)) {
            if (words.to != 0f && !TextUtils.isEmpty(fullSynopsis)) keep(synopsis.getLineCount());
            fullSynopsis = d.overview;
            synopsis.setText(flat(d.overview));
            updateExpandableFocus(synopsis, fullSynopsis);
        } else if (TextUtils.isEmpty(fullSynopsis)) {
            synopsis.setText(Tr.s(R.string.ds_no_synopsis));
            updateExpandableFocus(synopsis, "");
        }

        if (!TextUtils.isEmpty(d.trailerKey)) {
            currentTrailer = d.trailerKey;
            trailerBtn.setVisibility(View.VISIBLE);
        }

        // Clickable Top Cast portraits
        castRow.removeAllViews();
        if (!d.cast.isEmpty()) {
            castCol.setVisibility(View.VISIBLE);
            for (int i = 0; i < d.cast.size(); i++) {
                final Streaming.CastMember cm = d.cast.get(i);
                final LinearLayout c = U.col(act);
                c.setGravity(Gravity.CENTER_HORIZONTAL);
                c.setFocusable(cm.id > 0);
                c.setFocusableInTouchMode(cm.id > 0);
                c.setPadding(V.dp(2), V.dp(3), V.dp(2), V.dp(3));
                c.setClipChildren(false);
                c.setContentDescription(TextUtils.isEmpty(cm.role) ? cm.name : Tr.s(R.string.ds_cast_as, cm.name, cm.role));

                FrameLayout avWrap = new FrameLayout(act);
                avWrap.setClipChildren(false);
                FrameLayout av = new FrameLayout(act);
                av.setBackground(V.shape(0x1EFFFFFF, 20, 0));
                V.circle(av);
                TextView init = V.text(act, V.initials(cm.name), 15, 700, U.alpha(V.TEXT, 0.85f));
                init.setGravity(Gravity.CENTER);
                av.addView(init, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
                if (!TextUtils.isEmpty(cm.photoUrl)) {
                    final ImageView photo = V.image(act, ImageView.ScaleType.CENTER_CROP);
                    av.addView(photo, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
                    Img.load(act, cm.photoUrl, V.dp(CAST_PIC + 4), Img.Lane.SHOWN, this, null, bm -> {
                        if (token == loadToken && bm != null) {
                            photo.setImageBitmap(bm);
                            init.setVisibility(View.GONE);
                        }
                    });
                }
                avWrap.addView(av, new FrameLayout.LayoutParams(V.dp(CAST_PIC), V.dp(CAST_PIC), Gravity.CENTER));

                final View ring = new View(act);
                ring.setBackground(new EdgeRing(V.dpf(CAST_PIC / 2f + 3), V.dp(3)));
                ring.setAlpha(0f);
                avWrap.addView(ring, new FrameLayout.LayoutParams(V.dp(CAST_PIC + 6), V.dp(CAST_PIC + 6), Gravity.CENTER));

                c.addView(avWrap, new LinearLayout.LayoutParams(V.dp(CAST_PIC + 6), V.dp(CAST_PIC + 6)));

                final TextView nm = V.text(act, cm.name, 10.5f, 600, U.alpha(V.TEXT, 0.90f));
                nm.setGravity(Gravity.CENTER);
                nm.setMaxLines(2); // first name and last name: one line cut most of them (1.9.2)
                nm.setEllipsize(TextUtils.TruncateAt.END);
                V.fitWords(nm, V.dp(CAST_W - 8));
                c.addView(nm, lp(V.dp(CAST_W - 8), U.WRAP, 0, 3, 0, 0));

                if (!TextUtils.isEmpty(cm.role)) {
                    TextView rl = V.text(act, cm.role, 9.5f, 400, U.alpha(V.TEXT, 0.65f));
                    rl.setGravity(Gravity.CENTER);
                    rl.setMaxLines(2);
                    rl.setEllipsize(TextUtils.TruncateAt.END);
                    V.fitWords(rl, V.dp(CAST_W - 8));
                    c.addView(rl, lp(V.dp(CAST_W - 8), U.WRAP, 0, 1, 0, 0));
                }

                c.setOnFocusChangeListener((v, has) -> {
                    Motion.zoom(c, has ? 1.09f : 1f, 150);
                    Motion.fade(ring, has ? 1f : 0f, 140);
                    nm.setTextColor(has ? accent() : U.alpha(V.TEXT, 0.90f));
                });
                if (cm.id > 0) {
                    c.setTag(RET + "p:" + cm.id);
                    c.setOnClickListener(v -> navigateTo(new NavNode(cm.id, cm.name, cm.photoUrl, cm.role)));
                }
                c.setOnKeyListener(STAY_ON_DOWN);
                castRow.addView(c, lp(U.WRAP, U.WRAP, i == 0 ? 0 : 4, 0, 0, 0));
            }
        }

        if (d.cast.isEmpty()) castCol.setVisibility(View.GONE); // the films start where the page does
        ((LinearLayout.LayoutParams) simCol.getLayoutParams()).leftMargin = d.cast.isEmpty() ? 0 : V.dp(42);
        fillStrip(d, col, token);
        factsIn();
    }

    /** The line that says what's below. No cast and no films like this: nothing to go down to, and nothing says there is. */
    private void nothingBelow() {
        boolean cast = castRow.getChildCount() > 0, films = simRow.getChildCount() > 0 || franchiseRow.getChildCount() > 0, below = cast || films;
        hint.setText("\u2193  " + (!films ? Tr.s(R.string.ds_top_cast) : !cast ? Tr.s(R.string.ds_more_like_this)
                : "series".equals(pictured.type) ? Tr.s(R.string.ds_down_series) : Tr.s(R.string.ds_down_films)));
        hint.setVisibility(below ? View.VISIBLE : View.INVISIBLE);
        if (!below) halfUp(stays = false);
    }

    /**
     * Clickable More Like This posters (respects Poster Labels setting: 0=Off, 1=Focused only, 2=Always), and
     * before them the other films of the film's collection. A film in both shows once, in the collection.
     */
    private void fillStrip(Streaming.Details d, Streaming.Collection col, int token) {
        simRow.removeAllViews();
        showFranchise(col, token);
        List<Nuvio.Item> similar = new ArrayList<>();
        java.util.Set<Long> inCollection = new java.util.HashSet<>();
        if (col != null) for (Nuvio.Item f : col.films) inCollection.add(f.tmdbId);
        for (Nuvio.Item rec : d.similar) if (!inCollection.contains(rec.tmdbId)) similar.add(rec);
        addPosters(simRow, similar, null, token);
        if (!similar.isEmpty() || col != null) simCol.setVisibility(View.VISIBLE);
        simGroup.setVisibility(similar.isEmpty() ? View.GONE : View.VISIBLE);
        nothingBelow();
        // Down from the first button: to the first of them, not to who happens to stand under its middle
        View first = castRow.getChildAt(0);
        if (first != null && first.isFocusable() && first.getId() == View.NO_ID) first.setId(View.generateViewId());
        playBtn.setNextFocusDownId(first != null && first.isFocusable() ? first.getId() : View.NO_ID);
        if (restoreReturnFocus(castRow, franchiseRow, simRow, creditPill) || !stays) return;
        stays = false; // what you had picked isn't there any more: the highlight is on the first button
        halfUp(false);
    }

    /**
     * "More from <collection>" at the start of the strip (null: none). With it, each group has its own heading in the
     * strip; without it, More Like This keeps its fixed heading above the strip, as before 1.6.0.
     */
    private void showFranchise(Streaming.Collection col, int token) {
        franchiseRow.removeAllViews();
        boolean on = col != null && !col.films.isEmpty();
        franchiseCol.setVisibility(on ? View.VISIBLE : View.GONE);
        simCaps.setVisibility(on ? View.GONE : View.VISIBLE);
        simCapsInner.setVisibility(on ? View.VISIBLE : View.GONE);
        ((LinearLayout.LayoutParams) simScroll.getLayoutParams()).topMargin = on ? 0 : V.dp(5);
        ((LinearLayout.LayoutParams) simGroup.getLayoutParams()).leftMargin = on ? V.dp(17) : 0;
        simScroll.requestLayout();
        simScroll.scrollTo(0, 0);
        if (!on) return;
        franchiseCaps.setText(col.heading);
        addPosters(franchiseRow, col.films, col.notes, token);
    }

    /** Poster tiles into a row; {@code notes} (or null) replace a film's caption, e.g. its year when it isn't out yet. */
    private void addPosters(LinearLayout row, List<Nuvio.Item> items, List<String> notes, int token) {
        final int lblMode = U.prefs(act).getInt(U.P_POSTER_LABELS, 1);
        int pw = V.dp(FILM_W), ph = V.dp(FILM_H), pad = V.dp(3);
        for (int i = 0; i < items.size(); i++) {
            final Nuvio.Item rec = items.get(i);
            if (lblMode == 0) {
                row.addView(posterTile(rec, pw, ph, pad, null, false, token), lp(pw + pad * 2, ph + pad * 2, i == 0 ? 0 : 4, 0, 0, 0));
            } else {
                LinearLayout col = U.col(act);
                col.setClipChildren(false);
                col.setGravity(Gravity.CENTER_HORIZONTAL);
                String note = notes == null || i >= notes.size() ? null : notes.get(i);
                final TextView cap = V.text(act, note != null ? note : rec.title, 9.5f, 600, U.alpha(V.TEXT, 0.90f));
                cap.setSingleLine(true);
                cap.setEllipsize(TextUtils.TruncateAt.END);
                cap.setGravity(Gravity.CENTER);
                cap.setAlpha(lblMode == 2 || note != null ? 0.85f : 0f);
                FrameLayout tile = posterTile(rec, pw, ph, pad, cap, lblMode == 1 && note == null, token);
                col.addView(tile, new LinearLayout.LayoutParams(pw + pad * 2, ph + pad * 2));
                col.addView(cap, lp(pw + pad * 2, U.WRAP, 0, 2, 0, 0));
                row.addView(col, lp(U.WRAP, U.WRAP, i == 0 ? 0 : 4, 0, 0, 0));
            }
        }
    }

    // ---------------------------------------------------------------- PERSON VIEW (Actor / Director)

    /** Their name was up before their story was there: it has the three lines kept for it, and nothing moves. */
    private boolean bioLate;

    private void bindPerson(final NavNode node) {
        final int token = ++loadToken;
        if (personBackText != null) personBackText.setText(backLabel());
        personEyebrow.setTextColor(accent());
        personEyebrow.setText(TextUtils.isEmpty(node.personRole) ? Tr.s(R.string.ds_person) : node.personRole);
        V.name(personName, node.personName, true, -0.02f);
        bioLate = false;
        personBio.setText(Tr.s(R.string.ds_loading_bio));
        personInit.setText(V.initials(node.personName));
        fullBio = ""; // the person before's whole bio never opens under this name while this one's loads
        updateExpandableFocus(personBio, "");
        personInit.setVisibility(View.VISIBLE);
        personPhoto.setImageDrawable(null);
        personAllCredits.clear();
        personFilter = "all";
        personFilterRow.removeAllViews();
        personCreditsRow.removeAllViews();

        if (!TextUtils.isEmpty(node.personPhoto)) {
            Img.load(act, node.personPhoto, V.dp(120), bm -> {
                if (token == loadToken && bm != null) {
                    personPhoto.setImageBitmap(bm);
                    personInit.setVisibility(View.GONE);
                }
            });
        }

        personBackBtn.post(personBackBtn::requestFocus);

        final Context app = act.getApplicationContext();
        U.IO.execute(() -> {
            final Streaming.PersonDetails pd = Streaming.tmdbPerson(app, node.personId);
            U.MAIN.post(() -> {
                if (token != loadToken || !open) return;
                bioLate = words.to != 0f;
                if (pd == null) personBio.setText(Tr.s(R.string.ds_no_bio_now));
                else applyPerson(pd, token);
                factsIn();
            });
        });
    }

    /** What someone is known for, or did for a film. TMDB names it in English only: the three you meet most are in your language, another is left out there. */
    static String job(String department, String lang) {
        if ("en".equals(lang)) return department;
        if ("Acting".equals(department)) return Tr.s(R.string.ds_job_acting);
        if ("Directing".equals(department) || "Director".equals(department)) return Tr.s(R.string.ds_job_directing);
        if ("Writing".equals(department) || "Writer".equals(department) || "Screenplay".equals(department)) return Tr.s(R.string.ds_job_writing);
        return "";
    }

    private void applyPerson(Streaming.PersonDetails pd, final int token) {
        if (!TextUtils.isEmpty(pd.name)) V.name(personName, pd.name, true, -0.02f);
        List<String> eye = new ArrayList<>();
        String job = job(pd.department, Tr.locale().getLanguage());
        if (!TextUtils.isEmpty(job)) eye.add(job);
        if (!TextUtils.isEmpty(pd.bornLine)) eye.add(pd.bornLine);
        personEyebrow.setText(eye.isEmpty() ? Tr.s(R.string.ds_cast_crew) : TextUtils.join("  \u00b7  ", eye));

        String bio = TextUtils.isEmpty(pd.biography) ? Tr.s(R.string.ds_no_bio_tmdb) : flat(pd.biography);
        fullBio = TextUtils.isEmpty(pd.biography) ? "" : pd.biography.trim();
        personBio.setText(bio);
        updateExpandableFocus(personBio, fullBio);

        if (!TextUtils.isEmpty(pd.photoUrl)) {
            Img.load(act, pd.photoUrl, V.dp(140), bm -> {
                if (token == loadToken && bm != null) {
                    personPhoto.setImageBitmap(bm);
                    personInit.setVisibility(View.GONE);
                }
            });
        }

        personAllCredits.clear();
        personAllCredits.addAll(pd.credits);
        personFilter = current != null && !TextUtils.isEmpty(current.savedFilter) ? current.savedFilter : "all";
        buildPersonFilters(token);
        renderPersonCredits(token, true);
    }

    private void buildPersonFilters(final int token) {
        personFilterRow.removeAllViews();
        int total = personAllCredits.size();
        if (total == 0) return;
        int movies = 0, series = 0, directed = 0;
        for (Nuvio.Item it : personAllCredits) {
            if ("series".equals(it.type)) series++;
            else movies++;
            if (it.directed) directed++;
        }
        List<String[]> tabs = new ArrayList<>();
        tabs.add(new String[] {"all", Tr.s(R.string.ds_filter_all, total)});
        if (movies > 0 && movies < total) tabs.add(new String[] {"movie", Tr.s(R.string.ds_filter_movies, movies)});
        if (series > 0 && series < total) tabs.add(new String[] {"series", Tr.s(R.string.ds_filter_series, series)});
        if (directed > 0 && directed < total) tabs.add(new String[] {"directing", Tr.s(R.string.ds_filter_directing, directed)});
        if (tabs.size() <= 1) return; // only one type — keep header minimal

        for (int i = 0; i < tabs.size(); i++) {
            final String fKey = tabs.get(i)[0];
            final String label = tabs.get(i)[1];
            final TextView chip = V.text(act, label, 10.5f, 600, V.TEXT);
            chip.setTag(fKey);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(V.dp(11), 0, V.dp(11), 0);
            chip.setFocusable(true);
            chip.setFocusableInTouchMode(true);
            styleFilterChip(chip, fKey.equals(personFilter), false);
            chip.setOnFocusChangeListener((v, has) -> {
                styleFilterChip(chip, fKey.equals(personFilter), has);
                Motion.zoom(chip, has ? 1.05f : 1f, 130);
            });
            chip.setOnClickListener(v -> {
                if (fKey.equals(personFilter)) return;
                personFilter = fKey;
                for (int k = 0; k < personFilterRow.getChildCount(); k++) {
                    View ch = personFilterRow.getChildAt(k);
                    if (ch instanceof TextView) {
                        String tk = String.valueOf(ch.getTag());
                        styleFilterChip((TextView) ch, tk.equals(personFilter), ch.hasFocus());
                    }
                }
                renderPersonCredits(token, false);
            });
            personFilterRow.addView(chip, lp(U.WRAP, V.dp(CHIP_H), i == 0 ? 0 : 6, 0, 0, 0));
        }
    }

    private void styleFilterChip(TextView chip, boolean active, boolean focused) {
        if (focused) {
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[] {0x26FFFFFF, 0x6E0C1018});
            bg.setCornerRadius(V.dpf(12.5f));
            bg.setStroke(V.ringPx(), V.FOCUS);
            chip.setBackground(bg);
            chip.setTextColor(V.TEXT);
        } else if (active) {
            GradientDrawable bg = V.shape(0x28FFFFFF, 12.5f, 0);
            bg.setStroke(Math.max(1, V.dp(1.1f)), U.alpha(accent(), 0.72f));
            chip.setBackground(bg);
            chip.setTextColor(V.TEXT);
        } else {
            GradientDrawable bg = V.shape(0x14FFFFFF, 12.5f, 0);
            bg.setStroke(Math.max(1, V.dp(0.8f)), 0x2EFFFFFF);
            chip.setBackground(bg);
            chip.setTextColor(U.alpha(V.TEXT, 0.72f));
        }
    }

    private void renderPersonCredits(final int token, boolean focusFirst) {
        personCreditsRow.removeAllViews();
        personCreditsScroll.scrollTo(0, 0);
        int pw = V.dp(PERSON_W), ph = V.dp(PERSON_H), pad = V.dp(3);
        View firstPoster = null;
        int shown = 0;
        for (int i = 0; i < personAllCredits.size(); i++) {
            final Nuvio.Item cr = personAllCredits.get(i);
            if ("movie".equals(personFilter) && "series".equals(cr.type)) continue;
            if ("series".equals(personFilter) && !"series".equals(cr.type)) continue;
            if ("directing".equals(personFilter) && !cr.directed) continue;
            String sub = !TextUtils.isEmpty(cr.year) ? cr.year + (!TextUtils.isEmpty(cr.rating) ? " \u00b7 " + cr.rating : "")
                    : (!TextUtils.isEmpty(cr.rating) ? cr.rating : cr.channel);
            LinearLayout col = U.col(act);
            col.setClipChildren(false);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView t = V.text(act, cr.title, 10.5f, 600, V.TEXT);
            View cardView = posterTile(cr, pw, ph, pad, null, false, token);
            col.addView(cardView, new LinearLayout.LayoutParams(pw + pad * 2, ph + pad * 2));
            t.setMaxLines(2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            V.fitWords(t, pw + pad * 2);
            t.setGravity(Gravity.CENTER);
            col.addView(t, lp(pw + pad * 2, U.WRAP, 0, 3, 0, 0));
            if (!TextUtils.isEmpty(sub)) {
                TextView s = V.text(act, sub, 9.5f, 400, U.alpha(V.TEXT, 0.65f));
                s.setSingleLine(true);
                s.setEllipsize(TextUtils.TruncateAt.END);
                s.setGravity(Gravity.CENTER);
                col.addView(s, lp(pw + pad * 2, U.WRAP, 0, 1, 0, 0));
            }
            personCreditsRow.addView(col, lp(U.WRAP, U.WRAP, shown == 0 ? 0 : 12, 0, 0, 0));
            if (firstPoster == null) firstPoster = cardView;
            shown++;
        }
        if (focusFirst && !restoreReturnFocus(personCreditsRow) && firstPoster != null) {
            final View fp = firstPoster;
            fp.post(fp::requestFocus);
        }
    }

    // ---------------------------------------------------------------- shared pieces

    /** A poster; its {@code caption} (or null) passes by when it's cut off and you're on it, and only shows then if it {@code fades}. */
    private FrameLayout posterTile(final Nuvio.Item rec, int pw, int ph, int pad, final TextView caption, final boolean fades, final int token) {
        final FrameLayout wrap = new FrameLayout(act);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setContentDescription(rec.title);

        FrameLayout inner = new FrameLayout(act);
        inner.setBackground(V.shape(0x1EFFFFFF, 9, 0));
        V.round(inner, 9);
        final ImageView iv = V.image(act, ImageView.ScaleType.CENTER_CROP);
        inner.addView(iv, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        final TextView fb = V.text(act, rec.title, 8.5f, 600, U.alpha(V.TEXT, 0.85f));
        fb.setGravity(Gravity.CENTER);
        fb.setMaxLines(3);
        fb.setPadding(V.dp(4), 0, V.dp(4), 0);
        inner.addView(fb, new FrameLayout.LayoutParams(U.MATCH, U.WRAP, Gravity.CENTER));
        Cover.ready(iv, pw, ph, rec.title, rec.year);
        Img.load(act, rec.tileArt(), pw, Img.Lane.SHOWN, this, iv, bm -> { // none at all: answered at once
            if (token != loadToken) return;
            Cover.answer(iv, bm);
            fb.setVisibility(View.GONE);
        });
        wrap.addView(inner, new FrameLayout.LayoutParams(pw, ph, Gravity.CENTER));

        final View ring = new View(act);
        ring.setBackground(new EdgeRing(V.dpf(12), V.dp(3)));
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setOnFocusChangeListener((v, has) -> {
            Motion.zoom(wrap, has ? POSTER_ZOOM : 1f, 150);
            Motion.fade(ring, has ? 1f : 0f, 140);
            if (fades) Motion.fade(caption, has ? 1f : 0f, 140);
            if (caption != null) V.marquee(caption, has);
        });
        wrap.setTag(RET + "t:" + rec.type + ":" + (rec.tmdbId > 0 ? Long.toString(rec.tmdbId) : rec.title));
        wrap.setOnClickListener(v -> navigateTo(new NavNode(rec)));
        wrap.setOnKeyListener(STAY_ON_DOWN);
        return wrap;
    }

    /** A button's own dark ground: a long row of them runs on over the bright side of the picture. On the dark side you don't see it. */
    private static android.graphics.drawable.Drawable grounded(android.graphics.drawable.Drawable over) {
        return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[] {V.shape(0xC4101420, 17, 0), over});
    }

    /** The widest the first button's words get, in dp: "Open in Nuvio" fits, a long name leaves "Open". */
    private static final int OPEN_W = 150;

    private void nameOpen(Nuvio.Item it) {
        if (it.account != null) it.pkg = NuvioConnect.app(act); // as it is now, also on a page you come back to (1.10.1)
        playBtnText.setText(it.account != null || Nuvio.Resume.useOwnLink(it.watchNext, it.positionMs, it.intentUri)
                ? Nuvio.Resume.label(it.watchNextType, it.positionMs, U.nuvioLabel(act, it.pkg))
                : openLabel());
    }

    /** You're back, with this page still up: Auto may open another app than when it came up (1.10.1). */
    void nameOpen() {
        if (open && current != null && current.item != null) nameOpen(current.item);
    }

    /** Which app Open opens, where there is one and its name is short enough: the same one as {@link Streaming#open}. */
    private String openLabel() {
        String pkg = U.playerPkg(act), in = U.isInstalled(act.getPackageManager(), pkg) ? Tr.s(R.string.open_in, U.playerLabel(act, pkg)) : null;
        return in != null && playBtnText.getPaint().measureText(in) <= V.dp(OPEN_W) ? in : Tr.s(R.string.ds_open);
    }

    private LinearLayout pill(final boolean primary, int iconType, String label, TextView[] labelOut, View.OnClickListener onClick) {
        final LinearLayout p = U.row(act);
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.setPadding(V.dp(14), 0, V.dp(15), 0);
        p.setFocusable(true);
        p.setFocusableInTouchMode(true);
        final GradientDrawable idleBg = V.shape(primary ? 0x26FFFFFF : 0x16FFFFFF, 17, 0);
        idleBg.setStroke(Math.max(1, V.dp(0.9f)), 0x44FFFFFF);
        p.setBackground(grounded(idleBg));
        if (iconType >= 0) {
            Icon ic = new Icon(act, iconType);
            p.addView(ic, lp(V.dp(TICK), V.dp(TICK), 0, 0, TICK_GAP, 0)); // the gap is the drawing's, and goes with it
        }
        TextView tv = V.text(act, label, 12, 700, V.TEXT);
        if (labelOut != null && labelOut.length > 0) labelOut[0] = tv;
        p.addView(tv, lp(U.WRAP, U.WRAP, 0, 0, 0, 0));
        V.tint(p, V.TEXT);
        p.setOnFocusChangeListener((v, has) -> {
            if (has) {
                GradientDrawable foc = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[] {0x26FFFFFF, 0x6E0C1018});
                foc.setCornerRadius(V.dpf(17));
                foc.setStroke(V.ringPx(), V.FOCUS);
                p.setBackground(grounded(foc));
                V.tint(p, V.TEXT);
            } else {
                p.setBackground(grounded(idleBg));
                V.tint(p, U.alpha(V.TEXT, 0.80f));
            }
            Motion.zoom(p, has ? PILL_ZOOM : 1f, V.FOCUS_MS);
        });
        p.setOnClickListener(onClick);
        return p;
    }

    private static LinearLayout.LayoutParams lp(int w, int h, float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(V.dp(l), V.dp(t), V.dp(r), V.dp(b));
        return p;
    }
}
