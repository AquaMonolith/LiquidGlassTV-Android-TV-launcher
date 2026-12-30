package com.liquidglasstv.launcher.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.liquidglasstv.launcher.R;

/** Download surface shared by the launcher updater and optional receiver. */
public final class GlassProgress extends LinearLayout {
    private final TextView percent;
    private final ProgressBar track;
    private final ControlCenterGlyph motion;
    private android.animation.ValueAnimator iconAnimation;

    public GlassProgress(Context context, int title, int icon) {
        super(context);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setPadding(dp(26), dp(24), dp(26), dp(24));
        setBackgroundResource(R.drawable.home_settings_panel);
        if (icon == R.drawable.ic_cc_updates) {
            motion = null;
            addView(new BrandEmblemView(context,true),new LayoutParams(dp(120),dp(120)));
        } else {
            ImageView glyph = new ImageView(context);
            motion = new ControlCenterGlyph(ControlCenterMotion.Motion.AIRPLAY);
            glyph.setImageDrawable(motion);
            glyph.setContentDescription(null);
            glyph.setBackgroundResource(R.drawable.cc_mosaic_square);
            glyph.setPadding(dp(15),dp(15),dp(15),dp(15));
            addView(glyph,new LayoutParams(dp(82),dp(82)));
        }
        TextView heading = new TextView(context);
        heading.setText(title);
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(21);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setGravity(Gravity.CENTER);
        LayoutParams header = new LayoutParams(-1,-2); header.topMargin = dp(14);
        addView(heading,header);
        percent = new TextView(context);
        percent.setText("—");
        percent.setTextColor(Color.WHITE);
        percent.setTextSize(30);
        percent.setGravity(Gravity.CENTER);
        percent.setTypeface(null,Typeface.BOLD);
        LayoutParams value = new LayoutParams(-1,-2); value.topMargin = dp(8);
        addView(percent,value);
        track = new ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal);
        track.setMax(100);
        track.setProgressDrawable(context.getDrawable(R.drawable.glass_progress_track));
        track.setIndeterminateTintList(ColorStateList.valueOf(Color.WHITE));
        track.setIndeterminate(true);
        LayoutParams bar = new LayoutParams(-1, dp(6)); bar.topMargin = dp(12);
        addView(track,bar);
        setMinimumWidth(dp(310));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (motion != null && AnimPolicy.enabled(getContext())) {
            iconAnimation = android.animation.ValueAnimator.ofFloat(0f,1f);
            iconAnimation.setDuration(AnimPolicy.duration(getContext(),950L));
            iconAnimation.setInterpolator(new android.view.animation.LinearInterpolator());
            iconAnimation.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            iconAnimation.addUpdateListener(a -> motion.phase((float)a.getAnimatedValue()));
            iconAnimation.start();
        }
    }

    @Override protected void onDetachedFromWindow() {
        if (iconAnimation != null) { iconAnimation.cancel(); iconAnimation = null; }
        if (motion != null) motion.phase(-1f);
        super.onDetachedFromWindow();
    }

    public void setPercent(int n) {
        n = Math.max(0, Math.min(100,n));
        track.setIndeterminate(false);
        track.setProgress(n);
        percent.setText(n+"%");
    }

    private int dp(int v) { return Math.round(v*getResources().getDisplayMetrics().density); }
}
