package com.sockc.unicomhook;

/** Trigger selection is independent from existing installation-scoped target rules. */
final class FreezeModePolicy {
    static final int MANUAL=0,LOCK=1,EXIT=2,SWIPE=4,ALL=7;
    private FreezeModePolicy(){}
    static boolean valid(int mask){return mask>=0&&(mask&~ALL)==0;}
    static int legacy(boolean swipe){return LOCK|EXIT|(swipe?SWIPE:0);}
    static boolean has(int mask,int mode){return valid(mask)&&(mode==LOCK||mode==EXIT||mode==SWIPE)&&(mask&mode)!=0;}
    static int set(int mask,int mode,boolean on){
        if(!valid(mask)||(mode!=LOCK&&mode!=EXIT&&mode!=SWIPE))throw new IllegalArgumentException("invalid trigger");
        return on?mask|mode:mask&~mode;
    }
    static boolean usable(int mask,boolean lockRules,boolean exitRules,boolean usageAccess){
        return has(mask,LOCK)&&lockRules||has(mask,EXIT)&&exitRules&&usageAccess
                ||has(mask,SWIPE)&&(lockRules||exitRules)&&usageAccess;
    }
    static String label(int mask){
        if(mask==MANUAL)return "仅手动";
        if(mask==SWIPE)return "轻量 · 仅划卡";
        if(mask==LOCK)return "轻量 · 仅锁屏";
        if(mask==(LOCK|SWIPE))return "轻量 · 划卡及锁屏";
        if(has(mask,EXIT))return "智能 · 含退出检测";
        return "自定义";
    }
}
