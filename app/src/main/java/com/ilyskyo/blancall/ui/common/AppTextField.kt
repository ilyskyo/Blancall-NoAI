// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import com.ilyskyo.blancall.ui.theme.isBlancallDark

/**
 * 全 App 描边输入框的统一配色。
 *
 * M3 的 `OutlinedTextField` 在深色下默认是透明底：纯黑页面上只剩一圈细描边，
 * 像画在屏幕上的线框，看不出哪里可以点。这里在深色模式给输入框铺一档 surface
 * （#1C1C1E，与卡片同面）——在纯黑底上立起一层「可填写」的面，描边仍在；
 * 浅色模式保持 M3 原默认（透明底 + 描边）不变。
 *
 * 只覆盖容器底色；聚焦/错误描边、文字、占位、光标色仍走 M3 默认 + 主题色板。
 */
@Composable
fun appOutlinedTextFieldColors(): TextFieldColors {
    if (!isBlancallDark()) return OutlinedTextFieldDefaults.colors()
    val fill = MaterialTheme.colorScheme.surface
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = fill,
        unfocusedContainerColor = fill,
        disabledContainerColor = fill.copy(alpha = 0.38f),
    )
}
