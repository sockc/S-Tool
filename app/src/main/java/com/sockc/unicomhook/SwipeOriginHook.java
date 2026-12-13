package com.sockc.unicomhook;

import android.os.Build;
import android.util.Log;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

/** Explicit LSPosed launcher scope only. Bounded event-time Binder queries; no Root or system_server hook. */
final class SwipeOriginHook {
    static final String TAG="S-Tool/Swipe";
    private static final AtomicBoolean installed=new AtomicBoolean();
    private SwipeOriginHook(){}
    // This optional LSPosed adapter observes existing launcher calls, never invokes
    // the private task-removal APIs. Reflection is capability detection in the
    // explicitly selected launcher process; inaccessible or changed APIs fail open.
    @android.annotation.SuppressLint("BlockedPrivateApi")
    static void install(String pkg,String process){
        if(!SwipeOriginPolicy.candidate(pkg,process,Build.VERSION.SDK_INT)||!installed.compareAndSet(false,true))return;
        XC_MethodHook.Unhook first=null;
        try{
            Class<?> proxy=Class.forName("android.app.IActivityTaskManager$Stub$Proxy");
            Method single=proxy.getDeclaredMethod("removeTask",int.class);
            if(single.getReturnType()!=boolean.class)
                throw new NoSuchMethodException("unexpected remove-task signature");
            first=XposedBridge.hookMethod(single,new XC_MethodHook(){
                private final ThreadLocal<SwipeTaskSnapshot.Pending> pending=new ThreadLocal<>();
                @Override protected void beforeHookedMethod(MethodHookParam param){
                    pending.remove();
                    if(param.args!=null&&param.args.length==1&&param.args[0] instanceof Integer)
                        pending.set(SwipeTaskSnapshot.before(pkg,(Integer)param.args[0]));
                }
                @Override protected void afterHookedMethod(MethodHookParam param){
                    SwipeTaskSnapshot.Pending proof=pending.get();pending.remove();
                    if(param.args==null||param.args.length!=1||!(param.args[0] instanceof Integer))return;
                    int id=(Integer)param.args[0];
                    if(SwipeOriginPolicy.single(id,Boolean.TRUE.equals(param.getResult()),param.hasThrowable())){
                        Log.i(TAG,"removeTask accepted source="+pkg+" taskId="+id);
                        if(proof!=null&&proof.task==id)SwipeTaskSnapshot.after(pkg,proof);
                    }
                }
            });
            try{
                Method all=proxy.getDeclaredMethod("removeAllVisibleRecentTasks");
                if(all.getReturnType()!=void.class)throw new NoSuchMethodException("unexpected clear-all signature");
                XposedBridge.hookMethod(all,new XC_MethodHook(){
                    @Override protected void afterHookedMethod(MethodHookParam param){
                        if(SwipeOriginPolicy.clearAll(param.hasThrowable()))
                            Log.i(TAG,"clearAll request returned source="+pkg);
                    }
                });
            }catch(Throwable optional){Log.i(TAG,"clear-all diagnostic unavailable source="+pkg);}
            Log.i(TAG,"launcher single-card adapter ready source="+pkg);
        }catch(Throwable e){
            if(first!=null)try{first.unhook();}catch(Throwable ignored){}
            Log.i(TAG,"launcher probe unavailable source="+pkg+" "+e.getClass().getSimpleName());
        }
    }
}
