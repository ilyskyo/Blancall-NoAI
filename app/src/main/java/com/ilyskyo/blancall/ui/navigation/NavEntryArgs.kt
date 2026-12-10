// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.navigation

import androidx.navigation.NavBackStackEntry

/**
 * 类型化的导航参数读取。
 *
 * 目的不是「少写几个字符」，而是让「参数名」只剩 [AppRoutes.Args] 一处来源：
 * `getLong("articleId")` 写错一个字母不会编译失败，只会静默拿到默认值，
 * 页面看起来正常、数据却是空的。用常量 + 固定返回类型的扩展，错误会前移到编译期。
 */

fun NavBackStackEntry.longArg(key: String, default: Long = -1L): Long =
    arguments?.getLong(key) ?: default

fun NavBackStackEntry.intArg(key: String, default: Int = -1): Int =
    arguments?.getInt(key) ?: default

fun NavBackStackEntry.boolArg(key: String, default: Boolean = false): Boolean =
    arguments?.getBoolean(key) ?: default

fun NavBackStackEntry.stringArg(key: String, default: String = ""): String =
    arguments?.getString(key) ?: default
