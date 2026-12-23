package com.limelight.binding.input.capture;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * One main-thread capture window. A request may be silently ignored while Android
 * is switching the focused display, even if the app already has window focus.
 */
final class PointerCaptureRetry implements Runnable {
    private static final int[] ATTEMPT_OFFSETS_MS = {0, 500, 1500, 3000};
    private static final int FOCUS_DELAY_MS = 500;

    interface Scheduler {
        long now();
        void postAtTime(Runnable action, long time);
        void removeCallbacks(Runnable action);
    }

    interface Request {
        void request(int attempt);
    }

    private final Scheduler scheduler;
    private final Request request;
    private long firstAttemptAt;
    private int nextAttempt = ATTEMPT_OFFSETS_MS.length;

    PointerCaptureRetry(Request request) {
        this(new Scheduler() {
            private final Handler handler = new Handler(Looper.getMainLooper());

            public long now() { return SystemClock.uptimeMillis(); }
            public void postAtTime(Runnable action, long time) { handler.postAtTime(action, time); }
            public void removeCallbacks(Runnable action) { handler.removeCallbacks(action); }
        }, request);
    }

    PointerCaptureRetry(Scheduler scheduler, Request request) {
        this.scheduler = scheduler;
        this.request = request;
    }

    void start(boolean afterFocusGain) {
        cancel();
        nextAttempt = 0;
        firstAttemptAt = scheduler.now();
        if (afterFocusGain) {
            firstAttemptAt += FOCUS_DELAY_MS;
            scheduler.postAtTime(this, firstAttemptAt);
        } else {
            run();
        }
    }

    void cancel() {
        scheduler.removeCallbacks(this);
        nextAttempt = ATTEMPT_OFFSETS_MS.length;
    }

    void onCaptureChanged(boolean captured) {
        scheduler.removeCallbacks(this);
        // Never reset the budget on success/loss. Only resume unused slots in
        // the original window, so we won't keep fighting a system release.
        if (!captured) {
            scheduleNext();
        }
    }

    @Override
    public void run() {
        if (nextAttempt >= ATTEMPT_OFFSETS_MS.length) {
            return;
        }
        int attempt = nextAttempt++;
        // Arm first so that even an immediate success or cancellation wins.
        scheduleNext();
        request.request(attempt);
    }

    private void scheduleNext() {
        long now = scheduler.now();
        while (nextAttempt < ATTEMPT_OFFSETS_MS.length) {
            long at = firstAttemptAt + ATTEMPT_OFFSETS_MS[nextAttempt];
            if (at > now) {
                scheduler.postAtTime(this, at);
                return;
            }
            nextAttempt++;
        }
    }
}
