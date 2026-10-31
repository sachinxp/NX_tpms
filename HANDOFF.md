# NX TPMS_Android — Handoff & Plan (updated 2026-10-31)

Project: `NX_tpms` (package `com.example.treel_tpms`), now at `C:\NX_tpms` (older copy: `C:\Users\Admin\AndroidStudioProjects\NX_tpms`). This file is the single place to resume from. minSdk 26.

Purpose: tyre-pressure monitor for car head units WITHOUT native Bluetooth. A USB ESP32 BLE adapter replaces Bluetooth.

## 1. Status (2026-10-31)

Verified working on a real phone + real ESP32 + real TPMS sensors:
- ESP32 adapter connects (dialog shows `Connected`, `NXTPMS-ESP32 fw 1.0.3`).
- Sensor Management / Discover Sensors scans **through the ESP32** and lists sensors (3 found, PSI shown).
- Flash Bundled firmware from the app works (needs the app built with the current asset, see 3).
- Dashboard: tyre cards, car picture, large bottom-left buttons.

Not yet verified: overlay + Autostart on the head unit, widgets (2x2/3x2) on the launcher, performance on the real head unit (quad-core, 1 GB RAM), live sensors assigned to tyre positions.

## 2. App features implemented
- **Floating overlay** (`ui/overlay/`: `TpmsOverlay.kt`, `OverlaySettingsCard.kt`; started/stopped with the monitoring service Power button; `OverlaySettingsActivity.kt` is empty and can be deleted).
- **Autostart** (`boot/BootReceiver.kt`, `AutostartPrefs.kt`, toggle in Settings).
- **ESP32 Adapter setting** (`ui/settings/SettingsExtras.kt`, `EspAdapterDialog`): status, DIAG line (USB device, rx bytes, frames), CRASH line, scan-via-ESP32, firmware flash (Flash Bundled / pick file / reset).
- **Scan via ESP32** (`ble/BleScanner.kt` unifies native BLE and ESP32 into `ScanItem`; `ui/sensorconfig/BleDeviceListSheet.kt` shows "via ESP32 USB adapter").
- **Widgets** (`ui/widget/car/`): 2x2 and 3x2, transparent. BAR/PSI wiring (`useBar`) still not connected to the settings value.
- **Dashboard** (`ui/dashboard/DashboardScreen.kt`): Settings / History / Exit are 60 dp round buttons at the bottom left (landscape: floating over the car area; portrait: own row under the cards). The top bar only shows logo, clock, Bluetooth indicator.

## 3. ESP32 adapter — what we learned (important)
Hardware: ESP32-WROOM-DA, CP210x USB-UART (10C4:EA60). Auto-reset via DTR/RTS works from the app and the PC (flashing without holding BOOT worked; do NOT change the DTR/RTS timings in `EspFlasher.enterBootloader()/reset()`).

Firmware (`esp32_adapter/NxTpmsEsp32/NxTpmsEsp32.ino`, **FW_VERSION 1.0.3**):
- Uses the ESP32 core's **built-in BLE library** (`BLEDevice.h`). NimBLE-Arduino 1.4.x aborted at `esp_bt_controller_init` (version mismatch) → do not use it.
- `BLEScan::start(0,false)` BLOCKS in ESP32 core 3.x, so `loop()` never ran and the adapter was silent (no ID, no heartbeat). v1.0.3 starts the scan in its own FreeRTOS task (`scanTask`). On core 2.x the call returns immediately; both are handled by `ESP_ARDUINO_VERSION_MAJOR`.
- It prints `NXDBG ...` stage lines at boot (harmless, the app ignores non-frame lines), then `$NX,ID,...` and `$NX,HB,<uptime>,<forwarded>,<configured>,<mode>` every 2 s.
- Test alone: Arduino IDE Serial Monitor, 115200, send `$NX,HELLO,1*65` and `$NX,CFG,D,1000,-1,*21`.

