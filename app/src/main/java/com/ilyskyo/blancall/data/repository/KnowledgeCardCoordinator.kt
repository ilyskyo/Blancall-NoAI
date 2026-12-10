// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import com.ilyskyo.blancall.algorithm.FsrsEngine
import com.ilyskyo.blancall.algorithm.SentenceSelector
import com.ilyskyo.blancall.data.model.Article
import com.ilyskyo.blancall.data.model.KnowledgeCardKind
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

/**
 * 「知识卡片」编排器：把抽句纯逻辑（[SentenceSelector]）、每日快照（[KnowledgeCardStore]）
 * 与句子级 FSRS 状态（[FsrsStateStore]）串起来，供首页小卡片与大卡片界面调用。
 *
 * 职责边界：
 * - 抽句/队列只做**只读推导**，唯一写盘点是 [ensureToday] 的"今日快照"；
 * - 全部方法为普通（非挂起）函数，调用方在 IO 线程执行（文件读写都很小）。
 *
 * 卡型：
 * - [KnowledgeCardKind.SENTENCE]：句子卡片（原句、补全卡）；
 * - [KnowledgeCardKind.QA]：问答卡片（配置里的 CUSTOM 条目）。
 * 队列同时携带卡型，界面按“卡型”过滤；`question != null` 只表示“有提示”，
 * 不能拿来判断卡型（句子卡片也可能带“补全：…”提示）。
 */
object KnowledgeCardCoordinator {

    /** 大卡片队列中的一张卡（记忆状态由界面从 [FsrsStateStore.allSentenceStates] 快照读取） */
    data class QueueItem(
        val key: String,
        val articleId: Long,
        val title: String,
        /** 要背的答案；句子卡片就是句文，问答卡片就是答案文本 */
        val text: String,
        /** 是否为"今日句"（队列首位置顶项） */
        val isToday: Boolean,
        /** 正面提示；null = 无提示的普通句子卡片 */
        val question: String? = null,
        /** 卡型：句子卡片 / 问答卡片 */
        val kind: KnowledgeCardKind = KnowledgeCardKind.SENTENCE,
    ) {
        val hasPrompt: Boolean get() = question != null
    }

    /**
     * 当前配置里的一张卡（由 [KnowledgeCardConfigStore] 的条目转换而来）。
     * key 直接沿用句子态键，所以改问题/答案不会重置学习进度。
     */
    data class DeckCard(
        val key: String,
        val question: String?,
        val answer: String,
        val kind: KnowledgeCardKind,
    )

    /** 今天的日期键（yyyy-MM-dd，系统默认时区；与 FSRS 同日判定/连续天数统计同口径） */
    fun dateKey(now: Long): String =
        Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toString()

    /**
     * 确保"今日卡片"已抽取（幂等，按卡型偏好）：
     * - 同日且校验通过且卡型符合当前偏好 → 直接返回已有快照；
     * - 同日但失效（文章被删/句文被编辑/配置卡片被删）→ 覆盖重抽；
     * - 优先当前卡型；该卡型在本范围没有任何卡时，回退到另一种卡型；
     * - 卡内优先级：到期 → 未学过 → 已学未到期；零候选（无文章/无合格卡）返回 null（空态）。
     *
     * @param configsByArticle 每篇文章的当前配置卡组；有配置的文章只从配置抽卡，
     *   没有配置的文章按文章原句自动抽句子卡片。
     * @param preferredKind 用户在「卡型」里选择的类型；优先满足，无卡时回退另一种。
     */
    fun ensureToday(
        store: KnowledgeCardStore,
        articles: List<Article>,
        sentenceStates: Map<String, FsrsEngine.CardState>,
        now: Long = System.currentTimeMillis(),
        rng: Random = Random.Default,
        excludedArticleIds: Set<Long> = emptySet(),
        configsByArticle: Map<Long, List<DeckCard>> = emptyMap(),
        preferredKind: KnowledgeCardKind = KnowledgeCardKind.SENTENCE,
    ): KnowledgeCardStore.Snapshot? {
        val pool = if (excludedArticleIds.isEmpty()) articles
        else articles.filterNot { it.id in excludedArticleIds }
        if (pool.isEmpty()) return null
        val date = dateKey(now)
        val cur = store.today()?.takeIf { it.date == date }
        val resolved = cur?.let { resolveToday(it, pool, configsByArticle) }
        // 常见路径：同一天、快照仍有效、卡型也符合偏好 —— 直接返回，不再为全库生成候选。
        // 首页会在每次 FSRS 变化时重入这里；大库里“每次评级都全量切句”是实打实的掉帧来源。
        if (resolved != null && resolved.kind == preferredKind) return resolved

        // 走到这里才需要知道“偏好卡型到底有没有卡”（换卡型/首抽/快照失效）。
        val candidates = buildDailyCandidates(pool, sentenceStates, configsByArticle)
        val preferredAvailable = candidates.any { it.kind == preferredKind }
        val targetKind = if (preferredAvailable) preferredKind else otherKind(preferredKind)
        if (resolved != null && resolved.kind == targetKind) return resolved
        val target = candidates.filter { it.kind == targetKind }
        if (target.isEmpty()) {
            if (cur != null) store.clear()
            return null
        }

        val pick = target.asSequence()
            .filter { it.hasState && it.due <= now }
            .minByOrNull { it.due }
            ?: target.filter { !it.hasState }.randomOrNull(rng)
            ?: target.filter { it.hasState }.randomOrNull(rng)
            ?: return null
        val title = pool.firstOrNull { it.id == pick.articleId }?.title.orEmpty()
        val snapshot = KnowledgeCardStore.Snapshot(
            date = date,
            key = pick.key,
            articleId = pick.articleId,
            text = pick.text,
            start = pick.start,
            end = pick.end,
            title = title,
            kind = pick.kind,
            question = pick.question,
        )
        return if (cur != null) store.replaceToday(snapshot) else store.setTodayIfAbsent(date, snapshot)
    }

