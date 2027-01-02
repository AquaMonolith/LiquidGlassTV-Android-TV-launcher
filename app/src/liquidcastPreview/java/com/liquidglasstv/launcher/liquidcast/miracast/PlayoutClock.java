package com.liquidglasstv.launcher.liquidcast.miracast;

/** One PTS-to-monotonic clock per session, shared by both decoders. No device clock or wall time. */
final class PlayoutClock {
    // 33-bit MPEG-TS 90 kHz PTS rollover, rounded to microseconds.
    static final long PERIOD_US=((1L<<33)*1_000_000L+45_000)/90_000;
    static final long LEAD_NS=160_000_000L, EARLY_LIMIT_NS=500_000_000L, LATE_LIMIT_NS=150_000_000L;
    static final long STARTUP_LIMIT_NS=1_000_000_000L, INPUT_LEAD_NS=350_000_000L;
    static final long INVALID=Long.MIN_VALUE;
    private final boolean audioExpected, requirePrimed;
    private boolean observed,armed,videoReady,audioReady;
    private long firstPtsUs,observedNs,firstNs,audioOffsetNs;
    private boolean audioMaster;

    PlayoutClock(boolean audioExpected){this(audioExpected,false);}
    PlayoutClock(boolean audioExpected,boolean requirePrimed){this.audioExpected=audioExpected;this.requirePrimed=requirePrimed;}
    synchronized void observe(long ptsUs,long nowNs){
        if(!observed&&ptsUs>=0){firstPtsUs=ptsUs;observedNs=nowNs;observed=true;}
    }
    synchronized void decoderReady(boolean audio,long nowNs){
        if(audio)audioReady=true;else videoReady=true;
        started(nowNs);
    }
    synchronized boolean started(long nowNs){
        if(!armed&&observed&&requirePrimed&&nowNs-observedNs>STARTUP_LIMIT_NS)
            throw new IllegalStateException("Audio/video pre-roll did not complete within startup bound");
        if(!armed&&observed&&((videoReady&&(!audioExpected||audioReady))||(!requirePrimed&&nowNs-observedNs>=STARTUP_LIMIT_NS))){
            // Wait only once for the selected codecs, but never shift the clock
            // by more than one second even if codec initialization takes longer.
            firstNs=observedNs+Math.min(STARTUP_LIMIT_NS,Math.max(0,nowNs-observedNs));armed=true;
        }
        return armed;
    }
    private long delta(long ptsUs,long nowNs){
        long elapsedUs=(nowNs-firstNs)/1000;
        // Independent PES tracks can start on opposite sides of the 33-bit wrap.
        long residual=Math.floorMod(Math.floorMod(ptsUs,PERIOD_US)
            -Math.floorMod(firstPtsUs,PERIOD_US)-Math.floorMod(elapsedUs,PERIOD_US)+PERIOD_US/2,PERIOD_US)-PERIOD_US/2;
        return LEAD_NS+residual*1000+audioOffsetNs;
    }
    synchronized boolean canSubmit(long ptsUs,long nowNs){
        // Before startup, feed codecs in their own bounded buffers to initialize.
        // Afterwards retain future compressed inputs, instead of decoding them
        // far ahead and then dropping a valid future decoded frame.
        return ptsUs>=0&&(!started(nowNs)||delta(ptsUs,nowNs)<=INPUT_LEAD_NS);
    }
    // Android audio presentation timestamps are the authoritative playout clock once available.
    // Initial offset is acquired once. Later observations apply bounded corrections rather than jumps.
    synchronized boolean audioMasterReady(){return audioMaster;}
    synchronized long anchorAudio(long measuredOffsetNs){
        if(!armed||Math.abs(measuredOffsetNs)>500_000_000L)throw new IllegalStateException("Audio clock outside receiver latency bound");
        if(!audioMaster){audioMaster=true;audioOffsetNs=measuredOffsetNs;return 0;}
        long residual=measuredOffsetNs-audioOffsetNs;
        audioOffsetNs+=Math.max(-10_000_000L,Math.min(10_000_000L,residual/4));
        return residual;
    }
    synchronized long audioTarget(long ptsUs,long nowNs){
        if(!started(nowNs)||ptsUs<0)return INVALID;
        // PCM stays in sequence, even if its nominal wall-time is late. Its bounded
        // mailbox, decoder queue, and hardware FIFO provide real backpressure.
        long nominal=delta(ptsUs,nowNs)-audioOffsetNs;
        if(nominal>EARLY_LIMIT_NS+500_000_000L)return INVALID;
        return nowNs+nominal;
    }
    synchronized long presentationErrorNs(long ptsUs,long nowNs){
        return armed&&ptsUs>=0?-delta(ptsUs,nowNs):INVALID;
    }
    synchronized long target(long ptsUs,long nowNs){
        if(!started(nowNs)||ptsUs<0)return INVALID;
        long deltaNs=delta(ptsUs,nowNs);
        if(deltaNs>EARLY_LIMIT_NS||deltaNs< -LATE_LIMIT_NS)return INVALID;
        return nowNs+deltaNs;
    }
}
