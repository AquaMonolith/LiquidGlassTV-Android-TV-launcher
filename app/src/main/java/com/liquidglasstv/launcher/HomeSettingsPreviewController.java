package com.liquidglasstv.launcher;

import static com.liquidglasstv.launcher.HomeVisualSettings.*;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liquidglasstv.launcher.ui.DockMenuConfirm;
import com.liquidglasstv.launcher.ui.VisibleText;
import com.liquidglasstv.launcher.ui.VisualPreviewDraft;

/** Owns the live visual edit session, its temporary values, hint, remote input and focus restoration. */
final class HomeSettingsPreviewController {
    interface Host {
        boolean isResumed();
        boolean isCurrentDialog(AlertDialog dialog);
        void cancelInlineEdit();
        void resumeEffects();
        void pauseEffects();
        int contentWidthPx();
        Drawable glassSurface(int radius, int opacity);
        boolean captureBeforeChange();
        void applyAppearance(String key);
        void dismissDialogs();
        LinearLayout restoreSection(int section, AlertDialog dialog);
        void scheduleAmbient();
    }

    private final Activity activity;
    private final Host host;

    HomeSettingsPreviewController(Activity activity, Host host) {
        this.activity = activity;
        this.host = host;
    }

    boolean active() { return homePreview != null; }

    boolean belongsTo(AlertDialog dialog) {
        return homePreview != null && homePreview.dialog == dialog;
    }

    private int dpToPx(int dp) {
        return Math.round(dp * activity.getResources().getDisplayMetrics().density);
    }

    private static final class HomePreview {
        final VisualPreviewDraft draft;
        final AlertDialog dialog;
        final int section, rowIndex;
        final String name;
        final java.util.function.IntFunction<String> format;
        final java.util.function.IntConsumer commit;
        final DockMenuConfirm confirm = new DockMenuConfirm();
        final boolean vertical;
        LinearLayout hint;
        TextView value;
        boolean backDown;
        HomePreview(VisualPreviewDraft draft, AlertDialog dialog, int section, int rowIndex,
                    String name, java.util.function.IntFunction<String> format,
                    java.util.function.IntConsumer commit) {
            this.draft = draft;
            this.dialog = dialog;
            this.section = section;
            this.rowIndex = rowIndex;
            this.name = name;
            this.format = format;
            this.commit = commit;
            this.vertical = isVerticalPosition(draft.key());
        }
    }

    private HomePreview homePreview;

    /** Read actual home appearance without ever writing draft values to SharedPreferences. */
    int visualInt(SharedPreferences prefs, String key, int fallback) {
        HomePreview preview = homePreview;
        if (preview == null) return prefs.getInt(key, fallback);
        VisualPreviewDraft draft = preview.draft;
        if (usesDefault(draft, key)) {
            return fallback;
        }
        return (Integer) draft.resolve(key, prefs.getInt(key, fallback));
    }

    boolean visualBoolean(SharedPreferences prefs, String key, boolean fallback) {
        return homePreview == null ? prefs.getBoolean(key, fallback)
                : (Boolean) homePreview.draft.resolve(key, prefs.getBoolean(key, fallback));
    }

    String visualString(SharedPreferences prefs, String key, String fallback) {
        return homePreview == null ? prefs.getString(key, fallback)
                : (String) homePreview.draft.resolve(key, prefs.getString(key, fallback));
    }

    private String previewName(String key, String name) {
        if (KEY_CLOCK_X.equals(key) || KEY_CLOCK_Y.equals(key)) return activity.getString(R.string.lgt_076) + " — " + name;
        if (KEY_WEATHER_X.equals(key) || KEY_WEATHER_Y_PERCENT.equals(key)) return activity.getString(R.string.lgt_040) + " — " + name;
        if (KEY_DOCK_X.equals(key) || KEY_DOCK_Y.equals(key)) return activity.getString(R.string.lgt_041) + " — " + name;
        return name;
    }

