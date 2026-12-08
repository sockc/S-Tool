package com.sockc.unicomhook;

import java.util.Set;

public final class StabilityPolicyTest {
    static int passed;
    static void check(boolean b,String m){if(!b)throw new AssertionError(m);passed++;}
    public static void main(String[] args) {
        check(SplashDecision.candidate("跳过 3s","",true,true),"countdown");
        check(SplashDecision.candidate("3秒后跳过","",true,true),"reverse countdown");
        check(SplashDecision.candidate("","splash_skip",false,true),"icon");
        check(!SplashDecision.candidate("跳转","ad_skip",true,true),"no redirect");
        check(!SplashDecision.candidate("立即购买","ad_skip",true,true),"no shopping");
        check(!SplashDecision.candidate("关闭","",true,true),"no generic close");
        check(!SplashDecision.candidate("跳过","",false,true),"no context");
        check(!SplashDecision.candidate("跳过","",true,false),"no arbitrary page");
        Set<String> taobao=ConfigScopePolicy.allowedKeys(new String[]{"com.taobao.taobao"},false);
        check(taobao.contains("taobao.cold_splash"),"own");
        check(!taobao.contains("tiktok.feed_ads"),"no other app");
        check(taobao.contains(FeatureRegistry.UNIVERSAL_SPLASH_SKIP),"universal switch");
        String k=FeatureRegistry.universalAppKey(FeatureRegistry.UNIVERSAL_SPLASH_SKIP,"com.taobao.taobao");
        check(ConfigScopePolicy.appKeyAllowed(k,new String[]{"com.taobao.taobao"},false),"own app key");
        check(!ConfigScopePolicy.appKeyAllowed(k,new String[]{"com.zhiliaoapp.musically"},false),"other app key");
        check(!ConfigScopePolicy.appKeyAllowed(k,null,false),"unknown caller");
        check(ConfigScopePolicy.appKeyAllowed(k,null,true),"module own caller");
        check(ConfigScopePolicy.allowedKeys(null,true).contains("tiktok.feed_ads"),"module own keys");
        System.out.println("PASS "+passed+" splash/scope cases");
    }
}
