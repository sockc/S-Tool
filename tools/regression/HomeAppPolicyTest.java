package com.sockc.unicomhook;
import java.util.*;
public final class HomeAppPolicyTest {
    private static int n;
    private static void check(boolean condition,String msg){if(!condition)throw new AssertionError(msg);n++;}
    public static void main(String[] args){
        Map<String,Boolean> p=new HashMap<>();
        String tb="com.taobao.taobao", arbitrary="com.example.arbitrary", sys="com.example.sys";
        String cap=FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT;
        String key=FeatureRegistry.universalAppKey(cap,arbitrary);
        check(HomeAppPolicy.count(p,tb)==2,"default dedicated");
        p.put("taobao",false);
        check(HomeAppPolicy.count(p,tb)==0,"master off");
        p.put("taobao",true);p.put("taobao.cold_splash",false);p.put("taobao.warm_splash",false);
        check(HomeAppPolicy.count(p,tb)==0,"all children off");
        p.put("taobao.warm_splash",true);
        check(HomeAppPolicy.count(p,tb)==1,"one child enabled");
        p.put(key,true);
        check(!HomeAppPolicy.universalEnabled(p,cap,arbitrary),"global off");
        p.put(cap,true);
        check(HomeAppPolicy.universalEnabled(p,cap,arbitrary),"selected and on");
        check(HomeAppPolicy.count(p,arbitrary)==1,"arbitrary app count");
        p.put(FeatureRegistry.UNIVERSAL_TOOLS,false);
        check(HomeAppPolicy.count(p,arbitrary)==0,"tools parent off");
        p.put(FeatureRegistry.UNIVERSAL_TOOLS,true);p.put(FeatureRegistry.universalAppKey(cap,tb),true);
        check(HomeAppPolicy.count(p,tb)==2,"combine dedicated and universal");
        List<HomeAppPolicy.App> apps=Arrays.asList(new HomeAppPolicy.App("a","A",false,0),new HomeAppPolicy.App(tb,"Taobao",false,2),new HomeAppPolicy.App(sys,"System",true,1),new HomeAppPolicy.App("hidden","Hidden",true,0));
        List<HomeAppPolicy.App> list=HomeAppPolicy.sorted(apps,false,"");
        check(list.size()==3,"hide only unconfigured system");
        check(list.get(0).count>0&&list.get(1).count>0&&list.get(2).count==0,"enabled first");
        check(HomeAppPolicy.sorted(apps,true,"").size()==4,"system toggle");
        check(HomeAppPolicy.sorted(apps,false,"TAOBAO").size()==1,"name search");
        check(HomeAppPolicy.sorted(apps,false,sys).size()==1,"package search");
        check(HomeAppPolicy.sorted(apps,false,"not-found").isEmpty(),"empty");
        check(apps.get(0).pkg.equals("a"),"original order unchanged");
        System.out.println("PASS "+n+" home app policy cases");
    }
}
