package com.sockc.unicomhook;
/** Categorize only already verified ordinary-ad launch attempts. No intent mutation. */
final class AdLaunchDiagnosticPolicy {
    enum Kind { NONE, STORE, APK }
    static Kind classify(String action,String uri,boolean verified,boolean explicitComponent,boolean hasSelector){
        if(!verified||explicitComponent||hasSelector||!"android.intent.action.VIEW".equals(action))return Kind.NONE;
        AdNavigationPolicy.Kind k=AdNavigationPolicy.classify(uri,true,true,false,"GET",true,false,false,false);
        return k==AdNavigationPolicy.Kind.STORE?Kind.STORE:k==AdNavigationPolicy.Kind.APK?Kind.APK:Kind.NONE;
    }
    static String event(Kind kind,boolean afterClose){
        if(kind==Kind.NONE)return "";
        if(kind==Kind.STORE)return afterClose?"post_close_store_launch":"native_store_launch";
        return afterClose?"post_close_apk_launch":"native_apk_launch";
    }
}
