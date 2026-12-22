# #438 单一动态状态区证据清单

基线 main `972f5762`，361x800 同数据亮暗。录制走正式入口
`record-screenshots.yml`（main 触发、branch 目标、scope=all），
不造临时工作流。最终录制 run 51094514279（target d620ed63，expected=172 recorded=172 changed=18）。

## 截图账目 166→172

预期变化 12 张（副标题删除、状态区合并、底部手动小字与通知行消失）：

- tryon-content-light / tryon-content-dark
- tryon-exploded-light / tryon-exploded-dark
- tryon-exploded4-light / tryon-exploded4-dark
- tryon-generating-light / tryon-generating-dark（摆拍改状态注入：
  生成中加已等待加取消加刷新，三步细线消失）
- tryon-failed-light / tryon-failed-dark（失败原因加再试一次加
  手动发送次动作进状态区）
- tryon-empty-light / tryon-empty-dark（仅副标题消失，空状态本体不变）

新增 6 张（五态补齐发送、排队、完成）：

- tryon-sending-light / tryon-sending-dark
- tryon-queued-light / tryon-queued-dark
- tryon-done-light / tryon-done-dark

预期不变且实测不变：tryon-consent 亮暗、privacy-tryon-configured
亮暗、match-content / match-real 亮暗（红点默认关，演示摆拍无
未读）、theme-font 亮暗、其余今日/衣橱/录入/设置/风格/组件全部。
无关变化 0 张。

四件套：catalog 172（试穿组 14→20）、baseline-manifest 重算、
ci.yml Screenshot replay 计数 172、SCREENSHOT-BASELINE-FREEZE
与 PREFLIGHT 同步 172。

## 数值清单（361dp）

| 元素 | 改前 | 改后 | 差值 | 结论 |
| --- | --- | --- | --- | --- |
| 顶栏副标题 | AI 生成示意一行 | 删除 | 高度减小 | 预期，验收明文 |
| 状态区 | 状态行 44dp 加三步细线约 44dp 加主按钮加手动小字 44dp | 状态行 min 44dp 加主按钮，手动仅失败/未配置次动作 44dp | 底部占用减小 | 展示区变高，不遮网格 |
| 状态文案 | 15sp/18sp 最多 2 行 | 15sp/18sp 最多 4 行 | 长文案不截断 | 140% 字体真机走查归 #467 |
| 取消/刷新触摸目标 | 44dp | 44dp | 0 | 达标 |
| 主按钮 | 全宽标题加副文案 | 同几何，副文案人话 | 0 | 禁用占位不跳布局 |
| 搭配入口红点 | 无 | 8dp 蜜桃粉圆点，按钮几何不变 | 0 | 未查看时才显示 |

## 未验证

真机整圈（乐观反馈手感、已等待走字、自动切上身、离开红点、
140% 字体、亮暗）归集中验证清单 #467，不在本 PR 冒充已验。
