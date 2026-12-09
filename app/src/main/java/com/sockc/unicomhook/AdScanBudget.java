package com.sockc.unicomhook;
/** A finite scan window, with at most one scheduled runnable at a time. */
final class AdScanBudget {
    private final long start,duration,gap;
    private final int max;
    private int scans;private long last=-1;private boolean cancelled;
    AdScanBudget(long start,long duration,long gap,int max){
        if(start<0||duration<=0||gap<=0||max<=0)throw new IllegalArgumentException();
        this.start=start;this.duration=duration;this.gap=gap;this.max=max;
    }
    boolean active(long now){return !cancelled&&now>=start&&now-start<=duration&&scans<max;}
    boolean claim(long now){if(!active(now)||(last>=0&&now-last<gap))return false;last=now;scans++;return true;}
    void cancel(){cancelled=true;}
    int scans(){return scans;}
    static boolean validClick(boolean main,boolean attached,boolean shown,boolean enabled,boolean clickable,boolean visibleBounds){
        return main&&attached&&shown&&enabled&&clickable&&visibleBounds;
    }
}
