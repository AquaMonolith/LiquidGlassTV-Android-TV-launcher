package com.liquidglasstv.launcher.web;

import org.junit.Test;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class AdbMutationGuardTest {
    @Test public void actualTransactionOrderAndFailures()throws Exception{
        List<String> seen=new ArrayList<>();
        AdbMutationGuard.execute(()->seen.add("consent"),()->seen.add("durable"),
                ()->seen.add("fresh"),()->seen.add("pm"),()->seen.add("observe"),()->seen.add("complete"));
        assertEquals(Arrays.asList("consent","durable","consent","fresh","consent","pm","observe","complete"),seen);
        for(String failure:Arrays.asList("consent","durable","fresh","secondConsent","thirdConsent","observe")){
            seen.clear();int[] approvals={0};
            try{
                AdbMutationGuard.execute(()->{
                    seen.add("consent");int n=++approvals[0];
                    if(failure.equals("consent")||n==2&&failure.equals("secondConsent")||n==3&&failure.equals("thirdConsent"))
                        throw new IOException("cancelled");
                },()->{seen.add("durable");if(failure.equals("durable"))throw new IOException("backup failed");},
                ()->{seen.add("fresh");if(failure.equals("fresh"))throw new IOException("state changed");},
                ()->seen.add("pm"),()->{seen.add("observe");if(failure.equals("observe"))throw new IOException("unverified");},
                ()->seen.add("complete"));
                fail("Expected "+failure);
            }catch(IOException expected){
                assertEquals(failure.equals("observe"),seen.contains("pm"));
                assertFalse(seen.contains("complete"));
            }
        }
    }
}
