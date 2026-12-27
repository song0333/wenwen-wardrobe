# 截图测试基准

固定 361x800 视口、亮暗双份，固定数据。所有基准图尺寸必须为 361x800，CI 先跑 scripts/check-screenshot-size.py 校验尺寸，再跑 verify，缺基准图判失败，不许现录现过。元素数值表用 scripts/measure-elements.py 生成，差值超过 1dp 超差不通过。

- 新增页面：先写截图用例，本地跑 `./gradlew :app:recordRoborazziDebug` 录基准，人工核对后再提交。
- 基准变更：单独说明原因，PR 附改前改后同屏对比，人工确认后才许更新基准图。
- 命名：`页面-亮暗.png`，例如 `scaffold-light.png`、`components-dark.png`。
- 空、加载、失败状态分开截，不和正常态混一张。
- 差异图在 CI 的 screenshots 产物里，失败先看差异图再改代码，不许靠重跑变绿。

## 冻结口径（Issue #387）

208 张基准已冻结（#645 片3 新增扫码导入与扫码解码失败态亮暗共 4 张、片2 新增输入短码与短码兑换失败弹窗亮暗共 4 张；计数以 catalog expectedImageCount 为准）：环境契约见 ScreenshotBaselineEnvironment.kt 与 docs/SCREENSHOT-BASELINE-FREEZE.md，逐张清单见 docs/screenshot-baseline/catalog.json，哈希 manifest 见同目录 baseline-manifest.json。CI Screenshot replay job 两遍独立复录逐字节校验；差异先按三分类归因，不许先重录。新增或纠正基准须同步 catalog 并重新生成 manifest，CI 只校验不自动刷新。
