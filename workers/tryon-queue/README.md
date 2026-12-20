# 试穿半自动队列 Workers 服务（#261 / #263）

> **未部署。** 没有绑定域名，没有创建 D1/R2，没有绑卡，没有产生费用。
> 契约以 #262 为准（`docs/TRYON-SEMI-AUTO-QUEUE.md` 由契约线并行编写）；
> 本目录实现与 #262 不一致时，改本目录，不改契约口径。
> Workers 免费额度口径由 #262 复核官方文档后定版，本目录不写额度数字，
> 也不承诺免费。超额行为按 #262 契约执行，不自动转付费。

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
| POST | `/v1/operator/requests/:id/claim` | 旁聊 | 原子领取，租约 2 小时，响应带本次 `claimId` |
| GET | `/v1/operator/requests/:id/inputs/:index` | 旁聊 | 下载输入照片，仅 `claimed`，请求头 `x-claim-id` 必须与本次领取一致 |
| POST | `/v1/operator/requests/:id/result` | 旁聊 | multipart 回传结果图（字段 `result`、`claimId`，可选 `sha256`） |
| POST | `/v1/operator/requests/:id/fail` | 旁聊 | JSON `{"reason": "...", "claimId": "..."}` 标记失败，删全部照片 |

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

## 限额与过期

- 最多 6 张照片，单图 5MB，总量 15MB，结果图 8MB。请求体另有
  总上限：建请求约 16MB、回传结果约 9MB，在解析表单之前按
  实际流式读到的字节数有界读取，超限直接 413 且不落存储；
  不看 `Content-Length`（缺失、写小、写大都不影响判定）。
- 只接受 webp/jpeg/png，按文件头校验，声明类型与文件头
  不一致也拒绝。拒绝的上传不落任何存储。
- 领取租约 2 小时，超时未回传回到 `queued`，照片不删。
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

- 元数据：D1，绑定名 `DB`，表结构见 `schema.sql`
  （`tryon_requests` 含 `claim_id` 列，另有 `pending_deletes` 表）。
  领取原子性靠条件更新
  `UPDATE ... WHERE id = ? AND status IN ('queued')`，
  两个领取同时到达只有一个能改到行；回传和失败的条件更新
  还同时带 `claim_id = ? AND lease_expires_at > ?`，旧领取者
  在竞态窗口里也推进不了。
- 照片对象：R2，绑定名 `BUCKET`，键形如
  `requests/<id>/inputs/<index>-<sha256>`、
  `requests/<id>/result-<sha256>`，私有存储，不开公开访问。
- 测试用内存实现（`MemoryStore`），领取和建请求在同步
  临界区内完成，同样保证只有一个成功。
- 绑定缺失时 Worker 直接 500 失败关闭，不回退内存存储，
  避免照片静默丢失、删除保证失效。

**未验证：** D1/R2 适配层只用假对象单测过 SQL 形状和绑定
用法，没有在真实 Cloudflare 账号上部署验证；电信网络到
部署地址的可达性也没有测。部署后必须先用演示图跑完整
链路并核对删除，再谈给朋友启用。朋友知情同意未确认前
不启用上传（#261 硬限制）。

## 本地测试

零依赖，Node 24 直接跑：

```sh
cd workers/tryon-queue
node --test
```

覆盖 #263 八个用例中的前七个（正常链路删对象、鉴权越权、
状态冲突、幂等、取消/失败/过期/ack 删除与清扫、超大/
非图片/张数/限流、领取超时恢复）、领取代次隔离（旧
`claimId` 全 409、新 `claimId` 成功）、删除失败追踪清扫
（冲突孤儿、写一半、记录写失败、ack）、无 `Content-Length`
超限请求体 413、清扫排序轮转，加存储适配层单测。
第八个用例（免费额度口径）归 #262，本目录不下结论。

## 部署（未来步骤，本次未执行）

前置条件全部满足才许部署：#262 契约与成本定版、域名
（`workers.dev` 子域还是自定义域名）经用户裁决、用户
明确批准部署。未批准不绑卡、不升级付费档。

1. 复制 `wrangler.toml.example` 为 `wrangler.toml`，填真实
   D1 数据库 id。`wrangler.toml` 已在 `.gitignore` 内，
   不进仓库。
2. 创建 D1 数据库和 R2 桶，执行 `schema.sql` 建表。
   R2 桶保持私有，不开公开访问和公开域名。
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
  能调用；已有照片等过期清扫或手动删桶内对象。
- 彻底停：`wrangler delete` 删除 Worker，再删 R2 桶内
  全部对象和 D1 表数据，核对桶为空。
- 停用后在 #261 记录停用日期和删除核对结果。
