package com.sockc.unicomhook;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

/** Explicitly typed ordinary AdMob formats only. Never modifies SDK results or calls a callback. */
final class OrdinaryAdEngine {
    private static final String FEATURE=FeatureRegistry.UNIVERSAL_ORDINARY_FULLSCREEN;
    private static final OrdinaryAdSession SESSION=new OrdinaryAdSession();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final WeakIdentityRegistry<Boolean> loads=new WeakIdentityRegistry<>(128);
    private final WeakIdentityRegistry<Long> callbacks=new WeakIdentityRegistry<>(128);
    private final Set<Method> hooks=new HashSet<>();
    private final ClassLoader loader;
    private final boolean autoClose,navigationGuard;
    private AdNavigationGuard guard;
    private Runnable scanTask;
    private final List<Class<?>> types=new ArrayList<>();
    private Class<?> callbackType,errorType;
    private WeakReference<Activity> foreground=new WeakReference<>(null);
    private long scheduled;
    private boolean ready;
    OrdinaryAdEngine(ClassLoader loader,boolean autoClose,boolean navigationGuard){this.loader=loader;this.autoClose=autoClose;this.navigationGuard=navigationGuard;}
    static boolean active(){return SESSION.active(SystemClock.elapsedRealtime());}
    static boolean ownsWindow(Activity a){long now=SystemClock.elapsedRealtime();return SESSION.owns(SESSION.current(now),a,now);}
    private long now(){return SystemClock.elapsedRealtime();}
    private void emit(String event){AdRuntimeStats.emit(FEATURE,event,1);}
    private synchronized boolean hook(Method m,XC_MethodHook cb){
        if(m==null||Modifier.isAbstract(m.getModifiers())||Modifier.isNative(m.getModifiers()))return false;
        if(hooks.contains(m))return true;if(hooks.size()>=160)return false;
        try{m.setAccessible(true);XposedBridge.hookMethod(m,cb);hooks.add(m);return true;}catch(Throwable ignored){return false;}
    }
    private Class<?> find(String name){return AdSdkDetector.find(loader,name);}
    boolean install(){
        // Unknown mediation and multi-SDK ownership are intentionally not automated.
        for(String[] sdk:AdSdkDetector.SDK)if(!"admob".equals(sdk[0])&&AdSdkDetector.detected(loader,sdk))return false;
        callbackType=find("com.google.android.gms.ads.FullScreenContentCallback");
        errorType=find("com.google.android.gms.ads.AdError");
        if(callbackType==null||errorType==null)return false;
        for(String name:new String[]{"com.google.android.gms.ads.interstitial.InterstitialAd","com.google.android.gms.ads.appopen.AppOpenAd"}){
            Class<?> t=find(name);if(t!=null)types.add(t);
        }
        if(types.isEmpty())return false;
        try{
            if(!installLifecycle())return false;
            boolean any=false;
            for(Class<?> t:types)for(Method m:t.getDeclaredMethods()){
                Class<?>[] p=m.getParameterTypes();
                if(!"load".equals(m.getName())||!Modifier.isStatic(m.getModifiers())||p.length<2)continue;
                Class<?> cb=p[p.length-1];
                if(!cb.getName().startsWith("com.google.android.gms.ads.")||!cb.getSimpleName().endsWith("LoadCallback"))continue;
                any|=hook(m,new XC_MethodHook(){
                    @Override protected void beforeHookedMethod(MethodHookParam x){
                        try{Object o=x.args[x.args.length-1];if(cb.isInstance(o))observeLoad(o);}catch(Throwable ignored){emit("fallback");}
                    }
                });
            }
            ready=any;
            if(navigationGuard&&any){
                guard=new AdNavigationGuard(this);if(!guard.install())AdRuntimeStats.emit(FeatureRegistry.UNIVERSAL_AD_NAV_GUARD,"unsupported",1);
                if(!new AdLaunchObserver(this).install())AdRuntimeStats.emit(FeatureRegistry.UNIVERSAL_AD_NAV_GUARD,"fallback",1);
            }
            return any;
        }catch(Throwable ignored){return false;}
    }
    boolean observeNavigation(Activity a){
        return navigationGuard&&ready&&!RewardedAdEngine.lateSdkPresent()&&a!=null&&foreground.get()==a&&!a.isFinishing()&&!a.isDestroyed()
                &&RewardedClosePolicy.googleAdWindow(a.getClass().getName())&&!RewardedAdEngine.ordinaryProtected()&&SESSION.observedWindow(a,now());
    }
    boolean closeClaimed(Activity a){return SESSION.closeClaimed(a,now());}
    boolean navigationAllowed(Activity a){
        return navigationGuard&&ready&&!RewardedAdEngine.lateSdkPresent()&&a!=null&&foreground.get()==a&&a.hasWindowFocus()&&!a.isFinishing()&&!a.isDestroyed()
                &&RewardedClosePolicy.googleAdWindow(a.getClass().getName())&&!RewardedAdEngine.ordinaryProtected()
                &&SESSION.navigationAllowed(a,now());
    }
    private boolean ordinary(Object ad){for(Class<?> t:types)if(t.isInstance(ad))return true;return false;}
    private void observeLoad(Object cb){
        if(loads.get(cb)==null&&!loads.add(cb,true))return;
        for(Method m:cb.getClass().getMethods()){
            if(!"onAdLoaded".equals(m.getName())||m.getParameterCount()!=1)continue;
            boolean expected=false;for(Class<?> t:types)if(t.isAssignableFrom(m.getParameterTypes()[0]))expected=true;
            if(!expected)continue;
            hook(m,new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    if(loads.get(p.thisObject)==null||!ordinary(p.args[0]))return;
                    try{observeShow(p.args[0]);}catch(Throwable ignored){emit("fallback");}
                }
            });
        }
    }
    private void observeShow(Object ad)throws Exception{
        if(!hook(ad.getClass().getMethod("show",Activity.class),new XC_MethodHook(){
            private final ThreadLocal<Long> started=new ThreadLocal<>();
            @Override protected void beforeHookedMethod(MethodHookParam p){
                try{
                    if(!ready||!ordinary(p.thisObject)||Looper.myLooper()!=Looper.getMainLooper()||!(p.args[0] instanceof Activity))return;
                    Activity host=(Activity)p.args[0];
                    if(RewardedClosePolicy.googleAdWindow(host.getClass().getName())||host.isFinishing()||host.isDestroyed()||RewardedAdEngine.ordinaryProtected())return;
                    Object cb=p.thisObject.getClass().getMethod("getFullScreenContentCallback").invoke(p.thisObject);
                    if(!callbackType.isInstance(cb))return;
                    long t=SESSION.start(cb,host,now());started.set(t);
                    if(!callbacks.add(cb,t)||!observeCallback(cb)){SESSION.invalidate(t);emit("fallback");}
                    else if(autoClose)emit("compatible");
                }catch(Throwable ignored){emit("fallback");}
            }
            @Override protected void afterHookedMethod(MethodHookParam p){
                Long t=started.get();started.remove();if(t!=null&&p.hasThrowable())SESSION.end(t);
            }
        }))emit("fallback");
    }
    private boolean observeCallback(Object cb)throws Exception{
        Class<?> c=cb.getClass();
        boolean show=hook(c.getMethod("onAdShowedFullScreenContent"),event(0));
        boolean dismiss=hook(c.getMethod("onAdDismissedFullScreenContent"),event(1));
        boolean fail=hook(c.getMethod("onAdFailedToShowFullScreenContent",errorType),event(2));
        boolean click=hook(c.getMethod("onAdClicked"),event(3));
        return show&&dismiss&&fail&&click;
    }
    private XC_MethodHook event(int type){return new XC_MethodHook(){
        @Override protected void afterHookedMethod(MethodHookParam p){
            Long t=callbacks.get(p.thisObject);if(t==null)return;
            if(p.hasThrowable()){SESSION.invalidate(t);return;}
            if(type==0&&SESSION.shown(t,p.thisObject,now()))main.post(()->schedule(t));
            if(type==1){if(SESSION.dismissed(t,p.thisObject,now()))emit("confirmed");main.post(()->cancelIf(t));}
            if(type==2){SESSION.end(t);main.post(()->cancelIf(t));}
            if(type==3){SESSION.externalClick(t,p.thisObject,now());main.post(()->cancelIf(t));}
        }
    };}
    private boolean installLifecycle()throws Exception{
        boolean resume=hook(Activity.class.getDeclaredMethod("onResume"),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(p.hasThrowable())return;Activity a=(Activity)p.thisObject;foreground=new WeakReference<>(a);
                long t=SESSION.current(now());
                if(t!=0){
                    if(RewardedClosePolicy.googleAdWindow(a.getClass().getName())&&SESSION.bind(t,a,now()))schedule(t);
                    else if(!RewardedClosePolicy.googleAdWindow(a.getClass().getName()))SESSION.leaveWindow(t,a,now());
                }
            }
        });
        boolean pause=hook(Activity.class.getDeclaredMethod("onPause"),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){if(foreground.get()==p.thisObject){foreground=new WeakReference<>(null);cancelScan();}}
        });
        boolean destroy=hook(Activity.class.getDeclaredMethod("onDestroy"),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(foreground.get()==p.thisObject){foreground=new WeakReference<>(null);cancelScan();}
                // Dismiss callbacks may arrive just after destroy. No further click is possible.
            }
        });
        boolean touch=hook(Activity.class.getDeclaredMethod("dispatchTouchEvent",android.view.MotionEvent.class),new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam p){SESSION.userInput(p.thisObject,now());if(foreground.get()==p.thisObject)cancelScan();}
        });
        boolean key=hook(Activity.class.getDeclaredMethod("dispatchKeyEvent",android.view.KeyEvent.class),new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam p){SESSION.userInput(p.thisObject,now());if(foreground.get()==p.thisObject)cancelScan();}
        });
        return resume&&pause&&destroy&&touch&&key;
    }
    private void cancelScan(){if(scanTask!=null){main.removeCallbacks(scanTask);scanTask=null;}}
    private void cancelIf(long token){if(scheduled==token)cancelScan();}
    private void schedule(long t){
        Activity a=foreground.get();if(!autoClose||a==null||scheduled==t||!SESSION.eligible(t,a,now()))return;
        cancelScan();scheduled=t;WeakReference<Activity> ref=new WeakReference<>(a);
        long[] times={250,750,1500,3000,6000,10000,15000};
        scanTask=new Runnable(){int step;
            @Override public void run(){
                if(scanTask!=this)return;
                Activity current=ref.get();
                if(current==null||foreground.get()!=current||!SESSION.eligible(t,current,now())){cancelScan();return;}
                attempt(t,current);
                if(scanTask!=this)return;
                if(!SESSION.eligible(t,current,now())||++step>=times.length){cancelScan();return;}
                main.postDelayed(this,times[step]-times[step-1]);
            }
        };
        main.postDelayed(scanTask,times[0]);
    }
    private void attempt(long t,Activity a){
        try{
            if(RewardedAdEngine.lateSdkPresent()||a==null||foreground.get()!=a||!a.hasWindowFocus()||a.isFinishing()||a.isDestroyed()||RewardedAdEngine.ordinaryProtected()||!SESSION.eligible(t,a,now()))return;
            android.view.accessibility.AccessibilityManager am=(android.view.accessibility.AccessibilityManager)a.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
            if(am==null||am.isEnabled()){SESSION.userInput(a,now());return;}
            View root=a.getWindow().getDecorView();if(root==null||!root.isShown())return;
            List<View> found=new ArrayList<>();int[] nodes={0};scan(root,found,nodes,0);
            if(nodes[0]>400||found.size()!=1||!SESSION.claim(t,a,now()))return;
            if(NativeCloseGuard.rewardClose(found.get(0)))emit("requested");else{SESSION.invalidate(t);emit("fallback");}
        }catch(Throwable ignored){emit("fallback");}
    }
    private void scan(View v,List<View> found,int[] nodes,int depth){
        if(++nodes[0]>400)return;if(depth>28){nodes[0]=401;return;}
        if(!v.isShown()||!v.isAttachedToWindow())return;
        if(v.isClickable()&&v.isEnabled()&&v.getWidth()>0&&v.getHeight()>0&&!(v instanceof android.webkit.WebView)&&!(v instanceof android.widget.CompoundButton)){
            float d=v.getResources().getDisplayMetrics().density;Rect r=new Rect();
            if(v.getWidth()<=120*d&&v.getHeight()<=96*d&&v.getGlobalVisibleRect(r)&&r.width()>0&&r.height()>0){
                String label=v instanceof TextView?String.valueOf(((TextView)v).getText()):"";
                String desc=v.getContentDescription()==null?"":v.getContentDescription().toString();
                // Never infer close from resource id alone in ordinary fullscreen ads.
                if(RewardedClosePolicy.explicitClose(label,desc,""))found.add(v);
            }
        }
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount()&&nodes[0]<=400;i++)scan(g.getChildAt(i),found,nodes,depth+1);}
    }
}
