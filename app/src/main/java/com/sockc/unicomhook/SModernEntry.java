package com.sockc.unicomhook;

import com.sockc.unicomhook.compat.XposedBridge;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

public final class SModernEntry
        extends XposedModule {

    private final SMainHook dispatcher =
            new SMainHook();

    private volatile String processName;

    @Override
    public void onModuleLoaded(
            XposedModuleInterface.ModuleLoadedParam param
    ) {
        XposedBridge.init(this);
        processName =
                param.getProcessName();

        XposedBridge.log(
                "S-Tool/Modern: module loaded process="
                        + processName
        );
    }

    @Override
    public void onPackageReady(
            XposedModuleInterface.PackageReadyParam param
    ) {
        if (!param.isFirstPackage()) {
            return;
        }

        XposedBridge.init(this);

        String packageName =
                param.getPackageName();

        String currentProcess =
                processName != null
                        ? processName
                        : packageName;

        if ("com.android.systemui".equals(packageName)) {
            if (packageName.equals(currentProcess)) {
                try {
                    android.content.SharedPreferences prefs=getRemotePreferences("system_ui");
                    boolean carrier=prefs.getBoolean("oplus_carrier",false);
                    boolean lunar=prefs.getBoolean("oplus_lunar",false);
                    if (carrier || lunar) CarrierHook.install(param.getClassLoader(),carrier,lunar);
                    if (prefs.getBoolean("oplus_signal_stack",false)) SignalStackHook.install(param.getClassLoader());
                    if (prefs.getBoolean("oplus_home_clock",false)) HomeClockHook.install(param.getClassLoader());
                    if (prefs.getBoolean("oplus_notification_media",false)) NotificationMediaHook.install(param.getClassLoader());
                    BatteryStyleHook.install(param.getClassLoader(),prefs.getInt("oplus_battery_style",0),
                            prefs.getBoolean("oplus_battery_percent",true),prefs.getBoolean("oplus_battery_colors",true),
                            prefs.getInt("oplus_battery_size",100));
                } catch (Throwable error) {
                    XposedBridge.log("S-Tool/Carrier: unavailable " + error.getClass().getSimpleName());
                }
            }
            return;
        }

        if (GoogleGeoPolicy.target(packageName)) GoogleGeoDiagnostic.install(packageName,currentProcess);
        ProviderWakePilotHook.install(packageName);
        SwipeOriginHook.install(packageName,currentProcess);

        try {
            dispatcher.handleLoadPackage(
                    new LoadPackageParam(
                            packageName,
                            currentProcess,
                            param.getClassLoader()
                    )
            );
        } catch (Throwable throwable) {
            XposedBridge.log(
                    "S-Tool/Modern: dispatch failed "
                            + packageName
                            + ": "
                            + throwable
            );
        }
    }
}
