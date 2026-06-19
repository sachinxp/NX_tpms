# Treel TPMS Android Application

Native Android application for real-time Tyre Pressure Monitoring System (TPMS) using BLE sensors.

## Key Features
- **Real-time Monitoring**: Continuous BLE scanning for tyre pressure and temperature data.
- **Intelligent Alarms**: Visual and audible alerts for high/low pressure, high temperature, and dead sensors. Per-sensor mute available.
- **Dead Sensor Detection**: Automatically detects and alerts when a sensor signal is lost (Stale/Dead thresholds configurable).
- **Landscape-Only Dashboard**: Futuristic digital cockpit with realistic car PNG, glassmorphism panels, neon accents.
- **Settings Hub**: Dedicated pages for alarm thresholds, sensor management, vehicle profiles, BLE packet config, timeouts, and CSV export.
- **Multiple Profiles**: Support for multiple vehicle configurations.
- **History & Trends**: Persistent logging with Vico chart visualization and reading list.
- **BLE Discovery**: Scan with parser-based filtering (shows only decodable sensors), compact single-line device list with name, address, and pressure. Debug panel with scan/location/permissions status.
- **Background Engine**: Foreground service ensures monitoring continues even when the app is backgrounded or the device is locked.
- **Boot Auto-Start**: Automatically resumes monitoring after device reboot.
- **Home Screen Widget**: Quick-glance status of the latest sensor reading.

## Theme
- **Background**: Dark slate (`#1A1A2E`)
- **Primary**: Neon green (`#39FF14`) — text, borders, active indicators
- **Secondary**: Neon cyan (`#00FFFF`) — pair buttons, temp values
- **Panels**: Glassmorphism (`#22FFFFFF` translucent white, rounded corners)
- **Status**: Green (nominal), Yellow (stale/warning), Red (alarm/critical)
- **Typography**: Monospace throughout

## Tech Stack
- **Language**: Kotlin 2.1.0
- **UI**: Jetpack Compose (Material 3, Vico 1.15.0 charts)
- **DI**: Hilt 2.54
- **Database**: Room 2.6.1 (SQLite)
- **Preferences**: AndroidX DataStore 1.1.1
- **BLE**: Native Android BluetoothLeScanner

## Setup Instructions
1. Clone the repository.
2. Open in Android Studio (Ladybug or newer recommended).
3. Ensure you have a device running Android 10 (API 29) or higher.
4. Grant **Bluetooth** and **Location** permissions on first launch.
5. **Enable Location services** (required for BLE scanning on Android 10-11 and many OEMs on Android 12+).
6. **Enable Bluetooth** on your device.

### Auto-Start & Background Operation
The app uses a foreground service for background monitoring. For reliable operation:

1. **Disable Battery Optimization**:
   - Settings → Apps → Treel TPMS → Battery → "Unrestricted" (or "No restrictions")

2. **Enable AutoStart** (required on Xiaomi, Huawei, OPPO, vivo, and other OEM devices):
   - Settings → Apps → Treel TPMS → AutoStart → Enable
   - Search for "AutoStart" or "Manage apps" in system settings if not found

3. **Location must stay ON** while the app is actively scanning/paired with sensors.

## Architecture
See [ARCHITECTURE.md](ARCHITECTURE.md) for detailed technical specifications, including:
- Core layers & data flows
- Theme & color schema
- Background service details
- BLE discovery & pairing flow
- Implementation status

## Roadmap
- [x] Phase 1: BLE Core Engine
- [x] Phase 2: Dead Sensor Logic
- [x] Phase 3: Dashboard UI & Theme
- [x] Phase 4: Animation System
- [x] Phase 5: Sensor Config & Assignment
- [x] Phase 6: Alarm Engine & Snooze
- [x] Phase 7: Persistent History
- [x] Phase 8: Settings & Profiles
- [x] Phase 9: Home Screen Widget & CSV Export
- [ ] Phase 10: Background reliability enhancements (battery optimization guidance, auto-start setup)
