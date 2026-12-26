# Eval 过程记录指标

专题 Issue #433，PR3 落地。只记录、只诊断：不打分、不排行、不门禁，
不与产品 R/C/U 合成总分。数据源全部只读（gh API、既有脚本、Eval
报告）；拿不到的指标记 unknown 并写原因，绝不估算冒充实测。速度指标
只用于找流程损耗（例如 head 数过多），不用于评价个人，更不为首过 CI
或降耗时跳过真机、证据与必要测试。

```bash
python3 scripts/eval-process.py --pr <号>
python3 scripts/eval-process.py --since 2026-12-16 --limit 10 --out .eval/process
```

指标按需生成、贴巡检或周汇总，不逐 PR 提交账本文件，避免串行队列里
每 PR 改同一文件制造冲突。影子期满（不少于 10 个 PR 或 30 个 Trial）
后，用独立 docs PR 把汇总快照落 `snapshot-<日期>.md`，作为是否升级
门禁候选的决策依据；升级须用户明确批准，工具不自动建议。

## 指标字典

| 指标 | 定义 | 数据源 | 缺失处理 |
|---|---|---|---|
| 五项 CI 首次全绿耗时 | PR 创建到五项必需首次同时绿（success 或 skipped，最终 head 口径）的分钟数 | check-runs 时间线 | 任一必需未绿记 unknown 并列缺项 |
| CI 重跑次数 | 同 head 每 workflow 的额外 run 数，cancelled 单列 | actions runs（head_sha） | 查询失败记 unknown |
| head 数 | committed 事件去重与 force-push 推的下限，读作不少于 | PR timeline | 无事件记 unknown |
| codex 终审轮次 | 评论中含 codex 与建议合并或不可合入标记的条数，附 head 短号 | PR 评论 | 无标记记 unknown，不数普通评论 |
| 变基次数 | 与 main 同步次数 | 提交图推断不可靠 | 影子期恒 unknown，有可靠标记再启用 |
| 证据完整性 | preflight 锚点、关联 Issue 与 Project、截图证据、Eval 报告四项有无 | 复用 compliance-audit 判定加正文标记 | 审计报错记 unknown 加原因 |
| 影子真实回归 | Eval FAIL 且归因 product 的题次 | Eval 报告 | 未证实单列待证实，不自动确认 |
| 合入后逃逸缺陷 | 合入后新开 bug 且能指认引入 PR 的数量 | Issue 引用手工登记 | 无指认记 0 并注明口径，不猜 |
| 无关截图变化 | 截图差异中不属受影响分组的比例 | affected-screenshots 分组 | 无差异记 0/0；逐张对照需差异清单，未采集记 unknown |
| 环境失败与误报 | BLOCKED 与非产品 FAIL 占 Trial 比例 | Eval 报告汇总 | Trial 不足 30 只报计数不报率 |
| 影子增量耗时 | 单题 p95、全量总耗时 | Eval 报告 duration | 无报告记数据不足 |
| 队列卫生 | 分支数、活跃工作流数与名单 | gh branches/workflows | 查询失败记 unknown |

旅程卡 T13-T19（Issue #593）无 Maestro JUnit 结果时记 NOT_RUN 计入 U，不计影子真实回归，引用口径见 docs/evals/README.md 旅程覆盖矩阵。

与既有脚本分工：ci-metrics.py 看区间一次绿率与耗时分布（巡检面板），
compliance-audit.py 判单 PR 锚点合规，eval-process.py 把单 PR 与区间
过程指标和影子统计拼成一张诊断表，三者口径不互相替代。

## 首批真实样本（#433 清理记录，2026-12-22）

- 17 个临时录截图工作流全部禁用并删除其 49 次历史 run，Actions 列表
  只剩 Auto release、CI、PR link check、Release、Dependabot Updates
  5 个正式工作流；工作流本身无删除接口，删的是 run 与文件。
- 187 个已合入且 head 一致的 PR 分支删除，仓库分支从 196 个降到 9 个；
  delete_branch_on_merge 已开启。
- 规则沉淀：录截图走统一入口，临时工作流用完删文件与 run、不留分支；
  巡检加分支数与工作流数卫生项，异常增长当轮点名。

## 退出条件对照

工具输出八行对照表（影子覆盖、非产品误报率、阻塞率、单题 p95、
全量增量、证据完整率、真实回归、基线漂移未解释数），逐项标达标、
未达标或数据不足。1.0 前默认 shadow；即使全达标，也只把确定性、
低耗时、无真实云端、无 AI 主观判卷的少数题列为门禁候选。
