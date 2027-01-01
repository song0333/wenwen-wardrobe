package com.wenwen.wardrobe.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 文文衣橱设计令牌，初版定版 2026-12-17。
 *
 * 全 App 的色值、字号、间距、圆角、动效时长和曲线只许定义在这里。
 * 界面代码只引用令牌，不许写死数值，不许自创档位。
 *
 * 修改本文件任何数值算大改版，流程固定：
 * 1. 先在 SPEC-CHANGELOG.md 新增一条记录，写清改了什么、为什么改、影响哪些页面、谁确认。
 * 2. 经用户确认后提 PR：页面专属令牌随页面 PR，全 App 令牌单独提 PR。
 * 3. PR 附涉及页面改前改后同屏截图，亮暗双份，361dp 宽。
 * 没有登记记录的令牌改动，评审直接退回。
 *
 * 数值来源：详细设计方案全局规范和动效规范，UI-SPECS.md 曲线数值定版。
 */
object WenwenTokens {

    // ---------- 颜色 ----------

    data class ColorTokens(
        val pageBackground: Color,      // 页面底
        val surface: Color,             // 卡片表面
        val outlineSubtle: Color,       // 通用发丝描边/分隔，低对比（Issue #578）
        val outlineStrong: Color,       // 通用卡片/输入/胶囊描边，不透明（Issue #578）
        val switchTrackOff: Color,      // 自定义开关关态轨（Issue #578）
        val textPrimary: Color,         // 主文字
        val textSecondary: Color,       // 次级文字
        val primaryButton: Color,       // 主按钮平涂兜底，等值 accent（渐变走 primaryBrush）
        val onPrimaryButton: Color,     // 主按钮文字
        val danger: Color,              // 删除/错误危险动作文字色（Issue #578）
        val dangerContainer: Color,     // 危险提示容器底，M3 errorContainer 等值承接（Issue #610 片2）
        val onDangerContainer: Color,   // 危险提示容器上文字，M3 onErrorContainer 等值承接（Issue #610 片2）
        val productCardBackground: Color, // 产品卡容器底，暗色暖黑（Issue #369）
        val photoBackdrop: Color,       // 商品小图衬底，宽高不超过 72dp 才可用（Issue #369）
        val bottomBarGlass: Color,      // 毛玻璃悬浮底栏底，半透明
        val bottomBarBorder: Color,     // 毛玻璃悬浮底栏细边框
        val bottomBarUnselected: Color, // 底栏未选中图标文字，暗色不黑不虚
        val bottomBarPill: Color,       // 底栏滑动药丸，亮 accent 12% 暗蜜桃半透明（片5 定版）
        val bottomBarPillPressed: Color, // 底栏药丸按下态，透明度加深一档
        val onBottomBarAdd: Color,      // 加号本体，亮白暗奶油
        val bottomBarAddBorder: Color,  // 加号描边，亮白暗奶油，隔开毛玻璃
        val drawerScrim: Color,  // 抽屉遮罩，黑 32%（Issue #291）
        val overlayBase: Color,  // 浮层压暗/阴影基色，纯黑，alpha 由调用点动态给（Issue #578）
        val bottomBarShadow: Color,     // 底栏手工阴影色，亮暗分开取值（Issue #145）
        val bottomBarSolid: Color,      // 实心贴底栏栏体（Issue #613，#606 修正值）
        val bottomBarSolidBorder: Color, // 实心栏顶边发丝线，等值 outlineSubtle（未验证）
        val bottomBarSolidPill: Color,  // 实心选中胶囊，等值 accentSoft
        val bottomBarSolidPillPressed: Color, // 实心胶囊按下，accentSoft 向 accent 推导（未验证）
        val bottomBarSolidSelected: Color, // 实心选中图标标签，等值 accentStrong
        val bottomBarSolidUnselected: Color, // 实心未选中，等值 textSecondary
        val chipSelected: Color,        // 分类胶囊选中底，等值 accentSoft（亮片3/暗片4）
        val onChipSelected: Color,      // 分类胶囊选中文字，等值 accentStrong（亮片3/暗片4）
        val stateSelected: Color,       // 单品状态胶囊选中底，等值 accentSoft（亮片3/暗片4）
        val onStateSelected: Color,     // 单品状态胶囊选中文字，等值 accentStrong（亮片3/暗片4）
        val settingsCardSurface: Color, // 设置页卡面，亮白卡暗暖棕
        val settingsSegmentTrack: Color,// 设置页分段轨，亮米底暗暖棕
        val settingsSwitchThumb: Color, // 设置页开关钮，亮白暗奶油
        val imageBadgeBackground: Color, // 图片上页码/提示胶囊底，亮暗同值
        val onImageBadge: Color,        // 图片上页码/提示胶囊文字，亮暗同值
        val weatherCapsuleBackground: Color, // 今日天气胶囊底，亮暗同浅粉（Issue #401 第三组定版）
        // 语义字段（Issue #609 片1 新增；亮值片3 #611、暗值片4 #612 换修正色板）
        val accent: Color,              // 大面积填充/实心图形/开关轨
        val accentStrong: Color,        // 强调小字/小图标/光标/选中字
        val accentSoft: Color,          // 浅底/选中胶囊托底
        val onAccent: Color,            // accent/渐变填充上前景（亮白字/暗奶油字参考图口径）
        val surfaceRaised: Color,       // 弹层容器
        val surfaceMuted: Color,        // 图标托底/弱填充
        val selectedWash: Color,        // 选中洗底
        val aiStrip: Color,             // AI 理由条
        val selectedBorder: Color,      // 选中/封面描边
        val shadowAccent: Color,        // spot/ambient 阴影基色，等值 accent
        val primaryGradientStart: Color, // 主按钮渐变起（片3 亮/片4 暗启用渲染）
        val primaryGradientEnd: Color,   // 主按钮渐变止（片3 亮/片4 暗启用渲染）
        val addGradientStart: Color,     // 加号渐变起（片3 亮/片4 暗启用渲染）
        val addGradientEnd: Color,       // 加号渐变止（片3 亮/片4 暗启用渲染）
    ) {
        // 渐变渲染（Issue #611 片3 亮、#612 片4 暗）：组件内由起止色
        // 字段建 Brush，横向与参考图横剖方向一致；起止等值时走
        // SolidColor 实心路径。alpha 供禁用态整体降透明。
        fun primaryBrush(alpha: Float = 1f): Brush =
            if (primaryGradientStart == primaryGradientEnd) {
                // 起止等值走实心路径，与平涂逐像素一致。
                SolidColor(primaryGradientStart.copy(alpha = alpha))
            } else {
                Brush.horizontalGradient(
                    listOf(
                        primaryGradientStart.copy(alpha = alpha),
                        primaryGradientEnd.copy(alpha = alpha),
                    ),
                )
            }

        fun addBrush(alpha: Float = 1f): Brush =
            if (addGradientStart == addGradientEnd) {
                SolidColor(addGradientStart.copy(alpha = alpha))
            } else {
                Brush.horizontalGradient(
                    listOf(
                        addGradientStart.copy(alpha = alpha),
                        addGradientEnd.copy(alpha = alpha),
                    ),
                )
            }
    }

    // 亮色单源别名（Issue #611 片3、#614 片6 收口）：组件字段与
    // 语义字段共用同一色值定义，不复制字面量。
    private val lightAccent = Color(0xFFFF8493)
    private val lightAccentStrong = Color(0xFFD34E67)
    private val lightAccentSoft = Color(0xFFFFE4E6)
    private val lightSurfaceMuted = Color(0xFFF7F2F0)

    val lightColors = ColorTokens(
        pageBackground = Color(0xFFFEF4F5),
        surface = Color(0xFFFFFFFF),
        outlineSubtle = Color(0xFFEFE3E1),
        outlineStrong = Color(0xFFE4D5D2),
        switchTrackOff = Color(0x1A111111),
        textPrimary = Color(0xFF1D1718),
        textSecondary = Color(0xFF7D7370),
        primaryButton = lightAccent,
        onPrimaryButton = Color(0xFFFFFFFF),
        danger = Color(0xFFC0392B),
        dangerContainer = Color(0xFFF9DEDC),
        onDangerContainer = Color(0xFF410E0B),
        productCardBackground = Color(0xFFFFFFFF),
        photoBackdrop = Color(0xFFFBF6F3),
        bottomBarGlass = Color(0xCCFFFFFF),
        bottomBarBorder = Color(0x1A111111),
        bottomBarUnselected = Color(0xFF7D7370),
        bottomBarPill = Color(0x1FFF8493),        // accent 12%（片5 定版，未校准）
        bottomBarPillPressed = Color(0x2EFF8493), // accent 18%（片5 定版，未校准）
        onBottomBarAdd = Color(0xFFFFFFFF),
        bottomBarAddBorder = Color(0xFFFFFFFF),
        drawerScrim = Color(0x52000000),
        overlayBase = Color(0xFF000000),
        bottomBarShadow = Color(0x0D000000),     // 黑 5%，8% 仍偏重再调淡（Issue #551）
        bottomBarSolid = Color(0xFFFFFFFF),      // #606 修正值亮栏体
        bottomBarSolidBorder = Color(0xFFEFE3E1), // 等值 outlineSubtle，未验证
        bottomBarSolidPill = lightAccentSoft,
        bottomBarSolidPillPressed = Color(0xFFFFD3D9), // accentSoft 向 accent 推导，未验证
        bottomBarSolidSelected = lightAccentStrong,
        bottomBarSolidUnselected = Color(0xFF7D7370), // 等值 textSecondary
        chipSelected = lightAccentSoft,
        onChipSelected = lightAccentStrong,
        stateSelected = lightAccentSoft,
        onStateSelected = lightAccentStrong,
        settingsCardSurface = Color(0xFFFFFFFF),
        settingsSegmentTrack = lightSurfaceMuted,
        settingsSwitchThumb = Color(0xFFFFFFFF),
        imageBadgeBackground = Color(0x52000000), // 黑 32%
        onImageBadge = Color(0xEBFFFFFF),         // 白 92%
        weatherCapsuleBackground = Color(0xFFFCE4E9), // 蜜桃粉 38% 叠白，亮暗同值
        accent = lightAccent,
        accentStrong = lightAccentStrong,
        accentSoft = lightAccentSoft,
        onAccent = Color(0xFFFFFFFF),
        surfaceRaised = Color(0xFFFFFFFF),
        surfaceMuted = lightSurfaceMuted,
        selectedWash = Color(0xFFFBECEB),
        aiStrip = Color(0xFFFFE7EA),
        selectedBorder = Color(0xFFF6A8B2),
        shadowAccent = lightAccent,
        primaryGradientStart = Color(0xFFFFA3AE),
        primaryGradientEnd = Color(0xFFFF7A8A),
        addGradientStart = Color(0xFFFFB6BF),
        addGradientEnd = Color(0xFFFF93A2),
    )

