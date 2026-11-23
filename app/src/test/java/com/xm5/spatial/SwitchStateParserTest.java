package com.xm5.spatial;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class SwitchStateParserTest {
    private static final String ACTIVE_REPORT =
            "输出: WF-1000XM5 / Bluetooth A2DP\n"
                    + "  已关联头 tracker: 是\n"
                    + "  设备头 tracker 已开启: 是\n"
                    + "当前头部跟踪模式: RELATIVE_WORLD（相对环境）\n"
                    + "头部跟踪当前可用: 是\n";

    @Test
    public void preferenceDoesNotFollowTemporaryModeOrAvailability() {
        assertEquals(Boolean.TRUE, SwitchStateParser.parseHeadTrackingEnabled(ACTIVE_REPORT));
        assertEquals(Boolean.TRUE, SwitchStateParser.parseHeadTrackingEnabled(
                ACTIVE_REPORT.replace("RELATIVE_WORLD", "DISABLED")));
        assertEquals(Boolean.FALSE, SwitchStateParser.parseHeadTrackingEnabled(
                ACTIVE_REPORT.replace("设备头 tracker 已开启: 是", "设备头 tracker 已开启: 否")));
        assertEquals(Boolean.TRUE, SwitchStateParser.parseHeadTrackingEnabled(
                ACTIVE_REPORT.replace("头部跟踪当前可用: 是", "头部跟踪当前可用: 否")));
        assertEquals(Boolean.FALSE, SwitchStateParser.parseHeadTrackingCurrentlyActive(
                ACTIVE_REPORT.replace("RELATIVE_WORLD", "DISABLED")));
        assertEquals(Boolean.FALSE, SwitchStateParser.parseHeadTrackingCurrentlyActive(
                ACTIVE_REPORT.replace("头部跟踪当前可用: 是", "头部跟踪当前可用: 否")));
    }

    @Test
    public void enabledPreferenceSurvivesPausedOrUnavailableOutput() {
        assertEquals(Boolean.TRUE, SwitchStateParser.parseHeadTrackingEnabled(
                "输出: WF-1000XM5 / Bluetooth A2DP\n"
                        + "  设备头 tracker 已开启: 是\n"
                        + "当前头部跟踪模式: RELATIVE_WORLD（相对环境）\n"
                        + "头部跟踪当前可用: 否\n"));
        assertEquals(Boolean.TRUE, SwitchStateParser.parseHeadTrackingEnabled(
                "输出: WF-1000XM5 / Bluetooth A2DP\n设备头 tracker 已开启: 是\n"));
    }

    @Test
    public void vendorModeCanBeActive() {
        String report = ACTIVE_REPORT.replace("RELATIVE_WORLD（相对环境）", "OTHER（厂商自定义模式）");
        assertEquals(Boolean.TRUE, SwitchStateParser.parseHeadTrackingEnabled(report));
        assertEquals(Boolean.TRUE, SwitchStateParser.parseHeadTrackingCurrentlyActive(report));
    }

    @Test
    public void multipleSonyTargetsAreAmbiguousNotMerged() {
        String report = "输出: WF-1000XM5 / Bluetooth A2DP\n  设备头 tracker 已开启: 是\n"
                + "输出: WH-1000XM5 / Bluetooth A2DP\n  设备头 tracker 已开启: 否\n";
        assertNull(SwitchStateParser.parseHeadTrackingEnabled(report));
    }

    @Test
    public void nonSonyOutputCannotOverwriteSonyPreference() {
        String report = "输出: Other Headphones / Bluetooth A2DP\n  设备头 tracker 已开启: 否\n"
                + ACTIVE_REPORT;
        assertEquals(Boolean.TRUE, SwitchStateParser.parseHeadTrackingEnabled(report));
    }

    @Test
    public void incompleteOrFailedStateIsUnknown() {
        assertNull(SwitchStateParser.parseHeadTrackingEnabled("设备头 tracker 已开启: 是\n"));
        assertNull(SwitchStateParser.parseHeadTrackingEnabled(null));
    }

    @Test
    public void modeFailureDoesNotErasePreferenceButBlocksActiveConfirmation() {
        String report = ACTIVE_REPORT.replace("RELATIVE_WORLD（相对环境）", "读取失败 / SecurityException");
        assertEquals(Boolean.TRUE, SwitchStateParser.parseHeadTrackingEnabled(report));
        assertNull(SwitchStateParser.parseHeadTrackingCurrentlyActive(report));
    }
}
