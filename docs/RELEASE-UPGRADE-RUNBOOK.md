# 文文衣橱发版与应用内升级手册

这份手册记录每次发版时照着执行的完整流程：选版本号、打 tag、生成签名清单、发布到更新渠道、首次安装、应用内升级验证、停推和修复。以后找不到发版流程时，先打开本文件。版本号规则看 [versioning.md](versioning.md)，渠道与校验原理看 [UPDATE-CHANNEL.md](UPDATE-CHANNEL.md)。

## 先记住四件事

1. 源码仓库是 `song0333/wenwen-wardrobe`，已经公开。源码仓库的 Release 保存每次发版记录。
2. 更新仓库是 `song0333/wenwen-wardrobe-updates`，已经公开。更新仓库只放签名清单、清单签名和正式 APK。
3. App 不上应用商店。朋友第一次手动安装带升级功能的版本，并授权文文衣橱安装应用。以后朋友在 App 内检查、下载、校验，再点系统安装确认。
4. tag 一旦推送就不删除、不移动。发错版本时先停推，再递增版本号发修复版。已经装上问题版本的用户不能降级，只能升级到更高的修复版。

## 渠道怎么选

| 渠道 | 清单地址 | 给谁用 | 版本名例子 |
| --- | --- | --- | --- |
| 测试版 `test` | `channels/test/manifest.json` | 开发验收机，先验证新版 | `0.1.0-test.7` |
| 稳定版 `stable` | `channels/stable/manifest.json` | 朋友使用机，只放验证通过的版本 | `0.1.0` |

当前实现按版本名自动决定渠道：版本名带 `-test.` 时进测试渠道，其他正式版本进稳定渠道。设置页默认选稳定版，用户可以切换到测试版，切换结果保存在本机。

当前实现还不能把同一个测试 APK 直接改成稳定清单。清单里的渠道字段参与 Ed25519 签名，改渠道后旧签名失效。稳定版需要打正式版本 tag，由 Release workflow 重新构建并生成稳定渠道签名清单。以后如果实现同包晋升，必须先补清单重签流程和验证，再更新本手册。

## 发版前检查

发版前逐项确认：

- 要发布的代码已经通过 PR 合入 `main`，本地仓库已经拉取最新 `main`。
- CI 五项必需检查已经通过：Detect changes、Lint、Test、Screenshot tests、Build。
- `CHANGELOG.md` 已经写好本次版本的用户说明。Release 说明和应用内清单共用这一条详细日志，发版脚本提取不到条目会直接失败。
- 新版本号大于所有已经发布的版本号，versionCode 只增不减。
- 数据结构变化能读取旧数据。升级后数据不能丢。
- 本次版本要先给开发验收机时使用测试版。朋友使用机只接收稳定版。
- 密钥只在 GitHub Actions Secrets 里。不要把 keystore、密码、清单私钥写进仓库、聊天记录或命令输出。

当前 Release workflow 使用这些 Secrets，只记录名称，不记录值：

- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`
- `UPDATE_MANIFEST_PRIVATE_KEY`

## 第一步：选版本号

版本名使用语义化版本。测试版加 `-test.N`，需要小修订时可以使用 `-test.N.M`。

例子：

| tag | versionName | versionCode | 渠道 |
| --- | --- | ---: | --- |
| `v0.1.0-test.5` | `0.1.0-test.5` | `100050` | `test` |
| `v0.1.0-test.6` | `0.1.0-test.6` | `100060` | `test` |
| `v0.1.0-test.4.2` | `0.1.0-test.4.2` | `100042` | `test` |
| `v0.1.0` | `0.1.0` | `100999` | `stable` |

versionCode 由 tag 自动推导，代码里不手写。旧版 `0.1.0-test.4.1` 的实际 versionCode 是 `100`。后续版本从 `100042` 起继续递增，不会触发降级拒绝。

## 自动发版（测试版，Issue #285）

测试版不用再手动打 tag 和同步渠道。发版 PR 把新版本号与详细更新日志写进 `CHANGELOG.md` 并合入 `main` 后，`.github/workflows/auto-release.yml` 自动执行：

1. 检测 `CHANGELOG.md`「未发布」之后、第一个稳定版标题之前的测试版标题。首候选是稳定版时一律不自动发，稳定版标题之下的旧测试版也不补发；标题标草稿/未发布的版本永不自动发；新 tag 只打大于已有最高测试 tag 的版本，不倒退。
2. 检测判定待发后，先把全部待发 tag 按版本升序一次打齐：每个 tag 绑该版本标题去掉草稿标记后首次进入 `CHANGELOG.md` 的提交（草稿期提交不绑，已有 tag 不移位），任一 tag 推送失败立即停、高版不越过低版。然后每个版本在自己的矩阵腿里逐个处理（串行、互不取消），同工作流调用 `release.yml` 构建签名 APK、生成签名清单、发布源码仓库 Release（GITHUB_TOKEN 推的 tag 不会二次触发 tag 工作流，所以必须同工作流串联）。自动链路强制 test 渠道：tag 不是测试版或清单渠道写 stable 一律拒绝，永远写不了朋友机 stable 渠道。手动打 tag 与自动调用同一 tag 落进同一并发组串行，不并发竞争。
3. 断点补齐：某版本构建或同步中途失败，下一次运行会按「tag 已打但 Release 不完整」或「Release 完整但渠道 versionCode 没跟上」重新纳入补齐。低版失败、高版先同步渠道把渠道推过它时，低版仍补齐源码与更新仓 Release，渠道清单防倒退不动，不永久漏发。detect 同时查更新仓逐版完整性与清单批次：低版源码完整但同步更新仓失败、被高版渠道越过后不退出补齐集，更新仓缺版或旧批次与源码失配都重新纳入补同步。同版换批后渠道清单提交失败时，渠道 versionCode 等于本版但清单还是旧批次，detect 核对渠道清单原文哈希与源码批次，失配同样重新纳入补同步，不退出补齐集。完整口径三处一致（`scripts/verify-release-assets.py`）：非草稿、精确 APK 名、清单字段与渠道与 versionCode 推导、APK 哈希与大小、Ed25519 签名全对；`--clobber` 中途失败留下的新旧混批资产判不完整重打，发布先转草稿暂存、传完转正式。Release 已完整且一致的版本跳过构建不覆盖 APK。渠道清单读不到时最新完整版纳入补同步检查，不漏同步。
4. 同步 test 更新渠道：需要仓库 Secret `UPDATES_REPO_TOKEN`（细粒度 PAT，只给 `song0333/wenwen-wardrobe-updates` 的 contents 写权限，用户在 GitHub 设置后存入 Secrets，不进聊天不进仓库）。未配置时工作流明示警告，源码 Release 照常发布，渠道按第四步手动同步一次。同步前先查源码 Release 非草稿（草稿暂存中途失败的草稿不进公开渠道），再校验三件资产同一批，混批资产不进渠道。渠道防倒退以克隆到的更新仓清单为准，清单损坏或读不到就报错不覆盖；并发同步顶掉推送时重新拉取判断，不拿旧清单覆盖新版本，同 versionCode 不同版本名拒绝覆盖。更新仓 Release 同样草稿暂存，已有资产与源码三件逐字节同批才跳过上传；渠道未引用本版时旧资产自洽但与源码新批次失配 clobber 换新后再提交渠道清单，清单与更新仓 APK 始终同批。例外是渠道清单已引用本版时：更新仓 Release 是现行渠道下载源，绝不原地换批——转草稿会让现行 APK 立刻 404，保持公开逐件 clobber 同样有渠道清单与 APK 失配窗口。渠道引用本版且更新仓资产与源码不同批（或资产不完整、Release 缺失无法证明同批）时 fail-closed，任何写之前拒绝原地换批并要求发新版本（递增版本号、用新 tag），渠道与更新仓资产都不动；只有更新仓三件与源码逐字节同批才放行（正式版无写、草稿只转正式）。判断同批时下载更新仓现有资产失败与不同批分开判：下载失败直接报错不动资产，下轮重试，不误判不同批覆盖。更新仓同 tag 资产修改互斥：自动渠道同步与手动打 tag 发版同一并发组串行，publish 脚本（自动与手动共用）先在更新仓抢同 tag 锁 ref（`refs/locks/publish-<tag>`），持锁期间才下载源码资产、草稿暂存、clobber、转正式和提交渠道清单，退出删锁；另一路持锁时等待，超时报错不无锁发布；疑似死锁阈值 `PUBLISH_LOCK_STALE_SECONDS`（默认 1800 秒）设了就必须是无前导零的正整数，0、负数、前导零（如 08）、非数字或超大值启动即 fail-closed 拒绝发布、不静默回退默认值。未设或设为空值时走默认 1800 秒。锁提交时间戳读不到或解析失败（空、非数字、前导零 08/0008/010 等非规范十进制）按活锁等待超时，不误判疑似死锁，前导零不进 bash 八进制算术（08 会报错、010 会误算成 8）。锁 30 分钟未续租也永不自动打破（持锁进程可能只是暂停，在途写入无法隔离，接管会交错写），fail-closed 报错并给出人工清理办法，人确认自动与手动发布都不在跑后用 `gh api -X DELETE repos/song0333/wenwen-wardrobe-updates/git/refs/locks/publish-<tag>` 删锁再重跑；持锁期间后台心跳续租锁提交时间保持锁龄新鲜，慢上传的活锁不被误判疑似死锁，每一步远端写之前（转草稿、上传、新建、转正式、推渠道清单）核对锁仍是自己持有的那把，丢锁后禁止任何写、含回滚写（脚本不做失败回滚，失败留草稿或原状由持锁下轮补齐），不与另一路交错。并发重试时同版旧批次清单不算已同步，核对批次不同批继续提交新批次清单。
5. 稳定版不自动发：正式版本仍按第二步手动打 tag，朋友机渠道只放真机验证通过的版本。

自动发版不替代真机验收：荣耀没过不推一加、不交朋友、不升 stable。发错版本不删 tag、不覆盖 APK，递增版本号重新走发版 PR。

## 第二步：打 tag 并等待构建（稳定版与手动补发）

在源码仓库执行。把例子里的版本号换成本次版本：

```bash
cd ~/workspace/wenwen-wardrobe
git switch main
git pull --ff-only
git tag v0.1.0-test.7
git push origin v0.1.0-test.7
```

推送 tag 后，`.github/workflows/release.yml` 自动执行：

1. 从 tag 推导 versionName 和 versionCode。
2. 使用正式 keystore 构建签名 APK。
3. 生成 `manifest.json` 更新清单。
4. 使用 Ed25519 私钥生成 `manifest.json.sig` 清单签名。
5. 把 APK、`manifest.json`、`manifest.json.sig` 发布到源码仓库 Release。

查看构建状态：

```bash
gh run list --repo song0333/wenwen-wardrobe --workflow Release --limit 5
gh release view v0.1.0-test.7 --repo song0333/wenwen-wardrobe
```

构建失败时先看失败步骤。不要删除或移动已经推送的 tag。修复代码后递增版本号，重新打新 tag。

## 第三步：检查源码仓库 Release

发布到更新渠道前，确认源码仓库 Release 有三个文件：

- `wenwen-wardrobe-v版本号.apk`
- `manifest.json`
- `manifest.json.sig`

检查清单字段：

```bash
gh release download v0.1.0-test.7 \
  --repo song0333/wenwen-wardrobe \
  --pattern manifest.json \
  --dir /tmp/wenwen-release-check
