package com.liquidglasstv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.TextView;

import com.liquidglasstv.launcher.ui.AnimPolicy;
import com.liquidglasstv.launcher.ui.AppArtworkLoader;
import com.liquidglasstv.launcher.ui.AppGridModel;
import com.liquidglasstv.launcher.ui.LauncherDialogs;
import com.liquidglasstv.launcher.ui.VisibleText;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Owns the app dialog, filters and per-filter focus across openings. */
final class AppsGridController {
    interface Host {
        List<AppInfo> apps();
        Set<String> favorites();
        Set<String> hidden();
        String sortMode();
        boolean launch(AppInfo app);
        void toggleFavorite(AppInfo app);
        void onShown();
        void onDismissed();
    }

    private final Activity context;
    private final LauncherDialogs launcherDialogs;
    private final AppArtworkLoader appArtwork;
    private final Host host;
    private AlertDialog appsDialog;
    private Runnable refreshAppsDialog;
    private AppGridModel.Filter appsFilter = AppGridModel.Filter.ALL;
    private final Map<AppGridModel.Filter, String> appGridSelections =
            new EnumMap<>(AppGridModel.Filter.class);

    AppsGridController(Activity context, LauncherDialogs launcherDialogs,
                       AppArtworkLoader appArtwork, Host host) {
        this.context = context;
        this.launcherDialogs = launcherDialogs;
        this.appArtwork = appArtwork;
        this.host = host;
    }

    boolean isShowing() {
        return appsDialog != null && appsDialog.isShowing();
    }

    void refresh() {
        if (refreshAppsDialog != null) refreshAppsDialog.run();
    }

    private int dpToPx(int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    private Drawable copyAppIcon(Drawable icon) {
        if (icon == null) return context.getPackageManager().getDefaultActivityIcon();
        Drawable.ConstantState state = icon.getConstantState();
        return state == null ? icon : state.newDrawable(context.getResources()).mutate();
    }


    void show() {
        if (isShowing()) return;
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_apps_grid, null);
        GridView grid = view.findViewById(R.id.appsGrid);
        TextView count = view.findViewById(R.id.appsCount);
        TextView empty = view.findViewById(R.id.appsEmpty);
        View hint = view.findViewById(R.id.appsHint);
        View[] chips = {view.findViewById(R.id.appsFilterAll),
                view.findViewById(R.id.appsFilterFavorites), view.findViewById(R.id.appsFilterRecent)};
        AppGridModel.Filter[] filters = AppGridModel.Filter.values();
        List<AppInfo> visible = new ArrayList<>();
        int maxW = context.getResources().getDisplayMetrics().widthPixels - dpToPx(48);
        int dialogW = Math.min(maxW, dpToPx(900));
        int columns = Math.max(2, Math.min(6, (dialogW - dpToPx(32)) / dpToPx(132)));
        grid.setNumColumns(columns);

        BaseAdapter adapter = new BaseAdapter() {
            @Override public int getCount() { return visible.size(); }
            @Override public Object getItem(int position) { return visible.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                View tile = convertView != null ? convertView
                        : LayoutInflater.from(context).inflate(R.layout.app_tile, parent, false);
                AppInfo app = visible.get(position);
                boolean favorite = host.favorites().contains(app.key);
                ((ImageView) tile.findViewById(R.id.appTileIcon)).setImageDrawable(copyAppIcon(app.icon));
                ((TextView) tile.findViewById(R.id.appTileLabel)).setText(VisibleText.normalize(app.label));
                tile.findViewById(R.id.appTileFavorite).setVisibility(favorite ? View.VISIBLE : View.GONE);
                tile.setContentDescription(context.getString(favorite
                        ? R.string.apps_open_favorite : R.string.lgt_245, app.label));
                appArtwork.bind(tile.findViewById(R.id.appTileBanner),
                        app.launchIntent.getComponent(), app.tvApp);
                return tile;
            }
        };
        grid.setAdapter(adapter);
        grid.setEmptyView(empty);

        Runnable refresh = () -> {
            int previous = grid.getSelectedItemPosition();
            String key = appGridSelections.get(appsFilter);
            visible.clear();
            visible.addAll(AppGridModel.select(host.apps(), host.favorites(), host.hidden(), appsFilter,
                    host.sortMode()));
            for (int i = 0; i < chips.length; i++) {
                chips[i].setSelected(filters[i] == appsFilter);
                chips[i].setNextFocusDownId(visible.isEmpty() ? View.NO_ID : grid.getId());
            }
            View activeChip = chips[appsFilter.ordinal()];
            grid.setNextFocusUpId(activeChip.getId());
            count.setText(context.getResources().getQuantityString(
                    R.plurals.apps_grid_count, visible.size(), visible.size()));
            empty.setText(appsFilter == AppGridModel.Filter.FAVORITES ? R.string.apps_empty_favorites
                    : appsFilter == AppGridModel.Filter.RECENT ? R.string.apps_empty_recent : R.string.apps_empty_all);
            hint.setVisibility(visible.isEmpty() ? View.GONE : View.VISIBLE);
            int maxHeight = Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.53f);
            int rows = Math.max(1, (visible.size() + columns - 1) / columns);
            ViewGroup.LayoutParams lp = grid.getLayoutParams();
            lp.height = Math.min(maxHeight, rows * dpToPx(126) + (rows - 1) * dpToPx(8));
            grid.setLayoutParams(lp);
            adapter.notifyDataSetChanged();
            int selection = AppGridModel.selection(visible, key, previous);
            if (selection >= 0) grid.setSelection(selection);
            else activeChip.requestFocus();
        };
        refreshAppsDialog = refresh;
        for (int i = 0; i < chips.length; i++) {
            AppGridModel.Filter filter = filters[i];
            chips[i].setOnClickListener(v -> {
                if (appsFilter == filter) return;
                appsFilter = filter;
                if (!appGridSelections.containsKey(filter)) grid.setSelection(0);
                refresh.run();
            });
        }
        grid.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View tile,
                                                 int position, long id) {
                if (position >= 0 && position < visible.size() && grid.hasFocus()) {
                    appGridSelections.put(appsFilter, visible.get(position).key);
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        grid.setOnItemClickListener((parent, tile, position, id) -> {
            AppInfo app = visible.get(position);
            appGridSelections.put(appsFilter, app.key);
            if (host.launch(app) && appsDialog != null) appsDialog.dismiss();
        });
        grid.setOnItemLongClickListener((parent, tile, position, id) -> {
            AppInfo app = visible.get(position);
            appGridSelections.put(appsFilter, app.key);
            host.toggleFavorite(app);
            refresh.run();
            return true;
        });

        AlertDialog dialog = launcherDialogs.builder(context).setView(view).create();
        appsDialog = dialog;
        dialog.setOnDismissListener(d -> {
            appArtwork.cancelPending();
            appsDialog = null;
            refreshAppsDialog = null;
            host.onDismissed();
        });
        refresh.run();
        dialog.show();
        host.onShown();
        if (AnimPolicy.enabled(context)) {
            view.setTranslationY(dpToPx(18));
            view.setAlpha(0f);
            view.animate().translationY(0f).alpha(1f)
                    .setDuration(AnimPolicy.duration(context, 220L))
                    .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
        if (!visible.isEmpty()) {
            grid.requestFocus();
            grid.setSelection(AppGridModel.selection(visible, appGridSelections.get(appsFilter), 0));
        } else chips[appsFilter.ordinal()].requestFocus();
        android.view.Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams wlp = w.getAttributes();
            wlp.width = dialogW;
            wlp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            w.setAttributes(wlp);
        }
    }
}
