package com.liquidglasstv.launcher;

/**
 * Small, original procedural optical textures. The renderer caches these once as ARGB
 * bitmaps: no per-frame filters, allocation, or full-card compositing is needed.
 * Kept independent of Android so the actual texture pixels can be tested on a JVM.
 */
final class WeatherFxArt {
    static final class Texture {
        final int width, height;
        final int[] pixels;
        Texture(int w, int h) { width = w; height = h; pixels = new int[w * h]; }
        void set(int x, int y, int c) { pixels[y * width + x] = c; }
    }

    private WeatherFxArt() {}

    static Texture make(int mode, int variant) {
        switch (mode) {
            case WeatherEffectPolicy.RAIN: return rain(variant);
            case WeatherEffectPolicy.THUNDER: return rain(variant);
            case WeatherEffectPolicy.SNOW: return snow(variant);
            case WeatherEffectPolicy.CLOUD: return cloud(variant, false);
            case WeatherEffectPolicy.FOG: return fog(variant);
            case WeatherEffectPolicy.SUN: return sun(variant);
            case WeatherEffectPolicy.NIGHT: return star(variant);
            default: return new Texture(1, 1);
        }
    }

    /** Slanted refracting water drop with tapered, fading motion blur and specular head. */
    private static Texture rain(int variant) {
        Texture t = new Texture(48, 112);
        float tilt = (variant & 1) == 0 ? .29f : .22f;
        for (int y = 0; y < t.height; y++) {
            float v = (y + .5f) / t.height;
            for (int x = 0; x < t.width; x++) {
                float u = (x + .5f) / t.width;
                float center = .68f - tilt * v;
                float horizontal = u - center;
                // The trail narrows and fades up behind the lens, not a solid stroke.
                float trail = gaussian(horizontal / (.018f + .047f * v)) *
                        smooth(.05f, .68f, v) * (1f - smooth(.77f, .96f, v));
                float motion = gaussian(horizontal / .10f) * smooth(.36f, .82f, v)
                        * (1f - smooth(.85f, .97f, v)) * .13f;
                float dy = (v - .81f) / .094f;
                float dx = horizontal / .108f;
                float rr = (float) Math.sqrt(dx * dx + dy * dy);
                float body = 1f - smooth(.75f, 1.08f, rr);
                float rim = gaussian((rr - .79f) * 5.2f) * body;
                float glint = gaussian((dx + .37f) * 2.4f) * gaussian((dy + .27f) * 1.3f) * body;
                float contrast = rim * .43f;
                float brightness = Math.max(trail * .53f, glint);
                float a = clamp(Math.max(trail * .48f + motion, body * .50f + rim * .22f + glint * .40f));
                // Ice-blue transparent body, dark lower/right refraction, icy highlights.
                float r = 126f + 126f * brightness - 49f * contrast;
                float g = 173f + 80f * brightness - 47f * contrast;
                float b = 203f + 50f * brightness - 34f * contrast;
                t.set(x, y, argb(a * 255f, r, g, b));
            }
        }
        return t;
    }

    /** Far snow is blurred bokeh; closer crystals have irregular tiny radial facets. */
    private static Texture snow(int variant) {
        Texture t = new Texture(48, 48);
        boolean soft = (variant & 1) != 0;
        for (int y = 0; y < t.height; y++) for (int x = 0; x < t.width; x++) {
            float dx = (x + .5f - 24f) / 22f;
            float dy = (y + .5f - 24f) / 22f;
            float r = (float) Math.sqrt(dx * dx + dy * dy);
            float a;
            float facet = 0f;
            if (soft) {
                a = gaussian(r * 2.8f) * (1f - smooth(.70f, 1f, r)) * .90f;
            } else {
                float theta = (float) Math.atan2(dy, dx);
                float arm = (float) Math.pow(Math.abs(Math.cos(theta * 3f + .45f)), 12);
                float arms = arm * smooth(.12f, .27f, r) * (1f - smooth(.55f, .89f, r));
                float barb = (float) Math.pow(Math.abs(Math.cos(theta * 6f + .9f)), 19)
                        * gaussian((r - .50f) * 4.7f) * .32f;
                float core = gaussian(r * 3.4f);
                facet = Math.max(arms, barb);
                a = clamp(core * .94f + facet * .84f + gaussian(r * 2.1f) * .17f)
                        * (1f - smooth(.87f, 1f, r));
            }
            t.set(x, y, argb(a * 255f, 210 + 45 * facet, 225 + 30 * facet, 246 + 9 * facet));
        }
        return t;
    }

