package com.sockc.unicomhook;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class FirewallPackageReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(!Intent.ACTION_PACKAGE_FULLY_REMOVED.equals(intent.getAction())||intent.getData()==null)return;
        int uid=intent.getIntExtra(Intent.EXTRA_UID,-1);
        String pkg=intent.getData().getSchemeSpecificPart();
        Context app=context.getApplicationContext();
        if(!RootNetworkFirewall.recordedOwner(app,uid,pkg))return;
        PendingResult pending=goAsync();
        new Thread(()->{try{RootNetworkFirewall.onRemoved(app,uid,pkg);}finally{pending.finish();}},"S-Tool-firewall-cleanup").start();
    }
}
