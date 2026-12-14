#!/usr/bin/env python3
"""Present a Droidoller DSU stream as a macOS GameController through OpenJoystickDriver."""

import argparse
import asyncio
from contextlib import contextmanager, suppress
import hashlib
import json
from pathlib import Path
import plistlib
import secrets
import socket
import struct
import subprocess
import sys
import tempfile
import time

from dsu_client import PAD_REQUEST, request, unpack, unpack_pad


MOTORS = 0x110001
RUMBLE = 0x110002
REGISTRATION = struct.pack("<BB6s", 1, 0, b"")
INPUT_TIMEOUT = 0.25
FRAME_PERIOD = 0.010
RUMBLE_PERIOD = 0.060
VIBRATION_LIMIT = 5.0
PROFILE = "game-controller-compatible"
BROKER_HOME = Path.home() / "Applications"
BROKER_APP = BROKER_HOME / "OpenJoystickDriver.app"
CLI_PATH = Path.home() / "Library/Application Support/Droidoller/ojd"
ARCHIVE_URL = ("https://github.com/aiwentongxue/GamepadBridge/releases/download/"
               "v1.1.1/GamepadBridge-1.1.1.dmg")
ARCHIVE_HASH = "c90680ea0fdd218a7f5a3ac3aec53ad77876101131340501f4c62180f9dd3753"
BROKER_VERSION = "0.6.0-alpha.1"
BROKER_ARCHIVE = f"OpenJoystickDriver-{BROKER_VERSION}-macOS.dmg"
BROKER_HASH = "d2b771ffe4382b7bfd218932c7003227216d334a14154e95976c4f114b1c2056"
BROKER_ID = "com.openjoystickdriver"
BROKER_TEAM = "9PQP6CDMQT"
BUTTON_MAP = {
    "south": "South", "east": "East", "west": "West", "north": "North",
    "l": "LeftShoulder", "r": "RightShoulder", "minus": "Back", "plus": "Start",
    "l3": "LeftStickClick", "r3": "RightStickClick", "home": "Guide", "touch_click": "Capture",
}
DPAD_MAP = {"up": "DpadUp", "down": "DpadDown", "left": "DpadLeft", "right": "DpadRight"}
NEUTRAL = b'{"buttons":[],"dpad":[],"axes":{}}\n'


def frame_from_pad(pad):
    pressed = set(pad["buttons"])
    axes = pad["axes"]
    frame = {
        "buttons": [output for name, output in BUTTON_MAP.items() if name in pressed],
        "dpad": [output for name, output in DPAD_MAP.items() if name in pressed],
        "axes": {
            "LeftStickX": axes["lx"], "LeftStickY": -axes["ly"],
            "RightStickX": axes["rx"], "RightStickY": -axes["ry"],
            "LeftTrigger": pad["pressure"]["zl"] / 255,
            "RightTrigger": pad["pressure"]["zr"] / 255,
        },
    }
    return (json.dumps(frame, separators=(",", ":")) + "\n").encode()


def decode_rumble(event):
    if event.get("kind") != "RumbleCommand":
        return None
    kind = event.get("type")
    if kind == "StopRumble":
        return (0, 0), 0.0
    if kind != "SetRumble" or not isinstance(event.get("intensities"), dict):
        return None
    intensities = event["intensities"]

    def scaled(*names):
        values = [intensities.get(key) for key in names]
        level = max((v for v in values if type(v) is int), default=0)
        return (min(65_535, max(0, level)) * 255 + 32_767) // 65_535

    millis = event.get("durationMilliseconds")
    duration = min(VIBRATION_LIMIT, millis / 1000) if type(millis) is int and millis > 0 else VIBRATION_LIMIT
    return (scaled("lowFrequency", "leftHaptic", "leftTrigger"),
            scaled("highFrequency", "rightHaptic", "rightTrigger")), duration


