#!/usr/bin/env python3
"""Eval shadow runner (Issue #433 PR2): report only, never a merge gate.

Reads the frozen task cards in docs/evals/tasks/ (validated by
scripts/eval-validate.py), runs the existing tests/scripts each card
references through small adapters, and writes report.json + report.md
conforming to docs/evals/schema/report.schema.json.

Shadow contract: exit code is always 0 for an evaluation outcome
(PASS/FAIL/BLOCKED/FLAKY/NOT_RUN all report, none block). Exit 2 is
reserved for usage errors and invalid task cards, and says so. This
runner adds no CI job, comments on no PR, and makes zero real cloud or
AI calls: synthetic-queue tasks run against the local fake provider
and refuse to start when real-backend credentials are in the env.
"""
import argparse
import hashlib
import importlib.util
import json
import os
import re
import shlex
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RUNNER_VERSION = "1.0.0"
REPORT_VERSION = 1
CI_KEYS = {
    "Detect changes": "detect_changes", "Lint": "lint", "Test": "test",
    "Screenshot tests": "screenshot_tests", "Build": "build",
    "Screenshot replay": "screenshot_replay",
}
REAL_BACKEND_ENV = re.compile(
    r"^(APP_TOKEN|OPERATOR_TOKEN|TRYON_QUEUE_BASE)$"
    r"|(SUPABASE|TRYON|CLOUDFLARE).*(URL|KEY|TOKEN|SECRET|BASE)", re.I)


