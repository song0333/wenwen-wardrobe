# 搭配量测表（暗色，Issue #329/#425 第二步）

量测对象：361x800 基准 match-content-dark.png（catalog 登记，基线 main `13a5234a`，基准总数 166）。方法口径：截图基准加元素坐标脚本，容差 1dp；本步未跑坐标脚本，渲染实测值一律未量测、判定未判定，不写通过。代码侧期望值引 DESIGN-TOKENS 令牌与 mapping-14 编号。

| 元素 | 令牌期望值 | 实测值 | 差值 | 判定 |
|---|---|---|---|---|
| 页面边距 | Spacing.pageMargin 20dp（页眉边距 Header.sideMargin 16dp） | 未量测 | — | 未判定 |
| 卡片圆角 | Radius.cardLarge 24 / cardSmall 16 / cardMedium 14（待收敛）/ searchField 12 | 未量测 | — | 未判定 |
| 间距 | Spacing.cardGap 12 / sectionGap 24，14dp 间隔待收敛 12/16 | 未量测 | — | 未判定 |
| 标题/正文字号 | headerPrimaryTitle 24 / titleSmall 17 / body 15 / bodySmall 14（待收敛）/ caption 13 / label 11（行高 14 定版） | 未量测 | — | 未判定 |
| 图标尺寸 | tabIconSize 24 / 底栏 22 / 小图标 14 待收敛 16 | 未量测 | — | 未判定 |
| 触摸区 | Spacing.minTouchTarget 44dp 下限 | 未量测 | — | 未判定 |
| 底栏尺寸 | BottomBar 栏高 64、底距 12、总占用 76、图标 22 | 未量测 | — | 未判定 |
| 暗色专项 | 暖近黑底、照片不压暗、奶油按钮对比、无紫灰泄漏 | 未量测 | — | 未判定 |

## 本页 14 档代码侧引用（14 处，目标见 mapping-14-20261222.md）

| 文件:行号 | 语义 | 类别 | 目标值 |
|---|---|---|---|
| ItemSelectorScreen.kt:369 | 间距-内边距 | 收敛改值 | 16dp（Spacing 内容间隔档，见命名登记） |
| ItemSelectorScreen.kt:439 | 圆角 | 收敛改值 | 12dp（Radius 小档，见命名登记） |
| ItemSelectorScreen.kt:443 | 圆角 | 收敛改值 | 12dp（Radius 小档，见命名登记） |
| LockDrawerScreen.kt:299 | 圆角 | 收敛改值 | 16dp Radius.cardSmall |
| LockDrawerScreen.kt:405 | 间距-纵向间隔 | 收敛改值 | 16dp（Spacing 内容间隔档，见命名登记） |
| LockDrawerScreen.kt:504 | 行高 | 同值取档 | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy |
| MatchScreen.kt:241 | 字号 | 收敛改值 | 13sp Typography.caption（Normal） |
| MatchScreen.kt:509 | 间距-内边距 | 收敛改值 | 16dp（Spacing 内容间隔档，见命名登记） |
| MatchScreen.kt:516 | 字号 | 收敛改值 | 15sp Typography.body copy SemiBold |
| MatchScreen.kt:591 | 字号 | 收敛改值 | 13sp Typography.caption（Normal） |
| MatchScreen.kt:688 | 字号 | 收敛改值 | 15sp Typography.body copy SemiBold |
| MatchScreen.kt:783 | 字号 | 收敛改值 | 15sp Typography.body copy SemiBold |
| MatchScreen.kt:831 | 圆角 | 收敛改值 | 16dp Radius.cardSmall |
| MatchScreen.kt:1036 | 字号 | 收敛改值 | 15sp Typography.body copy SemiBold |

未验证：渲染坐标实测、历史超差复核、触摸热区、亮暗对比均未量测；第三步逐片 diff 与走查时闭合。
