package com.liquidglasstv.launcher.web;

/** Fail closed. These exact optional packages overlap our existing allowlist and one documented firmware. */
final class AdbOptimizerPolicy {
    static boolean supported(String model,String device,int sdk,String display,String manufacturer){
        return sdk==28 && "MIBOX3".equals(model) && "once".equals(device)
                && "xiaomi".equalsIgnoreCase(manufacturer) && "PI.3934".equals(display);
    }
    static boolean candidate(String pkg){
        return "com.google.android.feedback".equals(pkg)||"com.miui.tv.analytics".equals(pkg);
    }
    static boolean reversibleBefore(int state){return state==0||state==1;}
    static String command(String pkg,int state){
        if(!candidate(pkg))throw new IllegalArgumentException("Protected package");
        String verb;
        switch(state){
            case 0: verb="default-state";break;
            case 1: verb="enable";break;
            case 3: verb="disable-user";break;
            default: throw new IllegalArgumentException("Invalid package state");
        }
        return "pm "+verb+" --user 0 "+pkg;
    }
    private AdbOptimizerPolicy(){}
}
