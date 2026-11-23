package com.xm5.spatial;

import androidx.annotation.RequiresApi;
import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.Spatializer;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Coordinates public APIs, privileged Spatializer state and bounded read-only dumps. */
@RequiresApi(33)
final class ShellAudioDiagnostics {
    private ShellAudioDiagnostics() {}

    @SuppressLint({"PrivateApi", "MissingPermission"})
    static String run(Context context) throws Exception {
        AudioManager audio = context.getSystemService(AudioManager.class);
        if (audio == null) throw new IllegalStateException("无法获取 AudioManager");
        Spatializer spatializer = audio.getSpatializer();
        int output = safeOutput(spatializer);
        String outputLabel = currentOutputLabel(audio);
        String headMode = safeHeadMode(spatializer);
        StringBuilder warnings = new StringBuilder();

        String bluetooth = safeDump("bluetooth_manager", warnings);
        String audioDump = safeDump("audio", warnings);
        String policy = safeDump("media.audio_policy", warnings);
        String flinger = safeDump("media.audio_flinger", warnings);
        String report = AudioDumpParser.buildReport(bluetooth, audioDump, policy, flinger,
                outputLabel, output, spatializer.isEnabled(), spatializer.isAvailable(),
                spatializer.isHeadTrackerAvailable(), headMode);
        return report + warnings.toString();
    }

    private static int safeOutput(Spatializer spatializer) {
        try {
            return (Integer) invoke(spatializer, "getOutput");
        } catch (Throwable error) {
            return 0;
        }
    }

    private static String safeHeadMode(Spatializer spatializer) {
        try {
            return AudioText.headTrackingMode((Integer) invoke(spatializer, "getHeadTrackingMode"));
        } catch (Throwable error) {
            return "当前 ROM 未提供模式读取接口";
        }
    }

    private static String safeDump(String service, StringBuilder warnings) {
        try {
            return ShellDump.read(service);
        } catch (Throwable error) {
            warnings.append("\n【ROM 兼容提示】\n").append(service)
                    .append(" 当前不可用，相关字段显示为未知；未输出原始错误内容。\n");
            return "";
        }
    }

    private static String currentOutputLabel(AudioManager audio) {
        String fallback = "当前输出设备未明确识别";
        for (AudioDeviceInfo device : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            String label = device.getProductName() + " / " + AudioText.deviceType(device.getType());
            if (device.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) return label;
            fallback = label;
        }
        return fallback;
    }

    private static Object invoke(Object target, String name) throws Exception {
        try {
            Method method = target.getClass().getMethod(name);
            return method.invoke(target);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            throw error;
        }
    }
}
