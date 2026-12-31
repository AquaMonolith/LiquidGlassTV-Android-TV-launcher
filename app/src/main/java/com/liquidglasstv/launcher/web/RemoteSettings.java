package com.liquidglasstv.launcher.web;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.util.function.Consumer;

/** UI-defined whitelist. No client input is a raw preferences key or command. */
public final class RemoteSettings {
    private static final class Field {
        final JSONObject json;
        final Setter setter;
        Field(JSONObject json, Setter setter) { this.json = json; this.setter = setter; }
    }
    private interface Setter { void set(Object value) throws JSONException; }
    private final SharedPreferences prefs;
    private final Map<String, Field> fields = new LinkedHashMap<>();
    private String group = "", category = "";
    private Runnable beforeWrite = () -> {};
    public RemoteSettings(SharedPreferences prefs) { this.prefs = prefs; }
    public RemoteSettings category(String label) { category = label; return this; }
    public RemoteSettings group(String label) { group = label; return this; }

    /** Optional presentation-only explanation for a field already in the whitelist. */
    public RemoteSettings hint(String key, String explanation) {
        Field field = SettingValues.knownField(fields, key);
        try { field.json.put("hint", explanation); }
        catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        return this;
    }

    private JSONObject field(String key, String label, String type, Object value) {
        try {
            return new JSONObject().put("id", key).put("label", label).put("group", group)
                    .put("category", category).put("type", type).put("value", value);
        } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
    }

    private void add(String key, JSONObject json, Setter setter) {
        if (fields.put(key, new Field(json, setter)) != null) throw new IllegalStateException("Duplicate field");
    }
    private void changed(Runnable action) { if (action != null) action.run(); }

    public RemoteSettings toggle(String key, String label, boolean def, Runnable action) {
        add(key, field(key, label, "boolean", prefs.getBoolean(key, def)), value -> {
            boolean next = SettingValues.bool(value); beforeWrite.run();
            prefs.edit().putBoolean(key, next).apply(); changed(action);
        });
        return this;
    }

    public RemoteSettings range(String key, String label, int def, int min, int max,
                                String suffix, Runnable action) {
        return range(key, label, def, min, max, 1, suffix, action);
    }

    public RemoteSettings range(String key, String label, int def, int min, int max,
                                int step, String suffix, Runnable action) {
        if (step < 1 || min > max) throw new IllegalArgumentException();
        JSONObject json = field(key, label, "range", Math.max(min, Math.min(max, prefs.getInt(key, def))));
        try { json.put("min", min).put("max", max).put("step", step).put("suffix", suffix); }
        catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        add(key, json, value -> {
            int n = SettingValues.range(value, min, max, step);
            beforeWrite.run(); prefs.edit().putInt(key, n).apply(); changed(action);
        });
        return this;
    }

    public RemoteSettings choices(String key, String label, Object def, Object[] values,
                                  String[] labels, boolean wallpaper, Runnable action) {
        if (values.length == 0 || values.length != labels.length) throw new IllegalArgumentException();
        Object saved = def instanceof Integer ? prefs.getInt(key, (Integer) def)
                : prefs.getString(key, (String) def);
        JSONArray options = new JSONArray();
        boolean found = false;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(saved)) found = true;
            try { options.put(new JSONObject().put("value", values[i]).put("label", labels[i])); }
            catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        }
        JSONObject json = field(key, label, wallpaper ? "wallpaper" : "choice", found ? saved : def);
        try { json.put("options", options); }
        catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        add(key, json, value -> {
            Object allowed = SettingValues.choice(values, value);
            beforeWrite.run();
            SharedPreferences.Editor edit = prefs.edit();
            if (allowed instanceof Integer) edit.putInt(key, (Integer) allowed);
            else edit.putString(key, (String) allowed);
            edit.apply(); changed(action);
        });
        return this;
    }

    public <T> RemoteSettings multiple(String id, String label, List<T> selected, T[] values,
                                       String[] labels, boolean wallpaper, Consumer<List<T>> save) {
        if (values.length != labels.length) throw new IllegalArgumentException();
        JSONArray options = new JSONArray();
        for (int i = 0; i < values.length; i++) {
            try { options.put(new JSONObject().put("value", values[i]).put("label", labels[i])); }
            catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        }
        JSONArray selection = new JSONArray();
        for (T item : selected) selection.put(item);
        JSONObject json = field(id, label, wallpaper ? "multiwallpaper" : "multiple", selection);
        try { json.put("options", options); }
        catch (JSONException impossible) { throw new IllegalStateException(impossible); }
        add(id, json, value -> {
            if (!(value instanceof JSONArray)) throw new IllegalArgumentException();
            JSONArray array = (JSONArray) value;
            if (array.length() > values.length) throw new IllegalArgumentException();
            List<Object> next = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) next.add(array.get(i));
            List<T> allowed = SettingValues.multiple(values, next);
            beforeWrite.run(); save.accept(allowed);
        });
        return this;
    }

    public JSONArray snapshot() {
        JSONArray array = new JSONArray();
        for (Field field : fields.values()) array.put(field.json);
        return array;
    }

    public void update(String body, Runnable backup) {
        if (backup == null) throw new IllegalArgumentException("Backup required");
        beforeWrite = backup;
        try {
            JSONObject json = new JSONObject(body);
            if (json.length() != 2 || !(json.opt("id") instanceof String) || !json.has("value")) {
                throw new IllegalArgumentException();
            }
            String id = json.getString("id");
            Field field = SettingValues.knownField(fields, id);
            if (!BackupPolicy.keys().contains(id)) throw new IllegalArgumentException("Setting not covered by backup");
            field.setter.set(json.get("value"));
        } catch (JSONException invalid) { throw new IllegalArgumentException(invalid); }
        finally { beforeWrite = () -> {}; }
    }
}
