package com.liquidglasstv.launcher.ui;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liquidglasstv.launcher.GlassEdgeDrawable;
import com.liquidglasstv.launcher.R;
import com.liquidglasstv.launcher.system.MediaIslandListener;

public class DynamicIslandView extends LinearLayout implements MediaIslandListener.Callback {

    private final ImageView coverView;
    private final TextView titleView;
    private final TextView subView;
    private final TextView actionIcon;
    private final GlassEdgeDrawable edge;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean mediaActive = false;
    private boolean alertShowing = false;
    private boolean receiverRegistered = false;

    private final Runnable hideAlertTask = new Runnable() {
        @Override public void run() {
            alertShowing = false;
            if (!mediaActive) {
                collapse();
            } else {
                MediaIslandListener.refreshNow(getContext());
            }
        }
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
                    } catch (SecurityException ignored) {
                    }
                }
                showTemporaryAlert("Bluetooth", name, "♫");
            } else if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(action)) {
                showTemporaryAlert("USB", context.getString(R.string.app_name), "▣");
            }
        }
    };

    public DynamicIslandView(Context ctx) {
        super(ctx);
        float d = ctx.getResources().getDisplayMetrics().density;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(Math.round(12 * d), Math.round(7 * d), Math.round(16 * d), Math.round(7 * d));
        setFocusable(true);
        setClickable(true);
        setDefaultFocusHighlightEnabled(false);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xB8141820);
        bg.setCornerRadius(d * 23f);
        setBackground(bg);
        edge = new GlassEdgeDrawable(d, 2, 100, true);
        edge.setAlpha(0);
        setForeground(edge);

        coverView = new ImageView(ctx);
        coverView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Math.round(32 * d), Math.round(32 * d));
        clp.rightMargin = Math.round(10 * d);
        addView(coverView, clp);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        titleView = new TextView(ctx);
        titleView.setTextColor(0xFFFFFFFF);
        titleView.setTextSize(13f);
        titleView.setTypeface(null, Typeface.BOLD);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setMaxWidth(Math.round(190 * d));

        subView = new TextView(ctx);
        subView.setTextColor(0xB3FFFFFF);
        subView.setTextSize(11f);
        subView.setSingleLine(true);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        subView.setMaxWidth(Math.round(190 * d));

        textCol.addView(titleView);
        textCol.addView(subView);
        addView(textCol);

        actionIcon = new TextView(ctx);
        actionIcon.setTextColor(0xFFFFFFFF);
        actionIcon.setTextSize(14f);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        alp.leftMargin = Math.round(10 * d);
        addView(actionIcon, alp);

        setVisibility(View.GONE);
        setScaleX(0.85f);
        setScaleY(0.85f);
        setAlpha(0f);

        FocusScale.bind(this, this, new FocusScale.ScaleSource() {
            @Override public float focusedScale() { return 1.06f; }
        }, 0f, 0f, 160L, 140L, new OvershootInterpolator(1.4f), null, false,
                new FocusScale.ExtraListener() {
                    @Override public void onFocus(View v, boolean hasFocus) {
                        edge.setAlpha(hasFocus ? 255 : 0);
                        if (hasFocus && AnimPolicy.enabled(getContext())) {
                            edge.triggerSweep();
                        }
                    }
                });

        setOnClickListener(new OnClickListener() {
            @Override public void onClick(View v) {
                if (mediaActive) MediaIslandListener.togglePlayPause();
            }
        });
        setOnLongClickListener(new OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (mediaActive) {
                    MediaIslandListener.skipToNext();
                    return true;
                }
                return false;
            }
        });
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
            } catch (Exception ignored) {
            }
        }
    }

    public void detach() {
        MediaIslandListener.setCallback(null);
        handler.removeCallbacksAndMessages(null);
        if (receiverRegistered) {
            try {
                getContext().unregisterReceiver(hardwareReceiver);
            } catch (Exception ignored) {
            }
            receiverRegistered = false;
        }
    }

    public void showTemporaryAlert(String title, String subtitle, String badge) {
        alertShowing = true;
        handler.removeCallbacks(hideAlertTask);
        coverView.setVisibility(View.GONE);
        titleView.setText(title);
        subView.setText(subtitle);
        actionIcon.setText(badge);
        expand();
        handler.postDelayed(hideAlertTask, 4000L);
    }

    @Override
    public void onMediaStateChanged(final boolean active, final boolean playing,
                                    final String title, final String artist, final Bitmap art) {
        handler.post(new Runnable() {
            @Override public void run() {
                mediaActive = active;
                if (alertShowing) return;
                if (!active) {
                    collapse();
                    return;
                }
                if (art != null) {
                    coverView.setVisibility(View.VISIBLE);
                    coverView.setImageBitmap(art);
                } else {
                    coverView.setVisibility(View.GONE);
                }
                titleView.setText(title);
                subView.setText(artist);
                actionIcon.setText(playing ? "❚❚" : "▶");
                expand();
            }
        });
    }

    private void expand() {
        if (getVisibility() == View.VISIBLE && getAlpha() > 0.95f) return;
        setVisibility(View.VISIBLE);
        animate().cancel();
        long dur = AnimPolicy.duration(getContext(), 260L);
        animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(dur)
                .setInterpolator(new OvershootInterpolator(1.3f)).start();
    }

    private void collapse() {
        if (getVisibility() != View.VISIBLE) return;
        animate().cancel();
        long dur = AnimPolicy.duration(getContext(), 200L);
        animate().alpha(0f).scaleX(0.85f).scaleY(0.85f).setDuration(dur)
                .withEndAction(new Runnable() {
                    @Override public void run() {
                        setVisibility(View.GONE);
                    }
                }).start();
    }
}
