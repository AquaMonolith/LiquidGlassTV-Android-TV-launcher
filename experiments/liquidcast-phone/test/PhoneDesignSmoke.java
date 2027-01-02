package com.liquidglasstv.launcher.test;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.liquidglasstv.launcher.R;
import java.io.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;

/** Test-only design snapshots. Real pairing secret is never drawn into an artifact. */
public final class PhoneDesignSmoke extends Instrumentation {
    private Activity activity;
    private Button start,stop,info,close;
    private TextView status;
    private ImageView image;
    private VideoView video;
    private int checks;
    public void onCreate(Bundle b){super.onCreate(b);start();}
    private void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    private void report(String s){Bundle b=new Bundle();b.putString("stream","PASS "+s+"\n");sendStatus(0,b);checks++;}
    private boolean ui(BooleanSupplier c){AtomicBoolean ref=new AtomicBoolean();runOnMainSync(()->ref.set(c.getAsBoolean()));return ref.get();}
    private void waitFor(BooleanSupplier c,long ms,String reason)throws Exception{
        long end=SystemClock.elapsedRealtime()+ms;while(SystemClock.elapsedRealtime()<end){if(c.getAsBoolean())return;Thread.sleep(100);}
        throw new IOException(reason);
    }
    private void key(int code){sendKeyDownUpSync(code);waitForIdleSync();}
    private void picture(String name)throws Exception{
        // Call before connecting or after actual QR cleanup; only close/idle or synthetic QR can be drawn.
        AtomicReference<Bitmap> ref=new AtomicReference<>();
        runOnMainSync(()->{View v=activity.getWindow().getDecorView();Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));ref.set(b);});
        try(OutputStream out=new FileOutputStream(new File(getTargetContext().getCacheDir(),name))){
            check(ref.get().compress(Bitmap.CompressFormat.PNG,100,out),"snapshot PNG");
        }finally{ref.get().recycle();}
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            Intent i=new Intent(Intent.ACTION_MAIN).setClassName("com.liquidglasstv.launcher","com.liquidglasstv.launcher.liquidcast.pc.PhoneCastActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity=startActivitySync(i);waitForIdleSync();
            runOnMainSync(()->{
                start=activity.findViewById(R.id.liquidcast_phone_start_button);stop=activity.findViewById(R.id.liquidcast_phone_stop_button);
                info=activity.findViewById(R.id.liquidcast_phone_info_button);close=activity.findViewById(R.id.liquidcast_phone_close_button);
                status=activity.findViewById(R.id.liquidcast_phone_status);image=activity.findViewById(R.id.liquidcast_phone_image);video=activity.findViewById(R.id.liquidcast_phone_video);
                check(start!=null&&stop!=null&&info!=null&&close!=null&&status!=null&&image!=null&&video!=null,"all IDs");
                check((activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0,"secure flag");
                float d=activity.getResources().getDisplayMetrics().density;
                for(Button b:new Button[]{start,stop,info,close})check(b.getWidth()>=48*d&&b.getHeight()>=48*d&&b.getTextSize()>0,"TV target");
                check(start.hasFocus()&&!stop.isEnabled(),"initial whole tile focused");
                check(image.getDrawable()==null,"no actual QR");
            });
            picture("phone-design-idle.png");report("secure activity, whole-control initial focus and 48dp targets");
            key(KeyEvent.KEYCODE_DPAD_RIGHT);check(ui(info::hasFocus),"right skips disabled Stop");
            key(KeyEvent.KEYCODE_DPAD_RIGHT);check(ui(close::hasFocus),"right close");
            key(KeyEvent.KEYCODE_DPAD_LEFT);check(ui(info::hasFocus),"left Help");
            key(KeyEvent.KEYCODE_DPAD_CENTER);key(KeyEvent.KEYCODE_BACK);waitFor(()->ui(info::hasFocus),5000,"focus returns Help");
            report("D-pad traverses entire enabled controls; Help opens and restores focus");
            key(KeyEvent.KEYCODE_DPAD_LEFT);check(ui(start::hasFocus),"left Show QR");
            key(KeyEvent.KEYCODE_DPAD_CENTER);waitFor(()->ui(()->status.getText().toString().startsWith("120 ")&&image.getDrawable()!=null&&stop.hasFocus()),15000,"real QR ready/Stop focus");
            report("real QR state moves focus to Stop; no screenshot of real QR");
            key(KeyEvent.KEYCODE_DPAD_CENTER);waitFor(()->ui(()->start.hasFocus()&&!stop.isEnabled()&&image.getDrawable()==null),10000,"Stop focus and cleanup");
            report("Stop clears QR and restores whole Show QR control focus");
            // Create a purely visual redaction AFTER cleanup, never a secret/pairing code.
            runOnMainSync(()->{
                try{
                    Bitmap b=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(Color.WHITE);
                    Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(0xff7289a2);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(10);
                    c.drawRoundRect(30,30,482,482,24,24,p);p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(34);
                    c.drawText("QR REDACTED",256,256,p);image.setImageBitmap(b);
                    java.lang.reflect.Method m=activity.getClass().getDeclaredMethod("presentation",int.class);m.setAccessible(true);m.invoke(activity,R.string.liquidcast_phone_waiting);
                }catch(Exception e){throw new RuntimeException(e);}
            });waitForIdleSync();picture("phone-design-pair-redacted.png");
            runOnMainSync(()->{image.setImageDrawable(null);activity.finish();});report("redacted design artifact only; clean Activity exit");
            result.putString("stream","PHONE_DESIGN_PASS checks="+checks+"\n");finish(Activity.RESULT_OK,result);
        }catch(Throwable e){result.putString("stream","PHONE_DESIGN_FAIL "+e.getClass().getSimpleName()+" "+e.getMessage()+"\n");finish(Activity.RESULT_CANCELED,result);}
    }
}
