package com.sockc.unicomhook;

import com.sockc.unicomhook.compat.XposedBridge;

public final class TaobaoHook implements HookModule {
    @Override public void handleLoadPackage(LoadPackageParam p) {
        if (!"com.taobao.taobao".equals(p.packageName) || !p.packageName.equals(p.processName)) return;
        HookConfig config=HookConfig.load();
        boolean cold=config.isEnabled("taobao","taobao.cold_splash");
        boolean warm=config.isEnabled("taobao","taobao.warm_splash");
        if(cold||warm) {
            new SplashSessionHook(p.packageName,cold,warm).install();
            XposedBridge.log("Sockc_Taobao: bounded native skip cold="+cold+" warm="+warm);
        }
    }
}
