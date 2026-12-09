package com.sockc.unicomhook;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

/** Hide only the actual SDK NativeAdView; leave parent rows, list data and all callbacks alone. */
final class NativeAdViewFilter {
    private static final String FEATURE=FeatureRegistry.UNIVERSAL_NATIVE_AD;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final WeakIdentityRegistry<State> states=new WeakIdentityRegistry<>(256);
    private static final class State{
        WeakReference<View> view;
        Runnable retry;
        View.OnAttachStateChangeListener listener;
        int step;
        boolean reported;
        java.util.function.BooleanSupplier valid;
        State(View v){view=new WeakReference<>(v);}
    }
    boolean install(ClassLoader loader){
        boolean found=false;
        for(String prefix:new String[]{"com.google.android.gms.ads.nativead."}){
            try{
                Class<?> container=AdSdkDetector.find(loader,prefix+"NativeAdView"),ad=AdSdkDetector.find(loader,prefix+"NativeAd");
                if(container==null||ad==null||!View.class.isAssignableFrom(container))continue;
                Method bind=container.getMethod("setNativeAd",ad);
                XposedBridge.hookMethod(bind,new XC_MethodHook(){
                    @Override protected void beforeHookedMethod(MethodHookParam p){
                        if(container.isInstance(p.thisObject))trackExternal((View)p.thisObject,()->false);
                    }
                    @Override protected void afterHookedMethod(MethodHookParam p){
                        if(Looper.myLooper()!=Looper.getMainLooper()||p.hasThrowable()||!container.isInstance(p.thisObject)||!ad.isInstance(p.args[0]))return;
                        trackExternal((View)p.thisObject,()->true);
                    }
                });found=true;
            }catch(Throwable ignored){}
        }
        AdRuntimeStats.emit(FEATURE,found?"compatible":"unsupported",1);return found;
    }
    void trackExternal(View v,java.util.function.BooleanSupplier valid){
        WeakReference<View> ref=new WeakReference<>(v);
        Runnable update=()->{View current=ref.get();if(current!=null)track(current,valid);};
        if(Looper.myLooper()==Looper.getMainLooper())update.run();else main.post(update);
    }
    private void track(View v,java.util.function.BooleanSupplier valid){
        try{
            State s=states.get(v);
            if(!valid.getAsBoolean()){
                if(s!=null){s.valid=()->false;cancel(s);AdViewVisibility.restore(v);}
                return;
            }
            if(s==null){
                s=new State(v);if(!states.add(v,s))return;
                final State state=s;
                s.listener=new View.OnAttachStateChangeListener(){
                    @Override public void onViewAttachedToWindow(View view){start(state);}
                    @Override public void onViewDetachedFromWindow(View view){cancel(state);AdViewVisibility.restore(view);}
                };
                v.addOnAttachStateChangeListener(s.listener);
            }
            s.valid=valid;start(s);
        }catch(Throwable ignored){AdRuntimeStats.emit(FEATURE,"fallback",1);}
    }
    private void cancel(State s){if(s.retry!=null){main.removeCallbacks(s.retry);s.retry=null;}}
    private void start(State s){
        View v=s.view.get();if(v==null||!v.isAttachedToWindow())return;
        if(hide(s)){cancel(s);return;}if(s.retry!=null)return;
        s.step=0;
        s.retry=new Runnable(){
            @Override public void run(){
                if(s.retry!=this)return;
                View current=s.view.get();
                if(current==null||!current.isAttachedToWindow()||hide(s)||++s.step>=AdViewRetryPolicy.count()){cancel(s);return;}
                main.postDelayed(this,AdViewRetryPolicy.delay(s.step));
            }
        };
        main.postDelayed(s.retry,AdViewRetryPolicy.delay(0));
    }
    private Activity activity(Context c){
        for(int i=0;i<8&&c!=null;i++){if(c instanceof Activity)return (Activity)c;if(!(c instanceof ContextWrapper))return null;Context next=((ContextWrapper)c).getBaseContext();if(next==c)return null;c=next;}return null;
    }
    private boolean hide(State s){
        try{
            View v=s.view.get();if(v==null)return true;
            if(s.valid==null||!s.valid.getAsBoolean()||RewardedAdEngine.lateSdkPresent()){AdViewVisibility.restore(v);return true;}
            if(v.getVisibility()==View.GONE)return true;
            Activity a=activity(v.getContext());
            if(a==null||a.isFinishing()||a.isDestroyed())return true;
            boolean full=RewardedClosePolicy.googleAdWindow(a.getClass().getName())||OrdinaryAdEngine.active();
            if(!AdViewRetryPolicy.mayHide(true,v.isAttachedToWindow(),v.isShown()&&v.getVisibility()==View.VISIBLE,full,RewardedAdEngine.ordinaryProtected()))return false;
            if(!AdViewVisibility.hide(v)){AdRuntimeStats.emit(FEATURE,"fallback",1);return true;}
            if(!s.reported){s.reported=true;AdRuntimeStats.emit(FEATURE,"confirmed",1);}
            return true;
        }catch(Throwable ignored){AdRuntimeStats.emit(FEATURE,"fallback",1);return true;}
    }
}
