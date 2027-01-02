package com.liquidglasstv.launcher.web;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Coordinates cancellation with the point at which a package command may have
 * reached the daemon. A disconnected transport cannot prove that a PM call stopped.
 * Access is serialized with AdbOptimizer's session lock; the class is independently testable.
 */
final class AdbOperation {
    enum Phase { IDLE, CONFIRMATION, WORKING, MUTATION }
    enum Disconnect { IMMEDIATE, CANCEL_WORKER, WAIT_FOR_MUTATION }
    // An old web session may close while its package operation is still being verified.
    // A replacement session must not open another PM operation during that window.
    private static final AtomicReference<AdbOperation> mutationOwner=new AtomicReference<>();
    private Phase phase=Phase.IDLE;
    private boolean disconnectRequested;

    synchronized boolean busy(){return phase!=Phase.IDLE;}
    synchronized boolean active(){return phase!=Phase.IDLE&&!disconnectRequested;}
    synchronized boolean disconnectPending(){return disconnectRequested;}
    boolean otherMutation(){
        AdbOperation owner=mutationOwner.get();
        return owner!=null&&owner!=this;
    }
    synchronized void begin(){
        if(busy())throw new IllegalStateException("Operation already active");
        phase=Phase.CONFIRMATION;
        disconnectRequested=false;
    }
    synchronized boolean beginWork(){
        if(!active()||phase!=Phase.CONFIRMATION)return false;
        phase=Phase.WORKING;
        return true;
    }
    synchronized boolean beginMutation(){
        if(!active()||phase!=Phase.WORKING||!mutationOwner.compareAndSet(null,this))return false;
        phase=Phase.MUTATION;
        return true;
    }
    synchronized Disconnect requestDisconnect(){
        if(phase==Phase.IDLE||phase==Phase.CONFIRMATION){
            phase=Phase.IDLE;disconnectRequested=false;
            return Disconnect.IMMEDIATE;
        }
        disconnectRequested=true;
        return phase==Phase.MUTATION?Disconnect.WAIT_FOR_MUTATION:Disconnect.CANCEL_WORKER;
    }
    synchronized String finish(String result){
        if(phase==Phase.MUTATION&&!"disabled".equals(result)&&!"restored".equals(result))result="error";
        if(disconnectRequested){
            if(phase==Phase.MUTATION){
                // Even if cancellation arrived before a command byte was sent, conservatively
                // require the worker's verified result. An error is never reported as cancellation.
                if("disabled".equals(result)||"restored".equals(result))result+="_disconnected";
                else result="error";
            }else result="disconnected";
        }
        phase=Phase.IDLE;disconnectRequested=false;
        mutationOwner.compareAndSet(this,null);
        return result;
    }
}
