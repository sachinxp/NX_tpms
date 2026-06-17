# TPMS TREEL - Technical Architecture (v1.3.0)

## 1. System Overview
TPMS TREEL is a real-time tyre pressure and temperature monitoring application. It utilizes a Foreground Service to maintain a persistent BLE connection with "TREEL" sensors, ensuring constant safety monitoring even when the application is backgrounded.

## 2. Core Layers

### UI Layer (Jetpack Compose)
- **DashboardScreen**: Locked landscape 35/65 split between car diagram and tyre cards. No bottom nav bar — Settings and History accessible via top-right icons.
- **TyreCard**: Glassmorphism card (translucent white `#22FFFFFF` over dark slate `#1A1A2E`) with dual-unit display (PSI+BAR, °C+°F), StatusArc semi-circular gauge, TireIcon, and pulsing border glow.
- **CarDiagramZone**: Canvas-drawn SUV silhouette with neon connecting bezier curves and pulsing tire markers.
- **Settings**: Hub menu with dedicated sub-pages (Alarm Thresholds, Sensor Management, Vehicle Profiles, Packet Format, Sensor Timeouts, Export Logs).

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
- **BleMonitorService**: Orchestrates scanning, parsing, alarm evaluation, and notifications.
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

## 4. Implementation Status
- **Phase 1-2 (BLE & Watchdog)**: COMPLETE.
- **Phase 3-4 (UI & Theme)**: COMPLETE. Dark slate + neon green theme, glassmorphism, landscape lock.
- **Phase 5 (Sensor Config)**: COMPLETE. BLE discovery, position assignment, pair/delete.
- **Phase 6 (Alarms)**: COMPLETE. Threshold evaluation, snooze configurable, per-sensor mute, sound with fallback.
- **Phase 7 (History)**: COMPLETE. Persistent logging and Vico chart visualization.
- **Phase 8 (Settings)**: COMPLETE. Hub menu with 6 sub-pages, all DataStore-backed.
- **Phase 9 (Widget)**: COMPLETE. Home screen status showing latest reading.

## 5. Key Security & Performance
- **Permissions**: Bluetooth, Location (for scan), and Foreground Service Connected Device type.
- **Battery**: Low-latency scan when screen is on; background optimization requested.
- **Rendering**: Dark slate reduces AMOLED power consumption; glassmorphism uses alpha blending (no blur for API 29+ compatibility).
