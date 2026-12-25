# 测试覆盖率基线冻结（B0）

- 冻结日期：2026-12-25（Issue #559，母项 #558，用户批准全部推进）
- 代码基线：main `ea77397`（test.41 发版提交）
- 量测环境：tona（Daytona marley-ci）全量 JVM 单测，Kover 0.9.9
- 依据：覆盖率报告与整改方案（2026-12-25 07:28 / 07:34，用户侧文件），本文件是入仓真源，后续批次只许在本文件登记新基线，不许口头改口径。

## 基线数字（冻结）

| 口径 | 行覆盖 | 分支覆盖 | 说明 |
|---|---|---|---|
| 门禁口径（Kover 现有排除，`koverVerifyDebug` 实际卡的份） | **89.5%（8369/9354）** | **71.9%（3385/4710）** | 门槛行 80 / 分支 70，分支余量约 1.9 个百分点 |
| 全量口径（含 ui 层，临时中和排除规则量测） | **78.2%（30319/38777）** | **62.7%（13918/22189）** | 只看趋势，不作门禁目标，不逼绘制代码刷行数 |
| JVM 单测发现数 | **1480**（量测时 4 失败、28 跳过） | — | 4 个失败在 B1（Issue #560）逐个修根因，禁 @Ignore、禁扩大排除消失败 |

B1 落地后最终 head 实测（CI artifact 与 tona 一致）：门禁行 8369/9354 等于 89.5%、分支 3387/4710 等于 71.9%，未覆盖分支 1323。分支分子比冻结基线多 2，是 4 个失败修复后全量跑通的实测增量；冻结基线仍以 ea77397 量测的 3385 为准，两者口径不同，不互相覆盖。

过渡期覆盖不低于本基线；每 PR 汇报分子 / 分母 / 未覆盖分支绝对数，不只报百分比。新增或修改逻辑 diff 覆盖行 ≥90%、分支 ≥80%，关键规则行 ≥95%、分支 ≥90%。

目标（整改方案，用户批准推进）：逻辑层总体行 ≥90%、分支 ≥80%；关键业务组（imports、repository/local、今日模型偏好、试穿配置状态机、锁态跨页）行 ≥90%、分支 ≥85%，按组聚合，不给小文件单设硬线。

## 七条主流程覆盖基线（逐条核对）

用户 2026-12-25 强调：录入、推荐、搭配、试穿、心动收藏、穿了记录、备份恢复，每条线单测和 E2E 都要有，验收逐条核对。推荐与搭配分开核对，不合并报数。

| 主流程 | 单测行覆盖基线（全量口径） | 单测分支 | E2E 现状与规划 |
|---|---|---|---|
| 录入 | 86.5%（7071/8179） | 66.9% | Maestro 冒烟 01 批量导入重复确认（夜间跑，非必需） |
| 推荐（今日洗牌） | 69.0%（1640/2377） | 57.1% | Maestro 冒烟 02 今日洗牌（夜间跑，非必需） |
| 搭配 | 83.3%（1766/2119） | 68.4% | Maestro 冒烟 03 搭配 FanMenu 入口（夜间跑，非必需；扇区判定单测覆盖） |
| 试穿 | 65.4%（3419/5225） | 56.6% | Maestro 冒烟 04 试穿诚实失败（夜间跑，非必需；不真生成） |
| 心动收藏 | 与穿了记录合并量测 89.8%（607/676） | 76.7%（合并） | Maestro 冒烟 05 心动收藏（夜间跑，非必需） |
| 穿了记录 | 与心动收藏合并量测（同上），拆分分子分母待 B2 补量测，不编造 | 同上 | Maestro 冒烟 06 穿了记录单独一条（夜间跑，非必需） |
| 备份恢复 | data/backup 包 93.3%（分子分母未单独量测，B2 补） | 72.6% | Maestro 冒烟 07 备份恢复含误选文件（夜间跑，非必需） |

