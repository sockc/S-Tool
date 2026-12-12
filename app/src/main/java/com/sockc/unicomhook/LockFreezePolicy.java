package com.sockc.unicomhook;

import java.util.*;

/** One execution per screen-off cycle. Monotonic time; no repeated stopping. */
final class LockFreezePolicy {
    static final int DEFAULT_SECONDS=60,MAX_APPS=20;
    static final int[] DELAYS={15,30,60,120,300};
    private LockFreezePolicy(){}
    static boolean validDelay(int seconds){for(int n:DELAYS)if(n==seconds)return true;return false;}
    static boolean due(long deadline,long now,boolean interactive,boolean locked){
        return deadline>0&&now>=deadline&&!interactive&&locked;
    }
    // AOSP am get-uid-state output: "<number> (<PROCESS_STATE suffix>)".
    // A missing/unknown or active service state is never assumed to be safe.
    static boolean quietUid(String output){
        if(output==null)return false;
        String s=output.trim();
        return s.matches("[0-9]+ \\((CACHED_ACTIVITY|CACHED_ACTIVITY_CLIENT|CACHED_RECENT|CACHED_EMPTY|NONEXISTENT|LAST_ACTIVITY)\\)");
    }
    static final class Cycle {
        private long generation,deadline;
        private boolean consumed;
        synchronized long arm(long now,int seconds){
            if(!validDelay(seconds)||now<0)throw new IllegalArgumentException("invalid delay");
            generation++;deadline=now+seconds*1000L;consumed=false;return generation;
        }
        synchronized void cancel(){generation++;deadline=0;consumed=true;}
        synchronized long deadline(){return deadline;}
        synchronized boolean claim(long token,long now,boolean interactive,boolean locked){
            if(token!=generation||consumed||!due(deadline,now,interactive,locked))return false;
            consumed=true;return true;
        }
        synchronized boolean current(long token){return token==generation&&consumed&&deadline>0;}
    }
}
