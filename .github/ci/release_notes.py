"""Extract only the release entry matching the pushed tag."""
from pathlib import Path
import re
import sys


def notes(tag, changelog):
    if not re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+", tag):
        raise SystemExit("Expected a vX.Y.Z release tag")
    sections = re.split(r"^## +", changelog, flags=re.MULTILINE)[1:]
    entries = [s.partition("\n")[2].strip() for s in sections if s.partition("\n")[0].strip() == tag]
    if len(entries) != 1 or not entries[0]:
        raise SystemExit(f"Expected one non-empty '## {tag}' section in CHANGELOG.md")
    return f"""# 课程表 {tag}

**请选择一个安装包下载**

- `timetable-arm64-v8a.apk` 适用于支持 64 位 ARM 应用的设备，体积更小。
- `timetable-universal.apk` 包含全部四种架构。不确定设备架构时请选择此包。

两个版本都支持离线课表识别。可使用 `SHA256SUMS.txt` 核对下载文件。

{entries[0]}"""


if __name__ == "__main__":
    print(notes(sys.argv[1], Path("CHANGELOG.md").read_text(encoding="utf-8")))
