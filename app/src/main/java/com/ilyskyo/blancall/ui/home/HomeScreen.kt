// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.home

import com.ilyskyo.blancall.ui.navigation.AppRoutes

import android.net.Uri
import androidx.compose.runtime.DisposableEffect
import com.ilyskyo.blancall.ui.common.AnimatedOverlayPresence
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.ilyskyo.blancall.ui.theme.SmoothRoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import com.ilyskyo.blancall.ui.common.Motion
import com.ilyskyo.blancall.ui.common.MotionFade
import androidx.compose.animation.core.tween
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Velocity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.ilyskyo.blancall.algorithm.DayBucket
import com.ilyskyo.blancall.algorithm.ReviewTemplate
import com.ilyskyo.blancall.algorithm.StudyCoach
import com.ilyskyo.blancall.algorithm.TagOps
import com.ilyskyo.blancall.data.model.KnowledgeCardKind
import com.ilyskyo.blancall.data.repository.KnowledgeCardConfigStore
import com.ilyskyo.blancall.data.repository.FsrsStateStore
import com.ilyskyo.blancall.data.repository.HomeLayoutStore
import com.ilyskyo.blancall.data.repository.InProgressPracticeStore
import com.ilyskyo.blancall.data.repository.ReaderPrefsStore
import com.ilyskyo.blancall.data.repository.MaskConfigStore
import com.ilyskyo.blancall.data.repository.RecordRepository
import com.ilyskyo.blancall.data.repository.KnowledgeCardSession
import com.ilyskyo.blancall.data.repository.KnowledgeCardStore
import com.ilyskyo.blancall.data.repository.TagStore
import com.ilyskyo.blancall.ui.common.AmbientBackground
import com.ilyskyo.blancall.ui.common.AppIcon
import com.ilyskyo.blancall.ui.common.AppIconKind
import com.ilyskyo.blancall.ui.common.AutoHideNavBarOnFlag
import com.ilyskyo.blancall.ui.common.toChipUis
import com.ilyskyo.blancall.ui.common.BlancallAlertDialog
import com.ilyskyo.blancall.ui.common.CoachMark
import com.ilyskyo.blancall.ui.common.rememberCoachAnchor
import com.ilyskyo.blancall.ui.common.GlassModalBottomSheet
import com.ilyskyo.blancall.ui.common.GridMaxWidth
import com.ilyskyo.blancall.ui.common.LocalIsLargeScreen
import com.ilyskyo.blancall.ui.common.NavBarAutoHide
import com.ilyskyo.blancall.ui.common.rememberAutoHideNavBarOnScroll
import com.ilyskyo.blancall.ui.common.HapticTier
import androidx.compose.runtime.rememberUpdatedState
import com.ilyskyo.blancall.ui.common.rememberHaptic
import com.ilyskyo.blancall.ui.common.homeGridColumns
import com.ilyskyo.blancall.ui.common.navigateReveal
import com.ilyskyo.blancall.ui.navigation.navigateToTab
import com.ilyskyo.blancall.ui.reader.updateArticleReaderPrefs
import com.ilyskyo.blancall.ui.theme.AppPrefs
import com.ilyskyo.blancall.ui.theme.ReminderPrefs
import com.ilyskyo.blancall.ui.practice.PracticeModePickerSheet
import com.ilyskyo.blancall.ui.practice.PickerSelection
import com.ilyskyo.blancall.ui.viewmodel.ArticleViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.produceState
import com.ilyskyo.blancall.ui.common.TopBarTitle
import com.ilyskyo.blancall.ui.common.rememberDataReady
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Path
import kotlin.math.abs
import androidx.compose.ui.layout.onGloballyPositioned
import com.ilyskyo.blancall.data.model.Article

/** 首页"继续练习"卡片用：从 practice_state_*.json 解析出的未完成进度 */
data class ResumableItem(
    val articleId: Long,
    val mode: String,
    val answered: Int,
    val total: Int,
    val lastTime: Long
)

/**
 * 首页进程内暖缓存（stale-while-revalidate 的「stale」那半）：
 *
 * 底部 tab 切换会销毁并重建 HomeScreen 组合，回到首页时所有 `remember` 归零、
 * 所有首载门闩重新走一遍 —— 之前每次回来都会先闪一下加载态、再把标签/配置/每日卡/
 * 未完成练习全部重读重算一遍。这里保存上次成功呈现的快照与就绪位：
 * 回到首页先用缓存原样顶上（不闪、不从头加载），只有「输入真的变了」才在后台静默更新；
 * 用户明确下拉刷新时再强制重读一遍。
 *
 * 数据变更的主通道仍是各 Store 的 StateFlow（文章/记录/FSRS/标签都会自动推到 UI）；
 * 缓存只兜住「切页重建时丢失的本地状态」与「非反应式磁盘读取」。
 */
