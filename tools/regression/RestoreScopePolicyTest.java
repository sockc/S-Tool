package com.sockc.unicomhook;
import java.util.*;
public final class RestoreScopePolicyTest {
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    public static void main(String[] args){
        String a="com.example.a",b="com.example.b",c="com.example.c",d="com.example.d";
        String banner=FeatureRegistry.UNIVERSAL_AD_BANNER,feed=FeatureRegistry.UNIVERSAL_NATIVE_AD;
        String ak=FeatureRegistry.universalAppKey(banner,a),bk=FeatureRegistry.universalAppKey(banner,b),ck=FeatureRegistry.universalAppKey(banner,c),dk=FeatureRegistry.universalAppKey(banner,d);
        Map<String,Object> before=new HashMap<>();
        before.put(FeatureRegistry.UNIVERSAL_TOOLS,true);before.put(banner,false);before.put(feed,true);
        before.put(ak,true);before.put(bk,true);before.put(ck,true);
        Set<String> installed=new HashSet<>(Arrays.asList(a,b,d)),scope=Collections.singleton(a);
        RestoreScopePolicy.Result r=RestoreScopePolicy.compare(before,Collections.singletonMap(banner,true),installed,scope,true);
        check(r.changed.containsAll(Arrays.asList(a,b,c)),"global activation reaches selected apps");
        check(r.pending.contains(b)&&!r.pending.contains(a),"scope difference");
        check(r.missing.contains(c)&&!r.missing.contains(b),"uninstalled selection");
        check(r.unknown.isEmpty(),"connected");
        check(!r.changed.contains(d),"unselected unaffected");
        check(!RestoreScopePolicy.effective(before,a).contains(banner),"global off");
        check(before.get(banner).equals(false),"no mutation");
        r=RestoreScopePolicy.compare(before,Collections.singletonMap(banner,true),installed,scope,false);
        check(r.pending.isEmpty()&&r.unknown.containsAll(Arrays.asList(a,b)),"disconnected unknown");
        check(r.missing.contains(c),"missing even disconnected");
        Map<String,Object> current=new HashMap<>(before);current.put(banner,true);
        Map<String,Boolean> swap=new HashMap<>();swap.put(ak,false);swap.put(FeatureRegistry.universalAppKey(feed,a),true);
        r=RestoreScopePolicy.compare(current,swap,installed,scope,true);
        check(r.changed.contains(a)&&r.changed.size()==1,"same count different effective keys");
        check(r.pending.isEmpty(),"scope satisfied");
        r=RestoreScopePolicy.compare(current,Collections.singletonMap(bk,false),installed,scope,true);
        check(r.changed.contains(b)&&!r.pending.contains(b),"disabled app doesn't require scope");
        check(RestoreScopePolicy.compare(current,Collections.singletonMap(ak,true),installed,scope,true).changed.isEmpty(),"idempotent");
        check(RestoreScopePolicy.compare(before,Collections.singletonMap(dk,true),installed,scope,true).changed.isEmpty(),"stored selection not effective");
        check(RestoreScopePolicy.compare(current,Collections.singletonMap(FeatureRegistry.UNIVERSAL_TOOLS,false),installed,scope,true).changed.containsAll(Arrays.asList(a,b,c)),"parent off");
        Object ad1=new Object(),ad2=new Object(),view=new Object(),view2=new Object();
        RewardListenerBinding bindings=new RewardListenerBinding(2);
        check(bindings.bind(view,ad1)&&bindings.owner(view)==ad1,"verified view association");
        check(bindings.bind(view,ad1),"repeated view same ad");
        check(!bindings.bind(view,ad2)&&bindings.owner(view)==null,"view reuse invalidates");
        check(!bindings.bind(view,ad1),"ambiguous old view never rebound");
        check(bindings.bind(view2,ad2)&&bindings.owner(view2)==ad2,"unrelated view");
        check(!bindings.bind(new Object(),ad1),"bounded registry");
        System.out.println("PASS "+n+" restore scope and ad view ownership cases");
    }
}
