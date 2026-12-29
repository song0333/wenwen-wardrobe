# 文文衣橱规范变更记录

## 2026-12-28 爱心语义统一（Issue #601）

- 改了什么：今日删卡上爱心，底部浮岛爱心改真切换（描边未喜欢、实心已喜欢，点按切换喜欢并停留原卡），新增独立「下一套」68x52 文字胶囊只中性切卡、不写喜欢不记喜好信号；试穿胶囊收窄 170→108、浮岛间距 12→7、左右内距 12→10，四钮总宽 321dp 贴合 361 视口内容宽 329。心动卡爱心改纯展示态（无托底无热区不可点，点按落卡面进详情），移除只走详情/长按预览浮层「移除收藏/移除喜欢」文字按钮，移除后撤销保留。喜欢提示去掉计数（「已存到喜欢。」「已取消喜欢。」）。右滑喜欢并切卡、左滑跳过记信号不变；数据层双标记双列表不动。
- 为什么改：同屏双爱心同形异义（一个切换停留、一个喜欢并切卡），心动卡爱心外观是喜欢、点按结果是移除且无确认，用户 2026-12-27 确认方向（删卡上、浮岛真切换、独立下一套）。爱心全 App 只切换喜欢/心动状态，移除与切下一套是独立动作。
- 影响页面：今日（浮岛四钮、卡上无爱心）、心动搭配（卡面展示态爱心）；截图基准 shuffle-content/favorites/likes 亮暗逐张核对。合入不发版，真机归 #467：浮岛四钮 361dp 不挤、爱心切换停留、下一套不记态度、心动移除走浮层加撤销未验。
- 谁确认：用户 2026-12-27 确认方向、2026-12-28 排串行第一项合入不发版；codex 终审绑最终 head。
- 关联 PR：本 PR（Closes #601）。

## 2026-12-28 QC 仿真集小号版（Issue #665）

- 改了什么：新增 e2e/qc 脱敏合成样本（54 件确定性生成、清单哈希登记、字段白名单与令牌格式审计）与四条 Maestro 旅程（QC-01 录入规模、QC-02 搭配、QC-03 试穿 mock 硬隔离、QC-04 更新入口），接入 e2e-nightly 非必需 job 七条冒烟之后串行跑；mock 试穿六用例与更新四用例登记为状态机契约，本版不改生产代码、不注入假数据源。
- 为什么改：七条冒烟只有 8 件种子，证明不了 54 件真实规模下导入、搭配、试穿、更新四旅程整圈通；脱敏只留统计形态，真实照片、人物照、令牌绝不进公开仓库，mock 任何失败不回退真实网络、真实令牌或真实照片路径。
- 影响页面：不涉及界面与生产代码；非必需检查不拦合入，升必需须稳定性样本后用户新批准（#564 口径），不替代真机验收 #467。合入不发版。
- 谁确认：用户 2026-12-28 确认四方案推进实现，方案四排方案三之后串行；codex 终审绑最终 head。
- 关联 PR：本 PR（Refs #665、#564、#467）。

## 2026-12-28 缺陷分级标注：阻断级与边缘级两级队列（Issue #664）

- 改了什么：缺陷模板从 Markdown（.github/ISSUE_TEMPLATE/bug.md）换成 Issue Form（bug.yml），保留日常话字段，严重程度、有没有绕行办法、影响谁（文文酱／用户验收／两者）、复现稳定性四个下拉必填未选无法提交，页面改下拉并去掉已退役的周计划。新建标签 severity:blocking（阻断级，红 #B60205）与 severity:edge（边缘级，灰 #6A737D），英文机器键、中文显示文案，登记 docs/labels.md。队列规则写入 docs/DEV-ACCEPTANCE-PROCESS.md 第十六节、AGENTS.md 一句话索引：两级定义五条命中条件，拿不准先按阻断级，隐私、数据丢失、备份恢复失败永远阻断级不因绕行办法降级；Marley 代建缺陷 Issue 正文首段固定分级格式并打对应标签，协调线与巡检审计核对一致；功能想法不分级，含现存缺陷拆单独缺陷 Issue 双向链接并写明哪个承担分级与队列；阻断级优先于边缘级与黄档攒批但不自动物理插队，协调线结合在途 PR、共享热点与门禁裁决，多个阻断级按挡住她使用、数据隐私、主闭环排序；边缘级进黄档晨间汇总攒批；阻断级修复 PR 附方案一回归清单编号与守卫用例；改级评论留痕同步标签与首段；存量先回填开放缺陷类、清单先给用户过目，专题父项真机清单标专题不分级；周报固定阻断、边缘、48 小时时限三段，仍按已合入待验证与待合入分组。
- 为什么改：此前 Issue 无机器可读严重程度，装不上更新、配置导入失败这类阻断问题与文案间距类边缘问题在列表里长得一样，排队靠记忆，阻断可能被边缘优化挤后、边缘也可能逐项占用用户注意力。两级够用不搞五级，人的注意力先给阻断问题。codex 评审两处 P0 已采纳：阻断不自动物理插队、隐私数据备份永远阻断不降级。
- 影响页面：无界面变化，只改 Issue 模板、标签与流程文档；App 代码、数据结构、备份、偏好键、截图基准不动。合入不发版。存量回填清单待用户过目后批量打标签、周报首期按分级输出，未在本 PR 内完成，Issue 保持开放跟踪；GitHub Issue Form 必填拦截以合入后新建测试 Issue 实测为准，合入前只验 YAML 结构与必填字段。
- 谁确认：用户 2026-12-28 确认参考四方案推进实现，方案三排方案二之后串行合入；codex 方案评审修正已回填 Issue，终审绑最终 head。
- 关联 PR：本 PR（Refs #664）。不关闭原因：存量回填与周报首期未完。

## 2026-12-28 注意力阈值表进仓库规则（Issue #663）

- 改了什么：AGENTS.md 新增「注意力阈值」节为唯一真源（绿/黄/红三档、升档触发器、夜间规则，含 codex 评审修正：绿档收窄到不改变用户可见结果、数据状态、试穿链路或隐私行为，黄档夜间不得改共享热点和红档文件、不得推需要用户确认的 head，试穿守护自动恢复不绕过通知去重和安静时段，用户当次指示可覆盖夜间时段并记录）；docs/DEV-ACCEPTANCE-PROCESS.md 新增第十五节执行细则（晨间汇总为北京时间 08:00 后首报、固定字段与缺席处理、停放清单格式、度量口径与连续三晚验收样本须含黄档夜和红档夜、越界登记、试运行一周后抽查十个 PR）；本地 skill wenwen_wardrobe_pr_flow 同步一句话索引不复制正文。试运行期直接按表执行并记录。
- 为什么改：什么事 Marley 能自决、什么事攒批、什么事必须等用户点头原先散落在聊天记忆和流程文档，小事也问与大事先做两种浪费交替，2026-12-24 夜间审批卡串行阻塞是极端形态（用户定性「十分恶劣」）。参考 LINUX DO《小团队2026年终总结》Human-on-the-Loop，用户原话「参考上述方案推进实现」。
- 影响页面：不涉及界面与 App 代码，只改协作规则文档；合入不发版。验收（连续三晚零卡零越界且样本含黄档夜与红档夜、抽查十个 PR）为合入后试运行事项，未验。
- 谁确认：用户 2026-12-28 确认推进方案二；codex 评审修正已采纳，终审绑最终 head。
- 关联 PR：本 PR（Closes #663）。串行排在方案一 #662 合入（PR #666）之后。

## 2026-12-28 她踩坑回归清单与 PR 回归守卫段（Issue #662）

- 改了什么：新增 docs/regression-from-real-use.md 回归清单，登记五条真实失败 R-01 至 R-05（一加应用内更新验签、配置导入验签、旧试穿横幅复弹、详情返回搜索动画、连点穿透），每条写状态、根因、修复 PR、守卫用例路径、所在 CI job、通过证据与真机缺口；状态机含「部分守住」，单测不冒充整圈证明。新反馈 48 小时内入清单（北京时间、首次反馈起算、重复合并同编号）。PR 模板新增「回归守卫」段：修 Bug 写清单编号加用例路径，无法自动化写原因与真机归属，纯文档纯文案写「不涉及行为回归」豁免。合规审计新增回归提醒：code 改动缺回归段、缺编号或编号不在清单里只报 WARN 不拦合入，拦截强度另经用户确认。
- 为什么改：真实失败修复后散落在 Issue、PR、聊天和测试文件名里，过几周改相邻代码时没人能一眼回答坑怎么发生的、靠哪条检查守住、还剩什么没守住（方案一，用户确认推进）。
- 影响页面：不涉及界面与 App 代码；只加清单文档、PR 模板段与审计提醒。Maestro 仍为非必需检查，升必需归 #564；五条真机复核归 #467。合入不发版。
- 谁确认：用户 2026-12-28 确认推进方案一，审计先提醒不拦、真机缺口标部分守住；codex 终审绑最终 head。
- 关联 PR：本 PR（Closes #662，Refs #467、#564）。

## 2026-12-28 路由切换连点穿透防护（Issue #657）

- 改了什么：只对预锁定入口（详情、类别详情、衣橱长按预览）直切搭配页这一次切换设 350ms 指针屏蔽窗口（ClickThroughGuard 纯逻辑判定，宿主共用共享转场已有触摸拦截点，三 pass 全消费），窗口内点按吞掉不排队，窗口外操作不受影响；其余路由切换不屏蔽（全局屏蔽 CI 实测打断 15 个宿主交互测试），连续切换重新计时。读屏语义动作与系统返回不走指针通道，不受影响。
- 为什么改：用户 2026-12-28 真机反馈衣橱详情点「用它搭一套」直接跳虚拟试穿页。根因实查：非共享转场为无动画直切、旧页立即移除新页同帧可点，详情全宽主按钮与搭配页底部「心动 / 试穿」同处屏幕下部（短屏或详情滚动后纵向重叠），快速连点的第二次点按落在新页同位置按钮穿透进试穿；类别详情同名按钮、衣橱长按预览「围绕它搭配」同为直切搭配页入口，同坑一并覆盖。
- 影响页面：预锁定入口直切搭配页的输入时序，界面形态、文案、令牌与截图基准不变；数据结构、备份、偏好键不动。合入不发版，真机归 #467：详情与类别页快速连点只进搭配、防护窗外点试穿正常进入未验。
- 谁确认：用户 2026-12-28 真机反馈并确认修复；codex 评审与终审绑最终 head。
- 关联 PR：本 PR（Closes #657，Refs #467）。

## 2026-12-28 衣橱搜索收展状态进保存态原样恢复（Issue #656）

- 改了什么：搜索手势状态（目标进度、深处手动展开标记、收展意图）照滚动锚点先例独立 rememberSaveable 保存，普通持有者加 snapshotFlow 采样写入不连带重组；组合重建时恢复值同时种子化 ViewModel 初值与弹簧 Animatable 初值，首帧目标即当前值不播动画。锚点恢复落位前位置校正不拿新鲜网格的顶部假象清手动展开与意图，落位后补跑一次校正；本组合还没见过内容时加载态不复位恢复的手势，见过内容后离开内容态仍按原口径复位。聚焦与待聚焦不进保存态，返回不抢焦点不弹键盘。
- 为什么改：用户 2026-12-28 真机反馈详情返回一级页搜索框误播未触发的收缩动画；根因是收展状态不在保存态，重建恒展开，锚点恢复跳深处后位置校正打回收起当面播动画，深处手动展开同样丢失。用户确认 B 方案（手势状态进保存态原样恢复）。
- 影响页面：只衣橱页搜索胶囊恢复行为，展开/收起形态、文案、令牌与截图基准不变；数据结构、备份、偏好键不动，保存态旧版忽略新字段。合入不发版，真机归 #467：深处收起与深处手动展开进详情返回、切 Tab、杀进程重进未验。
- 谁确认：用户 2026-12-28 确认 B 方案；codex 评审与终审绑最终 head。
- 关联 PR：本 PR（Closes #656，Refs #467）。

## 2026-12-28 试穿就绪横幅落盘去重与 72 小时过期（Issue #628）

- 改了什么：回 App 就绪横幅已展示记账落盘（banner-shown-done.properties，仿 notifiedDoneIds 与未读红点分开记），同一记录只弹一次、杀进程重进不复弹、红点保留到真正查看；完成通知已弹的同步记横幅已展示，不再补弹同内容横幅。未查看标记值改为首次发现完成的时间戳（unseen-done.properties 值即发现时刻，不用会被 ack 刷新的 updatedAt），重复记不刷新首次时刻；发现超过 72 小时不弹横幅只留红点，旧格式 id=1 发现时间未知同样不弹只留红点。心动搭配详情/长按预览打开上身图同样清未查看：封面确是该套 tryOnPhotoHash 且文件在本机、记录身份与结果哈希都对上才清，封面回退单品图或挂旧结果不清新单。
- 为什么改：用户 2026-12-27 真机反馈没新生成却弹「试穿图好了」，2026-12-28 再次反馈确认修复；根因是旧单未查看标记残留加横幅仅内存去重、无过期，每次冷启复弹。
- 影响页面：非试穿页就绪横幅、搭配入口红点、心动搭配详情/预览；界面形态与文案不变，截图基准不重录。数据只多一份私有记账文件与未查看值格式升级，旧版忽略新文件、读新未查看文件只认键名不崩；备份口径不变。合入不发版，真机归 #467：旧 unseen 冷启不弹、新完成弹一次杀进程不复弹红点仍在、点查看直达清红点未验。
- 谁确认：用户 2026-12-28 确认修复方案三项（落盘去重、72 小时过期、心动详情清标记）；codex 评审与终审绑最终 head。
- 关联 PR：本 PR（Closes #628，Refs #467）。

## 2026-12-28 试穿页粉紫渐变蒙版与沉浸大图（Issue #654）

- 改了什么：试穿页大图改沉浸式模糊延展（同图 Crop 模糊垫底加 Fit 前景，全身完整不裁脚，结果图与人物照同口径，两侧不再留白边）；生成中（排队、发送、生成、取回、取消中、旧通道生成）粉紫渐变蒙版覆盖大图（浓度 0.9）与单品条（约一半浓度），蒙版拦截大图、人物照、单品与顶栏菜单点击，中央白色图片星光图标加状态词加真实计时分:秒，状态只说一遍，不编假百分比、不用模型名；底部只留换一套全宽次级按钮（生成中置灰禁用）与主按钮，生成中主按钮为取消唯一可点，去掉就穿这套与收藏搭配（定版与收藏其他入口不变，宿主接线参数保留兼容）；单品条改部位加名字两行标注、条高 108dp；主按钮副文案去口语化（好了会显示上身图退役）。页面专属蒙版令牌 TryOnMask 随页面 PR 同行，截图基准 tryon 各态亮暗逐张核对更新。
- 为什么改：用户 2026-12-28 看效果图定版「就按这个做吧」；现状大图两侧黑边约 37%、下方四层堆叠、生成中说三遍、按钮口语化、生成中图片可随便点换，均与上身确认主线相悖。
- 影响页面：只试穿页；数据结构、备份、偏好键、队列协议不变。合入不发版。真机归 #467：荣耀与一加模糊延展性能、蒙版观感、真实生成计时走字未验。
- 谁确认：用户 2026-12-28 08:28 确认效果图方案；codex 方案评审与终审绑最终 head。
- 关联 PR：本 PR（Closes #654，Refs #467）。

## 2026-12-28 衣橱类别二级页 A2 与筛选即时生效（Issue #651）

- 改了什么：衣橱搜索框下新增类别行（全部/外套/上衣/下装/鞋/包/配饰），点类别进该类二级页，点瀑布流单品进所属类别页定位那件；连衣裙归下装、其他归配饰、鞋与包分开（旧鞋包合并筛选枚举退役，旧保存态 SHOES_BAG 恢复时丢该项回全部）。二级页类别名加件数加序号，大图 424dp 占 800 屏高 53%，名称加爱心，两排 60dp 小图可见 10 件、选中粉框、超 10 横向滚动露边，底部用它搭一套加编辑；大图左右滑翻本件照片（caption 胶囊）加最后一页介绍页（名称/颜色类别/备注/字段表），小圆点指示，介绍页再左滑回弹不换件，点小图换件重置封面；常搭/暂不推荐/记录穿着/复制/删除收右上菜单，标签详情点按进编辑页，编辑返回停介绍页（改类别落新类别页定位）。单图等于封面加介绍 2 页，无备注不占位，缺字段不显示行，空类别显空态加录入入口，删当前件落下一件、删末件落前一件、删空进空态带撤销。筛选抽屉改即时生效：点选即筛、重置即清、去应用与取消按钮，抽屉保持打开、背景网格与角标即时更新，关闭不回滚；品类胶囊带全量件数（不随搜索与筛选变化）；衣橱页类别行右侧加清除筛选按钮（有筛选或非默认排序时出现），清除保留搜索词；已选胶囊行旧清空入口迁走不重复。导航状态 schema 升 v4（类别与定位参数），v3 及更旧编码照常解码迁移。
- 为什么改：用户 2026-12-27 定版 A2（两排小图版）并追加筛选即时生效定版；类别页让同类单品一屏对照挑选，服务上身确认前选件；即时筛选省去应用一步、结果立即可见。
- 影响页面：衣橱页（类别行、清除筛选、抽屉）、新增类别二级页、录入页品类计数（鞋包分开六胶囊）；旧单品详情页保留给非衣橱来源。数据结构、备份、偏好键不动。页面专属令牌与该页截图基准随本 PR 同行。
- 谁确认：用户 2026-12-27 同意 A2 并追加筛选定版；codex 方案评审与增量评审定导航参数、落位、即时提交与件数口径，终审绑最终 head。
- 关联 PR：本 PR（Closes #651，Refs #467）。真机归 #467：荣耀与一加类别页滑动、介绍页回弹、筛选即时生效手感未验。

## 2026-12-27 配置扫码导入：相册选图与系统拍照本地解码（Issue #645 片 3）

- 改了什么：隐私与数据页试穿队列卡新增「扫码导入」次级入口（未配置与已配置都可用，与导入配置文件、输入短码、手动填写并列）。第一版不引入 CameraX：Photo Picker 相册选图（不申请存储权限）为主路径，现有系统 TakePicture 拍照覆盖二维码在另一台设备屏幕上的情况，相机权限拒绝分类复用 CameraAccess，拒绝后相册仍可用并明说出口；拍照临时图只为解码、解完即删。本地解码新依赖 ZXing core 3.5.4（纯 Java、无 GMS），只启用 QR 格式，不上传原图；EXIF 方向摆正，大图先按长边 4096 采样原图先试、失败按 2048/1024/512 长边缩放重试，每档 TRY_HARDER 并试反色，覆盖微信压缩截图。二维码载荷严格为 wenwen-tryon://config-code?v=1&c=<22 位 base64url 长码>，纯函数逐字解析：拒未知参数、重复参数、u 参数、v 不为 1、长码格式错、非本 scheme/host/path 与 URL 编码变体，非法载荷明说「这不是文文衣橱的配置二维码」，不打开浏览器、不跳转；解不出明说「没找到二维码」，两种解码失败都留在扫码弹窗并保留相册、输入短码、导入配置文件出口。扫到合法载荷自动兑换：走片 2 已合入的兑换客户端与共用导入管线（kind=qr，幂等键同口径绑码哈希发请求前加密暂存），兑换回签名配置原文后验签暂存、确认弹窗、连通性三步全绿原子替换，失败走共用失败弹窗（旧配置保留加手动填写出口，点重试重开扫码弹窗）；新增失败文案三条（二维码无效或已过期、这不是文文衣橱的配置二维码、没找到二维码）。码与载荷不进日志，截图基准不放真二维码图。截图基准新增扫码导入与扫码解码失败态亮暗共 4 张，未配置与已配置隐私卡基准随新入口复录，基准 204 增至 208，catalog、manifest、FREEZE 与 CI replay 计数同步。APK 增量以本 PR CI Build 日志 release APK 大小与片 2 合入后 main 对比为准，PR 正文登记实测值。
- 为什么改：二维码多半经微信到文文酱同一台手机，保存到相册选图解码是主路径；实时预览扫码的体验增益不匹配 CameraX 的依赖、生命周期、OEM 相机差异与测试矩阵成本（codex 评审第 3 节裁决）。载荷删 u 后兑换只向 App 内置 rendezvous 地址发请求，二维码指定不了主机（评审第 2 节）；信任模型不变，兑换只搬运签名配置原文，签名仍是唯一信任根。
- 影响页面：只隐私与数据页试穿队列卡与新增扫码弹窗；数据结构、备份、偏好键不动（相机权限已问标记复用 settings-ui 既有键）。合入串行在片 2 之后，合入不发版；Worker 部署与建表另行批准，未部署前扫码兑换连不上会明说，文件、短码与手动通道不受影响。真机归 #467：荣耀与一加微信压缩截图选图解码率、系统拍照解码率、相机拒绝后相册可用未验；后续若真机证明拍照解码失败率高，再单独评估 CameraX。
- 谁确认：用户 2026-12-27 批准实现扫码加短码双通道；codex 方案评审定不引入 CameraX、ZXing core 本地解码、载荷删 u 与严格解析口径，终审绑最终 head。
- 关联 PR：本 PR（Refs #645、#467）。不关闭原因：片 4 文档与真机清单未完，生产部署另行批准。

## 2026-12-27 配置短码兑换与 rendezvous 地址硬编码（Issue #645 片 2）

- 改了什么：隐私与数据页试穿队列卡新增「输入短码」次级入口（未配置与已配置都可用，与导入配置文件、手动填写并列；扫码入口片 3 再加，本片不加假入口）。输码弹窗 8 位数字、4+4 分组、粘贴去空格、数字键盘；兑换客户端向 App 内置 rendezvous 地址 POST /v1/config-codes/redeem（kind=short、8 位码、128 位随机幂等键），https、短超时、不跟随重定向、响应 64KB 上限、不落缓存。幂等键发请求前私有存储加密暂存（kind 加码哈希加键，码哈希与键都加密存、不存明文码）跨进程死亡保留：同码重试同键，改输新码哈希不同换新键；终局失败（码无效或已过期、验签失败）与导入成功清除，限流、服务故障、网络失败与连通性失败保留同键重试。兑换回签名配置原文后走现有管线：TryOnConfigImport.parse 验签暂存、确认弹窗明示令牌尾号与有效期、连通性三步全绿原子替换，任一步失败保留旧配置；导入不等于同意，同意状态不随兑换变化。新增兑换失败文案三条（短码无效或已过期、尝试太频繁、连不上兑换服务）；兑换类失败与验签、连通性失败统一走文件导入失败弹窗，含旧配置保留说明与改用手动填写出口，输码框内只保留简短提示。截图基准新增输入短码（假码）与短码兑换失败弹窗亮暗共 4 张，未配置与已配置隐私卡基准随新入口复录，基准 200 增至 204，catalog、manifest、FREEZE 与 CI replay 计数同步。
- 为什么改：配置文件传文件找文件太繁琐，旧文件导入窗已过期；短码经微信发 8 位数字即可导入。信任模型不变：兑换通道只搬运签名配置原文，签名仍是唯一信任根，不绕过验签（片 0 BC 验签已先行合入）。幂等键重试替代任意持码者重试窗，网络抖动不烧码、成功后重放面不扩大（codex 评审第 4.2 节）。
- rendezvous 硬编码取舍：输短码时 App 还没有配置，必须预知兑换地址，生产队列地址 https://wenwen-tryon-queue.songw183.workers.dev 硬编码为常量 TryOnConfigCode.RENDEZVOUS_BASE_URL 并注释取舍。地址不是凭据，安全性来自 https、短码限速、一次性兑换与配置签名，地址进公开仓库与 APK 的代价是扫描与限速压力。这与 workers/tryon-queue/wrangler.toml.example「域名未定前不硬编码生产地址」的旧口径冲突：冲突原因是域名已实际定版 workers.dev 且短码通道结构上需要预知地址，旧口径的前提（域名未定）已不成立；wrangler 示例文件本片不动（片 1 Worker 领地），冲突以本条登记为准。配置内 queue_url 仍以签名内容为准，与 rendezvous 地址是两回事；将来换自定义域名随新版 App 更新常量，文件通道不受影响。
- 影响页面：只隐私与数据页试穿队列卡与新增输码弹窗；数据结构只多一份私有幂等暂存文件（不进备份口径与配置同目录），备份、偏好键不动。合入串行在片 1 Worker PR 之后，合入不发版；Worker 部署与建表另行批准，未部署前短码兑换连不上会明说，文件与手动通道不受影响。真机归 #467：荣耀与一加输码整圈、电信直连兑换端点可达性未验。
- 谁确认：用户 2026-12-27 批准实现扫码加短码双通道；codex 方案评审定 rendezvous 硬编码、删二维码 u、幂等键重试口径，终审绑最终 head。
- 关联 PR：本 PR（Refs #645、#467）。不关闭原因：片 1 Worker、片 3 扫码、片 4 文档与真机清单未完。

## 2026-12-27 Ed25519 验签收口到内置实现（Issue #603 / #645 片 0）

- 改了什么：试穿配置导入与更新清单两处 Ed25519 验签从平台 KeyFactory/Signature 收口到同一内置实现（BouncyCastle 轻量 API bcprov-jdk18on 1.87，直接调用 verify 类，不注册 JCA provider；SPKI 固定 44 字节形状解析后取原始公钥）。配置导入失败分类新增 UNKNOWN_KEY（issuer/key_id 不认识），与签名不成立分开文案。新增 RFC 8032 向量、篡改、S+L、小阶点、JDK 差分测试。
- 为什么改：Android 官方 KeyFactory 算法表无 Ed25519，平台路径靠 OEM provider 是否提供；文文酱一加导入报不可信、荣耀正常，根因假设为一加缺该 provider（确切阶段未证实）。双通道（#645）兑换回的配置同样要验签，不先收口扫码输码在一加同样失败。codex 评审否决手写曲线，定 BC 轻量 API；所有设备同一路，不保留平台并行路径。
- 影响页面：无界面变化，只多一种失败文案；数据结构、备份、偏好键不动。APK 增量以本 PR 实测为准。真机归 #467：修复版须手动安装到一加后验配置导入与应用内更新，荣耀回归。
- 谁确认：用户 2026-12-27 批准实现扫码加短码双通道；codex 方案评审定 BC 路线，终审绑最终 head。
- 关联 PR：本 PR（Refs #603、#645、#467）。合入不发版。

## 2026-12-27 配置扫码加短码双通道片1 Worker 口径（Issue #645）

- 改了什么：试穿配置导入新增一次性兑换码通道的 Worker 侧（片1，App 输码片2、扫码片3随后，串行合入在片0 #646 之后）。二维码载荷定为 `wenwen-tryon://config-code?v=1&c=<22 位长码>`，不带地址参数，App 只向内置兑换地址兑换，兑换地址硬编码的取舍在片2 落码时登记；短码 8 位数字。申请端只认主 OPERATOR_TOKEN 并服务端 Ed25519 验签（受信公钥表与 App 同源、规范化串共享向量），码过期固定为 min(申请加 72 小时, 签名 import_deadline)；兑换端点是全仓唯一免鉴权路由且精确匹配，失败同形 404，首次成功后 10 分钟内只许同幂等键重试最多 4 次。专用 CONFIG_CODE_SECRET 经 HKDF 域分离派生 HMAC 与 AES-256-GCM 键并带 key version，不从 OPERATOR_TOKEN 派生；库中只存码哈希与配置密文，密文撤销、过期、重试窗后删除。限速分层：per-IP 内存软桶 5 次每分钟，落库全局短码 10 次每分钟、300 次每天，长码单独桶，故障 503 失败关闭，主令牌可重置额度。存储只走 Supabase 两表四 RPC（RLS 全开无策略、RPC 只授 service_role），DO 加 KV 与 D1 加 R2 回 503。operator CLI 新增 config-code 申请与 config-code-reset 重置命令。细则见 workers/tryon-queue/README.md 配置兑换码节。
- 为什么改：文件导入对文文酱太繁琐，旧文件导入窗已过期；双通道只搬运签名配置不产生信任，验签与导入管线不变。方案经 codex 评审修订九条 P0（删二维码地址参数、专用密钥、幂等键重试、服务端验签固定过期、RPC 原子、公开路由精确匹配、限速分层、同形 404、密文到期删除）后分片落码。
- 影响页面：本片无界面变化，只改 Worker、operator CLI 与文档；App 侧入口、输码与扫码界面在片2、片3。合入不发版、不部署、不建生产表，生产部署（Supabase 建表加 Worker 部署加设置 CONFIG_CODE_SECRET）另行批准。真库 RPC 并发、Workers WebCrypto Ed25519 实测、电信直连可达性未验证。
- 谁确认：用户 2026-12-27 批准实现扫码加短码双通道；修订口径以 codex 评审为准。
- 关联 PR：本 PR（Refs #645，不关闭原因：片2 App 短码、片3 App 扫码、片4 文档收尾未落；串行合入排在片0 PR #646 之后）。

## 2026-12-27 令牌与基准同行口径（Issue #642 / PR #643）

- 改了什么：页面专属令牌与该页截图基准随页面 PR 同行，PR 正文说明并逐张核对；全 App 令牌（颜色、字阶、间距档位等跨页数值）与跨页基准更新仍单独提 PR。同步 ENGINEERING-SPECS、AGENTS、design-spec、ci-spec、visual-baseline、DESIGN-TOKENS 与 DesignTokens 头注释（源文件与 docs 镜像，今日页指纹随注释刷新、整屏图不变）。
- 为什么改：旧口径要求令牌与基准一律单独提 PR，理由是影响全 App；页面专属布局令牌与该页基准与页面代码不可拆，硬拆会让中间 PR 截图 CI 必红、令牌删除先行编译失败。用户 2026-12-27 同意建议一更新口径，规则意图（全 App 影响单独看）不削弱。
- 影响页面：无界面变化，只改工程规范口径；本 PR 搭配页专属令牌与搭配基准同行合规。
- 谁确认：用户 2026-12-27 同意；codex 复审绑最终 head。
- 关联 PR：本 PR（Closes #642，Refs #467 真机清单）。合入不发版。

## 2026-12-27 搭配页主体对齐旧版部位带布局（Issue #642）

- 改了什么：搭配页主体改回旧版部位带布局。部位加当前件名标题移到卡外上方（无图标 chip、无长胶囊压衣服，件数只进语义、件名截断语义读全名）；去掉白色容器卡、两侧渐隐与分页点胶囊；中间大卡 190dp 照片改裁切填满（ContentScale.Crop），两侧露边各约 62dp 为相邻单品卡（露边透明度 fanPeekCard 0.55 改 0.8）；锁定描边改中卡描边，锁徽标移到中卡右上角 48 热区一步解锁不变；扇形锚点改中间大卡上沿。权重槽总高 148/156/156/100 合计 560 不变，含卡外标题 20 加标题卡距 4，中卡高 124/132/132/76，实际按可用高弹性收缩强制一屏，AI 理由出现时同样收缩，按钮 40、底栏 64、新配色、顶栏全部不动。删令牌 containerChipSize、containerPaddingH、containerPaddingTop、containerFadeWidth、containerDotsHeight，containerTitleRowHeight 26 改 20；docs 镜像、DESIGN-TOKENS、design-spec、ELEMENT-CONTRACT、AGENTS 同步。截图基准逐张核对，证据与旧版图并排量占比。
- 为什么改：用户 2026-12-27 发旧版搭配页真机图指示对齐这个主体内容布局；test.44 容器卡版标题长胶囊压衣服、竖图 contain 两侧大白边、露边被渐隐抹掉。
- 影响页面：只搭配页主体亮暗全态；数据结构、备份、偏好键不动。真机观感归 #467，荣耀 Magic6 与一加 Ace 2 Pro 未验。
- 谁确认：用户 2026-12-27 指示；codex 终审绑最终 head。
- 关联 PR：本 PR（Closes #642，Refs #467 真机清单）。合入不发版。

## 2026-12-27 底栏回顶态只换图标、标签保持衣橱（Issue #639）

- 改了什么：衣橱页底栏回顶态可见标签恒为「衣橱」，不再变四字「回到顶部」，只换 B 半圆代钩图标（ic_wardrobe_top）；读屏描述与可见标签解耦，回顶态 contentDescription 保留「回到顶部，已选中」，常态仍「衣橱，已选中」，Role.Tab 与 selected 不变。胶囊 56x52、栏高 64、字号、状态机、点按回顶、拖中恢复原图标全部不变，不缩字号。BottomBarScreenTest 改断言（可见「衣橱」、无可见「回到顶部」文字、读屏描述点按回顶不切 Tab）；重录 wardrobeBottomBarBackToTopLight/Dark 两张 361x800 基准并刷 manifest/catalog 核对；design-spec、AGENTS、assets/icons/README 同步新口径。
- 为什么改：用户 2026-12-27 定版回顶态只换图标、可见标签保持「衣橱」；四字标签在 56dp 胶囊内与邻居两字标签留白不一致。发现性靠口头告知文文酱，不加常驻提示小字。
- 影响页面：只衣橱根页底栏回顶态（双材质同行为）；数据结构、备份、偏好键不动。真机观感归 #467，荣耀 Magic6 与一加 Ace 2 Pro 未验。
- 谁确认：用户 2026-12-27 定版；codex 终审绑最终 head。
- 关联 PR：本 PR（Closes #639，Refs #467 真机清单）。合入不发版。

## 2026-12-27 底栏滑动选择（Issue #630）

- 改了什么：底栏新增滑动选择（参考 kudo 拖拽透镜机制，形变保守）。容器横向拖拽超过 touchSlop 接管并消费后续事件防误点击，点按路径不变；胶囊 snap 跟手、预览高亮最近 Tab、页面松手才切，胶囊位置单一 Animatable 所有权不双驱动；落点按五槽四舍五入（含加号槽），落加号槽回原选中、加号永不呈选中态、拖过加号与加号起拖不触发录入，拖拽结束吞迟到点按；未跨相邻槽中点回原位，快甩只按位置不加格；松手临界阻尼弹簧刚度 1000 落定（Motion.bottomBarPillSettleStiffness），拖中胶囊放大上限 1.05（BottomBar.dragPillScale），不做速度拉伸与 panelOffset；双材质共用；减少动效无形变无弹簧直切、保留跟手；无障碍 Role.Tab 与 selected 语义不变，TalkBack 点按不变。与 #627 自动隐藏互锁：新增 TAB_DRAG hold，拖中底栏常驻、结束按真实位置重判，回顶态拖中恢复原图标与衣橱标签、拖拽不触发回顶。令牌同步 DESIGN-TOKENS 与 design-spec、AGENTS 底栏节。
- 为什么改：用户 2026-12-27 指出 kudo 支持滑动选择我们不支持，确认形变保守、快甩只按位置、排 #627 之后串行；codex 评审 P0（五槽落点加加号回原位、手势接管防误点击、状态单一所有权、#627 互锁）逐项落地。
- 影响页面：四根页底栏双材质；静止态视觉不变，截图基准预期零差异。数据结构、备份、偏好键不动。真机手感归 #467（慢拖、快甩、半拖松手、拖过加号、加号起拖、斜拖、拖出栏外、快速反向、cancel、双材质、TalkBack），一加 Ace 2 Pro 未验。
- 谁确认：用户 2026-12-27 同意方案与排队；codex 终审绑最终 head。
- 关联 PR：本 PR（Closes #630，Refs #467 真机清单）。合入不发版。

## 2026-12-27 衣橱底栏自动隐藏片2：UI 接入与回顶图标（Issue #627）

- 改了什么：衣橱页底栏自动隐藏接入。往下查看内容累计用户拖拽严格超过 50dp，底栏 220ms easeOutCubic 整体下移滑出（有字 64dp 栏高不变、标签随栏、双材质同行为，隐藏距离含鼓包、阴影余量、毛玻璃底距与两式导航栏 inset）；往上查看累计严格超过 50dp 底栏滑回，衣橱 Tab 图标 220ms 淡入缩放变 B 半圆代钩版（新增 assets/icons/wardrobe-top.svg 与 ic_wardrobe_top，共享集增至 47 个 SVG，preview 同步）、标签变回到顶部，点按联合展开搜索头部并平滑回顶，未回整页顶部保持回顶态，回顶（点按、手动、程序）恢复原图标与衣橱标签。方向反转重置、松手清零、仅用户拖拽，惯性与程序滚动不触发；与搜索胶囊共用同一 NestedScrollConnection，状态机观察原始 UserInput 增量只观察不消费，返回值只有搜索真实消费量，禁止双消费，搜索描边与双图标不回归。搜索聚焦、加号抽屉打开 hold 常驻，释放按同步读取的整页真实位置重判；切 Tab、离页代次守卫复位常态；减少动效直接切换；内容 92dp 留白保留不跳；隐藏态移出无障碍树；顶部通知浮层不受影响。时长令牌 Motion.wardrobeBottomBarAutoHideMs 与 wardrobeBottomBarIconMorphMs 各 220 登记并同步 docs 镜像与 DESIGN-TOKENS。截图基准新增衣橱底栏隐藏与回顶亮暗 4 张，196 增至 200，catalog、manifest、FREEZE 与 CI replay 计数四处同步。选中胶囊 56x52 罩图标加文字不变。
- 为什么改：用户 2026-12-27 裁决三状态、B 半圆代钩图标与有字 64dp 不变，排 #625、#626 之后串行；片1 纯状态机已锁阈值与 hold 边界，本片接 UI、图标、截图与三态 GIF。fluxdo 只作累计阈值、220ms 与 hold 机制参考，图标变形按上滑显示触发、原距顶 1000dp 作废，以用户口径为准。
- 影响页面：只衣橱根页底栏显隐与衣橱 Tab 变形，其余根页底栏常驻不变；数据结构、备份、偏好键不动。真机手感归 #467（慢拖、快甩、半拖松手、回顶中断、抽屉与搜索 hold、140% 字体标签），一加 Ace 2 Pro 未验。
- 谁确认：用户 2026-12-27 裁决；codex 方案评审 P0（原始增量观察、整页 atTop、hold 权威位置、generation、联合回顶、松手清零）逐项落地，终审绑最终 head。
- 关联 PR：本 PR（Closes #627，Refs #467 真机清单）。合入不发版。

## 2026-12-27 衣橱底栏自动隐藏片1：纯状态机（Issue #627）

- 改了什么：新增 WardrobeBottomBarState 纯状态机与几何函数、单测，本片不接 UI、界面行为不变。口径按用户 2026-12-27 裁决：只做衣橱页，往下查看内容累计拖拽严格超过 50dp 隐藏底栏，往上查看累计严格超过 50dp 显示并变形回顶图标，回到整页顶部（网格回顶且搜索头部展开）恢复原图标；方向反转重置、仅用户拖拽、松手清零，原距顶 1000dp 触发作废。搜索聚焦与加号抽屉双 hold 常驻，释放按同步读取的真实位置重判。阈值常量 WARDROBE_BOTTOM_BAR_AUTO_HIDE_THRESHOLD_DP 50 与搜索阈值常量同置衣橱模型层；220ms 滑入与图标变形时长令牌随片2 动效接入登记，本片不改令牌文件、不触发今日页指纹。隐藏下移几何为鼓包加栏高 64 加阴影余量加两式导航栏 inset 与毛玻璃底距，标签随栏，内容 92dp 留白不变。单一增量契约：片2 与搜索胶囊共用同一 NestedScrollConnection，状态机观察原始 UserInput 增量只观察不消费，返回值只有搜索真实消费量，禁止双消费。
- 为什么改：用户确认三状态效果与 B 半圆代钩回顶图标、有字 64dp 不变，排 #625、#626 之后串行；先落纯状态机把阈值、反转、hold、回顶边界单测锁死，片2 再接 UI 与 GIF，避免手势逻辑与截图热点同 PR 混杂。fluxdo 只作累计阈值、220ms 与 hold 机制参考，触发口径以用户裁决为准。
- 影响页面：本片无界面变化，截图基准预期零差异；片2 接衣橱页底栏显隐、回顶图标、搜索与抽屉 hold、亮暗基准与三态 GIF。数据结构、备份、偏好键不动。真机手感归 #467，一加 Ace 2 Pro 未验。
- 谁确认：用户 2026-12-27 裁决三状态、B 图标与有字 64dp；codex 方案评审 P0 修正（原始增量观察、整页 atTop、hold 权威位置、generation、联合回顶）登记片2 约束。
- 关联 PR：本 PR（Refs #627，不关闭原因：片2 UI 接入未落，Refs #467 真机清单）。合入不发版。

## 2026-12-27 搭配容器卡权重修正（Issue #634）

- 改了什么：四卡行高按权重 148/156/156/100（合计 560），中列洗色区 134 改 190dp，渐隐 48 改 24dp，卡间距 6 改 4，卡按钮距 18 改 8；标题与分页点改浮层不占布局高，衣服撑满卡高；横滑首尾哨兵循环，首项左侧与末项右侧均有露边，滑停无动画跳回真实页，分页点与语义只报真实页，哨兵不重复暴露给 TalkBack。高度账 361x800 一屏闭合，AI 理由出现时卡高弹性收缩保一屏，按钮 40、底栏 64 不动。
- 为什么改：#632 容器卡合入后衣服只占卡高约 61%、大片空白，用户判定不如改前并确认按权重分、宽度重分配、衣服占满主体、行高加大。
- 影响页面：搭配页亮暗全态，截图基准逐张核对并与预期并排量占比；数据结构不动。真机归 #467，一加未验。
- 谁确认：用户 2026-12-27 确认权重版；codex 终审绑最终 head。
- 关联 PR：本 PR（Closes #634，Refs #467）。合入不发版。

## 2026-12-27 衣橱搜索胶囊描边与双图标统一（Issue #626）

- 改了什么：衣橱搜索胶囊改 surface 底（亮白、暗 #3B352F）加 outlineStrong 1dp 描边（亮 #E4D5D2、暗 #5D534A），展开静态与飞行壳同形；Alpha.searchCapsuleBackground 0.5 改 1，飞行尾段底色与描边共用 wardrobeSearchBackgroundAlpha 同一返回值同步淡出，中间帧描边不先于底色消失，收起落稳同归零只剩裸图标。筛选改 24dp 描边漏斗矢量（新增 assets/icons/filter-funnel.svg 与 ic_filter_funnel，24 网格线宽 1.8 圆头，共享集增至 46 个 SVG，preview 同步）tint textPrimary，与收起态搜索图标同尺寸同色同线宽，展开、收起、飞行副本三处同形，不带圆圈底；48dp 热区与已应用角标保留，角标偏移 7/-5 改 8.5/-6.5 保持绝对位置不变（图标 27 改 24 的半差补偿）；生成图 ic_filter_funnel_light/dark 两份 PNG 退役，Wardrobe.headerIconButtonSize 令牌删除。几何、手势、飞行落点与语义描述不变；底栏保持有字 64dp、选中胶囊罩图标加文字（#629 口径）不回归。
- 为什么改：test.43 真机亮色搜索框边缘看不清（旧 surfaceMuted alpha 0.5 合成对比约 1.02:1），收起态搜索裸图标与筛选圆圈底形态、尺寸、颜色三不一致；用户 2026-12-27 确认效果图与本片范围。
- 影响页面：衣橱页展开、收起、飞行中间帧与角标态亮暗，截图基准逐张分类重录；数据结构、备份、偏好键不动。真机点归 #467（亮暗边缘可辨、飞行尾段描边淡出、双图标同形、角标不遮挡），一加 Ace 2 Pro 未验。
- 谁确认：用户 2026-12-27 确认；codex 独立会话终审绑最终 head。
- 关联 PR：本 PR（Closes #626，Refs #467 真机清单）。合入不发版。

## 2026-12-27 搭配容器卡与强制一屏、标题统一、图标线框（Issue #625 片2）

- 改了什么：搭配页四槽改白色容器卡对齐确认图：标题进卡（图标 chip 加部位名加件数，当前件名保留截断、语义读全名），中列洗色区 134dp 单品 contain 完整显示不裁切，两侧露边在容器内渐隐到容器底，分页点仅多页（当前粉色长点、封顶 7 点窗口），锁定容器描边加右上锁徽标压外沿、48 热区一步解锁，亲手留空锁定同样给徽标。强制一屏不滚动，高度账 361x800 真机口径闭合 800/800：状态栏 42 加标题 64 加下距 4 加 AI 条 30 加四卡 132/140/140/96 加卡间距 6x3 加卡按钮距 18 加按钮视觉 40 加按钮底栏距 4 加底栏 64 加底边距 8；AI 条有真实理由才显示一句、无理由隐藏不留白、余量落卡按钮距按钮位置不变；小屏与 140% 字体卡高按比例弹性收缩保一屏，溢出属阻塞不裁字不缩热区。底部按钮视觉高 56 改 40，热区 48 独立外扩不占布局高、只探进上下间距不抢卡片手势。一级标题全 App 统一高度：共享 Header 标题列改顶锚点，有无副标题标题字顶同一高度，无副标题的搭配页上移约 13dp，其余根页上移约 4dp；顶栏总高 64 不变，上移省出的空间在标题盒内转为标题下方呼吸，内容起始由标题下距 8 改 4 控制、省出 4dp 归内容区，卡区高度由高度账 508 保证，不被顶栏空白吃掉；顶栏结构保持实机左标题加右 AI 图标，不照确认图居中标题。ic_ai_sparkle 改线框版（同路径 stroke 1.8、fill 透明、圆角连接，源 SVG 同步），tint 统一 textPrimary 全仓 7 处（搭配顶栏、AI 条、扇形围绕它、今日 hero 与完成卡、导入、加载卡），状态实心（已喜欢、已收藏）与 ic_more 保留。手势不变：横滑换件、上下滑换一套、长按扇形、双击锁；整页无滚动后纵向恒为换套候选，方向锁 12dp 与纵向比 1.3 不变。旧带令牌 bandLabelHeight、bandCardWidth、bandCardHeight 三档、bandGap 删除，容器卡令牌入 DesignTokens.Match 并同步 DESIGN-TOKENS、AGENTS、design-spec。
- 为什么改：test.43 真机与确认图主体结构差异（无容器、标题带外、照片裁切、露边被屏边切断、无分页点）加用户追问一级标题比其他根页低约 9dp；用户 2026-12-27 最终裁决容器卡、强制一屏、按钮调低、图标 A 方案线框统一文字色，覆盖 codex 此前接受滚动 24dp 的建议。手势标注不进界面，顶栏不照确认图结构。
- 影响页面：搭配页全态、四个根页标题位置、今日与导入的 AI 图标；截图基准逐张分类重录。数据结构、备份、偏好键不动。真机点归 #467（一屏观感、contain 真实照片留白、140% 字体弹性卡高、按钮热区不抢手势、锁徽标遮挡、标题对齐），一加 Ace 2 Pro 未验。
- 谁确认：用户 2026-12-27 最终裁决（含标题对齐追问）；codex 独立会话终审绑最终 head。
- 关联 PR：本 PR（Closes #625，片1 已合入、片3 底部动作收口并入本片无需单拆，Refs #467 真机清单）。合入不发版。

## 2026-12-27 底栏加号几何对齐预期图（Issue #625 片1）

- 改了什么：底栏加号与选中胶囊几何按用户最终裁决对齐预期效果图（约 34dp 档）。鼓包宽 76 改 60、高出栏顶 20 改 6（浅隆起，余弦剖面不变）；加号圆直径 40 改 34，圆心由栏顶下 4 改栏顶下 20（新增令牌 addCenterOffset，与 Tab 图标行大致齐平），圆顶由高出栏顶 16 改低于栏顶 3（addButtonProtrusion 16 改 -3），图标盒 30 改 26，触摸热区 48 不缩，热区顶偏移由令牌推导。选中胶囊先按只罩图标落 51x20，用户同日新裁决推翻改罩图标+文字：两式统一 56x52、圆角 26 全圆，顶距栏顶 6（pillTopInset，上下各留白 6 不撑满栏高 64）。栏高 64 不变。contentBottomPadding 92 不减并记录量测依据：毛玻璃式栏总占用 82（底距 12 加鼓包 6 加栏高 64），92 留净空 10；减到 78 会让四根页末行钻进毛玻璃栏顶 4dp，实心式占用 70 净空 22。AGENTS、design-spec、DESIGN-TOKENS、ELEMENT-CONTRACT 底栏节同步现行数值（契约表旧 56 圆钮口径一并修正）。
- 为什么改：test.43 真机反馈加号太突出；#605 确认口径是圆基本嵌栏内、顶边只轻轻隆起，#613 落地参数（鼓包 20 加圆 40 加圆心栏顶下 4）与口径和预期图不符，属参数定版错误。用户 2026-12-27 裁决 34 档、圆心取 20、胶囊罩图标+文字（同日新裁决推翻只罩图标）、栏高保持 64，覆盖 codex 此前 36 档倾向。
- 影响页面：四个根页底栏两式亮暗，截图基准逐张分类重录（预期变化只在底栏区）；数据结构、备份、偏好键不动。真机点归 #467（加号观感、胶囊罩图标+文字协调感、粉点位置、滚到底末行不遮两式），一加 Ace 2 Pro 未验。
- 谁确认：用户 2026-12-27 最终裁决；codex 独立会话终审绑最终 head。
- 关联 PR：本 PR（Refs #625，不关闭原因：片2 容器卡与强制一屏未落）。合入不发版。

## 2026-12-27 令牌606片6：文档扫描旧名删除与收尾（Issue #614）

- 改了什么：删除旧名字段 accentCamel/accentPink/iconBackground 与零消费者 bottomBarAdd（颜色字段 58 档减为 54 档），不改任何色值。消费者先分类等值迁移再删：accentPink main 40 处等值迁 accent（亮 #FF8493/暗 #CD7049，心/锁/开关轨/点缀与 4 处小字参考图口径原样）、iconBackground main 15 处等值迁 surfaceMuted（亮 #F7F2F0/暗 #4A423A）、accentCamel main 消费者 0、测试图示 1 处迁 IllustrationColors.camel 等值 #B98A5E。primaryButton/onPrimaryButton、chipSelected/onChipSelected、stateSelected/onStateSelected、bottomBarSolid 系为组件语义字段保留，单源等值指向 accent/onAccent/accentSoft/accentStrong 不复制字面量，登记收口不留借名。token-audit 新增旧名回潮全禁（app/src 全部 Kotlin 含 ui/theme 与测试，含 accentSoftPressed 未设字段防自创）、accent 小字拦截（Text color=accent 判违规，既有 4 处文件加首参精确白名单）、docs/DesignTokens.kt 镜像逐字一致机器校验，自测负例覆盖。TokenTest 新增旧字段不存在反射断言（54 档）与对比度逐对断言（surfaceMuted/accentSoft/selectedWash/aiStrip/surfaceRaised 上主字亮暗达标、次级字对浅底数值登记不达标、accentStrong 对页底/洗底/AI 条、底栏栏体选中未选中与药丸、danger 对 surfaceMuted、danger 容器对；例外三项亮白字 2.34/渐变深端 2.50、暗奶油字 3.21 单列数值不断言达标）。文档同步：DESIGN-TOKENS 删旧名行、AGENTS 颜色口径改修正色板三档、AGENT-RULES SCAN-COLOR-01 登记新扫描、ELEMENT-CONTRACT 与 FLOW-DESIGN-SPEC 现行令牌名替换、SEMANTIC-TOKEN-GAPS 与 TOKEN-AUDIT 登记六片闭环，历史条目与 pr-evidence 保留不重写。
- 为什么改：#606 六片串行收尾，用户 2026-12-26 确认修正色卡按此推进；旧名按长相命名且与语义字段双源，片1 定版零消费者证明后片6 删除，审计防回潮。
- 影响页面：全部页面颜色引用来源等值替换，数值逐字段相等、零视觉差异；截图基准 196 张不重录，CI Screenshot tests 零阈值逐张把关。数据结构、备份格式、保存态与偏好键（含 bottom_bar_style）不动，无数据迁移。未验证清单转 #467 真机：danger 暗 #F2B8B5、开关、天气胶囊冻结值、渐变方向与按下态、毛玻璃 alpha、accent 小字 4 处观感，一加 Ace 2 Pro 未验如实标注。
- 谁确认：用户 2026-12-26 确认色卡并定版六片队列片6 收尾；codex 方案评审与绑最终 head 终审。
- 关联 PR：本 PR（Closes #614、Closes #606 母项六片完成、Refs #467 真机清单）。合入不发版。

## 2026-12-27 令牌606片5：底栏双材质接入 #605（Issue #613）

- 改了什么：底栏双材质落码。实心贴底栏为默认（用户 2026-12-27 确认，覆盖 #605/#613 正文待裁决），毛玻璃悬浮胶囊可选，主题外观页两行可选卡（贴底栏/悬浮胶囊）替换假行「底栏形态」，点选即时生效，BottomBarStyle（solid/glass）存 settings-ui 键 bottom_bar_style，未知/缺失回退实心。两种材质共用椭圆凸起轮廓：顶边在加号处余弦剖面平滑隆起鼓包（宽 76dp、高出栏顶 20dp），加号圆 40dp 约栏高六成嵌鼓包（圆心栏顶下 4dp、触摸热区 48dp、图标盒 30dp），栏高 64dp、五槽位、内容留白 92dp 不变。毛玻璃保留左右内缩 16dp、底距 12dp、四角圆角 28dp；实心全宽贴底、顶角圆角 20dp、底边方角，栏体背景延伸进导航栏区、槽位抬升在 inset 之上。选中药丸两式共用滑动 160ms 跨加号淡出、按下缩放、选中放大、震动、粉点、读屏与 reduce-motion 直接落位；药丸高 52dp 圆角 18dp，毛玻璃宽 56dp、实心宽 62dp，选中图标标签 accentStrong、未选中 textSecondary 口径。新增实心语义字段 bottomBarSolid（亮 #FFFFFF/暗 #2A241E，#606 修正值）、bottomBarSolidBorder（等值 outlineSubtle，未验证）、bottomBarSolidPill（等值 accentSoft）、bottomBarSolidPillPressed（accentSoft 向 accent 推导亮 #FFD3D9/暗 #63402B，未验证）、bottomBarSolidSelected（等值 accentStrong）、bottomBarSolidUnselected（等值 textSecondary）；加号走 addGradient 加 onAccent，不新设双源字段，#605 正文旧色值全部作废不落码。备份随行：BackupSettings.bottomBarStyle 可空，旧备份缺字段恢复保留本机材质，白名单只认 glass/solid、非法值按设置校验报错不静默吞；旧版读新备份时 parseSettings 只读已知键、未知字段忽略（开工实查）。恢复同步与中断恢复重读偏好同步材质。token-audit 底栏描边白名单更新为双材质精确调用，zero 豁免 9 增至 10（导航 inset 零值，codex 评审实测纠正）。
- 为什么改：#605 用户决定底栏第二种材质加设置切换，#606 修正色卡确认后六片串行片5 接入；默认实心与共用鼓包、加号约六成为用户 2026-12-27 确认口径，验收基准 #605 四态确认图（毛玻璃暗色设置图标误画裙子例外，正式版齿轮）。codex 方案裁决几何数值（鼓包 76x20、加号 40、热区 48、实心顶角 20、药丸高 52 圆角 18）；其药丸实心 accentStrong 底加 onAccent 字与确认图浅底深字及 #613 字段口径冲突，不采，药丸底 accentSoft、字 accentStrong。
- 影响页面：四个根页底栏默认变实心贴底，毛玻璃新几何另录今日页亮暗基准（196 张，catalog/manifest/CI replay/FREEZE 四处计数同步）；主题外观页假行变两行可选卡（theme-font 六张随之变化）。截图逐张分类核对禁整体重录，预期变化只在底栏区与主题页卡行。整屏今日页亮暗随实心底栏重截，录制环境由 ins redroid 改为 GitHub Actions 模拟器（API 33、pixel_6、wm 1264x2800/560dpi、演示 09:30，run 52007948828），状态栏高度与内容纵向偏移随环境变化，环境变更记录同步 fullscreen README，不静默换基准。数据结构无迁移，新增偏好键与备份可空字段。真机点归 #467（切换即时生效、杀进程保持、贴底手势条无异色条、滚到底不遮、粉点抽屉两式一致、暗栏体与页底 OLED 分层、毛玻璃 alpha），一加 Ace 2 Pro 未验如实标注。
- 谁确认：用户 2026-12-26 决定双材质与确认图、2026-12-27 确认默认实心与共用鼓包口径；codex 方案评审与绑最终 head 终审。
- 关联 PR：本 PR（Closes #613、Closes #605、Refs #606，不关闭母项原因：片6 收尾未落）。合入不发版。

## 2026-12-27 搭配596片3：手势正交（Issue #599）

- 改了什么：搭配页手势正交定版。槽位左右滑换一件保留 HorizontalPager；整页上下滑换一套全域触发（带区旁观仲裁，方向锁超 12dp 定向、abs(dy)>=abs(dx)*1.3 进纵向候选、横滑归当前带 Pager），未锁定全换、锁定与亲手留空不动，复用 shuffleUnlocked，无可换明说不静默；内容不超高时跟手预览阻尼 0.5 平移带区，位移 72dp 或快甩 800dp/s（位移至少 24dp、抬手前 100ms 窗口估算）触发，半拖松手弹簧回弹不执行，reduce-motion 不平移只判定；内容超高（140% 字体/小屏）慢拖归页面滚动、只认快甩换套。loading、空衣橱无构建区天然禁用，错误态构建区禁用整页换套，收藏中冻结换套与锁定。点按已有单品进大图详情（宿主带 itemId 进 WenwenRoute.ItemDetail，备选件点按看该件详情不改选中），空槽点按仍进选择器；双击当前单品快速锁定/解锁（单击等双击判定窗 220ms，横滑、长按、取消取消单击，备选件双击无动作不进详情不锁槽位），扇形与角标保留为其他锁定入口，读屏语义同步点按详情与双击锁定、自定义动作三项。长按扇形删换一件（FanAction.REPLACE 及图标、文案、单测、Eval、Maestro 同步，ic_replace 资源保留试穿页在用），三项锁定、围绕它、不穿，三扇区中心 150/90/30 度（默认窗口正负 60 度，贴边窗口求解可旋转收窄），半径 92dp、钮 48dp、死区 18dp、长按 420ms 不变；长按等待遇方向锁定中止，扇形接管后整页松手不换套。新增 MatchGesture 纯判定与手势令牌（方向锁 12、纵向比 1.3、触发 72、快甩最小位移 24、快甩速度 800、预览阻尼 0.5、双击窗 220，DESIGN-TOKENS 同步）。一次性手势演示动画可选未做，不阻塞本片。
- 为什么改：母项 #596 已确认四槽布局与手势方案，片1 兼容规则、片2 四槽布局后片3 落手势；横滑已承担换件，扇形换一件与横滑同义移除；整页上下滑接替片2 移除的洗牌图标；点按详情与双击锁定给高频动作一步入口，方向正交防横竖误触。12dp、1.3、72dp、800dp/s 与 220ms 为初值，真机校准归 #467。
- 影响页面：搭配页手势与扇形展开态（match-fan 亮暗逐张重录核对，其余 match 静态截图预期零变化逐张清单）；详情页入口新增搭配来源，数据结构与备份格式不变。真机点归 #467（横竖误触、双击延迟体感、长按接管、140% 慢拖滚动与快甩、60fps 手感），一加 Ace 2 Pro 未验如实标注。
- 谁确认：用户 2026-12-26 确认 #596 方案；codex 方案评审与绑最终 head 终审。
- 关联 PR：本 PR（Closes #599、Refs #596，不关闭母项原因：后续队列未落）。合入不发版。

## 2026-12-27 搭配596片2：四槽布局权重与底部心动试穿（Issue #598）

- 改了什么：搭配页页面切四带渲染（外套、上衣、下装、鞋，matchVisibleSlots 为唯一展示源，matchDisplaySlots 删除，配饰带与 UI 层配饰特判一并删除；ACCESSORY 枚举、历史附加件会话与保存兼容保留片1 口径不动）。带高权重定版登记令牌：外套 104dp、上衣与下装 120dp、鞋 84dp（bandCardHeight 三档拆分，旧等高 80dp 删除），标签行 20dp 不变、带间距 6dp 改 4dp，相邻露边居中推导不变，锁定角标描边无文字可点解锁保留，扇形锚点按所在槽位带高计算；361x800 首屏四带全露，140% 字体纵向滚动兜底不硬挤。AI 理由一行：MatchController 新增与当前套绑定的 aiReason，只认真实推荐管线理由，AI 补全与起始自动补全成功应用且理由非空才写入，亲手换件、清槽、洗牌、单部位 AI 挑一件清除，AI 应用新套无理由清空旧理由，锁定与心动保存不清除；界面有理由显示 aiStrip 胶囊一行、无理由整行不组合不留空高，共几件摘要行删除、缺口由空带表达，试穿语义件数只计可见四槽；保存请求带 aiReason 落库已有 Outfit.aiReason 字段，试穿套理由同源。底部改等宽双按钮：心动描边按钮（即现有保存收藏状态机，已心动填充加实心心加已心动文字与 selected 语义，再点取消心动）加试穿主按钮（状态 label 与未查看红点保留）。顶栏只留 AI 补全图标，收藏书签与洗牌图标移除（洗牌能力保留待片3 整页上下滑接替），副标题常驻手势小字与首次轻提示删除，共享 Header 支持无副标题不留空行。空、loading、错误态同四带口径，错误态保留选择时构建区同四带。Maestro flow03/04/05 与 Eval T15/T17 入口断言同步，AGENTS 与 design-spec 现行口径同步。
- 为什么改：母项 #596 已确认四槽布局与手势方案，片1 先落兼容规则、片2 落四槽布局与底部动作；确认图上衣下装带明显更高，权重按图比例定版（120/104 约高 15%、鞋约低 30%）；初版 112/128/128/92 录图实测有理由行时鞋带被截断，codex 增量裁决修正为现值保证有理由态首屏全露，心动替代顶栏书签不并存两个同义入口，手势发现性用户口头告诉文文酱不留常驻小字。
- 影响页面：搭配页亮暗全态（content、empty、error、fan、font140、real、loading、empty-wardrobe 逐张清单核对禁整体重录，扇形截图锚点随下装带高同步）；共享 Header 无副标题路径只影响搭配页，其余根页副标题不变。数据结构与备份格式不变，aiReason 落已有字段无迁移。真机点归 #467（140% 溢出、底栏遮挡、心动已收藏态观感），一加 Ace 2 Pro 未验如实标注。
- 谁确认：用户 2026-12-26 确认 #596 方案，codex 方案评审与录图后增量裁决带高 104/120/120/84、理由绑定当前套清除规则、心动已心动态文字与语义、洗牌中间态无入口可接受。
- 关联 PR：本 PR（Closes #598、Refs #596，不关闭母项原因：片3 手势与后续队列未落）。合入不发版。

## 2026-12-27 搭配596片1：去配饰兼容与规则（Issue #597）

- 改了什么：搭配页可见槽位数据口径改四槽（外套、上衣、下装、鞋，matchVisibleSlots 为真源），包随配饰槽离开搭配页；MatchSlot.ACCESSORY 枚举与 matchSlotFor 历史映射（包、配饰、其他归配饰兼容槽）保留，MatchSavedState 的 selectedBySlot、lockedSlots、explicitEmptySlots 继续读写 ACCESSORY 字符串，旧保存态恢复不崩不丢。AI 补全、洗牌、围绕它、随机换件、AI 挑一件只认可见槽，候选池与锁定清单过滤配饰槽，不从包、配饰、其他池选件进搭配页，不并入鞋槽；配饰空不算缺口，显式空旧状态可读不误判。旧搭配含配饰作历史附加件保留会话：itemIds 不清洗不丢件，保存与收藏判定含历史件，自动操作不替换，手动换件、轮换、清槽、预锁定对配饰槽拒绝，详情与衣橱入口明示包和配饰不进搭配页；详情、心动、喜欢、试穿记录、穿了记录、备份恢复按原单品清单不变。新试穿定口径只带可见四槽，历史附加件不带入。演示池三只包保留在池中不移除，演示初始包为历史含配饰会话夹具。AGENTS.md 五部位保存口径同步修正，今日洗牌、AI 推荐、衣橱筛选与录入分类不动。新增 Eval 任务卡 T20 历史兼容卡，T15 与 Maestro flow03 本片不改（页面仍五带）。
- 为什么改：母项 #596 已确认四槽布局与手势方案，拆片片1 先落兼容与规则、片2 再改四槽布局截图，避免数据口径与布局截图同 PR 混杂；旧数据不丢是硬要求，回滚 revert 本 PR、无数据清理迁移。
- 影响页面：搭配页数据规则与入口拦截（片1 页面仍五带渲染，matchDisplaySlots 保留供现 UI，片2 #598 切四带后删除）；截图基准预期仅 match-real 亮暗因真实池自动补全不再填包而变化，逐张清单核对禁整体重录，其余基准不变。真机点归 #467，一加 Ace 2 Pro 未验如实标注。
- 谁确认：用户 2026-12-26 确认 #596 方案，codex 方案评审裁决历史附加件保存与试穿拆开、入口与提交双重拦截、演示包作历史夹具保留。
- 关联 PR：本 PR（Closes #597、Refs #596，不关闭母项原因：四片串行未完）。合入不发版。

## 2026-12-26 令牌606片4：暗色换修正色板吸收 #600（Issue #612）

- 改了什么：darkColors 换 #606 确认修正色板（pageBackground #28221D、surface/productCardBackground/settingsCardSurface #3B352F、surfaceRaised/photoBackdrop #453D36、surfaceMuted/iconBackground/settingsSegmentTrack #4A423A、selectedWash #4C4039、textPrimary #F7EFE3、textSecondary/bottomBarUnselected #AEA196、accent #CD7049、primaryGradient #CD7049 到 #C96A44、addGradient #CD7049 到 #C66A45、onAccent #FFF4E1 奶油字、accentStrong #DE8F66、accentSoft/chipSelected/stateSelected #533423、aiStrip #453228、outlineSubtle #4A423B、outlineStrong #5D534A、selectedBorder #B57553），lightColors 全不动、亮基准零变化证明（tryon-fullscreen-light 固定 darkColors 渲染单列）。旧字段暗值单源等值指向语义字段（primaryButton/accentPink/bottomBarAdd/shadowAccent 等值 accent，onPrimaryButton/onBottomBarAdd/bottomBarAddBorder 等值 onAccent，onChip/onState 等值 accentStrong），共用同一色值定义不复制字面量，旧名删除留片6；accentCamel 图示固定色板冻结。暗色渐变启用渲染（primaryBrush/addBrush 横向，片3 已接 CTA 与加号）。M3 primary 随 primaryButton 等值 accent、secondary/tertiary 随 accentStrong/accentSoft 暗值；onError 由 onAccent 改 pageBackground（暗奶油对 danger 仅 1.57，改页底亮 5.04/暗 9.20 均过 4.5，不新增 onDanger 字段，codex 方案裁决）；outline/outlineVariant 仍未接线登记后续统一处理，避免亮暗映射不对称。吸收 #600：#600 暗色单点换色旧值（背景 #262624、卡片 #30302E、陶土 #D97757、主按钮暖炭字等）全部作废不落码，本片合入闭合后 #600 以被 #606 片4 替代关闭、#596 母项登记。
- 冻结与未验证：danger 暗 #F2B8B5、dangerContainer 对、switchTrackOff/settingsSwitchThumb、weatherCapsuleBackground 浅粉、bottomBarGlass/Border/Shadow、drawerScrim/overlayBase/imageBadge 暗值不动（无参考元素或毛玻璃 alpha 未校准）；bottomBarPill/PillPressed 暗按 accent 20%/26% alpha 推导、shadowAccent 暗等值 accent、开关开态轨随 accentPink 变陶土，均登记未验证，底栏最终口径片5 定版；bottomBarSolid 暗 #2A241E 只登记，字段随片5 加；渐变方向按参考图横剖、按下态未量测；photoBackdrop 由奶油换暖棕后白衣小图逐页截图核对。
- 对比度例外（如实标注不假装达标，用户 2026-12-26 确认参考图口径）：暗主字/页底 13.77、主字/卡 10.60、次级/卡 4.80、强调小字/卡 4.74 过 4.5；奶油字/陶土 3.21、/渐变深端 3.43、选中字/胶囊底 4.37 不达 4.5，TokenTest 与 ContrastTest 逐对断言实测数值。无障碍优先级最低口径不变（reduce-motion 保留）。
- 为什么改：#606 旧版色值用户指「这个颜色不对」作废，修正色卡 2026-12-26 确认「按这个推进吧」；六片串行片4 换暗色吸收 #600 先于搭配布局，布局截图直接用新色。codex 方案评审裁决：onError 改 pageBackground、glass/border 冻结不推导、药丸 accent alpha 推导登记、outline 本片不接、accentPink 消费者逐项核截图。
- 影响页面：全部页面暗色（暖棕黑页底、暖棕卡、陶土渐变主按钮奶油字、深棕选中胶囊）；亮色零变化，亮基准逐字节不变证明。截图基准 194 张逐张三分类（亮变/暗变/不变）附 PR，禁整体重录；数据结构、备份格式、外观偏好存储键不动。真机暗色主流程、奶油字观感、天气胶囊协调性归 #467 点记，一加 Ace 2 Pro 抽检未验如实标注。
- 谁确认：用户 2026-12-26 确认色卡按修正令牌推进并定版队列片4；codex 方案评审加绑最终 head 终审。
- 关联 PR：本 PR（Closes #612、Refs #606 与 #600，不关闭母项原因：六片串行未完）。合入不发版。

## 2026-12-26 令牌606片3：亮色换修正色板与渐变启用（Issue #611）

- 改了什么：lightColors 换 #606 确认修正色板（pageBackground #FEF4F5、surface/productCard/surfaceRaised #FFFFFF、surfaceMuted #F7F2F0、photoBackdrop #FBF6F3、selectedWash #FBECEB、textPrimary #1D1718、textSecondary #7D7370、accent #FF8493、primaryGradient #FFA3AE 到 #FF7A8A、addGradient #FFB6BF 到 #FF93A2、onAccent #FFFFFF、accentStrong #D34E67、accentSoft #FFE4E6、aiStrip #FFE7EA、outlineSubtle #EFE3E1、outlineStrong #E4D5D2、selectedBorder #F6A8B2、danger #C0392B），darkColors 52 字段全不动，TokenTest 全表锁定暗值。旧字段亮值单源等值指向语义字段（primaryButton/accentPink/bottomBarAdd/shadowAccent 等值 accent，chipSelected/stateSelected 等值 accentSoft，onChip/onState 等值 accentStrong，iconBackground/settingsSegmentTrack 等值 surfaceMuted，settingsCardSurface 等值 surface，bottomBarUnselected 等值 textSecondary），共用同一色值定义不复制字面量；暗色旧值与新语义不等值，调用点字面迁移留片4/片6，不为语义统一牺牲暗色零变化。accentCamel 只剩图示固定色板 2 处冻结。渐变启用渲染：ColorTokens.primaryBrush/addBrush 横向渐变，起止等值时走 SolidColor 实心路径（暗色片4 前与平涂逐像素一致）；CTA 逐处改渐变（共享 WenwenPrimaryButton、详情/录入/搭配/Muse 导入/试穿配置/试穿状态区主按钮/设置脚手架主按钮/洗牌试穿胶囊/编辑头部 filled/试穿全屏 filled/升级弹窗确认/心动试穿胶囊/底栏加号），徽标/锁角标/通知条/提示条/选中框保持平涂，MyOutfits 选中分段改 chipSelected/onChipSelected 口径（暗等值不变）。M3 primary 仍 primaryButton（亮现等值 accent，对话框按钮随亮换粉），secondary/tertiary 随 accentStrong/accentSoft 亮值，outline 未接线保持。
- 冻结与未验证：switchTrackOff/settingsSwitchThumb/weatherCapsuleBackground/bottomBarGlass/Border/Shadow/drawerScrim/overlayBase/imageBadge/dangerContainer 对亮值不动（无参考元素或 alpha 未校准）；bottomBarPill/PillPressed 亮按 accent 12%/18% alpha 推导、shadowAccent 亮等值 accent、开关开态轨随 accentPink 变粉，均登记未验证，底栏最终口径片5 定版；surfaceRaised 与 surface 同为纯白，弹层层级靠阴影描边，真机看是否糊；渐变方向按参考图横剖、按下态未量测。bottomBarSolid 字段随片5 加，本片只登记亮值 #FFFFFF。
- 对比度例外（如实标注不假装达标，用户 2026-12-26 确认参考图口径）：亮主字/页底 16.39、次级/白卡 4.61、danger/白卡 5.44 过 4.5；白字/主粉中位 2.34、/渐变深端 2.50、/渐变浅端约 1.89、选中字/白 4.15、选中字/胶囊底 3.46（粗体标签）、次级/粉页底 4.27、accentStrong/粉页底约 3.85 不达 4.5，TokenTest 与 ContrastTest 逐对断言实测数值。无障碍优先级最低口径不变（reduce-motion 保留）。
- 为什么改：#606 旧版色值用户指「这个颜色不对」作废，修正色卡 2026-12-26 确认「按这个推进吧」；六片串行片3 先换亮色再布局，布局截图直接用新色。codex 方案评审裁决：暗渐变走实心路径、旧字段单源别名加暗全表锁定、心动试穿纳入 CTA、药丸推导须截图验证后合入、194 张基准口径以实查为准（#611 写 195，catalog/manifest/磁盘实查 194，PR 登记差异不补无效图）。
- 影响页面：全部页面亮色（粉页底、白卡、粉渐变主按钮白字、软粉选中胶囊、浅粉加号）；暗色零变化，暗基准逐字节不变证明。截图基准 194 张逐张三分类（亮变/暗变/不变）附 PR，禁整体重录；数据结构、备份格式、外观偏好存储键不动。真机亮色主流程、主按钮白字观感、选中胶囊与 AI 条归 #467 点记，一加 Ace 2 Pro 抽检未验如实标注。
- 谁确认：用户 2026-12-26 确认色卡按修正令牌推进并定版队列片3；codex 方案评审加绑最终 head 终审。
- 关联 PR：本 PR（Closes #611、Refs #606，不关闭母项原因：六片串行未完）。合入不发版。

## 2026-12-26 令牌606片2：M3 角色映射补全与 danger 接线收口（Issue #610）

- 改了什么：Theme 映射抽为 internal 纯函数 wenwenColorScheme(dark)（Theme 与 TokenTest 同源），逐角色核消费者后等值接线，零视觉差异。消费者实查（基线 10bcd5de，app/src/main）：AlertDialog 25 处、TextButton 67 处、DropdownMenu 5 处、ModalBottomSheet 4 处（容器全显式 pageBackground、1 处显式 scrim）、OutlinedTextField 2 处（队列配置表单，含 isError 错误态）、BasicTextField 8 处（光标全显式）、Slider 1 处（拇指与轨道显式、刻度走默认）、CircularProgressIndicator 6 处全显式、Button 2 处与 OutlinedButton 1 处全显式、HorizontalDivider 1 处显式、Surface 1 处显式；Snackbar、FilledTonalButton、M3 Chip、FAB、NavigationBar、TabRow、SegmentedButton、DatePicker、NavigationDrawer、M3 Switch/Checkbox 均无调用（开关、胶囊、底栏自绘走令牌）。
- 映射表（已接线）：primary=primaryButton、onPrimary=onPrimaryButton（对话框 TextButton 文字与文本选择色消费者；候选 primary=accent 会把对话框按钮从黑/奶油改驼色，属可见换色，本片不切，片3/片4 换色时重新核消费者再定，不预先承诺）；background=pageBackground、onBackground=textPrimary、surface=surface、onSurface=textPrimary、onSurfaceVariant=textSecondary（对话框正文）；secondary=accentStrong（对话框图标，等值原 accentCamel）；tertiary=accentSoft（等值原 accentPink，现未发现明确消费者，保留既有映射不重新暴露默认色）；error=danger（亮 #B3261E 本片不变、改 #C0392B 归片3，暗 #F2B8B5 保持现值，参考图无此元素未真机确认，不写成已验证新视觉）、onError=onAccent（亮白、暗 #100E0C，对 danger 对比度亮暗均不低于 4.5:1，TokenTest 断言）；新增 dangerContainer/onDangerContainer 字段对（颜色语义 50 档增为 52 档，亮 #F9DEDC/#410E0B、暗 #8C1D18/#F9DEDC，等值承接 tona 探针实测基线 M3 默认 errorContainer/onErrorContainer 实值，不搬 #606 旧表新色、不借 surfaceMuted/accentSoft 冒充），errorContainer=dangerContainer、onErrorContainer=onDangerContainer；surfaceContainerLow=surface、surfaceContainer=surfaceRaised、surfaceContainerHigh=surfaceRaised（菜单与对话框容器消费者，等值 surface 现值，语义分档不声称已有视觉层级差，surfaceRaised 改值时须重审菜单与对话框）；surfaceTint=surface 保持现值（显式偏差登记：容器色同为 surface 时 tonal elevation 无可见混色，改 accent 会改变弹层底色属换色，归片3/片4 一并裁决，本片不假称已恢复 tonal tint）。
- 未映射登记（保留当前 M3 默认、未完成语义接线，不写成已补全）：primaryContainer/onPrimaryContainer、secondaryContainer/onSecondaryContainer、tertiaryContainer/onTertiaryContainer、onSecondary、onTertiary（无填充容器消费者，container 三档不无条件全指 accentSoft，未来引入组件时连同填充、内容、状态色与截图一起裁定）；surfaceVariant（Slider 非活动轨已显式，开关、胶囊自绘，现无有效消费者）；outline/outlineVariant（OutlinedTextField 未聚焦边框是未迁移消费者，指 outlineStrong 亮 #F0F0F0、暗 #2A241E 会明显改变边框观感，接入前确认不改变观感不成立，归换色片；outlineSubtle 半透明与不透明 M3 角色不等价，接入时核实际组件）；inverseSurface/inverseOnSurface/inversePrimary（无 Snackbar，不简单指 textPrimary 预接线）；scrim（基线默认纯黑、抽屉组件施加 32% 与 drawerScrim 等值，本片不统一改写四处抽屉遮罩）；surfaceContainerLowest/Highest、surfaceBright/Dim（现无消费者）。
- 为什么改：#606 修正色卡六片串行片2，换色前先把框架组件默认色风险逐角色审计收口；codex 方案评审裁决 primary 不切、container 与 inverse 不预映射、danger 容器新增专用字段对等值承接基线、surfaceTint 偏差登记。页面直引 colorScheme 仍被 SCAN-COLOR-01 全禁，映射只服务框架组件，token-audit 口径不变，AGENT-RULES 不动。
- 影响页面：全部页面框架组件映射来源等值替换，数值逐角色相等、零视觉差异；截图基准不重录，CI Screenshot tests 零阈值逐张把关，弹层相关基准含 add-drawer、param-sheet、wardrobe-filter-drawer、update-dialog、components 亮暗双份。数据结构、备份格式、外观偏好存储键不动。真机弹层、菜单、开关亮暗抽查归 #467。
- 谁确认：用户 2026-12-26 确认色卡按修正令牌推进并定版队列片2；codex 方案评审加绑最终 head 终审。
- 关联 PR：本 PR（Closes #610、Refs #606，不关闭母项原因：六片串行未完）。合入不发版。

## 2026-12-26 令牌606片1：语义字段新增与旧名分类迁移（Issue #609）

- 改了什么：新增 14 个颜色语义字段（accent/accentStrong/accentSoft/onAccent/surfaceRaised/surfaceMuted/selectedWash/aiStrip/selectedBorder/shadowAccent/primaryGradientStart/primaryGradientEnd/addGradientStart/addGradientEnd，颜色语义 36 档增为 50 档），全部等值承接旧用途（accent/accentStrong/shadowAccent 等值驼色、accentSoft/selectedBorder/aiStrip 等值蜜桃粉、onAccent 等值 onPrimaryButton 现值亮白暗 #100E0C、surfaceRaised/selectedWash 等值 surface、surfaceMuted 等值 iconBackground、渐变起止同值等值 primaryButton 与 bottomBarAdd），不换任何色值、渐变不启用渲染、aiStrip 与渐变四字段为预备零消费者登记。旧名按用途分类迁移：驼色文字/光标/小图标 69 处迁 accentStrong、大填充/开关轨/进度/驼色描边 12 处迁 accent、阴影 spot/ambient 8 处迁 shadowAccent；粉色浅底 alpha 胶囊 4 处迁 accentSoft、粉色选中/封面描边 6 处迁 selectedBorder，粉色实心/tint/文字/开关 46 处等值承接不了保留 accentPink 登记留片3/片4；图标托底 5 处迁 surfaceMuted，弹层/浮条容器 2 处迁 surfaceRaised，选中选项行 1 处迁 selectedWash，accent 填充上前景 1 处迁 onAccent。accentCamel/accentPink/iconBackground 保留不删（片6 删），Theme M3 secondary/tertiary 映射不改（片2），底栏实心字段归片5、dangerSoft 无消费者不加。DESIGN-TOKENS 字段表同步，docs/DesignTokens.kt 镜像逐字一致，TokenTest 断言 14 字段亮暗等值来源。
- 为什么改：#606 修正色卡用户 2026-12-26 确认推进，旧版色值作废；换色前先把按长相命名的旧强调名按用途拆开并等值证明零差异，片3 亮换色与片4 暗换色才不会一处改值牵动多职。codex 方案评审裁决粉色实心保留、selectedBorder 取粉等值、预备字段零消费者登记。
- 影响页面：全部页面颜色引用来源等值替换，数值逐字段相等、零视觉差异；截图基准 195 张不重录，CI Screenshot tests 零阈值逐张把关。
- 谁确认：用户 2026-12-26 确认色卡按修正令牌推进并定版队列片1 先行；codex 方案评审加绑最终 head 终审。
- 关联 PR：本 PR（Closes #609、Refs #606，不关闭母项原因：六片串行未完）。合入不发版。

## 2026-12-26 语义层片4收尾：删零调用档、暗色判定与固定亮暗登记（Issue #578）

- 改了什么：删除零调用颜色档 tabSelectedCapsule（字段、亮暗取值、DESIGN-TOKENS 表行，颜色语义 37 档减为 36 档且零调用档清零）；bottomBarShadow 补 DESIGN-TOKENS 颜色表行（亮黑 5%、暗黑 6%）；4 处颜色等值判暗色改 LocalWenwenDarkTheme（FanMenu/MatchScreen 原比 surface、ShuffleScreen/StyleScreen 原比整组 colors），token-audit 新增等值判亮暗拦截加自测；固定亮暗直引余 20 处逐处分类登记进 SEMANTIC-TOKEN-GAPS 收尾表（相机预览固定暗 4、全屏结果固定暗 2、图示固定亮色板 6、粉底固定深色前景 3、图片上固定白前景 3、主按钮固定白字 2），tint 75 处裁决不新增 icon 语义登记结论；借名清零全量重数写入清单（描边借名 0、colorScheme 直引 0、原始颜色主题外 0、等值判暗 0）。AGENT-RULES/TOKEN-AUDIT 同步，镜像逐字一致；今日页指纹在截图零差异证明后刷新。
- 为什么改：#578 四片收尾，用户 2026-12-26 改判 1.0 前做完；零调用档与文档缺行是清单观察项，等值判暗在令牌改值时会静默失效，固定亮暗须逐处登记防误改。
- 影响页面：搭配 FanMenu/Match、洗牌卡面、风格总结卡暗色判定来源替换，主题提供值不变、零视觉差异；截图基准不重录，CI Screenshot tests 零阈值逐张把关（亮暗双份在集内）。
- 谁确认：用户 2026-12-26 改判 1.0 前四片串行合入不发版；codex 协调裁决加绑最终 head 终审。
- 关联 PR：本 PR（Closes #578、Refs #575，不关闭母项原因：母项待协调线核对三子项后手动关闭）。合入不发版。

## 2026-12-26 语义层片3：danger 错误色语义（Issue #578）

- 改了什么：新增颜色语义 danger，亮 #B3261E、暗 #F2B8B5，等值承接迁移前 MaterialTheme.colorScheme.error 实际渲染值（tona 探针实测当前 Compose BOM lightColorScheme/darkColorScheme 默认 error，非旧基线 #BA1A1A/#FFB4AB）；EditItemScreen 4 处、WardrobeLongPressPreview 2 处、WardrobeScreen 1 处删除类危险动作文字迁 colors.danger，三文件 MaterialTheme 导入随之删除；Theme 亮暗 colorScheme 映射 error=danger，弹层等 M3 组件错误色与令牌同源，errorContainer/onError 等角色不扩。对比度核查：对页面底/卡面亮 6.54/6.00、暗 11.28/10.13，均不低于 4.5:1，TokenTest 断言精确值与对比度，MaterialThemeScreenTest 断言 scheme.error 等于 danger。token-audit colorScheme 全禁（含 error），color_scheme_error 例外退役，自测同步；DESIGN-TOKENS/AGENT-RULES/TOKEN-AUDIT/SEMANTIC-TOKEN-GAPS 同步，镜像逐字一致；今日页指纹在截图零差异证明后刷新。
- 为什么改：令牌层无错误色语义、7 处借 M3 error（Theme 注释自认暂缓）；codex 协调裁决命名 danger 且先实测实际值再等值承接，不新定色、不需用户另行裁决色值；用户 2026-12-26 改判 1.0 前四片串行。
- 影响页面：编辑页删除菜单/确认弹窗、衣橱长按预览与单品删除文字颜色来源等值替换，零视觉差异；截图基准不重录，CI Screenshot tests 零阈值逐张把关。
- 谁确认：用户 2026-12-26 改判 1.0 前四片串行合入不发版；codex 协调裁决加绑最终 head 终审。
- 关联 PR：本 PR（Refs #578、Refs #575，不关闭原因：收尾片未做）。合入不发版。

## 2026-12-26 语义层片2：outline 描边语义与借名清零（Issue #578）

- 改了什么：新增颜色语义 outlineSubtle（亮 #111111 10%、暗 #F3EDE4 20%，等值承接 bottomBarBorder）、outlineStrong（亮 #F0F0F0、暗 #2A241E，等值承接 iconBackground 描边值）、switchTrackOff（等值承接开关关态轨原借值）；45 处描边借名调用等值迁移（.border/BorderStroke 内 iconBackground 35 处迁 outlineStrong、bottomBarBorder 10 处迁 outlineSubtle，含跨行与条件分支），HorizontalDivider 与详情页 1dp 分隔线迁 outlineSubtle，详情页开关关态轨迁 switchTrackOff；bottomBarBorder 只剩底栏自身 1 处组件专属语义，iconBackground 保留图标底/弱填充/渐变/图示不迁移。token-audit 新增描边借名拦截（括号配平枚举 .border/BorderStroke/Divider 参数借旧名判违规，WenwenBottomBar 自身精确白名单），自测覆盖；TokenTest 断言三新档与原借值逐字段相等且两 outline 档互不相等；DESIGN-TOKENS/AGENT-RULES/TOKEN-AUDIT/SEMANTIC-TOKEN-GAPS 同步，docs/DesignTokens.kt 镜像逐字一致；今日页指纹随令牌输入变化在截图零差异证明后刷新。
- 为什么改：通用描边无语义、借图标底与底栏边框两专用名 45 调用（整体排查重数，初版行级 36 漏计），两值不同不能并一档；codex 协调裁决 outlineSubtle/outlineStrong 命名与边界，用户 2026-12-26 改判 1.0 前四片串行。
- 影响页面：编辑/录入/选择/导入/设置/详情/试穿配置/衣橱/搭配/洗牌/风格等页描边颜色来源等值替换，数值逐字段相等、零视觉差异；截图基准不重录，CI Screenshot tests 零阈值逐张把关。
- 谁确认：用户 2026-12-26 改判 1.0 前四片串行合入不发版；codex 协调裁决加绑最终 head 终审。
- 关联 PR：本 PR（Refs #578、Refs #575，不关闭原因：danger/收尾两片未做）。合入不发版。

## 2026-12-26 语义层片1：SCAN-COLOR-01 审计接线与 overlayBase 基色（Issue #578）

- 改了什么：用户改判语义层 1.0 前四片串行（审计接线→border→danger→收尾，替代 1.0 后口径，语义层先于纯粉不变），与 codex 协调会话整体排查后本片落审计接线：token-audit.py 接线 SCAN-COLOR-01，ui/theme 外裸 Color(...) 构造、Compose 具名原始颜色、MaterialTheme.colorScheme 直引判违规（先抹注释与字符串；Color.Unspecified 哨兵 2 处与 android.graphics.Color 全大写平台常量 2 处计例外允许，colorScheme.error 7 处暂计例外待 danger 片迁移后全禁）；新增颜色语义 overlayBase（亮暗纯黑 #000000，alpha 由调用点动态给），FanMenu 聚光压暗与弧盘阴影 2 处 Color.Black.copy 等值迁移，零视觉差异；TokenTest 断言 overlayBase 亮暗纯黑不透明；自测覆盖禁项命中与允许项不误杀；AGENT-RULES/TOKEN-AUDIT/SEMANTIC-TOKEN-GAPS/DESIGN-TOKENS 同步，docs/DesignTokens.kt 镜像逐字一致。整体排查重数修正清单行级漏计：描边借名实际 45 调用、tint 共 75 处，写入 SEMANTIC-TOKEN-GAPS。
- 为什么改：#578 原标记 1.0 后落码，用户 2026-12-26 决定直接在 1.0 前做完并与 codex 商量整体排查后串行合入；原始颜色无机器拦截时 FanMenu 2 处 Color.Black 已绕过令牌层，接线防回潮，基色语义化不借 drawerScrim 名、不设永久豁免（codex 协调裁决）。
- 影响页面：搭配页 FanMenu 浮层压暗与弧盘阴影颜色来源等值替换，数值逐字段相等、零视觉差异；截图基准不重录，CI Screenshot tests 零阈值把关。审计口径影响全部页面新代码原始颜色回潮拦截。
- 谁确认：用户 2026-12-26 改判 1.0 前四片串行合入不发版；codex 协调会话整体排查裁决加绑最终 head 终审。
- 关联 PR：本 PR（Refs #578、Refs #575，不关闭原因：border/danger/收尾三片未做）。合入不发版。

## 2026-12-26 合并 E2E 冒烟与 Eval 任务卡：七条主流程旅程卡 T13-T19（Issue #593）

- 改了什么：新增旅程卡 T13-T19 与 Maestro flow 01-07 一一对应（录入批量、推荐洗牌、搭配 FanMenu、试穿诚实失败、心动收藏、穿了记录、备份恢复），T01-T12 预期零改动；演示问题并入显式断言，T13 含 #565 跳过构成与结果四类与逐件入口、T19 含 #566 双向误选精确指引，每条断言标明 Maestro 旅程或 Gradle 单测判卷来源。schema environment.kind 新增 e2e-maestro 枚举，校验器加旅程卡脱钩硬规则（恰好一条编号对应 flow 加至少一个单测类）；运行器新增 e2e 适配器与 --e2e-junit 引用逐 flow JUnit（无结果 NOT_RUN、缺文件 NOT_RUN、坏 XML 或零 testcase BLOCKED），聚合修为 FAIL 大于 BLOCKED 大于 NOT_RUN 大于 FLAKY 大于 PASS，受影响映射补 e2e 路径。种子包扩为 6 件 ready 加 1 件缺必填加 1 件待核对，flow01 断言跳过明示后衣橱仍 6 件，flow07 补双向误选文案断言；fixture 登记 fx-e2e-seed6-01，docs/evals/README 加旅程覆盖矩阵与 e2e/README 互链。
- 为什么改：用户批准合并 E2E 冒烟与 Eval 任务卡（原话「那你合并吧」），合并任务清单不是两套系统，每条主流程有卡有冒烟双保险，2026-12-24 演示两问题沉淀进卡防回归靠人记。改判卷与改卡同 PR 不构成自证：新增卡与登记机制，旧卡预期不弱化，schema 只加枚举，校验器只加拦截，聚合只加强，自测含正反例，Maestro 真跑以既有非必需 CI 原始 JUnit 交叉核验。
- 影响页面：无产品界面与代码变化；影响 Eval 影子报告口径与 E2E 冒烟断言（flow01/07 与种子包），影子定位不变，只报告不拦合入、不新增必需 CI、E2E 不升必需，升门禁须用户再批准。
- 谁确认：用户已确认合并并批准方案，codex 方案讨论（协调会话）加绑最终 head 终审。
- 关联 PR：本 PR（Closes #593、Refs #433、Refs #558、Refs #564，不关闭原因：Eval 影子期与 E2E 稳定性样本积累未完，升门禁待用户再批准）。合入不发版。

## 2026-12-26 语义层只读缺口清单与审计草案登记（Issue #578）

- 改了什么：新增 docs/SEMANTIC-TOKEN-GAPS.md 只读缺口清单（基线 origin/main 132a04b3 实测）：颜色语义 32 个、无原始色阶层属实（Color(0x) 64 处全在 DesignTokens.kt、主题外 0）；真缺口两项——无错误色语义，7 处借 MaterialTheme.colorScheme.error（3 文件，Theme.kt:54 自认暂缓）；通用描边借名 36 处（.border 行借 iconBackground 27 加 bottomBarBorder 9，后者主题外 14 处仅 1 处在底栏组件）。观察项：图标 tint 借文字/强调色 68 处无 icon 语义、tabSelectedCapsule 零调用遗留档、bottomBarShadow 缺 DESIGN-TOKENS.md 颜色表行、固定亮暗直引 24 行（含颜色等值判暗色 4 处，已有 LocalWenwenDarkTheme）、FanMenu 2 处 Color.Black.copy 未被审计拦截。SCAN-COLOR-01 在 AGENT-RULES.md 标注草案登记未接线（token-audit.py 现无 Color 扫描），禁项/允许项与 1.0 后四片计划（审计接线→border→danger→收尾）写入清单；INDEX.md 登记新文档。不改生产代码、不新增令牌、不接线审计。
- 为什么改：令牌治理母项 #575 子项3，用户 2026-12-25 裁决语义层先于纯粉、1.0 前只做只读清单与审计规则草案、1.0 后落码；#576/#577 合入后串行推进，用户 2026-12-26 批准落 docs PR。
- 影响页面：无页面与令牌数值变化，docs-only；影响 1.0 后四片落码范围与纯粉刷新排期（语义层先行、不混基准变更）。
- 谁确认：用户 2026-12-25 裁决顺序与 1.0 后落码，2026-12-26 批准本 docs PR；codex 绑最终 head 终审。
- 关联 PR：本 PR（Refs #578、Refs #575，不关闭原因：1.0 后四片落码未做，#578 保持 OPEN 标记 1.0 后落码）。合入不发版。

## 2026-12-25 字阶复合化 1b 迁移：固定字重 copy 收口与审计接线（Issue #577）

- 改了什么：页面 57 处固定字重 .copy(fontWeight)（A49 加 C8）全部迁移到 1a 复合档：body Medium 5 处→bodyMedium、body/titleSmall SemiBold 31 处→bodyStrong、caption/labelLarge SemiBold 18 处→captionStrong、bodyLine SemiBold 2 处→bodyLineStrong、captionDense SemiBold 1 处→captionDenseStrong；带 color 的 2 处输入框保留 copy(color)，链 scaledContent 的 6 处改复合档后链缩放（缩放只乘字号与已写行高）。B 类状态条件字重 9 处保留白名单。token-audit.py 按 SCAN-COPY-01 接线机器拦截固定字重与 fontSize/fontFamily copy、Typography letterSpacing，条件字重计 copy_conditional=9；AGENT-RULES 白名单收口为 B9、DESIGN-TOKENS 受影响 11 档调用点重数、TOKEN-AUDIT 同步。今日页输入指纹随页面改动刷新（Roborazzi 证明像素不变后只刷指纹）。
- 为什么改：令牌治理母项 #575 子项2 收口，用户 2026-12-25 批准 #576→#577→#578 串行；固定字重重复 copy 使字阶不可机器治理，复合档等值迁移零视觉差异，审计接线防回潮。
- 影响页面：23 个页面/组件文件文字样式引用，数值逐字段相等、零视觉差异；截图基准 194 张不重录，CI Screenshot tests 零阈值与 replay 把关，80/100/140% 内容字体基准在集内。
- 谁确认：用户 2026-12-25 批准串行推进、合入不发版；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #577、Refs #575）。合入不发版。

## 2026-12-25 字阶复合化 1a 定义：复合档与无调用档删除（Issue #577）

- 改了什么：Typography 新增 5 个复合档 bodyMedium（15 Medium）、bodyStrong（15 SemiBold）、captionStrong（13 SemiBold）、bodyLineStrong（15/20 SemiBold）、captionDenseStrong（13/16 SemiBold），字号/字体/行高与基底档原样相等、只收固定字重，不写 letterSpacing、无行高基底不补行高；删除 6 个无调用档 outfitCardTitle/captionNote/slotLabel/aiCompleteLabel/changeLikeText/outfitNameText，titleLarge 经 Theme headlineLarge 在用保留。现 54 档分布 24/15/13 为 3/19/32，39 档带行高、15 档无行高。TokenTest 分布断言同步并新增复合档与基底 copy 逐字段相等、letterSpacing 全档未指定断言；DESIGN-TOKENS 映射表与 AGENT-RULES 扫描口径同步，docs/DesignTokens.kt 镜像逐字一致。本 PR 只定义不迁移页面，66 处 .copy 白名单不变，1b 迁移 A49 加 C8、B9 状态条件保留白名单。
- 为什么改：令牌治理母项 #575 子项2，用户 2026-12-25 裁决字阶复合化排覆盖率队列与 #576 之后串行；页面固定字重 copy 实测 57 处（A49 加 C8）重复同一组复合值，收进令牌后页面只引用复合档，审计可机器拦截固定字重 copy 回潮（接线在 1b）。
- 影响页面：无页面调用变化、零视觉差异；影响后续 1b 迁移目标档与 TokenTest 分布断言。截图基准不重录，CI Screenshot tests 零阈值把关。
- 谁确认：用户 2026-12-25 批准 #576→#577→#578 串行、合入不发版；codex 绑最终 head 终审。
- 关联 PR：本 PR（Refs #577、Refs #575，不关闭原因：1b 迁移未做）。合入不发版。

## 2026-12-25 令牌规则预备：机器可读索引与字阶映射补全（Issue #576）

- 改了什么：新增 docs/AGENT-RULES.md，只写扫描格式（SCAN-TYPE-01/COPY-01/BARE-01/COLOR-01）、.copy(fontWeight) 分类白名单与审计例外编号（EXC-01 至 EXC-07），不复制 AGENTS.md 正文、不保存令牌数值；AGENTS.md 只加一行引用。DESIGN-TOKENS.md 字阶表由 37 行补全为 55 档全覆盖并加适用页面调用点列，数值与 DesignTokens.kt 逐项核对不变。TOKEN-AUDIT.md 例外计数按基线 af7aba05 实测更新（发丝 48、零值 9、图示 alpha 8、公式 4、delay 10、aspectRatio 6），scripts/test-token-audit.py 断言基线同步 50/10 改 48/9（main 上已漂移失败，codex 评审抓出）。计数口径更正：母项 #575 的 .copy(font*) 34 处是单行正则漏计，括号配平跨行实测 66 处（A 重复固定字重 49、B 状态条件 9、C 逐处量测 8），全部只覆盖 fontWeight。
- 为什么改：用户 2026-12-25 裁决需要机器可读规则文件供审计脚本读取（令牌治理母项 #575 子项1，覆盖率队列收口后队首）；原字阶表缺后加 18 档、白名单无逐处分类，#577 字阶复合化无迁移清单可依。
- 影响页面：无页面与令牌数值变化，docs-only；影响后续 #577 迁移分类与 #578 审计接线口径。
- 谁确认：用户 2026-12-25 裁决需要机器可读规则文件并批准 #576→#577→#578 串行推进；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #576、Refs #575）。合入不发版。

## 2026-12-25 E2E 非必需进 PR CI（Issue #564 B4）

- 改了什么：.github/workflows/e2e-nightly.yml 增加 pull_request 触发（只认 app/src/main、e2e、构建文件与本 workflow 路径），Maestro 七条冒烟以非必需检查出现在 PR 上，失败可见但不拦合入，不进分支保护必需名单（仍为 Detect changes、Lint、Test、Screenshot tests、Build 五项）；夜间 schedule 与手动触发保留作稳定性样本，PR 旧 run 取消、夜间与手动 run 不取消。workflow 补与 CI 同 key 的 Gradle 缓存（首跑 run 51770246346 attempt 1 无缓存冷下载撞 Maven 429、插件解析失败 34 秒）、KVM 启用步、模拟器关动画与无头参数、JUnit 逐条汇总进 step summary，报告 artifact 名带 run id 与 attempt 防重跑撞名。
- 为什么改：整改方案 B4（用户 2026-12-25 批准全部推进）先非必需进 CI 积累稳定性数据；连续 20-30 次失败率 <1-2% 且用户再批准后才议升必需，本 PR 不升必需、不替代 JVM 全量单测。
- 影响页面：无界面影响；只改 E2E workflow 与文档。
- 谁确认：用户 2026-12-25 批准全部推进（母项 #558）；升必需须用户再批准。
- 关联 PR：本 PR（Refs #564、Refs #558，不关闭原因：稳定性样本未满 20-30 次、升必需待用户批准）。合入不发版攒批。

## 2026-12-25 E2E 冒烟夜间 workflow 例外（Issue #562）

- 改了什么：新增 .github/workflows/e2e-nightly.yml，夜间 schedule 加手动触发在模拟器跑 Maestro 七条冒烟并上传 JUnit 报告，非必需检查、不进分支保护名单；job 超时 30 分钟（构建加模拟器加七条流程，ins 实测流程合计 179 秒），actions 全部钉完整 SHA。ci-spec 原「夜间只跑依赖和额度巡检、CI 不跑模拟器仪器测试、夜间 10 分钟」对本 workflow 开例外，其余夜间任务口径不变。
- 为什么改：覆盖率整改方案 B2B/B4（用户 2026-12-25 批准全部推进）要求 E2E 先夜间跑攒稳定性，稳定后非必需进 CI，升必需再批准。
- 影响页面：无界面影响；新增 e2e/ 冒烟与夜间 workflow。
- 谁确认：用户 2026-12-25 批准全部推进（母项 #558）。
- 关联 PR：本 PR（Closes #562、Refs #558）。合入不发版攒批。

## 2026-12-25 备份包误入标签包入口识别指引与恢复入口提显眼（Issue #566）

- 改了什么：新增统一包嗅探 PackageSniffer，在两个入口的条目上限与形态校验之前只看条目名与 manifest 字段认包（备份包 backupFormatVersion 或 data/items.json；标签包 format wenwen-muse-import 或 labels.json 加 signature.json；只看内容不看扩展名，两侧都命中的混合包与损坏包不定性交原校验）。备份包（约 330 条目超 304 上限）误入 Muse 标签包入口不再先报「文件太多」，明示「这是备份包」并指引设置到备份与恢复到从备份恢复；标签包误入备份恢复入口明示「这是 Muse 标签包」并指引底部中间加号。304 条目上限口径不变。备份与存储页「从备份恢复」行没预览时点按直达选文件，不再先展开再找按钮，行说明改「点选备份文件，默认合并，可选覆盖」；已有预览或可撤销时点行只展开收起。docs/MUSE-IMPORT-SPEC.md 同步选错入口口径。
- 为什么改：演示发现备份包选进标签包入口先报文件太多，两入口不识别对方包，备份恢复藏在二级页展开层里。
- 影响页面：26 备份与存储页恢复行；标签包导入拒绝文案与备份恢复拒绝文案。备份页 361x800 亮暗证据图进 docs/pr-evidence。
- 谁确认：用户 2026-12-25 批准全部推进（母项 #558）。
- 关联 PR：本 PR（Closes #566、Refs #558）。合入不发版攒批。

## 2026-12-25 批量导入确认跳过件明示与逐件核对入口（Issue #565）

- 改了什么：待确认总览批量确认主按钮文案改「确认可直接入库的 N 件」，只承诺过 ready gate（必填齐加中置信必填已核对）的件；跳过构成（缺必填、待核对各几件）下方加「先核对这 N 件」次按钮，直达第一件跳过件逐件表单，筛选回全部按队列顺序逐件走。批量确认完成后结果常驻明示四类件数（已入库、跳过缺必填、跳过待核对、失败，零也写明），不再只闪一条顶部浮层；跳过与失败件合计给「先核对这 N 件」入口。ready gate 不放宽，详情确认仍只看必填齐。
- 为什么改：演示发现批量确认只入库 ready 件、跳过件留队列但提示不醒目，看似重复确认；详情逐件确认正常。
- 影响页面：17 待确认总览底部行动区与批量确认结果区；待确认总览亮暗截图基准随按钮与入口更新。
- 谁确认：用户 2026-12-25 批准全部推进（母项 #558）。
- 关联 PR：本 PR（Closes #565、Refs #558）。合入不发版攒批。

## 2026-12-25 测试覆盖率基线冻结与 CI 全量单测（Issue #559 #560）

- 改了什么：新增 docs/COVERAGE-BASELINE.md 冻结基线（门禁口径行 89.5% 8369/9354、分支 71.9% 3385/4710；全量行 78.2% 30319/38777、分支 62.7% 13918/22189；JVM 单测 1480），登记七条主流程（录入、推荐、搭配、试穿、心动收藏、穿了记录、备份恢复）单测基线与 E2E 冒烟 7 条规划，冻结 Kover 排除清单。CI Test job 改跑全量 JVM 单测，只经 -PexcludeScreenshotTests 显式排除 ScreenshotTest 与 AsyncPhotoScreenshotTest 两个截图类，不再维护命名约定加点名子集名单；覆盖率 XML 与 HTML 报告成功失败都上传。修名单外 4 个带病失败：搜索胶囊 spring 构造收回 WenwenMotion.searchCollapseSpec（数值不变）、Muse 导入夹具逐字段给置信度、截图 TryOn helper 的 isDemo 改无默认值显式声明、筛选抽屉排序胶囊先滚动进可视区再点。
- 为什么改：全量量测发现 CI 子集名单外 4 个测试在 main 失败无人发现，绿不代表跑过；覆盖率报告只在失败时上传，退化要等打红门禁才可见。用户批准整改全部推进，B0 加 B1 为队首。
- 影响页面：不改界面数值与视觉；衣橱搜索胶囊动效数值曲线不变。影响 CI Test job、覆盖率门禁口径文档与后续整改批次验收。
- 谁确认：用户 2026-12-25 批准全部推进，并强调每条主流程单测加 E2E 逐条核对。
- 关联 PR：本 PR（Closes #559、Closes #560、Refs #558）。合入不发版攒批。

## 2026-12-24 底栏阴影调淡（Issue #551）

- 改了什么：亮色 bottomBarShadow 黑 8%（0x14）调淡到黑 5%（0x0D）；暗色黑 6%（0x0F）同步评估保留不变，暖黑底上黑影绝对亮度差本就小，再淡会失悬浮落地感，胶囊 1dp 描边保边界。下移 3dp、模糊 6dp、毛玻璃与描边不变。令牌镜像 docs/DesignTokens.kt 同步，截图基准亮暗逐张核对只更新带底栏页面。
- 为什么改：用户反馈亮色底栏阴影仍偏重，要求调到 4-5%，暗色同步评估。
- 影响页面：四个根页底栏（今日、衣橱、搭配、设置）及带底栏截图基准。
- 谁确认：用户 2026-12-24 派串行小项并给亮色 4-5% 区间；codex 方案讨论（暗色保留 6%）加绑最终 head 终审。
- 关联 PR：本 PR（Closes #551、Refs #467）。合入不发版攒批。

## 2026-12-24 锁定/解锁入口统一（Issue #550）

- 改了什么：#540 扇形解锁后体验仍不够，审计 L1-L5、L7 全路径对齐今日长按一步切换。搭配：锁角标点按一步解锁（48dp 热区包 34dp 视觉圆，位置不变）、亲手留空又锁定的空位同样给可点角标、标签行锁图标删除去三重标记（只留角标加描边）、扇形与角标共用统一锁命令 toggleMatchLockNotice、注释长按 500ms 改 420ms 与令牌 fanLongPressMs 一致、令牌 lockButtonSize 改名 lockBadgeSize。今日：锁角标点按一步解锁（44dp 热区包 16dp 视觉）、落库/动画忙时长按走顶部浮层明说不静默、单品条补读屏自定义动作锁定/解锁。选择器：标题行下独立锁态行可直接锁定/解锁（宿主 MatchController 唯一权威，保存中拒绝，部位未选明说选好后才能锁定），亲手换件/留空后仍锁定到达搭配页顶部浮层明示。详情「用它搭一套」与衣橱「围绕它搭配」隐式锁定到达搭配页顶部浮层明示已锁定与解锁方法。全部锁反馈走 #548 顶部浮层通道。截图基准 selector-real 亮暗（锁态行进基准）与 match-content 亮暗（标签行图标删除）重录。
- 为什么改：用户反馈 #540 后解锁仍要长按出扇形滑选（深度 2），角标像按钮点不了，选择器/详情无解锁入口，今日忙时静默、角标 16dp 只显示。锁定可见、解锁一步可达与今日对齐。
- 影响页面：今日/洗牌、搭配、选择器、单品详情与衣橱到达提示。锁态跨页打通（审计 L6）需用户裁决，登记 #552 不在本项改；长按时长今日 520/扇形 420 已定版不改。
- 谁确认：用户 2026-12-24 反馈体验不够并派串行小项；codex 双会话方案讨论加绑最终 head 终审。
- 关联 PR：本 PR（Closes #550、Refs #467 #552）。合入不发版攒批。

## 2026-12-24 搜索胶囊交接闪帧修复（Issue #549）

- 改了什么：修 #545 终审 P2 收起/展开闪一下。提示文字 alpha 斜坡由进度前 35% 线性放宽到前 55% 平滑步进，不再被弹簧一帧跨过突然出现/消失；飞行图标 tint 与灰底尾段同区间（0.65..1）连续插值，落点不再一帧由灰变黑；筛选钮取消标题行与搜索行两处交叉淡化双影，飞行中由飞行层单图标（无语义、不可点、角标随整钮）从搜索行右格插值到标题行右格，静态两处只在端点画；有搜索词时外壳画清空钮视觉副本（进度前 25% 淡出、文字预留清空钮位），展开交接真输入框清空钮不突然冒出；外壳坐标一帧未 attach 时用最近有效两端矩形兜底，不留空帧。真输入框与外壳仍读同一进度 State 互斥组合、几何在展开端收敛，静态展开/收起视觉不变。合入不发版。
- 为什么改：#545 修复后 GIF 与 ins 模拟器逐帧定位：收起帧14真输入框完整、帧15外壳中段提示消失且双筛选图标同现、帧17图标变黑；展开帧71外壳无提示双筛选、帧72提示突然出现。根因是提示斜坡太窄、tint 离散切换、筛选双处交叉淡化。
- 影响页面：02 衣橱页搜索胶囊与标题行动作格。
- 谁确认：用户确认开工；codex 方案讨论（提示 55% 平滑步进、tint 尾段插值、筛选单图标飞行）加绑最终 head 终审。
- 关联 PR：本 PR（Closes #549、Refs #544 #545 #467）。
## 2026-12-24 顶部浮层通知统一（Issue #547）

- 改了什么：瞬时通知统一顶部 Overlay 浮层（A 方案，示意图嵌 Issue #547）：单通道队列错误优先、普通排队上限一条、错误抢占普通、同文案重复触发只脉冲重置时序不重播入场、退场倒放入场、锚点状态栏加标题行下 12dp、错误 4 秒普通 2.4 秒带动作 5 秒、liveRegion 分级、z 序表登记 AGENTS。并入搭配 notice、录入错误、心动撤销条（带撤销动作）与失败句、详情纯提示、今日 44dp 预留槽删除与天气失败句、Flow 瞬时句、选择器提交错误、试穿就绪横幅（带查看动作）、设置瞬时句。持续状态保留内联。令牌 TopNotice 与 Motion.topNotice* 登记，删 Shuffle.notice* 预留槽令牌、ItemDetail.statusBottomOffset 双偏移与 flowStatusTextMinHeight 预留槽。截图基准通知显示态主元素位置与无通知态一致。
- 为什么改：用户 2026-12-24 确认 A 方案并定规则通知不挤压布局主元素；盘点发现五种反馈形态并存、内联 notice 推挤主按钮、今日常驻预留 44dp。
- 影响页面：今日、搭配、心动搭配、单品详情、录入、连拍/待确认/编辑/定版、选择器、试穿就绪提示、设置二级页。
- 谁确认：用户 2026-12-24 确认 A 方案；codex 细化方案讨论加绑最终 head 终审。
- 关联 PR：本 PR（Closes #547、Refs #467）。合入不发版。

## 2026-12-24 搜索胶囊飞行修复（Issue #544）

- 改了什么：修 #537 真机四问题。坐标统一：展开矩形与标题行动作格实测后减根内容原点入库，飞行壳 offset 与实测同坐标系，状态栏 inset 不再算两次，落点不再恒低 24.2dp。展开校正：新增待展开标记，朝顶快甩（含收起态）记方向，惯性回顶展开，位置校正不再把半程快甩展开打回收起；手动擦洗/吸附收起清标记保留手动收起，惯性未到顶滚动停止清标记不欠展开。松手必吸附：滚动停止即按过半吸附，与甩动吸附幂等，半拖停住松手自己收齐。帧成本：显示进度改 Animatable 常驻单弹簧（刚度 500 临界阻尼，目标高频变化重定向保速度，不再每目标重启 LaunchedEffect），页面主体不再逐帧读进度，标题动作槽宽、搜索行高、网格顶部间距在 layout 阶段读 State，网格 contentPadding 改静态，进度只驱动飞行壳等浮层小子树；飞行矩形冻结，飞行中与等值不写状态。静态展开/收起视觉不变。
- 为什么改：用户真机实测严重问题，录制量测四根因（GIF 证据嵌 Issue #544）：落点低 24.2dp、快甩回顶不展开、半拖松手停中间、飞行逐帧整页重组帧耗时中位 26-69ms。
- 影响页面：02 衣橱页搜索胶囊与标题行动作格。
- 谁确认：用户确认修复；codex 细化方案讨论加绑最终 head 终审。
- 关联 PR：本 PR（Closes #544、Refs #255 #537 #467）。

## 2026-12-24 搭配扇形解锁（Issue #539）

- 改了什么：搭配页扇形锁定项已锁定时改「解锁」文案加开锁图标，点选真正解锁并提示；未锁定时保持「锁定」加闭锁图标。无障碍自定义动作与高亮播报文案同步。
- 为什么改：用户真机实测扇形只能锁定无法解锁，主线核代码确认已锁定分支只提示不解锁。
- 影响页面：搭配页扇形菜单。
- 谁确认：用户实测反馈并确认修复，定稿无图。
- 关联 PR：本 PR（Closes #539、Refs #467）。

## 2026-12-24 今日洗牌 C1+C3 长按锁定加玻璃浮岛（Issue #536）

- 改了什么：今日根页与二级洗牌页底部三圆钮（跳过 42/喜欢 48/锁定 42）加 36dp 灰试穿胶囊与左右滑小字，换玻璃浮岛三按钮：跳过/喜欢 52dp 玻璃圆钮（近不透明 0.92 加描边，不上 Backdrop 模糊）、中间试穿 170x64dp 主色胶囊一个主按钮，岛高 80 圆角 40。锁定改单品条长按一步完成：点击选中（主色描边 2dp 加名称加粗）、长按 520ms 切换锁定/解锁、200ms 起环形进度、提前松手取消、横移超 8dp 取消转卡片横滑（竖移超 8dp 转页面竖滑）、震动锁定重解锁轻、锁角标常驻只显示不可点与选中描边分工可共存、洗牌锁定件静止保槽位只换未锁定部位。微动效只 transform：圆钮按压缩 0.96、胶囊按压缩 0.98、弹簧回弹（阻尼 0.7 刚度 400）、爱心跳 220ms 峰值 1.25，reduce-motion 直切不播。删左右滑小字不补提示；状态反馈（喜欢落库、锁定结果、失败）挪浮岛上方短暂浮层，普通停留 2400ms、错误 4000ms 不丢。删锁定圆钮与抽屉入口，抽屉无引用后整删 LockDrawerScreen、WenwenRoute.LockDrawer 路由、FlowSelectorModels 锁定模型与 ShuffleController 整组应用锁定接口，二级洗牌页同浮岛并接试穿带当前套。令牌登记 DESIGN-TOKENS 加 DesignTokens.kt 加 docs 镜像同步，字号只用 24/15/13。截图基准今日/洗牌分组亮暗重录，删 lock-real 亮暗 2 张、新增今日选中锁定态与状态浮层态亮暗 4 张，四件套 190 改 192（今日 18、搭配 36）。合入不发版，与扇形 #535、搜索 #537 一起发 test 版由主线另派；真机验证点进集中清单 #467。
- 为什么改：用户 2026-12-24 定版 C1+C3（单品条长按锁定加玻璃浮岛三按钮加微动效），锁定原走 3 步抽屉太绕，底部三圆加灰胶囊加小字同行权重不清。
- 影响页面：01 今日页、05 洗牌页；19 锁定抽屉退役删除。
- 谁确认：用户 2026-12-24 定版 C1+C3 并确认直接正式开工；codex 方案讨论加绑最终 head 终审。
- 关联 PR：本 PR（Closes #536、Refs #521 #534 #255 #467）。

## 2026-12-24 搜索胶囊 fluxdo 完整版（Issue #255）

- 改了什么：衣橱搜索从 180ms 布尔收起（累计下滑满 48dp 原地淡出缩高、双圆钮过半淡入）重做为 fluxdo 完整版。位置驱动：瀑布流头 48dp 内 onPreScroll 跟手擦洗，进度以网格真实位置为真相，深处上滑不冒出、回顶才展开，累计增量不再作真相；消费量与头部收缩等额对冲防网格跳；胶囊矩形插值一镜到底飞入标题行图标格（展开整行与落位格 onGloballyPositioned 根坐标同坐标系实测，不写死偏移），提示先淡、灰底后隐，图标 20 长到 24；显示进度经临界阻尼弹簧跟随（刚度 500，复用 #534 移植 CriticalSpring），松手吸附按速度与过半定落点并继承松手速度；胶囊高 33 改 40 全胶囊圆角 20（#534 预登记令牌本 PR 消费），灰底登记 alpha 0.5。真输入框规则保留：聚焦不收、有词可收（#361）、飞行途中只放壳（图标加淡出提示/原词）无活输入框、落稳聚焦弹键盘、点图标深处原地展开恢复原词；筛选已选胶囊行常驻不联动，筛选图标随进度进标题行；不做跨页 Hero；reduce-motion 直切。旧 searchCapsuleMs/searchCapsuleSpec 与 headerSearchIconSize 令牌退役删除，DESIGN-TOKENS 与 docs/DesignTokens.kt 镜像同步；WardrobeScreen.kt、WardrobeModels.kt 文件头补 GPL 与 fluxdo 来源声明，THIRD-PARTY-NOTICES 已登记搜索参考范围。截图基准 wardrobe-content 与 wardrobe-content-collapsed 亮暗重录。合入不发版，与扇形 #534、今日 #536 一起发 test 版；真机验证点追加集中清单 #467。
- 为什么改：用户 2026-12-24 确认扇形与搜索 fluxdo 对齐细化方案开工，搜索有词可收保留现状；原布尔收起无跟手、无飞行，手感与 fluxdo 差距明显。
- 影响页面：02 衣橱页搜索胶囊与标题行动作格。
- 谁确认：用户 2026-12-24 确认细化方案与裁决（弹簧移植、死区 18、搜索有词可收）；codex 细化方案讨论加绑最终 head 终审。
- 关联 PR：本 PR（Closes #255、Refs #534 #467）。

## 2026-12-24 扇形菜单 fluxdo 对齐（Issue #534）

- 改了什么：搭配页长按扇形菜单按 fluxdo 对齐细化方案重做。长按 500 改 420ms，等待期旁观不消费加环形进度，超 slop/抬手放行横竖滑；锚点从卡中心改贴当前卡上沿/下沿根坐标不挪锚点，贴边靠窗口旋转/收窄求解防出屏（移植 fluxdo solveRadialFanWindow）；半径 96 改 92、钮 56 改 48、死区 36 改 18（参数化，真机 A/B 可调），端项均匀排布到水平线，扇区判定改极轴偏角加按压卡死区加背面死区；展开 220ms easeOutCubic（半径 0.55 倍长大、缩放 0.4 到 1、聚光压暗三档、弧形底盘），收回 180ms；高亮改临界阻尼双弹簧胶囊（领先 0.13s、尾随 0.30s，弹簧积分按用户裁决直接移植 fluxdo _CriticalSpring，不用 Compose 弹簧近似）加图标放大 6%，标签从钮内改外置药丸 0.22s 弹簧跟随；五态状态机 Idle 到 Opening 到 Open 到 Closing 到 Executing，展开中抬手取消、收回中禁止执行、执行震动、死区松手不震、新按压覆盖旧收回动画；reduce-motion 直切；Canvas/graphicsLayer 隔离重组。令牌登记见 DESIGN-TOKENS.md 扇形档，搜索胶囊令牌（胶囊高 40 圆角 20、图标 20 到 24、头部 48、弹簧刚度 500）同 PR 预登记供 #255 消费。新增 THIRD-PARTY-NOTICES 登记 fluxdo 来源与移植范围，FanMenu.kt 文件头保留 GPL 版权/许可声明。截图基准 match-fan 亮暗重录。合入不发版，与搜索胶囊 #255 一起发 test 版；真机验证点追加集中清单 #467。
- 为什么改：用户 2026-12-24 确认扇形与搜索 fluxdo 对齐细化方案开工，并裁决弹簧直接移植 fluxdo 临界阻尼积分算法、死区 18 参数化；原扇形触发慢、无展开动画、高亮只变色、标签在钮内被手指挡。
- 影响页面：03 搭配页扇形菜单；搜索令牌预登记不改衣橱页现行视觉，#255 消费。
- 谁确认：用户 2026-12-24 确认细化方案与三项裁决（弹簧移植、死区 18、搜索有词可收保留现状）；codex 细化方案讨论加绑最终 head 终审。
- 关联 PR：本 PR（Closes #534、Refs #533 #255 #467）。

## 2026-12-24 项目改 GPL-3.0 开源（Issue #532）

- 改了什么：LICENSE 由专有声明（All rights reserved）换为 GNU 通用公共许可证第 3 版全文，README 许可段同步为 GPL-3.0 口径。全仓专有声明只命中 LICENSE 与 README 两处，源码无文件头版权声明；应用内关于页有第三方开源许可文案，同 PR 补上本项目 GPL-3.0 说明并修正过期版本号（Compose 2024.09 改 2026.12.00、Room 2.6.1 改 2.8.5，与 app/build.gradle.kts 一致）。运行时依赖 AndroidX、Compose、Room、Kotlin coroutines 为 Apache-2.0，与 GPL-3.0 兼容；JUnit EPL-1.0、Robolectric MIT、Roborazzi Apache-2.0 为测试依赖，不进 APK。合入不发版，关于页文案随下一版带上。
- 为什么改：用户 2026-12-24 决定项目改开源并选定 GPL-3.0（与 fluxdo 一致），推翻 2026-12-22 保持专有、不申请 Codex for Open Source 的决定；搭配页横滑加扇形菜单后续更向 fluxdo 对齐，GPL-3.0 下借鉴其交互实现没有许可障碍。
- 影响页面：设置关于页开源许可文案；仓库许可证与 README。衍生作品分发须同协议开源。
- 谁确认：用户 2026-12-24 选定 GPL-3.0；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #532）。

## 2026-12-24 字号三档收敛（Issue #524）

- 改了什么：全仓字号压三档 24/15/13sp（标题/正文与按钮/说明与标签），替代逐页取值与最小字号无限制。55 个 Typography 语义档按最近档选档（旧值小于 14 归 13、14 至 19.5 归 15、大于 19.5 归 24，边界并列归中档），分布 13 档 34 个、15 档 18 个、24 档 3 个；38 档改值逐处登记在 PR 迁移表，17 档原值已在标准档不动。行高随字号按原比例缩放四舍五入，字号未变档行高不动。次级与区块标题归 15 档，层级靠字重、衬线、颜色、行高与间距区分。语义名保留同值分名，changeLikeText13p5 改名 outfitNameText、lockRowText10p5 改名 lockRowSubText 并改调用点。token-audit 新增第四档拦截，TokenTest 反射枚举 55 档断言分布；test-token-audit hairline 计数按 main 现值 50 修正（main 既有漂移）。docs/DesignTokens.kt 镜像与源同步（main 镜像已滞后 45 行差异一并对齐）。截图基准全量重录逐张区分预期变化，四件套总数 190 不变。空间不足改容器布局，不回退小字号。合入后发 test.39（用户批准今晚全实现明早验收、合完发 test），真机验证点追加集中清单 #467。
- 为什么改：用户 2026-12-23 真机反馈字号层级乱、一屏五六种字号，确认交互收口专题字号三档（父项 #519 5/5）；第三波令牌收敛为原值令牌化，档位未减。
- 影响页面：全部页面文字层级；小字 9 至 12.5 升 13，17 至 19 降 15，26/28 降 24。
- 谁确认：用户 2026-12-23 确认三档口径、2026-12-24 批准今晚全实现明早验收合完发 test；codex 方案讨论（AxonHub，中点切分、行高比例初稿、55 档登记、140% 验收）加绑最终 head 终审。
- 关联 PR：本 PR（Closes #524、Refs #519）。

## 2026-12-24 心动搭配改名加瀑布流（Issue #523）

- 改了什么：搭配收藏改名心动搭配，二级标题降档（headerSecondaryTitle 17sp）与返回箭头对齐，副题收藏/喜欢套数不变；分段改名收藏的/喜欢的并吸顶（标题与分段在网格外固定，卡片在下方滚动）；单列大卡改双列错落瀑布流（LazyVerticalStaggeredGrid），封面宽高比三档 0.72/0.84/0.96 按搭配 id 哈希确定性定高不随照片加载跳高，卡上只留封面、短标题、日期与粉爱心，删单品名堆叠、单品小图条、已收藏/已喜欢状态字与整行移除按钮，移除降权重为卡上爱心（44dp 热区，撤销条兜底）；点卡进详情浮层（大图加单品横条加试穿/移除），长按大图预览（大图加试穿主按钮加移除次按钮），试穿只从详情/预览进不再点卡直跳；封面回退试穿图优先、无则外套图、再无才首件有图单品，收藏与喜欢同口径。新增 MyOutfits 封面宽高比与详情几何令牌，删旧封面宽高令牌。心动搭配截图基准（收藏/喜欢/真实/空态亮暗）重录，四件套总数不变。合入不发版，真机验证点追加集中清单 #467。字号三档收敛在 #524，本子项不改令牌档位。
- 为什么改：用户 2026-12-23 裁决收藏卡大图小图重复、文字堆叠截断、移除按钮权重过高、二级标题过大，确认心动搭配定稿图（父项 #519 交互收口 4/5）。
- 影响页面：心动搭配页（原搭配收藏）、详情/长按预览浮层、封面映射。
- 谁确认：用户 2026-12-23 确认定稿图；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #523、Refs #519）。

## 2026-12-24 衣橱双列瀑布流（Issue #522）

- 改了什么：衣橱三列等高网格改双列错落瀑布流（LazyVerticalStaggeredGrid），卡片图高按品类与衣长定高（连衣裙 0.68、外套 0.72、下装 0.78、上衣 0.88、包 0.95、配饰 1.00、鞋 1.05，长款减 0.08、短款加 0.10，钳制 0.60 至 1.15），只由品类衣长决定不随照片加载跳高；卡片只留图加短名左对齐，品类季节颜色详情行退役到长按预览摘要；搜索胶囊与筛选行常驻网格外口径不变（收缩动效 #255 不在本子项）；点卡片进详情共享转场 #390 不变；长按预览主按钮改围绕它搭配，宿主 selectAndLock 预锁定本件并 aroundSlot 只补空位（已选不换、亲手留空不回填），保存中未生效留衣橱明说；查看详情、编辑、删除收进预览更多。骨架屏同错落口径。衣橱截图基准按 衣橱 分组重录，四件套总数 190 不变。另登记流程整改：用户确认效果图建 Issue 时直接嵌正文（raw 链接实测可达），执行线只读 Issue 不取本地图、不再弹取图审批，规则写进 AGENTS.md 随本 PR 带上。
- 为什么改：用户 2026-12-23 裁决衣橱改瀑布流，现三列网格效果不好（父项 #519 交互收口 3/5）；卡片信息减法只留图加短名。
- 影响页面：02 衣橱页、长按预览、搭配页锚点入场；合入不发版，真机验证点追加集中清单 #467。字号三档收敛在 #524，本子项不改令牌档位。
- 谁确认：用户 2026-12-23 裁决衣橱瀑布流、2026-12-24 批准克隆执行今晚全实现；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #522、Refs #519）。

## 2026-12-24 今日只洗牌（Issue #521）

- 改了什么：今日根页内容换现有洗牌页原样（四宫格拼图 hero、卡内单品条、跳过/喜欢/锁定三圆），底栏不动；根页无返回箭头，标题今日穿搭加真实日期与查看天气入口保留，hero 宽高比根页档 0.85（二级洗牌页 0.675 不变）让三圆与试穿行在 361x800 首屏全露不被底栏压；滑动提示行右侧加试穿这套次入口胶囊，试穿只带当前选定一套；跳过/喜欢记左右滑喜好信号，喜欢落库进喜欢列表，收藏书签不加（收藏与喜欢双列表不合并，心动搭配改名在 #523）；删旧今日页 TodayScreen 与其专属测试，昨日卡、换一套/就穿这套双按钮、每日 10 套展示随旧页退役，今日牌组即洗牌牌组（成套门槛上装加下装或连衣裙、不足如实空状态、不回退演示套，演示只在显式演示会话）；主动创作只在搭配页；二级洗牌路由保留兼容无入口，锁定抽屉从今日进返回落回今日。新增令牌 Shuffle.heroAspect 0.675、heroAspectRoot 0.85、tryOnPillHeight 36。今日截图基准 12 张重录，四件套总数 190 不变；今日整屏指纹清单加入 ui/shuffle，CI 与 preflight ui 判定同步。
- 为什么改：用户 2026-12-23 裁决今日只留洗牌（父项 #519 交互收口 2/5），今日与搭配同为一套搭配两种布局差异不清；Issue 原文试穿这套保留为次入口，收藏入心动与喜欢落库双列表冲突按双列表不合并登记。
- 影响页面：01 今日页、05 洗牌页（根页宿主模式，二级页原样）；合入不发版，真机验证点追加集中清单 #467。
- 谁确认：用户 2026-12-23 裁决今日只留洗牌、2026-12-24 批准克隆目录执行今晚实现明早验收；codex 双会话方案讨论（根页头、纵向预算、试穿次入口、删旧页、指纹同步）加绑最终 head 终审。
- 关联 PR：本 PR（Closes #521、Refs #519）。

## 2026-12-24 砍试穿分解页改单线三段（Issue #525）

- 改了什么：试穿页删上身/分解分段控件与分解单品网格，改单线三段：搭配确认（人物照大图点按预览或更换、无照诚实占位，底部单品横条按外到内排列点进详情，一个主按钮开始试穿）→生成中（单一动态状态区真实状态文案排队/生成中/回传中，无假百分比，可切页面完成本地通知）→上身大图加底部单品条（全屏、保存原图到相册、分享、收藏搭配保留）。删 TryOnViewMode、落地分段全链与网格行规则，入口只带选定一套；旧保存态分段值（LAYERS/EXPLODED）恒归一单线不崩不丢搭配，已有试穿图直接打开上身大图，无图进确认段；失败、超时、中断文案去掉先看分解图。人物照行只在已有结果图时保留作重新生成前换照入口，确认段大图本身是预览更换入口不重复一行。令牌删分段几何与透明度，新增 TryOn.itemStripHeight 82、itemStripCellWidth 60。截图基准删 tryon-exploded 与 tryon-exploded4 亮暗 4 张，新增 tryon-confirm 亮暗 2 张，四件套 192 改 190，试穿其余基准亮暗重录。
- 为什么改：用户 2026-12-24 确认砍试穿分解页，分解与上身双页切换是多余层，试穿只保留一条线（父项 #519 交互收口）。
- 影响页面：04 试穿页，搭配页试穿入口与完成通知深链落点随单线归一；合入不发版，真机验证点追加集中清单 #467。
- 谁确认：用户 2026-12-24 确认砍分解页；codex 方案讨论（AxonHub 双会话，确认区不保留网格改名、旧保存态归一、红点只在结果可见时清）加绑最终 head 终审。
- 关联 PR：本 PR（Closes #525、Refs #519）。

## 2026-12-24 搭配页部位横滑带加长按半圆扇形菜单（Issue #520）

- 改了什么：搭配页删五格预览卡与五行单品重复，改五部位带纵向排列（外套、上衣、下装、鞋、配饰，枚举序不变只改展示序），每带横滑换件、当前件居中大卡 184x80dp、相邻露边、末尾不穿虚线空位页；长按单品 500ms 半圆扇形弹出换一件、锁定、围绕它、不穿四动作，滑选高亮加轻震，松手执行，滑回中心死区取消，顶部部位扇形朝下、锚点横坐标钳制防出屏，首次轻提示一行；锁定扇形动作幂等设锁不反向解锁，围绕它预锁定锚点只补空位不重搭已选未锁，亲手留空 AI 与洗牌不回填；顶栏次级三图标 AI 补全、骰子洗牌未锁部位、收藏书签，保存收进顶栏收藏，底部只留一个主按钮试穿这套（状态变脸与未查看红点保留）；本页字号三档标题 17、正文 15、说明 13，顶栏走共享 Header；新增 Match 部位带与扇形几何令牌、Alpha.fanPeekCard、Motion.fanLongPressMs 500，扇形遮罩复用 drawerScrim；截图基准新增扇形展开亮暗 2 张，四件套 190 改 192，搭配分组 36 改 38。搭配页洗牌图标改本页骰子洗牌未锁，不再跳洗牌页；洗牌页与路由保留不删，入口随专题子项 2 今日只洗牌再安家。
- 为什么改：用户 2026-12-23 真机反馈搭配页五格图与四行单品重复、试穿与随机换与 AI 补全与保存四按钮大小不一、字号五六档，确认按 A 方案加扇形菜单做（父项 #519 交互收口 1/5）；fluxdo 扇形只学机制不搬 GPL 代码。
- 影响页面：03 搭配页；截图基准 match 内容、空位、真实、140% 字体、扇形展开亮暗重录与新增，detail-lock 证据图刷新。合入不发版，真机验证点追加集中清单 #467。
- 谁确认：用户 2026-12-23 23:59 确认 A 方案加扇形菜单；codex 方案讨论（AxonHub，旁观手势、pageKey 同步、幂等锁定、围绕只补空位、AI 顶栏次级、骰子本页洗牌）加绑最终 head 终审。
- 关联 PR：本 PR（Closes #520、Refs #519）。

## 2026-12-23 衣橱到详情共享转场（Issue #390）

- 改了什么：衣橱网格卡片图片到单品详情大图一条链共享转场，容器组 sharedBounds（圆角 OverlayClip、RemeasureToBounds）加图片组 sharedElement，匹配键为单品 id 加来源加组别，标题组不做；底栏随退出帧淡出退场；详情大图 MAIN 档未命中先用同哈希列表档缓存图接转场，加载态衣橱来源先显大图几何；多图只封面页共享、滑到非封面返回降级淡入；预测返回提交、减少动效、异来源进详情一律降级原有淡入或直切。动效规格经 WenwenMotion.sharedTransitionSpec 取 durationStandard，不新增令牌。网格 Crop 与详情 Fit 两个已定版 contentScale 都不改。
- 为什么改：共享元素此前为零，网格点进详情整页切换；单链先行验证降级安全，不达标可整段撤回不影响详情功能。
- 影响页面：衣橱网格、单品详情（含多图轮播与加载态）；静态布局与截图基准不变。合入不发版，真机录屏与中间帧验收追加集中清单 #467。
- 谁确认：用户 2026-12-23 批准执行 #390；codex 方案评审（AxonHub）加绑最终 head 终审。
- 关联 PR：本 PR（Closes #390）。

## 2026-12-23 Eval 过程记录指标（Issue #433 PR3）

- 改了什么：新增 scripts/eval-process.py 与自测（单 PR 与区间过程指标、影子统计、队列卫生、退出条件对照表，拿不到记 unknown 不估算），新增 docs/evals/process/README.md 指标字典与 #433 清理样本，ci.yml 既有 Python 自测清单加一行，INDEX 同步。
- 为什么改：影子期只记录只诊断，不打分不排行不门禁；为影子期满后是否升级门禁候选留可核对的过程证据，升级须用户批准。
- 影响页面：无界面影响，流程与测试契约。合入不发版。
- 谁确认：用户 2026-12-23 定版 Eval 三拆路线；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #515、Refs #433）。

## 2026-12-23 Eval 影子运行器与报告（Issue #433 PR2）

- 改了什么：新增 scripts/eval-run.py 影子运行器与自测（受影响题映射、gradle/worker/screenshot/synthetic/device/gh-ci 适配器、JSON 加 Markdown 报告与首行机器锚点、设备回填），ci.yml 既有 Python 自测清单加一行，.gitignore 加 .eval/，docs/evals/README.md 补运行器用法与止损线。借鉴已关闭 #510 的 runner 素材，按 PR1 冻结的 YAML 任务卡与 report schema 适配。
- 为什么改：影子期只出报告、不拦合入、不新增第六项必需 CI；环境失败记 BLOCKED 不误报 FAIL，真实云端与 AI 调用恒为 0，合成队列拒绝在真实后端凭据环境下执行。
- 影响页面：无界面影响，流程与测试契约。合入不发版。
- 谁确认：用户 2026-12-23 定版 Eval 三拆路线；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #512、Refs #433）。

## 2026-12-23 Eval 影子回归集任务卡与 schema 冻结（Issue #433 PR1）

- 改了什么：新增 docs/evals/（README、task-card 与 report 两份 JSON Schema、T01 至 T12 十二张回归任务卡、fixtures 登记表、baselines 引用与审批方式），新增 scripts/eval-validate.py 标准库校验器与自测，ci.yml 既有 Python 自测清单加一行。截图题引用 catalog 全集，不写死基准张数；真实图片与凭据零入仓。
- 为什么改：把已知高风险场景登记成可复现任务卡，先冻结题目与判卷规则，影子运行只出报告、不拦合入、不新增第六项必需 CI；运行器与过程指标后续 PR 按此契约落地。
- 影响页面：无界面影响，流程与测试契约。合入不发版。
- 谁确认：用户 2026-12-23 批准执行 Eval #433 PR1；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #509、Refs #433）。

## 2026-12-23 阶段五试点三组件价值判定（Issue #391）

- 改了什么：新增 docs/issue-391-component-pilot.md，登记 LoadingIndicator 与 ButtonGroup 两项试点结论：试穿长等待不采纳 LoadingIndicator（官方定位 5 秒内短等待、默认 48dp 与 361dp 状态行几何冲突、持续形变不增加状态信息），衣橱筛选不采纳 ButtonGroup（多数选项组超过抽屉 335dp 可用宽、标准组溢出隐藏选项、连接式换行只剩视觉差异且与筛选方案 A 冲突）。不改生产界面与令牌数值。
- 为什么改：新版组件可用不等于该用；每项先问是否服务 AI 搭配加收藏主线、是否改善 361dp 验收，无明确收益不进主线，结论登记 #124。
- 影响页面：试穿状态区与衣橱筛选抽屉维持现行实现；合入不发版。
- 谁确认：用户 2026-12-23 批准 1.0 前可关闭 Issue 继续推进；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #391、Refs #124、Refs #382）。

## 2026-12-23 合规审计增加证据图链接校验（Issue #506）

- 改了什么：scripts/compliance-audit.py 解析 PR 正文 raw 图片链接，ref 须为 head/base 真实前缀或可解析提交（编造后半截拦截），链接实际请求 404/410 拦截、429/5xx/网络错误只 WARN；自测补 9 项；docs/PREFLIGHT.md 同步。
- 为什么改：#499/#501/#502/#504 改后图链接提交号编造致 404 破图，审计未查链接可达性；用户 2026-12-23 批准加校验。
- 影响页面：无界面影响，流程门禁。合入不发版。
- 谁确认：用户 2026-12-23 批准；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #506）。

## 2026-12-23 第三波 E6 全仓扫描与例外登记收口（Issue #491）

- 改了什么：全仓复跑审计 ui/theme 外裸值，违规清零；heightIn 上限最后两处收敛（Wardrobe.filterDrawerMaxHeight 520、Update.notesMaxHeight 320，数值不变）；新增 scripts/token-audit.py 与自测防回潮，例外与行为常量口径登记 docs/TOKEN-AUDIT.md（1.dp 发丝线 58、0.dp 10、图示 alpha 8、alpha 公式 4、delay 业务时序 9、aspectRatio 4）。截图基准不重录，零差异由 Screenshot tests 与 replay 裁判。
- 为什么改：第三波收口（父项 #324），裸值归零或例外逐处登记。
- 影响页面：衣橱筛选抽屉、升级弹窗限高引用；数值不变。合入不发版。
- 谁确认：用户 2026-12-23 批准继续推进；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #491、Refs #324）。

## 2026-12-23 第三波 E4b 试穿硬编码令牌收敛零差异（Issue #489）

- 改了什么：E4b 六文件（TryOnConfigImportUi/TryOnScreen/TryOnResultFullscreen/TryOnStatusZone/PersonPhotoPreview/TryOnSemiAutoUi）裸值零差异收敛，数值不变。新增 TryOn 组件几何与字号/透明度档按现值承接。扫描计数：改前 dp 96、sp 28、alpha 4，改后 dp 4（1.dp 发丝线）、sp 0、alpha 0。截图基准不重录。
- 为什么改：第三波统一令牌（父项 #324），零差异与改值分开。
- 影响页面：试穿页、全屏结果、状态区、人物照预览、配置导入；数值不变。合入不发版。
- 谁确认：用户 2026-12-23 批准继续推进；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #489、Refs #324）。

## 2026-12-23 第三波 E4a 确认/标签/Muse导入硬编码令牌收敛零差异第三片（Issue #488）

- 改了什么：E4a 第三片五文件（FinalizeScreen/FlowEditCommon/TagParamsComponents/MuseImportComponents/MuseImportPreview）裸值零差异收敛，数值不变，E4a 十一文件至此收完。新增 Finalize/TagParams/MuseImport 组件几何与字号/透明度档按现值承接。扫描计数：改前 dp 82、sp 5、alpha 1，改后 dp 4（1.dp 发丝线 3 处、0.dp 1 处）、sp 0、alpha 0。截图基准不重录。
- 为什么改：第三波统一令牌（父项 #324），零差异与改值分开。
- 影响页面：确认入库、标签参数、Muse 标签包导入；数值不变。合入不发版。
- 谁确认：用户 2026-12-23 批准继续推进；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #488、Refs #324）。

## 2026-12-23 第三波 E4a 连拍/裁剪/编辑硬编码令牌收敛零差异第二片（Issue #488）

- 改了什么：E4a 第二片四文件（CaptureFlowScreen/PhotoCropRotateEditor/FlowImportCommon/EditItemScreen）裸值零差异收敛，数值不变；其余五文件留下一片。新增 Capture 与 EditItem 组件几何、字号/透明度档按现值承接。扫描计数：改前 dp 141、sp 15、alpha 1，改后 dp 10（发丝线与 0.dp 例外）、sp 0、alpha 0。截图基准不重录。
- 为什么改：第三波统一令牌（父项 #324），零差异与改值分开。
- 影响页面：连拍、裁剪旋转、编辑单品；数值不变。合入不发版。
- 谁确认：用户 2026-12-23 批准继续推进；codex 绑最终 head 终审。
- 关联 PR：本 PR（Refs #488、Refs #324）。

## 2026-12-23 第三波 E4a 录入/待确认硬编码令牌收敛零差异第一片（Issue #488）

- 改了什么：E4a 第一片两文件（ImportScreen/PendingConfirmScreen）裸值零差异收敛，只补语义令牌改引用、数值不变；其余九文件留后续片。新增 Import 与 PendingConfirm 组件几何、Typography 字号档按现值承接，既有 Spacing/Radius/Size 复用。DesignTokens.kt 与 docs 镜像、DESIGN-TOKENS.md 同步。扫描计数：改前 dp 169、sp 16、alpha 0，改后 dp 9（1.dp 发丝线 8 处、0.dp 1 处）、sp 0、alpha 0。截图基准不重录，零差异由 Screenshot tests 与 replay 裁判。
- 为什么改：第三波全部硬编码统一令牌（父项 #324），零差异与改值严格分开，离群改值留改值清单。
- 影响页面：录入页、待确认页；数值不变。合入不发版。
- 谁确认：用户 2026-12-23 批准继续在 tona 上跑预检及后续流程；codex 绑最终 head 终审。
- 关联 PR：本 PR（Refs #488、Refs #324）。

## 2026-12-23 第三波 E3 选择器/风格硬编码令牌收敛零差异第二片（Issue #487）

- 改了什么：E3 第二片四文件（LockDrawerScreen/ItemSelectorScreen/FlowSelectorCommon/StyleScreen）裸值零差异收敛，只补语义令牌改引用、数值不变，E3 七文件至此收完。新增 Typography 档 changeLikeText/changeLikeText13p5/lockRowText/lockRowText10p5/sectionTitleText/styleTagChipText/summaryCardText，Alpha.styleTagChipAlpha 0.45（与 disabled 同值分名），Selector 与 Style 组件几何按现值承接；既有 Spacing/Radius/Size 档位复用。DesignTokens.kt 与 docs 镜像、DESIGN-TOKENS.md 同步。扫描计数：改前 dp 99、sp 33、alpha 1，改后 dp 7（1.dp 发丝线 6 处、0.dp 1 处）、sp 0、alpha 0，例外逐处登记在 PR 描述；离群改值不做，留改值清单。截图基准不重录，零差异由 Screenshot tests 与 replay 裁判。
- 为什么改：第三波全部硬编码统一令牌（父项 #324），零差异与改值严格分开。
- 影响页面：锁定抽屉、单品选择器、风格页；数值不变，视觉零差异。合入不发版。
- 谁确认：用户 2026-12-23 批准继续在 tona 上跑预检及后续流程（第三波串行推进）；codex 绑最终 head 终审。
- 关联 PR：本 PR（Closes #487、Refs #324）。

## 2026-12-23 试穿推送 notify 升级转发与广播非阻塞修复（Issue #497）

- 改了什么：Worker notify upgrade 改以原始请求为 init 转发（删 authorization、清 query/hash），广播改 ctx.waitUntil 非阻塞、无 ctx 时 1 秒超时隔离，建单与状态转换不再被广播拖住。
- 为什么改：2026-12-23 直接切换合成验证握手 500、建单 3.4-6.7 秒，手工拼请求丢升级语义且广播同步等待。
- 影响页面：不涉及界面；试穿队列 Worker 推送链。合入不发版。
- 谁确认：用户 2026-12-23 批准直接切换并批准克隆目录执行修复。
- 关联 PR：本 PR（Closes #497）。

## 2026-12-23 第三波 E3 搭配/洗牌硬编码令牌收敛零差异第一片（Issue #487）

- 改了什么：E3 第一片三文件（MatchScreen/ShuffleScreen/OutfitComponents）裸值零差异收敛，只补语义令牌改引用、数值不变；选择器与风格四文件留下一片，本片不碰。新增令牌：Typography.bodyTight 15/19 SemiBold、captionNotice 13/19、captionNote 13.5/18（不套 rowTitle 半粗）、slotLabel 11.5/15（不套 Header 副标题）、aiCompleteLabel 17/22 SemiBold（不套衬线二级标题）；Alpha.dashedBorder 0.55、cardShadow 0.28、itemShadow 0.22、cardBorder 0.7、heroBadgeBackground 0.92 与 shuffleLikeButtonBackground 0.92（同值分名）、garmentShadow 0.08、garmentIllustration 0.88（不套 badgeBackground）；Match 组件几何 headerIconSize 24（不套 iconGrid）、previewHeight 96、flatLayCornerRadius 10/flatLayShape、slotRowHeight 64、slotRowCompactHeight 58、slotThumbSize 52、slotThumbCompactSize 44（不套 minTouchTarget）、lockButtonSize 34、lockBorderWidth 1.5、lockIconSize 22、saveIconSize 17、pickerThumbHeight 64、pickerCheckSize 16、pickerCheckIconSize 11、unseenDotSize 8、dashOnLength 6、dashOffLength 4；Shuffle 组件几何 pageMargin 16、actionRowHorizontalPadding 24、backCardOffset 10、cardShadowElevation 10、heroBadgeIconSize 12、likeButtonOffsetX 4/likeButtonOffsetY -2、likeCircleSize 28、itemTextGap 1、itemThumbHeight 70、itemShadowElevation 3、lockBadgeSize 16、lockBadgeIconSize 11、actionLabelGap 5、actionButtonSize 42（diameter 改 Dp，喜欢取 touchLarge 48）、actionIconSize 22、finishedIconHolderSize 64、finishedIconSize 28；ItemStrip 组件几何 cardWidth 60、imageHeight 72。既有令牌承接：Spacing 小间距档与 cardGap/contentGap、Size.iconSmall/iconMedium/iconLarge/capsuleHeight/secondaryButtonHeight/touchLarge、Radius.smallSurface/capsule、Typography.bodyLine（半粗 copy 字重）/captionRelaxed/labelLarge/labelCompact、Alpha.disabled/disabledContainer/stackBackLayer。DesignTokens.kt 与 docs 镜像、DESIGN-TOKENS.md 同步。扫描计数：改前 dp 143、sp 19、alpha copy 13（另 .alpha 裸值 2 处一并收敛），改后 dp 8（1.dp 发丝线 Match 5 处、Shuffle 3 处）、sp 0、alpha 裸值 0，逐处例外登记在 PR 描述；离群改值本片不做，留改值清单后续单独 PR。截图基准不重录，零差异由 Screenshot tests 与 replay 裁判。
- 为什么改：第三波全部硬编码统一令牌（父项 #324），先零差异片把数值锁进语义令牌，改值与零差异严格分开，避免改观感混进收敛 PR。
- 影响页面：03 搭配、05 洗牌、单品横条共用组件；数值不变，视觉零差异。合入不发版。
- 谁确认：用户 2026-12-23 确认第三波 1.0 前推进并批准执行 E3；映射表经 codex 独立会话方案裁决（hero 胶囊与喜欢圆钮 alpha 分名、headerIconSize 不套 iconGrid、actionLabelGap 不套 badgeGap 三点按 codex 方案修正，首轮断流原会话重试后给结论）。
- 关联 PR：本 PR（Refs #487、Refs #324，选择器/风格片做完才关 #487）。

## 2026-12-23 第三波 E2 单品详情硬编码令牌收敛零差异第二片（Issue #486）

- 改了什么：E2 第二片单文件 ItemDetailScreen 裸值零差异收敛，只补语义令牌改引用、数值不变，E2 四文件至此收完。新增令牌：Typography.bodyLine 15/20、bodyRelaxed 15/22、captionDense 13/16、captionRelaxed 13/18、sectionTitle 17/23 SemiBold、detailTitle 26/32 衬线 SemiBold、coverBadgeLabel 10/13、pagerLine 12/16（与 imageBadgeLine 同值分名，页码语义独立）；Alpha.likeButtonBackground 0.95（不套 overlayBackground 0.94）、pagerDotInactive 0.55（与 stackBackLayer 同值分名）；ItemDetail 组件几何 heroHeight 282、likeButtonSize 36、comboCardHeight 110、switchWidth 44、switchHeight 26、switchThumbSize 20、statusBottomOffset 100、statusBottomOffsetWithUndo 156、undoBarBottomOffset 100（与状态条同值分名）、menuTopOffset 52、fieldLabelWidth 82、fieldTableShape 圆角 18、fieldValueVerticalPadding 9、comboPlaceholderIconSize 28、moreIconSize 22、messageCardVerticalPadding 28、thumbOuterSize 64、thumbInnerSize 56、thumbBorderWidth 2、pagerDotActiveSize 8、pagerDotInactiveSize 6。既有令牌承接：Spacing 小间距档与 cardGap/contentGap/pageMargin、Size.missingPhotoIconSize/iconMedium/iconLarge/iconGrid、Radius.cardLarge/cardSmall/capsule/smallSurface、Typography.captionCompact 13/17 与 imageBadgeLine 12/16（照片说明胶囊）。DesignTokens.kt 与 docs 镜像、DESIGN-TOKENS.md 同步。扫描计数：改前 dp 97、sp 26、alpha copy 3，改后 dp 3（1.dp 发丝线 3 处：更多菜单描边、字段表描边、字段分隔线高）、sp 0、alpha copy 裸值 0，逐处例外登记在 PR 描述；离群改值本片不做（9dp 字段值内距等同值入令牌），留改值清单后续单独 PR。截图基准不重录，零差异由 Screenshot tests 与 replay 裁判。
- 为什么改：第三波全部硬编码统一令牌（父项 #324），先零差异片把数值锁进语义令牌，改值与零差异严格分开，避免改观感混进收敛 PR。
- 影响页面：08 单品详情（含多图轮播、字段表、常搭组合）；数值不变，视觉零差异。合入不发版。
- 谁确认：用户 2026-12-23 确认第三波 1.0 前推进并批准执行 E2；映射表与终审经 codex 独立会话（页码分名、撤销条底距分名、fieldTableShape 命名三点按 codex 方案修正）。
- 关联 PR：本 PR（Closes #486、Refs #324）。

## 2026-12-23 第三波 E2 衣橱/收藏硬编码令牌收敛零差异第一片（Issue #486）

- 改了什么：E2 第一片三文件（WardrobeScreen/WardrobeLongPressPreview/MyOutfitsScreen）裸值零差异收敛，只补语义令牌改引用、数值不变；ItemDetailScreen 留下一片，本片不碰。新增令牌：Typography.captionCompact 13/17、itemName 13/16 Medium、badgeLabel 10/12 SemiBold、imageBadgeLine 12/16、outfitCardTitle 19 Bold；Spacing.miniGap 3、chipGap 7；Radius.cardMedium 20（收藏卡与预览照片，与 entryCard 同值分名）；Size.missingPhotoIconSize 40；Alpha.removeButtonBackground 0.35（与 demoBadgeBackground 同值分名）；Wardrobe 组件几何 pageMargin 13、gridColumnGap 11、searchGridGap 14、headerIconButtonSize 27、headerSearchIconSize 17、filterBadgeOffsetX 7、filterBadgeOffsetY -5、filterBadgeMinHeight 16、chipHeight 30、detailTopOffset -1、pendingChevronSize 15；WardrobePreview 组件几何 photoHeight 340、actionIconSize 22、tagMinHeight 32；MyOutfits 组件几何 stateVerticalPadding 32、coverWidth 104、coverHeight 168、itemThumbWidth 42、itemThumbHeight 52、itemThumbRadius 8、placeholderIconSize 28。既有令牌承接：Spacing 小间距档与 cardGap/contentGap/pageMargin/sectionGap/minTouchTarget、Size.iconMedium/iconLarge/touchLarge、Radius.smallSurface/capsule、Typography.labelCompact（11/13）与 titleLarge 删冗余 copy、Alpha.demoBadgeBackground 0.35（收藏演示角标）；Spacing.gridColumnGap 10 注释正名为单品横条列间距（原注释误写衣橱网格，数值与引用不变）。计算型裸值一并收敛：搜索行到网格距改 Wardrobe.searchGridGap 乘收起系数、双圆钮宽改 Size.touchLarge 乘 2 乘进度。DesignTokens.kt 与 docs 镜像、DESIGN-TOKENS.md 同步。扫描计数：改前 dp 144、sp 16、alpha copy 2，改后 dp 10（1.dp 发丝线 6 处、0.dp 3 处、筛选抽屉 heightIn 上限 520dp 1 处）、sp 0、alpha copy 裸值 0，逐处例外登记在 PR 描述；离群改值本片不做，留改值清单后续单独 PR。截图基准不重录，零差异由 Screenshot tests 与 replay 裁判。
- 为什么改：第三波全部硬编码统一令牌（父项 #324），先零差异片把数值锁进语义令牌，改值与零差异严格分开，避免改观感混进收敛 PR。
- 影响页面：02 衣橱、长按预览、搭配收藏；数值不变，视觉零差异。合入不发版。
- 谁确认：用户 2026-12-23 确认第三波 1.0 前推进并批准执行 E2；映射表与终审经 codex 独立会话。
- 关联 PR：本 PR（Refs #486、Refs #324，详情片做完才关 #486）。

## 2026-12-23 第三波 E5 设置/共享组件硬编码令牌收敛零差异（Issue #490）

- 改了什么：E5 六文件（SettingsScreen/SettingsDetailCommon/ReminderUpdateAboutScreens/BackupThemeNotificationPrivacyScreens/SharedComponents/UpdateDialog）裸值零差异收敛，只补语义令牌改引用、数值不变。新增令牌：Typography.rowTitle 13.5/18 SemiBold、rowDescription 10.5/14、settingsFootnote 10.5/15、bodyCompact 12/17、labelLarge 12、captionLine 13/20；Alpha.disabledContainer 0.4（主按钮禁用底色，与整行禁用 disabled 0.45 分名）、demoBadgeBackground 0.35；Settings 组件几何 pageMargin 12、headerContentGap 27、groupGap 22、groupTitleHeight 17、scaffoldBottomPadding 32、scaffoldBottomPaddingWithButton 140、primaryButtonBottomMargin 48、primaryButtonHeight 52、cardRowMinHeight 64、dotSize 7、switchWidth 44、switchHeight 24、switchThumbSize 20、smallButtonMinHeight 32、smallButtonRadius 16、timeValueWidth 48、progressHeight 4、feedbackInputHeight 64。既有令牌承接：Spacing 小间距档与 cardGap/contentGap、Size.iconMedium/iconLarge/touchLarge、Radius.capsule（52 高主按钮原圆角 26 与 4 高进度条原圆角 2 均为半高全圆，同值）、Alpha.disabled 0.45（整行/小按钮禁用两处 .alpha 裸值一并收敛）；caption.copy(fontSize=13.sp) 四处与 caption 本体同值，删冗余 copy。DesignTokens.kt 与 docs 镜像、DESIGN-TOKENS.md 同步。扫描计数：改前 dp 71、sp 17、alpha copy 3，改后 dp 9（1.dp 发丝线 5 处、0.dp 3 处、UpdateDialog 正文 heightIn 上限 320dp 1 处）、sp 0、alpha copy 裸值 0，逐处例外登记在 PR 描述；离群改值本片不做，留改值清单后续单独 PR。截图基准不重录，零差异由 Screenshot tests 与 replay 裁判。
- 为什么改：第三波全部硬编码统一令牌（父项 #324），先零差异片把数值锁进语义令牌，改值与零差异严格分开，避免改观感混进收敛 PR。
- 影响页面：09 设置、23-29 设置详情、共享组件、升级弹窗；数值不变，视觉零差异。合入不发版。
- 谁确认：用户 2026-12-23 确认第三波 1.0 前推进并批准执行 E5；映射表与终审经 codex 独立会话。
- 关联 PR：本 PR（Closes #490、Refs #324）。

## 2026-12-23 第三波 E1 今日/导航/底栏硬编码令牌收敛零差异（Issue #485）

- 改了什么：E1 七文件（TodayScreen/TodayArtwork/WenwenApp/WenwenBottomBar/WenwenPrimaryHeader/AddEntryDrawer/WenwenInsets）裸值零差异收敛，只补语义令牌改引用、数值不变。新增令牌：Typography.labelCompact 11/13；Spacing 小间距 microGap 2、tinyGap 4、badgeGap 5、inlineGap 6、compactGap 8、looseGap 10；Radius.sheetTop 28；Size.iconMicro 10、iconMedium 18、iconLarge 20、touchLarge 48；Alpha.disabled 0.45、iconTintBackground 0.45（同值分名）、stackBackLayer 0.55、badgeBackground 0.88、overlayBackground 0.94；Today 组件几何 heroHeight 280、heroCardHeight 268、yesterdayCardHeight 88、stripThumbHeight 60、markerTopOffset 52、checkBadgeSize 15、badgeIconSize 13、placeholderIconSize 28、flyOutDistance 420；Drawer.rowMinHeight 64、iconHolderSize 36；Header.subtitleDotSize 5；BottomBar.ringBorderWidth 2、dotOffset 1。既有令牌承接：cardGap 12、contentGap 16、minTouchTarget 44、secondaryButtonHeight 48、iconGrid 24、iconSmall 16、smallSurface 12。DesignTokens.kt 与 docs 镜像、DESIGN-TOKENS.md 同步。扫描计数：改前 dp 111、sp 1、alpha 15，改后 dp 6（1.dp 发丝线 5 处、0.dp 1 处）、sp 0、字面 alpha 8 处全在 TodayArtwork 演示图示内部明暗（另 1 处变量 alpha），逐处例外登记在 PR 描述；离群改值本片不做，留改值清单后续单独 PR。截图基准不重录，零差异由 Screenshot tests 与 replay 裁判。
- 为什么改：第三波全部硬编码统一令牌（父项 #324），先零差异片把数值锁进语义令牌，改值与零差异严格分开，避免改观感混进收敛 PR。
- 影响页面：01 今日、底栏、加号抽屉、一级 Header、导航横幅；数值不变，视觉零差异。合入不发版。
- 谁确认：用户 2026-12-23 确认第三波 1.0 前推进并批准执行 E1；映射表与终审经 codex 独立会话。
- 关联 PR：本 PR（Closes #485、Refs #324）。

## 2026-12-23 试穿全链路埋点接线与报表（Issue #445 PR2）

- 改了什么：App 真实信号接线（口径 docs/TRYON-TELEMETRY.md）：控制器上传路径记 click/retry/upload_started/cache（命中未命中明示）/upload_done/enqueued，下载导入记 download_done，ack 成功失败都记，取消成功记 cleanup，试穿页结果 DONE 且落本机记 visible（off_page=false，进程内去重）；完成通知 shown/clicked 接 #446 预留接口任务级入口（保留无参兼容，无关联通知不进点击率分母），深链落地上身记 visible（off_page=true）。埋点出口统一经随机 task_id 映射走 #156 analytics（默认关零写入、演示会话不注入、记录失败静默不阻塞生成与通知）。纯函数报表按 task_id 串联、阶段取第一次有效成功：端到端可见/上传/下载到可见/通知到可见/可见到 ack 按 source/cache/queued 多维分组 P50/P95（nearest-rank，每单元满 100 单才定 P95，样本不足明示），缓存命中率与估算节省、通知点击率与重复 click、离页可见占比、失败与缺阶段 task 数单列；守望发现/排队/生成未接线固定 unavailable。诊断导出 JSON 附 tryon_report，设置页导出前新增主动同意确认弹窗（说明含随机任务编号、离开本机无法撤回），未同意不导出。
- 为什么改：PR1 锁定口径与存储后接真实信号，报表回答发现耗时（未接线明示）、生成耗时（未接线明示）、缓存省多少、通知到可见，离页完成占比与通知点击率单列（专题 #435）。
- 影响页面：设置页体验日志导出新增确认弹窗；其余无界面变化。合入不发版，真机开启日志整圈与导出确认归集中验证清单 #467。
- 谁确认：用户 2026-12-22 裁决埋点 1.0 前并入 #435，2026-12-23 批准执行 #445；codex 讨论拆 2 PR 本片为 PR2。
- 关联 PR：本 PR（Closes #445、Refs #435）。

## 2026-12-23 试穿全链路埋点契约与存储（Issue #445 PR1）

- 改了什么：锁定试穿全链路事件字典与字段白名单（docs/TRYON-TELEMETRY.md）：App 侧 12 个 tryon_* 事件进 #156 既有 analytics 注册表（唯一运行时来源，不建第二套存储），公共字段 task_id/attempt/source/result_code 必填，阶段附加张数/字节/触发/缓存命中/排队/离页/模型配置；隐私红线不记图像/令牌/URL/单品名/提示词，白名单外与红线字段整事件丢弃。task_id 为每条试穿记录在本机映射的随机 UUID（伪匿名关联标识），不复用远端记录/单品/搭配 id、不哈希派生，映射只存本机埋点偏好永不导出，拿不到映射放弃任务级事件。Worker/守望/生成侧 9 个事件只在契约文档登记口径与未接线状态，报表显示 unavailable 不显示 0，不假装已接线。保留期改详细日志 7 天、日聚合 30 天：analytics 库 v2 新增日聚合表，过期详细事件同事务折叠成 UTC 日聚合（计数与时长和/计数，不含 task_id）再删，超量最旧同样折叠，清除同清聚合，导出 schema_version 2 附 daily_aggregates。报表口径锁定：发现耗时拆守望发现/排队/生成/下载/App 展示，入队到可见称端到端可见不冒充发现；缓存报命中率与同维度观察耗时差异标估算；通知到可见、点击率、离页可见占比单列；P50/P95 多维分组（手动/投机、缓存命中/未命中、排队/直达）每单元单独计样本，满 100 单才定 P95，样本不足明示，任务级耗时只看 7 天明细。App 接线、报表计算与诊断导出主动同意确认在 PR2，本片不接真实信号、不改界面。
- 为什么改：试穿慢在哪、提速有没有用、通知有没有人点靠感觉，10 秒目标与通知到达无法验收（专题 #435）；先锁口径与存储再接线，避免各片各记一套。旧口径详细保留 30 天改为详细 7 天加聚合 30 天，与 #445 裁决一致，本条登记。
- 影响页面：无界面变化；设置页体验日志导出格式 schema_version 升 2（PR2 加导出确认）。合入不发版。
- 谁确认：用户 2026-12-22 裁决埋点 1.0 前并入试穿专题 #435，2026-12-23 批准执行 #445；方案经 codex 讨论拆 2 PR（随机 task_id 禁业务 id 回退、单注册表、DB v2 只管保留与有限聚合、未接线 unavailable 采纳）。
- 关联 PR：本 PR（Refs #445、Refs #435，PR2 接线报表后 Closes #445）。

## 2026-12-23 试穿完成本地通知 v1（Issue #446）

- 改了什么：离开试穿页后宿主完成监听在 App 进程存活期间约 5 秒一查、单次窗口 10 分钟（回试穿页结束本轮，下次离开重新起窗），与页内 20 秒退避轮询互斥不双跑，失败退避封顶 60 秒且遵守服务端 Retry-After 下限，监听轮询不计入页内退避；完成且结果图已落本机才发本地通知（独立试穿完成 channel，标题试穿图好了、正文点开看上身效果，不含照片与单品名，锁屏公开版只说试穿图好了），PendingIntent 按 recordId 区分深链试穿上身页，搭配已删回搭配页靠红点；页内等待完成不弹，取消/失败/过期不弹，结果未落库不弹，重复结果靠落盘 notified 标记只弹一次（与未读红点分开记账）。Android 13 以上通知权限首次点生成时先说明一次，允许通知并继续与继续但不通知都继续生成，问过永不自动再弹，拒绝退页内状态加入口红点，与设置页提醒问询分开记账。进程被冻结或杀掉不保证送达，冷启或回前台发现未查看完成结果在非试穿页展示一次就绪横幅，点开直达上身，红点照常保留。完成通知是用户主动发起生成的结果回执，不受提醒类每天最多一条闸门限制，同日多单各弹各的，提醒闸门本身不变。埋点只预留 shown/clicked 挂点，事件口径归 #445 统一；FCM 推送 v2 只登记不实现，不绑卡不新建付费服务。队列契约轮询口径同步 docs/TRYON-SEMI-AUTO-QUEUE.md。
- 为什么改：现版完成靠回页面看或用户追问，离开页面就断（专题 #435）；点生成后可离开做别的事，好了弹通知点开直达上身。旧契约写轮询只在前台、间隔不少于 20 秒、不承诺推送通知，与 #446 本地通知 v1 口径冲突，本条登记新口径：页内轮询 20 秒下限不变，离页完成监听约 5 秒限时 10 分钟。
- 影响页面：04 试穿首次生成权限说明弹窗、非试穿页就绪横幅、系统通知栏与锁屏文案；截图基准新增权限说明与就绪横幅亮暗 4 张（186 到 190，四件套同步，正式录制入口回填）；361dp 通知栏与锁屏文案、深链落地、离开页面/杀进程/拒绝权限三路真机演练归集中验证清单 #467。合入不发版。
- 谁确认：用户 2026-12-22 提议并裁决完成通知 1.0 前并入试穿专题 #435，2026-12-23 批准执行 #446 本地通知 v1；方案经 codex 协调会话讨论（独立 channel 与去重、不受每日闸门、权限不阻塞生成、回 App 一次性提示采纳；监听间隔按 #446 原文约 5 秒落，契约同步登记）。
- 关联 PR：本 PR（Closes #446、Refs #435，专题待真机整圈加用户确认才关）。

## 2026-12-23 推前本地目标测试强制化（Issue #480）

- 改了什么：代码改动推新 head 前必须在 tona 跑 preflight --with-gradle（Lint + 按改动映射的目标测试），未跑直接 BLOCKED 不产出可推送 receipt；verify-receipt 机器核查 receipt 含两项 gradle 通过记录与 target_tests 映射；PR 正文必须粘贴 preflight-receipt 机器锚点行，合规审计解析锚点并按改动分类核查，code 改动谎报 exempt 或锚点过期即 BLOCKED；docs-only（全部 NON_CODE）豁免 gradle，scripts 改动仍跑 Layer 0 自测；CI 以 --ci-layer0 只验静态层。tona 目录复用与合入后清理规则入 docs/PREFLIGHT.md。
- 为什么改：CI 改革后平均 2.67 head/PR、20 次取消，第一版靠 CI 与终审兜底是最大损耗；旧规则只文字要求 --with-gradle，无机器核查，tona 磁盘满时目标测试未跑也无人拦截（#473/#474）。
- 影响页面：无界面变化，开发流程门禁收紧（不放宽）。合入不发版。
- 谁确认：用户 2026-12-23 拍板先做推前本地目标测试强制化，并批准在克隆仓库执行命令。
- 关联 PR：本 PR（Closes #480）。

## 2026-12-23 试穿结果全屏保存分享（Issue #439，阶段 C）

- 改了什么：试穿页上身图展示区 Crop 改保比例 Fit 完整显示不裁头脚，留白用 surface 衬底，单品网格口径不动；结果图右上角新增全屏入口（44dp 触摸目标、32dp 深色圆钮、共享集 expand 图标），点图或点入口进同页顶层 overlay 黑底全屏，默认 Fit、双指焦点缩放平移（1 到 4 倍钳制不丢图）、双击 Fit 与 2.5 倍切换、复位常驻，系统返回与返回按钮同一退出，底层不卸载，上身 tab 与滚动位置保持。全屏底部保存到相册与分享双按钮：保存走 MediaStore（Pictures/文文衣橱、IS_PENDING 先建后发布、失败删未完成记录、文件名带日期毫秒随机后缀不覆盖、minSdk 33 不请求媒体权限、系统拦截给应用设置入口），分享走系统面板（FileProvider 既有结果文件临时读授权、真实 MIME、ClipData、不另存副本、取消不报错）；保存分享都用结果文件原始字节不转码，格式只认文件头，导出源与当前显示图绑定不跨来源回退，演示图只预览、保存分享禁用并明示。FileProvider 新增 tryon-results 窄范围路径。不触发重生成，不改云端删除、ack 与本地保留口径，用户主动点保存才写相册。截图基准新增全屏亮暗 2 张（正式入口点全屏按钮进入），184 到 186，四件套同步，逐张差异见 docs/pr-evidence/439-fullscreen-evidence.md。
- 为什么改：#420 减法移除全屏后结果图无全屏、无保存、无分享只能截图，展示区 Crop 裁头脚上身效果看不全（专题 #435 真机问题）；全屏保存是上身确认一环的收口。
- 影响页面：04 试穿上身展示区与新增结果全屏查看。合入不发版，真机保存到相册可见、分享到微信、双指手势与 140% 字体走查归集中验证清单 #467。
- 谁确认：用户 2026-12-22 确认试穿重设计示意图口径，2026-12-23 批准自有仓库开发阶段 C #439。
- 关联 PR：本 PR（Closes #439、Refs #435，专题待四片齐加真机整圈加用户确认才关）。

## 2026-12-23 性能截图治理收口：版本漂移守卫与阈值零差异统一（Issue #358）

- 改了什么：FREEZE 文档 Roborazzi 登记版本 1.32.0 修正为实际依赖 1.76.0（#388 升级后未同步）；截图判定阈值统一零差异，ScreenshotTest 与 AsyncPhotoScreenshotTest 三处 changeThreshold 0.01f 改 0f，与 replay 双遍逐字节口径一致，ci-spec 通用 0.1%/0.5% 分屏阈值与 TEST-PLAN verify 表述同步收敛，今日整屏图本地通道差口径是整屏范围不混用；scripts/screenshot-baseline-manifest.py --check 新增治理守卫：Roborazzi 根插件/应用依赖/FREEZE 登记版本一致、FREEZE 张数与 expectedImageCount 一致、changeThreshold 全 0f、catalog 与 capture 引用非空，解析不到明确失败，自测 scripts/test-screenshot-baseline-manifest.py 接 CI Screenshot tests 与 preflight。基准图零重录（184 张不变）。执行缓存不建冷热台账、异常时按 run 日志归因；真机预算实测随 1.0 前双机全量自检，不冒充已测；欠基准随对应页面 PR 补。
- 为什么改：#358 四条子验收中清单完整性与环境证据已基本闭合，剩余版本漂移与阈值双口径只登记未统一；靠人工记版本还会再漂，须机器守卫。
- 影响页面：无界面变化，截图测试与 CI 判定口径收紧（不放宽）。合入不发版。
- 谁确认：用户 2026-12-23 批准自有仓库开发第二波 #358。
- 关联 PR：本 PR（Closes #358）。

## 2026-12-23 字体对齐收口：三档基准、漏接修复与 TalkBack 去重（Issue #122）

- 改了什么：补主题页 80% 亮暗与今日/衣橱/搭配/详情 140% 内容页亮暗共 10 张截图基准（174 到 184，四件套同步，theme-font 专项校验扩到 80/100/140 六张）；修复长按预览与选择器单品名/详情/状态行 scaledContent 真漏接，内容/界面分类清单登记 docs/pr-evidence/122-font-scale-evidence.md；滑杆视觉标签、当前百分比与刻度文案退出语义树，TalkBack 只由滑杆播报名称、当前值与量程一次；系统 fontScale 叠加口径定版为不设应用内上限、不钳制系统倍率，系统 1.3 叠加应用 140% 测试钉住滑杆与预览可达。未改 DesignTokens 字号、未新增档位。
- 为什么改：#122 现行口径（滑杆 80–140% 只缩放内容文字）残项清零：80% 与内容页 140% 此前无基准、漏接未审计、刻度与当前值重复播报、叠加上限未定。
- 影响页面：27 主题外观滑杆语义、衣橱长按预览、换一件选择器内容文字缩放；今日/衣橱/搭配/详情新增 140% 基准。合入不发版，真机 TalkBack 与双机字体走查归集中验证清单 #467。
- 谁确认：用户 2026-12-23 批准自有仓库开发第二波 #122（122a 证据补全占热点、122b TalkBack，禁止改 DesignTokens 字号）。
- 关联 PR：本 PR（Closes #122）。

## 2026-12-23 Expressive 关键动效与减少动效（Issue #348）

- 改了什么：expressive 轻弹预设（springFeedback 阻尼 0.7、刚度 400，#389 登记）接生产，共享 rememberExpressivePulseScale 只动缩放不位移不旋转：搭配页锁定图标峰值 1.15 双向轻弹、洗牌喜欢爱心峰值 1.15 只在喜欢成功时弹、今日就穿这套整钮峰值 1.03 只在确认成功时弹，峰值新增令牌 expressivePeakIcon/expressivePeakButton（DesignTokens 与 docs 镜像同步）。首帧与恢复不弹、取消喜欢不弹、连点新动画接管不排队。cardStagger 40ms 接搭配五行入场错开淡入（单张 durationStandard 280ms 标准缓出，只动透明度，首次出现才播、返回不重播）。减少动效：轻弹恒缩放 1（动画中开启立即归一）、入场直接全显；洗牌拖动减少动效不再画跟手位移（与今日入口对齐，位移只累计判定，滑动与按钮替代保留），无位移无旋转。静态终帧零漂移，截图基准不更新。
- 为什么改：关键动作动效用令牌、减少动效无位移旋转是 #348 验收；expressive 与 cardStagger 此前生产引用为 0，注释明说魔法时刻编排归本项；洗牌减少动效保留跟手位移与今日口径不一致，本片修齐。
- 影响页面：01 今日确认钮、04 搭配五行与锁定、05 洗牌喜欢与拖动。合入不发版，真机手感与减少动效整圈走查归集中验证清单 #467。
- 谁确认：用户 2026-12-23 批准自有仓库开发第二波 #348。
- 关联 PR：本 PR（Closes #348、Refs #161，父项不关闭）。

## 2026-12-23 照片裁剪旋转（Issue #338，抠图延后 #471）

- 改了什么：待确认逐件表单照片旁新增「裁剪旋转」真入口（宿主接了变换且本件有照片才显示，演示数据不显）。编辑器取景框比例 3:4/1:1/4:3 可选，拖动平移、双指缩放（1 到 4 倍）、旋转 90 度循环，框里看到的就是保存的样子。变换以已转正的 MAIN 档（长边 1600）为源，裁剪不放大超出源图分辨率，生成新三档 WebP，新 photoHash 沿用全仓口径为变换后源字节的 SHA-256。成功只更新待确认草稿封面（照片组封面行、抠图清空、参数照片哈希同步、封面来源记朋友修改），已填品类名称季节保留，确认入库后衣橱才显示新图，未确认不新增单品；恒等变换不生成新照片。失败留在编辑器明示原因并保留当前选择可重试或取消，原图和表单不动；旧回调（件已出队或封面已被重拍换掉）不写回。抠图按用户裁决延后拆 #471，本 PR 不放抠图假入口。截图基准新增编辑器亮暗 2 张，172 到 174，四件套同步。
- 为什么改：拍歪、背景太多的衣服照片进待确认后只能重拍或将就，裁剪旋转让录入当场修好，服务录入快一环；先草稿后确认避免未确认就改衣橱。
- 影响页面：17 待确认逐件表单与裁剪旋转编辑器。合入不发版，真机手势走查归集中验证清单 #467。
- 谁确认：用户 2026-12-22 裁决第二波 #338 先做裁剪旋转、抠图延后，2026-12-23 批准自有仓库开发。
- 关联 PR：本 PR（Closes #338、Refs #161 与 #471，父项与抠图不关闭）。

## 2026-12-23 单品克隆进草稿（Issue #339）

- 改了什么：单品详情更多菜单新增「复制一件」（真实单品才显，演示件不显），把原品名称（加「（副本）」）、品类、季节、颜色、标签、结构化参数、备注、抠图与全部角度图哈希预填成待确认草稿并直达该件，朋友换照片、改名改色后确认入库成独立新单品；不直接在衣橱生成一模一样的一件。不复制删除状态、穿着记录、喜欢与暂不参与推荐开关。待确认队列记录新增克隆来源、备注、抠图三字段（旧记录照常恢复），同源克隆草稿共用原照片不报重复冲突，换封面照片时抠图清空、参数照片哈希同步新封面。
- 为什么改：同款不同色等相近单品逐件重录要重填全部信息，克隆进草稿只改不同处，录入更快；先草稿后确认避免衣橱里多出一模一样的重复件。
- 影响页面：08 单品详情更多菜单、17 待确认（克隆草稿说明行）。合入不发版，真机走查归集中验证清单。
- 谁确认：用户 2026-12-23 批准自有仓库开发，方向为详情菜单复制一件进草稿。
- 关联 PR：本 PR（Closes #339、Refs #161，父项不关闭）。

## 2026-12-22 试穿单一动态状态区（Issue #438）

- 改了什么：试穿页六处状态并存（状态一行、三步细线、全宽主按钮、底部手动小字、通知行、导入结果行）收敛为一个动态状态与动作区，副标题删除；状态文案全面去后端化（无领取、请求编号、张数日志、AI 生成示意），排队与生成分开显示，已等待从受理时刻起算并按分钟走字；点生成同步乐观反馈正在发送，发送中可取消（落盘后墓碑取消，未落盘回可重试），失败人话原因加再试一次，手动发送收进右上角菜单且失败/未配置时状态区给次动作；完成只在结果落库挂图后自动切上身一次，手动切回不反复拽回；离开页面后进搭配页时有活动单做一次有界刷新，未查看结果在搭配入口亮红点，查看后清除。截图基准新增发送/排队/完成亮暗 6 张，166→172，四件套同步，逐张差异清单见 docs/pr-evidence/438-status-zone-evidence.md。
- 为什么改：真机整圈状态碎片感与后端文案暴露（专题 #435），点生成反馈不即时、完成不自动切、离开后无从发现。裁决口径：红点靠进搭配页一次刷新发现（不冒充后台实时，实时归 #443/#444/#446），手动发送菜单加次动作，已等待受理时刻起算。
- 影响页面：04 试穿、搭配页试穿入口红点。合入不发版，真机整圈与 140% 字体走查归集中验证清单 #467。
- 谁确认：用户 2026-12-22 批准自有仓库开发，裁决按准备包推荐。
- 关联 PR：本 PR（Closes #438、Refs #435，专题待后续片与真机整圈加用户确认才关）。

## 2026-12-22 试穿正式推送切流收口（Issue #444 切片 D）

- 改了什么：纯文档收口，不改代码与默认开关。守望手册新增影子验收（连续至少 3 天且真实单至少 10 单、事件样本至少 20 条，合成单不计入真实单下限、推送延迟 P95 不超过 2 秒、跳号与断线记录、漏单重复以队列核对为准为 0、巡检找回数按日志字段可复核计数、达标才申请切流不达标保持影子重攒窗口）、切流逐项验证、退役判定（切流后连续 7 天真实单至少 10 单且 P95 不超过 2 秒、巡检先发现新单与 patrol_rearm 均为 0、漏单重复 0、无未解释断线才判定，结论写 #435；判定不等于删代码，断线 5 秒降级路径去留另开 PR，60 秒兜底与 1 分钟巡检不退役）与守望侧回滚。operator 手册第 6 节定版部署清单顺序（Supabase 新 RPC 先行、Worker 部署绑定 NOTIFY_DO 与迁移 v2 且 NOTIFY_ENABLED 默认关、LEASE_MS=7200000 过渡、合成整圈验证、开推送进影子、达标切流、续租 SOP 演练后最后调小租约到 600000）与回滚矩阵（推送关开关退轮询、租约调回不回滚代码、Worker 用部署前 version_id 切回、守望停服务退巡检）。workers README 与 INDEX 指针同步。
- 为什么改：切片 A/B/C 已合入但开关默认关、未部署，没有影子验收与切流退役口径就无法安全打开推送；提前生成已取消、事件只推 work_available，#444 正文旧口径修订建议附在本 PR 说明。关闭 #444 的是实现与文档切片，部署、影子、切流、租约调小与退役观察未执行，归 #435 评论跟踪、各自另行批准，不写已达成。
- 影响页面：无界面变化，合入不发版、不部署。
- 谁确认：用户 2026-12-22 批准 #444 正式推送按切片串行实现，切片 A、B、C 合入后推进切片 D。
- 关联 PR：本 PR（Closes #444、Refs #435）。

## 2026-12-22 试穿守望 WebSocket 订阅客户端（Issue #444 切片 C）

- 改了什么：守望进程新增可选 WebSocket 订阅（`scripts/tryon-operator/tryon-notify-client.mjs`，零依赖全局 WebSocket，令牌只走环境变量与升级请求 Authorization 头，不进 URL、日志与状态文件）：连切片 B 的 `GET /v1/operator/notify`，`work_available` 事件触发查队列对账、复用既有原子标记与 hook 唤醒，多触发合并为单在途加一次补查；25 秒 ping、75 秒无 pong 判死，断线 1 秒起指数退避上限 60 秒带抖动，重连健康后立即对账补断线期间的单。开关 `TRYON_WATCH_NOTIFY_ENABLED` 默认关，关时行为与 #443 纯轮询完全一致；开启后影子模式默认开（只记事件序号与延迟、不触发、不降频），切流须显式 `TRYON_WATCH_NOTIFY_SHADOW=0`，切流且订阅健康时兜底轮询降 60 秒，断开立即恢复 5 秒，1 分钟巡检始终独立兜底。状态文件升 v2（v1 原地迁移保留 generation 与确认代次）新增订阅快照字段（状态、事件数、重连数、最后序号与时间，只含计数与时间）。握手失败在全局 WebSocket 下不可分类（401/403/404/429 都是 error/1006），只记类别不猜状态码。App 与 Worker 零改动，未部署：Worker 侧 `NOTIFY_ENABLED` 与守望侧开关都打开推送才生效，影子对照与切流退役判定属切片 D。
- 为什么改：切片 B 枢纽已合入但无人订阅，生成侧发现仍靠 5 秒轮询；本片补上订阅端，事件只作唤醒信号、队列仍是真相，丢事件靠重连对账与兜底巡检收敛，推送故障不劣于止血形态。
- 影响页面：无界面变化，合入不发版。手册 docs/TRYON-WATCH-RUNBOOK.md 正式推送节回填，systemd 单元注释同步，CI 既有 operator 测试步加新测试文件。
- 谁确认：用户 2026-12-22 批准 #444 正式推送按切片串行实现，切片 A、B 合入后推进切片 C。
- 关联 PR：本 PR（Refs #444、Refs #435，后续切片 D 切流收口完成才关 #444）。

## 2026-12-22 试穿有活推送枢纽（Issue #444 切片 B）

- 改了什么：Worker 新增独立通知 Durable Object `TryonNotifyDO`（绑定 `NOTIFY_DO`，与存储绑定 `QUEUE_DO` 严格分开、绝不复用）和 WebSocket 端点 `GET /v1/operator/notify`，只接受领取作用域或主操作令牌（只读、结果作用域与 App 令牌 403）。只推一种事件 `work_available`，载荷只有 `type/seq/sentAt`，不带请求 id 与业务字段；触发点只有建单成功落库后与领取租约回收回队后，领取、结果就绪、失败、取消、领取耗尽转 `failed` 不推，熔断时回队不发唤醒。开关 `NOTIFY_ENABLED` 默认关：关时端点 404 且不发事件，行为与推送前一致，也是回滚手段；开关开但绑定缺失端点 503。连接上限 4，心跳 ping/pong，广播失败不回滚建单与回队。App 零改动，Worker 未部署，部署需另行批准并新增 DO 绑定与迁移（示例配置迁移 tag v2）。
- 为什么改：本地 5 秒轮询是止血形态，正式形态是 Worker 经 DO WebSocket 秒级唤醒生成侧、低频巡检兜底（#444）；事件只作唤醒信号，守望收到后查队列对账再领取，丢事件靠对账收敛。提前生成已取消，事件范围按准备包收窄为只推 work_available，不推领取与结果就绪（App 完成发现归 #446）。
- 影响页面：无界面变化，合入不发版。契约 docs/TRYON-SEMI-AUTO-QUEUE.md 新增 5.6，workers README 与两份 runbook 同步。
- 谁确认：用户 2026-12-22 批准 #444 正式推送按切片串行实现，切片 A 合入后推进切片 B。
- 关联 PR：本 PR（Refs #444、Refs #435，后续切片 C 守望订阅、D 切流收口完成才关 #444）。

## 2026-12-22 试穿 claim 租约硬化（Issue #444 切片 A）

- 改了什么：领取租约默认 2 小时改 10 分钟可续租（`LEASE_MS` 配置，部署过渡可保持 7200000）；新增 `POST /v1/operator/claim-next` 原子领取最旧排队请求（空队列 204）与 `POST /v1/operator/requests/:id/renew` 续租端点；领取次数上限默认 3 次（`MAX_ATTEMPTS` 配置），达上限后租约到期或仍在排队转 `failed` 删输入照片，App 显示「生成多次未完成，请重试」。三套 store 与 Supabase RPC 同语义，operator CLI 加 `claim-next` / `renew` 命令。App 零改动，Worker 未部署，部署需另行批准并先应用 Supabase schema 新 RPC。
- 为什么改：正式推送（#444）前先硬化领取：生成约 1 分钟，2 小时租约让领取者崩溃后单卡 2 小时；无续租、无领取上限、无原子 claim-next，推送再快也救不回。提前生成已取消，事件只推 work_available（后续切片）。
- 影响页面：无界面变化，合入不发版。
- 谁确认：用户 2026-12-22 批准 #444 正式推送按切片串行实现。
- 关联 PR：本 PR（Refs #444、Refs #435，后续切片 B/C/D 完成才关 #444）。

## 2026-12-22 试穿本地守望止血（Issue #443）

- 改了什么：新增 tryon-watch 守望脚本、hook 模板、systemd 单元与运行手册；5 秒查既有 operator 队列、原子标记去重、启动补查、1 分钟巡检兜底；CI 接守望自测。不改 App/Worker、不新增公开端点。
- 为什么改：真机整圈发现靠追问，生成本身不到 1 分钟；先压发现延迟，正式推送另片。
- 影响页面：无，合入不发版。
- 谁确认：用户 2026-12-22 批准本仓库开发。
- 关联 PR：本 PR（Closes #443，Refs #435）。

## 2026-12-22 CI 度量与调度 PR D（Issue #454）

- 改了什么：新增 ci-metrics.py 度量脚本，Detect job pip 缓存。
- 为什么改：调度优化按实测耗时，不凭感觉。
- 影响页面：无，合入不发版。
- 谁确认：用户 2026-12-22 批准专项顺序。
- 关联 PR：本 PR（Refs #454）。

## 2026-12-22 截图增量映射（Issue #454）

- 改了什么：新增 affected-screenshots.py 与自测，改动文件映射页面分组，共享层回退全量；CI 接自测。
- 为什么改：用户批准提效项，中间轮次只跑子集，全量留合入前。
- 影响页面：无，合入不发版。
- 谁确认：用户 2026-12-22 批准。
- 关联 PR：本 PR（Refs #454）。

## 2026-12-22 终审前自查清单与两段终审（Issue #454）

- 改了什么：新增 docs/SELF-CHECK-CHECKLIST.md 并入 docs/INDEX.md 协作流程段，沉淀四类自查与两段终审；bootstrap 定义为维护者本地工具建会话（不入仓）。
- 为什么改：用户批准新增提效项，终审 P1 多为可自查类型。
- 影响页面：无，合入不发版。
- 谁确认：用户 2026-12-22 批准。
- 关联 PR：本 PR（Refs #454）。

## 2026-12-22 统一录截图工作流（Issue #451）

- 改了什么：新增 record-screenshots.yml（仅 main workflow_dispatch、固定目标 SHA、只读权限、并发互斥、artifact 14 天、逐图差异报告）、scripts/record-report.py、pr-link-check workflow-hygiene 步拦截临时工作流。
- 为什么改：现造临时工作流堆出 17 个工作流 196 分支，根治无统一入口。
- 影响页面：无界面变化，合入不发版。未验证：合入后正式 dispatch 单页+全量实跑，验证成功才关 #451。
- 谁确认：用户 2026-12-22 批准流水线门禁专项顺序。
- 关联 PR：本 PR（Refs #451，验证后关闭）。

## 2026-12-22 生成物一键同步 PR B（Issue #454）

- 改了什么：新增 scripts/sync-artifacts.py 与自测，一条命令同步 baseline manifest 并校验四件套计数，local 指纹过期默认拦截、显式 flag 才刷新且保留 captured_at；CI 截图 job 接自测。
- 为什么改：生成物未同步是 CI 红主因，改一处漏三处靠人记不可靠。
- 影响页面：无界面变化，合入不发版。
- 谁确认：用户 2026-12-22 18:29 批准流水线门禁专项顺序。
- 关联 PR：本 PR（Refs #454，不关闭）。

## 2026-12-22 本地预检门禁 PR A（Issue #454）

- 改了什么：新增 scripts/preflight.py（Layer 0 四件套/尺寸/指纹/整屏对比/脚本语法，--with-gradle 追加 Lint 与目标测试，receipt 绑 head/base/profile/脚本哈希）、scripts/test-preflight.py 自测、scripts/compliance-audit.py 合规审计（开放 PR 预检锚点未绑当前 head 即 BLOCKED 禁止合入）、.githooks/pre-push 与 docs/PREFLIGHT.md。
- 为什么改：最近 60 轮 CI 14 轮失败多为生成物未同步与断言未更新，本地秒级拦截比远程约 8 分钟一轮快；用户 2026-12-22 批准流水线门禁专项先于试穿阶段 B。
- 影响页面：无界面变化。合入不发版。未验证：--with-gradle 在 tona 首跑耗时（本 PR 记录）、合规审计接 CI 必需检查（后续串行小 PR）。
- 谁确认：用户 2026-12-22 18:29 批准改顺序先做流水线门禁。
- 关联 PR：本 PR（Refs #454，不关闭；PR B/C/D 后续）。

## 2026-12-22 令牌收敛第三步末片删档收官（Issue #425，Refs #329 #328）

- 改了什么：删除 Radius.cardMedium=14dp 与 Typography.bodySmall=14sp 两档（片 A-D 已把 124 处调用全部收敛/取档，无调用处残留），TokenTest 同步删断言，DesignTokens.kt 与 docs 副本、docs/DESIGN-TOKENS.md 同步。复跑 scan330 与裸值扫描：主题目录外 14dp/fontSize=14/lineHeight=14 裸值归零；主题内仅保留语义令牌 labelLine 行高 14sp、headerSecondarySubtitle 行高 14sp、Header.secondarySubtitleGap 14dp（第二步保留登记，不删）。166 张截图基准全量重录逐张差异核对（预期零变化，删档无调用），四件套 166 一致；local-screenshots 指纹单字段刷新。
- 为什么改：用户 2026-12-22 裁决三步 1.0 前做完，末片删档收官，用户确认后才关 #425。
- 影响页面：无界面变化预期（删未调用令牌），亮暗一级页与 140% 字体截图走查。合入不发版。未验证：荣耀真机整圈（录入→推荐→试穿→记录）留用户确认，确认前不关 #425。
- 谁确认：用户 2026-12-22 裁决三步走与映射锁定切分。
- 关联 PR：本 PR（Refs #425，不关闭）。

## 2026-12-22 令牌收敛第三步片 D 设置（Issue #425，Refs #329 #328）

- 改了什么：按第二步锁定映射片 D 逐处替换 15 处：设置二级/共享/试穿配置 4 文件内圆角 14dp 收敛到 Radius.cardSmall 16dp 或 Radius.smallSurface 12dp、间距 14dp 收敛到 Spacing.contentGap 16dp 或 Spacing.cardGap 12dp、fontSize=14 收敛到 15sp body SemiBold、lineHeight=14 同值取 Typography.labelLine。截图基准只重录预期变化张，四件套 166 一致，证据清单入 docs/pr-evidence/425-slice-d-evidence.md。
- 为什么改：用户 2026-12-22 裁决三步 1.0 前做完，映射锁定切分，片 0/A/B/C 已合入。
- 影响页面：设置二级页与试穿配置卡松紧微调。合入不发版。未验证：荣耀真机整圈、140% 字体真机、末片删档。
- 谁确认：用户 2026-12-22 裁决与映射锁定。
- 关联 PR：本 PR（Refs #425，不关闭）。

## 2026-12-22 令牌收敛第三步片 C 今日衣橱详情风格（Issue #425，Refs #329 #328）

- 改了什么：按第二步锁定映射片 C 逐处替换 25 处：今日/洗牌/衣橱/详情/风格 5 文件内圆角 14dp 收敛到 Radius.cardSmall 16dp 或 Radius.smallSurface 12dp、间距 14dp 收敛到 Spacing.contentGap 16dp 或 Spacing.cardGap 12dp、图标 14dp 到 Size.iconSmall 16dp、lineHeight=14 裸 copy 同值取 Typography.labelLine。今日页在 local-screenshots 指纹输入内，指纹字段同步刷新、整屏图不重截（像素变化由 Roborazzi 基准逐张清单证明）。截图基准只重录预期变化张，四件套 166 一致。
- 为什么改：用户 2026-12-22 裁决三步 1.0 前做完，映射锁定切分，片 0/A/B 已合入。
- 影响页面：今日、洗牌、衣橱、单品详情、风格页松紧微调，361dp 截图逐张核对。合入不发版。未验证：荣耀真机整圈、140% 字体真机、片 D 与末片删档。
- 谁确认：用户 2026-12-22 裁决与映射锁定。
- 关联 PR：本 PR（Refs #425，不关闭）。

## 2026-12-22 令牌收敛第三步片 B 搭配试穿（Issue #425，Refs #329 #328）

- 改了什么：按第二步锁定映射片 B 逐处替换 34 处：搭配/定版/选择/锁定抽屉/我的搭配/试穿 7 文件内圆角 14dp 收敛到 Radius.cardSmall 16dp 或 Radius.smallSurface 12dp、间距 14dp 收敛到 Spacing.contentGap 16dp 或 Spacing.cardGap 12dp、fontSize=14 收敛到 15sp body SemiBold 或 13sp caption、lineHeight=14 裸 copy 同值取 Typography.labelLine。截图基准按逐张差异清单只重录预期变化张，四件套 166 一致。
- 为什么改：用户 2026-12-22 裁决令牌收敛三步 1.0 前做完，第二步映射锁定逐处目标与切分，片 0 与片 A 已合入。
- 影响页面：搭配、定版、单品选择、锁定抽屉、我的搭配、试穿页松紧与字号微调，361dp 截图逐张核对。合入不发版。未验证：荣耀真机整圈、140% 字体真机、片 C-D 与末片删档。
- 谁确认：用户 2026-12-22 裁决三步走与映射锁定切分。
- 关联 PR：本 PR（Refs #425，不关闭）。

## 2026-12-22 令牌收敛第三步片 A 录入待确认（Issue #425，Refs #329 #328）

- 改了什么：按第二步锁定映射片 A 逐处替换 50 处（S2 编号见 PR 描述）：录入/编辑/待确认/导入/标签 8 文件内圆角 14dp 收敛到 Radius.cardSmall 16dp 或 Radius.smallSurface 12dp、间距 14dp 收敛到 Spacing.contentGap 16dp 或 Spacing.cardGap 12dp、图标本体 14dp 到 Size.iconSmall 16dp、lineHeight=14 裸 copy 同值取 Typography.labelLine。截图基准按逐张差异清单只重录预期变化张，四件套 166 一致。
- 为什么改：用户 2026-12-22 裁决令牌收敛三步 1.0 前做完，第二步映射锁定逐处目标与文件互斥切分，片 0 令牌已先行（PR #430）。
- 影响页面：录入、编辑、拍照导入、待确认、Muse 导入、标签参数页松紧微调（圆角/间距 ±2dp、图标 +2dp），361dp 截图基准逐张核对。合入不发版。未验证：荣耀真机整圈、140% 字体真机、片 B-D 与末片删档未做。
- 谁确认：用户 2026-12-22 裁决三步走与映射锁定切分。
- 关联 PR：本 PR（Refs #425，不关闭，用户确认后才关）。

## 2026-12-22 令牌收敛第三步片 0 令牌先行（Issue #425，Refs #329 #328）

- 改了什么：按第二步锁定映射（PR #427，docs/pr-evidence/token-audit/measure/mapping-14-20261222.md）先行令牌：新增 Typography.labelLine 语义档（11sp/行高 14sp 无衬线 Normal，同值承接 22 处 lineHeight=14 裸 copy，不改 label 本体）；12dp 圆角档由 Radius.searchField 正名为 Radius.smallSurface 小面档（同值 12dp，同步 ItemSelectorScreen 与 WardrobeScreen 两处搜索框引用）；新增 Spacing.contentGap=16dp 内容间隔档与 Size.iconSmall=16dp 图标小档（14dp 间距/图标收敛目标档）。DesignTokens.kt 与 docs 副本、docs/DESIGN-TOKENS.md 同步，TokenTest 新增断言。本片只加档与正名，不替换任何页面 14 档调用处（124 处逐片在片 A-D），不改任何现行数值，界面零像素差异预期，截图基准 166 张不重录、四件套不动；local-screenshots 指纹如因令牌定义过期只刷新指纹字段、图片不重截。
- 为什么改：用户 2026-12-22 裁决令牌收敛三步 1.0 前做完，第二步映射锁定 124 处逐处目标（收敛改值 102、同值取档 22）与切分（片 0 令牌先行、片 A-D 页面组、末片删档）。先有目标令牌，页面片才能逐处取档不写裸值；12dp 现只有 searchField 一名，照片格/小控件套搜索语义错位（映射 M-05），正名小面档。
- 影响页面：无界面变化（两处引用同值改名）。保留登记：Header.secondarySubtitleGap=14dp 与 headerSecondarySubtitle 行高 14sp 是语义定版令牌，第三步删 cardMedium/bodySmall 不删这两处。合入不发版。未验证：片 A-D 替换与末片删档未做、荣耀真机整圈留末片后用户确认、140% 字体与 361dp 逐片验证。
- 谁确认：用户 2026-12-22 裁决三步走与第二步映射锁定切分，片 0 命名按映射登记（labelLine、小面档、Spacing 16 档、图标小档）。
- 关联 PR：本 PR（Refs #425，不关闭，用户确认后才关）。

## 2026-12-22 令牌补 14dp/14sp 档零差异（Issue #425 三步第一步，Refs #328）

- 改了什么：令牌系统新增 Radius.cardMedium=14dp 与 Typography.bodySmall=14sp（无衬线 Normal，无定版行高），DesignTokens.kt 与 docs 副本、docs/DESIGN-TOKENS.md 同步；TokenTest 新增同值断言。本步只补档，不替换任何调用处，不改任何现行数值，不改 Theme.kt 的 Material bodySmall 槽位映射（仍为 caption 13sp），截图基准 166 张不重录、四件套不动。
- 为什么改：用户 2026-12-22 10:14 裁决令牌收敛三步 1.0 前做完，第一步按左案补档。开工复跑 scan330.py（main 8c47fdc1）：圆角裸值 14dp 共 49 处/15 文件，fontSize=14 共 9 处/3 文件，lineHeight=14 共 22 处（本步不动）。先补档让后续完整测量梳理与完整替换有令牌可取。
- 影响页面：无界面变化，零像素差异预期由截图测试与 replay 证明。合入不发版。未验证：真机整圈（无界面变化，第三步替换时验）、第二步测量梳理与第三步替换未做。
- 谁确认：用户 2026-12-22 10:14 裁决三步走，第一步补 14 档零差异，命名沿 #424 登记左案 cardMedium/bodySmall。
- 关联 PR：本 PR（Refs #425、Refs #328，不关闭）。

## 2026-12-22 隐私页体验日志（Issue #156 B）

- 改了什么：隐私与数据页新增体验日志展开区，默认关，首次开启先看说明确认，开启关闭、条数查看、导出 JSON 经系统分享、清除日志开关不变；清空全部数据连带清体验日志并关开关，确认文案补体验日志。截图基准新增隐私体验日志亮暗 2 张共 166 张，四件套同步。
- 为什么改：朋友知情同意后才能开，日志能看能导出能清，不藏在后台。
- 影响页面：29 隐私与数据新增体验日志行。合入不发版。未验证：真机导出分享选择器、朋友知情同意、140% 字体、TalkBack 实机播报。
- 谁确认：用户 2026-12-22 批准 #156 三片串行默认关；方案文档定版隐私页位置与清除语义。
- 关联 PR：本 PR（Closes #156）。

## 2026-12-22 本地埋点业务接线（Issue #156 A2）

- 改了什么：MainActivity 创建日志器注入宿主，冷启动清理保留期并记会话开始；录入开始完成失败、穿了确认、收藏喜欢切换在业务成功后发事件，演示会话不记录，埋点失败不影响业务。推荐展示操作、锁定替换、试穿、搜索筛选与诊断事件延后，隐私页查看导出清除在 B 片。默认关时零写入行为与此前一致，无界面改动截图基准不动。
- 为什么改：先把闭环主干事件接上，开关打开后能看录入与穿了转化。
- 影响页面：无界面变化。合入不发版。未验证：真机开启后事件落表整圈、朋友知情同意。
- 谁确认：用户 2026-12-22 批准 #156 三片串行；codex 经 AxonHub（Wangmin 禁用）协调讨论裁决成功后发、演示不记、诊断延后。
- 关联 PR：本 PR（Refs #156，B 片完成才关闭）。

## 2026-12-22 本地埋点存储与白名单（Issue #156 A1）

- 改了什么：新增独立埋点库 wenwen-analytics.db 单表与核心衣橱库物理分开，事件枚举加属性白名单只记枚举计数时长布尔，不记照片名称搜索词单品搭配 id 与设备标识；开关独立偏好默认关，关着零写入不建库不生成会话号；保留 30 天且上限 5000 条冷启动与插入后清理；导出 JSON 序列化与清除接口；系统备份与设备迁移排除埋点库及开关偏好。A1 不接业务调用点不改界面，接线在 A2，隐私页在 B。
- 为什么改：闭环卡点要靠数据定位，但照片敏感，只存本机默认关朋友知情才开。
- 影响页面：无界面变化，截图基准不动。合入不发版。未验证：真机系统备份排除实际行为、包体增量实测、朋友知情同意。
- 谁确认：用户 2026-12-22 批准 #156 排 #337 后切 A1 A2 B 三片纯本地默认关；codex 经 AxonHub（Wangmin 禁用）协调讨论裁决独立库与白名单。
- 关联 PR：本 PR（Refs #156，B 片完成才关闭）。

## 2026-12-22 近似图录入提示（Issue #337 片 2）

- 改了什么：录入导入落盘后新图与已有单品缩略图现算 pHash 比对，近似时录入页逐件提示可能和衣橱里的某件是同一件，朋友选继续录入或移除这张；继续生成新单品不覆盖旧件，移除只删待录入这一件。完全相同复用三档图口径不变。近似提示随草稿持久化，草稿格式升 13 字段旧格式照常恢复。截图基准新增录入近似提示亮暗 2 张共 164 张，四件套同步。
- 为什么改：录重了事后很难发现，录入当下提醒一句最省事，又不替朋友做合并决定。
- 影响页面：16 录入过程新增近似提示卡与继续移除两按钮。合入不发版。未验证：真机近似命中整圈、阈值真实样本误报漏报、140% 字体、TalkBack 实机播报。
- 谁确认：用户 2026-12-22 批准串行队列推进 #337；codex 经 AxonHub（Wangmin 禁用）协调讨论裁决行内提示不阻塞批量。
- 关联 PR：本 PR（Closes #337）。

## 2026-12-22 近似图感知哈希判定（Issue #337 片 1）

- 改了什么：新增 pHash 纯逻辑，32x32 灰度 DCT 低频 8x8 与低频均值比较得 64 位哈希，汉明距离不大于 6 判近似候选；Android 侧降采样解码按拍摄方向转正后算哈希，已有照片文件同口径现算，不落库新字段。完全相同仍以源字节 SHA-256 判定并复用三档图，pHash 只作疑似相近提示，不自动去重不自动合并不覆盖旧单品。录入提示 UI 在片 2。
- 为什么改：同一件衣服重拍或压缩过的照片字节不同，现有精确去重认不出来，朋友容易录重。
- 影响页面：本片无界面变化，截图基准不动。合入不发版。未验证：阈值 6 为起始经验值，真实衣物样本误报漏报未校准；真机采样方向与三档图一致性。
- 谁确认：用户 2026-12-22 批准串行队列推进 #337 切判定与 UI 两片；codex 经 AxonHub（Wangmin 禁用）协调讨论裁决算法阈值与存量现算不落库。
- 关联 PR：本 PR（Refs #337，片 2 完成才关闭）。

## 2026-12-22 软禁字段按品类隐藏与已有值告警（Issue #349 D2）

- 改了什么：编辑参数按 MUSE-IMPORT-SPEC 参数适用表补齐软禁字段适用品类，厚度与保暖度对包和其他默认隐藏，可内搭可外搭只露上衣连衣裙外套，需要腰线只露上衣下装连衣裙。无值软禁字段显示全部时也不露；已有软禁值不静默丢弃，更多参数里露行标通常不适用于该品类加请核对，折叠计数同步，朋友可改可清。适合鞋型只存不编辑，鞋与其他品类已有值露行告警并给清除入口。软禁不整包拒绝、不约束手填、不拦截已有值，硬禁 12 字段口径不变。
- 为什么改：包上露保暖度这类不适用字段只会添乱，已有值又不能悄悄藏起来让朋友找不到。
- 影响页面：待确认与编辑的参数区。演示与基准品类为服装类时零漂移，截图基准不动。合入不发版。未验证：真机包类单品编辑整圈、140% 字体告警行、TalkBack 实机播报。
- 谁确认：用户 2026-12-21 裁决软禁口径，2026-12-22 批准串行队列推进 #349；codex 经 AxonHub（Wangmin 禁用）协调讨论核对矩阵缺口五组与告警文案。
- 关联 PR：本 PR（Closes #349）。

## 2026-12-22 单品暂不参与推荐开关（Issue #342）

- 改了什么：单品新增暂不参与推荐开关，详情页核心表格下方一行开关加一句说明，切换即持久化回写；打开后今日推荐与洗牌都不选它，衣橱里仍保留。宿主把开关打开的单品喂入 #341 预筛 excludedItemIds，候选数与缺项判定按可参与口径，洗牌候选池同样排除。Room 升 v7 加列默认参与，旧单品照常推荐；备份 JSON 带可选字段，旧备份缺省参与。编辑页不重复放入口，不复活单品状态四态，不改已有搭配内容。
- 为什么改：有的衣服暂时不想被推荐，朋友自己一键关掉，不用删单品。
- 影响页面：08 单品详情新增开关行，详情亮暗基准更新；01 今日与洗牌只排除禁推件，演示套不变。合入不发版。未验证：真机开关切换后今日页即时刷新整圈、140% 字体开关行、TalkBack 实机播报。
- 谁确认：用户 2026-12-22 批准串行队列 #341 后继续 #342；codex 经 AxonHub（Wangmin 禁用）协调讨论裁决字段命名、详情唯一入口、备份可选字段。
- 关联 PR：本 PR（Closes #342）。

## 2026-12-22 推荐预筛与透明来源（Issue #341）

- 改了什么：推荐预筛统一排除已删除与禁推单品，禁推集合由请求 excludedItemIds 传入，#342 开关后续喂入同一集合；锁定件被删或禁推时不凑套、不替换锁定件。来源新增缓存档，降级链固定 AI 超时失败或结果不合法先用上次推荐缓存、缓存过同一校验并标缓存来源、再回本地规则；AI 与缓存结果都统一校验并标来源。今日页真实推荐理由行末尾带来源标签（AI 推荐、沿用上次推荐、按衣橱规则推荐），总长不超一句理由上限，不展示分数次数利用率。不改排序规则，推荐参考系未批准前不扩规则。
- 为什么改：推荐准先要边界清楚，坏件与禁推件不进候选，AI 不可用时有可判定来源的降级，朋友能看懂这套从哪来。
- 影响页面：01 今日真实推荐理由行带来源标签，演示套理由不变，截图基准不动。合入不发版。未验证：真 AI 与真实缓存存储接入（本片只定接口与降级边界）、真机理由行长文案截断。
- 谁确认：用户 2026-12-22 批准串行队列 #336 后继续 #341 只做预筛来源降级边界；codex 经 AxonHub（Wangmin 禁用）协调讨论裁决禁推优先于锁定、缓存同校验、来源标签进现有理由行、不改排序。
- 关联 PR：本 PR（Closes #341）。

## 2026-12-22 照片质检接进录入入口（Issue #336 第二片）

- 改了什么：录入三入口（连拍与相册批量识别、手动添加、待确认换照片）统一先质检再落盘，原图字节只读一次。硬拦截（解码失败、太小）在落盘和识别之前挡下，逐件明示原因，批量不阻塞其他件；硬拦截件不进只重试失败件集合、不给手动填入口，只能移除换图，待确认换照片硬拦截保留原照片。软提示（过暗过亮、可能模糊）不阻塞识别与手动填，录入页逐件显示提示卡，朋友可以继续确认也可以移除换图，警告随录入草稿持久化，旧草稿格式兼容恢复。编辑已有单品换照片不在录入识别范围，本片不动。截图基准新增录入质检软提示与待确认质检提示亮暗 4 张，158 增至 162，四件套（catalog、manifest、CI replay 计数、FREEZE）同 PR 同步。
- 为什么改：第一片判定逻辑合入后坏图仍能进识别，朋友不知道结果为什么不可靠；接进入口后坏图识别前拦截、原因明示，软问题自己决定继续还是换图，服务录入快与推荐准。
- 影响页面：16 录入衣服（质检提示卡、硬拦截卡、失败重试口径）、17 待确认换照片失败明示、手动添加提示。合入不发版。未验证：荣耀与一加真机真实照片提示与换图整圈、140% 字体、TalkBack 实机播报。
- 谁确认：用户 2026-12-22 批准串行队列队首 #336 切两片推进；codex 经 AxonHub（Wangmin 禁用）协调讨论裁决软提示不弹窗阻塞、硬拦截不进重试集合、草稿追加字段兼容、新增专用警告截图基准。
- 关联 PR：本 PR（Closes #336，第二片）。

## 2026-12-22 照片质检前置判定规则（Issue #336 第一片）

- 改了什么：录入识别前新增照片质检判定纯逻辑与 Android 采样解码（data/photo/PhotoQuality.kt、AndroidPhotoQuality.kt），本片不接界面。判定四类：解码失败、转正后短边小于 256 像素为硬拦截，识别前挡下并明示换图；平均亮度低于 35 过暗或高于 235 过亮、灰度长边约 128 像素采样下 Laplacian 方差低于 12 可能模糊为软提示，可以继续也可以换图。质检只判照片本身，不判衣服，不当 AI 识别结果，不自动删图，不展示分数。采样只降采样解小图，不写文件，不动三档落盘、哈希去重与原子写。单测覆盖四类失败、边界与真解码采样。
- 为什么改：坏图进识别只会得到不可靠结果，朋友还不知道原因；识别前先明示原因，硬问题换图、软问题自己决定，减少无效录入。黑色衣服、纯色布料、夜景可能触发软提示，所以亮度与模糊永不拦截，阈值取保守值，真机样本后续校准。
- 影响页面：本片无界面变化，截图基准不动；第二片把提示接进录入入口，硬拦截显示原因与换图，软提示显示继续与换图，批量逐张标记不阻塞整批。合入不发版。未验证：荣耀与一加真机真实照片阈值误报率、140% 字体与 TalkBack（第二片）。
- 谁确认：用户 2026-12-22 批准今晚串行队列队首推进 #336 并切判定、界面两片；codex 经 AxonHub（Wangmin 禁用）协调讨论裁决硬软分档、纯逻辑放 data.photo、采样不重复解码大图。
- 关联 PR：本 PR（Refs #336，第一片）。

## 2026-12-21 更新日志改二级页独立滚动（Issue #400 方案 A）

- 改了什么：应用更新页点更新日志不再页内展开全文，改进入独立二级页 UpdateChangelog 独立滚动。更新页只留当前版本、更新渠道、更新源、更新日志入口、状态文案与底部悬浮主按钮；二级页标题更新日志、副题标所属版本，正文全文回退摘要再回退空占位三态沿用原文案，无底栏、无悬浮按钮、末行完整可见留安全区，返回按钮与系统手势回更新页且渠道、源、检查阶段、缓存标签保留不重新检查。自动检查发现新版时停在日志页不弹更新弹窗，与停在更新页同口径。进程恢复日志内容由本机缓存回填，无缓存空占位，不承诺恢复进行中检查阶段与缓存时间标签。检查、下载、校验、安装、渠道与源切换、缓存读写、更新弹窗、签名校验全部不动，不新增字段与数据结构。规范同步 docs/UPDATE-CHANNEL.md 用户体验节、docs/FLOW-DESIGN-SPEC.md 24 应用更新、docs/ELEMENT-CONTRACT-361x800.md 新增 24b 契约；截图基准新增 update-changelog 亮暗 2 张，156 增至 158，四件套（catalog、manifest、CI replay 计数、FREEZE）同 PR 同步。
- 为什么改：用户 2026-12-21 真机（0.1.0-test.34）点开日志后全文摊在卡片下方同页滚动，底部悬浮胶囊主按钮滚动途中压住日志文字，层级混杂且可读性差；加大底部留白解决不了滚动途中遮挡。用户选定方案 A 二级页独立滚动，推翻 Issue #230 页内展开呈现口径，数据口径不变。
- 影响页面：24 应用更新页（只留入口）、新增 24b 更新日志二级页。合入不发版，三项（#401 界面统一、#402 试穿配置导入、#400 本项）齐后统一走查、双机验收、发版报批等用户批准。未验证：荣耀与一加真机长日志滚动与返回、140% 字体、TalkBack 实机遍历。
- 谁确认：用户 2026-12-21 选方案 A 并定串行顺序 #401 到 #402 到 #400；codex 经 AxonHub（Wangmin 禁用）方案评审裁决独立路由、副题标版本、正文不用 liveRegion、进程恢复口径限定。
- 关联 PR：本 PR（Closes #400）。

## 2026-12-21 试穿配置文件导入与连通性三步（Issue #402）

- 改了什么：试穿队列配置从手填长令牌改为 `.wenwen-tryon` 配置文件导入，手动填写保留兜底。文件 JSON 九字段，Ed25519 签名（规范化行格式，App 内置公钥按 key_id 选钥，首把 `tryon-config-2026-12-a`，私钥 Marley 侧仓外保管不进 App、仓库、聊天、备份，与更新签名钥分开）；import_deadline 签发后 72 小时导入窗、expires_at 90 天有效期、到期前 7 天提醒不阻断、到期暂停新建退手动且轮询取消 ack 不阻断，时间跨度 App 严格封顶。入口隐私与数据唯一，试穿页未配置或过期只直达；导入暂存自动连通性三步（地址可达、令牌有效、队列健康）全绿才原子替换旧配置，失败分类人话文案明示当前配置没有被替换并给重试与手动出口，确认弹窗写明替换当前配置、令牌只显尾号；同意单独不随导入、开关不绕全文；手动保存不继承导入元数据、切手动须重输令牌；扫码与深度链接不做。Worker 新增只读 GET /v1/health（APP 角色、不登记设备不建单不写同意、熔断或每日额度用完粗粒度 503、IP 加令牌哈希限流 30 次每分钟、四套存储只读额度查询），PR 只含代码不部署，部署等用户批准集中预批。系统备份两份规则与应用内备份排除整个 tryon-semi-auto/。规范细则登记 docs/TRYON-SEMI-AUTO-QUEUE.md 第 14 节，Worker README 接口表同步。
- 为什么改：手填长令牌对朋友不友好、易填错，也容易经聊天明文传递；无签名文件挡不住假队列地址骗照片，确认页展示域名不可靠，必须签名；三步全绿才替换避免半替换把可用旧配置弄丢。用户 2026-12-21 批准方案并确认四屏效果图，codex 经 AxonHub（Wangmin 禁用）讨论裁决行格式签名串、严格时间封顶、原子写修复、404 服务版本不支持分类、health 只读额度与 30 次限流、试穿页直达不加按钮。
- 影响页面：隐私与数据页试穿队列区四态（未配置、确认导入、已配置加三步、导入失败）亮暗截图，试穿页未配置与过期直达及 7 天提醒，同意、人物照与缓存行不变。合入不发版，新 test 版等用户批准，荣耀先验导入整圈再给一加；Worker health 部署另行批准，未部署前导入三步会对旧服务报服务版本不支持。未验证：荣耀与一加导入整圈、电信直连 workers.dev、真实 Worker health 与限流、配置文件真实交付删除原件。
- 谁确认：用户 2026-12-21 批准导入方案与四屏定版（Issue #402 正文与定版补充评论），串行队首在 PR #399 合入后推进。
- 关联 PR：本 PR（Closes #402）。

## 2026-12-21 私有顶栏迁入二级共享件（Issue #401 方案 C，第四片 3b）

- 改了什么：洗牌、风格、试穿、录入、单品详情导航栏迁入 WenwenSecondaryHeader（顶距 8、边距 16、标题 17/22 居中、顶栏 52、副题 10.5/14、副题后距 14、返回 44/22）；试穿与录入更多菜单、详情更多按钮保留在动作槽；组件新增 parentMargin 参数按各页内容边距扩缩使 Header 边距恒 16，副题可空（详情无副题）。元素契约录入与详情 Header 行及详情内容坐标同步新值（详情无副题不留后距，大图卡 y52）。登记保留：MyOutfits 左对齐 28sp 分段页特例、单品详情 26sp 商品名内容标题、抽屉与 Sheet 标题。审计清单闭合，手写值清零。截图基准逐张确认，清单附 PR。
- 为什么改：私有顶栏字号顶距边距各异，方案 C 最后一片。
- 影响页面：洗牌、我的风格、虚拟试穿、录入衣服、单品详情。合入不发版，#401 关闭。未验证：真机抽样、140%、TalkBack 实机；试穿页与 #402 冻结分支同文件，#402 变基重点复核。
- 谁确认：用户 2026-12-21 选方案 C 与串行顺序。
- 关联 PR：本 PR（Closes #401，第四片 3b）。

## 2026-12-21 二级 Header 三套合并（Issue #401 方案 C，第三片 3a）

- 改了什么：FlowHeader、SelectorHeader、SettingsDetailScaffold 内嵌栏三套合并为 WenwenSecondaryHeader 一套，顶距 8、边距 16、标题 headerSecondaryTitle 17/22sp 衬线 SemiBold 相对整页居中、标题行 44、顶栏总高 52、副题 headerSecondarySubtitle 10.5/14sp 居中不计入 52、副题到内容统一 14、返回热区 44 图标 22、TalkBack 顺序返回标题副题右侧动作、右侧动作与演示徽标槽缺省不占位、140% 最小高长高。迁入连拍、待确认、编辑脚手架、换一件选择器、洗牌锁定抽屉、设置二级七页；内容边距保留 20 登记有意差异，返回箭头与内容左缘差 4。内容顺移：流程与选择器页 -12、待确认 0、设置二级 -22dp。删除无生产调用的 WenwenTitleBar，共享组件展示页换二级组件。体验走查清单新增 8.4 跨页一致性检查并实跑附证据。截图基准逐张确认刷新，清单附 PR。
- 为什么改：二级三套重复实现且顶距边距字号不一致，用户 2026-12-21 选方案 C 分层混合，令牌与一级片已先行。
- 影响页面：连拍、待确认、编辑三页、换一件、洗牌锁定、设置二级七页、共享组件展示。合入不发版。未验证：荣耀与一加真机二级抽样、140% 真机字号、TalkBack 实机播报。
- 谁确认：用户 2026-12-21 选方案 C；codex 协调裁决副题后距 14、内容边保留登记、第三片拆 3a/3b。
- 关联 PR：本 PR（Refs #401，第三片 3a）。

## 2026-12-21 一级共享 Header 与天气图标第三组（Issue #401 方案 C，第二片）

- 改了什么：四根页迁入一级共享 Header 组件 WenwenPrimaryHeader，顶距 8、边距 16、标题 headerPrimaryTitle 24/30sp 衬线 SemiBold 左对齐、副标题 headerPrimarySubtitle 11.5/15sp 一行、右侧动作槽、总高 64，几何字号只引用令牌。副标题口径：今日真实日期带粉点、衣橱动态件数文案不变、搭配新增「锁定部位，随机补齐」、设置新增「外观 · 提醒 · 更新」。衣橱滚动收起双圆钮、搭配书签加洗牌、演示徽标行为不变；设置删 showBack 与 onBack 非根复用形态，根页系统返回由宿主管。内容区边距保留各页契约（衣橱搜索与网格 13、设置卡 12）登记为有意差异；Header 以下间距不变，首屏内容位移今日 +2、衣橱 +7、搭配 +5、设置 +16dp 逐项量测附 PR。140% 系统字号 Header 最小高随内容长高推内容不遮挡。天气入口换第三组定版生成位图资产（assets/icons/weather-capsule.png 驼棕线胶囊内亮暗同用、weather-dark.png 奶油线备用，drawable-nodpi 同步，不用 SVG、不 tint 粉点），胶囊去文字只放 24dp 图标，视觉高 40、热区高 48、底浅粉 weatherCapsuleBackground 亮暗同值，点按跳本地天气与找不到明说不变，TalkBack 播报「查看天气，打开本地天气应用」。图标总数口径修正为 45 个 SVG 加天气 2 份位图，AGENTS、DESIGN-TOKENS、assets/icons/README 与 preview.html 同步。元素契约 Header 行更新。截图基准逐张确认刷新，清单附 PR，不整体重录。
- 为什么改：四一级页 Header 字号顶距边距对齐全不一致，用户真机发现；用户 2026-12-21 选方案 C 分层混合并定天气图标第三组，令牌片已先行。
- 影响页面：01 今日、02 衣橱、03 搭配、09 设置四根页 Header 与今日天气入口。合入不发版，三项都解决再发版。未验证：荣耀与一加真机四页与天气入口、140% 真机字号。
- 谁确认：用户 2026-12-21 选方案 C 并定天气第三组与串行顺序；codex 协调裁决内容边保留登记、设置删 showBack、140% 最小高长高，登记在 Issue #401 评论。
- 关联 PR：本 PR（Refs #401，第二片）。

## 2026-12-21 Header 令牌档位新增（Issue #401 方案 C，令牌单独 PR）

- 改了什么：新增 Header 令牌档位，页面本 PR 零视觉变化。Typography 新增 headerPrimaryTitle 24/30sp 衬线 SemiBold（一级四根页标题左对齐）、headerPrimarySubtitle 11.5/15sp（一级副标题一行，沿衣橱现值）、headerSecondaryTitle 17/22sp 衬线 SemiBold（二级标题居中）、headerSecondarySubtitle 10.5/14sp（二级副题，沿三套现值）；新增 WenwenTokens.Header 几何对象：topInset 8、sideMargin 16、primaryContentHeight 56（一级总高 64）、secondaryTitleRowHeight 44（二级顶栏 52，副题不计入）、secondarySubtitleGap 14、backIconSize 22、backTouchSize 44、weatherIconSize 24、weatherCapsuleHeight 40、weatherTouchHeight 48；新增颜色 weatherCapsuleBackground #FCE4E9 亮暗同浅粉（天气第三组定版，胶囊内驼棕线两版一致）。DesignTokens.kt 与 docs/DesignTokens.kt 镜像、docs/DESIGN-TOKENS.md 同步；令牌审计 Header 档位缺口登记关闭与手写值复扫见 docs/issue-401-header-audit.md。titleLarge 保持 28sp 不全局改值，内容标题继续用。Header 边距统一 16，内容区边距保留各页契约（衣橱搜索与网格 13、设置卡 12、二级内容 20）登记为有意差异；140% 系统字号 Header 用最小高随内容长高推内容不遮挡，后续页面 PR 落地。
- 为什么改：四一级页标题字号、顶距、边距、对齐全不一致（今日与搭配 28sp、衣橱 20sp、设置 17sp 居中），二级三套重复实现，根因是令牌表没有 Header 档位、各页手写数值。用户 2026-12-21 选方案 C 分层混合并定天气图标第三组，三项都解决再发版，顺序 #401 先定 Header 基线、#402 第二、#400 最后。改令牌按硬约束单独 PR 先行。
- 影响页面：本 PR 只加令牌与文档，不改页面，截图基准零差异为证；后续串行 PR 依次迁一级四页加天气、二级三套合并加整改清单、私有顶栏迁入。合入不发版。未验证：真机四页与天气入口，待三项齐后发版复验。
- 谁确认：用户 2026-12-21 选方案 C 并定天气图标第三组与串行顺序；codex 协调会话裁决副题 11.5/15、标题行高 30/22、副题后距 14、内容边保留登记、第三片拆 3a/3b，登记在 Issue #401 评论。
- 关联 PR：本 PR（Refs #401，令牌片）。

## 2026-12-21 MotionScheme 对接与散写动画时长逐页清零（Issue #389）

- 改了什么：令牌层新增映射函数 WenwenMotion 作唯一调用边界，页面不散用主题动效方案、不散写动画时长与曲线；主题显式注入 MotionScheme.standard()，框架组件走 standard 档位，expressive 只给锁定、喜欢、确认轻弹预设且默认不用。逐页清零散写动画时长：页面进入淡入收敛原转场常量与 durationStandard 双入口为单一入口，经 pageEnterSpec 取用，280ms 标准缓出不变；今日提示淡入 240ms 原默认曲线、底栏药丸与按压 160ms、今日收藏书签脉冲两段各 80ms、今日叠卡结算 180ms 默认曲线、洗牌结算 180ms 标准缓出、衣橱搜索胶囊收放 180ms、锁定抽屉移出 160ms 专用曲线与回弹弹簧阻尼 1 刚度 600，全部经 WenwenMotion 语义 spec 取用，数值、曲线与减少动效行为零变化。组件特定时长常量迁入 Motion 语义令牌（bottomBarPillMs、bottomBarPressMs、bookmarkPulseLegMs、cardSettleMs、searchCapsuleMs、drawerDismissMs），原底栏、手势、抽屉与页面私有常量定义删除。映射保留令牌数值与曲线作 fallback，切 MotionScheme 预设数值须真机手感对比后另 PR，回退只切令牌层映射开关，不改页面行为、不重录基准。原 8 个未引用动效令牌按裁决处置：durationFast、durationStandard、durationProgress 保留映射 standard，cardStagger 保留为语义延迟，springFeedback 保留为 expressive 预设；splashLoop、sparkleLoop、easingSine 从运行时令牌删除。非动画等待（提示停留、撤销节拍、焦点等待、换一套 320ms 等待）与框架默认动效（抽屉、对话框、菜单、Pager、进度指示）登记保留，不属散写动画时长。门禁扫描禁止主题层外构造动画 spec 防回潮。docs/DESIGN-TOKENS.md 动效节、docs/DesignTokens.kt 镜像、docs/issue-385-audit.md 处置同步。material3 1.5 编译探针已核：MotionScheme.standard/expressive、六档 spec、主题动效方案读取与注入均可用，需 ExperimentalMaterial3ExpressiveApi 标注，探针文件已删除不入仓。
- 为什么改：升级后 material3 1.5 提供 MotionScheme 官方预设，自建令牌与框架档位需要单一映射边界；用户 2026-12-21 确认阶段五按现有试点推进且本项逐页替换散写时长至清零，不只做一两个试点。双入口同值易漂移，未引用令牌长期挂账易误用。#390 只做衣橱到详情一条链且排后，本 PR 不与之双改同一调用点。
- 影响页面：全部页面进入淡入、今日、洗牌、底栏、衣橱搜索、锁定抽屉的动画取用路径，静止布局与数值曲线不变，静态帧零漂移以截图 CI 不更新基准为证；中间帧固定时钟采样、语义 spec 数值曲线与减少动效分支由 MotionMapping389Test 覆盖。合入不发版。未验证：荣耀与一加真机各动画手感、切 MotionScheme 预设数值后的节奏、expressive 轻弹真实调用点手感；真机确认前 Issue 不关闭。
- 谁确认：用户 2026-12-21 确认更新范围，codex 经 AxonHub 裁决全部经语义 spec 取用、常量集中令牌层、非动画等待与框架默认登记保留，记录在 PR #399 评审会话；终审绑最终 head。
- 关联 PR：本 PR（Refs #389，清零已落码，真机手感确认前不关闭 Issue）。

## 2026-12-21 标签适用表权威引用与产包提示词版本化（Issue #349 D1 文档片）

- 改了什么：docs/TAG-PARAMS-SPEC.md 新增「权威引用」一节：41 字段 × 8 品类适用矩阵以 docs/MUSE-IMPORT-SPEC.md「参数适用表」为准、只维护一处，TAG 规范字段表的适用列降为粗粒度说明，冲突以矩阵为准并登记修正；登记软禁口径（不整包拒绝、不约束手填、不拦截已有值，编辑界面按品类默认隐藏与已有值告警定位归后续落码片 D2）。新增独立版本化产包提示词 docs/prompts/muse-import-v1.md，版本 muse-import@1.0.0，内容从 MUSE-IMPORT-SPEC 产包提示词要点与包契约提取，含升版规则（破坏契约升主版、兼容新增升次版、文案示例升补丁版）与 promptVersion 口径：可选、缺失不整包拒绝、未知版本字符串不整包拒绝只作质量层记录、类型非字符串才按已知字段类型不对整包拒绝。MUSE-IMPORT-SPEC 产包提示词一节改为指向该文件，不再写仓库内没有独立提示词文件。纯文档，不改代码、不改解析器、不扩大硬禁 12 字段。
- 为什么改：#349 核对发现双真源风险（TAG 规范无 41×8 矩阵、无硬软禁区分、未声明权威）与产包提示词无落点（只有 promptVersion 可选字段，提示词带版本日期的验收项无交付物）。用户 2026-12-21 裁决软禁不约束手填、不拦截已有值、编辑界面按品类默认隐藏不适用字段，并定升级后小文档 PR 一并闭合；按闭合准备拆 D1 文档片与 D2 落码片，本片只做文档。
- 影响页面：无界面变化，零截图影响；不涉及界面。D2 落码（按品类默认隐藏软禁字段、已有值告警定位）另 PR，附回归测试与亮暗截图。未验证：41×8 逐格自动化用例覆盖、产包样例 labels.json 与矩阵逐格一致性。
- 谁确认：已确认依据是用户 2026-12-21 裁决的软禁口径与小文档 PR 闭合方向；草稿提议待确认项是提示词目录 docs/prompts/muse-import-v1.md、版本串 muse-import@1.0.0、未知 promptVersion 处理口径（含是否非阻断告警），确认前本条为提议登记，不把提议写成用户已确认；待确认项在 PR 描述明示，确认后另登记定版。
- 关联 PR：本 PR（Refs #349，D1 只推进文档部分，不关闭 Issue）。

## 2026-12-21 工具链窄升级正式收口（Issue #388）

- 改了什么：锁定升级组合 AGP 9.1.1/Gradle 9.3.1/Kotlin 2.2.10（AGP 9 内置，删 org.jetbrains.kotlin.android 插件）/KSP 2.3.15/Compose BOM 2026.12.00/compileSdk 37.1，targetSdk 34 与 minSdk 33 不变，JDK 17 不变；被迫升 Roborazzi 1.76.0、Room 2.8.5、Kover 0.9.9。业务代码零改动。基于 #387 冻结 F=d6fac60e 变基，154 张基准双遍复录重算漂移，逐张裁决后只刷新确认接受的新基准并同步 baseline-manifest/catalog，判读表 docs/issue-388-upgrade-drift.md。废弃警告 35 条只登记另 PR 治理；material-icons-extended 全仓零引用已核，删除另开 PR。
- 为什么改：spike #384 结论直跳单 PR 不拆中间站；#386 手感、#387 基准冻结已合入，串行队首正式收口，为动效与主题升级打底。
- 影响页面：无业务行为改动目标；material3 1.5 默认色值漂移逐张取样裁决，接受新基准或改令牌另开 PR 阻塞，不批量放行。合入不发版，test 候选发版须用户批准；真机未验不以 CI 绿替代。
- 谁确认：用户 2026-12-21 两天计划派工，先 codex 讨论再实现；codex 经 AxonHub（Wangmin 禁用）复用 PR 独立会话裁决。
- 关联 PR：本 PR（Closes #388）。

## 2026-12-21 截图基准冻结：环境显式化、全量复录与 manifest（Issue #387）

- 改了什么：154 张 Roborazzi 基准冻结为升级回归标尺。环境隐含默认值写显式且同值不换设备（qualifiers en-rUS-w361dp-h800dp-port-mdpi、fontScale 1.0、densityDpi 160、locale en-US、时区 UTC），契约源 ScreenshotBaselineEnvironment.kt，两个截图类与环境探针共用，渲染前固定并断言实际值，探针进 CI Test 名单。今日页日期行经 WenwenApp dateLine 注入固定（today 12月20日、scaffold 12月21日，各与旧基准一致），生产不传走真实日期。补欠基准 3 张（async-photo-states 亮暗三态同屏、import-empty-dark），纠正 9 张过期 light 与 1 张证据图，逐张登记 catalog correction。catalog 与 baseline-manifest 入仓 docs/screenshot-baseline/，脚本确定性生成、CI 只校验。新增 CI Screenshot replay job 两遍独立复录 154 张逐字节比较，差异三分类见 docs/SCREENSHOT-BASELINE-FREEZE.md。WenwenShell 透传 dateLine 触发今日整屏 manifest 指纹刷新，整屏图哈希不变。
- 为什么改：升级前基准不可信则漂移无法归因。实测 CI 此前只证明 6 张可复现，density/locale/时区/fontScale 未显式固定，scaffold 亮暗日期与版式不一致，9 张 light 已过期。全量复录证明其余 142 张旧图在显式环境下逐字节一致。
- 影响页面：无生产界面变化（dateLine 默认空走真实日期）；截图测试、CI 与基准图。合入不发版。真机整屏不在本基准范围；replay 未进分支保护必需名单，合入判据人工要求最终 head 实际执行成功。
- 谁确认：用户 2026-12-21 定 24h 全量不砍；codex 经 AxonHub 讨论裁决（日期确定性必须修、双跑每遍对基准、manifest 入 docs、不稳定不设豁免），其中 @Config fontScale 存在性以 Robolectric 4.13 jar 实测为准。
- 关联 PR：本 PR（Closes #387）。

## 2026-12-21 交互手感修复：滑动速度判断与锁定抽屉跟手（Issue #386）

- 改了什么：今日与洗牌共用同一套卡片提交手感，共享判定与常量在 ui/gesture/CardGesture.kt。位移阈值统一 72dp（延续 #363 现行口径，历史 56dp 条目已被取代，本次登记统一；洗牌由卡宽三成约 99dp 改固定 72dp），新增轻扫判定同向速度 1000dp/s 加最小位移 24dp，强反向松手回弹不提交、绝不反向提交，方向只由位移符号决定。速度由 Initial pass 只读观察器采样 VelocityTracker（down/move/up，停顿松手不误触发），不消费事件不与纵滚竞争。旋转改按卡宽比例（滑满卡宽对应 8 度、钳制正负 5 度、支点居中），今日不再在 72dp 阈值处饱和，洗牌上限由 8 度降 5 度。结算动画今日保留 tween 180ms，洗牌飞出与回弹由 240ms 改 180ms 与今日统一，取消同口径回弹永不提交。洗牌手势资格在 down 时锁存，忙碌开始整次不提交。减少动效洗牌补齐滑动入口（跟手、不旋转、无自动结算动画，喜欢仍落库成功才切卡），今日沿用不位移不飞出只累计判定。锁定抽屉把手下拉跟手位移（原只累计不作用位移、阈值写死 60 像素），位移达到 72dp 或向下轻扫 800dp/s 加最小位移 12dp 松手关闭并播 160ms 移出动画后退出，未达到 spring（阻尼比 1、刚度 600）回弹，取消只回弹不关闭，向上钳制原位，关闭防重复退出；把手用 detectVerticalDragGestures 而非 draggable，取消与正常松手确定性区分。抽屉常量文件私有与卡片分开命名，不改 DesignTokens 数值（durationFeedback 注释去掉洗牌飞出）。docs/design-spec.md、docs/UI-SPECS.md、docs/DESIGN-TOKENS.md、docs/issue-385-audit.md 同步。静止帧位移精确为零，今日整屏截图重截刷新 manifest，像素零差异。
- 为什么改：滑动纯位移判定快速轻扫与慢拖无区别，锁定抽屉拖动不跟手，是用户可直接感知的手感缺口；每项先经 codex（AxonHub）讨论定版，用户定不砍单全量保留含阈值调校、反向取消边界、旋转微调与洗牌。
- 影响页面：01 今日大卡、05 洗牌卡、19 锁定抽屉手势与动态中间帧；静止布局与截图基准不变。合入不发版；真机手感（慢拖、轻扫、停顿松手、强回抽、抽屉慢拉轻扫接住回弹、关闭与导航是否二段化）荣耀与一加未验，Day2 真机反馈后在 800-1200dp/s 区间调校轻扫速度。
- 谁确认：用户 2026-12-21 定两天加速计划与不砍单全量；codex 三轮讨论裁决记录在 Issue #386 评论。
- 关联 PR：本 PR（Closes #386）。

## 2026-12-21 动效时长语义规则澄清与列表稳定 key 补齐（Issue #385）

- 改了什么：五档 200/240/280/320/480ms 改为全局首选档位，不再是合法数值全集；经语义审计登记的组件特定时长保留既有数值并命名，底栏药丸滑动 160ms 归空间转场、底栏按压反馈 160ms 归快速反馈且与药丸分开命名（pressFeedbackMs），今日收藏书签脉冲两段各 80ms 归快速反馈、今日叠卡手势结算 180ms 归物理手势、衣橱搜索胶囊收放 180ms 归空间转场，全部数值、曲线、位移与缩放幅度不变。未引用动效令牌 8 个（durationFast/durationStandard/durationProgress/cardStagger/splashLoop/sparkleLoop/easingSine/springFeedback）按令牌扫描基线裁决不直接删，保留标注待升级后 MotionScheme 对接（#389）统一判定。列表全仓补齐稳定 key 与 contentType：衣橱六种整行与骨架、选择器页脚、标签未设置行原无 key 本次补齐，单品格与照片格加命名空间前缀防静态 key 碰撞，新增 PHOTO_CELL 类型；试穿分解格空 id 不再用排序后下标兜底，改排序前绑定的内容身份 key。审计台账 docs/issue-385-audit.md，门禁测试扫描全部 Lazy 发射点防漏网。docs/DESIGN-TOKENS.md 动效节同步，docs/DesignTokens.kt 镜像同步。
- 为什么改：表外时长 160/180/80 散落且与五档规则冲突，codex 经 AxonHub 讨论裁决先审计分类定产品语义、不为凑五档改已真机验证的观感；列表缺稳定 key/contentType 让状态复用不可靠，试穿空 id 下标回退在重排后身份不稳定。叠卡速度判断归 #386，本项不改手势模型。
- 影响页面：底栏、今日、衣橱、选择器、锁定抽屉、标签抽屉、详情与编辑照片行、试穿分解、待确认与收藏喜欢列表的组合复用身份；不改任何布局几何与动效数值，截图基准不更新。合入不发版；滚动位置与选中态恢复、动态手感真机未验。
- 谁确认：用户 2026-12-21 两天计划 Day1 派工，要求每项先跟 codex 讨论再实现；codex 方案裁决记录在 Issue #385 评论。
- 关联 PR：本 PR（Closes #385）。

## 2026-12-21 体验走查清单入验收流程（Issue #371）

- 改了什么：DEVICE-SELF-CHECK.md 新增第八节体验走查（发版前必跑），21 项分路径走查亮暗各一遍 8 项、变体矩阵 7 项、动态中间帧 6 项，含固定基准环境、每项预期实际影响、基准先确认不批量接受、四漏检必测回归、变体代表性组合不全笛卡尔积、记录模板补三行。DEV-ACCEPTANCE-PROCESS.md 新增第十四节终审体验三问，答不上不给建议合并。只改文档不改代码。
- 为什么改：2026-12-21 上午用户真机连发现四体验问题自检全漏，根因静态自检只测演示变体，动态问题截图拍不到；用户确认建 Issue 排队，codex 经 AxonHub gpt-6.2-sol high 讨论采纳细则。
- 影响页面：无界面变化；下一 test 版发版前按新清单实跑并记录，跑不完写未验证。
- 谁确认：用户 2026-12-21 批准串行队列与下一 test 版前修掉。
- 关联 PR：本 PR（Closes #371）。

## 2026-12-21 切 Tab 整页闪屏修复（Issue #370）

- 改了什么：页面转场按导航语义判定，不再只监听 stateKey。首帧与恢复、切 Tab 内容直切不透明度恒 1，底栏滑动药丸照旧；仅同 Tab 栈内 push/pop（含同路由不同实例）保留 280ms 淡入，且只作用内容容器，页面底色与底栏留在外层不参与。连切与减少动效开启时旧动画取消归一不透明；预测性返回单一 alpha 控制源，手势进度驱动不与进入淡入叠乘，提交后不再次从透明淡入。stateKey 含义不变。
- 为什么改：用户 2026-12-21 真机反馈切 Tab 整页闪，根因二级页淡入被切 Tab 误触发且 alpha 作用整页含底栏背景，暗色露窗口底色更明显；codex 经 AxonHub gpt-6.2-sol high 讨论同意语义判定修法。
- 影响页面：四根 Tab 互切、二级页进退、预测返回；亮暗同口径。合入不发版，等反馈队列修完真机复测；预测返回与连切手感真机未验。
- 谁确认：用户 2026-12-21 批准串行队列与下一 test 版前修掉。
- 关联 PR：本 PR（Closes #370）。

## 2026-12-21 暗色大面积奶油底治理（Issue #369）

- 改了什么：拆设计令牌。productCardBackground 改产品卡容器语义，亮色 #F5F5F5 不变，暗色由奶油 #EFE7DA 改暖黑 #2A241E，与页面底 #100E0C 和 surface #1E1A16 拉开层级；新增 photoBackdrop 小图衬底令牌，亮色 #F5F5F5、暗色保留奶油 #EFE7DA，只给宽高不超过 72dp 的商品小图框（待确认 56dp 缩略图、试穿导入结果 72dp 槽位），不用于大卡、整行、主图、抽屉或渐变。43 处引用逐一归类：今日主卡、衣橱网格、详情主图、长按大卡、待确认大图与 84x100 图、锁定抽屉、编辑大图、搭配五行图框、选择器行、收藏卡、共享行、试穿横条等容器自动跟随暖黑；洗牌渐变去掉 lightColors.iconBackground 改主题 iconBackground；连拍条与待确认大图去掉固定 darkColors 奶油改主题容器，叠字前景同步改主题 textPrimary/textSecondary，不留深字压暗底。照片本身不压暗不染色，白色衣服靠暖黑底与图框描边区分。对比度实测：暗色主文字对新容器 13.18:1、次文字 5.70:1、白衣对容器 15.33:1。docs/DESIGN-TOKENS.md 同步。截图基准暗色逐页重录，亮色应无变化。
- 为什么改：用户 2026-12-21 真机反馈暗色试穿分解大白块，全仓审计发现奶油令牌被当大卡底用了 43 处，面积越大越割裂；codex 经 AxonHub gpt-6.2-sol high 讨论同意拆令牌逐处归类。
- 影响页面：今日、衣橱、搭配、详情、洗牌、待确认、锁定抽屉、编辑、长按大卡、选择器、收藏、连拍、试穿横条暗色 361x800；亮色令牌值不变。改令牌属大改版已登记，合入不发版，等反馈队列修完真机复测；荣耀与一加真机未验。
- 谁确认：用户 2026-12-21 批准串行队列与下一 test 版前修掉。
- 关联 PR：本 PR（Closes #369）。

## 2026-12-21 试穿图层与分解整合（Issue #368）

- 改了什么：04 试穿页分段三段变两段，只留上身/分解，分段触摸区44dp外框32dp选中胶囊26dp口径同步design-spec（旧高40为未落地令牌档位），删图层视图与 TryOnViewMode.LAYERS，旧保存态 segment=LAYERS 恢复映射到分解不丢搭配。分解每格左上角层名标签按真实品类推导（外套外层、衬衫针织内搭、裤裙下装、鞋靴鞋履、包帽配饰，连衣裙标连衣裙，品类缺失隐藏不按位置猜），排列外到内同层保原序；名称下保暖行只读单品正式保暖字段显示「保暖 N/5」，无数据整行隐藏不编造；件数版式不留空位（1 通栏、2 平分、3 有外套外套通栏加两格无外套栅格、4 件 2x2、5 件有外套左大格加四小格无外套栅格、超过 5 件两列栅格可滚动）；点格子进单品详情与单品横条一致，TalkBack 读层名名称保暖；试穿大卡与分解格底色跟随主题，暗色暖黑不留奶油大块，照片不压暗。TodayItem 与 MatchItem 带真实品类与保暖，推荐、搭配、收藏喜欢、洗牌喜欢各入口原样传递。截图基准 tryon-exploded 与新增 tryon-exploded4（用户截图同套 4 件回归）亮暗重录，tryon-layers 基准删除。
- 为什么改：用户 2026-12-21 真机截图反馈图层层名按位置硬套全标错、分解 4 件右下空一大块且主次反了，批准整合布局；codex 经 AxonHub gpt-6.2-sol high 讨论同意整合。
- 影响页面：04 试穿页亮暗 361x800；不改设计令牌数值、Room 结构、上身生成与手动队列。合入不发版，等反馈队列修完一并真机复测；荣耀与一加真机未验。
- 谁确认：用户 2026-12-21 批准整合布局并派工串行队列。
- 关联 PR：本 PR（Closes #368）。

## 2026-12-21 编辑单品头部布局优化（Issue #366）

- 改了什么：20 编辑单品头部改全宽照片轮播，容器固定 240dp（定版 220-260dp、上限 280dp），contain 不裁主体，单图、多图、无图三态同高不跳，多图页码加指示点加角度说明，封面第一页加封面标，失败态与占位复用详情口径；名称移到轮播下方最多两行，品类季节摘要同行，季节四季全选显示「四季皆宜」、未选显示「未设置」、其余按春夏秋冬固定顺序，数据仍四选项集合不存独立值，编辑态仍春夏秋冬四勾选项且至少留一个的既有规则不变，未设置只呈现存量空季节；换照片与加照片双按钮平分等宽（361dp 页边距各 20、间距 12、各 154.5dp）高 48dp；删除移右上角更多菜单（仓内共享集 ic_more，与 Marley 生成图标组同体系亮暗同尺寸，未用随机 SVG），菜单红字「删除单品」，二次确认说明删单品及照片张数，确认后六秒撤销 Snackbar 软删除，撤销恢复参数、照片与顺序，到期收条后恢复入口关闭；删单张照片在角度图长按菜单里叫「删除这张照片」并单独确认只删这张不删单品。第一张即封面：设封面移到第一张，排序后新第一张成为封面并明说，删封面下一张自动提升并轻提示，照片组改动后封面归一第一张落库，编辑、详情、列表共用同一照片组顺序与封面哈希。量测清单 docs/pr-evidence/edit-header-elements-366.json，三态亮暗基准 edit-item、edit-item-real、edit-item-multi 随 PR 重录。
- 为什么改：用户 2026-12-21 真机截图反馈编辑单品头部左侧小照片挤名称季节、删除按钮错落下一行误触、季节四季逐个罗列且顺序乱、多图头部无轮播与详情不一致；codex 经 AxonHub gpt-6.2-sol high 讨论定版全宽轮播、双按钮平分、删除进更多菜单、四季皆宜。
- 影响页面：20 编辑单品头部亮暗 361x800，标题栏共用件 FlowHeader 与 FlowEditScaffold 新增可选右上角操作（缺省不占位，定版等其它页不变）；不改设计令牌数值与 Room 结构。合入不发版、不升 stable、不发朋友邮件，等用户真机反馈一并解决再发；荣耀与一加真机未验。
- 谁确认：用户 2026-12-21 提案定版并派工串行队列第四条；codex 独立会话终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #366）。

## 2026-12-21 参数选择抽屉优化（Issue #365）

- 改了什么：共用参数选择抽屉 TagParamsComponents 统一语言，单选、多选与品类抽屉同口径。标题左参数名、右计数胶囊「已选 N/上限」，副文案多选「最多选 N 个，点完成才保存」、单选「选一个，点完成才保存」；选项整行可点行高 56dp，已选行背景高亮加右侧 24dp 勾选圆标（仓内统一勾选 ic_check，与 Marley 生成图标组同体系亮暗同尺寸，未用随机 SVG），删「已选」文字，TalkBack 读「日常，已选」；底部取消/完成固定安全区上方平分等宽（361dp 外边距各 16、间距 12、各约 158.5dp）高 48dp，取消描边、完成实心主按钮文案「完成（N）」，列表滚动时操作栏固定。草稿态：打开展示已保存值，修改只存草稿，点完成才写回刷新编辑页，取消、Android 返回、下滑关闭统一放弃；单选不再点选即回填，「未设置」点选后点完成清空。选满再点未选项给轻提示「最多选择 N 个场合」不静默，取消已选后恢复可选；计数标题胶囊、勾选状态、完成按钮三处同步。派工定版提选项胶囊网格，与 Issue 列表定版冲突，以 Issue 为准保留整行列表并在 PR 说明。量测清单 docs/pr-evidence/param-sheet-elements-365.json，四态亮暗基准 param-sheet-expanded/full/notfull/hint。
- 为什么改：用户 2026-12-21 真机截图反馈编辑单品「适合场合」抽屉已选 3/3 时取消/完成靠左下小胶囊不明显、已选靠文字扫描慢、标题与按钮重复计数；codex 经 AxonHub gpt-6.2-sol high 讨论定版底部固定双按钮平分、勾选图标、草稿完成才提交、取消/返回/下滑统一放弃。
- 影响页面：编辑单品与录入一屏全部参数抽屉（色系、图案、版型、材质、风格、适合场合、搭配约束等共用组件逐个回归）及品类抽屉，361x800 亮暗；不改设计令牌数值与 Room 结构。合入不发版、不升 stable、不发朋友邮件，等用户真机反馈一并解决再发；荣耀与一加真机未验。
- 谁确认：用户 2026-12-21 提案定版并派工串行队列第三条；codex 独立会话终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #365）。

## 2026-12-21 搭配页布局紧凑优化（Issue #364）

- 改了什么：03 搭配页根页顶栏 56dp 无返回箭头、标题左置，右上收藏书签在前、洗牌在后双图标（视觉 24dp 与搜索图标一致、热区 48x48dp、间距 8dp、无角标，更多按钮暂时移除，次级入口超过 2 个才出现更多）；收藏填充表示本套已收藏，点按收藏本套搭配或取消收藏（清收藏标记、搭配行保留），洗牌进洗牌页重搭整套且 TalkBack 明说锁定的单品不动；取消搭配收藏整行省约 56dp；预览卡全宽横向铺满高 167dp（拼图 120dp 不硬撑正方形），图下只留共几件与空位一句，删部位串重复与预览效果胶囊，试穿预览文字加图标入口固定图内右上热区 48dp 高，整卡可点进同一试穿页、TalkBack 不重复；选择单品标题行右侧随机换一件文字胶囊（无洗牌图标、只换已选未锁定、全锁定或无候选置灰说明），删 5 个部位假箭头与五行后随机换一件、查看预览整行；五行标准行 64dp、配饰空位 58dp 首屏全露，品类小字在名称上方删左侧列，锁图标单独表达（未锁描边、锁定粉色填充加边框、视觉 22dp、热区 48dp）删已锁定文字，箭头保留，TalkBack 品类、名称、状态合并朗读，配饰空位加号虚线框；AI 说明小字 13.5sp 在双按钮上方对比度不低于 4.5:1、140% 可换行；双按钮等宽平分各 158.5dp，AI 补全实心、保存描边；连衣裙已选上衣显示不适用、补全不补上衣；关键文字约 14sp。图标复用仓内共享集 bookmark、bookmark-filled、replace、lock、lock-open、expand，与用户认可的生成图标组同体系亮暗同尺寸，未用随机 SVG 顶替。docs/design-spec.md 03 节与 docs/ELEMENT-CONTRACT-361x800.md 03 行同步，量测清单 docs/pr-evidence/match-elements-364.json。
- 为什么改：用户 2026-12-21 真机反馈搭配页收藏整行占高、洗牌藏更多菜单、预览卡左右分栏怪、五行只露四行、底部整行在视觉范围外；Issue #364 四条评论后定版（双图标、预览卡、五行、底部整行移除）优先于正文。冲突取舍：正文验收写顶栏收藏进收藏列表、洗牌进洗牌页，评论写收藏本套或取消收藏、洗牌重搭整套；本 PR 收藏按评论做本套收藏切换，洗牌保留进洗牌页重搭整套以免 05 洗牌与 19 锁定抽屉失去用户路径，TalkBack 明说锁定规则。
- 影响页面：03 搭配亮暗，361x800 基准随 PR 重录；不改设计令牌数值与 Room 结构，收藏与喜欢双列表独立不变。合入不发版、不升 stable、不发朋友邮件，等用户白天真机反馈一并解决再发；荣耀与一加真机未验。
- 谁确认：用户 2026-12-21 提案定版并派工串行队列第二条；codex 独立会话终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #364）。

## 2026-12-21 今日页布局紧凑优化（Issue #363）

- 改了什么：01 今日页顶栏 56dp，查看天气胶囊移右上角（热区 48dp、距右 16dp），日期行只留日期；主卡外框 280dp/卡面 268dp，左右滑阈值 72dp；删喜欢/不喜欢可见按钮，保留左右滑与 TalkBack 自定义动作「喜欢，等同向右滑」「不喜欢，等同向左滑」；收藏改书签图标放本套单品标题行右侧（热区 48x48dp、图标 24dp、本体距右 16dp，仓内共享集 bookmark/bookmark-filled 亮暗同尺寸），落库成功后 160ms 轻缩放加「已收藏，保存以后穿」提示；换一套与就穿这套一行平分（内容宽 329dp、间距 12dp、各约 158.5dp、高 48dp，描边次操作加实心主操作）；双按钮下固定反馈槽位 44dp，左滑动提示（前 3 次曝光或首次成功滑动后淡出）右页码常留，滑动后原位已标记喜欢/不喜欢加撤回（5 秒单步、只恢复喜欢状态不影响收藏、TalkBack 焦点在撤回时暂停倒计时）；单品短名一行 4-6 字超长省略，不再叠详情第二行；昨日卡紧凑 88dp，内容底部留白 92dp 不变。docs/design-spec.md 01 节与 docs/ELEMENT-CONTRACT-361x800.md 01 行同步。
- 为什么改：用户 2026-12-21 真机截图反馈天气入口太小、喜欢按钮占一行、收藏居中占高且与爱心易混、昨日卡被底栏遮挡；codex 讨论定版三处修正（收藏距边 12-16dp、删按钮不删 TalkBack 路径且阈值 72dp、昨日卡 80-96dp 紧凑）以 Issue #363 评论为准。评论顺序行写收藏在主卡右上、派工定版写本套单品标题行右侧，本 PR 按派工定版落标题行并在 PR 说明冲突。
- 影响页面：01 今日亮暗，361x800 基准与整屏基准随 PR 重录；整屏图同环境成对拍摄（ins android-test redroid Android 14，1264x2800、density 560、demo 09:30，改前 main 0c6ea49b 与改后同机同定义），与上一版整屏基准的拍摄环境不同（tona 官方模拟器 TCG 首启长时间 offline 未出图），状态栏与字体渲染随环境变化，候选图与新基准同源逐像素一致，环境变更在此登记不静默换；不改设计令牌数值、Room 结构与推荐管线，收藏/喜欢双列表独立不变。合入不发版，等用户白天真机反馈一并解决再发；荣耀与一加真机未验。
- 谁确认：用户 2026-12-21 提案定版并派工串行队列队首；codex 独立会话终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #363）。

## 2026-12-20 我的风格接真实衣橱统计（信任批 P0-8，Issue #308）

- 改了什么：13 我的风格页生产路径不再恒显「还在了解你」。宿主按 Room 单品流确定性统计显式传状态，页面删除默认状态防恒空复发；有未删除单品就展示主要品类占比（分母全部未删除单品、只列前四、百分比不凑 100）、常见颜色（名称为真值、色块按令牌档位近似）、常见风格（结构化风格标签计数、只读胶囊），小结改「衣橱小结」只报可核对的数；空衣橱才空态，加载与读取失败可重新读取真重订，缺失维度整段隐藏。副标题、段标题去掉穿着记录、常穿与 AI 说法；风格标签不再可点选，不冒充影响推荐的偏好设置。不设件数门槛。
- 为什么改：信任批审计发现该页是恒空死页，演示画像只在 Preview 与截图注入，生产从未接数据；页内穿着记录、常穿、AI 总结与可点选标签都与真实能力不符。
- 影响页面：13 我的风格（设置入口不变），361x800 亮暗基准随文案与只读胶囊重录；不改设计令牌、Room 结构与推荐管线。真机未验，荣耀先验不推一加不升 stable。
- 谁确认：用户 2026-12-20 派工信任批 P0-8 接真数据或诚实下线；codex 双会话评审一致选接真数据并修正门槛与口径，结论记录在 Issue #308 与本 PR。
- 关联 PR：本 PR（Closes #308）。

## 2026-12-20 信任批 P0-7：详情删单品/删照片确认与撤销（Issue #314）

- 改了什么：08 详情「更多 → 删除单品」先弹确认，文案与 20 编辑页一致（删除后可撤销、已保存搭配不被删、收藏提示移除），另明示试穿缓存标记撤销后不恢复；取消与系统返回不删。宿主同一把锁串行落库，成功才进已删除态（文案与编辑页一致），「撤销删除」按删除时快照来源恢复真实单品（清删除标记）或演示会话，失败保留入口可重试。详情多图长按「删除这张」先确认（说明哪张、封面递补、五秒可撤销），落库成功才显撤销条（五秒窗口与衣橱/收藏/喜欢同口径，关闭只收入口）；撤销恢复数据库软删行原顺序与说明，删的是封面且当前封面仍是删除时递补的那张才归还封面身份与封面缓存，用户后来改选的封面不覆盖并明示。最后一张照片仍不可删。不改版式几何、不加字段、不改数据结构。
- 为什么改：详情删除原先点下去立刻删、无确认无撤销，与编辑页确认加撤销口径不一致，误触即丢单品或照片且无路可退。
- 影响页面：08 单品详情删除确认框、已删除撤销态、照片撤销条；数据层新增照片恢复接口。亮暗状态证据与真机手感待补，荣耀先验不推一加不升 stable。
- 谁确认：用户 2026-12-20 派工信任批 P0-7 独立草稿 PR；codex 双会话方案评审结论记录在 PR。
- 关联 PR：本 PR（Closes #314）。

## 2026-12-20 试穿副标题降夸大与导入结果回写 tryOnPhotoHash（Issue #309，信任批 P0-4）

- 改了什么：试穿页副标题由「AI 智能搭配 · 真实上身效果」改为「AI 生成示意 · 上身效果仅供参考」，design-spec 同步。手动导入与半自动下载导入在标 done / ack 之前回写搭配：结果图经照片仓库只落 MAIN 档（新增 importMainOnlyPhoto），哈希经 DAO 局部更新写进搭配行 try_on_photo_hash，不整体覆盖、不复活已删行；搭配行尚不存在时按请求新增的单品 id 快照建行（队列记录新增 itemIds 字段，旧记录解码为空表），单品已不在真实衣橱或旧请求无快照时不建行不猜。回写失败不标 done、不 ack，保留重试；图已保存未挂上时完成队列并明说。导入提示区分已挂上与已保存未挂上。
- 为什么改：副标题把 AI 生成示意说成真实上身，夸大；导入结果以前只落 tryon-results/，从未回写 tryOnPhotoHash，收藏封面、今日大卡与备份都按该哈希解析，离开试穿页这张图等于没挂上，导入成功是假完成。
- 影响页面：04 试穿页副标题一行，tryon 截图基准亮暗重录（consent 独立界面不受影响）；不改设计令牌、不改 Room 表结构（列已存在）、不改队列远端契约。真机导入整圈未验，荣耀先验不推一加不升 stable。
- 谁确认：用户 2026-12-20 派工信任批 P0-4，只碰试穿，独立草稿 PR；codex 出方案与终审绑定 head 记录在 PR。
- 关联 PR：本 PR（Closes #309）。

## 2026-12-21 衣橱筛选优化到一行（Issue #361）

- 改了什么：02 衣橱顶部展开态改为搜索框加筛选钮一行，品类、季节、色系、参数、排序全部进底部抽屉草稿态（应用一次提交，取消、点外、返回丢弃，重置只清草稿不清搜索词）；下滑累计满 48dp 后搜索与筛选双图标收进右上角标题行并排，各 48x48dp 热区、27dp 圆钮，筛选角标只数已应用筛选（含品类与参数，不含搜索词），非默认排序单独胶囊摘要；已选胶囊行有筛选才出现、横滑单行、清空固定可见、随网格滚动；有搜索词也可收起，点放大镜展开聚焦原词。筛选图标用用户确认的生成图裁切亮暗两版入仓（白圆驼棕漏斗、黑圆奶油漏斗，透明底等尺寸）。docs/design-spec.md、docs/ELEMENT-CONTRACT-361x800.md、docs/ENGINEERING-SPECS.md 同步新结构。
- 为什么改：用户 2026-12-21 真机反馈筛选区仍是两行，与 2026-12-20 已确认方案 A 不符；同日裁决下滑后筛选像搜索一样收缩到右上角图标。
- 影响页面：02 衣橱展开、收起、抽屉三态 361x800 亮暗基准随 PR 重录；不改导航、底栏、数据层。合入后不发版，等用户白天真机反馈，荣耀与一加真机未验。
- 谁确认：用户 2026-12-21 批准推进并定版两状态与图标；codex 评审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #361）。
## 2026-12-21 录入分流口径统一与 20 件样本测量（Issue #300，父 #296）

- 改了什么：分流口径定版登记 docs/ENTRY-MEASURE-300.md：高置信全进待确认总览一键批量确认、不直入库，中置信必填必核对，季节等必填缺失留队列，B 手动必须有照片（PR #304 已落地）。核代码发现连拍/相册汇总仍高置信直入库写 Room，与裁决不一致，本 PR 修齐：汇总提交一律入队、汇总页只报待确认与失败、删除直入库列与查看并修改入口和待确认直入库汇总死状态，录入进度计数识别一律进待确认；旧版已直入库且提交中断的件凭 Room 证据对账剔除，不补队列造重复。FLOW-DESIGN-SPEC 16/17 节、design-spec、ci-spec、DEVICE-SELF-CHECK、LAZY-LIST-BASELINE、INDEX 同步现行口径，历史条目不改。20 件固定样本测量方法、计数口径与可测验收写入 ENTRY-MEASURE-300.md：确认段 ≤120 秒、点击 ≤25、高置信批量确认率 ≥90%、单件徽标 ≤4，自动化计数脚本 scripts/entry-measure-300.py 加 CI 自测，EntryMeasure300Test 与脚本共用合成夹具数值（ready 14、跳过 6、徽标上限 2、点击估算 18）。
- 为什么改：用户 2026-12-20 确认 A+C 并裁决分流口径，A（PR #302）、C 加 ready gate（PR #303）、B（PR #304）已合入后收尾统一；拍照直入库与标签包全进待确认两套口径并存会让朋友在总览看不到高置信件、批量确认率也无从测量。目标数值先写成可测验收，合成夹具只验算术，不冒充真机达成。
- 影响页面：16 连拍汇总文案与去向、17 待确认总览（口径不变）、06 录入进度计数；不改设计令牌、不改 Room 结构、不改标签包契约。汇总态无既有截图基准，本 PR 不改版式只改文案与去向，屏测断言新文案。真机未测：荣耀 20 件样本实测未跑，确认段耗时、点击、高置信批量率、徽标上限均未测，不写达标；门槛 0.9/0.7 校准等样本改值率数据。
- 谁确认：用户 2026-12-20 确认 A+C 方案与分流裁决，派工收尾；codex 独立会话 bootstrap 与终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #300，Refs #296）。

## 2026-12-21 整屏基准录制环境变更批准（Issue #291，PR #295）

- 改了什么：今日页整屏基准 today-light-full.png、today-dark-full.png 随底栏方案 A 更新时录制环境与上一基准不同，状态栏图标形态变化（电量问号变 3G 信号形态），时钟 09:30、1264x2800、density 560 不变。相对上一基准通道差大于 12 的差异亮色 22.0736%、暗色 27.2152%；区域分解亮色状态栏 12.7771%、内容区 21.6594%、底栏区 29.4141%，暗色 12.9091%、23.3962%、59.1921%。同环境成对证据为 Roborazzi today-content main 基准对本 PR 基准：亮总差异 2.4543%、暗 2.8525%，上方 85% 内容区 0.0000% 双份，差异全在底部 15% 底栏区。
- 为什么改：底栏方案 A 是用户 2026-12-20 已批准设计变更，整屏基准必须随之更新；录制环境差异使整屏逐像素差异主体来自字体与照片渲染及状态栏形态，不是界面回归。环境变更在此明确批准并同步 fullscreen README 配置记录，后续整屏基准以本次环境为准，换环境仍须单独记录批准。
- 影响页面：01 今日整屏基准亮暗双份；界面代码与 361x800 基准口径不变。荣耀与一加真机未验，合入不等于发版。
- 谁确认：用户 2026-12-20 确认方案 A；2026-12-21 合入冲刺裁决环境基准审批口径写入 PR 描述并同步本记录，codex 终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #291）。
## 2026-12-20 录入 B 手动添加备选入口复用一屏（Issue #299，父 #296）

- 改了什么：06 录入页主按钮下加次级入口手动添加拍一张或选一张，照片落盘后不走识别直接进 17 一屏空表单，必填品类含子品类、名称、季节三项全空自己填；必须有照片，不做无照片件，取消拍或选不建件；16 录入页与汇总的识别失败件给手动填这一件出口，成功后离开草稿。手动件进同一待确认队列、同一确认入库路，与识别件同库同推荐；同一张照片已在待确认打开那件继续填，已在衣橱不建第二件；多图封面复用待确认角度图与点选设封面口径。不新增尺码、价格、品牌等收集字段，不改存储结构。docs/FLOW-DESIGN-SPEC.md 16 节同步。A 一屏 PR #302 已合入 main，本 PR 变基 main 后合。
- 为什么改：用户确认 A+C 重设计且 B 手动为备选，识别拿不准或失败时朋友能自己填，不被识别堵住。
- 影响页面：06 录入次级入口、16 录入失败出口、17 待确认直达空表单；361x800 亮暗截图基准与对比图已补（docs/pr-evidence/299-*），真机未验。
- 谁确认：用户 2026-12-20 确认 A+C 方案与 B 必须有照片裁决，派工落码。
- 关联 PR：本 PR（Closes #299，Refs #296）。

## 2026-12-20 录入一屏确认三层参数（Issue #298，父 #296）

- 改了什么：待确认逐件表单与编辑页共用参数组件改三层，必填品类含子品类/名称/季节就近缺失提示，预填 11 项按品类最多 6 胶囊请核对排前，低于 0.7 建议点按填入，更多参数折叠计数且展开只露已填与请核对行（显示全部保留编辑补参），跳过这件留队列，确认吸底触摸不小于 44dp；docs/TAG-PARAMS-SPEC.md 交互节同步。
- 为什么改：用户确认 A+C 重设计，逐件长表单一屏看不完确认在屏外；裁决中置信必填必核对可选跳过、季节缺失暂不确定留队列。
- 影响页面：17 待确认逐件表单、20 编辑参数区；不改存储结构。361x800 亮暗对比证据已补（docs/pr-evidence/298-onescreen-compare-light.png 与 298-onescreen-compare-dark.png，左 main 基准右本 PR 重录基准），361x681 折叠断言保留、整表单零滚动与真机未验。截图复查修两处可见缺陷：季节不确定时标签两行叠排（季节/请核对，行高不增）加行距收紧，核对无误按钮在 361 宽完整显示不截断；底部逐件导航内边距收紧并锁单行，删除这件不折行；两处 bounds 断言进 361x681 与 361x800 单测，detail 与 multi 亮暗基准重录。
- 谁确认：用户 2026-12-20 确认方案与裁决。
- 关联 PR：本 PR（Closes #298，Refs #296）。
## 2026-12-20 洗牌去掉五部位硬门槛，复用今日成套门槛（Issue #307，信任批 P0-1）

- 改了什么：洗牌牌组复用今日成套门槛（#232），上装加下装或连衣裙成立即可洗，外套、鞋、包与配饰有则加，少于 5 件照常进牌组；ShuffleController 接受 1 到 5 件，锁定改按部位存，不含该部位的套不注入锁定件，选中位置切套钳制，保存态升 schema 2 全量保存锁定单品 id（含休眠锁），旧 schema 1 存档按 id 兼容恢复。洗牌 hero 非演示态改真实单品照片拼图，按实际件数 1 全幅、2 并排、3 左大右二、4 四宫格、5 左大右四，缺图单品图示占位，徽标改本套单品，不冒充 AI 试穿；演示态保持演示图与标注。空状态文案改与今日门槛一致。
- 为什么改：今日门槛已在 #232 放宽，但洗牌仍只收恰好 5 件，衣橱只有上装加下装时洗牌永远空状态，与今日页口径矛盾，属信任批 P0。
- 影响页面：05 洗牌内容态 hero 与空状态文案，361x800 亮暗基准 shuffle-real 与 shuffle-empty 随 PR 重录；不改设计令牌、不改 Room。锁定抽屉部位标签在 WenwenApp 按下标写死，少件套标签可能错位，本 PR disjoint 不碰 WenwenApp，已登记跟进。真机未验，荣耀先验不推一加不升 stable。
- 谁确认：用户 2026-12-20 信任批派工 P0-1；codex 独立会话出方案评审，终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #307）。合入后不发版，真机未验。

## 2026-12-20 信任批 P0-5：拍今日穿搭降承诺改名拍上身照片（Issue #311）

- 改了什么：06 录入四宫格第三格「拍今日穿搭（拍下上身效果/拍完逐件核对）」改名「拍上身照片（记录衣服穿着效果/每张只核对一件）」，读屏文案同步；待确认识别行「演示识别：穿搭拆分未接真 AI，先按一件确认」改「演示识别：上身照生成一件待确认」，演示识别标注保留。内部枚举 ImportEntry.OUTFIT_PHOTO 与 CaptureSource.OUTFIT_SPLIT 同步改名 WORN_SINGLE，注释不再写拆分；来源不落盘、备份与深链不引用枚举名，改名不影响草稿恢复。FLOW-DESIGN-SPEC、design-spec、ENGINEERING-SPECS、IMPLEMENTATION-PLAN-DETAILED 现行口径同步新名，历史条目不改写。今日页「今日穿搭」标题是每日推荐页，不在本条范围。
- 为什么改：旧名承诺一张上身照整套拆多件逐件核对，实际一张照片只生成一件待确认且是演示识别，入口承诺大于实际，损耗信任。降承诺只说现在真能做到的事：拍身上衣服的样子，每张按一件核对确认。
- 影响页面：06 录入入口格文案与读屏、17 待确认识别行一句，361x800 录入页亮暗基准随 PR 重录；拍照与待确认流程、设计令牌、Room、标签包契约不变。真机未验，荣耀先验不推一加不升 stable。
- 谁确认：信任批 P0-5 派工（Issue #311）；codex 双会话评审文案与范围，结论记录在 PR，合入走第十二节门禁，未合入前保持草稿。
- 关联 PR：本 PR（Closes #311）。

## 2026-12-20 衣橱搜索胶囊常驻头部与下滑收图标（Issue #255）

- 改了什么：02 衣橱标题行、33dp 搜索胶囊与筛选行提出三列网格做常驻层，间距逐段对齐原结构项，展开态与原亮暗基准零差异。下滑累计 24dp 且无搜索词、未聚焦输入时胶囊收成标题行放大镜圆钮（与录入、设置圆钮同为 27dp、间距 10dp），上滑真实回顶或点圆钮原地展开，点圆钮展开落稳后聚焦弹键盘不滚回顶部；有搜索词或正在输入不收；筛选行始终常驻；减少动效开启时直接切换。网格滚动锚点结构升版本 2（网格内只剩警告行），旧版本锚点按 id 优先、序号迁移，旧保存态缺版本字段按版本 1 读。
- 为什么改：用户 2026-12-20 确认 fluxdo 式常驻搜索效果图并要求开 PR 落码；原搜索与筛选随网格滚走，下滑后找不到搜索，收起后网格多露一行衣服。
- 影响页面：02 衣橱，361x800 新增收起态亮暗基准，展开态沿用 wardrobe-content 亮暗基准；避开字体 #288 与组件 #289 热点，只在 WenwenApp 加一行减少动效接线。真机手感、键盘避让未验，荣耀先验不推一加不升 stable。
- 谁确认：用户 2026-12-20 要求开 PR 就开；codex 单会话绑定本 PR 出方案与终审，结论绑定 head 记录在 PR。
- 关联 PR：本 PR（Refs #255）。
## 2026-12-20 录入参数 A+C 第一段：必填三项对齐、ready gate 与批量总览（Issue #296/#297）

- 改了什么：必填口径统一为三项封顶，品类（含子品类，同一行）、名称、季节，修 FLOW-DESIGN-SPEC 17 节旧文必填两项（品类、季节）与 TAG-PARAMS-SPEC、MUSE-IMPORT-SPEC 的冲突，DEVICE-SELF-CHECK 与 ELEMENT-CONTRACT 同步三项口径，历史条目不改。字段级已核对状态与批量 ready gate：中置信（0.7–0.9）必填预填但未明确核对的件不进批量确认，逐件改值或点核对无误接受原值后才 ready；接受原值复用现有存储，清不确定标记并把来源记朋友修改，队列落盘与参数 JSON 本来就存这两处，无 Room 迁移、无队列格式变化，重启与重导不回退。批量确认只确认 ready 件，底部主按钮预告确认 N 件、跳过 M 件并明示缺必填与待核对构成，季节等必填缺失暂不确定的件留队列。C 批量总览：待确认队列非空时录入页主按钮升第一行动先去核对，总览底部批量确认主按钮不用先进批量模式，总览行加季节、色系、风格速览，请核对徽标只计必填层与自动预填层已预填未核对字段，折叠高级层与缺必填不重复计。本段不做 A 一屏确认表单重排，不做 B 手动录入（B 必须有照片，后段）。
- 为什么改：用户确认 A+C 方案并裁决高置信全进总览一键确认、中置信必填必核对可选跳过、季节缺失暂不确定留队列；现状批量确认只拦缺必填，中置信必填没核对也能整批入库，总览批量入口要先进批量模式再全选，行内看不到季节色系风格，徽标把高级层与身份层重复计数。
- 影响页面：06 录入主按钮（队列非空时）、17 待确认总览与逐件表单必填行核对无误入口，361x800 亮暗基准随 PR 重录；不改设计令牌、不改 Room、不改标签包契约。真机未验，荣耀先验不推一加不升 stable。
- 谁确认：用户 2026-12-20 确认 A+C 方案与上述裁决，派工第一段落码；codex 评审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Refs #296，Closes #297）。
## 2026-12-20 衣橱长按预览多图（Issue #292）

- 改了什么：02 衣橱长按单品不再只弹下拉菜单，改为居中大卡预览浮层且松手保留；宿主按单品 id 读照片组，先显封面再补齐，预览内左右滑多图、页码与角度说明同步，只预载相邻页。卡片显示名称、品类季节颜色与最多 3 个已有标签；底部主按钮查看详情，右上更多收纳用它搭、编辑、删除，删除红色最后、二次确认并走既有撤销条。长按成功轻震，滚动不误开；TalkBack 卡片自定义动作预览/详情/编辑/用它搭/删除，预览内上一张/下一张/关闭；减少动效时翻图直接切换。
- 为什么改：用户真机 54 件衣橱想看多角度图必须逐件进详情切换，路径太长；调研 fluxdo/iOS 上下文菜单/Material 3 后确认松手消失的按住预览无法承载多图滑动，用户 2026-12-20 确认居中大卡松手保留方案并要求建 Issue 跟踪落码。
- 影响页面：02 衣橱长按交互与预览浮层，361x800 亮暗证据随 PR；不改设计令牌、不改数据结构。与搜索胶囊 #290、底栏 A 同改衣橱/导航热点串行变基。真机手感、TalkBack、荣耀与一加未验。
- 谁确认：用户 2026-12-20 确认方案并派工；codex 终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #292）。

## 2026-12-20 喜欢与收藏合并为单页双分段（Issue #294）

- 改了什么：10 收藏与 15 喜欢两页合并为「搭配收藏」单页双分段，统一标题 28sp、副题「收藏 N 套 · 喜欢 M 套」、同一返回箭头，分段顺序固定 [收藏搭配 | 喜欢的搭配] 切分段不跳页不进返回栈；卡片统一封面加小图条形态，收藏书签、喜欢爱心区分，移除按钮分开带撤销，删一个列表不影响另一个；收藏页场景筛选 [全部/日常/通勤/约会] 删除（无真场景字段，假推断）；收藏空态改指搭配页保存；旧收藏/喜欢路由作入口兼容别名映射到合并页对应分段，导航保存态升 v2 带分段字段，v1 旧保存态双页同栈恢复为一页。
- 为什么改：用户 2026-12-20 真机反馈两页跳转断档，标题字号、分段顺序、卡片形态不一致，应是同一 tab 下两个内容；效果图同图对比经用户确认后落码。
- 影响页面：10/15 合并页；搭配页双入口合并一卡默认收藏分段，洗牌、试穿、详情常搭入口落对应分段；双分段各自保留滚动与撤销。数据双列表不合并。361x800 亮暗截图基准 likes/favorites 系列重录。真机未验，荣耀先验。
- 谁确认：用户 2026-12-20 21:40 确认效果图开始落码；codex 讨论（缓存率 89.3%）定标题「搭配收藏」、场景筛选直接删、搭配页双入口合并一卡、移除明确 44dp 文字按钮图标只作状态。
- 关联 PR：本 PR（Closes #294）。

## 2026-12-20 试穿队列 Supabase 存储、照片标记缓存与 App 对齐

- 改了什么：workers/tryon-queue 新增 Supabase 存储适配（PostgREST 加 Storage REST，service_role 只走 Worker 密钥，表与 RPC 与私有桶定义在 supabase/schema.sql，RLS 全锁无策略，RPC 原子领取与状态转移表、删除 outbox、服务端同意、每日用量硬停），DO 加 KV 与 D1 加 R2 备选保留不删；照片标记缓存可选默认关，App 与 Worker 按 Worker 接口统一契约（标记 mk_ 随机串、设备标识 dev_ 本机生成不进备份、同意分次登记 queue v1 与 marker_person/marker_item v2、清单核对 hits/missing、缺失逐张补传、逐个撤销带 deletionPending 与 404 已删确认、建请求 meta 带 deviceId/consentVersion/schemaVersion 2 与 markerId）。App 隐私页加人物照与单品照缓存双开关（默认关、文案 v2 分开同意），换图删图删单品清空数据撤销标记，轮询退避 20 秒翻倍封顶 5 分钟。七条 P0 落点为限流熔断开关、显式路由与字段白名单、原子 claim、状态表、outbox 删除、服务端同意、超额硬停。Wangmin 评审五条 P1 修复：建请求与建标记在存储层同事务复核同意（撤回竞态不留活记录）、过期与撤销先写删除 outbox 并保留标记行至对象确认删除、旧同意登记不能覆盖撤回且旧撤回不能覆盖新登记（墓碑加时间戳守卫）、终态同转移清任务与标记元数据；随修 ack 严格校验、负用量拒绝、通用转移不可领取、关缓存仍可撤销标记。新增 docs/TRYON-SUPABASE-MARKER.md 并在 docs/TRYON-SEMI-AUTO-QUEUE.md 补第 13 节。Worker node --test 83 个全过；App 标记单测随 PR CI 验证。
- 为什么改：用户 2026-12-20 选半自动加 Supabase 试一下，并提出本地标记引用云端缓存减少重复传照片；codex 讨论结论为标记做队列可选缓存、不做跨设备同步与结果复用，七条 P0 为落码必改项。两线接口形状不一致（App 批量 photo-cache 与 Worker 标记接口），集成时以带设备绑定与服务端同意的 Worker 接口为准统一。
- 影响页面：隐私与数据页新增两个缓存开关行与同意弹窗，试穿页轮询间隔变化；不改设计令牌。私有桶 tryon-private 已建并确认非公开；未部署 Worker、未执行建表 RPC、未绑卡，标记缓存默认关，朋友知情同意未确认不启用上传，Supabase 额度与 RLS 实测、电信直连、真机整圈未验。
- 谁确认：用户 2026-12-20 派工实现与集成收口；同意文案版本 2 与标记缓存启用待朋友确认后冻结。
- 关联 PR：Refs #261 #264 #265 #267，本 PR 链接见 PR 描述。
## 2026-12-20 发版自动化：版本号与更新日志合入 main 自动触发 CI 发版（Issue #285）

- 改了什么：新增 `.github/workflows/auto-release.yml` 与 `scripts/detect-release-version.py`（带自测）：CHANGELOG 合入 main 后自动检测新测试版，detect 把全部待发 tag 按升序一次打齐（绑版本标题去草稿后的引入提交、已有 tag 不移位、失败立即停高版不越过低版），逐版本矩阵腿同工作流调用可复用的 `release.yml` 构建签名发布，再同步 test 更新渠道。终审修复口径：矩阵 fail-fast 关闭，低版失败被高版渠道越过仍按半成品补齐不永久漏发；完整 Release 三处同一资产一致性口径（`scripts/verify-release-assets.py` 与 `scripts/list-complete-releases.py`：非草稿、精确 APK 名、清单字段/渠道/versionCode 推导/APK 哈希大小/签名全对），clobber 混批资产判不完整，源码与更新仓 Release 都草稿暂存传完转正式；自动链路强制 test 渠道，清单写 stable 拒绝；手动 tag 与自动调用同一并发组；渠道读不到时最新完整版纳入补同步；并发重试同 versionCode 异名拒绝；草稿标题不绑提交；detect 查更新仓逐版完整性与清单批次，低版同步失败被高版渠道越过不退出补齐集；更新仓已有资产与源码逐字节同批才复用，旧批次失配 clobber 换新后才提交渠道清单；同步前校验源码 Release 非草稿，草稿不进公开渠道；同版换批渠道清单提交失败时 detect 核对渠道清单原文哈希与源码批次、失配不退出补齐集，并发重试同版旧批次不算已同步；更新仓同 tag 资产修改自动手动互斥（publish-channel 与手动发版同一并发组，publish 脚本更新仓锁 ref 持锁下载与改资产、超时不无锁发布、永不自动打破过期锁 fail-closed 人工清理（在途写入无法隔离）、疑似死锁阈值 PUBLISH_LOCK_STALE_SECONDS 非法值（0、负数、前导零 08、非数字、超大溢出）启动即 fail-closed 拒绝不静默回退默认（未设或空值走默认 1800 秒；锁龄恰等于阈值、锁时间戳在未来或解析失败（空、非数字、前导零 08/0008/010 等非规范十进制）都按活锁等待超时，不误判疑似死锁，前导零不进 bash 八进制算术）、持锁后台续租保持锁龄新鲜防活锁误判疑似死锁、写前隔离校验锁丢失停写）；渠道已引用本版且更新仓资产与源码不同批（或不完整、缺失无法证明同批）时 fail-closed 拒绝原地换批并要求新版本（转草稿 404 与保持公开逐件 clobber 失配窗口都不走），下载现有资产失败不误判不同批覆盖；每一步远端写前隔离校验，丢锁后禁止任何写含回滚。首候选稳定版一律不发且其下旧测试版截断，草稿标题永不自动发。`release.yml` 增加 workflow_call 入口（tag、绑定提交、期望渠道），原 tag 推送触发保留给稳定版与手动补发。`scripts/publish-update-channel.sh` 支持 `UPDATES_REPO_TOKEN` 与 `EXPECTED_CHANNEL`，渠道防倒退以克隆到的更新仓清单为准、损坏报错不覆盖、并发顶掉后重判。发版脚本自测挂进 CI Screenshot tests job 自动回归。
- 为什么改：用户 2026-12-20 提出版本号跟更新日志合入后自动触发工作流发版，省掉手动打 tag 与手动同步渠道两步。
- 影响页面：不涉及界面；影响发版流程。跨仓令牌未配置前渠道同步仍需手动一步，工作流会明示警告不假装已同步；稳定版不自动发，朋友机渠道防误发。真机验收口径不变。
- 谁确认：用户 2026-12-20 19:36 提出并要求建 Issue 跟踪实现；codex 终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Refs #285，真实发版验证后关闭）。
## 2026-12-20 Material 3 组件逐步替换第一批：令牌映射与主次按钮收敛（Issue #124）

- 改了什么：Theme 色彩角色映射补 surfaceContainerLow、surfaceContainer、surfaceContainerHigh、surfaceTint，全部走现有 surface 令牌，不改任何令牌数值；AlertDialog、DropdownMenu 等走默认容器角色的弹层底色不再漏 Material 3 默认紫灰；现有两个 ModalBottomSheet 显式传 containerColor = pageBackground，不受本次默认角色映射影响。error、outline、primaryContainer 等角色暂缓映射：令牌没有错误色语义，outline 改浅色会明显改变描边边界，随各自消费者迁移时再映射并登记。共享主按钮内部换 Material 3 Button、次按钮换 OutlinedButton，几何与语义保持原契约（主 56dp、次 48dp、禁用背景透明度 0.4 文字原色、loading 禁重复点击）；Flow 与 Selector 两套重复主次按钮改委托共享件，只保留 52/48dp 高与左右 20dp 文字内边距差异。Chip、Card、标题栏、BasicTextField、自绘 Switch、底栏本批不动：胶囊三套实现还有对齐、描边、未选中文字色差异，FilterChip 内边距与触摸区需单独量测；Card 内容重叠契约与嵌套点击需单独处理。
- 为什么改：用户 2026-12-20 认可 Material 3 官方组件逐步替换方向（Issue #124 评论定版顺序：先合并重复 primitive 保留参数差异，再标题栏与图标按钮、Dialog 专用按钮、输入框包装；不换整库、不全量重写），本次派工做最小安全一批。codex 方案评审（Wangmin gpt-6.2-sol high）建议首批收敛到主题映射与主次按钮、Chip 与 Card 后续批次，本 PR 按此落码。
- 影响页面：全部使用共享、Flow、Selector 主次按钮的页面（今日、衣橱、搭配、收藏、喜欢、录入、待确认、选择器、锁定抽屉、编辑、定版、设置等）按钮内部实现变化，版式契约不变；走默认容器角色的 AlertDialog、DropdownMenu 弹层底色由默认紫灰改为 surface 令牌，属预期颜色修复；显式覆盖 containerColor 的 ModalBottomSheet 不变。361x800 亮暗截图证据随 PR，真机 TalkBack 与按下态未验，荣耀先验不推一加不升 stable。
- 谁确认：用户 2026-12-20 认可方向并派工本线；codex 方案评审结论与终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Refs #124）。
## 2026-12-20 底栏四 Tab 加中间凸起加号总入口方案 A（Issue #291）

- 改了什么：底部导航由三 Tab 改为四 Tab（今日、衣橱、搭配、设置），衣橱与搭配之间加中间凸起加号录入总入口，替代此前三 Tab 封顶、设置作为衣橱二级页、衣橱顶栏加号和设置圆钮的规则；不加社区和商城口径不变。五槽位均分栏宽，药丸 76x52 改 56x52，加号驼棕圆钮 56dp 凸起 8dp、待确认粉点 10dp，新增令牌 bottomBarAdd、onBottomBarAdd、bottomBarAddBorder 与 BottomBar.addButtonSize、addButtonProtrusion、addIconSize、addDotSize、slotCount，栏高 64、底距 12、栏体总占用 76、内容留白 92 不变。加号抽屉五入口（录入衣服、Muse 标签包、连拍录入、相册批量、待确认带件数）只接真实流程，Muse 进度与摘要仍由录入页承载；抽屉关闭不改导航栈，从抽屉进二级页返回落回打开抽屉的根页。导航三栈扩四栈，状态 schema v1 迁移 v2：旧栈设置段移入设置栈、多段优先当前栈；设置根页无返回箭头且系统返回回今日，今日根页返回退出，再点当前 Tab 回本栈根页，二级页无底栏。衣橱右上加号和齿轮去重删除。同步 AGENTS、design-spec、ELEMENT-CONTRACT-361x800、DESIGN-TOKENS、DesignTokens 双份、DEVICE-SELF-CHECK、TEST-PLAN、UI-SPECS 现行口径，历史条目不改写。
- 为什么改：用户 2026-12-20 发酷安截图反馈底栏操作栏优化成四个、设置单独一个、添加入口放中间作录入总入口，原衣橱右上入口在边上奇怪难按；方案图三选一确认方案 A 凸起圆钮加抽屉。
- 影响页面：01 今日、02 衣橱、03 搭配、09 设置四根页底栏与加号抽屉打开态，361x800 亮暗基准更新；设置二级页返回路径改回设置根页。真机未验，荣耀 Magic6 先验单手按加号、底栏不遮内容、返回手势，一加未验不推朋友不升 stable。
- 谁确认：用户 2026-12-20 确认方案 A 并派工实现；codex 终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #291）。

## 2026-12-20 内容字体滑杆（Issue #122，父 #124）

- 改了什么：27 主题外观新增内容字体大小滑杆，照 fluxdo 口径 80%–140%、5% 步进、默认 100%，拖动即时生效并存本机重启保留，备份可选字段带上、旧备份缺字段恢复保留本机值，普通恢复/撤销与启动恢复中断备份后都同步倍率到主题与设置页。只缩放内容文字：主题层只提供倍率，单品名、标签、AI 理由、说明等内容调用点用 scaledContent 同乘字号与行高（今日单品条、衣橱网格、搭配卡、搭配槽位与选择器单品名、试穿横条/图层/分解单品名、洗牌单品名、#301 合并后的我的搭配卡片名、单品详情标题与字段值、设置预览）；不改 LocalDensity/系统 fontScale，按钮、角标、底栏与设置行等界面小字保持设计默认。内容正文基准 body 15sp，caption 13sp 辅助说明保留不整体抬高，默认 100% 外观不变。滑杆卡带衣服名与 15sp 说明预览、80/100/140 按数值位置刻度（100% 在三分之一处）与 TalkBack 实际百分比。玻璃特效本次延后，不混入本 PR。
- 为什么改：用户真机觉得部分字看着小，2026-12-20 裁决照搬 fluxdo 内容字体滑杆、主题阶段先做字体玻璃延后；无全局最小字号硬抬，避免破坏设计对齐。
- 影响页面：27 主题外观新增滑杆卡（此前无 Roborazzi 基准，本 PR 新增亮暗 100/140 基准并接 CI Test 作业 recordRoborazzi 渲染逐字节对比持续门禁，与长按预览同口径；今日整屏走同环境 base/head 成对 AVD 录图对比）；默认 100% 时其余页面版式不变，调大后已迁移内容文字放大、单行省略与固定高度容器可能截断需真机抽检，未迁移的长正文 13sp 调用点逐页量测登记 #122 后续。荣耀先验，不推一加不升 stable。
- 谁确认：用户 2026-12-20 20:43 定先字体、玻璃延后；codex 方案与终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Refs #122、Refs #124）。

## 2026-12-20 一件多图封面段4备份恢复、文件清理与试穿用图（Issue #272，父 #268）

- 改了什么：备份格式升 v2，单品带 photos 照片组全行与全部角度图文件，旧 v1 备份恢复回填封面行、合并胜出保留本机角度图只对齐封面，v2 包在旧应用按太新拒绝；恢复校验封面恰一、封面哈希一致、同件活哈希不重复、照片 id 唯一、角度说明与种类合规，坏包整包拒绝。删图墓碑保留三十天，启动维护超期删行，文件按引用计数清理并保护待确认队列与草稿哈希，未知孤儿不自动批量删。试穿选图封面必带、每件至多补一张细节图或上身图，半自动与手动分享单品图至多 5 张封面优先，截断明示，手动指令标注每张角度；不改 workers 契约，与 PR #276 的 DO+KV 存储串行不重叠。
- 为什么改：段1-3 已合入多图数据、详情编辑与导入 v2，备份格式仍是 v1 会让旧应用静默丢角度图，删图文件永不回收，试穿只带封面认不清细节；段4 收尾这三处真实缺口。
- 影响页面：不涉及界面版式，无 361x800 亮暗对比；影响备份恢复、启动维护与试穿发图内容。真机未验，荣耀先验不推一加不升 stable。
- 谁确认：用户 2026-12-20 批准多图封面落码并派工段4；codex 方案评审结论与终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #272，Refs #268）。

## 2026-12-20 一件多图封面段2详情编辑与衣橱角标（Issue #270，父 #268）

- 改了什么：08 详情多图改左右滑轮播，页码点加当前/总数、角度说明左下胶囊、卡下 56dp 缩略图条（封面蜜桃粉描边加封面标、当前页驼色外描边），点缩略图跳转、长按设封面或删除，单图不显轮播控件版式不变；20 编辑加照片多选补到最多 9 张不抢封面，多图显角度图条，长按设封面、改角度说明与种类、左移右移排序、删除，删最后一张拦截、删封面递补提示新封面，改动即时生效可撤销且只有改过照片组才整组回写；02 衣橱多图卡片右下显张数角标，单图不显，今日搭配选择器收藏喜欢仍只显封面。照片仓库补张数流与改角度说明接口。轮播读屏自定义动作上一张、下一张、设为封面；减少动效开启时跳转直接切换。
- 为什么改：段1 数据层已合入（PR #274），朋友一件多角度图需要能在详情看全、编辑维护、衣橱一眼看出张数，日常页不增加操作负担。
- 影响页面：08 详情、20 编辑、02 衣橱，361x800 亮暗多图基准新增、单图基准不变；不碰标签包导入与待确认（段3 #271 已先合入，本分支变基其上）、不改 CHANGELOG 攒批发版汇总。真机未验，轮播与边缘返回手感待荣耀实测。
- 谁确认：用户 2026-12-20 批准多图封面分段落码；codex 方案评审双会话断流无完整结论已记录在 PR，终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #270，Refs #268）。

## 2026-12-20 Muse 标签包 v2 多图导入与待确认（Issue #271，父 #268）

- 改了什么：docs/MUSE-IMPORT-SPEC.md 升 v2：labels 每件 photos 数组（file 固定 photos/<id>-NN.<ext>、sortOrder 0 到 9999 同件不重复、isCover 每件恰好一个 true、caption 可选 1 到 30 字、kind FLAT/WORN/DETAIL/UNKNOWN 缺省 UNKNOWN）替代单 photo；限额 100 件、每件 9 张、总图 300 张、条目 304 个，单图与总量字节限额不变；v1 单图包继续导入转封面照片，v1/v2 字段混写整包拒绝。解析器整包拒绝零副作用口径不变并扩到多图（重复引用、同件重复哈希、封面不唯一、排序重复、caption 超长、kind 未知）。待确认保存全部角度图与封面选择，逐件表单角度图条点选设封面、总览多图张数角标，朋友改封面记 USER 来源，同包重导与旧快照不覆盖；确认入库单事务写全部照片行。判重只按封面哈希，角度图跨件共用不跳整件。新增 docs/schemas/muse-import-v2.schema.json，样例改 v2 两图；产包提示词要点写入 SPEC（仓库内无独立提示词文件，导出提示词另行同步新时间戳文件）。
- 为什么改：用户 2026-12-20 真机导入 54 件 108 图包撞 104 条目限额，一件一图丢角度图；段 1 数据层已合入，本段把导入与待确认接上多图，样本转换口径（sortOrder=0 作封面）一次进待确认。
- 影响页面：17 待确认逐件表单与总览（多图才显示，单图版式不变），361x800 亮暗新增多图基准；不碰详情、编辑、衣橱角标（段 2 #270 并行）。真机未验，不发版。
- 谁确认：用户 2026-12-20 批准多图封面落码并派工段 3；codex 方案评审两会话断流无完整结论已记录在 PR，按 #268 已定口径落码，终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #271，Refs #268）。

## 2026-12-20 试穿半自动队列旁聊领取规程与本地验证（Issue #266，父 #261）

- 改了什么：新增 docs/TRYON-OPERATOR-RUNBOOK.md 旁聊操作规程与 scripts/tryon-operator/ 零依赖 Node 领取工具（list/claim/download/result/fail/cleanup）。令牌只从环境变量读、不落盘不打印不进命令行，claimId 保管在 0600 本地状态文件不打印，照片只存本地临时目录、拒绝下载进 git 仓库、回传或失败后删除，HTTPS 强制且本机 HTTP 例外须显式开关并警告。新增本地端到端自检 e2e-local.mjs（MemoryStore 起真实接口，建请求到删除审计完整圈，含失败、取消竞态与负例）与单元测试，并接入 CI Screenshot tests job。规程写死：知情同意未确认不启用朋友上传、域名 workers.dev 先验证再议自定义域名、令牌生成与三处入机方式、无并存窗口的轮换口径、长时间无法生成等租约到期回队。docs/INDEX.md 补半自动契约与规程索引。
- 为什么改：用户 2026-12-20 裁决不绑卡先验证 Durable Objects 加 KV，Cloudflare 未连接不部署；段 5 旁聊规程先把领取、生成、回传、失败和删除核对写成固定动作，工具与自检在本地先证明完整圈和删除审计，部署后照规程验证清单执行。
- 影响页面：不涉及界面，无 361x800 亮暗对比；影响旁聊操作流程与 CI 脚本验证一步。不改 App 代码、Workers 接口和契约字段，不部署、不绑卡、不发版。
- 谁确认：用户 2026-12-20 裁决不绑卡先验证并派工本线；codex 方案评审双会话断流记录在 PR，终审绑定 PR head 记录在 PR。朋友知情同意、真实部署与电信直连未验。
- 关联 PR：本 PR（Refs #266，Refs #261）。
## 2026-12-20 试穿半自动队列 App 接线（Issue #264/#265，父 #261）

- 改了什么：App 接入半自动队列，默认未配置关闭，不影响手动队列。知情同意文案 v1 默认关闭、可撤回，同意记录只存本机；隐私与数据新增试穿队列配置（https 地址与 App 令牌用户填入，令牌 AndroidKeyStore 加密存私有目录，不写死生产地址和令牌）、同意状态与撤回、人物照选择更换删除；试穿页更多菜单新增上传队列、刷新、取消与诚实状态文案；上传前压缩重编码去 EXIF，multipart 幂等同 id；前台 20 秒轮询加手动刷新，结果下载校验（大小、文件头、哈希、真解码）导入 tryon-results 后 ack，ack 失败补发；失败与未配置退手动转发。隐私页照片文案同步为默认只存本机、同意后才上传。接口按已合入 Workers 形状对接，同意版本不上传。不改 Entities 和 Room，避开 #274 多图数据层。
- 为什么改：用户 2026-12-20 裁决不绑卡先验证 DO 加 KV，段 1 契约与段 2 Workers 已合入，本线做段 3 和段 4 App 接线。域名未定、未部署，朋友知情同意未确认，默认关闭只能在用户自己手机验。
- 影响页面：04 试穿更多菜单与同意弹窗、29 隐私与数据半自动区，361x800 亮暗截图证据随 PR；截图测试不注入控制器时原基准不变。真机、电信直连、朋友同意未验，不发版。
- 谁确认：用户 2026-12-20 裁决不绑卡先验证并派工本线；codex 方案会话断流记录在 PR，终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Refs #264、Refs #265、Refs #261）。

## 2026-12-20 试穿半自动队列契约、隐私与成本定版（Issue #262，父 #261）

- 改了什么：新增 docs/TRYON-SEMI-AUTO-QUEUE.md 定版段 1 契约：八状态状态机与朋友文案、App 与旁聊双侧接口表、双令牌分离、错误码与限额（单请求至多 6 图、单图 5 MB、总 15 MB、结果 8 MB、WebP/JPEG/PNG 文件头校验）、幂等、领取租约 2 小时回队、排队过期 7 天、结果保留 3 天、输入与结果删除和清扫审计、知情同意文案版本 1 与撤回、EXIF 最小化、Cloudflare 官方免费口径与超额行为（2026-12-20 查询，附官方链接）、每月 40 次估算假设、R2 加 D1 与 KV 与 Durable Objects 选型比较和推荐、待裁决清单。docs/TRYON-MANUAL-QUEUE.md 同步一句关系说明，手动队列保留为退路。不部署 Workers、不绑卡、不定域名、不改 App 代码和 workers 目录。
- 为什么改：用户 2026-12-20 选 A 先做半自动试穿队列再做第三期 #160，段 1 先把契约、隐私与成本定清，段 2 到段 5 冻结后只看契约落码。生成始终在旁聊、不用百炼，朋友知情同意未确认，R2 启用预计绑付款方式为官方两页合读的推断未实测，Workers 免费 CPU 解析大上传未实测。
- 影响页面：不涉及界面，无 361x800 亮暗对比；影响后续段 2 Workers 服务、段 3 App 上传与同意、段 4 轮询下载导入、段 5 旁聊规程、段 6 验收的对接口径。真机与朋友同意未验，不发版。
- 谁确认：用户 2026-12-20 批准段 1 契约线按最新 main 落码；保留时长、存储选型、域名、同意文案、人物照来源待用户裁决后回填。codex 方案会话断流记录在 PR，终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Closes #262，Refs #261）。
## 2026-12-20 一件多图封面段1数据层（Issue #269）

- 改了什么：Room v4 升 v5，新增 item_photos 表存一件多角度图（排序、封面标记、角度说明、种类），部分唯一索引保证每件恰好一张未删封面、同件未删哈希不重复；旧单图迁移回填为封面行，items.photo_hash 保留作封面缓存同事务双写，日常页读取不变。新增照片仓库事务接口（加图、删图递补、设封面、排序、换封面），最后一张不许删。不改界面，详情轮播、导入 v2、备份多图在后续段。
- 为什么改：用户 2026-12-20 真机导入 54 件 108 图包撞 104 条目限额，一件一图模型丢角度图，明确要求先实现多图封面。
- 影响页面：不涉及界面；数据层与迁移。真机未验。
- 谁确认：用户 2026-12-20 批准多图封面落码；codex 方案评审与终审记录在 PR。
- 关联 PR：本 PR（Closes #269，Refs #268）。

## 2026-12-20 确认批次撤销与设置重复入口清理（Issue #239）

- 改了什么：17 待确认批量确认入库可整批撤销，逐件先恢复待确认队列落盘、再软删本批新建 Room 行，确认前已存在的纠正件原行保留只回队列；部分失败逐件报数、失败件保留撤销条重试，重复撤销幂等，撤销后重新确认同 id 可行。09 设置每项只留一个入口：主题外观进 27（外观三档与减少动效开关只在 27）、每日搭配提醒进 23（开关与时间只在 23）、备份与恢复进 26（备份/恢复/存储/回收站只在 26），28 通知删每日搭配重复开关。减少动效补消费底栏药丸、今日大卡与洗牌拖动位移，文案改页面直接切换。25 关于反馈真接线，追加记录在本机 app 私有目录，不假装发送，写失败明示可重试。
- 为什么改：用户 2026-12-20 反馈 #239 批量撤销没做、设置假开关与重复入口、反馈未接线；codex 方案评审指出纠正件误删与无条件复活风险，按本批起始时间区分新建行与原行。
- 影响页面：17 待确认撤销条、09 设置、27/28 设置详情、01 今日大卡动效、05 洗牌动效、底栏动效；settings 亮暗基准重录，新增 flow-import-pending-batch-undo 亮暗基准，361x800 证据随 PR。进程在队列恢复与删库之间被杀时件同时在队列与衣橱，可重新确认收敛，不丢数据。真机未验，不发版。
- 谁确认：用户 2026-12-20 反馈派工 Issue #239 并批准本线落码；codex high 方案 B 完成、A 断流已记录，终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Refs #239）。
## 2026-12-20 Muse 标签包参数适用表方案 A（Issue #239）

- 改了什么：docs/MUSE-IMPORT-SPEC.md 词表映射节后新增「参数适用表（方案 A）」：41 个 params 字段对八个品类的适用表，分硬禁填（✕，解析器明文校验 12 个字段加 subcategory 跨组，填了整包拒绝）与软禁填（—，解析器不拦、不会整包拒绝，产包方不填）两层，许填（✓）看不准仍留空。给朋友 Muse 的标签包导出提示词另行同步生成新时间戳交付文件（不入仓，不在本 PR diff 内），插入鞋/包/配饰/服装分组适用表精简版与自检一条，旧文件不覆盖。
- 为什么改：鞋、包、配饰容易被误填袖长、领型、腰线等服装字段，硬禁字段一填整包拒绝、软禁字段污染待确认与推荐；产包方需要一张逐件可核对的适用表。用户 2026-12-20 批准线 C 整条方案 A。
- 影响页面：不涉及界面，无 361x800 亮暗对比；只改 docs/MUSE-IMPORT-SPEC.md 与 docs/SPEC-CHANGELOG.md，不改解析器与界面代码。真机与朋友真实包未验，不发版。
- 谁确认：用户 2026-12-20 批准整条；codex sol high 终审绑定 PR head 记录在 PR。
- 关联 PR：本 PR（Refs #239、Refs #240）。

## 2026-12-20 衣橱筛选下拉、长按编辑与风格移设置（Issue #236）

- 改了什么：02 衣橱筛选去横滚，固定高频一行排开：品类下拉、排序下拉、季节与色系直达、更多筛选二次点选（子品类/图案/场合）；长按操作单编辑/用它搭/删除，删除红色加统一确认弹窗，撤销保留；我的风格入口从衣橱网格移入 09 设置页，网格连续排单品；网格小字品类·季节·颜色，筛出件数，待确认横幅读真实队列，搜索扩到品类/季节/色系/图案/场合。
- 为什么改：用户 2026-12-20 反馈 #236：筛选横滚种类被挤，长按只有删除且弹窗丑，风格夹列表恒空态副标题硬编码占网格，网格信息少无排序与待确认入口。
- 影响页面：02 衣橱、09 设置亮暗；宿主 WenwenApp.kt 最小接线一处（待确认件数、长按编辑直达编辑页、用它搭带进搭配页对应部位），与搭配保存线 #235 文件不重叠，热点排队。
- 谁确认：用户 2026-12-20 反馈定版；codex high 方案与终审绑定 PR head 记录在 PR。真机长按删除撤销未验，不发版。
- 关联 PR：本 PR（Closes #236）。
## 2026-12-20 搭配保存不满五件、补全只填空与常驻操作条（Issue #235）

- 改了什么：03 搭配保存允许不满五件，至少选一件，配饰等部位可留空，一件没选才拦；删完成度百分比进度条与平铺图「1 / 1」假分页，预览卡改空部位提示。AI 补全只填空位，已选单品不论锁定与否都不换，补不上的空位留空报缺口，已选上衣不填连衣裙、已选连衣裙不填上衣；起始自动补全仍只走推荐管线，凑不齐一套留空不冒充。随机换一件真随机选未锁定部位和单品。锁定实心粉圆加「已锁定」标签和粉边框强区分。AI 补全与保存搭配并排常驻悬浮底栏上方（底距叠加导航栏与底栏总占用 76dp 再加 8dp），提示固定在操作条上方，随机换一件与查看预览留滚动区；三页底栏留白统一 92dp 令牌口径不变，搭配页滚动区不再被底栏遮挡高频按钮。
- 为什么改：用户真机反馈不满五件无法保存、完成度 80% 是伪指标、锁定图标差异小、五行把高频操作压到底栏下、AI 补全换全部未锁定、随机换一件其实是确定性轮换。
- 影响页面：03 搭配亮暗，预览卡、五行锁定态、常驻操作条；match-content/empty/real/error 亮暗基准随 PR 重录，361x800 证据随 PR。宿主 WenwenApp 不动，避开 #236 衣橱文件。真机拇指区操作未验，不发版。
- 谁确认：用户 2026-12-20 反馈派工 P0-4 Issue #235。codex high 方案 A 完成、B 断流已记录，终审绑定 PR head 记录在 PR。

## 2026-12-20 今日真实套门槛、换一套误记与天气诚实（Issue #232）

- 改了什么：成套门槛放宽为上装加下装或连衣裙成立，鞋、外套、包与配饰有则加，1 到 5 件都进今日页，拼图按实际件数；只有衣橱为空才回退演示 10 套并标演示，非空凑不齐明说缺的必需部位并给录入入口。换一套只换不记态度；喜欢、收藏、就穿这套三意图文案分开；移除大卡右上全屏与爱心，底部不喜欢/喜欢按钮与滑动同向飞出并可撤销（喜好分只反转这次操作，右滑落库喜欢标记一并取消，失败明说）。日期按真实日期生成，副标题加查看天气入口跳本地天气应用，没有天气应用明说，不再显示写死的 12°C。
- 为什么改：用户反馈衣橱 46 件今日仍是演示套，根因是推荐规则已放宽但宿主映射层卡死五部位、连衣裙整套丢弃；换一套偷记不喜欢污染推荐；天气与日期写死是假数据。假功能诚实，演示只在衣橱空。
- 影响页面：01 今日亮暗，标题行加查看天气入口、大卡去右上两钮、缺部位引导态、拼图按件数；洗牌拼图固定五槽位，牌组只收五件套，少件套只进今日页，凑不齐五件诚实空状态不崩。宿主 WenwenApp 传缺部位状态并过滤洗牌牌组，热点排队表登记为合入队列第 1 位（#234 PR #241 已合入释放），ScreenshotTest 同步串行。
- 谁确认：用户 2026-12-20 反馈派工 P0-1 Issue #232；codex high 方案评审（缺部位须接屏幕状态、撤销按单次操作、按钮统一飞出、天气查询与失败处理）已采纳，终审绑定 PR head 记录在 PR。真机 46 件真实套、天气跳转与无天气应用提示未验，不发版。

## 2026-12-19 Muse 标签包入口接线与四图标入共享集

- 改了什么：06 录入页新增 Muse 标签包导入行，系统文件选择、有界读包、整包校验进待确认、进度取消续导、汇总跳转待确认；import/warning/batch/select-all 四图标按共享集风格补齐 SVG 与 drawable，共享集 41 增至 45。
- 为什么改：Issue #222 入口接线收口，用户 2026-12-19 确认设计修正版；缺图标不顶替，确认后生成入仓。
- 影响页面：06 录入亮暗双份新增一行，主按钮下移；待确认组件图标后续接入。
- 确认：用户 2026-12-19 裁决季节四类、整包拒绝、门槛 0.9/0.7 并确认设计修正版落码。
- 关联 PR：本 PR（Closes #222）。
- 包大小上限：入口有界读上限 128MB（codex 终审内存 P2，整包驻留加解压缓冲，320MB 峰值风险），契约同步 128MB。

## 2026-12-19 Muse 结果包导入契约定版（Issue #218，父 #198）

- 改了什么：新增 docs/MUSE-IMPORT-SPEC.md 定版 .wenwen-muse 结果包契约：五类条目、manifest 与 labels 字段、词表键与 TAG-PARAMS-SPEC 及 ItemTagParams.kt 枚举完全一致、置信三档、checksums 逐文件 SHA-256、signature 只作完整性校验加来源标记、限额与路径规范化、判重幂等、朋友改值不被覆盖。新增 docs/schemas/muse-import-v1.schema.json 机器可读定义与 docs/schemas/examples/ 一件衣服最小包样例（照片不入仓、哈希占位）。不改代码、不改界面。
- 为什么改：朋友照片给 Muse 打标签后手动桥接导入，先定契约再分线实现，产包方与解析方只读契约就能独立对接。用户 2026-12-19 裁决四项：季节四类（四季通用写全四类，不写 ALL_SEASON）、包级校验不过整包拒绝零副作用、置信门槛 0.9 与 0.7 三档处理、签名降为完整性校验加来源标记不冒充来源可信。
- 影响页面：不涉及界面几何，无 361x800 亮暗对比；影响后续 #219 包解析、#220 待确认接入、#221 待确认界面、#222 入口接线的实现口径。真机与朋友真实照片准确率未验，不发版。
- 谁确认：用户 2026-12-19 按建议裁决并先出设计图；codex sol high 终审绑定 PR head 记录在 PR。

## 2026-12-19 长列表 Lazy 基础与基线（Issue #192 的 192a 段，父 #159）

- 改了什么：新增 ui/lazy/WenwenLazyList.kt 通用懒列（稳定 key 用业务 id、contentType 常量、底部留白默认令牌 92dp、header 段），新增 LazyListBaselineTest（首屏只组合可见项、稳定 key 增删不串位、留白令牌口径、已 Lazy 页稳定 key 审计、待接线集合页清单），新增 docs/LAZY-LIST-BASELINE.md 盘点已 Lazy 页、待 192b 接线页与短表单不强改理由。不改任何页面，不碰 #209/#210/#211 热点文件。
- 为什么改：治顺并行安排把 #192 拆 192a 基础与 192b 页面接线，192b 等 #187/#188/#191 合入后逐页做；先把 key/contentType/留白口径与门禁定一处，接线时页面不各写一份。
- 影响页面：不涉及界面几何，无 361x800 亮暗页面对比；影响后续收藏/喜欢/洗牌/试穿/搭配/待确认接线口径。真机滚动抽检在 192b 后，荣耀先验。
- 谁确认：用户 2026-12-19 定治顺多 PR 并行推进，补位线认领 192a。codex high 方案会话断流无结论已记录，终审绑定 PR head 记录在 PR。
## 2026-12-19 更新源入口接线（Issue #184 的 184b 接线段，父 #159）

- 改了什么：24 应用更新新增更新源行与三选弹窗（主源/GitHub/自定义反代前缀，自定义保存前校验、无效说明原因且保存不可用），源选择持久化重启保留，无存量偏好回退 GitHub、主源未通验不自动启用；宿主检查与下载改走 184a 带源入口，选源优先、传输失败自动切备用并提示「正在使用备用更新源检查」，都连不上平静文案「暂时没连上更新服务，稍后可重试」且保留上次日志，校验失败不切源；下载首选本次检查实际成功源，重启后清单不在内存先重新检查再下载；更新进行中拒绝切源。弹窗内明示泄露面：清单安装包公开、主源站长可见 IP 与升级时间、域名公开解析、校验失败不安装。
- 为什么改：184a 核心已合入但入口未接线，朋友不开代理仍检测不到新版本；今日状态线合入释放挂位后按三线规范补位 184b。
- 影响页面：24 应用更新新增一行与弹窗，361x800 亮暗证据随 PR；宿主 WenwenApp 只改更新段。域名与 fast1 映射未通验，电信直连真机实测才算通；真机未验，不发版。
- 谁确认：用户 2026-12-19 定治顺多 PR 并行与三线补位；codex high 方案裁决（默认 GitHub、弹窗三选、成功源传下载、忙碌拒绝切源）已采纳，终审绑定 PR head 记录在 PR。

## 2026-12-19 三线调度与交付节奏（Issue #203，父 #159）

- 改了什么：docs/DEV-ACCEPTANCE-PROCESS.md 新增第十三节：常驻 A 页面体验、B 能力实现、C 集成协调三线，最多两落码位三挂 PR 位，位释放后 5 分钟内按依赖与热点顺序自动补位；空转检测（认领 5 分钟开始证据、连续 10 分钟无证据提醒、再 5 分钟停滞补位、长评审 8 分钟心跳）；评审断流原会话重试一次仍无完整结论由第二会话接力新轮次，评审输入包固定字段；推 PR 前本地门禁清单；共享热点排队表登记父 Issue 固定评论及释放条件；CHANGELOG 攒批（功能 PR 描述标 release-note 或 no-release-note，发版汇总核对）；三线汇报固定格式与状态枚举。AGENTS.md 同步更新记录攒批与三线调度硬约束。
- 为什么改：治顺并行方案定版 14 PR 三线并行，执行初期只开一个 PR、协调线空转约 14–19 分钟；评审多次断流；导航 PR 测试截图多轮红在 CI 才发现；热点反复排队；汇报曾只报一个 PR。用户 2026-12-19 定先跟 codex 双会话讨论具体调整，讨论后尽快合入规范后续按此执行。双会话一致：三线是队列不是三个并发写入者、断流接力不继承半截结论、日志攒批须改 AGENTS 字面约定；分歧在阈值与汇报频率，定版取认领 5 分钟、10 分钟提醒、评审重试一次加 10 分钟接力、汇报 10 分钟汇总事件立即报。
- 影响页面：不涉及界面，无 361x800 亮暗截图；影响全部后续 PR 的调度、评审、本地门禁、热点排队、日志与汇报。不改变九步顺序与第十二节合入硬规则，补位接力攒批不能把未完成评审写成通过。在途 #199/#201/#202 合入后变基按新流程执行。
- 谁确认：用户 2026-12-19 明确讨论后尽快合入、后续按此执行；codex 双会话 high 讨论结论发父 Issue #159 评论，终审绑定 PR head 记录在 PR。

## 2026-12-19 更新源核心层（Issue #184 的 184a 核心段，父 #159）

- 改了什么：新增 update/UpdateSource.kt 源模型（Primary/GitHub/Custom、配置编码解码、自定义前缀校验、尝试顺序、每源超时、重定向校验、URL 生成与 apkUrl 允许源校验），UpdateClient 新增带源配置的 fetch/download（选源优先、传输失败切备用、校验失败不切源、下载整包重下清半包），传输层可注入假实现单测；UpdateManifest 新增带源校验重载，旧 validate 与旧 fetchManifest/downloadApk 签名保持 GitHub 单源行为不变。docs/UPDATE-CHANNEL.md 同步更新源规则。禁改 WenwenApp.kt 与设置页，入口接线在 184b。
- 为什么改：用户实测不开代理检测不到新版本，电信直连 GitHub 不通；方向定版主源 update.mar.localhost.cc 经 fast1 香港 CN2、GitHub 备用、自定义反代前缀，全部校验不放松。184a 先落核心与假传输层单测，可与 #183 导航基础并行，184b 等 #185 让出 WenwenApp.kt 后接线。
- 影响页面：不涉及界面，无 361x800 亮暗截图；影响 update 核心层与更新渠道文档。签名、哈希、包名、证书校验不放松。域名与 fast1 映射未验证，不写成已通，验收须电信直连真机；真机未验，不发版。
- 谁确认：用户 2026-12-19 定治顺并行方案，#184 拆 184a 核心与 184b 接线两 PR，184a 用 Refs #184 不关 Issue。codex high 方案与终审记录在 PR，终审绑定 PR head。

## 2026-12-19 全生产页面演示隔离回归（Issue #170 补齐，父 #158）

- 改了什么：复核发现 PR #175 只锁试穿路径，全生产页面隔离未闭合：13 我的风格生产默认演示画像且宿主未传状态、无演示标记，01 今日与今日组装默认演示 10 套加 isDemo=true，06 录入默认演示件数，16 连拍与 17 待确认默认演示队列，08 单品详情默认演示大衣。本 PR 把这些生产默认改成加载或风格数据不足的诚实状态，演示只留 Preview、截图与界面测试显式传参；新增 ProductionDemoIsolationTest 扫描全部生产默认参数不许演示状态或 isDemo=true、风格宿主段不许塞演示画像、Preview 与截图演示显式传参。今日真实单品不足回退演示 10 套带演示标记的定版规则不变，仍由宿主显式传状态与标记。不改布局几何与截图基准，不碰 WenwenApp 共享热点。
- 为什么改：第一批治假要求生产路径不以演示数据冒充真实成功；页面默认值是演示时，宿主漏传就会整页演示冒充真实，风格页已经实际发生。
- 影响页面：01 今日、06 录入、08 单品详情、13 我的风格、16 连拍、17 待确认与今日组装默认值；361x800 亮暗基准不变，演示截图改显式注入。真机未验，不发版。
- 谁确认：用户 2026-12-19 派工治假 8/8 收尾并关闭父 #158；codex high 方案与终审记录在 PR，终审绑定 PR head。

## 2026-12-19 今日页真实照片与收藏/喜欢回写诚实重试（Issue #169，父 #158）

- 改了什么：TodayItem 带 photoHash，宿主推荐管线从 Room 单品原样传递；真实套大卡不再显示演示模特图，有已保存试穿照片显示它，没有就拼五件真实单品照片，缺图浅米占位加共享 dress 图标与「暂无照片」，横条同口径，演示套保留演示素材并明示演示。推荐套稳定 id 按单品集合排序生成，同集合已保存过复用原行 id 与收藏/喜欢标记初值。收藏与爱心回写 Room：串行写，已有行只改标记保留锁定与试穿照片，第一次标记才建行，取消且无行不建空记录，成功才翻界面状态，失败明示可重试且状态不翻；演示套明示不能收藏不写 Room。衣橱读取失败今日页进错误态保留上一套真实套，重试重订 Room 真重读，不塞演示套；生产首帧未到显示加载不闪演示。每日 10 套左右滑与喜好收集口径不变。
- 为什么改：此前真实推荐套大卡和横条仍是演示图，收藏/喜欢只改内存重启就没，失败重试写死塞回演示套冒充恢复。第一批治假要求生产路径不以演示数据冒充真实成功，失败保留用户输入可重试。
- 影响页面：01 今日、导航宿主今日接线与推荐管线；数据层不改表，复用已有收藏/喜欢标记与仓储更新接口。361x800 亮暗证据随 PR。真机未验，不发版。
- 谁确认：用户 2026-12-19 要求三线并行开发，今日页真数据线 Issue #169。codex high 方案评审（稳定 id、合并已有搭配、失败回滚、占位不冒充）已采纳，终审绑定 PR head 记录在 PR。
## 2026-12-19 收藏页读真实搭配并可移除缺失引用（Issue #167，父 #158）

- 改了什么：10 收藏生产宿主改观察 Room 收藏流（observeFavoriteOutfits，只认 isFavorite，与喜欢双列表不合并），条目按 itemIds 对真实单品解析，封面优先试穿图否则第一件存在单品照片，小图最多四件存在单品，真实照片按 LIST 档共用 rememberItemPhoto 解码，缺图浅米占位加共享 dress 图标，不拿演示图顶替。计数报真实套数，生产无演示徽标；日期只报月日不冒充收藏时间（库里没有收藏时间字段）；详情行有 AI 理由显示一句理由，否则显示存在单品名。场景筛选确定性命中搭配名或单品标签才归类，判不出只在全部出现。首帧未到加载，空收藏诚实空态给去洗牌入口，收藏流与单品流分别记失败，失败且无可用数据显示错误态重新读取真重订两路 Flow，有旧数据保留内容并明示没能更新。移除只清 isFavorite 标记落库（updateFavorite），不删搭配、不动喜欢，成功靠收藏流发射消失，失败保留卡片明示可再试；长按或点爱心移除，五秒撤销把标记写回。引用已删单品卡上提示并给移除按钮，不进失效页。演示三套只留显式演示会话、Preview、截图与测试并带演示徽标，生产缺仓储进错误态不冒充演示，收藏移除不再读 RemovedOutfitPrefs 偏好。新增 favorites-real 与 favorites-empty 亮暗基准，favorites 演示基准改显式注入同步重录（计数由写死 6 套改真实 3 套）。终审修正：任一路 Flow 首帧未到且已失败进可重试错误态不无限加载；点收藏卡把所选搭配传试穿页展示（离开收藏/试穿清选择，分解视图少于 5 件留空位不崩）；撤销落库失败保留撤销入口可再试，撤销、重新读取与缺失卡移除热区补到 44dp；收藏封面试穿图只存 MAIN 档时列表解析回退 MAIN 不变占位；今日控制器放宽到至少一件后刷新今日截图 manifest 指纹（今日图本身不变，CI 零差异校验）。
- 为什么改：此前生产收藏页整页显示私有演示列表，搭配页保存落库的整套在收藏页读不到，移除只记偏好 id，计数写死与实际卡数不符。第一批治假要求生产路径不以演示数据冒充真实成功，失败保留用户输入可重试。
- 影响页面：10 收藏与导航宿主收藏接线（收藏流观察、移除与撤销落库、点卡传所选套进试穿）；04 试穿只加少于五件的分解空位与上身占位守卫，今日控制器只放宽件数下限，封面照片列表解析回退 MAIN 档；数据层不改表，复用 #163 收藏标记与仓储。喜欢页不碰。361x800 亮暗证据随 PR。真机未验，不发版。
- 谁确认：用户 2026-12-19 派工第一批治假并行线 B，Issue #167。codex high 方案评审（日期不冒充收藏时间、两路 Flow 分别记失败、长按撤销按设计规范、热区 44dp）已采纳，终审绑定 PR head 记录在 PR。

## 2026-12-19 试穿诚实失败与生产演示隔离（Issue #170，父 #158）

- 改了什么：04 试穿生产默认改为空状态、isDemo=false，宿主显式传今日管线搭配与演示标记；演示回退套带演示标记，真实套先看分解并明示自动试穿未接通。新增 domain/tryon/TryOnRepository 生成接口与 Unavailable 生产实现，失败重试重新调用接口，接口失败、异常、60 秒超时都保持失败和分解视图，取消后旧结果丢弃，不再延迟后假成功。手动队列仍是当前真实生成路径，导入结果校验后才完成。演示搭配只留 Preview、截图测试与显式 isDemo=true，新增隔离回归测试拦生产默认演示与延迟假成功。
- 为什么改：此前生产试穿靠页面默认值整页演示搭配，失败重试延迟后直接报成功，朋友会把演示图当成自己的上身效果。第一批治假要求生产路径不以演示数据冒充真实成功，失败保留当前搭配可重试。
- 影响页面：04 虚拟试穿、导航宿主试穿接线、domain/tryon 接口；截图基准几何不变，演示截图显式 isDemo=true。真机未验，不发版。
- 谁确认：用户 2026-12-19 派工第一批治假三线并行，Issue #170。codex high 方案评审（默认空状态、宿主显式传今日状态、重试真调用接口、取消丢弃旧结果、隔离回归）已采纳，终审绑定 PR head 记录在 PR。
## 2026-12-19 单品选择器与锁定抽屉接真实衣橱（Issue #166，父 #158）

- 改了什么：18 选择器生产状态与搭配页同口径，首帧加载、读失败错误态真重订 Room、有旧数据保留内容并明示没更新、空衣橱与该部位为空分档引导录入；候选只含 Room 未删除单品，真实照片、真实分类（裙装归下装部位但分类保留连衣裙、包归配饰部位）与季节集合，筛选胶囊按部位内真实子分类和候选中实际出现的季节动态生成、横向滚动，不再写死全部/部位名/四季；控制器只建一次，Room 发射换池保留搜索、筛选和仍在池中的选中，提交复查最新池与锁定集合后回写搭配页，保存落库带锁定单品。19 锁定抽屉条目改当前真实搭配的单品 id 与照片，整组应用回洗牌会话；05 洗牌生产牌组改 Room 真实单品走推荐管线产出五部位套，凑不齐诚实空状态引导录入不回退演示，读失败错误态真重订，牌组变化 reconcile 保留当前套、锁定与喜欢；洗牌与抽屉喜欢经搭配仓储落库标 isLiked（同一组合固定 id、与收藏双列表不合并），成功才报已存到喜欢，失败停在当前卡可重试。生产洗牌大图无生成试穿图时只标搭配预览，不冒充 AI 试穿；演示牌组、演示选择器与演示抽屉只留显式演示会话、Preview、截图和测试并带演示徽标，洗牌页生产默认空状态。新增 selector-real、selector-empty、lock-real、shuffle-real 亮暗基准，shuffle-content 与 shuffle-empty 同口径重录（演示徽标、空态文案）。
- 为什么改：此前选择器筛选写死且无加载失败接线、候选池变化清搜索选中，锁定抽屉与洗牌整页演示单品假 id 无照片带演示徽标，喜欢只改内存就报已存到喜欢。第一批治假要求生产路径不以演示数据冒充真实成功，失败保留用户输入可重试。
- 影响页面：18 选择器、19 锁定抽屉、05 洗牌与导航宿主接线；洗牌与抽屉照片哈希由宿主按真实单品 id 从 Room 查给，不改 TodayItem 与今日页渲染（归 #169）；收藏页与喜欢页读取归 #167/#168，本 PR 只写喜欢标记不改两页。数据层不改表，复用已有搭配仓储与喜欢标记。361x800 亮暗证据随 PR。真机未验，不发版。
- 谁确认：用户 2026-12-19 派工第一批治假子 PR 4/8，Issue #166。codex high 终审绑定 PR head 记录在 PR。
## 2026-12-19 喜欢页接真实喜欢搭配与右滑回写（Issue #168，父 #158）

- 改了什么：15 喜欢生产宿主改传 Room observeLikedOutfits 里 isLiked 的真实搭配，封面走第一件未删单品真实照片（LIST 档共享 rememberItemPhoto），缺图走占位图标不拿演示图顶替；标题计数读真实套数，不再写死 12 套。首帧未到加载，没有喜欢的诚实空态引导去今日右滑，读失败且无可用数据错误态真重订 Room，有旧数据保留内容并明示没能更新。引用已删单品的卡上提示并允许移除，每张卡都可移除喜欢；移除只清 isLiked 落库、不做乐观删除，成功五秒内可撤销写回、失败卡保留明示可再试，与收藏双列表不合并、收藏标记不受影响；点卡进试穿传所选套（只带未删单品，部分缺失也能看，全部缺失明示留在本页不拿今日套顶替），试穿所选套状态收藏喜欢共用、离开收藏/喜欢/试穿流程清理。今日右滑喜欢整套落库进喜欢页（已有同组单品搭配只改喜欢标记保留收藏，没有才新建确定性 id 搭配防重复），左滑只是跳过不取消已保存的喜欢，喜好分照旧只喂排序不展示；今日卡片心形仍内存切换属 #169，本批只覆盖右滑与底部喜欢按钮；洗牌与锁定抽屉喜欢落库由 #166 接线（真实牌组、固定 id、失败停卡），本页读同一 isLiked 整套读出，演示会话喜欢不写真实库。演示 3 套只留 Preview、截图与界面测试显式注入并带演示徽标，生产路由删除演示数据与演示徽标。
- 为什么改：此前生产喜欢页整页显示私有演示列表，移除只记本机偏好，今日右滑只记喜好分、整套不进喜欢页，重启后喜欢的搭配找不回来。第一批治假要求生产路径不以演示数据冒充真实成功，失败保留可重试。
- 影响页面：15 喜欢、导航宿主喜欢接线与今日/洗牌/锁定抽屉喜欢回写、05 洗牌喜欢回调；数据层不改表，复用 #163 的 isLiked 与 updateLiked。361x800 亮暗证据随 PR。真机未验，不发版。
- 谁确认：用户 2026-12-19 派工第一批治假并行线 C，Issue #168。codex high 方案与终审记录在 PR，终审绑定 PR head。

## 2026-12-19 搭配页接真实候选池与保存落库（Issue #165，父 #158）

- 改了什么：03 搭配生产候选池只含 Room 未删除单品，真实照片按 LIST 档在 IO 线程采样解码（与衣橱共用 rememberItemPhoto），缺图走图示占位不拿演示图顶替；分类映射裙装归下装、包配饰其他归配饰，真实单品不因分类静默消失。空衣橱诚实空状态引导录入，首帧未到加载，读失败且无可用数据错误态真重订 Room，有旧数据保留内容并明示没能更新。真实池到达且用户没改过时走推荐管线自动补全起始搭配，不拿池里第一件冒充推荐；已选被删部位清空解锁，其余已选和锁定保留。保存走 RoomOutfitRepository 落库并标 isFavorite（保存即收藏，收藏喜欢双列表不合并），成功回执才显示已保存，失败保留选择可重试且重试复用同一次尝试 id 不重复建收藏，每次成功保存是新一套；保存中禁用换件、锁定和补全。18 选择器候选与搭配同一池，带真实照片和季节集合。演示池只留显式演示会话、Preview、截图和测试并带演示徽标，生产缺仓储进错误态不冒充演示。新增 match-real 与 match-empty-wardrobe 亮暗基准，match-error 横幅文案改读取失败口径同步重录。
- 为什么改：此前生产搭配页和选择器整页用 16 件演示候选，保存只改内存字段就报已保存，错误重试只切本地状态，录入的真实衣服在搭配里看不到、保存的搭配重启就没。第一批治假要求生产路径不以演示数据冒充真实成功，失败保留用户输入可重试。
- 影响页面：03 搭配、18 选择器、导航宿主搭配接线（显式演示会话参数、真实池同步、保存落库）；02 衣橱照片解码抽共享函数，行为和基准不变。数据层不改表，复用已有 upsertOutfit 与收藏标记。361x800 亮暗证据随 PR。真机未验，不发版。
- 谁确认：用户 2026-12-19 派工第一批治假子 PR 3/8，Issue #165。codex high 方案评审（不预选第一件、每次保存新建且尝试 id 固定、保存中禁用变更、演示显式参数、选择器季节集合）已采纳，终审绑定 PR head 记录在 PR。

## 2026-12-19 衣橱页接真实 Room 单品、照片与持久删除（Issue #164，父 #158）

- 改了什么：02 衣橱生产宿主改传 Room 观察结果映射的真实单品与照片哈希，照片按 LIST 档在 IO 线程采样解码，文件缺失或解码失败显示浅米占位加共享 dress 图标，不画演示衣服。首帧未到显示加载，空库显示空态，读失败且无可用数据显示错误态，重新读取真重订 Room Flow；有旧数据时保留内容并明示没能更新，可重新读取。长按删除走软删除落库，成功后才报已删除并给五秒撤销，撤销清删除标记恢复，删除或撤销失败保留真实状态并可重试。演示 24 件只留 Preview、截图与界面测试显式注入并带演示徽标，生产默认空态不冒充。副标题去掉无实据的「按季节智能整理」，只报真实件数「共 N 件」，演示基准同步重录。搜索、分类与参数筛选在 Room 发射换数据时保留。
- 为什么改：此前生产衣橱整页显示演示衣服，删除只改内存重启复活，错误重试塞回演示内容，录入的真实衣服在衣橱看不到。第一批治假要求生产路径不以演示数据冒充真实成功，失败保留用户输入可重试。
- 影响页面：02 衣橱与导航宿主衣橱接线；数据层不改表，复用已有软删除与恢复仓储。361x800 亮暗证据随 PR，新增真实照片与缺图占位截图。真机未验，不发版。
- 谁确认：用户 2026-12-19 派工第一批治假子 PR 2/8，Issue #164。codex high 双会话方案评审（删除落库后才报已删除、旧数据失败保留内容加警告、副标题去假承诺、照片 IO 解码）已采纳，终审绑定 PR head 记录在 PR。

## 2026-12-19 压缩包 zip 批量导入（Issue #144 PR2）

- 改了什么：06 录入页入口卡下方加压缩包导入行，系统文件选择选 zip，逐张解压只收图片扩展名，目录、隐藏文件与 __MACOSX 跳过。去重按原始字节 SHA-256 对包内、已有单品、待确认队列与录入草稿，同图不同元数据不判重。坏图跳过不整包失败，存储不足与读写失败中止保留已导入，汇总明示导入、重复、坏图、太大、非图片与截断数。按实际解压字节限额（条目 300、单图 25MB、累计 300MB、一次导入 100 张），条目名不生成落盘路径。照片先落本地草稿，后台演示识别明示，不接真模型。相册多选既有管线核对无缺口，未改。
- 为什么改：朋友衣服照片常成批在压缩包里，逐张相册选太慢；用户确认快速导入与标签参数同批落地，演示识别不冒充真 AI。
- 影响页面：06 录入、16 录入过程汇总、导航宿主 zip 接线；数据层新增 data/imports 纯逻辑。361x800 亮暗证据随 PR。真机未验，不发版。
- 谁确认：用户 2026-12-19 确认示意图现有风格最小改并派工，Issue #144。codex high 方案评审 zip 口径（实际字节限额、去重哈希口径、坏图与存储失败区分）已采纳。

## 2026-12-19 应用内升级弹窗（Issue #157）

- 改了什么：打开 App 自动检查当前渠道（沿用 test/stable 渠道、Ed25519 签名清单校验），有新版弹应用内弹窗，不只藏在设置页。弹窗标题是版本号（v 加清单 versionName，如 v0.1.0-test.21，与 CHANGELOG 标题口径一致），正文展示该版本升级详情全文（清单 releaseNotes），限高 320dp 内滚动不溢出。按钮「立即更新」「稍后」触摸目标不小于 44dp；立即更新进应用更新页并自动下载，沿用现有下载进度、校验、系统安装确认链路，不另造。点稍后或点弹窗外关闭后，本机记录已忽略的 versionCode，同一版本不再自动弹，更新的版本出现时重新弹；设置页手动检查不受影响。检查失败、无新版不弹窗不打扰，自动检查失败不写设置页失败态。弹窗只用现有令牌（设置卡面、主次文字、主按钮），亮白暗暖黑，不加新颜色不改令牌。mandatory 强制升级行为维持现状未生效。启动自动检查只在生产入口开启，截图测试与 Preview 不碰网络。
- 为什么改：用户 2026-12-19 原话「如果有应用升级的话 可否弄一个应用内弹窗呢？弹窗标题是版本号，然后记录一下版本升级详情呢」。此前新版提示只在设置页手动检查后出现，不进设置页就不知道有新版，升级详情也只显示摘要。
- 影响页面：导航宿主启动检查与弹窗挂载、24 应用更新页承接下载；清单格式、签名、渠道、下载安装执行链路不变。361x800 亮暗证据随 PR。真机弹窗手感待荣耀 Magic6 先验，荣耀没过不推朋友一加、不晋升 stable。
- 谁确认：用户 2026-12-19 提出并派工完整 PR 加发版 test 渠道，Issue #157。codex 双会话方案评审与合入前评审绑定 head SHA 记录在 PR。

## 2026-12-19 结构化标签参数与待确认、编辑、筛选最小改（Issue #144）

- 改了什么：新增 docs/TAG-PARAMS-SPEC.md 定版词表与字段约束。单品加结构化参数对象（身份、颜色图案、版型、材质外观、风格场合、搭配约束、质量层），固定词表枚举入库英文键、界面中文，每项带来源与置信度，朋友改过的值（含主动清空）重新识别不覆盖。Room 升版本 3 加可空 tag_params 列，旧单品参数留空照常打开；备份带参数与版本，旧备份无参数正常恢复，参数结构版本高于当前整包拒绝；待确认草稿新 18 字段，旧 16 与 17 字段照常恢复。17 待确认必填变三项封顶（品类拉框、名称填框、季节胶囊），自动标签胶囊点开拉框改，更多参数折叠，低置信标请核对；20 编辑共用同一套参数组件并回写 Room。02 衣橱筛选常用接分类行尾（季节、色系、更多筛选），更多含子品类、图案、长度、廓形、保暖度、风格、场合、正式度，已选胶囊可单个删、一键清空，空结果给清空入口。演示识别预填参数并明示演示，不接真模型。
- 为什么改：当前单品只有名称、品类、主色、季节和最多 3 个自由标签，AI 判断不了长度、廓形、图案强度、厚薄和风格，凑套容易比例冲突。用户确认 HTML 示意图现有风格最小改，参数丰富在后台、朋友必填不增。明确不做尺码、身高、体重、位置、状态、上次穿、利用率、品牌和面料成分猜测。
- 影响页面：17 待确认、20 编辑、02 衣橱筛选与导航宿主回写；数据层 Room v3、备份、待确认草稿。361x800 亮暗证据随 PR。真机未验，不发版。
- 谁确认：用户 2026-12-19 确认示意图现有风格最小改并派工，Issue #144。codex high 方案评审 P1（字段定版表、自由标签口径、清空保护、codec 中立包、备份高版本整包拒绝）已采纳。


## 2026-12-19 今日叠卡左右滑喜欢不喜欢标记（Issue #150）

- 改了什么：01 今日大卡改叠卡形式，背后两层卡片露边，前面卡片跟手移动并轻微倾斜；左滑渐显驼棕「不喜欢」标记，右滑渐显蜜桃粉「喜欢」标记，静止不显示；松手未过 56dp 阈值回弹，过阈值飞出并收集喜好。提示文案改「左滑不喜欢 · 右滑喜欢」，左滑反馈改「已记下不喜欢」。大卡下方新增不喜欢/喜欢胶囊按钮，高 44dp，与左右滑等价。颜色只用现有驼棕、蜜桃粉和表面令牌，图标只用共享集 ic_skip 与 ic_like_filled，不改令牌、不加价格尺码购物、三底栏不变。前面卡片高 344dp、外框 356dp，背层底部露边。
- 为什么改：用户确认类似产品左滑讨厌右滑喜欢的卡片交互蛮好，要求参考文文现有低饱和奶油驼棕蜜桃粉风格设计，并确认动图效果后按讨论实现。原实现只有累计位移判定，卡片不跟手、没有标记，逻辑体现在哪里不直观。
- 影响页面：01 今日大卡与喜好按钮；喜好持久化、演示回退、页码、收藏和就穿这套不变。真机手感待荣耀 Magic6 和一加 Ace 2 Pro 抽检，未验不写通过。
- 谁确认：用户 2026-12-19 确认四种效果图与文文风格设计图、动图交互后下令实现，Issue #150。

## 2026-12-19 系统返回回上一页与底栏阴影减淡（Issue #145）

- 改了什么：返回规则统一收进返回栈。栈里有上一页时返回退上一页；衣橱和搭配根页返回回今日根页；只有今日根页返回交给系统退出。系统手势返回与页面返回按钮共用同一口径，搭配页原有的单独分支删除。底栏手工阴影数值进令牌：下移 6 改 3dp、模糊 10 改 6dp、黑色透明度 16% 改亮色 8% 暗色 6%，新增底栏阴影语义色；栏高 64、底距 12、总占用 76 不变，不恢复 Modifier.shadow，外层不加底色。变基含今日每日 10 套的最新 main 后，今日整屏基准与本地截图同口径重录，改前改后对比差异只在底栏区域。带底栏的 Roborazzi 基准同步重录：22 张与入仓旧基准的差异只在底栏区域 y727-793；scaffold、today-content、today-error 共 6 张另含今日每日 10 套已合入内容（演示标记、滑动提示、页码，y82-495），是入仓旧基准未随该合入重录所致，与同口径重截的 main 对比差异只在底栏区域。
- 为什么改：用户真机反馈全面屏手势返回随便一返回退出桌面，底栏胶囊下方灰影明显。根因是衣橱和搭配根页栈深为 1，系统返回拦截只看栈深，这两页不拦截直接退出；阴影下移、模糊和透明度都偏大，亮暗共用同一强度。
- 影响页面：全部页面返回行为，重点试穿、搭配、单品详情、设置二级与三 Tab 根页；01 今日、02 衣橱、03 搭配底栏阴影。真机手势待荣耀 Magic6 和一加 Ace 2 Pro 抽检，未验不写通过。
- 谁确认：用户 2026-12-19 真机反馈并派工修复，阴影数值按 codex high 方案取首版，评审绑定 PR head。
## 2026-12-19 今日每日推荐 10 套左右滑收集喜好（Issue #137）

- 改了什么：真实衣橱凑不齐五部位（外套、上衣、下装、鞋、配饰各一件）时，今日页不再走空状态整卡消失，改为回退演示 10 套显示穿搭卡并标演示（宿主 todayDisplayFor 判定，演示标记经 todayIsDemo 传界面与无障碍文案）；真实单品凑齐后自动切真实推荐。今日只留一个穿搭卡，每日推荐 10 套（宿主请求 count=10，真实组合不足时如实少于 10 套不硬凑）；大卡左滑跳过、右滑喜欢，阈值 56dp，两者都进下一套并收集喜好信号，刷完显示喜欢套数；换一套按钮与左滑同义，卡内爱心保留原有喜欢切换不换卡，收藏入口不变；演示套滑动只给界面反馈，不写真实喜好分，演示单品点击经演示会话解析；已确认就穿这套后停用滑动。喜好信号本机持久化（TodayPreferenceStore，按套记喜欢/跳过、按单品记喜好分钳制正负 5），宿主下一次构造推荐请求时把单品喜好分喂排序（RecommendationRequest.preferenceScores，季节之后、穿了信号之前），不在界面展示分数；本轮滑动不重排今日牌组。清空全部数据同步清喜好偏好。TodayUiState.Empty 只留界面预览与截图基准，生产宿主不再产出。页码变 1/10 且大卡新增左右滑提示，今日整屏基准与 local-screenshots 按 ins 真重截更新，改前改后对比附 PR。
- 为什么改：用户 2026-12-19 在 test.16 上发现今日穿搭卡片不见了，随后裁决「今日穿搭就留一个，每日推荐 10 套吧，就是左滑右滑收集喜好的那种」。根因是减法线把真实衣橱不足时的今日页改成空状态，且判定是五部位齐全、文案却说录满 30 件，用户没有裁决过整卡消失；今日大卡此前也只有换一套按钮轮换 4 套、没有左右滑手势，左滑右滑只在洗牌页且入口藏在搭配页更多菜单里。
- 影响页面：01 今日、导航宿主推荐管线、推荐排序与清空数据；页面几何不变只加大卡内提示胶囊；新增颜色令牌 imageBadgeBackground/onImageBadge（黑 32%/白 92%，亮暗同值）承接页码与提示胶囊颜色，替换写死颜色，像素不变。
- 谁确认：用户 2026-12-19 反馈卡片不见并裁决每日 10 套左右滑收集喜好，修复按 Issue #137 执行，合入前 codex high 评审。

## 2026-12-19 减法分支合并 main：录入真数据与试穿手动队列按减法口径接入（Issue #132、#134）

- 改了什么：PR #133 合并 origin/main（7b5e673，含 #130 录入真数据与 #135 试穿手动队列）。06/16/17 相机相册三档 WebP、待确认队列、提交状态对账、恢复屏障、17 重拍通知与相册替换全部保留；17 必填仍是品类、季节两项，PendingItem、IntakePipeline、宿主与 Intake 测试不带回单品状态字段，待确认队列旧格式记录（17 字段含状态）升级后照常恢复、状态丢弃，新记录写 16 字段。04 试穿页保留发给 Marley 生成、导入试穿结果与频率行，菜单不恢复尺码建议与分享入口，12 分享页保持退役；file_paths 只留 updates 与 camera 两条路径，删 share 路径（无引用）。宿主不恢复身高体重状态与存储，启动仍清旧 body-info 偏好。今日页截图 manifest 先留减法侧指纹与图片，合并带入的 MainActivity、AndroidManifest 与 file_paths 变化使今日页输入指纹变化，待本地模拟器真重截后刷新。
- 为什么改：减法裁决优先于在途分支的旧口径，录入与试穿的真功能保留，退役页、退役字段与入口不因合并复活。
- 影响页面：04 试穿、06 录入、16 录入过程、17 待确认与导航宿主；不改令牌与页面几何，04 菜单项按减法口径。
- 谁确认：用户 2026-12-18 23:32 减法裁决、2026-12-19 手动队列裁决，合并按 PR #133 评审流程执行。

## 2026-12-19 减法终评修复：后台信号真接线与规范矛盾清理（Issue #132）

- 改了什么：穿着仓储新增全部记录观察；宿主持续观察真实与演示穿着记录 Flow，每次发射重新聚合后台信号（wearSignalsOf）、构造 RecommendationRequest（含 wearSignals、当前季节、候选池）走本地推荐规则产出今日四套，并把同一信号注入 03 搭配补全，补全本身也构造推荐请求（锁定件、当前套排除、信号）产出一套映射回五部位，不展示数字。候选池有真实单品用真实单品、不足五部位今日走空状态不拿演示套冒充；没有真实单品时演示池也真走同一请求管线。推荐规则补凑外套与包或配饰二选一，同分排序末位由 id 改为候选池顺序（与搭配补全原池顺序口径统一，演示池首件即设计初始套，无信号今日首套与原整屏图逐件一致）。详情记录穿着演示分支真写演示穿着记录并经 Flow 触发重排。今日截图指纹清单新增宿主推荐管线、推荐规则与演示候选池三文件，ci.yml ui 正则同步；manifest 只更新指纹，图片与拍摄时间不动。收藏、喜欢移除记录改为本机偏好持久化，两列表分开记，重启不复现。旧版身高体重偏好 body-info 在升级启动和清空全部数据时清掉，清空同步清收藏喜欢移除记录。docs/SPECS-DRAFT.md、docs/ci-spec.md、docs/DEVICE-SELF-CHECK.md、docs/PROJECT-CONTROL.md 里仍把退役页、状态四态、利用率等写成现行的段落逐处改退役口径或标注历史。待确认页生产回调未接是 main 既有状态，归在途 PR #130 录入真接线，本 PR 不重复实现。
- 为什么改：codex high 终评指出后台信号只有接口没有生产构造、清空不清旧身体偏好、四份规范仍有退役口径矛盾、收藏喜欢移除重启复现；减法裁决的口径要落到真实数据路径和全部规范，不能只删页面。
- 影响页面：01 今日推荐产出、03 搭配补全排序、08 详情记录穿着、10 收藏、15 喜欢、29 隐私清空与启动迁移；无信号时今日首套与原图逐件一致，无视觉变化，不改令牌与页面几何；写穿着记录后今日首套按信号重排。
- 谁确认：用户 2026-12-18 23:32 减法裁决，终评修复按 PR #133 评审意见执行。

## 2026-12-19 试穿手动队列（Issue #134）

- 改了什么：新增 docs/TRYON-MANUAL-QUEUE.md。04 试穿页「更多」菜单加「发给 Marley 生成」和「导入试穿结果」两项，菜单底部显示近 7 天和近 14 天请求次数。发给 Marley 生成建带 id 的请求记录（pending 排队中，先落盘再分享），换装指令文本含 id、单品清单、结果图命名 id-result.webp、转发旁聊说明和隐私说明，走系统分享；有真实照片文件才带图，当前演示搭配没有真实照片文件，只分享文本并明示演示数据、请附人物照和衣服照。导入试穿结果走系统选图，文件名 id 优先对号，文件名没有 id 挂最近一条 pending 并明示，id 不在队列、已完成或没有 pending 都明确失败，不把结果图挂到别的搭配上。结果图复制进 App 私有目录 tryon-results/，状态变 done，页面显示已导入结果图和状态。请求记录存私有目录 tryon-queue/requests.jsonl，一行一条 JSON，坏行跳过、整份损坏退回备份，重启不丢。近 7 天超过 10 次，文案建议考虑上中转队列。
- 为什么改：用户 2026-12-19 裁决不用百炼、用 Marley 生图，先手动队列验证真实频率。Marley 生图没有公开接口，队列只管请求排队和结果回来，生成始终是 Marley 在旁聊里做；Marley 不在线请求停在排队中，文案如实，不假装生成中。手动跑两周，一周超过约 10 次再考虑中转队列，请求格式不用改。
- 影响页面：04 试穿页菜单和次级入口之后的提示区，默认态几何和截图基准不变，不加新页面。真机分享面板、相册选图和朋友知情同意未验证。
- 谁确认：用户 2026-12-19 裁决手动队列先行，Issue #134。

## 2026-12-18 减法全砍：退役五页与展示字段（Issue #132）

- 改了什么：删除 07 周计划、11 尺码建议含身高体重、12 分享、14 穿着统计、22 失效搭配的页面、路由和全部入口，设计包图片保留作历史，规范章节标退役。单品删除状态四态、上次穿、穿过几次、利用率、存放位置的展示和数据层字段，Room 升到版本 2 并迁移删列、删 week_plan 表，旧 PLAN_AUTO 穿了记录改 MANUAL 保留。穿了记录和 21 定版保留，只作后台信号喂推荐排序，不展示数字。收藏、喜欢引用已删单品时在本页提示并允许移除对应列表该套。待确认必填从品类、季节、状态三项降为品类、季节两项。
- 为什么改：朋友反馈主线只留 AI 搭配加收藏，统计、周计划、尺码、分享和状态维护都是过度设计；用户 2026-12-18 23:32 裁决按减法清单全砍，统计页、失效页连带删，穿了记录只留后台信号不展示。
- 影响页面：01 今日、02 衣橱、03 搭配、04 试穿、05 洗牌、08 单品详情、10 收藏、15 喜欢、17 待确认、18 选择器、20 编辑、29 隐私与导航宿主；退役 07、11、12、14、22。
- 谁确认：朋友反馈加用户 2026-12-18 23:32 裁决。

## 2026-12-18 设置二级真执行接线（Issue #88 线 B、#57 备份部分）

- 改了什么：23–29 执行服务真接线。备份导出走系统文件选择器选位置写文件（CreateDocument），写完关闭成功才记上次备份时间，不再用分享面板完成状态猜成功；恢复走文件选择器选包，先全量校验（条目白名单、校验和、格式版本、引用完整性）再预览冲突逐项选择，默认合并取新、删除不复活，覆盖二次确认写清本机件数。settings.json 增加身体信息与喜欢单品 id（不含任何凭据），合并保留本机设置与身体，覆盖才应用备份的。恢复事务用恢复日志分阶段（准备、应用中、已提交、回退中），undo 临时备份与每日快照分目录，清理快照不碰 undo；中途失败或被杀下次启动整包回退。存储占用、回收站、上次备份与超期红点读真数据；回收站逐件找回或彻底删除，超三十天自动彻底删除。隐私导出复用备份包并明示含身体信息，清空身体与清空全部真执行，清空范围在确认文案逐项列明，外观与提醒偏好保留。通知新增 POST_NOTIFICATIONS 与 RECEIVE_BOOT_COMPLETED 两个权限：用到时申请、被拒开关回弹并引导系统设置、站内备份提醒为替代路径；每日提醒用不精确闹钟调度，开机重排；每日搭配、备份提醒、更新可用三类推送共用每天最多一条闸门，备份推送每月最多一条且优先于当天每日搭配。
- 为什么改：#125 只接了 23–29 入口与开关落盘，备份恢复导出清空仍是未接线默认，存储回收站是空值，通知权限未声明也无调度；用户 2026-12-18 要求真数据接线，做不完明示不假装。codex high 方案评审八条 P1（逐项选择、回退日志覆盖全部持久化、照片一致性、快照与 undo 分离、身体信息口径登记、每天一条全局闸门、导出成功口径、清空清单）全部采纳后落地。
- 影响页面：23 提醒、26 备份与存储、28 通知、29 隐私与数据与宿主设置接线段；24 更新可用推送受同一闸门约束；不改令牌与七页几何，展开区新增选择文件与回收站逐件操作。真机荣耀与一加未验，通知与文件选择器真机行为待发版前抽检。
- 谁确认：用户 2026-12-18 派工真数据接线线 B（Refs #88、批次5 #57 备份部分）；权限新增按 ENGINEERING-SPECS 权限清单登记在本条，待用户在 PR 评审确认。

## 2026-12-18 22 失效搭配入口打通（Issue #126 线 B）

- 改了什么：收藏、喜欢失效卡标需要调整并带 outfitId 进 22，周计划失效日卡同口径（失效优先于过去只读，生产空计划不造卡）；三处与 22 共用会话真源 OutfitSessionStore，失效判定为单品非可穿、已删除或查不到，搭配缺失走缺失态返回来源。换一件进 18 选择器（同品类可穿候选，独立 selector context 与 03 互斥），AI 补同品类相近一件，保留等恢复不假装修复；回写由 store 原子校验，锁定集合同步。删除 InvalidOutfitScreen 空默认回调与 onOutfitChanged 双写，回调改必填事件。演示会话带标记、只在内存回写，不宣称已持久化或真实 AI。变基到线C合入后的 main 时删除可达性门禁对 22 的临时零入边豁免，全量门禁生效。
- 为什么改：22 路由和页面已合入但全 App 无真实入口，宿主只传搭配缺失空态，换一件/AI 补/变更回调为空实现，用户进不去也修不了（Issue #126 断线清单第 1 项）。codex high 方案定版改后开工，必改项含稳定 outfitId、DayPlan.outfitId、selector context、单一真源、删 onOutfitChanged、来源返回与演示/生产边界。
- 影响页面：10 收藏、15 喜欢、07 周计划、18 选择器、22 失效搭配与导航宿主；不改令牌与页面几何，失效徽标只在失效态出现，截图基准默认态不变。
- 谁确认：用户 2026-12-18 要求先打通所有跳转并批准处理克隆仓库代码重启两线；失效口径经 codex high 定版确认。

## 2026-12-18 跳转断线修复线C：空点击接通与可达性门禁

- 改了什么：11 尺码页身高体重卡接真实编辑（复用 BodyInfoValidation 校验，清空二次确认），身体信息经 BodyInfoStore 只存本机（偏好文件 body-info，键 height-cm/weight-kg 定版供 11 与 20 共用，20 宿主接线归线A、当前仅 11 读写），生产默认未填写走引导空状态，演示身高体重只在 Preview 与截图测试显式注入；逐件合身列表仍演示数据并加演示标签。12 分享页右上「更多」接真实菜单，独有动作「分享到其他应用」走系统分享图片（FileProvider 缓存 share/ 目录，固定一名覆盖写），保存与复制不在菜单重复，design-spec 12 节补菜单定义。宿主删除 entriesOf 入口表与不可达 PlaceholderScreen（假入边误导审计），未接线路由明确失败。新增可达性门禁单测：每路由至少一条真实入边（三 Tab 为根）、宿主分发覆盖全部 29 路由、静态禁空点击（去注释去字符串剔除 Preview，白名单按文件与确切数量登记理由）；22 失效搭配登记临时豁免（线B待合入），豁免项接通入边后门禁自动变红逼删豁免启用全量。身体信息只存本机覆盖系统备份：backup_rules 与 data_extraction_rules 排除 body-info 偏好（云备份与设备迁移都排除），单测校验配置。
- 为什么改：用户 2026-12-18 要求先打通所有跳转，Issue #126 分线C处理两处空点击、entriesOf 死代码与防再断门禁；codex high 讨论裁决接真实功能不去可点样式、菜单只放独有动作、双层门禁。
- 影响页面：11 尺码建议、12 分享、导航宿主与导航测试；不改令牌，11/12 闭合态几何不变（11 列表头新增演示标签为保留差异）。
- 谁确认：用户 2026-12-18 要求打通所有跳转并分线推进，Issue #126。

## 2026-12-18 设置二级入口导航集成

- 改了什么：23–29 七页接导航（WenwenRoute 新增七条无底栏路由）；09 现有行映射提醒时间到 23、备份四行到 26、关于到 25，滚动底部新增「更多设置」组补 27 主题外观、28 通知、29 隐私与数据，09 首屏 361x800 不变。24 应用更新成为唯一检查更新入口：09 检查更新行进 24，不再内嵌 UpdateCard 第二套状态；渠道切换、检查、下载、校验、取消、安装迁入 24 并接真实 UpdateClient/UpdateInstaller。七页与 09 共用宿主 SettingsDetailState 单一真源，初值读现有 reminder、reduce-motion、appearance、update-channel 偏好键，变更即时落盘，23 与 28 同一开关、27 外观即时生效。系统通知设置走真实 Intent，29 先去备份进 26。备份、恢复、导出、清空、反馈执行服务未接，页面明示未接线不报成功，Issue #88 用 Refs 不关闭。
- 为什么改：#119 七页已合入但入口未接，用户问设置二级入口工作量后要求开始；codex high 方案评审阻断双检查更新入口、渠道行为不一致与状态多真源，按评审修正后落地。
- 影响页面：09 设置、23–29 七页、导航与宿主测试；不改令牌与七页几何，09 新增滚动底部组。
- 谁确认：用户 2026-12-18 要求接设置二级入口导航评审合入。

## 2026-12-18 test.15 真机验收准备

- 改了什么：DEVICE-SELF-CHECK.md 更新到十五页和二级流程 16–29 合入之后的口径，删掉批次 2 旧说法和蜜桃粉短线旧口径，新增第七节 test.15 发版顺序和逐页真机清单；CHANGELOG.md 新增 v0.1.0-test.15 条目。解冲突时同步到主干 `be8d793`：周计划四项问题已由 #115 修复，16–22 已接导航，23–29 页面已合入但入口未接，日志和清单按这个实际状态写，不冒充能打开。
- 为什么改：距 test.14 主干已合入 30 个提交（`v0.1.0-test.14..be8d793`），十五页、二级流程 16–29、分享保存到相册和周计划修复都在主干，主干 CI run 50270971300 全绿，下一版测试版发之前先把日志和真机清单备好，避免打 tag 时日志缺条目、日志和包里内容对不上或验收漏页。
- 影响：只改文档和更新日志，不改界面、令牌和代码。打 tag 前若再有新合入，必须先补 test.15 日志条目。
- 谁确认：用户 2026-12-18 要求三 PR 并行推进，第三条做真机验收准备发测试版；同日要求解 #114 文档冲突、评审合入并准备发 test.15。

## 2026-12-18 21 定版确认部位清单行高与热区裁决

- 改了什么：21 定版确认部位清单画面行高保持设计图 28dp，可点击热区按 44dp 上下溢出分区命中（相邻行以行间中线分界、整行可点、TalkBack 边界不重叠），现状定版，不再为凑 44dp 改行高或让相邻热区重叠。FLOW-DESIGN-SPEC 21 节与 16–29 元素契约清单行距 28 口径不变，热区口径按本条执行。
- 为什么改：设计图清单行距 28dp 与通用热区不小于 44dp 冲突，行高改 44dp 会破坏 361x800 几何量测（清单首行 y551 h28、双钮 y676），热区上下溢出重叠又会让相邻行命中与 TalkBack 边界互相覆盖。PR #118 标记图（28dp 行高对 44dp 热区并排标注）交用户裁决后批准现状。
- 影响页面：21 定版确认一页；不改设计令牌数值，不改其它页面热区口径。
- 谁确认：用户 2026-12-18 裁决批准现状（标记图 pr118-hotzone-28v44-annotated-20261218-0049）。

## 2026-12-18 截图 manifest 指纹收窄到今日页依赖

- 改了什么：截图输入指纹从覆盖 app/src/main 全部文件改为包含清单，只覆盖今日页整屏截图真实渲染依赖（MainActivity、ui/today、ui/components、ui/theme、ui/navigation/WenwenShell.kt 脚手架、res、AndroidManifest、构建文件）；导航脚手架从 WenwenApp 拆到 WenwenShell，WenwenApp 只做路由分发；ci.yml 的 ui 判定同步收窄，改其他页面包或路由接线不要求今日页重截、不刷 manifest，改截图或指纹脚本本身强制校验；manifest 升 schema 2，字段改名 today_input_fingerprint，存量截图保留原 captured_at 迁移不冒充重截；新增 scripts/test-screenshot-fingerprint.py 进截图 CI 防口径回退。
- 为什么改：指纹范围与截图覆盖范围错配，门禁只验今日页两张图，指纹却把整个 UI 当输入。像素差异为零也因指纹过期判失败；并行 PR 同步 main 连环过期，manifest 成共享热点反复冲突，严重拖慢工作流（Issue #110）。codex high 分析后定收窄方案，不删指纹门禁，防旧图掩盖今日页视觉变化。
- 影响：全部后续 PR 截图门禁；在途 PR 同步 main 后只改其他页面与路由接线的不再刷 manifest。今日页新增渲染依赖必须同步加进指纹清单与 ci.yml ui 判定。不改设计令牌与界面像素，脚手架拆分行为不变。
- 谁确认：用户 2026-12-18 要求优先处理，先与 codex 分析根因再给办法最后解决。

## 2026-12-18 单品详情三项裁决

- 改了什么：08 单品详情状态胶囊批准满宽；大图改 ContentScale.Fit 完整显示不裁下摆；页面边距按令牌 pageMargin 20（原实现 17）。
- 为什么改：codex 评审三项 P2 待裁决。设计图暗色像素实测左右边距各 17dp、相等，与令牌 20 的差是生图偏差，没有设计决定批准 17，故按令牌 20。
- 影响：08 单品详情一页，元素 x 17→20、整行宽 327→321，契约与数值清单同步；不改令牌数值。
- 谁确认：用户 2026-12-18 裁决满宽、完整显示、边距 20。
## 2026-12-18 评审齐全才合入硬规则与 CodeRabbit 接入

- 改了什么：DEV-ACCEPTANCE-PROCESS 新增第十二节，codex 评审完毕建议合并、无未处理检视意见、Marley 核查通过、CI 全绿才许合入，CodeRabbit 限流或未产出评审不阻断；codex 评审未完成等于未通过；head 变化旧评审失效；抢先合入开跟进修复 PR；只有用户明确下令可越过并记录。新增仓库根 .coderabbit.yaml（中文、assertive、request_changes_workflow、自动评审 main 非 Draft）。AGENTS.md 加硬规则一条。
- 为什么改：#103 在 codex 评审进行中被抢先合入，结论不可合入 4 个 P1。用户 2026-12-18 定写成硬规则，并授权接入 CodeRabbit 做代码监视。
- 影响：全部后续 PR 合入门禁；不改设计令牌与界面。
- 谁确认：用户 2026-12-18 定硬规则并授权 CodeRabbit 接入；同日策略修正（用户原话 2026-12-18：「rabbit 限流的话，codex 同意合入就合入吧」）：CodeRabbit 限流、跳过、未触发或未产出评审不单独阻断合入，仍须满足第十二节第 1 条全部条件；已给出的未处理意见不豁免，合入前复查未解决对话并记录 CodeRabbit 状态。九步流程第七、八步与第十一节合入门禁同步引用第十二节，第十一节评审有效性限定为 codex 等必需评审、CodeRabbit 限流按第十二节第 2 条处理，避免旧清单漏掉检视意见或与限流策略矛盾。

## 2026-12-18 四会话与评审有效性（codex high 复评）

- 改了什么：DEV-ACCEPTANCE-PROCESS 新增第十一节，codex 默认 high、四会话分工、共享热点唯一写入者、落地后评审绑定 head SHA、断流评审未完成不得合入、合入后真机证据评审、汇报状态分级、先最小版跑三 PR 再完整版。
- 为什么改：双会话断流无结论、文档冒充开发空转汇报、九页合入后基准与真机未验；用户要求 high 思考再问流程优化。
- 影响：全部后续 PR 流程与汇报；不改设计令牌与界面。
- 谁确认：用户 2026-12-18 定 high 思考、落地后评审、合入后真机再评审、四会话推进。

## 2026-12-18 评审与证据门禁补强

- 改了什么：DEV-ACCEPTANCE-PROCESS 新增第十节，共享热点串行化、落地后评审、截图基准合入前录制、评审输入完整性、真机证据分层、合入后复评触发与回滚预案。
- 为什么改：九页并行开发共享文件反复冲突、基准未录先合、评审只看 diffstat、真机证据后补；codex 双会话（Axon）分析后固化，合入后验证是发布门禁不替代合入审批。
- 影响：全部后续 PR 流程；不改设计令牌与界面。
- 谁确认：用户 2026-12-18 定落地后评审修改、合入后真机证据再评审。

## 2026-12-18 二级流程设计包评审修正

- 四态修正为可穿/洗衣中/已收纳/待修补；20 页即时生效完成钮；26 备份与 BACKUP-SETTINGS 对齐合并覆盖撤销回收站快照每月提醒；27 补减少动效行；16–29 元素契约补齐。codex 两轮评审后修正。

## 2026-12-18 二级流程设计包与设置二级菜单

- 改了什么：新增 design-package/v20261218-flow/ 十四页亮暗设计图与标注图（16 录入过程、17 待确认表单、18 单品选择器、19 锁定抽屉、20 编辑与身体信息、21 定版确认、22 失效搭配处理、23 提醒、24 应用更新、25 关于、26 备份与存储、27 主题外观、28 通知、29 隐私与数据）加 manifest；新增 docs/FLOW-DESIGN-SPEC.md 全量规范 P0/P1/P2、通用状态/草稿/无障碍/跨页失效规则；INDEX 增加口。
- 为什么改：十五页只覆盖有内容首屏，二级操作与设置子菜单未设计；codex 分析后用户定配合补充设计图、标注、资源与规范，设置二级全量纳入，尽可能详细完整不遗漏。
- 口径：高置信直入库、低置信待确认沿用现行；字体按设计图无最小限制；设置即时保存；推送每天最多一条。
- 谁确认：用户 2026-12-18 定 codex 检视评审、Marley 推进。


本文登记每一次规范和设计令牌修改，方便后续回溯：当时为什么改、改了什么、影响到哪、谁确认的。

## 制度

- 凡是修改规范文档（详细设计方案、UI-SPECS、SPECS-DRAFT、ENGINEERING-SPECS、AGENTS）和设计令牌文件 DesignTokens.kt，必须在本文新增一条记录。没有记录的修改不许合并。
- 记录和修改在同一个 PR 里提交，不许后补。PR 描述链接本文对应条目。
- 每条记录写清五件事：日期、改了什么、为什么改、影响哪些页面、谁确认。缺一项评审退回。
- 修改令牌算大改版，单独提 PR，附涉及页面改前改后同屏截图，亮暗双份，361dp 宽。基准图随之变化时，基准图更新单独走 PR，人工确认。
- 只改错别字和排版、不改任何数值和规则的，不用登记。拿不准算不算的，一律登记。
- 记录只增不改。后来推翻旧决定时新增一条，注明推翻哪一条，不删旧记录。

## 模板

```markdown
## 2026-12-17 标题一句话

- 改了什么：
- 为什么改：
- 影响页面：
- 确认：用户确认 / 待确认
- 关联 PR：
```

## 记录

## 2026-12-18 PR 实际开发流程九步写入规范

- 改了什么：docs/DEV-ACCEPTANCE-PROCESS.md 新增第九节「PR 实际开发流程（九步）」，把散落在各节的规则串成总流程：Issue 定范围、变基分支、codex 出方案 Marley 应用、模拟器截图同屏对比量测、PR 关联 Issue/Project、CI 门禁全绿、codex 加 Marley 双评审、squash 合入自动关 Issue、发版真机验；AGENTS.md 流程硬约束加一条指向第九节；本地 custom skill wenwen_wardrobe_pr_flow 同步九步。
- 为什么改：用户 2026-12-18 问 PR 实际开发流程写入仓库规范或者 skill 了吗。核查发现规范只有分节细则、没有统一九步总流程，现有 pr_submission_gate skill 是 TinyRobot 的，文文衣橱没有专用 skill，执行者容易跳步或漏双评审。
- 影响页面：无界面影响，影响全部后续 PR 流程。
- 确认：用户 2026-12-18 要求没有就补齐写入规范并做 custom skill。
- 关联 PR：本 PR。

## 2026-12-18 PR 模板加 Issue/Project 关联段和自动检查

- 改了什么：PR 模板新增关联 Issue 和 Project 必填段，写明 Closes 合入自动关闭、Refs 只关联、批次和页面编号范围和 Project 链接；新增 pr-link-check 门禁 workflow，PR 描述缺 Closes/Refs 编号、关联段或 Project 链接任一项判失败；写入 docs/DEV-ACCEPTANCE-PROCESS.md 第八节和 AGENTS.md 流程硬约束。
- 为什么改：模板原来没有关联段，PR 不会自动关联 Issue/Project，靠手动容易漏更状态。
- 影响页面：无界面影响，影响全部后续 PR 流程。
- 确认：用户 2026-12-18 问 PR 模板会自动关联吗，要求没有就补上，并要求写入规范、写入门禁。
- 关联 PR：本 PR。

## 2026-12-18 字体按设计图，推翻 D1 11sp 下限

- 改了什么：字体按照设计图来多少就是多少，最小字体没有限制；令牌补 micro 9.5sp、nano 9sp；03 搭配小字按设计图改 9.5-10.5sp，AI 按钮高 53 改 41 对齐设计图，页边距 21 改 17。
- 为什么改：用户 2026-12-18 强调 #22 严格对齐、字体严格对齐并推翻 D1。
- 影响页面：十五页字号口径，03 本 PR 落地，其余逐页跟进。
- 确认：用户 2026-12-18。
- 关联 PR：#22。Project 批次3、页面03。

## 2026-12-18 线 A 09 设置按设计稿修复，新增设置专用令牌

- 改了什么：09 设置居中衬线标题加细 chevron-left，数据组顺序文案按设计（备份衣橱、从备份恢复、存储占用、回收站），新增应用更新组（当前版本、检查更新，点击展开原 UpdateCard，渠道选择、检查、下载、更新日志、重新检查保留），白卡细描边分隔线小圆角，蜜桃小开关 44x26，分段米底跟随系统选中，暗色暖棕卡面。新增令牌 settingsCardSurface、settingsSegmentTrack、settingsSwitchThumb，app 与 docs 副本和 DESIGN-TOKENS.md 同步。截图 fixture 显示设计文案 0.1.0、上次备份 12月15日、186 MB，正式页面显示真实 versionName，备份和存储未接线显示暂无，不把演示值写成实际状态。
- 为什么改：用户指出实现与设计图差别很大，09 是标题形态和分组结构不同，严格按设计稿逐页修复；codex sol 流式出方案，Marley 应用验证。
- 影响页面：09 设置亮暗双份。令牌只新增设置专用三色，不改变全局令牌。
- 确认：用户 2026-12-17 要求严格按设计稿推进并定 codex 辅助开发。
- 关联 PR：本 PR

## 2026-12-17 D3 三件图标补齐入共享集，03 搭配五部位

- 改了什么：chevron-left、like-filled、lock-open 三件按共享集风格（24 网格、线宽 1.8、圆角线端、单一蜜桃粉强调）补齐 SVG 与 drawable，共享集由 38 个 SVG、26 个 drawable 增至 41 个、29 个，assets/icons/README.md、preview.html、AGENTS.md 同步。03 搭配按设计包 v20261217 改五部位（上衣、下装、外套、鞋、配饰），外套映射已有 Category.OUTERWEAR，完成度分母与保存选齐随部位数走；标题改居中「搭配」无副标题，AI 补全按钮首屏可见，次级入口滚动可见。
- 为什么改：D3 用户 2026-12-17 确认补齐方向，补齐前登记缺失、不许顶替；设计图 03 是五部位共 5 件，旧实现四部位少外套行。
- 影响页面：03 搭配返回与锁定态直接接入；04 试穿、05 洗牌及喜欢选中态在各自变基时接入同一套图标，不再各带一份。亮暗双份。
- 确认：用户 2026-12-17 确认 D1-D5 五项裁决与补齐方向；本 PR 严格按设计稿逐条推进。
- 关联 PR：#22。Project：文文衣橱计划，关联批次3 衣橱/搭配/照片三档与页面 03 搭配，合并后在 PR 描述与 Project 同步状态。


## 2026-12-17 设计方案预览逐节审计与口径统一（变基 #50 后闭合）

- 改了什么：新增 docs/DESIGN-SPEC-AUDIT-20261217.md，逐节审计状态总览、总览、实现对比、全局规范、逐屏设计、图标集、Logo、动效、备份恢复、开发强约束、对照清单、规范索引、初版定版、目标设备。统一口径：361x800 三十张设计图为视觉真源（设计包 v20261217，#48），旧图为旧视口证据；只有 01/02/03 带底栏，04-15 无底栏；底栏只留滑动药丸 76x52 圆角 26，蜜桃粉短线已移除（D5，#50）；图标共享集三十八个（#49），chevron-left、实心爱心、lock-open 缺失待补（D3）；令牌语义名以代码为准补映射表并补 bottomBarPill/bottomBarPillPressed；行高未定版实测不作定版；演示数据一份清单统一件数。搜索框设计图实测高 33 圆角 12，代码令牌旧值 44/22 由 PR #18 改齐，本 PR 不改令牌代码数值，合入前不一致如实登记。design-spec 修正 05/06/07 底栏旧文、06 历史订单导入改待确认、图标托底旧文、十六张基准旧文。DESIGN-TOKENS 重写语义映射、字号字重、间距圆角尺寸、动效曲线。INDEX 同步审计入口与资源口径。
- 为什么改：用户要求跟 codex 一节一节仔细查设计方案预览，上下口径和设计令牌统一，先对齐再开发剩下页面。原审计基于 bf6a4ee，#48/#49/#50 合入后短线、31 图标、搜索 44/22 三处口径已过期，变基时按定版更新，不把过期口径带进主线。审计发现底栏、圆角、图标、件数、入口、标题、亮暗同构多处图与规范各走各的，只量坐标漏检图标形状圆角。
- 影响页面：全部十五页规范与预览口径；不改客户端代码数值。待裁决项（演示件数、03 外套位、01 入口、标题、09 回收站、行高、logo 安全区）在审计文档列明，未写成通过。
- 确认：用户 2026-12-17 要求逐节查详细、口径令牌统一；D1-D5 五项裁决用户同日确认（#50）。
- 关联 PR：本 PR（#40）。Project：文文衣橱计划，关联批次3 衣橱/搭配/照片三档与页面 02 衣橱的规范地基，合并后在 PR 描述与 Project 同步状态。
## 2026-12-17 衣橱页严格按设计包推进，D3 三图标补齐入共享集

- 改了什么：#18 变基到 #50 之后的 main（只留药丸、无短线），冲突以 main 共享文件为准，非衣橱截图基准恢复 main 版。02 衣橱按设计包 v20261217 改密度：首屏六件两行加我的风格、穿着统计两个入口行，入口后留白，后续单品滚动露出；演示数据补到共 24 件，首屏六件名称颜色对设计图；已收纳不加角标，只标洗衣中和待修补；裙子图标细线重绘，加号齿轮图标本体收小；搜索占位和分类胶囊字重降一档；演示商品图背景暖移，暗色卡面暖米，照片本身不压暗不整图滤镜。D3 三件已由 #20 先行补齐入共享集（图标集四十一个、drawable 二十九个），本 PR 变基去重采用 main 定版，不再自带重复图标；共享标题栏返回改 chevron-left，今日页喜欢选中改实心爱心，lock-open 供 #22 搭配页未锁定态接入，unlock 同形不另收。AGENTS.md、assets/icons/README.md、DESIGN-ADJUDICATIONS.md D3 同步。
- 为什么改：用户 2026-12-17 指出实现与设计图差别大，要求严格按设计稿逐页推进；D3 已确认补齐方向，补齐后状态一眼分清，不再用近似图标顶替。
- 影响页面：02 衣橱亮暗、共享标题栏返回、01 今日喜欢选中态、图标集计数；03 搭配变基后接 lock-open 并去重自带图标。
- 确认：用户 2026-12-17 确认 D1-D5 裁决并要求严格按设计稿推进；codex sol 流式审查本页方案，入口行高和暗色暖卡处理按其修正应用。
- 关联 PR：#18
## 2026-12-17 线 A 01 今日按设计稿修复，实心爱心补齐入共享集

- 改了什么：01 今日标题改今日穿搭加天气小字、右上换一套蜜桃胶囊、真人试穿大图和五件单品商品图改用设计包演示素材裁切（来源登记 assets/demo-today/README.md）、去掉多余 AI 理由行、就穿这套整宽黑按钮、周计划收藏尺码分享四入口首屏全露、底栏改共享集细线图标只留药丸。实心爱心 like-filled 采用 main 已补齐的共享集定版（图标集四十一个），接入喜欢和收藏选中态。演示素材在读屏说明和素材来源登记中标明，试穿效果小胶囊按设计图只写试穿效果。
- 为什么改：用户指出实现与设计图差别很大，01 是扁平图示加首屏缺按钮入口行，严格按设计稿逐页修复。
- 影响页面：01 今日亮暗双份、带底栏页底栏图标；喜欢和收藏选中态用实心爱心。令牌数值不变。
- 确认：用户 2026-12-17 要求严格按设计稿推进，D3 补齐方向已确认。
- 关联 PR：本 PR

## 2026-12-17 五项系统性差异裁决确认，药丸取代短线落地

- 改了什么：D1 小字 11sp 下限、D2 入口行滚动可见、D3 补齐 chevron-left/实心爱心/lock-open、D4 字形按配置判逐条登记、D5 只留滑动药丸，五项按 DESIGN-ADJUDICATIONS.md 建议口径标用户 2026-12-17 确认。D5 同 PR 落地：移除底栏蜜桃粉短线绘制、BottomBar.indicatorWidth/indicatorHeight 令牌（app 与 docs 副本同步），design-spec、DESIGN-TOKENS、ELEMENT-CONTRACT、设计包 README 同步只留药丸口径，本地截图与基准更新为无短线版。D3 三件图标补齐入共享集为后续落地，补齐前仍登记缺失。
- 为什么改：五项示例图对比后用户确认按建议口径写入方案；药丸加短线信息重复，只留药丸。
- 影响页面：D1/D4 十五页小字与量测；D2 02 衣橱入口行；D3 03 搭配、05 洗牌等锁定与喜欢态；D5 带底栏页选中态，亮暗双份。
- 确认：用户 2026-12-17 确认。
- 关联 PR：本 PR
## 2026-12-17 衣橱页变基到共享基线，删自带图标，截图基准刷新为药丸版

- 改了什么：#18 变基到 #49 之后的 main。衣橱页自带图标删除，改用 assets/icons 共享集定版：filter 两条滑杆、plus 线宽 1.8、bookmark-filled 实心无描边、more 圆点居中。chevron-left、实心爱心、unlock 三件按 D3 不进主线，SVG 和 drawable 一并删除；共享标题栏返回改用已有 back，今日页喜欢选中态改用线条爱心加蜜桃粉底色和读屏选中状态区分，不宣称实心爱心定版。底栏保留 main 药丸版，滑动药丸 76x52dp 与蜜桃粉短线 18x3dp 并存，药丸和短线都不改。衣橱页导航改铺满整屏，内容底部留白在页内补导航栏高度，和今日页同一口径。截图基准按 361x800 重录：衣橱十张、今日和脚手架等带底栏基准刷新为药丸版，组件和设置基准随返回图标刷新。元素量测清单不变，10 个页面元素判定字段仍在 1dp 内，量测步已在 #49 移植进对比-only 截图 job，本 PR 不再改 ci.yml。docs/DesignTokens.kt 副本同步应用令牌，补药丸令牌和搜索框高 33 圆角 12。
- 为什么改：#18 与 #22 各带一套图标，#49 已抽共享集定版，页面 PR 变基后直接用共享版，不再各带一套。底栏药丸是用户已确认定版，旧分支底栏图标和标签字号覆盖作废。截图基准旧图是药丸之前的底栏，CI 对比-only 不渲染，基准不刷新就一直是旧样子。
- 影响页面：02 衣橱、01 今日次级入口和试穿圆钮图标、共享标题栏返回、带底栏页面的截图基准。搜索框令牌高 33 圆角 12 沿用本 PR 先前记录，不重复改。
- 确认：共享图标集和 D3 缺失登记见 #49 条目；chevron-left、实心爱心、lock-open 三件形状仍待用户逐件确认。药丸本身用户已确认，药丸取代短线待用户确认，确认前并存，依据 D5，不伪造批准。
- 关联 PR：#18

## 2026-12-17 共享基线：图标集定版、CI ui 判定收窄、量测步进对比-only、页面测试进名单

- 改了什么：图标集从 PR #18 和 PR #22 两套抽共享定版，assets/icons SVG 三十一个变三十八个，新增 app/src/main/res/drawable/ic_*.xml 二十六个，preview.html 亮暗双份重生，清单和七个不一致文件的定版依据写进 assets/icons/README.md。filter 定两条滑杆，settings 定齿轮形，plus 线宽统一 1.8。chevron-left、实心爱心、lock-open 不进共享集，D3 登记扩为三件，unlock 同形换名不算补齐。CI ui 判定排除 data/domain 纯数据层，截图指纹同步排除，这两层单独变更不用本地截图也不用刷 manifest。元素量测步移植进对比-only 截图 job，量 docs/pr-evidence/*-elements-*.json，超 1dp 判失败，无清单明说跳过；measure-elements.py 同步 #18 的 check_fields。Test 名单补 AppearanceModeTest，页面测试按 *ControllerTest 和 *ScreenTest 命名自动进名单，新增 SettingsScreenTest 作锚点。AGENTS.md 和 design-spec.md 图标计数同步三十八个。
- 为什么改：#18 与 #22 两套图标有七个文件不一致，页面 PR 各带一套，变基时必然冲突或悄悄分叉，先抽共享定版。#19 数据层变更被 ui 判定当界面改动，刷了一次 manifest 指纹，纯数据层不该付这个成本。量测步只在 #18 的旧 CI 里，#45 改对比-only 后主线没有，页面变基会丢门禁。页面测试此前只有 #18 手工加进名单，TodayControllerTest 和 AppearanceModeTest 在主线却没进 CI，名单靠手工维护必然漏。
- 影响页面：图标影响后续全部页面接入，主线现有界面不引用新 drawable，今日页截图内容不变，manifest 只刷指纹不换图，captured_at 保留。filter 两条滑杆影响 02 衣橱，plus 线宽影响 02 衣橱加号，页面 PR 变基后在各自 PR 刷新截图基准。CI 判定和名单影响全部 PR。令牌数值不变，截图基准不变。
- 确认：共享基线任务定版；chevron-left、实心爱心、lock-open 三件形状仍待用户逐件确认，确认前不进共享集。单件图标形状用户可推翻，推翻时新增记录。
- 关联 PR：本 PR

## 2026-12-17 定版设计包 v20261217 入仓，系统性差异裁决登记

- 改了什么：新增 design-package/v20261217/，十五页亮暗三十张设计图由 PNG 转 WebP 入仓，三十张标注图采用已有 WebP 入仓，附 manifest.json 登记版本、尺寸、字节数、sha256 和来源，附 README 写明冲突优先级、底栏药丸口径优先于旧图底栏和令牌引用。新增 docs/DESIGN-ADJUDICATIONS.md 登记五条系统性差异裁决：D1 小字 11sp 最小档、D2 折叠入口首屏外、D3 lock-open 缺失、D4 字形保留差异、D5 底栏药丸取代短线，每条写裁决、适用范围、验收写法和待用户确认项。docs/INDEX.md 增加两个入口。不改代码、不改令牌数值、不改截图基准。
- 为什么改：361x800 定版图和标注图此前只在仓外，开发和验收引用不到同一版本；旧图 design-sheets 和 visual-baseline/v0.1.0 底栏口径已过期。五类系统性差异在各页 PR 反复出现，需要统一登记判定口径，避免每页各判一套。PNG 原图体积大，入仓用 WebP 并在 manifest 保留原图 sha256 可核对。
- 影响页面：十五页设计参考和验收判定口径；底栏口径影响 01 今日、02 衣橱、03 搭配。无界面改动。
- 确认：待确认。药丸本身为用户 2026-12-17 已确认定版，见同日「底栏滑动药丸定版」条目；D5 药丸取代短线、D2 入口行滚动可见、D3 lock-open 形状、D1 长期保留和 D4 字形阈值均待用户确认，确认前不据此改代码和令牌。
- 关联 PR：本 PR

## 2026-12-17 开发与验收流程定版

- 改了什么：新增 docs/DEV-ACCEPTANCE-PROCESS.md，五步流程设计冻结、验收基线、本地验证、逐页合入、批次真机验收；分类容差替代全元素1dp；基准更新权限、并行开发共享基线、真机频率写死。docs/INDEX.md 增加入口。
- 为什么改：设计稿三十张闭环后先定流程再开发，避免边开发边改稿返工和静态截图验收不够，底栏白条多次返修为教训。方案经codex评审优化：真机验证提前、分类容差、基准权限、并行回归门禁。
- 影响页面：全部十五页开发与验收流程，不改界面数值。
- 谁确认：用户 2026-12-17 要求与codex讨论后固化，后续按此流程开发。
## 2026-12-17 底栏滑动药丸定版，阴影改手工均匀层修白条

- 改了什么：底栏选中态加滑动药丸托底，76x52dp、圆角 26dp，滑动 160ms，亮驼棕 12%/按下 18%，暗蜜桃 20%/按下 26%，按下缩放 0.95、选中放大 1.04，无 ripple，切换轻震动；新增令牌 bottomBarPill、bottomBarPillPressed 和 BottomBar 药丸尺寸动效令牌。胶囊阴影由 Modifier.shadow 改手工均匀阴影层，透明定位外层承导航栏 inset，胶囊本体独立。药丸三态标注图入 design-sheets/bottom-bar-pill-states.png。
- 为什么改：test.12 真机和模拟器滚动证实胶囊底部仍有亮白横带。定位实测：白条固定在指示线排、黑内容在胶囊后时消失、去掉 shadow 后胶囊均匀白条消失，根因是 shadow 阴影层透过半透明玻璃暗化不均。药丸效果用户定跟 Bettbox 保持一致，只借鉴思路自研，不抄 GPL 代码。
- 影响页面：带底栏的 01 今日、02 衣橱、03 搭配及占位页底栏区域，亮暗双份。
- 确认：用户确认（底栏效果跟 Bettbox 一致，补充设计图和令牌）
- 关联 PR：本 PR

## 2026-12-17 系统栏改回透明、内容铺满胶囊后，修白色遮罩与白色轨道

- 改了什么：主题层保留窗口底色同步当前亮暗模式，状态栏和导航栏改回透明、对比强制保持关闭；导航宿主去掉内容区外层底部预留，页面铺满整屏滚到悬浮胶囊后面；今日页和设置页滚动内容内部底部留白补上导航栏高度，占位页原有内部留白不变。SystemBarsTest 四条用例改断言系统栏透明。
- 为什么改：用户真机反馈白色遮罩和白色轨道还在。#43 把系统栏设成不透明页面底色，只解决了手动模式与系统不一致时的异色轨道，亮色下白色不透明栏本身就是白色轨道；内容外层预留又把滚动内容截断在胶囊上方，毛玻璃透不出内容，形成白色遮罩。两处一起改，胶囊周围透出滚动内容。
- 影响页面：带底栏的 01 今日、02 衣橱、03 搭配及洗牌、录入、周计划占位页胶囊周围区域；全部页面状态栏和导航栏区域；09 设置页底部留白。底栏尺寸和令牌数值不变。
- 确认：用户确认（白色遮罩和白色轨道一起修）
- 关联 PR：本 PR

## 2026-12-17 手动亮暗时窗口与系统栏同步页面底色，修胶囊外轨道回归

- 改了什么：主题层每次生效时把窗口底色、状态栏颜色和导航栏颜色同步为当前亮暗模式的页面底色，并重新关掉系统栏对比强制；图标亮暗继续跟随当前模式。系统栏不再只靠启动时透明加 values / values-night 主题底色。SystemBarsTest 新增手动暗色配系统亮色、手动亮色配系统暗色两条回归用例。
- 为什么改：test.10 真机反馈亮色轨道又出现。根因是手动外观只切了 Compose 颜色，窗口底色和系统栏仍按系统深浅色走；手动模式与系统不一致时，胶囊外区域露出系统那一侧的底色，形成异色轨道。页面底色是纯色，系统栏同步成同色与透明铺满视觉一致，又不依赖各品牌对透明栏遮罩的处理。
- 影响页面：带底栏的 01 今日、02 衣橱、03 搭配胶囊外区域，以及全部页面的状态栏和导航栏区域。底栏尺寸、令牌数值和截图基准不变，组件截图不画系统栏。
- 确认：用户确认（核查亮色轨道回归，定位修复截图验证发测试版）
- 关联 PR：本 PR
## 2026-12-17 搜索框圆角与筛选图标按基准图修正

- 改了什么：搜索框令牌高 44 改 33、圆角 22 改 12，衣橱页改引用令牌不再用胶囊全圆；筛选图标由三条滑杆实心中间钮重绘为基准图两条滑杆空心圆钮，素材 filter.svg 与矢量同步。
- 为什么改：用户指出对比图里筛选图标明显不一样、搜索框圆角不对。核对基准图实测搜索框高 32.6、圆角约 12、筛选图标本体 13.2x10.7；原规范高 44 圆角 22、令牌文档圆角 20、实现高 33 胶囊全圆三处不一致。
- 影响页面：02 衣橱页搜索框。量测清单新增筛选图标本体，10 个页面元素差值在 1dp 内。
- 确认：用户 2026-12-17 指出差异并要求修正
- 关联 PR：#18

## 2026-12-17 衣橱页保留搜索，元素契约补数值清单

- 改了什么：docs/ELEMENT-CONTRACT-361x800.md 02 衣橱页按保留搜索口径定版结构（我的衣橱、搜索框、分类胶囊、三列网格、入口行、D2 底栏），补齐元素 x、y、w、h 实现实测和脚本生成的设计值、实现值、差值数值清单，量测输入入仓 docs/pr-evidence/wardrobe-elements-361x800.json。不改界面代码和设计令牌数值。
- 为什么改：用户裁决衣橱页保留搜索功能，#18 作为试点页先把契约口径和数值证据闭合。量测结果页面元素 9 个全部超差（整页 y 低约 11dp、顶栏圆钮位置差最大），如实标超差待裁决，不写通过。
- 影响页面：02 衣橱页。试点验收不判通过，等用户或 codex 裁决修实现还是改契约。
- 确认：用户确认保留搜索（2026-12-17）；超差项待用户或 codex 裁决
- 关联 PR：#18

## 2026-12-17 源码公开后保留已建更新渠道，解决 #32/#33 口径冲突

- 改了什么：源码仓库 `song0333/wenwen-wardrobe` 已公开并开启分支保护；应用内升级保留已建成的公开更新仓库 `song0333/wenwen-wardrobe-updates` 作为专用渠道，只放 test/stable 签名清单和正式 APK。AGENTS、README、versioning、UPDATE-CHANNEL、PROJECT-CONTROL 同步此口径，修正 #33 中「不另建公开更新仓库、公开 Releases 为唯一渠道」一句。
- 为什么改：用户最终定开放源码仓库。更新渠道在源码公开前已建成并完成首版签名清单验证，清单固定地址已写进客户端；保留它可避免改客户端地址、重发清单和重验整条链路，源码仓库 Release 继续作发版记录，更新仓库只承担渠道分发。两仓职责分开，后续若要合并再单独走迁移 PR。
- 影响页面：09 设置页应用更新卡片不变；发版流程仍为源码仓库打 tag 构建签名，再同步到更新仓库。不上应用商店，应用内一键升级，不强求完全无感。
- 确认：用户确认（开放源码仓库，保留已建更新渠道或简化，合并应用内升级）
- 关联 PR：#32（本 PR，解决与 #33 的冲突）

## 2026-12-17 源码保持私有，公开更新渠道和应用内一键升级

- 改了什么：新增公开更新仓库 `song0333/wenwen-wardrobe-updates`，只放稳定/测试渠道签名清单和正式 APK；私有源码仓库 Release workflow 生成 Ed25519 签名清单；新增 `scripts/publish-update-channel.sh` 一键同步；设置页新增应用更新卡片，支持稳定/测试渠道切换、检查、应用内下载、哈希和签名校验、系统安装确认。新增 docs/UPDATE-CHANNEL.md 并登记索引。版本代码推导改为基础值乘 1000 的单调方案，修复 `test.N.M` 旧公式失效问题。
- 为什么改：用户确认保持源码私有、只公开更新渠道，个人邮箱不公开；不上应用商店，安装后可以直接应用内升级，不要求完全无感。旧版 `0.1.0-test.4.1` 实际 versionCode 为 100，后续必须用更高构建号避免降级。
- 影响页面：09 设置页新增应用更新卡片；其余十四页无界面改动。发版流程新增签名清单和公开渠道同步一步。
- 确认：用户确认（保持私有，只公开更新渠道；不上应用商店；应用内安装；不一定要无感）
## 2026-12-17 仓库公开、分支保护和应用内升级渠道定版

- 改了什么：仓库 `song0333/wenwen-wardrobe` 由私有改为公开；`main` 开启分支保护，必须走 PR、分支与最新 main 同步、Detect changes/Lint/Test/Screenshot tests/Build 五项必需检查、评审对话解决、管理员受约束、禁止强推和删除。CI 的 pull_request 触发取消 paths-ignore，Detect changes 新增 code 分类，纯文档等轻改动条件跳过 Lint/Test/Build，保证必需检查每个 PR 都上报。AGENTS、README、ci-spec、versioning、ENGINEERING-SPECS、PROJECT-CONTROL、IMPLEMENTATION-PLAN-DETAILED 同步公开口径。versioning 新增应用内升级渠道：公开 Releases 为唯一渠道，不上应用商店，不另建更新仓库，test/stable 双渠道，签名清单、哈希和证书校验、拒绝错包降级、停推机制和双机验证门禁。
- 为什么改：私有仓库让 PR 证据、协作上下文和应用内升级下载都麻烦，朋友升级还要转发 APK。公开前已审计全部提交历史，密钥和令牌无命中；唯一隐私项是提交作者邮箱，用户先选保持私有，后于 2026-12-17 改定原话：「开放吧，不影响」，明确接受邮箱公开。用户同时定下不上应用商店，首次安装后在应用内升级，不强求完全无感。
- 影响页面：无界面改动。影响仓库可见性、main 合并门禁、所有 PR 的 CI 触发方式和后续发版升级路径；现有开放 PR 合入前须同步最新 main 并通过五项必需检查。
- 确认：用户确认（开放仓库，接受邮箱公开，不上应用商店）
- 关联 PR：#33

## 2026-12-17 底栏图标令牌 24 改 22，跟设计稿对齐

- 改了什么：设计令牌 `BottomBar.iconSize` 由 24dp 改为 22dp，app 内 DesignTokens.kt 与 docs/DesignTokens.kt 副本同步；DESIGN-TOKENS.md 底栏定版句补图标本体 22；ELEMENT-CONTRACT-361x800.md 底栏单验契约值和十五页底栏行图标列由 24 改 22，已开页面 PR 的实现值备注改为已与令牌对齐；ENGINEERING-SPECS.md、TEST-PLAN.md、AGENTS.md 底栏单验口径图标 24 改 22；design-spec.md 尺寸行区分图标网格 24 与底栏图标本体 22；TokenTest 新增断言锁定 22。图标绘制网格 `Size.iconGrid` 24dp、`Size.tabIconSize` 24dp 不变。
- 为什么改：令牌写 24dp，已开页面 PR（#18 衣橱、#21 洗牌、#22 搭配）实现和设计稿量测是 22dp，契约与实现冲突，底栏单验无法判通过。用户 2026-12-17 拍板原话：「改令牌吧，跟设计稿对齐。」改令牌不改实现，四页分支合入时底栏图标不再有差。
- 影响页面：带底栏的 01 今日、02 衣橱、03 搭配底栏图标由 24dp 变 22dp；主线截图基准中含底栏的 scaffold 亮暗图随之重录（CI 产物回填），components 亮暗回填后与原基准逐像素相同、无变化；本 PR 附改前改后同屏对比亮暗双份。栏高 64、底距 12、总占用 76、触摸目标不小于 44dp 均不变。
- 确认：用户确认（改令牌跟设计稿对齐）
- 关联 PR：本 PR

## 2026-12-17 十五页重定版 361x800 元素契约，812 改过渡共同窗口

- 改了什么：落地用户统一建议，B 为长期定版，A 为过渡办法。B：新增 docs/ELEMENT-CONTRACT-361x800.md，十五页逐页元素契约表框架，列固定为页、元素、x、y、w、h、字号行高、图标本体、颜色令牌、容差 1dp、底栏单验、状态、来源；坐标系 361x800 是长期唯一契约。已实现 01-05 页填已有实测数值并注明来源 PR 数值清单（01 页 PR #16 无数值清单全标待量测，02 页 PR #18、03 页 PR #22 是旧 1080 口径只记录待共同窗口补量，04 页 PR #20、05 页 PR #21 已是顶边对齐双坐标），未量测标待量测不编数，超差标超差待裁决不锁定；06-15 页标待实现时按契约量测填入。A：过渡期共同窗口定义为设计 361x812 与实现 361x800 重叠的 361x800，顶边 (0,0) 对齐，共同窗口外底部 12dp 单列不计页面差，叠加只在共同窗口内，并定过渡期 PR 证据五句写法。设计图 812 坐标换算到 800 契约的方法写清：先 dp=px×361/876，再按顶锚 y 不变、底锚锚底重算、流式超出写滚动位置处理，底部 12dp 单列，跨界元素拆开记，禁止纵向压缩或拉伸。底栏单验按令牌在 800 视口锚底重算：y=724、x=16、w=329、h=64、底距 12、总占用 76、图标 24。ENGINEERING-SPECS、AGENTS、TEST-PLAN、INDEX 同步：B 为长期定版、A 为过渡，迁移顺序先 01-05 契约填数补量、再 06-15 实现时填、全部填满且超差裁决完后 812 口径退役；禁止标题平移、底栏单验、先闭合证据再重录三条保留。本条优先于同日固定视口补四条里把 812 写成统一设计坐标的口径，812 自此只是过渡期设计图来源坐标。
- 为什么改：812 和 800 两套坐标长期并存，每次验收都要解释总高差 12dp，元素 y 到底按哪套锁定没有唯一真源，旧口径数值容易被直接当契约。用户统一建议把十五页在 361x800 上重定版元素契约，812 只在过渡期用共同窗口对齐，填满后退役，一套坐标管到底。
- 影响页面：无界面改动，不改任何页面代码和基准图。影响十五页后续数值验收、PR 证据写法和底栏单验口径；01-05 页后续 PR 要按共同窗口补量 x/y 并裁决超差，06-15 页实现时先填契约行。
- 确认：用户确认（统一建议，B 长期十五页 361x800 重定版元素契约，A 过渡共同窗口）
- 关联 PR：本 PR

## 2026-12-17 当前版本专注 UI，首版保留洗牌尺码建议双收藏启动动画

- 改了什么：design-spec.md 新增「当前阶段与首版范围」节，AGENTS.md 产品定位新增一条。当前版本专注 UI 界面，非 UI 问题后续再细聊；首版保留四项不砍：05 洗牌页、11 尺码建议页、10 收藏与 15 喜欢双列表（不合并）、启动动画（蝴蝶结裙三秒循环动图，不用描线）。
- 为什么改：codex 评审设计方案指出非 UI 问题多处未成契约（计划冒充穿了、AI 能力与照片出端边界、推荐准入结构等），并问首版是否保留洗牌、尺码建议、双收藏、启动动画。用户 2026-12-17 拍板原话：「目前版本专注于UI 界面，别的地方可以后续再细聊。首版保留洗牌尺码建议双收藏启动动画」。推迟讨论不等于取消，细聊时再补规范。
- 影响页面：无界面改动。影响排期口径：05、10、11、15 四页和启动动画确定在首版范围内，按十五页基线实现验收；非 UI 契约问题不阻塞当前 UI 批次。
- 确认：用户确认
- 关联 PR：本 PR

## 2026-12-17 截图固定 361x800 视口和元素数值自动量测

- 改了什么：所有页面截图、Preview、基准图统一固定 361x800 视口，今日页内容态和失败态去掉 h1080dp 全页高度，组件展示由自适应 700 高包满 800，今日页 Preview 由 1080 改 800。新增 scripts/measure-elements.py 和示例 JSON：输入元素名与 design/impl 的 x/y/w/h，输出 Markdown 数值表，任一差值超过 1dp 标超差退出码 1，全过退出码 0。新增 scripts/check-screenshot-size.py 并进 CI 截图 job，基准图不是 361x800 判失败。ENGINEERING-SPECS 逐像素门禁新增固定视口节：设计图裁框缩放同宽同视口、底栏锚底、50% 叠加只辅助、保留差异写依据、证据锚定 SHA。AGENTS、TEST-PLAN、截图基准 README 同步。
- 为什么改：此前今日页用 1080 高、组件展示 700 高、其余 800 高，高度口径不一，设计图对实现没法同视口比，底栏位置和元素 y 坐标不可比。数值表手写差值容易错，脚本生成并用退出码卡门禁。用户 2026-12-17 同意此建议。
- 影响页面：今日页内容态、失败态基准图重录为 361x800，组件展示基准图由 361x700 重录为 361x800；其余基准图尺寸不变。影响所有后续页面截图和数值验收口径。
- 确认：用户确认
- 关联 PR：本 PR

## 2026-12-17 固定视口补四条：812 坐标、禁标题平移、证据先行、底栏单验

- 改了什么：同日固定视口条目追加四条，优先于原口径。一，统一坐标 812 依据：设计图内屏 876px 宽缩放至 361dp 时高 812dp，元素设计坐标统一换算到 361x812，换算式 dp=px×361/876；实现视口仍 361x800，数值表注明两坐标系，禁止混比总高。二，禁止标题平移：50% 叠加必须顶边 (0,0) 对齐，不许按标题首行下移设计层制造重合，偏移本身就是差异如实量。三，先闭合证据再重录：先补齐设计值/实现值/差值/超差结论与叠加图，证据闭合后再重录基准、刷新 PR，避免基准先变证据过期。四，底栏单验：D2 毛玻璃悬浮与设计图平底栏分开单列验证（栏高64/底距12/总占用76/左右内缩16/圆角28/图标24/短线18×3/内容留白92，按 DesignTokens.kt BottomBar 令牌），不计入页面元素差，保留差异写依据。量测脚本同步支持 coordinate_system 字段、design_px 自动换算、group=bottom_bar 单列不计退出码，输出表头注明两坐标系与换算式。ENGINEERING-SPECS、AGENTS、TEST-PLAN 同步。
- 为什么改：codex 评审指出原口径四处漏洞：设计图缩放后高 812 与实现 800 混比总高会误判；按标题平移叠加会把真实偏移藏掉；基准先重录会让已附证据过期；底栏形态差摊进页面差会掩盖或误报页面超差。
- 影响页面：无界面改动。影响所有页面数值验收、叠加图做法、基准重录顺序和底栏验证口径。本 PR 基准图已在证据补齐前用 CI 产物回填，属旧顺序，合并前在本 PR 描述闭合证据，后续 PR 按新顺序执行。
- 确认：用户确认（codex 评审修改优先于原口径）
- 关联 PR：本 PR

## 2026-12-17 每条结论带信源证据

- 改了什么：ENGINEERING-SPECS 新增结论带信源证据节，AGENTS 流程硬约束新增一条。状态、数值、原因、外部事实四类结论必须紧跟可核对证据：文件路径加行号或提交 SHA、PR 链接加 head SHA 和 CI run、同宽对比图加数值清单、测试命令加结果、官方来源链接加查询日期、用户原话加日期。没证据写未验证或推测，不许写成结论。汇报固定三段：结论、证据、未验证项。审批先核证据，证据缺失、过期或不支持结论时退回。
- 为什么改：用户 2026-12-17 明确要求每一条结论都要有相关的信源和证据，避免幻觉。此前出现凭感觉给结论、没量没看就汇报完成的情况，规则落文档约束所有 agent。
- 影响页面：无界面改动。影响所有 PR 描述、检视结论和进度汇报的写法。
- 确认：用户确认
- 关联 PR：本 PR

## 2026-12-17 记录后期主题待办：底栏形态可切换

- 改了什么：design-spec 底部导航节新增后期主题待办。十五页实现完之后做主题，底栏两种形态可切换：原设计图平底贴边加选中黑胶囊托底，现定版 D2 毛玻璃悬浮胶囊加蜜桃粉短线。当前只实现 D2，不提前做切换；后期设置里加形态选项，两种形态亮暗双份截图基准加真机抽检。GitHub Project 同步加待办项
- 为什么改：用户 2026-12-17 看原底栏设计图后提出记录，后期实现完做主题可切换底栏表现形态。先落规范防丢，不影响当前批次
- 影响页面：无当前页面改动。后期影响全部带底栏页面和设置页
- 确认：用户确认记录
- 关联 PR：本 PR

## 2026-12-17 移除整屏模拟器 CI

- 改了什么：整屏真机模拟器截图不再进 CI，删除 CI 的 emulator 手动勾选项和 ui 门控输出；保留 scripts/local-emulator-screenshots.sh，提交前在本地模拟器或真机手动截整屏，图进 PR 描述。EMULATOR-SCREENSHOT-SPEC、ci-spec、TEST-PLAN、DEVICE-SELF-CHECK、INDEX、AGENTS 同步改为本地手动口径。
- 为什么改：整屏模拟器 job 启动和排队太久，卡住 PR。内容截图继续每 PR 在 CI 跑，整屏关系靠本地手动截图和发版前真机抽检。
- 影响页面：无界面影响，影响所有 PR 的 CI 等待和整屏截图流程。
- 确认：用户确认
- 关联 PR：本 PR

## 2026-12-17 CI 并行和模拟器触发收窄

- 改了什么：CI 拆 Lint、Test、Screenshot tests、Build 四 job 并行，Gradle 合并调用加构建缓存；模拟器整屏截图只在界面变更 PR 或手动触发时跑，push 到 main 和非界面 PR 跳过；新增提交前本地整屏截图脚本 scripts/local-emulator-screenshots.sh。
- 为什么改：流程太久，用户要求缩短等待。本地先截先看，CI 模拟器只做复核。
- 影响页面：无界面影响，影响所有 PR 的 CI 等待和截图流程。
- 确认：用户确认
- 关联 PR：#17

## 2026-12-17 初版规范和令牌定版

- 改了什么：十六屏视觉基线定版，亮色纯白、暗色暖黑。色值表、字号五档、间距圆角、图标单色蜜桃粉、蝴蝶结裙 logo、动效十项表和三条曲线数值、加载失败空状态、单品字段表、照片三档规格、AI 接口形状、工程层规范全部定版。设计令牌集中到 DesignTokens.kt 一个文件。
- 为什么改：初版开发前先把规范定死，开发照图照表做，不返工。后续参考 Mobbin、Dribbble、Behance 优化时，有明确改进点再走变更流程。
- 影响页面：全部八屏，今日、衣橱、搭配、试穿、洗牌、录入、周计划、单品详情。
- 确认：用户确认。关键拍板包括 App 名文文衣橱、迁移 Compose、包名 com.wenwen.wardrobe、最低 Android 13、数据全本地预留同步、照片复制压缩不保留原图、分类八类、试穿 30 秒提示 60 秒超时、演示数据小标签。
- 关联 PR：入仓首个 PR。

## 2026-12-17 PR 与提交规范定版

- 改了什么：新增 PR 描述模板、提交规范、问题模板、标签清单；提交类型由五种补为八种
- 为什么改：用户要求按业界最佳实践规定 PR 描述模板和标题提交规范，界面 PR 必须附改前改后 UI 截图方便检视
- 影响页面：全部，流程类规范不影响界面数值
- 谁确认：用户 2026-12-17 确认并要求记录

## 2026-12-17 审计补全：决策全部落文档

- 改了什么：审计全部定版决策落文档情况。AGENTS.md 补入产品规则和流程硬约束两节（锁定替换、统计口径、愧疚话术、logo 不用描线、照片复制压缩、双目标机、PR 改前改后截图、令牌登记、版本号细节、CI 门禁、真机自检、冲突优先级、新 agent 开工顺序）。修正 ENGINEERING-SPECS.md 冲突口径，与 INDEX.md 统一为变更记录最新条目最高。
- 为什么改：用户要求决策形成文档约束，不许只存在记忆里，别的 agent 不一定知道记忆内容。
- 影响页面：全部，流程和约束类，不改界面数值。
- 谁确认：用户 2026-12-17 要求。

## 2026-12-17 规范优化审计小修

- 改了什么：修正数值和口径不一致八处：CHANGELOG 最低版本改 Android 13；DESIGN-TOKENS 次文字、图标底、主按钮底色值与代码版对齐，动效时长五档改 200/240/280/320/480，补商品图卡底等四行令牌；SPECS-DRAFT 去草案标题、试穿改 30 秒提示 60 秒超时、修乱码；胶囊选中滑动 220 改 240 毫秒两处；设计方案图标章选中胶囊颜色与底部导航节统一；工程规范提交类型补齐八种。审计报告见 OPTIMIZE-AUDIT.md，大改动只提建议等用户确认。
- 为什么改：用户要求审计规范找可优化处，数值两处不一致会让开发各写各的。
- 影响页面：全部，数值对齐不改视觉定版。
- 谁确认：用户 2026-12-17 要求审计，小修直接执行，大改动待确认。

## 2026-12-17 CI 规范旧口径修订

- 改了什么：ci-spec.md 全面去旧口径。截图测试改八屏亮暗双份共十六屏，单位 px 改 dp（361dp 宽、热区 44dp 主操作 48dp）；删自带分支和 PR 章节，改引用 ENGINEERING-SPECS.md 和 github/COMMIT-CONVENTION.md，PR 描述引用 github/pull_request_template.md；提交类型对齐八种，分支寿命对齐一周，基准图分支 visual/ 改 baseline/；Renovate 改 Dependabot；分支保护写明私有仓免费版做不到，靠纪律加 CI 门禁，升级 GitHub Pro 后开启。标题改文文衣橱，配套文件和冲突优先级补齐。
- 为什么改：优化审计发现 CI 规范是旧口径，照它搭流水线会漏暗色截图、走旧分支和提交流程、依赖工具和仓库实际不符。用户同意修订。
- 影响页面：全部，流程类规范，不改界面数值。截图门禁覆盖范围由八屏浅色扩为十六屏亮暗。
- 谁确认：用户 2026-12-17 同意。

## 2026-12-17 备份恢复与设置页定版

- 改了什么：新增 BACKUP-SETTINGS.md，定备份导出格式、恢复流程、自动快照和提醒、回收站三十天；设置页作为第九屏补进设计方案逐屏章节，亮暗设计图入基准目录
- 为什么改：优化审计指出备份只有预留、设置页没设计，数据全本地换手机或误删全丢，用户要求设计并写入文档
- 影响页面：新增设置页，衣橱页加设置入口，今日页加备份提醒
- 谁确认：用户 2026-12-17 要求设计，细节待用户审

## 2026-12-17 补齐六个入口目标页

- 改了什么：新增 10 收藏、11 尺码建议、12 分享、13 我的风格、14 穿着统计、15 喜欢六页亮暗设计图、详细设计图和逐屏设计说明；亮暗汇总缩略图更新为十五页。
- 为什么改：优化审计发现入口无目标页，开发会即兴或做死入口，用户要求补充相关设计并更新设计图和总体缩略图。
- 影响页面：新增六页，入口在今日、试穿、搭配、衣橱、洗牌页。尺码建议只给已有衣服合身参考，不卖货导购；统计只留利用率闲置；分享用插画风。
- 谁确认：用户 2026-12-17 要求。

## 2026-12-17 新增资源流程复盘

- 改了什么：工程规范新增页面和资源九项清单
- 为什么改：初版空状态、设置页、目标页、图标都是后补，新增时无清单逐项过
- 影响页面：全部，后续新增页面执行
- 谁确认：用户 2026-12-17 要求复盘

## 2026-12-17 初版规范和资源入仓

- 改了什么：十五页三十张基准图、二十八张详细设计图、三十一个图标、logo、空状态和全部定版规范首次入仓；文档口径统一为十五页和三十一个图标，图片链接改为仓库内相对路径
- 为什么改：用户批准开始入仓开发，后续 agent 以仓库文档为唯一约束来源
- 影响页面：全部，资源和文档入仓，不改界面数值
- 谁确认：用户 2026-12-17 批准

## 2026-12-17 CI 与 PR 语言约定

- 改了什么：CI job 和 step 名称全部英文，PR 标题英文、描述中文
- 为什么改：用户要求，CI 界面和 PR 标题便于扫读，描述中文讲清细节
- 影响页面：无界面影响，流程类
- 谁确认：用户 2026-12-17 确认

## 2026-12-17 PR 标题改英文

- 改了什么：后续 PR 标题用英文（类型前缀加英文一句话），PR 描述保持中文；提交标题同步英文
- 为什么改：用户要求
- 影响页面：全部，流程规范
- 谁确认：用户 2026-12-17

## 2026-12-17 CI 步骤名改英文

- 改了什么：CI workflow 的 job 和 step 名称用英文，PR 标题英文、描述中文
- 为什么改：用户要求流水线标题英文
- 影响页面：全部，流程规范
- 谁确认：用户 2026-12-17

## 2026-12-17 PR 截图范围扩大

- 改了什么：所有 PR 描述都要附截图。界面 PR 附改前改后同屏亮暗截图；非界面 PR 附相关证据截图，如 CI 步骤、测试结果
- 为什么改：用户要求
- 影响页面：全部，流程规范
- 谁确认：用户 2026-12-17

## 2026-12-17 PR 描述截图必须真实展示

- 改了什么：PR 描述正文直接嵌入真实截图，不许只写文件路径。新建页面展示最新效果亮暗，修改页面展示修改前和修改后同屏对比
- 为什么改：PR #5 描述只写路径，用户看不到图
- 影响页面：全部，流程规范
- 谁确认：用户 2026-12-17

## 2026-12-17 PR 截图流程统一

- 改了什么：工程规范新增统一流程六条，覆盖此前零散口径；纯逻辑 PR 不用截图的旧条款废止，改为非界面 PR 附证据截图
- 为什么改：口径散在四处且互相冲突，PR #5 只写路径
- 影响页面：全部，流程规范
- 谁确认：用户 2026-12-17

## 2026-12-17 引入证据锚点规范

- 改了什么：工程规范加入证据锚点、同定义、标记块、过期重录三分类，源自 2026-11-26 PR 前后对比规范，宽度适配 361dp 亮暗双份
- 为什么改：用户要求按最早讨论的截图规范执行
- 影响页面：全部，流程规范
- 谁确认：用户 2026-12-17

## 2026-12-17 PR 描述模板按 11-26 规范重做

- 改了什么：模板含改了什么、影响范围、标记块前后对比带锚点、测试、检查清单、风险回退
- 为什么改：方便后续检视，统一证据格式
- 影响页面：全部，流程规范
- 谁确认：用户 2026-12-17

## 2026-12-17 底栏定版 D2 毛玻璃悬浮胶囊

- 改了什么：底栏改毛玻璃悬浮胶囊现版，栏高 64dp、底距 12dp、总占用 76dp 不压缩，选中蜜桃粉短线，图标加粗，暗色暖灰棕半透明不用近黑。令牌新增底栏三色和 BottomBar 规格，方案底栏节和基准说明同步
- 为什么改：骨架胶囊只托图标看着奇怪，暗色太黑衬得图标难看，用户在多方案对比后选 D2 现版
- 影响页面：今日、衣橱、搭配、周计划等带底栏页面
- 谁确认：用户 2026-12-17

## 2026-12-17 UI 对比图范围澄清

- 改了什么：只有 UI 修改才需要 PR 描述 UI 前后对比图。非 UI PR 写明不涉及界面，不硬凑对比图
- 为什么改：用户澄清，避免非 UI PR 硬凑图
- 影响页面：全部，流程规范
- 谁确认：用户 2026-12-17

## 2026-12-17 质量门禁落地

- 改了什么：Kover 覆盖率门禁行 80 分支 70 进 CI，界面层排除靠截图和交互测试；对比度自动检查文字组合不低于 4.5 比 1；截图测试 CI 只验不录，缺基准判失败；实施计划、测试计划、整体把控文档和 09 设置页标注图入仓
- 为什么改：测试计划已定标准，批次1 质量线落门禁，防回归不靠自觉
- 影响页面：全部，流程规范
- 谁确认：用户 2026-12-17

## 2026-12-17 真机自检清单和性能冒烟脚本

- 改了什么：新增 DEVICE-SELF-CHECK.md 双机自检清单（Magic6 管布局质感，Ace 2 Pro 管性能兼容，TalkBack 核心闭环、字体放大、毛玻璃降级、记录模板）；新增 tools/device-smoke.sh 性能冒烟脚本和自测，自测进 CI。网格冒烟线定为掉帧不超过 5%、p95 不超过 16ms，是冒烟执行口径，不改定版预算。INDEX、REPO-STRUCTURE、TEST-PLAN 同步登记 tools 目录和清单入口
- 为什么改：批次 2 的 C2 先落清单和脚本，十五页没齐之前 App 内自检页截十五页没有意义。预算数值散在三份规范里，真机执行没有统一清单和工具，结论容易各说各话
- 影响页面：全部，质量流程类，不改界面数值。底栏现状是半透明降级形态，清单里写明，加真模糊时重跑降级项
- 谁确认：用户 2026-12-17 批准批次 2 三线并行开工，C2 清单和冒烟阈值待用户审 PR

## 2026-12-17 CI 模拟器整屏截图方案

- 改了什么：新增 EMULATOR-SCREENSHOT-SPEC.md，CI 模拟器截含状态栏和导航栏的整屏图，十五页亮暗双份基准对比，固定 API 33、361dp 宽、手势导航、demo mode 固定状态栏、种子数据，阈值沿用 ci-spec 第 10 节，试点一页跑通稳定后转必需门禁。ci-spec 删除不跑模拟器仪器测试旧条目，改为模拟器只跑整屏截图。DEVICE-SELF-CHECK 发版前清单扩为真机抽检：核心五页双机亮暗必抽、改动页必抽、其余轮换、十五页完整版和 1.0 前全抽。TEST-PLAN、INDEX、AGENTS 同步登记
- 为什么改：Roborazzi 内容截图截不到状态栏导航栏，证明不了底栏和手势条、安全区的整屏关系。用户同意模拟器整屏截图方案补这一块，真机抽检管挖孔、真实照片、触摸和厂商差异，两样不互相替代
- 影响页面：全部，质量流程类，不改界面数值。本 PR 只定规范和清单，模拟器接入单独试点 PR，试点落地前不许宣称整屏截图已验证
- 谁确认：用户 2026-12-17 同意 CI 模拟器整屏截图方案
## 2026-12-17 系统栏沉浸铺满、底栏外层透明

- 改了什么：design-spec 底部导航节新增系统栏规则。状态栏和导航栏透明、页面底色铺满，亮色深图标、暗色浅图标，内容避让状态栏、挖孔和导航栏；底栏外层透明只留毛玻璃胶囊，悬浮叠加，不预留整条区域。不改任何设计令牌数值。
- 为什么改：test.4 真机反馈两处问题，亮色底栏下方有一条白色轨道，顶部状态栏是灰条。根因是没开沉浸铺满，系统栏用了主题默认底色，底栏槽位又在胶囊外预留整条区域。
- 影响页面：全部页面。带底栏页面底栏四周透明，内容可透过胶囊；无底栏页面顶部和底部同样避让系统栏。
- 谁确认：用户 2026-12-17 真机反馈并要求修复

## 2026-12-17 模拟器整屏截图基准和真机系统栏抽检

- 改了什么：新增本地手动整屏截图脚本和基准，含状态栏和导航栏，改前改后亮暗各一张同定义截，改后和入仓基准比并查系统栏颜色和图标亮暗。整屏截图不进 CI。TEST-PLAN、真机手测和发版回归清单同步加系统栏抽检：双机亮暗各一遍，状态栏无灰条、底栏下方无白色轨道。
- 为什么改：截图测试不画系统栏，沉浸铺满和底栏轨道这类问题在基准图里看不见，test.4 是真机才发现。本地整屏截图提交前先拦，真机清单保证发版前双机再确认。
- 影响页面：全部页面。基准在 app/src/androidTest/screenshots/fullscreen/，只供本地手动对比。
- 谁确认：用户 2026-12-17 同意 CI 模拟器整屏截图方案

## 2026-12-17 逐像素对比门禁

- 改了什么：ENGINEERING-SPECS 新增逐像素对比门禁。设计图按高保真对待，同宽 361dp 对比图左设计右实现亮暗双份，裁手机框和状态栏并注明口径；每页附数值清单逐项量字体、图标、高度、间距、图片、颜色，差值不超过 1dp，字体族和图标形状不一致判不通过；缺素材先反馈缺失清单生成，不许随便找图标或符号顶替，临时顶替标注待补；新增页面无改前图，设计图对实现标注 Preview，不拿占位页冒充改前；保留差异逐条写规范依据。AGENTS 和 PR 模板同步加门禁条目和清单项
- 为什么改：批次 3、4 页面第一次实现时只对布局骨架，字体偏大、图标变形和缺失、占位素材、截图高度口径不一致，都是用户看图才发现。保证过多次仍靠感觉验收，必须把量数值写成门禁
- 影响页面：全部界面 PR，流程规范，不改界面数值
- 谁确认：用户 2026-12-17 要求逐像素对比、高保真一模一样、缺素材反馈重新生成

## 2026-12-17 界面证据分类和对齐参考系

- 改了什么：ENGINEERING-SPECS 界面证据改成四类写死。新增页面只对设计图，左设计图右实现标注 Preview，没有改前图；修改已合入页面对已合入最新基准，基准锚点是合并基点 main；视觉修复设计图和已合入基准两者都对；非界面写明不涉及界面。页面未合入时本分支上一个提交不算已合入基准。术语分清设计图、已合入基准、截图基准，描述不许只写含糊的基准图。数值清单按类型定列，不许只写散文，量不出的写未量测。AGENTS 和 PR 模板同步
- 为什么改：#18 到 #22 都是第一次实现，描述却出现占位页当改前、本分支上一个提交当 Before、设计图叫基准图、锚点过期、数值清单缺失或散文等问题。旧规则多处口径不一致，执行者各选一种。用户定版参考系：新增对设计图，修改对已合入最新基准，视觉修复两者都看
- 影响页面：全部界面 PR，流程规范，不改界面数值。#18 到 #22 描述按新规则刷新
- 谁确认：用户 2026-12-17

## 2026-12-17 图标集补齐八个

- 改了什么：图标集新增 plus、dress、more、expand、layers、arrow-right、unlock 七个，settings 改齿轮形。24 网格、线宽 1.8、圆头、单一蜜桃粉强调，和原三十一个同风格。图标总数三十八个，衣橱页和搭配页临时文字符号与 Material 图标全部换成本图标集
- 为什么改：衣橱页加号、搭配页省略号和箭头是临时文字，图层和全屏借了 Material 图标，设置图标像太阳不像齿轮，解锁状态没有对应图标
- 影响页面：02 衣橱、03 搭配，其余页面后续可用新图标
- 谁确认：用户 2026-12-17 要求补齐缺失图标

## 2026-12-17 图标集补齐左箭头和实心状态

- 改了什么：图标集新增 chevron-left、like-filled、bookmark-filled 三个，图标总数四十一个。more、expand、unlock（开锁）已在本分支先行入仓，本次核对齐全并给 unlock 补锁孔竖线。24 网格、线宽 1.8、圆头、单一蜜桃粉强调，和现有图标同风格，SVG 和 Android drawable 一起入仓，预览页同步更新。今日页全屏、喜欢、收藏、尺码、分享和共享标题栏返回的 Material 临时图标换成本图标集，喜欢和收藏选中态用实心版
- 为什么改：试穿、洗牌、搭配页量测发现缺左箭头、实心喜欢、实心收藏，临时借 Material 图标形状和设计图不一致
- 影响页面：01 今日、02 衣橱共享标题栏，其余页面后续可用新图标
- 谁确认：用户 2026-12-17 要求补齐缺失图标

## 2026-12-17 发版与应用内升级手册

- 改了什么：新增 docs/RELEASE-UPGRADE-RUNBOOK.md，完整记录选版本号、打 tag、Release workflow 构建、manifest.json 清单 Ed25519 签名、同步公开更新渠道、首次手动安装、设置页入口、应用内升级、验证记录、停推、不能降级时发更高修复版和常见问题。README、docs/INDEX.md、AGENTS.md、docs/UPDATE-CHANNEL.md 增加手册入口。docs/versioning.md 同步当前实现口径：清单文件是 manifest.json 和 manifest.json.sig；测试包还不能直接改成稳定清单；后台周期检查、mandatory 强制升级和 status withdrawn 撤回还没有实现；停推靠不发布或成对退回上一版签名清单。
- 为什么改：用户 2026-12-17 在荣耀 Magic6 完成 test.5 应用内升级 test.6 后，要求记录流程，避免以后找不到发版流程。原有文档记录了渠道原理，但操作步骤、真机入口、验证证据和未实现项分散，后续执行者容易误以为后台检查、同包晋升和撤回字段已经生效。
- 影响页面：设置页应用更新卡片和发版流程；不改界面数值，不改客户端代码。
- 谁确认：用户 2026-12-17 要求记录发版升级流程，并明确先不着急找朋友验证一加 Ace 2 Pro。

## 2026-12-17 设置页更新日志最小展示

- 改了什么：设置页抽成最小可用页，应用更新卡片复用现有清单检查展示更新日志。发现新版显示摘要并可展开；无更新也能看日志；检查失败显示上次成功缓存并可重试，无缓存显示空占位。不新建后端，不改变清单、下载、校验和安装逻辑。
- 为什么改：用户要求先只涉及 UI、不复杂化，避免升级后看不到本版变化，也避免 #18 衣橱页同步时设置入口丢失更新卡片。
- 影响页面：09 设置页最小可用版；完整设置项后续按设计图实现。
- 谁确认：用户 2026-12-17 定先只涉及 UI 不复杂。

## 2026-12-17 衣橱页元素契约修复与 CI 测点

- 改了什么：02 衣橱页保留搜索，网格顶部内边距 14dp 改 3dp 并补安全区，顶栏圆钮视觉贴右上角且触摸盒 44x48dp，入口行排在首屏九件之后且十二件演示数据不减。量测脚本新增 check_fields，字形元素只判定位置 x/y，字形宽高作参考；衣橱量测进 CI，WardrobeScreenTest 进 Test job 并增加 bounds 测点。
- 为什么改：codex 裁决 #18 不通过，整页下移约 11dp、入口行首屏不可见，且 CI 绿与量测失败不一致。原 CI 未运行量测脚本，Test job 未包含 WardrobeScreenTest。
- 影响页面：02 衣橱页；量测脚本和 CI 测点影响后续逐页建账。
- 谁确认：用户 2026-12-17 要求与 codex 讨论、只关心结果；按 codex 方案修复。
