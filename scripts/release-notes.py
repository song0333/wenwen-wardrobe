#!/usr/bin/env python3
"""从 CHANGELOG.md 提取指定版本的详细更新日志，供签名清单和 Release 说明共用。"""
import re
import sys
from pathlib import Path


def extract(changelog: str, version: str) -> str:
    pattern = re.compile(
        rf"^## v{re.escape(version)}(?:（[^）]*）)?\s*\n(.*?)(?=^## |\Z)",
        re.MULTILINE | re.DOTALL,
    )
    match = pattern.search(changelog)
    if not match:
        raise SystemExit(f"CHANGELOG.md 缺少 v{version} 条目，拒绝发版")
    notes = match.group(1).strip()
    if len(notes) < 20:
        raise SystemExit(f"CHANGELOG.md v{version} 条目太短，拒绝发版")
    return notes


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("用法: release-notes.py <version>")
    print(extract(Path("CHANGELOG.md").read_text(encoding="utf-8"), sys.argv[1]))
