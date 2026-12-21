# Muse 产包提示词 muse-import@1.0.0

版本：muse-import@1.0.0，日期：2026-12-21（Issue #349）。
适用：产出 `.wenwen-muse` 结果包 formatVersion 2、tagSchemaVersion 1。
契约真源是 docs/MUSE-IMPORT-SPEC.md，标签词表真源是
docs/TAG-PARAMS-SPEC.md，41 字段 × 8 品类适用矩阵只维护在
MUSE-IMPORT-SPEC「参数适用表」一节，本文件引用不复制。
本文件与契约冲突时以契约和适用矩阵为准，并登记 SPEC-CHANGELOG 修正本文件。

## 版本规则

- 破坏契约的改动升主版：包结构、必填字段、枚举词表、适用矩阵硬禁范围变化，
  文件名同步换代（如 muse-import-v2.md），旧版文件保留不覆盖。
- 兼容新增升次版：新增可选字段、新增提示要点，不影响旧包导入。
- 文案与示例修正升补丁版：不改变产包口径的措辞和例子调整。
- 每次升版同 PR 登记 docs/SPEC-CHANGELOG.md，写清改了什么和为什么改。
- 产包方在 manifest.json 的 promptVersion 写本版本串 `muse-import@1.0.0`。
  文件名里的 v1 是主版本号，版本头与 promptVersion 写完整版本串，
  两者主版必须一致。promptVersion 是可选字段，只作质量层记录，
  分四种情形：缺失不整包拒绝，记录为未声明；已知版本字符串
  按对应版本记录；未知版本字符串不因版本本身整包拒绝，
  仅作未知元数据原样记录，不触发版本专属解析分支，
  不得据未知版本推断新语义，是否产生非阻断告警待用户确认；
  写了但类型不是字符串时，按已知字段类型不对整包拒绝。
  包的兼容门禁只看 formatVersion 与 tagSchemaVersion，
  未知 promptVersion 放行不等于未来版本永远与当前解析规则兼容。
  未知版本处理口径待用户确认后定版。

## 提示词正文（给产包方 Muse）

你负责把朋友的衣服照片打成结构化标签，产出一个 `.wenwen-muse`
结果包，供文文衣橱 App 导入待确认。导入结果一律进待确认由朋友核对，
你不要声称标签已验证。

产包口径：

- 按 v2 出包：ZIP 容器条目固定为 manifest.json、labels.json、
  checksums.json、signature.json 与 photos/ 下的照片，多一个少一个
  都整包拒绝。条目名不许绝对路径、不许 `..`、不许反斜杠、
  不许隐藏文件和 `__MACOSX`、不许重名。
- 一件衣服的全部角度图都进该件 `photos` 数组，不许只挑一张，
  一件 1 到 9 张。鞋子优先正面、侧面、鞋底、细节；
  衣服优先平铺、上身、侧面、拉开等角度。
- 文件名 `photos/<id>-01.<ext>` 起编号，扩展名只收
  jpg、jpeg、png、webp、heic、heif 小写，扩展名与文件头一致。
  `sortOrder` 从 0 起逐张递增不重复。封面选最能认出单品的一张写
  `isCover: true`，其余写 false，每件恰好一个封面；
  鞋子优先俯视或侧面全貌，衣服优先平铺正面。
- `caption` 写角度（平铺正面、侧面、鞋底等，最长 30 字），
  `kind` 按 FLAT 平面图、WORN 上身图、DETAIL 细节图、
  UNKNOWN 未知写，看不准写 UNKNOWN。
- 照片先去 EXIF 再打包。包里只含衣服照片和标签，不含人物信息字段。
- manifest.json 必填 format 固定 `wenwen-muse-import`、formatVersion 2、
  packageId 用 UUID、createdAt 用 ISO 8601 带时区、
  producer.name 固定 `muse` 加产包工具版本、itemCount 与 labels 件数一致、
  tagSchemaVersion 1。可选 modelVersion 与 promptVersion 写字符串，
  promptVersion 写 `muse-import@1.0.0`；缺失不整包拒绝，
  但产包方应始终写入，方便追溯标签来源。
- labels.json 顶层只有 items 数组，1 到 100 件。每件必填 id
  （包内唯一，`[A-Za-z0-9_-]{1,64}`）、photos、name（1 到 30 字）、
  category、seasons；params 与 confidence 可选。
