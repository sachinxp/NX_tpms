"""End-to-end test of the PC tool against the simulated ESP32 (pty = virtual serial port)."""
import os, pty, subprocess, sys, threading, time, tty
sys.path.insert(0, os.path.dirname(__file__))
import nx_host
from esp_sim import EspSim

def vectors():
    p = os.path.join(os.path.dirname(__file__), "..", "test", "protocol_vectors.txt")
    for l in open(p):
        if l.strip() and not l.startswith("#"):
            body, cs = l.rstrip("\n").rsplit("|", 1)
            yield body, cs

# 1. golden vectors (same file is checked by the C++ and Kotlin tests)
n = 0
for body, cs in vectors():
    assert nx_host.frame(body) == b"$" + body.encode() + b"*" + cs.encode() + b"\n", body
    assert nx_host.unframe(nx_host.frame(body)) == body.split(","), body
    n += 1
assert nx_host.unframe(b"$NX,PING*00") is None and nx_host.unframe(b"garbage") is None
print("python golden vectors ok:", n)

# 2. protocol conversation against the simulator
master, slave = pty.openpty()
tty.setraw(slave)
sim = EspSim(master)
stop = False
def run():
    while not stop:
        sim.step()
threading.Thread(target=run, daemon=True).start()

port = nx_host.FdPort(slave)
idf = nx_host.handshake(port, tries=3, wait=0.5)         # boot noise before the first frame must be ignored
assert idf and idf[2] == "NXTPMS-ESP32" and idf[4] == "1", idf
print("handshake ok:", idf)

def collect(seconds):
    got = []
    nx_host.pump(port, seconds, got.append)
    return got

# filter mode: only the 2 configured sensors, throttled
nx_host.configure(port, "F", 300, 0, ["aa:bb:cc:dd:ee:01", "AA:BB:CC:DD:EE:02"])
g = collect(1.5)
assert any(f[1] == "ACK" and f[3] == "2" for f in g), g
adv = [f for f in g if f[1] == "ADV"]
assert {f[2] for f in adv} == {"AA:BB:CC:DD:EE:01", "AA:BB:CC:DD:EE:02"}, adv
per = [f for f in adv if f[2].endswith("01")]
assert 3 <= len(per) <= 6, len(per)                       # 1.5 s / 300 ms throttle
assert len(adv[0][6]) == 50                               # 25-byte payload hex
print("filter mode ok:", len(adv), "adverts")

# discover mode, only devices with manufacturer data (minLen 1)
nx_host.configure(port, "D", 200, 1, [])
g = collect(1.0)
macs = {f[2] for f in g if f[1] == "ADV"}
assert "11:22:33:44:55:66" in macs and "DE:AD:BE:EF:00:01" not in macs, macs
# discover everything (minLen -1)
nx_host.configure(port, "D", 200, -1, [])
g = collect(1.0)
assert "DE:AD:BE:EF:00:01" in {f[2] for f in g if f[1] == "ADV"}
print("discover mode ok")

# bad config is rejected; ESP reboot is visible through HB configured=0
nx_host.configure(port, "X", 1, 0, [])
assert any(f[1] == "ERR" for f in collect(0.8))
sim.reboot()
assert any(f[1] == "HB" and f[4] == "0" for f in collect(1.2))
print("error + reboot detection ok")

# 3. the CLI itself (probe) against the simulator through a pty path
stop = True
print("ALL PYTHON TESTS PASSED")
