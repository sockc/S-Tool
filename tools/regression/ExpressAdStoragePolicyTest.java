package com.sockc.unicomhook;
import java.util.*;
public final class ExpressAdStoragePolicyTest {
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    public static void main(String[] args){
        int banner=ExpressAdIdentity.BANNER,feed=ExpressAdIdentity.FEED,none=ExpressAdIdentity.NONE;
        check(ExpressAdIdentity.format("loadBannerExpressAd")==banner,"banner");
        check(ExpressAdIdentity.format("loadNativeExpressAd")==feed,"feed");
        check(ExpressAdIdentity.format("loadInteractionExpressAd")==none,"interstitial denied");
        check(ExpressAdIdentity.format("loadExpressDrawFeedAd")==none,"draw denied");
        check(ExpressAdIdentity.format(null)==none,"unknown");
        ExpressAdIdentity i=new ExpressAdIdentity();
        Object b=new Object(),f=new Object(),unknown=new Object(),a=new Object(),c=new Object(),d=new Object();
        check(i.formatOf(a)==none,"unknown object");
        check(!i.bind(b,a),"unknown callback");
        check(i.load(b,banner)&&i.bind(b,a)&&i.formatOf(a)==banner,"real banner");
        check(i.bind(b,a),"idempotent object binding");
        check(i.load(f,feed)&&i.bind(f,c)&&i.formatOf(c)==feed,"real feed");
        check(!i.load(unknown,none)&&!i.bind(unknown,d),"unsupported format");
        check(!i.load(b,feed)&&i.formatOf(a)==none,"callback reuse invalidates previous format");
        check(!i.bind(b,d),"ambiguous reuse");
        check(i.formatOf(c)==feed,"independent listener");
        check(!i.bind(unknown,c)&&i.formatOf(c)==none,"unknown association invalidates");
        Object b2=new Object(),f2=new Object(),obj=new Object();
        check(i.load(b2,banner)&&i.bind(b2,obj),"fresh ad");
        check(i.load(f2,feed)&&!i.bind(f2,obj)&&i.formatOf(obj)==none,"cross format object conflict");
        check(!i.bind(b2,obj),"conflict irreversible");
        check(!i.load(null,banner),"null callback");
        check(!i.bind(f2,null),"null ad");
        Map<String,Object> values=new HashMap<>();
        int today=2026344;
        values.put("a.confirmed",12);values.put("a.confirmed.day",today-1);
        values.put("a.compat","compatible");values.put("a.compat.day",today-1);
        values.put("b.confirmed",3);values.put("b.confirmed.day",today);
        values.put("c.confirmed",9);values.put("c.confirmed.day",today+1);
        values.put("d.day",today-2);values.put("e.day","bad");values.put("f.day",0);values.put("f",1);
        Set<String> expired=AdStatsRetention.expired(values,today);
        check(expired.size()==2&&expired.contains("a.confirmed")&&expired.contains("a.confirmed.day"),"old counter pair only");
        check(!expired.contains("a.compat")&&!expired.contains("a.compat.day"),"historical compatibility preserved");
        check(!expired.contains("b.confirmed"),"today retained");
        check(!expired.contains("c.confirmed"),"future retained");
        check(!expired.contains("d.day")&&!expired.contains("e.day")&&!expired.contains("f.day"),"malformed retained");
        check(values.size()==12,"no mutation during planning");
        System.out.println("PASS "+n+" express ad identity and stats storage cases");
    }
}
