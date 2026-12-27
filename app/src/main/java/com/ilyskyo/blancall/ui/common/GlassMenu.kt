// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.common

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import com.ilyskyo.blancall.ui.theme.isBlancallDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 毛玻璃下拉菜单容器：把 M3 `DropdownMenu` 当作定位/边界/滚动引擎，
 * 容器色设透明后内部套上 [GlassMenuCard]。
 *
 * 菜单内容的背景是「真·高斯模糊」：DropdownMenu 运行在独立 Popup 窗口里，Compose 的
 * `Modifier.blur` / RenderEffect 只能模糊自己的图层，采不到主窗口的页面（GlassBlur.kt 注释有记录）。
 * Android 12+ 的系统窗口模糊（FLAG_BLUR_BEHIND）会把**整块屏幕**都模糊，不适合小菜单。
 * 因此沿用 [SnapshotBackdrop] 的跨窗口快照方案：抓主窗口一帧 → 降采样 4× → 3 遍盒式模糊（近似高斯）。
 *
 * **打开时序（避免「先实心、展开完才闪成玻璃」）**：
 * 1) `expanded` 变 true 的那一帧先不把 true 交给 DropdownMenu —— 菜单窗口还不出现、缩放动画也不启动；
 * 2) 立即 PixelCopy 抓主窗口并算好整屏模糊背板（约两三帧），就绪后才让 DropdownMenu 展开：
 *    展开动画的第一帧起就是完整毛玻璃，全过程不闪白、不延迟加载；
 * 3) 抓取失败（安全窗口等）或非 Android 平台直接以不透明兜底面打开，绝不卡住菜单；
 * 4) 退场期间保留本次背板（不归还 null），收起动画仍是一致玻璃；下次打开必定重新抓「当下」一帧。
 *
 * 圆角 18.dp，1dp 细描边；不再叠加自定义 AnimatedVisibility（会与内置缩放动画打架并闪跳）。
 *
 * @param expanded 是否展开（false 时不挂载菜单，行为同原 DropdownMenu）
 * @param onDismissRequest 点击菜单外区域时回调（由 DropdownMenu 自动处理，无需调用方写遮罩）
 */
@Composable
fun GlassDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val view = LocalView.current
    val activity = remember(view) { view.context.findHostActivity() }
    val blurPx = with(LocalDensity.current) { MENU_BLUR.toPx() }
    // Idle：从未打开；Preparing：正在抓/算本次背板（窗口不出现）；Ready：可带玻璃打开；Failed：抓取失败，实心兜底直接开
    var phase by remember { mutableStateOf(MenuGlassPhase.Idle) }
    var backdrop by remember { mutableStateOf<SnapshotBackdropState?>(null) }

    LaunchedEffect(expanded) {
        if (!expanded) return@LaunchedEffect
        // 上升沿：每次都重抓一帧，保证背板就是点击当下的页面（不用上次打开时的旧快照）
        phase = MenuGlassPhase.Preparing
        backdrop = null
        val act = activity
        val prepared = if (act != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val captured = captureMainWindowSnapshot(act)
            if (captured != null) {
                try {
                    val loc = IntArray(2)
                    act.window.decorView.getLocationOnScreen(loc)
                    withContext(Dispatchers.Default) {
                        runCatching { blurWholeWindow(captured, BACKDROP_DOWNSCALE, blurPx) }
                            .getOrNull()
                            ?.let {
                                SnapshotBackdropState(
                                    image = it.asImageBitmap(),
                                    downscale = BACKDROP_DOWNSCALE,
                                    originX = loc[0],
                                    originY = loc[1],
                                )
                            }
                    }
                } finally {
                    runCatching { captured.recycle() }
                }
            } else {
                null
            }
        } else {
            null
        }
        backdrop = prepared
        phase = if (prepared != null) MenuGlassPhase.Ready else MenuGlassPhase.Failed
    }

    // 背板没就绪之前不把 expanded 交给 DropdownMenu：不弹空窗口、不播「白底展开」
    val menuExpanded = expanded && (phase == MenuGlassPhase.Ready || phase == MenuGlassPhase.Failed)

    DropdownMenu(
        expanded = menuExpanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = DpOffset(0.dp, 6.dp),
        shape = SmoothRoundedCornerShape(18.dp),
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = null
    ) {
        // 宽度随屏幕自适应：宽屏仅略收窄，手机取约 55% 宽（更贴内容、不再过宽），最大 256dp、最小 200dp
        val density = LocalDensity.current
        val screenW = with(density) {
            androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp()
        }
        val menuWidth = minOf(256.dp, maxOf(200.dp, screenW * 0.55f))
        GlassMenuCard(width = menuWidth, backdrop = backdrop, content = content)
    }
}

