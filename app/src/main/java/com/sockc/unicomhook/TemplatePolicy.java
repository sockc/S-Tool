package com.sockc.unicomhook;

import java.util.*;

/** Templates only add explicitly selected universal capabilities for the target app.
 * Never writes global gates, dedicated hooks, Scope, root rules or another package. */
final class TemplatePolicy {
    private TemplatePolicy(){}
    static final int MAX_TEMPLATES=40, MAX_NAME=32, MAX_TARGETS=50;
    static boolean eligible(String pkg){
        return AppConfigPolicy.validPackage(pkg)
                &&!Arrays.asList("com.sockc.unicomhook","android","com.android.settings",
                "com.android.systemui","com.airvoy.airvoy").contains(pkg);
    }
    // Explicit list: future universal features must be reviewed before template eligibility.
    static List<String> allowed(){
        return Collections.unmodifiableList(Arrays.asList(
                FeatureRegistry.UNIVERSAL_SPLASH_SKIP,FeatureRegistry.UNIVERSAL_MARKETING_POPUP,
                FeatureRegistry.UNIVERSAL_AD_BANNER,FeatureRegistry.UNIVERSAL_WEB_AD_FILTER,
                FeatureRegistry.UNIVERSAL_ORDINARY_FULLSCREEN,FeatureRegistry.UNIVERSAL_AD_NAV_GUARD,
                FeatureRegistry.UNIVERSAL_NATIVE_AD,FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT,
                FeatureRegistry.UNIVERSAL_LOCATION,FeatureRegistry.UNIVERSAL_SCREENSHOT,
                FeatureRegistry.UNIVERSAL_CLIPBOARD,FeatureRegistry.UNIVERSAL_DEVICE_ID,
                FeatureRegistry.UNIVERSAL_FILE_MEDIA,FeatureRegistry.UNIVERSAL_APP_LIST));
    }
    static Set<String> validate(Collection<String> caps){
        if(caps==null||caps.isEmpty())throw new IllegalArgumentException("请选择至少一项功能");
        Set<String> result=new LinkedHashSet<>(caps);
        if(!allowed().containsAll(result))throw new IllegalArgumentException("模板包含不支持的功能");
        return result;
    }
    static String name(String raw){
        String value=raw==null?"":raw.trim();
        if(value.isEmpty()||value.length()>MAX_NAME||value.matches("(?s).*[\\p{Cntrl}\\p{Cf}\\p{Zl}\\p{Zp}].*"))
            throw new IllegalArgumentException("请输入 1–32 个字符的模板名称");
        for(int i=0;i<value.length();i++){
            char ch=value.charAt(i);
            if(Character.isHighSurrogate(ch)){
                if(i+1>=value.length()||!Character.isLowSurrogate(value.charAt(++i)))throw new IllegalArgumentException("模板名称字符无效");
            }else if(Character.isLowSurrogate(ch))throw new IllegalArgumentException("模板名称字符无效");
        }
        return value;
    }
    static String nameKey(String raw){return name(raw).toLowerCase(Locale.ROOT);}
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
    static Map<String,Set<String>> builtIns(){
        Map<String,Set<String>> out=new LinkedHashMap<>();
        Set<String> ordinary=new LinkedHashSet<>(OrdinaryAdPreset.capabilities("com.example.template"));
        Set<String> privacy=new LinkedHashSet<>();
        for(String cap:allowed())if(!cap.startsWith(FeatureRegistry.UNIVERSAL_TOOLS+"."))privacy.add(cap);
        Set<String> combined=new LinkedHashSet<>(ordinary);combined.addAll(privacy);
        out.put("普通去广告",Collections.unmodifiableSet(validate(ordinary)));
        out.put("隐私保护",Collections.unmodifiableSet(validate(privacy)));
        out.put("去广告与隐私保护",Collections.unmodifiableSet(validate(combined)));
        return Collections.unmodifiableMap(out);
    }
    static final class BatchPreview {
        final Map<String,Boolean> changes;
        final Map<String,Preview> apps;
        final int pendingCount,changedApps;
        BatchPreview(Map<String,Boolean> changes,Map<String,Preview> apps,int pending,int changed){
            this.changes=Collections.unmodifiableMap(changes);
            this.apps=Collections.unmodifiableMap(apps);
            pendingCount=pending;changedApps=changed;
        }
        boolean sameAs(BatchPreview other){
            if(other==null||!changes.equals(other.changes)||!apps.keySet().equals(other.apps.keySet()))return false;
            for(String pkg:apps.keySet()){
                Preview a=apps.get(pkg),b=other.apps.get(pkg);
                if(!a.changes.equals(b.changes)||!a.pendingGlobal.equals(b.pendingGlobal))return false;
            }
            return true;
        }
    }
    static BatchPreview batch(Map<String,?> values,Collection<String> targets,Set<String> installed,Collection<String> caps){
        Set<String> valid=validate(caps);
        if(targets==null||targets.isEmpty()||targets.size()>MAX_TARGETS)
            throw new IllegalArgumentException("请选择 1–50 个应用");
        Set<String> unique=new LinkedHashSet<>(targets);
        if(unique.size()!=targets.size())throw new IllegalArgumentException("目标应用重复");
        Map<String,Boolean> changes=new LinkedHashMap<>();Map<String,Preview> apps=new LinkedHashMap<>();
        int pending=0,changed=0;
        for(String pkg:unique){
            if(!eligible(pkg)||!installed.contains(pkg))throw new IllegalArgumentException("应用列表已改变，请重新选择");
            Preview p=preview(values,pkg,valid);apps.put(pkg,p);
            pending+=p.pendingGlobal.size();if(!p.changes.isEmpty())changed++;
            changes.putAll(p.changes);
        }
        return new BatchPreview(changes,apps,pending,changed);
    }

}
