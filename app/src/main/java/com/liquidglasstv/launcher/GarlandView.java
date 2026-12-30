package com.liquidglasstv.launcher;

import android.content.Context;

/** Real fir needles and separate individually positioned miniature LEDs. */
public class GarlandView extends FestiveDecorView {
    public GarlandView(Context context) {
        super(context, R.drawable.festive_garland, FestiveLayoutData.TOP, false);
    }
}
