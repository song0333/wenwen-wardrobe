# 文文衣橱

> 用已有衣服做 AI 搭配的私人衣橱 App

朋友自用。录入已有衣服，AI 辅助搭配，让闲置衣服重新穿起来。只用已有衣服，不卖货、不导购。

**当前状态：** 开发中，测试版迭代。十五页设计基线已定，界面逐屏实现中。

| 亮色 | 暗色 |
| --- | --- |
| ![亮色汇总](visual-baseline/v0.1.0/亮色汇总-纯白-20261217.png) | ![暗色汇总](visual-baseline/v0.1.0/暗色汇总-暖黑-20261217.png) |

## 特性

围绕一条闭环：**录入快 → 推荐准 → 上身确认 → 穿了记录**。

- **录入快**：先录常穿约 30 件，连拍和相册批量，低置信度才进待确认，必填标签不超过 3 个
- **推荐准**：今日早上只确认一套，AI 理由一句话；搭配可锁定和替换，洗衣中和已收纳不进推荐
- **上身确认**：试穿页看上身、分解、图层，真人试穿只在定版时生成；洗牌左滑跳过、右滑喜欢
- **穿了记录**：周计划自动记已穿，统计只留利用率和闲置，不用愧疚话术

底部三 Tab：今日、衣橱、搭配。共十五页，亮色纯白、暗色暖黑，毛玻璃悬浮底栏。逐屏规范见[设计方案](docs/design-spec.md)。

## 快速开始

前置：Android 13 以上设备，JDK 17，Android Studio 或命令行 Gradle。

```bash
git clone https://github.com/song0333/wenwen-wardrobe.git
cd wenwen-wardrobe
./gradlew assembleDebug
./gradlew test
```

## 架构

Kotlin + Jetpack Compose，Material 3，包名 `com.wenwen.wardrobe`。数据全本地，Room 四表为唯一数据源，接口隔离预留同步；照片复制进 App 压缩三档，哈希命名。AI 推荐、识别、试穿三接口先用模拟数据并带演示标签，换真服务界面零改动。备份导出 ZIP，恢复先校验后动数据。

```text
app/              Android 代码
docs/             规范和计划
visual-baseline/  十五页基准图
design-sheets/    逐屏标注图
assets/           图标、logo、空状态
```

## 开发与测试

开工先读 [AGENTS.md](AGENTS.md) 和 [docs 索引](docs/INDEX.md)。PR 标题英文、描述中文；只有 UI 修改附前后对比图。细节见[工程规范](docs/ENGINEERING-SPECS.md)。

CI 全绿才合并：静态分析、单元测试、截图测试、构建。覆盖率门禁：领域和数据层行 80%、分支 70%，备份迁移 85%；截图十五页亮暗双份，对比度自动检查。细则见 docs 测试计划。

## 使用与发版

使用说明见 docs 使用文档（随十五页完整版补真实截图）。

语义化版本，测试版加 `-test.N`。打 tag 自动正式签名发 Release，标题只用版本号，APK 名 `wenwen-wardrobe-v版本号.apk`。仓库公开但不上应用商店；应用内升级走专用公开更新仓库 `song0333/wenwen-wardrobe-updates` 的签名清单和正式 APK，朋友首次手动安装并授权后，后续在 App 内检查、下载、校验并一键升级。里程碑：测试版看质感，十五页完整版，1.0.0 朋友正式使用。版本和升级规则见[版本规范](docs/versioning.md)，每次发版照[发版与应用内升级手册](docs/RELEASE-UPGRADE-RUNBOOK.md)执行。

## 许可

本项目采用 [GNU 通用公共许可证第 3 版（GPL-3.0）](LICENSE) 开源。你可以自由使用、复制、修改和分发本项目，包括商用；但分发修改版或衍生作品时，必须以同一许可证公开全部源代码。
