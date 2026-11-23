package com.xm5.spatial;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure Java parser for bounded, relevant values in Android audio dumps. */
final class AudioDumpParser {
    private AudioDumpParser() {}

    static String buildReport(String bluetooth, String audio, String policy, String flinger,
            String outputLabel, int apiOutput, boolean enabled, boolean available,
            boolean headAvailable, String headMode) {
        String spatialThread = section(flinger, "Output thread ", "(SPATIALIZER):");
        String threadRoute = find(spatialThread, "(?m)^\\s*Output devices:[^\\(]+\\(([^)]+)\\)", 1);
        String actualOutputLabel = outputLabel;
        if (threadRoute != null && !threadRoute.isEmpty()) {
            actualOutputLabel = threadRoute.contains("BLUETOOTH_A2DP") && outputLabel.contains("A2DP")
                    ? outputLabel : threadRoute + "（AudioFlinger 当前空间输出）";
        }

        StringBuilder out = new StringBuilder("【蓝牙与当前输出】\n");
        out.append("输出设备: ").append(actualOutputLabel).append('\n');
        String codec = find(bluetooth, "mCodecConfig:\\s*\\{codecName:([^,}]+)", 1);
        String codecRate = find(bluetooth, "mCodecConfig:[\\s\\S]*?mSampleRate:[^(]+\\(([^)]+)\\)", 1);
        String codecBits = find(bluetooth, "mCodecConfig:[\\s\\S]*?mBitsPerSample:[^(]+\\(([^)]+)\\)", 1);
        String codecChannels = find(bluetooth, "mCodecConfig:[\\s\\S]*?mChannelMode:[^(]+\\(([^)]+)\\)", 1);
        if (codec == null) codec = find(bluetooth, "(?m)^\\s*Current Codec:\\s*(\\S+)", 1);
        out.append("蓝牙编码: ").append(unknown(codec)).append('\n');
        out.append("蓝牙编码格式: ").append(unknown(codecRate)).append(" Hz / ")
                .append(unknown(codecBits)).append(" bit / ").append(unknown(codecChannels)).append('\n');
        String playing = find(bluetooth, "(?m)^\\s*mIsPlaying:\\s*(\\S+)", 1);
        out.append("A2DP 正在播放: ").append(unknown(playing)).append("\n\n");

        String policyHandle = find(policy, "I/O handle:\\s*(\\d+);\\s*IOProfile name:spatial_out", 1);
        String policyLatency = find(policy, "IOProfile name:spatial_out[^\\n]*Latency:\\s*(\\d+)", 1);
        String policyRate = find(policy, "IOProfile name:spatial_out[\\s\\S]*?AUDIO_FORMAT[^;]+;\\s*(\\d+);\\s*Channel mask", 1);
        String policyFormat = find(policy, "IOProfile name:spatial_out[\\s\\S]*?(AUDIO_FORMAT_[A-Z0-9_]+);", 1);
        String threadRate = find(spatialThread, "(?m)^\\s*Sample rate:\\s*(\\d+)", 1);
        String threadFormat = find(spatialThread, "(?m)^\\s*HAL format:[^\\(]+\\(([^)]+)\\)", 1);
        String threadChannels = find(spatialThread, "(?m)^\\s*Channel count:\\s*(\\d+)", 1);
        String threadMask = find(spatialThread, "(?m)^\\s*Mixer channel Mask:\\s*([^\\n]+)", 1);
        String threadWriteLatency = find(spatialThread,
                "Threadloop write latency stats:\\s*ave=([0-9.]+)", 1);
        String lowLatency = find(audio, "has FEATURE_AUDIO_SPATIAL_HEADTRACKING_LOW_LATENCY:(\\w+)", 1);
        int dumpOutput = parseInt(find(audio, "(?m)^\\s*mSpatOutput:(\\d+)", 1), 0);
        int output = apiOutput != 0 ? apiOutput : dumpOutput;

        out.append("【Spatializer 实际输出】\n");
        out.append("系统偏好已开启: ").append(enabled).append("；当前输出可用: ").append(available).append('\n');
        out.append("头部跟踪可用: ").append(headAvailable).append("；模式: ").append(headMode).append('\n');
        out.append("getOutput() 输出流 ID: ").append(apiOutput).append('\n');
        out.append("AudioService mSpatOutput: ").append(dumpOutput).append('\n');
        out.append("AudioPolicy spatial_out I/O handle: ").append(unknown(policyHandle)).append('\n');
        out.append("实际输出判定: ").append(output != 0 ? "有实际空间音频输出流" : "无实际输出流（ID 0）").append('\n');
        out.append("输出格式: ").append(threadRate != null ? threadRate : unknown(policyRate)).append(" Hz / ")
                .append(threadFormat != null ? threadFormat : unknown(policyFormat)).append(" / ")
                .append(threadChannels != null ? threadChannels + " 声道" : "声道数未知").append('\n');
        out.append("空间混音输入掩码: ").append(unknown(threadMask)).append('\n');
        out.append("AudioPolicy 缓冲延迟: ").append(unknown(policyLatency)).append(" ms\n");
        out.append("AudioFlinger 写延迟均值: ").append(unknown(threadWriteLatency))
                .append(" ms（含当前蓝牙缓冲，非姿态专属延迟）\n");
        out.append("头部跟踪低延迟特性: ").append(unknown(lowLatency)).append("\n\n");

        out.append("【当前音频效果器】\n");
        String currentEffect = find(audio, "(?m)^Current active effect:\\s*([^\\n]+)", 1);
        String effectMap = find(audio, "(?m)^Device -> Effect map:\\s*([^\\n]+)", 1);
        out.append("AudioService 当前音效: ").append(unknown(currentEffect)).append('\n');
        out.append("设备音效映射: ").append(unknown(effectMap)).append('\n');
        List<String> effects = parseEnabledEffects(policy, output != 0 ? String.valueOf(output) : policyHandle);
        if (effects.isEmpty()) effects = parseThreadEffects(spatialThread);
        out.append("当前空间输出上的已启用效果: ");
        if (effects.isEmpty()) out.append("未解析到（不等于不存在）\n");
        else out.append(String.join(", ", effects)).append('\n');
        out.append("重复处理评估: ").append(assessDuplicates(currentEffect, effects)).append('\n');
        out.append("说明: Music Volume Listener 是监听组件，不单独据此判定为第二次空间化。\n");
        return out.toString();
    }

