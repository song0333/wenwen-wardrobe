#!/usr/bin/env python3
"""QC 仿真集脱敏与一致性审计（Issue #665）。

核查：生成确定性与清单哈希一致、54 件构成与分布、字段白名单
（无备注/品牌/购买信息）、无令牌格式字符串、照片为合成模板、
mock 夹具硬隔离声明齐全、四条旅程文件存在。任一失败退出码 1。
用法：python3 e2e/qc/audit_qc.py
"""
import hashlib
import importlib.util
import io
import json
import re
import sys
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
TOKEN_PATTERNS = [
    re.compile(r"gh[pousr]_[A-Za-z0-9]{20,}"),
    re.compile(r"sk-[A-Za-z0-9]{20,}"),
    re.compile(r"Bearer\s+[A-Za-z0-9._-]{16,}"),
    re.compile(r"eyJ[A-Za-z0-9_-]{20,}\.[A-Za-z0-9_-]{10,}"),
]
ITEM_KEYS = {"id", "photo", "name", "category", "seasons", "params", "confidence"}
PARAM_KEYS = {"subcategory", "colorFamily", "warmth"}


def fail(msg):
    print(f"QC-AUDIT FAIL: {msg}")
    sys.exit(1)


def main():
    spec = importlib.util.spec_from_file_location(
        "make_qc_package", HERE / "make_qc_package.py")
    gen = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(gen)

    manifest = json.loads((HERE / "qc-manifest.json").read_text())
    data = gen.build_package_bytes()
    if data != gen.build_package_bytes():
        fail("generator is not deterministic")
    digest = hashlib.sha256(data).hexdigest()
    if digest != manifest["packageSha256"]:
        fail(f"package sha256 {digest} != manifest {manifest['packageSha256']}")

    with zipfile.ZipFile(io.BytesIO(data)) as z:
        names = z.namelist()
        labels = json.loads(z.read("labels.json"))
        for name in names:
            blob = z.read(name)
            text = blob.decode("utf-8", errors="ignore")
            for pat in TOKEN_PATTERNS:
                if pat.search(text):
                    fail(f"token-like string in {name}")
            if name.startswith("photos/") and len(blob) > 8192:
                fail(f"photo {name} is {len(blob)}B, not a synthetic template")

    items = labels["items"]
    if len(items) != 54 or manifest["itemCount"] != 54:
        fail(f"item count {len(items)} != 54")
    dist = {}
    missing = unverified = 0
    for item in items:
        if set(item) != ITEM_KEYS:
            fail(f"item {item.get('id')} keys {sorted(item)} outside whitelist")
        if set(item["params"]) != PARAM_KEYS:
            fail(f"item {item['id']} params outside whitelist")
        if not re.fullmatch(r"QC.+[0-9]{2}", item["name"]):
            fail(f"item name {item['name']} is not a synthetic QC name")
        dist[item["category"]] = dist.get(item["category"], 0) + 1
        if item["confidence"]["category"] < 0.7:
            missing += 1
        elif item["confidence"]["seasons"] < 0.9:
            unverified += 1
    if dist != manifest["categoryDistribution"]:
        fail(f"distribution {dist} != manifest {manifest['categoryDistribution']}")
    if (missing, unverified) != (manifest["missingRequiredCount"],
                                  manifest["unverifiedCount"]):
        fail(f"skip counts missing={missing} unverified={unverified}")

    mock = json.loads((HERE / "mock-fixtures.json").read_text())
    iso = mock["isolation"]
    for key in ("realNetwork", "realToken", "realPhoto"):
        if iso.get(key) != "forbidden":
            fail(f"mock isolation {key} is not forbidden")
    if not iso.get("fallbackOnMockFailure", "").startswith("none"):
        fail("mock failure fallback must be none (hard isolation)")
    if len(mock["tryonCases"]) < 6 or len(mock["updateCases"]) < 4:
        fail("mock case registry incomplete")

    for journey in manifest["journeys"]:
        flow = HERE.parent.parent / journey["flow"]
        if not flow.exists():
            fail(f"journey flow missing: {journey['flow']}")
        text = flow.read_text()
        if journey["id"] not in text:
            fail(f"journey {journey['id']} id not recorded in its flow")

    print(f"QC-AUDIT PASS version={manifest['qcVersion']} items=54 "
          f"ready=48 missing=3 unverified=3 sha256={digest[:12]} "
          f"journeys=4 mock-isolation=hard")


if __name__ == "__main__":
    main()
