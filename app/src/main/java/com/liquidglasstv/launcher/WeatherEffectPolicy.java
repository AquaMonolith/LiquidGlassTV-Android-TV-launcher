package com.liquidglasstv.launcher;

/** Pure decisions shared by the weather parser and the small card renderer. */
public final class WeatherEffectPolicy {
    public static final int CLEAR = 0, RAIN = 1, SNOW = 2, SUN = 3,
            CLOUD = 4, FOG = 5, THUNDER = 6, NIGHT = 7;

    // Five clearly differentiated steps; the middle remains the familiar 90%.
    public static final int SIZE_MIN = 50, SIZE_DEFAULT = 90, SIZE_MAX = 130;
    private static final long CACHE_MAX_AGE_MS = 2L * 60L * 60L * 1000L;

    private WeatherEffectPolicy() {}

    public static int modeForCode(int code, boolean daylight) {
        switch (code) {
            case 95: case 96: case 99: return THUNDER;
            case 51: case 53: case 55: case 56: case 57:
            case 61: case 63: case 65: case 66: case 67:
            case 80: case 81: case 82: return RAIN;
            case 71: case 73: case 75: case 77: case 85: case 86: return SNOW;
            case 45: case 48: return FOG;
            case 0: case 1: return daylight ? SUN : NIGHT;
            case 2: case 3: return CLOUD;
            default: return CLEAR;
        }
    }

    /** A validated fresh or recent same-location observation may animate. Unknown data never does. */
    public static int modeForObservation(int mode, boolean trustworthy, boolean hasLocation) {
        return trustworthy && hasLocation && mode >= CLEAR && mode <= NIGHT ? mode : CLEAR;
    }

    /** Do not animate an expired cache, a cache for another city, or data from a reversed clock. */
    public static boolean canUseCache(String requestedCoords, String cachedCoords,
                                      long nowMs, long observedAtMs) {
        return requestedCoords != null && !requestedCoords.isEmpty()
                && requestedCoords.equals(cachedCoords) && observedAtMs > 0
                && nowMs >= observedAtMs && nowMs - observedAtMs <= CACHE_MAX_AGE_MS;
    }

    /** Allow the floating Control Center; stop for all other modal/home-hidden states. */
    public static boolean canAnimate(boolean homeVisible, boolean dialogPaused, boolean controlCenterVisible) {
        return homeVisible && (!dialogPaused || controlCenterVisible);
    }

    /** Retain the device budget, but a weather widget needs far fewer particles than the screen. */
    public static int cardParticles(int screenBudget) {
        return screenBudget <= 0 ? 0 : (screenBudget + 3) / 4;
    }

    /** Fade each sprite completely out before any of its edges touches the invisible widget border. */
    public static float edgeOpacity(float x, float y, float width, float height,
                                    float spriteWidth, float spriteHeight, float fadeDistance) {
        if (width <= 0 || height <= 0 || fadeDistance <= 0) return 0f;
        float halfW = spriteWidth * .5f, halfH = spriteHeight * .5f;
        float horizontal = Math.min(x - halfW, width - x - halfW);
        float vertical = Math.min(y - halfH, height - y - halfH);
        return smooth(horizontal / fadeDistance) * smooth(vertical / fadeDistance);
    }

    /** Evenly spaced clouds traverse the visible card and return outside its edges.
     * Never clamp the wrapping position to the right edge, which hides every cloud. */
    public static float cloudPosition(float seconds, int index, int count) {
        if (count <= 0) return .5f;
        double travel = (double) seconds * .065 + (index + .5) * 1.6 / count;
        return -.3f + (float) (travel - Math.floor(travel / 1.6) * 1.6);
    }

    private static float smooth(float value) {
        float p = Math.max(0f, Math.min(1f, value));
        return p * p * (3f - 2f * p);
    }
}
