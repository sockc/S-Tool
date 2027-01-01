package com.sockc.unicomhook;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;

public final class ConfigProvider extends ContentProvider {

    public static final String AUTHORITY =
            "com.sockc.unicomhook.config";
    public static final Uri CONTENT_URI =
            Uri.parse("content://" + AUTHORITY);

    public static final String METHOD_PING =
            "ping";
    public static final String METHOD_GET_ALL =
            "get_all";
    public static final String METHOD_REPORT_INJECTION =
            "report_injection";
    public static final String METHOD_REPORT_HOOK_RESULT =
            "report_hook_result";
    public static final String METHOD_REPORT_SPLASH_SKIP =
            "report_splash_skip";

    public static final String KEY_PROTOCOL_VERSION =
            "_protocol_version";
    public static final String KEY_PROVIDER_READY =
            "_provider_ready";
    public static final String KEY_PACKAGE_NAME =
            "_package_name";
    public static final String KEY_PROCESS_NAME =
            "_process_name";
    public static final String KEY_FEATURE_ID =
            "_feature_id";
    public static final String KEY_SUCCESS =
            "_success";
    public static final String KEY_SUMMARY =
            "_summary";
    public static final String KEY_RECORDED =
            "_recorded";
    public static final String KEY_SCORE =
            "_score";

    public static final String METHOD_GET_SMS_OVERRIDES = "get_sms_overrides";

    public static final int PROTOCOL_VERSION = 10;
    static final String METHOD_AD_EVENT = "ad_event";
    static final String METHOD_AD_BATCH = "ad_batch";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(
            String method,
            String arg,
            Bundle extras
    ) {
        if (GoogleGeoDiagnostic.METHOD.equals(method)) {
            return GoogleGeoDiagnostic.call(getContext(),arg,extras);
        }
        if (SwipeFreezeBridge.METHOD.equals(method)) {
            return SwipeFreezeBridge.call(getContext(),arg,extras);
        }

        if (ProviderWakePilotStore.METHOD.equals(method)) {
            return ProviderWakePilotStore.query(getContext(),arg,extras);
        }

        if (METHOD_PING.equals(method)) {
            Bundle result = new Bundle();
            result.putBoolean(
                    KEY_PROVIDER_READY,
                    true
            );
            result.putInt(
                    KEY_PROTOCOL_VERSION,
                    PROTOCOL_VERSION
            );
            return result;
        }

        if (METHOD_GET_ALL.equals(method)) {
            return buildConfigBundle();
        }

        if (METHOD_GET_SMS_OVERRIDES.equals(method)) {
            Context context = getContext();
            if (context == null || !callerOwnsPackage(
                    context, "com.google.android.apps.messaging")) return new Bundle();
            SharedPreferences prefs = context.getSharedPreferences(
                    FeaturePrefs.PREF_FILE, Context.MODE_PRIVATE);
            return SmsSenderOverrides.snapshot(prefs);
        }

        if (METHOD_AD_BATCH.equals(method)) {
            Bundle result=new Bundle();Context c=getContext();
            if(c==null||extras==null)return result;
            try{
                String pkg=extras.getString(KEY_PACKAGE_NAME);
                if(!callerOwnsPackage(c,pkg))return result;
                String[] features=extras.getStringArray("features"),events=extras.getStringArray("events");
                int[] counts=extras.getIntArray("counts");
                if(features==null||events==null||counts==null||features.length!=events.length||features.length!=counts.length
                        ||features.length==0||features.length>AdEventBatch.MAX_ROWS)return result;
                java.util.List<AdEventBatch.Row> rows=new java.util.ArrayList<>();
                for(int i=0;i<features.length;i++)rows.add(new AdEventBatch.Row(features[i],events[i],counts[i]));
                if(!AdEventBatch.valid(rows,(f,e)->AdRuntimeStats.allowed(pkg,f,e)))return result;
                AdRuntimeStats.recordBatch(c,pkg,rows);result.putBoolean(KEY_RECORDED,true);
            }catch(Throwable ignored){}
            return result;
        }
        if (METHOD_AD_EVENT.equals(method)) {
            Bundle result = new Bundle();
            Context c = getContext();
            if (c != null && extras != null) {
                String pkg = extras.getString(KEY_PACKAGE_NAME);
                String feature = extras.getString(KEY_FEATURE_ID);
                String event = extras.getString("event");
                int count = extras.getInt("count", 0);
                if (callerOwnsPackage(c, pkg) && AdRuntimeStats.allowed(pkg, feature, event)
                        && count > 0 && count <= 10000) {
                    AdRuntimeStats.record(c, pkg, feature, event, count);
                    result.putBoolean(KEY_RECORDED, true);
                }
            }
            return result;
        }

        if (METHOD_REPORT_INJECTION.equals(method)) {
            return recordInjection(
                    extras
            );
        }

        if (METHOD_REPORT_HOOK_RESULT.equals(method)) {
            return recordHookResult(
                    extras
            );
        }

        if (METHOD_REPORT_SPLASH_SKIP.equals(method)) {
            return recordSplashSkip(
                    extras
            );
        }

        return super.call(
                method,
                arg,
                extras
        );
    }

