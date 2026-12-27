// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 全应用统一空态：柔面圆底图标（可选）+ 主文案 + 说明 + 主/次操作。
 *
 * 设计口径（与全局设计语言对齐）：
 * - 56dp 柔面圆底（surfaceVariant α0.55）+ 26dp 线稿图标，替代各页「一行灰字」或裸图标；
 * - 主文案 titleSmall SemiBold（衬线标题族），说明 bodySmall（α0.85，最多三行居中）；
 * - 主操作统一用 [GlassButton]（玻璃按钮），次操作走 [TextButton]，
 *   不再出现 10dp/12dp/14dp/胶囊四种按钮并存。
 *
 * 用法：放进页面剩余空间的居中容器（`Box(fillMaxSize(), Center)` 或列表空档 item）。
 */
@Composable
fun BlancallEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    icon: AppIconKind? = null,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    kind = icon,
                    modifier = Modifier.size(26.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
            Spacer(Modifier.height(14.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
                maxLines = 3,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            GlassButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (secondaryLabel != null && onSecondary != null) {
            Spacer(Modifier.height(2.dp))
            TextButton(onClick = onSecondary) {
                Text(
                    text = secondaryLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/**
 * 全应用统一页面级加载指示：2dp 细线 + 主色，和首页卡内 spinner 同一语言。
 *
 * 各页原先 20/22/26/28/默认 48dp 并存，粗细 4dp；页面级加载一律走这里，
 * 只有按钮内联 spinner 与图表内嵌动画允许自定尺寸。
 */
@Composable
fun BlancallSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
) {
    CircularProgressIndicator(
        modifier = modifier.size(size),
        color = MaterialTheme.colorScheme.primary,
        strokeWidth = 2.dp,
    )
}
