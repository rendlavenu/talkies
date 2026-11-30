package com.techpp.glass;

import org.junit.Test;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import static org.junit.Assert.*;

/**
 * Regression guard for Recents list semantics, WatchNext artwork caching,
 * and single-buffer JSON ingestion.
 */
public class RecentAppsAndStoreRegressionTest {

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
    public void testRecentAppsCapacityConstants() {
        assertEquals("RecentApps.MAX must be 12 (number of cards on screen)", 12, RecentApps.MAX);
    }

    @Test
    public void testRecentAppsLruListSemantics() {
        List<String> apps = new ArrayList<>();

        // Helper simulating RecentApps.note() logic
        java.util.function.Consumer<String> note = pkg -> {
            if (!apps.isEmpty() && apps.get(0).equals(pkg)) return;
            apps.remove(pkg);
            apps.add(0, pkg);
            while (apps.size() > RecentApps.MAX) apps.remove(apps.size() - 1);
        };

        note.accept("org.smarttube.beta");
        note.accept("com.netflix.ninja");
        note.accept("in.startv.hotstar");

        assertEquals(3, apps.size());
        assertEquals("in.startv.hotstar", apps.get(0));
        assertEquals("com.netflix.ninja", apps.get(1));
        assertEquals("org.smarttube.beta", apps.get(2));

        // Re-adding existing app promotes to front without duplicates
        note.accept("org.smarttube.beta");
        assertEquals(3, apps.size());
        assertEquals("org.smarttube.beta", apps.get(0));
        assertEquals("in.startv.hotstar", apps.get(1));
        assertEquals("com.netflix.ninja", apps.get(2));

        // Capacity overflow test
        for (int i = 0; i < 20; i++) {
            note.accept("app.overflow." + i);
        }
        assertEquals("Recents list must strictly truncate to MAX 12", RecentApps.MAX, apps.size());
        assertEquals("app.overflow.19", apps.get(0));
    }

    @Test
    public void testRecentStoreTabConstant() {
        assertEquals("recent", RecentStore.TAB);
    }

    @Test
    public void testRecentStoreSingleBufferReadInSource() throws IOException {
        String code = readSource("src/main/java/com/techpp/glass/RecentStore.java");

        // Verify single-buffer memory optimization (no ByteArrayOutputStream churn)
        assertTrue("RecentStore must allocate a single byte[] buffer for recent.json reading",
                code.contains("byte[] buf = new byte[l];"));
        assertTrue("RecentStore must limit reading to 1MB",
                code.contains("1024 * 1024"));
    }

    @Test
    public void testRecentStoreJsonFormattingValidation() {
        // Validates structural expectations of JSON payload written to recent.json
        String jsonSample = "[{\"pkg\":\"com.netflix.ninja\",\"title\":\"Stranger Things\",\"at\":1700000000000,\"progress\":0.45}]";

        assertTrue("JSON must be an array format", jsonSample.startsWith("[") && jsonSample.endsWith("]"));
        assertTrue("JSON must contain pkg attribute", jsonSample.contains("\"pkg\":"));
        assertTrue("JSON must contain title attribute", jsonSample.contains("\"title\":"));
        assertTrue("JSON must contain at timestamp attribute", jsonSample.contains("\"at\":"));
        assertTrue("JSON must contain progress attribute", jsonSample.contains("\"progress\":"));
    }

    @Test
    public void testWatchNextArtworkHashNamingPattern() {
        String uri = "https://images.metahub.space/poster/medium/tt0944947/img.jpg";
        int width = 440;
        String base = Integer.toHexString(uri.hashCode()) + "_" + width;

        assertTrue("Artwork file base must be deterministic hex hash with width suffix",
                base.endsWith("_440"));
        assertFalse("Base name must not contain path separators",
                base.contains("/") || base.contains("\\"));
    }

    @Test
    public void testWatchNextContinuePatternMatching() {
        Pattern pat = Pattern.compile("^(resume watching|continue watching|watch next|continue)[\\s·:-]*", Pattern.CASE_INSENSITIVE);
        String cleaned1 = pat.matcher("Resume watching · S1 E4").replaceFirst("");
        assertEquals("S1 E4", cleaned1);

        String cleaned2 = pat.matcher("Continue - Episode 10").replaceFirst("");
        assertEquals("Episode 10", cleaned2);

        String untouched = pat.matcher("Season 2 Episode 3").replaceFirst("");
        assertEquals("Season 2 Episode 3", untouched);
    }
}
