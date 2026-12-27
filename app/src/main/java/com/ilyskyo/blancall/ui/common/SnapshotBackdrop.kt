// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 跨窗口「真·高斯模糊背板」：给底部面板等独立窗口（Dialog / Popup）提供屏幕对齐的毛玻璃背景。
 *
 * 为什么必须走 PixelCopy：ModalBottomSheet 与 DropdownMenu 都跑在各自的窗口里，Compose 的
 * `Modifier.blur` / RenderEffect 只能模糊本层内容，摸不到主窗口的页面；系统 FLAG_BLUR_BEHIND
 * 又是整屏模糊（连状态栏、导航栏都糊），不适合局部面板。所以这里抓主窗口一帧，模糊后作为贴图。
 *
 * 性能取舍（拖动也要跟手）：
 * - 模糊只在面板打开时做一次（后台线程、降采样 4×、3 遍滑动窗口盒式模糊 ≈ 高斯，O(像素)），
 *   整屏 1080×2340 降到 270×585 后计算量约为原来的 1/16；
 * - 拖动 / 回弹时不重抓快照、不重算模糊、不重组：面板位置每帧变化只写一个位置状态，
 *   在 draw 阶段按屏幕坐标从模糊位图里裁出对应区域贴上去（GPU 纹理绘制，无分配）；
 * - 快照未就绪或抓取失败（安全窗口 / 低内存）时自动退回实心底色，绝不半透明漏字。
 *
 * 与下拉菜单（GlassMenu.kt）同一套思路，但这里预模糊的是「整屏」，切片可以随面板
 * 上下滑动实时对齐到屏幕同一位置，因此拖动时玻璃背后的内容跟页面钉在一起。
 */

/** 模糊背板的降采样倍数：16dp 模糊在 1/4 尺度下半径约 11px，升采样后过渡更柔和。 */
internal const val BACKDROP_DOWNSCALE = 4

/** 整屏模糊结果（屏幕对齐）；[originX]/[originY] 是主窗口快照左上角的屏幕坐标。 */
@Stable
internal class SnapshotBackdropState(
    val image: ImageBitmap,
    val downscale: Int,
    val originX: Int,
    val originY: Int,
)

/**
 * 在底部面板打开期间抓取主窗口快照并完成整屏模糊。
 *
 * 面板关闭 → 从组合树移除 → 下次打开重新抓一帧（页面可能已经变了）；
 * 旋转 / 配置变化 → key 变化重抓。抓取失败或 Android 7.x 以下返回 null（调用方走实心底）。
 */
@Composable
internal fun rememberSnapshotBackdrop(blurRadius: Dp): SnapshotBackdropState? {
    val view = LocalView.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val blurPx = with(density) { blurRadius.toPx() }
    val activity = remember(view) { view.context.findHostActivity() }
    var state by remember { mutableStateOf<SnapshotBackdropState?>(null) }

    LaunchedEffect(activity, configuration, blurPx) {
        val act = activity ?: return@LaunchedEffect
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@LaunchedEffect
        state = null
        val captured = captureMainWindowSnapshot(act) ?: return@LaunchedEffect
        val loc = IntArray(2)
        act.window.decorView.getLocationOnScreen(loc)
        val prepared = withContext(Dispatchers.Default) {
            runCatching {
                blurWholeWindow(captured, BACKDROP_DOWNSCALE, blurPx)
            }.getOrNull().also { runCatching { captured.recycle() } }
        }
        if (prepared != null) {
            state = SnapshotBackdropState(
                image = prepared.asImageBitmap(),
                downscale = BACKDROP_DOWNSCALE,
                originX = loc[0],
                originY = loc[1],
            )
        }
    }
    return state
}

/**
 * 毛玻璃切片修饰符：把 [backdrop] 中与当前 composable 屏幕矩形对应的部分画在身后，
 * 再叠 [baseColor] 兜底 + [tintColor] 染色。必须放在面板内容/抓手的根节点上，
 * 且由整块面板的各个切片在屏幕坐标上无缝拼合（各自对齐屏幕，不随面板滑动而漂移）。
 *
 * 位置在 layout 阶段写入、只在 draw 阶段读取：面板拖动由 AnchoredDraggable 的 layout
 * 节点重新 place，位置状态随之变化只失效绘制，不触发重组。
 */