    /** 内部候选：带卡型与抽取分类所需的记忆状态信息。 */
    private data class DailyCandidate(
        val articleId: Long,
        val key: String,
        val text: String,
        val start: Int,
        val end: Int,
        val question: String?,
        val kind: KnowledgeCardKind,
        /** 状态到期时刻；无状态时为 [Long.MAX_VALUE] */
        val due: Long,
        val hasState: Boolean,
    )

    private fun otherKind(kind: KnowledgeCardKind): KnowledgeCardKind = when (kind) {
        KnowledgeCardKind.SENTENCE -> KnowledgeCardKind.QA
        KnowledgeCardKind.QA -> KnowledgeCardKind.SENTENCE
    }

    /** 按文章生成每日候选：有配置只从配置取卡，无配置按合格原句取卡。 */
    private fun buildDailyCandidates(
        articles: List<Article>,
        sentenceStates: Map<String, FsrsEngine.CardState>,
        configsByArticle: Map<Long, List<DeckCard>>,
    ): List<DailyCandidate> {
        val out = ArrayList<DailyCandidate>()
        for (article in articles) {
            val deck = configsByArticle[article.id]
            if (deck != null) {
                for (card in deck) {
                    val state = sentenceStates[card.key]
                    out += DailyCandidate(
                        articleId = article.id,
                        key = card.key,
                        text = card.answer,
                        start = -1,
                        end = -1,
                        question = card.question?.takeIf { it.isNotBlank() },
                        kind = card.kind,
                        due = state?.due ?: Long.MAX_VALUE,
                        hasState = state != null,
                    )
                }
            } else {
                for (pick in SentenceSelector.candidates(article)) {
                    val state = sentenceStates[pick.key]
                    out += DailyCandidate(
                        articleId = article.id,
                        key = pick.key,
                        text = pick.text,
                        start = pick.start,
                        end = pick.end,
                        question = null,
                        kind = KnowledgeCardKind.SENTENCE,
                        due = state?.due ?: Long.MAX_VALUE,
                        hasState = state != null,
                    )
                }
            }
        }
        return out
    }

    /**
     * 校验并校正今日快照：
     * - 有当前配置的文章：键必须仍在配置里，答案/问题/卡型以配置为准（改答案不丢学习进度）；
     * - 无配置的文章：只接受句子卡片，且句文仍在正文中（编辑/删除即失效）。
     */
    private fun resolveToday(
        s: KnowledgeCardStore.Snapshot,
        pool: List<Article>,
        configsByArticle: Map<Long, List<DeckCard>>,
    ): KnowledgeCardStore.Snapshot? {
        val article = pool.firstOrNull { it.id == s.articleId } ?: return null
        val deck = configsByArticle[article.id]
        if (deck != null) {
            val card = deck.firstOrNull { it.key == s.key } ?: return null
            return s.copy(
                text = card.answer,
                question = card.question?.takeIf { it.isNotBlank() },
                kind = card.kind,
                start = -1,
                end = -1,
                title = article.title.takeIf { it.isNotBlank() } ?: s.title,
            )
        }
        if (s.kind != KnowledgeCardKind.SENTENCE) return null
        if (s.text.isBlank() || !article.content.contains(s.text)) return null
        return s.copy(title = article.title.takeIf { it.isNotBlank() } ?: s.title)
    }

