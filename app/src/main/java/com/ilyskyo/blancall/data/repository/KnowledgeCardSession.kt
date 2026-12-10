// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.data.repository

import com.ilyskyo.blancall.algorithm.FsrsEngine
import com.ilyskyo.blancall.algorithm.KnowledgeCardDue
import com.ilyskyo.blancall.data.model.Article
import com.ilyskyo.blancall.data.model.KnowledgeCardKind

/**
 * 知识卡片「今日视图」的唯一取数入口：配置 → 卡组映射 + 每日卡抽取 + 到期计数。
 *
 * 首页与桌面组件此前各自把 `selectedConfigs()` 转成 `DeckCard`、再各自算一遍到期数。
 * 两处一旦有一处漏改（例如新增卡型过滤），用户的首页和桌面组件就会给出不同数字。
 * 现在它们只调用 [today]，差异只可能来自输入，不可能来自两套实现。
 *
 * 本对象不做缓存：调用方负责在 IO 线程调用，并按配置版本/日期决定何时重算。
 */
object KnowledgeCardSession {

    /**
     * 当前配置的派生视图。构造一次即可复用，避免每次重算卡组与键映射。
     */
    class Configs(val selected: Map<Long, KnowledgeCardConfigStore.Config>) {

        /** 文章 id → 配置卡组（有配置的文章只从配置抽卡）。 */
        val deckCardsByArticle: Map<Long, List<KnowledgeCardCoordinator.DeckCard>> =
            selected.mapValues { (_, cfg) ->
                cfg.entries.map { entry ->
                    KnowledgeCardCoordinator.DeckCard(
                        key = entry.key,
                        question = entry.question.takeIf { it.isNotBlank() },
                        answer = entry.answer,
                        kind = entry.kind,
                    )
                }
            }

        /** 配置卡键 → 文章 id （问答卡键无法解析文章，到期统计/暂停过滤依赖它）。 */
        val cardArticleIds: Map<String, Long> = buildMap {
            selected.forEach { (articleId, cfg) ->
                cfg.entries.forEach { put(it.key, articleId) }
            }
        }

        /** 已有当前配置的文章：旧句子态不再计入到期。 */
        val configuredArticleIds: Set<Long> get() = selected.keys
    }

    fun configsOf(selected: Map<Long, KnowledgeCardConfigStore.Config>): Configs = Configs(selected)

    /**
     * @param totalDue 全部到期卡（含今日卡片）——桌面组件/通知口径
     * @param pendingDue 除今日卡片外的到期数——首页卡片尾部「还有 N 张」口径
     */
    data class Today(
        val snapshot: KnowledgeCardStore.Snapshot?,
        val totalDue: Int,
        val pendingDue: Int,
    ) {
        companion object {
            val Empty = Today(null, 0, 0)
        }
    }

    /**
     * 抽取/校验今日卡片，并按与通知相同的口径统计到期数。
     *
     * @param excludedArticleIds 暂停文章：不抽今日卡、不计入到期
     */
    fun today(
        store: KnowledgeCardStore,
        configs: Configs,
        articles: List<Article>,
        sentenceStates: Map<String, FsrsEngine.CardState>,
        now: Long = System.currentTimeMillis(),
        excludedArticleIds: Set<Long> = emptySet(),
        preferredKind: KnowledgeCardKind = KnowledgeCardKind.SENTENCE,
    ): Today {
        val snapshot = KnowledgeCardCoordinator.ensureToday(
            store = store,
            articles = articles,
            sentenceStates = sentenceStates,
            now = now,
            excludedArticleIds = excludedArticleIds,
            configsByArticle = configs.deckCardsByArticle,
            preferredKind = preferredKind,
        ) ?: return Today.Empty

        val scope = KnowledgeCardDue.Scope(
            articleIds = articles.mapTo(HashSet(articles.size)) { it.id },
            pausedArticleIds = excludedArticleIds,
            configuredArticleIds = configs.configuredArticleIds,
            cardArticleIds = configs.cardArticleIds,
        )
        val total = KnowledgeCardDue.count(sentenceStates, now, scope)
        val todayState = sentenceStates[snapshot.key]
        val todayCounted = todayState != null && KnowledgeCardDue.isDue(snapshot.key, todayState, now, scope)
        return Today(
            snapshot = snapshot,
            totalDue = total,
            pendingDue = if (todayCounted) (total - 1).coerceAtLeast(0) else total,
        )
    }
}
