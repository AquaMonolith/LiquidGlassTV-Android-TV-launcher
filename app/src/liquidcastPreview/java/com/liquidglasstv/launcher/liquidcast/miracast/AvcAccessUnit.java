package com.liquidglasstv.launcher.liquidcast.miracast;

/** Read Annex-B NAL headers without allocating a copy of every high-resolution access unit. */
final class AvcAccessUnit {
    static final class Scan {
        boolean key;
        byte[] sps,pps;
        int copiedBytes(){return (sps==null?0:sps.length)+(pps==null?0:pps.length);}
    }
    private static int prefix(byte[] a,int i){
        if(i+3>=a.length||a[i]!=0||a[i+1]!=0)return 0;
        if(a[i+2]==1)return 3;
        return a[i+2]==0&&a[i+3]==1?4:0;
    }
    static Scan scan(byte[] a){
        Scan out=new Scan();int nal=-1;
        for(int i=0;i+3<a.length;i++){
            int length=prefix(a,i);if(length==0)continue;
            if(nal>=0)read(out,a,nal,i);
            nal=i+length;i+=length-1;
        }
        if(nal>=0)read(out,a,nal,a.length);
        return out;
    }
    private static void read(Scan out,byte[] a,int from,int end){
        if(from>=end)return;
        int type=a[from]&31;
        if(type==5)out.key=true;
        int len=end-from;
        // Only the small codec initialization NALs need a private copy.
        if((type==7||type==8)&&len<4096){
            byte[] copy=new byte[len+4];copy[3]=1;System.arraycopy(a,from,copy,4,len);
            if(type==7)out.sps=copy;else out.pps=copy;
        }
    }
}
