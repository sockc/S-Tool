package com.sockc.unicomhook;
import java.util.*;

/** Explicit current installed-app selection; one atomic preference edit, no unrelated keys. */
final class BatchAdPolicy {
    static final int MAX=40;
    static List<String> validate(Collection<String> selected,Set<String> eligible){
        if(selected==null||eligible==null)throw new IllegalArgumentException("missing selection");
        Set<String> unique=new LinkedHashSet<>();
        for(String pkg:selected){
            if(!eligible.contains(pkg)||OrdinaryAdPreset.capabilities(pkg).isEmpty())throw new IllegalArgumentException("ineligible app");
            unique.add(pkg);
        }
        if(unique.isEmpty()||unique.size()>MAX)throw new IllegalArgumentException("selection count");
        return new ArrayList<>(unique);
    }
    static Map<String,Boolean> changes(Map<String,?> values,Collection<String> selected,Set<String> eligible,boolean on,boolean confirmed){
        List<String> apps=validate(selected,eligible);
        Map<String,Boolean> out=new LinkedHashMap<>();
        for(String pkg:apps)out.putAll(OrdinaryAdPreset.changes(values,pkg,on,confirmed));
        return out;
    }
}
