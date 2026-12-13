package com.sockc.unicomhook;

import android.content.Context;
import android.content.pm.*;
import android.media.AudioManager;

/** Conservative additional protection. Never changes permissions or device policy. */
final class FreezeProtection {
    private FreezeProtection(){}
    static boolean infrastructure(Context c,String pkg)throws PackageManager.NameNotFoundException{
        if(FreezeSafetyPolicy.criticalPackage(pkg))return true;
        PackageInfo info=c.getPackageManager().getPackageInfo(pkg,PackageManager.GET_SERVICES);
        if(info.services!=null)for(ServiceInfo service:info.services)
            if(service!=null&&FreezeSafetyPolicy.protectedService(service.permission))return true;
        return false;
    }
    static boolean quiet(Context c){
        try{
            AudioManager audio=c.getSystemService(AudioManager.class);
            return audio!=null&&FreezeSafetyPolicy.quiet(true,audio.isMusicActive(),audio.getMode());
        }catch(Exception e){return false;}
    }
}
