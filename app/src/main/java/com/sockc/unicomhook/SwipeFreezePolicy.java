package com.sockc.unicomhook;

import java.util.*;

/** Bounded single-card removal proof; unknown or ambiguous task snapshots fail closed. */
final class SwipeFreezePolicy {
    static final int MAX_TASKS=100,MAX_PENDING=8;
    static final long MAX_AGE_MS=30000;
    private SwipeFreezePolicy(){}
    static final class Task {
        final int id,user;final String pkg;
        Task(int id,int user,String pkg){
            if(id<0||user<0||!AppConfigPolicy.validPackage(pkg))throw new IllegalArgumentException("task");
            this.id=id;this.user=user;this.pkg=pkg;
        }
    }
    static String removed(int id,int user,List<Task> before,List<Task> after){
        if(before==null||after==null||before.size()>MAX_TASKS||after.size()>MAX_TASKS)return null;
        Set<Integer> seen=new HashSet<>();Task target=null;
        for(Task t:before){
            if(t==null||!seen.add(t.id))return null;
            if(t.id==id)target=t;
        }
        if(target==null||target.user!=user)return null;
        seen.clear();
        for(Task t:after){
            if(t==null||!seen.add(t.id)||t.id==id)return null;
            if(t.user==user&&target.pkg.equals(t.pkg))return null;
        }
        return target.pkg;
    }
    static boolean fresh(long event,long now){return event>0&&now>=event&&now-event<MAX_AGE_MS;}
    static boolean sessionMatches(String issued,String current,long issuedRevision,long currentRevision){
        return issued!=null&&issued.length()==36&&issued.equals(current)
                &&issuedRevision>=0&&issuedRevision==currentRevision;
    }
    static boolean coherent(long event,long now,long wall,long wallNow){
        return fresh(event,now)&&fresh(wall,wallNow)
                &&Math.abs((now-event)-(wallNow-wall))<=2000;
    }
    static boolean eligible(boolean enabled,boolean active,boolean sameUser,boolean configured,boolean quiet,
                            boolean interactive,boolean unlocked,boolean noResume){
        return enabled&&active&&sameUser&&configured&&quiet&&interactive&&unlocked&&noResume;
    }
}
