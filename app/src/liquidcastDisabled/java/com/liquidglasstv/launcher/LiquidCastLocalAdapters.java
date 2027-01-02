package com.liquidglasstv.launcher;

import java.util.Map;
import java.util.Collections;

/** Flag-off and release variants contain no PC transport or QR library. */
final class LiquidCastLocalAdapters {
    private LiquidCastLocalAdapters() {}
    static Map<LiquidCastCapabilities.Mode,LiquidCastCapabilities.Receiver> receivers(MainActivity activity) {
        return Collections.emptyMap();
    }
}
