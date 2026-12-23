package com.wenwen.wardrobe.ui.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import com.wenwen.wardrobe.ui.theme.WenwenMotion

/**
 * 衣橱网格到单品详情共享转场（Issue #390）。
 *
 * 只做一条链：衣橱网格卡片图片飞到详情大图。两组共享元素：
 * 外层容器走 sharedBounds（圆角经 OverlayClip 同步、内容按
 * RemeasureToBounds 渐变，网格 Crop 与详情 Fit 两个已定版
 * contentScale 都不改），内层图片走 sharedElement。标题组不做，
 * 字体滑杆拉伸风险不引入。角标、喜欢按钮等叠加元素留在
 * 共享子树之外，随各自页面淡入淡出，不跟着飞。
 *
 * 匹配键含单品 id、来源与组别：同一件衣服在别处出现（今日、
 * 收藏、搭配）没有同键元素，不会错配；bounds 与 image 两组
 * 键不同，不互相抢。来源不是衣橱网格时宿主不传转场上下文，
 * 页面不挂任何共享 modifier，降级为原有淡入或直切。
 *
 * 图片像素连续性靠现有照片缓存，不引入 Coil：网格图是
 * ListItem360x450 档缓存，详情大图 Main1600 档未命中时先用
 * 同哈希列表档缓存图占位（同缓存键同步命中），高清图到达后
 * 同几何直接替换，无 crossfade。缓存未命中时只共享容器，
 * 图片走原占位，不崩不串图。
 *
 * 整段撤回边界：删本文件，移除 WenwenApp 的
 * SharedTransitionLayout 与 AnimatedContent 包装，移除衣橱与
 * 详情两个页面的转场参数和 modifier，恢复单页淡入。
 */

/** 共享元素来源。第一版只有衣橱网格，新增来源先加枚举再挂 modifier。 */
enum class SharedItemOrigin { WARDROBE_GRID }

/** 共享组别：容器与图片分开匹配，互不抢键。 */
enum class SharedItemGroup { BOUNDS, IMAGE }

/** 共享匹配键：单品 id 加来源加组别，同件多处出现不串。 */
data class SharedItemKey(
    val itemId: String,
    val origin: SharedItemOrigin,
    val group: SharedItemGroup,
)

/**
 * 一帧的共享转场上下文：宿主在 AnimatedContent 每帧组装，
 * AnimatedVisibilityScope 只属于当前帧，不缓存不跨页保存。
 * 为空表示本帧不参与共享，页面不挂共享 modifier。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
class WenwenSharedTransition(
    val scope: SharedTransitionScope,
    val animatedScope: AnimatedVisibilityScope,
    val reduceMotion: Boolean,
)

/**
 * 容器组 modifier：加在网格图片容器与详情大图容器上。
 * shape 是本端圆角（网格 cardSmall、详情 cardLarge），转场中
 * Overlay 按两端形状裁剪。上下文为空或 id 为空时不挂，
 * 静态布局与改前一致。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun rememberSharedItemBoundsModifier(
    shared: WenwenSharedTransition?,
    itemId: String?,
    shape: Shape,
): Modifier {
    if (shared == null || itemId.isNullOrBlank()) return Modifier
    val spec = WenwenMotion.sharedTransitionSpec<Float>(shared.reduceMotion)
    return with(shared.scope) {
        Modifier.sharedBounds(
            rememberSharedContentState(
                SharedItemKey(itemId, SharedItemOrigin.WARDROBE_GRID, SharedItemGroup.BOUNDS),
            ),
            shared.animatedScope,
            enter = fadeIn(spec),
            exit = fadeOut(spec),
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            boundsTransform = BoundsTransform { _, _ ->
                WenwenMotion.sharedTransitionSpec<androidx.compose.ui.geometry.Rect>(shared.reduceMotion)
            },
            clipInOverlayDuringTransition = OverlayClip(shape),
            zIndexInOverlay = 0f,
        )
    }
}

/**
 * 图片组 modifier：加在网格图片与详情大图图片上，层级在
 * 容器组之上。enabled 为假时不挂（多图轮播滑到非封面页
 * 返回时降级淡入，不从屏外飞）。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun rememberSharedItemImageModifier(
    shared: WenwenSharedTransition?,
    itemId: String?,
    enabled: Boolean = true,
): Modifier {
    if (shared == null || itemId.isNullOrBlank() || !enabled) return Modifier
    return with(shared.scope) {
        Modifier.sharedElement(
            rememberSharedContentState(
                SharedItemKey(itemId, SharedItemOrigin.WARDROBE_GRID, SharedItemGroup.IMAGE),
            ),
            shared.animatedScope,
            boundsTransform = BoundsTransform { _, _ ->
                WenwenMotion.sharedTransitionSpec<androidx.compose.ui.geometry.Rect>(shared.reduceMotion)
            },
            renderInOverlayDuringTransition = true,
            zIndexInOverlay = 1f,
        )
    }
}
