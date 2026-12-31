package com.liquidglasstv.launcher.ui;

/** Explicit directional exits for the home screen rather than geometric Android focus guesses. */
public final class HomeFocusRouting {
    public static final int NONE = -1; // android.view.View.NO_ID

    private HomeFocusRouting() {}

    public static int first(int... availableIds) {
        for (int id : availableIds) if (id != NONE) return id;
        return NONE;
    }

    /** Dock normally enters the active media island, otherwise the available top controls. */
    public static int dockUp(int island, int inlineBottom, int upperControl) {
        return first(island, inlineBottom, upperControl);
    }

    /** Returning from the top controls prefers the active island; otherwise the dock. */
    public static int panelDown(int island, int dock) {
        return first(island, dock);
    }

    /** Lateral motion stays inside the island until its rightmost displayed action. */
    public static int islandRight(int nextAction, int upperControl, int currentAction) {
        return first(nextAction, upperControl, currentAction);
    }
}
