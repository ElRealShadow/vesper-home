package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The wall of posters behind a folder of your Nuvio collections (1.10.1): one that only has a glow, or no wide picture at
 * all, gets its own films behind it, on that glow. Made once, while you rest on the folder, as one picture; from then on
 * it's a picture like any other. A folder with a real picture keeps it.
 *
 * <p>A poster comes from Metahub by the film's IMDb number, or from the other public places ({@link Addons#publicArt}): an
 * add-on's own poster can have marks on it, and its link can hold your key.
 */
final class Collage {
    private Collage() {}

    // ------------------------------------------------------------------ the rules (plain, for the host checks)

    /** So many films, or none at all below {@link #LEAST}; the file is named after the first {@link #NAMED}. */
    static final int MOST = 20, LEAST = 12, NAMED = 30;
    /** A larger file is no poster: they come from the sites the add-ons name, at any size. */
    static final long POSTER_BYTES = 3_000_000;
    /** At most so many of a folder's lists are asked for, and after that (or when it failed) not again for an hour. */
    static final int LISTS = 3;
    static final long PAUSE_MS = 3_600_000L;
    /** So many walls stay on the TV, those seen last. */
    static final int KEEP = 40;
    /** What a folder without a wide picture has behind it, in place of a link. */
    static final String PLAIN = "plain:";

    /** A glow, by its edges in a copy of 96 by 54: 2 to 5 in a real one, 43 and up in a photo or a drawing (seen 30 Dec 2026). */
    static final int LOOK_W = 96, LOOK_H = 54, SHARP = 8;

    /** How sharp the sharpest edges are, all but the highest hundredth. */
    static float sharpness(int[] px, int w, int h) {
        float[] g = new float[(w - 1) * (h - 1)];
        int n = 0;
        for (int y = 1; y < h; y++) for (int x = 1; x < w; x++) {
            float here = light(px[y * w + x]);
            g[n++] = Math.abs(here - light(px[y * w + x - 1])) + Math.abs(here - light(px[(y - 1) * w + x]));
        }
        java.util.Arrays.sort(g);
        return g[(int) (n * .99f)];
    }

    private static float light(int c) { return .299f * ((c >> 16) & 255) + .587f * ((c >> 8) & 255) + .114f * (c & 255); }

    /** A film's poster without anybody's marks or key in it; null: this film is left out. */
    static String poster(Nuvio.Item it) {
        String imdb = Addons.imdbOf(it.imdbId);
        if (imdb != null) return "https://images.metahub.space/poster/medium/" + imdb + "/img";
        return Addons.publicArt(it.posterTall) ? Sizes.sized(it.posterTall, "w342") : null;
    }

    /** The posters of a folder's films: its lists take turns, in their own order, and each film counts once. */
    static List<String> posters(List<List<Nuvio.Item>> lists, int most) {
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        for (int i = 0, longest = 1; i < longest; i++) {
            for (List<Nuvio.Item> l : lists) {
                longest = Math.max(longest, l.size());
                String p = i < l.size() ? poster(l.get(i)) : null;
                if (p != null && out.size() < most) out.putIfAbsent(p, p);
            }
        }
        return new ArrayList<>(out.keySet());
    }

    /** The wide picture of a folder's first film that has one, for a folder with too few of them for a wall; null: none has. */
    static String film(List<List<Nuvio.Item>> lists) {
        for (List<Nuvio.Item> l : lists) for (Nuvio.Item it : l) {
            String wide = Addons.wideBackdrop(it);
            if (wide == null) wide = Addons.ownWide(it);
            if (wide != null && !wide.isEmpty()) return Img.sized(wide, HomeActivity.tmdbWallSize());
        }
        return null;
    }

