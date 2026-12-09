package com.sockc.unicomhook;

import android.os.Looper;
import android.view.View;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

/** One process-local observer; only tracked SDK views have ownership state. */
final class AdViewVisibility {
    private static final WeakIdentityRegistry<AdVisibilityLease> leases=new WeakIdentityRegistry<>(512);
    private static final ThreadLocal<Write> ownWrite=new ThreadLocal<>();
    private static final class Write{
        final View view;final int visibility;boolean entered;
        Write(View v,int n){view=v;visibility=n;}
    }
    private static boolean attempted,ready;
    private static boolean main(){return Looper.myLooper()==Looper.getMainLooper();}
    private static synchronized boolean install(){
        if(attempted)return ready;attempted=true;
        try{
            XposedBridge.hookMethod(View.class.getMethod("setVisibility",int.class),new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    Write own=ownWrite.get();
                    if(own!=null&&!own.entered&&p.thisObject==own.view&&p.args[0] instanceof Integer&&((Integer)p.args[0])==own.visibility){
                        own.entered=true;return;
                    }
                    AdVisibilityLease l=leases.get(p.thisObject);
                    if(l!=null)l.externalWrite();
                }
            });ready=true;
        }catch(Throwable ignored){}
        return ready;
    }
    private static void write(View v,int visibility){
        Write previous=ownWrite.get();ownWrite.set(new Write(v,visibility));
        try{v.setVisibility(visibility);}finally{
            if(previous==null)ownWrite.remove();else ownWrite.set(previous);
        }
    }
    static boolean hide(View v){
        if(!main()||v==null)return false;
        try{
            // A custom override can bypass the observed setter. Do not claim ownership there.
            if(v.getClass().getMethod("setVisibility",int.class).getDeclaringClass()!=View.class||!install())return false;
            AdVisibilityLease l=leases.get(v);
            if(l==null){l=new AdVisibilityLease();if(!leases.add(v,l))return false;}
            if(!l.begin(v.getVisibility()))return false;
            try{write(v,View.GONE);}catch(Throwable ex){l.externalWrite();return false;}
            l.complete(v.getVisibility());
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
