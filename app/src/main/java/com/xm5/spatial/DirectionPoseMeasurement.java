package com.xm5.spatial;

import androidx.annotation.RequiresApi;
import android.content.Context;
import android.media.AudioManager;
import android.media.Spatializer;
import android.os.SystemClock;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Locale;
import java.util.concurrent.Executor;

/** Bounded pose capture used by the guided baseline/left/right direction check. */
@RequiresApi(33)
final class DirectionPoseMeasurement {
    private DirectionPoseMeasurement() {}

    static String measure(Context context, int durationMs) throws Exception {
        int boundedDuration = Math.max(2000, Math.min(10000, durationMs));
        AudioManager audio = context.getSystemService(AudioManager.class);
        if (audio == null) throw new IllegalStateException("无法获取 AudioManager");
        Spatializer spatializer = audio.getSpatializer();
        if (!spatializer.isHeadTrackerAvailable()) {
            return "OUTCOME=NOT_ACTIVE\n当前 Spatializer 头部跟踪不可用，请开启后再做方向诊断。";
        }

        Class<?> listenerClass = Class.forName(
                "android.media.Spatializer$OnHeadToSoundstagePoseUpdatedListener");
        Stats stats = new Stats();
        Object listener = Proxy.newProxyInstance(DirectionPoseMeasurement.class.getClassLoader(),
                new Class<?>[]{listenerClass}, (proxy, method, args) -> {
                    if ("onHeadToSoundstagePoseUpdated".equals(method.getName()) && args != null
                            && args.length == 2 && args[1] instanceof float[]) {
                        stats.onPose((float[]) args[1]);
                        return null;
                    }
                    if ("toString".equals(method.getName())) return "Xm5DirectionPoseListener";
                    if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                    if ("equals".equals(method.getName())) return proxy == args[0];
                    return null;
                });
        Executor directExecutor = Runnable::run;
        Method register = spatializer.getClass().getMethod(
                "setOnHeadToSoundstagePoseUpdatedListener", Executor.class, listenerClass);
        Method clear = spatializer.getClass().getMethod("clearOnHeadToSoundstagePoseUpdatedListener");
        boolean registered = false;
        try {
            register.invoke(spatializer, directExecutor, listener);
            registered = true;
            SystemClock.sleep(boundedDuration);
        } finally {
            if (registered) clear.invoke(spatializer);
        }
        return stats.report();
    }

    private static final class Stats {
        private int count;
        private long firstNs;
        private long lastNs;
        private final double[] sum = new double[6];

        synchronized void onPose(float[] pose) {
            long now = SystemClock.elapsedRealtimeNanos();
            if (count == 0) firstNs = now;
            lastNs = now;
            count++;
            for (int i = 0; i < Math.min(6, pose.length); i++) sum[i] += pose[i];
        }

        synchronized String report() {
            if (count < 2) return "OUTCOME=NO_SAMPLES\nCOUNT=" + count;
            double hz = (count - 1) * 1000.0 / Math.max(0.001, (lastNs - firstNs) / 1_000_000.0);
            StringBuilder out = new StringBuilder("OUTCOME=POSE_MEASURED\n");
            out.append("COUNT=").append(count).append('\n');
            out.append(String.format(Locale.US, "HZ=%.4f\n", hz));
            String[] names = {"TX", "TY", "TZ", "RX", "RY", "RZ"};
            for (int i = 0; i < 6; i++) {
                out.append(String.format(Locale.US, "%s=%.8f\n", names[i], sum[i] / count));
            }
            return out.toString();
        }
    }
}