    /**
     * The name of the wall made of these films on this glow, as wide as this. Known before anything is fetched, so a
     * poster that fails gives no other name, and other films never find an old wall. The glow's colour is in it: Home's
     * light takes that, not twenty mixed posters.
     */
    static String name(List<String> posters, String back, int width, Integer colour) {
        String of = PlaylistParser.fingerprint(String.join("\n", posters) + "\n" + (back == null ? PLAIN + V.BG : back) + "\n" + width);
        return of + (colour == null ? "_none" : String.format(java.util.Locale.ROOT, "_%06x", colour & 0xFFFFFF)) + ".jpg";
    }

    /** Whether this is the link of a wall, and the colour in its name (null: none). */
    static boolean is(String art) { return art != null && art.startsWith("file://") && art.contains("/" + DIR + "/"); }

    static Integer colour(String art) {
        int from = art.lastIndexOf('_'), to = art.lastIndexOf('.');
        try {
            return 0xFF000000 | Integer.parseInt(art.substring(from + 1, to), 16);
        } catch (RuntimeException none) {
            return null;
        }
    }

    // the wall as it was drawn, for a screen of 1920 by 1080
    static final int COLUMNS = 9, ROWS = 4;
    private static final float POSTER_W = 284, POSTER_H = 426, GAP = 16, ROUND = 16;
    private static final int[] DOWN = {-60, -210, -20, -170, -90, -230, -40, -60, -210};
    /** From the flat wall to the screen: it leans to the left and goes down a little to the right; nine numbers as Android's Matrix has them. */
    static final float[] TILT = {.865f, -.2997f, 122.3f, .0787f, .8889f, -439.1f, 0, 0, 1};
    /** From left to right: only a hint under the name, whole from two thirds on. From top to bottom: gone where the row is. */
    static final float[] ACROSS_AT = {0, .16f, .31f, .46f, .60f, .70f, 1}, ACROSS = {.07f, .15f, .27f, .60f, .92f, 1, 1};
    static final float[] DOWN_AT = {0, .44f, .65f, .80f, 1}, FADES = {1, 1, .45f, 0, 0};

    /** The first films where they show best: from two thirds across, in the second row. STEP, for 12 to 20 films: the same one is never near itself. */
    private static final int[] COLUMN_TURN = {8, 7, 6, 4, 3, 1, 0, 2, 5}, ROW_TURN = {2, 0, 1, 3}, STEP = {4, 9, 4, 4, 4, 4, 13, 14, 6};

    /** Which of {@code films} posters hangs there. */
    static int film(int column, int row, int films) { return (COLUMN_TURN[column] + STEP[films - LEAST] * ROW_TURN[row]) % films; }

    /** Where a poster hangs on the flat wall: its left and top. */
    static float[] place(int column, int row) { return new float[] {column * (POSTER_W + GAP), DOWN[column] + row * (POSTER_H + GAP)}; }

    /** Which files go once there are more than {@code keep}: the ones seen longest ago. */
    static List<File> old(File[] files, int keep) {
        List<File> all = new ArrayList<>();
        final Map<File, Long> seen = new HashMap<>();
        if (files != null) for (File f : files) {
            seen.put(f, f.lastModified());
            all.add(f);
        }
        all.sort((a, b) -> Long.compare(seen.get(b), seen.get(a)));
        return all.size() <= keep ? new ArrayList<>() : all.subList(keep, all.size());
    }

    // ------------------------------------------------------------------ what's known already

