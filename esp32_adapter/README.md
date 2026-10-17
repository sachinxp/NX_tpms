# NX TPMS - ESP32 BLE adapter

Android head units without Bluetooth can use an **ESP32-WROOM-32** as a BLE adapter: the ESP32 listens
for the TPMS sensors' BLE adverts, filters them and sends them to the app over the USB-serial cable.
The app keeps doing the parsing (PacketParser, alarms, history), so packet offsets etc. are still
configured in the app.

```
TPMS sensors --BLE--> ESP32 --USB serial (115200 8N1)--> Android app (UsbEspLink) --> same pipeline as native BLE
```

App behaviour: USB-serial adapter found + handshake OK -> use it (native scan is stopped).
Otherwise -> native Bluetooth if the device has it. The USB bus is re-checked every 3 s, so plugging the
ESP32 in later switches over automatically; unplugging switches back.

## 1. Flash the ESP32
**PlatformIO (VS Code):** open this folder, `pio run -t upload`.
**Arduino IDE:** board *ESP32 Dev Module*, esp32 core **2.0.x**, library *NimBLE-Arduino* **1.4.x**;
open `NxTpmsEsp32/NxTpmsEsp32.ino` (keep `nx_protocol.h` next to it) and upload.
The on-board LED (GPIO2) blinks for every forwarded advert.

## 2. Test from the PC (before touching the app)
```
pip install pyserial
python tools/nx_host.py ports                         # find the COM port
python tools/nx_host.py probe                         # handshake -> prints firmware version + chip id
python tools/nx_host.py scan                          # discover mode: lists BLE devices with manufacturer data
python tools/nx_host.py monitor --mac AA:BB:CC:DD:EE:01,AA:BB:CC:DD:EE:02   # your sensors, live payloads
```
`--raw` prints every frame, `--port COM5` skips auto-detection. Close Serial Monitor / the app first -
only one program can hold the COM port.

Offline self-tests (no hardware): `python tools/test_tools.py` (PC tool vs simulated ESP32) and
`g++ -std=c++17 -o t test/test_protocol.cpp && ./t test/protocol_vectors.txt` (firmware protocol code).

## 3. Protocol v1
One ASCII line per frame: `$<body>*<CS>\n`, body = comma separated fields starting with `NX`,
CS = XOR of all body bytes as 2 upper-case hex digits. Anything else on the line (boot log) is ignored.

| Direction | Frame | Meaning |
|---|---|---|
| app -> ESP | `NX,HELLO,1` | handshake request (repeated until answered) |
| ESP -> app | `NX,ID,NXTPMS-ESP32,<fw>,<proto>,<chipId>` | handshake answer |
| app -> ESP | `NX,CFG,<F\|D>,<throttleMs>,<minLen>,<MAC;MAC;..>` | configuration |
| ESP -> app | `NX,ACK,CFG,<n>` / `NX,ERR,CFG,<reason>` | config result |
| ESP -> app | `NX,HB,<uptimeSec>,<forwarded>,<configured 0\|1>,<mode>` | heartbeat every 2 s |
| ESP -> app | `NX,ADV,<MAC>,<rssi>,<companyIdHex4>,<name>,<payloadHex>` | one advertisement |
| both | `NX,PING` / `NX,PONG` | optional |

* Mode **F** (filter): only adverts from the listed MACs, at most one per `throttleMs` per sensor.
* Mode **D** (discover, used by the scan screen): every device with >= `minLen` payload bytes
  (`-1` = all devices, even without manufacturer data), active scan so names are included.
* `payloadHex` = first manufacturer-specific block **without** the 2-byte company id - exactly what
  Android's `ScanRecord.manufacturerSpecificData.valueAt(0)` returns, so PacketParser works unchanged.
* `configured=0` in a heartbeat means the ESP32 rebooted; the app then re-sends the config.
* No frame for 6.5 s = link lost; the app closes the port and starts searching again.
