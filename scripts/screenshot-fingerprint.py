#!/usr/bin/env python3
"""今日页截图输入指纹：只覆盖今日页整屏截图的真实渲染依赖。

本地截图脚本和 CI 对比共用同一算法。指纹防的是误提交过期截图，
不是可信渲染证明：人为把旧图绑定到新指纹仍可绕过，靠人工评审兜底。

2026-12-18 收窄（Issue #110）：旧口径覆盖 app/src/main 全部文件，
但门禁只验证今日页亮暗两张图。其他页面改动、导航路由接线、
并行 PR 同步 main 都会让指纹过期，像素差异为零也判失败，
manifest 还成了所有 PR 的共享热点反复冲突。新口径用包含清单
定义今日页依赖：入口、今日页、共享组件、主题令牌、脚手架、路由枚举（底栏显隐/Tab/起始路由）、
资源与构建文件。其他页面包和 WenwenApp 路由分发不在清单内，
改它们不触发今日页重截；各页面自身视觉回归靠 Roborazzi 基准
与 PR 证据图。今日页新增渲染依赖时必须同步把路径加进清单，
并同步 .github/workflows/ci.yml 的 ui 判定，两处口径一致。
"""
import hashlib
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
# 今日页整屏截图的渲染依赖（包含清单，不用排除式规则）
PATTERNS = [
    "app/src/main/java/com/wenwen/wardrobe/MainActivity.kt",
    "app/src/main/java/com/wenwen/wardrobe/ui/today",
    # 今日只洗牌（Issue #521）：今日根页渲染洗牌页，洗牌包进指纹
    "app/src/main/java/com/wenwen/wardrobe/ui/shuffle",
    "app/src/main/java/com/wenwen/wardrobe/ui/components",
    # 顶部浮层宿主挂在脚手架上渲染（Issue #547），进指纹。
    "app/src/main/java/com/wenwen/wardrobe/ui/notice",
    "app/src/main/java/com/wenwen/wardrobe/ui/theme",
    "app/src/main/java/com/wenwen/wardrobe/ui/navigation/WenwenShell.kt",
    # 宿主推荐管线、推荐规则与演示候选池决定今日首套（Issue #132），
    # 改它们可能改变今日整屏图，同步进指纹；ci.yml ui 正则同口径。
    "app/src/main/java/com/wenwen/wardrobe/ui/navigation/RecommendationHost.kt",
    "app/src/main/java/com/wenwen/wardrobe/domain/rules/RecommendationRules.kt",
    "app/src/main/java/com/wenwen/wardrobe/ui/match/MatchModels.kt",
    # 路由枚举决定底栏显隐、Tab 集合与起始路由，直接影响今日页整屏图
    "app/src/main/java/com/wenwen/wardrobe/ui/navigation/WenwenRoute.kt",
    # res 只含渲染子目录；xml 下是备份规则与文件路径，不参与渲染，
    # 改它们不触发今日页重截（Issue #402 备份排除触发的误报，同 #110 口径）。
    "app/src/main/res/drawable",
    "app/src/main/res/drawable-nodpi",
    "app/src/main/res/mipmap-anydpi-v26",
    "app/src/main/res/values",
    "app/src/main/res/values-night",
    "app/src/main/AndroidManifest.xml",
    "app/build.gradle.kts",
    "build.gradle.kts",
    "settings.gradle.kts",
    "gradle.properties",
    "gradle/wrapper/gradle-wrapper.properties",
]
# 仓库目前没有版本目录，依赖版本直接写在 app/build.gradle.kts（已在清单内）。
# 将来若引入版本目录，它影响渲染依赖版本，存在时自动进指纹。
OPTIONAL_PATTERNS = [
    "gradle/libs.versions.toml",
]


def fingerprint(root=ROOT):
    files = []
    for pat in PATTERNS + OPTIONAL_PATTERNS:
        p = root / pat
        if p.is_dir():
            files += [f for f in p.rglob("*") if f.is_file()]
        elif p.is_file():
            files.append(p)
        elif pat in OPTIONAL_PATTERNS:
            continue
        else:
            raise FileNotFoundError(f"指纹输入缺失：{pat}，清单与仓库结构脱节，先修清单")
    h = hashlib.sha256()
    for f in sorted(files, key=lambda x: str(x.relative_to(root))):
        h.update(str(f.relative_to(root)).encode())
        h.update(b"\0")
        h.update(f.read_bytes())
        h.update(b"\0")
    return h.hexdigest()


if __name__ == "__main__":
    print(fingerprint())