    // 图示固定色板（Issue #611 片3）：衣服图示/色块/粉底固定前景
    // 不随亮暗主题变，原借 lightColors 字段，亮换色后会连带改暗图，
    // 故冻结旧值独立成板，亮暗共用；不是界面语义令牌。
    object IllustrationColors {
        val ink = Color(0xFF111111)              // 原 light textPrimary
        val gray = Color(0xFF6E6E6E)             // 原 light textSecondary
        val pink = Color(0xFFF6B8C6)             // 图示固定粉
        val camel = Color(0xFFB98A5E)            // 图示固定驼
        val white = Color(0xFFFFFFFF)            // 原 light onPrimaryButton
        val backdrop = Color(0xFFF0F0F0)         // 图示固定托底
        val segment = Color(0xFFF3EEE6)          // 原 light settingsSegmentTrack
    }

    // 暗色单源别名（Issue #612 片4、#614 片6 收口）：组件字段与
    // 语义字段共用同一色值定义，不复制字面量。
    private val darkAccent = Color(0xFFCD7049)
    private val darkAccentStrong = Color(0xFFDE8F66)
    private val darkAccentSoft = Color(0xFF533423)
    private val darkOnAccent = Color(0xFFFFF4E1)
    private val darkSurface = Color(0xFF3B352F)
    private val darkSurfaceMuted = Color(0xFF4A423A)
    private val darkTextSecondary = Color(0xFFAEA196)

    val darkColors = ColorTokens(
        pageBackground = Color(0xFF28221D),
        surface = darkSurface,
        outlineSubtle = Color(0xFF4A423B),
        outlineStrong = Color(0xFF5D534A),
        switchTrackOff = Color(0x33F3EDE4),
        textPrimary = Color(0xFFF7EFE3),
        textSecondary = darkTextSecondary,
        primaryButton = darkAccent,
        onPrimaryButton = darkOnAccent,
        danger = Color(0xFFF2B8B5),
        dangerContainer = Color(0xFF8C1D18),
        onDangerContainer = Color(0xFFF9DEDC),
        productCardBackground = darkSurface,
        photoBackdrop = Color(0xFF453D36),
        bottomBarGlass = Color(0xCC3A3129),
        bottomBarBorder = Color(0x33F3EDE4),
        bottomBarUnselected = darkTextSecondary,
        bottomBarPill = Color(0x33CD7049),        // accent 20% 推导（片5 定版，未校准）
        bottomBarPillPressed = Color(0x42CD7049), // accent 26% 推导（片5 定版，未校准）
        onBottomBarAdd = darkOnAccent,
        bottomBarAddBorder = darkOnAccent,
        drawerScrim = Color(0x52000000),
        overlayBase = Color(0xFF000000),
        bottomBarShadow = Color(0x0F000000),     // 黑 6%，暗色同步评估保留：暖棕底黑影本就弱，再淡失落地感（Issue #551）
        bottomBarSolid = Color(0xFF2A241E),      // #606 修正值暗栏体
        bottomBarSolidBorder = Color(0xFF4A423B), // 等值 outlineSubtle，未验证
        bottomBarSolidPill = darkAccentSoft,
        bottomBarSolidPillPressed = Color(0xFF63402B), // accentSoft 向 accent 推导，未验证
        bottomBarSolidSelected = darkAccentStrong,
        bottomBarSolidUnselected = darkTextSecondary,
        chipSelected = darkAccentSoft,
        onChipSelected = darkAccentStrong,
        stateSelected = darkAccentSoft,
        onStateSelected = darkAccentStrong,
        settingsCardSurface = darkSurface,
        settingsSegmentTrack = darkSurfaceMuted,
        settingsSwitchThumb = Color(0xFFF0E6D6),
        imageBadgeBackground = Color(0x52000000), // 黑 32%
        onImageBadge = Color(0xEBFFFFFF),         // 白 92%
        weatherCapsuleBackground = Color(0xFFFCE4E9), // 无参考元素冻结浅粉，协调性逐页登记（Issue #612）
        accent = darkAccent,
        accentStrong = darkAccentStrong,
        accentSoft = darkAccentSoft,
        onAccent = darkOnAccent,
        surfaceRaised = Color(0xFF453D36),
        surfaceMuted = darkSurfaceMuted,
        selectedWash = Color(0xFF4C4039),
        aiStrip = Color(0xFF453228),
        selectedBorder = Color(0xFFB57553),
        shadowAccent = darkAccent,
        primaryGradientStart = Color(0xFFCD7049),
        primaryGradientEnd = Color(0xFFC96A44),
        addGradientStart = Color(0xFFCD7049),
        addGradientEnd = Color(0xFFC66A45),
    )

    // ---------- 字号 ----------

