package com.liquidglasstv.launcher.ui;

/** A context menu can open from a held OK key. Only a fresh complete press confirms. */
public final class DockMenuConfirm {
    private long downTime = -1;

    public void down(long time, int repeatCount) {
        if (repeatCount == 0) downTime = time;
    }

    public boolean up(long time, boolean canceled) {
        boolean complete = downTime >= 0 && downTime == time && !canceled;
        downTime = -1;
        return complete;
    }
}
