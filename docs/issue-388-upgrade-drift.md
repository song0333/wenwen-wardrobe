# Issue #388 截图漂移判读表（正式收口，冻结线重算）

口径：冻结 F=d6fac60e246ee31bc38d6f83fd3fed7b7ffadbc7（#387 合入，154 张，core-gate 64），升级候选 U 基于 F 变基。tona 双遍独立复录（recordRoborazziDebug，ScreenshotTest+AsyncPhotoScreenshotTest，361x800，en-US/UTC，JDK17，Gradle 9.3.1，Roborazzi 1.76.0）：pass1 与 F 差 17 张，pass2 与 F 差 16 张，两遍互差 1 张（selector-real-light 确定性抖动，见下）。稳定漂移 16 张全部逐张裁决接受并刷新基准；其余 138 张与 F 逐字节一致。差异率只分流，不作接受依据。裁决人：codex 经 AxonHub 复用 PR #395 独立会话（...99d2）讨论裁决，Marley 出取样证据执行。

旧草稿口径（spike 23/152）已作废：scaffold-light、manual-empty-form-light、wardrobe-error-light、favorites-empty-light、selector-empty-light、settings-light、shuffle-finished-light 在 F 冻结纠正过期图后不再漂移，async-photo-states 亮暗已补基准且不漂移。

## 一类：大面积 6 张（逐张裁决，接受新基准，不改令牌）

共同根因（取样实证，非疑似）：旧基准弹窗遮罩区像素全为透明黑 (0,0,0,82)，即 captureDialog 截弹窗窗口时未合成底层页面与窗口 dim，alpha 0x52 原样入图，是透明假象，不是设计视觉。新栈（Roborazzi 1.76.0 / Compose BOM 2026.12）合成真实弹窗外观：亮色角点 (69,69,69)，与白底 255 × 窗口 dim 0.4 ×（1-遮罩令牌 imageBadgeBackground 黑 32%）≈69.4 相符；暗色角点 (4,4,3)，与页底 #100E0C 同式 ≈(4.4,3.8,3.3) 相符。令牌定义 DesignTokens.kt imageBadgeBackground=0x52000000（亮暗同值），弹窗使用见 UpdateDialog.kt 与 PendingConfirmScreen.kt。改令牌去保留透明假象不成立，codex 裁决接受新基准。卡片区内容不变（update-dialog 除遮罩区仅约 184px 卡片边缘 alpha 合成）。

| 图片 | 差异像素 | 差异率 | 旧角点 (0,0) | 新角点 (0,0) | 裁决 | 刷新 |
|---|---:|---:|---|---|---|---|
| flow-import-pending-batch-season-dark | 159785 | 55.33% | (0,0,0,82) | (4,4,3,255) | 接受新基准 | 已刷新 |
| flow-import-pending-batch-season-light | 159785 | 55.33% | (0,0,0,82) | (69,69,69,255) | 接受新基准 | 已刷新 |
| import-muse-summary-dark | 171341 | 59.33% | (0,0,0,82) | (4,4,3,255) | 接受新基准 | 已刷新 |
| import-muse-summary-light | 171341 | 59.33% | (0,0,0,82) | (69,69,69,255) | 接受新基准 | 已刷新 |
| update-dialog-dark | 136287 | 47.19% | (0,0,0,82) | (4,4,3,255) | 接受新基准 | 已刷新 |
| update-dialog-light | 136287 | 47.19% | (0,0,0,82) | (69,69,69,255) | 接受新基准 | 已刷新 |

同因证据图 6 张（captureDialog 写入 docs/pr-evidence，不在 154 张 catalog 内）：default-alert-dialog、detail-delete-confirm、privacy-export-dialog 亮暗，同 PR 刷新，否则 Screenshot replay tracked 副作用检查失败。

## 二类：中等 0 张

spike 阶段 manual-empty-form-light（2.71%）、wardrobe-error-light（2.30%）经 F 冻结纠正后与新栈逐字节一致，不再列入。

## 三类：微差 10 张（双遍一致，接受刷新）

