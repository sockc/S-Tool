package com.sockc.unicomhook;
import java.util.*;

/** Explicit allowlist of ordinary ad settings; never touches rewards, privacy, network, or dedicated hooks. */
final class OrdinaryAdPreset {
    static List<String> capabilities(String pkg){
        if(!AppConfigPolicy.validPackage(pkg)||"com.airvoy.airvoy".equals(pkg)||"com.sockc.unicomhook".equals(pkg)
                ||"com.android.systemui".equals(pkg)||"com.android.settings".equals(pkg))return Collections.emptyList();
        return Arrays.asList(FeatureRegistry.UNIVERSAL_SPLASH_SKIP,FeatureRegistry.UNIVERSAL_MARKETING_POPUP,
                FeatureRegistry.UNIVERSAL_AD_BANNER,FeatureRegistry.UNIVERSAL_WEB_AD_FILTER,
                FeatureRegistry.UNIVERSAL_ORDINARY_FULLSCREEN,FeatureRegistry.UNIVERSAL_AD_NAV_GUARD,
                FeatureRegistry.UNIVERSAL_NATIVE_AD);
    }
    static int selected(Map<String,?> values,String pkg){
        int n=0;for(String cap:capabilities(pkg))if(HomeAppPolicy.enabled(values,FeatureRegistry.universalAppKey(cap,pkg)))n++;return n;
    }
    static int effective(Map<String,?> values,String pkg){
        int n=0;for(String cap:capabilities(pkg))if(HomeAppPolicy.universalEnabled(values,cap,pkg))n++;return n;
    }
    static boolean needsGlobal(Map<String,?> values,String pkg){
        for(String cap:capabilities(pkg))if(!AppConfigPolicy.globalEnabled(values,cap))return true;return false;
    }
    static Map<String,Boolean> changes(Map<String,?> values,String pkg,boolean on,boolean confirmed){
        List<String> caps=capabilities(pkg);
        if(caps.isEmpty())throw new IllegalArgumentException("unsupported package");
        if(on&&needsGlobal(values,pkg)&&!confirmed)throw new IllegalStateException("global confirmation required");
        Map<String,Boolean> out=new LinkedHashMap<>();
        for(String cap:caps)out.putAll(AppConfigPolicy.universalChanges(values,cap,pkg,on,confirmed));
        return out;
    }
}
