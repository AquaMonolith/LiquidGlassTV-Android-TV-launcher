package com.liquidglasstv.launcher.compat;

import org.junit.Test;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

public class RootShellTest {
    private static ProcessBuilder shell(String command) {
        return new ProcessBuilder("sh", "-c", command);
    }

    @Test(timeout = 3000) public void capturesSuccessfulCommandAndRejectsFailedExit() {
        assertEquals("hello", RootShell.execute(shell("printf 'hello\\n'"), null, 1000, true));
        assertNull(RootShell.execute(shell("exit 7"), null, 1000, true));
    }

    @Test(timeout = 3000) public void stdoutThatNeverClosesCannotBypassTimeout() {
        long start = System.nanoTime();
        assertNull(RootShell.execute(shell("exec sleep 10"), null, 150, true));
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 2000);
    }

    @Test(timeout = 3000) public void blockedInputIsAlsoBounded() {
        StringBuilder input = new StringBuilder(1024 * 1024);
        for (int i = 0; i < 1024 * 1024; i++) input.append('x');
        assertNull(RootShell.execute(shell("exec sleep 10"), input.toString(), 150, false));
    }

    @Test(timeout = 3000) public void largeOutputIsDrainedButNotReturnedTruncated() {
        assertEquals("", RootShell.execute(shell("head -c 100000 /dev/zero"), null, 1000, false));
        assertNull(RootShell.execute(shell("head -c 100000 /dev/zero"), null, 1000, true));
    }

    @Test(timeout = 3000) public void deliversInputWhileOutputIsDrained() {
        assertEquals("hello", RootShell.execute(shell("cat"), "hello", 1000, true));
    }
}
