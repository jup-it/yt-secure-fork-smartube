"""Verify release APK contents and export only the stable runtime lock for Trivy."""
import hashlib
import re
import struct
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RUNTIME = "ststableReleaseRuntimeClasspath"


def runtime_lock(target):
    source = ROOT / "smarttubetv/gradle.lockfile"
    entries = []
    for line in source.read_text(encoding="utf-8").splitlines():
        module, _, configs = line.partition("=")
        if RUNTIME in configs.split(",") and module != "empty":
            entries.append(module + "=" + RUNTIME)
    if not entries or any(x.startswith(("junit:", "androidx.test:", "org.robolectric:", "org.mockito:")) for x in entries):
        raise SystemExit("Unexpected stable runtime dependency set")
    target.mkdir(parents=True, exist_ok=True)
    (target / "gradle.lockfile").write_bytes(("\n".join(entries) + "\n").encode())
    print(f"Stable runtime dependencies: {len(entries)}")


def classes(data):
    # Resolve class_def -> type_id -> string_id. References alone are not packaged classes.
    def word(offset):
        return struct.unpack_from("<I", data, offset)[0]

    if not data.startswith(b"dex\n"):
        raise ValueError("Invalid DEX")
    for index in range(word(96)):
        type_id = word(word(100) + index * 32)
        string_id = word(word(68) + type_id * 4)
        pos = word(word(60) + string_id * 4)
        while data[pos] & 128:
            pos += 1
        yield data[pos + 1:data.index(0, pos + 1)].decode("ascii", "replace")


def check_apk(path):
    test_classes = set()
    fixtures = set()
    for directory in ROOT.glob("**/src/*"):
        if directory.name not in ("test", "testShared", "androidTest") or "build" in directory.parts:
            continue
        for item in directory.rglob("*"):
            if not item.is_file():
                continue
            parts = item.relative_to(directory).parts
            if parts[0] in ("java", "kotlin") and item.suffix in (".java", ".kt"):
                test_classes.add("L" + "/".join(parts[1:]).rsplit(".", 1)[0])
            elif parts[0] in ("assets", "resources") and item.stat().st_size:
                fixtures.add((item.name, hashlib.sha256(item.read_bytes()).digest()))
    if not test_classes or not fixtures:
        raise SystemExit("Missing test inventory")
    bad = set()
    with zipfile.ZipFile(path) as apk:
        dex = 0
        for name in apk.namelist():
            if re.fullmatch(r"classes[0-9]*\.dex", name):
                dex += 1
                for desc in classes(apk.read(name)):
                    base = desc.rstrip(";").split("$")[0]
                    if (base in test_classes or base.removesuffix("Kt") in test_classes or
                            desc.startswith(("Lorg/junit/", "Landroidx/test/", "Lorg/robolectric/",
                                             "Lcom/google/android/exoplayer2/testutil/"))):
                        bad.add(desc)
            elif re.search(r"(^|/)(test|androidTest|testShared|testFixtures)/|^res/[^/]+/test_", name):
                bad.add(name)
            elif (Path(name).name, hashlib.sha256(apk.read(name)).digest()) in fixtures:
                bad.add(name)
        if not dex or bad:
            raise SystemExit(f"Unexpected release contents: {sorted(bad)[:10]}")
    print(f"OK: {dex} DEX, {len(test_classes)} test source paths, {len(fixtures)} test fixtures")


if __name__ == "__main__":
    check_apk(Path(sys.argv[1]))
    runtime_lock(Path(sys.argv[2]))
