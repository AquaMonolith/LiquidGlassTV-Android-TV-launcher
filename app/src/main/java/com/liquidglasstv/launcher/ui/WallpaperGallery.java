package com.liquidglasstv.launcher.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.liquidglasstv.launcher.R;

import java.util.ArrayList;
import java.util.List;

/** Shared, remote-friendly wallpaper picker. Selection is local until confirmed. */
public final class WallpaperGallery {
    public interface OnSelected {
        void onSelected(List<Integer> selection);
    }

    private final Context context;
    private final int[] wallpapers;
    private final CharSequence[] names;
    private final boolean multi;
    private final boolean[] selected;
    private final OnSelected callback;
    private final WallpaperLoader loader;
    private final AlertDialog dialog;
    private final View[] tiles;
    private final ImageView[] thumbnails;
    private final TextView[] checks;
    private final TextView count;
    private final Button cancel;
    private final Button confirm;
    private final int columns;
    private final int width;
    private final int height;
    private int first;
    private boolean closed;

    public static void show(Context context, int[] wallpapers, CharSequence[] names,
                            List<Integer> initial, boolean multi, int title, OnSelected callback) {
        if (wallpapers.length == 0) return;
        new WallpaperGallery(context, wallpapers, names, initial, multi, title, callback).open();
    }

