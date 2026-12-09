package com.sockc.unicomhook;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;
import android.os.SystemClock;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

/** MAX listener observation only. Never substitutes a listener or changes an SDK result. */
final class MaxRewardObserver {
    static final MaxRewardSession SESSION=new MaxRewardSession();
    private final WeakIdentityRegistry<Boolean> registered=new WeakIdentityRegistry<>(256);
    private final Set<Method> hooks=new HashSet<>();
    private final ClassLoader loader;
    private Class<?> adType,rewardType;
    private Method getFormat;
    private Object rewardedFormat;
    MaxRewardObserver(ClassLoader loader){this.loader=loader;}
    private long now(){return SystemClock.elapsedRealtime();}
    private synchronized boolean hook(Method m,XC_MethodHook cb){
        if(m==null||Modifier.isAbstract(m.getModifiers())||Modifier.isNative(m.getModifiers()))return false;
        if(hooks.contains(m))return true;
        if(hooks.size()>=128)return false;
        try{m.setAccessible(true);XposedBridge.hookMethod(m,cb);hooks.add(m);return true;}catch(Throwable ignored){return false;}
    }
    boolean install(){
        try{
            Class<?> owner=AdSdkDetector.find(loader,"com.applovin.mediation.ads.MaxRewardedAd");
            Class<?> listener=AdSdkDetector.find(loader,"com.applovin.mediation.MaxRewardedAdListener");
            adType=AdSdkDetector.find(loader,"com.applovin.mediation.MaxAd");
            rewardType=AdSdkDetector.find(loader,"com.applovin.mediation.MaxReward");
            Class<?> format=AdSdkDetector.find(loader,"com.applovin.mediation.MaxAdFormat");
            if(owner==null||listener==null||adType==null||rewardType==null||format==null)return false;
            rewardedFormat=format.getField("REWARDED").get(null);getFormat=adType.getMethod("getFormat");
            if(rewardedFormat==null)return false;
            return hook(owner.getMethod("setListener",listener),new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam p){
                    if(p.hasThrowable()||p.args==null||p.args.length!=1||!listener.isInstance(p.args[0]))return;
                    try{observe(p.args[0]);}catch(Throwable ignored){AdRuntimeStats.emit("sdk.max","adapter_fallback",1);}
                }
            });
        }catch(Throwable ignored){return false;}
    }
    private boolean isRewarded(Object ad){
        try{return ad!=null&&adType.isInstance(ad)&&getFormat.invoke(ad)==rewardedFormat;}catch(Throwable ignored){return false;}
    }
    private synchronized void observe(Object listener)throws Exception{
        if(registered.get(listener)!=null)return;
        Class<?> cls=listener.getClass();
        boolean displayed=hook(cls.getMethod("onAdDisplayed",adType),callback(0));
        boolean rewarded=hook(cls.getMethod("onUserRewarded",adType,rewardType),callback(1));
        boolean hidden=hook(cls.getMethod("onAdHidden",adType),callback(2));
        if(displayed&&rewarded&&hidden&&registered.add(listener,true))AdRuntimeStats.emit("sdk.max","installed",1);
        else AdRuntimeStats.emit("sdk.max","adapter_fallback",1);
    }
    private XC_MethodHook callback(final int event){
        return new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam p){
                if(event!=0||p.args==null||p.args.length!=1||registered.get(p.thisObject)==null||!isRewarded(p.args[0]))return;
                if(SESSION.displayed(p.args[0],p.thisObject,now()))AdRuntimeStats.emit("sdk.max","shown",1);
            }
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(p.args==null||p.args.length==0||registered.get(p.thisObject)==null||!isRewarded(p.args[0]))return;
                if(event==1&&!p.hasThrowable()&&p.args.length==2&&rewardType.isInstance(p.args[1])&&SESSION.reward(p.args[0],p.thisObject,now()))
                    AdRuntimeStats.emit("sdk.max","reward_event",1);
                if(event==2&&SESSION.hidden(p.args[0],p.thisObject,now()))AdRuntimeStats.emit("sdk.max","hidden",1);
            }
        };
    }
}
