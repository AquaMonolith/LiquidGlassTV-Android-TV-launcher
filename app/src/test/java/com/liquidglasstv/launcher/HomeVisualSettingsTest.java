package com.liquidglasstv.launcher;

import static com.liquidglasstv.launcher.HomeVisualSettings.*;
import static org.junit.Assert.*;

import android.view.KeyEvent;

import com.liquidglasstv.launcher.ui.VisualPreviewDraft;
import org.junit.Test;

public class HomeVisualSettingsTest {
    private static final String[] POSITIONS = {
            KEY_CLOCK_X, KEY_CLOCK_Y, KEY_WEATHER_X, KEY_WEATHER_Y_PERCENT, KEY_DOCK_X, KEY_DOCK_Y
    };

    private static VisualPreviewDraft toggle(String key) {
        return new VisualPreviewDraft(key, 0, n -> 0, n -> 1, n -> n);
    }

    @Test public void allVisualSectionsShareThePreviewPolicy() {
        for (String key : POSITIONS) {
            assertTrue(homePositionKey(key));
            assertTrue(isHomeVisualKey(key));
        }
        for (String key : new String[]{KEY_HOME_LAYOUT, KEY_CLOCK_24, KEY_CLOCK_STYLE,
                KEY_CLOCK_WEIGHT, KEY_CLOCK_SIZE, KEY_SHOW_CLOCK, KEY_SHOW_DATE, KEY_SHOW_GREETING,
                KEY_WEATHER_STYLE, KEY_WEATHER_SIZE, KEY_SHOW_WEATHER, KEY_SHOW_WIFI,
                KEY_SHOW_CONTROL_PANEL, KEY_DOCK_SIZE, KEY_DOCK_LABELS, KEY_GLASS_OPACITY,
                KEY_GLASS_ADAPTIVE, KEY_GARLAND, KEY_TREE}) {
            assertTrue(key, isHomeVisualKey(key));
            assertFalse(key, homePositionKey(key));
        }
        assertFalse(isHomeVisualKey("slideshow_interval"));
        assertFalse(isHomeVisualKey("ambient_on"));
        assertFalse(isHomeVisualKey("performance_mode"));
    }

    @Test public void changedPresetPreviewsResetGeometryUntilCancelled() {
        VisualPreviewDraft preset = toggle(KEY_HOME_LAYOUT);
        assertFalse(usesDefault(preset, KEY_CLOCK_X));
        assertTrue(preset.move(1));
        for (String key : POSITIONS) assertTrue(usesDefault(preset, key));
        assertTrue(usesDefault(preset, KEY_CLOCK_SIZE));
        assertTrue(usesDefault(preset, KEY_DOCK_SIZE));
        assertFalse(usesDefault(preset, KEY_WEATHER_SIZE));
        assertNull(preset.finish(false));
        for (String key : POSITIONS) assertFalse(usesDefault(preset, key));
    }

    @Test public void resetPositionsDoesNotResetSizeAndCancelledEditRestoresSavedValues() {
        VisualPreviewDraft reset = toggle(PREVIEW_RESET_POSITIONS);
        reset.move(1);
        for (String key : POSITIONS) assertTrue(usesDefault(reset, key));
        for (String key : new String[]{KEY_CLOCK_SIZE, KEY_DOCK_SIZE, KEY_WEATHER_SIZE})
            assertFalse(usesDefault(reset, key));
        assertEquals(Integer.valueOf(1), reset.finish(true));
        for (String key : POSITIONS) assertFalse(usesDefault(reset, key));
    }

    @Test public void directionalKeysKeepIndependentPositionEdits() {
        int left = KeyEvent.KEYCODE_DPAD_LEFT;
        int right = KeyEvent.KEYCODE_DPAD_RIGHT;
        int up = KeyEvent.KEYCODE_DPAD_UP;
        int down = KeyEvent.KEYCODE_DPAD_DOWN;
        for (String key : POSITIONS) {
            boolean vertical = isVerticalPosition(key);
            assertEquals(key.endsWith("_y_pct"), vertical);
            assertEquals(-1, HomeSettingsPreviewController.directionFor(left, vertical));
            assertEquals(1, HomeSettingsPreviewController.directionFor(right, vertical));
            assertEquals(vertical ? -1 : 0, HomeSettingsPreviewController.directionFor(up, vertical));
            assertEquals(vertical ? 1 : 0, HomeSettingsPreviewController.directionFor(down, vertical));
            assertEquals(0, HomeSettingsPreviewController.directionFor(KeyEvent.KEYCODE_DPAD_CENTER, vertical));
        }
        VisualPreviewDraft weather = toggle(KEY_WEATHER_Y_PERCENT);
        weather.move(HomeSettingsPreviewController.directionFor(down, isVerticalPosition(weather.key())));
        assertEquals(1, weather.resolve(KEY_WEATHER_Y_PERCENT, 0));
        assertEquals(50, weather.resolve(KEY_DOCK_Y, 50));
        assertEquals(20, weather.resolve(KEY_CLOCK_Y, 20));
        assertNull(weather.finish(false));
    }
}