E2E 冒烟共 7 条：批量导入重复确认、今日洗牌、搭配 FanMenu、试穿诚实失败、心动收藏、穿了记录、备份恢复含误入口。跨线冒烟「锁态跨页」待锁态跨页裁决（#552）后补，不在本批。E2E 节奏：先夜间跑攒稳定性，稳定后非必需进 CI，升必需须用户再批准；不替代 JVM 全量单测。

未覆盖关键分支（按风险，整改批次逐项清）：试穿半自动 UI 零覆盖已消除（B2B 状态矩阵 #579）、宿主协调层 WenwenApp 41.5%、今日页偏好与模型（TodayPreferenceStore 11.2%、TodayModels 分支 10.6%）、更新安装路径（UpdateInstaller 6.2%，门禁排除、真机验）、StyleScreen 零覆盖。

## 排除清单（冻结，新增须单独审查）

Kover 门禁排除（`app/build.gradle.kts` kover filters）：

- `com.wenwen.wardrobe.ui.*`（界面层靠截图与交互测试，不追行覆盖）
- `com.wenwen.wardrobe.MainActivity*`
- `com.wenwen.wardrobe.update.UpdateClient*`、`UpdateInstaller*`（真实安装路径靠真机清单）
- `*ComposableSingletons*`

JVM 单测运行排除（B1 起，CI 与本地同一口径）：只排除两个截图类 `ScreenshotTest`、`AsyncPhotoScreenshotTest`（截图由 Screenshot replay 双遍复录逐字节门禁把关），经 `-PexcludeScreenshotTests` 属性门控，见 `app/build.gradle.kts`。其余全部 JVM 单测都跑，不维护命名约定或点名子集名单。

新 PR 不得新增未审 exclusion；确需新增时在本文件登记理由并单独审查。禁止把代码挪进 ui 包或生成目录涨数字，禁止 @Ignore 消失败。

## CI 与本地一致命令

```bash
./gradlew :app:testDebugUnitTest -PexcludeScreenshotTests \
  :app:koverVerifyDebug :app:koverXmlReportDebug \
  :app:koverHtmlReportDebug --no-daemon
```

CI Test job 跑同一命令，覆盖率报告（XML + HTML）成功失败都上传 artifact `coverage-and-schema`，保留 14 天。检查名不变：分支保护五项必需 Detect changes、Lint、Test、Screenshot tests、Build，加 Screenshot replay 与 Issue link 共七项，合入前七项全绿。

## 批次顺序

B0 基线冻结（本文件）→ B1 止血（CI 全量单测、修 4 个失败、报告成功也上传）→ B2A 逻辑短板 → B2B 关键 UI 状态加 E2E 冒烟预备 → B3 宿主拆分 → B4 E2E 进 CI。串行合入，队首优先；共享热点同一时间只许队首一条线改。

B2B 落地登记（2026-12-25，Issue #562）：关键 UI 状态矩阵 PR #579 合入（试穿三弹窗、今日加载/错误/空态/喜欢、Artwork 输入契约，15 个测试）；Maestro 七条冒烟入仓 e2e/flows，夜间 workflow e2e-nightly 非必需跑并上传 JUnit 报告，升必需须用户再批准。

B3 落地登记（2026-12-25，Issue #563）：宿主拆分六轴串行合入，行为契约 docs/B3-HOST-BEHAVIOR-CONTRACT.md 先行冻结；纯 reducer、CrossPageIntentRouter、TryOnEntryCoordinator、LockGate、NavigationAdapter 落非 ui 包 com.wenwen.wardrobe.coordination，跨页决策由 JVM 单测锁定，WenwenApp 保留组装与页面分发。抽出逻辑行不低于 90、分支不低于 85 以各 PR tona Kover 实测为准，分子分母见各 PR 正文。页面内容分发不在本轮四轴内，后续另立轴。
