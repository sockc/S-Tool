package com.sockc.unicomhook;

import android.app.AppOpsManager;
import android.app.KeyguardManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageEventsQuery;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.media.AudioManager;
import android.os.*;
import java.util.*;
import java.util.concurrent.ExecutorService;

/** No usage history is persisted. Poll only with opt-in rules during unlocked screen use. */
final class ExitFreezeMonitor {
    private final Context context;
    private final Handler main;
    private final ExecutorService work;
    private final Runnable rootFailure;
    private final ExitFreezeStore store;
    private final FreezeRunStore runStore;
    private final PowerManager power;
    private final KeyguardManager keyguard;
    private final AudioManager audio;
    private final UsageStatsManager usage;
    private volatile Session session;
    private boolean enabled;
    private Runnable pending;
    static volatile String status="未运行";
    private static final class Session {
        final Map<String,LockFreezePolicy.Rule> rules;
        final Map<String,ExitFreezePolicy.Tracker> trackers=new HashMap<>();
        final Map<String,Long> lastStop=new HashMap<>();
        long wall,elapsed;
        final long modeRevision;
        Session(Map<String,LockFreezePolicy.Rule> rules,long modeRevision){
            this.modeRevision=modeRevision;
            this.rules=rules;wall=System.currentTimeMillis();elapsed=SystemClock.elapsedRealtime();
            for(String pkg:rules.keySet())trackers.put(pkg,new ExitFreezePolicy.Tracker());
        }
    }
    ExitFreezeMonitor(Context c,Handler main,ExecutorService work,Runnable rootFailure){
        context=c;this.main=main;this.work=work;this.rootFailure=rootFailure;store=new ExitFreezeStore(c);runStore=new FreezeRunStore(c);
        power=c.getSystemService(PowerManager.class);keyguard=c.getSystemService(KeyguardManager.class);
        audio=c.getSystemService(AudioManager.class);usage=c.getSystemService(UsageStatsManager.class);
    }
    static boolean permitted(Context c){
        if(Build.VERSION.SDK_INT<29)return false;
        try{
            AppOpsManager ops=c.getSystemService(AppOpsManager.class);
            return ops!=null&&ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;
        }catch(Exception e){return false;}
    }
    private boolean unlocked(){return power!=null&&power.isInteractive()&&keyguard!=null&&!keyguard.isKeyguardLocked();}
    private boolean quiet(){return FreezeProtection.quiet(context);}
    void start(){enabled=true;refresh();}
    void pause(){session=null;if(pending!=null){main.removeCallbacks(pending);pending=null;}status="等待亮屏解锁";}
    void close(){enabled=false;pause();status="未运行";}
    void refresh(){
        pause();
        if(!enabled||!runStore.requested())return;
        if(!runStore.mode(FreezeModePolicy.EXIT)){status="已关闭退出前台检测";return;}
        if(!permitted(context)){status="使用情况访问未授权";return;}
        Map<String,LockFreezePolicy.Rule> rules=store.rules();
        if(rules.isEmpty()||rules.size()>LockFreezePolicy.MAX_APPS){status="未选择退出冻结应用";return;}
        if(!unlocked())return;
        Session next=new Session(rules,runStore.modeRevision());session=next;schedule(next,0);
    }
    private boolean modeCurrent(Session s){return runStore.mode(FreezeModePolicy.EXIT)&&runStore.modeRevision()==s.modeRevision;}
    private void schedule(Session s,long delay){
        if(session!=s||!modeCurrent(s))return;
        pending=()->{
            pending=null;
            if(session!=s)return;
            try{work.execute(()->{
                try{tick(s);}catch(Exception e){reset(s,"事件读取失败，跳过");}
                finally{main.post(()->{if(session==s)schedule(s,ExitFreezePolicy.POLL_MS);});}
            });}catch(RuntimeException e){pause();}
        };
        main.postDelayed(pending,delay);
    }
    private void reset(Session s,String why){
        for(ExitFreezePolicy.Tracker t:s.trackers.values())t.reset();
        s.lastStop.clear();s.wall=System.currentTimeMillis();s.elapsed=SystemClock.elapsedRealtime();status=why;
    }
    private UsageEvents query(long begin,long end,String[] packages,boolean resumeOnly){
        if(usage==null||packages.length==0||begin>=end)return null;
        if(Build.VERSION.SDK_INT>=35){
            UsageEventsQuery.Builder builder=new UsageEventsQuery.Builder(begin,end).setPackageNames(packages);
            if(resumeOnly)builder.setEventTypes(UsageEvents.Event.ACTIVITY_RESUMED);
            else builder.setEventTypes(UsageEvents.Event.ACTIVITY_RESUMED,UsageEvents.Event.ACTIVITY_STOPPED);
            return usage.queryEvents(builder.build());
        }
        return usage.queryEvents(begin,end);
    }
    private void tick(Session s)throws Exception{
        if(session!=s)return;
        if(!runStore.requested()||!modeCurrent(s)){main.post(()->{if(session==s)pause();});return;}
        if(!FreezeRunStore.notifications(context)){main.post(()->{if(session==s){pause();status="通知已关闭，暂停退出冻结";}});return;}
        if(!permitted(context)){main.post(()->{if(session==s){pause();status="使用情况访问已撤销";}});return;}
        if(!store.rules().equals(s.rules)){main.post(()->{if(session==s)refresh();});return;}
        if(!unlocked()){main.post(()->{if(session==s)pause();});return;}
        long now=System.currentTimeMillis(),elapsed=SystemClock.elapsedRealtime();
        if(elapsed-s.elapsed>ExitFreezePolicy.MAX_GAP_MS||now<s.wall||Math.abs((now-s.wall)-(elapsed-s.elapsed))>2000){
            reset(s,"观察间隔或系统时间变化，重新确认");return;
        }
        if(usage==null){reset(s,"系统事件不可用");return;}
        FreezeRuntimeStats.hit(FreezeRuntimeStats.Event.EXIT_POLL);
        UsageEvents events=query(s.wall,now,s.rules.keySet().toArray(new String[0]),false);
        if(events==null){reset(s,"系统事件不可用");return;}
        UsageEvents.Event event=new UsageEvents.Event();int count=0;
        while(events.hasNextEvent()){
            if(++count>4096){reset(s,"事件过多，本次跳过");return;}
            if(!events.getNextEvent(event)){reset(s,"事件读取不完整");return;}
            ExitFreezePolicy.Tracker t=s.trackers.get(event.getPackageName());
            if(t==null)continue;
            if(event.getEventType()==UsageEvents.Event.ACTIVITY_RESUMED){
                t.resumed(event.getClassName());s.lastStop.remove(event.getPackageName());
            }else if(event.getEventType()==UsageEvents.Event.ACTIVITY_STOPPED){
                if(t.stopped(event.getClassName(),elapsed,s.rules.get(event.getPackageName()).delay))
                    s.lastStop.put(event.getPackageName(),event.getTimeStamp());
            }
        }
        s.wall=now;s.elapsed=elapsed;
        status="亮屏检测中（每 10 秒）";
        for(Map.Entry<String,ExitFreezePolicy.Tracker> entry:s.trackers.entrySet()){
            if(session!=s||!unlocked()||!quiet())return;
            long token=entry.getValue().claim(elapsed);
            if(token<0)continue;
            String pkg=entry.getKey();Long stoppedAt=s.lastStop.get(pkg);
            if(stoppedAt==null)continue;
            RootFreeze.Target target=RootFreeze.resolve(context,pkg);
            LockFreezePolicy.Rule rule=s.rules.get(pkg);
            if(target==null||!store.matches(target,rule))continue;
            try{
                FreezePolicy.State result=RootFreeze.stopWhenAllowed(context,target,false,()->session==s
                        &&modeCurrent(s)&&runStore.requested()&&unlocked()&&quiet()&&FreezeRunStore.notifications(context)&&permitted(context)&&store.matches(target,rule)
                        &&entry.getValue().current(token)&&noNewResume(pkg,stoppedAt));
                if(result==FreezePolicy.State.STOPPED)status="退出冻结已核验："+target.label;
            }catch(RootCommandRunner.Failure e){status="Root 命令失败，停止自动冻结";rootFailure.run();return;}
            catch(Exception e){status="退出冻结核验失败，本次不重试";}
        }
    }
    private boolean noNewResume(String pkg,long stoppedAt){
        try{
            long now=System.currentTimeMillis();
            if(usage==null||now<stoppedAt||now-stoppedAt>360000)return false;
            UsageEvents events=query(stoppedAt,now,new String[]{pkg},true);
            if(events==null)return false;
            UsageEvents.Event e=new UsageEvents.Event();int count=0;
            while(events.hasNextEvent()){
                if(++count>8192||!events.getNextEvent(e))return false;
                if(pkg.equals(e.getPackageName())&&e.getEventType()==UsageEvents.Event.ACTIVITY_RESUMED)return false;
            }
            return true;
        }catch(Exception e){return false;}
    }
}
