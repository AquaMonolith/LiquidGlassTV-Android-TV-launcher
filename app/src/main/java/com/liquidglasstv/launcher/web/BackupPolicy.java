package com.liquidglasstv.launcher.web;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** Strict schema for reversible launcher settings only. No raw preference dump or privileges. */
final class BackupPolicy {
    private static final Map<String, Predicate<Object>> RULES = new LinkedHashMap<>();
    private static final Map<String,long[]> RANGES = new LinkedHashMap<>();
    private static final Set<String> LONG_KEYS = Collections.singleton("ambient_delay");
    static {
        for (String key : new String[]{"show_clock","show_date","show_greeting","clock_24","show_weather",
                "dock_labels","glass_adaptive","show_wifi","show_control_panel","slideshow","new_year_garland",
                "new_year_tree","ambient_on","night_dim","hide_bloat"}) RULES.put(key,v -> v instanceof Boolean);
        choices("home_layout","cinematic","control_center","islands","classic","compact","focus");
        choices("clock_style","classic","minimal","cinematic","compact");
        choices("weather_style","line","card","strip");
        // Serialize the original values and accept historic snapshots; the launcher migrates
        // unknown/pending to its safe moving mode after restoring.
        choices("display_type","standard","oled","unknown","pending");
        choices("performance_mode","lite","balanced","ultra","auto");
        choices("bg_type","wallpaper","color");
        choices("app_lang","system","ru","en");
        choices("app_sort","name","frequency","date");
        choices("weather_mode","auto","city","coords");
        for (String key : new String[]{"clock_pos_x_pct","clock_pos_y_pct","weather_pos_x_pct",
                "weather_pos_y_pct","dock_pos_x_pct","dock_pos_y_pct","glass_opacity"}) range(key,0,100);
        range("clock_size_sp",1,8192);range("dock_size_dp",1,4096);range("weather_size_pct",50,130);
        range("clock_weight",0,1);range("wallpaper",0,20);range("color",0,3);range("slideshow_interval",0,3);
        RULES.put("ambient_delay",v -> integral(v)&&Arrays.asList(30000L,60000L,120000L,300000L,600000L,900000L).contains(((Number)v).longValue()));
        RULES.put("favorites_order",BackupPolicy::packageList);
        RULES.put("hidden_apps",BackupPolicy::packageList);
        RULES.put("slideshow_set",BackupPolicy::slideshow);
        RULES.put("weather_value",v -> text(v,128)); // launcher independently validates coordinates before fetching
        RULES.put("weather_label",v -> text(v,256));
    }
    private BackupPolicy() {}
    static Set<String> keys(){return Collections.unmodifiableSet(RULES.keySet());}
    static boolean allows(String key,Object value){
        Predicate<Object> rule=RULES.get(key);
        return rule!=null&&(value==null||rule.test(value));
    }
    /** Legacy/broken values must not lock users out of all future settings. Never export invalid raw values. */
    static Object normalized(String key,Object value){
        if(allows(key,value))return value;
        long[] range=RANGES.get(key);
        if(range!=null&&integral(value))
            return (int)Math.max(range[0],Math.min(range[1],((Number)value).longValue()));
        if("slideshow_set".equals(key)&&value instanceof String){
            java.util.LinkedHashSet<Integer> kept=new java.util.LinkedHashSet<>();
            for(String part:((String)value).split(","))try{
                int n=Integer.parseInt(part);if(n>=0&&n<=20)kept.add(n);
            }catch(NumberFormatException ignored){}
            if(kept.isEmpty())return "none";
            StringBuilder result=new StringBuilder();for(int n:kept){if(result.length()>0)result.append(',');result.append(n);}
            return result.toString();
        }
        // Unrecognized old values become absent, the launcher's valid default. Report this in backup metadata.
        return null;
    }
    static boolean isLong(String key){return LONG_KEYS.contains(key);}
    private static boolean integral(Object v){return v instanceof Integer||v instanceof Long;}
    private static void range(String key,long min,long max){RANGES.put(key,new long[]{min,max});RULES.put(key,v -> integral(v)&&((Number)v).longValue()>=min&&((Number)v).longValue()<=max);}
    private static void choices(String key,String... allowed){RULES.put(key,v->v instanceof String&&Arrays.asList(allowed).contains(v));}
    private static boolean text(Object v,int max){
        if(!(v instanceof String)||((String)v).length()>max)return false;
        for(int i=0;i<((String)v).length();i++)if(Character.isISOControl(((String)v).charAt(i)))return false;
        return true;
    }
    private static boolean packageList(Object v){
        if(!text(v,12000))return false;
        String s=(String)v;if(s.isEmpty())return true;
        for(String item:s.split("\\|",-1))if(!item.matches("[A-Za-z0-9_.$-]+(?:/[A-Za-z0-9_.$-]+)?"))return false;
        return true;
    }
    private static boolean slideshow(Object v){
        if(!text(v,128))return false;
        String s=(String)v;if(s.isEmpty()||"none".equals(s))return true;
        java.util.HashSet<Integer> seen=new java.util.HashSet<>();
        for(String item:s.split(",",-1)){
            try{if(!item.matches("[0-9]{1,2}"))return false;int n=Integer.parseInt(item);
                if(n<0||n>20||!seen.add(n))return false;}
            catch(NumberFormatException bad){return false;}
        }
        return true;
    }
}
