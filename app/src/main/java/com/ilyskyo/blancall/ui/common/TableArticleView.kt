// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.algorithm.TableCodec
import com.ilyskyo.blancall.algorithm.TableData
import com.ilyskyo.blancall.data.model.Article
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * 取文章的表格模型；tableData 为空、解析失败、或与正文（线性文本）不一致时返回 null。
 * 不一致时回退成普通文本渲染，避免把挖空位置映射到错误的单元格。
 */
fun tableModelOf(article: Article?): TableData? {
    val raw = article?.tableData ?: return null
    if (raw.isBlank()) return null
    val table = TableCodec.decode(raw) ?: return null
    return table.takeIf { TableCodec.linearize(it).text == article.content }
}

/**
 * 表格文章的统一渲染骨架（阅读页 / 导入预览 / 练习页共用）。
 *
 * 列宽按每列最长文本的显示宽度估算（CJK 记 2、其余记 1），夹在 [minColumnDp]..[maxColumnDp] 之间；
 * 总宽不足可用宽度时均摊补满，超出则横向滚动（手机竖屏宽表不挤压字形）。
 * 外框与网格分离：外框只有一圈圆角描边，内部只画「列间竖线 / 行间横线」，
 * 最外圈不描单元格边 —— 否则方角格线会在圆角内再套出一个直角矩形框。
 *
 * 单元格内容由调用方提供 —— 阅读页是纯文字，练习页是带填空控件的富内容。
 * [maxHeight] 非空时表格在框内纵向滚动（外框仍完整闭合，不会下半截断线），
 * 为空时整表铺开，滚动交给外层页面。
 */
