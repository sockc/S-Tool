package com.sockc.unicomhook;

import java.util.Locale;

/** UI-only decision policy. Never treats a notification message itself as permission guidance. */
final class NotificationPromptPolicy {
    private NotificationPromptPolicy() {}
    static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT)
                .replaceAll("[\\s\\p{Punct}，。！？：；（）【】、…]", "");
    }
    private static boolean has(String s, String... values) {
        for(String v:values) if(s.contains(v)) return true;
        return false;
    }
    private static boolean exact(String s,String... values) {
        for(String v:values) if(s.equals(v)) return true;
        return false;
    }
    static boolean protectedContent(String content) {
        String s=normalize(content);
        return has(s,"支付密码","确认支付","立即支付","确认付款","验证码","实名认证","人脸识别",
                "确认订单","取消订单","确认换电","确认行程","确认删除","用户协议","隐私政策",
                "定位权限","相机权限","麦克风权限","通讯录权限","存储权限","照片权限",
                "通知访问权限","通知使用权","读取通知","无障碍权限","悬浮窗权限","设备管理器",
                "通知监听","通知渠道设置","通知管理","消息免打扰","免打扰设置",
                "通知已开启","通知已打开","通知权限已开启","通知权限已打开","关闭消息通知","关闭通知权限",
                "通知历史","消息设置","推送设置","notificationsenabled","notificationhistory",
                "notificationaccess","notificationlistener","accessibilitypermission","locationpermission",
                "camerapermission","microphonepermission","contactspermission","storagepermission",
                "paymentconfirmation","confirmorder","verificationcode","deleteaccount","privacypolicy");
    }
    static boolean topic(String content) {
        String s=normalize(content);
        return has(s,"开启通知","打开通知","允许通知","开启消息通知","打开消息通知","开启推送",
                "打开推送","允许推送","开启消息推送","打开消息推送","开启消息提醒","打开消息提醒",
                "开启通知权限","打开通知权限","允许发送通知","通知权限未开启","通知权限未打开",
                "开启系统通知","打开系统通知","开启应用通知","开启消息通知权限","消息推送未开启",
                "允许应用发送通知","允许接收消息通知","开启消息推送权限","打开消息推送权限",
                "通知权限已关闭","通知权限被关闭","通知权限尚未开启","通知权限未授权",
                "消息通知未开启","推送通知未开启","接收推送通知","允许接收通知",
                "启用通知","啟用通知","開啟通知","開啟推播","開啟訊息通知","允許通知",
                "enablenotifications","turnonnotifications","allownotifications","allowpushnotifications",
                "turnonpushnotifications","enablepushnotifications","notificationsareoff",
                "notificationsdisabled","notificationpermission","allowustosendyounotifications",
                "allowappnotifications","getpushnotifications","enablealerts");
    }
    static boolean positive(String label) {
        String s=normalize(label);
        return exact(s,"立即开启","去开启","现在开启","开启","打开","去打开","立即打开",
                "开启通知","开启消息通知","开启推送","打开通知","允许通知","允许","去设置","前往设置",
                "立即设置","开启通知权限","允许发送通知","开启消息提醒","开启消息推送","打开消息通知",
                "开启系统通知","允许接收通知","去授权","开启消息通知权限","開啟","立即開啟","前往設定","允許",
                "enable","enablenow","turnon","turnonnotifications","enablenotifications","allow",
                "allownotifications","opensettings","gotosettings","yesplease","allowpushnotifications");
    }
    static int declineRank(String id,String label) {
        String s=normalize(label), r=normalize(id);
        if (positive(label) || has(s,"领取","购买","支付","确认订单","同意","确认支付")) return 0;
        if(exact(s,"不再提醒","不再提示","以后不再提醒","不再询问","不再显示","不再弹出",
                "永久关闭提醒","不再顯示","不再提醒我","dontaskagain","dontshowagain","neveraskagain","dontremindmeagain")) return 3;
        if(exact(s,"暂不开启","暂不打开","暂不","暂时不开启","暂不允许","不开启","不用了","不需要",
                "以后再说","稍后再说","下次再说","下次开启","稍后开启","暂时不要","暂不设置",
                "暂不授权","拒绝","不允许","暫不開啟","稍後再說","暂不需要","先不了","残忍拒绝","狠心拒绝",
                "暂不接受","暂不接收","notnow","maybelater","later","nothanks","dontallow","deny")) return 2;
        if(exact(s,"关闭","取消","跳过","×","✕","✖","close","cancel","skip","dismiss")) return 1;
        if(s.isEmpty() && exact(r,"notificationpromptclose","notificationguideclose","pushguideclose",
                "pushpromptclose","notificationpermissionclose","notificationbannerclose","btnnotificationclose",
                "actiondialogclose","ivclose","btnclose","closebutton","dialogclose","closeicon")) return 1;
        return 0;
    }
    static boolean bannerContainer(String id,String cls) {
        String r=normalize(id),c=normalize(cls);
        return exact(r,"notificationguide","notificationprompt","notificationbanner","notificationpermissionbanner",
                "notificationpermissionguide","pushguide","pushprompt","pushpermissionbanner","pushpermissionguide",
                "notificationenablebanner","notificationguidecontainer","notificationpromptcontainer")
                || exact(c,"notificationguideview","notificationpromptview","notificationbannerview","pushguideview",
                "notificationpermissionview","pushpermissionguideview");
    }
    static boolean eligible(String content,boolean hasPositive) {
        return hasPositive && topic(content) && !protectedContent(content);
    }
}