private object HomeWarmCache {
    @Volatile var articlesReady = false
    @Volatile var recordsReady = false
    @Volatile var fsrsReady = false
    @Volatile var tagsPrimed = false
    @Volatile var configsLoaded = false
    @Volatile var configsRevision = Long.MIN_VALUE
    var configs: Map<Long, KnowledgeCardConfigStore.Config> = emptyMap()
    @Volatile var knowledgeProbeDone = false
    @Volatile var knowledgeSignature: Int? = null
    var knowledgeCardUi: KnowledgeCardDailyUi? = null
    @Volatile var resumablesScanDone = false
    var resumables: List<StudyCoach.InProgressPractice> = emptyList()
    @Volatile var lastRefreshAt = 0L
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    navController: NavController,
) {
    val articleViewModel: ArticleViewModel = viewModel()
    val articles by articleViewModel.articles.collectAsState()
    // 文章库异步读盘：就绪前 articles 恒为空，不能把它当成真实空态（否则冷启动
    // 会闪「没有文章/没有句子」，句子卡还会把用户送到导入页）。
    // 暖回来先沿用上次的就绪位，不把「已加载好的首页」重新当成首载
    var articlesReady by remember { mutableStateOf(HomeWarmCache.articlesReady) }
    LaunchedEffect(Unit) {
        articleViewModel.awaitLoaded()
        articlesReady = true
        HomeWarmCache.articlesReady = true
    }
    val context = LocalContext.current
    val recordRepo = remember { RecordRepository.getInstance(context.filesDir.resolve("records.json").absolutePath) }
    val allRecords by recordRepo.records.collectAsState()
    // 记录库异步读盘：首帧空表只是初值，首页统计 / 今日计划不能据此显示「暂无 / 0」
    val recordsReadyBase = rememberDataReady(
        load = { recordRepo.awaitLoaded() },
        hasStoredData = { recordRepo.records.value.isNotEmpty() },
        hasObservedData = { allRecords.isNotEmpty() },
    )
    val recordsReady = recordsReadyBase || HomeWarmCache.recordsReady
    LaunchedEffect(recordsReadyBase) { if (recordsReadyBase) HomeWarmCache.recordsReady = true }
    val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    // 「添加卡片」底部面板状态外提：与阅读设置面板同款写法，
    // 保证程序化收起（点「完成」）与再次展开的动画行为一致。
    val addCardSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 「管理最近文章」底部面板（编辑态入口）：同款外提状态
    val manageArticlesSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showManageArticlesSheet by remember { mutableStateOf(false) }
    // 「选择文章」底部面板（添加卡片 → 文章卡片）：点选一篇文章单独成一张卡
    val articlePickerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showArticlePickerSheet by remember { mutableStateOf(false) }

    // ── 首页滚动手势（无顶栏）：下拉揭示品牌区 ──
    val homeScrollState = rememberScrollState()
    // 下拉刷新脉冲：只在「拉到位后松手」时 +1；所有非反应式数据源以它为 key 强制重读
    var refreshNonce by remember { mutableIntStateOf(0) }
    // 双指 = 滚动页面：这里维护「全屏当前按下的手指数」，供 HomeCardCanvas 的卡片手势读取。
    // Compose 的指针事件只派发给该指针命中的节点链 —— 第二根手指若落在另一张卡上，
    // 正在被按住的那张卡根本收不到它，只有宿主在祖先节点上统一统计才能保证「双指绝不拖卡」。
    // 放在 Initial pass 更新：祖先先于卡片执行，卡片在 Main pass 读到的就是本帧准确值。
    val homePointerCount = remember { HomePointerCountState() }
    // 下拉位移（px）：滚到顶再继续下拉 → 内容整体**跟手**下移，顶部露出空白区显示
    // 「Blancall + 副标题」；**松手立即回弹**（松手后的惯性帧不再跟手，见 onPreScroll）。
    // Animatable：拖动 snapTo 跟手、松手 animateTo 回弹。
    val homePullOffset = remember { Animatable(0f) }
    val homePullScope = rememberCoroutineScope()
    val homePullMaxPx = with(LocalDensity.current) { HOME_PULL_MAX.toPx() }
    // 回弹防重入：松手兜底（指针抬起监听）与 onPreFling 可能同时触发
    val homePullSettling = remember { AtomicBoolean(false) }
    // 下拉跨过「已经拉开了」这道界时响一次双段轻击（Threshold 档）。
    // armed 用 AtomicBoolean 而不是普通 Boolean：判定发生在 NestedScrollConnection
    // 的闭包里，捕获到的值必须每帧都是最新的（与 homePullSettling 同一套纪律）。
    val homePullArmed = remember { AtomicBoolean(true) }
    // 经 rememberUpdatedState：下面的 NestedScrollConnection 只在 (homeScrollState, homePullMaxPx)
    // 变化时才重建，直接捕获会让设置里改「触感强度」对下拉到位回执不生效。
    val homePullHaptic by rememberUpdatedState(rememberHaptic(HapticTier.Threshold))

    /**
     * 松手立即回弹复位（跟手结束就缩回去）。多处触发点统一入口。
     *
     * 拉到位（与到位触感同一条线）后松手 = 一次下拉刷新：只重读数据，不新增任何指示器或动效，
     * 回弹动画与外观保持原样。
     */
    fun settleHomePull() {
        if (homePullOffset.value <= 0.5f) return
        if (!homePullSettling.compareAndSet(false, true)) return
        val pulledEnough = shouldTriggerHomeRefresh(homePullOffset.value / homePullMaxPx)
        homePullScope.launch {
            try {
                if (pulledEnough) {
                    refreshNonce++
                    HomeWarmCache.lastRefreshAt = System.currentTimeMillis()
                }
                homePullOffset.animateTo(0f, Motion.pullRecoil())
            } finally {
                // ⚠️ 必须 finally：回弹动画被新的拖动 snapTo/复位抢占时 animateTo 会抛
                // CancellationException，若直接跟一句 set(false) 会被跳过 —— 标志永久停在
                // true，之后所有回弹被拦死（真机：下拉后彻底不再收回）。
                homePullSettling.set(false)
                // 收回之后重新给一次「到位」的额度，否则第二次下拉就再也不响
                homePullArmed.set(true)
            }
        }
    }

    val homePullConnection = remember(homeScrollState, homePullMaxPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (dy > 0f && homeScrollState.value <= 0f) {
                    if (shouldAccumulateHomePull(source)) {
                        // 滚到顶再继续下拉（手指按住拖拽）：内容跟手下移（阻尼渐重——越拉越沉、行程封顶）
                        homePullScope.launch {
                            val damping = 1f -
                                (homePullOffset.value / homePullMaxPx).coerceIn(0f, 1f) * 0.65f
                            val next = (homePullOffset.value + dy * damping)
                                .coerceIn(0f, homePullMaxPx)
                            homePullOffset.snapTo(next)
                            // 跨过「到位」那条线时给一次双段轻击，手指先于眼睛知道拉开了。
                            // compareAndSet 保证一次拖动只响一次 —— 每帧都响就不是反馈，是噪音。
                            if (next >= homePullMaxPx * HOME_PULL_HAPTIC_FRACTION &&
                                homePullArmed.compareAndSet(true, false)
                            ) {
                                homePullHaptic()
                            }
                        }
                    } else if (homePullOffset.value > 0f) {
                        // 松手后的惯性帧：不积累位移；若仍有展开残留（回弹尚未启动/曾被取消），
                        // 借惯性帧兜底拉起回弹 —— 任何松手路径都不得停在露出态
                        settleHomePull()
                    }
                    // 消费本段下拉：内容由上面自行下移（或回弹中），不触发系统过度滚动光效
                    return Offset(0f, dy)
                }
                if (dy != 0f && homePullOffset.value > 0f) {
                    // 任何其它滚动（含回滚）立即复位
                    homePullScope.launch {
                        homePullOffset.snapTo(0f)
                        homePullArmed.set(true)
                    }
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                // 快速下拉松手（有惯性）走这里回弹；慢松手无 fling 时由指针抬起监听
                // （见内容列上的 Final pass 监听）兜底 —— 旧实现只靠这里，慢松手会卡在露出态。
                settleHomePull()
                return Velocity.Zero
            }
        }
    }

    // ── 首页卡片布局状态（提到外层函数作用域：悬浮「完成」按钮与学习数据弹窗也要用）──
    val homeLayoutStore = remember { HomeLayoutStore.getInstance(context.filesDir) }
    var homeCards by remember { mutableStateOf(homeLayoutStore.getCards()) }
    var cardEditMode by remember { mutableStateOf(false) }
    // 使用指引锚点：分别指「第一张卡片」与编辑态的「＋」——
    // 旧版两条指引都指整块画布，圈会落在画布中心、圈到空白（真机反馈）
    val firstCardAnchor = rememberCoachAnchor()
    val addCardAnchor = rememberCoachAnchor()

    // 长按卡片 = 「长按操作」：自动收起悬浮底部导航栏（与「我的文章」多选同一机制），
    // 底部空间让给悬浮「完成」按钮；退出编辑态自动恢复，页面销毁时自动兜底释放。
    // ⚠️ 必须用 AutoHideNavBarOnFlag（flag 快照配对）：手写 DisposableEffect 在 onDispose
    // 读委托状态会读到已复位的 false、漏释放 ⇒ 底栏不再恢复（见 NavBarAutoHide 文档）。
    AutoHideNavBarOnFlag(NavBarAutoHide.KEY_HOME_CARD_EDIT, cardEditMode)
    val navBarAutoHidden by NavBarAutoHide.hidden.collectAsState()
    // 滚动驱动的导航栏自动收起：内容前进时导航栏让位、回滚时恢复（首页不再需要避让留白）
    val navBarScrollConn = rememberAutoHideNavBarOnScroll()
    var showAddCardSheet by remember { mutableStateOf(false) }
    // 添加卡片 → 文章卡片：等「添加」面板退场完再开文章选择面板，避免两个 Modal 窗口叠在一起
    var pendingArticlePicker by remember { mutableStateOf(false) }
    // 学习数据弹窗显隐（悬浮于底部导航栏之上，不随内容滚动）
    var showStatsPopup by remember { mutableStateOf(false) }
    val homeScope = rememberCoroutineScope()
    fun persistHomeCards(newCards: List<HomeLayoutStore.Card>) {
        homeCards = newCards
        homeScope.launch { withContext(Dispatchers.IO) { homeLayoutStore.saveCards(newCards) } }
    }

    // ── 全局统计：用 remember(allRecords) 包裹，避免每次重组重算 ──
    val (totalPractices, totalCorrect, totalBlanks, overallRate) = remember(allRecords) {
        val tp = allRecords.size
        val tc = allRecords.sumOf { it.correctCount }
        val tb = allRecords.sumOf { it.totalBlanks }
        val or = if (tb > 0) tc.toFloat() / tb else 0f
        HomeStats(tp, tc, tb, or)
    }
    val homeStats = remember(totalPractices, totalBlanks, overallRate, articles.size) {
        HomeStatsData(
            practices = totalPractices,
            rate = overallRate,
            blanks = totalBlanks,
            articleCount = articles.size
        )
    }

    // 首页是否已有「学习数据」卡片：有则不再弹悬浮学习数据（同一信息不出现两遍）
    val hasStatsCard = homeCards.any { it.type == HomeLayoutStore.CardType.STATS }
    // 做完一次**新**练习才弹（无卡片时）。两重保障避免误弹：
    //  ① 基线持久化到 AppPrefs（跨进程）——冷启动后 remember/进程内单例都会重置；
    //  ② 先 awaitLoaded() 再比对——记录是异步读盘的，先见空列表再变真实值，直接比对会把历史练习当成「刚做完」。
    LaunchedEffect(recordsReady, allRecords.size) {
        if (!recordsReady) return@LaunchedEffect
        recordRepo.awaitLoaded()
        val practices = recordRepo.records.value.size
        val baseline = AppPrefs.statsPopupBaseline()
        // 有 STATS 卡时只是不展示，但基线必须继续推进：
        // 旧实现直接 return，用户练 5 次后删掉 STATS 卡，会立刻误弹「刚练完」。
        if (!homeCards.any { it.type == HomeLayoutStore.CardType.STATS } &&
            baseline >= 0 && practices > baseline
        ) {
            showStatsPopup = true
        }
        if (baseline != practices) AppPrefs.setStatsPopupBaseline(practices)
    }
    // 已有「学习数据」卡片（信息已在首页常驻）/ 进入编辑态：收起弹窗
    // （编辑态收起还为了避免与悬浮「完成」按钮叠在一起）
    LaunchedEffect(hasStatsCard, cardEditMode) {
        if (hasStatsCard || cardEditMode) showStatsPopup = false
    }
    // 弹出后自动收起（点详情 / 关闭可提前收起）
    LaunchedEffect(showStatsPopup) {
        if (showStatsPopup) {
            delay(STATS_POPUP_AUTO_DISMISS_MS)
            showStatsPopup = false
        }
    }

    // 首页隐藏的文章（长按"从首页删除"，仅从首页移除，不从文章列表删除）
    val hiddenArticleIds by AppPrefs.hiddenArticleIdsFlow.collectAsState()
    // 按更新时间倒序排列（最近操作过的在前），过滤掉首页隐藏的文章
    val recentArticles = remember(articles, hiddenArticleIds) {
        articles.filter { it.id !in hiddenArticleIds }.sortedByDescending { it.updatedAt }
    }

    // ── 文章标签：首页「最近使用 / 文章卡片」徽标展示 ──
    val tagStore = remember { TagStore.getInstance(context.filesDir) }
    val tagData by tagStore.data.collectAsState()
    // 首帧 priming：TagStore 的内存快照初始为空，首页不读盘就永远不显示标签
    // （设置/搜索/句子卡都会自行 priming，首页原先漏了这一步）。
    // 只读一次：这里原本并排写了两条同样的 LaunchedEffect，第二次读盘的结果发布时
    // 会让 chipTagsByArticle 整张表重建、首页跟着重组一遍。
    LaunchedEffect(Unit) {
        if (HomeWarmCache.tagsPrimed) return@LaunchedEffect
        withContext(Dispatchers.IO) { tagStore.snapshot() }
        HomeWarmCache.tagsPrimed = true
    }
    // 仅下拉刷新时重读标签；平时标签改动经 TagStore.data StateFlow 自动推到首页
    LaunchedEffect(refreshNonce) {
        if (refreshNonce == 0) return@LaunchedEffect
        withContext(Dispatchers.IO) { tagStore.snapshot() }
    }
    val chipTagsByArticle = remember(tagData) {
        TagOps.tagsByArticle(tagData).mapValues { (_, list) -> list.toChipUis() }
    }

    // ── 复习检测：FSRS 自适应调度（无 FSRS 状态的文章回退模板间隔）──
    val fsrsStore = remember {
        FsrsStateStore.getInstance(context.filesDir.resolve("fsrs_state.json").absolutePath)
    }
    // 用户选的复习计划要真的参与判定：这里以前不传模板，兜底路径一律按 STANDARD 算，
    // 于是选「冲刺备考」后首页对存量老文章的提醒密度毫无变化，而统计页已经变快了 ——
    // 同一篇文章在两个界面给出相反结论。映射只有 ReviewTemplate.fromId 这一处。
    val reviewTemplateId by AppPrefs.reviewTemplateFlow.collectAsState()
    val reviewTemplate = remember(reviewTemplateId) { ReviewTemplate.fromId(reviewTemplateId) }
    // FSRS 状态后台加载：首帧先渲染，加载完成后刷新，避免同步读文件卡顿
    var fsrsStates by remember { mutableStateOf(fsrsStore.allStates()) }
    // 计划成员表（v3）：加入计划但还没练的文章也要进今日计划，否则「加入计划」只在任务流可见
    var fsrsEnrolled by remember { mutableStateOf(fsrsStore.enrolledArticles()) }
    // 暂停快照：任务流里暂停/改期后首页必须立刻按新状态重算（revision 驱动刷新）
    var pauses by remember { mutableStateOf(fsrsStore.pausedArticles()) }
    var sentenceStates by remember { mutableStateOf(fsrsStore.allSentenceStates()) }
    val pausedArticleIds = remember(pauses) { pauses.keys }
    val allArticlesPaused = articles.isNotEmpty() && articles.all { it.id in pausedArticleIds }
    val knowledgeCardEmptyHint = if (allArticlesPaused) {
        stringResource(com.ilyskyo.blancall.R.string.today_plan_empty_paused, articles.size)
    } else null
    val fsrsRevision by fsrsStore.revision.collectAsState()
    var fsrsReady by remember { mutableStateOf(HomeWarmCache.fsrsReady) }
    LaunchedEffect(fsrsRevision) {
        fsrsStore.awaitLoaded()
        fsrsStates = fsrsStore.allStates()
        pauses = fsrsStore.pausedArticles()
        sentenceStates = fsrsStore.allSentenceStates()
        fsrsEnrolled = fsrsStore.enrolledArticles()
        fsrsReady = true
        HomeWarmCache.fsrsReady = true
    }

    // ── 今日计划：唯一判定来自 StudyCoach.Snapshot，本页只取数与执行 ──
    val examEpochDay by ReminderPrefs.examEpochDayFlow.collectAsState()
    val goalMinutes by ReminderPrefs.goalMinutesFlow.collectAsState()
    val dailyPracticeGoal by ReminderPrefs.dailyPracticeGoalFlow.collectAsState()
    // 计划卡上的「今日目标」进度行是否显示（面板里可关；关掉不影响提醒口径）
    val showDailyGoalOnCard by ReminderPrefs.showDailyGoalOnCardFlow.collectAsState()
    var planNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            planNow = System.currentTimeMillis()
        }
    }
    // 跨午夜「今日一句 / 今日次数」自动换日：分钟 tick 里只有日历天变化才换 key
    val planDate = remember(planNow) { DayBucket.localDate(planNow) }

    // ── 知识卡片（每日一张）：按当前卡型与配置抽卡、同日幂等落盘 ──
    // 抽卡与状态推导全部在 IO 线程；随文章加载、FSRS 状态、配置变更、卡型切换与日历天变化自动刷新
    // （produceState 换 key 会取消上一轮，setTodayIfAbsent 保证同日只抽一次不重复落盘）。
    val knowledgeCardStore = remember { KnowledgeCardStore.getInstance(context.filesDir) }
    val knowledgeCardConfigStore = remember { KnowledgeCardConfigStore.getInstance(context.filesDir) }
    // 每篇文章的「当前配置」：有配置的文章只从配置抽卡，必须与卡片页用同一份数据，
    // 否则首页会抽出卡组里不存在的卡（或干脆抽不到卡）。
    // 暖回来先用上次的配置快照；只有配置真的被改过（Store 写盘修订号变化）或用户下拉刷新才重读磁盘。
    // 旧实现挂 ON_RESUME 每次回到首页都 ++ 并重读，切任何一页回来都多一次磁盘读与重算。
    var knowledgeCardConfigs by remember { mutableStateOf(HomeWarmCache.configs) }
    var knowledgeCardConfigsLoaded by remember { mutableStateOf(HomeWarmCache.configsLoaded) }
    val configStoreRevision by knowledgeCardConfigStore.revision.collectAsState()
    var loadedConfigRevision by remember { mutableStateOf(HomeWarmCache.configsRevision) }
    LaunchedEffect(configStoreRevision, refreshNonce) {
        if (knowledgeCardConfigsLoaded && loadedConfigRevision == configStoreRevision && refreshNonce == 0) {
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) { knowledgeCardConfigStore.selectedConfigs() }
        knowledgeCardConfigs = loaded
        knowledgeCardConfigsLoaded = true
        loadedConfigRevision = configStoreRevision
        HomeWarmCache.configs = loaded
        HomeWarmCache.configsLoaded = true
        HomeWarmCache.configsRevision = configStoreRevision
    }
    val knowledgeCardConfigsView = remember(knowledgeCardConfigs) {
        KnowledgeCardSession.configsOf(knowledgeCardConfigs)
    }
    val preferredCardKind by AppPrefs.knowledgeCardKindFlow.collectAsState()
    var knowledgeCardProbeDone by remember { mutableStateOf(HomeWarmCache.knowledgeProbeDone) }
    var knowledgeCardUi by remember { mutableStateOf(HomeWarmCache.knowledgeCardUi) }
    // 输入指纹：回到首页时若指纹没变（没练、没改配置、没跨天、没下拉刷新），直接复用缓存结果，不重读盘
    val knowledgeSignature = remember(
        articles, fsrsStates, pausedArticleIds, planDate, articlesReady,
        knowledgeCardConfigs, knowledgeCardConfigsLoaded, preferredCardKind,
    ) {
        arrayOf<Any?>(
            articles, fsrsStates, pausedArticleIds, planDate, articlesReady,
            knowledgeCardConfigs, knowledgeCardConfigsLoaded, preferredCardKind,
        ).contentHashCode()
    }
    LaunchedEffect(knowledgeSignature, refreshNonce) {
        if (!knowledgeCardConfigsLoaded) return@LaunchedEffect
        // refreshNonce 只在用户下拉刷新时非 0：那一次强制重算；之后回到首页仍是同一指纹，直接复用缓存
        if (refreshNonce == 0 && HomeWarmCache.knowledgeProbeDone &&
            HomeWarmCache.knowledgeSignature == knowledgeSignature
        ) {
            return@LaunchedEffect
        }
        if (articles.isEmpty()) {
            knowledgeCardUi = null
            // 空库也要等文章库读盘完成，才算「今天真的没有卡片」
            if (articlesReady) {
                knowledgeCardProbeDone = true
                HomeWarmCache.knowledgeProbeDone = true
                HomeWarmCache.knowledgeCardUi = null
                HomeWarmCache.knowledgeSignature = knowledgeSignature
            }
            return@LaunchedEffect
        }
        fsrsStore.awaitLoaded()
        val computed = withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val states = fsrsStore.allSentenceStates()
            // 每日卡与到期数共用同一个取数入口：首页与桌面组件不再各算一套。
            val today = KnowledgeCardSession.today(
                store = knowledgeCardStore,
                configs = knowledgeCardConfigsView,
                articles = articles,
                sentenceStates = states,
                now = now,
                excludedArticleIds = pausedArticleIds,
                preferredKind = preferredCardKind,
            )
            val snapshot = today.snapshot ?: return@withContext null
            val title = articles.firstOrNull { it.id == snapshot.articleId }?.title
                ?.takeIf { it.isNotBlank() } ?: snapshot.title
            val isQa = snapshot.kind == KnowledgeCardKind.QA
            KnowledgeCardDailyUi(
                key = snapshot.key,
                // 首页问答卡只露出问题，答案留给大卡片揭晓。
                text = if (isQa) snapshot.question.orEmpty() else snapshot.text,
                articleTitle = title,
                statusLine = knowledgeCardStatusLine(context, states[snapshot.key], now),
                pendingDueCount = today.pendingDue,
                kind = snapshot.kind,
                question = snapshot.question,
            )
        }
        knowledgeCardUi = computed
        knowledgeCardProbeDone = true
        HomeWarmCache.knowledgeProbeDone = true
        HomeWarmCache.knowledgeCardUi = computed
        HomeWarmCache.knowledgeSignature = knowledgeSignature
    }

    // ── 未完成练习：唯一扫描入口（原始事实；暂停/删除过滤在 Snapshot 内完成）──
    // 暖回来先用缓存列表顶上（就绪位保持 true，不闪加载态）；后台静默重扫，有变化才换新值。
    var resumablesScanDone by remember { mutableStateOf(HomeWarmCache.resumablesScanDone) }
    val rawResumables by produceState(HomeWarmCache.resumables, articles, articlesReady, fsrsRevision, refreshNonce) {
        if (!articlesReady) return@produceState
        if (articles.isEmpty()) {
            value = emptyList()
            resumablesScanDone = true
            HomeWarmCache.resumables = emptyList()
            HomeWarmCache.resumablesScanDone = true
            return@produceState
        }
        val scanned = withContext(Dispatchers.IO) { InProgressPracticeStore.scan(context.filesDir) }
        value = scanned
        resumablesScanDone = true
        HomeWarmCache.resumables = scanned
        HomeWarmCache.resumablesScanDone = true
    }
    // 首页所有数据卡就绪前显示加载态：空列表只是 StateFlow 初值，不能抢先把「暂无」说出口
    val homeDataReady = articlesReady && recordsReady && fsrsReady &&
        knowledgeCardProbeDone && resumablesScanDone

    // 静态部分按数据变化重算；分钟 tick 只重跑时间相关计数（不在 tick 里重扫记录）
    // sentenceStates 必须在 key 里：它是独立的 mutableState，body 直接读它算计划。
    // 漏掉它时，句子卡评完返回首页，prepared 不会重算 —— 「今天要练的任务」还挂着刚练过的句子。
    val prepared = remember(
        articles, allRecords, fsrsStates, fsrsEnrolled, pauses, reviewTemplate,
        rawResumables, knowledgeCardUi?.key, sentenceStates, knowledgeCardConfigsView,
    ) {
        StudyCoach.prepare(
            StudyCoach.Source(
                articles = articles,
                records = allRecords,
                states = fsrsStates,
                pauses = pauses,
                sentenceStates = sentenceStates,
                template = reviewTemplate,
                resumables = rawResumables,
                todayKnowledgeCardKey = knowledgeCardUi?.key,
                cardArticleIds = knowledgeCardConfigsView.cardArticleIds,
                configuredArticleIds = knowledgeCardConfigsView.configuredArticleIds,
                enrolled = fsrsEnrolled,
            )
        )
    }
    val snapshot = remember(prepared, planNow, goalMinutes, dailyPracticeGoal, examEpochDay) {
        StudyCoach.snapshot(
            prepared = prepared,
            now = planNow,
            goalMinutes = goalMinutes,
            dailyPracticeGoal = dailyPracticeGoal,
            examEpochDay = examEpochDay.takeIf { it > 0L },
        )
    }
    val todayPlan = remember(snapshot) { StudyCoach.buildPlan(snapshot.input) }

    // 首页卡片消费的派生列表：到期卡、继续卡与今日计划共用同一份过滤结果
    val dueArticles = remember(snapshot, articles) {
        val dueIds = snapshot.input.dueArticles.mapTo(HashSet()) { it.articleId }
        articles.filter { it.id in dueIds }
    }
    // 其中「加入计划但一次没练过」的：卡片标题和行尾动作要换成「开始」，不能叫「复习」
    val dueNewArticleIds = remember(snapshot) {
        snapshot.input.dueArticles.filter { !it.hasPractice }.mapTo(HashSet()) { it.articleId }
    }
    val resumables = remember(snapshot) {
        snapshot.resumables.map {
            ResumableItem(it.articleId, it.mode, it.answered, it.total, it.lastTime)
        }
    }

    // 从 ImportScreen 保存成功后返回时接收信号
    var showSaveSuccessDialog by remember { mutableStateOf(false) }
    var savedArticleId by remember { mutableLongStateOf(0L) }
    val subtitle by AppPrefs.subtitleFlow.collectAsState()
    // 模式选择弹窗
    var showModePicker by remember { mutableStateOf(false) }
    var pendingPracticeArticleId by remember { mutableLongStateOf(0L) }
    val savedStateHandle = navController.currentBackStackEntry?.savedStateHandle
    LaunchedEffect(savedStateHandle) {
        val saved = savedStateHandle?.get<Boolean>("articleSaved") ?: false
        if (saved) {
            savedStateHandle?.remove<Boolean>("articleSaved")
            savedArticleId = savedStateHandle?.get<Long>("savedArticleId") ?: 0L
            savedStateHandle?.remove<Long>("savedArticleId")
            showSaveSuccessDialog = true
        }
    }

    // 保存成功弹窗
    AnimatedOverlayPresence(visible = showSaveSuccessDialog) {
        BlancallAlertDialog(
            onDismissRequest = { showSaveSuccessDialog = false },
            shape = SmoothRoundedCornerShape(28.dp),
            textBottomSpacing = 0.dp,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 成功图标（与提取标题弹窗同规格）
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(SmoothRoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), SmoothRoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        AppIcon(
                            kind = AppIconKind.Celebrate,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(com.ilyskyo.blancall.R.string.save_succeeded),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.weight(1f))
                    // 右上角：x 关闭（+ 新建已删，与「继续导入」按钮功能重复）
                    IconButton(onClick = { showSaveSuccessDialog = false }) {
                        AppIcon(
                            kind = AppIconKind.Close,
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            contentDescription = stringResource(com.ilyskyo.blancall.R.string.close)
                        )
                    }
                }
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(com.ilyskyo.blancall.R.string.saved_next_prompt),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(20.dp))
                    // 主操作 + 次操作：同一行并排
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 开始练习
                        Button(
                            onClick = {
                                showSaveSuccessDialog = false
                                pendingPracticeArticleId = savedArticleId
                                showModePicker = true
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = SmoothRoundedCornerShape(14.dp)
                        ) {
                            Text(stringResource(com.ilyskyo.blancall.R.string.reader_start_practice))
                        }
                        // 继续导入
                        OutlinedButton(
                            onClick = {
                                showSaveSuccessDialog = false
                                navController.navigate(AppRoutes.IMPORT)
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = SmoothRoundedCornerShape(14.dp)
                        ) {
                            Text(stringResource(com.ilyskyo.blancall.R.string.continue_import))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {}
        )
    }

    // （图标选择与副标题编辑弹窗已收归设置页：首页顶栏移除后由设置页承担编辑入口）

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 毛玻璃氛围背景（背景色之上、内容之下）
        AmbientBackground()
        // 内层：首页内容（带安全区 padding），外层全屏 Box 承载 AmbientBackground 氛围背景
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
        // ── 下拉揭示层：内容跟手下移后露出的顶部空白区（位于内容层之下，被内容盖住）──
        //
        // 高度**固定**为行程上限：这一层在内容层之下，「还没揭示」的部分本来就被内容盖着，
        // 所以不需要跟着位移改高度。改造前这里是 `Modifier.height(homePullPx)` +
        // 在组合作用域读 `homePullOffset.value` —— 下拉的每一帧都在重组并重新测量整块首页，
        // 是全 app 最大的一笔逐帧布局开销（S4）。现在位移由内容层的 translationY 负责（绘相位），
        // 这一层只剩一个 alpha，且也在绘相位读。
        //
        // 存在与否用 derivedStateOf 收成布尔：只有「有没有露出」这个翻转才需要重组，
        // 位移每帧变化不再波及整块 Box。
        val pullRevealed = remember { derivedStateOf { homePullOffset.value > 0.5f } }
        if (pullRevealed.value) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(HOME_PULL_MAX)
                    .clipToBounds()
                    .graphicsLayer {
                        alpha = (homePullOffset.value / homePullMaxPx).coerceIn(0f, 1f)
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(16.dp))
                TopBarTitle(text = "Blancall")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    letterSpacing = 0.5.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Surface(
            modifier = Modifier
                // 内容宽上限：窄屏保持 600dp；宽屏放宽到 [GridMaxWidth]。（大屏自适应列数
                // 需要更宽画布，上限过窄会把卡片拉成 600dp 级扁条——真机反馈。）
                .widthIn(max = if (LocalIsLargeScreen) GridMaxWidth else 600.dp)
                .fillMaxSize()
                // 下拉跟手：内容整体下移，顶部露出品牌揭示区（揭示层在其下层绘制）
                .graphicsLayer { translationY = homePullOffset.value },
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // 双指统计：Initial pass **只观察不消费**，先于所有卡片刷新全局手指数。
                    // 没有它，第二根手指落在别的卡上时，当前卡的手势协程会误判为单指拖动。
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                homePointerCount.pressedPointers = e.changes.count { it.pressed }
                            }
                        }
                    }
                    // 松手兜底：嵌套滚动在「无速度慢松手」时不会派发 fling 阶段回调，
                    // 仅靠 onPreFling 复位会漏（真机：下拉后卡在露出态）——
                    // 这里在 Final pass **仅观察、不消费**：任何指针全部抬起/手势取消
                    // 且仍处于下拉位移状态时，立即回弹缩回。
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Final)
                                if (e.changes.none { it.pressed }) settleHomePull()
                            }
                        }
                    }
                    .nestedScroll(homePullConnection)
                    .nestedScroll(navBarScrollConn)
                    .verticalScroll(homeScrollState)
                    .padding(horizontal = 20.dp)
            ) {
            Spacer(Modifier.height(12.dp))

            // ── 搜索栏：常驻显示；右侧为「设置」入口（原「添加」键位）──
            // 首页不再有「添加」键：添加卡片由画布「＋」卡片承接，导入可从设置/文章列表页进入。
            HomeSearchBar(
                onSearch = { navController.navigate(AppRoutes.SEARCH) },
                onSettings = { navController.navigate(AppRoutes.SETTINGS) },
            )

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                thickness = 0.5.dp
            )
            Spacer(Modifier.height(18.dp))

            // ── 今日计划：一个入口、最多三件事，点第一条直接开练 ──
            TodayPlanCard(
                plan = todayPlan,
                dueArticleCount = snapshot.dueArticleCount,
                pausedArticleCount = snapshot.pausedArticleCount,
                allScheduledPaused = snapshot.allScheduledPaused,
                onOpenFlow = { navController.navigate(AppRoutes.STUDY_FLOW) },
                onStartItem = { item ->
                    when (item.kind) {
                        StudyCoach.Kind.RESUME ->
                            navController.navigate(AppRoutes.practice(item.articleId, resume = true))
                        StudyCoach.Kind.REVIEW_ARTICLE ->
                            navController.navigate(AppRoutes.practice(item.articleId, mode = "SENTENCE"))
                        // 加入计划但没练过：和复习同一个入口，都是一次整篇练习
                        StudyCoach.Kind.START_ARTICLE ->
                            navController.navigate(AppRoutes.practice(item.articleId, mode = "SENTENCE"))
                        StudyCoach.Kind.WEAK_ARTICLE ->
                            navController.navigate(
                                AppRoutes.practice(
                                    item.articleId,
                                    mode = "SENTENCE",
                                    sectionMode = "WEAKNESS",
                                )
                            )
                        StudyCoach.Kind.KNOWLEDGE_CARDS ->
                            navController.navigate(AppRoutes.knowledgeCards())
                        StudyCoach.Kind.MISTAKE_DRILL ->
                            navController.navigate(
                                if (item.articleId > 0) AppRoutes.mistakes(articleId = item.articleId)
                                else AppRoutes.mistakes()
                            )
                        StudyCoach.Kind.DAILY_GOAL ->
                            navController.navigateToTab(AppRoutes.LIST)
                    }
                },
                // 点卡片主体 → 英雄转场展开全部计划
                onOpenAll = { navController.navigate(AppRoutes.TODAY_PLAN) },
                todayPracticeCount = snapshot.input.todayPracticeCount,
                dailyPracticeGoal = dailyPracticeGoal,
                showDailyGoal = showDailyGoalOnCard,
                loading = !homeDataReady,
            )
            // 与下方卡片画布的间距 = 卡片与卡片的视觉间距（画布横向卡距 12dp）：
            // 7dp + 首行卡片槽位的纵向内缩 5dp（HomeCardCanvas.SLOT_INSET）= 12dp。
            Spacer(Modifier.height(7.dp))

            // 两条指引各指各的真实目标：非编辑态指第一张卡片、编辑态指「＋」按钮。
            // 二者按 editMode 互斥，不会同屏叠两个弹层。
            CoachMark(
                coachKey = "home_long_press_card",
                anchor = firstCardAnchor,
                title = stringResource(com.ilyskyo.blancall.R.string.coach_home_long_title),
                body = stringResource(com.ilyskyo.blancall.R.string.coach_home_long_body),
                shape = com.ilyskyo.blancall.ui.common.CoachShape.Card,
                enabled = !cardEditMode && homeCards.isNotEmpty(),
            )
            CoachMark(
                coachKey = "home_add_card_plus",
                anchor = addCardAnchor,
                title = stringResource(com.ilyskyo.blancall.R.string.coach_home_add_title),
                body = stringResource(com.ilyskyo.blancall.R.string.coach_home_add_body),
                shape = com.ilyskyo.blancall.ui.common.CoachShape.Card,
                enabled = cardEditMode,
            )

            // ── 首页卡片画布：网格布局，支持拖动换位 / 拉伸缩放 / 大头针固定 / 长按进入编辑态 ──
            // （布局状态与统计都已提到函数作用域，原因：悬浮层也要读）
            // 列数随可用宽度自适应（大屏多列；手机 2 列不变）——按画布实际内容宽折算，
            // 不依赖窗口宽近似（会多算侧栏宽度）。
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val hcGridWidth = if (maxWidth.value.isFinite()) maxWidth.value else 0f
            HomeCardCanvas(
                columns = homeGridColumns(hcGridWidth),
                pointerCount = homePointerCount,
                firstCardAnchor = firstCardAnchor,
                addButtonAnchor = addCardAnchor,
                cards = homeCards,
                editMode = cardEditMode,
                onCardsChange = { persistHomeCards(it) },
                onDeleteCard = { card -> persistHomeCards(homeCards.filterNot { it.id == card.id }) },
                onPinToggle = { card, row, col ->
                    persistHomeCards(
                        homeCards.map { c ->
                            when {
                                c.id != card.id -> c
                                c.pinned -> c.copy(pinned = false, lockRow = -1, lockCol = -1)
                                else -> c.copy(pinned = true, lockRow = row, lockCol = col)
                            }
                        }
                    )
                },
                onEditConfig = { card ->
                    homeScope.launch {
                        when (card.type) {
                            HomeLayoutStore.CardType.CUSTOM_CLOZE -> {
                                val aid = withContext(Dispatchers.IO) {
                                    findClozeConfigArticle(context.filesDir, card.articleId, card.refId)
                                }
                                if (aid != null) {
                                    navController.navigate(AppRoutes.customClozeEdit(aid, configId = card.refId))
                                }
                            }
                            HomeLayoutStore.CardType.CUSTOM_MASK -> {
                                val aid = withContext(Dispatchers.IO) {
                                    findMaskConfigArticle(context.filesDir, card.articleId, card.refId)
                                }
                                if (aid != null) {
                                    withContext(Dispatchers.IO) {
                                        MaskConfigStore.getInstance(context.filesDir).setSelected(aid, card.refId)
                                        // 只写目标文章的阅读设置（按文章独立；原写全局会污染其它文章）
                                        updateArticleReaderPrefs(
                                            ReaderPrefsStore.getInstance(context),
                                            aid
                                        ) { it.copy(occlusionCustomConfigId = card.refId, occlusionMode = "custom", occlusionEnabled = true) }
                                    }
                                    navController.navigate(AppRoutes.reader(aid))
                                }
                            }
                            else -> Unit
                        }
                    }
                },
                onAddCard = { showAddCardSheet = true },
                // 编辑态「管理最近文章」入口：一篇文章都没有时不展示该按钮
                onManageArticles = if (recentArticles.isEmpty()) null else {
                    { showManageArticlesSheet = true }
                },
                // 长按卡片进编辑态：交给画布内统一的手势实现（避免内层行级手势消费长按）
                onLongPressCard = { cardEditMode = true },
                modifier = Modifier.fillMaxWidth(),
                cardContent = { card ->
                    // 编辑态淡化卡面：角上的白钮必然会压住标题一角，内容淡下去后
                    // 视觉重心落在「白钮 + 点亮描环」上，不会显得内容被压坏。
                    // 淡到多少收在 Motion.editDimAlpha，**怎么淡**是 alpha 类 → tween：
                    // 改造前是 graphicsLayer(alpha = if (cardEditMode) 0.5f else 1f) 的布尔硬切，
                    // 进出编辑态时一叠卡片「唰」地暗掉/亮起，读起来像掉了一帧。
                    val editDimAlpha by animateFloatAsState(
                        targetValue = if (cardEditMode) Motion.editDimAlpha else 1f,
                        animationSpec = MotionFade.alpha(MotionFade.enter),
                        label = "cardEditDim"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(alpha = editDimAlpha)
                    ) {
                        HomeCardContent(
                            card = card,
                            articles = articles,
                            tagsByArticle = chipTagsByArticle,
                            dueArticles = dueArticles,
                            dueNewArticleIds = dueNewArticleIds,
                            dueOverdueCount = snapshot.overdueArticleCount,
                            dueTodayCount = (snapshot.dueArticleCount - snapshot.overdueArticleCount)
                                .coerceAtLeast(0),
                            onOpenDueList = { navController.navigate(AppRoutes.DUE_LIST) },
                            resumables = resumables,
                            recentArticles = recentArticles,
                            dateFormat = dateFormat,
                            onPracticeArticle = { id ->
                                pendingPracticeArticleId = id
                                showModePicker = true
                            },
                            onResumePractice = { item ->
                                navController.navigate(AppRoutes.practice(item.articleId, resume = true))
                            },
                            onOpenArticle = { article, anchor ->
                                navController.navigateReveal(AppRoutes.reader(article.id), anchor)
                            },
                            onOpenTag = { tagId -> navController.navigate(AppRoutes.tag(tagId)) },
                            onViewAllArticles = { navController.navigateToTab(AppRoutes.LIST) },
                            onAddArticle = { navController.navigate(AppRoutes.IMPORT) },
                            onOpenClozeConfig = { articleId, configId ->
                                navController.navigate(AppRoutes.practice(articleId, configId = configId))
                            },
                            onOpenMaskConfig = { articleId, _, anchor ->
                                navController.navigateReveal(AppRoutes.reader(articleId), anchor)
                            },
                            stats = homeStats,
                            onOpenStats = { navController.navigateToTab(AppRoutes.OVERVIEW) },
                            knowledgeCardUi = knowledgeCardUi?.copy(
                                pendingDueCount = snapshot.knowledgeCardOtherDue
                            ),
                            knowledgeCardEmptyHint = knowledgeCardEmptyHint,
                            onOpenKnowledgeCard = { anchor ->
                                // 空态把用户直接送到真正能解决它的地方：
                                // 没文章 → 导入；全暂停 → 任务流恢复；其余 → 大卡片空态会解释范围。
                                // articlesReady 之前不响应：加载中不是「没文章」。
                                when {
                                    !articlesReady -> Unit
                                    knowledgeCardUi == null && articles.isEmpty() ->
                                        navController.navigate(AppRoutes.IMPORT)
                                    knowledgeCardUi == null && allArticlesPaused ->
                                        navController.navigate(AppRoutes.STUDY_FLOW)
                                    else -> {
                                        // 带 focus 进入：点哪张就打开哪张，不再落回「首个未评」。
                                        val key = knowledgeCardUi?.key
                                        val route = if (key.isNullOrBlank()) AppRoutes.knowledgeCards()
                                        else AppRoutes.knowledgeCards(focus = Uri.encode(key))
                                        navController.navigateReveal(route, anchor)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            dataReady = homeDataReady,
                        )
                    }
                }
            )
            } // close BoxWithConstraints（画布列数测量）
            // 底部只留呼吸间距：导航栏改为「滚动/长按自动收起」（滚到底时已让位），
            // 不再需要 96/168dp 的避让留白（用户要求：取消一切为导航栏预留的底距）。
            Spacer(Modifier.height(16.dp))

            // ── 添加卡片：由画布顶部「+」唤起，列出未加入的系统卡与全部自定义配置 ──
            AnimatedOverlayPresence(
                visible = showAddCardSheet,
                onExitFinished = {
                    if (pendingArticlePicker) {
                        pendingArticlePicker = false
                        showArticlePickerSheet = true
                    }
                },
            ) {
                val systemAddable = listOf(
                    Triple(
                        HomeLayoutStore.CardType.DUE,
                        stringResource(com.ilyskyo.blancall.R.string.add_card_due_label),
                        stringResource(com.ilyskyo.blancall.R.string.add_card_due_desc)
                    ),
                    Triple(
                        HomeLayoutStore.CardType.CONTINUE,
                        stringResource(com.ilyskyo.blancall.R.string.add_card_continue_label),
                        stringResource(com.ilyskyo.blancall.R.string.add_card_continue_desc)
                    ),
                    Triple(
                        HomeLayoutStore.CardType.RECENT,
                        stringResource(com.ilyskyo.blancall.R.string.add_card_recent_label),
                        stringResource(com.ilyskyo.blancall.R.string.add_card_recent_desc)
                    ),
                    Triple(
                        HomeLayoutStore.CardType.ARTICLE,
                        stringResource(com.ilyskyo.blancall.R.string.article_cards_title),
                        stringResource(com.ilyskyo.blancall.R.string.add_card_article_desc)
                    ),
                    Triple(
                        HomeLayoutStore.CardType.KNOWLEDGE_CARD,
                        stringResource(com.ilyskyo.blancall.R.string.knowledge_cards),
                        stringResource(com.ilyskyo.blancall.R.string.add_card_knowledge_card_desc)
                    ),
                    Triple(
                        HomeLayoutStore.CardType.STATS,
                        stringResource(com.ilyskyo.blancall.R.string.study_data),
                        stringResource(com.ilyskyo.blancall.R.string.add_card_stats_desc)
                    ),
                    Triple(
                        HomeLayoutStore.CardType.GLOBAL_STATS,
                        stringResource(com.ilyskyo.blancall.R.string.global_data),
                        stringResource(com.ilyskyo.blancall.R.string.add_card_global_desc)
                    ),
                    Triple(
                        HomeLayoutStore.CardType.ADD_ARTICLE,
                        stringResource(com.ilyskyo.blancall.R.string.add_article),
                        stringResource(com.ilyskyo.blancall.R.string.add_card_article_entry_desc)
                    )
                ).filter { (t, _, _) ->
                    // 文章卡片可以放多张（每篇一张）：只要还有未添加的文章就始终可选
                    if (t == HomeLayoutStore.CardType.ARTICLE) {
                        articles.any { a ->
                            homeCards.none { it.id == HomeLayoutStore.articleCardId(a.id) }
                        }
                    } else {
                        homeCards.none { it.type == t }
                    }
                }
                val customAddable by produceState<List<HomeLayoutStore.Card>>(emptyList(), homeCards, articles) {
                    value = withContext(Dispatchers.IO) {
                        collectAddableCustomCards(
                            context.filesDir,
                            homeCards.map { it.id }.toSet(),
                            articles.map { it.id }.toSet()
                        )
                    }
                }
                HomeAddCardSheet(
                    sheetState = addCardSheetState,
                    systemAddable = systemAddable,
                    customAddable = customAddable,
                    onDismiss = { showAddCardSheet = false },
                    onAddSystem = { type ->
                        if (type == HomeLayoutStore.CardType.ARTICLE) {
                            // 文章卡片先选文章：等当前面板播完退场，再弹出选择文章面板
                            pendingArticlePicker = true
                            showAddCardSheet = false
                        } else {
                            val cardId = when (type) {
                                HomeLayoutStore.CardType.DUE -> HomeLayoutStore.CARD_ID_DUE
                                HomeLayoutStore.CardType.CONTINUE -> HomeLayoutStore.CARD_ID_CONTINUE
                                HomeLayoutStore.CardType.RECENT -> HomeLayoutStore.CARD_ID_RECENT
                                HomeLayoutStore.CardType.KNOWLEDGE_CARD -> HomeLayoutStore.CARD_ID_KNOWLEDGE_CARD
                                HomeLayoutStore.CardType.STATS -> HomeLayoutStore.CARD_ID_STATS
                                HomeLayoutStore.CardType.GLOBAL_STATS -> HomeLayoutStore.CARD_ID_GLOBAL_STATS
                                else -> HomeLayoutStore.CARD_ID_ADD
                            }
                            persistHomeCards(homeCards + HomeLayoutStore.Card(cardId, type))
                        }
                    },
                    onAddCustom = { c -> persistHomeCards(homeCards + c) },
                )
            }
            Spacer(Modifier.height(14.dp))

        }
    }

        } // 内层首页内容 Box 闭合

        // ── 悬浮层：不随首页内容滚动（底栏可见时自动落在其上方）──

        // 编辑态底栏已自动收起（见 NavBarAutoHide）：按钮要从「栏上安全距」落到贴底小距。
        // 补间的是 translationY 而不是 padding：padding 每帧重测这块悬浮层，translation 只重绘；
        // 位移仍走弹簧（barAvoidTravel 是 NoBouncy 档——避让动作自己晃会读成卡顿）。
        val doneButtonDrop by animateDpAsState(
            targetValue = if (navBarAutoHidden) 0.dp else -(FLOATING_BOTTOM_PADDING - DONE_BUTTON_DOCKED_BOTTOM),
            animationSpec = Motion.barAvoidTravel(),
            label = "doneButtonDrop",
        )

        // ① 编辑态「完成」：旧版内联在画布下方，要滚到底才能看到、还会被导航栏遮住
        AnimatedVisibility(
            visible = cardEditMode,
            enter = fadeIn(MotionFade.alpha(MotionFade.enter)) +
                slideInVertically(Motion.sheetSlide()) { it / 2 },
            exit = fadeOut(MotionFade.alpha(MotionFade.exit)) +
                slideOutVertically(Motion.sheetSlide()) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp)
                .padding(bottom = DONE_BUTTON_DOCKED_BOTTOM)
                .navigationBarsPadding()
                .graphicsLayer { translationY = doneButtonDrop.toPx() },
        ) {
            Button(
                onClick = { cardEditMode = false },
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .height(50.dp),
                shape = SmoothRoundedCornerShape(16.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp),
            ) {
                // 系统黑体（SansSerif）：主操作按钮，不用主题的楷体/衬线体
                Text(
                    stringResource(com.ilyskyo.blancall.R.string.done),
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = FontFamily.SansSerif,
                )
            }
        }

        // ② 学习数据弹窗：做完一次新练习、且首页没有「学习数据」卡片时弹出（有卡片则不弹，信息不重复）
        AnimatedVisibility(
            visible = showStatsPopup && !cardEditMode,
            enter = fadeIn(MotionFade.alpha(MotionFade.enter)) +
                slideInVertically(Motion.sheetSlide()) { it / 3 },
            exit = fadeOut(MotionFade.alpha(MotionFade.exit)) +
                slideOutVertically(Motion.sheetSlide()) { it / 3 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp)
                .padding(bottom = FLOATING_BOTTOM_PADDING)
                .navigationBarsPadding(),
        ) {
            StatsPopupCard(
                practices = totalPractices,
                rate = overallRate,
                blanks = totalBlanks,
                onViewDetails = {
                    showStatsPopup = false
                    navController.navigateToTab(AppRoutes.OVERVIEW)
                },
                onDismiss = { showStatsPopup = false },
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
            )
        }

    }

    // ── 「选择文章」底部面板：添加卡片 → 文章卡片，点选一篇文章单独成一张卡 ──
    AnimatedOverlayPresence(visible = showArticlePickerSheet) {
        HomeArticlePickerSheet(
            sheetState = articlePickerSheetState,
            articles = articles,
            isAdded = { a -> homeCards.any { it.id == HomeLayoutStore.articleCardId(a.id) } },
            onDismiss = { showArticlePickerSheet = false },
            onPick = { a ->
                val newId = HomeLayoutStore.articleCardId(a.id)
                if (homeCards.none { it.id == newId }) {
                    persistHomeCards(
                        homeCards + HomeLayoutStore.Card(
                            id = newId,
                            type = HomeLayoutStore.CardType.ARTICLE,
                            refId = a.id,
                            // 默认一行高：「小小的」紧凑形态（slim 行完整展示标题/字符数/摘要/日期/练习）
                            rowSpan = 1,
                            title = a.title,
                        )
                    )
                }
                showArticlePickerSheet = false
            },
        )
    }

    // ── 「管理最近文章」底部面板：编辑态入口，逐条从首页移除（仅首页隐藏，不删文章）──
    // 原「长按文章行 → 从首页删除」已下线：它与「长按卡片进编辑态」互相打架（用户反馈「一些卡片长按无效」）
    AnimatedOverlayPresence(visible = showManageArticlesSheet) {
        val maxPanelHeight = with(LocalDensity.current) {
            LocalWindowInfo.current.containerSize.height.toDp()
        } * 0.55f
        GlassModalBottomSheet(
            onDismissRequest = { showManageArticlesSheet = false },
            sheetState = manageArticlesSheetState,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 28.dp)
            ) {
                Text(
                    stringResource(com.ilyskyo.blancall.R.string.manage_recent_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(com.ilyskyo.blancall.R.string.manage_recent_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxPanelHeight)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (recentArticles.isEmpty()) {
                        Text(
                            stringResource(com.ilyskyo.blancall.R.string.nothing_to_remove),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        recentArticles.forEach { article ->
                            ManageArticleRow(
                                title = article.title,
                                subtitle = buildString {
                                    if (article.author.isNotBlank()) {
                                        append(article.author.trim()).append(" · ")
                                    }
                                    append(dateFormat.format(Date(article.updatedAt)))
                                },
                                onRemove = { AppPrefs.hideArticleFromHome(article.id) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = { showManageArticlesSheet = false },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(com.ilyskyo.blancall.R.string.done), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    // 模式选择弹窗：常驻组件，内部状态控制显隐，保证退场动画完整播放
    PracticeModePickerSheet(
        visible = showModePicker,
        // Rect.Zero = 无有效锚点 → 传 null 走屏幕中心伪锚点（居中弹出）
        articleTitle = articles.firstOrNull { it.id == pendingPracticeArticleId }?.title,
        tableArticle = articles.firstOrNull { it.id == pendingPracticeArticleId }?.isTable == true,
        onDismiss = { showModePicker = false },
        onModeSelected = { sel ->
            showModePicker = false
            if (pendingPracticeArticleId > 0) {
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
}

