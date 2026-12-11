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
        Map<String,Set<String>> built=TemplatePolicy.builtIns();
        check(built.size()==3);
        check(built.get("普通去广告").size()==7);
        check(built.get("隐私保护").size()==6);
        check(built.get("去广告与隐私保护").size()==13);
        check(!built.get("去广告与隐私保护").contains(FeatureRegistry.UNIVERSAL_REWARDED_CLOSE));
        Map<String,Object> batchData=new LinkedHashMap<>();
        batchData.put(cap,false);batchData.put(ak,true);batchData.put(bk,false);
        Set<String> installed=new HashSet<>(Arrays.asList(a,b));
        TemplatePolicy.BatchPreview batch=TemplatePolicy.batch(batchData,Arrays.asList(a,b),installed,Arrays.asList(cap));
        check(batch.changes.size()==1);check(batch.changedApps==1);check(batch.pendingCount==2);
        check(Boolean.TRUE.equals(batch.changes.get(bk)));check(!batch.changes.containsKey(ak));check(!batch.changes.containsKey(cap));
        check(batch.sameAs(TemplatePolicy.batch(batchData,Arrays.asList(a,b),installed,Arrays.asList(cap))));
        batchData.put(cap,true);
        check(!batch.sameAs(TemplatePolicy.batch(batchData,Arrays.asList(a,b),installed,Arrays.asList(cap))));
        batchData.putAll(batch.changes);
        check(TemplatePolicy.batch(batchData,Arrays.asList(a,b),installed,Arrays.asList(cap)).changes.isEmpty());
        reject(()->TemplatePolicy.batch(batchData,Arrays.asList(a,a),installed,Arrays.asList(cap)));
        reject(()->TemplatePolicy.batch(batchData,Arrays.asList(a,b),Collections.singleton(a),Arrays.asList(cap)));
        reject(()->TemplatePolicy.batch(batchData,Collections.emptyList(),installed,Arrays.asList(cap)));
        reject(()->TemplatePolicy.batch(batchData,Collections.nCopies(51,a),installed,Arrays.asList(cap)));
        reject(()->TemplatePolicy.batch(batchData,Arrays.asList(a,"com.android.systemui"),new HashSet<>(Arrays.asList(a,"com.android.systemui")),Arrays.asList(cap)));
        reject(()->TemplatePolicy.batch(batchData,Arrays.asList(a,b),installed,Arrays.asList("unknown")));
        check(TemplatePolicy.allowed().size()==14);
        check(TemplatePolicy.allowed().contains(FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT));
        check(TemplatePolicy.nameKey(" ADS ").equals(TemplatePolicy.nameKey("ads")));
        reject(()->TemplatePolicy.name("ab"+(char)0x202e+"cd"));
        reject(()->TemplatePolicy.name("ab"+(char)0x2028+"cd"));
        reject(()->TemplatePolicy.name("bad"+(char)0xd800));
        check(TemplatePolicy.name("常用"+new String(Character.toChars(0x1f600))).length()==4);
        List<String> fifty=new ArrayList<>();
        for(int i=0;i<50;i++)fifty.add("com.example.app"+i);
        Set<String> allInstalled=new HashSet<>(fifty);
        Map<String,Object> blank=new LinkedHashMap<>();
        for(String feature:TemplatePolicy.allowed())for(String pkg:fifty)
            blank.put(FeatureRegistry.universalAppKey(feature,pkg),false);
        TemplatePolicy.BatchPreview limit=TemplatePolicy.batch(blank,fifty,allInstalled,TemplatePolicy.allowed());
        check(limit.changes.size()==700);
        check(limit.changedApps==50);
        for(String key:limit.changes.keySet())check(FeatureRegistry.isUniversalAppKey(key));
        blank.putAll(limit.changes);
        check(TemplatePolicy.batch(blank,fifty,allInstalled,TemplatePolicy.allowed()).changes.isEmpty());
        System.out.println("PASS "+count+" template isolation policy cases");
    }
}
