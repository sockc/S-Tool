package com.sockc.unicomhook;

import java.util.*;

/** Immutable one-shot plan. No polling, no background service, no automatic retries. */
final class QuickFreezePolicy {
    static final int MAX_TARGETS=LockFreezePolicy.MAX_APPS*2;
    static final long BUDGET_MS=90000;
    private QuickFreezePolicy(){}
    static final class Entry {
        final String pkg,identity;
        final LockFreezePolicy.Rule lock,exit;
        Entry(String pkg,LockFreezePolicy.Rule lock,LockFreezePolicy.Rule exit){
            this(pkg,lock!=null?lock.identity:exit!=null?exit.identity:null,lock,exit);
            if(lock==null&&exit==null)throw new IllegalArgumentException("missing configured rule");
        }
        Entry(String pkg,String identity,LockFreezePolicy.Rule lock,LockFreezePolicy.Rule exit){
            if(!AppConfigPolicy.validPackage(pkg)||"com.sockc.unicomhook".equals(pkg)
                    ||identity==null||!identity.matches("[0-9]+:[1-9][0-9]*")
                    ||lock!=null&&!identity.equals(lock.identity)||exit!=null&&!identity.equals(exit.identity))
                throw new IllegalArgumentException("invalid target identity");
            this.pkg=pkg;this.identity=identity;this.lock=lock;this.exit=exit;
        }
        boolean strict(){return lock!=null&&lock.strict;}
        boolean matches(LockFreezePolicy.Rule currentLock,LockFreezePolicy.Rule currentExit){
            return Objects.equals(lock,currentLock)&&Objects.equals(exit,currentExit);
        }
        boolean matches(String currentIdentity,LockFreezePolicy.Rule currentLock,LockFreezePolicy.Rule currentExit){
            return identity.equals(currentIdentity)&&matches(currentLock,currentExit);
        }
    }
    static List<Entry> explicitPlan(Collection<Entry> selected){
        if(selected==null||selected.size()>MAX_TARGETS)throw new IllegalArgumentException("too many targets");
        Map<String,Entry> unique=new LinkedHashMap<>();
        for(Entry entry:selected){
            if(entry==null||unique.putIfAbsent(entry.pkg,entry)!=null)throw new IllegalArgumentException("duplicate or missing target");
        }
        return Collections.unmodifiableList(new ArrayList<>(unique.values()));
    }
    static List<Entry> plan(Map<String,LockFreezePolicy.Rule> locks,Map<String,LockFreezePolicy.Rule> exits){
        if(locks.size()>LockFreezePolicy.MAX_APPS||exits.size()>LockFreezePolicy.MAX_APPS)
            throw new IllegalArgumentException("too many rules");
        Set<String> keys=new TreeSet<>(locks.keySet());keys.addAll(exits.keySet());
        List<Entry> result=new ArrayList<>();
        for(String pkg:keys){
            LockFreezePolicy.Rule lock=locks.get(pkg),exit=exits.get(pkg);
            if("com.sockc.unicomhook".equals(pkg)||lock!=null&&exit!=null&&!lock.identity.equals(exit.identity))continue;
            result.add(new Entry(pkg,lock,exit));
        }
        return Collections.unmodifiableList(result);
    }
    static boolean allowed(long start,long now,boolean visible,boolean interactive,boolean locked,boolean quiet){
        return visible&&interactive&&!locked&&quiet&&start>=0&&now>=start&&now-start<BUDGET_MS;
    }
}
