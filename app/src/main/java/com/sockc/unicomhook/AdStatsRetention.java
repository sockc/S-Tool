package com.sockc.unicomhook;
import java.util.*;
/** Only removes dated counter pairs from the dedicated statistics preference file. */
final class AdStatsRetention {
    static Set<String> expired(Map<String,?> values,int today){
        Set<String> keys=new HashSet<>();
        for(Map.Entry<String,?> e:values.entrySet()){
            String k=e.getKey();if(!k.endsWith(".day")||k.endsWith(".compat.day")||!(e.getValue() instanceof Integer))continue;
            String base=k.substring(0,k.length()-4);int day=(Integer)e.getValue();
            if(day>0&&day<today&&values.get(base) instanceof Integer){keys.add(k);keys.add(base);}
        }
        return keys;
    }
}
