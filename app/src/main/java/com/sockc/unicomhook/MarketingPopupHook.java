package com.sockc.unicomhook;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.PopupWindow;
import android.widget.CompoundButton;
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
    private final Map<Object, Presentation> presentations = new WeakHashMap<>();
     private String pkg;
    private boolean hello, specific, universal, notification;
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
        notification = config.isEnabled(FeatureRegistry.UNIVERSAL_TOOLS)
                && config.isUniversalAppEnabled(FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT, pkg);
        if (!specific && !universal && !notification) return;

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
            hooks += hook(Dialog.class,"dismiss",presentationStop());
            hooks += hook(PopupWindow.class,"dismiss",presentationStop());
            hooks += hook(Activity.class, "onPause", activityStop());
            hooks += hook(Activity.class, "onDestroy", activityStop());
            if (hooks == 0) throw new IllegalStateException("No popup UI hooks installed");
            installed = true;
            if (specific || universal) AdRuntimeStats.emit(statFeature(),"compatible",1);
            if (notification) AdRuntimeStats.emit(FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT,"compatible",1);
            XposedBridge.log(TAG + "enabled package=" + pkg + " specific=" + specific
                    + " universal=" + universal + " hooks=" + hooks);
        }
    }

    private String statFeature() { return specific ? "hello" : FeatureRegistry.UNIVERSAL_MARKETING_POPUP; }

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

    private XC_MethodHook presentationStop(){return new XC_MethodHook(){
        @Override protected void afterHookedMethod(MethodHookParam p){guarded(()->stopPresentation(p.thisObject));}
    };}
    private void stopPresentation(Object owner){Presentation old=presentations.remove(owner);if(old!=null)handler.removeCallbacks(old);}
    private void watchPresentation(Object owner, View root, String source) {
        if(root==null||!pkg.equals(root.getContext().getPackageName()))return;
        stopPresentation(owner);
        if(presentations.size()>=32)return;
        clicked.keySet().removeIf(v -> descendantOf(v, root));
        attempts.keySet().removeIf(v -> descendantOf(v, root));
        Presentation task=new Presentation(owner,root,source);presentations.put(owner,task);handler.post(task);
    }
    private final class Presentation implements Runnable{
        final WeakReference<Object> owner;final WeakReference<View> root;final String source;
        final long[] delays={0,100,300,700,1500,3000,6000,10000,15000};
        int step;
        Presentation(Object o,View r,String source){owner=new WeakReference<>(o);root=new WeakReference<>(r);this.source=source;}
        @Override public void run(){guarded(()->{
            Object o=owner.get();View r=root.get();
            if(o==null)return;
            if(presentations.get(o)!=this)return;
            if(r==null||(o instanceof Dialog&&!((Dialog)o).isShowing())||(o instanceof PopupWindow&&!((PopupWindow)o).isShowing())){stopPresentation(o);return;}
            scan(r,true,source);
            if(presentations.get(o)!=this)return;
            if(Boolean.TRUE.equals(clicked.get(r))||++step>=delays.length){stopPresentation(o);return;}
            handler.postDelayed(this,delays[step]-delays[step-1]);
        });}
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
        final WeakReference<View> root;
        boolean active = true;
        long last;
        boolean pending;
        final ViewTreeObserver.OnGlobalLayoutListener listener = this::schedule;
        final Runnable task;
        Session(View root) {
            this.root = new WeakReference<>(root);
            task = () -> guarded(() -> {
                pending = false;
                if (!active) return;
                View v=this.root.get();if(v==null||!v.isAttachedToWindow()){stop();return;}
                last = SystemClock.elapsedRealtime();
                scan(v, false, "activity");
            });
        }
        void schedule() {
            if (!active || pending) return;
            pending = true;
            handler.postDelayed(task, Math.max(0L, THROTTLE_MS - (SystemClock.elapsedRealtime() - last)));
        }
        void stop() {
            active = false;
            handler.removeCallbacks(task);
            View v=root.get();if(v!=null){ViewTreeObserver o=v.getViewTreeObserver();
            if(o.isAlive())o.removeOnGlobalLayoutListener(listener);}
        }
    }

    private static final class Snapshot {
        final StringBuilder content = new StringBuilder();
        final List<View> closes = new ArrayList<>();
        final List<View> notificationCloses = new ArrayList<>();
        boolean notificationPositive;
        int count;
        boolean knownLayout, truncated;
    }

    private void scan(View root, boolean separateWindow, String source) {
        if(RewardedAdEngine.ordinaryProtected()||OrdinaryAdEngine.active())return;
        clicked.keySet().removeIf(v -> v == null || !v.isAttachedToWindow() || !v.isShown());
        if (!visible(root) || (separateWindow && Boolean.TRUE.equals(clicked.get(root)))) return;
        if (!separateWindow) {
            scanOverlays(root, root, source, new int[]{0}, 0);
            return;
        }
        Snapshot s = new Snapshot();
        collect(root, s, 0);
        if (s.truncated) return;
        if (tryNotification(root,s,source)) return;
        if ((!specific && !universal) || NotificationPromptPolicy.topic(s.content.toString())) return;
        for (View close : s.closes) {
            View click = clickTarget(close);
            if (click == null || !descendantOf(click, root) || Boolean.TRUE.equals(clicked.get(click))) continue;
            if (tryClose(root, click, close, s, source)) return;
        }
    }

    private boolean scanOverlays(View v, View root, String source, int[] visited, int depth) {
        if (!visible(v) || depth > 32 || ++visited[0] > 1000) return false;
        // Never use text from the Activity background as promotion evidence.
        boolean modal=MarketingPopupPolicy.modalContainer(id(v), v.getClass().getSimpleName());
        boolean banner=notification && NotificationPromptPolicy.bannerContainer(id(v),v.getClass().getSimpleName());
        if (v != root && (modal || banner)) {
            Snapshot local = new Snapshot();
            collect(v, local, 0);
            if (!local.truncated) {
                if (tryNotification(v,local,source)) return true;
                if (NotificationPromptPolicy.topic(local.content.toString())) return false;
                if (modal && (specific || universal)) for (View close : local.closes) {
                    View click = clickTarget(close);
                    if (click != null && descendantOf(click, v)
                            && !Boolean.TRUE.equals(clicked.get(click))
                            && tryClose(v, click, close, local, source)) return true;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)v;
            // Last-added overlay children normally render above the business page.
            for (int i = group.getChildCount() - 1; i >= 0 && visited[0] <= 1000; i--) {
                if (scanOverlays(group.getChildAt(i), root, source, visited, depth + 1)) return true;
            }
        }
        return false;
    }

    private boolean descendantOf(View child, View root) {
        for (View v = child; v != null;) {
            if (v == root) return true;
            ViewParent parent = v.getParent();
            v = parent instanceof View ? (View)parent : null;
        }
        return false;
    }

    private boolean tryNotification(View panel, Snapshot s, String source) {
        if (!notification || !NotificationPromptPolicy.eligible(s.content.toString(),s.notificationPositive)) return false;
        View best=null;
        int bestRank=0;
        for (View close:s.notificationCloses) {
            if (close instanceof CompoundButton) continue;
            int rank=NotificationPromptPolicy.declineRank(id(close),label(close));
            if (rank<=bestRank) continue;
            View click=notificationClickTarget(close,panel,rank);
            if (click!=null && !Boolean.TRUE.equals(clicked.get(click))) {
                best=click;bestRank=rank;
            }
        }
        if(best==null) return false;
        return performClose(panel,best,FeatureRegistry.UNIVERSAL_NOTIFICATION_PROMPT,source,"notification_prompt");
    }

    private String label(View v) {
        CharSequence value=v instanceof TextView?((TextView)v).getText():v.getContentDescription();
        return value==null?"":value.toString();
    }

    private View notificationClickTarget(View source,View panel,int rank) {
        View v=source;
        for(int i=0;i<3&&v!=null&&v!=panel;i++) {
            float density=v.getResources().getDisplayMetrics().density;
            // Explicit decline buttons can be full width; icon-only closes stay small.
            if(v instanceof CompoundButton) return null;
            if(v.isClickable()&&v.isEnabled()&&visible(v)&&v.getWidth()<=(rank>=2?460:120)*density
                    &&v.getHeight()<=96*density && descendantOf(v,panel)) {
                if (v!=source && v instanceof ViewGroup && ((ViewGroup)v).getChildCount()>1) return null;
                if (NotificationPromptPolicy.positive(label(v))) return null;
                return v;
            }
            ViewParent parent=v.getParent();v=parent instanceof View?(View)parent:null;
        }
        return null;
    }

    private boolean tryClose(View panel, View click, View close, Snapshot s, String source) {
        boolean known = s.knownLayout && MarketingPopupPolicy.knownHelloClose(id(close));
        MarketingPopupPolicy.Category category = MarketingPopupPolicy.classify(s.content.toString(), hello, known);
        if (!enabled(category)) return false;
        return performClose(panel,click,statFeature(),source,category.name());
    }

    private boolean performClose(View panel,View click,String feature,String source,String category) {
        long now = SystemClock.elapsedRealtime();
        Long last = attempts.get(click);
        if (last != null && now - last < 1200L) return false;
        attempts.put(click, now);
        if (!visible(click) || !click.isEnabled()) return false;
        // Mark before clicking to prevent synchronous re-entry.
        clicked.put(click, true);
        boolean success = false;
        try { success = NativeCloseGuard.click(click); }
        finally { if (!success) clicked.remove(click); }
        if (success) {
            if (!"activity".equals(source)) clicked.put(panel, true);
            AdRuntimeStats.emit(feature,"requested",1);
            WeakReference<View> panelRef=new WeakReference<>(panel);
            WeakReference<View> clickRef=new WeakReference<>(click);
            handler.postDelayed(() -> guarded(() -> {
                View a=panelRef.get(), b=clickRef.get();
                if(a==null||b==null||!visible(a)||!visible(b)) {
                    AdRuntimeStats.emit(feature,"confirmed",1);
                } else {
                    // Keep the dedupe marker: do not blindly hammer a close button.
                    AdRuntimeStats.emit(feature,"fallback",1);
                }
            }), 400);
            XposedBridge.log(TAG + "native close package=" + pkg + " category=" + category
                    + " source=" + source + " closeId=" + id(click));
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
        CharSequence value = v instanceof TextView ? ((TextView)v).getText() : desc;
        String label = value == null ? "" : value.toString();
        if (MarketingPopupPolicy.knownHelloLayout(rid)) s.knownLayout = true;
        if (NotificationPromptPolicy.positive(label) && hasActionTarget(v)) s.notificationPositive=true;
        int decline=NotificationPromptPolicy.declineRank(rid,label);
        if(decline>0 && s.notificationCloses.size()<16) s.notificationCloses.add(v);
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

    private boolean hasActionTarget(View source) {
        View v=source;
        for(int i=0;i<3&&v!=null;i++) {
            if(v instanceof CompoundButton) return false;
            float density=v.getResources().getDisplayMetrics().density;
            if(v.isClickable()&&v.isEnabled()&&visible(v)&&v.getWidth()<=460*density&&v.getHeight()<=96*density) {
                if(v!=source && v instanceof ViewGroup && ((ViewGroup)v).getChildCount()>1) return false;
                return true;
            }
            ViewParent parent=v.getParent(); v=parent instanceof View?(View)parent:null;
        }
        return false;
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