    // 字号三档收敛（Issue #524，用户 2026-12-23 定版，替代逐页取值）：
    // 全仓只许 24/15/13 三档，标题 24、正文与按钮 15、说明与标签 13；
    // 次级/区块标题归 15 档，层级靠字重、衬线、颜色、行高与间距区分，
    // 不新增第四档。选档规则：旧值小于 14 归 13，14 至 19.5 归 15，
    // 大于 19.5 归 24（最近档，边界并列归中档）；行高按原比例缩放。
    // 空间不足改容器布局，不回退小字号。标题衬线中文，正文无衬线。
    // 跟随系统字体，不内置字体文件。token-audit 机器拦截第四档。
    object Typography {
        val titleLarge = TextStyle(     // 页面标题，例如今日搭配、我的衣橱
            fontSize = 24.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
        )
        val titleSmall = TextStyle(     // 卡片标题、单品名
            fontSize = 15.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
        )
        val body = TextStyle(           // 按钮文字、列表主信息
            fontSize = 15.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        // 字阶复合档（Issue #577 1a 定义）：基底档字号/字体/行高原样，
        // 只把页面重复 copy 的固定字重收进令牌，零视觉差异；
        // 不写 letterSpacing（中文不加非零字距、无设计证据不写 0.sp），
        // 无行高基底不强行补行高。1b 迁移 A/C 类固定字重 copy 到此。
        val bodyMedium = TextStyle(     // 正文 15sp 中粗，承接 body copy Medium
            fontSize = 15.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
        )
        val bodyStrong = TextStyle(     // 正文 15sp 半粗，承接 body/titleSmall copy SemiBold
            fontSize = 15.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )
        val caption = TextStyle(        // 颜色、说明文字
            fontSize = 13.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val captionStrong = TextStyle(  // 说明 13sp 半粗，承接 caption/labelLarge copy SemiBold
            fontSize = 13.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )
        val label = TextStyle(          // 角标、图片内标注、Tab 标签
            fontSize = 13.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        // 小字定版行高语义档（Issue #425 入档，#524 三档收敛改 13/17）。
        val labelLine = TextStyle(      // 小字标签定版行高，13sp/17sp
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        // 小字紧凑行高语义档（Issue #485 入档，#524 改 13/15）：
        // 今日单品短名，与 labelLine 分名，行高不同不共用。
        val labelCompact = TextStyle(   // 小字标签紧凑行高，13sp/15sp
            fontSize = 13.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        // 设置/共享组件字号语义档（Issue #490 第三波 E5，语义分名承接裸 copy）：行标题与说明、脚注、状态正文、小按钮与弹窗
        // 正文行高各按 23-29 契约现值定版，#524 三档改值。
        val rowTitle = TextStyle(       // 设置卡行标题，13sp/17sp 半粗
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )
        val rowDescription = TextStyle( // 设置卡行说明，13sp/17sp
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val settingsFootnote = TextStyle( // 设置页脚注，13sp/19sp
            fontSize = 13.sp,
            lineHeight = 19.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val bodyCompact = TextStyle(    // 状态提示与长文正文，13sp/18sp
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val labelLarge = TextStyle(     // 小按钮文字，13sp
            fontSize = 13.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val captionLine = TextStyle(    // 说明定版行高，13sp/20sp（升级弹窗正文）
            fontSize = 13.sp,
            lineHeight = 20.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        // 衣橱/收藏字号语义档（Issue #486 第三波 E2 第一片，语义分名承接裸 copy）：搜索占位与筛选胶囊、网格单品名、筛选
        // 计数角标、预览图片标注各按语义分名；选中胶囊字重条件
        // 保留 copy(fontWeight) 白名单（#577 B 类），不另设档。
        // outfitCardTitle 15sp 粗体无调用，#577 1a 删除。
        val captionCompact = TextStyle( // 搜索占位与筛选胶囊，13sp/17sp
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val itemName = TextStyle(       // 网格单品名，13sp/16sp 中粗
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
        )
        val badgeLabel = TextStyle(     // 筛选计数角标，13sp/16sp 半粗
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )
        val imageBadgeLine = TextStyle( // 预览页码与照片说明标注，13sp/17sp
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        // 单品详情字号语义档（Issue #486 第三波 E2 第二片，语义分名承接裸 copy）：正文与说明行高、常搭区标题、单品名、
        // 封面标与页码各按语义分名；固定半粗走 #577 复合档
        // bodyLineStrong/captionDenseStrong。页码与 imageBadgeLine 同值分名，语义
        // 是轮播页码不是图片标注胶囊。
        val bodyLine = TextStyle(       // 正文定版行高，15sp/20sp
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val bodyLineStrong = TextStyle( // 正文定版行高半粗，15sp/20sp，承接 bodyLine copy SemiBold
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )
        val bodyRelaxed = TextStyle(    // 状态卡正文，15sp/22sp
            fontSize = 15.sp,
            lineHeight = 22.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val captionDense = TextStyle(   // 说明紧凑行高，13sp/16sp
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val captionDenseStrong = TextStyle( // 说明紧凑行高半粗，13sp/16sp，承接 captionDense copy SemiBold
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )
        val captionRelaxed = TextStyle( // 说明宽松行高，13sp/18sp
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val sectionTitle = TextStyle(   // 详情区块标题，15sp/20sp 半粗
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )
        val detailTitle = TextStyle(    // 单品名，24sp/30sp 衬线半粗
            fontSize = 24.sp,
            lineHeight = 30.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
        )
        val coverBadgeLabel = TextStyle( // 封面标，13sp/17sp
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val pagerLine = TextStyle(      // 轮播页码，13sp/17sp，与图片标注同值分名
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        // 搭配字号语义档（Issue #487 第三波 E3 第一片，语义分名承接裸 copy）：按钮与部位行正文紧凑行高、提示小字
        // 各按语义分名。captionNote/slotLabel/aiCompleteLabel
        // 无调用（界面改版后消费者已删），#577 1a 删除。
        val bodyTight = TextStyle(      // 搭配按钮与单品名，15sp/19sp 半粗
            fontSize = 15.sp,
            lineHeight = 19.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )
        val captionNotice = TextStyle(  // 搭配提示小字，13sp/19sp
            fontSize = 13.sp,
            lineHeight = 19.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val micro = TextStyle(          // 说明小字语义档，三档收敛归 13sp
            fontSize = 13.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val nano = TextStyle(           // 说明小字语义档，三档收敛归 13sp
            fontSize = 13.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        // Header 档位（Issue #401 方案 C 分层混合，用户 2026-12-21 定版）：
        // 一级四根页 24sp 左对齐、二级居中 15sp（#524 三档），页面不许手写 copy 字号。
        val headerPrimaryTitle = TextStyle(   // 一级标题，今日/衣橱/搭配/设置
            fontSize = 24.sp,
            lineHeight = 30.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
        )
        val headerPrimarySubtitle = TextStyle( // 一级副标题一行，13sp/17sp
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val headerSecondaryTitle = TextStyle(  // 二级标题居中，衬线 15sp
            fontSize = 15.sp,
            lineHeight = 19.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
        )
        val headerSecondarySubtitle = TextStyle( // 二级副题居中，13sp/17sp
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        // 字号语义档（Issue #487 第三波，语义分名承接裸 copy）；
        // changeLikeText/outfitNameText 13sp 半粗无调用，#577 1a
        // 删除，固定半粗说明字走复合档 captionStrong。
        val lockRowText = TextStyle( // 13sp/15sp SemiBold
            fontSize = 13.sp,
            lineHeight = 15.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )
        val lockRowSubText = TextStyle( // 13sp/16sp Normal
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val sectionTitleText = TextStyle( // 15sp/19sp Medium
            fontSize = 15.sp,
            lineHeight = 19.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Medium,
        )
        val styleTagChipText = TextStyle( // 15sp/18sp Normal
            fontSize = 15.sp,
            lineHeight = 18.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val summaryCardText = TextStyle( // 13sp/18sp Normal
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )

        // 字号语义档（Issue #488 第三波，语义分名承接裸 copy）
        val categoryCardText = TextStyle( // 13sp/16sp SemiBold
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )
        val entryCardText = TextStyle( // 15sp/19sp SemiBold
            fontSize = 15.sp,
            lineHeight = 19.sp,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold,
        )
        val primaryActionText = TextStyle( // 15sp/20sp SemiBold
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )
        val museImportRowText = TextStyle( // 15sp/20sp SemiBold
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )

        // 字号语义档（Issue #488 第三波，语义分名承接裸 copy）
        val editTitleText = TextStyle( // 15sp/19sp SemiBold
            fontSize = 15.sp,
            lineHeight = 19.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )

        // 字号语义档（Issue #489 第三波，语义分名承接裸 copy）
        val tryOnQueueConfigCardText = TextStyle( // 15sp SemiBold
            fontSize = 15.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )
        val readOnlyRowText = TextStyle( // 13sp Normal
            fontSize = 13.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val noticeBoxText = TextStyle( // 13sp/19sp Normal
            fontSize = 13.sp,
            lineHeight = 19.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
        )
        val primaryButtonText = TextStyle( // 15sp SemiBold
            fontSize = 15.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )
        val healthStepsText = TextStyle( // 13sp Bold
            fontSize = 13.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
        )
        val tryOnPrimaryButtonText = TextStyle( // 15sp/18sp SemiBold
            fontSize = 15.sp,
            lineHeight = 18.sp,
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
        )

    }

    // Header 几何（Issue #401 方案 C）：一级总高 64=顶距 8+内容 56，
    // 二级顶栏 52=顶距 8+标题行 44，副题在标题行下方不计入 52。
    // 内容区边距保留各页契约（衣橱 13、设置卡 12、二级内容 20），
    // Header 边距统一 16，差异在 SPEC-CHANGELOG 登记为有意差异。
    object Header {
        val topInset: Dp = 8.dp              // 安全区下沿起算顶距，一级二级同值
        val sideMargin: Dp = 16.dp           // Header 左右边距，一级二级同值
        val primaryContentHeight: Dp = 56.dp // 一级内容区高，总高 64
        val secondaryTitleRowHeight: Dp = 44.dp // 二级标题行高，顶栏总高 52
        val secondarySubtitleGap: Dp = 14.dp // 二级副题到内容区统一间距
        val backIconSize: Dp = 22.dp         // 二级返回图标本体
        val backTouchSize: Dp = Spacing.minTouchTarget // 返回热区 44
        val weatherIconSize: Dp = 24.dp      // 天气图标视觉尺寸，与搜索图标同大小
        val weatherCapsuleHeight: Dp = 40.dp // 天气胶囊视觉高，沿现行口径
        val weatherTouchHeight: Dp = 48.dp   // 天气胶囊热区高，沿现行口径
        val subtitleDotSize: Dp = 5.dp       // 一级副标题行粉点直径（Issue #485）
    }

    // ---------- 间距 ----------

    object Spacing {
        val pageMargin: Dp = 20.dp      // 页面左右边距，曲面边缘不放关键内容
        val cardGap: Dp = 12.dp         // 卡片间距
        val contentGap: Dp = 16.dp      // 内容间隔（Issue #425 第三步片 0）：区块/字段组间隔与整行内距，14dp 间距收敛目标档
        val sectionGap: Dp = 24.dp      // 区块间距
        val gridColumnGap: Dp = 10.dp   // 单品横条列间距（OutfitComponents）；衣橱网格列距 11 见 Wardrobe.gridColumnGap
        val minTouchTarget: Dp = 44.dp  // 触摸目标下限，图标可小，可点区不小
        // 小间距档位（Issue #485 第三波 E1，零差异同值承接裸值）：
        // 间距与内距同取，数值沿已验基线，不为凑档改观感。
        val microGap: Dp = 2.dp         // 微间隔：标题到大卡的贴合间距
        val miniGap: Dp = 3.dp          // 角标上下内距（Issue #486）：多图张数与演示角标
        val tinyGap: Dp = 4.dp          // 小间隔：图标文字贴合、短名上距
        val badgeGap: Dp = 5.dp         // 角标间隔：胶囊内图标文字与上下内距
        val inlineGap: Dp = 6.dp        // 行内间隔：按钮图标文字、叠卡背层顶距
        val chipGap: Dp = 7.dp          // 胶囊间隔（Issue #486）：已选胶囊行与抽屉选项横距、预览标签上下内距
        val compactGap: Dp = 8.dp       // 紧凑间隔：拼图格距、行内元素距、上下内距
        val looseGap: Dp = 10.dp        // 宽松小间隔：胶囊左右内距、抽屉行距
    }

    // ---------- 圆角 ----------

    object Radius {
        val cardLarge = RoundedCornerShape(24.dp)   // 大卡、真人图、商品大图
        val cardSmall = RoundedCornerShape(16.dp)   // 小卡、部位行、数据格
        val entryCard = RoundedCornerShape(20.dp)   // 录入页四宫格入口
        val cardMedium = RoundedCornerShape(20.dp)  // 中卡圆角（Issue #486）：收藏卡与长按预览照片，与 entryCard 同值分名
        // 12dp 小面档正名（Issue #425 第三步片 0，第二步映射 M-05）：
        // 原 searchField 一名只对搜索框，照片格/小控件收敛到 12dp 时
        // 套搜索语义错位，故正名为小面档，搜索框同取本档，数值不变。
        val smallSurface = RoundedCornerShape(12.dp) // 小面：搜索框、照片格、小控件，基准图实测约 12，不是胶囊全圆
        val capsule = RoundedCornerShape(50)        // 胶囊按钮，圆角取高度一半
        val sheetTop = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) // 底部抽屉顶圆角（Issue #485）
    }

    // ---------- 组件尺寸 ----------

    object Size {
        val primaryButtonHeight: Dp = 56.dp
        val secondaryButtonHeight: Dp = 48.dp
        val capsuleHeight: Dp = 36.dp
        val searchFieldHeight: Dp = 33.dp // 基准图实测高 32.6，触摸区另按 44
        val segmentedHeight: Dp = 40.dp
        val tabIconSize: Dp = 24.dp
        val tabCapsuleWidth: Dp = 64.dp
        val tabCapsuleHeight: Dp = 36.dp
        val iconGrid: Dp = 24.dp        // 图标绘制网格
        val iconSmall: Dp = 16.dp       // 图标小档（Issue #425 第三步片 0）：图标本体小尺寸，14dp 图标收敛目标，与 18/20/24 梯队对齐，父级触摸区不变
        // 图标与触摸档位（Issue #485 第三波 E1，零差异同值承接）：
        val iconMicro: Dp = 10.dp       // 图标微档：角标内勾选图标本体
        val iconMedium: Dp = 18.dp      // 图标中档：按钮与行内图标本体
        val iconLarge: Dp = 20.dp       // 图标大档：抽屉行与横幅图标本体
        val touchLarge: Dp = 48.dp      // 主操作触摸档：收藏热区、标题行高、加载图标托底
        val missingPhotoIconSize: Dp = 40.dp // 缺图占位图标本体（Issue #486）：衣橱网格与长按预览共用
        const val iconStrokeWidth: Float = 1.8f // 图标线宽，圆角线端
    }

    // 透明度语义档（Issue #485 第三波 E1，零差异同值承接散 alpha）：
    // 不同语义不因数值相同共用（disabled 与 iconTintBackground 同为
    // 0.45 分名登记，沿 Motion 组件时长分名口径）。演示图示内部
    // 明暗 alpha 属图示绘制，不进令牌层，例外登记见 PR #485。
    object Alpha {
        const val disabled: Float = 0.45f          // 禁用态底色透明度：换一套/就穿这套不可点
        const val iconTintBackground: Float = 0.45f // 图标托底浅染：抽屉行蜜桃粉托底
        const val stackBackLayer: Float = 0.55f    // 叠卡背层露边透明度
        const val badgeBackground: Float = 0.88f   // 大图角标胶囊底透明度，亮暗同值
        const val overlayBackground: Float = 0.94f // 大图上浮层胶囊底透明度：换一套进行中
        // 设置/共享组件透明度档（Issue #490 第三波 E5，零差异同值）：
        // 主按钮禁用只降底色 0.4，与整行禁用 disabled 0.45 分名；
        // 演示角标蜜桃粉浅染 0.35。
        const val disabledContainer: Float = 0.4f   // 主按钮禁用底色透明度，文字保持原色
        const val transparentContainer: Float = 0f  // 渐变主按钮 M3 容器透明，Brush 在 modifier 层（Issue #611）
        const val demoBadgeBackground: Float = 0.35f // 演示角标蜜桃粉浅染底
        const val removeButtonBackground: Float = 0.35f // 收藏卡移除按钮蜜桃粉浅染底（Issue #486，与演示角标同值分名）
        // 单品详情透明度档（Issue #486 第三波 E2 第二片，零差异
        // 同值）：喜欢圆钮底近不透明 0.95 不套 overlayBackground
        // 0.94；页码非当前点 0.55 与 stackBackLayer 同值分名。
        const val likeButtonBackground: Float = 0.95f // 详情大图喜欢圆钮底透明度
        const val pagerDotInactive: Float = 0.55f     // 轮播页码非当前点透明度
        // 搭配/洗牌透明度档（Issue #487 第三波 E3 第一片，零差异
        // 同值）：虚线框、洗牌卡片与单品卡阴影、主卡描边、hero
        // 胶囊底、图示投影与图示本体各按语义分名，图示 0.88 不套
        // badgeBackground。
        const val dashedBorder: Float = 0.55f        // 空位虚线框描边透明度
        const val cardShadow: Float = 0.28f          // 洗牌主卡驼色阴影透明度
        const val itemShadow: Float = 0.22f          // 洗牌单品卡驼色阴影透明度
        const val cardBorder: Float = 0.7f           // 洗牌主卡描边透明度
        const val heroBadgeBackground: Float = 0.92f // 洗牌 hero 左上胶囊底透明度
        const val shuffleLikeButtonBackground: Float = 0.92f // 洗牌 hero 喜欢圆钮底透明度，与胶囊同值分名
        const val shuffleIslandBackground: Float = 0.92f // 玻璃浮岛近不透明底（Issue #536，不上 Backdrop 模糊，与 hero 胶囊同值分名）
        const val garmentShadow: Float = 0.08f       // 单品图示下方投影透明度
        const val garmentIllustration: Float = 0.88f // 单品图示本体透明度
        // 透明度语义档（Issue #487 第三波，零差异同值承接散 alpha）
        const val styleTagChipAlpha: Float = 0.45f
        // 透明度语义档（Issue #488 第三波，零差异同值承接散 alpha）
        const val editPhotoCarouselAlpha: Float = 0.55f
        // 透明度语义档（Issue #488 第三波，零差异同值承接散 alpha）
        const val museAttentionBadgeAlpha: Float = 0.35f
        // 透明度语义档（Issue #489 第三波，零差异同值承接散 alpha）
        const val tryOnDisplayAlpha: Float = 0.4f
        const val tryOnPrimaryButtonAlpha: Float = 0.45f
        const val tryOnPrimaryButtonTextAlpha: Float = 0.85f
        // 搭配部位带露边透明度（Issue #520）：扇形遮罩复用
        // drawerScrim 黑 32%，不另设 alpha 档。
        const val fanPeekCard: Float = 0.8f         // 部位带相邻露边卡透明度，与 stackBackLayer 同值分名
        // 扇形聚光压暗三档（Issue #534，fluxdo 对齐）：圆心最暗、
        // 半程居中、外缘最淡，暗色再乘 Motion.fanDarkScrimBoost。
        const val fanSpotlightInner: Float = 0.5f
        const val fanSpotlightMid: Float = 0.36f
        const val fanSpotlightOuter: Float = 0.1f
        const val fanDialShadow: Float = 0.18f      // 弧形底盘投影，随展开进度乘系数
        const val fanIndicatorShadow: Float = 0.35f // 高亮胶囊投影，随胶囊不透明度乘系数
        const val searchCapsuleBackground: Float = 1f // 搜索胶囊 surface 底不透明（Issue #626），飞行尾段与 outlineStrong 描边共用此 alpha 同步渐隐到 0
    }

    // 设置页与设置详情组件几何（Issue #490 第三波 E5，零差异同值
    // 承接）：数值沿 09 设置页与 23-29 契约现值，组件特定尺寸
    // 语义命名，不散写裸值；通用间距与图标尺寸仍取 Spacing/Size。
    object Settings {
        val pageMargin: Dp = 12.dp          // 09 设置内容卡边距，Header 边距 16 的登记差异
        val headerContentGap: Dp = 27.dp    // 09 Header 到首个分组间距
        val groupGap: Dp = 22.dp            // 09 分组之间间距
        val groupTitleHeight: Dp = 17.dp    // 09 分组标题行高
        val scaffoldBottomPadding: Dp = 32.dp // 详情页无主按钮时内容底部留白
        val scaffoldBottomPaddingWithButton: Dp = 140.dp // 有悬浮主按钮时内容底部留白，防遮挡
        val primaryButtonBottomMargin: Dp = 48.dp // 详情页悬浮主按钮底距（800 视口契约）
        val primaryButtonHeight: Dp = 52.dp // 详情页悬浮主按钮高，圆角取 capsule 全圆
        val cardRowMinHeight: Dp = 64.dp    // 设置卡行最小高，140% 字体随内容长高
        val dotSize: Dp = 7.dp              // 设置卡行待处理粉点直径
        val switchWidth: Dp = 44.dp         // 契约开关宽，整行是触摸目标
        val switchHeight: Dp = 24.dp        // 契约开关高
        val switchThumbSize: Dp = 20.dp     // 开关钮直径
        val smallButtonMinHeight: Dp = 32.dp // 展开区小按钮视觉胶囊最小高，触摸区补 44
        val smallButtonRadius = RoundedCornerShape(16.dp) // 小按钮圆角，高随内容长高不取全圆
        val timeValueWidth: Dp = 48.dp      // 提醒时间步进数值宽，防位数跳动
        val progressHeight: Dp = 4.dp       // 下载进度条高，圆角取 capsule 全圆
    }

    // 今日页组件几何（Issue #485 第三波 E1，零差异同值承接）：
    // 大卡与组件特定尺寸语义命名，不散写裸值；数值沿 #363 定版。
    object Today {
        val heroHeight: Dp = 280.dp          // 试穿大卡外框高（#363 主卡预算 264-280）
        val heroCardHeight: Dp = 268.dp      // 试穿大卡前面卡片高，背层底部露边
        val yesterdayCardHeight: Dp = 88.dp  // 昨日卡紧凑高（#363 定版 80-96）
        val stripThumbHeight: Dp = 60.dp     // 本套单品横条缩略图高
        val markerTopOffset: Dp = 52.dp      // 拖动喜好标记距大卡顶边
        val checkBadgeSize: Dp = 15.dp       // 单品横条首件勾选角标直径
        val badgeIconSize: Dp = 13.dp        // 大图角标星光图标本体
        val placeholderIconSize: Dp = 28.dp  // 缺图占位图标本体
        val flyOutDistance: Dp = 420.dp      // 叠卡飞出位移，超出屏宽保证完全离场
    }

    // 加号抽屉组件几何（Issue #485 第三波 E1，零差异同值承接）。
    object Drawer {
        val rowMinHeight: Dp = 64.dp    // 抽屉入口行最小高，140% 字体随内容长高
        val iconHolderSize: Dp = 36.dp  // 抽屉行图标托底直径
    }

    // 衣橱页组件几何（Issue #486 第三波 E2 第一片，零差异同值
    // 承接）：内容边距 13 与 Header 边距 16 的登记差异不整页改宽；
    // 通用间距与图标尺寸仍取 Spacing/Size。
    object Wardrobe {
        val pageMargin: Dp = 13.dp          // 搜索/网格/筛选抽屉内容边距，Header 16 的登记差异
        val gridColumnGap: Dp = 11.dp       // 三列网格列间距，与横条 gridColumnGap 10 分名
        val searchGridGap: Dp = 14.dp       // 展开搜索行到网格首项间距，随收起进度乘系数收到 0
        val filterBadgeOffsetX: Dp = 8.5.dp // 筛选计数角标右探偏移（图标 27 改 24 后加半差 1.5，角标绝对位置不变，Issue #626）
        val filterBadgeOffsetY: Dp = (-6.5).dp // 筛选计数角标上探偏移（同上，Issue #626）
        val filterBadgeMinHeight: Dp = 16.dp // 筛选计数角标最小高，140% 字体随内容长高
        val chipHeight: Dp = 30.dp          // 筛选胶囊视觉高，触摸区外层补 minTouchTarget 44
        val detailTopOffset: Dp = (-1).dp   // 网格单品副信息上移贴合单品名
        val pendingChevronSize: Dp = 15.dp  // 待确认横幅右箭头本体
        val filterDrawerMaxHeight: Dp = 520.dp // 筛选抽屉内容限高（Issue #491 E6）
        // 搜索胶囊完整版几何（Issue #255 消费，#534 预登记）：
        // 胶囊高 40 全胶囊圆角 20，图标展开 20 落位 24，头部擦洗区 48。
        val searchCapsuleHeight: Dp = 40.dp
        val searchCapsuleRadius: Dp = 20.dp
        val searchIconExpandedSize: Dp = 20.dp
        val searchIconCollapsedSize: Dp = 24.dp
        val searchIconLeftPaddingExpanded: Dp = 16.dp
        val searchIconLeftPaddingCollapsed: Dp = 10.dp
        val searchHeaderHeight: Dp = 48.dp // 瀑布流头跟手擦洗区间，与收起阈值同值分名
        val categoryRowHeight: Dp = 44.dp // 类别行高（Issue #651），胶囊视觉 30 热区 44
    }

    // 衣橱类别二级页 A2 几何（Issue #651，用户 2026-12-27 定版）：
    // 大图 424 占 800 屏高 53%，两排 60 小图可见 10 件加露边，
    // 页边距 16 与二级顶栏对齐；小屏与大字体大图弹性收缩保一屏。
    object WardrobeCategory {
        val pageMargin: Dp = 16.dp       // 页左右边距，与二级顶栏边距一致
        val heroHeight: Dp = 424.dp      // 大图高，800 屏高占比 53%
        val heroMinHeight: Dp = 240.dp   // 小屏弹性收缩下限，保名称小图按钮一屏
        val thumbSize: Dp = 60.dp        // 常搭组合小图边长
        val thumbColumns: Int = 3        // 小图网格列数，三列均分整行
        val thumbHeight: Dp = 84.dp      // 小图网格格高，361 宽格宽约 104
        val thumbGap: Dp = 8.dp          // 小图网格横纵间距
        val thumbBorderWidth: Dp = 2.dp  // 选中小图粉框宽
        val nameRowHeight: Dp = 44.dp    // 名称加爱心行高，爱心热区 44
        val introPadding: Dp = 20.dp     // 介绍页白卡内距
        val menuTopOffset: Dp = 52.dp    // 更多菜单距顶偏移，贴二级顶栏下沿
    }

    // 长按预览组件几何（Issue #486 第三波 E2 第一片，零差异同值）。
    object WardrobePreview {
        val photoHeight: Dp = 340.dp    // 预览照片区高，圆角取 Radius.cardMedium 20
        val actionIconSize: Dp = 22.dp  // 更多操作图标本体，热区取 minTouchTarget 44
        val tagMinHeight: Dp = 32.dp    // 预览标签胶囊最小高，140% 字体随内容长高
    }

    // 心动搭配组件几何（Issue #486 第三波 E2 第一片零差异承接，#523 瀑布流改档
    // 承接）：封面与单品小图尺寸语义命名，不散写裸值。
    object MyOutfits {
        val stateVerticalPadding: Dp = 32.dp // 加载/空态上下留白
        // 心动搭配双列瀑布流（Issue #523）：封面宽高比三档错落，
        // 按搭配 id 哈希确定性定高，不随照片加载跳高。
        val coverAspectTall: Float = 0.72f   // 高封面档
        val coverAspectMedium: Float = 0.84f // 中封面档
        val coverAspectShort: Float = 0.96f  // 矮封面档
        val previewCoverAspect: Float = 0.72f // 长按大图预览封面
        val detailCoverAspect: Float = 0.92f  // 详情浮层封面，给单品条留高
        val detailItemWidth: Dp = 56.dp  // 详情单品条单格宽
        val itemThumbWidth: Dp = 42.dp  // 详情单品小图宽
        val itemThumbHeight: Dp = 52.dp // 详情单品小图高
        val itemThumbRadius = RoundedCornerShape(8.dp) // 单品小图圆角
        val placeholderIconSize: Dp = 28.dp // 缺图占位图标本体，与 Today.placeholderIconSize 同值分名
    }

    // 单品详情组件几何（Issue #486 第三波 E2 第二片，零差异同值
    // 承接）：大图/常搭卡/开关/浮层偏移/字段表/缩略图条尺寸语义
    // 命名，不散写裸值；通用间距与图标尺寸仍取 Spacing/Size。
    // 状态条与撤销条底距同为 100 分名，语义不同不共用。
    object ItemDetail {
        val heroHeight: Dp = 282.dp        // 大图卡高，单图与多图轮播同值
        val likeButtonSize: Dp = 36.dp     // 大图右上喜欢圆钮直径，热区取 minTouchTarget 44
        val comboCardHeight: Dp = 110.dp   // 常搭组合卡图高，圆角取 Radius.cardSmall 16
        val switchWidth: Dp = 44.dp        // 暂不参与推荐开关宽，不是触摸下限不套 minTouchTarget
        val switchHeight: Dp = 26.dp       // 开关高，圆角取 Radius.capsule 全圆
        val switchThumbSize: Dp = 20.dp    // 开关钮直径，不是图标不套 iconLarge
        val undoBarBottomOffset: Dp = 100.dp // 照片撤销条距底偏移，与状态条同值分名
        val menuTopOffset: Dp = 52.dp      // 更多菜单距顶偏移，贴二级顶栏下沿
        val fieldLabelWidth: Dp = 82.dp    // 字段表左列字段名宽
        val fieldTableShape = RoundedCornerShape(18.dp) // 字段表圆角，无既有 18 档
        val fieldValueVerticalPadding: Dp = 9.dp // 字段值上下内距，离群值零差异承接不改值
        val comboPlaceholderIconSize: Dp = 28.dp // 常搭卡缺图占位图标本体
        val moreIconSize: Dp = 22.dp       // 顶栏更多图标本体，热区取 minTouchTarget 44
        val messageCardVerticalPadding: Dp = 28.dp // 状态卡上下内距
        val thumbOuterSize: Dp = 64.dp     // 缩略图条外框边长，圆角取 Radius.cardSmall 16
        val thumbInnerSize: Dp = 56.dp     // 缩略图内图边长，圆角取 Radius.smallSurface 12
        val thumbBorderWidth: Dp = 2.dp    // 缩略图当前/封面描边宽
        val pagerDotActiveSize: Dp = 8.dp  // 轮播页码当前点直径
        val pagerDotInactiveSize: Dp = 6.dp // 轮播页码非当前点直径
    }

    // 搭配页组件几何（Issue #487 第三波 E3 第一片，零差异同值
    // 承接）：预览条、五行部位、锁定钮、部位选择列表尺寸语义
    // 命名，不散写裸值；通用间距与图标尺寸仍取 Spacing/Size。
    object Match {
        val headerIconSize: Dp = 24.dp      // 顶栏收藏与洗牌图标本体，不套图标绘制网格 iconGrid
        val previewHeight: Dp = 96.dp       // 全宽预览拼图条高
        val flatLayCornerRadius: Dp = 10.dp // 平铺五格与空位虚线框圆角半径
        val flatLayShape = RoundedCornerShape(10.dp) // 平铺五格圆角，与虚线框同半径
        val slotRowHeight: Dp = 64.dp       // 部位行标准高
        val slotRowCompactHeight: Dp = 58.dp // 配饰空位与不适用行高
        val slotThumbSize: Dp = 52.dp       // 部位行单品图边长，圆角取 Radius.smallSurface 12
        val slotThumbCompactSize: Dp = 44.dp // 紧凑行单品图边长，不是触摸下限不套 minTouchTarget
        val lockBadgeSize: Dp = 34.dp       // 锁定角标视觉直径，点按解锁热区取 Size.touchLarge 48（Issue #550）
        val lockBorderWidth: Dp = 1.5.dp    // 锁定态锁钮描边宽，未锁 1.dp 发丝线例外
        val lockIconSize: Dp = 22.dp        // 锁图标本体
        val saveIconSize: Dp = 17.dp        // 保存搭配按钮书签图标本体
        val pickerThumbHeight: Dp = 64.dp   // 部位选择列表单品图高，与部位行高同值分名
        val pickerCheckSize: Dp = 16.dp     // 已选标记圆钮直径
        val pickerCheckIconSize: Dp = 11.dp // 已选标记勾选图标本体
        val unseenDotSize: Dp = 8.dp        // 试穿未查看红点直径
        val dashOnLength: Dp = 6.dp         // 空位虚线框实线段长
        val dashOffLength: Dp = 4.dp        // 空位虚线框间隔段长
        // 四槽部位带与强制一屏（Issue #642 用户裁决对齐旧版
        // 主体布局）：部位加当前件名标题在卡外上方，中间大卡
        // 照片裁切填满，两侧露边为相邻单品卡，无白容器、
        // 无渐隐、无分页点。权重槽总高 148/156/156/100 合计
        // 560（#634），含卡外标题行与标题卡距，实际按构建区
        // 可用高弹性收缩闭合一屏（AI 理由出现、小屏与 140%
        // 字体同样收缩）；按钮视觉 40、底栏 64 不动，不滚动、
        // 不裁字、不缩热区。
        val containerCardHeightOuter: Dp = 148.dp // 外套槽总高含卡外标题
        val containerCardHeightTopBottom: Dp = 156.dp // 上衣与下装槽总高
        val containerCardHeightShoes: Dp = 100.dp // 鞋槽总高
        val containerCardGap: Dp = 4.dp     // 槽之间纵向间隔，兼标题到卡距
        val containerTitleRowHeight: Dp = 20.dp // 卡外标题行高（部位加件名）
        val centerWashWidth: Dp = 190.dp    // 中间大卡宽，照片裁切填满
        val containerPageSpacing: Dp = 8.dp // 横滑页间距
        val headerContentGap: Dp = 4.dp     // 标题下距，省出高度归内容区
        val aiStripHeight: Dp = 24.dp       // AI 理由条视觉高，有真实理由才显示
        val aiStripGap: Dp = 6.dp           // AI 条到首卡间距，与条高合计 30 入账
        val cardButtonGap: Dp = 8.dp       // 末卡到按钮距，无 AI 时承接余量
        val actionButtonHeight: Dp = 40.dp  // 底部按钮视觉高（#625 调低）
        val actionButtonHitHeight: Dp = 48.dp // 按钮热区高，独立外扩不占布局高
        val actionButtonBottomGap: Dp = 4.dp // 按钮到栏顶距，底边距 8 另计
        val heartButtonBorderWidth: Dp = 1.5.dp // 底部心动描边钮描边宽，与锁定描边同档分名
        // 扇形菜单 fluxdo 对齐几何（Issue #534，用户 2026-12-24 确认）：
        // 半径 92、钮 48、死区 18（参数化，真机 A/B 可调）、端项到水平线。
        val fanRadius: Dp = 92.dp           // 扇形菜单动作钮圆心到锚点半径
        val fanButtonSize: Dp = 48.dp       // 扇形动作钮直径，滑选热区按扇区判定
        val fanDeadZone: Dp = 18.dp         // 扇形中心死区半径，滑回死区松手取消
        val fanIconSize: Dp = 24.dp         // 扇形动作图标本体，高亮再放大 Motion.fanIconHighlightScale
        val fanIndicatorSize: Dp = 54.dp    // 高亮胶囊粗细，比底盘窄露一圈底盘
        val fanDialPadding: Dp = 8.dp       // 弧形底盘在动作钮内外两侧各留宽度
        val fanLabelGap: Dp = 8.dp          // 标签药丸与高亮胶囊外沿间距
        val fanLabelPaddingH: Dp = 14.dp    // 标签药丸横向内距
        val fanLabelPaddingV: Dp = 8.dp     // 标签药丸纵向内距
        val fanSpotlightReach: Dp = 220.dp  // 聚光半径在扇形半径外延伸距离
        val fanPressRingSize: Dp = 40.dp    // 长按等待环形进度直径
        val fanPressRingStroke: Dp = 3.dp   // 长按等待环形进度描边宽
        val fanPressAreaInflate: Dp = 6.dp  // 按压卡死区外扩，倾斜窗口下防弹出误高亮端项
        val fanEdgeMargin: Dp = 8.dp        // 窗口求解动作项到屏幕安全区边距
        val fanMinArcPerItem: Dp = 56.dp    // 相邻动作圆心最小弧长（钮 48 加间隙 8）
        val fanMaxRadius: Dp = 260.dp       // 窗口求解半径补偿上限
        const val fanLabelMaxTilt: Float = 1.0f     // 标签方向最大偏角弧度，端项斜向外摆
        const val fanMaxTilt: Float = 2.0f          // 窗口单侧最大偏角弧度，允许越水平线一点
        const val fanCollapsedRadiusFactor: Float = 0.55f // 展开起点半径比例
        const val fanRevealScaleStart: Float = 0.4f // 展开起点缩放，落位 1
        const val fanIconHighlightScale: Float = 1.06f // 高亮图标放大 6%
        const val fanDarkScrimBoost: Float = 1.25f  // 暗色聚光加深系数
        // 手势正交（Issue #599）：方向锁超 12dp 定向，纵向比
        // 1.3 进整页候选；整页上下滑跟手预览阻尼 0.5，位移
        // 72dp 或快甩 800dp/s（位移至少 24dp）触发换一套，
        // 半拖松手回弹；内容超高慢拖滚动只认快甩。单击等
        // 双击判定窗 220ms。初值真机校准归 #467。
        val gestureDirectionLock: Dp = 12.dp // 方向锁位移，超此定向
        const val gestureVerticalRatio: Float = 1.3f // abs(dy)>=abs(dx)*1.3 进纵向
        val gestureShuffleTrigger: Dp = 72.dp // 整页跟手位移触发换一套
        val gestureFlingMinOffset: Dp = 24.dp // 快甩触发最小位移
        const val gestureFlingVelocityDpPerSec: Float = 800f // 快甩速度门槛 dp/s
        const val gesturePreviewDamping: Float = 0.5f // 跟手预览阻尼
        const val gestureDoubleTapWindowMs: Int = 220 // 单击等双击判定窗
    }

    // 洗牌页组件几何（Issue #487 第三波 E3 第一片，零差异同值
    // 承接）：页面边距 16 与通用 pageMargin 20 的登记差异不整页
    // 改宽；主卡、hero、单品条、操作圆钮尺寸语义命名。
    object Shuffle {
        val pageMargin: Dp = 16.dp          // 洗牌内容边距，单品卡宽预算定版
        val backCardOffset: Dp = 10.dp      // 下一张背层下探偏移
        val cardShadowElevation: Dp = 10.dp // 主卡阴影高度，透明度取 Alpha.cardShadow
        val heroBadgeIconSize: Dp = 12.dp   // hero 左上胶囊星光图标本体
        val likeButtonOffsetX: Dp = 4.dp    // 喜欢热区右探偏移
        val likeButtonOffsetY: Dp = (-2).dp // 喜欢热区上探偏移
        val likeCircleSize: Dp = 28.dp      // 喜欢圆钮直径，热区取 Size.touchLarge 48
        val itemTextGap: Dp = 1.dp          // 单品名到详情间隔，非发丝线
        val itemThumbHeight: Dp = 70.dp     // 单品条图高，圆角取 Radius.smallSurface 12
        val itemShadowElevation: Dp = 3.dp  // 单品卡阴影高度，透明度取 Alpha.itemShadow
        val lockBadgeSize: Dp = 16.dp       // 单品条锁定角标视觉直径，点按解锁热区取 minTouchTarget 44（Issue #550）
        val lockBadgeIconSize: Dp = 11.dp   // 锁定角标锁图标本体
        val selectedBorderWidth: Dp = 2.dp  // 单品条选中描边宽，表选中与锁角标分工（Issue #536）
        val longPressCancelDistance: Dp = 8.dp // 长按横移取消阈值，超了转卡片横滑（Issue #536）
        val pressRingSize: Dp = 36.dp       // 长按环形进度直径，居中压单品图（Issue #536）
        val pressRingStroke: Dp = 3.dp      // 长按环形进度描边宽（Issue #536）
        val actionIconSize: Dp = 22.dp      // 浮岛圆钮图标本体
        // 玻璃浮岛四按钮（Issue #536 C1 形态、#601 爱心语义）：
        // 跳过/爱心 52 圆钮、试穿 108x64 主色胶囊、下一套
        // 68x52 文字胶囊；总宽 52+108+52+68+7*3+10*2=321，
        // 贴合 361 视口内容宽 329，试穿仍是唯一主按钮。
        val islandButtonSize: Dp = 52.dp    // 跳过/爱心玻璃圆钮直径
        val islandTryOnWidth: Dp = 108.dp   // 试穿主色胶囊宽
        val islandTryOnHeight: Dp = 64.dp   // 试穿主色胶囊高
        val islandNextWidth: Dp = 68.dp     // 下一套文字胶囊宽
        val islandPaddingH: Dp = 10.dp      // 浮岛左右内距
        val islandPaddingV: Dp = 8.dp       // 浮岛上下内距，岛高 80
        val islandGap: Dp = 7.dp            // 浮岛四钮间距
        val islandCornerRadius: Dp = 40.dp  // 浮岛圆角，半高全圆
        val islandShadowElevation: Dp = 6.dp // 浮岛阴影高度，透明度取 Alpha.cardShadow
        val finishedIconHolderSize: Dp = 64.dp // 完成卡图标托底直径
        val finishedIconSize: Dp = 28.dp    // 完成卡星光图标本体
        val heroAspect: Float = 0.675f      // 洗牌二级页 hero 宽高比（Issue #521 令牌化，数值不变）
        val heroAspectRoot: Float = 0.85f   // 今日根页 hero 宽高比：带底栏时收窄高度，浮岛首屏全露（Issue #521/#536）
    }

    // 顶部浮层通知几何（Issue #547，用户确认 A 方案）：锚点在
    // 状态栏加标题行（顶距 8 加内容 56）之下 12dp，不占布局、
    // 不预留槽；z 序高于底栏与扇形/抽屉，低于更新弹窗。
    object TopNotice {
        val anchorTop: Dp = 12.dp          // 状态栏下贴顶（#631 用户裁决，原标题下 76）
        val sideMargin: Dp = 16.dp         // 浮层左右边距
        val paddingH: Dp = 12.dp           // 胶囊左右内距，徽章贴左
        val paddingV: Dp = 4.dp            // 胶囊上下内距，动作热区 44 撑起总高 52
        val capsuleMinHeight: Dp = 52.dp   // 胶囊最小高，示意图同宽量测
        val badgeSize: Dp = 36.dp          // 语义徽章圆直径
        val badgeIconSize: Dp = 20.dp      // 徽章图标本体/进度环直径
        val progressStrokeWidth: Dp = 2.5.dp // 进度环线宽
        val actionPillHeight: Dp = 36.dp   // 动作药丸视觉高，热区外层 44
        val actionPaddingH: Dp = 12.dp     // 动作药丸左右内距
        val borderWidth: Dp = 1.dp         // 白面描边
        val secondaryGap: Dp = 8.dp        // 进度主槽与普通次槽间距
        val swipeDismissThreshold: Dp = 40.dp // 上滑划走距离阈值（#631）
        val swipeDismissVelocity: Dp = 200.dp // 上甩划走速度阈值，dp 每秒
        const val swipeFadeFactor: Float = 0.6f // 拖满阈值时淡出比例
        const val badgeMorphFromScale: Float = 0.6f // 原位变身徽章回弹起点
        val shadowElevation: Dp = 6.dp     // 胶囊阴影高度
        const val zIndex: Float = 40f      // z 序：内容<底栏<扇形/抽屉<浮层<弹窗
    }

    // 单品横条组件几何（Issue #487 第三波 E3 第一片，零差异同值
    // 承接）：今日、试穿、洗牌共用组件的小卡尺寸语义命名。
    object ItemStrip {
        val cardWidth: Dp = 60.dp   // 单品小卡宽
        val imageHeight: Dp = 72.dp // 单品图高，圆角取 Radius.cardSmall 16
    }

    // 底栏双材质（Issue #605/#613）：毛玻璃悬浮胶囊与实心贴底栏
    // 共用椭圆凸起轮廓，默认实心；栏高 64dp、内容留白 92dp
    // 不变。加号几何按 Issue #625 用户裁决对齐预期效果图：
    // 圆 34dp 基本嵌在栏内、圆顶低于栏顶 3dp、鼓包浅隆起
    // 高 6dp 宽 60dp，选中胶囊 56x52dp 罩图标+文字。
    object BottomBar {
        val height: Dp = 64.dp          // 栏高
        val bottomMargin: Dp = 12.dp    // 毛玻璃底距，总占用 82dp 含鼓包
        val sideMargin: Dp = 16.dp      // 左右内缩
        val cornerRadius: Dp = 28.dp    // 悬浮胶囊圆角
        val iconSize: Dp = 22.dp        // 底栏图标本体，跟设计稿对齐，选中未选同造型
        // 内容底部留白 92dp 不随鼓包变浅而减（Issue #625 量测
        // 定版）：毛玻璃式栏总占用 82dp（底距 12 加鼓包 6 加
        // 栏高 64），92 留 10dp 净空；减到 78 会让四根页末行
        // 钻进毛玻璃栏顶 4dp。实心式占用 70dp，净空 22dp。
        val contentBottomPadding: Dp = 92.dp // 内容底部留白，两式净空见上
        val pillWidth: Dp = 56.dp       // 毛玻璃选中胶囊宽，罩图标+文字（#625 用户新裁决）
        val solidPillWidth: Dp = 56.dp  // 实心选中胶囊宽，两式同值（#625）
        val pillHeight: Dp = 52.dp      // 选中胶囊高，罩图标+标签、不撑满栏高（#625）
        val pillCornerRadius: Dp = 26.dp // 胶囊圆角，取高一半全圆（#625）
        val pillTopInset: Dp = 6.dp     // 胶囊顶距栏顶，上下各留白 6（栏高 64）
        // 底栏组件时长已迁入 Motion 语义令牌（Issue #389），
        // 见 bottomBarPillMs 与 bottomBarPressMs，数值不变。
        const val pressScale: Float = 0.95f    // 按下缩放
        val shadowOffsetY: Dp = 3.dp   // 手工阴影下移，原 6dp（Issue #145）
        val shadowBlur: Dp = 6.dp      // 手工阴影模糊，原 10dp
        const val selectedScale: Float = 1.04f // 选中放大
        const val dragPillScale: Float = 1.05f // 滑动选择拖中胶囊放大上限（#630 保守形变）
        // 中间加号总入口：四 Tab 五槽位，槽宽均分栏宽。椭圆鼓包
        // 两式共用（Issue #625 用户裁决对齐预期效果图，替代
        // #613 的 76x20 鼓包加 40 圆）：鼓包宽 60、高出栏顶
        // 6，加号圆 34 圆心在栏顶下 20（与 Tab 图标行大致
        // 齐平），圆顶低于栏顶 3，圆身基本嵌在栏内。
        val bumpWidth: Dp = 60.dp       // 椭圆鼓包底宽（#625）
        val bumpHeight: Dp = 6.dp       // 鼓包高出栏顶，浅隆起（#625）
        val solidTopCornerRadius: Dp = 20.dp // 实心贴底栏顶边两角圆角
        val addButtonSize: Dp = 34.dp   // 加号圆钮直径（#625 约 34dp 档）
        val addCenterOffset: Dp = 20.dp // 加号圆心距栏顶（#625 取 20）
        val addButtonProtrusion: Dp = (-3).dp // 圆顶高出栏顶为负：低于栏顶 3
        val addTouchSize: Dp = 48.dp    // 加号触摸热区，视觉圆居中不缩
        val addIconSize: Dp = 26.dp     // 加号图标盒，随圆 34 等比
        val addDotSize: Dp = 10.dp      // 待确认粉点直径
        val ringBorderWidth: Dp = 2.dp  // 加号圆钮与粉点描边宽（Issue #485）
        val dotOffset: Dp = 1.dp        // 待确认粉点外探偏移（Issue #485）
        const val slotCount: Int = 5    // 今日/衣橱/加号/搭配/设置
    }

    // ---------- 动效 ----------

    object Motion {
        // 五档是全局首选时长，不是合法数值全集（Issue #385 裁决）：
        // 新增普通动效优先选档；经语义审计登记的组件特定时长
        // （底栏 160、书签 80x2、叠卡结算 180、搜索收放 180、
        // 锁定抽屉移出 160）保留既有数值并在令牌层语义命名，
        // 不为凑五档改观感。不同语义不得仅因数值相同共用同一
        // 常量。框架默认动效单独登记不强替换。全部动画 spec 只经
        // WenwenMotion 映射函数取用，页面不散写时长与曲线。
        // MotionScheme 对接裁决（Issue #389）：五档映射 standard 档位，
        // 页面只走 WenwenMotion 映射函数，不散用 MaterialTheme.motionScheme。
        // durationFast/durationProgress 保留为公共预设，当前生产引用 0，
        // 进度档仅真实进度调用时映射，不为制造引用强改链路。
        const val durationFast: Int = 200       // standard 快速档公共预设
        const val durationFeedback: Int = 240   // 喜欢反馈、今日提示淡入（洗牌结算归 #386 手势常量 180）
        const val durationStandard: Int = 280   // standard 档；页面淡入单一入口（原 ENTER_FADE_MS 已收敛）
        const val durationSwap: Int = 320       // 换一套等待与过渡
        const val durationProgress: Int = 480   // standard 进度档公共预设
        // 语义延迟令牌：MotionScheme 不管卡片入场错开延迟，
        // Issue #348 接搭配五行入场错开淡入。
        const val cardStagger: Int = 40         // 卡片入场错开延迟

        // 组件特定时长（Issue #385 语义裁决，#389 迁入令牌层）：
        // 数值与曲线沿用已验基线，不映射五档、不改手感。
        const val bottomBarPillMs: Int = 160    // 底栏药丸短距离空间滑动，test.33 基线
        const val bottomBarPressMs: Int = 160   // 底栏加号与 Tab 按压反馈，与药丸分名
        const val wardrobeBottomBarAutoHideMs: Int = 220 // 衣橱底栏滑出滑入 easeOutCubic（#627）
        const val wardrobeBottomBarIconMorphMs: Int = 220 // 回顶图标淡入缩放（#627，与滑入分名）
        const val bottomBarPillSettleStiffness: Float = 1000f // 滑动选择松手落定临界阻尼弹簧刚度（#630，参考 kudo）
        const val bookmarkPulseLegMs: Int = 80  // 今日收藏书签脉冲单段，两段各 80
        const val cardSettleMs: Int = 180       // 今日与洗牌叠卡手势结算
        const val shuffleLongPressMs: Int = 520 // 单品条长按锁定触发（Issue #536）
        const val shuffleRingDelayMs: Int = 200 // 长按环形进度起环延迟（Issue #536）
        const val shuffleHeartJumpMs: Int = 220 // 浮岛爱心跳时长（Issue #536）
        const val topNoticeMs: Int = 3000      // 顶部浮层普通/成功停留（#631 对齐 3 秒）
        const val topNoticeErrorMs: Int = 5000 // 顶部浮层错误停留更久不丢（#631 对齐 5 秒）
        const val topNoticeActionMs: Int = 5000 // 带动作浮层停留（撤销/查看，Issue #547）
        const val topNoticePulseMs: Int = 120  // 重复触发脉冲单段（Issue #547）
        const val topNoticePulseScale: Float = 1.04f // 重复触发脉冲峰值（Issue #547）
        const val shufflePressScaleCircle: Float = 0.96f  // 浮岛圆钮按压缩放（Issue #536）
        const val shufflePressScaleCapsule: Float = 0.98f // 试穿胶囊按压缩放（Issue #536）
        const val shuffleHeartJumpPeak: Float = 1.25f     // 爱心跳峰值缩放（Issue #536）
        const val fanLongPressMs: Int = 420    // 搭配扇形菜单长按触发（Issue #534，500 改 420）
        const val fanEnterMs: Int = 220        // 扇形展开 easeOutCubic（Issue #534）
        const val fanExitMs: Int = 180         // 扇形收回（Issue #534）
        // 临界阻尼双弹簧周期秒（Issue #534，用户裁决直接移植 fluxdo
        // _CriticalSpring 积分算法，不用 Compose 弹簧近似）：领先端快、
        // 尾随端慢拉成胶囊，标签药丸独立跟随。
        const val fanLeadResponseSec: Double = 0.13
        const val fanTrailResponseSec: Double = 0.30
        const val fanLabelResponseSec: Double = 0.22
        const val fanIndicatorFadeSec: Double = 0.10 // 高亮胶囊淡入淡出秒
        const val fanLabelFadeSec: Double = 0.09     // 标签药丸淡入淡出秒
        // 搜索头部弹簧（Issue #255 消费）：临界阻尼刚度 500，
        // 周期由 2π/√500 推导，吸附继承松手速度。
        const val searchSpringStiffness: Double = 500.0

        // 普通转场曲线用标准缓出，组件特定曲线逐项登记在本层，
        // 页面不许自创。原 8 个未引用令牌
        // 已按 #389 裁决处置：splashLoop（启动动图由资源自身控制）、
        // sparkleLoop（无星光调用点）、easingSine（生产只用标准缓出）
        // 已从运行时令牌删除，登记见 SPEC-CHANGELOG；手势弹簧归 #386。
        val easingStandard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
        // 扇形展开专用 easeOutCubic（Issue #534），不扩散到普通转场。
        val easingEaseOutCubic: Easing = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)
        // 浮岛按压弹簧回弹（Issue #536）：只动 transform 缩放，
        // 阻尼 0.7 刚度 400 与 expressive 反馈同档分名。
        val springShufflePress: SpringSpec<Float> = SpringSpec(
            dampingRatio = 0.7f,
            stiffness = 400f,
        )
        // expressive 反馈预设：只给锁定/喜欢/确认成功轻弹，
        // Issue #348 接生产，经 WenwenMotion.expressiveFeedbackSpec
        // 与 rememberExpressivePulseScale 取用。峰值只动缩放：
        // 图标类 1.15、整钮确认 1.03，不位移不旋转。
        const val expressivePeakIcon: Float = 1.15f
        const val expressivePeakButton: Float = 1.03f
        val springFeedback: SpringSpec<Float> = SpringSpec(
            dampingRatio = 0.7f,
            stiffness = 400f,
        )
    }

    // Selector 组件几何（Issue #487 第三波，零差异同值承接裸值）
    object Selector {
        val changeLikeTopCornerRadius: Dp = 24.dp
        val changeLikeHeight: Dp = 378.dp
        val changeLikeSize: Dp = 72.dp
        val changeLikeCornerRadius: Dp = 10.dp
        val changeLikeSize48: Dp = 48.dp
        val changeLikeHeight270: Dp = 270.dp
        val changeLikeHeight44: Dp = 44.dp
        val changeLikeWidth: Dp = 36.dp
        val changeLikeCornerRadius2: Dp = 2.dp
        val changeLikeHeightNeg24: Dp = -24.dp
        val changeLikeMaxOf: Dp = 36.dp
        val changeLikeSize12: Dp = 12.dp
        val changeLikeHeight50: Dp = 50.dp
        val lockRowSize: Dp = 40.dp
        val lockRowCornerRadius: Dp = 8.dp
        val lockRowSize26: Dp = 26.dp
        val lockRowSize12: Dp = 12.dp
        val lockRowSize16: Dp = 16.dp
        val lockRowSize6: Dp = 6.dp
        val lockRowHeight: Dp = 32.dp
        val bumpBottomOccupied: Dp = 48.dp
        val bumpSpacedBy: Dp = 9.dp
        val bumpSpacedBy22: Dp = 22.dp
        val selectorCardHeight: Dp = 130.dp
        val selectorCardBorder: Dp = 1.5.dp
        val selectorCardSize: Dp = 56.dp
        val selectorCardSize16: Dp = 16.dp
        val selectorChipHeight: Dp = 32.dp
        val selectorStatusTextMinHeight: Dp = 20.dp
    }

    // Style 组件几何（Issue #487 第三波，零差异同值承接裸值）
    object Style {
        val styleScreenHorizontal: Dp = 13.dp
        val styleScreenSize: Dp = 16.dp
        val styleScreenParentMargin: Dp = 13.dp
        val styleLoadingTop: Dp = 48.dp
        val styleLoadingSize: Dp = 28.dp
        val sectionSpacerSize: Dp = 28.dp
        val sectionSpacerSize33: Dp = 33.dp
        val sectionSpacerSize54: Dp = 54.dp
        val sectionSpacerHeight: Dp = 38.dp
        val styleTagChipHorizontal: Dp = 18.dp
        val swatchColorHeight: Dp = 18.dp
        val categoryRowWidth: Dp = 49.dp
        val categoryRowHeight: Dp = 4.dp
        val categoryRowWidth45: Dp = 45.dp
        val summaryCardHorizontal: Dp = 17.dp
        val summaryCardHeight: Dp = 13.dp
    }

    // Import 组件几何（Issue #488 第三波，零差异同值承接裸值）
    object Import {
        val importScreenSize: Dp = 16.dp
        val importScreenParentMargin: Dp = 10.dp
        val importScreenSize22: Dp = 22.dp
        val importScreenHeight: Dp = 18.dp
        val categoryCardHeight: Dp = 134.dp
        val categoryCardHorizontal: Dp = 15.dp
        val categoryCardHeight44: Dp = 44.dp
        val categoryCardSize: Dp = 40.dp
        val categoryCardSize24: Dp = 24.dp
        val entryCardHeight: Dp = 199.dp
        val entryCardSize: Dp = 58.dp
        val entryCardSize30: Dp = 30.dp
        val entryCardSize16: Dp = 16.dp
        val primaryActionSize: Dp = 18.dp
        val primaryActionVertical: Dp = 28.dp
        val primaryActionHeight: Dp = 18.dp
        val importLightPreviewHeight: Dp = 72.dp
        val importLightPreviewBorder: Dp = 1.5.dp
        val museImportRowSize: Dp = 40.dp
        val museImportRowSize22: Dp = 22.dp
        val museImportRowSize20: Dp = 20.dp
        val museInterruptConfirmDialogCornerRadius: Dp = 18.dp
        val museInterruptConfirmDialogHeight: Dp = 18.dp
        val museSummaryDialogCornerRadius: Dp = 18.dp
        val museSummaryDialogMax: Dp = 180.dp
        val museSummaryDialogHeight: Dp = 18.dp
    }

    // PendingConfirm 组件几何（Issue #488 第三波，零差异同值承接裸值）
    object PendingConfirm {
        val afterBottomOccupied: Dp = 12.dp
        val afterConfirmHorizontalPadding: Dp = 6.dp
        val batchSeasonDialogCornerRadius: Dp = 18.dp
        val batchSeasonDialogHorizontal: Dp = 18.dp
        val batchSeasonDialogMax: Dp = 220.dp
        val batchSeasonDialogHeight: Dp = 18.dp
        val pendingNavTextDp: Dp = 12.dp
        val pendingOverviewRowSize: Dp = 56.dp
        val pendingOverviewRowCornerRadius: Dp = 10.dp
        val pendingOverviewRowSize28: Dp = 28.dp
        val pendingOverviewRowSize24: Dp = 24.dp
        val pendingOverviewRowCornerRadius7: Dp = 7.dp
        val pendingOverviewRowSize18: Dp = 18.dp
        val pendingPhotoZoomCornerRadius: Dp = 18.dp
        val pendingPhotoZoomHeight: Dp = 400.dp
        val pendingPhotoZoomSize: Dp = 72.dp
        val pendingPhotoStripSize: Dp = 56.dp
        val pendingPhotoStripCornerRadius: Dp = 10.dp
        val pendingPhotoStripSize2: Dp = 2.dp
        val pendingPhotoStripSize24: Dp = 24.dp
        val pendingPhotoStripWidth: Dp = 56.dp
        val pendingFormWidth: Dp = 84.dp
        val pendingFormHeight: Dp = 100.dp
        val pendingFormSize: Dp = 56.dp
        val pendingFormHeight48: Dp = 48.dp
        val pendingFormSize18: Dp = 18.dp
    }

    // Capture 组件几何（Issue #488 第三波，零差异同值承接裸值）
    object Capture {
        val contentBottomPadding: Dp = 16.dp
        val spacerHeight13: Dp = 13.dp
        val spacerHeight9: Dp = 9.dp
        val spacerHeight28: Dp = 28.dp
        val latestShotPreviewHeight: Dp = 378.dp
        val latestShotPreviewSize: Dp = 64.dp
        val thumbnailRowHeight: Dp = 80.dp
        val thumbnailRowSize: Dp = 28.dp
        val thumbnailRowSize48: Dp = 48.dp
        val thumbnailRowCornerRadius: Dp = 8.dp
        val thumbnailRowSize40: Dp = 40.dp
        val shutterButtonSize: Dp = 56.dp
        val shutterButtonBorder: Dp = 2.dp
        val shutterButtonSize40: Dp = 40.dp
        val photoCropRotateContentSize: Dp = 48.dp
        val flowPrimaryButtonHeight: Dp = 52.dp
        val flowChipHeight: Dp = 32.dp
    }

    // EditItem 组件几何（Issue #488 第三波，零差异同值承接裸值）
    object EditItem {
        val editItemScreenTop: Dp = 68.dp
        val iconSize22: Dp = 22.dp
        val spacerHeight32: Dp = 32.dp
        val fieldHeight52: Dp = 52.dp
        val iconSize18: Dp = 18.dp
        val sheetVerticalPadding: Dp = 104.dp
        val editHeaderActionHeight: Dp = 48.dp
        val editPhotoCarouselHeight: Dp = 240.dp
        val editPhotoCarouselSize: Dp = 48.dp
        val editPhotoCarouselSize8: Dp = 8.dp
        val editPhotoCarouselSize6: Dp = 6.dp
        val editPhotoStripSize: Dp = 64.dp
        val editPhotoStripSize56: Dp = 56.dp
        val editPhotoStripWidth: Dp = 2.dp
        val editPhotoStripHeight: Dp = 56.dp
        val editPhotoStripSize24: Dp = 24.dp
        val editPhotoStripSize20: Dp = 20.dp
        val editPhotoStripHeight300: Dp = 300.dp
        val editCaptionDialogHeight: Dp = 52.dp
    }

    // Finalize 组件几何（Issue #488 第三波，零差异同值承接裸值）
    object Finalize {
        val titleSpacerHeight: Dp = 20.dp
        val sectionSpacerHeight: Dp = 26.dp
        val photoCardWidth: Dp = 251.dp
        val photoCardHeight: Dp = 408.dp
        val contentStartPadding: Dp = 46.dp
        val dividerSpacerHeight: Dp = 8.dp
        val actionRowHeight: Dp = 28.dp
        val thumbWidth: Dp = 46.dp
        val checkIconSize: Dp = 18.dp
    }

    // FlowEdit 共享组件几何（Issue #488 第三波，FlowEditCommon 与编辑/确认页共用）
    object FlowEdit {
        val scaffoldBottomOccupied: Dp = 16.dp
        val fieldRowHeight: Dp = 52.dp
        val fieldRowIconSize: Dp = 18.dp
    }

    // TagParams 组件几何（Issue #488 第三波，零差异同值承接裸值）
    object TagParams {
        val sectionSpacerSize: Dp = 8.dp
        val sectionIconSize: Dp = 18.dp
        val paramRowSize: Dp = 16.dp
        val paramOptionSheetContentMax: Dp = 420.dp
        val sheetActionBarHeight: Dp = 48.dp
        val optionRowHeight: Dp = 56.dp
        val optionRowSize: Dp = 24.dp
        val optionCheckIconSize: Dp = 16.dp
        val sheetSearchFieldHeight: Dp = 44.dp
        val categorySubcategorySheetContentMax: Dp = 460.dp
    }

    // TryOn 组件几何（Issue #489 第三波，零差异同值承接裸值）
    object TryOn {
        val statusPillWidth: Dp = 7.dp
        val statusPillHeight: Dp = 7.dp
        val primaryButtonMin: Dp = 48.dp
        val healthStepsWidth: Dp = 22.dp
        val healthStepsHeight: Dp = 22.dp
        val pageHorizontalPadding: Dp = 13.dp
        val pageBottomPadding: Dp = 4.dp
        val headerSideMargin: Dp = 13.dp
        val headerIconButtonSize: Dp = 18.dp
        val itemStripHeight: Dp = 160.dp // 四槽卡高：图加部位名一行，吸收删状态行省下的 52dp，人物照高度不变（Issue #684）
        val slotRemoveSize: Dp = 22.dp // 槽卡右上角小叉视觉圆径，热区 44dp（Issue #684）
        val slotCornerRadius: Dp = 16.dp // 槽卡圆角，与 Radius.cardSmall 同值，虚线框绘制取数（Issue #684）
        val maskIconSize: Dp = 56.dp // 生成中蒙版中央图片图标（Issue #654）
        val maskSparkleSize: Dp = 28.dp // 生成中蒙版星光图标（Issue #654）
        val maskBlurRadius: Dp = 24.dp // 大图模糊延展垫底半径（Issue #654）
        val swapButtonHeight: Dp = 48.dp // 换一套全宽次级按钮高（Issue #654）
        val swapBorderWidth: Dp = 1.dp // 换一套按钮描边（Issue #654）
        const val maskBackdropScale: Float = 1.15f // 模糊延展垫底放大防露边（Issue #654）
        const val maskBackdropAlpha: Float = 0.6f // 模糊延展垫底透明度（Issue #654）
        val itemMaskHeight: Dp = 138.dp // 单品条蒙版只罩图片行，部位名不罩（Issue #654/#684）
        val displayBadgeSize: Dp = 32.dp
        val displayIconSize: Dp = 18.dp
        val tryOnItemCellHeight: Dp = 18.dp
        val secondaryEntrySize: Dp = 16.dp
        val fullscreenIconSize: Dp = 18.dp
        val fullscreenSpacerSize: Dp = 4.dp
        val fullscreenActionButtonMin: Dp = 48.dp
        val fullscreenActionButtonSize: Dp = 18.dp
        val fullscreenActionSpacerSize: Dp = 6.dp
        val statusTextLineHeight: TextUnit = 18.sp
        val statusDotSize: Dp = 8.dp
        val statusIconSize: Dp = 18.dp
        val personPhotoPreviewDialogHeight: Dp = 320.dp
        val tryOnConsentContentMax: Dp = 420.dp
    }

    // 试穿生成中粉紫渐变蒙版（Issue #654，页面专属令牌随页面 PR）：
    // 色值取自用户确认效果图采样（亮 #DCB5ED/#F2B4E9 一带、
    // 暗 #866AB4/#C987B0 一带），大图高浓度、单品条约一半浓度
    // 由调用点按 alphaScale 缩放，不编百分比进度。
    object TryOnMask {
        val lightStops: List<Color> = listOf(
            Color(0xFFC4A6F2), Color(0xFFF2A9D8), Color(0xFFFBD3E8),
        )
        val darkStops: List<Color> = listOf(
            Color(0xFF6E5AA8), Color(0xFF9A5FA8), Color(0xFFC47AA6),
        )
        const val displayAlpha: Float = 0.9f // 大图蒙版浓度
        const val itemAlphaScale: Float = 0.45f // 单品条蒙版约一半浓度
        val onMask: Color = Color(0xFFFFFFFF) // 蒙版上白图标与白字，亮暗同值
    }

    // Update 组件几何（Issue #491 第三波 E6，零差异同值承接）
    object Update {
        val notesMaxHeight: Dp = 320.dp // 升级详情正文滚动容器限高
    }
}
