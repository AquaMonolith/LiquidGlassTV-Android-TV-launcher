package com.liquidglasstv.launcher.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.liquidglasstv.launcher.R;
import com.liquidglasstv.launcher.update.UpdateCheckPolicy;

/** One consistent software-update surface; only the state and action change. */
public final class SoftwareUpdateView extends LinearLayout {
    private final TextView state;
    private final TextView detail;
    private final TextView action;
    private final String installed;

    public SoftwareUpdateView(Context context, String version, Runnable onAction) {
        super(context);
        installed = version;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        boolean compact = context.getResources().getDisplayMetrics().heightPixels
                / context.getResources().getDisplayMetrics().density < 420;
        setPadding(dp(26),dp(compact ? 12 : 20),dp(26),dp(compact ? 14 : 24));
        setBackgroundResource(R.drawable.home_settings_panel);
        BrandEmblemView emblem = new BrandEmblemView(context,false);
        addView(emblem,new LayoutParams(dp(compact ? 86 : 112),dp(compact ? 86 : 112)));
        TextView heading = label(23, Color.WHITE,true);
        heading.setText(R.string.software_update_title);
        addView(heading,new LayoutParams(-1,-2));
        TextView current = label(15,0xDDE8FBFF,false);
        current.setText(context.getString(R.string.software_update_current,version));
        LayoutParams versionLp = new LayoutParams(-1,-2);
        versionLp.topMargin = dp(6);
        addView(current,versionLp);
        state=label(19,Color.WHITE,true);
        LayoutParams stateLp=new LayoutParams(-1,-2); stateLp.topMargin=dp(compact ? 12 : 18);
        addView(state,stateLp);
        detail=label(14,0xCFFFFFFF,false);
        LayoutParams detailLp=new LayoutParams(-1,-2); detailLp.topMargin=dp(7);
        addView(detail,detailLp);
        action=label(16,Color.WHITE,true);
        action.setBackgroundResource(R.drawable.home_settings_row);
        action.setFocusable(true);
        action.setClickable(true);
        action.setDefaultFocusHighlightEnabled(false);
        action.setMinHeight(dp(52));
        action.setPadding(dp(14),dp(10),dp(14),dp(10));
        LayoutParams buttonLp=new LayoutParams(-1,-2); buttonLp.topMargin=dp(compact ? 12 : 21);
        addView(action,buttonLp);
        action.setOnClickListener(v -> onAction.run());
        setMinimumWidth(dp(330));
    }

    private TextView label(int size, int color, boolean bold) {
        TextView t = new TextView(getContext());
        t.setGravity(Gravity.CENTER);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(null,Typeface.BOLD);
        return t;
    }

    public void render(UpdateCheckPolicy.Status status, String confirmedVersion) {
        boolean known = confirmedVersion != null && !confirmedVersion.isEmpty();
        Context c=getContext();
        boolean busy=status==UpdateCheckPolicy.Status.CHECKING || status==UpdateCheckPolicy.Status.DOWNLOADING;
        switch (status) {
            case AVAILABLE:
                state.setText(c.getString(R.string.update_available,confirmedVersion));
                detail.setText(R.string.software_update_ready);
                action.setText(R.string.update_install);
                break;
            case LATEST:
                state.setText(c.getString(R.string.update_up_to_date,installed));
                detail.setText(R.string.software_update_auto);
                action.setText(R.string.software_update_check);
                break;
            case ERROR:
                state.setText(R.string.software_update_error);
                detail.setText(known
                        ? c.getString(R.string.software_update_error_cached,confirmedVersion)
                        : c.getString(R.string.software_update_error_detail));
                action.setText(R.string.software_update_retry);
                break;
            case DOWNLOADING:
                state.setText(R.string.update_downloading);
                detail.setText(R.string.software_update_downloading_detail);
                action.setText(R.string.update_downloading);
                break;
            case CHECKING:
                state.setText(R.string.update_checking);
                detail.setText(known ? c.getString(R.string.software_update_cached,confirmedVersion)
                        : c.getString(R.string.software_update_auto));
                action.setText(R.string.update_checking);
                break;
            default:
                state.setText(R.string.software_update_unknown);
                detail.setText(R.string.software_update_auto);
                action.setText(R.string.software_update_check);
                break;
        }
        action.setEnabled(!busy);
        action.setAlpha(busy ? .48f : 1f);
        if (!busy && isShown()) action.requestFocus();
    }

    public void focusAction() { if (action.isEnabled()) action.requestFocus(); }

    private int dp(int v) { return Math.round(v*getResources().getDisplayMetrics().density); }
}
