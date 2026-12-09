package com.sockc.unicomhook;
import java.util.*;

public final class HookDispatchStabilityTest {
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    private static final String HELLO="com.sockc.unicomhook.HelloHook",POPUP="com.sockc.unicomhook.MarketingPopupHook",OTHER="com.sockc.unicomhook.TaobaoHook";
    private static final class EqualKey{
        @Override public boolean equals(Object other){throw new AssertionError("application equals invoked");}
        @Override public int hashCode(){throw new AssertionError("application hashCode invoked");}
    }
    public static void main(String[] args){
        String pkg="com.example.app";
        check(HookDispatchPolicy.ready(true,pkg,pkg),"verified package");
        check(!HookDispatchPolicy.ready(false,pkg,pkg),"missing provider denied");
        check(!HookDispatchPolicy.ready(true,pkg,"com.other.app"),"foreign context denied");
        check(!HookDispatchPolicy.ready(true,pkg,null),"null context denied");
        check(!HookDispatchPolicy.ready(true,null,null),"null package denied");
        check(!HookDispatchPolicy.ready(true,"",""),"empty package denied");
        check(HookDispatchPolicy.processKey(pkg,null).equals(HookDispatchPolicy.processKey(pkg,pkg)),"main process fallback");
        check(!HookDispatchPolicy.processKey(pkg,"shared").equals(HookDispatchPolicy.processKey("com.other.app","shared")),"shared process name separated");
        check(!HookDispatchPolicy.processKey(pkg,pkg).equals(HookDispatchPolicy.processKey(pkg,pkg+":remote")),"secondary process separated");
        check(HookDispatchPolicy.delegate(HELLO).equals(POPUP),"hello shared delegate");
        check(HookDispatchPolicy.eligible(HELLO,pkg,pkg)&&HookDispatchPolicy.eligible(POPUP,pkg,null),"main popup eligible");
        check(!HookDispatchPolicy.eligible(HELLO,pkg,pkg+":remote")&&!HookDispatchPolicy.eligible(POPUP,pkg,pkg+":remote"),"secondary popup excluded");
        check(HookDispatchPolicy.eligible(OTHER,pkg,pkg+":remote"),"other dispatch unchanged");
        HookDispatchPolicy d=new HookDispatchPolicy();
        check(d.result(HELLO)==null&&d.result(POPUP)==null,"initial");
        d.record(HELLO,false,"failure");
        check(d.result(POPUP)!=null&&!d.result(POPUP).success&&"failure".equals(d.result(POPUP).error),"share failure");
        d.record(POPUP,true,null);
        check(!d.result(HELLO).success,"no retry after partial initialization");
        d.record(OTHER,true,null);
        check(d.result(OTHER).success,"independent delegate");
        HookDispatchPolicy second=new HookDispatchPolicy();
        second.record(POPUP,true,null);
        check(second.result(HELLO).success&&second.result(HELLO).error==null,"share success");
        check(second.result(OTHER)==null,"per dispatch");
        WeakIdentityRegistry<String> registry=new WeakIdentityRegistry<>(2);
        EqualKey a=new EqualKey(),b=new EqualKey(),c=new EqualKey();
        check(registry.add(a,"a")&&registry.add(b,"b"),"distinct identities");
        check(registry.get(a).equals("a")&&registry.get(b).equals("b"),"lookup");
        check(!registry.add(a,"replacement")&&registry.get(a).equals("a"),"no overwrite");
        check(!registry.add(c,"c")&&registry.get(c)==null,"no live eviction");
        check(registry.size()==2,"bounded");
        check(!registry.add(null,"x")&&!registry.add(c,null)&&registry.get(null)==null,"null rejected");
        List<Object> live=new ArrayList<>();WeakIdentityRegistry<Integer> large=new WeakIdentityRegistry<>(512);
        for(int i=0;i<512;i++){Object key=new EqualKey();live.add(key);if(!large.add(key,i))throw new AssertionError("insert");}
        check(large.size()==512,"full registry");
        for(int i=511;i>=0;i--)if(large.get(live.get(i))!=i)throw new AssertionError("identity lookup "+i);
        check(true,"all lookups match");
        check(!large.add(new Object(),513),"capacity retained");
        boolean denied=false;try{new WeakIdentityRegistry<>(0);}catch(IllegalArgumentException ex){denied=true;}
        check(denied,"invalid capacity");
        System.out.println("PASS "+n+" hook dispatch and identity registry cases");
    }
}
