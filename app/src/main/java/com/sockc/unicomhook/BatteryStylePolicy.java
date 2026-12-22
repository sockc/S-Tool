package com.sockc.unicomhook;

/** Pure configuration and geometry policy used in the status bar and preview. */
final class BatteryStylePolicy {
    static final int STYLE_COUNT=16;
    static int style(int v){return v>=0&&v<STYLE_COUNT?v:0;}
    static int level(int v){return Math.max(0,Math.min(100,v));}
    static int size(int v){return Math.max(80,Math.min(120,v));}
    static int units(int style){return style==5||style==7||style==8||style==12||style==14?22:36;}
    static int widthDp(int style,int size,boolean charging){
        return Math.round(heightDp(size)*(units(style)+(charging?8:0))/22f);
    }
    static float heightDp(int size){return 15f*size(size)/100f;}
    static int accent(int color,int level,boolean charging,boolean saver,boolean colors){
        if(!colors)return color;
        if(charging)return 0xff45c879;
        if(level<=20)return 0xfff05e60;
        if(saver)return 0xffe9b443;
        return color;
    }
    static boolean eligible(String tag){return "home".equals(tag)||"qs".equals(tag)||"qsSplit".equals(tag);}
}

