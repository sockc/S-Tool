package com.sockc.unicomhook;

/** Opaque semantic colors, shared by all native activities and JVM contrast tests. */
final class UiPalette {
    static final int BG=0xfff1f6fd,SURFACE=0xffffffff,TEXT=0xff142339,
            MUTED=0xff626975,ACCENT=0xff145fdb,SUCCESS=0xff166e49,
            WARNING=0xff995b00,DANGER=0xffb42318,TINT=0xffeaf2ff,
            OUTLINE=0xffe3e9f0,SELECTED=0xffe5efff,SUBCARD=0xfff8f9fb,DANGER_BG=0xfffff1ef;
    private UiPalette(){}
    static int resolve(boolean dark,int token){
        if(!dark)return token;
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
            case SUBCARD:return 0xff212c39;
            case DANGER_BG:return 0xff482a2b;
            default:return token;
        }
    }
}
