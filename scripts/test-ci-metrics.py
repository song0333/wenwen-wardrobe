#!/usr/bin/env python3
import importlib.util
from pathlib import Path
spec = importlib.util.spec_from_file_location("m", Path(__file__).parent / "ci-metrics.py")
m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
assert m.p90(list(range(1, 11))) == 9
assert m.p90([1, 2]) == 2
assert m.p90([]) == 0
by = m.summarize([{"conclusion": c} for c in ("success", "cancelled", "skipped")])
assert by == {"success": 1, "cancelled": 1, "skipped": 1}
print("all ci-metrics self-tests PASS")
