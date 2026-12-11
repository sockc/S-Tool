package com.sockc.unicomhook;

import java.util.*;

/** Templates only add explicitly selected universal capabilities for the target app.
 * Never writes global gates, dedicated hooks, Scope, root rules or another package. */
final class TemplatePolicy {
    private TemplatePolicy(){}
    static final int MAX_TEMPLATES=40, MAX_NAME=32;
    static boolean eligible(String pkg){
        return AppConfigPolicy.validPackage(pkg)
                &&!Arrays.asList("com.sockc.unicomhook","android","com.android.settings",
                "com.android.systemui","com.airvoy.airvoy").contains(pkg);
    }
    static List<String> allowed(){
        List<String> caps=new ArrayList<>();
        for(String cap:FeatureRegistry.universalCapabilities())
            if(!FeatureRegistry.UNIVERSAL_REWARDED_CLOSE.equals(cap)&&!FeatureRegistry.UNIVERSAL_AD_DIAGNOSTICS.equals(cap))
                caps.add(cap);
        return Collections.unmodifiableList(caps);
    }
    static Set<String> validate(Collection<String> caps){
        if(caps==null||caps.isEmpty())throw new IllegalArgumentException("请选择至少一项功能");
        Set<String> result=new LinkedHashSet<>(caps);
        if(!allowed().containsAll(result))throw new IllegalArgumentException("模板包含不支持的功能");
        return result;
    }
    static String name(String raw){
        String value=raw==null?"":raw.trim();
        if(value.isEmpty()||value.length()>MAX_NAME||value.matches("(?s).*\\p{Cntrl}.*"))
            throw new IllegalArgumentException("请输入 1–32 个字符的模板名称");
        return value;
    }
    static Set<String> capture(Map<String,?> values,String pkg){
        if(!eligible(pkg))throw new IllegalArgumentException("此应用不支持模板");
        Set<String> out=new LinkedHashSet<>();
        for(String cap:allowed())
            if(HomeAppPolicy.enabled(values,FeatureRegistry.universalAppKey(cap,pkg)))out.add(cap);
        return out;
    }
    static final class Preview {
        final Map<String,Boolean> changes;
        final Set<String> pendingGlobal;
        Preview(Map<String,Boolean> changes,Set<String> pending){
            this.changes=Collections.unmodifiableMap(changes);
            this.pendingGlobal=Collections.unmodifiableSet(pending);
        }
    }
    static Preview preview(Map<String,?> values,String pkg,Collection<String> caps){
        if(!eligible(pkg))throw new IllegalArgumentException("此应用不支持模板");
        Map<String,Boolean> changes=new LinkedHashMap<>();
        Set<String> pending=new LinkedHashSet<>();
        for(String cap:validate(caps)){
            String key=FeatureRegistry.universalAppKey(cap,pkg);
            if(!HomeAppPolicy.enabled(values,key))changes.put(key,true);
            if(!AppConfigPolicy.globalEnabled(values,cap))pending.add(cap);
        }
        return new Preview(changes,pending);
    }
}
