Local diagnostic USB driver

Source commit: 1a8369f8688443a500527059167d2f66ca27535f (official NUT master).
Source archive: ../local/driver-cache/nut-source-1a8369f86.tar.gz
Patch: fast-usb-read.patch
Driver identification: 0.55-winnut-fast-usb-read

The patch skips the 10 ms delay after small Armac/Richcomm USB reads on
Windows. The existing synchronous USB interrupt read still blocks waiting
for the next USB report. No UPS power, shutdown or battery-test commands
were added or changed. This build includes USB support only.

Rebuild in Linux/WSL using ./build.sh with MinGW-w64, Autotools and make.
The include directory supplies public headers, and dlltool generates import libraries
from the checked-in export declarations. No binary imports are committed. Header sources:
https://github.com/libusb/libusb/tree/v1.0.28
https://github.com/msys2/MINGW-packages/tree/master/mingw-w64-libsystre
https://github.com/laurikari/tre/tree/v0.9.0

The exact currently installed native runtime is pinned in ../runtime.lock.json and
cached under ../local/runtime. Rebuilt drivers go into ../build, not the live installation.
