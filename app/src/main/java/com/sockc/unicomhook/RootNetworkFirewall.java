package com.sockc.unicomhook;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/** Root is requested only by the module UI, never in a target app or exported provider. */
final class RootNetworkFirewall {
    private static final String PREF="s_tool_network_firewall_v1";
    static final ReentrantLock LOCK=new ReentrantLock();
    static final FirewallPolicy.Backend BACKEND=(family,args)->{
        if(!"iptables".equals(family)&&!"ip6tables".equals(family))throw new IllegalArgumentException();
        return root("/system/bin/"+family+" -w 3 -t filter "+args,12);
    };
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
    static boolean eligible(Context c,ApplicationInfo a){
        try{return FirewallPolicy.eligible(a.uid,(a.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0,
                c.getPackageName().equals(a.packageName),a.packageName,c.getPackageManager().getPackagesForUid(a.uid));}
        catch(Exception e){return false;}
    }
    static String root(String command,int seconds)throws Exception{
        Process process=new ProcessBuilder("su","-c","[ \"$(id -u)\" = 0 ] || exit 77; "+command).redirectErrorStream(true).start();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        final boolean[] overflow={false}, readFailed={false};
        Thread reader=new Thread(()->{
            try(InputStream in=process.getInputStream()){
                byte[] buffer=new byte[4096];int n;
                while((n=in.read(buffer))!=-1){if(out.size()+n<=1024*1024)out.write(buffer,0,n);else overflow[0]=true;}
            }catch(IOException ignored){readFailed[0]=true;}
        },"S-Tool-firewall-output");reader.setDaemon(true);reader.start();
        try{
            if(!process.waitFor(seconds,TimeUnit.SECONDS)){process.destroyForcibly();throw new IOException("Root command timed out");}
            reader.join(1000);
            if(reader.isAlive()||overflow[0]||readFailed[0])throw new IOException("incomplete rule listing");
            String result=new String(out.toByteArray(),StandardCharsets.UTF_8).trim();
            if(process.exitValue()!=0)throw new IOException("Root/firewall error "+process.exitValue()+": "+result.substring(0,Math.min(result.length(),300)));
            return result;
        }finally{if(process.isAlive())process.destroyForcibly();}
    }
    static FirewallPolicy.Snapshot refresh(Context c)throws Exception{
        LOCK.lock();
        try{
            FirewallPolicy.Snapshot state=FirewallPolicy.read(BACKEND);
            // Discard stale managed entries on uninstall / UID reassignment, never
            // blindly apply stored UIDs after reboot. Rules are the source of truth.
            for(Map.Entry<String,?> e:prefs(c).getAll().entrySet()){
                if(!(e.getValue() instanceof String))continue;
                int uid;try{uid=Integer.parseInt(e.getKey());}catch(Exception ignored){continue;}
                if(!FirewallPolicy.safeUid(uid))continue;
                String pkg=(String)e.getValue();
                boolean valid=false;
                try{ApplicationInfo a=c.getPackageManager().getApplicationInfo(pkg,0);valid=a.uid==uid&&eligible(c,a);}catch(Exception ignored){}
                if(state.any(uid)&&!valid)state=FirewallPolicy.change(BACKEND,uid,false);
                if(!state.any(uid))prefs(c).edit().remove(e.getKey()).commit();
            }
            return state;
        }finally{LOCK.unlock();}
    }
    static FirewallPolicy.Snapshot set(Context c,String pkg,int uid,boolean block)throws Exception{
        LOCK.lock();
        try{
            if(block){
                ApplicationInfo a=c.getPackageManager().getApplicationInfo(pkg,0);
                if(a.uid!=uid||!eligible(c,a))throw new IOException("应用 UID 已变化或属于受保护应用");
                if(!prefs(c).edit().putString(String.valueOf(uid),pkg).commit())throw new IOException("无法保存规则归属");
            }
            FirewallPolicy.Snapshot state=FirewallPolicy.change(BACKEND,uid,block);
            if(!block)prefs(c).edit().remove(String.valueOf(uid)).commit();
            return state;
        }finally{LOCK.unlock();}
    }
    static FirewallPolicy.Snapshot clear(Context c)throws Exception{
        LOCK.lock();
        try{FirewallPolicy.clear(BACKEND);FirewallPolicy.Snapshot s=FirewallPolicy.read(BACKEND);prefs(c).edit().clear().commit();return s;}
        finally{LOCK.unlock();}
    }
    static boolean owned(Context c,int uid,String pkg){return FirewallPolicy.safeUid(uid)&&pkg!=null&&pkg.equals(prefs(c).getString(String.valueOf(uid),null));}
    static void onRemoved(Context c,int uid,String pkg){
        if(!owned(c,uid,pkg)||!LOCK.tryLock())return;
        try{
            if(!owned(c,uid,pkg))return;
            // One bounded shell process in the broadcast window. A later UI
            // refresh revalidates both tables; retain ownership if cleanup fails.
            String rule=FirewallPolicy.rule(uid);
            root("for b in /system/bin/iptables /system/bin/ip6tables; do n=0; while \"$b\" -w 1 -t filter -C OUTPUT "+rule+" 2>/dev/null; do [ \"$n\" -lt 64 ] || exit 1; \"$b\" -w 1 -t filter -D OUTPUT "+rule+" || exit 1; n=$((n+1)); done; done",6);
        }catch(Exception ignored){}finally{LOCK.unlock();}
    }
}
