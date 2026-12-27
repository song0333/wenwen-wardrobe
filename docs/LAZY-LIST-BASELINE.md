# 长列表 Lazy 基线（Issue #192，192a 基础）

192a 只落通用基础与门禁，不改页面；192b 等 #187/#188/#191 合入后逐页接线。

## 通用口径

- 集合页统一走 `ui/lazy/WenwenLazyList.kt` 的 `WenwenLazyColumn`：稳定 key 用业务 id，不用下标；contentType 用 `WenwenLazyContentType` 常量区分卡片种类。
- 底部留白默认令牌 `BottomBar.contentBottomPadding` 92dp，滚到底最后一项完整可点，毛玻璃底栏总占用 82dp、净空 10dp 不遮挡（Issue #625 量测）。
- 首屏只组合可见项；增删锚定原单品 id，不跳顶不错位。
- 几何与设计不变：192b 每页附 361x800 亮暗改前改后对比与数值清单，差值超 1dp 标超差。

## 现状盘点（192a 时点 main）

已 Lazy 且带稳定 key：衣橱网格、单品选择器网格、锁定抽屉、标签拉框。审计测试锁住不退回。

待 192b 接线（仍 verticalScroll 的集合页）：收藏、喜欢、洗牌、试穿、搭配集合段、待确认列表段。逐页接线后从 `LazyListBaselineTest` 清单移除并更新本表。

短表单不强改：设置、单品详情、我的风格、录入、编辑、连拍等短页保持 verticalScroll，理由是集合规模小、强改只增风险，符合 Issue #192 非范围。

## 性能基线与验收

- 通用测试：100 项首屏组合数远小于全量、稳定 key 增删不串位、底部留白等于令牌。
- 真机抽检（192b 后）：大数据量快速滚动不跳动、首屏不全量解码、切 Tab 回来锚定原单品。荣耀 Magic6 先验，没过不推一加。
- 回滚：逐页可单独回滚 Lazy 接线，不回滚导航与状态保存；192a 基础文件可整体移除不影响页面。

## 192b 接线结果（Issue #192）

- 已接线：收藏、喜欢改 `WenwenLazyColumn`，header 固定 key，卡片 key 用业务 id（收藏 `entry.id`、喜欢 `outfitId`），contentType `OUTFIT_CARD`，每卡后保留原 14dp 间距，底部留白统一 `BottomBar.contentBottomPadding` 92dp 加导航栏，滚到底最后一卡完整可点。
- 逐页评估不强改：洗牌、试穿、搭配是单套五件固定结构页，待确认是单件确认表单（底部按钮固定），均无无界集合；强改 Lazy 只增嵌套滚动与状态恢复风险，收益为零。保持 verticalScroll，审计测试 `shortFormScreensEvaluatedNotForcedLazy` 锁住清单，结构变化时重新评估。
- 短表单设置、详情、风格、录入、编辑、连拍维持不改，理由同上。
- 待确认汇总段裁决（历史，Issue #300 后直入库汇总段已删除）：原 `SummaryContent` 的直入库与失败列表是导入后回执，行内只有文字无照片解码，规模受单批导入上限约束。192b 明确不属于接线范围；若后续汇总改带照片或规模无界，重新评估整页 Lazy 化。
- key 命名空间：业务卡 key 统一 `outfit:<id>` 前缀，header 用 `header:<page>`，两类 key 永不碰撞。

## 2026-12-21 全仓盘点补齐（Issue #385）

全部 Lazy 发射点补齐稳定 key 与 contentType，清单与逐项裁决见
docs/issue-385-audit.md。门禁测试扫描 ui 源码全部发射点，新增漏写
先红。试穿分解格空 id 改内容身份 key，不用排序后下标；衣橱骨架
固定槽位下标为例外并已登记理由。
