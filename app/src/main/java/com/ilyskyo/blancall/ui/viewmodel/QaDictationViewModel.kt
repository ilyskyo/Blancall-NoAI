// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ilyskyo.blancall.R
import com.ilyskyo.blancall.algorithm.AnswerChecker
import com.ilyskyo.blancall.algorithm.BlancallGenerator
import com.ilyskyo.blancall.algorithm.DictationScorer
import com.ilyskyo.blancall.algorithm.FsrsEngine
import com.ilyskyo.blancall.algorithm.QaDictationScoring
import com.ilyskyo.blancall.data.model.PracticeMode
import com.ilyskyo.blancall.data.model.PracticeRecord
import com.ilyskyo.blancall.data.repository.ArticleRepository
import com.ilyskyo.blancall.data.repository.KnowledgeCardConfigStore
import com.ilyskyo.blancall.data.repository.FsrsStateStore
import com.ilyskyo.blancall.data.repository.QaSessionStore
import com.ilyskyo.blancall.data.repository.RecordRepository
import com.ilyskyo.blancall.data.repository.ReviewLogStore
import com.ilyskyo.blancall.data.repository.ReviewSource
import com.ilyskyo.blancall.ui.theme.AppPrefs
import com.ilyskyo.blancall.ui.theme.ReminderPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 「问答默写」的会话状态机：勾选问答卡 → 逐卡默写 → 反向默写同款判分 → 汇总落库。
 *
 * 与 [PracticeViewModel] 刻意分开：问答默写是「逐卡提交 + 逐卡结果」，
 * 而挖空练习是「一次提交判全部空」；塞进同一个 VM 会把两套状态机缠在一起。
 *
 * 记忆状态仍以「一张问答卡」为单位，写回 [FsrsStateStore] 的 `s:-id:custom` 键；
 * 复习日志用 [ReviewSource.QA_DICTATION] 标注来源。
 */
class QaDictationViewModel(application: Application) : AndroidViewModel(application) {

    enum class Phase { LOADING, PICK, PRACTICE, RESULT, EMPTY, FAILED }

    /** 勾选页/作答页共用的一张卡（answer 只在该卡提交后用于判分，不在勾选页展示） */
    data class CardItem(
        val id: Long,
        val articleId: Long,
        val question: String,
        val answer: String,
        /** true = 归属当前文章；false = 通用卡（articleId=0） */
        val articleScoped: Boolean,
    )

    /** 上一场没结算的会话：已提交张数 / 总张数（从 `qa_session.json` 恢复出来的） */
    data class ResumeInfo(val done: Int, val total: Int)

