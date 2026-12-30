package com.liquidglasstv.launcher.perf;

import org.junit.Test;
import static org.junit.Assert.*;

public class DeviceProfileTest {
    @Test public void stableModesKeepTheirTier() {
        assertEquals("lite", DeviceProfile.normalizeMode("lite"));
        assertEquals("balanced", DeviceProfile.normalizeMode("balanced"));
        assertEquals("ultra", DeviceProfile.normalizeMode("ultra"));
        assertEquals(DeviceProfile.Tier.LOW, DeviceProfile.tierForMode("lite"));
        assertEquals(DeviceProfile.Tier.MID, DeviceProfile.tierForMode("balanced"));
        assertEquals(DeviceProfile.Tier.HIGH, DeviceProfile.tierForMode("ultra"));
    }

    @Test public void retiredAutoAndUnknownModesUseBalance() {
        for (String legacy : new String[]{null, "", "auto", "unknown"}) {
            assertEquals("balanced", DeviceProfile.normalizeMode(legacy));
            assertEquals(DeviceProfile.Tier.MID, DeviceProfile.tierForMode(legacy));
        }
    }
}
