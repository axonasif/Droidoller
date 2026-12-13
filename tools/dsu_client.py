#!/usr/bin/env python3
"""Inspect a DSU 1001 controller stream with no third-party Python packages."""
import argparse
import json
import secrets
import socket
import struct
import sys
import time
import zlib

VERSION = 1001
VERSION_REQUEST = 0x100000
PORTS_REQUEST = 0x100001
PAD_REQUEST = 0x100002
BUTTONS = (
    ("left", "down", "right", "up", "plus", "r3", "l3", "minus"),
    ("west", "south", "east", "north", "r", "l", "zr", "zl"),
)
PRESSURES = BUTTONS[0][:4] + BUTTONS[1]
HEADER = struct.Struct("<4sHHIII")


def request(client_id, message, body=b""):
    packet = bytearray(HEADER.pack(b"DSUC", VERSION, 4 + len(body), 0, client_id, message) + body)
    struct.pack_into("<I", packet, 8, zlib.crc32(packet))
    return packet


def unpack(packet):
    if len(packet) < HEADER.size:
        raise ValueError("Short packet")
    magic, version, length, checksum, server_id, message = HEADER.unpack_from(packet)
    if magic != b"DSUS" or not 1 <= version <= VERSION:
        raise ValueError("Invalid DSUS header")
    if length + 16 != len(packet):
        raise ValueError("Wrong packet length")
    if zlib.crc32(packet[:8] + b"\x00" * 4 + packet[12:]) != checksum:
        raise ValueError("Invalid checksum")
    return server_id, message, packet[HEADER.size:]


def slot_info(body):
    if len(body) < 12:
        raise ValueError("Invalid slot reply")
    return {
        "slot": body[0],
        "status": body[1],
        "model": body[2],
        "connection": body[3],
        "mac": body[4:10].hex(":"),
        "battery": body[10],
    }


def unpack_pad(body):
    if len(body) != 80:
        raise ValueError("Invalid controller data size")
    pressed = [
        name for offset, names in enumerate(BUTTONS)
        for bit, name in enumerate(names) if body[16 + offset] & (1 << (7 - bit))
    ]
    pressed += [name for offset, name in ((18, "home"), (19, "touch_click")) if body[offset]]
    timestamp, *motion = struct.unpack_from("<Q6f", body, 48)
    raw_axes = dict(zip(("lx", "ly", "rx", "ry"), body[20:24]))
    return {
        **slot_info(body), "connected": bool(body[11]),
        "counter": struct.unpack_from("<I", body, 12)[0],
        "buttons": pressed, "raw_axes": raw_axes,
        "axes": {key: round((value - 128) / (128 if value < 128 else 127), 4)
                 for key, value in raw_axes.items()},
        "pressure": dict(zip(PRESSURES, body[24:36])),
        "motion_us": timestamp, "acceleration_g": motion[:3], "gyro_deg_s": motion[3:],
    }


class Timing:
    def __init__(self):
        self.samples = 0
        self.last_time = self.first_time = None
        self.last_counter = None
        self.first_counter = None
        self.gaps = self.reordered = self.duplicates = 0
        self.mean_interval = self.interval_m2 = self.max_interval = 0.0

    def add(self, counter, now):
        if self.samples == 0:
            self.first_time = now
            self.first_counter = self.last_counter = counter
        else:
            delta = (counter - self.last_counter) & 0xFFFFFFFF
            if delta == 0:
                self.duplicates += 1
            elif delta >= 0x80000000:
                self.reordered += 1
            else:
                self.gaps += delta - 1
                self.last_counter = counter
            interval = (now - self.last_time) * 1000
            self.max_interval = max(self.max_interval, interval)
            difference = interval - self.mean_interval
            self.mean_interval += difference / self.samples
            self.interval_m2 += difference * (interval - self.mean_interval)
        self.samples += 1
        self.last_time = now

    def report(self):
        elapsed = self.last_time - self.first_time if self.samples > 1 else 0.0
        return {
            "packets": self.samples, "packet_hz": (self.samples - 1) / elapsed if elapsed > 0 else 0.0,
            "mean_interarrival_ms": self.mean_interval, "jitter_stddev_ms":
                (self.interval_m2 / (self.samples - 1)) ** .5 if self.samples > 1 else 0.0,
            "max_interarrival_ms": self.max_interval, "counter_gaps": self.gaps,
            "reordered": self.reordered, "duplicates": self.duplicates,
            "first_counter": self.first_counter, "last_counter": self.last_counter,
        }


