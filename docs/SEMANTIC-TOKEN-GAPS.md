# 语义层缺口清单与四片落码（Issue #578）

状态：用户 2026-12-26 改判语义层 1.0 前做完（替代 2026-12-25
「1.0 后落码」口径，语义层先于纯粉不变，母项 #575）。与 codex
协调会话整体排查后四片串行落码：审计接线→border→danger→收尾，
每片单独 PR、绑最终 head 终审，合入不发版。片1 审计接线已落
（SCAN-COLOR-01 接线、FanMenu 2 处 Color.Black 等值迁移新语义
基色 overlayBase）；片2 border 已落（outlineSubtle/outlineStrong
两档等值迁移 45 调用加分隔/开关轨 3 处，审计禁描边借旧名）；
片3 danger 已落（等值承接实测 M3 error、7 处迁移、审计全禁）；
片4 收尾已落（删零调用档、补文档行、等值判暗改 Local、
固定亮暗登记），四片全合入后关闭 #578。
整体排查重数（基线 80d006ef，括号配平调用点口径）修正行级漏计：
描边借名实际 45 调用（.border/BorderStroke 内 iconBackground 35
加 bottomBarBorder 10，另底栏自身 1 处名实相符；清单原行级 36
漏跨行、条件分支与 BorderStroke）；tint=colors.X 共 75 处
（清单 68 只计借文字/强调四类，另 onPrimaryButton 4、
onBottomBarAdd 2、onChipSelected 1 为组件前景色名实相符）；
colorScheme.* 主题外仅 error 7 处；Brush 渐变 4 处与
SolidColor 光标 8 调用全用语义令牌色，copy(alpha=令牌) 39 处
属语义色调 alpha，均不构成缺口。

核查基线：初版 origin/main 132a04b3（#590 合入后）行级计数；
2026-12-26 整体排查在 80d006ef 按括号配平调用点口径重数，
下文计数以重数值为准，旧行级值只在注明处保留作对照。
计数范围：`app/src/main/java/com/wenwen/wardrobe` 全部 Kotlin 文件，
主题目录 `ui/theme` 外为页面侧。行号会漂移，落码片开工时重数。

## 现状（无缺口部分）

- 颜色语义原 32 个字段（片1 overlayBase、片2 outline 两档加 switchTrackOff、片3 danger、片4 删 tabSelectedCapsule 后 36 个，零调用档 0）（`DesignTokens.kt` ColorTokens，亮暗各一份），
  无原始色阶层，属实：`Color(0x...)` 全仓 64 处全部在
  `ui/theme/DesignTokens.kt` 亮暗定义内，主题外 0 处。
- 文字语义已由 #577 收口：54 档字阶、固定字重 copy 迁移复合档、
  SCAN-COPY-01 已接线机器拦截（见 docs/AGENT-RULES.md、
  docs/TOKEN-AUDIT.md）。本清单不重开文字语义。
- token-audit 片1 接线后复跑违规 0（例外计数 hairline 48、zero 9、
  artwork_alpha 8、alpha_formula 4、copy_conditional 9、
  color_unspecified 2、android_color_const 2、colorScheme 全禁后例外退役）。

## 真缺口一：无错误色语义（7 处借 M3 error，片3 已落）

令牌层没有错误/危险色语义，页面直接借 MaterialTheme 角色：
`MaterialTheme.colorScheme.error` 主题外 7 处、3 个文件
（EditItemScreen 4 处、WardrobeLongPressPreview 2 处、
WardrobeScreen 1 处），均为删除类危险动作文字色。
`ui/theme/Theme.kt:54` 注释自认 error 等角色暂缓、令牌无错误色语义。
落码（danger 片已落）：新增 danger 语义等值承接迁移前实际
渲染值——tona 探针实测当前 BOM 默认 error 亮 #B3261E、
暗 #F2B8B5（非旧基线 #BA1A1A/#FFB4AB），零视觉差异；
对页面底/卡面对比度亮 6.54/6.00、暗 11.28/10.13 均过 4.5:1。
7 处迁 colors.danger，Theme 映射 error=danger，审计
colorScheme 全禁。无证据不扩：只加错误色一档，不顺带加
warning/success 等无调用点语义。

## 真缺口二：通用描边借名（45 调用，片2 已落）

