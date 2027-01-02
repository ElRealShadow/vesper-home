package com.vesper.home;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * See all (1.9.1, GitHub #10). An add-on list on the Watchlist shelf shows only its first titles
 * ({@link Addons#SHELF_ITEMS}); a See all card at the end of its row opens the whole list as a grid of posters, as
 * many across as fit (1.9.2; six before), page by page. This is the grid's paging, apart from Android and the network, so the Mac checks can run it:
 * when Home offers the card, when the grid asks for more and with which "skip", which titles it shows, and when it
 * stops. Since 1.9.2 the rows of a streaming page end in the same card: TMDB's pages instead of "skip" ({@link #page}).
 *
 * <p>The grid starts with the shelf's saved copy. An add-on that pages its lists (Stremio's "skip") is then asked for
 * the titles after the ones it sent so far; one that doesn't is asked once more for its first page, of which the shelf
 * kept only the first titles. One request at a time, when the highlight reaches the last {@link #AHEAD_ROWS} rows. It
 * stops on an empty page, a page with nothing new (an add-on that ignores "skip" sends its first page again: the rule
 * of Addons.Pager), an error, or {@link #MOST} titles. A title already shown is never shown twice.
 *
 * <p>Plain Java, no Android classes.
 */
final class SeeAll {
    /** The next page is asked for once the highlight is on one of the last this many rows. */
    static final int AHEAD_ROWS = 2;
    /** The most titles the grid shows of one list. */
    static final int MOST = 500;
    /** Posters are loaded for the highlighted row, this many rows above it and {@link #LOAD_BELOW} below it. */
    static final int LOAD_ABOVE = 1, LOAD_BELOW = 2;
    /** Pictures of rows further than this from the highlight are let go (memory: the Fire TV Stick); they load again on the way back. */
    static final int KEEP_ROWS = 4;
    /** The same for a folder's page (1.9.2): its rows are lists of up to 30 titles. */
    static final int KEEP_LISTS = 2;
    /** And along such a list: posters this far from its highlight, about a screen's width, are asked for; the rest once you get near. */
    static final int ALONG = 10;
    /** TMDB's pages, for a row of a streaming page (1.9.2): this many titles each. */
    static final int TMDB_PAGE = 20;

    /** What comes after a list's first page (1.10.1): not known (not asked, or no answer in time), nothing, or more titles. */
    static final int UNKNOWN = -1, NOTHING = 0, MORE = 1;

    /**
     * Whether an add-on list's row on Home ends in a See all card: only where there is more to see. The add-on pages
     * the list and didn't say that nothing follows ({@code after}), or its first page held more titles than the shelf
     * keeps ({@code firstPage}: -1 when not known).
     */
    static boolean offered(boolean paged, int firstPage, int onShelf, int after) {
        return firstPage > onShelf || paged && after != NOTHING;
    }

    /**
     * Whether the add-on is asked what comes after its first page: the shelf holds all of that, so a See all card could be
     * for nothing. The count alone doesn't tell: an add-on may leave titles out of a page. TMDB's twenty nearly always go on.
     */
    static boolean asks(boolean paged, int firstPage, int onShelf) {
        return paged && firstPage > 0 && firstPage <= onShelf && firstPage != TMDB_PAGE;
    }

    /** What the next page says: nothing, also when it has only titles of the first one ("skip" ignored) or none it can show ({@link #key}: null). */
    static int after(List<String> first, List<String> next) {
        for (String k : next) if (k != null && !first.contains(k)) return MORE;
        return NOTHING;
    }

    /** Whether a streaming page's row ends in a See all card (1.9.2): titles, and TMDB counts more pages behind them. */
    static boolean offeredPages(int firstPage, int pages) {
        return firstPage > 0 && pages > 1; // a first page may come a title short too, see sent()
    }

    /** The page TMDB is asked for after {@code received} ({@link #ask}). */
    static int page(int received) {
        return received / TMDB_PAGE + 1;
    }

    /** What a TMDB page counts for in {@link #got}: one that came a title short is still a whole page, or it'd be asked again. */
    static int sent(int inPage) {
        return inPage > 0 ? TMDB_PAGE : 0;
    }

    /**
     * A title in the grid, to tell one already shown: its IMDb (or TMDB) id ({@code id}); else the add-on's own type and
     * id with its name, so an original and its remake are two posters (Codex's review); else its name. The name goes with
     * the own id because some add-ons send one broken id ("null") for every title.
     */
    static String key(String id, String type, String ownId, String title) {
        if (id != null && !id.isEmpty()) return id;
        if (title == null || title.trim().isEmpty()) return null;
        String name = title.trim().toLowerCase(Locale.ROOT);
        if (ownId == null || ownId.trim().isEmpty()) return "t:" + name;
        return "a:" + (type == null ? "" : type) + "|" + ownId.trim() + "|" + name;
    }

    /** How many posters of {@code poster} wide, {@code gap} apart, fit on a screen between its two margins (all in pixels). */
    static int across(int screen, int margin, int poster, int gap) {
        return Math.max(1, (screen - 2 * margin + gap) / (poster + gap));
    }

    /** The row a title is on. */
    int row(int at) {
        return Math.max(0, at) / across;
    }

    /** Its place in that row, the first is 0. */
    int column(int at) {
        return Math.max(0, at) % across;
    }

    /**
     * Where Down ({@code by} 1) and Up (-1) lead from title {@code at}: {@code column} of the next row. A row still too
     * short for it: nowhere until the next page is in, and the last title once nothing more comes. Past the grid's ends:
     * nowhere.
     */
    int step(int at, int by, int column) {
        int row = row(at) + by, to = row * across + column;
        if (row < 0 || row > row(count - 1)) return at;
        return to < count ? to : done ? count - 1 : at;
    }

    /**
     * How far the grid scrolls at its end: as many of the last rows as fit in {@code height} stay on screen together,
     * the first of them where the highlighted row always rests. {@code tops}: where each row starts; {@code bottom}: the end of the last.
     */
    static int atTheEnd(int[] tops, int bottom, int height) {
        int i = 0;
        while (i < tops.length - 1 && bottom - (tops[i] - tops[0]) > height) i++;
        return tops[i] - tops[0];
    }

    /** Whether the posters of {@code row} are wanted on screen with the highlight on {@code focusRow}. */
    static boolean load(int row, int focusRow) {
        return row >= focusRow - LOAD_ABOVE && row <= focusRow + LOAD_BELOW;
    }

    /** Whether the pictures of {@code row} are let go with the highlight on {@code focusRow} ({@code keep}: rows kept either way). */
    static boolean drop(int row, int focusRow, int keep) {
        return Math.abs(row - focusRow) > keep;
    }

    /** Whether poster {@code col} of a folder's list is on screen or about to be, with its highlight on {@code focusCol}. */
    static boolean along(int col, int focusCol) {
        return Math.abs(col - focusCol) <= ALONG;
    }

    private final boolean paged;
    /** Posters in a row of the grid. */
    final int across;
    private final Set<String> shown = new HashSet<>();
    /** Titles on screen; entries the add-on sent so far (its "skip"). */
    private int count, received;
    private boolean asking, done, failed, whole;

    /** {@code paged}: the add-on pages this list (Stremio.Catalog.skip). {@code across}: posters in a row ({@link #across}). */
    SeeAll(boolean paged, int across) {
        this.paged = paged;
        this.across = across;
    }

    /**
     * The shelf's saved copy, the first paint: {@code keys} its titles in order ({@link #key}; null for one that can't be
     * shown), {@code raw} how many entries of the add-on's answer it holds. Returns the places in {@code keys} to show.
     */
    List<Integer> start(List<String> keys, int raw) {
        List<Integer> out = add(keys);
        received = Math.max(0, raw);
        return out;
    }

    /** A list that's here whole (the Watchlist): each of its {@code size} titles is shown, past {@link #MOST} too, and nothing is asked for. */
    void whole(int size) {
        whole = true;
        count = received = size;
        done = true;
    }

    /** Whether to ask for the next page now, with the highlight on title {@code at} (-1: none yet). */
    boolean due(int at) {
        if (asking || done) return false;
        int rows = (count + across - 1) / across;
        return row(at) >= rows - AHEAD_ROWS;
    }

    /**
     * The next page is asked for: its "skip". The titles received so far, where the add-on pages its lists; else 0,
     * its first page again (once: see {@link #got}).
     */
    int ask() {
        asking = true;
        return paged ? received : 0;
    }

    /**
     * The page came: {@code keys} its titles in order (null for one that can't be shown), {@code raw} how many entries
     * it had. Returns the places in {@code keys} to show.
     */
    List<Integer> got(List<String> keys, int raw) {
        asking = false;
        if (done) return new ArrayList<>();
        received += Math.max(0, raw);
        List<Integer> out = add(keys);
        // an empty page, nothing new on it (skip ignored, or the list's end), no paging at all, or as many as it shows
        if (raw <= 0 || out.isEmpty() || !paged || count >= MOST) done = true;
        return out;
    }

    /** The page didn't come (an error, no internet): what's shown stays, and nothing more is asked. */
    void failed() {
        asking = false;
        done = true;
        failed = true;
    }

    boolean asking() {
        return asking;
    }

    /** Nothing more will be asked. */
    boolean done() {
        return done;
    }

    /** It stopped on an error: the grid says so in a quiet line at its end. */
    boolean failedToLoad() {
        return failed;
    }

    int count() {
        return count;
    }

    /**
     * How many titles the page says the list has (1.10, GitHub #28): the number itself; below 0, that many "or more"; 0:
     * nothing to say yet. {@code total}: what TMDB counts, sent along with a row's first page; an add-on never says
     * (0), so its list has its number once the end is on screen. Until then, or when the rest couldn't be loaded, it's what's
     * there so far in tens, so it doesn't look like a final number. {@link #MOST} is as far as See all goes.
     */
    int titles(int total) {
        if (whole) return count;
        if (Math.max(total, count) >= MOST) return -MOST;
        if (total > 0) return total;
        return done && !failed ? count : -(count / 10 * 10);
    }

    private List<Integer> add(List<String> keys) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < keys.size() && count < MOST; i++) {
            String k = keys.get(i);
            if (k == null || !shown.add(k)) continue;
            out.add(i);
            count++;
        }
        return out;
    }
}