    private static final String DIR = "collage";
    /** One wall at a time. */
    private static final ExecutorService ONE = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            r.run();
        }, "collage");
        t.setDaemon(true);
        return t;
    });
    /** Folders not to be tried again until then ({@link SystemClock#elapsedRealtime}), by what's in them. */
    private static final Map<String, Long> LATER = new HashMap<>();

    private static File dir(Context c) { return new File(c.getFilesDir(), DIR); }

    /** What each wide picture was found to be, by its fingerprint: "" a real picture, "none" or a colour for a glow. */
    private static SharedPreferences looks(Context c) { return c.getSharedPreferences(DIR, Context.MODE_PRIVATE); }

    /** The collections went: so do their walls. */
    static void removeAll(Context c) {
        ONE.execute(() -> {
            File[] all = dir(c).listFiles();
            if (all != null) for (File f : all) f.delete();
            looks(c).edit().clear().apply();
            synchronized (LATER) { LATER.clear(); }
        });
    }

    /** A folder as it is now. */
    static final class Wall {
        private final Folders.Folder folder;
        private final int width;
        /** The folder keeps its own picture, or the glow it has; else null, or what's there at once: its wall, or its first film's picture. */
        boolean real;
        String ready;
        /** Its first film's picture. An add-on's link can have somebody's key in it: never in a log or a file's name. */
        private String film;
        /** What's behind it is known: a glow, with this colour. */
        private boolean seen;
        private Integer colour;
        private List<String> posters = new ArrayList<>();
        private final List<Addons.HomeList> unsaved = new ArrayList<>();

        private Wall(Folders.Folder f, int width) {
            folder = f;
            this.width = width;
        }

        private String id() {
            StringBuilder b = new StringBuilder(String.valueOf(folder.back));
            for (Folders.Source s : folder.lists) b.append('\n').append(s.addon).append('|').append(s.type).append('|').append(s.id).append('|').append(s.genre);
            return b.append('\n').append(String.join("\n", posters)).toString(); // opened meanwhile, with other films: tried again
        }

        private File file(Context c) { return new File(dir(c), name(posters.subList(0, Math.min(NAMED, posters.size())), folder.back, width, colour)); }
    }

    /** What's known of a folder, from this TV alone: nothing is asked for. Not on the main thread; null when it's gone. */
    static Wall look(Context c, String key, int width) {
        Folders.Folder f = Folders.folder(c, key);
        if (f == null) return null;
        Wall w = new Wall(f, width);
        String kept = f.back == null ? "none" : looks(c).getString(PlaylistParser.fingerprint(f.back), null);
        if (kept != null) seen(w, kept);
        if (w.real) return w;
        films(c, w);
        if (w.seen) find(c, w);
        return w;
    }

    private static void seen(Wall w, String kept) {
        w.seen = true;
        w.real = kept.isEmpty();
        w.colour = w.real || "none".equals(kept) ? null : colour("_" + kept + ".");
    }

    /** The films in the copies saved when the folder was opened, however old; and which lists have none. */
    private static void films(Context c, Wall w) {
        List<List<Nuvio.Item>> lists = new ArrayList<>();
        w.unsaved.clear();
        for (Folders.Source s : w.folder.lists) {
            Addons.HomeList h = Folders.list(c, s);
            if (h == null) continue; // its add-on isn't here, or wasn't read yet
            if (Addons.saved(c, h)) lists.add(Addons.shelfItems(c, h, false));
            else w.unsaved.add(h);
        }
        w.posters = posters(lists, NAMED);
        w.film = film(lists);
    }

    private static void find(Context c, Wall w) {
        File f = w.posters.size() < LEAST ? null : w.file(c);
        if (f != null && f.exists()) {
            f.setLastModified(System.currentTimeMillis()); // seen again: it stays
            w.ready = "file://" + f.getPath();
        } else if (f == null && w.unsaved.isEmpty() || !due(w.id(), SystemClock.elapsedRealtime())) {
            w.ready = w.film; // too few films, and no list left to ask; or no wall came of it a while ago
        }
    }

    // ------------------------------------------------------------------ making one

    /**
     * Makes the wall of a folder you rest on, and hands its link to {@code done} on the main thread; when there's none to
     * make, its first film's picture. {@code wanted} goes false when you move on: the rest is left then, and tried again another time.
     */
    static void make(Context c, Wall w, BooleanSupplier wanted, Consumer<String> done) {
        ONE.execute(() -> {
            if (!wanted.getAsBoolean() || !due(w.id(), SystemClock.elapsedRealtime())) return;
            try {
                String made = made(c, w, wanted);
                // as it is by now, with the films of the lists it just asked for; one whose add-ons weren't read yet asked for nothing
                if (made == null && wanted.getAsBoolean() && !w.real && !(w.posters.isEmpty() && w.unsaved.isEmpty())) later(w.id(), SystemClock.elapsedRealtime());
                String shows = made == null && w.seen && !w.real ? w.film : made;
                if (shows != null) U.MAIN.post(() -> { if (wanted.getAsBoolean()) done.accept(shows); });
            } catch (Throwable t) { // no memory, no room: the glow
                android.util.Log.w("VesperHome", "No wall for a folder: " + t.getClass().getSimpleName());
                later(w.id(), SystemClock.elapsedRealtime());
            }
        });
    }

    static boolean due(String id, long now) {
        synchronized (LATER) {
            Long at = LATER.get(id);
            return at == null || now >= at;
        }
    }

    static void later(String id, long now) {
        synchronized (LATER) { LATER.put(id, now + PAUSE_MS); }
    }

    private static String made(Context c, Wall w, BooleanSupplier wanted) throws Exception {
        Bitmap glow = null;
        if (w.folder.back != null) {
            glow = Img.loadSync(c, w.folder.back, HomeActivity.WALL_W); // on its way to the screen too: asked for once
            if (glow == null) return null;
            if (!w.seen) {
                Integer colour = ArtColor.extract(glow);
                String kept = sharpness(small(glow), LOOK_W, LOOK_H) >= SHARP ? "" : colour == null ? "none" : String.format(java.util.Locale.ROOT, "%06x", colour & 0xFFFFFF);
                looks(c).edit().putString(PlaylistParser.fingerprint(w.folder.back), kept).apply();
                seen(w, kept);
            }
            if (w.real) return null;
        }
        if (w.posters.size() < MOST && !w.unsaved.isEmpty()) {
            int asked = 0;
            for (Addons.HomeList h : w.unsaved) {
                if (asked++ == LISTS || !wanted.getAsBoolean()) break;
                Addons.shelfItems(c, h, true); // kept, as when you open the folder
                if (!h.answered) break;
            }
            films(c, w);
        }
        if (w.posters.size() < LEAST || !wanted.getAsBoolean()) return null;
        find(c, w);
        if (w.ready != null) return w.ready;
        List<File> art = new ArrayList<>();
        for (int i = 0; i < w.posters.size(); i++) {
            // enough, or too few left to come to enough
            if (art.size() == MOST || art.size() + w.posters.size() - i < LEAST || !wanted.getAsBoolean()) break;
            File f = Img.saved(c, w.posters.get(i), POSTER_BYTES);
            if (f != null && whole(f)) art.add(f);
        }
        if (art.size() < LEAST || !wanted.getAsBoolean()) return null;
        Bitmap wall = draw(art, glow, w.width, wanted);
        if (wall == null) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream(400_000);
        wall.compress(Bitmap.CompressFormat.JPEG, 92, out);
        wall.recycle();
        dir(c).mkdirs();
        Whole.write(w.file(c), out.toByteArray());
        for (File f : old(dir(c).listFiles(), KEEP)) f.delete();
        find(c, w);
        return w.ready;
    }

    /** A picture, and an upright one: a wide one or a square isn't a poster. */
    private static boolean whole(File f) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        return o.outWidth >= 100 && o.outHeight > o.outWidth * 1.2f;
    }

    /** Halved until it's nearly there: shrunk in one go, a glow's fine grain would count as edges. */
    private static int[] small(Bitmap b) {
        Bitmap at = b;
        for (int w = b.getWidth() / 2, h = b.getHeight() / 2; w >= LOOK_W && h >= LOOK_H; w /= 2, h /= 2) at = shrunk(at, w, h, b);
        at = shrunk(at, LOOK_W, LOOK_H, b);
        int[] px = new int[LOOK_W * LOOK_H];
        at.getPixels(px, 0, LOOK_W, 0, 0, LOOK_W, LOOK_H);
        if (at != b) at.recycle();
        return px;
    }

    private static Bitmap shrunk(Bitmap from, int w, int h, Bitmap keep) {
        Bitmap to = Bitmap.createScaledBitmap(from, w, h, true);
        if (to != from && from != keep) from.recycle();
        return to;
    }

    /** The posters on the glow; each is read, hung in all its places and let go again before the next. Null: not wanted any more. */
    private static Bitmap draw(List<File> art, Bitmap glow, int width, BooleanSupplier wanted) {
        int height = width * 9 / 16;
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(V.BG);
        if (glow != null) canvas.drawPaint(shader(new Paint(Paint.FILTER_BITMAP_FLAG), glowOver(glow, width, height)));
        Matrix tilt = new Matrix();
        tilt.setValues(TILT);
        canvas.save();
        canvas.scale(width / 1920f, width / 1920f);
        canvas.concat(tilt);
        Paint gaps = new Paint();
        gaps.setColor(0x73000000); // the posters' shadow between them
        canvas.drawRect(-200, -400, 3000, 2000, gaps);
        ColorMatrix dim = new ColorMatrix(), less = new ColorMatrix();
        dim.setScale(.9f, .9f, .9f, 1);
        less.setSaturation(.92f);
        dim.postConcat(less);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(new ColorMatrixColorFilter(dim));
        RectF r = new RectF();
        Matrix fit = new Matrix();
        for (int i = 0; i < art.size(); i++) {
            if (!wanted.getAsBoolean()) {
                out.recycle();
                return null;
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(art.get(i).getPath(), o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= POSTER_W * width / 1920) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeFile(art.get(i).getPath(), o);
            if (b == null && !art.get(i).exists()) { // tidied away meanwhile: no wall with holes in it, that would stay
                out.recycle();
                return null;
            }
            if (b == null) continue; // cut off: its places show the glow
            BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float zoom = Math.max(POSTER_W / b.getWidth(), POSTER_H / b.getHeight());
            for (int col = 0; col < COLUMNS; col++) for (int row = 0; row < ROWS; row++) {
                if (film(col, row, art.size()) != i) continue;
                float[] at = place(col, row);
                fit.setScale(zoom, zoom);
                fit.postTranslate(at[0] + (POSTER_W - b.getWidth() * zoom) / 2, at[1] + (POSTER_H - b.getHeight() * zoom) / 2);
                s.setLocalMatrix(fit);
                r.set(at[0], at[1], at[0] + POSTER_W, at[1] + POSTER_H);
                canvas.drawRoundRect(r, ROUND, ROUND, shader(p, s));
            }
            b.recycle();
        }
        canvas.restore();
        // and what's behind them comes back over it, most at the left and at the bottom
        for (boolean across : new boolean[] {true, false}) {
            float[] at = across ? ACROSS_AT : DOWN_AT, shows = across ? ACROSS : FADES;
            int[] colours = new int[at.length];
            for (int i = 0; i < at.length; i++) colours[i] = Math.round(255 * (1 - shows[i])) << 24 | V.BG & 0xFFFFFF;
            Shader hides = new LinearGradient(0, 0, across ? width : 0, across ? 0 : height, colours, at, Shader.TileMode.CLAMP);
            Paint over = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            canvas.drawPaint(shader(over, glow == null ? hides : new ComposeShader(glowOver(glow, width, height), hides, PorterDuff.Mode.DST_IN)));
        }
        return out;
    }

    private static Paint shader(Paint p, Shader s) {
        p.setShader(s);
        return p;
    }

    /** The glow over the whole picture, as Home shows it. */
    private static Shader glowOver(Bitmap glow, int width, int height) {
        BitmapShader s = new BitmapShader(glow, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        float zoom = Math.max(width / (float) glow.getWidth(), height / (float) glow.getHeight());
        Matrix m = new Matrix();
        m.setScale(zoom, zoom);
        m.postTranslate((width - glow.getWidth() * zoom) / 2, (height - glow.getHeight() * zoom) / 2);
        s.setLocalMatrix(m);
        return s;
    }

    /** Behind a folder without any wide picture: the theme's own dark. */
    static Bitmap plainPicture() {
        Bitmap b = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888);
        b.eraseColor(V.BG);
        return b;
    }
}
