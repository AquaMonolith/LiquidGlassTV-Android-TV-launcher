package com.liquidglasstv.launcher.ui;

/** Vertical D-pad navigation uses the visible row order within one settings column. */
public final class VerticalSettingsFocus {
    private VerticalSettingsFocus() {}

    public static int target(int current, int count, int direction) {
        if (current < 0 || current >= count || (direction != -1 && direction != 1)) return -1;
        return Math.max(0, Math.min(count - 1, current + direction));
    }
}