    /** Low, uneven bank of volumetric puffs with multi-scale textured edges and shaded bases. */
    static Texture cloud(int variant, boolean storm) {
        Texture t = new Texture(176, 88);
        // Uneven lobes resemble overlapping cumulus, without the icon-like black outline.
        float[] cx = variant % 2 == 0
                ? new float[]{.18f,.31f,.45f,.61f,.75f,.84f}
                : new float[]{.17f,.27f,.40f,.54f,.68f,.83f};
        float[] cy = variant % 2 == 0
                ? new float[]{.60f,.43f,.52f,.34f,.48f,.61f}
                : new float[]{.62f,.49f,.31f,.48f,.42f,.63f};
        float[] rx = {.20f,.22f,.24f,.22f,.20f,.15f};
        float[] ry = {.29f,.34f,.31f,.32f,.33f,.22f};
        for (int y = 0; y < t.height; y++) for (int x = 0; x < t.width; x++) {
            float u = (x + .5f) / t.width, v = (y + .5f) / t.height;
            float shape = -1f, lit = 0f;
            for (int i = 0; i < cx.length; i++) {
                float dx = (u - cx[i]) / rx[i], dy = (v - cy[i]) / ry[i];
                float field = 1f - (float)Math.sqrt(dx * dx + dy * dy);
                if (field > shape) {
                    shape = field;
                    lit = .5f - .29f * dy - .20f * dx;
                }
            }
            float n = fbm(u * 7.3f, v * 4.4f, 41 + variant * 23);
            float field = shape + (n - .50f) * .42f;
            float edge = smooth(.00f, .16f, field);
            float opacity = edge * smooth(.015f, .13f, u) * (1f - smooth(.85f, .99f, u))
                    * smooth(.015f, .08f, v) * (1f - smooth(.83f, .98f, v));
            float heightLight = 1f - smooth(.30f, .86f, v);
            float tone = clamp(lit * .48f + heightLight * .37f + n * .26f);
            float base = storm ? 55f : 105f;
            float span = storm ? 119f : 146f;
            float r = base + span * tone;
            float g = r + (storm ? 14f : 8f);
            float b = r + (storm ? 28f : 17f);
            t.set(x, y, argb(opacity * (storm ? 223f : 240f), r, g, b));
        }
        return t;
    }

    /** Fog is horizontally elongated, translucent turbulent ribbons, not moving discs. */
    private static Texture fog(int variant) {
        Texture t = new Texture(176, 64);
        for (int y = 0; y < t.height; y++) for (int x = 0; x < t.width; x++) {
            float u = (x + .5f) / t.width, v = (y + .5f) / t.height;
            float n = fbm(u * 6.5f, v * 2.6f, 180 + variant * 29);
            float wobble = (noise(u * 4f, variant * 1.3f, 89) - .50f) * .27f;
            float middle = .47f + wobble;
            float strand = gaussian((v - middle) * 5.2f);
            float strand2 = gaussian((v - middle - .23f) * 9f) * .34f;
            float alpha = (strand * .66f + strand2) * (.28f + n * .82f)
                    * smooth(.03f, .23f, u) * (1f - smooth(.77f, .97f, u))
                    * smooth(.02f, .14f, v) * (1f - smooth(.86f, .98f, v));
            float tone = 142 + 77 * n;
            t.set(x, y, argb(alpha * 208f, tone, tone + 10, tone + 23));
        }
        return t;
    }

    /** Soft warm bokeh with little golden highlights, never a hard circular sticker. */
    static Texture sun(int variant) {
        Texture t = new Texture(56, 56);
        boolean halo = (variant & 1) == 0;
        for (int y = 0; y < t.height; y++) for (int x = 0; x < t.width; x++) {
            float dx = (x + .5f - 28f) / 27f, dy = (y + .5f - 28f) / 27f;
            float r = (float) Math.sqrt(dx * dx + dy * dy);
            float core = gaussian(r * (halo ? 3.2f : 5.0f));
            float soft = gaussian(r * 1.9f) * .27f;
            float a = (core * .70f + soft) * (1f - smooth(.72f, .99f, r));
            t.set(x, y, argb(a * 255f, 255f, 180f + 71f * core, 87f + 152f * core));
        }
        return t;
    }

