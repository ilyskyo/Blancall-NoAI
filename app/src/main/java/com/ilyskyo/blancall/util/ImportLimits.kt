// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.util

/**
 * 导入大小限制的唯一真相源。
 *
 * 设置页「导入大小限制」开关写 [enabled]；各导入入口只读 [maxFileBytes] /
 * [maxContentChars] / [maxShareChars]，不要再各自写死上限 —— 否则关掉开关后
 * 仍会有一处偷偷截断。
 *
 * 关闭限制后返回 `Long.MAX_VALUE` / `Int.MAX_VALUE`，表示不截断；超大文件仍可能
 * 因内存不足失败，但失败由调用方展示为可读错误，不再静默截断。
 */
object ImportLimits {

    /** 单个文件最大字节数（开启限制时，50 MB） */
    const val MAX_FILE_BYTES = 50L * 1024 * 1024

    /** 单篇正文最大字符数（开启限制时，5 万字） */
    const val MAX_CONTENT_CHARS = 50_000

    /** 分享导入最大字符数（开启限制时，20 万字） */
    const val MAX_SHARE_CHARS = 200_000

    /** 是否启用导入大小限制；由 AppPrefs 在初始化与开关切换时同步 */
    @Volatile
    var enabled: Boolean = true

    /** 当前生效的单文件字节上限 */
    val maxFileBytes: Long
        get() = if (enabled) MAX_FILE_BYTES else Long.MAX_VALUE

    /** 当前生效的单篇正文字符上限 */
    val maxContentChars: Int
        get() = if (enabled) MAX_CONTENT_CHARS else Int.MAX_VALUE

    /** 当前生效的分享导入字符上限 */
    val maxShareChars: Int
        get() = if (enabled) MAX_SHARE_CHARS else Int.MAX_VALUE
}
