package com.techpp.glass;

import android.media.AudioManager;
import android.view.KeyEvent;

/**
 * Controller for continuous volume adjustment during remote key hold.
 * Bypasses Android's AccessibilityInputFilter autorepeat suppression on Android TV
 * and Sony BRAVIA remotes.
 */
class VolumeHoldController {

    static final int INITIAL_DELAY_MS = 220;
    static final int REPEAT_INTERVAL_MS = 60;
    static final int WATCHDOG_TIMEOUT_MS = 10000;
    static final int TARGET_STREAM = AudioManager.STREAM_MUSIC;

    interface AudioAdjuster {
        void adjust(int stream, int direction, int flags);
    }

    interface DelayScheduler {
        void postDelayed(Runnable r, long delayMillis);
        void removeCallbacks(Runnable r);
    }

    private final AudioAdjuster adjuster;
    private final DelayScheduler scheduler;
    Runnable volumeRepeat;
    private final Runnable volumeWatchdog = this::cancel;
    private int activeDirection = 0;

    VolumeHoldController(AudioAdjuster adjuster, DelayScheduler scheduler) {
        this.adjuster = adjuster;
        this.scheduler = scheduler;
    }

    boolean onKeyEvent(KeyEvent event) {
        if (event == null) return false;
        return onKey(event.getAction(), event.getKeyCode(), event.getRepeatCount());
    }

    boolean onKey(int action, int code, int repeat) {
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (isActive()) {
                cancel();
            }
            return false;
        }

        final int dir = code == KeyEvent.KEYCODE_VOLUME_UP ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;

        if (action == KeyEvent.ACTION_DOWN) {
            activeDirection = dir;
            // Immediate adjustment on first press or hardware repeat
            adjuster.adjust(TARGET_STREAM, dir, AudioManager.FLAG_SHOW_UI);

            if (repeat == 0) {
                cancel();
                activeDirection = dir;
                volumeRepeat = new Runnable() {
                    @Override public void run() {
                        adjuster.adjust(TARGET_STREAM, activeDirection, AudioManager.FLAG_SHOW_UI);
                        scheduler.postDelayed(this, REPEAT_INTERVAL_MS);
                    }
                };
                scheduler.postDelayed(volumeRepeat, INITIAL_DELAY_MS);
                scheduler.postDelayed(volumeWatchdog, WATCHDOG_TIMEOUT_MS);
            }
        } else if (action == KeyEvent.ACTION_UP) {
            cancel();
        }
        return true;
    }

    void cancel() {
        if (volumeRepeat != null) {
            scheduler.removeCallbacks(volumeRepeat);
            volumeRepeat = null;
        }
        scheduler.removeCallbacks(volumeWatchdog);
        activeDirection = 0;
    }

    boolean isActive() {
        return volumeRepeat != null;
    }
}
