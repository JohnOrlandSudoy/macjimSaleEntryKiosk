# Sales Kiosk V3 - Cursor Prompts for Joy DSR API Integration (Dec 18, 2026)

Project: `MacjimKioskSaleEntry` (Java Android, `com.macjim.saleskiosk`).
`salesentry` (V2) is read-only reference: never edit, copy code from, or build anything in it.

This file updates the API integration prompts from `SPEC_CHANGES_JOY_DEC8.md` with everything confirmed through Dec 18, 2026:
- **5 endpoints** (includes Joy's Dec 15 `GET /daily-sales-validator/promo-list?store_code=...`).
- **Option A auth (client decision, Dec 17):** Keep the 4-digit PIN lock (`LockFragment`) for the V2 POS feel; the app logs in to Joy's API silently in the background.
- **Verified staging responses (Dec 18 Postman test on `SNE`, `2026-11-29`):**
  - `POST /daily-sales-validator/validate-sales` 201 returns `{ store_code, status, portal_gross_amount, portal_qty, for_matching_at, promos: [{ promo_code, items: [{ item_id, barcode_no, stock_no, item_desc, manual_price, qty, disc_pct (number), customer_info, system_price }] }], same_store_code, same_store_amount, same_store_qty }`.
  - Error responses (verified 409 on `2026-11-28`) return `{ statusCode, timestamp, path, message }` (also tolerate optional `error` or string-array `message`).
  - `disc_pct` is a JSON **number** in `validate-sales` (request and response), and a **string** in `store-promo-sales`.
- **Secrets rule:** Staging base URL, username, and password live only in `local.properties` (which must stay in `.gitignore`) and are read into `BuildConfig`. Never hard-code or log credentials or tokens.

**How to use:** Paste one prompt at a time into Cursor. After each step: build, run tests, test on the Galaxy A07 emulator (`mockDebug`), then commit.

---

## Step A1 - DsrApi client (5 endpoints), background login, and verified DTOs
```text
Using @CURSOR_BUILD_SPEC.md together with @SPEC_CHANGES_JOY_DEC8.md (where this prompt differs, this prompt wins), replace the API layer with Joy's 5-endpoint DSR API and background login. salesentry (V2) is read-only reference: do not edit, copy code from, or build anything in it.

Keep the 4-digit PIN lock screen (LockFragment) unchanged for the POS feel. API login happens silently in the background.

Endpoints under https://<api-host>/api:
1. POST /auth/login-user
   Body: { "username", "password" } -> 201 { "accessToken" } (valid 2 hours)
2. GET /daily-sales-validator/promo-list?store_code=<code_optional>
   Headers: Authorization: Bearer <token>
   200 -> [ { "promo_assigned": "SNE", "promos": [ { "promo_code": "188660", "promo_name": "R.SINAGOTE", "promo_position": "HEAD" | "MEMBER" } ] } ]
3. POST /daily-sales-validator/validate-sales
   Headers: Authorization: Bearer <token>, Content-Type: application/json, X-Client-App: barcode, Idempotency-Key: <uuid>
   Body: { "sales_date": "YYYY-MM-DD", "store_code": "...", "items": [ { "promo_code", "barcode_no", "manual_price", "qty", "disc_pct"?, "customer_info"? } ] }
   Do NOT send any other fields (unknown fields return 400).
   201 -> { "store_code", "status", "portal_gross_amount", "portal_qty", "for_matching_at", "promos": [ { "promo_code", "items": [ { "item_id", "barcode_no", "stock_no", "item_desc", "manual_price", "qty", "disc_pct", "customer_info", "system_price" } ] } ], "same_store_code", "same_store_amount", "same_store_qty" }
4. GET /daily-sales-validator/day-statuses?store_code=&from=&to=
   200 -> [ { "date", "status" } ]  (awaiting_portal_data | for_matching | matched | forced_matched)
5. GET /daily-sales-validator/store-promo-sales?store_code=&from=&to=  (max 62 days)
   Note: disc_pct is a number in validate-sales and a string in store-promo-sales; parse safely in both DTOs.

Do:
1. Replace KioskApi with DsrApi containing only these 5 endpoints. Remove obsolete /api/kiosk/v1/ endpoints and DTOs (health, devices/register, devices/token/rotate, stores/{s}/config, items, items/lookup, stores/{s}/days, sales-batches, history, clear-requests) and the old device-token / item-master pull flow.
2. Background auth: read DSR_BASE_URL, DSR_USERNAME, and DSR_PASSWORD from local.properties into BuildConfig (for live flavor; keep mock flavor working without credentials). Confirm local.properties is in .gitignore. Never hard-code or log credentials or accessToken. Cache accessToken and login timestamp in EncryptedSharedPreferences. On HTTP 401, log in once and retry the failed request once.
3. Money serialization: serialize manual_price from BigDecimal with 2 decimal places as a JSON number (never float/double). Keep internal storage as long centavos.
4. Error parser: parse { "statusCode", "timestamp", "path", "message" } (and tolerate optional "error" or array "message"), keeping a clean display message.
5. MockApiInterceptor (mock flavor): serve all 5 endpoints from fixtures for store SNE / SJDM and support simulating 201, 400 invalid barcode/promo, 401, 409 already submitted once, 409 finalized, 409 idempotency key reused, 409 being processed, 429, and 500.
6. Settings > API: keep https-only base URL, store code, and a "Test login" button (calls login-user and shows OK / error message + latency). Remove pairing code, register device, rotate token, and paste token.

Tests: login success and 401; 401 on validate-sales triggers one re-login and one retry; validate-sales JSON contains only allowed fields; manual_price serializes from BigDecimal; error parser handles { statusCode, timestamp, path, message }; promo-list and validate-sales 201 DTOs parse sample staging JSON cleanly.

Build and tests must pass. Then stop and summarize what changed.
```

---

## Step A2 - Promo sync from `promo-list` with offline Room cache
```text
Using @CURSOR_BUILD_SPEC.md together with @SPEC_CHANGES_JOY_DEC8.md (where this prompt differs, this prompt wins), wire GET /daily-sales-validator/promo-list?store_code=<storeCode> to populate and refresh the store's promos while keeping full offline support. salesentry (V2) is read-only reference: do not edit or copy from it.

Do:
1. PromoRepository: add syncPromos(storeCode) that calls DsrApi.getPromoList(storeCode), reads the matching store's promos array (promo_code, promo_name, promo_position HEAD/MEMBER), and upserts them into Room sorted with HEAD first then MEMBER (and by promo_name).
2. Keep promos cached in Room so the kiosk works completely offline after a sync. Never delete a promo that already has local sales lines for any date.
3. Settings > Employees / Promos (master PIN): add a "Sync promos from server" button showing last sync time and count synced, while keeping manual add/edit/delete as fallback when offline or testing (max 8 active, unique promo_code <= 20 chars).
4. Trigger a quiet background promo sync when the store code is saved in Settings and when the app comes online if promos have not been synced today. Remove any leftover cashier list/chip or server config-pull code.

Tests: promo-list JSON parses HEAD/MEMBER and sorts HEAD first; offline mode serves cached promos; syncing does not wipe promos with existing sales lines; duplicate promo codes are blocked.

Build and tests must pass. Then stop and summarize.
```

---

## Step A3 - Simplified item entry (V2 flow) and local-only recon checks
```text
Using @CURSOR_BUILD_SPEC.md together with @SPEC_CHANGES_JOY_DEC8.md (J2 and J4), simplify item entry to the V2 flow and keep manual total + cash recon as local-only checks. salesentry (V2) is read-only reference: do not edit or copy from it.

Do:
1. AddItemSheet and LineEditSheet: keep only Barcode (scan fills this field, max 20 chars, 13-digit scan moves focus to price), Price (NumPadView, required > 0, 2 decimals), Discount chips (0% / 10% / 20%, default 0%), read-only Qty = 1, and live Line Total (HALF_UP to centavos). Remove Stock No., Brand, Category, System Price input, Qty 1-99, Customer Status, Customer Info, and item-master suggestions.
2. Restore the V2 date behavior: a TYPE date option (today up to 2 months back, Asia/Manila, no future dates), the chosen past date stays selected across relock/unlock, a past date is shown in yellow, and the date returns to today at midnight Manila time.
3. ClosePromoSheet: require typed Manual Total (NumPadView) to match system total in centavos before closing the promo. Store locally in Room only (never sent to validate-sales).
4. ReconFragment: fix any blank-screen / missing Back button issue from Home. Show per-promo system total, cash (NumPadView), and match status for CLOSED promos only; persist cash recon in Room so it survives restart. Remove Card field, Cash+Card rule, DAY OFF, AWAIT_RECON, and Include checkboxes. Editing a CLOSED promo (the V2 Edit action) clears closed, manual total, and cash recon. Remove the Reopen button entirely if it exists; CLOSED promos are corrected with Edit, as in V2.

Tests: barcode + price + discount line total; 13-digit scan advances focus; close blocked on 0.01 diff; cash recon persists across restart; editing a CLOSED promo clears checks; no Reopen button remains.

Build and tests must pass. Then stop and summarize.
```

---

## Step A4 - End-of-day store batch, one-shot `validate-sales`, and SyncWorker error handling
```text
Using @CURSOR_BUILD_SPEC.md together with @SPEC_CHANGES_JOY_DEC8.md (J5 and J6), implement the one-shot end-of-day store batch submission and SyncWorker handling for Joy's validate-sales API. salesentry (V2) is read-only reference: do not edit or copy from it.

Do:
1. DayBatchBuilder: collect all lines across all promos for (store_code, sales_date) and build exact JSON:
   { "sales_date", "store_code", "items": [ { "promo_code", "barcode_no", "manual_price", "qty": 1, "disc_pct" } ] }
   No extra fields.
2. Recon & Submit screen: single "Submit day to dashboard" button enabled only when >= 1 line exists, all promos with lines are CLOSED and cash-matched, the day is not PENDING / SUBMITTED / SUBMITTED ELSEWHERE, and the date is within [today minus 2 months, today] in Asia/Manila (never a future date). Tapping opens MasterPinSheet -> SubmitReviewSheet -> single Room transaction that saves the outbox row with a UUID Idempotency-Key + SHA-256 and sets the day PENDING (read-only).
3. SyncWorker handling:
   - 201: mark SUBMITTED, save status ("for_matching"), portal_gross_amount, portal_qty, and returned item_desc / system_price / item_id if useful; lock the whole day on the kiosk.
   - 409 message containing "already exist" / "submit once": mark SUBMITTED ELSEWHERE, lock the whole day, show server message, never resend.
   - 409 "finalized" or 400 "old DSR app": lock the day, show server message ("Changes are made in the portal").
   - 400 validation (e.g. invalid barcode or promo): mark REJECTED (nothing saved on server), unlock the day for edits, highlight matching codes/lines in red with the server message, and generate a NEW Idempotency-Key on resubmit.
   - 409 "being processed", 429 (honor Retry-After), 5xx, timeout, offline: keep PENDING/QUEUED and retry with the SAME Idempotency-Key and body.
   - 401: re-login once via background auth and retry once with the same key; if still 401, show red banner "Login failed - check API settings (master PIN)".
4. SyncStatusFragment: one row per store+date submission showing date, state, attempts, next retry, last HTTP, and last message.

Tests (MockWebServer): golden JSON has allowed fields only; double tap creates one outbox row; 201 locks whole day; 409 already-exists -> SUBMITTED ELSEWHERE locked; 400 invalid barcode -> REJECTED editable with new key on resubmit; 500 retries with same key/body; 401 re-logins once and retries.

Build and tests must pass. Then stop and summarize.
```

---

## Step A5 - History day badges (`day-statuses`), local Clear Week, PDF update, and staging checklist
```text
Using @CURSOR_BUILD_SPEC.md together with @SPEC_CHANGES_JOY_DEC8.md (J7 and J8), finish History, PDF, cleanup, and staging verification readiness. salesentry (V2) is read-only reference: do not edit or copy from it.

Do:
1. History: show the day-level kiosk badge using the V2 labels SENT / PARTIAL / IN PROGRESS (plus a clear failed/rejected state if a submit is rejected), plus Joy's portal status chip from GET /daily-sales-validator/day-statuses for the visible range (AWAITING PORTAL DATA, FOR MATCHING, MATCHED, FORCED MATCHED; hide chip when offline or date not returned). Keep Monday "clear last week?" reminder and local master-PIN Clear Week (only when all days with lines in that week are SUBMITTED or SUBMITTED ELSEWHERE).
2. PDF daily report: columns PROMO, BARCODE, PRICE, DISC %, QTY, LINE TOTAL grouped by promo; remove brand tables, category, stock no., customer status/profile, and cashier. Show manual total and cash in footer marked "on phone only".
3. Cleanup: remove dead code/strings for removed endpoints and fields (cashier, card recon, DAY OFF, /api/kiosk/v1, pairing, device token, clear-request, per-promo submit). Keep zero email/SMTP code.
4. Update docs/DECISIONS.md and docs/ACCEPTANCE.md with the 5-endpoint DSR API, Option A 4-digit PIN + background login, and live staging test steps (using a fresh unused date, never Nov 28 or Nov 29 on SNE).

Tests: day badges for all states; Monday reminder; clear week guard; PDF mapper columns and totals.

Build and tests must pass. Then stop and give me the Galaxy A07 staging acceptance checklist.
```

---

## Commit prompt (after each step)
```text
Commit all changes with message "API Step A<N>: <short summary>" and push to origin main. Verify local.properties is untracked/ignored and no credentials, tokens, or production PINs are committed. Show git status --short and git log --oneline -3.
```

---

## Quick message for Joy (about last night's staging test)
> Hi Ma'am Joy, quick heads-up lang po: nag-test submit kami kagabi sa staging ng `validate-sales` para sa store `SNE`, date `2026-11-29` (1 item, promo `188660`, barcode `0000001826920`, ₱1,999). Pumasok po nang 201 `for_matching`. Test data lang po iyon, para lang po aware kayo sa staging. Salamat po!