    static List<String> parseEnabledEffects(String policy, String outputHandle) {
        Set<String> names = new LinkedHashSet<>();
        if (outputHandle == null || outputHandle.isEmpty() || "0".equals(outputHandle)) {
            return new ArrayList<>(names);
        }
        Pattern blockPattern = Pattern.compile(
                "(?m)^\\s*\\d+\\. Effect ID:[\\s\\S]*?(?=^\\s*\\d+\\. Effect ID:|\\Z)");
        Pattern handlePattern = Pattern.compile(
                "Attached to I/O handle:\\s*" + Pattern.quote(outputHandle) + ";");
        Pattern namePattern = Pattern.compile("Music Effect\\?[^;\"]*;\\s*\"([^\"]+)\"");
        Matcher blocks = blockPattern.matcher(policy);
        while (blocks.find()) {
            String block = blocks.group();
            if (!handlePattern.matcher(block).find() || !block.contains("Enabled; Active")) continue;
            Matcher name = namePattern.matcher(block);
            if (name.find()) names.add(name.group(1).trim());
        }
        return new ArrayList<>(names);
    }

    private static List<String> parseThreadEffects(String spatialThread) {
        Set<String> names = new LinkedHashSet<>();
        Matcher matcher = Pattern.compile("(?m)^\\s*- name:\\s*([^\\n]+)").matcher(spatialThread);
        while (matcher.find()) names.add(matcher.group(1).trim());
        return new ArrayList<>(names);
    }

    private static String assessDuplicates(String currentEffect, List<String> effects) {
        Set<String> spatialEffects = new LinkedHashSet<>();
        for (String effect : effects) {
            String lower = effect.toLowerCase(Locale.US);
            if (lower.contains("spatial") && !lower.contains("listener")) spatialEffects.add(lower);
        }
        if (spatialEffects.size() > 1) {
            return "发现多个已启用的空间效果器，存在重复空间化风险，建议逐个关闭并做 A/B 对比。";
        }
        boolean otherEffectActive = currentEffect != null
                && !"none".equalsIgnoreCase(currentEffect.trim())
                && !"null".equalsIgnoreCase(currentEffect.trim());
        if (otherEffectActive && !effects.isEmpty()) {
            return "检测到 " + currentEffect.trim() + " 与 " + String.join(", ", effects)
                    + " 联合处理；尚不能确认重复空间化，建议关闭其他音效做 A/B 验证。";
        }
        return "未发现足够证据确认重复空间化。";
    }

    private static String section(String text, String startMarker, String requiredOnStartLine) {
        int start = text.indexOf(startMarker);
        while (start >= 0) {
            int lineEnd = text.indexOf('\n', start);
            if (lineEnd < 0) lineEnd = text.length();
            String firstLine = text.substring(start, lineEnd);
            if (firstLine.contains(requiredOnStartLine)) {
                int next = text.indexOf("\nOutput thread ", lineEnd);
                return next >= 0 ? text.substring(start, next) : text.substring(start);
            }
            start = text.indexOf(startMarker, lineEnd);
        }
        return "";
    }

    private static String find(String text, String regex, int group) {
        if (text == null || text.isEmpty()) return null;
        Matcher matcher = Pattern.compile(regex).matcher(text);
        return matcher.find() ? matcher.group(group).trim() : null;
    }

    private static int parseInt(String value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(value);
        } catch (NumberFormatException error) {
            return fallback;
        }
    }

    private static String unknown(String value) {
        return value == null || value.isEmpty() ? "未知" : value;
    }
}
