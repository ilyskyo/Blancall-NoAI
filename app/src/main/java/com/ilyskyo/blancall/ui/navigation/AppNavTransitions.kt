// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition

/**
 * 导航转场集合。
 *
 * 页面注册拆到 [AppSecondaryGraph] 后，注册函数需要和 `AppNavigation` 用同一套转场；
 * 用参数对象传过去，避免每个 composable 都写一遍六个参数，也避免两处各造一套转场而漂移。
 * 定义仍留在 `AppNavigation`（转场与底部导航的联动逻辑在那里），这里只负责传递。
 */
internal class AppNavTransitions(
    val enterSlide: AnimatedContentTransitionScope<*>.() -> EnterTransition,
    val exitSlide: AnimatedContentTransitionScope<*>.() -> ExitTransition,
    val popExitSlide: AnimatedContentTransitionScope<*>.() -> ExitTransition,
    val popEnterSlide: AnimatedContentTransitionScope<*>.() -> EnterTransition,
    val popEnterFade: AnimatedContentTransitionScope<*>.() -> EnterTransition,
    val noneTransition: AnimatedContentTransitionScope<*>.() -> EnterTransition,
    val noneExitTransition: AnimatedContentTransitionScope<*>.() -> ExitTransition,
)
