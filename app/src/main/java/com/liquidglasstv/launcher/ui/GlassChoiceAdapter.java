package com.liquidglasstv.launcher.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.CheckedTextView;
import android.widget.TextView;
import com.liquidglasstv.launcher.R;

/** Rows share settings' inset, radius, typography and TV focus affordance. */
final class GlassChoiceAdapter extends BaseAdapter {
    private final Context context;
    private final CharSequence[] items;
    private final boolean checked;

    GlassChoiceAdapter(Context context, CharSequence[] items, boolean checked) {
        this.context = context;
        this.items = VisibleText.normalize(items);
        this.checked = checked;
    }
    @Override public int getCount() { return items == null ? 0 : items.length; }
    @Override public CharSequence getItem(int position) { return items[position]; }
    @Override public long getItemId(int position) { return position; }
    @Override public View getView(int position, View convert, ViewGroup parent) {
        TextView row;
        if (convert instanceof TextView) row = (TextView)convert;
        else {
            if (checked) {
                CheckedTextView choice = new CheckedTextView(context);
                choice.setCheckMarkDrawable(R.drawable.glass_radio);
                choice.setCheckMarkTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
                row = choice;
            } else row = new TextView(context);
            row.setLayoutParams(new AbsListView.LayoutParams(-1,-2));
            row.setMinHeight(dp(54));
            row.setPadding(dp(18),dp(12),dp(18),dp(12));
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setTextColor(Color.WHITE);
            row.setTextSize(15);
            row.setBackgroundResource(R.drawable.home_settings_row);
            // ListView owns selection and OK; row children do not steal D-pad focus.
            row.setFocusable(false);
        }
        row.setText(getItem(position));
        return row;
    }
    private int dp(int v) { return Math.round(v*context.getResources().getDisplayMetrics().density); }
}
