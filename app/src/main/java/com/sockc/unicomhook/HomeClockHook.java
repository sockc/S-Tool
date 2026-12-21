package com.sockc.unicomhook;

import android.text.SpannableString;
import android.text.Spanned;
import android.text.format.DateFormat;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.TextView;
import com.sockc.unicomhook.compat.XC_MethodHook;
import com.sockc.unicomhook.compat.XposedBridge;
import java.lang.reflect.Method;
import java.util.Calendar;
import java.util.Locale;

/** Compact native home status clock; no changes to notification/QS clocks. */
final class HomeClockHook {
    private static final String CLOCK="com.oplus.systemui.statusbar.widget.StatClock";
    private static boolean installed;
    static synchronized void install(ClassLoader loader){
        if(installed)return;
        try{
            Class<?> cls=loader.loadClass(CLOCK);
            Class<?> base=loader.loadClass("com.android.systemui.statusbar.policy.Clock");
            Method measure=cls.getDeclaredMethod("onMeasure",int.class,int.class);
            Method update=base.getDeclaredMethod("updateClock");
            Method attach=cls.getDeclaredMethod("onAttachedToWindow");
            XC_MethodHook change=new XC_MethodHook(){
                @Override protected void afterHookedMethod(MethodHookParam p){
                    if(!p.hasThrowable())apply(p.thisObject);
                }
            };
            XC_MethodHook.Unhook a=null,b=null;
            try{
                a=XposedBridge.hookMethod(update,change);
                b=XposedBridge.hookMethod(attach,change);
                XposedBridge.hookMethod(measure,new XC_MethodHook(){
                    @Override protected void beforeHookedMethod(MethodHookParam p){apply(p.thisObject);}
                });
                installed=true;
            }catch(Throwable e){
                if(a!=null)a.unhook();if(b!=null)b.unhook();throw e;
            }
            XposedBridge.log("S-Tool/Clock: compact home clock installed");
        }catch(Throwable e){XposedBridge.log("S-Tool/Clock: unsupported "+e.getClass().getSimpleName());}
    }

    static String label(Calendar c,boolean hour24){
        int h=hour24?c.get(Calendar.HOUR_OF_DAY):c.get(Calendar.HOUR);
        if(!hour24&&h==0)h=12;
        String[] week={"周日","周一","周二","周三","周四","周五","周六"};
        return String.format(Locale.ROOT,hour24?"%02d:%02d":"%d:%02d",h,c.get(Calendar.MINUTE))
                +"\n"+week[c.get(Calendar.DAY_OF_WEEK)-1]+" "+(c.get(Calendar.MONTH)+1)+"."+c.get(Calendar.DAY_OF_MONTH);
    }

    private static void apply(Object target){
        if(!(target instanceof TextView)||!CLOCK.equals(target.getClass().getName()))return;
        try{
            TextView v=(TextView)target;
            int id=v.getResources().getIdentifier("stat_clock","id","com.android.systemui");
            if(id==0||v.getId()!=id)return;
            if(v.getMaxLines()!=2){v.setSingleLine(false);v.setMaxLines(2);}
            if(v.getIncludeFontPadding())v.setIncludeFontPadding(false);
            float px=TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,12,v.getResources().getDisplayMetrics());
            if(Math.abs(v.getTextSize()-px)>.1f)v.setTextSize(TypedValue.COMPLEX_UNIT_PX,px);
            if(v.getLineSpacingExtra()!=0||v.getLineSpacingMultiplier()!=1f)v.setLineSpacing(0,1f);
            if(v.getGravity()!=(Gravity.START|Gravity.CENTER_VERTICAL))v.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            if(v.getMinWidth()!=0)v.setMinWidth(0);
            if(v.getMinimumWidth()!=0)v.setMinimumWidth(0);
            if(v.getPaddingTop()!=0||v.getPaddingBottom()!=0)
                v.setPaddingRelative(v.getPaddingStart(),0,v.getPaddingEnd(),0);
            String next=label(Calendar.getInstance(),DateFormat.is24HourFormat(v.getContext()));
            CharSequence old=v.getText();
            if(next.contentEquals(old)&&old instanceof Spanned&&
                    ((Spanned)old).getSpans(0,old.length(),RelativeSizeSpan.class).length==1)return;
            SpannableString text=new SpannableString(next);
            text.setSpan(new RelativeSizeSpan(.70f),next.indexOf('\n')+1,next.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            v.setText(text);
        }catch(Throwable ignored){}
    }
}