private enum class MenuGlassPhase { Idle, Preparing, Ready, Failed }

/** 菜单面板的模糊半径（约 16dp；文献建议 12–24 档）与玻璃染色不透明度。 */
private val MENU_BLUR = 16.dp
private const val MENU_TINT_LIGHT = 0.60f
private const val MENU_TINT_DARK = 0.64f

/**
 * 玻璃外框：整屏模糊背板按屏幕坐标切片贴合（[rememberBackdropSliceModifier]）+ 染色 + 1dp 细描边。
 * 背板为 null（抓取失败 / 平台不支持）时切片只画不透明 baseColor，与旧实心菜单一致，绝不漏字。
 */
@Composable
private fun GlassMenuCard(
    width: Dp,
    backdrop: SnapshotBackdropState?,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = isBlancallDark()
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val baseColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surface
    }
    val shape = SmoothRoundedCornerShape(18.dp)
    val slice = rememberBackdropSliceModifier(
        backdrop = backdrop,
        baseColor = baseColor,
        tintColor = baseColor.copy(alpha = if (isDark) MENU_TINT_DARK else MENU_TINT_LIGHT),
    )
    Box(
        modifier = Modifier
            .width(width)
            .wrapContentHeight()
            .heightIn(max = 420.dp)
            .clip(shape)
            .then(slice)
            .border(1.dp, outlineColor.copy(alpha = 0.55f), shape)
    ) {
        // 菜单内容色：DropdownMenu 容器色是透明，contentColorFor 认不出 → 会落回根默认黑字。
        // 在玻璃面板这一层显式给 onSurface，所有没写 color 的菜单文字在深色下才不会是黑字。
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            // 内容：可滚动，保留竖向留白。
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
                content = content
            )
        }
    }
}

/**
 * 玻璃菜单项：固定 20.dp 图标列 + 12.dp 间隙，所有标签左边缘对齐（无论是否有图标）。
 * 按压 / 悬停时以极淡的 onSurface 底色反馈（无涟漪，符合 App 整体克制语言）。
 *
 * @param enabled false 时不可点击、不显示按压底色（用于只读行，如「当前模式」）。
 */
@Composable
fun GlassMenuItem(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** 传入后该行同时支持长按。用于「先点开菜单、再长按某一行」的隐藏操作（如练习页的提示设置）。 */
    onLongClick: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    // 底色要 tween：改造前 pressed/hovered 是直接换一个 Color ——
    // 菜单项按下去「唰」地出现一层底色、松手「唰」地没了，和同一块玻璃面板上
    // 其它东西的弹簧节奏完全对不上。词表：位移＝弹簧，颜色＝tween。
    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> Color.Transparent
            pressed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
            hovered -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)
            else -> Color.Transparent
        },
        animationSpec = MotionFade.color(MotionFade.pressAlpha),
        label = "menuItemBg"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        enabled = enabled,
                        interactionSource = interaction,
                        indication = null,
                        onLongClick = onLongClick,
                        onClick = onClick
                    )
                } else {
                    Modifier.clickable(
                        enabled = enabled,
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick
                    )
                }
            )
            .background(bg)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Box(
                modifier = Modifier.size(20.dp),
                contentAlignment = Alignment.Center
            ) { leadingIcon() }
            Spacer(Modifier.width(12.dp))
        } else {
            Spacer(Modifier.width(32.dp))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { label() }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/**
 * 玻璃菜单分隔线：0.5dp 细线 + 左右内缩，呼应卡片内分区。
 */
@Composable
fun GlassMenuDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    )
}
