package com.sockc.unicomhook;
import java.util.*;
public final class AdNavigationPolicyTest {
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    private static final String STORE="market://details?id=com.example.app";
    private static AdNavigationPolicy.Kind kind(String s){return AdNavigationPolicy.classify(s,true,true,false,"GET",true,false,false,false);}
    private static boolean none(String s){return kind(s)==AdNavigationPolicy.Kind.NONE;}
    public static void main(String[] args){
        check(kind(STORE)==AdNavigationPolicy.Kind.STORE,"market exact");
        check(kind("https://play.google.com/store/apps/details?id=com.example.app")==AdNavigationPolicy.Kind.STORE,"Google Play exact");
        check(kind("https://example.org/files/app.apk")==AdNavigationPolicy.Kind.APK,"direct apk");
        for(String s:new String[]{null,"","intent://details?id=com.example.app","market://search?q=app","market://details?id=com.example.app&referrer=x","market://details?id=bad","https://play.google.com.evil.example/store/apps/details?id=com.example.app","https://play.google.com@evil.example/store/apps/details?id=com.example.app","https://play.google.com/store/apps/details?id=com.example.app#x","http://play.google.com/store/apps/details?id=com.example.app","https://play.google.com:8443/store/apps/details?id=com.example.app","https://example.org/app.apk?token=x","https://example.org/update/app.apk","https://account.example.org/app.apk","https://example.org/pay/app.apk","https://example.org/../app.apk","https://example.org/%61pp.apk","https://example.org/app.apk.zip","https://example.org/page","file:///sdcard/app.apk","https://example.org//app.apk"})check(none(s),"reject "+s);
        check(AdNavigationPolicy.classify(STORE,false,true,false,"GET",true,false,false,false)==AdNavigationPolicy.Kind.NONE,"subframe");
        check(AdNavigationPolicy.classify(STORE,true,false,false,"GET",true,false,false,false)==AdNavigationPolicy.Kind.NONE,"not redirect");
        check(AdNavigationPolicy.classify(STORE,true,true,true,"GET",true,false,false,false)==AdNavigationPolicy.Kind.NONE,"gesture");
        check(AdNavigationPolicy.classify(STORE,true,true,false,"POST",true,false,false,false)==AdNavigationPolicy.Kind.NONE,"POST");
        check(AdNavigationPolicy.classify(STORE,true,true,false,"GET",false,false,false,false)==AdNavigationPolicy.Kind.NONE,"unverified");
        check(AdNavigationPolicy.classify(STORE,true,true,false,"GET",true,true,false,false)==AdNavigationPolicy.Kind.NONE,"input");
        check(AdNavigationPolicy.classify(STORE,true,true,false,"GET",true,false,true,false)==AdNavigationPolicy.Kind.NONE,"rewarded");
        check(AdNavigationPolicy.classify(STORE,true,true,false,"GET",true,false,false,true)==AdNavigationPolicy.Kind.NONE,"accessibility");
        check(AdNavigationPolicy.sdkClient("com.google.android.gms.internal.ads.SomeClient"),"SDK client");
        check(!AdNavigationPolicy.sdkClient("com.example.AdClient")&&!AdNavigationPolicy.sdkClient("android.webkit.WebViewClient"),"unknown clients");
        OrdinaryAdSession session=new OrdinaryAdSession();Object cb=new Object(),host=new Object(),ad=new Object(),other=new Object();
        long t=session.start(cb,host,100);
        check(!session.navigationAllowed(ad,101),"unbound");
        check(session.bind(t,ad,102)&&!session.navigationAllowed(ad,103),"no display callback");
        check(session.shown(t,cb,104)&&session.navigationAllowed(ad,105),"real ad");
        check(!session.navigationAllowed(other,106),"other window");
        session.userInput(other,107);
        check(session.navigationAllowed(ad,108),"unrelated input");
        session.userInput(ad,109);
        check(!session.navigationAllowed(ad,110)&&!session.eligible(t,ad,110),"user input protects");
        session.end(t);
        long t2=session.start(cb,host,200);session.bind(t2,ad,201);session.shown(t2,cb,202);
        check(session.claim(t2,ad,203)&&session.navigationAllowed(ad,204),"protect redirect during automatic close");
        session.leaveWindow(t2,host,205);
        check(!session.navigationAllowed(ad,206),"left ad window");
        check(session.dismissed(t2,cb,207),"original dismissal remains");
        long t3=session.start(cb,host,300);session.bind(t3,ad,301);session.shown(t3,cb,302);
        session.externalClick(t3,cb,303);
        check(!session.navigationAllowed(ad,304),"actual ad click");
        session.end(t3);
        long t4=session.start(cb,host,400);session.bind(t4,ad,401);session.shown(t4,cb,402);
        check(!session.navigationAllowed(ad,400+OrdinaryAdSession.LIMIT+1),"expired");
        String cap=FeatureRegistry.UNIVERSAL_AD_NAV_GUARD,pkg="com.example.a",otherPkg="com.example.b",key=FeatureRegistry.universalAppKey(cap,pkg);
        check(!FeatureRegistry.defaultEnabled(cap)&&!FeatureRegistry.defaultEnabled(key),"default off");
        check(ConfigScopePolicy.appKeyAllowed(key,new String[]{pkg},false),"own key");
        check(!ConfigScopePolicy.appKeyAllowed(key,new String[]{otherPkg},false),"foreign key denied");
        check(AppConfigPolicy.resetKeys(pkg).contains(key),"reset");
        Map<String,Object> values=new HashMap<>();values.putAll(AppConfigPolicy.universalChanges(values,cap,pkg,true,true));
        check(HomeAppPolicy.universalEnabled(values,cap,pkg)&&!HomeAppPolicy.universalEnabled(values,cap,otherPkg),"per app");
        check(!HomeAppPolicy.universalEnabled(values,FeatureRegistry.UNIVERSAL_ORDINARY_FULLSCREEN,pkg)&&!HomeAppPolicy.universalEnabled(values,FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,pkg),"independent switch");
        System.out.println("PASS "+n+" ad navigation policy cases");
    }
}
