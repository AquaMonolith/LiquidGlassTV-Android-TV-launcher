package com.liquidglasstv.launcher;

import android.content.Intent;
import com.liquidglasstv.launcher.liquidcast.pc.PcCastActivity;
import com.liquidglasstv.launcher.liquidcast.pc.PhoneCastActivity;
import java.util.EnumMap;
import java.util.Map;

/** Explicit developer-only local file receivers; no native or external APK adapters. */
final class LiquidCastLocalAdapters {
    private LiquidCastLocalAdapters() {}
    static Map<LiquidCastCapabilities.Mode,LiquidCastCapabilities.Receiver> receivers(MainActivity activity) {
        EnumMap<LiquidCastCapabilities.Mode,LiquidCastCapabilities.Receiver> result =
                new EnumMap<>(LiquidCastCapabilities.Mode.class);
        result.put(LiquidCastCapabilities.Mode.PC_FILES, new LiquidCastCapabilities.Receiver() {
            @Override public boolean isReady() {
                return BuildConfig.LIQUID_CAST_PREVIEW && !activity.isFinishing() &&
                        !activity.isDestroyed() && PcCastActivity.hasPrivateNetwork(activity);
            }
            @Override public boolean open() {
                if (!isReady()) return false;
                activity.startActivity(new Intent(activity, PcCastActivity.class));
                return true;
            }
        });
        result.put(LiquidCastCapabilities.Mode.LOCAL_FILES, new LiquidCastCapabilities.Receiver() {
            @Override public boolean isReady() {
                return BuildConfig.LIQUID_CAST_PREVIEW && !activity.isFinishing() &&
                        !activity.isDestroyed() && PhoneCastActivity.hasPrivateNetwork(activity);
            }
            @Override public boolean open() {
                if (!isReady()) return false;
                activity.startActivity(new Intent(activity, PhoneCastActivity.class));
                return true;
            }
        });
        return result;
    }
}
