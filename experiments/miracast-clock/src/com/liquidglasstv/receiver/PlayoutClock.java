package com.liquidglasstv.receiver;

/** One PTS-to-monotonic clock per session, shared by both decoders. No device clock or wall time. */
final class PlayoutClock {
    // 33-bit MPEG-TS 90 kHz PTS rollover, rounded to microseconds.
    static final long PERIOD_US=((1L<<33)*1_000_000L+45_000)/90_000;
    static final long LEAD_NS=160_000_000L, EARLY_LIMIT_NS=500_000_000L, LATE_LIMIT_NS=150_000_000L;
    static final long INVALID=Long.MIN_VALUE;
    private boolean armed;
    private long firstPtsUs, firstNs;

    void observe(long ptsUs,long nowNs){
        if(!armed&&ptsUs>=0){firstPtsUs=ptsUs;firstNs=nowNs;armed=true;}
    }
    long target(long ptsUs,long nowNs){
        if(!armed||ptsUs<0)return INVALID;
        long elapsedUs=(nowNs-firstNs)/1000;
        // The two PES tracks may start on opposite sides of a 33-bit wrap. Select
        // the epoch nearest elapsed media time, not the independent per-PID epoch.
        long residual=Math.floorMod(Math.floorMod(ptsUs,PERIOD_US)
            -Math.floorMod(firstPtsUs,PERIOD_US)-Math.floorMod(elapsedUs,PERIOD_US)+PERIOD_US/2,PERIOD_US)-PERIOD_US/2;
        long deltaNs=LEAD_NS+residual*1000;
        if(deltaNs>EARLY_LIMIT_NS||deltaNs< -LATE_LIMIT_NS)return INVALID;
        return nowNs+deltaNs;
    }
}
