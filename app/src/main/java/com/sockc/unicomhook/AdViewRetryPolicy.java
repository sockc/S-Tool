package com.sockc.unicomhook;
/** A small bounded retry sequence shared by SDK-owned native ad views. */
final class AdViewRetryPolicy {
    private static final long[] DELAYS={250,750,1500,3000};
    static int count(){return DELAYS.length;}
    static long delay(int step){if(step<0||step>=DELAYS.length)throw new IllegalArgumentException();return step==0?DELAYS[0]:DELAYS[step]-DELAYS[step-1];}
    static boolean mayHide(boolean identified,boolean attached,boolean visible,boolean fullScreen,boolean rewarded){
        return identified&&attached&&visible&&!fullScreen&&!rewarded;
    }
}
