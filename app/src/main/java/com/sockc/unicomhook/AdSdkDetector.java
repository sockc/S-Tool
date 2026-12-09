package com.sockc.unicomhook;

/** Presence of a class is detection only, never proof that a runtime hook works. */
final class AdSdkDetector {
    static final String[][] SDK={
        {"admob","Google AdMob","com.google.android.gms.ads.rewarded.RewardedAd","com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAd","com.google.android.gms.ads.interstitial.InterstitialAd","com.google.android.gms.ads.appopen.AppOpenAd","com.google.android.gms.ads.AdView","com.google.android.gms.ads.nativead.NativeAdView","com.google.android.libraries.ads.mobile.sdk.nativead.NativeAdView"},
        {"pangle","穿山甲 / Pangle","com.bytedance.sdk.openadsdk.TTRewardVideoAd","com.bytedance.sdk.openadsdk.TTNativeExpressAd","com.bytedance.sdk.openadsdk.api.reward.PAGRewardedAd","com.bytedance.sdk.openadsdk.api.banner.PAGBannerAd"},
        {"gdt","腾讯优量汇","com.qq.e.ads.rewardvideo.RewardVideoAD","com.qq.e.ads.banner2.UnifiedBannerView"},
        {"ks","快手联盟","com.kwad.sdk.api.KsRewardVideoAd","com.kwad.sdk.api.KsFeedAd"},
        {"max","AppLovin MAX","com.applovin.mediation.ads.MaxRewardedAd","com.applovin.mediation.ads.MaxAdView"},
        {"unity","Unity Ads","com.unity3d.ads.UnityAds"},
        {"ironsource","ironSource / LevelPlay","com.ironsource.mediationsdk.IronSource","com.unity3d.mediation.LevelPlayRewardedAd"},
        {"baidu","百度百青藤","com.baidu.mobads.sdk.api.RewardVideoAd"}
    };
    static Class<?> find(ClassLoader loader,String name){
        try{return Class.forName(name,false,loader);}catch(Throwable ignored){return null;}
    }
    static boolean known(String id){for(String[] sdk:SDK)if(sdk[0].equals(id))return true;return false;}
    static boolean detected(ClassLoader loader,String[] sdk){
        for(int i=2;i<sdk.length;i++)if(find(loader,sdk[i])!=null)return true;return false;
    }
}
