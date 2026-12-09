package com.sockc.unicomhook;
import java.util.*;
public final class AdProtectionPolicyTest{
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    public static void main(String[] args){
        check(AdProtectionPolicy.protect(true,false,false,false),"reward protects non-Google window");
        check(AdProtectionPolicy.protect(true,true,true,true),"reward wins over ordinary");
        check(AdProtectionPolicy.protect(false,true,false,false),"unknown Google fullscreen protected");
        check(AdProtectionPolicy.protect(false,true,true,false),"unbound ordinary session not trusted");
        check(AdProtectionPolicy.protect(false,true,false,true),"stale ordinary ownership");
        check(!AdProtectionPolicy.protect(false,true,true,true),"bound ordinary window can use own handler");
        check(!AdProtectionPolicy.protect(false,false,false,false),"normal app");
        check(!AdProtectionPolicy.protect(false,false,true,false),"ordinary engine separately guards ordinary clicks");
        check(AdProtectionPolicy.runtimeStatus(false,true,true,10,1,0,1).equals("未配置"),"configuration first");
        check(AdProtectionPolicy.runtimeStatus(true,true,false,10,1,0,1).contains("未连接"),"disconnected");
        check(AdProtectionPolicy.runtimeStatus(true,false,true,10,1,0,1).contains("待 Scope"),"scope pending");
        check(AdProtectionPolicy.runtimeStatus(true,true,true,0,1,0,1).contains("尚无注入"),"not injected");
        check(AdProtectionPolicy.runtimeStatus(true,true,true,10,0,0,1).contains("处理记录"),"processed");
        check(AdProtectionPolicy.runtimeStatus(true,true,true,10,1,1,0).contains("部分"),"partial matching");
        check(AdProtectionPolicy.runtimeStatus(true,true,true,10,1,0,0).contains("尚无处理"),"interface only");
        check(AdProtectionPolicy.runtimeStatus(true,true,true,10,0,1,0).contains("不兼容"),"unsupported");
        check(AdProtectionPolicy.runtimeStatus(true,true,true,10,0,0,0).contains("等待运行诊断"),"injection alone");
        String pkg="com.example.app",cap=FeatureRegistry.UNIVERSAL_AD_BANNER,key=pkg+"."+cap+".compat";
        Map<String,Object> values=new HashMap<>();int day=2026344;
        values.put(key,"compatible");
        AdStatsSnapshot old=new AdStatsSnapshot(values,day);
        check(old.compat(pkg,cap).isEmpty()&&old.historicalCompat(pkg,cap),"legacy compat is historical");
        values.put(key+".day",day-1);
        AdStatsSnapshot yesterday=new AdStatsSnapshot(values,day);
        check(yesterday.compat(pkg,cap).isEmpty()&&yesterday.historicalCompat(pkg,cap),"yesterday not current");
        values.put(key+".day",day);
        AdStatsSnapshot today=new AdStatsSnapshot(values,day);
        check(today.compat(pkg,cap).equals("compatible")&&!today.historicalCompat(pkg,cap),"today match");
        values.put(key,"unsupported");
        check(today.compat(pkg,cap).equals("compatible"),"snapshot remains immutable");
        check(new AdStatsSnapshot(values,day).compat(pkg,cap).equals("unsupported"),"current unsupported");
        check(!today.historicalCompat("com.example.other",cap),"other app");
        System.out.println("PASS "+n+" ad protection and runtime status cases");
    }
}