@Composable
fun TableArticleGrid(
    table: TableData,
    modifier: Modifier = Modifier,
    headerEmphasis: Boolean = true,
    minColumnDp: Dp = 64.dp,
    maxColumnDp: Dp = 220.dp,
    maxHeight: Dp? = null,
    cell: @Composable (row: Int, col: Int, text: String, isHeader: Boolean) -> Unit,
) {
    val cols = table.colCount
    if (table.rows.isEmpty() || cols == 0) return
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val dividerWidth = 0.5.dp
    val verticalScrollState = rememberScrollState()
    val rowCount = table.rows.size
    val density = LocalDensity.current
    val typography = MaterialTheme.typography.bodyMedium
    val lineHeightPx = remember(density, typography) {
        val lh = typography.lineHeight
        with(density) { (if (lh.isSp && lh.value > 0f) lh.value else 24f).sp.toPx() }.roundToInt()
    }
    val overscanPx = remember(density) { with(density) { 600.dp.roundToPx() } }
    val minRowHeightPx = remember(density) { with(density) { 44.dp.roundToPx() } }
    val rowPaddingPx = remember(density) { with(density) { 16.dp.roundToPx() } }
    // 外层页面滚动（maxHeight == null）时的表格顶边窗口坐标；框内滚动（maxHeight != null）时用按需测得的视口高度。
    var topInWindowPx by remember { mutableIntStateOf(0) }
    var innerViewportPx by remember { mutableIntStateOf(if (maxHeight != null) with(density) { maxHeight.roundToPx() } else 0) }
    val windowInfo = LocalWindowInfo.current
    val bodyModifier = if (maxHeight != null) {
        Modifier
            .heightIn(max = maxHeight)
            .verticalScroll(verticalScrollState)
            .onSizeChanged { innerViewportPx = it.height }
    } else {
        Modifier
    }
    val windowTracker = if (maxHeight == null) {
        Modifier.onGloballyPositioned { coords ->
            val y = coords.positionInWindow().y.roundToInt()
            if (y != topInWindowPx) topInWindowPx = y
        }
    } else {
        Modifier
    }
    SurfaceCard(modifier.then(windowTracker)) {
        // 内容与卡片外框之间留一圈呼吸边距：外框线永远完整干净，不压字、不与格线重叠
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
            val baseWidths = remember(table, minColumnDp, maxColumnDp) {
                columnWidths(table, minColumnDp, maxColumnDp)
            }
            val floors = remember(table, minColumnDp) { readableWidths(table, minColumnDp) }
            // 先尽量把整张表压进可用宽度（手机上三列表格最容易被裁掉最后一列），
            // 压到最小可读宽度还放不下时才横向滚动 —— 这时在表格上方给出滑动提示。
            val widths = fitColumnWidths(baseWidths, floors, maxWidth)
            val total = widths.fold(0.dp) { acc, w -> acc + w }
            val scrollable = total > maxWidth
            // ── 行窗口化：大表只组合视口附近的行，其余行用估高占位撑起滚动长度 ──
            // 行高先按单元格文本估算，真实测量后回填（回填只影响未显示区域的总高，不会跳可视行）。
            val rowHeights = remember(table, widths, density, lineHeightPx) {
                estimateRowHeights(table, widths, density, lineHeightPx, minRowHeightPx, rowPaddingPx)
            }
            var measuredVersion by remember(table, widths) { mutableIntStateOf(0) }
            val visibleRange by remember(table, widths, maxHeight) {
                derivedStateOf {
                    measuredVersion // 实际行高回填后重新计算可见范围
                    val viewStart: Int
                    val viewEnd: Int
                    if (maxHeight != null) {
                        viewStart = verticalScrollState.value
                        viewEnd = verticalScrollState.value + innerViewportPx
                    } else {
                        viewStart = -topInWindowPx
                        viewEnd = -topInWindowPx + windowInfo.containerSize.height
                    }
                    visibleRowRange(rowHeights, rowCount, viewStart - overscanPx, viewEnd + overscanPx)
                }
            }
            Column {
                if (scrollable) {
                    // 滑动提示固定在框内顶部（不随纵向滚动滚走）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        AppIcon(
                            kind = AppIconKind.SwapHoriz,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.table_scroll_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Column(modifier = bodyModifier) {
                    Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        val range = visibleRange
                        val topSpace = if (range.first > 0) sumRowHeights(rowHeights, 0, range.first) else 0
                        val bottomSpace = if (range.last < rowCount - 1) {
                            sumRowHeights(rowHeights, range.last + 1, rowCount)
                        } else 0
                        if (topSpace > 0) {
                            VerticalGap(topSpace)
                        }
                        for (r in range) {
                            val row = table.rows[r]
                            val isHeader = headerEmphasis && r < table.headerRows
                            val isLastRow = r == table.rows.lastIndex
                            Row(
                                modifier = Modifier
                                    .height(IntrinsicSize.Min)
                                    .onGloballyPositioned { coords ->
                                        val measured = coords.size.height
                                        if (measured > 0 && rowHeights[r] != measured) {
                                            rowHeights[r] = measured
                                            measuredVersion++
                                        }
                                    }
                            ) {
                                for (c in 0 until cols) {
                                    val text = row.getOrElse(c) { "" }
                                    // 首列 = 行名（词条 / 物质名）：单独一档底色，与表头一起当阅读锚点；
                                    // 练习页正文行被挖空时，用户靠这一列定位到是哪一行。
                                    val cellBg = when {
                                        isHeader -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
                                        headerEmphasis && c == 0 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)
                                        r % 2 == 0 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
                                        else -> MaterialTheme.colorScheme.surface
                                    }
                                    val isLastCol = c == cols - 1
                                    Box(
                                        modifier = Modifier
                                            .width(widths.getOrElse(c) { minColumnDp })
                                            .fillMaxHeight()
                                            // 统一最小行高：练习页整格被挖空时内容只有一行空位，
                                            // 不设下限会让这一行比别行矮一截，表格看起来参差不齐
                                            .defaultMinSize(minHeight = 44.dp)
                                            // 底/格线/裁剪合并成一个 draw 节点：
                                            // 不再用 clipToBounds（每个单元格一个图层），大表会堆出上万个图层。
                                            .drawWithContent {
                                                drawRect(cellBg)
                                                val w = dividerWidth.toPx()
                                                if (!isLastCol) {
                                                    val x = size.width - w / 2f
                                                    drawLine(
                                                        color = dividerColor,
                                                        start = Offset(x, 0f),
                                                        end = Offset(x, size.height),
                                                        strokeWidth = w,
                                                    )
                                                }
                                                if (!isLastRow) {
                                                    val y = size.height - w / 2f
                                                    drawLine(
                                                        color = dividerColor,
                                                        start = Offset(0f, y),
                                                        end = Offset(size.width, y),
                                                        strokeWidth = w,
                                                    )
                                                }
                                                // 格内填空控件比列宽时裁掉多余部分，绝不画到相邻格上
                                                clipRect(0f, 0f, size.width, size.height) {
                                                    this@drawWithContent.drawContent()
                                                }
                                            }
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        cell(r, c, text, isHeader)
                                    }
                                }
                            }
                        }
                        if (bottomSpace > 0) {
                            VerticalGap(bottomSpace)
                        }
                    }
                }
            }
        }
    }
}

