package com.sockc.unicomhook;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** On-demand public Maps SDK observation, only within the scoped Find Hub process. */
final class GoogleGeoMarkerProbe {
    private static final Handler handler=new Handler(Looper.getMainLooper());
    private static final List<XC_MethodHook.Unhook> active=new ArrayList<>();
    private static final Map<String,Long> last=new HashMap<>();
    private static long generation,deadline;
    private static ClassLoader attemptedLoader;
    private static boolean installed;
    private static final Runnable teardown=()->{synchronized(GoogleGeoMarkerProbe.class){detach();}};
    private static void detach(){
        for(XC_MethodHook.Unhook hook:active)try{hook.unhook();}catch(Throwable ignored){}
        active.clear();last.clear();generation=deadline=0;attemptedLoader=null;handler.removeCallbacks(teardown);
    }
    static synchronized void install(){
        if(installed)return;installed=true;
        for(String name:new String[]{"callActivityOnCreate","callActivityOnResume"}){
            try{XposedBridge.hookAllMethods(Instrumentation.class,name,new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    try{if(p.args.length>0&&p.args[0] instanceof Activity)enter((Activity)p.args[0]);}catch(Throwable ignored){}
                }
            });}catch(Throwable ignored){}
        }
    }
    private static synchronized void enter(Activity a){
        if(!GoogleGeoPolicy.HUB.equals(a.getPackageName()))return;
        Context c=a.getApplicationContext();if(c==null)return;
        Bundle b=new Bundle();b.putString("stage",GoogleGeoPolicy.OUT);
        Bundle gate=c.getContentResolver().call(ConfigProvider.CONTENT_URI,GoogleGeoDiagnostic.METHOD,"gate",b);
        long now=SystemClock.elapsedRealtime();
        if(gate==null||!gate.getBoolean("probe")||gate.getLong("probeUntil")<=now){detach();return;}
        long id=gate.getLong("generation"),until=gate.getLong("probeUntil");
        if(id<=0||until-now>GoogleGeoProbePolicy.WINDOW_MS)return;
        if(id!=generation){detach();generation=id;deadline=until;handler.postDelayed(teardown,until-now+20);}
        emit(c,id,"HUB_ACTIVITY_ENTER");
        ClassLoader loader=a.getClassLoader();
        if(loader==attemptedLoader)return;
        // Explicit public API names only. No class enumeration, dex scanning, or field inspection.
        if(attemptedLoader!=null)return;
        attemptedLoader=loader;
        Class<?> map=probe(c,id,loader,"com.google.android.gms.maps.GoogleMap","SDK_GOOGLEMAP");
        Class<?> marker=probe(c,id,loader,"com.google.android.gms.maps.model.Marker","SDK_MARKER");
        Class<?> view=probe(c,id,loader,"com.google.android.gms.maps.MapView","SDK_MAPVIEW");
        hook(c,id,map,"addMarker","SDK_ADD_MARKER");
        hook(c,id,map,"addCircle","SDK_ADD_CIRCLE");
        hook(c,id,marker,"setPosition","SDK_SET_POSITION");
        hook(c,id,view,"getMapAsync","SDK_MAP_ASYNC_REQUEST");
    }
    private static Class<?> probe(Context c,long id,ClassLoader loader,String name,String code){
        try{Class<?> cl=Class.forName(name,false,loader);emit(c,id,code+"_PRESENT");return cl;}
        catch(Throwable ignored){emit(c,id,code+"_UNAVAILABLE");return null;}
    }
    private static void hook(Context c,long id,Class<?> type,String name,String code){
        if(type==null)return;
        try{
            java.util.Set<XC_MethodHook.Unhook> hooks=XposedBridge.hookAllMethods(type,name,new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){try{emit(c,id,code);}catch(Throwable ignored){}}
            });
            if(!hooks.isEmpty()){active.addAll(hooks);emit(c,id,code+"_HOOK");}
        }catch(Throwable ignored){}
    }
    private static synchronized void emit(Context c,long id,String code){
        long now=SystemClock.elapsedRealtime();
        if(id!=generation||now>=deadline)return;
        Long previous=last.get(code);if(previous!=null&&now-previous<500)return;
        last.put(code,now);
        GoogleGeoDiagnostic.sendProbe(c,GoogleGeoPolicy.OUT,id,code);
    }
}
