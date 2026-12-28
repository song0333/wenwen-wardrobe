# E2E 冒烟（Maestro）

Issue #562（母项 #558）B2B 轴：七条主流程各一条冒烟。B4（Issue #564）起
夜间加手动触发攒稳定性，并以非必需检查进 PR CI（失败可见、不拦合入、
不在分支保护必需名单）；连续 20-30 次失败率 <1-2% 且用户再批准后才议
升必需。不替代 JVM 全量单测。

| 流程 | 文件 | 断言要点 |
|---|---|---|
| 录入批量导入 | flows/01-import-batch.yaml | 标签包导入 8 件（6 ready 加缺必填加待核对）、批量只入库 6 件且跳过明示逐件入口、重复导入识别 |
| 推荐洗牌 | flows/02-today-shuffle.yaml | 今日整套拼图、跳过、喜欢 |
| 搭配 FanMenu | flows/03-match-fanmenu.yaml | 五部位带、长按扇形入口死区取消不误改状态 |
| 试穿诚实失败 | flows/04-tryon-honest-failure.yaml | 未配置明说、配置与手动转发入口 |
| 心动收藏 | flows/05-favorites.yaml | 收藏后离开再回来收藏态仍在 |
| 穿了记录 | flows/06-worn-record.yaml | 定版逐件核对、确认记入穿着记录 |
| 备份恢复 | flows/07-backup-restore.yaml | 备份落盘、双向误选明示包身份与正确入口不假报、预览合并恢复 |

## 前置

- 模拟器或真机已装 debug 包（`./gradlew :app:assembleDebug` 后 `adb install`）。
- 种子包预置到设备 Downloads：`python3 e2e/fixtures/make_seed_package.py seed.wenwen-muse`
  后 `adb push seed.wenwen-muse /sdcard/Download/`。种子是合成数据
  （8 件纯色图：6 件 ready 入库加 1 件缺必填加 1 件待核对留队列），
  不是真人衣物。Eval fixture 登记为 fx-e2e-seed6-01。
- 流程按文件名顺序串行跑，01 清数据并种子入库 6 件，其余流程依赖这份
  衣橱。单跑 flow02-07 前先跑 flow01 建种子前置，不依赖残留状态。
- 七条流程与 Eval 旅程卡 T13-T19 一一对应（Issue #593），覆盖矩阵与
  判卷口径见 docs/evals/README.md；影子报告用
  `python3 scripts/eval-run.py --e2e-junit e2e-report` 引用本目录
  逐 flow JUnit（<flow 名>.xml），无结果记 NOT_RUN 不假报 PASS。

## 跑法

```bash
bash e2e/run-smoke.sh            # 本机已连设备
```

脚本生成种子包、推送、跑全部流程并输出 JUnit 报告到 `e2e-report/`。
CI 见 `.github/workflows/e2e-nightly.yml`（schedule、手动触发，及改动
app/src/main、e2e、构建文件或该 workflow 的 PR；非必需检查，逐条结果
汇总进 step summary，报告 artifact 保留 14 天）。

## QC 仿真集（Issue #665）

54 件脱敏合成样本加四条旅程（录入规模、搭配、试穿 mock 硬隔离、
更新入口），说明、脱敏口径、稳定性记录与升门禁判定见
`e2e/qc/README.md`。本机跑 `bash e2e/qc/run-qc.sh`；CI 在同一
非必需 job 内七条冒烟后跑，升必需须用户新批准。

## 已知限制

- Maestro 无「按住滑选」手势：FanMenu 三动作的扇区判定由
  MatchFan520Test 单测覆盖，冒烟只验长按入口与死区取消。
- 系统文件选择器文案随系统语言变化（Downloads/SAVE），
  GitHub 夜间模拟器默认英文系统语言，真机跑前先确认系统语言为英文。
- 备份文件名带分钟时间戳，同一分钟重复跑 07 可能撞名；
  夜间为全新模拟器，不受影响。
