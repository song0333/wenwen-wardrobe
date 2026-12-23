#!/usr/bin/env python3
import importlib.util, sys
from pathlib import Path
spec = importlib.util.spec_from_file_location("aff", Path(__file__).parent / "affected-screenshots.py")
m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
base = "app/src/main/java/com/wenwen/wardrobe/ui/"
assert m.affected([base+"today/TodayModels.kt"]) == (False, {"今日"})
assert m.affected([base+"shuffle/ShuffleScreen.kt"]) == (False, {"今日", "搭配"})
assert m.affected([base+"match/X.kt", base+"tryon/Y.kt"]) == (False, {"搭配", "试穿"})
assert m.affected([base+"theme/Tokens.kt"])[0] is True
assert m.affected(["app/src/main/java/com/wenwen/wardrobe/domain/X.kt"])[0] is True
assert m.affected(["docs/X.md"]) == (False, set())
for d,g in [("favorites","搭配"),("likes","搭配")]:
    assert m.affected([base+d+"/X.kt"]) == (False, {g}), d
print("all affected-screenshots self-tests PASS")
