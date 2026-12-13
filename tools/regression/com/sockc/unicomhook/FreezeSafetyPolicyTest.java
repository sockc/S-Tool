package com.sockc.unicomhook;

public final class FreezeSafetyPolicyTest {
    private static int n;
    private static void check(boolean b){if(!b)throw new AssertionError("freeze safety case "+(n+1));n++;}
    public static void main(String[] args){
        for(String pkg:new String[]{"com.topjohnwu.magisk","me.weishu.kernelsu","me.bmax.apatch","org.lsposed.manager",
            "github.tornaco.android.thanos","com.boxproxy.box","com.termux","com.termux.boot","com.android.vending"})
            check(FreezeSafetyPolicy.criticalPackage(pkg));
        for(String pkg:new String[]{"com.eg.android.AlipayGphone","com.taobao.taobao","com.example.vpnlookalike","com.termux.other",null})
            check(!FreezeSafetyPolicy.criticalPackage(pkg));
        for(String p:new String[]{"android.permission.BIND_VPN_SERVICE","android.permission.BIND_INCALL_SERVICE","android.permission.BIND_CONNECTION_SERVICE"})
            check(FreezeSafetyPolicy.protectedService(p));
        for(String p:new String[]{null,"","android.permission.INTERNET","android.permission.BIND_VPN_SERVICE_FAKE"})
            check(!FreezeSafetyPolicy.protectedService(p));
        check(FreezeSafetyPolicy.quiet(true,false,0));
        check(!FreezeSafetyPolicy.quiet(false,false,0));
        check(!FreezeSafetyPolicy.quiet(true,true,0));
        for(int mode=-1;mode<=8;mode++)if(mode!=0)check(!FreezeSafetyPolicy.quiet(true,false,mode));
        check(FreezeRootStatus.describe().equals("尚未核验"));
        for(RootCommandRunner.Reason reason:RootCommandRunner.Reason.values())
            check(FreezeRootStatus.message(reason)!=null&&!FreezeRootStatus.message(reason).isEmpty());
        System.out.println("PASS "+n+" freeze infrastructure, media safety and root status cases");
    }
}
