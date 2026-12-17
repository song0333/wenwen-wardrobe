#!/usr/bin/env python3
"""截图输入指纹：覆盖影响整屏截图的全部输入。

本地截图脚本和 CI 对比共用同一算法。指纹防的是误提交过期截图，
不是可信渲染证明：人为把旧图绑定到新指纹仍可绕过，靠人工评审兜底。
"""
import hashlib
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
# 影响截图的输入：UI 源码/资源/主题/导航/数据配置/依赖与构建文件
PATTERNS = [
    "app/src/main",
    "app/build.gradle.kts",
    "build.gradle.kts",
    "settings.gradle.kts",
    "gradle.properties",
    "gradle/libs.versions.toml",
    "gradle/wrapper/gradle-wrapper.properties",
]


def fingerprint(root=ROOT):
    files = []
    for pat in PATTERNS:
        p = root / pat
        if p.is_dir():
            files += [f for f in p.rglob("*") if f.is_file()]
        elif p.is_file():
            files.append(p)
    h = hashlib.sha256()
    for f in sorted(files, key=lambda x: str(x.relative_to(root))):
        h.update(str(f.relative_to(root)).encode())
        h.update(b"\0")
        h.update(f.read_bytes())
        h.update(b"\0")
    return h.hexdigest()


if __name__ == "__main__":
    print(fingerprint())
