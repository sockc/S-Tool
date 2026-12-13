package com.sockc.unicomhook;

import java.util.*;

/** One execution per screen-off cycle. Monotonic time; no repeated stopping. */
final class LockFreezePolicy {
    static final int DEFAULT_SECONDS=60,MAX_APPS=20;
    static final int[] DELAYS={15,30,60,120,300};
    private LockFreezePolicy(){}
    static boolean validDelay(int seconds){for(int n:DELAYS)if(n==seconds)return true;return false;}
    static boolean due(long deadline,long now,boolean interactive,boolean locked){
        return deadline>0&&now>=deadline&&!interactive&&locked;
    }
    // AOSP am get-uid-state output: "<number> (<PROCESS_STATE suffix>)".
    // A missing/unknown or active service state is never assumed to be safe.
    static boolean quietUid(String output){
        if(output==null)return false;
        String s=output.trim();
        return s.matches("[0-9]+ \\((CACHED_ACTIVITY|CACHED_ACTIVITY_CLIENT|CACHED_RECENT|CACHED_EMPTY|NONEXISTENT|LAST_ACTIVITY)\\)");
    }
    static boolean eligibleUid(String output,boolean strict){
        return quietUid(output)||strict&&output!=null&&output.trim().matches("[0-9]+ \\(SERVICE\\)");
    }
    static final class Rule {
        final String identity;final int delay;final boolean strict;
        Rule(String identity,int delay,boolean strict){
            if(identity==null||!identity.matches("[0-9]+:[1-9][0-9]*")||delay!=0&&!validDelay(delay))
                throw new IllegalArgumentException("invalid lock rule");
            this.identity=identity;this.delay=delay;this.strict=strict;
        }
        static Rule decode(String value){
            if(value==null)throw new IllegalArgumentException("missing rule");
            String[] p=value.split(";",-1);
            if(p.length==1)return new Rule(p[0],0,false); // RC2 compatibility
            if(p.length!=3||!p[1].matches("[0-9]{1,3}")||!p[2].matches("[01]"))throw new IllegalArgumentException("invalid rule");
            return new Rule(p[0],Integer.parseInt(p[1]),"1".equals(p[2]));
        }
        String encode(){return identity+";"+delay+";"+(strict?"1":"0");}
        int seconds(int defaultDelay){return delay==0?defaultDelay:delay;}
        @Override public boolean equals(Object other){return other instanceof Rule&&encode().equals(((Rule)other).encode());}
        @Override public int hashCode(){return encode().hashCode();}
    }
    static SortedMap<Integer,Map<String,Rule>> groups(Map<String,Rule> rules,int defaultDelay){
        if(!validDelay(defaultDelay)||rules.size()>MAX_APPS)throw new IllegalArgumentException("invalid lock plan");
        SortedMap<Integer,Map<String,Rule>> groups=new TreeMap<>();
        for(Map.Entry<String,Rule> item:rules.entrySet())
            groups.computeIfAbsent(item.getValue().seconds(defaultDelay),k->new TreeMap<>()).put(item.getKey(),item.getValue());
        return groups;
    }
    static final class Cycle {
        private long generation,deadline;
        private boolean consumed;
        synchronized long arm(long now,int seconds){
            if(!validDelay(seconds)||now<0)throw new IllegalArgumentException("invalid delay");
            generation++;deadline=now+seconds*1000L;consumed=false;return generation;
        }
        synchronized void cancel(){generation++;deadline=0;consumed=true;}
        synchronized long deadline(){return deadline;}
        synchronized boolean pendingDue(long token,long now){return token==generation&&!consumed&&deadline>0&&now>=deadline;}
        synchronized boolean claim(long token,long now,boolean interactive,boolean locked){
            if(token!=generation||consumed||!due(deadline,now,interactive,locked))return false;
            consumed=true;return true;
        }
        synchronized boolean current(long token){return token==generation&&consumed&&deadline>0;}
    }
}