差异只落在小图标/文字抗锯齿区，无文字换行、裁切、位置或对比度变化。theme-font-100 亮暗专项核过：差异 bbox x123-145、y364-407 为小图标区，字体回退/字号/字重/换行无变化，140 档未漂移。

| 图片 | 差异像素 | 差异率 | 裁决 | 刷新 |
|---|---:|---:|---|---|
| flow-import-capture-dark | 72 | 0.02% | 接受 | 已刷新 |
| flow-import-capture-denied-dark | 72 | 0.02% | 接受 | 已刷新 |
| flow-import-capture-denied-light | 72 | 0.02% | 接受 | 已刷新 |
| flow-import-capture-light | 72 | 0.02% | 接受 | 已刷新 |
| theme-font-dark-100 | 372 | 0.13% | 接受 | 已刷新 |
| theme-font-light-100 | 372 | 0.13% | 接受 | 已刷新 |
| tryon-generating-dark | 57 | 0.02% | 接受 | 已刷新 |
| tryon-generating-light | 57 | 0.02% | 接受 | 已刷新 |
| wardrobe-loading-dark | 57 | 0.02% | 接受 | 已刷新 |
| wardrobe-loading-light | 57 | 0.02% | 接受 | 已刷新 |

## 确定性抖动 1 张：selector-real-light（不刷新基准，修测试等待）

pass1 照片区驼色 (185,138,94) 变浅灰 (245,245,245)，bbox x20-120、y185-314，即异步照片未加载完成就截屏；pass2 与 F 逐字节一致。根因是 setSelectorReal 设置内容后立即 capture，未等 IO 解码。codex 裁决先修测试等待再跑双遍 replay：ScreenshotTest 等共享缓存命中 hash-real-top 的 List600 档位并等组合空闲后截屏，属截图测试基建必要修复，业务代码零改动。selector-real-light 基准保留原图。

## 索引刷新

- catalog.json 只更新确认接受的 16 张 correction，sourceBaseSha 保持冻结起点 S 不变。
- baseline-manifest.json 由 scripts/screenshot-baseline-manifest.py --write 生成并 --check 通过（154 张，core-gate 64，environment roborazzi 更新为 1.76.0）。
- local-screenshots/manifest.json：构建文件进今日页输入指纹，今日页整屏图本身不变（today/scaffold 基准未漂移），按脚本重新生成指纹，不手工改哈希。

## 补充验证（tona，2026-12-21）

- Room schema diff：U 栈 KSP 生成后 app/schemas 无变更（git status 为空），Room 2.8.5 未改数据库结构，1-6.json 不变。
- 5 个非 CI 测试旧栈对照：MuseImportDataTest、PhotoMigrationAuditTest、ShuffleTryOnSavedStateTest、TryOnFavoriteFinalize233Test、WardrobeFilterOneRowTest 同命令同名单在 U 与 F 各跑一遍，两边同为 41 个测试 5 个失败且失败用例完全相同（paramOnlyLowConfidenceSortedToTop、listScreensUseTargetVariantsAndKeys、shuffleCursorLockAndCountsRestore、tryOnHonestImageShareAndMarleyEntry、drawerApplyCommitsCategorySeasonSortBadgeAndChips），属既有问题，非升级引入，不删测试不放宽。
- 回退重编：F（即 U 撤销 #388 全部变更）tona 清 transforms 后 assembleDebug 成功（app-debug.apk 61M），assembleRelease R8 成功（app-release-unsigned.apk 4.5M，首次因 tona 磁盘写满失败，清 transforms 与构建目录后重跑成功）。回退包安装启动与数据库打开未验（无设备），真机验收时补。
- selector 等待修复后子集两遍：selector-real 亮暗与 6 张证据图两遍逐字节一致，selector 基准未改。
- CI 配置修复（codex 讨论裁决，PR 评论 7906357794）：Test 长按/字体 record 步加 --no-build-cache --rerun-tasks，防删基准后 UP-TO-DATE 不重生成；Detect changes screenshot 触发加入构建文件路径，纯构建变更不再 skipping。plugin resolve 间歇失败归网络/仓库环境，不加镜像不循环重跑。
