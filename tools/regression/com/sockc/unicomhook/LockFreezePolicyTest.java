package com.sockc.unicomhook;
public final class LockFreezePolicyTest {
    private static int n;
    private static void check(boolean b){if(!b)throw new AssertionError("lock freeze case "+(n+1));n++;}
    public static void main(String[] args){
        for(int delay:LockFreezePolicy.DELAYS)check(LockFreezePolicy.validDelay(delay));
        check(!LockFreezePolicy.validDelay(0));check(!LockFreezePolicy.validDelay(61));
        check(!LockFreezePolicy.due(61000,60999,false,true));
        check(LockFreezePolicy.due(61000,61000,false,true));
        check(!LockFreezePolicy.due(61000,61000,true,true));
        check(!LockFreezePolicy.due(61000,61000,false,false));
        check(!LockFreezePolicy.due(0,61000,false,true));
        LockFreezePolicy.Cycle c=new LockFreezePolicy.Cycle();
        long first=c.arm(1000,60);
        check(c.deadline()==61000);
        check(!c.claim(first,60999,false,true));
        check(!c.claim(first,61000,true,true));
        check(!c.claim(first,61000,false,false));
        check(c.claim(first,61000,false,true));
        check(c.current(first));
        check(!c.claim(first,61001,false,true));
        c.cancel();
        check(!c.current(first));
        check(!c.claim(first,65000,false,true));
        long second=c.arm(66000,15);
        check(!c.claim(first,82000,false,true));
        check(c.claim(second,81000,false,true));
        c.cancel();check(!c.current(second));
        for(String s:new String[]{"16 (CACHED_ACTIVITY)","17 (CACHED_ACTIVITY_CLIENT)","18 (CACHED_RECENT)","19 (CACHED_EMPTY)","20 (NONEXISTENT)","15 (LAST_ACTIVITY)"})
            check(LockFreezePolicy.quietUid(s));
        for(String s:new String[]{"2 (TOP)","4 (FOREGROUND_SERVICE)","5 (BOUND_FOREGROUND_SERVICE)","6 (IMPORTANT_FOREGROUND)","10 (SERVICE)","11 (RECEIVER)","UNKNOWN","19","19 (CACHED_EMPTY) extra","",null})
            check(!LockFreezePolicy.quietUid(s));
        System.out.println("PASS "+n+" lock freeze delay, cancellation and activity protection cases");
    }
}
