# #122a 字体三档证据补全（80% 基准 + 内容页 140% 基准 + 漏接清单）

基线 main 0052d0df。口径不变：内容字体滑杆 80–140%、5% 步进、默认 100%，只缩放内容文字、底栏不变；未改 DesignTokens 字号、未新增档位。

## 新增基准 10 张（166 → 176，四件套同改）

- 主题页 80%：theme-font-light-80 / theme-font-dark-80（与既有 100/140 同夹具）。
- 内容页 140%：today-font140、wardrobe-font140、match-font140、item-detail-font140 各亮暗（与各页 100% 内容态同一演示夹具，只改 contentFontScalePercent=140）。
- 四件套：catalog.json（expectedImageCount 176，新增 10 条 typography 登记）、baseline-manifest.json（脚本 --write 重算）、SCREENSHOT-BASELINE-FREEZE.md（176 与分组计数）、ci.yml（replay 计数 176，theme-font 专项校验扩到 80/100/140 六张）。
- 逐张差异：10 张均为新增文件，无既有基准像素变化；漏接修复在 100% 时 scaledContent 为恒等变换（scale==1f 原样返回，ContentFontScale.kt:32），既有 166 张不重录。截断/换行逐张目检结论见 PR 描述（录图后回填）。

## scaledContent 漏接分类清单（逐文件判定）

已接（内容文字）：OutfitComponents（搭配卡单品名/标签）、ItemDetailScreen（单品名/说明）、MatchScreen（部位名/AI 理由）、MyOutfitsScreen（搭配名/标签）、ShuffleScreen、TodayScreen（单品名）、TryOnScreen（说明）、WardrobeScreen（单品名/标签）、主题页预览文案。

本 PR 修复真漏接 2 处（内容文字此前未缩放）：
- WardrobeLongPressPreview：单品名 entry.name、详情 entry.detail。
- ItemSelectorScreen：单品名 item.name（图内与图下两处）、状态行 item.statusLine。

判定为界面文字、不接（fluxdo 口径，设置行/按钮/标题/表单不缩放）：底栏 WenwenBottomBar、一级/二级标题头、AddEntryDrawer 抽屉入口、SharedComponents 通用组件、SettingsScreen 与设置二级页行文案、录入/编辑/待确认表单（flowedit/flowimport/imports/tagparams）、UpdateDialog、TryOnConfigImportUi 配置文案、StyleScreen 风格页界面文案、LockDrawerScreen 抽屉文案。

## 未验证

- TalkBack 真机播报与系统 fontScale 叠加：#122b。
- 荣耀/一加真机 80/140% 渲染：未验，基准为 Roborazzi 361x800。
- #122 不关闭：字体族对齐等原计划其余阶段未完成，本片只补三档证据。
