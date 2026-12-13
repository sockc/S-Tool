package com.sockc.unicomhook;

import android.app.*;
import android.content.*;
import android.media.AudioManager;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;

/** Explicitly enabled, user-visible service with opt-in boot recovery. */
public final class LockFreezeService extends Service {
    static final String CHANNEL="s_tool_lock_freeze", STOP="com.sockc.unicomhook.LOCK_FREEZE_STOP",
            BOOT="com.sockc.unicomhook.LOCK_FREEZE_BOOT";
    private static final String ALARM="com.sockc.unicomhook.LOCK_FREEZE_DUE";
    private static final int NOTICE=18201;
    static volatile boolean running;
    private static volatile LockFreezeService instance;
    private final String swipeSession=java.util.UUID.randomUUID().toString();
    private final Set<String> swipePending=new HashSet<>();
    private final Map<String,Long> swipeRecent=new HashMap<>();
    static volatile String status="未启用",lastResult="暂无执行记录";
    private final LockFreezePolicy.Cycle cycle=new LockFreezePolicy.Cycle();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    private LockFreezeStore store;
    private FreezeRunStore runStore;
    private ExitFreezeMonitor exit;
    static final String REFRESH_EXIT="com.sockc.unicomhook.REFRESH_EXIT";
    private PowerManager power;
    private KeyguardManager keyguard;
    private AudioManager audio;
    private AlarmManager alarms;
    private PendingIntent alarm;
    private Runnable timer;
    private boolean registered;
    private long screenOffAt;
    private volatile long lockModeRevision,appliedModeRevision;
    private final SortedMap<Integer,Map<String,LockFreezePolicy.Rule>> groups=new TreeMap<>();
    private Map<String,LockFreezePolicy.Rule> currentGroup=Collections.emptyMap();
    private volatile boolean active;
    private WakeFreezePolicy.Budget recheckBudget;
    private boolean recheckGroup;
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent intent){
            String action=intent.getAction();
            if(Intent.ACTION_SCREEN_OFF.equals(action)){if(active){
                if(runStore.mode(FreezeModePolicy.EXIT))exit.pause();
                if(runStore.mode(FreezeModePolicy.LOCK))arm();
            }}
            else if(Intent.ACTION_SCREEN_ON.equals(action)){cancel();if(active){
                if(runStore.mode(FreezeModePolicy.LOCK))update("亮屏，等待下次锁屏");
                if(runStore.mode(FreezeModePolicy.EXIT))exit.refresh();
            }}
            else if(Intent.ACTION_USER_PRESENT.equals(action)){if(active&&runStore.mode(FreezeModePolicy.EXIT))exit.refresh();}
            else if(ALARM.equals(action))fire(intent.getLongExtra("cycle",-1));
        }
    };
    @Override public void onCreate(){
        super.onCreate();
        store=new LockFreezeStore(this);runStore=new FreezeRunStore(this);exit=new ExitFreezeMonitor(this,main,work,this::haltRoot);power=getSystemService(PowerManager.class);
        keyguard=getSystemService(KeyguardManager.class);audio=getSystemService(AudioManager.class);
        alarms=getSystemService(AlarmManager.class);
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL,"锁屏冻结",NotificationManager.IMPORTANCE_LOW));
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null||STOP.equals(intent.getAction())){runStore.stopped("已手动停止");active=false;cancel();if(exit!=null)exit.close();stopSelf();return START_NOT_STICKY;}
        if(active){if(REFRESH_EXIT.equals(intent.getAction()))refreshModes();return START_NOT_STICKY;}
        if(running){stopSelf();return START_NOT_STICKY;}
        if(REFRESH_EXIT.equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        final boolean restored=BOOT.equals(intent.getAction());
        try{
            startForeground(NOTICE,notification("等待下次锁屏"));
            if(restored&&!runStore.canRestore()){runStore.note("开机恢复已取消");stopSelf();return START_NOT_STICKY;}
            if(!runStore.usable()){runStore.stopped("没有可执行的自动冻结策略");stopSelf();return START_NOT_STICKY;}
            if(!FreezeRunStore.notifications(this)){runStore.stopped("通知已关闭，无法启动");stopSelf();return START_NOT_STICKY;}
            IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_SCREEN_OFF);f.addAction(Intent.ACTION_USER_PRESENT);f.addAction(ALARM);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(receiver,f);
            registered=true;
            if(!runStore.started(restored?"开机已恢复，等待首次冻结核验":"服务已开启"))throw new IllegalStateException("运行设置保存失败");
            active=true;instance=this;running=true;appliedModeRevision=runStore.modeRevision();refreshModes();
        }catch(Exception e){active=false;running=false;status="服务启动失败";runStore.stopped(status);stopSelf();}
        return START_NOT_STICKY;
    }
    private void refreshModes(){
        if(!active)return;
        if(!runStore.requested()||!runStore.usable()){
            active=false;cancel();exit.close();runStore.stopped("自动冻结已停止：无启用的有效触发方式");stopSelf();return;
        }
        long revision=runStore.modeRevision();
        if(revision!=appliedModeRevision||!runStore.mode(FreezeModePolicy.LOCK))cancel();
        appliedModeRevision=revision;
        if(runStore.mode(FreezeModePolicy.EXIT))exit.start();else exit.close();
        update(FreezeModePolicy.label(runStore.modes())+" · 等待事件");
    }
    static String swipeSession(){
        LockFreezeService service=instance;
        return service!=null&&service.active&&service.runStore.requested()
                &&service.runStore.mode(FreezeModePolicy.SWIPE)?service.swipeSession:null;
    }
    static boolean enqueueSwipe(String source,String pkg,int task,long event,long wall,String session,long revision){
        LockFreezeService service=instance;
        return service!=null&&SwipeFreezePolicy.sessionMatches(session,service.swipeSession,revision,service.runStore.modeRevision())
                &&service.acceptSwipe(source,pkg,task,event,wall,revision);
    }
    private boolean acceptSwipe(String source,String pkg,int task,long event,long wall,long revision){
        if(!active||!runStore.requested()||!SwipeFreezeBridge.enabled(this))return false;
        LockFreezePolicy.Rule lock=store.rules().get(pkg),leave=new ExitFreezeStore(this).rules().get(pkg);
        if(lock==null&&leave==null||lock!=null&&leave!=null&&!lock.identity.equals(leave.identity))return false;
        if(runStore.modeRevision()!=revision)return false;
        final String key=source+":"+task;
        synchronized(swipePending){
            long now=SystemClock.elapsedRealtime();
            swipeRecent.entrySet().removeIf(e->!SwipeFreezePolicy.fresh(e.getValue(),now));
            if(swipePending.size()>=SwipeFreezePolicy.MAX_PENDING||swipePending.contains(key)||swipeRecent.containsKey(key)||swipeRecent.size()>=64)return false;
            swipePending.add(key);swipeRecent.put(key,event);
        }
        try{work.execute(()->{
            boolean completed=false,failed=false;
            try{
                RootFreeze.Target target=RootFreeze.resolve(this,pkg);
                if(target==null)return;
                QuickFreezePolicy.Entry entry=QuickFreeze.explicit(target,lock,leave);
                ExitFreezeStore exits=new ExitFreezeStore(this);
                java.util.function.BooleanSupplier guard=()->runStore.modeRevision()==revision&&SwipeFreezePolicy.coherent(event,SystemClock.elapsedRealtime(),wall,System.currentTimeMillis())
                        &&SwipeFreezePolicy.eligible(SwipeFreezeBridge.enabled(this),active&&runStore.requested(),
                        target.user==android.os.Process.myUid()/100000,
                        entry.matches(target.uid+":"+target.installedAt,store.rule(target),exits.rule(target)),
                        quiet(),interactive(),!locked(),SwipeReopenGuard.noResume(this,pkg,wall))
                        &&FreezeRunStore.notifications(this);
                if(!guard.getAsBoolean())return;
                FreezePolicy.State result=RootFreeze.stopWhenAllowed(this,target,entry.strict(),guard);
                completed=result==FreezePolicy.State.STOPPED;
                lastResult="划卡："+target.label+" · "+(result==FreezePolicy.State.STOPPED?"已核验停止":"未执行或状态未确认");
                main.post(()->{if(active)update(lastResult);});
            }catch(RootCommandRunner.Failure e){failed=true;if(active)haltRoot();}
            catch(Exception e){failed=true;}
            finally{
                FreezeRuntimeStats.hit(failed?FreezeRuntimeStats.Event.SWIPE_FAILED:completed?FreezeRuntimeStats.Event.SWIPE_VERIFIED:FreezeRuntimeStats.Event.SWIPE_SKIPPED);
                synchronized(swipePending){swipePending.remove(key);}
            }
        });FreezeRuntimeStats.hit(FreezeRuntimeStats.Event.SWIPE_QUEUED);return true;}
        catch(RejectedExecutionException e){synchronized(swipePending){swipePending.remove(key);}return false;}
    }
    private Notification notification(String message){
        Intent open=new Intent(this,FreezeActivity.class);
        PendingIntent page=PendingIntent.getActivity(this,18202,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Intent stop=new Intent(this,LockFreezeService.class).setAction(STOP);
        PendingIntent end=PendingIntent.getService(this,18203,stop,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setContentTitle("S-Tool 智能冻结").setContentText(message).setContentIntent(page)
                .setOngoing(true).setOnlyAlertOnce(true).addAction(new Notification.Action.Builder(null,"停止",end).build()).build();
    }
    private void update(String message){
        status=message;
        if(active)getSystemService(NotificationManager.class).notify(NOTICE,notification(message));
    }
    private void clearTimers(){
        if(timer!=null){main.removeCallbacks(timer);timer=null;}
        if(alarm!=null){if(alarms!=null)alarms.cancel(alarm);alarm.cancel();alarm=null;}
    }
    private void cancel(){cycle.cancel();clearTimers();groups.clear();currentGroup=Collections.emptyMap();recheckBudget=null;recheckGroup=false;}
    private void arm(){
        cancel();
        if(!runStore.mode(FreezeModePolicy.LOCK))return;
        lockModeRevision=runStore.modeRevision();
        if(power==null||power.isInteractive()||store.snapshot().isEmpty()){update("未选择应用或屏幕仍亮");return;}
        screenOffAt=SystemClock.elapsedRealtime();
        recheckBudget=store.recheck()?new WakeFreezePolicy.Budget():null;
        try{groups.putAll(LockFreezePolicy.groups(store.rules(),store.delay()));}
        catch(Exception e){update("配置异常，本次跳过");return;}
        nextGroup();
    }
    private void nextGroup(){
        if(!active||interactive()||!lockModeCurrent())return;
        final int delay;final long base;
        if(!groups.isEmpty()){
            delay=groups.firstKey();currentGroup=groups.remove(delay);base=screenOffAt;recheckGroup=false;
        }else{
            if(recheckBudget==null||!store.recheck())return;
            currentGroup=recheckBudget.take();recheckBudget=null;
            if(currentGroup.isEmpty())return;
            delay=WakeFreezePolicy.DELAY_SECONDS;base=SystemClock.elapsedRealtime();recheckGroup=true;
        }
        long token=cycle.arm(base,delay);
        timer=()->fire(token);
        main.postDelayed(timer,Math.max(0,cycle.deadline()-SystemClock.elapsedRealtime()));
        if(alarms!=null){
            Intent i=new Intent(ALARM).setPackage(getPackageName()).putExtra("cycle",token);
            alarm=PendingIntent.getBroadcast(this,18204,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            try{alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,cycle.deadline(),alarm);FreezeRuntimeStats.hit(FreezeRuntimeStats.Event.LOCK_ALARM_SET);}
            catch(Exception ignored){/* Handler is best effort; never repeatedly wake the phone. */}
        }
        update(recheckGroup?"严格冻结 · "+delay+" 秒后复查一次":"锁屏后至少 "+delay+" 秒检查");
    }
    private boolean interactive(){return power==null||power.isInteractive();}
    private boolean locked(){return keyguard!=null&&keyguard.isKeyguardLocked();}
    private boolean quiet(){
        return FreezeProtection.quiet(this);
    }
    private boolean lockModeCurrent(){return runStore.mode(FreezeModePolicy.LOCK)&&runStore.modeRevision()==lockModeRevision;}
    private boolean allowed(long token){
        return active&&lockModeCurrent()&&runStore.requested()&&cycle.current(token)&&!interactive()&&locked()&&quiet()&&FreezeRunStore.notifications(this);
    }
    private void fire(long token){
        if(!active||!lockModeCurrent()||!cycle.pendingDue(token,SystemClock.elapsedRealtime()))return;
        if(!FreezeRunStore.notifications(this)||!runStore.requested()){
            active=false;cancel();if(exit!=null)exit.close();runStore.stopped("运行授权或通知已关闭");stopSelf();return;
        }
        if(!cycle.claim(token,SystemClock.elapsedRealtime(),interactive(),locked())){
            cancel();update("屏幕未锁定，本轮已取消");return;
        }
        clearTimers();
        if(!quiet()){lastResult="播放或通话保护，本组跳过";update(lastResult);nextGroup();return;}
        final boolean recheck=recheckGroup;
        if(recheck&&!store.recheck()){update("再次冻结保护已关闭");return;}
        Map<String,LockFreezePolicy.Rule> selected=currentGroup;
        WakeFreezePolicy.Budget budget=recheckBudget;
        if(selected.size()>LockFreezePolicy.MAX_APPS){update("配置异常，本次跳过");return;}
        update(recheck?"正在复查严格冻结应用":"正在核验已选应用");
        work.execute(()->runCycle(token,selected,recheck,budget));
    }
    private void haltRoot(){
        active=false;lastResult="Root 命令失败，自动冻结已停止；请重新授权后开启";
        runStore.stopped(lastResult);
        main.post(()->{cancel();if(exit!=null)exit.close();stopSelf();});
    }
    private void runCycle(long token,Map<String,LockFreezePolicy.Rule> selected,boolean recheck,WakeFreezePolicy.Budget budget){
        int stopped=0,skipped=0,failed=0;
        long end=SystemClock.elapsedRealtime()+90000;
        PowerManager.WakeLock wake=null;long wakeStart=0;
        try{
            if(!allowed(token))return;
            wake=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"S-Tool:LockFreeze");
            wake.acquire(90000);wakeStart=SystemClock.elapsedRealtime();FreezeRuntimeStats.hit(FreezeRuntimeStats.Event.LOCK_WAKE_ACQUIRE);
            for(Map.Entry<String,LockFreezePolicy.Rule> row:selected.entrySet()){
                if(!allowed(token)||SystemClock.elapsedRealtime()>=end)break;
                try{
                    RootFreeze.Target t=RootFreeze.resolve(this,row.getKey());
                    if(t==null||!store.matches(t,row.getValue())){skipped++;continue;}
                    java.util.function.BooleanSupplier guard=()->allowed(token)
                            &&SystemClock.elapsedRealtime()<end&&store.matches(t,row.getValue())
                            &&(!recheck||store.recheck());
                    FreezePolicy.State state=recheck?RootFreeze.recheck(this,t,guard):
                            RootFreeze.stopWhenLocked(this,t,row.getValue().strict,guard);
                    if(state==FreezePolicy.State.STOPPED)stopped++;else skipped++;
                    if(!recheck&&budget!=null&&guard.getAsBoolean())budget.remember(row.getKey(),row.getValue(),state);
                }catch(RootCommandRunner.Failure e){failed++;haltRoot();break;}
                catch(Exception e){failed++;} // no mutation retry in the same cycle
            }
        }finally{
            if(wake!=null&&wake.isHeld())wake.release();
            if(wakeStart>0)FreezeRuntimeStats.add(FreezeRuntimeStats.Event.LOCK_WAKE_MS,Math.min(90000,Math.max(0,SystemClock.elapsedRealtime()-wakeStart)));
            final String result=(recheck?"复查：":"")+"已停止/原已停止 "+stopped+" · 跳过 "+skipped+" · 失败 "+failed+" · 未执行 "+Math.max(0,selected.size()-stopped-skipped-failed);
            if(active&&lockModeCurrent()&&cycle.current(token))lastResult=result;
            main.post(()->{if(active&&lockModeCurrent()&&cycle.current(token)){update(result);nextGroup();}});
        }
    }
    @Override public void onDestroy(){
        active=false;if(instance==this)instance=null;running=false;status="未启用";cancel();if(exit!=null)exit.close();
        if(registered)unregisterReceiver(receiver);
        work.shutdown();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}
}
