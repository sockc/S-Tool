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
    private static String identity(RootFreeze.Target t){return t.uid+":"+t.installedAt;}
    boolean selected(RootFreeze.Target t){return t!=null&&identity(t).equals(prefs.getString(PREFIX+t.pkg,null));}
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
        return prefs.edit().putString(key,identity(t)).commit();
    }
    boolean matches(RootFreeze.Target t,String expected){return expected!=null&&identity(t).equals(expected)&&selected(t);}
}
