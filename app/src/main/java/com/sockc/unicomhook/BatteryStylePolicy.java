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
    // Opaque black/white maximizes contrast against an opaque fill (WCAG relative luminance).
    static int contrastInk(int color){
        double l=.2126*linear((color>>>16)&255)+.7152*linear((color>>>8)&255)+.0722*linear(color&255);
        return l>=Math.sqrt(.0525)-.05?0xff000000:0xffffffff;
    }
    private static double linear(int c){
        double v=c/255.0;
        return v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);
    }
    /** A single opaque foreground and opposite outline, never split by the fill boundary. */
    static int digitInk(int style,int level,int nativeTint,int fill){
        int s=style(style);
        // Rings and the numeric-only style have a transparent center at all levels.
        boolean openCenter=s==5||s==13||s==14;
        return !openCenter&&level(level)>=50?contrastInk(fill):digitOutline(contrastInk(nativeTint));
    }
    static int digitOutline(int ink){return ink==0xff000000?0xffffffff:0xff000000;}
    static boolean eligible(String tag){return "home".equals(tag)||"qs".equals(tag)||"qsSplit".equals(tag)||"keyguard".equals(tag);}
}


