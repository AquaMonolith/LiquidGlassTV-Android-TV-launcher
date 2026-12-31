package com.liquidglasstv.updatecore;

/** Exact package, release naming and permission contract shared by both APKs. */
public final class BridgeContract {
    public static final String LAUNCHER = "com.liquidglasstv.launcher";
    public static final String HELPER = "com.liquidglasstv.updater";
    public static final String START_PERMISSION = HELPER + ".permission.START_UPDATE";
    public static final String AUTHORITY = HELPER + ".bridge";
    public static final String TICKET = "launch_ticket";
    public static final String ACTION_UPDATE = HELPER + ".action.UPDATE";
    public static final String HELPER_ACTIVITY = HELPER + ".UpdateActivity";
    public static final String SIGNER_SHA256 = "ef92e2e60bf6fb1191ee82c23789ca4e41790aa3fe059053561386f318e1db21";
    public static final String REPOSITORY = "AquaMonolith/LiquidGlassTV-Android-TV-launcher";
    public static final int HELPER_CODE = 2;
    public static final String HELPER_VERSION = "2.0";
    public static final String HELPER_TAG = "updater-2";
    public static final String HELPER_ASSET = "LiquidGlassTV_Update_2.apk";
    public static final String VERSION = "expected_version";
    public static final String CODE = "expected_code";
    public static final String URL = "expected_url";
    public static final String SHA = "expected_sha256";
    public static final String SIZE = "expected_size";
    public static final long MAX_BYTES = 200L * 1024L * 1024L;
    private BridgeContract() {}
    /** Version 1 uses the same protected handoff protocol. It can keep working
     * until the person explicitly installs the newer visual companion. */
    public static boolean outdatedHelperVersion(long code, String version) {
        return exactVersion(1, "1.0", code, version);
    }
    public static boolean compatibleHelperVersion(long code, String version) {
        return outdatedHelperVersion(code, version) || exactVersion(HELPER_CODE, HELPER_VERSION, code, version);
    }
    public static boolean validVersion(String version) {
        return version != null && version.matches("[0-9]+\\.[0-9]+(?:\\.[0-9]+)?");
    }
    public static String launcherAsset(String version) {
        return validVersion(version) ? "LiquidGlassTV_" + version + ".apk" : null;
    }
    public static String launcherUrl(String version) {
        String asset = launcherAsset(version);
        return asset == null ? null : "https://github.com/" + REPOSITORY + "/releases/download/" + version + "/" + asset;
    }
    public static String helperUrl() {
        return "https://github.com/" + REPOSITORY + "/releases/download/" + HELPER_TAG + "/" + HELPER_ASSET;
    }
    public static boolean validDigest(String sha) {
        return sha != null && sha.matches("[0-9a-fA-F]{64}");
    }
    public static boolean validRequest(String version, long code, String url, String sha, long size, long installedCode) {
        String expected = launcherUrl(version);
        return expected != null && expected.equals(url) && code > installedCode && validDigest(sha)
                && size > 0L && size <= MAX_BYTES;
    }
    public static boolean exactVersion(long expectedCode, String expectedVersion, long code, String version) {
        return expectedCode > 0 && code == expectedCode && expectedVersion != null && expectedVersion.equals(version);
    }
}
