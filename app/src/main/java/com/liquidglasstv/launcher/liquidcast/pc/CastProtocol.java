package com.liquidglasstv.launcher.liquidcast.pc;

import java.io.File;
import java.net.InetAddress;

/** Shared media primitives only. No PC/TLS transport or native receiver. */
final class CastProtocol {
    interface Listener {
        /** On success caller owns the file. */
        void received(File file,int kind);
        void failed(String reason);
    }
    static boolean privateV4(InetAddress address) {
        byte[] b=address.getAddress();
        if(b.length!=4)return false;
        int x=b[0]&255,y=b[1]&255;
        return x==10 || (x==172&&y>=16&&y<=31) || (x==192&&y==168);
    }
    private CastProtocol(){}
}
