package com.sockc.unicomhook;
public final class AdVisibilityLeaseTest{
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    public static void main(String[] args){
        AdVisibilityLease l=new AdVisibilityLease();
        check(!l.owns(8),"never claim preexisting GONE");
        check(!l.begin(8),"no hide already GONE");
        check(!l.begin(4),"no hide invisible");
        check(!l.release(8),"no restore app-owned hidden");
        check(l.begin(0),"visible begins");
        l.complete(8);check(l.owns(8),"own GONE");
        check(!l.begin(0),"already owned");
        check(l.release(8),"restore owned");
        check(!l.release(8),"restore once");
        check(!l.owns(8),"released");
        check(l.begin(0),"rebind");
        l.externalWrite();l.complete(8);
        check(!l.owns(8)&&!l.release(8),"external same GONE revoked");
        check(l.begin(0),"new visible");
        l.complete(4);check(!l.release(8),"unexpected result not owned");
        check(l.begin(0),"new lease after failed mutation");
        l.complete(0);check(!l.owns(8),"unchanged result");
        check(l.begin(0),"new lease");
        l.complete(8);
        check(!l.release(0),"external visible not restored");
        check(!l.owns(8),"clears stale ownership");
        check(l.begin(0),"next binding");
        l.complete(8);l.externalWrite();
        check(!l.release(8),"external write after hide");
        AdVisibilityLease other=new AdVisibilityLease();
        check(other.begin(0),"other view");
        other.complete(8);
        check(!l.owns(8)&&other.owns(8),"per view isolation");
        check(other.release(8),"detach restores other view");
        check(!other.release(4),"invisible stays unchanged");
        System.out.println("PASS "+n+" ad visibility lease cases");
    }
}
