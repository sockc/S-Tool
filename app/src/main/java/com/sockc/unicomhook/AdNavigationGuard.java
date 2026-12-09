package com.sockc.unicomhook;
import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.os.Build;
import android.os.Looper;
import android.view.accessibility.AccessibilityManager;
import android.webkit.*;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.ref.WeakReference;
import java.util.*;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

/** No intent, download manager, package installer or system-wide network hook. */
final class AdNavigationGuard {
    private static final String FEATURE=FeatureRegistry.UNIVERSAL_AD_NAV_GUARD;
    private final OrdinaryAdEngine engine;
    private final WeakIdentityRegistry<Client> clients=new WeakIdentityRegistry<>(128);
    private final Set<Method> hooks=new HashSet<>();
    private static final class Client{
        volatile WeakReference<Object> ref=new WeakReference<>(null);
        volatile boolean ready;
    }
    AdNavigationGuard(OrdinaryAdEngine engine){this.engine=engine;}
    boolean install(){
        if(Build.VERSION.SDK_INT<24)return false;
        try{
            XposedBridge.hookMethod(WebView.class.getMethod("setWebViewClient",WebViewClient.class),new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam p){
                    if(p.hasThrowable()||!(p.thisObject instanceof WebView))return;
                    try{register((WebView)p.thisObject,p.args[0]);}catch(Throwable ignored){emit("fallback");}
                }
            });return true;
        }catch(Throwable ignored){return false;}
    }
    private void emit(String event){AdRuntimeStats.emit(FEATURE,event,1);}
    private Activity activity(Context c){
        for(int i=0;i<8&&c!=null;i++){
            if(c instanceof Activity)return (Activity)c;
            if(!(c instanceof ContextWrapper))return null;
            Context next=((ContextWrapper)c).getBaseContext();if(next==c)return null;c=next;
        }return null;
    }
    private void register(WebView view,Object obj)throws Exception{
        Client entry=clients.get(view);
        if(entry==null){entry=new Client();if(!clients.add(view,entry))return;}
        entry.ready=false;entry.ref=new WeakReference<>(obj);
        if(!(obj instanceof WebViewClient)||!AdNavigationPolicy.sdkClient(obj.getClass().getName()))return;
        Method m=obj.getClass().getMethod("shouldOverrideUrlLoading",WebView.class,WebResourceRequest.class);
        if(!AdNavigationPolicy.sdkClient(m.getDeclaringClass().getName())||Modifier.isAbstract(m.getModifiers())||Modifier.isNative(m.getModifiers()))return;
        synchronized(hooks){
            if(!hooks.contains(m)){
                if(hooks.size()>=64)return;
                m.setAccessible(true);
                XposedBridge.hookMethod(m,new XC_MethodHook(){
                    @Override protected void beforeHookedMethod(MethodHookParam p){
                        try{
                            if(Looper.myLooper()!=Looper.getMainLooper()||!(p.args[0] instanceof WebView)||!(p.args[1] instanceof WebResourceRequest))return;
                            WebView v=(WebView)p.args[0];Client state=clients.get(v);
                            if(state==null||!state.ready||state.ref.get()!=p.thisObject||!v.isAttachedToWindow()||!v.isShown())return;
                            Activity a=activity(v.getContext());if(a==null||!engine.navigationAllowed(a))return;
                            AccessibilityManager am=(AccessibilityManager)a.getSystemService(Context.ACCESSIBILITY_SERVICE);
                            // Accessibility actions are not reliably visible as touch events.
                            if(am==null||am.isEnabled())return;
                            WebResourceRequest request=(WebResourceRequest)p.args[1];
                            AdNavigationPolicy.Kind kind=AdNavigationPolicy.classify(request.getUrl().toString(),request.isForMainFrame(),request.isRedirect(),request.hasGesture(),request.getMethod(),true,false,RewardedAdEngine.ordinaryProtected(),false);
                            if(kind==AdNavigationPolicy.Kind.NONE||!engine.navigationAllowed(a))return;
                            // Return handled before the SDK can initiate an external launch.
                            p.setResult(true);
                            emit(kind==AdNavigationPolicy.Kind.STORE?"store_blocked":"apk_blocked");
                        }catch(Throwable ignored){emit("fallback");}
                    }
                });hooks.add(m);
            }
            entry.ready=true;
        }
        emit("compatible");
    }
}
