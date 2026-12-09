package com.sockc.unicomhook;

import android.os.SystemClock;
import android.view.View;
import java.util.WeakHashMap;

/** Coalesce native close clicks from the independent UI scanners. */
final class NativeCloseGuard {
    private static final WeakHashMap<View,Long> recent = new WeakHashMap<>();
    static boolean click(View view) {
        if(RewardedAdEngine.ordinaryProtected()||OrdinaryAdEngine.active())return false;
        return nativeClick(view);
    }
    static boolean rewardClose(View view){return nativeClick(view);}
    private static boolean nativeClick(View view) {
        if(view==null || !view.isShown() || !view.isEnabled() || !view.isClickable()) return false;
        long now=SystemClock.elapsedRealtime();
        synchronized(recent) {
            Long last=recent.get(view);
            if(last!=null&&now-last<900) return false;
            recent.put(view,now);
        }
        try { return view.performClick(); } catch(Throwable ignored) { return false; }
    }
}
