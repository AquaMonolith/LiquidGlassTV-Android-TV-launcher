package com.liquidglasstv.launcher.liquidcast.miracast;

/** Distinct presentation slots. Never enqueue multiple overdue frames for the same display vsync. */
final class VideoFramePacer {
    static final long WAIT=Long.MIN_VALUE+1, DROP=Long.MIN_VALUE;
    static final long LEAD_NS=30_000_000L,MIN_SLOT_NS=16_666_667L;
    private long lastSubmitted=PlayoutClock.INVALID;
    long plan(long targetNs,long nowNs){
        if(targetNs==PlayoutClock.INVALID)return WAIT;
        if(targetNs<nowNs-PlayoutClock.LATE_LIMIT_NS||targetNs-nowNs>PlayoutClock.EARLY_LIMIT_NS+500_000_000L)return DROP;
        long slot=Math.max(targetNs,nowNs);
        if(lastSubmitted!=PlayoutClock.INVALID)slot=Math.max(slot,lastSubmitted+MIN_SLOT_NS);
        // Never allow catch-up spacing to hide a real late frame.
        if(slot-targetNs>PlayoutClock.LATE_LIMIT_NS)return DROP;
        if(slot-nowNs>LEAD_NS)return WAIT;
        return slot;
    }
    void submitted(long slotNs){lastSubmitted=slotNs;}
    long lastSubmitted(){return lastSubmitted;}
    void clear(){lastSubmitted=PlayoutClock.INVALID;}
}
