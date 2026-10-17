"""Software ESP32 (protocol emulator) used to test nx_host.py and the protocol without hardware."""
import os, random, select, time
from nx_host import frame, unframe

FW = "1.0.0-sim"


class EspSim:
    def __init__(self, fd, boot_noise=True):
        self.fd, self.buf = fd, b""
        self.cfg = None
        self.t0 = time.time()
        self.forwarded = 0
        self.last_hb = 0
        self.last_adv = {}
        self.devices = [  # mac, name, company id, payload
            ("AA:BB:CC:DD:EE:01", "", 0x0000, bytes(range(1, 26))),
            ("AA:BB:CC:DD:EE:02", "", 0x0000, bytes(range(30, 55))),
            ("11:22:33:44:55:66", "Headset", 0x004C, b"\x10\x05\x01"),
            ("DE:AD:BE:EF:00:01", "NoMfg", None, b""),
        ]
        if boot_noise:
            os.write(fd, b"ets Jun  8 2016 00:22:57\r\nrst:0x1 (POWERON_RESET)\r\n")

    def send(self, body):
        os.write(self.fd, frame(body))

    def step(self):
        r, _, _ = select.select([self.fd], [], [], 0.02)
        if r:
            self.buf += os.read(self.fd, 4096)
            while b"\n" in self.buf:
                line, self.buf = self.buf.split(b"\n", 1)
                self.handle(line)
        now = time.time()
        if now - self.last_hb >= 0.5:  # faster than real firmware (2 s) to keep tests short
            self.last_hb = now
            self.send(f"NX,HB,{int(now - self.t0)},{self.forwarded},{1 if self.cfg else 0},{self.cfg['mode'] if self.cfg else '-'}")
        if self.cfg:
            for mac, name, cid, payload in self.devices:
                f = self.cfg
                if f["mode"] == "F" and mac not in f["macs"]:
                    continue
                if f["mode"] == "D":
                    if f["minLen"] >= 0 and len(payload) < f["minLen"]:
                        continue
                    if f["minLen"] > 0 and cid is None:
                        continue
                if now - self.last_adv.get(mac, 0) < f["throttle"] / 1000.0:
                    continue
                self.last_adv[mac] = now
                self.forwarded += 1
                self.send(f"NX,ADV,{mac},{-60 - random.randint(0, 20)},{(cid or 0):04X},{name},{payload.hex().upper()}")

    def handle(self, line):
        f = unframe(line)
        if not f:
            return
        if f[1] == "HELLO":
            self.send(f"NX,ID,NXTPMS-ESP32,{FW},1,24A160F1B2C4")
        elif f[1] == "PING":
            self.send("NX,PONG")
        elif f[1] == "CFG":
            try:
                assert len(f) == 6 and f[2] in "FD"
                macs = [m.upper() for m in f[5].split(";") if m]
                self.cfg = dict(mode=f[2], throttle=int(f[3]), minLen=int(f[4]), macs=macs)
                self.last_adv.clear()
                self.send(f"NX,ACK,CFG,{len(macs)}")
            except Exception:
                self.send("NX,ERR,CFG,fields")
        else:
            self.send("NX,ERR,UNKNOWN")

    def reboot(self):
        self.cfg = None
