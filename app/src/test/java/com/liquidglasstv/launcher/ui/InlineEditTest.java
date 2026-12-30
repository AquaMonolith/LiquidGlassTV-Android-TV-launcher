package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class InlineEditTest {
    @Test public void editsAreDraftOnlyUntilCommit() {
        InlineEdit e = new InlineEdit();
        e.change(v -> v+1);
        assertFalse(e.isEditing());
        e.begin(2);
        e.change(v -> v+1);
        assertEquals(3,e.draft());
        e.cancel();
        assertFalse(e.isEditing());
        e.begin(2);
        e.change(v -> v-1);
        assertEquals(1,e.commit());
        assertFalse(e.isEditing());
    }

    @Test public void levelsFitBoundsAndMapLegacyValues() {
        assertArrayEquals(new int[]{64,84,104,124,144}, InlineEdit.sizeLevels(64,144));
        int[] values = InlineEdit.sizeLevels(64,72);
        assertArrayEquals(new int[]{64,66,68,70,72},values);
        assertEquals(4,InlineEdit.nearestLevel(values,144));
        assertEquals(2,InlineEdit.nearestLevel(values,68));
        assertArrayEquals(new int[]{64}, InlineEdit.sizeLevels(64,64));
        assertArrayEquals(new int[]{64,65,66},InlineEdit.sizeLevels(64,66));
    }
}
