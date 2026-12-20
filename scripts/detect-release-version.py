#!/usr/bin/env python3
"""从 CHANGELOG.md 检测是否需要自动发版（Issue #285）。

规则：
- 候选版本是「未发布」之后第一个 `## vX.Y.Z...` 标题。
- 只有测试版（-test.N 或 -test.N.M）允许自动发版；稳定版保留手动打 tag，
  防止更新日志合入误发朋友机 stable 渠道。
- 候选 tag 已存在则跳过：普通文档改动、旧版本日志修订不重复发版。
- 候选版本必须大于所有已有同基线测试 tag，versionCode 只增不减。

用法：
  detect-release-version.py [--changelog CHANGELOG.md] [--tags-file tags.txt]
输出 key=value 行，供 GitHub Actions 写入 GITHUB_OUTPUT：
  should_release=true|false
  version=0.1.0-test.32（无候选时为空）
  tag=v0.1.0-test.32
  reason=中文原因
"""
import argparse
import re
import sys
from pathlib import Path

HEADING = re.compile(r"^## v(\d+\.\d+\.\d+(?:-test\.\d+(?:\.\d)?)?)(?:（[^）]*）)?\s*$", re.MULTILINE)
TEST_VERSION = re.compile(r"^(\d+)\.(\d+)\.(\d+)-test\.(\d+)(?:\.(\d))?$")


def candidate_versions(changelog: str) -> list[str]:
    """只认「未发布」标题之后的版本标题；没有未发布区块则无候选。"""
    marker = re.search(r"^## 未发布\s*$", changelog, re.MULTILINE)
    if not marker:
        return []
    return HEADING.findall(changelog[marker.end():])


def candidate_version(changelog: str) -> str | None:
    versions = candidate_versions(changelog)
    return versions[0] if versions else None


def version_code(version: str) -> int | None:
    match = TEST_VERSION.match(version)
    if not match:
        return None
    major, minor, patch, test_n, sub = match.groups()
    base = int(major) * 10000 + int(minor) * 100 + int(patch)
    return base * 1000 + int(test_n) * 10 + int(sub or 0)


def decide(changelog: str, existing_tags: set[str]) -> dict:
    version = candidate_version(changelog)
    if version is None:
        return {"should_release": "false", "version": "", "tag": "",
                "reason": "CHANGELOG 没有版本标题，跳过"}
    tag = f"v{version}"
    if not TEST_VERSION.match(version):
        return {"should_release": "false", "version": version, "tag": tag,
                "reason": f"{tag} 是稳定版，保留手动打 tag，不自动发朋友机渠道"}
    if tag in existing_tags:
        return {"should_release": "false", "version": version, "tag": tag,
                "reason": f"{tag} 已发布，跳过不重复发版"}
    code = version_code(version)
    newer = [t for t in existing_tags
             if (c := version_code(t.removeprefix("v"))) is not None and c >= code]
    if newer:
        return {"should_release": "false", "version": version, "tag": tag,
                "reason": f"已有更高或相同版本 tag {sorted(newer)[-1]}，拒绝倒退发版"}
    return {"should_release": "true", "version": version, "tag": tag,
            "reason": f"{tag} 是未发布的新测试版，自动发版"}


def decide_all(changelog: str, existing_tags: set[str]) -> dict:
    """补齐漏发：返回所有未打 tag、且大于已有最高测试版的测试版本（升序）。

    并发组可能丢弃排队中的工作流运行（codex 终审 P1），下一次运行靠
    本函数把漏掉的版本一并补发，不依赖每次合入都得到一次运行。
    """
    import json
    codes = [c for t in existing_tags
             if (c := version_code(t.removeprefix("v"))) is not None]
    floor = max(codes, default=-1)
    tags = []
    for version in candidate_versions(changelog):
        code = version_code(version)
        if code is None or f"v{version}" in existing_tags or code <= floor:
            continue
        tags.append((code, f"v{version}"))
    tags = [tag for _, tag in sorted(set(tags))]
    return {"should_release": "true" if tags else "false",
            "tags_json": json.dumps(tags),
            "tag": tags[0] if tags else "",
            "version": tags[0].removeprefix("v") if tags else "",
            "reason": (f"待自动发版 {', '.join(tags)}" if tags
                       else decide(changelog, existing_tags)["reason"])}


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--changelog", default="CHANGELOG.md")
    parser.add_argument("--tags-file", help="已有 tag 列表文件，一行一个；缺省读 stdin")
    args = parser.parse_args()
    changelog = Path(args.changelog).read_text(encoding="utf-8")
    raw = Path(args.tags_file).read_text(encoding="utf-8") if args.tags_file else sys.stdin.read()
    tags = {line.strip() for line in raw.splitlines() if line.strip()}
    result = decide_all(changelog, tags)
    for key in ("should_release", "version", "tag", "tags_json", "reason"):
        print(f"{key}={result[key]}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
