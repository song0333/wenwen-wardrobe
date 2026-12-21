# Issue #388 截图漂移三分类判读表（草稿阶段，待冻结线重算）

口径：spike#384 分支 spike/384-upgrade-probe@2ef57b9b，基线 main 0008a56f，recordRoborazziDebug 全量重录 vs main 基准 152 张，23 张变化（15.1%，亮 15 / 暗 8），另 2 张新图 async-photo-states 亮暗属基准缺失归 #387，不计漂移。
**本表不是最终验收数字**：#386 合入不追变基，#387 基准冻结后统一变基一次、重跑、重算本表（codex 经 AxonHub 裁决 2026-12-21）。差异率只分流，不作接受依据。草稿阶段不刷新任何正式基准。

判读字段：图片 / 差异率 / 分类 / 疑似根因（未确认）/ 证据要求 / 建议 / 最终裁决 / 裁决人 / 基准刷新状态。旧/新/diff 图链接与环境指纹在冻结线重录时补入本表。

## 一类：大面积 >40%（7 张，逐张裁决，不批量放行）

| 图片 | 差异率 | 疑似根因 | 证据要求 | 建议 | 裁决/裁决人 | 刷新 |
|---|---:|---|---|---|---|---|
| scaffold-light | 60.9% | material3 1.5 scrim/surface 默认色值（疑似） | 旧/新原图+diff+同坐标取样+组件颜色来源 | 待逐张判读 | 待定 | 未刷新 |
| import-muse-summary-dark | 59.3% | 同上（疑似） | 同上 | 待逐张判读 | 待定 | 未刷新 |
| import-muse-summary-light | 55.1% | 同上（疑似） | 同上 | 待逐张判读 | 待定 | 未刷新 |
| update-dialog-light | 55.6% | 同上，弹窗 scrim 重点（疑似） | 同上+弹窗层取样 | 待逐张判读 | 待定 | 未刷新 |
| update-dialog-dark | 47.2% | 同上（疑似） | 同上 | 待逐张判读 | 待定 | 未刷新 |
| flow-import-pending-batch-season-dark | 55.3% | 同上（疑似） | 同上 | 待逐张判读 | 待定 | 未刷新 |
| flow-import-pending-batch-season-light | 49.5% | 同上（疑似） | 同上 | 待逐张判读 | 待定 | 未刷新 |

裁决规则：接受新默认视觉才在本 PR 刷新对应基准；要求保持旧视觉需改令牌则另开 PR，该差异判阻断时 #388 保持阻塞，不先刷新掩盖。执行者出证据建议，视觉/主题负责人确认设计意图，maintainer 确认验收，刷新者不自行接受。

## 二类：中等 2-3%（2 张，单独检查后可一并签收）

| 图片 | 差异率 | 检查点 | 建议 | 裁决/裁决人 | 刷新 |
|---|---:|---|---|---|---|
| manual-empty-form-light | 2.71% | 表单文字/边界/间距/颜色，无缺失遮挡布局回归 | 待冻结线复核 | 待定 | 未刷新 |
| wardrobe-error-light | 2.30% | 错误态文字/边界/间距/颜色 | 待冻结线复核 | 待定 | 未刷新 |

## 三类：微差 <1%（14 张，同根因分组签收，每张仍须 diff）

仅允许可解释渲染/抗锯齿差异；文字换行、裁切、位置变化、对比度下降不按 <1% 放行。

| 图片 | 差异率 | 备注 |
|---|---:|---|
| favorites-empty-light | 0.02%-0.51% 区间（spike 未逐张记，待重算） | |
| flow-import-capture-light / dark | 同上 | |
| flow-import-capture-denied-light / dark | 同上 | |
| selector-empty-light | 0.51% | |
| settings-light | 区间内待重算 | |
| shuffle-finished-light | 0.32% | |
| theme-font-light-100 / theme-font-dark-100 | 各 0.13% | 专项标签：核字体回退/字号缩放/字重/换行；CI Test 字节对比必红，确认后同 PR 刷新；140 档未变 |
| tryon-generating-light / dark | 区间内待重算 | |
| wardrobe-loading-light / dark | 区间内待重算 | |

## 关联项
- theme-font 140 亮暗、wardrobe-longpress-preview 亮暗未变，长按字节链不受影响。
- 构建文件变更触发 ui=true，正式收口时刷新 screenshot manifest 与指纹，否则 Screenshot tests 红。
- Room 2.8.5 schema diff 必须生成审阅，非预期差异单独解释，不当基准刷新。
