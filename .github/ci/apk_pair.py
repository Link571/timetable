"""Validate the two independently installable APKs before signing or publishing."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import zipfile

from apk import BASE_SIZE, PACKAGE, tool, verify

ARM = "arm64-v8a"
ALL = {ARM, "armeabi-v7a", "x86", "x86_64"}


def inspect(path, expected):
    badging = tool("aapt", "dump", "badging", str(path))
    info = dict(re.findall(r"(\w+)='([^']*)'", badging.splitlines()[0]))
    if info.get("name") != PACKAGE or "application-debuggable" in badging:
        raise SystemExit(f"{path}: unexpected package or debuggable build")
    with zipfile.ZipFile(path) as apk:
        libs = {n for n in apk.namelist() if n.startswith("lib/") and n.endswith(".so")}
        models = {n for n in apk.namelist() if n.startswith("assets/mlkit-google-ocr-models/")}
        if {n.split("/")[1] for n in libs} != expected:
            raise SystemExit(f"{path}: unexpected ABI set")
        for abi in expected:
            if f"lib/{abi}/libmlkit_google_ocr_pipeline.so" not in libs:
                raise SystemExit(f"{path}: missing OCR library for {abi}")
        if not any("chinese" in n for n in models):
            raise SystemExit(f"{path}: missing Chinese OCR model")
        common = models | {n for n in libs if n.startswith(f"lib/{ARM}/")}
        hashes = {n: hashlib.sha256(apk.read(n)).digest() for n in common}
    return info["versionName"], int(info["versionCode"]), hashes


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("directory", type=Path)
    parser.add_argument("--expected-tag", help="Expected version of an unsigned build")
    parser.add_argument("--verify-tag", help="Require signed release files matching this tag")
    args = parser.parse_args()
    fmt = "timetable-{}.apk" if args.verify_tag else "app-{}-release-unsigned.apk"
    arm, full = [args.directory / fmt.format(abi) for abi in (ARM, "universal")]
    if set(args.directory.glob("*.apk")) != {arm, full}:
        raise SystemExit("Expected exactly one arm64-v8a and one universal APK")
    version, code, hashes = inspect(full, ALL)
    if args.expected_tag and version != args.expected_tag:
        raise SystemExit("Tag does not match the APK version")
    if inspect(arm, {ARM}) != (version, code, hashes):
        raise SystemExit("Version, ARM64 libraries or offline OCR models differ")
    small, large = arm.stat().st_size, full.stat().st_size
    summary = (f"### {version} ({code}) · Release APK\n\n"
               f"| 架构 | 字节 | MB |\n|---|---:|---:|\n"
               f"| arm64-v8a | {small:,} | {small/1e6:.2f} |\n"
               f"| universal | {large:,} | {large/1e6:.2f} |\n\n"
               f"ARM64 下载体积减少 {(1-small/large)*100:.2f}%。"
               f"通用包相对 v2.3.3 变化 {(large/BASE_SIZE-1)*100:+.2f}%。")
    if large > BASE_SIZE * 1.05:
        print("::warning::Universal APK grew over 5% since v2.3.3")
    if args.verify_tag:
        for path in (arm, full):
            summary += f"\n\n#### {path.name}\n" + verify(path, args.verify_tag)
    print(summary)
    if "GITHUB_STEP_SUMMARY" in os.environ:
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as output:
            print(summary, file=output)


if __name__ == "__main__":
    main()
