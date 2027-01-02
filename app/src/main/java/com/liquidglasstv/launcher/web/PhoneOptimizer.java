package com.liquidglasstv.launcher.web;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Opens Android's own application details screen only. No shell, root, ADB, DPM mutation,
 * simulated disabling, arbitrary intent, or package-management privilege.
 */
public final class PhoneOptimizer {
    private static final String PREFS = "phone_optimizer_audit";
    private static final String HISTORY = "history", PENDING = "pending";
    private static final int MAX_HISTORY = 64;
    private static final int MATCH_DISABLED = PackageManager.MATCH_DISABLED_COMPONENTS;
    private PhoneOptimizer() {}

    static final class State {
        final String pkg, label;
        final boolean system, enabled, disabledByUser, updated, protectedRuntime, launchable;
        final long version;
        final int enabledSetting;
        final long user;
        State(Context context, PackageManager pm, PackageInfo info, Set<String> protectedPackages) {
            ApplicationInfo ai = info.applicationInfo;
            pkg = info.packageName;
            CharSequence loaded = ai.loadLabel(pm);
            label = loaded == null ? pkg : loaded.toString();
            system = (ai.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
            updated = (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
            int setting = pm.getApplicationEnabledSetting(pkg);
            enabledSetting = setting; user = userSerial(context);
            enabled = ai.enabled && (setting == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                    || setting == PackageManager.COMPONENT_ENABLED_STATE_ENABLED);
            disabledByUser = !enabled && (setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    || setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER);
            version = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
            launchable = pm.getLeanbackLaunchIntentForPackage(pkg) != null || pm.getLaunchIntentForPackage(pkg) != null;
            String[] uidPackages = pm.getPackagesForUid(ai.uid);
            protectedRuntime = user < 0 || protectedPackages.contains(pkg) || ai.uid < 10000
                    || (ai.flags & ApplicationInfo.FLAG_PERSISTENT) != 0
                    || uidPackages == null || uidPackages.length != 1;
        }
    }

    private static final class Protection {
        final Set<String> packages = new HashSet<>();
        boolean complete = true;
    }

    /** Include disabled providers/handlers too, so no alternate or currently disabled HOME can be a candidate. */
    private static Protection protectedPackages(Context context) {
        Protection out = new Protection();
        out.packages.add(context.getPackageName());
        PackageManager pm = context.getPackageManager();
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            for (ResolveInfo resolved : pm.queryIntentActivities(home, MATCH_DISABLED))
                if (resolved.activityInfo != null) out.packages.add(resolved.activityInfo.packageName);
            for (String action : new String[]{
                    "android.service.voice.VoiceInteractionService", "android.speech.RecognitionService",
                    "android.intent.action.TTS_SERVICE", "android.view.InputMethod",
                    "android.accessibilityservice.AccessibilityService", "android.media.tv.TvInputService",
                    "android.service.notification.NotificationListenerService", "android.net.VpnService"
            }) {
                for (ResolveInfo resolved : pm.queryIntentServices(new Intent(action), MATCH_DISABLED))
                    if (resolved.serviceInfo != null) out.packages.add(resolved.serviceInfo.packageName);
            }
            // Default communication/browser handlers, including user-installed role providers, are protected.
            for (Intent role : new Intent[]{new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.invalid")),
                    new Intent(Intent.ACTION_DIAL), new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:123"))}) {
                ResolveInfo resolved = pm.resolveActivity(role, PackageManager.MATCH_DEFAULT_ONLY);
                if (resolved != null && resolved.activityInfo != null) out.packages.add(resolved.activityInfo.packageName);
            }
            DevicePolicyManager dpm = context.getSystemService(DevicePolicyManager.class);
            if (dpm != null) {
                List<ComponentName> admins = dpm.getActiveAdmins();
                if (admins != null) for (ComponentName admin : admins) out.packages.add(admin.getPackageName());
            }
        } catch (RuntimeException denied) { out.complete = false; }
        return out;
    }

    /** Public Android API: durable serial of this app's current user, never a hard-coded user 0. */
    private static long userSerial(Context context) {
        try {
            android.os.UserManager manager = context.getSystemService(android.os.UserManager.class);
            return manager == null ? -1L : manager.getSerialNumberForUser(android.os.Process.myUserHandle());
        } catch (RuntimeException denied) { return -1L; }
    }

    private static PackageInfo packageInfo(PackageManager pm, String id) throws PackageManager.NameNotFoundException {
        if (Build.VERSION.SDK_INT >= 33)
            return pm.getPackageInfo(id, PackageManager.PackageInfoFlags.of(MATCH_DISABLED));
        return pm.getPackageInfo(id, MATCH_DISABLED);
    }

    /** Re-check live Android role protections and inventory before any ADB mutation. */
    static State safeAdbState(Context context, String id) throws Exception {
        if (!AdbOptimizerPolicy.candidate(id)) throw new IllegalArgumentException("Protected package");
        PackageManager pm = context.getPackageManager();
        Protection protection = protectedPackages(context);
        State state = new State(context, pm, packageInfo(pm, id), protection.packages);
        if (OptimizerPolicy.classify(id, state.system, state.protectedRuntime, protection.complete)
                != OptimizerPolicy.Group.RECOMMENDED || state.updated || state.user < 0)
            throw new IllegalArgumentException("Package not safely verified");
        return state;
    }

    public static byte[] snapshot(Context context) throws Exception {
        PackageManager pm = context.getPackageManager();
        Protection protection = protectedPackages(context);
        List<PackageInfo> packages = Build.VERSION.SDK_INT >= 33
                ? pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(MATCH_DISABLED))
                : pm.getInstalledPackages(MATCH_DISABLED);
        List<State> states = new ArrayList<>();
        for (PackageInfo pkg : packages) {
            if (pkg.applicationInfo == null) continue;
            try { states.add(new State(context, pm, pkg, protection.packages)); }
            catch (RuntimeException unavailable) { /* unavailable packages cannot be acted on */ }
        }
        states.sort(Comparator.comparing(s -> s.label, String.CASE_INSENSITIVE_ORDER));
        JSONArray recommended = new JSONArray(), manual = new JSONArray(), protectedList = new JSONArray(), userApps = new JSONArray();
        for (State state : states) {
            OptimizerPolicy.Group group = state.system
                    ? OptimizerPolicy.classify(state.pkg, true, state.protectedRuntime, protection.complete)
                    : OptimizerPolicy.classifyUser(state.pkg, false, state.protectedRuntime, protection.complete, state.launchable);
            JSONObject json = new JSONObject().put("package", state.pkg).put("label", state.label)
                    .put("enabled", state.enabled).put("updated", state.updated)
                    .put("version", state.version).put("user", state.user);
            JSONArray actions = new JSONArray();
            for (OptimizerPolicy.Action action : OptimizerPolicy.Action.values()) {
                if (OptimizerPolicy.mayOpen(group, action, state.enabled, state.disabledByUser, state.updated, true))
                    actions.put(action.name().toLowerCase(java.util.Locale.ROOT));
            }
            json.put("actions", actions);
            switch (group) {
                case RECOMMENDED: recommended.put(json); break;
                case MANUAL: manual.put(json); break;
                case USER: userApps.put(json); break;
                default: protectedList.put(json);
            }
        }
        return bytes(new JSONObject().put("mode", "manual_system_card").put("adbConnected", false)
                .put("checksComplete", protection.complete).put("recommended", recommended)
                .put("manual", manual).put("protected", protectedList).put("userApps", userApps)
                .put("pending", pending(context)).put("history", history(context)));
    }

