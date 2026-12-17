"""Fetch pinned Gradle wrappers and DexKit files before a local build."""

import argparse
import hashlib
from pathlib import Path
from urllib.request import urlopen

WRAPPER = "621008afc4f5d59357fcf06ffa644dd5aade5e091bdc363742710445f73cdaf8"
DEXKIT = "TheWinner02/ReVancedXposed_Spotify/5807f5a45cb04fddfb34193bbee352d014a80910"
NATIVE = {
    "dll": "c32b61b7e1d7c30c31ee3a8472b544e6538d3bddc57e2caa4a681f3426bdf7dc",
    "dylib": "61120684786a7c14d40052f3625d7a87bf79936521f80276566d25b695288173",
    "so": "9f9a245648c6472703504096abb62277077ffa7416d2d85448247951c5fd1d5a",
}


def fetch(project, source, name, digest):
    target = Path(project, name)
    if target.exists():
        if hashlib.sha256(target.read_bytes()).hexdigest() != digest:
            raise SystemExit(f"Unexpected checksum for {target}. Move it aside before retrying.")
        return
    print(f"Downloading {name}")
    with urlopen(f"https://raw.githubusercontent.com/{source}/{name}", timeout=45) as response:
        data = response.read()
    if hashlib.sha256(data).hexdigest() != digest:
        raise SystemExit(f"Checksum mismatch for {name}")
    target.parent.mkdir(parents=True, exist_ok=True)
    with target.open("xb") as stream:
        stream.write(data)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("project", nargs="?")
    parser.add_argument("--native-tests", action="store_true")
    args = parser.parse_args()
    fetch(".", "gradle/gradle/v9.9.4", "gradle/wrapper/gradle-wrapper.jar", WRAPPER)
    if args.project == "respotified":
        fetch("android/respotified", DEXKIT, "libs/dexkit-android.aar",
              "3b3516942854ebe7bd7451ec8eae1a731572a659c3e66cf5bc13d03bf8edfd5e")
        if args.native_tests:
            for ext, digest in NATIVE.items():
                fetch("android/respotified", DEXKIT, f"app/src/test/jniLibs/libdexkit.{ext}", digest)