cat /tmp/wenwen-release-check/manifest.json
```

清单至少核对这些字段：

- `schemaVersion` 是 `1`
- `packageName` 是 `com.wenwen.wardrobe`
- `channel` 与本次渠道一致
- `versionName` 与 tag 去掉 `v` 后一致
- `versionCode` 大于当前线上版本
- `minSdk` 是 `33`
- `apkUrl` 指向 `song0333/wenwen-wardrobe-updates` 的 Release
- `apkSize` 和 `sha256` 对应本次 APK
- `releaseNotes`、`publishedAt`、`mandatory` 已经生成

当前客户端会解析 `mandatory`，但还没有强制升级行为。不要把 `mandatory: true` 当成已经生效的强制升级开关。

## 第四步：发布到更新渠道

源码仓库 Release 检查通过后，运行同步脚本：

```bash
cd ~/workspace/wenwen-wardrobe
scripts/publish-update-channel.sh v0.1.0-test.7
```

脚本自动完成：

1. 从源码仓库 Release 下载 APK、`manifest.json`、`manifest.json.sig`。
2. 读取清单里的渠道，只接受 `test` 或 `stable`。
3. 把三个文件发布到更新仓库同名 Release。
4. 把清单和签名复制到更新仓库的 `channels/<channel>/`。
5. 使用 GitHub noreply 邮箱提交并推送渠道清单。

脚本对更新仓库已有 Release 使用覆盖上传。重复运行前先确认 tag 和文件没有变化。不要用同一 tag 覆盖已经给用户下载过的不同 APK。文件内容变化时递增版本号重新发版。

## 第五步：验证公开渠道

同步脚本成功后，匿名读取公开清单，确认渠道已经指向新版本：

```bash
curl -fsSL https://raw.githubusercontent.com/song0333/wenwen-wardrobe-updates/main/channels/test/manifest.json
curl -fsSL https://raw.githubusercontent.com/song0333/wenwen-wardrobe-updates/main/channels/test/manifest.json.sig
```

稳定版把地址里的 `test` 换成 `stable`。

再下载公开 APK，核对大小和 SHA-256：

```bash
gh release download v0.1.0-test.7 \
  --repo song0333/wenwen-wardrobe-updates \
  --pattern 'wenwen-wardrobe-v0.1.0-test.7.apk' \
  --pattern manifest.json \
  --dir /tmp/wenwen-channel-check
