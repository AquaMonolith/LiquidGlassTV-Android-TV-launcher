package com.liquidglasstv.launcher.ui;

/**
 * Selects the initial tile style and resolves preparation exactly once. Ready and cancelled
 * are separate outcomes: a popup detached before a frame must never trigger its reveal.
 */
final class ControlCenterFirstFrame {
    private enum Style { PENDING, FROSTED, TINT, CLOSED }

    private Style style = Style.PENDING;
    private Runnable onReady, onCancelled;

    ControlCenterFirstFrame(Runnable onReady, Runnable onCancelled) {
        this.onReady = onReady;
        this.onCancelled = onCancelled;
    }

    boolean pending() { return style == Style.PENDING; }

    boolean acceptsSample() { return pending() || style == Style.FROSTED; }

    boolean useFrosted() { return choose(Style.FROSTED); }

    boolean useTint() { return choose(Style.TINT); }

    private boolean choose(Style selected) {
        if (!pending()) return false;
        style = selected;
        notifyOnce(onReady);
        return true;
    }

    void close() {
        boolean cancelled = pending();
        style = Style.CLOSED;
        if (cancelled) notifyOnce(onCancelled);
    }

    private void notifyOnce(Runnable callback) {
        // Release both references before invoking application code, including on reentry.
        onReady = onCancelled = null;
        if (callback != null) callback.run();
    }
}
