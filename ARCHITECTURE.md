# TPMS TREEL - Technical Architecture (v1.4.0)

## 1. System Overview
TPMS TREEL is a real-time tyre pressure and temperature monitoring application. It utilizes a Foreground Service to maintain a persistent BLE connection with TPMS sensors, ensuring constant safety monitoring even when the application is backgrounded or the device is locked.

## 2. Core Layers

### UI Layer (Jetpack Compose)
- **DashboardScreen**: Locked landscape 35/65 split between car diagram and tyre cards. No bottom nav bar — Settings and History accessible via top-right icons (Settings → History → Bluetooth).
- **TyreCard**: Glassmorphism card (translucent white `#22FFFFFF` over dark slate `#1A1A2E`) with dual-unit display (PSI+BAR, °C+°F), StatusArc semi-circular gauge, TireIcon, and pulsing border glow.
- **CarDiagramZone**: Realistic car PNG image (`drawable/ic_car_topdown`) displayed with `ContentScale.Fit`. No Canvas-drawn markers — replaced the original Canvas SUV silhouette.
- **Settings**: Hub menu with 7 dedicated sub-pages (Alarm Thresholds, Sensor Management, Vehicle Profiles, Packet Format, Sensor Timeouts, Export Logs, BLE Discovery).
- **HistoryScreen**: Dark‑themed Vico chart with reading list, custom status bar with back/time/WiFi/BT.

### Theme & Color Schema
- **Background**: `DarkSlate (#1A1A2E)` — deep navy-black
- **Status Bar**: `DarkSlateLight (#16213E)` — slightly lighter slate
- **Primary Accent**: `NeonGreen (#39FF14)` — used for text, borders, active states
- **Secondary Accent**: `NeonCyan (#00FFFF)` — used for secondary indicators, pair buttons
- **Glassmorphism**: `GlassWhite (#22FFFFFF)` — translucent white panels with rounded corners (14.dp)
- **Status Colors**: `StatusGreen (#00E676)` — OK/nominal; `StatusYellow (#FFEB3B)` — stale/warning; `StatusRed (#FF1744)` — alarm/critical
- **Typography**: Monospace font (`FontFamily.Monospace`) throughout all UI elements
- **Edge-to-Edge**: All screens consume `WindowInsets.systemBars` to prevent navigation bar overlap

### Service / Engine Layer
- **BleMonitorService**: Central orchestrator — BLE scanning, packet parsing, alarm evaluation, and persistent notification. Runs as a **foreground service** (`connectedDevice` type) to survive backgrounding.
- **BleScanner**: Singleton managing BLE device discovery. Stores discovered devices as a `List<ScanResult>` keyed by MAC — preserves insertion order so devices keep their position when re-scanned. Tracks `isScanning`, `isBluetoothEnabled`, and location/permission state.
- **PacketParser**: Configurable byte-offset parser via DataStore (default: 23=Pressure, 24=Temp).
- **Watchdog**: 1s ticker managing sensor states (`ACTIVE` < threshold, `STALE` > threshold, `DEAD` > timeout). Thresholds configurable from Settings.
- **AlarmEngine**: Evaluates pressure/temp against stored `AlarmConfig` from DataStore (pressure low/high, temp high, snooze min, alert delay sec).
- **SnoozeManager**: Configurable snooze duration (read from AlarmConfig), per-sensor via `Handler.postDelayed()`.
- **SoundPlayer**: Plays alarm sound from raw resource, falls back to system default alarm alert URI.
- **TripDetector**: Detects drive sessions and logs min/max statistics.

### Data Layer
- **Room Database**:
  - `sensor_readings`: Time-series logs (pressure, temp, battery, RSSI per MAC).
  - `sensor_config`: Position-to-MAC assignments (tyre position, display name, enabled, profile ID).
  - `trips`: Historical session data (start/end time, min/max pressure/temp).
  - `vehicle_profiles`: Multi-car support (name, isActive flag).
- **DataStore (Preferences)**:
  - `Settings`: UI prefs (pressure unit, keep-screen-on, stale/dead timeouts, sound enabled, muted sensors set).
  - `AlarmConfig`: Pressure/Temp thresholds (low, high, temp high, snooze min, alert delay sec).
  - `PacketConfig`: BLE packet structure offsets (packet length, pressure/temp byte indices, scaling).

### In-Memory State (SensorRepository)
- `sensorReadings`: `Map<MAC, SensorReading>` — latest reading per sensor
- `sensorStates`: `Map<MAC, SensorState>` — ACTIVE / STALE / DEAD
- `alarmStates`: `Map<MAC, AlarmState>` — CLEAR / TRIGGERED / SNOOZED

## 3. Key Data Flows

