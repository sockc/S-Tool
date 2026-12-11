package com.sockc.unicomhook;

import java.util.*;
public final class TemplatePolicyTest {
    private static int count;
    private static void check(boolean ok){if(!ok)throw new AssertionError("template case "+(count+1));count++;}
    private static void reject(Runnable action){try{action.run();throw new AssertionError("expected rejection");}catch(IllegalArgumentException e){count++;}}
    public static void main(String[] args){
        String a="com.example.source",b="com.example.target";
        String cap=FeatureRegistry.UNIVERSAL_CLIPBOARD,other=FeatureRegistry.UNIVERSAL_LOCATION;
        String ak=FeatureRegistry.universalAppKey(cap,a),bk=FeatureRegistry.universalAppKey(cap,b);
        Map<String,Object> data=new LinkedHashMap<>();
        data.put(ak,true);data.put(bk,false);data.put(cap,false);
        data.put(FeatureRegistry.universalAppKey(other,b),true);
        check(TemplatePolicy.capture(data,a).contains(cap));
        check(!TemplatePolicy.capture(data,b).contains(cap));
        TemplatePolicy.Preview p=TemplatePolicy.preview(data,b,Arrays.asList(cap,other,cap));
        check(p.changes.size()==1);check(Boolean.TRUE.equals(p.changes.get(bk)));
        check(p.pendingGlobal.contains(cap));check(!p.changes.containsKey(cap));
        check(!p.changes.containsKey(ak));check(!p.changes.containsKey(FeatureRegistry.UNIVERSAL_TOOLS));
        data.putAll(p.changes);check(Boolean.TRUE.equals(data.get(ak)));check(Boolean.TRUE.equals(data.get(FeatureRegistry.universalAppKey(other,b))));
        check(Boolean.FALSE.equals(data.get(cap)));
        check(TemplatePolicy.preview(data,b,Arrays.asList(cap,other)).changes.isEmpty());
        reject(()->TemplatePolicy.preview(data,"com.sockc.unicomhook",Arrays.asList(cap)));
        reject(()->TemplatePolicy.preview(data,"com.android.systemui",Arrays.asList(cap)));
        reject(()->TemplatePolicy.preview(data,"com.airvoy.airvoy",Arrays.asList(cap)));
        reject(()->TemplatePolicy.preview(data,b,Arrays.asList("unknown")));
        reject(()->TemplatePolicy.preview(data,b,Arrays.asList(FeatureRegistry.UNIVERSAL_REWARDED_CLOSE)));
        reject(()->TemplatePolicy.preview(data,b,Arrays.asList(FeatureRegistry.UNIVERSAL_AD_DIAGNOSTICS)));
        reject(()->TemplatePolicy.preview(data,b,Collections.emptyList()));
        reject(()->TemplatePolicy.name(" "));
        reject(()->TemplatePolicy.name("bad\nname"));
        check("我的模板".equals(TemplatePolicy.name(" 我的模板 ")));
        System.out.println("PASS "+count+" template isolation policy cases");
    }
}
