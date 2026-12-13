# RC6 gentle-mode pilot

The S-Tool gentle-mode pilot is an independent per-app native Android background restriction, not Thanox's complete gentle-mode implementation. It does not kill or suspend a package, implement an event-driven background-service interceptor, or guarantee that Content Provider requests are blocked. Existing lock, exit and swipe rules are unchanged.

- Explicit user action, package-level RUN_ANY_IN_BACKGROUND only. No UID writes, resets of unrelated AppOps, daemon, polling or automatic rewrite.
- Validate current installation and protected roles; reject unrecognized AppOps output and UID overrides. Record original mode before writing ignore. No-record output with an explicit default allow is restored to effective allow, not an assumed explicit default mode. On vendor output ambiguity skip mutation.
- Root timeout, unsuccessful readback or crash keeps the original-mode journal. Restore only if current value is still ignore or already matches the original; do not overwrite a different external mode. An external write of the identical ignore value cannot be distinguished from ours, and there is no atomic compare-and-set across the shell commands.
- If ColorOS reverts restriction, inspect reports the discrepancy; explicit user action can reapply only if current mode equals the saved original. Other modes are not silently overwritten.
- Restore before uninstalling S-Tool, clearing app data, or changing installation identity; system AppOps restrictions may persist after S-Tool is gone. A package reinstallation or changed protected role blocks automatic restoration. Existing external ignore/deny is never claimed as S-Tool-owned.
- Test on a nonessential ordinary app, not a payment, messaging, navigation or music app. Verify notifications and background sync, before/after/restore AppOps state, unknown output, permission failure, process crash recovery, UID overrides, app reinstallation and external setting changes. Device-specific effect and battery savings remain unverified.
- Read-only example for owner user:
  `su -c 'cmd appops get --user 0 com.facebook.katana RUN_ANY_IN_BACKGROUND'`
  and `su -c 'cmd appops get --user 0 10344 RUN_ANY_IN_BACKGROUND'` only if UID 10344 is confirmed current. Do not run mutation commands manually for this test.

Android reference: https://developer.android.com/topic/performance/background-optimization and https://developer.android.com/topic/performance/power/test-power.
