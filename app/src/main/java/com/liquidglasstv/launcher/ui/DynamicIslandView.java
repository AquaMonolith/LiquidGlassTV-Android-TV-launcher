package com.liquidglasstv.launcher.ui;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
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
import android.widget.TextView;
import android.widget.Toast;

import com.liquidglasstv.launcher.R;
import com.liquidglasstv.launcher.system.MediaActions;
import com.liquidglasstv.launcher.system.MediaIslandListener;

/** Compact, remote-first now-playing controls with a last-launched-app fallback. */
public class DynamicIslandView extends LinearLayout implements MediaIslandListener.Callback {
    private static final String PREFS = "dynamic_island";
    private static final String KEY_LAST_APP = "last_launched_component";

    private final ImageView coverView;
    private final TextView titleView, subView;
    private final TextView previous, toggle, next, open;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SharedPreferences prefs;
    private MediaIslandListener.State mediaState;
    private ComponentName lastApp;
    private String lastLabel;
    private Drawable lastIcon;
    private String cachedMediaPackage, cachedMediaLabel;
    private Drawable cachedMediaIcon;
    private boolean alertShowing, receiverRegistered;
    private int exitFocusId = View.NO_ID;

    private final Runnable hideAlertTask = () -> {
        alertShowing = false;
        renderState();
    };

