package com.sockc.unicomhook;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Small vector icons, no bitmap assets or added dependencies. */
final class HomeGlyph extends Drawable {
    private final String name; private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    HomeGlyph(String n,int color){name=n;p.setColor(color);p.setStrokeWidth(1.8f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
    private void line(Canvas c,float... xy){Path x=new Path();x.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)x.lineTo(xy[i],xy[i+1]);c.drawPath(x,p);}
    public void draw(Canvas c){
        c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/24f,getBounds().height()/24f);
        switch(name){
            case "home":line(c,3,11,12,3,21,11,19,11,19,21,14,21,14,15,10,15,10,21,5,21,5,11,3,11);break;
            case "apps":for(int x:new int[]{3,14})for(int y:new int[]{3,14})c.drawRoundRect(x,y,x+7,y+7,1.5f,1.5f,p);break;
            case "chart":line(c,3,20,21,20);line(c,6,16,6,11);line(c,12,16,12,7);line(c,18,16,18,3);break;
            case "search":c.drawCircle(10,10,6,p);line(c,15,15,21,21);break;
            case "settings":c.drawCircle(12,12,3.5f,p);c.drawCircle(12,12,8,p);for(int i=0;i<8;i++){double a=i*Math.PI/4;line(c,12+(float)Math.cos(a)*8,12+(float)Math.sin(a)*8,12+(float)Math.cos(a)*10.5f,12+(float)Math.sin(a)*10.5f);}break;
            case "shield":line(c,12,2,21,6,20,14,17,19,12,22,7,19,4,14,3,6,12,2);line(c,8,12,11,15,17,9);break;
            case "skip":line(c,3,5,11,12,3,19,3,5);line(c,13,5,21,12,13,19,13,5);break;
            case "popup":c.drawRoundRect(3,4,21,19,2,2,p);line(c,3,9,21,9);line(c,14,12,19,17);line(c,19,12,14,17);break;
            case "bell":line(c,3,3,21,21);line(c,6,9,6,15,4,18,20,18,18,15,18,9);c.drawArc(6,3,18,15,200,150,false,p);line(c,10,21,14,21);break;
            case "video":c.drawRoundRect(3,4,21,20,3,3,p);line(c,10,8,16,12,10,16,10,8);break;
            case "location":c.drawCircle(12,9,3,p);c.drawArc(5,2,19,16,135,270,false,p);line(c,6,14,12,22,18,14);break;
            case "clipboard":c.drawRoundRect(5,5,19,22,2,2,p);c.drawRoundRect(8,2,16,7,2,2,p);line(c,9,12,15,12);line(c,9,16,15,16);break;
            case "device":c.drawRoundRect(6,2,18,22,3,3,p);line(c,10,18,14,18);c.drawCircle(12,10,2.5f,p);break;
            case "folder":line(c,3,7,3,4,10,4,12,7,21,7,21,20,3,20,3,7);line(c,3,10,21,10);break;
            case "camera":line(c,3,7,8,7,10,4,14,4,16,7,21,7,21,20,3,20,3,7);c.drawCircle(12,13,4,p);break;
            case "export":line(c,4,13,4,21,20,21,20,13);line(c,12,3,12,16);line(c,7,8,12,3,17,8);break;
            case "import":line(c,4,13,4,21,20,21,20,13);line(c,12,3,12,16);line(c,7,11,12,16,17,11);break;
            case "web":c.drawRoundRect(3,4,21,20,2,2,p);line(c,3,9,21,9);c.drawCircle(12,14,3,p);break;
            case "update":c.drawArc(4,4,20,20,35,295,false,p);line(c,20,3,20,9,14,9);break;
            default:c.drawCircle(12,12,8,p);
        }c.restore();
    }
    public void setAlpha(int a){p.setAlpha(a);invalidateSelf();}
    public void setColorFilter(ColorFilter f){p.setColorFilter(f);invalidateSelf();}
    public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
