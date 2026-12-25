# Muse 结果包导入契约（Issue #218，父 #198；v2 多图 Issue #271，父 #268）

日期：2026-12-19，v2 修订 2026-12-20。用户裁决：季节四类、整包拒绝、置信门槛 0.9/0.7、
签名只作完整性校验加来源标记。本文件是产包方与 App 解析方的共同契约，
后续子项 #219 包解析校验、#220 待确认数据接入、#221 待确认界面、
#222 入口接线都以本文件为准。标签词表以 docs/TAG-PARAMS-SPEC.md 为准，
本文件不另造词表。

## 总原则

- 朋友把衣服照片发给 Muse 打标签，Muse 输出一个 `.wenwen-muse` 结果包，
  朋友在 App 录入页选这个文件导入。Workers 自动化不做，先手动桥接。
- 导入结果一律进待确认，高置信也不直接进衣橱。朋友核对确认后才入库。
- 校验先行、整包拒绝：包级校验有任何一项不过，整包拒绝，
  数据库和已有照片零改动，不做部分成功。普通照片压缩包的坏图跳过
  口径不变，只适用于照片包，不适用于结果包。理由是标签和照片配套，
  缺一张就对不上号，部分导入会让朋友分不清哪件没进来。
- 签名只证完整性、只标来源，不证标签正确，也不证签发方身份。
  界面文案只能写来源标记，不能写已验证来源。真正的信任靠全部进
  待确认由朋友核对。以后要做真签名，升 formatVersion 再定，
  不在本版偷偷加公钥。
- 减法口径不回滚：包里不许出现尺码、身高、体重、存放位置、
  衣服状态、上次穿、穿过几次、利用率、品牌、面料成分猜测。
  出现这些字段按未知字段忽略，不入库、不展示。
- 朋友改过的值（含主动清空）优先级最高。重新导入同包或同照片，
  不许覆盖朋友改过的字段。身份层三键 category、name、seasons
  的朋友修改标记存在参数来源表里，与参数字段同一套键。
  朋友在待确认里改的封面同样记 USER 来源，重导同包与旧页面快照
  都不许把封面改回去（Issue #271）。

## 包结构

`.wenwen-muse` 是 ZIP 容器，条目固定五类，多一个少一个都整包拒绝：

| 条目 | 内容 |
|---|---|
| manifest.json | 包元信息，见下 |
| labels.json | 逐件标签，见下 |
| checksums.json | 逐文件 SHA-256 |
| signature.json | 完整性校验值加来源标记 |
| photos/&lt;id&gt;-NN.&lt;ext&gt; | v2 逐件角度图，NN 两位数字，一件 1 到 9 张 |
| photos/&lt;id&gt;.&lt;ext&gt; | v1 逐件单图，文件名就是单品 id（兼容旧包） |

- 照片扩展名只收 jpg、jpeg、png、webp、heic、heif，小写。
  扩展名和文件头魔数必须一致，解析方按魔数验，不信扩展名。
- 条目名只允许上表形态：不许绝对路径、不许 `..`、不许反斜杠、
  不许目录条目以外的隐藏文件和 `__MACOSX`、不许符号链接条目、
  不许重名条目。路径规范化后与原名不一致的整包拒绝。
- 限额按实际解压字节算，不信任 ZIP 目录声明大小：单品最多 100 件，
  每件最多 9 张照片，全包照片最多 300 张，条目最多 304 个
  （300 张照片加 4 个 JSON；v1 照片数仍须等于件数），
  单图最多 25MB，解压累计最多 300MB，
  单个 JSON 最多 2MB，压缩包文件本身最多 128MB。任一超限整包拒绝
  并明示原因，不截断导入。解析方必须流式解压、边解压边计数，
  超限立即终止，不许先完整解压再计数；ZIP64 条目和声明大小溢出
  按整包拒绝处理，不做兼容猜测。
- 选错入口先识别后指引（Issue #566）：条目上限检查之前统一包嗅探
  （manifest 的 backupFormatVersion 或 data/items.json 认备份包，
  manifest format wenwen-muse-import 或 labels.json 加 signature.json
  认标签包；判定只看内容不看扩展名）。备份包误入标签包入口明示
  「这是备份包」并指引设置到备份与恢复到从备份恢复，不先报文件太多；
  标签包误入备份恢复入口明示「这是 Muse 标签包」并指引加号抽屉。
  两侧标记都有的混合包与认不出的损坏包不定性，交原校验整包拒绝，
  拒绝零副作用不留半导入。
