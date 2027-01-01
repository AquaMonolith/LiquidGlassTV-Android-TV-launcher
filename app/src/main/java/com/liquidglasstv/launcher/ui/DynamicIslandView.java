package com.liquidglasstv.launcher.ui;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.hardware.usb.UsbManager;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.liquidglasstv.launcher.R;
import com.liquidglasstv.launcher.system.MediaActions;
import com.liquidglasstv.launcher.system.MediaIslandListener;
import com.liquidglasstv.launcher.system.MediaTimeline;

/** Compact, remote-first controls for Android media sessions only. */
public class DynamicIslandView extends LinearLayout implements MediaIslandListener.Callback {

    private final ImageView coverView;
    private final TextView titleView, subView, timeView;
    private final ProgressBar progressView;
    private boolean tickerEnabled = true;
    private String renderedKey = "";
    private final TextView previous, toggle, next;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaIslandListener.State mediaState;
    private String cachedMediaPackage, cachedMediaLabel;
    private Drawable cachedMediaIcon;
    private boolean alertShowing, receiverRegistered;
    private int exitFocusId = View.NO_ID;
    private int upperFocusId = View.NO_ID;
    private Runnable visibilityChanged;
    public void setVisibilityChanged(Runnable callback) { visibilityChanged = callback; }
    public boolean hasMediaControls() { return mediaState != null && !alertShowing && getVisibility() == VISIBLE; }
    /** Every entry from the home screen targets the complete capsule. */
    public boolean focusAction() {
        if (!hasMediaControls()) return false;
        resetControlTraversal();
        return requestFocus();
    }

    public void resetControlTraversal() {
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
    }

    /** Back and Left from the first control return to the capsule, not the dock. */
    public boolean exitControlsIfFocused() {
        return hasMediaControls() && hasFocus() && !isFocused() && focusAction();
    }

    private int visibleId(TextView button) {
        return button.getVisibility() == VISIBLE ? button.getId() : View.NO_ID;
    }

    private void activateCard() {
        if (!hasMediaControls()) return;
        int target = HomeFocusRouting.islandControlEntry(visibleId(toggle), visibleId(previous), visibleId(next));
        if (target == View.NO_ID) {
            openCurrent();
            return;
        }
        setDescendantFocusability(FOCUS_BEFORE_DESCENDANTS);
        View control = findViewById(target);
        if (control == null || !control.requestFocus()) focusAction();
    }

    private final Runnable progressTick = new Runnable() {
        @Override public void run() {
            if (!tickerEnabled || mediaState == null || alertShowing || getVisibility() != VISIBLE) return;
            updateTimeline();
            if (mediaState.playing && !mediaState.history && mediaState.positionNow() >= 0) handler.postDelayed(this, 1000L);
        }
    };

    private final Runnable hideAlertTask = () -> {
        alertShowing = false;
        renderState();
    };

