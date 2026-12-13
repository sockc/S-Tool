package com.sockc.unicomhook;

import java.util.*;

/** Exact source and provider pairs observed on the owner's device. No wildcard rules. */
final class ProviderWakePilotPolicy {
    static final String TARGET="com.facebook.katana";
    static final String SPOTIFY="com.spotify.music", EDGE="com.microsoft.emmx", META="com.facebook.appmanager";
    private ProviderWakePilotPolicy(){}
    static String component(String source){
        if(SPOTIFY.equals(source))return "com.facebook.platform.common.provider.PlatformProviderBase";
        if(EDGE.equals(source))return "com.facebook.katana.provider.AttributionIdProvider";
        if(META.equals(source))return "com.facebook.fdidlite.FDIDLiteProvider";
        return null;
    }
    static boolean validAuthority(String authority){
        return authority!=null&&authority.length()<=200&&authority.matches("[A-Za-z0-9_.-]+")
                &&!"com.sockc.unicomhook.config".equals(authority);
    }
    static boolean match(String source,String target,String provider,String authority){
        String expected=component(source);
        return expected!=null&&TARGET.equals(target)&&expected.equals(provider)&&validAuthority(authority);
    }
    static boolean block(boolean enabled,boolean sameUser,boolean targetKnown,boolean stopped,
                         boolean exactMatch,boolean sourceVerified){
        return enabled&&sameUser&&targetKnown&&stopped&&exactMatch&&sourceVerified;
    }
    static boolean validCaller(String[] packages,String source){
        return component(source)!=null&&packages!=null&&packages.length==1&&source.equals(packages[0]);
    }
}
