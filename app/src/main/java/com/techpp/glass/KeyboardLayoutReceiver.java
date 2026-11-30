package com.techpp.glass;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * BroadcastReceiver answering android.hardware.input.action.QUERY_KEYBOARD_LAYOUTS.
 * Exposes the Sony BRAVIA remote overlay keyboard layout to Android's InputManagerService.
 */
public class KeyboardLayoutReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        // Query handled automatically by framework through manifest meta-data
    }
}