/** 按单元格文本估算初始行高（px）：真实高度在行被组合后由 onGloballyPositioned 回填。 */
private fun estimateRowHeights(
    table: TableData,
    widths: List<Dp>,
    density: Density,
    lineHeightPx: Int,
    minRowHeightPx: Int,
    rowPaddingPx: Int,
): IntArray {
    val cols = table.colCount
    val dpPx = with(density) { 1.dp.toPx() }
    val availPx = FloatArray(cols) { c ->
        with(density) { (widths.getOrElse(c) { 64.dp } - 16.dp).toPx() }.coerceAtLeast(1f)
    }
    val rows = table.rows
    return IntArray(rows.size) { r ->
        val row = rows[r]
        var maxLines = 1
        for (c in 0 until cols) {
            val text = row.getOrElse(c) { "" }
            if (text.isEmpty()) continue
            val lines = ceil(cellTextDp(text) * dpPx / availPx[c]).toInt().coerceAtLeast(1)
            if (lines > maxLines) maxLines = lines
        }
        maxOf(minRowHeightPx, maxLines * lineHeightPx + rowPaddingPx)
    }
}

/** 与 [topPx, bottomPx) 相交的首末行；完全离屏时仍保留相邻一行，避免滚入瞬间空白。 */
private fun visibleRowRange(heights: IntArray, count: Int, topPx: Int, bottomPx: Int): IntRange {
    if (count <= 0) return IntRange.EMPTY
    var y = 0
    var first = -1
    var last = -1
    for (i in 0 until count) {
        val next = y + heights[i]
        if (next > topPx && y < bottomPx) {
            if (first < 0) first = i
            last = i
        } else if (y >= bottomPx && first >= 0) {
            break
        }
        y = next
    }
    if (first >= 0) return first..last
    val total = sumRowHeights(heights, 0, count)
    if (topPx <= 0) return 0..0
    if (topPx >= total) return (count - 1)..(count - 1)
    var acc = 0
    for (i in 0 until count) {
        acc += heights[i]
        if (acc > topPx) return i..i
    }
    return (count - 1)..(count - 1)
}

private fun sumRowHeights(heights: IntArray, fromIndex: Int, toIndex: Int): Int {
    var sum = 0
    for (i in fromIndex until toIndex) sum += heights[i]
    return sum
}

/**
 * 占位留白。Compose 的 Constraints 单边尺寸有上限（约 26 万 px），
 * 长表离屏总高很容易超过（几千行 × 每行上百 px）；拆成多段小块叠加，避免越界崩溃。
 */
@Composable
private fun VerticalGap(heightPx: Int) {
    if (heightPx <= 0) return
    val density = LocalDensity.current
    var remaining = heightPx
    while (remaining > 0) {
        val chunk = remaining.coerceAtMost(MAX_GAP_CHUNK_PX)
        Spacer(Modifier.height(with(density) { chunk.toDp() }))
        remaining -= chunk
    }
}

private const val MAX_GAP_CHUNK_PX = 100_000

/** 只读表格（阅读页 / 导入预览）：表头加粗、正文常规 */
@Composable
fun TableReadOnlyView(
    table: TableData,
    modifier: Modifier = Modifier,
    /** 非空时表格在外框内纵向滚动（外框保持闭合）；空 = 整表铺开交给页面滚动 */
    maxHeight: Dp? = null,
) {
    TableArticleGrid(table = table, modifier = modifier, maxHeight = maxHeight) { _, _, text, isHeader ->
        M3Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
            color = if (isHeader) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * 外框：圆角底色 + 细边线。
 *
 * 不用 `Modifier.clip(shape)` / `Modifier.border(...)`：它们会在整个外框尺寸上创建图层/缓存，
 * 表格很长（上千行）时等于申请几百 MB 的图层位图，打开文章会卡死甚至 `Canvas: trying to draw
 * too large bitmap` 崩溃。这里改用轻量 drawBehind 自绘；内容内缩 8dp 小于圆角半径 12dp，
 * 四角天然落在圆角轮廓内，无需裁切。
 */
@Composable
private fun SurfaceCard(modifier: Modifier, content: @Composable () -> Unit) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val radius = 12.dp.toPx()
                drawRoundRect(
                    color = surfaceColor,
                    topLeft = Offset.Zero,
                    size = size,
                    cornerRadius = CornerRadius(radius, radius),
                )
                val stroke = 1.dp.toPx()
                val inset = stroke / 2f
                drawRoundRect(
                    color = outlineColor,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius((radius - inset).coerceAtLeast(0f)),
                    style = Stroke(width = stroke),
                )
            },
        propagateMinConstraints = true,
    ) {
        content()
    }
}

/**
 * 单元格文本的估算显示宽度（dp，按 15sp 实测字宽校准，覆盖只读 bodyMedium 与挖空编辑 15sp 两档）。
 * 汉字/全角 16dp，大写与数字 9.4dp，小写 8.2dp，空格 4.5dp，其余半角 7dp。
 * 校准偏松而不是偏紧：宁可多给几 dp 留白，也不要把 NaHCO3、CH3COOH 折成两行。
 */
private fun cellTextDp(text: String): Float {
    var w = 0f
    for (ch in text) w += charWidthDp(ch)
    return w
}

