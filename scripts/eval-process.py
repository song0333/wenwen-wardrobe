#!/usr/bin/env python3
"""Eval process metrics (Issue #433 PR3): record and diagnose only.

No scores, no rankings, no gates, never merged with product R/C/U.
Every metric is read-only (gh API, existing scripts, Eval reports);
anything unavailable is reported as unknown with a reason, never
estimated. Speed metrics exist to find process loss, not to judge
people, and never justify skipping device checks, evidence or tests.
"""
import argparse
import importlib.util
import json
import math
import re
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
REQUIRED_CI = ["Detect changes", "Lint", "Test", "Screenshot tests", "Build"]
CODEX_MARKER = re.compile(r"codex", re.I)
CODEX_VERDICT = re.compile(r"建议合并|不可合入")
SHA_RE = re.compile(r"\b[0-9a-f]{40}\b")


def _parse_time(text):
    if not text:
        return None
    try:
        return datetime.fromisoformat(text.replace("Z", "+00:00"))
    except ValueError:
        return None


def unknown(reason):
    return {"value": None, "unknown_reason": reason}


def known(value, note=""):
    return {"value": value, "note": note} if note else {"value": value}


def ci_first_green(pr_created_at, check_runs):
    """Minutes from PR creation until all five required checks are green.

    Green means success or skipped (branch protection accepts skipped
    for docs/scripts classification); the first green completion per
    required check is used, and the latest of those is the moment all
    five were simultaneously green for the final head.
    """
    created = _parse_time(pr_created_at)
    if created is None:
        return unknown("PR 创建时间缺失")
    first_green = {}
    for run in check_runs:
        if run.get("name") not in REQUIRED_CI:
            continue
        if run.get("conclusion") not in ("success", "skipped"):
            continue
        done = _parse_time(run.get("completed_at"))
        if done is None:
            continue
        if run["name"] not in first_green or done < first_green[run["name"]]:
            first_green[run["name"]] = done
    missing = [n for n in REQUIRED_CI if n not in first_green]
    if missing:
        return unknown(f"必需检查未全绿或未上报: {','.join(missing)}")
    minutes = (max(first_green.values()) - created).total_seconds() / 60
    return known(round(minutes, 1), "success/skipped 均算绿，最终 head 口径")


def ci_reruns(workflow_runs):
    """Reruns for one head: extra runs beyond the first per workflow."""
    if workflow_runs is None:
        return unknown("workflow runs 查询失败")
    by_workflow = {}
    cancelled = 0
    for run in workflow_runs:
        by_workflow.setdefault(run.get("name", "?"), 0)
        by_workflow[run.get("name", "?")] += 1
        if run.get("conclusion") == "cancelled":
            cancelled += 1
    reruns = sum(max(0, count - 1) for count in by_workflow.values())
    return known({"reruns": reruns, "cancelled": cancelled,
                  "runs": len(workflow_runs)})


def head_count(timeline):
    """Lower bound on pushed heads from timeline events."""
    if timeline is None:
        return unknown("timeline 查询失败")
    commits = {e.get("sha") for e in timeline if e.get("event") == "committed"}
    force = sum(1 for e in timeline if e.get("event") == "head_ref_force_pushed")
    if not commits and not force:
        return unknown("timeline 无 committed/force-push 事件")
    return known({"lower_bound": max(len(commits), force + 1),
                  "commits": len(commits), "force_pushes": force},
                 "事件不全时为下限，读作 ≥")


def codex_rounds(comments, head=""):
    """Count codex verdicts bound to the current head in PR comments.

    Verdicts recorded against older heads are stale: counted separately,
    never as current-head rounds. A verdict without a full SHA cannot
    be bound and is stale by definition.
    """
    if comments is None:
        return unknown("评论查询失败")
    bound, stale = [], 0
    for comment in comments:
        body = comment.get("body") or ""
        if not (CODEX_MARKER.search(body) and CODEX_VERDICT.search(body)):
            continue
        shas = SHA_RE.findall(body)
        if head and head in shas:
            bound.append(head[:12])
        else:
            stale += 1
    if not bound:
        return unknown(f"评论中无绑当前 head 的 codex 终审标记"
                       f"（旧 head 或无 SHA 的过期结论 {stale} 条不计）")
    return known({"rounds": len(bound), "heads": bound, "stale_rounds": stale})


