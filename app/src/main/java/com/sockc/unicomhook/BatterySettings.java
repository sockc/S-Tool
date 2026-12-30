package com.sockc.unicomhook;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** A compact style gallery, sharing drawing code with the actual SystemUI hook. */
final class BatterySettings {
    private final Activity ctx;
    private final SharedPreferences prefs;
    private final LinearLayout content;
    private final LinearLayout[] tiles=new LinearLayout[BatteryIconPainter.NAMES.length];
    private final Preview[] icons=new Preview[tiles.length];
    private final Preview preview;
    private final int foreground;
    private int style,size,level=83;
    private boolean percent,colors,charging,saver;

    static void show(Activity activity){
        try{
            SharedPreferences p=ScopeServiceBridge.systemUiPreferences();
            if(p==null){Toast.makeText(activity,"请先在 LSPosed 启用 S Tool",Toast.LENGTH_LONG).show();return;}
            new BatterySettings(activity,p).open();
        }catch(RuntimeException e){Toast.makeText(activity,"无法读取电池配置",Toast.LENGTH_LONG).show();}
    }
    private BatterySettings(Activity ctx,SharedPreferences prefs){
        this.ctx=ctx;this.prefs=prefs;
        style=BatteryStylePolicy.style(prefs.getInt("oplus_battery_style",0));
        size=BatteryStylePolicy.size(prefs.getInt("oplus_battery_size",100));
        percent=prefs.getBoolean("oplus_battery_percent",true);
        colors=prefs.getBoolean("oplus_battery_colors",true);
        android.util.TypedValue value=new android.util.TypedValue();
        foreground=ctx.getTheme().resolveAttribute(android.R.attr.textColorPrimary,value,true)
                ? (value.resourceId!=0?ctx.getColorStateList(value.resourceId).getDefaultColor():value.data):Color.DKGRAY;
        content=new LinearLayout(ctx);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14),dp(6),dp(14),dp(10));
        preview=new Preview(-1);
    }
    private int dp(float v){return Math.round(v*ctx.getResources().getDisplayMetrics().density);}
    private TextView label(String text,int size){
        TextView v=new TextView(ctx);v.setText(text);v.setTextSize(size);v.setTextColor(foreground);return v;
    }
    private GradientDrawable tile(boolean selected){
        GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(10));
        d.setColor(selected?0x242b9a66:(foreground&0x00ffffff)|0x0d000000);
        d.setStroke(dp(selected?2:1),selected?0xff299a66:(foreground&0x00ffffff)|0x28000000);
        return d;
    }
    private void update(){
        preview.invalidate();
        for(int n=0;n<tiles.length;n++)if(tiles[n]!=null){
            tiles[n].setBackground(tile(n==style));tiles[n].setSelected(n==style);
            icons[n].invalidate();
        }
    }
    private void addSlider(String name,int min,int max,int current,boolean forSize){
        TextView caption=label(name+"  "+current+"%",13);
        content.addView(caption);
        SeekBar seek=new SeekBar(ctx);seek.setMax(max-min);seek.setProgress(current-min);
        content.addView(seek,new LinearLayout.LayoutParams(-1,dp(35)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar bar,int progress,boolean user){
                int val=min+progress;if(forSize)size=val;else level=val;
                caption.setText(name+"  "+val+"%");update();
            }
            @Override public void onStartTrackingTouch(SeekBar bar){}
            @Override public void onStopTrackingTouch(SeekBar bar){}
        });
    }
    private void toggle(String name,boolean checked,int type){
        Switch sw=new Switch(ctx);sw.setText(name);sw.setChecked(checked);
        sw.setPadding(dp(3),0,dp(3),0);
        content.addView(sw,new LinearLayout.LayoutParams(-1,dp(38)));
        sw.setOnCheckedChangeListener((v,on)->{
            if(type==0)percent=on;else if(type==1)colors=on;else if(type==2)charging=on;else saver=on;
            update();
        });
    }
    private void open(){
        content.addView(preview,new LinearLayout.LayoutParams(-1,dp(46)));
        toggle("图标内显示电量",percent,0);
        TextView hint=label("桌面、锁屏与控制中心 · 选择样式",13);hint.setPadding(0,0,0,dp(6));content.addView(hint);
        int columns=ctx.getResources().getConfiguration().screenWidthDp>=420?4:3;
        for(int row=0;row<(tiles.length+columns-1)/columns;row++){
            LinearLayout line=new LinearLayout(ctx);line.setOrientation(LinearLayout.HORIZONTAL);
            content.addView(line,new LinearLayout.LayoutParams(-1,-2));
            for(int col=0;col<columns;col++){
                final int index=row*columns+col;
                if(index>=tiles.length){
                    View spacer=new View(ctx);
                    LinearLayout.LayoutParams empty=new LinearLayout.LayoutParams(0,1,1);
                    empty.setMargins(dp(3),0,dp(3),0);line.addView(spacer,empty);continue;
                }
                LinearLayout t=new LinearLayout(ctx){
                    @Override protected void onMeasure(int w,int h){
                        if(View.MeasureSpec.getMode(w)==View.MeasureSpec.EXACTLY)
                            h=View.MeasureSpec.makeMeasureSpec(Math.max(dp(58),Math.round(View.MeasureSpec.getSize(w)*.75f)),View.MeasureSpec.EXACTLY);
                        super.onMeasure(w,h);
                    }
                };t.setOrientation(LinearLayout.VERTICAL);t.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
                lp.setMargins(dp(3),dp(3),dp(3),dp(3));line.addView(t,lp);tiles[index]=t;
                icons[index]=new Preview(index);t.addView(icons[index],new LinearLayout.LayoutParams(-1,0,1));
                TextView title=label(BatteryIconPainter.NAMES[index],11);title.setGravity(Gravity.CENTER);
                title.setSingleLine(true);t.addView(title,new LinearLayout.LayoutParams(-1,dp(20)));
                t.setContentDescription(BatteryIconPainter.NAMES[index]);t.setOnClickListener(v->{style=index;update();});
            }
        }
        toggle("充电 / 低电量 / 省电模式颜色",colors,1);
        addSlider("图标大小",80,120,size,true);
        addSlider("模拟电量",0,100,level,false);
        toggle("模拟充电",charging,2);
        toggle("模拟省电",saver,3);
        TextView note=label("选原厂默认可恢复系统样式。保存后重启系统界面生效。模拟选项仅用于预览。",12);
        note.setPadding(0,dp(5),0,0);content.addView(note);
        ScrollView scroll=new ScrollView(ctx);scroll.setFillViewport(false);scroll.addView(content);
        update();
        new AlertDialog.Builder(ctx).setTitle("电池图标")
                .setView(scroll).setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->save()).show();
    }
    private void save(){
        try{
            if(!prefs.edit().putInt("oplus_battery_style",style).putInt("oplus_battery_size",size)
                    .putBoolean("oplus_battery_percent",percent).putBoolean("oplus_battery_colors",colors).commit()){
                Toast.makeText(ctx,"保存失败，请检查 LSPosed 连接",Toast.LENGTH_LONG).show();return;
            }
            String pkg="com.android.systemui";
            if(style!=0&&!ScopeServiceBridge.isInScope(pkg)){
                ScopeServiceBridge.requestScope(pkg,(p,state,msg)->{
                    if(state==ScopeServiceBridge.RequestState.REQUESTING)return;
                    ctx.runOnUiThread(()->Toast.makeText(ctx,state==ScopeServiceBridge.RequestState.APPROVED
                            ?"已授权，请重启系统界面":"请在 LSPosed 勾选系统界面后重启",Toast.LENGTH_LONG).show());
                });
            }else Toast.makeText(ctx,"已保存，请重启系统界面",Toast.LENGTH_LONG).show();
        }catch(RuntimeException e){Toast.makeText(ctx,"保存失败，请检查 LSPosed 连接",Toast.LENGTH_LONG).show();}
    }
    private final class Preview extends View{
        private final int preset;
        private final BatteryIconPainter painter=new BatteryIconPainter();
        Preview(int preset){super(ctx);this.preset=preset;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);int s=preset<0?style:preset;
            if(preset<0){
                android.graphics.Paint p=new android.graphics.Paint(3);p.setColor(foreground);p.setTypeface(Typeface.DEFAULT_BOLD);
                p.setTextSize(dp(13));c.drawText("07:37",dp(8),getHeight()/2f-dp(1),p);
                p.setTextSize(dp(9));c.drawText("周二 12.22",dp(8),getHeight()/2f+dp(10),p);
                float h=dp(BatteryStylePolicy.heightDp(size)*1.65f);
                float w=dp(BatteryStylePolicy.widthDp(s==0?7:s,size,charging)*1.65f);
                float signalRight=getWidth()-w-dp(10);
                float barWidth=dp(2.2f), pitch=dp(3.1f), y=getHeight()/2f;
                for(int n=0;n<4;n++){
                    float x=signalRight-dp(13)+n*pitch;
                    p.setColor(foreground);
                    c.drawRoundRect(x,y-dp(2+n*2),x+barWidth,y,dp(.7f),dp(.7f),p);
                    p.setAlpha(n<2?255:80);
                    c.drawRoundRect(x,y+dp(1.5f),x+barWidth,y+dp(4),dp(.7f),dp(.7f),p);
                }
                painter.draw(c,getWidth()-w-dp(8),(getHeight()-h)/2,w,h,s,level,foreground,percent&&s!=0,charging,saver,colors);
            }else painter.draw(c,dp(9),dp(7),getWidth()-dp(18),getHeight()-dp(14),
                    s,level,foreground,percent&&s!=0,charging,saver,colors);
        }
    }
}


