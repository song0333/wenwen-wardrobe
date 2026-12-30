# 试穿半自动队列 Workers 服务（#261 / #263）

> **未部署。** 没有绑定域名，没有创建 DO/KV 或 D1/R2，没有绑卡，
> 没有产生费用。契约以 #262 为准（`docs/TRYON-SEMI-AUTO-QUEUE.md`）；
> 本目录实现与 #262 不一致时，改本目录，不改契约口径。
> 存储选型用户 2026-12-20 裁决：不绑卡，先验证 Durable Objects 加
> KV（契约第 10.1 节 C 变体）；D1 加 R2 适配保留不删，作备选。
> 同日追加线 A：Supabase 存储适配加照片标记缓存可选能力落码
> （`src/supabase.js`、`supabase/schema.sql`、契约补充见
> `docs/TRYON-SUPABASE-MARKER.md`），同样未部署、未建表；私有桶 `tryon-private` 已于 2026-12-20 建好并确认非公开（见下节，全文以此为准）；
> DO 加 KV 备选保留不删，三套适配部署时只配一套。
> 免费额度口径以契约第 9.1 节官方复核为准，本目录引用时注明出处，
> 不承诺免费。超额行为按契约执行，不自动转付费、不绑卡。

队列只负责传照片：App 上传试穿请求，Marley 在旁聊领取并生成试穿图，
结果回传后 App 下载确认。生成不在 Workers 里发生，不接百炼、
DashScope 或任何生图 API。Marley 生图没有公开 API，这一点不因
半自动队列改变，文案不能写成全自动生成。

## 接口

鉴权：`Authorization: Bearer <令牌>`。App 令牌走 Worker 密钥
`APP_TOKEN`，旁聊操作令牌走 `OPERATOR_TOKEN`，两者必须不同。
令牌按 SHA-256 哈希后常数时间比较；错令牌或无令牌返回 401，
有效令牌调用另一侧接口返回 403。令牌不进 URL、不进日志、
不进仓库。请求 id 格式 `tryon-` 加 8 位十六进制，id 本身不是凭证。

| 方法 | 路径 | 令牌 | 说明 |
| --- | --- | --- | --- |
| POST | `/v1/requests` | App | multipart 建请求：`meta` JSON + `photo0..photo5` |
| GET | `/v1/requests/:id` | App | 查状态 |
| GET | `/v1/requests/:id/result` | App | 下载结果，仅 `result_ready` |
| POST | `/v1/requests/:id/ack` | App | 确认下载，删结果转 `done`，幂等 |
| POST | `/v1/requests/:id/cancel` | App | 取消，删全部照片转 `cancelled`，幂等 |
| GET | `/v1/operator/queue` | 旁聊 | 列排队中的请求（最旧在前，最多 50） |
| GET | `/v1/operator/notify` | 旁聊 | WebSocket 订阅「有活」推送（#444），只推 `work_available`，默认关，见下节 |
| POST | `/v1/operator/claim-next` | 旁聊 | 原子领取最旧的排队请求（#444），队列为空 204，响应带本次 `claimId` 与 `attempts` |
| POST | `/v1/operator/requests/:id/claim` | 旁聊 | 原子领取指定请求，租约默认 10 分钟，响应带本次 `claimId` |
| POST | `/v1/operator/requests/:id/renew` | 旁聊 | JSON `{"claimId": "..."}` 续租（#444），过期或代次不符 409，不复活已回收的单 |
| GET | `/v1/operator/requests/:id/inputs/:index` | 旁聊 | 下载输入照片，仅 `claimed`，请求头 `x-claim-id` 必须与本次领取一致 |
| POST | `/v1/operator/requests/:id/result` | 旁聊 | multipart 回传结果图（字段 `result`、`claimId`，可选 `sha256`） |
| POST | `/v1/operator/requests/:id/fail` | 旁聊 | JSON `{"reason": "...", "claimId": "..."}` 标记失败，删全部照片 |
| GET | `/v1/health` | App | 只读连通性测试（#402）：不登记设备、不建单、不写同意；可建单 200 `available`，熔断或每日额度用完 503 `unavailable`，粗粒度不泄露内部信息；按 IP 与令牌哈希限流 30 次/分钟 |
| POST | `/v1/devices/enroll` | App | 登记本机独立设备凭据（首次胜出，见下） |
| POST | `/v1/consent` | App | 登记服务端同意（`deviceId`、`scopes`、`version`） |
| POST | `/v1/consent/revoke` | App | 撤回同意，取消在途请求并删标记缓存 |
| POST | `/v1/markers/check` | App | 标记清单核对，返回命中与缺失（缓存启用时） |
| POST | `/v1/markers` | App | 上传一张照片建立标记缓存（缓存启用时） |
| POST | `/v1/markers/:markerId/revoke` | App | 撤销单个标记并删缓存对象 |
| POST | `/v1/operator/config-codes` | 旁聊主令牌 | 申请一次性配置兑换码对（#645），见下节；作用域令牌 403 |
| POST | `/v1/operator/config-codes/rate-reset` | 旁聊主令牌 | 重置兑换限速额度（#645）；作用域令牌 403 |
| POST | `/v1/operator/config-codes/status` | 旁聊主令牌 | 只读查码状态（#680）：active/redeemed/revoked/expired/not_found 加各时间戳；不兑换、不回配置，App 与作用域令牌 403 |
| POST | `/v1/config-codes/redeem` | 无令牌 | 凭一次性码兑换签名配置原文（#645），全仓唯一免鉴权路由，精确匹配 |