    private Bundle buildConfigBundle() {
        Context context = getContext();

        if (context == null) {
            return null;
        }

        SharedPreferences preferences =
                context.getSharedPreferences(
                        FeaturePrefs.PREF_FILE,
                        Context.MODE_PRIVATE
                );

        FeaturePrefs.migrateUniversalAppSelections(
                preferences
        );
        FeaturePrefs.migrateIndependentUniversalCapabilities(
                preferences
        );
        FeaturePrefs.migrateGaodeMinimalHome(
                preferences
        );

        String[] callerPackages = context.getPackageManager().getPackagesForUid(Binder.getCallingUid());
        boolean own = Binder.getCallingUid() == android.os.Process.myUid();
        if (!own && (callerPackages == null || callerPackages.length == 0)) return null;
        java.util.Set<String> allowed = ConfigScopePolicy.allowedKeys(callerPackages,own);
        java.util.Map<String,?> snapshot=preferences.getAll();
        Bundle result = new Bundle();

        result.putBoolean(
                KEY_PROVIDER_READY,
                true
        );
        result.putInt(
                KEY_PROTOCOL_VERSION,
                PROTOCOL_VERSION
        );

        for (String key
                : FeatureRegistry.allPreferenceKeys()) {
            if (!allowed.contains(key)) continue;
            boolean defaultValue =
                    FeatureRegistry.defaultEnabled(
                            key
                    );
            boolean value;

            if ("unicom.screenshot_privacy".equals(key)
                    && !snapshot.containsKey(key)
                    && snapshot.containsKey("screenshot_privacy")) {
                Object old=snapshot.get("screenshot_privacy");value=old instanceof Boolean?(Boolean)old:defaultValue;
            } else {
                Object stored=snapshot.get(key);value=stored instanceof Boolean?(Boolean)stored:defaultValue;
            }

            result.putBoolean(
                    key,
                    value
            );
        }

        for (java.util.Map.Entry<String, ?> entry
                : snapshot.entrySet()) {
            String key =
                    entry.getKey();
            Object value =
                    entry.getValue();

            if (FeatureRegistry.isUniversalAppKey(
                    key
            )
                    && value instanceof Boolean) {
                if (!ConfigScopePolicy.appKeyAllowed(key,callerPackages,own)) continue;
                result.putBoolean(
                        key,
                        (Boolean) value
                );
            }
        }

        result.putLong(
                FeaturePrefs.KEY_LAST_CHANGED_AT,
                snapshot.get(FeaturePrefs.KEY_LAST_CHANGED_AT) instanceof Long?(Long)snapshot.get(FeaturePrefs.KEY_LAST_CHANGED_AT):0L
        );

        return result;
    }

    private Bundle recordInjection(
            Bundle extras
    ) {
        Bundle result = new Bundle();
        result.putBoolean(
                KEY_RECORDED,
                false
        );

        Context context = getContext();

        if (context == null
                || extras == null) {
            return result;
        }

        String packageName =
                extras.getString(
                        KEY_PACKAGE_NAME
                );

        if (!callerOwnsPackage(
                context,
                packageName
        )) {
            return result;
        }

        InjectionStatus.record(
                context,
                packageName
        );

        result.putBoolean(
                KEY_RECORDED,
                true
        );

        return result;
    }

    private Bundle recordHookResult(
            Bundle extras
    ) {
        Bundle result = new Bundle();
        result.putBoolean(
                KEY_RECORDED,
                false
        );

        Context context = getContext();

        if (context == null
                || extras == null) {
            return result;
        }

        String packageName =
                extras.getString(
                        KEY_PACKAGE_NAME
                );
        String featureId =
                extras.getString(
                        KEY_FEATURE_ID
                );

        if (featureId == null
                || !FeatureRegistry.allPreferenceKeys().contains(featureId)
                || !callerOwnsPackage(
                context,
                packageName
        )) {
            return result;
        }

        boolean success =
                extras.getBoolean(
                        KEY_SUCCESS,
                        false
                );

        if (success) {
            HookStatus.clearFailure(
                    context,
                    packageName,
                    featureId
            );
        } else {
            HookStatus.recordFailure(
                    context,
                    packageName,
                    featureId,
                    extras.getString(
                            KEY_SUMMARY
                    )
            );
        }

        result.putBoolean(
                KEY_RECORDED,
                true
        );

        return result;
    }

