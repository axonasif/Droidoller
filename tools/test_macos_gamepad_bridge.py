"""Loopback verification for the Mac bridge, independent of macOS and the signed broker."""

import json
from pathlib import Path
import queue
import signal
import socket
import struct
import subprocess
import sys
import tempfile
import threading
import time
import unittest
import zlib

from macos_gamepad_bridge import decode_rumble


BRIDGE = Path(__file__).with_name("macos_gamepad_bridge.py")
IDENTITY = bytes.fromhex("000202020203040506076401")


def packet(kind, body):
    packet = bytearray(struct.pack("<4sHHIII", b"DSUS", 1001, 4 + len(body), 0, 42, kind) + body)
    struct.pack_into("<I", packet, 8, zlib.crc32(packet))
    return packet


def pad(counter):
    body = bytearray(IDENTITY + struct.pack("<I", counter) + bytes(64))
    body[16:24] = bytes([0x10, 0x20, 0, 0, 128, 255, 255, 128])
    body[34] = 127  # Right trigger pressure.
    return packet(0x100002, body)


BROKER = """#!/usr/bin/env python3
import json, sys

for line in sys.stdin:
    frame = json.loads(line)
    if 'East' in frame['buttons']:
        assert frame['dpad'] == ['DpadUp']
        assert frame['axes']['LeftStickY'] == -1
        assert frame['axes']['RightStickX'] == 1
        assert 0.49 <= frame['axes']['RightTrigger'] <= 0.50
        print(json.dumps({"kind":"RumbleCommand","type":"SetRumble","durationMilliseconds":75,
                          "intensities":{"lowFrequency":65535,"highFrequency":32896}}), flush=True)
        break
else:
    raise AssertionError("Missing DSU input")

for line in sys.stdin:
    frame = json.loads(line)
    if frame == {"buttons": [], "dpad": [], "axes": {}}:
        print("mock saw neutral after the phone timed out", flush=True)
        break
for _ in sys.stdin:
    pass
"""


class BridgeTest(unittest.TestCase):
    def test_explicit_rumble_stop_and_motor_clamping(self):
        self.assertEqual(decode_rumble({"kind": "RumbleCommand", "type": "StopRumble"}), ((0, 0), 0))
        self.assertEqual(decode_rumble({
            "kind": "RumbleCommand", "type": "SetRumble", "durationMilliseconds": 100_000,
            "intensities": {"lowFrequency": -10, "rightTrigger": 100_000},
        }), ((0, 255), 5))

    def test_udp_input_broker_feedback_and_disconnect_neutral(self):
        motor_packets = queue.Queue()

        def serve(server, stop):
            subscribed = set()
            counter = 0
            phone_stopped = False
            while not stop.is_set():
                try:
                    data, peer = server.recvfrom(128)
                except socket.timeout:
                    continue
                if len(data) < 20 or data[:4] != b"DSUC":
                    continue
                version, length, crc, client, kind = struct.unpack_from("<HHIII", data, 4)
                if ((version, length) != (1001, len(data) - 16)
                        or crc != zlib.crc32(data[:8] + b"\x00" * 4 + data[12:])):
                    motor_packets.put(("invalid", data))
                    continue
                if kind == 0x100002:
                    subscribed.add((peer, client))
                    if not phone_stopped:
                        counter += 1
                        server.sendto(pad(counter), peer)
                elif kind == 0x110001:
                    server.sendto(packet(kind, IDENTITY[:11] + b"\x02"), peer)
                elif kind == 0x110002 and (peer, client) in subscribed:
                    motor_packets.put(tuple(data[28:30]))
                    if data[29]:
                        phone_stopped = True

        with tempfile.TemporaryDirectory() as tmp, socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as udp:
            fake = Path(tmp) / "ojd"
            fake.write_text(BROKER)
            fake.chmod(0o700)
            udp.bind(("127.0.0.1", 0))
            udp.settimeout(.1)
            stop = threading.Event()
            worker = threading.Thread(target=serve, args=(udp, stop))
            worker.start()
            process = subprocess.Popen([
                sys.executable, str(BRIDGE), "--host", "127.0.0.1",
                "--port", str(udp.getsockname()[1]), "--ojd-cli", str(fake),
            ], stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
            try:
                expected = {(0, 255), (1, 128), (0, 0), (1, 0)}
                deadline = time.monotonic() + 4
                while expected and time.monotonic() < deadline:
                    expected.discard(motor_packets.get(timeout=max(0.01, deadline - time.monotonic())))
                self.assertFalse(expected)
                time.sleep(.45)
                process.send_signal(signal.SIGINT)
                out, err = process.communicate(timeout=5)
                self.assertEqual(process.returncode, 0, out + err)
                self.assertIn("gamepad centered", out)
                self.assertIn("mock saw neutral after the phone timed out", err)
            finally:
                if process.poll() is None:
                    process.kill()
                    process.communicate(timeout=3)
                stop.set()
                worker.join(timeout=1)


if __name__ == "__main__":
    unittest.main()
