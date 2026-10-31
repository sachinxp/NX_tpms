// NX TPMS - ESP32 BLE adapter
// ESP32-WROOM-32 listens for BLE advertisements (TPMS sensors) and forwards them to the
// Android head unit over the USB-serial bridge. Protocol: see nx_protocol.h
//
// Build: PlatformIO (platformio.ini in the parent folder) or Arduino IDE
//        (board "ESP32 Dev Module", any esp32 core 2.x or 3.x; uses the BLE library bundled with the core.
//        If it says "Sketch too big", set Tools > Partition Scheme > "Huge APP").

#include <Arduino.h>
#include <BLEDevice.h>
#include <BLEScan.h>
#include <BLEAdvertisedDevice.h>
#include "nx_protocol.h"

#define FW_VERSION   "1.0.3"
#define SERIAL_BAUD  115200
#ifndef LED_PIN
#define LED_PIN      2          // on-board LED of most ESP32 DevKit boards
#endif
#define HB_PERIOD_MS 2000
#define SEEN_SLOTS   64
#define MAX_PAYLOAD  96
#define MAX_NAME     24

struct AdvItem {
  uint8_t mac[6];
  int8_t  rssi;
  bool    hasCid;
  uint16_t cid;
  uint8_t len;
  uint8_t data[MAX_PAYLOAD];
  char    name[MAX_NAME];
};

struct Seen { uint8_t mac[6]; uint32_t lastMs; bool used; };

static QueueHandle_t     advQueue;
static SemaphoreHandle_t cfgMutex;
static nx::Config        cfg;                 // guarded by cfgMutex
static volatile bool     configured = false;
static volatile uint32_t forwarded  = 0;
static Seen              seen[SEEN_SLOTS];
static char              lineBuf[nx::MAX_LINE];
static size_t            lineLen = 0;
static uint32_t          lastHb = 0, lastClear = 0, ledOffAt = 0;

static void sendBody(const std::string& body) {
  std::string f = nx::frame(body);
  Serial.write((const uint8_t*)f.data(), f.size());
}

static void sendId() {
  char b[96];
  snprintf(b, sizeof b, "NX,ID,NXTPMS-ESP32,%s,%d,%012llX", FW_VERSION, nx::PROTO_VERSION,
           (unsigned long long)ESP.getEfuseMac());
  sendBody(b);
}

// true = this advert may be forwarded now (per-MAC rate limit). Called with cfgMutex held.
static bool throttleOk(const uint8_t* mac, uint32_t now, uint32_t throttleMs) {
  int freeIdx = -1, oldest = 0;
  for (int i = 0; i < SEEN_SLOTS; i++) {
    if (!seen[i].used) { if (freeIdx < 0) freeIdx = i; continue; }
    if (memcmp(seen[i].mac, mac, 6) == 0) {
      if (now - seen[i].lastMs < throttleMs) return false;
      seen[i].lastMs = now;
      return true;
    }
    if (now - seen[i].lastMs > now - seen[oldest].lastMs) oldest = i;
  }
  int slot = freeIdx >= 0 ? freeIdx : oldest;
  memcpy(seen[slot].mac, mac, 6);
  seen[slot].lastMs = now;
  seen[slot].used = true;
  return true;
}

class AdvCallbacks : public BLEAdvertisedDeviceCallbacks {
  void onResult(BLEAdvertisedDevice dev) override {
    BLEAdvertisedDevice* d = &dev;
    if (!configured) return;
    nx::Mac mac;
    if (!nx::parse_mac(std::string(d->getAddress().toString().c_str()), mac)) return;

    auto mdr = d->getManufacturerData();           // [companyId lo, hi, payload...]
    std::string md(mdr.c_str(), mdr.length());
    bool hasCid = md.size() >= 2;
    uint16_t cid = hasCid ? (uint16_t)((uint8_t)md[0] | ((uint8_t)md[1] << 8)) : 0;
    size_t plen = hasCid ? md.size() - 2 : 0;
    if (plen > MAX_PAYLOAD) plen = MAX_PAYLOAD;

    if (xSemaphoreTake(cfgMutex, 0) != pdTRUE) return;
    bool ok = cfg.allows(mac);
    if (ok && cfg.mode == 'D') {
      if (cfg.minLen >= 0 && (int)plen < cfg.minLen) ok = false;
      if (cfg.minLen > 0 && !hasCid) ok = false;
    }
    if (ok) ok = throttleOk(mac.data(), millis(), cfg.throttleMs);
    xSemaphoreGive(cfgMutex);
    if (!ok) return;

    AdvItem it;
    memcpy(it.mac, mac.data(), 6);
    it.rssi = (int8_t)d->getRSSI();
    it.hasCid = hasCid;
    it.cid = cid;
    it.len = (uint8_t)plen;
    if (plen) memcpy(it.data, md.data() + 2, plen);
    memset(it.name, 0, sizeof it.name);
    if (d->haveName()) strncpy(it.name, d->getName().c_str(), MAX_NAME - 1);
    xQueueSend(advQueue, &it, 0);                   // never block the BLE task; drop if full
  }
};
static AdvCallbacks advCallbacks;
// BLEScan::start(0) blocks until the scan stops in some core versions (3.x) and returns at once in
// others (2.x). Run it in its own task so loop() / the serial link never wait for it.
static void scanTask(void*) {
  BLEScan* s = BLEDevice::getScan();
#if defined(ESP_ARDUINO_VERSION_MAJOR) && ESP_ARDUINO_VERSION_MAJOR >= 3
  s->start(0, false);
#else
  s->start(0, nullptr, false);
#endif
  vTaskDelete(nullptr);
}
static void startScanAsync() { xTaskCreate(scanTask, "nxscan", 4096, nullptr, 1, nullptr); }
#define NX_SCAN_START(s) startScanAsync()