    /**
     * 构建大卡片会话队列：今日句置顶 → 全部到期句（按逾期升序）→ **全部未学过的新句**
     * （文章顺序 × 句序）。
     *
     * 新句必须入队（用户要求：所有句子都要能抽到，「记完一个还有下一个直到全记完」）——
     * 旧实现只排「今日 + 到期」，首次使用 / 新文章反复打开都只有 1 张卡，复习推进不下去。
     * 已学过的句子不在此列（等 FSRS 到期再入队，即间隔复习语义）；文章范围由调用方过滤
     * （标签筛选 = 用户选定的抽句范围）。
     *
     * 到期句/新句的句文均按「文章全文切句」反查（每篇文章只切一次）；
     * 反查失败（文章被删/句文被编辑）的到期项跳过展示（状态保留，不静默删数据）。
     *
     * @param includeAllLearned 主动复习（用户自己点「复习」/ 完成页「再复习一轮」）：true 时改为
     *   **全量队列**（已学过含未到期的句子按「最久未复习优先」排前，新句按文章顺序接后）；
     *   false（默认）= 日常间隔复习语义。
     */
    fun buildQueue(
        store: KnowledgeCardStore,
        articles: List<Article>,
        sentenceStates: Map<String, FsrsEngine.CardState>,
        now: Long = System.currentTimeMillis(),
        includeAllLearned: Boolean = false,
        excludedArticleIds: Set<Long> = emptySet(),
        deckCardsByArticle: Map<Long, List<DeckCard>> = emptyMap(),
    ): List<QueueItem> {
        val pool = if (excludedArticleIds.isEmpty()) articles
        else articles.filterNot { it.id in excludedArticleIds }
        val poolIds = pool.mapTo(HashSet()) { it.id }
        // 有当前配置的文章：它的卡只从配置里来，文章原句不再自动混入。
        val configuredIds = deckCardsByArticle.keys
        val deckByKey = HashMap<String, Pair<Long, DeckCard>>()
        deckCardsByArticle.forEach { (aid, cards) ->
            if (aid in poolIds) cards.forEach { deckByKey[it.key] = aid to it }
        }
        fun titleOf(aid: Long): String =
            if (aid > 0L) pool.firstOrNull { it.id == aid }?.title.orEmpty() else ""
        fun deckItem(aid: Long, card: DeckCard, today: Boolean = false) = QueueItem(
            key = card.key,
            articleId = aid,
            title = titleOf(aid),
            text = card.answer,
            isToday = today,
            question = card.question?.takeIf { it.isNotBlank() },
            kind = card.kind,
        )
        val out = ArrayList<QueueItem>()
        // 今日卡必须进队列（哪怕它已学未到期）：它是首页每日卡片的落点。
        // 有当前配置的文章只认配置里的卡；无配置的文章仍按正文校验。
        val todaySnap = store.today()?.takeIf { it.articleId !in excludedArticleIds }
        val todayDeck = todaySnap?.let { deckByKey[it.key] }
        val today = todaySnap?.takeIf {
            todayDeck != null || (it.articleId !in configuredIds && validate(it, pool))
        }
        if (today != null) {
            val deckCard = todayDeck?.second
            val title = titleOf(today.articleId).takeIf { it.isNotBlank() } ?: today.title
            out += QueueItem(
                key = today.key,
                articleId = today.articleId,
                title = title,
                text = deckCard?.answer ?: today.text,
                isToday = true,
                question = deckCard?.question?.takeIf { it.isNotBlank() } ?: today.question,
                kind = deckCard?.kind ?: today.kind,
            )
        }
        val seen = HashSet<String>(out.size * 2 + 16)
        out.forEach { seen.add(it.key) }

        // 每篇文章只切一次句（到期反查 / 新句入队 / 主动复习轮共用）
        val candCache = HashMap<Long, List<SentenceSelector.Pick>>()
        fun candsOf(article: Article): List<SentenceSelector.Pick> =
            candCache.getOrPut(article.id) { SentenceSelector.candidates(article) }

        // 主动复习轮：全量入队（含已学过未到期），提前返回（无「今日句」特殊位置）
        if (includeAllLearned) {
            return buildReviewAllQueue(pool, sentenceStates, deckCardsByArticle) { candsOf(it) }
        }

        val due = sentenceStates.entries
            .filter {
                it.key.startsWith(SentenceSelector.SENTENCE_KEY_PREFIX) &&
                    FsrsEngine.isDue(it.value, now) &&
                    SentenceSelector.articleIdOf(it.key) !in excludedArticleIds
            }
            .sortedBy { it.value.due }
        for (e in due) {
            if (e.key == today?.key) continue
            // 当前配置里的卡：答案/问题以配置为准，键仍是原句子态键（进度不丢）
            deckByKey[e.key]?.let { (aid, card) ->
                if (seen.add(e.key)) out += deckItem(aid, card)
                continue
            }
            val aid = SentenceSelector.articleIdOf(e.key) ?: continue
            // 有当前配置的文章：不在配置里的旧键不再回退到文章原句
            if (aid in configuredIds) continue
            val article = pool.firstOrNull { it.id == aid } ?: continue
            val text = candsOf(article).firstOrNull { it.key == e.key }?.text ?: continue
            if (seen.add(e.key)) out += QueueItem(
                key = e.key,
                articleId = aid,
                title = article.title,
                text = text,
                isToday = false,
                kind = KnowledgeCardKind.SENTENCE,
            )
        }

        // ── 新句（从未学过）：全部入队直到记完 ──
        // 当前配置的新卡排最前：刚配好的卡能立刻练到，不会被一个庞大的文章库压在末尾。
        for (article in pool) {
            val deck = deckCardsByArticle[article.id] ?: continue
            for (card in deck) {
                if (card.key in sentenceStates) continue
                if (!seen.add(card.key)) continue
                out += deckItem(article.id, card)
            }
        }
        for (article in pool) {
            if (article.id in configuredIds) continue
            for (cand in candsOf(article)) {
                if (cand.key in sentenceStates) continue
                if (!seen.add(cand.key)) continue
                out += QueueItem(
                    key = cand.key,
                    articleId = article.id,
                    title = article.title,
                    text = cand.text,
                    isToday = false,
                    kind = KnowledgeCardKind.SENTENCE,
                )
            }
        }
        return out
    }

