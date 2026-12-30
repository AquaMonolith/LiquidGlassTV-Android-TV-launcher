package com.liquidglasstv.updater;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import com.liquidglasstv.updatecore.BridgeContract;
import com.liquidglasstv.updatecore.TrustedPackage;

/** Independent foreground brand surface. Native confirmation may temporarily cover it. */
public final class UpdateActivity extends Activity {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private boolean foreground, leaving;
    private TextView heading, detail, percent;
    private ProgressBar progress;
    private Button action;
    private final Runnable tick=new Runnable(){
        public void run(){if(!foreground||leaving)return;render();if(foreground&&!leaving)ui.postDelayed(this,250L);}
    };
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        boolean restore=state!=null && TrustedPackage.sameSignedInstalled(this,BridgeContract.LAUNCHER)
                && UpdateRun.prefs(this).contains(UpdateRun.TOKEN)
                && state.getString(UpdateRun.TOKEN,"").equals(UpdateRun.prefs(this).getString(UpdateRun.TOKEN,""));
        if(!BridgeContract.ACTION_UPDATE.equals(getIntent().getAction())
                || (!restore&&!UpdateRun.consumeTicket(this,getIntent().getStringExtra(BridgeContract.TICKET)))){
            leaving=true;finish();return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(5894);
        LinearLayout shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);
        shell.setGravity(Gravity.CENTER);shell.setPadding(dp(36),dp(22),dp(36),dp(22));
        shell.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF080B14,0xFF182A3A,0xFF090D15}));
        boolean compact=getResources().getDisplayMetrics().heightPixels/getResources().getDisplayMetrics().density<440f;
        int logo=dp(compact?116:178);
        shell.addView(new BrandEmblemView(this,true),new LinearLayout.LayoutParams(logo,logo));
        heading=label(26,true);shell.addView(heading,new LinearLayout.LayoutParams(-1,-2));
        detail=label(15,false);detail.setPadding(0,dp(9),0,dp(12));shell.addView(detail,new LinearLayout.LayoutParams(-1,-2));
        percent=label(24,true);shell.addView(percent,new LinearLayout.LayoutParams(-1,-2));
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFFD8F4FF));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x405A7B88));
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(dp(compact?240:380),dp(5));bp.topMargin=dp(12);
        shell.addView(progress,bp);
        action=new Button(this);action.setAllCaps(false);action.setTextSize(15);action.setTextColor(Color.WHITE);
        action.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF354D5D));
        LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(dp(276),dp(50));ap.topMargin=dp(18);
        shell.addView(action,ap);setContentView(shell);
        action.setOnClickListener(v->{
            if(!getPackageManager().canRequestPackageInstalls() && UpdateRun.READY.equals(UpdateRun.phase(this))){
                try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}
                catch(RuntimeException e){UpdateRun.end(this,UpdateRun.FAILED);}
            }else if(UpdateRun.terminal(UpdateRun.phase(this)))returnToLauncher(false);
        });
    }
    @Override protected void onSaveInstanceState(Bundle state){
        state.putString(UpdateRun.TOKEN,UpdateRun.prefs(this).getString(UpdateRun.TOKEN,""));
        super.onSaveInstanceState(state);
    }
    @Override protected void onResume(){super.onResume();foreground=true;ui.removeCallbacks(tick);ui.post(tick);}
    @Override protected void onPause(){foreground=false;ui.removeCallbacks(tick);super.onPause();}
    @Override protected void onDestroy(){ui.removeCallbacks(tick);super.onDestroy();}

    private void render(){
        UpdateRun.verifyTimeout(this);
        String phase=UpdateRun.phase(this);
        if(UpdateRun.READY.equals(phase)&&getPackageManager().canRequestPackageInstalls())UpdateRun.start(this);
        else if((UpdateRun.DOWNLOADING.equals(phase)||UpdateRun.VERIFYING.equals(phase))&&!UpdateRun.running)UpdateRun.start(this);
        else if(UpdateRun.WAIT_CONFIRM.equals(phase)){
            Intent confirm=UpdateRun.takeConfirmation();
            if(confirm!=null){
                try{UpdateRun.confirmationOpened(this);startActivity(confirm);}
                catch(RuntimeException e){UpdateRun.stop(this);}
            }
        }else if(UpdateRun.VERIFY_INSTALLED.equals(phase))UpdateRun.verifyInstalled(this);
        phase=UpdateRun.phase(this);
        if(UpdateRun.SUCCESS.equals(phase)&&UpdateRun.installedExpected(this)){returnToLauncher(true);return;}
        boolean dl=UpdateRun.DOWNLOADING.equals(phase);
        progress.setVisibility(dl?View.VISIBLE:View.GONE);percent.setVisibility(dl?View.VISIBLE:View.GONE);
        action.setVisibility(View.GONE);
        if(dl){
            int done=UpdateRun.prefs(this).getInt(UpdateRun.PROGRESS,0);
            heading.setText(R.string.downloading);detail.setText(R.string.keep_open);
            percent.setText(done+"%");progress.setProgress(done);
        }else if(UpdateRun.READY.equals(phase)){
            heading.setText(R.string.permission_title);detail.setText(R.string.permission_detail);
            showAction(R.string.permission_open);
        }else if(UpdateRun.terminal(phase)){
            heading.setText(UpdateRun.CANCELLED.equals(phase)?R.string.cancelled:
                    UpdateRun.TIMEOUT.equals(phase)?R.string.timeout:R.string.failed);
            detail.setText(R.string.failure_detail);showAction(R.string.return_to_launcher);
        }else{
            heading.setText(R.string.almost_done);
            detail.setText(UpdateRun.VERIFYING.equals(phase)?R.string.verifying:
                    UpdateRun.WAIT_CONFIRM.equals(phase)?R.string.confirm_install:R.string.installing);
        }
    }
    private void showAction(int id){
        boolean was=action.getVisibility()==View.VISIBLE;
        action.setText(id);action.setVisibility(View.VISIBLE);
        if(!was)action.requestFocus();
    }
    private void returnToLauncher(boolean success){
        if(leaving)return;
        // Never allow another package or an implicit HOME/receiver intent to handle the return.
        if(!TrustedPackage.sameSignedInstalled(this,BridgeContract.LAUNCHER)
                || (success&&!UpdateRun.installedExpected(this))){finish();return;}
        leaving=true;ui.removeCallbacks(tick);
        setResult(success?RESULT_OK:RESULT_CANCELED);
        Intent launch=new Intent(Intent.ACTION_MAIN).setClassName(BridgeContract.LAUNCHER,
                BridgeContract.LAUNCHER+".MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try{startActivity(launch);}catch(RuntimeException ignored){}
        finish();
    }
    @Override public void onBackPressed(){
        String phase=UpdateRun.phase(this);
        // PackageInstaller owns the actual confirm/commit after session submission.
        // On this foreground screen abandon an unconfirmed session; an already committed OS
        // replacement may not be cancellable, so never claim rollback or success on Back.
        if(!UpdateRun.terminal(phase))UpdateRun.stop(this);
        returnToLauncher(false);
    }
    private TextView label(int size,boolean bold){
        TextView t=new TextView(this);t.setGravity(Gravity.CENTER);t.setTextColor(Color.WHITE);t.setTextSize(size);
        if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
}
