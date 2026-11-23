package com.xm5.spatial;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pure Java diagnosis for a guided left/right head-turn check.
 *
 * <p>The rotation components are named RX/RY/RZ only. No component is assumed to be a physical
 * yaw axis, and this class never derives or applies a sign correction.</p>
 */
public final class DirectionCheckAnalyzer {
    public static final int AUDIO_LEFT = 0;
    public static final int AUDIO_RIGHT = 1;
    public static final int AUDIO_SIMILAR = 2;
    public static final int AUDIO_UNKNOWN = -1;

    private static final int MIN_SAMPLE_COUNT = 10;
    private static final double MIN_MOVEMENT_RAD = 0.035;
    private static final double MIN_AXIS_SEPARATION_RAD = 0.04;
    private static final String[] AXIS_NAMES = {"RX", "RY", "RZ"};

    private DirectionCheckAnalyzer() {}

    /** Immutable values parsed from one POSE_MEASURED report. */
    public static final class PoseSummary {
        public final int count;
        public final double hz;
        public final double rx;
        public final double ry;
        public final double rz;

        public PoseSummary(int count, double hz, double rx, double ry, double rz) {
            this.count = count;
            this.hz = hz;
            this.rx = rx;
            this.ry = ry;
            this.rz = rz;
        }
    }

    /**
     * Parses key=value lines containing OUTCOME=POSE_MEASURED and all pose fields.
     * Missing fields, a different outcome, duplicate pose fields, or malformed values return null.
     */
    public static PoseSummary parse(String report) {
        if (report == null) return null;

        Map<String, String> fields = new HashMap<>();
        String[] lines = report.split("\\r\\n|\\r|\\n", -1);
        for (String line : lines) {
            int equals = line.indexOf('=');
            if (equals <= 0) continue;
            String key = line.substring(0, equals).trim();
            if (!isPoseField(key)) continue;
            if (fields.containsKey(key)) return null;
            fields.put(key, line.substring(equals + 1).trim());
        }

        if (!"POSE_MEASURED".equals(fields.get("OUTCOME"))) return null;
        if (!fields.containsKey("COUNT") || !fields.containsKey("HZ")
                || !fields.containsKey("RX") || !fields.containsKey("RY")
                || !fields.containsKey("RZ")) {
            return null;
        }

        try {
            int count = Integer.parseInt(fields.get("COUNT"));
            double hz = Double.parseDouble(fields.get("HZ"));
            double rx = Double.parseDouble(fields.get("RX"));
            double ry = Double.parseDouble(fields.get("RY"));
            double rz = Double.parseDouble(fields.get("RZ"));
            if (count < 0 || !Double.isFinite(hz) || hz < 0
                    || !Double.isFinite(rx) || !Double.isFinite(ry) || !Double.isFinite(rz)) {
                return null;
            }
            return new PoseSummary(count, hz, rx, ry, rz);
        } catch (NumberFormatException error) {
            return null;
        }
    }

    /**
     * Compares left-baseline and right-baseline, then evaluates world-locked audio only when
     * both turns have clear, opposing changes on the dominant numeric rotation axis.
     */
    public static String analyze(PoseSummary baseline, PoseSummary left, PoseSummary right,
            int audioLeft, int audioRight) {
        if (baseline == null || left == null || right == null) {
            return "【引导转头方向诊断】\n"
                    + "OUTCOME=POSE_INCONCLUSIVE\n"
                    + "缺少基准、左转或右转姿态摘要，无法进行方向比较。\n";
        }
        if (!hasFiniteValues(baseline) || !hasFiniteValues(left) || !hasFiniteValues(right)) {
            return "【引导转头方向诊断】\n"
                    + "OUTCOME=POSE_INCONCLUSIVE\n"
                    + "姿态摘要包含非有限数值或无效更新率，无法进行方向比较。\n";
        }

        double[] leftChange = {
                left.rx - baseline.rx,
                left.ry - baseline.ry,
                left.rz - baseline.rz
        };
        double[] rightChange = {
                right.rx - baseline.rx,
                right.ry - baseline.ry,
                right.rz - baseline.rz
        };
        if (!areFinite(leftChange) || !areFinite(rightChange)) {
            return "【引导转头方向诊断】\n"
                    + "OUTCOME=POSE_INCONCLUSIVE\n"
                    + "姿态差值超出可计算范围，无法进行方向比较。\n";
        }

        int dominantAxis = dominantAxis(leftChange, rightChange);
        double leftDominant = leftChange[dominantAxis];
        double rightDominant = rightChange[dominantAxis];
        double separation = Math.abs(leftDominant - rightDominant);
        if (!Double.isFinite(separation)) {
            return "【引导转头方向诊断】\n"
                    + "OUTCOME=POSE_INCONCLUSIVE\n"
                    + "轴向分离量超出可计算范围，无法进行方向比较。\n";
        }

        boolean lowSamples = baseline.count < MIN_SAMPLE_COUNT
                || left.count < MIN_SAMPLE_COUNT || right.count < MIN_SAMPLE_COUNT;
        boolean smallMotion = Math.abs(leftDominant) < MIN_MOVEMENT_RAD
                || Math.abs(rightDominant) < MIN_MOVEMENT_RAD
                || separation < MIN_AXIS_SEPARATION_RAD;
        boolean opposing = (leftDominant > 0 && rightDominant < 0)
                || (leftDominant < 0 && rightDominant > 0);

        String outcome;
        String explanation;
        if (lowSamples || smallMotion) {
            outcome = "INSUFFICIENT_MOTION";
            explanation = "样本不足，或左右转主导轴变化/轴向分离量未达到阈值，无法可靠判断方向。"
                    + "请让三个阶段都至少有 10 个样本，并分别完成清晰、幅度足够的左右转。";
        } else if (!opposing) {
            outcome = "POSE_INCONCLUSIVE";
            explanation = "左右转在主导轴上的变化没有呈相反符号，本次姿态不能可靠区分左右方向；"
                    + "请先复测姿态，暂不使用音频结果判定渲染方向。";
        } else if (audioLeft == AUDIO_RIGHT && audioRight == AUDIO_LEFT) {
            outcome = "DIRECTION_OK";
            explanation = "传感器在主导轴上检测到方向相反的清晰转动；两次音频均符合世界锁定声场预期，"
                    + "左右方向一致。";
        } else if (audioLeft == AUDIO_LEFT && audioRight == AUDIO_RIGHT) {
            outcome = "SUSPECT_RENDER_REVERSED";
            explanation = "传感器能够区分左右方向，但两次音频都与世界锁定预期恰好相反，"
                    + "疑似系统渲染左右反转。请检查系统空间音频渲染与声道映射，不要直接修改传感器符号。";
        } else if (!isDirectionalAudio(audioLeft) || !isDirectionalAudio(audioRight)) {
            outcome = "AUDIO_INCONCLUSIVE";
            explanation = "传感器已检测到清晰的反向转动，但至少一次音频为相似、未知或非法值，"
                    + "无法判定系统渲染方向。";
        } else {
            outcome = "MIXED_RESULT";
            explanation = "传感器已能区分左右方向，但两次音频既非全部符合预期，也非全部恰好相反，"
                    + "属于混合或不一致结果；请复测并检查播放内容与声道状态。";
        }

        return buildReport(outcome, explanation, baseline, left, right, leftChange, rightChange,
                dominantAxis, separation, audioLeft, audioRight);
    }

