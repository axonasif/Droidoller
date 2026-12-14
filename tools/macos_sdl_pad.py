#!/usr/bin/env python3
"""Inspect a Droidoller HID device and optionally launch an emulator with its SDL mapping."""

import argparse
import ctypes as c
import os
import plistlib
import sys
from pathlib import Path


class Guid(c.Structure):
    _fields_ = [("data", c.c_uint8 * 16)]


# Positions match the 0x3f HID report. SDL calls south A and east B.
CONTROLS = (
    "a:b0,b:b1,x:b2,y:b3,leftshoulder:b4,rightshoulder:b5,"
    "lefttrigger:b6,righttrigger:b7,back:b8,start:b9,leftstick:b10,rightstick:b11,"
    "guide:b12,misc1:b13,dpup:h0.1,dpright:h0.2,dpdown:h0.4,dpleft:h0.8,"
    "leftx:a0,lefty:a1,rightx:a2,righty:a3,"
)
ASTRIS_MESSAGE = (
    "Astris uses Apple GameController. This SDL helper is for SDL-based emulators such as Ryujinx. "
    "In Astris, use Droidoller's Wi-Fi DSU mode or a controller listed in macOS Game Controllers."
)


class SDL:
    def __init__(self, library):
        self.lib = c.CDLL(str(library))
        if not hasattr(self.lib, "SDL_JoystickGetDeviceGUID") and not hasattr(self.lib, "SDL_GetJoystickGUIDForID"):
            raise RuntimeError(f"{library} does not export the SDL 2 or SDL 3 joystick API.")
        self.v3 = hasattr(self.lib, "SDL_GetJoystickGUIDForID")
        self.device_id = c.c_uint32 if self.v3 else c.c_int

    def bind(self, v2, v3, result, *args):
        function = getattr(self.lib, v3 if self.v3 else v2)
        function.restype = result
        function.argtypes = args
        return function

    def __enter__(self):
        init = self.bind("SDL_Init", "SDL_Init", c.c_bool if self.v3 else c.c_int, c.c_uint32)
        result = init(0x00002000)  # SDL_INIT_GAMECONTROLLER / SDL_INIT_GAMEPAD
        if (self.v3 and not result) or (not self.v3 and result != 0):
            raise RuntimeError(self.error())
        return self

    def __exit__(self, *_):
        self.bind("SDL_Quit", "SDL_Quit", None)()

    def error(self):
        return self.bind("SDL_GetError", "SDL_GetError", c.c_char_p)().decode(errors="replace")

    def devices(self):
        if not self.v3:
            count = self.bind("SDL_NumJoysticks", "", c.c_int)()
            if count < 0:
                raise RuntimeError(self.error())
            return list(range(count))
        count = c.c_int()
        joystick_ids = self.bind("", "SDL_GetJoysticks", c.POINTER(c.c_uint32), c.POINTER(c.c_int))(c.byref(count))
        if not joystick_ids:
            raise RuntimeError(self.error())
        try:
            return [joystick_ids[i] for i in range(count.value)]
        finally:
            self.bind("", "SDL_free", None, c.c_void_p)(joystick_ids)

    def identity(self, device):
        def read(v2, v3, result):
            return self.bind(v2, v3, result, self.device_id)(device)

        name = read("SDL_JoystickNameForIndex", "SDL_GetJoystickNameForID", c.c_char_p) or b"Unnamed"
        vendor = read("SDL_JoystickGetDeviceVendor", "SDL_GetJoystickVendorForID", c.c_uint16)
        product = read("SDL_JoystickGetDeviceProduct", "SDL_GetJoystickProductForID", c.c_uint16)
        guid = read("SDL_JoystickGetDeviceGUID", "SDL_GetJoystickGUIDForID", Guid)
        return name.decode(errors="replace"), vendor, product, bytes(guid.data).hex()

    def layout(self, device):
        joystick = self.bind("SDL_JoystickOpen", "SDL_OpenJoystick", c.c_void_p, self.device_id)(device)
        if not joystick:
            raise RuntimeError(self.error())
        try:
            return tuple(self.bind(f"SDL_JoystickNum{kind}", f"SDL_GetNumJoystick{kind}", c.c_int, c.c_void_p)(joystick)
                         for kind in ("Axes", "Buttons", "Hats"))
        finally:
            self.bind("SDL_JoystickClose", "SDL_CloseJoystick", None, c.c_void_p)(joystick)

    def apply_mapping(self, device, mapping):
        add = self.bind("SDL_GameControllerAddMapping", "SDL_AddGamepadMapping", c.c_int, c.c_char_p)
        is_gamepad = self.bind("SDL_IsGameController", "SDL_IsGamepad",
                               c.c_bool if self.v3 else c.c_int, self.device_id)
        if add(mapping.encode()) < 0:
            raise RuntimeError(self.error())
        if not is_gamepad(device):
            raise RuntimeError("SDL accepted the mapping, but the joystick disappeared or was still rejected.")
        gamepad = self.bind("SDL_GameControllerOpen", "SDL_OpenGamepad", c.c_void_p, self.device_id)(device)
        if not gamepad:
            raise RuntimeError(self.error())
        try:
            if self.v3:
                properties = self.bind("", "SDL_GetGamepadProperties", c.c_uint32, c.c_void_p)(gamepad)
                return self.bind("", "SDL_GetBooleanProperty", c.c_bool, c.c_uint32, c.c_char_p, c.c_bool)(
                    properties, b"SDL.joystick.cap.rumble", False)
            if hasattr(self.lib, "SDL_GameControllerHasRumble"):
                return bool(self.bind("SDL_GameControllerHasRumble", "", c.c_int, c.c_void_p)(gamepad))
            return None
        finally:
            self.bind("SDL_GameControllerClose", "SDL_CloseGamepad", None, c.c_void_p)(gamepad)


