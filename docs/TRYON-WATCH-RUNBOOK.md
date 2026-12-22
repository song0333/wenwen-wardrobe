# 试穿队列本地守望运行手册（Issue #443，专题 #435）

提速止血片：不改 App、不改 Worker、不新增公开端点。VM 侧守望进程每
5 秒查既有 operator 队列接口 `GET /v1/operator/queue`，发现新排队单
后写本地原子标记；Muse hook 每 5 秒只读本地标记唤醒代理，hook 不持
令牌、不连队列。领取仍走既有 operator CLI 原子 claim（租约默认 10 分钟可续租，#444），
重复唤醒不会重复生成。发现耗时与生成耗时分开记：本片只压发现延迟
（目标 P95 不超过 10 秒），不承诺 10 秒出新图。

## 组成

- `scripts/tryon-operator/tryon-watch.mjs`：守望脚本，零依赖 Node 20+。
  模式 `watch`（常驻）、`once`（单查）、`hook-check`（hook 入口，
  每代次只唤醒一次并原子确认）、`patrol`（1 分钟兜底巡检）、
  `status`、`pause`/`resume`（一键停/恢复）。
- `scripts/tryon-operator/tryon-watch-hook.sh`：hook 脚本模板，
  轮询间隔 5 秒；dry-run 只读状态不确认代次。
- `scripts/tryon-operator/systemd/`：守望服务与 1 分钟巡检 timer
  单元模板。没有 systemd 的环境可用常驻进程加定时巡检等价替代，
  标记与去重口径不变。

## 标记与去重

状态目录默认 `~/.local/state/wenwen-tryon-watch`（目录 0700、文件
0600，拒绝放进 git 仓库）。`watch-state.json` 只存版本号、递增
generation、已确认 generation、待处理计数、请求 id 的 SHA-256 前
16 位哈希、时间戳与限流计数；不存图像、令牌、URL、单品名、备注
或提示词。写入走临时文件加 fsync 加原子 rename，更新全程持文件锁；
标记损坏时隔离改名并重建，下一轮查队列重新发现，队列是真相源。

同一单多次查到只升一代次、只唤醒一次；两单排队合并一次唤醒，
代理按队列 FIFO 顺序一次领一条。服务启动先修标记、清 7 天前事件
日志，再立即补查，不等首个 5 秒周期。巡检每分钟补查一次；已唤醒
但超过 3 分钟仍有排队单（唤醒丢失或代理已死）时巡检重新升代次
唤醒，并记录触发次数，为正式推送片是否还需要兜底提供数据。

## 失败退避与预算

查队列失败按 5 秒起指数退避、上限 60 秒带抖动；429 尊重
Retry-After；401/403（令牌失效）退避 5 分钟，不刷请求。日志只记
状态码与错误码，不记响应体、URL 和令牌。远端检查每日预算默认
17280 次（5 秒全天），计数持久化、重启不清零；超预算后降为巡检
节奏并记录一次。事件日志 `events.jsonl` 保留 7 天，含发现耗时
`discoveryMs`、唤醒、巡检重唤醒、失败分类，可算发现 P95 与
429 率；不含照片与令牌。

## 部署与停用

令牌与队列地址只走环境变量 `TRYON_OPERATOR_TOKEN`、
`TRYON_QUEUE_BASE`（无默认值，强制 HTTPS，本机 HTTP 例外口径与
operator CLI 一致），注入方式见 `docs/TRYON-OPERATOR-RUNBOOK.md`
第 2 节。systemd 部署步骤写在单元文件头注释里，env 文件权限
0600、不入仓。用户暂停时一键停：`systemctl --user stop
wenwen-tryon-watch.service`，或跑 `tryon-watch.mjs pause`（停查
队列且不唤醒，`resume` 恢复）。回滚就是停守望加停 hook，退回
1 分钟巡检或手动查队列，队列数据不受影响。

生成端 SOP 不变：结果图发聊天给用户后删本地副本，云端输入与
ack 后删除照旧，见 operator 规程。