路由是显式白名单表（方法加路径形状加角色加旁聊动作类），表外
一律同形 404。旁聊令牌可按动作拆分（`OPERATOR_READ_TOKEN`、
`OPERATOR_CLAIM_TOKEN`、`OPERATOR_RESULT_TOKEN`，主令牌仍通吃），
`APP_TOKEN_NEXT` 与 `OPERATOR_TOKEN_NEXT` 是轮换窗口的并行令牌。
App 侧另有独立设备凭据：App 本机生成随机设备密钥（KeyStore
加密存私有目录），首次使用前调 `/v1/devices/enroll` 把它绑定
到本机 `deviceId`，服务端只存密钥的 SHA-256。之后同意登记与
撤回、标记核对/上传/撤销、建请求、查状态、下载、ack、取消
都必须带 `x-device-id` 与 `x-device-credential` 头并与登记
绑定一致；只有共享 `APP_TOKEN` 加自报 `deviceId` 冒充不了
别的设备。同一 `deviceId` 换密钥登记返回 409
`device_credential_conflict`，绝不覆盖。已知限制：首次登记是
先到先得，若攻击者在真机首次登记前同时拿到共享令牌与该机
随机 `deviceId`，理论上可抢先绑定；`deviceId` 本机随机生成、
登记前不外泄，登记后冒充需要设备密钥本身。
每单可选 `jobSecretHash`：登记后查状态、下载、ack、取消必须带
`x-job-secret` 头。`ack` 可带结果图 `sha256`，对不上返回 422
且不删结果。

`meta` 字段白名单（未知字段直接拒绝，不落存储）：

```json
{
  "id": "tryon-0123abcd",
  "outfitId": "可选，字母数字下划线连字符，最多 64 字",
  "note": "可选，最多 200 字",
  "photos": [
    {"field": "photo0", "role": "person", "sha256": "可选，64 位十六进制，给了就必须验"},
    {"field": "photo1", "role": "item"}
  ]
}
```

姓名、位置、通讯录等字段不在白名单内，出现即 400。至少一张
人物照和一张单品照。

状态机：`queued -> claimed -> result_ready -> done`，旁支
`failed` / `cancelled` / `expired`。终态（`done`、`failed`、
`cancelled`、`expired`）不回退。

领取代次隔离：每次领取生成一个新的 `claimId`，只在领取响应里
返回给领取者，不进队列列表、不给 App。下载输入（请求头
`x-claim-id`，不进 URL）、回传结果（表单字段 `claimId`）、标记
失败（JSON 字段 `claimId`）都必须带本次 `claimId` 且租约未过期；
存储层在同一次条件更新里同时校验状态、`claimId` 和租约未过期。
租约超时被重新领取后，旧 `claimId` 的下载、回传、失败全部返回
409 且不推进状态。`claimId` 在 `result_ready` / `failed` 时保留，
只用于同一次领取者的幂等重试核对；租约回收、取消、过期、ack
时清除。排队中的请求要标记失败，先领取再失败。

幂等口径：

- 同 id 同内容重复上传返回已有请求（200），不产生副本；
  同 id 异内容返回 409 `id_conflict`，且不覆盖原照片
  （对象键带内容哈希，冲突上传的对象会被清理）。
- `result_ready` 时同一次领取者同哈希重复回传返回已有状态；
  异哈希 409；旧代次 `claimId` 回传 409；`done` 后再回传 409。
- 重复 `ack`、重复 `cancel` 返回已有终态；重复 `fail` 只认
  标记失败的那次 `claimId`。

错误响应统一 `{"error": {"code": "...", "message": "..."}}`。
App 侧查不存在的 id 和格式错误的 id 都返回同样的 404，
不泄露哪些请求存在。状态冲突返回 409，超限 413，
非图片 415，限流 429。

结果下载凭证：不生成公开链接。下载走 App 令牌加状态校验，
令牌只在请求头里；`ack` 后结果对象立即删除，这就是
一次性语义。下载本身不消费结果，是为了断网重试时还能再下；
`result_ready` 超过 3 天自动过期删除兜底。

## 配置兑换码（#645 片 1，代码已落、未部署未建表）

