package com.liquidglasstv.launcher.ui;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class VerticalSettingsFocusTest {
    @Test public void endsNeverEscapeColumn() {
        assertEquals(0, VerticalSettingsFocus.target(0, 7, -1));
        assertEquals(6, VerticalSettingsFocus.target(6, 7, 1));
        assertEquals(0, VerticalSettingsFocus.target(0, 1, -1));
        assertEquals(0, VerticalSettingsFocus.target(0, 1, 1));
    }
    @Test public void movesInVisibleRowOrderAcrossGroups() {
        assertEquals(4, VerticalSettingsFocus.target(3, 10, 1));
        assertEquals(2, VerticalSettingsFocus.target(3, 10, -1));
    }
    @Test public void unrelatedOrMissingFocusDoesNotConsumeKeys() {
        assertEquals(-1, VerticalSettingsFocus.target(-1, 7, 1));
        assertEquals(-1, VerticalSettingsFocus.target(0, 0, -1));
        assertEquals(-1, VerticalSettingsFocus.target(7, 7, 1));
        assertEquals(-1, VerticalSettingsFocus.target(2, 7, 0));
    }
}
