// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.common

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.takeOrElse

/**
 * 页面顶栏标题 —— **全应用唯一的标题入口，保证永远单行**。
 *
 * 为什么需要它：顶栏是「返回键 + 标题 + 若干操作键」的一行，标题能用的宽度不是屏幕宽度，
 * 而是扣掉按钮后的剩余。这个剩余宽度随语言（德/俄语标题比中文长一倍）、字号缩放、按钮数量
 * 变化，写死断点必然在某个组合上失败。失败的表现就是标题折成两行（把整条顶栏撑高、
 * 副标题和其它页对不齐）。
 *
 * 做法：先用 [TextMeasurer] 量一遍自然宽度，放不下就二分收敛字号（下限 [MIN_SCALE] × 基础字号，
 * 且不低于 [MIN_TITLE_SP]），始终 `softWrap = false`、`maxLines = 1`。
 * 缩到下限仍放不下才裁尾巴 —— 宁可字小一点，也不许换行。
 *
 * 字号收敛在 `remember` 里一次算完（不是每帧缩一步），所以不会出现「先大后小跳一下」。
 */
@Composable
fun TopBarTitle(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineMedium,
    color: Color = MaterialTheme.colorScheme.onBackground,
) {
    val measurer = rememberTextMeasurer()
    val baseSize = style.fontSize.takeOrElse { DEFAULT_TITLE_SP }
    BoxWithConstraints(modifier) {
        // 宽度无界（放在 wrapContent 的行里）时没有可收缩的余地，按原样画
        val availPx = if (constraints.hasBoundedWidth) constraints.maxWidth else 0
        val fontSize = remember(text, availPx, style, measurer) {
            fitSingleLine(measurer, text, style, baseSize, availPx)
        }
        Text(
            text = text,
            style = style.copy(
                fontSize = fontSize,
                lineHeight = scaledLineHeight(style, baseSize, fontSize),
            ),
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

/** 允许缩到基础字号的多少倍 —— 再小就失去顶栏标题的分量了。 */
private const val MIN_SCALE = 0.62f

/** 字号地板（sp）。22sp 的 headlineMedium 最多缩到 13.6sp，18sp 的 titleLarge 缩到 12sp。 */
private const val MIN_TITLE_SP = 12f

private val DEFAULT_TITLE_SP = 22.sp

/** 行高跟着字号等比缩放；原文没指定行高就不指定。 */
private fun scaledLineHeight(style: TextStyle, base: TextUnit, size: TextUnit): TextUnit {
    val lh = style.lineHeight
    if (!lh.isSpecified || base.value <= 0f) return TextUnit.Unspecified
    return (lh.value / base.value * size.value).sp
}

/**
 * 单行放得下的最大字号（二分收敛，最多 9 次测量）。
 *
 * 测量时**不加约束**、`softWrap = false`：拿到的是这一句的自然宽度，才能和可用宽度直接比。
 * 若用 `Constraints(maxWidth = avail)` 去量，结果会被截到 avail，永远「放得下」。
 */
private fun fitSingleLine(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    base: TextUnit,
    availPx: Int,
): TextUnit {
    if (availPx <= 0 || text.isEmpty()) return base
    val annotated = AnnotatedString(text)
    fun widthOf(size: TextUnit): Int = measurer.measure(
        text = annotated,
        style = style.copy(fontSize = size, lineHeight = TextUnit.Unspecified),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
    ).size.width

    if (widthOf(base) <= availPx) return base
    val floorSp = (base.value * MIN_SCALE).coerceAtLeast(MIN_TITLE_SP)
    if (widthOf(floorSp.sp) > availPx) return floorSp.sp
    var lo = floorSp
    var hi = base.value
    repeat(8) {
        val mid = (lo + hi) / 2f
        if (widthOf(mid.sp) <= availPx) lo = mid else hi = mid
    }
    return lo.sp
}
