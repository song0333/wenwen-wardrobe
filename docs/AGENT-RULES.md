# 智能体令牌规则（机器可读索引，Issue #576）

本文件只写扫描格式、白名单与例外编号，供审计脚本与智能体读取。
它不是第二份权威规则，也不保存令牌数值：

- 规则正文真源：仓库根 `AGENTS.md`（界面硬约束、令牌与流程规则）。
- 令牌数值真源：`app/src/main/java/com/wenwen/wardrobe/ui/theme/DesignTokens.kt`；
  54 档字阶映射表（字号/字重/字体/行高/适用页面）在 `docs/DESIGN-TOKENS.md` 字号节。
- 例外叙述真源：`docs/TOKEN-AUDIT.md`；本文件只给例外编号与扫描口径。
- 本文件与真源冲突时以真源为准，并在同一 PR 修正本文件。
- 下列计数与行号锚定基线 `origin/main` af7aba05（2026-12-25 实测）；
  行号会随代码漂移，机器匹配以「文件 + 基底档 + 覆盖参数 + 分类」为准，行号只作定位参考。

## 扫描格式

| 编号 | 扫描对象 | 范围 | 判定 |
|---|---|---|---|
| SCAN-TYPE-01 | `WenwenTokens.Typography` 语义字阶 | `ui/theme/DesignTokens.kt` Typography 对象 | 共 54 档（#577 1a 新增 5 复合档、删除 6 无调用档）；字号只许 24/15/13sp；39 档带 lineHeight、15 档无；letterSpacing 全仓 0 处，中文不加非零字距、无设计证据不写装饰性 0.sp |
| SCAN-COPY-01 | 页面 `.copy(fontSize/fontWeight/fontFamily = ...)` | `ui/theme` 外全部 Kotlin，括号配平跨行扫描 | 每处必须命中下方白名单编号；新增未登记处判违规。只改 color/lineHeight 的 copy 不在本扫描内 |
| SCAN-BARE-01 | 裸 dp/sp/alpha 与第四字号档 | `scripts/token-audit.py` 现行口径 | 例外只认下方 EXC 编号；其余裸值判失败 |
| SCAN-COLOR-01 | 裸 `Color(0x...)` | `ui/theme` 外全部 Kotlin | 基线 0 处；新增判违规，颜色只引用语义令牌 |

计数口径更正（#576 实测）：母项 #575 记「.copy(font*) 34 处」是单行正则计数；
括号配平跨行扫描实测 66 处（单行 34 + 跨行 32），全部只覆盖 fontWeight，
fontSize/fontFamily 覆盖 0 处。白名单按 66 处逐处登记，不沿用 34 的漏计口径。

## .copy(fontWeight) 分类白名单（66 处）

- A 重复固定字重：固定 SemiBold/Medium 重复出现，#577 1b 迁移到复合档
  （body+Medium→bodyMedium、body/titleSmall+SemiBold→bodyStrong、
  caption/labelLarge+SemiBold→captionStrong、bodyLine+SemiBold→bodyLineStrong、
  captionDense+SemiBold→captionDenseStrong；复合档 1a 已定义且与基底 copy
  逐字段相等，TokenTest 机器断言）；迁移前保留，新增同类先查复合档。
  C 类固定字重同口径迁移（带 color 输入框保留 copy(color)、链
  scaledContent 改复合档后链缩放，缩放只乘字号与已写行高、零差异）。
- B 状态条件字重：选中/不确定/槽位等状态驱动，保留 copy 白名单，不另设档。
- C 逐处量测：带 color 的输入框 textStyle 或链 scaledContent，#577 逐处量测后再定迁移或保留。

分布：A 49 处、B 9 处、C 8 处。

