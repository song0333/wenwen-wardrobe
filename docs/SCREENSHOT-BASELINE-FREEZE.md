# 截图基准冻结（Issue #387）

224 张 Roborazzi 基准图（#675 片2 新增更新/关于页亮暗 4 张、片1 删隐私体验日志亮暗 2 张、试穿设置基准改名；#631 新增顶部浮层四档语义徽章亮暗 8 张、#651 新增类别二级页封面、介绍页与 140% 字体亮暗 6 张、#645 片3 新增扫码导入与扫码解码失败态亮暗共 4 张、片2 新增输入短码与短码兑换失败弹窗亮暗共 4 张、#627 新增衣橱底栏隐藏与回顶亮暗 4 张、是依赖升级（#388）的回归标尺（#613 新增毛玻璃今日页亮暗 2 张、#549 新增搜索胶囊飞行中间帧亮暗 2 张、#536 删锁定抽屉真实态亮暗 2 张、新增今日选中锁定态与状态浮层态亮暗 4 张，#525 删试穿分解亮暗 4 张、新增确认段亮暗 2 张，#520 新增搭配扇形菜单展开亮暗 2 张、#446 新增完成通知权限说明与就绪横幅亮暗 4 张、#439 新增试穿结果全屏亮暗 2 张、#338 新增裁剪旋转编辑器亮暗 2 张、#438 新增试穿状态区发送/排队/完成亮暗 6 张、#402 新增试穿已配置亮暗 2 张、#400 新增更新日志二级页亮暗 2 张、#336 新增录入质检软提示与待确认质检提示亮暗 4 张、#337 新增录入近似图提示亮暗 2 张、#122 新增字体三档证据 10 张：主题页 80% 亮暗 2 张加今日/衣橱/搭配/详情 140% 内容页亮暗 8 张）。本文件登记冻结环境、分组、判定流程与冻结 SHA 口径。基准不可信，漂移就无法归因；冻结后任何差异先分类，不许先重录。

## 冻结口径 S、F、U

- S（起点）：`e80087a88cdb86c719593c9e7d1f8ed04b294b01`，#385/#386 合入后的 main。catalog 的 origin 与 correction 都相对 S。
- F（冻结）：本 PR squash 合入后的 main SHA。F 是 #388 升级对比锚点。F 包含 manifest 本身，不写进 manifest，合入后在 Issue #387 评论登记 S、F、manifest SHA-256、CI run 与被测 head。不打 tag。
- U（升级候选）：#388 基于 F 变基，在 F 与 U 两份不可变代码上分别跑复录对比，不拿当天 main 当旧版。吸收 F 后业务改动须重新对齐共同基线并显式更新锚点，禁止混入业务变化又全归因升级。

## 环境矩阵（显式固定，同值不换设备）

数值来自 2026-12-21 tona 实测原生效值，本次只把隐含默认值写显式。契约源代码是 `ScreenshotBaselineEnvironment.kt`，两个截图类与环境探针共用；渲染前固定并断言，漂移先红并报实际值。

| 项 | 冻结值 | 固定方式 |
|---|---|---|
| 视口 | 361x800dp，361x800px | qualifiers `w361dp-h800dp` |
| SDK/渲染 | sdk 34、GraphicsMode.NATIVE、Robolectric 4.13、Roborazzi 1.76.0 | @Config 与依赖版本 |
| 密度 | densityDpi 160、density 1.0、mdpi | qualifiers 补 `mdpi`，探针断言 |
| 方向 | portrait | qualifiers 补 `port`，探针断言 |
| 字体 | 系统 fontScale 1.0；应用 contentFontScalePercent 默认 100，theme-font 80/100/140 与内容页 font140 是测试变量不抹平 | @Config fontScale=1.0f，探针断言 |
| locale | 资源与 JVM 均为 en-US | qualifiers `en-rUS`；replay worker 传 user.language/user.country；渲染前 Locale.setDefault(US) 并断言 |
| 时区 | UTC | replay worker 传 user.timezone=UTC 与 TZ=UTC；渲染前 TimeZone.setDefault(UTC) 并断言 |
| 日期 | today 固定 12月20日 星期日，scaffold 固定 12月21日 星期一（各自与旧基准图一致） | WenwenApp dateLine 注入，生产不传走真实日期 |
| 数据 | demo 夹具写死，createdAt 等固定 | 既有夹具，不引入随机 |
| 构建/CI | ubuntu-24.04、Temurin JDK17 | runner image version 见 CI run 日志；镜像升级视为环境变更须复核 |
| 判定 | PNG 逐字节一致（零差异） | Roborazzi changeThreshold=0f；replay 双遍与已提交基准逐字节比较。今日整屏图本地对比的通道差口径是整屏范围，不适用于本冻结基准，不混用 |

