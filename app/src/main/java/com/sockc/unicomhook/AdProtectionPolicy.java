package com.sockc.unicomhook;

/** No automatic close in an unclassified SDK fullscreen window. */
final class AdProtectionPolicy {
    static boolean protect(boolean observedReward,boolean googleWindow,boolean ordinarySession,boolean identifiedOrdinaryWindow){
        return observedReward||(googleWindow&&(!ordinarySession||!identifiedOrdinaryWindow));
    }
    static String runtimeStatus(boolean configured,boolean scope,boolean connected,long injected,int matched,int unsupported,int processed){
        if(!configured)return "未配置";
        if(!connected)return "已配置 · LSPosed 未连接";
        if(!scope)return "已配置 · 待 Scope";
        if(injected<=0)return "已授权 · 尚无注入记录";
        if(processed>0)return "今日有处理记录";
        if(matched>0&&unsupported>0)return "今日部分接口匹配";
        if(matched>0)return "今日接口匹配 · 尚无处理记录";
        if(unsupported>0)return "今日有不兼容记录";
        return "已有注入记录 · 等待运行诊断";
    }
}
