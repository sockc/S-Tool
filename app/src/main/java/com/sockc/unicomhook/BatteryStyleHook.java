package com.sockc.unicomhook;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Canvas;
import android.os.BatteryManager;
import android.os.Looper;
import android.os.PowerManager;
import android.view.View;
import android.view.ViewGroup;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.WeakHashMap;

/** OxygenOS 16 HOME/QS/KEYGUARD only. Keep native children, accessibility and visibility policy. */
final class BatteryStyleHook {
    private static final String BASE="com.oplus.systemui.statusbar.pipeline.battery.ui.";
    private static final WeakHashMap<View,Binding> VIEWS=new WeakHashMap<>();
    private static boolean installed, receiverRegistered;
    private static int style,size,level=-1;
    private static boolean percent,colors,charging,saver;
    private static Method flow,colorValue,singleTone,trans;
    private static Context application;

    static synchronized void install(ClassLoader loader,int selected,boolean showPercent,boolean useColors,int scale){
        if(installed||BatteryStylePolicy.style(selected)==0)return;
        style=selected;size=BatteryStylePolicy.size(scale);percent=showPercent;colors=useColors;
        ArrayList<XC_MethodHook.Unhook> hooks=new ArrayList<>();
        try{
            Class<?> view=loader.loadClass(BASE+"view.StatBatteryMeterView");
            Class<?> vm=loader.loadClass(BASE+"viewmodel.LocationBasedBatteryViewModel");
            Class<?> col=loader.loadClass(BASE+"model.BatteryIconColor");
            Method tag=vm.getMethod("getModuleTag");
            flow=vm.getMethod("getBatteryColor");
            colorValue=loader.loadClass("kotlinx.coroutines.flow.StateFlow").getMethod("getValue");
            singleTone=col.getMethod("getSingleToneColor");
            trans=view.getMethod("getTransXForCoord");
            hooks.add(XposedBridge.hookMethod(view.getDeclaredMethod("dispatchDraw",Canvas.class),new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    if(Looper.myLooper()!=Looper.getMainLooper())return;
                    View v=(View)p.thisObject;Binding b=VIEWS.get(v);
                    if(b==null||!b.active||level<0||v.getWidth()<=0||v.getHeight()<=0)return;
                    Canvas c=(Canvas)p.args[0];int save=c.save();
                    try{
                        float dx=((Number)trans.invoke(v)).floatValue();
                        c.translate(dx,0);
                        float density=v.getResources().getDisplayMetrics().density;
                        float h=Math.min(v.getHeight()-v.getPaddingTop()-v.getPaddingBottom(),BatteryStylePolicy.heightDp(size)*density);
                        float w=v.getWidth()-v.getPaddingLeft()-v.getPaddingRight();
                        if(h<=0||w<=0)return;
                        b.painter.draw(c,v.getPaddingLeft(),v.getPaddingTop()+(v.getHeight()-v.getPaddingTop()-v.getPaddingBottom()-h)/2,
                                w,h,style,level,b.tint,percent,charging,saver,colors);
                        p.setResult(null);
                    }catch(Throwable e){b.restore(v);XposedBridge.log("S-Tool/Battery: draw fallback "+e.getClass().getSimpleName());}
                    finally{c.restoreToCount(save);}
                }
            }));
            hooks.add(XposedBridge.hookMethod(view.getDeclaredMethod("bindViewModel",vm),new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam p)throws Throwable{
                    if(p.hasThrowable()||Looper.myLooper()!=Looper.getMainLooper())return;
                    View v=(View)p.thisObject;
                    Binding old=VIEWS.remove(v);
                    if(old!=null){old.restore(v);v.removeOnAttachStateChangeListener(old);}
                    Object model=p.args[0];
                    if(model==null||!BatteryStylePolicy.eligible((String)tag.invoke(model)))return;
                    Binding b=new Binding(model);
                    b.updateTint(v);
                    VIEWS.put(v,b);
                    v.addOnAttachStateChangeListener(b);
                    if(v.isAttachedToWindow())b.onViewAttachedToWindow(v);
                }
            }));
            XC_MethodHook refresh=new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam p){
                    if(p.hasThrowable()||Looper.myLooper()!=Looper.getMainLooper())return;
                    View v=(View)p.thisObject;Binding b=VIEWS.get(v);
                    if(b!=null){b.updateTint(v);b.refresh(v);}
                }
            };
            hooks.add(XposedBridge.hookMethod(view.getDeclaredMethod("onDarkChanged",ArrayList.class,float.class,int.class),refresh));
            hooks.add(XposedBridge.hookMethod(view.getDeclaredMethod("onConfigurationChanged",android.content.res.Configuration.class),refresh));
            // Old horizontal mode and the newer model both keep their original data paths.
            hooks.add(XposedBridge.hookMethod(view.getDeclaredMethod("setBatteryIcon",loader.loadClass(BASE+"model.StatBatteryIcon")),refresh));
            hooks.add(XposedBridge.hookMethod(view.getDeclaredMethod("setOldHorizontal",loader.loadClass(BASE+"model.OldHorizontal")),refresh));
            hooks.add(XposedBridge.hookMethod(view.getDeclaredMethod("disable",boolean.class),refresh));
            hooks.add(XposedBridge.hookMethod(view.getDeclaredMethod("onHiddenChanged",ArrayList.class,boolean.class),refresh));
            hooks.add(XposedBridge.hookMethod(view.getDeclaredMethod("setHiddenIconListChanged",boolean.class,ArrayList.class),refresh));
            installed=true;
            XposedBridge.log("S-Tool/Battery: installed style="+style);
        }catch(Throwable e){
            for(XC_MethodHook.Unhook h:hooks)try{h.unhook();}catch(Throwable ignored){}
            XposedBridge.log("S-Tool/Battery: unsupported "+e.getClass().getSimpleName());
        }
    }
    private static void receive(Context ctx,Intent i){
        if(i!=null&&Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())){
            int l=i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),s=i.getIntExtra(BatteryManager.EXTRA_SCALE,0);
            level=i.getBooleanExtra(BatteryManager.EXTRA_PRESENT,true)&&l>=0&&s>0?BatteryStylePolicy.level(Math.round(l*100f/s)):-1;
            int status=i.getIntExtra(BatteryManager.EXTRA_STATUS,BatteryManager.BATTERY_STATUS_UNKNOWN);
            charging=status==BatteryManager.BATTERY_STATUS_CHARGING||
                    (status==BatteryManager.BATTERY_STATUS_FULL&&i.getIntExtra(BatteryManager.EXTRA_PLUGGED,0)!=0);
        }
        PowerManager power=ctx.getSystemService(PowerManager.class);
        saver=power!=null&&power.isPowerSaveMode();
        for(View v:new ArrayList<>(VIEWS.keySet())){
            Binding b=VIEWS.get(v);if(v!=null&&b!=null&&v.isAttachedToWindow())b.refresh(v);
        }
    }
    private static void register(Context ctx){
        if(receiverRegistered)return;
        Context app=ctx.getApplicationContext();application=app==null?ctx:app;
        IntentFilter f=new IntentFilter(Intent.ACTION_BATTERY_CHANGED);f.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        BroadcastReceiver receiver=new BroadcastReceiver(){
            @Override public void onReceive(Context c,Intent i){receive(c,i);}
        };
        Intent initial;
        if(android.os.Build.VERSION.SDK_INT>=33)initial=application.registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);
        else initial=application.registerReceiver(receiver,f);
        receiverRegistered=true;
        receive(application,initial);
    }
    private static final class Binding implements View.OnAttachStateChangeListener{
        final WeakReference<Object> model;
        final BatteryIconPainter painter=new BatteryIconPainter();
        boolean active,hasTint;
        int originalWidth,tint;
        ViewGroup.LayoutParams resized;
        Binding(Object vm){model=new WeakReference<>(vm);}
        void updateTint(View v){
            try{
                Object vm=model.get();if(vm==null){hasTint=false;return;}
                Object state=colorValue.invoke(flow.invoke(vm));
                if(state==null){hasTint=false;return;}
                int next=((Number)singleTone.invoke(state)).intValue();
                if(android.graphics.Color.alpha(next)==0){hasTint=false;return;}
                hasTint=true;if(tint!=next){tint=next;v.invalidate();}
            }catch(Throwable ignored){}
        }
        @Override public void onViewAttachedToWindow(View v){
            try{register(v.getContext());updateTint(v);refresh(v);}
            catch(Throwable e){restore(v);XposedBridge.log("S-Tool/Battery: data unavailable");}
        }
        @Override public void onViewDetachedFromWindow(View v){restore(v);}
        void refresh(View v){
            if(!v.isAttachedToWindow()||v.getVisibility()!=View.VISIBLE||level<0||!hasTint){restore(v);return;}
            ViewGroup.LayoutParams lp=v.getLayoutParams();
            if(lp==null){restore(v);return;}
            if(resized!=lp){originalWidth=lp.width;resized=lp;}
            int desired=Math.round(BatteryStylePolicy.widthDp(style,size,charging)*v.getResources().getDisplayMetrics().density)
                    +v.getPaddingLeft()+v.getPaddingRight();
            if(lp.width!=desired){lp.width=desired;v.setLayoutParams(lp);}
            active=true;v.invalidate();
        }
        void restore(View v){
            if(!active&&resized==null)return;
            active=false;
            if(resized!=null&&v.getLayoutParams()==resized&&resized.width!=originalWidth){
                resized.width=originalWidth;v.setLayoutParams(resized);
            }
            resized=null;v.invalidate();
        }
    }
}

