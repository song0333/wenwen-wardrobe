#!/usr/bin/env python3
"""Self-test for scripts/eval-validate.py: real cards pass, bad cards are caught."""
import importlib.util
import json
import shutil
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location("eval_validate", ROOT / "scripts" / "eval-validate.py")
ev = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ev)

FAILURES = []


def check(name, condition, detail=""):
    print(("PASS " if condition else "FAIL ") + name + (f" {detail}" if detail and not condition else ""))
    if not condition:
        FAILURES.append(name)


def bad_card_errors(mutate):
    """Copy T01 into a temp dir, mutate its text, return validator errors."""
    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp) / "T01.yaml"
        text = (ROOT / "docs" / "evals" / "tasks" / "T01.yaml").read_text(encoding="utf-8")
        path.write_text(mutate(text), encoding="utf-8")
        _, errors = ev.validate_paths([path], ROOT)
        return errors


cards, errors = ev.validate_directory(ROOT / "docs" / "evals" / "tasks", ROOT)
check("20 real cards validate", not errors and len(cards) == 20, str(errors))
check("card ids T01-T20", sorted(cards) == [f"T{i:02d}" for i in range(1, 21)])
check("all shadow regression zero external calls",
      all(c["mode"] == "shadow" and c["suite"] == "regression" and c["cost"]["external_calls"] == 0
          for c in cards.values()))

check("missing field caught",
      any("missing required field" in e for e in bad_card_errors(lambda t: t.replace('severity: "P0"\n', ""))))
check("unknown field caught",
      any("unknown field" in e for e in bad_card_errors(lambda t: t + 'bogus_field: "x"\n')))
check("bad enum caught",
      any("not in" in e for e in bad_card_errors(lambda t: t.replace('severity: "P0"', 'severity: "P9"'))))
check("nonexistent test class caught",
      any("not found under app/src/test" in e for e in bad_card_errors(
          lambda t: t.replace("TryOnSemiAutoControllerTest", "NoSuchControllerTest"))))
check("nonexistent test path caught",
      any("does not exist" in e for e in bad_card_errors(
          lambda t: t.replace("workers/tryon-queue/test/queue.test.js", "workers/tryon-queue/test/nope.test.js"))))
check("unregistered fixture caught",
      any("not registered" in e for e in bad_card_errors(
          lambda t: t.replace("fx-tryon-dup-01", "fx-never-registered-01"))))
token = "ghp_" + "A" * 36
check("credential-shaped string caught",
      any("credential-shaped" in e for e in bad_card_errors(
          lambda t: t.replace("历史事故：无防重复", token))))
escaped_token = "ghp_" + chr(92) + "u0041" + "B" * 24
check("escaped credential-shaped string caught",
      any("credential-shaped" in e for e in bad_card_errors(
          lambda t: t.replace("历史事故：无防重复", escaped_token))))
check("yaml anchor rejected",
      any("unsupported YAML" in e for e in bad_card_errors(
          lambda t: t.replace('owner: "marley"', "owner: &owner marley"))))
check("yaml flow mapping rejected",
      any("unsupported YAML" in e for e in bad_card_errors(
          lambda t: t.replace('fixture:\n  id: "fx-tryon-dup-01"\n  version: 1\n  kind: "synthetic"',
                              'fixture: {id: "fx-tryon-dup-01"}'))))
check("shadow external calls caught",
      any("external_calls" in e for e in bad_card_errors(
          lambda t: t.replace("external_calls: 0", "external_calls: 1"))))

with tempfile.TemporaryDirectory() as tmp:
    shutil.copy(ROOT / "docs" / "evals" / "tasks" / "T01.yaml", Path(tmp) / "T01.yaml")
    shutil.copy(ROOT / "docs" / "evals" / "tasks" / "T01.yaml", Path(tmp) / "T02.yaml")
    _, dup_errors = ev.validate_directory(tmp, ROOT)
check("duplicate or mismatched id caught", bool(dup_errors), str(dup_errors))

def bad_e2e_errors(mutate):
    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp) / "T13.yaml"
        text = (ROOT / "docs" / "evals" / "tasks" / "T13.yaml").read_text(encoding="utf-8")
        path.write_text(mutate(text), encoding="utf-8")
        _, errors = ev.validate_paths([path], ROOT)
        return errors

check("e2e card wrong flow number caught",
      any("e2e-maestro card must reference" in e for e in bad_e2e_errors(
          lambda t: t.replace("e2e/flows/01-import-batch.yaml",
                              "e2e/flows/02-today-shuffle.yaml"))))
check("e2e card missing flow caught",
      any("e2e-maestro card must reference" in e for e in bad_e2e_errors(
          lambda t: t.replace('  - "e2e/flows/01-import-batch.yaml"\n', ""))))
check("e2e card without unit class caught",
      any("at least one unit test class" in e for e in bad_e2e_errors(
          lambda t: t.replace('  - "BatchSkip565Test"\n', "")
                      .replace('  - "FlowImportControllerTest"\n', ""))))
check("unknown environment kind caught",
      any("not in" in e for e in bad_e2e_errors(
          lambda t: t.replace('kind: "e2e-maestro"', 'kind: "e2e-unknown"'))))

report_schema = ev.load_schema(ROOT, "report.schema.json")
sha = "a" * 40
report = {
    "report_version": 1, "runner_version": "0.1.0", "base_sha": sha, "head_sha": sha,
    "task_manifest_version": "0123abcd", "generated_at": "2026-12-23T00:00:00+08:00",
    "environment": "unit",
    "trials": [{"task_id": "T01", "task_version": 1, "status": "PASS", "repeats": 25,
                "passed": 25, "duration_ms": 100, "assertions": [], "evidence": [],
                "attribution": "none", "next_action": ""}],
    "summary": {"regression": {"passed": 1, "total": 1}, "capability": {"passed": 0, "total": 0},
                "unverified": 0, "blocked": 0, "flaky": 0, "red": False, "duration_ms": 100},
    "ci_links": {k: None for k in
                 ["detect_changes", "lint", "test", "screenshot_tests", "build", "screenshot_replay"]},
    "review": {"codex": "pending", "marley": "pending", "device": "not-run"},
    "screenshot_delta": {"expected_changed": 0, "actual_changed": 0, "changed_list_ref": ""},
}
errs = []
ev.validate_schema(report, report_schema, report_schema, "report", errs)
check("sample report validates", not errs, str(errs))
bad_report = dict(report, total_score=99)
errs = []
ev.validate_schema(bad_report, report_schema, report_schema, "report", errs)
check("report unknown field caught", any("unknown field" in e for e in errs), str(errs))

print(f"test-eval-validate: {'OK' if not FAILURES else str(len(FAILURES)) + ' failure(s)'}")
sys.exit(1 if FAILURES else 0)
