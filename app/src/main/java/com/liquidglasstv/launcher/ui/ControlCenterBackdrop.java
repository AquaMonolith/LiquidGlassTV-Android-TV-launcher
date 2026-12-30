package com.liquidglasstv.launcher.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.View;
import android.view.Window;

import com.liquidglasstv.launcher.perf.DeviceProfile;

import java.util.ArrayList;
import java.util.List;

/**
 * A single low-resolution copy of the launcher window supplies the frosted texture
 * inside each Control Center tile. The dialog is a separate window, so the copy
 * never captures the tile itself; the uncovered desktop continues rendering normally.
 */
public final class ControlCenterBackdrop implements View.OnAttachStateChangeListener {
    private static final int MAX_ERRORS = 3;
    private final Window sourceWindow;
    private final View home;
    private final View popup;
    private final int sampleEdge;
    private final long intervalMs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<TileBackdrop> tiles = new ArrayList<>();
    private final int[] homeScreenPosition = new int[2];
    private final int[] homeWindowPosition = new int[2];
    private final Runnable refresh = this::capture;
    private Bitmap capture;
    private Bitmap frame;
    private int[] pixels;
    private int[] scratch;
    private int sourceWidth;
    private int sourceHeight;
    private boolean closed;
    private int errors;

    private ControlCenterBackdrop(Window sourceWindow, View home, View popup) {
        this.sourceWindow = sourceWindow;
        this.home = home;
        this.popup = popup;
        boolean low = DeviceProfile.get(home.getContext()).tier() == DeviceProfile.Tier.LOW;
        sampleEdge = low ? 192 : 256;
        intervalMs = low ? 1400 : 800;
    }

    public static void attach(Window sourceWindow, View home, View popup,
                              int[] roundedTileIds, int[] circleTileIds) {
        if (sourceWindow == null || home == null || popup == null) return;
        ControlCenterBackdrop backdrop = new ControlCenterBackdrop(sourceWindow, home, popup);
        for (int id : roundedTileIds) backdrop.install(popup.findViewById(id), false);
        for (int id : circleTileIds) backdrop.install(popup.findViewById(id), true);
        if (backdrop.tiles.isEmpty()) return;
        popup.addOnAttachStateChangeListener(backdrop);
        if (popup.isAttachedToWindow()) backdrop.handler.post(backdrop.refresh);
    }

    private void install(View tile, boolean circle) {
        if (tile == null) return;
        Drawable previous = tile.getBackground();
        if (previous == null || previous.getConstantState() == null) return;
        // Recreate rather than reuse the attached drawable: View.setBackground()
        // clears the old drawable callback, which would otherwise break focus states.
        Drawable original = previous.getConstantState().newDrawable(tile.getResources()).mutate();
        TileBackdrop texture = new TileBackdrop(tile, circle);
        int start = tile.getPaddingStart(), top = tile.getPaddingTop();
        int end = tile.getPaddingEnd(), bottom = tile.getPaddingBottom();
        // Keep the approved selector, stroke, highlight, focus and press states.
        tile.setBackground(new LayerDrawable(new Drawable[]{texture, original}));
        tile.setPaddingRelative(start, top, end, bottom);
        tiles.add(texture);
    }

    private boolean visible() {
        return !closed && popup.isAttachedToWindow() && popup.isShown()
                && popup.getWindowVisibility() == View.VISIBLE
                && home.isShown() && home.getWindowVisibility() == View.VISIBLE;
    }

    private void capture() {
        if (!visible()) {
            if (!closed && popup.isAttachedToWindow()) next(intervalMs);
            return;
        }
        int width = home.getWidth(), height = home.getHeight();
        if (width <= 0 || height <= 0) {
            next(intervalMs);
            return;
        }
        float scale = Math.min(1f, sampleEdge / (float) Math.max(width, height));
        int sw = Math.max(1, Math.round(width * scale));
        int sh = Math.max(1, Math.round(height * scale));
        if (capture == null || capture.getWidth() != sw || capture.getHeight() != sh) {
            try {
                capture = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                frame = null;
                pixels = new int[sw * sh];
                scratch = new int[sw * sh];
            } catch (RuntimeException | OutOfMemoryError unavailable) {
                // Older/vendor-specific devices can retain the original translucent tint.
                stop();
                return;
            }
        }
        home.getLocationInWindow(homeWindowPosition);
        Rect source = new Rect(homeWindowPosition[0], homeWindowPosition[1],
                homeWindowPosition[0] + width, homeWindowPosition[1] + height);
        final Bitmap target = capture;
        try {
            PixelCopy.request(sourceWindow, source, target,
                    result -> complete(result, target, width, height), handler);
        } catch (RuntimeException unavailable) {
            failed();
        }
    }

