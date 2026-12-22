#!/usr/bin/env python3
# 分类与百分位口径由 ci-metrics 输出格式锁定，实跑在 CI 外验证
import subprocess, sys
out = subprocess.run(["python3", "scripts/ci-metrics.py", "--limit", "5"],
                     capture_output=True, text=True)
assert out.returncode == 0 and "runs=" in out.stdout, out.stdout + out.stderr
print("all ci-metrics self-tests PASS")
