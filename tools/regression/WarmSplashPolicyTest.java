package com.sockc.unicomhook;
import java.util.*;
public final class WarmSplashPolicyTest{
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    public static void main(String[] args){
        WarmSplashPolicy s=new WarmSplashPolicy();Object a=new Object(),b=new Object(),c=new Object();
        s.start(a,0);check(s.token(1)==0,"cold excluded");
        s.start(b,1000);s.stop(a,1100);check(s.token(1200)==0,"activity switch not warm");
        s.stop(b,2000);s.start(c,3000);check(s.token(3001)==0,"short background excluded");
        s.stop(c,4000);s.start(a,19000);long t=s.token(19000);
        check(t!=0,"15 seconds background");
        s.start(b,19100);s.stop(a,19200);check(s.token(19300)==t,"same foreground epoch");
        check(s.claim(t,19400),"single claim");check(!s.claim(t,19401)&&s.token(19401)==0,"no repeat");
        s.stop(b,20000);s.start(c,35000);long t2=s.token(35001);
        check(t2!=0&&t2!=t,"next epoch");check(!s.claim(t,35001),"stale token");
        s.input();check(s.token(35002)==0,"user interaction");
        s.stop(c,36000);s.start(a,51000);long t3=s.token(51000);
        check(t3!=0&&s.token(56000)==t3,"bounded window");
        check(s.token(56001)==0,"expiry");check(s.token(50999)==0,"clock reversal");
        s.stop(a,57000);check(s.token(57001)==0,"background cancels");
        check(WarmSplashPolicy.activity("com.example.app","com.example.app.ads.SplashAdActivity"),"explicit splash");
        check(!WarmSplashPolicy.activity("com.example.app","com.example.app.MainActivity"),"ordinary page");
        check(!WarmSplashPolicy.activity("com.example.app","com.other.SplashAdActivity"),"foreign class");
        check(!WarmSplashPolicy.activity("com.example.app","com.example.app.RewardSplashAdActivity"),"not substring");
        check(WarmSplashPolicy.close("关闭广告","","splash_close"),"explicit Chinese");
        check(WarmSplashPolicy.close("","Skip ad","skip_ad"),"explicit English");
        check(!WarmSplashPolicy.close("跳过","","skip_ad"),"generic skip");
        check(!WarmSplashPolicy.close("3秒后跳过","","skip_ad"),"countdown");
        check(!WarmSplashPolicy.close("关闭广告","领取奖励","splash_close"),"conflicting label");
        check(!WarmSplashPolicy.close("","","splash_close"),"resource only");
        check(!WarmSplashPolicy.close("关闭广告","","button"),"unknown resource");
        check(WarmSplashPolicy.coldAllowed(false,false)&&WarmSplashPolicy.warmAllowed(false,false),"ordinary config");
        check(!WarmSplashPolicy.coldAllowed(true,false)&&WarmSplashPolicy.warmAllowed(false,false),"cold dedicated only");
        check(WarmSplashPolicy.coldAllowed(false,false)&&!WarmSplashPolicy.warmAllowed(true,false),"warm dedicated only");
        check(!WarmSplashPolicy.coldAllowed(false,true)&&!WarmSplashPolicy.warmAllowed(false,true),"exclusive dedicated");
        WarmSplashPolicy overflow=new WarmSplashPolicy();List<Object> objects=new ArrayList<>();
        for(int i=0;i<65;i++){Object o=new Object();objects.add(o);overflow.start(o,i);}
        for(Object o:objects)overflow.stop(o,100);
        overflow.start(a,20000);check(overflow.token(20000)==0,"overflow fail closed");
        System.out.println("PASS "+n+" warm splash policy cases");
    }
}
