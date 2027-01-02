package com.liquidglasstv.launcher;

import java.util.function.Supplier;

/** Only allocate a photographic layer when it is first enabled; keep previews reusable. */
final class FestiveLayerState {
    interface Layer {
        void setLayerVisible(boolean visible);
        void start();
        void stop();
    }

    private FestiveLayerState() {}

    static <T extends Layer> T apply(T layer, boolean enabled, boolean canAnimate, Supplier<T> create) {
        if (layer == null && enabled) layer = create.get();
        if (layer != null) {
            layer.setLayerVisible(enabled);
            if (enabled && canAnimate) layer.start();
            else layer.stop();
        }
        return layer;
    }
}
