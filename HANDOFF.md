# NX TPMS_Android — Handoff & Plan (2026-10-17)

Project: `NX_tpms` (package `com.example.treel_tpms`). This file is the single place to resume from on a new machine.

## 1. What is done (all written into this folder)

### Car-launcher widgets (`app/src/main/java/com/example/treel_tpms/ui/widget/car/`)
- `TpmsWidgetState.kt` – model + SharedPreferences store (`tpms_car_widget`).
- `TpmsCarRenderer.kt` – Canvas renderer, transparent background. COMPACT (2x2): title "TPMS", 4 cards + spare chip, no car. WIDE (3x2): bigger cards + car image + connector lines.
- `TpmsCarWidgetProvider.kt` – `TpmsCarWidget2x2Provider`, `TpmsCarWidget3x2Provider`, `TpmsCarWidgetUpdater.push()`.
- Resources: `res/layout/tpms_car_widget.xml`, `res/xml/tpms_car_widget_info.xml` (3x2), `tpms_car_widget_2x2_info.xml`, string `car_widget_desc`.
- Optional: drop a transparent Nexon PNG named `tpms_widget_car.png` in `res/drawable` — used automatically; else `ic_car_topdown` is used.
- Wheel anchor points in the renderer (A_FL, A_FR, A_RL, A_RR) are estimates; tune after seeing it on a device.

### Live data wiring
- `service/BleMonitorService.kt`: `handleAdvertisement()` shared by native scan and ESP32; `pushWidget()` after each reading, on watchdog, every 5 s, and on destroy (stale). Source switching: ESP32 connected → native scan stopped; else native scan if adapter enabled.
- Battery is not shown in widget because the service hard-codes 100 %.

### ESP32 adapter (app side)
- `esp/EspProtocol.kt` (pure Kotlin protocol), `esp/UsbEspLink.kt` (Hilt singleton; probes USB every 3 s, handshake, config, heartbeat watchdog 6.5 s).
- `AndroidManifest.xml`: usb.host + bluetooth_le features (not required), USB_DEVICE_ATTACHED filter, `CHANGE_NETWORK_STATE`, widget receivers. `res/xml/usb_device_filter.xml` (CP210x, CH340, CH9102, FTDI, Espressif).
- `MainActivity.kt`: service starts if BLE permissions OR device has no native BLE.
- `settings.gradle.kts`: JitPack repo. `app/build.gradle.kts`: `com.github.mik3y:usb-serial-for-android:3.8.1`.

### ESP32 firmware (`esp32_adapter/`)
- `NxTpmsEsp32/NxTpmsEsp32.ino` + `nx_protocol.h` – NimBLE scanner, forwards listed MACs (mode F) or everything (mode D = discovery).
- `platformio.ini`, `README.md` (flash + test steps + protocol table).
- `tools/nx_host.py` (PC test tool: ports/probe/scan/monitor), `tools/esp_sim.py`, `tools/test_tools.py`.
- `test/test_protocol.cpp`, `test/protocol_vectors.txt`, `test/kotlin/EspProtocolTest.kt` – offline golden-vector tests (all passed in the cloud sandbox).

### Protocol v1 (ASCII, `$<body>*<CS>\n`, CS = XOR of body bytes, 2 hex upper)
`NX,HELLO,1` → `NX,ID,NXTPMS-ESP32,<fw>,<proto>,<chipId>` → app sends `NX,CFG,<F|D>,<throttleMs>,<minLen>,<MAC;MAC;..>` → `NX,ACK,CFG,<n>` / `NX,ERR,CFG,<reason>`; `NX,PING`/`NX,PONG`; `NX,HB,<uptimeSec>,<forwarded>,<configured>,<mode>` every 2 s; `NX,ADV,<MAC>,<rssi>,<companyIdHex4>,<name>,<payloadHex>`.
Test vectors: HELLO = `$NX,HELLO,1*65`; discovery CFG = `$NX,CFG,D,1500,-1,*24`.

## 2. What is NOT verified
1. **Firmware never compiled/flashed on real hardware.** Arduino IDE froze/blanked during first compile; serial port (COM5) was not working at the time. Sketch was only syntax-checked against stubs.
2. **Android code never compiled** (no SDK in the cloud). Expect small fixes: Gradle sync, usb-serial API (`UsbSerialProber`, `SerialInputOutputManager`, permissions), Hilt injection of `UsbEspLink`.
3. Widgets never seen on a device (look, transparency, anchors).
4. Nothing tested with a real TPMS sensor through the ESP32.

## 3. Resume steps on the new machine
1. Copy the whole `NX_tpms` folder. Open in Android Studio, Gradle sync (needs internet for JitPack), fix compile errors if any.
2. ESP32 flash (Arduino IDE 2.x):
   - Board: **ESP32 Dev Module**. ESP32 core 2.0.x recommended.
   - Library Manager: install **NimBLE-Arduino 1.4.3** (NOT 2.x — API differs).
   - Open `esp32_adapter/NxTpmsEsp32/NxTpmsEsp32.ino`, select the COM port, Upload (hold BOOT if it won't connect).
   - If the port doesn't appear/work: try another USB cable (data cable, not charge-only), install CP210x or CH340 driver, check Device Manager → Ports.
   - Alternative: PlatformIO (`esp32_adapter/platformio.ini`).
3. Serial Monitor 115200, line ending Newline:
   - send `$NX,HELLO,1*65` → expect `$NX,ID,NXTPMS-ESP32,...`
   - send `$NX,CFG,D,1500,-1,*24` → expect `NX,ACK,CFG,...`, then `NX,ADV,...` lines and `NX,HB` every 2 s.
   - Or from PC: `python esp32_adapter/tools/nx_host.py probe` / `scan` (needs `pip install pyserial`).
4. Build app, plug ESP32 into the head unit/phone via USB-OTG, grant USB permission, confirm notification text shows the ESP32 source and readings arrive.
5. Add widgets (2x2, 3x2) on launcher, check live values and transparency.

## 4. Remaining plan
Short term
- Fix compile/runtime issues from steps above.
- Wire scan UI to ESP32 discovery (`espLink.startDiscovery()` / `discovered`); needs `BleScanner.kt`, `BleDeviceListSheet.kt`.
- Wire BAR/PSI unit setting into widget (`useBar`) – find field in `SettingsDataStore`.
- Real battery % in service instead of hard-coded 100.
- Tune widget wheel anchors; optionally add Nexon transparent PNG.
- Show ESP32 status (connected/searching, firmware) in Settings.

From earlier `CORRECTIVE_PLAN.md` (still pending)
- Bluetooth/Location enable gate; full-screen scan screen; snooze gating; car photo; design tokens; Apple-style redesign; Phase 10.

Hardening (nice to have)
- ESP32 firmware update path, OTA or version check from app (`HELLO` returns fw version).
- Auto-detect baud/other USB chips (CH9102 etc. already in filter).