- 照片先落本地三档 WebP（主图 1600、列表 600、缩略 200），
  重编码天然去掉 EXIF。产包方必须先去 EXIF 再打包；
  解析方暂存目录只放 App 私有目录，导入完成、拒绝或取消后
  立即删除暂存包和解压临时文件，日志不许记录照片路径以外的
  EXIF 内容。包里只含衣服照片和标签，不含人物信息字段。

## manifest.json

必填字段：

| 字段 | 类型 | 口径 |
|---|---|---|
| format | string | 固定 `wenwen-muse-import`，不符整包拒绝 |
| formatVersion | int | 1 为单图旧包，2 为多图包。大于 2 整包拒绝并提示升级 App |
| packageId | string | UUID，产包方生成。同包重复导入靠它判重 |
| createdAt | string | ISO 8601 带时区，如 `2026-12-19T22:00:00+08:00` |
| producer | object | `name` 固定 `muse`，`version` 产包工具版本字符串 |
| itemCount | int | 与 labels.json 的 items 长度一致；v1 还须与照片数一致，v2 照片总数另受 300 张限额 |
| tagSchemaVersion | int | 标签参数结构版本，本版为 1。大于 1 整包拒绝 |

可选字段：modelVersion、promptVersion，字符串，入库作质量层记录。
未知顶层字段忽略，为小版本向前兼容留口；已知字段类型不对整包拒绝。

## labels.json

顶层只有 `items` 数组，多出顶层字段或单品多出字段整包拒绝，长度等于 manifest 的 itemCount，1 到 100 件。
每件字段：

| 字段 | 必填 | 口径 |
|---|---|---|
| id | 是 | 包内唯一，`[A-Za-z0-9_-]{1,64}`，照片文件名与它一致 |
| photos | v2 是 | 角度图数组 1 到 9 项，见下；v1 改用单 `photo` 字段 |
| name | 是 | 名称，1 到 30 字，自由文本 |
| category | 是 | 八类枚举键，见词表映射 |
| seasons | 是 | 季节枚举键数组，1 到 4 个，不重复 |
| params | 否 | 结构化参数对象，字段键见词表映射，可缺省为空对象 |
| confidence | 否 | 字段键到 0 到 1 的置信度，见置信度语义 |

- 必填缺失、类型不对、id 重复、照片指向不存在的条目、
  照片条目没有对应引用，任一出现整包拒绝。
- v2 每件 `photos` 数组每项字段：`file` 必填，固定
  `photos/<id>-NN.<ext>` 形态（NN 两位数字），与包内实际条目
  一一对应，不许两项引用同一条目；`sortOrder` 必填整数
  0 到 9999，同件不许重复；`isCover` 必填布尔，每件恰好一个
  true，没有封面或两个封面都整包拒绝，不猜首图；`caption`
  可选角度说明，1 到 30 字，空字符串与 null 拒绝；`kind`
  可选，取值 FLAT 平面图、WORN 上身图、DETAIL 细节图、
  UNKNOWN 未知，缺省 UNKNOWN，未知枚举整包拒绝。photos 项
  出现未知字段整包拒绝。同件两张照片字节相同整包拒绝；
  跨件共用同一张角度图允许，文件只存一份。
- v1 包继续按旧契约导入：每件单 `photo` 字段
  `photos/<id>.<ext>`，转成一张封面照片。v2 包写 `photo`、
  v1 包写 `photos` 都整包拒绝，两种口径不混。
- seasons 只收四类 SPRING、SUMMER、AUTUMN、WINTER（用户裁决）。
  四季都能穿的衣服产包方写全四类，不写 ALL_SEASON；
  包里出现 ALL_SEASON 按未知枚举整包拒绝。代码里 Season 枚举
  保留 ALL_SEASON 是历史存量，不等于结果包可以写。
- params 里未知字段键忽略并计数提示，不整包拒绝；
  已知字段的值是未知枚举键，整包拒绝。理由是未知字段多半是
  新版本多给了信息，忽略无害；枚举值对不上词表说明产包口径
  已经漂移，猜映射会把标签打错。
- params 各字段取值、上限、多选去重口径与 TAG-PARAMS-SPEC 一致：
  辅色最多 3 个、细节最多 5 个、质感最多 3 个、风格最多 3 个、
  场合最多 3 个、穿法提示最多 2 条每条最长 30 字、
  保暖度和正式度 1 到 5、温度区间下限不大于上限。
  超上限或越界整包拒绝，不截断、不修正，产包方改好再发。

