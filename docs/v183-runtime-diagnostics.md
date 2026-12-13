# RC7 runtime diagnostics and compact UI

The primary screen places mode, start/stop, immediate and batch freeze above search and the list. Advanced settings retain Root verification, boot recovery, lock delay, strict recheck, usage access, swipe and Provider diagnostics. Gentle-mode entries appear in the configured-app filter so recovery remains accessible.

Diagnostics are read on demand. Counters live in the S-Tool process and reset after process death. Mark a baseline, turn the screen off or use the phone normally, reopen and copy the delta. Root counts include all existing commands through FreezeRootStatus, including explicitly initiated inspections and gentle mode. WakeLock duration is an estimate capped by the 90-second acquisition timeout; scheduled alarm count is not wakeup count. Exit poll count excludes explicit swipe reopen queries. A verified swipe result includes an already-stopped target. Concurrent snapshots are individually atomic per counter, not transactional across counters. Counts are not a measurement of mAh, battery percentage or full process energy; source-process hooks are excluded. No new polling, persistent log, Root command or wake lock is introduced by diagnostics.

Acceptance:
1. Upgrade without resetting application lists or permissions. Check advanced entries and restoration of a gentle-mode app from configured filter.
2. Mark baseline after enabling swipe-only. With no swipe events, exit polls, lock alarms, lock WakeLocks and swipe reopen queries should not increase. Existing independently configured features may use Root.
3. Repeat with a deliberate single-card swipe on an enrolled test app. Verify queued/verified/skipped/failed counter delta and log correlation. Physical vendor compatibility is not inferred from JVM tests.
4. Switch modes during a pending task and verify old scheduled work is canceled. Stop automatic service; independently configured Provider hooks and persistent AppOps remain active until separately disabled/restored.
5. Use actual Android battery statistics or controlled standby measurements for energy comparisons; do not infer savings from counters alone.
