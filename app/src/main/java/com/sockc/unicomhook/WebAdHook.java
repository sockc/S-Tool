package com.sockc.unicomhook;

import android.graphics.Bitmap;
import android.os.Build;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import java.io.ByteArrayInputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

/** Opt-in exact WebView script interception. Keeps existing app responses and navigation intact. */
public final class WebAdHook implements HookModule {
    private static final String FEATURE=FeatureRegistry.UNIVERSAL_WEB_AD_FILTER;
    private final WeakIdentityRegistry<Page> pages=new WeakIdentityRegistry<>(128);
    private final Set<Method> methods=new HashSet<>();
    private static boolean installed;
    private ClassLoader loader;
    private AdLateProbePolicy lateProbe;
    private volatile boolean sdkFound;
    private static final class Page{
        volatile String url;
        volatile WeakReference<Object> client=new WeakReference<>(null);
        volatile boolean ready;
    }
    @Override public synchronized void handleLoadPackage(LoadPackageParam p){
        if(installed)return;installed=true;loader=p.classLoader;lateProbe=new AdLateProbePolicy(android.os.SystemClock.elapsedRealtime());
        if(Build.VERSION.SDK_INT<24||"com.airvoy.airvoy".equals(p.packageName)){emit("unsupported");return;}
        for(String[] sdk:AdSdkDetector.SDK)if(AdSdkDetector.detected(p.classLoader,sdk)){emit("unsupported");return;}
        try{
            Method setter=WebView.class.getMethod("setWebViewClient",WebViewClient.class);
            XposedBridge.hookMethod(setter,new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam x){
                    if(x.hasThrowable()||!(x.thisObject instanceof WebView))return;
                    try{register((WebView)x.thisObject,x.args[0]);}catch(Throwable ignored){emit("fallback");}
                }
            });
        }catch(Throwable ignored){emit("unsupported");}
    }
    private void emit(String e){AdRuntimeStats.emit(FEATURE,e,1);}
    private synchronized boolean hook(Method m,XC_MethodHook cb){
        if(Modifier.isAbstract(m.getModifiers())||Modifier.isNative(m.getModifiers()))return false;
        if(methods.contains(m))return true;
        if(methods.size()>=128)return false;
        try{m.setAccessible(true);XposedBridge.hookMethod(m,cb);methods.add(m);return true;}catch(Throwable ignored){return false;}
    }
    private void register(WebView view,Object client)throws Exception{
        if(sdkFound)return;
        if(lateProbe.due(android.os.SystemClock.elapsedRealtime()))for(String[] sdk:AdSdkDetector.SDK)if(AdSdkDetector.detected(loader,sdk)){
            sdkFound=true;emit("unsupported");return;
        }
        Page page=pages.get(view);
        if(page==null){page=new Page();if(!pages.add(view,page))return;}
        page.ready=false;page.url=null;page.client=new WeakReference<>(client);
        if(!(client instanceof WebViewClient))return;
        Class<?> c=client.getClass();
        // Do not intercept SDK or third-party browser clients whose ownership is unknown.
        String pkg=view.getContext().getPackageName(),name=c.getName();
        if(!name.startsWith(pkg+".")&&!name.equals("android.webkit.WebViewClient")){emit("unsupported");return;}
        boolean navigation=hook(c.getMethod("onPageStarted",WebView.class,String.class,Bitmap.class),new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam x){
                Page state=pages.get(x.args[0]);if(state==null||state.client.get()!=x.thisObject)return;
                String url=x.args[1] instanceof String?(String)x.args[1]:null;
                state.url=WebAdPolicy.safePage(url)?url:null;
            }
        });
        boolean request=hook(c.getMethod("shouldInterceptRequest",WebView.class,WebResourceRequest.class),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam x){
                if(sdkFound||x.hasThrowable()||x.getResult()!=null)return; // original app response has priority
                try{
                    Page state=pages.get(x.args[0]);if(state==null||!state.ready||state.client.get()!=x.thisObject)return;
                    if(!(x.args[1] instanceof WebResourceRequest))return;
                    WebResourceRequest req=(WebResourceRequest)x.args[1];
                    String ref=null,destination=null;
                    Map<String,String> headers=req.getRequestHeaders();
                    if(headers!=null)for(Map.Entry<String,String> e:headers.entrySet()){
                        if("referer".equalsIgnoreCase(e.getKey())){if(ref!=null)return;ref=e.getValue();}
                        if("sec-fetch-dest".equalsIgnoreCase(e.getKey())){if(destination!=null)return;destination=e.getValue();}
                    }
                    if(!WebAdPolicy.scriptDestination(destination))return;
                    String page=state.url;
                    if(!WebAdPolicy.eligible(req.getUrl().toString(),req.getMethod(),req.isForMainFrame(),req.isRedirect(),req.hasGesture(),page,ref,false,RewardedAdEngine.ordinaryProtected()))return;
                    if(sdkFound||!state.ready||state.url!=page||state.client.get()!=x.thisObject)return;
                    // No request is sent to the ad script endpoint by this WebView.
                    x.setResult(new WebResourceResponse("application/javascript","UTF-8",204,"No Content",
                            Collections.singletonMap("Cache-Control","no-store"),new ByteArrayInputStream(new byte[0])));
                    emit("filtered");
                }catch(Throwable ignored){emit("fallback");}
            }
        });
        page.ready=navigation&&request;emit(page.ready?"compatible":"unsupported");
    }
}
