package com.sockc.unicomhook;

import android.app.ActivityManager;
import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import java.util.*;
import java.lang.reflect.Field;

/** Launcher-side bounded snapshots. Never modifies recents or runs Root. */
final class SwipeTaskSnapshot {
    private SwipeTaskSnapshot(){}
    private static final java.util.concurrent.atomic.AtomicLong lastSkip=new java.util.concurrent.atomic.AtomicLong(-30000);
    private static void skip(String reason){
        long now=SystemClock.elapsedRealtime(),old=lastSkip.get();
        if(now-old>=30000&&lastSkip.compareAndSet(old,now))Log.i(SwipeOriginHook.TAG,"single-card skipped: "+reason);
    }
    static final class Pending {
        final Context c;final int task,user;final long elapsed,wall;
        final List<SwipeFreezePolicy.Task> before;
        final String session;final long revision;
        Pending(Context c,int task,int user,List<SwipeFreezePolicy.Task> before,String session,long revision){
            this.session=session;this.revision=revision;
            this.c=c;this.task=task;this.user=user;this.before=before;
            elapsed=SystemClock.elapsedRealtime();wall=System.currentTimeMillis();
        }
    }
    private static Context context()throws Exception{
        Object app=Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
        return app instanceof Application?(Application)app:null;
    }
    private static Bundle query(Context c,String source,Bundle b){
        try{return c.getContentResolver().call(ConfigProvider.CONTENT_URI,SwipeFreezeBridge.METHOD,source,b);}
        catch(Throwable e){return null;}
    }
    static Pending before(String source,int task){
        try{
            Context c=context();
            if(c==null||!source.equals(c.getPackageName()))return null;
            Bundle b=new Bundle();b.putString("op","ready");
            Bundle out=query(c,source,b);
            if(out==null||!out.getBoolean("ready")){skip("service, scope or permission not ready");return null;}
            String session=out.getString("session");long revision=out.getLong("revision",-1);
            if(session==null||session.length()!=36||revision<0){skip("incompatible service ticket");return null;}
            List<SwipeFreezePolicy.Task> list=read(c);
            if(list==null){skip("before snapshot incomplete");return null;}
            int user=android.os.Process.myUid()/100000;
            int matches=0;for(SwipeFreezePolicy.Task t:list)if(t.id==task&&t.user==user)matches++;
            if(matches!=1){skip("task not uniquely identified");return null;}
            return new Pending(c,task,user,list,session,revision);
        }catch(Throwable e){skip("before snapshot unavailable");return null;}
    }
    static void after(String source,Pending p){
        if(p==null)return;
        try{
            String pkg=SwipeFreezePolicy.removed(p.task,p.user,p.before,read(p.c));
            if(pkg==null||!SwipeFreezePolicy.fresh(p.elapsed,SystemClock.elapsedRealtime())){skip("after snapshot ambiguous, remaining card or expired");return;}
            Bundle b=new Bundle();b.putString("op","removed");b.putString("pkg",pkg);b.putInt("task",p.task);
            b.putInt("user",p.user);b.putLong("elapsed",p.elapsed);b.putLong("wall",p.wall);
            b.putString("session",p.session);b.putLong("revision",p.revision);
            Bundle out=query(p.c,source,b);
            if(out!=null&&out.getBoolean("queued"))Log.i(SwipeOriginHook.TAG,"single-card candidate queued taskId="+p.task+" pkg="+pkg);
            else skip("candidate not accepted by service");
        }catch(Throwable ignored){skip("after snapshot unavailable");}
    }
    @SuppressWarnings("deprecation")
    private static List<SwipeFreezePolicy.Task> read(Context c)throws Exception{
        ActivityManager am=c.getSystemService(ActivityManager.class);
        if(am==null)return null;
        List<ActivityManager.RecentTaskInfo> raw=am.getRecentTasks(SwipeFreezePolicy.MAX_TASKS+1,ActivityManager.RECENT_WITH_EXCLUDED);
        if(raw==null||raw.size()>SwipeFreezePolicy.MAX_TASKS)return null;
        List<SwipeFreezePolicy.Task> result=new ArrayList<>();
        for(ActivityManager.RecentTaskInfo t:raw){
            if(t==null||t.baseIntent==null)return null;
            ComponentName base=t.baseIntent.getComponent();
            if(base==null||t.baseActivity==null||!base.getPackageName().equals(t.baseActivity.getPackageName()))return null;
            Field user=t.getClass().getField("userId");
            result.add(new SwipeFreezePolicy.Task(t.persistentId,user.getInt(t),base.getPackageName()));
        }
        return result;
    }
}