class Phone:
    def __init__(self, udp, address, rumble):
        self.udp = udp
        self.client_id = secrets.randbits(32)
        self.address = address
        self.want_rumble = rumble
        self.rumble_available = False
        self.rumble_notice = None
        self.motors = (0, 0)
        self.send_rumble_at = self.stop_rumble_at = 0.0
        self.last_packet = None
        self.identity = None
        self.counter = None
        self.frame = NEUTRAL

    def send(self, kind, payload=REGISTRATION):
        self.udp.send(request(self.client_id, kind, payload))

    async def receive(self):
        loop = asyncio.get_running_loop()
        while True:
            try:
                packet = await loop.sock_recv(self.udp, 512)
                server_id, kind, body = unpack(packet)
                if kind == MOTORS and len(body) == 12 and body[0] == 0:
                    self.rumble_available = self.want_rumble and body[11] >= 2
                    if self.want_rumble and self.rumble_notice != self.rumble_available:
                        message = ("Phone accepts game rumble." if self.rumble_available else
                                   "For game rumble, enable DSU rumble in Droidoller Settings → Feedback.")
                        print(message, flush=True)
                        self.rumble_notice = self.rumble_available
                    continue
                if kind != PAD_REQUEST:
                    continue
                pad = unpack_pad(body)
                if pad["slot"] != 0 or pad["status"] != 2 or not pad["connected"]:
                    continue
                frame = frame_from_pad(pad)
            except (ValueError, ConnectionRefusedError):
                continue
            now = time.monotonic()
            identity = (server_id, pad["mac"])
            fresh = self.last_packet is None or now - self.last_packet >= INPUT_TIMEOUT
            if not fresh and self.identity == identity:
                delta = (pad["counter"] - self.counter) & 0xFFFFFFFF
                if delta == 0 or delta >= 0x80000000:
                    continue
            self.identity, self.counter = identity, pad["counter"]
            self.frame, self.last_packet = frame, now

    def send_motor_levels(self, levels):
        for channel, intensity in enumerate(levels):
            with suppress(BlockingIOError, ConnectionRefusedError):
                self.send(RUMBLE, REGISTRATION + bytes((channel, intensity)))

    def update_motors(self, levels, duration):
        if not self.rumble_available or self.last_packet is None:
            return
        now = time.monotonic()
        if now - self.last_packet >= INPUT_TIMEOUT:
            return
        self.motors = levels
        self.stop_rumble_at = now + duration
        self.send_motor_levels(levels)
        self.send_rumble_at = now + RUMBLE_PERIOD

    def stop_motors(self):
        if any(self.motors):
            self.send_motor_levels((0, 0))
        self.motors = (0, 0)

    async def forward(self, writer):
        last_frame = None
        next_send = next_register = next_query = 0.0
        live = False
        while True:
            now = time.monotonic()
            if now >= next_register:
                with suppress(BlockingIOError, ConnectionRefusedError):
                    self.send(PAD_REQUEST)
                next_register = now + 1
            if self.want_rumble and now >= next_query:
                with suppress(BlockingIOError, ConnectionRefusedError):
                    self.send(MOTORS)
                next_query = now + 1
            active = self.last_packet is not None and now - self.last_packet < INPUT_TIMEOUT
            if active != live:
                print(f"{self.address} {'connected' if active else 'timed out, gamepad centered'}.", flush=True)
                live = active
            frame = self.frame if active else NEUTRAL
            if frame != last_frame or now >= next_send:
                writer.write(frame)
                await asyncio.wait_for(writer.drain(), timeout=0.5)
                last_frame = frame
                next_send = now + 0.25
            if any(self.motors):
                if not active or now >= self.stop_rumble_at:
                    self.stop_motors()
                elif now >= self.send_rumble_at:
                    self.send_motor_levels(self.motors)
                    self.send_rumble_at = now + RUMBLE_PERIOD
            await asyncio.sleep(max(0, now + FRAME_PERIOD - time.monotonic()))

    async def feedback(self, reader):
        while True:
            line = await reader.readline()
            if not line:
                raise RuntimeError("The virtual-controller feed closed. Check the OpenJoystickDriver window and permissions.")
            try:
                event = json.loads(line)
            except ValueError:
                print(line.decode(errors="replace").strip(), file=sys.stderr)
                continue
            if not isinstance(event, dict):
                continue
            command = decode_rumble(event)
            if command is not None:
                self.update_motors(*command)


async def bridge(args, cli):
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as udp:
        udp.connect((args.host, args.port))
        udp.setblocking(False)
        phone = Phone(udp, f"{args.host}:{args.port}", not args.no_rumble)
        process = await asyncio.create_subprocess_exec(
            str(cli), "--json", "--no-input", "--no-color", "--timeout", "5",
            "virtual", "feed", "--as", PROFILE,
            stdin=asyncio.subprocess.PIPE, stdout=asyncio.subprocess.PIPE,
        )
        process.stdin.transport.set_write_buffer_limits(high=1024, low=0)
        print(f"Starting one virtual Xbox gamepad. Waiting for DSU at {phone.address}. Ctrl+C stops the bridge.",
              flush=True)
        tasks = [asyncio.create_task(job) for job in
                 (phone.receive(), phone.forward(process.stdin), phone.feedback(process.stdout))]
        try:
            done, _ = await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
            for task in done:
                task.result()
        finally:
            for task in tasks:
                task.cancel()
            await asyncio.gather(*tasks, return_exceptions=True)
            with suppress(OSError):
                phone.stop_motors()
            with suppress(OSError, asyncio.TimeoutError):
                process.stdin.write(NEUTRAL)
                await asyncio.wait_for(process.stdin.drain(), timeout=0.25)
            process.stdin.close()
            try:
                await asyncio.wait_for(process.wait(), timeout=1)
            except asyncio.TimeoutError:
                with suppress(ProcessLookupError):
                    process.terminate()
                try:
                    await asyncio.wait_for(process.wait(), timeout=1)
                except asyncio.TimeoutError:
                    with suppress(ProcessLookupError):
                        process.kill()
                    await process.wait()


def checked(command, timeout=45):
    result = subprocess.run(command, capture_output=True, text=True, timeout=timeout)
    if result.returncode != 0:
        raise RuntimeError((result.stderr or result.stdout).strip() or f"{command[0]} failed.")
    return result.stdout + result.stderr


