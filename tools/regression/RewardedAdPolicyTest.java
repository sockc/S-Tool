package com.sockc.unicomhook;

import java.util.*;

public final class RewardedAdPolicyTest {
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    public static void main(String[] args){
        RewardedAdSession s=new RewardedAdSession();
        Object ad=new Object(),listener=new Object(),window=new Object(),other=new Object();
        long t=s.start(ad,listener,100);
        check(s.active(100),"session protects ordinary scanner");
        check(!s.canClose(t,window,101),"no reward no close");
        check(s.bindWindow(t,window,110),"bind correct window");
        check(!s.reward(t,other,120),"unrelated callback rejected");
        check(!s.reward(t+1,listener,120),"foreign token");
        check(s.reward(t,listener,130),"matching real event");
        check(!s.reward(t,listener,131),"duplicate event");
        check(!s.canClose(t,other,140),"wrong window");
        check(s.canClose(t,window,140),"correct rewarded window");
        check(s.claimClose(t,window,140),"single claim");
        check(!s.claimClose(t,window,141),"no repeat click");
        s.end(t);check(!s.active(142),"dismiss ends");
        long t2=s.start(ad,new Object(),200);
        check(!s.reward(t,listener,210),"stale event");
        s.end(t);check(s.active(210),"old dismiss not new session");
        s.end(t2);
        long t3=s.start(ad,listener,300);s.bindWindow(t3,window,301);
        check(!s.bindWindow(t3,other,302),"changed window ambiguous");
        check(!s.reward(t3,listener,303),"ambiguous reward not acted");
        s.end(t3);
        long t4=s.start(ad,listener,400);
        long t5=s.start(other,new Object(),401);
        check(t4!=t5&&s.active(402),"overlapping shows protected");
        check(!s.canClose(t5,window,403),"overlap no close");
        s.end(t5);
        long t6=s.start(ad,listener,500);s.bindWindow(t6,window,501);s.reward(t6,listener,502);
        check(!s.canClose(t6,window,502+RewardedAdSession.CLOSE_MS+1),"post reward timeout");
        check(!s.active(500+RewardedAdSession.MAX_MS+1),"session expires");
        long t7=s.start(ad,listener,1000);s.bindWindow(t7,window,1010);s.invalidate(t7);
        check(!s.reward(t7,listener,1020),"unmatched listener fail closed");s.end(t7);
        long t8=s.start(ad,null,1100);
        check(!s.reward(t8,null,1101),"null listener rejected");s.end(t8);
        check(RewardedClosePolicy.googleAdWindow("com.google.android.gms.ads.AdActivity"),"known window");
        check(!RewardedClosePolicy.googleAdWindow("com.example.AdActivity"),"unknown window");
        check(RewardedClosePolicy.explicitClose("关闭广告","",""),"explicit Chinese close");
        check(RewardedClosePolicy.explicitClose("","Close ad",""),"explicit English close");
        check(RewardedClosePolicy.explicitClose("","","ad_close_button"),"specific native id");
        check(!RewardedClosePolicy.explicitClose("","","button"),"no geometric guess");
        check(!RewardedClosePolicy.explicitClose("跳过","","close_button"),"no skip");
        check(!RewardedClosePolicy.explicitClose("领取奖励","关闭广告",""),"no reward UI");
        check(!RewardedClosePolicy.explicitClose("安装","close",""),"no install");
        check(!RewardedClosePolicy.explicitClose("Download","","close_button"),"no download");
        check(!RewardedClosePolicy.explicitClose("Open","close",""),"conflicting label");
        check(!RewardedClosePolicy.explicitClose("Close in 5","",""),"no countdown");
        check(!RewardedClosePolicy.explicitClose("X","",""),"ambiguous text");
        check(AdSdkDetector.SDK.length==8&&AdSdkDetector.known("admob")&&!AdSdkDetector.known("unknown"),"bounded sdk catalog");
        check(AdSdkDetector.find(RewardedAdPolicyTest.class.getClassLoader(),"not.a.real.sdk")==null,"absent sdk safe");
        String pkg="com.example.a",otherPkg="com.example.b";
        for(String cap:new String[]{FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,FeatureRegistry.UNIVERSAL_AD_BANNER,FeatureRegistry.UNIVERSAL_AD_DIAGNOSTICS}){
            String key=FeatureRegistry.universalAppKey(cap,pkg);
            check(!FeatureRegistry.defaultEnabled(cap)&&!FeatureRegistry.defaultEnabled(key),"default off");
            check(ConfigScopePolicy.appKeyAllowed(key,new String[]{pkg},false),"own app key");
            check(!ConfigScopePolicy.appKeyAllowed(key,new String[]{otherPkg},false),"cross app denied");
            check(AppConfigPolicy.resetKeys(pkg).contains(key),"app reset includes new key");
            Map<String,Object> values=new HashMap<>();
            check(!HomeAppPolicy.universalEnabled(values,cap,pkg),"existing config unchanged");
            values.putAll(AppConfigPolicy.universalChanges(values,cap,pkg,true,true));
            check(HomeAppPolicy.universalEnabled(values,cap,pkg)&&!HomeAppPolicy.universalEnabled(values,cap,otherPkg),"independent app selection");
        }
        System.out.println("PASS "+n+" rewarded ad policy cases");
    }
}
