package com.liquidglasstv.launcher.web;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * Bounded, app-private, synchronous pre-mutation snapshots. A failed durable write blocks the change.
 * Imported files can restore only explicitly approved launcher preference values, in one commit.
 */
public final class WebBackupStore {
    private static final String STORE="web_backup_v1", HISTORY="history";
    private static final String KIND="liquidglasstv-settings-backup";
    private static final int SCHEMA=1, MAX_HISTORY=12;
    public static final int MAX_FILE_BYTES=48*1024;
    private WebBackupStore(){}

    public static JSONObject captureBefore(Context context,SharedPreferences prefs){
        return captureBefore(context,prefs,"setting",null);
    }

    static synchronized JSONObject captureBefore(Context context,SharedPreferences prefs,String reason,JSONObject system){
        try {
            JSONObject backup=create(prefs,reason,system);
            JSONArray next=new JSONArray().put(backup),old=history(context);
            for(int i=0;i<old.length()&&next.length()<MAX_HISTORY;i++)next.put(old.get(i));
            if(!storage(context).edit().putString(HISTORY,next.toString()).commit())
                throw new IllegalStateException("Backup could not be saved");
            return backup;
        }catch(JSONException bad){throw new IllegalStateException("Backup could not be created",bad);}
    }

    private static JSONObject create(SharedPreferences prefs,String reason,JSONObject system)throws JSONException{
        Map<String,?> all=prefs.getAll();JSONObject values=new JSONObject();JSONArray normalized=new JSONArray();
        for(String key:BackupPolicy.keys()){
            Object raw=all.get(key),value=BackupPolicy.normalized(key,raw);
            if(!java.util.Objects.equals(raw,value))normalized.put(key);
            values.put(key,value==null?JSONObject.NULL:value);
        }
        JSONObject backup=new JSONObject().put("kind",KIND).put("schema",SCHEMA)
                .put("id",UUID.randomUUID().toString()).put("createdAt",System.currentTimeMillis())
                .put("reason",reason).put("settings",values).put("normalized",normalized)
                .put("system",system==null?JSONObject.NULL:system);
        validate(backup);return backup;
    }

    private static SharedPreferences storage(Context context){
        return context.getApplicationContext().getSharedPreferences(STORE,Context.MODE_PRIVATE);
    }
    private static JSONArray history(Context context){
        try{return new JSONArray(storage(context).getString(HISTORY,"[]"));}
        catch(RuntimeException|JSONException invalid){throw new IllegalStateException("Backup history unreadable",invalid);}
    }
    public static synchronized JSONObject latest(Context context){
        JSONArray entries=history(context);
        for(int i=0;i<entries.length();i++){
            JSONObject entry=entries.optJSONObject(i);
            if(entry==null)continue;
            try{validate(entry);return entry;}catch(IllegalArgumentException invalid){}
        }
        return null;
    }
    static JSONObject current(SharedPreferences prefs)throws JSONException{
        return create(prefs,"export",null);
    }
    public static synchronized byte[] list(Context context,SharedPreferences prefs)throws JSONException{
        return bytes(new JSONObject().put("current",current(prefs)).put("history",history(context)));
    }

