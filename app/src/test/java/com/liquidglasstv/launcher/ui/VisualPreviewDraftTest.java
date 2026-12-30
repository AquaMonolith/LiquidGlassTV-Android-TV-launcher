package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class VisualPreviewDraftTest {
    private VisualPreviewDraft percentage(int initial) {
        return new VisualPreviewDraft("position", initial, v -> Math.max(v - 1, 0),
                v -> Math.min(v + 1, 100), v -> v);
    }

    @Test public void previewResolvesOnlyItsKeyAndDoesNotMutateSource() {
        int saved = 50;
        VisualPreviewDraft draft = percentage(saved);
        assertTrue(draft.move(1));
        assertEquals(51, draft.resolve("position", saved));
        assertEquals(50, saved);
        assertEquals(24, draft.resolve("other", 24));
        assertEquals(Integer.valueOf(51), draft.finish(true));
        assertEquals(50, draft.resolve("position", saved));
    }

    @Test public void cancelAndUnchangedNeverProduceWrite() {
        VisualPreviewDraft draft = percentage(50);
        draft.move(1);
        assertNull(draft.finish(false));
        assertFalse(draft.move(1));
        assertEquals(50, draft.resolve("position", 50));
        assertNull(draft.finish(true));

        VisualPreviewDraft noChange = percentage(0);
        assertFalse(noChange.move(-1));
        assertNull(noChange.finish(true));
    }

    @Test public void stringAndBooleanChoicesCanBePreviewedWithoutPersistence() {
        VisualPreviewDraft style = new VisualPreviewDraft("style", 0, v -> 1-v, v -> 1-v,
                v -> v == 0 ? "card" : "strip");
        assertTrue(style.move(1));
        assertEquals("strip", style.resolve("style", "card"));
        assertTrue(style.move(-1));
        assertFalse(style.changed());
        assertNull(style.finish(true));

        VisualPreviewDraft enabled = new VisualPreviewDraft("enabled", 0, v -> 1-v, v -> 1-v, v -> v == 1);
        enabled.move(1);
        assertEquals(true, enabled.resolve("enabled", false));
        assertNull(enabled.finish(false));
        assertEquals(false, enabled.resolve("enabled", false));
    }
}
