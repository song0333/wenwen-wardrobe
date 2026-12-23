#!/usr/bin/env python3
import importlib.util, pathlib
spec = importlib.util.spec_from_file_location("token_audit", pathlib.Path(__file__).with_name("token-audit.py"))
m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
bad, exempt = m.audit()
assert not bad, bad
assert exempt == {"hairline": 58, "zero": 10, "artwork_alpha": 8, "alpha_formula": 4}, exempt
print("test-token-audit PASS", exempt)