    /** Distant pinprick with a soft diffraction glint, not a cartoon star symbol. */
    private static Texture star(int variant) {
        Texture t = new Texture(40, 40);
        for (int y = 0; y < t.height; y++) for (int x = 0; x < t.width; x++) {
            float dx = (x + .5f - 20f) / 19f, dy = (y + .5f - 20f) / 19f;
            float r = (float) Math.sqrt(dx * dx + dy * dy);
            float core = gaussian(r * 6.2f);
            float bloom = gaussian(r * 2.8f) * .26f;
            float spike = (variant & 1) == 0
                    ? Math.max(gaussian(dx * 18f) * gaussian(dy * 2.9f),
                               gaussian(dy * 18f) * gaussian(dx * 2.9f)) * .29f : 0f;
            float a = clamp(core + bloom + spike) * (1f - smooth(.72f, .98f, r));
            t.set(x, y, argb(a * 255f, 190 + core * 65, 217 + core * 38, 255));
        }
        return t;
    }

    /** Cached forked discharge: a fine major channel + two thinner offshoots + local glow. */
    static Texture lightning(int variant) {
        Texture t = new Texture(160, 160);
        float shift = (variant & 1) == 0 ? 1f : -1f;
        // Irregular step lengths, splitting away from the core, not a uniform zigzag.
        float[] px = {.42f,.47f,.44f,.56f,.53f,.61f,.59f,.69f,.67f};
        float[] py = {.09f,.20f,.27f,.37f,.46f,.58f,.64f,.78f,.91f};
        float[] ax = {.56f,.69f,.70f,.81f,.86f}, ay = {.37f,.39f,.50f,.56f,.64f};
        float[] bx = {.61f,.48f,.43f,.30f}, by = {.58f,.64f,.77f,.83f};
        for (int y = 0; y < t.height; y++) for (int x = 0; x < t.width; x++) {
            float u = .5f + ((x + .5f) / t.width - .5f) * shift;
            float v = (y + .5f) / t.height;
            float main = polyDistance(u, v, px, py);
            float fork = Math.min(polyDistance(u, v, ax, ay), polyDistance(u, v, bx, by));
            float core = Math.max(gaussian(main * 88f), gaussian(fork * 136f) * .67f);
            float glow = Math.max(gaussian(main * 27f) * .26f, gaussian(fork * 42f) * .12f);
            float a = clamp(core * .95f + glow) * smooth(.07f,.17f,v) * (1f - smooth(.86f,.96f,v));
            t.set(x,y,argb(a * 255f, 151 + 104 * core, 198 + 55 * core, 255));
        }
        return t;
    }

    private static float polyDistance(float x,float y,float[] px,float[] py) {
        float min = 10f;
        for (int i = 1; i < px.length; i++) {
            float dx = px[i] - px[i-1], dy = py[i] - py[i-1];
            float f = clamp(((x-px[i-1])*dx + (y-py[i-1])*dy) / (dx*dx + dy*dy));
            float rx = x-px[i-1]-f*dx, ry = y-py[i-1]-f*dy;
            min = Math.min(min, rx*rx + ry*ry);
        }
        return (float)Math.sqrt(min);
    }

    static float clamp(float x) { return Math.max(0f, Math.min(1f, x)); }
    static float smooth(float lo, float hi, float x) {
        float t = clamp((x-lo)/(hi-lo)); return t*t*(3f-2f*t);
    }
    private static float gaussian(float x) { return (float)Math.exp(-x*x); }
    private static int argb(float a, float r, float g, float b) {
        int alpha = Math.max(0, Math.min(255, Math.round(a)));
        if (alpha == 0) return 0;
        return alpha << 24 | channel(r) << 16 | channel(g) << 8 | channel(b);
    }
    private static int channel(float v) { return Math.max(0, Math.min(255, Math.round(v))); }

    private static float hash(int x, int y, int seed) {
        int n = x * 374761393 + y * 668265263 + seed * 1013904223;
        n = (n ^ (n >>> 13)) * 1274126177;
        return ((n ^ (n >>> 16)) & 0x7fffffff) / 2147483647f;
    }
    private static float noise(float x, float y, int seed) {
        int ix = (int)Math.floor(x), iy = (int)Math.floor(y);
        float fx = x-ix, fy = y-iy;
        fx = fx*fx*(3f-2f*fx); fy = fy*fy*(3f-2f*fy);
        float a = hash(ix,iy,seed), b = hash(ix+1,iy,seed);
        float c = hash(ix,iy+1,seed), d = hash(ix+1,iy+1,seed);
        return (a + (b-a)*fx)*(1f-fy) + (c+(d-c)*fx)*fy;
    }
    private static float fbm(float x,float y,int seed) {
        return .50f*noise(x,y,seed) + .27f*noise(x*2.15f,y*2.15f,seed+7)
                + .15f*noise(x*4.4f,y*4.4f,seed+13) + .08f*noise(x*9f,y*9f,seed+17);
    }
}
