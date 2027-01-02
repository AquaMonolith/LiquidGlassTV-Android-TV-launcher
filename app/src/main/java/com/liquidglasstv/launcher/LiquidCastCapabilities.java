package com.liquidglasstv.launcher;

import java.util.EnumMap;
import java.util.Map;

/** Fail-closed in-process receiver boundary for the development-only casting center.
 * A transport module must supply its own verified readiness and native session UI.
 * Being installed, supporting Wi-Fi Direct or decoding a test clip is NOT a ready receiver.
 * No package lookup, external Intent, download, network probe or root action belongs here.
 */
final class LiquidCastCapabilities {
    enum Mode { AIRPLAY, MIRACAST, LOCAL_FILES, PC_FILES }
    enum Status { NOT_INTEGRATED, NOT_VERIFIED, NO_WIFI_DIRECT, READY, DEVELOPMENT_AVAILABLE }

    interface Receiver {
        /** True only when this adapter can open its own session UI on this device.
         * Native mode READY still requires verified reception; PC_FILES and LOCAL_FILES are always
         * DEVELOPMENT_AVAILABLE, never native protocol readiness. */
        boolean isReady();
        /** Opens this adapter's own in-app session UI and returns whether it actually opened. */
        boolean open();
    }

    private final boolean wifiDirect;
    private final EnumMap<Mode, Receiver> receivers = new EnumMap<>(Mode.class);

    LiquidCastCapabilities(boolean wifiDirect, Map<Mode, Receiver> integratedReceivers) {
        this.wifiDirect = wifiDirect;
        receivers.putAll(integratedReceivers);
    }

    static LiquidCastCapabilities withoutReceivers(boolean wifiDirect) {
        return new LiquidCastCapabilities(wifiDirect, java.util.Collections.emptyMap());
    }

    Status status(Mode mode) {
        if (mode == Mode.MIRACAST && !wifiDirect) return Status.NO_WIFI_DIRECT;
        Receiver receiver = receivers.get(mode);
        if (receiver == null) return mode == Mode.LOCAL_FILES || mode == Mode.PC_FILES ? Status.NOT_INTEGRATED : Status.NOT_VERIFIED;
        try {
            if (!receiver.isReady()) return Status.NOT_VERIFIED;
            return mode == Mode.PC_FILES || mode == Mode.LOCAL_FILES ? Status.DEVELOPMENT_AVAILABLE : Status.READY;
        } catch (RuntimeException inaccessible) {
            return Status.NOT_VERIFIED;
        }
    }

    boolean open(Mode mode) {
        // Re-check at invocation; a once-ready adapter may now be unavailable.
        Status current = status(mode);
        if (current != Status.READY && current != Status.DEVELOPMENT_AVAILABLE) return false;
        try {
            return receivers.get(mode).open();
        } catch (RuntimeException unavailable) {
            return false;
        }
    }
}
