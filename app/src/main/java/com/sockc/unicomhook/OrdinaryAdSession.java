package com.sockc.unicomhook;
import java.lang.ref.WeakReference;

/** Separate from rewarded sessions. No timing bypass; require real show and a new SDK window. */
final class OrdinaryAdSession {
    static final long LIMIT=20000L;
    private WeakReference<Object> callback=new WeakReference<>(null), host=new WeakReference<>(null), window=new WeakReference<>(null);
    private long seq,started;
    private boolean active,shown,bound,claimed,ambiguous,userInput;
    synchronized boolean active(long now){
        if(active&&(now<started||now-started>LIMIT)){clear();return false;}return active;
    }
    synchronized long start(Object cb,Object source,long now){
        boolean overlap=active(now);seq++;started=now;active=true;shown=false;bound=false;claimed=false;userInput=false;
        ambiguous=overlap||cb==null||source==null;callback=new WeakReference<>(cb);host=new WeakReference<>(source);window=new WeakReference<>(null);return seq;
    }
    synchronized long current(long now){return active(now)?seq:0;}
    synchronized boolean shown(long t,Object cb,long now){
        if(!matches(t,cb,now)||ambiguous||shown)return false;shown=true;return true;
    }
    synchronized boolean bind(long t,Object w,long now){
        if(!active(now)||t!=seq||ambiguous||w==null||w==host.get())return false;
        if(bound&&window.get()!=w){ambiguous=true;return false;}
        bound=true;window=new WeakReference<>(w);return true;
    }
    synchronized boolean eligible(long t,Object w,long now){
        return active(now)&&t==seq&&!ambiguous&&shown&&bound&&!claimed&&!userInput&&w!=null&&window.get()==w;
    }
    synchronized void userInput(Object w,long now){if(active(now)&&bound&&window.get()==w)userInput=true;}
    synchronized boolean observedWindow(Object w,long now){
        return active(now)&&!ambiguous&&shown&&bound&&w!=null&&window.get()==w;
    }
    synchronized boolean closeClaimed(Object w,long now){return observedWindow(w,now)&&claimed&&!userInput;}
    synchronized boolean navigationAllowed(Object w,long now){
        return active(now)&&!ambiguous&&shown&&bound&&!userInput&&w!=null&&window.get()==w;
    }
    synchronized boolean claim(long t,Object w,long now){if(!eligible(t,w,now))return false;claimed=true;return true;}
    synchronized boolean dismissed(long t,Object cb,long now){
        if(!matches(t,cb,now)||ambiguous)return false;boolean result=claimed;clear();return result;
    }
    synchronized boolean owns(long t,Object w,long now){return active(now)&&seq==t&&w!=null&&window.get()==w;}
    synchronized void invalidate(long t){if(seq==t)ambiguous=true;}
    synchronized void externalClick(long t,Object cb,long now){if(matches(t,cb,now))ambiguous=true;}
    synchronized void leaveWindow(long t,Object next,long now){
        if(!active(now)||t!=seq)return;
        if(bound&&next!=window.get()){userInput=true;if(!claimed)ambiguous=true;}
    }
    synchronized void end(long t){if(seq==t)clear();}
    private boolean matches(long t,Object cb,long now){return active(now)&&seq==t&&cb!=null&&callback.get()==cb;}
    private void clear(){active=false;shown=false;bound=false;claimed=false;ambiguous=false;userInput=false;callback.clear();host.clear();window.clear();}
}
