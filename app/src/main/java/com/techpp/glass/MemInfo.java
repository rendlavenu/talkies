package com.techpp.glass;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Direct low-overhead memory metrics reader from /proc/meminfo.
 * Eliminates heavy dumpsys meminfo binder transactions on Android TV.
 */
final class MemInfo {
    private MemInfo() {}

    /**
     * RAM usage as {usedMb, totalMb}, used = MemTotal - MemAvailable.
     * On older kernels without MemAvailable, estimates available as MemFree + Buffers + Cached.
     * Returns null if MemTotal or available figures are missing.
     */
    static long[] usedOfTotalMb(Iterable<String> lines) {
        long total = -1, available = -1, free = -1, buffers = -1, cached = -1;
        for (String line : lines) {
            if (line.startsWith("MemTotal:")) total = kb(line);
            else if (line.startsWith("MemAvailable:")) available = kb(line);
            else if (line.startsWith("MemFree:")) free = kb(line);
            else if (line.startsWith("Buffers:")) buffers = kb(line);
            else if (line.startsWith("Cached:")) cached = kb(line);
        }
        if (available < 0 && free >= 0) available = free + Math.max(0, buffers) + Math.max(0, cached);
        if (available < 0 || total <= 0) return null;
        long totalMb = total / 1024;
        long availableMb = Math.min(total, available) / 1024;
        return new long[]{Math.max(0, totalMb - availableMb), totalMb};
    }

    /** Reads lines directly from /proc/meminfo. */
    static long[] getRamUsageMb() {
        try (BufferedReader br = new BufferedReader(new FileReader("/proc/meminfo"))) {
            List<String> lines = new ArrayList<>();
            String line;
            while ((line = br.readLine()) != null) {
                lines.add(line);
            }
            return usedOfTotalMb(lines);
        } catch (IOException ignored) {
            return null;
        }
    }

    private static long kb(String line) {
        String[] t = line.trim().split("\\s+");
        if (t.length < 2) return -1;
        try {
            return Long.parseLong(t[1]);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
