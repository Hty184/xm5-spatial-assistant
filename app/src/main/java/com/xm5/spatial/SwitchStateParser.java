package com.xm5.spatial;

/** Parses the stable labels emitted by ShellAudioController.diagnose(). */
final class SwitchStateParser {
    private SwitchStateParser() {}

    /** Returns null when the report does not contain a trustworthy complete state. */
    static Boolean parseHeadTrackingEnabled(String report) {
        if (report == null) return null;
        String mode = valueOf(report, "当前头部跟踪模式: ");
        String deviceEnabled = valueOf(report, "设备头 tracker 已开启: ");
        String available = valueOf(report, "头部跟踪当前可用: ");
        if (mode == null || deviceEnabled == null || available == null) return null;
        if (mode.startsWith("读取失败") || mode.startsWith("UNKNOWN")) return null;
        if (!deviceEnabled.startsWith("是") && !deviceEnabled.startsWith("否")) return null;
        if (!available.startsWith("是") && !available.startsWith("否")) return null;

        boolean modeActive;
        if (mode.startsWith("DISABLED") || mode.startsWith("UNSUPPORTED")) {
            modeActive = false;
        } else if (mode.startsWith("RELATIVE_") || mode.startsWith("OTHER")) {
            modeActive = true;
        } else {
            return null;
        }
        return deviceEnabled.startsWith("是") && available.startsWith("是") && modeActive;
    }

    private static String valueOf(String report, String key) {
        int start = report.indexOf(key);
        if (start < 0) return null;
        start += key.length();
        int end = report.indexOf('\n', start);
        if (end < 0) end = report.length();
        return report.substring(start, end).trim();
    }
}
