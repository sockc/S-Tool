package com.sockc.unicomhook;

import android.content.Context;
import android.content.pm.*;
import android.content.Intent;
import android.media.AudioManager;
import android.app.NotificationManager;
import java.util.*;

/** Conservative additional protection. Never changes permissions or device policy. */
final class FreezeProtection {
    private FreezeProtection(){}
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
    static boolean infrastructure(Context c,String pkg)throws PackageManager.NameNotFoundException{
        if(criticalPackage(pkg))return true;
        PackageInfo info=c.getPackageManager().getPackageInfo(pkg,PackageManager.GET_SERVICES);
        if(info.services!=null)for(ServiceInfo service:info.services)
            if(service!=null&&protectedService(service.permission))return true;
        return false;
    }
    static boolean quiet(Context c){
        try{
            AudioManager audio=c.getSystemService(AudioManager.class);
            return audio!=null&&!audio.isMusicActive()&&audio.getMode()==AudioManager.MODE_NORMAL;
        }catch(Exception e){return false;}
    }
}
