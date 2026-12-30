package com.liquidglasstv.launcher;

/** Deterministic bounded particle paths and an occasional non-strobing local lightning pulse. */
final class WeatherFxMotion {
    private static final float STORM_PERIOD = 9.2f;
    private WeatherFxMotion() {}

    static float x(int mode, float t, float origin, float speed, float phase, int i, int count) {
        switch (mode) {
            case WeatherEffectPolicy.RAIN:
            case WeatherEffectPolicy.THUNDER:
                return wrap(origin - .115f*t*speed, -.17f, 1.17f);
            case WeatherEffectPolicy.SNOW:
                return wrap(origin + .022f*t*speed + .042f*sin(t*.9f+phase), -.15f, 1.15f);
            case WeatherEffectPolicy.CLOUD:
                return WeatherEffectPolicy.cloudPosition(t, i, count);
            case WeatherEffectPolicy.FOG:
                return wrap(origin + .037f*t*speed, -.30f, 1.30f);
            case WeatherEffectPolicy.SUN:
                return wrap(origin + .012f*t*speed + .018f*sin(t*.7f+phase), -.12f, 1.12f);
            case WeatherEffectPolicy.NIGHT:
                return origin + .006f*sin(t*.16f+phase);
            default: return origin;
        }
    }

    static float y(int mode, float t, float origin, float speed, float phase) {
        switch (mode) {
            case WeatherEffectPolicy.RAIN:
            case WeatherEffectPolicy.THUNDER:
                return wrap(origin + 1.18f*t*speed, -.22f, 1.22f);
            case WeatherEffectPolicy.SNOW:
                return wrap(origin + .145f*t*speed, -.14f, 1.14f);
            case WeatherEffectPolicy.FOG:
                return origin + .035f*sin(t*.3f+phase);
            case WeatherEffectPolicy.SUN:
                return wrap(origin - .027f*t*speed, -.10f, 1.10f);
            case WeatherEffectPolicy.NIGHT:
                return origin + .008f*sin(t*.19f+phase);
            default: return origin;
        }
    }

    static float flash(float t) {
        // One rise/fall, then over eight seconds of rest. No repeated pulses or full-card flash.
        if (t < 1.2f) return 0f;
        float age = (t - 1.2f) % STORM_PERIOD;
        return WeatherFxArt.smooth(0f,.075f,age) * (1f - WeatherFxArt.smooth(.075f,.46f,age));
    }

    static int flashVariant(float t) {
        return (int)Math.floor(Math.max(0f,t-1.2f)/STORM_PERIOD) & 1;
    }

    static float flashX(float t) {
        return flashVariant(t) == 0 ? .37f : .67f;
    }

    static float twinkle(float t, float phase) {
        return .63f + .37f * (.5f + .5f*sin(t*1.35f+phase));
    }

    static float wrap(float x, float lo, float hi) {
        float period = hi-lo;
        return lo + (x-lo) - (float)Math.floor((x-lo)/period)*period;
    }

    private static float sin(float x) { return (float)Math.sin(x); }
}
