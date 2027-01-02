package com.liquidglasstv.launcher;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.json.JSONObject;
import java.lang.reflect.Field;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

public final class WeatherProbeInstrumentation extends Instrumentation {
    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }

    @Override public void onStart() {
        Bundle result = new Bundle();
        WeatherProbeActivity activity = null;
        try {
            Intent i = new Intent(getTargetContext(), WeatherProbeActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity = (WeatherProbeActivity) startActivitySync(i);
            final WeatherProbeActivity a = activity;
            settle(a);
            RectF first = assertGeometry(a, "initial summary");
            require(!first.isEmpty(), "initial text empty");
            require(onMain(() -> running(a.effect)), "cloud effect not running");

            // Steady-state attribution: no user mutations, real attached view,
            // actual Choreographer and pre-draw callbacks. Timing is observational;
            // counts are normalized by actual callbacks/frames, not wall-clock FPS.
            onMain(() -> { WeatherProbeCounters.reset(); return null; });
            SystemClock.sleep(3000);
            JSONObject stats = onMain(() -> counts());
            require(stats.getInt("preDraw") >= 12, "too few pre-draws");
            require(stats.getInt("callbacks") >= stats.getInt("updates"), "invalid callback counts");
            require(stats.getInt("updates") >= 12, "effect did not animate");
            require(stats.getInt("draws") >= 12, "effect did not render");

            // Same-size TextView content change follows MainActivity's resume() contract.
            onMain(() -> { a.condition.setText("WWWWWWWWWWWWWWWW"); a.effect.resume(); return null; });
            settle(a);
            RectF text = assertGeometry(a, "same-size text mutation");
            require(text.right > first.right, "longer string did not expand bounds");

            onMain(() -> { a.summary.setVisibility(View.GONE); a.forecast.setVisibility(View.VISIBLE); return null; });
            settle(a);
            RectF forecast = assertGeometry(a, "forecast style");
            require(!forecast.isEmpty() && !forecast.equals(text), "style switch did not change viewport");
            onMain(() -> {
                a.forecast.removeViewAt(0); // actual hierarchy/layout change
                return null;
            });
            settle(a);
            assertGeometry(a, "forecast cells removed");

            onMain(() -> {
                FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) a.card.getLayoutParams();
                params.width = a.dp(210); params.height = a.dp(140);
                a.card.setLayoutParams(params);
                return null;
            });
            settle(a);
            RectF resized = assertGeometry(a, "resize");
            require(!resized.isEmpty() && !resized.equals(forecast), "resize did not change viewport");

            onMain(() -> {
                a.card.setScaleX(.72f); a.card.setScaleY(.72f);
                a.card.setTranslationX(a.dp(12)); a.card.setTranslationY(a.dp(9)); return null;
            });
            settle(a);
            require(assertGeometry(a, "preview scale and move").equals(resized), "relative viewport changed during preview");
            onMain(() -> { a.card.setScaleX(0); return null; });
            settle(a);
            require(assertGeometry(a, "zero-scale").isEmpty(), "zero-scale remained drawable");
            require(!onMain(() -> running(a.effect)), "zero-scale loop not halted");
            onMain(() -> { a.card.setScaleX(.72f); return null; });
            settle(a);
            require(assertGeometry(a, "restore scale").equals(resized), "scale restore stale bounds");
            require(onMain(() -> running(a.effect)), "scale restore did not resume loop");

            onMain(() -> { a.card.setVisibility(View.GONE); return null; });
            settle(a);
            require(!onMain(() -> running(a.effect)), "hidden effect running");
            onMain(() -> { a.card.setVisibility(View.VISIBLE); return null; });
            settle(a);
            assertGeometry(a, "show after hidden");

            onMain(() -> { a.card.removeView(a.effect); return null; });
            settle(a);
            require(!onMain(() -> running(a.effect)), "detached effect running");
            int afterDetach = onMain(() -> WeatherProbeCounters.callbacks);
            SystemClock.sleep(400);
            require(afterDetach == onMain(() -> WeatherProbeCounters.callbacks), "callback leaked after detach");
            onMain(() -> { a.card.addView(a.effect, 0, new FrameLayout.LayoutParams(-1,-1)); a.effect.resume(); return null; });
            settle(a);
            assertGeometry(a, "reattach");
            require(onMain(() -> running(a.effect)), "reattach did not resume loop");

            onMain(() -> { a.effect.stop(); return null; });
            settle(a);
            require(!onMain(() -> running(a.effect)), "stop failed");
            int paused = onMain(() -> WeatherProbeCounters.callbacks);
            SystemClock.sleep(400);
            require(paused == onMain(() -> WeatherProbeCounters.callbacks), "callback leaked after stop");
            onMain(() -> { a.effect.resume(); return null; });
            settle(a);
            assertGeometry(a, "resume");
            require(onMain(() -> running(a.effect)), "resume failed");
            onMain(() -> { a.effect.setMode(WeatherFxView.CLEAR); return null; });
            settle(a);
            require(!onMain(() -> running(a.effect)), "CLEAR animation running");
            int cleared = onMain(() -> WeatherProbeCounters.callbacks);
            SystemClock.sleep(300);
            require(cleared == onMain(() -> WeatherProbeCounters.callbacks), "CLEAR callback leaked");
            result.putString("stats", stats.toString());
            result.putString("geometry", "initial,text,style,hierarchy,resize,preview,scale,visibility,detach,stop,resume,CLEAR: passed");
            result.putString("stream", "\nWeather geometry and counters passed\n" + stats + "\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("error", android.util.Log.getStackTraceString(error));
            result.putString("stream", result.getString("error"));
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void settle(WeatherProbeActivity a) throws Exception {
        onMain(() -> { a.root.invalidate(); return null; });
        SystemClock.sleep(350);
    }

    private static JSONObject counts() throws Exception {
        return new JSONObject()
                .put("passes", WeatherProbeCounters.passes)
                .put("visits", WeatherProbeCounters.visits)
                .put("preDraw", WeatherProbeCounters.preDraw)
                .put("callbacks", WeatherProbeCounters.callbacks)
                .put("updates", WeatherProbeCounters.updates)
                .put("draws", WeatherProbeCounters.draws);
    }

    private static boolean running(WeatherFxView effect) throws Exception {
        Field f = WeatherFxView.class.getDeclaredField("running");
        f.setAccessible(true);
        return f.getBoolean(effect);
    }

    private RectF assertGeometry(WeatherProbeActivity a, String checkpoint) throws Exception {
        return onMain(() -> {
            Field f = WeatherFxView.class.getDeclaredField("textBounds");
            f.setAccessible(true);
            RectF actual = new RectF((RectF) f.get(a.effect));
            RectF expected = reference(a);
            require(actual.equals(expected), checkpoint + ": expected " + expected + " got " + actual);
            return actual;
        });
    }

    // Independent fixture oracle follows original bounds definition, including exact
    // rendered line extents, margins and clipping; no cache or dirty flag.
    private RectF reference(WeatherProbeActivity a) {
        RectF bounds = new RectF();
        if (a.effect.getParent() != a.card || a.effect.getWidth() <= 0 || a.effect.getHeight() <= 0
                || !a.card.isShown() || a.card.getScaleX() <= 0 || a.card.getScaleY() <= 0) return bounds;
        for (int i = 0; i < a.card.getChildCount(); i++)
            collect(a.card.getChildAt(i), a.effect, -a.effect.getLeft(), -a.effect.getTop(), bounds);
        if (!bounds.isEmpty()) {
            float margin = 4f * a.getResources().getDisplayMetrics().density;
            bounds.inset(-margin, -margin);
            if (!bounds.intersect(0, 0, a.effect.getWidth(), a.effect.getHeight())) bounds.setEmpty();
        }
        return bounds;
    }

    private static void collect(View view, View effect, float px, float py, RectF out) {
        if (view == effect || view.getVisibility() != View.VISIBLE || view.getAlpha() <= 0f) return;
        float x = px + view.getX() - view.getScrollX(), y = py + view.getY() - view.getScrollY();
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            Layout layout = text.getLayout();
            if (layout == null || text.length() == 0) return;
            for (int j = 0; j < layout.getLineCount(); j++) {
                float left = Math.max(0, text.getCompoundPaddingLeft() + layout.getLineLeft(j));
                float right = Math.min(text.getWidth(), text.getCompoundPaddingLeft() + layout.getLineRight(j));
                float top = Math.max(0, text.getTotalPaddingTop() + layout.getLineTop(j));
                float bottom = Math.min(text.getHeight(), text.getTotalPaddingTop() + layout.getLineBottom(j));
                if (right > left && bottom > top) out.union(x + left, y + top, x + right, y + bottom);
            }
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), effect, x, y, out);
        }
    }

    private <T> T onMain(Callable<T> work) throws Exception {
        AtomicReference<T> value = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        runOnMainSync(() -> { try { value.set(work.call()); } catch (Throwable t) { failure.set(t); } });
        if (failure.get() != null) throw new AssertionError("Main-thread fixture error", failure.get());
        return value.get();
    }

    private static void require(boolean check, String error) {
        if (!check) throw new AssertionError(error);
    }
}
