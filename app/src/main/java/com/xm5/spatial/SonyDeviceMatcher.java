package com.xm5.spatial;

import java.util.Locale;

/** Matches Sony WF-1000X / WH-1000X families without asserting head-tracking capability. */
final class SonyDeviceMatcher {
    private SonyDeviceMatcher() {}

    static boolean isSony1000XSeries(String productName) {
        if (productName == null) return false;
        String normalized = productName.toLowerCase(Locale.US).replaceAll("[^a-z0-9]", "");
        return normalized.matches(".*(?:wf|wh)1000x(?:m\\d+)?");
    }
}