延后登记：多 SDK/density/locale/JDK 扩展矩阵、容器化渲染平台、Finalize 定版确认与设置二级五页欠基准（优先级见 Issue #387 准备评论，随对应页面 PR 补）。真机整屏不在本基准范围，按 EMULATOR-SCREENSHOT-SPEC 本地手动口径。

## #358 治理收口（2026-12-23）

清单完整性与环境证据按本文件口径闭合：catalog、磁盘 PNG、测试 capture 引用三集合精确相等且非空，manifest 由脚本重算校验，零基准、零引用、缺图明确失败；Roborazzi 版本以 Gradle 依赖为真源，FREEZE 登记值、根插件版本、manifest 环境值由 `scripts/screenshot-baseline-manifest.py --check` 机器核对一致，漂移即红，不靠人工记。阈值统一为零差异（changeThreshold=0f、replay 逐字节），旧 0.01f 与 ci-spec 通用 0.1% 表述不再适用于冻结基准。执行缓存不单独建冷热耗时台账，CI 缓存与 timeout 维持现状，耗时异常时按 run 日志归因再查。真机性能预算（冷启动、内存、APK、网格滚动）口径与记录模板在 DEVICE-SELF-CHECK，实测记录随 1.0 前双机全量自检产出，本收口不冒充已实测。

## 分组与高风险

catalog 在 `docs/screenshot-baseline/catalog.json`：224 张逐张登记 path、producer、group、theme、riskTags、origin、fixture、correction。分组计数：今日 20、衣橱 46、搭配 36、试穿 24、录入 54、设置 28、风格 4、组件 12。core-gate 高风险 70 张（#525 删分解 4 张、新增确认 2 张、#613 新增毛玻璃 2 张后），其余 154 张同等参加全量复录，不删除、不伪称已证明。manifest 在 `docs/screenshot-baseline/baseline-manifest.json`，由 `scripts/screenshot-baseline-manifest.py --write` 确定性生成，CI 只 `--check` 不自动刷新。

补欠 3 张：async-photo-states 亮暗（用例已引用无文件；三态同屏修正后生成）、import-empty-dark（新增用例）。标 newly-added，只证明冻结时点起的变化，不声称历史上一直正确。

冻结纠正 9 张过期 light：favorites-empty、import-muse-summary、manual-empty-form、scaffold、selector-empty、settings、shuffle-finished、update-dialog、wardrobe-error（均为 light）。全量复录实测其余 142 张旧图逐字节一致，证明环境显式化无损；9 张差异逐张登记在 catalog correction 字段（像素数与原因），scaffold-light 为更早版式。证据图 detail-lock-match-dark 同步纠正（差 513px）。

## 可复现证明

CI 独立 job `Screenshot replay`（与对比-only 的 Screenshot tests 分开）：保存已提交基准，删图后两遍独立 Gradle/Test worker 进程全量 record 224 张，每遍与已提交基准逐字节比较，第二遍再与第一遍比较；路径集合精确 224；tracked 文件副作用必须为空，untracked 只允许声明的 docs/pr-evidence/365-after 与 tryon-import 弹窗亮暗证据图。失败上传候选图与差异清单。不设通过性豁免，不 continue-on-error，不降阈值，不重试到绿。tona 只做预检，权威证据在 CI。

合入判据：六项必需检查全绿，且 Screenshot replay 在终审绑定的最终 head 上实际执行并成功；skipped、cancelled、旧提交成功不算通过。replay 未进分支保护必需名单，提升须用户确认，当前是人工门禁残余风险。

## 差异三分类

每个差异先保留旧图、新图、差异清单、SHA 与环境指纹再分类，不得先重录。

1. 字节一致：直接通过。
2. 两遍复录一致但不同于基准（稳定漂移）：环境噪声与预期变化在此区分。随环境因素变化或未定位的标待归因，修环境后重跑，不更新基准；可关联明确依赖或产品变更并逐组确认的，在 #388 登记原因与审阅结论后有意更新。
3. 两遍复录不一致或产物不完整（确定性失败）：回归或用例不确定，阻断合入，修确定性后复测，不靠扩阈值、删样本、重录掩盖。截止仍无法解释的按回归处理。