| 编号 | 文件:行（基线） | 基底档 | 覆盖 | 分类 |
|---|---|---|---|---|
| WL-001 | `ui/components/AddEntryDrawer.kt:141` | titleSmall | `fontWeight = FontWeight.SemiBold` | A |
| WL-002 | `ui/components/AddEntryDrawer.kt:200` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-003 | `ui/components/SharedComponents.kt:95` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-004 | `ui/components/SharedComponents.kt:198` | caption | `fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal` | B |
| WL-005 | `ui/components/WenwenBottomBar.kt:297` | label | `fontWeight = if (isSelected) { FontWeight.Bold } else { FontWeight.Normal }` | B |
| WL-006 | `ui/detail/ItemDetailScreen.kt:682` | captionDense | `fontWeight = FontWeight.SemiBold` | A |
| WL-007 | `ui/detail/ItemDetailScreen.kt:834` | bodyLine | `fontWeight = FontWeight.SemiBold`（链 scaledContent 内容缩放） | C |
| WL-008 | `ui/detail/ItemDetailScreen.kt:915` | bodyLine | `fontWeight = FontWeight.SemiBold` | A |
| WL-009 | `ui/flowedit/EditItemScreen.kt:469` | body | `fontWeight = FontWeight.SemiBold, color = colors.textPrimary`（带 color 的输入框 textStyle） | C |
| WL-010 | `ui/flowedit/EditItemScreen.kt:509` | body | `fontWeight = FontWeight.Medium` | A |
| WL-011 | `ui/flowedit/EditItemScreen.kt:572` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-012 | `ui/flowedit/EditItemScreen.kt:603` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-013 | `ui/flowedit/EditItemScreen.kt:704` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-014 | `ui/flowedit/FinalizeScreen.kt:368` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-015 | `ui/flowedit/FinalizeScreen.kt:417` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-016 | `ui/flowedit/FinalizeScreen.kt:487` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-017 | `ui/flowedit/FlowEditCommon.kt:127` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-018 | `ui/flowimport/CaptureFlowScreen.kt:586` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-019 | `ui/flowimport/CaptureFlowScreen.kt:647` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-020 | `ui/flowimport/CaptureFlowScreen.kt:754` | body | `fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal` | B |
| WL-021 | `ui/flowimport/FlowImportCommon.kt:137` | labelLarge | `fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal` | B |
| WL-022 | `ui/flowimport/PendingConfirmScreen.kt:1213` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-023 | `ui/flowimport/PendingConfirmScreen.kt:1315` | body | `fontWeight = FontWeight.Medium` | A |
| WL-024 | `ui/flowimport/PendingConfirmScreen.kt:1583` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-025 | `ui/flowimport/PendingConfirmScreen.kt:1646` | body | `fontWeight = FontWeight.Medium` | A |
| WL-026 | `ui/flowimport/PendingConfirmScreen.kt:1694` | body | `fontWeight = FontWeight.Medium, color = colors.textPrimary`（带 color 的输入框 textStyle） | C |
| WL-027 | `ui/flowimport/PendingConfirmScreen.kt:1785` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-028 | `ui/flowimport/PendingConfirmScreen.kt:1793` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-029 | `ui/flowimport/PendingConfirmScreen.kt:1803` | caption | `fontWeight = if (uncertain) FontWeight.SemiBold else FontWeight.Normal` | B |
| WL-030 | `ui/flowimport/PendingConfirmScreen.kt:1834` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-031 | `ui/flowimport/PhotoCropRotateEditor.kt:120` | titleSmall | `fontWeight = FontWeight.SemiBold` | A |
| WL-032 | `ui/flowselector/FlowSelectorCommon.kt:133` | labelLarge | `fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal` | B |
| WL-033 | `ui/flowselector/ItemSelectorScreen.kt:529` | caption | `fontWeight = FontWeight.SemiBold`（链 scaledContent 内容缩放） | C |
| WL-034 | `ui/imports/ImportScreen.kt:736` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-035 | `ui/imports/ImportScreen.kt:891` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-036 | `ui/match/FanMenu.kt:902` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-037 | `ui/match/MatchScreen.kt:737` | body | `fontWeight = FontWeight.SemiBold`（链 scaledContent 内容缩放） | C |
| WL-038 | `ui/match/MatchScreen.kt:1159` | body | `fontWeight = FontWeight.SemiBold`（链 scaledContent 内容缩放） | C |
| WL-039 | `ui/match/MatchScreen.kt:1471` | body | `fontWeight = FontWeight.SemiBold`（链 scaledContent 内容缩放） | C |
| WL-040 | `ui/match/MatchScreen.kt:1636` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-041 | `ui/museimport/MuseImportComponents.kt:130` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-042 | `ui/settingsdetail/BackupThemeNotificationPrivacyScreens.kt:404` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-043 | `ui/settingsdetail/ReminderUpdateAboutScreens.kt:157` | titleSmall | `fontWeight = FontWeight.SemiBold` | A |
| WL-044 | `ui/settingsdetail/SettingsDetailCommon.kt:154` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-045 | `ui/shuffle/ShuffleScreen.kt:904` | labelLarge | `fontWeight = FontWeight.SemiBold` | A |
| WL-046 | `ui/shuffle/ShuffleScreen.kt:1574` | labelLine | `fontWeight = if (slot == selectedSlot) { FontWeight.SemiBold } else { FontWeight.Normal }`（链 scaledContent 内容缩放） | B |
| WL-047 | `ui/tagparams/TagParamsComponents.kt:650` | body | `fontWeight = FontWeight.Medium` | A |
| WL-048 | `ui/tagparams/TagParamsComponents.kt:689` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-049 | `ui/tagparams/TagParamsComponents.kt:741` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-050 | `ui/tagparams/TagParamsComponents.kt:775` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-051 | `ui/tagparams/TagParamsComponents.kt:971` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-052 | `ui/tagparams/TagParamsComponents.kt:995` | titleSmall | `fontWeight = FontWeight.SemiBold` | A |
| WL-053 | `ui/tagparams/TagParamsComponents.kt:1011` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-054 | `ui/tagparams/TagParamsComponents.kt:1068` | body | `fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal` | B |
| WL-055 | `ui/tagparams/TagParamsComponents.kt:1199` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-056 | `ui/tryon/TryOnConfigImportUi.kt:292` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-057 | `ui/tryon/TryOnResultFullscreen.kt:310` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-058 | `ui/tryon/TryOnResultFullscreen.kt:320` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-059 | `ui/tryon/TryOnResultFullscreen.kt:501` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-060 | `ui/tryon/TryOnResultFullscreen.kt:581` | body | `fontWeight = FontWeight.SemiBold`（链 scaledContent 内容缩放） | C |
| WL-061 | `ui/update/UpdateDialog.kt:111` | titleSmall | `fontWeight = FontWeight.SemiBold` | A |
| WL-062 | `ui/wardrobe/WardrobeScreen.kt:1671` | titleSmall | `fontWeight = FontWeight.SemiBold` | A |
| WL-063 | `ui/wardrobe/WardrobeScreen.kt:1835` | caption | `fontWeight = FontWeight.SemiBold` | A |
| WL-064 | `ui/wardrobe/WardrobeScreen.kt:1931` | captionCompact | `fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal` | B |
| WL-065 | `ui/wardrobe/WardrobeScreen.kt:2355` | body | `fontWeight = FontWeight.SemiBold` | A |
| WL-066 | `ui/wardrobe/WardrobeScreen.kt:2395` | caption | `fontWeight = FontWeight.SemiBold` | A |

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
本文件当前是格式与清单真源，token-audit.py 尚未读取本文件（#577/#578 接线时按 SCAN/EXC 编号对齐）；
在此之前不得声称白名单已机器拦截。
