package com.liquidglasstv.launcher.perf;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;

/**
 * Класс устройства -> бюджет эффектов (ревью, P-3/P-4/P-5).
 */
public final class DeviceProfile {

    public enum Tier {LOW, MID, HIGH}

    private static volatile DeviceProfile instance;

    private final Tier hardwareTier;
    private volatile Tier selectedTier;
    private final int memoryClassMb;
    private final int cores;
    private final boolean lowRamDevice;

    private DeviceProfile(Tier tier, int memoryClassMb, int cores, boolean lowRamDevice) {
        this.hardwareTier = tier;
        this.memoryClassMb = memoryClassMb;
        this.cores = cores;
        this.lowRamDevice = lowRamDevice;
    }

    public static DeviceProfile get(Context ctx) {
        DeviceProfile p = instance;
        if (p == null) {
            synchronized (DeviceProfile.class) {
                p = instance;
                if (p == null) {
                    p = detect(ctx.getApplicationContext());
                    instance = p;
                }
            }
        }
        return p;
    }

    private static DeviceProfile detect(Context app) {
        ActivityManager am = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
        boolean lowRam = am != null && am.isLowRamDevice();
        int memClass = am != null ? am.getMemoryClass() : 128;
        int cores = Runtime.getRuntime().availableProcessors();
        Tier tier;
        if (lowRam || memClass < 128 || cores <= 2) tier = Tier.LOW;
        else if (memClass < 256 || cores <= 4) tier = Tier.MID;
        else tier = Tier.HIGH;
        return new DeviceProfile(tier, memClass, cores, lowRam);
    }

    public Tier tier() {
        return selectedTier == null ? hardwareTier : selectedTier;
    }

    /** Explicit modes affect rendering, never the physical memory budget. */
    public void selectMode(String mode) {
        if ("lite".equals(mode)) selectedTier = Tier.LOW;
        else if ("balanced".equals(mode)) selectedTier = Tier.MID;
        else if ("ultra".equals(mode)) selectedTier = Tier.HIGH;
        else selectedTier = null;
    }

    public int memoryClassMb() {
        return memoryClassMb;
    }

    public int cores() {
        return cores;
    }

    public boolean isLowRam() {
        return lowRamDevice;
    }

    public int weatherParticles(int desired) {
        switch (tier()) {
            case LOW:
                return Math.min(desired, 28);
            case MID:
                return Math.min(desired, 56);
            default:
                return desired;
        }
    }

    public int targetFps() {
        return tier() == Tier.LOW ? 30 : 60;
    }

    public boolean allowLiveWallpaper() {
        return tier() != Tier.LOW;
    }

    public boolean allowBlur() {
        return Build.VERSION.SDK_INT >= 31 && tier() != Tier.LOW;
    }

    public int iconCacheKb() {
        return Math.max(2 * 1024, Math.min(12 * 1024, memoryClassMb * 1024 / 16));
    }

    public int wallpaperCacheKb() {
        return hardwareTier == Tier.LOW ? 8 * 1024
                : hardwareTier == Tier.MID ? 16 * 1024 : 24 * 1024;
    }
}
