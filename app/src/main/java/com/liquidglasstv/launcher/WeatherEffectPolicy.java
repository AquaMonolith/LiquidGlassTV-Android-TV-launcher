package com.liquidglasstv.launcher;

/** Pure decisions shared by the weather parser and the small card renderer. */
public final class WeatherEffectPolicy {
    public static final int CLEAR = 0, RAIN = 1, SNOW = 2, SUN = 3,
            CLOUD = 4, FOG = 5, THUNDER = 6;

    private WeatherEffectPolicy() {}

    public static int modeForCode(int code, boolean daylight) {
        switch (code) {
            case 95: case 96: case 99: return THUNDER;
            case 51: case 53: case 55: case 56: case 57:
            case 61: case 63: case 65: case 66: case 67:
            case 80: case 81: case 82: return RAIN;
            case 71: case 73: case 75: case 77: case 85: case 86: return SNOW;
            case 45: case 48: return FOG;
            case 0: case 1: return daylight ? SUN : CLEAR;
            case 2: case 3: return CLOUD;
            default: return CLEAR;
        }
    }

    /** Cached/unknown observations and a placeholder location must never invent animation. */
    public static int modeForObservation(int mode, boolean fresh, boolean hasLocation) {
        return fresh && hasLocation && mode >= CLEAR && mode <= THUNDER ? mode : CLEAR;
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

    private static float smooth(float value) {
        float p = Math.max(0f, Math.min(1f, value));
        return p * p * (3f - 2f * p);
    }
}
