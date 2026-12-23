# 文文衣橱最小 Eval harness（Issue #433）

1.0 前只做影子回归与过程记录：出报告，不新增第六项必需 CI，
不替代 codex 终审，不自动发版，不用真实照片。

## 文件

- `tasks.json`：首批 12 张回归任务卡。JSON 是 YAML 1.2 子集，
  用标准库可确定性解析；字段口径以 schema 为准。
- `schema/task-card.schema.json`：任务卡字段契约。
- `scripts/eval-runner.py`：最小 shadow runner，输出 JSON 与
  Markdown 报告。
- `scripts/test-eval-runner.py`：runner 自测。

## 运行

只生成报告、不执行任务：

```bash
python3 scripts/eval-runner.py --output-dir .eval-report
```

在 tona 执行选定题（复用现有单元/截图/合成队列控制器测试）：

```bash
EVAL_GRADLE_CMD="$HOME/line-a/gradle-8.9/bin/gradle -I $HOME/mirror.init.gradle" \
python3 scripts/eval-runner.py --execute --only T01,T07,T12 \
  --output-dir .eval-report --pr-number 0
```

默认影子模式即使有 FAIL 也以 0 退出，只出报告；需要本地严格
判定加 `--strict`。任务卡里的 repetitions 是目标重复次数，
runner 默认每题最多执行 1 次控制耗时，报告同时写计划与实际
次数；`--max-repetitions` 可提高。混合通过/失败记 FLAKY。

## 报告口径

报告包含 base/head SHA、任务清单版本、runner 版本、环境、
fixture 版本、R/C/U、BLOCKED/FLAKY、耗时、截图预期与实际
变化、CI 链接、codex/Marley/真机状态、失败归因与下一步。
R 是已执行回归题通过率，C 是已执行能力题通过率，U 是适用
但未完成验证题数；三者不合成总分。P0/P1 回归失败标 RED。

过程指标只记录不打分：可用 `--process-metrics` 传 JSON 文件，
字段如 ci_first_pass_minutes、ci_reruns、codex_rounds、
rebases、evidence_complete、escaped_defects、environment_failures。
`--history` 追加 JSONL 运行记录，报告汇总运行数、不同 PR 数、
Trial 数、阻塞率与单题耗时 p95，供影子期统计误报与耗时；
误报分类仍须人工在历史记录复核时标注，不自动猜。

## 修改保护

- 任务定义默认从目标分支读取。实现 PR 不得同时改产品代码、
  对应任务卡和判卷器后直接宣布通过；确需同改时，报告必须
  标明任务卡版本变化并由 codex 终审单独核对。
- 基线变更逐张列差异并明确审批；本 harness 不复制截图基线，
  只引用现有 Screenshot tests 与 manifest。
- 任务卡禁止真实照片、Token、私有凭据；runner 对明显密钥
  字段与私钥标记直接拒绝。
- T04 云端确认后删除依赖 #267 隐私删除契约与 fake provider，
  当前记 BLOCKED，不另建平行审计、不假装通过。

## 影子退出条件

连续 3 次全量影子运行、至少 10 个不同 PR 或 30 次有效 Trial、
非产品误报率不高于 2%、环境阻塞率不高于 5%、单题 p95 增量
不超过 90 秒、全量增量不超过五项 CI 总耗时 10% 且建议不超
3 分钟、证据完整率 100%、至少抓到 2 个真实回归或 1 个
P0/P1、无未解释基线漂移，并经用户明确批准，才讨论把少数
确定性低耗时题升级为门禁候选。默认 1.0 前保持 shadow。