## 验证

```sh
node --test scripts/tryon-operator/tryon-watch.test.mjs
node --test scripts/tryon-operator/tryon-notify-client.test.mjs
```

合成 mock 覆盖：10 单冒烟逐单发现、发现 P95 不超过 10 秒、漏单
与重复唤醒为 0；重启补查遗漏单；同单并发多次 hook-check 只唤醒
一次；两单排队合并唤醒加巡检重唤醒；429/断网退避与恢复不漏单；
标记损坏修复；暂停/恢复；日志与状态不含备注、单品与哈希原文；
每日预算持久化；WS 客户端覆盖影子不触发、切流事件对账、在途合并补查、重连退避与对账、心跳超时、健康降频与断线恢复、令牌不入日志与状态、本机真实升级请求带 Authorization 头。真实队列、真实 hook 唤醒与真机整圈发现耗时在
部署后实测，未实测前不写成已达成。

## 正式推送订阅（#444 切片 C 已落客户端，默认关）

Worker 侧有活推送枢纽（`TryonNotifyDO`，绑定 `NOTIFY_DO`，
`NOTIFY_ENABLED` 默认关）建单成功与租约回收回队时推
`work_available` 事件，载荷只有 `type/seq/sentAt`，不带请求 id。
守望侧订阅客户端在
`scripts/tryon-operator/tryon-notify-client.mjs`（零依赖全局
WebSocket，Node 22+；令牌只从 `TRYON_OPERATOR_TOKEN` 读、只走
升级请求 Authorization 头，不进 URL、日志与状态文件；运行时没有
全局 WebSocket 时记 `unsupported` 并留在纯轮询，不退出）。

两道开关都打开推送才生效，任一关着守望就是 #443 纯轮询形态：

- Worker 侧 `NOTIFY_ENABLED=1`（部署动作，另行批准）。
- 守望侧 `TRYON_WATCH_NOTIFY_ENABLED=1`（env 文件，默认关）。

开启守望订阅后影子模式默认开
（`TRYON_WATCH_NOTIFY_SHADOW` 缺省或 `1`）：只记录事件到达、
序号跳号与推送延迟，不触发查队列、不改变 5 秒轮询，用来和轮询
发现对照攒影子数据。切流是显式动作
`TRYON_WATCH_NOTIFY_SHADOW=0`：事件到达立即查队列对账（复用原子
标记与 hook 唤醒，多事件与轮询并发合并为单在途加一次补查，不
重复唤醒、不吞触发）；订阅健康（收到首个 pong 才算健康）时兜底
轮询降为 60 秒
（`TRYON_WATCH_NOTIFY_FALLBACK_MS` 可调），断开或心跳超时立即
恢复 5 秒。心跳 25 秒发一次 ping，75 秒无 pong 判死重连；重连
退避 1 秒起指数增长、上限 60 秒带抖动，健康后计数清零并立即
对账补断线期间的单。握手失败在全局 WebSocket 下分不清
401/403/404/429（都是 error/close 1006），日志只记类别不猜
状态码；令牌失效时轮询侧仍按 401/403 退避 5 分钟，WS 侧最坏
每分钟一次握手，不刷请求。1 分钟巡检始终独立运行并计数，
切流后也不退役兜底本身。

`status` 输出订阅快照：`notifyState`
（disabled/connecting/open/healthy/backoff/unsupported/stopped）、
影子开关、事件数、重连数、连续失败、最后序号与时间，只含计数
与时间。状态文件 v2，旧 v1 标记原地迁移保留 generation 与确认
代次。回滚就是去掉 `TRYON_WATCH_NOTIFY_ENABLED` 重启守望（或
Worker 侧关 `NOTIFY_ENABLED`），退回纯轮询，在途单不受影响。
影子数据达标后的切流与 5 秒轮询退役判定写 #435 评论，属
切片 D；未实测前不写推送已达成秒级发现。
