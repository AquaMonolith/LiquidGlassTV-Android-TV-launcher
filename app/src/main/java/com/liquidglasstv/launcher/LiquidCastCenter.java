package com.liquidglasstv.launcher;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Launcher-owned development screen. Unverified modes are readable statuses, never fake actions. */
final class LiquidCastCenter {
    private LiquidCastCenter() {}

    static AlertDialog create(Context context, AlertDialog.Builder builder, LiquidCastCapabilities capabilities) {
        return create(context, builder, capabilities, null);
    }

    /** Optional offline local decode diagnostic is deliberately separate from receive readiness. */
    static AlertDialog create(Context context, AlertDialog.Builder builder, LiquidCastCapabilities capabilities,
                              Runnable miracastOfflineDiagnostic) {
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int edge = dp(context, 20);
        content.setPadding(edge, dp(context, 4), edge, dp(context, 4));
        TextView intro = text(context, R.string.liquidcast_intro, 14f, 0xFFAFC1D2);
        content.addView(intro);
        final AlertDialog[] holder = new AlertDialog[1];
        // Two balanced columns on ordinary TV displays keep all four statuses and
        // both test controls visible without increasing the dialog's height.
        // Compact / large-font displays retain a readable single-column scroll.
        int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
        int screenHeight = context.getResources().getDisplayMetrics().heightPixels;
        boolean wide = screenWidth >= dp(context, 740) && screenHeight >= dp(context, 440)
                && context.getResources().getConfiguration().fontScale <= 1.15f;
        LinearLayout row = null;
        int index = 0;
        java.util.ArrayList<Button> actions = new java.util.ArrayList<>();
        for (LiquidCastCapabilities.Mode mode : LiquidCastCapabilities.Mode.values()) {
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(context, 12), dp(context, 8), dp(context, 12), dp(context, 8));
            card.setBackgroundResource(R.drawable.home_settings_row);
            if (wide) {
                if (index % 2 == 0) {
                    row = new LinearLayout(context);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams rowSlot = new LinearLayout.LayoutParams(-1, -2);
                    rowSlot.topMargin = dp(context, 8);
                    content.addView(row, rowSlot);
                }
                LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(0, -1, 1f);
                if (index % 2 != 0) slot.setMarginStart(dp(context, 8));
                row.addView(card, slot);
            } else {
                LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(-1, -2);
                slot.topMargin = dp(context, 8);
                content.addView(card, slot);
            }
            index++;
            TextView title = text(context, title(mode), 18f, 0xFFF5FAFF);
            title.setTypeface(null, Typeface.BOLD);
            card.addView(title);
            LiquidCastCapabilities.Status state = capabilities.status(mode);
            TextView status = text(context, status(mode, state), 14f,
                    state == LiquidCastCapabilities.Status.READY ? 0xFF9EEBFF : 0xFFB3C7D9);
            card.addView(status);
            if (state == LiquidCastCapabilities.Status.READY || state == LiquidCastCapabilities.Status.DEVELOPMENT_AVAILABLE) {
                Button open = new Button(context);
                open.setId(View.generateViewId());
                actions.add(open);
                int action = mode == LiquidCastCapabilities.Mode.PC_FILES ? R.string.liquidcast_pc_action : mode == LiquidCastCapabilities.Mode.LOCAL_FILES ? R.string.liquidcast_phone_action : R.string.liquidcast_open;
                open.setText(action);
                open.setAllCaps(false);
                open.setContentDescription(context.getString(title(mode)) + " · " + context.getString(action));
                card.addView(open);
                open.setOnClickListener(v -> {
                    if (capabilities.open(mode)) {
                        if (holder[0] != null) holder[0].dismiss();
                    } else {
                        open.setEnabled(false);
                        status.setText(R.string.liquidcast_failed);
                    }
                });
            }
            if (mode == LiquidCastCapabilities.Mode.MIRACAST && miracastOfflineDiagnostic != null) {
                card.addView(text(context, R.string.liquidcast_miracast_diagnostic_note, 13f, 0xFFAFC1D2));
                Button diagnostic = new Button(context);
                diagnostic.setId(View.generateViewId());
                actions.add(diagnostic);
                diagnostic.setText(R.string.liquidcast_miracast_diagnostic);
                diagnostic.setAllCaps(false);
                card.addView(diagnostic);
                diagnostic.setOnClickListener(v -> miracastOfflineDiagnostic.run());
            }
        }
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(false);
        scroll.addView(content);
        AlertDialog dialog = builder.setTitle(R.string.liquidcast_title)
                .setView(scroll).setPositiveButton(R.string.close, null).create();
        holder[0] = dialog;
        dialog.setOnShowListener(d -> {
            Window window = dialog.getWindow();
            if (wide && window != null) window.setLayout(Math.min(dp(context, 680), screenWidth - dp(context, 32)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            Button close = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (close == null || actions.isEmpty()) return;
            // On TV the reading sequence is diagnostic -> PC test -> Close.
            // Explicit vertical links also scroll the relevant button into view
            // on small displays instead of leaving focus stranded in the footer.
            for (int i = 0; i < actions.size(); i++) {
                Button action = actions.get(i);
                action.setNextFocusUpId(actions.get(Math.max(0, i - 1)).getId());
                action.setNextFocusDownId(i + 1 < actions.size() ? actions.get(i + 1).getId() : close.getId());
            }
            close.setNextFocusUpId(actions.get(actions.size() - 1).getId());
        });
        return dialog;
    }

    private static int title(LiquidCastCapabilities.Mode mode) {
        switch (mode) {
            case AIRPLAY: return R.string.liquidcast_airplay;
            case MIRACAST: return R.string.liquidcast_miracast;
            case PC_FILES: return R.string.liquidcast_pc_label;
            default: return R.string.liquidcast_files;
        }
    }

    private static int status(LiquidCastCapabilities.Mode mode, LiquidCastCapabilities.Status status) {
        switch (status) {
            case READY: return R.string.liquidcast_ready;
            case DEVELOPMENT_AVAILABLE: return mode == LiquidCastCapabilities.Mode.LOCAL_FILES ? R.string.liquidcast_phone_development : R.string.liquidcast_pc_development;
            case NO_WIFI_DIRECT: return R.string.liquidcast_miracast_unavailable;
            case NOT_INTEGRATED: return mode == LiquidCastCapabilities.Mode.PC_FILES ? R.string.liquidcast_pc_unavailable : R.string.liquidcast_files_unconnected;
            default:
                switch (mode) {
                    case AIRPLAY: return R.string.liquidcast_airplay_unverified;
                    case MIRACAST: return R.string.liquidcast_miracast_unverified;
                    case PC_FILES: return R.string.liquidcast_pc_unavailable;
                    default: return R.string.liquidcast_not_ready;
                }
        }
    }

    private static TextView text(Context context, int res, float size, int color) {
        TextView view = new TextView(context);
        view.setText(res);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
