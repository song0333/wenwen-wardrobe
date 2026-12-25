# B3 宿主行为契约（WenwenApp 拆分前冻结）

- 冻结日期：2026-12-25（Issue #563，母项 #558，用户批准全部推进）
- 代码基线：main `cac60bc0`（B2B 合入后），`WenwenApp.kt` 6241 行单 Composable
- 目的：拆分前把跨页协调的事件、状态变化、副作用与失败分支写死。后续每个
  拆分 PR 只许搬运与抽取，不许顺手改这里的行为；确需改行为先改本契约并说明。
- 验收口径：纯逻辑 JVM 单测（抽出逻辑行 ≥90%、分支 ≥85%）加 Maestro 七条
  冒烟基线（录入批量导入、今日洗牌、搭配 FanMenu、试穿诚实失败、心动收藏、
  穿了记录、备份恢复含误入口，夜间非必需）。锁态跨页冒烟待 #552 裁决，不在本批。

## 拆分序列（每 PR 一轴，diff ≤800，串行合入）

1. 本契约（只加文档，不改运行逻辑）。
2. 纯 reducer：`com.wenwen.wardrobe.coordination` 下 AppState/AppEvent/
   AppEffect/AppReducer，先接外部路由一条真实路径，JVM 测行 ≥90 分支 ≥85。
3. CrossPageIntentRouter：外部路由、navigateRoute、加号五入口分流。
4. TryOnEntryCoordinator：试穿入口选套、通知深链解析、回页清理。
5. LockGate：围绕它/用它搭一套预锁定、选择器锁态写回校验与提示。
6. NavigationAdapter：navigator 命令与 saveable holder key 差集清理。

抽出逻辑放非 `ui` 包才计入 Kover 门禁口径（`ui.*` 在排除清单，见
COVERAGE-BASELINE）。禁止把代码挪进 ui 包涨数字，禁止新增未审 exclusion。
页面内容分发（约两千行）与页面内部状态不在本轮四轴内，宿主保留组装职责：
仓储与控制器创建、LaunchedEffect 生命周期绑定、launcher 与埋点实际执行。

## 契约一：外部路由（通知直达）

输入：`ExternalOpenRouteRequest(requestId, route, tryOnRecordId?, tryOnOutfitId?)`，
route 为 UPDATE 或 TRYON。已消费序号 `consumedOpenRouteSeq` 可保存，旋转或
进程恢复不重放。

- requestId 小于等于已消费序号：整条忽略，不导航、不改状态。
- requestId 大于已消费序号：先把已消费序号推进到该 requestId，再分流。
  - UPDATE：打开设置详情栈的应用更新页（openSettingsDetail）。
  - TRYON：只登记待解析请求 pendingTryOnOpen，不立即导航，等数据到达
    按契约四解析。
  - 未知路由值：同样消费序号，不导航，不造假落点。
- 触发边界是 LaunchedEffect(externalOpenRouteRequest)，重组不重复投递。

## 契约二：跨页意图分流

`navigateRoute(route)`：route 为待确认且真实录入已接线（intakeReal）时，
先刷新待确认队列会话再进页（openPendingQueue）；其余情况直接 navigate。
演示会话进待确认不刷新，保留预置队列。

加号抽屉五入口（都压在打开抽屉的根页所在栈上，返回落回该根页）：

- Import：navigate 录入页。
- Muse：navigate 录入页；intakeReal 时再拉起选包 launcher，顺序不变。
- Burst：先设录入来源为连拍，再 navigate 连拍页。
- Album：先设录入来源为相册，navigate 连拍页；intakeReal 时再拉起相册。
- Pending：走 openPendingQueue（刷新会话后 navigate 待确认页）。

openPendingQueue(focusItemId?)：记焦点件；队列状态按序判定：intakeLoadError
非空且队列空进 Error(该文案)，队列空进 Empty，其余 Content(队列)；会话序号
递增；navigate 待确认页。intakeLoadError 不只来自队列读取，也含草稿保存
失败、相册打不开等录入错误，契约按现有宽口径冻结，不收窄。

## 契约三：系统返回

- 只有今日根页不拦截，交给系统退出；衣橱、搭配、设置根页返回回今日；
  二级页退上一页（四 Tab 独立栈语义在 WenwenNavState，不在本轮重写）。
- 预测性返回（SDK 34 起）与普通返回互斥启用，不双触发；手势取消只恢复
  预览进度，不改栈、不丢状态。
- 返回提交先过 BackGestureGuard 防快速连退重复弹栈；被闸门拒绝时不导航。
- 当前页是单品选择器时，返回先清选择器上下文（selectorSlotName 置空）
  再退栈，成功与取消都清理，不残留上一次上下文。
- 返回带手势进度时抑制下一次内容淡入，避免手势缩放后再飞一次。

## 契约四：试穿入口与通知深链