## 词表映射

包里一律写英文稳定键，与代码枚举名和参数字段键完全一致，
界面显示中文。产包方不许写中文值、不许自造近义词，选不准就留空。

- category：TOP 上衣、BOTTOM 下装、DRESS 连衣裙、OUTERWEAR 外套、
  SHOES 鞋、BAG 包、ACCESSORY 配饰、OTHER 其他。
- seasons：SPRING 春、SUMMER 夏、AUTUMN 秋、WINTER 冬。
- params 字段键与取值枚举以 ItemTagParams.kt 为准，字段清单：
  subcategory、secondaryColors、colorFamily、lightness、temperature、
  saturation、pattern、patternIntensity、silhouette、length、
  sleeveLength、sleeveShape、neckline、waistline、bottomShape、
  closure、details、shoeShape、bagShape、bagSize、materialLook、
  texture、thickness、warmth、sheerness、tempRange、traits、
  styleTags、occasions、formality、prominence、layerRoles、
  canLayerInner、canLayerOuter、pairsWithBottom、pairsWithTopLength、
  pairsWithShoes、conflictPatterns、conflictColorFamilies、
  needsWaistDefinition、stylingTips。
- subcategory 必须属于该件 category 的分组，跨组整包拒绝。
- secondaryColors 每项是 name 加 hex，hex 形如 `#RRGGBB`，
  name 最长 12 字。tempRange 是 minC、maxC 两个整数。
  canLayerInner、canLayerOuter、needsWaistDefinition 是三态：
  true、false 或不写该字段表示未知，不许写 null 冒充。
- 质量层字段 confidence、uncertainFields、source、modelVersion、
  promptVersion、photoHash、lastRecognizedAt、lastUserEditedAt
  不许出现在 params 里，出现按未知字段忽略。来源和时间由 App 入库时写。

## 参数适用表（方案 A，Issue #239）

params 字段不是每个品类都能填，分两层，口径不能混写：

- 硬禁填（✕）：解析器明文校验（MusePackageParser applicability，
  共 12 个字段，另加 subcategory 跨组），填了整包拒绝、一件不导入。
  sleeveLength、sleeveShape、neckline、closure 只许
  TOP/DRESS/OUTERWEAR；waistline 只许 BOTTOM/DRESS；
  bottomShape 只许 BOTTOM；shoeShape 只许 SHOES；
  bagShape、bagSize 只许 BAG；sheerness 只许
  TOP/BOTTOM/DRESS/OUTERWEAR；pairsWithBottom 只许
  TOP/DRESS/OUTERWEAR；pairsWithTopLength 只许 BOTTOM/DRESS；
  subcategory 必须属于本件 category 分组，跨组整包拒绝。
- 软禁填（—）：TAG-PARAMS-SPEC 标注适用服装或语义不成立，
  解析器当前不拦、不会整包拒绝，但会污染待确认与推荐，
  产包方不填。文档与提示词不许把软禁写成整包拒绝。
- 许填（✓）：可填，看不准仍留空，既有口径不变。

下表覆盖全部 41 个 params 字段。列依次为 TOP 上衣、BOTTOM 下装、
DRESS 连衣裙、OUTERWEAR 外套、SHOES 鞋、BAG 包、ACCESSORY 配饰、
OTHER 其他。

