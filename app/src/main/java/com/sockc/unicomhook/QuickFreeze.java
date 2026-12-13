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
        try{plan=QuickFreezePolicy.explicitPlan(plan);}catch(IllegalArgumentException e){r.error="冻结名单无效";return r;}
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
                    if(!matches(e,t,locks,exits)){r.skipped++;continue;}
                    record(r,t,RootFreeze.stopWhenAllowed(c,t,e.strict(),()->allowed.getAsBoolean()&&matches(e,t,locks,exits)));
                }catch(RootCommandRunner.Failure failure){r.failed++;r.error=FreezeRootStatus.describe();break;}
                catch(Exception failure){r.failed++;}
            }
        }finally{RUNNING.set(false);}
        return r;
    }
    static QuickFreezePolicy.Entry explicit(RootFreeze.Target t,LockFreezePolicy.Rule lock,LockFreezePolicy.Rule exit){
        return new QuickFreezePolicy.Entry(t.pkg,t.uid+":"+t.installedAt,lock,exit);
    }
    static Result single(Context c,RootFreeze.Target t,LockFreezePolicy.Rule lock,LockFreezePolicy.Rule exit,BooleanSupplier visible){
        return all(c,QuickFreezePolicy.explicitPlan(Collections.singletonList(explicit(t,lock,exit))),visible);
    }
    private static boolean matches(QuickFreezePolicy.Entry e,RootFreeze.Target t,LockFreezeStore locks,ExitFreezeStore exits){
        return t!=null&&e.matches(t.uid+":"+t.installedAt,locks.rule(t),exits.rule(t));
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