private fun charWidthDp(ch: Char): Float = when {
    ch.code > 0xFF -> 16f
    ch in 'A'..'Z' || ch in '0'..'9' -> 9.4f
    ch in 'a'..'z' -> 8.2f
    ch == ' ' -> 4.5f
    else -> 7f
}

/** 格内最长的一段连续 ASCII 串（化学式、英文单词）的估算宽度：这段不该从中间折行 */
private fun longestAsciiRunDp(text: String): Float {
    var best = 0f
    var cur = 0f
    for (ch in text) {
        if (ch.code < 128 && ch != ' ') {
            cur += charWidthDp(ch)
            if (cur > best) best = cur
        } else {
            cur = 0f
        }
    }
    return best
}

/** 单元格左右内边距（8dp × 2）+ 字形余量，统一加在估算宽度上 */
private const val CELL_H_PADDING_DP = 22f

/** 每列宽度 = 该列最长文本估算宽（夹在 min..max）与「最长化学式/单词整串宽」的较大者；过长时换行 */
private fun columnWidths(table: TableData, minColumnDp: Dp, maxColumnDp: Dp): List<Dp> {
    val minText = (minColumnDp.value - CELL_H_PADDING_DP).coerceAtLeast(1f)
    val maxText = (maxColumnDp.value - CELL_H_PADDING_DP).coerceAtLeast(minText)
    return List(table.colCount) { c ->
        var longest = 0f
        var longestWord = 0f
        for (row in table.rows) {
            val cell = row.getOrElse(c) { "" }
            val w = cellTextDp(cell)
            if (w > longest) longest = w
            // 单词宽上限 110dp：个别超长英文整句不至于把整列撑满
            val wd = longestAsciiRunDp(cell).coerceAtMost(110f)
            if (wd > longestWord) longestWord = wd
        }
        val idealText = longest.coerceIn(minText, maxText)
        val textDp = idealText.coerceAtLeast(longestWord)
        (textDp + CELL_H_PADDING_DP).dp
    }
}

/**
 * 每列的「可读保底宽度」：先保证整串最长词不被折行（上限约 8 个半角字符 / 4 个汉字），
 * 再与调用方给的最小列宽取大。压缩时短列卖出完整词宽，长列继续承担压缩。
 */
private fun readableWidths(table: TableData, minColumnDp: Dp): List<Dp> = List(table.colCount) { c ->
    var longest = 0f
    var longestWord = 0f
    for (row in table.rows) {
        val cell = row.getOrElse(c) { "" }
        val w = cellTextDp(cell)
        if (w > longest) longest = w
        val wd = longestAsciiRunDp(cell).coerceAtMost(110f)
        if (wd > longestWord) longestWord = wd
    }
    (longest.coerceIn(1f, 64f).coerceAtLeast(longestWord) + CELL_H_PADDING_DP)
        .coerceAtLeast(minColumnDp.value * 0.85f)
        .dp
}

/**
 * 把理想列宽装进可用宽度。
 *
 * - 装得下：均摊补满卡片宽度（右侧不留突兀空白）；
 * - 需压缩：每列先拿 [floors]（整词可读），剩余宽度按「理想 − 保底」的权重分给需要变宽的列；
 * - 保底都放不下（宽表）：不再把每列硬压成保底，那会把长文本列挤成 3 行一格的竖条 ——
 *   改为按理想宽度（单列封顶 [SCROLL_COL_CAP_DP]）横向滚动，并在表格上方给出滑动提示。
 */
private fun fitColumnWidths(ideal: List<Dp>, floors: List<Dp>, available: Dp): List<Dp> {
    if (ideal.isEmpty()) return ideal
    val total = ideal.fold(0.dp) { acc, w -> acc + w }
    if (total <= available) {
        val extra = (available - total) / ideal.size
        return ideal.map { it + extra }
    }
    val floorTotal = floors.fold(0.dp) { acc, w -> acc + w }
    if (floorTotal >= available) {
        return ideal.map { it.coerceAtMost(SCROLL_COL_CAP_DP) }
    }
    val spare = available.value - floorTotal.value
    val weights = ideal.mapIndexed { i, w -> (w.value - floors[i].value).coerceAtLeast(0f) }
    val weightSum = weights.sum()
    if (weightSum <= 0f) return floors
    return floors.mapIndexed { i, floor -> (floor.value + spare * (weights[i] / weightSum)).dp }
}

/** 横向滚动时单列宽度上限：长备注列不至于占满整屏，短列保持整词可读 */
private val SCROLL_COL_CAP_DP = 140.dp

/** 普通文字单元格（练习页无空单元格时复用） */
@Composable
fun TablePlainCellText(text: String, isHeader: Boolean) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurface,
    )
}
