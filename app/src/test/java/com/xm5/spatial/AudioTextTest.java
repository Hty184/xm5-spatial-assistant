package com.xm5.spatial;

import org.junit.Test;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AudioTextTest {
    @Test
    public void headTrackingModesHaveExplicitNegativeStates() {
        assertTrue(AudioText.headTrackingMode(-2).contains("UNSUPPORTED"));
        assertTrue(AudioText.headTrackingMode(-1).contains("DISABLED"));
        assertTrue(AudioText.headTrackingMode(1).contains("RELATIVE_WORLD"));
        assertTrue(AudioText.headTrackingMode(2).contains("RELATIVE_DEVICE"));
    }

    @Test
    public void bluetoothOutputsDoNotIncludePhoneSpeaker() {
        assertFalse(AudioText.isBluetooth(2)); // TYPE_BUILTIN_SPEAKER
        assertTrue(AudioText.isBluetooth(8)); // TYPE_BLUETOOTH_A2DP
    }

    @Test
    public void targetMatchingAcceptsOnlyWf1000Xm5() {
        assertTrue(ShellAudioController.isWf1000Xm5Name("WF-1000XM5"));
        assertTrue(ShellAudioController.isWf1000Xm5Name("Sony WF 1000XM5"));
        assertFalse(ShellAudioController.isWf1000Xm5Name("WH-1000XM5"));
        assertFalse(ShellAudioController.isWf1000Xm5Name("XM5"));
        assertFalse(ShellAudioController.isWf1000Xm5Name("WF-1000XM4"));
    }
}
