package com.sockc.unicomhook;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;

/** Local, bounded counters. No page text, video IDs or account data. */
final class AdRuntimeStats {
    private static final String PREF = "s_tool_ad_runtime_v1";
    private static Context context;
    private static String packageName;
    private static Handler worker;
    private static boolean scheduled;
    private static final Map<String,Integer> pending = new HashMap<>();
    static synchronized void initialize(Context c,String pkg) {
        if(c!=null) { context=c.getApplicationContext(); if(context==null) context=c; packageName=pkg; }
    }
    static boolean allowed(String pkg,String feature,String event) {
        if(pkg==null || feature==null || event==null) return false;
        if(!("confirmed".equals(event)||"requested".equals(event)||"filtered".equals(event)
                ||"compatible".equals(event)||"unsupported".equals(event)||"fallback".equals(event))) return false;
        if("taobao.cold_splash".equals(feature)||"taobao.warm_splash".equals(feature)) return "com.taobao.taobao".equals(pkg);
        if("yingyongbao".equals(feature)) return "com.tencent.android.qqdownloader".equals(pkg);
        if("tiktok.feed_ads".equals(feature)) return "com.zhiliaoapp.musically".equals(pkg);
        if("hello".equals(feature)) return "com.jingyao.easybike".equals(pkg);
        return FeatureRegistry.UNIVERSAL_SPLASH_SKIP.equals(feature)||FeatureRegistry.UNIVERSAL_MARKETING_POPUP.equals(feature)
                ||FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT.equals(feature);
    }
    static synchronized void emit(String feature,String event,int count) {
        if(context==null||!allowed(packageName,feature,event)||count<=0) return;
        String key=feature+"|"+event;
        pending.put(key,Math.min(10000,pending.getOrDefault(key,0)+Math.min(count,10000)));
        try {
            if(worker==null) { HandlerThread t=new HandlerThread("S-Tool-AdStats"); t.start(); worker=new Handler(t.getLooper()); }
            if(!scheduled) { scheduled=worker.postDelayed(AdRuntimeStats::flush,250); }
        } catch(Throwable ignored) { pending.clear(); scheduled=false; }
    }
    private static void flush() {
        Map<String,Integer> copy;Context c;String pkg;
        synchronized(AdRuntimeStats.class) {
            copy=new HashMap<>(pending);pending.clear();scheduled=false;c=context;pkg=packageName;
        }
        for(Map.Entry<String,Integer> e:copy.entrySet()) try {
            String[] k=e.getKey().split("\\|",2);
            Bundle b=new Bundle();b.putString(ConfigProvider.KEY_PACKAGE_NAME,pkg);
            b.putString(ConfigProvider.KEY_FEATURE_ID,k[0]);b.putString("event",k[1]);b.putInt("count",e.getValue());
            c.getContentResolver().call(ConfigProvider.CONTENT_URI,ConfigProvider.METHOD_AD_EVENT,null,b);
        }catch(Throwable ignored){}
    }
    private static int day(){Calendar c=Calendar.getInstance();return c.get(Calendar.YEAR)*1000+c.get(Calendar.DAY_OF_YEAR);}
    static synchronized void record(Context c,String pkg,String f,String e,int n) {
        SharedPreferences p=c.getSharedPreferences(PREF,Context.MODE_PRIVATE);
        String k=pkg+"."+f+"."+e;int day=day();
        int old=p.getInt(k+".day",0)==day?p.getInt(k,0):0;
        SharedPreferences.Editor editor=p.edit().putInt(k+".day",day).putInt(k,(int)Math.min(Integer.MAX_VALUE,(long)old+n));
        if("compatible".equals(e)||"unsupported".equals(e)) editor.putString(pkg+"."+f+".compat",e);
        editor.apply();
    }
    static int count(Context c,String pkg,String f,String e) {
        SharedPreferences p=c.getSharedPreferences(PREF,Context.MODE_PRIVATE);String k=pkg+"."+f+"."+e;
        return p.getInt(k+".day",0)==day()?p.getInt(k,0):0;
    }
    static String summary(Context c,String pkg,String f) {
        String compat=c.getSharedPreferences(PREF,Context.MODE_PRIVATE).getString(pkg+"."+f+".compat","");
        return ("compatible".equals(compat)?"已匹配接口":"unsupported".equals(compat)?"接口不兼容":"待检测")
                +" · 今日请求 "+count(c,pkg,f,"requested")+" · 确认控件消失 "+count(c,pkg,f,"confirmed")
                +" · 列表移除 "+count(c,pkg,f,"filtered")+" · 回退 "+count(c,pkg,f,"fallback");
    }
}
