package com.sockc.unicomhook;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import java.io.*;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;

/** Root is requested only by the module UI, never in a target app or exported provider. */
final class RootNetworkFirewall {
    private static final String PREF="s_tool_network_firewall_v1";
    private static final String INSTALL="install:";
    static final ReentrantLock LOCK=new ReentrantLock();
    private static volatile FirewallPolicy.Snapshot lastVerified;
    static FirewallPolicy.Snapshot cached(){return lastVerified;}
    static boolean verifiedBlocked(Context c,ApplicationInfo a){
        FirewallPolicy.Snapshot s=lastVerified;
        return s!=null&&s.blocked(a.uid)&&owned(c,a.uid,a.packageName)&&eligible(c,a);
    }
    static FirewallPolicy.Snapshot inspect()throws Exception{
        LOCK.lock();
        try{lastVerified=null;return lastVerified=FirewallPolicy.read(BACKEND);}
        finally{LOCK.unlock();}
    }
    static FirewallPolicy.Snapshot setForApp(Context c,String pkg,int uid,boolean block)throws Exception{
        LOCK.lock();
        try{
            ApplicationInfo a=c.getPackageManager().getApplicationInfo(pkg,0);
            if(a.uid!=uid||!eligible(c,a))throw new IOException("应用 UID 已变化或受保护");
            FirewallPolicy.Snapshot before=inspect();
            if(before.any(uid)&&!owned(c,uid,pkg))throw new IOException("规则归属不明，请使用防火墙总恢复");
            return set(c,pkg,uid,block);
        }finally{LOCK.unlock();}
    }
    static void restart(Context c,String pkg,int uid)throws Exception{
        if(!AppConfigPolicy.validPackage(pkg)||pkg.equals(c.getPackageName()))throw new IOException("不允许重启该应用");
        ApplicationInfo a=c.getPackageManager().getApplicationInfo(pkg,0);
        int user=android.os.Process.myUid()/100000;
        if(a.uid!=uid||uid/100000!=user||!eligible(c,a))throw new IOException("仅支持当前用户的独立非系统应用");
        root("/system/bin/am force-stop --user "+user+" "+pkg,12);
    }
    static final FirewallPolicy.Backend BACKEND=(family,args)->{
        if(!"iptables".equals(family)&&!"ip6tables".equals(family))throw new IllegalArgumentException();
        // Select a known system binary before any rule command runs. Never retry a mutation.
        String system="/system/bin/"+family, xbin="/system/xbin/"+family;
        return root("if [ -x "+system+" ]; then "+system+" -w 3 -t filter "+args+
                "; elif [ -x "+xbin+" ]; then "+xbin+" -w 3 -t filter "+args+
                "; else echo '"+family+" unavailable'; exit 127; fi",12);
    };
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
    static boolean eligible(Context c,ApplicationInfo a){
        try{return FirewallPolicy.eligible(a.uid,(a.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0,
                c.getPackageName().equals(a.packageName),a.packageName,c.getPackageManager().getPackagesForUid(a.uid));}
        catch(Exception e){return false;}
    }
    static String root(String command,int seconds)throws Exception{
        return RootCommandRunner.run(command,seconds);
    }
    static FirewallPolicy.Snapshot refresh(Context c)throws Exception{
        LOCK.lock();
        try{
            lastVerified=null;
            FirewallPolicy.Snapshot state=FirewallPolicy.read(BACKEND);
            // Discard stale managed entries on uninstall / UID reassignment, never
            // blindly apply stored UIDs after reboot. Rules are the source of truth.
            for(Map.Entry<String,?> e:prefs(c).getAll().entrySet()){
                if(!(e.getValue() instanceof String))continue;
                int uid;try{uid=Integer.parseInt(e.getKey());}catch(Exception ignored){continue;}
                if(!FirewallPolicy.safeUid(uid))continue;
                String pkg=(String)e.getValue();
                boolean valid=owned(c,uid,pkg);
                if(valid)try{valid=eligible(c,c.getPackageManager().getApplicationInfo(pkg,0));}catch(Exception lookupFailure){valid=false;}
                // Legacy bindings without installation identity are not trusted after reinstall.
                if(state.any(uid)&&!valid)state=FirewallPolicy.change(BACKEND,uid,false);
                if(!state.any(uid))forget(c,uid);
            }
            return lastVerified=state;
        }finally{LOCK.unlock();}
    }
    private static FirewallPolicy.Snapshot set(Context c,String pkg,int uid,boolean block)throws Exception{
        LOCK.lock();
        try{
            lastVerified=null;
            if(block){
                ApplicationInfo a=c.getPackageManager().getApplicationInfo(pkg,0);
                if(a.uid!=uid||!eligible(c,a))throw new IOException("应用 UID 已变化或属于受保护应用");
                long stamp=installation(c,pkg,uid);
                if(stamp<=0)throw new IOException("无法核验应用安装身份");
                if(!prefs(c).edit().putString(String.valueOf(uid),pkg).putLong(INSTALL+uid,stamp).commit())throw new IOException("无法保存规则归属");
                if(!owned(c,uid,pkg))throw new IOException("应用安装身份已变化，请刷新");
            }
            FirewallPolicy.Snapshot state=FirewallPolicy.change(BACKEND,uid,block);
            if(block&&(!owned(c,uid,pkg)||!currentlyEligible(c,pkg,uid))){
                FirewallPolicy.change(BACKEND,uid,false);
                forget(c,uid);
                throw new IOException("应用安装身份已变化，已撤销断网");
            }
            if(!block)forget(c,uid);
            return lastVerified=state;
        }finally{LOCK.unlock();}
    }
    private static boolean currentlyEligible(Context c,String pkg,int uid){
        try{ApplicationInfo a=c.getPackageManager().getApplicationInfo(pkg,0);return a.uid==uid&&eligible(c,a);}
        catch(Exception e){return false;}
    }
    private static long installation(Context c,String pkg,int uid){
        try{
            android.content.pm.PackageInfo p=c.getPackageManager().getPackageInfo(pkg,0);
            return p.applicationInfo!=null&&p.applicationInfo.uid==uid?p.firstInstallTime:0;
        }catch(Exception e){return 0;}
    }
    private static void forget(Context c,int uid){
        prefs(c).edit().remove(String.valueOf(uid)).remove(INSTALL+uid).commit();
    }
    static FirewallPolicy.Snapshot clear(Context c)throws Exception{
        LOCK.lock();
        try{lastVerified=null;FirewallPolicy.clear(BACKEND);FirewallPolicy.Snapshot s=FirewallPolicy.read(BACKEND);prefs(c).edit().clear().commit();return lastVerified=s;}
        finally{LOCK.unlock();}
    }
    static boolean recordedOwner(Context c,int uid,String pkg){
        return FirewallPolicy.safeUid(uid)&&pkg!=null&&pkg.equals(prefs(c).getString(String.valueOf(uid),null));
    }
    static boolean owned(Context c,int uid,String pkg){
        if(!recordedOwner(c,uid,pkg))return false;
        long stamp=prefs(c).getLong(INSTALL+uid,0);
        return stamp>0&&stamp==installation(c,pkg,uid);
    }
    static void onRemoved(Context c,int uid,String pkg){
        if(!recordedOwner(c,uid,pkg)||owned(c,uid,pkg))return;
        // Invalidate the cached observation even if another operation owns the lock.
        lastVerified=null;
        if(!LOCK.tryLock())return;
        try{
            if(!recordedOwner(c,uid,pkg)||owned(c,uid,pkg))return;
            // Broadcast cleanup is bounded and best effort. Keep the record for
            // exact readback and cleanup on the next explicit UI refresh.
            String rule=FirewallPolicy.rule(uid);
            root("failed=0; for f in iptables ip6tables; do "+
                    "b=/system/bin/$f; [ -x \"$b\" ] || b=/system/xbin/$f; "+
                    "if [ ! -x \"$b\" ]; then failed=1; continue; fi; "+
                    "n=0; while \"$b\" -w 1 -t filter -C OUTPUT "+rule+" 2>/dev/null; do "+
                    "if [ \"$n\" -ge 64 ] || ! \"$b\" -w 1 -t filter -D OUTPUT "+rule+
                    "; then failed=1; break; fi; n=$((n+1)); done; done; exit $failed",6);
        }catch(Exception ignored){}finally{LOCK.unlock();}
    }
}
