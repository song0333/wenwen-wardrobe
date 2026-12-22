# #439 结果全屏保存分享证据清单

基线 main `8944f471`，361x800 同数据亮暗。类型：修改已合入页面
（试穿展示区）加新增全屏查看。录制走正式入口
`record-screenshots.yml`（main 触发、branch 目标、scope=page
试穿），不造临时工作流。录制 run 51177537543（录制 target 为代码提交 828ec991，
scope=page 试穿，expected=22 recorded=186 changed=12）；
PNG 回填后未再改动，manifest 哈希校验为准，最终 head
锚点见 PR 正文 After 标注，与当前 head 一致。

## 截图账目 184→186

预期变化（展示区 Crop 改 Fit 加右上角全屏入口，凡显示上身图
的试穿基准）：

- tryon-content-light / tryon-content-dark
- tryon-done-light / tryon-done-dark
- tryon-queued-light / tryon-queued-dark
- tryon-generating-light / tryon-generating-dark
- tryon-sending-light / tryon-sending-dark

新增 2 张（正式入口点「全屏查看结果图」进入，演示图保存分享
禁用明示）：

- tryon-fullscreen-light / tryon-fullscreen-dark

实测不变：tryon-failed（失败态不显示上身图）、tryon-empty、
tryon-exploded、tryon-exploded4、tryon-consent、
privacy-tryon-configured 亮暗，其余分组未录制且代码未触及。
变化 12 张全部为预期（10 张展示区 Fit 加全屏入口、2 张新增
全屏），无关变化 0 张。

四件套：catalog 186（试穿组 20→22）、baseline-manifest 重算、
ci.yml Screenshot replay 计数 186、SCREENSHOT-BASELINE-FREEZE
同步 186。

## 数值清单（361dp）

| 元素 | 改前 | 改后 | 差值 | 结论 |
| --- | --- | --- | --- | --- |
| 展示区图片 | Crop 铺满裁头脚 | Fit 保比例完整显示，surface 留白 | 预期 | 验收明文不裁头脚 |
| 全屏入口 | 无 | 右上 44dp 触摸目标、32dp 深色圆钮、expand 图标 18dp | 新增 | 触摸目标达标 |
| 单品网格 | 5 件上二下三等 | 不动 | 0 | 口径不回退 |
| 全屏底 | 无 | 暖黑令牌底，亮暗同黑 | 新增 | 黑底 Fit |
| 全屏顶栏 | 无 | 返回 44dp、标题居中、复位常驻占位 | 新增 | 返回与系统返回一致 |
| 保存/分享按钮 | 无 | 双按钮各 min 48dp 高，140% 字体可增高换行 | 新增 | 演示禁用明示 |
| 缩放 | 无 | 1 到 4 倍，双击 2.5 倍，钳制不丢图 | 新增 | 单测钉住数学 |

## 保存分享口径

- 原字节：导入结果导出导入文件，已保存结果导出 MAIN 档
  WebP，与显示图绑定不回退；格式认文件头不认后缀。
- 保存：MediaStore Pictures/文文衣橱，IS_PENDING 发布后才
  报成功，失败删未完成记录；文件名带日期毫秒随机后缀，
  重复保存不覆盖；minSdk 33 不请求媒体权限，系统拦截给
  应用设置入口，不循环弹窗。
- 分享：FileProvider 既有文件临时读授权加 ClipData，真实
  MIME，取消不报错；file_paths 只新增 tryon-results 窄路径。
- 隐私：用户主动点保存才写相册；不触发重生成，不改云端
  删除、ack 与本地保留。

## 未验证

真机整圈（荣耀保存到相册可见、分享到微信、双指手势、旋转
分屏、140% 字体、权限拦截设置路径）归集中验证清单 #467，
不在本 PR 冒充已验。
