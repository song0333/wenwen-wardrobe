# 设计令牌（定版）

数值唯一真源。界面只许引用令牌，不许写死。改令牌算大改版：页面专属令牌随页面 PR、全 App 令牌单独 PR，附改前改后截图、在 SPEC-CHANGELOG 登记原因。代码版 DesignTokens.kt 与本文数值必须一致，改一处同步另一处。app 内 `ui/theme/DesignTokens.kt` 与 `docs/DesignTokens.kt` 副本必须逐字一致。

口径统一（2026-12-17 逐节审计，变基 #50 后更新）：语义名以代码令牌名为准，中文名只作说明；底栏只留滑动药丸、蜜桃粉短线已移除（D5）；图标共享集四十七个 SVG 加天气位图（Issue #401）；底栏图标本体 22，图标绘制网格 24，两者不许混写；旧导航圆角 22、旧 Tab 胶囊托底只属后期主题形态一，现版不实现。搜索框设计图实测高 33 圆角 12，代码令牌旧值 44/22 由 PR #18 改齐，合入前如实登记不一致。

## 颜色语义

| 令牌名 | 中文说明 | 亮色 | 暗色 | 用途 |
|---|---|---|---|---|
| pageBackground | 页面底 | #FEF4F5 | #28221D | 页面背景，系统栏后延伸（亮片3 #611 粉底，暗片4 #612 暖棕黑） |
| surface | 表面 | #FFFFFF | #3B352F | 卡片、搜索框（亮片3 白卡，暗片4 暖棕卡） |
| outlineSubtle | 通用发丝描边 | #EFE3E1 | #4A423B | 卡片/输入发丝描边与分隔线（#578 片2，亮片3/暗片4 换修正值） |
| outlineStrong | 通用描边 | #E4D5D2 | #5D534A | 卡片/输入/胶囊不透明描边（#578 片2，亮片3/暗片4 换修正值） |
| switchTrackOff | 开关关态轨 | #111111 10% | #F3EDE4 20% | 详情页自定义开关关态轨（Issue #578 片2） |
| settingsCardSurface | 设置卡面 | #FFFFFF | #3B352F | 09 设置卡面，亮暗等值 surface |
| settingsSegmentTrack | 设置分段轨 | #F7F2F0 | #4A423A | 09 外观分段轨，亮暗等值 surfaceMuted |
| settingsSwitchThumb | 设置开关钮 | #FFFFFF | #F0E6D6 | 09 开关钮，无参考元素冻结未验证 |
| textPrimary | 主文字 | #1D1718 | #F7EFE3 | 标题正文（亮片3/暗片4） |
| textSecondary | 次文字 | #7D7370 | #AEA196 | 说明小字（亮对白卡 4.61/粉页底 4.27 例外；暗对卡 4.80） |
| primaryButton / onPrimaryButton | 主按钮底/字 | #FF8493 / #FFFFFF | #CD7049 / #FFF4E1 | 主按钮平涂兜底等值 accent/onAccent，CTA 走 primaryGradient（亮白字 2.34、暗奶油字 3.21 用户确认例外） |
| danger | 危险色 | #C0392B | #F2B8B5 | 删除/错误危险动作文字（亮片3 修正值；暗不变，参考图无此元素未验证） |
| dangerContainer / onDangerContainer | 危险提示容器底/字 | #F9DEDC / #410E0B | #8C1D18 / #F9DEDC | M3 errorContainer/onErrorContainer 接线，冻结等值承接基线 M3 默认实值（#610 片2） |
| productCardBackground | 产品卡容器底 | #FFFFFF | #3B352F | 大卡网格图框容器，等值 surface（#369，亮片3/暗片4） |
| photoBackdrop | 商品小图衬底 | #FBF6F3 | #453D36 | 宽高不超过 72dp 的小图框，不用于大卡整行主图（亮暖白，暗暖棕等值 surfaceRaised） |
| bottomBarGlass | 底栏毛玻璃底 | #FFFFFF 80% | #3A3129 80% | D2 悬浮底栏半透明底，暗色不黑 |
| bottomBarBorder | 底栏边框 | #111111 10% | #F3EDE4 20% | 悬浮底栏细边框 |
| bottomBarShadow | 底栏阴影 | #000000 5% | #000000 6% | 悬浮底栏手工阴影（Issue #145/#551，#578 片4 补表行） |
| bottomBarUnselected | 底栏未选中 | #7D7370 | #AEA196 | 未选中图标文字，亮暗等值 textSecondary |
| bottomBarPill | 底栏药丸 | #FF8493 12% | #CD7049 20% | 滑动药丸托底，accent alpha 推导未校准，片5 定版 |
| bottomBarPillPressed | 底栏药丸按下 | #FF8493 18% | #CD7049 26% | 按下态透明度加深一档，accent alpha 推导未校准片5 定版 |
| onBottomBarAdd | 加号本体 | #FFFFFF | #FFF4E1 | 亮白暗奶油，等值 onAccent |
| bottomBarAddBorder | 加号描边 | #FFFFFF | #FFF4E1 | 隔开毛玻璃，暗色奶油环，等值 onAccent |
| bottomBarSolid | 实心栏体 | #FFFFFF | #2A241E | #606 修正值，默认贴底栏（Issue #613） |
| bottomBarSolidBorder | 实心顶边发丝线 | #EFE3E1 | #4A423B | 等值 outlineSubtle，未验证 |
| bottomBarSolidPill | 实心选中胶囊 | #FFE4E6 | #533423 | 等值 accentSoft |
| bottomBarSolidPillPressed | 实心胶囊按下 | #FFD3D9 | #63402B | accentSoft 向 accent 推导，未验证 |
| bottomBarSolidSelected | 实心选中图标标签 | #D34E67 | #DE8F66 | 等值 accentStrong |
| bottomBarSolidUnselected | 实心未选中 | #7D7370 | #AEA196 | 等值 textSecondary |
| drawerScrim | 抽屉遮罩 | #000000 32% | #000000 32% | 加号抽屉模态遮罩（Issue #291） |
| overlayBase | 浮层压暗基色 | #000000 | #000000 | FanMenu 聚光压暗与弧盘阴影基色，alpha 由调用点动态给（Issue #578 片1） |
| chipSelected / onChipSelected | 分类胶囊选中底/字 | #FFE4E6 / #D34E67 | #533423 / #DE8F66 | 分类选中，等值 accentSoft/accentStrong（选中字/胶囊亮 3.46/暗 4.37 例外） |
| stateSelected / onStateSelected | 状态胶囊选中底/字 | #FFE4E6 / #D34E67 | #533423 / #DE8F66 | 单品四态选中，等值 accentSoft/accentStrong |
| imageBadgeBackground / onImageBadge | 图片胶囊底/字 | #000000 32% / #FFFFFF 92% | #000000 32% / #FFFFFF 92% | 图片上页码与左右滑提示胶囊，亮暗同值（Issue #137 新增） |
| weatherCapsuleBackground | 天气胶囊底 | #FCE4E9 | #FCE4E9 | 今日天气胶囊浅粉底亮暗同值，无参考元素冻结，暗协调性登记未验证（#401/#612） |
| accent | 强调填充 | #FF8493 | #CD7049 | 大面积填充/实心图形/开关轨（#609 片1，亮主粉/暗陶土） |
| accentStrong | 强调小字 | #D34E67 | #DE8F66 | 强调小字/小图标/光标/选中字（亮片3/暗片4） |
| accentSoft | 强调浅底 | #FFE4E6 | #533423 | 选中胶囊托底（亮软粉/暗深棕） |
| onAccent | 强调填充前景 | #FFFFFF | #FFF4E1 | accent/渐变上前景，亮白字/暗奶油字参考图口径（2.34/3.21 例外） |
| surfaceRaised | 弹层容器 | #FFFFFF | #453D36 | 弹层/浮条容器（亮白与 surface 同值靠阴影描边分层；暗暖棕高一档） |
| surfaceMuted | 图标托底 | #F7F2F0 | #4A423A | 图标托底/弱填充（亮暖灰/暗暖棕） |
| selectedWash | 选中洗底 | #FBECEB | #4C4039 | 选中选项行洗底（亮片3/暗片4） |
| aiStrip | AI 理由条 | #FFE7EA | #453228 | AI 理由胶囊行底，文字 textPrimary（#598 接入） |
| selectedBorder | 选中描边 | #F6A8B2 | #B57553 | 选中/封面描边（亮片3/暗片4） |
| shadowAccent | 强调阴影基色 | #FF8493 | #CD7049 | spot/ambient 阴影，等值 accent（推导未校准） |
| primaryGradientStart / primaryGradientEnd | 主按钮渐变起止 | #FFA3AE / #FF7A8A | #CD7049 / #C96A44 | 主按钮横向渐变，片3 亮/片4 暗启用渲染 |
| addGradientStart / addGradientEnd | 加号渐变起止 | #FFB6BF / #FF93A2 | #CD7049 / #C66A45 | 加号横向渐变，片3 亮/片4 暗启用渲染 |

