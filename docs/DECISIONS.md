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

## Step 5

- The mock interceptor never calls the network. An empty or non-https base URL becomes `https://kiosk.invalid/api/kiosk/v1/` so Retrofit can start, and the live flavor still refuses cleartext.
- Logging is split: debug builds redact `Authorization`; release builds add no logging interceptor, because that library is debug-only.
- Config pull keeps `local_only` promos and cashiers. Before the phone is registered, config is requested for store `SJDM`.
- A server promo status of `NOT_RECEIVED` does not create a row and does not replace a local OPEN row. `SENT` and `APPROVED` are stored as local SENT and locked.
- An APPROVED clear-request archives that week's business days and deletes their lines and promo-days. A QUEUED clear with no `request_id` waits for the clear-week screen.
- The device token is stored in EncryptedSharedPreferences. The mock token is a fixture value, not a production token.
- Settings toggles (`simulateOffline`, `simulate500`, `simulate401`, delay, reset) exist on the interceptor. The Settings screen that calls them is a later step.
- The mock server's "today" for date-range checks is 2026-11-25, the same day as the fixtures. The phone clock still decides which days PullWorker asks for.

## Step 6

- A promo card is shown when it is pinned, marked DAY OFF, has a line, or is already CLOSED, AWAIT_RECON, PENDING, or SENT. An empty OPEN row stays off the list.
- A card with no local lines shows the server total and qty from the pull. Pick Date and the day header are the sum of those same card amounts.
- The business date returns to today on every unlock. Going Home and back keeps the date the user picked.
- Offline date chips say NO DATA. The peso and qty on those rows still come from this phone.
- The store sheet lists the configured store only. Choosing a different code is refused.
- Close, reopen, day off, and the Recon tab are visible but do not save. Those sheets are later steps.

## Step 7

- Add item and line edit save on this phone. Close, reopen, and day off still do not.
- + Add Promo asks for the master PIN, then pins an empty OPEN card for an active promo that is not already on that date. The mock flavor can also create a local-only promo. The live flavor cannot.
- A typed line that was not picked from the item list is saved as unknown, with the stock number as the item name. A suggestion fills stock, brand, category, and both prices only when tapped.
- Manual qty is 1–99 on the in-app pad. Unit price is entered in centavos on that same pad. Discount is 0, 10, or 20 from config.
- The 64th line on a promo-day is allowed. The next line, and the 41st open promo that does not already have a line, are refused. Dates outside today and the previous 7 days are view-only.
- PENDING and SENT lines open view-only. CLOSED and AWAIT RECON stay closed until Reopen, which is a later step.
- Tapping + Add item arms that promo. The scanner was not read in this step.

## Step 8

- A fast external-keyboard burst with Enter, Tab, or a 120 ms pause is one barcode. Slow typing is not a scan. The same code within 400 ms is ignored. The same code after that is a new line, qty 1. Leading zeros stay.
- On Daily Sales, a scan opens Add item for the armed promo and fills the barcode only. With no armed promo the code is held 10 seconds. A second scan while a barcode is already in the sheet asks "Save current item first?".
- Lock, the master PIN, and the line editor swallow a scan. Home and the other sheets show "Scan ignored on this screen".
- The top-bar dot turns green when an external keyboard is connected. The first accepted scan remembers that device.

## Step 9

- Close needs at least one line and sets CLOSED. Day off needs zero lines and sets a balanced AWAIT RECON at ₱0.00. Reopen from either returns the promo to OPEN and clears the close, day off, and recon amounts.
- + Add item or a line on a closed promo asks before reopening. Recon and Submit are still later steps.
- A sent or pending promo cannot be closed, reopened, or marked day off on the phone.

## Step 10

- Recon lists every promo on the date that is not SENT. Cash and card are saved with Save, which moves a closed promo to AWAIT RECON even when they do not match yet. Submit stays off until every included promo is balanced, a cashier is chosen, and a live device has a token.
- Confirm & send writes the exact batch JSON and its SHA-256 into the outbox and marks those promos PENDING. The POST itself is the next step. The gross-amount box does not block submit.

## Step 11