static void restartScan(bool active) {
  BLEScan* scan = BLEDevice::getScan();
  scan->stop();
  scan->clearResults();
  scan->setActiveScan(active);                      // active scan = also receive names (discover mode)
  NX_SCAN_START(scan);                              // scan forever
}

static void handleLine(const char* line) {
  std::string body;
  if (!nx::unframe(line, body)) return;             // garbage / boot log / bad checksum: ignore
  std::vector<std::string> f = nx::split(body, ',');
  if (f.size() < 2 || f[0] != "NX") return;

  if (f[1] == "HELLO") {
    sendId();
  } else if (f[1] == "PING") {
    sendBody("NX,PONG");
  } else if (f[1] == "CFG") {
    nx::Config c;
    const char* err = "";
    if (!nx::parse_config(f, c, &err)) { sendBody(std::string("NX,ERR,CFG,") + err); return; }
    bool wasActive = false, nowActive = (c.mode == 'D');
    xSemaphoreTake(cfgMutex, portMAX_DELAY);
    wasActive = (cfg.mode == 'D');
    cfg = c;
    memset(seen, 0, sizeof seen);
    xSemaphoreGive(cfgMutex);
    configured = true;
    if (wasActive != nowActive) restartScan(nowActive);
    sendBody("NX,ACK,CFG," + std::to_string(c.macs.size()));
  } else {
    sendBody("NX,ERR,UNKNOWN");
  }
}

static void pumpSerial() {
  while (Serial.available()) {
    int ch = Serial.read();
    if (ch < 0) break;
    if (ch == '\n') {
      lineBuf[lineLen] = 0;
      if (lineLen) handleLine(lineBuf);
      lineLen = 0;
    } else if (ch != '\r') {
      if (lineLen < sizeof(lineBuf) - 1) lineBuf[lineLen++] = (char)ch;
      else lineLen = 0;                             // overlong line: drop
    }
  }
}

static void pumpAdv() {
  AdvItem it;
  for (int n = 0; n < 8 && xQueueReceive(advQueue, &it, 0) == pdTRUE; n++) {
    nx::Mac mac;
    memcpy(mac.data(), it.mac, 6);
    sendBody(nx::adv_body(mac, it.rssi, it.hasCid, it.cid, it.name, it.data, it.len));
    forwarded++;
    digitalWrite(LED_PIN, HIGH);
    ledOffAt = millis() + 40;
  }
}

#define DBG(msg) do { Serial.print("NXDBG "); Serial.println(msg); Serial.flush(); } while (0)

void setup() {
  Serial.begin(SERIAL_BAUD);
  delay(300);
  DBG("setup start fw " FW_VERSION);
  pinMode(LED_PIN, OUTPUT);
  digitalWrite(LED_PIN, HIGH);                      // LED on while starting up
  advQueue = xQueueCreate(32, sizeof(AdvItem));
  cfgMutex = xSemaphoreCreateMutex();
  memset(seen, 0, sizeof seen);
  DBG("ble init...");
  BLEDevice::init("");
  DBG("ble init ok");
  BLEScan* scan = BLEDevice::getScan();
  scan->setAdvertisedDeviceCallbacks(&advCallbacks, true, true);   // true = also repeated adverts
  scan->setInterval(100);
  scan->setWindow(99);
  scan->setActiveScan(false);
  DBG("scan start...");
  NX_SCAN_START(scan);
  DBG("scan started");
  digitalWrite(LED_PIN, LOW);
  sendId();                                         // announce ourselves without waiting for HELLO
}

void loop() {
  pumpSerial();
  pumpAdv();
  uint32_t now = millis();
  if (ledOffAt && (int32_t)(now - ledOffAt) >= 0) { digitalWrite(LED_PIN, LOW); ledOffAt = 0; }
  if (now - lastHb >= HB_PERIOD_MS) {
    lastHb = now;
    char b[80];
    snprintf(b, sizeof b, "NX,HB,%lu,%lu,%d,%c", (unsigned long)(now / 1000),
             (unsigned long)forwarded, configured ? 1 : 0, configured ? cfg.mode : '-');
    sendBody(b);
  }
  if (now - lastClear > 30000) {                    // keep NimBLE's result cache small
    lastClear = now;
    BLEDevice::getScan()->clearResults();
  }
  delay(2);
}