照片不随模式变暗。修正色板（用户 2026-12-26 确认 #606 色卡）：亮粉页底、白卡、主粉渐变白字（#611 片3）；暗暖棕黑页底、暖棕卡、陶土渐变奶油字（#612 片4，吸收 #600，旧值作废）。bottomBarSolid 亮 #FFFFFF/暗 #2A241E 已随片5 #613 落字段，默认实心贴底栏。旧名字段 accentCamel/accentPink/iconBackground 与零消费者 bottomBarAdd 已于片6 #614 删除：实心粉消费者等值迁 accent、图标底等值迁 surfaceMuted、图示驼色走 IllustrationColors.camel 固定板；primaryButton/onPrimaryButton、chipSelected/onChipSelected、stateSelected/onStateSelected、bottomBarSolid 系为组件语义字段保留，单源等值指向语义字段不复制字面量。token-audit 禁旧名回潮并机器校验 docs/DesignTokens.kt 镜像逐字一致。正文和次级文字对比度不低于 4.5:1 自动检查，例外逐对登记：亮白字/主粉 2.34、渐变深端 2.50、选中字/胶囊底 3.46、次级字/粉页底 4.27；暗奶油字/陶土 3.21、渐变深端 3.43、选中字/胶囊底 4.37，均为参考图原样观感用户确认口径，不假装达标。开关/天气胶囊/danger 暗值/毛玻璃 alpha 无参考元素冻结现值未验证，底栏药丸 accent alpha 推导片5 定版。M3 onError=pageBackground（暗奶油对 danger 仅 1.57，改页底亮 5.04/暗 9.20）。

## 字号

