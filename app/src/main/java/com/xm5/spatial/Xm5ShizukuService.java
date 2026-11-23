package com.xm5.spatial;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Build;
import android.os.Process;

/**
 * Shizuku user service restricted to ADB shell (UID 2000). Root identities are refused.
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
    public String setHeadTrackingEnabled(boolean enabled) {
        String precondition = checkPreconditions();
        if (precondition != null) return precondition;
        try {
            return ShellAudioController.setHeadTrackingEnabled(context, enabled);
        } catch (Throwable error) {
            return "OUTCOME=ERROR\n" + PublicDiagnostics.shortError(error);
        }
    }

    @Override
    public String recenterHeadTracker() {
        String precondition = checkPreconditions();
        if (precondition != null) return precondition;
        try {
            return ShellAudioController.recenterHeadTracker(context);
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
        if (Process.myUid() != 2000) {
            return "OUTCOME=UNSUPPORTED_IDENTITY\n"
                    + "服务 UID=" + Process.myUid() + "，本 App 仅允许 ADB shell（UID 2000）。\n"
                    + "为避免 Root 权限与“无 Root”声明不一致，已拒绝执行。";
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
