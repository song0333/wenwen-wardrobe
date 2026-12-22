#!/usr/bin/env python3
"""生成物一键同步（Issue #454 PR B）。

一条命令同步四件套生成物并校验一致，消掉「改一处漏三处」的 CI 红：
  python3 scripts/sync-artifacts.py            # 同步 baseline manifest + 校验
  python3 scripts/sync-artifacts.py --check    # 只校验不写（漂移退出 1）
  python3 scripts/sync-artifacts.py --refresh-local-fingerprint
      # 今日页像素已由 Roborazzi 逐张证明不变时，只刷 local manifest
      # 指纹字段，保留 captured_at 与图片哈希，不冒充重截。
local-screenshots 指纹过期默认只报告不自动刷：像素真变了必须重截，
自动刷指纹会把旧图冒充新图。
"""
import argparse
import json
import re
import subprocess
import sys
from pathlib import Path
from importlib import import_module

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(Path(__file__).resolve().parent))


def run(cmd):
    p = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True)
    print((p.stdout + p.stderr).strip())
    return p.returncode


def counts():
    catalog = json.loads((ROOT / "docs/screenshot-baseline/catalog.json").read_text())
    entries = catalog["images"]
    disk = list((ROOT / "app/src/test/screenshots").glob("*.png"))
    manifest = json.loads((ROOT / "docs/screenshot-baseline/baseline-manifest.json").read_text())
    m_entries = manifest["images"]
    freeze = (ROOT / "docs/SCREENSHOT-BASELINE-FREEZE.md").read_text()
    m = re.search(r"(\d+) 张 Roborazzi", freeze)
    return {"catalog": len(entries), "disk": len(disk),
            "manifest": len(m_entries), "freeze_doc": int(m.group(1)) if m else None}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true", help="只校验不写")
    ap.add_argument("--refresh-local-fingerprint", action="store_true")
    args = ap.parse_args()
    rc = 0
    if not args.check:
        rc |= run(["python3", "scripts/screenshot-baseline-manifest.py", "--write"])
    rc |= run(["python3", "scripts/screenshot-baseline-manifest.py", "--check"])
    c = counts()
    print(f"counts catalog={c['catalog']} disk={c['disk']} manifest={c['manifest']} freeze_doc={c['freeze_doc']}")
    if len({c['catalog'], c['disk'], c['manifest'], c['freeze_doc']}) != 1:
        print("[BLOCKED] ARTIFACT_SET: 四件套计数不一致，先补 catalog/基准/冻结文档再同步")
        rc = 1
    # local manifest 指纹
    local_path = ROOT / "local-screenshots/manifest.json"
    if local_path.exists():
        local = json.loads(local_path.read_text())
        current = import_module("screenshot-fingerprint").fingerprint()
        if local.get("today_input_fingerprint") != current:
            if args.refresh_local_fingerprint and not args.check:
                local["today_input_fingerprint"] = current
                local_path.write_text(json.dumps(local, indent=2, ensure_ascii=False) + "\n")
                print("local manifest 指纹已刷新（保留 captured_at 与图片哈希）")
            else:
                print("[BLOCKED] MANIFEST_STALE: local-screenshots 指纹过期；"
                      "像素真变先重截，像素已证明不变用 --refresh-local-fingerprint")
                rc = 1
        else:
            print("local manifest 指纹一致")
    print("sync-artifacts PASS" if rc == 0 else "sync-artifacts BLOCKED")
    return rc


if __name__ == "__main__":
    sys.exit(main())
