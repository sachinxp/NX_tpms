// NX TPMS <-> ESP32 serial protocol (v1). Header-only, no Arduino dependencies,
// so it can be unit-tested on a PC (see test/test_protocol.cpp).
//
// Frame (ASCII, one per line):   $<body>*<CS>\n
//   body : comma separated fields, first field is always "NX"
//   CS   : 2 hex digits (upper case) = XOR of every byte of <body>
//
// Host -> ESP32                                   ESP32 -> Host
//   NX,HELLO,<protoVer>                             NX,ID,NXTPMS-ESP32,<fw>,<protoVer>,<chipId>
//   NX,CFG,<F|D>,<throttleMs>,<minLen>,<macs>       NX,ACK,CFG,<macCount>   |  NX,ERR,CFG,<reason>
//   NX,PING                                         NX,PONG
//                                                   NX,HB,<uptimeSec>,<forwarded>,<configured 0|1>,<mode F|D|->
//                                                   NX,ADV,<MAC>,<rssi>,<companyIdHex4>,<name>,<payloadHex>
//
//   mode F = filter: forward only adverts from the MACs in <macs> (';' separated, AA:BB:CC:DD:EE:FF)
//   mode D = discover: forward every device that has >= minLen bytes of manufacturer data
//            (minLen -1 = forward every device, even without manufacturer data)
//   payloadHex = first manufacturer-specific data block WITHOUT the 2-byte company id,
//                i.e. exactly what Android's ScanRecord.manufacturerSpecificData.valueAt(0) returns.
#pragma once
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <stdlib.h>
#include <string>
#include <vector>
#include <array>

namespace nx {

constexpr int PROTO_VERSION = 1;
constexpr size_t MAX_LINE = 512;
constexpr size_t MAX_MACS = 16;

inline uint8_t checksum(const char* s, size_t n) {
  uint8_t c = 0;
  for (size_t i = 0; i < n; i++) c ^= (uint8_t)s[i];
  return c;
}

inline std::string frame(const std::string& body) {
  char tail[8];
  snprintf(tail, sizeof tail, "*%02X\n", checksum(body.data(), body.size()));
  return "$" + body + tail;
}

inline int hexval(char c) {
  if (c >= '0' && c <= '9') return c - '0';
  if (c >= 'A' && c <= 'F') return c - 'A' + 10;
  if (c >= 'a' && c <= 'f') return c - 'a' + 10;
  return -1;
}

// line: one received line, CR/LF optional. Returns true and the body if framing + checksum are valid.
inline bool unframe(const char* line, std::string& body) {
  size_t n = strlen(line);
  while (n && (line[n - 1] == '\r' || line[n - 1] == '\n')) n--;
  if (n < 5 || line[0] != '$' || line[n - 3] != '*') return false;
  int hi = hexval(line[n - 2]), lo = hexval(line[n - 1]);
  if (hi < 0 || lo < 0) return false;
  size_t blen = n - 4;
  if (checksum(line + 1, blen) != (uint8_t)((hi << 4) | lo)) return false;
  body.assign(line + 1, blen);
  return true;
}

inline std::vector<std::string> split(const std::string& s, char sep) {
  std::vector<std::string> out;
  size_t start = 0;
  for (;;) {
    size_t p = s.find(sep, start);
    if (p == std::string::npos) { out.push_back(s.substr(start)); break; }
    out.push_back(s.substr(start, p - start));
    start = p + 1;
  }
  return out;
}

// replace characters that would break the framing / are not printable
inline std::string sanitize(const std::string& s) {
  std::string o = s;
  for (auto& ch : o) {
    unsigned char u = (unsigned char)ch;
    if (u < 0x20 || u > 0x7E || ch == ',' || ch == '*' || ch == '$' || ch == ';') ch = '_';
  }
  return o;
}

inline std::string hex(const uint8_t* d, size_t n) {
  static const char* H = "0123456789ABCDEF";
  std::string o;
  o.reserve(n * 2);
  for (size_t i = 0; i < n; i++) { o += H[d[i] >> 4]; o += H[d[i] & 15]; }
  return o;
}

typedef std::array<uint8_t, 6> Mac;

// "aa:bb:cc:dd:ee:ff" (any case) -> bytes in display order
inline bool parse_mac(const std::string& s, Mac& out) {
  if (s.size() != 17) return false;
  for (int i = 0; i < 6; i++) {
    int hi = hexval(s[i * 3]), lo = hexval(s[i * 3 + 1]);
    if (hi < 0 || lo < 0) return false;
    if (i < 5 && s[i * 3 + 2] != ':') return false;
    out[i] = (uint8_t)((hi << 4) | lo);
  }
  return true;
}

inline std::string fmt_mac(const Mac& m) {
  char b[20];
  snprintf(b, sizeof b, "%02X:%02X:%02X:%02X:%02X:%02X", m[0], m[1], m[2], m[3], m[4], m[5]);
  return b;
}

struct Config {
  char mode = 'F';
  uint32_t throttleMs = 1000;
  int minLen = 0;
  std::vector<Mac> macs;

  bool allows(const Mac& m) const {
    if (mode == 'D') return true;
    for (const auto& x : macs) if (x == m) return true;
    return false;
  }
};

// fields = split(body): ["NX","CFG",mode,throttleMs,minLen,macs]
inline bool parse_config(const std::vector<std::string>& f, Config& out, const char** err) {
  static const char* E_FIELDS = "fields";
  if (f.size() != 6) { *err = E_FIELDS; return false; }
  if (f[2] != "F" && f[2] != "D") { *err = "mode"; return false; }
  char* end = nullptr;
  long thr = strtol(f[3].c_str(), &end, 10);
  if (f[3].empty() || *end || thr < 0 || thr > 600000) { *err = "throttle"; return false; }
  long minLen = strtol(f[4].c_str(), &end, 10);
  if (f[4].empty() || *end || minLen < -1 || minLen > 255) { *err = "minlen"; return false; }
  Config c;
  c.mode = f[2][0];
  c.throttleMs = (uint32_t)thr;
  c.minLen = (int)minLen;
  if (!f[5].empty()) {
    for (const auto& ms : split(f[5], ';')) {
      Mac m;
      if (!parse_mac(ms, m)) { *err = "mac"; return false; }
      if (c.macs.size() >= MAX_MACS) { *err = "too_many_macs"; return false; }
      c.macs.push_back(m);
    }
  }
  out = c;
  return true;
}

inline std::string adv_body(const Mac& mac, int rssi, bool hasCid, uint16_t cid,
                            const std::string& name, const uint8_t* payload, size_t len) {
  char head[48];
  snprintf(head, sizeof head, "NX,ADV,%s,%d,%04X,", fmt_mac(mac).c_str(), rssi, hasCid ? cid : 0);
  return std::string(head) + sanitize(name) + "," + hex(payload, len);
}

}  // namespace nx
