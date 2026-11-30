package com.techpp.glass;

import org.junit.Test;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import static org.junit.Assert.*;

/**
 * Reverse-engineering integrity test.
 * Audits the assembled production APK artifact to verify:
 * 1. Zero test classes, mock frameworks, or JUnit runners leaked into production.
 * 2. Mandatory Leanback, Home, and Accessibility components exist in classes.dex.
 * 3. Package size remains strictly bounded (< 500 KB, currently ~272 KB).
 */
public class ApkIntegrityAndPackagingTest {

    private static File findApk() {
        File f1 = new File("build/outputs/apk/release/app-release.apk");
        if (f1.exists()) return f1;
        File f2 = new File("app/build/outputs/apk/release/app-release.apk");
        if (f2.exists()) return f2;
        return null;
    }

    @Test
    public void testReleaseApkPackagingAndZeroTestLeakage() throws Exception {
        File apkFile = findApk();
        if (apkFile == null) {
            // If release APK hasn't been built yet during debug-only test phases, skip cleanly
            return;
        }

        assertTrue("Release APK must exist", apkFile.isFile());
        long bytes = apkFile.length();
        assertTrue("Release APK size must be lean (< 500 KB), was " + (bytes / 1024) + " KB",
                bytes > 100_000 && bytes < 512_000);

        Set<String> entryNames = new HashSet<>();
        byte[] dexBytes = null;

        try (ZipFile zip = new ZipFile(apkFile)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                entryNames.add(name);

                // Check that no test classes or JUnit dependencies were packaged
                assertFalse("Test classes must NEVER be packaged in release APK: " + name,
                        name.endsWith("Test.class") || name.contains("RegressionTest") || name.contains("PolicyTest"));
                assertFalse("JUnit library must NEVER be bundled in release APK: " + name,
                        name.startsWith("org/junit/") || name.startsWith("junit/"));

                if ("classes.dex".equals(name)) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        dexBytes = in.readAllBytes();
                    }
                }
            }
        }

        // Structural verification of release APK entries
        assertTrue("APK must contain classes.dex", entryNames.contains("classes.dex"));
        assertTrue("APK must contain AndroidManifest.xml", entryNames.contains("AndroidManifest.xml"));
        assertTrue("APK must contain resources.arsc", entryNames.contains("resources.arsc"));

        assertNotNull("classes.dex content must be extracted", dexBytes);
        String dexStrings = new String(dexBytes, StandardCharsets.ISO_8859_1);

        // Assert core production components exist in DEX (manifest entrypoints preserved by R8)
        assertTrue("DEX must contain HomeActivity", dexStrings.contains("HomeActivity"));
        assertTrue("DEX must contain SleepService", dexStrings.contains("SleepService"));
        assertTrue("DEX must contain Screensaver", dexStrings.contains("Screensaver"));
        assertTrue("DEX must contain ALL_APPS intent string", dexStrings.contains("android.intent.action.ALL_APPS"));
        assertTrue("DEX must contain GLOBAL_SEARCH intent string", dexStrings.contains("android.search.action.GLOBAL_SEARCH"));

        // Assert test identifiers are completely stripped by R8 / Proguard
        assertFalse("DEX must not contain RemoteKeysRegressionTest", dexStrings.contains("RemoteKeysRegressionTest"));
        assertFalse("DEX must not contain ManifestSecurityAndQueriesTest", dexStrings.contains("ManifestSecurityAndQueriesTest"));
        assertFalse("DEX must not contain ArchitecturePolicyTest", dexStrings.contains("ArchitecturePolicyTest"));
        assertFalse("DEX must not contain org.junit.Test", dexStrings.contains("Lorg/junit/Test;"));
    }
}