| 字段 | TOP | BOTTOM | DRESS | OUTERWEAR | SHOES | BAG | ACCESSORY | OTHER |
|---|---|---|---|---|---|---|---|---|
| subcategory（同组） | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| secondaryColors | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| colorFamily | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| lightness | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| temperature | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| saturation | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| pattern | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| patternIntensity | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| silhouette | ✓ | ✓ | ✓ | ✓ | — | — | — | — |
| length | ✓ | ✓ | ✓ | ✓ | — | — | — | — |
| sleeveLength | ✓ | ✕ | ✓ | ✓ | ✕ | ✕ | ✕ | ✕ |
| sleeveShape | ✓ | ✕ | ✓ | ✓ | ✕ | ✕ | ✕ | ✕ |
| neckline | ✓ | ✕ | ✓ | ✓ | ✕ | ✕ | ✕ | ✕ |
| waistline | ✕ | ✓ | ✓ | ✕ | ✕ | ✕ | ✕ | ✕ |
| bottomShape | ✕ | ✓ | ✕ | ✕ | ✕ | ✕ | ✕ | ✕ |
| closure | ✓ | ✕ | ✓ | ✓ | ✕ | ✕ | ✕ | ✕ |
| details | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| shoeShape | ✕ | ✕ | ✕ | ✕ | ✓ | ✕ | ✕ | ✕ |
| bagShape | ✕ | ✕ | ✕ | ✕ | ✕ | ✓ | ✕ | ✕ |
| bagSize | ✕ | ✕ | ✕ | ✕ | ✕ | ✓ | ✕ | ✕ |
| materialLook | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| texture | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| thickness | ✓ | ✓ | ✓ | ✓ | ✓ | — | ✓ | — |
| warmth | ✓ | ✓ | ✓ | ✓ | ✓ | — | ✓ | — |
| sheerness | ✓ | ✓ | ✓ | ✓ | ✕ | ✕ | ✕ | ✕ |
| tempRange | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| traits | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| styleTags | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| occasions | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| formality | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| prominence | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| layerRoles | ✓ | ✓ | ✓ | ✓ | — | — | — | — |
| canLayerInner | ✓ | — | ✓ | ✓ | — | — | — | — |
| canLayerOuter | ✓ | — | ✓ | ✓ | — | — | — | — |
| pairsWithBottom | ✓ | ✕ | ✓ | ✓ | ✕ | ✕ | ✕ | ✕ |
| pairsWithTopLength | ✕ | ✓ | ✓ | ✕ | ✕ | ✕ | ✕ | ✕ |
| pairsWithShoes | ✓ | ✓ | ✓ | ✓ | — | ✓ | ✓ | — |
| conflictPatterns | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| conflictColorFamilies | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| needsWaistDefinition | ✓ | ✓ | ✓ | — | — | — | — | — |
| stylingTips | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |

## 置信度语义

- confidence 的键是字段键，含身份层三键 category、name、seasons
  和 params 里出现的每个字段键。值 0 到 1，越界整包拒绝。
- 字段有值但没给置信度，按 0.5 处理，即落入拿不准档标请核对，
  不整包拒绝。产包方应逐字段给置信度，缺省只是兜底。
- 三档处理（用户裁决门槛 0.9 与 0.7）：
  - 大于等于 0.9：预填，不标警告，仍在待确认里等朋友确认。
  - 0.7 到 0.9 之间：预填，标请核对文字并高亮，
    进待确认的低置信筛选。
  - 小于 0.7：不预填。身份层字段在待确认里留空等朋友手填，
    包里的猜测值只作建议展示，不直接填入；参数字段留空标请核对。
    这一档的件在待确认列表置顶。
- 置信度是产包方的自报值，App 不拿它当准确率承诺，
  界面不展示百分比数字，只展示请核对与否。准确率靠朋友真实照片
  一批手动验证后再校准门槛，校准改门槛要登记 SPEC-CHANGELOG。

## checksums.json 与 signature.json

- checksums.json：`algorithm` 固定 `sha256`，`files` 是
  条目名到小写十六进制 SHA-256 的映射，覆盖 manifest.json、
  labels.json 和每张照片，不含 checksums.json 与 signature.json 自身。
  覆盖不全、多出条目、任一哈希对不上，整包拒绝。
- signature.json 字段：`algorithm` 固定 `sha256-integrity`，
  `source` 固定 `muse`，`packageId` 与 manifest 一致，
  `checksumsSha256` 是 checksums.json 原始字节的 SHA-256，
  `createdAt` 与 manifest 的 createdAt 字符串逐字相等。任一对不上整包拒绝。
- 这一层只防传输损坏和随手改包，不防伪造。任何人都能算哈希
  重打一个包，所以 App 不许把通过校验说成来源可信，
  待确认里照常逐件核对。私钥、公钥、密钥 ID 本版都没有，
  不许在包里放密钥材料，出现按未知字段忽略。

## 判重与幂等

导入状态按 packageId 持久化，四态：started 已开始未完成、
partial 部分件已落待确认、completed 全部处理完、
rejected 整包校验拒绝。状态记录同时持久化包内容身份，
即 signature.json 里的 checksumsSha256；状态与每件处理结果
同事务落盘，先写状态再处理下一件，不许只记内存。
同 packageId 再次导入时先比内容身份：一致才按状态续上或
返回上次汇总；不一致说明同号不同包，整包拒绝并提示
产包方换新 packageId 重新出包，不许把新旧两包的件混在一起。
rejected 记录不比内容身份，改好内容同号重试照常整包校验。

