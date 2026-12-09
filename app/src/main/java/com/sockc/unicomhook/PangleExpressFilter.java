package com.sockc.unicomhook;
import android.content.Context;
import android.view.View;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

/** Only actual objects from distinct documented banner/feed load calls. No listener replacement. */
final class PangleExpressFilter {
    interface Sink {void track(View v,java.util.function.BooleanSupplier valid);}
    private final ClassLoader loader;
    private final boolean banner,feed;
    private final Sink banners,feeds;
    private final ExpressAdIdentity identities=new ExpressAdIdentity();
    private final RewardListenerBinding viewOwners=new RewardListenerBinding(256);
    private final Set<Method> hooks=new HashSet<>();
    private Class<?> ad,listener,nativeType,slot;
    PangleExpressFilter(ClassLoader loader,boolean banner,boolean feed,Sink banners,Sink feeds){this.loader=loader;this.banner=banner;this.feed=feed;this.banners=banners;this.feeds=feeds;}
    private Class<?> find(String n){return AdSdkDetector.find(loader,n);}
    private synchronized boolean hook(Method m,XC_MethodHook cb){
        if(Modifier.isAbstract(m.getModifiers())||Modifier.isNative(m.getModifiers()))return false;
        if(hooks.contains(m))return true;if(hooks.size()>=128)return false;
        try{m.setAccessible(true);XposedBridge.hookMethod(m,cb);hooks.add(m);return true;}catch(Throwable ignored){return false;}
    }
    boolean install(){
        try{
            Class<?> sdk=find("com.bytedance.sdk.openadsdk.TTAdSdk");
            nativeType=find("com.bytedance.sdk.openadsdk.TTAdNative");slot=find("com.bytedance.sdk.openadsdk.AdSlot");
            ad=find("com.bytedance.sdk.openadsdk.TTNativeExpressAd");listener=find("com.bytedance.sdk.openadsdk.TTAdNative$NativeExpressAdListener");
            if(sdk==null||nativeType==null||slot==null||ad==null||listener==null)return false;
            return hook(sdk.getMethod("getAdManager"),new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam p){
                    if(p.hasThrowable()||p.getResult()==null)return;
                    try{manager(p.getResult());}catch(Throwable ignored){fallback();}
                }
            });
        }catch(Throwable ignored){return false;}
    }
    private void fallback(){if(banner)AdRuntimeStats.emit(FeatureRegistry.UNIVERSAL_AD_BANNER,"fallback",1);if(feed)AdRuntimeStats.emit(FeatureRegistry.UNIVERSAL_NATIVE_AD,"fallback",1);}
    private void manager(Object m)throws Exception{
        if(!hook(m.getClass().getMethod("createAdNative",Context.class),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(p.hasThrowable()||!nativeType.isInstance(p.getResult()))return;
                try{nativeObject(p.getResult());}catch(Throwable ignored){fallback();}
            }
        }))fallback();
    }
    private void nativeObject(Object n){
        // Install all methods using the shared listener, including unsupported formats.
        // If any such method cannot be observed, disable this adapter in this process.
        boolean any=false,all=true;
        for(Method contract:nativeType.getMethods()){
            Class<?>[] params=contract.getParameterTypes();int index=-1;
            for(int i=0;i<params.length;i++)if(params[i]==listener){if(index!=-1){index=-2;break;}index=i;}
            if(index<0)continue;
            final int at=index,format=params.length==2&&params[0]==slot&&params[1]==listener?ExpressAdIdentity.format(contract.getName()):ExpressAdIdentity.NONE;
            try{
                boolean ok=hook(n.getClass().getMethod(contract.getName(),params),new XC_MethodHook(){
                    @Override protected void beforeHookedMethod(MethodHookParam p){
                        if(!nativeType.isInstance(p.thisObject)||!listener.isInstance(p.args[at]))return;
                        try{
                            Object cb=p.args[at];
                            if(!identities.load(cb,format))return;
                            if(!observe(cb)){disabled=true;fallback();}
                        }catch(Throwable ignored){fallback();}
                    }
                });all&=ok;any|=ok&&format!=ExpressAdIdentity.NONE;
            }catch(Throwable ignored){all=false;}
        }
        if(!all||!any){disabled=true;fallback();}
    }
    private volatile boolean disabled;
    private boolean observe(Object cb)throws Exception{
        return hook(cb.getClass().getMethod("onNativeExpressAdLoad",List.class),new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam p){
                if(disabled||!(p.args[0] instanceof List))return;
                try{
                    List<?> list=(List<?>)p.args[0];if(list.size()>32)return;
                    for(Object obj:list)if(ad.isInstance(obj)&&identities.bind(p.thisObject,obj))observeAd(obj);
                }catch(Throwable ignored){fallback();}
            }
        });
    }
    private void invalidateView(View v){
        if(banner)banners.track(v,()->false);
        if(feed)feeds.track(v,()->false);
    }
    private void observeAd(Object obj)throws Exception{
        if(!hook(obj.getClass().getMethod("getExpressAdView"),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(p.hasThrowable()||!ad.isInstance(p.thisObject)||!(p.getResult() instanceof View))return;
                View view=(View)p.getResult();
                if(disabled){invalidateView(view);return;}
                if(!viewOwners.bind(view,p.thisObject)){invalidateView(view);fallback();return;}
                int f=identities.formatOf(p.thisObject);
                if(f==ExpressAdIdentity.NONE){invalidateView(view);return;}
                java.lang.ref.WeakReference<Object> owner=new java.lang.ref.WeakReference<>(p.thisObject);
                java.lang.ref.WeakReference<View> target=new java.lang.ref.WeakReference<>(view);
                java.util.function.BooleanSupplier valid=()->!disabled&&owner.get()!=null&&target.get()!=null&&viewOwners.owner(target.get())==owner.get()&&identities.formatOf(owner.get())==f;
                if(f==ExpressAdIdentity.BANNER&&banner){AdRuntimeStats.emit(FeatureRegistry.UNIVERSAL_AD_BANNER,"compatible",1);banners.track((View)p.getResult(),valid);}
                if(f==ExpressAdIdentity.FEED&&feed){AdRuntimeStats.emit(FeatureRegistry.UNIVERSAL_NATIVE_AD,"compatible",1);feeds.track((View)p.getResult(),valid);}
            }
        }))fallback();
    }
}
