package com.liquidglasstv.launcher.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.widget.ListView;
import com.liquidglasstv.launcher.R;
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
        return new AlertDialog.Builder(context, R.style.GlassDialog) {
            @Override public AlertDialog.Builder setTitle(CharSequence title) { return super.setTitle(VisibleText.normalize(title)); }
            @Override public AlertDialog.Builder setMessage(CharSequence message) { return super.setMessage(VisibleText.normalize(message)); }
            @Override public AlertDialog.Builder setItems(CharSequence[] items, DialogInterface.OnClickListener listener) {
                return super.setAdapter(new GlassChoiceAdapter(getContext(), items, false), listener);
            }
            @Override public AlertDialog.Builder setItems(int itemsId, DialogInterface.OnClickListener listener) {
                return setItems(getContext().getResources().getTextArray(itemsId), listener);
            }
            @Override public AlertDialog.Builder setSingleChoiceItems(CharSequence[] items, int checked, DialogInterface.OnClickListener listener) {
                return super.setSingleChoiceItems(new GlassChoiceAdapter(getContext(), items, true), checked, listener);
            }
            @Override public AlertDialog.Builder setSingleChoiceItems(int itemsId, int checked, DialogInterface.OnClickListener listener) {
                return setSingleChoiceItems(getContext().getResources().getTextArray(itemsId), checked, listener);
            }
            @Override public AlertDialog.Builder setMultiChoiceItems(CharSequence[] items, boolean[] checked, DialogInterface.OnMultiChoiceClickListener listener) {
                return super.setMultiChoiceItems(VisibleText.normalize(items), checked, listener);
            }

            @Override public AlertDialog create() {
                AlertDialog dialog = super.create();
                dialogs.removeIf(ref -> {
                    AlertDialog old = ref.get();
                    return old == null || !old.isShowing();
                });
                dialogs.add(new WeakReference<>(dialog));
                // No listener owned by callers is overwritten. Native list controls share the
                // launcher selector and spacing, while custom layouts keep their focus logic.
                if (dialog.getWindow() != null) {
                    View decor = dialog.getWindow().getDecorView();
                    decor.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                        @Override public void onViewAttachedToWindow(View v) {
                            v.post(() -> {
                                ListView list = dialog.getListView();
                                if (list != null) {
                                    list.setSelector(R.drawable.dialog_list_selector);
                                    list.setDivider(null);
                                    list.setCacheColorHint(android.graphics.Color.TRANSPARENT);
                                }
                            });
                        }
                        @Override public void onViewDetachedFromWindow(View v) {}
                    });
                }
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
