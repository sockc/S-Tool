package com.sockc.unicomhook;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared native UI primitives. No feature state, Hook configuration or root operations. */
final class ToolUi {
    static final int BG=0xfff1f6fd, SURFACE=0xffffffff, TEXT=0xff142339,
            MUTED=0xff676d78, ACCENT=0xff1667ee, SUCCESS=0xff1a8056,
            WARNING=0xff995b00, DANGER=0xffb42318, TINT=0xffeaf2ff,
            OUTLINE=0xffe3e9f0, SELECTED=0xffe5efff;
    static final int PAGE_PADDING=16, CARD_RADIUS=14, ROW_ICON=36, ROW_MIN=56;
    private ToolUi(){}
    static boolean dark(Context c){return c instanceof ToolActivity&&((ToolActivity)c).isDarkAppearance();}
    static int color(Context c,int token){
        if(!dark(c))return token;
        switch(token){
            case BG:return 0xff101720;
            case SURFACE:return 0xff1a2533;
            case TEXT:return 0xffe8eef7;
            case MUTED:return 0xffa7b4c6;
            case ACCENT:return 0xff8ab7ff;
            case SUCCESS:return 0xff64d6a0;
            case WARNING:return 0xffffc478;
            case DANGER:return 0xffffa29b;
            case TINT:return 0xff24354a;
            case OUTLINE:return 0xff344357;
            case SELECTED:return 0xff2b405b;
            case 0xfff8f9fb:return 0xff212c39;
            case 0xfffff1ef:return 0xff482a2b;
            default:return token;
        }
    }
    static int dp(Context c,int value){return Math.round(value*c.getResources().getDisplayMetrics().density);}
    static GradientDrawable rounded(Context c,int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color(c,color));d.setCornerRadius(dp(c,radius));return d;
    }
    static GradientDrawable surface(Context c){
        GradientDrawable d=rounded(c,SURFACE,CARD_RADIUS);d.setStroke(dp(c,1),color(c,OUTLINE));return d;
    }
    static RippleDrawable ripple(Context c,int color,int radius){
        return new RippleDrawable(ColorStateList.valueOf(dark(c)?0x338ab7ff:0x201667ee),rounded(c,color,radius),rounded(c,Color.WHITE,radius));
    }
    static void window(Activity a){
        a.getWindow().setStatusBarColor(color(a,SURFACE));
        a.getWindow().setNavigationBarColor(color(a,BG));
        View decor=a.getWindow().getDecorView();
        int flags=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        decor.setSystemUiVisibility(dark(a)?decor.getSystemUiVisibility()&~flags:decor.getSystemUiVisibility()|flags);
    }
    static LinearLayout column(Context c){
        LinearLayout v=new LinearLayout(c);v.setOrientation(LinearLayout.VERTICAL);return v;
    }
    static TextView text(Context c,CharSequence value,int size,int color,int style){
        TextView t=new TextView(c);t.setText(value);t.setTextSize(size);t.setTextColor(color(c,color));
        t.setTypeface(Typeface.DEFAULT,style);return t;
    }
    static LinearLayout card(Context c){
        LinearLayout v=column(c);v.setPadding(dp(c,12),dp(c,12),dp(c,12),dp(c,12));
        v.setBackground(surface(c));return v;
    }
    static LinearLayout group(Context c){
        LinearLayout v=column(c);
        v.setPadding(dp(c,10),dp(c,3),dp(c,10),dp(c,3));
        v.setBackground(surface(c));return v;
    }
    static void addEntry(LinearLayout group,View entry){
        Context c=group.getContext();
        if(group.getChildCount()>0){
            View divider=new View(c);divider.setBackgroundColor(color(c,OUTLINE));
            divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(c,1));
            p.setMarginStart(dp(c,52));p.setMarginEnd(dp(c,4));group.addView(divider,p);
        }
        group.addView(entry,new LinearLayout.LayoutParams(-1,-2));
    }
    static LinearLayout heading(Context c,String title){
        LinearLayout r=new LinearLayout(c);r.setGravity(Gravity.CENTER_VERTICAL);
        View marker=new View(c);marker.setBackground(rounded(c,ACCENT,2));
        marker.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        r.addView(marker,new LinearLayout.LayoutParams(dp(c,3),dp(c,16)));
        TextView t=text(c,title,17,TEXT,Typeface.BOLD);
        if(android.os.Build.VERSION.SDK_INT>=28)t.setAccessibilityHeading(true);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);
        p.setMarginStart(dp(c,9));r.addView(t,p);
        return r;
    }
    static GradientDrawable navigationSurface(Context c){
        GradientDrawable d=rounded(c,SURFACE,0);
        d.setCornerRadii(new float[]{dp(c,16),dp(c,16),dp(c,16),dp(c,16),0,0,0,0});
        d.setStroke(dp(c,1),OUTLINE);return d;
    }
    static void navSelection(Context c,LinearLayout item,ImageView icon,TextView label,String glyph,boolean selected){
        int color=color(c,selected?ACCENT:MUTED);
        label.setTextColor(color);
        label.setTypeface(Typeface.DEFAULT,selected?Typeface.BOLD:Typeface.NORMAL);
        icon.setImageDrawable(new HomeGlyph(glyph,color));
        item.setBackground(ripple(c,selected?SELECTED:Color.TRANSPARENT,12));
        item.setSelected(selected);
    }
    static void styleInput(EditText input){
        Context c=input.getContext();input.setBackground(surface(c));
        input.setTextColor(color(c,TEXT));input.setHintTextColor(color(c,MUTED));input.setTextSize(14);
        input.setMinHeight(dp(c,48));input.setPadding(dp(c,12),dp(c,9),dp(c,12),dp(c,9));
    }
    static void styleButton(Button button,boolean danger){
        Context c=button.getContext();int color=color(c,danger?DANGER:ACCENT);
        button.setAllCaps(false);button.setTextSize(13);
        button.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
                new int[]{color(c,MUTED),color}));
        button.setBackground(ripple(c,danger?0xfffff1ef:TINT,11));
        button.setMinHeight(dp(c,48));button.setMinimumHeight(dp(c,48));
        button.setPadding(dp(c,8),dp(c,6),dp(c,8),dp(c,6));
    }
    static void styleSwitch(Switch toggle){
        int[][] states={{-android.R.attr.state_enabled,android.R.attr.state_checked},
                {-android.R.attr.state_enabled},{android.R.attr.state_checked},{}};
        boolean dark=dark(toggle.getContext());
        toggle.setThumbTintList(new ColorStateList(states,dark?new int[]{0xff667e9d,0xff566476,0xff8ab7ff,0xff99a8bb}:new int[]{0xff9baec8,0xffc4cbd3,ACCENT,0xff8795a5}));
        toggle.setTrackTintList(new ColorStateList(states,dark?new int[]{0xff34465c,0xff303b49,0xff345d91,0xff48596b}:new int[]{0xffd6e1f0,0xffe4e8ed,0xffa6c7fb,0xffd9e0e8}));
        toggle.setMinHeight(dp(toggle.getContext(),48));
    }
    static void addPair(LinearLayout row,View first,View second){
        Context c=row.getContext();row.setGravity(Gravity.TOP);
        row.addView(first,new LinearLayout.LayoutParams(0,-2,1f));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1f);
        p.setMarginStart(dp(c,8));row.addView(second,p);
    }
    static void filterSelection(TextView view,boolean selected){
        Context c=view.getContext();
        view.setBackground(ripple(c,selected?SELECTED:Color.TRANSPARENT,10));
        view.setTextColor(color(c,selected?ACCENT:MUTED));
        view.setTypeface(Typeface.DEFAULT,selected?Typeface.BOLD:Typeface.NORMAL);
        view.setSelected(selected);
    }
    static final class Entry {
        final LinearLayout root;
        final TextView detail;
        Entry(LinearLayout r,TextView d){root=r;detail=d;}
    }
    /** Single compact settings/action row, with live detail and full-size click target. */
    static Entry entry(Context c,String glyph,String title,String subtitle,Runnable action){
        LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(c,ROW_MIN));row.setPadding(dp(c,4),dp(c,8),dp(c,4),dp(c,8));
        row.setBackground(ripple(c,Color.TRANSPARENT,12));
        ImageView icon=new ImageView(c);icon.setImageDrawable(new HomeGlyph(glyph,color(c,ACCENT)));
        icon.setPadding(dp(c,7),dp(c,7),dp(c,7),dp(c,7));icon.setBackground(rounded(c,TINT,11));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon,new LinearLayout.LayoutParams(dp(c,ROW_ICON),dp(c,ROW_ICON)));
        LinearLayout copy=column(c);
        copy.addView(text(c,title,15,TEXT,Typeface.BOLD));
        TextView detail=text(c,subtitle,12,MUTED,Typeface.NORMAL);
        LinearLayout.LayoutParams detailParams=new LinearLayout.LayoutParams(-1,-2);
        detailParams.topMargin=dp(c,3);copy.addView(detail,detailParams);
        LinearLayout.LayoutParams copyParams=new LinearLayout.LayoutParams(0,-2,1);
        copyParams.setMarginStart(dp(c,12));copyParams.setMarginEnd(dp(c,8));row.addView(copy,copyParams);
        TextView arrow=text(c,"›",24,MUTED,Typeface.NORMAL);arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(arrow);row.setFocusable(true);row.setOnClickListener(v->action.run());
        return new Entry(row,detail);
    }
}
