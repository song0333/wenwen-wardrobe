#!/usr/bin/env python3
"""截图指纹口径回归测试（Issue #110）。

构造临时仓库树验证三条：
1. 改其他页面包或 WenwenApp 路由接线，指纹不变，不触发今日页重截。
2. 改今日页依赖（today/components/theme/脚手架/资源/构建），指纹必变。
3. 清单路径缺失时报错，不静默跳过。
"""
import re
import sys
import tempfile
from importlib import import_module
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
mod = import_module("screenshot-fingerprint")

OTHER_PAGE = "app/src/main/java/com/wenwen/wardrobe/ui/settings/SettingsScreen.kt"
ROUTE_WIRING = "app/src/main/java/com/wenwen/wardrobe/ui/navigation/WenwenApp.kt"


def build_tree(root):
    for pat in mod.PATTERNS:
        p = root / pat
        if pat.endswith((".kt", ".xml", ".kts", ".properties")):
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text(f"// {pat}\n")
        else:
            p.mkdir(parents=True, exist_ok=True)
            (p / "Seed.kt").write_text(f"// {pat}\n")
    for rel in (OTHER_PAGE, ROUTE_WIRING):
        p = root / rel
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text("// seed\n")


def check_ci_regex_matches_patterns():
    """ci.yml 的 ui 正则必须与指纹清单同口径，防两处漂移。"""
    ci = (Path(__file__).resolve().parent.parent / ".github/workflows/ci.yml").read_text()
    m = re.search(r"grep -qE '([^']*WenwenShell[^']*)'", ci)
    assert m, "ci.yml 里找不到 ui 判定正则"
    regex = re.compile(m.group(1))
    for pat in mod.PATTERNS + mod.OPTIONAL_PATTERNS:
        sample = pat if pat.endswith((".kt", ".xml", ".kts", ".properties", ".toml")) else pat + "/Seed.kt"
        assert regex.search(sample), f"ci ui 正则漏判今日页依赖：{sample}"
    for rel in (OTHER_PAGE, ROUTE_WIRING,
                "app/src/main/java/com/wenwen/wardrobe/ui/navigation/WenwenRoute.kt",
                "app/src/main/java/com/wenwen/wardrobe/domain/rules/X.kt"):
        assert not regex.search(rel), f"ci ui 正则误判非今日页文件：{rel}"


def main():
    with tempfile.TemporaryDirectory() as td:
        root = Path(td)
        build_tree(root)
        base = mod.fingerprint(root)

        for rel in (OTHER_PAGE, ROUTE_WIRING):
            p = root / rel
            p.write_text("// changed\n")
            assert mod.fingerprint(root) == base, f"改 {rel} 不应让今日页指纹过期"
            p.write_text("// seed\n")

        for pat in mod.PATTERNS:
            p = root / pat
            target = p if p.is_file() else p / "Seed.kt"
            original = target.read_text()
            target.write_text(original + "// changed\n")
            assert mod.fingerprint(root) != base, f"改今日页依赖 {pat} 必须让指纹变化"
            target.write_text(original)

        missing = root / mod.PATTERNS[0]
        missing.unlink()
        try:
            mod.fingerprint(root)
        except FileNotFoundError:
            pass
        else:
            raise AssertionError("清单路径缺失必须报错")

    check_ci_regex_matches_patterns()
    print("截图指纹口径测试通过：其他页面不过期，今日页依赖必过期，缺失报错，CI 口径一致")
    return 0


if __name__ == "__main__":
    sys.exit(main())
