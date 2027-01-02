package com.liquidglasstv.launcher.update;

/** Pure decisions used by both the release screen and foreground periodic checker. */
public final class UpdateCheckPolicy {
    public static final long INTERVAL_MS = 60L * 60L * 1000L;
    public enum Status { UNKNOWN, CHECKING, DOWNLOADING, LATEST, AVAILABLE, ERROR }

    private UpdateCheckPolicy() {}

    public static long delayUntilDue(long now, long lastAttempt) {
        if (lastAttempt <= 0L || now < lastAttempt) return 0L;
        return Math.max(0L, INTERVAL_MS - (now - lastAttempt));
    }

    public static boolean isNewer(String version, int code, String installed, long installedCode) {
        return code > 0 ? code > installedCode
                : Version.parse(version).isValid() && Version.parse(version).isNewerThan(Version.parse(installed));
    }

    /** Only explicit JSON booleans false and a conventional numeric launcher tag are stable. */
    public static boolean isStableRelease(String version, Object draft, Object prerelease) {
        return Boolean.FALSE.equals(draft) && Boolean.FALSE.equals(prerelease)
                && com.liquidglasstv.updatecore.BridgeContract.validVersion(version);
    }

    public static boolean validDownload(String url, String sha256) {
        return url != null && url.startsWith("https://")
                && sha256 != null && sha256.matches("[0-9a-fA-F]{64}");
    }

    public static Status classify(String version, int code, String installed, long installedCode,
                                  String url, String sha256) {
        if (code <= 0 && !Version.parse(version).isValid()) return Status.ERROR;
        if (!isNewer(version, code, installed, installedCode)) return Status.LATEST;
        // A release which cannot be downloaded and verified is not an authoritative update result.
        return version != null && !version.trim().isEmpty() && validDownload(url, sha256)
                ? Status.AVAILABLE : Status.ERROR;
    }

    public static boolean badgeAfter(Status status, boolean confirmedBefore) {
        if (status == Status.AVAILABLE) return true;
        if (status == Status.LATEST) return false;
        return confirmedBefore;
    }
}
