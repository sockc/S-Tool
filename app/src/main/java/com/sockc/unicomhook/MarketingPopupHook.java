package com.sockc.unicomhook;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.PopupWindow;
import android.widget.TextView;

import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;
import com.sockc.unicomhook.compat.XposedHelpers;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Main-process, opt-in, UI-only marketing popup closer. */
public final class MarketingPopupHook implements HookModule {
    private static final String TAG = "S-Tool/MarketingPopup: ";
    private static final String HELLO = "com.jingyao.easybike";
    private static final int MAX_NODES = 420;
    private static final int MAX_CLOSE = 8;
    private static final long THROTTLE_MS = 300L;
    private static boolean installed;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<Activity, Session> sessions = new WeakHashMap<>();
    private final Map<View, Boolean> clicked = new WeakHashMap<>();
    private final Map<View, Long> attempts = new WeakHashMap<>();
    private final Map<Object, Integer> presentations = new WeakHashMap<>();
    private int sequence;
    private String pkg;
    private boolean hello, specific, universal;
    private HookConfig config;

    @Override public void handleLoadPackage(LoadPackageParam p) {
        if (p == null || p.packageName == null) return;
        pkg = p.packageName;
        if ("android".equals(pkg) || "com.android.systemui".equals(pkg)
                || "com.android.settings".equals(pkg) || "com.sockc.unicomhook".equals(pkg)
                || (p.processName != null && !pkg.equals(p.processName))) return;
        config = HookConfig.load();
        hello = HELLO.equals(pkg);
        specific = hello && config.isEnabled("hello");
        universal = config.isEnabled(FeatureRegistry.UNIVERSAL_TOOLS)
                && config.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_MARKETING_POPUP, pkg);
        if (!specific && !universal) return;

