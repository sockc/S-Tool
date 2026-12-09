package com.sockc.unicomhook;
import java.lang.ref.WeakReference;

/** Observe only the SDK's own displayed/reward/hidden lifecycle for the exact ad object. */
final class MaxRewardSession {
    private WeakReference<Object> ad=new WeakReference<>(null), listener=new WeakReference<>(null);
    private long start;
    private boolean earned, active, ambiguous;
    synchronized boolean active(long now){
        if(active&&(now<start||now-start>RewardedAdSession.MAX_MS)){clear();return false;}
        return active;
    }
    synchronized boolean displayed(Object a,Object l,long now){
        if(a==null||l==null)return false;
        if(active(now)){
            if(ad.get()==a&&listener.get()==l)return false;
            ambiguous=true;return false;
        }
        ad=new WeakReference<>(a);listener=new WeakReference<>(l);start=now;active=true;earned=false;ambiguous=false;return true;
    }
    synchronized boolean reward(Object a,Object l,long now){
        if(!active(now)||ambiguous||earned||ad.get()!=a||listener.get()!=l||a==null||l==null)return false;
        earned=true;return true;
    }
    synchronized boolean hidden(Object a,Object l,long now){
        if(!active(now)||ambiguous||ad.get()!=a||listener.get()!=l||a==null||l==null)return false;
        clear();return true;
    }
    private void clear(){active=false;earned=false;ambiguous=false;ad.clear();listener.clear();}
}
