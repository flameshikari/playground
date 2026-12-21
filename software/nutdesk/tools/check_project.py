#!/usr/bin/env python3
"""Check the unified layout without Windows, installed services, or a connected UPS."""
import hashlib
import json
import re
from pathlib import Path
from xml.etree import ElementTree

root = Path(__file__).resolve().parents[1]
required = [
    'client.patch', 'runtime.lock.json', 'service/NutService.xml', 'driver/build.sh',
    'driver/fast-usb-read.patch', 'service/scripts/Control-NutService.ps1',
    'service/scripts/Deploy-NutService.ps1', 'service/scripts/Run-NutService.ps1',
    'tools/Build-Windows.ps1', 'tools/Test-Windows.ps1',
]
for relative in required:
    assert (root / relative).is_file(), relative
config = ElementTree.parse(root / 'service/NutService.xml').getroot()
assert config.findtext('id') == 'NutService'
assert '%BASE%' in config.findtext('startarguments')
for folder in ('service/etc', 'legacy/nut-original/config'):
    templates = root / folder
    assert not (templates / 'upsd.users').exists(), 'Keep live accounts outside the templates.'
    assert re.findall(r'(?m)^\s*\[([^\]]+)\]', (templates / 'ups.conf').read_text()) == ['ups']
    listeners = re.findall(r'(?im)^\s*LISTEN\s+([^\s]+)', (templates / 'upsd.conf').read_text())
    assert listeners == ['127.0.0.1'], 'Public templates must listen on loopback only.'
    for path in templates.glob('*.conf'):
        assert not re.search(r'(?im)^\s*(?:password|(?:override\.)?ups\.serial|serial)\s*=', path.read_text()), path
example = (root / 'service/etc/upsd.users.example').read_text()
assert re.findall(r'(?im)^\s*password\s*=\s*(.*)$', example) == [
    'REPLACE_WITH_A_RANDOM_PASSWORD', 'REPLACE_WITH_ANOTHER_RANDOM_PASSWORD',
]
assert 'password =' not in (root / 'client.patch').read_text(), 'Check unexpected credential data in client patch.'
lock = json.loads((root / 'runtime.lock.json').read_text())
assert 'backup' not in lock['nut'] and 'NUT-BUILD.json' not in lock['files']
assert lock['nut']['commit'] == '1a8369f8688443a500527059167d2f66ca27535f'
assert lock['files']['NutService.exe'] == lock['winsw']['sha256']
for relative, expected in lock['files'].items():
    file = root / 'local/runtime' / relative
    if file.exists():
        assert hashlib.sha256(file.read_bytes()).hexdigest() == expected, relative
print('PASS: unified layout, WinSW configuration, pinned dependencies, and credential separation.')
