package com.liquidglasstv.launcher.ui;

/** Selects one initial tile style for a single popup; late captures cannot change a tint fallback. */
final class ControlCenterFirstFrame {
    private enum Style { PENDING, FROSTED, TINT, CLOSED }

    private Style style = Style.PENDING;

    boolean pending() { return style == Style.PENDING; }

    boolean acceptsSample() { return pending() || style == Style.FROSTED; }

    boolean useFrosted() {
        if (!pending()) return false;
        style = Style.FROSTED;
        return true;
    }

    boolean useTint() {
        if (!pending()) return false;
        style = Style.TINT;
        return true;
    }

    void close() { style = Style.CLOSED; }
}
