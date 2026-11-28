# Decisions

Choices made where the build spec did not name a type or a file.

## Step 1

- `BusinessDates.SelectableDate` is the row for `selectableDates()`. The spec names the method and the label pattern, not the return type.
- `todayManila` converts the clock instant into `Asia/Manila` with `withZoneSameInstant`. A clock that returns 17:00Z still lands on the next Manila calendar day.
- `Money.toDisplay` uses the peso sign plus en-PH grouping (comma thousands, dot decimals). The JDK currency formatter can print `PHP` instead of `₱`.
- `Money.parse` accepts a whole number or 1–2 decimal places. It rejects a trailing dot, grouping commas, a leading sign, 3+ decimals, and amounts above 999,999.99.
- Launcher activity is an empty `KioskActivity`. Lock, navigation, and lock-task are later steps.
- App display name is `McJim Sales Kiosk`.
- Night mode uses the same light Material Components theme so the kiosk does not switch to a dark theme.
- `ServiceLocator` exposes `AppClock` and, from step 2, the Room database. Repositories are added in later steps.
- Photo feature flags are `false` on both flavors. `USE_MOCK_API` is true only on the `mock` flavor.
- Roboto files are the Apache-2.0 Roboto TTFs (weights 400, 500, 700) from Google Fonts.

## Step 2

- `setting` is a key/value table. The spec names `key` as the primary key and then lists the setting names (`device_id`, pin hashes, and the rest).
- Default PINs are hashed at database creation with PBKDF2-HMAC-SHA256, 120,000 iterations, a fresh 16-byte salt, and a 256-bit key. The pins themselves are not stored. `device_id` is a random UUID.
- `LockedException` is thrown by the line and promo-day write methods when the promo-day is already PENDING or SENT. The 64-line and 40-open caps are counts the DAOs expose; `Limits.java` enforces them in a later step.
- No `TypeConverter` is registered. Every column is a String, integer, long, or boolean. `Converters.java` is the empty place the spec names for later types.
- Photo-import tables from the version-1 model are created now so V3.1 does not need a migration. No photo screen is built.
- `Money` stays out of the entities: prices are `long` centavos, as the spec requires.

## Step 3

- `PinRepository` checks the system and master hashes. A wrong PIN is a normal result (`ok(false)`) and is audited as `PIN_FAIL`. A Room or missing-hash failure is `Result.fail("storage")` and is not audited. The PIN digits are never written into `audit_log.detail`.
- Hashing runs on `AppExecutors.diskIO()`. The lock screen shows a spinner until the check returns.
- `KioskActivity.unlocked` stays in memory only, so a process restart opens on SYSTEM LOCKED again. Back does nothing on the lock screen and on Home, and it does not finish the activity. Hardware keys on the lock screen are swallowed so a scanner cannot fill the PIN.
- Home shows the seven spec buttons. Only `Lock` navigates. Daily Sales, Recon, PDF, History, Sync status, and Settings stay on Home until those screens are built.
- The Home footer reads `last_success_post_at`, waiting outbox rows, and `NEEDS_ATTENTION` rows. With a fresh database it reads "Last sync: never · Waiting: 0 batch(es)". The store chip is an em dash until a store config row exists. The scanner dot stays grey.

## Step 4

- `KioskManager.applyPolicies()` is empty, and the activity does not call `startLockTask()`. Step 15 fills in lock-task packages, status bar, keyguard, persistent Home, and the pinning fallback. The manifest already has `lockTaskMode="if_whitelisted"`, `singleTask`, and the Home intent filter so that later step can turn them on.
- Idle dim is 60 seconds and idle return-to-lock is 300 seconds, from `dim_after_sec` and `lock_after_sec`, with those numbers as the fallback. A touch or a future scan restores brightness and restarts both timers. The screen-on flag follows plug state only.
- If idle lock drops an unsaved entry, the "Unsaved item discarded" snackbar shows after the next successful PIN. No sheet exists yet, so nothing marks an unsaved entry.
- `BootReceiver` starts the activity after `BOOT_COMPLETED` and does not treat that as the reliable reboot path. Persistent Home is step 15.
