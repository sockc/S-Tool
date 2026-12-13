package com.sockc.unicomhook;

import android.content.Context;
import android.content.SharedPreferences;
import android.app.NotificationManager;
import android.app.NotificationChannel;
import android.os.UserManager;

/** Only explicit service start/stop and exceptional outcomes are persisted. */
final class FreezeRunStore {
    private final Context c;
    private final SharedPreferences prefs;
    FreezeRunStore(Context c){
        this.c=c.getApplicationContext();
        prefs=c.getSharedPreferences("s_tool_freeze_run_v1",Context.MODE_PRIVATE);
    }
    boolean boot(){return prefs.getBoolean("boot",false);}
    boolean boot(boolean on){return prefs.edit().putBoolean("boot",on).commit();}
    boolean requested(){return prefs.getBoolean("requested",false);}
    String last(){return prefs.getString("last","未启动");}
    boolean started(String reason){
        return prefs.edit().putBoolean("requested",true).putString("last",reason).commit();
    }
    boolean stopped(String reason){
        return prefs.edit().putBoolean("requested",false).putString("last",reason).commit();
    }
    boolean note(String reason){return prefs.edit().putString("last",reason).commit();}
    static boolean notifications(Context c){
        try{
            NotificationManager n=c.getSystemService(NotificationManager.class);
            if(n==null||!n.areNotificationsEnabled())return false;
            NotificationChannel channel=n.getNotificationChannel(LockFreezeService.CHANNEL);
            return channel==null||channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
        }catch(Exception e){return false;}
    }
    boolean canRestore(){
        UserManager user=c.getSystemService(UserManager.class);
        return FreezeRunPolicy.restore(boot(),requested(),user!=null&&user.isUserUnlocked(),notifications(c),
                !new LockFreezeStore(c).rules().isEmpty()||
                !new ExitFreezeStore(c).rules().isEmpty()&&ExitFreezeMonitor.permitted(c));
    }
}