签名配置不再只靠传文件：Marley 侧用 operator CLI
`config-code <签名配置文件>` 向 Worker 申请一对一次性码，
二维码载荷 `wenwen-tryon://config-code?v=1&c=<22 位长码>`
（不带地址参数，App 只向内置兑换地址兑换）和 8 位数字短码
二选一兑换，拿回签名配置原文后走与文件导入完全相同的
验签、连通性三步和原子替换。通道只搬运，不产生信任；
签名仍是唯一信任根。文件导入保留作备份通道。

- 申请 `POST /v1/operator/config-codes` 只认主
  `OPERATOR_TOKEN`（轮换窗内 `OPERATOR_TOKEN_NEXT` 同为主
  令牌），作用域令牌 403、无令牌 401。请求体
  `{"config":"<签名配置原文>"}` 上限 128KB，重复字段和
  未知字段拒绝；配置原文上限 64KB。服务端用 WebCrypto
  Ed25519 按与 App 同源的 `key_id` 受信公钥表和规范化
  签名串验签（共享测试向量防两边漂移），验不过、未知
  `key_id`、导入期限已过一律 422 不落库。码过期时间
  申请时固定为 `min(申请加 72 小时, 签名内
  import_deadline)` 落库，兑换只读固定值。响应
  `{recordId, qrCode, qrPayload, shortCode, expiresAt}` 只回一次，
  `recordId` 供签发台账关联。
- 兑换 `POST /v1/config-codes/redeem` 是全仓唯一免鉴权
  路由，只精确匹配这一条方法加路径（尾斜杠、子路径、
  其他方法仍走鉴权后 404）。请求体上限 1KB，
  `{"kind":"qr"|"short","code":"...","idempotency_key":"..."}`
  （幂等键为 App 生成的 128 位随机 base64url）。成功回
  `{"config":"<原文>"}` 且 `cache-control: no-store`；
  格式错误 400、超限 413、限流 429、依赖故障 503；
  码错、过期、已兑换、已撤销、幂等键不符全部同形 404，
  不区分原因。首次兑换成功后 10 分钟内只有同幂等键可
  重试（最多再 4 次，应对断网重发），异键同形 404。
- 存储只在 Supabase 适配（DO 加 KV、D1 加 R2 回 503
  失败关闭）：表 `tryon_config_codes` 只存长短码与幂等键
  的 HMAC-SHA256、AES-256-GCM 配置密文（随机 IV、记录 id
  作 AAD）、密钥版本和生命周期字段；限速桶表
  `tryon_config_code_rate`。两表 RLS 全开无策略，RPC
  `security definer` 固定 `search_path`、只授
  `service_role`，码表不进 Worker 可读表白名单。申请事务
  撤销全部旧码并删其密文；兑换事务先计全局限速桶再
  `FOR UPDATE` 推进状态，申请与兑换用同一 advisory 锁
  线性化。密文在撤销、过期、重试窗结束时删除，清扫
  兜底，只留审计元数据。数据库泄露拿不到码、拿不到
  配置明文、拿不到令牌。
- 密钥：专用 Worker secret `CONFIG_CODE_SECRET`（至少
  32 字符随机串），HKDF-SHA256 域分离派生 HMAC 键与
  AES 键，版本进派生标签并落表，绝不从
  `OPERATOR_TOKEN` 派生。轮换：生成新 secret，先把旧值
  设为 `CONFIG_CODE_SECRET_PREVIOUS`、新值设为
  `CONFIG_CODE_SECRET` 并把 `CONFIG_CODE_KEY_VERSION`
  加一再部署；旧码在过期加重试窗内仍可兑换，新申请只用
  新版本；确认无旧码存活后删除 PREVIOUS。公钥轮换时
  Worker 受信表与 App 必须同步更新，未知 `key_id` 申请
  当场失败可见，不静默存垃圾配置。
- 限速分层：格式校验先行；per-IP 内存软桶 5 次每分钟
  （按 kind 分桶）；落库全局桶短码 10 次每分钟、300 次
  每天（UTC 自然日桶；8 位空间下 72 小时窗猜中概率约
  十万分之一量级），
  长码单独桶 60 次每分钟。限速依赖故障时兑换回 503
  失败关闭，不伪装 404、不放行无限猜测。残余风险如实
  登记：攻击者可用格式合法的随机短码耗尽当日短码额度，
  短码通道当天不可用（扫码与文件通道不受影响）；
  恢复用 operator CLI `config-code-reset`（主令牌）清
  当前分钟与今日桶，重新申请本身不重置额度。码、令牌、
  配置原文、二维码载荷不进日志与审计，审计只记事件名。
- 部署前置（本片不执行）：Supabase 建两表加四 RPC、
  设置 `CONFIG_CODE_SECRET`、Worker 部署，全部另行批准；
  真库 RPC 并发原子性、Workers WebCrypto Ed25519 实测、
  电信直连兑换端点可达性未验证，部署片逐项核对。

