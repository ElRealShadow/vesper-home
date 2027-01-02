package com.vesper.home;

import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * When the sun comes up and goes down, for Evening mode and Night dim: worked out on the TV from where it is and the day, so
 * it's right all year, also with Weather off. Until 1.10.1 it was the last weather report's, or 17:30 all year without one.
 */
final class Sun {
    private Sun() {}

    /** {up, down} on a day the sun doesn't go down, and on one it doesn't come up. */
    static final int[] LIGHT = {0, 24 * 60 - 30}, DARK = {24 * 60, -30};

    /** {up, down} today, in minutes on the TV's clock: where Weather last placed the TV, else about where its time zone is. */
    static int[] today(SharedPreferences p) {
        Calendar now = Calendar.getInstance();
        double lat = place(p, "wx_lat"), lon = place(p, "wx_lon");
        double[] about = about(now.getTimeZone(), now.get(Calendar.YEAR));
        if (Double.isNaN(lat) || Double.isNaN(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180 || !fits(lon, about[1])) {
            lat = about[0];
            lon = about[1];
        }
        return on(lat, lon, now);
    }

    /** When it comes up, for Night dim; -1 where it doesn't today, or never went down. */
    static int morning(SharedPreferences p) { return morning(today(p)); }

    static int morning(int[] sun) { return sun[0] > 0 && sun[0] < 24 * 60 ? sun[0] : -1; }

    private static double place(SharedPreferences p, String key) {
        return p.contains(key) ? Double.longBitsToDouble(p.getLong(key, 0)) : Double.NaN;
    }

    /**
     * Whether a place goes with the TV's clock: within three hours of where its time zone is, as every country is. A VPN's
     * place or a city picked far away isn't, and its sun would come up in your evening.
     */
    static boolean fits(double lon, double about) {
        double apart = Math.abs(lon - about) % 360;
        return Math.min(apart, 360 - apart) <= 45;
    }

    /**
     * {latitude, longitude} by the time zone alone, roughly (up to two hours off in most of Europe): 15 degrees for each hour of it. Summer time says
     * the days change much, and when it is which half of the world it is; without, not far from the equator.
     */
    static double[] about(TimeZone zone, int year) {
        Calendar january = Calendar.getInstance(zone);
        january.clear();
        january.set(year, Calendar.JANUARY, 15);
        int inJanuary = zone.getOffset(january.getTimeInMillis());
        january.set(Calendar.MONTH, Calendar.JULY);
        double lat = !zone.useDaylightTime() ? 15 : inJanuary > zone.getOffset(january.getTimeInMillis()) ? -38 : 45; // Morocco has it all year
        return new double[] {lat, zone.getRawOffset() / 3600_000d * 15};
    }

    /** {up, down} at that place on {@code day}, in minutes on {@code day}'s clock (NOAA's formula; within a few minutes). */
    static int[] on(double lat, double lon, Calendar day) {
        double y = 2 * Math.PI / 365 * (day.get(Calendar.DAY_OF_YEAR) - 1 + 0.5);
        double ahead = 229.18 * (0.000075 + 0.001868 * Math.cos(y) - 0.032077 * Math.sin(y) - 0.014615 * Math.cos(2 * y) - 0.040849 * Math.sin(2 * y));
        double tilt = 0.006918 - 0.399912 * Math.cos(y) + 0.070257 * Math.sin(y) - 0.006758 * Math.cos(2 * y) + 0.000907 * Math.sin(2 * y)
                - 0.002697 * Math.cos(3 * y) + 0.00148 * Math.sin(3 * y);
        double at = Math.toRadians(lat);
        double half = (Math.cos(Math.toRadians(90.833)) - Math.sin(at) * Math.sin(tilt)) / (Math.cos(at) * Math.cos(tilt));
        if (half <= -1) return LIGHT.clone();
        if (half >= 1) return DARK.clone();
        double arc = Math.toDegrees(Math.acos(half));
        double noon = 720 - 4 * lon - ahead + (day.get(Calendar.ZONE_OFFSET) + day.get(Calendar.DST_OFFSET)) / 60_000d;
        return new int[] {clock(noon - 4 * arc), clock(noon + 4 * arc)};
    }

    private static int clock(double minutes) { return Math.floorMod((int) Math.round(minutes), 24 * 60); }

    /** How long the evening takes to come, and to go. */
    static final int TWILIGHT = 90;

    /**
     * How much of the evening it is, 0 to 1: it comes in the hour and a half after the sun is down, and is gone when it's up
     * again. Down can be after midnight (Iceland in June), and a short night never gets quite dark.
     */
    static float evening(int minute, int[] sun) {
        if (sun[0] >= 24 * 60) return 1f; // it doesn't come up
        int night = Math.floorMod(sun[0] - sun[1], 24 * 60), since = Math.floorMod(minute - sun[1], 24 * 60);
        if (night <= 30 || since >= night) return 0f; // it's up, or up again before it was really down
        return Math.min(1f, Math.min(since, night - since) / (float) TWILIGHT);
    }
}
