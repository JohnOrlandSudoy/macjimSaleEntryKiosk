# CURSOR BUILD SPEC — Daily Sales Kiosk V3 (Java Android)

> **You are the coding agent.** Build the complete Android app described here, end to end, in the order of §25. Follow every rule literally. When something is not specified, choose the simplest option that does not break a rule below, and write the decision into `docs/DECISIONS.md`. Do **not** invent new business rules.
>
> Companion document for the server side: `Sales_Kiosk_V3_Plan_and_API_Spec.pdf` (same folder). The JSON in §13 of this file **must match that PDF exactly**.
>
> Owner: John Orland Ureta Sudoy — OrlanDev (orlandev.com · johnorland@orlandev.com). Client: McJim Leather Inc. (Ma'am Helen); server developer: Joy.

---

## 0. Hard rules (never break)

1. **Java** only (no Kotlin source files). Android app, **phone** form factor: Samsung Galaxy A07 (6.7", ~720×1600, Android 15 / One UI 7 out of the box, Android 14 also supported).
2. **Kiosk**: app stays in front using Android **lock task** (device owner) with **screen pinning** fallback. No escape to home, browser, or email during a sale.
3. **Scanner**: Eyoyo in **Bluetooth HID** (keyboard) mode first. USB OTG is optional and works the same way (it is also HID). **One scan = one line with qty 1.** Never auto-increment, never merge scanned lines.
4. **No email, no SMTP, no CSV mail, no inbox, no `mailto:` intents, no JavaMail dependency.** Not in code, not in settings, not in strings.
5. **No iPhone / iOS / cross-platform** work.
6. **No 30-minute deep sleep.** Keep awake while charging, dim after idle, re-lock with system PIN.
7. Business rules from the ESP32 firmware stay: system PIN (default **1234**, 4 digits), master PIN (default **9999**), wrong PIN clears and stays locked, limits **8 promos / 64 lines per promo per date / 40 open entries**, date = **today + previous 7 days** with weekday label, closed entry editable until SENT, lock **per promo per date** after SENT, **always 2 decimals**.
8. Money = `BigDecimal` with scale 2, `RoundingMode.HALF_UP`; stored in Room as `long` centavos; sent in JSON as **strings** (`"1999.75"`). Never `float`/`double` for money.
9. Business dates are computed in **`Asia/Manila`** (`ZoneId.of("Asia/Manila")`) regardless of phone timezone.
10. Photo imports (V3.1/V3.2) **always** stop on an editable confirm table. Never save straight from the model.
11. The PDF and the API payload are produced from **the same saved Room rows**.
12. **Four entry methods, one row shape.** Manual, Eyoyo scan, DSR photo (V3.1) and handwritten photo (V3.2) all create the same `SaleLineEntity`: promo, brand, category (config or handwritten text), qty, unit price (2 decimals), line total, barcode, stock number (**separate field from barcode**), customer status Old/New, customer profile text (e.g. `M/45/self/seaman/fil`), optional discount. Nothing is posted until the user confirms the review table.
13. **A scan fills only the Barcode field** with qty 1 (same as the GM65 on the ESP32). The user then enters price and the other fields. Item-master data may only be offered as a tap-to-fill suggestion, never applied by the scan itself.
14. **No sales screen is reachable before unlock.** The cashier is a separate person from the promo (e.g. cashier April Palanca, promo Aileen). One report can contain several brands (e.g. MCJIM and MONTEGANI).

---

## 1. Project setup

| Item | Value |
|---|---|
| IDE | Android Studio (latest stable) |
| Language | Java 17 (`sourceCompatibility`/`targetCompatibility` = `JavaVersion.VERSION_17`) |
| Build | Gradle with Kotlin DSL **build scripts allowed** (`*.gradle.kts`); all app code is Java. Version catalog `gradle/libs.versions.toml`. AGP 8.7+ |
| Package / applicationId | `com.macjim.saleskiosk` (McJim Leather Inc. — use this for both `namespace` and `applicationId`; was the `com.orlandev.salekiosk` placeholder) |
| minSdk | **29** (Android 10) — safe for lock-task features and PdfDocument; the A07 runs 14/15 |
| targetSdk / compileSdk | **35** |
| Orientation | Portrait locked (`android:screenOrientation="portrait"`) |
| Build types | `debug`, `release` (R8 on, keep Room/Retrofit/Gson models) |
| Product flavors | `mock` (fake API inside the app, §21) and `live` (real HTTPS API). `flavorDimensions "api"` |
| Version | `versionName "3.0.0"`, `versionCode 30000` (V3.1 = 30100, V3.2 = 30200) |

**Dependencies** (pin versions in the catalog):

- `androidx.appcompat:appcompat`, `com.google.android.material:material` (1.12+: `BottomSheetDialogFragment`, `MaterialButton`, `Chip`, `TabLayout`, `TextInputLayout`)
- `androidx.constraintlayout`, `androidx.recyclerview`, `androidx.fragment`
- `androidx.lifecycle:lifecycle-viewmodel` + `lifecycle-livedata`
- `androidx.room:room-runtime` + `annotationProcessor room-compiler`
- `androidx.work:work-runtime`
- `com.squareup.retrofit2:retrofit` + `converter-gson`, `com.squareup.okhttp3:okhttp` + `logging-interceptor` (debug only)
- `androidx.security:security-crypto` (EncryptedSharedPreferences for the device token)
- `androidx.navigation:navigation-fragment` + `navigation-ui`
- V3.1/V3.2 only: `androidx.camera:camera-*`, `com.google.mlkit:barcode-scanning`, `com.google.mlkit:text-recognition`
- Tests: `junit:junit:4.13.2`, `androidx.room:room-testing`, `androidx.work:work-testing`, `com.squareup.okhttp3:mockwebserver`, `androidx.test.ext:junit`, `androidx.test.espresso:espresso-core`, `org.mockito:mockito-core`

**Fonts:** Roboto. Samsung defaults may use SamsungOne — bundle `res/font/roboto_regular.ttf`, `roboto_medium.ttf`, `roboto_bold.ttf` and set `fontFamily` in the theme.

**Permissions** (manifest): `INTERNET`, `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `BLUETOOTH_CONNECT` (API 31+, runtime, only to read scanner name/status), `CAMERA` (V3.1+ only). **No** accounts, email or SMS permissions.

---

## 2. Architecture

- **MVVM**: Fragment (View) → ViewModel (`androidx.lifecycle.ViewModel`, LiveData) → Repository → Room DAO / Retrofit service.
- Single Activity: `KioskActivity` hosts a `NavHostFragment`. All modal actions are `BottomSheetDialogFragment`s (staging look).
- Background: **WorkManager** for sync (`SyncWorker` pushes the outbox, `PullWorker` pulls config/items/day status).
- Threads: shared `AppExecutors` (diskIO single thread, network pool of 3, mainThread). Room off the main thread; LiveData for observed queries.
- DI: manual `ServiceLocator` singleton created in `KioskApp extends Application`. No Hilt/Dagger.
- Clock: inject `AppClock` (`ZonedDateTime nowManila()`) so tests can fix time.

---

## 3. Package / folder structure

```
app/src/main/java/com/macjim/saleskiosk/
  KioskApp.java                       // Application, ServiceLocator init, WorkManager periodic
  ServiceLocator.java
  core/
    AppClock.java  SystemAppClock.java  AppExecutors.java
    Money.java                        // BigDecimal helpers, parse/format, centavos
    BusinessDates.java                // Asia/Manila, last 8 days, weekday labels, ISO week key
    Ids.java  Result.java
    Hashing.java                      // PBKDF2 PIN hashing, SHA-256 body hash
  data/
    db/
      AppDatabase.java  Converters.java
      entity/  StoreConfigEntity, PromoEntity, CashierEntity, BrandEntity, CategoryEntity,
               ItemEntity, BusinessDayEntity, PromoDayEntity, SaleLineEntity,
               OutboxBatchEntity, ClearRequestEntity, SettingEntity, AuditLogEntity,
               PhotoImportEntity (V3.1), PhotoImportRowEntity (V3.1/V3.2)
      dao/     ConfigDao, ItemDao, BusinessDayDao, PromoDayDao, SaleLineDao,
               OutboxDao, ClearRequestDao, SettingDao, AuditDao, PhotoImportDao
    api/
      KioskApi.java  ApiClient.java  AuthInterceptor.java  HeadersInterceptor.java
      dto/   (all request/response classes of §13)
    repo/
      ConfigRepository, ItemRepository, SalesRepository, ReconRepository,
      SubmitRepository, HistoryRepository, SettingsRepository, PinRepository
    sync/
      SyncWorker.java  PullWorker.java  SyncScheduler.java  BatchBuilder.java  DayDataLoader.java
  domain/
    PromoStatus.java   // OPEN, CLOSED, AWAIT_RECON, PENDING, SENT
    DayStatus.java     // OVERDUE, AWAITING_PORTAL_DATA, FOR_MATCHING, MATCHED, FORCED_MATCHED, NO_DATA
    StatusMachine.java  LineCalculator.java  ReconValidator.java  Limits.java
  kiosk/
    KioskDeviceAdminReceiver.java  KioskManager.java  IdleController.java
    PowerReceiver.java  BootReceiver.java
  scanner/
    ScanRouter.java  ScannerDeviceTracker.java  ScanListener.java
  pdf/
    DailyReportPdf.java  PdfLayout.java  PdfRowMapper.java
  ui/
    KioskActivity.java
    common/   BadgeView, InitialsAvatarView, NumPadView, MoneyText, BaseSheet, ConfirmSheet
    lock/     LockFragment, LockViewModel
    pin/      MasterPinSheet, PinViewModel
    home/     HomeFragment
    dsr/      DsrFragment, DsrViewModel, StoreSheet, DatePickSheet, PromoListAdapter,
              PromoCardViewHolder, LineAdapter, AddItemSheet, AddItemViewModel,
              LineEditSheet, ClosePromoSheet, DayOffSheet
    recon/    ReconFragment, ReconViewModel, ReconPromoSheet, SubmitReviewSheet
    report/   ReportFragment
    history/  HistoryFragment, HistoryViewModel, WeekDetailFragment, ClearWeekSheet
    settings/ SettingsFragment, SettingsViewModel, ApiSettingsSheet, RegisterDeviceSheet,
              PromoEditSheet, CashierEditSheet, ChangePinSheet, ScannerStatusSheet,
              SyncStatusFragment, MaintenanceSheet
    photo/    (V3.1/V3.2) DsrPhotoFragment, StickerCountConfirmFragment, HandwrittenConfirmFragment
app/src/main/res/   layout/, values/colors.xml, dimens.xml, themes.xml, strings.xml, font/,
                    xml/device_admin.xml, xml/network_security_config.xml
app/src/mock/java/com/macjim/saleskiosk/data/api/MockApiInterceptor.java
app/src/mock/assets/mock/   config.json, items_page1.json, items_page2.json, days.json, history.json
app/src/test/java/...        (unit tests §22)
app/src/androidTest/java/... (Room + Espresso tests)
docs/DECISIONS.md  docs/DEVICE_SETUP.md  docs/ACCEPTANCE.md
tools/fake_server/fake_server.py   // optional standalone fake server (§21)
```

---

## 4. Design tokens (match Joy's staging dashboard)

All hex values are **approximations sampled from the staging screen recording** (staging.dashboard.mcjimleather.com). Put them in `colors.xml` under these names so they can be corrected in one place when Joy sends the real values.

| Token | Hex (approx.) | Use |
|---|---|---|
| `bg` | `#FFFFFF` | Screen background |
| `surface_alt` | `#F7F9FC` | Card/strip backgrounds |
| `border` | `#E5E5E5` | 1dp card/input borders |
| `text_primary` | `#1F2328` | Body text |
| `text_secondary` | `#6B7280` | Labels, helper text |
| `primary_blue` | `#1A56DB` | Primary buttons (Filter Store, + Add Promo, + Add item, Refresh, Submit), avatar circle |
| `primary_blue_light` | `#EEF3FE` | Light blue fill; FORCED MATCHED fill `#DBEAFE` |
| `green` | `#0E7A36` | Active tab, MATCHED outline, SENT badge, balanced totals |
| `green_light` | `#DCFCE7` | FOR MATCHING solid fill |
| `red` | `#C62828` | Errors, OVERDUE outline, discrepancy, close X |
| `red_light` | `#FDECEA` | Error background |
| `orange` | `#F26C00` | Brand accent, AWAITING PORTAL DATA, AWAIT RECON badge |
| `orange_light` | `#FFF1E5` | Orange badge fill |
| `yellow` / `yellow_light` | `#E0B000` / `#FFF8DB` | PENDING badge |
| `black` | `#111111` | **Done / confirm** buttons (black filled, white text) |
| `purple` / `purple_light` | `#5E35B1` / `#EDE7F6` | DAY OFF badge |

Typography (Roboto): `title` 20sp bold; `section` 16sp medium; `body` 15sp; `label` 13sp medium; `badge` 11sp bold caps; `money_big` 24sp bold; `keypad` 28sp medium.
Dimensions: min touch target **56dp**, keypad keys **72dp**, card radius 8dp, sheet top radius 12dp, badge radius 20dp, screen padding 16dp, list spacing 8dp.

Theme: `Theme.MaterialComponents.Light.NoActionBar`, `colorPrimary = primary_blue`, `colorSecondary = orange`. Bottom sheets: rounded top corners, drag handle, open `STATE_EXPANDED`, `skipCollapsed=true`. Sheets that edit data are **not cancellable by outside tap** (only Cancel / X / Done).

Badge styles (`BadgeView`, rounded outlined pill):

| Status | Text | Outline / text | Fill |
|---|---|---|---|
| OPEN | `OPEN` | primary_blue | primary_blue_light |
| CLOSED | `CLOSED` | `#999999` / `#333333` | `#F2F2F2` |
| AWAIT_RECON | `AWAIT RECON` | orange / `#B45309` | orange_light |
| PENDING | `PENDING` | yellow / `#8A6D00` | yellow_light |
| SENT | `SENT` | green | `#E6F6EC` |
| DAY OFF (flag) | `DAY OFF` | purple | purple_light |
| Role | `HEAD` / `MEMBER` / `RELIEVER` | primary_blue | white |

Date legend (DatePickSheet), copied from staging:
- `OVERDUE` → red **outline**, legend "SALES REPORT IS OVERDUE"
- `AWAITING_PORTAL_DATA` → orange, "AWAITING PORTAL DATA"
- `MATCHED` → green **outline**, "MATCHED"
- `FOR_MATCHING` → **solid light green**, "FOR MATCHING"
- `FORCED_MATCHED` → light blue fill, "FORCED MATCHED"
- `NO_DATA` / offline → white with grey border

---

## 5. Screens, sheets, labels, buttons, validations

Global: every screen has a top bar with breadcrumb text (staging style, e.g. `Modules / Daily Sales Report`), store code chip on the right, a scanner dot (green = Eyoyo connected, grey = not) and an offline indicator. No overflow menus. Back is intercepted: on Lock it does nothing; elsewhere it goes up to Home; it never leaves the app.

### 5.1 LockFragment — "SYSTEM LOCKED"
- Orange brand bar with "McJim Leather" (logo slot), title **SYSTEM LOCKED**, subtitle **LOG IN TO MCJIM LEATHER INC**, 4 PIN dots, `NumPadView` (1–9, `CLEAR`, 0, `⌫`). No soft keyboard.
- Auto-submits on the 4th digit. Correct system PIN → Home. Wrong → dots shake, red "Wrong PIN", digits cleared, stays locked. No attempt limit (business rule); each failure goes to `AuditLog`.
- Shows clock (Asia/Manila) and battery % with charging icon (firmware showed battery level).
- Navigation guard: `KioskActivity` holds an `unlocked` flag (false at start, after idle re-lock and after process restart). Every destination except Lock checks it in `onResume`; if false → navigate to Lock. Deep links / recents can never open a sales screen while locked.
- Default PINs 1234 / 9999 stay in force until replaced by server config (`pin_policy.mode=SERVER`) or by Settings › Security.
- If Room cannot open: red banner "Storage error — contact OrlanDev"; the lock still works.
- Scanner input on this screen is swallowed (never typed into the PIN).

### 5.2 HomeFragment
Big stacked **outlined** buttons (full width, 72dp, blue outline, icon left):
1. `Daily Sales Report` → DsrFragment
2. `Recon & Submit` → ReconFragment
3. `Daily Report PDF` → ReportFragment
4. `History` → HistoryFragment
5. `Sync status` → SyncStatusFragment (read-only, no PIN)
6. `Settings` → MasterPinSheet → SettingsFragment
7. `Lock` (red text button) → LockFragment

Footer: "Last sync: <time> · Waiting: N batch(es)" (orange if N>0, red if any batch NEEDS_ATTENTION).

### 5.3 DsrFragment — "Modules / Daily Sales Report"
Header card:
- Row 1: blue `Filter Store` (opens StoreSheet), store code (bold), store name small.
- Row 2: selected date `Wed, Nov 25 2026` + calendar icon (opens DatePickSheet) and day status chip.
- Row 3: day total `₱9,948.10` (money_big) and `Qty 2`; blue `Refresh` (pull config/items/day status); red `X` (back to Home).
- `Cashier: <name>` dropdown chip — the cashier is a **different person from the promos** (e.g. cashier April Palanca, promo Aileen). Required before Submit; saved per date in BusinessDay; printed on the PDF header.
- Business date defaults to **today** (Manila) on every unlock; can move back up to 7 days via DatePickSheet.

Tabs (`TabLayout`; active tab text + indicator **green**): `Input Sale` | `Promo` | `Recon`.
- `Input Sale` (default): promodiser list (§5.6).
- `Promo`: compact summary per promo: status badge, qty, net, closed time, DAY OFF; row buttons `Close`, `Reopen`, `Day off`.
- `Recon`: opens ReconFragment for this date.

Under the tabs, muted helper line (as in staging): "Sales may come from different apps: Dashboard · OCR · Barcode" with "Barcode" highlighted.

### 5.4 StoreSheet — "Search store code"
Search field `Search store code`, list from config (normally one store). Black `Done`. Choosing another store than the registered one is blocked ("This device is registered to <CODE>"). Purpose: same feel as staging.

### 5.5 DatePickSheet — "Pick Date — <STORE_CODE>"
- 8 large rows (small screen, not a month grid): today first, then previous 7 days. Each row: `Wed · Nov 25, 2026`, day status chip coloured per §4, kiosk summary `₱amount · qty`, promo status counts (e.g. `3 SENT · 1 OPEN`).
- Legend block with the five staging states. Black `Done` applies the selection.
- Older dates are not selectable here (History only). Offline: chips `NO DATA`; kiosk summary still from Room.

### 5.6 Promodiser list (Input Sale tab)
Top: date header + day status badge + `NET AMOUNT ₱9,948.10 · Qty 2`.
Blue `+ Add Promo` button (staging) → MasterPinSheet → PromoEditSheet: pick an active config promo not yet shown on this date (a promo appears on the date list automatically once it has a line or a DAY OFF; `+ Add Promo` just pins an empty card for the day). New promos are created in the dashboard, not on the phone (except mock flavor).
One card per promo (config `sort_order`); up to **8** active promos on screen (if config has more, list scrolls and a red notice shows "More than 8 promos configured"):
- `InitialsAvatarView` blue circle (initials of display_name, e.g. `LS`), display name `L.SABUS`, role badge, `Code P-014`, status badge (§7), net total + qty right-aligned.
- Body: lines (stock no. bold, item name, `₱price`, `Qty 1`, `Disc 10%`, line total) or muted `No items submitted yet.`
- Buttons: blue `+ Add item`; `Close` (OPEN with ≥1 line); `Day off` (OPEN with 0 lines). For CLOSED / AWAIT_RECON, `+ Add item` asks "Reopen this promo to add items?" → `Reopen`.
- Tap a line → LineEditSheet (view-only when PENDING/SENT).
- SENT cards: green left border, lock icon, buttons hidden. PENDING cards: yellow left border, buttons hidden.
- Tapping `+ Add item` also makes that promo the **armed promo** for scans.

### 5.7 AddItemSheet — "Add item — <DISPLAY_NAME>"
Opened by `+ Add item`, **or by a scan** while the DSR screen is visible and a promo is armed. If no promo is armed, a scan shows "Tap + Add item on a promo first" and the code is held for 10 s, applied when the user taps a promo's `+ Add item`.

Fields (top → bottom):
1. `Barcode` — the **barcode field; keeps focus** (§9). A scan writes the code here and **nothing else** (qty becomes 1, `entry_method=SCAN`). In manual entry the user types it with the soft keyboard (`entry_method=MANUAL`).
2. Suggestion strip (optional helper, staging feel): if the barcode, or 2+ characters typed in `Search item name or barcode`, match the local item master, show up to 20 rows: stock no./code (bold), name, `₱system price`. Tapping a row fills Stock No., Brand, Category, System Price and Unit Price — **only on tap, never automatically by the scan**. No match → "No matching items." (`unknown_item=true` when saved).
3. `Stock No.` — text, **required**, separate field from barcode; typed by the user (or filled by tapping a suggestion; stays editable).
4. `Brand` dropdown (config brands, default = promo brand_code) — required.
5. `Category` dropdown: config categories (Belt / Wallet / Bag / Purse/Others) **plus `Other (type)`** which reveals a text field for a handwritten/free category → saved as `category_code=null`, `category_name=<text>`. Required.
6. `System Price` (read-only reference; `—` if no item chosen).
7. `Unit Price` (staging label "Manual Price"; NumPadView; **required, > 0**, 2 decimals; prefilled only when a suggestion was tapped).
8. `Qty` — `1`. **Read-only when the line came from a scan.** Manual entry may set 1–99 (staging has a Qty field).
9. `Discount` (optional) chips `0%` `10%` `20%` (config `discount_options`), default `0%`.
10. `Line Total` (staging "Final Amount", live): `unit_price × qty − round(unit_price × qty × pct / 100, 2)`.
11. `Customer Status` — two big toggles `Old` / `New` — **required, no default**.
12. `Customer Info (Optional)` — the **customer profile**, multi-line, max 500 chars, hint `e.g. M/45/self/seaman/fil`.

Bottom bar: `1 item(s), Qty 1` left; `Cancel` and black `Done` right.
Done validation: barcode not empty, stock no., brand, category (code or text), unit price > 0, customer status, < 64 lines for this promo/date, promo not PENDING/SENT, date editable, open-entry limit (§7). Errors inline in red. On success: insert `SaleLineEntity`, close sheet, snackbar "Added to L.SABUS", promo stays armed.

Barcode not in the local item master: if online, `/items/lookup` may add a suggestion; otherwise the user simply types the fields (orange hint "Item not in list — enter details") and the line is saved with `unknown_item=true`, `item_id=null`, `item_name = stock no.`.

### 5.8 LineEditSheet — "Edit item — <NAME>"
Same fields (barcode read-only for scanned lines; qty read-only for scanned lines). Buttons: red `Delete line` (confirm), `Cancel`, black `Done`. Lines of CLOSED/AWAIT_RECON promos need `Reopen` first.

### 5.9 ClosePromoSheet — "Close <NAME> for <date>?"
Shows lines, qty, net. Black `Close promo` → `closed=true`, `closed_at`, status CLOSED.

### 5.10 DayOffSheet — "Mark <NAME> as DAY OFF?"
Only with 0 lines. Black `Mark day off` → `day_off=true`, `closed=true`, recon 0.00/0.00/0.00 (balanced), status AWAIT_RECON (ready to submit). Undo with `Reopen`.

### 5.11 ReconFragment — "Modules / Recon & Submit"
For the selected date. Rows = promos not yet SENT, with badges. Per row: `Total ₱` (system, read-only), `Cash ₱`, `Card ₱`, green check when balanced, red `Cash + Card must equal Total (diff ₱d)` when not, `Include` checkbox (default on for balanced AWAIT_RECON promos).
- Tap row → **ReconPromoSheet** "Reconcile — <NAME>": Total (read-only), Cash, Card (NumPadView), `Cash = Total` shortcut, live difference, black `Save`. Only for CLOSED/AWAIT_RECON promos (OPEN rows say "Close this promo first"). Save → AWAIT_RECON.
- **GROSS AMOUNT box** (staging): `PROMO AMOUNT ₱ / Qty` (all kiosk lines of the date, incl. SENT) vs `PORTAL AMOUNT ₱ / Qty` (from day status; `—` when null/offline). Border **red** when both known and different, green when equal, grey when portal unknown. **Information only — does not gate Submit** (open question 4).
- Footer `TOTAL SALES SUMMARY  Total ₱ · Cash ₱ · Card ₱` for the date.
- **`Submit to dashboard`** (blue, full width) **disabled** unless: ≥1 included promo, every included promo AWAIT_RECON and balanced, cashier selected, device registered (live flavor). Helper text when disabled, e.g. "Close and reconcile at least one promo. Cash + Card must equal Total."
- Tap → **MasterPinSheet** → **SubmitReviewSheet**.

### 5.12 MasterPinSheet — "Enter master PIN"
Same keypad. Wrong → clears, red "Wrong master PIN", stays open. `Cancel`. Required for: Submit, Settings, + Add Promo, Clear week, Maintenance.

### 5.13 SubmitReviewSheet — "Review pending batch"
Store, date + weekday, cashier, included promos (qty / net / cash / card / DAY OFF), line count, batch totals, orange warnings (unknown items). `Cancel`, black `Confirm & send`.
On confirm, in one Room transaction: build batch (§12), insert `OutboxBatchEntity` (new UUID idempotency key, exact payload JSON, SHA-256), set included promos **PENDING**; then enqueue expedited `SyncWorker`. Message: "Saved on phone. Sending…" or, offline, "Saved on phone. Will send when signal returns." Batches are never dropped.

### 5.14 ReportFragment — "Daily Sales & Transaction Log"
Date selector (same 8 days). `Generate PDF` → `files/reports/DSR_<STORE>_<YYYY-MM-DD>.pdf` (§17), in-app preview with `PdfRenderer`. Status "Generated from N lines at 20:10". No share/email intents. Optional master-PIN `Print` via `PrintManager` only if a print service exists (hide otherwise).

### 5.15 HistoryFragment — "History"
Week chips (this week + earlier). Week totals card (qty, net, cash, card) — from `/history` when online ("Dashboard"), else Room ("on this phone"). Day rows: weekday + date, day status chip, totals, promo badges → read-only day detail. Red `Clear week` → MasterPinSheet → ClearWeekSheet (§16).

### 5.16 SettingsFragment (master PIN each entry; auto-exit to Home after 2 min idle)
1. **Store**: store name, code, location (from config; editable only in mock flavor / before registration).
2. **Cashiers**: list (name, active); config wins on next pull unless `local_only`.
3. **Employees / promos**: display name, code, role, active, order; up to 8 active shown.
4. **API**: `API base URL` (live flavor must be `https://`), `Device token` masked (`••••q9`), `Register device` (pairing code), `Rotate token`, `Paste token` (Joy's test token), `Test connection` (GET /health → server time + latency).
5. **Security**: `Change system PIN`, `Change master PIN` (old → new 4 digits → confirm; system ≠ master). Hidden when `pin_policy.mode=SERVER` ("Managed by dashboard").
6. **Scanner**: "Eyoyo connected" / "Not connected", device name, last scan time, `Test scan` field (raw code + timing).
7. **Sync**: last successful POST, waiting batches, needs-attention count, last error, `Sync now`.
8. **Kiosk / Maintenance**: device owner yes/no, lock task on/off, `Exit kiosk for maintenance` (5 min), `Open Bluetooth settings` / `Open Wi-Fi settings` (maintenance only), `Remove device owner` (debug/`testOnly` only; see §10), idle timings (dim after s, lock after s).
9. **About**: app version, device_id, config_version, item count, DB size.

Removed from firmware and **must not exist**: sender email, recipient email, SMTP app password, Wi-Fi SSID/password fields.

### 5.17 SyncStatusFragment
Outbox list: date, promos, state (QUEUED / SENDING / ACCEPTED / NEEDS_ATTENTION), attempts, next retry, last error, batch_id. `Sync now`. NEEDS_ATTENTION rows show the server's 422 details and a `Fix` button → confirm → delete that outbox row and return its promos to AWAIT_RECON (or OPEN for line errors). The next submit uses a **new** key.

---

## 6. Data model (Room, `salekiosk.db`, version 1)

Money columns are `long` **centavos** (suffix `_c`). Timestamps `long` epoch ms (serialize as `+08:00` ISO). Dates `String` `YYYY-MM-DD` (Manila).

- **StoreConfigEntity** (`store_config`, single row id=1): `store_code`, `store_name`, `store_location`, `business_timezone`, `config_version`, `discount_options` (CSV "0,10,20"), `max_promos`, `max_lines_per_promo_day`, `max_open_entries`, `editable_past_days`, `pin_mode` (LOCAL/SERVER), `etag?`, `updated_at`.
- **PromoEntity** (`promo`, PK `promo_code`): `display_name`, `full_name`, `role` (HEAD/MEMBER/RELIEVER), `brand_code?`, `active`, `sort_order`, `local_only`.
- **CashierEntity** (`cashier`, PK `cashier_id`): `name`, `active`, `local_only`.
- **BrandEntity** (`brand`, PK `brand_code`): `name`. **CategoryEntity** (`category`, PK `category_code`): `name`, `sort_order`.
- **ItemEntity** (`item`, PK `item_id`): `barcode` (index), `stock_no` (index), `name`, `name_lc` (index), `brand_code`, `category_code`, `system_price_c`, `active`, `updated_at`.
- **BusinessDayEntity** (`business_day`, PK `business_date`): `week_key`, `cashier_id?`, `server_day_status?`, `portal_amount_c?`, `portal_qty?`, `server_kiosk_amount_c?`, `server_kiosk_qty?`, `batch_id?`, `status_fetched_at?`, `archived`.
- **PromoDayEntity** (`promo_day`, PK (`business_date`,`promo_code`)): `status`, `closed`, `closed_at?`, `day_off`, `manual_total_c?` (kept from firmware, optional), `recon_cash_c?`, `recon_card_c?`, `recon_saved_at?`, `locked`, `batch_id?`, `outbox_id?`, `sent_at?`, `server_total_c?`, `server_qty?`, `pinned` (added via + Add Promo), `updated_at`.
- **SaleLineEntity** (`sale_line`, PK `line_id` UUID): `business_date` (index), `promo_code` (index), `seq`, `item_id?`, `barcode`, `stock_no`, `item_name`, `brand_code`, `category_code?` (null = handwritten/other), `category_name`, `qty`, `system_price_c?`, `unit_price_c`, `discount_pct`, `discount_amount_c`, `line_total_c`, `customer_status` (OLD/NEW), `customer_profile` ("" allowed), `entry_method` (SCAN/MANUAL/DSR_PHOTO/HANDWRITTEN_PHOTO), `source` (barcode_kiosk/ocr), `unknown_item`, `photo_import_id?`, `created_at`, `updated_at`. Delete = hard delete while OPEN.
- **OutboxBatchEntity** (`outbox_batch`, PK `idempotency_key`): `business_date`, `promo_codes` (CSV), `payload_json`, `body_sha256`, `state` (QUEUED/SENDING/ACCEPTED/NEEDS_ATTENTION), `attempts`, `next_attempt_at`, `last_http?`, `last_error?`, `response_json?`, `batch_id?`, `created_at`, `accepted_at?`.
- **ClearRequestEntity** (`clear_request`, PK `idempotency_key`): `week_key`, `request_id?`, `status` (QUEUED/PENDING_APPROVAL/APPROVED/REJECTED/FAILED), `reason`, `created_at`, `updated_at`.
- **SettingEntity** (`setting`, PK `key`): `api_base_url`, `device_id`, `system_pin_hash`, `system_pin_salt`, `master_pin_hash`, `master_pin_salt`, `pin_iterations`, `items_updated_since`, `last_success_post_at`, `last_pull_at`, `dim_after_sec` (60), `lock_after_sec` (300), `armed_promo`, `scanner_descriptor`, `auth_required`. **Device token is NOT here** — it is in EncryptedSharedPreferences (`secure_prefs`, key `device_token`).
- **AuditLogEntity** (`audit_log`, auto id): `at`, `type` (PIN_FAIL, PIN_OK, MASTER_OK, SUBMIT, SENT, REOPEN, DELETE_LINE, CLEAR_WEEK, KIOSK_EXIT, SERVER_TOTAL_DIFF…), `detail`.
- **PhotoImportEntity / PhotoImportRowEntity** (V3.1/V3.2): import id, date, promo, method, image path, state (REVIEW/CONFIRMED/DISCARDED); rows with proposed values, `user_edited` flags, `confidence`, chosen qty source (STICKER/HANDWRITTEN).

**DAO queries (minimum):**
- `PromoDayDao`: `observeDay(date)` → `LiveData<List<PromoDayWithTotals>>` (LEFT JOIN `SUM(line_total_c)`, `SUM(qty)`, `COUNT(*)` of lines); `get(date, code)`; `upsert`; `countOpenEntries()` (promo-days not closed, status OPEN, with ≥1 line); `setStatus`; `markSent(date, code, batchId, sentAt, serverTotal, serverQty)`; `listReadyToSubmit(date)`.
- `SaleLineDao` (`linesForDate` groups by brand_code, so one report holds several brands): `observeLines(date, code)`; `insert`; `update`; `delete(lineId)`; `countLines(date, code)`; `nextSeq(date, code)` = `COALESCE(MAX(seq),0)+1`; `linesForDate(date)` ordered by brand name, promo sort_order, seq; `linesForPromos(date, codes)`; `sumForDate(date)`; `weekTotals(weekKey)`.
- `ItemDao`: `findByBarcode(code)` exact (fallback: compare with leading zeros stripped on both sides — lookup only; the stored barcode stays the scanned string); `search(q, 20)` = `active=1 AND (barcode LIKE q||'%' OR stock_no LIKE '%'||q||'%' OR name_lc LIKE '%'||q||'%')`; `upsertAll`; `count()`.
- `OutboxDao`: `nextDue(now)` (QUEUED, `next_attempt_at ≤ now`, oldest first); `countWaiting()`; `observeAll()`; `update`; `delete`.
- `BusinessDayDao`: `get`, `upsert`, `range(from, to)`.
- Every status-changing write runs inside `@Transaction`; repositories throw `LockedException` on any write to a PENDING/SENT promo-day.

---

## 7. Status machine (per promo, per business date)

```
           Close (>=1 line)               Save recon
  OPEN ─────────────────────► CLOSED ─────────────────► AWAIT_RECON
   ▲  Day off (0 lines) ───────────────────────────────►    │ (balanced or not)
   │                                                        │ Master PIN + Confirm & send
   │◄──────────── Reopen (from CLOSED / AWAIT_RECON) ───────┤ (only if balanced)
   │                                                        ▼
   │◄── "Fix" after 422 (user confirms) ────────────── PENDING ── 201 / 409 duplicate ──► SENT (locked)
```

Rules (`StatusMachine.java`, pure Java, unit-tested):
- OPEN: add / edit / delete lines.
- Close: needs ≥1 line → CLOSED.
- Day off: needs 0 lines → AWAIT_RECON with `day_off=true`, recon 0/0/0 (balanced).
- Save recon: from CLOSED or AWAIT_RECON → AWAIT_RECON (values stored even if unbalanced; balanced = `cash + card == total`).
- Reopen: from CLOSED or AWAIT_RECON → OPEN; clears `closed`, `day_off`, recon.
- Submit: only AWAIT_RECON **and balanced** → PENDING. PENDING is read-only.
- 201 or 409 `DUPLICATE_SUBMISSION` → SENT, `locked=true`, batch_id, server totals.
- 409 `PROMO_LOCKED` → pull day status; promos the server reports locked become SENT; the others go back to AWAIT_RECON; outbox row NEEDS_ATTENTION.
- 422 → outbox NEEDS_ATTENTION; promos stay PENDING until `Fix`.
- SENT never changes locally. If the server's day status later shows `locked=false` for a promo the phone has SENT (admin unlock) → set OPEN and log.
- If the server says a promo is SENT/locked but the phone does not → set SENT (server is the record).
- **Open-entry limit:** max **40** OPEN promo-days with ≥1 line, all dates. Adding the first line to another promo-day beyond that is blocked: "Too many open entries (40). Close or submit older days first."
- **Line limit:** 64 lines per promo per date.
- **Date window:** edits only in [today − 7, today] (Manila). Older unsent days are view-only with a red "Overdue" banner; already PENDING batches still sync.

---

## 8. Money and dates

`Money.java`:
- `BigDecimal parse(String)` — digits with up to 2 decimals; rejects negatives, 3+ decimals, values > 999,999.99.
- `long toCentavos(BigDecimal)` / `BigDecimal fromCentavos(long)` (`setScale(2, HALF_UP)`).
- `String toApi(long c)` → `"4999.00"` (dot decimal, no grouping).
- `String toDisplay(long c)` → `"₱4,999.00"`; `1999.75` → `₱1,999.75` (always 2 decimals, en-PH grouping).
- `LineCalculator`: `discountAmount = round(unit × qty × pct / 100, 2, HALF_UP)`; `lineTotal = unit × qty − discountAmount`; gross = Σ unit×qty; discount_total = Σ discountAmount; net = Σ lineTotal.

`BusinessDates.java`:
- `todayManila(AppClock)`.
- `selectableDates()` → today + previous 7 days; label `EEE · MMM d, yyyy` (`Wed · Nov 25, 2026`), English.
- `weekKey(LocalDate)` → `YYYY-'W'ww` with `IsoFields.WEEK_BASED_YEAR` / `WEEK_OF_WEEK_BASED_YEAR` (Monday start), zero-padded.
- `isoOffset(long epochMs)` → `2026-11-25T20:05:00+08:00`.

---

## 9. Eyoyo scanner (Bluetooth HID) — exact rules

**Scanner setup (put in docs/DEVICE_SETUP.md):** with the programming barcodes in the Eyoyo manual set **Bluetooth HID** mode, **US keyboard** layout, **suffix = Enter (CR)**, no prefix, batch/inventory mode **off**, beep on. Pair it in Android Bluetooth settings during Maintenance. In Samsung Keyboard settings turn **"Show on-screen keyboard" while a physical keyboard is connected ON** (needed only for text fields like search and Customer Info; numbers use the in-app NumPad).

**Design rule:** every numeric input (price, cash, card, PIN, qty) is the in-app `NumPadView`, **not** an `EditText` that accepts hardware keys. So scanner digits can never fall into price.

**`ScanRouter`** — called first from `KioskActivity.dispatchKeyEvent(KeyEvent)` for every key event:

1. If `event.getDevice()` is null or `isVirtual()` → pass through (soft keyboard).
2. Candidate scanner device: external (`InputDevice.isExternal()`), has `SOURCE_KEYBOARD`. If `setting.scanner_descriptor` is set, only that descriptor counts as the scanner. The first burst that passes rule 5 saves the device descriptor.
3. Buffer: on `ACTION_DOWN` with printable char (`getUnicodeChar() != 0`) append the char + timestamp. For the known scanner device **consume the event** (`return true`) so nothing types into any view directly. Consume matching `ACTION_UP` too.
4. Terminator: `KEYCODE_ENTER` / `KEYCODE_NUMPAD_ENTER` (fallback `KEYCODE_TAB`) ends the buffer. If no terminator arrives, a 120 ms silence ends it (only if length ≥ 4).
5. Scanner vs human: valid scan when length ≥ 4, **average inter-key gap ≤ 35 ms and max gap ≤ 80 ms**. Otherwise it is human typing on an external keyboard → if a text field is focused, re-insert the chars into that field; else drop.
6. Clean: trim whitespace/control chars; **keep leading zeros** (`0000017799132` stays as is).
7. **Debounce:** the identical code within **400 ms** of the previous accepted scan is ignored (double trigger). The same code after 400 ms = a new physical item = **a new line, qty 1**.
8. Deliver `ScanListener.onScan(code)` to the current screen:
   - Lock, MasterPin, any numeric sheet → swallow + error tone.
   - DSR (no sheet open) with armed promo → open AddItemSheet with the code in the Barcode field only (qty 1).
   - AddItemSheet open and its Barcode field empty → code goes into the Barcode field only; Qty = 1 (read-only); suggestions may appear but nothing else is filled until the user taps one.
   - AddItemSheet open with a barcode already in it (unsaved line) → ask "Save current item first?" (`Save` / `Discard`), then process the new scan. Never merge, never add qty.
   - Settings › Scanner `Test scan` → show code + timings.
   - Recon / Report / History → snackbar "Scan ignored on this screen".
9. Focus: AddItemSheet requests focus on the barcode field on open and after every Done; `onWindowFocusChanged` re-requests it; `setShowSoftInputOnFocus(false)` until the user taps the field (so the keyboard does not cover the sheet on every scan).
10. **Connection detection** (`ScannerDeviceTracker`): `InputManager.registerInputDeviceListener` (added/removed/changed) + check `InputDevice.getDeviceIds()` at start; connected = an external keyboard device matching the saved descriptor (or any external keyboard before one is saved). Also listen to `BluetoothDevice.ACTION_ACL_CONNECTED/DISCONNECTED` (with `BLUETOOTH_CONNECT`). Expose `LiveData<ScannerState>`; drive the top-bar dot and Settings status.
11. USB OTG Eyoyo uses the same path (it is HID); no extra code.
12. Tones: `ToneGenerator` ack beep on accepted scan, error tone on rejected scan.

---

## 10. Kiosk / lock task

Official refs: [Lock task mode](https://developer.android.com/work/dpc/dedicated-devices/lock-task-mode), [Dedicated devices cookbook](https://developer.android.com/work/dpc/dedicated-devices/cookbook), [adb dpm](https://developer.android.com/tools/adb), [Immersive mode](https://developer.android.com/develop/ui/views/layout/immersive).

**Device owner (preferred)** — `docs/DEVICE_SETUP.md` steps:
1. Factory reset the Galaxy A07. In setup **skip Google and Samsung account sign-in** (device owner cannot be set if any account exists). Connect Wi-Fi.
2. Enable Developer options → USB debugging.
3. Install the APK (`adb install` of the `live` **debug** APK while developing, or `app-live-release.apk` on a production device).
4. `adb shell dpm set-device-owner com.macjim.saleskiosk/.kiosk.KioskDeviceAdminReceiver`
5. Open the app → Settings shows "Device owner: YES".
6. To undo **on a debug / `testOnly` build**: Settings › Maintenance › `Remove device owner` (`DevicePolicyManager.clearDeviceOwnerApp` — deprecated, and since Android 8/10 it only works when the installed APK is `testOnly`), or `adb shell dpm remove-active-admin com.macjim.saleskiosk/.kiosk.KioskDeviceAdminReceiver` (official adb; also requires `android:testOnly`). **A release/production APK is not `testOnly`:** those commands fail; clear device owner with a factory reset (or official enterprise unenrollment). You cannot just uninstall the app. Do not ship `android:testOnly="true"` on release (AGP debug installs are typically testOnly — use those in development).

`KioskDeviceAdminReceiver extends DeviceAdminReceiver`, declared with `android:permission="android.permission.BIND_DEVICE_ADMIN"`, `android:exported="true"` (required on API 31+ because the receiver has an intent-filter), meta-data `android.app.device_admin` → `res/xml/device_admin.xml` (`<device-admin><uses-policies /></device-admin>`), and an intent-filter for `android.app.action.DEVICE_ADMIN_ENABLED`. Optional callbacks: `onEnabled` / `onDisabled`, `onLockTaskModeEntering` / `onLockTaskModeExiting`.

`KioskManager.applyPolicies()` when `dpm.isDeviceOwnerApp(pkg)`:
- `dpm.setLockTaskPackages(admin, new String[]{pkg})`
- `dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)` (no home, recents, notifications or global actions)
- `dpm.setStatusBarDisabled(admin, true)`
- `dpm.setKeyguardDisabled(admin, true)` (the app's PIN screen is the lock)
- Persistent HOME: `dpm.addPersistentPreferredActivity(admin, filter{ACTION_MAIN, CATEGORY_HOME, CATEGORY_DEFAULT}, new ComponentName(ctx, KioskActivity.class))`
- `dpm.setGlobalSetting(admin, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, String.valueOf(BatteryManager.BATTERY_PLUGGED_AC | BatteryManager.BATTERY_PLUGGED_USB | BatteryManager.BATTERY_PLUGGED_WIRELESS))`
- `dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)` and `DISALLOW_ADD_USER` (document `DISALLOW_FACTORY_RESET` as optional).

In `KioskActivity.onResume()`, call `startLockTask()` only when `ActivityManager.getLockTaskModeState() == LOCK_TASK_MODE_NONE` **and** the keyguard is not showing (`KeyguardManager`). If `dpm.isLockTaskPermitted(pkg)` this is full lock task; if not, `startLockTask()` is Android **screen pinning** (official behavior — the fallback below). Do not start lock task while the keyguard is showing (the user may not be able to unlock).

Manifest `KioskActivity`: `android:lockTaskMode="if_whitelisted"`, `launchMode="singleTask"`, `android:exported="true"`, intent filters MAIN/LAUNCHER **and** MAIN/HOME/DEFAULT. `BootReceiver` (BOOT_COMPLETED) starts `KioskActivity`. Becoming the default Home via `addPersistentPreferredActivity` is the reliable post-reboot path; do not rely on `BOOT_COMPLETED` alone (background activity starts can fail).

**Back:** in `KioskActivity`, register an `OnBackPressedCallback` (`androidx.activity`) so Back never `finish()`es the activity or leaves the app. In-app navigation (pop the back stack / return to HomeFragment) still works. Full blocking of Home/Recents only happens in allowlisted lock task mode, not with pinning alone.

**Immersive / system bars** (especially for the pinning fallback): `WindowCompat.getInsetsController(window, decorView)` then `hide(WindowInsetsCompat.Type.systemBars())` and `setSystemBarsBehavior(BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE)`. Device-owner lock task already hides most system UI via `setLockTaskFeatures` / `setStatusBarDisabled`; this covers the rest.

**Keep screen on:** unchanged — `FLAG_KEEP_SCREEN_ON` only while charging (IdleController below). Do not keep the screen on indefinitely when unplugged.

**Fallback (no device owner):** `startLockTask()` triggers Android **screen pinning** (requires Settings › Security › Other security settings › Pin windows ON with "Ask for PIN before unpinning"). Settings shows a red banner "Kiosk: screen pinning only — not fully locked" with the setup steps.

**Maintenance / admin exit:** master PIN → `Exit kiosk for maintenance` → `stopLockTask()` (only the activity that started lock task can stop it). With device owner, temporarily add `com.android.settings` to lock-task packages so Bluetooth/Wi-Fi settings can open; after 5 min (or on return to the app) restore policies and `startLockTask()`. Audit-log both events. This is the admin exit — do not add a second hidden-PIN flow.

**Screen & idle (`IdleController`):**
- Track last interaction via `onUserInteraction()` and scans.
- Charging (`ACTION_POWER_CONNECTED/DISCONNECTED`, sticky `ACTION_BATTERY_CHANGED`): add `FLAG_KEEP_SCREEN_ON`; remove when unplugged (system timeout applies; with keyguard disabled + lock task the app is in front on wake).
- After `dim_after_sec` (default 60) idle: `screenBrightness = 0.05f`; any touch/scan restores `BRIGHTNESS_OVERRIDE_NONE`.
- After `lock_after_sec` (default 300) idle: go to LockFragment (system PIN). Unsaved sheet input is discarded with a snackbar after unlock ("Unsaved item discarded").
- No deep sleep.

---

## 11. PINs

- Store only hashes: **PBKDF2WithHmacSHA256**, 120,000 iterations, 16-byte `SecureRandom` salt, 256-bit key, Base64. Compare with `MessageDigest.isEqual`.
- First launch seeds **1234** (system) and **9999** (master) — business rule — and Settings shows an orange hint "Default PINs in use — change them".
- Exactly 4 digits; system ≠ master.
- `pin_policy.mode = SERVER` → use the server's algorithm/iterations/salt/hash; hide Change PIN.
- Hash on the diskIO executor (slow on budget phones); show a short spinner.

---

## 12. Batch building (`BatchBuilder` + shared `DayDataLoader`)

Input: business_date + included promo codes (AWAIT_RECON and balanced).
1. In one Room transaction load StoreConfig, BusinessDay (cashier), PromoDays, lines ordered by promo sort_order, seq.
2. Recompute each line with `LineCalculator`; if a stored value differs, fix the row and audit-log (defensive).
3. Per promo: line_count, qty_total, gross_total, discount_total, net_total, manual_total, recon {total = net_total, cash, card}. DAY OFF → `lines: []`, all `"0.00"`.
4. batch_totals = sums over included promos.
5. `idempotency_key = UUID.randomUUID().toString()`; batch `source = "barcode_kiosk"`; line `source = "ocr"` for DSR_PHOTO / HANDWRITTEN_PHOTO, else `"barcode_kiosk"`.
6. Serialize with Gson (`serializeNulls()`), save `payload_json` + `body_sha256`. **The same JSON string is sent on every retry.** The PDF uses the same `DayDataLoader` output.

---

## 13. API client (must match the PDF spec exactly)

Base URL from Settings, e.g. `https://<joy-staging-host>/api/kiosk/v1/` (Joy confirms the host). Retrofit interface:

```java
public interface KioskApi {
  @GET("health") Call<HealthResponse> health();
  @POST("devices/register") Call<RegisterResponse> register(@Body RegisterRequest body);
  @POST("devices/token/rotate") Call<RegisterResponse> rotateToken();
  @GET("stores/{store_code}/config") Call<StoreConfigResponse> config(@Path("store_code") String store, @Header("If-None-Match") String etag);
  @GET("items") Call<ItemsResponse> items(@Query("store_code") String store, @Query("updated_since") String updatedSince, @Query("cursor") String cursor, @Query("limit") int limit);
  @GET("items/lookup") Call<ItemDto> lookup(@Query("barcode") String barcode);
  @GET("stores/{store_code}/days") Call<DaysResponse> days(@Path("store_code") String store, @Query("from") String from, @Query("to") String to);
  @GET("stores/{store_code}/days/{date}") Call<DayDto> day(@Path("store_code") String store, @Path("date") String date);
  @POST("sales-batches") Call<BatchResponse> postBatch(@Header("Idempotency-Key") String key, @Body RequestBody rawJson); // stored payload_json verbatim
  @GET("sales-batches/{batch_id}") Call<BatchResponse> batch(@Path("batch_id") String id);
  @GET("stores/{store_code}/history") Call<HistoryResponse> history(@Path("store_code") String store, @Query("week_key") String weekKey);
  @POST("stores/{store_code}/weeks/{week_key}/clear-requests") Call<ClearResponse> clearWeek(@Path("store_code") String store, @Path("week_key") String weekKey, @Header("Idempotency-Key") String key, @Body ClearRequest body);
  @GET("clear-requests/{request_id}") Call<ClearResponse> clearStatus(@Path("request_id") String id);
}
```

Interceptors: `HeadersInterceptor` → `Accept: application/json`, `Content-Type: application/json`, `X-Device-Id`, `X-App-Version`. `AuthInterceptor` → `Authorization: Bearer <token>` on all calls except `health` and `devices/register`. OkHttp timeouts: connect 10 s, read 20 s, write 20 s. Live flavor `network_security_config.xml`: `cleartextTrafficPermitted="false"`. Logging interceptor only in debug, with `Authorization` redacted.

DTO field names are snake_case via `@SerializedName`. **Money fields are `String`.** Exact JSON:

```json
// RegisterRequest
{ "pairing_code": "483920", "store_code": "SJDM", "device_id": "6b1f0c7e-3b8e-4a8b-9a63-0d5e5f2c9a11",
  "device_model": "SM-A075F", "android_version": "15", "app_version": "3.0.0" }
// RegisterResponse (also returned by token/rotate)
{ "device_token": "kdt_live_7Yc...q9", "token_expires_at": "2027-05-25T00:00:00+08:00",
  "device_id": "6b1f0c7e-3b8e-4a8b-9a63-0d5e5f2c9a11", "store_code": "SJDM" }
// HealthResponse
{ "status": "ok", "api_version": "1.0", "server_time": "2026-11-25T18:40:00+08:00" }
```

```json
// StoreConfigResponse
{
  "config_version": 17,
  "store": { "store_code": "SJDM", "store_name": "MCJIM LEATHER GALLERY",
             "store_location": "SM City San Jose del Monte, Bulacan", "business_timezone": "Asia/Manila" },
  "brands": [ { "brand_code": "MCJIM", "name": "MCJIM" }, { "brand_code": "MONTEGANI", "name": "MONTEGANI" } ],
  "categories": [ { "category_code": "BELT", "name": "Belt" }, { "category_code": "WALLET", "name": "Wallet" },
                  { "category_code": "BAG", "name": "Bag" }, { "category_code": "PURSE_OTHERS", "name": "Purse/Others" } ],
  "cashiers": [ { "cashier_id": "C-01", "name": "April Palanca", "active": true } ],
  "promos": [ { "promo_code": "P-014", "display_name": "L.SABUS", "full_name": "Lorna Sabus", "role": "HEAD",
                "brand_code": "MCJIM", "active": true, "sort_order": 1 },
              { "promo_code": "P-021", "display_name": "AILEEN", "full_name": "Aileen", "role": "MEMBER",
                "brand_code": "MONTEGANI", "active": true, "sort_order": 2 } ],
  "discount_options": [0, 10, 20],
  "limits": { "max_promos": 8, "max_lines_per_promo_day": 64, "max_open_entries": 40, "editable_past_days": 7 },
  "pin_policy": { "mode": "LOCAL", "system_pin": null, "master_pin": null }
}
// SERVER pin variant: "system_pin": { "algorithm": "PBKDF2WithHmacSHA256", "iterations": 120000, "salt_b64": "...", "hash_b64": "..." }
```

```json
// ItemsResponse
{ "items": [ { "item_id": "itm_88213", "barcode": "0000017799132", "stock_no": "C-83-264AM",
               "name": "C-83-264AM - BR-LV/MED", "brand_code": "MCJIM", "category_code": "BAG",
               "system_price": "4999.00", "active": true, "updated_at": "2026-11-21T09:12:00+08:00" } ],
  "next_cursor": "eyJpZCI6ODgyMTN9", "server_time": "2026-11-25T18:40:00+08:00" }
```

```json
// DaysResponse (DayDto = one element of "days")
{ "store_code": "SJDM",
  "days": [ { "business_date": "2026-11-25", "day_status": "AWAITING_PORTAL_DATA",
              "portal_amount": null, "portal_qty": null, "kiosk_amount": "9948.10", "kiosk_qty": 2,
              "batch_id": "bat_20261125_SJDM",
              "promos": [ { "promo_code": "P-014", "status": "SENT", "locked": true, "server_total": "9948.10",
                            "server_qty": 2, "sent_at": "2026-11-25T20:05:11+08:00" },
                          { "promo_code": "P-021", "status": "NOT_RECEIVED", "locked": false,
                            "server_total": null, "server_qty": null, "sent_at": null } ] } ],
  "server_time": "2026-11-25T20:06:00+08:00" }
// day_status: OVERDUE | AWAITING_PORTAL_DATA | FOR_MATCHING | MATCHED | FORCED_MATCHED | NO_DATA
// promos[].status: NOT_RECEIVED | SENT | APPROVED | REJECTED
```

```json
// POST /sales-batches body (header Idempotency-Key == idempotency_key)
{
  "idempotency_key": "2f6c1b9e-8d0a-4f5e-b7c4-1e2a3b4c5d6e",
  "store_code": "SJDM", "business_date": "2026-11-25", "week_key": "2026-W48",
  "device_id": "6b1f0c7e-3b8e-4a8b-9a63-0d5e5f2c9a11", "app_version": "3.0.0",
  "source": "barcode_kiosk", "cashier_id": "C-01",
  "submitted_at": "2026-11-25T20:05:00+08:00", "submitted_by": "MASTER_PIN", "config_version": 17,
  "promos": [
    { "promo_code": "P-014", "day_off": false, "closed_at": "2026-11-25T19:58:40+08:00",
      "line_count": 2, "qty_total": 2, "gross_total": "10498.00", "discount_total": "549.90",
      "net_total": "9948.10", "manual_total": null,
      "recon": { "total": "9948.10", "cash": "4999.00", "card": "4949.10" },
      "lines": [
        { "line_id": "9a0e6b1c-5d2f-4c3a-8e71-2b9f0a1c3d4e", "seq": 1, "item_id": "itm_88213",
          "barcode": "0000017799132", "stock_no": "C-83-264AM", "item_name": "C-83-264AM - BR-LV/MED",
          "brand_code": "MCJIM", "category_code": "BAG", "category_name": "Bag", "qty": 1, "system_price": "4999.00",
          "unit_price": "4999.00", "discount_pct": 0, "discount_amount": "0.00", "line_total": "4999.00",
          "customer_status": "NEW", "customer_profile": "M/45/self/seaman/fil",
          "entry_method": "SCAN", "source": "barcode_kiosk", "unknown_item": false,
          "created_at": "2026-11-25T14:02:11+08:00", "updated_at": "2026-11-25T14:02:11+08:00" },
        { "line_id": "b1c2d3e4-0000-4a5b-9c8d-7e6f5a4b3c2d", "seq": 2, "item_id": "itm_90117",
          "barcode": "0000017800451", "stock_no": "W-12-077", "item_name": "W-12-077 - BLK",
          "brand_code": "MONTEGANI", "category_code": "WALLET", "category_name": "Wallet", "qty": 1, "system_price": "5499.00",
          "unit_price": "5499.00", "discount_pct": 10, "discount_amount": "549.90", "line_total": "4949.10",
          "customer_status": "OLD", "customer_profile": "", "entry_method": "MANUAL",
          "source": "barcode_kiosk", "unknown_item": false,
          "created_at": "2026-11-25T16:40:03+08:00", "updated_at": "2026-11-25T16:41:20+08:00" } ] },
    { "promo_code": "P-030", "day_off": true, "closed_at": "2026-11-25T09:00:00+08:00",
      "line_count": 0, "qty_total": 0, "gross_total": "0.00", "discount_total": "0.00", "net_total": "0.00",
      "manual_total": null, "recon": { "total": "0.00", "cash": "0.00", "card": "0.00" }, "lines": [] }
  ],
  "batch_totals": { "qty_total": 2, "net_total": "9948.10", "cash": "4999.00", "card": "4949.10" }
}
```

```json
// BatchResponse (201 Created)
{ "batch_id": "bat_20261125_SJDM", "revision": 1, "status": "SENT", "approval_status": "PENDING_APPROVAL",
  "store_code": "SJDM", "business_date": "2026-11-25", "received_at": "2026-11-25T20:05:11+08:00",
  "server_totals": { "qty_total": 2, "net_total": "9948.10", "cash": "4999.00", "card": "4949.10" },
  "promos": [ { "promo_code": "P-014", "status": "SENT", "locked": true, "server_net_total": "9948.10", "server_qty": 2 },
              { "promo_code": "P-030", "status": "SENT", "locked": true, "server_net_total": "0.00", "server_qty": 0, "day_off": true } ],
  "warnings": [ { "code": "UNKNOWN_ITEM", "line_id": "…", "message": "Barcode not in item master" } ] }
// 409 duplicate — treat as success using original_result
{ "error": { "code": "DUPLICATE_SUBMISSION", "message": "Already processed", "request_id": "req_91aa" },
  "original_result": { "batch_id": "bat_20261125_SJDM", "revision": 1, "status": "SENT", "...": "same as the first 201" } }
// Standard error body (all 4xx/5xx)
{ "error": { "code": "VALIDATION_FAILED", "message": "…", "request_id": "req_8f2c1a",
             "details": [ { "field": "promos[1].recon.card", "code": "RECON_MISMATCH", "message": "…" } ] } }
```

```json
// HistoryResponse
{ "store_code": "SJDM", "week_key": "2026-W48", "week_start": "2026-11-23", "week_end": "2026-11-29",
  "week_totals": { "qty_total": 31, "net_total": "120455.50", "cash": "70455.50", "card": "50000.00" },
  "days": [ { "business_date": "2026-11-23", "qty_total": 12, "net_total": "45210.00", "cash": "25210.00",
              "card": "20000.00", "day_status": "MATCHED",
              "promos": [ { "promo_code": "P-014", "status": "APPROVED", "net_total": "15000.00", "qty": 4, "day_off": false } ] } ],
  "cleared": false }
// ClearRequest
{ "idempotency_key": "c0ffee00-1111-4222-8333-444455556666", "device_id": "6b1f0c7e-…",
  "requested_at": "2026-11-30T21:00:00+08:00", "master_pin_verified": true, "reason": "End of week archive" }
// ClearResponse — status: APPROVED | PENDING_APPROVAL | REJECTED
{ "request_id": "clr_552", "status": "PENDING_APPROVAL", "week_key": "2026-W48" }
```

`ApiError` codes to handle: `BAD_REQUEST`, `UNAUTHORIZED`, `FORBIDDEN`, `NOT_FOUND`, `DUPLICATE_SUBMISSION`, `PROMO_LOCKED`, `VALIDATION_FAILED` (detail codes `TOTAL_MISMATCH`, `RECON_MISMATCH`, `LINE_TOTAL_MISMATCH`, `UNKNOWN_PROMO`, `UNKNOWN_BRAND`, `UNKNOWN_CATEGORY` (non-null code not in config), `DAY_OFF_HAS_LINES`, `QTY_INVALID`, `LIMIT_EXCEEDED`, `DATE_OUT_OF_RANGE`, `STORE_MISMATCH`, `INVALID_MONEY_FORMAT`), `IDEMPOTENCY_KEY_MISMATCH`, `PAIRING_CODE_INVALID`, `PAIRING_CODE_EXPIRED`, `CLEAR_NOT_ALLOWED`, `WEEK_HAS_UNSENT_DATA`, HTTP 429 (`Retry-After`), 5xx.

---

## 14. Offline queue and sync

**SyncWorker** (unique work `push`, `ExistingWorkPolicy.KEEP`, constraint `NetworkType.CONNECTED`; also periodic 15 min):
1. Loop `OutboxDao.nextDue(now)`: set SENDING; POST the stored `payload_json` with its `idempotency_key`.
2. **201** → one transaction: outbox ACCEPTED (+ response_json, batch_id, accepted_at); promos SENT + locked + server totals; BusinessDay.batch_id; `last_success_post_at`. If a server total differs from the phone's → still SENT (server is the record), audit `SERVER_TOTAL_DIFF`, orange notice in Sync status.
3. **409 `DUPLICATE_SUBMISSION`** → same as 201 using `original_result`.
4. **409 `PROMO_LOCKED`** → NEEDS_ATTENTION; pull day status; apply §7.
5. **400 / 403 / 404 / 422** → NEEDS_ATTENTION with details; stop retrying that row; continue with the next.
6. **401** → leave rows QUEUED, set `auth_required=true`, stop; red banner "Device not authorised — register again (master PIN)".
7. **429 / 5xx / IOException / timeout** → back to QUEUED, `attempts++`, `next_attempt_at = now + min(30 s × 2^(attempts−1), 60 min)` ± 20 % jitter; re-enqueue with `setInitialDelay`. Honour `Retry-After`. **Never drop a batch.**
8. Never rebuild the payload and never change the key for a retry.

**PullWorker** (periodic 6 h; on app start when online; on Refresh; after each successful push): `health` → `config` (ETag) → `items` incremental (all pages; save `server_time` as `items_updated_since`) → `days` for [today−7, today] → apply server locks/statuses → process `clear_request` rows.

**Connectivity:** `ConnectivityManager.registerDefaultNetworkCallback`; orange top-bar text "Offline — sales are saved on this phone" when no network; trigger SyncWorker when the network returns.

**Lock rules recap:** SENT promo/date is read-only everywhere (UI hides actions; repositories throw `LockedException`). Other promos of the same date stay editable and can be submitted later — the server adds them to the same `batch_id` as a new `revision`. PENDING promos are read-only until accepted or `Fix`.

---

## 15. History
- Weekly totals from `/history` when online (label "Dashboard"); otherwise from Room `weekTotals(weekKey)` (label "On this phone", includes unsent lines marked with a badge).
- Day detail is read-only for SENT promos and for any day outside the 8-day edit window.

## 16. Clear week
1. Only if every promo-day of that week on the phone is SENT (else "Week has unsent data").
2. Master PIN → ClearWeekSheet (`Reason` text, black `Request clear`).
3. POST clear-request (queued in `clear_request` if offline); PullWorker polls status.
4. Only on **APPROVED**: mark the week's BusinessDays archived and delete its local lines and promo_days (keep audit log and ACCEPTED outbox summaries). REJECTED → show reason. **Never clear locally without server approval.**

---

## 17. PDF daily report (`DailyReportPdf`, `android.graphics.pdf.PdfDocument`)

- A4 portrait **595 × 842 pt**, margins 36 pt. Roboto `Typeface` from res/font: title 18 bold, subtitle 12, header 10, table 8.5, footer 10 bold.
- Data: `DayDataLoader` for the date (same rows as `BatchBuilder`) + PromoDays (incl. DAY OFF) + StoreConfig + cashier.
- Layout top → bottom:
  1. Title **<store_name>** (centered); subtitle **Daily Sales & Transaction Log**.
  2. Header left: `Store location: <store_location>`, `Cashier: <cashier name>`, `Transaction date: Wed, Nov 25, 2026`. Header right: `Store code: SJDM`, `Generated: 2026-11-25 20:10 (Asia/Manila)`, `Status: SENT` / `Not yet sent`.
  3. **One table per brand** (brand name heading, brands sorted by name). Columns (width pt): `PROMO` 70, `CATEGORY` 62, `QTY` 30 (right), `PRICE` 62 (right), `STOCK NO.` 80, `CUSTOMER STATUS` 62, `CUSTOMER PROFILE` remaining width (wrap, max 3 lines then "…").
  4. One row per sale line:

| PDF column | Source |
|---|---|
| PROMO | promo.display_name (e.g. `L.SABUS`) |
| CATEGORY | line.category_name (config name or handwritten text) |
| QTY | line.qty |
| PRICE | line.unit_price, e.g. `5,499.00` (unit price — the spec keeps unit price and line total as separate fields; if discount > 0 add small `(-10%)` under it). Line totals feed the brand subtotal and footers |
| STOCK NO. | line.stock_no |
| CUSTOMER STATUS | `Old` / `New` |
| CUSTOMER PROFILE | line.customer_profile |

  5. Per brand: `Subtotal <brand>` row (qty, Σ line_total).
  6. Footer **TOTAL SALES SUMMARY**: `Total ₱`, `Cash ₱`, `Card ₱` (sums of recon over all promos of the date; promos without recon show "* not yet reconciled").
  7. Footer **PROMO TOTAL SALES**: one line per promo of the date in sort order, `L.SABUS (P-014) — ₱9,948.10 · Qty 2`; DAY OFF promos print `L.CRUZ (P-030) — DAY OFF — ₱0.00`.
  8. Page footer: `Page n of N` · `OrlanDev Sales Kiosk v3.0.0`.
- Pagination: measure row heights with `StaticLayout`; repeat the table header on a new page; keep each footer block together.
- Save to `getFilesDir()/reports/` (overwrite on regenerate). Always 2 decimals. PDF totals must equal batch totals for the same promos (unit-tested).

## 18. Settings rules
- Live flavor: base URL must start with `https://`; append trailing `/` automatically.
- Register: 6-digit pairing code → POST `/devices/register` → token into EncryptedSharedPreferences, store_code into config → run PullWorker.
- `Paste token` for Joy's staging test token. `Rotate token` → POST rotate → replace token.
- Config pull overwrites promos/cashiers except rows with `local_only=true` (mock/LOCAL use only).

## 19. Limits (`Limits.java`, overridable by config `limits`)
MAX_PROMOS_ON_SCREEN = 8 · MAX_LINES_PER_PROMO_DAY = 64 · MAX_OPEN_ENTRIES = 40 · EDITABLE_PAST_DAYS = 7 · SEARCH_MIN_CHARS = 2 · SEARCH_MAX_RESULTS = 20 · CUSTOMER_PROFILE_MAX = 500 · MAX_PRICE = 999,999.99 · MANUAL_QTY_MAX = 99 · SCAN_DEBOUNCE_MS = 400 · SCAN_MAX_AVG_GAP_MS = 35 · SCAN_MAX_GAP_MS = 80 · SCAN_MIN_LEN = 4.

## 20. Error handling
- Repositories return `Result<T>`; UI: red inline errors for validation, snackbars for transient problems, full-width red banner for blocking states (unauthorised, storage error).
- `Thread.setDefaultUncaughtExceptionHandler` → write `files/logs/crash-<ts>.txt`, restart `KioskActivity` via `AlarmManager` so the kiosk never falls to a launcher.
- Rolling log `files/logs/app.log` (1 MB × 3). Never log tokens, PINs or full customer profiles.
- Room: `exportSchema=true`; never `fallbackToDestructiveMigration` in release.

## 21. Mock API mode (build this before Joy's API is ready)
- `mock` flavor: `MockApiInterceptor` answers every endpoint from `assets/mock/*.json` and keeps in-memory server state: batches per store/date with revisions, idempotency map (key → body hash → response), locked promos, and the same server validations as the PDF §5 (recompute totals, recon, DAY OFF, limits) so 409/422 paths can be tested.
- Debug toggles in Settings › About (mock only): `Simulate offline`, `Simulate 500`, `Simulate 401`, `Delay 3 s`, `Reset mock server`.
- Optional `tools/fake_server/fake_server.py` (Python 3 standard library only) implementing the same endpoints and fixtures, for testing the `live` flavor; cleartext allowed **only** in a debug `network_security_config` for that host.
- Fixtures: store `SJDM`, 6 promos (HEAD/MEMBER/RELIEVER mix, e.g. L.SABUS, E.PEREZ, J.TRINIDAD, A.SOTERNA), 2 cashiers, 4 categories, 2 brands (MCJIM, MONTEGANI), store name MCJIM LEATHER GALLERY, cashiers incl. April Palanca, a promo AILEEN, ≥60 items including `0000017799132` → `C-83-264AM - BR-LV/MED` ₱4,999.00.

## 22. Tests to write (all must pass)
- `MoneyTest`: parse/format; `1999.75` stays `1999.75`; centavo round-trip; HALF_UP discount (5499.00 × 10 % = 549.90; 1999.75 × 10 % = 199.975 → 199.98); reject 3 decimals / negatives.
- `LineCalculatorTest`, `ReconValidatorTest` (cash + card == total; DAY OFF zeros).
- `StatusMachineTest`: every allowed and forbidden transition of §7.
- `BusinessDatesTest`: phone TZ UTC at 17:00Z → next Manila day; 8 selectable dates with labels; ISO week at year end (2026-12-31 → `2026-W53`).
- `ScanRouterTest` (synthetic KeyEvents + fake clock): fast burst + Enter = 1 scan; slow typing ≠ scan; identical code within 400 ms ignored; same code after 500 ms = 2 lines; leading zeros kept; nothing reaches price handler.
- `BatchBuilderTest`: golden JSON file identical to §13 example (field names, strings, nulls, `category_name`), DAY OFF promo, `ocr` line source, two brands, totals.
- `SyncWorkerTest` (MockWebServer + work-testing): 201; 409 duplicate → SENT; 409 locked; 422 → NEEDS_ATTENTION; 500 → backoff with identical key and body; 401 stops.
- `PinHashingTest`: hash/verify, defaults 1234/9999, system ≠ master.
- `PdfRowMapperTest`: rows grouped by brand, DAY OFF in promo totals, totals = batch totals.
- Room DAO tests (androidTest): limits, open-entry count, LockedException on SENT.
- Espresso smoke (mock): unlock → simulated scan → Done → Close → Recon → Submit → SENT badge.

## 23. Acceptance checklist (record in docs/ACCEPTANCE.md)
- [ ] Boots to SYSTEM LOCKED; 1234 unlocks; wrong PIN clears and stays locked.
- [ ] Home / back / recents / status bar cannot leave the app (device owner); pinning fallback works.
- [ ] Device-owner setup and removal documented in `docs/DEVICE_SETUP.md`: debug/`testOnly` can use `Remove device owner` / `adb shell dpm remove-active-admin`; production/release requires factory reset.
- [ ] Eyoyo HID: 20 scans → 20 lines of qty 1; no digit ever appears in price/cash; scanner dot updates within 3 s of connect/disconnect.
- [ ] A scan fills only the Barcode field (qty 1); price/stock no./category/customer fields stay for the user; suggestion tap fills them; search from 2 chars; unknown-barcode path works.
- [ ] No sales screen opens before unlock (test recents, back, process restart).
- [ ] Handwritten/other category saved as text and printed on the PDF; two brands print as two tables.
- [ ] Discount 0/10/20 correct; every amount shows 2 decimals.
- [ ] 64th line allowed, 65th blocked; >8 promos warning; 40 open-entry limit.
- [ ] Date choice = today + previous 7 days with weekday; correct even if phone timezone is changed.
- [ ] Close / Reopen / DAY OFF work; DAY OFF appears on PDF and in the batch.
- [ ] Submit disabled until Cash + Card = Total; master PIN + review required.
- [ ] Airplane mode: submit → PENDING; network back → SENT automatically; server holds exactly one copy.
- [ ] After SENT that promo/date is view-only; other promos same date still editable and submit later (same batch_id, new revision).
- [ ] PDF layout per §17; PDF totals = API totals.
- [ ] History weekly totals; clear week only after server APPROVED.
- [ ] Settings has no email/SMTP/Wi-Fi password fields; API URL, token, PINs, scanner and sync status work.
- [ ] Screen stays on while charging, dims after 60 s idle, locks after 5 min idle.
- [ ] `grep -riE "smtp|mailto|javax.mail|ACTION_SEND"` over `app/src` returns nothing.

## 24. Out of scope (do NOT build)
- Any email: SMTP, CSV attachment, mail intents, inbox, sender/recipient/app-password settings.
- iPhone / iOS, Flutter / React Native, tablet-specific layouts.
- 30-minute deep sleep and other ESP32 power behaviour; microSD `DailySales`, `settings.cfg`, `sales.cfg`, NVS backup (replaced by Room).
- Wi-Fi SSID/password management in the app; NTP (Android time is used; business date always Manila).
- Payments, receipt printing, POS integration, loyalty, multi-store switching on one device.
- XZOUT / SO & SI generation and portal matching (the dashboard does this).
- V3.1/V3.2 photo features in V3.0 builds (behind `BuildConfig.FEATURE_DSR_PHOTO=false`, `FEATURE_HANDWRITTEN=false`).

---

## 25. Build order

**V3.0 — exact order (commit after each step; tests green):**
1. Skeleton, flavors, theme/tokens/fonts, ServiceLocator, AppClock, Money, BusinessDates (+ tests).
2. Room entities, DAOs, AppDatabase (+ DAO tests); seed defaults (PIN hashes 1234/9999, device_id).
3. LockFragment, NumPadView, PinRepository (+ tests); HomeFragment.
4. Kiosk **foundation**: `KioskDeviceAdminReceiver`, `device_admin.xml`, manifest (`BIND_DEVICE_ADMIN`, `DEVICE_ADMIN_ENABLED`, HOME/DEFAULT, `lockTaskMode=if_whitelisted`, `exported`), `KioskManager` skeleton, IdleController, Boot/Power receivers; draft `docs/DEVICE_SETUP.md`. Full lockdown hardening is step 15 — do not block later sales work on a fully locked device.
5. Mock API (interceptor + fixtures), ApiClient, DTOs, ConfigRepository, ItemRepository, PullWorker.
6. DsrFragment, DatePickSheet, StoreSheet, promodiser list, BadgeView, InitialsAvatarView.
7. AddItemSheet (manual), LineEditSheet, LineCalculator, limits.
8. ScanRouter, ScannerDeviceTracker, scan → AddItemSheet (+ tests); verify on a real Eyoyo.
9. StatusMachine, Close / Reopen / DAY OFF (+ tests).
10. ReconFragment, ReconPromoSheet, GROSS AMOUNT box, MasterPinSheet, SubmitReviewSheet, BatchBuilder (+ golden JSON test).
11. Outbox + SyncWorker (backoff, idempotency) (+ MockWebServer tests); SyncStatusFragment.
12. PDF generator + preview (+ mapper test).
13. History + Clear week.
14. Settings (all sections), register / rotate / paste token, test connection, maintenance mode.
15. **Kiosk-mode hardening** (after the core sales flow works): complete `KioskManager.applyPolicies()` (`setLockTaskPackages`, `setLockTaskFeatures`, `addPersistentPreferredActivity`, status bar/keyguard, restrictions); `isLockTaskPermitted` + `KeyguardManager` before `startLockTask()`; immersive system bars; `OnBackPressedCallback` so Back never finishes `KioskActivity`; maintenance `stopLockTask()` plus the debug/`testOnly` vs factory-reset removal rules; finish `docs/DEVICE_SETUP.md`; verify lock task and pinning fallback on the A07.
16. Error handling, crash restart, logging, R8 rules; switch to `live` flavor against Joy's staging; run the full acceptance checklist on the Galaxy A07.

**V3.1 — Photo of the paper DSR (sticker count):**
1. CameraX still capture (rear camera, guide frame) from a `Import DSR photo` button on the promo card (promo chosen first).
2. ML Kit barcode scanning on the photo → every detected sticker barcode. Assign each sticker to a section (**Belt / Wallet / Bag / Purse/Others**) by its vertical position between the section headings found with ML Kit text recognition. **One sticker = one qty** → proposed lines, `entry_method=DSR_PHOTO`, `source=ocr`, price = item system price.
3. Read the handwritten section qty/amount totals **only as a check**.
4. **StickerCountConfirmFragment**: per section, sticker count vs handwritten qty; item rows editable (price, discount, brand, category, customer status, profile). When counts disagree the row is red with radio buttons `Use sticker count (n)` / `Use handwritten qty (m)`; `Save` stays disabled until every disagreement is resolved. Never auto-save.
5. Save → normal SaleLines through the same validations and limits. Keep the photo in internal storage for 8 days.

**V3.2 — Photo of the handwritten sheet:**
1. Capture → vision service agreed with Joy (open question 6), with on-device ML Kit text recognition as fallback. Parse rows: promo, category, qty, price, stock number, red customer-profile note.
2. **HandwrittenConfirmFragment**: editable grid, one row per detected line; low-confidence cells orange; customer profile always editable; promo dropdown validated against config; category = config category or the handwritten category text (`category_code=null`, `category_name=<text>`); add/delete rows. `Save` disabled until every row validates. **Never save straight from the model.**
3. Saved lines: `entry_method=HANDWRITTEN_PHOTO`, `source=ocr`, qty as confirmed (not a scan, so qty may be > 1 as written).

---

## 26. Assumptions to confirm (also listed as open questions in the PDF)
1. Recon (cash/card) is **per promo**; the day summary is the sum.
2. CLOSED = closed, recon not started; AWAIT RECON = recon entered, waiting for master-PIN submit (Submit only when balanced).
3. PDF PRICE column = **unit price** (resolved by the spec: unit price and line total are separate fields).
4. PROMO vs PORTAL mismatch is information only on the phone (does not block submit).
5. PINs local by default (`pin_policy.mode = LOCAL`).
6. V3.2 handwriting via a server-side vision service (to be agreed).
7. Week key = ISO week, Monday–Sunday, Asia/Manila.
8. Barcodes not in the item master allowed (`unknown_item=true`); item-master data is a tap-to-fill suggestion only.
9. Each scan = new line qty 1; manual entry may set qty 1–99.

## 27. Definition of done
Every §23 box checked on a real Galaxy A07 with an Eyoyo scanner, all §22 tests green, `docs/DECISIONS.md` lists every assumption made, and the `live` flavor submits to Joy's staging API with idempotent retry proven (airplane-mode test).
