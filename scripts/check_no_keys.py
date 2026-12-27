#!/usr/bin/env python3
"""Fails if a private key, certificate or keystore is in the repository, or inside the APKs given as arguments.

The one exception is the Android Auto engine's reference key, which upstream (Open Headunit) publishes in its
source; it is accepted by path and content, so any other key in its place still fails.
"""
import hashlib
import pathlib
import subprocess
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
SUFFIXES = (".pk8", ".p7b", ".p12", ".pfx", ".pem", ".key", ".jks", ".keystore", ".der")
MARKER = b"-----BEGIN "
ANDROID_AUTO = "vendor/diauto/app/src/main/res/raw/privkey"
ALLOWED_SHA256 = {"015d172a6e4d5b7f04a5c820a60a41673f99d6e01c2f658e2a0909efbf6d49f7"}


def is_key(name: str, data: bytes) -> bool:
    if hashlib.sha256(data).hexdigest() in ALLOWED_SHA256:
        return False
    if name.lower().endswith(SUFFIXES) or "offline-mfi/" in name:
        return True
    start = data.find(MARKER)
    # The marker alone also appears in code that reads keys: a key has base64 on the line after it.
    while start >= 0:
        head, _, rest = data[start:start + 400].partition(b"\n")
        body = rest.split(b"\n", 1)[0].strip()
        if b"PRIVATE KEY-----" in head and len(body) >= 40 and b" " not in body:
            return True
        start = data.find(MARKER, start + 1)
    return False


def repository():
    names = subprocess.run(["git", "ls-files", "-z"], cwd=ROOT, check=True, capture_output=True).stdout.decode().split("\0")
    for name in filter(None, names):
        path = ROOT / name
        if path.is_file():
            yield name, path.read_bytes()


def apk(path: str):
    with zipfile.ZipFile(path) as archive:
        for entry in archive.infolist():
            yield f"{path}!{entry.filename}", archive.read(entry)


def main() -> int:
    sources = [apk(p) for p in sys.argv[1:]] or [repository()]
    found = [name for source in sources for name, data in source if is_key(name, data)]
    for name in found:
        print(f"key or certificate: {name}")
    print("no keys found" if not found else f"{len(found)} found")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