    private static String buildReport(String outcome, String explanation,
            PoseSummary baseline, PoseSummary left, PoseSummary right,
            double[] leftChange, double[] rightChange, int dominantAxis, double separation,
            int audioLeft, int audioRight) {
        StringBuilder out = new StringBuilder("【引导转头方向诊断】\n");
        out.append("OUTCOME=").append(outcome).append('\n');
        out.append("样本数: 基准=").append(baseline.count)
                .append("；左转=").append(left.count)
                .append("；右转=").append(right.count).append('\n');
        out.append(String.format(Locale.US, "更新率(Hz): 基准=%.3f；左转=%.3f；右转=%.3f%n",
                baseline.hz, left.hz, right.hz));
        out.append(String.format(Locale.US,
                "左转-基准(rad): RX=%+.6f；RY=%+.6f；RZ=%+.6f%n",
                leftChange[0], leftChange[1], leftChange[2]));
        out.append(String.format(Locale.US,
                "右转-基准(rad): RX=%+.6f；RY=%+.6f；RZ=%+.6f%n",
                rightChange[0], rightChange[1], rightChange[2]));
        out.append(String.format(Locale.US,
                "主导轴: %s（轴索引 %d）；左转变化=%+.6f rad；右转变化=%+.6f rad；"
                        + "轴向分离量=%.6f rad%n",
                AXIS_NAMES[dominantAxis], dominantAxis, leftChange[dominantAxis],
                rightChange[dominantAxis], separation));
        out.append("判定阈值: 每份样本>=10；左右转主导轴变化绝对值均>=0.035 rad；"
                + "轴向分离量>=0.040 rad\n");
        out.append("世界锁定音频期望: 左转=AUDIO_RIGHT(1)；右转=AUDIO_LEFT(0)\n");
        out.append("实际音频: 左转=").append(audioLabel(audioLeft))
                .append("；右转=").append(audioLabel(audioRight)).append('\n');
        out.append(explanation).append('\n');
        return out.toString();
    }

    private static int dominantAxis(double[] leftChange, double[] rightChange) {
        int dominant = 0;
        double largestSeparation = Math.abs(leftChange[0] - rightChange[0]);
        for (int axis = 1; axis < 3; axis++) {
            double separation = Math.abs(leftChange[axis] - rightChange[axis]);
            if (separation > largestSeparation) {
                dominant = axis;
                largestSeparation = separation;
            }
        }
        return dominant;
    }

    private static boolean isPoseField(String key) {
        return "OUTCOME".equals(key) || "COUNT".equals(key) || "HZ".equals(key)
                || "RX".equals(key) || "RY".equals(key) || "RZ".equals(key);
    }

    private static boolean hasFiniteValues(PoseSummary pose) {
        return Double.isFinite(pose.hz) && pose.hz >= 0
                && Double.isFinite(pose.rx) && Double.isFinite(pose.ry) && Double.isFinite(pose.rz);
    }

    private static boolean areFinite(double[] values) {
        for (double value : values) {
            if (!Double.isFinite(value)) return false;
        }
        return true;
    }

    private static boolean isDirectionalAudio(int audio) {
        return audio == AUDIO_LEFT || audio == AUDIO_RIGHT;
    }

    private static String audioLabel(int audio) {
        switch (audio) {
            case AUDIO_LEFT:
                return "AUDIO_LEFT(0)";
            case AUDIO_RIGHT:
                return "AUDIO_RIGHT(1)";
            case AUDIO_SIMILAR:
                return "AUDIO_SIMILAR(2)";
            case AUDIO_UNKNOWN:
                return "AUDIO_UNKNOWN(-1)";
            default:
                return "INVALID(" + audio + ")";
        }
    }
}
