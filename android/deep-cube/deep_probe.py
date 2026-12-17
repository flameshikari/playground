# /// script
# requires-python = ">=3.11"
# dependencies = ["bleak==3.1.0"]
# ///
"""Inspect a deep.n over Bluetooth LE using the computer's own adapter."""

import argparse
import asyncio
import struct
from dataclasses import dataclass


DEVICE_INFO = {
    "2a24": "Model",
    "2a26": "Firmware",
    "2a27": "Hardware",
}
DEEP_SERVICE = "98658f38-e4e3-4ac4-8e14-b1b7ff024353"
DEEP_STATE = "98658f39-e4e3-4ac4-8e14-b1b7ff024353"
SETTINGS_SERVICE = "9b5bfb12-20d7-4730-aa0c-993ea99fd4cd"
SETTINGS_DATA = "9b5bfb13-20d7-4730-aa0c-993ea99fd4cd"

# Russian catalog titles keyed by device_program_id, as reported over BLE.
PROGRAM_NAMES = {
    1: "Просто сон",
    3: "Дрим кит",
    10: "Сон медведя",
    11: "Ловец снов",
    12: "Сон совы",
    13: "Сонная пилюля",
    14: "Волны сна",
    15: "Дневной сон",
    16: "Мир сновидений",
    17: "Управление сновидениями",
    18: "Лестница в сновидение",
    19: "Выход из тела",
    20: "Сон будды",
    21: "Каскадное пробуждение",
    22: "Глубокий сон 1",
    23: "Глубокий сон 2",
    24: "Глубокий сон 3",
    25: "Легкий сон",
    26: "Spiro",
    100: "Ом",
    101: "Крим",
    102: "Аим",
    103: "Шрим",
    104: "Аджна",
    105: "Вишудха",
    106: "Свадхистана",
    107: "Анахата",
    108: "Дзен",
    109: "Цунь",
    110: "Гуань",
    111: "Дин",
    112: "Здесь и сейчас",
    113: "Цветок лотоса",
    114: "Зарядка для ума",
    115: "Тишина внутри",
}


def program_name(program: int) -> str:
    return PROGRAM_NAMES.get(program, f"Программа {program}")


@dataclass(frozen=True)
class CubeState:
    running: bool
    program: int
    duration: int | None
    elapsed: int | None
    power: int = 127
    percent: int | None = None
    paused: bool = False


def parse_state(data: bytes) -> CubeState:
    # Firmware 1.2.5 reports the mode and program even when its timer is invalid.
    if len(data) != 12:
        raise ValueError("Unrecognized state packet length")
    mode, program, power, percent, duration, elapsed = struct.unpack("<BBBBii", data)
    if mode not in (0x00, 0xAA, 0xBB):
        raise ValueError("Unrecognized state packet")
    if mode == 0:
        return CubeState(False, program, None, None, power)
    if not 0 <= elapsed <= duration <= 24 * 3600 or duration == 0:
        duration = elapsed = None
    return CubeState(True, program, duration, elapsed, power,
                     percent if percent <= 100 else None, mode == 0xBB)


def describe_state(data: bytes) -> str:
    try:
        state = parse_state(data)
    except ValueError as exc:
        return str(exc)
    if not state.running:
        return "Idle"
    activity = "paused" if state.paused else "running"
    title = program_name(state.program)
    if state.duration is None:
        return f"{title} (ID {state.program}) {activity} (timer unavailable)"
    return f"{title} (ID {state.program}) {activity}: {state.elapsed} / {state.duration} s"


async def probe(address: str) -> None:
    from bleak import BleakClient, BleakScanner
    from bleak.exc import BleakError

    device = await BleakScanner.find_device_by_address(address, timeout=15)
    if device is None:
        raise SystemExit(f"No advertisement from {address} in 15 seconds.")

    print(f"Found {device.name or '(unnamed)'} at {device.address}", flush=True)
    async with BleakClient(device, timeout=20) as client:
        settings = client.services.get_service(SETTINGS_SERVICE)
        print("Settings channel:", "available" if settings and settings.get_characteristic(SETTINGS_DATA) else "absent")
        for service in client.services:
            print(f"Service {service.uuid} ({service.description})")
            for char in service.characteristics:
                print(f"  {char.uuid} [{', '.join(char.properties)}]")
                if "read" not in char.properties:
                    continue
                label = None
                if service.uuid.startswith("0000180a-"):
                    label = DEVICE_INFO.get(char.uuid[4:8])
                is_state = service.uuid == DEEP_SERVICE and char.uuid == DEEP_STATE
                if not label and not is_state:
                    continue
                try:
                    data = await asyncio.wait_for(client.read_gatt_char(char, use_cached=False), 8)
                except (TimeoutError, BleakError, OSError) as exc:
                    print(f"    Read failed: {exc!r}")
                    continue
                if label:
                    value = bytes(data).rstrip(b"\x00").decode("ascii", errors="backslashreplace")
                    print(f"    {label}: {value!r} ({len(data)} bytes)")
                else:
                    print(f"    Value ({len(data)} bytes): {data.hex(' ')}")
                    print(f"    State: {describe_state(data)}")


if __name__ == "__main__":
    from bleak.exc import BleakError

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("address", help="BLE address of your cube")
    args = parser.parse_args()
    try:
        asyncio.run(probe(args.address))
    except (TimeoutError, BleakError, OSError) as exc:
        raise SystemExit(f"Bluetooth connection failed: {exc!r}") from None
