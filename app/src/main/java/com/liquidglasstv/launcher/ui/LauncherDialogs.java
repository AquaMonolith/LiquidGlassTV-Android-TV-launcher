package com.liquidglasstv.launcher.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.view.KeyEvent;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/** Activity-owned registry for ordinary and nested launcher dialogs.
 * Back is handled by each dialog normally; Home closes the entire stack. */
public final class LauncherDialogs {
    private final List<WeakReference<AlertDialog>> dialogs = new ArrayList<>();
    private final Runnable home;
    public LauncherDialogs(Runnable home) {
        this.home = home;
    }

    public AlertDialog.Builder builder(Context context) {
        return new AlertDialog.Builder(context) {
            @Override public AlertDialog create() {
                AlertDialog dialog = super.create();
                dialogs.removeIf(ref -> {
                    AlertDialog old = ref.get();
                    return old == null || !old.isShowing();
                });
                dialogs.add(new WeakReference<>(dialog));
                dialog.setOnKeyListener((d, key, event) -> {
                    if (key != KeyEvent.KEYCODE_HOME) return false;
                    if (event.getAction() == KeyEvent.ACTION_DOWN) home.run();
                    return true;
                });
                return dialog;
            }

            @Override public AlertDialog show() {
                AlertDialog dialog = create();
                dialog.show();
                return dialog;
            }
        };
    }

    public void dismissAll() {
        List<WeakReference<AlertDialog>> snapshot = new ArrayList<>(dialogs);
        dialogs.clear();
        // Dismiss children first so each menu's own cleanup runs in stack order.
        for (int i = snapshot.size() - 1; i >= 0; i--) {
            AlertDialog dialog = snapshot.get(i).get();
            if (dialog != null && dialog.isShowing()) dialog.dismiss();
        }
    }
}
