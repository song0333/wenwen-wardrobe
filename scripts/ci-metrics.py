#!/usr/bin/env python3
"""CI 度量（Issue #454 PR D）：一次绿率与耗时分布，巡检面板数据源。
用法: ci-metrics.py [--limit 60]"""
import argparse, json, math, statistics, subprocess, sys

def p90(ds):
    return ds[max(0, math.ceil(len(ds) * 0.9) - 1)] if ds else 0

def summarize(runs):
    from collections import Counter
    return Counter(r['conclusion'] for r in runs)
from datetime import datetime

def main():
    ap = argparse.ArgumentParser(); ap.add_argument("--limit", type=int, default=60)
    ap.add_argument("--repo", default="song0333/wenwen-wardrobe"); a = ap.parse_args()
    out = subprocess.run(["gh", "run", "list", "--repo", a.repo, "--workflow", "ci.yml",
                          "--limit", str(a.limit), "--json",
                          "conclusion,createdAt,updatedAt,event"],
                         capture_output=True, text=True)
    if out.returncode: print(out.stderr); return 2
    runs = [r for r in json.loads(out.stdout) if r["conclusion"]]
    done = [r for r in runs if r["conclusion"] in ("success", "failure")]
    ok = [r for r in done if r["conclusion"] == "success"]
    def mins(r):
        f = lambda s: datetime.fromisoformat(s.replace("Z", "+00:00"))
        return (f(r["updatedAt"]) - f(r["createdAt"])).total_seconds() / 60
    ds = sorted(mins(r) for r in done)
    by = summarize(runs)
    print(f"runs={len(runs)} " + " ".join(f"{k}={v}" for k, v in sorted(by.items())) +
          (f" first_green={len(ok)/len(done):.1%}" if done else ""))
    if ds:
        print(f"duration_min median={statistics.median(ds):.1f} p90={p90(ds):.1f} max={ds[-1]:.1f}")
    return 0
if __name__ == "__main__": sys.exit(main())
