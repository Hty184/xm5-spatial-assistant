package com.xm5.spatial;

import androidx.annotation.RequiresApi;
import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.Spatializer;
import android.os.Process;
import android.os.SystemClock;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Calls existing Android audio-system capabilities from a Shizuku shell service. */
@RequiresApi(33)
@SuppressLint("PrivateApi")
final class ShellAudioController {
    private ShellAudioController() {}

    static String diagnose(Context context) {
        Spatializer spatializer = spatializer(context);
        StringBuilder out = new StringBuilder("【Shizuku / Android 音频系统检测】\n");
        out.append("运行身份: ").append(ShizukuIdentity.label(Process.myUid())).append('\n');
        out.append("支持等级: ").append(AudioText.immersiveLevel(spatializer.getImmersiveAudioLevel())).append('\n');
        out.append("空间音频开关: ").append(yesNo(spatializer.isEnabled())).append('\n');
        out.append("当前输出可空间化: ").append(yesNo(spatializer.isAvailable())).append('\n');
        out.append("头部跟踪当前可用: ").append(yesNo(spatializer.isHeadTrackerAvailable())).append('\n');
        out.append("当前头部跟踪模式: ").append(safe(() -> AudioText.headTrackingMode(
                (Integer) invoke(spatializer, "getHeadTrackingMode")))).append('\n');
        out.append("期望头部跟踪模式: ").append(safe(() -> AudioText.headTrackingMode(
                (Integer) invoke(spatializer, "getDesiredHeadTrackingMode")))).append('\n');
        out.append("支持的头部跟踪模式: ").append(safe(() -> String.valueOf(
                invoke(spatializer, "getSupportedHeadTrackingModes")))).append("\n\n");

        AudioManager audio = audio(context);
        AudioDeviceInfo[] outputs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        List<AudioDeviceInfo> trackers = new ArrayList<>();
        int successfulQueries = 0;
        int failedQueries = 0;
        for (AudioDeviceInfo device : outputs) {
            String label = device.getProductName() + " / " + AudioText.deviceType(device.getType());
            try {
                Object attributes = attributesFor(device);
                boolean hasTracker = (Boolean) invoke(spatializer, "hasHeadTracker",
                        new Class<?>[]{audioDeviceAttributesClass()}, attributes);
                successfulQueries++;
                out.append("输出: ").append(label).append('\n');
                out.append("  已关联头 tracker: ").append(yesNo(hasTracker)).append('\n');
                if (hasTracker) {
                    trackers.add(device);
                    boolean enabled = (Boolean) invoke(spatializer, "isHeadTrackerEnabled",
                            new Class<?>[]{audioDeviceAttributesClass()}, attributes);
                    out.append("  设备头 tracker 已开启: ").append(yesNo(enabled)).append('\n');
                }
            } catch (Throwable error) {
                failedQueries++;
                out.append("输出: ").append(label).append('\n');
                out.append("  检测失败: ").append(PublicDiagnostics.shortError(error)).append('\n');
            }
        }
        if (trackers.isEmpty()) {
            if (outputs.length == 0) {
                out.append("\nOUTCOME=NO_OUTPUT_DEVICES\n");
                out.append("结论: 当前没有可查询的音频输出，无法判断索尼设备能力。\n");
            } else if (failedQueries > 0) {
                out.append("\nOUTCOME=INCONCLUSIVE\n");
                out.append("结论: 无法完整判定设备关联状态（成功查询 ").append(successfulQueries)
                        .append(" 个，失败 ").append(failedQueries).append(" 个）。\n");
                out.append("查询失败不能等同于“不支持”，请先排除当前 ROM 的权限或接口差异。\n");
            } else {
                out.append("\nOUTCOME=NO_ASSOCIATED_TRACKER\n");
                out.append("结论: 所有输出均查询成功，系统没有报告已关联的头部跟踪设备。\n");
                out.append("此时不能靠 App 强行补出耳机驱动；请勿把其他开关当成头部跟踪。\n");
            }
        } else {
            out.append("\nOUTCOME=CANDIDATES_FOUND\n");
            out.append("结论: 检测到 ").append(trackers.size()).append(" 个头 tracker 候选。\n");
            if (failedQueries > 0) out.append("另有 ").append(failedQueries).append(" 个输出查询失败，结果并不完整。\n");
            out.append("开启操作只会选择 WF/WH-1000X 系列且已关联头 tracker 的设备，不会使用其他耳机代替。\n");
        }
        return out.toString();
    }

