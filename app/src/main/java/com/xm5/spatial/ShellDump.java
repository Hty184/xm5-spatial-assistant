package com.xm5.spatial;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Read-only dumpsys execution inside the UID 2000 Shizuku service. Never invokes a shell or su. */
final class ShellDump {
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final long TIMEOUT_SECONDS = 8;

    private ShellDump() {}

    static String read(String service) throws Exception {
        Process process = new ProcessBuilder("/system/bin/dumpsys", service)
                .redirectErrorStream(true).start();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Future<String> output = executor.submit(() -> {
            try (InputStream input = process.getInputStream()) {
                return readLimited(input);
            }
        });
        try {
            String text = output.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!process.waitFor(1, TimeUnit.SECONDS)) {
                throw new IllegalStateException(service + " 查询超时");
            }
            int exitCode = process.exitValue();
            if (exitCode != 0) {
                // Raw dumps may contain MAC addresses and app identifiers; never propagate them.
                throw new IllegalStateException(service + " 查询失败，退出码 " + exitCode);
            }
            return text;
        } catch (TimeoutException error) {
            throw new IllegalStateException(service + " 查询超时");
        } catch (ExecutionException error) {
            Throwable cause = error.getCause();
            String reason = cause == null ? "未知错误" : cause.getClass().getSimpleName();
            throw new IllegalStateException(service + " 读取失败: " + reason);
        } finally {
            output.cancel(true);
            process.destroyForcibly();
            executor.shutdownNow();
        }
    }

    private static String readLimited(InputStream input) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        int total = 0;
        int read;
        while ((read = input.read(buffer)) >= 0) {
            total += read;
            if (total > MAX_BYTES) throw new IllegalStateException("诊断输出超过 4 MiB 安全上限");
            output.write(buffer, 0, read);
        }
        return output.toString(StandardCharsets.UTF_8.name());
    }
}
