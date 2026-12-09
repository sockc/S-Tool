package com.sockc.unicomhook;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

/** Observation only, after a successful original Activity call. Never alters navigation. */
final class AdLaunchObserver {
    private final OrdinaryAdEngine engine;
    AdLaunchObserver(OrdinaryAdEngine e){engine=e;}
    boolean install(){
        try{
            XposedBridge.hookMethod(Activity.class.getMethod("startActivityForResult",Intent.class,int.class,Bundle.class),new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    // No retained Intent/URL: only the event category and a nesting-safe frame.
                    String event="";
                    try{
                        if(Looper.myLooper()==Looper.getMainLooper()&&p.thisObject instanceof Activity&&p.args[0] instanceof Intent){
                            Activity a=(Activity)p.thisObject;
                            if(engine.observeNavigation(a)){
                                Intent i=(Intent)p.args[0];
                                AdLaunchDiagnosticPolicy.Kind kind=AdLaunchDiagnosticPolicy.classify(i.getAction(),i.getDataString(),true,i.getComponent()!=null,i.getSelector()!=null);
                                event=AdLaunchDiagnosticPolicy.event(kind,engine.closeClaimed(a));
                            }
                        }
                    }catch(Throwable ignored){}
                    frames.get().push(event);
                }
                private final ThreadLocal<java.util.ArrayDeque<String>> frames=ThreadLocal.withInitial(java.util.ArrayDeque::new);
                @Override protected void afterHookedMethod(MethodHookParam p){
                    java.util.ArrayDeque<String> stack=frames.get();String event=stack.isEmpty()?"":stack.pop();
                    if(stack.isEmpty())frames.remove();
                    if(!event.isEmpty()&&!p.hasThrowable())AdRuntimeStats.emit(FeatureRegistry.UNIVERSAL_AD_NAV_GUARD,event,1);
                }
            });
            return true;
        }catch(Throwable ignored){return false;}
    }
}
