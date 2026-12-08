package com.sockc.unicomhook;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Read native model signals without modifying individual videos or their ad flags. */
final class TiktokFeedPolicy {
    static final class Options {
        final boolean ads, paid, shop, live, photos;
        Options(boolean ads, boolean paid, boolean shop, boolean live, boolean photos) {
            this.ads = ads; this.paid = paid; this.shop = shop;
            this.live = live; this.photos = photos;
        }
        boolean enabled() { return ads || paid || shop || live || photos; }
    }

    private static final String[] METHODS = {
            "isAd", "isSoftAd", "isPseudoAd", "getAwemeRawAd", "getAdId", "getCreativeId",
            "getCommerceVideoAuthInfo", "isBrandedContent", "isBrandOrganicContent",
            "getProductsCount", "getProductsInfo", "getIsLiveHasProduct",
            "isLive", "isImage", "isPhotoMode"
    };
    private static final String[] FIELDS = {"_isAd", "_isSoftAd", "brandedContentType", "brandOrganicType"};
    private final Map<Class<?>, Access> cache = new ConcurrentHashMap<>();
    private final Class<?> aweme;
    private final Options options;

    TiktokFeedPolicy(Class<?> aweme, Options options) {
        this.aweme = aweme;
        this.options = options;
    }

    private static final class Access {
        final Map<String, Method> methods = new HashMap<>();
        final Map<String, Field> fields = new HashMap<>();
        Access(Class<?> c) {
            for (String name : METHODS) {
                try {
                    Method m = c.getMethod(name);
                    if (!Modifier.isStatic(m.getModifiers()) && m.getReturnType() != Void.TYPE)
                        methods.put(name, m);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
            }
            for (String name : FIELDS) {
                for (Class<?> type = c; type != null; type = type.getSuperclass()) {
                    try {
                        Field f = type.getDeclaredField(name);
                        if (!Modifier.isStatic(f.getModifiers())) {
                            f.setAccessible(true);
                            fields.put(name, f);
                        }
                        break;
                    } catch (NoSuchFieldException ignored) {
                    } catch (RuntimeException | LinkageError ignored) { break; }
                }
            }
        }
    }

    private Access access(Object target) { return cache.computeIfAbsent(target.getClass(), Access::new); }
    private Object call(Object target, String name) {
        if (target == null) return null;
        try {
            Method m = access(target).methods.get(name);
            return m == null ? null : m.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) { return null; }
    }
    private Object field(Object target, String name) {
        if (target == null) return null;
        try {
            Field f = access(target).fields.get(name);
            return f == null ? null : f.get(target);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) { return null; }
    }
    private boolean flag(Object value) { return Boolean.TRUE.equals(value); }
    private boolean positive(Object value) { return value instanceof Number && ((Number)value).longValue() > 0L; }
    private boolean present(Object value) { return value instanceof Collection && !((Collection<?>)value).isEmpty(); }

    private boolean confirmedRawAd(Object raw) {
        return raw != null && (positive(call(raw, "getAdId")) || positive(call(raw, "getCreativeId")));
    }
    boolean shouldRemove(Object item) {
        if (item == null || !aweme.isInstance(item)) return false;
        if (options.ads && (flag(call(item, "isAd")) || flag(call(item, "isSoftAd"))
                || flag(call(item, "isPseudoAd")) || flag(field(item, "_isAd"))
                || flag(field(item, "_isSoftAd")) || confirmedRawAd(call(item, "getAwemeRawAd")))) return true;
        if (options.paid) {
            Object commerce = call(item, "getCommerceVideoAuthInfo");
            if (flag(call(commerce, "isBrandedContent")) || flag(call(commerce, "isBrandOrganicContent"))
                    || positive(field(commerce, "brandedContentType"))
                    || positive(field(commerce, "brandOrganicType"))) return true;
        }
        if (options.shop && (positive(call(item, "getProductsCount"))
                || present(call(item, "getProductsInfo")) || flag(call(item, "getIsLiveHasProduct")))) return true;
        if (options.live && flag(call(item, "isLive"))) return true;
        return options.photos && (flag(call(item, "isImage")) || flag(call(item, "isPhotoMode")));
    }

    /** Preserve identity for clean input; never mutate source lists or reorder survivors. */
    List<?> filter(List<?> input) {
        if (input == null || input.isEmpty() || !options.enabled()) return input;
        ArrayList<Object> output = null;
        int n = input.size();
        for (int i = 0; i < n; i++) {
            Object item = input.get(i);
            if (shouldRemove(item)) {
                if (output == null) {
                    output = new ArrayList<>(n);
                    output.addAll(input.subList(0, i));
                }
            } else if (output != null) output.add(item);
        }
        // Preserve an all-filtered batch until native cursor/refresh behavior
        // is verified on-device. Never create an empty primary feed response.
        return output == null || output.isEmpty() ? input : output;
    }
}
