package com.sockc.unicomhook;

import java.util.*;

public final class WakeFreezePolicyTest {
    private static int n;
    private static void check(boolean b){if(!b)throw new AssertionError("wake freeze case "+(n+1));n++;}
    public static void main(String[] args){
        LockFreezePolicy.Rule ordinary=new LockFreezePolicy.Rule("10001:100",0,false);
        LockFreezePolicy.Rule strict=new LockFreezePolicy.Rule("10002:101",30,true);
        check(!WakeFreezePolicy.candidate(ordinary,FreezePolicy.State.STOPPED));
        check(!WakeFreezePolicy.candidate(strict,FreezePolicy.State.NOT_STOPPED));
        check(!WakeFreezePolicy.candidate(strict,FreezePolicy.State.SUSPENDED));
        check(!WakeFreezePolicy.candidate(null,FreezePolicy.State.STOPPED));
        check(WakeFreezePolicy.candidate(strict,FreezePolicy.State.STOPPED));
        check(WakeFreezePolicy.retry(FreezePolicy.State.NOT_STOPPED,"10 (SERVICE)"));
        check(WakeFreezePolicy.retry(FreezePolicy.State.NOT_STOPPED,"19 (CACHED_EMPTY)"));
        for(String state:new String[]{"20 (NONEXISTENT)","2 (TOP)","4 (FOREGROUND_SERVICE)","5 (BOUND_FOREGROUND_SERVICE)","11 (RECEIVER)","UNKNOWN","19",null})
            check(!WakeFreezePolicy.retry(FreezePolicy.State.NOT_STOPPED,state));
        check(!WakeFreezePolicy.retry(FreezePolicy.State.STOPPED,"10 (SERVICE)"));
        check(!WakeFreezePolicy.retry(FreezePolicy.State.SUSPENDED,"10 (SERVICE)"));
        check("SERVICE".equals(WakeFreezePolicy.uidLabel("10 (SERVICE)")));
        check("UNKNOWN".equals(WakeFreezePolicy.uidLabel("malformed secret output")));
        check("UNKNOWN".equals(WakeFreezePolicy.uidLabel(null)));
        WakeFreezePolicy.Budget b=new WakeFreezePolicy.Budget();
        b.remember("a",ordinary,FreezePolicy.State.STOPPED);
        b.remember("b",strict,FreezePolicy.State.NOT_STOPPED);
        b.remember("c",strict,FreezePolicy.State.STOPPED);
        check(b.take().equals(Collections.singletonMap("c",strict)));
        check(b.take().isEmpty());
        b.remember("d",strict,FreezePolicy.State.STOPPED);
        check(b.take().isEmpty());
        WakeFreezePolicy.Budget max=new WakeFreezePolicy.Budget();
        for(int i=0;i<100;i++)max.remember("pkg"+i,strict,FreezePolicy.State.STOPPED);
        check(max.take().size()==LockFreezePolicy.MAX_APPS);
        check(LockFreezePolicy.validDelay(WakeFreezePolicy.DELAY_SECONDS));
        System.out.println("PASS "+n+" bounded wake recheck, strict UID and diagnostic cases");
    }
}
