# 本地预检门禁（Issue #454）

非对称双重约束：本地预检管速度，仓库 CI 管可信。receipt 是流程证据，
不能替代远程五项必需检查；tona 与 GitHub Actions 渲染有历史差异，
本地绿只是预警。

## 规则

推新 head 前必须对当前确切 SHA 跑过适用预检；推送后 Actions 对当前
确切 SHA 做最终裁判；任何 head 变化使预检与 codex 终审失效。

## 用法

- Layer 0 静态预检（约 13 秒实测）：`python3 scripts/preflight.py`
- 追加 Lint + 目标测试（tona 上跑）：`python3 scripts/preflight.py --with-gradle`；tona wrapper 下载受限时设 `PREFLIGHT_GRADLE_CMD="$HOME/line-a/gradle-8.9/bin/gradle -I $HOME/mirror.init.gradle"`
- 启用 pre-push hook：`git config core.hooksPath .githooks`
- 紧急绕过 `--no-verify` 必须在推进线记录留痕；本地 hook 是提醒层，
强制层是 CI 实跑同一判定逻辑（Screenshot tests job 对确切 head 跑
Layer 0 预检）加 Issue link 检查校验正文锚点绑当前 head。receipt
不是密码学证明，防的是过期/漏跑/口径漂移，恶意伪造不在威胁模型内，
最终裁判始终是远程 CI。

## receipt

`.preflight/receipt.json`（不入仓）绑定 head/base SHA、profile、改动
范围、逐项检查结果与脚本哈希。巡检记录须引用 head SHA 与 profile，
只写「已预检」视为缺失。

## 失败分类

ARTIFACT_SET / MANIFEST_STALE / ASSERTION_FAILURE / LINT_FAILURE /
BUILD_FAILURE（依赖下载/编译失败）/ HEAD_CHANGED / RECEIPT_*，
输出直接给出下一步修复命令。

## 生成物一键同步（PR B）

`python3 scripts/sync-artifacts.py` 同步 baseline manifest 并校验四件套
计数（catalog/磁盘/manifest/冻结文档）；`--check` 只校验；
local 指纹过期默认拦截不自动刷，像素已证明不变才
`--refresh-local-fingerprint`（保留 captured_at，不冒充重截）。

## 统一录截图入口（#451）

禁止现造 record-*.yml/tmp-*.yml（CI hygiene 拦截，删除允许）。
录制：`gh workflow run record-screenshots.yml --ref main -f target_kind=pr -f target=<PR号> -f scope=all`
或 `-f scope=page -f page=今日`。只从 main 触发，artifact 回传保留 14 天，
不回写。流程：录制 → 看 report.txt 逐图分类人工确认 → 基线提交进原 PR
→ 最终 head CI → 绑 head 终审 → 合入。目标 head 变化产物 stale 必须重录。

## 截图增量跑

中间轮次用 `python3 scripts/affected-screenshots.py --base origin/main`
映射受影响分组只跑子集（共享层改动自动全量）；合入前最后一轮仍全量
172 与 Screenshot replay，不降门禁。

## CI 度量与调度（PR D）

`python3 scripts/ci-metrics.py` 输出一次绿率与耗时中位/P90（2026-12-22
实测近 59 轮：一次绿 82.7%，中位 7.1 分钟，P90 8.8 分钟）。Detect job
pip 缓存 Pillow；其余 job 已并行加 Gradle/Robolectric 缓存，调度不再
盲目调并发，度量变差先看失败分类。
