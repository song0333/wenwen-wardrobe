#!/usr/bin/env python3
"""最小 Eval shadow runner（Issue #433）。

只出报告，不新增 CI 门禁。默认不执行任务；--execute 复用现有
单元/截图/合成队列控制器测试。影子模式默认 0 退出，--strict
才以失败状态退出。
"""
import argparse
import json
import os
import re
import shlex
import subprocess
import sys
import time
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RUNNER_VERSION = "1"
REQUIRED = ["id","version","title","suite","severity","owner","source",
    "precondition","steps","expected","assertions","evidence","fixture",
    "environment","repetitions","cost","existing_tests","privacy",
    "failure_attribution","retirement","command"]
SECRET_RE = re.compile(r'(BEGIN [A-Z ]*PRIVATE KEY|\\?"(?:password|token|api[_-]?key|secret|credential)\\?"\s*:|(?:password|token|api[_-]?key|secret|credential)\s*[:=])', re.I)

def load_manifest(path):
    data = json.loads(Path(path).read_text(encoding="utf-8"))
    if not isinstance(data, dict) or not data.get("manifest_version"):
        raise ValueError("manifest_version missing")
    tasks = data.get("tasks")
    if not isinstance(tasks, list) or len(tasks) < 12:
        raise ValueError("tasks must contain at least 12 cards")
    seen = set()
    for task in tasks:
        missing = [k for k in REQUIRED if k not in task]
        if missing:
            raise ValueError(f"{task.get('id','?')} missing {missing}")
        if task["id"] in seen or not re.fullmatch(r"T\d{2}", task["id"]):
            raise ValueError(f"bad or duplicate task id {task['id']}")
        seen.add(task["id"])
        if not isinstance(task["version"], int) or task["version"] < 1:
            raise ValueError(f"{task['id']} bad version")
        if not isinstance(task["repetitions"], int) or task["repetitions"] < 1:
            raise ValueError(f"{task['id']} bad repetitions")
        for field in ("steps", "assertions", "evidence"):
            if not isinstance(task[field], list) or not task[field] or not all(isinstance(x, str) and x for x in task[field]):
                raise ValueError(f"{task['id']} bad {field}")
        if not isinstance(task["existing_tests"], list) or not all(isinstance(x, str) for x in task["existing_tests"]):
            raise ValueError(f"{task['id']} bad existing_tests")
        for field in ("title","owner","source","precondition","expected","environment","cost","privacy","failure_attribution","retirement"):
            if not isinstance(task[field], str) or not task[field]:
                raise ValueError(f"{task['id']} bad {field}")
        if task["suite"] not in ("regression", "capability"):
            raise ValueError(f"{task['id']} bad suite")
        if task["severity"] not in ("P0", "P1", "P2"):
            raise ValueError(f"{task['id']} bad severity")
        if not isinstance(task["fixture"], dict) or not {"id","version"} <= set(task["fixture"]):
            raise ValueError(f"{task['id']} bad fixture")
        if task["command"] is not None and not (
                isinstance(task["command"], list) and task["command"] and
                all(isinstance(x, str) for x in task["command"])):
            raise ValueError(f"{task['id']} bad command")
        blob = json.dumps(task, ensure_ascii=False)
        if SECRET_RE.search(blob):
            raise ValueError(f"{task['id']} contains secret-like material")
    return data

def git_sha(ref):
    p = subprocess.run(["git", "rev-parse", ref], cwd=ROOT,
                       text=True, capture_output=True)
    return p.stdout.strip() if p.returncode == 0 else "unknown"

def expand(command):
    gradle = shlex.split(os.environ.get("EVAL_GRADLE_CMD", "./gradlew"))
    out = []
    for part in command:
        if part == "{gradle}":
            out.extend(gradle)
        elif part == "{python}":
            out.append(sys.executable)
        else:
            out.append(part)
    return out

