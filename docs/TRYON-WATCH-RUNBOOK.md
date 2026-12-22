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
```

合成 mock 覆盖：10 单冒烟逐单发现、发现 P95 不超过 10 秒、漏单
与重复唤醒为 0；重启补查遗漏单；同单并发多次 hook-check 只唤醒
一次；两单排队合并唤醒加巡检重唤醒；429/断网退避与恢复不漏单；
标记损坏修复；暂停/恢复；日志与状态不含备注、单品与哈希原文；
每日预算持久化。真实队列、真实 hook 唤醒与真机整圈发现耗时在
部署后实测，未实测前不写成已达成。

## 正式推送衔接（#444 切片 B 已落枢纽，C 未落）

Worker 侧有活推送枢纽已落码（`TryonNotifyDO`，绑定
`NOTIFY_DO`，`NOTIFY_ENABLED` 默认关）：建单成功与租约回收
回队时推 `work_available` 事件，载荷只有
`type/seq/sentAt`，不带请求 id。守望进程的 WebSocket 订阅、
断线重连对账和触发源切换是切片 C，本手册的 5 秒轮询在
切流前照常是主触发，1 分钟巡检照常兜底。切流口径（影子期
对照、推送主触发后轮询降 60 秒兜底、退役判定写 #435
评论）见 #444 准备包 04，落码时回填本节。开关关闭或推送
故障时守望退回纯轮询，在途单不受影响。
