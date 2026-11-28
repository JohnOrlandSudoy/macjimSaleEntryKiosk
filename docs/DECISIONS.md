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
- `ServiceLocator` currently exposes only `AppClock`. Repositories are added in later steps.
- Photo feature flags are `false` on both flavors. `USE_MOCK_API` is true only on the `mock` flavor.
- Roboto files are the Apache-2.0 Roboto TTFs (weights 400, 500, 700) from Google Fonts.
