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
