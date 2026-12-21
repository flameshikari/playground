#!/usr/bin/env python3
"""Save all authored client changes against the pinned upstream tree."""
import subprocess
from pathlib import Path

root = Path(__file__).resolve().parents[1]
client = root / 'client'
base = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=root / 'vendor/nutdesk').decode().strip()
actual = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=client).decode().strip()
if actual != base:
    raise SystemExit('Prepared client no longer matches the pinned upstream commit.')
patch = subprocess.check_output(['git', 'diff', '--no-ext-diff', 'HEAD'], cwd=client)
for name in subprocess.check_output(['git', 'ls-files', '--others', '--exclude-standard', '-z'], cwd=client).decode().split('\0'):
    if not name:
        continue
    result = subprocess.run(['git', 'diff', '--no-index', '--no-ext-diff', '--', '/dev/null', name], cwd=client, stdout=subprocess.PIPE)
    if result.returncode not in (0, 1):
        raise SystemExit(f'Cannot export {name}')
    patch += result.stdout
(root / 'client.patch').write_bytes(patch)
print(f'Updated client.patch against {base[:12]} ({len(patch)} bytes).')
