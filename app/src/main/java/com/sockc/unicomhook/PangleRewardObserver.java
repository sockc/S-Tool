package com.sockc.unicomhook;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.ref.WeakReference;
import java.util.*;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

/** Observe documented TTRewardVideoAd callbacks. No SDK method or callback is replaced. */
final class PangleRewardObserver {
    static final MaxRewardSession SESSION=new MaxRewardSession();
    private final ClassLoader loader;
    private final Set<Method> hooks=new HashSet<>();
    private final WeakIdentityRegistry<Boolean> loadCallbacks=new WeakIdentityRegistry<>(256);
    private final WeakIdentityRegistry<WeakReference<Object>> listeners=new WeakIdentityRegistry<>(256);
    private Class<?> ad,adNative,loadListener,interaction;
    PangleRewardObserver(ClassLoader loader){this.loader=loader;}
    private long now(){return SystemClock.elapsedRealtime();}
    private void emit(String e){AdRuntimeStats.emit("sdk.pangle",e,1);}
    private synchronized boolean hook(Method m,XC_MethodHook cb){
        if(m==null||Modifier.isAbstract(m.getModifiers())||Modifier.isNative(m.getModifiers()))return false;
        if(hooks.contains(m))return true;if(hooks.size()>=128)return false;
        try{m.setAccessible(true);XposedBridge.hookMethod(m,cb);hooks.add(m);return true;}catch(Throwable ignored){return false;}
    }
    boolean install(){
        try{
            Class<?> sdk=AdSdkDetector.find(loader,"com.bytedance.sdk.openadsdk.TTAdSdk");
            ad=AdSdkDetector.find(loader,"com.bytedance.sdk.openadsdk.TTRewardVideoAd");
            adNative=AdSdkDetector.find(loader,"com.bytedance.sdk.openadsdk.TTAdNative");
            loadListener=AdSdkDetector.find(loader,"com.bytedance.sdk.openadsdk.TTAdNative$RewardVideoAdListener");
            interaction=AdSdkDetector.find(loader,"com.bytedance.sdk.openadsdk.TTRewardVideoAd$RewardAdInteractionListener");
            if(sdk==null||ad==null||adNative==null||loadListener==null||interaction==null)return false;
            return hook(sdk.getMethod("getAdManager"),new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam p){
                    if(p.hasThrowable()||p.getResult()==null)return;
                    try{observeManager(p.getResult());}catch(Throwable ignored){emit("adapter_fallback");}
                }
            });
        }catch(Throwable ignored){return false;}
    }
    private void observeManager(Object manager)throws Exception{
        if(!hook(manager.getClass().getMethod("createAdNative",Context.class),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(p.hasThrowable()||!adNative.isInstance(p.getResult()))return;
                try{observeNative(p.getResult());}catch(Throwable ignored){emit("adapter_fallback");}
            }
        }))emit("adapter_fallback");
    }
    private void observeNative(Object nativeAd)throws Exception{
        Class<?> slot=AdSdkDetector.find(loader,"com.bytedance.sdk.openadsdk.AdSlot");
        if(slot==null)return;
        if(!hook(nativeAd.getClass().getMethod("loadRewardVideoAd",slot,loadListener),new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam p){
                if(!adNative.isInstance(p.thisObject)||!loadListener.isInstance(p.args[1]))return;
                try{observeLoad(p.args[1]);}catch(Throwable ignored){emit("adapter_fallback");}
            }
        }))emit("adapter_fallback");
    }
    private void observeLoad(Object cb)throws Exception{
        if(loadCallbacks.get(cb)==null&&!loadCallbacks.add(cb,true))return;
        boolean matched=false;
        for(String method:new String[]{"onRewardVideoAdLoad","onRewardVideoCached"}){
            try{matched|=hook(cb.getClass().getMethod(method,ad),new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    if(loadCallbacks.get(p.thisObject)==null||!ad.isInstance(p.args[0]))return;
                    try{observeAd(p.args[0]);}catch(Throwable ignored){emit("adapter_fallback");}
                }
            });}catch(NoSuchMethodException ignored){}
        }
        if(!matched)emit("adapter_fallback");
    }
    private void observeAd(Object obj)throws Exception{
        if(!hook(obj.getClass().getMethod("setRewardAdInteractionListener",interaction),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(p.hasThrowable()||!ad.isInstance(p.thisObject)||!interaction.isInstance(p.args[0]))return;
                try{observeListener(p.thisObject,p.args[0]);}catch(Throwable ignored){emit("adapter_fallback");}
            }
        }))emit("adapter_fallback");
    }
    private synchronized void observeListener(Object obj,Object listener)throws Exception{
        WeakReference<Object> existing=listeners.get(listener);
        if(existing!=null){
            // A reused listener must not correlate two ad objects.
            if(existing.get()!=obj){existing.clear();emit("adapter_fallback");}
            return;
        }
        Class<?> c=listener.getClass();
        boolean show=hook(c.getMethod("onAdShow"),callback(0));
        boolean close=hook(c.getMethod("onAdClose"),callback(2));
        boolean reward=hook(c.getMethod("onRewardArrived",boolean.class,int.class,Bundle.class),callback(1));
        if(show&&close&&reward&&listeners.add(listener,new WeakReference<>(obj)))emit("installed");
        else emit("adapter_fallback");
    }
    private XC_MethodHook callback(int event){
        return new XC_MethodHook(){
            private Object owner(Object listener){WeakReference<Object> ref=listeners.get(listener);return ref==null?null:ref.get();}
            @Override protected void beforeHookedMethod(MethodHookParam p){
                if(event!=0)return;Object a=owner(p.thisObject);
                if(a!=null&&SESSION.displayed(a,p.thisObject,now()))emit("shown");
            }
            @Override protected void afterHookedMethod(MethodHookParam p){
                Object a=owner(p.thisObject);if(a==null)return;
                if(event==1&&!p.hasThrowable()&&p.args!=null&&p.args.length==3&&Boolean.TRUE.equals(p.args[0])
                        &&Integer.valueOf(0).equals(p.args[1])&&SESSION.reward(a,p.thisObject,now()))emit("reward_event");
                if(event==2&&SESSION.hidden(a,p.thisObject,now()))emit("hidden");
            }
        };
    }
}
