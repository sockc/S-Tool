package com.sockc.unicomhook;
import java.util.*;

/** One existing preference namespace. Never silently activate an app outside the selection. */
final class AppConfigPolicy {
    static List<FeatureRegistry.Feature> dedicated(String pkg){
        List<FeatureRegistry.Feature> out=new ArrayList<>();
        for(FeatureRegistry.Feature f:FeatureRegistry.all())if(f.packages.contains(pkg))out.add(f);
        return out;
    }
    static boolean shared(FeatureRegistry.Feature f){return f.packages.size()>1;}
    static boolean globalEnabled(Map<String,?> values,String cap){
        if(!FeatureRegistry.isUniversalCapability(cap))return false;
        // UniversalPrivacyHook deliberately evaluates independent capability
        // switches; the legacy privacy parent is not a runtime gate.
        return HomeAppPolicy.enabled(values,cap)&&
                (!cap.startsWith(FeatureRegistry.UNIVERSAL_TOOLS+".")||HomeAppPolicy.enabled(values,FeatureRegistry.UNIVERSAL_TOOLS));
    }
    static Map<String,Boolean> universalChanges(Map<String,?> values,String cap,String pkg,boolean on,boolean confirmGlobal){
        if(!FeatureRegistry.isUniversalCapability(cap)||pkg==null||pkg.isEmpty())throw new IllegalArgumentException();
        Map<String,Boolean> out=new LinkedHashMap<>();
        if(on&&!globalEnabled(values,cap)){
            if(!confirmGlobal)throw new IllegalStateException("global confirmation required");
            if(cap.startsWith(FeatureRegistry.UNIVERSAL_TOOLS+".")&&!HomeAppPolicy.enabled(values,FeatureRegistry.UNIVERSAL_TOOLS))out.put(FeatureRegistry.UNIVERSAL_TOOLS,true);
            if(!HomeAppPolicy.enabled(values,cap))out.put(cap,true);
        }
        out.put(FeatureRegistry.universalAppKey(cap,pkg),on);
        return out;
    }
    static Map<String,Boolean> dedicatedChanges(String pkg,FeatureRegistry.Feature f,String key,boolean on,boolean confirmedShared){
        if(f==null||!f.packages.contains(pkg)||shared(f)&&!confirmedShared)throw new IllegalArgumentException("shared or foreign feature");
        boolean valid=f.id.equals(key);
        for(FeatureRegistry.SubFeature s:f.subFeatures)valid|=s.id.equals(key);
        if(!valid)throw new IllegalArgumentException("foreign switch");
        return Collections.singletonMap(key,on);
    }
    static Set<String> resetKeys(String pkg){
        Set<String> keys=new LinkedHashSet<>();
        for(FeatureRegistry.Feature f:dedicated(pkg)){
            if(shared(f))continue;
            keys.add(f.id);for(FeatureRegistry.SubFeature s:f.subFeatures)keys.add(s.id);
        }
        for(String cap:FeatureRegistry.universalCapabilities())keys.add(FeatureRegistry.universalAppKey(cap,pkg));
        return keys;
    }
    static List<String> labels(Map<String,?> values,String pkg){
        List<String> labels=new ArrayList<>();
        for(FeatureRegistry.Feature f:dedicated(pkg))if(HomeAppPolicy.enabled(values,f.id)){
            if(f.subFeatures.isEmpty())labels.add(f.title+"增强");
            else for(FeatureRegistry.SubFeature s:f.subFeatures)if(HomeAppPolicy.enabled(values,s.id))labels.add(s.title);
        }
        for(String cap:FeatureRegistry.universalCapabilities())if(globalEnabled(values,cap)&&HomeAppPolicy.enabled(values,FeatureRegistry.universalAppKey(cap,pkg)))labels.add(FeatureRegistry.universalCapabilityTitle(cap).replace("通用",""));
        return labels;
    }
    static boolean validPackage(String pkg){return pkg!=null&&pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+");}
}
