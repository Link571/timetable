"""Measure the build or verify a locally signed release candidate."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import subprocess

# Official timetable-v2.3.3.apk, SHA-256 4ca98276edc9c841bb431b80bb7174ca82ca92b2dd984996043445985ddf7813
BASE_SIZE = 50_566_608
CERTIFICATE = "1100b08b02ace162f759919b74a68123d58086cd2268374ee5894d5a4c80dc3e"
PACKAGE = "io.github.link571.timetable"


def tool(name, *args):
    directory = Path(os.environ["ANDROID_HOME"]) / "build-tools" / "35.0.0"
    if os.name == "nt":
        name += ".bat" if name == "apksigner" else ".exe"
    return subprocess.check_output([str(directory / name), *args], encoding="utf-8")


def verify(path, tag):
    if not re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+", tag):
        raise SystemExit("需要正式版本标签，例如 v2.3.4")
    certs = tool("apksigner", "verify", "--print-certs", str(path))
    digests = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]{64})\s*$",
                         certs, re.MULTILINE)
    if [value.lower() for value in digests] != [CERTIFICATE]:
        raise SystemExit("发布签名与 v2.3.3 的唯一签名证书不一致")
    package = tool("aapt", "dump", "badging", str(path)).splitlines()[0]
    if not package.startswith(f"package: name='{PACKAGE}' ") or f" versionName='{tag}' " not in package + " ":
        raise SystemExit("包名或版本与候选标签不符")
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    return f"\n{tag} 包名和签名验证通过。\n\n证书 SHA-256 `{CERTIFICATE}`\n\nAPK SHA-256 `{digest}`"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    parser.add_argument("--verify-tag")
    args = parser.parse_args()
    size = args.apk.stat().st_size
    if size == 0:
        raise SystemExit("APK 为空")
    delta = size - BASE_SIZE
    percent = delta / BASE_SIZE * 100
    label = "已签名候选包" if args.verify_tag else "未签名 Release"
    summary = (f"### {label} 体积\n\n{size:,} B（{size / 2**20:.2f} MiB），"
               f"对比 v2.3.3 正式包（{BASE_SIZE:,} B）变化 {delta:+,} B（{percent:+.2f}%）。")
    if percent > 5:
        print(f"::warning::APK 体积比 v2.3.3 增长 {percent:.2f}%，请检查依赖与资源")
    if args.verify_tag is not None:
        summary += "\n" + verify(args.apk, args.verify_tag)
    print(summary)
    if "GITHUB_STEP_SUMMARY" in os.environ:
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as output:
            print(summary, file=output)


if __name__ == "__main__":
    main()
