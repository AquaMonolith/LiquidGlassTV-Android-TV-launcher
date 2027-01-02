package com.liquidglasstv.launcher.liquidcast.pc;

import java.io.File;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** Shared media primitives only. No PC/TLS transport or native receiver. */
final class CastProtocol {
    static final int JPEG = 1, PNG = 2, MP4 = 3;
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
    static boolean matches(int kind,byte[] b) {
        return b.length>=12 && (kind==JPEG && (b[0]&255)==255 && (b[1]&255)==216 && (b[2]&255)==255 ||
                kind==PNG && Arrays.equals(Arrays.copyOf(b,8),new byte[]{(byte)137,80,78,71,13,10,26,10}) ||
                kind==MP4 && b[4]=='f' && b[5]=='t' && b[6]=='y' && b[7]=='p' && ByteBuffer.wrap(b,0,4).getInt()>=8);
    }
    private CastProtocol(){}
}