- 无记录：校验整包，通过后记 started，逐件落待确认，
  每件成功更新 partial，全部处理完记 completed。
  校验不过记 rejected，零副作用；同包改好内容 packageId 不变
  也可重新校验，rejected 不锁死重试。
- started 或 partial 时进程被杀：重新导入同包先整包校验，
  再按每件记录续上未处理件，已落待确认的件不重复建。
- completed：提示已导入，不重复建待确认件，直接返回上次汇总。
- 判重优先级：先 packageId 状态，再逐件照片哈希。
  completed 的包不再逐件判重；partial 续导入时，
  未处理件仍走照片哈希判重。
- 封面照片原始字节 SHA-256 已在衣橱、待确认队列或录入草稿里：
  该件跳过并计数明示，其余件照常进待确认。判重只看封面，
  角度图与别件相同不跳整件。判重跳过不算整包拒绝，
  因为朋友重复发同一件衣服是正常操作。
- 包内两件封面字节相同：后一件按重复跳过计数，不整包拒绝。
- 待确认队列保存全部角度图与封面选择；确认入库单事务写单品与
  全部照片行，封面缓存与封面行一致。批量确认不改各件封面，
  整批撤销与删除撤销带照片组一起恢复。
- 单件落待确认失败（存储不足等）：该件不留半成品，
  状态停在 partial 并明示失败件，释放空间后重新导入同包续上。
- 朋友在待确认里改过的字段，重新导入同包不覆盖；
  批量处理跳过已手动改字段，批量操作可撤销。

## 机器可读定义与样例

- docs/schemas/muse-import-v2.schema.json 是 v2 契约的 JSON Schema
  （draft 2020-12），含 manifest、labels、checksums、signature
  四个定义；v1 包用 docs/schemas/muse-import-v1.schema.json。
  产包方出包前用它自检，解析方单测用它对样例。
  Schema 管结构和枚举，跨文件一致性（哈希、计数、id 对应）
  由解析方按本文件校验，Schema 表达不了的不假装能表达。
- docs/schemas/examples/ 下四个样例 JSON 是一件衣服两张角度图的
  v2 最小包说明，
  照片文件不入仓，样例数据不含朋友照片。样例里的哈希是占位值，
  不能直接打包导入，产包时按实际字节重算。

## 产包提示词要点（给朋友 Muse 的导出提示词同步口径）

产包提示词的独立版本化文件是 docs/prompts/muse-import-v1.md，
当前版本 muse-import@1.0.0，提示词正文、版本规则与 promptVersion 口径
以该文件为准。原先按本节临时生成的时间戳提示词不再作为规范真源。
本节只保留与契约绑定的要点摘要，与提示词文件不一致时以本文件契约和
适用矩阵为准，并登记 SPEC-CHANGELOG 同步修正。产包方按 v2 出包：

- 一件衣服的全部角度图都进 `photos` 数组，不许只挑一张；
  鞋子优先正面、侧面、鞋底、细节，衣服优先平铺、上身、侧面、
  拉开等角度，一件最多 9 张。
- 封面选最能认出单品的一张并写 `isCover: true`，其余写 false；
  鞋子优先俯视或侧面全貌，衣服优先平铺正面。
- `caption` 写角度（平铺正面、侧面、鞋底等，最长 30 字），
  `kind` 按 FLAT/WORN/DETAIL/UNKNOWN 写，看不准写 UNKNOWN。
- 文件名 `photos/<id>-01.<ext>` 起编号，`sortOrder` 从 0 起
  逐张递增不重复；出包前自检件数、图数、每件恰好一个封面、
  哈希与签名覆盖全部照片。

## 验收口径

- 契约可被独立实现：只读本文件和 Schema，就能产出合规包，
  也能写出解析校验，不需要再问字段含义。
- 后续子项单测须覆盖：缺必填、未知枚举、置信越界、季节五类写法、
  路径穿越、重名条目、哈希对不上、超限额、同包重导、同图判重、
  朋友改值不被覆盖。
- v2 单测须覆盖（Issue #271）：54 件 108 图量级一次解析、
  每件 9 张与总图 300 张边界、条目 304 边界、封面缺失与双封面、
  排序重复、caption 超长、kind 未知、重复引用、同件重复哈希、
  v1 兼容、多图进待确认落盘恢复、朋友改封面后重导不覆盖、
  确认入库全部照片行。
- 真机与朋友真实照片准确率未验前，不推朋友、不发版。
