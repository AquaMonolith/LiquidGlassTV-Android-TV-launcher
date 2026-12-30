package com.liquidglasstv.launcher;

import android.content.Context;

/** Photographic tree, using the same subtle tinted glass LEDs as the top trim. */
public class TreeView extends FestiveDecorView {
    public TreeView(Context context) {
        super(context, R.drawable.tree_natural, FestiveLayoutData.TREE, true);
    }
}
