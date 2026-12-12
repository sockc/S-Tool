package com.sockc.unicomhook;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Credential-encrypted rules are accessed only on BOOT_COMPLETED, after user unlock. */
public final class FreezeBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent){
        if(intent==null||!Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction()))return;
        FreezeRunStore store=new FreezeRunStore(c);
        if(!store.boot()||!store.requested())return;
        if(!store.canRestore()){store.note("开机恢复未执行：权限或配置不满足");return;}
        try{
            c.startForegroundService(new Intent(c,LockFreezeService.class).setAction(LockFreezeService.BOOT));
        }catch(Exception e){
            store.note("系统未允许开机恢复，请手动开启");
        }
    }
}