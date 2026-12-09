package com.sockc.unicomhook;
import java.util.*;

/** Single immutable preferences snapshot for daily counters; no device or account identifiers added. */
final class AdStatsSnapshot {
    private final Map<String,?> values;
    private final int day;
    private final Set<String> sdkPackages;
    AdStatsSnapshot(Map<String,?> source,int day){this.values=new HashMap<>(source);this.day=day;this.sdkPackages=findPackages();}
    int count(String pkg,String feature,String event){
        String key=pkg+"."+feature+"."+event;Object n=values.get(key);
        return Integer.valueOf(day).equals(values.get(key+".day"))&&n instanceof Integer&&((Integer)n)>0?(Integer)n:0;
    }
    String compat(String pkg,String feature){
        String key=pkg+"."+feature+".compat";Object value=values.get(key);
        return Integer.valueOf(day).equals(values.get(key+".day"))&&value instanceof String?(String)value:"";
    }
    boolean historicalCompat(String pkg,String feature){return values.get(pkg+"."+feature+".compat") instanceof String&&compat(pkg,feature).isEmpty();}
    Set<String> packages(){return sdkPackages;}
    private Set<String> findPackages(){
        Set<String> result=new TreeSet<>();
        for(Map.Entry<String,?> item:values.entrySet()){
            String key=item.getKey();if(!key.endsWith(".day")||!Integer.valueOf(day).equals(item.getValue()))continue;
            int sdk=key.lastIndexOf(".sdk.");
            if(sdk<=0)continue;
            String pkg=key.substring(0,sdk),tail=key.substring(sdk+5,key.length()-4);
            int sep=tail.indexOf('.');
            if(sep<=0||!AppConfigPolicy.validPackage(pkg)||!AdSdkDetector.known(tail.substring(0,sep)))continue;
            String event=tail.substring(sep+1);
            if(!Arrays.asList("detected","installed","shown","reward_event","hidden","adapter_fallback","ad_clicked","late_detected").contains(event))continue;
            if(count(pkg,"sdk."+tail.substring(0,sep),event)>0)result.add(pkg);
        }
        return Collections.unmodifiableSet(result);
    }
    long sdkTotal(String event){
        long total=0;for(String pkg:packages())for(String[] sdk:AdSdkDetector.SDK)total+=count(pkg,"sdk."+sdk[0],event);return total;
    }
    long admobRewardTotal(){
        String suffix="."+FeatureRegistry.UNIVERSAL_REWARDED_CLOSE+".reward_event";
        long total=0;for(String key:values.keySet())if(key.endsWith(suffix)){
            String pkg=key.substring(0,key.length()-suffix.length());
            if(AppConfigPolicy.validPackage(pkg))total+=count(pkg,FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,"reward_event");
        }return total;
    }
    int sdkObserved(String pkg){
        int n=0;for(String[] sdk:AdSdkDetector.SDK){String f="sdk."+sdk[0];if(count(pkg,f,"detected")>0||count(pkg,f,"installed")>0||count(pkg,f,"adapter_fallback")>0)n++;}return n;
    }
    String sdkSummary(String pkg,String sdk){
        String f="sdk."+sdk;
        int detected=count(pkg,f,"detected"),installed=count(pkg,f,"installed"),shown=count(pkg,f,"shown"),reward=count(pkg,f,"reward_event"),hidden=count(pkg,f,"hidden"),clicked=count(pkg,f,"ad_clicked"),fallback=count(pkg,f,"adapter_fallback");
        if("admob".equals(sdk))reward=count(pkg,FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,"reward_event");
        return (count(pkg,f,"late_detected")>0?"延迟检测到 SDK · 重启后重新匹配":installed>0?"今日匹配具体接口":detected>0?"今日检测到 SDK 类":"今日未检测")
            +" · 展示 "+shown+" · 奖励回调 "+reward+" · 退出 "+hidden+" · 点击 "+clicked+" · 回退 "+fallback;
    }
}
