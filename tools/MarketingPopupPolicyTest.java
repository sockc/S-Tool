package com.sockc.unicomhook;
public final class MarketingPopupPolicyTest {
    private static void expect(MarketingPopupPolicy.Category category, String text, boolean hello, boolean known) {
        MarketingPopupPolicy.Category actual = MarketingPopupPolicy.classify(text, hello, known);
        if (actual != category) throw new AssertionError(text + ": " + actual + " != " + category);
    }
    private static void check(boolean value) { if (!value) throw new AssertionError(); }
    public static void main(String[] args) {
        expect(MarketingPopupPolicy.Category.RIDE, "新车主权益升级 178元 接单奖励 点击领取", true, false);
        expect(MarketingPopupPolicy.Category.REWARD, "专属红包 优惠券 立即领取", false, false);
        expect(MarketingPopupPolicy.Category.HOME, "限时福利 点击领取", false, false);
        expect(MarketingPopupPolicy.Category.LOAN, "借钱 借款额度 立即申请", true, false);
        expect(MarketingPopupPolicy.Category.NONE, "优惠券", true, false);
        expect(MarketingPopupPolicy.Category.NONE, "确认支付 优惠券 立即领取", true, true);
        expect(MarketingPopupPolicy.Category.NONE, "扫码支付 专属福利 点击领取", false, false);
        expect(MarketingPopupPolicy.Category.NONE, "确认换电 新人福利 点击领取", true, false);
        expect(MarketingPopupPolicy.Category.NONE, "借款协议 借款额度 立即申请", true, false);
        expect(MarketingPopupPolicy.Category.NONE, "验证码", true, true);
        expect(MarketingPopupPolicy.Category.NONE, "", false, true);
        expect(MarketingPopupPolicy.Category.NONE, "", true, false);
        expect(MarketingPopupPolicy.Category.HOME, "", true, true);
        expect(MarketingPopupPolicy.Category.NONE, "订单详情", true, true);
        expect(MarketingPopupPolicy.Category.HOME, "广告图片", true, true);
        expect(MarketingPopupPolicy.Category.NONE, "广告图片", false, true);
        expect(MarketingPopupPolicy.Category.NONE, "图片 确认支付", true, true);
        check(MarketingPopupPolicy.closeControl("actionDialogClose", ""));
        check(MarketingPopupPolicy.closeControl("", "×"));
        check(!MarketingPopupPolicy.closeControl("actionDialogClose", "点击领取"));
        check(!MarketingPopupPolicy.closeControl("image", ""));
        check(MarketingPopupPolicy.knownHelloLayout("hbDialogLayout"));
        check(MarketingPopupPolicy.knownHelloClose("actionDialogClose"));
        check(MarketingPopupPolicy.modalContainer("promotion_popup", ""));
        check(!MarketingPopupPolicy.modalContainer("main_root", "LinearLayout"));
        System.out.println("PASS 25 marketing popup policy cases");
    }
}