**Bundled firmware asset:** `app/src/main/assets/esp32/nxtpms_esp32.merged.bin` (what "Flash Bundled" writes at 0x0). Export via Arduino IDE: Sketch > Export Compiled Binary → `build/esp32.esp32.esp32da/NxTpmsEsp32.ino.merged.bin` (4 MB), strip trailing 0xFF (pad to 4096) and copy over the asset. **Always rebuild the app after changing the asset** and check the dialog shows the expected `fw x.y.z`. (A stale 1.0.1 asset once caused hours of "toggling Searching/Handshaking" — the old firmware has the blocking-scan bug.)

App link (`esp/UsbEspLink.kt`):
- State machine STOPPED/SEARCHING/HANDSHAKING/CONNECTED; **any valid NX frame (ID/HB/ADV/ACK/PONG) marks the adapter connected**, no explicit handshake needed.
- IO is buffered and drained every 100 ms (cap 8 KB), `_raw`/`_crash` throttled, so a garbage flood cannot lag the UI.
- `EspFlasher.kt` now verifies the written image with the ROM `SPI_FLASH_MD5` after flashing; dialog says "Written and verified OK" or "Verify FAILED".

## 4. Performance work for the head unit (2026-10-31)
- `TyreCard.kt`: removed the infinite glow animation (it redrew every card ~60x/s); "Ns ago" text ticks every 5 s.
- `TpmsCarWidgetUpdater.push()`: non-forced pushes are throttled to 2 s (store + overlay), widget redraw to 5 s.
- `BleMonitorService`: refresh ticker 10 s (was 5 s); notification only re-posted when its text changes.
- Widget bitmap max 640x420 (was 820x560). Car picture kept (user preference).
- Not measured on the real head unit yet. Further ideas if still slow: fewer DB writes (history), fewer voice announcements, lower overlay refresh, drop the widget car.

## 5. Working notes / tooling gotchas
- Claude's PC tools can only stage files at most 7 folders below the connected root; for deeper files ask the user to copy them to `C:\NX_tpms\`.
- `device_commit_files` sometimes writes a STALE copy: always compare size/checksum afterwards (`device_list_dir`, or re-stage and md5). The 1.0.3 firmware asset needed two writes.
- Android Studio: Run button at about (1029,15); the user's Claude window or other apps can steal focus, re-open Android Studio before clicking. Phone mirror is in the Running Devices panel. Plugging the ESP32 into the phone drops wireless debugging.
- MIUI: "Install via USB" must be enabled.

## 6. Remaining plan
1. Assign the discovered sensors to tyre positions; check overlay, Autostart, widgets on the head unit; measure load.
2. BAR/PSI wiring into the widget (`useBar` from `SettingsDataStore`); real battery % in the service (currently hard-coded 100, so not shown).
3. Tune widget wheel anchors (A_FL, A_FR, A_RL, A_RR) or add a transparent Nexon PNG named `tpms_widget_car.png` in `res/drawable`.
4. Delete the empty `OverlaySettingsActivity.kt`; optionally remove the `NXDBG` prints and the DIAG/CRASH lines once stable.
5. Git commit/push by the user (`commit-push.bat`), release APK build.
6. From `CORRECTIVE_PLAN.md` still pending: Bluetooth/Location enable gate, snooze gating, design tokens, redesign, Phase 10.

## 7. Protocol v1 (ASCII, `$<body>*<CS>\n`, CS = XOR of body bytes, 2 hex upper)
`NX,HELLO,1` → `NX,ID,NXTPMS-ESP32,<fw>,<proto>,<chipId>`; app sends `NX,CFG,<F|D>,<throttleMs>,<minLen>,<MAC;MAC;..>` → `NX,ACK,CFG,<n>` / `NX,ERR,CFG,<reason>`; `NX,PING`/`NX,PONG`; `NX,HB,<uptimeSec>,<forwarded>,<configured>,<mode>` every 2 s; `NX,ADV,<MAC>,<rssi>,<companyIdHex4>,<name>,<payloadHex>`. Mode F = forward only the listed MACs, D = discover (forward everything with ≥ minLen manufacturer bytes, -1 = every device).
Vectors: HELLO `$NX,HELLO,1*65`; discovery CFG `$NX,CFG,D,1500,-1,*24`, `$NX,CFG,D,1000,-1,*21`.
Offline tests: `esp32_adapter/test/` (C++ + Kotlin golden vectors), `tools/nx_host.py`, `tools/esp_sim.py`.
