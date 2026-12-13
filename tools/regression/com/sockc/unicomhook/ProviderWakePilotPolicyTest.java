package com.sockc.unicomhook;

public final class ProviderWakePilotPolicyTest {
    private static int n;
    private static void check(boolean b){if(!b)throw new AssertionError("provider pilot case "+(n+1));n++;}
    public static void main(String[] args){
        String s=ProviderWakePilotPolicy.SPOTIFY,e=ProviderWakePilotPolicy.EDGE,t=ProviderWakePilotPolicy.TARGET;
        String sp=ProviderWakePilotPolicy.component(s),ep=ProviderWakePilotPolicy.component(e);
        check(ProviderWakePilotPolicy.match(s,t,sp,"example.facebook.provider"));
        check(ProviderWakePilotPolicy.match(e,t,ep,"example.facebook.attribution"));
        check(!ProviderWakePilotPolicy.match(s,t,ep,"example.facebook.provider"));
        check(!ProviderWakePilotPolicy.match(e,t,sp,"example.facebook.provider"));
        check(!ProviderWakePilotPolicy.match(t,t,sp,"example.facebook.provider"));
        check(!ProviderWakePilotPolicy.match("com.facebook.appmanager",t,sp,"example.facebook.provider"));
        String meta=ProviderWakePilotPolicy.META;
        check(ProviderWakePilotPolicy.match(meta,t,"com.facebook.fdidlite.FDIDLiteProvider","example.fdid"));
        check(!ProviderWakePilotPolicy.match(s,t,"com.facebook.fdidlite.FDIDLiteProvider","example.fdid"));
        check(ProviderWakePilotPolicy.validCaller(new String[]{meta},meta));
        check(!ProviderWakePilotPolicy.match(s,"com.other.app",sp,"example.facebook.provider"));
        for(String a:new String[]{null,"","0@example.facebook","example/facebook","example facebook","example.*","com.sockc.unicomhook.config"})
            check(!ProviderWakePilotPolicy.validAuthority(a));
        check(ProviderWakePilotPolicy.validAuthority("example.provider-1"));
        check(!ProviderWakePilotPolicy.validAuthority(new String(new char[201]).replace('\0','a')));
        check(ProviderWakePilotPolicy.validCaller(new String[]{s},s));
        check(!ProviderWakePilotPolicy.validCaller(new String[]{e},s));
        check(!ProviderWakePilotPolicy.validCaller(new String[]{s,e},s));
        check(!ProviderWakePilotPolicy.validCaller(null,s));
        check(!ProviderWakePilotPolicy.validCaller(new String[0],s));
        for(int mask=0;mask<64;mask++)
            check(ProviderWakePilotPolicy.block((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0,(mask&16)!=0,(mask&32)!=0)==(mask==63));
        System.out.println("PASS "+n+" provider wake exact pair, caller and stopped-state cases");
    }
}