## 有活推送（#444 切片 B，默认关）

生成侧不用只靠轮询发现新单：Worker 在建单成功落库后、以及
领取租约到期回收回 `queued` 后，经独立的通知 Durable Object
（类 `TryonNotifyDO`，绑定 `NOTIFY_DO`，与存储用的 `QUEUE_DO`
严格分开，绝不复用）向已订阅的守望进程推一条事件：

```json
{"type": "work_available", "seq": 12, "sentAt": "2026-12-22T00:00:00.000Z"}
```

只有这一种事件、这三个字段，不带请求 id，不带单品、照片和
状态细节。事件只是唤醒信号，不是真相：守望收到事件或重连后
一律先查队列对账再领取，丢事件、重复事件都靠对账和低频巡检
兜底收敛，不会漏单或重复生成。领取成功、结果就绪、失败、
取消、领取次数耗尽转 `failed` 都不推；熔断开关打开时回队
照常恢复状态，但不发唤醒。

- 开关：变量 `NOTIFY_ENABLED` 默认关。关时订阅端点返回同形
  404、建单和回队都不发事件，队列行为与推送上线前完全一致；
  这也是回滚手段（关开关加守望退回纯轮询，在途单不受影响）。
  开关打开但 `NOTIFY_DO` 未绑定时端点返回 503
  `notify_unavailable`，部署错误看得见，不静默装作能推。
- 鉴权：`GET /v1/operator/notify` 带 `Authorization: Bearer`
  头，只接受领取作用域令牌（`OPERATOR_CLAIM_TOKEN`）或主令牌；
  只读作用域和结果作用域返回 403（只读令牌不该感知试穿
  时机），App 令牌 403，无令牌 401。令牌不进 URL，Worker 转发
  升级请求给通知 DO 前会摘掉凭据头，DO 不存令牌。
- 连接：全队列一个通知枢纽实例，并发连接上限 4，超限 429。
  守望每 25 秒发逐字心跳 `{"type":"ping"}`，DO 用休眠自动
  应答回 `{"type":"pong"}`，不唤醒 DO；写法不同的 ping 也由
  消息处理回 pong。想证明连接活着可另发
  `{"type":"heartbeat"}` 刷新活跃时间。Alarm 每 5 分钟清理
  附件损坏或超过 1 小时无活跃的连接（自动应答的 ping 不刷新
  活跃时间，所以阈值故意放宽，不误杀空闲健康的守望）。
- 发送是尽力而为：广播失败不回滚建单（仍返回 201）和回队，
  只记一条不带 id 的失败日志。`seq` 单调递增并存 DO，守望
  靠跳号发现可能漏了事件，靠对账补，不靠补发。
- 守望进程订阅与影子模式是切片 C（已合入，默认关）；
  影子验收、切流、退役判定与回滚口径是切片 D，见
  `docs/TRYON-WATCH-RUNBOOK.md`；部署顺序（Supabase 新
  RPC 先行、绑定与迁移 v2、开关默认关、租约过渡）见
  `docs/TRYON-OPERATOR-RUNBOOK.md` 第 6 节。App 零改动
  （完成发现归 #446）。Worker 未部署，真实 Cloudflare
  的 WebSocket 握手、休眠计费口径未验证，部署另行批准。

## 限额与过期

- 最多 6 张照片，单图 5MB，总量 15MB，结果图 8MB。请求体另有
  总上限：建请求约 16MB、回传结果约 9MB，在解析表单之前按
  实际流式读到的字节数有界读取，超限直接 413 且不落存储；
  不看 `Content-Length`（缺失、写小、写大都不影响判定）。
- 只接受 webp/jpeg/png，按文件头校验，声明类型与文件头
  不一致也拒绝。拒绝的上传不落任何存储。
- 领取租约默认 10 分钟（#444，`LEASE_MS` 可调，部署过渡期可保持
  `7200000` 即 2 小时，等生成侧续租就绪再调小），生成慢时用
  `renew` 续租（建议约每 3 分钟一次）。超时未回传回到 `queued`，
  照片不删；领取次数达到上限（默认 3 次，`MAX_ATTEMPTS` 可调）
  后再超时或仍在排队，直接转 `failed` 并删输入照片，App 显示
  「生成多次未完成，请重试」，朋友重试建新单。同时满足排队
  满 7 天与达到上限时以 7 天过期优先转 `expired`，照片同样
  删除。
- `queued` 超过 7 天转 `expired` 并删照片；
  `result_ready` 超过 3 天转 `expired` 并删结果。
- 结果回传成功立即删输入照片；`ack` 删结果；
  取消、失败、过期删全部。删除失败的对象一律记入独立的
  `pending_deletes` 表（不依赖请求记录），定时清扫重试：
  同 id 异内容冲突的孤儿清理、建请求写一半失败时已写的对象、
  回传竞态落败时已写的结果对象，清理删除失败也走这张表，
  不丢弃。记录自身的 `pendingDeleteKeys` 只作追踪表写入失败
  时的兜底。
