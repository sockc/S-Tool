package com.sockc.unicomhook;

import android.content.res.Configuration;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** OxygenOS 16. Only runs in the explicitly scoped SystemUI process. */
final class CarrierHook {
    private static final String QS = "com.oplus.systemui.qs.";
    private static final String TAG = "S-Tool/Carrier: ";

    static void install(ClassLoader loader) {
        try {
            Class<?> text = loader.loadClass(QS + "widget.OplusQSCarrierText");
            Method usage = text.getDeclaredMethod("isSimEnabledShowDataUsage");
            if (!TextView.class.isAssignableFrom(text) || usage.getReturnType()!=boolean.class) return;
            XposedBridge.hookMethod(usage, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    p.setResult(false);
                }
            });
        } catch (Throwable error) { log("carrier widget", error); return; }

        try {
            Class<?> options = loader.loadClass("com.oplusos.systemui.common.feature.CustomizeFeatureOption");
            Field spn = options.getDeclaredField("sIsSeparateShowSpn");
            if (spn.getType()!=boolean.class || !Modifier.isStatic(spn.getModifiers())
                    || Modifier.isFinal(spn.getModifiers())) throw new NoSuchFieldException();
            spn.setAccessible(true);
            Class<?> entrance = loader.loadClass("com.oplus.systemui.plugins.qs.quickentrance.OplusQSQuickEntranceComponent");
            // Reapply after vendor feature reloads and before the header chooses clock vs SPN.
            XC_MethodHook init = new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    try { spn.setBoolean(null, true); } catch (Throwable e) { log("split", e); }
                }
            };
            XposedBridge.hookMethod(entrance.getDeclaredMethod("onInit"), init);
            XposedBridge.hookMethod(options.getDeclaredMethod("loadAppFeature", android.content.Context.class),
                    new XC_MethodHook() {
                        @Override protected void afterHookedMethod(MethodHookParam p) {
                            if (!p.hasThrowable()) try { spn.setBoolean(null,true); }
                            catch (Throwable e) { log("reload",e); }
                        }
                    });
            XposedBridge.log(TAG + "split installed");
        } catch (Throwable error) { log("split", error); }

        try {
            Class<?> footer = loader.loadClass(QS + "OplusQSFooterImpl");
            Field clock = field(footer,"mClockView"), carrier = field(footer,"mOplusQSCarrier");
            Field power = field(footer,"mIsInSuperPowerSaveMode"), restricted = field(footer,"mIsInWellBeingAssistantMode");
            XposedBridge.hookMethod(footer.getDeclaredMethod("onFinishInflate"), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (p.hasThrowable()) return;
                    try {
                        FrameLayout root = (FrameLayout)p.thisObject;
                        TextView time = (TextView)clock.get(root), source = (TextView)carrier.get(root);
                        if (time == null || source == null || time.getParent()!=source.getParent()) return;
                        new Classic(root,time,source,power,restricted).attach();
                    } catch (Throwable e) { log("classic layout",e); }
                }
            });
            XposedBridge.log(TAG + "classic installed");
        } catch (Throwable error) { log("classic",error); }
    }

    private static Field field(Class<?> type,String name) throws NoSuchFieldException {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void log(String stage,Throwable e) {
        XposedBridge.log(TAG + stage + " skipped: " + e.getClass().getSimpleName());
    }

    // Mirror the manufacturer's current text only in unused space beside the classic clock.
    // No SIM queries, no persistent listeners outside this view tree.
    private static final class Classic implements TextWatcher, View.OnLayoutChangeListener,
            View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
        boolean dirty=true;
        boolean lastNative, lastShown;
        int lastColor;
        float lastX, lastY;
        final FrameLayout root;
        final TextView clock, source, label;
        final Field power, restricted;
        Classic(FrameLayout root,TextView clock,TextView source,Field power,Field restricted) {
            this.root=root; this.clock=clock; this.source=source;
            this.power=power; this.restricted=restricted;
            label=new TextView(root.getContext());
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER_VERTICAL);
            label.setVisibility(View.INVISIBLE);
        }
        void attach() {
            root.addView(label,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START));
            root.addOnLayoutChangeListener(this);
            clock.addOnLayoutChangeListener(this);
            label.addOnLayoutChangeListener(this);
            source.addOnLayoutChangeListener(this);
            source.addTextChangedListener(this);
            root.addOnAttachStateChangeListener(this);
            if (root.isAttachedToWindow()) onViewAttachedToWindow(root);
        }
        @Override public void onViewAttachedToWindow(View v) {
            dirty=true;
            v.getViewTreeObserver().addOnPreDrawListener(this);
        }
        @Override public void onViewDetachedFromWindow(View v) {
            v.getViewTreeObserver().removeOnPreDrawListener(this);
        }
        @Override public boolean onPreDraw() {
            boolean nativeVisible=source.getVisibility()==View.VISIBLE && source.getAlpha()>0f;
            boolean shown=clock.isShown() && clock.getAlpha()>0f;
            if (dirty || shown!=lastShown || nativeVisible!=lastNative || lastColor!=clock.getCurrentTextColor()
                    || lastX!=clock.getX() || lastY!=clock.getY()) {
                dirty=false;
                lastNative=nativeVisible;
                lastShown=shown;
                lastColor=clock.getCurrentTextColor();
                lastX=clock.getX(); lastY=clock.getY();
                sync();
            }
            return true;
        }
        @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob) { dirty=true; }
        @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
        @Override public void onTextChanged(CharSequence s,int start,int before,int count) {}
        @Override public void afterTextChanged(Editable s) { dirty=true; }
        void sync() {
            try {
                label.setVisibility(View.INVISIBLE);
                if (TextUtils.isEmpty(source.getText()) || clock.getWidth()==0 || !lastShown || lastNative
                        || power.getBoolean(root) || restricted.getBoolean(root)
                        || root.getResources().getConfiguration().orientation!=Configuration.ORIENTATION_PORTRAIT
                        || root.getLayoutDirection()!=View.LAYOUT_DIRECTION_LTR) return;
                ViewGroup row=(ViewGroup)clock.getParent();
                if (row.getParent()!=root || source.getParent()!=row) return;
                int gap=Math.round(8*root.getResources().getDisplayMetrics().density);
                float x=clock.getX()+clock.getWidth()+gap, end=row.getWidth()-gap;
                for (int i=0;i<row.getChildCount();i++) {
                    View v=row.getChildAt(i);
                    if (v==clock || v.getVisibility()!=View.VISIBLE || v.getAlpha()<=0f) continue;
                    if (v==source) return;
                    if (v.getY()>=clock.getY()+clock.getHeight() || v.getY()+v.getHeight()<=clock.getY()) continue;
                    if (v.getX()+v.getWidth()>x) end=Math.min(end,v.getX()-gap);
                }
                int width=(int)(end-x);
                if (width<gap*6) return;
                if (!TextUtils.equals(label.getText(),source.getText())) label.setText(source.getText());
                if (label.getCurrentTextColor()!=lastColor) label.setTextColor(lastColor);
                if (label.getMaxWidth()!=width) label.setMaxWidth(width);
                if (label.getWidth()>width || label.getHeight()==0) return;
                label.setX(row.getX()+x);
                label.setY(row.getY()+clock.getY()+(clock.getHeight()-label.getHeight())/2f);
                label.setVisibility(View.VISIBLE);
            } catch (Throwable e) { label.setVisibility(View.INVISIBLE); }
        }
    }
}