openTryOn(选定一套)：在已保存搭配里按 id 或单品集合相同找未删除行；
找到时选定套保留自身字段，只补空缺：试穿图哈希为空才用保存行的非空
哈希，收藏与喜欢标记以保存行为准。找不到原样使用选定套。清定版错误，
navigate 试穿页。入口只带选定一套，不拿今日搭配顶替。

通知深链 pendingTryOnOpen 解析（LaunchedEffect 依赖 pending、roomOutfits、
roomItems）：

- roomOutfits 或 roomItems 任一未到达（null）：继续等待，不清 pending、
  不导航、不记埋点。
- 数据齐后先清 pending，再处理：有 recordId 记通知点击埋点（attempt 取
  记录值，缺失按 1）；就绪横幅若正是该 recordId 一并清掉。
- 手动队列请求按 recordId 查；目标搭配 id 取请求自带 outfitId，缺失用
  手动请求的 outfitId。已保存搭配按 id 或（有手动请求时）单品集合相同
  匹配，只认未删除行。
- 匹配不到已保存搭配时，仅当完成判定允许重建（无已保存行且无已删除行
  占位）才按手动请求的单品 id 从未删除单品重组一套；成员全缺失不重组。
- 得到一套：openTryOn 打开，并记试穿可见埋点（trigger 为 notification）。
- 得不到：切到搭配 Tab，不报错、不造演示套。

回页清理：当前路由离开试穿、心动搭配、定版确认、单品详情四页之外时，
清掉选定试穿套；在这四页之间流转保留同一套。

## 契约五：锁态跨页入口与选择器写回

锁态唯一写入权威是 MatchController。今日槽位锁与搭配部位锁不互通
（#552 未裁决，本轮不打通）。

衣橱「围绕它搭配」与详情「用它搭一套」同一口径：

- 目标单品解析顺序：搭配候选池优先，Room 最新单品回退转换；详情页
  演示会话再多一层演示件构造，只在演示会话内用，不注入生产搭配。
- 解析不到：留在当前页明示「这件衣服还没同步好，稍后再试。」，不切页。
- selectAndLock 成功：衣橱入口再 aroundSlot 只补空位（已选不换、亲手
  留空不回填）；清当前页提示，navigate 搭配页，顶部浮层明示已锁定与
  解锁方式。详情入口不做 aroundSlot。
- selectAndLock 失败（保存中）：留在当前页明示「搭配正在保存，这件没能
  换上，稍后再试。」，原选择与原锁定不被破坏，不切页。

选择器提交写回：

- 提交结果携带的锁定集合与提交时宿主现算的锁定集合不一致，拒绝回写，
  页面提示，草稿保留。注意现状没有进入快照：选择器持续把宿主当前锁定
  集合同步进页面控制器，提交比较的是同步后的当前值，检测不到进入之后
  发生的锁态变化。拆分按现状冻结，不在本轮补快照改行为。
- 选中件解析：候选池优先，Room 回退；生产会话选中件须仍在 Room 列表，
  已删不回写；演示会话不查 Room。
- replace 成功才清该部位草稿、清选择器上下文、返回搭配页；部位仍锁定
  时浮层明示换上后仍锁定。任一条件不满足返回失败，草稿与上下文保留。
- 亲手留空：clearSlot 成功才清草稿、清上下文、返回；锁定位留空保持
  锁态并浮层明示，AI 补全不回填。失败不清理。
- 选择器内直接锁/解走 controller.setLocked；锁态行可用条件是部位有件
  或亲手留空。

## 契约六：导航状态与 holder 清理

- 四 Tab 独立栈：切 Tab 只换 activeTab，不清任何栈；再点当前 Tab 只回
  本栈根页；旧收藏/喜欢路由 navigate 时映射到心动搭配对应分段，栈里
  不出现旧路由，保存态解码同样映射。
- 导航移除页面后，其 saveable holder key 先记入待清理集，等转场结束、
  新页面组合完成后再 removeState；切 Tab 不清状态。清理时只删已不在
  当前全部栈中的 key。
- 导航状态可保存，进程被杀恢复上次 Tab 与二级页。恢复解码分级：单个
  Tab 栈损坏只重置该栈为根页，其余栈与 activeTab 照常恢复；activeTab
  本身损坏、字段截断或 schema 未知才整体回默认状态（今日根页）。
  initialEntry 只在没有恢复数据时作初值。

## 不迁入 reducer 的部分

页面内部状态与执行副作用留在原 owner：待确认队列与识别进度、MatchController
选件与锁态、选择器草稿、Room 查询与文件读写、launcher 调用、试穿轮询与
watcher、埋点实际写入、动画进度与转场状态、单页加载与错误状态。reducer
只收跨页决策：该去哪、等待什么、失败落哪、是否去重。宿主状态仍是单一
真源，reducer 不另存一份导航栈或锁态副本，避免双状态源。

## 未验证

本契约按 main `cac60bc0` 源码逐段核对写成，未跑 tona、E2E 或覆盖率量测；
各轴 diff 与宿主行数变化以对应 PR 实测为准，不在本文件预估。