    private void complete(int result, Bitmap target, int width, int height) {
        if (closed) return;
        if (result != PixelCopy.SUCCESS) {
            failed();
            return;
        }
        if (!visible()) {
            next(intervalMs);
            return;
        }
        errors = 0;
        int sw = target.getWidth(), sh = target.getHeight();
        try {
            target.getPixels(pixels, 0, sw, 0, 0, sw, sh);
            BackdropBlur.apply(pixels, scratch, sw, sh, 3);
            // Publish a fresh tiny immutable frame (rather than modifying a bitmap
            // still referenced by a RenderThread display list).
            frame = Bitmap.createBitmap(pixels, sw, sh, Bitmap.Config.ARGB_8888);
            sourceWidth = width;
            sourceHeight = height;
            home.getLocationOnScreen(homeScreenPosition);
            for (TileBackdrop tile : tiles) tile.invalidateSelf();
        } catch (RuntimeException | OutOfMemoryError unavailable) {
            stop();
            return;
        }
        next(intervalMs);
    }

    private void failed() {
        if (++errors >= MAX_ERRORS) stop();
        else next(intervalMs);
    }

    private void next(long delay) {
        if (closed) return;
        handler.removeCallbacks(refresh);
        handler.postDelayed(refresh, delay);
    }

    private void stop() {
        closed = true;
        handler.removeCallbacks(refresh);
        capture = null;
        frame = null;
        pixels = scratch = null;
        for (TileBackdrop tile : tiles) {
            tile.shaderBitmap = null;
            tile.shader = null;
            tile.paint.setShader(null);
            tile.invalidateSelf();
        }
        popup.removeOnAttachStateChangeListener(this);
    }

    @Override public void onViewAttachedToWindow(View v) { next(0); }
    @Override public void onViewDetachedFromWindow(View v) { stop(); }

    private final class TileBackdrop extends Drawable {
        private final View tile;
        private final boolean circle;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Matrix transform = new Matrix();
        private final RectF area = new RectF();
        private final int[] tileScreenPosition = new int[2];
        private Bitmap shaderBitmap;
        private BitmapShader shader;

        TileBackdrop(View tile, boolean circle) {
            this.tile = tile;
            this.circle = circle;
        }

        @Override public void draw(Canvas canvas) {
            Bitmap sample = frame;
            if (sample == null || sourceWidth <= 0 || sourceHeight <= 0 || getBounds().isEmpty()) return;
            if (shaderBitmap != sample) {
                shaderBitmap = sample;
                shader = new BitmapShader(sample, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                paint.setShader(shader);
            }
            tile.getLocationOnScreen(tileScreenPosition);
            // The popup itself grows and shrinks from the actual shortcut. Include all
            // ancestor transforms, not only the independent focus animation on this tile.
            float sx = 1f, sy = 1f;
            for (View node = tile; node != null; ) {
                sx *= node.getScaleX();
                sy *= node.getScaleY();
                node = node.getParent() instanceof View ? (View) node.getParent() : null;
            }
            sx = Math.max(.01f, sx);
            sy = Math.max(.01f, sy);
            transform.setScale(sourceWidth / (float) sample.getWidth() / sx,
                    sourceHeight / (float) sample.getHeight() / sy);
            transform.postTranslate((homeScreenPosition[0] - tileScreenPosition[0]) / sx,
                    (homeScreenPosition[1] - tileScreenPosition[1]) / sy);
            shader.setLocalMatrix(transform);
            area.set(getBounds());
            if (circle) canvas.drawOval(area, paint);
            else {
                float radius = Math.min(34f * tile.getResources().getDisplayMetrics().density,
                        Math.min(area.width(), area.height()) / 2f);
                canvas.drawRoundRect(area, radius, radius, paint);
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
