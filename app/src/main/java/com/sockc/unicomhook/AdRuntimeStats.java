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
    private static final Map<String,Integer> pending = new java.util.LinkedHashMap<>();
    static synchronized void initialize(Context c,String pkg) {
        if(c==null||pkg==null||!pkg.equals(c.getPackageName()))return;
        // One package owns this process-local queue for its entire lifetime.
        if(packageName!=null&&!packageName.equals(pkg))return;
        context=c.getApplicationContext();if(context==null)context=c;packageName=pkg;
    }
    static boolean allowed(String pkg,String feature,String event) {
        if(pkg==null || feature==null || event==null) return false;
        if(feature.startsWith("sdk."))return AdSdkDetector.known(feature.substring(4))&&("detected".equals(event)||"installed".equals(event)
                ||"shown".equals(event)||"reward_event".equals(event)||"hidden".equals(event)||"adapter_fallback".equals(event)||"ad_clicked".equals(event)||"late_detected".equals(event));
        if("warm_confirmed".equals(event)||"protected_session".equals(event)||"ambiguous_ui".equals(event))return FeatureRegistry.UNIVERSAL_SPLASH_SKIP.equals(feature);
        if("reward_event".equals(event))return FeatureRegistry.UNIVERSAL_REWARDED_CLOSE.equals(feature);
        if("store_blocked".equals(event)||"apk_blocked".equals(event)||"native_store_launch".equals(event)||"native_apk_launch".equals(event)||"post_close_store_launch".equals(event)||"post_close_apk_launch".equals(event))return FeatureRegistry.UNIVERSAL_AD_NAV_GUARD.equals(feature);
        if(!("confirmed".equals(event)||"requested".equals(event)||"filtered".equals(event)
                ||"compatible".equals(event)||"unsupported".equals(event)||"fallback".equals(event))) return false;
        if("taobao.cold_splash".equals(feature)||"taobao.warm_splash".equals(feature)) return "com.taobao.taobao".equals(pkg);
        if("yingyongbao".equals(feature)) return "com.tencent.android.qqdownloader".equals(pkg);
        if("tiktok.feed_ads".equals(feature)) return "com.zhiliaoapp.musically".equals(pkg);
        if("hello".equals(feature)) return "com.jingyao.easybike".equals(pkg);
        return FeatureRegistry.UNIVERSAL_SPLASH_SKIP.equals(feature)||FeatureRegistry.UNIVERSAL_MARKETING_POPUP.equals(feature)
                ||FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT.equals(feature)
                ||FeatureRegistry.UNIVERSAL_REWARDED_CLOSE.equals(feature)
                ||FeatureRegistry.UNIVERSAL_AD_BANNER.equals(feature)||FeatureRegistry.UNIVERSAL_WEB_AD_FILTER.equals(feature)||FeatureRegistry.UNIVERSAL_ORDINARY_FULLSCREEN.equals(feature)||FeatureRegistry.UNIVERSAL_AD_NAV_GUARD.equals(feature)||FeatureRegistry.UNIVERSAL_NATIVE_AD.equals(feature);
    }
    static synchronized void emit(String feature,String event,int count) {
        if(context==null||!allowed(packageName,feature,event)||count<=0) return;
        AdEventBatch.add(pending,feature,event,count);
        try {
            if(worker==null) { HandlerThread t=new HandlerThread("S-Tool-AdStats"); t.start(); worker=new Handler(t.getLooper()); }
            if(!scheduled) { scheduled=worker.postDelayed(AdRuntimeStats::flush,250); }
        } catch(Throwable ignored) { pending.clear(); scheduled=false; }
    }
    private static void flush() {
        Map<String,Integer> copy;Context c;String pkg;
        synchronized(AdRuntimeStats.class) {
            copy=new java.util.LinkedHashMap<>(pending);pending.clear();scheduled=false;c=context;pkg=packageName;
        }
        if(c==null||pkg==null)return;
        for(java.util.List<AdEventBatch.Row> rows:AdEventBatch.chunks(copy))try{
            int size=rows.size();String[] features=new String[size],events=new String[size];int[] counts=new int[size];
            for(int i=0;i<size;i++){AdEventBatch.Row r=rows.get(i);features[i]=r.feature;events[i]=r.event;counts[i]=r.count;}
            Bundle b=new Bundle();b.putString(ConfigProvider.KEY_PACKAGE_NAME,pkg);
            b.putStringArray("features",features);b.putStringArray("events",events);b.putIntArray("counts",counts);
            // Do not retry an uncertain IPC outcome (it may already have committed).
            c.getContentResolver().call(ConfigProvider.CONTENT_URI,ConfigProvider.METHOD_AD_BATCH,null,b);
        }catch(Throwable ignored){}
    }
    private static int day(){Calendar c=Calendar.getInstance();return c.get(Calendar.YEAR)*1000+c.get(Calendar.DAY_OF_YEAR);}
    static synchronized void record(Context c,String pkg,String f,String e,int n) {
        recordBatch(c,pkg,java.util.Collections.singletonList(new AdEventBatch.Row(f,e,n)));
    }
    static synchronized void recordBatch(Context c,String pkg,java.util.List<AdEventBatch.Row> rows){
        SharedPreferences p=c.getSharedPreferences(PREF,Context.MODE_PRIVATE);
        int day=day();SharedPreferences.Editor editor=p.edit();
        for(AdEventBatch.Row r:rows){
            String k=pkg+"."+r.feature+"."+r.event;
            int old=p.getInt(k+".day",0)==day?p.getInt(k,0):0;
            editor.putInt(k+".day",day).putInt(k,AdEventBatch.sum(old,r.count));
            if("compatible".equals(r.event)||"unsupported".equals(r.event))
                editor.putString(pkg+"."+r.feature+".compat",r.event).putInt(pkg+"."+r.feature+".compat.day",day);
        }
        editor.apply();
    }
    static synchronized int storageEntries(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE).getAll().size();}
    static synchronized int expiredEntries(Context c){return AdStatsRetention.expired(c.getSharedPreferences(PREF,Context.MODE_PRIVATE).getAll(),day()).size();}
    static synchronized boolean clearExpired(Context c){
        SharedPreferences p=c.getSharedPreferences(PREF,Context.MODE_PRIVATE);SharedPreferences.Editor edit=p.edit();
        for(String key:AdStatsRetention.expired(p.getAll(),day()))edit.remove(key);
        return edit.commit();
    }
    static synchronized boolean clearAll(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE).edit().clear().commit();}
    static AdStatsSnapshot snapshot(Context c){return new AdStatsSnapshot(c.getSharedPreferences(PREF,Context.MODE_PRIVATE).getAll(),day());}
    static int count(Context c,String pkg,String f,String e) {
        SharedPreferences p=c.getSharedPreferences(PREF,Context.MODE_PRIVATE);String k=pkg+"."+f+"."+e;
        return p.getInt(k+".day",0)==day()?p.getInt(k,0):0;
    }
    static final class TodayEntry {
        final String pkg,feature;
        final long[] counts=new long[4];
        TodayEntry(String p,String f){pkg=p;feature=f;}
    }
    static java.util.List<TodayEntry> todayEntries(Context c){
        Map<String,?> all=c.getSharedPreferences(PREF,Context.MODE_PRIVATE).getAll();
        Map<String,TodayEntry> rows=new java.util.LinkedHashMap<>();
        String[] events={"requested","confirmed","filtered","fallback"};
        java.util.List<String> features=new java.util.ArrayList<>(FeatureRegistry.universalCapabilities());
        java.util.Collections.addAll(features,"taobao.cold_splash","taobao.warm_splash","tiktok.feed_ads","hello","yingyongbao");
        int today=day();
        for(Map.Entry<String,?> item:all.entrySet()){
            if(!(item.getValue() instanceof Integer)||((Integer)item.getValue())<=0)continue;
            String key=item.getKey();
            for(int i=0;i<events.length;i++)for(String feature:features){
                String suffix="."+feature+"."+events[i];if(!key.endsWith(suffix))continue;
                String pkg=key.substring(0,key.length()-suffix.length());
                if(!allowed(pkg,feature,events[i])||!Integer.valueOf(today).equals(all.get(key+".day")))continue;
                TodayEntry row=rows.computeIfAbsent(pkg+"|"+feature,k->new TodayEntry(pkg,feature));
                row.counts[i]=(Integer)item.getValue();
            }
        }
        java.util.List<TodayEntry> list=new java.util.ArrayList<>(rows.values());
        list.sort((a,b)->{int n=Long.compare(b.counts[1]+b.counts[2],a.counts[1]+a.counts[2]);return n!=0?n:(a.pkg+a.feature).compareTo(b.pkg+b.feature);});
        return list;
    }
    static long[] todayTotals(Context c){return totals(todayEntries(c));}
    static long[] totals(java.util.List<TodayEntry> entries){long[] totals=new long[4];for(TodayEntry e:entries)for(int i=0;i<4;i++)totals[i]+=e.counts[i];return totals;}
    static String sdkSummary(Context c,String pkg,String sdk){
        return snapshot(c).sdkSummary(pkg,sdk);
    }
    static String summary(Context c,String pkg,String f) {
        return summary(snapshot(c),pkg,f);
    }
    static String summary(AdStatsSnapshot snapshot,String pkg,String f){
        String compat=snapshot.compat(pkg,f);
        return ("compatible".equals(compat)?"今日匹配接口":"unsupported".equals(compat)?"今日接口不兼容":snapshot.historicalCompat(pkg,f)?"历史有接口记录 · 今日待检测":"待检测")
                +" · 今日请求 "+snapshot.count(pkg,f,"requested")+" · 确认控件消失 "+snapshot.count(pkg,f,"confirmed")
                +(FeatureRegistry.UNIVERSAL_WEB_AD_FILTER.equals(f)?" · 脚本过滤 ":" · 列表移除 ")+snapshot.count(pkg,f,"filtered")+" · 回退 "+snapshot.count(pkg,f,"fallback");
    }
}
