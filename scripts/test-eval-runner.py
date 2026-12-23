#!/usr/bin/env python3
import importlib.util
import json
import pathlib
import tempfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location("eval_runner", ROOT / "scripts/eval-runner.py")
mod = importlib.util.module_from_spec(spec); spec.loader.exec_module(mod)

data = mod.load_manifest(ROOT / "docs/evals/tasks.json")
assert [t["id"] for t in data["tasks"]] == [f"T{i:02d}" for i in range(1, 13)]
assert all(t["owner"] and t["fixture"]["id"] and t["evidence"] for t in data["tasks"])
assert data["tasks"][3]["command"] is None  # T04 等 #267，不假装通过

with tempfile.TemporaryDirectory() as td:
    out = pathlib.Path(td) / "out"
    assert mod.main(["--output-dir", str(out), "--only", "T01,T04"]) == 0
    report = json.loads((out / "eval-report.json").read_text())
    assert report["summary"]["U"] == 2 and report["summary"]["R"]["executed"] == 0
    assert (out / "eval-report.md").exists()

base = dict(data["tasks"][0])
ok = dict(base, repetitions=1, command=["{python}", "-c", "pass"])
assert mod.run_task(ok, True, 1, 30)["status"] == "PASS"
bad = dict(base, repetitions=1, command=["{python}", "-c", "raise SystemExit(1)"])
assert mod.run_task(bad, True, 1, 30)["status"] == "FAIL"
missing = dict(base, repetitions=1, command=["definitely-missing-eval-command"])
assert mod.run_task(missing, True, 1, 30)["status"] == "BLOCKED"

with tempfile.TemporaryDirectory() as td:
    p = pathlib.Path(td) / "tasks.json"
    evil = json.loads(json.dumps(data)); evil["tasks"][0]["title"] = "token: abc"
    p.write_text(json.dumps(evil))
    try:
        mod.load_manifest(p); raise AssertionError("secret not rejected")
    except ValueError:
        pass
for bad_reps in (0, -1):
    try:
        mod.run_task(ok, True, bad_reps, 30); raise AssertionError("bad repetitions accepted")
    except ValueError:
        pass
with tempfile.TemporaryDirectory() as td:
    out = pathlib.Path(td) / "strict"
    assert mod.main(["--output-dir", str(out), "--only", "T01", "--strict"]) == 1
    for mutate in (
        lambda d: d["tasks"][0].update(steps=[]),
        lambda d: d["tasks"][0].update(repetitions="x"),
        lambda d: d["tasks"][0].update(title='{"token":"abc"}'),
        lambda d: d["tasks"][0].update(title='{"password":"abc"}'),
        lambda d: d["tasks"][0].update(title='{"api_key":"abc"}'),
    ):
        evil = json.loads(json.dumps(data)); mutate(evil)
        p = pathlib.Path(td) / "tasks.json"; p.write_text(json.dumps(evil))
        try:
            mod.load_manifest(p); raise AssertionError("invalid manifest accepted")
        except ValueError:
            pass
print("test-eval-runner PASS")
