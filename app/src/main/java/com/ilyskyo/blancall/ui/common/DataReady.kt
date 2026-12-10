// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first

/**
 * 异步数据「就绪」门闩 —— 所有「空集合 = 空态」的页面共用。
 *
 * 本应用的 Repository / Store 都是「内存 StateFlow + 后台线程首载」：
 * UI 首帧读到的空列表只是 StateFlow 的初值，不代表库里真的没有数据。
 * 直接拿它渲染空态，就会先闪一屏「暂无内容 / 今天没有…」，再随真实数据到达溶成内容 ——
 * 那是一次**假状态**，用户会以为数据丢了或功能坏了。
 *
 * 判定顺序：
 * 1. [load] 完成首载（awaitLoaded / snapshot）；
 * 2. [hasStoredData] 直接从存储侧取快照：真空库立即就绪，不会永远停在加载圈；
 * 3. 库里有数据时，等 UI 侧 [hasObservedData] 真正变 true —— StateFlow 的发布可能
 *    比首载完成晚一帧，这一帧同样不能当成空态。
 *
 * 用法：
 * ```
 * val ready = rememberDataReady(
 *     load = { repo.awaitLoaded() },
 *     hasStoredData = { repo.loadedSnapshot().isNotEmpty() },
 *     hasObservedData = { items.isNotEmpty() },
 * )
 * if (!ready) LoadingPlaceholder() else RealContent()
 * ```
 *
 * @param keys 数据源切换（如 articleId / groupId）需要重新等待时传入；不传 = 只等一次。
 */
@Composable
fun rememberDataReady(
    vararg keys: Any?,
    load: suspend () -> Unit,
    hasStoredData: suspend () -> Boolean,
    hasObservedData: () -> Boolean,
): Boolean {
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(*keys) {
        ready = false
        // 读盘失败按「真空库」处理：宁可显示空态与重试入口，也不能永远卡在加载圈
        runCatching { load() }
        val stored = runCatching { hasStoredData() }.getOrDefault(false)
        if (stored) {
            // hasObservedData 读的是组合状态；snapshotFlow 负责在它变化时重新求值
            snapshotFlow { hasObservedData() }.first { it }
        }
        ready = true
    }
    return ready
}
