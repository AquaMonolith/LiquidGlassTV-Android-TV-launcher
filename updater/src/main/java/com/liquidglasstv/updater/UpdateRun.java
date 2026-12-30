package com.liquidglasstv.updater;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.os.Build;
import com.liquidglasstv.updatecore.BridgeContract;
import com.liquidglasstv.updatecore.TrustedPackage;
import com.liquidglasstv.updatecore.VerifiedPayload;
import java.io.*;
import java.util.UUID;

/** Only the companion owns its installer session, so replacing the launcher cannot kill its UI or callbacks. */
final class UpdateRun {
    static final String STATUS_ACTION = BridgeContract.HELPER + ".action.INSTALL_STATUS";
    static final String TOKEN = "token";
    static final String ID = "session_id";
    static final String PHASE = "phase";
    static final String PROGRESS = "progress";
    static final String STARTED = "started";
    static final String VERIFIED_AT = "verified_at";
    static final String READY = "ready", DOWNLOADING = "downloading", VERIFYING = "verifying",
            INSTALLING = "installing", WAIT_CONFIRM = "wait_confirm", VERIFY_INSTALLED = "verify_installed",
            SUCCESS = "success", FAILED = "failed", CANCELLED = "cancelled", TIMEOUT = "timeout";
    static volatile boolean running, cancel;
    private static volatile Intent pendingConfirmation;
    private static final long SESSION_TIMEOUT = 10*60*1000L;
    private UpdateRun() {}

    static SharedPreferences prefs(Context context){return context.getSharedPreferences("verified_update_session",Context.MODE_PRIVATE);}
    static String phase(Context context){return prefs(context).getString(PHASE,FAILED);}
    static boolean terminal(String p){return SUCCESS.equals(p)||FAILED.equals(p)||CANCELLED.equals(p)||TIMEOUT.equals(p);}
    static boolean active(Context c) {
        SharedPreferences p=prefs(c);
        long age=System.currentTimeMillis()-p.getLong(STARTED,0L);
        return p.contains(TOKEN) && !terminal(phase(c)) && age>=0 && age<SESSION_TIMEOUT;
    }

    static synchronized boolean accept(Context c, Intent i) {
        SharedPreferences p=prefs(c);
        String version=i.getStringExtra(BridgeContract.VERSION);
        long code=i.getLongExtra(BridgeContract.CODE,-1L);
        String url=i.getStringExtra(BridgeContract.URL),sha=i.getStringExtra(BridgeContract.SHA);
        long size=i.getLongExtra(BridgeContract.SIZE,-1L);
        if (!TrustedPackage.sameSignedInstalled(c,BridgeContract.LAUNCHER))return false;
        long installed=TrustedPackage.code(TrustedPackage.installed(c,BridgeContract.LAUNCHER));
        if (!BridgeContract.validRequest(version,code,url,sha,size,installed))return false;
        if(active(c)) {
            return version.equals(p.getString(BridgeContract.VERSION,"")) && code==p.getLong(BridgeContract.CODE,-1L)
                    && url.equals(p.getString(BridgeContract.URL,"")) && sha.equals(p.getString(BridgeContract.SHA,""))
                    && size==p.getLong(BridgeContract.SIZE,-1L);
        }
        if(running)return false;
        abandon(c,p.getInt(ID,-1));
        pendingConfirmation=null;cancel=false;
        return p.edit().clear().putString(TOKEN,UUID.randomUUID().toString())
                .putString(BridgeContract.VERSION,version).putLong(BridgeContract.CODE,code)
                .putString(BridgeContract.URL,url).putString(BridgeContract.SHA,sha)
                .putLong(BridgeContract.SIZE,size).putLong(STARTED,System.currentTimeMillis())
                .putString(PHASE,READY).putInt(PROGRESS,0).commit();
    }

    static synchronized String issueTicket(Context c,Intent request) {
        if(!accept(c,request))return null;
        String ticket=UUID.randomUUID().toString();
        return prefs(c).edit().putString(BridgeContract.TICKET,ticket)
                .putLong("ticket_expires",System.currentTimeMillis()+30000L).commit()?ticket:null;
    }

    static synchronized boolean consumeTicket(Context c,String ticket) {
        SharedPreferences p=prefs(c);
        long now=System.currentTimeMillis(),expires=p.getLong("ticket_expires",0L);
        if(ticket==null || ticket.isEmpty() || !ticket.equals(p.getString(BridgeContract.TICKET,""))
                || now>=expires || expires-now>30000L || !active(c))return false;
        return p.edit().remove(BridgeContract.TICKET).remove("ticket_expires").commit();
    }

