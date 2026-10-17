#include "../NxTpmsEsp32/nx_protocol.h"
#include <cassert>
#include <fstream>
#include <iostream>
using namespace nx;
#define CHECK(c) do { if(!(c)) { std::cerr << "FAIL line " << __LINE__ << ": " #c "\n"; return 1; } } while(0)

int main(int argc, char** argv) {
  // golden vectors shared with the Python and Kotlin tests: "<body>|<CS>"
  if (argc > 1) {
    std::ifstream f(argv[1]); std::string l; int n = 0;
    while (std::getline(f, l)) {
      if (l.empty() || l[0] == '#') continue;
      auto bar = l.rfind('|');
      std::string body = l.substr(0, bar), cs = l.substr(bar + 1);
      std::string fr = frame(body);
      CHECK(fr == "$" + body + "*" + cs + "\n");
      std::string back; CHECK(unframe(fr.c_str(), back)); CHECK(back == body); n++;
    }
    std::cout << "golden vectors ok: " << n << "\n";
  }
  // corrupt frames are rejected
  std::string b;
  CHECK(!unframe("$NX,PING*00", b));
  CHECK(!unframe("NX,PING*00", b));
  CHECK(!unframe("$NX,PING*0", b));
  CHECK(!unframe("$NX,PING*ZZ", b));
  CHECK(unframe(frame("NX,PING").c_str(), b) && b == "NX,PING");
  // config
  const char* err = nullptr; Config c;
  auto f = split("NX,CFG,F,800,0,AA:BB:CC:DD:EE:01;aa:bb:cc:dd:ee:02", ',');
  CHECK(parse_config(f, c, &err)); CHECK(c.mode == 'F' && c.throttleMs == 800 && c.macs.size() == 2);
  Mac m1; CHECK(parse_mac("AA:BB:CC:DD:EE:02", m1)); CHECK(c.allows(m1));
  Mac m3; CHECK(parse_mac("AA:BB:CC:DD:EE:03", m3)); CHECK(!c.allows(m3));
  CHECK(parse_config(split("NX,CFG,D,1500,-1,", ','), c, &err)); CHECK(c.mode == 'D' && c.minLen == -1 && c.allows(m3));
  CHECK(!parse_config(split("NX,CFG,X,1,0,", ','), c, &err) && std::string(err) == "mode");
  CHECK(!parse_config(split("NX,CFG,F,1,0,AA:BB", ','), c, &err) && std::string(err) == "mac");
  CHECK(!parse_config(split("NX,CFG,F,abc,0,", ','), c, &err) && std::string(err) == "throttle");
  CHECK(!parse_config(split("NX,CFG,F,1,0", ','), c, &err) && std::string(err) == "fields");
  // adv
  uint8_t p[] = {0x01, 0xAB, 0xFF};
  std::string ab = adv_body(m1, -67, true, 0x004C, "Te,st*", p, 3);
  CHECK(ab == "NX,ADV,AA:BB:CC:DD:EE:02,-67,004C,Te_st_,01ABFF");
  CHECK(adv_body(m1, -90, false, 0, "", nullptr, 0) == "NX,ADV,AA:BB:CC:DD:EE:02,-90,0000,,");
  std::cout << "protocol tests ok\n";
  return 0;
}
