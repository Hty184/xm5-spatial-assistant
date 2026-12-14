package com.xm5.spatial;

/** Supported identities for Shizuku user services: ADB shell and root. */
final class ShizukuIdentity {
    static final int ROOT_UID = 0;
    static final int SHELL_UID = 2000;

    private ShizukuIdentity() {}

    static boolean isSupported(int uid) {
        return uid == ROOT_UID || uid == SHELL_UID;
    }

    static String label(int uid) {
        if (uid == ROOT_UID) return "Root (UID 0)";
        if (uid == SHELL_UID) return "ADB shell (UID 2000)";
        return "未支持身份 (UID " + uid + ")";
    }
}