    public static void validate(JSONObject file){
        try {
            if(file.toString().getBytes(StandardCharsets.UTF_8).length>MAX_FILE_BYTES||file.length()!=8
                    ||!KIND.equals(file.opt("kind"))||!(file.opt("schema") instanceof Integer)
                    ||file.getInt("schema")!=SCHEMA||!(file.opt("id") instanceof String)
                    ||!file.getString("id").matches("[a-f0-9-]{36}")
                    ||!integral(file.opt("createdAt"))||file.getLong("createdAt")<0
                    ||!("setting".equals(file.opt("reason"))||"restore".equals(file.opt("reason"))
                    ||"system".equals(file.opt("reason"))||"export".equals(file.opt("reason")))
                    ||!file.has("system")||!(file.opt("settings") instanceof JSONObject)
                    ||!(file.opt("normalized") instanceof JSONArray))
                throw new IllegalArgumentException("Invalid backup schema");
            JSONArray normalized=file.getJSONArray("normalized");
            if(normalized.length()>BackupPolicy.keys().size())throw new IllegalArgumentException("Invalid normalization notes");
            java.util.HashSet<String> seen=new java.util.HashSet<>();
            for(int i=0;i<normalized.length();i++){
                Object key=normalized.get(i);
                if(!(key instanceof String)||!BackupPolicy.keys().contains(key)||!seen.add((String)key))
                    throw new IllegalArgumentException("Invalid normalization notes");
            }
            JSONObject settings=file.getJSONObject("settings");
            if(settings.length()!=BackupPolicy.keys().size())throw new IllegalArgumentException("Incomplete settings");
            for(String key:BackupPolicy.keys()){
                if(!settings.has(key))throw new IllegalArgumentException("Missing setting");
                Object value=settings.get(key);
                if(!BackupPolicy.allows(key,value==JSONObject.NULL?null:value))throw new IllegalArgumentException("Invalid setting");
            }
            Object system=file.get("system");
            if(system!=JSONObject.NULL){
                if(!(system instanceof JSONObject))throw new IllegalArgumentException("Invalid system record");
                JSONObject record=(JSONObject)system;
                if(record.length()!=7||!(record.opt("package") instanceof String)
                        ||!OptimizerPolicy.validPackageId(record.getString("package"))
                        ||!(record.opt("action") instanceof String)
                        ||!(record.opt("enabled") instanceof Boolean)||!(record.opt("updated") instanceof Boolean)
                        ||!(record.opt("enabledSetting") instanceof Integer)
                        ||record.getInt("enabledSetting")<0||record.getInt("enabledSetting")>4
                        ||!integral(record.opt("version"))||record.getLong("version")<0
                        ||!integral(record.opt("user"))||record.getLong("user")<0)
                    throw new IllegalArgumentException("Invalid system record");
                OptimizerPolicy.action(record.getString("action")); // informational only; never executed on import
            }
        }catch(JSONException invalid){throw new IllegalArgumentException("Invalid backup",invalid);}
    }

    public static synchronized byte[] request(Context context,SharedPreferences prefs,String body,Runnable afterRestore)throws JSONException{
        JSONObject req;
        try{req=new JSONObject(body);}catch(JSONException invalid){throw new IllegalArgumentException("Invalid request",invalid);}
        String action=req.optString("action");
        if("verify".equals(action)&&req.length()==2&&req.opt("backup") instanceof JSONObject){
            JSONObject file=req.getJSONObject("backup");validate(file);
            return bytes(new JSONObject().put("valid",true).put("count",BackupPolicy.keys().size())
                    .put("createdAt",file.getLong("createdAt")).put("normalized",file.getJSONArray("normalized").length())
                    .put("hasSystem",file.get("system")!=JSONObject.NULL));
        }
        if(!"restore".equals(action)||req.length()!=3||!Boolean.TRUE.equals(req.opt("confirm"))
                ||!(req.opt("backup") instanceof JSONObject))throw new IllegalArgumentException("Explicit restore confirmation required");
        JSONObject file=req.getJSONObject("backup");
        return bytes(new JSONObject().put("restored",true)
                .put("backup",restoreSnapshot(context,prefs,file,afterRestore)).put("systemRestored",false));
    }

    /** Caller must have obtained explicit user confirmation before invoking restore. */
    public static synchronized JSONObject restoreSnapshot(Context context,SharedPreferences prefs,JSONObject file,
                                                            Runnable afterRestore)throws JSONException{
        validate(file);
        JSONObject previous=captureBefore(context,prefs,"restore",null);
        SharedPreferences.Editor edit=prefs.edit();JSONObject values=file.getJSONObject("settings");
        for(String key:BackupPolicy.keys()){
            Object value=values.get(key);
            if(value==JSONObject.NULL)edit.remove(key);
            else if(value instanceof Boolean)edit.putBoolean(key,(Boolean)value);
            else if(value instanceof String)edit.putString(key,(String)value);
            else if(BackupPolicy.isLong(key))edit.putLong(key,((Number)value).longValue());
            else edit.putInt(key,((Number)value).intValue());
        }
        if(!edit.commit())throw new IllegalStateException("Settings restore failed");
        afterRestore.run();
        return previous;
    }
    private static boolean integral(Object value){return value instanceof Integer||value instanceof Long;}
    static byte[] bytes(JSONObject json){return json.toString().getBytes(StandardCharsets.UTF_8);}
}
