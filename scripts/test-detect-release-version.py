#!/usr/bin/env python3
"""detect-release-version.py 自测（Issue #285）。"""
import importlib.util
from pathlib import Path

spec = importlib.util.spec_from_file_location(
    "detect", Path(__file__).with_name("detect-release-version.py"))
detect = importlib.util.module_from_spec(spec)
spec.loader.exec_module(detect)

CHANGELOG = """# 文文衣橱更新记录

## 未发布

## v0.1.0-test.32（2026-12-21）

多了什么：
- 新功能说明足够长，满足发版日志长度门禁。

## v0.1.0-test.31（2026-12-20）

旧版。
"""

cases = [
    ("新测试版自动发", CHANGELOG, {"v0.1.0-test.31"}, "true"),
    ("已有 tag 跳过", CHANGELOG, {"v0.1.0-test.32", "v0.1.0-test.31"}, "false"),
    ("更高 tag 已存在拒绝倒退", CHANGELOG, {"v0.1.0-test.33"}, "false"),
    ("稳定版不自动发", CHANGELOG.replace("v0.1.0-test.32", "v0.1.0"), set(), "false"),
    ("无版本标题跳过", "# 更新记录\n\n## 未发布\n", set(), "false"),
    ("小序号测试版可发", CHANGELOG.replace("test.32", "test.31.1"),
     {"v0.1.0-test.31"}, "true"),
]
failed = 0
for name, changelog, tags, expected in cases:
    result = detect.decide(changelog, tags)
    ok = result["should_release"] == expected
    print(f"{'PASS' if ok else 'FAIL'} {name}: {result}")
    failed += 0 if ok else 1
# 补齐漏发与未发布区块限定（codex 终审 P1/P2）
multi = CHANGELOG.replace("## v0.1.0-test.31", "## v0.1.0-test.33（2026-12-22）\n\n更新。\n\n## v0.1.0-test.31")
result = detect.decide_all(multi, {"v0.1.0-test.31"})
ok = result["tags_json"] == '["v0.1.0-test.32", "v0.1.0-test.33"]'
print(f"{'PASS' if ok else 'FAIL'} 漏发补齐升序: {result}")
failed += 0 if ok else 1
result = detect.decide_all(CHANGELOG.replace("## 未发布\n", ""), set())
ok = result["should_release"] == "false"
print(f"{'PASS' if ok else 'FAIL'} 无未发布区块不发: {result}")
failed += 0 if ok else 1
raise SystemExit(1 if failed else 0)