没有通用描边语义，卡片/输入框描边借两个专用名：括号配平
调用点口径 `.border`/`BorderStroke` 内借 `iconBackground`
（图标底）35 处、借 `bottomBarBorder`（底栏细边框）10 处，
合计 45 调用（初版行级 36 漏跨行、条件分支与 BorderStroke）。
两值不同不能并一档：iconBackground 亮 #F0F0F0 暗 #2A241E
不透明，bottomBarBorder 亮 #111111 10% 暗 #F3EDE4 20%。
bottomBarBorder 主题外共 14 处引用，仅 1 处在底栏组件
（WenwenBottomBar），其余散在详情、导入、设置、试穿配置等页，
名实不符；非描边另 3 处（HorizontalDivider、1dp 分隔
background、开关关态轨 background）。iconBackground 主题外
共 56 处，同一令牌兼图标底、描边、弱填充三职。
落码方向（border 片，codex 裁决）：新增 outlineSubtle
（承接 bottomBarBorder 值）与 outlineStrong（承接
iconBackground 描边值）两档等值迁移，bottomBarBorder 保留
底栏组件专属，iconBackground 保留图标底/弱填充/渐变；
审计禁描边调用借两旧名（底栏自身精确白名单）；等值迁移
零视觉差异，截图基准不重录、CI 零阈值把关。

## 观察项（先清单，后裁决，不预设新增）

- 图标 tint 无 icon 语义：`tint = colors.X` 共 75 处，其中借
  textPrimary 19、textSecondary 17、accentCamel 25、accentPink 7
  合计 68 处，另 onPrimaryButton 4、onBottomBarAdd 2、
  onChipSelected 1 为组件前景色名实相符。codex 整体排查裁决：
  tint 只是语义色的消费方式，图标色与文字/强调同步是设计意图，
  不新增 icon 语义档，收尾片登记结论。
- `tabSelectedCapsule` 零调用遗留档已于片4 删除（字段、亮暗
  取值、DESIGN-TOKENS 表行；TokenTest 原无引用）。
- `bottomBarShadow` 已于片4 补 docs/DESIGN-TOKENS.md 表行
  （亮黑 5%、暗黑 6%，以 DesignTokens.kt 为准）。
- 固定亮暗直引：原 24 行，4 处等值判暗色已于片4 改
  `LocalWenwenDarkTheme`（FanMenu、MatchScreen、ShuffleScreen、
  StyleScreen），审计新增等值判亮暗拦截；余 20 处固定场景
  逐处登记见文末收尾表，不一刀切。
- `Color.Black.copy(alpha = 动态)` 2 处（FanMenu）已于片1
  等值迁移 overlayBase 语义基色并被 SCAN-COLOR-01 拦截回潮；
  `Color.Unspecified` 2 处（ShuffleScreen tint）为无色哨兵，
  审计列允许项计 color_unspecified。

## SCAN-COLOR-01（片1 已接线）

scripts/token-audit.py 已接线机器拦截（docs/AGENT-RULES.md
登记口径），先抹注释与字符串、全文扫描容忍跨行/空格：

- 禁：`ui/theme` 外 `Color(...)` 构造、`Color.Red` 等具名原始
  颜色（含 Foo.Color.RED 限定名、无 import 的全大写名冒充
  平台常量）、`Color.Black/White.copy(...)` 原始色加 alpha；
  页面直引 `MaterialTheme.colorScheme.*`（含 error，danger 片已全禁）；页面新建带 fontSize/fontFamily/固定
  fontWeight 的 TextStyle 与 `.copy(fontSize/fontFamily)`
  绕白名单（SCAN-COPY-01 已接线，本节只引用不重复）；
  未登记原始动效/字号/间距常量（SCAN-BARE-01 现行口径）。
- 允许：DesignTokens.kt 内原始定义；已登记语义令牌；
  `Color.Unspecified` 无色哨兵（计 color_unspecified 2）；
  android.graphics.Color 平台常量——全限定名，或文件 import
  该类时的全大写常量如系统栏 TRANSPARENT（计
  android_color_const 2）；动态字体缩放辅助；状态条件字重
  白名单 B 类；既有例外 EXC-01 至 EXC-07（1dp 发丝、0dp、
  artwork alpha、graphicsLayer 公式等，见 AGENT-RULES.md）。
- 自测 scripts/test-token-audit.py 覆盖禁项命中与允许项
  不误杀（含限定名、无 import 全大写、跨行 colorScheme）；
  基线违规 0，存量 Color.Black 已迁移 overlayBase 后开闸。

## 四片计划（1.0 前串行，语义层先于纯粉，用户 2026-12-26 改判）