def _load_validator():
    spec = importlib.util.spec_from_file_location(
        "eval_validate", ROOT / "scripts" / "eval-validate.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def load_cards(root=ROOT):
    ev = _load_validator()
    cards, errors = ev.validate_directory(Path(root) / "docs" / "evals" / "tasks", root)
    return cards, errors


def manifest_version(cards):
    joined = ",".join(f"{tid}:{cards[tid]['version']}" for tid in sorted(cards))
    return hashlib.sha256(joined.encode()).hexdigest()


def git_sha(root, ref):
    p = subprocess.run(["git", "rev-parse", ref], cwd=root,
                       text=True, capture_output=True)
    return p.stdout.strip() if p.returncode == 0 else ""


def changed_files(root, base, head):
    p = subprocess.run(["git", "diff", "--name-only", f"{base}...{head}"],
                       cwd=root, text=True, capture_output=True)
    return p.stdout.split() if p.returncode == 0 else []


# Affected-task mapping (plan section 3.3): prefer running too many over
# too few; unmapped product changes fall back to the full set.
AFFECTED_RULES = [
    (("workers/tryon-queue/", "scripts/tryon-operator/"), {"T01", "T02", "T04"}),
    (("tryonconfig", "configimport"), {"T03"}),
    (("flowimport", "/imports/", "pending"), {"T05", "T13"}),
    (("/match/", "/shuffle/", "recommendation"), {"T06", "T14", "T15", "T20"}),
    (("e2e/flows/01-",), {"T13"}),
    (("e2e/flows/02-",), {"T14"}),
    (("e2e/flows/03-",), {"T15"}),
    (("e2e/flows/04-",), {"T16"}),
    (("e2e/flows/05-",), {"T17"}),
    (("e2e/flows/06-",), {"T18"}),
    (("e2e/flows/07-",), {"T19"}),
    (("e2e/fixtures/", "e2e/subflows/", "e2e/run-smoke"),
     {"T13", "T14", "T15", "T16", "T17", "T18", "T19"}),
    (("data/backup", "packagesniff", "data/packages/"), {"T19"}),
    (("favorite",), {"T17"}),
    (("ui/theme/", "ui/components/", "app/src/main/res/",
      "app/src/test/screenshots/", "docs/screenshot-baseline/"),
     {"T07", "T08", "T10", "T11"}),
    (("ui/navigation/", "MainActivity"), {"T08", "T09"}),
    (("/update/", "UPDATE-CHANNEL", "versioning"), {"T12"}),
    (("ui/tryon/",), {"T01", "T02", "T10", "T11", "T16", "T18"}),
]
FULL_PREFIXES = ("gradle/", ".github/workflows/", "build.gradle.kts",
                 "settings.gradle.kts", "app/build.gradle.kts")


def affected_tasks(changed):
    """Return (task id set, note). Empty set means docs-only change."""
    if not changed:
        return set(), "no changed files"
    selected, unmapped_product = set(), False
    for path in changed:
        low = path.lower()
        if path.startswith(FULL_PREFIXES):
            return None, f"shared/build change {path}: full set"
        hit = False
        for needles, tasks in AFFECTED_RULES:
            if any(n.lower() in low for n in needles):
                selected |= tasks
                hit = True
        if not hit and path.startswith("app/src/main/"):
            unmapped_product = True
    if unmapped_product:
        return None, "unmapped product change: full set (宁多跑不漏跑)"
    if not selected:
        return set(), "docs-only change: no affected tasks"
    return selected, "affected-task mapping"


def run_command(cmd, root, timeout):
    started = time.monotonic()
    try:
        p = subprocess.run(cmd, cwd=root, text=True, capture_output=True,
                           timeout=timeout)
        return {"rc": p.returncode, "tail": (p.stdout + p.stderr)[-1500:],
                "duration_ms": int((time.monotonic() - started) * 1000),
                "timed_out": False, "missing": None}
    except FileNotFoundError as exc:
        return {"rc": None, "tail": "", "duration_ms": int((time.monotonic() - started) * 1000),
                "timed_out": False, "missing": exc.filename or cmd[0]}
    except subprocess.TimeoutExpired:
        return {"rc": None, "tail": "timeout",
                "duration_ms": int((time.monotonic() - started) * 1000),
                "timed_out": True, "missing": None}


def _result(status, evidence, attribution="none", next_action="", repeats=1, passed=None):
    if passed is None:
        passed = repeats if status == "PASS" else 0
    return {"status": status, "evidence": evidence, "attribution": attribution,
            "next_action": next_action, "repeats": repeats, "passed": passed}


def _combine(parts):
    """Combine sub-adapter results.

    FAIL > BLOCKED > NOT_RUN > FLAKY > PASS: a required adapter that
    did not run keeps the card NOT_RUN (U), never lets a corroborating
    PASS stand in for the journey result (Issue #593).
    """
    statuses = [p["status"] for p in parts]
    evidence = [e for p in parts for e in p["evidence"]]
    repeats = max((p["repeats"] for p in parts), default=0)
    passed = min((p["passed"] for p in parts), default=0)
    for wanted, attribution in (("FAIL", "product"), ("BLOCKED", "env"),
                                ("NOT_RUN", "none"), ("FLAKY", "flaky")):
        if wanted in statuses:
            first = next(p for p in parts if p["status"] == wanted)
            return _result(wanted, evidence, first["attribution"] or attribution,
                           first["next_action"], repeats, passed)
    return _result("PASS", evidence, "none", "", repeats, repeats)


def gradle_adapter(card, root, max_repeats):
    classes = [r.split()[0] for r in card["existing_tests"]
               if "/" not in r.split()[0] and r.split()[0] != "ScreenshotTest"]
    if not classes:
        return _result("BLOCKED", ["gradle: no unit classes on card"], "judge",
                       "卡上无可跑单测类，检查 existing_tests")
    gradle = shlex.split(os.environ.get("EVAL_GRADLE_CMD", "./gradlew"))
    cmd = gradle + [":app:testDebugUnitTest"] + \
        [arg for c in classes for arg in ("--tests", f"*{c}")]
    timeout = max(card["cost"]["p95_seconds"] * 2, 900)
    outcomes, evidence = [], []
    for _ in range(max_repeats):
        run = run_command(cmd, root, timeout)
        if run["missing"] or run["timed_out"]:
            why = f"命令不存在 {run['missing']}" if run["missing"] else "超时截断"
            return _result("BLOCKED", [f"gradle {why}: {' '.join(cmd[:4])}"],
                           "env", "补齐执行环境（tona）后重跑，不改判卷",
                           repeats=len(outcomes), passed=sum(outcomes))
        failures = _junit_failures(root, classes)
        if run["rc"] == 0:
            outcomes.append(True)
        elif failures:
            outcomes.append(False)
            evidence.append("JUnit failures: " + "; ".join(failures[:5]))
        else:
            return _result("BLOCKED",
                           [f"gradle rc={run['rc']} 无单测失败记录，判环境阻塞",
                            run["tail"][-400:]],
                           "env", "看 gradle 输出归因（依赖/工具链）后重跑",
                           repeats=len(outcomes), passed=sum(outcomes))
    evidence.append(f"gradle classes={','.join(classes)}")
    if all(outcomes):
        return _result("PASS", evidence, repeats=len(outcomes))
    if any(outcomes):
        return _result("FLAKY", evidence, "flaky", "隔离复跑并归因，不调阈值消红",
                       repeats=len(outcomes), passed=sum(outcomes))
    return _result("FAIL", evidence, "product", "看 JUnit 失败归因产品回归或判卷错误",
                   repeats=len(outcomes), passed=0)


def _junit_failures(root, classes):
    failures = []
    results_dir = Path(root) / "app/build/test-results/testDebugUnitTest"
    if not results_dir.exists():
        return failures
    for xml in results_dir.glob("TEST-*.xml"):
        if not any(c in xml.name for c in classes):
            continue
        try:
            suite = ET.parse(xml).getroot()
        except ET.ParseError:
            continue
        for case in suite.iter("testcase"):
            if case.find("failure") is not None or case.find("error") is not None:
                failures.append(f"{case.get('classname')}.{case.get('name')}")
    return failures


def worker_adapter(card, root, max_repeats):
    files = [r.split()[0] for r in card["existing_tests"]
             if r.split()[0].endswith(".test.js")]
    if not files:
        return _result("BLOCKED", ["worker: no node test files on card"], "judge",
                       "卡上无 worker 测试文件")
    outcomes, evidence = [], [f"node --test {' '.join(files)}"]
    for _ in range(max_repeats):
        run = run_command(["node", "--test"] + files, root,
                          card["cost"]["p95_seconds"] * 2)
        if run["missing"] or run["timed_out"]:
            why = f"命令不存在 {run['missing']}" if run["missing"] else "超时截断"
            return _result("BLOCKED", evidence + [why], "env",
                           "补齐 node 环境后重跑", len(outcomes), sum(outcomes))
        outcomes.append(run["rc"] == 0)
        if run["rc"] != 0:
            evidence.append(run["tail"][-400:])
    if all(outcomes):
        return _result("PASS", evidence, repeats=len(outcomes))
    if any(outcomes):
        return _result("FLAKY", evidence, "flaky", "隔离复跑并归因",
                       len(outcomes), sum(outcomes))
    return _result("FAIL", evidence, "product", "看 node --test 输出归因",
                   len(outcomes), 0)


def screenshot_adapter(card, root, max_repeats):
    catalog = Path(root) / "docs/screenshot-baseline/catalog.json"
    try:
        count = len(json.loads(catalog.read_text(encoding="utf-8"))["images"])
    except (OSError, ValueError, KeyError) as exc:
        return _result("BLOCKED", [f"catalog unreadable: {exc}"], "env",
                       "catalog/manifest 资产缺失，先恢复基线资产")
    run = run_command([sys.executable, "scripts/screenshot-baseline-manifest.py",
                       "--check"], root, card["cost"]["p95_seconds"] * 2)
    evidence = [f"screenshot catalog images={count}",
                f"manifest --check rc={run['rc']}"]
    if run["missing"] or run["timed_out"]:
        return _result("BLOCKED", evidence, "env", "补齐环境后重跑")
    if run["rc"] != 0:
        return _result("FAIL", evidence + [run["tail"][-400:]], "unknown",
                       "先分类：产品变化/基线漂移/环境，不自动重录、不调阈值")
    return _result("PASS", evidence)


def synthetic_adapter(card, root, max_repeats):
    leaked = sorted(k for k in os.environ if REAL_BACKEND_ENV.search(k))
    if leaked:
        return _result("BLOCKED",
                       [f"env 含真实后端凭据指向 {','.join(leaked)}，拒绝执行"],
                       "env", "清掉真实后端环境变量后以假 provider 重跑")
    run = run_command(["node", "scripts/tryon-operator/e2e-local.mjs"], root,
                      card["cost"]["p95_seconds"] * 2)
    evidence = ["tryon-operator e2e-local (MemoryStore fake provider)"]
    if run["missing"] or run["timed_out"]:
        return _result("BLOCKED", evidence, "env", "补齐 node 环境后重跑")
    passes = run["tail"].count("PASS ")
    evidence.append(f"e2e-local rc={run['rc']} pass-steps-tail={passes}")
    if run["rc"] != 0:
        return _result("FAIL", evidence + [run["tail"][-400:]], "product",
                       "看 e2e-local 输出归因删除审计/队列回归")
    return _result("PASS", evidence)


def device_adapter(card, root, max_repeats):
    return _result("NOT_RUN",
                   [f"device/manual: {card['environment']['detail']}"],
                   "none",
                   "真机验后用 --fill 回填（须带 device/at/evidence），缺一仍记 U",
                   repeats=0, passed=0)


E2E_JUNIT_DIR = ""


def e2e_adapter(card, root, max_repeats, junit_dir=None):
    """Maestro journey judge (Issue #593): report only, never fake PASS.

    Without a JUnit directory from the existing non-required E2E CI /
    nightly run (e2e-report/<flow>.xml, see e2e/run-smoke.sh) the card
    stays NOT_RUN (U) and can be backfilled with --fill. With one, the
    flow file named on the card maps to its XML: missing file NOT_RUN,
    unparsable or zero-testcase BLOCKED, failures/errors FAIL.
    """
    flows = [r.split()[0] for r in card["existing_tests"]
             if r.split()[0].startswith("e2e/flows/")]
    if len(flows) != 1:
        return _result("BLOCKED", [f"e2e: card flow refs {flows}"], "judge",
                       "卡上须恰好引用一条 e2e/flows/*.yaml，检查 existing_tests",
                       repeats=0, passed=0)
    flow = flows[0]
    directory = E2E_JUNIT_DIR if junit_dir is None else junit_dir
    if not directory:
        return _result(
            "NOT_RUN",
            [f"e2e-maestro flow={flow} 无 JUnit 结果，未真跑不假报 PASS"],
            "none",
            "真跑走既有非必需 CI/夜间后用 --e2e-junit e2e-report 引用，"
            "或 --fill 回填（须 status/device/at/evidence）",
            repeats=0, passed=0)
    xml_path = Path(directory) / (Path(flow).stem + ".xml")
    if not xml_path.exists():
        return _result("NOT_RUN",
                       [f"e2e-maestro flow={flow} JUnit 缺失 {xml_path}"],
                       "none", "补齐该 flow 的 JUnit 报告后重跑影子报告",
                       repeats=0, passed=0)
    try:
        root_el = ET.parse(xml_path).getroot()
        suites = [root_el] if root_el.tag == "testsuite" \
            else list(root_el.iter("testsuite"))
        tests = sum(int(s.get("tests", 0)) for s in suites)
        bad = sum(int(s.get("failures", 0)) + int(s.get("errors", 0))
                  for s in suites)
    except (OSError, ET.ParseError, ValueError) as exc:
        return _result("BLOCKED",
                       [f"e2e-maestro flow={flow} JUnit 不可解析 {xml_path}: {exc}"],
                       "env", "核对 JUnit artifact 完整性后重跑，不改判卷",
                       repeats=0, passed=0)
    evidence = [f"e2e-maestro flow={flow} junit={xml_path} "
                f"tests={tests} failures+errors={bad}"]
    if tests == 0:
        return _result("BLOCKED", evidence + ["零 testcase 不假报 PASS"],
                       "env", "核对 Maestro 是否真跑该 flow 后重跑",
                       repeats=0, passed=0)
    if bad:
        return _result("FAIL", evidence, "product",
                       "看 Maestro JUnit 与截图 artifact 归因旅程回归",
                       repeats=1, passed=0)
    return _result("PASS", evidence, repeats=1, passed=1)


# Explicit per-task adapter wiring: which existing assets judge each card.
TASK_ADAPTERS = {
    "T01": ["worker", "gradle"], "T02": ["gradle"], "T03": ["gradle"],
    "T04": ["synthetic", "gradle"], "T05": ["gradle"], "T06": ["gradle"],
    "T07": ["screenshot", "gradle"], "T08": ["gradle"],
    "T09": ["device"], "T10": ["screenshot", "gradle"],
    "T11": ["screenshot", "gradle"], "T12": ["gradle"],
    "T13": ["gradle", "e2e"], "T14": ["e2e"], "T15": ["e2e"],
    "T16": ["e2e"], "T17": ["e2e"], "T18": ["e2e"],
    "T19": ["gradle", "e2e"],
}
ADAPTERS = {"gradle": gradle_adapter, "worker": worker_adapter,
            "screenshot": screenshot_adapter, "synthetic": synthetic_adapter,
            "device": device_adapter, "e2e": e2e_adapter}


def run_task(card, root, max_repeats=1, adapter_fn=None):
    started = time.monotonic()
    if adapter_fn is not None:
        outcome = adapter_fn(card)
    else:
        parts = [ADAPTERS[name](card, root, max_repeats)
                 for name in TASK_ADAPTERS.get(card["id"], ["gradle"])]
        outcome = _combine(parts) if len(parts) > 1 else parts[0]
    assertion_result = {"PASS": "PASS", "FAIL": "FAIL", "FLAKY": "FAIL",
                        "BLOCKED": "BLOCKED", "NOT_RUN": "NOT_RUN"}[outcome["status"]]
    return {
        "task_id": card["id"], "task_version": card["version"],
        "status": outcome["status"], "repeats": outcome["repeats"],
        "passed": outcome["passed"],
        "duration_ms": int((time.monotonic() - started) * 1000),
        "assertions": [{"kind": a["kind"], "criterion": a["criterion"],
                        "result": assertion_result}
                       for a in card["assertions"]],
        "evidence": outcome["evidence"] or ["no evidence recorded"],
        "attribution": outcome["attribution"],
        "next_action": outcome["next_action"],
        "_suite": card["suite"], "_severity": card["severity"],
        "_title": card["title"], "_planned_repeats": card["repeats"],
    }


def apply_fill(trials, fill):
    """Apply device/manual backfill; incomplete entries stay NOT_RUN (U)."""
    for trial in trials:
        entry = fill.get(trial["task_id"]) if isinstance(fill, dict) else None
        if not isinstance(entry, dict) or trial["status"] != "NOT_RUN":
            continue
        if entry.get("status") not in ("PASS", "FAIL") or not entry.get("device") \
                or not entry.get("at") or not entry.get("evidence"):
            trial["next_action"] = "回填不完整（须 status/device/at/evidence），仍记 U"
            continue
        trial["status"] = entry["status"]
        trial["repeats"] = 1
        trial["passed"] = 1 if entry["status"] == "PASS" else 0
        trial["attribution"] = "none" if entry["status"] == "PASS" else "product"
        trial["evidence"] = [f"device={entry['device']} at={entry['at']}"] + \
            [str(e) for e in entry["evidence"]]
        trial["next_action"] = "" if entry["status"] == "PASS" else "真机失败，归因后修复"
        for assertion in trial["assertions"]:
            assertion["result"] = entry["status"]
    return trials


def summarize(trials):
    def suite_count(suite):
        done = [t for t in trials if t["_suite"] == suite
                and t["status"] in ("PASS", "FAIL", "FLAKY")]
        return {"passed": sum(1 for t in done if t["status"] == "PASS"),
                "total": len(done)}
    return {
        "regression": suite_count("regression"),
        "capability": suite_count("capability"),
        "unverified": sum(1 for t in trials if t["status"] == "NOT_RUN"),
        "blocked": sum(1 for t in trials if t["status"] == "BLOCKED"),
        "flaky": sum(1 for t in trials if t["status"] == "FLAKY"),
        "red": any(t["status"] == "FAIL" and t["_severity"] in ("P0", "P1")
                   and t["_suite"] == "regression" for t in trials),
        "duration_ms": sum(t["duration_ms"] for t in trials),
    }


def collect_ci(root, pr_number):
    """Read-only CI conclusions for a PR; never re-runs anything."""
    links = {key: None for key in CI_KEYS.values()}
    if not pr_number:
        return links
    try:
        p = subprocess.run(["gh", "pr", "view", str(pr_number), "--json",
                            "statusCheckRollup"], cwd=root, text=True,
                           capture_output=True, timeout=60)
    except (FileNotFoundError, subprocess.TimeoutExpired):
        return links
    if p.returncode != 0:
        return links
    try:
        rollup = json.loads(p.stdout).get("statusCheckRollup") or []
    except ValueError:
        return links
    for check in rollup:
        key = CI_KEYS.get(check.get("name") or check.get("context") or "")
        if not key:
            continue
        conclusion = (check.get("conclusion") or check.get("status") or "unknown").lower()
        if conclusion not in ("success", "failure", "cancelled", "skipped",
                              "in_progress", "queued"):
            conclusion = "unknown"
        url = check.get("detailsUrl") or check.get("targetUrl") or ""
        if url.startswith("https://"):
            links[key] = {"url": url, "conclusion": conclusion}
    return links


def build_report(cards, trials, base_sha, head_sha, environment, ci_links,
                 review, screenshot_delta):
    summary = summarize(trials)
    public_trials = [{k: v for k, v in t.items() if not k.startswith("_")}
                     for t in trials]
    return {
        "report_version": REPORT_VERSION, "runner_version": RUNNER_VERSION,
        "base_sha": base_sha, "head_sha": head_sha,
        "task_manifest_version": manifest_version(cards),
        "generated_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "environment": environment, "trials": public_trials,
        "summary": summary, "ci_links": ci_links, "review": review,
        "screenshot_delta": screenshot_delta,
        "_trials_meta": trials,
    }


def render_md(report):
    s = report["summary"]
    trials = report["_trials_meta"]
    lines = [
        f"eval-report: head={report['head_sha']} base={report['base_sha']} "
        f"manifest={report['task_manifest_version'][:12]} "
        f"R={s['regression']['passed']}/{s['regression']['total']} "
        f"C={s['capability']['passed']}/{s['capability']['total']} "
        f"U={s['unverified']} blocked={s['blocked']} flaky={s['flaky']} "
        f"red={1 if s['red'] else 0}",
        "", "# Eval 影子报告", "",
    ]
    if s["red"]:
        lines.append("**RED：P0/P1 回归题失败（仅报告标红，不拦合入）。**")
    else:
        lines.append("无 RED。影子报告只出结论，不拦合入、不替代 codex 终审与五项 CI。")
    lines += ["", "| 题 | 状态 | repeats | 耗时ms | 归因 | 下一步 |",
              "|---|---|---:|---:|---|---|"]
    for t in trials:
        lines.append(f"| {t['task_id']} {t['_title']} | {t['status']} | "
                     f"{t['passed']}/{t['repeats']}（卡定 {t['_planned_repeats']}） | "
                     f"{t['duration_ms']} | {t['attribution']} | {t['next_action']} |")
    delta = report["screenshot_delta"]
    lines += ["", "## 截图预期 vs 实际", "",
              f"预期变化 {delta['expected_changed']} 张，实际变化 "
              f"{delta['actual_changed']} 张。{delta['changed_list_ref']}",
              "", "## 五项 CI 与 replay", ""]
    for key in ("detect_changes", "lint", "test", "screenshot_tests",
                "build", "screenshot_replay"):
        entry = report["ci_links"].get(key)
        lines.append(f"- {key}: {entry['conclusion']} {entry['url']}"
                     if entry else f"- {key}: 未采集")
    review = report["review"]
    lines += ["", "## 评审状态", "",
              f"- codex 终审：{review['codex']}",
              f"- Marley 验证：{review['marley']}",
              f"- 真机：{review['device']}",
              "", "## 未验证项", ""]
    unverified = [t for t in trials if t["status"] in ("NOT_RUN", "BLOCKED")]
    if unverified:
        lines += [f"- {t['task_id']} {t['status']}：{t['next_action']}"
                  for t in unverified]
    else:
        lines.append("- 无")
    lines += ["", f"总耗时 {s['duration_ms']} ms，环境 {report['environment']}，"
              f"runner {report['runner_version']}。"]
    return "\n".join(lines) + "\n"


def main(argv=None):
    ap = argparse.ArgumentParser(description="Eval shadow runner (report only)")
    ap.add_argument("--base", default="origin/main")
    ap.add_argument("--head", default="HEAD")
    ap.add_argument("--tasks", default="", help="comma list, e.g. T01,T07")
    ap.add_argument("--all", action="store_true")
    ap.add_argument("--collect-only", action="store_true",
                    help="only collect CI conclusions; tasks stay NOT_RUN")
    ap.add_argument("--pr", type=int, default=0)
    ap.add_argument("--out", default="")
    ap.add_argument("--fill", default="", help="device backfill JSON file")
    ap.add_argument("--e2e-junit", default="",
                    help="Maestro JUnit report dir (e2e-report) for T13-T19")
    ap.add_argument("--max-repeats", type=int, default=1)
    ap.add_argument("--environment", default=os.environ.get("EVAL_ENVIRONMENT", "local"))
    ap.add_argument("--codex-status", default="pending")
    ap.add_argument("--marley-status", default="pending")
    ap.add_argument("--device-status", default="not-run")
    ap.add_argument("--expected-screenshot-changed", type=int, default=0)
    args = ap.parse_args(argv)

    global E2E_JUNIT_DIR
    E2E_JUNIT_DIR = args.e2e_junit
    cards, errors = load_cards()
    if errors:
        for error in errors:
            print(f"FAIL {error}")
        print("eval-run: task cards invalid; this is a usage error, not an eval failure")
        return 2
    base_sha, head_sha = git_sha(ROOT, args.base), git_sha(ROOT, args.head)
    if not base_sha or not head_sha:
        print("eval-run: cannot resolve base/head; usage error, not an eval failure")
        return 2

    changed = changed_files(ROOT, args.base, args.head)
    if args.tasks:
        wanted = [t.strip() for t in args.tasks.split(",") if t.strip()]
        unknown = [t for t in wanted if t not in cards]
        if unknown:
            print(f"eval-run: unknown tasks {unknown}; usage error, not an eval failure")
            return 2
        selected, note = wanted, "manual selection"
    elif args.all or args.collect_only:
        selected, note = sorted(cards), "full set"
    else:
        picked, note = affected_tasks(changed)
        selected = sorted(cards) if picked is None else sorted(picked)

    trials = []
    for task_id in selected:
        card = cards[task_id]
        if args.collect_only:
            outcome = _result("NOT_RUN", ["collect-only: 未本地执行"], "none",
                              "影子运行排期后执行", repeats=0, passed=0)
            trials.append(run_task(card, ROOT, adapter_fn=lambda c, o=outcome: o))
        else:
            trials.append(run_task(card, ROOT, max(1, args.max_repeats)))

    if args.fill:
        try:
            fill = json.loads(Path(args.fill).read_text(encoding="utf-8"))
            if not isinstance(fill, dict):
                raise ValueError("fill top level must be an object")
        except (OSError, ValueError) as exc:
            print(f"eval-run: bad --fill file {exc}; usage error, not an eval failure")
            return 2
        trials = apply_fill(trials, fill)

    shot_changed = [p for p in changed if p.startswith("app/src/test/screenshots/")]
    report = build_report(
        cards, trials, base_sha, head_sha, args.environment,
        collect_ci(ROOT, args.pr),
        {"codex": args.codex_status, "marley": args.marley_status,
         "device": args.device_status},
        {"expected_changed": args.expected_screenshot_changed,
         "actual_changed": len(shot_changed),
         "changed_list_ref": ("变化清单：" + ",".join(shot_changed[:20]))
         if shot_changed else "无截图基线文件变化"})
    ev = _load_validator()
    schema = ev.load_schema(ROOT, "report.schema.json")
    schema_errors = []
    ev.validate_schema({k: v for k, v in report.items() if not k.startswith("_")},
                       schema, schema, "report", schema_errors)
    if schema_errors:
        for error in schema_errors:
            print(f"FAIL {error}")
        print("eval-run: generated report violates report.schema; runner bug, not an eval failure")
        return 2

    out = Path(args.out) if args.out else ROOT / ".eval" / head_sha[:12]
    out.mkdir(parents=True, exist_ok=True)
    public = {k: v for k, v in report.items() if not k.startswith("_")}
    (out / "report.json").write_text(
        json.dumps(public, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    (out / "report.md").write_text(render_md(report), encoding="utf-8")
    s = report["summary"]
    print(f"eval-report: {out}/report.md note={note} "
          f"R={s['regression']['passed']}/{s['regression']['total']} "
          f"U={s['unverified']} blocked={s['blocked']} flaky={s['flaky']} "
          f"red={1 if s['red'] else 0} duration_ms={s['duration_ms']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
