package com.liquidglasstv.launcher.ui;
import org.junit.Test;
import static org.junit.Assert.*;

public class VisibleTextTest {
    @Test public void weatherPlaceholderAndMinusAreDistinct() {
        assertEquals("—", VisibleText.temperature("--"));
        assertEquals("−12", VisibleText.temperature("-12"));
        assertEquals("12", VisibleText.temperature("12"));
    }
    @Test public void normalizesPunctuationNotWords() {
        assertEquals("OLED — защита OLED", VisibleText.normalize("OLED - защита OLED"));
        assertEquals("Экран — обычный", VisibleText.normalize("Экран\u00a0–\u00a0обычный"));
        assertEquals("Wi-Fi, QR-код, Санкт-Петербург, -12 °C", VisibleText.normalize("Wi-Fi, QR-код, Санкт-Петербург, -12 °C"));
        assertEquals("A — B\nC — D", VisibleText.normalize("A  -  B\nC — D"));
        assertEquals("OLED — защита", VisibleText.normalize(new CharSequence[]{"OLED - защита"})[0]);
    }
}
