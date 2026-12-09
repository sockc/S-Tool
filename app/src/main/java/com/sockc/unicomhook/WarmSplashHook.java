package com.sockc.unicomhook;
import android.app.Activity;
import android.content.Context;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityManager;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.util.*;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedHelpers;

/** High confidence native launch-ad UI only; no timer/callback manipulation. */
final class WarmSplashHook {
    private static final String F=FeatureRegistry.UNIVERSAL_SPLASH_SKIP;
    private final WarmSplashPolicy state=new WarmSplashPolicy();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final String pkg;
    private WeakReference<Activity> foreground=new WeakReference<>(null);
    private Runnable task;
    private long scheduled;
    private boolean ready;
    WarmSplashHook(String pkg){this.pkg=pkg;}
    private long now(){return SystemClock.elapsedRealtime();}
    private void cancel(){if(task!=null){main.removeCallbacks(task);task=null;}}
    void install(){
        XposedHelpers.findAndHookMethod(Activity.class,"onStart",new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){if(!p.hasThrowable()&&pkg.equals(((Activity)p.thisObject).getPackageName()))state.start(p.thisObject,now());}
        });
        XposedHelpers.findAndHookMethod(Activity.class,"onStop",new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){state.stop(p.thisObject,now());}
        });
        XposedHelpers.findAndHookMethod(Activity.class,"onResume",new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(!ready||p.hasThrowable())return;
                Activity a=(Activity)p.thisObject;foreground=new WeakReference<>(a);schedule(a);
            }
        });
        XposedHelpers.findAndHookMethod(Activity.class,"onPause",new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam p){if(foreground.get()==p.thisObject){foreground.clear();cancel();}}
        });
        XposedHelpers.findAndHookMethod(Activity.class,"onDestroy",new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){state.stop(p.thisObject,now());if(foreground.get()==p.thisObject){foreground.clear();cancel();}}
        });
        XposedHelpers.findAndHookMethod(Activity.class,"dispatchTouchEvent",MotionEvent.class,new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam p){state.input();cancel();}
        });
        XposedHelpers.findAndHookMethod(Activity.class,"dispatchKeyEvent",KeyEvent.class,new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam p){state.input();cancel();}
        });
        ready=true;AdRuntimeStats.emit(F,"compatible",1);
    }
    private void schedule(Activity a){
        long t=state.token(now());if(t==0||scheduled==t||!pkg.equals(a.getPackageName())||!WarmSplashPolicy.activity(pkg,a.getClass().getName()))return;
        cancel();scheduled=t;WeakReference<Activity> ref=new WeakReference<>(a);long[] waits={100,250,500,1000,1500,2500,4000};
        task=new Runnable(){int i;
            @Override public void run(){
                if(task!=this)return;Activity v=ref.get();
                if(v==null||foreground.get()!=v||state.token(now())!=t){cancel();return;}
                attempt(v,t);
                if(task!=this)return;
                if(state.token(now())!=t||++i>=waits.length){cancel();return;}
                main.postDelayed(this,waits[i]-waits[i-1]);
            }
        };main.postDelayed(task,waits[0]);
    }
    private void attempt(Activity a,long t){
        try{
            if(RewardedAdEngine.ordinaryProtected()||OrdinaryAdEngine.active()){AdRuntimeStats.emit(F,"protected_session",1);state.input();return;}
            if(!a.hasWindowFocus()||a.isFinishing()||a.isDestroyed())return;
            AccessibilityManager am=(AccessibilityManager)a.getSystemService(Context.ACCESSIBILITY_SERVICE);
            if(am==null||am.isEnabled()){state.input();return;}
            View root=a.getWindow().getDecorView();if(root==null||!root.isShown())return;
            List<View> found=new ArrayList<>();int[] n={0};collect(root,found,n,0);
            if(n[0]>350||found.size()>1){AdRuntimeStats.emit(F,"ambiguous_ui",1);state.input();return;}
            if(found.size()!=1||!state.claim(t,now()))return;
            View v=found.get(0);
            if(!NativeCloseGuard.click(v)){AdRuntimeStats.emit(F,"fallback",1);return;}
            AdRuntimeStats.emit(F,"requested",1);
            WeakReference<Activity> activity=new WeakReference<>(a);WeakReference<View> target=new WeakReference<>(v);
            main.postDelayed(()->{
                Activity cur=activity.get();View button=target.get();
                if(cur!=null&&(cur.isFinishing()||cur.isDestroyed()||(button!=null&&(!button.isAttachedToWindow()||!button.isShown())))){
                    AdRuntimeStats.emit(F,"confirmed",1);AdRuntimeStats.emit(F,"warm_confirmed",1);
                }else AdRuntimeStats.emit(F,"fallback",1);
            },400);
        }catch(Throwable ignored){state.input();AdRuntimeStats.emit(F,"fallback",1);}
    }
    private void collect(View v,List<View> found,int[] n,int depth){
        if(++n[0]>350)return;if(depth>24){n[0]=351;return;}
        if(!v.isShown()||!v.isAttachedToWindow())return;
        if(v.isClickable()&&v.isEnabled()&&v.getWidth()>0&&v.getHeight()>0&&!(v instanceof android.webkit.WebView)&&!(v instanceof android.widget.CompoundButton)){
            float density=v.getResources().getDisplayMetrics().density;android.graphics.Rect rect=new android.graphics.Rect();
            if(v.getWidth()<=120*density&&v.getHeight()<=72*density&&v.getGlobalVisibleRect(rect)&&rect.width()>0&&rect.height()>0){
                String id="";try{if(v.getId()!=View.NO_ID)id=v.getResources().getResourceEntryName(v.getId());}catch(Throwable ignored){}
                String text=v instanceof TextView?String.valueOf(((TextView)v).getText()):"";
                String desc=v.getContentDescription()==null?"":v.getContentDescription().toString();
                if(WarmSplashPolicy.close(text,desc,id))found.add(v);
            }
        }
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount()&&n[0]<=350;i++)collect(g.getChildAt(i),found,n,depth+1);}
    }
}
