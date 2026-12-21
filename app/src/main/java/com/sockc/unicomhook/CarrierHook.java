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

    static void install(ClassLoader loader, boolean showCarrier, boolean showLunar) {
        if (!showCarrier && !showLunar) return;
        if (showCarrier) try {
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
                    try { if (showCarrier) spn.setBoolean(null, true); } catch (Throwable e) { log("split", e); }
                }
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (p.hasThrowable()) return;
                    try {
                        if (showCarrier) addSplitClock(entrance,p.thisObject);
                        if (showLunar) addLunarDate(entrance,p.thisObject);
                    }
                    catch (Throwable e) { log("stacked clock",e); }
                }
            };
            XposedBridge.hookMethod(entrance.getDeclaredMethod("onInit"), init);
            if (showCarrier) XposedBridge.hookMethod(options.getDeclaredMethod("loadAppFeature", android.content.Context.class),
                    new XC_MethodHook() {
                        @Override protected void afterHookedMethod(MethodHookParam p) {
                            if (!p.hasThrowable()) try { spn.setBoolean(null,true); }
                            catch (Throwable e) { log("reload",e); }
                        }
                    });
            XposedBridge.log(TAG + "split installed");
        } catch (Throwable error) { log("split", error); }

        if (showCarrier) try {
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

    // Keep the status row untouched. The vendor animates dateContainer together
    // with the edit/settings buttons. Both text rows should follow that motion.
    private static void addSplitClock(Class<?> type,Object component) throws Exception {
        Object carrier=field(type,"clockView").get(component);
        if (!(carrier instanceof TextView) ||
                !carrier.getClass().getName().equals(QS+"widget.OplusQSCarrierText")) return;
        FrameLayout box=(FrameLayout)field(type,"dateContainer").get(component);
        TextView date=(TextView)field(type,"dateView").get(component);
        if (box==null || date==null || date.getParent()!=box || box.getChildCount()!=1 ||
                !(date.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;

        Object factory=field(type,"quickEntrance").get(component);
        Method create=factory.getClass().getDeclaredMethod("getClockView");
        create.setAccessible(true);
        TextView clock=(TextView)create.invoke(factory);
        if (clock==null || clock.getParent()!=null) return;
        int gap=Math.max(1,Math.round(box.getResources().getDisplayMetrics().density));
        View entrance=(View)field(type,"view").get(component);
        TextView operator=(TextView)carrier;
        clock.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        clock.setIncludeFontPadding(false);
        clock.setTextColor(date.getCurrentTextColor());
        clock.setSelected(true);
        FrameLayout.LayoutParams lower=new FrameLayout.LayoutParams(
                (FrameLayout.LayoutParams)date.getLayoutParams());
        lower.gravity=Gravity.BOTTOM|Gravity.START;
        int originalMin=box.getMinimumHeight();
        box.addView(clock,0,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START));
        date.setLayoutParams(lower);
        box.setMinimumHeight(Math.max(originalMin,clock.getLineHeight()+gap+date.getLineHeight()
                +box.getPaddingTop()+box.getPaddingBottom()));

        box.setClipChildren(false);
        box.setClipToPadding(false);
        View.OnLayoutChangeListener fit=(v,l,t,r,b,ol,ot,or,ob)->{
            int h=clock.getHeight()+date.getHeight();
            if (clock.getHeight()==0 || date.getHeight()==0 || box.getHeight()==0) return;
            int padding=box.getPaddingTop()+box.getPaddingBottom();
            int min=Math.max(originalMin,h+gap+padding);
            if (box.getMinimumHeight()!=min) box.setMinimumHeight(min);
            // The OEM may constrain this row to the height of the action buttons.
            float scale=stackScale(box.getHeight()-padding,h,gap);
            float timeScale=Math.max(scale,Math.min(Math.min(1.15f,box.getWidth()/(float)Math.max(1,clock.getWidth())),
                    (box.getHeight()-padding-gap-date.getHeight()*scale)/clock.getHeight()));
            scaleLine(clock,timeScale,false);
            scaleLine(date,scale,true);
        };
        box.addOnLayoutChangeListener(fit);
        clock.addOnLayoutChangeListener(fit);
        date.addOnLayoutChangeListener(fit);
        final int[] pos=new int[2], top=new int[2];
        final int[] savedMargins={Integer.MIN_VALUE,Integer.MIN_VALUE};
        ViewTreeObserver.OnPreDrawListener tint=()->{
            if (entrance.getResources().getConfiguration().orientation==Configuration.ORIENTATION_PORTRAIT
                    && entrance.getLayoutParams() instanceof ViewGroup.MarginLayoutParams
                    && entrance.getTranslationY()==0 && box.getTranslationY()==0
                    && operator.isShown() && clock.getHeight()>0 && date.getHeight()>0) {
                ViewGroup.MarginLayoutParams lp=(ViewGroup.MarginLayoutParams)entrance.getLayoutParams();
                int bottom=Math.round(6*entrance.getResources().getDisplayMetrics().density);
                if (lp.topMargin>0 || lp.bottomMargin>bottom) {
                    if (savedMargins[0]==Integer.MIN_VALUE) {
                        savedMargins[0]=lp.topMargin; savedMargins[1]=lp.bottomMargin;
                    }
                    lp.topMargin=0;
                    lp.bottomMargin=Math.min(lp.bottomMargin,bottom);
                    entrance.setLayoutParams(lp);
                }
                operator.getLocationOnScreen(top);
                clock.getLocationOnScreen(pos);
                int minGap=gap*3;
                int free=Math.round(pos[1]-clock.getTranslationY())-(top[1]+operator.getHeight())-minGap;
                int shift=Math.min(Math.max(0,free),gap*10);
                if (clock.getTranslationY()!=-shift) clock.setTranslationY(-shift);
                if (date.getTranslationY()!=-shift) date.setTranslationY(-shift);
            } else {
                if (entrance.getResources().getConfiguration().orientation!=Configuration.ORIENTATION_PORTRAIT
                        && savedMargins[0]!=Integer.MIN_VALUE
                        && entrance.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams lp=(ViewGroup.MarginLayoutParams)entrance.getLayoutParams();
                    lp.topMargin=savedMargins[0];lp.bottomMargin=savedMargins[1];
                    savedMargins[0]=Integer.MIN_VALUE;
                    entrance.setLayoutParams(lp);
                }
                if (clock.getTranslationY()!=0) clock.setTranslationY(0);
                if (date.getTranslationY()!=0) date.setTranslationY(0);
            }
            if (clock.getCurrentTextColor()!=date.getCurrentTextColor())
                clock.setTextColor(date.getCurrentTextColor());
            return true;
        };
        clock.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                v.getViewTreeObserver().addOnPreDrawListener(tint);
            }
            @Override public void onViewDetachedFromWindow(View v) {
                v.getViewTreeObserver().removeOnPreDrawListener(tint);
            }
        });
        if (clock.isAttachedToWindow()) clock.getViewTreeObserver().addOnPreDrawListener(tint);
        XposedBridge.log(TAG+"native clock above date");
    }

    private static void addLunarDate(Class<?> type,Object component) throws Exception {
        TextView date=(TextView)field(type,"dateView").get(component);
        View entrance=(View)field(type,"view").get(component);
        View edit=(View)field(type,"editBtn").get(component);
        View settings=(View)field(type,"settingsButton").get(component);
        View more=(View)field(type,"moreBtn").get(component);
        if (date==null || entrance==null) return;
        new LunarDateLabel(date,entrance,new View[]{edit,settings,more}).attach();
    }

    static float stackScale(int available,int content,int gap) {
        if (content<=0 || available<=gap) return 1f;
        return Math.min(1f,(available-gap)/(float)content);
    }

    private static void scaleLine(TextView line,float scale,boolean bottom) {
        line.setPivotX(line.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL ? line.getWidth() : 0);
        line.setPivotY(bottom ? line.getHeight() : 0);
        line.setScaleX(scale);
        line.setScaleY(scale);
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
