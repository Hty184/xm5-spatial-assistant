package com.xm5.spatial;

interface IXm5ShizukuService {
    String diagnose() = 1;
    String setSpatializerEnabled(boolean enabled) = 2;
    String setHeadTrackingEnabled(boolean enabled, boolean frontCorrection) = 3;
    String recenterHeadTracker(boolean frontCorrection) = 4;
    String runAudioDiagnostics() = 5;
    String measureHeadPose(int durationMs) = 6;
    String measureDirectionPose(int durationMs) = 7;
    void destroy() = 16777114;
}
