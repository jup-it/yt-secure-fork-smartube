import hashlib
import json
import sys
import zipfile

with zipfile.ZipFile(sys.argv[1]) as apk:
    libraries = []
    for name in sorted(apk.namelist()):
        if name.startswith("lib/") and name.endswith(".so"):
            libraries.append({"path": name, "sha256": hashlib.sha256(apk.read(name)).hexdigest()})
    print(json.dumps({"native_libraries": libraries}, indent=2))