- 清扫防遮挡：待清扫记录按 `updated_at` 从旧到新取最多 200 条，
  尝试无进展会刷新 `updated_at` 轮转到队尾；`pending_deletes`
  按最近尝试时间从旧到新取最多 200 条，失败重试刷新尝试时间
  同样轮转。200 条永久失败的记录挡不住后面的记录。
- 定时清扫由 cron 触发（示例配置每 15 分钟），同时每次
  读取前做懒过期，cron 漏跑也不会让照片超期滞留。
- 日志只记请求 id、状态和时间，不记令牌、照片和 meta。

限流：按令牌角色的分钟窗口内存计数，默认每分钟 120 次，
可用变量 `RATE_LIMIT_PER_MINUTE` 调整。**局限说清：**
生产环境每个 Worker 实例各记各的计数，这是软性的滥用
刹车，不是硬配额；要硬限流需要另加持久化计数或
Cloudflare 限流规则，部署时按 #262 口径决定。

## 存储

两套适配二选一，部署时只配一对；两对都配时 DO 加 KV 优先，
只配半对或一对没配时 Worker 直接 500 失败关闭，不回退内存
存储，不拼凑两套适配的半边，避免照片静默丢失、删除保证失效。
切换适配对会让在途请求的记录和照片对不上号，只许在队列为空
时切换。

### 主方案：Durable Objects 加 KV（不绑卡先验证）

- 记录和 `pending_deletes`：单个 SQLite 后端 Durable Object，
  绑定名 `QUEUE_DO`，类 `TryonQueueDO`，全队列共用一个实例
  （`idFromName` 单例）。建请求、状态迁移、领取都在这个实例
  里同步执行 SQL 并包在 `transactionSync` 里，和 D1 用的是
  同一批 SQL 字符串：领取靠条件更新
  `UPDATE ... WHERE id = ? AND status IN ('queued')`，
  回传和失败还同时带 `claim_id = ? AND lease_expires_at > ?`，
  两个领取同时到达只有一个能改到行，旧领取者在竞态窗口里
  也推进不了。表结构和 `schema.sql` 相同，由 DO 构造时自己
  建表，部署时没有单独的建表步骤。免费档只许 SQLite 后端，
  迁移必须写 `new_sqlite_classes`，不许写 `new_classes`；
  首次部署后迁移 tag `v1` 不许改、不许复用，后续类变更用
  新 tag。单实例是串行点：契约估算每月约 40 次请求，量级
  上不是瓶颈；换来的是队列列表顺序、清扫候选和领取原子性
  都在一个序列化点上，不需要第二份索引。
- 照片对象：Workers KV，绑定名 `PHOTOS`，键形如
  `requests/<id>/inputs/<index>-<sha256>`、
  `requests/<id>/result-<sha256>`，私有存储，不开公开访问，
  内容类型存 KV metadata。KV 单值上限 25 MiB，契约上限是
  单图 5 MB、总量 15 MB、结果图 8 MB，一张照片永远是一个
  KV 值，不分片；适配层对超过 25 MiB 的值直接拒绝，不让
  KV 以不透明错误兜底。
- KV 是最终一致，删除和读取的口径要说清：
  - 键带内容哈希且不可变，读到旧值也只会是同一份字节或
    暂时读不到，不会读到别人的照片。暂时读不到时接口返回
    409，调用方重试，不返回错数据。
  - 每次下载先查 DO 里的状态，读完对象返回前再复查一次。
    请求一进终态，新下载被状态门控拒绝；复查时终态已提交
    的在途下载也会被拒，哪怕 KV 删除还在向其他边缘位置
    传播（官方口径最长约 60 秒）。复查之后才提交的取消/ack
    拦不住这一次已读到字节的下载，这是已知残余窗口：它只
    影响取消/ack 提交前已开始、且持有有效令牌的那一次下载，
    不产生新的下载入口；删除与过期兜底照常执行。
  - 删除后适配层用 `list` 核对本位置已看不到该键；还看得
    到就抛错，对象进 `pending_deletes` 由定时清扫重试，
    不把没发生的删除报成已删除。这个核对只能证明删除已
    落地，不能证明全球每个位置都已看不到，所以文案口径
    仍以契约第 6 节审计记录为准。
  - 每个对象还带 KV 过期兜底：输入照片 8 天、结果图 4 天，
    分别比排队过期 7 天、结果保留 3 天多一天。显式删除和
    清扫重试是主机制，过期只是所有删除都失败时的地板，
    保证照片不会无限期滞留。
  - 免费额度（契约第 9.1 节官方口径）：KV 写、删、列各
    1,000 次/天，读 100,000 次/天，存 1 GB；同一键最多
    每秒写一次。单请求最多约 7 次写、7 次删加 7 次删除
    核对列举，按每月 40 次估算远未触顶；同秒内同内容
    重复上传可能撞同一键每秒一写被 KV 拒绝，靠 App 重试
    退避覆盖。超额是硬停不是计费爬坡：操作报错，App 退回
    手动队列，不自动转付费。
