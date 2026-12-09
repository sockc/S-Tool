package com.sockc.unicomhook;

/** Process-local session. A reward event is evidence of SDK callback, not of server credit. */
final class RewardedAdSession {
    static final long MAX_MS=180000, CLOSE_MS=12000;
    private long sequence, started, rewardAt;
    private java.lang.ref.WeakReference<Object> listener=new java.lang.ref.WeakReference<>(null), window=new java.lang.ref.WeakReference<>(null);
    private boolean active, earned, attempted, ambiguous, bound;
    synchronized long start(Object ad,Object callback,long now){
        boolean overlap=active(now);
        sequence++;listener=new java.lang.ref.WeakReference<>(callback);window=new java.lang.ref.WeakReference<>(null);started=now;
        rewardAt=0;active=true;earned=false;attempted=false;bound=false;ambiguous=overlap||ad==null||callback==null;
        return sequence;
    }
    synchronized boolean active(long now){
        if(active&&(now<started||now-started>MAX_MS)){clear();return false;}
        return active;
    }
    synchronized long current(long now){return active(now)?sequence:0;}
    synchronized boolean bindWindow(long token,Object w,long now){
        if(!active(now)||token!=sequence||w==null)return false;
        if(bound&&window.get()!=w){ambiguous=true;return false;}bound=true;window=new java.lang.ref.WeakReference<>(w);return true;
    }
    synchronized boolean reward(long token,Object callback,long now){
        if(!active(now)||token!=sequence||callback==null||listener.get()!=callback||ambiguous||earned)return false;
        earned=true;rewardAt=now;return true;
    }
    synchronized boolean canClose(long token,Object w,long now){
        return active(now)&&token==sequence&&!ambiguous&&earned&&!attempted&&window.get()==w&&w!=null
                &&now>=rewardAt&&now-rewardAt<=CLOSE_MS;
    }
    synchronized boolean claimClose(long token,Object w,long now){
        if(!canClose(token,w,now))return false;attempted=true;return true;
    }
    synchronized boolean ownsWindow(long token,Object w,long now){return active(now)&&token==sequence&&window.get()==w&&w!=null;}
    synchronized boolean hasReward(long token,long now){return active(now)&&token==sequence&&earned&&!ambiguous;}
    synchronized void invalidate(long token){if(sequence==token)ambiguous=true;}
    synchronized void end(long token){if(sequence==token)clear();}
    private void clear(){active=false;listener.clear();window.clear();earned=false;attempted=false;ambiguous=false;bound=false;}
}
