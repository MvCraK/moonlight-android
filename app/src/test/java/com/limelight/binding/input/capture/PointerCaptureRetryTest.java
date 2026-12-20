package com.limelight.binding.input.capture;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class PointerCaptureRetryTest {
    private static final class FakeScheduler implements PointerCaptureRetry.Scheduler {
        long time;
        long due;
        Runnable pending;

        @Override
        public long now() {
            return time;
        }

        @Override
        public void postAtTime(Runnable action, long at) {
            assertNull("Only one capture attempt may be pending", pending);
            pending = action;
            due = at;
        }

        @Override
        public void removeCallbacks(Runnable action) {
            if (pending == action) {
                pending = null;
            }
        }

        void advanceTo(long end) {
            while (pending != null && due <= end) {
                time = due;
                Runnable action = pending;
                pending = null;
                action.run();
            }
            time = end;
        }
    }

    private final FakeScheduler clock = new FakeScheduler();
    private final List<Long> requests = new ArrayList<>();
    private final PointerCaptureRetry retry = new PointerCaptureRetry(clock, attempt -> requests.add(clock.now()));

    @Test
    public void silentlyIgnoredRequestRetriesThreeTimesWithoutDeviceEvents() {
        retry.start(false);
        clock.advanceTo(10000);
        assertEquals(Arrays.asList(0L, 500L, 1500L, 3000L), requests);
        assertNull(clock.pending);
    }

    @Test
    public void successImmediatelyRemovesPendingRetryAndLateLossDoesNotReacquire() {
        retry.start(false);
        clock.advanceTo(550);
        retry.onCaptureChanged(true);
        assertNull(clock.pending);
        clock.advanceTo(4000);
        retry.onCaptureChanged(false);
        assertNull(clock.pending);
        assertEquals(Arrays.asList(0L, 500L), requests);
    }

    @Test
    public void earlyLossUsesRemainingSlotsWithoutResettingTheWindow() {
        retry.start(false);
        retry.onCaptureChanged(true);
        clock.advanceTo(900);
        retry.onCaptureChanged(false);
        clock.advanceTo(1600);
        retry.onCaptureChanged(true);
        retry.onCaptureChanged(false);
        clock.advanceTo(3000);
        retry.onCaptureChanged(true);
        retry.onCaptureChanged(false);
        assertEquals(Arrays.asList(0L, 1500L, 3000L), requests);
        assertNull(clock.pending);
    }

    @Test
    public void explicitReleaseCancelsEvenIfTheSystemReportsLossLater() {
        retry.start(false);
        clock.advanceTo(100);
        retry.cancel();
        retry.onCaptureChanged(false);
        clock.advanceTo(4000);
        assertEquals(Arrays.asList(0L), requests);
        assertNull(clock.pending);
    }

    @Test
    public void regainedFocusStartsOneFreshWindowAfterExistingDelay() {
        retry.start(false);
        clock.advanceTo(100);
        retry.cancel();
        clock.advanceTo(200);
        retry.start(true);
        clock.advanceTo(699);
        assertEquals(Arrays.asList(0L), requests);
        clock.advanceTo(4000);
        assertEquals(Arrays.asList(0L, 700L, 1200L, 2200L, 3700L), requests);
        assertNull(clock.pending);
    }

    @Test
    public void replacementDoesNotLeaveStaleCallbacks() {
        retry.start(true);
        clock.advanceTo(150);
        retry.start(false);
        clock.advanceTo(700);
        retry.onCaptureChanged(true);
        assertEquals(Arrays.asList(150L, 650L), requests);
        assertNull(clock.pending);
    }
}