- DO 免费额度（契约第 9.1 节）：SQLite 后端可用，请求
  100,000 次/天，行读写和存储量按本队列量级远未触顶。

### 备选：D1 加 R2（保留不删）

- 元数据：D1，绑定名 `DB`，表结构见 `schema.sql`
  （`tryon_requests` 含 `claim_id` 列，另有 `pending_deletes` 表），
  原子性口径同上，条件更新是同一批 SQL。
- 照片对象：R2，绑定名 `BUCKET`，键形同上，私有存储。
- 启用 R2 预计要先绑付款方式（契约第 9.1 节推断，未实测），
  这正是先验证 DO 加 KV 的原因。没有用户明确批准不绑卡、
  不启用 R2。

### Supabase（线 A 新增，未部署）

- 适配 `src/supabase.js`：PostgREST 加 Storage REST，
  `service_role` 只走 Worker 密钥 `SUPABASE_SERVICE_ROLE_KEY`，
  地址走 `SUPABASE_URL`。两个都配时优先于 DO 加 KV，只配一个
  直接 500 失败关闭，不静默回退别的适配。切换适配只许在队列
  为空时做，口径同下。
- 客户端不是通用代理：可读表、RPC 函数名、对象路径全部写死
  白名单，调用方点不了任意表、字段、函数和路径。建请求、领取、
  状态转移、同意、用量预留、标记创建与撤销都走 SQL RPC 原子
  执行，状态转移表在 SQL 里强制，终态无出边。
- 表与桶定义在 `supabase/schema.sql`（未执行）：`tryon_jobs`、
  `pending_deletes`（删除 outbox，带尝试次数、退避重试和完成
  时间）、`photo_markers`、`tryon_consents`、`tryon_audit`
  （只留动作、请求 id、时间，30 天清）、`tryon_usage_daily`。
  全部启用 RLS 且不建任何 anon/authenticated 策略，权限全部
  撤销；私有桶 `tryon-private` 无公开策略，不发公开链接和
  长期签名链接。`service_role` 本身绕过 RLS，所以 Worker 侧
  显式路由与字段白名单是第一道墙，RLS 全锁是第二道。
- 服务端同意：Supabase 生产接线默认要求（`REQUIRE_SERVER_CONSENT`
  未设时开启，设 `0` 是演示图试跑的显式退出）。同意按设备
  哈希加作用域登记，`queue` 与标记的人物、单品两个命名空间
  分开，文案版本对不上拒绝；撤回立即阻止新上传、取消在途
  请求、删标记缓存。建请求与建标记在存储层同事务复核同意
  （Supabase RPC 锁同意行、内存实现同步临界区），撤回与新建
  竞态不留活记录；同意登记与撤回带请求起始时间，旧登记不能
  覆盖已生效的撤回、旧撤回不能覆盖更新的登记（回 409
  `consent_stale`），无记录先撤回会留墓碑挡旧登记。终态
  （撤销取消、取消、ack、失败、过期）在同一转移里清掉
  note、搭配 id、照片哈希、标记引用、设备哈希与同意版本，
  只留照片张数等状态信息；设备标识哈希保留作终态查状态、
  ack、取消的归属绑定依据（它只是随机标识的哈希）。
- 超额硬停：每日任务数与字节数上限（`MAX_JOBS_PER_DAY` 默认
  20、`MAX_BYTES_PER_DAY` 默认 200MB，部署时按实际配额复核后
  设在平台额度之下）。三套生产存储（Supabase、DO 加 KV、
  D1 加 R2）都在共享存储里原子预留后才写对象；存储缺原子
  预留或设备凭据能力时直接 503 拒绝写入，不退化为单实例
  软计数。计数口径：新建请求计 1 个任务加内联照片字节
  （标记引用字节已在标记上传时计过，不重复计）；标记上传计
  照片字节，已活跃同内容幂等重传不写新对象不计数；结果
  回传计结果字节；已存请求/结果的幂等重试不重复计数；
  取消、ack、失败、领取、登记、同意不计用量。超额返回 503
  退手动队列，不自动转付费。`QUEUE_KILL_SWITCH=1`
  一键暂停新建、领取和回传，取消、ack、下载仍可用，照片
  随时能撤回；已领取请求的续租也放行，暂停不把正在生成的
  单晾到租约过期回队或失败（#444）。限流按角色加路由类加设备三桶，429 带
  `Retry-After`；设备可按哈希吊销（`REVOKED_DEVICE_HASHES`）。
- 照片标记缓存默认关（`MARKER_CACHE_ENABLED=1` 才开），细则
  见下节与 `docs/TRYON-SUPABASE-MARKER.md`。

