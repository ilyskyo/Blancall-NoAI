// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.statistics

import com.ilyskyo.blancall.ui.navigation.AppRoutes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.ui.common.AppIcon
import com.ilyskyo.blancall.ui.common.AppIconKind
import com.ilyskyo.blancall.ui.common.AnimatedOverlayPresence
import com.ilyskyo.blancall.ui.common.HapticTier
import com.ilyskyo.blancall.ui.common.Motion
import com.ilyskyo.blancall.ui.common.PullReleaseDirection
import com.ilyskyo.blancall.ui.common.PullReleaseIndicator
import com.ilyskyo.blancall.ui.common.StateSwap
import com.ilyskyo.blancall.ui.common.pullReleaseLatched
import com.ilyskyo.blancall.ui.common.pullReleaseReached
import com.ilyskyo.blancall.ui.common.pullReleaseTravel
import com.ilyskyo.blancall.ui.common.rememberHaptic
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.ilyskyo.blancall.algorithm.CsvExporter
import com.ilyskyo.blancall.algorithm.FsrsEngine
import com.ilyskyo.blancall.algorithm.DateRange
import com.ilyskyo.blancall.algorithm.RangePreset
import com.ilyskyo.blancall.algorithm.presetRange
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import com.ilyskyo.blancall.ui.common.AmbientBackground
import com.ilyskyo.blancall.ui.common.rememberAutoHideNavBarOnScroll
import com.ilyskyo.blancall.ui.theme.Macaron
import com.ilyskyo.blancall.ui.common.GlassButton
import com.ilyskyo.blancall.ui.navigation.navigateToTab
import com.ilyskyo.blancall.ui.common.GlassDropdownMenu
import com.ilyskyo.blancall.ui.common.GlassMenuItem
import com.ilyskyo.blancall.ui.common.CalendarHeatmap
import com.ilyskyo.blancall.ui.common.DailyTrendChart
import com.ilyskyo.blancall.ui.common.DateRangePickerSheet
import com.ilyskyo.blancall.ui.common.TimeRangeSelector
import com.ilyskyo.blancall.ui.common.GaugeProgress
import com.ilyskyo.blancall.ui.common.GlassCard
import com.ilyskyo.blancall.ui.common.GridMaxWidth
import com.ilyskyo.blancall.ui.common.LocalIsLargeScreen
import com.ilyskyo.blancall.ui.common.MistakeBar
import com.ilyskyo.blancall.ui.common.StatItem
import com.ilyskyo.blancall.ui.common.pressClick
import com.ilyskyo.blancall.ui.practice.AdaptiveModePicker
import com.ilyskyo.blancall.ui.practice.PickerSelection
import com.ilyskyo.blancall.ui.theme.ReminderPrefs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import com.ilyskyo.blancall.ui.common.TopBarTitle

/**
 * 易错榜里的一篇。
 *
 * 为什么不用 `Triple<Long, Float, Int>`：三个位置各是什么（文章 id / 正确率 / 练习次数）只存在于
 * 作者脑子里，而 `it.first` / `.second` / `.third` 在调用点完全读不出来 —— 一旦有人调换构造顺序，
 * 编译器不会报错、界面会静默显示错数据。命名类型把「位置」变成「名字」，这类错就不存在了。
 */
internal data class WeakArticle(
    val articleId: Long,
    /** 累计正确率 0..1（展示用；排序用的是收缩后的错误率，见聚合处注释） */
    val correctRate: Float,
    /** 该篇的练习会话数 */
    val practiceCount: Int,
)

/**
 * 学习日历的默认时间维度。所有「默认」「恢复默认」的出口都读它 ——
 * 两处各写一个枚举字面量，改默认值时必然漏掉一处。
 */
private val DEFAULT_CALENDAR_RANGE = RangePreset.LAST_90

/**
 * 全量统计聚合结果。用 remember(allRecords) 包裹，避免每次重组重算。
 */
internal data class OverviewStats(
    val totalPractices: Int,
    val totalCorrect: Int,
    val totalBlanks: Int,
    val overallRate: Float,
    val articleCount: Int,
    val sentenceCount: Int,
    val wordCount: Int,
    val reverseCount: Int,
    val sentenceRate: Float,
    val wordRate: Float,
    val reverseRate: Float,
    val recentCount: Int,
    val recentRate: Float,
    val olderCount: Int,
    val olderRate: Float,
    val weakestArticles: List<WeakArticle>,
    val typoCount: Int,
    val glyphCount: Int,
    val missingCount: Int,
    val extraCount: Int,
    val orderCount: Int,
    val incorrectCount: Int,
    val totalMistakes: Int,
    val totalDuration: Long,
    val dailyCounts: List<Int>,   // 近84天每日练习次数
    val todayCount: Int            // 今日已练习次数
)

/**
 * 「句子记忆」统计快照：全部取自句子级 FSRS 状态（不写练习记录，与练习统计口径隔离）。
 * - 遗忘率 = Σlapses / ΣreviewCount（记住率的补数）
 * - 平均留存 = mean([FsrsEngine.retentionRate])，与文章记忆留存率同函数同参数
 */
internal data class SentenceMemoryStats(
    val learnedCount: Int,
    val reviews: Int,
    val lapseRate: Float,
    val avgRetention: Float,
    val dueCount: Int,
)

/** 弱点画像六维度占比（换字类拆成「记成他字」与「字形混淆」两维） */
internal data class WeaknessProfile(
    val typo: Float,
    val glyph: Float,
    val missing: Float,
    val extra: Float,
    val order: Float,
    val incorrect: Float,
    val totalMistakes: Int
)

