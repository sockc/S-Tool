package com.sockc.unicomhook;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

/**
 * Experimental AdMob adapter: observe concrete SDK instances and real callbacks.
 * No replacement of rewards, timers, SDK callbacks, intents or server requests.
 */
public final class RewardedAdEngine implements HookModule {
    private static final String REWARD=FeatureRegistry.UNIVERSAL_REWARDED_CLOSE;
    private static final String BANNER=FeatureRegistry.UNIVERSAL_AD_BANNER;
    private static final RewardedAdSession SESSION=new RewardedAdSession();
    private static boolean installed;
    private static volatile boolean guardEnabled;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Set<Method> hooked=new HashSet<>();
    // Identity, not equals(); bound memory. Reused listeners are ambiguous and
    // deliberately not eligible for an automated close.
    private final WeakIdentityRegistry<Long> listeners=new WeakIdentityRegistry<>(256);
    private final WeakIdentityRegistry<Boolean> loadListeners=new WeakIdentityRegistry<>(256);
    private final WeakIdentityRegistry<BannerState> bannerStates=new WeakIdentityRegistry<>(256);
    private static final class BannerState {
        final WeakReference<View> view;
        Runnable retry;int step;boolean reported;java.util.function.BooleanSupplier valid;
        BannerState(View v){view=new WeakReference<>(v);}
    }
    private Runnable rewardScan;
    private boolean protectionOnly;
    private boolean lifecycleReady;
    private long scheduledToken;
    private boolean maxPresent,panglePresent,gdtPresent,ksPresent;
    private volatile boolean mixedSdkPresent;
    private static volatile boolean lateSdkPresent;
    private final AdLateProbePolicy lateProbe=new AdLateProbePolicy(now());
    static boolean lateSdkPresent(){return lateSdkPresent;}
    private volatile WeakReference<Activity> foreground=new WeakReference<>(null);
    private volatile long windowToken;
    private boolean closeEnabled,bannerEnabled,diagnostic,ordinaryEnabled,navEnabled,nativeEnabled;
    private ClassLoader loader;
    private final List<Class<?>> googleRewardTypes=new ArrayList<>();
    private static long now(){return SystemClock.elapsedRealtime();}
    private static volatile WeakReference<Activity> currentActivity=new WeakReference<>(null);
    static boolean ordinaryProtected(){
        if(!guardEnabled)return false;
        if(lateSdkPresent)return true;
        long t=now();Activity a=currentActivity.get();
        boolean observed=SESSION.active(t)||MaxRewardObserver.SESSION.active(t)||PangleRewardObserver.SESSION.active(t)||DomesticRewardObserver.GDT.active(t)||DomesticRewardObserver.KS.active(t);
        boolean google=a!=null&&RewardedClosePolicy.googleAdWindow(a.getClass().getName());
        return AdProtectionPolicy.protect(observed,google,OrdinaryAdEngine.active(),a!=null&&OrdinaryAdEngine.ownsWindow(a));
    }
    @Override public synchronized void handleLoadPackage(LoadPackageParam p){
        if(installed)return;installed=true;loader=p.classLoader;
        HookConfig c=HookConfig.load();
        closeEnabled=c.isUniversalAppEnabled(REWARD,p.packageName);
        bannerEnabled=c.isUniversalAppEnabled(BANNER,p.packageName);
        diagnostic=c.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_AD_DIAGNOSTICS,p.packageName);
        ordinaryEnabled=c.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_ORDINARY_FULLSCREEN,p.packageName);
        navEnabled=c.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_AD_NAV_GUARD,p.packageName);
        nativeEnabled=c.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_NATIVE_AD,p.packageName);
        protectionOnly=c.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_SPLASH_SKIP,p.packageName)
                ||c.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_MARKETING_POPUP,p.packageName)
                ||c.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT,p.packageName);
        guardEnabled=closeEnabled||bannerEnabled||diagnostic||ordinaryEnabled||navEnabled||nativeEnabled||protectionOnly;
        if(!guardEnabled)return;
        for(String[] sdk:AdSdkDetector.SDK){
            if(AdSdkDetector.detected(loader,sdk)){lateProbe.mark(sdk[0]);AdRuntimeStats.emit("sdk."+sdk[0],"detected",1);if("max".equals(sdk[0]))maxPresent=true;if("pangle".equals(sdk[0]))panglePresent=true;if("gdt".equals(sdk[0]))gdtPresent=true;if("ks".equals(sdk[0]))ksPresent=true;if(!"admob".equals(sdk[0]))mixedSdkPresent=true;}
        }
        if(maxPresent&&!new MaxRewardObserver(loader).install())AdRuntimeStats.emit("sdk.max","adapter_fallback",1);
        if(panglePresent&&!new PangleRewardObserver(loader).install())AdRuntimeStats.emit("sdk.pangle","adapter_fallback",1);
        if(gdtPresent&&!new DomesticRewardObserver(loader,false).install())AdRuntimeStats.emit("sdk.gdt","adapter_fallback",1);
        if(ksPresent&&!new DomesticRewardObserver(loader,true).install())AdRuntimeStats.emit("sdk.ks","adapter_fallback",1);
        int load=0;
        if(guardEnabled){
            try{installActivityHooks();lifecycleReady=true;}catch(Throwable t){fallback();}
            load+=installGoogleLoad("com.google.android.gms.ads.rewarded.RewardedAd");
            load+=installGoogleLoad("com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAd");
        }
        // A load hook is not proof that the concrete show/reward listener matches.
        if(load==0&&(closeEnabled||diagnostic))AdRuntimeStats.emit(REWARD,"unsupported",1);
        if(bannerEnabled)installBanner();
        NativeAdViewFilter nativeFilter=new NativeAdViewFilter();
        if(nativeEnabled&&!mixedSdkPresent)nativeFilter.install(loader);
        // Domestic express format adaptation only when Pangle is the sole detected SDK.
        boolean pangleOnly=panglePresent;
        for(String[] sdk:AdSdkDetector.SDK)if(!"pangle".equals(sdk[0])&&lateProbe.seen(sdk[0]))pangleOnly=false;
        if(pangleOnly&&lifecycleReady&&(bannerEnabled||nativeEnabled)){
            if(!new PangleExpressFilter(loader,bannerEnabled,nativeEnabled,this::trackBanner,nativeFilter::trackExternal).install()){
                if(nativeEnabled)AdRuntimeStats.emit(FeatureRegistry.UNIVERSAL_NATIVE_AD,"unsupported",1);
            }
        }else if(nativeEnabled&&mixedSdkPresent){
            boolean ksOnly=ksPresent;
            for(String[] sdk:AdSdkDetector.SDK)if(!"ks".equals(sdk[0])&&lateProbe.seen(sdk[0]))ksOnly=false;
            if(!ksOnly||!lifecycleReady||!new KsFeedViewFilter(loader,nativeFilter).install())AdRuntimeStats.emit(FeatureRegistry.UNIVERSAL_NATIVE_AD,"unsupported",1);
        }
        if((ordinaryEnabled||navEnabled)&&!new OrdinaryAdEngine(loader,ordinaryEnabled,navEnabled).install()){
            if(ordinaryEnabled)AdRuntimeStats.emit(FeatureRegistry.UNIVERSAL_ORDINARY_FULLSCREEN,"unsupported",1);
            if(navEnabled)AdRuntimeStats.emit(FeatureRegistry.UNIVERSAL_AD_NAV_GUARD,"unsupported",1);
        }
    }
    private void probeLate(){
        if(!lateProbe.due(now()))return;
        for(String[] sdk:AdSdkDetector.SDK)if(!lateProbe.seen(sdk[0])&&AdSdkDetector.detected(loader,sdk)&&lateProbe.mark(sdk[0])){
            // Newly visible SDKs were not part of the original adapter setup.
            // Observe their presence only; disable automated full-screen operations.
            lateSdkPresent=true;
            AdRuntimeStats.emit("sdk."+sdk[0],"detected",1);AdRuntimeStats.emit("sdk."+sdk[0],"late_detected",1);
        }
    }
    private void fallback(){AdRuntimeStats.emit(REWARD,"fallback",1);}
    private synchronized boolean hook(Method method,XC_MethodHook callback){
        if(method==null||Modifier.isAbstract(method.getModifiers())||Modifier.isNative(method.getModifiers()))return false;
        if(hooked.contains(method))return true;
        if(hooked.size()>=256)return false;
        try{method.setAccessible(true);XposedBridge.hookMethod(method,callback);hooked.add(method);return true;}
        catch(Throwable e){return false;}
    }
    private Method method(Class<?> c,String name,Class<?>... parameters){
        try{return c.getMethod(name,parameters);}catch(Throwable t){return null;}
    }
    private int installGoogleLoad(String name){
        Class<?> ad=AdSdkDetector.find(loader,name);
        if(ad==null)return 0;
        googleRewardTypes.add(ad);
        int n=0;
        for(Method m:ad.getDeclaredMethods()){
            Class<?>[] types=m.getParameterTypes();
            if(!"load".equals(m.getName())||!Modifier.isStatic(m.getModifiers())||types.length<2)continue;
            Class<?> callbackType=types[types.length-1];
            if(!callbackType.getName().startsWith("com.google.android.gms.ads.")||!callbackType.getSimpleName().endsWith("LoadCallback"))continue;
            if(hook(m,new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    try{Object callback=p.args[p.args.length-1];if(callback==null||!callbackType.isInstance(callback))return;
                        observeLoaded(callback,ad);
                    }catch(Throwable t){fallback();}
                }
            }))n++;
        }
        return n;
    }
    private synchronized void observeLoaded(Object callback,Class<?> ad){
        if(loadListeners.get(callback)==null&&!loadListeners.add(callback,true)){fallback();return;}
        boolean ok=false;
        for(Method m:callback.getClass().getMethods()){
            if(!m.getName().equals("onAdLoaded")||m.getParameterCount()!=1||!ad.isAssignableFrom(m.getParameterTypes()[0]))continue;
            ok|=hook(m,new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    try{
                        if(loadListeners.get(p.thisObject)==null)return;
                        Object object=p.args[0];
                        if(object!=null&&isGoogleRewarded(object))observeShow(object);
                    }catch(Throwable t){fallback();}
                }
            });
        }
        if(!ok)fallback();
    }
    private boolean isGoogleRewarded(Object object){
        for(Class<?> type:googleRewardTypes)if(type.isInstance(object))return true;
        return false;
    }
    private void observeShow(Object ad){
        Class<?> listenerType=AdSdkDetector.find(loader,"com.google.android.gms.ads.OnUserEarnedRewardListener");
        if(listenerType==null){fallback();return;}
        Method show=method(ad.getClass(),"show",Activity.class,listenerType);
        boolean ok=hook(show,new XC_MethodHook(){
            private final ThreadLocal<Long> token=new ThreadLocal<>();
            @Override protected void beforeHookedMethod(MethodHookParam p){
                try{
                    if(!isGoogleRewarded(p.thisObject)||p.args==null||p.args.length!=2)return;
                    Object listener=p.args[1];long t=SESSION.start(p.thisObject,listener,now());token.set(t);
                    synchronized(RewardedAdEngine.this){
                        if(!listeners.add(listener,t)){SESSION.invalidate(t);fallback();return;}
                    }
                    if(!observeReward(listener)){SESSION.invalidate(t);fallback();}
                    else {AdRuntimeStats.emit("sdk.admob","installed",1);if(closeEnabled||diagnostic)AdRuntimeStats.emit(REWARD,"compatible",1);}
                }catch(Throwable t){fallback();}
            }
            @Override protected void afterHookedMethod(MethodHookParam p){
                Long t=token.get();token.remove();if(t!=null&&p.hasThrowable())SESSION.end(t);
            }
        });
        if(!ok)fallback();
    }
    private boolean observeReward(Object listener){
        Class<?> item=AdSdkDetector.find(loader,"com.google.android.gms.ads.rewarded.RewardItem");
        if(item==null)return false;
        Method m=method(listener.getClass(),"onUserEarnedReward",item);
        return hook(m,new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(p.hasThrowable()||p.args==null||p.args.length!=1||p.args[0]==null)return;
                Long t;synchronized(RewardedAdEngine.this){t=listeners.get(p.thisObject);}
                if(t==null||!SESSION.reward(t,p.thisObject,now()))return;
                AdRuntimeStats.emit(REWARD,"reward_event",1);
                if(closeEnabled&&!mixedSdkPresent)main.post(()->schedule(t));
            }
        });
    }
    private void installActivityHooks() throws Exception {
        boolean resumed=hook(Activity.class.getDeclaredMethod("onResume"),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(p.hasThrowable())return;
                Activity a=(Activity)p.thisObject;foreground=new WeakReference<>(a);currentActivity=new WeakReference<>(a);
                probeLate();
                if(RewardedClosePolicy.googleAdWindow(a.getClass().getName())){
                    long t=SESSION.current(now());if(t!=0&&SESSION.bindWindow(t,a,now())){windowToken=t;if(SESSION.hasReward(t,now()))main.post(()->schedule(t));}
                }
            }
        });
        boolean destroyed=hook(Activity.class.getDeclaredMethod("onDestroy"),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                Activity a=(Activity)p.thisObject;
                if(SESSION.ownsWindow(windowToken,a,now()))SESSION.end(windowToken);
                if(foreground.get()==a){foreground=new WeakReference<>(null);cancelRewardScan();}
                if(currentActivity.get()==a)currentActivity=new WeakReference<>(null);
            }
        });
        boolean paused=hook(Activity.class.getDeclaredMethod("onPause"),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(foreground.get()==p.thisObject){foreground=new WeakReference<>(null);cancelRewardScan();}
                if(currentActivity.get()==p.thisObject)currentActivity=new WeakReference<>(null);
            }
        });
        boolean touch=hook(Activity.class.getDeclaredMethod("dispatchTouchEvent",android.view.MotionEvent.class),new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam p){if(SESSION.ownsWindow(windowToken,p.thisObject,now())){SESSION.invalidate(windowToken);cancelRewardScan();}}
        });
        boolean key=hook(Activity.class.getDeclaredMethod("dispatchKeyEvent",android.view.KeyEvent.class),new XC_MethodHook(){
            @Override protected void beforeHookedMethod(MethodHookParam p){if(SESSION.ownsWindow(windowToken,p.thisObject,now())){SESSION.invalidate(windowToken);cancelRewardScan();}}
        });
        if(!resumed||!destroyed||!paused||!touch||!key)throw new IllegalStateException("Activity hook not installed");
    }
    private void cancelRewardScan(){if(rewardScan!=null){main.removeCallbacks(rewardScan);rewardScan=null;}}
    private void schedule(long token){
        if(!closeEnabled||!lifecycleReady||lateSdkPresent||mixedSdkPresent||token!=windowToken||scheduledToken==token)return;
        Activity a=foreground.get();if(a==null||!RewardedClosePolicy.googleAdWindow(a.getClass().getName()))return;
        cancelRewardScan();scheduledToken=token;
        WeakReference<Activity> ref=new WeakReference<>(a);long[] times={250,750,1500,3000,5000,8000};
        rewardScan=new Runnable(){int step;
            @Override public void run(){
                if(rewardScan!=this)return;
                Activity current=ref.get();
                if(current==null||foreground.get()!=current||!SESSION.canClose(token,current,now())){cancelRewardScan();return;}
                attempt(token,current);
                if(rewardScan!=this)return;
                if(!SESSION.canClose(token,current,now())||++step>=times.length){cancelRewardScan();return;}
                main.postDelayed(this,times[step]-times[step-1]);
            }
        };main.postDelayed(rewardScan,times[0]);
    }
    private void attempt(long token,Activity a){
        try{
            if(OrdinaryAdEngine.active()||lateSdkPresent||mixedSdkPresent||MaxRewardObserver.SESSION.active(now())||PangleRewardObserver.SESSION.active(now())||a==null||foreground.get()!=a||!a.hasWindowFocus()||a.isFinishing()||a.isDestroyed()||!SESSION.canClose(token,a,now()))return;
            android.view.accessibility.AccessibilityManager am=(android.view.accessibility.AccessibilityManager)a.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
            if(am==null||am.isEnabled()){SESSION.invalidate(token);return;}
            View root=a.getWindow().getDecorView();if(root==null||!root.isShown())return;
            List<View> candidates=new ArrayList<>();int[] nodes={0};scan(root,candidates,nodes,0);
            if(nodes[0]>420||candidates.size()!=1)return;
            View target=candidates.get(0);if(!SESSION.claimClose(token,a,now()))return;
            if(!NativeCloseGuard.rewardClose(target)){fallback();return;}
            AdRuntimeStats.emit(REWARD,"requested",1);
            WeakReference<Activity> activity=new WeakReference<>(a);
            main.postDelayed(()->{try{
                Activity current=activity.get();
                // Only count actual SDK window dismissal, not a disappeared
                // button or a transition to a store/promotion screen.
                if(current!=null&&(current.isFinishing()||current.isDestroyed()))
                    AdRuntimeStats.emit(REWARD,"confirmed",1);
                else fallback();
            }catch(Throwable ignored){fallback();}},500);
        }catch(Throwable t){fallback();}
    }
    private void scan(View v,List<View> found,int[] nodes,int depth){
        if(++nodes[0]>420)return;
        if(depth>28){nodes[0]=421;return;}
        if(!v.isShown()||!v.isAttachedToWindow())return;
        if(v.isClickable()&&v.isEnabled()&&v.getWidth()>0&&v.getHeight()>0&&!(v instanceof android.webkit.WebView)&&!(v instanceof android.widget.CompoundButton)){
            float density=v.getResources().getDisplayMetrics().density;
            android.graphics.Rect bounds=new android.graphics.Rect();
            if(v.getWidth()<=120*density&&v.getHeight()<=96*density
                    &&v.getGlobalVisibleRect(bounds)&&bounds.width()>0&&bounds.height()>0){
                String id="";try{if(v.getId()!=View.NO_ID)id=v.getResources().getResourceEntryName(v.getId());}catch(Throwable ignored){}
                String label=v instanceof TextView?String.valueOf(((TextView)v).getText()):"";
                String description=v.getContentDescription()==null?"":v.getContentDescription().toString();
                if(RewardedClosePolicy.explicitClose(label,description,id))found.add(v);
            }
        }
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount()&&nodes[0]<=420;i++)scan(g.getChildAt(i),found,nodes,depth+1);}
    }
    private void installBanner(){
        boolean google=false,max=false;
        Class<?> banner=AdSdkDetector.find(loader,"com.google.android.gms.ads.AdView");
        Class<?> request=AdSdkDetector.find(loader,"com.google.android.gms.ads.AdRequest");
        if(banner!=null&&request!=null)google=hook(method(banner,"loadAd",request),new XC_MethodHook(){
            @Override protected void afterHookedMethod(MethodHookParam p){
                if(!p.hasThrowable()&&banner.isInstance(p.thisObject)&&p.thisObject instanceof View)trackBanner((View)p.thisObject);
            }
        });
        Class<?> maxView=AdSdkDetector.find(loader,"com.applovin.mediation.ads.MaxAdView");
        Class<?> maxFormat=AdSdkDetector.find(loader,"com.applovin.mediation.MaxAdFormat");
        if(maxView!=null&&maxFormat!=null)try{
            Method format=maxView.getMethod("getAdFormat");
            Object b=maxFormat.getField("BANNER").get(null),m=maxFormat.getField("MREC").get(null),leader=optionalField(maxFormat,"LEADER");
            max=hook(method(maxView,"loadAd"),new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam p){
                    if(p.hasThrowable()||!maxView.isInstance(p.thisObject)||!(p.thisObject instanceof View))return;
                    try{Object f=format.invoke(p.thisObject);if(f!=null&&(f==b||f==m||f==leader))trackBanner((View)p.thisObject);}catch(Throwable ignored){AdRuntimeStats.emit(BANNER,"fallback",1);}
                }
            });
        }catch(Throwable ignored){}
        boolean domestic=installDomesticBanner();
        AdRuntimeStats.emit(BANNER,google||max||domestic?"compatible":"unsupported",1);
    }
    private final WeakIdentityRegistry<Boolean> pagLoads=new WeakIdentityRegistry<>(128);
    private boolean installDomesticBanner(){
        boolean gdt=false,pag=false;
        Class<?> gdtView=AdSdkDetector.find(loader,"com.qq.e.ads.banner2.UnifiedBannerView");
        if(gdtView!=null&&View.class.isAssignableFrom(gdtView)){
            gdt=hook(method(gdtView,"loadAD"),new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam p){if(!p.hasThrowable()&&gdtView.isInstance(p.thisObject))trackBanner((View)p.thisObject);}
            });
        }
        Class<?> type=AdSdkDetector.find(loader,"com.bytedance.sdk.openadsdk.api.banner.PAGBannerAd");
        if(type!=null)for(Method m:type.getDeclaredMethods()){
            Class<?>[] args=m.getParameterTypes();
            if(!"load".equals(m.getName())||!Modifier.isStatic(m.getModifiers())||args.length<2)continue;
            Class<?> cb=args[args.length-1];if(!cb.getName().endsWith(".PAGBannerAdLoadListener"))continue;
            pag|=hook(m,new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    try{
                        Object listener=p.args[p.args.length-1];if(!cb.isInstance(listener))return;
                        if(pagLoads.get(listener)==null&&!pagLoads.add(listener,true))return;
                        Method loaded=listener.getClass().getMethod("onAdLoaded",type);
                        if(!hook(loaded,new XC_MethodHook(){
                            @Override protected void beforeHookedMethod(MethodHookParam x){
                                if(pagLoads.get(x.thisObject)==null||!type.isInstance(x.args[0]))return;
                                try{
                                    Method get=x.args[0].getClass().getMethod("getBannerView");
                                    if(!hook(get,new XC_MethodHook(){
                                        @Override protected void afterHookedMethod(MethodHookParam y){
                                            if(!y.hasThrowable()&&type.isInstance(y.thisObject)&&y.getResult() instanceof View)trackBanner((View)y.getResult());
                                        }
                                    }))AdRuntimeStats.emit(BANNER,"fallback",1);
                                }catch(Throwable ignored){AdRuntimeStats.emit(BANNER,"fallback",1);}
                            }
                        }))AdRuntimeStats.emit(BANNER,"fallback",1);
                    }catch(Throwable ignored){AdRuntimeStats.emit(BANNER,"fallback",1);}
                }
            });
        }
        return gdt||pag;
    }
    private Object optionalField(Class<?> type,String name){try{return type.getField(name).get(null);}catch(Throwable ignored){return null;}}
    private void trackBanner(View v){trackBanner(v,()->true);}
    private void trackBanner(View v,java.util.function.BooleanSupplier valid){
        WeakReference<View> ref=new WeakReference<>(v);
        Runnable update=()->{
            try{
                View target=ref.get();if(target==null)return;
                BannerState s=bannerStates.get(target);
                if(!valid.getAsBoolean()){
                    if(s!=null){s.valid=()->false;cancelBanner(s);AdViewVisibility.restore(target);}
                    return;
                }
                if(s==null){
                    s=new BannerState(target);if(!bannerStates.add(target,s))return;
                    BannerState state=s;
                    target.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
                        @Override public void onViewAttachedToWindow(View view){startBanner(state);}
                        @Override public void onViewDetachedFromWindow(View view){cancelBanner(state);AdViewVisibility.restore(view);}
                    });
                }
                s.valid=valid;startBanner(s);
            }catch(Throwable ignored){AdRuntimeStats.emit(BANNER,"fallback",1);}
        };
        if(Looper.myLooper()==Looper.getMainLooper())update.run();else main.post(update);
    }
    private void cancelBanner(BannerState s){if(s.retry!=null){main.removeCallbacks(s.retry);s.retry=null;}}
    private void startBanner(BannerState s){
        View v=s.view.get();if(v==null||!v.isAttachedToWindow())return;
        if(hideBanner(s)){cancelBanner(s);return;}if(s.retry!=null)return;
        s.step=0;s.retry=new Runnable(){
            @Override public void run(){
                if(s.retry!=this)return;
                View current=s.view.get();
                if(current==null||!current.isAttachedToWindow()||hideBanner(s)||++s.step>=AdViewRetryPolicy.count()){cancelBanner(s);return;}
                main.postDelayed(this,AdViewRetryPolicy.delay(s.step));
            }
        };main.postDelayed(s.retry,AdViewRetryPolicy.delay(0));
    }
    private boolean hideBanner(BannerState s){
        try{
            View v=s.view.get();if(v==null)return true;
            if(s.valid==null||!s.valid.getAsBoolean()||lateSdkPresent){AdViewVisibility.restore(v);return true;}
            if(v.getVisibility()==View.GONE)return true;
            if(ordinaryProtected()||OrdinaryAdEngine.active()||!v.isAttachedToWindow()||!v.isShown()||v.getVisibility()!=View.VISIBLE)return false;
            if(!AdViewVisibility.hide(v)){AdRuntimeStats.emit(BANNER,"fallback",1);return true;}
            if(!s.reported){
                s.reported=true;AdRuntimeStats.emit(BANNER,"requested",1);
                WeakReference<View> ref=new WeakReference<>(v);
                main.postDelayed(()->{
                    View current=ref.get();
                    if(current!=null&&s.valid!=null&&s.valid.getAsBoolean()&&AdViewVisibility.owns(current))AdRuntimeStats.emit(BANNER,"confirmed",1);
                    else AdRuntimeStats.emit(BANNER,"fallback",1);
                },400);
            }
            return true;
        }catch(Throwable ignored){AdRuntimeStats.emit(BANNER,"fallback",1);return true;}
    }
}
