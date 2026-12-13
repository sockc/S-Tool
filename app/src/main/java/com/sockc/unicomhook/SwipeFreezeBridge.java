package com.sockc.unicomhook;

import android.content.Context;
import android.content.Intent;
import android.content.pm.*;
import android.os.Binder;
import android.os.Bundle;
import android.os.Build;
import android.os.SystemClock;

/** Authenticated launcher-only event ingress. No Root or mutation on the Binder thread. */
final class SwipeFreezeBridge {
    static final String METHOD="swipe_freeze_v1";
    private SwipeFreezeBridge(){}
    static boolean enabled(Context c){return new FreezeRunStore(c).mode(FreezeModePolicy.SWIPE);}
    static boolean set(Context c,boolean on){return new FreezeRunStore(c).mode(FreezeModePolicy.SWIPE,on);}
    static Bundle call(Context c,String source,Bundle extras){
        Bundle out=new Bundle();
        if(c==null||extras==null||!enabled(c)||!LockFreezeService.running)return out;
        try{
            int uid=Binder.getCallingUid(),user=android.os.Process.myUid()/100000;
            if(uid/100000!=user||!SwipeOriginPolicy.candidate(source,source,Build.VERSION.SDK_INT))return out;
            PackageManager pm=c.getPackageManager();
            String[] packages=pm.getPackagesForUid(uid);
            if(packages==null||packages.length!=1||!source.equals(packages[0]))return out;
            ApplicationInfo app=pm.getApplicationInfo(source,0);
            if(app.uid!=uid||(app.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))==0)return out;
            ResolveInfo home=pm.resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY);
            if(home==null||home.activityInfo==null||!source.equals(home.activityInfo.packageName))return out;
            long token=Binder.clearCallingIdentity();
            try{
                FreezeRunStore run=new FreezeRunStore(c);
                if(!run.requested()||!ExitFreezeMonitor.permitted(c)||!FreezeRunStore.notifications(c))return out;
                if("ready".equals(extras.getString("op"))){
                    String session=LockFreezeService.swipeSession();if(session==null)return out;
                    out.putBoolean("ready",true);out.putString("session",session);out.putLong("revision",run.modeRevision());return out;
                }
                if(!"removed".equals(extras.getString("op")))return out;
                int id=extras.getInt("task",-1),targetUser=extras.getInt("user",-1);
                String pkg=extras.getString("pkg");long event=extras.getLong("elapsed",-1),wall=extras.getLong("wall",-1);
                if(id<0||targetUser!=user||!AppConfigPolicy.validPackage(pkg)||source.equals(pkg)
                        ||!SwipeFreezePolicy.coherent(event,SystemClock.elapsedRealtime(),wall,System.currentTimeMillis()))return out;
                out.putBoolean("queued",LockFreezeService.enqueueSwipe(source,pkg,id,event,wall,extras.getString("session"),extras.getLong("revision",-1)));
            }finally{Binder.restoreCallingIdentity(token);}
        }catch(Exception ignored){}
        return out;
    }
}
