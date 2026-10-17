#!/usr/bin/env python3
"""NX TPMS ESP32 adapter - PC test tool (speaks the same protocol as the Android app).

  pip install pyserial
  python nx_host.py ports                       list serial ports
  python nx_host.py probe  [--port COM5]        handshake (auto-detects the ESP32 if --port is omitted)
  python nx_host.py scan   [--port COM5]        discover mode: list every BLE device that has manufacturer data
  python nx_host.py monitor --mac AA:BB:..,.. [--port COM5]   filter mode: live readings of your sensors
Add --raw to print every frame, --all in scan mode to include devices without manufacturer data.
"""
import argparse, os, select, sys, time

PROTO = 1


def checksum(s: bytes) -> int:
    c = 0
    for b in s:
        c ^= b
    return c


def frame(body: str) -> bytes:
    b = body.encode()
    return b"$" + b + b"*%02X\n" % checksum(b)


def unframe(line: bytes):
    """-> list of fields (first is 'NX') or None if the frame is invalid."""
    line = line.strip()
    if len(line) < 5 or line[:1] != b"$" or line[-3:-2] != b"*":
        return None
    try:
        cs = int(line[-2:], 16)
    except ValueError:
        return None
    body = line[1:-3]
    if checksum(body) != cs:
        return None
    f = body.decode("ascii", "replace").split(",")
    return f if f and f[0] == "NX" else None


class FdPort:
    """minimal serial-like wrapper around a file descriptor (used by the tests and by pyserial)."""
    def __init__(self, fd):
        self.fd, self.buf = fd, b""

    def write(self, data: bytes):
        os.write(self.fd, data)

    def readline(self, timeout: float):
        end = time.time() + timeout
        while True:
            i = self.buf.find(b"\n")
            if i >= 0:
                line, self.buf = self.buf[:i], self.buf[i + 1:]
                return line
            left = end - time.time()
            if left <= 0:
                return None
            r, _, _ = select.select([self.fd], [], [], left)
            if r:
                d = os.read(self.fd, 4096)
                if not d:
                    return None
                self.buf += d

    def close(self):
        os.close(self.fd)


class SerialPort:
    def __init__(self, name, baud=115200):
        import serial  # pip install pyserial
        self.s = serial.Serial(name, baud, timeout=0.2)
        self.s.dtr = False   # do not hold the ESP32 in reset / boot mode
        self.s.rts = False
        self.buf = b""

    def write(self, data):
        self.s.write(data)

    def readline(self, timeout):
        end = time.time() + timeout
        while True:
            i = self.buf.find(b"\n")
            if i >= 0:
                line, self.buf = self.buf[:i], self.buf[i + 1:]
                return line
            if time.time() >= end:
                return None
            self.buf += self.s.read(256)

    def close(self):
        self.s.close()


def handshake(port, tries=8, wait=0.7):
    """send HELLO until the ESP32 answers with an ID frame. returns fields or None."""
    for _ in range(tries):
        port.write(frame(f"NX,HELLO,{PROTO}"))
        end = time.time() + wait
        while time.time() < end:
            line = port.readline(max(0.05, end - time.time()))
            if line is None:
                break
            f = unframe(line)
            if f and f[1] == "ID" and f[2] == "NXTPMS-ESP32":
                return f
    return None


def configure(port, mode, throttle_ms, min_len, macs):
    port.write(frame(f"NX,CFG,{mode},{throttle_ms},{min_len},{';'.join(m.upper() for m in macs)}"))


def find_esp(baud=115200, only=None):
    from serial.tools import list_ports
    for p in list_ports.comports():
        if only and p.device.lower() != only.lower():
            continue
        try:
            port = SerialPort(p.device, baud)
        except Exception as e:
            print(f"  {p.device}: cannot open ({e})")
            continue
        print(f"  probing {p.device} ({p.description}) ...")
        idf = handshake(port)
        if idf:
            return port, p.device, idf
        port.close()
    return None, None, None


def pump(port, seconds, on_frame, raw=False):
    end = time.time() + seconds if seconds else None
    while end is None or time.time() < end:
        line = port.readline(0.5)
        if line is None:
            continue
        f = unframe(line)
        if raw:
            print("<<", line.decode("ascii", "replace").strip(), "" if f else "  [ignored: not a valid frame]")
        if f:
            on_frame(f)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("cmd", choices=["ports", "probe", "scan", "monitor"])
    ap.add_argument("--port")
    ap.add_argument("--baud", type=int, default=115200)
    ap.add_argument("--mac", default="")
    ap.add_argument("--seconds", type=float, default=0, help="stop after N seconds (default: until Ctrl+C)")
    ap.add_argument("--raw", action="store_true")
    ap.add_argument("--all", action="store_true", help="scan: also list devices without manufacturer data")
    a = ap.parse_args()

    if a.cmd == "ports":
        from serial.tools import list_ports
        for p in list_ports.comports():
            print(f"{p.device:10} {p.vid or 0:04X}:{p.pid or 0:04X}  {p.description}")
        return

    port, name, idf = find_esp(a.baud, a.port)
    if not port:
        sys.exit("No NX TPMS ESP32 found (flash the firmware, check the cable / COM port / baud rate).")
    print(f"Connected on {name}: firmware {idf[3]}, protocol {idf[4]}, chip {idf[5]}")
    if a.cmd == "probe":
        return

    devices = {}

    def on_frame(f):
        if f[1] == "ADV" and len(f) >= 7:
            mac, rssi, cid, nm, hexd = f[2], int(f[3]), f[4], f[5], f[6]
            if a.cmd == "scan":
                new = mac not in devices
                devices[mac] = (rssi, cid, nm, hexd)
                if new:
                    print(f"{mac}  rssi {rssi:4}  cid {cid}  {len(hexd) // 2:3}B  {nm:16} {hexd[:48]}")
            else:
                print(f"{time.strftime('%H:%M:%S')} {mac} rssi {rssi} payload[{len(hexd) // 2}B] {hexd}")
        elif f[1] == "ACK":
            print("ESP32 accepted config:", ",".join(f[2:]))
        elif f[1] == "ERR":
            print("ESP32 error:", ",".join(f[2:]))
        elif f[1] == "HB" and not a.raw:
            pass

    try:
        if a.cmd == "scan":
            print("Discover mode - Ctrl+C to stop")
            configure(port, "D", 1500, -1 if a.all else 1, [])
        else:
            macs = [m for m in a.mac.split(",") if m]
            if not macs:
                sys.exit("monitor needs --mac AA:BB:CC:DD:EE:FF[,..]")
            print("Filter mode:", macs)
            configure(port, "F", 800, 0, macs)
        pump(port, a.seconds, on_frame, a.raw)
    except KeyboardInterrupt:
        pass
    finally:
        if a.cmd == "scan":
            print(f"\n{len(devices)} device(s) seen")
        port.close()


if __name__ == "__main__":
    main()
