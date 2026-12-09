package com.sockc.unicomhook;
import java.util.*;

/** Main-process foreground epochs. Never infer a new launch from Activity switches. */
final class WarmSplashPolicy {
    static final long MIN_BACKGROUND=15000, WINDOW=5000;
    private final List<java.lang.ref.WeakReference<Object>> started=new ArrayList<>();
    private boolean unreliable;
    private int index(Object a){
        for(int i=0;i<started.size();i++)if(started.get(i).get()==a)return i;
        return -1;
    }
    private void prune(){
        if(started.removeIf(ref->ref.get()==null)){unreliable=true;begin=-1;}
    }
    private long background=-1,begin=-1,seq;
    private boolean observed,claimed,blocked;
    synchronized void start(Object a,long now){
        if(a==null)return;prune();if(index(a)>=0)return;
        if(started.size()>=64){unreliable=true;begin=-1;return;}
        if(started.isEmpty()){
            begin=-1;claimed=false;blocked=false;
            if(observed&&background>=0&&now>=background&&now-background>=MIN_BACKGROUND){begin=now;seq++;}
            observed=true;background=-1;
        }
        started.add(new java.lang.ref.WeakReference<>(a));
    }
    synchronized void stop(Object a,long now){
        if(a==null)return;prune();int index=index(a);if(index<0)return;started.remove(index);
        if(started.isEmpty()){background=now;begin=-1;blocked=true;}
    }
    synchronized long token(long now){prune();return !unreliable&&begin>=0&&now>=begin&&now-begin<=WINDOW&&!claimed&&!blocked?seq:0;}
    synchronized boolean claim(long t,long now){if(t==0||token(now)!=t)return false;claimed=true;return true;}
    synchronized void input(){blocked=true;}
    static boolean activity(String pkg,String name){
        if(pkg==null||name==null||!name.startsWith(pkg+"."))return false;
        String simple=name.substring(name.lastIndexOf('.')+1);
        return Arrays.asList("SplashAdActivity","LaunchAdActivity","StartupAdActivity","AppOpenAdActivity","SplashAdvertActivity").contains(simple);
    }
    static boolean close(String text,String description,String id){
        String a=norm(text),b=norm(description),c=norm(id);
        // No countdown, generic skip, resource-only close or inferred coordinates.
        if((!a.isEmpty()&&!label(a))||(!b.isEmpty()&&!label(b)))return false;
        return (label(a)||label(b))&&Arrays.asList("skip_ad","ad_skip","splash_ad_skip","splash_skip","close_ad","ad_close","splash_ad_close","splash_close").contains(c);
    }
    private static boolean label(String s){return Arrays.asList("跳过广告","关闭广告","skip ad","close ad","skip ads").contains(s);}
    private static String norm(String s){return s==null?"":s.trim().toLowerCase(Locale.ROOT);}
    static boolean coldAllowed(boolean dedicatedCold,boolean dedicatedAll){return !dedicatedCold&&!dedicatedAll;}
    static boolean warmAllowed(boolean dedicatedWarm,boolean dedicatedAll){return !dedicatedWarm&&!dedicatedAll;}
}
