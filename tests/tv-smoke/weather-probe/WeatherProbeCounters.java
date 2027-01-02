package com.liquidglasstv.launcher;

/** Only compiled into the isolated fixture; never into the launcher APK. */
final class WeatherProbeCounters {
    static int passes, visits, preDraw, callbacks, updates, draws;
    static void reset() { passes = visits = preDraw = callbacks = updates = draws = 0; }
}
