package com.sockc.unicomhook;

import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Opt-in through TikTok subfeatures. No global collection hooks or network blocking. */
public final class TiktokFeedHook implements HookModule {
    private static final String TAG = "S-Tool/TikTokFeed: ";
    private static final String PACKAGE = "com.zhiliaoapp.musically";
    private static final String FEED = "com.ss.android.ugc.aweme.feed.model.FeedItemList";
    private static final String AWEME = "com.ss.android.ugc.aweme.feed.model.Aweme";
    private final AtomicInteger removed = new AtomicInteger();
    private final AtomicInteger failures = new AtomicInteger();
    private volatile boolean disabled;

    @Override public void handleLoadPackage(LoadPackageParam p) {
        if (p == null || !PACKAGE.equals(p.packageName) || p.classLoader == null
                || (p.processName != null && !PACKAGE.equals(p.processName))) return;
        HookConfig config = HookConfig.load();
        TiktokFeedPolicy.Options options = new TiktokFeedPolicy.Options(
                config.isEnabled("tiktok", "tiktok.feed_ads"),
                config.isEnabled("tiktok", "tiktok.paid_promotion"),
                config.isEnabled("tiktok", "tiktok.shop"),
                config.isEnabled("tiktok", "tiktok.live"),
                config.isEnabled("tiktok", "tiktok.photos"));
        boolean preload = config.isEnabled("tiktok", "tiktok.preload_ads");
        if (!options.enabled() && !preload) return;
        try {
            Class<?> feed = Class.forName(FEED, false, p.classLoader);
            Class<?> aweme = Class.forName(AWEME, false, p.classLoader);
            TiktokFeedPolicy policy = new TiktokFeedPolicy(aweme, options);
            Field items = listField(feed, "items");
            Field preloadAds = listField(feed, "preloadAds");
            int hooks = 0;
            for (Method m : feed.getDeclaredMethods()) {
                if (Modifier.isStatic(m.getModifiers()) || Modifier.isAbstract(m.getModifiers())
                        || m.isBridge() || m.isSynthetic()) continue;
                String name = m.getName();
                boolean regular = options.enabled() && ("getItems".equals(name)
                        || "getAwemeList".equals(name) || "setItems".equals(name)
                        || "setAwemeList".equals(name));
                boolean ads = preload && ("getPreloadAds".equals(name) || "setPreloadAds".equals(name));
                if (!regular && !ads) continue;
                Class<?>[] params = m.getParameterTypes();
                boolean getter = name.startsWith("get") && params.length == 0
                        && List.class.isAssignableFrom(m.getReturnType())
                        && m.getReturnType().isAssignableFrom(ArrayList.class);
                boolean setter = name.startsWith("set") && params.length == 1
                        && List.class.isAssignableFrom(params[0])
                        && params[0].isAssignableFrom(ArrayList.class);
                if (!getter && !setter) continue;
                try {
                    m.setAccessible(true);
                    XposedBridge.hookMethod(m, new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam param) {
                            if (disabled || !setter || !(param.args[0] instanceof List)) return;
                            List<?> input = (List<?>)param.args[0];
                            List<?> output = filter(input, policy, ads);
                            if (output != input) param.args[0] = output;
                        }
                        @Override protected void afterHookedMethod(MethodHookParam param) {
                            if (disabled || !getter || param.hasThrowable()
                                    || !(param.getResult() instanceof List)) return;
                            List<?> input = (List<?>)param.getResult();
                            List<?> output = filter(input, policy, ads);
                            if (output != input) {
                                // Keep the stored field coherent only if this getter returned
                                // that exact field. Do not overwrite separately generated lists.
                                replaceFieldIfSame(param.thisObject, ads ? preloadAds : items, input, output);
                                param.setResult(output);
                            }
                        }
                    });
                    hooks++;
                    XposedBridge.log(TAG + "installed " + name);
                } catch (Throwable t) {
                    XposedBridge.log(TAG + "skip " + name + " " + t.getClass().getSimpleName());
                }
            }
            // Known response conversion class in newer versions. Only methods
            // returning the exact FeedItemList type are eligible.
            try {
                Class<?> converter = Class.forName("com.ss.android.ugc.tiktok.ConvertHelper", false, p.classLoader);
                for (Method m : converter.getDeclaredMethods()) {
                    if (m.getReturnType() != feed || Modifier.isAbstract(m.getModifiers())
                            || m.isBridge() || m.isSynthetic()) continue;
                    try {
                        m.setAccessible(true);
                        XposedBridge.hookMethod(m, new XC_MethodHook() {
                            @Override protected void afterHookedMethod(MethodHookParam param) {
                                if (disabled || param.hasThrowable() || param.getResult() == null) return;
                                Object response = param.getResult();
                                if (options.enabled()) filterField(response, items, policy, false);
                                if (preload) filterField(response, preloadAds, policy, true);
                            }
                        });
                        hooks++;
                        XposedBridge.log(TAG + "installed response conversion " + m.getName());
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + "skip response conversion " + t.getClass().getSimpleName());
                    }
                }
            } catch (Throwable t) {
                XposedBridge.log(TAG + "response conversion unavailable " + t.getClass().getSimpleName());
            }
            AdRuntimeStats.emit("tiktok.feed_ads",hooks==0?"unsupported":"compatible",1);
            XposedBridge.log(TAG + (hooks == 0 ? "unsupported feed ABI; untouched" : "active hooks=" + hooks));
        } catch (Throwable t) {
            AdRuntimeStats.emit("tiktok.feed_ads","unsupported",1);
            XposedBridge.log(TAG + "unavailable; feed untouched " + t.getClass().getSimpleName());
        }
    }

    private Field listField(Class<?> owner, String name) {
        try {
            Field f = owner.getDeclaredField(name);
            if (Modifier.isStatic(f.getModifiers()) || Modifier.isFinal(f.getModifiers())
                    || !List.class.isAssignableFrom(f.getType())
                    || !f.getType().isAssignableFrom(ArrayList.class)) return null;
            f.setAccessible(true);
            return f;
        } catch (Throwable ignored) { return null; }
    }

    private void replaceFieldIfSame(Object owner, Field field, List<?> before, List<?> after) {
        if (owner == null || field == null) return;
        try {
            if (field.get(owner) == before) field.set(owner, after);
        } catch (Throwable ignored) {
            // Getter still returns a filtered result; unsupported fields stay unchanged.
        }
    }

    private void filterField(Object owner, Field field, TiktokFeedPolicy policy, boolean preload) {
        if (field == null || disabled) return;
        try {
            Object value = field.get(owner);
            if (!(value instanceof List)) return;
            List<?> before = (List<?>)value;
            List<?> after = filter(before, policy, preload);
            if (before != after) replaceFieldIfSame(owner, field, before, after);
        } catch (Throwable ignored) {}
    }

    private List<?> filter(List<?> input, TiktokFeedPolicy policy, boolean preload) {
        try {
            List<?> output = preload && !input.isEmpty() ? new ArrayList<>() : policy.filter(input);
            if (output != input) {
                int delta=Math.max(0,input.size()-output.size());
                AdRuntimeStats.emit("tiktok.feed_ads","filtered",delta);
                int count = removed.addAndGet(delta);
                if (count <= 20 || count % 25 == 0)
                    XposedBridge.log(TAG + "filtered list entries=" + count);
            }
            return output;
        } catch (Throwable t) {
            if (failures.incrementAndGet() >= 3) disabled = true;
            AdRuntimeStats.emit("tiktok.feed_ads","fallback",1);
            XposedBridge.log(TAG + "filter failed; original list retained; disabled=" + disabled
                    + " " + t.getClass().getSimpleName());
            return input;
        }
    }
}
