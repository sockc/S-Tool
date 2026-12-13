package com.sockc.unicomhook;

public final class FreezeRuntimeStatsTest {
    private static int n;
    private static void check(boolean ok){if(!ok)throw new AssertionError("runtime stats "+(n+1));n++;}
    public static void main(String[] args)throws Exception{
        long[] before=FreezeRuntimeStats.snapshot();
        for(FreezeRuntimeStats.Event e:FreezeRuntimeStats.Event.values()){
            check(FreezeRuntimeStats.get(before,e)==0);
            FreezeRuntimeStats.hit(e);
        }
        long[] after=FreezeRuntimeStats.snapshot();
        for(FreezeRuntimeStats.Event e:FreezeRuntimeStats.Event.values()){
            check(FreezeRuntimeStats.delta(before,after,e)==1);
            check(FreezeRuntimeStats.delta(after,before,e)==0);
        }
        FreezeRuntimeStats.Event event=FreezeRuntimeStats.Event.EXIT_POLL;
        FreezeRuntimeStats.add(event,-5);FreezeRuntimeStats.add(event,0);
        check(FreezeRuntimeStats.get(FreezeRuntimeStats.snapshot(),event)==1);
        Thread[] workers=new Thread[4];
        for(int i=0;i<workers.length;i++){
            workers[i]=new Thread(()->{for(int j=0;j<1000;j++)FreezeRuntimeStats.hit(event);});
            workers[i].start();
        }
        for(Thread worker:workers)worker.join();
        check(FreezeRuntimeStats.get(FreezeRuntimeStats.snapshot(),event)==4001);
        check(FreezeRuntimeStats.get(after,event)==1);
        FreezeRuntimeStats.add(event,Long.MAX_VALUE);FreezeRuntimeStats.hit(event);
        check(FreezeRuntimeStats.get(FreezeRuntimeStats.snapshot(),event)==Long.MAX_VALUE);
        check(FreezeRuntimeStats.delta(after,FreezeRuntimeStats.snapshot(),event)==Long.MAX_VALUE-1);
        System.out.println("PASS "+n+" runtime counter isolation, delta, concurrency and saturation cases");
    }
}
