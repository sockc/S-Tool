# S-Tool V1.8.3 RC8 release acceptance

## Candidate scope

Version 1.8.3 / code 1803. Existing V1.8.2 features, manifest permissions and signing configuration preserved. No notification-bar quick settings tile or system_server injection. New provider and single-card pilots default disabled. Native gentle restrictions are explicit per-app operations. No changes to unrelated advertisement, firewall or template features are intended.

## Required device checks (not yet performed)

1. Upgrade V1.8.2 on a rooted phone; verify existing enrolled applications, strict settings, boot restore and original manual stop. Do not enable any pilot automatically.
2. Enable usage access, select an ordinary test app, choose swipe-only and start automatic service. Explicitly select the actual supported launcher in LSPosed, then restart it normally. Do not select System Framework. Verify launcher starts and Home / app switching do not cause a stop.
3. Swipe that app's single card; correlate launcher removeTask, task ID, queued event and package stopped state. Confirm the icon remains colored and opening it normally clears stopped state.
4. Multi-card, rapid reopen, lock screen, active audio, user/profile and unsupported launcher tests must skip uncertain events. Clear-all is diagnostic only.
5. Stop automatic service during work or Root startup; old session tickets and mode revisions must not execute after restart. Check root denial and revoked usage access. A command already launched cannot be recalled.
6. For Facebook, enroll exact installation and explicitly enable only one known provider source at a time. Scope and restart the source app. Confirm stopped before test, then check provider hook log and stopped state after attempting the known source request. Verify normal Facebook launch, third-party login/sharing and disabled-rule behavior. No claim of universal wake prevention.
7. Gentle: verify pre-write AppOp journal, readback, original effective mode restoration, existing external restriction and unknown UID mode handling. Restore before uninstall or data clear. Do not use nonessential test as proof for payment apps.
8. On ColorOS 16 and One UI, check zero unexpected periodic exit polls, lock alarms and lock WakeLocks in swipe-only idle baseline. Measure actual energy separately. Counters exclude source-process Hook work.
9. Check compact layout and advanced settings; preserve access to recovery, mode switches, diagnostics and stop. Validate manual-mode and boot recovery.
10. On final release, verify signed APK certificate continuity and release tag. CI only proves build and policy regression, not device-specific behavior.

## Read-only live diagnostics

```sh
su -c 'logcat -b main -b events -v threadtime -T 1 "S-Tool/Swipe:I" "S-Tool/Xposed:I" wm_task_removed:V am_proc_start:V am_kill:V "*:S"'
```

Only share relevant, redacted lines. Stop stream with Ctrl+C. No log clearing. A launcher acceptance line alone is not proof of user gesture. A skip line is rate-limited and may not be emitted for every rejected event. No physical device or battery acceptance is asserted.

## Rollback

Stop automatic freeze, disable independent provider source switches, restore gentle-mode AppOps using the saved original values, remove pilot LSPosed scopes and restart affected apps. Existing stopped applications can be opened normally. Do not assume disabling the automatic service restores separately applied persistent system settings.
