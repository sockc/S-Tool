package com.sockc.unicomhook;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Matrix;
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

/** The OxygenOS 16 home status bar only. Keep all other mobile indicators native. */
final class SignalStackHook {
    private static final String BINDER="com.oplus.systemui.statusbar.pipeline.mobile.ui.view.OplusStatusBarMobileViewBinder";
    private static final String ROOT="com.oplus.systemui.statusbar.phone.signal.widget.OplusModernStatusBarMobileView";
    private static final String MODEL="com.android.systemui.statusbar.pipeline.mobile.domain.model.SignalIconModel";
    private static final WeakHashMap<ImageView,Integer> ROAM_IDS=new WeakHashMap<>();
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
                @Override protected void afterHookedMethod(MethodHookParam p){
                    if(p.hasThrowable()||Looper.myLooper()!=Looper.getMainLooper())return;
                    try{
                        Object vm=p.args[0]; ViewGroup root=(ViewGroup)p.args[1];
                        Object loc=locationMethod.invoke(vm);
                        if(loc==null||!"HOME".equals(((Enum<?>)loc).name())||!ROOT.equals(root.getClass().getName()))return;
                        int sub=((Number)subscription.invoke(vm)).intValue();
                        int id=root.getResources().getIdentifier("mobile_signal","id","com.android.systemui");
                        View image=root.findViewById(id);
                        if(!(image instanceof ImageView)||sub<0)return;
                        Binding old=ROOTS.get(root);
                        if(old!=null){old.subId=sub;old.refresh();return;}
                        Binding b=new Binding(root,(ImageView)image,sub);
                        ROOTS.put(root,b);
                        root.addOnAttachStateChangeListener(b);
                        if(root.isAttachedToWindow())b.onViewAttachedToWindow(root);
                    }catch(Throwable e){XposedBridge.log("S-Tool/Signal: bind skipped "+e.getClass().getSimpleName());}
                }
            });
            // The native R vector occupies a full signal slot (26/28dp) but
            // paints only its leftmost 7dp. Record the exact native resource.
            try {
                Method roam=binder.getDeclaredMethod("bindCustEx$updateMobileRoaming",ImageView.class,Space.class,int.class);
                XposedBridge.hookMethod(roam,new XC_MethodHook(){
                    @Override protected void afterHookedMethod(MethodHookParam p){
                        if(p.hasThrowable()||Looper.myLooper()!=Looper.getMainLooper())return;
                        try{
                            ImageView icon=(ImageView)p.args[0];
                            if(icon==null)return;
                            ROAM_IDS.put(icon,((Number)p.args[2]).intValue());
                            Binding b=ROOTS.get(mobileRoot(icon));
                            if(b!=null)b.refresh();
                        }catch(Throwable ignored){}
                    }
                });
            }catch(Throwable e){XposedBridge.log("S-Tool/Signal: roaming compact unavailable");}
            installed=true;
            XposedBridge.log("S-Tool/Signal: home stack installed");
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

    static int bars(int level,int count){return Math.max(0,Math.min(4,Math.round(4f*level/Math.max(1,count-1))));}

    static int roamingWidth(int width,int full){return (int)Math.ceil(width*8.0/full);}

    private static final class Signal{
        final int bars;final boolean service,changing,error;
        Signal(int l,int n,boolean s,boolean c,boolean e){bars=bars(l,n);service=s;changing=c;error=e;}
    }

    private static final class Binding implements View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener{
        final WeakReference<ViewGroup> root;
        final WeakReference<ImageView> image;
        int subId;
        ImageView compactRoam;
        int originalRoamWidth;
        boolean originalCrop;
        ImageView.ScaleType originalScale;
        Matrix originalMatrix;
        Drawable nativeDrawable;
        StackDrawable stack;
        boolean hidden, attached;
        Binding(ViewGroup r,ImageView i,int s){root=new WeakReference<>(r);image=new WeakReference<>(i);subId=s;}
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
                        if(b!=null&&b.attached&&child.isAttachedToWindow()&&child.getVisibility()==View.VISIBLE)group.add(b);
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
                main.show();main.restoreRoam();second.unstack();
                if(!main.draw(ms,ss)){a.restore();b.restore();return;}
                if(si.getVisibility()==View.VISIBLE){second.hidden=true;si.setVisibility(View.GONE);}
                second.compactRoam();
            }catch(Throwable e){for(Binding b:group)b.restore();restore();}
        }
        boolean draw(Signal main,Signal second){
            ImageView i=image.get();
            if(i==null)return false;
            Drawable d=i.getDrawable();
            if(d!=stack){
                if(d==null||d.getIntrinsicWidth()<=0||d.getIntrinsicHeight()<=0)return false;
                nativeDrawable=d;
                stack=new StackDrawable(d.getIntrinsicWidth(),d.getIntrinsicHeight());
                i.setImageDrawable(stack);
                // ImageView reapplies its own system tint to the new drawable.
            }
            if(stack==null)return false;
            stack.update(main,second,i.getImageTintList(),i.getDrawableState());
            return true;
        }
        void show(){
            ImageView i=image.get();
            if(hidden&&i!=null&&i.getVisibility()==View.GONE)i.setVisibility(View.VISIBLE);
            hidden=false;
        }
        void unstack(){
            ImageView i=image.get();
            if(i!=null&&stack!=null&&i.getDrawable()==stack)i.setImageDrawable(nativeDrawable);
            stack=null;nativeDrawable=null;
        }
        void compactRoam(){
            ViewGroup r=root.get();
            if(r==null||r.getLayoutDirection()!=View.LAYOUT_DIRECTION_LTR){restoreRoam();return;}
            int id=r.getResources().getIdentifier("mobile_roaming","id","com.android.systemui");
            View view=r.findViewById(id);
            if(!(view instanceof ImageView)||view.getVisibility()!=View.VISIBLE){restoreRoam();return;}
            ImageView i=(ImageView)view;
            Integer res=ROAM_IDS.get(i);
            Drawable d=i.getDrawable();
            if(res==null||d==null||d.getIntrinsicWidth()<=0||d.getIntrinsicHeight()<=0){restoreRoam();return;}
            String name;
            try{name=r.getResources().getResourceEntryName(res);}catch(Throwable e){restoreRoam();return;}
            int full="stat_signal_roma_lte".equals(name)?26:"stat_signal_soft_roma_lte".equals(name)?28:0;
            if(full==0){restoreRoam();return;}
            // Native VectorDrawable height is 16dp, R ends before x=7dp.
            // Do not resize or redraw the glyph; clip only the transparent tail.
            int w=d.getIntrinsicWidth(),h=d.getIntrinsicHeight();
            if(Math.abs(w/(float)h-full/16f)>.15f){restoreRoam();return;}
            ViewGroup.LayoutParams lp=i.getLayoutParams();
            if(lp==null){restoreRoam();return;}
            if(compactRoam!=i){
                restoreRoam();
                if(lp.width!=ViewGroup.LayoutParams.WRAP_CONTENT||lp.height!=ViewGroup.LayoutParams.WRAP_CONTENT)return;
                compactRoam=i;originalRoamWidth=lp.width;originalScale=i.getScaleType();
                originalMatrix=new Matrix(i.getImageMatrix());originalCrop=i.getCropToPadding();
            }
            int width=roamingWidth(w,full)+i.getPaddingLeft()+i.getPaddingRight();
            if(i.getScaleType()!=ImageView.ScaleType.MATRIX){
                i.setScaleType(ImageView.ScaleType.MATRIX);i.setImageMatrix(new Matrix());
            }
            if(!i.getCropToPadding())i.setCropToPadding(true);
            if(lp.width!=width){lp.width=width;i.setLayoutParams(lp);}
        }
        void restoreRoam(){
            ImageView i=compactRoam;
            if(i==null)return;
            compactRoam=null;
            ViewGroup.LayoutParams lp=i.getLayoutParams();
            if(lp!=null&&lp.width!=originalRoamWidth){lp.width=originalRoamWidth;i.setLayoutParams(lp);}
            i.setScaleType(originalScale);
            if(originalScale==ImageView.ScaleType.MATRIX)i.setImageMatrix(originalMatrix);
            i.setCropToPadding(originalCrop);
            originalMatrix=null;
        }
        void restore(){show();unstack();restoreRoam();}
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
            canvas.translate(r.left,r.top);
            canvas.scale(r.width()/24f,r.height()/20f);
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

