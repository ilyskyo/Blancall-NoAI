// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.statistics

import android.content.Context
import android.content.res.Resources
import androidx.compose.runtime.*
import com.ilyskyo.blancall.algorithm.AchievementManager
import com.ilyskyo.blancall.algorithm.ArticleMemoryPredictor
import com.ilyskyo.blancall.algorithm.ArticleMemoryReads
import com.ilyskyo.blancall.algorithm.DayBucket
import com.ilyskyo.blancall.algorithm.ForgettingPredictor
import com.ilyskyo.blancall.algorithm.FsrsEngine
import com.ilyskyo.blancall.algorithm.MemoryModelConfig
import com.ilyskyo.blancall.algorithm.MistakeNotebook
import com.ilyskyo.blancall.algorithm.ReviewTemplate
import com.ilyskyo.blancall.algorithm.SentenceSelector
import com.ilyskyo.blancall.algorithm.StudyCoach
import com.ilyskyo.blancall.algorithm.TagOps
import com.ilyskyo.blancall.data.model.Article
import com.ilyskyo.blancall.data.model.PracticeRecord
import com.ilyskyo.blancall.data.model.toErrorType
import com.ilyskyo.blancall.data.repository.AchievementTimelineStore
import com.ilyskyo.blancall.data.repository.ArticleRepository
import com.ilyskyo.blancall.data.repository.FsrsStateStore
import com.ilyskyo.blancall.data.repository.InProgressPracticeStore
import com.ilyskyo.blancall.data.repository.KnowledgeCardConfigStore
import com.ilyskyo.blancall.data.repository.KnowledgeCardStore
import com.ilyskyo.blancall.data.repository.RecordRepository
import com.ilyskyo.blancall.data.repository.TagStore
import com.ilyskyo.blancall.ui.common.rememberConfirmHaptic
import com.ilyskyo.blancall.ui.common.rememberDataReady
import com.ilyskyo.blancall.ui.theme.AppPrefs
import com.ilyskyo.blancall.ui.theme.ReminderPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Overview 页的数据与派生状态快照。
 *
 * 这是「页面模型」，不是「页面 UI 状态」：对话框、手势位移、列表锚点仍留在 OverviewScreen。
 * 这里的每个字段都是只读快照 —— 把 UI 控制状态也塞进来，只会换来一个谁都能改的上帝对象。
 */
internal class OverviewState internal constructor(
    val allRecords: List<PracticeRecord>,
    val recordsReady: Boolean,
    val articleRepo: ArticleRepository,
    val articles: List<Article>,
    val dailyGoal: Int,
    val tagStats: List<TagOps.TagStat>,
    val todayKey: LocalDate,
    val countByDate: Map<LocalDate, Int>,
    val stats: OverviewStats,
    val streakFromRecords: Int,
    val longestFromRecords: Int,
    val crossArticlePractices: Int,
    val totalReadingSeconds: Long,
    val fsrsReady: Boolean,
    val predictions: List<ForgettingPredictor.Prediction>,
    val dueSoonAll: List<ForgettingPredictor.Prediction>,
    val dueSoon: List<ForgettingPredictor.Prediction>,
    val adaptiveIds: Set<Long>,
    val sentenceStats: SentenceMemoryStats,
    val weakness: WeaknessProfile,
    val unresolvedMistakes: Int,
    val todaySnapshot: StudyCoach.Snapshot,
    val todayPlan: StudyCoach.Plan,
    val achievements: List<AchievementManager.Achievement>,
    val achievedAt: Map<String, Long>,
    val justUnlocked: List<String>,
    val weakTitles: Map<Long, String>,
    val onUnlockedDismissed: () -> Unit,
)

/**
 * 每次组合构建一次页面模型。所有 remember key 都与原先内联版本逐字一致，
 * 因此重算时机（含跨午夜刷新）保持不变。
 */
