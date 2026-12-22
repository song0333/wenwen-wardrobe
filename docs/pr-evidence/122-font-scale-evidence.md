# #122 字体对齐收口证据（122a 三档基准 + 122b TalkBack/叠加）

基线 main f2434275。口径不变：内容字体滑杆 80–140%、5% 步进、默认 100%，只缩放内容文字、底栏不变；未改 DesignTokens 字号、未新增档位。原字体族对齐计划已由 2026-12-20/21 裁决取代（照搬 fluxdo 滑杆口径），本 PR 补齐残项后关闭 #122。

## 122a 新增基准 10 张（174 → 184，四件套同改）

- 主题页 80%：theme-font-light-80 / theme-font-dark-80（与既有 100/140 同夹具）。
- 内容页 140%：today-font140、wardrobe-font140、match-font140、item-detail-font140 各亮暗（与各页 100% 内容态同一演示夹具，只改 contentFontScalePercent=140）。
- 四件套：catalog.json（expectedImageCount 184，新增 10 条 typography 登记）、baseline-manifest.json（脚本 --write 重算）、SCREENSHOT-BASELINE-FREEZE.md（184 与分组计数）、ci.yml（replay 计数 184，theme-font 专项校验扩到 80/100/140 六张）。
- 逐张差异：10 张均为新增文件，无既有基准像素变化；漏接修复在 100% 时 scaledContent 为恒等变换（scale==1f 原样返回，ContentFontScale.kt），既有 174 张不重录。截断/换行逐张目检：80% 预览缩小不塌陷；今日 140% 单品名 2 处省略号、底栏不变；衣橱 140% 单品名完整、标签行省略号、网格行增高可滚动；搭配 140% 部位单品名完整、副文案省略号；详情 140% 标题与字段值完整不截断。亮暗同结论。
- 录图走正式入口 record-screenshots.yml（main 触发、artifact 回传），run https://github.com/song0333/wenwen-wardrobe/actions/runs/51165371196（target c98391ca，expected=184 recorded=184 changed=10，10 张全为 added，既有 174 张逐字节不变）。

## scaledContent 漏接分类清单（逐文件判定）

已接（内容文字）：OutfitComponents（搭配卡单品名/标签）、ItemDetailScreen（单品名/说明）、MatchScreen（部位名/AI 理由）、MyOutfitsScreen（搭配名/标签）、ShuffleScreen、TodayScreen（单品名）、TryOnScreen/TryOnStatusZone（说明）、WardrobeScreen（单品名/标签）、主题页预览文案。

本 PR 修复真漏接 2 处（内容文字此前未缩放）：
- WardrobeLongPressPreview：单品名 entry.name、详情 entry.detail。
- ItemSelectorScreen：单品名 item.name（图内与图下两处）、状态行 item.statusLine。

判定为界面文字、不接（fluxdo 口径，设置行/按钮/标题/表单不缩放）：底栏 WenwenBottomBar、一级/二级标题头、AddEntryDrawer 抽屉入口、SharedComponents 通用组件、SettingsScreen 与设置二级页行文案、录入/编辑/待确认表单（flowedit/flowimport/imports/tagparams）、UpdateDialog、TryOnConfigImportUi 配置文案、StyleScreen 风格页界面文案、LockDrawerScreen 抽屉文案。

## 122b TalkBack 语义去重与系统 fontScale 叠加

- 滑杆视觉标签「内容字体大小」、当前百分比、80/100/140 刻度文案退出语义树（clearAndSetSemantics），名称、当前值、量程只由滑杆 contentDescription/stateDescription/ProgressBarRangeInfo 播报一次，不再连读重复。
- 语义测试：sliderSemanticsAnnounceOnceWithoutVisualDuplicates 断言 stateDescription、量程 80–140 与五处视觉文案节点不存在；既有滑杆交互测试改以 stateDescription 断言当前值。
- 系统 fontScale 叠加口径：不设应用内上限、不钳制系统倍率（无障碍优先），内容有效倍率为系统倍率乘应用倍率；测试 systemFontScaleStacksWithApp140WithoutLosingSlider 以系统 1.3 叠加应用 140%（有效 1.82）断言滑杆与预览仍可达。界面小字随系统倍率放大属系统口径，不在本项钳制。

## 未验证（手动清单 #467）

- TalkBack 真机播报顺序与调档播报、荣耀/一加 80/140% 与系统大字体叠加真机渲染：未验，追加集中验证清单 #467，不冒充双机通过。
- 基准为 Roborazzi 361x800，字体族真机差异不在现行口径内。