    static synchronized void start(Context context) {
        Context c=context.getApplicationContext();
        SharedPreferences p=prefs(c);
        String current=phase(c);
        if(running || !active(c) || !(READY.equals(current)||DOWNLOADING.equals(current)||VERIFYING.equals(current)))return;
        if(!c.getPackageManager().canRequestPackageInstalls())return;
        running=true;cancel=false;
        p.edit().putString(PHASE,DOWNLOADING).putInt(PROGRESS,0).apply();
        new Thread(()->{
            File apk=new File(c.getCacheDir(),"launcher-update.apk");
            try {
                String version=p.getString(BridgeContract.VERSION,"");
                long code=p.getLong(BridgeContract.CODE,-1L);
                String url=p.getString(BridgeContract.URL,""),sha=p.getString(BridgeContract.SHA,"");
                long size=p.getLong(BridgeContract.SIZE,-1L);
                PackageInfo installed=TrustedPackage.installed(c,BridgeContract.LAUNCHER);
                if(!TrustedPackage.sameSignedInstalled(c,BridgeContract.LAUNCHER)
                        || !BridgeContract.validRequest(version,code,url,sha,size,TrustedPackage.code(installed)))throw new SecurityException();
                boolean downloaded=VerifiedPayload.download(url,sha,size,apk,new VerifiedPayload.Listener(){
                    public boolean cancelled(){return cancel;}
                    public void percent(int n){p.edit().putInt(PROGRESS,n).apply();}
                });
                if(cancel){end(c,CANCELLED);return;}
                if(!downloaded){end(c,FAILED);return;}
                p.edit().putString(PHASE,VERIFYING).apply();
                if(!TrustedPackage.exactTrusted(TrustedPackage.archive(c,apk),BridgeContract.LAUNCHER,code,version)
                        || !TrustedPackage.matchesSha(apk,sha)
                        || !TrustedPackage.sameSignedInstalled(c,BridgeContract.LAUNCHER)
                        || TrustedPackage.code(TrustedPackage.installed(c,BridgeContract.LAUNCHER))>=code)
                    throw new SecurityException();
                if(cancel){end(c,CANCELLED);return;}
                commit(c,p,apk);
            } catch(Exception error) { end(c,cancel ? CANCELLED : FAILED); }
            finally {apk.delete(); running=false;}
        },"verified-launcher-install").start();
    }

    private static void commit(Context c,SharedPreferences p,File apk) throws IOException {
        PackageInstaller installer=c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(BridgeContract.LAUNCHER);params.setSize(apk.length());
        if(Build.VERSION.SDK_INT>=31)params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        int sessionId=installer.createSession(params);
        try(PackageInstaller.Session session=installer.openSession(sessionId)){
            try(InputStream in=new FileInputStream(apk);OutputStream out=session.openWrite("base.apk",0,apk.length())){
                byte[] buf=new byte[65536];int n;
                while((n=in.read(buf))>0){if(cancel)throw new IOException("cancelled");out.write(buf,0,n);}
                session.fsync(out);
            }
            if(cancel)throw new IOException("cancelled");
            // Persist identity before commit: explicit PendingIntent can survive Activity/process restarts.
            String token=p.getString(TOKEN,"");
            if(token.isEmpty() || !p.edit().putInt(ID,sessionId).putString(PHASE,INSTALLING).commit())
                throw new IOException("session state");
            Intent status=new Intent(c,InstallResultReceiver.class).setAction(STATUS_ACTION)
                    .putExtra(TOKEN,token).setData(android.net.Uri.parse("lgt-update://session/"+token));
            int flags=PendingIntent.FLAG_UPDATE_CURRENT;
            if(Build.VERSION.SDK_INT>=31)flags|=PendingIntent.FLAG_MUTABLE;
            session.commit(PendingIntent.getBroadcast(c,sessionId,status,flags).getIntentSender());
        }catch(Exception e){abandon(c,sessionId);throw new IOException(e);}
    }

    static synchronized void receive(Context c,Intent intent) {
        SharedPreferences p=prefs(c);
        String token=p.getString(TOKEN,"");
        if(!STATUS_ACTION.equals(intent.getAction()) || token.isEmpty()
                || !token.equals(intent.getStringExtra(TOKEN))
                || p.getInt(ID,-1)!=intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID,-2))return;
        int status=intent.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
        if(status==PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm=intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if(confirm==null){end(c,FAILED);return;}
            if(terminal(phase(c))){abandon(c,p.getInt(ID,-1));return;}
            pendingConfirmation=confirm;
            p.edit().putString(PHASE,WAIT_CONFIRM).apply();
        } else if(status==PackageInstaller.STATUS_SUCCESS) {
            pendingConfirmation=null;
            p.edit().putString(PHASE,VERIFY_INSTALLED).putLong(VERIFIED_AT,System.currentTimeMillis()).apply();
            verifyInstalled(c);
        } else {
            pendingConfirmation=null;
            end(c,status==PackageInstaller.STATUS_FAILURE_ABORTED ? CANCELLED : FAILED);
        }
    }

    static synchronized Intent takeConfirmation(){Intent result=pendingConfirmation;pendingConfirmation=null;return result;}
    static synchronized void confirmationOpened(Context c){if(WAIT_CONFIRM.equals(phase(c)))prefs(c).edit().putString(PHASE,INSTALLING).apply();}
    static boolean installedExpected(Context c) {
        SharedPreferences p=prefs(c);
        return TrustedPackage.exactTrusted(TrustedPackage.installed(c,BridgeContract.LAUNCHER),BridgeContract.LAUNCHER,
                p.getLong(BridgeContract.CODE,-1L),p.getString(BridgeContract.VERSION,""))
                && TrustedPackage.sameSignedInstalled(c,BridgeContract.LAUNCHER);
    }
    static void verifyInstalled(Context c) {
        SharedPreferences p=prefs(c);
        if(installedExpected(c))end(c,SUCCESS);
        else if(System.currentTimeMillis()-p.getLong(VERIFIED_AT,0L)>15000L)end(c,FAILED);
    }
    static void verifyTimeout(Context c){
        if(!terminal(phase(c))&&!active(c)){
            // If installation completed despite a missing late callback, verify the actual installed package.
            if(installedExpected(c)){end(c,SUCCESS);return;}
            cancel=true;abandon(c,prefs(c).getInt(ID,-1));end(c,TIMEOUT);
        }
    }

    static synchronized void stop(Context c) {
        if(terminal(phase(c)))return;
        cancel=true;pendingConfirmation=null;
        abandon(c,prefs(c).getInt(ID,-1));
        end(c,CANCELLED);
    }
    static void end(Context c,String phase){prefs(c).edit().putString(PHASE,phase).apply();}
    private static void abandon(Context c,int id){
        if(id<0)return;try{c.getPackageManager().getPackageInstaller().abandonSession(id);}catch(RuntimeException ignored){}
    }
}
