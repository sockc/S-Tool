package com.sockc.unicomhook;

import java.util.HashSet;
import java.util.Set;
import java.util.Arrays;

/** Scope all exported configuration to packages assigned to the Binder caller UID. */
final class ConfigScopePolicy {
    static Set<String> allowedKeys(String[] packages, boolean own) {
        Set<String> keys = new HashSet<>();
        for (FeatureRegistry.Feature f : FeatureRegistry.all()) {
            boolean applicable = own || f.packages.isEmpty();
            if (!applicable && packages != null)
                for (String pkg : packages) if (f.packages.contains(pkg)) { applicable=true; break; }
            if (applicable) {
                keys.add(f.id);
                for (FeatureRegistry.SubFeature sub:f.subFeatures) keys.add(sub.id);
            }
        }
        return keys;
    }
    static boolean appKeyAllowed(String key,String[] packages,boolean own) {
        if(!FeatureRegistry.isUniversalAppKey(key)) return false;
        if(own) return true;
        if(packages==null) return false;
        for(String cap:FeatureRegistry.universalCapabilities()) {
            if(FeatureRegistry.isUniversalAppKey(cap,key)) {
                String pkg=FeatureRegistry.packageFromUniversalAppKey(cap,key);
                return pkg!=null&&Arrays.asList(packages).contains(pkg);
            }
        }
        return false;
    }
}
