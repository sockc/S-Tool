package com.sockc.unicomhook;

import android.os.Looper;
import android.view.View;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

/** One process-local observer; only tracked SDK views have ownership state. */
final class AdViewVisibility {
    private static final WeakIdentityRegistry<AdVisibilityLease> leases=new WeakIdentityRegistry<>(512);
    private static final ThreadLocal<View> ownWrite=new ThreadLocal<>();
    private static boolean attempted,ready;
    private static boolean main(){return Looper.myLooper()==Looper.getMainLooper();}
    private static synchronized boolean install(){
        if(attempted)return ready;attempted=true;
        try{
            XposedBridge.hookMethod(View.class.getMethod("setVisibility",int.class),new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    if(p.thisObject==ownWrite.get())return;
                    AdVisibilityLease l=leases.get(p.thisObject);
                    if(l!=null)l.externalWrite();
                }
            });ready=true;
        }catch(Throwable ignored){}
        return ready;
    }
    private static void write(View v,int visibility){
        View previous=ownWrite.get();ownWrite.set(v);
        try{v.setVisibility(visibility);}finally{
            if(previous==null)ownWrite.remove();else ownWrite.set(previous);
        }
    }
    static boolean hide(View v){
        if(!main()||v==null||!install())return false;
        try{
            // A custom override can bypass the observed setter. Do not claim ownership there.
            if(v.getClass().getMethod("setVisibility",int.class).getDeclaringClass()!=View.class)return false;
            AdVisibilityLease l=leases.get(v);
            if(l==null){l=new AdVisibilityLease();if(!leases.add(v,l))return false;}
            if(!l.begin(v.getVisibility()))return false;
            try{write(v,View.GONE);}finally{l.complete(v.getVisibility());}
            return l.owns(v.getVisibility());
        }catch(Throwable ignored){return false;}
    }
    static boolean owns(View v){
        AdVisibilityLease l=leases.get(v);return l!=null&&l.owns(v.getVisibility());
    }
    static void restore(View v){
        if(!main()||v==null)return;
        AdVisibilityLease l=leases.get(v);if(l==null)return;
        try{if(l.release(v.getVisibility()))write(v,View.VISIBLE);}
        catch(Throwable ignored){}
    }
}
