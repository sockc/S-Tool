package com.sockc.unicomhook;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class FeatureRegistry {

    public static final String UNIVERSAL_PRIVACY =
            "universal_privacy";
    public static final String UNIVERSAL_LOCATION =
            "universal_privacy.location";
    public static final String UNIVERSAL_SCREENSHOT =
            "universal_privacy.screenshot";
    public static final String UNIVERSAL_CLIPBOARD =
            "universal_privacy.clipboard";
    public static final String UNIVERSAL_DEVICE_ID =
            "universal_privacy.device_id";
    public static final String UNIVERSAL_FILE_MEDIA =
            "universal_privacy.file_media";
    public static final String UNIVERSAL_APP_LIST =
            "universal_privacy.app_list";
    public static final String UNIVERSAL_TOOLS =
            "universal_tools";
    public static final String UNIVERSAL_SPLASH_SKIP =
            "universal_tools.splash_skip";

    public static final String UNIVERSAL_MARKETING_POPUP =
            "universal_tools.marketing_popup";
    public static final String UNIVERSAL_NOTIFICATION_PROMPT = "universal_tools.notification_prompt";
    public static final String UNIVERSAL_NATIVE_AD = "universal_tools.native_ad";
    public static final String UNIVERSAL_AD_NAV_GUARD = "universal_tools.ad_nav_guard";
    public static final String UNIVERSAL_ORDINARY_FULLSCREEN = "universal_tools.ordinary_fullscreen";
    public static final String UNIVERSAL_WEB_AD_FILTER = "universal_tools.web_ad_filter";
    public static final String UNIVERSAL_AD_BANNER = "universal_tools.ad_banner";
    public static final String UNIVERSAL_REWARDED_CLOSE = "universal_tools.rewarded_close";
    public static final String UNIVERSAL_AD_DIAGNOSTICS = "universal_tools.ad_diagnostics";
    public static final String NOTIFICATION_PROMPT_APP_PREFIX = "universal_tools.notification_prompt.app.";
    public static final String MARKETING_POPUP_APP_PREFIX =
            "universal_tools.marketing_popup.app.";

    public static final String LOCATION_APP_PREFIX =
            "universal_privacy.location.app.";
    public static final String SCREENSHOT_APP_PREFIX =
            "universal_privacy.screenshot.app.";
    public static final String CLIPBOARD_APP_PREFIX =
            "universal_privacy.clipboard.app.";
    public static final String DEVICE_ID_APP_PREFIX =
            "universal_privacy.device_id.app.";
    public static final String FILE_MEDIA_APP_PREFIX =
            "universal_privacy.file_media.app.";
    public static final String APP_LIST_APP_PREFIX =
            "universal_privacy.app_list.app.";
    public static final String SPLASH_SKIP_APP_PREFIX =
            "universal_tools.splash_skip.app.";

    private static final List<String> UNIVERSAL_CAPABILITIES =
            Collections.unmodifiableList(Arrays.asList(
                    UNIVERSAL_LOCATION,
                    UNIVERSAL_SCREENSHOT,
                    UNIVERSAL_CLIPBOARD,
                    UNIVERSAL_DEVICE_ID,
                    UNIVERSAL_FILE_MEDIA,
                    UNIVERSAL_APP_LIST,
                    UNIVERSAL_SPLASH_SKIP,
                    UNIVERSAL_MARKETING_POPUP,
                    UNIVERSAL_NOTIFICATION_PROMPT,
                    UNIVERSAL_AD_BANNER,
                    UNIVERSAL_REWARDED_CLOSE,
                    UNIVERSAL_AD_DIAGNOSTICS,
                    UNIVERSAL_WEB_AD_FILTER,
                    UNIVERSAL_ORDINARY_FULLSCREEN,
                    UNIVERSAL_AD_NAV_GUARD,
                    UNIVERSAL_NATIVE_AD
            ));

    public static final class SubFeature {
        public final String id;
        public final String title;
        public final String summary;
        public final boolean defaultEnabled;

        private SubFeature(
                String id,
                String title,
                String summary,
                boolean defaultEnabled
        ) {
            this.id = id;
            this.title = title;
            this.summary = summary;
            this.defaultEnabled = defaultEnabled;
        }
    }

    public static final class Feature {
        public final String id;
        public final String title;
        public final String summary;
        public final boolean defaultEnabled;
        public final List<String> packages;
        public final List<SubFeature> subFeatures;

        private Feature(
                String id,
                String title,
                String summary,
                boolean defaultEnabled,
                List<SubFeature> subFeatures,
                String... packages
        ) {
            this.id = id;
            this.title = title;
            this.summary = summary;
            this.defaultEnabled = defaultEnabled;
            this.packages = Collections.unmodifiableList(
                    Arrays.asList(packages)
            );
            this.subFeatures = Collections.unmodifiableList(
                    subFeatures
            );
        }
    }

    public static final class TargetApp {
        public final String title;
        public final String packageName;

        private TargetApp(
                String title,
                String packageName
        ) {
            this.title = title;
            this.packageName = packageName;
        }
    }

    private static SubFeature sub(
            String id,
            String title,
            String summary
    ) {
        return sub(
                id,
                title,
                summary,
                true
        );
    }

    private static SubFeature sub(
            String id,
            String title,
            String summary,
            boolean defaultEnabled
    ) {
        return new SubFeature(
                id,
                title,
                summary,
                defaultEnabled
        );
    }

    private static Feature feature(
            String id,
            String title,
            String summary,
            String... packages
    ) {
        return new Feature(
                id,
                title,
                summary,
                true,
                Collections.<SubFeature>emptyList(),
                packages
        );
    }

    private static Feature featureWithSubs(
            String id,
            String title,
            String summary,
            List<SubFeature> subFeatures,
            String... packages
    ) {
        return new Feature(
                id,
                title,
                summary,
                true,
                subFeatures,
                packages
        );
    }

    private static Feature featureWithSubs(
            String id,
            String title,
            String summary,
            boolean defaultEnabled,
            List<SubFeature> subFeatures,
            String... packages
    ) {
        return new Feature(
                id,
                title,
                summary,
                defaultEnabled,
                subFeatures,
                packages
        );
    }

    private static final List<Feature> FEATURES =
            Collections.unmodifiableList(Arrays.asList(
                    featureWithSubs(
                            UNIVERSAL_PRIVACY,
                            "通用隐私保护",
                            "六类保护均可独立开启并按 App 选择",
                            true,
                            Arrays.asList(
                                    sub(
                                            UNIVERSAL_LOCATION,
                                            "定位保护",
                                            "阻断 Android 原生定位入口",
                                            false
                                    ),
                                    sub(
                                            UNIVERSAL_SCREENSHOT,
                                            "截图隐私",
                                            "阻止截图回调与常见截图媒体监听",
                                            false
                                    ),
                                    sub(
                                            UNIVERSAL_CLIPBOARD,
                                            "剪贴板保护",
                                            "隐藏剪贴板内容与状态",
                                            false
                                    ),
                                    sub(
                                            UNIVERSAL_DEVICE_ID,
                                            "设备标识保护",
                                            "保护 IMEI、MEID、IMSI、Android ID 与序列号",
                                            false
                                    ),
                                    sub(
                                            UNIVERSAL_FILE_MEDIA,
                                            "文件/相册保护",
                                            "隐藏 DCIM、Pictures、Download、Movies 等公共目录扫描",
                                            false
                                    ),
                                    sub(
                                            UNIVERSAL_APP_LIST,
                                            "应用列表保护",
                                            "限制批量枚举已安装应用和软件包",
                                            false
                                    )
                            )
                    ),
                    featureWithSubs(
                            UNIVERSAL_TOOLS,
                            "通用功能",
                            "按 App 选择的通用增强能力",
                            true,
                            Arrays.asList(
                                    sub(
                                            UNIVERSAL_SPLASH_SKIP,
                                            "通用开屏广告跳过",
                                            "冷启动前 10 秒及明确热启动广告页；仅原生关闭控件，专项开屏优先",
                                            false
                                    ),
                                    sub(
                                            UNIVERSAL_MARKETING_POPUP,
                                            "通用营销弹窗关闭",
                                            "按 App 启用；明确营销内容及关闭控件才执行原生点击",
                                            false
                                    ),
                                    sub(UNIVERSAL_NOTIFICATION_PROMPT, "通用通知引导屏蔽",
                                            "关闭 App 内开启通知/推送引导；不修改通知权限",
                                            false),
                                    sub(UNIVERSAL_AD_BANNER,"通用横幅广告净化（实验）",
                                            "仅隐藏已识别的 AdMob / MAX / 优量汇 / PAG / 穿山甲模板原生横幅 View；不拦截广告请求或奖励",false),
                                    sub(UNIVERSAL_REWARDED_CLOSE,"激励广告完成后关闭（实验）",
                                            "仅 AdMob 真实奖励回调后、同一广告窗口且唯一明确关闭控件；不跳过播放",false),
                                    sub(UNIVERSAL_AD_DIAGNOSTICS,"广告 SDK 诊断",
                                            "检测 SDK 类、接口和真实回调；不独立执行广告关闭",false),
                                    sub(UNIVERSAL_WEB_AD_FILTER,"WebView 广告脚本过滤（实验）",
                                            "仅精确 HTTPS 广告脚本；原生广告 SDK、主页面和敏感业务页面不处理",false),
                                    sub(UNIVERSAL_ORDINARY_FULLSCREEN,"普通插页及开屏关闭（实验）",
                                            "仅 AdMob 普通插页/App Open 正常展示后明确的关闭按钮；不跳过倒计时或激励广告",false),
                                    sub(UNIVERSAL_AD_NAV_GUARD,"广告自动跳转保护（实验）",
                                            "仅已识别 AdMob 普通广告中无手势的商店/直接 APK 重定向；不影响激励广告及普通页面",false),
                                    sub(UNIVERSAL_NATIVE_AD,"原生信息流广告隐藏（实验）",
                                            "仅 AdMob NativeAdView / 穿山甲及快手模板信息流已绑定广告控件，不删除列表或业务父容器",false)
                            )
                    ),
                    featureWithSubs(
                            "hello",
                            "哈啰",
                            "首页营销弹窗专项处理；不拦截扫码、支付、定位和换电",
                            false,
                            Arrays.asList(
                                    sub("hello.home_popup", "首页营销弹窗", "识别明确的营销浮层及哈啰专用控件组合"),
                                    sub("hello.reward_popup", "红包及优惠券弹窗", "识别明确的红包、优惠券推广"),
                                    sub("hello.ride_popup", "顺风车推广弹窗", "识别新车主权益、接单奖励等推广"),
                                    sub("hello.loan_popup", "借钱推广弹窗", "仅关闭明确的贷款推广，不处理借款业务", false)
                            ),
                            "com.jingyao.easybike"
                    ),
                    featureWithSubs(
                            "unicom",
                            "中国联通",
                            "广告净化与隐私保护",
                            Arrays.asList(
                                    sub(
                                            "unicom.cold_splash",
                                            "冷启动广告",
                                            "跳过 WelcomeClient 开屏页"
                                    ),
                                    sub(
                                            "unicom.warm_splash",
                                            "热启动广告",
                                            "从后台切回前台时扫描并点击跳过"
                                    ),
                                    sub(
                                            "unicom.permission_privacy",
                                            "权限保护",
                                            "对定位、联系人和媒体读取权限进行保护"
                                    ),
                                    sub(
                                            "unicom.location_privacy",
                                            "定位保护",
                                            "拦截最近定位并返回保护位置"
                                    ),
                                    sub(
                                            "unicom.screenshot_privacy",
                                            "截图隐私",
                                            "阻止截图回调与媒体库截图监听"
                                    )
                            ),
                            "com.sinovatech.unicom.ui"
                    ),
                    featureWithSubs(
                            "gaode",
                            "高德地图",
                            "极简首页：保留地图、搜索、图层、定位、路线",
                            Arrays.asList(
                                    sub(
                                            "gaode.minimal_home",
                                            "极简首页",
                                            "隐藏扫街榜/更多/运营条/3D球、整条底部导航与上拉推荐；保留搜索、图层、定位、路线",
                                            true
                                    ),
                                    sub(
                                            "gaode.ad_skip",
                                            "广告跳过（实验性）",
                                            "仅点击已经显示的“跳过/关闭广告”按钮，不修改高德启动状态机",
                                            false
                                    )
                            ),
                            "com.autonavi.minimap"
                    ),
                    featureWithSubs(
                            "taobao",
                            "淘宝",
                            "冷启动与热启动广告处理",
                            Arrays.asList(
                                    sub(
                                            "taobao.cold_splash",
                                            "冷启动广告",
                                            "启动页出现时自动扫描并点击跳过"
                                    ),
                                    sub(
                                            "taobao.warm_splash",
                                            "热启动广告",
                                            "后台切回前台时自动处理广告"
                                    )
                            ),
                            "com.taobao.taobao"
                    ),
                    featureWithSubs(
                            "tiktok",
                            "TikTok",
                            "区域环境、登录界面与推荐流过滤",
                            Arrays.asList(
                                    sub("tiktok.sim", "SIM 卡区域伪装", "保留原区域环境处理"),
                                    sub("tiktok.login", "免登录弹窗", "保留原登录界面处理"),
                                    sub("tiktok.feed_ads", "屏蔽赞助视频", "按视频模型广告标记过滤推荐流"),
                                    sub("tiktok.paid_promotion", "屏蔽付费推广视频", "按原生品牌合作声明过滤"),
                                    sub("tiktok.preload_ads", "屏蔽预加载广告", "清理独立预加载广告列表；不阻断启动状态机"),
                                    sub("tiktok.shop", "屏蔽 TikTok Shop 带货", "仅识别明确商品模型", false),
                                    sub("tiktok.live", "屏蔽直播推荐", "仅识别原生直播标记", false),
                                    sub("tiktok.photos", "屏蔽图文视频", "仅识别原生图文标记", false)
                            ),
                            "com.zhiliaoapp.musically"
                    ),
                    feature(
                            "qq",
                            "QQ",
                            "版本升级 Activity 与升级弹窗处理",
                            "com.tencent.mobileqq"
                    ),
                    feature(
                            "hikvision",
                            "Hik-Connect",
                            "启动广告跳过处理",
                            "com.hikvision.hikconnect"
                    ),
                    feature(
                            "guazi",
                            "瓜子二手车",
                            "启动广告跳过处理",
                            "com.ganji.android.haoche"
                    ),
                    feature(
                            "che300",
                            "车300",
                            "个人版与专业版启动广告处理",
                            "com.car300.activity",
                            "com.che300.price"
                    ),
                    feature(
                            "firsty",
                            "Firsty",
                            "广告关闭按钮检测与自动处理",
                            "com.firsty.app"
                    ),
                    featureWithSubs(
                            "meituan",
                            "美团",
                            "广告处理与隐私隔离",
                            Arrays.asList(
                                    sub(
                                            "meituan.file_privacy",
                                            "文件隐私",
                                            "阻止扫描 DCIM、Pictures、Download"
                                    ),
                                    sub(
                                            "meituan.splash_ad",
                                            "开屏广告",
                                            "识别并自动点击开屏跳过按钮"
                                    ),
                                    sub(
                                            "meituan.permission_privacy",
                                            "权限保护",
                                            "拒绝定位、联系人、相机、媒体等敏感权限"
                                    ),
                                    sub(
                                            "meituan.device_id_privacy",
                                            "设备标识保护",
                                            "保护 Device ID 与 Subscriber ID"
                                    )
                            ),
                            "com.sankuai.meituan"
                    ),
                    featureWithSubs(
                            "pinduoduo",
                            "拼多多",
                            "广告处理与文件系统隐私隔离",
                            Arrays.asList(
                                    sub(
                                            "pinduoduo.file_privacy",
                                            "文件隐私",
                                            "阻止扫描常见媒体与下载目录"
                                    ),
                                    sub(
                                            "pinduoduo.permission_privacy",
                                            "权限保护",
                                            "拒绝存储、媒体、设备状态等敏感权限"
                                    ),
                                    sub(
                                            "pinduoduo.splash_ad",
                                            "开屏广告",
                                            "识别并自动点击开屏跳过按钮"
                                    )
                            ),
                            "com.xunmeng.pinduoduo"
                    ),
                    feature(
                            "zhihuijia",
                            "智汇家",
                            "版本升级弹窗处理",
                            "com.changhong.ssc.cookbook"
                    ),
                    feature(
                            "xianyu",
                            "闲鱼",
                            "开屏广告与 WebView 广告处理",
                            "com.taobao.idlefish"
                    ),
                    feature(
                            "sms_sender",
                            "短信智能识别",
                            "Google 信息：本地识别企业短信署名，名称替换列表号码（原号码仍在详情）",
                            "com.google.android.apps.messaging"
                    ),
                    feature(
                            "sms_code",
                            "短信验证码",
                            "Google 信息验证码识别并复制到剪贴板",
                            "com.google.android.apps.messaging"
                    ),
                    feature(
                            "yingyongbao",
                            "应用宝",
                            "开屏与弹窗广告处理",
                            "com.tencent.android.qqdownloader"
                    ),
                    feature(
                            "oplus_game",
                            "OPPO 游戏助手",
                            "游戏自动化能力与配置兼容处理",
                            "com.oplus.games",
                            "com.coloros.gamespaceui",
                            "com.coloros.gamespace"
                    ),
                    feature(
                            "airvoy",
                            "Airvoy",
                            "真实奖励回调完成后自动尝试关闭广告页",
                            "com.airvoy.airvoy"
                    )
            ));

    private FeatureRegistry() {
    }

    public static List<Feature> all() {
        return FEATURES;
    }

    public static List<String> universalCapabilities() {
        return UNIVERSAL_CAPABILITIES;
    }

    public static boolean isUniversalCapability(
            String capabilityId
    ) {
        return UNIVERSAL_CAPABILITIES.contains(
                capabilityId
        );
    }

    public static String universalCapabilityTitle(
            String capabilityId
    ) {
        for (Feature feature : FEATURES) {
            for (SubFeature subFeature
                    : feature.subFeatures) {
                if (subFeature.id.equals(
                        capabilityId
                )) {
                    return subFeature.title;
                }
            }
        }

        return capabilityId;
    }

    public static String universalCapabilitySummary(
            String capabilityId
    ) {
        for (Feature feature : FEATURES) {
            for (SubFeature subFeature
                    : feature.subFeatures) {
                if (subFeature.id.equals(
                        capabilityId
                )) {
                    return subFeature.summary;
                }
            }
        }

        return "";
    }

    public static Feature findFeature(
            String featureId
    ) {
        for (Feature feature : FEATURES) {
            if (feature.id.equals(featureId)) {
                return feature;
            }
        }

        return null;
    }

    public static boolean appliesToPackage(
            String featureId,
            String packageName
    ) {
        Feature feature =
                findFeature(
                        featureId
                );

        if (feature == null) {
            return false;
        }

        if (feature.packages.isEmpty()) {
            return true;
        }

        return feature.packages.contains(
                packageName
        );
    }

    public static List<TargetApp> targetApps() {
        Map<String, TargetApp> apps =
                new LinkedHashMap<>();

        for (Feature feature : FEATURES) {
            if (UNIVERSAL_PRIVACY.equals(
                    feature.id
            )) {
                continue;
            }

            for (String packageName
                    : feature.packages) {
                if (!apps.containsKey(
                        packageName
                )) {
                    apps.put(
                            packageName,
                            new TargetApp(
                                    feature.title,
                                    packageName
                            )
                    );
                }
            }
        }

        return Collections.unmodifiableList(
                new ArrayList<>(
                        apps.values()
                )
        );
    }

    public static String titleForPackage(
            String packageName
    ) {
        for (TargetApp app : targetApps()) {
            if (app.packageName.equals(
                    packageName
            )) {
                return app.title;
            }
        }

        return packageName;
    }

    public static String universalAppKey(
            String capabilityId,
            String packageName
    ) {
        return universalAppPrefix(
                capabilityId
        ) + packageName;
    }

    public static String universalAppPrefix(
            String capabilityId
    ) {
        if (UNIVERSAL_SCREENSHOT.equals(
                capabilityId
        )) {
            return SCREENSHOT_APP_PREFIX;
        }

        if (UNIVERSAL_CLIPBOARD.equals(
                capabilityId
        )) {
            return CLIPBOARD_APP_PREFIX;
        }

        if (UNIVERSAL_DEVICE_ID.equals(
                capabilityId
        )) {
            return DEVICE_ID_APP_PREFIX;
        }

        if (UNIVERSAL_FILE_MEDIA.equals(
                capabilityId
        )) {
            return FILE_MEDIA_APP_PREFIX;
        }

        if (UNIVERSAL_APP_LIST.equals(
                capabilityId
        )) {
            return APP_LIST_APP_PREFIX;
        }

        if (UNIVERSAL_SPLASH_SKIP.equals(
                capabilityId
        )) {
            return SPLASH_SKIP_APP_PREFIX;
        }

        if (UNIVERSAL_MARKETING_POPUP.equals(capabilityId)) {
            return MARKETING_POPUP_APP_PREFIX;
        }

        if (UNIVERSAL_AD_BANNER.equals(capabilityId)||UNIVERSAL_REWARDED_CLOSE.equals(capabilityId)||UNIVERSAL_AD_DIAGNOSTICS.equals(capabilityId)||UNIVERSAL_WEB_AD_FILTER.equals(capabilityId)||UNIVERSAL_ORDINARY_FULLSCREEN.equals(capabilityId)||UNIVERSAL_AD_NAV_GUARD.equals(capabilityId)||UNIVERSAL_NATIVE_AD.equals(capabilityId)) {
            return capabilityId+".app.";
        }
        if (UNIVERSAL_NOTIFICATION_PROMPT.equals(capabilityId)) {
            return NOTIFICATION_PROMPT_APP_PREFIX;
        }
        return LOCATION_APP_PREFIX;
    }

    public static boolean isUniversalAppKey(
            String key
    ) {
        if (key == null) {
            return false;
        }

        for (String capabilityId
                : UNIVERSAL_CAPABILITIES) {
            if (key.startsWith(
                    universalAppPrefix(
                            capabilityId
                    )
            )) {
                return true;
            }
        }

        return false;
    }

    public static boolean isUniversalAppKey(
            String capabilityId,
            String key
    ) {
        return key != null
                && isUniversalCapability(
                        capabilityId
                )
                && key.startsWith(
                universalAppPrefix(
                        capabilityId
                )
        );
    }

    public static String packageFromUniversalAppKey(
            String capabilityId,
            String key
    ) {
        String prefix =
                universalAppPrefix(
                        capabilityId
                );

        if (key == null
                || !key.startsWith(prefix)) {
            return null;
        }

        return key.substring(
                prefix.length()
        );
    }

    public static List<String> allPreferenceKeys() {
        List<String> keys =
                new ArrayList<>();

        for (Feature feature : FEATURES) {
            keys.add(feature.id);

            for (SubFeature subFeature
                    : feature.subFeatures) {
                keys.add(subFeature.id);
            }
        }

        return keys;
    }

    public static boolean defaultEnabled(
            String key
    ) {
        if (isUniversalAppKey(key)) {
            return false;
        }

        for (Feature feature : FEATURES) {
            if (feature.id.equals(key)) {
                return feature.defaultEnabled;
            }

            for (SubFeature subFeature
                    : feature.subFeatures) {
                if (subFeature.id.equals(key)) {
                    return subFeature.defaultEnabled;
                }
            }
        }

        return true;
    }
}
