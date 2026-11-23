package com.xm5.spatial;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AudioDumpParserTest {
    private static final String BLUETOOTH =
            "mIsPlaying: true\n"
                    + "mCodecConfig: {codecName:AAC,mCodecType:1,mSampleRate:0x1(44100),"
                    + "mBitsPerSample:0x1(16),mChannelMode:0x2(STEREO)}\n";
    private static final String AUDIO =
            "Current active effect: dolby\n"
                    + "Device -> Effect map: {speaker=dolby, bluetooth_device=dolby}\n"
                    + "mSpatOutput:3421\n"
                    + "has FEATURE_AUDIO_SPATIAL_HEADTRACKING_LOW_LATENCY:false\n";
    private static final String POLICY =
            "7. Port ID: 7533; I/O handle: 3421; IOProfile name:spatial_out; Latency: 33;\n"
                    + " AUDIO_FORMAT_PCM_24_BIT_PACKED; 48000; Channel mask: 0x3\n"
                    + "7. Effect ID: 225147; Attached to I/O handle: 3421; Session: -1;\n"
                    + " Music Effect? no; \"miSpatializer\"; Enabled; Active\n"
                    + "8. Effect ID: 226235; Attached to I/O handle: 3421; Session: 30873;\n"
                    + " Music Effect? yes; \"Music Volume Listener\"; Enabled; Active\n";
    private static final String FLINGER =
            "Output thread 0x123, name AudioOut_D5D, tid 1, type 7 (SPATIALIZER):\n"
                    + " Sample rate: 48000 Hz\n"
                    + " HAL format: 0x6 (AUDIO_FORMAT_PCM_24_BIT_PACKED)\n"
                    + " Channel count: 2\n"
                    + " Output devices: 0x80 (AUDIO_DEVICE_OUT_BLUETOOTH_A2DP)\n"
                    + " Mixer channel Mask: 0x2d63f (front-left, front-right)\n"
                    + " Threadloop write latency stats: ave=402.968\n";

    @Test
    public void realShapedDumpProducesSeparatedBluetoothAndMixerFormats() {
        String report = AudioDumpParser.buildReport(BLUETOOTH, AUDIO, POLICY, FLINGER,
                "WF-1000XM5 / Bluetooth A2DP", 3421, true, true, true, "RELATIVE_WORLD");
        assertTrue(report.contains("蓝牙编码: AAC"));
        assertTrue(report.contains("44100 Hz / 16 bit / STEREO"));
        assertTrue(report.contains("48000 Hz / AUDIO_FORMAT_PCM_24_BIT_PACKED / 2 声道"));
        assertTrue(report.contains("有实际空间音频输出流"));
        assertTrue(report.contains("AudioPolicy spatial_out I/O handle: 3421"));
        assertTrue(report.contains("miSpatializer"));
        assertTrue(report.contains("Music Volume Listener"));
        assertTrue(report.contains("尚不能确认重复空间化"));
        assertTrue(report.contains("402.968 ms"));
        assertFalse(report.contains("80:99:E7"));
    }

    @Test
    public void onlyEffectsAttachedToActualOutputAreIncluded() {
        String withOther = POLICY + "9. Effect ID: 51; Attached to I/O handle: 13; Session: 0;\n"
                + " Music Effect? yes; \"DAP_offload\"; Enabled; Active\n";
        List<String> effects = AudioDumpParser.parseEnabledEffects(withOther, "3421");
        assertEquals(2, effects.size());
        assertFalse(effects.contains("DAP_offload"));
    }

    @Test
    public void disabledCurrentEffectCannotBorrowAnotherOutputsEnabledState() {
        String records = "1. Effect ID: 225147; Attached to I/O handle: 3421; Session: -1;\n"
                + " Music Effect? no; \"miSpatializer\"; Disabled; Active\n"
                + "2. Effect ID: 51; Attached to I/O handle: 13; Session: 0;\n"
                + " Music Effect? yes; \"DAP_offload\"; Enabled; Active\n";
        assertTrue(AudioDumpParser.parseEnabledEffects(records, "3421").isEmpty());
    }

    @Test
    public void spatialThreadRouteOverridesConnectedButInactiveBluetooth() {
        String speakerFlinger = FLINGER.replace("AUDIO_DEVICE_OUT_BLUETOOTH_A2DP", "AUDIO_DEVICE_OUT_SPEAKER");
        String report = AudioDumpParser.buildReport(BLUETOOTH, AUDIO, POLICY, speakerFlinger,
                "WF-1000XM5 / Bluetooth A2DP", 3421, true, true, true, "RELATIVE_WORLD");
        assertTrue(report.contains("输出设备: AUDIO_DEVICE_OUT_SPEAKER"));
    }

    @Test
    public void zeroOutputIsNotReportedAsActive() {
        String report = AudioDumpParser.buildReport(BLUETOOTH, "", POLICY, FLINGER,
                "WF-1000XM5", 0, true, false, false, "DISABLED");
        assertTrue(report.contains("无实际输出流（ID 0）"));
    }
}