        synchronized (MarketingPopupHook.class) {
            if (installed) return;
            int hooks = 0;
            hooks += hook(Dialog.class, "show", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    guarded(() -> {
                        Dialog d = (Dialog) p.thisObject;
                        Window w = d.getWindow();
                        if (w != null && d.isShowing()) {
                            watchPresentation(d, w.getDecorView(), "dialog");
                        }
                    });
                }
            });
            hooks += hook(PopupWindow.class, "showAtLocation", View.class, int.class,
                    int.class, int.class, popupCallback());
            hooks += hook(PopupWindow.class, "showAsDropDown", View.class, int.class,
                    int.class, int.class, popupCallback());
            hooks += hook(Activity.class, "onResume", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    guarded(() -> startActivity((Activity) p.thisObject));
                }
            });
            hooks += hook(Activity.class, "onPause", activityStop());
            hooks += hook(Activity.class, "onDestroy", activityStop());
            if (hooks == 0) throw new IllegalStateException("No popup UI hooks installed");
            installed = true;
            XposedBridge.log(TAG + "enabled package=" + pkg + " specific=" + specific
                    + " universal=" + universal + " hooks=" + hooks);
        }
    }

    private int hook(Class<?> owner, String name, Object... args) {
        try {
            XposedHelpers.findAndHookMethod(owner, name, args);
            return 1;
        } catch (Throwable t) {
            XposedBridge.log(TAG + "unavailable " + owner.getSimpleName() + "." + name
                    + " " + t.getClass().getSimpleName());
            return 0;
        }
    }

    private XC_MethodHook popupCallback() {
        return new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                guarded(() -> {
                    PopupWindow popup = (PopupWindow) p.thisObject;
                    if (popup.isShowing()) watchPresentation(popup, popup.getContentView(), "popup");
                });
            }
        };
    }

    private XC_MethodHook activityStop() {
        return new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                guarded(() -> stopActivity((Activity) p.thisObject));
            }
        };
    }

    private void guarded(Runnable action) {
        try {
            if (Looper.myLooper() == Looper.getMainLooper()) action.run();
            else handler.post(() -> guarded(action));
        } catch (Throwable t) {
            XposedBridge.log(TAG + "UI scan failed " + t.getClass().getSimpleName());
        }
    }

    private void watchPresentation(Object owner, View root, String source) {
        if (root == null || !pkg.equals(root.getContext().getPackageName())) return;
        final int generation = ++sequence;
        presentations.put(owner, generation);
        WeakReference<Object> ownerRef = new WeakReference<>(owner);
        WeakReference<View> rootRef = new WeakReference<>(root);
        // Reset only on a fresh native show, allowing the same window to appear again.
        clicked.remove(root);
        attempts.remove(root);
        for (long delay : new long[]{0, 100, 300, 700, 1500, 3000, 6000}) {
            handler.postDelayed(() -> guarded(() -> {
                Object o = ownerRef.get();
                View r = rootRef.get();
                if (o == null || r == null || !Integer.valueOf(generation).equals(presentations.get(o))) return;
                if (o instanceof Dialog && !((Dialog)o).isShowing()) return;
                if (o instanceof PopupWindow && !((PopupWindow)o).isShowing()) return;
                scan(r, true, source);
            }), delay);
        }
    }

    private void startActivity(Activity activity) {
        if (!pkg.equals(activity.getPackageName()) || activity.isFinishing()
                || activity.isDestroyed() || sessions.containsKey(activity)) return;
        View root = activity.getWindow().getDecorView();
        if (root == null) return;
        Session s = new Session(root);
        sessions.put(activity, s);
        ViewTreeObserver observer = root.getViewTreeObserver();
        if (observer.isAlive()) observer.addOnGlobalLayoutListener(s.listener);
        s.schedule();
    }

    private void stopActivity(Activity activity) {
        Session s = sessions.remove(activity);
        if (s != null) s.stop();
    }

    private final class Session {
        final View root;
        boolean active = true;
        long last;
        boolean pending;
        final ViewTreeObserver.OnGlobalLayoutListener listener = this::schedule;
        final Runnable task = () -> guarded(() -> {
            pending = false;
            if (!active) return;
            last = SystemClock.elapsedRealtime();
            scan(root, false, "activity");
        });
        Session(View root) { this.root = root; }
        void schedule() {
            if (!active || pending) return;
            pending = true;
            handler.postDelayed(task, Math.max(0L, THROTTLE_MS - (SystemClock.elapsedRealtime() - last)));
        }
        void stop() {
            active = false;
            handler.removeCallbacks(task);
            ViewTreeObserver o = root.getViewTreeObserver();
            if (o.isAlive()) o.removeOnGlobalLayoutListener(listener);
        }
    }

    private static final class Snapshot {
        final StringBuilder content = new StringBuilder();
        final List<View> closes = new ArrayList<>();
        int count;
        boolean knownLayout, truncated;
    }

    private void scan(View root, boolean separateWindow, String source) {
        if (!visible(root) || (separateWindow && Boolean.TRUE.equals(clicked.get(root)))) return;
        Snapshot s = new Snapshot();
        collect(root, s, 0);
        if (s.truncated || s.closes.isEmpty()) return;
        for (View close : s.closes) {
            View click = clickTarget(close);
            if (click == null || Boolean.TRUE.equals(clicked.get(click))) continue;
            if (separateWindow) {
                if (tryClose(root, click, close, s, source)) return;
            } else {
                // Activity background text is not evidence. Only inspect an explicitly
                // identified overlay ancestor below the whole Activity decor root.
                ViewParent parent = close.getParent();
                for (int depth = 0; parent instanceof View && parent != root && depth < 8; depth++) {
                    View panel = (View) parent;
                    if (MarketingPopupPolicy.modalContainer(id(panel), panel.getClass().getSimpleName())) {
                        Snapshot local = new Snapshot();
                        collect(panel, local, 0);
                        if (!local.truncated && tryClose(panel, click, close, local, source)) return;
                        break;
                    }
                    parent = panel.getParent();
                }
            }
        }
        // Re-enable a previously clicked inline button only when it was actually
        // detached or hidden. A normal window can be presented again via show().
        clicked.keySet().removeIf(v -> v == null || !v.isAttachedToWindow() || !v.isShown());
    }

    private boolean tryClose(View panel, View click, View close, Snapshot s, String source) {
        boolean known = s.knownLayout && MarketingPopupPolicy.knownHelloClose(id(close));
        MarketingPopupPolicy.Category category = MarketingPopupPolicy.classify(s.content.toString(), hello, known);
        if (!enabled(category)) return false;
        long now = SystemClock.elapsedRealtime();
        Long last = attempts.get(click);
        if (last != null && now - last < 1200L) return false;
        attempts.put(click, now);
        if (!visible(click) || !click.isEnabled()) return false;
        // Mark before clicking to prevent synchronous re-entry.
        clicked.put(click, true);
        boolean success = false;
        try { success = click.performClick(); }
        finally { if (!success) clicked.remove(click); }
        if (success) {
            if (!"activity".equals(source)) clicked.put(panel, true);
            XposedBridge.log(TAG + "native close package=" + pkg + " category=" + category
                    + " source=" + source + " closeId=" + id(close));
        }
        return success;
    }

    private boolean enabled(MarketingPopupPolicy.Category c) {
        if (c == MarketingPopupPolicy.Category.NONE) return false;
        // Hello's category switches take precedence if its dedicated master is enabled.
        if (!specific) return universal && c != MarketingPopupPolicy.Category.LOAN;
        switch (c) {
            case HOME: return config.isEnabled("hello", "hello.home_popup");
            case REWARD: return config.isEnabled("hello", "hello.reward_popup");
            case RIDE: return config.isEnabled("hello", "hello.ride_popup");
            case LOAN: return config.isEnabled("hello", "hello.loan_popup");
            default: return false;
        }
    }

    private void collect(View v, Snapshot s, int depth) {
        if (v == null || !visible(v)) return;
        if (depth > 32 || ++s.count > MAX_NODES) { s.truncated = true; return; }
        String rid = id(v);
        CharSequence desc = v.getContentDescription();
        String label = v instanceof TextView ? ((TextView)v).getText().toString()
                : desc == null ? "" : desc.toString();
        if (MarketingPopupPolicy.knownHelloLayout(rid)) s.knownLayout = true;
        boolean close = MarketingPopupPolicy.closeControl(rid, label);
        if (!close) {
            append(s, label);
            if (desc != null && !label.contentEquals(desc)) append(s, desc.toString());
        } else if (s.closes.size() < MAX_CLOSE) {
            s.closes.add(v);
        } else {
            s.truncated = true;
        }
        if (v instanceof ViewGroup && !s.truncated) {
            ViewGroup group = (ViewGroup)v;
            for (int i = 0; i < group.getChildCount() && !s.truncated; i++)
                collect(group.getChildAt(i), s, depth + 1);
        }
    }

    private void append(Snapshot s, String value) {
        if (value == null || value.isEmpty()) return;
        if (s.content.length() + value.length() > 16000) { s.truncated = true; return; }
        s.content.append(' ').append(value);
    }

    private View clickTarget(View source) {
        View v = source;
        for (int i = 0; i < 3 && v != null; i++) {
            float density = v.getResources().getDisplayMetrics().density;
            if (v.isClickable() && v.isEnabled() && visible(v)
                    && v.getWidth() <= 120 * density && v.getHeight() <= 100 * density) return v;
            ViewParent p = v.getParent();
            v = p instanceof View ? (View)p : null;
        }
        return null;
    }

    private boolean visible(View v) {
        return v != null && v.isAttachedToWindow() && v.isShown() && v.getAlpha() > 0.05f
                && v.getGlobalVisibleRect(new Rect());
    }

    private String id(View v) {
        try { return v.getId() == View.NO_ID ? "" : v.getResources().getResourceEntryName(v.getId()); }
        catch (Throwable ignored) { return ""; }
    }
}
