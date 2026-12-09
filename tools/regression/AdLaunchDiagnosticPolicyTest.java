package com.sockc.unicomhook;
public final class AdLaunchDiagnosticPolicyTest{
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    private static final String VIEW="android.intent.action.VIEW",STORE="market://details?id=com.example.app",APK="https://example.org/files/app.apk";
    private static AdLaunchDiagnosticPolicy.Kind kind(String uri){return AdLaunchDiagnosticPolicy.classify(VIEW,uri,true,false,false);}
    public static void main(String[] args){
        check(kind(STORE)==AdLaunchDiagnosticPolicy.Kind.STORE,"market");
        check(kind("https://play.google.com/store/apps/details?id=com.example.app")==AdLaunchDiagnosticPolicy.Kind.STORE,"play");
        check(kind(APK)==AdLaunchDiagnosticPolicy.Kind.APK,"apk");
        for(String uri:new String[]{null,"https://example.org/","intent://x","file:///x.apk","https://example.org/update/app.apk","https://play.google.com.evil.org/store/apps/details?id=com.example.app","https://example.org/app.apk?token=1","https://example.org/%61pp.apk"})check(kind(uri)==AdLaunchDiagnosticPolicy.Kind.NONE,"unknown "+uri);
        check(AdLaunchDiagnosticPolicy.classify("android.intent.action.SEND",STORE,true,false,false)==AdLaunchDiagnosticPolicy.Kind.NONE,"not VIEW");
        check(AdLaunchDiagnosticPolicy.classify(VIEW,STORE,false,false,false)==AdLaunchDiagnosticPolicy.Kind.NONE,"unverified");
        check(AdLaunchDiagnosticPolicy.classify(VIEW,STORE,true,true,false)==AdLaunchDiagnosticPolicy.Kind.NONE,"explicit component");
        check(AdLaunchDiagnosticPolicy.classify(VIEW,STORE,true,false,true)==AdLaunchDiagnosticPolicy.Kind.NONE,"selector");
        check(AdLaunchDiagnosticPolicy.event(kind(STORE),false).equals("native_store_launch"),"native store");
        check(AdLaunchDiagnosticPolicy.event(kind(APK),false).equals("native_apk_launch"),"native apk");
        check(AdLaunchDiagnosticPolicy.event(kind(STORE),true).equals("post_close_store_launch"),"post close store");
        check(AdLaunchDiagnosticPolicy.event(kind(APK),true).equals("post_close_apk_launch"),"post close apk");
        check(AdLaunchDiagnosticPolicy.event(AdLaunchDiagnosticPolicy.Kind.NONE,true).isEmpty(),"no unknown count");
        OrdinaryAdSession s=new OrdinaryAdSession();Object cb=new Object(),host=new Object(),ad=new Object();
        long t=s.start(cb,host,100);
        check(!s.observedWindow(ad,101),"no window");
        check(s.bind(t,ad,102)&&!s.observedWindow(ad,103),"no display");
        check(s.shown(t,cb,104)&&s.observedWindow(ad,105),"verified window");
        check(!s.observedWindow(host,105),"foreign host");
        check(!s.closeClaimed(ad,105),"before claim");
        check(s.claim(t,ad,106)&&s.closeClaimed(ad,107),"close attempt");
        s.userInput(ad,108);check(s.observedWindow(ad,109)&&!s.closeClaimed(ad,109),"manual interaction not post-close");
        check(!s.navigationAllowed(ad,109),"manual interaction not blocked");
        s.externalClick(t,cb,110);check(!s.observedWindow(ad,111),"ambiguous external callback");
        s.end(t);check(!s.observedWindow(ad,112),"ended");
        long t2=s.start(cb,host,200);s.bind(t2,ad,201);s.shown(t2,cb,202);
        check(!s.observedWindow(ad,200+OrdinaryAdSession.LIMIT+1),"expired");
        System.out.println("PASS "+n+" ad launch diagnostic cases");
    }
}
