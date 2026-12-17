package com.wenwen.wardrobe

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.theme.LocalWenwenColors
import com.wenwen.wardrobe.ui.theme.WenwenTokens
import com.wenwen.wardrobe.ui.theme.WenwenWardrobeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WenwenWardrobeTheme { WenwenApp() } }
    }
}

private data class Tab(val label: String, val icon: ImageVector, val headline: String, val hint: String)

private val tabs = listOf(
    Tab("今日", Icons.Filled.CalendarMonth, "今日搭配", "骨架页，后续按基准图逐屏实现"),
    Tab("衣橱", Icons.Filled.Checkroom, "我的衣橱", "骨架页，后续按基准图逐屏实现"),
    Tab("搭配", Icons.Filled.AutoAwesome, "搭配", "骨架页，后续按基准图逐屏实现"),
)

@Composable
fun WenwenApp() {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val colors = LocalWenwenColors.current
    Scaffold(
        containerColor = colors.pageBackground,
        bottomBar = {
            // D2 毛玻璃悬浮胶囊定版：栏高 64dp、底距 12dp、总占用 76dp。
            // 半透明底透出滚动内容；Android 13 起可用原生模糊，低性能场景降级为半透明实色，视觉一致。
            Row(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(
                        start = WenwenTokens.BottomBar.sideMargin,
                        end = WenwenTokens.BottomBar.sideMargin,
                        bottom = WenwenTokens.BottomBar.bottomMargin,
                    )
                    .fillMaxWidth()
                    .height(WenwenTokens.BottomBar.height)
                    .shadow(12.dp, RoundedCornerShape(WenwenTokens.BottomBar.cornerRadius))
                    .clip(RoundedCornerShape(WenwenTokens.BottomBar.cornerRadius))
                    .background(colors.bottomBarGlass)
                    .border(1.dp, colors.bottomBarBorder, RoundedCornerShape(WenwenTokens.BottomBar.cornerRadius)),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, tab ->
                    val isSelected = selected == index
                    Column(
                        modifier = Modifier
                            .width(88.dp)
                            .height(WenwenTokens.BottomBar.height)
                            .clickable { selected = index }
                            .semantics { contentDescription = tab.label },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            tab.icon,
                            contentDescription = null,
                            tint = if (isSelected) colors.textPrimary else colors.bottomBarUnselected,
                            modifier = Modifier.size(WenwenTokens.BottomBar.iconSize),
                        )
                        Text(
                            tab.label,
                            style = WenwenTokens.Typography.label.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            ),
                            color = if (isSelected) colors.textPrimary else colors.bottomBarUnselected,
                        )
                        Spacer(Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .width(WenwenTokens.BottomBar.indicatorWidth)
                                .height(WenwenTokens.BottomBar.indicatorHeight)
                                .clip(RoundedCornerShape(50))
                                .background(if (isSelected) colors.accentPink else colors.bottomBarGlass.copy(alpha = 0f)),
                        )
                    }
                }
            }
        },
    ) { padding ->
        val tab = tabs[selected]
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = WenwenTokens.Spacing.pageMargin).padding(top = WenwenTokens.Spacing.pageMargin, bottom = WenwenTokens.BottomBar.contentBottomPadding),
            verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.sectionGap),
        ) {
            Text(tab.headline, style = WenwenTokens.Typography.titleLarge, color = colors.textPrimary)
            Box(
                modifier = Modifier.fillMaxWidth().height(420.dp)
                    .clip(WenwenTokens.Radius.cardLarge)
                    .background(colors.surface)
                    .semantics { contentDescription = tab.headline + "骨架占位" },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(WenwenTokens.Spacing.cardGap)) {
                    Icon(tab.icon, contentDescription = null, tint = colors.accentPink, modifier = Modifier.size(48.dp))
                    Text(tab.hint, style = WenwenTokens.Typography.caption, color = colors.textSecondary)
                }
            }
        }
    }
}

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun WenwenAppLightPreview() { WenwenWardrobeTheme(darkTheme = false) { WenwenApp() } }

@Preview(widthDp = 361, heightDp = 800, showBackground = true)
@Composable
private fun WenwenAppDarkPreview() { WenwenWardrobeTheme(darkTheme = true) { WenwenApp() } }
