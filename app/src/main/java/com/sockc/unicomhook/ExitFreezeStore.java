package com.sockc.unicomhook;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;

/** Independent opt-in for exit freeze; installation identity prevents stale package reuse. */
final class ExitFreezeStore {
    private final SharedPreferences prefs;
    ExitFreezeStore(Context c){prefs=c.getSharedPreferences("s_tool_exit_freeze_v1",Context.MODE_PRIVATE);}
    private static String identity(RootFreeze.Target t){return t.uid+":"+t.installedAt;}
    Map<String,LockFreezePolicy.Rule> rules(){
        Map<String,LockFreezePolicy.Rule> out=new TreeMap<>();
        for(Map.Entry<String,?> e:prefs.getAll().entrySet()){
            if(!AppConfigPolicy.validPackage(e.getKey())||!(e.getValue() instanceof String))continue;
            try{LockFreezePolicy.Rule rule=LockFreezePolicy.Rule.decode((String)e.getValue());
                if(!rule.strict&&rule.delay!=0)out.put(e.getKey(),rule);
            }catch(IllegalArgumentException ignored){}
        }
        return out;
    }
    LockFreezePolicy.Rule rule(RootFreeze.Target t){
        if(t==null)return null;
        try{
            LockFreezePolicy.Rule r=LockFreezePolicy.Rule.decode(prefs.getString(t.pkg,null));
            return !r.strict&&r.delay!=0&&identity(t).equals(r.identity)?r:null;
        }catch(Exception e){return null;}
    }
    boolean matches(RootFreeze.Target t,LockFreezePolicy.Rule expected){return expected!=null&&expected.equals(rule(t));}
    boolean set(Context c,RootFreeze.Target t,int seconds){
        if(t==null)return false;
        if(seconds==0)return prefs.edit().remove(t.pkg).commit();
        if(!LockFreezePolicy.validDelay(seconds)||!t.same(RootFreeze.resolve(c,t.pkg)))return false;
        Map<String,LockFreezePolicy.Rule> rows=rules();
        if(!rows.containsKey(t.pkg)&&rows.size()>=LockFreezePolicy.MAX_APPS)return false;
        return prefs.edit().putString(t.pkg,new LockFreezePolicy.Rule(identity(t),seconds,false).encode()).commit();
    }
}
