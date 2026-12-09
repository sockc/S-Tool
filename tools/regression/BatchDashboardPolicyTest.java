package com.sockc.unicomhook;
import java.util.*;
public final class BatchDashboardPolicyTest {
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    private static void reject(Runnable r,String msg){boolean rejected=false;try{r.run();}catch(IllegalArgumentException|IllegalStateException e){rejected=true;}check(rejected,msg);}
    private static void event(Map<String,Object> m,String pkg,String feature,String event,int day,int value){
        String k=pkg+"."+feature+"."+event;m.put(k,value);m.put(k+".day",day);
    }
    public static void main(String[] args){
        String a="com.example.a",b="com.example.b",foreign="com.example.foreign",airvoy="com.airvoy.airvoy";
        Set<String> eligible=new HashSet<>(Arrays.asList(a,b,airvoy));
        Map<String,Object> vals=new HashMap<>();
        vals.put(FeatureRegistry.UNIVERSAL_TOOLS,false);
        String reward=FeatureRegistry.universalAppKey(FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,a),foreignKey=FeatureRegistry.universalAppKey(FeatureRegistry.UNIVERSAL_AD_BANNER,foreign);
        vals.put(reward,true);vals.put(foreignKey,true);
        reject(()->BatchAdPolicy.validate(Collections.emptyList(),eligible),"no selection");
        reject(()->BatchAdPolicy.validate(Arrays.asList(a,foreign),eligible),"foreign rejected");
        reject(()->BatchAdPolicy.validate(Arrays.asList(a,airvoy),eligible),"Airvoy rejected");
        reject(()->BatchAdPolicy.changes(vals,Arrays.asList(a,b),eligible,true,false),"global confirmation");
        check(BatchAdPolicy.validate(Arrays.asList(a,a,b),eligible).size()==2,"dedupe");
        Map<String,Boolean> on=BatchAdPolicy.changes(vals,Arrays.asList(a,b),eligible,true,true);
        check(!on.containsKey(reward)&&!on.containsKey(foreignKey),"unrelated choices excluded");
        check(on.get(FeatureRegistry.UNIVERSAL_TOOLS),"global parent");
        vals.putAll(on);
        check(OrdinaryAdPreset.effective(vals,a)==7&&OrdinaryAdPreset.effective(vals,b)==7,"both enabled");
        Map<String,Boolean> off=BatchAdPolicy.changes(vals,Arrays.asList(a,b),eligible,false,false);
        check(off.size()==14,"only 14 app keys");
        vals.putAll(off);
        check(OrdinaryAdPreset.selected(vals,a)==0&&OrdinaryAdPreset.selected(vals,b)==0,"both disabled");
        check(vals.get(reward).equals(true)&&vals.get(foreignKey).equals(true),"preserve unrelated");
        check(vals.get(FeatureRegistry.UNIVERSAL_TOOLS).equals(true),"global retained");
        List<String> many=new ArrayList<>();for(int i=0;i<41;i++)many.add("com.example.app"+i);
        Set<String> installed=new HashSet<>(many);
        check(BatchAdPolicy.validate(many.subList(0,40),installed).size()==40,"max limit");
        reject(()->BatchAdPolicy.validate(many,installed),"too many");
        String pkg="com.example.sdk.reader",other="com.example.other",old="com.example.old",f="sdk.max";
        Map<String,Object> events=new HashMap<>();int day=2026344;
        event(events,pkg,f,"detected",day,1);event(events,pkg,f,"shown",day,5);event(events,pkg,f,"reward_event",day,3);
        event(events,other,"sdk.gdt","installed",day,1);event(events,other,"sdk.gdt","reward_event",day,2);
        event(events,other,"sdk.admob","detected",day,1);event(events,other,FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,"reward_event",day,4);
        event(events,old,f,"reward_event",day-1,99);event(events,old,"sdk.unknown","detected",day,99);
        event(events,old,f,"unknown",day,99);event(events,old,f,"shown",day,0);
        AdStatsSnapshot snap=new AdStatsSnapshot(events,day);
        check(snap.packages().equals(new TreeSet<>(Arrays.asList(pkg,other))),"valid daily packages including sdk segment");
        check(snap.sdkObserved(pkg)==1&&snap.sdkObserved(other)==2,"observed counts");
        check(snap.sdkTotal("shown")==5,"show sum");
        check(snap.sdkTotal("reward_event")==5,"sdk reward sum");
        check(snap.admobRewardTotal()==4,"legacy AdMob reward count");
        check(snap.sdkSummary(other,"admob").contains("奖励回调 4"),"AdMob diagnostic count");
        check(snap.count(old,f,"reward_event")==0,"old day ignored");
        check(snap.count(pkg,f,"hidden")==0,"missing count");
        event(events,pkg,f,"shown",day,100);
        check(snap.sdkTotal("shown")==5,"snapshot immutable");
        System.out.println("PASS "+n+" batch dashboard policy cases");
    }
}
