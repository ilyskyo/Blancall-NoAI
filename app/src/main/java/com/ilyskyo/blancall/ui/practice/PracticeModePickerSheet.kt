// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.practice

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.ui.common.AppIcon
import com.ilyskyo.blancall.ui.common.AppIconKind
import com.ilyskyo.blancall.ui.common.GlassModalBottomSheet
import com.ilyskyo.blancall.ui.common.HapticTier
import com.ilyskyo.blancall.ui.common.Motion
import com.ilyskyo.blancall.ui.common.MotionFade
import com.ilyskyo.blancall.ui.common.PressTier
import com.ilyskyo.blancall.ui.common.pressFeedback
import com.ilyskyo.blancall.ui.common.rememberHaptic
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import com.ilyskyo.blancall.ui.theme.isBlancallDark
import com.ilyskyo.blancall.ui.viewmodel.BlancallMode
import kotlinx.coroutines.CancellationException

/**
 * 模式选择结果：基础三模式、自定义挖空（导航到配置列表页 custom_cloze_list），
 * 或问答默写（独立页面 qa_dictation，不带 BlancallMode）。
 */
sealed interface PickerSelection {
    data class Base(val mode: BlancallMode) : PickerSelection
    data object Custom : PickerSelection
    /** 问答默写：独立页面，复用自建问答卡的问题与答案 */
    data object QaDictation : PickerSelection
}