def inspect(args):
    client_id = secrets.randbits(32)
    errors = 0
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as udp:
        udp.connect((args.host, args.port))

        def read():
            nonlocal errors
            try:
                return unpack(udp.recv(512))
            except ValueError:
                errors += 1
                return None

        versions, ports = None, {}
        for _ in range(3):
            udp.send(request(client_id, VERSION_REQUEST))
            udp.send(request(client_id, PORTS_REQUEST, struct.pack("<i4B", 4, 0, 1, 2, 3)))
            deadline = time.monotonic() + .5
            while (remaining := deadline - time.monotonic()) > 0 and (versions is None or len(ports) < 4):
                udp.settimeout(remaining)
                try:
                    result = read()
                except TimeoutError:
                    break
                if result is None:
                    continue
                _, kind, payload = result
                if kind == VERSION_REQUEST and len(payload) == 2:
                    versions = struct.unpack("<H", payload)[0]
                elif kind == PORTS_REQUEST and len(payload) == 12:
                    info = slot_info(payload)
                    ports[info["slot"]] = info
            if args.slot in ports and versions is not None:
                break

        if not args.json:
            print(f"DSU {versions if versions is not None else 'version unavailable'} · {args.host}:{args.port}")
            for slot, details in sorted(ports.items()):
                print(f"Slot {slot}: {'connected' if details['status'] == 2 else 'inactive'} · {details['mac']}")
            if args.slot not in ports:
                print("Discovery did not report the slot. Trying slot registration directly.")

        timing = Timing()
        latest = None
        identity = None
        start = time.monotonic()
        next_registration = next_sample = start
        end = start + args.duration
        registration = request(client_id, PAD_REQUEST, struct.pack("<BB6s", 1, args.slot, b""))
        while (now := time.monotonic()) < end:
            if now >= next_registration:
                udp.send(registration)
                next_registration = now + 1
            udp.settimeout(min(end, next_registration) - now)
            try:
                result = read()
            except TimeoutError:
                continue
            if result is None:
                continue
            server_id, kind, body = result
            if kind != PAD_REQUEST:
                continue
            try:
                pad = unpack_pad(body)
            except ValueError:
                errors += 1
                continue
            if pad["slot"] != args.slot:
                continue
            now = time.monotonic()
            timing.add(pad["counter"], now)
            latest, identity = pad, server_id
            if not args.json and now >= next_sample:
                next_sample = now + .5
                p = pad["pressure"]
                print(f"#{pad['counter']:>8} {','.join(pad['buttons']) or 'neutral':24} "
                      f"axes={tuple(pad['raw_axes'].values())} ZL/ZR={p['zl']}/{p['zr']} "
                      f"g={tuple(round(v, 2) for v in pad['acceleration_g'])} "
                      f"gyro={tuple(round(v, 2) for v in pad['gyro_deg_s'])} t={pad['motion_us']}µs")

    report = timing.report()
    report.update({"host": args.host, "port": args.port, "slot": args.slot, "version": versions,
                   "slots": list(ports.values()), "server_id": identity, "invalid_packets": errors, "last_state": latest})
    if args.json:
        print(json.dumps(report, indent=2))
    else:
        print(f"{report['packets']} packets · {report['packet_hz']:.2f} Hz · "
              f"{report['jitter_stddev_ms']:.3f} ms inter-arrival jitter (standard deviation) · "
              f"{report['counter_gaps']} counter gaps · {report['reordered']} reordered · "
              f"{report['duplicates']} duplicate · {errors} invalid")
        print("These figures describe UDP arrivals, not touchscreen-to-game latency.")
    return 0 if timing.samples else 1


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", required=True, help="Server IPv4 address or hostname")
    parser.add_argument("--port", type=int, default=26760)
    parser.add_argument("--slot", type=int, default=0)
    parser.add_argument("--duration", type=float, default=10, help="Seconds to stream after discovery")
    parser.add_argument("--json", action="store_true", help="Print one JSON report")
    args = parser.parse_args()
    if not 1 <= args.port <= 65535 or not 0 <= args.slot <= 3 or not 0 < args.duration <= 3600:
        parser.error("port must be 1–65535, slot 0–3 and duration greater than 0 through 3600 seconds")
    try:
        return inspect(args)
    except (OSError, KeyboardInterrupt) as error:
        print(f"DSU connection interrupted: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