def check_hash(path, expected):
    digest = hashlib.sha256()
    with path.open("rb") as file:
        for chunk in iter(lambda: file.read(1024 * 1024), b""):
            digest.update(chunk)
    if digest.hexdigest() != expected:
        raise RuntimeError(f"{path.name} does not match the pinned SHA-256 digest.")


def verify_broker(app):
    info = plistlib.loads((app / "Contents/Info.plist").read_bytes())
    if info.get("CFBundleIdentifier") != BROKER_ID:
        raise RuntimeError("OpenJoystickDriver has an unexpected bundle identity.")
    if info.get("CFBundleShortVersionString") != BROKER_VERSION:
        raise RuntimeError(f"Expected OpenJoystickDriver {BROKER_VERSION}. The existing app will be left in place.")
    requirement = f'=anchor apple generic and identifier "{BROKER_ID}" and certificate leaf[subject.OU] = "{BROKER_TEAM}"'
    checked(["/usr/bin/codesign", "--verify", "--strict", "--deep", "-R", requirement, str(app)])
    entitlements = checked(["/usr/bin/codesign", "-d", "--entitlements", ":-", "--xml", str(app)])
    if "com.apple.developer.hid.virtual.device" not in entitlements:
        raise RuntimeError("The signed broker lacks Apple's virtual HID entitlement.")
    checked(["/usr/sbin/spctl", "--assess", "--type", "execute", str(app)])


@contextmanager
def mounted(dmg, folder):
    folder.mkdir()
    checked(["/usr/bin/hdiutil", "attach", "-readonly", "-nobrowse", "-mountpoint", str(folder), str(dmg)])
    try:
        yield folder
    finally:
        checked(["/usr/bin/hdiutil", "detach", str(folder)])


def install_broker(download_path):
    if sys.platform != "darwin":
        raise RuntimeError("Broker installation runs on macOS.")
    BROKER_HOME.mkdir(exist_ok=True)
    if not BROKER_APP.exists():
        with tempfile.TemporaryDirectory(prefix=".droidoller-broker-", dir=BROKER_HOME) as temp:
            temp = Path(temp)
            outer = download_path
            if outer is None:
                outer = temp / "GamepadBridge-1.1.1.dmg"
                print("Downloading the public GamepadBridge archive for its signed OpenJoystickDriver component.", flush=True)
                checked(["/usr/bin/curl", "--fail", "--silent", "--show-error", "--location",
                         "--proto", "=https", "--proto-redir", "=https", "--max-time", "150",
                         "--output", str(outer), ARCHIVE_URL], timeout=160)
            check_hash(outer, ARCHIVE_HASH)
            with mounted(outer, temp / "release") as release:
                images = list(release.glob(f"*.app/Contents/Resources/**/{BROKER_ARCHIVE}"))
                if len(images) != 1:
                    raise RuntimeError("The release archive did not contain the expected broker image.")
                inner = images[0]
                check_hash(inner, BROKER_HASH)
                with mounted(inner, temp / "broker") as broker:
                    app = broker / BROKER_APP.name
                    verify_broker(app)
                    staged = temp / BROKER_APP.name
                    checked(["/usr/bin/ditto", str(app), str(staged)])
                    verify_broker(staged)
                    if not BROKER_APP.exists():
                        staged.rename(BROKER_APP)
    verify_broker(BROKER_APP)
    CLI_PATH.parent.mkdir(parents=True, exist_ok=True)
    executable = BROKER_APP / "Contents/MacOS/OpenJoystickDriver"
    try:
        CLI_PATH.symlink_to(executable)
    except FileExistsError:
        if not CLI_PATH.is_symlink() or CLI_PATH.readlink() != executable:
            raise RuntimeError(f"{CLI_PATH} already points to a different executable.")
    print(f"Verified OpenJoystickDriver at {BROKER_APP}. Open it and grant the macOS permissions it requests.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", help="Droidoller Wi-Fi DSU IPv4 address or hostname")
    parser.add_argument("--port", type=int, default=26760)
    parser.add_argument("--no-rumble", action="store_true")
    parser.add_argument("--ojd-cli", type=Path, help="Path to a working OpenJoystickDriver ojd CLI")
    parser.add_argument("--install-ojd", action="store_true", help="Install the pinned signed broker for this Mac user")
    parser.add_argument("--broker-download", type=Path, help="Use a downloaded GamepadBridge-1.1.1.dmg for installation")
    args = parser.parse_args()
    try:
        if args.install_ojd:
            install_broker(args.broker_download)
            return 0
        if not args.host or not 1 <= args.port <= 65535:
            parser.error("pass --host with the phone address and a valid UDP port")
        cli = (args.ojd_cli or CLI_PATH).expanduser()
        if not cli.is_file():
            raise RuntimeError("The OpenJoystickDriver CLI is missing. Run this script with --install-ojd first.")
        asyncio.run(bridge(args, cli))
    except KeyboardInterrupt:
        print("\nBridge stopped.")
    except (OSError, RuntimeError, asyncio.TimeoutError, subprocess.TimeoutExpired) as error:
        print(f"Bridge: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