字号三档收敛（Issue #524，用户 2026-12-23 定版，替代逐页取值）：全仓只许 24/15/13sp 三档，标题 24、正文与按钮 15、说明与标签 13；次级与区块标题归 15 档，层级靠字重、衬线、颜色、行高与间距区分，不新增第四档。选档规则：旧值小于 14 归 13，14 至 19.5 归 15，大于 19.5 归 24（最近档，边界并列归中档）；行高按原比例缩放四舍五入，字号未变档行高不动。55 个语义档分布 24 档 3 个、15 档 18 个、13 档 34 个，语义名保留同值分名；changeLikeText13p5 改名 outfitNameText、lockRowText10p5 改名 lockRowSubText。字阶复合化（Issue #577 1a）：新增 5 个复合档 bodyMedium/bodyStrong/captionStrong/bodyLineStrong/captionDenseStrong，承接页面重复的固定字重 copy，字号/字体/行高与基底档原样相等；删除 6 个无调用档 outfitCardTitle/captionNote/slotLabel/aiCompleteLabel/changeLikeText/outfitNameText（titleLarge 经 Theme headlineLarge 在用保留），现 54 档分布 24 档 3 个、15 档 19 个、13 档 32 个，39 档带行高、15 档无行高不强行补齐，letterSpacing 全档未指定（中文不加非零字距、无设计证据不写装饰性 0.sp）。空间不足改容器布局，不回退小字号。token-audit 与 TokenTest 机器拦截第四档。跟随系统字体，不内置字体文件。标题衬线中文，正文无衬线。

