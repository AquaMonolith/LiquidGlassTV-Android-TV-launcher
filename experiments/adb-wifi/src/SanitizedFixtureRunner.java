package com.liquidglasstv.experimental;

import org.junit.runner.JUnitCore;
import org.junit.runner.Result;
import org.junit.runner.notification.Failure;

/** Host fixture output contains test counts and failure categories, never bytes or exceptions. */
public final class SanitizedFixtureRunner {
    public static void main(String[] args)throws Exception{
        Class<?>[] classes=new Class<?>[args.length];
        for(int i=0;i<args.length;i++)classes[i]=Class.forName(args[i]);
        Result result=JUnitCore.runClasses(classes);
        for(Failure failure:result.getFailures()){
            System.err.println("Fixture failed: "+failure.getDescription().getMethodName()+":"
                    +failure.getException().getClass().getSimpleName());
        }
        if(!result.wasSuccessful())System.exit(1);
        System.out.println("OK ("+result.getRunCount()+" tests), no fixture transcript");
    }
}
