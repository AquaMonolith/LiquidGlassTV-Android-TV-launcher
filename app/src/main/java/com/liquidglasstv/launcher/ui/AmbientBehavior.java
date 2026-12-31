package com.liquidglasstv.launcher.ui;

/**
 * Two presentation modes, independent of display hardware. Preserve the old serialized values
 * so exported settings and previous choices keep working; fresh and unknown displays default
 * to the dim moving mode rather than potentially unsafe bright static content.
 */
public final class AmbientBehavior {
    public static final String STATIC = "standard";
    public static final String ANIMATED = "oled";

    private AmbientBehavior() {}

    public static String normalize(Object old) {
        return STATIC.equals(old) ? STATIC : ANIMATED;
    }

    public static boolean isAnimated(Object old) {
        return ANIMATED.equals(normalize(old));
    }
}
