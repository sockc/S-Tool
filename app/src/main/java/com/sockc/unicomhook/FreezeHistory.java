package com.sockc.unicomhook;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.util.*;

/** Bounded, installation-scoped observations, not a claim about actual process lifetime. */
final class FreezeHistory {
    private static final int MAX_ROWS=100;
    private static final String PREF="s_tool_freeze_history_v1";
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
    private static String identity(RootFreeze.Target t){return t.uid+":"+t.installedAt;}
    static final class Row {
        String state="UNKNOWN";
        long observedAt,confirmedStops,observedRestarts,lastStopAt;
    }
    private static Row read(SharedPreferences p,RootFreeze.Target t){
        Row out=new Row();
        try{
            JSONObject json=new JSONObject(p.getString(t.pkg,"{}"));
            if(!identity(t).equals(json.optString("identity")))return out;
            out.state=json.optString("state","UNKNOWN");
            out.observedAt=json.optLong("observedAt",0);
            out.confirmedStops=Math.max(0,json.optLong("confirmedStops",0));
            out.observedRestarts=Math.max(0,json.optLong("observedRestarts",0));
            out.lastStopAt=json.optLong("lastStopAt",0);
        }catch(Exception ignored){}
        return out;
    }
    static synchronized Row read(Context c,RootFreeze.Target t){return read(prefs(c),t);}
    static synchronized void observe(Context c,RootFreeze.Target t,FreezePolicy.State state,boolean performedStop){
        if(state==FreezePolicy.State.UNKNOWN)return;
        try{
            SharedPreferences p=prefs(c);Row r=read(p,t);
            if(FreezePolicy.State.STOPPED.name().equals(r.state)&&state==FreezePolicy.State.NOT_STOPPED)
                r.observedRestarts++;
            if(performedStop&&state==FreezePolicy.State.STOPPED){r.confirmedStops++;r.lastStopAt=System.currentTimeMillis();}
            r.state=state.name();r.observedAt=System.currentTimeMillis();
            JSONObject json=new JSONObject().put("identity",identity(t)).put("state",r.state).put("observedAt",r.observedAt)
                    .put("confirmedStops",r.confirmedStops).put("observedRestarts",r.observedRestarts).put("lastStopAt",r.lastStopAt);
            SharedPreferences.Editor edit=p.edit().putString(t.pkg,json.toString());
            Map<String,?> all=p.getAll();
            if(all.size()>=MAX_ROWS&&!all.containsKey(t.pkg)){
                String oldest=null;long timestamp=Long.MAX_VALUE;
                for(Map.Entry<String,?> entry:all.entrySet()){
                    long when=0;
                    try{when=new JSONObject(String.valueOf(entry.getValue())).optLong("observedAt",0);}catch(Exception ignored){}
                    if(when<timestamp){timestamp=when;oldest=entry.getKey();}
                }
                if(oldest!=null)edit.remove(oldest);
            }
            edit.apply();
        }catch(Exception ignored){/* statistics must not change stop outcome */}
    }
    static String describe(Context c,RootFreeze.Target t){
        Row r=read(c,t);
        if(r.observedAt<=0)return "暂无核验记录";
        return "确认冻结 "+r.confirmedStops+" 次 · 检测到停止状态解除 "+r.observedRestarts+" 次\n最近核验："+
                java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT).format(new Date(r.observedAt))
                +"\n状态解除可能来自用户启动或其他唤醒，不能据此判断原因。";
    }
}
