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

/** Measures actual Spatializer pose callbacks without reading hidraw or inventing sensor timestamps. */
@RequiresApi(33)
final class HeadPoseMeasurement {
    private HeadPoseMeasurement() {}

    static String measure(Context context, int durationMs) throws Exception {
        int boundedDuration = Math.max(2000, Math.min(10000, durationMs));
        AudioManager audio = context.getSystemService(AudioManager.class);
        if (audio == null) throw new IllegalStateException("无法获取 AudioManager");
        Spatializer spatializer = audio.getSpatializer();
        if (!spatializer.isHeadTrackerAvailable()) {
            return "OUTCOME=NOT_ACTIVE\n当前 Spatializer 头部跟踪不可用，未开始姿态测量。\n"
                    + "请先确认头部跟踪已开启且兼容索尼耳机为当前输出。";
        }

        Class<?> listenerClass = Class.forName(
                "android.media.Spatializer$OnHeadToSoundstagePoseUpdatedListener");
        Stats stats = new Stats();
        Executor directExecutor = Runnable::run;
        Object listener = Proxy.newProxyInstance(HeadPoseMeasurement.class.getClassLoader(),
                new Class<?>[]{listenerClass}, (proxy, method, args) -> {
                    if ("onHeadToSoundstagePoseUpdated".equals(method.getName()) && args != null
                            && args.length == 2 && args[1] instanceof float[]) {
                        stats.onPose((float[]) args[1]);
                        return null;
                    }
                    if ("toString".equals(method.getName())) return "Xm5PoseListener";
                    if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                    if ("equals".equals(method.getName())) return proxy == args[0];
                    return null;
                });

        Method register = spatializer.getClass().getMethod(
                "setOnHeadToSoundstagePoseUpdatedListener", Executor.class, listenerClass);
        Method clear = spatializer.getClass().getMethod("clearOnHeadToSoundstagePoseUpdatedListener");
        long started = SystemClock.elapsedRealtime();
        boolean registered = false;
        try {
            register.invoke(spatializer, directExecutor, listener);
            registered = true;
            SystemClock.sleep(boundedDuration);
        } finally {
            if (registered) clear.invoke(spatializer);
        }
        return stats.report(SystemClock.elapsedRealtime() - started);
    }

    private static final class Stats {
        private int count;
        private long firstNs;
        private long lastNs;
        private long totalIntervalNs;
        private long maxIntervalNs;
        private long totalProcessingNs;
        private long maxProcessingNs;
        private float[] lastPose = new float[0];

        synchronized void onPose(float[] pose) {
            long callbackStart = SystemClock.elapsedRealtimeNanos();
            if (count == 0) {
                firstNs = callbackStart;
            } else {
                long interval = callbackStart - lastNs;
                totalIntervalNs += interval;
                maxIntervalNs = Math.max(maxIntervalNs, interval);
            }
            lastNs = callbackStart;
            count++;
            lastPose = pose.clone();
            long processing = SystemClock.elapsedRealtimeNanos() - callbackStart;
            totalProcessingNs += processing;
            maxProcessingNs = Math.max(maxProcessingNs, processing);
        }

        synchronized String report(long elapsedMs) {
            StringBuilder out = new StringBuilder("【头部姿态测量】\n");
            out.append("测量时长: ").append(elapsedMs).append(" ms\n");
            out.append("收到姿态样本: ").append(count).append(" 个\n");
            if (count < 2) {
                out.append("OUTCOME=NO_SAMPLES\n未收到足够的姿态回调。请保持头部跟踪开启、播放兼容内容并转动头部。\n");
                return out.toString();
            }
            double durationMs = (lastNs - firstNs) / 1_000_000.0;
            double averageInterval = totalIntervalNs / 1_000_000.0 / (count - 1);
            double frequency = durationMs > 0 ? (count - 1) * 1000.0 / durationMs : 0;
            double averageProcessing = totalProcessingNs / 1_000_000.0 / count;
            out.append(String.format(Locale.US, "实际更新率: %.2f Hz\n", frequency));
            out.append(String.format(Locale.US, "平均回调间隔: %.3f ms\n", averageInterval));
            out.append(String.format(Locale.US, "最大回调间隔: %.3f ms\n", maxIntervalNs / 1_000_000.0));
            out.append(String.format(Locale.US, "测量处理耗时均值: %.4f ms；最大值: %.4f ms\n",
                    averageProcessing, maxProcessingNs / 1_000_000.0));
            out.append("端到端头部跟踪延迟: 无法直接测量（该回调不含传感器时间戳）\n");
            out.append("延迟解释: 更新率/回调间隔不等于声学延迟；蓝牙与 AudioFlinger 延迟见完整诊断。\n");
            out.append("OUTCOME=MEASURED\n");
            if (lastPose.length >= 6) {
                out.append(String.format(Locale.US,
                        "最后姿态平移: [%.4f, %.4f, %.4f]\n", lastPose[0], lastPose[1], lastPose[2]));
                out.append(String.format(Locale.US,
                        "最后姿态旋转向量: [%.4f, %.4f, %.4f] rad\n", lastPose[3], lastPose[4], lastPose[5]));
            } else {
                out.append("最后姿态数据长度: ").append(lastPose.length).append('\n');
            }
            return out.toString();
        }
    }
}
