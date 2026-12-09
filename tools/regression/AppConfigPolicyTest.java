package com.sockc.unicomhook;
import java.util.*;

public final class AppConfigPolicyTest {
    private static int n;
    private static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);n++;}
    private interface Action{void run();}
    private static void reject(Action action,String label){boolean failed=false;try{action.run();}catch(IllegalArgumentException|IllegalStateException e){failed=true;}check(failed,label);}
    public static void main(String[] args){
        String tb="com.taobao.taobao",hello="com.jingyao.easybike",other="com.example.other";
        String cap=FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT, tools=FeatureRegistry.UNIVERSAL_TOOLS;
        String mine=FeatureRegistry.universalAppKey(cap,tb), theirs=FeatureRegistry.universalAppKey(cap,other);
        Map<String,Object> values=new HashMap<>();
        values.put(cap,false);values.put(theirs,true);values.put(mine,false);
        check(AppConfigPolicy.dedicated(tb).size()==1,"exact dedicated app");
        check(AppConfigPolicy.dedicated(other).isEmpty(),"no unrelated dedicated");
        check(AppConfigPolicy.dedicated("com.google.android.apps.messaging").size()==2,"both SMS features remain");
        reject(()->AppConfigPolicy.universalChanges(values,cap,tb,true,false),"global gate confirmation");
        check(AppConfigPolicy.universalChanges(values,cap,tb,false,false).equals(Collections.singletonMap(mine,false)),"disable only own selection");
        Map<String,Boolean> enable=AppConfigPolicy.universalChanges(values,cap,tb,true,true);
        check(enable.equals(Map.of(mine,true,cap,true)),"explicit confirmed capability activation");
        check(!enable.containsKey(theirs),"never alter another app selection");
        values.putAll(enable);
        check(AppConfigPolicy.universalChanges(values,cap,hello,true,false).size()==1,"global already on");
        values.put(tools,false);
        reject(()->AppConfigPolicy.universalChanges(values,cap,tb,true,false),"parent confirmation");
        check(AppConfigPolicy.universalChanges(values,cap,tb,true,true).equals(Map.of(mine,true,tools,true)),"confirmed parent activation");
        reject(()->AppConfigPolicy.universalChanges(values,"bad",tb,true,true),"unknown capability");
        values.put(tools,true);
        String privacy=FeatureRegistry.UNIVERSAL_LOCATION;
        values.put(FeatureRegistry.UNIVERSAL_PRIVACY,false);values.put(privacy,true);values.put(FeatureRegistry.universalAppKey(privacy,tb),true);
        check(AppConfigPolicy.globalEnabled(values,privacy),"privacy matches independent hook");
        check(HomeAppPolicy.universalEnabled(values,privacy,tb),"privacy list matches hook");
        FeatureRegistry.Feature taobao=FeatureRegistry.findFeature("taobao"),shared=FeatureRegistry.findFeature("che300");
        check(AppConfigPolicy.dedicatedChanges(tb,taobao,"taobao.cold_splash",false,false).equals(Map.of("taobao.cold_splash",false)),"dedicated child");
        reject(()->AppConfigPolicy.dedicatedChanges(tb,taobao,"tiktok.feed_ads",false,true),"foreign child");
        reject(()->AppConfigPolicy.dedicatedChanges(other,taobao,"taobao",false,true),"foreign package");
        check(AppConfigPolicy.shared(shared),"multi package feature");
        reject(()->AppConfigPolicy.dedicatedChanges("com.car300.activity",shared,"che300",false,false),"shared requires confirmation");
        check(AppConfigPolicy.dedicatedChanges("com.car300.activity",shared,"che300",false,true).size()==1,"shared explicit");
        Set<String> reset=AppConfigPolicy.resetKeys(tb);
        check(reset.containsAll(Arrays.asList("taobao","taobao.cold_splash","taobao.warm_splash",mine)),"own reset");
        check(!reset.contains(cap)&&!reset.contains(tools)&&!reset.contains(theirs)&&!reset.contains("sms_code"),"preserve other keys");
        check(!AppConfigPolicy.resetKeys("com.car300.activity").contains("che300"),"shared preserved");
        check(reset.size()==FeatureRegistry.universalCapabilities().size()+3,"exact key count");
        check(AppConfigPolicy.labels(values,tb).size()==HomeAppPolicy.count(values,tb),"labels count aligned");
        values.put("taobao",false);
        check(!AppConfigPolicy.labels(values,tb).contains("冷启动广告"),"master off hides child");
        check(AppConfigPolicy.labels(values,tb).contains("通知引导屏蔽"),"universal label");
        List<HomeAppPolicy.App> sorted=HomeAppPolicy.sorted(Arrays.asList(new HomeAppPolicy.App("a","A",false,0),new HomeAppPolicy.App("b","B",false,0,true)),false,"");
        check(sorted.get(0).blocked&&sorted.get(0).active(),"verified firewall pinned");
        check(AppConfigPolicy.validPackage(tb),"valid package");
        check(!AppConfigPolicy.validPackage("com.a;reboot")&&!AppConfigPolicy.validPackage("com.a\nreboot")&&!AppConfigPolicy.validPackage("com.a && id"),"reject shell metacharacters");
        check(!AppConfigPolicy.validPackage(null),"null package");
        System.out.println("PASS "+n+" app config policy cases");
    }
}
