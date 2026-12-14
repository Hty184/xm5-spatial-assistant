package com.xm5.spatial;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Build;
import android.os.Process;

/**
 * Shizuku user service running as ADB shell (UID 2000) or root (UID 0).
 * Shizuku user-service processes are not subject to non-SDK API restrictions.
 */
@SuppressLint("NewApi") // Every privileged operation is guarded by checkPreconditions() at runtime.
public final class Xm5ShizukuService extends IXm5ShizukuService.Stub {
    private final Context context;

    public Xm5ShizukuService() {
        this.context = null;
    }

    public Xm5ShizukuService(Context context) {
        this.context = context;
    }

    @Override
    public String diagnose() {
        String precondition = checkPreconditions();
        if (precondition != null) return precondition;
        try {
            return ShellAudioController.diagnose(context);
        } catch (Throwable error) {
            return "OUTCOME=ERROR\n" + PublicDiagnostics.shortError(error);
        }
    }

    @Override
    public String setSpatializerEnabled(boolean enabled) {
        String precondition = checkPreconditions();
        if (precondition != null) return precondition;
        try {
            return ShellAudioController.setSpatializerEnabled(context, enabled);
        } catch (Throwable error) {
            return "OUTCOME=ERROR\n" + PublicDiagnostics.shortError(error);
        }
    }

    @Override
    public String setHeadTrackingEnabled(boolean enabled, boolean frontCorrection) {
        String precondition = checkPreconditions();
        if (precondition != null) return precondition;
        try {
            return ShellAudioController.setHeadTrackingEnabled(context, enabled, frontCorrection);
        } catch (Throwable error) {
            return "OUTCOME=ERROR\n" + PublicDiagnostics.shortError(error);
        }
    }

    @Override
    public String recenterHeadTracker(boolean frontCorrection) {
        String precondition = checkPreconditions();
        if (precondition != null) return precondition;
        try {
            return ShellAudioController.recenterHeadTracker(context, frontCorrection);
        } catch (Throwable error) {
            return "OUTCOME=ERROR\n" + PublicDiagnostics.shortError(error);
        }
    }

    @Override
    public String runAudioDiagnostics() {
        String precondition = checkPreconditions();
        if (precondition != null) return precondition;
        try {
            return ShellAudioDiagnostics.run(context);
        } catch (Throwable error) {
            return "OUTCOME=ERROR\n" + PublicDiagnostics.shortError(error);
        }
    }

    @Override
    public String measureHeadPose(int durationMs) {
        String precondition = checkPreconditions();
        if (precondition != null) return precondition;
        try {
            return HeadPoseMeasurement.measure(context, durationMs);
        } catch (Throwable error) {
            return "OUTCOME=ERROR\n" + PublicDiagnostics.shortError(error);
        }
    }

    @Override
    public String measureDirectionPose(int durationMs) {
        String precondition = checkPreconditions();
        if (precondition != null) return precondition;
        try {
            return DirectionPoseMeasurement.measure(context, durationMs);
        } catch (Throwable error) {
            return "OUTCOME=ERROR\n" + PublicDiagnostics.shortError(error);
        }
    }

    private String checkPreconditions() {
        if (Build.VERSION.SDK_INT < 33) {
            return "OUTCOME=UNSUPPORTED_ANDROID_VERSION\n"
                    + "Spatializer 系统控制需要 Android 13 或更高版本；基础检测仍可使用。";
        }
        if (!ShizukuIdentity.isSupported(Process.myUid())) {
            return "OUTCOME=UNSUPPORTED_IDENTITY\n"
                    + "服务身份为 " + ShizukuIdentity.label(Process.myUid()) + "。\n"
                    + "本 App 仅支持 Shizuku 的 ADB shell（UID 2000）或 Root（UID 0）模式。";
        }
        if (context == null) {
            return "OUTCOME=ERROR\nShizuku Context 不可用，请使用 Shizuku 13+。";
        }
        return null;
    }

    @Override
    public void destroy() {
        System.exit(0);
    }
}
