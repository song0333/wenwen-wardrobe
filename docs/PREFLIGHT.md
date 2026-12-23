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
174 与 Screenshot replay，不降门禁。

## CI 度量与调度（PR D）

`python3 scripts/ci-metrics.py` 输出一次绿率与耗时中位/P90（2026-12-22
实测近 59 轮：一次绿 82.7%，中位 7.1 分钟，P90 8.8 分钟）。Detect job
pip 缓存 Pillow；其余 job 已并行加 Gradle/Robolectric 缓存，调度不再
盲目调并发，度量变差先看失败分类。

## 推前目标测试强制化（Issue #480，2026-12-23 用户拍板）

背景：改革后平均 2.67 head/PR、20 次取消，第一版靠 CI 兜底是最大损耗。

- 代码改动（classify code=True）推新 head 前必须在 tona 跑
  `python3 scripts/preflight.py --with-gradle`：Lint + 按改动映射的
  目标测试（改测试取类名、改主代码取同名 Test、映射不到回退包级模式，
  不每推全量）。未带 `--with-gradle` 直接 BLOCKED（GRADLE_REQUIRED），
  不产出可推送 receipt；pre-push hook 的 `--verify-receipt` 机器核查
  receipt 含 lintDebug 与 testDebugUnitTest(target) 两项通过记录与
  target_tests 映射，缺失/失败/过期一律拦截。
- docs-only 豁免：改动全部命中 NON_CODE（docs/、*.md、scripts/、
  .github/ 等）时 gradle 豁免；scripts 改动仍跑 Layer 0 自测。
- PR 正文必须粘贴 preflight 输出的机器锚点行：
  `preflight-receipt: head=<全SHA> profile=<p> gradle=<pass|exempt> lint=<pass|exempt> target-tests=<pass|exempt>`
  合规审计（scripts/compliance-audit.py）解析锚点并按 PR 改动分类
  核查：head 须等于当前 head，code 改动三项必须 pass，谎报 exempt
  或锚点过期即 BLOCKED 禁止合入。head 一变必须重跑预检并更新锚点。
- CI 调用 `--ci-layer0` 只验静态层，Lint/Test 由 CI job 本身裁判，
  不冒充本地 receipt。
- tona 磁盘纪律：单沙箱磁盘上限 10GB，常驻一个 checkout 切分支复用，
  不每 PR 新克隆目录；PR 合入后删其工作目录与构建产物；Gradle 旧版
  缓存定期清。2026-12-23 清理实测：7.8GB 用/剩 2.3GB 清到剩 4.5GB。
- 验收：落地后接下来 5 个 PR 平均 head 数对比 2.67 基线，巡检汇报。

## 证据图链接校验（Issue #506，2026-12-23 用户批准）

背景：#499/#501/#502/#504 正文改后图 raw 链接提交号前 7 位正确、
后半截编造致 404 破图，审计只查锚点未查链接可达性。

- 合规审计解析正文全部 raw.githubusercontent 图片链接：ref 为
  7-40 位十六进制时必须是 head/base 真实前缀，前 7 位命中但全串
  非前缀（编造）直接 BLOCKED；非 head/base 的 ref 须为可解析提交，
  解析不到 BLOCKED。
- 每个链接实际 HEAD 请求确认 200：404/410 BLOCKED；429/5xx/超时/
  网络错误重试一次后只记 WARN 不拦截，CI 限流与抖动不误杀。
- 自测 scripts/test-compliance-audit.py 覆盖编造 SHA 拦截、正确
  head/base SHA 通过、404 拦截、网络错误不拦截。
