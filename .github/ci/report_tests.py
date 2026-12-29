"""Summarize Gradle JUnit XML, including partial reports from failed runs."""
import argparse
import os
from pathlib import Path
import xml.etree.ElementTree as ET


def summarize(directory, required):
    cases = []
    for report in sorted(directory.rglob("TEST-*.xml")):
        cases.extend(ET.parse(report).iter("testcase"))
    passed = set()
    failed = skipped = 0
    for case in cases:
        if case.find("failure") is not None or case.find("error") is not None:
            failed += 1
        elif case.find("skipped") is not None:
            skipped += 1
        else:
            passed.add(case.get("classname", "") + "#" + case.get("name", ""))
    missing = sorted(set(required) - passed)
    return len(cases), failed, skipped, missing


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("directory", type=Path)
    parser.add_argument("--require", action="append", default=[])
    args = parser.parse_args()
    total, failed, skipped, missing = summarize(args.directory, args.require)
    count = total - failed - skipped
    summary = ("| 总计 | 通过 | 失败（含错误） | 跳过 |\n"
               "| ---: | ---: | ---: | ---: |\n"
               f"| {total} | {count} | {failed} | {skipped} |\n")
    for name in args.require:
        summary += f"\n- `{name}` {'未通过或未运行' if name in missing else '通过'}"
    print(summary)
    if "GITHUB_STEP_SUMMARY" in os.environ:
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as output:
            print(summary, file=output)
    if not count or failed or missing:
        raise SystemExit("没有通过的测试、存在失败，或必要迁移用例未通过。")


if __name__ == "__main__":
    main()
