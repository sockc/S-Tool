package com.sockc.unicomhook;
public class BatteryStyleTest {
    public static void main(String[] args){
        for(int s=-2;s<BatteryStylePolicy.STYLE_COUNT+3;s++){
            int valid=BatteryStylePolicy.style(s);
            if(valid<0||valid>=BatteryStylePolicy.STYLE_COUNT||(s>=0&&s<BatteryStylePolicy.STYLE_COUNT&&valid!=s)||(s>=BatteryStylePolicy.STYLE_COUNT&&valid!=0))throw new AssertionError("style");
            for(int z=50;z<=150;z++){
                int normalized=BatteryStylePolicy.size(z);
                if(normalized<80||normalized>120)throw new AssertionError("size");
                int w=BatteryStylePolicy.widthDp(valid,z,false);
                if(w<12||w>32||BatteryStylePolicy.widthDp(valid,z,true)<=w)throw new AssertionError("width");
            }
        }
        for(int l=-10;l<=110;l++){
            int actual=BatteryStylePolicy.level(l);
            if(actual!=Math.max(0,Math.min(100,l)))throw new AssertionError("level");
        }
        if(!BatteryStylePolicy.eligible("home")||!BatteryStylePolicy.eligible("qs")||
           !BatteryStylePolicy.eligible("qsSplit")||BatteryStylePolicy.eligible("keyguard")||
           BatteryStylePolicy.eligible(null))throw new AssertionError("scope");
        int tint=0xffeeeeee;
        if(BatteryStylePolicy.accent(tint,10,false,false,true)!=0xfff05e60||
           BatteryStylePolicy.accent(tint,80,true,false,true)!=0xff45c879||
           BatteryStylePolicy.accent(tint,80,false,true,true)!=0xffe9b443||
           BatteryStylePolicy.accent(tint,10,true,true,false)!=tint||
           BatteryStylePolicy.accent(tint,80,false,false,true)!=tint)throw new AssertionError("colors");
        for(int px=1;px<=200;px++){
            int compact=SignalGeometryPolicy.compact(px);
            if(compact<1||compact>px||Math.abs(compact-px*.8f)>.501f)
                throw new AssertionError("signal size");
        }
        if(SignalGeometryPolicy.compactLayout(-1)!=-1||SignalGeometryPolicy.compactLayout(-2)!=-2||
                SignalGeometryPolicy.compactLayout(0)!=0)throw new AssertionError("native layout sentinels");
        System.out.println("PASS battery styles, width, level, colors and HOME/QS scope");
    }
}