    private WallpaperGallery(Context context, int[] wallpapers, CharSequence[] names,
                             List<Integer> initial, boolean multi, int title, OnSelected callback) {
        this.context = context;
        this.wallpapers = wallpapers;
        this.names = names;
        this.multi = multi;
        this.callback = callback;
        selected = new boolean[wallpapers.length];
        tiles = new View[wallpapers.length];
        thumbnails = new ImageView[wallpapers.length];
        checks = new TextView[wallpapers.length];
        for (int i : initial) {
            if (i >= 0 && i < selected.length) selected[i] = true;
        }
        for (int i = 0; i < selected.length; i++) {
            if (selected[i]) { first = i; break; }
        }

        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        width = Math.min(dm.widthPixels * 9 / 10, dp(980));
        height = dm.heightPixels * 9 / 10;
        int available = width - dp(56);
        columns = available >= dp(720) ? 4 : available >= dp(450) ? 3 : 2;
        int cardW = (available - dp(10) * (columns - 1)) / columns;
        int imageH = (cardW - dp(12)) * 9 / 16;

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12), dp(6), dp(12), dp(10));
        content.setBackgroundColor(0xFF131A27);

        count = new TextView(context);
        count.setTextColor(0xFFDCE6F5);
        count.setTextSize(15);
        count.setPadding(dp(8), dp(4), dp(8), dp(8));
        content.addView(count, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(false);
        scroll.setFocusable(false);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        content.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(4), dp(4), dp(4), dp(8));
        scroll.addView(grid, new ScrollView.LayoutParams(-1, -2));

        for (int i = 0; i < wallpapers.length; i += columns) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            rowLp.bottomMargin = dp(10);
            grid.addView(row, rowLp);
            for (int j = i; j < Math.min(i + columns, wallpapers.length); j++) {
                final int index = j;
                LinearLayout tile = new LinearLayout(context);
                tile.setId(View.generateViewId());
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setPadding(dp(6), dp(6), dp(6), dp(4));
                tile.setFocusable(true);
                tile.setClickable(true);
                tile.setDefaultFocusHighlightEnabled(false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardW, -2);
                if (j != i) lp.leftMargin = dp(10);
                row.addView(tile, lp);

                FrameLayout preview = new FrameLayout(context);
                ImageView image = new ImageView(context);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setBackground(shape(0xFF263447, 0, 8, 0));
                image.setClipToOutline(true);
                preview.addView(image, new FrameLayout.LayoutParams(-1, -1));
                thumbnails[j] = image;
                TextView check = new TextView(context);
                check.setText("✓");
                check.setTextColor(Color.WHITE);
                check.setTextSize(20);
                check.setGravity(Gravity.CENTER);
                check.setBackground(shape(0xFF176B44, Color.WHITE, 20, 1));
                FrameLayout.LayoutParams badge = new FrameLayout.LayoutParams(dp(31), dp(31),
                        Gravity.TOP | Gravity.RIGHT);
                badge.topMargin = dp(5);
                badge.rightMargin = dp(5);
                preview.addView(check, badge);
                checks[j] = check;
                tile.addView(preview, new LinearLayout.LayoutParams(-1, imageH));

                TextView label = new TextView(context);
                label.setText(name(j));
                label.setTextColor(Color.WHITE);
                label.setTextSize(14);
                label.setSingleLine(true);
                label.setEllipsize(TextUtils.TruncateAt.END);
                label.setGravity(Gravity.CENTER_VERTICAL);
                tile.addView(label, new LinearLayout.LayoutParams(-1, dp(28)));

                tiles[j] = tile;
                paint(j);
                tile.setOnClickListener(v -> {
                    if (!multi) {
                        ArrayList<Integer> one = new ArrayList<>();
                        one.add(index);
                        finish(one);
                    } else {
                        selected[index] = !selected[index];
                        paint(index);
                        updateCount();
                    }
                });
            }
        }

        LinearLayout actions = new LinearLayout(context);
        actions.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        cancel = button(context.getString(R.string.cancel));
        actions.addView(cancel, new LinearLayout.LayoutParams(dp(132), dp(46)));
        confirm = button(context.getString(android.R.string.ok));
        if (multi) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(132), dp(46));
            lp.leftMargin = dp(10);
            actions.addView(confirm, lp);
            confirm.setOnClickListener(v -> finish(selection()));
            cancel.setNextFocusRightId(confirm.getId());
            confirm.setNextFocusLeftId(cancel.getId());
        }
        content.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        dialog = new AlertDialog.Builder(context).setTitle(title).setView(content).create();
        cancel.setOnClickListener(v -> dialog.dismiss());
        for (int i = 0; i < tiles.length; i++) {
            View tile = tiles[i];
            tile.setNextFocusLeftId(i % columns > 0 ? tiles[i - 1].getId() : tile.getId());
            tile.setNextFocusRightId(i % columns < columns - 1 && i + 1 < tiles.length
                    ? tiles[i + 1].getId() : tile.getId());
            tile.setNextFocusUpId(i >= columns ? tiles[i - columns].getId() : tile.getId());
        }
        cancel.setNextFocusUpId(tiles[tiles.length - 1].getId());
        confirm.setNextFocusUpId(tiles[tiles.length - 1].getId());
        loader = WallpaperLoader.forGallery(context);
        updateCount();
    }

    private void open() {
        dialog.setOnDismissListener(d -> {
            closed = true;
            loader.close();
        });
        dialog.setOnShowListener(d -> {
            if (dialog.getWindow() != null) dialog.getWindow().setLayout(width, height);
            tiles[first].requestFocus();
            tiles[first].post(() -> tiles[first].requestFocus());
            loadThumb(0);
        });
        dialog.show();
    }

    /** Sequential async decode: focused thumbnail first, then wrap around the grid.
     * Each callback starts the next request, respecting WallpaperLoader's latest-wins contract. */
    private void loadThumb(int offset) {
        if (closed || offset >= thumbnails.length) return;
        int index = (first + offset) % thumbnails.length;
        loader.load(wallpapers[index], (drawable, resId) -> {
            if (closed) return;
            if (drawable != null) thumbnails[index].setImageDrawable(drawable);
            loadThumb(offset + 1);
        });
    }

    private void finish(List<Integer> values) {
        if (values.isEmpty()) return;
        dialog.dismiss();
        callback.onSelected(values);
    }

    private List<Integer> selection() {
        List<Integer> result = new ArrayList<>();
        for (int i = 0; i < selected.length; i++) if (selected[i]) result.add(i);
        return result;
    }

    private void updateCount() {
        int n = selection().size();
        count.setText(multi ? n + " / " + selected.length + context.getString(R.string.lgt_042)
                : Integer.toString(selected.length));
        confirm.setEnabled(n > 0);
        for (int i = 0; i < tiles.length; i++) {
            tiles[i].setNextFocusDownId(i + columns < tiles.length ? tiles[i + columns].getId()
                    : multi && n > 0 && i % columns >= columns / 2 ? confirm.getId() : cancel.getId());
        }
        cancel.setNextFocusRightId(multi && n > 0 ? confirm.getId() : cancel.getId());
    }

    private CharSequence name(int index) {
        return index < names.length ? names[index] : Integer.toString(index + 1);
    }

    private void paint(int index) {
        View tile = tiles[index];
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},
                shape(0xFF35465E, 0xFFE4F3FF, 12, 3));
        bg.addState(new int[]{}, shape(0xFF202A3A,
                selected[index] ? 0xFF65CB9B : 0xFF42516A, 12, selected[index] ? 2 : 1));
        tile.setBackground(bg);
        checks[index].setVisibility(selected[index] ? View.VISIBLE : View.GONE);
        tile.setSelected(selected[index]);
        tile.setContentDescription(name(index) + (selected[index] ? " ✓" : ""));
    }

    private Button button(String text) {
        Button b = new Button(context);
        b.setId(View.generateViewId());
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(Color.WHITE);
        b.setFocusable(true);
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{-android.R.attr.state_enabled}, shape(0xFF20242C, 0xFF353D4A, 10, 1));
        bg.addState(new int[]{android.R.attr.state_focused}, shape(0xFF35465E, Color.WHITE, 10, 3));
        bg.addState(new int[]{}, shape(0xFF263447, 0xFF42516A, 10, 1));
        b.setBackground(bg);
        return b;
    }

    private GradientDrawable shape(int color, int stroke, int radius, int strokeDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        if (strokeDp > 0) bg.setStroke(dp(strokeDp), stroke);
        return bg;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
