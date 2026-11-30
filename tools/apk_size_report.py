#!/usr/bin/env python3
"""Where an APK's size comes from, and roughly what one phone type would download.

Usage: python3 tools/apk_size_report.py path/to/app.apk [--markdown]

An APK is a zip, so this reads the compressed size of every file and groups them. The "one phone"
estimate keeps everything except the native libraries of the other chip types (a Play Store install
delivers only the matching one), so it approximates a release download from a debug build.
"""
import sys
import zipfile
from collections import defaultdict


def mb(n):
    return f"{n / 1_000_000:.1f} MB"


def category(name):
    if name.startswith("lib/"):
        return "native libs " + name.split("/")[1]
    if name.endswith(".dex"):
        return "code (dex)"
    if name.startswith("res/") or name == "resources.arsc":
        return "resources"
    if name.startswith("assets/"):
        return "assets"
    if name.startswith("META-INF/"):
        return "signing/meta"
    return "other"


def main():
    path = sys.argv[1]
    md = "--markdown" in sys.argv
    cats = defaultdict(int)
    files = []
    with zipfile.ZipFile(path) as z:
        for i in z.infolist():
            cats[category(i.filename)] += i.compress_size
            files.append((i.compress_size, i.filename))
    total = sum(cats.values())
    abis = sorted(c.split(" ")[-1] for c in cats if c.startswith("native libs"))
    out = []
    out.append(f"APK size (compressed): {mb(total)}")
    out.append("")
    rows = sorted(cats.items(), key=lambda kv: -kv[1])
    out += [f"| {k} | {mb(v)} |" if md else f"{mb(v):>10}  {k}" for k, v in rows] if not md else (["| What | Size |", "|---|---|"] + [f"| {k} | {mb(v)} |" for k, v in rows])
    out.append("")
    base = sum(v for k, v in cats.items() if not k.startswith("native libs"))
    for abi in abis:
        out.append(f"One {abi} phone would download about {mb(base + cats['native libs ' + abi])}")
    out.append("")
    out.append("Biggest files:")
    for size, name in sorted(files, reverse=True)[:12]:
        out.append(f"  {mb(size):>9}  {name}")
    print("\n".join(out))


if __name__ == "__main__":
    main()
