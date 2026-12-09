package com.sockc.unicomhook;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Configured is distinct from injected or authorized in LSPosed. */
final class HomeAppPolicy {
    static boolean enabled(Map<String,?> values,String key) {
        Object v=values.get(key);
        return v instanceof Boolean?(Boolean)v:FeatureRegistry.defaultEnabled(key);
    }
    static String parent(String cap) {
        return cap.startsWith(FeatureRegistry.UNIVERSAL_TOOLS+".")
                ?FeatureRegistry.UNIVERSAL_TOOLS:FeatureRegistry.UNIVERSAL_PRIVACY;
    }
    static boolean universalEnabled(Map<String,?> values,String cap,String pkg) {
        return AppConfigPolicy.globalEnabled(values,cap)&&enabled(values,FeatureRegistry.universalAppKey(cap,pkg));
    }
    static int count(Map<String,?> values,String pkg) {
        int n=0;
        for(FeatureRegistry.Feature f:FeatureRegistry.all()) {
            if(!f.packages.contains(pkg)||!enabled(values,f.id))continue;
            if(f.subFeatures.isEmpty())n++;
            else for(FeatureRegistry.SubFeature s:f.subFeatures)if(enabled(values,s.id))n++;
        }
        for(String cap:FeatureRegistry.universalCapabilities())if(universalEnabled(values,cap,pkg))n++;
        return n;
    }
    static final class App {
        final String pkg,label;
        final boolean system,blocked;
        final int count;
        App(String p,String l,boolean s,int n){this(p,l,s,n,false);}
        App(String p,String l,boolean s,int n,boolean b){pkg=p;label=l;system=s;count=n;blocked=b;}
        boolean active(){return count>0||blocked;}
    }
    static List<App> sorted(List<App> apps,boolean system,String query) {
        String q=query==null?"":query.trim().toLowerCase(Locale.ROOT);
        List<App> list=new ArrayList<>();
        for(App a:apps)if((system||!a.system||a.active())
                &&(a.label.toLowerCase(Locale.ROOT).contains(q)||a.pkg.toLowerCase(Locale.ROOT).contains(q)))list.add(a);
        java.text.Collator collator=java.text.Collator.getInstance(Locale.SIMPLIFIED_CHINESE);
        list.sort((a,b)->{
            int e=Boolean.compare(b.active(),a.active());if(e!=0)return e;
            int name=collator.compare(a.label,b.label);return name!=0?name:a.pkg.compareTo(b.pkg);
        });
        return list;
    }
}
