# Acceptance — Joy DSR API (Galaxy A07 staging)

Last updated: Dec 18, 2026.

## Product decisions

- **Five endpoints only** under `https://<api-host>/api`:
  1. `POST /auth/login-user`
  2. `GET /daily-sales-validator/promo-list`
  3. `POST /daily-sales-validator/validate-sales`
  4. `GET /daily-sales-validator/day-statuses`
  5. `GET /daily-sales-validator/store-promo-sales`
- **Option A auth:** 4-digit PIN lock stays on the phone (`LockFragment`). Joy login is silent in the background from `BuildConfig` credentials (`local.properties`). Never hard-code or log credentials or tokens.
- **Money:** prices are centavos on device; `manual_price` / API money serialize as JSON numbers with 2 decimal places.

## Staging rules

- Use store **SNE** (or another assigned staging store).
- Use a **fresh unused sales date**. Do **not** reuse `2026-11-28` or `2026-11-29` on SNE (already used in Dec 18 staging tests).
- Date must be in Asia/Manila, not in the future, and within today minus ~2 months.

## Galaxy A07 staging checklist

Build flavor for device/emulator dry-run: `mockDebug`. Live staging: `liveDebug` with credentials in `local.properties` only.

### Setup

- [ ] Install on Galaxy A07 (or A07 emulator profile).
- [ ] Unlock with system PIN `1234` (or the device’s changed PIN).
- [ ] Settings › API: https base URL, store code `SNE`, **Test login** → OK + latency.
- [ ] Settings › Promos: **Sync promos from server** → count &gt; 0 (or add a known promo manually if offline).

### Entry + recon (local)

- [ ] Pick a fresh past/today date (yellow if past). Relock/unlock keeps the date until Manila midnight.
- [ ] Add lines: barcode (scan OK), price, discount chips, qty fixed at 1, line total correct.
- [ ] Close promo: typed manual total must match system total (0.01 mismatch blocked).
- [ ] Recon: cash-only match for CLOSED promos; no Card field; Edit on CLOSED clears close/manual/cash.
- [ ] No DAY OFF / Reopen / cashier chip on Daily Sales or Recon.

### Submit day

- [ ] **Submit day to dashboard** enabled only when ≥1 line, all promos with lines CLOSED + cash-matched, day not PENDING/SUBMITTED/SUBMITTED ELSEWHERE.
- [ ] Master PIN → review → one outbox row; day becomes PENDING / read-only.
- [ ] Online: 201 → day SENT / SUBMITTED; History kiosk badge **SENT**; portal chip appears when day-statuses returns (e.g. FOR MATCHING).
- [ ] Simulate/observe 400 invalid barcode → REJECTED, editable, red highlight, new Idempotency-Key on resubmit.
- [ ] Simulate/observe 409 already submitted → SUBMITTED ELSEWHERE, locked, no resend.
- [ ] Settings › Sync status shows store+date row with attempts / last HTTP / message.

### History + clear + PDF

- [ ] History week chips; day badges SENT / PARTIAL / IN PROGRESS / REJECTED as expected.
- [ ] Portal chips only when online and date returned; hidden offline.
- [ ] On Monday: banner “clear last week?”; Clear Week blocked until every day with lines is SUBMITTED or SUBMITTED ELSEWHERE.
- [ ] After clear (master PIN + reason): week’s lines gone on phone; audit retained.
- [ ] Daily PDF: columns PROMO, BARCODE, PRICE, DISC %, QTY, LINE TOTAL; footer manual total + cash **(on phone only)**; no cashier/brand/customer columns.

### Auth / offline

- [ ] Airplane mode: entry and recon still work from Room; submit queues; portal chips hidden.
- [ ] Expire/force 401: one silent re-login + one retry; banner only if still failing.

## Sign-off

| Item | Result | Tester | Date |
|------|--------|--------|------|
| mockDebug smoke on A07 | | | |
| liveDebug staging submit (fresh date) | | | |
| History badges + clear week | | | |
| PDF print/share | | | |
