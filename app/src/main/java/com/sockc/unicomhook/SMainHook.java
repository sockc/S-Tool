package com.sockc.unicomhook;

import android.app.Application;
import android.content.Context;

import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;
import com.sockc.unicomhook.compat.XposedHelpers;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class SMainHook
        implements HookModule {

    private static final String TAG =
            "S-Tool/Main: ";

    private static final Set<String> registeredProcesses =
            Collections.synchronizedSet(
                    new HashSet<>()
            );

    private static final class HookEntry {
        final String featureId;
        final String requiredSubFeatureId;
        final String delegateClassName;

        HookEntry(
                String featureId,
                String delegateClassName
        ) {
            this(
                    featureId,
                    null,
                    delegateClassName
            );
        }

        HookEntry(
                String featureId,
                String requiredSubFeatureId,
                String delegateClassName
        ) {
            this.featureId = featureId;
            this.requiredSubFeatureId =
                    requiredSubFeatureId;
            this.delegateClassName =
                    delegateClassName;
        }
    }

    private final HookEntry[] entries =
            new HookEntry[] {
                    new HookEntry(
                            FeatureRegistry.UNIVERSAL_PRIVACY,
                            "com.sockc.unicomhook.UniversalPrivacyHook"
                    ),
                    new HookEntry(
                            FeatureRegistry.UNIVERSAL_TOOLS,
                            FeatureRegistry.UNIVERSAL_SPLASH_SKIP,
                            "com.sockc.unicomhook.UniversalSplashSkipHook"
                    ),
                    new HookEntry(
                            FeatureRegistry.UNIVERSAL_TOOLS,
                            FeatureRegistry.UNIVERSAL_MARKETING_POPUP,
                            "com.sockc.unicomhook.MarketingPopupHook"
                    ),
                    new HookEntry(
                            FeatureRegistry.UNIVERSAL_TOOLS,
                            FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT,
                            "com.sockc.unicomhook.MarketingPopupHook"
                    ),
                    new HookEntry(
                            "hello",
                            "com.sockc.unicomhook.HelloHook"
                    ),
                    new HookEntry(
                            "unicom",
                            "com.sockc.unicomhook.UnicomHook"
                    ),
                    new HookEntry(
                            "unicom",
                            "unicom.screenshot_privacy",
                            "com.sockc.unicomhook.ScreenshotPrivacyHook"
                    ),
                    new HookEntry(
                            "gaode",
                            "com.sockc.unicomhook.GaodeHook"
                    ),
                    new HookEntry(
                            "taobao",
                            "com.sockc.unicomhook.TaobaoHook"
                    ),
                    new HookEntry(
                            "tiktok",
                            "com.sockc.unicomhook.TiktokHook"
                    ),
                    new HookEntry(
                            "tiktok",
                            "com.sockc.unicomhook.TiktokFeedHook"
                    ),
                    new HookEntry(
                            "qq",
                            "com.sockc.unicomhook.QQHook"
                    ),
                    new HookEntry(
                            "hikvision",
                            "com.sockc.unicomhook.HikvisionHook"
                    ),
                    new HookEntry(
                            "guazi",
                            "com.sockc.unicomhook.GuaziHook"
                    ),
                    new HookEntry(
                            "che300",
                            "com.sockc.unicomhook.Che300Hook"
                    ),
                    new HookEntry(
                            "firsty",
                            "com.sockc.unicomhook.FirstyHook"
                    ),
                    new HookEntry(
                            "meituan",
                            "com.sockc.unicomhook.MeituanHook"
                    ),
                    new HookEntry(
                            "pinduoduo",
                            "com.sockc.unicomhook.PinduoduoHook"
                    ),
                    new HookEntry(
                            "zhihuijia",
                            "com.sockc.unicomhook.ZhihuijiaHook"
                    ),
                    new HookEntry(
                            "xianyu",
                            "com.sockc.unicomhook.XianyuHook"
                    ),
                    new HookEntry(
                            "sms_sender",
                            "com.sockc.unicomhook.SmsSenderHook"
                    ),
                    new HookEntry(
                            "sms_code",
                            "com.sockc.unicomhook.SmsCodeHook"
                    ),
                    new HookEntry(
                            "yingyongbao",
                            "com.sockc.unicomhook.YingyongbaoHook"
                    ),
                    new HookEntry(
                            "oplus_game",
                            "com.sockc.unicomhook.OplusGameHook"
                    ),
                    new HookEntry(
                            "airvoy",
                            "com.sockc.unicomhook.AirvoyHook"
                    )
            };

    @Override
    public void handleLoadPackage(
            LoadPackageParam lpparam
    ) {
        XposedBridge.log(
                TAG
                        + "handleLoadPackage package="
                        + lpparam.packageName
                        + " process="
                        + lpparam.processName
        );

        String processKey=HookDispatchPolicy.processKey(lpparam.packageName,lpparam.processName);

        if (!registeredProcesses.add(
                processKey
        )) {
            return;
        }

        final boolean[] dispatched =
                {false};

        try {
            XposedHelpers.findAndHookMethod(
                    Application.class,
                    "attach",
                    Context.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(
                                MethodHookParam param
                        ) {
                            if (dispatched[0]) {
                                return;
                            }

                            Context context =
                                    (Context) param.args[0];
                            if(context==null||!lpparam.packageName.equals(context.getPackageName()))return;
                            dispatched[0] = true;

                            XposedBridge.log(
                                    TAG
                                            + "Application.attach package="
                                            + lpparam.packageName
                                            + " process="
                                            + lpparam.processName
                            );

                            boolean reported =
                                    ConfigProvider
                                            .reportInjection(
                                                    context,
                                                    lpparam.packageName,
                                                    lpparam.processName
                                            );

                            XposedBridge.log(
                                    TAG
                                            + "注入状态回报="
                                            + reported
                                            + " package="
                                            + lpparam.packageName
                            );

                            HookConfig config =
                                    HookConfig.load(
                                            context
                                    );

                            if(!HookDispatchPolicy.ready(config.ready(),lpparam.packageName,context.getPackageName())){
                                XposedBridge.log(TAG+"配置未就绪，跳过本进程功能初始化；请重启目标应用");
                                return;
                            }
                            dispatchHooks(lpparam,config,context);
                        }
                    }
            );
        } catch (Throwable throwable) {
            XposedBridge.log(
                    TAG
                            + "Application.attach Hook 失败，跳过分发: "
                            + throwable
            );

            // Never install with an unverified default configuration.
            registeredProcesses.remove(processKey);
        }
    }

    private void dispatchHooks(
            LoadPackageParam lpparam,
            HookConfig config,
            Context context
    ) {
        if(!HookDispatchPolicy.ready(config.ready(),lpparam.packageName,context==null?null:context.getPackageName()))return;
        AdRuntimeStats.initialize(context, lpparam.packageName);
        HookDispatchPolicy dispatch=new HookDispatchPolicy();
        // Single engine instance per process, before ordinary UI scanners.
        if (!"com.airvoy.airvoy".equals(lpparam.packageName)
                &&config.isEnabled(FeatureRegistry.UNIVERSAL_TOOLS)
                &&(config.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_REWARDED_CLOSE,lpparam.packageName)
                ||config.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_AD_BANNER,lpparam.packageName)
                ||config.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_AD_DIAGNOSTICS,lpparam.packageName)
                ||config.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_ORDINARY_FULLSCREEN,lpparam.packageName)
                ||config.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_AD_NAV_GUARD,lpparam.packageName)
                ||config.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_NATIVE_AD,lpparam.packageName)
                ||config.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_SPLASH_SKIP,lpparam.packageName)
                ||config.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_MARKETING_POPUP,lpparam.packageName)
                ||config.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT,lpparam.packageName))) {
            try { new RewardedAdEngine().handleLoadPackage(lpparam); }
            catch(Throwable t){ XposedBridge.log(TAG+"Ad engine initialization failed: "+t.getClass().getSimpleName()); }
        }
        if (!"com.airvoy.airvoy".equals(lpparam.packageName)
                &&config.isEnabled(FeatureRegistry.UNIVERSAL_TOOLS)
                &&config.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_WEB_AD_FILTER,lpparam.packageName)) {
            try { new WebAdHook().handleLoadPackage(lpparam); }
            catch(Throwable t){ XposedBridge.log(TAG+"Web ad initialization failed: "+t.getClass().getSimpleName()); }
        }
        for (HookEntry entry : entries) {
            if (!FeatureRegistry.appliesToPackage(
                    entry.featureId,
                    lpparam.packageName
            )) {
                continue;
            }

            boolean enabled;

            if (FeatureRegistry.UNIVERSAL_PRIVACY.equals(
                    entry.featureId
            )) {
                enabled = true;
            } else {
                enabled =
                        entry.requiredSubFeatureId == null
                                ? config.isEnabled(
                                entry.featureId
                        )
                                : config.isEnabled(
                                entry.featureId,
                                entry.requiredSubFeatureId
                        );
            }

            if (!enabled) {
                continue;
            }

            if (FeatureRegistry.UNIVERSAL_TOOLS.equals(entry.featureId)
                    && !config.isUniversalAppEnabled(entry.requiredSubFeatureId, lpparam.packageName)) continue;
            if (FeatureRegistry.UNIVERSAL_SPLASH_SKIP.equals(entry.requiredSubFeatureId)) {
                // Cold and warm ownership is decided separately inside the universal hook.
                // Existing application-store dedicated hook remains the exclusive owner.
                if ("com.tencent.android.qqdownloader".equals(lpparam.packageName)&&config.isEnabled("yingyongbao"))continue;
            }
            String reportId = entry.requiredSubFeatureId != null ? entry.requiredSubFeatureId : entry.featureId;
            if ("com.sockc.unicomhook.TiktokFeedHook".equals(entry.delegateClassName)) reportId = "tiktok.feed_ads";
            if(!HookDispatchPolicy.eligible(entry.delegateClassName,lpparam.packageName,lpparam.processName))continue;
            HookDispatchPolicy.Result previous=dispatch.result(entry.delegateClassName);
            if(previous!=null){
                ConfigProvider.reportHookResult(context,lpparam.packageName,reportId,previous.success,previous.error);
                continue;
            }
            try {
                Class<?> hookClass =
                        XposedHelpers.findClass(
                                HookDispatchPolicy.delegate(entry.delegateClassName),
                                SMainHook.class
                                        .getClassLoader()
                        );

                Object hook =
                        hookClass.getDeclaredConstructor()
                                .newInstance();

                if (!(hook
                        instanceof HookModule)) {
                    throw new IllegalStateException(
                            entry.delegateClassName
                                    + " 未实现 HookModule"
                    );
                }

                ((HookModule) hook)
                        .handleLoadPackage(
                                lpparam
                        );

                dispatch.record(entry.delegateClassName,true,null);
                ConfigProvider.reportHookResult(
                        context,
                        lpparam.packageName,
                        reportId,
                        true,
                        null
                );
            } catch (Throwable throwable) {
                String summary =
                        buildErrorSummary(
                                throwable
                        );

                XposedBridge.log(
                        TAG
                                + "Hook 初始化/执行失败 "
                                + entry.delegateClassName
                                + " for "
                                + lpparam.packageName
                                + ": "
                                + summary
                );

                dispatch.record(entry.delegateClassName,false,summary);
                ConfigProvider.reportHookResult(
                        context,
                        lpparam.packageName,
                        reportId,
                        false,
                        summary
                );
            }
        }
    }

    private String buildErrorSummary(
            Throwable throwable
    ) {
        if (throwable == null) {
            return "未知异常";
        }

        String name =
                throwable.getClass()
                        .getSimpleName();
        String message =
                throwable.getMessage();

        if (message == null
                || message.trim().isEmpty()) {
            return name;
        }

        return name
                + ": "
                + message;
    }
}
