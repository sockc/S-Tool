package com.sockc.unicomhook;

public final class NotificationPromptPolicyTest {
    private static int count;
    private static void check(boolean actual,String label) {
        if(!actual)throw new AssertionError(label);count++;
    }
    public static void main(String[] args) {
        String[] prompts={
            "开启消息通知 及时获取订单动态 优惠活动 立即开启",
            "打开通知权限 后续可在设置中关闭 去设置",
            "通知权限未开启 不错过重要消息 立即开启",
            "开启推送 获取最新活动 开启",
            "开启系统通知 及时获取提醒 立即开启",
            "允许接收消息通知 允许",
            "开启消息提醒 订单进度",
            "Enable notifications Stay updated Enable",
            "Turn on push notifications Maybe later",
            "Allow us to send you notifications Allow",
            "開啟訊息通知 立即開啟"
        };
        for(String s:prompts)check(NotificationPromptPolicy.eligible(s,true),s);
        String[] protectedPrompts={
            "开启通知 确认支付 立即开启",
            "开启通知 输入验证码",
            "开启通知 同时申请定位权限",
            "打开通知 申请相机权限",
            "开启推送 麦克风权限",
            "开启通知访问权限 允许",
            "开启通知 读取通知",
            "开启通知 无障碍权限",
            "开启通知 用户协议",
            "开启通知 确认订单",
            "打开通知 通知渠道设置",
            "通知权限已开启 关闭通知权限",
            "Enable notifications and camera permission",
            "Enable notifications notification access",
            "开启通知 隐私政策",
            "您有一条新消息 立即查看",
            "订单已完成 立即查看"
        };
        for(String s:protectedPrompts)check(!NotificationPromptPolicy.eligible(s,true),s);
        check(!NotificationPromptPolicy.eligible("开启通知 及时获取提醒",false),"requires actual positive action");
        String[] positives={"立即开启","去设置","Allow","开启通知","開啟","开启消息提醒","Enable notifications"};
        for(String s:positives)check(NotificationPromptPolicy.positive(s)&&NotificationPromptPolicy.declineRank("btn_close",s)==0,s);
        check(NotificationPromptPolicy.declineRank("","不再提醒")==3,"permanent first");
        check(NotificationPromptPolicy.declineRank("","Don't ask again")==3,"English permanent");
        check(NotificationPromptPolicy.declineRank("","暂不开启")==2,"decline second");
        check(NotificationPromptPolicy.declineRank("","Not now")==2,"English decline");
        check(NotificationPromptPolicy.declineRank("","No thanks")==2,"English no thanks");
        check(NotificationPromptPolicy.declineRank("","以后再说")==2,"later");
        check(NotificationPromptPolicy.declineRank("","×")==1,"icon");
        check(NotificationPromptPolicy.declineRank("notification_prompt_close","")==1,"close id");
        check(NotificationPromptPolicy.declineRank("btn_close","立即领取")==0,"claim not close");
        check(NotificationPromptPolicy.declineRank("btn_close","确认支付")==0,"payment not close");
        check(NotificationPromptPolicy.declineRank("random","")==0,"unknown id");
        check(NotificationPromptPolicy.bannerContainer("notification_guide","LinearLayout"),"named banner");
        check(NotificationPromptPolicy.bannerContainer("","PushGuideView"),"named banner class");
        check(!NotificationPromptPolicy.bannerContainer("home","LinearLayout"),"normal screen");
        check(!FeatureRegistry.defaultEnabled(FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT),"default disabled");
        String key=FeatureRegistry.universalAppKey(FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT,"com.taobao.taobao");
        check(!FeatureRegistry.defaultEnabled(key),"app default disabled");
        check(ConfigScopePolicy.appKeyAllowed(key,new String[]{"com.taobao.taobao"},false),"own uid");
        check(!ConfigScopePolicy.appKeyAllowed(key,new String[]{"com.other.app"},false),"other uid");
        check(!FeatureRegistry.universalAppPrefix(FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT).equals(
                FeatureRegistry.universalAppPrefix(FeatureRegistry.UNIVERSAL_MARKETING_POPUP)),"separate pref");
        System.out.println("PASS "+count+" notification prompt cases");
    }
}