| 令牌名 | 字号/行高 | 字重 | 字体 | 用途 | 适用页面（调用点，基线 af7aba05） |
|---|---|---|---|---|---|
| titleLarge | 24sp/无行高 | SemiBold | 衬线 | 页面标题 | Theme headlineLarge 映射（#577 核查保留，无页面直接调用） |
| titleSmall | 15sp/无行高 | Medium | 无衬线 | 卡片标题、单品名 | shuffle×4、wardrobe×4、components×3、imports×2、match×2、settingsdetail×2、flowimport×1、museimport×1、myoutfits×1、theme×1（共 21 处） |
| body | 15sp/无行高 | Normal | 无衬线 | 按钮文字、列表主信息 | flowimport×5、myoutfits×4、settingsdetail×4、tryon×4、wardrobe×4、tagparams×3、components×2、flowselector×2、museimport×2、update×2、flowedit×1、settings×1、theme×1（共 35 处） |
| bodyMedium | 15sp/无行高 | Medium | 无衬线 | 正文复合档，承接 body copy Medium（#577 1a 定义、1b 迁移） | flowimport×3、flowedit×1、tagparams×1（共 5 处） |
| bodyStrong | 15sp/无行高 | SemiBold | 无衬线 | 正文复合档，承接 body/titleSmall copy SemiBold（#577 1a 定义、1b 迁移） | flowedit×7、tryon×5、match×4、components×3、flowimport×3、imports×2、settingsdetail×2、wardrobe×2、museimport×1、tagparams×1、update×1（共 31 处） |
| caption | 13sp/无行高 | Normal | 无衬线 | 颜色尺码、状态说明 | flowimport×33、wardrobe×12、tagparams×10、match×7、myoutfits×7、settingsdetail×7、components×6、flowselector×4、imports×4、shuffle×4、flowedit×3、detail×2、settings×2、update×2、museimport×1、navigation×1、style×1、theme×1、tryon×1（共 108 处） |
| captionStrong | 13sp/无行高 | SemiBold | 无衬线 | 说明复合档，承接 caption/labelLarge copy SemiBold（#577 1a 定义、1b 迁移） | tagparams×6、flowimport×5、wardrobe×2、flowedit×1、flowselector×1、match×1、settingsdetail×1、shuffle×1（共 18 处） |
| label | 13sp/无行高 | Normal | 无衬线 | 角标、图片内标注、Tab 标签 | components×4、myoutfits×3、settingsdetail×3、museimport×1、tryon×1（共 12 处） |
| labelLine | 13sp/行高17 | Normal | 无衬线 | 小字标签定版行高语义档（Issue #425 第三步片 0，同值承接 22 处 lineHeight=14 裸 copy，基底 10.5sp 处 copy 字号） | tryon×7、flowedit×2、imports×2、notice×2、shuffle×2、wardrobe×1（共 16 处） |
| labelCompact | 13sp/行高15 | Normal | 无衬线 | 小字紧凑行高语义档（Issue #485 第三波 E1，同值承接今日单品短名裸 copy 行高） | shuffle×1（共 1 处） |
| rowTitle | 13sp/行高17 | SemiBold | 无衬线 | 设置卡行标题（Issue #490 第三波 E5，同值承接裸 copy） | settingsdetail×2（共 2 处） |
| rowDescription | 13sp/行高17 | Normal | 无衬线 | 设置卡行说明（Issue #490） | settingsdetail×1（共 1 处） |
| settingsFootnote | 13sp/行高19 | Normal | 无衬线 | 设置页脚注（Issue #490） | settingsdetail×1（共 1 处） |
| bodyCompact | 13sp/行高18 | Normal | 无衬线 | 状态提示与长文正文（Issue #490） | settingsdetail×2、tryon×2（共 4 处） |
| labelLarge | 13sp/无行高 | Normal | 无衬线 | 小按钮文字（Issue #490） | flowselector×6、flowedit×5、tryon×3、flowimport×1、settingsdetail×1、shuffle×1（共 17 处） |
| captionLine | 13sp/行高20 | Normal | 无衬线 | 说明定版行高，升级弹窗正文（Issue #490） | update×1（共 1 处） |
| captionCompact | 13sp/行高17 | Normal | 无衬线 | 搜索占位与筛选胶囊（Issue #486） | wardrobe×3、detail×2、imports×1（共 6 处） |
| itemName | 13sp/行高16 | Medium | 无衬线 | 网格单品名（Issue #486） | myoutfits×1、wardrobe×1（共 2 处） |
| badgeLabel | 13sp/行高16 | SemiBold | 无衬线 | 筛选计数角标（Issue #486） | wardrobe×1（共 1 处） |
| imageBadgeLine | 13sp/行高17 | Normal | 无衬线 | 预览页码与照片说明标注（Issue #486） | flowedit×3、wardrobe×2、detail×1（共 6 处） |
| bodyLine | 15sp/行高20 | Normal | 无衬线 | 正文定版行高（Issue #486 E2 第二片，半粗处 copy 字重） | detail×4（共 4 处） |
| bodyLineStrong | 15sp/行高20 | SemiBold | 无衬线 | 正文定版行高复合档，承接 bodyLine copy SemiBold（#577 1a 定义、1b 迁移） | detail×2（共 2 处） |
| bodyRelaxed | 15sp/行高22 | Normal | 无衬线 | 详情状态卡正文（Issue #486） | detail×1、imports×1（共 2 处） |
| captionDense | 13sp/行高16 | Normal | 无衬线 | 说明紧凑行高（Issue #486） | detail×3、imports×1、style×1（共 5 处） |
| captionDenseStrong | 13sp/行高16 | SemiBold | 无衬线 | 说明紧凑行高复合档，承接 captionDense copy SemiBold（#577 1a 定义、1b 迁移） | detail×1（共 1 处） |
| captionRelaxed | 13sp/行高18 | Normal | 无衬线 | 说明宽松行高，字段名与单品 meta（Issue #486） | detail×2、flowedit×2、imports×2、tryon×2（共 8 处） |
| sectionTitle | 15sp/行高20 | SemiBold | 无衬线 | 详情区块标题（Issue #486） | detail×1（共 1 处） |
| detailTitle | 24sp/行高30 | SemiBold | 衬线 | 单品名（Issue #486） | detail×1（共 1 处） |
| coverBadgeLabel | 13sp/行高17 | Normal | 无衬线 | 缩略图封面标（Issue #486） | detail×1、flowedit×1（共 2 处） |
| pagerLine | 13sp/行高17 | Normal | 无衬线 | 轮播页码，与 imageBadgeLine 同值分名（Issue #486） | detail×1（共 1 处） |
| bodyTight | 15sp/行高19 | SemiBold | 无衬线 | 搭配按钮与部位单品名（Issue #487） | tryon×4（共 4 处） |
| captionNotice | 13sp/行高19 | Normal | 无衬线 | 搭配提示小字（Issue #487） | imports×2、tryon×1（共 3 处） |
| micro | 13sp/无行高 | Normal | 无衬线 | 设计图小字 | flowimport×2、flowedit×1、flowselector×1（共 4 处） |
| nano | 13sp/无行高 | Normal | 无衬线 | 设计图更小字 | flowimport×3、flowselector×1（共 4 处） |
| headerPrimaryTitle | 24sp/行高30 | SemiBold | 衬线 | 一级 Header 标题左对齐（Issue #401 方案 C） | components×1（共 1 处） |
| headerPrimarySubtitle | 13sp/行高17 | Normal | 无衬线 | 一级 Header 副标题一行 | components×1（共 1 处） |
| headerSecondaryTitle | 15sp/行高19 | SemiBold | 衬线 | 二级标题栏标题居中 | imports×2、components×1、myoutfits×1（共 4 处） |
| headerSecondarySubtitle | 13sp/行高17 | Normal | 无衬线 | 二级标题栏副题居中 | components×1（共 1 处） |
| lockRowText | 13sp/行高15 | SemiBold | 无衬线 | 锁定行主字（#487） | flowselector×1（共 1 处） |
| lockRowSubText | 13sp/行高16 | Normal | 无衬线 | 锁定行副字（#487，#524 改名） | flowselector×1（共 1 处） |
| sectionTitleText | 15sp/行高19 | Medium | 衬线 | 风格页区块标题衬线（#487） | style×2（共 2 处） |
| styleTagChipText | 15sp/行高18 | Normal | 无衬线 | 风格标签胶囊（#487） | style×3、tryon×2（共 5 处） |
| summaryCardText | 13sp/行高18 | Normal | 无衬线 | 风格摘要卡（#487） | style×1（共 1 处） |
| categoryCardText | 13sp/行高16 | SemiBold | 无衬线 | 录入品类卡（#488） | imports×1（共 1 处） |
| entryCardText | 15sp/行高19 | SemiBold | 衬线 | 录入入口卡衬线（#488） | imports×1（共 1 处） |
| primaryActionText | 15sp/行高20 | SemiBold | 无衬线 | 录入主操作（#488） | imports×1（共 1 处） |
| museImportRowText | 15sp/行高20 | SemiBold | 无衬线 | Muse 标签包行（#488） | imports×1（共 1 处） |
| editTitleText | 15sp/行高19 | SemiBold | 无衬线 | 编辑页标题（#488） | flowedit×1（共 1 处） |
| tryOnQueueConfigCardText | 15sp/无行高 | SemiBold | 无衬线 | 试穿队列配置卡（#489） | tryon×1（共 1 处） |
| readOnlyRowText | 13sp/无行高 | Normal | 无衬线 | 试穿只读行（#489） | tryon×2（共 2 处） |
| noticeBoxText | 13sp/行高19 | Normal | 无衬线 | 试穿提示框（#489） | tryon×1（共 1 处） |
| primaryButtonText | 15sp/无行高 | SemiBold | 无衬线 | 试穿配置主按钮（#489） | tryon×2（共 2 处） |
| healthStepsText | 13sp/无行高 | Bold | 无衬线 | 试穿健康检查步骤（#489） | tryon×1（共 1 处） |
| tryOnPrimaryButtonText | 15sp/行高18 | SemiBold | 无衬线 | 试穿主按钮（#489） | tryon×1（共 1 处） |

