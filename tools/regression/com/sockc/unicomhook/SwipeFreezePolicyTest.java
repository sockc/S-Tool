package com.sockc.unicomhook;

import java.util.*;

public final class SwipeFreezePolicyTest {
    private static int n;
    private static void check(boolean b){if(!b)throw new AssertionError("swipe freeze case "+(n+1));n++;}
    private static SwipeFreezePolicy.Task task(int id,int user,String pkg){return new SwipeFreezePolicy.Task(id,user,pkg);}
    public static void main(String[] args){
        SwipeFreezePolicy.Task a=task(12,0,"com.example.a"),a2=task(13,0,"com.example.a"),b=task(14,0,"com.example.b"),work=task(15,10,"com.example.a");
        check("com.example.a".equals(SwipeFreezePolicy.removed(12,0,Arrays.asList(a,b),Arrays.asList(b))));
        check(SwipeFreezePolicy.removed(12,0,Arrays.asList(a,b),Arrays.asList(a,b))==null);
        check(SwipeFreezePolicy.removed(12,0,Arrays.asList(a,a2,b),Arrays.asList(a2,b))==null);
        check(SwipeFreezePolicy.removed(12,0,Arrays.asList(a,b),Arrays.asList(a2,b))==null);
        check("com.example.a".equals(SwipeFreezePolicy.removed(12,0,Arrays.asList(a,work),Arrays.asList(work))));
        check(SwipeFreezePolicy.removed(15,0,Arrays.asList(a,work),Arrays.asList(a))==null);
        check(SwipeFreezePolicy.removed(999,0,Arrays.asList(a,b),Collections.emptyList())==null);
        check(SwipeFreezePolicy.removed(12,0,Arrays.asList(a,a),Collections.emptyList())==null);
        check(SwipeFreezePolicy.removed(12,0,Arrays.asList(a,b),Arrays.asList(b,b))==null);
        check(SwipeFreezePolicy.removed(12,0,null,Collections.emptyList())==null);
        check(SwipeFreezePolicy.removed(12,0,Arrays.asList(a),null)==null);
        check(SwipeFreezePolicy.removed(12,0,Arrays.asList(a,null),Collections.emptyList())==null);
        check(SwipeFreezePolicy.removed(12,0,Arrays.asList(a),Arrays.asList((SwipeFreezePolicy.Task)null))==null);
        check(SwipeFreezePolicy.removed(12,0,Collections.nCopies(101,a),Collections.emptyList())==null);
        check(SwipeFreezePolicy.removed(12,0,Arrays.asList(a),Collections.nCopies(101,b))==null);
        check(SwipeFreezePolicy.fresh(100,100));
        check(SwipeFreezePolicy.fresh(100,30099));
        check(!SwipeFreezePolicy.fresh(100,30100));
        check(!SwipeFreezePolicy.fresh(100,99));
        check(!SwipeFreezePolicy.fresh(0,100));
        String session="12345678-1234-1234-1234-123456789abc";
        check(SwipeFreezePolicy.sessionMatches(session,session,0,0));
        check(!SwipeFreezePolicy.sessionMatches(session,session,0,1));
        check(!SwipeFreezePolicy.sessionMatches(session,session,-1,-1));
        check(!SwipeFreezePolicy.sessionMatches(session,"12345678-1234-1234-1234-123456789abd",0,0));
        check(!SwipeFreezePolicy.sessionMatches(null,session,0,0));
        check(!SwipeFreezePolicy.sessionMatches("bad","bad",0,0));
        check(SwipeFreezePolicy.coherent(100,1100,100000,101000));
        check(SwipeFreezePolicy.coherent(100,1100,100000,103000));
        check(!SwipeFreezePolicy.coherent(100,1100,100000,103001));
        check(!SwipeFreezePolicy.coherent(100,30100,100000,130000));
        check(!SwipeFreezePolicy.coherent(100,99,100000,100000));
        check(!SwipeFreezePolicy.coherent(100,1100,100000,99999));
        for(int mask=0;mask<256;mask++)
            check(SwipeFreezePolicy.eligible((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0,(mask&16)!=0,(mask&32)!=0,(mask&64)!=0,(mask&128)!=0)==(mask==255));
        System.out.println("PASS "+n+" single-card task proof, timeout and execution guard cases");
    }
}
