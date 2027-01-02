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
    private long firstPtsUs,observedNs,firstNs,masterNominalNs,masterActualNs;
    private boolean audioMaster;
    private double masterSlope=1.0;
    private final java.util.ArrayDeque<long[]> audioSamples=new java.util.ArrayDeque<>();
    // Delayed/batched frame callbacks need historical audio anchors, independent of the short live fit.
    private final java.util.ArrayDeque<long[]> presentationSamples=new java.util.ArrayDeque<>();
    private static final int PRESENTATION_HISTORY=128;
    private static final long MAX_MEASURED_INTERVAL_NS=400_000_000L,MAX_END_EXTRAPOLATION_NS=100_000_000L;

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
    private long nominalDelta(long ptsUs,long nowNs){
        long elapsedUs=(nowNs-firstNs)/1000;
        // Independent PES tracks can start on opposite sides of the 33-bit wrap.
        long residual=Math.floorMod(Math.floorMod(ptsUs,PERIOD_US)
            -Math.floorMod(firstPtsUs,PERIOD_US)-Math.floorMod(elapsedUs,PERIOD_US)+PERIOD_US/2,PERIOD_US)-PERIOD_US/2;
        return LEAD_NS+residual*1000;
    }
    private long masterTime(long nominalNs){
        return audioMaster?masterActualNs+Math.round((nominalNs-masterNominalNs)*masterSlope):nominalNs;
    }
    private long delta(long ptsUs,long nowNs){return masterTime(nowNs+nominalDelta(ptsUs,nowNs))-nowNs;}
    synchronized boolean canSubmit(long ptsUs,long nowNs){
        // Before startup, feed codecs in their own bounded buffers to initialize.
        // Afterwards retain future compressed inputs, instead of decoding them
        // far ahead and then dropping a valid future decoded frame.
        return ptsUs>=0&&(!started(nowNs)||delta(ptsUs,nowNs)<=INPUT_LEAD_NS);
    }
    // Fit the measured audio sample clock over a short bounded history. A fixed
    // offset cannot follow a sink that advances at a different measured sample rate.
    synchronized boolean audioMasterReady(){return audioMaster;}
    synchronized long anchorAudio(long nominalNs,long actualNs){
        long offset=actualNs-nominalNs;
        if(!armed||Math.abs(offset)>500_000_000L)throw new IllegalStateException("Audio clock outside receiver latency bound");
        if(audioMaster&&(nominalNs<=masterNominalNs||actualNs<=masterActualNs))
            throw new IllegalStateException("Non-monotonic audio presentation timestamps");
        long residual=audioMaster?actualNs-masterTime(nominalNs):0;
        long[] sample={nominalNs,actualNs};
        audioSamples.addLast(sample);
        presentationSamples.addLast(sample);
        while(presentationSamples.size()>PRESENTATION_HISTORY)presentationSamples.removeFirst();
        while(audioSamples.size()>6)audioSamples.removeFirst();
        long[] oldest=audioSamples.peekFirst();
        long dn=nominalNs-oldest[0];
        if(dn>=100_000_000L){
            double measured=(double)(actualNs-oldest[1])/dn;
            // Keep the receiver's extrapolation bounded even on a contended emulator.
            masterSlope=Math.max(0.8,Math.min(1.25,measured));
        }
        masterNominalNs=nominalNs;masterActualNs=actualNs;audioMaster=true;
        return residual;
    }
    synchronized double audioSlope(){return masterSlope;}
    synchronized long audioTarget(long ptsUs,long nowNs){
        if(!started(nowNs)||ptsUs<0)return INVALID;
        // PCM stays in sequence, even if its nominal wall-time is late. Its bounded
        // mailbox, decoder queue, and hardware FIFO provide real backpressure.
        long nominal=nominalDelta(ptsUs,nowNs);
        if(nominal>EARLY_LIMIT_NS+500_000_000L)return INVALID;
        return nowNs+nominal;
    }
    /** Unclipped target for frame pacing: future frames wait, genuinely late frames fail/drop. */
    synchronized long videoTarget(long ptsUs,long nowNs){
        if(!started(nowNs)||ptsUs<0||(audioExpected&&!audioMaster))return INVALID;
        return nowNs+delta(ptsUs,nowNs);
    }
    private long interpolate(long nominal,long[] lo,long[] hi){
        long span=hi[0]-lo[0];
        if(span<=0||span>MAX_MEASURED_INTERVAL_NS)return INVALID;
        return lo[1]+Math.round((nominal-lo[0])*((double)(hi[1]-lo[1])/span));
    }
    /** A real video callback is compared to the measured audio-time bracket, not an affine
     * prediction recomputed with a newer slope. Wait for a following audio anchor during play;
     * use only a bounded two-anchor extrapolation at a session edge. No timestamp is synthesized. */
    synchronized long measuredPresentationErrorNs(long ptsUs,long actualNs,boolean finishing){
        if(!armed||ptsUs<0||actualNs<=0)return INVALID;
        if(!audioExpected)return presentationErrorNs(ptsUs,actualNs);
        if(presentationSamples.size()<2)return INVALID;
        long nominal=actualNs+nominalDelta(ptsUs,actualNs);
        long[] before=null,older=null,first=presentationSamples.peekFirst();
        for(long[] sample:presentationSamples){
            if(nominal==sample[0])return actualNs-sample[1];
            if(nominal<sample[0]){
                if(before==null){
                    if(first[0]-nominal>MAX_END_EXTRAPOLATION_NS)return INVALID;
                    // Need the first interval, not a projection from the latest anchor.
                    java.util.Iterator<long[]> it=presentationSamples.iterator();before=it.next();sample=it.next();
                }
                long measured=interpolate(nominal,before,sample);
                return measured==INVALID?INVALID:actualNs-measured;
            }
            older=before;before=sample;
        }
        if(!finishing||older==null||nominal-before[0]>MAX_END_EXTRAPOLATION_NS)return INVALID;
        long measured=interpolate(nominal,older,before);
        return measured==INVALID?INVALID:actualNs-measured;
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
