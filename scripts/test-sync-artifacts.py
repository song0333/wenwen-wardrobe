#!/usr/bin/env python3
"""sync-artifacts 自测：计数口径与 --check 幂等（Issue #454 PR B）。"""
import importlib.util, subprocess, sys
from pathlib import Path
spec = importlib.util.spec_from_file_location("sync", Path(__file__).parent / "sync-artifacts.py")
m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
c = m.counts()
assert len(set(c.values())) == 1, f"counts drift {c}"
print("PASS counts", c)
p = subprocess.run(["python3", "scripts/sync-artifacts.py", "--check"],
                   cwd=Path(__file__).parent.parent, capture_output=True, text=True)
print(p.stdout.strip().splitlines()[-1])
assert p.returncode == 0, p.stdout + p.stderr
print("all sync-artifacts self-tests PASS")
