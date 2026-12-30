package com.liquidglasstv.launcher.ui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** An isolated, reversible dock order. Missing favorites keep their stored slots. */
public final class DockOrderEdit {
    private final List<String> original;
    private final List<String> draft;
    private final Set<String> visible;
    private final String selected;

    public DockOrderEdit(Collection<String> order, Set<String> available, String selected) {
        this.original = new ArrayList<>(order);
        this.draft = new ArrayList<>(order);
        this.visible = visibleFavorites(order, available);
        this.selected = selected;
    }

    private static Set<String> visibleFavorites(Collection<String> order, Set<String> available) {
        Set<String> result = new HashSet<>(order);
        result.retainAll(available);
        return result;
    }

    public String selected() { return selected; }
    public int count() { return visible.size(); }

    /** One-based position in the rendered dock, zero if the selection disappeared. */
    public int position() {
        int position = 0;
        for (String key : draft) {
            if (!visible.contains(key)) continue;
            position++;
            if (key.equals(selected)) return position;
        }
        return 0;
    }

    public boolean isCurrent(Collection<String> order, Set<String> available) {
        return original.equals(new ArrayList<>(order))
                && visible.equals(visibleFavorites(order, available))
                && visible.contains(selected);
    }

    public boolean move(int direction) {
        if (direction != -1 && direction != 1) return false;
        int from = draft.indexOf(selected);
        if (from < 0 || !visible.contains(selected)) return false;
        for (int to = from + direction; to >= 0 && to < draft.size(); to += direction) {
            if (visible.contains(draft.get(to))) {
                Collections.swap(draft, from, to);
                return true;
            }
        }
        return false;
    }

    /** Copy for rendering or explicit commit. A canceled editor never mutates its input. */
    public List<String> order() { return new ArrayList<>(draft); }
}
