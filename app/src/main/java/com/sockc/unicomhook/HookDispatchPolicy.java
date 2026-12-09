package com.sockc.unicomhook;
import java.util.*;

/** One verified configuration per dispatch; shared delegates execute only once. */
final class HookDispatchPolicy {
    private static final String POPUP="com.sockc.unicomhook.MarketingPopupHook";
    static boolean ready(boolean providerReady,String requested,String actual){
        return providerReady&&requested!=null&&!requested.isEmpty()&&requested.equals(actual);
    }
    static String processKey(String pkg,String process){return pkg+"|"+(process==null?pkg:process);}
    static String delegate(String name){
        return "com.sockc.unicomhook.HelloHook".equals(name)?POPUP:name;
    }
    static boolean eligible(String name,String pkg,String process){
        return pkg!=null&&(!POPUP.equals(delegate(name))||process==null||pkg.equals(process));
    }
    static final class Result{
        final boolean success;final String error;
        Result(boolean success,String error){this.success=success;this.error=error;}
    }
    private final Map<String,Result> results=new HashMap<>();
    Result result(String name){return results.get(delegate(name));}
    void record(String name,boolean success,String error){results.putIfAbsent(delegate(name),new Result(success,error));}
}
