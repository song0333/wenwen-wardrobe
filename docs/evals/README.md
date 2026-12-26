# 文文衣橱 Eval（影子回归集）

专题 Issue #433。本目录冻结评测的题目与判卷规则：20 张任务卡（T01-T12
首批回归题加 T13-T19 七条主流程旅程卡，Issue #593 合并 E2E 冒烟；
T20 历史含配饰搭配兼容卡，Issue #597）、任务卡与
报告的 JSON Schema、fixture 登记与基线引用方式。影子运行器与过程指标在
后续 PR 落地，接口以本目录 schema 为准，运行器不反过来定义契约。

## 影子定位（1.0 前不重议）

- 只出报告、不拦合入、不新增第六项必需 CI、不加 Closes 校验层、不替代
  codex 绑 head 终审与五项必需 CI（Detect changes、Lint、Test、
  Screenshot tests、Build）。
- 复用既有资产：五项 CI、截图基线 catalog 与 manifest、合成队列、
  状态机与幂等单测、preflight 与 compliance-audit 锚点机制。零复制基线图。
- R（regression）、C（capability）、U（unverified）不合成总分；
  BLOCKED、FLAKY 单列；P0、P1 回归失败在报告层标 RED，不拦合入。
- 真实照片、Token、私有凭据不进任务卡、fixture 与报告；fixture 只登记
  匿名 ID 与合成数据生成方式，见 fixtures/README.md。
- 普通 PR 的真实云端与 AI 调用数为 0，任务卡 cost.external_calls 恒为 0，
  校验器机器核查。

## 目录约定

- `tasks/T01.yaml` 至 `T20.yaml`：任务卡，id 全仓唯一，退役不复用；
  文件名与卡内 id 一致，id 从 T01 连续编号。
- `schema/task-card.schema.json`：任务卡契约，draft 2020-12，
  additionalProperties 为 false，防字段漂移。
- `schema/report.schema.json`：报告契约先冻结，运行器按此产出 JSON，
  Markdown 由 JSON 渲染。
- `fixtures/README.md`：fixture 登记表。`baselines/README.md`：基线引用
  与变更审批，截图题引用 catalog 全集，不写死基准张数。
- `scripts/eval-validate.py`：标准库校验器，无新依赖；
  `scripts/test-eval-validate.py`：自测，挂既有 Screenshot tests job 的
  Python 自测清单，不新增 job。

## 任务卡字段与受限 YAML 子集

字段定义以 schema 为准：id、version、title、suite、mode、severity、
owner、source、preconditions、steps、expected、assertions（每条含 kind
与 criterion，kind 取 db、queue、ui-bounds、screenshot、log、exit-code、
file）、evidence、fixture、environment、repeats、cost、existing_tests、
data_sources、privacy、failure_attribution、retirement、changelog。
改预期或判卷必须 version 加一并在卡内 changelog 记日期、改什么、
为什么、谁确认；校验器要求 changelog 条目数不少于 version。

任务卡使用受限 YAML 子集，校验器标准库解析，超出子集直接报错不猜：

- 2 空格缩进，嵌套块与列表续行恰好多缩进 2 空格；不用 Tab。
- 只用块映射、块列表、纯量与双引号字符串、整数、布尔、空列表 []。
- 禁用锚点与别名、流式集合、块标量折叠、标签、文档标记、行内注释、
  null 与空值；空字符串写 ""，空列表写 []。
- 键不重复；文档必须是映射。

## 准入与退出条件

新题准入：来自真实事故、用户反馈或已定版契约；预期一句话可判定且至少
一条确定性断言；fixture 合成或已授权匿名；单题 p95 成本在卡内预算内；
已有测试或证据路径可核查。20 张全为 suite=regression、mode=shadow，
severity 分档为数据、隐私、重复扣费类 P0，功能正确性与可用性 P1，
纯一致性 P2；旅程卡 T13-T19 按故障影响分 P1（录入、试穿、备份）
与 P2（推荐、搭配、心动收藏、穿了记录），repeats=1 只记单次冒烟
结果不称稳定性证据，cost.p95_seconds 为单次预算估值待夜间样本校准。

