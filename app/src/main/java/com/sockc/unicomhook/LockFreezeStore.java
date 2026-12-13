package com.sockc.unicomhook;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;

/** Private per-installation opt-in, independent from Hook config and templates. */
final class LockFreezeStore {
    private static final String PREFIX="app:";
    private final SharedPreferences prefs;
    LockFreezeStore(Context c){prefs=c.getSharedPreferences("s_tool_lock_freeze_v1",Context.MODE_PRIVATE);}
    int delay(){int n=prefs.getInt("delay",LockFreezePolicy.DEFAULT_SECONDS);return LockFreezePolicy.validDelay(n)?n:LockFreezePolicy.DEFAULT_SECONDS;}
    boolean delay(int n){return LockFreezePolicy.validDelay(n)&&prefs.edit().putInt("delay",n).commit();}
    boolean recheck(){return prefs.getBoolean("strict_recheck",false);}
    boolean recheck(boolean on){return prefs.edit().putBoolean("strict_recheck",on).commit();}
    private static String identity(RootFreeze.Target t){return t.uid+":"+t.installedAt;}
    LockFreezePolicy.Rule rule(RootFreeze.Target t){
        if(t==null)return null;
        try{
            LockFreezePolicy.Rule rule=LockFreezePolicy.Rule.decode(prefs.getString(PREFIX+t.pkg,null));
            return identity(t).equals(rule.identity)?rule:null;
        }catch(Exception e){return null;}
    }
    boolean selected(RootFreeze.Target t){return rule(t)!=null;}
    Map<String,LockFreezePolicy.Rule> rules(){
        Map<String,LockFreezePolicy.Rule> out=new TreeMap<>();
        for(Map.Entry<String,String> e:snapshot().entrySet()){
            try{out.put(e.getKey(),LockFreezePolicy.Rule.decode(e.getValue()));}catch(IllegalArgumentException ignored){}
        }
        return out;
    }
    Map<String,String> snapshot(){
        Map<String,String> out=new TreeMap<>();
        for(Map.Entry<String,?> entry:prefs.getAll().entrySet()){
            String key=entry.getKey();
            if(key.startsWith(PREFIX)&&entry.getValue() instanceof String&&AppConfigPolicy.validPackage(key.substring(PREFIX.length())))
                out.put(key.substring(PREFIX.length()),(String)entry.getValue());
        }
        return out;
    }
    boolean set(Context c,RootFreeze.Target t,boolean on){
        if(t==null)return false;
        String key=PREFIX+t.pkg;
        if(!on)return prefs.edit().remove(key).commit();
        if(!t.same(RootFreeze.resolve(c,t.pkg)))return false;
        Map<String,String> rows=snapshot();
        if(!rows.containsKey(t.pkg)&&rows.size()>=LockFreezePolicy.MAX_APPS)return false;
        return prefs.edit().putString(key,new LockFreezePolicy.Rule(identity(t),0,false).encode()).commit();
    }
    /** Apply only explicit changed rows in one commit; keep untouched independent settings. */
    synchronized boolean batch(Context c,Map<RootFreeze.Target,Boolean> changes){
        Map<String,String> before=snapshot(),after=new TreeMap<>(before);
        for(Map.Entry<RootFreeze.Target,Boolean> change:changes.entrySet()){
            RootFreeze.Target t=change.getKey();
            if(t==null||change.getValue()==null)return false;
            if(change.getValue()){
                if(!t.same(RootFreeze.resolve(c,t.pkg)))return false;
                if(!selected(t))after.put(t.pkg,new LockFreezePolicy.Rule(identity(t),0,false).encode());
            }else if(selected(t))after.remove(t.pkg);
        }
        if(after.size()>LockFreezePolicy.MAX_APPS)return false;
        SharedPreferences.Editor edit=prefs.edit();
        for(String pkg:before.keySet())if(!after.containsKey(pkg))edit.remove(PREFIX+pkg);
        for(Map.Entry<String,String> entry:after.entrySet())
            if(!entry.getValue().equals(before.get(entry.getKey())))edit.putString(PREFIX+entry.getKey(),entry.getValue());
        return edit.commit();
    }
    boolean configure(Context c,RootFreeze.Target t,int delay,boolean strict){
        if(!t.same(RootFreeze.resolve(c,t.pkg))||!selected(t))return false;
        return prefs.edit().putString(PREFIX+t.pkg,new LockFreezePolicy.Rule(identity(t),delay,strict).encode()).commit();
    }
    boolean matches(RootFreeze.Target t,LockFreezePolicy.Rule expected){return expected!=null&&expected.equals(rule(t));}
}
