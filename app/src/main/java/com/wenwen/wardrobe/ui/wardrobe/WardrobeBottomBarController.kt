/*
 * Copyright (C) 2026 song0333
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.wenwen.wardrobe.ui.wardrobe

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 衣橱底栏控制器（Issue #627 片2）：宿主持有，衣橱页与脚手架
 * 共用同一状态。generation 防 AnimatedContent 出入场双帧与
 * 离页旧回调污染：只有当前代次能喂拖拽、位置、hold 与回顶
 * 动作，旧帧 dispose 只清自己那一代。离开衣橱时状态复位
 * 常态，回页由真实位置重新对齐。
 */
class WardrobeBottomBarController {
    var state by mutableStateOf(WardrobeBottomBarState())
        private set

    private var generation: Int = 0
    private var activeGeneration: Int = -1
    private var scrollToTopAction: (() -> Unit)? = null
    private var positionProvider: (() -> Boolean)? = null

    /** 进入衣橱页领取新代次；不复位状态，离页复位已在上代完成。 */
    fun activate(): Int {
        generation += 1
        activeGeneration = generation
        return generation
    }

    /** 离开衣橱页：只有当前代次能复位，旧帧迟到 dispose 不误清。 */
    fun deactivate(generation: Int) {
        if (generation != activeGeneration) return
        activeGeneration = -1
        scrollToTopAction = null
        positionProvider = null
        state = state.reset()
    }

    private fun isActive(generation: Int): Boolean =
        generation == activeGeneration

    fun onUserDrag(generation: Int, deltaDp: Float) {
        if (!isActive(generation)) return
        state = state.onUserDrag(deltaDp)
    }

    fun onScrollSettled(generation: Int) {
        if (!isActive(generation)) return
        state = state.onScrollSettled()
    }

    fun onPosition(generation: Int, atTop: Boolean) {
        if (!isActive(generation)) return
        state = state.onPosition(atTop)
    }

    /**
     * hold 开关：真实位置优先同步读衣橱页注册的整页位置
     * provider，不读可能滞后的状态缓存。
     */
    fun setHold(
        generation: Int,
        hold: WardrobeBottomBarHold,
        active: Boolean,
    ) {
        if (!isActive(generation)) return
        val atTop = positionProvider?.invoke() ?: state.atTop
        state = state.setHold(hold, active, atTop)
    }

    /** 加号抽屉 hold 由脚手架驱动，代次取当前活跃代次。 */
    fun setDrawerHold(active: Boolean) {
        if (activeGeneration < 0) return
        setHold(activeGeneration, WardrobeBottomBarHold.ADD_DRAWER, active)
    }

    /** 滑动选择拖拽 hold 由脚手架驱动（Issue #630），代次取当前活跃代次。 */
    fun setTabDragHold(active: Boolean) {
        if (activeGeneration < 0) return
        setHold(activeGeneration, WardrobeBottomBarHold.TAB_DRAG, active)
    }

    fun registerPageActions(
        generation: Int,
        scrollToTop: () -> Unit,
        atTopProvider: () -> Boolean,
    ) {
        if (!isActive(generation)) return
        scrollToTopAction = scrollToTop
        positionProvider = atTopProvider
    }

    fun unregisterPageActions(generation: Int) {
        if (!isActive(generation)) return
        scrollToTopAction = null
        positionProvider = null
    }

    /** 点回顶图标：不提前恢复原图标，等真实回顶位置报告。 */
    fun requestBackToTop() {
        if (!state.backToTop) return
        scrollToTopAction?.invoke()
    }

    /** 截图与测试注入初态，生产路径不调用。 */
    fun presetStateForTest(state: WardrobeBottomBarState) {
        this.state = state
    }
}

/** 脚手架把当前衣橱代次传给内容区，缺省 -1 表示未接入。 */
val LocalWardrobeBottomBarGeneration = compositionLocalOf { -1 }
