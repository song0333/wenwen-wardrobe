# Eval 基线引用方式

Eval 不复制、不新增基线图片。截图类任务（T07、T08、T10、T11）只引用既有
真源，报告里报 catalog 的实际张数，不在任务卡或本文写死张数：

- catalog：`docs/screenshot-baseline/catalog.json`，逐张登记 path、producer、
  group、theme、riskTags、origin、fixture 与 correction。
- manifest：`docs/screenshot-baseline/baseline-manifest.json`，由
  `scripts/screenshot-baseline-manifest.py --write` 确定性生成，CI 只 `--check`。
- 冻结口径：`docs/SCREENSHOT-BASELINE-FREEZE.md`，登记冻结环境、分组与判定
  流程。基准不可信，漂移就无法归因；冻结后任何差异先分类，不许先重录。

## 基线变更审批

1. 基线变更单独提 PR，逐张列差异，区分预期变化与无关页面变化，无关变化
   不许全量重录糊弄。
2. 附改前改后同屏对比与数值清单，人工确认后才合入；零差异口径
   （changeThreshold=0f、replay 逐字节）不调阈值消失败。
3. catalog、manifest、磁盘 PNG 与 workflow 白名单四处计数同 PR 一致。
4. Eval 报告发现截图差异时只报差异张数与清单并分类（产品、基线漂移、
   环境），不自动重录、不自动改判卷。
5. 连续两次靠调截图阈值消失败，暂停对应任务并登记治理问题。
