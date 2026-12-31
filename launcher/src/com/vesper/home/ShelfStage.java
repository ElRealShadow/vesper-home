package com.vesper.home;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One shelf at a time over the Cinema Dock (1.8.0): which shelf is on screen, where Up and Down go, and the card you
 * were on in each shelf until you're back on the dock. Plain Java, so the host tests run it; Home has the rows.
 *
 * With each list on its own shelf (1.9.2) the Watchlist shelf is several, one below the other: {@link #lists}. Home still
 * has one row for them, filled again with the list that's next. Your Nuvio collections (1.9.2) are a shelf of their own
 * (1.9.4) that's several in the same way, and Home fills the same row with them.
 */
final class ShelfStage {
    /** The shelves, by name: which comes first is {@link #order}'s. DOCK: none of them, the dock is on screen. */
    static final int DOCK = -1, CONTINUE = 0, WATCHLIST = 1, SERVICES = 2, COLLECTIONS = 3;

    /**
     * Classic's apps row. It's one of the rows you put in order, but not a shelf: over the Cinema Dock your apps are the
     * dock. So {@link #ORDERS} stays as it was, and where the apps are is saved beside it ({@link #classicRows}).
     */
    static final int APPS = 4;

    /**
     * Classic's rows top to bottom: the shelves of {@code order} (no collections there) and the apps, with {@code place}
     * shelves above them. Anything else in {@code place}: never chosen, so they stay where "Apps row first" had them,
     * right above the services or, with it off ({@code appsFirst}), right below.
     */
    static List<Integer> classicRows(int[] order, int place, boolean appsFirst) {
        List<Integer> out = new ArrayList<>();
        for (int shelf : order) if (shelf != COLLECTIONS) out.add(shelf);
        out.add(place >= 0 && place <= out.size() ? place : out.indexOf(SERVICES) + (appsFirst ? 0 : 1), APPS);
        return out;
    }

    /**
     * Order of the rows: the orders you can choose, each from top to bottom; the setting is the place in here. The first
     * is how it always was. Your lists go with the Watchlist. The first six are 1.9.3's, where your Nuvio collections went
     * with it too: what was chosen then, or is in a backup, stays what it means. The others have them anywhere else (1.9.4,
     * GitHub #26).
     */
    static final int[][] ORDERS = {
            {CONTINUE, WATCHLIST, COLLECTIONS, SERVICES}, {CONTINUE, SERVICES, WATCHLIST, COLLECTIONS},
            {WATCHLIST, COLLECTIONS, CONTINUE, SERVICES}, {WATCHLIST, COLLECTIONS, SERVICES, CONTINUE},
            {SERVICES, CONTINUE, WATCHLIST, COLLECTIONS}, {SERVICES, WATCHLIST, COLLECTIONS, CONTINUE},
            {COLLECTIONS, CONTINUE, WATCHLIST, SERVICES}, {COLLECTIONS, CONTINUE, SERVICES, WATCHLIST},
            {COLLECTIONS, WATCHLIST, CONTINUE, SERVICES}, {COLLECTIONS, WATCHLIST, SERVICES, CONTINUE},
            {COLLECTIONS, SERVICES, CONTINUE, WATCHLIST}, {COLLECTIONS, SERVICES, WATCHLIST, CONTINUE},
            {CONTINUE, COLLECTIONS, WATCHLIST, SERVICES}, {CONTINUE, COLLECTIONS, SERVICES, WATCHLIST},
            {SERVICES, COLLECTIONS, CONTINUE, WATCHLIST}, {SERVICES, COLLECTIONS, WATCHLIST, CONTINUE},
            {CONTINUE, WATCHLIST, SERVICES, COLLECTIONS}, {CONTINUE, SERVICES, COLLECTIONS, WATCHLIST},
            {WATCHLIST, CONTINUE, COLLECTIONS, SERVICES}, {WATCHLIST, CONTINUE, SERVICES, COLLECTIONS},
            {WATCHLIST, SERVICES, COLLECTIONS, CONTINUE}, {WATCHLIST, SERVICES, CONTINUE, COLLECTIONS},
            {SERVICES, CONTINUE, COLLECTIONS, WATCHLIST}, {SERVICES, WATCHLIST, CONTINUE, COLLECTIONS}};

    /**
     * The setting for the rows as they were pressed ({@code shelves}, top to bottom). Without the collections (none on this
     * TV, or Classic) they go right after the Watchlist, as in 1.9.3. -1: not every row was pressed, or one twice.
     */
    static int orderOf(List<Integer> shelves) {
        List<Integer> all = new ArrayList<>(shelves);
        all.remove(Integer.valueOf(APPS)); // saved on its own
        if (!all.contains(COLLECTIONS)) all.add(all.indexOf(WATCHLIST) + 1, COLLECTIONS);
        for (int i = 0; i < ORDERS.length; i++) {
            List<Integer> way = new ArrayList<>();
            for (int shelf : ORDERS[i]) way.add(shelf);
            if (way.equals(all)) return i;
        }
        return -1;
    }

    /** The order a setting stands for; one that isn't there (a backup of a later Vesper) is the first. */
    static int[] orderAt(int chosen) { return ORDERS[chosen >= 0 && chosen < ORDERS.length ? chosen : 0]; }

    private int[] order = ORDERS[0];

    private int open = DOCK;
    private final Map<String, String> tags = new HashMap<>();
    private final Map<String, Integer> places = new HashMap<>(); // none: not been there yet
    private int turn;
    private List<String> lists = new ArrayList<>(); // none: one Watchlist shelf, with the list switch
    private List<String> collections = new ArrayList<>();
    private String list; // the one of them on screen, while the Watchlist shelf or the collections' is

    /** The shelf on screen, or DOCK. */
    int open() { return open; }

    /** Another number after every change of shelf, for who wasn't looking (a menu was open over it). */
    int turn() { return turn; }

    /** The order that was chosen. Home is built again after it. */
    void order(int chosen) { order = orderAt(chosen); }

    /** The shelves from top to bottom. */
    int[] order() { return order; }

    /** A shelf's place from the top; the dock is above them all. */
    private int place(int shelf) {
        for (int i = 0; i < order.length; i++) if (order[i] == shelf) return i;
        return -1;
    }

    /** Whether {@code shelf} comes below {@code other}. */
    boolean below(int shelf, int other) { return place(shelf) > place(other); }

    /** The nearest shelf with something in it ({@code filled}: by name), that way from {@code from}; DOCK when there's none. */
    int next(boolean[] filled, int from, boolean down) {
        int step = down ? 1 : -1;
        for (int i = place(from) + step; i >= 0 && i < order.length; i += step) if (filled[order[i]]) return order[i];
        return DOCK;
    }

    /**
     * All the shelves at once (1.8.2): how many are on screen. With your collections (1.9.2) there can be more than three,
     * and at Large two: a third with a heading would leave the film's title too small to read.
     */
    static int fits(boolean collections, boolean large) { return collections && large ? 2 : 3; }

    /**
     * All the shelves at once: the first one on screen of {@code rows}, {@code fits} at a time. It was {@code was}; it
     * moves only as far as the row {@code at} needs (-1: none does), and never leaves room under the last one.
     */
    static int top(int rows, int fits, int was, int at) {
        int top = Math.max(0, Math.min(was, rows - fits));
        if (at < 0) return top;
        return Math.max(at - fits + 1, Math.min(top, at));
    }

    /** Down from the dock: the first shelf with something in it, at its start. DOCK: there's nothing to open. */
    int start(boolean[] filled) {
        close();
        return go(next(filled, DOCK, true));
    }

    /** Whether a shelf is one of the two that share Home's row: your lists' and your collections' (1.9.4). */
    static boolean shared(int shelf) { return shelf == WATCHLIST || shelf == COLLECTIONS; }

    /** What a shelf goes through, top to bottom; nothing for the ones that are just themselves. */
    private List<String> of(int shelf) {
        return shelf == WATCHLIST ? lists : shelf == COLLECTIONS ? collections : new ArrayList<>();
    }

    /**
     * The Watchlist shelf's own lists and your collections, top to bottom. The one on screen went: the next one of its
     * shelf, else the one before it. None left there: Home goes to another shelf ({@link #settle}).
     */
    void lists(List<String> now, List<String> nowCollections) {
        if (shared(open)) {
            List<String> was = of(open), is = open == WATCHLIST ? now : nowCollections;
            if (!is.contains(list)) {
                String to = null;
                int at = was.indexOf(list);
                for (int i = at + 1; i < was.size() && to == null; i++) if (is.contains(was.get(i))) to = was.get(i);
                for (int i = at - 1; i >= 0 && to == null; i--) if (is.contains(was.get(i))) to = was.get(i);
                list = to != null || is.isEmpty() ? to : is.get(0);
                turn++;
            }
        }
        lists = new ArrayList<>(now);
        collections = new ArrayList<>(nowCollections);
    }

    /**
     * What the row holds: the list or collection on screen, or, waiting out of sight, the one you'd come to first: going
     * down from here, else going up. Null: the lists have no shelves of their own, and there are no collections.
     */
    String list() {
        if (shared(open) && list != null) return list;
        for (int i = place(open) + 1; i < order.length; i++) if (!of(order[i]).isEmpty()) return comingTo(order[i]);
        for (int i = place(open) - 1; i >= 0; i--) if (!of(order[i]).isEmpty()) return comingTo(order[i]);
        return null;
    }

    /** The first one you see of a shelf, coming from the one that's open: the last from below, else the first. */
    private String comingTo(int shelf) {
        List<String> all = of(shelf);
        return all.isEmpty() ? null : all.get(below(open, shelf) ? all.size() - 1 : 0);
    }

    /** The first list, for the dock's line; null as above. */
    String firstList() { return lists.isEmpty() ? null : lists.get(0); }

    /** The list or collection Down shows next; null when it's a shelf's turn that has none. */
    String listBelow(boolean[] filled) {
        String beside = beside(true);
        int next = next(filled, open, true);
        return beside != null ? beside : next == DOCK ? null : comingTo(next);
    }

    /** The one below or above the one on screen, of the same shelf; null: it's the last there, or the first. */
    private String beside(boolean down) {
        List<String> all = of(open);
        int i = all.indexOf(list) + (down ? 1 : -1);
        return all.contains(list) && i >= 0 && i < all.size() ? all.get(i) : null;
    }

    /** Up or Down on a shelf: the one to show now. Down stays on the last one; Up from the first one is the DOCK. */
    int move(boolean[] filled, boolean down) {
        String beside = beside(down);
        if (beside != null) { // another list of the same shelf, or collection
            list = beside;
            turn++;
            return open;
        }
        int to = next(filled, open, down);
        return to == DOCK && down ? open : go(to);
    }

    /** The rows changed by themselves: the same shelf while it has something, else the next, the one before, the DOCK. */
    int settle(boolean[] filled) {
        if (open == DOCK || filled[open]) return open;
        int to = next(filled, open, true);
        return go(to == DOCK ? next(filled, open, false) : to);
    }

    /** Straight to {@code shelf}, which has something again: "Back to undo" on its only title. */
    int to(int shelf) { return go(shelf); }

    private int go(int to) {
        if (shared(to)) list = comingTo(to);
        turn++;
        return open = to;
    }

    /** Leaving the shelf on screen: the card you were on (its tag) and its place in the row. */
    void keep(String tag, int place) {
        if (open == DOCK) return;
        tags.put(shelf(), tag);
        places.put(shelf(), place);
    }

    /** The shelf on screen, for its card: the lists and the collections have one each. */
    private String shelf() { return shared(open) && list != null ? open + ":" + list : "" + open; }

    /**
     * The card of the shelf on screen that gets focus, by its place among {@code cards} (their tags): the one you were
     * on, or the one nearest to where it was. The first time, the first one that isn't {@code before} them: the list switch.
     */
    int card(List<String> cards, String... before) {
        if (open == DOCK || cards.isEmpty()) return -1;
        if (places.containsKey(shelf())) return HomeActivity.preservedIndex(cards, tags.get(shelf()), places.get(shelf()));
        return leads(cards, before);
    }

    /** How many cards stand before a row's first title ({@code before}: their tags); never all of them. */
    static int leads(List<String> cards, String... before) {
        int n = 0;
        while (n < cards.size() - 1 && java.util.Arrays.asList(before).contains(cards.get(n))) n++;
        return n;
    }

    /** Back on the dock, or Home was built again (another profile, size or theme): nothing is remembered. */
    void close() {
        go(DOCK);
        places.clear();
    }
}
