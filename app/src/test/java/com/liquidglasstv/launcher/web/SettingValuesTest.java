package com.liquidglasstv.launcher.web;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import static org.junit.Assert.*;

public class SettingValuesTest {
    private void rejects(Runnable attempt) {
        try { attempt.run(); fail("Expected validation failure"); }
        catch (IllegalArgumentException expected) {}
    }
    @Test public void rejectsUnknownPreferenceAndCommandKeys() {
        HashMap<String, String> fields = new HashMap<>();
        fields.put("glass_opacity", "approved");
        assertEquals("approved", SettingValues.knownField(fields, "glass_opacity"));
        rejects(() -> SettingValues.knownField(fields, "system_optimized_v1"));
        rejects(() -> SettingValues.knownField(fields, "adb_shell"));
        rejects(() -> SettingValues.knownField(fields, "../glass_opacity"));
    }
    @Test public void validatesTypesRangeAndGlassStep() {
        assertFalse(SettingValues.bool(false));
        rejects(() -> SettingValues.bool("false"));
        assertEquals(80, SettingValues.range(80, 0, 100, 5));
        assertEquals(0, SettingValues.range(0, 0, 100, 5));
        rejects(() -> SettingValues.range(78, 0, 100, 5));
        rejects(() -> SettingValues.range(105, 0, 100, 5));
        rejects(() -> SettingValues.range("80", 0, 100, 5));
        rejects(() -> SettingValues.range(80.0, 0, 100, 5));
    }
    @Test public void validatesExactPresetAndSlideshowChoices() {
        String[] layouts = {"cinematic", "control_center", "classic"};
        assertEquals("classic", SettingValues.choice(layouts, "classic"));
        rejects(() -> SettingValues.choice(layouts, "arbitrary"));
        Integer[] indexes = {0, 1, 2};
        assertEquals(Arrays.asList(2, 0), SettingValues.multiple(indexes, Arrays.asList(2, 0)));
        assertEquals(Collections.emptyList(), SettingValues.multiple(indexes, Collections.emptyList()));
        rejects(() -> SettingValues.multiple(indexes, Arrays.asList(0, 0)));
        rejects(() -> SettingValues.multiple(indexes, Arrays.asList(99)));
    }
}