    data class UiState(
        val phase: Phase = Phase.LOADING,
        val articleId: Long = 0L,
        val articleTitle: String = "",
        val items: List<CardItem> = emptyList(),
        val selectedIds: Set<Long> = emptySet(),
        val queue: List<Long> = emptyList(),
        val cursor: Int = 0,
        val input: String = "",
        val outcome: QaDictationScoring.CardOutcome? = null,
        val outcomes: List<QaDictationScoring.CardOutcome> = emptyList(),
        val summary: QaDictationScoring.SessionSummary? = null,
        val busy: Boolean = false,
        val resultSaved: Boolean = false,
        val errorRes: Int? = null,
        /** 每张已提交卡的评级（AGAIN/HARD/GOOD/EASY 的 value） */
        val ratings: Map<Long, Int> = emptyMap(),
        /** 非空 = 勾选页顶部要提示「上次练到一半，可接着练」 */
        val resume: ResumeInfo? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val app = application
    private val articleRepository =
        ArticleRepository(application.filesDir.resolve("articles.json").absolutePath)
    private val configStore = KnowledgeCardConfigStore.getInstance(application.filesDir)
    private val fsrsStore =
        FsrsStateStore.getInstance(application.filesDir.resolve("fsrs_state.json").absolutePath)
    private val recordRepository =
        RecordRepository.getInstance(application.filesDir.resolve("records.json").absolutePath)
    private val sessionStore = QaSessionStore.getInstance(application.filesDir)

    private var fullItems: List<CardItem> = emptyList()
    private var clausesByCardId: MutableMap<Long, List<String>> = mutableMapOf()
    private var loadedArticleIds: List<Long> = emptyList()
    private var currentArticleIds: List<Long> = emptyList()

    /** 磁盘上那一场未结算的会话（读到就算，用户点「接着练」才真正启用） */
    private var pendingSession: QaSessionStore.Session? = null

    /**
     * 已提交卡的作答原文：cardId → 用户输入。
     *
     * 落盘只存原文、不存分数 —— 恢复时用同一套算法重算，算法调过之后旧会话依然自洽。
     */
    private val submittedInputs = linkedMapOf<Long, String>()

    /** 已累计的作答时长（含上次被杀之前的那几段）；结算时作为练习记录时长 */
    private var sessionElapsedMs: Long = 0L

    /** 本段连续作答的计时起点；0 = 当前不在计时 */
    private var activeSince: Long = 0L

    /** 进入页面时加载一次；重复调用（旋转/重组）不重排，避免清掉已勾选状态 */
    fun load(articleId: Long) = load(listOf(articleId))

    /** 组级问答默写：合并多篇文章当前配置里的自定义问答卡。 */
    fun load(articleIds: List<Long>) {
        val ids = articleIds.filter { it > 0L }.distinct().sorted()
        if (ids.isEmpty()) {
            // 路由参数缺失（articleId=0）或组内文章全被删除：不能停在 LOADING 转圈，
            // 直接进入空态，让用户看到「没有可练的卡」并可返回。
            loadedArticleIds = emptyList()
            currentArticleIds = emptyList()
            _state.value = UiState(phase = Phase.EMPTY)
            return
        }
        if (ids == loadedArticleIds) return
        loadedArticleIds = ids
        currentArticleIds = ids
        viewModelScope.launch {
            val primaryId = ids.first()
            _state.value = UiState(phase = Phase.LOADING, articleId = primaryId)
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val perArticle = ids.map { id ->
                        val title = articleRepository.getArticleById(id)?.title.orEmpty()
                        val config = configStore.selectedConfig(id)
                        Triple(id, title, config)
                    }
                    // 只有「同一入口 + 真有已提交的卡」才提示续练：换一篇文章进来时
                    // 不打扰用户，磁盘上的会话也留着（他可能只是先去看别的）
                    val session = runCatching { sessionStore.read() }.getOrNull()
                        ?.takeIf { it.articleIds == ids && it.done > 0 }
                    perArticle to session
                }.getOrNull()
            }
            if (loaded == null) {
                _state.value = UiState(phase = Phase.FAILED, articleId = primaryId)
                return@launch
            }
            val (perArticle, session) = loaded
            // 只认当前配置里的 CUSTOM 条目；通用问答卡存放在 articleId=0 的配置里。
            // 按文章顺序 + 配置条目顺序取卡，保证同一篇文章的问答卡顺序稳定。
            val articleItems = perArticle.flatMap { (articleId, _, config) ->
                config?.entries.orEmpty()
                    .filter { it.type == KnowledgeCardConfigStore.EntryType.CUSTOM }
                    .mapNotNull { entry ->
                        val id = KnowledgeCardConfigStore.cardIdFromKey(entry.key)
                            ?: return@mapNotNull null
                        CardItem(
                            id = id,
                            articleId = articleId,
                            question = entry.question,
                            answer = entry.answer,
                            articleScoped = true,
                        )
                    }
            }.distinctBy { it.id }
            val generalItems = withContext(Dispatchers.IO) {
                configStore.selectedConfig(0L)?.entries.orEmpty()
                    .filter { it.type == KnowledgeCardConfigStore.EntryType.CUSTOM }
                    .mapNotNull { entry ->
                        val id = KnowledgeCardConfigStore.cardIdFromKey(entry.key)
                            ?: return@mapNotNull null
                        CardItem(
                            id = id,
                            articleId = 0L,
                            question = entry.question,
                            answer = entry.answer,
                            articleScoped = false,
                        )
                    }
            }.distinctBy { it.id }
            fullItems = articleItems + generalItems.filter { g -> articleItems.none { it.id == g.id } }
            pendingSession = session
            if (fullItems.isEmpty()) {
                pendingSession = null
                _state.value = UiState(
                    phase = Phase.EMPTY,
                    articleId = primaryId,
                    articleTitle = perArticle.firstOrNull()?.second.orEmpty(),
                )
                return@launch
            }
            _state.value = UiState(
                phase = Phase.PICK,
                articleId = primaryId,
                articleTitle = perArticle.firstOrNull()?.second.orEmpty(),
                items = fullItems,
                // 默认只勾本文章卡片；通用卡由用户主动勾选。只有通用卡时才全选。
                selectedIds = articleItems.ifEmpty { fullItems }.mapTo(LinkedHashSet()) { it.id },
                resume = session?.let { ResumeInfo(done = it.done, total = it.total) },
            )
        }
    }

    /** 从「去创建问答卡」返回后重载一次 */
    fun reload() {
        loadedArticleIds = emptyList()
        if (currentArticleIds.isNotEmpty()) load(currentArticleIds)
    }

    /** 只在空态/失败态重载：页面恢复时调用，不打扰进行中的练习 */
    fun reloadIfEmpty() {
        val phase = _state.value.phase
        if (phase == Phase.EMPTY || phase == Phase.FAILED) reload()
    }

    fun toggle(id: Long) {
        val cur = _state.value
        if (cur.phase != Phase.PICK) return
        val next = cur.selectedIds.toMutableSet()
        if (!next.add(id)) next.remove(id)
        _state.value = cur.copy(selectedIds = next)
    }

    fun selectAll() {
        val cur = _state.value
        if (cur.phase != Phase.PICK) return
        _state.value = cur.copy(selectedIds = cur.items.mapTo(LinkedHashSet()) { it.id })
    }

    fun deselectAll() {
        val cur = _state.value
        if (cur.phase != Phase.PICK) return
        _state.value = cur.copy(selectedIds = emptySet())
    }

    /** 开始 / 再练一轮：沿用当前勾选 */
    fun start() {
        val cur = _state.value
        if (cur.selectedIds.isEmpty()) return
        val queue = fullItems.filter { it.id in cur.selectedIds }.map { it.id }
        if (queue.isEmpty()) return
        clausesByCardId = mutableMapOf()
        submittedInputs.clear()
        pendingSession = null
        sessionElapsedMs = 0L
        activeSince = System.currentTimeMillis()
        // 用户选择重新开始：上一次没结算的存档当场作废，免得下次进来又被问一次
        runCatching { sessionStore.clear() }
        _state.value = cur.copy(
            phase = Phase.PRACTICE,
            queue = queue,
            cursor = 0,
            input = "",
            outcome = null,
            outcomes = emptyList(),
            summary = null,
            busy = false,
            resultSaved = false,
            errorRes = null,
            ratings = emptyMap(),
            resume = null,
        )
    }

    /**
     * 「接着练」：用磁盘上的快照重建已提交的卡，停在下标第一张没答的卡上。
     *
     * 不读磁盘里存的分数（那里只有作答原文）：判分与评级都按当前算法重算，
     * 于是「算法调整过」与「会话是旧版写的」这两件事不会打架。
     */
    fun resumeSession() {
        val cur = _state.value
        val session = pendingSession ?: return
        if (cur.phase != Phase.PICK || cur.busy) return
        val cardById = session.cards.associateBy { it.id }
        val queue = session.queue.filter { it in cardById }
        if (queue.isEmpty()) {
            discardSession()
            return
        }
        _state.value = cur.copy(busy = true, errorRes = null)
        viewModelScope.launch {
            val rebuilt = withContext(Dispatchers.Default) {
                runCatching {
                    val useSimilarity = AppPrefs.useSimilarityRating
                    val outcomes = ArrayList<QaDictationScoring.CardOutcome>(queue.size)
                    val ratings = LinkedHashMap<Long, Int>()
                    val clausesById = HashMap<Long, List<String>>()
                    queue.forEachIndexed { index, cardId ->
                        val input = session.inputs[cardId] ?: return@forEachIndexed
                        val card = cardById.getValue(cardId)
                        val clauses = BlancallGenerator.splitDictationClauses(card.answer)
                        val check = AnswerChecker.checkDictation(clauses, input)
                        val sim = DictationScorer.score(card.answer, input)
                        clausesById[cardId] = clauses
                        outcomes += QaDictationScoring.CardOutcome(
                            cardId = cardId,
                            articleId = card.articleId,
                            cardIndex = index,
                            check = check,
                            similarity = sim,
                            clauseCount = clauses.size,
                        )
                        ratings[cardId] = ratingFor(
                            similarity = sim,
                            accuracy = check.overallScore,
                            useSimilarityRating = useSimilarity,
                            strongHinted = false,
                        ).value
                    }
                    Triple(outcomes, ratings, clausesById)
                }.getOrNull()
            }
            if (rebuilt == null) {
                // 快照损坏、或判分本身抛异常：丢掉这份会话，别让每次进来都提示一次
                runCatching { sessionStore.clear() }
                pendingSession = null
                _state.value = _state.value.copy(
                    busy = false,
                    resume = null,
                    errorRes = R.string.qa_dictation_failed,
                )
                return@launch
            }
            val (outcomes, ratings, clausesById) = rebuilt
            clausesByCardId = clausesById.toMutableMap()
            fullItems = queue.map { id ->
                val c = cardById.getValue(id)
                CardItem(
                    id = c.id,
                    articleId = c.articleId,
                    question = c.question,
                    answer = c.answer,
                    articleScoped = c.articleScoped,
                )
            }
            submittedInputs.clear()
            queue.forEach { id -> session.inputs[id]?.let { submittedInputs[id] = it } }
            pendingSession = null
            sessionElapsedMs = session.elapsedMs
            activeSince = System.currentTimeMillis()
            val allDone = outcomes.size == queue.size
            _state.value = _state.value.copy(
                phase = Phase.PRACTICE,
                items = fullItems,
                selectedIds = queue.toCollection(LinkedHashSet()),
                queue = queue,
                // 全部答完就停在最后一张的判分上，按「完成」直接结算
                cursor = if (allDone) queue.lastIndex else outcomes.size,
                input = if (allDone) session.inputs[queue.last()].orEmpty() else "",
                outcome = if (allDone) outcomes.last() else null,
                outcomes = outcomes,
                ratings = ratings,
                resume = null,
                busy = false,
                errorRes = null,
            )
        }
    }

    /** 「丢弃」：删掉未结算的存档，勾选页不再提示 */
    fun discardSession() {
        pendingSession = null
        runCatching { sessionStore.clear() }
        val cur = _state.value
        if (cur.phase == Phase.PICK) _state.value = cur.copy(resume = null)
    }

    fun updateInput(text: String) {
        val cur = _state.value
        if (cur.phase != Phase.PRACTICE || cur.outcome != null) return
        _state.value = cur.copy(input = text)
    }

    /** 提交当前卡：后台判分，结果立刻回到 UI */
    fun submitCurrent() {
        val cur = _state.value
        if (cur.busy || cur.phase != Phase.PRACTICE || cur.outcome != null) return
        val cardId = cur.queue.getOrNull(cur.cursor) ?: return
        val card = fullItems.firstOrNull { it.id == cardId } ?: return
        val input = cur.input
        if (input.isBlank()) return
        _state.value = cur.copy(busy = true, errorRes = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val clauses = BlancallGenerator.splitDictationClauses(card.answer)
                    val check = AnswerChecker.checkDictation(clauses, input)
                    val sim = DictationScorer.score(card.answer, input)
                    Triple(clauses, check, sim)
                }.getOrNull()
            }
            if (result == null) {
                _state.value = _state.value.copy(busy = false, errorRes = R.string.qa_dictation_failed)
                return@launch
            }
            val (clauses, check, sim) = result
            clausesByCardId[cardId] = clauses
            val outcome = QaDictationScoring.CardOutcome(
                cardId = cardId,
                articleId = card.articleId,
                cardIndex = cur.cursor,
                check = check,
                similarity = sim,
                clauseCount = clauses.size,
            )
            val rating = ratingFor(
                similarity = sim,
                accuracy = check.overallScore,
                useSimilarityRating = AppPrefs.useSimilarityRating,
                strongHinted = false,
            )
            val now = System.currentTimeMillis()
            submittedInputs[cardId] = input
            if (activeSince > 0L) {
                sessionElapsedMs += (now - activeSince).coerceAtLeast(0L)
                activeSince = now
            }
            _state.value = _state.value.copy(
                busy = false,
                outcome = outcome,
                outcomes = _state.value.outcomes + outcome,
                ratings = _state.value.ratings + (cardId to rating.value),
            )
            // 每提交一张就落盘一次：进程被杀时最多丢掉「正在作答的这一张」
            persistSession()
        }
    }

    /**
     * 把「卡快照 + 队列 + 已提交的作答原文」写进 `qa_session.json`。
     *
     * 写盘是后台保障，失败只吞异常 —— 不能反过来把正常作答卡住。
     */
    private fun persistSession() {
        val cur = _state.value
        if (cur.queue.isEmpty()) return
        val session = QaSessionStore.Session(
            articleIds = currentArticleIds,
            cards = fullItems.map {
                QaSessionStore.Card(
                    id = it.id,
                    articleId = it.articleId,
                    question = it.question,
                    answer = it.answer,
                    articleScoped = it.articleScoped,
                )
            },
            queue = cur.queue,
            inputs = LinkedHashMap(submittedInputs),
            elapsedMs = sessionElapsedMs,
        )
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { sessionStore.write(session) } }
        }
    }

    /** 本场已作答时长：累计值 + 当前这一段（不含应用被杀期间的离线时间） */
    private fun sessionDurationMs(): Long {
        val current = if (activeSince > 0L) {
            (System.currentTimeMillis() - activeSince).coerceAtLeast(0L)
        } else {
            0L
        }
        return sessionElapsedMs + current
    }

    /** 下一题；最后一题自动结算 */
    fun next() {
        val cur = _state.value
        if (cur.outcome == null || cur.busy) return
        if (cur.cursor < cur.queue.lastIndex) {
            _state.value = cur.copy(cursor = cur.cursor + 1, input = "", outcome = null)
        } else {
            finalize()
        }
    }

    /** 中途「结束本次」：只结算已经提交的卡；一张都没提交则回勾选页 */
    fun finishEarly() {
        val cur = _state.value
        if (cur.busy) return
        if (cur.outcomes.isEmpty()) {
            submittedInputs.clear()
            sessionElapsedMs = 0L
            activeSince = 0L
            runCatching { sessionStore.clear() }
            _state.value = cur.copy(
                phase = Phase.PICK,
                queue = emptyList(),
                cursor = 0,
                input = "",
                outcome = null,
            )
            return
        }
        finalize()
    }

    /** 结果页「再练一轮」 */
    fun restart() {
        start()
    }

    /**
     * 结算：写一条 [PracticeRecord] + 批量推进每张卡的句子级 FSRS 状态。
     *
     * 顺序：先插入记录拿 id，再写状态与复习日志（日志要带 recordId）。
     * 失败只吞异常，不影响结果页展示 —— 与 [PracticeViewModel] 同一条原则。
     */
    private fun finalize() {
        val cur = _state.value
        if (cur.busy || cur.outcomes.isEmpty()) return
        val outcomes = cur.outcomes
        val summary = QaDictationScoring.summarize(outcomes)
        // 冻结计时：结算后停在结果页的这段不算练习时长
        sessionElapsedMs = sessionDurationMs()
        activeSince = 0L
        val duration = sessionElapsedMs
        _state.value = cur.copy(
            phase = Phase.RESULT,
            summary = summary,
            busy = true,
            errorRes = null,
        )
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                val ok = runCatching {
                    val useSimilarity = AppPrefs.useSimilarityRating
                    val sessionRating = ratingFor(
                        similarity = summary.similarity,
                        accuracy = summary.accuracy,
                        useSimilarityRating = useSimilarity,
                        strongHinted = false,
                    )
                    // 单篇：归属该文章；多篇（组级）：articleId=-1 + sourceArticleIds，
                    // 与跨文练习同一口径，避免整组记录全算到第一篇文章头上。
                    val sourceArticleIds = outcomes.map { it.articleId }
                        .filter { it > 0L }
                        .distinct()
                    val recordArticleId = when {
                        sourceArticleIds.size > 1 -> -1L
                        sourceArticleIds.size == 1 -> sourceArticleIds.first()
                        // 只有通用问答卡：不归属任何文章，避免污染某一篇的统计
                        else -> 0L
                    }
                    val record = PracticeRecord(
                        articleId = recordArticleId,
                        sourceArticleIds = if (sourceArticleIds.size > 1) sourceArticleIds else emptyList(),
                        mode = PracticeMode.QA.name,
                        totalBlanks = summary.totalClauses,
                        correctCount = summary.correctCount,
                        mistakes = QaDictationScoring.mergeMistakes(outcomes, clausesByCardId),
                        duration = duration,
                        similarity = summary.similarity,
                        rating = sessionRating.value,
                    )
                    val inserted = recordRepository.insert(record)
                    val ratings = outcomes.associate { outcome ->
                        // 每张卡单独评级：一张卡里的句子没写对，不应拖累同场其它卡
                        KnowledgeCardConfigStore.keyFor(outcome.cardId) to ratingFor(
                            similarity = outcome.similarity,
                            accuracy = outcome.check.overallScore,
                            useSimilarityRating = useSimilarity,
                            strongHinted = false,
                        )
                    }
                    applySentenceRatings(
                        store = fsrsStore,
                        reviewLogFile = File(app.filesDir, ReviewLogStore.FILE_NAME),
                        ratings = ratings,
                        source = ReviewSource.QA_DICTATION,
                        recordId = inserted.id,
                        // 与句子卡共用一张卡：默写评完也要能在句子卡回看里高亮本次评级
                        markLastRating = true,
                    )
                    true
                }.getOrDefault(false)
                // 这一场已经结算过（成功或失败都算）：留着存档只会让用户再练一遍、
                // 把同一批评级重复推给 FSRS
                runCatching { sessionStore.clear() }
                submittedInputs.clear()
                ok
            }
            ReminderPrefs.recordStudyToday()
            if (saved) AppPrefs.noteDonationCompletion()
            _state.value = _state.value.copy(busy = false, resultSaved = saved)
        }
    }
}
