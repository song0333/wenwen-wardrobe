#!/usr/bin/env python3
"""录截图差异报告（Issue #451）：逐图分类 + 元数据，产物可应用判定。

用法: record-report.py --before DIR --after DIR --scope all|page --page GROUP
       --target-sha SHA --out DIR
分类: unchanged/changed/added/deleted；范围外变化标 out_of_scope 并退出 1。
"""
import argparse, hashlib, json, shutil, sys
from pathlib import Path
ROOT = Path(__file__).resolve().parent.parent

def hashes(d):
    return {p.name: hashlib.sha256(p.read_bytes()).hexdigest()
            for p in Path(d).glob("*.png")}

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--before", required=True); ap.add_argument("--after", required=True)
    ap.add_argument("--scope", choices=["all", "page"], default="all")
    ap.add_argument("--page", default="")
    ap.add_argument("--target-sha", required=True); ap.add_argument("--out", required=True)
    a = ap.parse_args()
    catalog = json.loads((ROOT / "docs/screenshot-baseline/catalog.json").read_text())["images"]
    by_name = {Path(i["path"]).name: i for i in catalog}
    in_scope = {n for n, i in by_name.items() if a.scope == "all" or i["group"] == a.page}
    if a.scope == "page" and not in_scope:
        print(f"[BLOCKED] page 分组不存在: {a.page}"); return 1
    before, after = hashes(a.before), hashes(a.after)
    rows, bad = [], []
    for name in sorted(set(before) | set(after) | in_scope):
        kind = ("unchanged" if before.get(name) == after.get(name) and name in before else
                "added" if name not in before else
                "deleted" if name not in after else "changed")
        scope_ok = name in in_scope
        if kind != "unchanged" and not scope_ok:
            bad.append(name)
        if name in in_scope and name not in after:
            bad.append(name); kind = "missing"
        rows.append({"file": name, "kind": kind, "in_scope": scope_ok,
                     "group": by_name.get(name, {}).get("group"),
                     "theme": by_name.get(name, {}).get("theme")})
    out = Path(a.out); out.mkdir(parents=True, exist_ok=True)
    changed = [r for r in rows if r["kind"] != "unchanged"]
    report = {"target_sha": a.target_sha, "scope": a.scope, "page": a.page,
              "expected": len(in_scope), "recorded": len(after),
              "changed": len([r for r in changed if r["in_scope"]]),
              "out_of_scope": bad, "applicable": not bad, "rows": rows}
    (out / "report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2))
    lines = [f"target_sha={a.target_sha} scope={a.scope} page={a.page} "
             f"expected={len(in_scope)} recorded={len(after)} changed={report['changed']} "
             f"applicable={report['applicable']}"]
    lines += [f"{r['kind']} {r['file']} group={r['group']} theme={r['theme']}" for r in changed]
    (out / "report.txt").write_text("\n".join(lines) + "\n")
    for r in changed:
        if r["kind"] in ("changed", "added"):
            shutil.copy(Path(a.after) / r["file"], out / r["file"])
    print("\n".join(lines))
    return 1 if bad else 0

if __name__ == "__main__":
    sys.exit(main())
