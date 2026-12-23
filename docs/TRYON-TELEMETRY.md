# 试穿全链路埋点契约（Issue #445，专题 #435）

试穿慢在哪、提速有没有用、通知有没有人点，用这套事件回答，不靠感觉。
本文件锁定事件字典、字段白名单、隐私红线与报表口径；运行时注册表是
`data/analytics/AnalyticsEvent.kt`，与本文件冲突时先登记修正再改代码。

## 总口径

- App analytics 沿用 #156：纯本地、默认关、关着零写入不建库、不上报、
  不接第三方 SDK；诊断导出必须经用户主动同意确认，分享去向由用户决定。
- 埋点不阻塞主路径：异步写入，记录失败静默丢弃，不影响生成与通知。
- 本地耗时用单调时钟或同机墙钟差；跨端时间只作校准估计，不冒充精确。
  事件时间戳为 UTC 毫秒（`ts_ms`）。
- 详细日志保留 7 天，过期折叠成日聚合（UTC 日、事件名、来源 source 分组的；缓存/排队等其他维度只在 7 天明细内可分，聚合有意不存）
  计数与时长和/计数）保留 30 天；折叠与删除同事务。App 长时间未打开
  时清理在下次冷启动或写入时执行。详细上限 5000 条，超量最旧事件同样
  先折叠再删，不静默丢。日聚合不含 task_id 与自由文本，不能还原任务级
  链路与分位数：任务级耗时、P50/P95、通知转化只看最近 7 天明细，
  8 到 30 天只看聚合趋势，P95 显示 unavailable，不从均值推算。

## 隐私红线

- 不记图像、令牌、URL、单品名、提示词。字段白名单外一律不落日志，
  整事件丢弃不静默改写；红线字段显式登记在 `AnalyticsProps.forbiddenFields`，
  出现即整事件丢弃。任何新增字段先过隐私评审，不顺手加单品名或图片哈希。
- `task_id` 是每条试穿记录在本机映射的随机 UUID（伪匿名关联标识），
  只用于同一任务事件串联；不得复用远端记录 id、单品或搭配 id，不得由
  业务 id 哈希派生。映射表只存本机埋点偏好（排除系统备份），永不导出。
  拿不到映射时放弃该条任务级事件，不拿业务 id 代替。同一任务重试沿用
  同一 task_id，用 `attempt` 区分尝试；新请求新 task_id。
- 模型配置只记登记过的枚举（当前 `default`/`unknown`），不记模型名自由文本。

## 公共字段

每条试穿事件必填：`task_id`（随机 UUID 形）、`attempt`（从 1 起，1 到 100；App 重试递增，Worker 自动重试接线时另行登记口径）、
`source`（`manual` 手动 / `speculative` 投机提前生成）、`result_code`
（`ok`/`failed`/`timeout`/`cancelled`/`rate_limited`/`network`/`server`/
`unknown`）。阶段附加（可选，白名单内）：`photo_count` 张数、`byte_count`
字节（0 到 100MB）、`trigger`（`click`/`retry`/`poll`/`notification`/
`speculative`/`cleanup`/`cache`/`watcher` 等）、`cache_hit` 布尔、
`queued` 布尔、`off_page` 布尔（完成时用户不在试穿页）、`model_config`
枚举、`failure_code` 枚举。缺必填字段整事件丢弃。

## App 侧事件字典（运行时已登记）

| 事件 | 真实记录时点 | 不许替代的信号 |
|---|---|---|
| `tryon_click` | 用户真正发起试穿动作 | 页面打开、按钮渲染 |
| `tryon_upload_started` | 实际上传开始 | 调用前的准备逻辑 |
| `tryon_upload_done` | 上传完整成功或失败落定 | 仅发出请求 |
| `tryon_enqueued` | 服务端确认入队 | 发出入队请求 |
| `tryon_download_done` | 结果图完整下载并校验落本机 | refresh 返回、只刷新元数据 |
| `tryon_visible` | 结果实际进入可见界面或通知深链落地上身 | 状态赋值、列表刷新 |
| `tryon_ack` | ack 确认动作完成 | 把 visible 当 ack |
| `tryon_retry` | 真实发起新 attempt | refresh、重复回调 |
| `tryon_cleanup` | 清理实际完成或失败 | 进入清理分支 |
| `tryon_cache` | 缓存查找落定，`cache_hit` 明示命中或未命中 | 凭耗时推断命中；无事件推断未命中 |
| `tryon_notification_shown` | 本地通知已发出（notify 成功返回；非 OS 展示确认，口径明示） | 仅计划发送 |
| `tryon_notification_clicked` | 通知点击深链被消费 | App 被打开 |

