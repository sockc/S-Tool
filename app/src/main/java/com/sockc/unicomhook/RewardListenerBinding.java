package com.sockc.unicomhook;
import java.lang.ref.WeakReference;

/** A callback without an ad argument is accepted only while uniquely bound. */
final class RewardListenerBinding {
    private final WeakIdentityRegistry<WeakReference<Object>> entries;
    RewardListenerBinding(int limit){entries=new WeakIdentityRegistry<>(limit);}
    synchronized boolean bind(Object listener,Object ad){
        if(listener==null||ad==null)return false;
        WeakReference<Object> old=entries.get(listener);
        if(old!=null){
            if(old.get()==ad)return true;
            old.clear(); // ambiguity is permanent for this live listener
            return false;
        }
        return entries.add(listener,new WeakReference<>(ad));
    }
    synchronized Object owner(Object listener){
        WeakReference<Object> ref=entries.get(listener);return ref==null?null:ref.get();
    }
}