影子期退出与升级：影子运行达到至少 10 个 PR 或至少 30 个 Trial 后汇总
误报率、阻塞率、单题 p95、全量增量耗时、证据完整率与真实回归数；
即使退出条件全达标，也只把确定性、低耗时、无真实云端、无 AI 主观判卷的
少数题列为门禁候选，且须用户明确批准。1.0 前默认 shadow。AI 质量集与
Agent 历史重放留 1.0 后，接口即 schema 的 suite=capability 与 fixture 登记。

止损：影子增量超五项 CI 总耗时 10% 或超 3 分钟，退回只跑受影响题；
非产品误报超 2%，相关题降观察；连续两次靠调截图阈值消失败，暂停该题；
删除审计无法证明时 T04 保持 BLOCKED，真实样本永不启用。

## 旅程覆盖矩阵（Issue #593）

合并的是任务清单不是两套系统：每条主流程有卡、有冒烟，双保险。
Maestro 真跑走既有非必需 CI 与夜间（e2e/README.md），影子报告无
JUnit 结果时旅程卡记 NOT_RUN（U）不假报 PASS；用
`python3 scripts/eval-run.py --tasks T13,T19 --e2e-junit e2e-report`
引用逐 flow JUnit，或 --fill 回填。T13、T19 另有 gradle 单测
适配器判演示问题单测层口径，聚合 FAIL 大于 BLOCKED 大于 NOT_RUN
大于 FLAKY 大于 PASS，单测 PASS 不替代旅程结果。每条断言在卡内
标明判卷来源（Maestro 旅程或 Gradle 单测）。

| 主流程 | 旅程卡 | Maestro flow | 演示问题 | 判卷适配器 |
|---|---|---|---|---|
| 录入批量导入 | T13 | e2e/flows/01-import-batch.yaml | #565 跳过件明示与逐件入口 | gradle+e2e |
| 推荐洗牌 | T14 | e2e/flows/02-today-shuffle.yaml | 无 | e2e |
| 搭配 FanMenu | T15 | e2e/flows/03-match-fanmenu.yaml | 无 | e2e |
| 试穿诚实失败 | T16 | e2e/flows/04-tryon-honest-failure.yaml | 无 | e2e |
| 心动收藏 | T17 | e2e/flows/05-favorites.yaml | 无 | e2e |
| 穿了记录 | T18 | e2e/flows/06-worn-record.yaml | 无 | e2e |
| 备份恢复 | T19 | e2e/flows/07-backup-restore.yaml | #566 双向误选精确指引 | gradle+e2e |

种子 fixture fx-e2e-seed6-01 七卡共用：6 件 ready 入库加 1 件缺
必填加 1 件待核对，flow01 清数据入库 6 件建立种子衣橱，其余
旅程串行依赖，单卡单独跑 flow02-07 前先跑 flow01 建前置。

## 修改保护规则

- 任务卡从目标分支 main 读取。实现 PR 不得同 PR 改产品代码、对应任务卡
  与判卷器后自证通过；发现同 PR 弱化任务卡或判卷器，该次报告作废并登记
  治理问题。
- 改卡或改判卷走独立 PR：version 加一、changelog 记录、codex 绑 head
  终审、SPEC-CHANGELOG 同 PR 登记。
- 基线变更逐张列差异并明确审批，见 baselines/README.md。
- existing_tests 引用的测试类改名时，校验器在截图 job 自测里拦下并提示
  同步改卡，这是期望行为，不许当误报绕过。

## 与既有体系的关系

- #267 隐私删除审计：T04 的判卷契约，删除审计以
  docs/TRYON-OPERATOR-RUNBOOK.md 与本地端到端自检为准，不另建平行审计；
  契约不可用时 T04 记 BLOCKED 并写明阻塞原因。
- #371 体验走查清单：已关闭，其走查结论沉淀为 T07、T08、T09 等题的
  场景来源，后续走查发现先登记任务卡再修。
