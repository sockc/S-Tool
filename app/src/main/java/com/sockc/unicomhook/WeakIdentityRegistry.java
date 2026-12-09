package com.sockc.unicomhook;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

/** Bounded weak identity keys; constant-time lookup instead of scanning all tracked objects. */
final class WeakIdentityRegistry<V> {
    private static final class Key extends WeakReference<Object>{
        final int hash;
        Key(Object o,ReferenceQueue<Object> q){super(o,q);hash=System.identityHashCode(o);}
        @Override public int hashCode(){return hash;}
        @Override public boolean equals(Object other){
            if(this==other)return true;
            if(!(other instanceof Key))return false;
            Object a=get(),b=((Key)other).get();
            return a!=null&&a==b;
        }
    }
    private final int limit;
    private final ReferenceQueue<Object> queue=new ReferenceQueue<>();
    private final Map<Key,V> entries=new HashMap<>();
    WeakIdentityRegistry(int n){if(n<=0)throw new IllegalArgumentException();limit=n;}
    private void prune(){Key key;while((key=(Key)queue.poll())!=null)entries.remove(key);}
    synchronized V get(Object key){if(key==null)return null;prune();return entries.get(new Key(key,null));}
    synchronized boolean add(Object key,V value){
        if(key==null||value==null)return false;prune();
        Key lookup=new Key(key,null);
        if(entries.containsKey(lookup)||entries.size()>=limit)return false;
        entries.put(new Key(key,queue),value);return true;
    }
    synchronized int size(){prune();return entries.size();}
}
