package com.sockc.unicomhook;
import java.lang.ref.WeakReference;
/** Distinguish load formats sharing the same TTNativeExpressAd class. */
final class ExpressAdIdentity {
    static final int NONE=0,BANNER=1,FEED=2;
    private static final class Load { final int format; boolean invalid; Load(int f){format=f;} }
    private static final class Ad { final WeakReference<Object> listener; final int format; boolean invalid; Ad(Object l,int f){listener=new WeakReference<>(l);format=f;} }
    private final WeakIdentityRegistry<Load> loads=new WeakIdentityRegistry<>(256);
    private final WeakIdentityRegistry<Ad> ads=new WeakIdentityRegistry<>(256);
    static int format(String method){return "loadBannerExpressAd".equals(method)?BANNER:"loadNativeExpressAd".equals(method)?FEED:NONE;}
    synchronized boolean load(Object listener,int format){
        if(listener==null)return false;
        Load old=loads.get(listener);
        if(old!=null){old.invalid=true;return false;}
        return loads.add(listener,new Load(format))&&format!=NONE;
    }
    synchronized boolean bind(Object listener,Object ad){
        if(ad==null)return false;
        Load l=loads.get(listener);Ad old=ads.get(ad);
        if(l==null||l.invalid||l.format==NONE){if(old!=null)old.invalid=true;return false;}
        if(old!=null){if(old.listener.get()!=listener||old.format!=l.format){old.invalid=true;return false;}return !old.invalid;}
        return ads.add(ad,new Ad(listener,l.format));
    }
    synchronized int formatOf(Object ad){
        Ad a=ads.get(ad);if(a==null||a.invalid)return NONE;
        Load l=loads.get(a.listener.get());return l!=null&&!l.invalid&&l.format==a.format?a.format:NONE;
    }
}
