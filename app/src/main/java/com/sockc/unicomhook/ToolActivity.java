package com.sockc.unicomhook;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;

/** Activity-scoped appearance, independent of feature preferences and other app processes. */
abstract class ToolActivity extends Activity {
    static final String APPEARANCE_PREFS="s_tool_appearance";
    static final int SYSTEM=0,LIGHT=1,DARK=2;
    private boolean darkAppearance;
    static int appearance(Context c){
        int mode=c.getSharedPreferences(APPEARANCE_PREFS,Context.MODE_PRIVATE).getInt("mode",SYSTEM);
        return mode==LIGHT||mode==DARK?mode:SYSTEM;
    }
    static boolean darkFor(Context c,int mode){
        return mode==DARK||mode==SYSTEM&&
                (c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
    }
    final boolean isDarkAppearance(){return darkAppearance;}
    @Override protected void onCreate(Bundle state){
        darkAppearance=darkFor(this,appearance(this));
        setTheme(darkAppearance?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(state);
    }
    final void chooseAppearance(int mode){
        if(mode!=SYSTEM&&mode!=LIGHT&&mode!=DARK)return;
        if(mode==appearance(this))return;
        if(getSharedPreferences(APPEARANCE_PREFS,MODE_PRIVATE).edit().putInt("mode",mode).commit())recreate();
        else android.widget.Toast.makeText(this,"外观设置保存失败",android.widget.Toast.LENGTH_SHORT).show();
    }
}
