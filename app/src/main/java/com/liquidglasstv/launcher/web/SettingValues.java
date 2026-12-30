package com.liquidglasstv.launcher.web;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** JVM-testable value validation used before any remote write to preferences. */
final class SettingValues {
    private SettingValues() {}
    static <T> T knownField(Map<String, T> fields, String id) {
        T field = fields.get(id);
        if (field == null) throw new IllegalArgumentException("Unknown setting");
        return field;
    }
    static boolean bool(Object value) {
        if (!(value instanceof Boolean)) throw new IllegalArgumentException("Boolean required");
        return (Boolean) value;
    }
    static int range(Object value, int min, int max, int step) {
        if (!(value instanceof Integer) || step < 1) throw new IllegalArgumentException("Integer required");
        int n = (Integer) value;
        if (n < min || n > max || (n - min) % step != 0 && n != max)
            throw new IllegalArgumentException("Outside allowed range");
        return n;
    }
    static <T> T choice(T[] options, Object value) {
        for (T option : options) if (option.equals(value)) return option;
        throw new IllegalArgumentException("Unknown option");
    }
    static <T> List<T> multiple(T[] options, List<Object> requested) {
        if (requested.size() > options.length) throw new IllegalArgumentException("Too many selections");
        Set<T> seen = new HashSet<>();
        List<T> validated = new ArrayList<>();
        for (Object value : requested) {
            T allowed = choice(options, value);
            if (!seen.add(allowed)) throw new IllegalArgumentException("Duplicate selection");
            validated.add(allowed);
        }
        return validated;
    }
}
