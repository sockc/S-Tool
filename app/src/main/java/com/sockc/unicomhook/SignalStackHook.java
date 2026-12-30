package com.sockc.unicomhook;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.os.SystemClock;
import android.telephony.SubscriptionManager;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.Space;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.WeakHashMap;
import java.util.ArrayList;

/** The OxygenOS 16 home and keyguard status bars only. Keep all other mobile indicators native. */
final class SignalStackHook {
    private static final String BINDER="com.oplus.systemui.statusbar.pipeline.mobile.ui.view.OplusStatusBarMobileViewBinder";
    private static final String ROOT="com.oplus.systemui.statusbar.phone.signal.widget.OplusModernStatusBarMobileView";
    private static final String MODEL="com.android.systemui.statusbar.pipeline.mobile.domain.model.SignalIconModel";
    private static final WeakHashMap<ImageView,Signal> MODELS=new WeakHashMap<>();
    private static final WeakHashMap<ViewGroup,Binding> ROOTS=new WeakHashMap<>();
    private static long selectionAt=-10000;
    private static int selected=-1;
    private static boolean installed;

    static synchronized void install(ClassLoader loader) {
        if(installed)return;
        XC_MethodHook.Unhook updateHook=null;
        try {
            Class<?> binder=loader.loadClass(BINDER), model=loader.loadClass(MODEL);
            Class<?> cell=loader.loadClass(MODEL+"$Cellular");
            Field level=cell.getField("level"), count=cell.getField("numberOfLevels");
            Field service=cell.getField("isInService"), changing=cell.getField("carrierNetworkChange");
            Field error=cell.getField("showExclamationMark");
            Class<?> location=loader.loadClass("com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.LocationBasedMobileViewModel");
            Method locationMethod=location.getMethod("getLocation");
            Method subscription=location.getMethod("getSubscriptionId");
            Method bind=null;
            for(Method m:binder.getDeclaredMethods()){
                Class<?>[] p=m.getParameterTypes();
                if(m.getName().equals("bindCustEx")&&p.length==5&&p[0]==location&&p[1]==ViewGroup.class) {
                    bind=m;break;
                }
            }
            if(bind==null)throw new NoSuchMethodException("bindCustEx");
            Method update=binder.getDeclaredMethod("bindCustEx$updateSignalIcon",ImageView.class,model);
            updateHook=XposedBridge.hookMethod(update,new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam p){
                    if(p.hasThrowable()||Looper.myLooper()!=Looper.getMainLooper())return;
                    try{
                        ImageView image=(ImageView)p.args[0];
                        Object value=p.args[1];
                        Signal next=null;
                        if(cell.isInstance(value)){
                            int n=count.getInt(value), l=level.getInt(value);
                            if(n>=2&&n<=6&&l>=0&&l<=n)
                                next=new Signal(l,n,service.getBoolean(value),changing.getBoolean(value),error.getBoolean(value));
                        }
                        if(next==null)MODELS.remove(image);else MODELS.put(image,next);
                        // A native bind can replace the drawable without changing the view.
                        ViewGroup root=mobileRoot(image);
                        Binding b=ROOTS.get(root);
                        if(b!=null) {
                            selectionAt=-10000;
                            b.refresh();
                        }
                    }catch(Throwable ignored){}
                }
            });
            XposedBridge.hookMethod(bind,new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    if(Looper.myLooper()!=Looper.getMainLooper())return;
                    try{
                        ViewGroup root=(ViewGroup)p.args[1];Binding old=ROOTS.get(root);
                        if(old==null)return;
                        Object vm=p.args[0],loc=locationMethod.invoke(vm);
                        String name=loc instanceof Enum?((Enum<?>)loc).name():null;
                        int sub=((Number)subscription.invoke(vm)).intValue();
                        if(SignalGeometryPolicy.sameLocation(old.location,name)&&old.subId==sub)return;
                        ROOTS.remove(root);old.release(root);
                        ImageView previous=old.image.get();if(previous!=null)MODELS.remove(previous);
                    }catch(Throwable ignored){ }
                }
                @Override protected void afterHookedMethod(MethodHookParam p){
                    if(p.hasThrowable()||Looper.myLooper()!=Looper.getMainLooper())return;
                    try{
                        Object vm=p.args[0]; ViewGroup root=(ViewGroup)p.args[1];
                        Object loc=locationMethod.invoke(vm);
                        String locationName=loc instanceof Enum?((Enum<?>)loc).name():null;
                        if(!SignalGeometryPolicy.eligible(locationName)||!ROOT.equals(root.getClass().getName()))return;
                        int sub=((Number)subscription.invoke(vm)).intValue();
                        int id=root.getResources().getIdentifier("mobile_signal","id","com.android.systemui");
                        View image=root.findViewById(id);
                        if(!(image instanceof ImageView)||sub<0)return;
                        Binding old=ROOTS.get(root);
                        if(old!=null){old.subId=sub;old.refresh();return;}
                        Binding b=new Binding(root,(ImageView)image,sub,locationName);
                        ROOTS.put(root,b);
                        root.addOnAttachStateChangeListener(b);
                        if(root.isAttachedToWindow())b.onViewAttachedToWindow(root);
                    }catch(Throwable e){XposedBridge.log("S-Tool/Signal: bind skipped "+e.getClass().getSimpleName());}
                }
            });
            // Keep native roaming visibility for restoration; hide only during a valid stack.
            try {
                Method roam=binder.getDeclaredMethod("bindCustEx$updateMobileRoaming",ImageView.class,Space.class,int.class);
                XposedBridge.hookMethod(roam,new XC_MethodHook(){
                    @Override protected void afterHookedMethod(MethodHookParam p){
                        if(p.hasThrowable()||Looper.myLooper()!=Looper.getMainLooper())return;
                        try{
                            ImageView icon=(ImageView)p.args[0];
                            if(icon==null)return;
                            Binding b=ROOTS.get(mobileRoot(icon));
                            if(b!=null){
                                b.recordNativeRoam(icon);
                                if(p.args[1] instanceof View)b.recordNativeRoam((View)p.args[1]);
                                b.refresh();
                            }
                        }catch(Throwable ignored){}
                    }
                });
            }catch(Throwable e){XposedBridge.log("S-Tool/Signal: roaming callback unavailable");}
            // Both StatusIconContainer.onMeasure and updateStates consult this
            // interface, even for GONE children. Leave the binding itself intact.
            try {
                Method visible=loader.loadClass(ROOT).getMethod("isIconVisible");
                if(visible.getReturnType()!=boolean.class ||
                        !visible.getDeclaringClass().getName().equals(
                        "com.android.systemui.statusbar.pipeline.shared.ui.view.ModernStatusBarView"))
                    throw new NoSuchMethodException();
                XposedBridge.hookMethod(visible,new XC_MethodHook(){
                    @Override protected void afterHookedMethod(MethodHookParam p){
                        if(p.hasThrowable()||!Boolean.TRUE.equals(p.getResult())||
                                Looper.myLooper()!=Looper.getMainLooper())return;
                        Binding b=ROOTS.get(p.thisObject);
                        if(b!=null&&excludeSlot(b.attached,b.hidden,b.collapsed)){
                            p.setResult(false);
                            if(!b.reported){
                                b.reported=true;
                                XposedBridge.log("S-Tool/Signal: secondary excluded from icon layout");
                            }
                        }
                    }
                });
            }catch(Throwable e){XposedBridge.log("S-Tool/Signal: slot hook unavailable "+e.getClass().getSimpleName());}
            installed=true;
            XposedBridge.log("S-Tool/Signal: home/keyguard stack installed");
        }catch(Throwable e){
            if(updateHook!=null)try{updateHook.unhook();}catch(Throwable ignored){}
            XposedBridge.log("S-Tool/Signal: unsupported "+e.getClass().getSimpleName());
        }
    }

    private static ViewGroup mobileRoot(View v){
        for(int n=0;n<8&&v!=null;n++){
            if(ROOT.equals(v.getClass().getName()))return (ViewGroup)v;
            v=v.getParent() instanceof View?(View)v.getParent():null;
        }
        return null;
    }

    private static int dataSub(){
        long now=SystemClock.elapsedRealtime();
        if(now-selectionAt>=1000){
            selectionAt=now;
            try{
                selected=SubscriptionManager.getActiveDataSubscriptionId();
                if(selected<0)selected=SubscriptionManager.getDefaultDataSubscriptionId();
            }catch(Throwable ignored){selected=-1;}
        }
        return selected;
    }

    static boolean excludeSlot(boolean attached,boolean hidden,boolean collapsed){
        return attached&&hidden&&collapsed;
    }

    static int bars(int level,int count){return Math.max(0,Math.min(4,Math.round(4f*level/Math.max(1,count-1))));}

    private static final class Signal{
        final int bars;final boolean service,changing,error;
        Signal(int l,int n,boolean s,boolean c,boolean e){bars=bars(l,n);service=s;changing=c;error=e;}
    }

    private static final class Binding implements View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener{
        final WeakReference<ViewGroup> root;
        final WeakReference<ImageView> image;
        int subId;
        final String location;
        final WeakHashMap<View,Integer> hiddenRoaming=new WeakHashMap<>();
        Drawable nativeDrawable;
        StackDrawable stack;
        ViewGroup.LayoutParams signalParams;
        int originalSignalWidth,originalSignalHeight,appliedSignalWidth,appliedSignalHeight;
        boolean hidden, attached, collapsed, reported, badgeReported;
        Binding(ViewGroup r,ImageView i,int s,String loc){root=new WeakReference<>(r);image=new WeakReference<>(i);subId=s;location=loc;}
        void release(ViewGroup r){
            attached=false;r.removeOnAttachStateChangeListener(this);
            if(r.getViewTreeObserver().isAlive())r.getViewTreeObserver().removeOnPreDrawListener(this);
            restore();
        }
        @Override public void onViewAttachedToWindow(View v){
            attached=true;
            v.getViewTreeObserver().addOnPreDrawListener(this);
            selectionAt=-10000;
            refresh();
        }
        @Override public void onViewDetachedFromWindow(View v){
            attached=false;
            v.getViewTreeObserver().removeOnPreDrawListener(this);
            restore();
            for(Binding other:new ArrayList<>(ROOTS.values()))if(other!=this)other.refresh();
        }
        @Override public boolean onPreDraw(){refresh();return true;}
        void refresh(){
            ViewGroup r=root.get();
            if(r==null)return;
            ArrayList<Binding> group=new ArrayList<>(2);
            try{
                if(!(r.getParent() instanceof ViewGroup)||!attached||!r.isAttachedToWindow()){restore();return;}
                ViewGroup parent=(ViewGroup)r.getParent();
                for(int i=0;i<parent.getChildCount();i++){
                    View child=parent.getChildAt(i);
                    if(child instanceof ViewGroup){
                        Binding b=ROOTS.get(child);
                        if(b!=null&&SignalGeometryPolicy.sameLocation(location,b.location)&&b.attached&&child.isAttachedToWindow()&&(child.getVisibility()==View.VISIBLE||(b.collapsed&&child.getVisibility()==View.GONE)))group.add(b);
                    }
                }
                if(group.size()!=2||!group.contains(this)){restore();for(Binding b:group)b.restore();return;}
                Binding a=group.get(0), b=group.get(1);
                if(a.subId==b.subId){a.restore();b.restore();return;}
                int data=dataSub();
                Binding main=data==a.subId?a:data==b.subId?b:null;
                if(main==null){a.restore();b.restore();return;}
                Binding second=main==a?b:a;
                ImageView mi=main.image.get(),si=second.image.get();
                Signal ms=MODELS.get(mi),ss=MODELS.get(si);
                if(mi==null||si==null||ms==null||ss==null||ms.changing||ss.changing||
                        (mi.getVisibility()!=View.VISIBLE&&!main.hidden)||
                        (si.getVisibility()!=View.VISIBLE&&!second.hidden)){
                    a.restore();b.restore();return;
                }
                main.expand();main.show();second.unstack();
                if(!main.draw(ms,ss)){a.restore();b.restore();return;}
                if(si.getVisibility()==View.VISIBLE){second.hidden=true;si.setVisibility(View.GONE);}
                main.hideRoam();second.hideRoam();
                second.compactSlot();
            }catch(Throwable e){for(Binding b:group)b.restore();restore();}
        }
        boolean draw(Signal main,Signal second){
            ImageView i=image.get();
            if(i==null)return false;
            Drawable d=i.getDrawable();
            if(d!=stack){
                if(d==null||d.getIntrinsicWidth()<=0||d.getIntrinsicHeight()<=0)return false;
                nativeDrawable=d;
                stack=new StackDrawable(SignalGeometryPolicy.compact(d.getIntrinsicWidth()),SignalGeometryPolicy.compact(d.getIntrinsicHeight()));
                i.setImageDrawable(stack);
                // ImageView reapplies its own system tint to the new drawable.
            }
            if(stack==null)return false;
            compactSignal(i);
            stack.update(main,second,i.getImageTintList(),i.getDrawableState());
            return true;
        }
        // Shrink the actual icon slot, not only the painted pixels. Native badge
        // margins and secondary-SIM exclusion stay unchanged.
        void compactSignal(ImageView i){
            ViewGroup.LayoutParams lp=i.getLayoutParams();
            if(lp==null)return;
            if(signalParams!=lp){
                signalParams=lp;
                originalSignalWidth=lp.width;originalSignalHeight=lp.height;
            }else{
                if(lp.width!=appliedSignalWidth)originalSignalWidth=lp.width;
                if(lp.height!=appliedSignalHeight)originalSignalHeight=lp.height;
            }
            appliedSignalWidth=SignalGeometryPolicy.compactLayout(originalSignalWidth);
            appliedSignalHeight=SignalGeometryPolicy.compactLayout(originalSignalHeight);
            if(lp.width!=appliedSignalWidth||lp.height!=appliedSignalHeight){
                lp.width=appliedSignalWidth;lp.height=appliedSignalHeight;i.setLayoutParams(lp);
            }
        }
        void restoreSignal(ImageView i){
            if(signalParams!=null&&i!=null&&i.getLayoutParams()==signalParams){
                boolean changed=false;
                if(signalParams.width==appliedSignalWidth&&signalParams.width!=originalSignalWidth){
                    signalParams.width=originalSignalWidth;changed=true;
                }
                if(signalParams.height==appliedSignalHeight&&signalParams.height!=originalSignalHeight){
                    signalParams.height=originalSignalHeight;changed=true;
                }
                if(changed)i.setLayoutParams(signalParams);
            }
            signalParams=null;
        }
        void show(){
            ImageView i=image.get();
            if(hidden&&i!=null&&i.getVisibility()==View.GONE)i.setVisibility(View.VISIBLE);
            hidden=false;
        }
        void unstack(){
            ImageView i=image.get();
            if(i!=null&&stack!=null&&i.getDrawable()==stack)i.setImageDrawable(nativeDrawable);
            restoreSignal(i);
            stack=null;nativeDrawable=null;
        }
        void recordNativeRoam(View v){
            if(hiddenRoaming.containsKey(v))hiddenRoaming.put(v,v.getVisibility());
        }
        void hideRoam(){
            ViewGroup r=root.get();
            if(r==null)return;
            hideRoamView(r,"mobile_roaming");
            hideRoamView(r,"mobile_roaming_space");
        }
        void hideRoamView(ViewGroup r,String name){
            int id=r.getResources().getIdentifier(name,"id","com.android.systemui");
            if(id==0)return;
            View v=r.findViewById(id);
            if(v==null||v==r)return;
            int visibility=v.getVisibility();
            if(!hiddenRoaming.containsKey(v)||visibility!=View.GONE)
                hiddenRoaming.put(v,visibility);
            if(visibility!=View.GONE)v.setVisibility(View.GONE);
        }
        void restoreRoam(){
            for(View v:new ArrayList<>(hiddenRoaming.keySet())){
                Integer nativeVisibility=hiddenRoaming.get(v);
                if(v!=null&&nativeVisibility!=null&&v.getVisibility()==View.GONE&&nativeVisibility!=View.GONE)
                    v.setVisibility(nativeVisibility);
            }
            hiddenRoaming.clear();
        }
        // A hidden signal still leaves the outer status icon slot measured.
        // Keep the binding alive and reclaim the slot only when no other badge is active.
        boolean hasBadge(ViewGroup group){
            for(int n=0;n<group.getChildCount();n++){
                View v=group.getChildAt(n);
                if(v.getVisibility()!=View.VISIBLE||v.getAlpha()==0f)continue;
                if(v instanceof ImageView){
                    ImageView icon=(ImageView)v;
                    Drawable d=icon.getDrawable();
                    if(d!=null&&icon.getImageAlpha()>0&&d.getAlpha()>0&&
                            d.getOpacity()!=PixelFormat.TRANSPARENT){
                        if(!badgeReported){
                            badgeReported=true;
                            String id=Integer.toHexString(icon.getId());
                            XposedBridge.log("S-Tool/Signal: retained badge id="+id+" width="+icon.getWidth());
                        }
                        return true;
                    }
                }
                if(v instanceof android.widget.TextView&&((android.widget.TextView)v).length()>0)return true;
                if(v instanceof ViewGroup&&hasBadge((ViewGroup)v))return true;
            }
            return false;
        }
        void compactSlot(){
            ViewGroup r=root.get();
            if(r==null)return;
            int id=r.getResources().getIdentifier("mobile_group","id","com.android.systemui");
            View group=id==0?null:r.findViewById(id);
            if(!(group instanceof ViewGroup)||hasBadge((ViewGroup)group)){expand();return;}
            if(!collapsed){
                collapsed=true;
                r.requestLayout();
            }
            if(r.getVisibility()==View.VISIBLE)r.setVisibility(View.GONE);
        }
        void expand(){
            ViewGroup r=root.get();
            if(!collapsed)return;
            collapsed=false;
            if(r!=null){
                if(r.getVisibility()==View.GONE)r.setVisibility(View.VISIBLE);
                r.requestLayout();
            }
        }
        void restore(){expand();show();unstack();restoreRoam();}
    }

    private static final class StackDrawable extends Drawable{
        final int width,height;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        int main=-1,second=-1,color=Color.WHITE,alpha=255;
        boolean mainService,secondService,error,secondError;
        StackDrawable(int w,int h){width=w;height=h;}
        void update(Signal a,Signal b,ColorStateList tint,int[] state){
            int c=tint==null?Color.WHITE:tint.getColorForState(state,tint.getDefaultColor());
            if(main==a.bars&&second==b.bars&&mainService==a.service&&secondService==b.service&&error==a.error&&secondError==b.error&&color==c)return;
            main=a.bars;second=b.bars;mainService=a.service;secondService=b.service;error=a.error;secondError=b.error;color=c;
            invalidateSelf();
        }
        @Override public int getIntrinsicWidth(){return width;}
        @Override public int getIntrinsicHeight(){return height;}
        @Override public void setAlpha(int a){alpha=a;invalidateSelf();}
        @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        private void shade(boolean on){
            paint.setColor(color);
            paint.setAlpha(Math.round(Color.alpha(color)*alpha/255f*(on?1f:.28f)));
        }
        @Override public void draw(Canvas canvas){
            Rect r=getBounds(); if(r.isEmpty())return;
            int save=canvas.save();
            float scale=Math.min(r.width()/24f,r.height()/20f);
            canvas.translate(r.left+(r.width()-24f*scale)/2,r.top+(r.height()-20f*scale)/2);
            canvas.scale(scale,scale);
            for(int n=0;n<4;n++){
                float x=n*6f+.8f,h=3.2f+n*3f;
                shade(mainService&&n<main);
                canvas.drawRoundRect(x,13-h,x+4.2f,13,1.1f,1.1f,paint);
                shade(secondService&&n<second);
                canvas.drawRoundRect(x,15.4f,x+4.2f,19.2f,1.1f,1.1f,paint);
            }
            if(!mainService||error){shade(true);canvas.drawRect(.5f,1f,1.9f,6f,paint);canvas.drawCircle(1.2f,8f,.8f,paint);}
            if(!secondService||secondError){shade(true);canvas.drawRect(.8f,16.7f,5f,17.8f,paint);}
            canvas.restoreToCount(save);
        }
    }
}



