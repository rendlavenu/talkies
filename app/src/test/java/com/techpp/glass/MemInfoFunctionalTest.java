package com.techpp.glass;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Functional unit tests for MemInfo.
 * Verifies parsing of /proc/meminfo on modern (Linux 3.14+) and legacy Linux TV kernels.
 */
public class MemInfoFunctionalTest {

    @Test
    public void testModernKernelWithMemAvailable() {
        List<String> lines = Arrays.asList(
                "MemTotal:        3019896 kB",
                "MemFree:          124580 kB",
                "MemAvailable:    1845600 kB",
                "Buffers:           54200 kB",
                "Cached:          1500000 kB"
        );

        long[] result = MemInfo.usedOfTotalMb(lines);
        assertNotNull("MemInfo must parse modern /proc/meminfo with MemAvailable", result);
        assertEquals(2, result.length);

        long totalMb = 3019896 / 1024; // 2949 MB
        long availableMb = 1845600 / 1024; // 1802 MB
        long expectedUsed = totalMb - availableMb; // 1147 MB

        assertEquals("Total MB must match MemTotal / 1024", totalMb, result[1]);
        assertEquals("Used MB must match MemTotal - MemAvailable", expectedUsed, result[0]);
    }

    @Test
    public void testLegacyKernelWithoutMemAvailableEstimatesFromFreeBuffersCached() {
        List<String> lines = Arrays.asList(
                "MemTotal:        1572864 kB",
                "MemFree:          204800 kB",
                "Buffers:           51200 kB",
                "Cached:           409600 kB"
        );

        long[] result = MemInfo.usedOfTotalMb(lines);
        assertNotNull("MemInfo must estimate available RAM from Free + Buffers + Cached on older kernels", result);

        long totalMb = 1572864 / 1024; // 1536 MB
        long estimatedAvailKb = 204800 + 51200 + 409600; // 665600 kB
        long availMb = estimatedAvailKb / 1024; // 650 MB
        long expectedUsed = totalMb - availMb; // 886 MB

        assertEquals(totalMb, result[1]);
        assertEquals(expectedUsed, result[0]);
    }

    @Test
    public void testMissingOrCorruptedMemInfoReturnsNull() {
        assertNull("Empty lines must return null", MemInfo.usedOfTotalMb(Collections.emptyList()));

        List<String> invalidLines = Arrays.asList(
                "InvalidHeader: 1234 kB",
                "SomeRandomLine: corrupted"
        );
        assertNull("Corrupted meminfo without MemTotal must return null", MemInfo.usedOfTotalMb(invalidLines));
    }
}