cd /tmp/wenwen-channel-check
shasum -a 256 wenwen-wardrobe-v0.1.0-test.7.apk
wc -c wenwen-wardrobe-v0.1.0-test.7.apk
cat manifest.json
```

Linux 环境可以使用 `sha256sum` 代替 `shasum -a 256`。计算结果必须与清单里的 `sha256` 和 `apkSize` 一致。不一致时停止推送，先查清文件来源。

清单刚切换时，公开地址可能短暂返回旧清单或新旧文件不一致。等待一两分钟后重试。不要绕过签名校验，也不要临时关闭校验。

## 第六步：首次手动安装

没有升级功能的旧版本不能自己升级。第一次必须手动安装带升级功能的版本。

当前已验证的首装版本是 `0.1.0-test.5`。以后首装使用当时最新的带升级功能版本。APK 可以从更新仓库 Release 下载：

```text
https://github.com/song0333/wenwen-wardrobe-updates/releases
```

安装步骤：

1. 下载带版本号的 APK。
2. 在手机上打开 APK，覆盖安装。包名和签名一致时，现有数据保留。
3. 系统拦截未知来源时，只允许当前浏览器或文件管理器安装这一次。
4. 打开文文衣橱，确认衣橱数据还在。
5. 进入设置页。当前设置页仍是占位页，入口在底部“衣橱”页面向下滚动后的“去看看”区域，点击“设置”胶囊。设置页完整实现后，入口按新页面更新本手册。
6. 在“应用更新”卡片确认当前版本。
7. 开发验收机切到“测试版”。朋友使用机保持“稳定版”。
8. 第一次应用内安装时，系统可能要求允许文文衣橱安装应用。允许一次即可。

## 第七步：应用内升级

后续版本按下面步骤升级：

1. 打开文文衣橱。
2. App 启动自动检查所选渠道，有新版弹应用内弹窗，标题是版本号，正文是升级详情。点“稍后”后同一版本不再自动弹，更新的版本重新弹；检查失败或没有新版不弹窗。没有弹窗时也可以进设置页手动检查。
3. 在弹窗里核对版本号和升级详情。
4. 点击“立即更新”，进应用更新页自动下载，等待下载进度完成；也可以在设置页点“下载新版”。
5. App 自动校验清单签名、包名、渠道、最低系统、versionCode、APK 大小、SHA-256、APK 内部包名、APK versionCode 和签名证书。
6. 校验通过后，App 打开系统安装确认页。
7. 用户点击系统确认。当前流程不承诺完全静默，不模拟点击，不绕过系统确认。
8. 安装完成后重新打开 App，进入设置页确认版本号已经更新，并检查衣橱数据还在。

当前实现启动时自动检查一次并弹窗，设置页也可以手动检查。后台周期检查和下载还没有实现，不要在发版说明里承诺已经具备。

## 每次发版的验证记录

每次发版至少记录下面内容。记录可以写进 PR、Release 说明或阶段汇报，结论后面附证据链接。

| 项目 | 要记录的证据 |
| --- | --- |
| 版本 | tag、versionName、versionCode、渠道 |
| 构建 | Release workflow 链接和结果 |
| 源码 Release | Release 链接、三个资产名称 |
| 更新渠道 | 更新仓库 Release 链接、渠道清单地址 |
| 文件校验 | APK 大小、SHA-256、清单字段核对结果 |
| 真机升级 | 设备、旧版本、新版本、检查结果、下载结果、安装确认结果 |
| 数据保留 | 升级前数据样子、升级后核对结果 |
| 异常兜底 | 断网、取消安装、空间不足、错渠道或降级拒绝结果 |
| 未验证项 | 没测的设备和场景如实写明 |

正式稳定版发布前，至少在荣耀 Magic6 和一加 Ace 2 Pro 各验一次旧版升新版。安全或数据项失败时阻断发布。

## 已验证记录

2026-12-17 已经完成一次真实应用内升级验证：

- 荣耀 Magic6 手动安装 `0.1.0-test.5`。
- 设置页切到测试版渠道后，App 发现 `0.1.0-test.6`。
- 用户点击“下载并更新”，完成应用内下载、校验和系统安装确认。
- 用户确认已经升级。`test.5` 和 `test.6` 代码相同，只差版本号，这次只验证升级链路，不验证新功能。
- 一加 Ace 2 Pro 还没有验证。用户明确说先不着急找朋友验证，所以不要把双机验证写成已经完成。

相关 Release：

- 源码仓库 test.5：https://github.com/song0333/wenwen-wardrobe/releases/tag/v0.1.0-test.5
- 源码仓库 test.6：https://github.com/song0333/wenwen-wardrobe/releases/tag/v0.1.0-test.6
- 更新仓库 test.6：https://github.com/song0333/wenwen-wardrobe-updates/releases/tag/v0.1.0-test.6

## 停推

停推目标是让还没有升级的用户不再看到问题版本。停推不能让已经升级的用户自动降级。

### 还没有同步到更新渠道

不要运行 `scripts/publish-update-channel.sh`。源码仓库 Release 可以保留作发版记录，App 不会从源码仓库 Release 检查更新。

### 已经同步到更新渠道

把对应渠道的 `manifest.json` 和 `manifest.json.sig` 一起退回上一版签名文件。两个文件必须成对恢复，只退一个会造成签名校验失败。

操作前先确认上一版清单和签名来自更新仓库历史记录。不要手改清单内容。手改后签名失效，App 会拒绝。

恢复后重新匿名读取渠道清单，确认版本号已经退回。再用旧版本 App 检查一次，确认不再提示问题版本。

不要删除 tag，不要删除 Release，不要覆盖同名 APK。保留记录方便追查。

当前清单没有已经生效的 `status: withdrawn` 撤回字段。停推只能靠不发布或成对退回上一版签名清单。以后实现撤回字段时，必须先更新客户端、测试和本手册。

## 回滚与修复

Android 不允许同签名 App 降级安装。已经装上问题版本的用户不能直接装回旧版本。

正确处理顺序：

1. 立即停推问题版本。
2. 查清问题，修复代码。
3. 递增版本号，重新打 tag。
4. 重新走构建、清单签名、渠道发布和真机验证。
5. 让已经升级的用户通过应用内升级装修复版。
6. 数据结构变化必须向前兼容。修复版必须能读取问题版本已经写入的数据。

只有在用户明确接受数据丢失并完成备份时，才考虑卸载重装。卸载会删除 App 本地数据，不能作为常规回滚办法。

## 常见问题

### 设置页找不到

当前设置页是占位页。点击底部“衣橱”，向下滚动到“去看看”，点击“设置”胶囊。应用更新卡片在设置页标题下面。

### 检查不到新版

逐项检查：

- App 当前版本是否已经等于或高于渠道版本。
- 渠道是否选对。测试包只在测试版渠道出现，稳定包只在稳定版渠道出现。
- 同步脚本是否已经成功推送渠道清单。
- 公开清单地址是否已经返回新版本号。
- 手机网络是否能访问 GitHub。

### 提示签名或校验失败

先等待一两分钟重试，排除清单和签名缓存不一致。仍然失败时停止推送，核对渠道里的清单和签名是否来自同一版本，APK 大小和 SHA-256 是否与清单一致。不要关闭校验，不要让用户手动安装来源不明的包。

### 下载失败或中断

当前实现不做断点续传。下载失败后删除临时文件，用户重新点击下载。断网时旧版本继续正常使用。

### 系统安装确认页点取消

取消不会影响当前版本。用户可以稍后重新进入设置页下载安装。

### 空间不足

先清理手机空间，再重新下载。旧版本继续保留，不要先卸载旧版本。

### Release workflow 失败

查看失败步骤和日志。代码或配置修复后递增版本号重新发版。已经推送的 tag 不删除、不移动。

### 同步脚本失败

确认本机 `gh` 已经登录，账号有源码仓库和更新仓库写权限。确认源码仓库 Release 已经生成三个资产。脚本失败后先查更新仓库 Release 和渠道清单是否已经部分更新，再决定是否重跑。

## 快速命令清单

```bash
# 1. 打 tag，触发正式签名构建和清单签名
git switch main
git pull --ff-only
git tag v0.1.0-test.7
git push origin v0.1.0-test.7

# 2. 查看构建和源码仓库 Release
gh run list --repo song0333/wenwen-wardrobe --workflow Release --limit 5
gh release view v0.1.0-test.7 --repo song0333/wenwen-wardrobe

# 3. 发布到公开更新渠道
scripts/publish-update-channel.sh v0.1.0-test.7

# 4. 验证公开渠道清单
curl -fsSL https://raw.githubusercontent.com/song0333/wenwen-wardrobe-updates/main/channels/test/manifest.json

# 5. 在真机设置页验证检查、下载、校验、系统安装确认和数据保留
```

稳定版把 tag 换成正式版本，把清单地址里的 `test` 换成 `stable`。