1. 审计接线片（已落）：SCAN-COLOR-01 落 token-audit.py 加自测，
   FanMenu 2 处 Color.Black 等值迁移 overlayBase（codex 裁决新增
   语义基色，不借 drawerScrim、不设永久豁免），基线违规 0 开闸；
   colorScheme 非 error 角色同步禁直引，error 于 danger 片全禁。
2. border 片（已落）：45 处描边借名等值迁移 outlineSubtle/outlineStrong
   两档（codex 裁决命名与边界），审计禁描边借旧名；
   tint 75 处不新增 icon 语义，结论收尾片登记。
3. danger 片（已落）：新增 danger 错误色语义等值承接现行 M3 error
   实际值（先实测证值加对比度核查，不新定色），7 处迁移，
   Theme 映射 error=danger，审计启用 colorScheme 全禁。
4. 收尾片（已落）：tabSelectedCapsule 删除、bottomBarShadow 补
   DESIGN-TOKENS.md 表行、暗色等值判定 4 处改
   LocalWenwenDarkTheme、固定亮暗直引逐处登记例外；
   四片全合入后关闭 #578。

每片验收：token-audit 自测、TokenTest、受影响页截图逐张清单、
SPEC-CHANGELOG 登记；改令牌数值单独 PR 附亮暗截图经用户确认
（AGENTS.md 令牌规则）。纯粉刷新排在本四片之后，不混基准变更。

## 收尾核查（片4，基线片3合入后重数）

借名清零：描边借 iconBackground/bottomBarBorder 0（底栏自身
1 处组件专属保留）；colorScheme.* 主题外 0；裸 Color(0x) 与
具名原始颜色主题外 0（全仓 Color(0x) 72 处全在 DesignTokens
亮暗定义，36 字段乘 2）；零调用颜色档 0；等值判暗色 0。
新语义调用：overlayBase 2、outlineStrong 35、outlineSubtle 12、
switchTrackOff 1、danger 7。iconBackground 主题外余 21 处为
图标底/弱填充/渐变/图示名实相符。tint 75 处裁决不新增 icon
语义：tint 是语义色消费方式，图标与文字/强调同步为设计意图。

固定亮暗直引 20 处登记例外（固定场景，不随主题切换）：

| 类别 | 处数 | 位置与理由 |
|---|---|---|
| 相机预览固定暗底 | 4 | CaptureFlowScreen 最近一张预览底与空态文字，照片预览恒暗 |
| 全屏结果固定暗 | 2 | TryOnResultFullscreen 整页 colors 取 darkColors |
| 图示绘制固定亮色板 | 6 | TodayArtwork 3、ShuffleScreen 衣物投影 2、StyleScreen 色块映射 1，衣服/图示不随暗色变暗 |
| 粉底固定深色前景 | 3 | MatchScreen 锁角标 2、FanMenu 高亮图标 lerp 终点 1，accentPink 底上恒深色 |
| 图片上固定白前景 | 3 | TryOnScreen 展开图标、人物照标签、演示徽标底，压在照片/徽标上恒白 |
| 主按钮固定白字 | 2 | TryOnStatusZone 主按钮标签与副标题，按钮底恒定 |

## 606 六片闭环登记（片6 #614，2026-12-27）

#606 修正色板六片全落：片1 语义字段（#609/#615）、片2 M3/danger
（#610/#616）、片3 亮换色（#611/#617）、片4 暗换色吸收 #600
（#612/#618）、搭配 #597-599、片5 底栏双材质（#613/#622）、
片6 收尾（#614 本 PR）。片6 删除旧名字段 accentCamel（main
消费者 0，测试图示迁 IllustrationColors.camel 等值）、accentPink
（main 40 处等值迁 accent）、iconBackground（main 15 处等值迁
surfaceMuted）与零消费者 bottomBarAdd，颜色字段 58 档减为 54 档；
primaryButton/onPrimaryButton、chip/stateSelected 对、
bottomBarSolid 系为组件语义保留，单源等值指向语义字段。
token-audit 新增旧名回潮全禁（含 theme 与测试）、accent 小字
拦截（既有 4 处精确白名单）、镜像逐字校验；TokenTest 旧字段
不存在反射断言加对比度逐对断言（surfaceMuted/accentSoft/
selectedWash/aiStrip/surfaceRaised 上主字达标，次级字对浅底
数值登记不达标，底栏栏体与 danger 容器逐对）。未验证清单转
#467 真机：danger 暗 #F2B8B5、开关、天气胶囊冻结值、渐变
方向与按下态、毛玻璃 alpha、accent 小字 4 处观感。本 PR
Closes #614 并 Closes #606 母项，合入不发版。
