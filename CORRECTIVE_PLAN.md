# Treel TPMS — Corrective Plan

Status: planning only (no code changed yet). Each item lists the **root cause** found in the code and the **proposed fix**. Ordered by recommended execution sequence.

---

## A. Bug fixes

### 1. App does not prompt to turn on Bluetooth / Location when off
**Root cause**
- `MainActivity.onCreate()` only requests *runtime permissions*. It never asks the user to *enable the Bluetooth adapter* (`BluetoothAdapter.ACTION_REQUEST_ENABLE`) or *enable Location services* (`Settings.ACTION_LOCATION_SOURCE_SETTINGS`).
- `BleDeviceListSheet` only shows passive red text ("Bluetooth is off…", "Location is off…") — no actionable button.
- Secondary gap: on Android 12+, `MainActivity.getBlePermissions()` requests only `BLUETOOTH_SCAN`/`BLUETOOTH_CONNECT`, but legacy BLE scanning still needs Location *enabled*; the user is never guided there.

**Fix**
- Add a reusable "system readiness" gate (Composable + small controller) that checks: permissions → BT adapter enabled → location enabled, and surfaces an **Enable** button for each missing item.
- Launch `ACTION_REQUEST_ENABLE` via `rememberLauncherForActivityResult` for Bluetooth; deep-link to location settings for Location.
- Show this gate both at app start (dashboard) and inside the scan screen, re-checking on `ON_RESUME`.

### 2. Assigning a device closes the scan window
**Root cause**
- `SensorConfigScreen.onDeviceSelected` does `showScanSheet = false` immediately, then opens a separate position dialog. After one assignment the sheet is gone, so assigning multiple sensors means reopening and rescanning each time.

**Fix**
- Keep the scan list **open** through assignment. After picking a position, return to the (still-open) list rather than dismissing it.
- Assigned devices immediately drop off the list (see #3), giving clear feedback without closing.
- Pairs with **Feature 1** (make scanning a full-screen destination, not a sheet).

### 3. Scanning shows already-assigned sensors
**Root cause**
- `BleDeviceListSheet` has no knowledge of paired sensors; it filters only by "parsable" / "all", never by assignment state.

**Fix**
- Pass the set of assigned MACs (from `SensorConfigViewModel.sensorConfigs`) into the scan screen and exclude them from the displayed `devices` list.
- Optional: show an "Already assigned" muted section instead of hiding entirely, if you prefer visibility.

### 4. Inconsistent font and icon sizes across screens
**Root cause**
- Sizes are hardcoded inline everywhere (`8/9/10/11/12/14/16/22.sp`, icons `12/14/16/18/22.dp`) and `FontFamily.Monospace` is repeated literally in every `Text`. `Theme.kt` still uses the default template `Typography` and unused Purple/Pink colors — no real type scale.

**Fix**
- Introduce a **design-token layer**: a typed scale (e.g. `AppType.title/headline/body/caption/mono`) in `Theme.kt`/`Type.kt`, plus icon-size and spacing constants (`IconSize.sm/md/lg`, `Spacing.x`).
- Replace inline `sp`/`dp`/`FontFamily` literals with tokens screen by screen. This is also the foundation for Feature 2.

### 5. Tapping a tile snoozes even when healthy; "SNOOZED" shown twice; pressure hidden
**Root cause**
- `DashboardScreen` wires every tile's `onClick` to `onSnooze(mac)` unconditionally — any tap snoozes, regardless of alarm state.
- In `TyreCard`, when `alarmState == SNOOZED` the **pressure value is replaced** by the text "SNOOZED" (line ~145) *and* the top-right status label also reads "SNOOZED" → duplicate, and the actual PSI disappears.

**Fix**
- Gate snooze on state: `onClick` should only snooze when `alarmState == TRIGGERED` (optionally open a detail view otherwise). No-op or detail on healthy tiles.
- Redesign the card so **pressure PSI is always visible**. Show snooze as a small badge/countdown chip (e.g. top-right next to status), never overwriting the reading.

### 6. Spare tire card too small and missing snooze
**Root cause**
- Spare uses a separate `SpareIndicator` (a ~64dp-tall `Row`), not `TyreCard`. It has no status label, no alarm/snooze handling, and a different visual language.

**Fix**
- Render the spare with the same `TyreCard` (or a shared sized variant) so it gets status, alarm glow, snooze, and consistent sizing.
- Re-balance the dashboard grid so the spare row has comparable height (adjust weights / layout in `TyreCardsGrid`).

---

## B. Feature requests

### 1. Scanning window should not float
- Convert `BleDeviceListSheet` (ModalBottomSheet) into a **full-screen nav destination** (e.g. `scan_devices` route), matching the rest of the app's screen pattern. Resolves the "floating" feel and enables #2's persistent flow.

### 2. Redesign per Apple (HIG) design principles
Larger effort — scope it as its own phase after the bug fixes land:
- Replace the neon/monospace "cyberpunk" look with HIG-aligned **clarity, deference, depth**: system/SF-style typography with Dynamic Type, generous spacing, grouped rounded cards, translucent material surfaces, restrained accent color, SF-Symbol-style iconography.
- Build on the design tokens from #4 so the redesign is a token swap + layout pass, not a rewrite.
- Suggest doing this screen-by-screen: Dashboard → Scan → Settings.

### 3. Let the user change the car photo
**Root cause / current state**
- `CarDiagramZone` renders a fixed `R.drawable.ic_car_topdown` — not user-changeable.

**Fix**
- Add a Photo Picker (`ActivityResultContracts.PickVisualMedia`), persist the chosen image URI (DataStore) with a persistable URI permission, and load it (Coil `AsyncImage`) with the drawable as fallback.
- Add an edit affordance (tap/long-press on the car zone or a Settings entry).

---

## Recommended sequence
1. **#4 design tokens** (unblocks 5, 6, and Feature 2).
2. **#1 BT/Location enable gate** (highest functional impact — without it, scanning silently fails).
3. **Feature 1 + #2 + #3** scan screen rework (full-screen, persistent, filters assigned) — do together.
4. **#5 + #6** dashboard card fixes (snooze gating, always-visible PSI, spare as full card).
5. **Feature 3** car photo.
6. **Feature 2** full Apple redesign (largest; build on tokens).

## Notes / risks
- The Android packet offsets were corrected separately (23/21/22); persisted DataStore values from older runs may still override defaults until re-saved or cleared.
- Enabling BT/Location requires no dangerous permissions but does need the `ACTION_REQUEST_ENABLE` intent and (for legacy scan) Location services on — verify on the lowest target API in use.