def run_task(task, execute, max_repetitions, timeout):
    planned = int(task["repetitions"])
    result = {"id": task["id"], "title": task["title"], "suite": task["suite"],
              "severity": task["severity"], "environment": task["environment"],
              "fixture": task["fixture"], "planned_repetitions": planned,
              "executed_repetitions": 0, "duration_seconds": 0.0,
              "screenshot_expected": task.get("screenshot_expected", "无截图变化预期"),
              "screenshot_actual": "未执行，未采集",
              "failure_attribution": "", "next_action": ""}
    if not execute:
        result.update(status="NOT_RUN", next_action="影子运行排期后执行")
        return result
    if not task["command"]:
        result.update(status="BLOCKED",
                      failure_attribution="环境阻塞：判卷器未接线",
                      next_action=task["failure_attribution"])
        return result
    if max_repetitions < 1:
        raise ValueError("max_repetitions must be >= 1")
    command = expand(task["command"])
    reps = min(planned, max_repetitions)
    outcomes = []
    tail = ""
    started = time.monotonic()
    for _ in range(reps):
        try:
            p = subprocess.run(command, cwd=ROOT, text=True,
                               capture_output=True, timeout=timeout)
            outcomes.append(p.returncode == 0)
            tail = (p.stdout + p.stderr)[-2000:]
        except FileNotFoundError as e:
            result.update(status="BLOCKED", executed_repetitions=len(outcomes),
                          duration_seconds=round(time.monotonic() - started, 3),
                          failure_attribution=f"环境阻塞：命令不存在 {e.filename}",
                          next_action="补齐执行环境后重跑，不改判卷")
            return result
        except subprocess.TimeoutExpired:
            outcomes.append(False)
            tail = "timeout"
    result["executed_repetitions"] = reps
    result["duration_seconds"] = round(time.monotonic() - started, 3)
    result["output_tail"] = tail
    if all(outcomes):
        result.update(status="PASS", screenshot_actual="命令通过，未发现截图差异信号")
    elif any(outcomes):
        result.update(status="FLAKY", failure_attribution="同题重复结果不一致",
                      next_action="隔离复跑并归因，不调阈值消红")
    else:
        result.update(status="FAIL", failure_attribution="产品回归或判卷错误待归因",
                      next_action="看 output_tail 与现有测试报告归因")
    return result

def summarize(results):
    def rate(suite):
        done = [r for r in results if r["suite"] == suite and r["status"] in ("PASS","FAIL","FLAKY")]
        passed = [r for r in done if r["status"] == "PASS"]
        return {"passed": len(passed), "executed": len(done),
                "rate": (len(passed) / len(done)) if done else None}
    return {"R": rate("regression"), "C": rate("capability"),
            "U": sum(1 for r in results if r["status"] in ("NOT_RUN","BLOCKED")),
            "blocked": sum(1 for r in results if r["status"] == "BLOCKED"),
            "flaky": sum(1 for r in results if r["status"] == "FLAKY"),
            "red": any(r["status"] == "FAIL" and r["severity"] in ("P0","P1")
                       and r["suite"] == "regression" for r in results)}

def history_stats(path):
    if not path or not Path(path).exists():
        return {"runs": 0, "distinct_prs": 0, "trials": 0, "blocked_rate": None, "p95_task_seconds": None}
    rows = [json.loads(x) for x in Path(path).read_text(encoding="utf-8").splitlines() if x.strip()]
    durations = sorted(r["duration_seconds"] for row in rows for r in row["results"]
                       if r["executed_repetitions"] > 0)
    trials = sum(r["executed_repetitions"] for row in rows for r in row["results"])
    blocked = sum(1 for row in rows for r in row["results"] if r["status"] == "BLOCKED")
    total = sum(len(row["results"]) for row in rows)
    p95 = durations[min(len(durations) - 1, int(len(durations) * 0.95))] if durations else None
    return {"runs": len(rows), "distinct_prs": len({row.get("pr_number") for row in rows if row.get("pr_number")}),
            "trials": trials, "blocked_rate": (blocked / total) if total else None,
            "p95_task_seconds": p95}

