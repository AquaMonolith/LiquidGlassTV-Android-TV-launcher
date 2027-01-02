package com.liquidglasstv.launcher.web;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import com.liquidglasstv.launcher.R;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.Socket;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Supplier;

/** Explicit legacy ADB authorization for one already-paired web session on the same TV. */
final class AdbOptimizer implements AutoCloseable {
    private static final String STORE="adb_reversible_journal_v1";
    private static final String[] PACKAGES={"com.google.android.feedback","com.miui.tv.analytics"};
    private final Activity activity;
    private final Context context;
    private final SharedPreferences preferences, journal;
    private final Supplier<Boolean> live, visible;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"adb-optimizer");t.setDaemon(true);return t;
    });
    private volatile boolean closed=false;
    private final AdbOperation operation=new AdbOperation();
    private volatile String status="idle", nonce=UUID.randomUUID().toString();
    private volatile LegacyAdb adb;
    private volatile JSONObject prepared;
    private volatile long preparedAt;
    private volatile Socket socket;
    // Access only on main thread.
    private AlertDialog dialog;
    AdbOptimizer(Activity activity, SharedPreferences prefs, Supplier<Boolean> live, Supplier<Boolean> visible) {
        this.activity=activity;context=activity.getApplicationContext();preferences=prefs;
        journal=context.getSharedPreferences(STORE,Context.MODE_PRIVATE);
        this.live=live;this.visible=visible;
    }
    private boolean supported(){
        return AdbOptimizerPolicy.supported(Build.MODEL,Build.DEVICE,Build.VERSION.SDK_INT,Build.DISPLAY,Build.MANUFACTURER);
    }
    private boolean open(){return !closed&&live.get();}
    private boolean mainVisible(){return open()&&!activity.isFinishing()&&!activity.isDestroyed()&&visible.get();}
    private boolean foreground() throws Exception {
        FutureTask<Boolean> task=new FutureTask<>(this::mainVisible);main.post(task);
        try{return task.get(2,TimeUnit.SECONDS);}finally{task.cancel(false);}
    }
    synchronized byte[] snapshot() throws Exception {
        JSONArray packages=new JSONArray();
        boolean blocked=operation.busy()||operation.otherMutation();
        for(String pkg:PACKAGES)try{
            PhoneOptimizer.State state=PhoneOptimizer.safeAdbState(context,pkg);
            JSONObject previous=record(pkg);
            boolean matching=matches(previous,state);
            packages.put(new JSONObject().put("package",pkg).put("label",state.label)
                    .put("enabled",state.enabled).put("enabledSetting",state.enabledSetting)
                    .put("canDisable",supported()&&state.user==0&&adb!=null&&!blocked&& (previous==null||matching&&previous.optInt("setting")==state.enabledSetting)&&state.enabled
                            &&AdbOptimizerPolicy.reversibleBefore(state.enabledSetting))
                    .put("canRestore",supported()&&state.user==0&&adb!=null&&!blocked&&matching
                            &&state.enabledSetting==3)
                    .put("journal",previous!=null));
        }catch(Exception unsafe){ /* On incomplete inventory, offer no action. */ }
        JSONObject plan=prepared;
        return WebBackupStore.bytes(new JSONObject().put("model",Build.MODEL).put("firmware",Build.DISPLAY)
                .put("sdk",Build.VERSION.SDK_INT).put("supported",supported()).put("connected",adb!=null)
                .put("busy",blocked).put("status",!operation.busy()&&blocked?"operation_pending":status).put("nonce",nonce).put("packages",packages)
                .put("prepared",plan==null?JSONObject.NULL:plan));
    }
    synchronized byte[] request(String body) throws Exception{
        JSONObject req;try{req=new JSONObject(body);}catch(Exception invalid){throw new IllegalArgumentException("Invalid request",invalid);}
        if(!(req.opt("action") instanceof String)||!(req.opt("nonce") instanceof String))
            throw new IllegalArgumentException("Invalid action");
        String action=req.optString("action");
        if(!open()||!Boolean.TRUE.equals(req.opt("confirm"))||!nonce.equals(req.optString("nonce")))
            throw new IllegalArgumentException("Fresh confirmation required");
        if("disconnect".equals(action)&&req.length()==3) {
            if(operation.disconnectPending()||!operation.busy()&&operation.otherMutation())throw new IllegalArgumentException("Disconnect or package operation already pending");
            requestDisconnect();
            main.post(()->{if(dialog!=null){dialog.dismiss();dialog=null;}});return snapshot();
        }
        if(!supported()||operation.busy()||operation.otherMutation())throw new IllegalArgumentException("Unsupported or busy");
        if("prepare_disable".equals(action)||"prepare_restore".equals(action)){
            if(req.length()!=4||!(req.opt("package") instanceof String)||adb==null)throw new IllegalArgumentException("Connect first");
            String pkg=req.optString("package"), operation=action.substring(8);
            PhoneOptimizer.State before=eligibility(pkg,operation);
            JSONObject meta=metadata(pkg,operation,before);
            JSONObject backup=WebBackupStore.captureBefore(context,preferences,"system",meta);
            prepared=new JSONObject().put("kind","liquidglasstv-adb-state-copy").put("schema",1)
                    .put("package",pkg).put("action",operation).put("fingerprint",Build.FINGERPRINT)
                    .put("model",Build.MODEL).put("firmware",Build.DISPLAY).put("sdk",Build.VERSION.SDK_INT)
                    .put("user",before.user).put("androidUserId",0).put("version",before.version)
                    .put("enabled",before.enabled).put("setting",before.enabledSetting)
                    .put("originalSetting","restore".equals(operation)?record(pkg).getInt("setting"):before.enabledSetting)
                    .put("launcherBackup",backup);
            preparedAt=System.nanoTime();nonce=UUID.randomUUID().toString();status="prepared";
            return snapshot();
        }
        if("connect".equals(action)){
            if(req.length()!=3||adb!=null)throw new IllegalArgumentException("Already connected");
        }else if(!("disable".equals(action)||"restore".equals(action))||req.length()!=4
                ||!(req.opt("package") instanceof String)||!AdbOptimizerPolicy.candidate(req.optString("package"))||adb==null){
            throw new IllegalArgumentException("Invalid action");
        }
        final String pkg=req.optString("package");
        final JSONObject plan=prepared;
        if(!"connect".equals(action)){
            PhoneOptimizer.State state=eligibility(pkg,action);
            if(plan==null||System.nanoTime()-preparedAt>120_000_000_000L
                    ||!pkg.equals(plan.optString("package"))||!action.equals(plan.optString("action"))
                    ||!samePlan(plan,state))throw new IllegalArgumentException("Fresh state copy required");
        }
        prepared=null;
        final String ticket=UUID.randomUUID().toString();
        nonce=ticket;operation.begin();status="confirm_tv";
        if("connect".equals(action)){
            status="preparing_key";
            worker.execute(()->{
                try{
                    LegacyAdb.Identity identity=LegacyAdb.Identity.create();
                    synchronized(this){
                        if(active(ticket)){status="confirm_tv";main.post(()->confirmOnTv(ticket,action,pkg,plan,identity));}
                    }
                }catch(Exception failure){finish(ticket,"error");}
            });
        }else main.post(()->confirmOnTv(ticket,action,pkg,plan,null));
        return snapshot();
    }
    private boolean active(String ticket){return open()&&ticket.equals(nonce)&&operation.active();}
    private synchronized boolean startWorking(String ticket){
        if(!active(ticket)||!mainVisible()||!operation.beginWork())return false;
        status="working";return true;
    }
    private void confirmOnTv(String ticket,String action,String pkg,JSONObject plan,LegacyAdb.Identity identity) {
        if(!active(ticket)||!mainVisible()){finish(ticket,"cancelled");return;}
        String message="connect".equals(action)?activity.getString(R.string.adb_connect_warning,identity.fingerprint)
                :activity.getString("disable".equals(action)?R.string.adb_disable_warning:R.string.adb_restore_warning,pkg);
        dialog=new AlertDialog.Builder(activity).setTitle(R.string.adb_title).setMessage(message)
                .setNegativeButton(android.R.string.cancel,(d,w)->finish(ticket,"cancelled"))
                .setPositiveButton(android.R.string.ok,(d,w)->{
                    if(startWorking(ticket)) {
                        try {worker.execute(()->perform(ticket,action,pkg,plan,identity));}
                        catch(RejectedExecutionException closed){finish(ticket,"cancelled");}
                    } else finish(ticket,"cancelled");
                }).setOnCancelListener(d->finish(ticket,"cancelled")).create();
        AlertDialog current=dialog;
        current.setOnDismissListener(d->{if(dialog==current)dialog=null;});
        current.show();current.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
        main.postDelayed(()->{if(active(ticket)&&"confirm_tv".equals(status)&&dialog!=null){
            dialog.dismiss();finish(ticket,"cancelled");}},30000);
    }
    private void perform(String ticket,String action,String pkg,JSONObject plan,LegacyAdb.Identity identity){
        try {
            if(!active(ticket)||!foreground())throw new IOException("Session ended");
            if("connect".equals(action)) {
                Socket local=new Socket();socket=local;
                if(!active(ticket)){local.close();throw new IOException("Session ended");}
                LegacyAdb connected=LegacyAdb.connect(local,identity);
                verify(connected);
                synchronized(this){
                    if(!active(ticket)){connected.close();throw new IOException("Session ended");}
                    adb=connected;
                }
                finish(ticket,"connected");return;
            }
            LegacyAdb transport=adb;
            if(transport==null)throw new IOException("Disconnected");
            verify(transport);
            PhoneOptimizer.State state=eligibility(pkg,action);
            if(!samePlan(plan,state))throw new IOException("Prepared state changed");
            JSONObject prior=record(pkg);
            int next="disable".equals(action)?3:prior.getInt("setting");
            AdbMutationGuard.execute(
                ()->{if(!active(ticket)||!foreground())throw new IOException("Session ended");},
                ()->{
                    // Synchronously save launcher settings and original package state before PM command.
                    JSONObject meta=metadata(pkg,action,state);
                    JSONObject backup=WebBackupStore.captureBefore(context,preferences,"system",meta);
                    if("disable".equals(action)&&prior==null){
                        JSONObject entry=new JSONObject().put("package",pkg).put("firmware",Build.FINGERPRINT)
                                .put("version",state.version).put("user",state.user).put("setting",state.enabledSetting)
                                .put("backupId",backup.getString("id"));
                        if(!journal.edit().putString(pkg,entry.toString()).commit())
                            throw new IOException("Journal not saved");
                    }
                },
                ()->{
                    verify(transport);
                    PhoneOptimizer.State fresh=PhoneOptimizer.safeAdbState(context,pkg);
                    if(!supported()||fresh.version!=state.version||fresh.user!=state.user
                            ||fresh.enabledSetting!=state.enabledSetting||fresh.enabled!=state.enabled
                            ||!matches(record(pkg),fresh))throw new IOException("Package state changed");
                },
                ()->{
                    synchronized(this){
                        if(!active(ticket)||!operation.beginMutation())throw new IOException("Session ended");
                    }
                    // Disconnect can no longer close the socket or clear busy while this command
                    // may be executing. Verify package state (or retain an ambiguous journal).
                    transport.change(pkg,next);
                },
                ()->{
                    PhoneOptimizer.State after=PhoneOptimizer.safeAdbState(context,pkg);
                    if(after.enabledSetting!=next||after.enabled!=(next!=3)||!matches(record(pkg),after))
                        throw new IOException("Change not verified");
                },
                ()->{
                    if("restore".equals(action)&&!journal.edit().remove(pkg).commit())
                        throw new IOException("Journal retained");
                    finish(ticket,"disable".equals(action)?"disabled":"restored");
                });
        }catch(Exception failure){
            // Never report success after an ambiguous error. Retain all durable records for recovery.
            disconnect();finish(ticket,"error");
        }
    }
    private static JSONObject metadata(String pkg,String action,PhoneOptimizer.State state)throws Exception{
        return new JSONObject().put("package",pkg).put("action",action)
                .put("enabled",state.enabled).put("updated",state.updated).put("version",state.version)
                .put("enabledSetting",state.enabledSetting).put("user",state.user);
    }
    private boolean samePlan(JSONObject plan,PhoneOptimizer.State state){
        return plan!=null&&state.pkg.equals(plan.optString("package"))&&Build.FINGERPRINT.equals(plan.optString("fingerprint"))
                &&state.version==plan.optLong("version",-1)&&state.user==plan.optLong("user",-1)
                &&state.enabledSetting==plan.optInt("setting",-1)&&state.enabled==plan.optBoolean("enabled",!state.enabled);
    }
    private void verify(LegacyAdb transport)throws Exception{
        if(!supported()||!"1".equals(transport.secure())||!"2000".equals(transport.uid())
                ||!"0".equals(transport.currentUser())||!Build.FINGERPRINT.equals(transport.fingerprint()))
            throw new IOException("Unverified local shell, firmware or user");
    }
    private JSONObject record(String pkg)throws Exception {
        String stored=journal.getString(pkg,null);return stored==null?null:new JSONObject(stored);
    }
    private boolean matches(JSONObject previous,PhoneOptimizer.State state){
        return previous!=null&&state.pkg.equals(previous.optString("package"))
                &&Build.FINGERPRINT.equals(previous.optString("firmware"))
                &&state.version==previous.optLong("version",-1)&&state.user==previous.optLong("user",-1)
                &&AdbOptimizerPolicy.reversibleBefore(previous.optInt("setting",-1));
    }
    private PhoneOptimizer.State eligibility(String pkg,String action)throws Exception{
        PhoneOptimizer.State state=PhoneOptimizer.safeAdbState(context,pkg);JSONObject old=record(pkg);
        if(!supported()||state.user!=0||("disable".equals(action)?
                old!=null&&(!matches(old,state)||old.optInt("setting")!=state.enabledSetting)||!state.enabled
                ||!AdbOptimizerPolicy.reversibleBefore(state.enabledSetting)
                : !matches(old,state)||state.enabledSetting!=3))
            throw new IllegalArgumentException("Not safely reversible");
        return state;
    }
    private synchronized void finish(String ticket,String result){
        if(!ticket.equals(nonce))return;
        boolean end=closed||operation.disconnectPending();
        status=operation.finish(result);
        if(end)disconnect();
        nonce=UUID.randomUUID().toString();
    }
    /** Called with the session lock, shared with the mutation boundary. */
    private synchronized void requestDisconnect(){
        prepared=null;
        AdbOperation.Disconnect action=operation.requestDisconnect();
        if(action==AdbOperation.Disconnect.IMMEDIATE){
            nonce=UUID.randomUUID().toString();disconnect();status="disconnected";
        }else{
            // A read-only / connection step can be interrupted immediately, but it remains busy
            // until the worker returns. Never close an authenticated socket during a PM call.
            if(action==AdbOperation.Disconnect.CANCEL_WORKER)disconnect();
            status="disconnecting";
        }
    }
    private synchronized void disconnect(){
        adb=null;
        Socket old=socket;socket=null;
        if(old!=null)try{old.close();}catch(IOException ignored){}
    }
    @Override public synchronized void close(){
        closed=true;requestDisconnect();
        // Let any queued/running worker finish cancellation or verify an in-flight PM call.
        worker.shutdown();main.post(()->{if(dialog!=null)dialog.dismiss();});
    }
}
