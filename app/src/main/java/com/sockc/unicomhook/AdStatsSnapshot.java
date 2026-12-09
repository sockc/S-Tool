package com.sockc.unicomhook;
import java.util.*;

/** Single immutable preferences snapshot for daily counters; no device or account identifiers added. */
final class AdStatsSnapshot {
    private final Map<String,?> values;
    private final int day;
    AdStatsSnapshot(Map<String,?> source,int day){this.values=new HashMap<>(source);this.day=day;}
    int count(String pkg,String feature,String event){
        String key=pkg+"."+feature+"."+event;Object n=values.get(key);
        return Integer.valueOf(day).equals(values.get(key+".day"))&&n instanceof Integer&&((Integer)n)>0?(Integer)n:0;
    }
    String compat(String pkg,String feature){
        Object value=values.get(pkg+"."+feature+".compat");return value instanceof String?(String)value:"";
    }
    Set<String> packages(){
        Set<String> result=new TreeSet<>();
        for(Map.Entry<String,?> item:values.entrySet()){
            String key=item.getKey();if(!key.endsWith(".day")||!Integer.valueOf(day).equals(item.getValue()))continue;
            int sdk=key.indexOf(".sdk.");
            if(sdk>0){
                String tail=key.substring(sdk+5);int sep=tail.indexOf('.');
                if(sep>0&&AdSdkDetector.known(tail.substring(0,sep))&&AppConfigPolicy.validPackage(key.substring(0,sdk)))result.add(key.substring(0,sdk));
            }
        }
        return result;
    }
    long sdkTotal(String event){
        long total=0;for(String pkg:packages())for(String[] sdk:AdSdkDetector.SDK)total+=count(pkg,"sdk."+sdk[0],event);return total;
    }
    int sdkObserved(String pkg){
        int n=0;for(String[] sdk:AdSdkDetector.SDK){String f="sdk."+sdk[0];if(count(pkg,f,"detected")>0||count(pkg,f,"installed")>0||count(pkg,f,"adapter_fallback")>0)n++;}return n;
    }
    String sdkSummary(String pkg,String sdk){
        String f="sdk."+sdk;
        int detected=count(pkg,f,"detected"),installed=count(pkg,f,"installed"),shown=count(pkg,f,"shown"),reward=count(pkg,f,"reward_event"),hidden=count(pkg,f,"hidden"),clicked=count(pkg,f,"ad_clicked"),fallback=count(pkg,f,"adapter_fallback");
        return (installed>0?"今日匹配具体接口":detected>0?"今日检测到 SDK 类":"今日未检测")
            +" · 展示 "+shown+" · 奖励回调 "+reward+" · 退出 "+hidden+" · 点击 "+clicked+" · 回退 "+fallback;
    }
}
