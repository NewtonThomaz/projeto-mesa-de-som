package com.mesadesom.app.util;

import java.util.Locale;

public final class TimeFormatter {
    private TimeFormatter() {
    }

    public static String formatDuration(long durationMs) {
        long safeMs = Math.max(0L, durationMs);
        long totalSeconds = safeMs / 1000L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;

        if (hours > 0L) {
            return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%02d:%02d", minutes, seconds);
    }

    public static String formatPreciseDuration(long durationMs) {
        long safeMs = Math.max(0L, durationMs);
        long tenths = (safeMs / 100L) % 10L;
        long totalSeconds = safeMs / 1000L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;

        if (hours > 0L) {
            return String.format(Locale.US, "%02d:%02d:%02d.%d", hours, minutes, seconds, tenths);
        }
        return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths);
    }

    public static String formatRulerLabel(long durationMs, boolean showTenths) {
        long safeMs = Math.max(0L, durationMs);
        long totalSeconds = safeMs / 1000L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;

        if (showTenths) {
            long tenths = (safeMs / 100L) % 10L;
            if (hours > 0L) {
                return String.format(Locale.US, "%d:%02d:%02d.%d", hours, minutes, seconds, tenths);
            }
            return String.format(Locale.US, "%d:%02d.%d", minutes, seconds, tenths);
        }

        if (hours > 0L) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }
}
