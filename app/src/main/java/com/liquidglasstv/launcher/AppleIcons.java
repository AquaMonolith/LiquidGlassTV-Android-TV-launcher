package com.liquidglasstv.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.ViewOutlineProvider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class AppleIcons {
    private static final Map<String, Integer> BACKGROUNDS = new HashMap<String, Integer>();
    static {
        BACKGROUNDS.put("com.android.vending", 0xFFFFFFFF);
    }

    private AppleIcons() {
    }

    static float cornerRadius(int sizePx) {
        return 0.225f * sizePx;
    }

    static void applyOutline(View view) {
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), cornerRadius(Math.min(v.getWidth(), v.getHeight())));
            }
        });
        view.setClipToOutline(true);
    }

    static Drawable dockIcon(Context ctx, String pkg, Drawable icon, int sizePx) {
        Drawable d = fullBleed(ctx, pkg, icon, sizePx);
        return d;
    }

    private static Drawable trimmed(Context ctx, Drawable icon, int sizePx) {
        int n = Math.max(sizePx, 96);
        Drawable d = icon.getConstantState() != null ? icon.getConstantState().newDrawable().mutate() : icon;
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, n, n);
        d.draw(new Canvas(bmp));
        int l = n, t = n, r = -1, b = -1;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if (Color.alpha(bmp.getPixel(x, y)) < 200) continue;
                if (x < l) l = x;
                if (x > r) r = x;
                if (y < t) t = y;
                if (y > b) b = y;
            }
        }
        if (r < 0) {
            bmp.recycle();
            return icon;
        }
        int in = Math.round((r - l) * 0.02f);
        android.graphics.Bitmap cut = android.graphics.Bitmap.createBitmap(bmp, l + in, t + in,
                Math.max(1, r - l - 2 * in), Math.max(1, b - t - 2 * in));
        if (cut != bmp) bmp.recycle();
        return new BitmapDrawable(ctx.getResources(), cut);
    }

    private static Drawable sharpestIcon(Context ctx, String pkg, Drawable fallback) {
        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER).setPackage(pkg);
            ResolveInfo ri = pm.resolveActivity(tv, 0);
            int id = ri != null && ri.activityInfo.getIconResource() != 0 ? ri.activityInfo.getIconResource() : ai.icon;
            if (id != 0) return pm.getResourcesForApplication(ai).getDrawableForDensity(id, DisplayMetrics.DENSITY_XXXHIGH, null);
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private static BitmapDrawable rasterize(Context ctx, Drawable d, int n) {
        Drawable copy = d.getConstantState() != null ? d.getConstantState().newDrawable().mutate() : d;
        android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888);
        copy.setBounds(0, 0, n, n);
        copy.setFilterBitmap(true);
        copy.draw(new Canvas(bmp));
        return new BitmapDrawable(ctx.getResources(), bmp);
    }

    private static Drawable onBackground(Drawable flat, int bg) {
        if (!(flat instanceof BitmapDrawable)) return flat;
        android.graphics.Bitmap src = ((BitmapDrawable) flat).getBitmap();
        android.graphics.Bitmap out = src.copy(android.graphics.Bitmap.Config.ARGB_8888, true);
        int w = out.getWidth(), h = out.getHeight();
        int[] px = new int[w * h];
        out.getPixels(px, 0, w, 0, 0, w, h);
        int br = Color.red(bg), bgG = Color.green(bg), bb = Color.blue(bg);
        for (int i = 0; i < px.length; i++) {
            int c = px[i];
            int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
            float t = Math.min(1f, Math.max(r, Math.max(g, b)) / 200f);
            px[i] = Color.rgb(Math.min(255, r + Math.round((1 - t) * br)),
                    Math.min(255, g + Math.round((1 - t) * bgG)),
                    Math.min(255, b + Math.round((1 - t) * bb)));
        }
        out.setPixels(px, 0, w, 0, 0, w, h);
        return new BitmapDrawable(out);
    }

    static Drawable settingsIcon(Context ctx, int sizePx) {
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFE5E5EA, 0xFFAEAEB2});
        bg.setSize(sizePx, sizePx);
        Drawable gear = ctx.getDrawable(R.drawable.ic_settings).mutate();
        gear.setTint(0xFF3A3A3C);
        LayerDrawable d = new LayerDrawable(new Drawable[]{bg, gear});
        int in = Math.round(sizePx * 0.2f);
        d.setLayerInset(1, in, in, in, in);
        return d;
    }

    private static Drawable fullBleed(Context ctx, String pkg, Drawable icon, int sizePx) {
        if (Build.VERSION.SDK_INT < 26) return trimmed(ctx, icon, sizePx);
        Integer bgOverride = BACKGROUNDS.get(pkg);
        if (bgOverride != null && !(icon instanceof AdaptiveIconDrawable)) {
            try {
                Drawable app = ctx.getPackageManager().getApplicationIcon(pkg);
                if (app instanceof AdaptiveIconDrawable) icon = app;
            } catch (PackageManager.NameNotFoundException ignored) {
            }
            if (!(icon instanceof AdaptiveIconDrawable)) {
                Drawable sharp = sharpestIcon(ctx, pkg, icon);
                LayerDrawable d = new LayerDrawable(new Drawable[]{new ColorDrawable(bgOverride),
                        onBackground(rasterize(ctx, sharp, Math.max(sizePx * 2, 256)), bgOverride)});
                int in = Math.round(sizePx * 0.12f);
                d.setLayerInset(1, in, in, in, in);
                return d;
            }
        }
        if (!(icon instanceof AdaptiveIconDrawable)) return trimmed(ctx, icon, sizePx);
        AdaptiveIconDrawable a = (AdaptiveIconDrawable) icon;
        List<Drawable> layers = new ArrayList<Drawable>();
        Integer bg = BACKGROUNDS.get(pkg);
        if (bg != null) layers.add(new ColorDrawable(bg));
        else if (a.getBackground() != null) layers.add(a.getBackground());
        if (a.getForeground() != null) layers.add(a.getForeground());
        if (layers.isEmpty()) return icon;
        LayerDrawable d = new LayerDrawable(layers.toArray(new Drawable[layers.size()]));
        int q = -sizePx / 4;
        for (int i = 0; i < layers.size(); i++) d.setLayerInset(i, q, q, q, q);
        return d;
    }
}
