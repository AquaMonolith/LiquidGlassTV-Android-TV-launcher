package com.liquidglasstv.receiver;

import android.Manifest;
import android.app.*;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.media.*;
import android.net.wifi.p2p.*;
import android.os.*;
import android.provider.Settings;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.net.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

/** Experimental native WFD transport; requires an already-established system Wi-Fi Direct group. */
public final class ReceiverActivity extends Activity {
    private TextView status;private EditText address;private Button connect;
    private SurfaceView video;private WifiP2pManager p2p;private WifiP2pManager.Channel channel;
    private volatile Connection current;private volatile LocalTest localTest;private volatile boolean foreground;
    private volatile Peer network;
    private static final String PERMISSION33="android.permission.NEARBY_WIFI_DEVICES";
    private static final int REQUEST=1, REQUEST_DIAGNOSTIC=2;
    private Button diagnose;
    private WifiP2pManager.Channel diagnosticChannel;
    private int diagnosticGeneration;
    private final Handler diagnosticHandler=new Handler(Looper.getMainLooper());

    private static final class Peer{
        final Inet4Address local,owner;final int prefix;final boolean groupOwner;final String iface,peerIdentity;
        Peer(Inet4Address local,int prefix,Inet4Address owner,boolean groupOwner,String iface,String peerIdentity){this.local=local;this.prefix=prefix;this.owner=owner;this.groupOwner=groupOwner;this.iface=iface;this.peerIdentity=peerIdentity;}
        boolean accepts(Inet4Address remote){return !remote.equals(local)&&!remote.isAnyLocalAddress()&&!remote.isLoopbackAddress()&&!remote.isMulticastAddress()&&remote.isSiteLocalAddress()&&(!groupOwner?remote.equals(owner):sameNetwork(local,remote,prefix));}
    }
    static boolean sameNetwork(Inet4Address local,Inet4Address remote,int prefix){
        if(prefix<16||prefix>30)return false;byte[] a=local.getAddress(),b=remote.getAddress();
        for(int i=0;i<4;i++){int bits=Math.min(8,Math.max(0,prefix-i*8));int mask=bits==0?0:((255<<(8-bits))&255);if(((a[i]^b[i])&mask)!=0)return false;}
        return true;
    }
    static Inet4Address literal(String s)throws IOException{
        if(!s.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))throw new IOException("Введите IPv4 отправителя");
        byte[] raw=new byte[4];String[] p=s.split("\\.");
        for(int i=0;i<4;i++){int n=Integer.parseInt(p[i]);if(n>255)throw new IOException("Некорректный адрес");raw[i]=(byte)n;}
        return (Inet4Address)InetAddress.getByAddress(raw);
    }
    private void update(String s){runOnUiThread(()->{if(!isFinishing())status.setText(s);});}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(22,16,22,12);root.setBackgroundColor(Color.rgb(13,20,29));
        TextView title=new TextView(this);title.setText("LiquidGlassTV Receiver");title.setTextSize(25);title.setTextColor(Color.WHITE);root.addView(title);
        TextView sub=new TextView(this);sub.setText("Miracast · экспериментальный WFD-приёмник · 720p + AAC · без root и DRM");sub.setTextSize(16);sub.setTextColor(0xffa4c5dd);root.addView(sub);
        status=new TextView(this);status.setTextColor(Color.WHITE);status.setTextSize(16);status.setText("Выберите диагностику Miracast или проверку текущего подключения.");root.addView(status);
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);root.addView(actions);
        diagnose=new Button(this);diagnose.setText("Диагностика Miracast");root.addView(diagnose);
        diagnose.setOnClickListener(v->beginDiagnostic());
        Button local=new Button(this);local.setText("Проверить видео и звук локально");root.addView(local);local.setOnClickListener(v->confirmLocalTest());
        Button refresh=new Button(this);refresh.setText("Проверить Wi-Fi Direct");actions.addView(refresh);refresh.setOnClickListener(v->inspect(true));
        address=new EditText(this);address.setSingleLine();address.setTextColor(Color.WHITE);address.setHintTextColor(0xff8ca6b7);address.setHint("IP отправителя");address.setInputType(1);actions.addView(address,new LinearLayout.LayoutParams(0, -2, 1));
        connect=new Button(this);connect.setText("Подключиться");connect.setEnabled(false);actions.addView(connect);connect.setOnClickListener(v->approve());
        Button stop=new Button(this);stop.setText("Стоп");actions.addView(stop);stop.setOnClickListener(v->{stopConnection();inspect(false);});
        video=new SurfaceView(this);root.addView(video,new LinearLayout.LayoutParams(-1,0,1));
        video.getHolder().addCallback(new SurfaceHolder.Callback(){
            public void surfaceCreated(SurfaceHolder h){}
            public void surfaceChanged(SurfaceHolder h,int f,int w,int hh){}
            public void surfaceDestroyed(SurfaceHolder h){stopConnection();}
        });
        setContentView(root);diagnose.requestFocus();
    }
    @Override public void onResume(){super.onResume();foreground=true;}
    @Override public void onPause(){foreground=false;cancelDiagnostic();stopConnection();network=null;connect.setEnabled(false);super.onPause();}
    @Override public void onDestroy(){cancelDiagnostic();stopConnection();if(channel!=null&&Build.VERSION.SDK_INT>=27){try{channel.close();}catch(RuntimeException ignored){}}super.onDestroy();}
    private String permission(){return Build.VERSION.SDK_INT>=33?PERMISSION33:Manifest.permission.ACCESS_FINE_LOCATION;}
    @Override public void onRequestPermissionsResult(int req,String[] permissions,int[] grants){super.onRequestPermissionsResult(req,permissions,grants);if(req==REQUEST){
            if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)inspect(false);
            else update("Доступ к Wi-Fi Direct не предоставлен.");
        }else if(req==REQUEST_DIAGNOSTIC){
            if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)readDiagnostic();
            else showDiagnostic("Разрешение не предоставлено. Не удалось подтвердить поддержку Miracast.");
        }
    }
    private void beginDiagnostic(){
        if(current!=null||localTest!=null){showDiagnostic("Остановите воспроизведение перед диагностикой.");return;}
        if(Build.VERSION.SDK_INT<33){
            showDiagnostic("На Android ниже 13 диагностика потребовала бы доступа к геолокации. Этот тест его не запрашивает. Не удалось подтвердить поддержку Miracast.");return;
        }
        if(!getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)){
            showDiagnostic("Система не сообщает о наличии Wi-Fi Direct. Не удалось подтвердить поддержку Miracast.");return;
        }
        if(checkSelfPermission(PERMISSION33)!=PackageManager.PERMISSION_GRANTED){
            new AlertDialog.Builder(this).setTitle("Диагностика Miracast")
                .setMessage("Для чтения текущей роли Wi-Fi Display Android требует разрешение на ближайшие устройства. Поиск устройств, подключения и изменения Wi-Fi не выполняются.")
                .setNegativeButton("Отмена",null).setPositiveButton("Продолжить",(d,w)->{
                    if(!isFinishing()&&!isDestroyed())requestPermissions(new String[]{PERMISSION33},REQUEST_DIAGNOSTIC);
                }).show();return;
        }
        readDiagnostic();
    }
    private void cancelDiagnostic(){
        diagnosticGeneration++;
        diagnosticHandler.removeCallbacksAndMessages(null);
        WifiP2pManager.Channel old=diagnosticChannel;diagnosticChannel=null;
        if(old!=null&&Build.VERSION.SDK_INT>=27)try{old.close();}catch(RuntimeException ignored){}
        if(diagnose!=null)diagnose.setEnabled(true);
    }
    private void finishDiagnostic(int generation,String message){
        if(generation!=diagnosticGeneration)return;
        cancelDiagnostic();
        showDiagnostic(message+"\n\n"+permissionReport());
    }
    private String permissionReport(){
        // Read our own permission result and platform definition; do not query other APKs or request the permission.
        if(Build.VERSION.SDK_INT<28)return WfdDiagnostic.permission(false,false,0,false);
        String name="android.permission.CONFIGURE_WIFI_DISPLAY";
        try{
            PermissionInfo info=getPackageManager().getPermissionInfo(name,0);
            return WfdDiagnostic.permission(true,info.getProtection()==PermissionInfo.PROTECTION_SIGNATURE,
                info.getProtectionFlags(),checkSelfPermission(name)==PackageManager.PERMISSION_GRANTED);
        }catch(PackageManager.NameNotFoundException absent){return WfdDiagnostic.permission(false,false,0,false);}
        catch(RuntimeException unavailable){return "Системный статус CONFIGURE_WIFI_DISPLAY не удалось прочитать.";}
    }
    private void showDiagnostic(String message){
        if(isFinishing()||isDestroyed())return;
        new AlertDialog.Builder(this).setTitle("Диагностика Miracast").setMessage(message)
            .setPositiveButton("Закрыть",null).show();
    }
    private void readDiagnostic(){
        // Public SDK only. No discovery, groups, network sockets, addresses, identifiers or state writes.
        if(Build.VERSION.SDK_INT<33||checkSelfPermission(PERMISSION33)!=PackageManager.PERMISSION_GRANTED){
            showDiagnostic("Нет доступа к диагностике. Не удалось подтвердить поддержку Miracast.");return;
        }
        cancelDiagnostic();diagnose.setEnabled(false);final int generation=diagnosticGeneration;
        final String unavailable="Не удалось подтвердить поддержку Miracast: система не вернула текущую роль Wi-Fi Display.";
        try{
            WifiP2pManager manager=(WifiP2pManager)getSystemService(Context.WIFI_P2P_SERVICE);
            if(manager==null){finishDiagnostic(generation,unavailable);return;}
            diagnosticChannel=manager.initialize(this,getMainLooper(),()->finishDiagnostic(generation,unavailable));
            if(diagnosticChannel==null){finishDiagnostic(generation,unavailable);return;}
            diagnosticHandler.postDelayed(()->finishDiagnostic(generation,unavailable),5000);
            manager.requestDeviceInfo(diagnosticChannel,device->{
                if(generation!=diagnosticGeneration)return;
                try{
                    WifiP2pWfdInfo wfd=device==null?null:device.getWfdInfo();
                    finishDiagnostic(generation,wfd==null?WfdDiagnostic.unavailable():
                        WfdDiagnostic.describe(wfd.isEnabled(),wfd.getDeviceType(),wfd.isSessionAvailable()));
                }catch(RuntimeException e){finishDiagnostic(generation,unavailable);}
            });
        }catch(RuntimeException e){finishDiagnostic(generation,unavailable);}
    }
    private void inspect(boolean ask){
        if(current!=null||localTest!=null)return;
        network=null;connect.setEnabled(false);
        boolean feature=getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT);
        String displayFlag;try{displayFlag=String.valueOf(Settings.Global.getInt(getContentResolver(),"wifi_display_on",-1));}catch(RuntimeException e){displayFlag="н/д";}
        final String diag=Build.MODEL+" · Android "+Build.VERSION.RELEASE+" · Wi-Fi Direct "+(feature?"есть":"нет")+" · wifi_display_on="+displayFlag;
        if(!feature){update(diag+"\nНативный Miracast недоступен: нет Wi-Fi Direct.");return;}
        if(checkSelfPermission(permission())!=PackageManager.PERMISSION_GRANTED){
            update(diag+"\nДля чтения списка подключённых устройств разрешите доступ к ближайшим устройствам/геолокации.");
            if(ask)requestPermissions(new String[]{permission()},REQUEST);return;
        }
        try{
            if(p2p==null)p2p=(WifiP2pManager)getSystemService(Context.WIFI_P2P_SERVICE);
            if(p2p==null)throw new IllegalStateException("Нет P2P service");
            if(channel==null)channel=p2p.initialize(this,getMainLooper(),()->{network=null;connect.setEnabled(false);stopConnection();update("Wi-Fi Direct: связь с системой потеряна.");});
            if(channel==null)throw new IllegalStateException("Нет P2P channel");
            p2p.requestConnectionInfo(channel,info->{
                if(!foreground)return;
                if(info==null||!info.groupFormed){update(diag+"\nНет системной P2P-группы. Подключите устройство через штатную функцию трансляции ТВ, затем проверяйте снова. Наличие Wi-Fi Direct не подтверждает WFD Sink.");return;}
                p2p.requestGroupInfo(channel,group->{
                    if(!foreground||current!=null||localTest!=null)return;
                    try{
                        if(group==null||group.getInterface()==null)throw new IOException("Нет подтверждённого P2P-интерфейса");
                        NetworkInterface iface=NetworkInterface.getByName(group.getInterface());
                        if(iface==null)throw new IOException("P2P-интерфейс отсутствует");
                        Inet4Address local=null;int prefix=0;
                        for(InterfaceAddress ip:iface.getInterfaceAddresses())if(ip.getAddress() instanceof Inet4Address&&ip.getAddress().isSiteLocalAddress()){local=(Inet4Address)ip.getAddress();prefix=ip.getNetworkPrefixLength();break;}
                        if(local==null||prefix<16||prefix>30)throw new IOException("Нет частного IPv4 P2P");
                        Inet4Address owner=info.groupOwnerAddress instanceof Inet4Address?(Inet4Address)info.groupOwnerAddress:null;
                        if(info.isGroupOwner&&group.getClientList().size()!=1)throw new IOException("Нужно ровно одно подключённое устройство");
                        if(!info.isGroupOwner&&(owner==null||!sameNetwork(local,owner,prefix)))throw new IOException("Нет адреса владельца P2P-группы");
                        network=new Peer(local,prefix,owner,info.isGroupOwner,group.getInterface(),peerIdentity(group,info.isGroupOwner));
                        if(!info.isGroupOwner){address.setText(owner.getHostAddress());address.setEnabled(false);}
                        else{address.setText("");address.setEnabled(true);}
                        connect.setEnabled(true);
                        update(diag+"\nГруппа подтверждена; это не подтверждает поддержку WFD. "+(info.isGroupOwner?"Введите IPv4 единственного подключённого отправителя.":"Адрес владельца P2P определён системой.")+" Разрешите входящее видео вручную.");
                    }catch(Exception e){network=null;update(diag+"\n"+e.getMessage());}
                });
            });
        }catch(RuntimeException e){update(diag+"\nЧтение Wi-Fi Direct недоступно.");}
    }
    private void approve(){
        if(current!=null||localTest!=null)return;
        Peer selected=network;Inet4Address remote;
        try{remote=literal(address.getText().toString().trim());if(selected==null||!selected.accepts(remote))throw new IOException("Адрес не принадлежит текущей группе");}
        catch(Exception e){update(e.getMessage());return;}
        AlertDialog confirm=new AlertDialog.Builder(this).setTitle("Принять трансляцию?")
            .setMessage("Открыть сеанс видео и звука от "+remote.getHostAddress()+" только в текущей Wi-Fi Direct группе? Закройте приёмник для отключения. Защищённое видео и управление отправителем запрещены.")
            .setNegativeButton("Отмена",null).setPositiveButton("Принять",(d,w)->{
                if(foreground&&network==selected&&current==null&&localTest==null&&video.getHolder().getSurface().isValid())revalidateAndStart(selected,remote);
            }).create();
        confirm.show();confirm.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }
    private static String peerIdentity(WifiP2pGroup group,boolean groupOwner)throws IOException{
        if(group==null||group.getOwner()==null)throw new IOException("Нет подтверждения P2P");
        if(groupOwner){if(group.getClientList().size()!=1)throw new IOException("Нужен один отправитель");return String.valueOf(group.getClientList().iterator().next().deviceAddress);}
        return String.valueOf(group.getOwner().deviceAddress);
    }
    private void revalidateAndStart(Peer selected,Inet4Address remote){
        connect.setEnabled(false);
        try{
            p2p.requestConnectionInfo(channel,info->{
                if(!foreground||network!=selected||info==null||!info.groupFormed||info.isGroupOwner!=selected.groupOwner){inspect(false);return;}
                if(!selected.groupOwner&&!remote.equals(info.groupOwnerAddress)){inspect(false);return;}
                p2p.requestGroupInfo(channel,group->{
                    try{
                        if(!foreground||network!=selected||group==null||!selected.iface.equals(group.getInterface())||!selected.peerIdentity.equals(peerIdentity(group,selected.groupOwner))
                                ||!NetworkInterface.getByName(selected.iface).getInterfaceAddresses().stream().anyMatch(a->selected.local.equals(a.getAddress())&&selected.prefix==a.getNetworkPrefixLength()))
                            throw new IOException("P2P-группа изменилась");
                        if(network==selected&&foreground&&localTest==null)startConnection(selected,remote);
                    }catch(Exception changed){inspect(false);}
                });
            });
        }catch(RuntimeException e){inspect(false);}
    }
    private synchronized void startConnection(Peer selected,Inet4Address remote){
        if(current!=null||localTest!=null||!foreground)return;
        Connection c=new Connection(selected,remote);current=c;connect.setEnabled(false);
        c.worker.start();
    }
    private synchronized void stopConnection(){
        network=null;Connection c=current;if(c!=null)c.close();
        LocalTest test=localTest;if(test!=null)test.running=false;
        if(connect!=null)connect.setEnabled(false);
    }
    private final class Connection{
        final Peer network;final Inet4Address remote;final Thread worker;
        volatile Socket tcp;volatile DatagramSocket udp;volatile boolean running=true,playing,audioSelected;
        Connection(Peer network,Inet4Address remote){this.network=network;this.remote=remote;worker=new Thread(this::run,"lgt-wfd-control");}
        synchronized void close(){running=false;try{if(tcp!=null)tcp.close();}catch(IOException ignored){}if(udp!=null)udp.close();}
        synchronized void registerUdp(DatagramSocket socket)throws IOException{
            if(!running||!foreground){socket.close();throw new IOException("Сеанс отменён");}
            udp=socket;
        }
        synchronized void registerTcp(Socket socket)throws IOException{
            if(!running||!foreground){socket.close();throw new IOException("Сеанс отменён");}
            tcp=socket;
        }
        void run(){
            Thread stream=null;
            try{
                if(!foreground||!running)throw new IOException("Сеанс отменён");
                registerUdp(new DatagramSocket(new InetSocketAddress(network.local,0)));udp.setSoTimeout(1000);udp.setReceiveBufferSize(512*1024);
                if(!running||!foreground||!NetworkInterface.getByName(network.iface).getInterfaceAddresses().stream().anyMatch(a->network.local.equals(a.getAddress())))throw new IOException("P2P-группа изменилась");
                registerTcp(new Socket());tcp.bind(new InetSocketAddress(network.local,0));tcp.connect(new InetSocketAddress(remote,WfdSession.RTP_PORT),5000);tcp.setSoTimeout(20000);
                update("RTSP: соединение установлено, согласование видео…");
                stream=new Thread(this::receive,"lgt-wfd-video");stream.start();
                new WfdSession(tcp.getInputStream(),tcp.getOutputStream(),remote.getHostAddress(),udp.getLocalPort(),AacPlayer.supported(),sound->{
                    audioSelected=sound;playing=true;
                    try{tcp.setSoTimeout(90000);}catch(SocketException ignored){}
                    update("WFD: приём 720p"+(sound?" + AAC":" (без звука)")+", ожидаем первый кадр…");
                }).run();
                update("Сеанс окончен.");
            }catch(Exception e){if(running)update("WFD: "+(e.getMessage()==null?"сбой соединения":e.getMessage()));}
            finally{close();if(stream!=null)while(stream.isAlive())try{stream.join();}catch(InterruptedException ignored){}synchronized(ReceiverActivity.this){if(current==this)current=null;}runOnUiThread(()->{if(foreground)connect.setEnabled(ReceiverActivity.this.network!=null);});}
        }
        void receive(){
            Decoder decoder=null;
            WfdDemux demux=null;AacPlayer audio=null;
            byte[] data=new byte[8192];
            DatagramPacket packet=new DatagramPacket(data,data.length);
            long activity=SystemClock.elapsedRealtime(),lastPump=0,lastMedia=0;boolean sawPlay=false;
            try{
                while(running){
                    if(playing&&!sawPlay){sawPlay=true;activity=SystemClock.elapsedRealtime();udp.setSoTimeout(10);}
                    long now=SystemClock.elapsedRealtime();
                    if(sawPlay&&now-lastPump>=10){
                        if(decoder!=null)decoder.pump();if(audio!=null)audio.pump();lastPump=now;
                        long progress=(decoder==null?0:decoder.rendered)+(audio==null?0:audio.pcmFramesQueued);
                        if(progress>lastMedia){lastMedia=progress;activity=now;}
                        if(now-activity>15000)throw new IOException("Декодированный поток не появился/пропал");
                    }
                    packet.setLength(data.length);
                    try{udp.receive(packet);}catch(SocketTimeoutException timeout){continue;}
                    if(!playing||!remote.equals(packet.getAddress()))continue;
                    if(demux==null){
                        PlayoutClock clock=new PlayoutClock(audioSelected);
                        decoder=new Decoder(video.getHolder().getSurface(),clock);
                        if(audioSelected)audio=new AacPlayer(ReceiverActivity.this,clock,()->update("WFD: первые PCM-данные переданы аудиовыходу."),()->{if(current==this){close();update("Аудиофокус потерян; сеанс остановлен.");}});
                        demux=new WfdDemux(decoder,audio);
                    }
                    demux.rtp(data,packet.getLength());
                }
            }catch(Exception e){if(running)update("Видео: "+(e.getMessage()==null?"сбой декодера":e.getMessage()));close();}
            finally{if(decoder!=null)decoder.close();if(audio!=null)audio.close();}
        }
    }

    private void confirmLocalTest(){
        if(current!=null||localTest!=null||!foreground)return;
        if(!AacPlayer.supported()){update("AAC-LC 48 kHz stereo / PCM-выход не обнаружены.");return;}
        AlertDialog confirm=new AlertDialog.Builder(this).setTitle("Локальная проверка")
            .setMessage("Воспроизвести короткую тестовую картинку и тихий звуковой сигнал? Интернет и Wi-Fi Direct не используются. Это проверка декодеров, а не подключения Miracast.")
            .setNegativeButton("Отмена",null).setPositiveButton("Начать",(dialog,which)->startLocalTest()).create();
        confirm.show();confirm.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }
    private synchronized void startLocalTest(){
        if(current!=null||localTest!=null||!foreground||!video.getHolder().getSurface().isValid())return;
        network=null;connect.setEnabled(false);LocalTest test=new LocalTest();localTest=test;test.worker.start();
    }
    private final class LocalTest{
        volatile boolean running=true;
        final Thread worker=new Thread(this::run,"lgt-wfd-local-test");
        void run(){
            PlayoutClock clock=new PlayoutClock(true);
            Decoder decoder=new Decoder(video.getHolder().getSurface(),clock);
            AacPlayer audio=null;
            String result;
            try{
                audio=new AacPlayer(ReceiverActivity.this,clock,()->update("Тест: первые PCM-данные переданы аудиовыходу."),()->{if(localTest==this)running=false;});
                WfdDemux demux=new WfdDemux(decoder,audio);
                int res=getResources().getIdentifier("wfd_selftest","raw",getPackageName());
                if(res==0)throw new IOException("Нет тестового потока");
                update("Локальная проверка: воспроизведение без сети…");
                try(InputStream in=getResources().openRawResource(res)){
                    byte[] packet=new byte[188*7];
                    long start=SystemClock.elapsedRealtime(),sent=0;
                    while(running&&foreground){
                        int count=0,n;
                        while(count<packet.length&&(n=in.read(packet,count,packet.length-count))>0)count+=n;
                        if(count==0)break;
                        if(count%188!=0)throw new IOException("Некорректный тестовый MPEG-TS");
                        // Fixture has constant TS mux rate 1 Mbit/s; pace as a live sender.
                        long target=start+sent*8/1000;
                        while(running&&foreground&&SystemClock.elapsedRealtime()<target){
                            decoder.pump();audio.pump();
                            Thread.sleep(Math.max(1,Math.min(10,target-SystemClock.elapsedRealtime()+1)));
                        }
                        if(!running||!foreground)break;
                        demux.feed(packet,0,count);sent+=count;decoder.pump();audio.pump();
                    }
                }
                if(running&&foreground){
                    demux.flush();
                    for(int i=0;i<165&&running&&foreground;i++){
                        decoder.pump();
                        audio.pump();Thread.sleep(10);
                    }
                }
                result=running&&foreground?
                    "Локальный тест: видеокадров передано "+decoder.rendered+", PCM-кадров передано "+audio.pcmFramesQueued+
                    ", сбросов аудио "+audio.droppedTotal()+", пропущено видео "+decoder.dropped+". Кодеки AAC/AVC: "+audio.codecStarts+"/"+decoder.codecStarts+
                    ", занятые входы: "+audio.inputBusy+"/"+decoder.inputBusy+", вне PTS окна: "+audio.invalidTargets+"/"+decoder.invalidTargets+
                    ". Это не проверка соединения Miracast; подтвердите изображение и звук сами.":
                    "Локальный тест остановлен.";
            }catch(Exception e){result="Локальный тест: "+(e.getMessage()==null?"сбой":e.getMessage());}
            finally{decoder.close();if(audio!=null)audio.close();}
            synchronized(ReceiverActivity.this){if(localTest==this)localTest=null;}
            if(foreground)update(result);
        }
    }

    private final class Decoder implements WfdDemux.Video{
        final Surface surface;final PlayoutClock clock;MediaCodec codec;byte[] sps,pps;boolean awaitKey=true,first=true;int rendered,dropped,inputBusy,codecStarts,invalidTargets;
        final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        final EncodedInputQueue encoded=new EncodedInputQueue(2*WfdDemux.MAX_PES,48);
        Decoder(Surface surface,PlayoutClock clock){this.surface=surface;this.clock=clock;}
        private List<byte[]> units(byte[] a){
            List<byte[]> out=new ArrayList<>();int start=-1,startCode=0;
            for(int i=0;i+3<a.length;i++){
                int length=a[i]==0&&a[i+1]==0&&a[i+2]==1?3:(a[i]==0&&a[i+1]==0&&a[i+2]==0&&a[i+3]==1?4:0);
                if(length==0)continue;
                if(start>=0&&i>start+startCode)out.add(Arrays.copyOfRange(a,start+startCode,i));
                start=i;startCode=length;i+=length-1;
            }
            if(start>=0&&a.length>start+startCode)out.add(Arrays.copyOfRange(a,start+startCode,a.length));return out;
        }
        private byte[] csd(byte[] nal){byte[] a=new byte[nal.length+4];a[3]=1;System.arraycopy(nal,0,a,4,nal.length);return a;}
        @Override public void accessUnit(byte[] data,long pts){
            boolean key=false;
            for(byte[] nal:units(data)){if(nal.length==0)continue;int type=nal[0]&31;if(type==7&&nal.length<4096)sps=csd(nal);else if(type==8&&nal.length<4096)pps=csd(nal);else if(type==5)key=true;}
            if(awaitKey&&!key)return;
            try{
                if(codec==null){
                    if(sps==null||pps==null||!surface.isValid())return;
                    clock.observe(pts,System.nanoTime());
                    MediaFormat format=MediaFormat.createVideoFormat("video/avc",1280,720);
                    format.setByteBuffer("csd-0",ByteBuffer.wrap(sps));format.setByteBuffer("csd-1",ByteBuffer.wrap(pps));
                    format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,WfdDemux.MAX_PES);
                    MediaCodecList list=new MediaCodecList(MediaCodecList.REGULAR_CODECS);
                    String name=list.findDecoderForFormat(format);if(name==null)throw new IOException("Нет AVC-декодера 720p");
                    codec=MediaCodec.createByCodecName(name);codec.configure(format,surface,null,0);codec.start();codecStarts++;clock.decoderReady(false,System.nanoTime());
                }
                clock.observe(pts,System.nanoTime());
                if(!encoded.offer(data,pts)){dropped++;gap();return;}
                awaitKey=false;
            }catch(Exception e){throw new IllegalStateException(e);}
        }
        void pump(){
            if(codec==null)return;
            if(clock.started(System.nanoTime()))drain();
            encoded.pump(8,(data,pts)->{
                if(!clock.canSubmit(pts,System.nanoTime()))return false;
                int i=codec.dequeueInputBuffer(0);
                if(i<0){inputBusy++;return false;}
                ByteBuffer buffer=codec.getInputBuffer(i);
                if(buffer==null||buffer.capacity()<data.length)throw new IllegalStateException("Кадр больше буфера");
                buffer.clear();buffer.put(data);codec.queueInputBuffer(i,0,data.length,pts,0);return true;
            });
            if(clock.started(System.nanoTime()))drain();
        }
        private void drain(){
            for(int n=0;n<8;n++){
                int output=codec.dequeueOutputBuffer(info,0);
                if(output==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    MediaFormat f=codec.getOutputFormat();
                    if(f.getInteger(MediaFormat.KEY_WIDTH)>1280||f.getInteger(MediaFormat.KEY_HEIGHT)>720)throw new IllegalStateException("Неразрешённое разрешение");
                    continue;
                }
                if(output<0)break;
                if((info.size==0&&(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)||(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0){codec.releaseOutputBuffer(output,false);continue;}
                long now=System.nanoTime(),target=clock.target(info.presentationTimeUs,now);
                if(target==PlayoutClock.INVALID){codec.releaseOutputBuffer(output,false);dropped++;invalidTargets++;continue;}
                codec.releaseOutputBuffer(output,Math.max(now,target));
                rendered++;
                if(first){first=false;update("Видео: первый кадр передан на экран.");}
            }
        }
        @Override public void gap(){awaitKey=true;close();}
        void close(){dropped+=encoded.clear();if(codec!=null){try{codec.stop();}catch(RuntimeException ignored){}try{codec.release();}catch(RuntimeException ignored){}codec=null;}}
    }
}
