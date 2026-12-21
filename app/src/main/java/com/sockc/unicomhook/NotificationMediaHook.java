package com.sockc.unicomhook;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.Looper;
import android.view.View;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** Restore only the existing OxygenOS music row in the unlocked notification shade. */
final class NotificationMediaHook {
    private static final String MANAGER =
            "com.oplus.systemui.statusbar.notification.customcard.OplusCustomRowControllerManager";
    private static boolean installed;

    static boolean isMediaService(String service) {
        return "268452006".equals(service) || "default_com.android.systemui_268452006".equals(service);
    }

    static boolean shouldShow(boolean requested, int state, boolean locked, int mediaRows) {
        return !requested && state == 0 && !locked && mediaRows > 0;
    }

    static synchronized void install(ClassLoader loader) {
        if (installed) return;
        try {
            Class<?> manager = loader.loadClass(MANAGER);
            Class<?> controller = loader.loadClass(
                    "com.oplus.systemui.statusbar.notification.customcard.OplusCustomRowController");
            Class<?> entry = loader.loadClass("com.android.systemui.plugins.custom.CustomRowEntry");
            Class<?> status = loader.loadClass("com.android.systemui.plugins.statusbar.StatusBarStateController");
            Field context = manager.getDeclaredField("context");
            Field state = manager.getDeclaredField("statusBarStateController");
            context.setAccessible(true);
            state.setAccessible(true);
            Method getState = status.getMethod("getState");
            Method rows = manager.getMethod("getOplusCustomRowControllerList");
            Method getEntry = controller.getMethod("getEntry");
            Method getService = entry.getMethod("getServiceId");
            Method getView = controller.getMethod("getOplusCustomRow");
            Method visibility = manager.getDeclaredMethod("setMediaControllerVisibility", boolean.class);
            Method update = manager.getDeclaredMethod("setCustomContainerControllerList", List.class, boolean.class);
            Inspector inspector = new Inspector(rows, getEntry, getService, getView, state, getState, context);

            XposedBridge.hookMethod(visibility, new XC_MethodHook() {
                private String last;
                @Override protected void beforeHookedMethod(MethodHookParam p) throws Throwable {
                    if (Looper.myLooper() != Looper.getMainLooper()) return;
                    boolean requested = Boolean.TRUE.equals(p.args[0]);
                    int status = inspector.state(p.thisObject);
                    boolean locked = inspector.locked(p.thisObject);
                    int count = inspector.count(p.thisObject);
                    boolean changed = shouldShow(requested, status, locked, count);
                    if (changed) p.args[0] = true;
                    String result = "request=" + requested + " state=" + status
                            + " locked=" + locked + " mediaRows=" + count + " override=" + changed;
                    if (!result.equals(last)) {
                        last = result;
                        XposedBridge.log("S-Tool/Media: visibility " + result);
                    }
                }
            });
            installed = true;
            try {
                XposedBridge.hookMethod(update, new XC_MethodHook() {
                    private String last;
                    @Override protected void afterHookedMethod(MethodHookParam p) throws Throwable {
                        if (p.hasThrowable() || Looper.myLooper() != Looper.getMainLooper()) return;
                        String result = inspector.describe(p.thisObject);
                        if (!result.equals(last)) {
                            last = result;
                            XposedBridge.log("S-Tool/Media: rows " + result);
                        }
                    }
                });
            } catch (Throwable e) {
                XposedBridge.log("S-Tool/Media: row diagnostics unavailable");
            }
            diagnostic(loader, "com.oplus.media.MediaSeedlingControlExImpl",
                    "isSupportMediaSeedlingOnNotification", "nativeSupport");
            diagnostic(loader, "com.oplus.systemui.media.livealert.MediaLiveAlertData",
                    "getShouldNotificationSeedlingCardHidden", "producerHidden");
            XposedBridge.log("S-Tool/Media: notification row hook installed");
        } catch (Throwable e) {
            XposedBridge.log("S-Tool/Media: unsupported " + e.getClass().getSimpleName());
        }
    }

    private static void diagnostic(ClassLoader loader, String type, String method, String label) {
        try {
            XposedBridge.hookMethod(loader.loadClass(type).getMethod(method), new XC_MethodHook() {
                private Object last;
                @Override protected synchronized void afterHookedMethod(MethodHookParam p) {
                    if (p.hasThrowable()) return;
                    Object value = p.getResult();
                    if (value instanceof Boolean && !value.equals(last)) {
                        last = value;
                        XposedBridge.log("S-Tool/Media: " + label + "=" + value);
                    }
                }
            });
        } catch (Throwable ignored) {
            XposedBridge.log("S-Tool/Media: diagnostic unavailable " + label);
        }
    }

    private static final class Inspector {
        final Method rows, entry, service, view, getState;
        final Field state, context;
        Inspector(Method rows, Method entry, Method service, Method view, Field state,
                  Method getState, Field context) {
            this.rows = rows; this.entry = entry; this.service = service; this.view = view;
            this.state = state; this.getState = getState; this.context = context;
        }
        int state(Object manager) throws ReflectiveOperationException {
            return ((Number) getState.invoke(state.get(manager))).intValue();
        }
        boolean locked(Object manager) throws ReflectiveOperationException {
            Context ctx = (Context) context.get(manager);
            KeyguardManager km = ctx == null ? null : ctx.getSystemService(KeyguardManager.class);
            return km == null || km.isKeyguardLocked();
        }
        boolean media(Object row) throws ReflectiveOperationException {
            if (row == null) return false;
            Object e = entry.invoke(row);
            return e != null && isMediaService((String) service.invoke(e));
        }
        int count(Object manager) throws ReflectiveOperationException {
            int count = 0;
            Object value = rows.invoke(manager);
            if (value instanceof List<?>) for (Object row : (List<?>) value) {
                if (media(row) && view.invoke(row) instanceof View) count++;
            }
            return count;
        }
        String describe(Object manager) throws ReflectiveOperationException {
            int count = 0, visible = 0, total = 0;
            Object value = rows.invoke(manager);
            if (value instanceof List<?>) for (Object row : (List<?>) value) {
                total++;
                if (!media(row)) continue;
                Object v = view.invoke(row);
                if (v instanceof View) {
                    count++;
                    if (((View) v).getVisibility() == View.VISIBLE) visible++;
                }
            }
            return "total=" + total + " media=" + count + " visible=" + visible;
        }
    }
}
