package com.sockc.unicomhook;

import java.util.*;

/** Only observed foreground-to-invisible transitions arm an exit freeze.
 * Session-local state, fail closed on uncertainty; monotonic deadlines. */
final class ExitFreezePolicy {
    static final int DEFAULT_SECONDS=30;
    static final long POLL_MS=10000,MAX_GAP_MS=35000;
    private ExitFreezePolicy(){}
    static final class Tracker {
        private final Set<String> visible=new HashSet<>();
        private long deadline,generation;
        private boolean seen,claimed;
        synchronized void resumed(String activity){
            generation++;deadline=0;claimed=false;
            if(activity==null||activity.isEmpty()){reset();return;}
            seen=true;visible.add(activity);
        }
        synchronized boolean stopped(String activity,long now,int seconds){
            if(!seen||activity==null||!visible.remove(activity))return false;
            if(visible.isEmpty()&&LockFreezePolicy.validDelay(seconds)){
                generation++;deadline=now+seconds*1000L;claimed=false;return true;
            }
            return false;
        }
        synchronized long claim(long now){
            if(deadline<=0||now<deadline||!visible.isEmpty()||claimed)return -1;
            claimed=true;return generation;
        }
        synchronized boolean current(long token){
            return token==generation&&claimed&&deadline>0&&visible.isEmpty();
        }
        synchronized void reset(){
            generation++;deadline=0;seen=false;claimed=false;visible.clear();
        }
    }
}
