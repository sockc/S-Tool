package com.sockc.unicomhook;

import java.util.*;

public final class QuickFreezePolicyTest {
    private static int n;
    private static void check(boolean ok){if(!ok)throw new AssertionError("quick freeze case "+(n+1));n++;}
    public static void main(String[] args){
        LockFreezePolicy.Rule strict=new LockFreezePolicy.Rule("10001:100",15,true);
        LockFreezePolicy.Rule normal=new LockFreezePolicy.Rule("10001:100",30,false);
        LockFreezePolicy.Rule stale=new LockFreezePolicy.Rule("10001:101",30,false);
        Map<String,LockFreezePolicy.Rule> locks=new TreeMap<>(),exits=new TreeMap<>();
        check(QuickFreezePolicy.plan(locks,exits).isEmpty());
        locks.put("com.example.a",strict);exits.put("com.example.a",normal);exits.put("com.example.b",normal);
        List<QuickFreezePolicy.Entry> plan=QuickFreezePolicy.plan(locks,exits);
        check(plan.size()==2);check(plan.get(0).pkg.equals("com.example.a"));check(plan.get(0).strict());
        check(plan.get(0).matches(strict,normal));check(!plan.get(0).matches(normal,normal));
        check(!plan.get(0).matches(strict,null));check(!plan.get(0).matches(strict,stale));
        check(!plan.get(1).strict());check(plan.get(1).matches(null,normal));
        exits.put("com.example.a",stale);
        check(QuickFreezePolicy.plan(locks,exits).size()==1);
        try{plan.clear();throw new AssertionError("mutable plan");}catch(UnsupportedOperationException e){n++;}
        locks.clear();exits.clear();
        for(int i=0;i<20;i++){locks.put("com.example.lock"+i,strict);exits.put("com.example.exit"+i,normal);}
        check(QuickFreezePolicy.plan(locks,exits).size()==40);
        locks.put("com.example.extra",normal);
        try{QuickFreezePolicy.plan(locks,exits);throw new AssertionError("unbounded plan");}catch(IllegalArgumentException e){n++;}
        for(int mask=0;mask<16;mask++){
            boolean visible=(mask&1)!=0,interactive=(mask&2)!=0,locked=(mask&4)!=0,quiet=(mask&8)!=0;
            check(QuickFreezePolicy.allowed(100,101,visible,interactive,locked,quiet)==(mask==11));
        }
        check(!QuickFreezePolicy.allowed(100,99,true,true,false,true));
        check(!QuickFreezePolicy.allowed(100,90100,true,true,false,true));
        check(QuickFreezePolicy.allowed(100,90099,true,true,false,true));
        QuickFreezePolicy.Entry one=new QuickFreezePolicy.Entry("com.example.one","10011:200",null,null);
        check(!one.strict());check(one.matches("10011:200",null,null));
        check(!one.matches("10011:201",null,null));
        check(!one.matches("10011:200",normal,null));
        check(!one.matches("10011:200",null,normal));
        QuickFreezePolicy.Entry two=new QuickFreezePolicy.Entry("com.example.two","10001:100",strict,normal);
        List<QuickFreezePolicy.Entry> selected=new ArrayList<>(Arrays.asList(one,two));
        List<QuickFreezePolicy.Entry> snapshot=QuickFreezePolicy.explicitPlan(selected);
        selected.clear();check(snapshot.size()==2&&snapshot.get(0)==one&&snapshot.get(1)==two);
        check(QuickFreezePolicy.explicitPlan(selected).isEmpty());
        try{snapshot.add(one);throw new AssertionError("mutable snapshot");}catch(UnsupportedOperationException e){n++;}
        try{QuickFreezePolicy.explicitPlan(Arrays.asList(one,one));throw new AssertionError("duplicate");}catch(IllegalArgumentException e){n++;}
        try{QuickFreezePolicy.explicitPlan(Arrays.asList(one,null));throw new AssertionError("null");}catch(IllegalArgumentException e){n++;}
        try{QuickFreezePolicy.explicitPlan(Collections.nCopies(41,one));throw new AssertionError("unbounded");}catch(IllegalArgumentException e){n++;}
        try{new QuickFreezePolicy.Entry("com.example.bad","10001:101",strict,null);throw new AssertionError("stale identity");}catch(IllegalArgumentException e){n++;}
        try{new QuickFreezePolicy.Entry("com.sockc.unicomhook","10001:100",null,null);throw new AssertionError("own package");}catch(IllegalArgumentException e){n++;}
        System.out.println("PASS "+n+" quick freeze plan, identity and execution guard cases");
    }
}
