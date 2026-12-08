package com.sockc.unicomhook;

import java.util.Locale;
import java.util.regex.Pattern;

/** Strict skip controls, never ad navigation or generic business close buttons. */
final class SplashDecision {
    private static final Pattern SKIP = Pattern.compile(
            "^(?:跳过(?:广告)?|skip(?:ad)?)(?:[0-9]{1,2}(?:秒|s)?)?$|^[0-9]{1,2}(?:秒|s)?(?:后)?(?:跳过|skip)$",
            Pattern.CASE_INSENSITIVE);
    static String normalize(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[\\s:：()（）·|]", "");
    }
    static boolean label(String s) {
        String n = normalize(s);
        return SKIP.matcher(n).matches() || "关闭广告".equals(n) || "closead".equals(n);
    }
    static boolean resource(String s) {
        String n = normalize(s).replace("_", "");
        return n.equals("skip") || n.equals("skipbutton") || n.equals("btnskip")
                || n.equals("tvskip") || n.equals("adskip") || n.equals("skipad")
                || n.equals("splashskip") || n.equals("splashskipbutton")
                || n.equals("skipview") || n.equals("skiptext") || n.equals("adclose")
                || n.equals("closead") || n.equals("bootimageskip") || n.equals("skipcountdown");
    }
    static boolean context(String s) {
        String n = normalize(s);
        return n.contains("splash") || n.contains("bootimage") || n.contains("welcome")
                || n.contains("startupad") || n.contains("launchad") || n.contains("hotstartad");
    }
    static boolean candidate(String text, String id, boolean context, boolean topCorner) {
        String n = normalize(text);
        if (n.contains("跳转") || n.contains("领取") || n.contains("支付")
                || n.contains("购买") || n.contains("查看") || n.contains("同意")) return false;
        String r=normalize(id).replace("_","");
        boolean explicit=r.equals("splashskip")||r.equals("splashskipbutton")
                ||r.equals("bootimageskip")||r.equals("adskip")||r.equals("skipad")
                ||r.equals("adclose")||r.equals("closead");
        return (context || explicit) && (label(text) || resource(id)) && topCorner;
    }
}
