# V1.8.3 RC3 — Recent task removal evidence collection

## Scope

No quick-settings tile, system_server injection, persistent Root process, automatic stop, or background polling is introduced by this probe. A task-removal callback (even a verified AOSP callback) does not itself establish that a human swiped a card. On Android 16 ColorOS and Samsung One UI the source and reason must be confirmed before enabling a mutating path.

## Read-only device procedure

Run the following in Termux, on the owner user, with the existing Root manager. This live stream is manually controlled: Ctrl+C ends it. Do not clear the event log.

```sh
su -c 'logcat -b events -v threadtime -T 1 wm_task_removed:V am_remove_task:V wm_task_created:V am_create_task:V "*:S"'
```

Test one ordinary non-payment application in this order, noting the wall time and behavior for each case:
1. Launch app, Home, return to app.
2. Switch to a different app and return.
3. Remove its card in Recents.
4. Launch it again and use Recents Clear All.
5. If app supports finish-and-remove-task from its own UI, test that separately.
6. Check multi-window / multiple recent cards and return to app immediately after swipe.

For an app-specific comparison, a separate read-only command is:
```sh
su -c 'dumpsys activity recents'
```
The full dump can include unrelated app information; only share relevant redacted sections. Do not use the dump as proof of user intent.

The in-app diagnostic is an on-demand snapshot of recent event-buffer entries, not an event listener. It is useful to check which tags exist but may include prior events. No event line grants freeze permission. On devices with no useful event provenance the next stage must investigate a Root TaskStackListener or narrowly scoped launcher-origin adapter, keeping automatic freeze disabled unless source identity and target mapping are established. Task identity, remaining tasks, UID activity, app reopen, current installation identity and existing protection rules must all be checked before future force-stop.

## References

- https://android.googlesource.com/platform/frameworks/base/+/0d37ba1428e0bf7a54a0c9c20a48b568dd695634/core/java/android/app/TaskStackListener.java
- https://android.googlesource.com/platform/frameworks/base/+/64eaba03c5db8b431aef8a88d40593631951fe99/core/java/android/app/ITaskStackListener.aidl
- https://tornaco.github.io/Thanox-Docs/en/guide/clean_task.html

## RC4B launcher-origin probe

Explicitly enable the S-Tool LSPosed scope for the actual launcher only, e.g. `com.android.launcher` on the reported ColorOS device. The Samsung candidate is `com.sec.android.app.launcher`; verify the installed home package first. Restart the selected launcher by the normal LSPosed/device procedure. Do not enable the System Framework scope. This probe never changes a task or app state.

In Termux:

```sh
su -c 'logcat -b main -b events -v threadtime -T 1 "S-Tool/Swipe:I" wm_task_removed:V am_remove_task:V "*:S"'
```

Expected diagnostic markers (examples, not measured):
- `read-only launcher probe ready source=com.android.launcher`
- `removeTask accepted source=com.android.launcher taskId=19031`
- `clearAll request returned source=com.android.launcher`

Correlate task ID and event time with the system event. Home and ordinary application switching are negative cases. A clear-all return is not proof of which tasks were removed. The probe deliberately cannot trigger force-stop. If the launcher uses a different vendor path, no result must be interpreted as unsupported adapter, not proof of absence of swipe behavior.

Reversal: deselect the launcher scope and restart the launcher. No added service, permission, timer or persistent Root process.

AOSP interface: https://android.googlesource.com/platform/frameworks/base/+/android16-release/core/java/android/app/ActivityTaskManager.java

## RC4C experimental single-card execution

Default OFF. The in-app switch requires usage access, an explicitly enabled existing automatic freeze service, and manual LSPosed scope for the actual launcher. This supersedes the read-only single-card path of RC4B only when explicitly enabled. The raw callback remains insufficient: the launcher adapter obtains bounded recent-task snapshots before and after a successful removeTask call, checks the target user, and rejects any remaining task of the same package. The provider authenticates the current system default launcher and its Binder UID; the existing service queues at most eight pending jobs, rejects repeated task IDs within a 30-second window, validates installation identity and existing rules, and rechecks usage events, screen/lock state, audio, notification and UID state before force-stop. No polling or new service. Usage events can arrive late, and a reopen race remains possible; physical testing is mandatory. Recents snapshots can be incomplete on vendor builds, so these are candidate guards, not a proof of full vendor compatibility. Launcher-side synchronous Binder queries are limited to removal events; their latency must be measured. Clear-all remains diagnostic only. No System Framework scope.

The Facebook provider pilot additionally requires a current matching existing lock or exit rule for the installed target. It remains limited to observed source/component pairs; it does not prevent all wake mechanisms. Disable individual source switches or remove source scopes to roll back.

Acceptance: successful swipe on an enrolled third-party test app, Home/app switch negative controls, multiple cards of the same app, rapid reopen, automatic service stopped, usage access revoked, expired/duplicate task event, target reinstalled, audio/foreground protection, user/profile mismatch, and launcher stability. Do not enable on payment apps until behavior is verified. 

## RC5 independent trigger modes

- Existing V1.8.2 lock and exit triggers retain their default enabled behavior. Legacy RC4C swipe preference migrates on the first mode change. No enrolled application, strict rule, delay or history is removed.
- Manual (mask 0) stops the automatic service and clears its saved requested state; user-initiated one-shot actions remain available.
- Swipe-only (mask 4) reuses the enrolled lock/exit lists and existing service. No scheduled lock alarm, lock recheck, lock wake lock or exit polling is started. It still requires usage access for event-only reopen protection and explicitly enabled launcher scope. The service and source-process hooks still incur some overhead; actual battery impact is not measured.
- Lock-only (mask 1) uses the existing delayed screen-off cycle, without exit polling.
- Custom combines independent lock, exit and swipe triggers. Changing trigger settings invalidates queued jobs by revision and cancels pending timers when the service receives the refresh action. Previously enrolled applications remain available to manual and swipe actions even if their corresponding automatic triggers are disabled.
- Provider wake protection remains an independent opt-in pilot, not changed by switching the automatic trigger mode.
- Acceptance: switch from intelligent to swipe-only while a lock timer or exit monitor is pending, verify no later old-mode action; manual stops automatic service and prevents boot recovery; swipe-only still accepts configured single-card removals; switch back restores existing rules without reenrollment. Check for no scheduled S-Tool lock alarms and no periodic usage queries with only swipe enabled.
