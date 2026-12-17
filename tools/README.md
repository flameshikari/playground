# Repository checks

Run `make check` at the repository root with Git, Python 3.11+, GNU Make, Bash and a C++17 compiler. This runs source checks and hardware-independent tests. Use `git config --local core.hooksPath .githooks` in a new clone to run the index check before each commit.

`check_index.py` checks staged files, including forced additions. It rejects ignored files, binary data, Git LFS pointers and private key headers. `htmlol-media.txt` lists the exact existing static assets required by the HTML demos.

`android_deps.py` fetches SHA-256-verified binary dependencies into ignored paths. Run `make build-android` at the repository root to bootstrap and build all Android apps.
