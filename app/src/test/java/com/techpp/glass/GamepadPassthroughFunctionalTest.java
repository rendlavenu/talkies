package com.techpp.glass;

import android.view.InputDevice;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Functional verification of GamepadPassthrough logic.
 * Validates bitmask evaluation for gamepads/joysticks and configuration constants.
 */
public class GamepadPassthroughFunctionalTest {

    @Test
    public void testGamepadSourceBitmaskIdentification() {
        // A true controller provides both gamepad buttons and joystick axes
        int fullGamepad = InputDevice.SOURCE_GAMEPAD | InputDevice.SOURCE_JOYSTICK;
        assertTrue("Device with GAMEPAD and JOYSTICK sources must be identified as gamepad",
                GamepadPassthrough.isGamepad(fullGamepad));

        // Mixed with additional sources like dpad or keyboard
        int compositeGamepad = fullGamepad | InputDevice.SOURCE_KEYBOARD | InputDevice.SOURCE_DPAD;
        assertTrue("Composite controller must be identified as gamepad",
                GamepadPassthrough.isGamepad(compositeGamepad));

        // Missing joystick
        int onlyGamepadButtons = InputDevice.SOURCE_GAMEPAD | InputDevice.SOURCE_KEYBOARD;
        assertFalse("Source missing JOYSTICK flag should not trigger gamepad passthrough",
                GamepadPassthrough.isGamepad(onlyGamepadButtons));

        // Missing gamepad buttons
        int onlyJoystick = InputDevice.SOURCE_JOYSTICK;
        assertFalse("Source missing GAMEPAD flag should not trigger gamepad passthrough",
                GamepadPassthrough.isGamepad(onlyJoystick));

        // TV Remote or standard keyboard
        int standardKeyboard = InputDevice.SOURCE_KEYBOARD | InputDevice.SOURCE_DPAD;
        assertFalse("Standard remote/keyboard must NOT be identified as gamepad",
                GamepadPassthrough.isGamepad(standardKeyboard));

        // Zero / none
        assertFalse("Empty source mask must not be identified as gamepad",
                GamepadPassthrough.isGamepad(0));
    }

    @Test
    public void testPauseDurationConstant() {
        assertEquals("Volume passthrough pause duration must be 4000ms",
                4000L, GamepadPassthrough.PAUSE_MS);
    }
}
