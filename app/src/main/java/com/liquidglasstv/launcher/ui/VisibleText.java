package com.liquidglasstv.launcher.ui;

import java.util.regex.Pattern;

/** Only separator punctuation, never word-internal or negative numeric hyphens. */
public final class VisibleText {
    private static final Pattern SEPARATOR = Pattern.compile("[\\p{Zs}\\t]+[-–—][\\p{Zs}\\t]+");
    private VisibleText() {}
    public static CharSequence normalize(CharSequence text) {
        if (text == null) return null;
        String old = text.toString();
        String normalized = SEPARATOR.matcher(old).replaceAll(" — ");
        return old.equals(normalized) ? text : normalized;
    }
    /** Unknown temperatures are a real em dash; negative temperatures use a true minus. */
    public static String temperature(String value) {
        if (value == null || value.isEmpty() || "-".equals(value) || "--".equals(value)) return "—";
        return value.startsWith("-") ? "−" + value.substring(1) : value;
    }
    public static CharSequence[] normalize(CharSequence[] items) {
        if (items == null) return null;
        CharSequence[] result = items.clone();
        for (int i = 0; i < items.length; i++) result[i] = normalize(items[i]);
        return result;
    }
}
