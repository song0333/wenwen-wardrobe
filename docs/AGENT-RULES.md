# 智能体令牌规则（机器可读索引，Issue #576）

本文件只写扫描格式、白名单与例外编号，供审计脚本与智能体读取。
它不是第二份权威规则，也不保存令牌数值：

- 规则正文真源：仓库根 `AGENTS.md`（界面硬约束、令牌与流程规则）。
- 令牌数值真源：`app/src/main/java/com/wenwen/wardrobe/ui/theme/DesignTokens.kt`；
  54 档字阶映射表（字号/字重/字体/行高/适用页面）在 `docs/DESIGN-TOKENS.md` 字号节。
- 例外叙述真源：`docs/TOKEN-AUDIT.md`；本文件只给例外编号与扫描口径。
- 本文件与真源冲突时以真源为准，并在同一 PR 修正本文件。
- 下列计数与行号锚定 #577 1b 迁移后实测（白名单基线 af7aba05，2026-12-25）；
  行号会随代码漂移，机器匹配以「文件 + 基底档 + 覆盖参数 + 分类」为准，行号只作定位参考。

## 扫描格式

| 编号 | 扫描对象 | 范围 | 判定 |
|---|---|---|---|
| SCAN-TYPE-01 | `WenwenTokens.Typography` 语义字阶 | `ui/theme/DesignTokens.kt` Typography 对象 | 共 54 档（#577 1a 新增 5 复合档、删除 6 无调用档）；字号只许 24/15/13sp；39 档带 lineHeight、15 档无；letterSpacing 全仓 0 处，中文不加非零字距、无设计证据不写装饰性 0.sp |
| SCAN-COPY-01 | 页面 `.copy(fontSize/fontWeight/fontFamily = ...)` | `ui/theme` 外全部 Kotlin，括号配平跨行扫描（token-audit.py 机器执行） | 固定 fontWeight 与 fontSize/fontFamily copy 判违规，须走复合档；只许状态条件字重白名单 B 类。只改 color/lineHeight 的 copy 不在本扫描内 |
| SCAN-BARE-01 | 裸 dp/sp/alpha 与第四字号档 | `scripts/token-audit.py` 现行口径 | 例外只认下方 EXC 编号；其余裸值判失败 |
| SCAN-COLOR-01 | 裸 `Color(...)` 构造、Compose 具名原始颜色、`colorScheme.*` 直引 | `ui/theme` 外全部 Kotlin（先抹注释与字符串） | 已接线机器拦截（Issue #578 片1，2026-12-26 用户改判 1.0 前四片）：Color(0x) 基线 0、FanMenu Color.Black 2 处已等值迁移 overlayBase；允许 Color.Unspecified 无色哨兵 2 处（计 color_unspecified）、android.graphics.Color 全大写平台常量 2 处（计 android_color_const）；colorScheme 全部角色（含 error）现已判违规，danger 片已迁移 7 处并启用全禁。描边借名同步拦截（#578 片2）：.border/BorderStroke/HorizontalDivider 内禁借 bottomBarBorder，通用描边走 outlineStrong/outlineSubtle，WenwenBottomBar 自身 bottomBarBorder 精确白名单。旧名回潮拦截（#614 片6）：accentCamel/accentPink/iconBackground/bottomBarAdd/accentSoftPressed 在 app/src 全部 Kotlin（含 ui/theme 与测试）禁出现，等值承接 accent/surfaceMuted/IllustrationColors.camel；accent 只作大面积填充与描边，Text 小字禁 accent 须 accentStrong，既有 4 处参考图口径小字（ItemSelector 锁字、TopNotice 动作、Reminder 说明、TryOnResult 链接）文件加首参精确白名单各放行一次；docs/DesignTokens.kt 与 ui/theme 镜像逐字一致机器校验。暗色判定禁颜色等值比较（须走 LocalWenwenDarkTheme，#578 片4）；固定亮暗直引 20 处登记例外见 docs/SEMANTIC-TOKEN-GAPS.md 收尾表。禁项/允许项与四片计划见该文件 |

计数口径更正（#576 实测）：母项 #575 记「.copy(font*) 34 处」是单行正则计数；
括号配平跨行扫描实测 66 处（单行 34 + 跨行 32），全部只覆盖 fontWeight，
fontSize/fontFamily 覆盖 0 处。白名单按 66 处逐处登记，不沿用 34 的漏计口径。

