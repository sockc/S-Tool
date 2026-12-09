package com.sockc.unicomhook;

import java.lang.reflect.*;
import java.util.*;
import android.os.SystemClock;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

/** Observation only: no SDK results, timers, callbacks or reward payloads are changed. */
final class DomesticRewardObserver {
    static final MaxRewardSession GDT=new MaxRewardSession(),KS=new MaxRewardSession();
    private final ClassLoader loader;
    private final boolean ks;
    private final String sdk;
    private final MaxRewardSession session;
    private final Set<Member> hooks=new HashSet<>();
    private final RewardListenerBinding binding=new RewardListenerBinding(256);
    private final WeakIdentityRegistry<Boolean> loadCallbacks=new WeakIdentityRegistry<>(256);
    private final WeakIdentityRegistry<Boolean> observedAds=new WeakIdentityRegistry<>(256);
    private final WeakIdentityRegistry<Boolean> observedListeners=new WeakIdentityRegistry<>(256);
    private Class<?> ad,listener,loadListener;
    DomesticRewardObserver(ClassLoader loader,boolean ks){this.loader=loader;this.ks=ks;sdk=ks?"sdk.ks":"sdk.gdt";session=ks?KS:GDT;}
    private void emit(String e){AdRuntimeStats.emit(sdk,e,1);}
    private long now(){return SystemClock.elapsedRealtime();}
    private Class<?> find(String s){return AdSdkDetector.find(loader,s);}
    private synchronized boolean hook(Member m,XC_MethodHook cb){
        if(m==null||Modifier.isAbstract(m.getModifiers())||Modifier.isNative(m.getModifiers()))return false;
        if(hooks.contains(m))return true;
        if(hooks.size()>=160)return false;
        try{((AccessibleObject)m).setAccessible(true);XposedBridge.hookMethod(m,cb);hooks.add(m);return true;}
        catch(Throwable ignored){return false;}
    }
    boolean install(){
        try{
            if(ks)return installKs();
            ad=find("com.qq.e.ads.rewardvideo.RewardVideoAD");
            listener=find("com.qq.e.ads.rewardvideo.RewardVideoADListener");
            if(ad==null||listener==null)return false;
            boolean any=false;
            for(Constructor<?> ctor:ad.getDeclaredConstructors()){
                Class<?>[] types=ctor.getParameterTypes();int i=-1;
                for(int j=0;j<types.length;j++)if(types[j]==listener){if(i!=-1){i=-2;break;}i=j;}
                if(i<0)continue;final int index=i;
                any|=hook(ctor,new XC_MethodHook(){
                    @Override protected void afterHookedMethod(MethodHookParam p){
                        if(p.hasThrowable()||!ad.isInstance(p.thisObject)||!listener.isInstance(p.args[index]))return;
                        try{observeListener(p.thisObject,p.args[index]);}catch(Throwable ignored){emit("adapter_fallback");}
                    }
                });
            }
            return any;
        }catch(Throwable ignored){return false;}
    }
    private boolean installKs()throws Exception{
        Class<?> sdkClass=find("com.kwad.sdk.api.KsAdSDK");
        ad=find("com.kwad.sdk.api.KsRewardVideoAd");
        listener=find("com.kwad.sdk.api.KsRewardVideoAd$RewardAdInteractionListener");
        loadListener=find("com.kwad.sdk.api.KsLoadManager$RewardVideoAdListener");
        if(sdkClass==null||ad==null||listener==null||loadListener==null)return false;
        return hook(sdkClass.getMethod("getLoadManager"),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(p.hasThrowable()||p.getResult()==null)return;
                try{observeManager(p.getResult());}catch(Throwable ignored){emit("adapter_fallback");}
            }
        });
    }
    private void observeManager(Object manager)throws Exception{
        Class<?> scene=find("com.kwad.sdk.api.KsScene");if(scene==null){emit("adapter_fallback");return;}
        if(!hook(manager.getClass().getMethod("loadRewardVideoAd",scene,loadListener),new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam p){
                if(!loadListener.isInstance(p.args[1]))return;
                try{observeLoad(p.args[1]);}catch(Throwable ignored){emit("adapter_fallback");}
            }
        }))emit("adapter_fallback");
    }
    private void observeLoad(Object cb)throws Exception{
        if(loadCallbacks.get(cb)==null&&!loadCallbacks.add(cb,true)){emit("adapter_fallback");return;}
        boolean matched=false;
        for(String name:new String[]{"onRewardVideoAdLoad","onRewardVideoResult"}){
            try{matched|=hook(cb.getClass().getMethod(name,List.class),new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    if(loadCallbacks.get(p.thisObject)==null||!(p.args[0] instanceof List))return;
                    try{
                        List<?> list=(List<?>)p.args[0];int n=Math.min(32,list.size());
                        for(int i=0;i<n;i++){Object obj=list.get(i);if(ad.isInstance(obj))observeKsAd(obj);}
                    }catch(Throwable ignored){emit("adapter_fallback");}
                }
            });}catch(NoSuchMethodException ignored){}
        }
        if(!matched)emit("adapter_fallback");
    }
    private void observeKsAd(Object obj)throws Exception{
        if(observedAds.get(obj)!=null)return;
        if(!hook(obj.getClass().getMethod("setRewardAdInteractionListener",listener),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(p.hasThrowable()||!ad.isInstance(p.thisObject)||!listener.isInstance(p.args[0]))return;
                try{observeListener(p.thisObject,p.args[0]);}catch(Throwable ignored){emit("adapter_fallback");}
            }
        })){emit("adapter_fallback");return;}
        observedAds.add(obj,true);
    }
    private synchronized void observeListener(Object owner,Object cb)throws Exception{
        if(!binding.bind(cb,owner)){emit("adapter_fallback");return;}
        if(observedListeners.get(cb)!=null)return;
        Class<?> c=cb.getClass();
        boolean shown=hook(c.getMethod(ks?"onVideoPlayStart":"onADShow"),callback(0));
        boolean reward=ks?hook(c.getMethod("onRewardVerify"),callback(1)):
                hook(c.getMethod("onReward",Map.class),callback(1));
        boolean hidden=hook(c.getMethod(ks?"onPageDismiss":"onADClose"),callback(2));
        boolean clicked=hook(c.getMethod(ks?"onAdClicked":"onADClick"),callback(3));
        if(shown&&reward&&hidden&&observedListeners.add(cb,true))emit("installed");
        else emit("adapter_fallback");
        if(!clicked)emit("adapter_fallback");
    }
    private XC_MethodHook callback(int event){
        return new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam p){
                if(event!=0||observedListeners.get(p.thisObject)==null)return;
                Object owner=binding.owner(p.thisObject);
                if(owner!=null&&session.displayed(owner,p.thisObject,now()))emit("shown");
            }
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(p.hasThrowable()||observedListeners.get(p.thisObject)==null)return;
                Object owner=binding.owner(p.thisObject);if(owner==null)return;
                if(event==1&&(ks?p.args.length==0:p.args.length==1&&p.args[0] instanceof Map)
                        &&session.reward(owner,p.thisObject,now()))emit("reward_event");
                if(event==2&&session.hidden(owner,p.thisObject,now()))emit("hidden");
                if(event==3&&session.active(now()))emit("ad_clicked");
            }
        };
    }
}