def library_in(bundle):
    candidates = [path for path in (bundle / "Contents").rglob("*")
                  if path.is_file() and
                  (path.name.lower() in {"sdl2", "sdl3"} or
                   (path.name.lower().startswith(("libsdl2", "libsdl3")) and path.suffix == ".dylib"))]
    if not candidates:
        raise RuntimeError("No SDL library found in that app bundle. Pass --sdl with its library path.")
    return min(candidates, key=lambda path: ("sdl3" in path.name.lower(), len(path.parts), path.name))


def phone_mappings(sdl, selected):
    mappings = []
    for device in sdl.devices():
        name, vendor, product, guid = sdl.identity(device)
        print(f"{name}: {vendor:04x}:{product:04x}  GUID {guid}")
        if f"{vendor:04x}:{product:04x}" != selected:
            continue
        axes, buttons, hats = sdl.layout(device)
        print(f"  Raw controls: {axes} axes, {buttons} buttons, {hats} hats")
        if (axes, buttons, hats) != (4, 14, 1):
            raise RuntimeError("This joystick layout differs from the Droidoller Bluetooth HID descriptor.")
        mapping = f"{guid},Droidoller Bluetooth,{CONTROLS}"
        rumble = sdl.apply_mapping(device, mapping)
        capability = {True: "supported", False: "unavailable", None: "unknown"}[rumble]
        print(f"  SDL mapping verified. Rumble: {capability}")
        if mapping not in mappings:
            mappings.append(mapping)
    return mappings


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--app", type=Path, help="Path to the emulator .app bundle")
    parser.add_argument("--sdl", type=Path, help="Use this SDL 2 or SDL 3 library")
    parser.add_argument("--vid-pid", default="0075:0100", help="Target HID vendor:product in hex")
    parser.add_argument("--launch", action="store_true", help="Start the emulator with the verified mapping")
    args = parser.parse_args()
    app_folders = (Path("/Applications"), Path.home() / "Applications")
    candidates = [folder / "Ryujinx.app" for folder in app_folders]
    bundle = args.app.expanduser() if args.app else next((p for p in candidates if p.is_dir()), None)
    try:
        library = args.sdl.expanduser() if args.sdl else None
        info = {}
        if bundle is not None:
            plist = bundle / "Contents/Info.plist"
            if plist.is_file():
                with plist.open("rb") as file:
                    info = plistlib.load(file)
            if any("astris" in str(name).casefold() for name in (
                bundle.stem, info.get("CFBundleName"), info.get("CFBundleIdentifier"),
                info.get("CFBundleDisplayName"), info.get("CFBundleExecutable"),
            )):
                raise RuntimeError(ASTRIS_MESSAGE)
        elif (args.launch or library is None) and any((folder / "Astris.app").is_dir() for folder in app_folders):
            raise RuntimeError(ASTRIS_MESSAGE)
        if args.launch and bundle is None:
            raise RuntimeError("Pass --app with an SDL-based emulator to launch.")
        if library is None:
            if bundle is None:
                raise RuntimeError("Pass --app with the path to an SDL-based emulator or --sdl with an SDL library path.")
            library = library_in(bundle)
        with SDL(library) as sdl:
            print(f"Using SDL {3 if sdl.v3 else 2} at {library}", flush=True)
            mappings = phone_mappings(sdl, args.vid_pid.lower())
        if not mappings:
            raise RuntimeError("Phone not found by SDL. Keep Droidoller on its Play screen with Bluetooth connected.")

        if args.launch:
            executable = bundle / "Contents/MacOS" / info["CFBundleExecutable"]
            env = dict(os.environ)
            old_mapping = env.get("SDL_GAMECONTROLLERCONFIG", "")
            env["SDL_GAMECONTROLLERCONFIG"] = "\n".join(filter(None, [old_mapping, *mappings]))
            print(f"Launching {bundle.name} with the Droidoller mapping.", flush=True)
            os.execve(executable, [str(executable)], env)
        else:
            print("\n".join(mappings))
    except (OSError, RuntimeError, AttributeError, KeyError) as error:
        print(error, file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
