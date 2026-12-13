package com.sockc.unicomhook;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.*;
import android.os.Bundle;
import android.os.Binder;

/** Isolated local pilot. Rules are disabled by default and never exported to unrelated callers. */
final class ProviderWakePilotStore {
    static final String PREF="s_tool_provider_wake_pilot_v1";
    static final String METHOD="provider_wake_pilot";
    private ProviderWakePilotStore(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
    static boolean enabled(Context c,String source){return ProviderWakePilotPolicy.component(source)!=null&&prefs(c).getBoolean(source,false);}
    static boolean set(Context c,String source,boolean on){
        return ProviderWakePilotPolicy.component(source)!=null&&prefs(c).edit().putBoolean(source,on).commit();
    }
    static Bundle query(Context c,String source,Bundle extras){
        Bundle out=new Bundle();
        if(c==null||extras==null||!enabled(c,source))return out;
        try{
            int uid=Binder.getCallingUid();
            if(uid/100000!=android.os.Process.myUid()/100000||uid<10000)return out;
            PackageManager pm=c.getPackageManager();
            if(!ProviderWakePilotPolicy.validCaller(pm.getPackagesForUid(uid),source))return out;
            ApplicationInfo caller=pm.getApplicationInfo(source,0);
            if(caller.uid!=uid)return out;
            ApplicationInfo target=pm.getApplicationInfo(ProviderWakePilotPolicy.TARGET,0);
            if(target.uid/100000!=uid/100000||target.uid==uid||!target.enabled)return out;
            String authority=extras.getString("authority");
            if(authority==null){
                PackageInfo info=pm.getPackageInfo(ProviderWakePilotPolicy.TARGET,PackageManager.GET_PROVIDERS);
                java.util.ArrayList<String> found=new java.util.ArrayList<>();
                if(info.providers!=null)for(ProviderInfo provider:info.providers){
                    if(provider.authority==null||!provider.enabled||!provider.exported)continue;
                    for(String a:provider.authority.split(";"))
                        if(ProviderWakePilotPolicy.match(source,provider.packageName,provider.name,a)&&found.size()<16)found.add(a);
                }
                out.putStringArray("authorities",found.toArray(new String[0]));
                return out;
            }
            if(!ProviderWakePilotPolicy.validAuthority(authority))return out;
            ProviderInfo provider=pm.resolveContentProvider(authority,0);
            boolean exact=provider!=null&&provider.enabled&&provider.exported&&ProviderWakePilotPolicy.match(source,provider.packageName,provider.name,authority);
            PackageInfo targetInfo=pm.getPackageInfo(ProviderWakePilotPolicy.TARGET,0);
            if(targetInfo.applicationInfo==null||targetInfo.applicationInfo.uid!=target.uid||targetInfo.firstInstallTime<=0)return out;
            RootFreeze.Target identity=new RootFreeze.Target(ProviderWakePilotPolicy.TARGET,"Facebook",
                    target.uid,target.uid/100000,targetInfo.firstInstallTime);
            boolean configured=new LockFreezeStore(c).rule(identity)!=null||new ExitFreezeStore(c).rule(identity)!=null;
            boolean stopped=(targetInfo.applicationInfo.flags&ApplicationInfo.FLAG_STOPPED)!=0;
            out.putBoolean("block",ProviderWakePilotPolicy.block(true,true,configured,stopped,exact,true));
        }catch(Exception ignored){/* unknown state: allow original behavior */}
        return out;
    }
}