### BLE -> UI Pipeline
```
BLE Advertisement -> BleMonitorService (ScanCallback)
  -> PacketParser.parse(bytes) -> SensorReading
  -> SensorRepository.updateReading() (in-memory + Room persist)
  -> SensorTimeoutWatchdog.updateSeen() (1s ticker evaluates ACTIVE/STALE/DEAD)
  -> AlarmEngine.evaluate() against AlarmConfig thresholds
  -> SensorRepository.updateAlarm() (TRIGGERED/CLEAR/SNOOZED)
  -> DashboardViewModel (combine readings + states + alarms + configs)
  -> Compose UI re-renders
```

### BLE Discovery & Pairing
```
SensorConfigScreen -> BleDeviceListSheet (ModalBottomSheet)
  -> BleScanner (Singleton) — scans all BLE devices, stores as List (preserves insertion order)
  -> parsePressure() tries PacketParser.parse() on each device's manufacturer data
  -> Filter toggle: "Parsable only" (default) shows devices with decodable pressure, "All devices" shows everything
  -> Device row: [Bluetooth icon] [name if available] [address] [pressure if parseable]
  -> User selects device -> PositionSelectionDialog -> SensorConfigRepository.saveConfig()
```

### Settings Persistence
```
UI (AlarmConfigScreen) -> SettingsViewModel -> AlarmConfigStore (DataStore)
  -> BleMonitorService observes DataStore -> AlarmEngine.updateConfig()
  -> SnoozeManager.snoozeDurationMs updated
```

### Sensor Mute Flow
```
UI (SensorManagementScreen bell icon) -> SettingsViewModel.toggleSensorMuted()
  -> SettingsDataStore (muted_sensors StringSet)
  -> BleMonitorService observes -> mutedSensors set updated
  -> evaluateAlarms() skips sound for muted sensors
```

### Debug Flow (BLE Discovery Sheet)
```
showDebug toggle (default: ON)
  -> Debug panel shows: scanning state + duration, device count, Location ON/OFF, Permissions OK
  -> Restart/Stop scan buttons
  -> Filter toggle: "Parsable only" (default) shows devices with decodable pressure; "All devices" shows everything
```

## 4. Background Operation

### Foreground Service
- `BleMonitorService` runs as a **foreground service** with `FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE` (API 29+).
- A persistent notification is displayed: `"TREEL TPMS - Monitoring..."` with live alarm/status updates (refreshed every 5s).
- The service is **exempt from doze mode** while the notification is visible.
- On Android 12+ (API 31+), `connectedDevice` foreground services can run in the background for extended periods.

### Boot Auto-Start
- `BootReceiver` listens for `ACTION_BOOT_COMPLETED` and starts the foreground service automatically.
- **OEM Restriction**: Many Chinese manufacturers (Xiaomi, Huawei, OPPO, vivo) block boot receivers unless the user enables **AutoStart** in system settings:
  - Settings → Apps → Treel TPMS → AutoStart (varies by OEM)
- The app declares `RECEIVE_BOOT_COMPLETED` permission in the manifest.

### Battery Optimization
- The app declares `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` permission.
- On Android 12+, the system may still restrict background BLE scanning after extended idle periods.
- **Recommendation**: Users should disable battery optimization for the app:
  - Settings → Apps → Treel TPMS → Battery → Unrestricted (or "No restrictions")

### Risk Factors
| Factor | Impact | Mitigation |
|--------|--------|-----------|
| OEM battery saver | Kills service after screen-off | Disable battery optimization |
| AutoStart disabled (OEM) | Boot receiver doesn't fire | Enable AutoStart in system settings |
| Android 14+ foreground restrictions | Service must start while app visible | Service auto-starts from BOOT_COMPLETED (exempted) |
| Notification dismissed by user | Service may be killed on some OEMs | Notification is ongoing (non-dismissible on stock Android) |

## 5. Implementation Status
- **Phase 1-2 (BLE & Watchdog)**: COMPLETE.
- **Phase 3-4 (UI & Theme)**: COMPLETE. Dark slate + neon green theme, glassmorphism, landscape lock.
- **Phase 5 (Sensor Config)**: COMPLETE. BLE discovery with generic parser-based device list, position assignment with full names (Front Left), pair/delete, packet format filter.
- **Phase 6 (Alarms)**: COMPLETE. Threshold evaluation, snooze configurable, per-sensor mute, sound with fallback.
- **Phase 7 (History)**: COMPLETE. Persistent logging and Vico chart visualization.
- **Phase 8 (Settings)**: COMPLETE. Hub menu with 7 sub-pages, all DataStore-backed.
- **Phase 9 (Widget)**: COMPLETE. Home screen status showing latest reading.

## 6. Key Security & Performance
- **Permissions**: Bluetooth (`BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`), Location (`ACCESS_FINE_LOCATION`), and Foreground Service (`FOREGROUND_SERVICE_CONNECTED_DEVICE`).
- **Location**: Required for BLE scanning on Android 10-11; also required by many OEMs on Android 12+. The app checks location service state and shows a warning if off.
- **Battery**: Low-latency scan when actively monitoring; scan stops when sheet closes in discovery mode.
- **Rendering**: Dark slate reduces AMOLED power consumption; glassmorphism uses alpha blending (no blur for API 29+ compatibility).
