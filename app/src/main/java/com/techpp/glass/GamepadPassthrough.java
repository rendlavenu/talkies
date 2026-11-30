package com.techpp.glass;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.input.InputManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.InputDevice;

/**
 * Controller latency and key filtering optimizer.
 * Suspends SleepService key filtering while a game controller (Xbox, PS4/PS5, 8BitDo)
 * is connected, allowing zero-latency raw input for Steam Link, Moonlight, and emulators.
 * Also provides volume pause functionality to let hardware volume repeat run natively.
 */
final class GamepadPassthrough extends BroadcastReceiver implements InputManager.InputDeviceListener, Runnable {
    private static final String TAG = "GlassGamepad";
    static final long PAUSE_MS = 4000;

    private final SleepService service;
    private final InputManager inputManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean active;
    private boolean volumePauseActive;

    GamepadPassthrough(SleepService service) {
        this.service = service;
        this.inputManager = (InputManager) service.getSystemService(Context.INPUT_SERVICE);
    }

    void start() {
        if (inputManager != null) {
            inputManager.registerInputDeviceListener(this, handler);
        }
        try {
            service.registerReceiver(this, new IntentFilter("android.media.VOLUME_CHANGED_ACTION"));
        } catch (Exception e) {
            Log.w(TAG, "Cannot register volume receiver: " + e);
        }
        active = true;
        evaluate();
    }

    void stop() {
        if (!active) return;
        active = false;
        if (inputManager != null) {
            inputManager.unregisterInputDeviceListener(this);
        }
        try {
            service.unregisterReceiver(this);
        } catch (Exception ignored) {
        }
        handler.removeCallbacks(this);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        // Pauses key filtering for PAUSE_MS after a volume change
        volumePauseActive = true;
        handler.removeCallbacks(this);
        handler.postDelayed(this, PAUSE_MS);
        applyFilterState(false);
    }

    /** Called when the volume pause period expires */
    @Override
    public void run() {
        volumePauseActive = false;
        evaluate();
    }

    /** A gamepad has both SOURCE_GAMEPAD and SOURCE_JOYSTICK bits set. */
    static boolean isGamepad(int sources) {
        return (sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                && (sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }

    boolean isGamepadConnected() {
        if (inputManager == null) return false;
        for (int id : inputManager.getInputDeviceIds()) {
            InputDevice device = inputManager.getInputDevice(id);
            if (device != null && !device.isVirtual() && isGamepad(device.getSources())) {
                return true;
            }
        }
        return false;
    }

    void evaluate() {
        boolean gamepad = isGamepadConnected();
        boolean shouldFilter = !gamepad && !volumePauseActive && SleepService.watchButtons(service);
        applyFilterState(shouldFilter);
    }

    private void applyFilterState(boolean enableFilter) {
        AccessibilityServiceInfo info = service.getServiceInfo();
        if (info == null) return;
        boolean currentFiltering = (info.flags & AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS) != 0;
        if (currentFiltering == enableFilter) return;

        if (enableFilter) {
            info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
            Log.i(TAG, "Restored key event filtering");
        } else {
            info.flags &= ~AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
            Log.i(TAG, "Suspended key event filtering (gamepad/volume passthrough active)");
        }
        service.setServiceInfo(info);
    }

    @Override
    public void onInputDeviceAdded(int deviceId) {
        evaluate();
    }

    @Override
    public void onInputDeviceRemoved(int deviceId) {
        evaluate();
    }

    @Override
    public void onInputDeviceChanged(int deviceId) {
        evaluate();
    }
}
