// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.algorithm

/**
 * 「知识卡片到期」的唯一判定口径。
 *
 * 为什么必须只有这一处：首页卡片尾部的「还有 N 张」、桌面组件的到期数、通知/今日计划里的
 * 到期卡数此前各写了一遍过滤。三份实现只要有一份漏了「有当前配置的文章只认配置里的卡」，
 * 用户在首页看到 3 张待复习、通知却说 1 张 —— 而且两边都对不上卡组里实际存在的卡。
 *
 * 本对象不读盘、不读时钟：状态表、文章集合、配置映射全部由调用方传入，JVM 单测可直接钉住规则。
 */
object KnowledgeCardDue {

    /**
     * 统计所需的作用域快照。
     *
     * @param articleIds 现存文章（过滤已删文章）
     * @param pausedArticleIds 用户主动暂停的文章（不计入到期）
     * @param configuredArticleIds 已有当前配置的文章：旧句子态不再计入
     * @param cardArticleIds 配置卡键 → 归属文章（问答卡无法从键解析文章）
     */
    data class Scope(
        val articleIds: Set<Long>,
        val pausedArticleIds: Set<Long> = emptySet(),
        val configuredArticleIds: Set<Long> = emptySet(),
        val cardArticleIds: Map<String, Long> = emptyMap(),
    )

    /** 一张到期的卡（键 + 到期时刻）；排序交给调用方。 */
    data class Entry(val key: String, val due: Long)

    /**
     * 单张卡是否属于「到期」：在 [qualifies] 的基础上再加“此刻已到期”。
     */
    fun isDue(
        key: String,
        state: FsrsEngine.CardState,
        now: Long,
        scope: Scope,
    ): Boolean = qualifies(key, state, scope) && FsrsEngine.isDue(state, now)

    /**
     * 与“几点”无关的归属判定：
     * - 只认知识卡片命名空间（句子卡 / 问答卡）；
     * - 必须真正复习过（reviewCount > 0）—— 新卡不算到期，避免首次进入就被「到期 N 张」催；
     * - 能归属到现存且未暂停的文章；
     * - 有当前配置的文章只认配置里的卡，旧句子态不再参与。
     */
    fun qualifies(
        key: String,
        state: FsrsEngine.CardState,
        scope: Scope,
    ): Boolean {
        if (!key.startsWith(KnowledgeCardKey.PREFIX)) return false
        if (state.reviewCount <= 0) return false
        val articleId = KnowledgeCardKey.articleIdOf(key) ?: scope.cardArticleIds[key] ?: return false
        if (articleId !in scope.articleIds) return false
        if (articleId in scope.pausedArticleIds) return false
        if (articleId in scope.configuredArticleIds && key !in scope.cardArticleIds) return false
        return true
    }

    /** 全部到期卡（含今日卡片）。 */
    fun collect(
        states: Map<String, FsrsEngine.CardState>,
        now: Long,
        scope: Scope,
    ): List<Entry> {
        if (states.isEmpty()) return emptyList()
        val out = ArrayList<Entry>()
        for ((key, state) in states) {
            if (isDue(key, state, now, scope)) out += Entry(key, state.due)
        }
        return out
    }

    /**
     * 全部“有资格计入到期”的卡（不按此刻过滤）。
     *
     * 今日计划需要缓存这份列表、再由每分钟 tick 判断 `due <= now`：
     * 若在 prepare 阶段就按 now 过滤，12:01 才到期的卡会一直漏到下次数据变化。
     */
    fun collectAll(
        states: Map<String, FsrsEngine.CardState>,
        scope: Scope,
    ): List<Entry> {
        if (states.isEmpty()) return emptyList()
        val out = ArrayList<Entry>()
        for ((key, state) in states) {
            if (qualifies(key, state, scope)) out += Entry(key, state.due)
        }
        return out
    }

    /**
     * 到期张数。
     *
     * @param excludedKey 需要从统计里扣除的键（首页卡片用今日卡键，得到「除今日外还有几张」）
     */
    fun count(
        states: Map<String, FsrsEngine.CardState>,
        now: Long,
        scope: Scope,
        excludedKey: String? = null,
    ): Int {
        if (states.isEmpty()) return 0
        var n = 0
        for ((key, state) in states) {
            if (key == excludedKey) continue
            if (isDue(key, state, now, scope)) n++
        }
        return n
    }
}