    static String setSpatializerEnabled(Context context, boolean enabled) throws Exception {
        Spatializer spatializer = spatializer(context);
        invoke(spatializer, "setEnabled", new Class<?>[]{boolean.class}, enabled);
        boolean actual = spatializer.isEnabled();
        for (int attempt = 0; actual != enabled && attempt < 4; attempt++) {
            SystemClock.sleep(200);
            actual = spatializer.isEnabled();
        }
        StringBuilder out = new StringBuilder();
        out.append("OUTCOME=").append(actual == enabled ? "VERIFIED" : "NOT_APPLIED").append('\n');
        out.append("请求空间音频开关: ").append(yesNo(enabled)).append('\n');
        out.append("系统回读开关: ").append(yesNo(actual)).append('\n');
        out.append("当前输出可空间化: ").append(yesNo(spatializer.isAvailable())).append('\n');
        if (actual != enabled) {
            out.append("系统未接受该设置。当前 ROM 可能拒绝 shell 权限或不支持此能力。\n");
        } else if (enabled && !spatializer.isAvailable()) {
            out.append("偏好已开启，但当前音频输出仍不可空间化；请确认索尼耳机通过经典蓝牙/A2DP 连接。\n");
        }
        return out.toString();
    }

    static String setHeadTrackingEnabled(Context context, boolean enabled,
            boolean frontCorrection) throws Exception {
        Spatializer spatializer = spatializer(context);
        String resetTransformResult = enabled
                ? null : applyScreenToStageTransform(spatializer, false);
        SelectionResult selection = selectSonyHeadTracker(context, spatializer);
        if (selection.ambiguous) {
            return "OUTCOME=AMBIGUOUS_SONY_DEVICES\n"
                    + "检测到多个兼容的索尼头部跟踪设备：" + selection.candidateNames + "\n"
                    + "为避免误操作其他耳机，本次未修改跟踪设置。请只保留一个目标设备后重试。\n"
                    + (resetTransformResult == null ? "" : "手机前方声场校正: " + resetTransformResult);
        }
        AudioDeviceInfo selected = selection.device;
        if (selected == null) {
            return "OUTCOME=SONY_DEVICE_NOT_FOUND\n"
                    + "当前输出中没有明确识别到 WF/WH-1000X 系列头部跟踪设备。\n"
                    + "查询成功 " + selection.successfulQueries + " 个，失败 " + selection.failedQueries + " 个。\n"
                    + (selection.totalOutputs == 0
                            ? "当前没有音频输出，请先连接耳机。\n"
                            : selection.failedQueries > 0
                            ? "存在查询失败，因此无法断定系统不支持；请先查看深度检测报告。\n"
                            : "所有输出均查询成功，但未找到名称匹配且已关联头 tracker 的索尼目标。\n")
                    + "未选择其他品牌或型号的耳机，未修改头部跟踪设置。\n"
                    + (resetTransformResult == null ? "" : "手机前方声场校正: " + resetTransformResult);
        }

        Object attributes = attributesFor(selected);
        invoke(spatializer, "setHeadTrackerEnabled",
                new Class<?>[]{boolean.class, audioDeviceAttributesClass()}, enabled, attributes);

        Integer selectedMode = null;
        if (enabled) {
            @SuppressWarnings("unchecked")
            List<Integer> modes = (List<Integer>) invoke(spatializer, "getSupportedHeadTrackingModes");
            if (modes != null) {
                if (modes.contains(2)) selectedMode = 2; // relative to device/screen
                else if (modes.contains(1)) selectedMode = 1; // fallback: relative to world
                else if (modes.contains(0)) selectedMode = 0; // vendor-specific mode
            }
            if (selectedMode != null) {
                invoke(spatializer, "setDesiredHeadTrackingMode",
                        new Class<?>[]{int.class}, selectedMode);
            }
            // An empty mode list must not turn an already active vendor-specific mode off.
        } else {
            invoke(spatializer, "setDesiredHeadTrackingMode", new Class<?>[]{int.class}, -1);
        }

        boolean applyFrontCorrection = enabled && frontCorrection
                && selectedMode != null && (selectedMode == 1 || selectedMode == 2);
        String transformResult = enabled
                ? applyScreenToStageTransform(spatializer, applyFrontCorrection)
                : resetTransformResult;

        boolean actual = false;
        int actualMode = -2;
        boolean available = false;
        boolean stateApplied = false;
        boolean verified = false;
        for (int attempt = 0; attempt < 5; attempt++) {
            actual = (Boolean) invoke(spatializer, "isHeadTrackerEnabled",
                    new Class<?>[]{audioDeviceAttributesClass()}, attributes);
            actualMode = (Integer) invoke(spatializer, "getHeadTrackingMode");
            available = spatializer.isHeadTrackerAvailable();
            boolean modeActive = actualMode != -1 && actualMode != -2;
            stateApplied = actual == enabled && (enabled ? modeActive : actualMode == -1);
            verified = stateApplied && (!enabled || available);
            if (verified || (!enabled && stateApplied)) break;
            SystemClock.sleep(200);
        }
        String outcome;
        if (!stateApplied) outcome = "NOT_APPLIED";
        else if (!enabled) outcome = "DISABLED";
        else if (available) outcome = "DEVICE_SETTING_VERIFIED";
        else outcome = "ENABLED_BUT_UNAVAILABLE";
        StringBuilder out = new StringBuilder();
        out.append("OUTCOME=").append(outcome).append('\n');
        out.append("目标设备: ").append(selected.getProductName()).append(" / ")
                .append(AudioText.deviceType(selected.getType())).append('\n');
        out.append("设备头 tracker 回读: ").append(yesNo(actual)).append('\n');
        if (enabled) {
            out.append("请求跟踪模式: ").append(selectedMode == null
                    ? "保留系统/厂商模式" : AudioText.headTrackingMode(selectedMode)).append('\n');
            String reference = selectedMode != null && selectedMode == 2
                    ? "相对设备/手机屏幕"
                    : selectedMode != null && selectedMode == 1
                            ? "相对环境/世界；重新居中后由 180°校正调整声场朝向"
                            : "厂商自定义或未知参考系";
            out.append("方向参考: ").append(reference).append('\n');
        }
        out.append("头部跟踪模式回读: ").append(AudioText.headTrackingMode(actualMode)).append('\n');
        out.append("Spatializer 头部跟踪可用: ").append(yesNo(available)).append('\n');
        out.append("手机前方声场校正: ").append(transformResult).append('\n');
        if (verified) {
            out.append("ROUTE_VERIFICATION=LIMITED\n");
            out.append("已验证所选索尼设备的设置，但模式/可用性是系统当前全局状态；");
            out.append("仍需在实际播放中确认音频已路由到该耳机，不能仅凭此结果宣称功能完全生效。\n");
        } else {
            out.append("设置未被系统完整接受或当前输出不可用，请保存报告用于定位当前 ROM 的兼容性问题。\n");
        }
        return out.toString();
    }

