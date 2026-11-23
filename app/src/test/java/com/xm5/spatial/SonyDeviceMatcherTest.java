package com.xm5.spatial;

import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SonyDeviceMatcherTest {
    @Test
    public void acceptsWf1000xFamilyIncludingOriginal() {
        assertTrue(SonyDeviceMatcher.isSony1000XSeries("WF-1000X"));
        assertTrue(SonyDeviceMatcher.isSony1000XSeries("WF-1000XM3"));
        assertTrue(SonyDeviceMatcher.isSony1000XSeries("Sony WF 1000XM4"));
        assertTrue(SonyDeviceMatcher.isSony1000XSeries("WF1000XM5"));
    }

    @Test
    public void acceptsWh1000xFamily() {
        assertTrue(SonyDeviceMatcher.isSony1000XSeries("WH-1000X"));
        assertTrue(SonyDeviceMatcher.isSony1000XSeries("WH-1000XM2"));
        assertTrue(SonyDeviceMatcher.isSony1000XSeries("WH-1000XM3"));
        assertTrue(SonyDeviceMatcher.isSony1000XSeries("Sony WH-1000XM4"));
        assertTrue(SonyDeviceMatcher.isSony1000XSeries("WH1000XM5"));
        assertTrue(SonyDeviceMatcher.isSony1000XSeries("WH-1000XM6"));
    }

    @Test
    public void rejectsUnrelatedOrIncompleteModels() {
        assertFalse(SonyDeviceMatcher.isSony1000XSeries("XM5"));
        assertFalse(SonyDeviceMatcher.isSony1000XSeries("WF-1000XM"));
        assertFalse(SonyDeviceMatcher.isSony1000XSeries("WF-2000XM5"));
        assertFalse(SonyDeviceMatcher.isSony1000XSeries("LinkBuds S"));
        assertFalse(SonyDeviceMatcher.isSony1000XSeries("AirPods Pro"));
        assertFalse(SonyDeviceMatcher.isSony1000XSeries(null));
    }
}