    void begin(View rootView, LinearLayout favoritesContainer, AlertDialog dialog,
               LinearLayout settingsContent, int section, View row, String name,
               String key, int selection,
               java.util.function.IntUnaryOperator previous, java.util.function.IntUnaryOperator next,
               java.util.function.IntFunction<String> format, java.util.function.IntFunction<Object> value,
               java.util.function.IntConsumer commit, boolean previewReset) {
        if (homePreview != null || dialog == null || !dialog.isShowing() || !host.isResumed()
                || !(rootView instanceof FrameLayout)) return;
        host.cancelInlineEdit();
        int rowIndex = settingsContent == null ? -1
                : settingsContent.getFocusables(View.FOCUS_FORWARD).indexOf(row);
        VisualPreviewDraft draft = new VisualPreviewDraft(key, selection, previous, next, value);
        if (previewReset) draft.move(1);
        HomePreview session = new HomePreview(draft, dialog, section, rowIndex,
                previewName(key, name), format, commit);
        homePreview = session;
        // Keeping the existing dialog instance preserves section, scroll and navigation state.
        // hide() removes its entire window content including dimming, without dismissing it.
        dialog.hide();
        host.resumeEffects();

        LinearLayout hint = new LinearLayout(activity);
        hint.setOrientation(LinearLayout.VERTICAL);
        hint.setGravity(Gravity.CENTER_HORIZONTAL);
        hint.setPadding(dpToPx(18), dpToPx(10), dpToPx(18), dpToPx(9));
        hint.setBackground(host.glassSurface(18, 92));
        hint.setFocusable(false);
        hint.setClickable(false);
        hint.setElevation(dpToPx(64));
        TextView valueText = new TextView(activity);
        valueText.setGravity(Gravity.CENTER);
        valueText.setTextSize(17);
        valueText.setTextColor(0xFFF9FCFF);
        valueText.setTypeface(null, Typeface.BOLD);
        valueText.setMaxWidth(Math.min(dpToPx(560), Math.max(dpToPx(150), host.contentWidthPx() - dpToPx(40))));
        hint.addView(valueText, new LinearLayout.LayoutParams(-2, -2));
        TextView controls = new TextView(activity);
        controls.setGravity(Gravity.CENTER);
        controls.setTextColor(0xFFD8E6F3);
        controls.setTextSize(12);
        controls.setMaxWidth(valueText.getMaxWidth());
        controls.setPadding(0, dpToPx(4), 0, 0);
        controls.setText(session.vertical ? R.string.home_preview_controls_vertical : R.string.home_preview_controls);
        hint.addView(controls, new LinearLayout.LayoutParams(-2, -2));
        session.hint = hint;
        session.value = valueText;
        int gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        // Clock/weather often occupy the upper area; keep their hint away from it.
        if (KEY_CLOCK_X.equals(key) || KEY_CLOCK_Y.equals(key) || KEY_CLOCK_SIZE.equals(key)
                || KEY_CLOCK_STYLE.equals(key) || KEY_CLOCK_WEIGHT.equals(key) || KEY_CLOCK_24.equals(key)
                || KEY_WEATHER_X.equals(key) || KEY_WEATHER_Y_PERCENT.equals(key)
                || KEY_WEATHER_SIZE.equals(key) || KEY_WEATHER_STYLE.equals(key)) {
            gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, gravity);
        lp.setMargins(dpToPx(12), dpToPx(20), dpToPx(12), dpToPx(20));
        ((FrameLayout) rootView).addView(hint, lp);
        redrawHomePreview(session);
        if (KEY_DOCK_LABELS.equals(key) && favoritesContainer != null) {
            // The label is intentionally focus-only; make one dock app focused in this preview.
            rootView.post(() -> {
                if (homePreview == session && favoritesContainer.getChildCount() > 0
                        && !favoritesContainer.hasFocus()) favoritesContainer.getChildAt(0).requestFocus();
            });
        }
    }

    private void redrawHomePreview(HomePreview session) {
        if (homePreview != session) return;
        host.applyAppearance(session.draft.key());
        session.value.setText(VisibleText.normalize(session.name + " — " + session.format.apply(session.draft.selection())));
    }

    boolean handleKey(KeyEvent event) {
        HomePreview session = homePreview;
        if (session == null) return false;
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_POWER || code == KeyEvent.KEYCODE_TV_POWER
                || code == KeyEvent.KEYCODE_SLEEP || code == KeyEvent.KEYCODE_WAKEUP
                || code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN
                || code == KeyEvent.KEYCODE_VOLUME_MUTE) return false;
        if (code == KeyEvent.KEYCODE_HOME) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) host.dismissDialogs();
            return true;
        }
        if (code == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) session.backDown = true;
            else if (event.getAction() == KeyEvent.ACTION_UP && session.backDown && !event.isCanceled())
                finish(false, true);
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) session.confirm.down(event.getDownTime(), event.getRepeatCount());
            else if (event.getAction() == KeyEvent.ACTION_UP
                    && session.confirm.up(event.getDownTime(), event.isCanceled())) finish(true, true);
            return true;
        }
        int direction = directionFor(code, session.vertical);
        if (event.getAction() == KeyEvent.ACTION_DOWN && direction != 0 && session.draft.move(direction))
            redrawHomePreview(session);
        // No TV app/action can be launched by a stray key while an edit is active.
        return true;
    }

    static int directionFor(int code, boolean vertical) {
        return code == KeyEvent.KEYCODE_DPAD_LEFT || (vertical && code == KeyEvent.KEYCODE_DPAD_UP) ? -1
                : code == KeyEvent.KEYCODE_DPAD_RIGHT || (vertical && code == KeyEvent.KEYCODE_DPAD_DOWN) ? 1 : 0;
    }

    void finish(boolean apply, boolean returnToSettings) {
        HomePreview session = homePreview;
        if (session == null) return;
        Integer changed = session.draft.finish(apply);
        // Clear the overlay before committing: rendering now reads saved values.
        homePreview = null;
        if (session.hint != null && session.hint.getParent() instanceof ViewGroup)
            ((ViewGroup) session.hint.getParent()).removeView(session.hint);
        if (changed != null && host.captureBeforeChange()) session.commit.accept(changed);
        if (!activity.isDestroyed()) host.applyAppearance(session.draft.key());

        if (!returnToSettings || !host.isResumed() || activity.isFinishing() || activity.isDestroyed()
                || !host.isCurrentDialog(session.dialog)) {
            // A hidden Dialog may report !isShowing(); explicitly dismiss it on Home/pause.
            session.dialog.dismiss();
            return;
        }
        session.dialog.show();
        host.pauseEffects();
        LinearLayout content = host.restoreSection(session.section, session.dialog);
        if (content != null) {
            java.util.ArrayList<View> rows = content.getFocusables(View.FOCUS_FORWARD);
            if (session.rowIndex >= 0 && !rows.isEmpty()) {
                View target = rows.get(Math.min(session.rowIndex, rows.size() - 1));
                target.requestFocus();
                target.post(() -> {
                    if (homePreview == null && host.isCurrentDialog(session.dialog) && session.dialog.isShowing())
                        target.requestFocus();
                });
            }
        }
        host.scheduleAmbient();
    }
}
