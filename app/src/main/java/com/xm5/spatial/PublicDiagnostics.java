package com.xm5.spatial;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.Spatializer;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Diagnostics available to an ordinary, unprivileged Android application. */
final class PublicDiagnostics {
    static final class Snapshot {
        String report = "";
        int immersiveLevel = 0;
        boolean spatializerEnabled;
        boolean spatializerAvailable;
        boolean headTrackerAvailable;
        boolean publicHeadSensorVisible;
        int bluetoothOutputCount;
        boolean spatializerStateRead;
    }

    private PublicDiagnostics() {}

    @SuppressLint("MissingPermission")
    static Snapshot collect(Context context) {
        Snapshot snapshot = new Snapshot();
        StringBuilder out = new StringBuilder();
        out.append("【普通 App 能力检测】\n");
        out.append("设备: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n');
        out.append("系统: Android ").append(Build.VERSION.RELEASE)
                .append(" / API ").append(Build.VERSION.SDK_INT).append('\n');
        out.append("时间: ").append(String.format(Locale.US, "%tF %tT", System.currentTimeMillis(), System.currentTimeMillis())).append("\n\n");

        AudioManager audio = context.getSystemService(AudioManager.class);
        if (audio == null) {
            out.append("AudioManager: 无法获取\n");
            snapshot.report = out.toString();
            return snapshot;
        }

        if (Build.VERSION.SDK_INT < 33) {
            out.append("Spatializer: 需要 Android 13 或更高版本；当前仅提供基础设备检测。\n\n");
        } else try {
            Spatializer spatializer = audio.getSpatializer();
            snapshot.immersiveLevel = spatializer.getImmersiveAudioLevel();
            snapshot.spatializerEnabled = spatializer.isEnabled();
            snapshot.spatializerAvailable = spatializer.isAvailable();
            snapshot.headTrackerAvailable = spatializer.isHeadTrackerAvailable();
            snapshot.spatializerStateRead = true;
            out.append("Spatializer 支持等级: ").append(AudioText.immersiveLevel(snapshot.immersiveLevel)).append('\n');
            out.append("空间音频开关: ").append(yesNo(snapshot.spatializerEnabled)).append('\n');
            out.append("当前输出可空间化: ").append(yesNo(snapshot.spatializerAvailable)).append('\n');
            out.append("系统头部跟踪当前可用: ").append(yesNo(snapshot.headTrackerAvailable)).append("\n\n");
        } catch (Throwable error) {
            out.append("Spatializer 检测失败: ").append(shortError(error)).append("\n\n");
        }

        try {
            SensorManager sensors = context.getSystemService(SensorManager.class);
            List<Sensor> matches = new ArrayList<>();
            if (Build.VERSION.SDK_INT < 33) {
                out.append("头部跟踪传感器: 需要 Android 13 或更高版本。\n");
            } else if (sensors != null) {
                Sensor defaultSensor = sensors.getDefaultSensor(37); // Sensor.TYPE_HEAD_TRACKER
                if (defaultSensor != null) matches.add(defaultSensor);
                for (Sensor sensor : sensors.getSensorList(Sensor.TYPE_ALL)) {
                    boolean isHeadTracker = sensor.getType() == 37
                            || "android.sensor.head_tracker".equals(sensor.getStringType());
                    if (isHeadTracker && !matches.contains(sensor)) matches.add(sensor);
                }
            }
            snapshot.publicHeadSensorVisible = !matches.isEmpty();
            out.append("普通 App 可见的头部传感器: ").append(yesNo(snapshot.publicHeadSensorVisible)).append('\n');
            for (Sensor sensor : matches) {
                out.append("  - ").append(sensor.getName()).append(" / ").append(sensor.getVendor()).append('\n');
            }
            if (Build.VERSION.SDK_INT >= 33 && matches.isEmpty()) {
                out.append("  说明: 无 Root 的独立播放器路线当前不可用。\n");
            }
        } catch (Throwable error) {
            out.append("头部传感器检测失败: ").append(shortError(error)).append('\n');
        }

        out.append("\n【当前音频输出】\n");
        boolean bluetoothPermission = Build.VERSION.SDK_INT < 31
                || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
        out.append("附近设备权限: ").append(bluetoothPermission ? "已授予" : "未授予（部分名称可能不可见）").append('\n');
        try {
            AudioDeviceInfo[] devices = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
            for (AudioDeviceInfo device : devices) {
                if (AudioText.isBluetooth(device.getType())) snapshot.bluetoothOutputCount++;
                out.append("  - ").append(device.getProductName())
                        .append(" / ").append(AudioText.deviceType(device.getType())).append('\n');
            }
            if (devices.length == 0) out.append("  未检测到输出设备\n");
        } catch (Throwable error) {
            out.append("输出设备检测失败: ").append(shortError(error)).append('\n');
        }

        out.append("\n【判定】\n");
        if (snapshot.headTrackerAvailable) {
            out.append("系统报告头部跟踪可用，可继续用 Shizuku 核对设备关联状态。\n");
        } else if (snapshot.publicHeadSensorVisible) {
            out.append("检测到公开头部传感器，可进一步开发无 Root 独立播放器。\n");
        } else {
            out.append("普通接口未确认兼容的索尼头部跟踪。请继续执行 Shizuku 检测；这不会修改系统。\n");
        }
        snapshot.report = out.toString();
        return snapshot;
    }

    private static String yesNo(boolean value) {
        return value ? "是" : "否";
    }

    static String shortError(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
        String message = cause.getMessage();
        return cause.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }
}
