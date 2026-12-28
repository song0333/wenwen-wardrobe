# 文文衣橱规范文件总索引

入仓前全部定版文件。冲突时优先级：SPEC-CHANGELOG 最新条目 > 各定版规范 > 调研参考。

## 产品与设计
- design-spec.md：详细设计方案，总览、十五页、图标、logo、强约束、目标设备、定版决策
- ../design-package/v20261217/README.md：定版设计包 v20261217，三十张设计图加三十张标注图 WebP 和 manifest，底栏药丸口径优先于旧图底栏
- DESIGN-ADJUDICATIONS.md：系统性差异裁决登记，D1 字体按设计图无最小限制（2026-12-18 推翻）、D2 折叠入口、D3 chevron-left、实心爱心、lock-open 缺失、D4 字形保留差异、D5 底栏药丸取代短线，用户 2026-12-17 已确认
- DESIGN-SPEC-AUDIT-20261217.md：设计方案预览逐节审计与统一方案，十五屏缺陷、令牌口径、待裁决清单（底栏、图标、搜索口径已按 #48/#49/#50 与 #18 实测更新）
- DESIGN-TOKENS.md + DesignTokens.kt：设计令牌数值唯一真源，改令牌算大改版
- AGENT-RULES.md：令牌扫描格式、.copy 分类白名单与审计例外编号的机器可读索引（Issue #576），不复制 AGENTS.md 正文、不保存令牌数值
- SEMANTIC-TOKEN-GAPS.md：语义层只读缺口清单与 SCAN-COLOR-01 草案登记未接线（Issue #578），1.0 后四片落码，语义层先于纯粉
- FLOW-DESIGN-SPEC.md：二级流程设计规范 P0/P1/P2 全量，16–29 页设计包 design-package/v20261218-flow/，设置二级菜单全量
- ENTRY-MEASURE-300.md：录入分流口径登记（高置信全进总览不直入库）与 20 件样本测量方法、计数口径和可测验收（Issue #300）
- BACKUP-SETTINGS.md：备份恢复、回收站、存储占用
- TRYON-MANUAL-QUEUE.md：试穿手动队列流程、状态、频率阈值与隐私口径
- TRYON-SEMI-AUTO-QUEUE.md：试穿半自动队列契约、隐私与成本定版（#261/#262）
- TRYON-OPERATOR-RUNBOOK.md：旁聊领取回传规程、令牌入机轮换、本地验证（#266），部署清单顺序与回滚矩阵（#444）
- TRYON-TELEMETRY.md：试穿全链路埋点事件字典、字段白名单、隐私红线、保留期与 P50/P95 报表口径，Worker/守望/生成侧契约登记未接线（#445）
- TRYON-WATCH-RUNBOOK.md：本地守望 5 秒查队列、原子标记、hook 唤醒与巡检兜底（#443），正式推送影子验收、切流、退役判定与回滚（#444）
- UI-SPECS.md：加载失败空状态、动效清单、无障碍
- TAG-PARAMS-SPEC.md：结构化标签参数词表、字段约束、来源置信度与筛选口径（Issue #144）
- SPECS-DRAFT.md：数据字段表、照片规格、状态规范、AI 接口形状（已定版确认）

## 工程
- ENGINEERING-SPECS.md：提交 PR、分支、权限、性能预算
- DEV-ACCEPTANCE-PROCESS.md：开发与验收流程定版，设计冻结到真机验收五步、分类容差、基准更新、并行规则与 PR 九步总流程（第九节）
- ELEMENT-CONTRACT-361x800.md：十五页元素契约，361x800 长期唯一坐标系，过渡期共同窗口和 812 换算方法
- ci-spec.md：CI 流水线、门禁、测试和视觉基线流程
- evals/README.md：Eval 影子回归集（Issue #433），19 张任务卡（T13-T19 旅程卡对 E2E 七条冒烟）、任务卡与报告 schema、fixture 登记与基线引用、影子运行器 scripts/eval-run.py 用法与报告锚点、过程指标 evals/process/README.md，影子运行不拦合入、不新增必需 CI
- IMPLEMENTATION-PLAN-DETAILED.md：实施计划，批次和逐 PR 目标依赖验收
- TEST-PLAN.md：测试计划，三层面门禁和覆盖率阈值
- COVERAGE-BASELINE.md：覆盖率基线冻结（B0，Issue #559），门禁与全量分子分母、七条主流程基线、排除清单、CI 与本地一致命令
- DEVICE-SELF-CHECK.md：真机自检清单和性能冒烟，双机分工、TalkBack、字体放大、毛玻璃降级、发版前真机抽检、记录模板。脚本在 tools/device-smoke.sh
- EMULATOR-SCREENSHOT-SPEC.md：本地手动整屏截图规范，含状态栏导航栏、亮暗对比、固定配置；不进 CI
- PROJECT-CONTROL.md：整体把控，进度、功能状态、发版和风险
- versioning.md：版本号规范
- RELEASE-UPGRADE-RUNBOOK.md：发版与应用内升级手册，打 tag、渠道发布、清单签名、首次安装、真机验证、停推和修复的照做步骤
- UPDATE-CHANNEL.md：公开更新渠道、签名清单和应用内一键升级流程
- visual-baseline.md：视觉基线流程
- issue-391-component-pilot.md：LoadingIndicator 与 ButtonGroup 价值判定结论（Issue #391，两项 1.0 前不进主线）
- REPO-STRUCTURE.md：仓库目录结构
- AGENTS.md：仓内协作约定，入仓放根目录

## 协作流程
- ../.github/pull_request_template.md：PR 描述模板，界面 PR 附改前改后截图
- COMMIT-CONVENTION.md：提交和 PR 标题规范
- ../.github/ISSUE_TEMPLATE/：问题模板
- labels.md：标签清单
- SPEC-CHANGELOG.md：规范变更记录，每次修改登记
- regression-from-real-use.md：她踩坑回归清单，真实失败编号、自动化守卫与真机缺口（Issue #662）
- SELF-CHECK-CHECKLIST.md：终审前自查清单与两段终审
- CHANGELOG.md：版本更新记录，说人话
- SECRETS-CHECK.md：入仓前密钥扫描结果
- AUDIT-20261217.md：决策落文档审计报告，逐条核对结果
- OPTIMIZE-AUDIT.md：规范优化审计，重复、冲突、缺失、过严分级和 CI 可执行性

## 调研参考（不入仓或进 docs 参考区）
- fluxdo-reference.md：FluxDO 架构规范参考
- github-android-ci-20261217.md、github-android-best-practice-20261217.md：GitHub Android CI 调研

## 资源（在 wardrobe-ui-set 目录）
十五页亮暗三十张 361x800 设计图为当前视觉真源；旧 visual-baseline 与 design-sheets 为旧视口证据。图标 SVG 三十八个共享集定版（#49），chevron-left、实心爱心、lock-open 缺失待补（D3）。logo 蝴蝶结裙优化版未定版未入仓。方案预览页与仓库规范每阶段同步。