- The push sends the stored JSON and the same idempotency key. A retry never rebuilds the body. The wait is 30 seconds, doubled each time, capped at 60 minutes, with a 20 percent swing. A Retry-After header is used as given.
- 201 and a duplicate 409 mark the batch accepted and the promos SENT. A locked 409 needs attention and follows the day status. 400, 403, 404, and 422 need attention and leave the promos PENDING until Fix. 401 stops and asks for the device to be registered again.
- Fix deletes that outbox row. A line error returns the promo to OPEN. Any other error returns it to AWAIT RECON. The next submit gets a new key.
- The push is not expedited. A 15-minute connected check and a network callback also run it. Sync status is opened from Home with no PIN.

## Step 12

- The daily PDF is built from the same promo rows as the batch. Line money is recomputed, so the PDF totals match the batch totals. A day off prints as DAY OFF at ₱0.00 and its lines are left out. PRICE is the unit price, with the discount percent under it when it is not zero.
- The file is `files/reports/DSR_<STORE>_<date>.pdf` and is replaced when generated again. The preview draws that file. Print is shown only when a print service is installed, and it asks for the master PIN. There is no share or email action.

## Step 13

- History shows this week and the seven weeks before it. Online, the totals card says Dashboard and uses the history response for that week key. Offline, or when the response is for a different week, the card says On this phone.
- The phone card is the sum of the day rows. A day with local lines uses those lines. A day with no lines uses the saved server total, so a sent promo that was never entered on this phone still shows its amount. Cash and card are the recon amounts. Clear week looks at the phone promo statuses even when the card came from the dashboard.
- Request clear does not delete anything. An offline request stays queued and the pull sends it later. Local lines and promo days are removed only after the server says APPROVED. The day detail is a sheet so Back returns to the week list.

## Step 14

- Settings opens from Home after the master PIN and returns Home after two minutes with no touch. The token is stored encrypted and the screen shows only the last two characters. Register, rotate, and paste never write the token into the audit log.
- A live or mock base URL must start with `https://`. The client already refuses anything else. Register stores the returned store code and starts a pull. Paste only stores the token.
- Maintenance is a five-minute window. It stops lock task if one is already running, and Bluetooth or Wi-Fi settings open only during that window. It does not call `startLockTask` or fill `applyPolicies()`; that stays step 15. Remove device owner is shown only on a debug or testOnly install.
- Mock builds show the About switches for offline, 500, 401, a 3 second delay, and reset. The live build has no switches. There are no email or Wi-Fi password fields.

## Step 15

- `applyPolicies()` runs only when this app is device owner. `DISALLOW_FACTORY_RESET` is left off so a production device can still be cleared by a factory reset.
- `startLockTask()` runs on resume when maintenance is off, lock task is off, and the keyguard is not showing. Without device owner that call is Android screen pinning, and Settings shows the red pinning banner.
- Maintenance allow-lists `com.android.settings`, stops lock task, and starts it again when the five minutes end. A debug or testOnly install can remove device owner. A release install cannot, and the setup doc says to factory reset.

## API Step A1 (Joy DSR, Dec 18)

- `KioskApi` and the old `/api/kiosk/v1` device-token / config / items / sales-batches surface are gone. `DsrApi` has the five Joy endpoints only. Option A: the 4-digit PIN lock stays; API login is silent in the background.
- Live credentials (`DSR_BASE_URL`, `DSR_USERNAME`, `DSR_PASSWORD`) come from `local.properties` into `BuildConfig`. Mock flavor needs none. The access token and login time sit in EncryptedSharedPreferences. On HTTP 401 the client logs in once and retries the failed call once. Credentials and tokens are never logged.
- `manual_price` serializes from `BigDecimal` as a JSON number with scale 2. Joy errors parse `{ statusCode, timestamp, path, message }` and also tolerate `error` or a string-array `message`.
- Settings › API keeps an https base URL and **Test login**. Register / rotate / paste token are removed. Pull is local bootstrap only; promo sync is A2; outbox POST waits for A4 validate-sales.

## API Step A2 (promo-list sync, Dec 18)

