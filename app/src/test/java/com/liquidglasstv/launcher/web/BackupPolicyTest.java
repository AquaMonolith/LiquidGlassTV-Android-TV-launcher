package com.liquidglasstv.launcher.web;
import org.junit.Test;
import static org.junit.Assert.*;

public class BackupPolicyTest {
    @Test public void strictScopeAndTypes() {
        for(String key:BackupPolicy.keys())assertTrue(BackupPolicy.allows(key,null));
        assertTrue(BackupPolicy.allows("show_clock",true));
        assertFalse(BackupPolicy.allows("show_clock","true"));
        assertTrue(BackupPolicy.allows("wallpaper",20));
        assertFalse(BackupPolicy.allows("wallpaper",21));
        assertTrue(BackupPolicy.allows("slideshow_set","0,20"));
        assertFalse(BackupPolicy.allows("slideshow_set","0,21"));
        assertFalse(BackupPolicy.allows("slideshow_set","0,0"));
        assertTrue(BackupPolicy.allows("favorites_order","com.example.video/com.example.video.Main|com.example.music/.Main"));
        assertFalse(BackupPolicy.allows("favorites_order","com.example.app;reboot"));
        assertTrue(BackupPolicy.allows("ambient_delay",60000L));
        assertTrue(BackupPolicy.isLong("ambient_delay"));
        for(String legacy:new String[]{"standard","oled","unknown","pending"})
            assertTrue("Old settings backups stay importable", BackupPolicy.allows("display_type",legacy));
        assertFalse(BackupPolicy.allows("display_type","invented"));
        for(String sensitive:new String[]{"adb_key","update_apk_url","update_sha256","receiver_name","system_optimized_v1","weather_cache","media_history","token","migrated_dock_y_baseline_v1"})
            assertFalse(BackupPolicy.allows(sensitive,null));
    }
    @Test public void invalidLegacyValuesNeverPoisonFutureSnapshots() {
        assertEquals(130,BackupPolicy.normalized("weather_size_pct",999));
        assertEquals(20,BackupPolicy.normalized("wallpaper",27));
        assertEquals("0,20",BackupPolicy.normalized("slideshow_set","0,27,20,20"));
        assertEquals("none",BackupPolicy.normalized("slideshow_set","25,26"));
        assertNull(BackupPolicy.normalized("performance_mode","bogus"));
        assertEquals("balanced",BackupPolicy.normalized("performance_mode","balanced"));
        assertEquals(78,BackupPolicy.normalized("glass_opacity",78));
    }
    @Test public void onlyNoncriticalUserAppsCanOpenRemovalCard() {
        OptimizerPolicy.Group user=OptimizerPolicy.classifyUser("com.example.tvplayer",false,false,true,true);
        assertEquals(OptimizerPolicy.Group.USER,user);
        assertTrue(OptimizerPolicy.mayOpen(user,OptimizerPolicy.Action.UNINSTALL,true,false,false,true));
        assertFalse(OptimizerPolicy.mayOpen(user,OptimizerPolicy.Action.UNINSTALL,true,false,false,false));
        assertFalse(OptimizerPolicy.mayOpen(user,OptimizerPolicy.Action.DISABLE,true,false,false,true));
        assertFalse(OptimizerPolicy.mayOpen(OptimizerPolicy.Group.RECOMMENDED,OptimizerPolicy.Action.UNINSTALL,true,false,true,true));
        assertEquals(OptimizerPolicy.Group.PROTECTED,OptimizerPolicy.classifyUser("com.example.tvplayer",true,false,true,true));
        assertEquals(OptimizerPolicy.Group.PROTECTED,OptimizerPolicy.classifyUser("com.example.tvplayer",false,true,true,true));
        assertEquals(OptimizerPolicy.Group.PROTECTED,OptimizerPolicy.classifyUser("com.example.tvplayer",false,false,false,true));
        assertEquals(OptimizerPolicy.Group.PROTECTED,OptimizerPolicy.classifyUser("com.example.tvplayer",false,false,true,false));
        assertEquals(OptimizerPolicy.Group.PROTECTED,OptimizerPolicy.classifyUser("com.example.remote",false,false,true,true));
        assertFalse(OptimizerPolicy.validPackageId("com.example.tvplayer;reboot"));
    }
}
