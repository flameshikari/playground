"""Read a single K2 HE ANSI firmware diagnostics snapshot."""

import argparse
import struct
import sys
import time

LINK = 0xD030
USB = 0x0E20
INTERFACES = {LINK: "Keychron Link", USB: "K2 HE USB"}
REQUEST = bytes.fromhex("AD 4B 32 00").ljust(32, b"\0")
EVENT_REQUEST = bytes.fromhex("AD 4B 32 02").ljust(32, b"\0")
FIELDS = (
    "retries", "fifo_full", "slow_scans", "exhausted", "resyncs", "overflows",
    "ignored_acks", "resets", "disconnects", "peak_depth", "max_scan_ms",
)
EVENT_FIELDS = (
    "uptime_ms", "since_disconnect_ms", "since_slow_scan_ms", "since_retry_ms",
    "since_stall_ms", "reports", "max_queue_ms", "guarded_releases",
)


def read_snapshot(device, request=REQUEST):
    # HIDAPI expects the unnumbered report's zero ID on writes only.
    if device.write(b"\0" + request) < len(request):
        raise OSError("Incomplete HID write")

    deadline = time.monotonic() + 1.5
    while (remaining := deadline - time.monotonic()) > 0:
        reply = bytes(device.read(32, max(1, int(remaining * 1000))))
        if not reply:
            break
        if reply.startswith(b"\xff" + request[1:4]):
            if request == EVENT_REQUEST:
                raise ValueError("This firmware does not support event diagnostics")
            raise ValueError("This firmware does not support K2 diagnostics")
        if not reply.startswith(REQUEST[:3]):
            continue  # Battery telemetry and replies to other applications.
        if len(reply) != 32:
            raise ValueError("Incomplete diagnostics reply")
        if reply[3] != request[3] + 1:
            if reply[3] in (1, 3):
                continue  # Another client's snapshot of the other type.
            raise ValueError(f"Unsupported diagnostics version {reply[3]}")
        return struct.unpack_from("<6I2H" if request == EVENT_REQUEST else "<3I8H", reply, 4)
    raise TimeoutError("No diagnostics reply. Check the keyboard mode and firmware support")


def query(hid, product_id, events=False):
    paths = [
        device["path"] for device in hid.enumerate(0x3434, product_id)
        if device["usage_page"] == 0xFF60 and device["usage"] == 0x61
    ]
    if not paths:
        raise OSError("Raw HID interface not found")
    if len(paths) > 1:
        raise OSError("Multiple matching devices. Connect only one and retry")
    device = hid.device()
    try:
        device.open_path(paths[0])
    except OSError as error:
        raise OSError(f"Cannot open HID interface ({error}). Check device permissions") from error
    try:
        values = read_snapshot(device)
        details = None
        if events:
            try:
                details = read_snapshot(device, EVENT_REQUEST)
            except (OSError, ValueError) as error:
                print(f"Event details unavailable: {error}", file=sys.stderr)
        return values, details
    finally:
        device.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__, epilog="By default, try Keychron Link first, then USB.")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--link", dest="target", action="store_const", const=LINK, help="Query only Keychron Link")
    mode.add_argument("--usb", dest="target", action="store_const", const=USB, help="Query only the keyboard USB interface")
    parser.add_argument("--events", action="store_true", help="Also read event ages in milliseconds and queue statistics")
    args = parser.parse_args()
    try:
        import hid
    except ImportError:
        parser.exit(1, "Install the HID dependency with python -m pip install hidapi\n")

    errors = []
    for product_id in ([args.target] if args.target else INTERFACES):
        name = INTERFACES[product_id]
        try:
            values, details = query(hid, product_id, args.events)
        except (OSError, ValueError) as error:
            errors.append(f"{name}: {error}")
            continue
        print(f"Read via {name} (3434:{product_id:04X})")
        for field, value in zip(FIELDS, values):
            print(f"{field:<15} {value}")
        if details is not None:
            for field, value in zip(EVENT_FIELDS, details):
                if field.startswith("since_") and value == 0xFFFFFFFF:
                    value = "never"
                print(f"{field:<19} {value}")
        return
    parser.exit(1, "\n".join(errors) + "\n")


if __name__ == "__main__":
    main()