## .copy(fontWeight) 分类白名单（现行 9 处，Issue #577 1b 收口）

- A 重复固定字重 49 处与 C 逐处量测固定字重 8 处已于 #577 1b 全部迁移到
  复合档（body+Medium→bodyMedium、body/titleSmall+SemiBold→bodyStrong、
  caption/labelLarge+SemiBold→captionStrong、bodyLine+SemiBold→bodyLineStrong、
  captionDense+SemiBold→captionDenseStrong；带 color 输入框保留 copy(color)、
  链 scaledContent 改复合档后链缩放），不再保留白名单行。
- B 状态条件字重 9 处保留 copy 白名单，不另设档；编号沿用 #576 登记号。
- token-audit.py 已按 SCAN-COPY-01 机器拦截：先抹注释与字符串防误报，
  固定 fontWeight copy 与 fontSize/fontFamily copy 判违规；条件字重只认
  上表精确白名单（文件加基底档加覆盖参数全对），任意 if 不豁免，
  命中计 copy_conditional。

| 编号 | 文件:行（#577 1b 后） | 基底档 | 覆盖 | 分类 |
|---|---|---|---|---|
| WL-004 | `ui/components/SharedComponents.kt:198` | caption | `fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal` | B |
| WL-005 | `ui/components/WenwenBottomBar.kt:297` | label | `fontWeight = if (isVisualSelected) { FontWeight.Bold } else { FontWeight.Normal }` | B |
| WL-020 | `ui/flowimport/CaptureFlowScreen.kt:751` | body | `fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal` | B |
| WL-021 | `ui/flowimport/FlowImportCommon.kt:137` | labelLarge | `fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal` | B |
| WL-029 | `ui/flowimport/PendingConfirmScreen.kt:1796` | caption | `fontWeight = if (uncertain) FontWeight.SemiBold else FontWeight.Normal` | B |
| WL-032 | `ui/flowselector/FlowSelectorCommon.kt:133` | labelLarge | `fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal` | B |
| WL-046 | `ui/shuffle/ShuffleScreen.kt:1572` | labelLine | `fontWeight = if (slot == selectedSlot) { FontWeight.SemiBold } else { FontWeight.Normal }` | B |
| WL-054 | `ui/tagparams/TagParamsComponents.kt:1062` | body | `fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal` | B |
| WL-064 | `ui/wardrobe/WardrobeScreen.kt:1927` | captionCompact | `fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal` | B |

## 审计例外编号

| 编号 | 例外 | 基线计数 | 依据 |
|---|---|---|---|
| EXC-01 | 1.dp 发丝线（描边/分隔/虚线宽） | 48 | token-audit exempt hairline；docs/TOKEN-AUDIT.md |
| EXC-02 | 0.dp 零间距/零偏移 | 9 | token-audit exempt zero |
| EXC-03 | TodayArtwork 图示绘制 alpha | 8 | token-audit exempt artwork_alpha |
| EXC-04 | graphicsLayer alpha 公式（随手势进度计算） | 4 | token-audit exempt alpha_formula |
| EXC-05 | weight 布局比例、Preview 361x800 视口 | 不计 | docs/TOKEN-AUDIT.md 行为常量口径 |
| EXC-06 | delay 业务时序裸值（撤销/保存/停留/转场等待） | 10 | 业务时序非动效时长，动效走 WenwenTokens.Motion |
| EXC-07 | aspectRatio 内容几何（令牌或函数定高） | 6 | 图片比例是内容几何契约，逐页登记 |

例外只覆盖上表口径；新例外先登记编号与依据再入代码，不许先写裸值后补登记。
token-audit.py 已按 SCAN-COPY-01/SCAN-TYPE-01 接线机器拦截（#577 1b）：
固定字重 copy、fontSize/fontFamily copy、第四字号档与 letterSpacing 判违规；
EXC 例外计数仍按 TOKEN-AUDIT.md 口径。SCAN-COLOR-01 已于 #578 片1
接线（2026-12-26）：裸 Color 构造、具名原始颜色、colorScheme 直引
（含 error 全禁）判违规，例外计数 color_unspecified 2、
android_color_const 2；danger 片后 colorScheme 全禁。