    /** Called on the activity thread after paired HTTP session and foreground checks. */
    public static synchronized byte[] openCard(Activity activity, SharedPreferences launcherPrefs, String body) throws Exception {
        JSONObject request;
        try { request = new JSONObject(body); }
        catch (JSONException invalid) { throw new IllegalArgumentException(invalid); }
        if (request.length() != 3 || !(request.opt("package") instanceof String)
                || !(request.opt("action") instanceof String) || !Boolean.TRUE.equals(request.opt("confirm")))
            throw new IllegalArgumentException("Exact package, action and confirmation required");
        String id = request.getString("package");
        OptimizerPolicy.Action action = OptimizerPolicy.action(request.getString("action"));
        // Untrusted input never reaches an intent or package lookup unless it exactly matches the allowlist.
        if (action == OptimizerPolicy.Action.UNINSTALL ? !OptimizerPolicy.validPackageId(id)
                : !OptimizerPolicy.exactCandidate(id)) throw new IllegalArgumentException("Package not allowed");
        if (pending(activity) != JSONObject.NULL) throw new IllegalStateException("Return from previous system card");
        PackageManager pm = activity.getPackageManager();
        Protection protection = protectedPackages(activity);
        State state;
        try { state = new State(activity, pm, packageInfo(pm, id), protection.packages); }
        catch (PackageManager.NameNotFoundException absent) { throw new IllegalArgumentException("Package absent", absent); }
        OptimizerPolicy.Group group = state.system
                ? OptimizerPolicy.classify(id, true, state.protectedRuntime, protection.complete)
                : OptimizerPolicy.classifyUser(id, false, state.protectedRuntime, protection.complete, state.launchable);
        if (!OptimizerPolicy.mayOpen(group, action, state.enabled, state.disabledByUser, state.updated, true))
            throw new IllegalArgumentException("Action unavailable for current package state");

        Intent intent = trustedDetailsIntent(pm, id);
        JSONObject event = new JSONObject().put("id", UUID.randomUUID().toString())
                .put("package", id).put("label", state.label)
                .put("action", action.name().toLowerCase(java.util.Locale.ROOT))
                .put("time", System.currentTimeMillis()).put("beforeEnabled", state.enabled)
                .put("beforeUpdated", state.updated).put("beforeVersion", state.version)
                .put("beforeEnabledSetting", state.enabledSetting).put("beforeUser", state.user)
                .put("beforeSystem", state.system).put("result", "waiting");
        JSONObject metadata = new JSONObject().put("package", id)
                .put("action", event.getString("action")).put("enabled", state.enabled)
                .put("updated", state.updated).put("version", state.version)
                .put("enabledSetting", state.enabledSetting).put("user", state.user);
        JSONObject backup = WebBackupStore.captureBefore(activity, launcherPrefs, "system", metadata);
        event.put("backupId", backup.getString("id"));
        if (!writeEvent(activity, event, true)) throw new IOException("Unable to record reversible action");
        try {
            activity.startActivity(intent);
        } catch (RuntimeException unavailable) {
            finish(activity, event, "failed_to_open", null);
            throw new IOException("Android app info unavailable", unavailable);
        }
        return bytes(new JSONObject().put("status", "opened").put("package", id).put("backup", backup));
    }

