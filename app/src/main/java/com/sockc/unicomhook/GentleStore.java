package com.sockc.unicomhook;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.IOException;

/** Durable pre-write journal for one user-approved package AppOp. Never enforces on a timer. */
final class GentleStore {
    private static final String PREF="s_tool_gentle_v1";
    private GentleStore(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
    private static String identity(RootFreeze.Target t){return t.uid+":"+t.installedAt;}
    static final class Backup {
        final String identity;final GentlePolicy.Mode original;
        Backup(String identity,GentlePolicy.Mode original){this.identity=identity;this.original=original;}
    }
    private static Backup backup(Context c,String pkg)throws IOException{
        String raw=prefs(c).getString(pkg,null);
        if(raw==null)return null;
        try{
            String[] p=raw.split(";",-1);
            if(p.length!=2||!p[0].matches("[0-9]+:[1-9][0-9]*"))throw new IllegalArgumentException();
            GentlePolicy.Mode mode=GentlePolicy.Mode.valueOf(p[1]);
            if(!GentlePolicy.canApply(mode))throw new IllegalArgumentException();
            return new Backup(p[0],mode);
        }catch(Exception e){throw new IOException("原设置备份异常，不修改系统");}
    }
    static boolean recorded(Context c,RootFreeze.Target t){
        try{Backup b=backup(c,t.pkg);return b!=null&&identity(t).equals(b.identity);}catch(Exception e){return false;}
    }
    private static void verify(Context c,RootFreeze.Target t)throws IOException{
        if(t==null||!t.same(RootFreeze.resolve(c,t.pkg)))throw new IOException("应用身份或保护状态已变化");
    }
    private static GentlePolicy.Mode read(Context c,RootFreeze.Target t)throws Exception{
        verify(c,t);
        if(!GentlePolicy.noUidOverride(FreezeRootStatus.run(GentlePolicy.uidQuery(t.uid,t.user),12)))
            throw new IOException("UID 级 AppOps 有覆盖或输出未知，不修改系统");
        GentlePolicy.Mode mode=GentlePolicy.parse(FreezeRootStatus.run(GentlePolicy.command(t.pkg,t.user,null),12));
        verify(c,t);
        if(mode==GentlePolicy.Mode.UNKNOWN)throw new IOException("系统 AppOps 输出未知或包含 UID 覆盖，不修改");
        return mode;
    }
    private static String label(GentlePolicy.Mode m){
        switch(m){case ALLOW:return "allow";case DEFAULT:return "default";case IGNORE:return "ignore（受限）";case DENY:return "deny（受限）";default:return "未知";}
    }
    static String inspect(Context c,RootFreeze.Target t)throws Exception{
        synchronized(RootFreeze.class){
            GentlePolicy.Mode current=read(c,t);
            Backup b=backup(c,t.pkg);
            if(b==null)return "当前："+label(current)+"\n未由 S-Tool 管理";
            if(!identity(t).equals(b.identity))return "当前："+label(current)+"\n备份属于旧安装，不自动恢复或覆盖";
            return "当前："+label(current)+"\n原设置："+label(b.original)
                    +"\n"+(current==GentlePolicy.Mode.IGNORE?"已核验后台限制":"限制未生效或已被系统更改；不会自动写回");
        }
    }
    static String apply(Context c,RootFreeze.Target t)throws Exception{
        synchronized(RootFreeze.class){
            GentlePolicy.Mode before=read(c,t);
            Backup b=backup(c,t.pkg);
            if(b!=null&&!identity(t).equals(b.identity))throw new IOException("旧安装备份存在，不覆盖");
            if(b!=null){
                if(before==GentlePolicy.Mode.IGNORE)return "已核验后台限制；保留原备份";
                if(before!=b.original)throw new IOException("系统设置已变化，请先检查原备份，不覆盖");
            }else{
                if(!GentlePolicy.canApply(before))return "已存在外部后台限制，不接管或覆盖";
                if(!prefs(c).edit().putString(t.pkg,identity(t)+";"+before.name()).commit())
                    throw new IOException("原设置保存失败，不执行修改");
            }
            // Revalidate the exact state immediately before the only mutation.
            if(read(c,t)!=before)throw new IOException("系统设置已变化，保留备份，不修改");
            if(!FreezeProtection.quiet(c)||!LockFreezePolicy.eligibleUid(FreezeRootStatus.run("/system/bin/am get-uid-state "+t.uid,8),true))
                throw new IOException("应用活动、播放或通话保护，未执行；保留备份");
            verify(c,t);
            FreezeRootStatus.run(GentlePolicy.command(t.pkg,t.user,GentlePolicy.Mode.IGNORE),12);
            return read(c,t)==GentlePolicy.Mode.IGNORE?"乖巧限制已核验；原设置已保存":"限制未确认；保留备份供检查或恢复";
        }
    }
    static String restore(Context c,RootFreeze.Target t)throws Exception{
        synchronized(RootFreeze.class){
            verify(c,t);
            Backup b=backup(c,t.pkg);
            if(b==null)return "没有 S-Tool 修改记录，不改变系统设置";
            if(!identity(t).equals(b.identity))throw new IOException("安装身份已变化，不恢复旧设置");
            GentlePolicy.Mode current=read(c,t);
            if(current!=b.original){
                if(!GentlePolicy.canRestore(b.original,current))throw new IOException("系统设置已被其他工具更改，不覆盖；保留备份");
                if(read(c,t)!=current)throw new IOException("系统设置已变化，不恢复");
                verify(c,t);
                FreezeRootStatus.run(GentlePolicy.command(t.pkg,t.user,b.original),12);
                if(read(c,t)!=b.original)return "恢复未确认；保留备份，请重新检查";
            }
            if(!prefs(c).edit().remove(t.pkg).commit())return "已核验原设置，但备份清理失败";
            return "已恢复并核验原设置";
        }
    }
}