- `PromoRepository.syncPromos` calls `GET promo-list`, upserts Room promos sorted HEAD then MEMBER then name, and never drops a promo that already has sales lines. Offline uses the Room cache. Manual add/edit/delete remains in Settings (max 8 active, unique code ≤ 20).
- Quiet sync runs when the store code is saved and when the network comes back if promos were not synced today. Settings shows **Sync promos from server** with last sync time and count. Cashier chips/list and server config-pull seeding are removed from the UI path.

## API Step A3 (V2 line, date, close, recon, Dec 18)

- Line entry is barcode (max 20), price, discount chips, and qty fixed at 1. Close promo requires a manual total on the numpad that matches system net in centavos; that value is stored as `manual_total_c` on close only.
- Sales date is persisted in `setting` (`sales_date`, `sales_date_day`), survives lock/unlock, and rolls to today after Manila midnight. Pick Date lists ~two months back and accepts typed `YYYY-MM-DD`.
- Recon is cash-only for CLOSED promos with lines; match is typed cash equals promo total (centavos). UI copy has no Card field and no Cash + Card rule. Save recon keeps status CLOSED. Submit accepts balanced CLOSED (and legacy balanced AWAIT_RECON day-off). Editing a CLOSED promo silently reopens via `PromoActions.reopen` without a Reopen button. Promo card lines show barcode, price, discount, qty, and line total (no stock number).

## API Step A4 (validate-sales day batch, Dec 18)

- `DayBatchBuilder` sends one `POST validate-sales` body per store+date: `{ sales_date, store_code, items[] }` with lines only (`promo_code`, `barcode_no`, `manual_price`, `qty: 1`, `disc_pct`). Canonical JSON + SHA-256 are stored on the outbox row; retries reuse the same string and `Idempotency-Key`.
- Recon **Submit day to dashboard** runs when the date is editable (today through two months back, Manila), there is at least one line, every promo with lines is CLOSED and cash-matched, and `business_day.kiosk_submit_status` is empty or `REJECTED`. Master PIN → review sheet → one transaction sets day `PENDING`, promos `PENDING`, and queues the outbox. A second confirm while `QUEUED`/`SENDING` is rejected.
- `OutboxSync` posts the stored JSON. `201` → day `SUBMITTED` and locked promos; `409` already submitted → `SUBMITTED_ELSEWHERE`; `409` finalized / `400` old DSR → locked with portal message; `400` validation → day `REJECTED`, outbox `NEEDS_ATTENTION`, new key on resubmit; `429`/`5xx`/offline → retry with same key/body; `401` → `AUTH_REQUIRED` banner copy about API settings.
- Sync status rows show store+date, outbox state, attempts, next retry, last HTTP, and last message. Room DB version 2 adds `kiosk_submit_status` and `submit_error` on `business_day` via `Migration(1, 2)` (ALTER TABLE only; no destructive wipe). `PinSeed.ensureDefaults` re-writes default PIN hashes on startup if they are missing (repairs installs emptied by the earlier destructive fallback).

## API Step A5 (History, PDF, cleanup, Dec 18)

- History day rows show a V2 kiosk badge (`SENT` / `PARTIAL` / `IN PROGRESS` / `REJECTED`) from `kiosk_submit_status` and promo lines. Joy portal chips come from `GET day-statuses` for the visible week (`AWAITING PORTAL DATA`, `FOR MATCHING`, `MATCHED`, `FORCED MATCHED`) and are hidden when offline or when that date is not returned.
- Monday shows a “clear last week?” reminder. Clear Week is local after master PIN + reason; it archives only when every day with lines is `SUBMITTED` or `SUBMITTED_ELSEWHERE`. No dashboard clear-request API.
- Daily PDF columns are PROMO, BARCODE, PRICE, DISC %, QTY, LINE TOTAL grouped by promo. Footer shows manual total and cash marked **on phone only**. Brand tables, category, stock no., customer fields, and cashier are gone from the PDF.
- Dead UI paths for cashier chips, DAY OFF actions, pairing/token helpers, and Card totals copy are removed or hidden. Room tables for cashier/clear_request may remain for schema stability. No email/SMTP code.
