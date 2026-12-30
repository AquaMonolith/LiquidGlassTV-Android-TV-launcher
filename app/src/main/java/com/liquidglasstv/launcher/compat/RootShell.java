package com.liquidglasstv.launcher.compat;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Root commands use a single deadline for process exit and all pipe I/O. */
public final class RootShell {
    private static final long PROBE_TIMEOUT_SEC = 5;
    private static final long CMD_TIMEOUT_SEC = 10;
    private static final int MAX_OUTPUT_BYTES = 64 * 1024;

    private RootShell() {}

    public static boolean isRootUsable() {
        return "0".equals(runForOutput("id -u", PROBE_TIMEOUT_SEC));
    }

    public static boolean run(String command) {
        return execute(rootCommand(command), null, TimeUnit.SECONDS.toMillis(CMD_TIMEOUT_SEC), false) != null;
    }

    public static boolean runWithInput(String command, String input, long timeoutSec) {
        return execute(rootCommand(command), input, TimeUnit.SECONDS.toMillis(timeoutSec), false) != null;
    }

    /** Complete stdout/stderr when the command succeeds; null on failure, overflow or timeout. */
    public static String runForOutput(String command, long timeoutSec) {
        return execute(rootCommand(command), null, TimeUnit.SECONDS.toMillis(timeoutSec), true);
    }

    private static ProcessBuilder rootCommand(String command) {
        return new ProcessBuilder("su", "-c", command).redirectErrorStream(true);
    }

    /** Package-private command seam for host-side tests, without requiring su. */
    static String execute(ProcessBuilder builder, String input, long timeoutMs, boolean captureOutput) {
        if (timeoutMs <= 0) return null;
        final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        Process process = null;
        FutureTask<String> reader = null;
        FutureTask<Boolean> writer = null;
        boolean complete = false;
        try {
            process = builder.redirectErrorStream(true).start();
            final Process child = process;
            // Drain output while the child runs, even when the caller ignores it.
            // Neither a full pipe nor a process that never closes stdout can bypass the deadline.
            reader = startTask("root-output", () -> readOutput(child, captureOutput));
            writer = startTask("root-input", () -> {
                try (OutputStream out = child.getOutputStream()) {
                    if (input != null) out.write(input.getBytes(StandardCharsets.UTF_8));
                }
                return true;
            });
            if (!child.waitFor(remaining(deadline), TimeUnit.NANOSECONDS)) return null;
            if (child.exitValue() != 0) return null;
            writer.get(remaining(deadline), TimeUnit.NANOSECONDS);
            String output = reader.get(remaining(deadline), TimeUnit.NANOSECONDS);
            complete = true;
            return output;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception failed) {
            return null;
        } finally {
            if (!complete) {
                if (reader != null) reader.cancel(true);
                if (writer != null) writer.cancel(true);
                if (process != null) {
                    final Process child = process;
                    // Some Process implementations synchronize stream closure with pending reads/writes.
                    // Do not wait for cleanup on the command caller's thread.
                    Thread cleanup = new Thread(() -> {
                        try {
                            child.destroyForcibly();
                        } catch (RuntimeException ignored) {
                            try { child.destroy(); } catch (RuntimeException ignoredAgain) {}
                        }
                    }, "root-cleanup");
                    cleanup.setDaemon(true);
                    cleanup.start();
                }
            }
        }
    }

    private static long remaining(long deadline) {
        return Math.max(0L, deadline - System.nanoTime());
    }

    private static <T> FutureTask<T> startTask(String name, Callable<T> work) {
        FutureTask<T> task = new FutureTask<>(work);
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
        return task;
    }

    private static String readOutput(Process child, boolean captureOutput) throws Exception {
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        boolean overflow = false;
        try (InputStream in = child.getInputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = in.read(buffer)) != -1) {
                if (!captureOutput || overflow) continue;
                if (count > MAX_OUTPUT_BYTES - captured.size()) {
                    overflow = true;
                } else {
                    captured.write(buffer, 0, count);
                }
            }
        }
        // Never hand structured callers a silently truncated XML document.
        return overflow ? null : new String(captured.toByteArray(), StandardCharsets.UTF_8).trim();
    }
}
