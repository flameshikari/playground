"""Check project sources without importing SDKs or walking vendor directories."""

import json
import subprocess
from pathlib import Path
from xml.etree import ElementTree

files = subprocess.check_output(
    ["git", "ls-files", "-co", "--exclude-standard", "-z", "--", "android", "firmware", "hass", "software", "tools", "containers"]
)
for name in files.decode().split("\0"):
    path = Path(name)
    if not path.is_file() or path.is_symlink():
        continue
    match path.suffix:
        case ".py":
            compile(path.read_bytes(), name, "exec")
        case ".sh":
            subprocess.run(["bash", "-n", name], check=True)
        case ".json":
            json.loads(path.read_bytes())
        case ".xml":
            ElementTree.parse(path)
