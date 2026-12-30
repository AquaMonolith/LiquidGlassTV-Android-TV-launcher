package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import static org.junit.Assert.*;

public class DockOrderEditTest {
    private static Set<String> keys(String... values) {
        return new LinkedHashSet<>(Arrays.asList(values));
    }

    @Test public void moveDraftDoesNotMutateOriginalAndCanCommit() {
        Set<String> original = keys("a", "b", "c");
        DockOrderEdit edit = new DockOrderEdit(original, keys("a","b","c","all-apps"), "b");
        assertEquals(2, edit.position());
        assertEquals(3, edit.count());
        assertTrue(edit.move(-1));
        assertEquals(Arrays.asList("b","a","c"), edit.order());
        assertEquals(Arrays.asList("a","b","c"), Arrays.asList(original.toArray(new String[0])));
        assertEquals(1, edit.position());
        assertFalse(edit.move(-1));
        assertTrue(edit.move(1));
        assertTrue(edit.move(1));
        assertFalse(edit.move(1)); // All Apps is never a favorite or a destination.
        assertEquals(Arrays.asList("a","c","b"), edit.order());
    }

    @Test public void missingFavoritesKeepTheirSlots() {
        Set<String> original = keys("absent1", "a", "absent2", "b", "absent3", "c");
        DockOrderEdit edit = new DockOrderEdit(original, keys("a","b","c"), "a");
        assertTrue(edit.move(1));
        assertEquals(Arrays.asList("absent1","b","absent2","a","absent3","c"), edit.order());
        assertEquals(2,edit.position());
        assertTrue(edit.move(1));
        assertEquals(Arrays.asList("absent1","b","absent2","c","absent3","a"), edit.order());
        assertFalse(edit.move(1));
    }

    @Test public void editDoesNotOverwriteConcurrentFavoriteChanges() {
        Set<String> initial = keys("a","b","c");
        DockOrderEdit edit = new DockOrderEdit(initial, keys("a","b","c"), "a");
        assertTrue(edit.move(1));
        assertTrue(edit.isCurrent(initial, keys("a","b","c","unrelated")));
        assertFalse(edit.isCurrent(keys("b","a","c"), keys("a","b","c")));
        assertFalse(edit.isCurrent(keys("a","b"), keys("a","b","c")));
        assertFalse(edit.isCurrent(initial, keys("a","b")));
    }

    @Test public void singleOrMissingFavoriteCannotMove() {
        DockOrderEdit single = new DockOrderEdit(keys("a","gone"), keys("a","all-apps"), "a");
        assertEquals(1, single.count());
        assertFalse(single.move(-1));
        assertFalse(single.move(1));
        DockOrderEdit invalid = new DockOrderEdit(keys("a","b"), keys("a"), "b");
        assertFalse(invalid.isCurrent(keys("a","b"), keys("a")));
        assertEquals(0, invalid.position());
        assertFalse(invalid.move(-1));
        assertFalse(invalid.move(0));
    }

    @Test public void returnedOrderCannotMutateDraft() {
        DockOrderEdit edit = new DockOrderEdit(keys("a","b"), keys("a","b"), "b");
        List<String> copy = edit.order();
        copy.clear();
        assertEquals(Arrays.asList("a","b"), edit.order());
    }
}
