package com.sockc.unicomhook;
import java.util.*;

/** Only bounded, spaced checks on the original application loader. */
final class AdLateProbePolicy {
    private static final long MIN_GAP=10000;
    private static final int MAX=3;
    private long last;
    private int attempts;
    private final Set<String> known=new HashSet<>();
    AdLateProbePolicy(long now){last=now;}
    synchronized boolean due(long now){
        if(attempts>=MAX||now<last||now-last<MIN_GAP)return false;
        last=now;attempts++;return true;
    }
    synchronized boolean mark(String sdk){return AdSdkDetector.known(sdk)&&known.add(sdk);}
    synchronized boolean seen(String sdk){return known.contains(sdk);}
    synchronized int attempts(){return attempts;}
}
