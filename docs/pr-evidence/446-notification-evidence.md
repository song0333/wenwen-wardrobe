# #446 完成通知证据清单

基线 main `77e05dc`，361x800 同数据亮暗。类型：新增界面元素
（权限说明弹窗、回 App 就绪横幅）。录制走正式入口
`record-screenshots.yml`（main 触发、PR 482 目标、scope=page
试穿），录制 run 51202846914，target head `0f95996`，
expected=26 recorded=190 changed=4。PNG 回填后代码未再改动，
最终 head 锚点见 PR 正文 receipt，与当前 head 一致。

## 截图账目 186→190

新增 4 张（预期变化）：

- tryon-notification-ask-light / tryon-notification-ask-dark
  （首次点生成权限说明：标题、正文、继续但不通知与
  允许通知并继续双按钮，文案不溢出）
- tryon-ready-banner-light / tryon-ready-banner-dark
  （非试穿页顶部就绪横幅：试穿图好了点开看上身效果加知道了）

实测不变：试穿组既有 22 张录制零变化（report changed=4
全为新增），无关变化 0 张。

四件套：catalog 190（试穿组 22→26）、baseline-manifest 重算、
ci.yml Screenshot replay 计数 190、SCREENSHOT-BASELINE-FREEZE
同步 190。

## 数值清单（361dp）

| 元素 | 改前 | 改后 | 差值 | 结论 |
| --- | --- | --- | --- | --- |
| 权限说明 | 无 | 标题加正文加双按钮，复用 AlertDialog 样式 | 新增 | 两选项都继续生成 |
| 就绪横幅 | 无 | 顶部圆角条，文案加知道了，复用顶部提示令牌 | 新增 | 点开直达上身 |
| 试穿页既有元素 | 基准 22 张 | 录制零变化 | 0 | 口径不回退 |

## 通知口径

- 文案固定标题试穿图好了、正文点开看上身效果，不含照片与
  单品名，锁屏公开版只说试穿图好了，单测钉住。
- 多单身份靠 tag=recordId 区分，深链序号同毫秒严格递增。
- 真机通知栏、锁屏、点击直达与三路演练归集中清单 #467，
  本清单不冒充已真机验证。