@Composable
internal fun rememberBackdropSliceModifier(
    backdrop: SnapshotBackdropState?,
    baseColor: Color,
    tintColor: Color,
    // 模糊后有损饱和，默认轻微回补 1.22；对话框这类文字密集面板传 1.0（不放大背后色块），
    // 否则高饱和按钮（选中态蓝条）会被再提饱和、模糊后在面板里显脏。
    boostSaturation: Float = 1.22f,
): Modifier {
    val view = LocalView.current
    val slicePosition = remember { mutableStateOf(IntOffset.Zero) }
    // 复用数组：拖动时每帧都要现取窗口原点，避免逐帧分配
    val rootLoc = remember { IntArray(2) }
    val saturation = remember(boostSaturation) {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(boostSaturation) })
    }

    return Modifier
        .onGloballyPositioned { coords ->
            // 本窗口原点必须在这里现取：Dialog 窗口在首次组合时还没定位（remember 缓存会拿到错误原点，
            // 例如居中对话框被记成 (540,1176) 而不是真实的 (100,835)），换算出的屏幕位置就会错位。
            view.rootView.getLocationOnScreen(rootLoc)
            val p = IntOffset(rootLoc[0], rootLoc[1]) + coords.positionInWindow().round()
            if (slicePosition.value != p) slicePosition.value = p
        }
        .drawBehind {
            val origin = slicePosition.value
            clipRect(0f, 0f, size.width, size.height) {
                // 兜底不透明底：快照未就绪 / 失败 / 越界区域保持原纯色面板外观
                drawRect(baseColor, size = size)
                val bd = backdrop
                if (bd != null) {
                    val f = bd.downscale
                    val w = size.width
                    val h = size.height
                    // 切片屏幕矩形 → 模糊位图坐标（1/f 像素）
                    val bx0 = (origin.x - bd.originX) / f.toFloat()
                    val by0 = (origin.y - bd.originY) / f.toFloat()
                    val bx1 = bx0 + w / f
                    val by1 = by0 + h / f
                    val ix0 = maxOf(0, floor(bx0).toInt())
                    val iy0 = maxOf(0, floor(by0).toInt())
                    val ix1 = minOf(bd.image.width, ceil(bx1).toInt())
                    val iy1 = minOf(bd.image.height, ceil(by1).toInt())
                    if (ix1 > ix0 && iy1 > iy0) {
                        // 源像素顶点按 1/f 放回屏幕坐标：不足 1 个模糊像素的偏移用 dstOffset 补，
                        // 保证面板拖动时背景紧跟（误差 ≤ 0.5px），而不是每 4px 跳一格。
                        drawImage(
                            image = bd.image,
                            srcOffset = IntOffset(ix0, iy0),
                            srcSize = IntSize(ix1 - ix0, iy1 - iy0),
                            dstOffset = IntOffset(
                                ((ix0 - bx0) * f).roundToInt(),
                                ((iy0 - by0) * f).roundToInt(),
                            ),
                            dstSize = IntSize(
                                (ix1 - ix0) * f,
                                (iy1 - iy0) * f,
                            ),
                            filterQuality = FilterQuality.Low,
                            colorFilter = saturation,
                        )
                    }
                }
                // 染色层：模糊之上盖一层半透明主题底，保住文字对比；模糊缺席时即纯色底
                drawRect(tintColor, size = size)
            }
        }
}

internal tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

