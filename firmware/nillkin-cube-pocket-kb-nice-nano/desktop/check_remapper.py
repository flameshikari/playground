# /// script
# dependencies = ["hidapi==0.16.0"]
# ///
"""Read HID Remapper v18 status with uv run check_remapper.py on Windows."""
import sys
import struct
import zlib
import time
import hid

devices = [d for d in hid.enumerate(0xcafe, 0xbaf2)
           if (d["usage_page"], d["usage"]) == (0xff00, 32)]
if len(devices) != 1:
    raise SystemExit(f"Expected one HID Remapper, found {len(devices)}")
dev = hid.device()
dev.open_path(devices[0]["path"])


def query(command, index=0, page=0):
    # GET_CONFIG or GET_THEIR_USAGES, protocol from jfedor2/hid-remapper config-tool/get_config.py
    request = struct.pack("<BBBIB21x", 100, 18, command, index, page)
    dev.send_feature_report(request + struct.pack("<I", zlib.crc32(request[1:])))
    for attempt in range(8):
        time.sleep(0.003 * 2**attempt)
        reply = bytes(dev.get_feature_report(100, 33))
        if len(reply) > 1:
            break
    if (reply[:1] != bytes([100]) or len(reply) != 33 or
            zlib.crc32(reply[1:-4]) != int.from_bytes(reply[-4:], "little")):
        raise SystemExit("Invalid response or incompatible protocol")
    return reply


try:
    reply = query(3)
    if reply[1] != 18:
        raise SystemExit("Unsupported protocol")
    if "--diag" in sys.argv:
        diag = query(126, int.from_bytes(b"BLK1", "little"))
        if diag[1:5] != b"BLK1":
            raise SystemExit("Diagnostic firmware not detected")
        stage, hogp, err, line, product, subs, size, count = struct.unpack("<HHhHIIII", diag[5:29])
        names = ["idle", "connected", "security", "HID discovery", "report references",
                 "assign handles", "HID ready", "read map", "map data", "parse map", "disconnected"]
        print("Stage:", names[stage], "Missing handle:" if hogp & 0x8000 else "HOGP line:", hogp & 0x7fff, "Error:", err, "main.cc line:", line)
        print(f"VID:PID {product >> 16:04x}:{product & 65535:04x}, subscriptions {subs}, map bytes {size}, notifications {count}")
        if "--link" in sys.argv:
            for page in range(91,95):
                print(page,struct.unpack("<6i",query(126,int.from_bytes(b"BLK1","little"),page)[5:29]))
        if "--ptp" in sys.argv:
            mode, calls, done, errors, length, contacts = struct.unpack("<6I", query(126, int.from_bytes(b"BLK1", "little"), 90)[5:29])
            print(f"PTP mode {mode&255}, switches {mode>>8}, features {calls:04x}, sent {done}, errors {errors}, length {length}, contact mask {contacts:02x}")
        if "--map" in sys.argv:
            chunks = [query(126, int.from_bytes(b"BLK1", "little"), 32+i)[5:29] for i in range((size+23)//24)]
            print(b"".join(chunks)[:size].hex(" "))
        if "--counts" in sys.argv:
            for i in range(3):
                counts = struct.unpack("<12H", query(126, int.from_bytes(b"BLK1", "little"), 64+i)[5:29])
                for j, value in enumerate(counts):
                    if value:
                        print("Report", 12*i+j, value)
        if "--attrs" in sys.argv:
            for page in range(1,18):
                chunk = query(126, int.from_bytes(b"BLK1", "little"), page)
                pairs = [(h, u) for u, h in struct.iter_unpack("<HH", chunk[5:29]) if h]
                print(" ".join(f"{h}={u:04x}" for h, u in pairs))
                if len(pairs) < 6:
                    break
    fields = struct.unpack("<BBBBLHLLBLBBBHBL", reply)
    print(dev.get_product_string(), "protocol", fields[1])
    print("Passthrough layer mask:", fields[3])
    print("Input usage ranges:", fields[7])
    for index in range(0, fields[7], 3):
        data = query(9, index)
        for usage, count in struct.iter_unpack("<II", data[1:25]):
            if usage:
                print(f"Usage {usage:08x}, count {count}")
finally:
    dev.close()