映射表 54 档与 DesignTokens.kt Typography 逐项核对（Issue #576 基线 af7aba05 建表，
#577 1a 更新）：24 档 3 个、15 档 19 个、13 档 32 个；39 档带行高、15 档无行高
（不强行补齐）；适用页面为 Typography 直接引用计数（基线 af7aba05 建表，#577 1b 迁移后
受影响 11 档已重数，其余沿基线）。原 7 档无直接调用核查结论（#577 1a）：titleLarge 经 Theme
headlineLarge 在用保留；outfitCardTitle/captionNote/slotLabel/aiCompleteLabel/
changeLikeText/outfitNameText 无任何消费者删除。扫描格式与 .copy 白名单见
docs/AGENT-RULES.md。

行高口径：语义档行高写进令牌为准（#524 后 Header 四档 30/17/19/17sp）；契约表里的行高是各 PR 实测记录，不许引用成定版行高。逐页量测如实登记字号档、行高、字重、衬线无衬线；字形高不等于字号。

## 间距与圆角

间距：pageMargin 20、cardGap 12、contentGap 16（Issue #425 第三步片 0 内容间隔档，14dp 间距收敛目标）、sectionGap 24、gridColumnGap 10、minTouchTarget 44，主操作触摸 touchLarge 48，单位 dp。小间距档位（Issue #485 第三波 E1 零差异同值承接）：microGap 2、tinyGap 4、badgeGap 5、inlineGap 6、compactGap 8、looseGap 10，间距与内距同取；miniGap 3（角标上下内距）、chipGap 7（胶囊横距与预览标签上下内距）为 Issue #486 补档。gridColumnGap 10 是单品横条列间距，衣橱网格列距 11 见 Wardrobe.gridColumnGap，两者分名。Header 副标题粉点 subtitleDotSize 5。

Header 几何（Issue #401 方案 C，用户 2026-12-21 定版，令牌对象 WenwenTokens.Header）：顶距 topInset 8（安全区下沿起算）、边距 sideMargin 16，一级内容高 primaryContentHeight 56、总高 64，二级标题行 secondaryTitleRowHeight 44、顶栏总高 52（副题在标题行下方不计入），副题到内容 secondarySubtitleGap 14，返回图标 backIconSize 22、热区 backTouchSize 44，天气图标 weatherIconSize 24、胶囊视觉高 weatherCapsuleHeight 40、热区高 weatherTouchHeight 48，单位 dp。Header 边距统一 16，内容区边距保留各页契约（衣橱搜索与网格 13、设置卡 12、二级内容 20），登记为有意差异，不整页改宽。140% 系统字号下 Header 行高用最小高随内容长高推内容，不遮挡。

圆角：cardLarge 24、cardSmall 16、entryCard 20、cardMedium 20（收藏卡与长按预览照片，与 entryCard 同值分名，Issue #486）、smallSurface 12（小面档，Issue #425 第三步片 0 由 searchField 正名同值，搜索框/照片格/小控件同取，设计实测 PR #18 已改齐）、capsule 全圆（高度一半）、sheetTop 抽屉顶圆角 28（Issue #485）、底栏 28、药丸 26，单位 dp。验收逐项核圆角数值和图标形状，只量坐标宽高不算通过。

## 组件尺寸

