package com.liquidglasstv.launcher.ui;

import android.graphics.drawable.Animatable;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import com.liquidglasstv.launcher.R;

/** Binds the home screen's compact quick controls without owning launcher actions. */
public final class HomeQuickPanelController {
    public interface Actions {
        void onPower();
        void onWifi();
        void onSound();
        void onApps();
        void onSettings();
    }

    private final TextView powerStatus;

    public HomeQuickPanelController(View panel, Actions actions) {
        if (panel == null || actions == null) throw new IllegalArgumentException("panel and actions are required");
        powerStatus = panel.findViewById(R.id.homeQuickPowerStatus);
        bind(panel.findViewById(R.id.homeQuickPower), actions::onPower, null, false);
        bind(panel.findViewById(R.id.homeQuickWifi), actions::onWifi, null, false);
        bind(panel.findViewById(R.id.homeQuickSound), actions::onSound,
                panel.findViewById(R.id.homeQuickSoundGlyph), true);
        bind(panel.findViewById(R.id.homeQuickApps), actions::onApps, null, false);
        bind(panel.findViewById(R.id.homeQuickSettings), actions::onSettings,
                panel.findViewById(R.id.homeQuickSettingsGlyph), false);
    }

    public void setPowerStatus(CharSequence status) {
        if (powerStatus != null) powerStatus.setText(status);
    }

    private void bind(View tile, Runnable action, ImageView glyph, boolean soundGlyph) {
        if (tile == null) return;
        tile.setOnClickListener(v -> action.run());
        FocusScale.bind(tile, tile, () -> 1f, -1f, 3f, 160L, 120L,
                new DecelerateInterpolator(), new DecelerateInterpolator(), false,
                (view, focused) -> animateGlyph(glyph, soundGlyph, focused));
    }

    private void animateGlyph(ImageView glyph, boolean soundGlyph, boolean focused) {
        if (glyph == null) return;
        glyph.animate().cancel();
        if (soundGlyph) {
            android.graphics.drawable.Drawable drawable = glyph.getDrawable();
            if (drawable instanceof Animatable) ((Animatable) drawable).stop();
            glyph.setImageResource(focused && AnimPolicy.enabled(glyph.getContext())
                    ? R.drawable.avd_cc_sound : R.drawable.ic_cc_sound);
            android.graphics.drawable.Drawable next = glyph.getDrawable();
            if (focused && next instanceof Animatable) ((Animatable) next).start();
        } else {
            glyph.animate().rotation(focused ? 180f : 0f)
                    .setDuration(AnimPolicy.duration(glyph.getContext(), focused ? 420L : 180L)).start();
        }
    }
}