    private final BroadcastReceiver hardwareReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(action)) {
                BluetoothDevice dev = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                String name = "Bluetooth";
                if (dev != null) {
                    try {
                        if (dev.getName() != null) name = dev.getName();
                    } catch (SecurityException ignored) {}
                }
                showTemporaryAlert("Bluetooth", name, "♫");
            } else if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(action)) {
                showTemporaryAlert("USB", context.getString(R.string.app_name), "▣");
            }
        }
    };

    public DynamicIslandView(Context ctx) {
        super(ctx);
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(9), dp(6), dp(9), dp(6));
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xDC323C46, 0xD519202A});
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), 0x65FFFFFF);
        setBackground(bg);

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
        LayoutParams textParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        textParams.rightMargin = dp(7);
        addView(textCol, textParams);

        previous = button(ctx, "‹‹", R.string.di_previous);
        toggle = button(ctx, "▶", R.string.di_play);
        next = button(ctx, "››", R.string.di_next);
        open = button(ctx, "↗", R.string.di_open);
        previous.setOnClickListener(v -> {
            if (!MediaIslandListener.skipToPrevious()) MediaIslandListener.refreshNow(getContext());
        });
        toggle.setOnClickListener(v -> {
            if (!MediaIslandListener.togglePlayPause()) MediaIslandListener.refreshNow(getContext());
        });
        next.setOnClickListener(v -> {
            if (!MediaIslandListener.skipToNext()) MediaIslandListener.refreshNow(getContext());
        });
        open.setOnClickListener(v -> openCurrent());
        // Explicit focus links in MainActivity may target the island itself. Redirect to a real action.
        setOnFocusChangeListener((v, focused) -> {
            if (focused && v == this) {
                if (toggle.getVisibility() == VISIBLE) toggle.requestFocus();
                else if (open.getVisibility() == VISIBLE) open.requestFocus();
            }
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
        v.setMaxWidth(dp(145));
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
        v.setTextColor(new ColorStateList(new int[][]{
                {android.R.attr.state_focused}, new int[0]}, new int[]{0xFF17202A, Color.WHITE}));
        LayoutParams lp = new LayoutParams(dp(36), dp(36));
        lp.leftMargin = dp(4);
        addView(v, lp);
        v.setVisibility(GONE);
        return v;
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

    public void setExitFocusId(int id) {
        exitFocusId = id;
        super.setNextFocusDownId(id);
        updateFocusLinks();
    }

    private void updateFocusLinks() {
        TextView[] buttons = {previous, toggle, next, open};
        TextView last = null;
        for (TextView button : buttons) {
            if (button.getVisibility() != VISIBLE) continue;
            button.setNextFocusLeftId(last == null ? button.getId() : last.getId());
            button.setNextFocusRightId(button.getId());
            button.setNextFocusDownId(exitFocusId);
            if (last != null) last.setNextFocusRightId(button.getId());
            last = button;
        }
    }

    public void rememberLaunched(ComponentName component) {
        if (component == null || getContext().getPackageName().equals(component.getPackageName())) return;
        prefs.edit().putString(KEY_LAST_APP, component.flattenToString()).apply();
        loadLastApp();
        if (!alertShowing && mediaState == null) renderState();
    }

    public void refresh() {
        loadLastApp();
        MediaIslandListener.refreshNow(getContext());
        if (!alertShowing) renderState();
    }

    private void loadLastApp() {
        lastApp = ComponentName.unflattenFromString(prefs.getString(KEY_LAST_APP, ""));
        lastLabel = null;
        lastIcon = null;
        if (lastApp == null) return;
        try {
            PackageManager pm = getContext().getPackageManager();
            ActivityInfo info = pm.getActivityInfo(lastApp, 0);
            if (!info.enabled || !info.applicationInfo.enabled || !info.exported) throw new IllegalStateException();
            CharSequence label = info.loadLabel(pm);
            lastLabel = label == null ? lastApp.getPackageName() : label.toString();
            lastIcon = info.loadIcon(pm);
        } catch (Exception e) {
            lastApp = null;
            prefs.edit().remove(KEY_LAST_APP).apply();
        }
    }

    private void openCurrent() {
        boolean success = false;
        if (mediaState != null && !alertShowing) {
            success = MediaIslandListener.openActiveSession(getContext());
        } else if (lastApp != null && !alertShowing) {
            try {
                Intent intent = new Intent(Intent.ACTION_MAIN).setComponent(lastApp);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                getContext().startActivity(intent);
                success = true;
            } catch (Exception e) {
                prefs.edit().remove(KEY_LAST_APP).apply();
                loadLastApp();
                renderState();
            }
        }
        if (!success) Toast.makeText(getContext(), R.string.launch_error, Toast.LENGTH_SHORT).show();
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
        loadLastApp();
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

    private void controls(boolean showPrevious, boolean showToggle, boolean showNext, boolean showOpen) {
        boolean hadFocus = hasFocus();
        previous.setVisibility(showPrevious ? VISIBLE : GONE);
        toggle.setVisibility(showToggle ? VISIBLE : GONE);
        next.setVisibility(showNext ? VISIBLE : GONE);
        open.setVisibility(showOpen ? VISIBLE : GONE);
        if (hadFocus && !hasFocus() && showOpen) open.requestFocus();
        updateFocusLinks();
    }

    public void showTemporaryAlert(String title, String subtitle, String badge) {
        // Never displace controls while the user is operating the media island.
        if (hasFocus()) return;
        alertShowing = true;
        handler.removeCallbacks(hideAlertTask);
        coverView.setVisibility(GONE);
        titleView.setText(title + "  " + badge);
        subView.setText(subtitle);
        controls(false, false, false, false);
        expand();
        handler.postDelayed(hideAlertTask, 4000L);
    }

    @Override public void onMediaStateChanged(final MediaIslandListener.State state) {
        mediaState = state;
        if (!alertShowing) renderState();
    }

    private void renderState() {
        if (mediaState != null) {
            loadMediaApp(mediaState.packageName);
            titleView.setText(mediaState.title.isEmpty() ? cachedMediaLabel : mediaState.title);
            subView.setText(mediaState.artist.isEmpty() ? cachedMediaLabel : mediaState.artist);
            if (mediaState.artwork != null) {
                coverView.setImageBitmap(mediaState.artwork);
            } else {
                coverView.setImageDrawable(cachedMediaIcon);
            }
            coverView.setVisibility(coverView.getDrawable() == null ? GONE : VISIBLE);
            toggle.setText(mediaState.playing ? "Ⅱ" : "▶");
            toggle.setContentDescription(getContext().getString(mediaState.playing ? R.string.di_pause : R.string.di_play));
            controls(MediaActions.supports(mediaState.actions, PlaybackState.ACTION_SKIP_TO_PREVIOUS),
                    MediaActions.canToggle(mediaState.actions, mediaState.playing),
                    MediaActions.supports(mediaState.actions, PlaybackState.ACTION_SKIP_TO_NEXT), true);
            setFocusable(true);
            expand();
        } else if (lastApp != null && lastLabel != null) {
            titleView.setText(lastLabel);
            subView.setText(R.string.di_resume_app);
            coverView.setImageDrawable(lastIcon);
            coverView.setVisibility(lastIcon == null ? GONE : VISIBLE);
            controls(false, false, false, true);
            setFocusable(true);
            expand();
        } else {
            coverView.setImageDrawable(null);
            controls(false, false, false, false);
            setFocusable(false);
            collapse();
        }
    }

    private void expand() {
        animate().cancel();
        if (getVisibility() == VISIBLE) {
            setAlpha(1f);
            return;
        }
        setAlpha(0f);
        setVisibility(VISIBLE);
        animate().alpha(1f).setDuration(AnimPolicy.duration(getContext(), 180L))
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void collapse() {
        animate().cancel();
        setVisibility(GONE);
        setAlpha(1f);
    }
}