def markdown(report):
    s = report["summary"]
    lines = ["# Eval Report", "",
             f"- base: `{report['base_sha']}` head: `{report['head_sha']}`",
             f"- manifest: {report['manifest_version']} runner: {report['runner_version']}",
             f"- environment: {report['environment']}",
             f"- R: {s['R']['passed']}/{s['R']['executed']} C: {s['C']['passed']}/{s['C']['executed']} U: {s['U']} BLOCKED: {s['blocked']} FLAKY: {s['flaky']} RED: {s['red']}",
             f"- CI: {report['ci_links'] or '未提供'} codex: {report['codex_status']} Marley: {report['marley_status']} 真机: {report['device_status']}",
             "", "| ID | 状态 | 耗时秒 | 失败归因 | 下一步 |", "|---|---|---:|---|---|"]
    for r in report["results"]:
        lines.append(f"| {r['id']} | {r['status']} | {r['duration_seconds']} | {r['failure_attribution']} | {r['next_action']} |")
    lines += ["", "## 过程记录", "", "```json",
              json.dumps(report["process_metrics"], ensure_ascii=False, indent=2), "```", "",
              "## 影子统计", "", "```json",
              json.dumps(report["history_stats"], ensure_ascii=False, indent=2), "```"]
    return "\n".join(lines) + "\n"

def main(argv=None):
    ap = argparse.ArgumentParser()
    ap.add_argument("--manifest", default=str(ROOT / "docs/evals/tasks.json"))
    ap.add_argument("--output-dir", default=str(ROOT / ".eval-report"))
    ap.add_argument("--only", default="")
    ap.add_argument("--execute", action="store_true")
    ap.add_argument("--strict", action="store_true")
    ap.add_argument("--max-repetitions", type=int, default=1)
    ap.add_argument("--timeout", type=int, default=600)
    ap.add_argument("--base", default="origin/main")
    ap.add_argument("--pr-number", type=int, default=0)
    ap.add_argument("--ci-links", default="")
    ap.add_argument("--codex-status", default="未提供")
    ap.add_argument("--marley-status", default="未提供")
    ap.add_argument("--device-status", default="未验")
    ap.add_argument("--process-metrics", default="")
    ap.add_argument("--history", default="")
    args = ap.parse_args(argv)
    if args.max_repetitions < 1:
        ap.error("--max-repetitions must be >= 1")
    if args.timeout < 1:
        ap.error("--timeout must be >= 1")
    data = load_manifest(args.manifest)
    tasks = data["tasks"]
    if args.only:
        wanted = {x.strip() for x in args.only.split(",") if x.strip()}
        tasks = [t for t in tasks if t["id"] in wanted]
        if len(tasks) != len(wanted):
            raise SystemExit(f"unknown task in --only {args.only}")
    started = time.monotonic()
    results = [run_task(t, args.execute, args.max_repetitions, args.timeout) for t in tasks]
    process = {}
    if args.process_metrics:
        process = json.loads(Path(args.process_metrics).read_text(encoding="utf-8"))
    report = {"generated_at": datetime.now(timezone.utc).isoformat(),
              "base_sha": git_sha(args.base), "head_sha": git_sha("HEAD"),
              "manifest_version": data["manifest_version"], "runner_version": RUNNER_VERSION,
              "environment": os.environ.get("EVAL_ENVIRONMENT", "local"),
              "fixture_versions": {t["id"]: t["fixture"] for t in tasks},
              "pr_number": args.pr_number, "ci_links": args.ci_links,
              "codex_status": args.codex_status, "marley_status": args.marley_status,
              "device_status": args.device_status, "process_metrics": process,
              "duration_seconds": round(time.monotonic() - started, 3),
              "results": results, "summary": summarize(results)}
    if args.history:
        hp = Path(args.history); hp.parent.mkdir(parents=True, exist_ok=True)
        with hp.open("a", encoding="utf-8") as f:
            f.write(json.dumps(report, ensure_ascii=False) + "\n")
    report["history_stats"] = history_stats(args.history)
    out = Path(args.output_dir); out.mkdir(parents=True, exist_ok=True)
    (out / "eval-report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    (out / "eval-report.md").write_text(markdown(report), encoding="utf-8")
    print(f"eval report: {out}/eval-report.md R={report['summary']['R']} U={report['summary']['U']} RED={report['summary']['red']}")
    if args.strict and any(r["status"] in ("FAIL", "FLAKY", "BLOCKED", "NOT_RUN") for r in results):
        return 1
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