primaryButtonHeight 56、secondaryButtonHeight 48、capsuleHeight 36（可点区补足 44）、segmentedHeight 40、iconGrid 24、iconSmall 16（Issue #425 第三步片 0 图标小档，14dp 图标收敛目标）、iconMicro 10、iconMedium 18、iconLarge 20、touchLarge 48（Issue #485 图标与触摸档位）、iconStrokeWidth 1.8 圆头，单位 dp。今日组件几何 WenwenTokens.Today（Issue #485）：heroHeight 280、heroCardHeight 268、yesterdayCardHeight 88、stripThumbHeight 60、markerTopOffset 52、checkBadgeSize 15、badgeIconSize 13、placeholderIconSize 28、flyOutDistance 420。抽屉组件几何 WenwenTokens.Drawer：rowMinHeight 64、iconHolderSize 36。底栏描边 ringBorderWidth 2、粉点偏移 dotOffset 1。透明度语义档 WenwenTokens.Alpha（Issue #485）：disabled 0.45、iconTintBackground 0.45（同值分名）、stackBackLayer 0.55、badgeBackground 0.88、overlayBackground 0.94；设置/共享档（Issue #490）：disabledContainer 0.4（主按钮禁用底色，与整行禁用 0.45 分名）、demoBadgeBackground 0.35（演示角标浅染）。设置组件几何 WenwenTokens.Settings（Issue #490）：pageMargin 12、headerContentGap 27、groupGap 22、groupTitleHeight 17、scaffoldBottomPadding 32、scaffoldBottomPaddingWithButton 140、primaryButtonBottomMargin 48、primaryButtonHeight 52（圆角 capsule）、cardRowMinHeight 64、dotSize 7、switchWidth 44、switchHeight 24、switchThumbSize 20、smallButtonMinHeight 32、smallButtonRadius 16、timeValueWidth 48、progressHeight 4（圆角 capsule），单位 dp；演示图示内部明暗 alpha 属图示绘制不进令牌层，例外逐处登记在 PR。衣橱/收藏档（Issue #486 第三波 E2 第一片）：Size.missingPhotoIconSize 40（衣橱网格与长按预览缺图图标共用）；Alpha.removeButtonBackground 0.35（收藏卡移除按钮粉底，与 demoBadgeBackground 同值分名，演示角标仍取 demoBadgeBackground）；Wardrobe 组件几何 pageMargin 13（搜索/网格/抽屉内容边距，Header 16 登记差异）、gridColumnGap 11、searchGridGap 14（随收起进度乘系数）、filterBadgeOffsetX 8.5/filterBadgeOffsetY -6.5（筛选图标 27 改 24 后角标绝对位置不变，Issue #626）/filterBadgeMinHeight 16、chipHeight 30、detailTopOffset -1、pendingChevronSize 15；WardrobePreview 组件几何 photoHeight 340、actionIconSize 22、tagMinHeight 32；MyOutfits 组件几何 stateVerticalPadding 32、coverWidth 104、coverHeight 168、itemThumbWidth 42、itemThumbHeight 52、itemThumbRadius 8、placeholderIconSize 28（与 Today.placeholderIconSize 同值分名），单位 dp。单品详情档（Issue #486 第三波 E2 第二片）：Alpha.likeButtonBackground 0.95（喜欢圆钮底，不套 overlayBackground 0.94）、Alpha.pagerDotInactive 0.55（页码非当前点，与 stackBackLayer 同值分名）；ItemDetail 组件几何 heroHeight 282、likeButtonSize 36、comboCardHeight 110、switchWidth 44（开关自身宽，不套 minTouchTarget）、switchHeight 26、switchThumbSize 20、undoBarBottomOffset 100（与状态条同值分名）、menuTopOffset 52、fieldLabelWidth 82、fieldTableShape 圆角 18、fieldValueVerticalPadding 9（离群值零差异承接不改值）、comboPlaceholderIconSize 28、moreIconSize 22、messageCardVerticalPadding 28、thumbOuterSize 64、thumbInnerSize 56、thumbBorderWidth 2、pagerDotActiveSize 8、pagerDotInactiveSize 6，单位 dp。搭配/洗牌档（Issue #487 第三波 E3 第一片）：Alpha.dashedBorder 0.55（空位虚线）、cardShadow 0.28/itemShadow 0.22（洗牌主卡/单品卡阴影）、cardBorder 0.7、heroBadgeBackground 0.92 与 shuffleLikeButtonBackground 0.92（同值分名，codex 方案裁决）、garmentShadow 0.08、garmentIllustration 0.88（不套 badgeBackground）；Match 组件几何 headerIconSize 24（不套 iconGrid 绘制网格）、previewHeight 96、flatLayCornerRadius 10/flatLayShape 圆角 10、slotRowHeight 64、slotRowCompactHeight 58、slotThumbSize 52、slotThumbCompactSize 44（不套 minTouchTarget）、lockBadgeSize 34（点按解锁，热区 48，Issue #550）、lockBorderWidth 1.5、lockIconSize 22、saveIconSize 17、pickerThumbHeight 64（与行高同值分名）、pickerCheckSize 16、pickerCheckIconSize 11、unseenDotSize 8、dashOnLength 6、dashOffLength 4；Shuffle 组件几何 pageMargin 16（与通用 20 登记差异）、backCardOffset 10、cardShadowElevation 10、heroBadgeIconSize 12、likeButtonOffsetX 4/likeButtonOffsetY -2、likeCircleSize 28、itemTextGap 1（非发丝线）、itemThumbHeight 70、itemShadowElevation 3、lockBadgeSize 16、lockBadgeIconSize 11、actionIconSize 22、finishedIconHolderSize 64、finishedIconSize 28；玻璃浮岛档（Issue #536）：Shuffle.selectedBorderWidth 2、longPressCancelDistance 8、pressRingSize 36、pressRingStroke 3、islandButtonSize 52、islandTryOnWidth 170、islandTryOnHeight 64、islandPaddingH 12、islandPaddingV 8、islandGap 12、islandCornerRadius 40、islandShadowElevation 6、（notice 预留槽令牌已删，见顶部浮层档），单位 dp；Alpha.shuffleIslandBackground 0.92；Motion.shuffleLongPressMs 520、shuffleRingDelayMs 200、shuffleHeartJumpMs 220、shufflePressScaleCircle 0.96、shufflePressScaleCapsule 0.98、shuffleHeartJumpPeak 1.25、springShufflePress 阻尼 0.7 刚度 400；删 actionRowHorizontalPadding、actionLabelGap、actionButtonSize、tryOnPillHeight、Selector.lockDrawerScreenSize、Motion.drawerDismissMs/easingDrawerDismiss/springDrawerRebound（锁定抽屉退役）；ItemStrip 组件几何 cardWidth 60、imageHeight 72，单位 dp。searchFieldHeight/smallSurface 33/12，设计图实测，PR #18 已改齐。选择器/风格档（Issue #487 第三波 E3 第二片）：Alpha.styleTagChipAlpha 0.45（风格标签字色透明度，与 disabled 同值分名）；Selector 组件几何与 Style 组件几何按现值同值承接（抽屉/选择器/风格页尺寸、间距、圆角），Typography 语义档 changeLikeText/outfitNameText 已于 #577 1a 删除（无调用，固定半粗走 captionStrong）、lockRowText 13/15 半粗、lockRowSubText 13/16（原 lockRowText10p5，#524 改名）、sectionTitleText 15/19 衬线中粗、styleTagChipText 15/18、summaryCardText 13/18，单位 dp/sp。录入/待确认档（Issue #488 第三波 E4a 第一片）：Import 与 PendingConfirm 组件几何按现值同值承接，Typography 新增字号档同值承接裸 copy，单位 dp/sp，数值不变。连拍/编辑档（Issue #488 第三波 E4a 第二片）：Capture 与 EditItem 组件几何按现值同值承接，单位 dp/sp，数值不变。确认/标签档（Issue #488 第三波 E4a 第三片）：Finalize、TagParams、MuseImport 组件几何按现值同值承接，单位 dp/sp，数值不变。试穿档（Issue #489 第三波 E4b）：TryOn 组件几何按现值同值承接，单位 dp/sp，数值不变。试穿蒙版档（Issue #654）：TryOn.maskIconSize 56、maskSparkleSize 28、maskBlurRadius 24、swapButtonHeight 48，单位 dp；试穿四槽档（Issue #684）：TryOn.itemStripHeight 160（吸收删状态行 52dp）、itemMaskHeight 138、slotRemoveSize 22、slotCornerRadius 16，删 itemStripCellWidth，单位 dp；TryOnMask 页面专属粉紫渐变色板（亮 #C4A6F2/#F2A9D8/#FBD3E8、暗 #6E5AA8/#9A5FA8/#C47AA6，取自用户确认效果图采样），displayAlpha 0.9、itemAlphaScale 0.45、onMask 白。E6 收口档（Issue #491）：Wardrobe.filterDrawerMaxHeight 520、Update.notesMaxHeight 320，例外登记见 docs/TOKEN-AUDIT.md。tabIconSize 24 与 tabCapsule 64x36 是旧形态兼容值，现版底栏不用。搭配部位带与扇形档（Issue #642 对齐旧版主体）：Match.containerCardHeightOuter 148、containerCardHeightTopBottom 156、containerCardHeightShoes 100、containerCardGap 4、containerTitleRowHeight 20、centerWashWidth 190、containerPageSpacing 8、headerContentGap 4、aiStripHeight 24、aiStripGap 6、cardButtonGap 8、actionButtonHeight 40、actionButtonHitHeight 48、actionButtonBottomGap 4、heartButtonBorderWidth 1.5、fanRadius 92、fanButtonSize 48、fanDeadZone 18（参数化）、fanIconSize 24、fanIndicatorSize 54、fanDialPadding 8、fanLabelGap 8、fanLabelPaddingH 14、fanLabelPaddingV 8、fanSpotlightReach 220、fanPressRingSize 40、fanPressRingStroke 3、fanPressAreaInflate 6、fanEdgeMargin 8、fanMinArcPerItem 56、fanMaxRadius 260，单位 dp；fanLabelMaxTilt 1.0、fanMaxTilt 2.0、fanCollapsedRadiusFactor 0.55、fanRevealScaleStart 0.4、fanIconHighlightScale 1.06、fanDarkScrimBoost 1.25；手势正交档（Issue #599）：Match.gestureDirectionLock 12、gestureShuffleTrigger 72、gestureFlingMinOffset 24，单位 dp；gestureVerticalRatio 1.3、gestureFlingVelocityDpPerSec 800、gesturePreviewDamping 0.5、gestureDoubleTapWindowMs 220；Alpha.fanPeekCard 0.8、fanSpotlightInner 0.5、fanSpotlightMid 0.36、fanSpotlightOuter 0.1、fanDialShadow 0.18、fanIndicatorShadow 0.35；Motion.fanLongPressMs 420、fanEnterMs 220、fanExitMs 180、fanLeadResponseSec 0.13、fanTrailResponseSec 0.30、fanLabelResponseSec 0.22、fanIndicatorFadeSec 0.10、fanLabelFadeSec 0.09、easingEaseOutCubic。搜索胶囊档（Issue #255 消费，#534 预登记）：Wardrobe.searchCapsuleHeight 40、searchCapsuleRadius 20、searchIconExpandedSize 20、searchIconCollapsedSize 24、searchIconLeftPaddingExpanded 16、searchIconLeftPaddingCollapsed 10、searchHeaderHeight 48，单位 dp；Alpha.searchCapsuleBackground 1（surface 底不透明，飞行尾段与 outlineStrong 1dp 描边共用 alpha 同步淡出，Issue #626）；Motion.searchSpringStiffness 500。试穿单线档（Issue #525）：TryOn.itemStripHeight 82、itemStripCellWidth 60，单位 dp；删 tryOnSegmentedHeight、segmentedItemHeight 与 Alpha.tryOnSegmentedAlpha（分段控件已删）。今日只洗牌档（Issue #521）：Shuffle.heroAspect 0.675（二级洗牌页，数值不变令牌化）、heroAspectRoot 0.85（今日根页带底栏收窄），单位 dp；tryOnPillHeight 36 已随浮岛删除（Issue #536）。类别二级页 A2 档（Issue #651）：Wardrobe.categoryRowHeight 44；WardrobeCategory 组件几何 pageMargin 16、heroHeight 424（800 屏高占比 53%）、heroMinHeight 240、thumbSize 60（常搭组合小图）、thumbColumns 3、thumbHeight 84、thumbGap 8、thumbBorderWidth 2、nameRowHeight 44、introPadding 20、menuTopOffset 52，单位 dp（Issue #683 小图改三列网格）。

