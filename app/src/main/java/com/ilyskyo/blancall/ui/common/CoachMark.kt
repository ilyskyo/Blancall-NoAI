// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.ilyskyo.blancall.ui.theme.AppPrefs
import kotlinx.coroutines.delay
import ui.feice.mochi.navigation.MochiGuideHost
import ui.feice.mochi.navigation.MochiGuideStep
import ui.feice.mochi.navigation.mochiGuideAnchor
import ui.feice.mochi.theme.defaultShapes
import kotlin.math.roundToInt

/**
 * 「使用指引」锚点：把某个组件在**它所在窗口**里的位置记下来，供 [CoachMark] 定位高亮圈。
 *
 * 记录窗口内坐标之外还要记住该窗口的原点在屏幕上的位置：长按菜单里的行属于菜单自己的
 * 弹窗窗口，只拿窗口内坐标会被当成活动窗口坐标，圈会跑到别处。
 */
@Stable
class CoachAnchorState {
    var rect by mutableStateOf(Rect.Zero)
        internal set
    internal var windowOriginOnScreen by mutableStateOf(IntOffset.Zero)
}

/** 把当前组件的窗口矩形写进 [state]。放在要指的那个元素上即可。 */
fun Modifier.coachAnchor(state: CoachAnchorState): Modifier =
    onGloballyPositioned { coordinates ->
        val inWindow = coordinates.positionInWindow()
        state.rect = Rect(inWindow, coordinates.size.toSize())
        val onScreen = coordinates.positionOnScreen()
        state.windowOriginOnScreen = IntOffset(
            (onScreen.x - inWindow.x).roundToInt(),
            (onScreen.y - inWindow.y).roundToInt(),
        )
    }

@Composable
fun rememberCoachAnchor(): CoachAnchorState = remember { CoachAnchorState() }

/** 高亮圈形状：按钮类用圆形，卡片/行类用圆角矩形。 */
enum class CoachShape { Round, Card }

/**
 * 一次性使用指引（CoachMark）。
 *
 * 为什么需要它：本 App 有大量「长按才有」的操作（首页进编辑、列表多选、配置卡菜单、
 * 标题滑动切模式……），而长按没有任何视觉可负担的提示。文字说明只写在帮助页，
 * 而帮助页本身不会被打开 —— 等于这些能力对新用户不存在。
 *
 * 呈现层由 mochi 的 `MochiGuideHost` 提供：聚光灯把目标留亮、其余压暗，旁边一张提示卡
 * （标题 + 说明 + 关闭）。mochi 的锚点只认同一布局树里的控件，而这里的接入点既有主窗口
 * 里的卡片、也有长按菜单（独立弹窗窗口）里的行；所以仍由 [coachAnchor] 负责测量与跨窗口
 * 换算，再在 Dialog 里放一个与目标矩形重合的「虚拟锚点」交给 mochi，外观与交互都走 mochi。
 *
 * 一次性语义：`coachKey` 记在 [AppPrefs.coachSeenFlow] 里，看过即不再出现；
 * 设置页「重新播放使用指引」清空该集合即可全部重来。
 *
 * @param anchor   由 [coachAnchor] 记录的目标位置；[Rect.Zero] 表示尚未布局好（不显示）
 * @param enabled  是否允许出现（例如「提示开关打开时才教长按」）
 */
