package com.sockc.unicomhook;

/** Uses the same bounded, explicit native skip policy as Taobao. */
public final class YingyongbaoHook implements HookModule {
    @Override public void handleLoadPackage(LoadPackageParam p) {
        if (!"com.tencent.android.qqdownloader".equals(p.packageName)
                || !p.packageName.equals(p.processName)) return;
        new SplashSessionHook(p.packageName,true,true).install();
    }
}
