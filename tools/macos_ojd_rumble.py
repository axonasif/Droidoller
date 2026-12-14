#!/usr/bin/env python3
"""Create a scoped OpenJoystickDriver 0.8.0 Bluetooth rumble mod for Droidoller."""

import argparse
from collections import defaultdict
from pathlib import Path
import plistlib
import shutil
import subprocess
import sys


API = "openjoystickdriver/v1alpha6"
MOD_NAME = "droidoller-bluetooth-rumble"
REPORT_LENGTH = 49
NEUTRAL_MOTORS = bytes.fromhex("00 01 40 40 00 01 40 40")
# Droidoller's gamepad report IDs and vendor output reports, including both 48-byte commands.
DESCRIPTOR_START = bytes.fromhex("05 01 09 05 a1 01 85 3f")
DESCRIPTOR_END = bytes.fromhex("85 01 09 03 95 30 91 02 85 10 09 04 95 30 91 02 c0")


def controller_entries(nodes):
    for node in nodes:
        if not isinstance(node, dict):
            continue
        descriptor = node.get("ReportDescriptor")
        transport = node.get("Transport")
        product = node.get("Product")
        vendor, model = node.get("VendorID"), node.get("ProductID")
        if (isinstance(descriptor, bytes) and descriptor.startswith(DESCRIPTOR_START)
                and descriptor.endswith(DESCRIPTOR_END)
                and transport in ("Bluetooth", "Bluetooth Classic", "BluetoothClassic")
                and isinstance(product, str) and product.strip()
                and type(vendor) is int and 1 <= vendor <= 0xffff
                and type(model) is int and 0 <= model <= 0xffff):
            yield vendor, model, product
        yield from controller_entries(node.get("IORegistryEntryChildren", []))


def find_phones():
    listing = subprocess.check_output([
        "/usr/sbin/ioreg", "-a", "-r", "-c", "IOHIDDevice", "-l", "-w", "0",
    ], timeout=15)
    return sorted(set(controller_entries(plistlib.loads(listing))))


def output_mode(product, index):
    # Startup bytes omit the report ID. 0x48 subcommand enables vibration.
    enable_vibration = (b"\x00" + NEUTRAL_MOTORS + b"\x48\x01").ljust(REPORT_LENGTH - 1, b"\x00")
    # The rumble template includes the report ID followed by a sequence byte and two motor bands.
    neutral = (b"\x10\x00" + NEUTRAL_MOTORS).ljust(REPORT_LENGTH, b"\x00")
    return {
        "id": f"droidoller-bluetooth-{index}",
        "match": {"link": "BluetoothClassic", "product": product},
        "protocol": {"family": "HIDDescriptor"},
        "session": {
            "startup": [{
                "report": {"kind": "Output", "id": 1, "length": REPORT_LENGTH},
                "bytes": enable_vibration.hex(" "),
                "phase": "Startup",
                "transport": "BluetoothClassic",
            }],
            "rumble": {
                "report": {"kind": "Output", "id": 16, "length": REPORT_LENGTH},
                "bytes": neutral.hex(" "),
                "lowFrequency": {"byte": 2, "encoding": "SwitchHDRumble"},
                "highFrequency": {"byte": 6, "encoding": "SwitchHDRumble"},
                "resendIntervalMilliseconds": 60,
            },
        },
    }


def package(phones, output):
    products = defaultdict(set)
    for vendor, model, product in phones:
        products[vendor, model].add(product)
    records = {}
    for (vendor, model), names in products.items():
        modes = [output_mode(name, number) for number, name in enumerate(sorted(names), 1)]
        modes.append({"id": "default", "protocol": {"family": "HIDDescriptor"}})
        records[f"{vendor:04x}-{model:04x}.plist"] = {
            "apiVersion": API, "kind": "Controller", "vendorID": vendor, "productID": model,
            "modes": modes,
        }
    manifest = {
        "apiVersion": API, "kind": "ModPackage", "name": MOD_NAME, "version": "1.0.0",
        "author": "Droidoller", "requires": {"minimum": "0.8.0"},
        "controllers": sorted(records),
    }
    if output.exists():
        raise RuntimeError(f"{output} already exists. Pick a new folder with --output.")
    (output / "Controllers").mkdir(parents=True)
    (output / "mod.plist").write_bytes(plistlib.dumps(manifest))
    for name, record in records.items():
        (output / "Controllers" / name).write_bytes(plistlib.dumps(record))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--product", help="Exact Bluetooth product name for a manual match")
    parser.add_argument("--vid-pid", default="0075:0100", help="Hex vendor:product for --product")
    parser.add_argument("--output", type=Path, default=Path(MOD_NAME))
    parser.add_argument("--install", action="store_true", help="Validate and install the generated mod with ojd")
    parser.add_argument("--ojd-cli", type=Path, help="Path to the installed ojd command")
    args = parser.parse_args()
    try:
        if args.product:
            try:
                vendor, model = (int(value, 16) for value in args.vid_pid.split(":"))
                if not 1 <= vendor <= 0xffff or not 0 <= model <= 0xffff:
                    raise ValueError
            except ValueError:
                parser.error("--vid-pid expects four hex digits for each ID, such as 0075:0100")
            phones = [(vendor, model, args.product)]
        else:
            if sys.platform != "darwin":
                parser.error("automatic device detection requires macOS")
            phones = find_phones()
            if not phones:
                raise RuntimeError("No connected Droidoller Bluetooth descriptor found. Reconnect the phone or pass its exact --product and --vid-pid.")
        output = args.output.expanduser().resolve()
        package(phones, output)
        for vendor, model, phone in phones:
            print(f"{phone} ({vendor:04x}:{model:04x})", flush=True)
        print(f"Generated {output}", flush=True)
        if args.install:
            cli = str(args.ojd_cli.expanduser()) if args.ojd_cli else shutil.which("ojd")
            if not cli:
                raise RuntimeError("Install the ojd command from OpenJoystickDriver Settings, then run "
                                   f'ojd mod install "{output}".')
            for action in ("validate", "install"):
                subprocess.run([cli, "mod", action, str(output)], check=True, timeout=30)
            print("Restart OpenJoystickDriver, then reconnect Droidoller in Bluetooth mode.")
    except (OSError, RuntimeError, plistlib.InvalidFileException, subprocess.SubprocessError) as error:
        print(f"Droidoller rumble mod: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