- 截图基线：T07、T08、T10、T11 复用 catalog、manifest 与零差异口径，
  白块等语义判定靠差异清单人工分类，运行器只报张数与清单。
- 五项 CI：Eval 只挂靠既有 job 的自测清单与报告链接，不新增必需集合；
  报告 ci_links 记录五项必需与 Screenshot replay 的 run 链接与结论。
- preflight 锚点：Eval 报告首行仿 preflight-receipt 格式绑 head，
  head 变化报告作废重跑受影响题。

## 报告阅读方式

报告 JSON 为真源，字段见 schema/report.schema.json：base 与 head SHA、
任务卡版本集合哈希、逐题 Trial（状态 PASS、FAIL、BLOCKED、FLAKY、
NOT_RUN，重复次数、通过数、耗时、逐条断言、证据链接、归因、下一步）、
summary（R、C、U 分开，BLOCKED 与 FLAKY 单列，RED 标记）、ci_links、
review（codex 终审、Marley 验证、真机三状态）与 screenshot_delta
（预期与实际变化张数及清单引用）。读报告先看 RED 与 FAIL，再看 BLOCKED
与 FLAKY 的归因，最后看未验证项；环境失败记 BLOCKED 不记 FAIL，
同题重复内过败混合记 FLAKY 并保留逐次记录。

## 校验命令

```bash
python3 scripts/eval-validate.py docs/evals/tasks/
python3 scripts/test-eval-validate.py
```

## 影子运行器（PR2）

`scripts/eval-run.py` 读任务卡，调用卡上登记的既有测试与脚本，出
JSON 加 Markdown 报告。只报告：退出码恒为 0，参数错误或任务卡校验
失败才退出 2 并明说不是评测失败；不新增 CI job、不自动评论 PR、
不自动发版、不推分支。运行器本身不在 CI 里跑评测，影子期在本地、
tona 或巡检时手工触发，自测 `scripts/test-eval-run.py` 挂既有
Screenshot tests job 的 Python 自测清单。

```bash
# 受影响题（默认）：按改动路径映射，映射不到回退全量并在输出注明
python3 scripts/eval-run.py --base origin/main --head HEAD
# 手工选题与全量
python3 scripts/eval-run.py --tasks T01,T07
python3 scripts/eval-run.py --all
# 只汇总既有 CI 结论、不本地执行（巡检用）
python3 scripts/eval-run.py --collect-only --pr <PR号>
# 输出 .eval/<head短SHA>/report.json 与 report.md，--out 可改目录
```

适配器分工：gradle-test 跑卡上单测类并解析 JUnit XML（无单测失败
记录的 gradle 非零退出判环境 BLOCKED，不误报产品 FAIL）；worker-node
跑 `node --test`；screenshot 查 catalog 张数与 manifest 校验；
synthetic-queue 跑 tryon-operator 本地端到端（MemoryStore 假
provider），环境里有真实后端凭据指向时拒绝执行记 BLOCKED；
e2e-maestro 旅程卡（T13-T19）无 JUnit 记 NOT_RUN（U），--e2e-junit
引用非必需 CI 或夜间 e2e-report 逐 flow XML 映射 PASS/FAIL，
缺文件 NOT_RUN、坏 XML 或零 testcase BLOCKED；device-manual 只产待填清单记 NOT_RUN（U），真机验后用
`--fill <json>` 回填，条目须带 status、device、at、evidence，
缺一仍记 U。受影响题映射写死在运行器并有自测，宁多跑不漏跑。

报告 Markdown 首行是机器锚点
`eval-report: head=<全SHA> base=<全SHA> manifest=<哈希短> R=<x/y> C=<x/y> U=<n> blocked=<n> flaky=<n> red=<0|1>`，
其后依次是结论、逐题表、截图预期与实际、五项 CI 链接、评审三状态、
未验证项。JSON 为真源，生成后自检过 report.schema。

止损：影子增量耗时超过五项 CI 总耗时 10% 或超过 3 分钟，退回只跑
受影响题；非产品误报率超过 2% 的题降观察；单题 p95 超过卡上
cost.p95_seconds 两倍截断记 BLOCKED 并归因 env。
