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
        check(LockFreezePolicy.eligibleUid("10 (SERVICE)",true));
        check(!LockFreezePolicy.eligibleUid("10 (SERVICE)",false));
        for(String state:new String[]{"2 (TOP)","4 (FOREGROUND_SERVICE)","5 (BOUND_FOREGROUND_SERVICE)","11 (RECEIVER)","UNKNOWN"})
            check(!LockFreezePolicy.eligibleUid(state,true));
        LockFreezePolicy.Rule legacy=LockFreezePolicy.Rule.decode("10234:123456");
        check(legacy.delay==0&&!legacy.strict&&legacy.seconds(60)==60);
        LockFreezePolicy.Rule strict=LockFreezePolicy.Rule.decode("10234:123456;30;1");
        check(strict.strict&&strict.seconds(60)==30);
        check(strict.equals(LockFreezePolicy.Rule.decode(strict.encode())));
        check(!strict.equals(legacy));
        for(String invalid:new String[]{"bad","10234:0","10234:123;9;1","10234:123;30;2","10234:123;30;1;extra"}){
            try{LockFreezePolicy.Rule.decode(invalid);throw new AssertionError("invalid rule accepted");}
            catch(IllegalArgumentException expected){n++;}
        }
        java.util.Map<String,LockFreezePolicy.Rule> rules=new java.util.TreeMap<>();
        rules.put("alipay",strict);rules.put("taobao",legacy);
        rules.put("third",new LockFreezePolicy.Rule("10235:1",30,false));
        java.util.SortedMap<Integer,java.util.Map<String,LockFreezePolicy.Rule>> groups=LockFreezePolicy.groups(rules,60);
        check(groups.size()==2&&groups.firstKey()==30&&groups.lastKey()==60);
        check(groups.get(30).size()==2&&groups.get(60).size()==1);
        check(groups.get(30).get("alipay").strict);
        check(LockFreezePolicy.groups(rules,30).size()==1);
        LockFreezePolicy.Cycle due=new LockFreezePolicy.Cycle();
        long old=due.arm(10000,15);
        check(!due.pendingDue(old,24999));
        check(due.pendingDue(old,25000));
        check(!due.claim(old,25000,false,false)); // keyguard not locked
        due.cancel(); // service ends this screen cycle, not a delayed stop after unlock
        check(!due.pendingDue(old,30000));
        long fresh=due.arm(30000,15);
        check(!due.pendingDue(old,45000));
        check(due.pendingDue(fresh,45000));
        check(due.claim(fresh,45000,false,true));
        check(!due.pendingDue(fresh,45000));
        check(!due.claim(fresh,45000,false,true));
        System.out.println("PASS "+n+" lock freeze delay, cancellation and activity protection cases");
    }
}
