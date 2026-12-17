"""Reject local artifacts and binary blobs, including files added with git add -f."""

import subprocess
import sys
from pathlib import Path


def git(*args):
    return subprocess.check_output(["git", *args])


# The original HTML demos already ship media. Only allow those exact files.
media = {}
for line in Path("tools/htmlol-media.txt").read_text().splitlines():
    oid, path = line.split(" ", 1)
    media[path] = oid

ignored = set(git("ls-files", "-ci", "--exclude-standard", "-z").split(b"\0"))
errors = []
with subprocess.Popen(["git", "cat-file", "--batch"], stdin=subprocess.PIPE, stdout=subprocess.PIPE) as blobs:
    for entry in git("ls-files", "--stage", "-z").split(b"\0"):
        if not entry:
            continue
        meta, name = entry.split(b"\t", 1)
        mode, oid, stage = meta.decode().split()
        path = name.decode(errors="replace")
        if mode == "160000" or media.get(path) == oid:
            continue
        if name in ignored:
            errors.append(f"{path}: ignored file")
            continue
        blobs.stdin.write(oid.encode() + b"\n")
        blobs.stdin.flush()
        size = int(blobs.stdout.readline().split()[2])
        data = blobs.stdout.read(size)
        blobs.stdout.read(1)
        try:
            data.decode("utf-8")
        except UnicodeDecodeError:
            errors.append(f"{path}: non-UTF-8 file")
            continue
        if b"\0" in data or data.startswith(b"version https://git-lfs.github.com/spec/"):
            errors.append(f"{path}: binary file or LFS pointer")
        if b"-----BEGIN " in data and b"PRIVATE KEY-----" in data and any(
            line.startswith(b"-----BEGIN ") and line.endswith(b"PRIVATE KEY-----") for line in data.splitlines()
        ):
            errors.append(f"{path}: private key")
    blobs.stdin.close()
if errors:
    sys.exit("\n".join(errors))
