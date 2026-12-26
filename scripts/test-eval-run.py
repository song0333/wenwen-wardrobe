#!/usr/bin/env python3
"""Self-test for scripts/eval-run.py with fake adapters (no gradle/node runs)."""
import importlib.util
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location("eval_run", ROOT / "scripts" / "eval-run.py")
er = importlib.util.module_from_spec(spec)
spec.loader.exec_module(er)

FAILURES = []


def check(name, condition, detail=""):
    print(("PASS " if condition else "FAIL ") + name +
          (f" {detail}" if detail and not condition else ""))
    if not condition:
        FAILURES.append(name)


cards, errors = er.load_cards()
check("19 cards load", not errors and len(cards) == 19, str(errors))
check("manifest hash stable",
      er.manifest_version(cards) == er.manifest_version(cards)
      and len(er.manifest_version(cards)) == 64)


def fake(status_by_id):
    def run(card):
        status = status_by_id.get(card["id"], "PASS")
        repeats = 0 if status == "NOT_RUN" else 3
        passed = {"PASS": 3, "FLAKY": 2}.get(status, 0)
        attribution = {"FAIL": "product", "BLOCKED": "env",
                       "FLAKY": "flaky"}.get(status, "none")
        return er._result(status, ["fake evidence"], attribution, "next",
                          repeats=repeats, passed=passed)
    return run


trials = [er.run_task(cards[t], ROOT, adapter_fn=fake(
    {"T01": "FAIL", "T04": "BLOCKED", "T06": "FLAKY", "T09": "NOT_RUN"}))
    for t in sorted(cards)]
summary = er.summarize(trials)
check("R counts PASS/FAIL/FLAKY only",
      summary["regression"] == {"passed": 15, "total": 17}, str(summary))
check("C empty separate", summary["capability"] == {"passed": 0, "total": 0})
check("U and BLOCKED separate",
      summary["unverified"] == 1 and summary["blocked"] == 1
      and summary["flaky"] == 1)
check("P0 FAIL is RED", summary["red"] is True)
check("BLOCKED not in denominator",
      summary["regression"]["total"] == 17)

p2_only = [er.run_task(cards["T08"], ROOT, adapter_fn=fake({"T08": "FAIL"}))]
check("P2 FAIL not RED", er.summarize(p2_only)["red"] is False)

sha = "a" * 40
report = er.build_report(
    cards, trials, sha, sha, "unit", {k: None for k in er.CI_KEYS.values()},
    {"codex": "pending", "marley": "pending", "device": "not-run"},
    {"expected_changed": 0, "actual_changed": 0, "changed_list_ref": ""})
ev = er._load_validator()
schema = ev.load_schema(ROOT, "report.schema.json")
errs = []
ev.validate_schema({k: v for k, v in report.items() if not k.startswith("_")},
                   schema, schema, "report", errs)
check("report passes report.schema", not errs, str(errs))

md = er.render_md(report)
check("md anchor first line",
      md.splitlines()[0].startswith(f"eval-report: head={sha} base={sha}")
      and "R=15/17" in md.splitlines()[0] and "red=1" in md.splitlines()[0])
for section in ("## 截图预期 vs 实际", "## 五项 CI 与 replay",
                "## 评审状态", "## 未验证项"):
    check(f"md section {section}", section in md)
check("md numbers match json",
      f"U={summary['unverified']}" in md and f"blocked={summary['blocked']}" in md)

picked, _ = er.affected_tasks(["workers/tryon-queue/src/index.js"])
check("affected tryon queue", picked == {"T01", "T02", "T04"}, str(picked))
picked, _ = er.affected_tasks(
    ["app/src/main/java/com/wenwen/wardrobe/ui/theme/Theme.kt"])
check("affected theme", picked == {"T07", "T08", "T10", "T11"}, str(picked))
picked, note = er.affected_tasks(["docs/INDEX.md"])
check("affected docs-only empty", picked == set(), note)
picked, _ = er.affected_tasks(["gradle/libs.versions.toml"])
check("affected build full", picked is None)
picked, _ = er.affected_tasks(
    ["app/src/main/java/com/wenwen/wardrobe/data/Foo.kt"])
check("affected unmapped product full", picked is None)

device = [er.run_task(cards["T09"], ROOT, adapter_fn=fake({"T09": "NOT_RUN"}))]
er.apply_fill(device, {"T09": {"status": "PASS", "device": "Honor Magic6"}})
check("incomplete fill stays U", device[0]["status"] == "NOT_RUN")
er.apply_fill(device, {"T09": {"status": "PASS", "device": "Honor Magic6",
                               "at": "2026-12-23T16:00:00+08:00",
                               "evidence": ["logcat clean"]}})