@Composable
fun CoachMark(
    coachKey: String,
    anchor: CoachAnchorState,
    title: String,
    body: String,
    shape: CoachShape = CoachShape.Round,
    enabled: Boolean = true,
    delayMs: Long = 450L,
) {
    val seen by AppPrefs.coachSeenFlow.collectAsState()
    var armed by remember(coachKey) { mutableStateOf(false) }
    // 延迟一拍再亮：目标刚组合时 rect 还是 Zero，且页面入场动画未结束，立刻盖上去会抖
    LaunchedEffect(coachKey, enabled) {
        if (!enabled || coachKey in seen) return@LaunchedEffect
        delay(delayMs)
        armed = true
    }
    if (!armed || !enabled || coachKey in seen || anchor.rect == Rect.Zero) return

    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    val screenW = with(density) { window.width.toDp() }
    val screenH = with(density) { window.height.toDp() }

    // 覆盖层与活动窗口同坐标系（见下方 Dialog），先把锚点换算到活动窗口坐标系：
    // 主窗口里的锚点（首页卡片、列表首篇等）两者原点相同、差值恒为零；长按菜单里的行落在
    // 菜单自己的弹窗窗口里，要补上「菜单窗口原点 − 活动窗口原点」才不会画到屏幕角上。
    val overlayWindowOrigin = with(LocalView.current) {
        val inWindow = IntArray(2)
        val onScreen = IntArray(2)
        getLocationInWindow(inWindow)
        getLocationOnScreen(onScreen)
        IntOffset(onScreen[0] - inWindow[0], onScreen[1] - inWindow[1])
    }
    val rect = anchor.rect.translate(
        (anchor.windowOriginOnScreen.x - overlayWindowOrigin.x).toFloat(),
        (anchor.windowOriginOnScreen.y - overlayWindowOrigin.y).toFloat(),
    )
    val rectLeft = with(density) { rect.left.toDp() }
    val rectTop = with(density) { rect.top.toDp() }
    val rectW = with(density) { rect.width.toDp() }
    val rectH = with(density) { rect.height.toDp() }

    // 锚点整个滚出窗口（列表已滑走等）时不弹：mochi 会把它夹到边缘，反而指错地方
    if (rectLeft + rectW <= 0.dp || rectTop + rectH <= 0.dp ||
        rectLeft >= screenW || rectTop >= screenH
    ) return

    val dismiss: () -> Unit = { AppPrefs.markCoachSeen(coachKey) }
    val step = MochiGuideStep(anchorKey = coachKey, title = title, message = body)
    // 聚光灯洞形：按钮类用胶囊/圆，卡片类用 16dp 圆角（沿用旧版视觉口径）
    val baseShapes = defaultShapes()
    val shapes = if (shape == CoachShape.Round) baseShapes.copy(medium = baseShapes.full)
    else baseShapes.copy(medium = baseShapes.large)

    // 覆盖层用 Dialog 承载（decorFitsSystemWindows = false）：Popup 是活动窗口的子窗口，
    // 窗口被系统栏缩进 —— 状态栏区域不铺遮罩，弹层内容整体下移一个状态栏高度（真机反馈
    // 「圈没框在目标上」）。Dialog 会显式设置 FLAG_LAYOUT_IN_SCREEN 并清空 fitInsets，
    // 内容原点 = 活动窗口原点，与 [coachAnchor] 记录的窗口坐标一致。
    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        // 关掉系统 dialog 默认的压暗（backgroundDimEnabled），遮罩由 mochi 按传入的
        // scrim 自己画，否则会叠成两层黑。LocalView 是 DialogLayout 内部的 AndroidComposeView，
        // 实现 DialogWindowProvider 的是它的父视图。
        val dialogView = LocalView.current
        SideEffect {
            (dialogView.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        }
        BlancallMochiHost(shapes = shapes) {
            MochiGuideHost(
                step = step,
                onDismiss = dismiss,
                modifier = Modifier.fillMaxSize(),
                // 轻遮罩：聚光灯只把目标留亮，周围压一点点，不至于让页面像弹窗
                scrim = MaterialTheme.colorScheme.scrim.copy(alpha = 0.16f),
            ) {
                val interaction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // mochi 只拦截目标外的点击；洞内落到这里，同样点一下即看过
                        .clickable(interactionSource = interaction, indication = null) { dismiss() }
                ) {
                    // 虚拟锚点：与量到的目标矩形重合，交给 mochi 画聚光灯与提示卡
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                            .size(
                                width = with(density) { rect.width.toDp() },
                                height = with(density) { rect.height.toDp() },
                            )
                            .mochiGuideAnchor(coachKey)
                    )
                }
            }
        }
    }
}
