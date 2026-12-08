package com.sockc.unicomhook.compat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class HookDispatchTest {
    static int passed;
    static void check(boolean b,String m) { if(!b) throw new AssertionError(m);passed++; }
    static XC_MethodHook.MethodHookParam p() {
        XC_MethodHook.MethodHookParam p=new XC_MethodHook.MethodHookParam();p.args=new Object[]{"initial"};return p;
    }
    public static void main(String[] args) throws Throwable {
        List<String> seq=new ArrayList<>();
        XC_MethodHook a=new XC_MethodHook() {
            protected void beforeHookedMethod(MethodHookParam p){seq.add("beforeA");p.args[0]="A";}
            protected void afterHookedMethod(MethodHookParam p){seq.add("afterA");p.setResult(p.getResult()+"A");}
        };
        XC_MethodHook b=new XC_MethodHook() {
            protected void beforeHookedMethod(MethodHookParam p){seq.add("beforeB");p.args[0]=p.args[0]+"B";}
            protected void afterHookedMethod(MethodHookParam p){seq.add("afterB");p.setResult(p.getResult()+"B");}
        };
        Object result=HookDispatch.dispatch(p(),Arrays.asList(a,b),x->{seq.add("original");return x[0];},(h,e)->{throw new AssertionError();});
        check("ABBA".equals(result),"result");
        check(seq.equals(Arrays.asList("beforeA","beforeB","original","afterB","afterA")),"ordering");
        List<Throwable> errors=new ArrayList<>();
        XC_MethodHook broken=new XC_MethodHook() {
            protected void beforeHookedMethod(MethodHookParam p){p.args[0]="bad";p.setResult("bad");throw new IllegalStateException();}
            protected void afterHookedMethod(MethodHookParam p){throw new AssertionError("not entered");}
        };
        result=HookDispatch.dispatch(p(),Arrays.asList(broken),x->x[0],(h,e)->errors.add(e));
        check("initial".equals(result),"argument and result rollback");check(errors.size()==1,"before failure");
        XC_MethodHook brokenAfter=new XC_MethodHook() {
            protected void afterHookedMethod(MethodHookParam p){p.setThrowable(new AssertionError());throw new IllegalStateException();}
        };
        result=HookDispatch.dispatch(p(),Arrays.asList(brokenAfter),x->"ok",(h,e)->errors.add(e));
        check("ok".equals(result),"after rollback");
        XC_MethodHook early=new XC_MethodHook(){protected void beforeHookedMethod(MethodHookParam p){p.setResult("short");}};
        check("short".equals(HookDispatch.dispatch(p(),Arrays.asList(early,b),x->{throw new AssertionError();},(h,e)->{})),"short circuit");
        Throwable nativeError=new IllegalArgumentException("native");
        try { HookDispatch.dispatch(p(),Arrays.asList(brokenAfter),x->{throw nativeError;},(h,e)->{});throw new AssertionError("expected"); }
        catch(Throwable t){check(t==nativeError,"original exception preserved");}
        List<XC_MethodHook> changing=new ArrayList<>();
        changing.add(new XC_MethodHook(){protected void beforeHookedMethod(MethodHookParam p){changing.clear();}});
        changing.add(a);
        check("AA".equals(HookDispatch.dispatch(p(),changing,x->x[0],(h,e)->{})),"snapshot");
        System.out.println("PASS "+passed+" dispatch cases");
    }
}