    static String recenterHeadTracker(Context context, boolean frontCorrection) throws Exception {
        Spatializer spatializer = spatializer(context);
        int mode = (Integer) invoke(spatializer, "getHeadTrackingMode");
        boolean available = spatializer.isHeadTrackerAvailable();
        if (mode == -1 || mode == -2 || !available) {
            return "OUTCOME=NOT_ACTIVE\n当前头部跟踪未启用或不可用，未发送重新居中请求。\n"
                    + "模式回读: " + AudioText.headTrackingMode(mode) + "\n"
                    + "Spatializer 头部跟踪可用: " + yesNo(available);
        }
        invoke(spatializer, "recenterHeadTracker");
        boolean applyFrontCorrection = (mode == 1 || mode == 2) && frontCorrection;
        String transformResult = applyScreenToStageTransform(spatializer, applyFrontCorrection);
        return "OUTCOME=COMMAND_SENT\n已向 Android 音频系统发送重新居中请求。\n"
                + "手机前方声场校正: " + transformResult + "\n"
                + "该接口没有姿态回读；请在同一段音频中验证声源前后位置。";
    }

    /**
     * Sets the system-wide soundstage pose. Android's head-tracking frame uses +Y as forward and
     * +Z as up. A half-turn around Z reverses the stage's front/back orientation in either
     * standard relative mode. The caller only enables this for RELATIVE_WORLD or RELATIVE_DEVICE.
     */
    private static String applyScreenToStageTransform(Spatializer spatializer, boolean front) {
        float yaw = front ? (float) Math.PI : 0f;
        float[] transform = {0f, 0f, 0f, 0f, 0f, yaw};
        try {
            invoke(spatializer, "setGlobalTransform", new Class<?>[]{float[].class}, transform);
            return front
                    ? "已请求 180°绕 Z 轴旋转（RELATIVE_WORLD/RELATIVE_DEVICE；系统接口不提供变换回读）"
                    : "已请求恢复零变换（系统接口不提供变换回读）";
        } catch (Throwable error) {
            return "设置失败 / " + PublicDiagnostics.shortError(error);
        }
    }