    private static Intent trustedDetailsIntent(PackageManager pm, String packageId) throws IOException {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageId, null));
        ResolveInfo resolved = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        if (resolved == null || resolved.activityInfo == null || resolved.activityInfo.applicationInfo == null
                || !resolved.activityInfo.exported) throw new IOException("System app info not available");
        String handler = resolved.activityInfo.packageName;
        boolean knownSettings = "com.android.settings".equals(handler) || "com.android.tv.settings".equals(handler)
                || "com.google.android.tv.settings".equals(handler);
        boolean platformSigned = !knownSettings && !"android".equals(handler)
                && pm.checkSignatures("android", handler) == PackageManager.SIGNATURE_MATCH;
        if ((resolved.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0
                || !knownSettings && !platformSigned)
            throw new IOException("No trusted settings handler");
        return intent.setComponent(new ComponentName(handler, resolved.activityInfo.name));
    }

    /** Invoked when the launcher resumes. Record actual observed Android state, not the requested action. */
    public static synchronized void reconcileOnResume(Context context) {
        Object value = pending(context);
        if (!(value instanceof JSONObject)) return;
        JSONObject event = (JSONObject) value;
        try {
            String id = event.getString("package");
            OptimizerPolicy.Action action = OptimizerPolicy.action(event.getString("action"));
            if (action == OptimizerPolicy.Action.UNINSTALL
                    ? !OptimizerPolicy.validPackageId(id) || event.optBoolean("beforeSystem", true)
                    : !OptimizerPolicy.exactCandidate(id)) { finish(context, event, "unknown", null); return; }
            if (event.has("beforeUser") && event.getLong("beforeUser") != userSerial(context)) {
                finish(context, event, "unknown", null); return;
            }
            PackageManager pm = context.getPackageManager();
            State state;
            try { state = new State(context, pm, packageInfo(pm, id), new HashSet<>()); }
            catch (PackageManager.NameNotFoundException absent) {
                finish(context, event, action == OptimizerPolicy.Action.UNINSTALL ? "not_installed_observed" : "unknown", null);
                return;
            }
            String result = OptimizerPolicy.observedResult(action,
                    event.getBoolean("beforeEnabled"), state.enabled, event.getLong("beforeVersion"),
                    state.version, event.getBoolean("beforeUpdated"), state.updated);
            finish(context, event, result, state);
        } catch (Exception unknown) {
            try { finish(context, event, "unknown", null); } catch (JSONException ignored) { }
        }
    }

    private static void finish(Context context, JSONObject event, String result, State state) throws JSONException {
        event.put("result", result).put("checkedAt", System.currentTimeMillis());
        if (state != null) {
            event.put("afterEnabled", state.enabled).put("afterVersion", state.version).put("afterUpdated", state.updated)
                    .put("afterEnabledSetting", state.enabledSetting).put("afterUser", state.user);
        }
        writeEvent(context, event, false);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
    private static Object pending(Context context) {
        try {
            String raw = prefs(context).getString(PENDING, "");
            return raw.isEmpty() ? JSONObject.NULL : new JSONObject(raw);
        } catch (RuntimeException | JSONException bad) { return JSONObject.NULL; }
    }
    private static JSONArray history(Context context) {
        try { return new JSONArray(prefs(context).getString(HISTORY, "[]")); }
        catch (RuntimeException | JSONException bad) { return new JSONArray(); }
    }
    private static boolean writeEvent(Context context, JSONObject event, boolean awaiting) {
        JSONArray before = history(context), next = new JSONArray();
        next.put(event);
        for (int i = 0; i < before.length() && next.length() < MAX_HISTORY; i++) {
            JSONObject item = before.optJSONObject(i);
            if (item != null && !event.optString("id").equals(item.optString("id"))) next.put(item);
        }
        SharedPreferences.Editor edit = prefs(context).edit().putString(HISTORY, next.toString());
        if (awaiting) edit.putString(PENDING, event.toString()); else edit.remove(PENDING);
        return edit.commit();
    }
    private static byte[] bytes(JSONObject json) { return json.toString().getBytes(StandardCharsets.UTF_8); }
}
