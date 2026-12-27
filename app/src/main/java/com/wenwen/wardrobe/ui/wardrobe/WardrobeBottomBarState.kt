/*
 * Copyright (C) 2026 song0333
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * 累计位移阈值、方向反转重置、松手清零与 hold 常驻机制参考
 * fluxdo（Lingyan000/fluxdo，GPL-3.0）话题详情底栏；触发口径
 * 按用户 2026-12-27 裁决改：往下查看内容隐藏、往上查看内容
 * 显示并变形回顶图标、回顶恢复，原距顶阈值作废。
 * 来源登记见仓库根 THIRD-PARTY-NOTICES。
 */
package com.wenwen.wardrobe.ui.wardrobe

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wenwen.wardrobe.ui.theme.BottomBarStyle
import com.wenwen.wardrobe.ui.theme.WenwenTokens

/** 累计拖拽阈值（Issue #627）：严格超过 50dp 才切换显隐。 */
const val WARDROBE_BOTTOM_BAR_AUTO_HIDE_THRESHOLD_DP: Float = 50f

/** 底栏常驻锁定来源（Issue #627）：搜索聚焦与加号抽屉互不覆盖。 */
enum class WardrobeBottomBarHold {
    SEARCH,
    ADD_DRAWER,
    /** 底栏滑动选择拖拽中（Issue #630）：拖中常驻不隐藏。 */
    TAB_DRAG,
}

/**
 * 衣橱页底栏显隐与回顶图标纯状态机（Issue #627 片1）。
 *
 * 三态：顶部常态（显示加原图标）、往下查看隐藏、往上查看显示
 * 加回顶图标；回到顶部恢复常态。累计量 [accumulatorDp] 正值是
 * 往下查看内容（手指上滑）的累计位移，负值是往上查看内容
 * （手指下滑）的累计位移，方向反转先重置再累计，松手清零。
 * 本机只接收用户拖拽增量：程序滚动、惯性甩动、锚点恢复不进
 * [onUserDrag]，只经 [onPosition] 报告是否回顶。hold 期间底栏
 * 常驻显示、累计清零且拖拽不累计；最后一个 hold 释放后按
 * 当前真实位置重判，不沿用过期累计量。只作用衣橱页，切 Tab
 * 或离页由宿主 [reset] 恢复常态。
 */
data class WardrobeBottomBarState(
    /** 底栏是否显示（隐藏动画的目标态）。 */
    val visible: Boolean = true,
    /** 衣橱 Tab 是否变形为回顶图标；只在显示且未回顶时为真。 */
    val backToTop: Boolean = false,
    /** 网格是否在顶部（首项偏移为零）。 */
    val atTop: Boolean = true,
    /** 带方向累计位移，单位 dp，正往下查看、负往上查看。 */
    val accumulatorDp: Float = 0f,
    /** 当前常驻锁定来源集合。 */
    val holds: Set<WardrobeBottomBarHold> = emptySet(),
) {
    val held: Boolean get() = holds.isNotEmpty()

    /**
     * 用户拖拽增量，单位 dp，符号同 NestedScroll available.y：
     * 负值往下查看内容、正值往上查看内容。调用方在与搜索胶囊
     * 共用的同一 NestedScrollConnection 内传原始 UserInput
     * 增量，本机只观察不消费，返回值仍只有搜索真实消费量，
     * 同一段手势不双消费。累计严格超过阈值才切换，恰等于
     * 阈值不触发。
     */
    fun onUserDrag(deltaDp: Float): WardrobeBottomBarState {
        if (deltaDp == 0f || !deltaDp.isFinite()) return this
        if (held) return copy(accumulatorDp = 0f)
        val browseDp = -deltaDp
        val base = if (accumulatorDp != 0f &&
            (accumulatorDp > 0f) != (browseDp > 0f)
        ) {
            0f
        } else {
            accumulatorDp
        }
        val accumulated = base + browseDp
        val threshold = WARDROBE_BOTTOM_BAR_AUTO_HIDE_THRESHOLD_DP
        return when {
            accumulated > threshold -> copy(
                visible = false,
                backToTop = false,
                accumulatorDp = 0f,
            )
            accumulated < -threshold -> if (atTop) {
                copy(visible = true, backToTop = false, accumulatorDp = 0f)
            } else {
                copy(visible = true, backToTop = true, accumulatorDp = 0f)
            }
            else -> copy(accumulatorDp = accumulated)
        }
    }

    /** 松手或滚动停稳清零累计，显隐与图标保持。 */
    fun onScrollSettled(): WardrobeBottomBarState =
        if (accumulatorDp == 0f) this else copy(accumulatorDp = 0f)

    /**
     * 真实滚动位置报告，手动、程序回顶与锚点恢复都走这里：
     * 回顶强制显示并恢复原图标；离顶只记位置，不单独改显隐
     * 与图标（变形只由往上查看显示或 hold 重判触发）。
     */
    fun onPosition(atTop: Boolean): WardrobeBottomBarState = when {
        atTop -> copy(
            visible = true,
            backToTop = false,
            atTop = true,
            accumulatorDp = 0f,
        )
        held -> copy(
            visible = true,
            backToTop = true,
            atTop = false,
            accumulatorDp = 0f,
        )
        this.atTop -> copy(atTop = false)
        else -> this
    }

    /**
     * 常驻锁定开关。[atTop] 须是调用方同步读取的整页真实位置
     * （网格回顶且搜索头部展开），不读本机可能滞后的缓存。
     * 任一 hold 打开即常驻显示，图标按真实位置判定（未回顶为
     * 回顶图标、回顶为原图标）；最后一个 hold 释放按真实位置
     * 重判并清零累计。重复开关同一来源不产生副作用。
     */
    fun setHold(
        hold: WardrobeBottomBarHold,
        active: Boolean,
        atTop: Boolean,
    ): WardrobeBottomBarState {
        val nextHolds = if (active) holds + hold else holds - hold
        if (nextHolds == holds) return this
        return copy(
            visible = true,
            backToTop = !atTop,
            atTop = atTop,
            accumulatorDp = 0f,
            holds = nextHolds,
        )
    }

    /** 切 Tab 或离开衣橱页恢复常态，位置由回页后真实位置重判。 */
    fun reset(): WardrobeBottomBarState = WardrobeBottomBarState()
}

/**
 * 底栏隐藏时整体下移距离（Issue #627）：栏体、鼓包、毛玻璃
 * 底距、两式导航栏 inset（毛玻璃 navigationBarsPadding、
 * 实心栏体延伸）与手工阴影余量全部滑出屏外，有字
 * 64dp 栏高与标签随栏一起走。阴影余量取下移加模糊，滑出后
 * 阴影顶边仍在屏外。
 */
fun wardrobeBottomBarHiddenOffset(
    style: BottomBarStyle,
    navigationBarInset: Dp,
): Dp {
    val shadowClearance = WenwenTokens.BottomBar.shadowOffsetY +
        WenwenTokens.BottomBar.shadowBlur
    return WenwenTokens.BottomBar.bumpHeight +
        WenwenTokens.BottomBar.height +
        shadowClearance +
        navigationBarInset.coerceAtLeast(0.dp) +
        when (style) {
            BottomBarStyle.Glass -> WenwenTokens.BottomBar.bottomMargin
            BottomBarStyle.Solid -> 0.dp
        }
}