    @SuppressLint("MissingPermission")
    private static SelectionResult selectSonyHeadTracker(Context context, Spatializer spatializer) {
        SelectionResult result = new SelectionResult();
        AudioDeviceInfo[] outputs = audio(context).getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        result.totalOutputs = outputs.length;
        StringBuilder candidates = new StringBuilder();
        for (AudioDeviceInfo device : outputs) {
            try {
                Object attributes = attributesFor(device);
                boolean hasTracker = (Boolean) invoke(spatializer, "hasHeadTracker",
                        new Class<?>[]{audioDeviceAttributesClass()}, attributes);
                result.successfulQueries++;
                if (hasTracker && SonyDeviceMatcher.isSony1000XSeries(
                        String.valueOf(device.getProductName()))) {
                    if (result.device != null) result.ambiguous = true;
                    result.device = device;
                    if (candidates.length() > 0) candidates.append("、");
                    candidates.append(device.getProductName());
                }
            } catch (Throwable error) {
                result.failedQueries++;
            }
        }
        result.candidateNames = candidates.toString();
        if (result.ambiguous) result.device = null;
        return result;
    }

    private static Object attributesFor(AudioDeviceInfo device) throws Exception {
        return audioDeviceAttributesClass().getConstructor(AudioDeviceInfo.class).newInstance(device);
    }

    private static Class<?> audioDeviceAttributesClass() throws ClassNotFoundException {
        // @SystemApi class: referenced reflectively inside the Shizuku user service only.
        return Class.forName("android.media.AudioDeviceAttributes");
    }

    private static AudioManager audio(Context context) {
        AudioManager audio = context.getSystemService(AudioManager.class);
        if (audio == null) throw new IllegalStateException("Shizuku 进程中无法获取 AudioManager");
        return audio;
    }

    private static Spatializer spatializer(Context context) {
        return audio(context).getSpatializer();
    }

    private static Object invoke(Object target, String name) throws Exception {
        return invoke(target, name, new Class<?>[0]);
    }

    private static Object invoke(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        try {
            Method method = target.getClass().getMethod(name, types);
            return method.invoke(target, args);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            throw error;
        }
    }

    private static String safe(CheckedSupplier supplier) {
        try {
            return supplier.get();
        } catch (Throwable error) {
            return "读取失败 / " + PublicDiagnostics.shortError(error);
        }
    }

    private static String yesNo(boolean value) {
        return value ? "是" : "否";
    }

    private interface CheckedSupplier {
        String get() throws Exception;
    }

    private static final class SelectionResult {
        AudioDeviceInfo device;
        int successfulQueries;
        int failedQueries;
        int totalOutputs;
        boolean ambiguous;
        String candidateNames = "";
    }
}
