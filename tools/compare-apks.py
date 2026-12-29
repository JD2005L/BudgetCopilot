#!/usr/bin/env python3
"""Says whether two APKs hold exactly the same files. Signatures are left out: they always differ.

  compare-apks.py PUBLISHED.apk REBUILT.apk
"""
import hashlib
import re
import sys
import zipfile

SIGNATURE = re.compile(r"META-INF/([^/]+\.(SF|RSA|EC|DSA)|MANIFEST\.MF)")


def contents(path):
    with zipfile.ZipFile(path) as z:
        return {n: hashlib.sha256(z.read(n)).hexdigest() for n in z.namelist() if not SIGNATURE.fullmatch(n)}


if len(sys.argv) != 3:
    sys.exit(__doc__)
a, b = map(contents, sys.argv[1:])
different = sorted(n for n in a.keys() | b.keys() if a.get(n) != b.get(n))
for n in different:
    print("only in the first: " if n not in b else "only in the second:" if n not in a else "different:         ", n)
if different:
    sys.exit(1)
print(f"The same: all {len(a)} files match.")
