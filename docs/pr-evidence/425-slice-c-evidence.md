# 片 C 证据（Issue #425 第三步，361x800 亮暗双份）

证据锚点：改前基准 main `aa27d96f`；改后 head 与 CI run 以 PR 描述/合入记录评论锚定最终 head（本文件增补提交本身会改变 head，故不在文件内写死）。
口径：左改前右改后同数据 361x800 单图并排，对比图 734x828（361+361+12，800+28 标题）。
44 张基准变化逐张像素清单在 PR 描述，全属本片页面亮暗成对，其余 122 张逐字节不变。

## 逐处数值清单（25 处，脚本按映射表生成，设计值=映射锁定目标，量测值=代码令牌值）

| 编号 | 页面/组件 | 文件:行 | 改前量测值 | 改后量测值 | 设计值 | 差值 | 结论 |
|---|---|---|---|---|---|---|---|
| S2-001 | 详情/ItemDetailScreen | ItemDetailScreen.kt:345 | 14dp | 16dp Radius.cardSmall | 16dp Radius.cardSmall | ±2dp | 与映射一致 |
| S2-004 | 详情/ItemDetailScreen | ItemDetailScreen.kt:440 | 14dp | 16dp Radius.cardSmall | 16dp Radius.cardSmall | ±2dp | 与映射一致 |
| S2-008 | 详情/goTo | ItemDetailScreen.kt:1130 | 14dp | 12dp（Radius 小档，见命名登记） | 12dp（Radius 小档，见命名登记） | ±2dp | 与映射一致 |
| S2-009 | 详情/goTo | ItemDetailScreen.kt:1139 | 14dp | 12dp（Radius 小档，见命名登记） | 12dp（Radius 小档，见命名登记） | ±2dp | 与映射一致 |
| S2-002 | 详情/ItemDetailScreen | ItemDetailScreen.kt:380 | 14dp | 16dp（Spacing 内容间隔档，见命名登记） | 16dp（Spacing 内容间隔档，见命名登记） | ±2dp | 与映射一致 |
| S2-003 | 详情/ItemDetailScreen | ItemDetailScreen.kt:435 | 14dp | 16dp（Spacing 内容间隔档，见命名登记） | 16dp（Spacing 内容间隔档，见命名登记） | ±2dp | 与映射一致 |
| S2-005 | 详情/ItemDetailScreen | ItemDetailScreen.kt:504 | 14dp | 16dp（Spacing 内容间隔档，见命名登记） | 16dp（Spacing 内容间隔档，见命名登记） | ±2dp | 与映射一致 |
| S2-099 | 风格/sectionSpacer | StyleScreen.kt:132 | 14dp | 16dp（Spacing 内容间隔档，见命名登记） | 16dp（Spacing 内容间隔档，见命名登记） | ±2dp | 与映射一致 |
| S2-119 | 衣橱/clearAppliedFilters | WardrobeScreen.kt:500 | 14dp | 16dp（Spacing 内容间隔档，见命名登记） | 16dp（Spacing 内容间隔档，见命名登记） | ±2dp | 与映射一致 |
| S2-123 | 衣橱/WardrobeSkeletonCell | WardrobeScreen.kt:1679 | 14dp | 12dp Spacing.cardGap | 12dp Spacing.cardGap | ±2dp | 与映射一致 |
| S2-006 | 详情/ItemDetailScreen | ItemDetailScreen.kt:540 | 14dp | 12dp Spacing.cardGap | 12dp Spacing.cardGap | ±2dp | 与映射一致 |
| S2-007 | 详情/ItemDetailScreen | ItemDetailScreen.kt:574 | 14dp | 12dp Spacing.cardGap | 12dp Spacing.cardGap | ±2dp | 与映射一致 |
| S2-103 | 今日/requestFly | TodayScreen.kt:1188 | 14dp | 12dp Spacing.cardGap | 12dp Spacing.cardGap | ±2dp | 与映射一致 |
| S2-104 | 今日/requestFly | TodayScreen.kt:1198 | 14dp | 12dp Spacing.cardGap | 12dp Spacing.cardGap | ±2dp | 与映射一致 |
| S2-121 | 衣橱/WardrobeChip | WardrobeScreen.kt:1493 | 14dp | 12dp Spacing.cardGap | 12dp Spacing.cardGap | ±2dp | 与映射一致 |
| S2-124 | 衣橱/WardrobePendingBanner | WardrobeScreen.kt:1809 | 14dp | 16dp（Spacing 内容间隔档，见命名登记） | 16dp（Spacing 内容间隔档，见命名登记） | ±2dp | 与映射一致 |
| S2-094 | 今日-洗牌/advance | ShuffleScreen.kt:345 | 14dp | 16dp（Spacing 内容间隔档，见命名登记） | 16dp（Spacing 内容间隔档，见命名登记） | ±2dp | 与映射一致 |
| S2-120 | 衣橱/clearAppliedFilters | WardrobeScreen.kt:556 | 14dp | 12dp Spacing.cardGap | 12dp Spacing.cardGap | ±2dp | 与映射一致 |
| S2-102 | 今日/persistSavedState | TodayScreen.kt:611 | 14dp | 16dp（图标小档） | 16dp（图标小档） | ±2dp | 与映射一致 |
| S2-095 | 今日-洗牌/advance | ShuffleScreen.kt:586 | lineHeight=14.sp | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 0（同值取档） | 与映射一致 |
| S2-096 | 今日-洗牌/ShuffleHeroPhoto | ShuffleScreen.kt:736 | lineHeight=14.sp | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 0（同值取档） | 与映射一致 |
| S2-097 | 今日-洗牌/ShuffleItemStrip | ShuffleScreen.kt:1043 | lineHeight=14.sp | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 0（同值取档） | 与映射一致 |
| S2-098 | 今日-洗牌/ShuffleActionButton | ShuffleScreen.kt:1131 | lineHeight=14.sp | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 0（同值取档） | 与映射一致 |
| S2-101 | 今日/TodayHeader | TodayScreen.kt:326 | lineHeight=14.sp | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 0（同值取档） | 与映射一致 |
| S2-122 | 衣橱/WardrobeItemCell | WardrobeScreen.kt:1598 | lineHeight=14.sp | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 0（同值取档） | 与映射一致 |

亮暗对比图：today-content、wardrobe-content、item-detail、shuffle-content、style-content 五页亮暗共 10 张，同目录 425-slice-c-*-compare.png。触摸目标未改。
