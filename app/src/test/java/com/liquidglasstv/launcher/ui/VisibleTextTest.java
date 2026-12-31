package com.liquidglasstv.launcher.ui;
import org.junit.Test;
import static org.junit.Assert.*;

public class VisibleTextTest {
    @Test public void weatherPlaceholderAndMinusAreDistinct() {
        assertEquals("—", VisibleText.temperature("--"));
        assertEquals("−12", VisibleText.temperature("-12"));
        assertEquals("12", VisibleText.temperature("12"));
    }
    @Test public void signedNumbersAndPlaceholdersAreDifferent() {
        assertEquals("−2147483648", VisibleText.number(Integer.MIN_VALUE));
        assertEquals("−25", VisibleText.number(-25));
        assertEquals("0", VisibleText.number(0));
        assertEquals("42", VisibleText.number(42));
        assertEquals("—", VisibleText.normalize("-"));
        assertEquals("—", VisibleText.normalize("--"));
        assertEquals("—", VisibleText.normalize("–"));
        assertEquals("sha-256", VisibleText.normalize("sha-256"));
        assertEquals("com.example.my-app", VisibleText.normalize("com.example.my-app"));
    }
    @Test public void normalizesPunctuationNotWords() {
        assertEquals("OLED — защита OLED", VisibleText.normalize("OLED - защита OLED"));
        assertEquals("Экран — обычный", VisibleText.normalize("Экран\u00a0–\u00a0обычный"));
        assertEquals("Wi-Fi, QR-код, Санкт-Петербург, -12 °C", VisibleText.normalize("Wi-Fi, QR-код, Санкт-Петербург, -12 °C"));
        assertEquals("A — B\nC — D", VisibleText.normalize("A  -  B\nC — D"));
        assertEquals("OLED — защита", VisibleText.normalize(new CharSequence[]{"OLED - защита"})[0]);
    }
}
