package com.liquidglasstv.launcher;

import java.util.Locale;

public final class L {
    private L() {
    }

    public static boolean english() {
        return "en".equalsIgnoreCase(Locale.getDefault().getLanguage());
    }

    public static Locale locale() {
        return Locale.getDefault();
    }

    public static String get(String ru, String en) {
        return english() ? en : ru;
    }

    public static String capitalize(String s) {
        if (s == null || s.length() == 0) return s;
        return s.substring(0, 1).toUpperCase(locale()) + s.substring(1);
    }
}
