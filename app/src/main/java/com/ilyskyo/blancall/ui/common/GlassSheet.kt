// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.common

import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import com.ilyskyo.blancall.ui.theme.isBlancallDark
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 底部面板容器（无渐变版）：半透明染色 + 16dp 顶部圆角 + 黑色 32% scrim。
 * 已移除顶部高光 verticalGradient 装饰，回归纯色面板。
 *
 * 面板颜色只来自 containerColor 的染色，不做真实 backdrop 模糊（Compose 的 RenderEffect 只能模糊
 * 自己的图层内容，模糊不到身后那页；要"透过面板看见内容"得用 AndroidView 采样，见 LiquidGlassView）。
 *
 * 形态全局统一（原导出面板定稿后回灌成默认值）：
 * - 顶部圆角 16dp —— iOS sheet 的圆角明显小于 M3 默认 28dp，沿用大圆角一眼就看出是 Android；
 * - 抓手是 36×5 的短横线（[GlassSheetGrabber]），全应用只有这一种，调用方不再自绘；
 * - 默认是「真·高斯模糊」毛玻璃：打开时抓主窗口一帧做整屏模糊（[rememberSnapshotBackdrop]），
 *   抓手与内容各自按屏幕坐标切片贴合，拖动 / 回弹时只画不重抓，背景始终钉在页面上；
 *   浅色白 0.76 / 深色 #1C1C1E 0.78 染色。调用方显式传 containerColor 时沿用调用方底色，不叠玻璃。
 *
 * 替换点：PracticeScreen×3 / PracticeModePickerSheet / ReadingModeScreen 设置面板 等全部弹出面板。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = SmoothRoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
    dragHandle: @Composable (() -> Unit)? = { GlassSheetGrabber() },
    scrimColor: Color = Color.Black.copy(alpha = 0.32f),
    // 可外部持有的 sheetState：调用方需要「程序化收起后再执行动作」时传入。
    // 本组件已经把「先 hide() 播完退场、再通知调用方」做在内部（见 requestDismiss），
    // 外部只需在 wantToDismiss 时把 onDismissRequest 交给我们即可，不必自己再调 hide()。
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    // 面板底色默认沿用面板玻璃染色；分组表单（如 iOS 风格导出面板）需要
    // 「浅一层的面板 + 更亮的行卡片」两档层次，由调用方显式指定整块底色。
    containerColor: Color? = null,
    // 面板内容是否整体可滚。默认 true（短内容面板跟着内容一起滚，小屏也不裁）；
    // 列表型面板（iOS 表单 sheet）要传 false：头部与底部按钮必须钉住，
    // 只有中间的列表自己滚 —— 否则一滑列表整张面板就跟着动，手势跟 iOS 不一样。
    contentScrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = isBlancallDark()
    // 默认走「真·高斯模糊」毛玻璃：抓主窗口一帧整屏模糊，面板整体（抓手 + 内容）按屏幕坐标
    // 切片贴合，遮罩只在面板外压暗页面。染色比下拉菜单略重（浅 0.76 / 深 0.78），因为面板里
    // 有表单正文与输入框，要保证任何页面底色上文字都过 WCAG 4.5:1；快照未就绪 / 失败时
    // 切片先画不透明兜底色，绝不出现半透明漏字。
    // 调用方显式给 containerColor 时（导出 PDF 的实心两档表单、长按三选项的透明面板）
    // 尊重调用方语义，不叠模糊背板。
    val glassEnabled = containerColor == null
    val fallbackColor = if (isDark) Color(0xFF1C1C1E) else Color.White
    val sheetTint = fallbackColor.copy(
        alpha = if (isDark) SHEET_GLASS_TINT_DARK else SHEET_GLASS_TINT_LIGHT
    )
    val backdrop = if (glassEnabled) rememberSnapshotBackdrop(SHEET_GLASS_BLUR) else null

    // ── 退场要真的播 ──
    // 两种关闭：
    // - 面板自己发起（点遮罩、返回、下滑）：requestDismiss 先 hide() 播完 M3 原生退场；
    // - 调用方按钮直接改 flag：外层 AnimatedOverlayPresence 把 LocalOverlayExitRequested
    //   置 true，本组件同样先 hide() 再回执，宿主收到回执才移除子树。
    // 减动效下直接回执，不等一个不会到来的完成信号。
    val scope = rememberCoroutineScope()
    var dismissing by remember { mutableStateOf(false) }
    val externalExit = LocalOverlayExitRequested.current
    val notifyExitFinished = LocalOverlayExitFinished.current
    // 关闭回执：面板是被手势「收走」的，手指需要知道这一下被收到了。
    // 只有用户发起的关闭走这里（点遮罩、按返回、拖到底），
    // 面板内按钮翻 flag 的那条路不经过本函数 —— 也就不会和按钮自己的回执叠成两下。
    val dismissHaptic = rememberHaptic(HapticTier.Toggle)
    val requestDismiss: () -> Unit = {
        if (!dismissing) {
            dismissing = true
            dismissHaptic()
            if (!Motion.exitsAreAnimated) {
                onDismissRequest()
                notifyExitFinished?.invoke()
            } else {
                scope.launch {
                    try {
                        // suspend：动画结束（或被取消）才返回；本版本的 hide() 已不再返回 Deferred，
                        // 不需要也不应该再用 invokeOnCompletion 那套旧写法。
                        sheetState.hide()
                        onDismissRequest()
                        notifyExitFinished?.invoke()
                    } catch (_: CancellationException) {
                        // 退场中途被打断（例如面板又被抓住）→ 放行，允许再次关闭。
                        // 但回执必须照发：不发就等于宿主永远留着这层壳，
                        // 而 Hidden 的 ModalBottomSheet 窗口照样吃触摸 —— 整页会「看得见、点不动」。
                        dismissing = false
                        notifyExitFinished?.invoke()
                    }
                }
            }
        }
    }

    // 外部状态翻转（按钮/成功页/副作用把 flag 置 false）时，由本组件把 M3 的退场播完，
    // 再通知宿主移除子树。不回调 onDismissRequest：调用方的状态已经是 false 了。
    LaunchedEffect(externalExit) {
        if (!externalExit || dismissing) return@LaunchedEffect
        dismissing = true
        if (!Motion.exitsAreAnimated) {
            notifyExitFinished?.invoke()
        } else {
            try {
                sheetState.hide()
                notifyExitFinished?.invoke()
            } catch (_: CancellationException) {
                // 不能等一个被打断的 hide：宿主必须收到回执，否则面板永久留在组合里
                notifyExitFinished?.invoke()
            }
        }
    }

    // 抓手与内容各自画自己那块屏幕切片：两块在屏幕坐标上无缝拼成整张面板（圆角由 Surface 裁剪）。
    // 切片位置在 draw 阶段才读，拖动时只失效绘制、不重组、不重抓快照。
    val glassDragHandle: @Composable (() -> Unit)? = if (glassEnabled && dragHandle != null) {
        {
            val slice = rememberBackdropSliceModifier(backdrop, fallbackColor, sheetTint)
            Box(Modifier.fillMaxWidth().then(slice)) { dragHandle() }
        }
    } else {
        dragHandle
    }

    ModalBottomSheet(
        onDismissRequest = requestDismiss,
        modifier = modifier,
        shape = shape,
        containerColor = containerColor ?: Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = scrimColor,
        dragHandle = glassDragHandle,
        // 直接展开到内容高度；避免部分展开（半屏）时出现大片留白
        sheetState = sheetState,
        content = {
            // wrap 高度 + 可滚动，让面板高度恰好包住内容（不出现大块留白）。
            val scrollState = rememberScrollState()
            val slice = if (glassEnabled) {
                rememberBackdropSliceModifier(backdrop, fallbackColor, sheetTint)
            } else {
                Modifier
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(slice)
                    .then(
                        if (contentScrollable) Modifier.verticalScroll(scrollState) else Modifier
                    ),
                content = content
            )
        }
    )
}

/** 面板毛玻璃：20dp 模糊 + 染色（浅 0.76 白 / 深 0.78 容器色）。 */
private val SHEET_GLASS_BLUR = 20.dp
private const val SHEET_GLASS_TINT_LIGHT = 0.76f
private const val SHEET_GLASS_TINT_DARK = 0.78f

/**
 * 面板顶部抓手：36×5 的短横线，上下留白 6 / 11。
 *
 * 全应用唯一形态（原先各面板自绘 36×4、留白 10 的细条，或干脆不画），
 * 由 [GlassModalBottomSheet] 作为默认 dragHandle 统一供给；不承担读屏语义，关闭仍走下滑 / 遮罩 / 返回。
 */
@Composable
fun GlassSheetGrabber() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
        )
    }
}
