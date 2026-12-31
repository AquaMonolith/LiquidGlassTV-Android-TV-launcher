package com.liquidglasstv.updater;

import com.liquidglasstv.updatecore.BridgeContract;
import org.junit.Test;
import static org.junit.Assert.*;

public class BridgeContractTest {
    private static final String SHA="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    @Test public void acceptsOnlyExactOfficialLauncherAssetAndNewVersion(){
        String v="0.13.24",url=BridgeContract.launcherUrl(v);
        assertTrue(BridgeContract.validRequest(v,215,url,SHA,1000,214));
        assertFalse(BridgeContract.validRequest(v,214,url,SHA,1000,214));
        assertFalse(BridgeContract.validRequest(v,215,BridgeContract.helperUrl(),SHA,1000,214));
        assertFalse(BridgeContract.validRequest(v,215,url+"?redirect=x",SHA,1000,214));
        assertFalse(BridgeContract.validRequest(v,215,"https://attacker.invalid/launcher.apk",SHA,1000,214));
        assertFalse(BridgeContract.validRequest(v,215,url,"bad",1000,214));
        assertFalse(BridgeContract.validRequest(v,215,url,SHA,0,214));
        assertFalse(BridgeContract.validRequest(v,215,url,SHA,BridgeContract.MAX_BYTES+1,214));
        assertNull(BridgeContract.launcherAsset("../updater-1"));
    }
    @Test public void onlyKnownCompanionsAreCompatibleAndOnlyOneKnownVersionIsOutdated(){
        assertTrue(BridgeContract.compatibleHelperVersion(1,"1.0"));
        assertTrue(BridgeContract.compatibleHelperVersion(2,"2.0"));
        assertTrue(BridgeContract.outdatedHelperVersion(1,"1.0"));
        assertFalse(BridgeContract.outdatedHelperVersion(2,"2.0"));
        assertFalse(BridgeContract.compatibleHelperVersion(1,"2.0"));
        assertFalse(BridgeContract.compatibleHelperVersion(2,"1.0"));
        assertFalse(BridgeContract.compatibleHelperVersion(3,"3.0"));
        assertFalse(BridgeContract.compatibleHelperVersion(2,null));
        assertEquals("2.0",BridgeContract.HELPER_VERSION);
        assertEquals("updater-2",BridgeContract.HELPER_TAG);
        assertEquals("https://github.com/"+BridgeContract.REPOSITORY+
                "/releases/download/updater-2/LiquidGlassTV_Update_2.apk",BridgeContract.helperUrl());
    }
    @Test public void verifyExactVersionsAndSeparateAssets(){
        assertTrue(BridgeContract.exactVersion(215,"0.13.24",215,"0.13.24"));
        assertFalse(BridgeContract.exactVersion(215,"0.13.24",216,"0.13.24"));
        assertFalse(BridgeContract.exactVersion(215,"0.13.24",215,"0.13.25"));
        assertEquals("LiquidGlassTV_0.13.24.apk",BridgeContract.launcherAsset("0.13.24"));
        assertNotEquals(BridgeContract.HELPER_ASSET,BridgeContract.launcherAsset("1.0"));
        assertFalse(BridgeContract.validVersion(BridgeContract.HELPER_TAG));
    }
}
