package com.liquidglasstv.launcher.update;

import java.util.Arrays;

/**
 * Сравнение версий по числовым сегментам.
 * "v10.152", "10.152", "10.152-beta.1" -> [10, 152]; суффикс отбрасывается.
 */
public final class Version implements Comparable<Version> {

    private final int[] parts;

    private Version(int[] parts) {
        this.parts = trimTrailingZeros(parts);
    }

    public static Version parse(String raw) {
        if (raw == null) return new Version(new int[0]);
        String s = raw.trim();
        if (!s.isEmpty() && (s.charAt(0) == 'v' || s.charAt(0) == 'V')) s = s.substring(1);
        int end = 0;
        while (end < s.length()) {
            char c = s.charAt(end);
            if (c == '.' || (c >= '0' && c <= '9')) end++;
            else break;
        }
        s = s.substring(0, end);
        if (s.isEmpty()) return new Version(new int[0]);
        String[] seg = s.split("\\.");
        int[] out = new int[seg.length];
        for (int i = 0; i < seg.length; i++) {
            try {
                out[i] = Integer.parseInt(seg[i]);
            } catch (NumberFormatException e) {
                out[i] = 0;
            }
        }
        return new Version(out);
    }

    public boolean isValid() {
        return parts.length > 0;
    }

    public boolean isNewerThan(Version other) {
        return compareTo(other) > 0;
    }

    @Override
    public int compareTo(Version other) {
        int len = Math.max(parts.length, other.parts.length);
        for (int i = 0; i < len; i++) {
            int a = i < parts.length ? parts[i] : 0;
            int b = i < other.parts.length ? other.parts[i] : 0;
            if (a != b) return Integer.compare(a, b);
        }
        return 0;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Version && Arrays.equals(parts, ((Version) o).parts);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(parts);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append('.');
            sb.append(parts[i]);
        }
        return sb.length() == 0 ? "0" : sb.toString();
    }

    private static int[] trimTrailingZeros(int[] in) {
        int end = in.length;
        while (end > 0 && in[end - 1] == 0) end--;
        return end == in.length ? in : Arrays.copyOf(in, end);
    }
}