    private Bundle recordSplashSkip(
            Bundle extras
    ) {
        Bundle result =
                new Bundle();

        result.putBoolean(
                KEY_RECORDED,
                false
        );

        Context context =
                getContext();

        if (context == null
                || extras == null) {
            return result;
        }

        String packageName =
                extras.getString(
                        KEY_PACKAGE_NAME
                );

        if (!callerOwnsPackage(
                context,
                packageName
        )) {
            return result;
        }

        int score =
                extras.getInt(
                        KEY_SCORE,
                        0
                );

        SplashSkipStatus.recordSuccess(
                context,
                packageName,
                score
        );

        result.putBoolean(
                KEY_RECORDED,
                true
        );

        return result;
    }

    private boolean callerOwnsPackage(
            Context context,
            String packageName
    ) {
        if (packageName == null
                || packageName.trim().isEmpty()) {
            return false;
        }

        PackageManager packageManager =
                context.getPackageManager();

        String[] packages =
                packageManager.getPackagesForUid(
                        Binder.getCallingUid()
                );

        if (packages == null) {
            return false;
        }

        for (String candidate : packages) {
            if (packageName.equals(candidate)) {
                return true;
            }
        }

        return false;
    }

    public static boolean isAvailable(
            Context context
    ) {
        if (context == null) {
            return false;
        }

        try {
            Bundle result =
                    context.getContentResolver()
                            .call(
                                    CONTENT_URI,
                                    METHOD_PING,
                                    null,
                                    null
                            );

            return result != null
                    && result.getBoolean(
                    KEY_PROVIDER_READY,
                    false
            );
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean reportInjection(
            Context context,
            String packageName,
            String processName
    ) {
        if (context == null
                || packageName == null) {
            return false;
        }

        try {
            Bundle extras = new Bundle();
            extras.putString(
                    KEY_PACKAGE_NAME,
                    packageName
            );
            extras.putString(
                    KEY_PROCESS_NAME,
                    processName
            );

            Bundle result =
                    context.getContentResolver()
                            .call(
                                    CONTENT_URI,
                                    METHOD_REPORT_INJECTION,
                                    null,
                                    extras
                            );

            return result != null
                    && result.getBoolean(
                    KEY_RECORDED,
                    false
            );
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean reportHookResult(
            Context context,
            String packageName,
            String featureId,
            boolean success,
            String summary
    ) {
        if (context == null
                || packageName == null
                || featureId == null) {
            return false;
        }

        try {
            Bundle extras = new Bundle();
            extras.putString(
                    KEY_PACKAGE_NAME,
                    packageName
            );
            extras.putString(
                    KEY_FEATURE_ID,
                    featureId
            );
            extras.putBoolean(
                    KEY_SUCCESS,
                    success
            );
            extras.putString(
                    KEY_SUMMARY,
                    summary
            );

            Bundle result =
                    context.getContentResolver()
                            .call(
                                    CONTENT_URI,
                                    METHOD_REPORT_HOOK_RESULT,
                                    null,
                                    extras
                            );

            return result != null
                    && result.getBoolean(
                    KEY_RECORDED,
                    false
            );
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean reportSplashSkip(
            Context context,
            String packageName,
            int score
    ) {
        if (context == null
                || packageName == null) {
            return false;
        }

        try {
            Bundle extras =
                    new Bundle();

            extras.putString(
                    KEY_PACKAGE_NAME,
                    packageName
            );
            extras.putInt(
                    KEY_SCORE,
                    score
            );

            Bundle result =
                    context.getContentResolver()
                            .call(
                                    CONTENT_URI,
                                    METHOD_REPORT_SPLASH_SKIP,
                                    null,
                                    extras
                            );

            return result != null
                    && result.getBoolean(
                    KEY_RECORDED,
                    false
            );
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public Cursor query(
            Uri uri,
            String[] projection,
            String selection,
            String[] selectionArgs,
            String sortOrder
    ) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(
            Uri uri,
            ContentValues values
    ) {
        throw new UnsupportedOperationException(
                "S Tool config is read-only"
        );
    }

    @Override
    public int delete(
            Uri uri,
            String selection,
            String[] selectionArgs
    ) {
        throw new UnsupportedOperationException(
                "S Tool config is read-only"
        );
    }

    @Override
    public int update(
            Uri uri,
            ContentValues values,
            String selection,
            String[] selectionArgs
    ) {
        throw new UnsupportedOperationException(
                "S Tool config is read-only"
        );
    }
}
