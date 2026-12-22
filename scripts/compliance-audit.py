#!/usr/bin/env python3
"""合规审计（Issue #454）：开放 PR 预检锚点与当前 head 一致性。

巡检每轮调用；任一 PR 不合规退出码 1 并输出 [BLOCKED]，合入前必须
审计通过。检查项：PR 正文含绑定当前 head（短 SHA 或全 SHA）的预检
记录（tona run 或 preflight receipt/profile 字样与 head 同现）。
只写「已预检」无 head 锚点判不合规。
用法：python3 scripts/compliance-audit.py [--repo song0333/wenwen-wardrobe]
"""
import argparse
import json
import re
import subprocess
import sys


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", default="song0333/wenwen-wardrobe")
    ap.add_argument("--pr", type=int, help="只审计指定 PR")
    args = ap.parse_args()
    out = subprocess.run(
        ["gh", "pr", "list", "--repo", args.repo, "--state", "open",
         "--json", "number,title,headRefOid,body"],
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
        head, body = pr["headRefOid"], pr["body"] or ""
        short = head[:7]
        anchored = short in body or head in body
        has_record = bool(re.search(r"preflight|预检", body, re.I)) and "profile" in body.lower()
        ok = anchored and has_record
        print(f"PR #{pr['number']} head={short} anchor={'OK' if anchored else 'STALE/MISSING'} "
              f"record={'OK' if has_record else 'MISSING'} -> {'PASS' if ok else 'BLOCKED'}")
        if not ok:
            bad.append(pr["number"])
    if bad:
        print(f"[BLOCKED] 不合规 PR: {bad}，预检锚点未绑当前 head，禁止合入，"
              "补跑预检并更新 PR 正文锚点后重审")
        return 1
    print("compliance audit PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
