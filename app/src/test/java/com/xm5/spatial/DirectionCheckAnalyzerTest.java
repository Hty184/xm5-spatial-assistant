package com.xm5.spatial;

import com.xm5.spatial.DirectionCheckAnalyzer.PoseSummary;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class DirectionCheckAnalyzerTest {
    private static final String VALID_REPORT =
            "测量完成\n"
                    + "OUTCOME=POSE_MEASURED\n"
                    + "COUNT=30\n"
                    + "HZ=90.0\n"
                    + "RX=0.0\n"
                    + "RY=0.0\n"
                    + "RZ=0.0\n";

    @Test
    public void normalWorldLockedDirectionPasses() {
        String report = DirectionCheckAnalyzer.analyze(
                pose(30, 0, 0, 0),
                pose(30, 0, 0.12, 0),
                pose(30, 0, -0.10, 0),
                DirectionCheckAnalyzer.AUDIO_RIGHT,
                DirectionCheckAnalyzer.AUDIO_LEFT);

        assertEquals("DIRECTION_OK", outcome(report));
        assertTrue(report.contains("主导轴: RY（轴索引 1）"));
        assertTrue(report.contains("左转变化=+0.120000 rad"));
        assertTrue(report.contains("右转变化=-0.100000 rad"));
        assertTrue(report.contains("左转-基准(rad): RX=+0.000000；RY=+0.120000；RZ=+0.000000"));
        assertTrue(report.contains("两次音频均符合世界锁定声场预期"));
    }

    @Test
    public void exactOppositeAudioReportsSuspectedReversedRendering() {
        String report = DirectionCheckAnalyzer.analyze(
                pose(30, 0, 0, 0),
                pose(30, 0, 0, 0.12),
                pose(30, 0, 0, -0.10),
                DirectionCheckAnalyzer.AUDIO_LEFT,
                DirectionCheckAnalyzer.AUDIO_RIGHT);

        assertEquals("SUSPECT_RENDER_REVERSED", outcome(report));
        assertTrue(report.contains("主导轴: RZ（轴索引 2）"));
        assertTrue(report.contains("传感器能够区分左右方向"));
        assertTrue(report.contains("疑似系统渲染左右反转"));
        assertTrue(report.contains("不要直接修改传感器符号"));
        assertFalse(report.contains("yaw"));
    }

    @Test
    public void oneSidedSmallMotionIsInsufficientEvenWithNormalAudio() {
        String report = DirectionCheckAnalyzer.analyze(
                pose(30, 0, 0, 0),
                pose(30, 0, 0.01, 0),
                pose(30, 0, -0.12, 0),
                DirectionCheckAnalyzer.AUDIO_RIGHT,
                DirectionCheckAnalyzer.AUDIO_LEFT);

        assertEquals("INSUFFICIENT_MOTION", outcome(report));
        assertTrue(report.contains("无法可靠判断方向"));
    }

    @Test
    public void axisSeparationBelowThresholdIsInsufficient() {
        String report = DirectionCheckAnalyzer.analyze(
                pose(30, 0, 0, 0),
                pose(30, 0.080, 0, 0),
                pose(30, 0.041, 0, 0),
                DirectionCheckAnalyzer.AUDIO_RIGHT,
                DirectionCheckAnalyzer.AUDIO_LEFT);

        assertEquals("INSUFFICIENT_MOTION", outcome(report));
        assertTrue(report.contains("轴向分离量=0.039000 rad"));
    }

    @Test
    public void nonOpposingClearRotationIsPoseInconclusive() {
        String report = DirectionCheckAnalyzer.analyze(
                pose(30, 0, 0, 0),
                pose(30, 0.12, 0, 0),
                pose(30, 0.05, 0, 0),
                DirectionCheckAnalyzer.AUDIO_RIGHT,
                DirectionCheckAnalyzer.AUDIO_LEFT);

        assertEquals("POSE_INCONCLUSIVE", outcome(report));
        assertTrue(report.contains("没有呈相反符号"));
        assertTrue(report.contains("暂不使用音频结果"));
    }

    @Test
    public void everyStageMustHaveAtLeastTenSamples() {
        PoseSummary baseline = pose(30, 0, 0, 0);
        PoseSummary left = pose(30, 0, 0.12, 0);
        PoseSummary right = pose(30, 0, -0.10, 0);

        assertEquals("INSUFFICIENT_MOTION", outcome(DirectionCheckAnalyzer.analyze(
                pose(9, 0, 0, 0), left, right,
                DirectionCheckAnalyzer.AUDIO_RIGHT, DirectionCheckAnalyzer.AUDIO_LEFT)));
        assertEquals("INSUFFICIENT_MOTION", outcome(DirectionCheckAnalyzer.analyze(
                baseline, pose(9, 0, 0.12, 0), right,
                DirectionCheckAnalyzer.AUDIO_RIGHT, DirectionCheckAnalyzer.AUDIO_LEFT)));
        assertEquals("INSUFFICIENT_MOTION", outcome(DirectionCheckAnalyzer.analyze(
                baseline, left, pose(9, 0, -0.10, 0),
                DirectionCheckAnalyzer.AUDIO_RIGHT, DirectionCheckAnalyzer.AUDIO_LEFT)));
    }

    @Test
    public void similarAudioIsAudioInconclusiveAfterClearOpposingMotion() {
        String report = DirectionCheckAnalyzer.analyze(
                pose(30, 0, 0, 0),
                pose(30, 0, 0.12, 0),
                pose(30, 0, -0.10, 0),
                DirectionCheckAnalyzer.AUDIO_SIMILAR,
                DirectionCheckAnalyzer.AUDIO_LEFT);

        assertEquals("AUDIO_INCONCLUSIVE", outcome(report));
        assertTrue(report.contains("AUDIO_SIMILAR(2)"));
        assertTrue(report.contains("至少一次音频为相似、未知或非法值"));
    }

    @Test
    public void unknownAudioIsAudioInconclusive() {
        String report = DirectionCheckAnalyzer.analyze(
                pose(30, 0, 0, 0),
                pose(30, 0, 0.12, 0),
                pose(30, 0, -0.10, 0),
                DirectionCheckAnalyzer.AUDIO_RIGHT,
                DirectionCheckAnalyzer.AUDIO_UNKNOWN);

        assertEquals("AUDIO_INCONCLUSIVE", outcome(report));
        assertTrue(report.contains("AUDIO_UNKNOWN(-1)"));
    }

    @Test
    public void invalidAudioValueIsAudioInconclusive() {
        String report = DirectionCheckAnalyzer.analyze(
                pose(30, 0, 0, 0),
                pose(30, 0, 0.12, 0),
                pose(30, 0, -0.10, 0),
                99,
                DirectionCheckAnalyzer.AUDIO_LEFT);

        assertEquals("AUDIO_INCONCLUSIVE", outcome(report));
        assertTrue(report.contains("INVALID(99)"));
    }

    @Test
    public void partiallyOppositeOrRepeatedAudioIsMixedResult() {
        PoseSummary baseline = pose(30, 0, 0, 0);
        PoseSummary left = pose(30, 0, 0.12, 0);
        PoseSummary right = pose(30, 0, -0.10, 0);

        String oneNormalOneReversed = DirectionCheckAnalyzer.analyze(
                baseline, left, right,
                DirectionCheckAnalyzer.AUDIO_RIGHT, DirectionCheckAnalyzer.AUDIO_RIGHT);
        String repeatedLeft = DirectionCheckAnalyzer.analyze(
                baseline, left, right,
                DirectionCheckAnalyzer.AUDIO_LEFT, DirectionCheckAnalyzer.AUDIO_LEFT);

        assertEquals("MIXED_RESULT", outcome(oneNormalOneReversed));
        assertEquals("MIXED_RESULT", outcome(repeatedLeft));
        assertTrue(oneNormalOneReversed.contains("混合或不一致结果"));
    }

    @Test
    public void motionValidationTakesPrecedenceOverAudio() {
        String report = DirectionCheckAnalyzer.analyze(
                pose(30, 0, 0, 0),
                pose(30, 0, 0.01, 0),
                pose(30, 0, -0.10, 0),
                DirectionCheckAnalyzer.AUDIO_UNKNOWN,
                DirectionCheckAnalyzer.AUDIO_UNKNOWN);

        assertEquals("INSUFFICIENT_MOTION", outcome(report));
    }

    @Test
    public void dominantAxisUsesLargestLeftRightDifference() {
        String report = DirectionCheckAnalyzer.analyze(
                pose(30, 0, 0, 0),
                pose(30, 0.20, 0.08, 0),
                pose(30, 0.21, -0.08, 0),
                DirectionCheckAnalyzer.AUDIO_RIGHT,
                DirectionCheckAnalyzer.AUDIO_LEFT);

        assertEquals("DIRECTION_OK", outcome(report));
        assertTrue(report.contains("主导轴: RY（轴索引 1）"));
        assertTrue(report.contains("轴向分离量=0.160000 rad"));
    }

    @Test
    public void sampleAndMovementThresholdsAreInclusive() {
        String report = DirectionCheckAnalyzer.analyze(
                pose(10, 0, 0, 0),
                pose(10, 0.035, 0, 0),
                pose(10, -0.035, 0, 0),
                DirectionCheckAnalyzer.AUDIO_RIGHT,
                DirectionCheckAnalyzer.AUDIO_LEFT);

        assertEquals("DIRECTION_OK", outcome(report));
        assertTrue(report.contains("左转变化=+0.035000 rad"));
        assertTrue(report.contains("右转变化=-0.035000 rad"));
    }

    @Test
    public void nullOrNonFinitePoseCannotProduceDirectionVerdict() {
        String missing = DirectionCheckAnalyzer.analyze(
                null, pose(30, 0, 0.12, 0), pose(30, 0, -0.10, 0),
                DirectionCheckAnalyzer.AUDIO_RIGHT, DirectionCheckAnalyzer.AUDIO_LEFT);
        String nonFinite = DirectionCheckAnalyzer.analyze(
                pose(30, 0, 0, 0),
                new DirectionCheckAnalyzer.PoseSummary(30, 90, 0, Double.NaN, 0),
                pose(30, 0, -0.10, 0),
                DirectionCheckAnalyzer.AUDIO_RIGHT, DirectionCheckAnalyzer.AUDIO_LEFT);

        assertEquals("POSE_INCONCLUSIVE", outcome(missing));
        assertEquals("POSE_INCONCLUSIVE", outcome(nonFinite));
    }

    @Test
    public void parseReadsMeasuredPoseWithWhitespaceAndCrlf() {
        DirectionCheckAnalyzer.PoseSummary pose = DirectionCheckAnalyzer.parse(
                "其他字段=保留但不参与解析\r\n"
                        + " OUTCOME = POSE_MEASURED \r\n"
                        + "COUNT = 42\r\n"
                        + "HZ = 87.25\r\n"
                        + "RX = -0.125\r\n"
                        + "RY = +0.5\r\n"
                        + "RZ = 1e-3\r\n");

        assertNotNull(pose);
        assertEquals(42, pose.count);
        assertEquals(87.25, pose.hz, 0.0);
        assertEquals(-0.125, pose.rx, 0.0);
        assertEquals(0.5, pose.ry, 0.0);
        assertEquals(0.001, pose.rz, 0.0);
    }

    @Test
    public void parseRejectsNullEmptyAndWrongOutcome() {
        assertNull(DirectionCheckAnalyzer.parse(null));
        assertNull(DirectionCheckAnalyzer.parse(""));
        assertNull(DirectionCheckAnalyzer.parse("OUTCOME=NO_SAMPLES\nCOUNT=30\nHZ=90\n"
                + "RX=0\nRY=0\nRZ=0\n"));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace(
                "OUTCOME=POSE_MEASURED", "OUTCOME=POSE_MEASURED_ERROR")));
    }

    @Test
    public void parseRejectsEveryMissingRequiredField() {
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("COUNT=30\n", "")));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("HZ=90.0\n", "")));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("RX=0.0\n", "")));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("RY=0.0\n", "")));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("RZ=0.0\n", "")));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace(
                "OUTCOME=POSE_MEASURED\n", "")));
    }

    @Test
    public void parseRejectsMalformedAndNonFiniteNumbers() {
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("COUNT=30", "COUNT=3.0")));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("COUNT=30", "COUNT=many")));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("HZ=90.0", "HZ=fast")));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("RX=0.0", "RX=0.0x")));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("RY=0.0", "RY=NaN")));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("RZ=0.0", "RZ=Infinity")));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("HZ=90.0", "HZ=NaN")));
    }

    @Test
    public void parseRejectsNegativeCountOrRateAndDuplicatePoseFields() {
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("COUNT=30", "COUNT=-1")));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT.replace("HZ=90.0", "HZ=-90")));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT + "RX=0.2\n"));
        assertNull(DirectionCheckAnalyzer.parse(VALID_REPORT + "OUTCOME=POSE_MEASURED\n"));
    }

    @Test
    public void audioConstantsMatchTheGuidedCheckContract() {
        assertEquals(0, DirectionCheckAnalyzer.AUDIO_LEFT);
        assertEquals(1, DirectionCheckAnalyzer.AUDIO_RIGHT);
        assertEquals(2, DirectionCheckAnalyzer.AUDIO_SIMILAR);
        assertEquals(-1, DirectionCheckAnalyzer.AUDIO_UNKNOWN);
    }

    private static DirectionCheckAnalyzer.PoseSummary pose(
            int count, double rx, double ry, double rz) {
        return new DirectionCheckAnalyzer.PoseSummary(count, 90.0, rx, ry, rz);
    }

    private static String outcome(String report) {
        for (String line : report.split("\\r\\n|\\r|\\n")) {
            if (line.startsWith("OUTCOME=")) return line.substring("OUTCOME=".length());
        }
        throw new AssertionError("Report has no outcome: " + report);
    }
}
