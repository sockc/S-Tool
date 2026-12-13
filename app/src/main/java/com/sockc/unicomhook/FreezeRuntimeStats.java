package com.sockc.unicomhook;

import java.util.concurrent.atomic.AtomicLongArray;

/** Process-local counters only, updated at existing work boundaries. No sampling or persistence. */
final class FreezeRuntimeStats {
    enum Event { ROOT_ATTEMPT,ROOT_FAILURE,ROOT_MS,EXIT_POLL,SWIPE_REOPEN_QUERY,
        LOCK_ALARM_SET,LOCK_WAKE_ACQUIRE,LOCK_WAKE_MS,SWIPE_QUEUED,SWIPE_VERIFIED,SWIPE_SKIPPED,SWIPE_FAILED }
    private static final AtomicLongArray counts=new AtomicLongArray(Event.values().length);
    private FreezeRuntimeStats(){}
    static void hit(Event e){add(e,1);}
    static void add(Event e,long value){
        if(value<=0)return;
        int i=e.ordinal();
        while(true){long old=counts.get(i),next=Long.MAX_VALUE-old<value?Long.MAX_VALUE:old+value;
            if(counts.compareAndSet(i,old,next))return;}
    }
    static long[] snapshot(){
        long[] out=new long[counts.length()];for(int i=0;i<out.length;i++)out[i]=counts.get(i);return out;
    }
    static long get(long[] snapshot,Event e){return snapshot[e.ordinal()];}
    static long delta(long[] before,long[] after,Event e){return Math.max(0,get(after,e)-get(before,e));}
}
