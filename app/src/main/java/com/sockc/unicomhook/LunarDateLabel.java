package com.sockc.unicomhook;

import android.icu.util.ChineseCalendar;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.TextView;
import java.time.LocalDate;
import java.time.ZoneId;

/** Appends lunar date to the native Gregorian date, only if there is room. */
final class LunarDateLabel implements View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
    private static final String[] MONTHS={"正","二","三","四","五","六","七","八","九","十","十一","十二"};
    private static final String[] DIGITS={"","一","二","三","四","五","六","七","八","九","十"};
    private final TextView date;
    private final View entrance;
    private final View[] actions;
    private final int[] datePos=new int[2], actionPos=new int[2];
    private final int originalMax;
    private final float originalScale;
    private CharSequence original, rendered;
    private LocalDate day;
    private String lunar;
    private long minute=Long.MIN_VALUE;
    private String zone="";
    private int color, width=-1;
    private float size=-1;
    private boolean failed;

    LunarDateLabel(TextView date,View entrance,View[] actions) {
        this.date=date;this.entrance=entrance;this.actions=actions;
        originalMax=date.getMaxWidth()>=0?date.getMaxWidth():Integer.MAX_VALUE;
        originalScale=date.getTextScaleX();
    }

    static String format(int month,int day,boolean leap) {
        String d=day<=10?"初"+DIGITS[day]:day<20?"十"+DIGITS[day-10]:
                day==20?"二十":day<30?"二十"+DIGITS[day-20]:"三十";
        return (leap?"闰":"")+MONTHS[month-1]+"月"+d;
    }

    static String forDate(LocalDate local) {
        // Use the phone's displayed civil date and the Chinese calendar in China.
        long noon=local.atTime(12,0).atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli();
        ChineseCalendar c=new ChineseCalendar(android.icu.util.TimeZone.getTimeZone("Asia/Shanghai"));
        c.setTimeInMillis(noon);
        return format(c.get(ChineseCalendar.MONTH)+1,c.get(ChineseCalendar.DAY_OF_MONTH),
                c.get(ChineseCalendar.IS_LEAP_MONTH)==1);
    }

    void attach() {
        date.addOnAttachStateChangeListener(this);
        if(date.isAttachedToWindow()) onViewAttachedToWindow(date);
    }

    @Override public void onViewAttachedToWindow(View v) {
        v.getViewTreeObserver().addOnPreDrawListener(this);
    }
    @Override public void onViewDetachedFromWindow(View v) {
        v.getViewTreeObserver().removeOnPreDrawListener(this);
    }
    @Override public boolean onPreDraw() {
        try {
            if (failed || !date.isShown() || date.getWidth()==0) return true;
            CharSequence current=date.getText();
            boolean changed=!TextUtils.equals(current,rendered);
            if (changed) original=new SpannableStringBuilder(current);
            if (TextUtils.isEmpty(original)) return true;
            long now=System.currentTimeMillis()/60000;
            String tz=java.util.TimeZone.getDefault().getID();
            boolean dayChanged=false;
            if (minute!=now || !tz.equals(zone)) {
                LocalDate today=LocalDate.now();
                dayChanged=!today.equals(day);
                if (dayChanged) lunar=forDate(today);
                day=today;minute=now;zone=tz;
            }

            int available=availableWidth();
            int c=date.getCurrentTextColor();
            float s=date.getTextSize();
            if (!changed && !dayChanged && available==width && c==color && s==size) return true;
            width=available;color=c;size=s;
            date.setMaxWidth(Math.min(originalMax,available));
            date.setTextScaleX(originalScale);
            date.setSingleLine(true);
            date.setEllipsize(TextUtils.TruncateAt.END);
            String suffix="  "+lunar;
            float total=date.getPaint().measureText(original.toString())+
                    .88f*date.getPaint().measureText(suffix);
            float ratio=total<=0?1f:Math.min(1f,Math.max(0,available-date.getPaddingLeft()-date.getPaddingRight())/total);
            SpannableStringBuilder out=new SpannableStringBuilder(original);
            // Don't let date text enter the action buttons, even on narrow screens.
            if (ratio>=.86f) {
                int start=out.length();
                out.append(suffix);
                out.setSpan(new RelativeSizeSpan(.88f),start,out.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                int alpha=Math.round(android.graphics.Color.alpha(c)*.76f);
                out.setSpan(new ForegroundColorSpan((c&0x00ffffff)|(alpha<<24)),start,out.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                date.setTextScaleX(originalScale*ratio);
            }
            rendered=out;
            date.setText(out);
        } catch (Throwable ignored) {
            failed=true;
            if (original!=null) {
                date.setMaxWidth(originalMax);
                date.setTextScaleX(originalScale);
                if (!TextUtils.equals(original,date.getText())) date.setText(original);
            }
        }
        return true;
    }
    private int availableWidth() {
        date.getLocationOnScreen(datePos);
        entrance.getLocationOnScreen(actionPos);
        boolean rtl=date.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL;
        int edge=rtl?datePos[0]+date.getWidth():datePos[0];
        int end=rtl?actionPos[0]:actionPos[0]+entrance.getWidth();
        for(View action:actions) {
            if(action==null || action.getVisibility()!=View.VISIBLE || action.getWidth()==0)continue;
            action.getLocationOnScreen(actionPos);
            if(rtl) {
                int right=actionPos[0]+action.getWidth();
                if(right<=edge)end=Math.max(end,right);
            } else if(actionPos[0]>=edge) end=Math.min(end,actionPos[0]);
        }
        int gap=Math.round(4*date.getResources().getDisplayMetrics().density);
        return Math.max(1,Math.abs(end-edge)-gap);
    }
}
