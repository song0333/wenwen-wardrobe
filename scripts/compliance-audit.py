#!/usr/bin/env python3
"""合规审计（Issue #454/#480）：开放 PR 预检锚点与当前 head 一致性。

巡检每轮调用；任一 PR 不合规退出码 1 并输出 [BLOCKED]，合入前必须
审计通过。检查项（#480 机器锚点）：
PR 正文必须含 preflight 产出的机器锚点行：
  preflight-receipt: head=<全SHA> profile=<p> gradle=<pass|exempt>
                     lint=<pass|exempt> target-tests=<pass|exempt>
head 必须等于当前 head；按 PR 改动文件分类（与 preflight 同口径），
code 改动 gradle/lint/target-tests 必须 pass，docs-only 才许 exempt。
缺锚点、过期 head、code 谎报 exempt 一律 BLOCKED。
用法：python3 scripts/compliance-audit.py [--repo song0333/wenwen-wardrobe]
"""
import argparse
import importlib.util
import json
import re
import subprocess
import sys
from pathlib import Path

_spec = importlib.util.spec_from_file_location(
    "preflight", Path(__file__).parent / "preflight.py")
_preflight = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_preflight)
classify = _preflight.classify

ANCHOR_RE = re.compile(
    r"preflight-receipt:\s+head=([0-9a-f]{40})\s+profile=(\S+)\s+"
    r"gradle=(pass|exempt|missing)\s+lint=(pass|exempt|missing)\s+"
    r"target-tests=(pass|exempt|missing)")


def audit_pr(head, body, changed):
    """返回 (ok, 原因列表)。changed 为 PR 改动文件路径列表。"""
    problems = []
    m = ANCHOR_RE.search(body or "")
    if not m:
        return False, ["缺 preflight-receipt 机器锚点行"]
    a_head, profile, gradle, lint, target = m.groups()
    if a_head != head:
        problems.append(f"锚点 head {a_head[:12]} != 当前 head {head[:12]}（过期）")
    scope = classify(changed)
    want_profile = ("hotspot-full" if scope["hotspot"] else
                    "screenshot" if scope["screenshot"] else
                    "code" if scope["code"] else "docs")
    if profile != want_profile:
        problems.append(f"锚点 profile={profile} != 实际分类 {want_profile}")
    if scope["code"]:
        for name, val in (("gradle", gradle), ("lint", lint),
                          ("target-tests", target)):
            if val != "pass":
                problems.append(f"code 改动 {name}={val}，必须 pass（docs-only 才许 exempt）")
    return not problems, problems


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", default="song0333/wenwen-wardrobe")
    ap.add_argument("--pr", type=int, help="只审计指定 PR")
    args = ap.parse_args()
    out = subprocess.run(
        ["gh", "pr", "list", "--repo", args.repo, "--state", "open",
         "--json", "number,title,headRefOid,body,files"],
        capture_output=True, text=True)
    if out.returncode != 0:
        print(f"[BLOCKED] AUDIT_ERROR: gh 查询失败 {out.stderr.strip()[:200]}")
        return 2
    prs = json.loads(out.stdout)
    if args.pr:
        prs = [x for x in prs if x["number"] == args.pr]
    if not prs:
        print("compliance audit PASS: 无开放 PR")
        return 0
    bad = []
    for pr in prs:
        changed = [f["path"] for f in pr.get("files") or []]
        ok, problems = audit_pr(pr["headRefOid"], pr.get("body") or "", changed)
        print(f"PR #{pr['number']} head={pr['headRefOid'][:7]} "
              f"code={classify(changed)['code']} -> {'PASS' if ok else 'BLOCKED'}"
              + ("" if ok else "；" + "；".join(problems)))
        if not ok:
            bad.append(pr["number"])
    if bad:
        print(f"[BLOCKED] 不合规 PR: {bad}，补跑 --with-gradle 预检并把 "
              "preflight-receipt 锚点行更新进 PR 正文后重审，禁止合入")
        return 1
    print("compliance audit PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
