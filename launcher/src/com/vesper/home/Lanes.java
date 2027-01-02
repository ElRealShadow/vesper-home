package com.vesper.home;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Work off the main thread, where one job that goes wrong is only that job. Until now an answer nobody had expected, or too
 * little memory for one picture, ended the whole Home screen from there. What went wrong is counted for the bug report.
 * Plain Java, for the host checks.
 */
final class Lanes extends ThreadPoolExecutor {
    private static int lost;
    private static String last = "";

    private Lanes(int n, BlockingQueue<Runnable> queue, ThreadFactory threads, RejectedExecutionHandler full) {
        super(n, n, 0L, TimeUnit.MILLISECONDS, queue, threads, full);
    }

    static ExecutorService of(int n) { return of(n, Executors.defaultThreadFactory()); }

    static ExecutorService of(int n, ThreadFactory threads) { return new Lanes(n, new LinkedBlockingQueue<Runnable>(), threads, new AbortPolicy()); }

    /** One at a time, and only the newest waits. */
    static Lanes newest() {
        return new Lanes(1, new java.util.concurrent.ArrayBlockingQueue<Runnable>(1), Executors.defaultThreadFactory(), new DiscardOldestPolicy());
    }

    @Override public void execute(Runnable job) {
        super.execute(safe(job, null));
    }

    /**
     * {@code job}, without its fault going any further; {@code after} runs then, for whoever waits for it: a screen
     * mustn't think for good that something is still on its way.
     */
    static Runnable safe(Runnable job, Runnable after) {
        return () -> {
            try {
                job.run();
            } catch (Throwable t) {
                note(t);
                if (after != null) try {
                    after.run();
                } catch (Throwable again) {
                    note(again);
                }
            }
        };
    }

    /** The kind of fault and its place in Vesper's code, never its message: that can hold a link or a title. */
    static void note(Throwable t) {
        String at = CrashGuard.where(t);
        synchronized (Lanes.class) {
            lost++;
            last = at;
        }
        try {
            android.util.Log.w("VesperHome", "a job went wrong: " + at);
        } catch (Throwable ignored) {} // the host checks have no Log
    }

    /** For the bug report: "2, last NullPointerException at Art.of:120"; "" when nothing went wrong since Vesper started. */
    static synchronized String told() { return lost == 0 ? "" : lost + ", last " + last; }
}