底栏双材质定版（Issue #605/#613）：默认实心贴底栏、毛玻璃悬浮胶囊可选，设置页切换持久化。两式共用椭圆凸起轮廓（鼓包宽 60、高出栏顶 6，Issue #625 对齐预期效果图），加号圆 34 基本嵌栏内（圆心栏顶下 20、圆顶低于栏顶 3）、热区 48、图标盒 26、待确认粉点 10；栏高 64、底栏图标本体 22、内容底部留白 92（毛玻璃占用 82 留净空 10，不随鼓包变浅而减），单位 dp。毛玻璃左右内缩 16、底距 12、四角圆角 28；实心全宽贴底、顶角圆角 20、底边方角、背景延伸导航栏区。四 Tab 五槽位均分栏宽。选中态滑动胶囊 56x52 圆角 26 罩图标+文字（顶距栏顶 6，上下留白不撑满栏高）、滑动 160ms 跨加号淡出、按下缩放 0.95、选中放大 1.04、无 ripple、切换轻震动，选中 accentStrong、未选中 textSecondary 口径；只留药丸，蜜桃粉短线已移除（D5）。阴影用手工均匀阴影层，不用 Modifier.shadow（阴影透过半透明玻璃会留亮白横带，test.12 实测）；下移 3、模糊 6，亮色黑 5%、暗色黑 6%（Issue #145 灰影过重下移 6 模糊 10 黑 16% 改亮 8% 暗 6%，#551 亮色再调淡 5%、暗色评估保留 6%）。只有 01 今日、02 衣橱、03 搭配、09 设置四个根页带底栏，二级页无底栏。

