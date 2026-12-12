package com.sockc.unicomhook;

import android.content.Context;
import android.content.Intent;
import android.content.ComponentName;
import android.content.pm.*;
import android.provider.Settings;
import android.app.admin.DevicePolicyManager;
import android.telecom.TelecomManager;
import android.provider.Telephony;
import java.io.IOException;
import java.util.*;

/** Explicit manual stop or narrowly guarded opt-in lock cycle. No package suspension changes. */
final class RootFreeze {
    private RootFreeze(){}
    static final class Target {
        final String pkg,label;final int uid,user;final long installedAt;
        Target(String pkg,String label,int uid,int user,long stamp){
            this.pkg=pkg;this.label=label;this.uid=uid;this.user=user;installedAt=stamp;
        }
        boolean same(Target t){return t!=null&&pkg.equals(t.pkg)&&uid==t.uid&&user==t.user&&installedAt==t.installedAt;}
    }
    private static boolean componentMatches(String flattened,String pkg){
        if(flattened==null)return false;
        for(String value:flattened.split(":")){
            ComponentName name=ComponentName.unflattenFromString(value);
            if(name!=null&&pkg.equals(name.getPackageName()))return true;
        }
        return false;
    }
    private static boolean protectedRole(Context c,String pkg){
        PackageManager pm=c.getPackageManager();
        Intent home=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for(ResolveInfo info:pm.queryIntentActivities(home,0))if(info.activityInfo!=null&&pkg.equals(info.activityInfo.packageName))return true;
        if(componentMatches(Settings.Secure.getString(c.getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD),pkg)
                ||componentMatches(Settings.Secure.getString(c.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),pkg)
                ||componentMatches(Settings.Secure.getString(c.getContentResolver(),"enabled_notification_listeners"),pkg))return true;
        TelecomManager telecom=c.getSystemService(TelecomManager.class);
        if(telecom!=null&&pkg.equals(telecom.getDefaultDialerPackage()))return true;
        if(pkg.equals(Telephony.Sms.getDefaultSmsPackage(c)))return true;
        DevicePolicyManager dpm=c.getSystemService(DevicePolicyManager.class);
        if(dpm!=null){List<ComponentName> admins=dpm.getActiveAdmins();if(admins!=null)for(ComponentName admin:admins)if(pkg.equals(admin.getPackageName()))return true;}
        return Arrays.asList("com.topjohnwu.magisk","me.weishu.kernelsu","me.bmax.apatch","org.lsposed.manager","com.zzzmode.appopsx","github.tornaco.android.thanos","com.android.vending").contains(pkg);
    }
    static Target resolve(Context c,String pkg){
        if(!AppConfigPolicy.validPackage(pkg))return null;
        try{
            PackageManager pm=c.getPackageManager();
            PackageInfo p=pm.getPackageInfo(pkg,0);ApplicationInfo a=p.applicationInfo;
            if(a==null||p.firstInstallTime<=0)return null;
            int user=android.os.Process.myUid()/100000;
            boolean system=(a.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0;
            if(!FreezePolicy.eligible(pkg,a.uid,user,system,pkg.equals(c.getPackageName()),
                    a.enabled&&pm.getLaunchIntentForPackage(pkg)!=null,protectedRole(c,pkg),pm.getPackagesForUid(a.uid)))return null;
            return new Target(pkg,String.valueOf(a.loadLabel(pm)),a.uid,user,p.firstInstallTime);
        }catch(Exception e){return null;}
    }
    static List<Target> candidates(Context c){
        List<Target> out=new ArrayList<>();
        for(ApplicationInfo a:c.getPackageManager().getInstalledApplications(0)){
            if((a.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0)continue;
            Target t=resolve(c,a.packageName);if(t!=null)out.add(t);
        }
        java.text.Collator collator=java.text.Collator.getInstance(Locale.SIMPLIFIED_CHINESE);
        out.sort((a,b)->{int n=collator.compare(a.label,b.label);return n==0?a.pkg.compareTo(b.pkg):n;});
        return out;
    }
    private static void verify(Context c,Target target)throws IOException{
        if(target==null||!target.same(resolve(c,target.pkg)))throw new IOException("应用身份或保护状态已变化");
    }
    static synchronized FreezePolicy.State inspect(Context c,Target target)throws Exception{
        verify(c,target);
        FreezePolicy.State state=FreezePolicy.parse(RootCommandRunner.run(FreezePolicy.inspectCommand(target.pkg,target.user),12),target.user);
        verify(c,target);FreezeHistory.observe(c,target,state,false);return state;
    }
    static FreezePolicy.State stopWhenLocked(Context c,Target target,boolean strict,java.util.function.BooleanSupplier allowed)throws Exception{
        return stopWhenAllowed(c,target,strict,allowed);
    }
    static synchronized FreezePolicy.State stopWhenAllowed(Context c,Target target,boolean strict,java.util.function.BooleanSupplier allowed)throws Exception{
        return guardedStop(c,target,strict,false,allowed);
    }
    static synchronized FreezePolicy.State recheck(Context c,Target target,java.util.function.BooleanSupplier allowed)throws Exception{
        return guardedStop(c,target,true,true,allowed);
    }
    private static FreezePolicy.State guardedStop(Context c,Target target,boolean strict,boolean recheck,java.util.function.BooleanSupplier allowed)throws Exception{
        if(!allowed.getAsBoolean())return FreezePolicy.State.UNKNOWN;
        FreezePolicy.State before=inspect(c,target);
        if(before!=FreezePolicy.State.NOT_STOPPED)return before;
        if(!allowed.getAsBoolean())return FreezePolicy.State.UNKNOWN;
        String state=RootCommandRunner.run("/system/bin/am get-uid-state "+target.uid,8);
        if(recheck){
            FreezeHistory.recheckObservation(c,target,state);
            if(!WakeFreezePolicy.retry(before,state))return FreezePolicy.State.UNKNOWN;
        }else if(!LockFreezePolicy.eligibleUid(state,strict))return FreezePolicy.State.UNKNOWN;
        verify(c,target);
        // Final cancellation and media/lock check just before the only mutation.
        if(!allowed.getAsBoolean())return FreezePolicy.State.UNKNOWN;
        RootCommandRunner.run(FreezePolicy.stopCommand(target.pkg,target.user),12);
        FreezePolicy.State after=inspect(c,target);
        FreezeHistory.observe(c,target,after,true);
        return after;
    }
    static synchronized FreezePolicy.State stop(Context c,Target target)throws Exception{
        FreezePolicy.State before=inspect(c,target);
        if(before==FreezePolicy.State.STOPPED)return before;
        if(!FreezePolicy.canStop(before))throw new IOException("应用已挂起、不可用或状态无法确认；不修改现有冻结方式");
        verify(c,target);
        RootCommandRunner.run(FreezePolicy.stopCommand(target.pkg,target.user),12);
        FreezePolicy.State after=inspect(c,target);
        FreezeHistory.observe(c,target,after,true);
        return after;
    }
}
