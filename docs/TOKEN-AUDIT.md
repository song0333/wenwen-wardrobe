# 硬编码令牌审计与例外登记（第三波 E6，Issue #491）

扫描入口：`python3 scripts/token-audit.py`（自测 `scripts/test-token-audit.py`）。
口径：`ui/theme` 外全部 Kotlin 文件的 dp/sp/alpha 裸值。第三波 E1–E5
收敛后复跑（2026-12-23，基线 ff0d7d9）：违规 0，例外如下逐项登记。
2026-12-25 基线 af7aba05 复跑（Issue #576）：违规 0，例外计数更新为发丝 48、
零值 9、图示 alpha 8、alpha 公式 4；例外编号 EXC-01 至 EXC-07 与扫描格式
见 docs/AGENT-RULES.md。
2026-12-25 #577 1b 接线：token-audit.py 新增 SCAN-COPY-01 括号配平跨行扫描，
固定 fontWeight copy 与 fontSize/fontFamily copy 判违规（须走复合档），
状态条件字重 9 处计 copy_conditional 白名单；Typography letterSpacing 判违规。
2026-12-26 #578 片1 接线 SCAN-COLOR-01（用户改判语义层 1.0 前四片串行）：
ui/theme 外裸 Color(...) 构造、Compose 具名原始颜色（Color.Black/Red 等）、
MaterialTheme.colorScheme 直引判违规，先抹注释与字符串防误报；允许
Color.Unspecified 无色哨兵 2 处、android.graphics.Color 全大写平台常量
（系统栏 TRANSPARENT）2 处，分别计 color_unspecified 与
android_color_const；colorScheme.error 7 处当时暂计例外，
danger 片迁移后已启用全禁（见下）。FanMenu 聚光压暗与弧盘阴影
原 Color.Black.copy(alpha 动态) 2 处等值迁移新语义基色 overlayBase
（亮暗纯黑、alpha 仍由调用点给，零视觉差异），不借 drawerScrim 名、
不设永久豁免。自测 scripts/test-token-audit.py 覆盖禁项命中与允许项不误杀。
2026-12-26 #578 片2 描边语义：新增 outlineSubtle（等值 bottomBarBorder
亮 #111111 10% 暗 #F3EDE4 20%）与 outlineStrong（等值 iconBackground
亮 #F0F0F0 暗 #2A241E）两档，45 处描边借名调用等值迁移
（iconBackground 35、bottomBarBorder 10），HorizontalDivider 与 1dp
分隔线迁 outlineSubtle，开关关态轨迁 switchTrackOff（等值承接）；
bottomBarBorder 只剩底栏自身 1 处组件专属，iconBackground 保留
图标底/弱填充/渐变/图示。token-audit 新增描边借名拦截
（括号配平枚举 .border/BorderStroke/Divider，底栏自身白名单），
自测覆盖借名命中与合法描边不误杀。
2026-12-26 #578 片3 danger 语义：新增 danger 等值承接迁移前
MaterialTheme.colorScheme.error 实际值（tona 探针实测当前 BOM
默认亮 #B3261E、暗 #F2B8B5），7 处删除类文字迁 colors.danger，
Theme 映射 error=danger；对页面底/卡面对比度亮 6.54/6.00、
暗 11.28/10.13，均不低于 4.5:1。审计 colorScheme 全禁
（含 error），color_scheme_error 例外计数退役。

## 例外（不收，数值原样保留）

- 1.dp 发丝线 48 处（EXC-01）：描边、分隔线、虚线宽。发丝线是描边语义本身，
  入令牌只会多一层别名，各组 PR 已逐处登记。
- 0.dp 9 处（EXC-02）：零间距/零偏移。
- TodayArtwork 图示绘制 alpha 8 处（EXC-03）（0.38/0.88/0.92/0.78/0.7/0.45）：
  演示图示内部明暗，属图示绘制不进令牌层（E5 已登记口径）。
- graphicsLayer alpha 公式 4 处（EXC-04）（如 `1f - collapseProgress`）：
  随手势进度计算，不是固定透明度档位。
- weight 比例、Preview 361x800（EXC-05）：布局比例与预览视口，不属裸值口径。

## 行为常量口径定版

- delay 业务时序 10 处裸值保留（EXC-06，af7aba05 实测）：撤销窗口 5000 四处、
  编辑保存 6000、确认停留 1000、导航转场等待 350、提示停留 2500、
  帧等待 16 两处（搭配/洗牌）。均为业务时序不是动效时长，动效时长走
  WenwenTokens.Motion；改时序属行为变更，不混进零差异收敛。
- aspectRatio 6 处保留（EXC-07，af7aba05 实测）：裁剪框、心动封面两处、
  洗牌卡、衣橱瀑布流两处，均取令牌或函数定高。图片比例是内容几何契约，
  逐页登记在此，不设通用比例档。
- heightIn 上限已全部令牌化：筛选抽屉 520（Wardrobe.filterDrawerMaxHeight）、
  升级详情 320（Update.notesMaxHeight）为 E6 本片收敛，其余 heightIn
  此前已引用令牌。

## 防回潮

新代码裸 dp/sp/alpha（例外口径外）由 token-audit.py 判失败；
离群改值（5/7/9/13dp 等同值入令牌者）不在本片改值，留改值清单
单独 PR 附设计依据与亮暗截图。
2026-12-26 #578 片4 收尾：删除零调用 tabSelectedCapsule，
bottomBarShadow 补 DESIGN-TOKENS.md 表行；4 处颜色等值判暗色
（FanMenu/MatchScreen 比 surface、ShuffleScreen/StyleScreen 比
整组）改 LocalWenwenDarkTheme，token-audit 新增等值判亮暗拦截；
固定亮暗直引余 20 处逐处分类登记（照片/相机/全屏/图示/固定
前景，见 SEMANTIC-TOKEN-GAPS.md 收尾表），tint 75 处裁决不新增
icon 语义。四片收口后借名清零：描边借名 0、colorScheme 直引 0、
原始颜色主题外 0、零调用颜色档 0。

2026-12-27 #614 片6 收尾：token-audit 新增旧名回潮拦截
（accentCamel/accentPink/iconBackground/bottomBarAdd/
accentSoftPressed 在 app/src 全部 Kotlin 含 ui/theme 与测试禁
出现，先抹注释与字符串）、accent 小字拦截（Text 参数 color
为 accent 判违规，既有 4 处文件加首参精确白名单各一次，
drawArc 描边与 background 填充不在内）、docs/DesignTokens.kt
镜像逐字一致机器校验。自测负例覆盖旧名逐个命中、注释字符串
不误报、accent 小字命中与白名单不扩大。历史条目中旧名记述
为当时口径保留，不重写。
