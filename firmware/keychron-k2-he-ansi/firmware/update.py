"""Write the application sectors of a K2 HE ANSI already in STM32 DFU mode."""
import argparse
import datetime
import os
from pathlib import Path
import re
import shutil
import struct
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
BASE, SETTINGS, APP = 0x08000000, 0x4000, 0x8000
FLASH_SIZE = 256 * 1024
USB_DESCRIPTOR = bytes.fromhex("12 01 00 02 00 00 00 40 34 34 20 0e")


def check_image(data):
    if not APP < len(data) <= FLASH_SIZE or USB_DESCRIPTOR not in data[APP:]:
        raise ValueError("Expected a K2 HE ANSI (3434:0E20) application image")
    stack, reset = struct.unpack_from("<II", data)
    if not (0x20000000 < stack <= 0x20010000 and reset & 1 and BASE + APP <= reset < BASE + len(data)):
        raise ValueError("Unexpected STM32F401 application vectors")
    if any(data[SETTINGS:APP]):
        raise ValueError("Application uses the settings sector")


def dfu_program():
    found = shutil.which("dfu-util")
    if found:
        return found
    if os.name == "nt":
        qmk = Path(os.environ["LOCALAPPDATA"]) / "QMK"
        for path in [qmk / "Toolbox" / "dfu-util.exe", *qmk.glob("QMK Toolbox/*/dfu-util.exe")]:
            if path.is_file():
                return str(path)
    raise ValueError("Install dfu-util or QMK Toolbox")


def update(image, backup_dir):
    dfu = [dfu_program(), "-d", "0483:df11", "-a", "0"]
    listing = subprocess.check_output(dfu + ["-l"], text=True)
    devices = [line for line in listing.splitlines() if "Found DFU:" in line and "alt=0," in line]
    if len(devices) != 1:
        raise ValueError("Connect exactly one K2 HE ANSI in STM32 DFU mode")
    dev = devices[0]
    serial = re.search(r'serial="([^"]+)"', dev)
    if not serial or not re.search(r'/0x08000000/04\*016Kg,01\*064Kg,01\*128Kg', dev, re.I):
        raise ValueError("Unexpected DFU flash geometry or missing serial: " + dev)
    dfu += ["-S", serial[1]]

    with tempfile.TemporaryDirectory() as work:
        tmp = Path(work)
        def read_flash(path):
            subprocess.run(dfu + ["-s", f"0x{BASE:x}:{FLASH_SIZE}", "-U", str(path)], check=True)
            data = path.read_bytes()
            if len(data) != FLASH_SIZE:
                raise ValueError("Incomplete flash read")
            return data

        before = read_flash(tmp / "before.bin")
        if USB_DESCRIPTOR not in before[APP:]:
            raise ValueError("The installed application does not identify as K2 HE ANSI")
        backup_dir.mkdir(parents=True, exist_ok=True)
        stamp = datetime.datetime.now().strftime("%Y%m%d-%H%M%S")
        with tempfile.NamedTemporaryFile(dir=backup_dir, prefix=f"k2-he-{stamp}-", suffix=".bin", delete=False) as backup:
            backup.write(before)
        print("Backup:", backup.name, flush=True)

        for offset, chunk in [(APP, image[APP:]), (0, image[:SETTINGS])]:
            file = tmp / f"part-{offset}.bin"
            file.write_bytes(chunk)
            subprocess.run(dfu + ["-s", hex(BASE + offset), "-D", str(file)], check=True)
        after = read_flash(tmp / "verify.bin")
        if (after[:SETTINGS] != image[:SETTINGS] or after[SETTINGS:APP] != before[SETTINGS:APP]
                or after[APP:len(image)] != image[APP:]):
            raise ValueError("Readback mismatch. Keep the backup and stay in DFU.")
        print("Application and original settings sector verified. Reconnect USB without holding Esc.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("image", nargs="?", type=Path, default=ROOT / "build" / "keychron_k2_he_ansi_radio.bin")
    parser.add_argument("--check", action="store_true", help="validate the image without opening USB")
    parser.add_argument("--backup-dir", type=Path, default=ROOT / "build" / "backups")
    args = parser.parse_args()
    try:
        image = args.image.read_bytes()
        check_image(image)
        if args.check:
            print("K2 HE image validated; sector 1 is reserved.")
        else:
            update(image, args.backup_dir)
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        parser.exit(1, f"{error}\n")
