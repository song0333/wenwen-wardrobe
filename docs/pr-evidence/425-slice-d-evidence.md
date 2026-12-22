# 片 D 证据（Issue #425 第三步，361x800 亮暗双份）

分类：修改已合入页面，对已合入基准 main `5aec4600` 左改前右改后；最终 head 与 CI run 以 PR 描述/合入记录锚定。
对比图 734x828（361+361+12，800+28 标题），单图 361x800。10 张基准变化逐张清单在 PR 描述，
含 theme-font 140% 亮暗（无截断溢出），其余 156 张逐字节不变。设计值=用户裁决映射目标，±2dp/±1sp 为预期改值，实现与新设计差 0。

## 逐处数值清单（15 处，脚本按映射生成）

| 编号 | 页面/组件 | 文件:行 | 改前 | 改后 | 设计值 | 差值 | 结论 |
|---|---|---|---|---|---|---|---|
| S2-083 | 设置-二级/ContentFontScaleCard | BackupThemeNotificationPrivacyScreens.kt:374 | 14dp | 16dp Radius.cardSmall | 16dp Radius.cardSmall | 预期改值 | 与映射一致 |
| S2-084 | 设置-二级/ContentFontScaleCard | BackupThemeNotificationPrivacyScreens.kt:375 | 14dp | 16dp Radius.cardSmall | 16dp Radius.cardSmall | 预期改值 | 与映射一致 |
| S2-085 | 设置-二级/StepButton | ReminderUpdateAboutScreens.kt:173 | 14dp | 12dp（Radius 小档，见命名登记） | 12dp（Radius 小档，见命名登记） | 预期改值 | 与映射一致 |
| S2-086 | 设置-二级/UpdateSourceDialog | ReminderUpdateAboutScreens.kt:446 | 14dp | 16dp Radius.cardSmall | 16dp Radius.cardSmall | 预期改值 | 与映射一致 |
| S2-088 | 设置-二级/toggle | ReminderUpdateAboutScreens.kt:576 | 14dp | 16dp Radius.cardSmall | 16dp Radius.cardSmall | 预期改值 | 与映射一致 |
| S2-090 | 设置-共享/SettingsCardRow | SettingsDetailCommon.kt:205 | 14dp | 16dp Radius.cardSmall | 16dp Radius.cardSmall | 预期改值 | 与映射一致 |
| S2-091 | 设置-共享/SettingsCardRow | SettingsDetailCommon.kt:207 | 14dp | 16dp Radius.cardSmall | 16dp Radius.cardSmall | 预期改值 | 与映射一致 |
| S2-105 | 设置-试穿配置/TryOnQueueConfigCard | TryOnConfigImportUi.kt:91 | 14dp | 12dp Spacing.cardGap | 12dp Spacing.cardGap | 预期改值 | 与映射一致 |
| S2-106 | 设置-试穿配置/TryOnQueueConfigCard | TryOnConfigImportUi.kt:125 | 14dp | 12dp Spacing.cardGap | 12dp Spacing.cardGap | 预期改值 | 与映射一致 |
| S2-107 | 设置-试穿配置/TryOnQueueConfigCard | TryOnConfigImportUi.kt:132 | 14dp | 12dp Spacing.cardGap | 12dp Spacing.cardGap | 预期改值 | 与映射一致 |
| S2-087 | 设置-二级/UpdateSourceDialog | ReminderUpdateAboutScreens.kt:447 | 14dp | 16dp（Spacing 内容间隔档，见命名登记） | 16dp（Spacing 内容间隔档，见命名登记） | 预期改值 | 与映射一致 |
| S2-089 | 设置-二级/toggle | ReminderUpdateAboutScreens.kt:578 | 14dp | 16dp（Spacing 内容间隔档，见命名登记） | 16dp（Spacing 内容间隔档，见命名登记） | 预期改值 | 与映射一致 |
| S2-093 | 设置-共享/SettingsSmallButton | SettingsDetailCommon.kt:329 | 14dp | 12dp Spacing.cardGap | 12dp Spacing.cardGap | 预期改值 | 与映射一致 |
| S2-108 | 设置-试穿配置/HealthSteps | TryOnConfigImportUi.kt:299 | fontSize=14.sp | 15sp Typography.body copy SemiBold | 15sp Typography.body copy SemiBold | 预期改值 | 与映射一致 |
| S2-092 | 设置-共享/SettingsCardRow | SettingsDetailCommon.kt:240 | lineHeight=14.sp | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 14sp 定版行高入新增语义档 Typography.labelLine（11/14），删裸 copy | 0 | 与映射一致 |

对比图：privacy-semi-auto 亮暗、theme-font 140% 亮暗，同目录 425-slice-d-*-compare.png。
