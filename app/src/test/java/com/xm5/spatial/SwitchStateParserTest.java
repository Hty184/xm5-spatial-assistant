package com.xm5.spatial;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class SwitchStateParserTest {
    private static final String ACTIVE_REPORT =
            "当前头部跟踪模式: RELATIVE_WORLD（相对环境）\n"
                    + "设备头 tracker 已开启: 是\n"
                    + "头部跟踪当前可用: 是\n";

    @Test
    public void activeStateRequiresAllThreeConditions() {
        assertEquals(Boolean.TRUE, SwitchStateParser.parseHeadTrackingEnabled(ACTIVE_REPORT));
        assertEquals(Boolean.FALSE, SwitchStateParser.parseHeadTrackingEnabled(
                ACTIVE_REPORT.replace("RELATIVE_WORLD", "DISABLED")));
        assertEquals(Boolean.FALSE, SwitchStateParser.parseHeadTrackingEnabled(
                ACTIVE_REPORT.replace("设备头 tracker 已开启: 是", "设备头 tracker 已开启: 否")));
        assertEquals(Boolean.FALSE, SwitchStateParser.parseHeadTrackingEnabled(
                ACTIVE_REPORT.replace("头部跟踪当前可用: 是", "头部跟踪当前可用: 否")));
    }

    @Test
    public void vendorModeCanBeActive() {
        assertEquals(Boolean.TRUE, SwitchStateParser.parseHeadTrackingEnabled(
                ACTIVE_REPORT.replace("RELATIVE_WORLD（相对环境）", "OTHER（厂商自定义模式）")));
    }

    @Test
    public void incompleteOrFailedStateIsUnknown() {
        assertNull(SwitchStateParser.parseHeadTrackingEnabled("设备头 tracker 已开启: 是\n"));
        assertNull(SwitchStateParser.parseHeadTrackingEnabled(
                ACTIVE_REPORT.replace("RELATIVE_WORLD（相对环境）", "读取失败 / SecurityException")));
        assertNull(SwitchStateParser.parseHeadTrackingEnabled(null));
    }
}
