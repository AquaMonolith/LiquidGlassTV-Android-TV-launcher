package com.liquidglasstv.launcher.ui;

/**
 * Coordinates a HOME delivery with Android's asynchronous Activity pause/new-intent/resume
 * order. A genuine departure expires instead of holding a modal window in the background.
 * All calls are made on the UI thread.
 */
public final class ControlCenterHomeTransition {
    public static final long BACKGROUND_GRACE_MS = 1200L;

    public enum Resume { NONE, REVERSE, DISMISS }

    private boolean paused, home;

    public void requestHome() { home = true; }
    public void pause() { paused = true; }

    public Resume resume() {
        if (!paused) return Resume.NONE;
        paused = false;
        return home ? Resume.REVERSE : Resume.DISMISS;
    }

    public boolean expire() {
        if (!paused) return false;
        clear();
        return true;
    }

    public void clear() {
        paused = false;
        home = false;
    }
}