同一 task/attempt 的 enqueued、download_done、visible、shown、clicked
在报表中只取第一次有效成功，重复刷新产生的重复事件不污染计数。
`tryon_requested/completed/failed` 是 #156 预留旧事件，无调用点，
保留兼容不改语义，不代表完整链路。

## Worker / 守望 / 生成侧事件（契约登记，未接线）

以下事件只锁定口径，生产方不在 App 内，本片未接线，报表显示
unavailable，不显示 0，不假装已记录。接线需另开片并经部署批准；
Worker 代码在本仓 `workers/tryon-queue/`，守望与生成在 Marley 侧。

| 事件 | 生产方 | 口径 |
|---|---|---|
| `tryon_worker_created` | Worker | 任务创建受理 |
| `tryon_worker_notified` | Worker | 通知守望发出 |
| `tryon_worker_claimed` | Worker | 任务被领取（claim 成功） |
| `tryon_watcher_observed` | 守望 | 守望发现待处理或结果可用 |
| `tryon_watcher_woke` | 守望 | 守望被 hook 唤醒 |
| `tryon_proxy_started` | 守望 | 代理/生成进程启动 |
| `tryon_generation_started` | 生成 | 模型请求发出 |
| `tryon_generation_completed` | 生成 | 模型结果回传完成 |
| `tryon_generation_failed` | 生成 | 模型请求失败落定 |

契约版本随导出 `schema_version=2` 登记，生产方与接线状态以上表为准。
跨端串联靠同一 task_id 经任务元数据契约传递，不从 URL、提示词或
业务记录反推；该传递契约未接线前，跨端阶段耗时一律 unavailable。

## 报表口径

报表回答四个问题，阶段拆开不混算：

- 发现耗时：守望发现耗时 = `tryon_generation_completed` 到
  `tryon_watcher_observed`（未接线，unavailable）；App 侧可测的
  入队到可见叫端到端可见耗时 = `tryon_enqueued` 到 `tryon_visible`，
  不冒充发现耗时。排队耗时 = enqueued 到 worker_claimed，生成耗时 =
  generation_started 到 generation_completed，均待跨端接线。
- 生成耗时：同上，未接线前 unavailable；App 侧上传耗时、下载到可见
  耗时可测，单独列。
- 缓存省多少：报 cache 命中数与命中率、命中路径观察耗时、同维度
  （source/trigger/model_config/张数）下命中与未命中的观察耗时差异，
  标为估算节省，不表述成因果证明。未命中必须有显式 `tryon_cache`
  事件，不用无事件推断。
- 通知到可见：`tryon_notification_shown` 到同 task 首次
  `tryon_visible`。通知点击率 = 首次 clicked 的 task 数 / 首次 shown
  的 task 数；无 task_id 的通知不进分母，重复 click 去重并单列。
- 离页完成占比（App 口径称离页可见占比）：`off_page=true` 的首次 visible
  task 数 / 全部首次 visible task 数，单列。App 观察不到 Worker 生成
  完成那一刻的页面状态，不用通知已展示或未点击推断离页完成。

P50/P95 按多维分组（source 手动/投机、cache 命中/未命中/未知、
queued 排队/直达/未知），每指标每分组单元单独计样本：样本为 task 级
（重试不算独立成功样本），失败任务单独报失败数与失败率，不从耗时
分母悄悄消失。分位数用 nearest-rank。样本不足 100 时 P95 为 null 并
明示样本数，样本为 0 时 P50/P95 都是 unavailable，不是 0。满 100 单
才定 P95，不拿小样本定版。报表同时报缺失阶段事件的 task 数。
