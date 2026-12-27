package com.wenwen.wardrobe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.components.WenwenPrimaryHeader
import com.wenwen.wardrobe.ui.components.WenwenSecondaryHeader
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 一级共享 Header 几何（Issue #401 方案 C）：顶距 8、边距 16、
 * 标题左对齐、副标题一行、总高 64；140% 系统字号随内容长高
 * 推内容不遮挡。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w361dp-h800dp")
class HeaderScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun primaryHeaderGeometry361() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Column(Modifier.fillMaxWidth()) {
                    WenwenPrimaryHeader(
                        title = "今日穿搭",
                        subtitle = "12月21日 星期一",
                        subtitleLeadingDot = true,
                        modifier = Modifier.padding(
                            horizontal = WenwenTokens.Header.sideMargin,
                        ),
                    ) {
                        Box(Modifier.height(48.dp)) { Text("动作") }
                    }
                    Text("内容区")
                }
            }
        }
        val title = composeRule.onNodeWithText("今日穿搭").getBoundsInRoot()
        val subtitle = composeRule.onNodeWithText("12月21日 星期一").getBoundsInRoot()
        val content = composeRule.onNodeWithText("内容区").getBoundsInRoot()
        assertTrue("标题左距 ${title.left} 应约 16dp", title.left in 15.dp..17.dp)
        assertTrue("标题顶距 ${title.top} 应在顶距 8 起内容区内", title.top >= 8.dp)
        assertTrue("副题在标题下", subtitle.top >= title.bottom - 2.dp)
        assertTrue(
            "总高到内容顶 ${content.top} 应约 64dp",
            content.top in 63.dp..65.dp,
        )
        composeRule.onNodeWithText("动作").assertIsDisplayed()
    }

    @Test
    fun primaryHeaderGrowsAt140PercentFontScale() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                CompositionLocalProvider(
                    LocalDensity provides Density(density = 1f, fontScale = 1.4f),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        WenwenPrimaryHeader(
                            title = "我的衣橱",
                            subtitle = "共 54 件",
                            modifier = Modifier.padding(
                                horizontal = WenwenTokens.Header.sideMargin,
                            ),
                        )
                        Text("内容区")
                    }
                }
            }
        }
        val subtitle = composeRule.onNodeWithText("共 54 件").getBoundsInRoot()
        val content = composeRule.onNodeWithText("内容区").getBoundsInRoot()
        assertTrue(
            "140% 字号内容顶 ${content.top} 应在副题底 ${subtitle.bottom} 之下不遮挡",
            content.top >= subtitle.bottom - 1.dp,
        )
        assertTrue("140% 字号 Header 应长高超过 64dp", content.top > 64.dp)
    }

    @Test
    fun secondaryHeaderGeometry361() {
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = WenwenTokens.Spacing.pageMargin),
                ) {
                    WenwenSecondaryHeader(
                        title = "待确认",
                        subtitle = "拿不准才要确认",
                        onBack = {},
                    )
                    Text("内容区")
                }
            }
        }
        val back = composeRule.onNodeWithContentDescription("返回").getBoundsInRoot()
        val title = composeRule.onNodeWithText("待确认").getBoundsInRoot()
        val content = composeRule.onNodeWithText("内容区").getBoundsInRoot()
        assertTrue("返回左距 ${back.left} 应约 16dp", back.left in 15.dp..17.dp)
        val titleCenter = (title.left + title.right) / 2
        assertTrue("标题居中 $titleCenter 应约 180.5dp", titleCenter in 178.dp..183.dp)
        assertTrue(
            "内容顶 ${content.top} 应约 85dp（顶距8+标题行44+副题实测19+后距14，#524 三档副题13/17）",
            content.top in 84.dp..86.dp,
        )
    }

    @Test
    fun primaryTitleTopAnchoredWithAndWithoutSubtitle625() {
        // Issue #625 一级标题统一高度：有副标题与无副标题
        // （搭配页）标题字顶同一高度，总高同为 64，内容起始
        // 不被标题上移影响。
        composeRule.setContent {
            WenwenWardrobeTheme(darkTheme = false) {
                Column(Modifier.fillMaxWidth()) {
                    WenwenPrimaryHeader(
                        title = "今日穿搭",
                        subtitle = "12月21日 星期一",
                        modifier = Modifier.padding(
                            horizontal = WenwenTokens.Header.sideMargin,
                        ),
                    )
                    WenwenPrimaryHeader(
                        title = "搭配",
                        modifier = Modifier.padding(
                            horizontal = WenwenTokens.Header.sideMargin,
                        ),
                    )
                    Text("内容区")
                }
            }
        }
        val withSub = composeRule.onNodeWithText("今日穿搭")
            .getBoundsInRoot()
        val noSub = composeRule.onNodeWithText("搭配")
            .getBoundsInRoot()
        val content = composeRule.onNodeWithText("内容区")
            .getBoundsInRoot()
        // 第二个 Header 紧接第一个 64dp 之下，标题顶差应为 64
        val topDiff = noSub.top - withSub.top
        assertTrue(
            "标题字顶差 $topDiff 应约 64dp（同锚点）",
            topDiff in 63.dp..65.dp,
        )
        assertTrue(
            "两 Header 总高到内容顶 ${content.top} 应约 128dp",
            content.top in 127.dp..129.dp,
        )
    }
}
