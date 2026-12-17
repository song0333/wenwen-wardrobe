# 截图测试基准

固定 361x800 视口、亮暗双份，固定数据。所有基准图尺寸必须为 361x800，CI 先跑 scripts/check-screenshot-size.py 校验尺寸，再跑 verify，缺基准图判失败，不许现录现过。元素数值表用 scripts/measure-elements.py 生成，差值超过 1dp 超差不通过。

- 新增页面：先写截图用例，本地跑 `./gradlew :app:recordRoborazziDebug` 录基准，人工核对后再提交。
- 基准变更：单独说明原因，PR 附改前改后同屏对比，人工确认后才许更新基准图。
- 命名：`页面-亮暗.png`，例如 `scaffold-light.png`、`components-dark.png`。
- 空、加载、失败状态分开截，不和正常态混一张。
- 差异图在 CI 的 screenshots 产物里，失败先看差异图再改代码，不许靠重跑变绿。
