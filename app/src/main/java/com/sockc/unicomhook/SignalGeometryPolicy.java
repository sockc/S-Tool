package com.sockc.unicomhook;

/** Only the stacked signal artwork and its concrete layout dimensions shrink. */
final class SignalGeometryPolicy {
    static int compact(int pixels){return Math.max(1,Math.round(pixels*.8f));}
    static int compactLayout(int pixels){return pixels>0?compact(pixels):pixels;}
}
