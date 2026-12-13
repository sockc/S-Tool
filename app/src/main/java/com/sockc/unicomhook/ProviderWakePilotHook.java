package com.sockc.unicomhook;

import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/** Caller-process pilot, never installed in system_server. Failure always passes through. */
final class ProviderWakePilotHook {
    private final String source;
    private final AtomicBoolean loaded=new AtomicBoolean();
    private final AtomicLong lastLog=new AtomicLong();
    private final ThreadLocal<Boolean> querying=new ThreadLocal<>();
    private volatile Set<String> authorities=Collections.emptySet();
    private ProviderWakePilotHook(String source){this.source=source;}
    static void install(String pkg){
        if(ProviderWakePilotPolicy.component(pkg)==null)return;
        try{
            Class<?> resolver=Class.forName("android.app.ContextImpl$ApplicationContentResolver");
            Method stable=resolver.getDeclaredMethod("acquireProvider",Context.class,String.class);
            Method unstable=resolver.getDeclaredMethod("acquireUnstableProvider",Context.class,String.class);
            if(!"android.content.IContentProvider".equals(stable.getReturnType().getName())
                    ||stable.getReturnType()!=unstable.getReturnType())return;
            ProviderWakePilotHook pilot=new ProviderWakePilotHook(pkg);
            XC_MethodHook cb=new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam param){
                    if(param.args==null||param.args.length!=2||!(param.args[0] instanceof Context)||!(param.args[1] instanceof String))return;
                    if(pilot.shouldBlock((Context)param.args[0],(String)param.args[1]))param.setResult(null);
                }
            };
            XC_MethodHook.Unhook first=XposedBridge.hookMethod(stable,cb);
            try{XposedBridge.hookMethod(unstable,cb);}
            catch(Throwable e){first.unhook();throw e;}
            XposedBridge.log("Provider wake pilot hooks ready: "+pkg);
        }catch(Throwable e){XposedBridge.log("Provider wake pilot unavailable: "+pkg+" "+e.getClass().getSimpleName());}
    }
    private Bundle query(Context c,String authority){
        if(Boolean.TRUE.equals(querying.get()))return null;
        querying.set(true);
        try{
            Bundle extras=new Bundle();
            if(authority!=null)extras.putString("authority",authority);
            return c.getContentResolver().call(ConfigProvider.CONTENT_URI,ProviderWakePilotStore.METHOD,source,extras);
        }catch(Throwable e){return null;}
        finally{querying.remove();}
    }
    private boolean shouldBlock(Context c,String authority){
        if(Boolean.TRUE.equals(querying.get())||!ProviderWakePilotPolicy.validAuthority(authority))return false;
        try{
            if(!source.equals(c.getPackageName())||c.getApplicationInfo().uid!=android.os.Process.myUid())return false;
            // Load exact manifest authorities once per source process. Enabling requires source restart.
            if(loaded.compareAndSet(false,true)){
                Bundle b=query(c,null);
                String[] list=b==null?null:b.getStringArray("authorities");
                if(list!=null&&list.length<=16){
                    Set<String> exact=new HashSet<>();
                    for(String a:list)if(ProviderWakePilotPolicy.validAuthority(a))exact.add(a);
                    authorities=Collections.unmodifiableSet(exact);
                }
            }
            if(!authorities.contains(authority))return false;
            // Only matching calls incur a live local query. No timer, no Root, no persistent listener.
            Bundle b=query(c,authority);
            if(b==null||!b.getBoolean("block",false))return false;
            long now=SystemClock.elapsedRealtime(),old=lastLog.get();
            if((old==0||now-old>=30000)&&lastLog.compareAndSet(old,now))
                XposedBridge.log("Provider wake pilot blocked "+source+" -> "+ProviderWakePilotPolicy.TARGET);
            return true;
        }catch(Throwable e){return false;}
    }
}
