package com.sockc.unicomhook;

/** Package-specific configuration, using the same fail-closed UI engine. */
public final class HelloHook implements HookModule {
    @Override public void handleLoadPackage(LoadPackageParam param) {
        new MarketingPopupHook().handleLoadPackage(param);
    }
}
