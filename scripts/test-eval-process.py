#!/usr/bin/env python3
"""Self-test for scripts/eval-process.py with fixed gh-shaped fixtures."""
import importlib.util
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location(
    "eval_process", ROOT / "scripts" / "eval-process.py")
ep = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ep)

FAILURES = []


def check(name, condition, detail=""):
    print(("PASS " if condition else "FAIL ") + name +
          (f" {detail}" if detail and not condition else ""))
    if not condition:
        FAILURES.append(name)


def check_run(name, conclusion, completed):
    return {"name": name, "conclusion": conclusion, "completed_at": completed}


runs = [check_run("Detect changes", "success", "2026-12-23T08:01:00Z"),
        check_run("Lint", "skipped", "2026-12-23T08:02:00Z"),
        check_run("Test", "success", "2026-12-23T08:10:00Z"),
        check_run("Test", "failure", "2026-12-23T08:05:00Z"),
        check_run("Screenshot tests", "success", "2026-12-23T08:06:00Z"),
        check_run("Build", "success", "2026-12-23T08:08:00Z")]
green = ep.ci_first_green("2026-12-23T08:00:00Z", runs)
check("ci first green minutes", green["value"] == 10.0, str(green))
missing = ep.ci_first_green("2026-12-23T08:00:00Z", runs[:2])
check("ci missing unknown", missing["value"] is None and "未全绿" in missing["unknown_reason"])

reruns = ep.ci_reruns([{"name": "CI", "conclusion": "cancelled"},
                       {"name": "CI", "conclusion": "success"},
                       {"name": "PR link check", "conclusion": "success"}])
check("reruns and cancelled",
      reruns["value"] == {"reruns": 1, "cancelled": 1, "runs": 3}, str(reruns))
check("reruns unknown on query failure", ep.ci_reruns(None)["value"] is None)

heads = ep.head_count([{"event": "committed", "sha": "a"},
                       {"event": "committed", "sha": "b"},
                       {"event": "head_ref_force_pushed"}])
check("head lower bound", heads["value"]["lower_bound"] == 2, str(heads))
check("head unknown empty", ep.head_count([])["value"] is None)

sha = "a" * 40
comments = [{"body": f"codex 终审 head {sha} 建议合并"},
            {"body": "普通评论"},
            {"body": f"codex 不可合入 head {'b' * 40}"}]
rounds = ep.codex_rounds(comments, sha)
check("codex rounds bound to head only",
      rounds["value"]["rounds"] == 1 and rounds["value"]["stale_rounds"] == 1,
      str(rounds))
check("codex stale only unknown",
      ep.codex_rounds(comments, "c" * 40)["value"] is None)
check("codex no marker unknown", ep.codex_rounds([{"body": "hi"}], sha)["value"] is None)
check("files query failure screenshot unknown",
      ep.pr_metrics({"number": 2, "title": "t", "head": {"sha": sha},
                     "base": {"sha": "b" * 40}, "body": ""},
                    [], [], [], [], None)["screenshot_unrelated"]["value"] is None)
check("files query failure evidence unknown",
      ep.evidence_completeness(sha, "b" * 40, "", None)["value"] is None)

body = ("Closes #1\nProject https://github.com/users/song0333/projects/1\n"
        "<!-- pr-evidence:start -->\npreflight-receipt: head=" + sha +
        " profile=docs gradle=exempt lint=exempt target-tests=exempt\n"
        "<!-- pr-evidence:end -->")
evidence = ep.evidence_completeness(sha, "b" * 40, body, ["docs/INDEX.md"])
check("evidence items", evidence["value"]["complete"] == 3
      and evidence["value"]["items"]["eval_report"] is False, str(evidence))

check("screenshot 0/0", ep.screenshot_unrelated([], 0)["value"]["actual"] == 0)
check("screenshot unknown", ep.screenshot_unrelated([], None)["value"] is None)

report = {"trials": [
    {"status": "PASS", "duration_ms": 1000, "attribution": "none"},
    {"status": "FAIL", "duration_ms": 2000, "attribution": "product"},
    {"status": "BLOCKED", "duration_ms": 0, "attribution": "env"}],
    "summary": {"duration_ms": 3000}}
stats = ep.shadow_stats([report])
check("shadow counts", stats["trials"] == 3 and stats["blocked"] == 1
      and stats["real_regressions"] == 1, str(stats))
check("shadow rates withheld under 30",
      stats["blocked_rate"] is None and "只报计数" in stats["rate_note"])
check("shadow p95", stats["task_p95_seconds"] == 2.0, str(stats))

rows = ep.exit_conditions(stats, pr_count=3, evidence_rate=0.75)
check("exit table rows", len(rows) == 8)
check("exit insufficient data labelled",
      any(r["verdict"] == "数据不足" for r in rows))
check("exit real regression met",
      [r for r in rows if r["condition"] == "影子发现真实回归"][0]["verdict"] == "达标")
check("exit evidence unmet",
      [r for r in rows if r["condition"] == "证据完整率"][0]["verdict"] == "未达标")

pr = {"number": 1, "title": "t", "state": "closed",
      "created_at": "2026-12-23T08:00:00Z", "merged_at": "2026-12-23T09:00:00Z",
      "head": {"sha": sha}, "base": {"sha": "b" * 40}, "body": body}
metrics = ep.pr_metrics(pr, runs, [], [], comments, ["docs/INDEX.md"])
check("pr metrics rebases unknown", metrics["rebases"]["value"] is None)
check("pr metrics escaped zero noted",
      metrics["escaped_defects"]["value"] == 0)

result = {"prs": [metrics], "shadow": stats,
          "queue_hygiene": ep.known({"branches": 9, "active_workflows": 5}),
          "exit_conditions": rows}
md = ep.render_md(result)
check("md sections", "## 影子期退出条件对照" in md and "不自动建议升级" in md)
check("usage error exits 2", ep.main([]) == 2)

print(f"test-eval-process: {'OK' if not FAILURES else str(len(FAILURES)) + ' failure(s)'}")
sys.exit(1 if FAILURES else 0)
