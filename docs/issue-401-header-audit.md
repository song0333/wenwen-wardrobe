# Issue #401 Header 令牌审计台账

## 缺口登记与关闭（2026-12-21）

已确认缺口：令牌表没有 Header 档位（一级标题 24sp、二级标题 17sp 衬线、顶距 8dp、边距 16dp、一级总高 64dp、二级顶栏 52dp），各页手写 copy 字号与顶距边距，跨页不一致长期未被发现。令牌 PR（本 PR）新增 `Typography.headerPrimaryTitle` 24/30、`headerPrimarySubtitle` 11.5/15、`headerSecondaryTitle` 17/22、`headerSecondarySubtitle` 10.5/14 与 `WenwenTokens.Header` 几何对象（topInset 8、sideMargin 16、primaryContentHeight 56、secondaryTitleRowHeight 44、secondarySubtitleGap 14、backIconSize 22、backTouchSize 44、weatherIconSize 24、weatherCapsuleHeight 40、weatherTouchHeight 48）及颜色 `weatherCapsuleBackground` #FCE4E9 亮暗同值，缺口关闭。`titleLarge` 保持 28sp 不全局改值。

## 手写值复扫（main 6b752c7f，令牌 PR 落地时）

扫描口径：Header 相关文件手写 fontSize、顶距、水平边距、栏高。存量与去向：

| 位置 | 手写值 | 去向 |
|---|---|---|
| TodayScreen 顶距 6、边 16、行高 56、标题 titleLarge 28、副题 label 11/14、天气胶囊 48/40 | PR 二已迁一级共享 Header 与天气令牌 |
| WardrobeScreen 边 13、顶距 9、offset -3、标题 copy 20/24、副题 copy 11.5/15 | PR 二已迁一级共享 Header；搜索行与网格边 13 保留登记 |
| MatchScreen 顶距 3、边 16、行高 56、标题 titleLarge 28 | PR 二已迁一级共享 Header，补副题 |
| SettingsScreen 边 12、栏高 48、标题 17 居中、栏后距 27 | PR 二已迁一级共享 Header，补副题；卡片边 12 保留登记 |
| FlowImportCommon 标题 copy 19/24、副题 copy 10.5/14、返回图标 22 | PR 三（3a）已迁 WenwenSecondaryHeader |
| FlowSelectorCommon 同上 | PR 三（3a）已迁 WenwenSecondaryHeader |
| SettingsDetailCommon 顶距 26、标题 copy 19/24、副题 copy 10.5/14、副题后距 18 | PR 三（3a）已迁 WenwenSecondaryHeader，副题后距统一 14 |
| ShuffleHeader 标题 17 衬线、副题 11/14、返回 48/18 | PR 四（3b）已迁 WenwenSecondaryHeader |
| StyleHeader 标题 copy 20/24、栏高 52、返回 44/18 | PR 四（3b）已迁 WenwenSecondaryHeader |
| TryOnHeader 标题 17 衬线、栏高 52、返回 44/18 | PR 四（3b）已迁 WenwenSecondaryHeader |
| ImportScreen 顶距 26、边 10、栏高 36、标题 copy 20/26、副题 13/16 | PR 四（3b）已迁 WenwenSecondaryHeader |
| MyOutfits 标题 copy 28、边 pageMargin 20 | 保留：收藏/喜欢分段页特例，登记理由 |
| ItemDetail 商品名 copy 26/32 | 保留：内容标题非导航顶栏；导航栏 PR 四（3b）已迁 WenwenSecondaryHeader |
| WenwenTitleBar titleLarge 28、返回圆钮 48 | 无生产调用，PR 三（3a）已删除，展示页换 WenwenSecondaryHeader |

每片合入后在本台账更新对应行状态；全部迁完后 Header 相关手写值清零，白名单只剩上表保留项并写明理由。

闭合：私有顶栏全部迁入，Header 手写值清零；白名单保留 MyOutfits 分段页特例、单品详情 26sp 商品名内容标题、抽屉/Sheet 标题，均带理由。
