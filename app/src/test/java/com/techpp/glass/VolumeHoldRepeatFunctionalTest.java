package com.techpp.glass;

import android.media.AudioManager;
import android.view.KeyEvent;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Functional unit tests for continuous volume adjustment during remote key hold.
 * Simulates real key event streams (ACTION_DOWN, repeat sequences, timer cycles, ACTION_UP)
 * and asserts exact AudioManager.STREAM_MUSIC dispatching without requiring Robolectric.
 */
public class VolumeHoldRepeatFunctionalTest {

    static class AdjustmentRecord {
        final int stream;
        final int direction;
        final int flags;

        AdjustmentRecord(int stream, int direction, int flags) {
            this.stream = stream;
            this.direction = direction;
            this.flags = flags;
        }
    }

    static class ScheduledTask {
        final Runnable runnable;
        final long delayMillis;

        ScheduledTask(Runnable runnable, long delayMillis) {
            this.runnable = runnable;
            this.delayMillis = delayMillis;
        }
    }

    private List<AdjustmentRecord> adjustments;
    private List<ScheduledTask> scheduledTasks;
    private List<Runnable> removedTasks;
    private VolumeHoldController controller;

    @Before
    public void setUp() {
        adjustments = new ArrayList<>();
        scheduledTasks = new ArrayList<>();
        removedTasks = new ArrayList<>();

        VolumeHoldController.AudioAdjuster adjuster = (stream, direction, flags) ->
                adjustments.add(new AdjustmentRecord(stream, direction, flags));

        VolumeHoldController.DelayScheduler scheduler = new VolumeHoldController.DelayScheduler() {
            @Override
            public void postDelayed(Runnable r, long delayMillis) {
                scheduledTasks.add(new ScheduledTask(r, delayMillis));
            }

            @Override
            public void removeCallbacks(Runnable r) {
                removedTasks.add(r);
                scheduledTasks.removeIf(task -> task.runnable == r);
            }
        };

        controller = new VolumeHoldController(adjuster, scheduler);
    }

    @Test
    public void testTargetStreamIsStrictlyMusic() {
        assertEquals("TV audio output must strictly target STREAM_MUSIC (stream 3)",
                AudioManager.STREAM_MUSIC, VolumeHoldController.TARGET_STREAM);
    }

    @Test
    public void testVolumeUpInitialPressDispatchesImmediatelyAndSchedulesRepeat() {
        boolean consumed = controller.onKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP, 0);

        assertTrue("Volume key event must be consumed", consumed);
        assertEquals("Initial DOWN must trigger exactly one audio adjustment", 1, adjustments.size());
        assertEquals("Stream must be STREAM_MUSIC", AudioManager.STREAM_MUSIC, adjustments.get(0).stream);
        assertEquals("Direction must be ADJUST_RAISE", AudioManager.ADJUST_RAISE, adjustments.get(0).direction);
        assertEquals("Flags must include FLAG_SHOW_UI", AudioManager.FLAG_SHOW_UI, adjustments.get(0).flags);

        assertTrue("Controller must be in active repeat state", controller.isActive());
        assertEquals("Must schedule repeat runnable and watchdog", 2, scheduledTasks.size());
        assertEquals("Initial repeat delay must match INITIAL_DELAY_MS",
                VolumeHoldController.INITIAL_DELAY_MS, scheduledTasks.get(0).delayMillis);
        assertEquals("Watchdog delay must match WATCHDOG_TIMEOUT_MS",
                VolumeHoldController.WATCHDOG_TIMEOUT_MS, scheduledTasks.get(1).delayMillis);
    }

    @Test
    public void testVolumeDownInitialPressDispatchesLower() {
        boolean consumed = controller.onKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN, 0);

        assertTrue("Volume key event must be consumed", consumed);
        assertEquals(1, adjustments.size());
        assertEquals(AudioManager.ADJUST_LOWER, adjustments.get(0).direction);
    }

    @Test
    public void testSyntheticRepeatLoopExecutesAndReschedulesAt60ms() {
        controller.onKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP, 0);

        ScheduledTask initialTask = scheduledTasks.get(0);
        Runnable repeatRunnable = initialTask.runnable;

        // Simulate 1st timer tick
        repeatRunnable.run();
        assertEquals("Repeat tick 1 must execute another volume raise", 2, adjustments.size());
        assertEquals(AudioManager.ADJUST_RAISE, adjustments.get(1).direction);

        // Verify reschedulation with REPEAT_INTERVAL_MS (60ms)
        ScheduledTask rescheduledTask = scheduledTasks.get(scheduledTasks.size() - 1);
        assertEquals(VolumeHoldController.REPEAT_INTERVAL_MS, rescheduledTask.delayMillis);

        // Simulate 2nd timer tick
        rescheduledTask.runnable.run();
        assertEquals("Repeat tick 2 must execute a third volume raise", 3, adjustments.size());
    }

    @Test
    public void testHardwareRepeatEventsStepVolume() {
        controller.onKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP, 0);
        assertEquals(1, adjustments.size());

        // Hardware repeat count 1
        boolean consumed1 = controller.onKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP, 1);
        assertTrue(consumed1);
        assertEquals("Hardware repeat event 1 must step volume", 2, adjustments.size());

        // Hardware repeat count 2
        boolean consumed2 = controller.onKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP, 2);
        assertTrue(consumed2);
        assertEquals("Hardware repeat event 2 must step volume", 3, adjustments.size());
    }

    @Test
    public void testKeyUpCancelsRepeatAndWatchdog() {
        controller.onKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP, 0);
        assertTrue(controller.isActive());

        boolean consumed = controller.onKey(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_UP, 0);
        assertTrue(consumed);
        assertFalse("Controller must be inactive after KEY_UP", controller.isActive());
        assertTrue("Watchdog and repeat callbacks must be removed", removedTasks.size() >= 2);
    }

    @Test
    public void testOtherKeyCancelsVolumeRepeatWithoutConsuming() {
        controller.onKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP, 0);
        assertTrue(controller.isActive());

        boolean consumed = controller.onKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0);

        assertFalse("Non-volume keys must not be consumed by VolumeHoldController", consumed);
        assertFalse("Controller repeat must be cancelled when user presses another key", controller.isActive());
    }

    @Test
    public void testCancelStopsFutureRuns() {
        controller.onKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP, 0);

        controller.cancel();
        assertFalse(controller.isActive());
        assertEquals("Only the initial press occurred before cancellation", 1, adjustments.size());
    }
}
