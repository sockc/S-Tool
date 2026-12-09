package com.sockc.unicomhook;
import java.util.*;

/** Compare effective feature keys, not only their count. Scope remains read-only. */
final class RestoreScopePolicy {
    static Set<String> effective(Map<String,?> values,String pkg){
        Set<String> out=new TreeSet<>();
        for(FeatureRegistry.Feature f:FeatureRegistry.all()){
            if(!f.packages.contains(pkg)||!HomeAppPolicy.enabled(values,f.id))continue;
            if(f.subFeatures.isEmpty())out.add(f.id);
            else for(FeatureRegistry.SubFeature sub:f.subFeatures)if(HomeAppPolicy.enabled(values,sub.id))out.add(sub.id);
        }
        for(String cap:FeatureRegistry.universalCapabilities())if(HomeAppPolicy.universalEnabled(values,cap,pkg))out.add(cap);
        return out;
    }
    static final class Result{
        final Set<String> changed=new TreeSet<>(),pending=new TreeSet<>(),unknown=new TreeSet<>(),missing=new TreeSet<>();
    }
    static Result compare(Map<String,?> before,Map<String,Boolean> delta,Set<String> installed,Set<String> scope,boolean connected){
        Map<String,Object> after=new HashMap<>(before);after.putAll(delta);
        Set<String> candidates=new TreeSet<>(installed);
        for(FeatureRegistry.TargetApp app:FeatureRegistry.targetApps())candidates.add(app.packageName);
        for(String key:after.keySet())for(String cap:FeatureRegistry.universalCapabilities()){
            String pkg=FeatureRegistry.packageFromUniversalAppKey(cap,key);
            if(AppConfigPolicy.validPackage(pkg))candidates.add(pkg);
        }
        Result r=new Result();
        for(String pkg:candidates){
            Set<String> next=effective(after,pkg);
            if(effective(before,pkg).equals(next))continue;
            r.changed.add(pkg);
            if(next.isEmpty())continue;
            if(!installed.contains(pkg))r.missing.add(pkg);
            else if(!connected)r.unknown.add(pkg);
            else if(!scope.contains(pkg))r.pending.add(pkg);
        }
        return r;
    }
}
