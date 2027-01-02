package com.liquidglasstv.launcher;

import org.junit.Test;

import java.util.EnumMap;

import static org.junit.Assert.*;

public class LiquidCastCapabilitiesTest {
    private static final class Receiver implements LiquidCastCapabilities.Receiver {
        boolean ready, opened = true;
        int calls;
        @Override public boolean isReady() { return ready; }
        @Override public boolean open() { calls++; return opened; }
    }

    @Test public void unintegratedPreviewNeverClaimsAReceiver() {
        LiquidCastCapabilities absent = LiquidCastCapabilities.withoutReceivers(true);
        assertEquals(LiquidCastCapabilities.Status.NOT_VERIFIED, absent.status(LiquidCastCapabilities.Mode.AIRPLAY));
        assertEquals(LiquidCastCapabilities.Status.NOT_VERIFIED, absent.status(LiquidCastCapabilities.Mode.MIRACAST));
        assertEquals(LiquidCastCapabilities.Status.NOT_INTEGRATED, absent.status(LiquidCastCapabilities.Mode.LOCAL_FILES));
        for (LiquidCastCapabilities.Mode mode : LiquidCastCapabilities.Mode.values()) assertFalse(absent.open(mode));
    }

    @Test public void wifiDirectDoesNotProveNativeMiracastAndAbsenceBlocksIt() {
        Receiver receiver = new Receiver();
        receiver.ready = true;
        EnumMap<LiquidCastCapabilities.Mode, LiquidCastCapabilities.Receiver> installed = new EnumMap<>(LiquidCastCapabilities.Mode.class);
        installed.put(LiquidCastCapabilities.Mode.MIRACAST, receiver);
        LiquidCastCapabilities noWifi = new LiquidCastCapabilities(false, installed);
        assertEquals(LiquidCastCapabilities.Status.NO_WIFI_DIRECT, noWifi.status(LiquidCastCapabilities.Mode.MIRACAST));
        assertFalse(noWifi.open(LiquidCastCapabilities.Mode.MIRACAST));
        assertEquals(0, receiver.calls);
    }

    @Test public void verifiedAdapterIsIndependentAndRecheckedOnInvocation() {
        Receiver files = new Receiver();
        files.ready = true;
        EnumMap<LiquidCastCapabilities.Mode, LiquidCastCapabilities.Receiver> adapters = new EnumMap<>(LiquidCastCapabilities.Mode.class);
        adapters.put(LiquidCastCapabilities.Mode.LOCAL_FILES, files);
        LiquidCastCapabilities c = new LiquidCastCapabilities(false, adapters);
        adapters.clear(); // registry copied, not a mutable external capability list
        assertEquals(LiquidCastCapabilities.Status.DEVELOPMENT_AVAILABLE, c.status(LiquidCastCapabilities.Mode.LOCAL_FILES));
        assertFalse(c.open(LiquidCastCapabilities.Mode.AIRPLAY));
        files.ready = false;
        assertFalse(c.open(LiquidCastCapabilities.Mode.LOCAL_FILES));
        assertEquals(0, files.calls);
        files.ready = true;
        assertTrue(c.open(LiquidCastCapabilities.Mode.LOCAL_FILES));
        files.opened = false;
        assertFalse(c.open(LiquidCastCapabilities.Mode.LOCAL_FILES));
        assertEquals(2, files.calls);
    }

    @Test public void adapterExceptionsFailClosed() {
        EnumMap<LiquidCastCapabilities.Mode, LiquidCastCapabilities.Receiver> adapters = new EnumMap<>(LiquidCastCapabilities.Mode.class);
        adapters.put(LiquidCastCapabilities.Mode.AIRPLAY, new LiquidCastCapabilities.Receiver() {
            public boolean isReady() { throw new IllegalStateException(); }
            public boolean open() { fail(); return true; }
        });
        adapters.put(LiquidCastCapabilities.Mode.LOCAL_FILES, new LiquidCastCapabilities.Receiver() {
            public boolean isReady() { return true; }
            public boolean open() { throw new IllegalStateException(); }
        });
        LiquidCastCapabilities c = new LiquidCastCapabilities(true, adapters);
        assertEquals(LiquidCastCapabilities.Status.NOT_VERIFIED, c.status(LiquidCastCapabilities.Mode.AIRPLAY));
        assertFalse(c.open(LiquidCastCapabilities.Mode.AIRPLAY));
        assertFalse(c.open(LiquidCastCapabilities.Mode.LOCAL_FILES));
    }
    @Test public void pcDevelopmentAdapterDoesNotImplyNativeOrPhoneReadiness() {
        Receiver r = new Receiver(); r.ready = true;
        EnumMap<LiquidCastCapabilities.Mode, LiquidCastCapabilities.Receiver> adapters =
                new EnumMap<>(LiquidCastCapabilities.Mode.class);
        adapters.put(LiquidCastCapabilities.Mode.PC_FILES, r);
        LiquidCastCapabilities c = new LiquidCastCapabilities(true, adapters);
        assertEquals(LiquidCastCapabilities.Status.DEVELOPMENT_AVAILABLE, c.status(LiquidCastCapabilities.Mode.PC_FILES));
        assertEquals(LiquidCastCapabilities.Status.NOT_INTEGRATED, c.status(LiquidCastCapabilities.Mode.LOCAL_FILES));
        assertEquals(LiquidCastCapabilities.Status.NOT_VERIFIED, c.status(LiquidCastCapabilities.Mode.AIRPLAY));
        assertEquals(LiquidCastCapabilities.Status.NOT_VERIFIED, c.status(LiquidCastCapabilities.Mode.MIRACAST));
        assertTrue(c.open(LiquidCastCapabilities.Mode.PC_FILES)); assertEquals(1, r.calls);
        r.ready=false; assertFalse(c.open(LiquidCastCapabilities.Mode.PC_FILES)); assertEquals(1, r.calls);
    }
}