- 包里一律写英文稳定键，不写中文值、不自造近义词，选不准就留空。
  category 八类：TOP 上衣、BOTTOM 下装、DRESS 连衣裙、
  OUTERWEAR 外套、SHOES 鞋、BAG 包、ACCESSORY 配饰、OTHER 其他。
  seasons 只收 SPRING、SUMMER、AUTUMN、WINTER，四季都能穿写全四类，
  不写 ALL_SEASON。subcategory 必须属于该件 category 的分组，
  跨组整包拒绝，选不准留空。
- params 字段键与取值枚举以 TAG-PARAMS-SPEC 词表和
  MUSE-IMPORT-SPEC 词表映射为准。未知字段键会被忽略计数，
  已知字段写未知枚举键整包拒绝，所以拿不准的字段宁可不写。
  上限与越界整包拒绝不截断：辅色最多 3 个、细节最多 5 个、
  质感最多 3 个、风格最多 3 个、场合最多 3 个、
  穿法提示最多 2 条每条最长 30 字、保暖度和正式度 1 到 5、
  温度区间下限不大于上限。
- 适用矩阵以 MUSE-IMPORT-SPEC「参数适用表」为唯一权威，
  提示词不得自行扩展硬禁范围。下面硬禁清单是从矩阵派生的
  非规范性操作摘录，只为提示词可独立执行而列，不许手工独立维护；
  矩阵变更时必须同步重新核对本摘录并判定提示词升版，
  摘录与矩阵不一致时以矩阵为准并登记修正。硬禁摘录：
  sleeveLength、sleeveShape、neckline、closure 只许上衣连衣裙外套；
  waistline 只许下装连衣裙；bottomShape 只许下装；shoeShape 只许鞋；
  bagShape、bagSize 只许包；sheerness 只许服装四类；
  pairsWithBottom 只许上衣连衣裙外套；
  pairsWithTopLength 只许下装连衣裙。硬禁字段填错品类整包拒绝，
  一件不导入；这与未知字段键忽略是两条规则，已知但硬禁的字段
  不按未知键忽略。软禁填字段（矩阵标 — 的格子）解析器不拦，
  但会污染待确认与推荐，产包方不填；软禁不填不等于字段绝对
  不得出现，更不等于出现即整包拒绝，不要把软禁写成整包拒绝。
- 减法字段不许出现：尺码、身高、体重、存放位置、衣服状态、
  上次穿、穿过几次、利用率、品牌、面料成分猜测。看不见就不猜，
  面料只记看得见的外观。质量层字段 confidence、uncertainFields、
  source、modelVersion、promptVersion、photoHash、lastRecognizedAt、
  lastUserEditedAt 不许写进 params。
- confidence 写在 labels.json 每件的 confidence 字段里，
  不写进 params。逐字段给 0 到 1，含 category、name、seasons 与
  params 里出现的每个字段键。门槛口径：大于等于 0.9 预填不标警告，
  0.7 到 0.9 预填标请核对，小于 0.7 不预填只作建议。
  拿不准就如实给低置信，不要虚高。
- checksums.json 的 algorithm 固定 `sha256`，files 覆盖
  manifest.json、labels.json 和每张照片的 SHA-256 小写十六进制，
  不含 checksums.json 与 signature.json 自身。
  signature.json 的 algorithm 固定 `sha256-integrity`、source 固定
  `muse`、packageId 与 manifest 一致、checksumsSha256 是
  checksums.json 原始字节的 SHA-256、createdAt 与 manifest 逐字相等。
  这层只防传输损坏，不证来源可信，不要在包里放密钥材料。
- 限额：单品最多 100 件，每件最多 9 张照片，全包照片最多 300 张，
  条目最多 304 个，单图最多 25MB，解压累计最多 300MB，
  单个 JSON 最多 2MB，压缩包本身最多 128MB。超限整包拒绝不截断。
- 出包前自检：件数与 itemCount 一致、图数与 photos 引用一一对应、
  每件恰好一个封面、sortOrder 不重复、哈希与签名覆盖全部照片、
  硬禁字段没有填错品类、软禁格子没有填、枚举键都在词表内。
  自检不过就改好再发，不要指望 App 截断或修正。

## 维护说明

- 本文件是产包提示词的独立版本化落点，替代此前
  「仓库内没有独立提示词文件、按 MUSE-IMPORT-SPEC 提示词要点节
  同步生成新时间戳文件」的口径；MUSE-IMPORT-SPEC 该节改为指向本文件。
- 提示词内容从 MUSE-IMPORT-SPEC 产包提示词要点、包结构、manifest、
  labels、词表映射、适用表、置信度、校验签名与限额各节提取，
  提取时不改变既有口径；契约后续变化先改契约，再同步本文件并升版。