### 照片标记缓存（可选，默认关）

重复试穿只传标记清单不重传照片：App 为每个照片版本生成随机
不透明标记 `mk_...`，哈希只做完整性校验不当凭证。首次试穿时
按需上传选中的照片建缓存（不预上传整个衣橱），后续请求在
`meta.photos` 里用 `markerId` 引用，服务端逐项核对归属设备、
角色、哈希、有效期和对应命名空间同意，缺失与他人标记同形
返回不泄露存在性。人物照与单品图分开命名空间、分开同意。
TTL 默认 7 天且硬上限 7 天（`MARKER_TTL_DAYS` 只能调小），
不因取图续期。回传结果只解除请求引用不删缓存对象；撤回
同意、撤销标记、换图删图、TTL 到期由清扫删对象，被在途
请求引用的标记先失效、请求结束后补删。过期与撤销先写
删除 outbox 并保留标记行，对象确认删掉后才删标记行与
元数据，删除失败靠清扫重试，不先删行留孤儿对象；关掉
缓存开关后单个标记撤销照常可用，删除不被开关挡。结果图不做缓存复用，
跨设备不继承缓存授权。DO 加 KV 与 D1 加 R2 适配支持设备凭据、每日硬停、原子领取
与删除 outbox 领取，但不支持标记与服务端同意：启用标记或
强制服务端同意时在那两套上直接 503 失败关闭，不静默降级。
生产路径以 Supabase 为准。删除 outbox 带原子领取与租约令牌，
旧清扫者不能完成新入队的同路径删除；对象路径带每次上传的
随机代次后缀，永不复用。同意撤回若墓碑已写但清理未确认，
返回 503 `cleanup_pending`，App 保留待撤回记录重试，全部
确认才回 200。标记缓存 TTL 是缓存对象自己的 7 天上限，与
请求照片的保留口径相互独立：请求终态删请求照片不删缓存，
缓存到期不影响已建请求。
App 已按本接口对齐：标记 `mk_` 加 32 位十六进制、设备标识
`dev_` 加 32 位十六进制（本机生成不进备份）、同意分次登记
（queue v1、marker_person/marker_item v2）、清单核对回
hits/missing、缺失逐张补传（文件字段 `photo`，回 ISO
`expiresAt`）、逐个撤销（`deletionPending` 待补删、404 按
已删确认）、建请求 meta 带 `deviceId`、`consentVersion`、
`schemaVersion` 2 与 `markerId`。私有桶 `tryon-private` 已于
2026-12-20 建好确认非公开；表与 RPC 未执行、Worker 未部署，
`SUPABASE_SERVICE_ROLE_KEY` 须人工直接填进 Worker 密钥。

- 测试用内存实现（`MemoryStore`），领取和建请求在同步
  临界区内完成，同样保证只有一个成功；同意、标记、用量、
  审计的扩展面与 Supabase 适配同形，本地可测。

**未验证：** DO/KV 和 D1/R2 两套适配都只用假对象单测过
（DO 的假存储底层是真 SQLite 引擎，跑的是同一批 SQL），
没有在真实 Cloudflare 账号上部署验证：DO 迁移、KV 最终
一致的实际传播、超额报错形状、电信网络到部署地址的
可达性都没有测。部署后必须先用演示图跑完整链路并逐项
核对删除（输入、结果、取消、失败、过期），再谈给朋友
启用。朋友知情同意未确认前不启用上传（#261 硬限制）。

## 本地测试

零依赖，Node 24 直接跑：

```sh
cd workers/tryon-queue
node --test
```

共 163 个测试。覆盖 #263 八个用例中的前七个（正常链路删对象、鉴权越权、
状态冲突、幂等、取消/失败/过期/ack 删除与清扫、超大/
非图片/张数/限流、领取超时恢复）、领取代次隔离（旧
`claimId` 全 409、新 `claimId` 成功）、删除失败追踪清扫
（冲突孤儿、写一半、记录写失败、ack）、无 `Content-Length`
超限请求体 413、清扫排序轮转，加存储适配层单测。DO 加 KV
适配另有 `test/do-kv-store.test.js`：假 DO 底层跑真 SQLite，
覆盖建请求冲突不覆盖、并发双领取只胜一个、领取守卫、
队列与清扫排序、pending_deletes 轮转、KV 内容类型与过期
兜底、25 MiB 拒绝、删除未可见抛错进清扫重试、绑定选择
失败关闭，和 DO 加 KV 上的完整链路删对象。Supabase 适配另有
`test/supabase-store.test.js`（假 fetch 断言白名单 URL、RPC、
存储路径拒绝、密钥不进 URL 与错误信息、半配置失败关闭、
schema.sql 的 RLS 全锁与状态表静态断言）和
`test/marker-consent.test.js`（标记默认关、同意分命名空间、
清单命中缺失、复用不重传、TTL 上限与清扫、撤回取消删缓存、
熔断开关与每日硬停、作用域令牌与轮换、路由白名单、每单
secret、ack 哈希、撤回竞态与旧登记覆盖、过期 outbox、
撤销元数据清理）、租约硬化（`test/lease-hardening.test.js`：
续租、claim-next、领取上限）和有活推送
（`test/notify.test.js`：事件载荷三字段、序号递增、连接上限、
心跳与 Alarm 清理、鉴权作用域、默认关、建单与回队触发、
熔断不发、领取耗尽不发）和配置兑换码
（`test/config-codes.test.js`：主令牌申请、作用域 403、服务端
验签与共享向量、同幂等键重试窗、过期与撤销、同形 404、限速
分桶与额度重置、并发单成功、库中无明文、公开路由边界、
body 上限与重复字段、密钥轮换、Supabase RPC 形态与 schema
静态断言）。第八个用例
（免费额度口径）归 #262，本目录只引用其官方口径。

