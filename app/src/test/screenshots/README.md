# 截图测试基准

361dp 宽、亮暗双份，固定数据。CI 只跑 verify，缺基准图判失败，不许现录现过。

- 新增页面：先写截图用例，本地跑 `./gradlew :app:recordRoborazziDebug` 录基准，人工核对后再提交。
- 基准变更：单独说明原因，PR 附改前改后同屏对比，人工确认后才许更新基准图。
- 命名：`页面-亮暗.png`，例如 `scaffold-light.png`、`components-dark.png`。
- 空、加载、失败状态分开截，不和正常态混一张。
- 差异图在 CI 的 screenshots 产物里，失败先看差异图再改代码，不许靠重跑变绿。
