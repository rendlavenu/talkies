package com.techpp.glass;

import org.junit.Test;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import static org.junit.Assert.*;

/**
 * Architectural policy test. Ensures memory lifecycle purges and hardware button
 * fallbacks cannot be deleted or regressed during code cleanups.
 */
public class ArchitecturePolicyTest {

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
    public void testHomeActivityOnStopPurgesMemory() throws IOException {
        String code = readSource("src/main/java/com/techpp/glass/HomeActivity.java");
        int onStopIdx = code.indexOf("protected void onStop()");
        assertTrue("HomeActivity must implement onStop()", onStopIdx > 0);
        int onStopEnd = code.indexOf("protected void onDestroy()", onStopIdx);
        assertTrue("onDestroy must follow onStop", onStopEnd > onStopIdx);
        String onStopBody = code.substring(onStopIdx, onStopEnd);

        // Verification of background memory eviction
        assertTrue("onStop() must evict the bitmap LRU cache via Pictures.clear()",
                onStopBody.contains("Pictures.clear()"));
        assertTrue("onStop() must invoke onTrimMemory(TRIM_MEMORY_UI_HIDDEN) to release graphics buffers",
                onStopBody.contains("onTrimMemory(TRIM_MEMORY_UI_HIDDEN)"));
        assertTrue("onStop() must trigger System.gc() to sweep unreferenced Skia bitmaps and Scudo arenas",
                onStopBody.contains("System.gc()"));
        assertTrue("onStop() must run finalization",
                onStopBody.contains("System.runFinalization()"));
    }

    @Test
    public void testSleepServiceWatchesButtonsByDefault() throws IOException {
        String code = readSource("src/main/java/com/techpp/glass/SleepService.java");

        // watchButtons must default to true so buttons are never silently dropped
        assertTrue("watchButtons() must default remote_keys_on to true",
                code.contains("getBoolean(\"remote_keys_on\", true)"));

        // onKeyEvent must handle hardware APPS keycode 178
        assertTrue("SleepService must intercept hardware keycode 178 (Sony APPS key)",
                code.contains("code == 178") || code.contains("178"));

        // onKeyEvent must handle continuous volume hold repeat
        assertTrue("SleepService must implement synthetic volume repeat to prevent held volume freeze",
                code.contains("volumeRepeat") && code.contains("VolumeHoldController"));
    }

    @Test
    public void testPicturesLruCacheBoundedAt12MB() throws IOException {
        String code = readSource("src/main/java/com/techpp/glass/Pictures.java");

        // Ensure 12MB limit is in place to prevent 104MB native arena bloat
        assertTrue("Pictures LRU cache must be capped at 12MB (12L * 1024 * 1024)",
                code.contains("12L * 1024 * 1024"));
        assertTrue("Pictures must provide a clear() eviction method",
                code.contains("static void clear()"));
    }

    @Test
    public void testPicturesClearAPI() {
        // Direct method invocation test
        Pictures.clear();
        assertEquals("Pictures cache size must be 0 after clear()", 0, Pictures.size());
    }
}
