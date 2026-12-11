package com.sockc.unicomhook;

public final class UiPaletteTest {
    private static double channel(int v){
        double x=v/255.0;return x<=0.04045?x/12.92:Math.pow((x+0.055)/1.055,2.4);
    }
    private static double luminance(int c){
        return .2126*channel((c>>>16)&255)+.7152*channel((c>>>8)&255)+.0722*channel(c&255);
    }
    public static void main(String[] args){
        int checks=0;
        int[] texts={UiPalette.TEXT,UiPalette.MUTED,UiPalette.ACCENT,UiPalette.SUCCESS,UiPalette.WARNING,UiPalette.DANGER};
        int[] backgrounds={UiPalette.BG,UiPalette.SURFACE,UiPalette.TINT,UiPalette.SELECTED,UiPalette.SUBCARD,UiPalette.DANGER_BG};
        for(boolean dark:new boolean[]{false,true}){
            for(int text:texts)for(int bg:backgrounds){
                double a=luminance(UiPalette.resolve(dark,text)),b=luminance(UiPalette.resolve(dark,bg));
                double ratio=(Math.max(a,b)+.05)/(Math.min(a,b)+.05);
                if(ratio<4.5)throw new AssertionError("Low contrast: "+dark+" "+Integer.toHexString(text)+" / "+Integer.toHexString(bg)+" = "+ratio);
                checks++;
            }
        }
        System.out.println("PASS "+checks+" UI palette text contrast cases");
    }
}
