# Eval fixture 登记表

fixture 只登记匿名 ID、生成方式、版本与隐私等级。合成数据优先，真实照片、真实
Token 与私有凭据零入仓。任务卡引用的 fixture ID 必须在本表登记，
`scripts/eval-validate.py` 机器核查。新增或改版 fixture 同 PR 更新本表，
改生成方式必须升版本并在对应任务卡 changelog 记录。

| fixture ID | 版本 | 类型 | 生成方式 | 隐私等级 |
|---|---|---|---|---|
| `fx-tryon-dup-01` | 1 | synthetic | 合成搭配（上二下三合成单品 ID）加固定幂等键种子，假 provider 立即成功 | synthetic-only |
| `fx-tryon-cancel-01` | 1 | synthetic | 合成试穿任务停在 queued 态的状态快照 | synthetic-only |
| `fx-config-bad-01` | 1 | synthetic | 程序生成：空文件 | synthetic-only |
| `fx-config-bad-02` | 1 | synthetic | 程序生成：只有空白与换行 | synthetic-only |
| `fx-config-bad-03` | 1 | synthetic | 程序生成：截断 JSON | synthetic-only |
| `fx-config-bad-04` | 1 | synthetic | 程序生成：JSON 顶层为数组 | synthetic-only |
| `fx-config-bad-05` | 1 | synthetic | 程序生成：必填字段类型错误 | synthetic-only |
| `fx-config-bad-06` | 1 | synthetic | 程序生成：数值字段为字符串 | synthetic-only |
| `fx-config-bad-07` | 1 | synthetic | 程序生成：超长字段 | synthetic-only |
| `fx-config-bad-08` | 1 | synthetic | 程序生成：未知版本号 | synthetic-only |
| `fx-config-bad-09` | 1 | synthetic | 程序生成：版本号为负数 | synthetic-only |
| `fx-config-bad-10` | 1 | synthetic | 程序生成：缺必填字段一 | synthetic-only |
| `fx-config-bad-11` | 1 | synthetic | 程序生成：缺必填字段二 | synthetic-only |
| `fx-config-bad-12` | 1 | synthetic | 程序生成：多余未知字段 | synthetic-only |
| `fx-config-bad-13` | 1 | synthetic | 程序生成：空字符串必填值 | synthetic-only |
| `fx-config-bad-14` | 1 | synthetic | 程序生成：非法 URL 形状 | synthetic-only |
| `fx-config-bad-15` | 1 | synthetic | 程序生成：控制字符混入 | synthetic-only |
| `fx-config-bad-16` | 1 | synthetic | 程序生成：重复键 | synthetic-only |
| `fx-config-bad-17` | 1 | synthetic | 程序生成：嵌套层级过深 | synthetic-only |
| `fx-config-bad-18` | 1 | synthetic | 程序生成：布尔字段为字符串 | synthetic-only |
| `fx-config-bad-19` | 1 | synthetic | 程序生成：枚举值不在词表 | synthetic-only |
| `fx-config-bad-20` | 1 | synthetic | 程序生成：尾随垃圾字节 | synthetic-only |
| `fx-config-valid-01` | 1 | synthetic | 合法基线配置，字段取测试夹具值，不含真实凭据 | synthetic-only |
| `fx-privacy-delete-01` | 1 | synthetic | fake provider 加合成对象，不碰真实照片与真实后端 | no-data |
| `fx-intake-batch20-01` | 1 | synthetic | 合成二十件，品类、季节与置信度分布固定，含一件故意写入失败与两件季节缺失 | synthetic-only |
| `fx-match-lock-01` | 1 | synthetic | 合成衣橱每部位至少三件，合成推荐 provider 固定种子 | synthetic-only |
| `fx-screenshot-catalog-01` | 1 | synthetic | 既有 demo 夹具与截图基线 catalog 全集引用，不新增图片、不复制基线图 | synthetic-only |
| `fx-header-baseline-01` | 1 | synthetic | 既有基线中四根页亮暗图加 header 契约数值引用 | synthetic-only |
| `fx-tab-switch-01` | 1 | synthetic | 合成衣橱数据装满四页，空态与满态各一份 | synthetic-only |
| `fx-exploded-five-01` | 1 | synthetic | 既有 exploded 截图夹具，合成单品图亮暗各一份 | synthetic-only |
| `fx-font140-status-01` | 1 | synthetic | 既有 theme-font 大字体基线图组加三个关键状态合成注入 | synthetic-only |
| `fx-update-downgrade-01` | 1 | synthetic | 合成更新清单三份（低号、同号、包名或证书不符），测试夹具签名 | synthetic-only |
| `fx-e2e-seed6-01` | 1 | synthetic | e2e/fixtures/make_seed_package.py 生成种子标签包：6 件 ready 合成单品（纯色图）加 1 件缺必填（品类置信 0.5）加 1 件待核对（季节置信 0.8），flow01 清数据入库 6 件建立种子衣橱，其余旅程串行依赖，单卡单独跑 flow02-07 前先跑 flow01 | synthetic-only |
