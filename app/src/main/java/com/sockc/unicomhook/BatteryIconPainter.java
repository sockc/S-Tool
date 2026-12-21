package com.sockc.unicomhook;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;

/** Shared original vector artwork for the settings preview and the system status bar. */
final class BatteryIconPainter {
    static final String[] NAMES={"原厂默认","横向实心","横向描边","横向胶囊","紧凑胶囊","圆环电池","分段电池","纵向电池","爱心电池"};
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape=new Path(), bolt=new Path();
    private int fill, tint;

    private static int contrast(int c){
        return (299*Color.red(c)+587*Color.green(c)+114*Color.blue(c))/1000>=145?Color.BLACK:Color.WHITE;
    }
    private static int fade(int c,int a){return (c&0x00ffffff)|(a<<24);}
    private void color(int c){p.setColor(c);p.setStyle(Paint.Style.FILL);}
    private void text(Canvas c,String label,float x,float y,float maxWidth,float font,int color){
        p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
        p.setTextAlign(Paint.Align.CENTER);p.setTextSize(font);
        float measured=p.measureText(label);
        if(measured>maxWidth)p.setTextSize(font*maxWidth/measured);
        c.drawText(label,x,y-(p.ascent()+p.descent())/2,p);
    }
    private void round(Canvas c,float l,float t,float r,float b,float rad,int color){
        color(color);c.drawRoundRect(l,t,r,b,rad,rad,p);
    }
    void draw(Canvas c,float left,float top,float width,float height,int style,int battery,
              int tone,boolean percent,boolean charging,boolean saver,boolean colors){
        if(width<=0||height<=0)return;
        int s=BatteryStylePolicy.style(style);if(s==0)s=7; // default preview only; runtime leaves original untouched
        int value=BatteryStylePolicy.level(battery);
        float uw=BatteryStylePolicy.units(s), total=uw+(charging?8:0);
        float scale=Math.min(width/total,height/22f);
        if(scale<=0)return;
        tint=tone;fill=BatteryStylePolicy.accent(tone,value,charging,saver,colors);
        int save=c.save();
        c.translate(left+(width-total*scale)/2,top+(height-22f*scale)/2);
        c.scale(scale,scale);
        if(s==5){
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.6f);p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(fade(tint,65));c.drawCircle(11,11,8.7f,p);
            p.setColor(fill);if(value>0)c.drawArc(2.3f,2.3f,19.7f,19.7f,-90,3.6f*value,false,p);
            if(percent)text(c,Integer.toString(value),11,11,13,10,tint);
        }else{
            shape.reset();
            float l=1,t=3,r=s==4?35:32,b=19,rad=(s==3||s==4)?8:3;
            boolean vertical=s==7;
            if(vertical){l=2;t=3;r=20;b=21;rad=3;}
            if(s==8){
                l=1;t=3;r=21;b=21;
                shape.moveTo(11,20);shape.cubicTo(8,17,0,12,1,7);shape.cubicTo(2,1,8,1,11,6);
                shape.cubicTo(14,1,20,1,21,7);shape.cubicTo(22,12,14,18,11,20);shape.close();
            }else shape.addRoundRect(l,t,r,b,rad,rad,Path.Direction.CW);
            if(vertical)round(c,7,0,15,2,1,tint);
            else if(s!=4&&s!=8)round(c,33.5f,8,35.5f,14,1,tint);
            color(fade(tint,65));c.drawPath(shape,p);
            float bound=vertical?b-(b-t)*value/100f:l+(r-l)*value/100f;
            int clipped=c.save();c.clipPath(shape);
            if(s==6){
                for(int i=0;i<4;i++){
                    float x=l+1+i*(r-l-2)/4;
                    float end=x+(r-l-2)/4-1;
                    if(bound>x)round(c,x,t+2,Math.min(end,bound),b-2,1,fill);
                }
            }else{
                color(fill);
                if(vertical)c.drawRect(l,bound,r,b,p);else c.drawRect(l,t,bound,b,p);
            }
            c.restoreToCount(clipped);
            if(s==2){
                p.setColor(tint);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);
                c.drawRoundRect(l+.75f,t+.75f,r-.75f,b-.75f,rad,rad,p);
            }
            if(percent){
                String label=Integer.toString(value);float x=(l+r)/2,y=(t+b)/2;
                float font=(vertical||s==8)?10.5f:13.5f,max=r-l-4;
                int unfilled=c.save();
                c.clipPath(shape);
                text(c,label,x,y,max,font,tint);
                c.restoreToCount(unfilled);
                int filled=c.save();c.clipPath(shape);
                if(vertical)c.clipRect(l,bound,r,b);else c.clipRect(l,t,bound,b);
                if(s==6){
                    // Use a dark/light outline to keep the digits readable over the gaps.
                    p.setTextSize(font);p.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
                    p.setTextAlign(Paint.Align.CENTER);p.setColor(tint);p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(1.0f);c.drawText(label,x,y-(p.ascent()+p.descent())/2,p);
                }
                text(c,label,x,y,max,font,contrast(fill));c.restoreToCount(filled);
            }
        }
        if(charging){
            bolt.reset();bolt.moveTo(uw+4,3);bolt.lineTo(uw+.5f,12);bolt.lineTo(uw+3.8f,12);
            bolt.lineTo(uw+2,19);bolt.lineTo(uw+7.5f,9);bolt.lineTo(uw+4.4f,9);bolt.close();
            color(fill);c.drawPath(bolt,p);
        }
        c.restoreToCount(save);
    }
}