/**
 * 全 App 统一的练习模式底部面板。
 *
 * 设计约束（2026-12-27 A 方案定稿）：
 * - 所有入口（首页 / 列表 / 阅读 / 搜索 / 统计 / 标签 / 西哲）与练习页初次选模式、练习中切换模式
 *   共用这一个底部面板，不再按按钮坐标上弹/下弹，也不再用拉伸形变或逐项慢错峰。
 * - 动效走 GlassModalBottomSheet 的官方 M3 位移动画与 0.32 全屏模态遮罩：玻璃、抓手、图标、文字
 *   作为一个刚体一起升降；文字在玻璃滑动期间保持静止。
 * - 选中某一项时：立即给该卡片高亮 + 勾选的确认反馈与一次轻触感，随后整个面板顺势下滑，
 *   等面板退场落到底、窗口撤出组合后才回调 [onModeSelected]，不与页面跳转动画叠着跑。
 * - 减动效（Motion.exitsAreAnimated = false）下不等待 sheetState.hide()，直接撤窗口并执行回调。
 *
 * @param onDismiss 把宿主的显隐状态归位为 false（取消与选中收起都会调用，不在这里做跳转等副作用）。
 * @param onCancel 仅用户主动取消（点遮罩 / 返回键 / 下滑）时触发，例如练习页未选模式就退出。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeModePickerSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onModeSelected: (PickerSelection) -> Unit,
    title: String = stringResource(R.string.pick_practice_mode),
    articleTitle: String? = null,
    footerHint: String? = null,
    currentMode: BlancallMode? = null,
    tableArticle: Boolean = false,
    showCustom: Boolean = true,
    showQa: Boolean = true,
    onCancel: () -> Unit = {},
) {
    var mounted by remember { mutableStateOf(visible) }
    var pendingSelection by remember { mutableStateOf<PickerSelection?>(null) }
    var userDismissed by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val confirmHaptic = rememberHaptic(HapticTier.Confirm)

    val latestVisible by rememberUpdatedState(visible)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnCancel by rememberUpdatedState(onCancel)
    val currentOnModeSelected by rememberUpdatedState(onModeSelected)

    // 用户主动取消（点遮罩 / 返回键 / 下滑手势到底）的唯一出口：只消费一次，立即把 Dialog 窗口撤出组合。
    // 调用方须先确认这不是选中后的程序性收起（pendingSelection == null）。
    val handleUserDismiss: () -> Unit = {
        userDismissed = true
        mounted = false
        currentOnDismiss()
        currentOnCancel()
    }

    // 外部 visible 归位 false 时收起。pendingSelection 在整个下滑期间刻意保持非空：
    // 既让点中的那张卡片在滑走途中保持高亮，也充当锁——即使 M3 在到达 Hidden 时回调
    // onDismissRequest，取消分支也不会误触发 onCancel / 重复执行动作。
    LaunchedEffect(visible) {
        if (visible) {
            if (!mounted) {
                pendingSelection = null
                userDismissed = false
                mounted = true
            }
        } else if (mounted) {
            val selected = pendingSelection
            if (Motion.exitsAreAnimated) {
                try {
                    sheetState.hide()
                } catch (_: CancellationException) {
                    return@LaunchedEffect
                }
            }
            mounted = false
            pendingSelection = null
            userDismissed = false
            if (selected != null) currentOnModeSelected(selected)
        }
    }

    // 兜底：手势直接把面板拖到 Hidden 而 M3 未回调 onDismissRequest 时，也必须把 Dialog 窗口撤掉，
    // 不能留下「看不见却吃掉整页点击」的模态窗口。visible 仍为 true 才说明这次隐藏不是外部主动发起的。
    LaunchedEffect(sheetState) {
        var expandedOnce = false
        snapshotFlow { sheetState.currentValue }.collect { value ->
            when {
                value == SheetValue.Expanded -> expandedOnce = true
                value == SheetValue.Hidden && expandedOnce -> {
                    expandedOnce = false
                    if (latestVisible && mounted && !userDismissed && pendingSelection == null) {
                        handleUserDismiss()
                    }
                }
            }
        }
    }

    if (!mounted) return

    val items = modePickerItems(
        showCustom = showCustom,
        showQa = showQa,
        tableArticle = tableArticle,
    )
    val coreItems = items.filter { it.group == ModePickerGroup.CORE }
    val extendedItems = items.filter { it.group == ModePickerGroup.EXTENDED }

    GlassModalBottomSheet(
        onDismissRequest = {
            if (!userDismissed && pendingSelection == null) handleUserDismiss()
        },
        sheetState = sheetState,
        contentScrollable = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 2.dp, bottom = 24.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!articleTitle.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = articleTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(14.dp))

            ModeCardGroup(
                items = coreItems,
                currentMode = currentMode,
                pendingSelection = pendingSelection,
                onSelect = { selection ->
                    if (pendingSelection == null && !userDismissed) {
                        confirmHaptic()
                        pendingSelection = selection
                        currentOnDismiss()
                    }
                },
            )

            if (coreItems.isNotEmpty() && extendedItems.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
            }

            if (extendedItems.isNotEmpty()) {
                ModeCardGroup(
                    items = extendedItems,
                    currentMode = currentMode,
                    pendingSelection = pendingSelection,
                    onSelect = { selection ->
                        if (pendingSelection == null && !userDismissed) {
                            confirmHaptic()
                            pendingSelection = selection
                            currentOnDismiss()
                        }
                    },
                )
            }

            if (!footerHint.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = footerHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ModeCardGroup(
    items: List<ModePickerItem>,
    currentMode: BlancallMode?,
    pendingSelection: PickerSelection?,
    onSelect: (PickerSelection) -> Unit,
) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            val current = item.enabled && item.selection.let { sel ->
                sel is PickerSelection.Base && sel.mode == currentMode
            }
            val pending = item.enabled && pendingSelection == item.selection
            ModeOptionCard(
                item = item,
                highlighted = current || pending,
                showCheck = current || pending,
                interactionEnabled = pendingSelection == null,
                onClick = { onSelect(item.selection) },
            )
        }
    }
}

@Composable
private fun ModeOptionCard(
    item: ModePickerItem,
    highlighted: Boolean,
    showCheck: Boolean,
    interactionEnabled: Boolean,
    onClick: () -> Unit,
) {
    val isDark = isBlancallDark()
    val primary = MaterialTheme.colorScheme.primary
    // 浅色沿用实色白卡浮在玻璃上（与 ReaderPracticeSheet 一致）；深色用比面板亮一档的容器，
    // 选中时只混入少量主题色并给细描边，不做发光的大色块。
    val baseColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surface
    }
    val highlightColor = primary
        .copy(alpha = if (isDark) 0.16f else 0.09f)
        .compositeOver(baseColor)
    val cardColor by animateColorAsState(
        targetValue = if (highlighted && item.enabled) highlightColor else baseColor,
        animationSpec = MotionFade.color(MotionFade.pressAlpha),
        label = "modeOptionCardColor",
    )
    val borderColor by animateColorAsState(
        targetValue = if (highlighted && item.enabled) {
            primary.copy(alpha = if (isDark) 0.28f else 0.22f)
        } else {
            Color.Transparent
        },
        animationSpec = MotionFade.color(MotionFade.pressAlpha),
        label = "modeOptionCardBorder",
    )
    val cardShape = SmoothRoundedCornerShape(16.dp)
    val iconShape = SmoothRoundedCornerShape(11.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val contentAlpha = if (item.enabled) 1f else 0.38f
    val clickableEnabled = item.enabled && interactionEnabled

    Surface(
        shape = cardShape,
        color = cardColor,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                if (highlighted && item.enabled) selected = true
            }
            .clip(cardShape)
            .pressFeedback(
                interactionSource = interactionSource,
                tier = PressTier.Card,
                enabled = clickableEnabled,
                ringRadius = 16.dp,
                layerShape = cardShape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = clickableEnabled,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(iconShape)
                    .background(
                        if (item.enabled) {
                            primary.copy(alpha = if (isDark) 0.18f else 0.10f)
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                ModeGlyphIcon(
                    glyph = item.glyph,
                    tint = if (item.enabled) {
                        primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    },
                    iconSize = 21.dp,
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(item.labelRes),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(item.hintRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = if (item.enabled) 0.92f else 0.45f
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier.size(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (showCheck) {
                    AppIcon(
                        kind = AppIconKind.Check,
                        tint = primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

// ── 纯数据模型：分组与表格禁用规则供 JVM 单测直接验证 ──

internal enum class ModePickerGroup { CORE, EXTENDED }

internal data class ModePickerItem(
    val selection: PickerSelection,
    val labelRes: Int,
    val hintRes: Int,
    val glyph: ModeGlyph,
    val group: ModePickerGroup,
    val enabled: Boolean,
)

internal fun modePickerItems(
    showCustom: Boolean = true,
    showQa: Boolean = true,
    tableArticle: Boolean = false,
): List<ModePickerItem> = buildList {
    add(
        ModePickerItem(
            selection = PickerSelection.Base(BlancallMode.SENTENCE),
            labelRes = R.string.cloze_mode_sentence,
            hintRes = R.string.mode_hint_sentence,
            glyph = ModeGlyph.SENTENCE,
            group = ModePickerGroup.CORE,
            enabled = true,
        )
    )
    add(
        ModePickerItem(
            selection = PickerSelection.Base(BlancallMode.WORD),
            labelRes = R.string.cloze_mode_word,
            hintRes = R.string.mode_hint_word,
            glyph = ModeGlyph.WORD,
            group = ModePickerGroup.CORE,
            enabled = true,
        )
    )
    add(
        ModePickerItem(
            selection = PickerSelection.Base(BlancallMode.REVERSE),
            labelRes = R.string.cloze_mode_reverse,
            hintRes = R.string.mode_hint_reverse,
            glyph = ModeGlyph.REVERSE,
            group = ModePickerGroup.CORE,
            enabled = !tableArticle,
        )
    )
    if (showQa) {
        add(
            ModePickerItem(
                selection = PickerSelection.QaDictation,
                labelRes = R.string.qa_dictation,
                hintRes = R.string.mode_hint_qa,
                glyph = ModeGlyph.QA,
                group = ModePickerGroup.EXTENDED,
                enabled = !tableArticle,
            )
        )
    }
    if (showCustom) {
        add(
            ModePickerItem(
                selection = PickerSelection.Custom,
                labelRes = R.string.custom_cloze,
                hintRes = R.string.mode_hint_custom,
                glyph = ModeGlyph.CUSTOM,
                group = ModePickerGroup.EXTENDED,
                enabled = true,
            )
        )
    }
}

/** 模式左侧的自绘图形（纯矢量，无 emoji）。问答默写取「灵感星芒」：主四角星芒 + 伴星。 */
internal enum class ModeGlyph { SENTENCE, WORD, REVERSE, QA, CUSTOM }

