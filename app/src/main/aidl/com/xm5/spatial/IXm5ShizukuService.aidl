package com.xm5.spatial;

interface IXm5ShizukuService {
    String diagnose() = 1;
    String setSpatializerEnabled(boolean enabled) = 2;
    String setHeadTrackingEnabled(boolean enabled) = 3;
    String recenterHeadTracker() = 4;
    void destroy() = 16777114;
}
