package com.sockc.unicomhook;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import java.util.WeakHashMap;
import android.text.format.DateFormat;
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
            Method draw=cls.getDeclaredMethod("onDraw",Canvas.class);
            Method offset=cls.getDeclaredMethod("getTransXForCoord");
            XposedBridge.hookMethod(draw,new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    if(!(p.thisObject instanceof TextView)||p.thisObject.getClass()!=cls)return;
                    TextView v=(TextView)p.thisObject;
                    try{
                        if(!"stat_clock".equals(v.getTag())&&v.getId()!=0x7f0a0305)return;
                        if(v.getText().length()==0||v.getWidth()==0||v.getHeight()==0)return;
                        Layout layout=layouts.get(v);
                        if(layout==null){layout=new Layout();layouts.put(v,layout);}
                        if(layout.draw(v,(Canvas)p.args[0],((Number)offset.invoke(v)).floatValue()))
                            p.setResult(null);
                    }catch(Throwable e){
                        if(!reported){reported=true;XposedBridge.log("S-Tool/Clock: native fallback "+e);}
                    }
                }
            });
            installed=true;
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

    private static boolean reported;
    private static final WeakHashMap<TextView,Layout> layouts=new WeakHashMap<>();
    private static final class Layout {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Rect top=new Rect(),bottom=new Rect();
        String time,date,source;
        long minute=Long.MIN_VALUE;
        boolean draw(TextView v,Canvas canvas,float offset){
            long now=System.currentTimeMillis()/60000;
            if(now!=minute||source==null||!source.contentEquals(v.getText())){
                String value=label(Calendar.getInstance(),DateFormat.is24HourFormat(v.getContext()));
                int split=value.indexOf('\n');
                time=value.substring(0,split);date=value.substring(split+1);
                minute=now;source=v.getText().toString();
            }
            float density=v.getResources().getDisplayMetrics().density;
            float width=v.getWidth()-v.getPaddingLeft()-v.getPaddingRight();
            float height=Math.min(v.getHeight(),23*density);
            if(width<18*density||height<12*density)return false;
            paint.set(v.getPaint());
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(v.getCurrentTextColor());
            float first=fit(time,13*density,width);
            float second=fit(date,8.5f*density,width);
            float gap=Math.max(1,density);
            bounds(time,first,top);bounds(date,second,bottom);
            float ratio=Math.min(1f,(height-gap)/Math.max(1,top.height()+bottom.height()));
            first*=ratio;second*=ratio;
            bounds(time,first,top);bounds(date,second,bottom);
            float y=(v.getHeight()-top.height()-bottom.height()-gap)/2f;
            float x=v.getPaddingLeft()+width/2f+offset;
            paint.setTextSize(first);
            canvas.drawText(time,x,y-top.top,paint);
            paint.setTextSize(second);
            canvas.drawText(date,x,y+top.height()+gap-bottom.top,paint);
            return true;
        }
        float fit(String value,float size,float width){
            paint.setTextSize(size);
            return size*Math.min(1f,width/Math.max(1f,paint.measureText(value)));
        }
        void bounds(String value,float size,Rect result){
            paint.setTextSize(size);
            paint.getTextBounds(value,0,value.length(),result);
        }
    }
}