    /**
     * 主动复习轮队列（用户主动发起的「再学一轮」）：**范围内全部合格句** ——
     * 已学过的按 lastReview 升序（最久没复习的排最前，key 次序保证确定性），
     * 未学过的新句按文章顺序 × 句序接在其后。
     * 文章被删 / 句文被编辑的旧键自然查不到（跳过，状态保留）。
     * 有当前配置的文章只从配置取卡，不再退回文章原句。
     */
    private fun buildReviewAllQueue(
        articles: List<Article>,
        sentenceStates: Map<String, FsrsEngine.CardState>,
        deckCardsByArticle: Map<Long, List<DeckCard>>,
        candsOf: (Article) -> List<SentenceSelector.Pick>,
    ): List<QueueItem> {
        val poolIds = articles.mapTo(HashSet()) { it.id }
        val configuredIds = deckCardsByArticle.keys
        val deckByKey = HashMap<String, Pair<Long, DeckCard>>()
        deckCardsByArticle.forEach { (aid, cards) ->
            if (aid in poolIds) cards.forEach { deckByKey[it.key] = aid to it }
        }
        val out = ArrayList<QueueItem>()
        fun titleOf(aid: Long): String =
            if (aid > 0L) articles.firstOrNull { it.id == aid }?.title.orEmpty() else ""
        fun deckItem(aid: Long, card: DeckCard) = QueueItem(
            key = card.key,
            articleId = aid,
            title = titleOf(aid),
            text = card.answer,
            isToday = false,
            question = card.question?.takeIf { it.isNotBlank() },
            kind = card.kind,
        )
        val learned = sentenceStates.entries
            .filter { it.key.startsWith(SentenceSelector.SENTENCE_KEY_PREFIX) }
            .sortedWith(compareBy({ it.value.lastReview }, { it.key }))
        val seen = HashSet<String>(learned.size * 2 + 16)
        for (e in learned) {
            deckByKey[e.key]?.let { (aid, card) ->
                if (seen.add(e.key)) out += deckItem(aid, card)
                continue
            }
            val aid = SentenceSelector.articleIdOf(e.key) ?: continue
            if (aid in configuredIds) continue
            val article = articles.firstOrNull { it.id == aid } ?: continue
            val text = candsOf(article).firstOrNull { it.key == e.key }?.text ?: continue
            if (!seen.add(e.key)) continue
            out += QueueItem(
                key = e.key,
                articleId = aid,
                title = article.title,
                text = text,
                isToday = false,
                kind = KnowledgeCardKind.SENTENCE,
            )
        }
        // 当前配置里还没学过的卡
        for (article in articles) {
            val deck = deckCardsByArticle[article.id] ?: continue
            for (card in deck) {
                if (card.key in sentenceStates) continue
                if (!seen.add(card.key)) continue
                out += deckItem(article.id, card)
            }
        }
        for (article in articles) {
            if (article.id in configuredIds) continue
            for (cand in candsOf(article)) {
                if (cand.key in sentenceStates) continue
                if (!seen.add(cand.key)) continue
                out += QueueItem(
                    key = cand.key,
                    articleId = article.id,
                    title = article.title,
                    text = cand.text,
                    isToday = false,
                    kind = KnowledgeCardKind.SENTENCE,
                )
            }
        }
        return out
    }

    /** 快照有效性：文章存在且句文仍在正文中（编辑/删除即失效重抽） */
    private fun validate(s: KnowledgeCardStore.Snapshot, articles: List<Article>): Boolean {
        if (s.text.isBlank()) return false
        val article = articles.firstOrNull { it.id == s.articleId } ?: return false
        return article.content.contains(s.text)
    }
}
