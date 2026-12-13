package com.sockc.unicomhook;

import java.util.*;

/** Immutable one-shot plan. No polling, no background service, no automatic retries. */
final class QuickFreezePolicy {
    static final int MAX_TARGETS=LockFreezePolicy.MAX_APPS*2;
    static final long BUDGET_MS=90000;
    private QuickFreezePolicy(){}
    static final class Entry {
        final String pkg;
        final LockFreezePolicy.Rule lock,exit;
        Entry(String pkg,LockFreezePolicy.Rule lock,LockFreezePolicy.Rule exit){
            if(!AppConfigPolicy.validPackage(pkg)||lock==null&&exit==null
                    ||lock!=null&&exit!=null&&!lock.identity.equals(exit.identity))
                throw new IllegalArgumentException("invalid configured target");
            this.pkg=pkg;this.lock=lock;this.exit=exit;
        }
        boolean strict(){return lock!=null&&lock.strict;}
        boolean matches(LockFreezePolicy.Rule currentLock,LockFreezePolicy.Rule currentExit){
            return Objects.equals(lock,currentLock)&&Objects.equals(exit,currentExit);
        }
    }
    static List<Entry> plan(Map<String,LockFreezePolicy.Rule> locks,Map<String,LockFreezePolicy.Rule> exits){
        if(locks.size()>LockFreezePolicy.MAX_APPS||exits.size()>LockFreezePolicy.MAX_APPS)
            throw new IllegalArgumentException("too many rules");
        Set<String> keys=new TreeSet<>(locks.keySet());keys.addAll(exits.keySet());
        List<Entry> result=new ArrayList<>();
        for(String pkg:keys){
            LockFreezePolicy.Rule lock=locks.get(pkg),exit=exits.get(pkg);
            if(lock!=null&&exit!=null&&!lock.identity.equals(exit.identity))continue;
            result.add(new Entry(pkg,lock,exit));
        }
        return Collections.unmodifiableList(result);
    }
    static boolean allowed(long start,long now,boolean visible,boolean interactive,boolean locked,boolean quiet){
        return visible&&interactive&&!locked&&quiet&&start>=0&&now>=start&&now-start<BUDGET_MS;
    }
}
