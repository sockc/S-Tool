package com.sockc.unicomhook;
import java.util.*;

/** Bounded transport, with no new event payload or user data. */
final class AdEventBatch {
    static final int MAX_ROWS=32, MAX_COUNT=10000, MAX_PENDING=256;
    interface Validator { boolean allowed(String feature,String event); }
    static final class Row {
        final String feature,event;final int count;
        Row(String f,String e,int n){feature=f;event=e;count=n;}
    }
    static boolean valid(List<Row> rows,Validator validator){
        if(rows==null||rows.isEmpty()||rows.size()>MAX_ROWS||validator==null)return false;
        Set<String> seen=new HashSet<>();
        for(Row r:rows){
            if(r==null||r.feature==null||r.event==null||r.count<=0||r.count>MAX_COUNT
                ||!validator.allowed(r.feature,r.event)||!seen.add(r.feature+"|"+r.event))return false;
        }
        return true;
    }
    static void add(Map<String,Integer> pending,String feature,String event,int n){
        if(n<=0)return;String key=feature+"|"+event;
        if(!pending.containsKey(key)&&pending.size()>=MAX_PENDING)return;
        int sum=(int)Math.min(MAX_COUNT,(long)pending.getOrDefault(key,0)+n);
        // LinkedHashMap order reflects the last observation, so conflicting
        // compatible/unsupported events retain their chronological meaning.
        pending.remove(key);pending.put(key,sum);
    }
    static List<List<Row>> chunks(Map<String,Integer> source){
        List<List<Row>> out=new ArrayList<>();List<Row> rows=new ArrayList<>();
        for(Map.Entry<String,Integer> e:source.entrySet()){
            int split=e.getKey().indexOf('|');if(split<=0)continue;
            if(rows.size()==MAX_ROWS){out.add(rows);rows=new ArrayList<>();}
            rows.add(new Row(e.getKey().substring(0,split),e.getKey().substring(split+1),e.getValue()));
        }
        if(!rows.isEmpty())out.add(rows);return out;
    }
    static int sum(int previous,int increment){return (int)Math.min(Integer.MAX_VALUE,(long)Math.max(0,previous)+Math.max(0,increment));}
}
