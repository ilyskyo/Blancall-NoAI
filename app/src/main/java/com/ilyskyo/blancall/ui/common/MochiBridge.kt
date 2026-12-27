// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import com.ilyskyo.blancall.ui.theme.isBlancallDark
import ui.feice.mochi.theme.MochiColorScheme
import ui.feice.mochi.theme.MochiHostTheme
import ui.feice.mochi.theme.MochiShapes
import ui.feice.mochi.theme.MochiTextStyles
import ui.feice.mochi.theme.defaultShapes
import ui.feice.mochi.theme.defaultTextStyles

/**
 * 把 Blancall 的 MaterialTheme 映射成 mochi 的宿主主题。
 *
 * mochi 只是增强件（触感、滚轮选择器、引导），不接管全局主题：
 * 这里只给用到 mochi 组件的那一小块子树喂色板与字体，色板逐项取自当前
 * MaterialTheme（含米黄底 / 纯黑深色 / 动态取色 / 强调色），所以 mochi 组件
 * 在任何外观设置下都与周围界面同色；字阶沿用 mochi 默认字号，只把字体族
 * 换成界面字体（用户选霞鹜文楷时滚轮数字也跟着换）。
 */
@Composable
fun BlancallMochiHost(
    shapes: MochiShapes = defaultShapes(),
    content: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val dark = isBlancallDark()
    val family = MaterialTheme.typography.bodyLarge.fontFamily
    val scheme = remember(c, dark) {
        MochiColorScheme(
            isDark = dark,
            primary = c.primary,
            onPrimary = c.onPrimary,
            primaryContainer = c.primaryContainer,
            onPrimaryContainer = c.onPrimaryContainer,
            inversePrimary = c.inversePrimary,
            secondary = c.secondary,
            onSecondary = c.onSecondary,
            secondaryContainer = c.secondaryContainer,
            onSecondaryContainer = c.onSecondaryContainer,
            tertiary = c.tertiary,
            onTertiary = c.onTertiary,
            tertiaryContainer = c.tertiaryContainer,
            onTertiaryContainer = c.onTertiaryContainer,
            background = c.background,
            onBackground = c.onBackground,
            surface = c.surface,
            onSurface = c.onSurface,
            surfaceVariant = c.surfaceVariant,
            onSurfaceVariant = c.onSurfaceVariant,
            surfaceTint = c.surfaceTint,
            inverseSurface = c.inverseSurface,
            inverseOnSurface = c.inverseOnSurface,
            error = c.error,
            onError = c.onError,
            errorContainer = c.errorContainer,
            onErrorContainer = c.onErrorContainer,
            outline = c.outline,
            outlineVariant = c.outlineVariant,
            scrim = c.scrim,
            // 本项目不用 mochi 阴影（MochiShadows.None），这里给个中性黑即可
            shadow = Color.Black,
            surfaceBright = c.surfaceBright,
            surfaceDim = c.surfaceDim,
            surfaceContainerLowest = c.surfaceContainerLowest,
            surfaceContainerLow = c.surfaceContainerLow,
            surfaceContainer = c.surfaceContainer,
            surfaceContainerHigh = c.surfaceContainerHigh,
            surfaceContainerHighest = c.surfaceContainerHighest,
        )
    }
    val textStyles = remember(family) { defaultTextStyles().withFontFamily(family) }
    MochiHostTheme(
        colors = scheme,
        textStyles = textStyles,
        shapes = shapes,
        content = content,
    )
}

private fun MochiTextStyles.withFontFamily(family: FontFamily?): MochiTextStyles {
    if (family == null) return this
    fun TextStyle.f(): TextStyle = copy(fontFamily = family)
    return copy(
        displayLarge = displayLarge.f(),
        displayMedium = displayMedium.f(),
        displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(),
        headlineMedium = headlineMedium.f(),
        headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(),
        titleMedium = titleMedium.f(),
        titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(),
        bodyMedium = bodyMedium.f(),
        bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(),
        labelMedium = labelMedium.f(),
        labelSmall = labelSmall.f(),
        largeTitle = largeTitle.f(),
        navTitle = navTitle.f(),
        body = body.f(),
        subhead = subhead.f(),
        footnote = footnote.f(),
    )
}