check("complete fill applies",
      device[0]["status"] == "PASS" and device[0]["passed"] == 1)

combined = er._combine([er._result("PASS", ["a"]),
                        er._result("BLOCKED", ["b"], "env", "fix env")])
check("combine BLOCKED over PASS", combined["status"] == "BLOCKED")
combined = er._combine([er._result("BLOCKED", ["b"], "env", "x"),
                        er._result("FAIL", ["a"], "product", "y")])
check("combine FAIL over BLOCKED", combined["status"] == "FAIL")

check("unknown task exits 2", er.main(["--tasks", "T99"]) == 2)
for key in ("APP_TOKEN", "OPERATOR_TOKEN", "TRYON_QUEUE_BASE",
            "SUPABASE_URL", "TRYON_API_KEY"):
    check(f"real backend env {key} caught", bool(er.REAL_BACKEND_ENV.search(key)))
import os
os.environ["APP_TOKEN"] = "dummy"
blocked = er.synthetic_adapter(cards["T04"], ROOT, 1)
del os.environ["APP_TOKEN"]
check("synthetic refuses real credential env", blocked["status"] == "BLOCKED")
check("collect_ci without gh returns nulls",
      er.collect_ci(Path("/nonexistent-eval-root"), 513)
      == {k: None for k in er.CI_KEYS.values()})
bad_fill = [er.run_task(cards["T09"], ROOT, adapter_fn=fake({"T09": "NOT_RUN"}))]
er.apply_fill(bad_fill, ["not", "a", "dict"])
check("non-object fill stays U", bad_fill[0]["status"] == "NOT_RUN")
er.apply_fill(bad_fill, {"T09": "not-a-dict"})
check("non-object fill entry stays U", bad_fill[0]["status"] == "NOT_RUN")

picked, _ = er.affected_tasks(["e2e/flows/01-import-batch.yaml"])
check("affected e2e flow01 is T13", picked == {"T13"}, str(picked))
picked, _ = er.affected_tasks(["e2e/fixtures/make_seed_package.py"])
check("affected e2e seed is all journeys",
      picked == {f"T{i}" for i in range(13, 20)}, str(picked))
picked, _ = er.affected_tasks(
    ["app/src/main/java/com/wenwen/wardrobe/data/packages/PackageSniffer.kt"])
check("affected package sniffer is T19", "T19" in (picked or set()), str(picked))

combined = er._combine([er._result("PASS", ["a"]),
                        er._result("NOT_RUN", ["b"], "none", "run e2e",
                                   repeats=0, passed=0)])
check("combine PASS+NOT_RUN stays NOT_RUN", combined["status"] == "NOT_RUN")
combined = er._combine([er._result("FLAKY", ["a"], "flaky", "x",
                                   repeats=3, passed=2),
                        er._result("NOT_RUN", ["b"], "none", "run e2e",
                                   repeats=0, passed=0)])
check("combine NOT_RUN over FLAKY", combined["status"] == "NOT_RUN")

check("e2e adapter no junit is NOT_RUN",
      er.e2e_adapter(cards["T14"], ROOT, 1, junit_dir="")["status"] == "NOT_RUN")
import tempfile
from pathlib import Path as _P
with tempfile.TemporaryDirectory() as tmp:
    check("e2e adapter missing xml is NOT_RUN",
          er.e2e_adapter(cards["T14"], ROOT, 1, junit_dir=tmp)["status"] == "NOT_RUN")
    (_P(tmp) / "02-today-shuffle.xml").write_text(
        '<testsuite tests="1" failures="0" errors="0"></testsuite>')
    check("e2e adapter junit pass",
          er.e2e_adapter(cards["T14"], ROOT, 1, junit_dir=tmp)["status"] == "PASS")
    (_P(tmp) / "02-today-shuffle.xml").write_text(
        '<testsuite tests="1" failures="1" errors="0"></testsuite>')
    check("e2e adapter junit fail",
          er.e2e_adapter(cards["T14"], ROOT, 1, junit_dir=tmp)["status"] == "FAIL")
    (_P(tmp) / "02-today-shuffle.xml").write_text("not xml")
    check("e2e adapter bad xml blocked",
          er.e2e_adapter(cards["T14"], ROOT, 1, junit_dir=tmp)["status"] == "BLOCKED")
    (_P(tmp) / "02-today-shuffle.xml").write_text(
        '<testsuite tests="0" failures="0" errors="0"></testsuite>')
    check("e2e adapter zero tests blocked",
          er.e2e_adapter(cards["T14"], ROOT, 1, junit_dir=tmp)["status"] == "BLOCKED")

print(f"test-eval-run: {'OK' if not FAILURES else str(len(FAILURES)) + ' failure(s)'}")
sys.exit(1 if FAILURES else 0)
