#!/usr/bin/env python3
"""The words and numbers that go with a release.

  release-info.py check v1.2.3   the tag matches version.properties and releases/1.2.3.txt exists
  release-info.py write DIR      DIR/release.json (read by the app) and DIR/notes.md, for DIR/BudgetCopilot.apk

releases/VERSION.txt says what changed, in plain words, one sentence per line.
"""
import datetime
import hashlib
import json
import pathlib
import re
import subprocess
import sys

root = pathlib.Path(__file__).resolve().parent.parent


def version():
    values = dict(re.findall(r"^(\w+)=(.+)$", (root / "version.properties").read_text(), re.M))
    return int(values["versionCode"]), values["versionName"].strip()


def changes(name):
    file = root / "releases" / f"{name}.txt"
    if not file.exists():
        sys.exit(f"{file.relative_to(root)} is missing: say what changed, one sentence per line")
    lines = [line.strip() for line in file.read_text().splitlines() if line.strip()]
    if not lines:
        sys.exit(f"{file.relative_to(root)} is empty")
    return lines


def earlier(name):
    """The versions before this one, newest first, for a phone that skipped some."""
    number = lambda v: tuple(map(int, v.split(".")))
    names = sorted((f.stem for f in (root / "releases").glob("*.txt") if number(f.stem) < number(name)), key=number, reverse=True)
    return [{"versionName": n, "changes": changes(n)} for n in names[:20]]


def main():
    code, name = version()
    if sys.argv[1:2] == ["check"] and len(sys.argv) == 3:
        if sys.argv[2] != f"v{name}":
            sys.exit(f"the tag is {sys.argv[2]} but version.properties says {name}")
        changes(name)
        print(f"{name} ({code})")
    elif sys.argv[1:2] == ["write"] and len(sys.argv) == 3:
        out = pathlib.Path(sys.argv[2])
        apk = (out / "BudgetCopilot.apk").read_bytes()
        commit = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()
        digest = hashlib.sha256(apk).hexdigest()
        info = {
            "versionCode": code,
            "versionName": name,
            "sha256": digest,
            "size": len(apk),
            "commit": commit,
            "changes": changes(name),
            "earlier": earlier(name),
            "publishedAt": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        }
        (out / "release.json").write_text(json.dumps(info, indent=2) + "\n")
        (out / "notes.md").write_text(
            "".join(f"- {c}\n" for c in info["changes"])
            + "\n[How to install it](https://jd2005l.github.io/BudgetCopilot/), one step at a time. Google will warn that it doesn't know this app, and the guide explains why.\n\n"
            + f"Built from commit `{commit}`. SHA-256 of the APK: `{digest}`. "
            + "[How to check this app yourself](https://github.com/JD2005L/BudgetCopilot/blob/main/CHECK-IT-YOURSELF.md).\n"
        )
        print(json.dumps(info, indent=2))
    else:
        sys.exit(__doc__)


main()