@Composable
fun OverviewScreen(navController: NavController, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val resources = LocalResources.current
    // 根 tab 的「返回＝退出应用」只在 AppNavigation 注册一处（见那边的 BackHandler）。
    // 这里曾经也有一份：旧版 OnBackPressedDispatcher 下重复注册无害，
    // activity 1.13 起 BackHandler 改投 NavigationEventDispatcher（与 NavHost 同一套），
    // 多注册会改变响应顺序，转场中途可能抢在 NavHost 前面直接 finish。

    // 数据与派生状态集中在 OverviewState.kt；对话框 / 手势 / 列表锚点仍属于视图层，留在本文件。
    val overviewState = rememberOverviewState(context, resources)
    val allRecords = overviewState.allRecords
    val recordsReady = overviewState.recordsReady
    val articleRepo = overviewState.articleRepo
    val articles = overviewState.articles
    val dailyGoal = overviewState.dailyGoal
    val tagStats = overviewState.tagStats
    val todayKey = overviewState.todayKey
    val countByDate = overviewState.countByDate
    val stats = overviewState.stats
    val streakFromRecords = overviewState.streakFromRecords
    val longestFromRecords = overviewState.longestFromRecords
    val crossArticlePractices = overviewState.crossArticlePractices
    val totalReadingSeconds = overviewState.totalReadingSeconds
    val fsrsReady = overviewState.fsrsReady
    val predictions = overviewState.predictions
    val dueSoonAll = overviewState.dueSoonAll
    val dueSoon = overviewState.dueSoon
    val adaptiveIds = overviewState.adaptiveIds
    val sentenceStats = overviewState.sentenceStats
    val weakness = overviewState.weakness
    val unresolvedMistakes = overviewState.unresolvedMistakes
    val todaySnapshot = overviewState.todaySnapshot
    val todayPlan = overviewState.todayPlan
    val achievements = overviewState.achievements
    val achievedAt = overviewState.achievedAt
    val justUnlocked = overviewState.justUnlocked
    val weakTitles = overviewState.weakTitles
    val onUnlockedDismissed = overviewState.onUnlockedDismissed

    val scope = rememberCoroutineScope()

    // 模式选择弹窗（即将遗忘 → 去练习）
    var showModePicker by remember { mutableStateOf(false) }
    var pendingPracticeArticleId by remember { mutableLongStateOf(0L) }
    var practiceButtonRect by remember { mutableStateOf(Rect.Zero) }

    // ── 学习日历的时间维度 ──
    // 预设存 name 而不是枚举：rememberSaveable 的值要能进 Bundle，字符串最稳；
    // 自定义区间存 epochDay，0 = 还没选过（那时回落到默认窗口，而不是画一个 0 天的空区间）。
    var rangePresetName by rememberSaveable { mutableStateOf(DEFAULT_CALENDAR_RANGE.name) }
    var customStartDay by rememberSaveable { mutableLongStateOf(0L) }
    var customEndDay by rememberSaveable { mutableLongStateOf(0L) }
    var showRangePicker by remember { mutableStateOf(false) }
    val rangePreset = remember(rangePresetName) { RangePreset.valueOf(rangePresetName) }
    val customRange = remember(customStartDay, customEndDay) {
        if (customStartDay > 0 && customEndDay > 0) {
            DateRange.of(LocalDate.ofEpochDay(customStartDay), LocalDate.ofEpochDay(customEndDay))
        } else null
    }
    // 区间随 todayKey 重算：页面开着跨过午夜时，「近 7 天」的右端要跟着挪一天
    val activeRange = remember(rangePreset, customRange, todayKey) {
        if (rangePreset == RangePreset.CUSTOM) customRange ?: presetRange(DEFAULT_CALENDAR_RANGE, todayKey)
        else presetRange(rangePreset, todayKey)
    }

    // CSV 导出中状态
    var isExporting by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        // 毛玻璃氛围背景（背景色之上、内容之下）
        AmbientBackground()
        Column(
            modifier = Modifier
                // 大屏放宽上限：平板横屏用满宽度展示统计卡，窄屏不受影响（600dp 内铺满）
                .widthIn(max = if (LocalIsLargeScreen) GridMaxWidth else 600.dp)
                .fillMaxSize()
                // 不留底部 padding：列表视口直接铺到屏幕最下缘（滚到边被裁更自然）
                .padding(start = 20.dp, end = 20.dp, top = 12.dp)
        ) {
            // ── 顶部栏：返回 + 标题 + 筛选 + 导出 ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 底部导航固定启用：OverviewScreen 作为底部导航 tab，无返回键（切 home 即返回）

                TopBarTitle(
                    stringResource(com.ilyskyo.blancall.R.string.ov_global_stats),
                    modifier = Modifier.weight(1f)
                )
                // 顶部按钮组：与「我的文章」页同款间距（8dp），保持全局统一
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // 文章筛选：点击后下拉列出所有文章，选择跳转该篇统计页
                    var showArticleFilter by remember { mutableStateOf(false) }
                    Box {
                        GlassButton(
                            onClick = { showArticleFilter = true },
                            enabled = articles.isNotEmpty(),
                            modifier = Modifier.heightIn(min = 40.dp)
                        ) {
                            Text(stringResource(com.ilyskyo.blancall.R.string.filter),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface)
                        }
                        GlassDropdownMenu(
                            expanded = showArticleFilter,
                            onDismissRequest = { showArticleFilter = false }
                        ) {
                            articles.forEach { article ->
                                GlassMenuItem(
                                    onClick = {
                                        showArticleFilter = false
                                        navController.navigate(AppRoutes.statistics(article.id))
                                    },
                                    label = {
                                        Text(
                                            article.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                )
                            }
                        }
                    }
                    // CSV 导出按钮
                    GlassButton(
                        onClick = {
                            if (!isExporting && allRecords.isNotEmpty()) {
                                scope.launch {
                                    isExporting = true
                                    try {
                                        val ok = CsvExporter.exportAndShare(context, allRecords, articleRepo)
                                        if (!ok) {
                                            android.widget.Toast.makeText(
                                                context,
                                                resources.getString(com.ilyskyo.blancall.R.string.ov_export_failed_retry),
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    } catch (e: Exception) {
                                        android.widget.Toast.makeText(
                                            context,
                                            resources.getString(com.ilyskyo.blancall.R.string.ov_export_failed_reason,
                                                e.message ?: ""),
                                            android.widget.Toast.LENGTH_SHORT
                                        ).show()
                                    } finally {
                                        isExporting = false
                                    }
                                }
                            }
                        },
                        enabled = !isExporting && allRecords.isNotEmpty(),
                        modifier = Modifier.height(40.dp)
                    ) {
                        if (isExporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(if (isExporting) stringResource(com.ilyskyo.blancall.R.string.ov_exporting)
                        else stringResource(com.ilyskyo.blancall.R.string.export_action),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        Spacer(Modifier.height(4.dp))

        val isWide = with(LocalDensity.current) {
            LocalWindowInfo.current.containerSize.width.toDp()
        } >= 600.dp

        // 滚动驱动的底栏自动收起：内容前进时导航栏让位、回滚时恢复（不再需要避让留白）
        val navBarScrollConn = rememberAutoHideNavBarOnScroll()

        // ── 下拉进入学习任务流 ──
        // 任务流不再做成一张可点的卡片：滚到列表顶部后继续下拉，圆环随位移填充。
        // **手指不松开就不进入**：拉满只给一次 Threshold 触感（「到界了」），
        // 真正的跳转发生在抬手那一刻 —— 本次手势满过格就算数，没满则回弹。
        // 满格后回退超过 OVERVIEW_FLOW_PULL_CANCEL_SLACK 才算主动撤回：抬手时的
        // 几像素回带不再把「已画满」误判成「没拉满」。
        val flowListState = rememberLazyListState()
        // ── 从子页面回来时把列表放回原处（按内容，不是按序号）──
        // LazyListState 自带的恢复只存 index + 段内偏移，**不存条目 key**（已核 foundation 1.12
        // 的 LazyListState.Saver 字节码：save 出来就是 listOf(firstVisibleItemIndex,
        // firstVisibleItemScrollOffset)）。而本页顶部有几张条件条目（到期预测占位 / 句子记忆），
        // 它们要等异步数据到位才出现 —— 返回后的第一次测量面对的是一份**更短的**条目表，
        // 恢复出来的 index 于是落到了下面第 N 张卡上。更糟的是 LazyListScrollPosition 会把这次
        // 「第一可见项」的 key 锁存下来：等条目补齐、index 整体下移时，它反过来按 key 把那张
        // **错的卡**钉在顶部（updateScrollPositionIfTheFirstItemWasMoved），错误不会自愈。
        // 对策：离开时记下 index + 偏移 + 当时的条目总数；回来等条目总数补回一致（此时 index 与
        // 离开时同义）再 requestScrollToItem 落一次 —— 它会清掉 key 锁存，下一次测量重新认锚点。
        // 条目总数对不上说明数据本身变了，这时不硬搬 index（硬搬会把「上面多了一张卡」的情况
        // 反向拉偏一格），交给 LazyList 按 key 保锚点。
        var overviewAnchorIndex by rememberSaveable { mutableStateOf(-1) }
        var overviewAnchorOffset by rememberSaveable { mutableStateOf(0) }
        var overviewAnchorCount by rememberSaveable { mutableStateOf(-1) }
        DisposableEffect(flowListState) {
            onDispose {
                overviewAnchorIndex = flowListState.firstVisibleItemIndex
                overviewAnchorOffset = flowListState.firstVisibleItemScrollOffset
                overviewAnchorCount = flowListState.layoutInfo.totalItemsCount
            }
        }
        LaunchedEffect(Unit) {
            val targetIndex = overviewAnchorIndex
            val targetOffset = overviewAnchorOffset
            val targetCount = overviewAnchorCount
            // 首次进入、或离开时本来就在顶部：没有需要校正的位置
            if (targetIndex <= 0 || targetCount <= 0) return@LaunchedEffect
            // 等条目补齐（超时就不动：宁可保持现状，也不要在错误的时机拽一下）
            val settled = withTimeoutOrNull(800L) {
                snapshotFlow { flowListState.layoutInfo.totalItemsCount }
                    .first { it == targetCount }
            } != null
            if (!settled) return@LaunchedEffect
            // 等的这几帧里用户自己滑了：以他的手势为准
            if (flowListState.isScrollInProgress) return@LaunchedEffect
            if (flowListState.firstVisibleItemIndex != targetIndex ||
                flowListState.firstVisibleItemScrollOffset != targetOffset
            ) {
                flowListState.requestScrollToItem(targetIndex, targetOffset)
            }
        }
        // 唯一的位移真值：拖动时**同步**写入，绘制也从它读。
        // Animatable 只用来驱动「没拉满 → 回弹」那一段动画，不再承担手势状态。
        // 旧实现把 Animatable 当手势真值，snapTo 走协程，抬手判定可能读到上一帧的旧值：
        // 圆圈已经画满、松手却差 1–2dp（「有的时候进不去」的根因之一）。
        val flowPullPx = remember { mutableFloatStateOf(0f) }
        val flowPullOffset = remember { Animatable(0f) }
        var flowPullRecoilJob by remember { mutableStateOf<Job?>(null) }
        val flowPullScope = rememberCoroutineScope()
        val flowPullThresholdPx = with(LocalDensity.current) { OVERVIEW_FLOW_PULL_THRESHOLD.toPx() }
        val flowPullOvershootPx = with(LocalDensity.current) { OVERVIEW_FLOW_PULL_OVERSHOOT.toPx() }
        val flowPullCancelSlackPx = with(LocalDensity.current) { OVERVIEW_FLOW_PULL_CANCEL_SLACK.toPx() }
        // AtomicBoolean：判定发生在 NestedScrollConnection 的闭包里，捕获的必须是每帧最新的值。
        // armed 保证「越界触感」一次拖动只响一次（退回阈值下再给额度）；
        // ready 是「本次手势满过格」的闩锁 —— 抬手时手指常会回带几像素，不能因此把满格判成没满；
        // navigated 保证抬手判定只导航一次。
        val flowPullArmed = remember { AtomicBoolean(true) }
        val flowPullReady = remember { AtomicBoolean(false) }
        val flowPullNavigated = remember { AtomicBoolean(false) }
        // 触感强度在设置里改完要立刻生效，所以经 rememberUpdatedState 透传。
        val flowPullHaptic by rememberUpdatedState(rememberHaptic(HapticTier.Threshold))
        // 无障碍入口：可见面不再写字（提示行已移除，见使用帮助「数据页 · 学习任务流」），
        // 读屏用户拿不到手势，所以把入口挂在列表节点的自定义操作上。
        val flowActionLabel = stringResource(com.ilyskyo.blancall.R.string.flow_pull_action)

        /**
         * 按手势增量推进位移（正 = 继续拉、负 = 往回收），返回本段手势被消费掉的 y。
         *
         * 位移在这一帧**同步**写入 [flowPullPx]（绘制与抬手判定读同一份值），
         * 不再经 `snapTo` 协程绕一圈。这里只改位移与触感，**绝不导航**：
         * 导航统一由 [releaseFlowPull] 在抬手时决定。
         */
        fun advanceFlowPull(dy: Float): Float {
            val current = flowPullPx.floatValue
            if (current <= 0f && dy < 0f) return 0f
            // 从零重新往下拉 = 新一次手势：解除上一次的一次性导航锁，
            // 否则一次「导航被忽略」会让后续所有下拉永远进不去。
            if (current <= 0.5f && dy > 0f) {
                flowPullNavigated.set(false)
                flowPullReady.set(false)
            }
            // 新拖动抢占回弹：让回弹停在这一帧，位移从这里继续跟手
            flowPullRecoilJob?.cancel()
            flowPullRecoilJob = null
            val next = pullReleaseTravel(
                current = current,
                delta = dy,
                threshold = flowPullThresholdPx,
                overshootMax = flowPullOvershootPx,
                overshootRatio = OVERVIEW_FLOW_PULL_OVERSHOOT_RATIO,
            )
            if (next != current) flowPullPx.floatValue = next
            flowPullReady.set(
                pullReleaseLatched(
                    wasLatched = flowPullReady.get(),
                    pullPx = next,
                    thresholdPx = flowPullThresholdPx,
                    cancelSlackPx = flowPullCancelSlackPx,
                )
            )
            if (pullReleaseReached(next, flowPullThresholdPx)) {
                // 跨过阈值：给一次「到界」触感；继续拉、原地停留都不再重复
                if (flowPullArmed.compareAndSet(true, false)) flowPullHaptic()
            } else {
                // 退回阈值以内 ⇒ 下次再拉满还能再响一次
                flowPullArmed.set(true)
            }
            return next - current
        }

        /** 没拉满（或已回退取消）：从当前位移回弹归零。 */
        fun settleFlowPull() {
            val pull = flowPullPx.floatValue
            if (pull <= 0.5f) return
            flowPullRecoilJob?.cancel()
            flowPullRecoilJob = flowPullScope.launch {
                try {
                    // Animatable 在拖动期间不跟手，可能落后于手势真值：回弹从真值起步
                    flowPullOffset.snapTo(pull)
                    flowPullOffset.animateTo(0f, Motion.pullRecoil()) {
                        flowPullPx.floatValue = value
                    }
                    // 完整播完才清闩锁；被新拖动抢占时交给新拖动判断
                    flowPullReady.set(false)
                } finally {
                    // 动画被新的拖动取消时也要重新给一次「到位」额度，否则第二次下拉不响
                    flowPullArmed.set(true)
                }
            }
        }

        fun enterStudyFlow() {
            if (flowPullNavigated.compareAndSet(false, true)) {
                navController.navigate(AppRoutes.STUDY_FLOW)
                // 兜底：导航若被系统忽略（例如转场中重复调用），本页仍留在组合里，
                // 800ms 后解除一次性锁并回弹，下一次下拉可以重试；
                // 导航成功时本页销毁，协程随组合取消，不会执行。
                flowPullScope.launch {
                    delay(800)
                    // 期间用户已开始新手势（advance 会复位锁）或导航已发生 → 兜底不必再动
                    if (!flowPullNavigated.get()) return@launch
                    if (navController.currentDestination?.route?.startsWith("study_flow") != true) {
                        flowPullNavigated.set(false)
                        flowPullReady.set(false)
                        settleFlowPull()
                    }
                }
            }
        }

        /** 抬手判定：本次手势满过格就进任务流，否则回弹归零。拖动过程中永远不走到这里。 */
        fun releaseFlowPull() {
            if (flowPullNavigated.get()) return
            if (flowPullPx.floatValue <= 0.5f) return
            if (flowPullReady.get()) {
                enterStudyFlow()
                return
            }
            settleFlowPull()
        }

        val flowPullConnection = remember(flowListState, flowPullThresholdPx, flowPullOvershootPx) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    // 松手后的惯性帧不参与蓄力：只有手指拖拽才算数
                    if (source != NestedScrollSource.Drag) return Offset.Zero
                    val dy = available.y
                    if (dy > 0f && !flowListState.canScrollBackward) {
                        // 已在顶部还继续下拉：整段转成蓄力位移，不交给系统过度滚动光效
                        advanceFlowPull(dy)
                        return Offset(0f, dy)
                    }
                    if (dy < 0f && flowPullPx.floatValue > 0f) {
                        // 手指往回收：先抵掉蓄力位移（圆环倒转），抵完剩下的才让列表滚
                        val used = advanceFlowPull(dy)
                        return Offset(0f, used)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    // 本帧列表把位移吃到底后还剩的向下余量，接到蓄力上：从列表中间一路下拉也连贯
                    if (source != NestedScrollSource.Drag) return Offset.Zero
                    if (available.y <= 0f || flowListState.canScrollBackward) return Offset.Zero
                    advanceFlowPull(available.y)
                    return Offset(0f, available.y)
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    releaseFlowPull()
                    return Velocity.Zero
                }
            }
        }

        // 空态 ⇄ 数据面的切换：用户练完第一篇再回到本页时就会跨过这一次。
        // weight 在 AnimatedContent 的子树里是失效的（只 modifyParentData，没有 Column 去消费），
        // 所以撑剩余高度上提到这里的 modifier；两个分支各自收成一个根节点，内部改回 fillMaxSize。
        StateSwap(
            targetState = when {
                !recordsReady -> 2
                allRecords.isEmpty() -> 1
                else -> 0
            },
            label = "overviewRecords",
            modifier = Modifier.weight(1f)
        ) { state ->
            if (state == 2) {
                // 读盘未完成：空表只是初值，不能显示「暂无练习数据」
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                }
            } else if (state == 1) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    AppIcon(
                        kind = AppIconKind.Insights,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(com.ilyskyo.blancall.R.string.no_practice_history),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(com.ilyskyo.blancall.R.string.ov_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center)
                    Spacer(Modifier.height(20.dp))
                    GlassButton(onClick = { navController.navigateToTab(AppRoutes.LIST) }) {
                        Text(stringResource(com.ilyskyo.blancall.R.string.go_practice),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(12.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clipToBounds()
                            // 松手兜底：慢松手时嵌套滚动不会派发 fling 回调（同首页纪律），
                            // 这里在 Final pass 仅观察、不消费：指针全抬起时做一次抬手判定。
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Final)
                                        if (event.changes.none { it.pressed }) releaseFlowPull()
                                    }
                                }
                            }
                    ) {
                        // 指示器画在列表下层：内容跟手下移后，顶部让出的空隙里露出来。
                        // 读到的是同步位移真值（绘相位），不会每帧重组整页。
                        PullReleaseIndicator(
                            pullPx = { flowPullPx.floatValue },
                            thresholdPx = flowPullThresholdPx,
                            direction = PullReleaseDirection.Down,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                        LazyColumn(
                            state = flowListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { translationY = flowPullPx.floatValue }
                                // 手势入口不再有可见文字：这道自定义操作是读屏用户的等价入口
                                .semantics {
                                    customActions = listOf(
                                        CustomAccessibilityAction(flowActionLabel) {
                                            enterStudyFlow()
                                            true
                                        }
                                    )
                                }
                                .nestedScroll(flowPullConnection)
                                .nestedScroll(navBarScrollConn),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            // 底部只留呼吸留白：导航栏改为「滚动自动收起」后不再需要 120dp 避让底距
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                        // ── 「下一步」行动卡（置顶）──
                        // 整页其余卡片都在陈列「练了多少 / 错在哪一类 / 哪篇弱」，用户看完仍要自己回答
                        // 「所以现在练什么」。这张卡直接渲染今日计划第一条，不再自己排优先级。
                        item(key = "overview_mistake_notebook") {
                            AnimatedOverviewCard {
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pressClick { navController.navigate(AppRoutes.mistakes()) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                stringResource(R.string.mistake_notebook_title),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                if (unresolvedMistakes > 0) {
                                                    stringResource(R.string.ov_notebook_count, unresolvedMistakes)
                                                } else {
                                                    stringResource(R.string.notebook_empty)
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        AppIcon(
                                            AppIconKind.ChevronRight,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        item(key = "overview_card_next_step") {
                            AnimatedOverviewCard {
                                NextStepCard(
                                    plan = todayPlan,
                                    weakest = todaySnapshot.weakest,
                                    pausedArticleCount = todaySnapshot.pausedArticleCount,
                                    onOpenFlow = { navController.navigate(AppRoutes.STUDY_FLOW) },
                                    onResume = { articleId ->
                                        navController.navigate(AppRoutes.practice(articleId, resume = true))
                                    },
                                    onWeaknessDrill = { articleId ->
                                        navController.navigate(
                                            AppRoutes.practice(
                                                articleId,
                                                mode = "SENTENCE",
                                                sectionMode = "WEAKNESS",
                                            )
                                        )
                                    },
                                    onGoReview = { navController.navigate(AppRoutes.knowledgeCards()) },
                                    onGoArticle = { articleId ->
                                        navController.navigate(AppRoutes.practice(articleId, mode = "SENTENCE"))
                                    },
                                    onGoMistakes = { navController.navigate(AppRoutes.mistakes()) },
                                    onGoDailyGoal = { navController.navigateToTab(AppRoutes.LIST) },
                                )
                            }
                        }

                        // ── 总览卡片（仪表盘 + 连续天数 + 时长） ──
                        // 每张卡都要稳定 key：裸 `item {` 的卡没有 key，滚动把卡片回收再滚回来时
                        // Compose 认不出「这是同一张卡」，会当成新卡重新组合。
                        // 注意**稳定 key 本身不足以**防住入场动画重播 —— 动画的「已播」标记还必须
                        // 用 rememberSaveable 才活得下来（见 AnimatedOverviewCard 的注释）。
                        // 这里的卡片顺序在源码里写死、不会重排，所以按出现顺序的常量 key 既唯一又稳定。
                        item(key = "overview_card_1") {
                            AnimatedOverviewCard {
                                GlassCard(
                                    // 清新马卡龙：薰衣草淡彩卡面
                                    containerColor = Macaron.lavender().fill
                                ) {
                                    Column(Modifier.padding(18.dp)) {
                                        Text(stringResource(com.ilyskyo.blancall.R.string.ov_data_overview),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface)
                                        Spacer(Modifier.height(14.dp))
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            GaugeProgress(
                                                progress = stats.overallRate,
                                                label = stringResource(com.ilyskyo.blancall.R.string.overall_accuracy),
                                                modifier = Modifier.size(110.dp)
                                            )
                                            Spacer(Modifier.width(16.dp))
                                            Column(Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(stringResource(com.ilyskyo.blancall.R.string.streak_days, streakFromRecords),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface)
                                                }
                                                Spacer(Modifier.height(2.dp))
                                                Text(pluralStringResource(com.ilyskyo.blancall.R.plurals.longest_streak,
                                                        longestFromRecords, longestFromRecords),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Spacer(Modifier.height(8.dp))
                                                if (stats.totalDuration > 0) {
                                                    val hours = stats.totalDuration / 3_600_000L
                                                    val mins = (stats.totalDuration / 60_000L) % 60
                                                    Text(stringResource(com.ilyskyo.blancall.R.string.ov_practice_hm, hours, mins),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Spacer(Modifier.height(4.dp))
                                                }
                                                if (totalReadingSeconds > 0) {
                                                    val rHours = totalReadingSeconds / 3600
                                                    val rMins = (totalReadingSeconds / 60) % 60
                                                    Text(stringResource(com.ilyskyo.blancall.R.string.ov_reading_hm, rHours, rMins),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Spacer(Modifier.height(4.dp))
                                                }
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    StatItem(stringResource(com.ilyskyo.blancall.R.string.practice_count),
                                                        "${stats.totalPractices}")
                                                    StatItem(stringResource(com.ilyskyo.blancall.R.string.stat_articles_touched),
                                                        "${stats.articleCount}")
                                                    StatItem(stringResource(com.ilyskyo.blancall.R.string.stat_total_blanks_short),
                                                        "${stats.totalBlanks}")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ── 今日目标卡片（每日练习次数目标 + 完成度） ──
                        item(key = "overview_card_2") {
                            AnimatedOverviewCard {
                                TodayGoalCard(
                                    todayCount = stats.todayCount,
                                    goal = dailyGoal,
                                    onGoalChange = { ReminderPrefs.dailyPracticeGoal = it }
                                )
                            }
                        }

                        // ── 遗忘曲线预测卡片 ──
                        // FSRS 状态还在后台加载时不给结论：加载完成前每篇都按「无状态」判成未开始/已掌握，
                        // 加载完又集体翻牌，用户看到的是页面在自我纠正。按「空态不放假进度圈、
                        // 宁给一句正文」的既有规矩，这里只给一句正文。
                        if (!fsrsReady && allRecords.isNotEmpty()) {
                            item(key = "overview_card_3") {
                                GlassCard {
                                    Column(Modifier.padding(16.dp)) {
                                        Text(stringResource(com.ilyskyo.blancall.R.string.predictions_loading),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        } else if (dueSoon.isNotEmpty()) {
                            item(key = "overview_card_3") {
                                AnimatedOverviewCard {
                                    ForgettingPredictionCard(
                                        predictions = dueSoon,
                                        adaptiveIds = adaptiveIds,
                                        dueTotal = dueSoonAll.size,
                                        anchorArticleId = pendingPracticeArticleId,
                                        onPracticeButtonPlaced = { _, rect -> practiceButtonRect = rect },
                                        onPractice = { articleId ->
                                            // 先弹模式选择选项卡，选定后再进入练习；返回时仍回到本统计页
                                            pendingPracticeArticleId = articleId
                                            showModePicker = true
                                        }
                                    )
                                }
                            }
                        }

                        // ── 句子记忆（首页「句子卡片」有数据时显示；不写练习记录，与练习统计口径隔离） ──
                        if (sentenceStats.learnedCount > 0) {
                            item(key = "overview_card_4") {
                                AnimatedOverviewCard {
                                    GlassCard {
                                        Column(Modifier.padding(16.dp)) {
                                            Text(stringResource(com.ilyskyo.blancall.R.string.sentence_memory_title),
                                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface)
                                            Spacer(Modifier.height(10.dp))
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                                StatItem(
                                                    stringResource(com.ilyskyo.blancall.R.string.learned_sentences_label),
                                                    pluralStringResource(
                                                        com.ilyskyo.blancall.R.plurals.learned_sentences_count,
                                                        sentenceStats.learnedCount, sentenceStats.learnedCount
                                                    ),
                                                    fontSize = 16.sp
                                                )
                                                StatItem(
                                                    stringResource(com.ilyskyo.blancall.R.string.stat_total_reviews),
                                                    pluralStringResource(
                                                        com.ilyskyo.blancall.R.plurals.times_short,
                                                        sentenceStats.reviews, sentenceStats.reviews
                                                    ),
                                                    fontSize = 16.sp
                                                )
                                                StatItem(stringResource(com.ilyskyo.blancall.R.string.stat_lapse_rate),
                                                    "${(sentenceStats.lapseRate * 100).toInt()}%", fontSize = 16.sp)
                                                StatItem(stringResource(com.ilyskyo.blancall.R.string.stat_avg_retention),
                                                    "${(sentenceStats.avgRetention * 100).toInt()}%", fontSize = 16.sp)
                                            }
                                            if (sentenceStats.dueCount > 0) {
                                                Spacer(Modifier.height(8.dp))
                                                Text(
                                                    pluralStringResource(
                                                        com.ilyskyo.blancall.R.plurals.due_sentences_today,
                                                        sentenceStats.dueCount, sentenceStats.dueCount
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ── 趋势分析分组 ──
                        item(key = "overview_card_5") {
                            Text(stringResource(com.ilyskyo.blancall.R.string.trend_analysis_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(top = 4.dp))
                        }

                        // ── 每日练习趋势 ──
                        item(key = "overview_card_6") {
                            AnimatedOverviewCard {
                                GlassCard {
                                    Column(Modifier.padding(16.dp)) {
                                        Text(stringResource(com.ilyskyo.blancall.R.string.daily_trend),
                                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface)
                                        Spacer(Modifier.height(12.dp))
                                        DailyTrendChart(dailyCounts = stats.dailyCounts.takeLast(14))
                                        if (crossArticlePractices > 0) {
                                            Spacer(Modifier.height(6.dp))
                                            Text(pluralStringResource(com.ilyskyo.blancall.R.plurals.scope_note_cross_article, crossArticlePractices, crossArticlePractices),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        // ── 日历热力图 ──
                        item(key = "overview_card_7") {
                            AnimatedOverviewCard {
                                GlassCard {
                                    Column(Modifier.padding(16.dp)) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(stringResource(com.ilyskyo.blancall.R.string.study_calendar_title),
                                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface)
                                            // 时间维度选择器：预设走下拉，自定义打开区间面板。
                                            // 胶囊前挂「时间维度」小标签：单看「近 90 天」三个字，
                                            // 用户并不知道这个胶囊管的是整张日历的范围。
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    stringResource(com.ilyskyo.blancall.R.string.calendar_range_label),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                TimeRangeSelector(
                                                    selected = rangePreset,
                                                    customRange = customRange,
                                                    onSelect = { rangePresetName = it.name },
                                                    onOpenCustom = { showRangePicker = true },
                                                    // 默认档与复位动作必须同源：胶囊上的"默认"就是这里给的那一档，
                                                    // 恢复默认同时清掉自定义区间，否则 CUSTOM 的旧值会留在 Bundle 里
                                                    defaultPreset = DEFAULT_CALENDAR_RANGE,
                                                    onResetToDefault = {
                                                        rangePresetName = DEFAULT_CALENDAR_RANGE.name
                                                        customStartDay = 0L
                                                        customEndDay = 0L
                                                    }
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        CalendarHeatmap(
                                            range = activeRange,
                                            countOn = { countByDate[it] ?: 0 },
                                            onDayClick = { date ->
                                                navController.navigate(
                                                    AppRoutes.practiceHistory(dayEpoch = date.toEpochDay())
                                                )
                                            },
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                        ) {
                                            TextButton(
                                                onClick = { navController.navigate(AppRoutes.practiceHistory()) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                            ) {
                                                Text(
                                                    stringResource(com.ilyskyo.blancall.R.string.practice_history_view_all),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.tertiary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ── 能力画像分组 ──
                        item(key = "overview_card_8") {
                            Text(stringResource(com.ilyskyo.blancall.R.string.ability_profile_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(top = 4.dp))
                        }

                        // ── 弱点画像（雷达图 + 训练建议） ──
                        if (stats.totalMistakes > 0) {
                            item(key = "overview_card_9") {
                                AnimatedOverviewCard {
                                    WeaknessProfileCard(
                                        weakness = weakness,
                                        onErrorClick = { type ->
                                            navController.navigate(AppRoutes.mistakes(errorType = type))
                                        },
                                    )
                                }
                            }
                        }

                        // ── 模式对比（含反向默写） ──
                        item(key = "overview_card_10") {
                            AnimatedOverviewCard {
                                GlassCard {
                                    Column(Modifier.padding(16.dp)) {
                                        Text(stringResource(com.ilyskyo.blancall.R.string.mode_compare),
                                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface)
                                        Spacer(Modifier.height(10.dp))
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                            StatItem(
                                                stringResource(com.ilyskyo.blancall.R.string.cloze_mode_sentence),
                                                pluralStringResource(com.ilyskyo.blancall.R.plurals.mode_stat_value,
                                                    stats.sentenceCount, stats.sentenceCount,
                                                    (stats.sentenceRate * 100).toInt())
                                            )
                                            StatItem(
                                                stringResource(com.ilyskyo.blancall.R.string.cloze_mode_word),
                                                pluralStringResource(com.ilyskyo.blancall.R.plurals.mode_stat_value,
                                                    stats.wordCount, stats.wordCount,
                                                    (stats.wordRate * 100).toInt())
                                            )
                                            StatItem(
                                                stringResource(com.ilyskyo.blancall.R.string.cloze_mode_reverse),
                                                pluralStringResource(com.ilyskyo.blancall.R.plurals.mode_stat_value,
                                                    stats.reverseCount, stats.reverseCount,
                                                    (stats.reverseRate * 100).toInt())
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // ── 趋势 ──
                        if (stats.olderCount > 0) {
                            item(key = "overview_card_11") {
                                AnimatedOverviewCard {
                                    GlassCard {
                                        Column(Modifier.padding(16.dp)) {
                                            Text(stringResource(com.ilyskyo.blancall.R.string.progress_trend_title),
                                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface)
                                            Spacer(Modifier.height(10.dp))
                                            val trend = stats.recentRate - stats.olderRate
                                            // 近 7 天一条练习都没有时，recentRate 会被算成 0f。
                                            // 直接拿来比就是把「没数据」当成「全错」—— 用户休假回来
                                            // 第一屏看到「下降 80%」。这里必须单独一条分支。
                                            val trendText = when {
                                                stats.recentCount == 0 ->
                                                    stringResource(com.ilyskyo.blancall.R.string.trend_no_recent)
                                                trend > 0.05f -> stringResource(
                                                    com.ilyskyo.blancall.R.string.trend_up, (trend * 100).toInt()
                                                )
                                                trend < -0.05f -> stringResource(
                                                    com.ilyskyo.blancall.R.string.trend_down, (-trend * 100).toInt()
                                                )
                                                else -> stringResource(com.ilyskyo.blancall.R.string.trend_flat)
                                            }
                                            Text(trendText, style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface)
                                            Spacer(Modifier.height(6.dp))
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                                StatItem(
                                                    stringResource(com.ilyskyo.blancall.R.string.stat_last_7d),
                                                    pluralStringResource(com.ilyskyo.blancall.R.plurals.rate_with_count,
                                                        stats.recentCount,
                                                        (stats.recentRate * 100).toInt(), stats.recentCount)
                                                )
                                                StatItem(
                                                    stringResource(com.ilyskyo.blancall.R.string.stat_earlier),
                                                    pluralStringResource(com.ilyskyo.blancall.R.plurals.rate_with_count,
                                                        stats.olderCount,
                                                        (stats.olderRate * 100).toInt(), stats.olderCount)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ── 薄弱环节 ──
                        if (stats.totalMistakes > 0) {
                            item(key = "overview_card_12") {
                                AnimatedOverviewCard {
                                    GlassCard {
                                        Column(Modifier.padding(16.dp)) {
                                            Text(stringResource(com.ilyskyo.blancall.R.string.weak_spots),
                                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface)
                                            Spacer(Modifier.height(10.dp))
                                            MistakeBar(
                                                typo = stats.typoCount,
                                                glyph = stats.glyphCount,
                                                missing = stats.missingCount,
                                                extra = stats.extraCount,
                                                order = stats.orderCount,
                                                incorrect = stats.incorrectCount
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // ── 成就徽章卡片 ──
                        item(key = "overview_card_13") {
                            AnimatedOverviewCard {
                                AchievementGridCard(
                                    achievements = achievements,
                                    achievedAt = achievedAt,
                                    justUnlocked = justUnlocked,
                                    onDismissUnlocked = onUnlockedDismissed
                                )
                            }
                        }

                        // ── 易错文章（可点击跳转） ──
                        if (stats.weakestArticles.isNotEmpty()) {
                            item(key = "overview_card_14") {
                                Text(stringResource(com.ilyskyo.blancall.R.string.weak_articles_title),
                                    style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(top = 4.dp))
                            }
                            if (isWide) {
                                item(key = "overview_card_15") {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        for ((articleId, rate, count) in stats.weakestArticles) {
                                            GlassCard(
                                                modifier = Modifier
                                                    .weight(1f),
                                                containerColor = Macaron.neutral().fill,
                                                onClick = { navController.navigate(AppRoutes.statistics(articleId)) }
                                            ) {
                                                Row(
                                                    Modifier.padding(12.dp).fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        weakTitles[articleId] ?: stringResource(
                                                            com.ilyskyo.blancall.R.string.ov_article_fallback, articleId
                                                        ),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(pluralStringResource(
                                                        com.ilyskyo.blancall.R.plurals.weak_row_value, count,
                                                        (rate * 100).toInt(), count
                                                    ),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                items(stats.weakestArticles, key = { it.articleId }) { (articleId, rate, count) ->
                                    GlassCard(
                                        modifier = Modifier
                                            .fillMaxWidth(),
                                        containerColor = Macaron.neutral().fill,
                                        onClick = { navController.navigate(AppRoutes.statistics(articleId)) }
                                    ) {
                                        Row(
                                            Modifier.padding(12.dp).fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                weakTitles[articleId] ?: stringResource(
                                                    com.ilyskyo.blancall.R.string.ov_article_fallback, articleId
                                                ),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(pluralStringResource(
                                                com.ilyskyo.blancall.R.plurals.weak_row_value, count,
                                                (rate * 100).toInt(), count
                                            ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        // ── 标签分布（按标签聚合学习数据；无标签时整块隐藏）──
                        if (tagStats.isNotEmpty()) {
                            item(key = "overview_card_16") {
                                Text(stringResource(com.ilyskyo.blancall.R.string.tag_distribution_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(top = 4.dp))
                            }
                            item(key = "overview_card_17") {
                                GlassCard {
                                    Column(Modifier.padding(16.dp)) {
                                        val maxArticles = tagStats.maxOf { it.articleCount }.coerceAtLeast(1)
                                        tagStats.forEachIndexed { index, stat ->
                                            if (index > 0) Spacer(Modifier.height(12.dp))
                                            TagStatRow(
                                                stat = stat,
                                                maxArticles = maxArticles,
                                                onClick = stat.tag?.let { tag ->
                                                    { navController.navigate(AppRoutes.tag(tag.id)) }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }
                }
            }
        }
    }
    }

    // 模式选择弹窗：常驻组件，内部状态控制显隐，保证退场动画完整播放
    AdaptiveModePicker(
        visible = showModePicker,
        anchorRect = practiceButtonRect.takeIf { it != Rect.Zero },
        onDismiss = { showModePicker = false },
        onModeSelected = { sel ->
            showModePicker = false
            if (pendingPracticeArticleId > 0) {
                // 从全局统计进入练习，返回时自然回到本页
                when (sel) {
                    is PickerSelection.Base ->
                        navController.navigate(AppRoutes.practice(pendingPracticeArticleId, mode = sel.mode.name))
                    PickerSelection.Custom ->
                        navController.navigate(AppRoutes.customClozeList(pendingPracticeArticleId, pick = true))
                    PickerSelection.QaDictation ->
                        navController.navigate(AppRoutes.qaDictation(pendingPracticeArticleId))
                }
            }
        }
    )

    // 自定义区间选择面板：确认后写回 epochDay，并把预设切到「自定义」
    AnimatedOverlayPresence(visible = showRangePicker) {
        DateRangePickerSheet(
            initial = activeRange,
            today = todayKey,
            onDismiss = { showRangePicker = false },
            onConfirm = { picked ->
                customStartDay = picked.start.toEpochDay()
                customEndDay = picked.end.toEpochDay()
                rangePresetName = RangePreset.CUSTOM.name
                showRangePicker = false
            }
        )
    }
}

