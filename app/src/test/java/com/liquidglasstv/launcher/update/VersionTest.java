package com.liquidglasstv.launcher.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VersionTest {

    @Test
    public void parsesPrefixAndSuffix() {
        assertEquals(0, Version.parse("v10.151").compareTo(Version.parse("10.151")));
        assertEquals(0, Version.parse("10.152-beta.1").compareTo(Version.parse("10.152")));
        assertTrue(Version.parse("10.152-beta.1").isNewerThan(Version.parse("10.151")));
    }

    @Test
    public void comparesNumericallyNotLexicographically() {
        assertFalse(Version.parse("10.9").isNewerThan(Version.parse("10.151")));
        assertTrue(Version.parse("10.151").isNewerThan(Version.parse("10.9")));
        assertTrue(Version.parse("11").isNewerThan(Version.parse("10.151")));
    }

    @Test
    public void garbageIsNotValidAndNotNewer() {
        assertFalse(Version.parse("").isValid());
        assertFalse(Version.parse(null).isValid());
        assertFalse(Version.parse("nightly").isValid());
        assertFalse(Version.parse("nightly").isNewerThan(Version.parse("10.151")));
    }

    @Test
    public void parsesVersionCodeFromReleaseBody() {
        assertEquals(186, Updater.parseVersionCode("- Новое\nversionCode: 186\n- Фикс"));
        assertEquals(187, Updater.parseVersionCode("versionCode=187"));
        assertEquals(-1, Updater.parseVersionCode("без метаданных"));
        assertEquals(-1, Updater.parseVersionCode(null));
    }
}