## 部署（未来步骤，本次未执行）

前置条件全部满足才许部署：域名（`workers.dev` 子域还是
自定义域名）经用户裁决、用户明确批准部署。存储已裁决先
验证 DO 加 KV，不绑卡；未批准不绑卡、不升级付费档、不
启用 R2。

1. 复制 `wrangler.toml.example` 为 `wrangler.toml`。
   `wrangler.toml` 已在 `.gitignore` 内，不进仓库。
2. 创建 KV 命名空间并把 id 填进 `wrangler.toml` 的
   `PHOTOS` 绑定：`wrangler kv namespace create PHOTOS`。
   DO 不需要预先创建，首次 `wrangler deploy` 时按
   `new_sqlite_classes` 迁移创建，表由 DO 自己建。
   （备选 D1 加 R2 路径：创建 D1 数据库和 R2 桶，执行
   `schema.sql` 建表，桶保持私有，不开公开访问和公开
   域名；启用前先取得绑卡批准。）
3. 设置密钥（两个令牌必须不同，随机生成，不进聊天记录
   和 Issue）：

   ```sh
   wrangler secret put APP_TOKEN
   wrangler secret put OPERATOR_TOKEN
   ```

4. `wrangler deploy` 后用演示图跑完整链路：上传、领取、
   回传、下载、ack，并逐项核对对象已删除；再测取消、
   失败、过期三条删除路径。记录部署地址、日期和验证
   方法回 #263。
5. App 侧地址和令牌注入按 #264 的方案走，不写死在
   App 源码里。

## 轮换令牌

1. 生成新令牌，先在 App 或旁聊侧准备好切换。
2. `wrangler secret put APP_TOKEN`（或 `OPERATOR_TOKEN`）
   写入新值，旧令牌立即失效。
3. 用新令牌跑一次查状态确认可用，再更新持有方配置。
   怀疑泄露时先轮换再排查，排队中的请求不受影响，
   照片不因轮换丢失。

## 停用退回手动

任一方式都能停，停后 App 退回现有手动分享和手动导入：

- 快停：轮换两个令牌为随机值且不分发，队列立即无人
  能调用；已有照片等过期清扫或手动删 KV 对象。
- 彻底停：`wrangler delete` 删除 Worker，再删 KV 命名
  空间内全部对象，核对为空；DO 记录随 Worker 删除一并
  清理前先确认没有在途请求。（备选路径同理删 R2 桶内
  全部对象和 D1 表数据。）
- 停用后在 #261 记录停用日期和删除核对结果。

## 配置码失效排查（#680）

码失效时按固定顺序查，不再排除法猜：

1. 签发台账：`tryon_config_code_events` 里 `event_type='issued'`
   的行确认这对码的 record_id 与签发时间，截止时间用
   `record_id = tryon_config_codes.id` 关联码表查
   `expires_at_ms`（事件行本身不存截止时间）；同表
   `event_type='revoked'` 行说明旧对被哪次重签撤销。
2. 状态查询：主令牌调 `POST /v1/operator/config-codes/status`
   （`{"kind":"short"|"qr","code":"..."}`），回
   active/redeemed/revoked/expired/not_found 与
   createdAt/expiresAt/redeemedAt/revokedAt/redeemCount。
   只读不兑换，不回配置；App 与作用域令牌 403，防枚举。
3. 兑换日志：同表 `event_type='redeem_attempt'` 行按时间看
   每次尝试的结果与失败分类（wrong_code/expired/revoked/
   already_redeemed/wrong_idempotency/rate_limited）。

事件表只存 record_id、kind、结果与分类，不存明文码、配置
或客户端 IP；RLS 全锁、只授 service_role。对外兑换失败
仍统一同形 404，分类只进日志与 operator 查询。
部署注意：新 schema（事件表加新 RPC）须与 Worker 同批
上线，旧 schema 上 status 接口回 503 失败关闭。
