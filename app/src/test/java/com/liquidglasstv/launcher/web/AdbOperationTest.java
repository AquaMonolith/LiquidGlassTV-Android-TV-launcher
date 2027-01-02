package com.liquidglasstv.launcher.web;

import org.junit.Test;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.*;
import static org.junit.Assert.*;

public class AdbOperationTest {
    @Test public void disconnectBeforeConsentDoesNotStartWorker(){
        AdbOperation op=new AdbOperation();
        op.begin();
        assertEquals(AdbOperation.Disconnect.IMMEDIATE,op.requestDisconnect());
        assertFalse(op.busy());assertFalse(op.beginWork());assertFalse(op.beginMutation());
    }
    @Test public void disconnectWhileReadOnlyWorkerBlocksMutationAndRetainsBusy(){
        AdbOperation op=new AdbOperation();
        op.begin();assertTrue(op.beginWork());
        assertEquals(AdbOperation.Disconnect.CANCEL_WORKER,op.requestDisconnect());
        assertTrue(op.busy());assertFalse(op.active());assertFalse(op.beginMutation());
        assertEquals("disconnected",op.finish("error"));assertFalse(op.busy());
    }
    @Test public void disconnectDuringPmWaitsForObserveAndJournal()throws Exception{
        AdbOperation op=new AdbOperation();
        op.begin();assertTrue(op.beginWork());
        CountDownLatch commandStarted=new CountDownLatch(1),completeCommand=new CountDownLatch(1),observed=new CountDownLatch(1);
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try {
            Future<String> result=worker.submit(()->{
                assertTrue(op.beginMutation());commandStarted.countDown();
                assertTrue(completeCommand.await(5,TimeUnit.SECONDS));
                observed.countDown();
                return op.finish("disabled");
            });
            assertTrue(commandStarted.await(5,TimeUnit.SECONDS));
            assertEquals(AdbOperation.Disconnect.WAIT_FOR_MUTATION,op.requestDisconnect());
            assertTrue(op.busy());assertTrue(op.disconnectPending());assertFalse(op.active());
            assertEquals(1,observed.getCount());assertFalse(result.isDone());
            AdbOperation replacement=new AdbOperation();assertTrue(replacement.otherMutation());
            replacement.begin();assertTrue(replacement.beginWork());assertFalse(replacement.beginMutation());
            replacement.finish("error");
            completeCommand.countDown();
            assertEquals("disabled_disconnected",result.get(5,TimeUnit.SECONDS));
            assertEquals(0,observed.getCount());assertFalse(op.busy());
            assertFalse(replacement.otherMutation());
        }finally{completeCommand.countDown();worker.shutdownNow();op.finish("error");}
    }
    @Test public void failureAfterMutationBoundaryNeverClaimsCancelled(){
        AdbOperation op=new AdbOperation();op.begin();assertTrue(op.beginWork());assertTrue(op.beginMutation());
        try {
            assertEquals(AdbOperation.Disconnect.WAIT_FOR_MUTATION,op.requestDisconnect());
            assertTrue(op.busy());assertEquals("error",op.finish("cancelled"));
            assertFalse(op.busy());
        }finally{op.finish("error");}
    }
    @Test public void cancellationAfterDurableBackupPreventsPmAndRetainsRecord()throws Exception{
        AdbOperation op=new AdbOperation();op.begin();assertTrue(op.beginWork());
        AtomicBoolean journal=new AtomicBoolean(),pm=new AtomicBoolean();
        try{
            AdbMutationGuard.execute(()->{if(!op.active())throw new IOException("Session ended");},
                    ()->journal.set(true),()->{},
                    ()->{
                        // This models the real final authorization-to-command race.
                        assertEquals(AdbOperation.Disconnect.CANCEL_WORKER,op.requestDisconnect());
                        if(!op.beginMutation())throw new IOException("Session ended");
                        pm.set(true);
                    },()->fail("No PM"),()->journal.set(false));
            fail("Cancellation ignored");
        }catch(IOException expected){
            assertTrue(op.busy());assertTrue(journal.get());assertFalse(pm.get());
            assertEquals("disconnected",op.finish("error"));
        }finally{op.finish("error");}
    }
    @Test public void failedVerificationAfterPmRetainsRecordAndNeverReportsCancelled()throws Exception{
        AdbOperation op=new AdbOperation();op.begin();assertTrue(op.beginWork());
        AtomicBoolean journal=new AtomicBoolean(),pm=new AtomicBoolean();
        try{
            AdbMutationGuard.execute(()->{if(!op.active())throw new IOException("Session ended");},
                    ()->journal.set(true),()->{},
                    ()->{assertTrue(op.beginMutation());pm.set(true);assertEquals(AdbOperation.Disconnect.WAIT_FOR_MUTATION,op.requestDisconnect());},
                    ()->{throw new IOException("Outcome unknown");},()->journal.set(false));
            fail("Unverified result accepted");
        }catch(IOException expected){
            assertTrue(op.busy());assertTrue(journal.get());assertTrue(pm.get());
            assertEquals("error",op.finish("cancelled"));
        }finally{op.finish("error");}
    }
    @Test public void disconnectRacesMutationBoundaryWithoutBothWinning()throws Exception{
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try{
            for(int i=0;i<100;i++){
                AdbOperation op=new AdbOperation();op.begin();assertTrue(op.beginWork());
                CountDownLatch start=new CountDownLatch(1);
                Future<Boolean> mutate=pool.submit(()->{start.await();return op.beginMutation();});
                Future<AdbOperation.Disconnect> cancel=pool.submit(()->{start.await();return op.requestDisconnect();});
                start.countDown();
                try{
                    boolean began=mutate.get(5,TimeUnit.SECONDS);
                    assertEquals(began?AdbOperation.Disconnect.WAIT_FOR_MUTATION:AdbOperation.Disconnect.CANCEL_WORKER,cancel.get(5,TimeUnit.SECONDS));
                    assertTrue(op.busy());
                }finally{op.finish("error");}
            }
        }finally{pool.shutdownNow();}
    }
}