@Composable
internal fun rememberOverviewState(context: Context, resources: Resources): OverviewState {
    val recordRepo = remember {
        RecordRepository.getInstance(context.filesDir.resolve("records.json").absolutePath)
    }
    val allRecords by recordRepo.records.collectAsState()
    // 记录库异步读盘：首帧空表只是初值，不能显示「暂无练习数据」
    val recordsReady = rememberDataReady(
        load = { recordRepo.awaitLoaded() },
        hasStoredData = { recordRepo.records.value.isNotEmpty() },
        hasObservedData = { allRecords.isNotEmpty() },
    )
    val articleRepo = remember { ArticleRepository.getInstance(context.filesDir.resolve("articles.json").absolutePath) }
    val articles by articleRepo.allArticles.collectAsState(initial = emptyList())
    // 连续天数的两个数都从练习记录反推（DayBucket），不再读 ReminderPrefs 的计数器：
    // 那个计数器只由「提交成功」自增、从不回推，清过数据/导过备份/换过机之后它会停在
    // 一个无据可查的数字上，而同一屏的「今日次数」「日历热力图」全是按记录算的。
    val dailyGoal by ReminderPrefs.dailyPracticeGoalFlow.collectAsState()
    val templateId by AppPrefs.reviewTemplateFlow.collectAsState()

    // ── 文章标签：「标签分布」聚合（多标签文章计入各自标签；跨文练习−1 无单篇归属自然排除）──
    val tagStore = remember { TagStore.getInstance(context.filesDir) }
    val tagData by tagStore.data.collectAsState()
    // 首次进入 priming：IO 读盘 → 发布 StateFlow
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { tagStore.snapshot() } }
    val tagStats = remember(articles, allRecords, tagData) {
        TagOps.aggregateTagStats(articles, allRecords, tagData)
    }

    // 当前复习模板
    val template = remember(templateId) { ReviewTemplate.fromId(templateId) }

    // 页面开着跨过午夜时，「今日次数」与「到期数」必须跟着换天：原先 today 和 nowTs 都取在
    // remember{} 内部、key 只有数据集合，于是整屏数字会冻在昨天。ticker 按分钟检查，
    // 只有真的换了日历天才让 stats 重算（不是每分钟全量重扫）。
    var todayKey by remember { mutableStateOf(LocalDate.now()) }
    var nowTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            val d = LocalDate.now()
            if (d != todayKey) todayKey = d
            nowTick = System.currentTimeMillis()
        }
    }

    // 学习日历的区间可以是任意天数（近一年 = 365 天），不能再复用 stats 里那 84 天的定长数组，
    // 单独建一张「日期 → 次数」的表，由区间去查。
    val countByDate = remember(allRecords) {
        allRecords.groupingBy { DayBucket.localDate(it.timestamp) }.eachCount()
    }

    // 错误类型单次聚合：供下方 stats 与 weakness 共用，避免重复 flatMap + 多次 count 扫描。
    // 必须经 toErrorType() 归一再计数：落盘的是字符串，而盘上出现过枚举里没有的名字（INCORRECT），
    // 不归一时那一类错误在「共 N 处」里有数、在五个桶里却一个都不显示。
    val mistakeAgg = remember(allRecords) {
        val counts = HashMap<String, Int>(6)
        var total = 0
        allRecords.forEach { r ->
            r.mistakes.forEach { m ->
                counts.merge(m.errorType.toErrorType().name, 1, Int::plus)
                total++
            }
        }
        counts to total
    }

    // ── 全量统计聚合：仅在 allRecords 变化或跨午夜时重算 ──
    val stats = remember(allRecords, todayKey) {
        computeOverviewStats(allRecords, todayKey, mistakeAgg)
    }

    // 连续天数：以练习记录反推。ReminderPrefs 那个计数器只由「提交成功」自增、从不回推，
    // 所以删过记录、换过时区、或某天没练而计数器没归零时，它会一直显示一个无据可查的数字，
    // 而同一屏上「今日次数」「日历热力图」却是从记录算的 —— 三个数各说各话。
    // 「历史最长」同样反推：它原先读那个计数器，于是徽章在发奖时信一套真相、页面显示时信另一套。
    val studiedDays = remember(allRecords) {
        allRecords.mapTo(mutableSetOf()) { DayBucket.localDate(it.timestamp) }
    }
    val streakFromRecords = remember(studiedDays, todayKey) {
        DayBucket.consecutiveDays(studiedDays, todayKey)
    }
    val longestFromRecords = remember(studiedDays) { DayBucket.longestRun(studiedDays) }

    // 跨文复习（articleId=-1）计入总量、趋势与热力图，却被单篇统计刻意排除（它没有单篇归属）。
    // 页面里必须写出来，否则「总次数」和「覆盖文章数 ×各篇次数」永远对不上且无人解释。
    val crossArticlePractices = remember(allRecords, todayKey) {
        allRecords.count {
            it.articleId <= 0L && it.timestamp >= DayBucket.startOfLastDays(todayKey, 14)
        }
    }

    // 累计阅读时长（秒）：跨所有文章汇总沉浸阅读模式记录
    val totalReadingSeconds = remember(articles) {
        articles.sumOf { AppPrefs.getReadingSeconds(it.id) }
    }

    // ── 遗忘曲线预测：FSRS 自适应调度（无 FSRS 状态的文章回退模板）──
    val fsrsStore = remember {
        FsrsStateStore.getInstance(context.filesDir.resolve("fsrs_state.json").absolutePath)
    }
    // FSRS 状态后台加载：首帧先渲染，加载完成后刷新，避免同步读文件卡顿导致预测短暂失真
    var fsrsStates by remember { mutableStateOf(fsrsStore.allStates()) }
    // 句子卡片（每日一句）的句子级状态：同源加载，供「句子记忆」统计块使用
    var sentenceStates by remember { mutableStateOf(fsrsStore.allSentenceStates()) }
    // 暂停中的文章：预测与句子到期数都不再把它们读成「该复习」
    var pausedArticleIds by remember { mutableStateOf(fsrsStore.pausedArticleIds()) }
    var pauses by remember { mutableStateOf(fsrsStore.pausedArticles()) }
    // 计划成员表（v3）：还没练过的计划文章也要参与「下一步」推导
    var enrolled by remember { mutableStateOf(fsrsStore.enrolledArticles()) }
    var fsrsReady by remember { mutableStateOf(false) }
    val fsrsRevision by fsrsStore.revision.collectAsState()
    LaunchedEffect(fsrsRevision) {
        fsrsStore.awaitLoaded()
        fsrsStates = fsrsStore.allStates()
        sentenceStates = fsrsStore.allSentenceStates()
        pausedArticleIds = fsrsStore.pausedArticleIds()
        pauses = fsrsStore.pausedArticles()
        enrolled = fsrsStore.enrolledArticles()
        fsrsReady = true
    }
    // nowTick 必须进 key：predict() 内部自己取 System.currentTimeMillis()，
    // 旧实现只随数据变化重算，页面跨午夜后「今天到期」不会升级成「已逾期」。
    val predictions = remember(
        articles, allRecords, template, fsrsStates, sentenceStates, pausedArticleIds, enrolled, nowTick
    ) {
        if (MemoryModelConfig.model == ArticleMemoryReads.Model.SENTENCE_PROJECTION) {
            ArticleMemoryPredictor.predict(
                articles = articles,
                allRecords = allRecords,
                template = template,
                legacyStates = fsrsStates,
                sentenceStates = sentenceStates,
                pausedIds = pausedArticleIds,
                enrolledAt = enrolled,
                now = nowTick,
            )
        } else {
            ForgettingPredictor.predict(articles, allRecords, template, fsrsStates, pausedArticleIds)
        }
    }
    val dueSoonAll = remember(predictions) { ForgettingPredictor.dueSoon(predictions) }
    val dueSoon = remember(dueSoonAll) { dueSoonAll.take(5) }
    // LEGACY：篇级 FSRS 状态才算自适应；PROJECTION：有句级状态的也算。
    val adaptiveIds = remember(fsrsStates, sentenceStates) {
        val ids = fsrsStates.filterValues { it.reviewCount > 0 }.keys.toMutableSet()
        if (MemoryModelConfig.model == ArticleMemoryReads.Model.SENTENCE_PROJECTION) {
            sentenceStates.forEach { (key, state) ->
                if (state.reviewCount > 0) {
                    SentenceSelector.articleIdOf(key)?.let(ids::add)
                }
            }
        }
        ids
    }

    // ── 句子记忆统计：取自句子级 FSRS 状态，留存率口径与文章一致（同函数同参数）──
    val sentenceStats = remember(sentenceStates, nowTick, pausedArticleIds) {
        val seen = sentenceStates.values.filter { it.reviewCount > 0 }
        val reviews = seen.sumOf { it.reviewCount }
        val lapses = seen.sumOf { it.lapses }
        val nowTs = nowTick
        SentenceMemoryStats(
            learnedCount = seen.size,
            reviews = reviews,
            lapseRate = if (reviews > 0) lapses.toFloat() / reviews else 0f,
            avgRetention = if (seen.isEmpty()) 0f
            else (seen.sumOf { FsrsEngine.retentionRate(it, nowTs) } / seen.size).toFloat(),
            dueCount = sentenceStates.count { (key, state) ->
                state.reviewCount > 0 && nowTs >= state.due &&
                    SentenceSelector.articleIdOf(key) !in pausedArticleIds
            },
        )
    }

    // ── 弱点画像：六维度错误占比 ──
    val weakness = remember(mistakeAgg) {
        val total = mistakeAgg.second.coerceAtLeast(1)
        WeaknessProfile(
            typo = (mistakeAgg.first["TYPO"] ?: 0).toFloat() / total,
            glyph = (mistakeAgg.first["GLYPH_CONFUSED"] ?: 0).toFloat() / total,
            missing = (mistakeAgg.first["MISSING"] ?: 0).toFloat() / total,
            extra = (mistakeAgg.first["EXTRA"] ?: 0).toFloat() / total,
            order = (mistakeAgg.first["WRONG_ORDER"] ?: 0).toFloat() / total,
            incorrect = (mistakeAgg.first["INCORRECT"] ?: 0).toFloat() / total,
            totalMistakes = mistakeAgg.second
        )
    }

    // 错题本入口：未攻克数量与错题本页同一口径（MistakeNotebook），不在界面另算一次
    val unresolvedMistakes = remember(allRecords) {
        MistakeNotebook.entries(allRecords, onlyUnresolved = true).size
    }

    // ── 今日工作快照：统计页「下一步」与首页今日计划共用同一份取数与过滤 ──
    val rawResumables by produceState(emptyList(), articles) {
        value = if (articles.isEmpty()) emptyList()
        else withContext(Dispatchers.IO) { InProgressPracticeStore.scan(context.filesDir) }
    }
    // 只读今日知识卡片的键（不调用 ensureToday，统计页不负责抽卡）
    val todayKnowledgeCardKey by produceState<String?>(null, todayKey) {
        value = withContext(Dispatchers.IO) {
            KnowledgeCardStore.getInstance(context.filesDir).today()
                ?.takeIf { it.date == todayKey.toString() }?.key
        }
    }
    // 配置卡键 → 文章 id：问答卡的到期数不能漏（键里没有可解析的文章 id）。
    var configRevision by remember { mutableIntStateOf(0) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) configRevision++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var configuredArticleIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val knowledgeCardArticleIds by produceState<Map<String, Long>>(emptyMap(), configRevision) {
        value = withContext(Dispatchers.IO) {
            val configs = KnowledgeCardConfigStore.getInstance(context.filesDir).selectedConfigs()
            configuredArticleIds = configs.keys
            buildMap {
                configs.forEach { (articleId, cfg) ->
                    cfg.entries.forEach { put(it.key, articleId) }
                }
            }
        }
    }
    val todayPrepared = remember(
        articles, allRecords, fsrsStates, pauses, sentenceStates, enrolled, template,
        rawResumables, todayKnowledgeCardKey, knowledgeCardArticleIds, configuredArticleIds,
    ) {
        StudyCoach.prepare(
            StudyCoach.Source(
                articles = articles,
                records = allRecords,
                states = fsrsStates,
                pauses = pauses,
                sentenceStates = sentenceStates,
                template = template,
                resumables = rawResumables,
                todayKnowledgeCardKey = todayKnowledgeCardKey,
                cardArticleIds = knowledgeCardArticleIds,
                configuredArticleIds = configuredArticleIds,
                enrolled = enrolled,
            )
        )
    }
    val todaySnapshot = remember(todayPrepared, nowTick, dailyGoal) {
        StudyCoach.snapshot(
            prepared = todayPrepared,
            now = nowTick,
            dailyPracticeGoal = dailyGoal,
        )
    }
    val todayPlan = remember(todaySnapshot) { StudyCoach.buildPlan(todaySnapshot.input) }

    // ── 成就徽章 ──
    val achievements = remember(allRecords, longestFromRecords, sentenceStats) {
        AchievementManager.evaluate(
            allRecords, longestFromRecords,
            // 记忆向那一族的输入：与「句子记忆」卡同一份数据，不另算一套口径
            AchievementManager.MemoryStats(
                learnedSentences = sentenceStats.learnedCount,
                avgRetention = if (sentenceStats.learnedCount > 0) sentenceStats.avgRetention else null,
                dueSentences = sentenceStats.dueCount
            )
        )
    }
    // 解锁时刻：派生只管「是不是」，这张表只管「什么时候」（见 AchievementTimelineStore）。
    // 记不上盘也不影响徽章本身，所以整段都放在 IO + 失败容忍里。
    val achievementTimeline = remember { AchievementTimelineStore.getInstance(context.filesDir) }
    var achievedAt by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var justUnlocked by remember { mutableStateOf<List<String>>(emptyList()) }
    val unlockHaptic = rememberConfirmHaptic()
    LaunchedEffect(achievements) {
        val unlocked = achievements.filter { it.unlocked }.map { it.id }.toSet()
        val fresh = withContext(Dispatchers.IO) { achievementTimeline.recordUnlocked(unlocked) }
        achievedAt = withContext(Dispatchers.IO) { achievementTimeline.snapshot() }
        if (fresh.isNotEmpty()) {
            // 解锁是低频事件，不会变成通知噪音；给一次触感 + 卡内一行提示就够，不弹层
            justUnlocked = fresh.toList()
            unlockHaptic()
        }
    }

    // 易错文章标题解析（异步）
    var weakTitles by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    LaunchedEffect(stats) {
        val ids = stats.weakestArticles.map { it.articleId }
        val titles = withContext(Dispatchers.IO) {
            ids.associateWith { id ->
                articleRepo.getArticleById(id)?.title ?: resources.getString(com.ilyskyo.blancall.R.string.ov_article_fallback, id)
            }
        }
        weakTitles = titles
    }


    return OverviewState(
        allRecords = allRecords,
        recordsReady = recordsReady,
        articleRepo = articleRepo,
        articles = articles,
        dailyGoal = dailyGoal,
        tagStats = tagStats,
        todayKey = todayKey,
        countByDate = countByDate,
        stats = stats,
        streakFromRecords = streakFromRecords,
        longestFromRecords = longestFromRecords,
        crossArticlePractices = crossArticlePractices,
        totalReadingSeconds = totalReadingSeconds,
        fsrsReady = fsrsReady,
        predictions = predictions,
        dueSoonAll = dueSoonAll,
        dueSoon = dueSoon,
        adaptiveIds = adaptiveIds,
        sentenceStats = sentenceStats,
        weakness = weakness,
        unresolvedMistakes = unresolvedMistakes,
        todaySnapshot = todaySnapshot,
        todayPlan = todayPlan,
        achievements = achievements,
        achievedAt = achievedAt,
        justUnlocked = justUnlocked,
        weakTitles = weakTitles,
        onUnlockedDismissed = { justUnlocked = emptyList() },
    )
}
