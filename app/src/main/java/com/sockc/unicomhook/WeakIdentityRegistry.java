package com.sockc.unicomhook;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Bounded weak keys, identity rather than app-defined equals/hashCode. Never evicts live keys. */
final class WeakIdentityRegistry<V> {
    private static final class Entry<V>{
        final WeakReference<Object> key; final V value;
        Entry(Object k,V v){key=new WeakReference<>(k);value=v;}
    }
    private final int limit;
    private final List<Entry<V>> entries=new ArrayList<>();
    WeakIdentityRegistry(int n){if(n<=0)throw new IllegalArgumentException();limit=n;}
    private void prune(){for(Iterator<Entry<V>> it=entries.iterator();it.hasNext();)if(it.next().key.get()==null)it.remove();}
    synchronized V get(Object key){if(key==null)return null;prune();for(Entry<V> e:entries)if(e.key.get()==key)return e.value;return null;}
    synchronized boolean add(Object key,V value){
        if(key==null||value==null)return false;prune();
        for(Entry<V> e:entries)if(e.key.get()==key)return false;
        if(entries.size()>=limit)return false;
        entries.add(new Entry<>(key,value));return true;
    }
    synchronized int size(){prune();return entries.size();}
}
