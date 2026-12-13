package com.sockc.unicomhook;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.PowerManager;
import android.os.SystemClock;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/** One explicit request, bounded runtime, no service or wakelock. RootFreeze serializes mutations. */
final class QuickFreeze {
    private static final AtomicBoolean RUNNING=new AtomicBoolean();
    private QuickFreeze(){}
    static final class Result {
        final Map<String,FreezePolicy.State> observed=new HashMap<>();
        int verified,skipped,failed,unexecuted;
        String error;
        String summary(){return "已核验停止 "+verified+" · 跳过 "+skipped+" · 失败 "+failed+" · 未执行 "+unexecuted;}
    }
    static Result all(Context c,List<QuickFreezePolicy.Entry> plan,BooleanSupplier visible){
        Result r=new Result();r.unexecuted=plan.size();
        if(plan.isEmpty()||plan.size()>QuickFreezePolicy.MAX_TARGETS)return r;
        if(!RUNNING.compareAndSet(false,true)){r.error="已有立即冻结任务";return r;}
        try{
            long start=SystemClock.elapsedRealtime();
            LockFreezeStore locks=new LockFreezeStore(c);ExitFreezeStore exits=new ExitFreezeStore(c);
            BooleanSupplier allowed=()->allowed(c,start,visible);
            for(QuickFreezePolicy.Entry e:plan){
                if(!allowed.getAsBoolean())break;
                r.unexecuted--;
                try{
                    RootFreeze.Target t=RootFreeze.resolve(c,e.pkg);
                    if(t==null||!e.matches(locks.rule(t),exits.rule(t))){r.skipped++;continue;}
                    record(r,t,RootFreeze.stopWhenAllowed(c,t,e.strict(),()->allowed.getAsBoolean()&&e.matches(locks.rule(t),exits.rule(t))));
                }catch(RootCommandRunner.Failure failure){r.failed++;r.error=FreezeRootStatus.describe();break;}
                catch(Exception failure){r.failed++;}
            }
        }finally{RUNNING.set(false);}
        return r;
    }
    static Result single(Context c,RootFreeze.Target t,LockFreezePolicy.Rule lock,LockFreezePolicy.Rule exit,BooleanSupplier visible){
        Result r=new Result();r.unexecuted=1;
        if(!RUNNING.compareAndSet(false,true)){r.error="已有立即冻结任务";return r;}
        try{
            long start=SystemClock.elapsedRealtime();LockFreezeStore locks=new LockFreezeStore(c);ExitFreezeStore exits=new ExitFreezeStore(c);
            BooleanSupplier allowed=()->allowed(c,start,visible)&&Objects.equals(lock,locks.rule(t))&&Objects.equals(exit,exits.rule(t));
            if(!allowed.getAsBoolean())return r;
            r.unexecuted=0;
            try{record(r,t,RootFreeze.stopWhenAllowed(c,t,lock!=null&&lock.strict,allowed));}
            catch(RootCommandRunner.Failure failure){r.failed++;r.error=FreezeRootStatus.describe();}
            catch(Exception failure){r.failed++;}
        }finally{RUNNING.set(false);}
        return r;
    }
    private static void record(Result r,RootFreeze.Target t,FreezePolicy.State state){
        if(state==FreezePolicy.State.STOPPED){r.verified++;r.observed.put(t.pkg,state);}
        else {r.skipped++;if(state!=FreezePolicy.State.UNKNOWN)r.observed.put(t.pkg,state);}
    }
    private static boolean allowed(Context c,long start,BooleanSupplier visible){
        try{
            PowerManager p=c.getSystemService(PowerManager.class);
            KeyguardManager k=c.getSystemService(KeyguardManager.class);
            return p!=null&&k!=null&&QuickFreezePolicy.allowed(start,SystemClock.elapsedRealtime(),
                    visible.getAsBoolean(),p.isInteractive(),k.isKeyguardLocked(),FreezeProtection.quiet(c));
        }catch(Exception e){return false;}
    }
}
