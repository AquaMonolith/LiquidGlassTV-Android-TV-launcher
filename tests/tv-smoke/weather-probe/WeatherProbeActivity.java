package com.liquidglasstv.launcher;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liquidglasstv.launcher.perf.DeviceProfile;

/** Uses the actual shipped weather view and the same sibling text structure as its owner. */
public final class WeatherProbeActivity extends Activity {
    FrameLayout root, card;
    WeatherFxView effect;
    LinearLayout summary, forecast;
    TextView condition;

    int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        DeviceProfile.get(this).selectMode("lite");
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.DKGRAY);
        card = new FrameLayout(this);
        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(dp(280), dp(180), Gravity.CENTER);
        root.addView(card, cardParams);
        effect = new WeatherFxView(this);
        card.addView(effect, new FrameLayout.LayoutParams(-1, -1));
        summary = new LinearLayout(this);
        summary.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams summaryParams = new FrameLayout.LayoutParams(dp(200), -2, Gravity.TOP | Gravity.LEFT);
        summaryParams.leftMargin = dp(18); summaryParams.topMargin = dp(18);
        card.addView(summary, summaryParams);
        condition = label("i", 20);
        summary.addView(condition, new LinearLayout.LayoutParams(dp(200), dp(33)));
        summary.addView(label("12°", 24));
        summary.addView(label("Test weather", 17));
        forecast = new LinearLayout(this);
        forecast.setOrientation(LinearLayout.HORIZONTAL);
        FrameLayout.LayoutParams forecastParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        forecastParams.bottomMargin = dp(16);
        card.addView(forecast, forecastParams);
        for (int i = 0; i < 4; i++) {
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.addView(label("Day " + i, 14));
            cell.addView(label("☁", 20));
            cell.addView(label((10 + i) + "°", 16));
            forecast.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        }
        forecast.setVisibility(View.GONE);
        // WeatherFxView has no network responsibility; fixture supplies a known mode.
        effect.setMode(WeatherFxView.CLOUD);
        setContentView(root);
    }

    private TextView label(String value, int size) {
        TextView text = new TextView(this);
        text.setTextColor(Color.WHITE);
        text.setText(value);
        text.setTextSize(size);
        return text;
    }

    @Override protected void onResume() { super.onResume(); if (effect != null) effect.resume(); }
    @Override protected void onPause() { if (effect != null) effect.stop(); super.onPause(); }
}
