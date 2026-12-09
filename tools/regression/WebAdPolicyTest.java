package com.sockc.unicomhook;
import java.util.*;

public final class WebAdPolicyTest {
    private static int n;
    private static final String PAGE="https://example.org/news/article";
    private static final String SCRIPT="https://securepubads.g.doubleclick.net/tag/js/gpt.js";
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    private static boolean rule(String req,String page,String ref){return WebAdPolicy.eligible(req,"GET",false,false,false,page,ref,false,false);}
    public static void main(String[] args){
        check(rule(SCRIPT,PAGE,PAGE),"official GPT exact");
        check(rule("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",PAGE,PAGE),"AdSense exact");
        check(rule("https://pagead2.googlesyndication.com/pagead/show_ads.js",PAGE,PAGE),"legacy ad script");
        check(rule("https://pagead2.googlesyndication.com/tag/js/gpt.js",PAGE,PAGE),"limited ads tag");
        check(rule("https://googletagservices.com/tag/js/gpt.js",PAGE,PAGE),"legacy GPT");
        check(!rule("https://securepubads.g.doubleclick.net.evil.example/tag/js/gpt.js",PAGE,PAGE),"suffix spoof");
        check(!rule("https://securepubads.g.doubleclick.net@evil.example/tag/js/gpt.js",PAGE,PAGE),"userinfo spoof");
        check(!rule("http://securepubads.g.doubleclick.net/tag/js/gpt.js",PAGE,PAGE),"HTTP denied");
        check(!rule(SCRIPT+"?v=1",PAGE,PAGE),"query unsupported");
        check(!rule(SCRIPT+"#x",PAGE,PAGE),"fragment unsupported");
        check(!rule("https://securepubads.g.doubleclick.net:8443/tag/js/gpt.js",PAGE,PAGE),"port unsupported");
        check(!rule("https://securepubads.g.doubleclick.net/tag/js/%67pt.js",PAGE,PAGE),"encoding not normalized");
        check(!rule("https://securepubads.g.doubleclick.net/gampad/ads",PAGE,PAGE),"not all ad requests");
        check(!rule("https://example.org/tag/js/gpt.js",PAGE,PAGE),"not path-only");
        check(!rule(SCRIPT,PAGE,null),"missing referrer");
        check(!rule(SCRIPT,PAGE,"https://example.org/"),"origin only insufficient");
        check(!rule(SCRIPT,PAGE,"https://example.org/other"),"stale page");
        check(!rule(SCRIPT,PAGE,"https://other.example/news/article"),"foreign origin");
        for(String page:new String[]{"https://example.org/login","https://example.org/checkout","https://pay.example.org/home","https://example.org/rewarded","https://example.org/news?token=abc","https://example.org/%70ay","file:///android_asset/index.html","https://securepubads.g.doubleclick.net/tag","https://example.org/order","https://example.org/download"}){
            check(!rule(SCRIPT,page,page),"protected page "+page);
        }
        check(!WebAdPolicy.eligible(SCRIPT,"POST",false,false,false,PAGE,PAGE,false,false),"no POST");
        check(!WebAdPolicy.eligible(SCRIPT,"GET",true,false,false,PAGE,PAGE,false,false),"main frame");
        check(!WebAdPolicy.eligible(SCRIPT,"GET",false,true,false,PAGE,PAGE,false,false),"redirect");
        check(!WebAdPolicy.eligible(SCRIPT,"GET",false,false,true,PAGE,PAGE,false,false),"gesture");
        check(!WebAdPolicy.eligible(SCRIPT,"GET",false,false,false,PAGE,PAGE,true,false),"known SDK");
        check(!WebAdPolicy.eligible(SCRIPT,"GET",false,false,false,PAGE,PAGE,false,true),"reward session");
        check(WebAdPolicy.scriptDestination(null)&&WebAdPolicy.scriptDestination("script"),"script or absent optional destination");
        check(!WebAdPolicy.scriptDestination("document")&&!WebAdPolicy.scriptDestination("iframe")&&!WebAdPolicy.scriptDestination("image"),"non-script destination");
        String cap=FeatureRegistry.UNIVERSAL_WEB_AD_FILTER,pkg="com.example.app",other="com.example.other";
        String key=FeatureRegistry.universalAppKey(cap,pkg);
        check(!FeatureRegistry.defaultEnabled(cap)&&!FeatureRegistry.defaultEnabled(key),"off by default");
        check(ConfigScopePolicy.appKeyAllowed(key,new String[]{pkg},false),"own scope");
        check(!ConfigScopePolicy.appKeyAllowed(key,new String[]{other},false),"foreign scope denied");
        check(AppConfigPolicy.resetKeys(pkg).contains(key),"reset new key");
        Map<String,Object> prefs=new HashMap<>();
        prefs.putAll(AppConfigPolicy.universalChanges(prefs,cap,pkg,true,true));
        check(HomeAppPolicy.universalEnabled(prefs,cap,pkg)&&!HomeAppPolicy.universalEnabled(prefs,cap,other),"independent config");
        System.out.println("PASS "+n+" web ad policy cases");
    }
}
