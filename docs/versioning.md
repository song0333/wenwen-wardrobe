# 文文衣橱版本号与升级规范

## 格式

版本名（versionName）用语义化版本：`主版本.次版本.修订号`，如 `1.2.3`。
构建号（versionCode）从版本名推导：`主*10000 + 次*100 + 修订`，如 `1.2.3 → 10203`。

## 递增规则

- 修订号：修 bug、小调整，不加功能。`1.2.3 → 1.2.4`
- 次版本：加功能，向后兼容。`1.2.4 → 1.3.0`，修订号归零。
- 主版本：大改版、数据结构不兼容、界面推倒。`1.3.0 → 2.0.0`，次版本和修订号归零。

## 预发布

测试版加后缀：`0.1.0-test.1`、`0.1.0-test.2`。
- 0.x 阶段：功能未定型，随意递增次版本。
- 1.0.0：朋友正式日常使用的第一版。
- 预发布构建号：`主*10000 + 次*100 + 修订` 后再乘 10 加测试序号，如 `0.1.0-test.2 → 1002`。正式版构建号必须大于同版本所有测试版。

## Tag 规则

- 发版 tag：`v1.2.3`，与版本名严格一致，CI 从 tag 推导 versionName 和 versionCode，不手写。
- 测试 tag：`v0.1.0-test.2`。
- tag 一旦推送不删除、不移动。发错了递增修订号重新发。

## APK 命名

`wenwen-wardrobe-v1.2.3.apk`，测试版 `wenwen-wardrobe-v0.1.0-test.2.apk`。文件名带版本，永不覆盖同名文件。

## 变更记录

每次发版在 CHANGELOG.md 写一条：版本号、日期、改了什么（用户能看懂的话）。Release 说明直接引用该条。

## 硬规则

1. versionCode 只增不减，任何情况下不倒退。
2. 同一 versionCode 只对应一个 APK，构建后不重打同号包。
3. 签名密钥不变，换签名等于换 App，朋友数据全丢。
4. 版本号在 tag 里定，代码里不写死，CI 注入。

## 应用内升级渠道（2026-12-17 定版）

- 唯一渠道：公开仓库 `song0333/wenwen-wardrobe` 的 GitHub Releases。不上应用商店，不另建公开更新仓库。App 内不放 GitHub 令牌，只通过 HTTPS 读取公开 Release 和资产。
- 双渠道：`test` 渠道先给开发验收机，`stable` 渠道再给朋友使用机。同一 APK 晋升渠道时不重打、不改 versionCode，只更新签名清单的渠道状态；朋友机默认只看 `stable`。
- 每个 Release 必须同时挂正式签名 APK、`update-manifest.json` 和清单分离签名。清单至少写 schemaVersion、channel、packageName、versionName、versionCode、minSdk、publishedAt、apkFileName、apkUrl、apkSize、apkSha256、changelog、mandatory、status。清单签名私钥只进发版环境，客户端只内置公钥。
- App 检查顺序固定：HTTPS 读取清单，验证清单签名，核对包名 `com.wenwen.wardrobe`、渠道、最低系统和 versionCode 大于当前版本；下载后核对文件大小和 SHA-256，再核对 APK 签名证书与当前 App 一致。错包、降级、哈希不符、签名不符一律拒绝安装并保留当前版本。
- 体验口径：首次手动安装带升级功能的版本，并由用户授权安装应用。后续启动时和 WorkManager 周期任务在后台检查下载，下载完成后在应用内提示一键升级。系统允许且满足免确认条件时可以免确认；不把完全静默写成保证，不模拟点击，不绕过系统确认。
- 停推机制：清单 `status` 可标 `withdrawn`，客户端跳过已撤回版本。发错版不删 tag、不删 Release、不覆盖同名 APK；立即停推问题版本，递增版本号发修复版。数据结构变更必须向前兼容，旧数据新版能读。
- 验证门禁：升级功能合入前至少验荣耀 Magic6 和一加 Ace 2 Pro 旧版升新版、数据保留、断网续传或重试、取消安装、空间不足、错包拒绝、降级拒绝、test/stable 渠道隔离。安全或数据项失败就阻断发布。