def evidence_completeness(head, base, body, changed):
    """Four evidence items; preflight anchor judged by compliance-audit."""
    if changed is None:
        return unknown("PR 文件列表查询失败，证据分类不可判")
    spec = importlib.util.spec_from_file_location(
        "compliance_audit", ROOT / "scripts" / "compliance-audit.py")
    audit = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(audit)
    try:
        ok, problems = audit.audit_pr(head, body or "", changed or [], base=base)
    except Exception as exc:  # audit itself failing is unknown, not a pass
        return unknown(f"compliance-audit 报错: {type(exc).__name__}")
    items = {
        "preflight_anchor": ok,
        "issue_project_link": bool(re.search(r"(Closes|Refs) #\d+", body or ""))
        and "projects/1" in (body or ""),
        "screenshot_evidence": "pr-evidence:start" in (body or ""),
        "eval_report": "eval-report:" in (body or "")
        or "影子" in (body or "") and "R=" in (body or ""),
    }
    return known({"items": items,
                  "complete": sum(items.values()), "of": len(items),
                  "audit_problems": problems})


def screenshot_unrelated(changed, actual_changed):
    if actual_changed is None:
        return unknown("无截图差异清单数据")
    if actual_changed == 0:
        return known({"unrelated": 0, "actual": 0}, "0/0 不记百分比")
    spec = importlib.util.spec_from_file_location(
        "affected_screenshots", ROOT / "scripts" / "affected-screenshots.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    full, groups = module.affected(changed or [])
    if full:
        return known({"unrelated": 0, "actual": actual_changed},
                     "共享层全量口径，无无关变化概念")
    return unknown(f"受影响分组 {sorted(groups)} 与实际差异逐张对照需差异清单，未采集")


def pr_metrics(pr, check_runs, workflow_runs, timeline, comments, changed):
    body = pr.get("body") or ""
    return {
        "pr": pr.get("number"), "title": pr.get("title"),
        "state": pr.get("state"), "head": (pr.get("head") or {}).get("sha"),
        "created_at": pr.get("created_at"), "merged_at": pr.get("merged_at"),
        "ci_first_green_minutes": ci_first_green(pr.get("created_at"), check_runs or []),
        "ci_reruns": ci_reruns(workflow_runs),
        "heads": head_count(timeline),
        "codex_rounds": codex_rounds(comments, (pr.get("head") or {}).get("sha", "")),
        "rebases": unknown("提交图推断不可靠，影子期不启用；有可靠标记再开"),
        "evidence": evidence_completeness(
            (pr.get("head") or {}).get("sha", ""),
            (pr.get("base") or {}).get("sha", ""), body, changed),
        "escaped_defects": known(0, "无指认不猜；合入后 bug 指认引入 PR 时手工登记"),
        "screenshot_unrelated": screenshot_unrelated(
            changed, None if changed is None else sum(
                1 for p in changed
                if p.startswith("app/src/test/screenshots/"))),
    }


def shadow_stats(reports):
    """Aggregate Eval report.json dicts; counts before rates under 30 trials."""
    trials = [t for r in reports for t in r.get("trials", [])]
    durations = sorted(t["duration_ms"] / 1000 for t in trials
                       if t.get("duration_ms"))
    p95 = None
    if durations:
        p95 = round(durations[max(0, math.ceil(len(durations) * 0.95) - 1)], 1)
    blocked = sum(1 for t in trials if t["status"] == "BLOCKED")
    false_positives = sum(1 for t in trials if t["status"] == "FAIL"
                          and t.get("attribution") in ("env", "fixture", "judge"))
    real_regressions = sum(1 for t in trials if t["status"] == "FAIL"
                           and t.get("attribution") == "product")
    enough = len(trials) >= 30
    return {
        "reports": len(reports), "trials": len(trials),
        "blocked": blocked,
        "blocked_rate": round(blocked / len(trials), 4) if enough and trials else None,
        "false_positives": false_positives,
        "false_positive_rate": round(false_positives / len(trials), 4)
        if enough and trials else None,
        "real_regressions": real_regressions,
        "task_p95_seconds": p95,
        "full_run_seconds": round(max((r["summary"]["duration_ms"] for r in reports),
                                      default=0) / 1000, 1) if reports else None,
        "rate_note": "" if enough else "Trial 不足 30，只报计数不报率",
    }


def exit_conditions(stats, pr_count, evidence_rate):
    """Shadow-period exit table: 达标 / 未达标 / 数据不足. Never auto-upgrade."""
    def verdict(ok, enough=True):
        return "数据不足" if not enough else ("达标" if ok else "未达标")
    enough_trials = stats["trials"] >= 30 or pr_count >= 10
    rows = [
        ("影子覆盖", f"PR {pr_count} / Trial {stats['trials']}",
         verdict(enough_trials)),
        ("非产品误报率 ≤2%",
         stats["false_positive_rate"] if stats["false_positive_rate"] is not None
         else f"计数 {stats['false_positives']}（{stats['rate_note']}）",
         verdict(stats["false_positive_rate"] is not None
                 and stats["false_positive_rate"] <= 0.02,
                 stats["false_positive_rate"] is not None)),
        ("阻塞率", stats["blocked_rate"] if stats["blocked_rate"] is not None
         else f"计数 {stats['blocked']}（{stats['rate_note']}）",
         verdict(stats["blocked_rate"] is not None
                 and stats["blocked_rate"] <= 0.2,
                 stats["blocked_rate"] is not None)),
        ("单题 p95 ≤90s", stats["task_p95_seconds"],
         verdict(stats["task_p95_seconds"] is not None
                 and stats["task_p95_seconds"] <= 90,
                 stats["task_p95_seconds"] is not None)),
        ("全量增量 ≤180s", stats["full_run_seconds"],
         verdict(stats["full_run_seconds"] is not None
                 and stats["full_run_seconds"] <= 180,
                 stats["full_run_seconds"] is not None)),
        ("证据完整率", evidence_rate,
         verdict(evidence_rate is not None and evidence_rate >= 0.9,
                 evidence_rate is not None)),
        ("影子发现真实回归", stats["real_regressions"],
         verdict(stats["real_regressions"] > 0, stats["reports"] > 0)),
        ("基线漂移未解释数", "unknown",
         "数据不足"),
    ]
    return [{"condition": c, "value": v, "verdict": d} for c, v, d in rows]


def gh_json(args):
    try:
        p = subprocess.run(["gh"] + args, text=True, capture_output=True,
                           timeout=120)
    except (FileNotFoundError, subprocess.TimeoutExpired):
        return None
    if p.returncode != 0:
        return None
    try:
        return json.loads(p.stdout)
    except ValueError:
        return None


def fetch_pr(repo, number):
    pr = gh_json(["api", f"repos/{repo}/pulls/{number}"])
    if pr is None:
        return None
    head = (pr.get("head") or {}).get("sha", "")
    checks = gh_json(["api", f"repos/{repo}/commits/{head}/check-runs?per_page=100"])
    runs = gh_json(["api", f"repos/{repo}/actions/runs?head_sha={head}&per_page=100"])
    timeline = gh_json(["api", f"repos/{repo}/issues/{number}/timeline?per_page=100",
                        "-H", "Accept: application/vnd.github+json"])
    comments = gh_json(["api", f"repos/{repo}/issues/{number}/comments?per_page=100"])
    files = gh_json(["api", f"repos/{repo}/pulls/{number}/files?per_page=100"])
    return pr_metrics(
        pr,
        (checks or {}).get("check_runs") if checks else [],
        (runs or {}).get("workflow_runs") if runs else None,
        timeline, comments,
        [f["filename"] for f in files] if files is not None else None)


def queue_hygiene(repo):
    branches = gh_json(["api", f"repos/{repo}/branches?per_page=100"])
    workflows = gh_json(["api", f"repos/{repo}/actions/workflows?per_page=100"])
    if branches is None or workflows is None:
        return unknown("分支/工作流查询失败")
    active = [w for w in workflows.get("workflows", []) if w.get("state") == "active"]
    return known({"branches": len(branches), "active_workflows": len(active),
                  "workflow_names": [w["name"] for w in active]},
                 "分支数 per_page=100 上限内；基线样本 2026-12-22 清理后 9 分支/5 工作流")


def load_reports(directory):
    reports = []
    if not directory:
        return reports
    for path in sorted(Path(directory).rglob("report.json")):
        try:
            reports.append(json.loads(path.read_text(encoding="utf-8")))
        except (OSError, ValueError):
            continue
    return reports


def _fmt(metric):
    if metric.get("value") is None:
        return f"unknown（{metric.get('unknown_reason', '')}）"
    value = metric["value"]
    text = json.dumps(value, ensure_ascii=False) if isinstance(value, dict) else str(value)
    return text + (f"（{metric['note']}）" if metric.get("note") else "")


def render_md(result):
    lines = ["# Eval 过程记录", "",
             "只记录、只诊断：不打分、不排行、不门禁。unknown 表示拿不到，不估算。",
             "", "| PR | CI首次全绿min | 重跑/cancelled | head下限 | codex轮次 | 证据 |",
             "|---|---:|---|---:|---|---|"]
    for m in result["prs"]:
        evidence = m["evidence"].get("value") or {}
        lines.append(
            f"| #{m['pr']} {m['title']} | {_fmt(m['ci_first_green_minutes'])} | "
            f"{_fmt(m['ci_reruns'])} | {_fmt(m['heads'])} | "
            f"{_fmt(m['codex_rounds'])} | "
            f"{evidence.get('complete', 'unknown')}/{evidence.get('of', 4)} |")
    stats = result["shadow"]
    lines += ["", "## 影子统计", "",
              f"报告 {stats['reports']} 份，Trial {stats['trials']}，"
              f"BLOCKED {stats['blocked']}，非产品误报 {stats['false_positives']}，"
              f"真实回归 {stats['real_regressions']}，单题 p95 "
              f"{stats['task_p95_seconds']}s，全量最长 {stats['full_run_seconds']}s。"
              f"{stats['rate_note']}",
              "", "## 队列卫生", "", _fmt(result["queue_hygiene"]),
              "", "## 影子期退出条件对照", "",
              "| 条件 | 值 | 判定 |", "|---|---|---|"]
    for row in result["exit_conditions"]:
        lines.append(f"| {row['condition']} | {row['value']} | {row['verdict']} |")
    lines += ["", "升级任何题为门禁候选须用户明确批准，本表不自动建议升级。"]
    return "\n".join(lines) + "\n"


def main(argv=None):
    ap = argparse.ArgumentParser(description="Eval process metrics (record only)")
    ap.add_argument("--pr", type=int, default=0)
    ap.add_argument("--since", default="", help="YYYY-MM-DD, merged PRs since")
    ap.add_argument("--limit", type=int, default=10)
    ap.add_argument("--reports", default=".eval")
    ap.add_argument("--out", default="")
    ap.add_argument("--repo", default="song0333/wenwen-wardrobe")
    args = ap.parse_args(argv)
    if not args.pr and not args.since:
        print("eval-process: give --pr or --since; usage error")
        return 2

    numbers = [args.pr] if args.pr else []
    if args.since:
        found = gh_json(["pr", "list", "--repo", args.repo, "--state", "merged",
                         "--search", f"merged:>={args.since}",
                         "--limit", str(args.limit), "--json", "number"])
        if found is None:
            print("eval-process: gh query failed; metrics unknown, not estimated")
            return 2
        numbers = [item["number"] for item in found]

    prs = []
    for number in numbers:
        metrics = fetch_pr(args.repo, number)
        if metrics is None:
            print(f"eval-process: PR #{number} query failed; unknown, not estimated")
            continue
        prs.append(metrics)

    reports = load_reports(args.reports)
    stats = shadow_stats(reports)
    evidence_values = [m["evidence"]["value"] for m in prs
                       if m["evidence"].get("value")]
    evidence_rate = None
    if evidence_values:
        evidence_rate = round(
            sum(v["complete"] for v in evidence_values)
            / sum(v["of"] for v in evidence_values), 4)
    result = {
        "generated_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "repo": args.repo, "prs": prs, "shadow": stats,
        "queue_hygiene": queue_hygiene(args.repo),
        "exit_conditions": exit_conditions(stats, len(prs), evidence_rate),
    }
    md = render_md(result)
    if args.out:
        out = Path(args.out)
        out.mkdir(parents=True, exist_ok=True)
        (out / "process.json").write_text(
            json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        (out / "process.md").write_text(md, encoding="utf-8")
        print(f"eval-process: {out}/process.md prs={len(prs)} trials={stats['trials']}")
    else:
        print(md)
    return 0


if __name__ == "__main__":
    sys.exit(main())
