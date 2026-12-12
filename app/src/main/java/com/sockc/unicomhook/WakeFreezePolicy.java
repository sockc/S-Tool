package com.sockc.unicomhook;

import java.util.*;

/** One optional recheck of confirmed stopped strict targets per screen-off cycle.
 * A cleared stopped flag alone does not establish a running process or its cause. */
final class WakeFreezePolicy {
    static final int DELAY_SECONDS=120;
    private WakeFreezePolicy(){}
    static boolean candidate(LockFreezePolicy.Rule rule,FreezePolicy.State state){
        return rule!=null&&rule.strict&&state==FreezePolicy.State.STOPPED;
    }
    static String uidLabel(String output){
        if(output==null)return "UNKNOWN";
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("[0-9]+ \\(([A-Z_]{1,40})\\)").matcher(output.trim());
        return m.matches()?m.group(1):"UNKNOWN";
    }
    static boolean retry(FreezePolicy.State state,String uidState){
        return state==FreezePolicy.State.NOT_STOPPED&&uidState!=null
                &&LockFreezePolicy.eligibleUid(uidState,true)
                &&!uidState.trim().endsWith("(NONEXISTENT)");
    }
    static final class Budget {
        private final Map<String,LockFreezePolicy.Rule> targets=new TreeMap<>();
        private boolean used;
        synchronized void remember(String pkg,LockFreezePolicy.Rule rule,FreezePolicy.State state){
            if(!used&&candidate(rule,state)&&targets.size()<LockFreezePolicy.MAX_APPS)targets.put(pkg,rule);
        }
        synchronized Map<String,LockFreezePolicy.Rule> take(){
            if(used)return Collections.emptyMap();
            used=true;Map<String,LockFreezePolicy.Rule> out=new TreeMap<>(targets);targets.clear();return out;
        }
    }
}