/** 抓取 Activity 主窗口当前帧（只含主窗口，不含其上的面板 / 弹窗窗口）。 */
internal suspend fun captureMainWindowSnapshot(activity: Activity): Bitmap? =
    suspendCancellableCoroutine { cont ->
        val window = activity.window
        val decor = window.decorView
        val w = decor.width
        val h = decor.height
        if (w <= 0 || h <= 0) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        val bitmap = runCatching {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }.getOrNull()
        if (bitmap == null) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        val handler = Handler(Looper.getMainLooper())
        val requested = runCatching {
            PixelCopy.request(window, bitmap, { result ->
                if (cont.isActive) {
                    if (result == PixelCopy.SUCCESS) {
                        cont.resume(bitmap)
                    } else {
                        runCatching { bitmap.recycle() }
                        cont.resume(null)
                    }
                } else {
                    runCatching { bitmap.recycle() }
                }
            }, handler)
        }.isSuccess
        if (!requested) {
            runCatching { bitmap.recycle() }
            cont.resume(null)
        }
    }

/**
 * 整屏快照 → 降采样 → 3 遍盒式模糊（近似高斯）。返回与 [source] 生命周期独立的位图。
 * 半径按 [blurRadiusPx]（原始像素）折算到降采样尺度。
 */
internal fun blurWholeWindow(source: Bitmap, downscale: Int, blurRadiusPx: Float): Bitmap? {
    val sw = (source.width / downscale).coerceAtLeast(8)
    val sh = (source.height / downscale).coerceAtLeast(8)
    val small = runCatching { Bitmap.createScaledBitmap(source, sw, sh, true) }.getOrNull()
        ?: return null
    try {
        val pixels = IntArray(sw * sh)
        small.getPixels(pixels, 0, sw, 0, 0, sw, sh)
        val radius = (blurRadiusPx / downscale).roundToInt().coerceIn(1, 32)
        val blurred = boxBlur3Pass(pixels, sw, sh, radius)
        val out = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
        out.setPixels(blurred, 0, sw, 0, 0, sw, sh)
        return out
    } catch (_: Exception) {
        return null
    } finally {
        runCatching { small.recycle() }
    }
}

/** 3 遍盒式模糊（横一遍 + 竖一遍算一遍），滑动窗口每像素 O(1)。 */
private fun boxBlur3Pass(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
    val tmp = IntArray(w * h)
    var a = src
    repeat(3) {
        boxBlurHorizontal(a, tmp, w, h, radius)
        boxBlurVertical(tmp, a, w, h, radius)
    }
    return a
}

private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val window = r * 2 + 1
    val lastX = w - 1
    for (y in 0 until h) {
        val row = y * w
        var sa = 0
        var sr = 0
        var sg = 0
        var sb = 0
        for (dx in -r..r) {
            val c = src[row + dx.coerceIn(0, lastX)]
            sa += c ushr 24
            sr += (c shr 16) and 0xFF
            sg += (c shr 8) and 0xFF
            sb += c and 0xFF
        }
        for (x in 0 until w) {
            dst[row + x] = ((sa / window) shl 24) or ((sr / window) shl 16) or
                ((sg / window) shl 8) or (sb / window)
            val out = src[row + (x - r).coerceIn(0, lastX)]
            val inn = src[row + (x + r + 1).coerceIn(0, lastX)]
            sa += (inn ushr 24) - (out ushr 24)
            sr += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
            sg += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
            sb += (inn and 0xFF) - (out and 0xFF)
        }
    }
}

private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val window = r * 2 + 1
    val lastY = h - 1
    for (x in 0 until w) {
        var sa = 0
        var sr = 0
        var sg = 0
        var sb = 0
        for (dy in -r..r) {
            val c = src[dy.coerceIn(0, lastY) * w + x]
            sa += c ushr 24
            sr += (c shr 16) and 0xFF
            sg += (c shr 8) and 0xFF
            sb += c and 0xFF
        }
        for (y in 0 until h) {
            dst[y * w + x] = ((sa / window) shl 24) or ((sr / window) shl 16) or
                ((sg / window) shl 8) or (sb / window)
            val out = src[(y - r).coerceIn(0, lastY) * w + x]
            val inn = src[(y + r + 1).coerceIn(0, lastY) * w + x]
            sa += (inn ushr 24) - (out ushr 24)
            sr += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
            sg += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
            sb += (inn and 0xFF) - (out and 0xFF)
        }
    }
}