    private final BroadcastReceiver hardwareReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(action)) {
                // Use a name only if the broadcaster already supplied it. Querying the
                // connected device would require additional Bluetooth permissions.
                String name = intent.getStringExtra(BluetoothDevice.EXTRA_NAME);
                showTemporaryAlert("Bluetooth", name == null || name.trim().isEmpty() ? "Bluetooth" : name, "♫");
            } else if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(action)) {
                showTemporaryAlert("USB", context.getString(R.string.app_name), "▣");
            }
        }
    };

    public DynamicIslandView(Context ctx) {
        super(ctx);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(9), dp(6), dp(9), dp(6));
        resetControlTraversal();
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
        StateListDrawable cardBackground = new StateListDrawable();
        cardBackground.addState(new int[]{android.R.attr.state_focused}, cardShape(true));
        cardBackground.addState(new int[0], cardShape(false));
        setBackground(cardBackground);
        setOnClickListener(v -> activateCard());

        coverView = new ImageView(ctx);
        coverView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LayoutParams clp = new LayoutParams(dp(32), dp(32));
        clp.rightMargin = dp(8);
        addView(coverView, clp);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(VERTICAL);
        titleView = label(ctx, 14f, 0xFFFFFFFF, true);
        subView = label(ctx, 12f, 0xD7FFFFFF, false);
        textCol.addView(titleView);
        textCol.addView(subView);
        progressView = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
        progressView.setIndeterminate(false);
        progressView.setMax(1000);
        progressView.setProgressTintList(ColorStateList.valueOf(0xFFBBE1FF));
        progressView.setProgressBackgroundTintList(ColorStateList.valueOf(0x46FFFFFF));
        LayoutParams progressParams = new LayoutParams(dp(166), dp(4));
        progressParams.topMargin = dp(4);
        textCol.addView(progressView, progressParams);
        timeView = label(ctx, 10.5f, 0xCFFFFFFF, false);
        textCol.addView(timeView);
        progressView.setVisibility(GONE);
        timeView.setVisibility(GONE);
        LayoutParams textParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        textParams.rightMargin = dp(7);
        addView(textCol, textParams);

        previous = button(ctx, "‹‹", R.string.di_previous);
        toggle = button(ctx, "▶", R.string.di_play);
        next = button(ctx, "››", R.string.di_next);
        previous.setOnClickListener(v -> {
            if (!MediaIslandListener.skipToPrevious()) MediaIslandListener.refreshNow(getContext());
        });
        toggle.setOnClickListener(v -> {
            if (!MediaIslandListener.togglePlayPause()) MediaIslandListener.refreshNow(getContext());
        });
        next.setOnClickListener(v -> {
            if (!MediaIslandListener.skipToNext()) MediaIslandListener.refreshNow(getContext());
        });
        setVisibility(GONE);
    }

    private TextView label(Context ctx, float size, int color, boolean bold) {
        TextView v = new TextView(ctx);
        v.setTextColor(color);
        v.setTextSize(size);
        if (bold) v.setTypeface(null, Typeface.BOLD);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setMaxWidth(dp(180));
        return v;
    }

    private TextView button(Context ctx, String glyph, int description) {
        TextView v = new TextView(ctx);
        v.setId(View.generateViewId());
        v.setText(glyph);
        v.setTextSize(17f);
        v.setGravity(Gravity.CENTER);
        v.setTypeface(null, Typeface.BOLD);
        v.setContentDescription(ctx.getString(description));
        v.setFocusable(true);
        v.setClickable(true);
        v.setDefaultFocusHighlightEnabled(false);
        StateListDrawable backgrounds = new StateListDrawable();
        backgrounds.addState(new int[]{android.R.attr.state_focused}, buttonShape(0xF9EDF4FC, 0xFFFFFFFF));
        backgrounds.addState(new int[0], buttonShape(0x25FFFFFF, 0x33FFFFFF));
        v.setBackground(backgrounds);
        v.setOnFocusChangeListener((view, focus) -> {
            view.animate().cancel();
            view.animate().scaleX(focus ? 1.10f : 1f).scaleY(focus ? 1.10f : 1f)
                    .setDuration(AnimPolicy.duration(getContext(), 140L)).start();
        });
        v.setTextColor(new ColorStateList(new int[][]{
                {android.R.attr.state_focused}, new int[0]}, new int[]{0xFF17202A, Color.WHITE}));
        LayoutParams lp = new LayoutParams(dp(36), dp(36));
        lp.leftMargin = dp(4);
        addView(v, lp);
        v.setVisibility(GONE);
        return v;
    }

    private GradientDrawable cardShape(boolean focused) {
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                focused ? new int[]{0xF04D5C6B, 0xE42A3846}
                        : new int[]{0xDC323C46, 0xD519202A});
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(focused ? 2 : 1), focused ? Color.WHITE : 0x65FFFFFF);
        return bg;
    }

    private GradientDrawable buttonShape(int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(13));
        d.setColor(fill);
        d.setStroke(dp(1), stroke);
        return d;
    }

    private int dp(float amount) {
        return Math.round(amount * getResources().getDisplayMetrics().density);
    }

    public void setHomeFocusLinks(int upperId, int dockId) {
        upperFocusId = upperId;
        exitFocusId = dockId;
        super.setNextFocusUpId(upperId);
        super.setNextFocusRightId(upperId);
        super.setNextFocusDownId(dockId);
        super.setNextFocusLeftId(getId());
        updateFocusLinks();
    }

    public boolean isRightmostAction(View focused) {
        if (focused == this) return true;
        for (TextView button : new TextView[]{next, toggle, previous}) {
            if (button.getVisibility() == VISIBLE) return focused == button;
        }
        return false;
    }

    public boolean isLeftmostControl(View focused) {
        for (TextView button : new TextView[]{previous, toggle, next}) {
            if (button.getVisibility() == VISIBLE) return focused == button;
        }
        return false;
    }

    private void updateFocusLinks() {
        TextView[] buttons = {previous, toggle, next};
        TextView last = null;
        for (TextView button : buttons) {
            if (button.getVisibility() != VISIBLE) continue;
            int id = button.getId();
            button.setNextFocusLeftId(HomeFocusRouting.islandLeft(last == null ? View.NO_ID : last.getId(), getId()));
            button.setNextFocusUpId(HomeFocusRouting.first(upperFocusId, id));
            button.setNextFocusRightId(HomeFocusRouting.islandRight(View.NO_ID, upperFocusId, id));
            button.setNextFocusDownId(HomeFocusRouting.first(exitFocusId, id));
            if (last != null) last.setNextFocusRightId(
                    HomeFocusRouting.islandRight(id, upperFocusId, last.getId()));
            last = button;
        }
    }

    public void refresh() {
        tickerEnabled = true;
        MediaIslandListener.refreshNow(getContext());
        if (!alertShowing) renderState();
    }

    public void pauseTicker() {
        tickerEnabled = false;
        handler.removeCallbacks(progressTick);
    }

    private void updateTimeline() {
        handler.removeCallbacks(progressTick);
        MediaIslandListener.State state = mediaState;
        long pos = state == null ? -1 : state.positionNow();
        int progress = state == null ? -1 : MediaTimeline.progress(pos, state.duration);
        boolean showProgress = !alertShowing && progress >= 0;
        boolean showTime = !alertShowing && pos >= 0;
        progressView.setVisibility(showProgress ? VISIBLE : GONE);
        timeView.setVisibility(showTime ? VISIBLE : GONE);
        if (showProgress) progressView.setProgress(progress);
        if (showTime) timeView.setText(showProgress
                ? getContext().getString(R.string.di_progress_time, formatTime(pos), formatTime(state.duration))
                : getContext().getString(R.string.di_elapsed_time, formatTime(pos)));
    }

    private String formatTime(long ms) {
        long seconds = Math.max(0, ms / 1000L);
        if (seconds >= 3600L)
            return String.format(java.util.Locale.ROOT, "%d:%02d:%02d",
                    seconds / 3600L, (seconds / 60L) % 60L, seconds % 60L);
        return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60L, seconds % 60L);
    }

    private void startTimeline() {
        handler.removeCallbacks(progressTick);
        updateTimeline();
        if (tickerEnabled && mediaState != null && mediaState.playing && !mediaState.history && !alertShowing
                && mediaState.positionNow() >= 0)
            handler.postDelayed(progressTick, 1000L);
    }

    private void openCurrent() {
        if (mediaState == null || alertShowing || !MediaIslandListener.openActiveSession(getContext())) {
            GlassToast.makeText(getContext(), R.string.launch_error, Toast.LENGTH_SHORT).show();
        }
    }

    private void loadMediaApp(String pkg) {
        if (pkg.equals(cachedMediaPackage)) return;
        cachedMediaPackage = pkg;
        cachedMediaLabel = pkg;
        cachedMediaIcon = null;
        try {
            PackageManager pm = getContext().getPackageManager();
            cachedMediaLabel = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
            cachedMediaIcon = pm.getApplicationIcon(pkg);
        } catch (Exception ignored) {}
    }

    public void attach() {
        MediaIslandListener.setCallback(this);
        MediaIslandListener.refreshNow(getContext());
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter();
            filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
            filter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED);
            try {
                if (Build.VERSION.SDK_INT >= 33) {
                    getContext().registerReceiver(hardwareReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    getContext().registerReceiver(hardwareReceiver, filter);
                }
                receiverRegistered = true;
            } catch (Exception ignored) {}
        }
    }

    public void detach() {
        MediaIslandListener.clearCallback(this);
        handler.removeCallbacksAndMessages(null);
        animate().cancel();
        if (receiverRegistered) {
            try { getContext().unregisterReceiver(hardwareReceiver); } catch (Exception ignored) {}
            receiverRegistered = false;
        }
    }

    private void controls(boolean showPrevious, boolean showToggle, boolean showNext) {
        // If a player drops the action that currently owns focus, restore the card
        // before hiding that action. Never leave a remote focus on an invisible view.
        if (hasFocus() && ((previous.isFocused() && !showPrevious)
                || (toggle.isFocused() && !showToggle) || (next.isFocused() && !showNext))) {
            focusAction();
        }
        previous.setVisibility(showPrevious ? VISIBLE : GONE);
        toggle.setVisibility(showToggle ? VISIBLE : GONE);
        next.setVisibility(showNext ? VISIBLE : GONE);
        updateFocusLinks();
    }

    public void showTemporaryAlert(String title, String subtitle, String badge) {
        // Never displace controls while the user is operating the media island.
        if (hasFocus()) return;
        alertShowing = true;
        handler.removeCallbacks(hideAlertTask);
        handler.removeCallbacks(progressTick);
        progressView.setVisibility(GONE);
        timeView.setVisibility(GONE);
        coverView.setVisibility(GONE);
        titleView.setText(VisibleText.normalize(title + "  " + badge));
        subView.setText(VisibleText.normalize(subtitle));
        controls(false, false, false);
        setFocusable(false);
        setClickable(false);
        resetControlTraversal();
        expand();
        if (visibilityChanged != null) visibilityChanged.run();
        handler.postDelayed(hideAlertTask, 4000L);
    }

    @Override public void onMediaStateChanged(final MediaIslandListener.State state) {
        mediaState = state;
        if (!alertShowing) renderState();
        if (com.liquidglasstv.launcher.BuildConfig.DEBUG)
            android.util.Log.d("IslandSmoke", "view: state=" + (state != null) + " alert=" + alertShowing
                    + " visibility=" + getVisibility() + " shown=" + isShown()
                    + " width=" + getWidth() + " height=" + getHeight());
        if (visibilityChanged != null) visibilityChanged.run();
    }

    private void renderState() {
        if (mediaState != null) {
            loadMediaApp(mediaState.packageName);
            String title = mediaState.title.isEmpty() ? cachedMediaLabel : mediaState.title;
            String artist = mediaState.artist.isEmpty() ? cachedMediaLabel : mediaState.artist;
            String key = mediaState.packageName + "\n" + mediaState.mediaId + "\n" + title + "\n" + mediaState.history;
            boolean changed = !key.equals(renderedKey);
            renderedKey = key;
            titleView.setText(VisibleText.normalize(title));
            if (mediaState.appOnly) {
                subView.setText(R.string.di_app_opened);
            } else if (mediaState.history) {
                subView.setText(VisibleText.normalize(getContext().getString(R.string.di_history_item, cachedMediaLabel)));
            } else if (mediaState.buffering) {
                subView.setText(VisibleText.normalize(getContext().getString(R.string.di_buffering, artist)));
            } else subView.setText(VisibleText.normalize(artist));
            if (changed && getVisibility() == VISIBLE && tickerEnabled && AnimPolicy.enabled(getContext())) {
                titleView.animate().cancel();
                titleView.setAlpha(.72f);
                titleView.animate().alpha(1f).setDuration(AnimPolicy.duration(getContext(), 180L)).start();
            }
            if (mediaState.artwork != null) {
                coverView.setImageBitmap(mediaState.artwork);
            } else {
                coverView.setImageDrawable(cachedMediaIcon);
            }
            coverView.setVisibility(coverView.getDrawable() == null ? GONE : VISIBLE);
            toggle.setText(mediaState.playing ? "Ⅱ" : "▶");
            toggle.setContentDescription(getContext().getString(mediaState.playing ? R.string.di_pause : R.string.di_play));
            controls(!mediaState.history && MediaActions.supports(mediaState.actions, PlaybackState.ACTION_SKIP_TO_PREVIOUS),
                    !mediaState.history && MediaActions.canToggle(mediaState.actions, mediaState.playing),
                    !mediaState.history && MediaActions.supports(mediaState.actions, PlaybackState.ACTION_SKIP_TO_NEXT));
            setFocusable(true);
            setClickable(true);
            expand();
            startTimeline();
        } else {
            if (hasFocus()) {
                View exit = getRootView().findViewById(exitFocusId);
                if (exit != null) exit.requestFocus();
            }
            coverView.setImageDrawable(null);
            renderedKey = "";
            handler.removeCallbacks(progressTick);
            progressView.setVisibility(GONE);
            timeView.setVisibility(GONE);
            controls(false, false, false);
            setFocusable(false);
            setClickable(false);
            resetControlTraversal();
            collapse();
        }
    }

    private void expand() {
        animate().cancel();
        if (getVisibility() == VISIBLE) {
            setAlpha(1f); setScaleX(1f); setScaleY(1f);
            return;
        }
        setAlpha(0f);
        setVisibility(VISIBLE);
        if (visibilityChanged != null) visibilityChanged.run();
        setScaleX(.94f); setScaleY(.94f);
        animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(AnimPolicy.duration(getContext(), 180L))
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void collapse() {
        animate().cancel();
        boolean wasVisible = getVisibility() == VISIBLE;
        setVisibility(GONE);
        setAlpha(1f); setScaleX(1f); setScaleY(1f);
        if (wasVisible && visibilityChanged != null) visibilityChanged.run();
    }
}