图标：共享集四十七个 SVG 加天气图标 2 份生成位图（Issue #401 第三组，assets/icons/README.md 为清单），绘制网格 24，线宽 1.8，圆角线端。chevron-left、实心爱心、lock-open 已于 2026-12-17 D3 补齐，天气图标 2026-12-21 生成位图入仓，不许近似顶替。功能图标显示尺寸按契约逐项登记，可点区域不小于 44。缺图标先反馈缺失清单生成，不许随便找图标、文字符号、系统图标顶替。图标形状与设计图不一致判不通过，衣橱筛选图标以 assets/icons/filter-funnel.svg 描边漏斗为准（24dp、tint textPrimary、与收起态搜索图标同尺寸同色同线宽，Issue #626），filter.svg 两条滑杆保留共享集不再作筛选入口。

## 动效

时长五档 200/240/280/320/480 毫秒是全局首选档位，不是全部动效的合法数值全集（Issue #385 裁决）。新增普通动效优先使用五档；经语义审计确认的组件特定时长可以保留既有数值，但必须具备明确用途、命名常量、审计记录与 SPEC 裁决，不同语义不得仅因数值相同而共用同一常量。已登记的组件特定时长：底栏药丸滑动 160 毫秒（空间转场，Motion.bottomBarPillMs）、底栏按压反馈 160 毫秒（快速反馈，Motion.bottomBarPressMs，与药丸分开命名）、今日收藏书签脉冲两段各 80 毫秒（快速反馈，Motion.bookmarkPulseLegMs）、今日与洗牌卡片手势结算 180 毫秒（物理手势，Motion.cardSettleMs，今日默认曲线、洗牌标准缓出分别保留）、衣橱搜索胶囊临界阻尼弹簧刚度 500（Issue #255，Motion.searchSpringStiffness，位置驱动跟手加松手吸附）、洗牌长按锁定 520 毫秒、起环 200 毫秒、爱心跳 220 毫秒（Issue #536，Motion.shuffleLongPressMs/shuffleRingDelayMs/shuffleHeartJumpMs）。衣橱底栏滑出滑入与回顶图标淡入缩放各 220 毫秒 easeOutCubic（Issue #627，Motion.wardrobeBottomBarAutoHideMs/wardrobeBottomBarIconMorphMs 分名）；衣橱底栏自动隐藏阈值 50dp 累计拖拽严格超过触发，只作用衣橱页。底栏滑动选择松手落定临界阻尼弹簧刚度 1000（Issue #630，Motion.bottomBarPillSettleStiffness），拖中胶囊放大上限 1.05（BottomBar.dragPillScale），减少动效直切保留跟手。全部动画 spec 只经 WenwenMotion 语义函数取用，页面散写时长与曲线已清零，门禁扫描防回潮。五档映射 MotionScheme standard 档位，页面只走令牌层映射函数 WenwenMotion，不散用主题动效方案；主题显式注入 standard，expressive 只给锁定、喜欢、确认轻弹预设且默认不用。200/480 当前生产引用为 0，保留为公共预设，进度档仅真实进度调用时映射；页面淡入 280 毫秒单一入口是 durationStandard，经 WenwenMotion.pageEnterSpec 取用，今日提示淡入 240 毫秒经 noticeFadeSpec 取用，数值曲线不变。普通转场曲线用标准缓出 cubic-bezier(0.2,0,0,1)，组件特定曲线逐项登记在令牌层；原 8 个未引用令牌已按 Issue #389 裁决处置，启动循环、星光循环、正弦曲线三个运行时令牌已删，启动动图由资源自身控制，星光将来真做再单独登记，cardStagger 保留为语义延迟，springFeedback 保留为 expressive 预设。映射保留令牌数值作 fallback，回退只切令牌层映射，不改页面行为。非动画等待与框架默认动效登记保留，不属散写动画时长。框架默认动效（抽屉、对话框、菜单、进度指示、Pager）单独登记在 docs/issue-385-audit.md，不强行替换为固定时长。Issue #348 起 expressive 轻弹接生产：锁定与喜欢图标峰值 1.15（Motion.expressivePeakIcon）、确认整钮峰值 1.03（Motion.expressivePeakButton），单段弹簧回弹只动缩放；cardStagger 40 毫秒接搭配五行入场错开淡入（单张 280 毫秒，只动透明度，首次出现才播）。减少动效时取消位移旋转与轻弹缩放（恒 1），入场直接全显，只留 200 毫秒内淡入淡出，循环停静态帧；洗牌与今日拖动减少动效均不画跟手位移。动效只用在有信息价值的魔法时刻，不用描线动效。

顶部浮层档（Issue #547）：TopNotice.anchorTop 76（状态栏下起算标题行 64 加 12）、sideMargin 16、paddingH 16、paddingV 8、shadowElevation 6、zIndex 40；Motion.topNoticeMs 2400、topNoticeErrorMs 4000、topNoticeActionMs 5000、topNoticePulseMs 120、topNoticePulseScale 1.04，单位 dp/ms。
