package com.sockc.unicomhook;

import java.util.Arrays;

/** Pure protection predicates, separate from Android lookups. */
final class FreezeSafetyPolicy {
    private FreezeSafetyPolicy(){}
    static boolean criticalPackage(String pkg){
        return Arrays.asList("com.topjohnwu.magisk","me.weishu.kernelsu","me.bmax.apatch",
                "org.lsposed.manager","com.zzzmode.appopsx","github.tornaco.android.thanos",
                "com.android.vending","com.boxproxy.box","com.termux","com.termux.boot",
                "com.termux.tasker","com.termux.widget").contains(pkg);
    }
    static boolean protectedService(String permission){
        return "android.permission.BIND_VPN_SERVICE".equals(permission)
                ||"android.permission.BIND_INCALL_SERVICE".equals(permission)
                ||"android.permission.BIND_CONNECTION_SERVICE".equals(permission);
    }
    static boolean quiet(boolean audioKnown,boolean musicActive,int mode){
        return audioKnown&&!musicActive&&mode==0;
    }
}
