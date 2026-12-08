package com.sockc.unicomhook;

import java.util.Locale;

/** Pure decision policy. Do not treat arbitrary close buttons as advertising. */
final class MarketingPopupPolicy {
    enum Category { NONE, HOME, REWARD, RIDE, LOAN }

    private MarketingPopupPolicy() {}

    static String normalize(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{Punct}]", "");
    }

    private static boolean has(String s, String... words) {
        for (String word : words) if (s.contains(word)) return true;
        return false;
    }

    static boolean protectedContent(String s) {
        s = normalize(s);
        return has(s, "支付密码", "确认支付", "立即支付", "付款确认", "支付确认",
                "确认付款", "支付成功", "付款成功", "待支付", "支付订单", "扫码支付",
                "密码", "验证码", "实名认证", "人脸识别", "授权", "允许访问",
                "权限申请", "位置信息", "定位权限", "开通免密", "确认订单",
                "取消订单", "确认取消", "行程确认", "确认行程", "取消行程",
                "确认接单", "订单详情", "确认换电", "换电确认", "换电订单",
                "套餐续费", "续费确认", "确认借款", "借款协议", "借款合同",
                "还款", "风险提示", "安全提醒", "用户协议", "隐私政策",
                "确认删除", "提交订单", "payment", "verificationcode", "permission",
                "confirmorder", "securityalert", "privacy policy".replace(" ", ""));
    }

    static Category classify(String content, boolean hello, boolean knownHelloPair) {
        String s = normalize(content);
        if (protectedContent(s)) return Category.NONE;
        boolean cta = has(s, "点击领取", "立即领取", "马上领取", "去领取", "领福利",
                "立即参与", "立即抢", "立即体验", "立即查看", "查看福利",
                "立即申请", "去看看", "claimnow", "getoffer", "shopnow");
        if (cta && has(s, "借钱", "贷款推广", "借款额度", "授信额度", "借款优惠"))
            return Category.LOAN;
        if (cta && has(s, "新车主权益", "接单奖励", "接单券", "顺风车推广", "顺风车福利"))
            return Category.RIDE;
        if (cta && has(s, "优惠券", "专属红包", "现金红包", "领红包", "新人红包",
                "新人福利", "免单券", "能源券", "红包福利", "coupon", "exclusiveoffer"))
            return Category.REWARD;
        if (cta && has(s, "专属福利", "限时福利", "限时活动", "营销活动",
                "新用户专享", "推广活动", "广告", "限时优惠", "specialoffer",
                "limitedtimeoffer")) return Category.HOME;
        // Historical Hello-specific red-packet dialog layout + exact close ID.
        // Allow this narrow fallback only when text is absent, never over business text.
        if (hello && knownHelloPair && (s.isEmpty() || s.equals("图片") || s.equals("image")
                || s.equals("广告图片") || s.equals("推广图片"))) return Category.HOME;
        return Category.NONE;
    }

    static boolean knownHelloLayout(String id) { return normalize(id).equals("hbdialoglayout"); }
    static boolean knownHelloClose(String id) { return normalize(id).equals("actiondialogclose"); }

    static boolean closeControl(String id, String label) {
        String i = normalize(id), l = label == null ? "" : label.trim().toLowerCase(Locale.ROOT);
        // Reject controls associated with accepting, buying or claiming.
        if (has(l, "领取", "确认", "同意", "购买", "支付", "claim", "accept")) return false;
        return hasExact(i, "adclose", "closead", "popupclose", "closepopup",
                "dialogclose", "closedialog", "actiondialogclose", "ivclose", "btnclose",
                "imageclose", "closebutton", "closeicon", "close")
                || hasExact(l, "关闭", "关闭广告", "关闭弹窗", "close", "close ad", "dismiss", "×", "✕", "✖");
    }

    static boolean modalContainer(String id, String className) {
        String s = normalize(id + " " + className);
        return has(s, "dialog", "popup", "modal", "overlay", "interstitial");
    }

    private static boolean hasExact(String s, String... words) {
        for (String word : words) if (word.equals(s)) return true;
        return false;
    }
}
