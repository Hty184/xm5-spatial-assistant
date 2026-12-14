package com.xm5.spatial;

import android.media.AudioDeviceInfo;
import android.media.Spatializer;

/** Text mapping kept separate so result interpretation can be unit tested. */
final class AudioText {
    private AudioText() {}

    static String immersiveLevel(int level) {
        switch (level) {
            case Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE:
                return "NONE（系统未声明空间音频能力）";
            case Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_MULTICHANNEL:
                return "MULTICHANNEL（支持多声道空间化）";
            default:
                return "OTHER / " + level;
        }
    }

    static String headTrackingMode(int mode) {
        switch (mode) {
            case -2: return "UNSUPPORTED（不支持）";
            case -1: return "DISABLED（已关闭）";
            case 0: return "OTHER（厂商自定义模式）";
            case 1: return "RELATIVE_WORLD（相对环境）";
            case 2: return "RELATIVE_DEVICE（相对设备/屏幕）";
            default: return "UNKNOWN / " + mode;
        }
    }

    static String deviceType(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: return "Bluetooth A2DP";
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO: return "Bluetooth SCO";
            case AudioDeviceInfo.TYPE_BLE_HEADSET: return "BLE / LE Audio Headset";
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER: return "手机扬声器";
            case AudioDeviceInfo.TYPE_WIRED_HEADSET: return "有线耳机";
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: return "有线耳机";
            default: return "类型 " + type;
        }
    }

    @android.annotation.SuppressLint("InlinedApi")
    static boolean isBluetooth(int type) {
        return type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                || type == AudioDeviceInfo.TYPE_BLE_HEADSET;
    }
}
