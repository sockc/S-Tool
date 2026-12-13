package com.sockc.unicomhook;

public final class ExitFreezePolicyTest {
    private static int n;
    private static void check(boolean ok){if(!ok)throw new AssertionError("exit freeze case "+(n+1));n++;}
    public static void main(String[] args){
        ExitFreezePolicy.Tracker t=new ExitFreezePolicy.Tracker();
        check(t.claim(100000)==-1);
        t.stopped("Main",1000,30);check(t.claim(31000)==-1);
        t.resumed("Main");check(t.claim(99999)==-1);
        t.stopped("Unknown",1000,30);check(t.claim(31000)==-1);
        t.stopped("Main",1000,30);check(t.claim(30999)==-1);
        long token=t.claim(31000);check(token>=0);check(t.current(token));check(t.claim(31001)==-1);
        t.resumed("Main");check(!t.current(token));check(t.claim(100000)==-1);
        t.resumed("Second");
        t.stopped("Main",110000,30);check(t.claim(140000)==-1);
        t.stopped("Second",120000,30);check(t.claim(149999)==-1);
        long multi=t.claim(150000);check(multi>=0&&t.current(multi));
        t.reset();check(!t.current(multi));check(t.claim(999999)==-1);
        t.stopped("Second",160000,30);check(t.claim(190000)==-1);
        t.resumed("Main");t.stopped("Main",200000,15);t.resumed("Main");
        check(t.claim(215000)==-1);
        t.stopped("Main",220000,15);long next=t.claim(235000);check(next>=0&&t.current(next));
        t.resumed(null);check(!t.current(next));check(t.claim(999999)==-1);
        t.resumed("Main");t.stopped("Main",300000,9);check(t.claim(999999)==-1);
        System.out.println("PASS "+n+" exit freeze transition, cancellation and multiple activity cases");
    }
}
