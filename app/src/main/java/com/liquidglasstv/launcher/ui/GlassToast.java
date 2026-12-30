package com.liquidglasstv.launcher.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.liquidglasstv.launcher.R;

/** Launcher foreground notifications use the common glass surface. Native fallback for background apps. */
public final class GlassToast {
    private GlassToast() {}
    public static Toast makeText(Context context, int message, int duration) {
        return makeText(context, context.getText(message), duration);
    }
    public static Toast makeText(Context context, CharSequence message, int duration) {
        CharSequence text = VisibleText.normalize(message);
        // Android restricts custom toasts from the background; preserve native notifications there.
        if (!(context instanceof Activity) || ((Activity) context).isFinishing()
                || ((Activity) context).isDestroyed()
                || !((Activity) context).getWindow().getDecorView().isShown()) {
            return Toast.makeText(context, text, duration);
        }
        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout shell = new LinearLayout(context);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setGravity(Gravity.CENTER);
        shell.setBackgroundResource(R.drawable.home_settings_panel);
        shell.setPadding(Math.round(26*density), Math.round(14*density),
                Math.round(26*density), Math.round(14*density));
        TextView label = new TextView(context);
        label.setText(text);
        label.setTextSize(15);
        label.setTextColor(Color.WHITE);
        label.setGravity(Gravity.CENTER);
        int width = context.getResources().getDisplayMetrics().widthPixels;
        label.setMaxWidth(Math.min(Math.round(580*density), Math.max(100, width - Math.round(80*density))));
        shell.addView(label, new LinearLayout.LayoutParams(-2,-2));
        Toast toast = new Toast(context.getApplicationContext());
        toast.setDuration(duration);
        toast.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL,0,Math.round(30*density));
        toast.setView(shell);
        return toast;
    }
}
