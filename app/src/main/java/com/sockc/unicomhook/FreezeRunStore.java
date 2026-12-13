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
    int modes(){
        int mask=prefs.getInt("trigger_mask",-1);
        if(mask==-1&&!prefs.contains("trigger_mask"))
            mask=FreezeModePolicy.legacy(c.getSharedPreferences("s_tool_swipe_freeze_v1",Context.MODE_PRIVATE).getBoolean("enabled",false));
        return FreezeModePolicy.valid(mask)?mask:FreezeModePolicy.MANUAL;
    }
    long modeRevision(){return prefs.getLong("trigger_revision",0);}
    boolean mode(int mode){return FreezeModePolicy.has(modes(),mode);}
    boolean modes(int mask){
        if(!FreezeModePolicy.valid(mask))return false;
        synchronized(FreezeRunStore.class){
            if(mask==modes()&&prefs.contains("trigger_mask"))return true;
            SharedPreferences.Editor edit=prefs.edit().putInt("trigger_mask",mask).putLong("trigger_revision",modeRevision()+1);
            if(mask==FreezeModePolicy.MANUAL)edit.putBoolean("requested",false).putString("last","仅手动模式，自动服务已停用");
            return edit.commit();
        }
    }
    boolean mode(int mode,boolean on){
        synchronized(FreezeRunStore.class){return modes(FreezeModePolicy.set(modes(),mode,on));}
    }
    boolean usable(){
        return FreezeModePolicy.usable(modes(),!new LockFreezeStore(c).rules().isEmpty(),
                !new ExitFreezeStore(c).rules().isEmpty(),ExitFreezeMonitor.permitted(c));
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
                usable());
    }
}