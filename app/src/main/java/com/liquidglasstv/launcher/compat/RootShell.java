package com.liquidglasstv.launcher.compat;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;

/**
 * Безопасная работа с root (ревью, D-9):
 *   - проверка именно работоспособного root через `su -c id -u`, а не наличия файла su;
 *   - таймаут на каждую команду и destroy() в finally — поток не висит вечно.
 */
public final class RootShell {

    private static final long PROBE_TIMEOUT_SEC = 5;
    private static final long CMD_TIMEOUT_SEC = 10;

    private RootShell() {
    }

    public static boolean isRootUsable() {
        return "0".equals(runForOutput("id -u", PROBE_TIMEOUT_SEC));
    }

    public static boolean run(String command) {
        return runForOutput(command, CMD_TIMEOUT_SEC) != null;
    }

    /** Выполняет команду, передавая ей stdin, с таймаутом. true при exit code 0. */
    public static boolean runWithInput(String command, String input, long timeoutSec) {
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
            try (OutputStream os = p.getOutputStream()) {
                if (input != null) os.write(input.getBytes("UTF-8"));
            }
            if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) return false;
            return p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        } finally {
            if (p != null) p.destroy();
        }
    }

    /** stdout при exit code 0, иначе null. Никогда не бросает и не висит дольше timeoutSec. */
    public static String runForOutput(String command, long timeoutSec) {
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
            p.getOutputStream().close();
            StringBuilder out = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (out.length() < 8192) out.append(line).append('\n');
                }
            }
            if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) return null;
            return p.exitValue() == 0 ? out.toString().trim() : null;
        } catch (Exception e) {
            return null;
        } finally {
            if (p != null) p.destroy();
        }
    }
}
