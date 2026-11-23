package com.xm5.spatial;

/** Parses stable labels emitted by ShellAudioController.diagnose(). */
final class SwitchStateParser {
    private SwitchStateParser() {}

    /** Per-device preference only. Current mode/playback availability must not turn this off. */
    static Boolean parseHeadTrackingEnabled(String report) {
        if (report == null) return null;
        Boolean preference = null;
        String currentOutput = null;
        String[] lines = report.split("\\r\\n|\\r|\\n", -1);
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("输出: ")) {
                currentOutput = trimmed;
                continue;
            }
            if (currentOutput == null || !trimmed.startsWith("设备头 tracker 已开启:")) continue;
            String productName = currentOutput.substring("输出: ".length());
            int slash = productName.indexOf('/');
            if (slash >= 0) productName = productName.substring(0, slash).trim();
            if (!SonyDeviceMatcher.isSony1000XSeries(productName)) continue;
            if (preference != null) return null; // Multiple Sony targets: never merge their states.
            String value = valueOf(trimmed, "设备头 tracker 已开启: ");
            if (value.startsWith("是")) preference = true;
            else if (value.startsWith("否")) preference = false;
            else return null;
        }
        return preference;
    }

    /** Whether the current output is both available and in an active tracking mode. */
    static Boolean parseHeadTrackingCurrentlyActive(String report) {
        Boolean available = parseHeadTrackingAvailable(report);
        Boolean modeActive = parseModeActive(report);
        if (available == null || modeActive == null) return null;
        return available && modeActive;
    }

    /** Temporary routing availability, reported separately from the preference switch. */
    static Boolean parseHeadTrackingAvailable(String report) {
        if (report == null) return null;
        String available = valueOf(report, "头部跟踪当前可用: ");
        if (available == null) return null;
        if (available.startsWith("是")) return true;
        if (available.startsWith("否")) return false;
        return null;
    }

    private static Boolean parseModeActive(String report) {
        String mode = valueOf(report, "当前头部跟踪模式: ");
        if (mode == null || mode.startsWith("读取失败") || mode.startsWith("UNKNOWN")) return null;
        if (mode.startsWith("DISABLED") || mode.startsWith("UNSUPPORTED")) return false;
        if (mode.startsWith("RELATIVE_") || mode.startsWith("OTHER")) return true;
        return null;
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
