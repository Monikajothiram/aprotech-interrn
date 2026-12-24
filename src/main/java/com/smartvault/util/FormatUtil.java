package com.smartvault.util;

import java.text.DecimalFormat;

public final class FormatUtil {

    private static final String[] UNITS = {"B", "KB", "MB", "GB", "TB"};

    private FormatUtil() {
    }

    public static String formatBytes(long bytes) {
        if (bytes <= 0) {
            return "0 B";
        }
        int digitGroups = (int) (Math.log10(bytes) / Math.log10(1024));
        digitGroups = Math.min(digitGroups, UNITS.length - 1);
        double value = bytes / Math.pow(1024, digitGroups);
        return new DecimalFormat("#,##0.##").format(value) + " " + UNITS[digitGroups];
    }
}
