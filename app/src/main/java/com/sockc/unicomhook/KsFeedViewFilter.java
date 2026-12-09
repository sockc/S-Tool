package com.sockc.unicomhook;

import android.content.Context;
import android.view.View;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

/** SDK template views only, from real feed load results. Never alters a list or callback. */
final class KsFeedViewFilter {
    private static final String FEATURE=FeatureRegistry.UNIVERSAL_NATIVE_AD;
    private final ClassLoader loader;
    private final NativeAdViewFilter sink;
    private final Set<Method> hooks=new HashSet<>();
    private final WeakIdentityRegistry<Boolean> callbacks=new WeakIdentityRegistry<>(128);
    private final WeakIdentityRegistry<Boolean> ads=new WeakIdentityRegistry<>(256);
    private final RewardListenerBinding viewOwners=new RewardListenerBinding(256);
    private Class<?> feed,scene,listener,manager;
    KsFeedViewFilter(ClassLoader loader,NativeAdViewFilter sink){this.loader=loader;this.sink=sink;}
    private Class<?> find(String name){return AdSdkDetector.find(loader,name);}
    private synchronized boolean hook(Method m,XC_MethodHook cb){
        if(Modifier.isAbstract(m.getModifiers())||Modifier.isNative(m.getModifiers()))return false;
        if(hooks.contains(m))return true;if(hooks.size()>=128)return false;
        try{m.setAccessible(true);XposedBridge.hookMethod(m,cb);hooks.add(m);return true;}catch(Throwable ignored){return false;}
    }
    boolean install(){
        try{
            Class<?> sdk=find("com.kwad.sdk.api.KsAdSDK");
            feed=find("com.kwad.sdk.api.KsFeedAd");scene=find("com.kwad.sdk.api.KsScene");
            listener=find("com.kwad.sdk.api.KsLoadManager$FeedAdListener");manager=find("com.kwad.sdk.api.KsLoadManager");
            if(sdk==null||feed==null||scene==null||listener==null||manager==null)return false;
            if(!View.class.isAssignableFrom(feed.getMethod("getFeedView",Context.class).getReturnType()))return false;
            return hook(sdk.getMethod("getLoadManager"),new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam p){
                    if(p.hasThrowable()||!manager.isInstance(p.getResult()))return;
                    try{observeManager(p.getResult());}catch(Throwable ignored){fallback();}
                }
            });
        }catch(Throwable ignored){return false;}
    }
    private void fallback(){AdRuntimeStats.emit(FEATURE,"fallback",1);}
    private void observeManager(Object m)throws Exception{
        if(!hook(m.getClass().getMethod("loadConfigFeedAd",scene,listener),new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam p){
                if(!manager.isInstance(p.thisObject)||!listener.isInstance(p.args[1]))return;
                Object cb=p.args[1];
                try{
                    if(callbacks.get(cb)==null&&!callbacks.add(cb,true)){fallback();return;}
                    if(!hook(cb.getClass().getMethod("onFeedAdLoad",List.class),new XC_MethodHook(){
                        @Override protected void beforeHookedMethod(MethodHookParam x){
                            if(callbacks.get(x.thisObject)==null||!(x.args[0] instanceof List))return;
                            try{
                                List<?> list=(List<?>)x.args[0];if(list.size()>32){fallback();return;}
                                for(Object a:list)if(feed.isInstance(a))observeAd(a);
                            }catch(Throwable ignored){fallback();}
                        }
                    }))fallback();
                }catch(Throwable ignored){fallback();}
            }
        }))fallback();
    }
    private void observeAd(Object ad)throws Exception{
        if(ads.get(ad)!=null)return;
        if(!ads.add(ad,true)){fallback();return;}
        if(!hook(ad.getClass().getMethod("getFeedView",Context.class),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                try{
                    if(p.hasThrowable()||!feed.isInstance(p.thisObject)||!(p.getResult() instanceof View))return;
                    View view=(View)p.getResult();
                    // Even an unobserved ad can invalidate an older association.
                    if(!viewOwners.bind(view,p.thisObject)){sink.trackExternal(view,()->false);fallback();return;}
                    if(ads.get(p.thisObject)==null){sink.trackExternal(view,()->false);return;}
                    WeakReference<Object> owner=new WeakReference<>(p.thisObject);
                    WeakReference<View> target=new WeakReference<>(view);
                    sink.trackExternal(view,()->owner.get()!=null&&target.get()!=null&&viewOwners.owner(target.get())==owner.get()&&ads.get(owner.get())!=null);
                }catch(Throwable ignored){fallback();}
            }
        }))fallback();else AdRuntimeStats.emit(FEATURE,"compatible",1);
    }
}
