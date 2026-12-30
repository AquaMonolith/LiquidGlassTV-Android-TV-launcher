package com.liquidglasstv.launcher.ui;

/** Only unlabeled circular controls need the contextual line beneath the panel. */
public final class ControlCenterCaption {
    private ControlCenterCaption() {}

    public static boolean showFor(ControlCenterMotion.Motion motion) {
        switch (motion) {
            case GEAR:
            case MEMORY:
            case CHANNELS:
            case UPDATE:
            case AIRPLAY:
                return true;
            default:
                return false;
        }
    }

    public static CharSequence text(CharSequence label, CharSequence detail) {
        if (label == null) return detail == null ? "" : detail;
        return detail == null || detail.length() == 0 ? label : label + " · " + detail;
    }
}
