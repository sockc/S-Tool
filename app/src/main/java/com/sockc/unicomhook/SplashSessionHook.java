package com.sockc.unicomhook;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.TextView;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;
import com.sockc.unicomhook.compat.XposedHelpers;
import java.util.WeakHashMap;

/** Shared bounded cold/warm scanner; never finish an Activity or fake a timer callback. */
final class SplashSessionHook {
    private static final String TAG = "S-Tool/SplashSession: ";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final WeakHashMap<Activity, Session> sessions = new WeakHashMap<>();
    private final String pkg;
    private final boolean cold, warm;
    private final long processStart = SystemClock.elapsedRealtime();
    private int resumed;
    SplashSessionHook(String pkg, boolean cold, boolean warm) {
        this.pkg=pkg; this.cold=cold; this.warm=warm;
    }
    void install() {
        XposedHelpers.findAndHookMethod(Activity.class, "onCreate", Bundle.class, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                safe(() -> {
                    Activity a=(Activity)p.thisObject;
                    if (cold && SplashDecision.context(a.getClass().getName())) start(a, true);
                });
            }
        });
        XposedHelpers.findAndHookMethod(Activity.class, "onResume", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                safe(() -> {
                    Activity a=(Activity)p.thisObject;
                    if (!pkg.equals(a.getPackageName())) return;
                    boolean initial=SystemClock.elapsedRealtime()-processStart < 12000 && resumed == 0;
                    resumed++;
                    boolean coldPage=SplashDecision.context(a.getClass().getName())
                            && SystemClock.elapsedRealtime()-processStart < 12000;
                    if (initial || coldPage) {
                        if(cold) start(a,true);
                    } else if (warm) start(a,false);
                });
            }
        });
        XposedHelpers.findAndHookMethod(Activity.class, "onPause", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) { safe(() -> stop((Activity)p.thisObject)); }
        });
        XposedHelpers.findAndHookMethod(Activity.class, "onDestroy", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) { safe(() -> stop((Activity)p.thisObject)); }
        });
        if(cold) AdRuntimeStats.emit(feature(true),"compatible",1);
        if(warm && "com.taobao.taobao".equals(pkg)) AdRuntimeStats.emit(feature(false),"compatible",1);
    }
    private String feature(boolean c) {
        return "com.taobao.taobao".equals(pkg)?(c?"taobao.cold_splash":"taobao.warm_splash"):"yingyongbao";
    }
    private void safe(Runnable r) {
        try { if (Looper.myLooper()==Looper.getMainLooper()) r.run(); else handler.post(() -> safe(r)); }
        catch(Throwable t) { XposedBridge.log(TAG+"scan exception "+t.getClass().getSimpleName()); }
    }
    private void start(Activity a, boolean isCold) {
        if (!pkg.equals(a.getPackageName()) || a.isFinishing() || a.isDestroyed() || sessions.containsKey(a)) return;
        View root=a.getWindow().getDecorView();
        if(root==null) return;
        Session s=new Session(a,root,isCold);
        sessions.put(a,s);
        if(root.getViewTreeObserver().isAlive()) root.getViewTreeObserver().addOnGlobalLayoutListener(s.listener);
        s.schedule();
    }
    private void stop(Activity a) {
        Session s=sessions.remove(a);
        if(s!=null) {
            if(s.target!=null && (a.isFinishing() || a.isDestroyed() || !visible(s.target))) s.confirm();
            s.close();
        }
    }
    private final class Session {
        final Activity activity;
        final View root;
        final boolean isCold;
        final long began=SystemClock.elapsedRealtime();
        boolean active=true, queued, confirmed;
        long lastScan, lastClick;
        int clicks;
        View target;
        int missing;
        final Runnable tick;
        final ViewTreeObserver.OnGlobalLayoutListener listener;
        Session(Activity a,View v,boolean c) {
            activity=a;root=v;isCold=c;
            tick=()->safe(this::scan);
            listener=this::schedule;
        }
        void schedule() {
            if(!active || queued) return;
            queued=true;
            handler.postDelayed(tick,Math.max(0,100-(SystemClock.elapsedRealtime()-lastScan)));
        }
        void scan() {
            queued=false;
            if(!active) return;
            long now=SystemClock.elapsedRealtime();
            lastScan=now;
            if(activity.isDestroyed() || activity.isFinishing()) { stop(activity); return; }
            if(now-began> (isCold?10000:5500)) {
                if(clicks>0&&!confirmed) AdRuntimeStats.emit(feature(isCold),"fallback",1);
                stop(activity); return;
            }
            if(target!=null && !visible(target)) {
                if(++missing>=2) {
                    confirm();
                    stop(activity);return;
                }
            } else missing=0;
            if(clicks<2 && missing==0 && now-lastClick>=1000) {
                View candidate=find(root,root,SplashDecision.context(activity.getClass().getName()),new int[]{0},0);
                if(candidate!=null && (target==null || candidate==target)) {
                    lastClick=now; clicks++;
                    if(NativeCloseGuard.click(candidate)) {
                        AdRuntimeStats.emit(feature(isCold),"requested",1);
                        target=candidate;
                        XposedBridge.log(TAG+"native skip requested package="+pkg+" cold="+isCold
                                +" control="+id(candidate));
                    }
                }
            }
            // Back off after the first second; layout events still wake the scanner.
            queued=true; handler.postDelayed(tick,now-began<1000?100:250);
        }
        void confirm() {
            if(confirmed) return;
            confirmed=true;
            AdRuntimeStats.emit(feature(isCold),"confirmed",1);
            XposedBridge.log(TAG+"confirmed control gone package="+pkg+" cold="+isCold+" elapsed="+(SystemClock.elapsedRealtime()-began));
        }
        void close() {
            active=false;handler.removeCallbacks(tick);
            ViewTreeObserver o=root.getViewTreeObserver();
            if(o.isAlive()) o.removeOnGlobalLayoutListener(listener);
        }
    }
    private View find(View v,View root,boolean context,int[] budget,int depth) {
        if(depth>30 || ++budget[0]>600 || !visible(v)) return null;
        String id=id(v), cls=v.getClass().getName();
        boolean ctx=context || SplashDecision.context(id) || SplashDecision.context(cls);
        CharSequence value=v instanceof TextView?((TextView)v).getText():v.getContentDescription();
        String label=value==null?"":value.toString();
        Rect r=new Rect(), bounds=new Rect();
        if(v.getGlobalVisibleRect(r) && root.getGlobalVisibleRect(bounds)) {
            boolean corner=r.top<=bounds.top+bounds.height()*0.32f
                    && (r.centerX()>=bounds.left+bounds.width()*0.60f || r.centerX()<=bounds.left+bounds.width()*0.30f);
            if(SplashDecision.candidate(label,id,ctx,corner)) {
                View c=v;
                for(int i=0;i<3 && c!=null;i++) {
                    float density=c.getResources().getDisplayMetrics().density;
                    if(visible(c)&&c.isEnabled()&&c.isClickable()&&c.getWidth()<=160*density&&c.getHeight()<=100*density)
                        return c;
                    ViewParent parent=c.getParent();
                    c=parent instanceof View?(View)parent:null;
                }
            }
        }
        if(v instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)v;
            for(int i=g.getChildCount()-1;i>=0&&budget[0]<600;i--) {
                View found=find(g.getChildAt(i),root,ctx,budget,depth+1);
                if(found!=null) return found;
            }
        }
        return null;
    }
    private static boolean visible(View v) {
        return v!=null&&v.isAttachedToWindow()&&v.isShown()&&v.getAlpha()>0.05f&&v.getGlobalVisibleRect(new Rect());
    }
    private static String id(View v) {
        try { return v.getId()==View.NO_ID?"":v.getResources().getResourceEntryName(v.getId()); }
        catch(Throwable ignored){return "";}
    }
}
