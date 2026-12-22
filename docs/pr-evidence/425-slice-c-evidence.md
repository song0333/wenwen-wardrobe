# 片 C 证据（Issue #425 第三步，361x800 亮暗双份）

口径：左改前（已合入基准 main aa27d96f）右改后（本 PR），同数据 361x800 单图并排，
对比图文件 734x828（361+361+12 间隔，800+28 标题行）。逐张像素差异清单在 PR 描述，
44 张变化全属今日/洗牌/衣橱/详情/风格/脚手架亮暗成对，其余 122 张逐字节不变。

数值清单（映射 docs/pr-evidence/token-audit/measure/mapping-14-20261222.md 片 C 25 处）：
圆角 14→16dp Radius.cardSmall 2 处、14→12dp Radius.smallSurface 2 处；
间距 14→16dp Spacing.contentGap 7 处、14→12dp Spacing.cardGap 7 处；
图标 14→16dp Size.iconSmall 1 处；lineHeight=14 同值取 Typography.labelLine 6 处。
差值圆角/间距/图标 ±2dp，行高 0，触摸目标未改。

亮暗对比图：today-content、wardrobe-content、item-detail、shuffle-content、
style-content 五页亮暗各一张，同目录 425-slice-c-*-compare.png。
