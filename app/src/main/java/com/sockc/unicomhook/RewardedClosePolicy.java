package com.sockc.unicomhook;
import java.util.Locale;

/** Only the SDK-owned fullscreen window and explicit, unambiguous native close labels. */
final class RewardedClosePolicy {
    static boolean googleAdWindow(String name){return "com.google.android.gms.ads.AdActivity".equals(name);}
    static boolean explicitClose(String text,String description,String id){
        String a=norm(text),b=norm(description),c=norm(id);
        if(protectedLabel(a)||protectedLabel(b))return false;
        if(!a.isEmpty()&&!close(a)||!b.isEmpty()&&!close(b))return false;
        return close(a)||close(b)||(a.isEmpty()&&b.isEmpty()&&("close_button".equals(c)||"ad_close_button".equals(c)||"btn_close".equals(c)));
    }
    private static boolean close(String s){return "close".equals(s)||"close ad".equals(s)||"dismiss ad".equals(s)||"关闭".equals(s)||"关闭广告".equals(s)||"×".equals(s)||"✕".equals(s);}
    private static boolean protectedLabel(String s){return s.contains("reward")||s.contains("奖励")||s.contains("download")||s.contains("下载")||s.contains("install")||s.contains("安装")||s.contains("skip")||s.contains("跳过")||s.contains("continue")||s.contains("继续")||s.contains("领取")||s.contains("领取奖励");}
    private static String norm(String s){return s==null?"":s.trim().toLowerCase(Locale.ROOT);}
}
