package com.liquidglasstv.launcher.ui;

import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;

/** In-memory visual selection; no preference writes belong in a draft. */
public final class VisualPreviewDraft {
    private final String key;
    private final int initial;
    private final IntUnaryOperator previous, next;
    private final IntFunction<Object> value;
    private int selection;
    private boolean open = true;

    public VisualPreviewDraft(String key, int initial, IntUnaryOperator previous,
                              IntUnaryOperator next, IntFunction<Object> value) {
        this.key = key;
        this.initial = initial;
        this.selection = initial;
        this.previous = previous;
        this.next = next;
        this.value = value;
    }

    public String key() { return key; }
    public int selection() { return selection; }
    public boolean changed() { return open && selection != initial; }
    public boolean matches(String candidate) { return open && key.equals(candidate); }

    public Object resolve(String candidate, Object persistent) {
        return matches(candidate) ? value.apply(selection) : persistent;
    }

    public boolean move(int direction) {
        if (!open || direction == 0) return false;
        int target = (direction < 0 ? previous : next).applyAsInt(selection);
        if (target == selection) return false;
        selection = target;
        return true;
    }

    /** The caller decides whether to persist the returned changed selection. */
    public Integer finish(boolean apply) {
        if (!open) return null;
        Integer result = apply && selection != initial ? selection : null;
        open = false;
        return result;
    }
}
