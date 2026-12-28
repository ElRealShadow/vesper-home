package com.vesper.home;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a held OK does on Home's buttons (1.9.1, part 6 of the build brief; Gemini's six ideas, Kristof: "I like them
 * all"). A short OK does what it did in 1.9.0; only the hold is new. Plain Java, for the host checks.
 */
final class Holds {
    private Holds() {}

    /** 6a. With two profiles a hold switches to the other one; null with fewer or more (then a menu of the names). */
    static String otherProfile(List<String> ids, String active) {
        if (ids == null || ids.size() != 2 || active == null) return null;
        if (active.equals(ids.get(0))) return ids.get(1);
        if (active.equals(ids.get(1))) return ids.get(0);
        return null;
    }

    /** 6a. With three or more, the menu of names starts on the one in use. */
    static int profileMenuStart(List<String> ids, String active) {
        int at = ids == null || active == null ? -1 : ids.indexOf(active);
        return Math.max(0, at);
    }

    /**
     * 6c. Which input a hold opens, as an index into {@code ids}: the one last picked in Vesper's HDMI menu
     * ({@code remembered}) while the button still offers it ({@code offered}: indexes into {@code ids}). -1 otherwise,
     * and with one input, as OK opens that one at once: then the hold does what OK does.
     */
    static int heldInput(List<String> ids, List<Integer> offered, String remembered) {
        if (ids == null || offered == null || offered.size() < 2 || remembered == null) return -1;
        for (int n : offered) if (n >= 0 && n < ids.size() && remembered.equals(ids.get(n))) return n;
        return -1;
    }

    /**
     * 6d. The app a hold on All apps offers: of the apps Home lists ({@code pkgs}: installed and openable), the one
     * opened last through Vesper ({@code last}: its time, 0 or missing for never) that isn't on the dock and isn't
     * hidden. Null when there's none.
     */
    static String lastOpened(List<String> pkgs, Map<String, Long> last, Set<String> dock, Set<String> hidden) {
        for (String pkg : recent(pkgs, last, hidden)) if (dock == null || !dock.contains(pkg)) return pkg;
        return null;
    }

    /** The apps of {@code pkgs} you've used, the latest first ({@code last}: when, 0 or missing for never); never a hidden one. */
    static List<String> recent(List<String> pkgs, final Map<String, Long> last, Set<String> hidden) {
        List<String> out = new ArrayList<>();
        if (pkgs == null || last == null) return out;
        for (String pkg : pkgs) {
            Long at = pkg == null || (hidden != null && hidden.contains(pkg)) ? null : last.get(pkg);
            if (at != null && at > 0) out.add(pkg);
        }
        Collections.sort(out, (a, b) -> Long.compare(last.get(b), last.get(a)));
        return out;
    }

    /** How many the list of recent apps shows (1.9.4): a glance, not another All apps. */
    static final int RECENT = 6;

    /**
     * Where its highlight starts: on the app before the one you're in ({@code from}), so two presses and OK go back and
     * forth between two apps; from Home itself, on the latest.
     */
    static int recentStart(List<String> shown, String from) {
        return shown.size() > 1 && shown.get(0).equals(from) ? 1 : 0;
    }
}
