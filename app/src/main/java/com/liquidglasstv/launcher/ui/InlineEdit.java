package com.liquidglasstv.launcher.ui;

import java.util.function.IntUnaryOperator;

/** Draft-only state for TV settings, independent from persistent preferences. */
public final class InlineEdit {
    private boolean editing;
    private int draft;
    public static int[] sizeLevels(int min, int max) {
        max = Math.max(min, max);
        int count = Math.min(5, max - min + 1);
        int[] sizes = new int[count];
        for (int i = 0; i < count; i++) {
            sizes[i] = count == 1 ? min : min + Math.round((max - min) * i / (float)(count - 1));
        }
        return sizes;
    }
    public static int nearestLevel(int[] values, int current) {
        int best = 0;
        for (int i = 1; i < values.length; i++) {
            if (Math.abs(values[i] - current) < Math.abs(values[best] - current)) best = i;
        }
        return best;
    }
    public boolean isEditing() { return editing; }
    public int draft() { return draft; }
    public void begin(int current) { draft = current; editing = true; }
    public void change(IntUnaryOperator operation) { if (editing) draft = operation.applyAsInt(draft); }
    public void cancel() { editing = false; }
    public int commit() {
        if (!editing) throw new IllegalStateException("No pending edit");
        editing = false;
        return draft;
    }
}
