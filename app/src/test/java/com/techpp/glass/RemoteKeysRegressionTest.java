package com.techpp.glass;

import android.view.KeyEvent;
import org.junit.Test;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import static org.junit.Assert.*;

/**
 * Regression guard for hardware button mapping and RemoteKeys action strings.
 * Ensures hardware APPS key (178), voice search keys (84, 219, 231), and action IDs
 * cannot be accidentally removed or altered during future refactoring.
 */
public class RemoteKeysRegressionTest {

    private static File findSource(String relativePath) {
        File f1 = new File(relativePath);
        if (f1.exists()) return f1;
        File f2 = new File("app/" + relativePath);
        if (f2.exists()) return f2;
        throw new IllegalStateException("Cannot find source file: " + relativePath);
    }

    private static String readSource(String relativePath) throws IOException {
        File file = findSource(relativePath);
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    @Test
    public void testActionConstants() {
        assertEquals("all_apps", RemoteKeys.ALL_APPS);
        assertEquals("voice_search", RemoteKeys.VOICE_SEARCH);
        assertEquals("home", RemoteKeys.HOME);
        assertEquals("inputs", RemoteKeys.INPUTS);
        assertEquals("recents", RemoteKeys.RECENTS);
        assertEquals("tv_settings", RemoteKeys.SETTINGS);
        assertEquals("talkies_settings", RemoteKeys.TALKIES_SETTINGS);
        assertEquals("control", RemoteKeys.CONTROL);
        assertEquals("wifi", RemoteKeys.WIFI);
        assertEquals("bluetooth", RemoteKeys.BLUETOOTH);
        assertEquals("sound", RemoteKeys.SOUND);
        assertEquals("previous", RemoteKeys.PREVIOUS);
        assertEquals("resume", RemoteKeys.RESUME);
        assertEquals("play_pause", RemoteKeys.PLAY_PAUSE);
        assertEquals("mute", RemoteKeys.MUTE);
        assertEquals("screensaver", RemoteKeys.SCREENSAVER);
        assertEquals("turn_off", RemoteKeys.TURN_OFF);
        assertEquals("none", RemoteKeys.NONE);
    }

    @Test
    public void testActionDescriptions() {
        // describe() without context-dependent input name lookup
        assertEquals("All apps", RemoteKeys.describe(null, RemoteKeys.ALL_APPS));
        assertEquals("Voice search", RemoteKeys.describe(null, RemoteKeys.VOICE_SEARCH));
        assertEquals("Talkies", RemoteKeys.describe(null, RemoteKeys.HOME));
        assertEquals("Recent apps", RemoteKeys.describe(null, RemoteKeys.RECENTS));
        assertEquals("Inputs", RemoteKeys.describe(null, RemoteKeys.INPUTS));
        assertEquals("Control Center", RemoteKeys.describe(null, RemoteKeys.CONTROL));
        assertEquals("Talkies settings", RemoteKeys.describe(null, RemoteKeys.TALKIES_SETTINGS));
        assertEquals("TV settings", RemoteKeys.describe(null, RemoteKeys.SETTINGS));
        assertEquals("Sound output", RemoteKeys.describe(null, RemoteKeys.SOUND));
        assertEquals("Previous app", RemoteKeys.describe(null, RemoteKeys.PREVIOUS));
        assertEquals("Resume watching", RemoteKeys.describe(null, RemoteKeys.RESUME));
        assertEquals("Play / pause", RemoteKeys.describe(null, RemoteKeys.PLAY_PAUSE));
        assertEquals("Mute", RemoteKeys.describe(null, RemoteKeys.MUTE));
        assertEquals("Bluetooth", RemoteKeys.describe(null, RemoteKeys.BLUETOOTH));
        assertEquals("Screensaver", RemoteKeys.describe(null, RemoteKeys.SCREENSAVER));
        assertEquals("Turn off", RemoteKeys.describe(null, RemoteKeys.TURN_OFF));
        assertEquals("Wi-Fi", RemoteKeys.describe(null, RemoteKeys.WIFI));
        assertEquals("Nothing", RemoteKeys.describe(null, RemoteKeys.NONE));
    }

    @Test
    public void testSonyHardwareKeyMappingsInSource() throws IOException {
        String code = readSource("src/main/java/com/techpp/glass/RemoteKeys.java");

        // Hardware APPS keycode 178
        assertTrue("RemoteKeys must map keycode 178 to 'Apps button'",
                code.contains("case 178: return \"Apps button\";"));
        assertTrue("RemoteKeys must map KEYCODE_ALL_APPS to 'All apps button'",
                code.contains("case KeyEvent.KEYCODE_ALL_APPS: return \"All apps button\";"));

        // Voice search hardware buttons
        assertTrue("RemoteKeys must map voice keycodes (SEARCH, ASSIST, VOICE_ASSIST) to 'Mic button'",
                code.contains("case KeyEvent.KEYCODE_VOICE_ASSIST: case KeyEvent.KEYCODE_ASSIST: case KeyEvent.KEYCODE_SEARCH: return \"Mic button\";"));

        // Dedicated voice search intent dispatching
        assertTrue("RemoteKeys must contain openVoiceSearch() helper",
                code.contains("openVoiceSearch("));
        assertTrue("RemoteKeys must route action to GLOBAL_SEARCH intent",
                code.contains("android.search.action.GLOBAL_SEARCH"));
    }

    @Test
    public void testKeyNameFallbackSafety() {
        assertNotNull(RemoteKeys.keyName(KeyEvent.KEYCODE_HOME));
        assertNotNull(RemoteKeys.keyName(KeyEvent.KEYCODE_BACK));
        assertNotNull(RemoteKeys.keyName(178));
    }
}
