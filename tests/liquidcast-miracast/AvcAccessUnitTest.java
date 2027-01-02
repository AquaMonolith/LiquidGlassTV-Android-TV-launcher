package com.liquidglasstv.launcher.liquidcast.miracast;

import java.util.Arrays;

/** The scanner must not copy large IDR or non-IDR payloads. */
public final class AvcAccessUnitTest {
    private static void require(boolean actual,String label){if(!actual)throw new AssertionError(label);}
    private static byte[] concat(byte[]... parts){
        int n=0;for(byte[] p:parts)n+=p.length;byte[] out=new byte[n];int pos=0;
        for(byte[] p:parts){System.arraycopy(p,0,out,pos,p.length);pos+=p.length;}return out;
    }
    private static byte[] bytes(int... x){byte[] b=new byte[x.length];for(int i=0;i<x.length;i++)b[i]=(byte)x[i];return b;}
    public static void main(String[] args){
        byte[] sps=bytes(0,0,1,0x67,0x42,0x20,0xff),pps=bytes(0,0,0,1,0x68,0x55);
        byte[] idr=new byte[1_000_000];Arrays.fill(idr,(byte)0xab);idr[0]=0;idr[1]=0;idr[2]=1;idr[3]=0x65;
        byte[] au=concat(sps,pps,idr);AvcAccessUnit.Scan scan=AvcAccessUnit.scan(au);
        require(scan.key,"IDR detected");
        require(Arrays.equals(scan.sps,bytes(0,0,0,1,0x67,0x42,0x20,0xff)),"SPS normalized");
        require(Arrays.equals(scan.pps,bytes(0,0,0,1,0x68,0x55)),"PPS normalized");
        require(scan.copiedBytes()==14,"1MB access unit only copies 14 CSD bytes");
        scan=AvcAccessUnit.scan(bytes(0,0,1,0x41,0xff));require(!scan.key&&scan.sps==null&&scan.pps==null,"non-IDR");
        scan=AvcAccessUnit.scan(bytes(0,0,1,0x65));require(scan.key&&scan.copiedBytes()==0,"single key NAL");
        scan=AvcAccessUnit.scan(bytes(0,0,1));require(!scan.key&&scan.copiedBytes()==0,"empty trailing start code");
        scan=AvcAccessUnit.scan(bytes(99,98,97));require(!scan.key&&scan.copiedBytes()==0,"no start code");
        byte[] big=new byte[4100];Arrays.fill(big,(byte)0x55);big[0]=0;big[1]=0;big[2]=1;big[3]=0x67;
        scan=AvcAccessUnit.scan(big);require(scan.sps==null,"oversized CSD rejected");
        require(au[3]==0x67&&idr[4]==(byte)0xab,"source bytes preserved");
        System.out.println("PASS: 10 AVC Annex-B scan checks; 1MB payload copied 0, CSD copied 14 bytes");
    }
}
