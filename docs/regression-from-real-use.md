# 她踩坑回归清单：真实失败变自动化守卫

文文酱和用户在真机上踩过的坑，修复合入后登记在这里。每条要能一眼回答：当时怎么发生的、现在靠哪条自动化检查守住、在哪个 CI job 里跑、还剩什么没守住。目标不是多一份文档，而是把真实失败变成可追溯、可运行、会提醒回归的检查（Issue #662，用户 2026-12-28 确认推进）。

## 登记规则

- 编号 R-01 起，只增不复用；重复反馈合并到同一编号，不新开。
- 新反馈 48 小时内入清单：北京时间起算，首次反馈为起算事件；夜间反馈次日晨间登记，时限仍从首次反馈算。根因未查清也先登记，状态写「定位中」。
- 每条字段固定：编号、状态、负责人、首次反馈日期、反馈人、设备、App 版本、现象、根因一句话、修复 PR、守卫类型（单测 / Compose UI 测试 / Maestro / 真机清单）、守卫文件路径与用例名、所在 CI job、最近一次通过证据（提交 SHA、workflow/job 名、用例名，不只贴 run 链接）、已知缺口及归属 Issue、最后核对时间。
- 状态机：已登记 / 定位中 / 已修复 / 已自动守住 / 部分守住（自动化守住一部分、整圈旅程有缺口）/ 仅真机守住 / 已关闭。没有守卫不许写「已守住」；单测通过不冒充整圈旅程证明，已有自动化守卫与整圈缺口分开报。
- 修复合入时补齐修复 PR、守卫用例和 CI job。修 Bug 的 PR 在描述「回归守卫」段写清单编号（新坑先登记新编号）加新增或复用的用例路径；确实无法自动化的写明原因和真机验收归属；纯文档、纯文案 PR 写「不涉及行为回归」豁免。第一阶段合规审计只提醒不拦合入（scripts/compliance-audit.py 输出 WARN），拦截强度变化另经用户确认并登记 SPEC-CHANGELOG。
- 每周巡检顺带核对清单与测试文件是否还对得上，文件改名或删除当轮点名。
- Maestro 现有七条流程（e2e/flows/01 至 07）是非必需检查，失败可见但不拦合入；升必需归 #564 单独裁决，本清单不改这个口径。
- 不把文文酱真实照片或配置令牌放进本清单。

## 总览

| 编号 | 真实失败 | 状态 | 修复 PR | 自动化守卫（必需 Test job） | 整圈/真机缺口 |
|---|---|---|---|---|---|
| R-01 | 一加应用内更新报签名校验失败 | 部分守住 | #646 | Ed25519VerifyTest、UpdateManifestTest | 旧版应用内更新整圈、真机归 #467 |
| R-02 | 试穿配置导入在一加上报签名验证不过 | 部分守住 | #646、#648、#649 | TryOnConfigImport402ControllerTest、TryOnConfigCode645Test、TryOnConfigQr645Test、TryOnQrImageDecoder645Test | 真机扫码/短码/电信直连整圈归 #467 |
| R-03 | 进主界面重复弹旧试穿单「试穿图好了」横幅 | 部分守住 | #658 | TryOnBanner628Test | 冷启/回前台真机复核归 #467 |
| R-04 | 衣橱详情返回一级页，搜索框自己播收缩动画 | 部分守住 | #659 | WardrobeSavedStateTest、WardrobeSearchCapsuleScreenTest、WardrobeHostScreenTest | 首帧无中间展开帧的真机观感归 #467 |
| R-05 | 「用它搭一套」疑似直达试穿，根因为连点穿透 | 部分守住 | #660 | ClickThroughGuard657Test | 真机连点手感归 #467 |
| R-06 | 类别二级页「用它搭一套」落搭配页，应直达试穿预览 | 部分守住 | #671 | LockGate563Test、MatchSwap669Test、ClickThroughGuard657Test | 真机直达与返回落点归 #467 |
| R-07 | 试穿预览「换一套」灰色禁用点不动 | 部分守住 | #671 | MatchSwap669Test、TryOnSwap669UiTest | 真机换套手感与无备选提示归 #467 |

最近一次通过证据：R-01 至 R-05 提交 444da07（#660 合入后 main），CI Test job 成功，run https://github.com/song0333/wenwen-wardrobe/actions/runs/52224879152 ；R-06、R-07 提交 0b9aab53（#671 合入后 main），七项必需 CI 全绿，run https://github.com/song0333/wenwen-wardrobe/actions/runs/52280950976 ，2026-12-28 核对。后续每条以各自最近一次 CI 通过为准更新。

## R-01 一加应用内更新签名校验失败

- 状态：部分守住；负责人：Marley；最后核对：2026-12-28。
- 首次反馈：2026-12-27，文文酱，一加 Ace 2 Pro，App 版本 test.41（应用内更新到新版时失败）。
- 现象：应用内更新报签名校验失败，升不上去，只能手动安装新版一次。
- 根因：验签依赖系统 Ed25519 实现，一加 Android 13 上不可用，校验恒失败。
- 修复 PR：https://github.com/song0333/wenwen-wardrobe/pull/646 （自带 Ed25519 验签）。
- 守卫：单测，必需 Test job。app/src/test/java/com/wenwen/wardrobe/crypto/Ed25519VerifyTest.kt（rfc8032VectorsVerify、tamperingIsRejected、jdkSignedMessagesVerify 等）；app/src/test/java/com/wenwen/wardrobe/update/UpdateManifestTest.kt（verifyEd25519SignatureAndRejectTampering、parseValidateAndCompareVersion 等）。
- 已知缺口：没有从旧版应用内更新到新版的整圈旅程检查；一加真机整圈归 #467。发版前由验收人（用户/Marley）在 #467 清单复核。

