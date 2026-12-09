package com.sockc.unicomhook;
import java.util.*;
public final class OrdinaryAdPresetTest{
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    public static void main(String[] args){
        String pkg="com.example.a",other="com.example.b";
        List<String> caps=OrdinaryAdPreset.capabilities(pkg);
        check(caps.size()==7&&new HashSet<>(caps).size()==7,"unique seven ordinary settings");
        for(String c:caps)check(FeatureRegistry.isUniversalCapability(c),"registered "+c);
        for(String c:new String[]{FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,FeatureRegistry.UNIVERSAL_AD_DIAGNOSTICS,FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT})
            check(!caps.contains(c),"excluded "+c);
        check(OrdinaryAdPreset.capabilities("com.airvoy.airvoy").isEmpty(),"airvoy excluded");
        check(OrdinaryAdPreset.capabilities("com.android.settings").isEmpty(),"settings excluded");
        check(OrdinaryAdPreset.capabilities("com.android.systemui").isEmpty(),"systemui excluded");
        check(OrdinaryAdPreset.capabilities("com.sockc.unicomhook").isEmpty(),"module excluded");
        check(OrdinaryAdPreset.capabilities("invalid").isEmpty(),"invalid package");
        Map<String,Object> values=new HashMap<>();
        values.put(FeatureRegistry.UNIVERSAL_TOOLS,false);
        String reward=FeatureRegistry.universalAppKey(FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,pkg);
        values.put(reward,true);
        String foreign=FeatureRegistry.universalAppKey(FeatureRegistry.UNIVERSAL_AD_BANNER,other);
        values.put(foreign,true);
        check(OrdinaryAdPreset.needsGlobal(values,pkg),"global required");
        boolean denied=false;try{OrdinaryAdPreset.changes(values,pkg,true,false);}catch(IllegalStateException e){denied=true;}
        check(denied,"confirmation");
        Map<String,Boolean> on=OrdinaryAdPreset.changes(values,pkg,true,true);
        check(on.get(FeatureRegistry.UNIVERSAL_TOOLS),"parent enabled");
        check(!on.containsKey(reward)&&!on.containsKey(foreign),"no reward or foreign mutation");
        values.putAll(on);
        check(OrdinaryAdPreset.selected(values,pkg)==7&&OrdinaryAdPreset.effective(values,pkg)==7,"all seven configured");
        check(!OrdinaryAdPreset.needsGlobal(values,pkg),"global already active");
        check(values.get(reward).equals(true)&&values.get(foreign).equals(true),"existing selections retained");
        Map<String,Boolean> off=OrdinaryAdPreset.changes(values,pkg,false,false);
        check(off.size()==7,"off only current app");
        for(String c:caps)check(Boolean.FALSE.equals(off.get(FeatureRegistry.universalAppKey(c,pkg))),"clear "+c);
        values.putAll(off);
        check(OrdinaryAdPreset.selected(values,pkg)==0&&OrdinaryAdPreset.effective(values,pkg)==0,"all off");
        check(values.get(FeatureRegistry.UNIVERSAL_TOOLS).equals(true),"global stays enabled");
        check(values.get(reward).equals(true)&&values.get(foreign).equals(true),"off preserves others");
        String cap=FeatureRegistry.UNIVERSAL_NATIVE_AD,key=FeatureRegistry.universalAppKey(cap,pkg);
        check(!FeatureRegistry.defaultEnabled(cap)&&!FeatureRegistry.defaultEnabled(key),"native default off");
        check(ConfigScopePolicy.appKeyAllowed(key,new String[]{pkg},false),"own key");
        check(!ConfigScopePolicy.appKeyAllowed(key,new String[]{other},false),"foreign denied");
        check(AppConfigPolicy.resetKeys(pkg).contains(key),"reset includes native");
        check(AdViewRetryPolicy.count()==4,"four retries");
        long sum=0;for(int i=0;i<AdViewRetryPolicy.count();i++){long delay=AdViewRetryPolicy.delay(i);check(delay>0,"positive delay");sum+=delay;}
        check(sum==3000,"bounded retry window");
        check(AdViewRetryPolicy.mayHide(true,true,true,false,false),"identified visible");
        check(!AdViewRetryPolicy.mayHide(false,true,true,false,false),"unknown");
        check(!AdViewRetryPolicy.mayHide(true,false,true,false,false),"detached");
        check(!AdViewRetryPolicy.mayHide(true,true,false,false,false),"invisible");
        check(!AdViewRetryPolicy.mayHide(true,true,true,true,false),"fullscreen");
        check(!AdViewRetryPolicy.mayHide(true,true,true,false,true),"reward");
        System.out.println("PASS "+n+" ordinary ad preset and native view policy cases");
    }
}
