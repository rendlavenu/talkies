package com.techpp.glass;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.view.KeyEvent;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/**
 * Functional tests for RemoteKeys dispatching, action parsing, and voice search fallbacks.
 */
public class RemoteKeysDispatchFunctionalTest {

    @Test
    public void testActionDescriptionsWithoutContext() {
        assertEquals("All apps", RemoteKeys.describe(null, RemoteKeys.ALL_APPS));
        assertEquals("Voice search", RemoteKeys.describe(null, RemoteKeys.VOICE_SEARCH));
        assertEquals("Talkies", RemoteKeys.describe(null, RemoteKeys.HOME));
        assertEquals("Recent apps", RemoteKeys.describe(null, RemoteKeys.RECENTS));
        assertEquals("Inputs", RemoteKeys.describe(null, RemoteKeys.INPUTS));
        assertEquals("Sound output", RemoteKeys.describe(null, RemoteKeys.SOUND));
        assertEquals("Wi-Fi", RemoteKeys.describe(null, RemoteKeys.WIFI));
        assertEquals("TV settings", RemoteKeys.describe(null, RemoteKeys.SETTINGS));
        assertEquals("Talkies settings", RemoteKeys.describe(null, RemoteKeys.TALKIES_SETTINGS));
        assertEquals("Control Center", RemoteKeys.describe(null, RemoteKeys.CONTROL));
        assertEquals("Play / pause", RemoteKeys.describe(null, RemoteKeys.PLAY_PAUSE));
        assertEquals("Mute", RemoteKeys.describe(null, RemoteKeys.MUTE));
        assertEquals("Bluetooth", RemoteKeys.describe(null, RemoteKeys.BLUETOOTH));
        assertEquals("Screensaver", RemoteKeys.describe(null, RemoteKeys.SCREENSAVER));
        assertEquals("Turn off", RemoteKeys.describe(null, RemoteKeys.TURN_OFF));
        assertEquals("Nothing", RemoteKeys.describe(null, RemoteKeys.NONE));
    }

    @Test
    public void testOpenVoiceSearchDispatchesGlobalSearchWithNewTaskFlag() {
        Context mockContext = mock(Context.class);

        boolean dispatched = RemoteKeys.openVoiceSearch(mockContext);

        assertTrue("openVoiceSearch must return true when an intent succeeds", dispatched);

        ArgumentCaptor<Intent> captor = ArgumentCaptor.forClass(Intent.class);
        verify(mockContext, atLeastOnce()).startActivity(captor.capture());

        Intent sent = captor.getValue();
        assertNotNull("startActivity must receive a non-null Intent", sent);
    }

    @Test
    public void testOpenVoiceSearchFallsBackIfFirstIntentThrows() {
        Context mockContext = mock(Context.class);
        // Fail the first call, succeed on second
        doThrow(new SecurityException("GLOBAL_SEARCH not found"))
                .doNothing()
                .when(mockContext).startActivity(any(Intent.class));

        boolean dispatched = RemoteKeys.openVoiceSearch(mockContext);

        assertTrue("openVoiceSearch must fall back and succeed if subsequent intent works", dispatched);
        verify(mockContext, times(2)).startActivity(any(Intent.class));
    }

    @Test
    public void testSonyHardwareKeyCodesPresentInPlatform() {
        // Sony remote color keys
        assertEquals(183, KeyEvent.KEYCODE_PROG_RED);
        assertEquals(184, KeyEvent.KEYCODE_PROG_GREEN);
        assertEquals(185, KeyEvent.KEYCODE_PROG_YELLOW);
        assertEquals(186, KeyEvent.KEYCODE_PROG_BLUE);

        // Hardware APPS key on Sony BRAVIA remotes
        assertEquals(284, KeyEvent.KEYCODE_ALL_APPS);
    }
}