/** 二次曲线收腰的四角星芒：尖角利落、内弧柔顺，与坐标预览逐点一致。 */
private fun sparklePath(cx: Float, cy: Float, r: Float, waist: Float): Path {
    val c = r * waist
    return Path().apply {
        moveTo(cx, cy - r)
        quadraticTo(cx + c, cy - c, cx + r, cy)
        quadraticTo(cx + c, cy + c, cx, cy + r)
        quadraticTo(cx - c, cy + c, cx - r, cy)
        quadraticTo(cx - c, cy - c, cx, cy - r)
        close()
    }
}

@Composable
internal fun ModeGlyphIcon(glyph: ModeGlyph, tint: Color, iconSize: Dp = 21.dp) {
    Canvas(Modifier.size(iconSize)) {
        // 统一 24 单位设计网格：u 为单格像素宽，所有坐标严格落在与预览一致的网格点上
        val u = size.width / 24f
        val sw = 1.85f * u
        val cap = StrokeCap.Round
        when (glyph) {
            ModeGlyph.SENTENCE -> {
                drawLine(tint, Offset(4.2f * u, 8.2f * u), Offset(19.8f * u, 8.2f * u), sw, cap)
                drawLine(tint, Offset(4.2f * u, 15.8f * u), Offset(9.6f * u, 15.8f * u), sw, cap)
                drawLine(tint, Offset(14.4f * u, 15.8f * u), Offset(19.8f * u, 15.8f * u), sw, cap)
            }
            ModeGlyph.WORD -> {
                drawLine(tint, Offset(3.4f * u, 12f * u), Offset(6.6f * u, 12f * u), sw, cap)
                drawLine(tint, Offset(17.4f * u, 12f * u), Offset(20.6f * u, 12f * u), sw, cap)
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(8.8f * u, 7.2f * u),
                    size = Size(6.4f * u, 9.6f * u),
                    cornerRadius = CornerRadius(2f * u),
                    style = Stroke(width = sw),
                )
            }
            // 反向默写：上下双向平行箭头。先画箭杆，再画单条连续圆角折线帽头，顶点不叠双圆帽
            ModeGlyph.REVERSE -> {
                drawLine(tint, Offset(19.2f * u, 8.2f * u), Offset(4.8f * u, 8.2f * u), sw, cap)
                drawLine(tint, Offset(19.2f * u, 15.8f * u), Offset(4.8f * u, 15.8f * u), sw, cap)
                val heads = Path().apply {
                    moveTo(8.4f * u, 5.2f * u)
                    lineTo(4.8f * u, 8.2f * u)
                    lineTo(8.4f * u, 11.2f * u)
                    moveTo(15.6f * u, 12.8f * u)
                    lineTo(19.2f * u, 15.8f * u)
                    lineTo(15.6f * u, 18.8f * u)
                }
                drawPath(heads, color = tint, style = Stroke(width = sw, cap = cap, join = StrokeJoin.Round))
            }
            // 问答默写：灵感星芒（实芯四角星芒，非描边收藏星，不含问号与灯泡）
            ModeGlyph.QA -> {
                drawPath(
                    sparklePath(cx = 10.32f * u, cy = 13.44f * u, r = 7.44f * u, waist = 0.16f),
                    color = tint,
                )
                drawPath(
                    sparklePath(cx = 17.76f * u, cy = 6.72f * u, r = 3.72f * u, waist = 0.19f),
                    color = tint,
                )
            }
            ModeGlyph.CUSTOM -> {
                val trackSw = 1.65f * u
                drawLine(tint, Offset(3.5f * u, 8.3f * u), Offset(20.5f * u, 8.3f * u), trackSw, cap)
                drawCircle(tint, radius = 2.25f * u, center = Offset(15.4f * u, 8.3f * u))
                drawLine(tint, Offset(3.5f * u, 15.7f * u), Offset(20.5f * u, 15.7f * u), trackSw, cap)
                drawCircle(tint, radius = 2.25f * u, center = Offset(8.6f * u, 15.7f * u))
            }
        }
    }
}