## R-02 试穿配置导入签名验证不过

- 状态：部分守住；负责人：Marley；最后核对：2026-12-28。
- 首次反馈：2026-12-27，文文酱，一加 Ace 2 Pro，App 版本 test.41。
- 现象：导入试穿配置文件报签名验证不过，配置进不去。
- 根因：与 R-01 同源，验签依赖系统 Ed25519 实现，一加上不可用。
- 修复 PR：https://github.com/song0333/wenwen-wardrobe/pull/646 （验签收口）；扫码/短码入口 https://github.com/song0333/wenwen-wardrobe/pull/648 、https://github.com/song0333/wenwen-wardrobe/pull/649 。
- 守卫：单测，必需 Test job。app/src/test/java/com/wenwen/wardrobe/TryOnConfigImport402ControllerTest.kt、TryOnConfigCode645Test.kt、TryOnConfigQr645Test.kt、TryOnQrImageDecoder645Test.kt（文件导入、短码、扫码三入口的成功与失败路径）。
- 已知缺口：真机扫码、输短码、电信直连兑换整圈未验，归 #467。

## R-03 旧试穿单就绪横幅重复弹

- 状态：部分守住；负责人：Marley；最后核对：2026-12-28。
- 首次反馈：2026-12-27，用户，真机（型号与版本未记录）。
- 现象：没新生成，进主界面却弹「试穿图好了」横幅，冷启反复弹。
- 根因：旧单未查看标记残留，横幅去重只在内存、且无过期，每次冷启复弹。
- 修复 PR：https://github.com/song0333/wenwen-wardrobe/pull/658 （落盘去重、72 小时过期、查看清标记）。
- 守卫：单测，必需 Test job。app/src/test/java/com/wenwen/wardrobe/TryOnBanner628Test.kt（bannerShownAndUnseenTimePersistAcrossReopen、staleUnseenKeepsDotButNoBanner、legacyUnknownDiscoveryTimeNoBanner、viewElsewhereClearsOnlyMatchingIdentityAndHash 等）。
- 已知缺口：冷启/回前台真机复核归 #467。

## R-04 详情返回搜索框误播收缩动画

- 状态：部分守住；负责人：Marley；最后核对：2026-12-28。
- 首次反馈：2026-12-28，用户，真机（型号与版本未记录）。
- 现象：衣橱深处进详情再返回一级页，搜索框自己播一遍没人触发的收缩动画。
- 根因：搜索收展状态不在保存态，重建恒展开，锚点恢复跳深处后位置校正当面播动画。
- 修复 PR：https://github.com/song0333/wenwen-wardrobe/pull/659 （手势状态进保存态原样恢复）。
- 守卫：单测与 Compose UI 测试，必需 Test job。app/src/test/java/com/wenwen/wardrobe/WardrobeSavedStateTest.kt、WardrobeSearchCapsuleScreenTest.kt、WardrobeHostScreenTest.kt。
- 已知缺口：首帧无中间展开帧的真机观感归 #467。

## R-05 连点穿透直达试穿

- 状态：部分守住；负责人：Marley；最后核对：2026-12-28。
- 首次反馈：2026-12-28，用户，真机（型号与版本未记录）。
- 现象：衣橱详情点「用它搭一套」，疑似直接跳虚拟试穿页，没停在搭配页。
- 根因：直切搭配页无动画，旧页主按钮与搭配页底部试穿按钮纵向重叠，快速连点第二下穿透落到新页同位置按钮。
- 修复 PR：https://github.com/song0333/wenwen-wardrobe/pull/660 （切换后 350ms 指针屏蔽窗口）。
- 守卫：单测，必需 Test job。app/src/test/java/com/wenwen/wardrobe/ClickThroughGuard657Test.kt（guardWindowBoundaries：窗内第二下被吞、窗外点按正常）。
- 已知缺口：真机连点手感归 #467。

## R-06 类别二级页用它搭一套落点

- 状态：部分守住；负责人：Marley；最后核对：2026-12-28。
- 首次反馈：2026-12-28，用户，真机（型号与版本未记录）。
- 现象：衣橱类别二级页底部点「用它搭一套」进搭配页，用户定版应直达虚拟试穿预览，锁定该件、其他部位可换。
- 根因：类别页入口复用 DetailUse 预锁定，成功无条件切搭配页且不补空位。
- 修复 PR：https://github.com/song0333/wenwen-wardrobe/pull/671 。
- 守卫：单测，必需 Test job。LockGate563Test（CategoryUse 补空位、包配饰不跳）、MatchSwap669Test（只保留本件锁定）、ClickThroughGuard657Test（直达试穿连点屏蔽）。
- 已知缺口：真机直达试穿、返回回类别二级页、旧锁清理的整圈旅程未验，归 #467。

## R-07 试穿换一套灰色禁用

- 状态：部分守住；负责人：Marley；最后核对：2026-12-28。
- 首次反馈：2026-12-28，用户，真机（型号与版本未记录）。
- 现象：虚拟试穿预览页「换一套」灰色无法点击，有锁定件时也点不动。
- 根因：按钮启用条件要求 outfitCount>1，宿主只带单套进试穿，恒禁用。
- 修复 PR：https://github.com/song0333/wenwen-wardrobe/pull/671 。
- 守卫：单测与 Compose UI 测试，必需 Test job。MatchSwap669Test（锁定不动、留空不回填、空槽补位、无备选不改状态、连衣裙互斥）、TryOnSwap669UiTest（单套可点、无备选明示、不传回调旧禁用）。
- 已知缺口：真机换套手感、生成中禁用、今日/心动入口换套整圈未验，归 #467。
